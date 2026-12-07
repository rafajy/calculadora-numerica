package es.rafael.calcnumerica.core.interp

import es.rafael.calcnumerica.core.plataforma.textoDouble
import es.rafael.calcnumerica.core.expr.Parseo
import es.rafael.calcnumerica.core.expr.Parser
import java.math.BigDecimal
import java.math.MathContext
import kotlin.math.abs

/**
 * Fórmulas de los interpolantes (SPEC §12: «legibles término a término + copia a precisión completa»).
 *
 * - **Legible**: cada número con 6 cifras significativas, los signos como operadores («− 3·x·(x − 2)»), los términos nulos omitidos y los
 *   factores repetidos como potencias (x², (x − 1)³). Los números los escribe un formato que se pasa (la app usa la coma decimal).
 * - **Completa**: una expresión del lenguaje con cada `double` en su representación más corta que lo recupera (`Double.toString`), de modo que
 *   la forma anidada de Newton, `c₀+(x-z₀)*(c₁+(x-z₁)*(…))`, hace EXACTAMENTE las mismas operaciones IEEE que la evaluación del interpolante.
 */
object FormulaLegible {
    /** Un polinomio con más términos no se escribe término a término (no se podría leer): se resume. */
    const val MAX_TERMINOS = 40

    internal fun resumen(n: Int) = "p(x): polinomio de grado ${n - 1}, con demasiados términos para escribirlo (más de $MAX_TERMINOS); la copia a precisión completa sí lo tiene entero"

    /** 6 cifras significativas sin ceros de sobra, con punto decimal: 0.5, 3.5, 1.23457e-7. */
    fun corto(v: Double): String {
        if (v == 0.0) return "0"
        if (!v.isFinite()) return textoDouble(v)
        val r = BigDecimal(v).round(MathContext(6)).stripTrailingZeros()
        val a = abs(v)
        return if (a >= 1e-4 && a < 1e9) r.toPlainString() else {
            val e = r.precision() - r.scale() - 1
            val mantisa = r.movePointLeft(e).stripTrailingZeros().toPlainString()
            "${mantisa}e$e"
        }
    }

    // ---------- legible ----------

    /** El factor (x − z): «x» si z = 0, «(x + 2)» si z = −2. */
    internal fun factor(z: Double, formato: (Double) -> String): String = when {
        z == 0.0 -> "x"
        z < 0 -> "(x + ${formato(-z)})"
        else -> "(x − ${formato(z)})"
    }

    /** Un factor elevado: x, x², (x − 1)³… */
    internal fun potencia(z: Double, k: Int, formato: (Double) -> String): String = factor(z, formato) + if (k == 1) "" else superindice(k)

    /** El producto de (x − zᵢ) agrupando los nodos iguales consecutivos como potencias: x²·(x − 1). */
    internal fun producto(nodos: List<Double>, formato: (Double) -> String): String {
        val partes = ArrayList<String>()
        var i = 0
        while (i < nodos.size) {
            var j = i
            while (j + 1 < nodos.size && nodos[j + 1] == nodos[i]) j++
            partes.add(potencia(nodos[i], j - i + 1, formato))
            i = j + 1
        }
        return partes.joinToString("·")
    }

    /** Suma de términos (coeficiente, producto ya escrito, o vacío si es la constante): «1 + 2·x − 3·x·(x − 1)»; sin términos, «0». */
    internal fun suma(terminos: List<Pair<Double, String>>, formato: (Double) -> String): String {
        val sb = StringBuilder()
        for ((c, p) in terminos) {
            if (c == 0.0) continue
            val num = formato(abs(c))
            val cuerpo = if (p.isEmpty()) num else "$num·$p"
            if (sb.isEmpty()) sb.append(if (c < 0) "−$cuerpo" else cuerpo)
            else sb.append(if (c < 0) " − " else " + ").append(cuerpo)
        }
        return if (sb.isEmpty()) "0" else sb.toString()
    }

    internal fun superindice(k: Int): String = k.toString().map { "⁰¹²³⁴⁵⁶⁷⁸⁹"[it - '0'] }.joinToString("")

    internal fun subindice(k: Int): String = k.toString().map { "₀₁₂₃₄₅₆₇₈₉"[it - '0'] }.joinToString("")

    // ---------- precisión completa ----------

    /** Un `double` como literal del lenguaje con todos sus dígitos (negativo entre paréntesis para poder multiplicarlo). */
    internal fun literal(v: Double): String = if (v < 0 || (v == 0.0 && 1.0 / v < 0)) "(${textoDouble(v)})" else textoDouble(v)

    /** (x − z) a precisión completa: x − (−2) es x + 2 exactamente en IEEE. */
    internal fun factorCompleto(z: Double): String = when {
        z == 0.0 -> "x"
        z < 0 -> "(x+${-z})"
        else -> "(x-$z)"
    }

    /** La forma de Horner en una variable ya escrita ([factor], p. ej. «((x-2010.0)/20.0)»): c₀+t*(c₁+t*(…*(cₙ))). */
    internal fun anidadaCon(coef: DoubleArray, factor: String): String {
        val n = coef.size
        val sb = StringBuilder()
        for (k in 0 until n - 1) sb.append(literal(coef[k])).append('+').append(factor).append("*(")
        sb.append(literal(coef[n - 1]))
        repeat(n - 1) { sb.append(')') }
        return sb.toString()
    }

    /** La forma anidada de Horner/Newton c₀+(x−z₀)*(c₁+(x−z₁)*(…*(cₙ))). */
    internal fun anidada(coef: DoubleArray, nodos: DoubleArray): String {
        val n = coef.size
        val sb = StringBuilder()
        for (k in 0 until n - 1) sb.append(literal(coef[k])).append('+').append(factorCompleto(nodos[k])).append("*(")
        sb.append(literal(coef[n - 1]))
        repeat(n - 1) { sb.append(')') }
        return sb.toString()
    }

    /**
     * `null` si [texto] no se puede usar como expresión (demasiado larga o anidada para el analizador), o el motivo. Se comprueba con el
     * mismo analizador que la leerá, para no ofrecer una expresión que luego no se pueda guardar.
     */
    internal fun problemaDeExpresion(texto: String): String? {
        // margen para el «nombre(x) = » con el que se guardará como función
        if (texto.length > Parser.MAX_LONGITUD - 64) return "la fórmula no cabe en una expresión de la calculadora (tiene ${texto.length} caracteres y el máximo es ${Parser.MAX_LONGITUD}); con tantos nodos, guarda los datos o usa el spline"
        return when (val p = Parser.parsear(texto)) {
            is Parseo.Ok -> null
            is Parseo.Error -> "la fórmula no cabe en una expresión de la calculadora (${p.error.mensaje}); con tantos nodos, guarda los datos o usa el spline"
        }
    }
}
