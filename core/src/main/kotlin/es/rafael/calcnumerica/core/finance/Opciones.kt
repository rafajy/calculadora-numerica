package es.rafael.calcnumerica.core.finance

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.Comprobacion
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorEstimado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.OrigenError
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Rng
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import es.rafael.calcnumerica.core.roots.ParametrosRaiz
import es.rafael.calcnumerica.core.roots.Toms748
import es.rafael.calcnumerica.core.stats.Normal
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.sqrt

/** Los datos de una opción sobre una acción sin dividendos: S, K, r (continuo, tanto por uno), σ y T (años); [call] o put; [americana] o europea. */
data class Opcion(val s: Double, val k: Double, val r: Double, val sigma: Double, val t: Double, val call: Boolean, val americana: Boolean)

/** Las griegas de Black–Scholes: Δ, Γ, ν (por unidad de σ), Θ (por año) y ρ (por unidad de r). */
data class Griegas(val delta: Double, val gamma: Double, val vega: Double, val theta: Double, val rho: Double)

/**
 * La opción valorada por los tres métodos: Black–Scholes (cerrado, solo europea), el árbol de Cox–Ross–Rubinstein (europea o americana) con su
 * convergencia, Monte Carlo con antitéticas (europea) con su IC 95 %, y la volatilidad implícita si se dio un precio de mercado.
 */
class ValoracionOpcion internal constructor(
    val opcion: Opcion,
    val blackScholes: Double,
    val griegas: Griegas,
    val arbol: Double,
    val pasos: Int,
    val europeaArbol: Double,
    val convergenciaPasos: IntArray,
    val convergenciaPrecios: DoubleArray,
    val monteCarlo: Double?,
    val errorMonteCarlo: Double?,
    val volatilidadImplicita: Double?,
) : ConSalidas {
    /** El precio de referencia: Black–Scholes si es europea; el árbol si es americana. */
    val precio: Double get() = if (opcion.americana) arbol else blackScholes

    val intervaloMonteCarlo: Pair<Double, Double>? get() = monteCarlo?.let { m -> errorMonteCarlo?.let { e -> (m - 1.959963984540054 * e) to (m + 1.959963984540054 * e) } }

    override fun salidas(): List<Salida> = buildList {
        add(Salida("precio", Valor.Escalar(precio)))
        add(Salida("Black–Scholes (europea)", Valor.Escalar(blackScholes)))
        add(Salida("árbol de Cox–Ross–Rubinstein", Valor.Escalar(arbol)))
        add(Salida("griegas Δ, Γ, ν, Θ, ρ", Valor.Vector(doubleArrayOf(griegas.delta, griegas.gamma, griegas.vega, griegas.theta, griegas.rho))))
        monteCarlo?.let { add(Salida("Monte Carlo (europea)", Valor.Escalar(it))) }
        volatilidadImplicita?.let { add(Salida("volatilidad implícita", Valor.Escalar(it))) }
        add(Salida("convergencia del árbol", Valor.Tabla(listOf("pasos", "precio"), convergenciaPasos.indices.map { doubleArrayOf(convergenciaPasos[it].toDouble(), convergenciaPrecios[it]) })))
    }
}

/**
 * **Valoración de opciones** (fase 26P, PE02; Hull, *Options, Futures and Other Derivatives*, 10.ª ed., cap. 13, 15, 19 y 21):
 * - **Black–Scholes** (*J. Polit. Econ.* 81, 1973): C = S·N(d₁) − K·e^(−rT)·N(d₂), P = K·e^(−rT)·N(−d₂) − S·N(−d₁), con
 *   d₁ = (ln(S/K) + (r + σ²/2)T)/(σ√T) y d₂ = d₁ − σ√T; las griegas cerradas. N por la normal de la 17C.
 * - **Árbol binomial de Cox, Ross y Rubinstein** (*J. Financ. Econ.* 7, 1979): u = e^(σ√Δt), d = 1/u, p = (e^(rΔt) − d)/(u − d); inducción
 *   hacia atrás (O(N²) operaciones, O(N) memoria) con el ejercicio anticipado si es americana.
 * - **Monte Carlo** con **variables antitéticas** (Z y −Z) sobre S_T = S·exp((r − σ²/2)T + σ√T·Z), con la normal del `Rng` (19F): media
 *   descontada y su error típico; solo europeas (Longstaff–Schwartz para americanas queda fuera).
 * - **Volatilidad implícita**: la raíz de BS(σ) = precio de mercado por TOMS 748 (3A) en (0, 10], con las cotas de no arbitraje comprobadas antes.
 */
object Opciones {
    const val MAX_PASOS = 5000
    const val MAX_SIMULACIONES = 2_000_000

