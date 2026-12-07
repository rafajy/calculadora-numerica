package es.rafael.calcnumerica.nativa.escritorio

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.activity.compose.ManejadoresAtras
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import es.rafael.calcnumerica.nativa.CalculadoraApp
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.datos.Tema
import es.rafael.calcnumerica.nativa.ui.AppNav
import es.rafael.calcnumerica.nativa.ui.EscalaInterfaz
import es.rafael.calcnumerica.nativa.ui.LocalAjustesApp
import es.rafael.calcnumerica.nativa.ui.componentes.LocalGraficasEnCarrusel
import es.rafael.calcnumerica.nativa.ui.inicio.Bienvenida
import es.rafael.calcnumerica.nativa.ui.recorrido.CapaRecorrido
import es.rafael.calcnumerica.nativa.ui.recorrido.LocalRecorrido
import es.rafael.calcnumerica.nativa.ui.theme.CalculadoraTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.WindowState
import es.rafael.calcnumerica.nativa.ui.LocalAtajos
import es.rafael.calcnumerica.nativa.ui.RegistroAtajos
import java.awt.GraphicsEnvironment
import java.awt.Rectangle
import java.io.File
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

/**
 * La versión de ordenador: una ventana con la misma app que en el móvil. Abre con el tamaño y en el sitio en que se cerró ([EstadoVentana]) y
 * atiende los atajos de teclado ([AtajosTeclado]).
 */
fun main() {
    claseDeVentanaLinux()
    val app = CalculadoraApp()
    // antes de abrir la ventana, para que no se vea el teclado de la app un instante la primera vez
    runBlocking {
        app.sesion.esperarCarga()
        app.aplicarAjustesDeOrdenador()
    }
    val icono = iconoVentana()
    val archivoVentana = File(app.filesDir, "ventana.properties")
    val inicial = EstadoVentana.leer(archivoVentana, pantallas())
    val atajos = RegistroAtajos()
    application {
        val estado = rememberWindowState(
            placement = if (inicial.maximizada) WindowPlacement.Maximized else WindowPlacement.Floating,
            position = if (inicial.x != null && inicial.y != null) WindowPosition(inicial.x.dp, inicial.y.dp) else WindowPosition(Alignment.Center),
            size = DpSize(inicial.ancho.dp, inicial.alto.dp),
        )
        // el último tamaño y sitio sin maximizar ni pantalla completa: es lo que se guarda (maximizada se recuerda aparte)
        var flotante by remember { mutableStateOf(inicial) }
        LaunchedEffect(estado) {
            snapshotFlow { Triple(estado.placement, estado.size, estado.position) }.collect { (colocacion, tamano, sitio) ->
                if (colocacion == WindowPlacement.Floating && tamano.isSpecified) {
                    val absoluto = sitio as? WindowPosition.Absolute
                    flotante = EstadoVentana(absoluto?.x?.value?.toInt(), absoluto?.y?.value?.toInt(), tamano.width.value.toInt(), tamano.height.value.toInt(), false)
                }
            }
        }
        val alcance = rememberCoroutineScope()
        val cerrar = {
            flotante.copy(maximizada = estado.placement == WindowPlacement.Maximized).guardar(archivoVentana)
            exitApplication()
        }
        Window(
            onCloseRequest = cerrar,
            state = estado,
            title = Textos.cadena(R.string.app_nombre),
            icon = icono,
            // antes que el elemento con el foco: Ctrl+Intro, Escape, F11, Ctrl + / − / 0 e Intro en un campo de una línea
            onPreviewKeyEvent = { e -> tecla(e, antes = true, atajos, estado) { escala -> alcance.launch { app.sesion.cambiarAjustes { it.copy(escala = escala(it.escala)) } } } },
            // después, si nadie la ha usado: Intro sin nada con el foco
            onKeyEvent = { e -> tecla(e, antes = false, atajos, estado) { } },
        ) {
            CompositionLocalProvider(LocalContext provides app) {
                Contenido(app, atajos)
            }
        }
    }
}

/**
 * Atiende la tecla [e] si es un atajo ([AtajosTeclado]) y dice si la ha usado. [antes]: se ve antes que el elemento con el foco (si no, después y
 * solo si nadie la usó). [cambiarEscala] recibe cómo pasar de la escala actual a la nueva.
 */
