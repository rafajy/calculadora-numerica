package es.rafael.calcnumerica.nativa.ui.graficos

import android.graphics.Bitmap
import es.rafael.calcnumerica.core.plot.PlotScene
import java.io.ByteArrayOutputStream

/**
 * El gráfico como PNG (SPEC §8): se dibuja con el MISMO renderizador que la pantalla ([RenderizadorEscena]) sobre un `Bitmap` de
 * [ancho] × [alto] píxeles, siempre con el tema claro (fondo blanco, para documentos e impresión), y se codifica sin pérdida.
 * [densidad] es la escala del texto y los trazos (2 = el doble que en un móvil de 160 ppp).
 */
object ExportarPng {
    const val ANCHO_PREDETERMINADO = 1600
    const val ALTO_PREDETERMINADO = 1000
    const val DENSIDAD_PREDETERMINADA = 2f

    /** Los bytes del PNG (con firma `89 50 4E 47`). */
    fun bytes(escena: PlotScene, ancho: Int = ANCHO_PREDETERMINADO, alto: Int = ALTO_PREDETERMINADO, densidad: Float = DENSIDAD_PREDETERMINADA): ByteArray {
        require(ancho in 200..8000 && alto in 200..8000) { "el tamaño debe estar entre 200 y 8000 píxeles" }
        val bitmap = RenderizadorEscena.aBitmap(escena, ancho, alto, densidad, TemaGrafico.Claro)
        try {
            val salida = ByteArrayOutputStream()
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, salida)) { "no se pudo codificar el PNG" }
            return salida.toByteArray()
        } finally {
            bitmap.recycle()
        }
    }
}
