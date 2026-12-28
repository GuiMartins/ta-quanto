import json
from datetime import date

import httpx
import pytest

from taquanto.coletores import armazem_do_grao, dom, guanabara, rede_economia
from taquanto.modelos import Coleta, ErroColeta, Oferta
from taquanto.texto import eh_por_kg, ler_datas, ler_preco

HOJE = date(2026, 12, 27)

GUANABARA = """
<nav><a href="/produtos/42"><span class="name">Açougue</span></a><a href="/produtos/2">Cereais</a>
<a href="/produtos/42">Açougue</a><a href="/produtos">Todos</a></nav>
<p>Validade: 28/12/2026</p>
<div class="row"><div class="col image"><div class="price"><div class="vertical-align">
<span class="number">23,95</span><span class="unity">cada</span></div></div></div>
<div class="col text"><div class="vertical-align"><div class="name">Arroz Máximo 5Kg cada</div></div></div></div>
<div class="row"><div class="col image"><div class="price"><span class="number">47,90</span></div></div>
<div class="col text"><div class="name">Alcatra Bovina Kg</div></div></div>
"""


def test_guanabara():
    assert guanabara.categorias(GUANABARA) == ["42", "2"]
    arroz, alcatra = guanabara.ler_pagina(GUANABARA)
    assert (arroz.nome, arroz.preco, arroz.unidade, arroz.valido_ate) == (
        "Arroz Máximo 5Kg", 23.95, "un", "2026-12-28")
    assert (alcatra.preco, alcatra.unidade) == (47.90, "kg")


def _next(props):
    bloco = json.dumps({"props": {"pageProps": props}})
    return f'<script id="__NEXT_DATA__" type="application/json">{bloco}</script>'


def test_dom_encarte_e_clube():
    props = dom.dados_da_pagina(_next({"store": {"encartes": [
        {"pages": [{"url": "https://cdn/a.jpg"}, {"url": "https://cdn/b.jpg"}]},
        {"pages": [{"url": "https://cdn/a.jpg"}, {"url": None}]},
    ]}}))
    assert dom.paginas_por_encarte(props) == [["https://cdn/a.jpg", "https://cdn/b.jpg"]]
    normal, so_clube = dom.ofertas_do_clube({"offers": [
        {"description": "BISNAG PANCO 300G", "price": "R$ 8,99", "oldPrice": "R$ 9,99",
         "publishedIn": "2026-12-21T00:00:00.000Z", "unpublishedIn": "2026-12-31T23:59:59.000Z"},
        {"description": "LEITE 1L", "price": "R$ 3,99", "oldPrice": None, "measureUnit": None},
    ]})
    assert (normal.preco, normal.preco_clube, normal.valido_ate) == (9.99, 8.99, "2026-12-31")
    assert (so_clube.preco, so_clube.preco_clube, so_clube.condicao) == (3.99, None, "Só no clube Meu Dom")


def test_dom_cada_encarte_fica_com_a_sua_validade():
    loja = _next({"store": {"encartes": [
        {"pages": [{"url": "https://cdn/ferias.jpg"}]},
        {"pages": [{"url": "https://cdn/capa.jpg"}, {"url": "https://cdn/ruim.jpg"}]},
        {"pages": [{"url": "https://cdn/falha.jpg"}]},
    ]}})

    def responder(pedido):
        if pedido.url.host == "cdn":
            return httpx.Response(200, content=pedido.url.path.encode())
        return httpx.Response(200, text=loja if "lojas" in pedido.url.path else _next({"offers": []}))

    class Leitor:
        chamadas = []

        def ler(self, arquivos, hoje):
            self.chamadas.append(arquivos)
            if arquivos == [b"/falha.jpg"]:
                raise ErroColeta("A IA está fora do ar.")
            return Coleta([Oferta("Arroz", 10.0)])

    leitor = Leitor()
    http = httpx.Client(transport=httpx.MockTransport(responder))
    coleta = dom.coletar(http, leitor, "teresopolis", HOJE)
    assert leitor.chamadas == [[b"/ferias.jpg"], [b"/capa.jpg", b"/ruim.jpg"], [b"/falha.jpg"]]
    assert len(coleta.ofertas) == 2 and coleta.avisos == ["Encarte: A IA está fora do ar."]


