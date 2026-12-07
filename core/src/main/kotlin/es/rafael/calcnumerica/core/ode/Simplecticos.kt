package es.rafael.calcnumerica.core.ode

import java.lang.Math
import kotlin.math.abs
import kotlin.math.max

/**
 * **Integradores geométricos** (fase 23D; Hairer, Lubich y Wanner, *Geometric Numerical Integration*, 2.ª ed., 2006; Leimkuhler y Reich, 2004): en
 * sistemas hamiltonianos conservan la estructura simpléctica, así que la energía no deriva en integraciones largas (oscila acotada, con amplitud
 * O(hᵖ)), cosa que RK4 o RK45 no garantizan (su error de energía crece con t).
 *
 * - **Störmer–Verlet** (velocidad-Verlet) para q″ = a(t, q): v₊½ = v + (h/2)·a(q), q₊ = q + h·v₊½, v₊ = v₊½ + (h/2)·a(q₊). Orden 2, simpléctico y
 *   reversible; una evaluación de la fuerza por paso (la del final se reutiliza al empezar el siguiente).
 * - **Yoshida de orden 4** (Yoshida, 1990): tres pasos de Verlet de h·w₁, h·w₀, h·w₁ con w₁ = 1/(2 − 2^(1/3)), w₀ = −2^(1/3)/(2 − 2^(1/3)).
 * - **Punto medio implícito** y₊ = y + h·f(t + h/2, (y + y₊)/2): simpléctico para CUALQUIER hamiltoniano (no exige separabilidad) y conserva
 *   exactamente los invariantes cuadráticos (la energía de un oscilador lineal); el sistema implícito se resuelve con el Newton interno de la 10B.
 *
 * Los estados de un sistema mecánico van por parejas (q, q′), como los da [ParserSistema] con ecuaciones de orden 2: en las posiciones pares están
 * las q y en las impares las velocidades, cuya derivada es la aceleración.
 */
object Simplecticos {
    private val W1 = 1.0 / (2.0 - Math.cbrt(2.0))
    private val W0 = -Math.cbrt(2.0) / (2.0 - Math.cbrt(2.0))

    /** Los pesos de la composición de Yoshida (suman 1). */
    val PESOS_YOSHIDA4: DoubleArray = doubleArrayOf(W1, W0, W1)

    /**
     * Un paso de velocidad-Verlet de [h] desde [t] sobre [y] (pares (q, q′)), que se modifica. [acel] trae f(t, y) (su componente impar es la
     * aceleración) y sale con f(t + h, y₊): así el paso siguiente no la recalcula.
     */
    internal fun verlet(ev: EvaluadorEdo, t: Double, y: DoubleArray, h: Double, acel: DoubleArray) {
        val dim = y.size
        var i = 0
        while (i + 1 < dim) {
            y[i + 1] += 0.5 * h * acel[i + 1]
            y[i] += h * y[i + 1]
            i += 2
        }
        ev.ev(t + h, y, acel)
        i = 0
        while (i + 1 < dim) {
            y[i + 1] += 0.5 * h * acel[i + 1]
            i += 2
        }
        // la derivada de q es q′: tras el último medio paso de las velocidades, f(t + h, y₊) tiene que llevar las velocidades nuevas
        i = 0
        while (i + 1 < dim) {
            acel[i] = y[i + 1]
            i += 2
        }
    }

    /** Un paso del punto medio implícito: u = y + (h/2)·f(t + h/2, u) por Newton y y₊ = 2u − y; `null` si el Newton no converge. */
    internal fun puntoMedio(ev: EvaluadorEdo, t: Double, y: DoubleArray, h: Double, escala: Double): DoubleArray? {
        val f = DoubleArray(y.size).also { ev.ev(t, y, it) }
        val pred = DoubleArray(y.size) { y[it] + 0.5 * h * f[it] }
        val u = NewtonInterno.resolver(ev, t + 0.5 * h, y.copyOf(), 0.5 * h, pred, escala) ?: return null
        return DoubleArray(y.size) { 2 * u[it] - y[it] }
    }
}

/**
 * La deriva de una cantidad que debería conservarse (la energía) a lo largo de una solución: E(tₖ, yₖ) − E(t₀, y₀) en cada instante de salida, su
 * máximo en valor absoluto y ese máximo relativo a |E(t₀)| (`null` si E(t₀) = 0). Sirve con cualquier integrador: con los simplécticos oscila
 * acotada; con RK4 o RK45 crece con t.
 */
class DerivaConservada internal constructor(val t: DoubleArray, val deriva: DoubleArray, val maxima: Double, val relativa: Double?) {
    companion object {
        /** Evalúa [e] en los instantes guardados de [s] (los de la tabla: hasta unos 2000 en los de paso fijo). `null` si E no está definida en alguno. */
        fun de(s: SolucionEdo, e: FuncionEvento): DerivaConservada? {
            val ts = s.t
            val ys = s.y
            val e0 = e.evaluar(ts[0], ys[0])
            if (!e0.isFinite()) return null
            val d = DoubleArray(ts.size)
            var m = 0.0
            for (k in ts.indices) {
                val v = e.evaluar(ts[k], ys[k])
                if (!v.isFinite()) return null
                d[k] = v - e0
                m = max(m, abs(d[k]))
            }
            return DerivaConservada(ts, d, m, if (e0 != 0.0) m / abs(e0) else null)
        }
    }
}
