package es.rafael.calcnumerica.core.linalg

import es.rafael.calcnumerica.core.plataforma.toDouble
import java.lang.Math
import es.rafael.calcnumerica.core.formato.formatearRaiz
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.Comprobacion
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorEstimado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.OrigenError
import es.rafael.calcnumerica.core.common.Residuo
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import java.math.BigInteger
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

internal fun contextoPorOmision(): ContextoCalculo = ContextoLimitado(Limites.Predeterminados)

/**
 * **Factorización LU con pivoteo parcial** P·A = L·U (Golub y Van Loan, *Matrix Computations*, 4.ª ed., alg. 3.4.1; Doolittle por columnas): en cada
 * paso se trae a la diagonal el elemento de mayor módulo de la columna, lo que mantiene los multiplicadores en [−1, 1].
 *
 * **Singularidad relativa a la escala**: una matriz se da por singular si algún pivote cumple `|u_kk| ≤ n·ε·max|a_ij|`. Multiplicar A por 1e-8
 * o 1e8 no cambia el veredicto (los umbrales absolutos fallan justo ahí). La factorización se completa igualmente (como LAPACK: un pivote
 * exactamente 0 se salta), y la marca [FactorizacionLU.singular] avisa; `det` da 0 y la inversa es un [ErrorNumerico.MatrizSingular].
 */
object LU {
    fun factorizar(a: Valor.Matriz, ctx: ContextoCalculo = contextoPorOmision()): Resultado<FactorizacionLU> {
        (Entrada.problema(a) ?: Entrada.cuadrada(a))?.let { return Resultado.fallo(it) }
        ctx.reservarCeldas(3L * a.filas * a.columnas)
        val f = factorizarDensa(MatrizDensa.de(a), ctx)
        val avisos = ArrayList<Aviso>()
        if (f.singular) {
            avisos.add(Aviso(CodigoAviso.MATRIZ_MAL_CONDICIONADA, "La matriz es singular o casi (algún pivote es ≤ n·ε·max|aᵢⱼ|): L y U son válidas, pero U no se puede invertir."))
        }
        val residuo = residuoLU(MatrizDensa.de(a), f)
        val escala = max(Normas.normaInf(MatrizDensa.de(a)), 1e-300)
        return Resultado.exito(
            f, CriterioParada.MetodoDirecto, MetodoId.MATRICES_LU,
            residuo = Residuo(residuo, escala, "‖P·A − L·U‖∞"),
            avisos = avisos,
            comprobacion = Comprobacion("‖P·A − L·U‖∞ / ‖A‖∞ ≤ 100·n·ε", residuo <= 100.0 * a.filas * EPS * escala, residuo / escala),
        )
    }

    /** ‖P·A − L·U‖∞ (la comprobación posterior de la factorización). */
    internal fun residuoLU(a: MatrizDensa, f: FactorizacionLU): Double {
        val n = a.filas
        val l = MatrizDensa.de(f.l)
        val u = MatrizDensa.de(f.u)
        val lu = MatrizDensa.producto(l, u)
        val pa = MatrizDensa(n, n)
        for (i in 0 until n) for (j in 0 until n) pa[i, j] = a[f.permutacion[i], j]
        for (i in 0 until n * n) lu.datos[i] -= pa.datos[i]
        return Normas.normaInf(lu)
    }

    internal fun factorizarDensa(a: MatrizDensa, ctx: ContextoCalculo): FactorizacionLU {
        val n = a.filas
        val m = a.copia()
        val perm = IntArray(n) { it }
        var signo = 1
        val escala = m.maxAbs()
        val umbral = n * EPS * escala
        var menorPivote = Double.POSITIVE_INFINITY
        for (k in 0 until n) {
            ctx.punto()
            var p = k
            var mayor = abs(m[k, k])
            for (i in k + 1 until n) if (abs(m[i, k]) > mayor) { mayor = abs(m[i, k]); p = i }
            if (p != k) {
                for (j in 0 until n) { val t = m[k, j]; m[k, j] = m[p, j]; m[p, j] = t }
                val t = perm[k]; perm[k] = perm[p]; perm[p] = t
                signo = -signo
            }
            val pivote = m[k, k]
            menorPivote = min(menorPivote, abs(pivote))
            if (pivote == 0.0) continue
            for (i in k + 1 until n) {
                val mult = m[i, k] / pivote
                m[i, k] = mult
                if (mult != 0.0) for (j in k + 1 until n) m[i, j] -= mult * m[k, j]
            }
        }
        val l = MatrizDensa(n, n)
        val u = MatrizDensa(n, n)
        for (i in 0 until n) for (j in 0 until n) {
            if (j < i) l[i, j] = m[i, j] else u[i, j] = m[i, j]
            if (i == j) l[i, i] = 1.0
        }
        val singular = escala == 0.0 || menorPivote <= umbral
        return FactorizacionLU(l.aValor(), u.aValor(), perm, signo, singular, m)
    }

