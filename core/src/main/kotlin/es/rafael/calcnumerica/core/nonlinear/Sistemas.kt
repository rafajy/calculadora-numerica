package es.rafael.calcnumerica.core.nonlinear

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
import es.rafael.calcnumerica.core.common.Traza
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.deriv.CampoVectorial
import es.rafael.calcnumerica.core.linalg.LU
import es.rafael.calcnumerica.core.linalg.MatrizDensa
import es.rafael.calcnumerica.core.linalg.Normas
import es.rafael.calcnumerica.core.linalg.SVD
import es.rafael.calcnumerica.core.linalg.contextoPorOmision
import kotlin.math.abs
import kotlin.math.cbrt
import kotlin.math.max

/**
 * Opciones de los métodos para F(x) = 0: la [tolerancia] es la REDUCCIÓN exigida del residuo, ‖F(x)‖∞ ≤ tolerancia·‖F(x₀)‖∞ (no depende de la escala de F:
 * multiplicar F por 1e-8 o 1e8 no cambia nada), y [maxIteraciones] el máximo de pasos.
 */
class OpcionesNoLineales(val tolerancia: Double = 1e-10, val maxIteraciones: Int = 100)

/** Un campo `F(x, λ)` que depende de un parámetro (continuación). */
fun interface CampoParametrico {
    fun evaluar(x: DoubleArray, lambda: Double): DoubleArray
}

/**
 * La solución de F(x) = 0 con lo que permite fiarse de ella: F(x), ‖F(x)‖∞, κ₂ del jacobiano y si la raíz está [certificada] (jacobiano regular y
 * convergencia superlineal del paso de Newton). Un residuo pequeño con el jacobiano singular NO certifica una raíz (SPEC §10).
 */
class SolucionNoLineal internal constructor(
    val x: Valor.Vector,
    val f: Valor.Vector,
    val normaF: Double,
    val condicionJ: Double?,
    val certificada: Boolean,
) : ConSalidas {
    override fun salidas(): List<Salida> = buildList {
        add(Salida("x", x))
        add(Salida("F(x)", f))
        add(Salida("‖F(x)‖∞", Valor.Escalar(normaF)))
        condicionJ?.let { add(Salida("κ₂(J)", Valor.Escalar(it))) }
    }

    override fun toString() = "SolucionNoLineal(‖F‖=$normaF, certificada=$certificada)"
}

/** Evalúa F contando evaluaciones y comprobando que devuelve valores finitos (`null`: no está definida en ese punto). */
internal class Evaluador(private val campo: CampoVectorial, private val ctx: ContextoCalculo) {
    var evaluaciones = 0L
        private set

    fun ev(x: DoubleArray): DoubleArray? {
        ctx.punto()
        ctx.contarEvaluaciones(1)
        evaluaciones++
        val r = campo.evaluar(x)
        return r.takeIf { v -> v.isNotEmpty() && v.all { it.isFinite() } }
    }

    /** Fase 22D: el jacobiano exacto, si el campo lo da (cuenta como una evaluación). */
    fun jacobianoExacto(x: DoubleArray): Valor.Matriz? = (campo as? es.rafael.calcnumerica.core.deriv.ConJacobiano)?.let { c ->
        ctx.punto(); ctx.contarEvaluaciones(1); evaluaciones++
        c.jacobiano(x)?.takeIf { it.esFinito() }
    }
}

/**
 * **Jacobiano por diferencias centradas** de F: ℝⁿ → ℝᵐ: la columna j es (F(x + hⱼeⱼ) − F(x − hⱼeⱼ))/(2hⱼ) con hⱼ = ε^(1/3)·máx(|xⱼ|, 1), el paso que equilibra el
 * truncamiento (h²·F‴/6) y el redondeo (ε·|F|/h). Cuesta 2n evaluaciones y es exacto hasta ≈ ε^(2/3) ≈ 4e-11 relativo. `null` si F no está definida en algún x ± hⱼeⱼ.
 */
object JacobianoCentral {
    private val H_RELATIVO = cbrt(2.220446049250313E-16)

    fun calcular(f: CampoVectorial, x: DoubleArray, ctx: ContextoCalculo = contextoPorOmision()): Valor.Matriz? =
        calcular(Evaluador(f, ctx), x, ctx)?.aValor()

