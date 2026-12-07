package es.rafael.calcnumerica.core.linalg

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.formato.formatearRaiz
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.Comprobacion
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorEstimado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.OrigenError
import es.rafael.calcnumerica.core.common.Residuo
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** El rango numérico de una matriz, sus valores singulares y la tolerancia con que se contaron. */
class ResultadoRango(val rango: Int, val valoresSingulares: Valor.Vector, val tolerancia: Double) : ConSalidas {
    override fun salidas(): List<Salida> = listOf(Salida("rango", Valor.Escalar(rango.toDouble())), Salida("valores singulares", valoresSingulares), Salida("tolerancia", Valor.Escalar(tolerancia)))
    override fun toString() = "ResultadoRango($rango, tol=$tolerancia)"
}

/**
 * **Rango numérico por la SVD** (SPEC §9): el número de valores singulares σᵢ > tol, con `tol = máx(m, n)·ε·σ₁` por omisión (el criterio de
 * MATLAB y NumPy, Higham §20.1). La tolerancia es RELATIVA a σ₁, así que multiplicar la matriz por 1e-8 o 1e8 no cambia el rango. Se avisa si algún
 * σ cae a menos de un factor 100 de la tolerancia (un rango dudoso: la matriz es casi deficiente y el veredicto depende de un redondeo).
 */
object Rango {
    fun de(a: Valor.Matriz, tolerancia: Double? = null, ctx: ContextoCalculo = contextoPorOmision()): Resultado<ResultadoRango> {
        if (tolerancia != null && (!tolerancia.isFinite() || tolerancia < 0.0)) return Resultado.fallo(ErrorNumerico.ParametroInvalido("tolerancia", "debe ser un número no negativo"))
        val svd = when (val r = SVD.factorizar(a, ctx)) {
            is Resultado.Fallo -> return Resultado.fallo(r.error, avisos = r.avisos, iteraciones = r.iteraciones)
            is Resultado.Exito -> r
        }
        val s = svd.valor.s.aArray()
        val sigma1 = if (s.isNotEmpty()) s[0] else 0.0
        val tol = tolerancia ?: (max(a.filas, a.columnas) * EPS * sigma1)
        val rango = s.count { it > tol }
        val avisos = ArrayList<Aviso>()
        val dudoso = s.filter { it > 0.0 && it <= 100.0 * tol && it > tol / 100.0 }
        if (tolerancia == null && dudoso.isNotEmpty() && sigma1 > 0.0) {
            avisos.add(Aviso(CodigoAviso.PRECISION_LIMITADA, "Rango dudoso: hay valores singulares (${dudoso.joinToString { "%.3g".formatearRaiz(it) }}) a menos de un factor 100 de la tolerancia ${"%.3g".formatearRaiz(tol)}."))
        }
        return Resultado.exito(
            ResultadoRango(rango, svd.valor.s, tol), CriterioParada.MetodoDirecto, MetodoId.MATRICES_RANGO,
            errorEstimado = ErrorEstimado(max(a.filas, a.columnas) * EPS * sigma1, null, OrigenError.COTA_TEORICA),
            iteraciones = svd.iteraciones,
            avisos = avisos,
            comprobacion = svd.comprobacion,
        )
    }
}

/** La pseudoinversa de Moore-Penrose, su rango y la tolerancia usada. */
class ResultadoPseudoinversa(val pinv: Valor.Matriz, val rango: Int, val tolerancia: Double) : ConSalidas {
    override fun salidas(): List<Salida> = listOf(Salida("A⁺", pinv), Salida("rango", Valor.Escalar(rango.toDouble())))
    override fun toString() = "ResultadoPseudoinversa(rango=$rango)"
}

/**
 * **Pseudoinversa de Moore-Penrose** A⁺ = V·Σ⁺·Uᵀ (Penrose, 1955) con Σ⁺ = diag(1/σᵢ) para σᵢ > tol (los σ ≤ tol se tratan como 0): la solución de
 * mínimos cuadrados de norma mínima de A·x = b es x = A⁺·b. La comprobación posterior verifica las CUATRO condiciones de Penrose:
 * A·A⁺·A = A, A⁺·A·A⁺ = A⁺, (A·A⁺)ᵀ = A·A⁺ y (A⁺·A)ᵀ = A⁺·A.
 */
