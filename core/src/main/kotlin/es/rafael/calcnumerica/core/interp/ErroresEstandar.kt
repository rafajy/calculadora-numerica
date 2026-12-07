package es.rafael.calcnumerica.core.interp

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/**
 * El resultado de un AJUSTE (regresión polinómica, robusta o no lineal): el [modelo] ajustado, sus [coeficientes] (en el orden de [nombres]),
 * la matriz de covarianza σ²·(JᵀWJ)⁻¹ si hay grados de libertad y el problema está bien determinado, σ residual, R², los residuos y los
 * valores en los [puntos] pedidos. Los intervalos de confianza son coeficiente ± t(1 − α/2; n − p)·error estándar (Draper y Smith,
 * *Applied Regression Analysis*, 3.ª ed., cap. 5; Seber y Wild, *Nonlinear Regression*, §5.1: en el no lineal son los asintóticos).
 */
class ResultadoAjuste internal constructor(
    val modelo: Interpolante,
    val nombres: List<String>,
    coeficientes: DoubleArray,
    private val covarianza: Array<DoubleArray>?,
    /** σ = √(Σ wᵢrᵢ² / (n − p)); `null` sin grados de libertad. */
    val sigma: Double?,
    /** R² = 1 − SSR/SST (ponderados); `null` si los datos no varían. */
    val r2: Double?,
    /** n − p (n: puntos con peso positivo). */
    val gradosLibertad: Int,
    x: DoubleArray,
    y: DoubleArray,
    ajustados: DoubleArray,
    pesos: DoubleArray?,
    /** Los pesos de la última iteración de IRLS (los de los valores atípicos son pequeños); `null` si no es robusta. */
    pesosFinales: DoubleArray?,
    puntos: DoubleArray,
    valores: DoubleArray,
    val iteraciones: Int,
) : ConSalidas {
    private val c = coeficientes.copyOf()
    private val xs = x.copyOf()
    private val ys = y.copyOf()
    private val yh = ajustados.copyOf()
    private val w = pesos?.copyOf()
    private val wf = pesosFinales?.copyOf()
    private val p = puntos.copyOf()
    private val v = valores.copyOf()

    val coeficientes: DoubleArray get() = c.copyOf()
    val puntos: DoubleArray get() = p.copyOf()
    val valores: DoubleArray get() = v.copyOf()
    val ajustados: DoubleArray get() = yh.copyOf()
    val residuos: DoubleArray get() = DoubleArray(ys.size) { ys[it] - yh[it] }
    val pesosFinales: DoubleArray? get() = wf?.copyOf()

    /** Los errores estándar √Cₖₖ; `null` sin grados de libertad o si los parámetros no están determinados. */
    val erroresEstandar: DoubleArray? get() = covarianza?.let { cov -> DoubleArray(c.size) { sqrt(max(cov[it][it], 0.0)) } }

    /** La covarianza de los coeficientes (una copia). */
    fun covarianza(): Array<DoubleArray>? = covarianza?.let { m -> Array(m.size) { m[it].copyOf() } }

    /** El intervalo de confianza al [nivel] (0,90; 0,95; 0,99…) del coeficiente [k]; `null` si no hay error estándar. */
    fun intervalo(k: Int, nivel: Double): Pair<Double, Double>? {
        val se = erroresEstandar ?: return null
        if (gradosLibertad <= 0) return null
        val t = DistribucionT.cuantil(0.5 + nivel / 2, gradosLibertad.toDouble())
        return (c[k] - t * se[k]) to (c[k] + t * se[k])
    }

    /** Una fila por coeficiente: su índice, su valor, el error estándar y los IC al 90, 95 y 99 % (solo el valor si no hay errores). */
    fun tablaCoeficientes(): Valor.Tabla {
        val se = erroresEstandar
        if (se == null || gradosLibertad <= 0) return Valor.Tabla(listOf("k", "valor"), c.indices.map { doubleArrayOf(it.toDouble(), c[it]) })
        val columnas = listOf("k", "valor", "error estándar") + NIVELES.flatMap { n -> val pc = (n * 100).toInt(); listOf("IC $pc % inf", "IC $pc % sup") }
        return Valor.Tabla(columnas, c.indices.map { k ->
            val fila = ArrayList<Double>()
            fila.add(k.toDouble()); fila.add(c[k]); fila.add(se[k])
            for (n in NIVELES) { val (a, b) = checkNotNull(intervalo(k, n)); fila.add(a); fila.add(b) }
            fila.toDoubleArray()
        })
    }

    /** x, y, el ajuste, el residuo y (si los hay) el peso dado y el final de IRLS. */
    fun tablaResiduos(): Valor.Tabla {
        val columnas = arrayListOf("x", "y", "ajuste", "residuo")
        if (w != null) columnas.add("peso")
        if (wf != null) columnas.add("peso final")
        return Valor.Tabla(columnas, xs.indices.map { i ->
            val fila = arrayListOf(xs[i], ys[i], yh[i], ys[i] - yh[i])
            if (w != null) fila.add(w[i])
            if (wf != null) fila.add(wf[i])
            fila.toDoubleArray()
        })
    }

    override fun salidas(): List<Salida> = buildList {
        if (v.size == 1) add(Salida("valor ajustado", Valor.Escalar(v[0])))
        else if (v.size > 1) add(Salida("valores en los puntos", Valor.Vector(v)))
        add(Salida(if (modelo is PolinomioAjustado) "coeficientes (a₀, a₁…)" else "parámetros (${nombres.joinToString(", ")})", Valor.Vector(c)))
        erroresEstandar?.let { add(Salida("errores estándar", Valor.Vector(it))) }
        sigma?.let { add(Salida("σ residual", Valor.Escalar(it))) }
        r2?.let { add(Salida("R²", Valor.Escalar(it))) }
        add(Salida("tabla de coeficientes", tablaCoeficientes()))
        add(Salida("residuos", tablaResiduos()))
    }

    override fun toString() = "ResultadoAjuste(${nombres.zip(c.toList()).joinToString { "${it.first}=${it.second}" }})"

    companion object {
        /** Los niveles de confianza de la tabla (SPEC §12: IC 90/95/99 %). */
        val NIVELES = doubleArrayOf(0.90, 0.95, 0.99)
    }
}

