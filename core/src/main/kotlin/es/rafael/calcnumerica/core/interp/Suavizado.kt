package es.rafael.calcnumerica.core.interp

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.formato.formatearRaiz
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.Comprobacion
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Residuo
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Trabajo
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.common.ejecutarProtegido
import es.rafael.calcnumerica.core.deriv.MinimosCuadrados
import java.util.Locale
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Unos datos suavizados: las abscisas [x], los datos [y], lo [suavizado], los [residuos] y − suavizado, la [derivada] suavizada (Savitzky–Golay
 * y spline; `null` en la media móvil o con grado 0) y la [funcion] tabulada que pasa por lo suavizado (un spline natural en el spline de
 * suavizado, lineal por tramos en los demás), que se guarda y se llama en la calculadora. Del spline: el [lambda] (en las unidades de x: el
 * término de rugosidad es λ·∫g″(x)²dx), los [gradosEfectivos] (la traza de la matriz sombrero: n = interpola, 2 = recta) y el valor de [gcv].
 */
class ResultadoSuavizado internal constructor(
    x: DoubleArray,
    y: DoubleArray,
    suavizado: DoubleArray,
    derivada: DoubleArray?,
    val funcion: Valor.FuncionTabulada,
    val lambda: Double? = null,
    val gradosEfectivos: Double? = null,
    val gcv: Double? = null,
    /** Si λ se eligió por validación cruzada generalizada (y no a mano). */
    val porGcv: Boolean = false,
) : ConSalidas {
    val x: DoubleArray = x.copyOf()
    val y: DoubleArray = y.copyOf()
    val suavizado: DoubleArray = suavizado.copyOf()
    val derivada: DoubleArray? = derivada?.copyOf()
    val residuos: DoubleArray = DoubleArray(x.size) { y[it] - suavizado[it] }

    /** La tabla (x, y, suavizado, residuo[, derivada]): se guarda en una variable y se exporta a CSV. */
    fun tabla(): Valor.Tabla {
        val d = derivada
        val columnas = listOf("x", "y", "suavizado", "residuo") + if (d != null) listOf("derivada") else emptyList()
        return Valor.Tabla(columnas, List(x.size) { i -> if (d != null) doubleArrayOf(x[i], y[i], suavizado[i], residuos[i], d[i]) else doubleArrayOf(x[i], y[i], suavizado[i], residuos[i]) })
    }

    override fun salidas(): List<Salida> = listOf(Salida("suavizado", tabla()), Salida("funcion", funcion))

    override fun toString() = "ResultadoSuavizado(${x.size} puntos${lambda?.let { ", λ=$it" } ?: ""})"
}

/**
 * **Suavizado de datos con ruido** (fase 19K): media móvil centrada, Savitzky–Golay y spline de suavizado de Reinsch. Los tres son lineales en y
 * (lo suavizado es A·y) y no desplazan los datos: la media móvil acorta la ventana de forma simétrica en los bordes y Savitzky–Golay evalúa en
 * cada punto el polinomio de una ventana desplazada, así que un polinomio del grado elegido pasa sin cambios también en los bordes; el spline
 * no tiene ventana.
 */
object Suavizado {
    const val MAX_VENTANA = 1001
    const val MAX_GRADO = 10
    private fun porOmision(): ContextoCalculo = ContextoLimitado(Limites.Predeterminados)
    private fun f(v: Double) = "%.4g".formatearRaiz(v)
    private fun invalido(parametro: String, motivo: String) = Resultado.fallo(ErrorNumerico.ParametroInvalido(parametro, motivo))

    private fun validarVentana(n: Int, ventana: Int): Resultado<ResultadoSuavizado>? = when {
        ventana < 3 -> invalido("ventana", "la ventana debe tener al menos 3 puntos")
        ventana % 2 == 0 -> invalido("ventana", "debe ser un número impar de puntos ($ventana es par): el punto suavizado está en el centro")
        ventana > MAX_VENTANA -> invalido("ventana", "como mucho $MAX_VENTANA puntos")
        ventana > n -> invalido("ventana", "la ventana ($ventana) es mayor que el número de datos ($n)")
        else -> null
    }

    private fun rms(v: DoubleArray): Double {
        val escala = v.maxOf { abs(it) }
        if (escala == 0.0) return 0.0
        var s = 0.0
        for (e in v) { val q = e / escala; s += q * q }
        return escala * sqrt(s / v.size)
    }