    internal fun calcular(ev: Evaluador, x: DoubleArray, ctx: ContextoCalculo): MatrizDensa? {
        ev.jacobianoExacto(x)?.let { m -> return MatrizDensa(m.filas, m.columnas, m.aArray()) }
        val n = x.size
        var j: MatrizDensa? = null
        for (c in 0 until n) {
            val h = H_RELATIVO * max(abs(x[c]), 1.0)
            val xc = x[c]
            // paso efectivo representable (x + h) − x
            val mas = x.copyOf().also { it[c] = xc + h }
            val menos = x.copyOf().also { it[c] = xc - h }
            val hp = mas[c] - xc
            val hm = xc - menos[c]
            val fp = ev.ev(mas) ?: return null
            val fm = ev.ev(menos) ?: return null
            if (fp.size != fm.size) return null
            val m = fp.size
            if (j == null) {
                ctx.reservarCeldas(2L * m * n)
                j = MatrizDensa(m, n)
            }
            if (j.filas != m) return null
            for (r in 0 until m) j[r, c] = (fp[r] - fm[r]) / (hp + hm)
        }
        return j
    }
}

internal object Validacion {
    fun entrada(x0: DoubleArray, op: OpcionesNoLineales): ErrorNumerico? {
        if (x0.isEmpty() || x0.any { !it.isFinite() }) return ErrorNumerico.ParametroInvalido("punto inicial", "hace falta un número finito por incógnita")
        if (!(op.tolerancia.isFinite() && op.tolerancia >= 8.0 * 2.220446049250313E-16 && op.tolerancia < 1.0)) {
            return ErrorNumerico.ParametroInvalido("tolerancia", "debe estar entre 8·ε ≈ 1,8e-15 y 1 (es la reducción exigida del residuo: 1e-10 = diez cifras)")
        }
        if (op.maxIteraciones !in 1..1_000_000) return ErrorNumerico.ParametroInvalido("máximo de iteraciones", "debe ser un entero entre 1 y 1 000 000")
        return null
    }

    fun cuadrado(metodo: String, m: Int, n: Int): ErrorNumerico? =
        if (m == n) null else ErrorNumerico.ProblemaIncompatible("el sistema tiene $m ecuaciones y $n incógnitas: $metodo necesita un sistema cuadrado (tantas ecuaciones como incógnitas); Levenberg-Marquardt admite más ecuaciones que incógnitas")
}

internal fun f3(x: Double) = "%.3g".formatearRaiz(x)

internal fun norma2(v: DoubleArray): Double = Normas.norma2(v)

internal fun normaInf(v: DoubleArray): Double = Normas.normaInf(v)

/** El resultado de comprobar si una raíz candidata es de fiar. */
internal class Certificado(val avisos: List<Aviso>, val comprobacion: Comprobacion, val error: ErrorEstimado?, val condicion: Double?, val certificada: Boolean)

/**
 * **Certificación de una raíz** (SPEC §10: «un jacobiano singular con residuo pequeño NO certifica una raíz»). En una raíz regular el error de x es ≲ ‖J⁻¹‖·‖F‖, así que
 * un residuo pequeño basta; si J es singular o casi (la raíz es múltiple o no está aislada) el error de x puede ser del orden de √‖F‖ o mayor. Se miran
 *
 * 1. κ₂(J) = σ_máx/σ_mín por la SVD (J singular si σ_mín ≤ máx(m,n)·ε·σ_máx o κ > 1e8);
 * 2. el cociente ‖F(x − J⁻¹F)‖/‖F(x)‖ de un paso de Newton extra: ≈ ‖F‖ (cuadrático) en una raíz regular y ≈ ¼ en una doble; si es > 0,1 la convergencia no es
 *    cuadrática y la raíz es múltiple o casi (no se mira cuando ‖F‖ está al nivel del redondeo).
 *
 * Si no se certifica: aviso [CodigoAviso.JACOBIANO_SINGULAR], comprobación no superada y NINGÚN error estimado de x. Si se certifica, el error estimado es el
 * paso de Newton ‖J⁻¹F‖∞ (o, con más ecuaciones que incógnitas, la cota ‖F‖₂/σ_mín).
 */
internal object Certificacion {
    private const val EPS = 2.220446049250313E-16

