package es.rafael.calcnumerica.core.poly

import kotlin.math.abs
import kotlin.math.max

/**
 * Un polinomio real p(x) = a₀ + a₁x + … + aₙxⁿ (fase 17B). Por dentro los coeficientes van de MENOR a mayor grado; hacia fuera (calculadora,
 * formularios) se escriben de mayor a menor, como en MATLAB y en los libros: `[1, −3, 2]` es x² − 3x + 2. Los ceros de delante se quitan; el
 * polinomio nulo es `[0]` (grado 0, [esCero]).
 */
class Polinomio private constructor(private val c: DoubleArray) {
    /** Grado (0 para una constante y para el polinomio nulo). */
    val grado: Int get() = c.size - 1

    val esCero: Boolean get() = c.all { it == 0.0 }

    /** Coeficiente de xᵏ (0 si k > grado). */
    operator fun get(k: Int): Double = if (k in c.indices) c[k] else 0.0

    /** Coeficientes de mayor a menor grado. */
    fun descendentes(): DoubleArray = DoubleArray(c.size) { c[c.size - 1 - it] }

    /** Coeficientes de menor a mayor grado. */
    fun ascendentes(): DoubleArray = c.copyOf()

    operator fun plus(o: Polinomio): Polinomio = de(DoubleArray(max(c.size, o.c.size)) { this[it] + o[it] })

    operator fun minus(o: Polinomio): Polinomio = de(DoubleArray(max(c.size, o.c.size)) { this[it] - o[it] })

    /** Producto (convolución de los coeficientes). */
    operator fun times(o: Polinomio): Polinomio {
        val r = DoubleArray(c.size + o.c.size - 1)
        for (i in c.indices) for (j in o.c.indices) r[i + j] += c[i] * o.c[j]
        return de(r)
    }

    operator fun times(k: Double): Polinomio = de(DoubleArray(c.size) { c[it] * k })

    /**
     * División larga: (cociente, resto) con `this = cociente·d + resto` y grado(resto) < grado(d).
     * @throws IllegalArgumentException si [d] es el polinomio nulo.
     */
    fun dividir(d: Polinomio): Pair<Polinomio, Polinomio> {
        require(!d.esCero) { "No se puede dividir entre el polinomio nulo" }
        val n = grado
        val m = d.grado
        if (n < m) return CERO to this
        val resto = c.copyOf()
        val q = DoubleArray(n - m + 1)
        val lider = d.c[m]
        for (k in n - m downTo 0) {
            val f = resto[k + m] / lider
            q[k] = f
            for (j in 0..m) resto[k + j] -= f * d.c[j]
            resto[k + m] = 0.0 // exactamente cero: es lo que se ha eliminado
        }
        return de(q) to de(resto.copyOf(maxOf(m, 1)))
    }

    fun derivada(): Polinomio = if (grado == 0) CERO else de(DoubleArray(grado) { (it + 1) * c[it + 1] })

    /** Una primitiva, con constante de integración 0. */
    fun integral(): Polinomio = de(DoubleArray(c.size + 1) { if (it == 0) 0.0 else c[it - 1] / it })

    /** p(x) por la regla de Horner. */
    fun evaluar(x: Double): Double {
        var s = c[grado]
        for (k in grado - 1 downTo 0) s = s * x + c[k]
        return s
    }

    /**
     * p(x) por Horner junto con una COTA del error de redondeo de la evaluación: |p(x) − fl(p(x))| ≤ γ₂ₙ · Σ|aₖ||x|ᵏ, con γₖ = k·u/(1 − k·u)
     * (Higham, *Accuracy and Stability of Numerical Algorithms*, 2002, §5.1). Cerca de una raíz múltiple el valor calculado puede ser puro ruido: la cota
     * lo dice.
     */
    fun evaluarConCota(x: Double): Pair<Double, Double> {
        val ax = abs(x)
        var s = 0.0
        for (k in grado downTo 0) s = s * ax + abs(c[k])
        val ku = 2.0 * grado * U
        return evaluar(x) to (ku / (1.0 - ku)) * s
    }

    /** p(z) con z = re + i·im, por Horner en aritmética compleja: (Re, Im). */
    fun evaluarComplejo(re: Double, im: Double): Pair<Double, Double> {
        var sr = c[grado]
        var si = 0.0
        for (k in grado - 1 downTo 0) {
            val t = sr * re - si * im + c[k]
            si = sr * im + si * re
            sr = t
        }
        return sr to si
    }

    /** Σ|aₖ||z|ᵏ: la escala con la que se compara |p(z)| (error hacia atrás). */
    fun escalaEn(modulo: Double): Double {
        var s = 0.0
        for (k in grado downTo 0) s = s * modulo + abs(c[k])
        return s
    }

    override fun equals(other: Any?): Boolean = other is Polinomio && c.contentEquals(other.c)
    override fun hashCode(): Int = c.contentHashCode()
    override fun toString(): String = "Polinomio(${descendentes().joinToString(", ")})"

    companion object {
        /** Unidad de redondeo de los double (2⁻⁵³). */
        const val U: Double = 1.1102230246251565e-16

        val CERO: Polinomio = Polinomio(doubleArrayOf(0.0))

        /** Desde los coeficientes de MENOR a mayor grado. */
        fun de(ascendentes: DoubleArray): Polinomio {
            require(ascendentes.all { it.isFinite() }) { "Los coeficientes deben ser números finitos" }
            var n = ascendentes.size
            while (n > 1 && ascendentes[n - 1] == 0.0) n--
            return if (n == 0) CERO else Polinomio(ascendentes.copyOf(n).map { if (it == 0.0) 0.0 else it }.toDoubleArray())
        }

        /** Desde los coeficientes de MAYOR a menor grado (`[1, −3, 2]` = x² − 3x + 2). */
        fun deDescendentes(descendentes: DoubleArray): Polinomio = de(DoubleArray(descendentes.size) { descendentes[descendentes.size - 1 - it] })
    }
}