    private fun d1(o: Opcion) = (ln(o.s / o.k) + (o.r + o.sigma * o.sigma / 2) * o.t) / (o.sigma * sqrt(o.t))

    /** El precio de Black–Scholes de la europea con los datos de [o] (aunque [o] sea americana). */
    fun blackScholes(o: Opcion): Double {
        val a = d1(o)
        val b = a - o.sigma * sqrt(o.t)
        val desc = o.k * exp(-o.r * o.t)
        return if (o.call) o.s * Normal.cdf(a) - desc * Normal.cdf(b) else desc * Normal.cdf(-b) - o.s * Normal.cdf(-a)
    }

    fun griegas(o: Opcion): Griegas {
        val a = d1(o)
        val b = a - o.sigma * sqrt(o.t)
        val raiz = sqrt(o.t)
        val fi = Normal.densidad(a)
        val desc = o.k * exp(-o.r * o.t)
        val gamma = fi / (o.s * o.sigma * raiz)
        val vega = o.s * fi * raiz
        return if (o.call) Griegas(Normal.cdf(a), gamma, vega, -o.s * fi * o.sigma / (2 * raiz) - o.r * desc * Normal.cdf(b), o.t * desc * Normal.cdf(b))
        else Griegas(Normal.cdf(a) - 1, gamma, vega, -o.s * fi * o.sigma / (2 * raiz) + o.r * desc * Normal.cdf(-b), -o.t * desc * Normal.cdf(-b))
    }

    /** El árbol CRR de [n] pasos; [americana] permite el ejercicio anticipado; null si p sale de (0, 1) (Δt demasiado grande para r y σ). */
    fun arbol(o: Opcion, n: Int, americana: Boolean, ctx: ContextoCalculo): Double? {
        val dt = o.t / n
        val u = exp(o.sigma * sqrt(dt))
        val d = 1 / u
        val crec = exp(o.r * dt)
        val p = (crec - d) / (u - d)
        if (!(p > 0 && p < 1)) return null
        val desc = 1 / crec
        val v = DoubleArray(n + 1)
        // al vencimiento: S·u^j·d^(n−j)
        for (j in 0..n) {
            val sj = o.s * exp(o.sigma * sqrt(dt) * (2 * j - n))
            v[j] = if (o.call) max(sj - o.k, 0.0) else max(o.k - sj, 0.0)
        }
        for (paso in n - 1 downTo 0) {
            if (paso % 64 == 0) ctx.punto()
            for (j in 0..paso) {
                var x = desc * (p * v[j + 1] + (1 - p) * v[j])
                if (americana) {
                    val sj = o.s * exp(o.sigma * sqrt(dt) * (2 * j - paso))
                    x = max(x, if (o.call) sj - o.k else o.k - sj)
                }
                v[j] = x
            }
        }
        ctx.contarEvaluaciones(n * (n + 1) / 2)
        return v[0]
    }

    private fun validar(o: Opcion): ErrorNumerico? = when {
        !(o.s > 0) || !o.s.isFinite() -> ErrorNumerico.ParametroInvalido("S", "el precio de la acción debe ser positivo")
        !(o.k > 0) || !o.k.isFinite() -> ErrorNumerico.ParametroInvalido("K", "el precio de ejercicio debe ser positivo")
        !o.r.isFinite() || abs(o.r) > 1 -> ErrorNumerico.ParametroInvalido("r", "el tipo de interés debe estar entre −100 % y 100 %")
        !(o.sigma > 0) || o.sigma > 5 -> ErrorNumerico.ParametroInvalido("σ", "la volatilidad debe estar entre 0 y 500 %")
        !(o.t > 0) || o.t > 100 -> ErrorNumerico.ParametroInvalido("T", "el vencimiento debe estar entre 0 y 100 años")
        else -> null
    }

    /** La volatilidad que hace BS(σ) = [precio]; null si el precio viola las cotas de no arbitraje. */
    fun volatilidadImplicita(o: Opcion, precio: Double, ctx: ContextoCalculo): Double? {
        val desc = o.k * exp(-o.r * o.t)
        val (lo, hi) = if (o.call) max(o.s - desc, 0.0) to o.s else max(desc - o.s, 0.0) to desc
        if (!(precio > lo && precio < hi)) return null
        val f = FuncionEscalar { s -> blackScholes(o.copy(sigma = s)) - precio }
        val a = 1e-9
        val b = 10.0
        if (f.evaluar(a) > 0 || f.evaluar(b) < 0) return null
        val r = Toms748.resolver(f, a, b, ParametrosRaiz(tolAbs = 1e-15, tolRel = 1e-14, maxIter = 200), ctx)
        return (r as? Resultado.Exito)?.valor?.x
    }

