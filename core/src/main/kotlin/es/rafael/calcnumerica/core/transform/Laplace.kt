package es.rafael.calcnumerica.core.transform

import es.rafael.calcnumerica.core.plataforma.toDouble
import java.lang.Math
import es.rafael.calcnumerica.core.formato.formatearRaiz
import es.rafael.calcnumerica.core.common.AcumuladorNeumaier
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
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Trabajo
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.common.ejecutarProtegido
import es.rafael.calcnumerica.core.quad.LimitesInfinitos
import es.rafael.calcnumerica.core.quad.ParametrosIntegral
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.sin

/** F(s) con s = re + i·im complejo: `[parte real, parte imaginaria]`, o `null` si no está definida en ese punto (polo, desbordamiento, dominio). */
fun interface FuncionDeS {
    fun evaluar(re: Double, im: Double): DoubleArray?
}

/** Lo que dio un método en un punto: el valor, su error estimado y el parámetro usado (M de Talbot o N de Stehfest). */
class ValorPunto(val valor: Double, val error: Double, val parametro: Int)

/**
 * Una transformada de Laplace (directa o inversa) en uno o varios puntos (fase 19L). [abscisas] son las t (inversa) o las s (directa);
 * [valores] los f(t) o F(s), `null` donde el método no da un valor fiable (con su [motivos]); [comparacion] es, en la inversa, el otro método
 * (Stehfest si se calculó con Talbot y al revés) y, en la directa, la misma integral partida en dos tramos.
 */
class TransformadaLaplace(
    val directa: Boolean,
    val metodo: MetodoId,
    val abscisas: DoubleArray,
    val valores: Array<Double?>,
    val errores: Array<Double?>,
    val comparacion: Array<Double?>,
    val motivos: Array<String?>,
    /** M de Talbot o N de Stehfest en cada punto (0 donde no hay valor). */
    val parametros: IntArray,
) : ConSalidas {
    val nombreAbscisa: String get() = if (directa) "s" else "t"
    val nombreValor: String get() = if (directa) "F(s)" else "f(t)"
    val nombreComparacion: String
        get() = when {
            directa -> "comprobación"
            metodo == MetodoId.LAPLACE_TALBOT -> "Stehfest"
            else -> "Talbot"
        }

    /** Las filas completas (sin las de hueco): abscisa, valor, error estimado y, si lo hay en todas, el otro método. */
    fun tabla(): Valor.Tabla {
        val filas = ArrayList<DoubleArray>()
        val conComparacion = valores.indices.all { valores[it] == null || comparacion[it] != null }
        for (i in abscisas.indices) {
            val v = valores[i] ?: continue
            val e = errores[i] ?: 0.0
            filas.add(if (conComparacion) doubleArrayOf(abscisas[i], v, e, comparacion[i]!!) else doubleArrayOf(abscisas[i], v, e))
        }
        val columnas = listOf(nombreAbscisa, nombreValor, "error estimado") + if (conComparacion) listOf(nombreComparacion) else emptyList()
        return Valor.Tabla(columnas, filas)
    }

    override fun salidas(): List<Salida> =
        if (abscisas.size == 1 && valores[0] != null) listOf(Salida(nombreValor, Valor.Escalar(valores[0]!!)))
        else listOf(Salida("tabla", tabla()))

    override fun toString() = "TransformadaLaplace(${if (directa) "directa" else metodo}, ${abscisas.size} puntos)"
}

