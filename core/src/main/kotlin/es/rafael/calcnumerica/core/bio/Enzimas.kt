package es.rafael.calcnumerica.core.bio

import es.rafael.calcnumerica.core.plataforma.toDouble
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
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.interp.AjusteNoLineal
import es.rafael.calcnumerica.core.interp.DistribucionT
import es.rafael.calcnumerica.core.interp.ModeloParametrico
import es.rafael.calcnumerica.core.interp.OpcionesAjuste
import es.rafael.calcnumerica.core.interp.ResultadoAjuste
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sqrt

/** Los modelos de velocidad enzimática: sus parámetros (todos positivos) y si usan la concentración de inhibidor [I]. */
enum class ModeloEnzima(val nombres: List<String>, val conInhibidor: Boolean) {
    /** v = Vmax·S/(Km + S). */
    MICHAELIS_MENTEN(listOf("Vmax", "Km"), false),

    /** v = Vmax·S/(Km(1 + I/Ki) + S): el inhibidor compite por el sitio activo (sube el Km aparente). */
    COMPETITIVA(listOf("Vmax", "Km", "Ki"), true),

    /** v = Vmax·S/((Km + S)(1 + I/Ki)): no competitiva pura (baja la Vmax aparente). */
    NO_COMPETITIVA(listOf("Vmax", "Km", "Ki"), true),

    /** v = Vmax·S/(Km + S(1 + I/Ki)): el inhibidor se une al complejo ES (bajan Vmax y Km aparentes). */
    ACOMPETITIVA(listOf("Vmax", "Km", "Ki"), true),

    /** v = Vmax·Sⁿ/(K₀,₅ⁿ + Sⁿ): cooperatividad (n > 1 positiva). */
    HILL(listOf("Vmax", "K0.5", "n"), false),
}

/**
 * El ajuste de un modelo enzimático: los [parametros] (en el orden de [ModeloEnzima.nombres]) con sus errores estándar e [intervalos] (al
 * [nivel]), la suma de cuadrados, R², los datos y los ajustados. Con Michaelis–Menten, también las estimaciones linealizadas (Vmax, Km) de
 * [lineweaverBurk] y [eadieHofstee] (null si los datos no las permiten).
 */
class AjusteEnzima internal constructor(
    val modelo: ModeloEnzima,
    parametros: DoubleArray,
    val errores: DoubleArray?,
    val intervalos: List<Pair<Double, Double>>?,
    val nivel: Double,
    val sumaCuadrados: Double,
    val r2: Double?,
    val gradosLibertad: Int,
    s: DoubleArray,
    v: DoubleArray,
    i: DoubleArray?,
    ajustados: DoubleArray,
    lineweaverBurk: DoubleArray?,
    eadieHofstee: DoubleArray?,
) : ConSalidas {
    private val p = parametros.copyOf()
    private val ss = s.copyOf()
    private val vs = v.copyOf()
    private val ii = i?.copyOf()
    private val yh = ajustados.copyOf()
    private val lb = lineweaverBurk?.copyOf()
    private val eh = eadieHofstee?.copyOf()
    val parametros: DoubleArray get() = p.copyOf()
    val s: DoubleArray get() = ss.copyOf()
    val v: DoubleArray get() = vs.copyOf()
    val i: DoubleArray? get() = ii?.copyOf()
    val ajustados: DoubleArray get() = yh.copyOf()
    val lineweaverBurk: DoubleArray? get() = lb?.copyOf()
    val eadieHofstee: DoubleArray? get() = eh?.copyOf()

    override fun salidas(): List<Salida> = buildList {
        add(Salida("parámetros (${modelo.nombres.joinToString(", ")})", Valor.Vector(p)))
        if (intervalos != null) add(Salida("IC ${(nivel * 100).toInt()} %", Valor.Tabla(listOf("parámetro", "valor", "inf", "sup"), p.indices.map { k -> doubleArrayOf(k + 1.0, p[k], intervalos[k].first, intervalos[k].second) })))
        lb?.let { add(Salida("Lineweaver–Burk (Vmax, Km)", Valor.Vector(it))) }
        eh?.let { add(Salida("Eadie–Hofstee (Vmax, Km)", Valor.Vector(it))) }
        val columnas = if (ii != null) listOf("S", "I", "v", "ajuste") else listOf("S", "v", "ajuste")
        add(Salida("datos y ajuste", Valor.Tabla(columnas, ss.indices.map { k -> if (ii != null) doubleArrayOf(ss[k], ii[k], vs[k], yh[k]) else doubleArrayOf(ss[k], vs[k], yh[k]) })))
    }
}

