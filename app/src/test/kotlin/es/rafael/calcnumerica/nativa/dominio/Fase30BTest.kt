package es.rafael.calcnumerica.nativa.dominio

import es.rafael.calcnumerica.nativa.datos.AjustesApp
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Test

/**
 * Fase 30B (usabilidad, entrada y navegación): el recorrido con globos, la barra compacta, «Mis datos» y los estados vacíos con sugerencias.
 */
class Fase30BTest {
    private val xml = File("src/main/res/values/strings.xml").readText()

    @Test
    fun `el recorrido solo enseña lo que hay en pantalla y siempre acaba con su cierre`() {
        val todo = Recorrido.Paso.entries.mapNotNull { it.objetivo }.toSet()
        val completo = Recorrido.pasos(todo)
        assertEquals(Recorrido.Paso.entries, completo)
        assertEquals(Recorrido.Paso.FIN, completo.last())
        // en Ajustes no hay editor ni «Calcular»: esos pasos se saltan
        val sinCalculadora = Recorrido.pasos(todo - "editor_propio" - "boton_calcular_abajo")
        assertFalse(Recorrido.Paso.EDITOR in sinCalculadora)
        assertFalse(Recorrido.Paso.CALCULAR in sinCalculadora)
        // sin nada registrado, al menos el cierre (nunca un recorrido vacío)
        assertEquals(listOf(Recorrido.Paso.FIN), Recorrido.pasos(emptySet()))
    }

    @Test
    fun `cada paso del recorrido tiene sus textos`() {
        for (p in Recorrido.Paso.entries) {
            assertTrue("name=\"${p.clave}_titulo\"" in xml, p.clave)
            assertTrue("name=\"${p.clave}_texto\"" in xml, p.clave)
        }
    }

    @Test
    fun `el globo va donde hay sitio`() {
        // un objetivo abajo (la barra de la calculadora está arriba; «Calcular», abajo)
        assertEquals(Recorrido.Lado.ARRIBA, Recorrido.lado(arriba = 1700f, abajo = 1800f, altoPantalla = 2000f))
        // un objetivo arriba (la barra): el globo debajo
        assertEquals(Recorrido.Lado.ABAJO, Recorrido.lado(arriba = 40f, abajo = 140f, altoPantalla = 2000f))
        // sin objetivo (el cierre): en medio
        assertEquals(Recorrido.Lado.CENTRO, Recorrido.lado(null, null, 2000f))
    }

    @Test
    fun `la barra compacta es un ajuste que vuelve y por omision esta apagada`() {
        assertFalse(AjustesApp().barraCompacta)
        val a = AjustesApp(barraCompacta = true)
        assertEquals(a, AjustesApp.desde(a.aClaves()))
        assertTrue(AjustesApp.BARRA in AjustesApp.CLAVES)
        assertEquals(AjustesApp(), AjustesApp.desde(mapOf(AjustesApp.BARRA to "rara")))
    }

    @Test
    fun `las sugerencias de busqueda tienen texto y no se repiten`() {
        val s = EstadosVacios.SUGERENCIAS_BUSQUEDA
        assertTrue(s.size in 4..8)
        assertEquals(s.size, s.toSet().size)
        assertTrue(s.all { it.isNotBlank() && it == it.trim() })
    }

    @Test
    fun `los ejemplos de los estados vacios son definiciones validas del lenguaje`() {
        for (d in listOf(EstadosVacios.VARIABLE_EJEMPLO, EstadosVacios.FUNCION_EJEMPLO)) {
            val p = es.rafael.calcnumerica.core.expr.Parser.parsear(d)
            assertTrue(p is es.rafael.calcnumerica.core.expr.Parseo.Ok, d)
        }
        for (k in listOf("vacio_variables_titulo", "vacio_funciones_titulo", "vacio_buscar_titulo", "md_titulo", "barra_mis_datos")) assertTrue("name=\"$k\"" in xml, k)
    }
}
