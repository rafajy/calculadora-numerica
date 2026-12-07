package es.rafael.calcnumerica.core.plot

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Traza
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import kotlin.math.abs

/** Las gráficas del módulo de integrales (SPEC §6: «tabla y curva de convergencia»). */
object GraficosInteg {
    private const val MAX_BORDES = 150

    /**
     * La curva de convergencia en log-log según la traza del método: en las reglas compuestas, la diferencia |I(n) − I(n/2)| frente a n (su pendiente es
     * −p: se LEE el orden); en Romberg, |R(k,k) − R(k−1,k−1)| frente a k junto a la del trapecio solo (la extrapolación gana órdenes); en Gauss-Kronrod
 * global, el error estimado frente a las evaluaciones. `null` si la traza no tiene datos suficientes.
     */
    fun convergencia(metodo: MetodoId, traza: Traza?): PlotScene? {
        if (traza == null || traza.filas.size < 2) return null
        val c = traza.columnas
        return when (metodo) {
            MetodoId.INTEG_ROMBERG -> romberg(traza)
            MetodoId.INTEG_TANH_SINH -> {
                val n = c.indexOf("nodos")
                val d = c.indexOf("diferencia")
                if (n < 0 || d < 0) null else serie(traza, n, d, "nodos evaluados", "|T(h) − T(2h)|", "Convergencia de tanh-sinh (los dígitos se duplican por nivel)", logX = true)
            }
            MetodoId.INTEG_FILON -> {
                val n = c.indexOf("subintervalos")
                val d = c.indexOf("diferencia")
                if (n < 0 || d < 0) null else serie(traza, n, d, "subintervalos", "cambio al duplicar", "Convergencia de Filon", logX = true)
            }
            MetodoId.INTEG_MONTE_CARLO -> {
                val n = c.indexOf("muestras")
                val e = c.indexOf("error estimado")
                if (n < 0 || e < 0) null else serie(traza, n, e, "puntos N", "error estimado", "Convergencia de Monte Carlo (pendiente −½ al azar; Halton, casi −1)", logX = true)
            }
            MetodoId.INTEG_GK_GLOBAL, MetodoId.INTEG_INFINITOS -> {
                val e = c.indexOf("error estimado")
                val v = c.indexOf("evaluaciones")
                if (e < 0 || v < 0) null else serie(traza, v, e, "evaluaciones", "error estimado", "Convergencia del método global", logX = true)
            }
            MetodoId.INTEG_OSCILATORIA_INFINITA -> {
                // fase 28C: lo que cambia la extrapolación de Wynn al añadir cada media onda
                val n = c.indexOf("onda")
                val d = c.indexOf("cambio")
                if (n < 0 || d < 0) null else serie(traza, n, d, "medias ondas", "cambio de la extrapolación", "Convergencia de la extrapolación ε de Wynn", logX = false)
            }
            MetodoId.INTEG_GAUSS_PESO -> null // fase 28B: una regla fija; su tabla son los nodos y los pesos
            MetodoId.INTEG_SIMPSON_ADAPTATIVO, MetodoId.INTEG_GK_ADAPTATIVO, MetodoId.INTEG_VALOR_PRINCIPAL, MetodoId.INTEG_ACUMULADA -> null // su gráfica es la partición o la propia curva
            else -> {
                val n = c.indexOf("n")
                val d = c.indexOf("diferencia")
                if (n < 0 || d < 0) null else serie(traza, n, d, "subintervalos n", "|I(n) − I(n/2)|", "Convergencia de la regla", logX = true)
            }
        }
    }

    private fun serie(t: Traza, cx: Int, cy: Int, ex: String, ey: String, titulo: String, logX: Boolean): PlotScene? {
        val ok = t.filas.filter { it[cx] > 0.0 && it[cy] > 0.0 && it[cx].isFinite() && it[cy].isFinite() }
        if (ok.size < 2) return null
        val xs = DoubleArray(ok.size) { ok[it][cx] }
        val ys = DoubleArray(ok.size) { ok[it][cy] }
        return PlotScene(
            listOf(Polilinea(xs, ys, GraficosRaiz.COLOR_CURVA, 1.5f), Puntos(xs, ys, GraficosRaiz.COLOR_PUNTOS, 3f)),
            EjeSpec(ex, if (logX) TipoEscala.LOGARITMICA else TipoEscala.LINEAL), EjeSpec(ey, TipoEscala.LOGARITMICA), titulo,
        )
    }

