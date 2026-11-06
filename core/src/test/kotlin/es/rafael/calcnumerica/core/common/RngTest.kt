package es.rafael.calcnumerica.core.common

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** El generador con semilla: la secuencia de referencia de SplitMix64 y las propiedades que necesitan las matrices y las prácticas. */
class RngTest {
    @Test
    fun `la semilla 0 da los valores de referencia de SplitMix64`() {
        // Steele, Lea y Flood (2014) / implementación de referencia de Vigna: splitmix64 con x = 0
        val r = Rng(0L)
        assertEquals(-0x1DDF57C684E23251L, r.siguienteLong()) // 0xE220A8397B1DCDAF
        assertEquals(0x6E789E6AA1B965F4L, r.siguienteLong())
        assertEquals(0x06C45D188009454FL, r.siguienteLong())
    }

    @Test
    fun `la misma semilla repite la secuencia y otra la cambia`() {
        val a = Rng(12345L)
        val b = Rng(12345L)
        repeat(1000) { assertEquals(a.siguienteLong(), b.siguienteLong()) }
        assertNotEquals(Rng(1L).siguienteLong(), Rng(2L).siguienteLong())
    }

    @Test
    fun `los double estan en 0 a 1 con media cerca de un medio y los enteros en su rango`() {
        val r = Rng(7L)
        var suma = 0.0
        val n = 100_000
        repeat(n) {
            val x = r.siguienteDouble()
            assertTrue(x >= 0.0 && x < 1.0)
            suma += x
        }
        assertEquals(0.5, suma / n, 0.01)
        val cuenta = IntArray(5)
        repeat(50_000) { cuenta[r.siguienteInt(5)]++ }
        assertTrue(cuenta.all { it in 9_000..11_000 }, cuenta.toList().toString())
        val y = r.siguienteDouble(-3.0, 3.0)
        assertTrue(y >= -3.0 && y < 3.0)
    }
}
