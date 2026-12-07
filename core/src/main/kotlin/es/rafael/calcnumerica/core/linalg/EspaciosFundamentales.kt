package es.rafael.calcnumerica.core.linalg

import es.rafael.calcnumerica.core.plataforma.toDouble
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
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Los cuatro subespacios fundamentales de una matriz A de m×n y rango r (Strang, *Linear Algebra and Its Applications*), con bases ORTONORMALES (columnas):
 * Col(A) ⊂ ℝᵐ (r columnas), Nul(Aᵀ) ⊂ ℝᵐ (m − r), Fil(A) = Col(Aᵀ) ⊂ ℝⁿ (r) y Nul(A) ⊂ ℝⁿ (n − r). Un subespacio de dimensión 0 es `null`.
 */
class ResultadoEspacios internal constructor(
    val m: Int,
    val n: Int,
    val rango: Int,
    val columna: Valor.Matriz?,
    val nuloIzquierdo: Valor.Matriz?,
    val fila: Valor.Matriz?,
    val nulo: Valor.Matriz?,
) : ConSalidas {
    override fun salidas(): List<Salida> = buildList {
        add(Salida("rango", Valor.Escalar(rango.toDouble())))
        columna?.let { add(Salida("Col(A)", it)) }
        nuloIzquierdo?.let { add(Salida("Nul(Aᵀ)", it)) }
        fila?.let { add(Salida("Fil(A)", it)) }
        nulo?.let { add(Salida("Nul(A)", it)) }
    }

    override fun toString() = "ResultadoEspacios(${m}×$n, rango $rango)"
}

/**
 * **Espacios fundamentales por la SVD** A = U·Σ·Vᵀ con rango r (el número de σᵢ > máx(m, n)·ε·σ₁): Col(A) = las r primeras columnas de U, Nul(Aᵀ) = las
 * m − r restantes, Fil(A) = las r primeras de V y Nul(A) = las n − r restantes. Como la SVD «delgada» solo trae mín(m, n) columnas, U y V se amplían
 * hasta bases ortonormales completas. La dimensión cuadra siempre (dim Col + dim Nul(Aᵀ) = m; dim Fil + dim Nul(A) = n; rango-nulidad).
 * Comprobación: A·Nul(A) = 0, Aᵀ·Nul(Aᵀ) = 0 y la ortonormalidad de las bases.
 */
object EspaciosFundamentales {
    fun de(a: Valor.Matriz, ctx: ContextoCalculo = contextoPorOmision()): Resultado<ResultadoEspacios> {
        val svd = when (val r = SVD.factorizar(a, ctx)) {
            is Resultado.Fallo -> return Resultado.fallo(r.error, avisos = r.avisos)
            is Resultado.Exito -> r.valor
        }
        val m = a.filas
        val n = a.columnas
        val sigma1 = svd.s[0]
        val tol = max(m, n) * EPS * sigma1
        var r = 0
        for (i in 0 until svd.k) if (svd.s[i] > tol) r++
        val u = SVD.ampliarABase(svd.u)
        val v = SVD.ampliarABase(svd.v)
        fun cols(x: MatrizDensa, desde: Int, hasta: Int): Valor.Matriz? {
            val c = hasta - desde
            if (c <= 0) return null
            return Valor.Matriz(x.filas, c, DoubleArray(x.filas * c) { x[it / c, desde + it % c] })
        }
        val col = cols(u, 0, r)
        val nuloIzq = cols(u, r, m)
        val fila = cols(v, 0, r)
        val nulo = cols(v, r, n)
        val densa = MatrizDensa.de(a)
        val escala = max(Normas.normaInf(densa), 1e-300)
        var peor = 0.0
        nulo?.let { peor = max(peor, Normas.normaInf(MatrizDensa.producto(densa, MatrizDensa.de(it)))) }
        nuloIzq?.let { peor = max(peor, Normas.normaInf(MatrizDensa.producto(densa.transpuesta(), MatrizDensa.de(it)))) }
        var ort = 0.0
        for (b in listOfNotNull(col, nuloIzq, fila, nulo)) {
            val d = MatrizDensa.de(b)
            val g = MatrizDensa.producto(d.transpuesta(), d)
            for (i in 0 until g.filas) g[i, i] -= 1.0
            ort = max(ort, Normas.normaInf(g))
        }
        val tolerancia = 100.0 * max(m, n) * EPS
        val avisos = ArrayList<Aviso>()
        avisos.add(Aviso(CodigoAviso.GENERAL, "Rango r = $r (σᵢ > ${"%.3g".formatearRaiz(tol)}): dim Col(A) = $r, dim Nul(Aᵀ) = ${m - r}, dim Fil(A) = $r, dim Nul(A) = ${n - r}."))
        return Resultado.exito(
            ResultadoEspacios(m, n, r, col, nuloIzq, fila, nulo), CriterioParada.MetodoDirecto, MetodoId.MATRICES_ESPACIOS,
            iteraciones = svd.barridos,
            residuo = Residuo(peor, escala, "máx(‖A·Nul(A)‖∞, ‖Aᵀ·Nul(Aᵀ)‖∞)"),
            avisos = avisos,
            comprobacion = Comprobacion("A·Nul(A) = 0, Aᵀ·Nul(Aᵀ) = 0 y bases ortonormales (≤ 100·máx(m, n)·ε)", peor <= tolerancia * escala && ort <= tolerancia, max(peor / escala, ort)),
        )
    }
}

