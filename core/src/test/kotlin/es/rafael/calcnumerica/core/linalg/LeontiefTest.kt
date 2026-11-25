package es.rafael.calcnumerica.core.linalg

import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Fase 28F: el ejemplo de tres sectores de Lay (*Linear Algebra and Its Applications*, §2.6), con la solución EXACTA en fracciones
 * x = (6100/27, 3200/27, 700/9) (eliminación de Gauss en racionales); la serie de Neumann (I − A)⁻¹ = Σ Aᵏ; y los errores de productividad.
 */
class LeontiefTest {
    private val lay = Valor.Matriz(3, 3, doubleArrayOf(0.5, 0.4, 0.2, 0.2, 0.3, 0.1, 0.1, 0.1, 0.3))

    @Test
    fun `el ejemplo de Lay`() {
        val r = assertIs<Resultado.Exito<ModeloLeontief>>(Leontief.resolver(lay, doubleArrayOf(50.0, 30.0, 20.0)))
        assertEquals(MetodoId.SISTEMAS_LEONTIEF, r.metodo)
        val x = r.valor.produccion.aArray()
        for ((i, e) in listOf(6100.0 / 27, 3200.0 / 27, 700.0 / 9).withIndex()) assertEquals(e, x[i], 1e-13 * e, "x${i + 1}")
        assertTrue(r.valor.radio < 1)
        assertTrue(r.comprobacion!!.superada)
        assertTrue(r.valor.menores.all { it > 0 })
        // (I − A)⁻¹ = I + A + A² + … (serie de Neumann, que converge porque ρ < 1), con todos sus elementos ≥ 0
        var potencia = MatrizDensa.identidad(3)
        val suma = MatrizDensa.identidad(3)
        repeat(400) {
            potencia = MatrizDensa.producto(potencia, MatrizDensa.de(lay))
            for (k in suma.datos.indices) suma.datos[k] += potencia.datos[k]
        }
        for (i in 0 until 3) for (j in 0 until 3) {
            assertEquals(suma[i, j], r.valor.inversa[i, j], 1e-12, "L$i$j")
            assertTrue(r.valor.inversa[i, j] >= 0)
        }
        // los multiplicadores son las sumas de las columnas de la inversa
        assertEquals((0 until 3).sumOf { r.valor.inversa[it, 0] }, r.valor.multiplicadores[0], 1e-14)
    }

    @Test
    fun `escala de la demanda`() {
        for (c in listOf(1e-8, 1e8)) {
            val r = Leontief.resolver(lay, doubleArrayOf(50.0 * c, 30.0 * c, 20.0 * c)) as Resultado.Exito
            assertTrue(abs(r.valor.produccion[0] - 6100.0 / 27 * c) <= 1e-13 * 6100.0 / 27 * c)
        }
    }

    @Test
    fun `no productiva o con coeficientes negativos da error tipado`() {
        // las columnas suman más de 1: ρ ≥ 1
        val gloton = Valor.Matriz(2, 2, doubleArrayOf(0.6, 0.5, 0.5, 0.6))
        val e = (Leontief.resolver(gloton, doubleArrayOf(1.0, 1.0)) as Resultado.Fallo).error
        assertIs<ErrorNumerico.ProblemaIncompatible>(e)
        assertTrue("productiva" in e.mensaje, e.mensaje)
        assertIs<ErrorNumerico.ParametroInvalido>((Leontief.resolver(Valor.Matriz(2, 2, doubleArrayOf(0.1, -0.2, 0.3, 0.1)), doubleArrayOf(1.0, 1.0)) as Resultado.Fallo).error)
        assertIs<ErrorNumerico.ParametroInvalido>((Leontief.resolver(lay, doubleArrayOf(1.0, 1.0)) as Resultado.Fallo).error)
    }
}
