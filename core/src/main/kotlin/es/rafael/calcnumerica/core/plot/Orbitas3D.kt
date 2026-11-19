package es.rafael.calcnumerica.core.plot

import es.rafael.calcnumerica.core.physics.OrbitasNCuerpos

/**
 * Las órbitas de N cuerpos en 3D (fase 23F) para el renderizador de la 12B: cada cuerpo con su color y la MISMA escala en los tres ejes (a
 * diferencia de la caja cúbica de las curvas de la 12B, que normaliza cada eje por separado): una órbita circular inclinada se ve circular.
 */
class Orbitas3D(private val o: OrbitasNCuerpos) {
    private val rangos: Array<DoubleArray>
    private val centro = DoubleArray(3)
    private val semilado: Double

    init {
        require(o.dimension == 3) { "Orbitas3D es para tres dimensiones" }
        val mn = DoubleArray(3) { Double.POSITIVE_INFINITY }
        val mx = DoubleArray(3) { Double.NEGATIVE_INFINITY }
        for (p in o.posiciones) for (b in 0 until o.n) for (c in 0 until 3) { mn[c] = minOf(mn[c], p[b * 3 + c]); mx[c] = maxOf(mx[c], p[b * 3 + c]) }
        semilado = maxOf(maxOf(mx[0] - mn[0], mx[1] - mn[1], mx[2] - mn[2]) / 2, 1e-300)
        for (c in 0 until 3) centro[c] = 0.5 * (mn[c] + mx[c])
        rangos = Array(3) { c -> doubleArrayOf(centro[c] - semilado, centro[c] + semilado) }
    }

    private fun normal(v: Double, c: Int) = (v - centro[c]) / semilado

    fun fotograma(cam: Camara): FotogramaCurva3D {
        val k = o.t.size
        val seg = FloatArray(4 * o.n * (k - 1))
        val colores = IntArray(o.n * (k - 1))
        val tmp = DoubleArray(3)
        var s = 0
        for (b in 0 until o.n) {
            var px = 0f; var py = 0f
            for (i in 0 until k) {
                val p = o.posiciones[i]
                cam.proyectar(normal(p[b * 3], 0), normal(p[b * 3 + 1], 1), normal(p[b * 3 + 2], 2), tmp)
                val x = tmp[0].toFloat(); val y = tmp[1].toFloat()
                if (i > 0) {
                    seg[4 * s] = px; seg[4 * s + 1] = py; seg[4 * s + 2] = x; seg[4 * s + 3] = y
                    colores[s] = Graficos2D.color(b)
                    s++
                }
                px = x; py = y
            }
        }
        val (ejes, etiquetas) = OrdenPintor.caja(cam, rangos, listOf("x", "y", "z"))
        return FotogramaCurva3D(seg, colores, ejes, etiquetas)
    }
}
