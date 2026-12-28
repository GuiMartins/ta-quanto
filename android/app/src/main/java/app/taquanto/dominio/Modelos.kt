package app.taquanto.dominio

data class Mercado(
    val id: String,
    val nome: String,
    val automatico: Boolean,
    val observacao: String,
    val total: Int,
    val estado: Estado,
    val mensagem: String,
    val atualizadoEm: String?,
) {
    enum class Estado { OK, PARCIAL, ATUALIZANDO, ERRO, VAZIO }
}

data class Oferta(
    val id: Long,
    val mercadoId: String,
    val nome: String,
    val preco: Double,
    val precoClube: Double? = null,
    val precoAntigo: Double? = null,
    val porKg: Boolean = false,
    val condicao: String = "",
    /** Data ISO (AAAA-MM-DD). */
    val validoAte: String? = null,
) {
    val medida: Medida? by lazy { if (porKg) Medida(1.0, Medida.Tipo.PESO) else Medida.ler(nome) }
    internal val palavras: List<String> by lazy { TextoBusca.palavras(nome, expandir = true) }

    fun precoPara(usarClube: Boolean): Double = if (usarClube) precoClube ?: preco else preco
}
