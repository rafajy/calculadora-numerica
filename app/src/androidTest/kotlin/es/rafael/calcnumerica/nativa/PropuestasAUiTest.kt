package es.rafael.calcnumerica.nativa

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertContentDescriptionContains
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.unit.dp
import es.rafael.calcnumerica.nativa.datos.Densidad
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import es.rafael.calcnumerica.nativa.datos.EstiloInterfaz
import es.rafael.calcnumerica.nativa.datos.Paleta
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/**
 * Propuestas de interfaz del agente A («Atlas», `respuestas/A/entrega/cambios_A.md`), en la app real. Cada prueba lleva el identificador de su
 * ficha y comprueba sus criterios de aceptación que se pueden medir.
 */
@RunWith(AndroidJUnit4::class)
class PropuestasAUiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private val sesion get() = ApplicationProvider.getApplicationContext<CalculadoraApp>().sesion

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    /** ¿El texto con la etiqueta [etiqueta] se ve entero (sin «…» ni líneas de menos)? */
    private fun sinCortar(etiqueta: String): Boolean {
        val nodo = regla.onNodeWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNode()
        val maquetas = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
        nodo.config[androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult].action?.invoke(maquetas)
        return maquetas.isNotEmpty() && maquetas.none { it.hasVisualOverflow }
    }

    private fun abrirAjustes() {
        regla.onNodeWithTag("boton_perfil").performClick()
        regla.onNodeWithTag("menu_ajustes").performClick()
        regla.onNodeWithTag("pantalla_ajustes").assertIsDisplayed()
    }

    /** A-001: «Estilo: Actual / Atlas» en Aspecto; Atlas trae «Azul mineral» y volver a Actual la devuelve; las demás paletas siguen ahí. */
    @Test
    fun a001ElEstiloAtlasSeEligeYSeDeshace() {
        abrirAjustes()
        regla.onNodeWithTag("aj_estilo_atlas").performScrollTo().performClick()
        regla.waitUntil(5_000) { sesion.ajustes.value.estilo == EstiloInterfaz.ATLAS }
        assertEquals(Paleta.AZUL_MINERAL, sesion.ajustes.value.paleta)
        for (p in Paleta.entries) assertTrue("falta la paleta $p", existe("aj_paleta_${p.name.lowercase()}"))
        regla.onNodeWithTag("aj_estilo_actual").performScrollTo().performClick()
        regla.waitUntil(5_000) { sesion.ajustes.value.estilo == EstiloInterfaz.ACTUAL }
        assertEquals(Paleta.AZUL_PIZARRA, sesion.ajustes.value.paleta)
    }

    private fun abrirModulo(modulo: String, pantalla: String) {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag(modulo).performScrollTo().performClick()
        regla.onNodeWithTag(pantalla).assertIsDisplayed()
    }

    /** El margen izquierdo del contenido de Raíces: dónde empieza su fila de ejemplos, que ocupa todo el ancho. */
    private fun margenDeRaices(): androidx.compose.ui.unit.Dp {
        abrirModulo("modulo_raices", "pantalla_raices")
        val m = regla.onNodeWithTag("fila_ejemplos").getUnclippedBoundsInRoot().left
        regla.onNodeWithTag("boton_volver").performClick()
        return m
    }

    /** A-002: «Densidad de la interfaz»: Atlas, Compacta por omisión (margen 10 dp); Normal, 14 dp; y la elección se guarda. */
    @Test
    fun a002LaDensidadCambiaLosMargenesYSeGuarda() {
        val actual = margenDeRaices()
        assertEquals("Actual conserva su margen", 12f, actual.value, 0.6f)
        kotlinx.coroutines.runBlocking { sesion.cambiarAjustes { it.copy(estilo = EstiloInterfaz.ATLAS) } }
        regla.waitUntil(5_000) { sesion.ajustes.value.estilo == EstiloInterfaz.ATLAS }
        regla.waitForIdle()
        assertEquals(10f, margenDeRaices().value, 0.6f)
        abrirAjustes()
        regla.onNodeWithTag("aj_densidad_normal").performScrollTo().performClick()
        regla.waitUntil(5_000) { sesion.ajustes.value.densidad == Densidad.NORMAL }
        regla.onNodeWithTag("boton_volver").performClick()
        assertEquals(14f, margenDeRaices().value, 0.6f)
    }

    /** A-004: el menú «Más» conserva todas sus entradas (con su icono) y marca el perfil de teclado en uso, también para TalkBack. */
    @Test
    fun a004ElMenuMasMarcaElPerfilYConservaSusEntradas() {
        regla.onNodeWithTag("boton_perfil").performClick()
        for (e in listOf("menu_que_hago", "menu_recientes", "menu_ajustes", "menu_ayuda")) regla.onNodeWithTag(e).assertIsDisplayed()
        regla.onNodeWithTag("perfil_general").assertIsDisplayed().assertIsSelected()
        for (p in listOf("perfil_algebra", "perfil_complejos", "perfil_ciencias")) regla.onNodeWithTag(p).assertIsDisplayed().assertIsNotSelected()
        regla.onNodeWithTag("perfil_ciencias").performClick()
        regla.waitUntil(5_000) { sesion.ajustes.value.perfilTeclado == "CIENCIAS" }
        regla.onNodeWithTag("boton_perfil").performClick()
        regla.onNodeWithTag("perfil_ciencias").assertIsSelected()
        regla.onNodeWithTag("perfil_general").assertIsNotSelected()
    }

    /**
     * A-005: las tareas de Inicio en dos columnas de igual ancho, con su texto entero (la tarjeta abarca el título y los métodos, sin cortarlos) y
     * de al menos 48 dp; siguen abriendo su módulo.
     */
    @Test
    fun a005LasTareasDeInicioEnDosColumnasConSuTextoEntero() {
        regla.onNodeWithTag("barra_inicio").performClick()
        regla.onNodeWithTag("pantalla_inicio").assertIsDisplayed()
        val cuenta = regla.onNodeWithTag("ini_tarea_cuenta").getUnclippedBoundsInRoot()
        val ecuacion = regla.onNodeWithTag("ini_tarea_ecuacion").getUnclippedBoundsInRoot()
        assertEquals("dos columnas de igual ancho", (cuenta.right - cuenta.left).value, (ecuacion.right - ecuacion.left).value, 0.6f)
        assertTrue("la segunda tarea no va a la derecha de la primera", ecuacion.left >= cuenta.right)
        for (tarea in listOf("cuenta", "ecuacion", "dibujar", "derivar", "integrar", "matrices", "estadistica", "edo", "todo")) {
            val nodo = regla.onNodeWithTag("ini_tarea_$tarea").performScrollTo()
            val b = nodo.getUnclippedBoundsInRoot()
            assertTrue("$tarea mide menos de 48 dp", b.bottom - b.top >= 48.dp)
            // sin «…»: el texto de los métodos no se corta (antes, 3 líneas como mucho)
            assertTrue("los métodos de $tarea se cortan", sinCortar("ini_tarea_${tarea}_metodos"))
        }
        regla.onNodeWithTag("ini_tarea_ecuacion").performScrollTo().performClick()
        regla.onNodeWithTag("pantalla_raices").assertIsDisplayed()
    }

    /**
     * A-006: en el catálogo, cada módulo en una fila más baja (en g09, Raíces medía 335×116 dp) con su estrella de favorito aparte, de 48×48 dp,
     * sin solaparse con la zona que abre el módulo; siguen los 82 registros y la vista compacta no cambia.
     */
    @Test
    fun a006ElCatalogoMasCompactoConLaEstrellaDe48() {
        regla.onNodeWithTag("boton_modulos").performClick()
        val fila = regla.onNodeWithTag("modulo_raices").performScrollTo().getUnclippedBoundsInRoot()
        val estrella = regla.onNodeWithTag("favorito_raices").getUnclippedBoundsInRoot()
        assertTrue("la fila de Raíces mide ${fila.bottom - fila.top}", fila.bottom - fila.top < 100.dp)
        assertTrue("la estrella mide ${estrella.right - estrella.left} × ${estrella.bottom - estrella.top}", estrella.right - estrella.left >= 48.dp && estrella.bottom - estrella.top >= 48.dp)
        assertTrue("la estrella se solapa con la zona que abre el módulo", estrella.left >= fila.right - 0.5.dp)
        assertTrue("la tarea de Raíces se corta", sinCortar("tarea_modulo_raices"))
        regla.onNodeWithTag("favorito_raices").performClick()
        regla.waitUntil(5_000) { existe("fav_modulo_raices") }
        assertEquals(false, sesion.ajustes.value.catalogoCompacto)
    }

    /** A-007: los resultados de Buscar, filas de al menos 48 dp, el detalle entero (antes, 2 líneas como mucho) y la acción alineada a la derecha. */
    @Test
    fun a007LosResultadosDeBuscarAlineadosYEnteros() {
        regla.onNodeWithTag("barra_buscar").performClick()
        regla.onNodeWithTag("bus_campo").performTextInput("raiz")
        regla.waitUntil(5_000) { existe("bus_resultado_0") }
        for (i in 0 until 4) {
            val fila = regla.onNodeWithTag("bus_resultado_$i").performScrollTo().getUnclippedBoundsInRoot()
            assertTrue("el resultado $i mide menos de 48 dp", fila.bottom - fila.top >= 48.dp)
            val accion = regla.onNodeWithTag("bus_resultado_${i}_accion", useUnmergedTree = true).getUnclippedBoundsInRoot()
            assertTrue("la acción de $i no va a la derecha", fila.right - accion.right < 16.dp)
            if (existe("bus_resultado_${i}_detalle")) assertTrue("el detalle de $i se corta", sinCortar("bus_resultado_${i}_detalle"))
        }
    }

    /** Dónde empieza (dp desde arriba) el campo «a» de Raíces recién abierto. */
    private fun alturaDeA(): Float {
        abrirModulo("modulo_raices", "pantalla_raices")
        val a = regla.enFormulario("rz_a").getUnclippedBoundsInRoot().top.value + 0f
        regla.onNodeWithTag("boton_volver").performClick()
        return a
    }

    /**
     * A-008: las ayudas del método («Ficha del método», «¿Qué método uso?» y «Cómo funciona») juntas, a la vista y de al menos 48 dp; y en Atlas
     * (densidad compacta) el formulario de Raíces sube: en g01, «a» quedaba a 841 dp.
     */
    @Test
    fun a008LasAyudasDelMetodoJuntasYElFormularioMasArriba() {
        abrirModulo("modulo_raices", "pantalla_raices")
        val bloque = regla.enFormulario("ayuda_metodo").getUnclippedBoundsInRoot()
        for (e in listOf("enlace_ficha", "asistente_boton", "rz_como_funciona")) {
            val b = regla.enFormulario(e).assertIsDisplayed().getUnclippedBoundsInRoot()
            assertTrue("$e mide menos de 48 dp", b.bottom - b.top >= 48.dp)
            assertTrue("$e no va con las otras ayudas", b.top >= bloque.top - 0.5.dp && b.bottom <= bloque.bottom + 0.5.dp)
        }
        regla.onNodeWithTag("boton_volver").performClick()
        val actual = alturaDeA()
        kotlinx.coroutines.runBlocking { sesion.cambiarAjustes { it.copy(estilo = EstiloInterfaz.ATLAS) } }
        regla.waitUntil(5_000) { sesion.ajustes.value.estilo == EstiloInterfaz.ATLAS }
        val atlas = alturaDeA()
        assertTrue("«a» no sube en Atlas: $actual → $atlas dp", atlas <= actual - 30f)
    }

    /** Raíces con su primer ejemplo (x³ − 2x − 5 en [2, 3]), calculado. */
    private fun raicesCalculada() {
        abrirModulo("modulo_raices", "pantalla_raices")
        regla.tocarEjemplo("rz_ejemplo")
        regla.enFormulario("rz_calcular").performScrollTo().performClick()
        regla.waitUntil(30_000) { existe("tarjeta_resultado_rz") }
        regla.waitForIdle()
    }

    private fun limites(etiqueta: String) = regla.onNodeWithTag(etiqueta, useUnmergedTree = true).getUnclippedBoundsInRoot()

    /** A-009: tras calcular, la cifra principal y justo debajo el veredicto, los dos en la primera pantalla (en g01, el veredicto a 791 dp). */
    @Test
    fun a009LaCifraYJustoDebajoElVeredicto() {
        raicesCalculada()
        val cifra = limites("texto_valor_rz")
        val banda = limites("banda_veredicto_rz")
        assertTrue("el veredicto no va justo después de la cifra: $cifra / $banda", banda.top >= cifra.bottom && banda.top - cifra.bottom < 40.dp)
        regla.onNodeWithTag("estado_resultado_rz", useUnmergedTree = true).assertIsDisplayed()
        assertTrue("el veredicto no se ve sin desplazarse: $banda", banda.bottom < regla.onRoot().getUnclippedBoundsInRoot().bottom)
    }

    /** A-010: error estimado, tolerancia, iteraciones y tiempo en una rejilla de dos columnas de igual ancho, tras el veredicto. */
    @Test
    fun a010LasMetricasEnUnaRejilla() {
        raicesCalculada()
        val banda = limites("banda_veredicto_rz")
        val celdas = listOf("metrica_error_rz", "metrica_tolerancia_rz", "metrica_iteraciones_rz", "metrica_tiempo_rz").map { it to limites(it) }
        for ((e, b) in celdas) assertTrue("$e no va tras el veredicto", b.top >= banda.bottom - 0.5.dp)
        val (error, tol) = celdas[0].second to celdas[1].second
        assertEquals("dos columnas de igual ancho", (error.right - error.left).value, (tol.right - tol.left).value, 0.6f)
        assertTrue("la tolerancia no va a la derecha del error", tol.left >= error.right)
        regla.onNodeWithTag("metrica_tolerancia_rz").assertTextContains("1e-12", substring = true)
        regla.onNodeWithTag("metrica_tolerancia_rz").assertContentDescriptionContains("Tolerancia", substring = true)
    }

    /** A-011: en Atlas, «Interpretación y precisión» va plegada tras cada cálculo y se abre con un toque; en Actual, la frase sigue a la vista. */
    @Test
    fun a011LaInterpretacionPlegadaEnAtlas() {
        raicesCalculada()
        regla.onNodeWithTag("interpretacion_rz").performScrollTo().assertIsDisplayed()
        regla.onNodeWithTag("boton_volver").performClick()
        kotlinx.coroutines.runBlocking { sesion.cambiarAjustes { it.copy(estilo = EstiloInterfaz.ATLAS) } }
        regla.waitUntil(5_000) { sesion.ajustes.value.estilo == EstiloInterfaz.ATLAS }
        raicesCalculada()
        assertTrue("la interpretación se ve sin abrirla", !existe("interpretacion_rz"))
        regla.onNodeWithTag("interpretacion_precision_rz").performScrollTo().performClick()
        regla.onNodeWithTag("interpretacion_rz").performScrollTo().assertTextContains("f se anula", substring = true)
        // un cálculo nuevo la vuelve a plegar
        regla.onNodeWithTag("cabecera_calcular").performClick()
        regla.waitUntil(30_000) { !existe("interpretacion_rz") }
    }

    /**
     * A-012: las acciones (Guardar, Copiar, Informe PDF…) justo tras el bloque principal, antes que las gráficas, en un resultado de una cifra
     * (Raíces); en uno cuya salida principal no es un número (EDO), la gráfica sigue antes que las acciones.
     */
    @Test
    fun a012LasAccionesAntesQueLasGraficas() {
        raicesCalculada()
        val acciones = limites("acciones_resultado_rz")
        assertTrue("las acciones de Raíces no van antes que las gráficas", acciones.bottom <= limites("carrusel_rz").top + 0.5.dp)
        val orden = listOf("boton_copiar_rz", "boton_pdf_rz").map { limites(it) }
        val guardar = regla.onAllNodesWithTag("boton_guardar_rz_0", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        if (guardar) assertTrue("Guardar no va primero", limites("boton_guardar_rz_0").left < orden[0].left || limites("boton_guardar_rz_0").top < orden[0].top)
        assertTrue("Copiar no va antes que el informe", orden[0].left < orden[1].left || orden[0].top < orden[1].top)
        regla.onNodeWithTag("boton_volver").performClick()
        abrirModulo("modulo_edo", "pantalla_edo")
        // el primer ejemplo, como en ArmazonTodosTest
        regla.onNodeWithTag("seccion_ejemplos").performScrollTo().performClick()
        val ejemplo = androidx.compose.ui.test.hasAnyAncestor(androidx.compose.ui.test.hasTestTag("fila_ejemplos")) and androidx.compose.ui.test.hasClickAction() and
            !androidx.compose.ui.test.hasTestTag("seccion_ejemplos")
        regla.onAllNodes(ejemplo).onFirst().performScrollTo().performClick()
        regla.onNodeWithTag("cabecera_calcular").performClick()
        regla.waitUntil(60_000) { existe("tarjeta_resultado_ed") }
        regla.waitForIdle()
        assertTrue("en EDO la gráfica no va antes que las acciones", limites("carrusel_ed").bottom <= limites("acciones_resultado_ed").top + 0.5.dp)
    }
}
