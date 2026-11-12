package es.rafael.calcnumerica.nativa

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.systemBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import es.rafael.calcnumerica.core.common.Nivel
import es.rafael.calcnumerica.nativa.datos.AjustesApp
import es.rafael.calcnumerica.nativa.datos.Proyecto
import es.rafael.calcnumerica.nativa.dominio.Ayuda
import es.rafael.calcnumerica.nativa.dominio.Modulo
import es.rafael.calcnumerica.nativa.dominio.Niveles
import es.rafael.calcnumerica.nativa.ui.EscalaInterfaz
import es.rafael.calcnumerica.nativa.ui.LocalNivel
import es.rafael.calcnumerica.nativa.ui.ajustes.AccionesAjustes
import es.rafael.calcnumerica.nativa.ui.ajustes.AjustesContenido
import es.rafael.calcnumerica.nativa.ui.ajustes.EstadoAjustes
import es.rafael.calcnumerica.nativa.ui.ayuda.AyudaContenido
import es.rafael.calcnumerica.nativa.ui.ayuda.SECCION_MODULOS
import es.rafael.calcnumerica.nativa.ui.calculadora.AccionesCalculadora
import es.rafael.calcnumerica.nativa.ui.calculadora.CalculadoraContenido
import es.rafael.calcnumerica.nativa.ui.calculadora.EstadoCalculadora
import es.rafael.calcnumerica.nativa.ui.modulos.CatalogoScreen
import es.rafael.calcnumerica.nativa.ui.modulos.EspecializadosScreen
import es.rafael.calcnumerica.nativa.ui.theme.CalculadoraTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Diseño de catálogo, Ajustes, Ayuda y Especializados (PLAN 15A) en 320×640, 360×780 y horizontal, y la calculadora con la escala máxima. */
@RunWith(AndroidJUnit4::class)
class NivelesDisenoTest {
    @get:Rule
    val regla = createComposeRule()

    private var ancho by mutableStateOf(320)
    private var alto by mutableStateOf(640)

    private fun montar(contenido: @Composable () -> Unit) {
        regla.setContent {
            val ventana = LocalWindowInfo.current.containerSize
            val actual = LocalDensity.current
            val densidad = minOf(ventana.width / ancho.toFloat(), ventana.height / alto.toFloat())
            CompositionLocalProvider(LocalDensity provides Density(densidad, actual.fontScale)) {
                CalculadoraTheme {
                    Box(Modifier.requiredSize(ancho.dp, alto.dp).consumeWindowInsets(WindowInsets.systemBars).testTag("marco")) { contenido() }
                }
            }
        }
    }

    private fun comprobar(etiquetas: List<String>, desplazar: Boolean = true, tamanos: List<Pair<Int, Int>> = listOf(320 to 640, 360 to 780, 640 to 360)) {
        for ((w, h) in tamanos) {
            ancho = w
            alto = h
            regla.waitForIdle()
            val marco = regla.onNodeWithTag("marco").getUnclippedBoundsInRoot()
            val dentro = DpRect(marco.left, marco.top, marco.left + w.dp, marco.top + h.dp)
            for (tag in etiquetas) {
                val nodo = regla.onNodeWithTag(tag)
                if (!desplazar) {
                    nodo.assertIsDisplayed()
                } else {
                    try {
                        nodo.performScrollTo()
                    } catch (e: AssertionError) { // sin nada que desplazar: debe verse tal cual
                        nodo.assertIsDisplayed()
                    }
                }
                val r = nodo.getUnclippedBoundsInRoot()
                assertTrue("$tag se sale del ancho en ${w}x$h: $r", r.left >= dentro.left - 0.5.dp && r.right <= dentro.right + 0.5.dp)
                assertTrue("$tag no cabe en ${w}x$h: $r", r.top >= dentro.top - 0.5.dp && r.bottom <= dentro.bottom + 0.5.dp && r.bottom - r.top > 5.dp)
            }
        }
    }

