package es.rafael.calcnumerica.core.linalg

import es.rafael.calcnumerica.core.formato.formatearRaiz
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.Comprobacion
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Residuo
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor
import kotlin.math.abs
import kotlin.math.max

/** La solución de un sistema tridiagonal. */
class SolucionTridiagonal(val x: Valor.Vector) : ConSalidas {
    override fun salidas(): List<Salida> = listOf(Salida("x", x))
    override fun toString() = "SolucionTridiagonal(n=${x.tamano})"
}

/**
 * **Algoritmo de Thomas** (Llewellyn Thomas, 1949; en Press et al., *Numerical Recipes*, §2.4) para A·x = d con A tridiagonal: eliminación gaussiana
 * SIN pivoteo que explota la estructura, O(n) operaciones y memoria lineal (solo se guardan las tres diagonales). Es estable cuando A es
 * diagonalmente dominante o simétrica definida positiva (el Laplaciano 1D, el spline cúbico, las diferencias finitas de los problemas de contorno);
 * si no, puede perder precisión: la comprobación posterior (el residuo verdadero ‖A·x − d‖∞) lo dice. Un pivote ≈ 0 relativo a la escala es
 * [ErrorNumerico.MatrizSingular].
 *
 * @param inferior subdiagonal (n − 1 elementos), @param diagonal (n), @param superior (n − 1).
 */
object Thomas {
    fun resolver(inferior: DoubleArray, diagonal: DoubleArray, superior: DoubleArray, d: DoubleArray, ctx: ContextoCalculo = contextoPorOmision()): Resultado<SolucionTridiagonal> {
        val n = diagonal.size
        if (n < 1) return Resultado.fallo(ErrorNumerico.ParametroInvalido("sistema", "hace falta al menos una ecuación"))
        if (inferior.size != n - 1 || superior.size != n - 1 || d.size != n) {
            return Resultado.fallo(ErrorNumerico.ParametroInvalido("diagonales", "con n = $n: subdiagonal y superdiagonal de ${n - 1} elementos y término independiente de $n"))
        }
        if (!(inferior.all { it.isFinite() } && diagonal.all { it.isFinite() } && superior.all { it.isFinite() } && d.all { it.isFinite() })) {
            return Resultado.fallo(ErrorNumerico.ParametroInvalido("sistema", "contiene NaN o infinitos"))
        }
        ctx.reservarCeldas(3L * n)
        var escala = 0.0
        for (v in diagonal) escala = max(escala, abs(v))
        for (v in inferior) escala = max(escala, abs(v))
        for (v in superior) escala = max(escala, abs(v))
        val umbral = n * EPS * escala
        val cp = DoubleArray(n) // c' de la eliminación
        val dp = DoubleArray(n) // d'
        var dominante = true
        for (i in 0 until n) {
            val fuera = (if (i > 0) abs(inferior[i - 1]) else 0.0) + (if (i < n - 1) abs(superior[i]) else 0.0)
            if (abs(diagonal[i]) < fuera) dominante = false
        }
        for (i in 0 until n) {
            if (i % 1024 == 0) ctx.punto()
            val a = if (i > 0) inferior[i - 1] else 0.0
            val pivote = diagonal[i] - (if (i > 0) a * cp[i - 1] else 0.0)
            if (abs(pivote) <= umbral || escala == 0.0) {
                return Resultado.fallo(ErrorNumerico.MatrizSingular("el pivote ${i + 1} del algoritmo de Thomas es ≈ 0 (${"%.3g".formatearRaiz(pivote)}): sistema singular, o necesita pivoteo (usa LU)"))
            }
            cp[i] = if (i < n - 1) superior[i] / pivote else 0.0
            dp[i] = (d[i] - (if (i > 0) a * dp[i - 1] else 0.0)) / pivote
        }
        val x = DoubleArray(n)
        x[n - 1] = dp[n - 1]
        for (i in n - 2 downTo 0) x[i] = dp[i] - cp[i] * x[i + 1]
        if (!x.all { it.isFinite() }) return Resultado.fallo(ErrorNumerico.ResultadoNoFinito("la solución del sistema tridiagonal no es finita"))
        // residuo verdadero ‖A·x − d‖∞
        var residuo = 0.0
        var normaD = 0.0
        for (i in 0 until n) {
            var s = diagonal[i] * x[i]
            if (i > 0) s += inferior[i - 1] * x[i - 1]
            if (i < n - 1) s += superior[i] * x[i + 1]
            residuo = max(residuo, abs(s - d[i]))
            normaD = max(normaD, abs(d[i]))
        }
        val avisos = ArrayList<Aviso>()
        if (!dominante) avisos.add(Aviso(CodigoAviso.GENERAL, "La matriz no es diagonalmente dominante: Thomas (sin pivoteo) puede perder precisión; el residuo lo comprueba."))
        val escalaResiduo = max(escala * (x.maxOfOrNull { abs(it) } ?: 0.0) + normaD, 1e-300)
        val superada = residuo <= 1e3 * n * EPS * escalaResiduo
        return Resultado.exito(
            SolucionTridiagonal(Valor.Vector(x)), CriterioParada.MetodoDirecto, MetodoId.MATRICES_THOMAS,
            residuo = Residuo(residuo, escalaResiduo, "‖A·x − d‖∞"),
            avisos = avisos,
            comprobacion = Comprobacion("Residuo verdadero ‖A·x − d‖∞ ≤ 1000·n·ε·(‖A‖‖x‖ + ‖d‖)", superada, residuo / escalaResiduo),
        )
    }
}
