import io
import json
from datetime import date, datetime, timedelta
from zoneinfo import ZoneInfo

import httpx
import pytest
from fastapi.testclient import TestClient
from PIL import Image

from taquanto.api import criar_app
from taquanto.banco import Banco
from taquanto.coleta import Central
from taquanto.config import Config
from taquanto.leitor import ESQUEMA, LeitorDeEncarte
from taquanto.modelos import Coleta, ErroColeta, Oferta

HOJE = date(2026, 12, 27)
RESPOSTA = {"valido_de": "2026-12-26", "valido_ate": "2026-12-28", "ofertas": [
    {"nome": "Café Pilão 500g", "preco": 23.8, "preco_clube": 21.9, "preco_antigo": None, "unidade": "un", "condicao": ""},
    {"nome": "Alcatra kg", "preco": 39.9, "preco_clube": 45, "preco_antigo": 30, "unidade": "un", "condicao": ""},
    {"nome": "Fantasma", "preco": 0, "preco_clube": None, "preco_antigo": None, "unidade": "un", "condicao": ""},
]}


def jpg(cor="red"):
    b = io.BytesIO()
    Image.new("RGB", (80, 120), cor).save(b, "JPEG")
    return b.getvalue()


def pdf(n):
    b = io.BytesIO()
    telas = [Image.new("RGB", (80, 120), (i * 40, 0, 0)) for i in range(n)]
    telas[0].save(b, "PDF", save_all=True, append_images=telas[1:])
    return b.getvalue()


def gemini(dados):
    return httpx.Response(200, json={"candidates": [
        {"finishReason": "STOP", "content": {"parts": [{"text": json.dumps(dados)}]}}]})


def claude(dados):
    return httpx.Response(200, json={
        "stop_reason": "end_turn", "content": [{"type": "text", "text": json.dumps(dados)}]})


def leitor(responder, **config):
    config = {"plano_token": "", **(config or {"gemini_chave": "k", "claude_chave": ""})}
    pausas = []
    http = httpx.Client(transport=httpx.MockTransport(responder))
    banco = Banco(":memory:")
    return LeitorDeEncarte(Config(**config), banco, http, espera=pausas.append), pausas


@pytest.mark.parametrize("config,resposta,host", [
    ({"gemini_chave": "k", "claude_chave": ""}, gemini, "generativelanguage.googleapis.com"),
    ({"gemini_chave": "", "claude_chave": "k"}, claude, "api.anthropic.com"),
])
def test_le_e_confere(config, resposta, host):
    pedidos = []

    def responder(p):
        pedidos.append(p)
        return resposta(RESPOSTA)

    l, _ = leitor(responder, **config)
    cafe, alcatra = l.ler([jpg()], HOJE).ofertas
    assert pedidos[0].url.host == host
    corpo = json.loads(pedidos[0].content)
    if "generationConfig" in corpo:  # a API real recusa outro formato com erro 400
        assert corpo["generationConfig"] == {
            "responseMimeType": "application/json", "responseJsonSchema": ESQUEMA}
    assert (cafe.preco, cafe.preco_clube, cafe.valido_ate) == (23.8, 21.9, "2026-12-28")
    # Clube mais caro e "de" mais barato são leituras erradas e caem fora.
    assert (alcatra.preco_clube, alcatra.preco_antigo, alcatra.unidade) == (None, None, "kg")
    l.ler([jpg()], HOJE)
    assert len(pedidos) == 1, "página repetida não pode gastar a IA de novo"


def test_espera_quando_a_cota_acaba():
    respostas = [httpx.Response(429), httpx.Response(503), gemini(RESPOSTA)]
    l, pausas = leitor(lambda p: respostas.pop(0))
    assert len(l.ler([jpg()], HOJE).ofertas) == 2 and pausas == [10, 30]


def test_cota_do_dia_nao_adianta_insistir():
    pedidos = []

    def responder(p):
        pedidos.append(p)
        return httpx.Response(429, json={"error": {"details": [
            {"violations": [{"quotaId": "GenerateRequestsPerDayPerProjectPerModel-FreeTier"}]}]}})

    l, pausas = leitor(responder)
    with pytest.raises(ErroColeta, match="cota diária"):
        l.ler([jpg()], HOJE)
    assert len(pedidos) == 1 and pausas == []


def test_pagina_com_falha_vira_coleta_parcial_e_herda_validade():
    sem_data = {**RESPOSTA, "valido_de": None, "valido_ate": None}
    respostas = [gemini(RESPOSTA), httpx.Response(400), gemini(sem_data)]
    l, _ = leitor(lambda p: respostas.pop(0))
    coleta = l.ler([pdf(3)], HOJE)
    assert len(coleta.ofertas) == 4 and "2 de 3" in coleta.avisos[0]
    assert {o.valido_ate for o in coleta.ofertas} == {"2026-12-28"}


