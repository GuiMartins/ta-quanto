import hashlib
import io
import json
import sys
from datetime import date

import httpx
import pytest
from PIL import Image

from taquanto import claude_code
from taquanto.banco import Banco
from taquanto.claude_code import VERSAO, ClaudeCode
from taquanto.config import Config
from taquanto.imagens import metades, paginas, reduzida
from taquanto.leitor import LeitorDeEncarte
from taquanto.modelos import ErroColeta, FonteIndisponivel
from tests.test_leitor_e_api import RESPOSTA, gemini, jpg, pdf

HOJE = date(2026, 12, 27)
LIMITE = {"type": "result", "is_error": True, "result": "You've hit your session limit · resets 3pm"}


@pytest.fixture
def montar(tmp_path):
    """Leitor com um Claude Code de mentira, que anota como foi chamado."""
    def _montar(final, responder=None, **chaves):
        programa = tmp_path / "claude-code" / VERSAO / "claude"
        programa.parent.mkdir(parents=True)
        programa.write_text(
            f"#!{sys.executable}\nimport json, os, sys\n"
            f"anotacao = json.dumps([sys.argv[1:], dict(os.environ), json.loads(sys.stdin.read())])\n"
            f"open({str(tmp_path / 'chamadas')!r}, 'a').write(anotacao + chr(10))\n"
            f"print('aviso solto')\nprint({json.dumps(final)!r})\n")
        programa.chmod(0o755)
        config = Config(**{"pasta_dados": tmp_path, "plano_token": "t", "gemini_chave": "", "claude_chave": "", **chaves})
        http = httpx.Client(transport=httpx.MockTransport(responder or (lambda p: pytest.fail("usou a internet"))))
        leitor = LeitorDeEncarte(config, Banco(":memory:"), http, espera=lambda s: None)
        return leitor, lambda: [json.loads(x) for x in (tmp_path / "chamadas").read_text().splitlines()]
    return _montar


def test_plano_vem_primeiro_e_nunca_leva_chave_paga(montar, monkeypatch):
    monkeypatch.setenv("ANTHROPIC_API_KEY", "paga")
    leitor, chamadas = montar({"type": "result", "is_error": False, "structured_output": RESPOSTA},
                              gemini_chave="g", claude_chave="paga")
    assert len(leitor.ler([jpg()], HOJE).ofertas) == 2
    [(argumentos, ambiente, pedido)] = chamadas()
    assert ambiente["CLAUDE_CODE_OAUTH_TOKEN"] == "t" and "ANTHROPIC_API_KEY" not in ambiente
    assert argumentos[argumentos.index("--tools") + 1] == "", "o encarte não pode acionar ferramentas"
    assert [c["type"] for c in pedido["message"]["content"]] == ["image", "image", "text"]


def test_limite_do_plano_passa_para_o_gemini_sem_insistir(montar):
    leitor, chamadas = montar(LIMITE, lambda p: gemini(RESPOSTA), gemini_chave="g")
    coleta = leitor.ler([pdf(9)], HOJE)
    assert len(coleta.ofertas) == 18 and coleta.avisos == []
    assert len(chamadas()) <= 3, "só as páginas que já estavam em leitura podem tentar o plano"


def test_sem_plano_e_sem_gemini_mostra_os_dois_motivos(montar):
    leitor, _ = montar(LIMITE, lambda p: httpx.Response(429, text="PerDay"), gemini_chave="g")
    with pytest.raises(ErroColeta, match="limite do seu plano.*cota diária do Gemini"):
        leitor.ler([jpg()], HOJE)


@pytest.mark.parametrize("texto,tipo,aviso", [
    ("Not logged in · Please run /login", FonteIndisponivel, "recusou o token"),
    ("Failed to authenticate: OAuth token revoked", FonteIndisponivel, "recusou o token"),
    ("You've hit your weekly limit · resets Jan 2", FonteIndisponivel, "limite do seu plano"),
    ("API Error: 500 Internal server error", ErroColeta, "não conseguiu ler"),
])
def test_motivos(montar, texto, tipo, aviso):
    leitor, _ = montar({"type": "result", "is_error": True, "result": texto})
    with pytest.raises(ErroColeta, match=aviso) as erro:
        leitor._fontes["plano"](jpg(), "")
    assert type(erro.value) is tipo


@pytest.mark.parametrize("tamanho", [(1000, 4000), (4000, 1000)])
def test_metades_cobrem_a_pagina_com_emenda(tamanho):
    b = io.BytesIO()
    Image.linear_gradient("L").rotate(0 if tamanho[1] > tamanho[0] else 90).resize(tamanho).save(b, "PNG")
    [pagina] = paginas(b.getvalue())
    cima, baixo = (Image.open(io.BytesIO(m)).convert("L") for m in metades(pagina))
    assert max(Image.open(io.BytesIO(reduzida(pagina))).size) == 2200
    assert max(cima.size) == max(baixo.size) == 2200
    tons = [t for m in (cima, baixo) for t in sorted((m.getpixel((0, 0)), m.getpixel((m.width - 1, m.height - 1))))]
    assert tons[0] < 5 and tons[3] > 250, "as pontas da página não podem sumir"
    assert tons[1] - tons[2] > 50, "as metades precisam se sobrepor"


def test_baixa_uma_vez_e_confere_a_soma(tmp_path, monkeypatch):
    pedidos = []

    def responder(p):
        pedidos.append(str(p.url))
        return httpx.Response(200, content=b"programa")

    http = httpx.Client(transport=httpx.MockTransport(responder))
    monkeypatch.setattr(claude_code, "_plataforma", lambda: "linux-x64")
    plano = ClaudeCode(tmp_path / "claude-code", "t", "m", http)
    with pytest.raises(FonteIndisponivel, match="não confere"):
        plano._programa()
    assert list((tmp_path / "claude-code").rglob("claude*")) == []
    monkeypatch.setitem(claude_code.SOMAS, "linux-x64", hashlib.sha256(b"programa").hexdigest())
    assert plano._programa() == plano._programa() and plano._programa().read_bytes() == b"programa"
    assert len(pedidos) == 2 and pedidos[1].endswith(f"/{VERSAO}/linux-x64/claude")
