package es.rafael.calcnumerica.core.linalg

import es.rafael.calcnumerica.core.formato.formatearRaiz
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.Comprobacion
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Residuo
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/** La tolerancia relativa de simetría: |aᵢⱼ − aⱼᵢ| ≤ 1e-10·max|aᵢⱼ| (las matrices tecleadas son simétricas exactas; las calculadas, hasta el redondeo). */
internal const val TOL_SIMETRIA = 1e-10

/**
 * **Cholesky** A = L·Lᵀ de una matriz simétrica definida positiva (Golub y Van Loan, alg. 4.2.1; André-Louis Cholesky, c. 1910): ≈ n³/3
 * operaciones (la mitad que LU), sin pivoteo y estable. Una matriz que no es simétrica o no es DEFINIDA positiva (un pivote
 * `d = a_jj − Σ l_jk² ≤ n·ε·a_jj`) es un [ErrorNumerico.NoSPD] con el motivo, no un resultado de basura; incluido el caso semidefinido singular
 * (`[[1,1],[1,1]]`). Es, además, la prueba estándar de que una matriz es SPD.
 */
object Cholesky {
    fun factorizar(a: Valor.Matriz, ctx: ContextoCalculo = contextoPorOmision()): Resultado<FactorizacionCholesky> {
        (Entrada.problema(a) ?: Entrada.cuadrada(a))?.let { return Resultado.fallo(it) }
        val n = a.filas
        ctx.reservarCeldas(3L * n * n)
        val m = MatrizDensa.de(a)
        if (!m.esSimetrica(TOL_SIMETRIA)) return Resultado.fallo(ErrorNumerico.NoSPD("la matriz no es simétrica (aᵢⱼ ≠ aⱼᵢ): Cholesky necesita A = Aᵀ"))
        val l = MatrizDensa(n, n)
        for (j in 0 until n) {
            ctx.punto()
            var d = m[j, j]
            for (k in 0 until j) d -= l[j, k] * l[j, k]
            if (!(d > n * EPS * abs(m[j, j]))) {
                return Resultado.fallo(ErrorNumerico.NoSPD("no es definida positiva: el pivote ${j + 1} de Cholesky es ${"%.3g".formatearRaiz(d)} (≤ 0 o casi)"))
            }
            val ljj = sqrt(d)
            l[j, j] = ljj
            for (i in j + 1 until n) {
                var s = m[i, j]
                for (k in 0 until j) s -= l[i, k] * l[j, k]
                l[i, j] = s / ljj
            }
        }
        val llt = MatrizDensa.producto(l, l.transpuesta())
        for (i in llt.datos.indices) llt.datos[i] -= m.datos[i]
        val residuo = Normas.normaInf(llt)
        val escala = max(Normas.normaInf(m), 1e-300)
        return Resultado.exito(
            FactorizacionCholesky(l.aValor()), CriterioParada.MetodoDirecto, MetodoId.MATRICES_CHOLESKY,
            residuo = Residuo(residuo, escala, "‖A − L·Lᵀ‖∞"),
            comprobacion = Comprobacion("‖A − L·Lᵀ‖∞/‖A‖∞ ≤ 100·n·ε", residuo <= 100.0 * n * EPS * escala, residuo / escala),
        )
    }
}

/**
 * **LDLᵀ** A = L·D·Lᵀ de una matriz simétrica, L triangular inferior de diagonal 1 y D diagonal (Golub y Van Loan, alg. 4.1.2). Es Cholesky sin
 * raíces cuadradas, y admite D con elementos negativos (matrices simétricas INDEFINIDAS). **No pivotea**: si un pivote d_j es ≈ 0 (≤ n·ε·max|aᵢⱼ|)
 * aunque la matriz sea no singular (`[[0,1],[1,0]]`) el método se rompe ([ErrorNumerico.RupturaMetodo]) y avisa, en vez de dar números enormes; y para
 * indefinidas puede ser inestable (los pivotes pueden crecer sin límite). Con pivoteo diagonal por bloques (Bunch-Kaufman) sería robusto: no está en
 * SPEC. Si D tiene elementos negativos se avisa de que la matriz es indefinida.
 */
object LDLt {
    fun factorizar(a: Valor.Matriz, ctx: ContextoCalculo = contextoPorOmision()): Resultado<FactorizacionLDLt> {
        (Entrada.problema(a) ?: Entrada.cuadrada(a))?.let { return Resultado.fallo(it) }
        val n = a.filas
        ctx.reservarCeldas(3L * n * n)
        val m = MatrizDensa.de(a)
        if (!m.esSimetrica(TOL_SIMETRIA)) return Resultado.fallo(ErrorNumerico.ProblemaIncompatible("la matriz no es simétrica (aᵢⱼ ≠ aⱼᵢ): LDLᵀ necesita A = Aᵀ"))
        val escala = m.maxAbs()
        val l = MatrizDensa.identidad(n)
        val d = DoubleArray(n)
        for (j in 0 until n) {
            ctx.punto()
            var dj = m[j, j]
            for (k in 0 until j) dj -= l[j, k] * l[j, k] * d[k]
            if (abs(dj) <= n * EPS * escala) {
                return Resultado.fallo(ErrorNumerico.RupturaMetodo("el pivote ${j + 1} de LDLᵀ es ≈ 0 (${"%.3g".formatearRaiz(dj)}): sin pivoteo el método se rompe (la matriz puede ser singular, o no singular pero necesitar pivoteo)"))
            }
            d[j] = dj
            for (i in j + 1 until n) {
                var s = m[i, j]
                for (k in 0 until j) s -= l[i, k] * l[j, k] * d[k]
                l[i, j] = s / dj
            }
        }
        val avisos = ArrayList<Aviso>()
        if (d.any { it < 0.0 }) avisos.add(Aviso(CodigoAviso.GENERAL, "D tiene ${d.count { it < 0.0 }} elementos negativos: la matriz es indefinida (no admite Cholesky)."))
        avisos.add(Aviso(CodigoAviso.GENERAL, "LDLᵀ sin pivoteo: es estable para definidas (positivas o negativas) y puede no serlo para indefinidas."))
        val ld = MatrizDensa(n, n)
        for (i in 0 until n) for (j in 0 until n) ld[i, j] = l[i, j] * d[j]
        val ldlt = MatrizDensa.producto(ld, l.transpuesta())
        for (i in ldlt.datos.indices) ldlt.datos[i] -= m.datos[i]
        val residuo = Normas.normaInf(ldlt)
        val esc = max(Normas.normaInf(m), 1e-300)
        return Resultado.exito(
            FactorizacionLDLt(l.aValor(), Valor.Vector(d)), CriterioParada.MetodoDirecto, MetodoId.MATRICES_LDLT,
            residuo = Residuo(residuo, esc, "‖A − L·D·Lᵀ‖∞"),
            avisos = avisos,
            comprobacion = Comprobacion("‖A − L·D·Lᵀ‖∞/‖A‖∞ ≤ 1000·n·ε", residuo <= 1000.0 * n * EPS * esc, residuo / esc),
        )
    }
}
