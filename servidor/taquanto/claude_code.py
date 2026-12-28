"""Lê uma página pelo Claude Code, com a assinatura do Claude em vez de uma API paga.

O programa oficial é baixado na primeira leitura e fica na pasta de dados. Ele roda
sem nenhuma ferramenta: recebe a imagem, devolve o JSON e não mexe em mais nada.
"""

import base64
import hashlib
import json
import logging
import os
import platform
import re
import shutil
import subprocess
import tempfile
import threading
from pathlib import Path

import httpx

from .imagens import metades
from .modelos import ErroColeta, FonteIndisponivel

log = logging.getLogger(__name__)
# Para trocar de versão, copie as somas de <ENDERECO>/<versão>/manifest.json.
VERSAO = "2.1.358"
ENDERECO = "https://downloads.claude.ai/claude-code-releases"
SOMAS = {
    "linux-x64": "b4867406bbf4053e627d466a46dde08b509962e4f0cd240deefc08ed440617d5",
    "linux-arm64": "8e28298e689f84b8fbe66f09ecf9acade601a50383a2bf4631bb33dd1c21c401",
    "darwin-arm64": "82c0947e258f28cc8531d6d37fb367f06f2731c9bc06368a54038250c34b8d89",
}
TEMPO_MAXIMO = 240
AVISO_DAS_METADES = """\
As imagens são duas metades da mesma página, em ordem. Uma faixa se repete entre elas: liste cada \
oferta uma vez só, usando a metade em que ela aparece inteira.

"""


def _plataforma() -> str:
    maquina = {"x86_64": "x64", "amd64": "x64", "aarch64": "arm64"}.get(
        platform.machine().lower(), platform.machine().lower())
    return f"{platform.system().lower()}-{maquina}"


class ClaudeCode:
    def __init__(self, pasta: Path, token: str, modelo: str, http: httpx.Client):
        self._pasta, self._token, self._modelo, self._http = pasta, token, modelo, http
        self._trava = threading.Lock()

    def ler(self, jpeg: bytes, instrucoes: str, esquema: dict) -> dict:
        pedido = json.dumps({"type": "user", "message": {"role": "user", "content": [
            *({"type": "image", "source": {
                "type": "base64", "media_type": "image/jpeg", "data": base64.b64encode(m).decode()}}
              for m in metades(jpeg)),
            {"type": "text", "text": AVISO_DAS_METADES + instrucoes},
        ]}})
        programa = self._programa()
        with tempfile.TemporaryDirectory() as pasta:
            try:
                saida = subprocess.run(
                    [
                        str(programa), "-p", "--model", self._modelo,
                        "--input-format", "stream-json", "--output-format", "stream-json", "--verbose",
                        "--json-schema", json.dumps(esquema),
                        "--system-prompt", "Você transcreve encartes de supermercado.",
                        "--tools", "", "--permission-prompts", "none", "--strict-mcp-config",
                        "--setting-sources", "", "--no-session-persistence",
                    ],
                    input=pedido + "\n", env=self._ambiente(pasta), cwd=pasta,
                    capture_output=True, text=True, timeout=TEMPO_MAXIMO,
                )
            except subprocess.TimeoutExpired as erro:
                raise ErroColeta("O Claude demorou demais para ler uma página.") from erro
            except OSError as erro:
                raise FonteIndisponivel("O Claude Code não abriu no servidor.") from erro
        return self._resultado(saida)

    def _ambiente(self, pasta: str) -> dict:
        """Só o necessário. Uma ANTHROPIC_API_KEY aqui faria a leitura ser cobrada à parte."""
        return {
            "PATH": os.environ.get("PATH", ""), "HOME": pasta, "CLAUDE_CONFIG_DIR": pasta,
            "CLAUDE_CODE_OAUTH_TOKEN": self._token, "CLAUDE_CODE_DISABLE_NONESSENTIAL_TRAFFIC": "1",
        }

    def _resultado(self, saida: subprocess.CompletedProcess) -> dict:
        final = {}
        for linha in saida.stdout.splitlines():
            try:
                evento = json.loads(linha)
            except ValueError:
                continue
            if isinstance(evento, dict) and evento.get("type") == "result":
                final = evento
        lido = final.get("structured_output")
        if not final.get("is_error") and isinstance(lido, dict):
            uso = final.get("usage") or {}
            entrada = sum(uso.get(c) or 0 for c in (
                "input_tokens", "cache_creation_input_tokens", "cache_read_input_tokens"))
            log.info("Página lida pelo Claude: %s tokens de entrada, %s de saída",
                     entrada, uso.get("output_tokens"))
            return lido
        motivo = str(final.get("result") or saida.stderr or f"saída {saida.returncode}").strip()[:300]
        log.warning("Claude Code: %s", motivo)
        if re.search(r"hit your .*limit|usage limit", motivo, re.I):
            raise FonteIndisponivel("O limite do seu plano do Claude acabou por enquanto.")
        if re.search(r"\b401\b|oauth|log ?in\b|authenticat", motivo, re.I):
            raise FonteIndisponivel("O Claude recusou o token do plano. Gere outro com claude setup-token.")
        raise ErroColeta("O Claude não conseguiu ler uma página.")

    def _programa(self) -> Path:
        destino = self._pasta / VERSAO / "claude"
        with self._trava:  # várias páginas começam juntas, mas só uma baixa
            if not destino.exists():
                self._baixar(destino)
        return destino

    def _baixar(self, destino: Path) -> None:
        plataforma = _plataforma()
        if plataforma not in SOMAS:
            raise FonteIndisponivel(f"O Claude Code não tem versão para este servidor ({plataforma}).")
        log.info("Baixando o Claude Code %s", VERSAO)
        shutil.rmtree(self._pasta, ignore_errors=True)  # versões antigas ocupam 300 MB cada
        parcial, soma = destino.with_suffix(".parte"), hashlib.sha256()
        try:
            destino.parent.mkdir(parents=True)
            with self._http.stream("GET", f"{ENDERECO}/{VERSAO}/{plataforma}/claude", timeout=120) as r:
                r.raise_for_status()
                with parcial.open("wb") as arquivo:
                    for pedaco in r.iter_bytes(1 << 20):
                        arquivo.write(pedaco)
                        soma.update(pedaco)
            if soma.hexdigest() != SOMAS[plataforma]:
                raise FonteIndisponivel("O Claude Code baixado não confere com o original.")
            parcial.chmod(0o755)
            parcial.rename(destino)
        except (httpx.HTTPError, OSError) as erro:
            raise FonteIndisponivel("Não consegui baixar o Claude Code.") from erro
        finally:
            parcial.unlink(missing_ok=True)
