package es.rafael.calcnumerica.core.stats

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.formato.formatearRaiz
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.interp.DistribucionT
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Un modelo lineal y = b₀ + b₁x₁ + … + bₖxₖ ajustado por mínimos cuadrados: los coeficientes en el orden de [nombres] (el primero es la
 * constante), sus errores estándar, t y p bilaterales, el VIF de cada predictora, σ residual, R² y R² ajustado, la F global con su p, las
 * sumas de cuadrados y los residuos. [t], [p], [errores], [sigma], [f] y [pF] son `null` si el ajuste es exacto (residuo nulo): no hay error
 * que estimar.
 */
class ModeloLineal internal constructor(
    val nombres: List<String>,
    coeficientes: DoubleArray,
    errores: DoubleArray?,
    t: DoubleArray?,
    p: DoubleArray?,
    vif: DoubleArray,
    val sigma: Double?,
    val r2: Double,
    val r2Ajustado: Double,
    val f: Double?,
    val pF: Double?,
    val glModelo: Int,
    val glResiduo: Int,
    val scRegresion: Double,
    val scResidual: Double,
    ajustados: DoubleArray,
    residuos: DoubleArray,
) : ConSalidas {
    private val c = coeficientes.copyOf()
    private val se = errores?.copyOf()
    private val tt = t?.copyOf()
    private val pp = p?.copyOf()
    private val v = vif.copyOf()
    private val yh = ajustados.copyOf()
    private val r = residuos.copyOf()

    val coeficientes: DoubleArray get() = c.copyOf()
    val errores: DoubleArray? get() = se?.copyOf()
    val t: DoubleArray? get() = tt?.copyOf()
    val p: DoubleArray? get() = pp?.copyOf()

    /** Un VIF por predictora (sin la constante): 1/(1 − R²ⱼ) de la regresión de xⱼ sobre las demás. */
    val vif: DoubleArray get() = v.copyOf()
    val ajustados: DoubleArray get() = yh.copyOf()
    val residuos: DoubleArray get() = r.copyOf()

    /** Una fila por coeficiente: valor, error estándar, t, p y VIF (0 en la constante). Sin error: solo el valor. */
    fun tablaCoeficientes(): Valor.Tabla {
        if (se == null || tt == null || pp == null) return Valor.Tabla(listOf("coeficiente"), c.map { doubleArrayOf(it) })
        return Valor.Tabla(listOf("coeficiente", "error estándar", "t", "p", "VIF"), c.indices.map { k -> doubleArrayOf(c[k], se[k], tt[k], pp[k], if (k == 0) 0.0 else v[k - 1]) })
    }

    fun tablaResiduos(): Valor.Tabla = Valor.Tabla(listOf("ajuste", "residuo"), yh.indices.map { doubleArrayOf(yh[it], r[it]) })

    override fun salidas(): List<Salida> = buildList {
        add(Salida("coeficientes (${nombres.joinToString(", ")})", Valor.Vector(c)))
        se?.let { add(Salida("errores estándar", Valor.Vector(it))) }
        pp?.let { add(Salida("valores p", Valor.Vector(it))) }
        add(Salida("R²", Valor.Escalar(r2)))
        add(Salida("R² ajustado", Valor.Escalar(r2Ajustado)))
        sigma?.let { add(Salida("σ residual", Valor.Escalar(it))) }
        f?.let { add(Salida("F", Valor.Escalar(it))) }
        pF?.let { add(Salida("p de F", Valor.Escalar(it))) }
        add(Salida("tabla de coeficientes", tablaCoeficientes()))
        add(Salida("residuos", tablaResiduos()))
    }

    override fun toString() = "ModeloLineal(${nombres.zip(c.toList()).joinToString { "${it.first}=${it.second}" }})"
}

