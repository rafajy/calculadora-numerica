package es.rafael.calcnumerica.core.linalg

import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.Comprobacion
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Residuo
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * **Factorización QR por reflexiones de Householder** (Golub y Van Loan, *Matrix Computations*, 4.ª ed., alg. 5.1.1; Householder, 1958) de una
 * matriz m×n cualquiera: A = Q·R con Q ortogonal m×m y R triangular superior m×n. Cada reflexión H = I − β·v·vᵀ anula la columna por debajo de
 * la diagonal; v se construye con el signo que evita la cancelación (αₖ = −signo(xₖ)·‖x‖), así que **r_kk puede salir negativo** (como en
 * LAPACK). Es estable hacia atrás: ‖A − Q·R‖ ≈ ε‖A‖ y ‖QᵀQ − I‖ ≈ ε sin importar el condicionamiento de A.
 */
object QR {
    fun factorizar(a: Valor.Matriz, ctx: ContextoCalculo = contextoPorOmision()): Resultado<FactorizacionQR> {
        Entrada.problema(a)?.let { return Resultado.fallo(it) }
        ctx.reservarCeldas(3L * a.filas * a.filas + 2L * a.filas * a.columnas)
        val densa = MatrizDensa.de(a)
        val f = reflexiones(densa.copia(), ctx)
        return cerrar(densa, f.q, f.r, null, null, MetodoId.MATRICES_QR, emptyList())
    }

    internal class QDenso(val q: MatrizDensa, val r: MatrizDensa)

    /** Las reflexiones sobre [a] (se destruye): devuelve Q (m×m) y R (m×n). */
    internal fun reflexiones(a: MatrizDensa, ctx: ContextoCalculo = contextoPorOmision(), pivotear: IntArray? = null): QDenso {
        val m = a.filas
        val n = a.columnas
        val vs = ArrayList<DoubleArray>()
        val betas = ArrayList<Double>()
        val limite = min(if (m > n) n else m - 1, n)
        for (k in 0 until limite.coerceAtLeast(0)) {
            ctx.punto()
            if (pivotear != null) {
                // columna de mayor norma restante: Businger y Golub (1965)
                var mejor = k
                var normaMejor = -1.0
                for (j in k until n) {
                    var s = 0.0
                    for (i in k until m) s += a[i, j] * a[i, j]
                    if (s > normaMejor) { normaMejor = s; mejor = j }
                }
                if (mejor != k) {
                    for (i in 0 until m) { val t = a[i, k]; a[i, k] = a[i, mejor]; a[i, mejor] = t }
                    val t = pivotear[k]; pivotear[k] = pivotear[mejor]; pivotear[mejor] = t
                }
            }
            val x = DoubleArray(m - k) { a[k + it, k] }
            val norma = Normas.norma2(x)
            if (norma == 0.0) {
                vs.add(DoubleArray(m - k)); betas.add(0.0)
                continue
            }
            val alfa = if (x[0] >= 0.0) -norma else norma
            x[0] -= alfa
            var vv = 0.0
            for (c in x) vv += c * c
            val beta = if (vv == 0.0) 0.0 else 2.0 / vv
            for (j in k until n) {
                var s = 0.0
                for (i in k until m) s += x[i - k] * a[i, j]
                s *= beta
                for (i in k until m) a[i, j] -= s * x[i - k]
            }
            a[k, k] = alfa
            for (i in k + 1 until m) a[i, k] = 0.0
            vs.add(x); betas.add(beta)
        }
        // Q = H₀·H₁·…·H_last acumulada hacia atrás sobre la identidad
        val q = MatrizDensa.identidad(m)
        for (k in vs.indices.reversed()) {
            val v = vs[k]
            val beta = betas[k]
            if (beta == 0.0) continue
            for (j in k until m) {
                var s = 0.0
                for (i in k until m) s += v[i - k] * q[i, j]
                s *= beta
                for (i in k until m) q[i, j] -= s * v[i - k]
            }
        }
        return QDenso(q, a)
    }

    internal fun cerrar(a: MatrizDensa, q: MatrizDensa, r: MatrizDensa, perm: IntArray?, rango: Int?, metodo: MetodoId, avisos: List<Aviso>): Resultado<FactorizacionQR> {
        val ap = MatrizDensa(a.filas, a.columnas)
        for (i in 0 until a.filas) for (j in 0 until a.columnas) ap[i, j] = a[i, perm?.get(j) ?: j]
        val qr = MatrizDensa.producto(q, r)
        for (i in qr.datos.indices) qr.datos[i] -= ap.datos[i]
        val residuo = Normas.normaInf(qr)
        val ortogonalidad = MatrizDensa.producto(q.transpuesta(), q)
        for (i in 0 until q.filas) ortogonalidad[i, i] -= 1.0
        val desvio = Normas.normaInf(ortogonalidad)
        val escala = max(Normas.normaInf(a), 1e-300)
        val tolerancia = 100.0 * max(a.filas, a.columnas) * EPS
        val superada = residuo <= tolerancia * escala && desvio <= tolerancia * max(a.filas, 1)
        return Resultado.exito(
            FactorizacionQR(q.aValor(), r.aValor(), perm, rango), CriterioParada.MetodoDirecto, metodo,
            residuo = Residuo(residuo, escala, if (perm == null) "‖A − Q·R‖∞" else "‖A·P − Q·R‖∞"),
            avisos = avisos,
            comprobacion = Comprobacion("‖A − Q·R‖∞/‖A‖∞ y ‖QᵀQ − I‖∞ ≤ 100·n·ε", superada, max(residuo / escala, desvio)),
        )
    }
}

/**
 * **QR con pivoteo de columnas** A·P = Q·R (Businger y Golub, «Linear least squares solutions by Householder transformations», 1965): en cada
 * paso se trae a la diagonal la columna de mayor norma restante, de modo que |r₁₁| ≥ |r₂₂| ≥ … y la diagonal de R REVELA el rango:
 * [FactorizacionQR.rango] es el número de |r_kk| > máx(m, n)·ε·|r₁₁| (el criterio de Higham, *Accuracy and Stability*, §20.1). Para el rango
 * definitivo se usará la SVD (fase 6B): el QR con pivoteo es barato pero no infalible (matriz de Kahan).
 */
object QRPivoteo {
    fun factorizar(a: Valor.Matriz, ctx: ContextoCalculo = contextoPorOmision()): Resultado<FactorizacionQR> {
        Entrada.problema(a)?.let { return Resultado.fallo(it) }
        ctx.reservarCeldas(3L * a.filas * a.filas + 2L * a.filas * a.columnas)
        val densa = MatrizDensa.de(a)
        val perm = IntArray(a.columnas) { it }
        val f = QR.reflexiones(densa.copia(), ctx, perm)
        val k = min(a.filas, a.columnas)
        val umbral = max(a.filas, a.columnas) * EPS * abs(f.r[0, 0])
        var rango = 0
        for (i in 0 until k) if (abs(f.r[i, i]) > umbral) rango++
        val avisos = ArrayList<Aviso>()
        if (rango < k) avisos.add(Aviso(CodigoAviso.MATRIZ_MAL_CONDICIONADA, "Rango numérico $rango de $k: la matriz es deficiente de rango (|rₖₖ| ≤ ${umbral} desde k = ${rango + 1})."))
        return QR.cerrar(densa, f.q, f.r, perm, rango, MetodoId.MATRICES_QR_PIVOTEO, avisos)
    }
}
