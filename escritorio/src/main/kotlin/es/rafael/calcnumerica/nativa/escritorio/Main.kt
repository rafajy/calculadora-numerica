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
import androidx.compose.ui.input.key.Key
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
import kotlinx.coroutines.launch

/** La versión de ordenador: una ventana con la misma app que en el móvil. */
fun main() {
    val app = CalculadoraApp()
    application {
        val estado = rememberWindowState(size = DpSize(480.dp, 900.dp))
        // «Atrás» (lo que en Android es el botón o el gesto) es la tecla Escape
        val atras = { e: KeyEvent -> e.type == KeyEventType.KeyDown && e.key == Key.Escape && ManejadoresAtras.atras() }
        Window(onCloseRequest = ::exitApplication, state = estado, title = Textos.cadena(R.string.app_nombre), onPreviewKeyEvent = atras) {
            CompositionLocalProvider(LocalContext provides app) {
                Contenido(app)
            }
        }
    }
}

/**
 * Lo que la actividad de Android pone en pantalla: el tema y la escala de Ajustes, la navegación, el recorrido con globos y la bienvenida de la
 * primera vez.
 */
@Composable
fun Contenido(app: CalculadoraApp) {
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
                    CompositionLocalProvider(LocalRecorrido provides recorrido) {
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