def test_dom_site_mudou():
    with pytest.raises(ErroColeta):
        dom.dados_da_pagina("<html></html>")


def test_rede_economia_so_pdf_do_proprio_site():
    html = """<a href="/wp-content/uploads/2026/12/Capa.pdf">PDF</a>
    <a href="/wp-content/uploads/2026/12/Capa.pdf">PDF</a>
    <a href="https://outro.com/wp-content/uploads/x.pdf">x</a><a href="/encartes/">e</a>"""
    assert rede_economia.pdfs(html) == [
        "https://www.redeconomia.com.br/wp-content/uploads/2026/12/Capa.pdf"]


# Imita a página real: 2 por vez, 1 departamento escondido atrás do "Ver mais".
ARMAZEM = """<!doctype html><meta charset=utf-8><body><article id=a></article><script>
const P=[['Sardinha 125g','6,98','7,99','Mercearia'],['Milho 170g','2,98','3,69','Mercearia'],
 ['Vodka 275ml','4,98','5,49','Bebidas'],['Chantilly 200ml','6,95','9,49','Bebidas','Clube Armazém'],
 ['Sabonete 90g','1,99','','Higiene'],['Picanha kg','59,90','','Carnes']];
let f=null, aberto=false;
function d(){const L=P.filter(p=>!f||p[3]==f), D=[...new Set(P.map(p=>p[3]))];
 a.innerHTML=(f?`<button onclick="f=null;aberto=false;d()">Limpar Filtros</button>`:
 `<div><h3>Departamentos</h3>${D.slice(0,aberto?9:3).map(x=>`<label onclick="f='${x}';d()">${x} (${P.filter(p=>p[3]==x).length})</label>`).join('')}
 ${aberto?'':'<button onclick="aberto=true;d()">Ver mais</button>'}</div><div><h3>Marca</h3><label>Fugini (1)</label></div>`)
 +`<p>${L.length} Produtos</p>`+L.slice(0,2).map(p=>`<vip-card-produto><i>${p[4]||'Oferta'}</i>
 <span data-cy="produto-descricao"> ${p[0]} </span><span data-cy="preco">R$ ${p[1]}</span>
 <span data-cy="unidade">/un</span>${p[2]?`<span data-cy="preco-antigo">R$ ${p[2]}</span>`:''}</vip-card-produto>`).join('')}
setTimeout(d,100)</script>"""


def test_armazem_passa_por_todos_os_departamentos(tmp_path):
    arquivo = tmp_path / "ofertas.html"
    arquivo.write_text(ARMAZEM, "utf-8")
    coleta = armazem_do_grao.coletar(HOJE, arquivo.as_uri(), pausa_ms=150)
    por_nome = {o.nome: o for o in coleta.ofertas}
    assert len(coleta.ofertas) == 6 and coleta.avisos == []
    assert por_nome["Sardinha 125g"].preco_antigo == 7.99
    assert (por_nome["Chantilly 200ml"].preco, por_nome["Chantilly 200ml"].preco_clube) == (9.49, 6.95)
    assert por_nome["Picanha kg"].unidade == "kg"


def test_texto():
    assert ler_preco("R$ 1.299,90") == 1299.90
    assert ler_preco("sem preço") is None
    assert ler_datas("de 22/12/2026 até 31/02/2026") == ["2026-12-22"]
    assert eh_por_kg("Alcatra Kg") and eh_por_kg("Peru", "KG")
    assert eh_por_kg("Alcatra Bov Friboi a Vácuo Kg (peça)")
    assert not eh_por_kg("Arroz 5kg (pacote)")
    assert not eh_por_kg("Arroz 5kg") and not eh_por_kg("Arroz 5 kg")
