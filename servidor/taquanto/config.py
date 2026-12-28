"""Configuração por variáveis de ambiente. Nenhuma chave fica no código."""

import os
from dataclasses import dataclass, field
from pathlib import Path


def _texto(nome: str, padrao: str = "") -> str:
    return os.environ.get(nome, "").strip() or padrao


def _horarios(valor: str) -> tuple[tuple[int, int], ...]:
    saida = []
    for parte in valor.split(","):
        hora, _, minuto = parte.strip().partition(":")
        h, m = int(hora), int(minuto or 0)
        if not (0 <= h <= 23 and 0 <= m <= 59):
            raise ValueError(f"HORARIOS inválido: {parte!r}. Use o formato 06:30,13:00")
        saida.append((h, m))
    return tuple(sorted(saida))


@dataclass(frozen=True)
class Config:
    pasta_dados: Path = field(default_factory=lambda: Path(_texto("PASTA_DADOS", "/dados")))
    token: str = field(default_factory=lambda: _texto("API_TOKEN"))
    fuso: str = field(default_factory=lambda: _texto("TZ", "America/Sao_Paulo"))
    horarios: tuple = field(default_factory=lambda: _horarios(_texto("HORARIOS", "06:30,13:00")))
    # O Dom publica um encarte por loja. É o final do endereço em
    # domatacadista.net/encartes/lojas/<loja>.
    dom_loja: str = field(default_factory=lambda: _texto("DOM_LOJA", "teresopolis"))
    # Token de "claude setup-token": usa a assinatura do Claude, sem cobrança por uso.
    plano_token: str = field(default_factory=lambda: _texto("CLAUDE_CODE_OAUTH_TOKEN"))
    gemini_chave: str = field(default_factory=lambda: _texto("GEMINI_API_KEY"))
    gemini_modelo: str = field(default_factory=lambda: _texto("GEMINI_MODELO", "gemini-3.8-flash"))
    claude_chave: str = field(default_factory=lambda: _texto("ANTHROPIC_API_KEY"))
    claude_modelo: str = field(default_factory=lambda: _texto("CLAUDE_MODELO", "claude-sonnet-5-6"))
