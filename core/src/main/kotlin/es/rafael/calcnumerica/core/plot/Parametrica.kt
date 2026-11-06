package es.rafael.calcnumerica.core.plot

import es.rafael.calcnumerica.core.common.ContextoCalculo
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/** Una curva del plano (x(t), y(t)): escribe en `salida[0]` y `salida[1]` el punto de [t], o NaN donde no esté definida. */
fun interface Curva2D {
    fun evaluar(t: Double, salida: DoubleArray)
}

/**
 * Muestreo adaptativo de una curva paramétrica (x(t), y(t)) para dibujarla en la [Vista] dada.
 *
 * Parte de [muestras] valores uniformes de t y biseca cada intervalo mientras el punto medio quede a más de 0,15 % de la diagonal de la vista de
 * la cuerda (hasta [profundidad] niveles); los tramos que quedan enteros fuera de la vista por el mismo lado no se refinan. Donde un extremo no
 * está definido se biseca hasta el borde del dominio. Un intervalo agotado cuya cuerda sigue siendo larga (más de 25 % de la diagonal) es un salto
 * o un polo y corta la línea.
 */
object Parametrica {
    private const val TOLERANCIA = 0.0015
    private const val CUERDA_LARGA = 0.25
    private const val PROFUNDIDAD_BORDE = 45

    fun muestrear(
        curva: Curva2D,
        tMin: Double,
        tMax: Double,
        vista: Vista,
        muestras: Int = 600,
        profundidad: Int = 10,
        maxPuntos: Int = 80_000,
        ctx: ContextoCalculo? = null,
    ): Curva {
        require(tMax > tMin && tMin.isFinite() && tMax.isFinite()) { "el intervalo de t debe ser finito y no vacío" }
        return Muestreador(curva, vista, profundidad, maxPuntos, ctx).ejecutar(tMin, tMax, muestras.coerceAtLeast(8))
    }

    private class Muestreador(val c: Curva2D, val v: Vista, val profundidad: Int, val maxPuntos: Int, val ctx: ContextoCalculo?) {
        val xs = ListaDoubles(2048)
        val ys = ListaDoubles(2048)
        val anchoV = (v.xMax - v.xMin).takeIf { it.isFinite() && it > 0.0 } ?: 1.0
        val altoV = (v.yMax - v.yMin).takeIf { it.isFinite() && it > 0.0 } ?: 1.0
        var evaluaciones = 0

        /** Un punto del plano; `ok` es falso si no está definido. */
        class P(val x: Double, val y: Double) {
            val ok: Boolean get() = x.isFinite() && y.isFinite()
        }

        val buffer = DoubleArray(2)

        fun punto(t: Double): P {
            if (++evaluaciones % 256 == 0) ctx?.punto()
            ctx?.contarEvaluaciones(1)
            buffer[0] = Double.NaN
            buffer[1] = Double.NaN
            c.evaluar(t, buffer)
            return if (buffer[0].isFinite() && buffer[1].isFinite()) P(buffer[0], buffer[1]) else P(Double.NaN, Double.NaN)
        }

        fun ejecutar(tMin: Double, tMax: Double, n: Int): Curva {
            var t0 = tMin
            var p0 = punto(t0)
            anadir(p0)
            for (i in 1 until n) {
                val t1 = if (i == n - 1) tMax else tMin + (tMax - tMin) * i / (n - 1)
                val p1 = punto(t1)
                refinar(t0, p0, t1, p1, 0, 0)
                t0 = t1
                p0 = p1
            }
            ctx?.punto()
            return Curva(xs.aArray(), ys.aArray())
        }

        fun anadir(p: P) {
            if (!p.ok && xs.tamano > 0 && ys.ultimo().isNaN()) return
            xs.anadir(p.x)
            ys.anadir(p.y)
        }

        fun todosFuera(a: P, b: P, m: P): Boolean =
            (a.x < v.xMin && b.x < v.xMin && m.x < v.xMin) || (a.x > v.xMax && b.x > v.xMax && m.x > v.xMax) ||
                (a.y < v.yMin && b.y < v.yMin && m.y < v.yMin) || (a.y > v.yMax && b.y > v.yMax && m.y > v.yMax)

        /** Distancia (normalizada por la vista) de [m] al segmento a–b. */
        fun desviacion(a: P, b: P, m: P): Double {
            val ax = a.x / anchoV
            val ay = a.y / altoV
            val bx = b.x / anchoV
            val by = b.y / altoV
            val mx = m.x / anchoV
            val my = m.y / altoV
            val dx = bx - ax
            val dy = by - ay
            val l2 = dx * dx + dy * dy
            if (l2 == 0.0) return hypot(mx - ax, my - ay)
            val u = (((mx - ax) * dx + (my - ay) * dy) / l2).coerceIn(0.0, 1.0)
            return hypot(mx - (ax + u * dx), my - (ay + u * dy))
        }

        fun refinar(t0: Double, p0: P, t1: Double, p1: P, prof: Int, profBorde: Int) {
            if (!p0.ok && !p1.ok) {
                anadir(p1)
                return
            }
            val mixto = p0.ok != p1.ok
            val agotado = if (mixto) profBorde >= PROFUNDIDAD_BORDE else prof >= profundidad
            val tm = 0.5 * (t0 + t1)
            if (agotado || xs.tamano >= maxPuntos || tm <= t0 || tm >= t1) {
                hoja(p0, p1)
                return
            }
            val pm = punto(tm)
            val partir = when {
                mixto -> true
                !pm.ok -> true
                todosFuera(p0, p1, pm) -> false
                else -> desviacion(p0, p1, pm) > TOLERANCIA
            }
            if (!partir) {
                hoja(p0, p1)
                return
            }
            val sigProf = if (mixto) prof else prof + 1
            val sigBorde = if (mixto) profBorde + 1 else profBorde
            refinar(t0, p0, tm, pm, sigProf, sigBorde)
            refinar(tm, pm, t1, p1, sigProf, sigBorde)
        }

        fun hoja(p0: P, p1: P) {
            if (!p1.ok) {
                anadir(p1)
                return
            }
            if (p0.ok && hypot((p1.x - p0.x) / anchoV, (p1.y - p0.y) / altoV) > CUERDA_LARGA) anadir(P(Double.NaN, Double.NaN))
            anadir(p1)
        }
    }
}

/** Curvas polares r = r(θ): se muestrean como la paramétrica (r·cos θ, r·sin θ); un r negativo se dibuja al otro lado del polo. */
object Polar {
    fun muestrear(
        r: (Double) -> Double,
        tMin: Double,
        tMax: Double,
        vista: Vista,
        muestras: Int = 720,
        profundidad: Int = 10,
        maxPuntos: Int = 80_000,
        ctx: ContextoCalculo? = null,
    ): Curva = Parametrica.muestrear(
        Curva2D { t, s ->
            val rr = r(t)
            if (rr.isFinite()) {
                s[0] = rr * cos(t)
                s[1] = rr * sin(t)
            } else {
                s[0] = Double.NaN
                s[1] = Double.NaN
            }
        },
        tMin, tMax, vista, muestras, profundidad, maxPuntos, ctx,
    )

    /** Distancia al origen del punto (x, y); la usan las pruebas para comprobar r(θ). */
    internal fun radio(x: Double, y: Double) = abs(hypot(x, y))
}
