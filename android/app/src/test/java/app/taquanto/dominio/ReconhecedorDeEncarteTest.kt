package app.taquanto.dominio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReconhecedorDeEncarteTest {
    private fun mercado(texto: String) = ReconhecedorDeEncarte.mercado(texto)

    @Test
    fun `reconhece o encarte de cada mercado`() {
        assertEquals("serra_azul", mercado("SUPERMERCADO serraazul\nCafé 26,90 no clube azul 23 ,90\n4.75 Ofertas válidas"))
        assertEquals("armazem_do_grao", mercado("Armazém do Grão OFERTAS 9,99 12,90 3,49"))
    }

    @Test
    fun `conversa sobre o mercado nao e encarte`() {
        assertNull(mercado("Vou no Serra Azul, tem oferta boa lá. Café 23,90"))
        assertNull(mercado("Serra Azul 26,90 23,90 4,75"))
    }

    @Test
    fun `nota fiscal fica no celular`() {
        assertNull(mercado("SERRA AZUL CNPJ 00.000.000/0001-00 ofertas 9,99 12,90 3,49"))
        assertNull(mercado("Armazém do Grão CPF do Consumidor desconto oferta 9,99 12,90 3,49"))
    }

    @Test
    fun `outro mercado ou dois juntos nao passa`() {
        assertNull(mercado("Ofertas do Mercado Central 9,99 12,90 3,49"))
        assertNull(mercado("Ofertas Serra Azul e Armazém do Grão 9,99 12,90 3,49"))
        assertNull(mercado(""))
    }
}
