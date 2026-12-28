package app.taquanto.dominio

/** Um preço separado em reais e centavos, do jeito que a etiqueta mostra. */
data class PrecoPartes(val reais: String, val centavos: String)

object Formato {
    fun partes(valor: Double): PrecoPartes {
        val total = Math.round(valor * 100)
        val reais = (total / 100).toString().reversed().chunked(3).joinToString(".").reversed()
        return PrecoPartes(reais, (total % 100).toString().padStart(2, '0'))
    }

    fun reais(valor: Double): String = partes(valor).let { "R$ ${it.reais},${it.centavos}" }

    /** "2026-12-28" vira "28/12". */
    fun diaMes(iso: String): String =
        iso.take(10).split("-").takeIf { it.size == 3 }?.let { (_, mes, dia) -> "$dia/$mes" } ?: iso
}
