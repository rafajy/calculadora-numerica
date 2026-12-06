package es.rafael.calcnumerica.nativa

import es.rafael.calcnumerica.nativa.ui.recorrido.CapaRecorrido
import es.rafael.calcnumerica.nativa.ui.recorrido.LocalRecorrido
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import es.rafael.calcnumerica.nativa.ui.inicio.Bienvenida
import es.rafael.calcnumerica.nativa.ui.inicio.EnPruebas
import kotlinx.coroutines.launch
import android.content.Intent
import es.rafael.calcnumerica.nativa.plataforma.Atajos
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import es.rafael.calcnumerica.nativa.datos.Tema
import es.rafael.calcnumerica.nativa.ui.AppNav
import es.rafael.calcnumerica.nativa.ui.EscalaInterfaz
import es.rafael.calcnumerica.nativa.ui.componentes.LocalGraficasEnCarrusel
import es.rafael.calcnumerica.nativa.ui.LocalAjustesApp
import es.rafael.calcnumerica.nativa.ui.theme.CalculadoraTheme

/** La única actividad: aplica el tema y la escala de Ajustes (SPEC §2) y muestra la navegación. */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // fase 28H: un acceso directo pide un módulo (al volver de un cierre en segundo plano, el estado ya lo tiene: no se repite)
        if (savedInstanceState == null) Atajos.rutaPedida(intent)?.let { (application as CalculadoraApp).sesion.pedirRuta(it) }
        enableEdgeToEdge()
        setContent {
            val sesion = remember { (application as CalculadoraApp).sesion }
            val ajustes by sesion.ajustes.collectAsState()
            val oscuro = when (ajustes.tema) {
                Tema.SISTEMA -> isSystemInDarkTheme()
                Tema.CLARO -> false
                Tema.OSCURO -> true
            }
            // los iconos de las barras del sistema siguen al tema elegido, no al del sistema
            LaunchedEffect(oscuro) {
                enableEdgeToEdge(
                    statusBarStyle = if (oscuro) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
                    navigationBarStyle = if (oscuro) SystemBarStyle.dark(ESCRIM_OSCURO) else SystemBarStyle.light(ESCRIM_CLARO, ESCRIM_OSCURO),
                )
            }
            CalculadoraTheme(oscuro = oscuro, paleta = ajustes.paleta, lecturaFacil = ajustes.lecturaFacil, estilo = ajustes.estilo, densidad = ajustes.densidadEfectiva) {
                EscalaInterfaz(ajustes.escala, ajustes.lecturaFacil) {
                    CompositionLocalProvider(LocalGraficasEnCarrusel provides ajustes.graficasEnCarrusel, LocalAjustesApp provides ajustes) {
                        // las etiquetas de prueba se ven como identificadores: así las pruebas de caja negra (`:flujo`, UiAutomator) encuentran cada
                        // elemento. Con el teclado del sistema abierto la app se encoge por encima de él (`adjustResize`); lo que consume aquí ya no
                        // lo vuelve a sumar cada pantalla (su margen de la barra de navegación queda dentro del teclado)
                        Box(Modifier.fillMaxSize().imePadding().semantics { testTagsAsResourceId = true }) {
                            // fase 30B: el recorrido con globos, sobre toda la app (lo abren la bienvenida, Inicio y Ajustes)
                            val recorrido = remember { (application as CalculadoraApp).recorrido }
                            CompositionLocalProvider(LocalRecorrido provides recorrido) {
                                AppNav()
                                CapaRecorrido(recorrido)
                            }
                            // fase 30A (decisión 11): la bienvenida de la primera vez, cuando ya se sabe si se vio (ajustes cargados)
                            val cargada by produceState(false, sesion) { sesion.esperarCarga(); value = true }
                            if (cargada && !ajustes.bienvenidaVista && !EnPruebas.activas) {
                                val alcance = rememberCoroutineScope()
                                val vista = { alcance.launch { sesion.cambiarAjustes { it.copy(bienvenidaVista = true) } } }
                                Bienvenida(onTerminar = { vista() }, onRecorrido = { vista(); recorrido.empezar() })
                            }
                        }
                    }
                }
            }
        }
    }

    /** Fase 28H: un acceso directo con la app ya abierta. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        recibirAcceso(intent)
    }

    /** La ruta del acceso directo de [intent] (si es la de un módulo) se pide a la navegación. */
    internal fun recibirAcceso(intent: Intent) {
        Atajos.rutaPedida(intent)?.let { (application as CalculadoraApp).sesion.pedirRuta(it) }
    }

    private companion object {
        // los de AndroidX para la barra de navegación de tres botones
        val ESCRIM_CLARO = Color.argb(0xe6, 0xFF, 0xFF, 0xFF)
        val ESCRIM_OSCURO = Color.argb(0x80, 0x1b, 0x1b, 0x1b)
    }
}
