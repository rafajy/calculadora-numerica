package es.rafael.calcnumerica.nativa

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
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
                    AppNav()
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
