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
fun CalculadoraTheme(oscuro: Boolean = isSystemInDarkTheme(), paleta: Paleta = Paleta.AZUL_PIZARRA, lecturaFacil: Boolean = false, content: @Composable () -> Unit) {
    val esquema = if (paleta == Paleta.SISTEMA && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val contexto = LocalContext.current
        if (oscuro) dynamicDarkColorScheme(contexto) else dynamicLightColorScheme(contexto)
    } else {
        esquemaDe(paleta, oscuro)
    }
    CompositionLocalProvider(LocalColoresApp provides if (oscuro) ColoresAppOscuro else ColoresAppClaro) {
        // fase 30G: con «Lectura fácil», más espacio entre líneas
        MaterialTheme(colorScheme = esquema, typography = if (lecturaFacil) TipografiaLecturaFacil else Tipografia, content = content)
    }
}

/** Fase 30G: el interlineado de «Lectura fácil», un 25 % mayor que el normal. */
const val INTERLINEADO_LECTURA_FACIL = 1.25f

/** Fase 30G: la tipografía de «Lectura fácil»: la misma con más espacio entre líneas (la letra la agranda [es.rafael.calcnumerica.nativa.ui.EscalaUi]). */
private val TipografiaLecturaFacil: androidx.compose.material3.Typography by lazy {
    fun androidx.compose.ui.text.TextStyle.espaciado() = if (lineHeight.isSp) copy(lineHeight = lineHeight * INTERLINEADO_LECTURA_FACIL) else this
    with(Tipografia) {
        copy(
            displayLarge.espaciado(), displayMedium.espaciado(), displaySmall.espaciado(), headlineLarge.espaciado(), headlineMedium.espaciado(), headlineSmall.espaciado(),
            titleLarge.espaciado(), titleMedium.espaciado(), titleSmall.espaciado(), bodyLarge.espaciado(), bodyMedium.espaciado(), bodySmall.espaciado(),
            labelLarge.espaciado(), labelMedium.espaciado(), labelSmall.espaciado(),
        )
    }
}
