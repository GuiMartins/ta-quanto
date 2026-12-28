"""API HTTP usada pelo app."""

import logging
import secrets
from contextlib import asynccontextmanager
from html import escape

from fastapi import Depends, FastAPI, File, Header, HTTPException, Request, UploadFile
from fastapi.middleware.gzip import GZipMiddleware
from fastapi.responses import HTMLResponse

from . import __version__
from .banco import Banco
from .coleta import Central
from .config import Config
from .modelos import MERCADOS
from .rede import novo_cliente

ARQUIVOS_MAXIMOS = 20
BYTES_MAXIMOS = 60 * 1024 * 1024


def criar_app(config: Config | None = None, central: Central | None = None) -> FastAPI:
    config = config or Config()

    @asynccontextmanager
    async def vida(app: FastAPI):
        if central is not None:
            app.state.central = central
            yield
            return
        config.pasta_dados.mkdir(parents=True, exist_ok=True)
        banco, http = Banco(config.pasta_dados / "taquanto.db"), novo_cliente()
        app.state.central = Central(config, banco, http)
        app.state.central.iniciar()
        yield
        app.state.central.parar()

    app = FastAPI(title="Tá Quanto", version=__version__, lifespan=vida)
    app.add_middleware(GZipMiddleware, minimum_size=1000)

    def autorizar(authorization: str = Header(default="")) -> None:
        if config.token and not secrets.compare_digest(
            authorization.encode(), f"Bearer {config.token}".encode()
        ):
            raise HTTPException(401, "Código de acesso incorreto.")

    def pegar_central(request: Request) -> Central:
        return request.app.state.central

    protegido = [Depends(autorizar)]

    @app.get("/api/saude")
    def saude():
        return {"ok": True, "versao": __version__}

    @app.get("/api/retrato", dependencies=protegido)
    def retrato(central: Central = Depends(pegar_central)):
        return central.retrato()

    @app.post("/api/atualizar", status_code=202, dependencies=protegido)
    def atualizar(mercado: str | None = None, central: Central = Depends(pegar_central)):
        if mercado is not None and mercado not in MERCADOS:
            raise HTTPException(404, "Mercado desconhecido.")
        return {"na_fila": central.pedir_atualizacao(mercado)}

    @app.post("/api/mercados/{mercado}/encarte", status_code=202, dependencies=protegido)
    def enviar_encarte(
        mercado: str,
        arquivos: list[UploadFile] = File(),
        central: Central = Depends(pegar_central),
    ):
        if mercado not in MERCADOS:
            raise HTTPException(404, "Mercado desconhecido.")
        if not central.leitor.disponivel:
            raise HTTPException(503, "Falta configurar a chave da IA no servidor.")
        if len(arquivos) > ARQUIVOS_MAXIMOS:
            raise HTTPException(413, f"Envie até {ARQUIVOS_MAXIMOS} arquivos por vez.")
        conteudos, total = [], 0
        for arquivo in arquivos:
            conteudo = arquivo.file.read(BYTES_MAXIMOS - total + 1)
            total += len(conteudo)
            if total > BYTES_MAXIMOS:
                raise HTTPException(413, "Os arquivos são grandes demais.")
            if conteudo:
                conteudos.append(conteudo)
        if not conteudos:
            raise HTTPException(400, "O arquivo chegou vazio.")
        central.receber_encarte(mercado, conteudos)
        return {"recebidos": len(conteudos)}

    @app.get("/", response_class=HTMLResponse, dependencies=protegido)
    def painel(central: Central = Depends(pegar_central)):
        linhas = "".join(
            f"<tr><td>{escape(m['nome'])}</td><td>{m['total']}</td><td>{escape(m['estado'])}</td>"
            f"<td>{escape(m['mensagem'])}</td><td>{escape(m['atualizado_em'] or '')}</td></tr>"
            for m in central.retrato()["mercados"]
        )
        return (
            "<!doctype html><html lang=pt-BR><meta charset=utf-8>"
            "<meta name=viewport content='width=device-width'><title>Tá Quanto</title>"
            "<style>body{font:16px system-ui;margin:2rem;color-scheme:light dark}"
            "td,th{text-align:left;padding:.4rem 1rem .4rem 0;vertical-align:top}</style>"
            "<h1>Tá Quanto</h1><table><tr><th>Mercado<th>Ofertas<th>Estado<th>Detalhe<th>Última coleta"
            f"</tr>{linhas}</table></html>"
        )

    return app


logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(name)s: %(message)s")
logging.getLogger("httpx").setLevel(logging.WARNING)
app = criar_app()