/**
 * El ajuste de una curva dosis-respuesta logística de 4 parámetros: [parametros] = (mínimo, máximo, EC50, pendiente de Hill h). [creciente]:
 * h > 0 (EC50); si no, la respuesta baja con la dosis y la EC50 es una IC50.
 */
class AjusteDosis internal constructor(
    parametros: DoubleArray,
    val errores: DoubleArray?,
    val intervalos: List<Pair<Double, Double>>?,
    val nivel: Double,
    val sumaCuadrados: Double,
    val r2: Double?,
    dosis: DoubleArray,
    respuesta: DoubleArray,
    ajustados: DoubleArray,
) : ConSalidas {
    private val p = parametros.copyOf()
    private val xs = dosis.copyOf()
    private val ys = respuesta.copyOf()
    private val yh = ajustados.copyOf()
    val parametros: DoubleArray get() = p.copyOf()
    val dosis: DoubleArray get() = xs.copyOf()
    val respuesta: DoubleArray get() = ys.copyOf()
    val ajustados: DoubleArray get() = yh.copyOf()
    val creciente: Boolean get() = p[3] > 0

    override fun salidas(): List<Salida> = buildList {
        add(Salida(if (creciente) "EC50" else "IC50", Valor.Escalar(p[2])))
        add(Salida("parámetros (mínimo, máximo, EC50, h)", Valor.Vector(p)))
        if (intervalos != null) add(Salida("IC ${(nivel * 100).toInt()} %", Valor.Tabla(listOf("parámetro", "valor", "inf", "sup"), p.indices.map { k -> doubleArrayOf(k + 1.0, p[k], intervalos[k].first, intervalos[k].second) })))
        add(Salida("datos y ajuste", Valor.Tabla(listOf("dosis", "respuesta", "ajuste"), xs.indices.map { doubleArrayOf(xs[it], ys[it], yh[it]) })))
    }
}

/**
 * **Cinética enzimática y dosis-respuesta** (fase 26C, PB03; Cornish-Bowden, *Fundamentals of Enzyme Kinetics*, 4.ª ed., 2012, cap. 2, 4 y 6;
 * Motulsky y Christopoulos, *Fitting Models to Biological Data*, 2004):
 * - **Ajuste directo** por el Levenberg–Marquardt de la 9B con los parámetros positivos en escala logarítmica (nunca salen negativos y el
 *   intervalo es asimétrico, como corresponde), varios arranques y el IC t de Student. Las réplicas se usan tal cual, sin promediar.
 * - **Linealizaciones** (solo para comparar): Lineweaver–Burk, 1/v = (Km/Vmax)(1/S) + 1/Vmax, y Eadie–Hofstee, v = Vmax − Km·v/S, por
 *   mínimos cuadrados lineales. Deforman el error: Lineweaver–Burk da muchísimo peso a las velocidades pequeñas (1/v grande), por eso el
 *   ajuste directo es el que se recomienda.
 * - **Dosis-respuesta**: logística de 4 parámetros y = mín + (máx − mín)/(1 + (EC50/x)^h), con log EC50 como parámetro.
 */
object Enzimas {
    const val MAX_PUNTOS = 2000

    /** La velocidad del modelo [m] con parámetros [p] en [s] (con inhibidor [i]). */
    fun velocidad(m: ModeloEnzima, p: DoubleArray, s: Double, i: Double = 0.0): Double = when (m) {
        ModeloEnzima.MICHAELIS_MENTEN -> p[0] * s / (p[1] + s)
        ModeloEnzima.COMPETITIVA -> p[0] * s / (p[1] * (1 + i / p[2]) + s)
        ModeloEnzima.NO_COMPETITIVA -> p[0] * s / ((p[1] + s) * (1 + i / p[2]))
        ModeloEnzima.ACOMPETITIVA -> p[0] * s / (p[1] + s * (1 + i / p[2]))
        ModeloEnzima.HILL -> if (s <= 0) 0.0 else p[0] / (1 + (p[1] / s).pow(p[2]))
    }

