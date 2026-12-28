package app.taquanto.dominio

import java.text.Normalizer

/** Diz de qual mercado é uma imagem, pelo texto dela. Na dúvida responde null e a imagem não sai do celular. */
object ReconhecedorDeEncarte {
    private val marcas = mapOf(
        "serra_azul" to listOf("serraazul", "clubeazul"),
        "armazem_do_grao" to listOf("armazemdograo", "clubearmazem"),
    )

    /** Nota fiscal e comprovante têm nome do mercado e preços, mas são pessoais. */
    private val pessoais = listOf(
        "cnpj", "cupomfiscal", "notafiscal", "nfce", "danfe", "comprovante", "consumidor", "chavedeacesso",
    )
    private val preco = Regex("""\d{1,3}\s?[,.]\s?\d{2}(?!\d)""")
    private val acentos = Regex("\\p{Mn}+")
    private val naoLetras = Regex("[^a-z]+")
    private const val PRECOS_MINIMOS = 3

    fun mercado(texto: String): String? {
        val letras = Normalizer.normalize(texto.lowercase(), Normalizer.Form.NFD)
            .replace(acentos, "").replace(naoLetras, "")
        if ("oferta" !in letras || pessoais.any { it in letras }) return null
        if (preco.findAll(texto).take(PRECOS_MINIMOS).count() < PRECOS_MINIMOS) return null
        return marcas.entries.singleOrNull { (_, nomes) -> nomes.any { it in letras } }?.key
    }
}