    private fun residuo(y: DoubleArray, s: DoubleArray) =
        Residuo(rms(DoubleArray(y.size) { y[it] - s[it] }), rms(y), "raíz media cuadrática de y − suavizado (lo que se quita: el ruido estimado)")

    private fun equiespaciadas(x: DoubleArray): Boolean {
        val h = (x.last() - x.first()) / (x.size - 1)
        for (i in 1 until x.size) if (abs(x[i] - x[i - 1] - h) > 1e-9 * h) return false
        return true
    }

    // ---------- media móvil ----------

    /**
     * **Media móvil centrada** de [ventana] (impar) puntos: sᵢ = media de y en i − k … i + k (k = ventana/2). En los bordes la ventana se acorta de
     * forma simétrica (k = min(k, i, n − 1 − i)), así que no hay retraso ni desplazamiento: los extremos quedan como están y una recta con abscisas
     * equiespaciadas pasa sin cambios. Supone abscisas equiespaciadas (si no lo son, avisa).
     */
    fun mediaMovil(x: DoubleArray, y: DoubleArray, ventana: Int, ctx: ContextoCalculo = porOmision()): Resultado<ResultadoSuavizado> =
        ejecutarProtegido(Trabajo { c -> mediaMovilSinProteger(x, y, ventana, c) }, ctx)

    private fun filtroMedia(y: DoubleArray, k: Int, ctx: ContextoCalculo): DoubleArray {
        val n = y.size
        return DoubleArray(n) { i ->
            if (i % 256 == 0) ctx.punto()
            val r = minOf(k, i, n - 1 - i)
            var s = 0.0
            for (j in i - r..i + r) s += y[j]
            s / (2 * r + 1)
        }
    }

    private fun mediaMovilSinProteger(x: DoubleArray, y: DoubleArray, ventana: Int, ctx: ContextoCalculo): Resultado<ResultadoSuavizado> {
        ComunInterpolacion.validar(x, y, 3, ordenadas = true)?.let { return Resultado.fallo(it) }
        validarVentana(x.size, ventana)?.let { return it }
        val n = x.size
        ctx.reservarCeldas(4L * n)
        ctx.punto()
        val k = ventana / 2
        val s = filtroMedia(y, k, ctx)
        val avisos = ArrayList<Aviso>()
        avisos.add(Aviso(CodigoAviso.GENERAL, "Media de $ventana puntos centrada; en los bordes la ventana se acorta de forma simétrica (los extremos quedan como están)."))
        var comprobacion: Comprobacion? = null
        if (equiespaciadas(x)) {
            // una recta pasa sin cambios
            val medio = 0.5 * (x.first() + x.last())
            val semi = 0.5 * (x.last() - x.first())
            val recta = DoubleArray(n) { (x[it] - medio) / semi }
            val r = filtroMedia(recta, k, ctx)
            val dif = (0 until n).maxOf { abs(r[it] - recta[it]) }
            comprobacion = Comprobacion("una recta pasa sin cambios", dif <= 1e-12 * ventana, dif)
        } else {
            avisos.add(Aviso(CodigoAviso.PRECISION_LIMITADA, "Las abscisas no son equiespaciadas: la media móvil da el mismo peso a todos los puntos de la ventana y no respeta la separación (Savitzky–Golay o el spline sí)."))
        }
        return Resultado.exito(
            ResultadoSuavizado(x, y, s, null, Valor.FuncionTabulada(x, s)),
            CriterioParada.MetodoDirecto, MetodoId.SUAVIZADO_MEDIA_MOVIL,
            residuo = residuo(y, s), iteraciones = n, avisos = avisos, comprobacion = comprobacion,
        )
    }

    // ---------- Savitzky–Golay ----------

    /**
     * Los coeficientes de convolución de Savitzky–Golay para abscisas equiespaciadas de paso 1: sᵢ = Σⱼ cⱼ·yᵢ₊ⱼ (j = −k…k) da el valor
     * (derivada = 0) o la derivada [derivada]-ésima del polinomio de grado [grado] ajustado en la ventana. De 5 puntos y grado 2:
     * (−3, 12, 17, 12, −3)/35 (Savitzky y Golay, *Anal. Chem.* 36 (1964), tabla I).
     */
    fun coeficientesSavitzkyGolay(ventana: Int, grado: Int, derivada: Int = 0): DoubleArray {
        require(ventana >= 3 && ventana % 2 == 1) { "la ventana debe ser impar y ≥ 3" }
        require(grado in 0 until ventana) { "el grado debe ser menor que la ventana" }
        require(derivada in 0..grado) { "la derivada no puede superar el grado" }
        val k = ventana / 2
        val a = Array(ventana) { r -> DoubleArray(grado + 1) { c -> ((r - k).toDouble() / k).pow(c) } }
        var factorial = 1.0
        for (q in 2..derivada) factorial *= q
        return DoubleArray(ventana) { j ->
            val e = DoubleArray(ventana).also { it[j] = 1.0 }
            factorial * MinimosCuadrados.resolver(a, e).coeficientes[derivada] / k.toDouble().pow(derivada)
        }
    }

