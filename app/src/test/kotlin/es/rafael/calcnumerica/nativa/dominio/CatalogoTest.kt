package es.rafael.calcnumerica.nativa.dominio

import es.rafael.calcnumerica.core.common.Nivel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogoTest {
    @Test
    fun `todos los modulos tienen pantalla y explorador, graficos avanzados y parametros abren graficos`() {
        assertEquals(RUTA_CALCULADORA, Modulo.CALCULADORA.ruta)
        for (m in listOf(Modulo.EXPLORADOR, Modulo.GRAFICOS_AVANZADOS, Modulo.PARAMETROS)) assertEquals(RUTA_GRAFICOS, m.ruta)
        assertEquals(RUTA_ESPECIALIZADOS, Modulo.ESPECIALIZADOS.ruta)
    }

    @Test
    fun `las rutas son unicas salvo las partes de graficos y los textos tambien`() {
        val rutas = Modulo.entries.filter { it !in listOf(Modulo.EXPLORADOR, Modulo.GRAFICOS_AVANZADOS, Modulo.PARAMETROS) }.map { it.ruta }
        assertEquals(rutas.size, rutas.toSet().size)
        assertEquals(Modulo.entries.size, Modulo.entries.map { it.nombre }.toSet().size)
        assertEquals(Modulo.entries.size, Modulo.entries.map { it.descripcion }.toSet().size)
    }

    @Test
    fun `el reparto por niveles es el de SPEC 2`() {
        fun de(n: Nivel) = Modulo.entries.filter { it.nivel == n }.toSet()
        assertTrue(de(Nivel.SIMPLE).containsAll(listOf(Modulo.CALCULADORA, Modulo.RAICES, Modulo.DERIVADAS, Modulo.INTEGRALES, Modulo.INTEGRALES, Modulo.MATRICES, Modulo.SISTEMAS, Modulo.INTERPOLACION, Modulo.EXPLORADOR, Modulo.CONVERSOR)))
        assertTrue(de(Nivel.INTERMEDIO).containsAll(listOf(Modulo.OPTIMIZACION, Modulo.EDO, Modulo.CONTORNO, Modulo.INTEGRALES_MULTIPLES, Modulo.PROYECTOS, Modulo.CUADERNO)))
        assertTrue(de(Nivel.AVANZADO).containsAll(listOf(Modulo.LABORATORIOS, Modulo.ALGEBRA_MAS, Modulo.ALGEBRA_DISPERSA, Modulo.GRAFICOS_3D, Modulo.ESPECIALIZADOS, Modulo.PRACTICAS, Modulo.MODO_DOCENTE)))
        assertEquals(Modulo.entries.size, Nivel.entries.sumOf { de(it).size })
    }
}