/**
 * **Transformada de Laplace numérica** (fase 19L).
 *
 * - **Directa**: F(s) = ∫₀^∞ e^(−st)·f(t) dt con la cuadratura de intervalo infinito de la fase 4C (Gauss–Kronrod global tras t = u/(1 − u)). Con
 *   s > 0 se integra en τ = s·t, F(s) = (1/s)·∫₀^∞ e^(−τ)·f(τ/s) dτ, que no depende de la escala de s. Se comprueba partiendo la integral en [0, 1]
 *   y [1, ∞) (en τ): otros nodos, la misma integral.
 * - **Inversa con Talbot** (contorno fijo de Abate y Whitt, «A unified framework for numerically inverting Laplace transforms», *INFORMS J. Comput.*
 *   18, 2006): f(t) ≈ (r/M)·[½·F(r)·e^(rt) + Σₖ₌₁^(M−1) Re(e^(t·sₖ)·F(sₖ)·(1 + i·σₖ))], con r = 2M/(5t), θₖ = kπ/M, sₖ = r·θₖ·(cot θₖ + i) y
 *   σₖ = θₖ + (θₖ·cot θₖ − 1)·cot θₖ. Evalúa F en complejos. M crece (16, 20, … 64) hasta que dos valores seguidos coinciden; la diferencia es el
 *   error estimado. Con un desplazamiento σ el contorno pasa a σ + sₖ (para F con singularidades de parte real positiva: f crece como e^(at)).
 * - **Inversa con Stehfest** (Stehfest, *Comm. ACM* 13, 1970, algoritmo 368): f(t) ≈ (ln 2/t)·Σₖ₌₁^N Vₖ·F(k·ln 2/t), solo con s reales; los Vₖ
 *   alternan y crecen tanto que en doble precisión N ≤ 16. El error estimado es la diferencia entre N y N − 2.
 *
 * El otro método se calcula siempre como comparación. El contorno de Talbot corta el eje real en σ + r: una singularidad de F a la derecha de ese
 * corte, o muy lejos en vertical (una oscilación rápida), queda fuera, y el resultado no la ve; por eso t grande con f oscilante o creciente pide
 * M mayores, y la doble precisión acota hasta dónde se llega (se avisa en la ficha y en la Ayuda).
 */
object Laplace {
    /** Los M de Talbot que se prueban, en orden: el redondeo crece como e^(0,4·M)·ε, así que no se pasa de 64. */
    val M_TALBOT = intArrayOf(16, 20, 24, 28, 32, 40, 48, 56, 64)

    /** Tolerancia relativa de la convergencia en M de Talbot. */
    const val TOLERANCIA_TALBOT = 1e-10

    const val N_STEHFEST = 14
    const val N_MAX_STEHFEST = 16

    /** Como mucho estos puntos en una tabla. */
    const val MAX_PUNTOS = 2000

    /** Stehfest «confirma» a Talbot si difieren en menos de esta fracción del valor (Stehfest rara vez da más de 4 o 5 cifras). */
    const val TOLERANCIA_COMPARACION = 1e-3

    private const val EPS = 2.220446049250313E-16
    private val LN2 = ln(2.0)

    // ---------- Talbot ----------

    /** Talbot con [m] nodos en t: `(valor, Σ|términos|)` (la escala del redondeo), o `null` si F no está definida en algún nodo o desborda. */
    internal fun talbotM(f: FuncionDeS, t: Double, sigma: Double, m: Int, ctx: ContextoCalculo): DoubleArray? {
        val r = 2.0 * m / (5.0 * t)
        val suma = AcumuladorNeumaier()
        var escala = 0.0
        val s0 = sigma + r
        ctx.contarEvaluaciones(m)
        val f0 = f.evaluar(s0, 0.0) ?: return null
        val t0 = 0.5 * exp(s0 * t) * f0[0]
        suma.sumar(t0)
        escala += abs(t0)
        for (k in 1 until m) {
            ctx.punto()
            val th = k * Math.PI / m
            val cot = cos(th) / sin(th)
            val sr = sigma + r * th * cot
            val si = r * th
            val fk = f.evaluar(sr, si) ?: return null
            val e = exp(sr * t)
            val er = e * cos(si * t)
            val ei = e * sin(si * t)
            val wr = er * fk[0] - ei * fk[1]
            val wi = er * fk[1] + ei * fk[0]
            val sk = th + (th * cot - 1.0) * cot
            val termino = wr - sk * wi
            suma.sumar(termino)
            escala += abs(termino)
        }
        val v = r / m * suma.total()
        val a = r / m * escala
        return if (v.isFinite() && a.isFinite()) doubleArrayOf(v, a) else null
    }

    /**
     * f(t) con Talbot, subiendo M hasta que dos valores seguidos coinciden (en [TOLERANCIA_TALBOT] relativa, o en el redondeo 64·ε·Σ|términos|).
     * Devuelve el valor o por qué no lo hay (un salto o un retraso en f: los valores no se estabilizan, o F desborda en el contorno).
     */
    fun talbot(f: FuncionDeS, t: Double, sigma: Double, ctx: ContextoCalculo): Pair<ValorPunto?, String?> {
        var anterior: DoubleArray? = null
        var noDefinida = false
        for (m in M_TALBOT) {
            val actual = talbotM(f, t, sigma, m, ctx)
            if (actual == null) {
                noDefinida = true
                anterior = null
                continue
            }
            val previo = anterior
            if (previo != null) {
                val d = abs(actual[0] - previo[0])
                val tol = max(TOLERANCIA_TALBOT * abs(actual[0]), 64.0 * EPS * max(actual[1], previo[1]))
                if (d <= tol) return ValorPunto(actual[0], max(d, EPS * actual[1]), m) to null
            }
            anterior = actual
        }
        val motivo = if (noDefinida) {
            "F(s) no está definida o desborda en el contorno de Talbot (un factor como e^(−as) crece hacia la izquierda): f(t) puede anularse hasta un retraso o tener un salto cerca de t = ${t.formato()}"
        } else {
            "Talbot no converge en t = ${t.formato()} (con M de ${M_TALBOT.first()} a ${M_TALBOT.last()} los valores no se estabilizan): f(t) puede tener un salto cerca"
        }
        return null to motivo
    }

