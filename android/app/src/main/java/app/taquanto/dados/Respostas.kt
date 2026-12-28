package app.taquanto.dados

import app.taquanto.dominio.Mercado
import app.taquanto.dominio.Oferta
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Tudo o que o servidor sabe agora. O app guarda uma cópia e busca nela, mesmo sem internet. */
@Serializable
data class RetratoJson(
    @SerialName("gerado_em") val geradoEm: String,
    val mercados: List<MercadoJson>,
    val ofertas: List<OfertaJson>,
)

@Serializable
data class MercadoJson(
    val id: String,
    val nome: String,
    val automatico: Boolean = true,
    val observacao: String = "",
    val total: Int = 0,
    val estado: String = "vazio",
    val mensagem: String = "",
    @SerialName("atualizado_em") val atualizadoEm: String? = null,
)

@Serializable
data class OfertaJson(
    val id: Long,
    val mercado: String,
    val nome: String,
    val preco: Double,
    @SerialName("preco_clube") val precoClube: Double? = null,
    @SerialName("preco_antigo") val precoAntigo: Double? = null,
    val unidade: String = "un",
    val condicao: String = "",
    @SerialName("valido_ate") val validoAte: String? = null,
)

@Serializable
data class ErroJson(val detail: String = "")

data class Retrato(val geradoEm: String, val mercados: List<Mercado>, val ofertas: List<Oferta>) {
    val atualizando: Boolean get() = mercados.any { it.estado == Mercado.Estado.ATUALIZANDO }
}

fun RetratoJson.paraDominio() = Retrato(
    geradoEm = geradoEm,
    mercados = mercados.map { m ->
        Mercado(
            id = m.id,
            nome = m.nome,
            automatico = m.automatico,
            observacao = m.observacao,
            total = m.total,
            estado = Mercado.Estado.entries.find { it.name.equals(m.estado, ignoreCase = true) }
                ?: Mercado.Estado.VAZIO,
            mensagem = m.mensagem,
            atualizadoEm = m.atualizadoEm,
        )
    },
    ofertas = ofertas.map { o ->
        Oferta(
            id = o.id,
            mercadoId = o.mercado,
            nome = o.nome,
            preco = o.preco,
            precoClube = o.precoClube,
            precoAntigo = o.precoAntigo,
            porKg = o.unidade == "kg",
            condicao = o.condicao,
            validoAte = o.validoAte,
        )
    },
)
