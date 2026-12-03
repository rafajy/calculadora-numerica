package es.rafael.calcnumerica.nativa.dominio

import es.rafael.calcnumerica.core.common.Nivel
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.expr.FormulaCajas
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.junit.Test

/**
 * Fase 30A (usabilidad, decisiones 2 y 18): la pantalla de Inicio ofrece tareas en palabras de tarea (con sus métodos) que lleven a módulos que
 * el nivel del proyecto muestra, y una propuesta diaria «Prueba esto» que abre su módulo con los datos puestos.
 */
class InicioTest {
    @Test
    fun `las tareas respetan el nivel y los modulos ocultos y ver todo siempre esta`() {
        val simple = Inicio.tareas(Nivel.SIMPLE, emptySet())
        assertTrue(simple.all { it.modulo == null || it.modulo.nivel <= Nivel.SIMPLE })
        assertTrue(Inicio.Tarea.TODO in simple)
        val avanzado = Inicio.tareas(Nivel.AVANZADO, emptySet())
        assertTrue(avanzado.size >= simple.size)
        assertTrue(Inicio.Tarea.EDO in avanzado)
        val sinRaices = Inicio.tareas(Nivel.AVANZADO, setOf(Modulo.RAICES))
        assertTrue(Inicio.Tarea.ECUACION !in sinRaices)
    }

    @Test
    fun `cada tarea tiene sus textos`() {
        val xml = File("src/main/res/values/strings.xml").readText()
        for (t in Inicio.Tarea.entries) {
            assertTrue("name=\"${t.clave}\"" in xml, t.clave)
            assertTrue("name=\"${t.clave}_metodos\"" in xml, t.clave + "_metodos")
        }
    }

    @Test
    fun `prueba esto cambia cada dia y sus funciones se pueden leer`() {
        val n = Inicio.PRUEBAS.size
        assertTrue(n >= 8)
        assertEquals(Inicio.pruebaDelDia(0), Inicio.pruebaDelDia(n.toLong()))
        assertTrue(Inicio.pruebaDelDia(0) != Inicio.pruebaDelDia(1))
        val xml = File("src/main/res/values/strings.xml").readText()
        for (p in Inicio.PRUEBAS) {
            assertNotNull(FormulaCajas.deTexto(p.funcion), p.funcion)
            assertNotNull(es.rafael.calcnumerica.core.expr.VistaPreviaExpresion.preparar(p.a, Contexto())?.invoke() ?: p.a.toDoubleOrNull(), p.a)
            assertTrue(p.destino.recibeFunciones)
            assertTrue("name=\"${p.clave}\"" in xml, p.clave)
        }
    }
}
