"""Armazenamento em SQLite."""

import json
import sqlite3
import threading
from datetime import date, datetime, timedelta
from pathlib import Path

from .modelos import Oferta
from .texto import chave

_ESQUEMA = """
CREATE TABLE IF NOT EXISTS oferta (
    id INTEGER PRIMARY KEY,
    mercado TEXT NOT NULL,
    fonte TEXT NOT NULL,
    nome TEXT NOT NULL,
    preco REAL NOT NULL,
    preco_clube REAL,
    preco_antigo REAL,
    unidade TEXT NOT NULL,
    condicao TEXT NOT NULL,
    valido_de TEXT,
    valido_ate TEXT NOT NULL
);
CREATE INDEX IF NOT EXISTS oferta_mercado ON oferta (mercado, fonte);
CREATE TABLE IF NOT EXISTS situacao (
    mercado TEXT PRIMARY KEY,
    estado TEXT NOT NULL,
    mensagem TEXT NOT NULL,
    atualizado_em TEXT
);
CREATE TABLE IF NOT EXISTS pagina_lida (
    hash TEXT PRIMARY KEY,
    resultado TEXT NOT NULL,
    lida_em TEXT NOT NULL
);
"""

# Quando o encarte não diz a validade, a oferta some depois deste prazo.
DIAS_SEM_VALIDADE = 7


class Banco:
    def __init__(self, arquivo: Path | str):
        self._trava = threading.Lock()
        self._con = sqlite3.connect(str(arquivo), check_same_thread=False)
        self._con.row_factory = sqlite3.Row
        self._con.execute("PRAGMA journal_mode=WAL")
        self._con.executescript(_ESQUEMA)

    def fechar(self) -> None:
        self._con.close()

    def substituir(self, mercado: str, fonte: str, ofertas: list[Oferta], hoje: date) -> int:
        """Troca as ofertas de uma fonte de uma vez. Quem lê nunca vê o meio do caminho."""
        padrao = (hoje + timedelta(days=DIAS_SEM_VALIDADE)).isoformat()
        vistas, linhas = set(), []
        for o in ofertas:
            marca = (chave(o.nome), o.preco, o.preco_clube)
            if marca in vistas:
                continue
            vistas.add(marca)
            linhas.append(
                (mercado, fonte, o.nome, o.preco, o.preco_clube, o.preco_antigo, o.unidade,
                 o.condicao, o.valido_de, o.valido_ate or padrao)
            )
        with self._trava, self._con:
            self._con.execute("DELETE FROM oferta WHERE mercado=? AND fonte=?", (mercado, fonte))
            self._con.executemany(
                "INSERT INTO oferta (mercado, fonte, nome, preco, preco_clube, preco_antigo,"
                " unidade, condicao, valido_de, valido_ate) VALUES (?,?,?,?,?,?,?,?,?,?)",
                linhas,
            )
        return len(linhas)

    def vigentes(self, hoje: date) -> list[dict]:
        dia = hoje.isoformat()
        with self._trava:
            linhas = self._con.execute(
                "SELECT id, mercado, nome, preco, preco_clube, preco_antigo, unidade, condicao,"
                " valido_de, valido_ate FROM oferta WHERE valido_ate >= ?"
                " AND (valido_de IS NULL OR valido_de <= ?) ORDER BY mercado, nome",
                (dia, dia),
            ).fetchall()
        # A mesma oferta pode vir do site e de um encarte enviado.
        unicas = {(l["mercado"], chave(l["nome"]), l["preco"]): dict(l) for l in linhas}
        return list(unicas.values())

    def limpar_vencidas(self, hoje: date) -> None:
        limite = (hoje - timedelta(days=120)).isoformat()
        with self._trava, self._con:
            self._con.execute("DELETE FROM oferta WHERE valido_ate < ?", (hoje.isoformat(),))
            self._con.execute("DELETE FROM pagina_lida WHERE lida_em < ?", (limite,))

    def marcar(self, mercado: str, estado: str, mensagem: str = "", quando: datetime | None = None):
        """`quando` só muda em coleta que deu certo; senão, fica a data da última boa."""
        with self._trava, self._con:
            self._con.execute(
                "INSERT INTO situacao (mercado, estado, mensagem, atualizado_em) VALUES (?,?,?,?)"
                " ON CONFLICT(mercado) DO UPDATE SET estado=excluded.estado,"
                " mensagem=excluded.mensagem,"
                " atualizado_em=COALESCE(excluded.atualizado_em, situacao.atualizado_em)",
                (mercado, estado, mensagem, quando.isoformat(timespec="seconds") if quando else None),
            )

    def situacoes(self) -> dict[str, dict]:
        with self._trava:
            return {l["mercado"]: dict(l) for l in self._con.execute("SELECT * FROM situacao")}

    def pagina(self, hash_: str) -> dict | None:
        with self._trava:
            linha = self._con.execute(
                "SELECT resultado FROM pagina_lida WHERE hash=?", (hash_,)
            ).fetchone()
        return json.loads(linha["resultado"]) if linha else None

    def guardar_pagina(self, hash_: str, resultado: dict, hoje: date) -> None:
        with self._trava, self._con:
            self._con.execute(
                "INSERT OR REPLACE INTO pagina_lida VALUES (?,?,?)",
                (hash_, json.dumps(resultado, ensure_ascii=False), hoje.isoformat()),
            )
