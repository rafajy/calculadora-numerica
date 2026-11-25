package es.rafael.calcnumerica.core.plot

import es.rafael.calcnumerica.core.physics.CampoPlano
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Gráfica de la electrostática y la magnetostática (fase 26E): equipotenciales (o líneas de B), líneas de E, fuentes, conductores y la circunferencia. */
object GraficosElectro {
    private const val ROJO = 0xFFC62828.toInt()
    private const val AZUL = 0xFF1565C0.toInt()
    private const val LINEA = 0xFF424242.toInt()

    /** La escena del campo; [circulo] = (cx, cy, r) la circunferencia de Gauss o Ampère si se pidió. */
    fun mapa(c: CampoPlano, circulo: DoubleArray?): PlotScene {
        val prim = ArrayList<Primitiva>()
        val n = c.niveles.size
        c.niveles.forEachIndexed { k, nivel ->
            if (!nivel.trazado.vacio) prim.add(Polilinea(nivel.trazado.xs, nivel.trazado.ys, Contorno.colorNivel(if (n > 1) k / (n - 1.0) else 0.5), if (c.magnetico) 1.6f else 1.1f))
        }
        for ((xs, ys) in c.lineas) prim.add(Polilinea(xs, ys, LINEA, 1.3f))
        for (cond in c.conductores) {
            val color = if (cond.potencial > 0) ROJO else if (cond.potencial < 0) AZUL else Graficos2D.COLOR_EJES
            if (cond.disco) {
                val t = DoubleArray(73) { 2 * PI * it / 72 }
                prim.add(Relleno(DoubleArray(t.size) { cond.x1 + cond.x2 * cos(t[it]) }, DoubleArray(t.size) { cond.y1 + cond.x2 * sin(t[it]) }, color))
            } else {
                val gruesa = cond.x1 == cond.x2 || cond.y1 == cond.y2
                if (gruesa) prim.add(Polilinea(doubleArrayOf(cond.x1, cond.x2), doubleArrayOf(cond.y1, cond.y2), color, 4f))
                else prim.add(Relleno(doubleArrayOf(cond.x1, cond.x2, cond.x2, cond.x1), doubleArrayOf(cond.y1, cond.y1, cond.y2, cond.y2), color))
            }
        }
        for ((f, hilo) in c.fuentes) {
            val color = if (f.valor > 0) ROJO else AZUL
            prim.add(Puntos(doubleArrayOf(f.x), doubleArrayOf(f.y), color, if (hilo) 6f else 5f))
            prim.add(Texto(f.x, f.y, if (c.magnetico) (if (f.valor > 0) "•" else "×") else (if (f.valor > 0) "+" else "−"), color, 12f, Alineacion.CENTRO))
        }
        if (circulo != null) {
            val t = DoubleArray(121) { 2 * PI * it / 120 }
            prim.add(Polilinea(DoubleArray(t.size) { circulo[0] + circulo[2] * cos(t[it]) }, DoubleArray(t.size) { circulo[1] + circulo[2] * sin(t[it]) }, 0xFF2E7D32.toInt(), 1.6f, discontinua = true))
        }
        c.punto?.let { prim.add(Puntos(doubleArrayOf(it[0]), doubleArrayOf(it[1]), 0xFF6A1B9A.toInt(), 5f)) }
        val v = c.vista
        return PlotScene(prim, EjeSpec("x", min = v.xMin, max = v.xMax), EjeSpec("y", min = v.yMin, max = v.yMax))
    }
}
