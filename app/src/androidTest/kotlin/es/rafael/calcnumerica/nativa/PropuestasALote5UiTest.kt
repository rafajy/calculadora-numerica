package es.rafael.calcnumerica.nativa

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import es.rafael.calcnumerica.core.common.Nivel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/** Lote 5 de las propuestas de A (A-027 a A-032) en la app real: cada prueba lleva el identificador de su ficha. */
@RunWith(AndroidJUnit4::class)
class PropuestasALote5UiTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private val sesion get() = ApplicationProvider.getApplicationContext<CalculadoraApp>().sesion

    private fun existe(etiqueta: String) = regla.onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    /** Los límites de [etiqueta] en dp, enteros aunque parte quede fuera de la pantalla (sin fusionar, para llegar a los botones de las tarjetas). */
    private fun caja(etiqueta: String): Rect {
        val r = regla.onNodeWithTag(etiqueta, useUnmergedTree = true).getUnclippedBoundsInRoot()
        return Rect(r.left.value, r.top.value, r.right.value, r.bottom.value)
    }

    private fun abrirModulo(modulo: String, nivel: Nivel = Nivel.AVANZADO) {
        runBlocking { sesion.cambiarNivel(nivel) }
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag(modulo).performScrollTo().performClick()
    }

    /** Cada etiqueta mide al menos 48 dp de alto (con medio dp de redondeo). */
    private fun miden48(vararg etiquetas: String) {
        for (e in etiquetas) assertTrue("$e mide ${caja(e).height} dp de alto", caja(e).height >= 47.5f)
    }

    /**
     * Las [etiquetas] forman una rejilla de [contenedor]: todas del mismo ancho, en filas que ocupan todo el contenedor (como mucho con el último
     * solo, a lo ancho).
     */
    private fun enRejilla(contenedor: String, etiquetas: List<String>) {
        val c = caja(contenedor)
        val filas = etiquetas.map { caja(it) }.groupBy { it.top.toInt() }
        for ((_, fila) in filas) {
            assertEquals("la fila empieza en el borde de $contenedor", c.left, fila.minOf { it.left }, 1.5f)
            assertEquals("la fila acaba en el borde de $contenedor", c.right, fila.maxOf { it.right }, 1.5f)
        }
        val completas = filas.values.filter { it.size == filas.values.maxOf { f -> f.size } }.flatten()
        val ancho = completas.first().width
        for (r in completas) assertEquals("los elementos de $contenedor tienen el mismo ancho", ancho, r.width, 1.5f)
    }

    /** A-027: los seis modos de Gráficos 3D en una rejilla de 48 dp; tras dibujar, la cámara (Vista inicial, +, −) en una fila a lo ancho. */
    @Test
    fun a027LosModosDe3DEnRejillaYLaCamaraALoAncho() {
        abrirModulo("modulo_graficos_3d")
        val modos = listOf("superficie", "curva", "parametrica", "revolucion", "implicita", "campo").map { "td_tipo_$it" }
        regla.enFormulario("td_tipos").performScrollTo()
        miden48(*modos.toTypedArray())
        enRejilla("td_tipos", modos)
        regla.elegirEjemplo("td_ej_ondas")
        regla.enFormulario("td_dibujar").performScrollTo().performClick()
        regla.waitUntil(60_000) { existe("td_lienzo") }
        regla.enFormulario("td_vista_inicial").performScrollTo()
        miden48("td_vista_inicial", "td_acercar", "td_alejar")
        assertEquals("+ y − van en la fila de Vista inicial", caja("td_vista_inicial").top, caja("td_alejar").top, 1f)
        assertEquals("la fila de la cámara llega al borde", caja("td_camara").right, caja("td_alejar").right, 1.5f)
    }

    /** A-027: en Gráficos 2D (nivel Intermedio), los siete modos en una rejilla de 48 dp; Gráficos sigue abriendo con su lienzo. */
    @Test
    fun a027LosModosDe2DEnRejilla() {
        abrirModulo("modulo_graficos", Nivel.INTERMEDIO)
        regla.onNodeWithTag("grafico_lienzo").assertExists()
        val modos = regla.onAllNodesWithTag("grafico_modos", useUnmergedTree = true).fetchSemanticsNodes()
        assertTrue("falta la rejilla de modos", modos.isNotEmpty())
        val etiquetas = es.rafael.calcnumerica.nativa.ui.graficos.ModoGrafico.entries.map { "grafico_modo_${it.name}" }
        regla.onNodeWithTag("grafico_modos").performScrollTo()
        miden48(*etiquetas.toTypedArray())
        enRejilla("grafico_modos", etiquetas)
    }

    /** A-028: el paso a paso de Raíces empieza en el paso 1, con «anterior» desactivado, botones de 48 dp y «siguiente» avanza; no se mueve solo. */
    @Test
    fun a028ElPasoAPasoDeRaicesSeLlevaAMano() {
        abrirModulo("modulo_raices", Nivel.SIMPLE)
        regla.tocarEjemplo("rz_ejemplo")
        regla.enFormulario("rz_calcular").performScrollTo().performClick()
        regla.waitUntil(30_000) { existe("tarjeta_resultado_rz") }
        if (!existe("rz_paso_a_paso")) regla.onNodeWithTag("rz_seccion_pasos").performScrollTo().performClick()
        regla.waitUntil(5_000) { existe("rz_paso_numero") }
        regla.onNodeWithTag("rz_paso_numero").performScrollTo().assertTextContains("Paso 1 de", substring = true)
        regla.onNodeWithTag("rz_paso_anterior").assertIsNotEnabled()
        miden48("rz_paso_anterior", "rz_paso_siguiente")
        assertTrue(caja("rz_paso_anterior").width >= 47.5f)
        regla.mainClock.advanceTimeBy(3_000)
        regla.onNodeWithTag("rz_paso_numero").assertTextContains("Paso 1 de", substring = true)
        regla.onNodeWithTag("rz_paso_siguiente").performClick()
        regla.onNodeWithTag("rz_paso_numero").assertTextContains("Paso 2 de", substring = true)
        regla.onNodeWithTag("rz_paso_anterior").assertIsEnabled()
    }

    /** A-029: en el Cuaderno, los cuatro «+» en dos columnas y «Recalcular todo» y «Exportar a PDF» aparte, todos de 48 dp y con el texto entero. */
    @Test
    fun a029LasAccionesDelCuadernoEnRejilla() {
        abrirModulo("modulo_cuaderno")
        regla.onNodeWithTag("cu_acciones").performScrollTo()
        val anadir = listOf("expresion", "nota", "grafica", "metodo").map { "cu_anadir_$it" }
        miden48(*(anadir + listOf("cu_recalcular_todo", "cu_pdf")).toTypedArray())
        enRejilla("cu_acciones", anadir)
        assertEquals("+ Nota va al lado de + Expresión", caja("cu_anadir_expresion").top, caja("cu_anadir_nota").top, 1f)
        assertTrue("+ Gráfica va debajo", caja("cu_anadir_grafica").top > caja("cu_anadir_expresion").bottom - 1f)
        assertTrue("Recalcular y PDF, debajo de los «+»", caja("cu_recalcular_todo").top > caja("cu_anadir_metodo").bottom - 1f)
        assertEquals("Recalcular y PDF en la misma fila", caja("cu_recalcular_todo").top, caja("cu_pdf").top, 1f)
        regla.onNodeWithTag("cu_estado").assertTextContains("0", substring = true)
    }

    /** A-030: Proyectos: Nuevo e Importar arriba y las acciones de cada proyecto en rejilla de 48 dp; el único proyecto no se borra. */
    @Test
    fun a030LasAccionesDeProyectosEnRejilla() {
        abrirModulo("modulo_proyectos")
        regla.onNodeWithTag("pantalla_proyectos").assertIsDisplayed()
        val id = sesion.proyectoActivo.value.id
        miden48("boton_nuevo_proyecto", "boton_importar_json")
        val acciones = listOf("renombrar", "duplicar", "exportar", "borrar").map { "proyecto_${it}_$id" }
        miden48(*acciones.toTypedArray())
        enRejilla("proyecto_acciones_$id", acciones)
        regla.onNodeWithTag("proyecto_borrar_$id", useUnmergedTree = true).assertIsNotEnabled()
        assertTrue(existe("sin_copias") || existe("copia_0"))
    }

    /** A-031: en Programas, Guardar y Nuevo en una fila a lo ancho de 48 dp, Paso a paso de 48 dp y el ejemplo sigue dando su resultado. */
    @Test
    fun a031ProgramasConSusAccionesSeparadas() {
        abrirModulo("modulo_programas")
        regla.enFormulario("pg_guardar").performScrollTo()
        miden48("pg_guardar", "pg_nuevo", "pg_paso_a_paso")
        enRejilla("pg_acciones_fuente", listOf("pg_guardar", "pg_nuevo"))
        regla.enFormulario("pg_calcular").performScrollTo().performClick()
        regla.waitUntil(30_000) { existe("pg_valor") }
        regla.onNodeWithTag("pg_valor", useUnmergedTree = true).assertTextContains("2,094551", substring = true)
    }

    /** A-032: en el modo docente, cada área y cada ficha mide 48 dp; en Laboratorios, el selector de modo también. */
    @Test
    fun a032DocenteYLaboratorioCon48() {
        abrirModulo("modulo_modo_docente")
        regla.waitUntil(20_000) { existe("doc_lista") }
        regla.onNodeWithTag("doc_buscar").performTextReplacement("biseccion")
        regla.waitUntil(5_000) { existe("doc_ficha_biseccion") }
        miden48("doc_ficha_biseccion")
        regla.onNodeWithTag("doc_buscar").performTextReplacement("")
        regla.waitUntil(5_000) { existe("doc_area_roots") }
        miden48("doc_area_roots")
        assertFalse("la lista empieza cerrada", existe("doc_ficha_biseccion"))
        regla.onNodeWithTag("boton_volver").performClick()
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.onNodeWithTag("modulo_laboratorios").performScrollTo().performClick()
        regla.enFormulario("lab_modo").performScrollTo()
        miden48("lab_modo")
    }
}