    // ---------- Stehfest ----------

    /** Los coeficientes V₁…V_N de Stehfest (N par). Son enteros que alternan de signo y crecen como 10^(N/2) aproximadamente. */
    fun coeficientesStehfest(n: Int): DoubleArray {
        require(n >= 2 && n % 2 == 0 && n <= 20) { "N debe ser par entre 2 y 20" }
        val h = n / 2
        val fact = DoubleArray(2 * n + 1).also { it[0] = 1.0; for (i in 1 until it.size) it[i] = it[i - 1] * i }
        return DoubleArray(n) { i ->
            val k = i + 1
            var s = 0.0
            for (j in (k + 1) / 2..minOf(k, h)) {
                s += Math.pow(j.toDouble(), h.toDouble()) * fact[2 * j] / (fact[h - j] * fact[j] * fact[j - 1] * fact[k - j] * fact[2 * j - k])
            }
            if ((h + k) % 2 == 0) s else -s
        }
    }

    /** Stehfest con [n] términos: el valor, o `null` y por qué (F no real o no definida en algún s = k·ln 2/t). */
    internal fun stehfestN(f: FuncionDeS, t: Double, n: Int, ctx: ContextoCalculo): Pair<Double?, String?> {
        val v = coeficientesStehfest(n)
        val a = LN2 / t
        val suma = AcumuladorNeumaier()
        ctx.contarEvaluaciones(n)
        for (k in 1..n) {
            ctx.punto()
            val s = k * a
            val fk = f.evaluar(s, 0.0) ?: return null to "F(s) no está definida en s = ${s.formato()} (Stehfest la evalúa en s = k·ln 2/t, k = 1…$n)"
            if (abs(fk[1]) > 1e-12 * abs(fk[0]) + Double.MIN_VALUE) return null to "F(s) no es real en s = ${s.formato()}: Stehfest solo usa s reales"
            suma.sumar(v[k - 1] * fk[0])
        }
        val r = a * suma.total()
        return if (r.isFinite()) r to null else null to "Stehfest desborda en t = ${t.formato()}"
    }

    /** f(t) con Stehfest de [n] términos; el error estimado es la diferencia con n − 2. */
    fun stehfest(f: FuncionDeS, t: Double, n: Int, ctx: ContextoCalculo): Pair<ValorPunto?, String?> {
        val (v, motivo) = stehfestN(f, t, n, ctx)
        if (v == null) return null to motivo
        val previo = if (n >= 4) stehfestN(f, t, n - 2, ctx).first else null
        return ValorPunto(v, previo?.let { abs(v - it) } ?: abs(v), n) to null
    }

    // ---------- inversa ----------

    private fun validarInversa(ts: DoubleArray, metodo: MetodoId, sigma: Double, n: Int): ErrorNumerico.ParametroInvalido? = when {
        metodo != MetodoId.LAPLACE_TALBOT && metodo != MetodoId.LAPLACE_STEHFEST -> ErrorNumerico.ParametroInvalido("método", "debe ser Talbot o Stehfest")
        ts.isEmpty() -> ErrorNumerico.ParametroInvalido("t", "hace falta al menos un valor")
        ts.size > MAX_PUNTOS -> ErrorNumerico.ParametroInvalido("puntos", "como mucho $MAX_PUNTOS")
        ts.any { !it.isFinite() || it <= 0.0 } -> ErrorNumerico.ParametroInvalido("t", "debe ser mayor que 0 (la inversa se calcula para t > 0)")
        !sigma.isFinite() -> ErrorNumerico.ParametroInvalido("σ", "debe ser un número finito")
        n < 2 || n > N_MAX_STEHFEST || n % 2 != 0 -> ErrorNumerico.ParametroInvalido("N", "debe ser par, de 2 a $N_MAX_STEHFEST (con más términos el redondeo lo estropea en doble precisión)")
        else -> null
    }