    /**
     * **Savitzky–Golay** (Savitzky y Golay, *Anal. Chem.* 36(8), 1964): en cada punto se ajusta por mínimos cuadrados un polinomio de grado [grado]
     * a los [ventana] puntos de alrededor y se toma su valor y su derivada en el punto. Se hace con las abscisas reales (vale con datos no
     * equiespaciados; con equiespaciados coincide con la convolución clásica), en t = (x − xᵢ)/s y por QR de Householder, como la derivación de
     * datos de la fase 4A. En los bordes la ventana se desplaza (los primeros o últimos [ventana] puntos) y el polinomio se evalúa en el propio
     * punto: un polinomio de grado ≤ [grado] pasa sin cambios en todas partes.
     */
    fun savitzkyGolay(x: DoubleArray, y: DoubleArray, ventana: Int, grado: Int, ctx: ContextoCalculo = porOmision()): Resultado<ResultadoSuavizado> =
        ejecutarProtegido(Trabajo { c -> savitzkyGolaySinProteger(x, y, ventana, grado, c) }, ctx)

    private class Local(val valor: DoubleArray, val derivada: DoubleArray?)

    private fun filtroSG(x: DoubleArray, y: DoubleArray, ventana: Int, grado: Int, ctx: ContextoCalculo): Local {
        val n = x.size
        val valor = DoubleArray(n)
        val derivada = if (grado >= 1) DoubleArray(n) else null
        for (i in 0 until n) {
            if (i % 64 == 0) ctx.punto()
            val inicio = (i - ventana / 2).coerceIn(0, n - ventana)
            var s = 0.0
            for (j in inicio until inicio + ventana) s = max(s, abs(x[j] - x[i]))
            val a = Array(ventana) { r -> DoubleArray(grado + 1) { c -> ((x[inicio + r] - x[i]) / s).pow(c) } }
            val c = MinimosCuadrados.resolver(a, DoubleArray(ventana) { y[inicio + it] }).coeficientes
            valor[i] = c[0]
            if (derivada != null) derivada[i] = c[1] / s
        }
        return Local(valor, derivada)
    }

    private fun savitzkyGolaySinProteger(x: DoubleArray, y: DoubleArray, ventana: Int, grado: Int, ctx: ContextoCalculo): Resultado<ResultadoSuavizado> {
        ComunInterpolacion.validar(x, y, 3, ordenadas = true)?.let { return Resultado.fallo(it) }
        if (grado !in 0..MAX_GRADO) return invalido("grado", "el grado debe estar entre 0 y $MAX_GRADO")
        validarVentana(x.size, ventana)?.let { return it }
        if (grado >= ventana) return invalido("grado", "el grado ($grado) debe ser menor que la ventana ($ventana): si no, el polinomio pasa por todos los puntos y no suaviza")
        val n = x.size
        ctx.reservarCeldas(5L * n + ventana.toLong() * (grado + 1))
        ctx.punto()
        val r = filtroSG(x, y, ventana, grado, ctx)
        // la comprobación: un polinomio del grado elegido (en u ∈ [−1, 1]) pasa sin cambios
        val medio = 0.5 * (x.first() + x.last())
        val semi = 0.5 * (x.last() - x.first())
        val p = DoubleArray(n) { i -> val u = (x[i] - medio) / semi; var s = 0.0; var pot = 1.0; repeat(grado + 1) { s += pot; pot *= u }; s }
        val rp = filtroSG(x, p, ventana, grado, ctx).valor
        val escala = p.maxOf { abs(it) }
        val dif = (0 until n).maxOf { abs(rp[it] - p[it]) } / escala
        val avisos = listOf(
            Aviso(CodigoAviso.GENERAL, "Ajuste local de grado $grado en ventanas de $ventana puntos; en los bordes la ventana se desplaza y el polinomio se evalúa en el punto (no desplaza los bordes, pero allí suaviza menos)."),
        )
        return Resultado.exito(
            ResultadoSuavizado(x, y, r.valor, r.derivada, Valor.FuncionTabulada(x, r.valor)),
            CriterioParada.MetodoDirecto, MetodoId.SUAVIZADO_SAVITZKY_GOLAY,
            residuo = residuo(y, r.valor), iteraciones = n, avisos = avisos,
            comprobacion = Comprobacion("un polinomio de grado $grado pasa sin cambios", dif <= 1e-9, dif),
        )
    }