    private fun romberg(t: Traza): PlotScene? {
        val filas = t.filas
        val diag = ArrayList<Pair<Double, Double>>()
        val trap = ArrayList<Pair<Double, Double>>()
        for (k in 1 until filas.size) {
            val d = abs(filas[k][2 + k] - filas[k - 1][2 + k - 1])
            val dt = abs(filas[k][2] - filas[k - 1][2])
            if (d > 0.0 && d.isFinite()) diag.add(k.toDouble() to d)
            if (dt > 0.0 && dt.isFinite()) trap.add(k.toDouble() to dt)
        }
        if (diag.size < 2 && trap.size < 2) return null
        val primitivas = ArrayList<Primitiva>()
        if (trap.size >= 2) {
            primitivas.add(Polilinea(DoubleArray(trap.size) { trap[it].first }, DoubleArray(trap.size) { trap[it].second }, GraficosRaiz.COLORES_RAICES[1], 1.5f))
            primitivas.add(Puntos(DoubleArray(trap.size) { trap[it].first }, DoubleArray(trap.size) { trap[it].second }, GraficosRaiz.COLORES_RAICES[1], 2.5f))
        }
        if (diag.size >= 2) {
            primitivas.add(Polilinea(DoubleArray(diag.size) { diag[it].first }, DoubleArray(diag.size) { diag[it].second }, GraficosRaiz.COLOR_CURVA, 2f))
            primitivas.add(Puntos(DoubleArray(diag.size) { diag[it].first }, DoubleArray(diag.size) { diag[it].second }, GraficosRaiz.COLOR_PUNTOS, 3f))
        }
        return PlotScene(primitivas, EjeSpec("nivel k"), EjeSpec("cambio entre niveles", TipoEscala.LOGARITMICA), "Romberg (azul) frente al trapecio solo (rojo)")
    }

    /** La función en [a, b] con los extremos de los subintervalos de un método adaptativo como líneas verticales (hasta 150). */
    fun funcion(f: FuncionEscalar, a: Double, b: Double, bordes: DoubleArray): PlotScene? {
        val lo = minOf(a, b)
        val hi = maxOf(a, b)
        val n = 800
        val xs = DoubleArray(n) { lo + (hi - lo) * it / (n - 1) }
        val ys = DoubleArray(n) { val v = f.evaluar(xs[it]); if (v.isFinite()) v else Double.NaN }
        if (ys.all { it.isNaN() }) return null
        val ventana = GraficosRaiz.ventanaY(ys)
        val primitivas = ArrayList<Primitiva>()
        primitivas.add(LineaHorizontal(0.0, GraficosRaiz.COLOR_EJE, 1f, false))
        primitivas.add(Polilinea(xs, ys, GraficosRaiz.COLOR_CURVA, 1.5f))
        val paso = maxOf(1, (bordes.size + MAX_BORDES - 1) / MAX_BORDES)
        for (i in bordes.indices step paso) primitivas.add(LineaVertical(bordes[i], GraficosRaiz.COLOR_SIN_CONVERGENCIA, 1f, true))
        return PlotScene(primitivas, EjeSpec("x"), EjeSpec("f(x)", min = ventana?.first, max = ventana?.second), if (bordes.isEmpty()) "f(x)" else "f(x) y su partición")
    }

    /** La acumulada F(x) (azul, con sus puntos) junto al integrando f (naranja): F sube donde f es positiva y baja donde es negativa. `null` si no hay datos. */
    fun acumulada(x: DoubleArray, acumulada: DoubleArray, f: FuncionEscalar): PlotScene? {
        if (x.size < 2 || x.size != acumulada.size) return null
        val ys = DoubleArray(x.size) { val v = f.evaluar(x[it]); if (v.isFinite()) v else Double.NaN }
        val primitivas = ArrayList<Primitiva>()
        primitivas.add(LineaHorizontal(0.0, GraficosRaiz.COLOR_EJE, 1f, false))
        primitivas.add(Polilinea(x, ys, GraficosDeriv.COLOR_TANGENTE, 1.2f))
        primitivas.add(Polilinea(x, acumulada, GraficosRaiz.COLOR_CURVA, 2f))
        if (x.size <= 60) primitivas.add(Puntos(x, acumulada, GraficosRaiz.COLOR_PUNTOS, 3f))
        return PlotScene(primitivas, EjeSpec("x"), EjeSpec("F(x) (azul) y f(x) (naranja)"), "Función acumulada")
    }
}
