package es.rafael.calcnumerica.core.special

import java.lang.Math

/**
 * Aritmética mínima en doble-doble (un valor = alto + bajo) para las fases de Fresnel y de Airy, que con argumentos grandes necesitan x² o
 * (2/3)·x^(3/2) con más cifras de las que da un double. Producto exacto de Dekker con la partición de Veltkamp (Dekker, *Numer. Math.* 18, 1971):
 * sin `Math.fma`, que en Android solo existe desde la API 33.
 */
internal object DobleDoble {
    private const val PARTIDOR = 134217729.0 // 2²⁷ + 1

    /** El error de redondeo de a·b = [p] (exacto mientras |a|, |b| < 10³⁰⁰ / 2²⁷). */
    fun errorProducto(a: Double, b: Double, p: Double): Double {
        val ca = PARTIDOR * a
        val a1 = ca - (ca - a)
        val a2 = a - a1
        val cb = PARTIDOR * b
        val b1 = cb - (cb - b)
        val b2 = b - b1
        return ((a1 * b1 - p) + a1 * b2 + a2 * b1) + a2 * b2
    }

    /** x^(3/2)·(2/3) = ζ como (alto, bajo), con error relativo del orden de ε². */
    fun zetaAiry(x: Double): DoubleArray {
        val s = Math.sqrt(x)
        val ss = s * s
        val sBajo = ((x - ss) - errorProducto(s, s, ss)) / (2 * s) // √x = s + sBajo
        val p = x * s
        val pBajo = errorProducto(x, s, p) + x * sBajo // x^(3/2) = p + pBajo
        val d = 2 * p
        val dBajo = 2 * pBajo
        val q = d / 3
        val t = 3 * q
        val resto = (d - t) - errorProducto(3.0, q, t)
        return doubleArrayOf(q, (resto + dBajo) / 3)
    }
}
