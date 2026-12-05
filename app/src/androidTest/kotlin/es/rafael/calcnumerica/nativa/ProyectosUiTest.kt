package es.rafael.calcnumerica.nativa

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import es.rafael.calcnumerica.core.common.Valor
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/** Fase 2C en la interfaz real: proyectos aislados, crear, abrir, renombrar, duplicar, borrar y copias de recuperación. */
@RunWith(AndroidJUnit4::class)
class ProyectosUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private val sesion get() = ApplicationProvider.getApplicationContext<CalculadoraApp>().sesion

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun irAProyectos() {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_proyectos").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("modulo_proyectos").performClick()
        regla.onNodeWithTag("pantalla_proyectos").assertIsDisplayed()
    }

    private fun crear(nombre: String) {
        regla.onNodeWithTag("boton_nuevo_proyecto").performClick()
        regla.onNodeWithTag("campo_proyecto_nombre").performTextReplacement(nombre)
        regla.onNodeWithTag("boton_proyecto_guardar").performClick()
    }

    private fun idDe(nombre: String): Long = sesion.proyectos.value.first { it.nombre == nombre }.id

    @Test
    fun elCatalogoMuestraElProyectoAbiertoYHayUnProyectoInicial() {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_proyectos").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("modulo_proyectos").assertTextContains("Proyecto 1", substring = true)
        irAProyectosDesdeCatalogo()
        regla.onNodeWithTag("proyecto_nombre_${idDe("Proyecto 1")}", useUnmergedTree = true).assertTextContains("abierto", substring = true)
        regla.onNodeWithTag("proyecto_borrar_${idDe("Proyecto 1")}").assertIsNotEnabled() // el único no se borra
    }

    private fun irAProyectosDesdeCatalogo() {
        regla.onNodeWithTag("modulo_proyectos").performScrollTo().performClick()
        regla.onNodeWithTag("pantalla_proyectos").assertIsDisplayed()
    }

    @Test
    fun crearUnProyectoLoAbreYEmpiezaVacio() {
        runBlocking { sesion.definir("a=3") }
        irAProyectos()
        crear("Física")
        regla.waitUntil(10_000) { sesion.proyectoActivo.value.nombre == "Física" }
        regla.onNodeWithTag("aviso_texto", useUnmergedTree = true).assertTextContains("Física", substring = true)
        assertTrue("el proyecto nuevo no ve las variables del otro", sesion.definiciones.value.variables.isEmpty())
        regla.onNodeWithTag("proyecto_nombre_${idDe("Física")}", useUnmergedTree = true).assertTextContains("abierto", substring = true)
    }

    @Test
    fun unNombreInvalidoOrepetidoDejaElDialogoAbiertoConSuMotivo() {
        irAProyectos()
        crear("   ")
        regla.waitUntil(5_000) { existe("texto_error_proyecto") }
        regla.onNodeWithTag("texto_error_proyecto").assertTextContains("vacío", substring = true)
        regla.onNodeWithTag("campo_proyecto_nombre").performTextReplacement("Dos")
        regla.onNodeWithTag("boton_proyecto_guardar").performClick()
        regla.waitUntil(10_000) { !existe("dialogo_proyecto") }
        regla.onNodeWithTag("proyecto_renombrar_${idDe("Proyecto 1")}").performClick()
        regla.onNodeWithTag("campo_proyecto_nombre").performTextReplacement("dos")
        regla.onNodeWithTag("boton_proyecto_guardar").performClick()
        // la comprobación del nombre es asíncrona: se espera al motivo (lote 5: con la rejilla de acciones, API 24 llegaba antes que él)
        regla.waitUntil(5_000) { existe("texto_error_proyecto") }
        regla.onNodeWithTag("texto_error_proyecto").assertTextContains("ya hay", substring = true)
        regla.onNodeWithTag("campo_proyecto_nombre").performTextReplacement("Uno")
        regla.onNodeWithTag("boton_proyecto_guardar").performClick()
        regla.waitUntil(10_000) { sesion.proyectos.value.any { it.nombre == "Uno" } }
    }

    @Test
    fun cambiarDeProyectoCambiaLasVariablesYLaPantallaDeLaCalculadora() {
        runBlocking {
            sesion.definir("a=3")
            sesion.crearProyecto("Otro", activar = false)
        }
        irAProyectos()
        regla.onNodeWithTag("proyecto_abrir_${idDe("Otro")}").performClick()
        regla.waitUntil(10_000) { sesion.proyectoActivo.value.nombre == "Otro" }
        assertTrue(sesion.definiciones.value.variables.isEmpty())
        regla.onNodeWithTag("proyecto_abrir_${idDe("Proyecto 1")}").performClick()
        regla.waitUntil(10_000) { sesion.proyectoActivo.value.nombre == "Proyecto 1" }
        assertEquals(listOf("a"), sesion.definiciones.value.variables.map { it.nombre })
        assertEquals(3.0, ((sesion.interprete.valorDe("a")) as Valor.Escalar).valor, 0.0)
    }

    @Test
    fun duplicarCopiaLasVariablesYBorrarPideConfirmacion() {
        runBlocking { sesion.definir("a=3; f(x)=x*a") }
        irAProyectos()
        regla.onNodeWithTag("proyecto_duplicar_${idDe("Proyecto 1")}").performClick()
        regla.waitUntil(10_000) { sesion.proyectos.value.size == 2 }
        val copia = sesion.proyectos.value.first { it.nombre != "Proyecto 1" }
        assertEquals("Proyecto 1 (copia)", copia.nombre)
        regla.onNodeWithTag("proyecto_borrar_${copia.id}").performScrollTo().performClick()
        regla.onNodeWithTag("dialogo_borrar_proyecto").assertIsDisplayed()
        regla.onNodeWithTag("boton_borrar_proyecto_confirmar").performClick()
        regla.waitUntil(10_000) { sesion.proyectos.value.size == 1 }
        assertEquals("el original no se toca", listOf("a"), sesion.definiciones.value.variables.map { it.nombre })
    }

    @Test
    fun laCopiaDeRecuperacionSeListaYSeRestauraComoProyectoNuevo() {
        runBlocking {
            sesion.definir("importante=42")
            sesion.hacerCopiaDeRecuperacion()
        }
        val original = sesion.proyectoActivo.value.id
        irAProyectos()
        regla.onNodeWithTag("copia_restaurar_0").performScrollTo().assertIsDisplayed().performClick()
        // la lista de proyectos se publica antes de terminar de abrir el restaurado, y el ORIGINAL también tiene «importante»: se espera a
        // que el activo sea el nuevo y a que tenga ya sus definiciones (si no, la espera podía cumplirse con el original justo antes del cambio)
        regla.waitUntil(10_000) {
            sesion.proyectos.value.size == 2 && sesion.proyectoActivo.value.id != original && sesion.interprete.valorDe("importante") != null
        }
        assertEquals(42.0, ((sesion.interprete.valorDe("importante")) as Valor.Escalar).valor, 0.0)
        assertTrue(sesion.proyectoActivo.value.nombre.startsWith("Proyecto 1"))
    }

    @Test
    fun sinCopiasSeAvisa() {
        irAProyectos()
        regla.onNodeWithTag("sin_copias").performScrollTo().assertIsDisplayed()
    }
}
