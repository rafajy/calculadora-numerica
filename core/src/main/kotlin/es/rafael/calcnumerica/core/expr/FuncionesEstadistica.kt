package es.rafael.calcnumerica.core.expr

import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.interp.DistribucionT
import es.rafael.calcnumerica.core.stats.Binomial
import es.rafael.calcnumerica.core.stats.CalculoDistribucion
import es.rafael.calcnumerica.core.stats.TipoDistribucion
import es.rafael.calcnumerica.core.stats.ChiCuadrado
import es.rafael.calcnumerica.core.stats.Descriptiva
import es.rafael.calcnumerica.core.stats.Normal
import es.rafael.calcnumerica.core.stats.Poisson
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.sqrt

/**
 * Funciones de estadística de la calculadora (fase 17C): descriptiva de un vector, una matriz o varios números (`mean`, `median`, `std`, `var`; varianza
 * MUESTRAL) y distribuciones (`normpdf`, `normcdf`, `norminv`, `tcdf`, `tinv`, `chi2cdf`, `binomcdf`, `poisscdf`). El primer argumento de las
 * distribuciones puede ser un vector de puntos. No son funciones reales compilables (no valen en gráficos ni en métodos).
 */
internal object FuncionesEstadistica {
    /**
     * Fase 21K: las distribuciones con pdf, cdf e inversa, `<dist>pdf(x, …)`, `<dist>cdf(x, …)` y `<dist>inv(p, …)`, con los parámetros en el orden
     * del módulo Estadística. Completa también las de la 17C (`tpdf`, `chi2pdf`, `chi2inv`, `binompdf`, `binominv`, `poisspdf`, `poissinv`).
     */
    private val DISTRIBUCIONES: Map<String, TipoDistribucion> = linkedMapOf(
        "unif" to TipoDistribucion.UNIFORME, "exp" to TipoDistribucion.EXPONENCIAL, "gamma" to TipoDistribucion.GAMMA, "beta" to TipoDistribucion.BETA,
        "f" to TipoDistribucion.F, "logn" to TipoDistribucion.LOGNORMAL, "weibull" to TipoDistribucion.WEIBULL, "geo" to TipoDistribucion.GEOMETRICA,
        "hyge" to TipoDistribucion.HIPERGEOMETRICA, "nbin" to TipoDistribucion.BINOMIAL_NEGATIVA,
    )
    private val COMPLETAR: List<Pair<String, TipoDistribucion>> = listOf(
        "tpdf" to TipoDistribucion.T, "chi2pdf" to TipoDistribucion.CHI2, "chi2inv" to TipoDistribucion.CHI2, "binompdf" to TipoDistribucion.BINOMIAL,
        "binominv" to TipoDistribucion.BINOMIAL, "poisspdf" to TipoDistribucion.POISSON, "poissinv" to TipoDistribucion.POISSON,
    )

    val NOMBRES: Set<String> = setOf("mean", "median", "std", "var", "normpdf", "normcdf", "norminv", "tcdf", "tinv", "chi2cdf", "binomcdf", "poisscdf") +
        DISTRIBUCIONES.keys.flatMap { listOf("${it}pdf", "${it}cdf", "${it}inv") } + COMPLETAR.map { it.first }

    fun anadir(m: MutableMap<String, Funcion>) {
        fun descriptiva(nombre: String, f: (DoubleArray) -> Double) {
            m[nombre] = Funcion(nombre, 1, Int.MAX_VALUE) { a, p, _ -> Valor.Escalar(Mat.finito(f(datos(nombre, a, p)), p)) }
        }
        descriptiva("mean") { Descriptiva.sumaNeumaier(it) / it.size }
        descriptiva("median") { mediana(it) }
        m["var"] = Funcion("var", 1, Int.MAX_VALUE) { a, p, _ -> Valor.Escalar(Mat.finito(varianza("var", datos("var", a, p), p), p)) }
        m["std"] = Funcion("std", 1, Int.MAX_VALUE) { a, p, _ -> Valor.Escalar(Mat.finito(sqrt(varianza("std", datos("std", a, p), p)), p)) }

        // normal: (x) o (x, μ, σ)
        fun normal(nombre: String, f: (Double, Double, Double) -> Double, esProbabilidad: Boolean) {
            m[nombre] = Funcion(nombre, 1, 3) { a, p, _ ->
                if (a.size == 2) falla(p, "«$nombre» lleva 1 argumento (normal estándar) o 3: $nombre(x, μ, σ)")
                val mu = if (a.size == 3) real(nombre, a[1], p) else 0.0
                val sigma = if (a.size == 3) real(nombre, a[2], p) else 1.0
                if (!(sigma > 0)) falla(p, "«$nombre»: σ debe ser positiva")
                aplicar(nombre, a[0], p) { x ->
                    if (esProbabilidad && !(x > 0 && x < 1)) falla(p, "«$nombre»: la probabilidad debe estar entre 0 y 1 (sin incluirlos)")
                    f(x, mu, sigma)
                }
            }
        }
        normal("normpdf", { x, mu, s -> Normal.densidad(x, mu, s) }, false)
        normal("normcdf", { x, mu, s -> Normal.cdf(x, mu, s) }, false)
        normal("norminv", { q, mu, s -> Normal.cuantil(q, mu, s) }, true)

        m["tcdf"] = Funcion("tcdf", 2, 2) { a, p, _ ->
            val nu = gl("tcdf", "ν", a[1], p)
            aplicar("tcdf", a[0], p) { DistribucionT.cdf(it, nu) }
        }
        m["tinv"] = Funcion("tinv", 2, 2) { a, p, _ ->
            val nu = gl("tinv", "ν", a[1], p)
            aplicar("tinv", a[0], p) { q -> if (!(q > 0 && q < 1)) falla(p, "«tinv»: la probabilidad debe estar entre 0 y 1 (sin incluirlos)"); DistribucionT.cuantil(q, nu) }
        }
        m["chi2cdf"] = Funcion("chi2cdf", 2, 2) { a, p, _ ->
            val k = gl("chi2cdf", "k", a[1], p)
            aplicar("chi2cdf", a[0], p) { ChiCuadrado.cdf(it, k) }
        }
        m["binomcdf"] = Funcion("binomcdf", 3, 3) { a, p, _ ->
            val n = entero("binomcdf", "n", real("binomcdf", a[1], p), p)
            val pr = real("binomcdf", a[2], p)
            if (n < 0) falla(p, "«binomcdf»: n debe ser un entero ≥ 0")
            if (!(pr in 0.0..1.0)) falla(p, "«binomcdf»: p debe estar entre 0 y 1")
            aplicar("binomcdf", a[0], p) { Binomial.cdf(entero("binomcdf", "k", it, p), n, pr) }
        }
        for ((prefijo, tipo) in DISTRIBUCIONES) for (que in "pci") distribucion(m, prefijo + when (que) { 'p' -> "pdf"; 'c' -> "cdf"; else -> "inv" }, tipo, que)
        for ((nombre, tipo) in COMPLETAR) distribucion(m, nombre, tipo, nombre[nombre.length - 3])
        m["poisscdf"] = Funcion("poisscdf", 2, 2) { a, p, _ ->
            val lambda = real("poisscdf", a[1], p)
            if (!(lambda > 0)) falla(p, "«poisscdf»: λ debe ser positiva")
            aplicar("poisscdf", a[0], p) { Poisson.cdf(entero("poisscdf", "k", it, p), lambda) }
        }
    }

