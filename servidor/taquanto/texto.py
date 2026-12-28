"""Leitura de preços, datas e unidades escritos em português."""

import re
import unicodedata
from datetime import date

_PRECO = re.compile(r"(\d{1,3}(?:\.\d{3})+|\d+),(\d{2})(?!\d)")
_DATA = re.compile(r"\b(\d{1,2})/(\d{1,2})/(\d{4})\b")
PRECO_MAXIMO = 20_000


def ler_preco(texto: str) -> float | None:
    achado = _PRECO.search(texto or "")
    if not achado:
        return None
    valor = float(f"{achado[1].replace('.', '')}.{achado[2]}")
    return valor if 0 < valor < PRECO_MAXIMO else None


def ler_datas(texto: str) -> list[str]:
    datas = []
    for dia, mes, ano in _DATA.findall(texto or ""):
        try:
            datas.append(date(int(ano), int(mes), int(dia)).isoformat())
        except ValueError:
            continue
    return datas


def limpar(texto: str) -> str:
    return re.sub(r"\s+", " ", texto or "").strip()


def chave(texto: str) -> str:
    """Forma sem acento e sem caixa, para comparar nomes."""
    sem_acento = unicodedata.normalize("NFKD", texto).encode("ascii", "ignore").decode()
    return re.sub(r"[^a-z0-9]+", " ", sem_acento.lower()).strip()


def eh_por_kg(nome: str, unidade: str = "") -> bool:
    """"Alcatra kg" é vendido por quilo; "Arroz 5kg" não é."""
    if chave(unidade) in {"kg", "quilo", "o kg", "o quilo", "por kg"}:
        return True
    # "kg" solto no fim do nome, sem número antes. Pode vir seguido de "(peça)".
    return bool(re.search(
        r"(?<![\d.,])(?<![\d.,] )\bkg\.?\s*(?:\([^)]*\))?$", nome.strip(), re.IGNORECASE))