/**
 * Regresión lineal múltiple con constante (fase 21J). Los datos se CENTRAN (con la media corregida de dos pasadas: Chan, Golub y LeVeque,
 * 1983), cada predictora centrada se normaliza a norma 1 y se resuelve por **QR de Householder con pivoteo de columnas** (Businger y Golub,
 * 1965; Golub y Van Loan, *Matrix Computations*, §5.4.1), nunca por las ecuaciones normales. Centrar quita la constante del problema y es lo
 * que hace que Longley (κ ≈ 10⁹ sin centrar) salga con todas sus cifras; normalizar hace que ZᵀZ sea la matriz de correlaciones, de cuya
 * inversa salen los VIF (Belsley, Kuh y Welsch, *Regression Diagnostics*, 1980). Una predictora que es combinación lineal de las demás (|rⱼⱼ|
 * por debajo de máx(n, k)·10ε·|r₁₁|) es un error que la nombra: nunca se dan coeficientes absurdos. La varianza de la constante sale de
 * σ²/n + x̄ᵀ·Cov(b)·x̄. Las p de t y F, de la beta incompleta (Draper y Smith, *Applied Regression Analysis*, 3.ª ed., cap. 5).
 */
object RegresionMultiple {
    private const val EPS = 2.220446049250313E-16

    /** VIF a partir del cual se avisa de colinealidad (la regla habitual, Kutner et al., *Applied Linear Statistical Models*, §10.5). */
    const val VIF_ALTO = 10.0