    /** La logística de 4 parámetros p = (mín, máx, EC50, h) en la dosis [x] > 0. */
    fun logistica4(p: DoubleArray, x: Double): Double = p[0] + (p[1] - p[0]) / (1 + (p[2] / x).pow(p[3]))

    private fun mediana(x: DoubleArray): Double = x.sorted().let { o -> if (o.size % 2 == 1) o[o.size / 2] else (o[o.size / 2 - 1] + o[o.size / 2]) / 2 }

    /** Mínimos cuadrados de y = a + b·x: (a, b), o null si los x no varían. */
    private fun recta(x: DoubleArray, y: DoubleArray): Pair<Double, Double>? {
        if (x.size < 2) return null
        val mx = x.average()
        val my = y.average()
        var sxx = 0.0
        var sxy = 0.0
        for (k in x.indices) { sxx += (x[k] - mx) * (x[k] - mx); sxy += (x[k] - mx) * (y[k] - my) }
        if (!(sxx > 0)) return null
        val b = sxy / sxx
        return (my - b * mx) to b
    }

    /** Lineweaver–Burk: (Vmax, Km) de la recta 1/v frente a 1/S (solo S, v > 0); null si no es válida (intercepto o pendiente ≤ 0). */
    fun lineweaverBurk(s: DoubleArray, v: DoubleArray): DoubleArray? {
        val k = s.indices.filter { s[it] > 0 && v[it] > 0 }
        val (a, b) = recta(DoubleArray(k.size) { 1 / s[k[it]] }, DoubleArray(k.size) { 1 / v[k[it]] }) ?: return null
        if (!(a > 0 && b > 0)) return null
        return doubleArrayOf(1 / a, b / a)
    }

    /** Eadie–Hofstee: (Vmax, Km) de la recta v frente a v/S (Vmax es el intercepto y −Km la pendiente); null si no es válida. */
    fun eadieHofstee(s: DoubleArray, v: DoubleArray): DoubleArray? {
        val k = s.indices.filter { s[it] > 0 && v[it] > 0 }
        val (a, b) = recta(DoubleArray(k.size) { v[k[it]] / s[k[it]] }, DoubleArray(k.size) { v[k[it]] }) ?: return null
        if (!(a > 0 && b < 0)) return null
        return doubleArrayOf(a, -b)
    }

    private class Ajuste(val r: ResultadoAjuste, val rss: Double)

    /** El mejor de varios arranques (por suma de cuadrados); los índices de los puntos hacen de abscisa y el modelo busca S e I por índice. */
    private fun mejor(modelo: ModeloParametrico, nombres: List<String>, arranques: List<DoubleArray>, y: DoubleArray, ctx: ContextoCalculo): Pair<Ajuste?, String?> {
        val x = DoubleArray(y.size) { it.toDouble() }
        var mejor: Ajuste? = null
        var ultimo: String? = null
        val suelo = 1e-28 * y.sumOf { it * it }
        for (q0 in arranques) {
            ctx.punto()
            when (val r = AjusteNoLineal.ajustar("v", modelo, nombres, q0, x, y, opciones = OpcionesAjuste(1e-13, 500), ctx = ctx)) {
                is Resultado.Exito -> {
                    val rss = r.valor.residuos.sumOf { it * it }
                    if (mejor == null || rss < mejor.rss) mejor = Ajuste(r.valor, rss)
                    if (rss <= suelo) break
                }
                is Resultado.Fallo -> ultimo = r.error.mensaje
            }
        }
        return mejor to ultimo
    }

