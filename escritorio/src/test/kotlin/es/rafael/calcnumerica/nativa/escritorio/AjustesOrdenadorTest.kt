package es.rafael.calcnumerica.nativa.escritorio

import es.rafael.calcnumerica.nativa.CalculadoraApp
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Los ajustes que en ordenador empiezan distinto que en el móvil: los campos se escriben con el teclado físico (el teclado de la app, oculto),
 * solo la primera vez: si luego se vuelve a encender en Ajustes, se respeta.
 */
class AjustesOrdenadorTest {
    private fun app(datos: File): CalculadoraApp {
        System.setProperty("calculadora.datos", datos.absolutePath)
        return CalculadoraApp()
    }

    @Test
    fun `en ordenador el teclado de la app empieza oculto y se respeta si se vuelve a encender`() = runBlocking {
        val datos = File("build/datos-ajustes-ordenador").apply { deleteRecursively(); mkdirs() }
        val primera = app(datos)
        primera.sesion.esperarCarga()
        primera.aplicarAjustesDeOrdenador()
        assertFalse(primera.sesion.ajustes.value.tecladoAppEnModulos, "la primera vez, sin el teclado de la app")
        // quien lo quiera lo enciende en Ajustes, y al volver a abrir sigue encendido
        primera.sesion.cambiarAjustes { it.copy(tecladoAppEnModulos = true) }
        primera.cerrar()
        val segunda = app(datos)
        segunda.sesion.esperarCarga()
        segunda.aplicarAjustesDeOrdenador()
        assertTrue(segunda.sesion.ajustes.value.tecladoAppEnModulos, "lo elegido en Ajustes se respeta")
        segunda.cerrar()
    }
}