def test_le_paginas_em_paralelo_sem_perder_a_ordem():
    import threading

    juntas = threading.Barrier(2, timeout=5)  # só passa se duas páginas estiverem em leitura
    l, _ = leitor(lambda p: None)

    def ler(pagina, hoje):
        juntas.wait()
        cor = Image.open(io.BytesIO(pagina)).getpixel((0, 0))[0]
        return {**RESPOSTA, "ofertas": [{**RESPOSTA["ofertas"][0], "nome": f"Item {round(cor / 40)}"}]}

    l._ler_pagina = ler
    assert [o.nome for o in l.ler([pdf(4)], HOJE).ofertas] == ["Item 0", "Item 1", "Item 2", "Item 3"]


def test_chave_errada_e_arquivo_invalido():
    l, pausas = leitor(lambda p: httpx.Response(403))
    with pytest.raises(ErroColeta, match="recusou a chave"):
        l.ler([jpg()], HOJE)
    assert pausas == []
    with pytest.raises(ErroColeta, match="não é uma imagem"):
        l.ler([b"oi"], HOJE)


def test_validade_absurda_e_ignorada():
    l, _ = leitor(lambda p: gemini({**RESPOSTA, "valido_ate": "2029-01-01"}))
    assert l.ler([jpg()], HOJE).ofertas[0].valido_ate is None


@pytest.fixture
def servidor():
    config = Config(token="segredo", plano_token="", gemini_chave="k", claude_chave="")
    http = httpx.Client(transport=httpx.MockTransport(lambda p: gemini(
        {**RESPOSTA, "valido_de": None, "valido_ate": None})))
    estado = {"guanabara": lambda hoje: Coleta([
        Oferta("Arroz 5kg", 20.0, valido_ate=hoje.isoformat()),
        Oferta("ARROZ 5KG", 20.0, valido_ate=hoje.isoformat()),
        Oferta("Vencido", 5.0, valido_ate=(hoje - timedelta(days=1)).isoformat()),
    ])}
    central = Central(config, Banco(":memory:"), http,
                      {"guanabara": lambda hoje: estado["guanabara"](hoje)})
    with TestClient(criar_app(config, central)) as cliente:
        cliente.headers["Authorization"] = "Bearer segredo"
        yield cliente, central, estado


def mercado(cliente, id_):
    return next(m for m in cliente.get("/api/retrato").json()["mercados"] if m["id"] == id_)


def test_fluxo_da_api(servidor):
    cliente, central, estado = servidor
    assert cliente.get("/api/retrato", headers={"Authorization": "x"}).status_code == 401
    assert cliente.get("/api/saude", headers={"Authorization": ""}).status_code == 200
    assert cliente.post("/api/atualizar").json() == {"na_fila": ["guanabara"]}
    assert cliente.post("/api/atualizar").json() == {"na_fila": []}
    assert mercado(cliente, "guanabara")["estado"] == "atualizando"
    assert central.processar_um()
    ok = mercado(cliente, "guanabara")
    assert (ok["estado"], ok["total"]) == ("ok", 1)

    def falha(hoje):
        raise ErroColeta("O site recusou.")

    estado["guanabara"] = falha
    cliente.post("/api/atualizar?mercado=guanabara")
    central.processar_um()
    depois = mercado(cliente, "guanabara")
    assert (depois["estado"], depois["total"], depois["mensagem"]) == ("erro", 1, "O site recusou.")
    assert depois["atualizado_em"] == ok["atualizado_em"]
    assert "Guanabara" in cliente.get("/").text


def test_encarte_que_so_vale_amanha_explica_por_que(servidor):
    cliente, central, estado = servidor
    amanha = central.hoje() + timedelta(days=1)
    estado["guanabara"] = lambda hoje: Coleta([
        Oferta("Arroz 5kg", 20.0, valido_de=amanha.isoformat(), valido_ate=amanha.isoformat())])
    cliente.post("/api/atualizar")
    central.processar_um()
    m = mercado(cliente, "guanabara")
    assert (m["estado"], m["total"]) == ("ok", 0)
    assert m["mensagem"] == f"As ofertas novas começam a valer em {amanha:%d/%m}."


def test_encarte_enviado(servidor):
    cliente, central, _ = servidor
    assert "Compartilhe" in mercado(cliente, "serra_azul")["mensagem"]
    url = "/api/mercados/serra_azul/encarte"
    for _ in range(2):  # enviar duas vezes não duplica
        assert cliente.post(url, files=[("arquivos", ("e.jpg", jpg()))]).status_code == 202
        central.processar_um()
    assert (mercado(cliente, "serra_azul")["estado"], mercado(cliente, "serra_azul")["total"]) == ("ok", 2)
    assert cliente.post("/api/mercados/xyz/encarte", files=[("arquivos", ("e.jpg", jpg()))]).status_code == 404
    assert cliente.post(url, files=[("arquivos", ("e.jpg", b""))]).status_code == 400


def test_agenda(servidor):
    _, central, _ = servidor
    fuso = ZoneInfo("America/Sao_Paulo")
    assert central.proxima_coleta(datetime(2026, 12, 27, 7, 0, tzinfo=fuso)).hour == 13
    amanha = central.proxima_coleta(datetime(2026, 12, 27, 20, 0, tzinfo=fuso))
    assert (amanha.day, amanha.hour, amanha.minute) == (28, 6, 30)