    fun ajustar(y: DoubleArray, x: List<DoubleArray>, nombres: List<String>, ctx: ContextoCalculo): Resultado<ModeloLineal> {
        val n = y.size
        val k = x.size
        if (k < 1) return Resultado.fallo(ErrorNumerico.ParametroInvalido("predictoras", "hace falta al menos una"))
        require(nombres.size == k) { "un nombre por predictora" }
        if (x.any { it.size != n }) return Resultado.fallo(ErrorNumerico.ParametroInvalido("predictoras", "todas las columnas deben tener $n datos, como la respuesta"))
        if (n < k + 2) return Resultado.fallo(ErrorNumerico.ParametroInvalido("datos", "con $k predictoras y la constante hacen falta al menos ${k + 2} filas (hay $n)"))
        if (!y.all { it.isFinite() } || x.any { c -> !c.all { it.isFinite() } }) return Resultado.fallo(ErrorNumerico.ParametroInvalido("datos", "hay un dato que no es un número finito"))
        ctx.reservarCeldas(n.toLong() * (k + 2))
        val ym = Momentos.media(y)
        val yc = DoubleArray(n) { y[it] - ym }
        val sst = Momentos.sumaCuadrados(yc)
        if (sst == 0.0) return Resultado.fallo(ErrorNumerico.ParametroInvalido("respuesta", "es constante: no hay variación que explicar"))
        val xm = DoubleArray(k) { Momentos.media(x[it]) }
        val escala = DoubleArray(k)
        // a: n × k, por columnas, centrada y normalizada
        val a = Array(k) { j ->
            val col = DoubleArray(n) { x[j][it] - xm[j] }
            val s = sqrt(Momentos.sumaCuadrados(col))
            escala[j] = s
            if (s > 0) for (i in 0 until n) col[i] /= s
            col
        }
        escala.indexOfFirst { it == 0.0 }.takeIf { it >= 0 }?.let { j ->
            return Resultado.fallo(ErrorNumerico.ProblemaIncompatible("«${nombres[j]}» es constante y por tanto combinación lineal de la constante del modelo: quítala"))
        }
        val qr = QrPivoteo.factorizar(a, yc, ctx)
        if (qr.rango < k) {
            val dependientes = qr.perm.drop(qr.rango).sorted().joinToString(", ") { "«${nombres[it]}»" }
            return Resultado.fallo(
                ErrorNumerico.ProblemaIncompatible(
                    if (k - qr.rango == 1) "$dependientes es combinación lineal de las demás predictoras (colinealidad exacta): quítala o combínala con otra"
                    else "$dependientes son combinación lineal de las demás predictoras (colinealidad exacta): quita alguna",
                ),
            )
        }
        val bn = qr.resolver()
        val b = DoubleArray(k) { bn[it] / escala[it] }
        val ajusteC = DoubleArray(n) { i -> var s = 0.0; for (j in 0 until k) s += b[j] * (x[j][i] - xm[j]); s }
        val res = DoubleArray(n) { yc[it] - ajusteC[it] }
        val sse = Momentos.sumaCuadrados(res)
        val ssr = Momentos.sumaCuadrados(ajusteC)
        val gl = n - k - 1
        val b0 = ym - (0 until k).sumOf { b[it] * xm[it] }
        val coef = DoubleArray(k + 1) { if (it == 0) b0 else b[it - 1] }
        val inv = qr.inversaNormal() // (ZnᵀZn)⁻¹ en el orden original = inversa de la matriz de correlaciones
        val vif = DoubleArray(k) { inv[it][it] }
        val r2 = minOf(1.0, ssr / sst)
        val r2a = 1 - (1 - r2) * (n - 1) / gl
        val avisos = ArrayList<Aviso>()
        val vifMax = vif.max()
        if (k >= 2 && vifMax > VIF_ALTO) {
            avisos.add(
                Aviso(
                    CodigoAviso.MATRIZ_MAL_CONDICIONADA,
                    "Colinealidad: el VIF de «${nombres[vif.indexOfFirst { it == vifMax }]}» es ${"%.3g".formatearRaiz(vifMax)} (más de ${VIF_ALTO.toInt()}). " +
                        "Los coeficientes de las predictoras correlacionadas son inestables y sus errores estándar grandes; la predicción sí es fiable.",
                ),
            )
        }
        if (sse <= (n * EPS) * (n * EPS) * sst) {
            avisos.add(Aviso(CodigoAviso.GENERAL, "Ajuste exacto: los datos están sobre el modelo, así que no hay error que estimar (sin errores estándar, t ni p)."))
            return Resultado.exito(
                ModeloLineal(listOf("constante") + nombres, coef, null, null, null, vif, null, r2, r2a, null, null, k, gl, ssr, sse, DoubleArray(n) { y[it] - res[it] }, res),
                CriterioParada.MetodoDirecto, MetodoId.ESTAD_REGRESION_MULTIPLE, avisos = avisos,
            )
        }
        val s2 = sse / gl
        val cov = Array(k) { i -> DoubleArray(k) { j -> s2 * inv[i][j] / (escala[i] * escala[j]) } }
        var var0 = s2 / n
        for (i in 0 until k) for (j in 0 until k) var0 += xm[i] * cov[i][j] * xm[j]
        val se = DoubleArray(k + 1) { if (it == 0) sqrt(max(var0, 0.0)) else sqrt(max(cov[it - 1][it - 1], 0.0)) }
        val t = DoubleArray(k + 1) { coef[it] / se[it] }
        val p = DoubleArray(k + 1) { minOf(1.0, 2 * DistribucionT.cola(abs(t[it]), gl.toDouble())) }
        val f = (ssr / k) / s2
        val pF = DistribucionF.cola(f, k.toDouble(), gl.toDouble())
        return Resultado.exito(
            ModeloLineal(listOf("constante") + nombres, coef, se, t, p, vif, sqrt(s2), r2, r2a, f, pF, k, gl, ssr, sse, DoubleArray(n) { y[it] - res[it] }, res),
            CriterioParada.MetodoDirecto, MetodoId.ESTAD_REGRESION_MULTIPLE, avisos = avisos,
        )
    }
}

/** Media con la corrección de la segunda pasada y sumas de cuadrados compensadas (comunes a la regresión, la correlación y el ANOVA). */
internal object Momentos {
    fun media(v: DoubleArray): Double {
        val m = Descriptiva.sumaNeumaier(v) / v.size
        var corr = 0.0
        for (x in v) corr += x - m
        return m + corr / v.size
    }

    fun sumaCuadrados(v: DoubleArray): Double = Descriptiva.sumaNeumaier(DoubleArray(v.size) { v[it] * v[it] })
}

/**
 * QR de Householder con pivoteo de columnas sobre una matriz dada por columnas (n × k, n ≥ k) y un lado derecho que se transforma a la vez.
 * Rango numérico: |rⱼⱼ| > máx(n, k)·10ε·|r₁₁| (las columnas llegan normalizadas).
 */