    // ---------- spline de suavizado ----------

    /**
     * **Spline cúbico de suavizado** (Reinsch, *Numer. Math.* 10 (1967) 177–183; Green y Silverman, *Nonparametric Regression and Generalized Linear
     * Models*, 1994, cap. 2): el g que minimiza Σ(yᵢ − g(xᵢ))² + λ·∫g″(x)²dx, que es un spline cúbico natural con nodos en los datos. Con
     * h, Q (n × (n−2)) y R ((n−2) × (n−2), tridiagonal) de Green y Silverman, las segundas derivadas γ salen del sistema pentadiagonal
     * (R + λQᵀQ)γ = Qᵀy (LDLᵀ en O(n)) y g = y − λQγ. Con λ → 0 interpola; con λ → ∞ tiende a la recta de regresión.
     *
     * Si [lambda] es `null` se elige por **validación cruzada generalizada** (Craven y Wahba, *Numer. Math.* 31 (1979) 377–403): se minimiza
     * GCV(λ) = n·RSS / (n − tr A(λ))², con la traza de la matriz sombrero por la recurrencia de Hutchinson y de Hoog (*Numer. Math.* 47 (1985)
     * 99–106) para los elementos de banda de la inversa, en O(n): rejilla en log λ y sección áurea. Internamente x se lleva a [0, 1].
     */
    fun splineSuavizado(x: DoubleArray, y: DoubleArray, lambda: Double?, ctx: ContextoCalculo = porOmision()): Resultado<ResultadoSuavizado> =
        ejecutarProtegido(Trabajo { c -> splineSinProteger(x, y, lambda, c) }, ctx)

    /** Las matrices del spline en t ∈ [0, 1] y la resolución para un λ (en las unidades de t). */
    private class Reinsch(val t: DoubleArray, val y: DoubleArray) {
        val n = t.size
        val m = n - 2
        val h = DoubleArray(n - 1) { t[it + 1] - t[it] }
        // columna k de Q (nodo interior k + 1): filas k, k + 1, k + 2
        val qa = DoubleArray(m) { 1.0 / h[it] }
        val qc = DoubleArray(m) { 1.0 / h[it + 1] }
        val qb = DoubleArray(m) { -qa[it] - qc[it] }
        val r0 = DoubleArray(m) { (h[it] + h[it + 1]) / 3.0 }
        val r1 = DoubleArray(m) { if (it + 1 < m) h[it + 1] / 6.0 else 0.0 }
        val g0 = DoubleArray(m) { qa[it] * qa[it] + qb[it] * qb[it] + qc[it] * qc[it] }
        val g1 = DoubleArray(m) { if (it + 1 < m) qb[it] * qa[it + 1] + qc[it] * qb[it + 1] else 0.0 }
        val g2 = DoubleArray(m) { if (it + 2 < m) qc[it] * qa[it + 2] else 0.0 }
        val qty = DoubleArray(m) { qa[it] * y[it] + qb[it] * y[it + 1] + qc[it] * y[it + 2] }

        class Solucion(val g: DoubleArray, val gamma: DoubleArray, val rss: Double, val denominador: Double?) {
            /** n − tr A = λ·tr((R + λQᵀQ)⁻¹QᵀQ), calculado directamente (sin restar dos números casi iguales). */
            fun gcv(n: Int): Double? = denominador?.let { if (it > 0.0) n * rss / (it * it) else null }
        }

