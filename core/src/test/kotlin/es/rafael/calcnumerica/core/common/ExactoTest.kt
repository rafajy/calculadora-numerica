package es.rafael.calcnumerica.core.common

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

class ExactoTest {
    @Test
    fun `un racional se reduce y el signo va en el numerador`() {
        assertEquals(Exacto.Racional(1, 2), Exacto.racional(2, 4))
        assertEquals(Exacto.Racional(-1, 3), Exacto.racional(1, -3))
        assertEquals(Exacto.Racional(-1, 3), Exacto.racional(-1, 3))
        assertEquals(Exacto.Racional(5, 1), Exacto.racional(10, 2))
        assertEquals(Exacto.CERO, Exacto.racional(0, 7))
        assertEquals(Exacto.CERO, Exacto.racional(0, -7))
    }

    @Test
    fun `denominador cero y desbordamientos no tienen valor exacto`() {
        assertNull(Exacto.racional(1, 0))
        assertNull(Exacto.racional(Long.MIN_VALUE, 3))
        assertNull(Exacto.racional(3, Long.MIN_VALUE))
        assertNull(Exacto.multiploDePi(1, 0))
        assertNull(Exacto.multiploDePi(Long.MIN_VALUE, 3))
    }

    @Test
    fun `un multiplo de pi se reduce y cero pi es el racional cero`() {
        assertEquals(Exacto.MultiploDePi(1, 3), Exacto.multiploDePi(2, 6))
        assertEquals(Exacto.MultiploDePi(-1, 4), Exacto.multiploDePi(1, -4))
        assertEquals(Exacto.PI, Exacto.multiploDePi(5, 5))
        assertEquals(Exacto.CERO, Exacto.multiploDePi(0, 3), "0·π es el número 0")
    }

    @Test
    fun `los constructores directos exigen la forma canonica`() {
        assertFailsWith<IllegalArgumentException> { Exacto.Racional(2, 4) }
        assertFailsWith<IllegalArgumentException> { Exacto.Racional(1, -2) }
        assertFailsWith<IllegalArgumentException> { Exacto.Racional(1, 0) }
        assertFailsWith<IllegalArgumentException> { Exacto.MultiploDePi(0, 1) }
        assertFailsWith<IllegalArgumentException> { Exacto.MultiploDePi(2, 4) }
    }

    @Test
    fun `un racional y un multiplo de pi nunca son iguales`() {
        assertNotEquals<Exacto>(Exacto.Racional(1, 2), Exacto.MultiploDePi(1, 2))
    }

    @Test
    fun `se escriben de forma legible`() {
        val casos = listOf(
            Exacto.CERO to "0", Exacto.UNO to "1", Exacto.Racional(-7, 1) to "-7", Exacto.Racional(3, 10) to "3/10",
            Exacto.Racional(-1, 3) to "-1/3", Exacto.PI to "π", Exacto.MultiploDePi(-1, 1) to "-π",
            Exacto.MultiploDePi(2, 1) to "2π", Exacto.MultiploDePi(1, 6) to "π/6", Exacto.MultiploDePi(5, 12) to "5π/12",
            Exacto.MultiploDePi(-3, 4) to "-3π/4",
        )
        for ((e, t) in casos) assertEquals(t, e.aTexto(), "$e")
    }

    @Test
    fun `el escalar con etiqueta distingue valores iguales con distinta exactitud`() {
        val pi2 = Valor.Escalar(1.5707963267948966, Exacto.MultiploDePi(1, 2))
        val suelto = Valor.Escalar(1.5707963267948966)
        assertNotEquals(pi2, suelto, "π/2 exacto y 1.5707963267948966 suelto no son lo mismo: sus cosenos difieren")
        assertEquals(pi2, Valor.Escalar(1.5707963267948966, Exacto.MultiploDePi(1, 2)))
        assertNull(suelto.exacto)
        assertEquals(Valor.Escalar(2.0), Valor.Escalar(2.0, null), "sin etiqueta sigue construyéndose con un solo argumento")
    }

    @Test
    fun `el complejo lleva una etiqueta por componente`() {
        val z = Valor.Complejo(0.0, 3.141592653589793, Exacto.CERO, Exacto.PI)
        assertEquals(Exacto.CERO, z.exactoRe)
        assertEquals(Exacto.PI, z.exactoIm)
        assertNotEquals(z, Valor.Complejo(0.0, 3.141592653589793))
        assertEquals(Valor.Complejo(1.0, 2.0), Valor.Complejo(1.0, 2.0, null, null))
    }
}
