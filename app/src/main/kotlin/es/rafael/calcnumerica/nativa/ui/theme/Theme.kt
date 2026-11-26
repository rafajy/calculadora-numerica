package es.rafael.calcnumerica.nativa.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import es.rafael.calcnumerica.nativa.datos.Paleta

/** Los colores con significado del tema en uso (éxito y aviso). */
val LocalColoresApp = staticCompositionLocalOf { ColoresAppClaro }

/** Atajo: `MaterialTheme.coloresApp.exito`. */
val MaterialTheme.coloresApp: ColoresApp
    @Composable @ReadOnlyComposable get() = LocalColoresApp.current

/**
 * Tema claro/oscuro: [oscuro] lo decide Ajustes (sistema, claro u oscuro). Fase 29A: [paleta] también; la del sistema (Material You) toma los colores
 * del fondo de pantalla en Android 12 o posterior y, antes, es la azul pizarra.
 */
@Composable
fun CalculadoraTheme(oscuro: Boolean = isSystemInDarkTheme(), paleta: Paleta = Paleta.AZUL_PIZARRA, content: @Composable () -> Unit) {
    val esquema = if (paleta == Paleta.SISTEMA && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val contexto = LocalContext.current
        if (oscuro) dynamicDarkColorScheme(contexto) else dynamicLightColorScheme(contexto)
    } else {
        esquemaDe(paleta, oscuro)
    }
    CompositionLocalProvider(LocalColoresApp provides if (oscuro) ColoresAppOscuro else ColoresAppClaro) {
        MaterialTheme(colorScheme = esquema, typography = Tipografia, content = content)
    }
}
