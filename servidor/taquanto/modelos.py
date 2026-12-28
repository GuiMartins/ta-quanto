"""Tipos usados por todo o servidor."""

from dataclasses import dataclass, field


@dataclass(frozen=True)
class Mercado:
    id: str
    nome: str
    site: str
    automatico: bool
    observacao: str = ""


MERCADOS: dict[str, Mercado] = {
    m.id: m
    for m in (
        Mercado("guanabara", "Guanabara", "https://www.supermercadosguanabara.com.br/encarte", True),
        Mercado("dom", "Dom Atacadista", "https://domatacadista.net/hub-encartes", True),
        Mercado(
            "serra_azul",
            "Serra Azul",
            "https://linktr.ee/rededesupermercadoserraazul",
            False,
            "Divulga as ofertas só por WhatsApp e redes sociais. Compartilhe o encarte com o app.",
        ),
        Mercado("rede_economia", "Rede Economia", "https://www.redeconomia.com.br/encartes/", True),
        Mercado(
            "armazem_do_grao",
            "Armazém do Grão",
            "https://www.armazemdograo.com.br/ofertas",
            True,
            "Preços da loja online. Na loja física podem ser diferentes.",
        ),
    )
}


@dataclass(frozen=True)
class Oferta:
    nome: str
    preco: float
    preco_clube: float | None = None
    preco_antigo: float | None = None
    unidade: str = "un"  # "un" ou "kg"
    condicao: str = ""
    valido_de: str | None = None  # AAAA-MM-DD
    valido_ate: str | None = None


@dataclass
class Coleta:
    """Resultado de um coletor. `avisos` preenchido significa coleta parcial."""

    ofertas: list[Oferta] = field(default_factory=list)
    avisos: list[str] = field(default_factory=list)


class ErroColeta(Exception):
    """Falha esperada, com mensagem que pode aparecer para a pessoa no app."""


class FonteIndisponivel(ErroColeta):
    """Falha que se repetiria nas próximas páginas, como cota esgotada ou chave recusada."""
