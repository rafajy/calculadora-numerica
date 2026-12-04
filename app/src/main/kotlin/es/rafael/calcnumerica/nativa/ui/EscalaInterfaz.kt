package es.rafael.calcnumerica.nativa.ui

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import kotlin.math.max
import kotlin.math.min

/**
 * Escala de la interfaz (SPEC §2). Se multiplica la densidad: crecen a la vez textos, teclas y márgenes, así que la geometría probada en 320 dp se
 * conserva. Para no romperla, una escala MAYOR que 1 solo se aplica mientras el espacio siga midiendo al menos 320 × 640 dp en vertical (o
 * 640 × 360 en horizontal: los tamaños de las pruebas de diseño) en unidades escaladas; si no cabe, se aplica la mayor que quepa (nunca menos de
 * 1). Una escala menor que 1 siempre cabe.
 */
object EscalaUi {
    /** El espacio mínimo en vertical (ancho × alto) y en horizontal. */
    val MINIMO_VERTICAL = 320f to 640f
    val MINIMO_HORIZONTAL = 640f to 360f

    /**
     * Auditoría 2026-11-29 (BUG-002): el tamaño de letra del sistema más grande que se aplica dentro de la app. Con 200 % se cortaban la barra
     * superior, «= Calcular» y las pestañas del teclado; con 130 % todo cabe en 320 dp. Ajustes avisa cuando se limita.
     */
    const val LETRA_MAXIMA = 1.3f

    /** Fase 30G: lo que «Lectura fácil» aumenta la letra (sin pasar de [LETRA_MAXIMA]). */
    const val LETRA_LECTURA_FACIL = 1.15f

    /** El tamaño de letra que se aplica de verdad si el del sistema es [sistema] (con [lecturaFacil], un 15 % más, sin pasar de [LETRA_MAXIMA]). */
    fun letra(sistema: Float, lecturaFacil: Boolean = false): Float = min(if (lecturaFacil) sistema * LETRA_LECTURA_FACIL else sistema, LETRA_MAXIMA)

    /** La escala que se aplica de verdad en un espacio de [anchoDp] × [altoDp] (dp sin escalar) si se pide [pedida]. */
    fun efectiva(pedida: Float, anchoDp: Float, altoDp: Float): Float {
        if (pedida <= 1f) return pedida
        if (anchoDp <= 0f || altoDp <= 0f) return 1f
        val (w, h) = if (anchoDp > altoDp) MINIMO_HORIZONTAL else MINIMO_VERTICAL
        return min(pedida, max(1f, min(anchoDp / w, altoDp / h)))
    }
}

/** La escala que se está aplicando de verdad (Ajustes la muestra si es menor que la pedida). */
val LocalEscalaAplicada = compositionLocalOf { 1f }

/** El tamaño de letra del sistema y el que se aplica de verdad (auditoría 2026-11-29, BUG-002: Ajustes lo dice si se limita). */
val LocalLetraSistema = compositionLocalOf { 1f to 1f }

/**
 * Aplica la escala de la interfaz [pedida] (ver [EscalaUi]) a [contenido], según el espacio que tiene de verdad (la ventana entera, media pantalla en
 * pantalla dividida…), medido en dp sin escalar.
 */
@Composable
fun EscalaInterfaz(pedida: Float, lecturaFacil: Boolean = false, contenido: @Composable () -> Unit) {
    BoxWithConstraints {
        val base = LocalDensity.current
        val ancho = if (constraints.hasBoundedWidth) maxWidth.value else 0f
        val alto = if (constraints.hasBoundedHeight) maxHeight.value else 0f
        val f = EscalaUi.efectiva(pedida, ancho, alto)
        // siempre la misma estructura: cambiar la escala no debe recrear el contenido (se perdería la navegación)
        val letra = EscalaUi.letra(base.fontScale, lecturaFacil)
        val densidad = if (f == 1f && letra == base.fontScale) base else Density(base.density * f, letra)
        CompositionLocalProvider(LocalDensity provides densidad, LocalEscalaAplicada provides f, LocalLetraSistema provides (base.fontScale to letra)) { contenido() }
    }
}