internal class QrPivoteo private constructor(private val r: Array<DoubleArray>, private val qtb: DoubleArray, val perm: IntArray, val rango: Int) {
    /** La solución de R·z = Qᵀb en el orden ORIGINAL de las columnas (rango completo). */
    fun resolver(): DoubleArray {
        val k = perm.size
        val z = DoubleArray(k)
        for (i in k - 1 downTo 0) {
            var s = qtb[i]
            for (j in i + 1 until k) s -= r[j][i] * z[j]
            z[i] = s / r[i][i]
        }
        val x = DoubleArray(k)
        for (i in 0 until k) x[perm[i]] = z[i]
        return x
    }

    /** (AᵀA)⁻¹ = R⁻¹R⁻ᵀ, deshecha la permutación. */
    fun inversaNormal(): Array<DoubleArray> {
        val k = perm.size
        val rInv = Array(k) { DoubleArray(k) } // fila i, columna j (triangular superior)
        for (j in 0 until k) {
            rInv[j][j] = 1.0 / r[j][j]
            for (i in j - 1 downTo 0) {
                var s = 0.0
                for (l in i + 1..j) s += r[l][i] * rInv[l][j]
                rInv[i][j] = -s / r[i][i]
            }
        }
        val res = Array(k) { DoubleArray(k) }
        for (i in 0 until k) for (j in 0 until k) {
            var s = 0.0
            for (l in max(i, j) until k) s += rInv[i][l] * rInv[j][l]
            res[perm[i]][perm[j]] = s
        }
        return res
    }

    companion object {
        private const val EPS = 2.220446049250313E-16

        /** [cols] se modifica (queda R arriba de cada columna); [b] se copia. */
        fun factorizar(cols: Array<DoubleArray>, b0: DoubleArray, ctx: ContextoCalculo): QrPivoteo {
            val k = cols.size
            val n = b0.size
            val a = cols
            val b = b0.copyOf()
            val perm = IntArray(k) { it }
            var r11 = 0.0
            var rango = k
            for (p in 0 until k) {
                ctx.punto()
                // la columna restante de mayor norma (recalculada: k es pequeño y así no hay deriva)
                var mejor = p
                var mejorNorma = -1.0
                for (j in p until k) {
                    var s = 0.0
                    for (i in p until n) s += a[j][i] * a[j][i]
                    if (s > mejorNorma) { mejorNorma = s; mejor = j }
                }
                if (mejor != p) {
                    val tmp = a[p]; a[p] = a[mejor]; a[mejor] = tmp
                    val tp = perm[p]; perm[p] = perm[mejor]; perm[mejor] = tp
                }
                val col = a[p]
                val norma = sqrt(mejorNorma)
                if (p == 0) r11 = norma
                if (norma <= max(n, k) * 10 * EPS * r11 || norma == 0.0) { rango = p; break }
                val alfa = if (col[p] > 0) -norma else norma
                val v = DoubleArray(n)
                for (i in p until n) v[i] = col[i]
                v[p] -= alfa
                var vv = 0.0
                for (i in p until n) vv += v[i] * v[i]
                for (j in p until k) {
                    val c = a[j]
                    var d = 0.0
                    for (i in p until n) d += v[i] * c[i]
                    val f = 2 * d / vv
                    for (i in p until n) c[i] -= f * v[i]
                }
                var d = 0.0
                for (i in p until n) d += v[i] * b[i]
                val f = 2 * d / vv
                for (i in p until n) b[i] -= f * v[i]
            }
            // r[j][i] = elemento (i, j) de R
            return QrPivoteo(a, b, perm, rango)
        }
    }
}

/** La cola superior de la F de Snedecor: P(F > f) = I_{d₂/(d₂ + d₁f)}(d₂/2, d₁/2) (Abramowitz y Stegun 26.6.2), sin cancelación en la cola. */
internal object DistribucionF {
    fun cola(f: Double, d1: Double, d2: Double): Double {
        if (f <= 0) return 1.0
        if (f.isInfinite()) return 0.0
        val den = d2 + d1 * f
        return DistribucionT.betaRegularizada(d2 / den, d1 * f / den, d2 / 2, d1 / 2)
    }
}
