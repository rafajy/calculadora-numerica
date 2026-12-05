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
import androidx.compose.ui.test.performClick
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
                val nodo = regla.enFormulario(tag)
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

    /** Fase 20B: la lista compacta (rejilla) con el buscador, y la sección de módulos de Ajustes abierta, caben en los tres tamaños. */
    @Test
    fun laListaCompactaYLosModulosDeAjustesCaben() {
        var compacta by mutableStateOf(true)
        montar { CatalogoScreen(onVolver = {}, onAbrir = {}, nivel = Nivel.AVANZADO, compacta = compacta, ocultos = setOf(Modulo.EDO)) }
        comprobar(listOf("cat_buscar", "boton_ayuda", "cat_ocultos") + Niveles.modulos(Nivel.AVANZADO).filter { it != Modulo.EDO }.map { "modulo_${it.name.lowercase()}" })
        for ((w, h) in listOf(320 to 640, 360 to 780, 640 to 360)) {
            ancho = w
            alto = h
            regla.waitForIdle()
            // en la rejilla, dos módulos seguidos no se solapan y cada celda se puede pulsar (48 dp de alto)
            val r1 = regla.onNodeWithTag("modulo_calculadora").performScrollTo().getUnclippedBoundsInRoot()
            val r2 = regla.onNodeWithTag("modulo_variables_funciones").performScrollTo().getUnclippedBoundsInRoot()
            assertTrue("celdas solapadas en ${w}x$h: $r1 $r2", r1.right <= r2.left + 0.5.dp || r1.bottom <= r2.top + 0.5.dp)
            assertTrue("celda baja en ${w}x$h: $r1", r1.bottom - r1.top >= 47.5.dp)
        }
        regla.onNodeWithTag("modulo_edo").assertDoesNotExist()
        // y la detallada con el mismo buscador
        compacta = false
        comprobar(listOf("cat_buscar", "modulo_calculadora", "modulo_raices"))
    }

    /** Fase 29B: por campo (los 21 campos abiertos, con favoritos y recientes arriba), en lista y en rejilla, todo cabe en los tres tamaños. */
    @Test
    fun elCatalogoPorCampoCabe() {
        var compacta by mutableStateOf(false)
        montar {
            CatalogoScreen(
                onVolver = {}, onAbrir = {}, nivel = Nivel.SIMPLE, compacta = compacta, porCampo = true,
                recientes = listOf(Modulo.EDO, Modulo.RAICES, Modulo.FOURIER, Modulo.SCHRODINGER_TIEMPO), favoritos = listOf(Modulo.APLICACIONES_INTEGRAL, Modulo.MATRICES),
            )
        }
        for (c in es.rafael.calcnumerica.nativa.dominio.Campo.entries) regla.onNodeWithTag("campo_${c.name.lowercase()}").performScrollTo().performClick()
        for (lista in listOf(false, true)) {
            compacta = lista
            comprobar(
                listOf("cat_orden_campo", "nivel_simple", "nivel_avanzado", "cat_nota_campo", "fav_modulo_matrices", "cat_recientes") +
                    es.rafael.calcnumerica.nativa.dominio.Campo.entries.map { "campo_${it.name.lowercase()}" } + Modulo.entries.map { "modulo_${it.name.lowercase()}" } +
                    listOf("favorito_raices", "favorito_aplicaciones_integral", "favorito_matrices"),
            )
        }
    }

    /** Fase 29B, revisada: lo de encima de los módulos es compacto; en 360×780, con favoritos y recientes, la lista empieza en la primera mitad (la barra con la Calculadora, que siempre está, ocupa 107 dp). */
    @Test
    fun laListaDeModulosEmpiezaPronto() {
        var porCampo by mutableStateOf(false)
        montar {
            CatalogoScreen(
                onVolver = {}, onAbrir = {}, nivel = Nivel.AVANZADO, porCampo = porCampo, proyectoActivo = "Proyecto 1",
                recientes = listOf(Modulo.EDO, Modulo.RAICES, Modulo.FOURIER, Modulo.MATRICES), favoritos = listOf(Modulo.INTEGRALES, Modulo.DERIVADAS),
            )
        }
        ancho = 360
        alto = 780
        for (c in listOf(false, true)) {
            porCampo = c
            regla.waitForIdle()
            val marco = regla.onNodeWithTag("marco").getUnclippedBoundsInRoot()
            val primero = regla.onNodeWithTag(if (c) "campo_numeros" else "modulo_calculadora").getUnclippedBoundsInRoot()
            val partes = listOf("cat_buscar", "selector_nivel", "fav_modulo_integrales", "cat_recientes").joinToString { t -> "$t=" + regla.onNodeWithTag(t).getUnclippedBoundsInRoot().let { "${it.top - marco.top}..${it.bottom - marco.top}" } }
            // la cabecera propia del catálogo (buscador, nivel, favoritos y recientes) no pasa de la mitad de lo que queda bajo la barra de la app; la
            // barra se descuenta porque, desde A-003, en 360×780 va en dos filas (54 dp más)
            val barra = regla.onNodeWithTag("barra_app").getUnclippedBoundsInRoot().bottom
            assertTrue("la lista empieza muy abajo (por campo: $c): ${primero.top - marco.top}; barra hasta ${barra - marco.top}; $partes", primero.top - barra <= (marco.top + 780.dp - barra) / 2)
        }
    }

    @Test
    fun losModulosDeAjustesCaben() {
        montar { AjustesContenido(EstadoAjustes(AjustesApp(modulosOcultos = setOf("EDO")), Proyecto(1, "P", nivel = Nivel.SIMPLE)), AccionesAjustes(), {}) }
        regla.onNodeWithTag("aj_modulos_abrir").performScrollTo().performClick()
        comprobar(listOf("aj_lista_detallada", "aj_lista_compacta", "aj_modulos_abrir", "aj_modulos_nota") + Modulo.entries.filter { it != Modulo.CALCULADORA }.map { "aj_modulo_${it.name.lowercase()}" })
        regla.onNodeWithTag("aj_modulo_calculadora").assertDoesNotExist()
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
        comprobar((0 until 7).flatMap { i -> (0 until 6).map { j -> "tecla_${i}_$j" } } + listOf("boton_calcular_abajo", "boton_calcular_abajo", "boton_modulos"), desplazar = false)
    }

    @Test
    fun enPantallaDivididaLaCalculadoraSigueEntera() {
        // la mitad de un móvil de 411 × 914 dp: en vertical (arriba o abajo) y en horizontal (izquierda o derecha); y un móvil pequeño partido
        montar { CalculadoraContenido(EstadoCalculadora(), AccionesCalculadora.Vacias) }
        comprobar(
            (0 until 7).flatMap { i -> (0 until 6).map { j -> "tecla_${i}_$j" } } + listOf("boton_calcular_abajo", "boton_calcular_abajo", "boton_modulos", "editor_propio"),
            desplazar = true, // en vertical la columna se desplaza (en horizontal, dos paneles: no hace falta)
            tamanos = listOf(411 to 440, 450 to 411, 360 to 380),
        )
    }
}
