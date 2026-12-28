package app.taquanto.dominio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ComparadorTest {
    private val hoje = "2026-12-27"
    private val mercados = listOf("guanabara", "dom", "serra").map {
        Mercado(it, it, true, "", 0, Mercado.Estado.OK, "", null)
    }
    private var id = 0L

    private fun oferta(mercado: String, nome: String, preco: Double, clube: Double? = null, kg: Boolean = false, ate: String? = null) =
        Oferta(++id, mercado, nome, preco, precoClube = clube, porKg = kg, validoAte = ate)

    private fun comparar(ofertas: List<Oferta>, criterios: Criterios) =
        Comparador.comparar(ofertas, mercados, criterios, hoje)

    @Test
    fun `mostra o mais barato de cada mercado em ordem`() {
        val r = comparar(
            listOf(
                oferta("guanabara", "Arroz Camil 5kg", 27.90),
                oferta("guanabara", "Arroz Rei do Sul 5kg", 19.95),
                oferta("dom", "ARROZ PALMARES 5KG PLUS LF T1", 22.90, clube = 21.79),
            ),
            Criterios("arroz"),
        )
        assertEquals(listOf("guanabara", "dom"), r.linhas.map { it.mercado.id })
        assertEquals(19.95, r.linhas[0].valor, 0.001)
        assertEquals(2.95, r.linhas[1].diferenca, 0.001)
        assertEquals(listOf("serra"), r.semOferta.map { it.id })
        assertFalse(r.ordenadoPorMedida)
        assertEquals(3, r.todas.size)
    }

    @Test
    fun `tamanhos diferentes comparam por quilo`() {
        val ofertas = listOf(
            oferta("guanabara", "Arroz Camil 1kg", 6.00),
            oferta("dom", "Arroz Camil 5kg", 25.00),
        )
        val r = comparar(ofertas, Criterios("arroz camil"))
        assertTrue(r.ordenadoPorMedida)
        assertEquals("dom", r.linhas.first().mercado.id)
        assertEquals(5.0, r.linhas.first().valor, 0.001)
        assertEquals(setOf("1 kg", "5 kg"), r.tamanhos.toSet())

        assertEquals("guanabara", comparar(ofertas, Criterios("arroz", porMedida = false)).linhas.first().mercado.id)
        val so1kg = comparar(ofertas, Criterios("arroz", tamanho = "1 kg"))
        assertEquals(listOf("guanabara"), so1kg.linhas.map { it.mercado.id })
        assertEquals(2, so1kg.tamanhos.size)
    }

    @Test
    fun `preco de clube so conta quando ligado`() {
        val ofertas = listOf(
            oferta("guanabara", "Leite Elegê 1L", 4.05),
            oferta("dom", "Leite LV UHT Elegê 1L", 4.19, clube = 3.99),
        )
        assertEquals("guanabara", comparar(ofertas, Criterios("leite")).linhas.first().mercado.id)
        assertEquals("dom", comparar(ofertas, Criterios("leite", usarClube = true)).linhas.first().mercado.id)
    }

    @Test
    fun `oferta vencida e mercado desligado ficam de fora`() {
        val ofertas = listOf(
            oferta("guanabara", "Feijão 1kg", 5.0, ate = "2026-12-26"),
            oferta("dom", "Feijão 1kg", 7.0, ate = "2026-12-27"),
            oferta("outro", "Feijão 1kg", 1.0),
        )
        assertEquals(listOf("dom"), comparar(ofertas, Criterios("feijao")).linhas.map { it.mercado.id })
    }

    @Test
    fun `busca ignora acento plural ordem e abreviacao`() {
        val ofertas = listOf(
            oferta("dom", "BISC WAFER MINUETO 81G MORAN", 1.99),
            oferta("dom", "Feijão Preto Combrasil Kg", 8.99, kg = true),
            oferta("guanabara", "Bolinho de Arroz 300g", 9.0),
            oferta("guanabara", "Arroz Pillon 5kg", 20.95),
            oferta("guanabara", "Pão de Alho 400g", 12.0),
            oferta("dom", "Queijo Muss Fatiado kg", 39.90, kg = true),
            oferta("dom", "Espum Salton 750ml Poetica", 39.99),
        )
        fun nomes(q: String) = Comparador.buscar(ofertas, q).map { it.nome }
        assertEquals(1, nomes("biscoitos").size)
        assertEquals(1, nomes("combrasil feijao").size)
        assertEquals(listOf("Arroz Pillon 5kg"), nomes("arroz"))
        assertEquals(listOf("Arroz Pillon 5kg"), nomes("ARROZ 5 kg"))
        assertEquals(listOf("Arroz Pillon 5kg"), nomes("arorz"))
        assertEquals(listOf("Pão de Alho 400g"), nomes("pães"))
        assertEquals(listOf("Queijo Muss Fatiado kg"), nomes("muçarela"))
        assertEquals(listOf("Queijo Muss Fatiado kg"), nomes("mussarela"))
        assertEquals(listOf("Espum Salton 750ml Poetica"), nomes("espumante"))
        assertTrue(nomes("  ").isEmpty())
        assertTrue(nomes("arroz 1kg").isEmpty())
    }

    @Test
    fun `sem tamanho no nome fica fora do ranking por quilo mas aparece na lista`() {
        val r = comparar(
            listOf(
                oferta("guanabara", "Alcatra", 30.0),
                oferta("dom", "Alcatra kg", 40.0, kg = true),
                oferta("serra", "Alcatra 500g", 25.0),
            ),
            Criterios("alcatra"),
        )
        assertEquals(listOf("dom", "serra"), r.linhas.map { it.mercado.id })
        assertEquals(3, r.todas.size)
        assertTrue(r.semOferta.isEmpty())
    }

    @Test
    fun `formata como etiqueta`() {
        assertEquals("R$ 1.299,90", Formato.reais(1299.9))
        assertEquals(PrecoPartes("4", "05"), Formato.partes(4.05))
        assertEquals("28/12", Formato.diaMes("2026-12-28"))
        assertNull(comparar(emptyList(), Criterios("x")).porMedida)
    }
}