    /** Resuelve A·x = b con la factorización (sustitución hacia delante y hacia atrás). La matriz no debe ser singular. */
    fun resolver(f: FactorizacionLU, b: DoubleArray): DoubleArray {
        val n = f.n
        require(b.size == n) { "b tiene ${b.size} elementos y A es $n×$n" }
        val m = f.compacta
        val x = DoubleArray(n) { b[f.permutacion[it]] }
        for (i in 0 until n) {
            var s = x[i]
            for (j in 0 until i) s -= m[i, j] * x[j]
            x[i] = s
        }
        for (i in n - 1 downTo 0) {
            var s = x[i]
            for (j in i + 1 until n) s -= m[i, j] * x[j]
            x[i] = s / m[i, i]
        }
        return x
    }

    // ---------- determinante ----------

    /**
     * **Determinante.** Si todos los elementos son enteros (|a| ≤ 2⁵³) y n ≤ 40 se calcula EXACTO con el algoritmo de Bareiss («Sylvester's identity
     * and multistep integer-preserving Gaussian elimination», 1968) en aritmética de `BigInteger`: `det([[1,2],[3,4]])` es −2, no −2,0000000000000004.
     * Si no, por LU con pivoteo parcial (producto de la diagonal de U por el signo de la permutación), con aviso cuando la matriz es casi singular.
     * Siempre se contrasta con el otro camino.
     */
    fun determinante(a: Valor.Matriz, ctx: ContextoCalculo = contextoPorOmision()): Resultado<Determinante> {
        (Entrada.problema(a) ?: Entrada.cuadrada(a))?.let { return Resultado.fallo(it) }
        ctx.reservarCeldas(3L * a.filas * a.columnas)
        val densa = MatrizDensa.de(a)
        val lu = factorizarDensa(densa, ctx)
        val porLU = productoDiagonal(lu)
        val entero = if (a.filas <= MAX_BAREISS) determinanteEntero(densa, ctx) else null
        val avisos = ArrayList<Aviso>()
        val valor: Double
        val exacto: Boolean
        val discrepancia: Double
        if (entero != null) {
            valor = entero.toDouble()
            exacto = true
            discrepancia = if (porLU.isFinite()) abs(valor - porLU) / max(max(abs(valor), abs(porLU)), 1e-300) else 0.0
            if (!valor.isFinite()) {
                return Resultado.fallo(ErrorNumerico.ResultadoNoFinito("el determinante desborda (|det| ≈ 10^${entero.abs().toString().length - 1})"))
            }
        } else {
            exacto = false
            valor = porLU
            discrepancia = 0.0
            if (!valor.isFinite()) return Resultado.fallo(ErrorNumerico.ResultadoNoFinito("el determinante desborda o no es representable"))
            if (lu.singular) avisos.add(Aviso(CodigoAviso.MATRIZ_MAL_CONDICIONADA, "La matriz es singular o casi: el determinante no es fiable (un pivote es ≤ n·ε·max|aᵢⱼ|)."))
        }
        // contraste: el determinante por QR (|det| = Π|r_kk|), independiente de la eliminación gaussiana
        val porQR = productoDiagonalQR(densa)
        val tol = 1e-8
        val referencia = abs(valor)
        val dif = abs(abs(valor) - porQR) / max(max(referencia, porQR), 1e-300)
        // un determinante 0 (o ≈ 0) se contrasta con la cota de Hadamard: |det| ≤ (√n·max|aᵢⱼ|)ⁿ
        val cotaHadamard = Math.pow(Math.sqrt(a.filas.toDouble()) * densa.maxAbs(), a.filas.toDouble())
        val superada = dif <= tol || (referencia <= 1e-8 * cotaHadamard && porQR <= 1e-8 * cotaHadamard)
        return Resultado.exito(
            Determinante(valor, exacto), CriterioParada.MetodoDirecto, MetodoId.MATRICES_DET,
            errorEstimado = if (exacto) null else ErrorEstimado(null, a.filas * EPS * (1.0 + (if (lu.singular) 1e8 else 1.0)), OrigenError.COTA_TEORICA),
            avisos = avisos,
            comprobacion = Comprobacion("|det| = Π|rₖₖ| de la factorización QR (+ ${if (exacto) "contraste con LU" else "Bareiss no aplicable"})", superada && max(dif, discrepancia) <= 1e-6, max(dif, discrepancia)),
        )
    }

    private const val MAX_BAREISS = 40

    private fun productoDiagonal(f: FactorizacionLU): Double {
        // producto con reescalado de la mantisa: no desborda a medias (1e200·1e200·1e-300…)
        var mantisa = f.signo.toDouble()
        var exponente = 0
        for (i in 0 until f.n) {
            mantisa *= f.compacta[i, i]
            if (mantisa == 0.0) return 0.0
            val e = Math.getExponent(mantisa)
            mantisa = Math.scalb(mantisa, -e)
            exponente += e
        }
        return Math.scalb(mantisa, exponente.coerceIn(-2200, 2200))
    }

