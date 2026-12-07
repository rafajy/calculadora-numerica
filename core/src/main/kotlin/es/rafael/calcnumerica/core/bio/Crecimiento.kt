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
import es.rafael.calcnumerica.core.ode.Integrador
import es.rafael.calcnumerica.core.ode.OpcionesEdo
import es.rafael.calcnumerica.core.ode.SistemaEdo
import kotlin.math.E
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** Los cuatro modelos de crecimiento, con el número de parámetros (N₀, r, K, ν). */
enum class ModeloCrecimiento(val numParametros: Int) { EXPONENCIAL(2), LOGISTICO(3), GOMPERTZ(3), RICHARDS(4) }

/** N₀ (en t = t₀), la tasa r, la capacidad de carga K (no en el exponencial) y la forma ν de Richards. */
data class ParametrosCrecimiento(val n0: Double, val r: Double, val k: Double? = null, val nu: Double? = null)

/**
 * La curva de un modelo en la simulación: N(t), dN/dt y la tasa per cápita; [discrepanciaEdo] = máx|N_EDO − N|/máx|N| frente a la EDO integrada
 * con RK45; [duplicacion] = ln 2 / (tasa per cápita en N₀) y, si la hay después de t₀, la inflexión ([inflexionT], [inflexionN]).
 */
class CurvaCrecimiento internal constructor(
    val modelo: ModeloCrecimiento,
    val n: DoubleArray,
    val tasa: DoubleArray,
    val perCapita: DoubleArray,
    val discrepanciaEdo: Double,
    val duplicacion: Double?,
    val inflexionT: Double?,
    val inflexionN: Double?,
)

/** La simulación de uno o varios modelos con los mismos parámetros en la rejilla [t]. */
class SimulacionCrecimiento internal constructor(val t: DoubleArray, val parametros: ParametrosCrecimiento, val curvas: Map<ModeloCrecimiento, CurvaCrecimiento>) : ConSalidas {
    override fun salidas(): List<Salida> {
        val ms = curvas.keys.toList()
        return listOf(
            Salida("N(t) de cada modelo", Valor.Tabla(listOf("t") + ms.map { "N ${it.name.lowercase()}" }, t.indices.map { i -> DoubleArray(ms.size + 1) { c -> if (c == 0) t[i] else curvas.getValue(ms[c - 1]).n[i] } })),
            Salida("dN/dt de cada modelo", Valor.Tabla(listOf("t") + ms.map { "dN/dt ${it.name.lowercase()}" }, t.indices.map { i -> DoubleArray(ms.size + 1) { c -> if (c == 0) t[i] else curvas.getValue(ms[c - 1]).tasa[i] } })),
        )
    }
}

/**
 * El ajuste de un modelo: [parametros] (o el [error] si no se pudo), sus errores estándar e [intervalos] al nivel pedido (en el orden N₀, r, K, ν;
 * asimétricos en los positivos, que se ajustan en escala logarítmica), la suma de cuadrados [rss], AIC, AICc y BIC, ΔAICc y el peso de Akaike,
 * R², los [residuos] y los valores [ajustados] en los datos; [t0] es el origen de tiempos (el primer dato).
 */
class AjusteModelo internal constructor(
    val modelo: ModeloCrecimiento,
    val parametros: ParametrosCrecimiento?,
    val error: String?,
    val erroresEstandar: DoubleArray?,
    val intervalos: List<Pair<Double, Double>>?,
    val rss: Double?,
    val aic: Double?,
    val aicc: Double?,
    val bic: Double?,
    val r2: Double?,
    val residuos: DoubleArray?,
    val ajustados: DoubleArray?,
    val t0: Double,
    val duplicacion: Double?,
) {
    var deltaAicc: Double? = null
        internal set
    var peso: Double? = null
        internal set
}