        /** `null` si el sistema no es definido positivo (no ocurre en aritmética exacta). */
        fun resolver(l: Double, conTraza: Boolean): Solucion? {
            val d = DoubleArray(m)
            val l1 = DoubleArray(m)
            val l2 = DoubleArray(m)
            for (k in 0 until m) {
                var dk = r0[k] + l * g0[k]
                if (k >= 1) dk -= l1[k - 1] * l1[k - 1] * d[k - 1]
                if (k >= 2) dk -= l2[k - 2] * l2[k - 2] * d[k - 2]
                if (!(dk > 0.0) || !dk.isFinite()) return null
                d[k] = dk
                if (k + 1 < m) {
                    var e = r1[k] + l * g1[k]
                    if (k >= 1) e -= l1[k - 1] * l2[k - 1] * d[k - 1]
                    l1[k] = e / dk
                }
                if (k + 2 < m) l2[k] = l * g2[k] / dk
            }
            val z = DoubleArray(m)
            for (k in 0 until m) {
                var s = qty[k]
                if (k >= 1) s -= l1[k - 1] * z[k - 1]
                if (k >= 2) s -= l2[k - 2] * z[k - 2]
                z[k] = s
            }
            val gamma = DoubleArray(m)
            for (k in m - 1 downTo 0) {
                var s = z[k] / d[k]
                if (k + 1 < m) s -= l1[k] * gamma[k + 1]
                if (k + 2 < m) s -= l2[k] * gamma[k + 2]
                gamma[k] = s
            }
            val g = y.copyOf()
            for (k in 0 until m) {
                val v = l * gamma[k]
                g[k] -= qa[k] * v
                g[k + 1] -= qb[k] * v
                g[k + 2] -= qc[k] * v
            }
            val escala = y.maxOf { abs(it) }.let { if (it > 0.0) it else 1.0 }
            var rss = 0.0
            for (i in 0 until n) { val q = (y[i] - g[i]) / escala; rss += q * q }
            rss *= escala * escala
            if (!conTraza) return Solucion(g, gamma, rss, null)
            // elementos de banda de Σ = (LDLᵀ)⁻¹ (Hutchinson y de Hoog): de abajo arriba
            val s0 = DoubleArray(m)
            val s1 = DoubleArray(m)
            val s2 = DoubleArray(m)
            for (i in m - 1 downTo 0) {
                val a = if (i + 1 < m) l1[i] else 0.0
                val b = if (i + 2 < m) l2[i] else 0.0
                if (i + 2 < m) s2[i] = -a * s1[i + 1] - b * s0[i + 2]
                if (i + 1 < m) s1[i] = -a * s0[i + 1] - b * (if (i + 2 < m) s1[i + 1] else 0.0)
                s0[i] = 1.0 / d[i] - a * s1[i] - b * s2[i]
            }
            var traza = 0.0
            for (k in 0 until m) traza += s0[k] * g0[k] + 2.0 * (s1[k] * g1[k] + s2[k] * g2[k])
            return Solucion(g, gamma, rss, l * traza)
        }

        /** La discrepancia relativa de la condición de spline natural Qᵀg = Rγ (Reinsch). */
        fun discrepancia(s: Solucion): Double {
            var peor = 0.0
            for (k in 0 until m) {
                val izquierda = qa[k] * s.g[k] + qb[k] * s.g[k + 1] + qc[k] * s.g[k + 2]
                var derecha = r0[k] * s.gamma[k]
                var escala = abs(qa[k] * s.g[k]) + abs(qb[k] * s.g[k + 1]) + abs(qc[k] * s.g[k + 2]) + abs(r0[k] * s.gamma[k])
                if (k >= 1) { derecha += r1[k - 1] * s.gamma[k - 1]; escala += abs(r1[k - 1] * s.gamma[k - 1]) }
                if (k + 1 < m) { derecha += r1[k] * s.gamma[k + 1]; escala += abs(r1[k] * s.gamma[k + 1]) }
                if (escala > 0.0) peor = max(peor, abs(izquierda - derecha) / escala)
            }
            return peor
        }
    }