    /**
     * f(t) en cada t de [ts] con [metodo] (Talbot o Stehfest con [n] términos) y el otro como comparación. Un punto sin valor fiable queda como hueco
     * con su motivo; si son todos, es un fallo. Con un solo t, el resultado es ese número. Con [sinComparacion] (por qué no se puede usar el otro
     * método: F no analítica para Talbot) no se compara y se avisa.
     */
    fun inversa(
        f: FuncionDeS, ts: DoubleArray, metodo: MetodoId, sigma: Double = 0.0, n: Int = N_STEHFEST, ctx: ContextoCalculo, sinComparacion: String? = null,
    ): Resultado<TransformadaLaplace> = ejecutarProtegido(Trabajo { c -> inversaSinProteger(f, ts, metodo, sigma, n, c, sinComparacion) }, ctx)

    private fun inversaSinProteger(
        f: FuncionDeS, ts: DoubleArray, metodo: MetodoId, sigma: Double, n: Int, ctx: ContextoCalculo, sinComparacion: String?,
    ): Resultado<TransformadaLaplace> {
        validarInversa(ts, metodo, sigma, n)?.let { return Resultado.fallo(it) }
        val inicial = ctx.evaluaciones
        val talbot = metodo == MetodoId.LAPLACE_TALBOT
        val k = ts.size
        val valores = arrayOfNulls<Double>(k)
        val errores = arrayOfNulls<Double>(k)
        val comparacion = arrayOfNulls<Double>(k)
        val motivos = arrayOfNulls<String>(k)
        val parametros = IntArray(k)
        var motivoComparacion: String? = null
        for (i in 0 until k) {
            ctx.progreso(i.toDouble() / k, null)
            val t = ts[i]
            val (p, motivo) = if (talbot) talbot(f, t, sigma, ctx) else stehfest(f, t, n, ctx)
            if (p != null) {
                valores[i] = p.valor
                errores[i] = p.error
                parametros[i] = p.parametro
            } else {
                motivos[i] = motivo
            }
            if (sinComparacion != null) continue
            val (q, mq) = if (talbot) stehfest(f, t, n, ctx) else talbot(f, t, sigma, ctx)
            comparacion[i] = q?.valor
            if (q == null && motivoComparacion == null) motivoComparacion = mq
        }
        val evaluaciones = ctx.evaluaciones - inicial
        val r = TransformadaLaplace(false, metodo, ts.copyOf(), valores, errores, comparacion, motivos, parametros)
        val buenos = valores.indices.filter { valores[it] != null }
        if (buenos.isEmpty()) {
            val m = motivos.first()!!
            return Resultado.fallo(
                if (talbot) ErrorNumerico.NoConverge(M_TALBOT.size, M_TALBOT.size, m) else ErrorNumerico.FuncionNoDefinida(null, m),
                evaluaciones = evaluaciones,
            )
        }
        val avisos = ArrayList<Aviso>()
        val huecos = k - buenos.size
        if (huecos > 0) {
            val sin = motivos.indices.filter { motivos[it] != null }
            avisos.add(
                Aviso(
                    CodigoAviso.GENERAL,
                    "Sin valor en $huecos de $k puntos (t de ${ts[sin.first()].formato()} a ${ts[sin.last()].formato()}): ${motivos[sin.first()]}. Talbot y Stehfest oscilan " +
                        "cerca de un salto, así que no se dan valores ahí",
                ),
            )
        }
        // la comparación: el otro método en los puntos con valor
        var discrepancia = 0.0
        var comparados = 0
        for (i in buenos) {
            val q = comparacion[i] ?: continue
            val v = valores[i]!!
            comparados++
            val escala = max(abs(v), abs(q))
            if (escala > 0.0) discrepancia = max(discrepancia, abs(v - q) / escala)
        }
        val nombreOtro = if (talbot) "Stehfest (N = $n)" else "Talbot"
        val comprobacion = if (comparados > 0) Comprobacion("$nombreOtro, relativa", discrepancia <= TOLERANCIA_COMPARACION, discrepancia) else null
        if (comprobacion != null && !comprobacion.superada) {
            avisos.add(
                Aviso(
                    CodigoAviso.PRECISION_LIMITADA,
                    if (talbot) "Stehfest no confirma el valor (difieren hasta un ${(discrepancia * 100).formatoPorcentaje()} %): es lo esperable si f(t) oscila o tiene un salto, porque " +
                        "Stehfest solo usa s reales y da 4 o 5 cifras en funciones suaves; Talbot convergió en M"
                    else "Talbot y Stehfest difieren hasta un ${(discrepancia * 100).formatoPorcentaje()} %: Stehfest pierde precisión si f(t) oscila o tiene un salto; Talbot suele ser más fiable",
                ),
            )
        }
        if (sinComparacion != null) avisos.add(Aviso(CodigoAviso.GENERAL, "Sin comparación con ${if (talbot) "Stehfest" else "Talbot"}: $sinComparacion"))
        if (comparados == 0 && motivoComparacion != null) avisos.add(Aviso(CodigoAviso.GENERAL, "Sin comparación con ${if (talbot) "Stehfest" else "Talbot"}: $motivoComparacion"))
        val errorMax = buenos.maxOf { errores[it]!! }
        val escala = buenos.maxOf { abs(valores[it]!!) }
        return Resultado.exito(
            r,
            if (talbot) CriterioParada.ToleranciaRelativa(TOLERANCIA_TALBOT) else CriterioParada.MetodoDirecto,
            metodo,
            ErrorEstimado(errorMax, if (escala > 0.0) errorMax / escala else null, if (talbot) OrigenError.DIFERENCIA_ENTRE_MALLAS else OrigenError.PASO_SUCESIVO),
            evaluaciones = evaluaciones,
            avisos = avisos,
            comprobacion = comprobacion,
        )
    }

