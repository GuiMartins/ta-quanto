"""Rede Economia: um PDF por vez na página de encartes, lido com IA."""

from datetime import date
from urllib.parse import urljoin, urlsplit

import httpx
from bs4 import BeautifulSoup

from ..leitor import LeitorDeEncarte
from ..modelos import Coleta, ErroColeta
from ..rede import baixar, baixar_texto

PAGINA = "https://www.redeconomia.com.br/encartes/"


def pdfs(html: str) -> list[str]:
    links = (urljoin(PAGINA, a["href"]) for a in BeautifulSoup(html, "html.parser").select("a[href]"))
    return list(dict.fromkeys(
        u for u in links
        if urlsplit(u).path.lower().endswith(".pdf")
        and "/uploads/" in u
        and (urlsplit(u).hostname or "").endswith("redeconomia.com.br")
    ))


def coletar(http: httpx.Client, leitor: LeitorDeEncarte, hoje: date) -> Coleta:
    urls = pdfs(baixar_texto(http, PAGINA))
    if not urls:
        raise ErroColeta("Não achei o PDF do encarte no site da Rede Economia.")
    return leitor.ler([baixar(http, u) for u in urls[:4]], hoje)