/** La comparación de los modelos ajustados a los mismos datos ([t], [n]); [mejor] es el de menor AICc (o AIC si no hay AICc). */
class ComparacionCrecimiento internal constructor(val t: DoubleArray, val n: DoubleArray, val ajustes: List<AjusteModelo>, val mejor: ModeloCrecimiento, val nivel: Double) : ConSalidas {
    override fun salidas(): List<Salida> = listOf(
        Salida(
            "comparación (modelo, RSS, AIC, AICc, BIC, ΔAICc, peso)",
            Valor.Tabla(listOf("modelo", "RSS", "AIC", "AICc", "BIC", "ΔAICc", "peso"), ajustes.filter { it.rss != null }.map {
                doubleArrayOf(it.modelo.ordinal.toDouble(), it.rss!!, it.aic ?: 0.0, it.aicc ?: 0.0, it.bic ?: 0.0, it.deltaAicc ?: 0.0, it.peso ?: 0.0)
            }),
        ),
        Salida(
            "parámetros del mejor (N₀, r, K, ν)",
            ajustes.first { it.modelo == mejor }.parametros!!.let { p -> Valor.Vector(listOfNotNull(p.n0, p.r, p.k, p.nu).toDoubleArray()) },
        ),
    )
}

/**
 * **Crecimiento poblacional** (fase 24C): los modelos exponencial (Malthus), logístico (Verhulst, 1838), de Gompertz (1825) y de Richards
 * (1959), con su forma cerrada y su EDO:
 * - exponencial N = N₀e^(rt), N′ = rN;
 * - logístico N = K/(1 + (K/N₀ − 1)e^(−rt)), N′ = rN(1 − N/K);
 * - Gompertz N = K·exp(ln(N₀/K)·e^(−rt)), N′ = rN·ln(K/N);
 * - Richards N = K/(1 + ((K/N₀)^ν − 1)e^(−νrt))^(1/ν), N′ = rN(1 − (N/K)^ν) (ν = 1 es el logístico).
 *
 * **Ajuste** por el Levenberg–Marquardt de la 9B con los parámetros positivos en escala logarítmica (r = e^ρ…; la r del exponencial es libre:
 * admite declive), varios arranques y el de menor suma de cuadrados; intervalos con los cuantiles t; **selección** por AIC, AICc y BIC con la
 * verosimilitud gaussiana y K = parámetros + 1 (Burnham y Anderson, *Model Selection and Multimodel Inference*, 2002). Tsoularis y Wallace,
 * «Analysis of logistic growth models», Math. Biosci. 179 (2002).
 */
object Crecimiento {
    const val MAX_PUNTOS = 100_000

    fun valor(m: ModeloCrecimiento, p: ParametrosCrecimiento, t: Double): Double = when (m) {
        ModeloCrecimiento.EXPONENCIAL -> p.n0 * exp(p.r * t)
        ModeloCrecimiento.LOGISTICO -> { val k = p.k!!; k / (1 + (k / p.n0 - 1) * exp(-p.r * t)) }
        ModeloCrecimiento.GOMPERTZ -> { val k = p.k!!; k * exp(ln(p.n0 / k) * exp(-p.r * t)) }
        ModeloCrecimiento.RICHARDS -> { val k = p.k!!; val nu = p.nu!!; k / (1 + ((k / p.n0).pow(nu) - 1) * exp(-nu * p.r * t)).pow(1 / nu) }
    }

    fun derivada(m: ModeloCrecimiento, p: ParametrosCrecimiento, n: Double): Double = when (m) {
        ModeloCrecimiento.EXPONENCIAL -> p.r * n
        ModeloCrecimiento.LOGISTICO -> p.r * n * (1 - n / p.k!!)
        ModeloCrecimiento.GOMPERTZ -> p.r * n * ln(p.k!! / n)
        ModeloCrecimiento.RICHARDS -> p.r * n * (1 - (n / p.k!!).pow(p.nu!!))
    }

    /** ln 2 entre la tasa per cápita en N₀ (con r < 0 en el exponencial, el tiempo de semidesintegración con signo menos); null si es 0. */
    private fun duplicacion(m: ModeloCrecimiento, p: ParametrosCrecimiento): Double? {
        val pc = derivada(m, p, p.n0) / p.n0
        return if (pc != 0.0 && pc.isFinite()) ln(2.0) / pc else null
    }