    fun evaluar(ev: Evaluador, x: DoubleArray, fx: DoubleArray, normaF0: Double, ctx: ContextoCalculo): Certificado {
        val m = fx.size
        val n = x.size
        val j = JacobianoCentral.calcular(ev, x, ctx)
            ?: return Certificado(
                listOf(Aviso(CodigoAviso.PRECISION_LIMITADA, "No se pudo evaluar el jacobiano en la solución (F no está definida alrededor): no se puede certificar la raíz.")),
                Comprobacion("jacobiano regular en la solución", false, Double.POSITIVE_INFINITY), null, null, false,
            )
        var smax = 0.0
        var smin = 0.0
        var kappa: Double? = null
        if (minOf(m, n) <= 100) {
            val svd = (SVD.factorizar(j.aValor(), ctx) as? Resultado.Exito)?.valor
            if (svd != null) {
                smax = svd.s[0]
                smin = svd.s[svd.k - 1]
                kappa = if (smin > 0.0) (smax / smin).takeIf { it.isFinite() } else null
            }
        } else {
            smax = Normas.normaInf(j)
            smin = if (m == n && !LU.factorizarDensa(j.copia(), ctx).singular) smax else 0.0
        }
        val singular = smax == 0.0 || smin <= max(m, n) * EPS * smax || (kappa != null && kappa > 1e8)
        val avisos = ArrayList<Aviso>()
        var lenta = false
        var delta: DoubleArray? = null
        if (!singular && m == n) {
            val f = LU.factorizarDensa(j.copia(), ctx)
            if (!f.singular) {
                delta = LU.resolver(f, fx)
                val nF = normaInf(fx)
                val xt = DoubleArray(n) { x[it] - delta[it] }
                val ft = ev.ev(xt)
                if (ft != null && nF > 1e3 * EPS * max(normaF0, 1e-300) && normaInf(ft) > 0.1 * nF) lenta = true
            }
        }
        val certificada = !singular && !lenta
        if (!certificada) {
            avisos.add(
                Aviso(
                    CodigoAviso.JACOBIANO_SINGULAR,
                    if (singular) "El jacobiano en la solución es singular o casi (κ₂ ${kappa?.let { "= ${f3(it)}" } ?: "= ∞"}): el residuo ‖F‖∞ = ${f3(normaInf(fx))} es pequeño pero NO certifica una raíz; el error de x puede ser mucho mayor que el residuo, y la raíz puede ser múltiple o no estar aislada."
                    else "La convergencia no es cuadrática (un paso de Newton extra apenas reduce el residuo): la raíz es múltiple o el jacobiano es casi singular. El residuo ‖F‖∞ = ${f3(normaInf(fx))} es pequeño pero NO certifica una raíz: el error de x puede ser del orden de √‖F‖.",
                ),
            )
        }
        val error = when {
            !certificada -> null
            delta != null -> normaInf(delta).takeIf { it.isFinite() }?.let { d -> ErrorEstimado(d, if (normaInf(x) > 0.0) d / normaInf(x) else null, OrigenError.PASO_SUCESIVO) }
            smin > 0.0 -> (norma2(fx) / smin).takeIf { it.isFinite() }?.let { ErrorEstimado(it, null, OrigenError.COTA_TEORICA) }
            else -> null
        }
        return Certificado(
            avisos,
            Comprobacion("jacobiano regular (κ₂ ≤ 1e8) y convergencia cuadrática del paso de Newton: el residuo pequeño certifica la raíz", certificada, kappa ?: Double.POSITIVE_INFINITY),
            error, kappa, certificada,
        )
    }
}

/** La traza común de los métodos: iteración, ‖F‖∞, longitud del paso y un cuarto dato propio del método (α, μ o Δ). */
internal class TrazaNoLineal(private val cuartaColumna: String) {
    private val filas = ArrayList<DoubleArray>()

    fun anotar(k: Int, normaF: Double, paso: Double, extra: Double) { filas.add(doubleArrayOf(k.toDouble(), normaF, paso, extra)) }

    fun construir(): Traza? {
        if (filas.isEmpty()) return null
        val salto = (filas.size + 399) / 400
        val elegidas = if (salto <= 1) filas else filas.filterIndexed { i, _ -> i % salto == 0 || i == filas.lastIndex }
        return Traza(listOf("iteración", "‖F‖∞", "‖paso‖∞", cuartaColumna), elegidas)
    }
}

/** Cierra un método con éxito: certifica la raíz y arma el resultado común. */
internal fun cerrarExito(
    ev: Evaluador, x: DoubleArray, fx: DoubleArray, normaF0: Double, iteraciones: Int, criterio: CriterioParada, metodo: MetodoId,
    traza: TrazaNoLineal, avisosPrevios: List<Aviso>, ctx: ContextoCalculo,
): Resultado<SolucionNoLineal> {
    val cert = Certificacion.evaluar(ev, x, fx, normaF0, ctx)
    return Resultado.exito(
        SolucionNoLineal(Valor.Vector(x), Valor.Vector(fx), normaInf(fx), cert.condicion, cert.certificada), criterio, metodo,
        errorEstimado = cert.error,
        residuo = Residuo(norma2(fx), normaF0, "‖F(x)‖₂ frente a ‖F(x₀)‖∞"),
        iteraciones = iteraciones, evaluaciones = ev.evaluaciones, avisos = avisosPrevios + cert.avisos, comprobacion = cert.comprobacion, traza = traza.construir(),
    )
}

