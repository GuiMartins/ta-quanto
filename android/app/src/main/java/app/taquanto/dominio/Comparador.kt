package app.taquanto.dominio

data class LinhaComparacao(
    val mercado: Mercado,
    val oferta: Oferta,
    /** O valor usado no ranking: preço da embalagem ou preço por kg/L/un. */
    val valor: Double,
    /** Quanto custa a mais que o primeiro lugar, na mesma base do ranking. */
    val diferenca: Double,
)

data class Comparacao(
    val linhas: List<LinhaComparacao>,
    val semOferta: List<Mercado>,
    val todas: List<Oferta>,
    /** Tamanhos presentes nos resultados, para o filtro. Vazio quando há um só. */
    val tamanhos: List<String>,
    /** Medida em que dá para comparar por unidade, ou null se não dá. */
    val porMedida: Medida.Tipo?,
    val ordenadoPorMedida: Boolean,
)

data class Criterios(
    val consulta: String,
    val usarClube: Boolean = false,
    val tamanho: String? = null,
    /** null deixa o app escolher: por kg/L quando os tamanhos são diferentes. */
    val porMedida: Boolean? = null,
)

object Comparador {
    private const val TAMANHOS_NO_FILTRO = 8

    fun comparar(ofertas: List<Oferta>, mercados: List<Mercado>, criterios: Criterios, hoje: String): Comparacao {
        val ativos = mercados.associateBy { it.id }
        val validas = ofertas.filter { it.mercadoId in ativos && (it.validoAte == null || it.validoAte >= hoje) }
        val achadas = buscar(validas, criterios.consulta)

        val tamanhos = achadas.mapNotNull { it.medida }
            .groupingBy { it.rotulo }.eachCount()
            .entries.sortedByDescending { it.value }
            .take(TAMANHOS_NO_FILTRO).map { it.key }
            .takeIf { it.size > 1 }.orEmpty()
        val filtradas = criterios.tamanho?.let { t -> achadas.filter { it.medida?.rotulo == t } } ?: achadas

        // Só compara por medida o que está na mesma medida; a mais comum manda.
        val tipo = filtradas.mapNotNull { it.medida?.tipo }
            .groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
        val tamanhosDiferentes = filtradas.mapNotNull { it.medida }.distinct().size > 1
        val porMedida = tipo != null && (criterios.porMedida ?: tamanhosDiferentes)

        fun valor(o: Oferta): Double? {
            val preco = o.precoPara(criterios.usarClube)
            if (!porMedida) return preco
            return o.medida?.takeIf { it.tipo == tipo }?.let { preco / it.quantidade }
        }

        val melhores = filtradas.groupBy { it.mercadoId }.mapNotNull { (id, doMercado) ->
            // Por medida, sem tamanho no nome não há como comparar; o mercado fica fora do ranking.
            doMercado.mapNotNull { o -> valor(o)?.let { o to it } }
                .minByOrNull { it.second }
                ?.let { (oferta, v) -> Triple(ativos.getValue(id), oferta, v) }
        }.sortedWith(compareBy({ it.third }, { it.first.nome }))
        val menor = melhores.firstOrNull()?.third ?: 0.0
        val comOferta = filtradas.mapTo(mutableSetOf()) { it.mercadoId }

        return Comparacao(
            linhas = melhores.map { (m, o, v) -> LinhaComparacao(m, o, v, v - menor) },
            semOferta = mercados.filter { it.id !in comOferta },
            todas = filtradas.sortedWith(
                compareBy({ valor(it) ?: Double.MAX_VALUE }, { it.precoPara(criterios.usarClube) }, { it.nome }),
            ),
            tamanhos = tamanhos,
            porMedida = tipo,
            ordenadoPorMedida = porMedida,
        )
    }

    /**
     * Todas as palavras precisam aparecer. Se houver produtos que começam pela palavra
     * buscada ("Arroz Camil"), eles ganham de quem só a menciona ("Bolinho de arroz").
     */
    internal fun buscar(ofertas: List<Oferta>, consulta: String): List<Oferta> {
        val termos = TextoBusca.palavras(consulta)
        if (termos.isEmpty()) return emptyList()
        return filtrar(ofertas, termos, TextoBusca::combina)
            .ifEmpty { filtrar(ofertas, termos, TextoBusca::parecida) }
    }

    private fun filtrar(ofertas: List<Oferta>, termos: List<String>, combina: (String, String) -> Boolean): List<Oferta> {
        val achadas = ofertas.filter { o -> termos.all { t -> o.palavras.any { combina(t, it) } } }
        val principais = achadas.filter { o -> o.palavras.firstOrNull()?.let { p -> termos.any { combina(it, p) } } == true }
        return principais.ifEmpty { achadas }
    }
}
