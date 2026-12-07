package es.rafael.calcnumerica.core.deriv

import es.rafael.calcnumerica.core.plataforma.toDouble
import org.junit.Test
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** Los esquemas de diferencias finitas (SPEC §5: orden 1 a 4; progresivas, regresivas y centradas de orden alto). */
class StencilsTest {
    private fun pesos(orden: Int, esquema: Esquema, p: Int) = Stencils.de(orden, esquema, p).pesos
    private fun desplazamientos(orden: Int, esquema: Esquema, p: Int) = Stencils.de(orden, esquema, p).desplazamientos

    private fun assertPesos(esperado: DoubleArray, real: DoubleArray, mensaje: String) {
        assertEquals(esperado.size, real.size, "$mensaje: ${real.toList()}")
        for (i in esperado.indices) assertEquals(esperado[i], real[i], 1e-15, "$mensaje, peso $i: ${real.toList()}")
    }

    @Test
    fun `fornberg da los pesos clasicos de la derivada primera y segunda en 3 puntos`() {
        val c = Fornberg.pesos(2, 0.0, doubleArrayOf(-1.0, 0.0, 1.0))
        assertPesos(doubleArrayOf(0.0, 1.0, 0.0), c[0], "orden 0")
        assertPesos(doubleArrayOf(-0.5, 0.0, 0.5), c[1], "orden 1")
        assertPesos(doubleArrayOf(1.0, -2.0, 1.0), c[2], "orden 2")
    }

    @Test
    fun `fornberg vale con nodos no equiespaciados`() {
        // f'(0) con nodos 0, 1, 3: pesos −4/3, 3/2, −1/6 (derivando el polinomio interpolante de grado 2)
        val c = Fornberg.pesos(1, 0.0, doubleArrayOf(0.0, 1.0, 3.0))
        assertPesos(doubleArrayOf(-4.0 / 3, 3.0 / 2, -1.0 / 6), c[1], "nodos 0,1,3")
    }

    @Test
    fun `los esquemas centrados de la bibliografia`() {
        assertPesos(doubleArrayOf(-0.5, 0.0, 0.5), pesos(1, Esquema.CENTRADA, 2), "d=1 p=2")
        assertPesos(doubleArrayOf(1.0 / 12, -2.0 / 3, 0.0, 2.0 / 3, -1.0 / 12), pesos(1, Esquema.CENTRADA, 4), "d=1 p=4")
        assertPesos(doubleArrayOf(1.0, -2.0, 1.0), pesos(2, Esquema.CENTRADA, 2), "d=2 p=2")
        assertPesos(doubleArrayOf(-1.0 / 12, 4.0 / 3, -5.0 / 2, 4.0 / 3, -1.0 / 12), pesos(2, Esquema.CENTRADA, 4), "d=2 p=4")
        assertPesos(doubleArrayOf(-0.5, 1.0, 0.0, -1.0, 0.5), pesos(3, Esquema.CENTRADA, 2), "d=3 p=2")
        assertPesos(doubleArrayOf(1.0, -4.0, 6.0, -4.0, 1.0), pesos(4, Esquema.CENTRADA, 2), "d=4 p=2")
        assertContentEquals(intArrayOf(-2, -1, 0, 1, 2), desplazamientos(1, Esquema.CENTRADA, 4))
        assertContentEquals(intArrayOf(-3, -2, -1, 0, 1, 2, 3), desplazamientos(4, Esquema.CENTRADA, 4))
    }

    @Test
    fun `los esquemas progresivos y regresivos de la bibliografia`() {
        assertPesos(doubleArrayOf(-1.0, 1.0), pesos(1, Esquema.PROGRESIVA, 1), "progresiva d=1 p=1")
        assertPesos(doubleArrayOf(-1.5, 2.0, -0.5), pesos(1, Esquema.PROGRESIVA, 2), "progresiva d=1 p=2")
        assertPesos(doubleArrayOf(1.0, -2.0, 1.0), pesos(2, Esquema.PROGRESIVA, 1), "progresiva d=2 p=1")
        assertPesos(doubleArrayOf(0.5, -2.0, 1.5), pesos(1, Esquema.REGRESIVA, 2), "regresiva d=1 p=2")
        assertContentEquals(intArrayOf(-2, -1, 0), desplazamientos(1, Esquema.REGRESIVA, 2))
        assertContentEquals(intArrayOf(0, 1, 2), desplazamientos(1, Esquema.PROGRESIVA, 2))
    }

