"""Acesso HTTP educado: identificado, com pausa, limite de tamanho e sem insistir."""

import time
from urllib.parse import urlsplit

import httpx

from .modelos import ErroColeta

AGENTE = "TaQuanto/1.0 (comparador de precos pessoal; 1-2 acessos por dia)"
TAMANHO_MAXIMO = 60 * 1024 * 1024


def novo_cliente() -> httpx.Client:
    return httpx.Client(headers={"User-Agent": AGENTE}, timeout=40, follow_redirects=True)


def baixar(http: httpx.Client, url: str, pausa: float = 0.8) -> bytes:
    site = urlsplit(url).hostname
    time.sleep(pausa)
    try:
        with http.stream("GET", url) as r:
            if r.status_code in (401, 403, 429):
                raise ErroColeta(f"O site {site} recusou o acesso automático (erro {r.status_code}).")
            if not r.is_success:
                raise ErroColeta(f"O site {site} respondeu com erro {r.status_code}.")
            partes, total = [], 0
            for parte in r.iter_bytes():
                total += len(parte)
                if total > TAMANHO_MAXIMO:
                    raise ErroColeta(f"O arquivo do site {site} é grande demais.")
                partes.append(parte)
            return b"".join(partes)
    except httpx.HTTPError as erro:
        raise ErroColeta(f"Não consegui acessar o site {site}.") from erro


def baixar_texto(http: httpx.Client, url: str, pausa: float = 0.8) -> str:
    return baixar(http, url, pausa).decode("utf-8", "replace")
