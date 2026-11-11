package es.rafael.calcnumerica.nativa.dominio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogoTest {
    @Test
    fun `la calculadora, variables y funciones y el diagnostico estan disponibles y el resto es proximamente`() {
        assertEquals(setOf(Modulo.CALCULADORA, Modulo.VARIABLES_FUNCIONES, Modulo.RAICES, Modulo.DERIVADAS, Modulo.INTEGRALES, Modulo.GRAFICOS, Modulo.MATRICES, Modulo.SISTEMAS, Modulo.ALGEBRA_MAS, Modulo.ALGEBRA_DISPERSA, Modulo.OPTIMIZACION, Modulo.INTERPOLACION, Modulo.EDO, Modulo.CONTORNO, Modulo.INTEGRALES_MULTIPLES, Modulo.GRAFICOS_3D, Modulo.LABORATORIOS, Modulo.PROYECTOS, Modulo.CONVERSOR, Modulo.CUADERNO, Modulo.COMPARACIONES, Modulo.MODO_DOCENTE, Modulo.PRACTICAS, Modulo.DIAGNOSTICO), Modulo.entries.filter { it.disponible }.toSet())
        assertEquals(RUTA_CALCULADORA, Modulo.CALCULADORA.ruta)
    }

    @Test
    fun `las rutas son unicas y los nombres de recurso tambien`() {
        val rutas = Modulo.entries.mapNotNull { it.ruta }
        assertEquals(rutas.size, rutas.toSet().size)
        assertEquals(Modulo.entries.size, Modulo.entries.map { it.nombre }.toSet().size)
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
