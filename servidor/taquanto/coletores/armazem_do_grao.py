"""Armazém do Grão: página de ofertas da loja online, aberta em um navegador.

A página mostra 20 ofertas por vez, então o coletor passa por cada departamento.
O navegador se identifica normalmente: se o site recusar, a coleta para e o app
avisa, sem tentar contornar.
"""

import logging
import re
from datetime import date

from bs4 import BeautifulSoup
from playwright.sync_api import Error as ErroNavegador
from playwright.sync_api import Page, sync_playwright

from ..modelos import Coleta, ErroColeta, Oferta
from ..texto import eh_por_kg, ler_preco, limpar

log = logging.getLogger(__name__)
PAGINA = "https://www.armazemdograo.com.br/ofertas"
_CARTAO = "vip-card-produto"
_CONTAGEM = re.compile(r"^(.+?) \((\d+)\)$")


def ler_cartoes(html: str) -> list[Oferta]:
    ofertas = []
    for cartao in BeautifulSoup(html, "html.parser").select(_CARTAO):
        nome_el = cartao.select_one("[data-cy=produto-descricao]")
        preco_el = cartao.select_one("[data-cy=preco]")
        preco = ler_preco(preco_el.get_text()) if preco_el else None
        if not nome_el or preco is None:
            continue
        nome = limpar(nome_el.get_text())
        unidade_el = cartao.select_one("[data-cy=unidade]")
        unidade = unidade_el.get_text().strip(" /") if unidade_el else ""
        antigo_el = cartao.select_one("[data-cy^=preco-an]")
        antigo = ler_preco(antigo_el.get_text()) if antigo_el else None
        antigo = antigo if antigo and antigo > preco else None
        do_clube = "clube armazém" in cartao.get_text(" ").lower()
        com_os_dois = do_clube and antigo is not None
        ofertas.append(Oferta(
            nome=nome,
            preco=antigo if com_os_dois else preco,
            preco_clube=preco if com_os_dois else None,
            preco_antigo=None if com_os_dois else antigo,
            unidade="kg" if eh_por_kg(nome, unidade) else "un",
            condicao="Só no Clube Armazém" if do_clube and not com_os_dois else "",
        ))
    return ofertas


def _total(page: Page) -> int:
    achado = re.search(r"(\d+) Produtos?", page.inner_text("body"))
    return int(achado[1]) if achado else 0


def _departamentos(page: Page) -> list[str]:
    """Rótulos como "Mercearia (62)" da caixa Departamentos, a primeira da lateral."""
    return page.evaluate(
        """() => {
          const titulo = [...document.querySelectorAll('article *')]
            .find(e => !e.children.length && e.textContent.trim() === 'Departamentos');
          let caixa = titulo;
          while (caixa && !caixa.querySelector('label')) caixa = caixa.parentElement;
          return caixa ? [...caixa.querySelectorAll('label')].map(l => l.innerText.trim()) : [];
        }"""
    )


def _expandir_departamentos(page: Page) -> None:
    """A caixa começa com 5 departamentos; o resto aparece no primeiro "Ver mais"."""
    ver_mais = page.locator("article").get_by_text("Ver mais", exact=True)
    if ver_mais.count():
        ver_mais.first.click(timeout=5_000)
        page.wait_for_timeout(300)


def _abrir_departamento(page: Page, rotulo: str, pausa_ms: int) -> list[Oferta]:
    if rotulo not in _departamentos(page):
        _expandir_departamentos(page)
    texto = re.compile(rf"^\s*{re.escape(rotulo)}\s*$")
    page.locator("article label").filter(has_text=texto).first.click(timeout=8_000)
    page.wait_for_timeout(pausa_ms)
    ofertas = ler_cartoes(page.content())
    page.get_by_text("Limpar Filtros").first.click(timeout=8_000)
    page.wait_for_timeout(pausa_ms)
    return ofertas


def _percorrer(page: Page, pausa_ms: int) -> tuple[list[Oferta], int]:
    page.wait_for_selector(f"{_CARTAO} [data-cy=preco]", timeout=45_000)
    page.wait_for_timeout(pausa_ms)
    total, ofertas = _total(page), ler_cartoes(page.content())
    if total <= len(ofertas):
        return ofertas, total
    try:
        _expandir_departamentos(page)
        for rotulo in _departamentos(page):
            if _CONTAGEM.match(rotulo):
                ofertas += _abrir_departamento(page, rotulo, pausa_ms)
    except ErroNavegador as erro:
        # O que já foi lido continua valendo; o app mostra que a coleta foi parcial.
        log.warning("Parei no meio dos departamentos: %s", erro)
    return ofertas, total


def coletar(hoje: date, pagina: str = PAGINA, pausa_ms: int = 2500) -> Coleta:
    try:
        with sync_playwright() as p:
            navegador = p.chromium.launch()
            try:
                page = navegador.new_page(locale="pt-BR", viewport={"width": 1280, "height": 900})
                resposta = page.goto(pagina, wait_until="domcontentloaded", timeout=60_000)
                if resposta and resposta.status in (401, 403, 429):
                    raise ErroColeta(
                        "O site do Armazém do Grão recusou o acesso automático. "
                        "Compartilhe o encarte com o app.")
                ofertas, total = _percorrer(page, pausa_ms)
            finally:
                navegador.close()
    except ErroNavegador as erro:
        raise ErroColeta("A página de ofertas do Armazém do Grão não abriu.") from erro
    unicas = list(dict.fromkeys(ofertas))
    avisos = [f"{len(unicas)} de {total} ofertas do site."] if total > len(unicas) else []
    return Coleta(unicas, avisos)