    /**
     * Valora [o] con el árbol de [pasos], [simulaciones] pares antitéticos de Monte Carlo con la [semilla] (0: sin Monte Carlo) y, si se da,
     * la volatilidad implícita del [precioMercado].
     */
    fun valorar(o: Opcion, pasos: Int, simulaciones: Int, semilla: Long, precioMercado: Double?, ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados)): Resultado<ValoracionOpcion> {
        validar(o)?.let { return Resultado.fallo(it) }
        if (pasos !in 1..MAX_PASOS) return Resultado.fallo(ErrorNumerico.ParametroInvalido("pasos", "entre 1 y $MAX_PASOS"))
        if (simulaciones !in 0..MAX_SIMULACIONES) return Resultado.fallo(ErrorNumerico.ParametroInvalido("simulaciones", "entre 0 y $MAX_SIMULACIONES"))
        if (precioMercado != null && !(precioMercado > 0)) return Resultado.fallo(ErrorNumerico.ParametroInvalido("precio de mercado", "debe ser positivo"))
        val bs = blackScholes(o)
        val g = griegas(o)
        val arbol = arbol(o, pasos, o.americana, ctx) ?: return Resultado.fallo(ErrorNumerico.ParametroInvalido("pasos", "con tan pocos pasos la probabilidad del árbol sale de (0, 1): aumente los pasos"))
        val europea = if (o.americana) arbol(o, pasos, false, ctx)!! else arbol
        // convergencia: 10, 20, 50, 100, … hasta los pasos pedidos
        val ns = listOf(10, 20, 50, 100, 200, 500, 1000, 2000, 5000).filter { it < pasos } + pasos
        val cs = ns.map { arbol(o, it, o.americana, ctx) ?: Double.NaN }
        val nsV = ns.filterIndexed { i, _ -> cs[i].isFinite() }.toIntArray()
        val csV = cs.filter { it.isFinite() }.toDoubleArray()
        // Monte Carlo antitético (europea)
        var mc: Double? = null
        var emc: Double? = null
        if (simulaciones > 0) {
            val rng = Rng(semilla)
            val deriva = (o.r - o.sigma * o.sigma / 2) * o.t
            val vol = o.sigma * sqrt(o.t)
            var suma = 0.0
            var suma2 = 0.0
            for (i in 0 until simulaciones) {
                if (i % 4096 == 0) ctx.punto()
                val z = rng.siguienteNormal()
                val s1 = o.s * exp(deriva + vol * z)
                val s2 = o.s * exp(deriva - vol * z)
                val pago = 0.5 * (if (o.call) max(s1 - o.k, 0.0) + max(s2 - o.k, 0.0) else max(o.k - s1, 0.0) + max(o.k - s2, 0.0))
                suma += pago
                suma2 += pago * pago
            }
            ctx.contarEvaluaciones(2 * simulaciones)
            val media = suma / simulaciones
            val varianza = max(suma2 / simulaciones - media * media, 0.0) * simulaciones / max(simulaciones - 1, 1)
            val desc = exp(-o.r * o.t)
            mc = desc * media
            emc = desc * sqrt(varianza / simulaciones)
        }
        val vi = precioMercado?.let { volatilidadImplicita(o.copy(americana = false), it, ctx) }
        val avisos = ArrayList<Aviso>()
        avisos.add(Aviso(CodigoAviso.GENERAL, "Modelo teórico (Black–Scholes: volatilidad y tipo constantes, sin costes ni dividendos); no es asesoramiento financiero."))
        if (precioMercado != null && vi == null) avisos.add(Aviso(CodigoAviso.GENERAL, "El precio de mercado viola las cotas de no arbitraje (o exige σ > 1000 %): no hay volatilidad implícita."))
        if (o.americana) avisos.add(Aviso(CodigoAviso.GENERAL, "Americana: el precio es el del árbol; Black–Scholes y Monte Carlo valoran la europea equivalente (sin ejercicio anticipado)."))
        // comprobación: el árbol europeo frente a Black–Scholes (error O(1/N))
        val err = abs(europea - bs)
        val cota = 2 * o.s * o.sigma * sqrt(o.t) / pasos + 1e-12 * o.s
        return Resultado.exito(
            ValoracionOpcion(o, bs, g, arbol, pasos, europea, nsV, csV, mc, emc, vi),
            CriterioParada.MetodoDirecto, MetodoId.FIN_OPCIONES,
            errorEstimado = if (o.americana) ErrorEstimado(abs(csV.last() - (csV.getOrNull(csV.size - 2) ?: csV.last())), null, OrigenError.DIFERENCIA_ENTRE_MALLAS) else null,
            avisos = avisos,
            comprobacion = Comprobacion("el árbol europeo de $pasos pasos coincide con Black–Scholes dentro de 2·S·σ·√T/N", err <= cota, err),
        )
    }
}
