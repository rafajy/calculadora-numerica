package es.rafael.calcnumerica.nativa.ui

import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.nativa.ui.componentes.esTabular
import es.rafael.calcnumerica.nativa.ui.componentes.resumenDe
import es.rafael.calcnumerica.nativa.ui.componentes.siUsa
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Las correcciones pedidas al probar la 30E y la 30F en el móvil (rlg.txt, 2026-12-04): «Datos del cálculo» separados por punto y coma y solo con
 * lo que usa la operación elegida; las listas largas, compactas; y qué tablas se pueden exportar en CSV.
 */
class CorreccionesTras30FTest {
    @Test
    fun losDatosDelCalculoVanSeparadosPorPuntoYComaYSoloLosQueSeUsan() {
        // un punto o un « · » entre «2» y «x^2» se lee como un producto
        assertEquals("x^2; [0, 1]; Simpson", resumenDe("x^2", "[0, 1]", "Simpson"))
        assertFalse("·" in resumenDe("x^2", "3"))
        // en Series, con un límite, el término de la serie de antes no sale aunque siga guardado
        val limite = true
        assertEquals("sin(x)/x; 0", resumenDe("1/k^2".siUsa(!limite), "sin(x)/x".siUsa(limite), "0".siUsa(limite)))
        assertEquals("1/k^2", resumenDe("1/k^2".siUsa(limite), " ", null))
    }

    @Test
    fun lasListasLargasSalenCompactasYLasCortasEnteras() {
        // un vector largo: los primeros y los últimos, con cuántos hay
        val largo = Valor.Vector(DoubleArray(100) { it.toDouble() })
        val v = largo.comoTextoCompacto()!!
        assertTrue(v, "…" in v && "100 elementos" in v && v.length < 120)
        assertNull(Valor.Vector(doubleArrayOf(1.0, 2.0, 3.0)).comoTextoCompacto())
        // el último fotograma de un autómata de 60×60: 3600 números no caben; dos filas arriba, dos abajo, cada una recortada
        val fotograma = Valor.Matriz(60, 60, DoubleArray(3600) { (it % 3).toDouble() })
        val m = fotograma.comoTextoCompacto()!!
        assertTrue(m, "60×60" in m && "3600 números" in m && m.length < 200)
        assertEquals(3600, fotograma.cuantosNumeros())
        // una matriz de 6×6 (36 números) cabe entera
        assertNull(Valor.Matriz(6, 6, DoubleArray(36) { 1.0 }).comoTextoCompacto())
        assertEquals(0, Valor.Escalar(2.0).cuantosNumeros())
    }

    @Test
    fun seExportanEnCsvLasTablasMatricesYVectoresDeMasDeUnElemento() {
        assertTrue(Valor.Matriz(2, 2, DoubleArray(4)).esTabular())
        assertTrue(Valor.Vector(doubleArrayOf(1.0, 2.0)).esTabular())
        assertFalse(Valor.Vector(doubleArrayOf(1.0)).esTabular())
        assertFalse(Valor.Escalar(1.0).esTabular())
    }
}