    private fun splineSinProteger(x: DoubleArray, y: DoubleArray, lambda: Double?, ctx: ContextoCalculo): Resultado<ResultadoSuavizado> {
        ComunInterpolacion.validar(x, y, 3, ordenadas = true)?.let { return Resultado.fallo(it) }
        if (lambda != null && !(lambda >= 0.0 && lambda.isFinite())) return invalido("λ", "debe ser un número ≥ 0 (0 interpola; cuanto mayor, más suave)")
        val n = x.size
        ctx.reservarCeldas(20L * n)
        ctx.punto()
        val a = x.first()
        val longitud = x.last() - a
        val cubo = longitud * longitud * longitud
        val t = DoubleArray(n) { (x[it] - a) / longitud }.also { it[n - 1] = 1.0 }
        val sistema = Reinsch(t, y)
        val ruptura = Resultado.fallo(ErrorNumerico.RupturaMetodo("el sistema del spline de suavizado dejó de ser definido positivo por el redondeo (λ demasiado extremo)"))
        val avisos = ArrayList<Aviso>()
        var evaluaciones = 0
        val lt: Double
        if (lambda != null) {
            lt = lambda / cubo
        } else {
            // GCV: rejilla en u = log10 λₜ alrededor de h̄³ (donde rugosidad y ajuste pesan lo mismo) y sección áurea
            val centro = 3.0 * log10(1.0 / (n - 1))
            val desde = centro - 6.0
            val pasos = 80
            val paso = 20.0 / pasos
            fun v(u: Double): Double {
                ctx.punto()
                evaluaciones++
                return sistema.resolver(10.0.pow(u), conTraza = true)?.gcv(n) ?: Double.POSITIVE_INFINITY
            }
            var mejor = 0
            var vMejor = Double.POSITIVE_INFINITY
            for (k in 0..pasos) {
                val vk = v(desde + k * paso)
                if (vk < vMejor) { vMejor = vk; mejor = k }
            }
            if (!vMejor.isFinite()) return ruptura
            var lo = desde + max(mejor - 1, 0) * paso
            var hi = desde + min(mejor + 1, pasos) * paso
            val phi = (sqrt(5.0) - 1) / 2
            var u1 = hi - phi * (hi - lo)
            var u2 = lo + phi * (hi - lo)
            var v1 = v(u1)
            var v2 = v(u2)
            while (hi - lo > 1e-6) {
                if (v1 <= v2) { hi = u2; u2 = u1; v2 = v1; u1 = hi - phi * (hi - lo); v1 = v(u1) } else { lo = u1; u1 = u2; v1 = v2; u2 = lo + phi * (hi - lo); v2 = v(u2) }
            }
            val u = if (v1 <= v2) u1 else u2
            lt = 10.0.pow(u)
            if (mejor == 0) avisos.add(Aviso(CodigoAviso.PRECISION_LIMITADA, "El mínimo de GCV está en el extremo de λ pequeño: los datos parecen casi sin ruido y el spline casi los interpola."))
            if (mejor == pasos) avisos.add(Aviso(CodigoAviso.PRECISION_LIMITADA, "El mínimo de GCV está en el extremo de λ grande: los datos parecen una recta con ruido y el spline es casi la recta de regresión."))
        }
        val s = sistema.resolver(lt, conTraza = true) ?: return ruptura
        val gl = n - (s.denominador ?: 0.0)
        val lambdaX = lt * cubo
        // segundas derivadas en las unidades de x (γₓ = γₜ/L²), naturales en los extremos, y la derivada en los nodos
        val segundas = DoubleArray(n)
        for (k in 0 until n - 2) segundas[k + 1] = s.gamma[k] / (longitud * longitud)
        val g = s.g
        val derivada = DoubleArray(n) { i ->
            if (i < n - 1) {
                val h = x[i + 1] - x[i]
                (g[i + 1] - g[i]) / h - h * (2 * segundas[i] + segundas[i + 1]) / 6.0
            } else {
                val h = x[n - 1] - x[n - 2]
                (g[n - 1] - g[n - 2]) / h + h * (segundas[n - 2] + 2 * segundas[n - 1]) / 6.0
            }
        }
        val gcv = s.gcv(n)
        avisos.add(
            0,
            Aviso(
                CodigoAviso.GENERAL,
                (if (lambda == null) "λ = ${f(lambdaX)} elegido por validación cruzada generalizada (GCV)" else "λ = ${f(lambdaX)}") +
                    ": ${f(gl)} grados de libertad efectivos (${n} interpolaría, 2 sería la recta de regresión).",
            ),
        )
        val dis = sistema.discrepancia(s)
        return Resultado.exito(
            ResultadoSuavizado(x, y, g, derivada, Valor.FuncionTabulada(x, g, segundas), lambdaX, gl, gcv, lambda == null),
            CriterioParada.MetodoDirecto, MetodoId.SUAVIZADO_SPLINE,
            residuo = residuo(y, g), iteraciones = max(evaluaciones, 1), avisos = avisos,
            comprobacion = Comprobacion("condición de spline natural Qᵀg = Rγ (Reinsch)", dis <= 1e-8, dis),
        )
    }
}