/** La proyección ortogonal sobre Col(A): la matriz [p], la proyección Pb y el residuo b − Pb (⟂ Col(A)). */
class ProyeccionOrtogonal internal constructor(val p: Valor.Matriz, val proyeccion: Valor.Vector, val residuo: Valor.Vector, val rango: Int) : ConSalidas {
    override fun salidas(): List<Salida> = listOf(Salida("P", p), Salida("Pb", proyeccion), Salida("b − Pb", residuo), Salida("rango", Valor.Escalar(rango.toDouble())))
    override fun toString() = "ProyeccionOrtogonal(rango $rango)"
}

/**
 * **Proyección ortogonal de b sobre Col(A)**: P = U_r·U_rᵀ (con U_r las r primeras columnas de la SVD de A), Pb es el punto de Col(A) más cercano a b
 * y b − Pb ⟂ Col(A). P es simétrica e idempotente (P² = P) y P·A = A. Comprobación: Aᵀ(b − Pb) = 0 (las ecuaciones normales), P² = P y Pᵀ = P.
 */
object Proyeccion {
    fun de(a: Valor.Matriz, b: DoubleArray, ctx: ContextoCalculo = contextoPorOmision()): Resultado<ProyeccionOrtogonal> {
        if (b.size != a.filas) return Resultado.fallo(ErrorNumerico.ProblemaIncompatible("b tiene ${b.size} elementos y A tiene ${a.filas} filas"))
        if (b.any { !it.isFinite() }) return Resultado.fallo(ErrorNumerico.ParametroInvalido("b", "contiene NaN o infinitos"))
        val svd = when (val r = SVD.factorizar(a, ctx)) {
            is Resultado.Fallo -> return Resultado.fallo(r.error, avisos = r.avisos)
            is Resultado.Exito -> r.valor
        }
        val m = a.filas
        val tol = max(m, a.columnas) * EPS * svd.s[0]
        var r = 0
        for (i in 0 until svd.k) if (svd.s[i] > tol) r++
        ctx.reservarCeldas(3L * m * m)
        val p = MatrizDensa(m, m)
        for (l in 0 until r) for (i in 0 until m) {
            val uil = svd.u[i, l]
            if (uil != 0.0) for (j in 0 until m) p.datos[i * m + j] += uil * svd.u[j, l]
        }
        val pb = DoubleArray(m) { i -> (0 until m).sumOf { j -> p[i, j] * b[j] } }
        val res = DoubleArray(m) { b[it] - pb[it] }
        val densa = MatrizDensa.de(a)
        // Aᵀ(b − Pb) = 0; P² = P; Pᵀ = P
        val normal = DoubleArray(a.columnas) { j -> (0 until m).sumOf { i -> densa[i, j] * res[i] } }
        val p2 = MatrizDensa.producto(p, p)
        for (i in p2.datos.indices) p2.datos[i] -= p.datos[i]
        val simetria = MatrizDensa(m, m).also { val t = p.transpuesta(); for (i in it.datos.indices) it.datos[i] = p.datos[i] - t.datos[i] }
        val escalaA = max(Normas.normaInf(densa), 1e-300)
        val escalaB = max(Normas.normaInf(b), 1e-300)
        val dNormal = Normas.normaInf(normal) / (escalaA * escalaB)
        val dIdem = Normas.normaInf(p2)
        val dSim = Normas.normaInf(simetria)
        val peor = maxOf(dNormal, dIdem, dSim)
        return Resultado.exito(
            ProyeccionOrtogonal(p.aValor(), Valor.Vector(pb), Valor.Vector(res), r), CriterioParada.MetodoDirecto, MetodoId.MATRICES_PROYECCION,
            iteraciones = svd.barridos,
            residuo = Residuo(Normas.norma2(res), Normas.norma2(b).coerceAtLeast(1e-300), "‖b − Pb‖₂ (la distancia de b a Col(A))"),
            comprobacion = Comprobacion("Aᵀ(b − Pb) = 0, P² = P y Pᵀ = P (≤ 100·m·ε)", peor <= 100.0 * m * EPS, peor),
        )
    }
}