    /** El punto de inflexión (t, N) si está después de t₀; null si no lo hay. */
    private fun inflexion(m: ModeloCrecimiento, p: ParametrosCrecimiento): Pair<Double, Double>? = when (m) {
        ModeloCrecimiento.EXPONENCIAL -> null
        ModeloCrecimiento.LOGISTICO -> { val k = p.k!!; if (p.n0 < k / 2) ln((k - p.n0) / p.n0) / p.r to k / 2 else null }
        ModeloCrecimiento.GOMPERTZ -> { val k = p.k!!; if (p.n0 < k / E) ln(ln(k / p.n0)) / p.r to k / E else null }
        ModeloCrecimiento.RICHARDS -> {
            val k = p.k!!
            val nu = p.nu!!
            val u0 = (k / p.n0).pow(nu)
            if (u0 - 1 > nu) ln((u0 - 1) / nu) / (nu * p.r) to k * (1 + nu).pow(-1 / nu) else null
        }
    }

    private fun validar(m: ModeloCrecimiento, p: ParametrosCrecimiento): ErrorNumerico? {
        if (!(p.n0 > 0 && p.n0.isFinite())) return ErrorNumerico.ParametroInvalido("N₀", "debe ser positiva")
        if (!p.r.isFinite()) return ErrorNumerico.ParametroInvalido("r", "debe ser un número finito")
        if (m != ModeloCrecimiento.EXPONENCIAL) {
            if (!(p.r > 0)) return ErrorNumerico.ParametroInvalido("r", "debe ser positiva en el modelo ${m.name.lowercase()}")
            val k = p.k ?: return ErrorNumerico.ParametroInvalido("K", "el modelo ${m.name.lowercase()} necesita la capacidad de carga K")
            if (!(k > 0 && k.isFinite())) return ErrorNumerico.ParametroInvalido("K", "debe ser positiva")
        }
        if (m == ModeloCrecimiento.RICHARDS) {
            val nu = p.nu ?: return ErrorNumerico.ParametroInvalido("ν", "el modelo de Richards necesita ν")
            if (!(nu > 0 && nu.isFinite())) return ErrorNumerico.ParametroInvalido("ν", "debe ser positiva")
        }
        return null
    }

