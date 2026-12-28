"""Coordena as coletas: uma por vez, em uma única thread, com agenda diária."""

import hashlib
import logging
import queue
import threading
from datetime import date, datetime, timedelta
from zoneinfo import ZoneInfo

import httpx

from .banco import Banco
from .coletores import armazem_do_grao, dom, guanabara, rede_economia
from .config import Config
from .leitor import LeitorDeEncarte
from .modelos import MERCADOS, Coleta, ErroColeta

log = logging.getLogger(__name__)
_ESPERA_POR_ENVIO = "Compartilhe um encarte com o app para ver as ofertas."


def _fonte_do_envio(arquivos: list[bytes]) -> str:
    """O mesmo encarte enviado de novo substitui o anterior em vez de duplicar."""
    marcas = sorted(hashlib.sha256(a).hexdigest() for a in arquivos)
    return "envio:" + hashlib.sha256("".join(marcas).encode()).hexdigest()


class Central:
    def __init__(self, config: Config, banco: Banco, http: httpx.Client, coletores: dict | None = None):
        self._config, self._banco = config, banco
        self._fuso = ZoneInfo(config.fuso)
        self.leitor = LeitorDeEncarte(config, banco, http)
        self._coletores = coletores if coletores is not None else {
            "guanabara": lambda hoje: guanabara.coletar(http, hoje),
            "dom": lambda hoje: dom.coletar(http, self.leitor, config.dom_loja, hoje),
            "rede_economia": lambda hoje: rede_economia.coletar(http, self.leitor, hoje),
            "armazem_do_grao": armazem_do_grao.coletar,
        }
        self._fila: queue.Queue = queue.Queue()
        self._na_fila: set[str] = set()
        self._trava = threading.Lock()
        self._parar = threading.Event()

    def agora(self) -> datetime:
        return datetime.now(self._fuso)

    def hoje(self) -> date:
        return self.agora().date()

    # --- Fila -----------------------------------------------------------------

    def pedir_atualizacao(self, mercado: str | None = None) -> list[str]:
        """Põe mercados na fila. Pedido repetido não entra duas vezes."""
        pedidos = [mercado] if mercado else list(self._coletores)
        aceitos = []
        for id_ in pedidos:
            with self._trava:
                if id_ not in self._coletores or id_ in self._na_fila:
                    continue
                self._na_fila.add(id_)
            self._marcar_ocupado(id_)
            self._fila.put(("site", id_, None))
            aceitos.append(id_)
        return aceitos

    def receber_encarte(self, mercado: str, arquivos: list[bytes]) -> None:
        self._marcar_ocupado(mercado, "Lendo o encarte enviado.")
        self._fila.put(("envio", mercado, arquivos))

    def _marcar_ocupado(self, mercado: str, mensagem: str = "Buscando ofertas.") -> None:
        self._banco.marcar(mercado, "atualizando", mensagem)

    # --- Trabalho -------------------------------------------------------------

    def processar_um(self, espera: float | None = None) -> bool:
        try:
            tipo, mercado, arquivos = self._fila.get(timeout=espera) if espera else self._fila.get_nowait()
        except queue.Empty:
            return False
        try:
            hoje = self.hoje()
            if tipo == "site":
                with self._trava:
                    self._na_fila.discard(mercado)
                coleta, fonte = self._coletores[mercado](hoje), "site"
            else:
                coleta, fonte = self.leitor.ler(arquivos, hoje), _fonte_do_envio(arquivos)
            self._guardar(mercado, fonte, coleta, hoje)
        except ErroColeta as erro:
            log.warning("%s: %s", mercado, erro)
            self._banco.marcar(mercado, "erro", str(erro))
        except Exception:
            log.exception("Erro inesperado em %s", mercado)
            self._banco.marcar(mercado, "erro", "Erro inesperado. Veja os logs do servidor.")
        return True

    def _guardar(self, mercado: str, fonte: str, coleta: Coleta, hoje: date) -> None:
        vigentes = [o for o in coleta.ofertas if not o.valido_ate or o.valido_ate >= hoje.isoformat()]
        if not vigentes:
            raise ErroColeta(
                "O encarte encontrado já venceu." if coleta.ofertas else "Nenhuma oferta encontrada.")
        total = self._banco.substituir(mercado, fonte, vigentes, hoje)
        estado = "parcial" if coleta.avisos else "ok"
        avisos = list(coleta.avisos)
        # Encarte publicado na véspera: sem isto o app mostraria "Sem ofertas" sem dizer por quê.
        inicio = min(o.valido_de or "" for o in vigentes)
        if inicio > hoje.isoformat():
            avisos.append(f"As ofertas novas começam a valer em {inicio[8:]}/{inicio[5:7]}.")
        self._banco.marcar(mercado, estado, " ".join(avisos), self.agora())
        log.info("%s: %s ofertas (%s)", mercado, total, estado)

    # --- Agenda ---------------------------------------------------------------

    def proxima_coleta(self, agora: datetime) -> datetime:
        for dias in (0, 1):
            for hora, minuto in self._config.horarios:
                quando = (agora + timedelta(days=dias)).replace(
                    hour=hora, minute=minuto, second=0, microsecond=0)
                if quando > agora:
                    return quando
        raise AssertionError("HORARIOS vazio")

    def iniciar(self) -> None:
        situacoes = self._banco.situacoes()
        for id_ in MERCADOS:
            if situacoes.get(id_, {}).get("estado") == "atualizando":
                self._banco.marcar(id_, "erro", "A última leitura foi interrompida.")
        self.pedir_atualizacao()
        threading.Thread(target=self._trabalhar, name="coleta", daemon=True).start()

    def parar(self) -> None:
        self._parar.set()

    def _trabalhar(self) -> None:
        proxima = self.proxima_coleta(self.agora())
        while not self._parar.is_set():
            self.processar_um(espera=5)
            if self.agora() >= proxima:
                self._banco.limpar_vencidas(self.hoje())
                self.pedir_atualizacao()
                proxima = self.proxima_coleta(self.agora())

    # --- Leitura --------------------------------------------------------------

    def retrato(self) -> dict:
        """Tudo o que o app precisa, em uma resposta só, para funcionar sem internet."""
        ofertas, situacoes = self._banco.vigentes(self.hoje()), self._banco.situacoes()
        totais: dict[str, int] = {}
        for o in ofertas:
            totais[o["mercado"]] = totais.get(o["mercado"], 0) + 1
        mercados = []
        for m in MERCADOS.values():
            s = situacoes.get(m.id, {})
            total = totais.get(m.id, 0)
            mensagem = s.get("mensagem", "")
            if not m.automatico and not total and not mensagem:
                mensagem = _ESPERA_POR_ENVIO
            mercados.append({
                "id": m.id, "nome": m.nome, "site": m.site, "automatico": m.automatico,
                "observacao": m.observacao, "total": total, "estado": s.get("estado", "vazio"),
                "mensagem": mensagem, "atualizado_em": s.get("atualizado_em"),
            })
        return {
            "gerado_em": self.agora().isoformat(timespec="seconds"),
            "mercados": mercados,
            "ofertas": ofertas,
        }
