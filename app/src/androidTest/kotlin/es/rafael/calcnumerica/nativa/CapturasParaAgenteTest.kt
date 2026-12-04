package es.rafael.calcnumerica.nativa

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.widget.FrameLayout
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import es.rafael.calcnumerica.core.common.Nivel
import es.rafael.calcnumerica.nativa.datos.Tema
import es.rafael.calcnumerica.nativa.dominio.Modulo
import es.rafael.calcnumerica.nativa.dominio.RUTA_CALCULADORA
import es.rafael.calcnumerica.nativa.dominio.RUTA_VARIABLES
import es.rafael.calcnumerica.nativa.widget.TeclaMini
import es.rafael.calcnumerica.nativa.widget.WidgetCalculadora
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.FixMethodOrder
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters
import java.io.File

/**
 * No es una prueba: retrata la app entera para el paquete que se da a un agente externo que propone mejoras de la interfaz
 * (`paquete_agente_interfaz/`). Cada pantalla se fotografía de arriba abajo (desplazándose con la acción de semántica, sin gestos) y se vuelca su
 * árbol de elementos (etiqueta, texto, papel, estado y posición en dp) a un .txt. Solo corre si se pide con el argumento `capturas=si`; en la
 * tanda normal queda omitida. Lo genera `auditoria/scripts/agente_interfaz/50_paquete_agente_interfaz.sh`, que recoge las fotos del dispositivo.
 */
