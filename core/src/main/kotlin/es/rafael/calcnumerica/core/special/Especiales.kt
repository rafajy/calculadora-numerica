package es.rafael.calcnumerica.core.special

import java.lang.Math
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.floor

/**
 * Registro de las funciones especiales del lenguaje (fase 19D): nombre, número de argumentos, evaluación (NaN fuera del dominio, ±∞ si se
 * desborda) y el motivo en español cuando no están definidas, que el evaluador convierte en un error y el compilador real en NaN.
 */
object Especiales {
    /** Nombre → (mínimo, máximo) de argumentos. */
    val ARIDAD: Map<String, Pair<Int, Int>> = linkedMapOf(
        "gamma" to (1 to 1), "lgamma" to (1 to 1), "beta" to (2 to 2),
        "erf" to (1 to 1), "erfc" to (1 to 1), "erfinv" to (1 to 1),
        "besselj" to (2 to 2), "bessely" to (2 to 2), "besseli" to (2 to 2), "besselk" to (2 to 2),
        "zeta" to (1 to 1), "lambertw" to (1 to 2), "ellipk" to (1 to 1), "ellipe" to (1 to 1),
        // fase 28A
        "fresnelc" to (1 to 1), "fresnels" to (1 to 1), "airyai" to (1 to 1), "airybi" to (1 to 1), "ei" to (1 to 1), "expint" to (1 to 1),
        "sinint" to (1 to 1), "cosint" to (1 to 1), "digamma" to (1 to 1),
        "legendre" to (2 to 2), "chebyshevt" to (2 to 2), "chebyshevu" to (2 to 2), "hermite" to (2 to 2), "laguerre" to (2 to 2),
    )

    /** Fase 28A: las familias de polinomios ortogonales por su nombre en el lenguaje. */
    private val ORTOGONALES: Map<String, FamiliaOrtogonal> = FamiliaOrtogonal.entries.associateBy { it.nombre }

    val NOMBRES: Set<String> get() = ARIDAD.keys

    /** El valor de la función [nombre] en [a] (sus argumentos), o NaN si no está definida. */
    fun evaluar(nombre: String, a: DoubleArray): Double = when (nombre) {
        "gamma" -> Gamma.gamma(a[0])
        "lgamma" -> Gamma.lgamma(a[0])
        "beta" -> Gamma.beta(a[0], a[1])
        "erf" -> FuncionError.erf(a[0])
        "erfc" -> FuncionError.erfc(a[0])
        "erfinv" -> FuncionError.erfinv(a[0])
        "besselj" -> Bessel.j(a[0], a[1])
        "bessely" -> Bessel.y(a[0], a[1])
        "besseli" -> Bessel.i(a[0], a[1])
        "besselk" -> Bessel.k(a[0], a[1])
        "zeta" -> Zeta.zeta(a[0])
        "lambertw" -> rama(a)?.let { LambertW.w(a[0], it) } ?: Double.NaN
        "ellipk" -> Elipticas.k(a[0])
        "ellipe" -> Elipticas.e(a[0])
        "fresnelc" -> Fresnel.c(a[0])
        "fresnels" -> Fresnel.s(a[0])
        "airyai" -> Airy.ai(a[0])
        "airybi" -> Airy.bi(a[0])
        "ei" -> IntegralesExponenciales.ei(a[0])
        "expint" -> IntegralesExponenciales.e1(a[0])
        "sinint" -> IntegralesExponenciales.si(a[0])
        "cosint" -> IntegralesExponenciales.ci(a[0])
        "digamma" -> Digamma.psi(a[0])
        in ORTOGONALES.keys -> grado(a[0])?.let { Ortogonales.valor(ORTOGONALES.getValue(nombre), it, a[1]) } ?: Double.NaN
        else -> Double.NaN
    }

    private fun grado(n: Double): Int? = if (n == floor(n) && n >= 0 && n <= Ortogonales.MAX_GRADO) n.toInt() else null

    private fun rama(a: DoubleArray): Int? = when (if (a.size > 1) a[1] else 0.0) {
        0.0 -> 0
        -1.0 -> -1
        else -> null
    }

    private fun texto(x: Double): String =
        if (x == floor(x) && abs(x) < 1e15) x.toLong().toString().replace('-', '−') else x.toString().replace('.', ',').replace('-', '−')

