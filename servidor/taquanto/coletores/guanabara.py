"""Guanabara: o site lista os produtos do encarte em texto, por categoria. Não usa IA."""

import re
from datetime import date

import httpx
from bs4 import BeautifulSoup

from ..modelos import Coleta, ErroColeta, Oferta
from ..rede import baixar_texto
from ..texto import eh_por_kg, ler_datas, ler_preco, limpar

SITE = "https://www.supermercadosguanabara.com.br"


def categorias(html: str) -> list[str]:
    caminhos = (a["href"] for a in BeautifulSoup(html, "html.parser").select("a[href]"))
    achados = (re.search(r"/produtos/(\d+)/?$", c) for c in caminhos)
    return list(dict.fromkeys(a[1] for a in achados if a))


def ler_pagina(html: str) -> list[Oferta]:
    sopa = BeautifulSoup(html, "html.parser")
    datas = ler_datas(" ".join(
        t for t in sopa.find_all(string=re.compile("Validade", re.IGNORECASE))
    ))
    ate = max(datas) if datas else None
    ofertas = []
    for numero in sopa.select(".price .number"):
        linha = numero.find_parent(class_="row")
        nome_el = linha.select_one(".text .name") if linha else None
        preco = ler_preco(numero.get_text())
        if not nome_el or preco is None:
            continue
        unidade_el = linha.select_one(".price .unity")
        nome = re.sub(r"\s+cada$", "", limpar(nome_el.get_text(" ")), flags=re.IGNORECASE)
        unidade = unidade_el.get_text() if unidade_el else ""
        ofertas.append(Oferta(
            nome=nome,
            preco=preco,
            unidade="kg" if eh_por_kg(nome, unidade) else "un",
            valido_ate=ate,
        ))
    return ofertas


def coletar(http: httpx.Client, hoje: date) -> Coleta:
    ids = categorias(baixar_texto(http, f"{SITE}/produtos"))
    if not ids:
        raise ErroColeta("O site do Guanabara mudou e não achei as categorias.")
    coleta, falhas = Coleta(), 0
    for id_ in ids:
        try:
            coleta.ofertas += ler_pagina(baixar_texto(http, f"{SITE}/produtos/{id_}"))
        except ErroColeta:
            falhas += 1
    if falhas:
        coleta.avisos.append(f"{falhas} de {len(ids)} categorias não abriram.")
    return coleta
