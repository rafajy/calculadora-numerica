package es.rafael.calcnumerica.nativa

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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import es.rafael.calcnumerica.nativa.datos.Tema
import es.rafael.calcnumerica.nativa.ui.AppNav
import es.rafael.calcnumerica.nativa.ui.EscalaInterfaz
import es.rafael.calcnumerica.nativa.ui.theme.CalculadoraTheme

/** La única actividad: aplica el tema y la escala de Ajustes (SPEC §2) y muestra la navegación. */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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
            CalculadoraTheme(oscuro = oscuro) {
                EscalaInterfaz(ajustes.escala) {
                    // las etiquetas de prueba se ven como identificadores: así las pruebas de caja negra (`:flujo`, UiAutomator) encuentran cada elemento
                    // con el teclado del sistema abierto la app se encoge por encima de él (`adjustResize`); lo que consume aquí ya no lo vuelve a
                    // sumar cada pantalla (su margen de la barra de navegación queda dentro del teclado)
                    Box(Modifier.fillMaxSize().imePadding().semantics { testTagsAsResourceId = true }) {
                        AppNav()
                    }
                }
            }
        }
    }

    private companion object {
        // los de AndroidX para la barra de navegación de tres botones
        val ESCRIM_CLARO = Color.argb(0xe6, 0xFF, 0xFF, 0xFF)
        val ESCRIM_OSCURO = Color.argb(0x80, 0x1b, 0x1b, 0x1b)
    }
}