    @Test
    fun `una regresiva es una progresiva reflejada con el signo de la derivada`() {
        for (d in 1..4) for (p in 1..4) {
            val a = Stencils.de(d, Esquema.PROGRESIVA, p)
            val b = Stencils.de(d, Esquema.REGRESIVA, p)
            val signo = if (d % 2 == 0) 1.0 else -1.0
            for (i in a.pesos.indices) assertEquals(signo * a.pesos[i], b.pesos[a.pesos.size - 1 - i], 1e-14, "d=$d p=$p")
        }
    }

    @Test
    fun `cada esquema es exacto en polinomios hasta el grado d + p - 1`() {
        for (esquema in Esquema.entries) for (d in 1..4) for (p in 1..6) {
            if (esquema == Esquema.CENTRADA && p % 2 == 1) continue
            val s = Stencils.de(d, esquema, p)
            val grado = d + p - 1
            // f(x) = x^g en x0 = 0.7, h = 0.3: f^(d)(x0) = g!/(g-d)! x0^(g-d)
            for (g in d..grado) {
                val x0 = 0.7
                val h = 0.3
                var factor = 1.0
                for (k in 0 until d) factor *= (g - k)
                val esperado = factor * x0.pow(g - d)
                val real = s.aplicar({ k -> (x0 + k * h).pow(g) }, h)
                assertEquals(esperado, real, 1e-9 * (1.0 + abs(esperado)), "$esquema d=$d p=$p grado $g")
            }
        }
    }

    @Test
    fun `el orden de precision observado coincide con el pedido (pendiente log-log)`() {
        // e = O(hᵖ): con h y h/2 el error baja 2ᵖ veces. f = eˣ en x = 1: todas sus derivadas valen e
        val x0 = 1.0
        for (esquema in Esquema.entries) for (d in 1..4) for (p in 1..4) {
            if (esquema == Esquema.CENTRADA && p % 2 == 1) continue
            val s = Stencils.de(d, esquema, p)
            fun error(h: Double) = abs(s.aplicar({ k -> exp(x0 + k * h) }, h) - exp(x0))
            val h = 0.2
            val observado = ln(error(h) / error(h / 2)) / ln(2.0)
            assertEquals(p.toDouble(), observado, 0.45, "$esquema d=$d p=$p: orden observado $observado")
        }
    }

    @Test
    fun `el numero de puntos es el necesario y los parametros fuera de rango se rechazan`() {
        assertEquals(3, Stencils.de(1, Esquema.CENTRADA, 2).pesos.size)
        assertEquals(5, Stencils.de(3, Esquema.CENTRADA, 2).pesos.size)
        assertEquals(4, Stencils.de(2, Esquema.PROGRESIVA, 2).pesos.size)
        assertFailsWith<IllegalArgumentException> { Stencils.de(0, Esquema.CENTRADA, 2) }
        assertFailsWith<IllegalArgumentException> { Stencils.de(5, Esquema.CENTRADA, 2) }
        assertFailsWith<IllegalArgumentException> { Stencils.de(1, Esquema.CENTRADA, 3) }
        assertFailsWith<IllegalArgumentException> { Stencils.de(1, Esquema.PROGRESIVA, 0) }
        assertFailsWith<IllegalArgumentException> { Stencils.de(1, Esquema.PROGRESIVA, 9) }
    }

    @Test
    fun `la suma de pesos es cero y el momento de orden d vale d factorial`() {
        for (esquema in Esquema.entries) for (d in 1..4) for (p in 1..4) {
            if (esquema == Esquema.CENTRADA && p % 2 == 1) continue
            val s = Stencils.de(d, esquema, p)
            assertEquals(0.0, s.pesos.sum(), 1e-12, "suma $esquema d=$d p=$p")
            var momento = 0.0
            for (i in s.pesos.indices) momento += s.pesos[i] * s.desplazamientos[i].toDouble().pow(d)
            var factorial = 1.0
            for (k in 2..d) factorial *= k
            assertEquals(factorial, momento, 1e-10, "momento $esquema d=$d p=$p")
        }
        assertTrue(true)
    }
}