/**
 * Mínimos cuadrados min‖A·c − b‖₂ por **QR de Householder** sobre las columnas normalizadas (Golub y Van Loan, *Matrix Computations*,
 * §5.3.3; Björck, *Numerical Methods for Least Squares Problems*, §2.7): nunca por las ecuaciones normales. Da los coeficientes y
 * (RᵀR)⁻¹ = (AᵀA)⁻¹ para la covarianza; una columna que no aporta (|rₖₖ| ≤ máx(m, p)·ε·máx|rⱼⱼ| tras normalizar) es rango deficiente.
 */
internal object MinimosCuadradosQR {
    private const val EPS = 2.220446049250313E-16

    class Solucion(val coeficientes: DoubleArray, val inversaNormal: Array<DoubleArray>?, val rangoCompleto: Boolean)

    /** [a] por filas (m × p), m ≥ p. */
    fun resolver(a0: Array<DoubleArray>, b0: DoubleArray, ctx: ContextoCalculo): Solucion {
        val m = a0.size
        val p = a0[0].size
        ctx.reservarCeldas(m.toLong() * p + m)
        // columnas normalizadas a norma unidad (la escala de cada parámetro no influye en el rango ni en la precisión)
        val escala = DoubleArray(p) { j -> sqrt(a0.sumOf { it[j] * it[j] }) }
        val a = Array(m) { i -> DoubleArray(p) { j -> if (escala[j] > 0) a0[i][j] / escala[j] else 0.0 } }
        val b = b0.copyOf()
        val v = DoubleArray(m)
        for (k in 0 until p) {
            if (k % 8 == 0) ctx.punto()
            var norma = 0.0
            for (i in k until m) norma += a[i][k] * a[i][k]
            norma = sqrt(norma)
            if (norma == 0.0) continue
            val alfa = if (a[k][k] > 0) -norma else norma
            for (i in k until m) v[i] = a[i][k]
            v[k] -= alfa
            var vv = 0.0
            for (i in k until m) vv += v[i] * v[i]
            if (vv == 0.0) continue
            for (j in k until p) {
                var d = 0.0
                for (i in k until m) d += v[i] * a[i][j]
                val f = 2.0 * d / vv
                for (i in k until m) a[i][j] -= f * v[i]
            }
            var d = 0.0
            for (i in k until m) d += v[i] * b[i]
            val f = 2.0 * d / vv
            for (i in k until m) b[i] -= f * v[i]
        }
        var maxDiag = 0.0
        for (k in 0 until p) maxDiag = max(maxDiag, abs(a[k][k]))
        val umbral = max(m, p) * EPS * maxDiag * 10
        val completo = escala.all { it > 0 } && (0 until p).all { abs(a[it][it]) > umbral }
        val c = DoubleArray(p)
        for (i in p - 1 downTo 0) {
            var suma = b[i]
            for (j in i + 1 until p) suma -= a[i][j] * c[j]
            c[i] = if (abs(a[i][i]) > umbral) suma / a[i][i] else 0.0
        }
        for (j in 0 until p) if (escala[j] > 0) c[j] /= escala[j]
        if (!completo) return Solucion(c, null, false)
        // R⁻¹ (triangular superior) y (RᵀR)⁻¹ = R⁻¹R⁻ᵀ, deshaciendo la normalización
        val rInv = Array(p) { DoubleArray(p) }
        for (j in 0 until p) {
            rInv[j][j] = 1.0 / a[j][j]
            for (i in j - 1 downTo 0) {
                var s = 0.0
                for (k in i + 1..j) s += a[i][k] * rInv[k][j]
                rInv[i][j] = -s / a[i][i]
            }
        }
        val inv = Array(p) { i ->
            DoubleArray(p) { j ->
                var s = 0.0
                for (k in max(i, j) until p) s += rInv[i][k] * rInv[j][k]
                s / (escala[i] * escala[j])
            }
        }
        return Solucion(c, inv, true)
    }
}