    /** Errores e IC en la escala natural: los parámetros marcados en [logaritmicos] se ajustaron como ln p. */
    private fun intervalos(q: DoubleArray, se: DoubleArray?, dof: Int, nivel: Double, logaritmicos: BooleanArray): Pair<DoubleArray?, List<Pair<Double, Double>>?> {
        if (se == null || dof <= 0) return null to null
        val t = DistribucionT.cuantil(0.5 + nivel / 2, dof.toDouble())
        val errores = DoubleArray(q.size) { if (logaritmicos[it]) exp(q[it]) * se[it] else se[it] }
        val ic = List(q.size) { k -> if (logaritmicos[k]) exp(q[k] - t * se[k]) to exp(q[k] + t * se[k]) else (q[k] - t * se[k]) to (q[k] + t * se[k]) }
        if (errores.any { !it.isFinite() } || ic.any { !it.first.isFinite() || !it.second.isFinite() }) return null to null
        return errores to ic
    }

    /**
     * Comprobación de mínimo local: mover cada parámetro un 0,01 % (en los dos sentidos) no reduce la suma de cuadrados más que el redondeo.
     * La discrepancia es la mayor reducción relativa encontrada.
     */
    private fun comprobarMinimo(rss: (DoubleArray) -> Double, p: DoubleArray): Comprobacion {
        val base = rss(p)
        var peor = 0.0
        for (k in p.indices) for (signo in doubleArrayOf(-1.0, 1.0)) {
            val q = p.copyOf()
            q[k] = p[k] * (1 + signo * 1e-4) + if (p[k] == 0.0) signo * 1e-12 else 0.0
            val r = rss(q)
            if (r.isFinite()) peor = max(peor, (base - r) / max(base, Double.MIN_VALUE))
        }
        return Comprobacion("mover cada parámetro un 0,01 % no reduce la suma de cuadrados (mínimo local)", peor <= 1e-6, peor)
    }

    private fun validar(x: DoubleArray, y: DoubleArray, nx: String, minimo: Int): ErrorNumerico? {
        if (x.size != y.size) return ErrorNumerico.ParametroInvalido("datos", "hace falta una velocidad por cada $nx")
        if (x.size < minimo) return ErrorNumerico.ParametroInvalido("datos", "hacen falta al menos $minimo puntos")
        if (x.size > MAX_PUNTOS) return ErrorNumerico.ParametroInvalido("datos", "como mucho $MAX_PUNTOS puntos")
        for (k in x.indices) if (!x[k].isFinite() || !y[k].isFinite()) return ErrorNumerico.ParametroInvalido("datos", "el punto ${k + 1} no es finito")
        return null
    }