    /** pdf, cdf o inversa de [tipo]: el primer argumento (número o vector) y después sus parámetros. */
    private fun distribucion(m: MutableMap<String, Funcion>, nombre: String, tipo: TipoDistribucion, que: Char) {
        val np = tipo.numParametros
        m[nombre] = Funcion(nombre, np + 1, np + 1) { a, p, _ ->
            val par = DoubleArray(3) { if (it < np) real(nombre, a[it + 1], p) else 0.0 }
            CalculoDistribucion.motivoParametros(tipo, par[0], par[1], par[2])?.let { falla(p, "«$nombre»: $it") }
            val d = tipo.crear(par[0], par[1], par[2])
            aplicar(nombre, a[0], p) { x ->
                when (que) {
                    'p' -> d.densidad(x)
                    'c' -> d.cdf(x)
                    else -> { if (!(x > 0 && x < 1)) falla(p, "«$nombre»: la probabilidad debe estar entre 0 y 1 (sin incluirlos)"); d.cuantil(x) }
                }
            }
        }
    }

    private fun real(nombre: String, v: Valor, p: Int): Double = (v as? Valor.Escalar)?.valor ?: falla(p, "«$nombre» espera números reales, no ${Tipos.nombre(v)}")

    private fun gl(nombre: String, simbolo: String, v: Valor, p: Int): Double {
        val g = real(nombre, v, p)
        if (!(g > 0) || !g.isFinite()) falla(p, "«$nombre»: los grados de libertad $simbolo deben ser positivos")
        return g
    }

    private fun entero(nombre: String, simbolo: String, x: Double, p: Int): Int {
        if (x != floor(x) || abs(x) > 1e9) falla(p, "«$nombre»: $simbolo debe ser un número entero")
        return x.toInt()
    }

    /** f en un número o en cada elemento de un vector. */
    private fun aplicar(nombre: String, v: Valor, p: Int, f: (Double) -> Double): Valor = when (v) {
        is Valor.Escalar -> Valor.Escalar(Mat.finito(f(v.valor), p))
        is Valor.Vector -> Valor.Vector(DoubleArray(v.tamano) { Mat.finito(f(v[it]), p) })
        else -> falla(p, "«$nombre» espera un número o un vector de puntos, no ${Tipos.nombre(v)}")
    }

    /** Los datos: un vector, todos los elementos de una matriz o varios números sueltos. */
    private fun datos(nombre: String, a: List<Valor>, p: Int): DoubleArray {
        if (a.size == 1) {
            when (val v = a[0]) {
                is Valor.Vector -> return DoubleArray(v.tamano) { v[it] }
                is Valor.Matriz -> return v.aArray()
                is Valor.Escalar -> return doubleArrayOf(v.valor)
                else -> falla(p, "«$nombre» necesita un vector de datos, una matriz o varios números, no ${Tipos.nombre(v)}")
            }
        }
        return DoubleArray(a.size) { real(nombre, a[it], p) }
    }

    private fun varianza(nombre: String, x: DoubleArray, p: Int): Double {
        if (x.size < 2) falla(p, "«$nombre» necesita al menos 2 datos (la varianza muestral divide entre n − 1)")
        val m = Descriptiva.sumaNeumaier(x) / x.size
        var s1 = 0.0
        var s2 = 0.0
        for (v in x) { val d = v - m; s1 += d; s2 += d * d }
        return maxOf(0.0, (s2 - s1 * s1 / x.size) / (x.size - 1))
    }

    private fun mediana(x: DoubleArray): Double {
        val o = x.sortedArray()
        val h = (o.size - 1) * 0.5
        val lo = h.toInt()
        return o[lo] + (h - lo) * (o[minOf(lo + 1, o.size - 1)] - o[lo])
    }
}
