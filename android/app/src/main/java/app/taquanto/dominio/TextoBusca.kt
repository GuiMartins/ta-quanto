package app.taquanto.dominio

import java.text.Normalizer

/** Deixa nomes de encarte e buscas na mesma forma: sem acento, sem caixa, sem plural. */
internal object TextoBusca {
    private val acentos = Regex("\\p{Mn}+")
    private val decimal = Regex("""(\d)[.,](\d)""")
    private val numeroUnidade = Regex("""(\d)\s+(kg|g|ml|l|un)\b""")
    private val separadores = Regex("[^a-z0-9]+")
    private val ligacoes = setOf("de", "da", "do", "das", "dos", "e", "com", "em", "a", "o", "ao", "para")

    /** Abreviações que os encartes usam para caber no espaço. */
    private val abreviacoes = mapOf(
        "bisc" to "biscoito", "refrig" to "refrigerante", "refri" to "refrigerante",
        "choc" to "chocolate", "marg" to "margarina", "mac" to "macarrao", "cerv" to "cerveja",
        "sab" to "sabao", "det" to "detergente", "amac" to "amaciante", "fgo" to "frango",
        "bov" to "bovino", "ling" to "linguica", "beb" to "bebida", "desn" to "desnatado",
        "integ" to "integral", "bisnag" to "bisnaguinha", "acuc" to "acucar",
        "iog" to "iogurte", "muss" to "mussarela", "vh" to "vinho", "espum" to "espumante",
        "cong" to "congelado", "parm" to "parmesao", "ral" to "ralado", "req" to "requeijao",
        "sorv" to "sorvete", "sh" to "shampoo", "temp" to "temperado", "cr" to "creme",
    )

    /** Grafias diferentes da mesma palavra, no encarte ou na busca. */
    private val grafias = mapOf("mucarela" to "mussarela", "muzzarela" to "mussarela", "xampu" to "shampoo")

    fun palavras(texto: String, expandir: Boolean = false): List<String> =
        Normalizer.normalize(texto.lowercase(), Normalizer.Form.NFD)
            .replace(acentos, "")
            .replace(decimal, "$1p$2") // "1,5l" vira uma palavra só
            .replace(numeroUnidade, "$1$2")
            .split(separadores)
            .filter { it.isNotEmpty() && it !in ligacoes }
            .map { palavra -> singular(if (expandir) abreviacoes[palavra] ?: palavra else palavra) }
            .map { palavra -> grafias[palavra] ?: palavra }

    private fun singular(palavra: String): String = when {
        palavra == "paes" -> "pao"
        palavra.length < 5 || palavra.any(Char::isDigit) -> palavra
        palavra.endsWith("oes") -> palavra.dropLast(3) + "ao"
        palavra.endsWith("s") && !palavra.endsWith("ss") -> palavra.dropLast(1)
        else -> palavra
    }

    fun combina(buscada: String, palavra: String): Boolean =
        // Tamanho precisa bater inteiro: "5kg" não é "15kg", e "1l" não é "1litro de..."
        if (buscada.first().isDigit()) palavra == buscada || (buscada.all(Char::isDigit) && palavra.startsWith(buscada))
        else palavra.startsWith(buscada)

    /** Aceita um erro de digitação em palavras compridas. */
    fun parecida(buscada: String, palavra: String): Boolean {
        if (buscada.length < 5 || buscada.any(Char::isDigit)) return combina(buscada, palavra)
        return (buscada.length - 1..buscada.length + 1).any { corte ->
            corte <= palavra.length && umErroNoMaximo(buscada, palavra.take(corte))
        }
    }

    private fun umErroNoMaximo(a: String, b: String): Boolean {
        var i = 0
        while (i < a.length && i < b.length && a[i] == b[i]) i++
        val restoA = a.substring(i)
        val restoB = b.substring(i)
        return restoA.drop(1) == restoB.drop(1) || restoA.drop(1) == restoB || restoA == restoB.drop(1) ||
            // letras vizinhas trocadas: "arorz"
            (restoA.length >= 2 && restoB.length >= 2 && restoA[0] == restoB[1] &&
                restoA[1] == restoB[0] && restoA.drop(2) == restoB.drop(2))
    }
}
