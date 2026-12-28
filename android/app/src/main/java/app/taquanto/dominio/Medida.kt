package app.taquanto.dominio

/** Tamanho da embalagem, sempre em quilos, litros ou unidades. */
data class Medida(val quantidade: Double, val tipo: Tipo) {

    enum class Tipo(val sufixo: String) { PESO("kg"), VOLUME("L"), UNIDADE("un") }

    /** Texto curto para os filtros: "5 kg", "500 g", "1,5 L", "20 un". */
    val rotulo: String
        get() = when {
            tipo == Tipo.UNIDADE -> "${numero(quantidade)} un"
            quantidade >= 1 -> "${numero(quantidade)} ${tipo.sufixo}"
            tipo == Tipo.PESO -> "${numero(quantidade * 1000)} g"
            else -> "${numero(quantidade * 1000)} ml"
        }

    companion object {
        private const val UNIDADES = "un|und|unid|unids|unidades?|rolos?|latas?|garrafas?|ovos"
        private val tamanho = Regex(
            """(?<![\p{L}\d.,])(\d+(?:[.,]\d+)?)\s*(kg|gr|g|ml|lts?|litros?|l)(?![\p{L}\d])""",
            RegexOption.IGNORE_CASE,
        )
        private val vezes = Regex("""(?<!\d)(\d{1,2})\s*x\s*\d""", RegexOption.IGNORE_CASE)
        private val pacote = Regex(
            """c/\s*(\d{1,3})(?![\d,.]|\s*(?:kg|g|ml|l)\b)|(?<![\d.,])(\d{1,3})\s*(?:$UNIDADES)\b""",
            RegexOption.IGNORE_CASE,
        )

        fun ler(nome: String): Medida? {
            // "12x350ml": separa o 12 para o tamanho não se perder grudado no x.
            val multiplicador = vezes.find(nome)?.groupValues?.get(1)?.toInt()
            val texto = if (multiplicador == null) nome else nome.replace(Regex("""(\d)\s*[xX]\s*(?=\d)"""), "$1 x ")
            val tamanhos = tamanho.findAll(texto).mapNotNull(::converter).distinct().toList()
            val unidades = multiplicador
                ?: pacote.find(texto)?.let { m -> m.groupValues.drop(1).first { it.isNotEmpty() }.toInt() }
                    ?.takeIf { it > 0 }

            val base = when {
                tamanhos.size == 1 -> tamanhos.single()
                // "Leve 280g pague 252g": quem compra leva o maior.
                tamanhos.size == 2 && texto.contains("leve", ignoreCase = true) &&
                    tamanhos[0].tipo == tamanhos[1].tipo -> tamanhos.maxBy { it.quantidade }
                // "90g/100g" ou nada: melhor não calcular do que calcular errado.
                tamanhos.isNotEmpty() -> return null
                else -> return unidades?.let { Medida(it.toDouble(), Tipo.UNIDADE) }
            }
            return if (unidades == null) base else base.copy(quantidade = base.quantidade * unidades)
        }

        private fun converter(achado: MatchResult): Medida? {
            val valor = achado.groupValues[1].replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 } ?: return null
            return when (achado.groupValues[2].lowercase()) {
                "kg" -> Medida(valor, Tipo.PESO)
                "g", "gr" -> Medida(valor / 1000, Tipo.PESO)
                "ml" -> Medida(valor / 1000, Tipo.VOLUME)
                else -> Medida(valor, Tipo.VOLUME)
            }
        }

        private fun numero(valor: Double): String {
            val arredondado = Math.round(valor * 100) / 100.0
            return if (arredondado % 1.0 == 0.0) arredondado.toLong().toString()
            else arredondado.toString().replace('.', ',')
        }
    }
}
