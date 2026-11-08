package es.rafael.calcnumerica.core.interp

import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.linalg.Thomas

/**
 * Un tramo del spline en [x0, x1]: Sᵢ(x) = a + b(x − x0) + c(x − x0)² + d(x − x0)³ (SPEC §12: «mostrar el polinomio de cada tramo»).
 */
class TramoSpline internal constructor(val x0: Double, val x1: Double, val a: Double, val b: Double, val c: Double, val d: Double) {
    /** El tramo como expresión del lenguaje en `x`, con todos los dígitos, en forma de Horner: a+(x−x0)*(b+(x−x0)*(c+(x−x0)*d)). */
    fun expresion(): String = FormulaLegible.anidada(doubleArrayOf(a, b, c, d), doubleArrayOf(x0, x0, x0, x0))

    fun legible(indice: Int, formato: (Double) -> String): String {
        val terminos = listOf(a to "", b to FormulaLegible.potencia(x0, 1, formato), c to FormulaLegible.potencia(x0, 2, formato), d to FormulaLegible.potencia(x0, 3, formato))
        return "S${FormulaLegible.subindice(indice)}(x) = ${FormulaLegible.suma(terminos, formato)},  ${formato(x0).conSigno(x0)} ≤ x ≤ ${formato(x1).conSigno(x1)}"
    }

    private fun String.conSigno(v: Double) = if (v < 0 && !startsWith("-") && !startsWith("−")) "−$this" else replace("-", "−")
    override fun toString() = "TramoSpline([$x0, $x1])"
}

/**
 * **Spline cúbico natural**: el único C² cúbico a trozos que interpola los datos con S″ = 0 en los dos extremos. Las segundas derivadas Mᵢ
 * salen de un sistema tridiagonal simétrico y diagonalmente dominante, hᵢ₋₁Mᵢ₋₁ + 2(hᵢ₋₁ + hᵢ)Mᵢ + hᵢMᵢ₊₁ = 6(Δyᵢ/hᵢ − Δyᵢ₋₁/hᵢ₋₁),
 * resuelto con el algoritmo de **Thomas** en O(n) (Burden y Faires, §3.5, alg. 3.4; de Boor, *A Practical Guide to Splines*, cap. IV).
 *
 * El spline ES la [funcion] tabulada con esas Mᵢ: se guarda en una variable y se llama en la calculadora (`s(1.5)`) dando los mismos valores
 * bit a bit, con el dominio explícito [x₀, xₙ] (no se extrapola).
 */
class SplineCubico internal constructor(val funcion: Valor.FuncionTabulada) : Interpolante {
    override fun evaluar(x: Double): Double = funcion.evaluar(x) ?: Double.NaN

    /** El polinomio de cada tramo, a partir de las Mᵢ: a = yᵢ, b = Δyᵢ/hᵢ − hᵢ(2Mᵢ + Mᵢ₊₁)/6, c = Mᵢ/2, d = (Mᵢ₊₁ − Mᵢ)/(6hᵢ). */
    fun tramos(): List<TramoSpline> {
        val x = funcion.xs()
        val y = funcion.ys()
        val m = funcion.segundas() ?: DoubleArray(x.size)
        return List(x.size - 1) { i ->
            val h = x[i + 1] - x[i]
            TramoSpline(x[i], x[i + 1], y[i], (y[i + 1] - y[i]) / h - h * (2 * m[i] + m[i + 1]) / 6.0, m[i] / 2.0, (m[i + 1] - m[i]) / (6.0 * h))
        }
    }

    fun tablaTramos(): Valor.Tabla = Valor.Tabla(listOf("desde x", "hasta x", "a", "b", "c", "d"), tramos().map { doubleArrayOf(it.x0, it.x1, it.a, it.b, it.c, it.d) })

    override fun formulaLegible(formato: (Double) -> String, maxLineas: Int): List<String> {
        val t = tramos()
        val lineas = t.take(maxLineas).mapIndexed { i, tramo -> tramo.legible(i + 1, formato) }
        return if (t.size > maxLineas) lineas + "… y ${t.size - maxLineas} tramos más (la tabla de tramos y la copia a precisión completa los tienen todos)" else lineas
    }

    override fun expresion(): String? = null
    override fun motivoSinExpresion(): String = "un spline está definido a trozos y no cabe en una sola expresión: se guarda como función tabulada (spline), que se llama igual, s(x)"

    /** Un tramo por línea: «S1(x) = <expresión> para x0 <= x <= x1», todo a precisión completa. */
    override fun copiaCompleta(): String = tramos().mapIndexed { i, t -> "S${i + 1}(x) = ${t.expresion()}   para ${t.x0} <= x <= ${t.x1}" }.joinToString("\n")

    override fun toString() = "SplineCubico(${funcion.numPuntos} nodos)"
}

object SplineNatural {
    fun interpolar(x: DoubleArray, y: DoubleArray, evaluarEn: DoubleArray = DoubleArray(0), ctx: ContextoCalculo = ComunInterpolacion.porOmision()): Resultado<ResultadoInterpolacion> {
        ComunInterpolacion.validar(x, y, 2, ordenadas = true)?.let { return Resultado.fallo(it) }
        ComunInterpolacion.validarPuntos(evaluarEn)?.let { return Resultado.fallo(it) }
        val a = x.first()
        val b = x.last()
        evaluarEn.firstOrNull { it < a || it > b }?.let {
            return Resultado.fallo(ErrorNumerico.ParametroInvalido("puntos de evaluación", "x = ${FormulaLegible.corto(it)} está fuera del dominio del spline, [${FormulaLegible.corto(a)}, ${FormulaLegible.corto(b)}]: un spline no se extrapola"))
        }
        val n = x.size
        ctx.reservarCeldas(6L * n)
        val m = DoubleArray(n)
        if (n > 2) {
            val k = n - 2 // incógnitas M₁…Mₙ₋₂ (M₀ = Mₙ₋₁ = 0)
            val inf = DoubleArray(k - 1)
            val diag = DoubleArray(k)
            val sup = DoubleArray(k - 1)
            val rhs = DoubleArray(k)
            for (i in 1..k) {
                if (i % 4096 == 0) ctx.punto()
                val h0 = x[i] - x[i - 1]
                val h1 = x[i + 1] - x[i]
                diag[i - 1] = 2 * (h0 + h1)
                if (i < k) sup[i - 1] = h1
                if (i > 1) inf[i - 2] = h0
                rhs[i - 1] = 6 * ((y[i + 1] - y[i]) / h1 - (y[i] - y[i - 1]) / h0)
            }
            when (val r = Thomas.resolver(inf, diag, sup, rhs, ctx)) {
                is Resultado.Fallo -> return r
                is Resultado.Exito -> { val s = r.valor.x; for (i in 0 until k) m[i + 1] = s[i] }
            }
        }
        val spline = SplineCubico(Valor.FuncionTabulada(x, y, m))
        return ComunInterpolacion.cerrar(MetodoId.INTERP_SPLINE, spline, x, y, evaluarEn, ctx)
    }
}
