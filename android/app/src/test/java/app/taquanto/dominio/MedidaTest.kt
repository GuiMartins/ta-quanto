package app.taquanto.dominio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MedidaTest {
    private fun rotulo(nome: String) = Medida.ler(nome)?.rotulo

    @Test
    fun `le tamanhos comuns de encarte`() {
        assertEquals("5 kg", rotulo("Arroz Máximo 5Kg"))
        assertEquals("500 g", rotulo("Café Pilão Trad. 500g"))
        assertEquals("1 L", rotulo("LEITE LV UHT ELEGE 1L DESN"))
        assertEquals("1,5 L", rotulo("Refrigerante H2Oh Limoneto Garrafa 1,5L"))
        assertEquals("275 ml", rotulo("Vodka Ice Kovak Limão Garrafa 275ml"))
        assertEquals("1 L", rotulo("Água Sanitária 1 litro"))
    }

    @Test
    fun `soma as unidades do pacote`() {
        assertEquals("20 un", rotulo("FLV OVO BCO MANTIQUEIRA C/20 PT"))
        assertEquals("4,2 L", rotulo("Cerveja lata 12x350ml"))
        assertEquals("4,2 L", rotulo("Cerveja Lata 350ml c/12"))
        assertEquals("12 un", rotulo("Papel higiênico 12 rolos"))
    }

    @Test
    fun `leve e pague usa o que a pessoa leva`() {
        assertEquals("280 g", rotulo("Leite em Pó Molico Leve 280g Pague 252g"))
    }

    @Test
    fun `na duvida nao inventa`() {
        assertNull(rotulo("Pipoca Microondas Yoki 90g/100g"))
        assertNull(rotulo("VENTILADOR BRITANIA BVT400 127V"))
        assertNull(rotulo("Alcatra Bovina Kg"))
    }
}