    @Test
    fun elCatalogoConCadaNivelCabe() {
        var nivel by mutableStateOf(Nivel.SIMPLE)
        montar { CatalogoScreen(onVolver = {}, onAbrir = {}, proyectoActivo = "Un proyecto con un nombre bastante largo", nivel = nivel) }
        for (n in Nivel.entries) {
            nivel = n
            val etiquetas = listOf("nivel_simple", "nivel_intermedio", "nivel_avanzado", "boton_ayuda", "boton_ajustes") +
                Niveles.modulos(n).map { "modulo_${it.name.lowercase()}" } + (if (n != Nivel.AVANZADO) listOf("cat_mas") else emptyList())
            comprobar(etiquetas)
        }
    }

    @Test
    fun losAjustesCaben() {
        montar {
            AjustesContenido(EstadoAjustes(AjustesApp(escala = 1.3f), Proyecto(1, "Un proyecto con un nombre bastante largo", nivel = Nivel.SIMPLE)), AccionesAjustes(), {})
        }
        comprobar(
            listOf("nivel_simple", "nivel_avanzado", "aj_nivel_nota", "aj_tema_sistema", "aj_tema_oscuro", "aj_escala_85", "aj_escala_130", "aj_limites_nota") +
                AjustesApp.TIEMPOS.map { "aj_tiempo_$it" } + AjustesApp.EVALUACIONES.map { "aj_evaluaciones_$it" } + listOf("aj_restablecer", "aj_restablecer_nota"),
        )
    }

    @Test
    fun laAyudaConTodoAbiertoCabe() {
        val secciones = Ayuda.cargar(InstrumentationRegistry.getInstrumentation().targetContext.resources)
        montar {
            CompositionLocalProvider(LocalNivel provides Nivel.INTERMEDIO) {
                AyudaContenido(secciones, {}, {}, {}, abiertasAlEntrar = secciones.map { it.id }.toSet() + SECCION_MODULOS)
            }
        }
        val etiquetas = secciones.flatMap { s -> listOf("ay_seccion_${s.id}") + s.ejemplos.indices.flatMap { k -> listOf("ay_ejemplo_${s.id}_$k", "ay_ejemplo_${s.id}_${k}_probar") } } +
            Modulo.entries.map { "ay_modulo_${it.name.lowercase()}" } + listOf("ay_abrir_optimizacion")
        comprobar(etiquetas)
    }

    @Test
    fun losEspecializadosCaben() {
        montar { EspecializadosScreen(onVolver = {}, onAbrir = {}) }
        comprobar(Niveles.ESPECIALIZADOS.map { "es_${it.name.lowercase()}" })
    }

    @Test
    fun conLaEscalaMaximaElTecladoSigueEnteroEnLosTresTamanos() {
        montar { EscalaInterfaz(1.3f) { CalculadoraContenido(EstadoCalculadora(), AccionesCalculadora.Vacias) } }
        comprobar((0 until 7).flatMap { i -> (0 until 6).map { j -> "tecla_${i}_$j" } } + listOf("boton_calcular_arriba", "boton_calcular_abajo", "boton_modulos"), desplazar = false)
    }

    @Test
    fun enPantallaDivididaLaCalculadoraSigueEntera() {
        // la mitad de un móvil de 411 × 914 dp: en vertical (arriba o abajo) y en horizontal (izquierda o derecha); y un móvil pequeño partido
        montar { CalculadoraContenido(EstadoCalculadora(), AccionesCalculadora.Vacias) }
        comprobar(
            (0 until 7).flatMap { i -> (0 until 6).map { j -> "tecla_${i}_$j" } } + listOf("boton_calcular_arriba", "boton_calcular_abajo", "boton_modulos", "editor_propio"),
            desplazar = true, // en vertical la columna se desplaza (en horizontal, dos paneles: no hace falta)
            tamanos = listOf(411 to 440, 450 to 411, 360 to 380),
        )
    }
}
