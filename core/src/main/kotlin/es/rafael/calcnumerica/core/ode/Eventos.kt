package es.rafael.calcnumerica.core.ode

import es.rafael.calcnumerica.core.plataforma.ExcepcionLigera
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import es.rafael.calcnumerica.core.roots.ParametrosRaiz
import es.rafael.calcnumerica.core.roots.Toms748
import kotlin.math.abs
import kotlin.math.max

/** La función de un evento no está definida (o no es finita) en [t]. */
internal class EventoNoDefinido(val t: Double) : ExcepcionLigera(null)

/**
 * **Localización de eventos** g(t, y) = 0 (Hairer, Nørsett y Wanner, *Solving ODE I*, §II.6; Shampine y Thompson, 2000): en cada paso
 * aceptado se muestrea g sobre la salida densa en 4 subintervalos (dos ceros muy juntos en un mismo paso no se pierden así de fácil) y cada
 * cambio de signo se refina con **TOMS 748** sobre φ(t) = g(t, ŷ(t)). El residuo es |g(tₑ, ŷ(tₑ))|. Si es [terminal], el primero detiene la
 * integración.
 */
internal class DetectorEventos(private val g: FuncionEvento, private val terminal: Boolean, private val ctx: ContextoCalculo) {
    val eventos = ArrayList<EventoEdo>()
    private var gAnterior = Double.NaN

    private fun ev(t: Double, y: DoubleArray): Double {
        val v = g.evaluar(t, y)
        if (!v.isFinite()) throw EventoNoDefinido(t)
        return v
    }

    fun inicio(t: Double, y: DoubleArray) {
        gAnterior = ev(t, y)
    }

    /** Revisa el paso (ta, tb]; devuelve el evento si es terminal (la integración debe acabar en él). */
    fun paso(ta: Double, tb: Double, yb: DoubleArray, denso: (Double) -> DoubleArray): EventoEdo? {
        if (eventos.size >= MAX_EVENTOS) return null
        var s0 = ta
        var g0 = gAnterior
        for (k in 1..SUBINTERVALOS) {
            val s1 = if (k == SUBINTERVALOS) tb else ta + (tb - ta) * k / SUBINTERVALOS
            val y1 = if (k == SUBINTERVALOS) yb else denso(s1)
            val g1 = ev(s1, y1)
            val evento = when {
                g1 == 0.0 && g0 != 0.0 -> EventoEdo(s1, y1, 0.0)
                g0 != 0.0 && (g0 < 0) != (g1 < 0) && g1 != 0.0 -> localizar(s0, s1, g0, denso)
                else -> null
            }
            g0 = g1
            s0 = s1
            if (evento != null) {
                eventos.add(evento)
                if (terminal) { gAnterior = 0.0; return evento }
            }
        }
        gAnterior = g0
        return null
    }

    private fun localizar(a: Double, b: Double, ga: Double, denso: (Double) -> DoubleArray): EventoEdo {
        val phi = FuncionEscalar { t -> ev(t, denso(t)) }
        val lo = minOf(a, b)
        val hi = maxOf(a, b)
        val escala = max(abs(lo), abs(hi))
        val r = Toms748.resolver(phi, lo, hi, ParametrosRaiz(tolAbs = 4 * EPS * max(escala, Double.MIN_VALUE), tolRel = 4 * EPS, maxIter = 200), ctx)
        val te = if (r is Resultado.Exito) r.valor.x.coerceIn(lo, hi) else biseccion(phi, a, b, ga)
        val ye = denso(te)
        return EventoEdo(te, ye, abs(ev(te, ye)))
    }

    /** Si TOMS 748 no da una raíz verificada (φ con saltos), bisección pura sobre el cambio de signo: el instante, al menos, es seguro. */
    private fun biseccion(phi: FuncionEscalar, a0: Double, b0: Double, ga0: Double): Double {
        var a = a0
        var b = b0
        var ga = ga0
        repeat(200) {
            val m = 0.5 * (a + b)
            if (m == a || m == b) return m
            val gm = phi.evaluar(m)
            if (gm == 0.0) return m
            if ((gm < 0) == (ga < 0)) { a = m; ga = gm } else b = m
        }
        return 0.5 * (a + b)
    }

    companion object {
        const val SUBINTERVALOS = 4
        const val MAX_EVENTOS = 1000
        private const val EPS = 2.220446049250313E-16

        /** Interpolación cúbica de Hermite entre (ta, ya, fa) y (tb, yb, fb): la salida densa de los métodos sin una propia (orden 3). */
        fun hermite(ta: Double, ya: DoubleArray, fa: DoubleArray, tb: Double, yb: DoubleArray, fb: DoubleArray): (Double) -> DoubleArray = { t ->
            val h = tb - ta
            val s = (t - ta) / h
            val h00 = (1 + 2 * s) * (1 - s) * (1 - s)
            val h10 = s * (1 - s) * (1 - s)
            val h01 = s * s * (3 - 2 * s)
            val h11 = s * s * (s - 1)
            DoubleArray(ya.size) { i -> h00 * ya[i] + h10 * h * fa[i] + h01 * yb[i] + h11 * h * fb[i] }
        }
    }
}
