package es.rafael.calcnumerica.nativa.web

import androidx.activity.compose.ManejadoresAtras
import androidx.compose.foundation.focusable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.unit.dp
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.window.ComposeViewport
import androidx.navigation.compose.rememberNavController
import es.rafael.calcnumerica.nativa.CalculadoraApp
import es.rafael.calcnumerica.nativa.datos.Tema
import es.rafael.calcnumerica.nativa.ui.AppNav
import es.rafael.calcnumerica.nativa.ui.EscalaInterfaz
import es.rafael.calcnumerica.nativa.ui.LocalAjustesApp
import es.rafael.calcnumerica.nativa.ui.LocalAtajos
import es.rafael.calcnumerica.nativa.ui.RegistroAtajos
import es.rafael.calcnumerica.nativa.ui.componentes.LocalGraficasEnCarrusel
import es.rafael.calcnumerica.nativa.ui.inicio.Bienvenida
import es.rafael.calcnumerica.nativa.ui.recorrido.CapaRecorrido
import es.rafael.calcnumerica.nativa.ui.recorrido.LocalRecorrido
import es.rafael.calcnumerica.nativa.ui.theme.CalculadoraTheme
import kotlinx.coroutines.launch

/** La versión web: la misma app que en el móvil, en el elemento «calculadora» de la página. */
@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    ComposeViewport(viewportContainerId = "calculadora") { RaizWeb() }
}

/**
 * Arranque: descarga las letras (en el navegador no hay letras del sistema), registra DejaVu como respaldo de los símbolos que Inter no
 * tiene, carga la sesión y muestra la app. Si algo falla, lo dice.
 */
@Composable
fun RaizWeb() {
    var app by remember { mutableStateOf<CalculadoraApp?>(null) }
    var fallo by remember { mutableStateOf<String?>(null) }
    val resolutor = LocalFontFamilyResolver.current
    LaunchedEffect(Unit) {
        try {
            Fuentes.cargar()
            resolutor.preload(
                FontFamily(
                    androidx.compose.ui.text.platform.Font("dejavu", Fuentes.bytes("DejaVuSans.ttf"), FontWeight.Normal),
                    androidx.compose.ui.text.platform.Font("dejavu-negrita", Fuentes.bytes("DejaVuSans-Bold.ttf"), FontWeight.Bold),
                ),
            )
            // los datos guardados, antes de crear la app (que los lee al empezar)
            Navegador.Almacen.preparar()
            val nueva = CalculadoraApp()
            nueva.sesion.esperarCarga()
            nueva.aplicarAjustesDeNavegador()
            runCatching { CopiaDatos.iniciar() }
            app = nueva
        } catch (e: Throwable) {
            fallo = e.message ?: e.toString()
        }
    }
    val lista = app
    if (lista != null) LaunchedEffect(Unit) { CopiaDatos.guardarEnSegundoPlano() }
    when {
        fallo != null -> Text("No se pudo abrir la calculadora: $fallo")
        lista != null -> CompositionLocalProvider(LocalContext provides lista) { Contenido(lista) }
    }
}

/**
 * Lo que la actividad de Android pone en pantalla: el tema y la escala de Ajustes, la navegación, el recorrido con globos y la bienvenida de
 * la primera vez, con los atajos de teclado ([AtajosTeclado]).
 */
@Composable
fun Contenido(app: CalculadoraApp, atajos: RegistroAtajos = remember { RegistroAtajos() }) {
    val sesion = app.sesion
    val ajustes by sesion.ajustes.collectAsState()
    val alcance = rememberCoroutineScope()
    val oscuro = when (ajustes.tema) {
        Tema.SISTEMA -> isSystemInDarkTheme()
        Tema.CLARO -> false
        Tema.OSCURO -> true
    }
    val foco = remember { FocusRequester() }
    val nav = rememberNavController()
    if (Autoprueba.pedida) LaunchedEffect(Unit) { Autoprueba.ejecutar(app, nav, atajos) }
    LaunchedEffect(Unit) { runCatching { foco.requestFocus() } }
    val cambiarEscala = { f: (Float) -> Float -> alcance.launch { sesion.cambiarAjustes { it.copy(escala = f(it.escala)) } }; Unit }
    CalculadoraTheme(oscuro = oscuro, paleta = ajustes.paleta, lecturaFacil = ajustes.lecturaFacil, estilo = ajustes.estilo, densidad = ajustes.densidadEfectiva) {
        EscalaInterfaz(ajustes.escala, ajustes.lecturaFacil) {
            CompositionLocalProvider(LocalGraficasEnCarrusel provides ajustes.graficasEnCarrusel, LocalAjustesApp provides ajustes) {
                Box(
                    Modifier.fillMaxSize()
                        .onPreviewKeyEvent { tecla(it, antes = true, atajos, cambiarEscala) }
                        .onKeyEvent { tecla(it, antes = false, atajos, cambiarEscala) }
                        .focusRequester(foco)
                        .focusable(),
                ) {
                    val recorrido = app.recorrido
                    CompositionLocalProvider(LocalRecorrido provides recorrido, LocalAtajos provides atajos) {
                        AppNav(nav)
                        CapaRecorrido(recorrido)
                    }
                    val cargada by produceState(false, sesion) { sesion.esperarCarga(); value = true }
                    if (cargada && !ajustes.bienvenidaVista) {
                        val vista = { alcance.launch { sesion.cambiarAjustes { it.copy(bienvenidaVista = true) } } }
                        Bienvenida(onTerminar = { vista() }, onRecorrido = { vista(); recorrido.empezar() })
                    }
                    es.rafael.calcnumerica.nativa.plataforma.AvisoGuardado(Modifier.align(androidx.compose.ui.Alignment.BottomCenter).widthIn(max = 560.dp))
                }
            }
        }
    }
}

/** Atiende la tecla [e] si es un atajo y dice si la ha usado ([antes]: antes que el elemento con el foco; si no, si nadie la usó). */
private fun tecla(e: KeyEvent, antes: Boolean, atajos: RegistroAtajos, cambiarEscala: ((Float) -> Float) -> Unit): Boolean {
    if (e.type != KeyEventType.KeyDown) return false
    val atajo = AtajosTeclado.de(e.key, ctrl = e.isCtrlPressed || e.isMetaPressed, alt = e.isAltPressed, shift = e.isShiftPressed) ?: return false
    if (!antes) return atajo == Atajo.CALCULAR_INTRO && atajos.calcular(RegistroAtajos.Tecla.INTRO_SUELTO)
    return when (atajo) {
        Atajo.CALCULAR_INTRO -> atajos.calcular(RegistroAtajos.Tecla.INTRO_EN_CAMPO)
        Atajo.CALCULAR -> atajos.calcular(RegistroAtajos.Tecla.CTRL_INTRO)
        Atajo.ATRAS -> ManejadoresAtras.atras()
        Atajo.AMPLIAR, Atajo.REDUCIR, Atajo.TAMANO_NORMAL -> {
            cambiarEscala { AtajosTeclado.escala(it, atajo) }
            true
        }
        // la pantalla completa es la del navegador (F11): que la atienda él
        Atajo.PANTALLA_COMPLETA -> false
    }
}
