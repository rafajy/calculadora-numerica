package es.rafael.calcnumerica.core.ode

import es.rafael.calcnumerica.core.common.MetodoId

/**
 * Un método de Runge-Kutta explícito por su tablero de Butcher (c, A, b) y su orden (Butcher, *Numerical Methods for Ordinary Differential
 * Equations*, 3.ª ed., §23; Hairer, Nørsett y Wanner, *Solving ODE I*, §II.1):
 * - **Euler** (orden 1); **Ralston** (orden 2, α = 2/3: el de menor error de truncamiento); **Heun** (trapecio explícito, orden 2);
 *   **punto medio** (orden 2); **RK4** clásico (orden 4).
 */
internal class TableroRK(val c: DoubleArray, val a: Array<DoubleArray>, val b: DoubleArray, val orden: Int) {
    val etapas: Int get() = b.size

    /** Un paso de y(t) a y(t + h) en [salida]; [k] son las etapas (etapas × n) que se reutilizan. */
    fun paso(ev: EvaluadorEdo, t: Double, y: DoubleArray, h: Double, k: Array<DoubleArray>, aux: DoubleArray, salida: DoubleArray) {
        val n = y.size
        for (s in 0 until etapas) {
            for (i in 0 until n) {
                var suma = 0.0
                for (j in 0 until s) suma += a[s][j] * k[j][i]
                aux[i] = y[i] + h * suma
            }
            ev.ev(t + c[s] * h, aux, k[s])
        }
        for (i in 0 until n) {
            var suma = 0.0
            for (s in 0 until etapas) suma += b[s] * k[s][i]
            salida[i] = y[i] + h * suma
        }
    }

    companion object {
        val EULER = TableroRK(doubleArrayOf(0.0), arrayOf(doubleArrayOf()), doubleArrayOf(1.0), 1)
        val RALSTON = TableroRK(doubleArrayOf(0.0, 2.0 / 3), arrayOf(doubleArrayOf(), doubleArrayOf(2.0 / 3)), doubleArrayOf(0.25, 0.75), 2)
        val HEUN = TableroRK(doubleArrayOf(0.0, 1.0), arrayOf(doubleArrayOf(), doubleArrayOf(1.0)), doubleArrayOf(0.5, 0.5), 2)
        val PUNTO_MEDIO = TableroRK(doubleArrayOf(0.0, 0.5), arrayOf(doubleArrayOf(), doubleArrayOf(0.5)), doubleArrayOf(0.0, 1.0), 2)
        val RK4 = TableroRK(
            doubleArrayOf(0.0, 0.5, 0.5, 1.0),
            arrayOf(doubleArrayOf(), doubleArrayOf(0.5), doubleArrayOf(0.0, 0.5), doubleArrayOf(0.0, 0.0, 1.0)),
            doubleArrayOf(1.0 / 6, 1.0 / 3, 1.0 / 3, 1.0 / 6), 4,
        )

        fun de(m: MetodoId): TableroRK? = when (m) {
            MetodoId.EDO_EULER -> EULER
            MetodoId.EDO_RALSTON -> RALSTON
            MetodoId.EDO_HEUN -> HEUN
            MetodoId.EDO_PUNTO_MEDIO -> PUNTO_MEDIO
            MetodoId.EDO_RK4 -> RK4
            else -> null
        }
    }
}

/**
 * Los métodos **multipaso de Adams** (Hairer, Nørsett y Wanner, *Solving ODE I*, §III.1), con los primeros valores por RK4 del mismo paso:
 * - **AB2** y **AB4**: Adams-Bashforth explícitos de orden 2 y 4, yₙ₊₁ = yₙ + h·Σ βⱼ fₙ₋ⱼ.
 * - **AB2-AM2** y **AB4-AM4**: predictor-corrector PECE: predice con AB, evalúa, corrige con Adams-Moulton del mismo orden (AM2 = trapecio,
 *   AM4 = el de 3 pasos, yₙ₊₁ = yₙ + h/24·(9fₙ₊₁ + 19fₙ − 5fₙ₋₁ + fₙ₋₂)) y vuelve a evaluar. El número es el ORDEN (PLAN, decisión 6).
 */
internal class Adams(val explicito: DoubleArray, val implicito: DoubleArray?, val orden: Int) {
    /** Cuántos valores previos de f usa el predictor. */
    val pasos: Int get() = explicito.size

    companion object {
        private val AB2 = doubleArrayOf(1.5, -0.5)
        private val AB4 = doubleArrayOf(55.0 / 24, -59.0 / 24, 37.0 / 24, -9.0 / 24)
        private val AM2 = doubleArrayOf(0.5, 0.5) // f_{n+1}, f_n
        private val AM4 = doubleArrayOf(9.0 / 24, 19.0 / 24, -5.0 / 24, 1.0 / 24) // f_{n+1}, f_n, f_{n-1}, f_{n-2}

        fun de(m: MetodoId): Adams? = when (m) {
            MetodoId.EDO_AB2 -> Adams(AB2, null, 2)
            MetodoId.EDO_AB4 -> Adams(AB4, null, 4)
            MetodoId.EDO_AB2_AM2 -> Adams(AB2, AM2, 2)
            MetodoId.EDO_AB4_AM4 -> Adams(AB4, AM4, 4)
            else -> null
        }
    }
}