private fun tecla(e: KeyEvent, antes: Boolean, atajos: RegistroAtajos, estado: WindowState, cambiarEscala: ((Float) -> Float) -> Unit): Boolean {
    if (e.type != KeyEventType.KeyDown) return false
    val atajo = AtajosTeclado.de(e.key, ctrl = e.isCtrlPressed || e.isMetaPressed, alt = e.isAltPressed, shift = e.isShiftPressed) ?: return false
    if (!antes) return atajo == Atajo.CALCULAR_INTRO && atajos.calcular(RegistroAtajos.Tecla.INTRO_SUELTO)
    return when (atajo) {
        Atajo.CALCULAR_INTRO -> atajos.calcular(RegistroAtajos.Tecla.INTRO_EN_CAMPO)
        Atajo.CALCULAR -> atajos.calcular(RegistroAtajos.Tecla.CTRL_INTRO)
        // «Atrás» (lo que en Android es el botón o el gesto)
        Atajo.ATRAS -> ManejadoresAtras.atras()
        Atajo.AMPLIAR, Atajo.REDUCIR, Atajo.TAMANO_NORMAL -> {
            cambiarEscala { AtajosTeclado.escala(it, atajo) }
            true
        }
        Atajo.PANTALLA_COMPLETA -> {
            estado.placement = if (estado.placement == WindowPlacement.Fullscreen) WindowPlacement.Floating else WindowPlacement.Fullscreen
            true
        }
    }
}

/** Los rectángulos de las pantallas conectadas (en píxeles lógicos), para no abrir la ventana fuera de ellas. */
private fun pantallas(): List<Rectangle> =
    runCatching { GraphicsEnvironment.getLocalGraphicsEnvironment().screenDevices.map { it.defaultConfiguration.bounds } }.getOrDefault(emptyList())

/** El icono de la ventana (el mismo dibujo que el de la app de Android; lo genera `escritorio/iconos/generar.sh`), o ninguno si falta. */
private fun iconoVentana(): BitmapPainter? = runCatching {
    val bytes = CalculadoraApp::class.java.getResourceAsStream("/icono/calculadora-numerica.png")!!.use { it.readBytes() }
    BitmapPainter(org.jetbrains.skia.Image.makeFromEncoded(bytes).toComposeImageBitmap())
}.getOrNull()

/**
 * En Linux (X11 o XWayland), la «clase» de las ventanas (WM_CLASS) es por omisión el nombre de la clase principal de Java; el escritorio
 * empareja una ventana con su lanzador del menú comparándola con `StartupWMClass`, así que se le da el mismo nombre que pone el lanzador
 * (`calculadora-numerica`, ver `escritorio/build.gradle.kts`). Así el dock agrupa la ventana con su icono. Hay que hacerlo antes de abrir
 * ninguna ventana; en Windows y macOS ese campo no existe y no se hace nada.
 */
private fun claseDeVentanaLinux() {
    runCatching {
        val toolkit = java.awt.Toolkit.getDefaultToolkit()
        val campo = toolkit.javaClass.getDeclaredField("awtAppClassName")
        campo.isAccessible = true
        campo.set(null, "calculadora-numerica")
    }
}

/**
 * Lo que la actividad de Android pone en pantalla: el tema y la escala de Ajustes, la navegación, el recorrido con globos y la bienvenida de la
 * primera vez. Además, el registro de [atajos] de teclado, donde cada pantalla de módulo anota su «Calcular».
 */
@Composable
fun Contenido(app: CalculadoraApp, atajos: RegistroAtajos = remember { RegistroAtajos() }) {
    val sesion = app.sesion
    val ajustes by sesion.ajustes.collectAsState()
    val oscuro = when (ajustes.tema) {
        Tema.SISTEMA -> isSystemInDarkTheme()
        Tema.CLARO -> false
        Tema.OSCURO -> true
    }
    CalculadoraTheme(oscuro = oscuro, paleta = ajustes.paleta, lecturaFacil = ajustes.lecturaFacil, estilo = ajustes.estilo, densidad = ajustes.densidadEfectiva) {
        EscalaInterfaz(ajustes.escala, ajustes.lecturaFacil) {
            CompositionLocalProvider(LocalGraficasEnCarrusel provides ajustes.graficasEnCarrusel, LocalAjustesApp provides ajustes) {
                Box(Modifier.fillMaxSize()) {
                    val recorrido = app.recorrido
                    CompositionLocalProvider(LocalRecorrido provides recorrido, LocalAtajos provides atajos) {
                        AppNav()
                        CapaRecorrido(recorrido)
                    }
                    val cargada by produceState(false, sesion) { sesion.esperarCarga(); value = true }
                    if (cargada && !ajustes.bienvenidaVista) {
                        val alcance = rememberCoroutineScope()
                        val vista = { alcance.launch { sesion.cambiarAjustes { it.copy(bienvenidaVista = true) } } }
                        Bienvenida(onTerminar = { vista() }, onRecorrido = { vista(); recorrido.empezar() })
                    }
                }
            }
        }
    }
}
