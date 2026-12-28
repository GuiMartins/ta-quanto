"""Dom Atacadista: encarte da loja em imagens (IA) + ofertas do clube Meu Dom em texto."""

import json
from datetime import date, datetime
from urllib.parse import quote

import httpx
from bs4 import BeautifulSoup

from ..leitor import LeitorDeEncarte
from ..modelos import Coleta, ErroColeta, Oferta
from ..rede import baixar, baixar_texto
from ..texto import eh_por_kg, ler_preco, limpar

SITE = "https://domatacadista.net"


def dados_da_pagina(html: str) -> dict:
    bloco = BeautifulSoup(html, "html.parser").find("script", id="__NEXT_DATA__")
    try:
        return json.loads(bloco.string)["props"]["pageProps"]
    except (AttributeError, TypeError, KeyError, ValueError) as erro:
        raise ErroColeta("O site do Dom mudou e não consegui ler a página.") from erro


def paginas_por_encarte(dados: dict) -> list[list[str]]:
    """Uma lista de imagens por encarte. A loja publica vários, cada um com a sua validade."""
    vistas, grupos = set(), []
    for encarte in (dados.get("store") or {}).get("encartes") or []:
        urls = []
        for pagina in encarte.get("pages") or []:
            url = pagina.get("url")
            if url and url.startswith("https://") and url not in vistas:
                vistas.add(url)
                urls.append(url)
        if urls:
            grupos.append(urls)
    return grupos


def ofertas_do_clube(dados: dict) -> list[Oferta]:
    saida = []
    for o in dados.get("offers") or []:
        nome = limpar(o.get("description") or (o.get("product") or {}).get("name") or "")
        clube, normal = ler_preco(o.get("price") or ""), ler_preco(o.get("oldPrice") or "")
        if not nome or clube is None:
            continue
        tem_normal = normal is not None and normal > clube
        saida.append(Oferta(
            nome=nome,
            preco=normal if tem_normal else clube,
            preco_clube=clube if tem_normal else None,
            unidade="kg" if eh_por_kg(nome, o.get("measureUnit") or "") else "un",
            condicao="" if tem_normal else "Só no clube Meu Dom",
            valido_de=_dia(o.get("publishedIn")),
            valido_ate=_dia(o.get("unpublishedIn")),
        ))
    return saida


def _dia(instante: str | None) -> str | None:
    """O site grava o horário de Brasília com "Z" no fim, então vale a data escrita."""
    try:
        return datetime.fromisoformat((instante or "").replace("Z", "+00:00")).date().isoformat()
    except ValueError:
        return None


def _ler_encartes(
    http: httpx.Client, leitor: LeitorDeEncarte, grupos: list[list[str]], hoje: date
) -> tuple[list[Coleta], list[str]]:
    """Lê um encarte por vez, para a validade da capa de um não valer para outro."""
    lidas, falhas = [], []
    for urls in grupos:
        try:
            lidas.append(leitor.ler([baixar(http, u, pausa=0.3) for u in urls], hoje))
        except ErroColeta as erro:
            falhas.append(str(erro))
    return lidas, falhas


def coletar(http: httpx.Client, leitor: LeitorDeEncarte, loja: str, hoje: date) -> Coleta:
    coleta = Coleta()
    try:
        coleta.ofertas += ofertas_do_clube(
            dados_da_pagina(baixar_texto(http, f"{SITE}/ofertas-meu-dom")))
    except ErroColeta as erro:
        coleta.avisos.append(f"Clube Meu Dom: {erro}")
    try:
        dados = dados_da_pagina(
            baixar_texto(http, f"{SITE}/encartes/lojas/{quote(loja, safe='%')}"))
        grupos = paginas_por_encarte(dados)
        if not grupos:
            raise ErroColeta(f'A loja "{loja}" não tem encarte publicado agora.')
        lidas, falhas = _ler_encartes(http, leitor, grupos, hoje)
        if not lidas:
            raise ErroColeta(falhas[0])
        for lida in lidas:
            coleta.ofertas += lida.ofertas
            coleta.avisos += lida.avisos
        coleta.avisos += [f"Encarte: {falha}" for falha in dict.fromkeys(falhas)]
    except ErroColeta as erro:
        if not coleta.ofertas:
            raise
        coleta.avisos.append(f"Encarte: {erro}")
    return coleta