    /** Simula los [modelos] con los parámetros [p] en [0, tFinal] con [puntos] instantes, y compara cada forma cerrada con su EDO (RK45). */
    fun simular(modelos: List<ModeloCrecimiento>, p: ParametrosCrecimiento, tFinal: Double, puntos: Int, ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados)): Resultado<SimulacionCrecimiento> {
        if (modelos.isEmpty()) return Resultado.fallo(ErrorNumerico.ParametroInvalido("modelos", "elija al menos uno"))
        if (!(tFinal > 0 && tFinal.isFinite())) return Resultado.fallo(ErrorNumerico.ParametroInvalido("tiempo final", "debe ser positivo"))
        if (puntos !in 2..MAX_PUNTOS) return Resultado.fallo(ErrorNumerico.ParametroInvalido("puntos", "entre 2 y $MAX_PUNTOS"))
        for (m in modelos) validar(m, p)?.let { return Resultado.fallo(it) }
        val t = DoubleArray(puntos) { if (it == puntos - 1) tFinal else tFinal * it / (puntos - 1) }
        val curvas = LinkedHashMap<ModeloCrecimiento, CurvaCrecimiento>()
        var peor = 0.0
        for (m in modelos.distinct()) {
            ctx.punto()
            val n = DoubleArray(puntos) { valor(m, p, t[it]) }
            if (!n.all { it.isFinite() }) return Resultado.fallo(ErrorNumerico.ResultadoNoFinito("el modelo ${m.name.lowercase()} se desborda antes de t = $tFinal: reduzca el tiempo final o r"))
            val tasa = DoubleArray(puntos) { derivada(m, p, n[it]) }
            val pc = DoubleArray(puntos) { tasa[it] / n[it] }
            val sistema = SistemaEdo(listOf("N"), autonomo = true) { _, y, dy -> dy[0] = derivada(m, p, y[0]) }
            val edo = Integrador.resolver(MetodoId.EDO_RK45, sistema, 0.0, tFinal, doubleArrayOf(p.n0), OpcionesEdo(rtol = 1e-12, puntosSalida = puntos, comprobar = false), ctx)
            val disc = when (edo) {
                is Resultado.Exito -> {
                    val ys = edo.valor.y
                    val escala = n.maxOf { abs(it) }
                    (0 until min(ys.size, puntos)).maxOf { abs(ys[it][0] - n[it]) } / escala
                }
                is Resultado.Fallo -> Double.POSITIVE_INFINITY
            }
            peor = max(peor, disc)
            val inf = inflexion(m, p)
            curvas[m] = CurvaCrecimiento(m, n, tasa, pc, if (disc.isFinite()) disc else 1.0, duplicacion(m, p), inf?.first, inf?.second)
        }
        return Resultado.exito(
            SimulacionCrecimiento(t, p, curvas), CriterioParada.Exacto, MetodoId.BIO_CRECIMIENTO_SIMULACION,
            comprobacion = Comprobacion("forma cerrada frente a la EDO integrada con RK45 (rtol 1e-12)", peor < 1e-8, peor),
        )
    }

    /** Lleva los parámetros del espacio del ajuste (logaritmos de los positivos) a los naturales. */
    private fun natural(m: ModeloCrecimiento, q: DoubleArray): ParametrosCrecimiento = when (m) {
        ModeloCrecimiento.EXPONENCIAL -> ParametrosCrecimiento(exp(q[0]), q[1])
        ModeloCrecimiento.LOGISTICO, ModeloCrecimiento.GOMPERTZ -> ParametrosCrecimiento(exp(q[0]), exp(q[1]), exp(q[2]))
        ModeloCrecimiento.RICHARDS -> ParametrosCrecimiento(exp(q[0]), exp(q[1]), exp(q[2]), exp(q[3]))
    }

    private fun espacio(m: ModeloCrecimiento, p: ParametrosCrecimiento): DoubleArray = when (m) {
        ModeloCrecimiento.EXPONENCIAL -> doubleArrayOf(ln(p.n0), p.r)
        ModeloCrecimiento.LOGISTICO, ModeloCrecimiento.GOMPERTZ -> doubleArrayOf(ln(p.n0), ln(p.r), ln(p.k!!))
        ModeloCrecimiento.RICHARDS -> doubleArrayOf(ln(p.n0), ln(p.r), ln(p.k!!), ln(p.nu!!))
    }

    /** La pendiente de ln N frente a t por mínimos cuadrados en los índices [desde, hasta). */
    private fun pendienteLog(t: DoubleArray, n: DoubleArray, hasta: Int): Double {
        val k = max(2, min(hasta, t.size))
        val mt = (0 until k).sumOf { t[it] } / k
        val my = (0 until k).sumOf { ln(n[it]) } / k
        var sxy = 0.0
        var sxx = 0.0
        for (i in 0 until k) { sxy += (t[i] - mt) * (ln(n[i]) - my); sxx += (t[i] - mt) * (t[i] - mt) }
        return if (sxx > 0) sxy / sxx else 0.0
    }

    /** Los arranques del ajuste de un modelo (en parámetros naturales). */
    private fun arranques(m: ModeloCrecimiento, t: DoubleArray, n: DoubleArray, previo: ParametrosCrecimiento?): List<ParametrosCrecimiento> {
        val n0 = n[0]
        val maximo = n.max()
        if (m == ModeloCrecimiento.EXPONENCIAL) return listOf(ParametrosCrecimiento(n0, pendienteLog(t, n, t.size)))
        val temprano = max(2, n.indexOfFirst { it > 0.5 * maximo }.let { if (it < 0) n.size else it })
        val s = pendienteLog(t, n, temprano).let { if (it > 0) it else 1.0 / max(t.last(), 1e-300) }
        val lista = ArrayList<ParametrosCrecimiento>()
        if (m == ModeloCrecimiento.RICHARDS && previo != null) for (nu in listOf(1.0, 0.5, 2.0)) lista.add(previo.copy(nu = nu))
        for (fk in listOf(1.2, 1.05, 2.0, 5.0)) {
            val k = fk * maximo
            val r = when (m) {
                ModeloCrecimiento.GOMPERTZ -> s / max(ln(k / n0), 0.1)
                else -> s / max(1 - n0 / k, 0.1)
            }
            for (fr in listOf(1.0, 0.5, 2.0)) lista.add(ParametrosCrecimiento(n0, r * fr, k, if (m == ModeloCrecimiento.RICHARDS) 1.0 else null))
        }
        return lista
    }

    /**
     * Ajusta los [modelos] a los datos ([t] creciente, [n] > 0); el origen de tiempos es el primer dato. Un modelo que no se puede ajustar (pocos
     * puntos, sin convergencia) queda con su [AjusteModelo.error] sin impedir los demás; si no se ajusta ninguno, es un fallo.
     */
    fun ajustar(t: DoubleArray, n: DoubleArray, modelos: List<ModeloCrecimiento>, nivel: Double = 0.95, ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados)): Resultado<ComparacionCrecimiento> {
        if (modelos.isEmpty()) return Resultado.fallo(ErrorNumerico.ParametroInvalido("modelos", "elija al menos uno"))
        if (t.size != n.size) return Resultado.fallo(ErrorNumerico.ParametroInvalido("datos", "hace falta un N por cada t"))
        if (t.size < 3) return Resultado.fallo(ErrorNumerico.ParametroInvalido("datos", "hacen falta al menos 3 puntos (t, N)"))
        if (t.size > MAX_PUNTOS) return Resultado.fallo(ErrorNumerico.ParametroInvalido("datos", "como mucho $MAX_PUNTOS puntos"))
        for (i in t.indices) {
            if (!t[i].isFinite() || !n[i].isFinite()) return Resultado.fallo(ErrorNumerico.ParametroInvalido("datos", "el punto ${i + 1} no es finito"))
            if (!(n[i] > 0)) return Resultado.fallo(ErrorNumerico.ParametroInvalido("datos", "las poblaciones deben ser positivas (punto ${i + 1})"))
            if (i > 0 && !(t[i] > t[i - 1])) return Resultado.fallo(ErrorNumerico.ParametroInvalido("datos", "los tiempos deben ser estrictamente crecientes (punto ${i + 1})"))
        }
        if (!(nivel > 0 && nivel < 1)) return Resultado.fallo(ErrorNumerico.ParametroInvalido("nivel", "entre 0 y 1"))
        val t0 = t[0]
        val ts = DoubleArray(t.size) { t[it] - t0 }
        val nn = t.size.toDouble()
        val suelo = 1e-30 * n.sumOf { it * it }
        val ajustes = ArrayList<AjusteModelo>()
        var logistico: ParametrosCrecimiento? = null
        val orden = modelos.distinct().sortedBy { it.ordinal } // el logístico antes que Richards (arranque)
        for (m in orden) {
            ctx.punto()
            val np = m.numParametros
            if (t.size < np + 1) {
                ajustes.add(AjusteModelo(m, null, "hacen falta al menos ${np + 1} puntos para ajustar $np parámetros", null, null, null, null, null, null, null, null, null, t0, null))
                continue
            }
            val nombres = when (m) {
                ModeloCrecimiento.EXPONENCIAL -> listOf("lnN0", "r")
                ModeloCrecimiento.LOGISTICO, ModeloCrecimiento.GOMPERTZ -> listOf("lnN0", "lnr", "lnK")
                ModeloCrecimiento.RICHARDS -> listOf("lnN0", "lnr", "lnK", "lnnu")
            }
            val modelo = ModeloParametrico { x, q -> valor(m, natural(m, q), x) }
            var mejor: es.rafael.calcnumerica.core.interp.ResultadoAjuste? = null
            var mejorRss = Double.POSITIVE_INFINITY
            var ultimoError: String? = null
            for (ini in arranques(m, ts, n, logistico)) {
                val r = AjusteNoLineal.ajustar("N", modelo, nombres, espacio(m, ini), ts, n, opciones = OpcionesAjuste(1e-12, 400), ctx = ctx)
                when (r) {
                    is Resultado.Exito -> {
                        val rss = r.valor.residuos.sumOf { it * it }
                        if (rss < mejorRss) { mejorRss = rss; mejor = r.valor }
                        if (rss <= suelo) break
                    }
                    is Resultado.Fallo -> ultimoError = r.error.mensaje
                }
            }
            val a = mejor
            if (a == null) {
                ajustes.add(AjusteModelo(m, null, ultimoError ?: "no se pudo ajustar", null, null, null, null, null, null, null, null, null, t0, null))
                continue
            }
            val q = a.coeficientes
            val p = natural(m, q)
            if (m == ModeloCrecimiento.LOGISTICO) logistico = p
            val seLog = a.erroresEstandar
            val dof = a.gradosLibertad
            val tq = if (dof > 0) DistribucionT.cuantil(0.5 + nivel / 2, dof.toDouble()) else Double.NaN
            val positivos = BooleanArray(np) { !(m == ModeloCrecimiento.EXPONENCIAL && it == 1) }
            val se = seLog?.let { s -> DoubleArray(np) { if (positivos[it]) exp(q[it]) * s[it] else s[it] } }
            val ic = if (seLog != null && dof > 0) List(np) { i ->
                if (positivos[i]) exp(q[i] - tq * seLog[i]) to exp(q[i] + tq * seLog[i]) else (q[i] - tq * seLog[i]) to (q[i] + tq * seLog[i])
            } else null
            val rss = max(mejorRss, suelo)
            val kk = np + 1
            val aic = nn * ln(rss / nn) + 2 * kk
            val aicc = if (nn - kk - 1 > 0) aic + 2.0 * kk * (kk + 1) / (nn - kk - 1) else null
            val bic = nn * ln(rss / nn) + kk * ln(nn)
            ajustes.add(AjusteModelo(m, p, null, se, ic, mejorRss, aic, aicc, bic, a.r2, a.residuos, a.ajustados, t0, duplicacion(m, p)))
        }
        val validos = ajustes.filter { it.parametros != null }
        if (validos.isEmpty()) return Resultado.fallo(ErrorNumerico.NoConverge(0, 0, "ningún modelo se pudo ajustar: ${ajustes.first().error}"))
        val usarAicc = validos.all { it.aicc != null }
        val criterio = { a: AjusteModelo -> if (usarAicc) a.aicc!! else a.aic!! }
        val minimo = validos.minOf(criterio)
        val sumaPesos = validos.sumOf { exp(-(criterio(it) - minimo) / 2) }
        for (a in validos) { a.deltaAicc = criterio(a) - minimo; a.peso = exp(-a.deltaAicc!! / 2) / sumaPesos }
        val mejor = validos.minBy(criterio).modelo
        val avisos = ArrayList<Aviso>()
        avisos.add(Aviso(CodigoAviso.MINIMO_LOCAL_CANDIDATO, "cada ajuste es un mínimo local de la suma de cuadrados desde varios arranques: otro arranque podría dar otro ajuste"))
        if (!usarAicc) avisos.add(Aviso(CodigoAviso.GENERAL, "con tan pocos puntos no hay AICc para todos los modelos: se comparan con AIC"))
        ajustes.filter { it.error != null }.forEach { avisos.add(Aviso(CodigoAviso.GENERAL, "${it.modelo.name.lowercase()}: ${it.error}")) }
        return Resultado.exito(ComparacionCrecimiento(t.copyOf(), n.copyOf(), ajustes, mejor, nivel), CriterioParada.ToleranciaRelativa(1e-12), MetodoId.BIO_CRECIMIENTO_AJUSTE, avisos = avisos)
    }
}
