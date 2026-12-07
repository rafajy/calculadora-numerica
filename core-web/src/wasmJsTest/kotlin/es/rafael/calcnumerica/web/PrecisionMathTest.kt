package es.rafael.calcnumerica.web

import kotlin.math.abs
import kotlin.math.pow
import kotlin.test.Test

/**
 * Medición (no exige nada): el error en ulps de las funciones de `kotlin.math` en la web frente a StrictMath de Java (fdlibm, < 1 ulp del
 * valor exacto), con 400 valores por función. Lo imprime para decidir qué funciones hay que traer de fdlibm.
 */
class PrecisionMathTest {
    private fun ulps(a: Double, b: Double): Long = if (a == b) 0 else abs(a.toRawBits() - b.toRawBits())

    @Test
    fun medir() {
        val f: Map<String, (Double, Double) -> Double> = mapOf(
            "sin" to { x, _ -> kotlin.math.sin(x) }, "cos" to { x, _ -> kotlin.math.cos(x) }, "tan" to { x, _ -> kotlin.math.tan(x) },
            "exp" to { x, _ -> kotlin.math.exp(x) }, "log" to { x, _ -> kotlin.math.ln(x) }, "log10" to { x, _ -> kotlin.math.log10(x) },
            "sqrt" to { x, _ -> kotlin.math.sqrt(x) }, "cbrt" to { x, _ -> kotlin.math.cbrt(x) }, "atan" to { x, _ -> kotlin.math.atan(x) },
            "asin" to { x, _ -> kotlin.math.asin(x) }, "acos" to { x, _ -> kotlin.math.acos(x) }, "sinh" to { x, _ -> kotlin.math.sinh(x) },
            "cosh" to { x, _ -> kotlin.math.cosh(x) }, "tanh" to { x, _ -> kotlin.math.tanh(x) }, "expm1" to { x, _ -> kotlin.math.expm1(x) },
            "log1p" to { x, _ -> kotlin.math.ln1p(x) }, "pow" to { x, y -> x.pow(y) }, "atan2" to { x, y -> kotlin.math.atan2(y, x) },
            "hypot" to { x, y -> kotlin.math.hypot(x, y) },
        )
        for ((nombre, casos) in REF_MATH) {
            var max = 0L
            var distintos = 0
            for (c in casos) {
                val v = f.getValue(nombre)(Double.fromBits(c[0]), Double.fromBits(c[1]))
                val u = ulps(v, Double.fromBits(c[2]))
                if (u != 0L) distintos++
                if (u > max) max = u
            }
            println("PRECISION $nombre: máx $max ulps, distintos de fdlibm $distintos/${casos.size}")
        }
    }
}