    private fun productoDiagonalQR(a: MatrizDensa): Double {
        val r = QR.reflexiones(a.copia()).r
        var mantisa = 1.0
        var exponente = 0
        for (i in 0 until a.filas) {
            mantisa *= abs(r[i, i])
            if (mantisa == 0.0) return 0.0
            val e = Math.getExponent(mantisa)
            mantisa = Math.scalb(mantisa, -e)
            exponente += e
        }
        return Math.scalb(mantisa, exponente.coerceIn(-2200, 2200))
    }

    /** El determinante exacto si todos los elementos son enteros (|a| ≤ 2⁵³), o `null`. Algoritmo de Bareiss. */
    internal fun determinanteEntero(a: MatrizDensa, ctx: ContextoCalculo): BigInteger? {
        val n = a.filas
        val m = Array(n) { i ->
            Array(n) { j ->
                val v = a[i, j]
                if (v != Math.rint(v) || abs(v) > 9.007199254740992E15) return null
                BigInteger.valueOf(v.toLong())
            }
        }
        var anterior = BigInteger.ONE
        var signo = 1
        for (k in 0 until n - 1) {
            ctx.punto()
            if (m[k][k].signum() == 0) {
                val p = (k + 1 until n).firstOrNull { m[it][k].signum() != 0 } ?: return BigInteger.ZERO
                val t = m[k]; m[k] = m[p]; m[p] = t
                signo = -signo
            }
            for (i in k + 1 until n) for (j in k + 1 until n) {
                m[i][j] = (m[i][j] * m[k][k] - m[i][k] * m[k][j]) / anterior
            }
            anterior = m[k][k]
        }
        return if (signo > 0) m[n - 1][n - 1] else m[n - 1][n - 1].negate()
    }

    // ---------- inversa ----------

    /**
     * **Inversa** resolviendo A·X = I columna a columna con la factorización LU. Una matriz singular (pivote ≤ n·ε·max|aᵢⱼ|) es un
     * [ErrorNumerico.MatrizSingular], no una inversa de basura. Con κ₁ > 1e12 avisa de que se pierden más de 12 cifras.
     */
    fun inversa(a: Valor.Matriz, ctx: ContextoCalculo = contextoPorOmision()): Resultado<Inversa> {
        (Entrada.problema(a) ?: Entrada.cuadrada(a))?.let { return Resultado.fallo(it) }
        val n = a.filas
        ctx.reservarCeldas(5L * n * n)
        val densa = MatrizDensa.de(a)
        val f = factorizarDensa(densa, ctx)
        if (f.singular) {
            return Resultado.fallo(
                ErrorNumerico.MatrizSingular("la matriz es singular o casi singular (un pivote de la factorización LU es ≤ n·ε·max|aᵢⱼ| = ${n * EPS * densa.maxAbs()}); no tiene inversa"),
            )
        }
        val inv = MatrizDensa(n, n)
        for (j in 0 until n) {
            ctx.punto()
            val e = DoubleArray(n)
            e[j] = 1.0
            val x = resolver(f, e)
            for (i in 0 until n) inv[i, j] = x[i]
        }
        if (!inv.datos.all { it.isFinite() }) return Resultado.fallo(ErrorNumerico.MatrizSingular("la inversa no es finita: la matriz es singular o casi"))
        val cond = Normas.norma1(densa) * Normas.norma1(inv)
        val avisos = ArrayList<Aviso>()
        if (cond > 1e12) avisos.add(Aviso(CodigoAviso.MATRIZ_MAL_CONDICIONADA, "κ₁(A) ≈ ${"%.3g".formatearRaiz(cond)}: la matriz está mal condicionada y la inversa pierde ≈ ${Math.log10(cond).toInt()} cifras."))
        // comprobación: ‖A·A⁻¹ − I‖∞
        val prod = MatrizDensa.producto(densa, inv)
        for (i in 0 until n) prod[i, i] -= 1.0
        val residuo = Normas.normaInf(prod)
        return Resultado.exito(
            Inversa(inv.aValor(), cond), CriterioParada.MetodoDirecto, MetodoId.MATRICES_INV,
            errorEstimado = ErrorEstimado(null, n * EPS * cond, OrigenError.COTA_TEORICA),
            residuo = Residuo(residuo, 1.0, "‖A·A⁻¹ − I‖∞"),
            avisos = avisos,
            comprobacion = Comprobacion("‖A·A⁻¹ − I‖∞ ≤ 100·n·ε·κ₁", residuo <= 100.0 * n * EPS * max(cond, 1.0), residuo),
        )
    }
}