/** La solución de mínimos cuadrados de NORMA MÍNIMA x = A⁺·b, el residuo ‖A·x − b‖₂, ‖x‖₂ y el rango. */
class SolucionMinimosCuadrados internal constructor(val x: Valor.Vector, val residuo: Double, val normaX: Double, val rango: Int, val residuoVector: Valor.Vector) : ConSalidas {
    override fun salidas(): List<Salida> = listOf(Salida("x", x), Salida("‖A·x − b‖₂", Valor.Escalar(residuo)), Salida("‖x‖₂", Valor.Escalar(normaX)), Salida("rango", Valor.Escalar(rango.toDouble())))
    override fun toString() = "SolucionMinimosCuadrados(rango $rango, residuo $residuo)"
}

/**
 * **Mínimos cuadrados de norma mínima** (SPEC §9): de todos los x que minimizan ‖A·x − b‖₂ (un subespacio afín de dimensión n − r si A es deficiente de
 * rango), el de MENOR ‖x‖₂ es x = A⁺·b = V·Σ⁺·Uᵀ·b (Golub y Van Loan, §5.5). Se comprueban las ecuaciones normales Aᵀ(A·x − b) = 0 y que x esté en Fil(A)
 * (⟂ Nul(A)), que es lo que lo hace de norma mínima. Si ‖A·x − b‖ ≈ 0 el sistema es compatible.
 */
object MinimaNorma {
    fun de(a: Valor.Matriz, b: DoubleArray, ctx: ContextoCalculo = contextoPorOmision()): Resultado<SolucionMinimosCuadrados> {
        if (b.size != a.filas) return Resultado.fallo(ErrorNumerico.ProblemaIncompatible("b tiene ${b.size} elementos y A tiene ${a.filas} filas"))
        if (b.any { !it.isFinite() }) return Resultado.fallo(ErrorNumerico.ParametroInvalido("b", "contiene NaN o infinitos"))
        val svd = when (val r = SVD.factorizar(a, ctx)) {
            is Resultado.Fallo -> return Resultado.fallo(r.error, avisos = r.avisos)
            is Resultado.Exito -> r.valor
        }
        val m = a.filas
        val n = a.columnas
        val tol = max(m, n) * EPS * svd.s[0]
        var r = 0
        for (i in 0 until svd.k) if (svd.s[i] > tol) r++
        val x = DoubleArray(n)
        for (l in 0 until r) {
            var utb = 0.0
            for (i in 0 until m) utb += svd.u[i, l] * b[i]
            val c = utb / svd.s[l]
            for (j in 0 until n) x[j] += c * svd.v[j, l]
        }
        val densa = MatrizDensa.de(a)
        val res = DoubleArray(m) { i -> (0 until n).sumOf { j -> densa[i, j] * x[j] } - b[i] }
        val normal = DoubleArray(n) { j -> (0 until m).sumOf { i -> densa[i, j] * res[i] } }
        // x ∈ Fil(A): x − V_r·V_rᵀ·x = 0
        val enFila = x.copyOf()
        for (l in 0 until r) {
            var d = 0.0
            for (j in 0 until n) d += svd.v[j, l] * x[j]
            for (j in 0 until n) enFila[j] -= d * svd.v[j, l]
        }
        val escalaA = max(Normas.normaInf(densa), 1e-300)
        val escalaB = max(Normas.normaInf(b), 1e-300)
        val dNormal = Normas.normaInf(normal) / (escalaA * max(escalaA * Normas.normaInf(x), escalaB))
        val dFila = Normas.norma2(enFila) / max(Normas.norma2(x), 1e-300)
        val peor = max(dNormal, dFila)
        val avisos = ArrayList<Aviso>()
        val residuo = Normas.norma2(res)
        if (residuo <= 100.0 * m * EPS * max(Normas.norma2(b), 1e-300)) {
            avisos.add(Aviso(CodigoAviso.GENERAL, "El sistema es compatible (‖A·x − b‖ ≈ 0): x resuelve A·x = b" + if (r < n) " y es, de las infinitas soluciones, la de menor norma." else "."))
        } else avisos.add(Aviso(CodigoAviso.GENERAL, "El sistema es incompatible: x minimiza ‖A·x − b‖₂ (el residuo no es 0)."))
        if (r < n) avisos.add(Aviso(CodigoAviso.MATRIZ_MAL_CONDICIONADA, "Rango $r de $n columnas: hay un subespacio de dimensión ${n - r} de soluciones de mínimos cuadrados; se devuelve la de norma mínima."))
        return Resultado.exito(
            SolucionMinimosCuadrados(Valor.Vector(x), residuo, Normas.norma2(x), r, Valor.Vector(res)), CriterioParada.MetodoDirecto, MetodoId.MATRICES_MINIMA_NORMA,
            iteraciones = svd.barridos,
            residuo = Residuo(residuo, max(Normas.norma2(b), 1e-300), "‖A·x − b‖₂"),
            avisos = avisos,
            comprobacion = Comprobacion("Aᵀ(A·x − b) = 0 y x ∈ Fil(A) (≤ 1e3·máx(m, n)·ε)", peor <= 1e3 * max(m, n) * EPS * max(1.0, min(escalaA * Normas.normaInf(x) / escalaB, 1e6)), peor),
        )
    }
}