object Pseudoinversa {
    fun de(a: Valor.Matriz, tolerancia: Double? = null, ctx: ContextoCalculo = contextoPorOmision()): Resultado<ResultadoPseudoinversa> {
        if (tolerancia != null && (!tolerancia.isFinite() || tolerancia < 0.0)) return Resultado.fallo(ErrorNumerico.ParametroInvalido("tolerancia", "debe ser un número no negativo"))
        val svd = when (val r = SVD.factorizar(a, ctx)) {
            is Resultado.Fallo -> return Resultado.fallo(r.error, avisos = r.avisos, iteraciones = r.iteraciones)
            is Resultado.Exito -> r.valor
        }
        val m = a.filas
        val n = a.columnas
        val k = svd.k
        val sigma1 = svd.s[0]
        val tol = tolerancia ?: (max(m, n) * EPS * sigma1)
        var rango = 0
        for (i in 0 until k) if (svd.s[i] > tol) rango++
        ctx.reservarCeldas(3L * m * n)
        val p = MatrizDensa(n, m)
        for (l in 0 until rango) {
            val inv = 1.0 / svd.s[l]
            for (i in 0 until n) {
                val vil = svd.v[i, l] * inv
                if (vil != 0.0) for (j in 0 until m) p.datos[i * m + j] += vil * svd.u[j, l]
            }
        }
        val densa = MatrizDensa.de(a)
        val aPlus = p
        val aap = MatrizDensa.producto(densa, aPlus) // m×m
        val apa = MatrizDensa.producto(aPlus, densa) // n×n
        val escalaA = Normas.normaInf(densa)
        val escalaP = Normas.normaInf(aPlus)
        // 1) A·A⁺·A − A   2) A⁺·A·A⁺ − A⁺   3) A·A⁺ − (A·A⁺)ᵀ   4) A⁺·A − (A⁺·A)ᵀ
        val c1 = MatrizDensa.producto(aap, densa).also { for (i in it.datos.indices) it.datos[i] -= densa.datos[i] }
        val c2 = MatrizDensa.producto(apa, aPlus).also { for (i in it.datos.indices) it.datos[i] -= aPlus.datos[i] }
        val c3 = aap.copia().also { val t = aap.transpuesta(); for (i in it.datos.indices) it.datos[i] -= t.datos[i] }
        val c4 = apa.copia().also { val t = apa.transpuesta(); for (i in it.datos.indices) it.datos[i] -= t.datos[i] }
        // (la matriz nula tiene A⁺ nula: las cuatro condiciones se cumplen trivialmente y no hay escala con que normalizar)
        val peor = if (escalaA == 0.0 || escalaP == 0.0) 0.0 else maxOf(
            Normas.normaInf(c1) / (escalaA * escalaA * escalaP), Normas.normaInf(c2) / (escalaP * escalaP * escalaA),
            Normas.normaInf(c3) / (escalaA * escalaP), Normas.normaInf(c4) / (escalaA * escalaP),
        )
        val avisos = ArrayList<Aviso>()
        if (rango < k) avisos.add(Aviso(CodigoAviso.MATRIZ_MAL_CONDICIONADA, "Rango $rango de $k: A⁺ es la solución de mínimos cuadrados de norma mínima (no la inversa)."))
        return Resultado.exito(
            ResultadoPseudoinversa(aPlus.aValor(), rango, tol), CriterioParada.MetodoDirecto, MetodoId.MATRICES_PINV,
            residuo = Residuo(peor, 1.0, "máx de las 4 condiciones de Penrose (normalizadas)"),
            avisos = avisos,
            comprobacion = Comprobacion("Las 4 condiciones de Moore-Penrose ≤ 100·máx(m, n)·ε·κ", peor <= 100.0 * max(m, n) * EPS * max(1.0, min(escalaA * escalaP, 1e8)), peor),
        )
    }
}