    /**
     * Ajuste directo del modelo [m] a las velocidades [v] medidas a los sustratos [s] (y con los inhibidores [i] si el modelo los usa). Todos
     * los parámetros son positivos y se ajustan en escala logarítmica; con Michaelis–Menten se dan además las dos linealizaciones.
     */
    fun ajustar(m: ModeloEnzima, s: DoubleArray, v: DoubleArray, i: DoubleArray?, nivel: Double = 0.95, ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados)): Resultado<AjusteEnzima> {
        val np = m.nombres.size
        validar(s, v, "S", np + 1)?.let { return Resultado.fallo(it) }
        for (k in s.indices) if (s[k] < 0) return Resultado.fallo(ErrorNumerico.ParametroInvalido("S", "las concentraciones de sustrato deben ser ≥ 0 (punto ${k + 1})"))
        if (s.count { it > 0 } < 2) return Resultado.fallo(ErrorNumerico.ParametroInvalido("S", "hacen falta al menos dos concentraciones de sustrato positivas"))
        val inh = if (m.conInhibidor) {
            if (i == null || i.size != s.size) return Resultado.fallo(ErrorNumerico.ParametroInvalido("I", "este modelo necesita la concentración de inhibidor de cada punto"))
            for (k in i.indices) if (!(i[k] >= 0 && i[k].isFinite())) return Resultado.fallo(ErrorNumerico.ParametroInvalido("I", "las concentraciones de inhibidor deben ser ≥ 0 (punto ${k + 1})"))
            if (i.none { it > 0 }) return Resultado.fallo(ErrorNumerico.ParametroInvalido("I", "sin ninguna medida con inhibidor ([I] > 0) no se puede determinar Ki"))
            i.copyOf()
        } else null
        if (!(nivel > 0 && nivel < 1)) return Resultado.fallo(ErrorNumerico.ParametroInvalido("nivel", "entre 0 y 1"))
        if (v.none { it > 0 }) return Resultado.fallo(ErrorNumerico.ParametroInvalido("v", "hace falta alguna velocidad positiva"))
        val modelo = ModeloParametrico { x, q ->
            val k = x.toInt()
            velocidad(m, DoubleArray(q.size) { exp(q[it]) }, s[k], inh?.get(k) ?: 0.0)
        }
        // arranques: Lineweaver–Burk si da valores válidos y si no Vmax ≈ 1,1·máx v y Km ≈ mediana de S; varias escalas de Km (y de n)
        val sinInh = s.indices.filter { inh == null || inh[it] == 0.0 }
        val lbInicio = lineweaverBurk(DoubleArray(sinInh.size) { s[sinInh[it]] }, DoubleArray(sinInh.size) { v[sinInh[it]] })
        val vmax0 = lbInicio?.get(0)?.takeIf { it < 100 * v.max() } ?: (1.1 * v.max())
        val km0 = lbInicio?.get(1)?.takeIf { it < 100 * s.max() } ?: mediana(s.filter { it > 0 }.toDoubleArray())
        val ki0 = inh?.let { mediana(it.filter { x -> x > 0 }.toDoubleArray()) } ?: 1.0
        val arranques = buildList {
            for (f in doubleArrayOf(1.0, 0.3, 3.0)) for (n in if (m == ModeloEnzima.HILL) doubleArrayOf(1.0, 2.0, 0.6) else doubleArrayOf(1.0)) {
                add(when (np) {
                    2 -> doubleArrayOf(ln(vmax0), ln(km0 * f))
                    else -> doubleArrayOf(ln(vmax0), ln(km0 * f), ln(if (m == ModeloEnzima.HILL) n else ki0 * f))
                })
            }
        }
        val (a, motivo) = mejor(modelo, m.nombres.map { "ln$it" }, arranques, v, ctx)
        if (a == null) return Resultado.fallo(ErrorNumerico.NoConverge(0, 0, "no se pudo ajustar el modelo: ${motivo ?: "sin convergencia"}"))
        val q = a.r.coeficientes
        val p = DoubleArray(np) { exp(q[it]) }
        val (errores, ic) = intervalos(q, a.r.erroresEstandar, a.r.gradosLibertad, nivel, BooleanArray(np) { true })
        val ajustados = DoubleArray(s.size) { velocidad(m, p, s[it], inh?.get(it) ?: 0.0) }
        val avisos = ArrayList<Aviso>()
        avisos.add(Aviso(CodigoAviso.MINIMO_LOCAL_CANDIDATO, "el ajuste es un mínimo local de la suma de cuadrados desde varios arranques"))
        if (ic == null) avisos.add(Aviso(CodigoAviso.GENERAL, "sin grados de libertad o con parámetros no determinados por los datos, no hay intervalos de confianza"))
        if (p[1] > 2 * s.max()) avisos.add(Aviso(CodigoAviso.PRECISION_LIMITADA, "el Km ajustado supera el doble del mayor sustrato medido: los datos no llegan a la saturación y Vmax y Km quedan mal determinados"))
        val lb = if (m == ModeloEnzima.MICHAELIS_MENTEN) lineweaverBurk(s, v) else null
        val eh = if (m == ModeloEnzima.MICHAELIS_MENTEN) eadieHofstee(s, v) else null
        val rss = { pp: DoubleArray -> s.indices.sumOf { k -> (v[k] - velocidad(m, pp, s[k], inh?.get(k) ?: 0.0)).let { it * it } } }
        return Resultado.exito(
            AjusteEnzima(m, p, errores, ic, nivel, a.rss, a.r.r2, a.r.gradosLibertad, s, v, inh, ajustados, lb, eh),
            CriterioParada.ToleranciaRelativa(1e-13), MetodoId.BIO_ENZIMA, iteraciones = a.r.iteraciones, avisos = avisos, comprobacion = comprobarMinimo(rss, p),
        )
    }

    /**
     * Ajuste de la logística de 4 parámetros a las respuestas [y] a las dosis [x] > 0: mínimo y máximo libres, EC50 > 0 (en escala logarítmica)
     * y la pendiente de Hill h con signo (h < 0: respuesta decreciente, IC50).
     */
    fun dosisRespuesta(x: DoubleArray, y: DoubleArray, nivel: Double = 0.95, ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados)): Resultado<AjusteDosis> {
        validar(x, y, "dosis", 5)?.let { return Resultado.fallo(it) }
        for (k in x.indices) if (!(x[k] > 0)) return Resultado.fallo(ErrorNumerico.ParametroInvalido("dosis", "las dosis deben ser positivas (punto ${k + 1}): la curva usa log(dosis)"))
        if (x.distinct().size < 4) return Resultado.fallo(ErrorNumerico.ParametroInvalido("dosis", "hacen falta al menos 4 dosis distintas para 4 parámetros"))
        if (!(nivel > 0 && nivel < 1)) return Resultado.fallo(ErrorNumerico.ParametroInvalido("nivel", "entre 0 y 1"))
        val rango = y.max() - y.min()
        if (!(rango > 0)) return Resultado.fallo(ErrorNumerico.ProblemaIncompatible("la respuesta no cambia con la dosis: no hay curva que ajustar"))
        val lx = DoubleArray(x.size) { ln(x[it]) }
        val sube = (recta(lx, y)?.second ?: 1.0) >= 0
        val modelo = ModeloParametrico { t, q -> logistica4(doubleArrayOf(q[0], q[1], exp(q[2]), q[3]), x[t.toInt()]) }
        val bajo = y.min()
        val alto = y.max()
        val centro = exp(lx.average())
        val arranques = buildList {
            for (f in doubleArrayOf(1.0, 0.1, 10.0)) for (h in doubleArrayOf(1.0, 2.0, 0.5)) {
                add(if (sube) doubleArrayOf(bajo, alto, ln(centro * f), h) else doubleArrayOf(bajo, alto, ln(centro * f), -h))
            }
        }
        val (a, motivo) = mejor(modelo, listOf("mín", "máx", "lnEC50", "h"), arranques, y, ctx)
        if (a == null) return Resultado.fallo(ErrorNumerico.NoConverge(0, 0, "no se pudo ajustar la curva: ${motivo ?: "sin convergencia"}"))
        val q = a.r.coeficientes
        val p = doubleArrayOf(q[0], q[1], exp(q[2]), q[3])
        val (errores, ic) = intervalos(q, a.r.erroresEstandar, a.r.gradosLibertad, nivel, booleanArrayOf(false, false, true, false))
        val avisos = ArrayList<Aviso>()
        avisos.add(Aviso(CodigoAviso.MINIMO_LOCAL_CANDIDATO, "el ajuste es un mínimo local de la suma de cuadrados desde varios arranques"))
        if (p[2] < x.min() || p[2] > x.max()) avisos.add(Aviso(CodigoAviso.PRECISION_LIMITADA, "la EC50 cae fuera de las dosis medidas: es una extrapolación"))
        if (ic == null) avisos.add(Aviso(CodigoAviso.GENERAL, "sin grados de libertad o con parámetros no determinados por los datos, no hay intervalos de confianza"))
        if (abs(p[3]) > 20) avisos.add(Aviso(CodigoAviso.PRECISION_LIMITADA, "la pendiente es casi vertical: los datos no muestran la transición y la EC50 queda poco determinada"))
        val rss = { pp: DoubleArray -> x.indices.sumOf { k -> (y[k] - logistica4(pp, x[k])).let { it * it } } }
        val ajustados = DoubleArray(x.size) { logistica4(p, x[it]) }
        return Resultado.exito(
            AjusteDosis(p, errores, ic, nivel, a.rss, a.r.r2, x, y, ajustados),
            CriterioParada.ToleranciaRelativa(1e-13), MetodoId.BIO_DOSIS_RESPUESTA, iteraciones = a.r.iteraciones, avisos = avisos, comprobacion = comprobarMinimo(rss, p),
        )
    }

    /** Raíz cuadrada media de los residuos (para mostrar). */
    fun rms(sumaCuadrados: Double, n: Int): Double = sqrt(sumaCuadrados / n)
}