    /** Por qué [nombre]([a]) no está definida, o `null` si lo está (un desbordamiento no es un motivo de dominio: lo trata quien llama). */
    fun motivo(nombre: String, a: DoubleArray): String? {
        if (a.any { it.isNaN() }) return "«$nombre»: un argumento no es un número"
        val x = a[0]
        fun ordenBessel(): String? = when {
            x != floor(x) -> "«$nombre»: el orden n debe ser un número entero (es ${texto(x)})"
            abs(x) > Bessel.MAX_ORDEN -> "«$nombre»: el orden debe estar entre −${Bessel.MAX_ORDEN} y ${Bessel.MAX_ORDEN}"
            else -> null
        }
        return when (nombre) {
            "gamma", "lgamma" -> if (Gamma.esPolo(x)) "«$nombre» tiene un polo en los enteros ≤ 0 (x = ${texto(x)})" else null
            "beta" -> when {
                Gamma.esPolo(x) -> "«beta» tiene un polo: a = ${texto(x)} es un entero ≤ 0"
                Gamma.esPolo(a[1]) -> "«beta» tiene un polo: b = ${texto(a[1])} es un entero ≤ 0"
                else -> null
            }
            "erf", "erfc" -> null
            "erfinv" -> when {
                abs(x) == 1.0 -> "«erfinv»(${texto(x)}) = ${if (x > 0) "∞" else "−∞"}"
                abs(x) > 1 -> "«erfinv» solo está definida en [−1, 1] (y = ${texto(x)})"
                else -> null
            }
            "besselj", "besseli" -> ordenBessel()
            "bessely", "besselk" -> ordenBessel() ?: when {
                a[1] == 0.0 -> if (nombre == "bessely") "«bessely»(n, 0) = −∞: la función tiene un polo en x = 0" else "«besselk»(n, 0) = ∞: la función tiene un polo en x = 0"
                a[1] < 0 -> "«$nombre» solo es real para x > 0 (x = ${texto(a[1])})"
                else -> null
            }
            "zeta" -> if (x == 1.0) "«zeta» tiene un polo en s = 1" else if (x == Double.NEGATIVE_INFINITY) "«zeta»(−∞) no tiene límite" else null
            "lambertw" -> {
                val r = rama(a)
                when {
                    r == null -> "«lambertw»: la rama debe ser 0 o −1 (es ${texto(a[1])})"
                    r == -1 && x == 0.0 -> "«lambertw»: W₋₁(0) = −∞"
                    r == -1 && x > 0 -> "«lambertw»: la rama −1 solo está definida en [−1/e, 0) (x = ${texto(x)})"
                    LambertW.w(x, r).isNaN() -> "«lambertw»(x) no es real para x < −1/e ≈ −0,3679 (x = ${texto(x)})"
                    else -> null
                }
            }
            "ellipk" -> when {
                x == 1.0 -> "«ellipk»(1) = ∞: la integral diverge (polo en m = 1)"
                x > 1 -> "«ellipk»(m) solo es real para m < 1 (m = ${texto(x)}; el parámetro es m = k²)"
                else -> null
            }
            "ellipe" -> if (x > 1) "«ellipe»(m) solo es real para m ≤ 1 (m = ${texto(x)}; el parámetro es m = k²)" else null
            "ei" -> if (x == 0.0) "«ei» tiene un polo en x = 0 (Ei(x) → −∞)" else null
            "expint" -> when {
                x == 0.0 -> "«expint» tiene un polo en x = 0 (E₁(x) → ∞)"
                x < 0 -> "«expint»(x) = E₁(x) solo es real para x > 0 (x = ${texto(x)}; para x < 0 use −ei(−x))"
                else -> null
            }
            "cosint" -> when {
                x == 0.0 -> "«cosint» tiene un polo en x = 0 (Ci(x) → −∞)"
                x < 0 -> "«cosint»(x) solo es real para x > 0 (x = ${texto(x)})"
                else -> null
            }
            "digamma" -> if (Digamma.esPolo(x)) "«digamma» tiene un polo en los enteros ≤ 0 (x = ${texto(x)})" else null
            in ORTOGONALES.keys -> when {
                x != floor(x) || x < 0 -> "«$nombre»(n, x): el grado n debe ser un entero ≥ 0 (es ${texto(x)})"
                x > Ortogonales.MAX_GRADO -> "«$nombre»(n, x): el grado debe ser como mucho ${Ortogonales.MAX_GRADO}"
                else -> null
            }
            else -> null
        }
    }

    /**
     * sin(πx) sin perder cifras cerca de los enteros y exacto en ellos: x se reduce a [−½, ½] restando enteros (exacto) antes de multiplicar por π.
     */
    fun sinPi(x: Double): Double {
        if (x.isNaN() || x.isInfinite()) return Double.NaN
        if (abs(x) >= 4.503599627370496E15) return 0.0 // todos los doubles son enteros
        var y = x % 2.0 // exacto, en (−2, 2)
        if (y > 1) y -= 2 else if (y < -1) y += 2 // (−1, 1]
        return when {
            y > 0.5 -> Math.sin(PI * (1 - y))
            y < -0.5 -> -Math.sin(PI * (1 + y))
            y == 0.0 -> 0.0
            else -> Math.sin(PI * y)
        }
    }
}