    // ---------- directa ----------

    private val PARAMETROS = ParametrosIntegral(tolAbs = 0.0, tolRel = 1e-12)

    /** F(s) en un s: el valor y su error estimado, o el fallo de la cuadratura. */
    internal fun directaPunto(f: FuncionEscalar, s: Double, ctx: ContextoCalculo): Pair<ValorPunto?, ErrorNumerico?> {
        val c = if (s > 0.0) s else 1.0
        val g = integrando(f, s, c)
        return when (val r = LimitesInfinitos.integrar(g, 0.0, Double.POSITIVE_INFINITY, PARAMETROS, ctx)) {
            is Resultado.Exito -> ValorPunto(r.valor.valor / c, (r.errorEstimado?.absoluto ?: 0.0) / c, 0) to null
            is Resultado.Fallo -> null to r.error
        }
    }

    /** e^(−s·u/c)·f(u/c): con c = s (s > 0) es e^(−τ)·f(τ/s). Si la exponencial se anula, el integrando es 0 (no se evalúa f donde ya no pesa). */
    private fun integrando(f: FuncionEscalar, s: Double, c: Double) = FuncionEscalar { u ->
        val e = exp(-s * u / c)
        if (e == 0.0) return@FuncionEscalar 0.0
        val v = f.evaluar(u / c)
        // con s < 0, e^(−st) desborda aunque el producto no (e^(−2t)·e^t): se combinan en el exponente
        if (e.isInfinite() && v.isFinite()) (if (v == 0.0) 0.0 else Math.copySign(exp(-s * u / c + ln(abs(v))), v)) else e * v
    }

    /** La misma integral partida en [0, 1] y [1, ∞) (en la variable de integración), con otros nodos: la comprobación de la directa. */
    private fun directaPartida(f: FuncionEscalar, s: Double, ctx: ContextoCalculo): Double? {
        val c = if (s > 0.0) s else 1.0
        val g = integrando(f, s, c)
        val a = LimitesInfinitos.integrar(g, 0.0, 1.0, PARAMETROS, ctx) as? Resultado.Exito ?: return null // Gauss–Kronrod global: admite 1/√t en 0
        val b = LimitesInfinitos.integrar(g, 1.0, Double.POSITIVE_INFINITY, PARAMETROS, ctx) as? Resultado.Exito ?: return null
        return (a.valor.valor + b.valor.valor) / c
    }

    /** F(s) = ∫₀^∞ e^(−st)·f(t) dt en cada s de [ss]; los que no convergen (s por debajo de la abscisa de convergencia) quedan como hueco. */
    fun directa(f: FuncionEscalar, ss: DoubleArray, ctx: ContextoCalculo): Resultado<TransformadaLaplace> =
        ejecutarProtegido(Trabajo { c -> directaSinProteger(f, ss, c) }, ctx)

