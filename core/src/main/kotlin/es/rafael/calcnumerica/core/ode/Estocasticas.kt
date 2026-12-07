package es.rafael.calcnumerica.core.ode

import es.rafael.calcnumerica.core.plataforma.ExcepcionLigera
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Rng
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.sqrt

/** Fase 25F: dXᵢ = aᵢ(t, X) dt + bᵢ(t, X) dWᵢ (ruido diagonal: un browniano independiente por componente), X(t0) = [x0]. */
data class ProblemaEstocastico(
    val deriva: (Double, DoubleArray) -> DoubleArray,
    val difusion: (Double, DoubleArray) -> DoubleArray,
    val x0: DoubleArray,
    val t0: Double,
    val t1: Double,
)

enum class EsquemaEde(val metodo: MetodoId) { EULER_MARUYAMA(MetodoId.EDE_EULER_MARUYAMA), MILSTEIN(MetodoId.EDE_MILSTEIN) }

/** N trayectorias: la [media] y las bandas del 5 % y el 95 % en [ts] (por componente), los valores [finales] y unas [muestras]. */
class SimulacionEde internal constructor(
    val ts: DoubleArray,
    val media: Array<DoubleArray>,
    val p05: Array<DoubleArray>,
    val p95: Array<DoubleArray>,
    val finales: List<DoubleArray>,
    val muestras: List<Array<DoubleArray>>,
) : ConSalidas {
    override fun salidas(): List<Salida> = listOf(
        Salida("media final", Valor.Vector(media.last())),
        Salida("media y banda", Valor.Tabla(
            listOf("t") + media[0].indices.flatMap { listOf("media${it + 1}", "p05_${it + 1}", "p95_${it + 1}") },
            ts.indices.map { k -> doubleArrayOf(ts[k]) + media[k].indices.flatMap { listOf(media[k][it], p05[k][it], p95[k][it]) } },
        )),
    )
}

/** El laboratorio de órdenes: errores fuerte y débil frente a una solución de referencia con el mismo browniano, y sus pendientes. */
class OrdenesEde internal constructor(
    val pasos: DoubleArray,
    val errores: Map<EsquemaEde, DoubleArray>,
    val erroresDebiles: Map<EsquemaEde, DoubleArray>,
    val ordenFuerte: Map<EsquemaEde, Double>,
    val ordenDebil: Map<EsquemaEde, Double>,
) : ConSalidas {
    override fun salidas(): List<Salida> = listOf(
        Salida("órdenes fuertes", Valor.Vector(EsquemaEde.entries.map { ordenFuerte[it]!! }.toDoubleArray())),
        Salida("errores", Valor.Tabla(listOf("dt", "fuerte EM", "fuerte Milstein", "débil EM", "débil Milstein"), pasos.indices.map { k ->
            doubleArrayOf(pasos[k], errores[EsquemaEde.EULER_MARUYAMA]!![k], errores[EsquemaEde.MILSTEIN]!![k], erroresDebiles[EsquemaEde.EULER_MARUYAMA]!![k], erroresDebiles[EsquemaEde.MILSTEIN]!![k])
        })),
    )
}

/**
 * **Ecuaciones diferenciales estocásticas** (fase 25F, PM09; Kloeden y Platen, *Numerical Solution of Stochastic Differential Equations*, 1992,
 * caps. 9–10; Higham, «An algorithmic introduction to numerical simulation of SDEs», SIAM Rev. 43, 2001): Euler–Maruyama (orden fuerte 0,5) y
 * Milstein (orden fuerte 1; ∂b/∂x por diferencias centradas) con N trayectorias de semilla fija, media y bandas, y el laboratorio de órdenes
 * fuerte y débil frente a una referencia con el MISMO browniano (los incrementos gruesos son sumas de los finos).
 */
object Estocasticas {
    const val MAX_CELDAS = 5_000_000L

    private fun validar(p: ProblemaEstocastico, pasos: Int, trayectorias: Int): ErrorNumerico.ParametroInvalido? = when {
        !p.t0.isFinite() || !p.t1.isFinite() || p.t1 <= p.t0 -> ErrorNumerico.ParametroInvalido("intervalo", "t1 debe ser mayor que t0")
        p.x0.isEmpty() || p.x0.any { !it.isFinite() } -> ErrorNumerico.ParametroInvalido("x0", "un valor finito por componente")
        pasos !in 1..1_000_000 -> ErrorNumerico.ParametroInvalido("pasos", "entre 1 y 10⁶")
        trayectorias !in 1..1_000_000 -> ErrorNumerico.ParametroInvalido("trayectorias", "entre 1 y 10⁶")
        else -> null
    }

