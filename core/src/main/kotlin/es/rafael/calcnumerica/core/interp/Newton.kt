package es.rafael.calcnumerica.core.interp

import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado

/**
 * Polinomio en la **forma de Newton** p(x) = c₀ + c₁(x − z₀) + c₂(x − z₀)(x − z₁) + … con coeficientes = diferencias divididas. Se evalúa
 * por Horner anidado, p = cₙ; p = cₖ + (x − zₖ)·p (Burden y Faires, *Análisis numérico*, §3.3), que es O(n) y es exactamente la expresión
 * que da [expresion]. Los nodos pueden repetirse (Hermite, §3.4).
 *
 * @param nodos z₀, …, zₙ₋₁ (uno más de los que usa la forma: el último no interviene, pero es un nodo de los datos).
 */
class PolinomioNewton internal constructor(nodos: DoubleArray, coeficientes: DoubleArray, val esHermite: Boolean = false) : Interpolante {
    private val z = nodos.copyOf()
    private val c = coeficientes.copyOf()

    init {
        require(z.size == c.size && c.isNotEmpty())
    }

    fun nodos(): DoubleArray = z.copyOf()
    fun coeficientes(): DoubleArray = c.copyOf()
    val grado: Int get() = c.size - 1

    override fun evaluar(x: Double): Double {
        var p = c[c.size - 1]
        for (k in c.size - 2 downTo 0) p = c[k] + (x - z[k]) * p
        return p
    }

    /** p′(x) por la misma recurrencia derivada: d = d·(x − zₖ) + p, p = cₖ + (x − zₖ)·p. */
    fun derivada(x: Double): Double {
        var p = c[c.size - 1]
        var d = 0.0
        for (k in c.size - 2 downTo 0) {
            d = p + (x - z[k]) * d
            p = c[k] + (x - z[k]) * p
        }
        return d
    }

    /**
     * Los coeficientes a₀, a₁, … de p(x) = Σ aₖ xᵏ, desarrollando la forma anidada; `null` con más de 40 coeficientes. Es una forma MAL
     * condicionada con muchos nodos o lejos del origen (abscisas 1990…2030): solo se ofrece para leerla, no para evaluar.
     */
    fun enPotencias(): DoubleArray? {
        if (c.size > 40) return null
        var q = doubleArrayOf(c[c.size - 1])
        for (k in c.size - 2 downTo 0) {
            // q ← cₖ + (x − zₖ)·q
            val r = DoubleArray(q.size + 1)
            for (i in q.indices) {
                r[i + 1] += q[i]
                r[i] -= z[k] * q[i]
            }
            r[0] += c[k]
            q = r
        }
        return q
    }

    override fun formulaLegible(formato: (Double) -> String, maxLineas: Int): List<String> {
        if (c.size > FormulaLegible.MAX_TERMINOS) return listOf(FormulaLegible.resumen(c.size))
        val terminos = c.indices.map { k -> c[k] to FormulaLegible.producto(z.take(k), formato) }
        return listOf("p(x) = " + FormulaLegible.suma(terminos, formato))
    }

    private val texto: String by lazy { FormulaLegible.anidada(c, z) }
    private val problema: String? by lazy { FormulaLegible.problemaDeExpresion(texto) }

    override fun expresion(): String? = if (problema == null) texto else null
    override fun motivoSinExpresion(): String? = problema
    override fun copiaCompleta(): String = texto
    override fun toString() = "PolinomioNewton(grado $grado)"
}

/**
 * **Interpolación de Newton por diferencias divididas** (Burden y Faires, §3.3, alg. 3.2): el polinomio de grado ≤ n − 1 que pasa por los n
 * puntos, con la tabla de diferencias f[x₀…xₖ] calculada en sitio en O(n²). Los nodos han de ser distintos (no hace falta ordenarlos).
 */
object Newton {
    fun interpolar(x: DoubleArray, y: DoubleArray, evaluarEn: DoubleArray = DoubleArray(0), ctx: ContextoCalculo = ComunInterpolacion.porOmision()): Resultado<ResultadoInterpolacion> {
        ComunInterpolacion.validar(x, y, 1, ordenadas = false)?.let { return Resultado.fallo(it) }
        ComunInterpolacion.validarPuntos(evaluarEn)?.let { return Resultado.fallo(it) }
        ctx.reservarCeldas(2L * x.size)
        val c = diferenciasDivididas(x, y, ctx)
        return ComunInterpolacion.cerrar(MetodoId.INTERP_NEWTON, PolinomioNewton(x, c), x, y, evaluarEn, ctx)
    }

    /** f[x₀], f[x₀,x₁], …, f[x₀…xₙ₋₁] en sitio: para j = 1…n−1, cᵢ ← (cᵢ − cᵢ₋₁)/(xᵢ − xᵢ₋ⱼ) con i de n−1 a j. */
    internal fun diferenciasDivididas(x: DoubleArray, y: DoubleArray, ctx: ContextoCalculo): DoubleArray {
        val n = x.size
        val c = y.copyOf()
        for (j in 1 until n) {
            ctx.punto()
            for (i in n - 1 downTo j) c[i] = (c[i] - c[i - 1]) / (x[i] - x[i - j])
        }
        return c
    }
}
