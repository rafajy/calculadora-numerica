package es.rafael.calcnumerica.nativa

import android.os.Build
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage

/** `captureToImage` necesita PixelCopy (API 26+); en API 24 las pruebas de píxeles se omiten con esto. */
internal val PUEDE_CAPTURAR: Boolean get() = Build.VERSION.SDK_INT >= 26

/**
 * Cuántos colores distintos hay en lo que se VE de un nodo en pantalla. Un campo de texto con su borde y su etiqueta tiene varios; si
 * algo (como el fondo de un gráfico mal recortado, error de la 3A) lo tapa por completo, solo tiene uno.
 */
internal fun SemanticsNodeInteraction.coloresVisibles(): Int {
    val bitmap = captureToImage().asAndroidBitmap()
    val pixeles = IntArray(bitmap.width * bitmap.height)
    bitmap.getPixels(pixeles, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
    return pixeles.toHashSet().size
}