    private fun directaSinProteger(f: FuncionEscalar, ss: DoubleArray, ctx: ContextoCalculo): Resultado<TransformadaLaplace> {
        when {
            ss.isEmpty() -> return Resultado.fallo(ErrorNumerico.ParametroInvalido("s", "hace falta al menos un valor"))
            ss.size > MAX_PUNTOS -> return Resultado.fallo(ErrorNumerico.ParametroInvalido("puntos", "como mucho $MAX_PUNTOS"))
            ss.any { !it.isFinite() } -> return Resultado.fallo(ErrorNumerico.ParametroInvalido("s", "debe ser un número finito"))
        }
        val inicial = ctx.evaluaciones
        val k = ss.size
        val valores = arrayOfNulls<Double>(k)
        val errores = arrayOfNulls<Double>(k)
        val comparacion = arrayOfNulls<Double>(k)
        val motivos = arrayOfNulls<String>(k)
        var primerError: ErrorNumerico? = null
        for (i in 0 until k) {
            ctx.progreso(i.toDouble() / k, null)
            val (p, e) = directaPunto(f, ss[i], ctx)
            if (p == null) {
                motivos[i] = e!!.mensaje.trimEnd('.')
                if (primerError == null) primerError = e
                continue
            }
            valores[i] = p.valor
            errores[i] = p.error
            comparacion[i] = directaPartida(f, ss[i], ctx)
        }
        val evaluaciones = ctx.evaluaciones - inicial
        val buenos = valores.indices.filter { valores[it] != null }
        if (buenos.isEmpty()) {
            val e = primerError!!
            val detalle = "¿s está por debajo de la abscisa de convergencia? La integral de e^(−st)·f(t) solo converge si s es mayor que el ritmo de crecimiento de f"
            return Resultado.fallo(
                if (e is ErrorNumerico.NoConverge) ErrorNumerico.NoConverge(e.iteraciones, e.maxIteraciones, (e.detalle?.let { "$it; " } ?: "") + detalle) else e,
                evaluaciones = evaluaciones,
            )
        }
        val avisos = ArrayList<Aviso>()
        val huecos = k - buenos.size
        if (huecos > 0) {
            val sin = motivos.indices.filter { motivos[it] != null }
            avisos.add(Aviso(CodigoAviso.GENERAL, "Sin valor en $huecos de $k puntos (s de ${ss[sin.first()].formato()} a ${ss[sin.last()].formato()}): la integral no converge ahí (s por debajo de la abscisa de convergencia, o f no definida)"))
        }
        var discrepancia = 0.0
        var superada = true
        val sinComprobar = buenos.count { comparacion[it] == null }
        if (sinComprobar > 0) {
            superada = false
            avisos.add(Aviso(CodigoAviso.PRECISION_LIMITADA, "La integral partida en dos tramos no converge en $sinComprobar ${if (sinComprobar == 1) "punto" else "puntos"}: ese valor queda sin comprobar"))
        }
        for (i in buenos) {
            val q = comparacion[i] ?: continue
            val v = valores[i]!!
            val d = abs(v - q)
            val escala = max(abs(v), abs(q))
            if (escala > 0.0) discrepancia = max(discrepancia, d / escala)
            if (d > max(1e-8 * escala, 10.0 * errores[i]!!)) superada = false
        }
        val errorMax = buenos.maxOf { errores[it]!! }
        val escala = buenos.maxOf { abs(valores[it]!!) }
        val r = TransformadaLaplace(true, MetodoId.LAPLACE_DIRECTA, ss.copyOf(), valores, errores, comparacion, motivos, IntArray(k))
        return Resultado.exito(
            r, CriterioParada.ToleranciaRelativa(PARAMETROS.tolRel), MetodoId.LAPLACE_DIRECTA,
            ErrorEstimado(errorMax, if (escala > 0.0) errorMax / escala else null, OrigenError.EMBEBIDO),
            evaluaciones = evaluaciones, avisos = avisos,
            comprobacion = Comprobacion("la integral partida en [0, 1] y [1, ∞), relativa", superada, discrepancia),
        )
    }

    // ---------- abscisas ----------

    /** [n] abscisas equiespaciadas de [a] a [b] (n = 1: solo a). */
    fun abscisas(a: Double, b: Double, n: Int): DoubleArray = DoubleArray(n) { i -> if (n == 1) a else if (i == n - 1) b else a + (b - a) * i / (n - 1) }

    private fun Double.formato(): String = if (this == Math.rint(this) && abs(this) < 1e15) toLong().toString() else "%.6g".formatearRaiz(this)

    private fun Double.formatoPorcentaje(): String = "%.2g".formatearRaiz(this).replace('.', ',')
}