    private class Explota(val t: Double) : ExcepcionLigera(null)

    /** Un paso del esquema desde (t, x) con los incrementos [dw] (en sitio). */
    private fun paso(p: ProblemaEstocastico, esquema: EsquemaEde, t: Double, x: DoubleArray, dt: Double, dw: DoubleArray) {
        val a = p.deriva(t, x)
        val b = p.difusion(t, x)
        val n = x.size
        if (a.size != n || b.size != n) throw IllegalStateException("dimensión")
        if (esquema == EsquemaEde.MILSTEIN) {
            for (i in 0 until n) {
                val h = 6e-6 * max(abs(x[i]), 1e-3)
                val xi = x[i]
                x[i] = xi + h; val bm = p.difusion(t, x)[i]
                x[i] = xi - h; val bn = p.difusion(t, x)[i]
                x[i] = xi
                val db = (bm - bn) / (2 * h)
                x[i] = xi + a[i] * dt + b[i] * dw[i] + 0.5 * b[i] * db * (dw[i] * dw[i] - dt)
            }
        } else for (i in 0 until n) x[i] += a[i] * dt + b[i] * dw[i]
        for (v in x) if (!v.isFinite() || abs(v) > 1e150) throw Explota(t)
    }

    /** [trayectorias] trayectorias de [pasos] pasos; se guardan [guardar] instantes equiespaciados. */
    fun simular(
        p: ProblemaEstocastico, esquema: EsquemaEde, pasos: Int, trayectorias: Int, semilla: Long, guardar: Int = 101,
        ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados),
    ): Resultado<SimulacionEde> {
        validar(p, pasos, trayectorias)?.let { return Resultado.fallo(it) }
        val n = p.x0.size
        val g = minOf(guardar, pasos + 1).coerceAtLeast(2)
        if (trayectorias.toLong() * g * n > MAX_CELDAS) return Resultado.fallo(ErrorNumerico.MemoriaInsuficiente("trayectorias × instantes × componentes = ${trayectorias.toLong() * g * n} pasa de $MAX_CELDAS: guarde menos instantes o menos trayectorias"))
        val dt = (p.t1 - p.t0) / pasos
        val sq = sqrt(dt)
        val indices = IntArray(g) { (it.toLong() * pasos / (g - 1)).toInt() }
        val ts = DoubleArray(g) { p.t0 + indices[it] * dt }
        ts[g - 1] = p.t1
        val valores = Array(g) { Array(n) { DoubleArray(trayectorias) } }
        val rng = Rng(semilla)
        val dw = DoubleArray(n)
        val muestras = ArrayList<Array<DoubleArray>>()
        try {
            for (j in 0 until trayectorias) {
                if (j % 64 == 0) ctx.punto()
                val x = p.x0.copyOf()
                var sig = 1
                val propia = if (j < 20) Array(g) { DoubleArray(n) } else null
                for (i in 0 until n) valores[0][i][j] = x[i]
                propia?.let { for (i in 0 until n) it[0][i] = x[i] }
                for (k in 1..pasos) {
                    for (i in 0 until n) dw[i] = sq * rng.siguienteNormal()
                    paso(p, esquema, p.t0 + (k - 1) * dt, x, dt, dw)
                    if (sig < g && k == indices[sig]) {
                        for (i in 0 until n) valores[sig][i][j] = x[i]
                        propia?.let { for (i in 0 until n) it[sig][i] = x[i] }
                        sig++
                    }
                }
                propia?.let { muestras.add(it) }
                ctx.contarEvaluaciones(pasos)
            }
        } catch (e: Explota) {
            return Resultado.fallo(ErrorNumerico.ResultadoNoFinito("una trayectoria crece sin límite cerca de t = ${e.t}: reduzca el paso o revise la deriva"))
        } catch (e: IllegalStateException) {
            return Resultado.fallo(ErrorNumerico.ParametroInvalido("ecuaciones", "la deriva y la difusión deben dar $n valores"))
        }
        val media = Array(g) { k -> DoubleArray(n) { i -> valores[k][i].average() } }
        fun cuantil(v: DoubleArray, q: Double): Double {
            val s = v.sortedArray()
            val pos = q * (s.size - 1)
            val lo = pos.toInt(); val f = pos - lo
            return if (lo + 1 < s.size) s[lo] * (1 - f) + s[lo + 1] * f else s[lo]
        }
        val p05 = Array(g) { k -> DoubleArray(n) { i -> cuantil(valores[k][i], 0.05) } }
        val p95 = Array(g) { k -> DoubleArray(n) { i -> cuantil(valores[k][i], 0.95) } }
        val finales = List(trayectorias) { j -> DoubleArray(n) { i -> valores[g - 1][i][j] } }
        return Resultado.exito(
            SimulacionEde(ts, media, p05, p95, finales, muestras), CriterioParada.PasosFijos(pasos.toLong()), esquema.metodo,
            iteraciones = pasos, evaluaciones = pasos.toLong() * trayectorias,
        )
    }

    /**
     * Errores fuerte E|X_h(T) − X_ref(T)| y débil |E X_h(T) − E X_ref(T)| de los dos esquemas con dt = T/2ᵏ, k = [kMin]…[kMax], frente a Milstein
     * con dt = T/2^([kMax] + 4) y el mismo browniano; los órdenes son las pendientes en log-log (mínimos cuadrados).
     */
    fun ordenes(p: ProblemaEstocastico, trayectorias: Int = 1000, semilla: Long = 1, kMin: Int = 3, kMax: Int = 8, ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados)): Resultado<OrdenesEde> {
        validar(p, 1 shl kMax, trayectorias)?.let { return Resultado.fallo(it) }
        if (kMin < 1 || kMax <= kMin || kMax > 12) return Resultado.fallo(ErrorNumerico.ParametroInvalido("niveles", "1 ≤ kMin < kMax ≤ 12"))
        val n = p.x0.size
        val nRef = 1 shl (kMax + 4)
        val T = p.t1 - p.t0
        val niveles = (kMin..kMax).toList()
        val rng = Rng(semilla)
        val sumFuerte = HashMap<EsquemaEde, DoubleArray>().apply { for (e in EsquemaEde.entries) put(e, DoubleArray(niveles.size)) }
        val sumDif = HashMap<EsquemaEde, DoubleArray>().apply { for (e in EsquemaEde.entries) put(e, DoubleArray(niveles.size)) }
        val dwFino = Array(nRef) { DoubleArray(n) }
        try {
            for (j in 0 until trayectorias) {
                ctx.punto()
                val sq = sqrt(T / nRef)
                for (s in 0 until nRef) for (i in 0 until n) dwFino[s][i] = sq * rng.siguienteNormal()
                val xr = p.x0.copyOf()
                for (s in 0 until nRef) paso(p, EsquemaEde.MILSTEIN, p.t0 + s * T / nRef, xr, T / nRef, dwFino[s])
                for ((ik, k) in niveles.withIndex()) {
                    val m = 1 shl k
                    val agrupa = nRef / m
                    for (e in EsquemaEde.entries) {
                        val x = p.x0.copyOf()
                        val dw = DoubleArray(n)
                        for (s in 0 until m) {
                            java.util.Arrays.fill(dw, 0.0)
                            for (q in 0 until agrupa) for (i in 0 until n) dw[i] += dwFino[s * agrupa + q][i]
                            paso(p, e, p.t0 + s * T / m, x, T / m, dw)
                        }
                        sumFuerte[e]!![ik] += (0 until n).maxOf { abs(x[it] - xr[it]) }
                        sumDif[e]!![ik] += x[0] - xr[0]
                    }
                }
                ctx.contarEvaluaciones(nRef)
            }
        } catch (e: Explota) {
            return Resultado.fallo(ErrorNumerico.ResultadoNoFinito("una trayectoria crece sin límite cerca de t = ${e.t}"))
        } catch (e: IllegalStateException) {
            return Resultado.fallo(ErrorNumerico.ParametroInvalido("ecuaciones", "la deriva y la difusión deben dar $n valores"))
        }
        val dts = DoubleArray(niveles.size) { T / (1 shl niveles[it]) }
        val fuertes = EsquemaEde.entries.associateWith { e -> DoubleArray(niveles.size) { sumFuerte[e]!![it] / trayectorias } }
        val debiles = EsquemaEde.entries.associateWith { e -> DoubleArray(niveles.size) { abs(sumDif[e]!![it] / trayectorias) } }
        fun pendiente(err: DoubleArray): Double {
            val xs = dts.map { ln(it) }; val ys = err.map { ln(max(it, 1e-300)) }
            val mx = xs.average(); val my = ys.average()
            return xs.indices.sumOf { (xs[it] - mx) * (ys[it] - my) } / xs.sumOf { (it - mx) * (it - mx) }
        }
        return Resultado.exito(
            OrdenesEde(dts, fuertes, debiles, fuertes.mapValues { pendiente(it.value) }, debiles.mapValues { pendiente(it.value) }),
            CriterioParada.PasosFijos(nRef.toLong()), MetodoId.EDE_ORDEN, iteraciones = trayectorias,
        )
    }
}