internal fun noConverge(ev: Evaluador, x: DoubleArray, iteraciones: Int, max: Int, detalle: String, traza: TrazaNoLineal): Resultado<SolucionNoLineal> =
    Resultado.fallo(ErrorNumerico.NoConverge(iteraciones, max, detalle), Valor.Vector(x), iteraciones, ev.evaluaciones, emptyList(), traza.construir())

/** F(x₀) = 0 exacto: el punto inicial ya es una raíz (se certifica igualmente: puede ser múltiple). */
internal fun exacto(ev: Evaluador, x: DoubleArray, fx: DoubleArray, metodo: MetodoId, traza: TrazaNoLineal, ctx: ContextoCalculo): Resultado<SolucionNoLineal> =
    cerrarExito(ev, x, fx, 0.0, 0, CriterioParada.Exacto, metodo, traza, emptyList(), ctx)

/** ¿Está F "rebajada" lo bastante? ‖F‖∞ ≤ tolerancia·‖F(x₀)‖∞. */
internal fun reducido(normaF: Double, normaF0: Double, op: OpcionesNoLineales) = normaF <= op.tolerancia * normaF0

internal const val EPSILON = 2.220446049250313E-16

/** Álgebra pequeña de los métodos: JᵀJ, Jᵀf y el paso regularizado (JᵀJ + μI)δ = −Jᵀf. */
internal object Pasos {
    fun jtj(j: MatrizDensa): MatrizDensa {
        val n = j.columnas
        val a = MatrizDensa(n, n)
        for (p in 0 until n) for (q in p until n) {
            var s = 0.0
            for (r in 0 until j.filas) s += j[r, p] * j[r, q]
            a[p, q] = s
            a[q, p] = s
        }
        return a
    }

    fun jtf(j: MatrizDensa, f: DoubleArray): DoubleArray = DoubleArray(j.columnas) { c ->
        var s = 0.0
        for (r in 0 until j.filas) s += j[r, c] * f[r]
        s
    }

    fun jp(j: MatrizDensa, p: DoubleArray): DoubleArray = DoubleArray(j.filas) { r ->
        var s = 0.0
        for (c in 0 until j.columnas) s += j[r, c] * p[c]
        s
    }

    /** δ con (JᵀJ + μ·I)·δ = −Jᵀf, o `null` si la matriz es singular. */
    fun regularizado(jtj: MatrizDensa, g: DoubleArray, mu: Double, ctx: ContextoCalculo): DoubleArray? {
        val n = jtj.filas
        val a = jtj.copia()
        for (i in 0 until n) a[i, i] += mu
        val f = LU.factorizarDensa(a, ctx)
        if (f.singular) return null
        return LU.resolver(f, DoubleArray(n) { -g[it] })
    }

    /** Búsqueda lineal por retroceso sobre ‖F‖₂ (Armijo con c = 1e-4): devuelve (α, x + αδ, F(x + αδ)) o `null` si α baja de 1e-10. */
    fun retroceso(ev: Evaluador, x: DoubleArray, delta: DoubleArray, phi0: Double): Triple<Double, DoubleArray, DoubleArray>? {
        var alfa = 1.0
        while (alfa >= 1e-10) {
            val xt = DoubleArray(x.size) { x[it] + alfa * delta[it] }
            val ft = ev.ev(xt)
            if (ft != null && norma2(ft) <= (1.0 - 1e-4 * alfa) * phi0) return Triple(alfa, xt, ft)
            alfa *= 0.5
        }
        return null
    }

    /**
     * El método ya no puede mover x (paso por debajo del redondeo, o ningún paso reduce ‖F‖): es éxito (precisión de máquina) solo si el residuo ya bajó
     * mucho (≤ √tolerancia·‖F(x₀)‖∞); si no, es un mínimo local de ‖F‖ que NO es una raíz, y es un fallo.
     */
    fun estancado(
        ev: Evaluador, x: DoubleArray, fx: DoubleArray, normaF0: Double, k: Int, op: OpcionesNoLineales, metodo: MetodoId, traza: TrazaNoLineal,
        avisos: List<Aviso>, motivo: String, ctx: ContextoCalculo,
    ): Resultado<SolucionNoLineal> =
        if (normaInf(fx) <= kotlin.math.sqrt(op.tolerancia) * normaF0) {
            cerrarExito(ev, x, fx, normaF0, k, CriterioParada.PrecisionMaquina, metodo, traza, avisos, ctx)
        } else {
            noConverge(ev, x, k, op.maxIteraciones, "el método se estancó con ‖F‖∞ = ${f3(normaInf(fx))} (el residuo inicial era ${f3(normaF0)}): $motivo", traza)
        }
}
