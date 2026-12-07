package android.graphics

/** Capa de compatibilidad (ordenador): el rectángulo de la zona de dibujo de una gráfica (los gestos la usan para pasar de píxeles a datos). */
class RectF(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    fun width(): Float = right - left

    fun height(): Float = bottom - top
}