/** σ², R² y la covarianza a partir de los residuos ponderados (común a los tres ajustes). */
internal object Inferencia {
    class Estadisticos(val sigma: Double?, val r2: Double?, val gradosLibertad: Int, val covarianza: Array<DoubleArray>?)

    fun calcular(y: DoubleArray, ajustados: DoubleArray, pesos: DoubleArray?, parametros: Int, inversaNormal: Array<DoubleArray>?): Estadisticos {
        var n = 0
        var sw = 0.0
        var swy = 0.0
        for (i in y.indices) {
            val w = pesos?.get(i) ?: 1.0
            if (w > 0) { n++; sw += w; swy += w * y[i] }
        }
        val media = swy / sw
        var ssr = 0.0
        var sst = 0.0
        for (i in y.indices) {
            val w = pesos?.get(i) ?: 1.0
            if (w <= 0) continue
            val r = y[i] - ajustados[i]
            ssr += w * r * r
            sst += w * (y[i] - media) * (y[i] - media)
        }
        val gl = n - parametros
        val sigma2 = if (gl > 0) ssr / gl else null
        val r2 = if (sst > 0) 1.0 - ssr / sst else null
        val cov = if (sigma2 != null && inversaNormal != null) Array(parametros) { i -> DoubleArray(parametros) { j -> sigma2 * inversaNormal[i][j] } } else null
        return Estadisticos(sigma2?.let { sqrt(it) }, r2, gl, cov)
    }
}
