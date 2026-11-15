package es.rafael.calcnumerica.nativa.datos

import es.rafael.calcnumerica.core.common.Exacto
import es.rafael.calcnumerica.core.common.Valor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

class CodecValorTest {
    private fun ida(v: Valor): Valor = CodecValor.decodificar(CodecValor.codificar(v))

    private fun bits(x: Double) = java.lang.Double.doubleToRawLongBits(x)

    @Test
    fun `un escalar vuelve identico, con los 17 digitos y su etiqueta exacta`() {
        val v = Valor.Escalar(0.1 + 0.2, Exacto.Racional(3, 10))
        val w = ida(v) as Valor.Escalar
        assertEquals(0.30000000000000004, w.valor, 0.0)
        assertEquals(bits(0.1 + 0.2), bits(w.valor))
        assertEquals(Exacto.Racional(3, 10), w.exacto)
        assertEquals(v, w)
        assertEquals(Exacto.MultiploDePi(-5, 6), (ida(Valor.Escalar(-2.6179938779914944, Exacto.MultiploDePi(-5, 6))) as Valor.Escalar).exacto)
    }

    @Test
    fun `los valores extremos vuelven bit a bit`() {
        val extremos = doubleArrayOf(
            0.0, -0.0, Double.MIN_VALUE, -Double.MIN_VALUE, Double.MAX_VALUE, -Double.MAX_VALUE, java.lang.Double.MIN_NORMAL,
            Math.PI, -Math.E, 1e-300, 1e300, 4.9e-324, 2.2250738585072014e-308, 0.1, 1.0 / 3.0, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY,
            java.lang.Double.longBitsToDouble(0x7ff8000000000001L), // un NaN con carga
        )
        for (x in extremos) {
            val w = ida(Valor.Escalar(x)) as Valor.Escalar
            assertEquals("bits de $x", bits(x), bits(w.valor))
        }
        val v = ida(Valor.Vector(extremos)) as Valor.Vector
        assertTrue(extremos.indices.all { bits(extremos[it]) == bits(v[it]) })
    }

    @Test
    fun `1000 doubles aleatorios (bits aleatorios) vuelven identicos en un vector`() {
        val azar = Random(2026)
        val xs = DoubleArray(1000) { java.lang.Double.longBitsToDouble(azar.nextLong()) }
        val v = ida(Valor.Vector(xs)) as Valor.Vector
        for (i in xs.indices) assertEquals("posición $i", bits(xs[i]), bits(v[i]))
    }

    @Test
    fun `complejo, vector complejo, matriz, tabla y funcion tabulada vuelven iguales`() {
        val casos = listOf(
            Valor.Complejo(0.0, 2.0, Exacto.CERO, Exacto.Racional(2, 1)),
            Valor.Complejo(-1.5, 0.1 + 0.2),
            Valor.VectorComplejo(doubleArrayOf(1.0, -0.0), doubleArrayOf(2.5, 3.0)),
            Valor.Vector(doubleArrayOf(1.0, 2.5, -3.0)),
            Valor.Matriz(2, 3, doubleArrayOf(1.0, 2.0, 3.0, 4.0, 5.0, 6.0 + 1e-15)),
            Valor.Tabla(listOf("t", "y(t)", "ñ"), listOf(doubleArrayOf(0.0, 1.0, 2.0), doubleArrayOf(0.1, 1.1, 2.1))),
            Valor.FuncionTabulada(doubleArrayOf(0.0, 1.0, 3.0), doubleArrayOf(0.0, 2.0, 3.0)),
            Valor.FuncionTabulada(doubleArrayOf(0.0, 1.0, 3.0), doubleArrayOf(0.0, 2.0, 3.0), doubleArrayOf(0.0, -1.0 / 3.0, 0.0)),
        )
        for (v in casos) assertEquals(v.toString(), v, ida(v))
    }

    @Test
    fun `un spline guardado conserva sus segundas derivadas y sus valores bit a bit`() {
        val s = Valor.FuncionTabulada(doubleArrayOf(0.0, 0.7, 2.0), doubleArrayOf(1.0, -0.1 - 0.2, 7.0), doubleArrayOf(0.0, 1.0 / 7.0, 0.0))
        val r = ida(s) as Valor.FuncionTabulada
        assertTrue(r.esSpline)
        for (x in doubleArrayOf(0.1, 0.35, 0.69, 1.3, 1.99)) assertEquals(bits(s.evaluar(x)!!), bits(r.evaluar(x)!!))
        // y una tabulada lineal sigue siéndolo
        assertFalse((ida(Valor.FuncionTabulada(doubleArrayOf(0.0, 1.0), doubleArrayOf(0.0, 1.0))) as Valor.FuncionTabulada).esSpline)
    }

    @Test
    fun `un valor con incertidumbre vuelve con sus entradas, sus derivadas y su Monte Carlo, bit a bit`() {
        // fase 19G: las dependencias se siguen por el id de cada entrada, así que tiene que volver idéntico
        val i = es.rafael.calcnumerica.core.expr.Interprete()
        i.ejecutar("L = (1.000±0.002){m}; T = (2.006±0.004){s}")
        val g = (i.ejecutar("mc(4*pi^2*L/T^2, 2000)") as es.rafael.calcnumerica.core.common.Resultado.Exito).valor as Valor.Incierto
        val w = ida(g) as Valor.Incierto
        assertEquals(g, w)
        assertEquals(listOf("L", "T"), w.fuentes.map { it.etiqueta })
        assertEquals(g.fuentes.map { it.id }, w.fuentes.map { it.id })
        assertEquals(bits(g.incertidumbre), bits(w.incertidumbre))
        assertEquals(g.monteCarlo, w.monteCarlo)
        assertTrue(w.central is Valor.Magnitud)
        // sin Monte Carlo, sin etiqueta y con un escalar
        val x = (i.ejecutar("(0.1+0.2)±1e-17") as es.rafael.calcnumerica.core.common.Resultado.Exito).valor
        assertEquals(x, ida(x))
        // una derivada de menos (o corrupta) es un error controlado
        assertThrows(IllegalArgumentException::class.java) { CodecValor.decodificar(CodecValor.codificar(x).replace("\"d\":\"", "\"d\":\"00")) }
        assertThrows(IllegalArgumentException::class.java) { CodecValor.decodificar(CodecValor.codificar(x).replace(Regex("\"d\":\"[0-9a-f]+\""), "\"d\":\"\"")) }
    }

    @Test
    fun `una funcion definida no se guarda como valor`() {
        assertThrows(IllegalArgumentException::class.java) { CodecValor.codificar(Valor.FuncionDefinida("f", listOf("x"), "x^2")) }
    }

    @Test
    fun `el texto corrupto o de una version futura es un error controlado`() {
        val buenos = CodecValor.codificar(Valor.Escalar(1.0))
        val malos = listOf(
            "", "no es json", "{}", """{"v":1}""", """{"v":1,"t":"E"}""", """{"v":1,"t":"E","x":"zz"}""",
            """{"v":1,"t":"E","x":"3ff00000000000"}""", """{"v":1,"t":"X","x":"3ff0000000000000"}""",
            """{"v":99,"t":"E","x":"3ff0000000000000"}""", """{"v":1,"t":"M","f":2,"c":2,"d":"3ff0000000000000"}""",
            """{"v":1,"t":"E","x":"3ff0000000000000","e":"r:3"}""", """{"v":1,"t":"E","x":"3ff0000000000000","e":"r:1/0"}""",
            buenos.dropLast(3),
        )
        for (m in malos) assertThrows("«$m»", IllegalArgumentException::class.java) { CodecValor.decodificar(m) }
    }
}
