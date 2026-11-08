package es.rafael.calcnumerica.core.interp

import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado

/**
 * El polinomio interpolador en la **forma de Lagrange**, evaluado con la **fórmula baricéntrica de segunda especie**
 * p(x) = Σ wⱼyⱼ/(x − xⱼ) / Σ wⱼ/(x − xⱼ), con wⱼ = 1/Πₖ≠ⱼ(xⱼ − xₖ) (Berrut y Trefethen, *SIAM Review* 46, 2004). Es O(n) por evaluación,
 * estable hacia delante con nodos bien distribuidos y exacta en los nodos (allí devuelve yⱼ). Los pesos se calculan con las diferencias
 * multiplicadas por 4/(b − a) para que no desborden ni se anulen con cientos de nodos (el factor común se cancela en el cociente).
 */
class PolinomioLagrange internal constructor(nodos: DoubleArray, valores: DoubleArray, pesos: DoubleArray, private val newton: PolinomioNewton) : Interpolante {
    private val x = nodos.copyOf()
    private val y = valores.copyOf()
    private val w = pesos.copyOf()

    fun nodos(): DoubleArray = x.copyOf()
    fun valores(): DoubleArray = y.copyOf()

    /** Los pesos baricéntricos (salvo un factor común, que no cambia el polinomio). */
    fun pesos(): DoubleArray = w.copyOf()

    override fun evaluar(x: Double): Double {
        var num = 0.0
        var den = 0.0
        for (j in this.x.indices) {
            val d = x - this.x[j]
            if (d == 0.0) return y[j]
            val t = w[j] / d
            num += t * y[j]
            den += t
        }
        return num / den
    }

    /** p(x) = Σ yⱼ·ℓⱼ(x), con el coeficiente yⱼ/Πₖ≠ⱼ(xⱼ − xₖ) delante del producto de los (x − xₖ). */
    override fun formulaLegible(formato: (Double) -> String, maxLineas: Int): List<String> {
        if (x.size > FormulaLegible.MAX_TERMINOS) return listOf(FormulaLegible.resumen(x.size))
        val terminos = x.indices.map { j ->
            var den = 1.0
            for (k in x.indices) if (k != j) den *= x[j] - x[k]
            (y[j] / den) to FormulaLegible.producto(x.indices.filter { it != j }.map { x[it] }, formato)
        }
        return listOf("p(x) = " + FormulaLegible.suma(terminos, formato))
    }

    /**
     * La copia a precisión completa es la FORMA DE NEWTON del mismo polinomio ([newton], diferencias divididas de los mismos datos): la de
     * Lagrange tiene n² factores y con 15 nodos ya no cabría en una expresión; la baricéntrica divide por cero en los nodos. Coincide con
     * [evaluar] salvo redondeo.
     */
    override fun expresion(): String? = newton.expresion()
    override fun motivoSinExpresion(): String? = newton.motivoSinExpresion()
    override fun copiaCompleta(): String = newton.copiaCompleta()
    override fun toString() = "PolinomioLagrange(${x.size} nodos)"
}

/** **Interpolación de Lagrange baricéntrica**: pesos en O(n²), luego cada evaluación en O(n). Nodos distintos, en cualquier orden. */
object LagrangeBaricentrico {
    fun interpolar(x: DoubleArray, y: DoubleArray, evaluarEn: DoubleArray = DoubleArray(0), ctx: ContextoCalculo = ComunInterpolacion.porOmision()): Resultado<ResultadoInterpolacion> {
        ComunInterpolacion.validar(x, y, 1, ordenadas = false)?.let { return Resultado.fallo(it) }
        ComunInterpolacion.validarPuntos(evaluarEn)?.let { return Resultado.fallo(it) }
        ctx.reservarCeldas(3L * x.size)
        val n = x.size
        val a = x.min()
        val b = x.max()
        val escala = if (b > a) 4.0 / (b - a) else 1.0
        val w = DoubleArray(n)
        for (j in 0 until n) {
            if (j % 64 == 0) ctx.punto()
            var p = 1.0
            for (k in 0 until n) if (k != j) p *= escala * (x[j] - x[k])
            w[j] = 1.0 / p
        }
        return ComunInterpolacion.cerrar(MetodoId.INTERP_LAGRANGE, PolinomioLagrange(x, y, w, PolinomioNewton(x, Newton.diferenciasDivididas(x, y, ctx))), x, y, evaluarEn, ctx)
    }
}
