package es.rafael.calcnumerica.core.stats

import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Interprete
import es.rafael.calcnumerica.core.testutil.ReferenciasEstadistica as R
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** Funciones de estadística en la calculadora (fase 17C). */
class EstadisticaEnLenguajeTest {
    private val i = Interprete()

    private fun escalar(texto: String) = (assertIs<Valor.Escalar>((assertIs<Resultado.Exito<Valor>>(i.ejecutar(texto), texto)).valor, texto)).valor
    private fun error(texto: String): ErrorNumerico = assertIs<Resultado.Fallo>(i.ejecutar(texto), texto).error

    @Test
    fun `descriptiva de un vector, de una matriz o de varios numeros`() {
        i.ejecutar("d = [" + R.DATOS.joinToString(",") + "]")
        assertEquals(R.DATOS_MEDIA, escalar("mean(d)"), 1e-15)
        assertEquals(R.DATOS_MEDIANA, escalar("median(d)"), 1e-15)
        assertEquals(R.DATOS_VARIANZA, escalar("var(d)"), 1e-14)
        assertEquals(kotlin.math.sqrt(R.DATOS_VARIANZA), escalar("std(d)"), 1e-14)
        assertEquals(2.0, escalar("mean(1, 2, 3)"), 0.0)
        assertEquals(2.5, escalar("median([[1, 2], [3, 4]])"), 0.0)
        assertTrue("dato" in error("var(5)").mensaje)
    }

    @Test
    fun `distribuciones`() {
        assertEquals(0.9750021048517795, escalar("normcdf(1.96)"), 1e-15)
        assertEquals(0.5, escalar("normcdf(10, 10, 3)"), 1e-16)
        assertEquals(1.959963984540054, escalar("norminv(0.975)"), 1e-14)
        assertEquals(0.3989422804014327, escalar("normpdf(0)"), 1e-15)
        assertEquals(2.228138851986274, escalar("tinv(0.975, 10)"), 1e-12)
        assertEquals(0.975, escalar("tcdf(tinv(0.975, 10), 10)"), 1e-14)
        val chi = R.CHI2_CDF.first { it.second == 5.0 }
        assertEquals(chi.third, escalar("chi2cdf(${chi.first}, 5)"), 1e-13)
        val b = R.BINOMIAL[1]
        assertEquals(b[4], escalar("binomcdf(3, 10, 0.3)"), 1e-14)
        val p = R.POISSON[1]
        assertEquals(p[3], escalar("poisscdf(2, 3)"), 1e-14)
        // un vector de puntos da un vector
        val v = assertIs<Valor.Vector>((i.ejecutar("normcdf([0, 1])") as Resultado.Exito).valor)
        assertEquals(0.5, v[0], 0.0)
    }

    @Test
    fun `fuera de dominio es un error que lo explica`() {
        assertTrue("σ" in error("normcdf(1, 0, -1)").mensaje)
        assertTrue("entre 0 y 1" in error("norminv(1.5)").mensaje)
        assertTrue("ν" in error("tcdf(1, 0)").mensaje)
        assertTrue("entero" in error("binomcdf(2.5, 10, 0.3)").mensaje)
        assertTrue("argumento" in error("normcdf(1, 2)").mensaje)
    }
}
