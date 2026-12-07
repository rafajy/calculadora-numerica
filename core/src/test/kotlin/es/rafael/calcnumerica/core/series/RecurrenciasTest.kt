package es.rafael.calcnumerica.core.series

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.formato.formatear
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import java.math.BigInteger
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Fase 28E: recurrencias lineales. Fibonacci contra los enteros exactos (BigInteger) y la fórmula de Binet; espectro, ρ y comportamiento. */
class RecurrenciasTest {
    private val ctx get() = ContextoLimitado(Limites.Predeterminados)

    private fun exito(r: Resultado<Recurrencia>) = assertIs<Resultado.Exito<Recurrencia>>(r).also { assertEquals(MetodoId.ITERACION_RECURRENCIA, it.metodo) }.valor

    @Test
    fun `Fibonacci y Binet`() {
        val r = exito(Recurrencias.escalar(doubleArrayOf(1.0, 1.0), doubleArrayOf(0.0, 1.0), 78, ctx))
        // la órbita, exacta con enteros mientras quepan (F₇₈ < 2⁵³)
        var a = BigInteger.ZERO
        var b = BigInteger.ONE
        for (n in 0..78) {
            assertEquals(a.toDouble(), r.orbita[n][0], "F$n")
            a = b.also { b = a + b }
        }
        assertEquals(190392490709135.0, r.orbita[70][0])
        // Binet: Fₙ = (φⁿ − ψⁿ)/√5
        val phi = (1 + sqrt(5.0)) / 2
        assertEquals(phi, r.radio, 1e-15)
        assertEquals(ComportamientoRecurrencia.DIVERGE, r.comportamiento)
        for (n in listOf(10, 40, 70)) {
            val c = assertNotNull(r.cerrada(n))
            assertTrue(abs(c - r.orbita[n][0]) <= 1e-14 * r.orbita[n][0], "Binet en $n: $c")
        }
        val t = assertNotNull(r.terminos)
        assertEquals(setOf(1 / sqrt(5.0), -1 / sqrt(5.0)).map { "%.14f".formatear(it) }.toSet(), t.map { "%.14f".formatear(it.coefRe[0]) }.toSet())
        assertTrue("1,618033989" in r.formula.single() && "xₙ = " in r.formula.single(), r.formula.single())
    }

    @Test
    fun `matricial periodica convergente y repetida`() {
        // [[1, 1], [1, 0]]·(1, 0) da (Fₙ₊₁, Fₙ)
        val fib = exito(Recurrencias.matricial(Valor.Matriz(2, 2, doubleArrayOf(1.0, 1.0, 1.0, 0.0)), doubleArrayOf(1.0, 0.0), 30, ctx))
        assertEquals(1346269.0, fib.orbita[30][0])
        assertEquals(832040.0, fib.orbita[30][1])
        assertEquals(2, fib.formula.size)
        // xₙ₊₂ = xₙ₊₁ − xₙ: λ = e^(±iπ/3), periodo 6, acotada
        val per = exito(Recurrencias.escalar(doubleArrayOf(1.0, -1.0), doubleArrayOf(1.0, 2.0), 60, ctx))
        assertEquals(1.0, per.radio, 1e-14)
        assertEquals(ComportamientoRecurrencia.ACOTADA, per.comportamiento)
        for (n in 0..54) assertEquals(per.orbita[n][0], per.orbita[n + 6][0], 1e-12)
        for (n in 0..60) assertEquals(per.orbita[n][0], per.cerrada(n)!!, 1e-12)
        assertTrue("cos" in per.formula.single(), per.formula.single())
        // ρ < 1: converge a 0
        val conv = exito(Recurrencias.matricial(Valor.Matriz(2, 2, doubleArrayOf(0.5, 0.2, 0.1, 0.3)), doubleArrayOf(1.0, 1.0), 200, ctx))
        assertEquals(ComportamientoRecurrencia.CONVERGE_A_CERO, conv.comportamiento)
        assertTrue(conv.radio < 1 && abs(conv.orbita.last()[0]) < 1e-40)
        // 2·I: un valor propio doble pero diagonalizable: xₙ = 2ⁿ·x₀
        val doble = exito(Recurrencias.matricial(Valor.Matriz(2, 2, doubleArrayOf(2.0, 0.0, 0.0, 2.0)), doubleArrayOf(3.0, -1.0), 20, ctx))
        assertEquals(3.0 * (1 shl 20), doble.cerrada(20, 0)!!, 1e-6)
        assertEquals(1, doble.terminos!!.size)
    }

    @Test
    fun `no diagonalizable sin formula y errores tipados`() {
        val jordan = exito(Recurrencias.matricial(Valor.Matriz(2, 2, doubleArrayOf(1.0, 1.0, 0.0, 1.0)), doubleArrayOf(0.0, 1.0), 50, ctx))
        assertNull(jordan.terminos)
        assertEquals(ComportamientoRecurrencia.CRECE_POLINOMICAMENTE, jordan.comportamiento)
        assertEquals(50.0, jordan.orbita[50][0])
        assertIs<ErrorNumerico.ParametroInvalido>((Recurrencias.escalar(doubleArrayOf(1.0, 0.0), doubleArrayOf(0.0, 1.0), 5, ctx) as Resultado.Fallo).error)
        assertIs<ErrorNumerico.ParametroInvalido>((Recurrencias.escalar(doubleArrayOf(1.0, 1.0), doubleArrayOf(0.0), 5, ctx) as Resultado.Fallo).error)
        assertIs<ErrorNumerico.ParametroInvalido>((Recurrencias.matricial(Valor.Matriz(2, 3, DoubleArray(6)), doubleArrayOf(1.0, 1.0), 5, ctx) as Resultado.Fallo).error)
    }

    @Test
    fun `escala 1e-8 y 1e8`() {
        for (c in listOf(1e-8, 1e8)) {
            val r = exito(Recurrencias.escalar(doubleArrayOf(1.0, 1.0), doubleArrayOf(0.0, c), 40, ctx))
            assertEquals(102334155.0 * c, r.orbita[40][0], 1e-15 * 102334155.0 * c)
            val f = r.cerrada(40)!!
            assertTrue(abs(f - r.orbita[40][0]) <= 1e-14 * max(abs(f), 1e-300), "c = $c: $f")
        }
    }
}
