package es.rafael.calcnumerica.nativa.ui.theme

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Fase 29E: contraste de colores según WCAG 2.1 (luminancia relativa y razón de contraste), sin depender de Android: lo usan el renderizador de
 * gráficas y las pruebas de las paletas. Los colores son ARGB en un `Int`.
 */
object Contraste {
    private fun canal(c: Int): Double {
        val s = c / 255.0
        return if (s <= 0.04045) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
    }

    /** La luminancia relativa (0 negro, 1 blanco). */
    fun luminancia(argb: Int): Double = 0.2126 * canal(argb shr 16 and 0xFF) + 0.7152 * canal(argb shr 8 and 0xFF) + 0.0722 * canal(argb and 0xFF)

    /** La razón de contraste entre dos colores, de 1 a 21 (AA pide 4,5 para texto y 3 para gráficos y texto grande). */
    fun razon(a: Int, b: Int): Double {
        val la = luminancia(a)
        val lb = luminancia(b)
        return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
    }

    /** [color] mezclado en la proporción [t] con [hacia] (conserva el alfa de [color]). */
    fun mezclar(color: Int, hacia: Int, t: Double): Int {
        fun c(x: Int, y: Int) = (x + (y - x) * t).toInt().coerceIn(0, 255)
        return (color and 0xFF000000.toInt()) or (c(color shr 16 and 0xFF, hacia shr 16 and 0xFF) shl 16) or
            (c(color shr 8 and 0xFF, hacia shr 8 and 0xFF) shl 8) or c(color and 0xFF, hacia and 0xFF)
    }

    /**
     * [color] con al menos [minimo] de contraste sobre [fondo]: si ya lo tiene no cambia; si no, se aclara (fondo oscuro) u oscurece (fondo claro)
     * poco a poco, conservando el tono, hasta llegar.
     */
    fun ajustar(color: Int, fondo: Int, minimo: Double = 3.0): Int {
        if (razon(color, fondo) >= minimo) return color
        val hacia = if (luminancia(fondo) < 0.5) 0xFFFFFFFF.toInt() else 0xFF000000.toInt()
        var t = 0.0
        var c = color
        while (t < 1.0 && razon(c, fondo) < minimo) {
            t += 0.05
            c = mezclar(color, hacia, t)
        }
        return c
    }
}