@RunWith(AndroidJUnit4::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class CapturasParaAgenteTest {
    private val regla = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val cadena: RuleChain = RuleChain.outerRule(SesionLimpia()).around(regla)

    private val app get() = ApplicationProvider.getApplicationContext<CalculadoraApp>()
    private val argumentos get() = InstrumentationRegistry.getArguments()

    private val dir: File by lazy {
        val base = argumentos.getString("additionalTestOutputDir")?.let { File(it) } ?: File(app.externalMediaDirs.first(), "capturas_agente")
        File(base, "agente").apply { mkdirs() }
    }

    @Before
    fun soloSiSePide() = assumeTrue("solo con capturas=si", argumentos.getString("capturas") == "si")

    // ---------------------------------------------------------------- utilidades

    private fun hay(m: SemanticsMatcher) = regla.onAllNodes(m, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    private fun hay(etiqueta: String) = hay(hasTestTag(etiqueta))
    private fun conEtiqueta(prefijo: String) = SemanticsMatcher("etiqueta $prefijo*") { it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith(prefijo) == true }

    private fun esperar(ms: Long = 400) {
        regla.waitForIdle()
        Thread.sleep(ms)
        regla.waitForIdle()
    }

    private fun anotar(archivo: String, pantalla: String, estado: String) {
        File(dir, "indice.tsv").appendText("$archivo\t$pantalla\t$estado\n")
    }

    private fun anotarFallo(que: String, t: Throwable) {
        File(dir, "fallos.txt").appendText("$que: ${t.javaClass.simpleName}: ${t.message?.lineSequence()?.firstOrNull()}\n")
    }

    /** La pantalla tal como se ve (con barras del sistema, menús y diálogos), en JPEG. */
    private fun foto(nombre: String, pantalla: String, estado: String) {
        esperar()
        val bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot() ?: return
        File(dir, "capturas").mkdirs()
        File(dir, "capturas/$nombre.jpg").outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 88, it) }
        anotar("capturas/$nombre.jpg", pantalla, estado)
    }

    /** El árbol de elementos de lo que hay compuesto (también lo que queda fuera de la vista, más abajo), con su posición en dp. */
    private fun arbol(nombre: String) {
        val densidad = app.resources.displayMetrics.density
        val texto = StringBuilder()
        fun linea(n: SemanticsNode, nivel: Int) {
            val c = n.config
            val partes = buildList {
                c.getOrNull(SemanticsProperties.TestTag)?.let { add("#$it") }
                c.getOrNull(SemanticsProperties.Role)?.let { add("[$it]") }
                c.getOrNull(SemanticsProperties.Text)?.joinToString(" ") { it.text }?.takeIf { it.isNotBlank() }?.let { add("«${it.replace('\n', '⏎')}»") }
                c.getOrNull(SemanticsProperties.EditableText)?.text?.let { add("campo=«$it»") }
                c.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" ")?.let { add("desc=«$it»") }
                c.getOrNull(SemanticsProperties.StateDescription)?.let { add("estado=«$it»") }
                c.getOrNull(SemanticsProperties.ToggleableState)?.let { add("marcado=$it") }
                c.getOrNull(SemanticsProperties.Selected)?.let { if (it) add("elegido") }
                if (c.contains(SemanticsProperties.Disabled)) add("deshabilitado")
                if (c.contains(SemanticsActions.OnClick)) add("pulsable")
            }
            val sangria = if (partes.isEmpty()) nivel else nivel + 1
            if (partes.isNotEmpty()) {
                val b = n.boundsInRoot
                texto.append("  ".repeat(nivel)).append(partes.joinToString(" "))
                    .append("  @(${(b.left / densidad).toInt()},${(b.top / densidad).toInt()}) ${(b.width / densidad).toInt()}×${(b.height / densidad).toInt()} dp\n")
            }
            for (h in n.children) linea(h, sangria)
        }
        for (raiz in regla.onAllNodes(isRoot(), useUnmergedTree = true).fetchSemanticsNodes()) {
            texto.append("=== raíz\n")
            linea(raiz, 0)
        }
        File(dir, "arboles").mkdirs()
        File(dir, "arboles/$nombre.txt").writeText(texto.toString())
    }

    /** El contenedor desplazable vertical más grande que se ve (la columna de la pantalla o la lista del catálogo). */
    private fun principal(): SemanticsNode? = regla.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollBy), useUnmergedTree = true).fetchSemanticsNodes()
        .filter { (it.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange)?.maxValue?.invoke() ?: 0f) > 0f }
        .maxByOrNull { it.boundsInRoot.width * it.boundsInRoot.height }

    private fun desplazar(n: SemanticsNode, dy: Float) {
        regla.onNode(SemanticsMatcher("nodo ${n.id}") { it.id == n.id }, useUnmergedTree = true).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, dy) }
    }

    /** Retrata la pantalla entera: su árbol y una foto por cada «página» al bajar (con un poco de solape), y vuelve arriba. */
    private fun paginas(nombre: String, pantalla: String, estado: String, maximo: Int = 12) {
        esperar()
        runCatching { arbol(nombre) }.onFailure { anotarFallo("árbol $nombre", it) }
        foto("${nombre}_p01", pantalla, "$estado (página 1)")
        var k = 1
        while (k < maximo) {
            val n = principal() ?: break
            val rango = n.config[SemanticsProperties.VerticalScrollAxisRange]
            val antes = rango.value()
            if (rango.maxValue() - antes < 0.5f) break
            runCatching { desplazar(n, n.boundsInRoot.height * 0.82f) }.onFailure { return }
            esperar(250)
            val despues = principal()?.config?.getOrNull(SemanticsProperties.VerticalScrollAxisRange)?.value?.invoke() ?: break
            if (despues == antes) break
            k++
            foto("${nombre}_p${k.toString().padStart(2, '0')}", pantalla, "$estado (página $k)")
        }
        principal()?.let { n -> repeat(3) { runCatching { desplazar(n, -1_000_000f) } } }
        esperar(200)
    }

    private fun menu(opcion: String) {
        regla.onNodeWithTag("boton_perfil").performClick()
        esperar(200)
        regla.onNodeWithTag(opcion).performClick()
        esperar()
    }

    private fun intento(que: String, bloque: () -> Unit) {
        try {
            bloque()
        } catch (t: Throwable) {
            anotarFallo(que, t)
            runCatching { if (hay("barra_calculadora")) regla.onNodeWithTag("barra_calculadora").performClick() }
        }
    }

    private fun ajustes(cambio: (es.rafael.calcnumerica.nativa.datos.AjustesApp) -> es.rafael.calcnumerica.nativa.datos.AjustesApp) {
        runBlocking { app.sesion.cambiarAjustes(cambio) }
        esperar(600)
    }

    // ---------------------------------------------------------------- pantallas generales

    @Test
    fun a_pantallasGenerales() {
        intento("calculadora") {
            paginas("g01_calculadora_vacia", "Calculadora", "al abrir la app (vacía)")
            for (f in listOf("trig", "pot_log", "complejos", "estad", "matrices", "todas")) {
                intento("familia $f") {
                    if (hay("familia_$f")) {
                        regla.onNodeWithTag("familia_$f").performClick()
                        if (f == "todas") {
                            // «Todas f(x)» abre el diálogo con todas las funciones: se retrata entero y se cierra
                            paginas("g02b_calculadora_todas_las_funciones", "Calculadora", "diálogo «Todas las funciones»", maximo = 15)
                            androidx.test.espresso.Espresso.pressBack()
                            esperar()
                        } else {
                            foto("g02_calculadora_teclas_$f", "Calculadora", "pestaña de teclas «$f»")
                        }
                    }
                }
            }
            if (hay("familia_trig")) regla.onNodeWithTag("familia_trig").performClick()
        }
        intento("calculadora con cuenta") {
            val filas = es.rafael.calcnumerica.nativa.ui.teclado.DisposicionTeclado.filas(es.rafael.calcnumerica.nativa.ui.teclado.FamiliaTeclas.TRIG)
            fun pulsar(e: String) {
                for ((i, fila) in filas.withIndex()) for ((j, t) in fila.withIndex()) if (i >= es.rafael.calcnumerica.nativa.ui.teclado.DisposicionTeclado.FILAS_CIENTIFICAS && t.etiqueta == e) {
                    regla.onNodeWithTag("tecla_${i}_$j").performClick(); return
                }
            }
            "2+3".forEach { pulsar(it.toString()) }
            foto("g03_calculadora_escribiendo", "Calculadora", "escribiendo 2+3")
            regla.onNodeWithTag("boton_calcular_abajo").performClick()
            esperar(800)
            "7÷4".forEach { pulsar(it.toString()) }
            regla.onNodeWithTag("boton_calcular_abajo").performClick()
            esperar(800)
            paginas("g04_calculadora_con_historial", "Calculadora", "tras dos cuentas (resultado e historial)")
        }
        intento("menú ⋮") {
            regla.onNodeWithTag("boton_perfil").performClick()
            foto("g05_menu_mas", "Menú ⋮ de la barra", "abierto")
            regla.onNodeWithTag("menu_que_hago").performClick()
            foto("g06_que_hago_aqui_calculadora", "¿Qué hago aquí? (Calculadora)", "diálogo abierto")
            regla.onNodeWithTag("que_hago_cerrar").performClick()
            esperar()
        }
        intento("inicio") {
            esperar(800)
            if (hay("barra_inicio")) regla.onNodeWithTag("barra_inicio").performClick() else menu("menu_inicio")
            paginas("g07_inicio", "Inicio", "pantalla de inicio")
        }
        intento("variables") { regla.onNodeWithTag("barra_variables").performClick(); paginas("g08_mis_datos", "Mis datos (variables y funciones)", "vacío") }
        intento("funciones") { regla.onNodeWithTag("barra_funciones").performClick(); paginas("g08b_funciones", "Funciones de usuario", "vacío") }
        intento("catalogo") {
            regla.onNodeWithTag("boton_modulos").performClick()
            paginas("g09_catalogo_avanzado", "Catálogo de módulos", "nivel Avanzado (todo a la vista)", maximo = 20)
            regla.onNodeWithTag("cat_buscar").performTextInput("integral")
            foto("g10_catalogo_buscando", "Catálogo de módulos", "buscando «integral»")
        }
        intento("busqueda") {
            regla.onNodeWithTag("barra_buscar").performClick()
            foto("g11_busqueda_vacia", "Búsqueda global", "vacía")
            regla.onNodeWithTag("bus_campo").performTextInput("raiz")
            paginas("g12_busqueda_raiz", "Búsqueda global", "buscando «raiz»")
        }
        intento("recientes") { menu("menu_recientes"); paginas("g13_recientes", "Recientes", "lista") }
        intento("ayuda") {
            menu("menu_ayuda")
            paginas("g14_ayuda", "Ayuda", "índice y secciones", maximo = 20)
            regla.onNodeWithTag("ay_buscar").performTextInput("tolerancia")
            paginas("g15_ayuda_buscando", "Ayuda", "buscando «tolerancia»")
        }
        intento("ajustes") { menu("menu_ajustes"); paginas("g16_ajustes", "Ajustes", "todas las secciones", maximo = 20) }
    }

    @Test
    fun b_nivelesTemasYTamanos() {
        intento("nivel sencillo") {
            runBlocking { app.sesion.cambiarNivel(Nivel.SIMPLE) }
            esperar(600)
            regla.onNodeWithTag("boton_modulos").performClick()
            paginas("t01_catalogo_sencillo", "Catálogo de módulos", "nivel Sencillo (el de una instalación nueva)", maximo = 20)
            regla.onNodeWithTag("barra_calculadora").performClick()
            paginas("t02_calculadora_sencillo", "Calculadora", "nivel Sencillo")
            runBlocking { app.sesion.cambiarNivel(Nivel.AVANZADO) }
        }
        intento("oscuro") {
            ajustes { it.copy(tema = Tema.OSCURO) }
            regla.onNodeWithTag("barra_calculadora").performClick()
            paginas("t03_oscuro_calculadora", "Calculadora", "tema oscuro")
            regla.onNodeWithTag("boton_modulos").performClick()
            foto("t04_oscuro_catalogo", "Catálogo de módulos", "tema oscuro")
            moduloConResultado(Modulo.INTEGRALES, "t05_oscuro_integrales", "tema oscuro")
            ajustes { it.copy(tema = Tema.CLARO) }
        }
        intento("escala 130") {
            ajustes { it.copy(escala = 1.3f) }
            regla.onNodeWithTag("barra_calculadora").performClick()
            paginas("t06_escala130_calculadora", "Calculadora", "interfaz al 130 %")
            moduloConResultado(Modulo.RAICES, "t07_escala130_raices", "interfaz al 130 %")
            ajustes { it.copy(escala = 1f) }
        }
        intento("escala 85") {
            ajustes { it.copy(escala = 0.85f) }
            regla.onNodeWithTag("barra_calculadora").performClick()
            foto("t08_escala85_calculadora", "Calculadora", "interfaz al 85 %")
            ajustes { it.copy(escala = 1f) }
        }
        intento("lectura facil") {
            ajustes { it.copy(lecturaFacil = true) }
            moduloConResultado(Modulo.INTEGRALES, "t09_lectura_facil_integrales", "con «Lectura fácil»")
            ajustes { it.copy(lecturaFacil = false) }
        }
        intento("graficas apiladas") {
            ajustes { it.copy(graficasEnCarrusel = false) }
            moduloConResultado(Modulo.EPIDEMIAS, "t10_graficas_apiladas_epidemias", "gráficas una debajo de otra (Ajustes)")
            ajustes { it.copy(graficasEnCarrusel = true) }
        }
        intento("horizontal") {
            regla.activity.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            esperar(1500)
            regla.onNodeWithTag("barra_calculadora").performClick()
            foto("t11_horizontal_calculadora", "Calculadora", "móvil en horizontal")
            moduloConResultado(Modulo.INTEGRALES, "t12_horizontal_integrales", "móvil en horizontal")
            regla.activity.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            esperar(1500)
        }
    }

    @Test
    fun c_recorridoYWidget() {
        intento("recorrido") {
            app.recorrido.empezar()
            esperar(800)
            for (k in 1..12) {
                if (!app.recorrido.activo) break
                foto("r${k.toString().padStart(2, '0')}_recorrido_paso", "Recorrido guiado con globos (fase 30B)", "paso $k")
                InstrumentationRegistry.getInstrumentation().runOnMainSync { app.recorrido.siguiente() }
                esperar(600)
            }
            InstrumentationRegistry.getInstrumentation().runOnMainSync { app.recorrido.terminar() }
        }
        intento("widget") {
            val id = 987_001
            for (t in listOf(TeclaMini.D1, TeclaMini.D2, TeclaMini.POR, TeclaMini.D3, TeclaMini.IGUAL)) WidgetCalculadora.pulsar(app, id, t)
            var bitmap: Bitmap? = null
            InstrumentationRegistry.getInstrumentation().runOnMainSync {
                val d = app.resources.displayMetrics.density
                val padre = FrameLayout(app)
                val vista = WidgetCalculadora.vistas(app, id).apply(app, padre)
                val w = (300 * d).toInt()
                val h = (330 * d).toInt()
                vista.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
                vista.layout(0, 0, w, h)
                bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { b -> Canvas(b).also { it.drawColor(0xFF7A8C99.toInt()) }.let { vista.draw(it) } }
            }
            File(dir, "capturas").mkdirs()
            File(dir, "capturas/w01_widget_pantalla_inicio.png").outputStream().use { bitmap!!.compress(Bitmap.CompressFormat.PNG, 100, it) }
            anotar("capturas/w01_widget_pantalla_inicio.png", "Widget de la pantalla de inicio de Android (fase 30G)", "tras 12×3 = (300×330 dp, sobre un fondo gris)")
            WidgetCalculadora().onDeleted(app, intArrayOf(id))
        }
    }

    // ---------------------------------------------------------------- módulos

    /** Los módulos con pantalla propia (los que comparten pantalla, como Explorador y Gráficos, una sola vez). */
    private val modulos: List<Modulo> = Modulo.entries.filter { it.ruta != RUTA_CALCULADORA && it.ruta != RUTA_VARIABLES }.distinctBy { it.ruta }

    private fun abrir(m: Modulo) {
        regla.onNodeWithTag("boton_modulos").performClick()
        regla.waitUntil(5_000) { hay("pantalla_catalogo") }
        regla.onNodeWithTag("modulo_${m.name.lowercase()}").performScrollTo().performClick()
        runCatching { regla.waitUntil(10_000) { hay("formulario_resumen") || hay("cabecera_calcular") || hay(conEtiqueta("pantalla_")) && !hay("pantalla_catalogo") } }
        esperar(600)
    }

    /** Abre [m], elige su primer ejemplo y calcula; retrata el resultado. */
    private fun moduloConResultado(m: Modulo, nombre: String, estado: String) {
        abrir(m)
        calcular()
        paginas(nombre, app.getString(m.nombre), "resultado del primer ejemplo, $estado")
        regla.onNodeWithTag("barra_calculadora").performClick()
    }

    private fun calcular(): Boolean {
        if (!hay("cabecera_calcular")) return false
        if (hay("seccion_ejemplos")) regla.onNodeWithTag("seccion_ejemplos").performScrollTo().performClick()
        val ejemplo = hasAnyAncestor(hasTestTag("fila_ejemplos")) and hasClickAction() and !hasTestTag("seccion_ejemplos")
        if (hay(ejemplo)) regla.onAllNodes(ejemplo).onFirst().performScrollTo().performClick()
        regla.onNodeWithTag("cabecera_calcular").performClick()
        runCatching { regla.waitUntil(90_000) { hay("formulario_resumen") || hay(conEtiqueta("tarjeta_error")) } }
        esperar(800)
        return true
    }

    /** Despliega las secciones plegadas del resultado (paso a paso, cómo funciona, detalles…), para retratar lo que guardan. */
    private fun desplegarSecciones() {
        // solo lo que está plegado (su estado lo dice); lo que se abre puede traer más plegables dentro: tres pasadas
        val plegada = SemanticsMatcher("plegada") { n -> n.config.getOrNull(SemanticsProperties.StateDescription)?.startsWith("plegada") == true } and hasClickAction()
        val excluir = setOf("seccion_ejemplos", "otros_datos", "formulario_resumen")
        repeat(3) {
            val tags = regla.onAllNodes(plegada, useUnmergedTree = true).fetchSemanticsNodes().mapNotNull { it.config.getOrNull(SemanticsProperties.TestTag) }
                .filter { it !in excluir && !it.startsWith("historial") }.distinct()
            if (tags.isEmpty()) return
            for (t in tags) runCatching { regla.onAllNodesWithTag(t, useUnmergedTree = true).onFirst().performScrollTo().performClick(); esperar(200) }
        }
    }

    private fun retratar(k: Int, m: Modulo) {
        val id = "m${(k + 1).toString().padStart(2, '0')}_${m.name.lowercase()}"
        val nombre = app.getString(m.nombre)
        abrir(m)
        paginas("${id}_1_al_abrir", nombre, "al abrir el módulo (formulario, ejemplos arriba)")
        if (hay("cabecera_calcular") || hay("ejemplos_arriba")) {
            runCatching { regla.onNodeWithTag("boton_perfil").performClick(); regla.onNodeWithTag("menu_que_hago").performClick() }
            if (hay("que_hago_dialogo")) {
                foto("${id}_0_que_hago_aqui", nombre, "¿Qué hago aquí? del módulo")
                regla.onNodeWithTag("que_hago_cerrar").performClick()
            } else {
                runCatching { androidx.test.espresso.Espresso.pressBack() }
            }
            esperar()
        }
        if (calcular()) {
            paginas("${id}_2_resultado", nombre, "resultado del primer ejemplo")
            if (m in DESPLEGAR) {
                desplegarSecciones()
                paginas("${id}_3_secciones_abiertas", nombre, "resultado con todas sus secciones desplegadas", maximo = 25)
            }
        }
        regla.onNodeWithTag("barra_calculadora").performClick()
        esperar(300)
    }

    private fun tanda(desde: Int, hasta: Int) {
        for (k in desde until minOf(hasta, modulos.size)) intento("módulo ${modulos[k]}") { retratar(k, modulos[k]) }
    }

    @Test fun d_modulos1() = tanda(0, 20)

    @Test fun e_modulos2() = tanda(20, 40)

    @Test fun f_modulos3() = tanda(40, 60)

    @Test fun g_modulos4() = tanda(60, 100)

    private companion object {
        /** Módulos de muestra en los que además se despliega todo el resultado (paso a paso, cómo funciona, detalles). */
        val DESPLEGAR = setOf(Modulo.RAICES, Modulo.INTEGRALES, Modulo.OPTIMIZACION, Modulo.EDO, Modulo.MATRICES, Modulo.ESTADISTICA, Modulo.SISTEMAS)
    }
}
