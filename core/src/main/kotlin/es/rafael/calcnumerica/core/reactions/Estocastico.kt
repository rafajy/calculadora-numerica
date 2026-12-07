package es.rafael.calcnumerica.core.reactions

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.plataforma.ExcepcionLigera
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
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
import es.rafael.calcnumerica.core.interp.DistribucionT
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Varias realizaciones estocásticas en la rejilla común [t]: la [media] y las bandas [p05] y [p95] de cada especie en cada instante
 * ([k][especie]), las primeras [trayectorias] (como mucho [Estocastico.MAX_TRAYECTORIAS]), el estado [finales] de cada realización, cuántas
 * acabaron con cada especie en 0 ([extinguidas]) y el total de [pasos] (eventos de Gillespie o saltos de tau-leaping).
 */
class EnsayoEstocastico internal constructor(
    val especies: List<String>,
    val t: DoubleArray,
    val media: Array<DoubleArray>,
    val p05: Array<DoubleArray>,
    val p95: Array<DoubleArray>,
    val trayectorias: List<Array<DoubleArray>>,
    val finales: List<DoubleArray>,
    val extinguidas: IntArray,
    val pasos: Long,
    val realizaciones: Int,
) : ConSalidas {
    override fun salidas(): List<Salida> {
        val cols = listOf("t") + especies.flatMap { listOf("$it media", "$it p5", "$it p95") }
        return listOf(
            Salida("media y bandas del 5 % al 95 %", Valor.Tabla(cols, t.indices.map { k -> DoubleArray(cols.size) { c -> if (c == 0) t[k] else { val i = (c - 1) / 3; when ((c - 1) % 3) { 0 -> media[k][i]; 1 -> p05[k][i]; else -> p95[k][i] } } } })),
            Salida("estado final de cada realización", Valor.Matriz(finales.size, especies.size, DoubleArray(finales.size * especies.size) { finales[it / especies.size][it % especies.size] })),
        )
    }
}

/**
 * **Simulación estocástica** de una red de reacciones (fase 24D, T6), con las cantidades como números enteros de individuos:
 * - **Gillespie directo (SSA)**: el tiempo hasta la próxima reacción es exponencial de tasa a₀ = Σaⱼ y la reacción j sale con probabilidad
 *   aⱼ/a₀ (Gillespie, J. Phys. Chem. 81, 1977). Exacto.
 * - **Tau-leaping** con la elección de τ de Cao, Gillespie y Petzold (J. Chem. Phys. 124, 044109, 2006; ε = 0,03): en cada salto, cada reacción
 *   ocurre Poisson(aⱼτ) veces. Si τ < 10/a₀ se dan pasos exactos de SSA, y si un salto deja una cantidad negativa se repite con τ/2.
 * Cada realización r usa el generador [Rng] con la semilla + r: la misma semilla da las mismas trayectorias.
 */
object Estocastico {
    const val MAX_TRAYECTORIAS = 5
    const val MAX_REALIZACIONES = 10_000
    const val MAX_EVENTOS = 50_000_000L
    const val EPSILON = 0.03

    /**
     * Una muestra de Poisson(λ): por productos de uniformes (Knuth) si λ < 30 y por rechazo transformado PTRS (Hörmann, «The transformed rejection
     * method for generating Poisson random variables», Insurance Math. Econom. 12, 1993) si no.
     */
    fun poisson(rng: Rng, lambda: Double): Long {
        if (!(lambda > 0)) return 0L
        if (lambda < 30) {
            val l = exp(-lambda)
            var k = 0L
            var p = rng.siguienteAbierto()
            while (p > l) { k++; p *= rng.siguienteAbierto() }
            return k
        }
        val smu = sqrt(lambda)
        val b = 0.931 + 2.53 * smu
        val a = -0.059 + 0.02483 * b
        val invAlfa = 1.1239 + 1.1328 / (b - 3.4)
        val vr = 0.9277 - 3.6224 / (b - 2)
        val lnMu = ln(lambda)
        while (true) {
            val u = rng.siguienteAbierto() - 0.5
            val v = rng.siguienteAbierto()
            val us = 0.5 - abs(u)
            val k = floor((2 * a / us + b) * u + lambda + 0.43)
            if (us >= 0.07 && v <= vr) return k.toLong()
            if (k < 0 || (us < 0.013 && v > us)) continue
            if (ln(v) + ln(invAlfa) - ln(a / (us * us) + b) <= -lambda + k * lnMu - DistribucionT.lnGammaFino(k + 1)) return k.toLong()
        }
    }

    private class Problema(val error: ErrorNumerico) : ExcepcionLigera(null)

    private fun validar(m: ModeloReacciones, x0: LongArray, t1: Double, realizaciones: Int, puntos: Int): ErrorNumerico? {
        val ns = m.red.especies.size
        if (x0.size != ns) return ErrorNumerico.ParametroInvalido("cantidades iniciales", "hacen falta $ns (${m.red.especies.joinToString(", ")}) y hay ${x0.size}")
        x0.indexOfFirst { it < 0 }.takeIf { it >= 0 }?.let { return ErrorNumerico.ParametroInvalido("cantidades iniciales", "la de ${m.red.especies[it]} es negativa") }
        if (!(t1 > 0 && t1.isFinite())) return ErrorNumerico.ParametroInvalido("tiempo final", "debe ser positivo")
        if (realizaciones !in 1..MAX_REALIZACIONES) return ErrorNumerico.ParametroInvalido("realizaciones", "entre 1 y $MAX_REALIZACIONES")
        if (puntos !in 2..100_001) return ErrorNumerico.ParametroInvalido("puntos", "entre 2 y 100001")
        return null
    }

    fun gillespie(m: ModeloReacciones, x0: LongArray, t1: Double, realizaciones: Int, semilla: Long, puntos: Int, ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados)): Resultado<EnsayoEstocastico> =
        simular(m, x0, t1, realizaciones, semilla, puntos, false, ctx)

    fun tauLeaping(m: ModeloReacciones, x0: LongArray, t1: Double, realizaciones: Int, semilla: Long, puntos: Int, ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados)): Resultado<EnsayoEstocastico> =
        simular(m, x0, t1, realizaciones, semilla, puntos, true, ctx)

    private fun simular(m: ModeloReacciones, x0: LongArray, t1: Double, realizaciones: Int, semilla: Long, puntos: Int, salto: Boolean, ctx: ContextoCalculo): Resultado<EnsayoEstocastico> {
        validar(m, x0, t1, realizaciones, puntos)?.let { return Resultado.fallo(it) }
        val ns = m.red.especies.size
        ctx.reservarCeldas(realizaciones.toLong() * puntos * ns + 4L * puntos * ns)
        val rejilla = DoubleArray(puntos) { if (it == puntos - 1) t1 else t1 * it / (puntos - 1) }
        val valores = Array(puntos) { Array(ns) { DoubleArray(realizaciones) } }
        val trayectorias = ArrayList<Array<DoubleArray>>()
        val finales = ArrayList<DoubleArray>()
        var pasos = 0L
        try {
            for (r in 0 until realizaciones) {
                ctx.progreso(r.toDouble() / realizaciones, null)
                val rng = Rng(semilla + r)
                val tray = Array(puntos) { DoubleArray(ns) }
                pasos += if (salto) unaTau(m, x0, rejilla, rng, tray, ctx, MAX_EVENTOS - pasos) else unaSsa(m, x0, rejilla, rng, tray, ctx, MAX_EVENTOS - pasos)
                for (k in 0 until puntos) for (i in 0 until ns) valores[k][i][r] = tray[k][i]
                if (trayectorias.size < MAX_TRAYECTORIAS) trayectorias.add(tray)
                finales.add(tray[puntos - 1].copyOf())
            }
        } catch (e: Problema) {
            return Resultado.fallo(e.error)
        }
        val media = Array(puntos) { k -> DoubleArray(ns) { i -> valores[k][i].average() } }
        val p05 = Array(puntos) { DoubleArray(ns) }
        val p95 = Array(puntos) { DoubleArray(ns) }
        for (k in 0 until puntos) for (i in 0 until ns) {
            val v = valores[k][i].copyOf().also { it.sort() }
            p05[k][i] = percentil(v, 0.05)
            p95[k][i] = percentil(v, 0.95)
        }
        val extinguidas = IntArray(ns) { i -> finales.count { it[i] == 0.0 } }
        val avisos = ArrayList<Aviso>()
        if (m.red.dependeDeT) avisos.add(Aviso(CodigoAviso.GENERAL, "Alguna velocidad depende de t: entre dos eventos se toma constante (aproximación)."))
        if (m.red.reacciones.any { !it.accionMasas }) avisos.add(Aviso(CodigoAviso.GENERAL, "Las velocidades escritas se usan como propensiones con las cantidades enteras (sin el factorial descendente de la acción de masas)."))
        return Resultado.exito(
            EnsayoEstocastico(m.red.especies, rejilla, media, p05, p95, trayectorias, finales, extinguidas, pasos, realizaciones),
            CriterioParada.PasosFijos(pasos), if (salto) MetodoId.REAC_TAU_LEAPING else MetodoId.REAC_GILLESPIE,
            iteraciones = min(pasos, Int.MAX_VALUE.toLong()).toInt(), avisos = avisos,
        )
    }

    private fun percentil(ordenados: DoubleArray, p: Double): Double {
        val pos = p * (ordenados.size - 1)
        val i = floor(pos).toInt()
        val f = pos - i
        return if (i + 1 < ordenados.size) ordenados[i] + f * (ordenados[i + 1] - ordenados[i]) else ordenados[i]
    }

    private fun propensiones(m: ModeloReacciones, t: Double, x: DoubleArray, a: DoubleArray): Double {
        m.propensiones(t, x, a)
        var a0 = 0.0
        for ((j, v) in a.withIndex()) {
            if (!v.isFinite()) throw Problema(ErrorNumerico.FuncionNoDefinida(t, "la propensión de la reacción de la línea ${m.red.reacciones[j].linea} no es finita"))
            if (v < 0) throw Problema(ErrorNumerico.RupturaMetodo("la propensión de la reacción de la línea ${m.red.reacciones[j].linea} es negativa (${v}): una velocidad estocástica debe ser ≥ 0 y anularse cuando faltan reactivos"))
            a0 += v
        }
        return a0
    }

    private fun aplicar(m: ModeloReacciones, x: DoubleArray, j: Int, veces: Long) {
        val s = m.red.estequiometria
        for (i in x.indices) if (s[i][j] != 0) x[i] += s[i][j] * veces.toDouble()
    }

    /** Una realización de Gillespie; rellena [tray] en la rejilla (el estado vigente en cada instante) y devuelve el número de eventos. */
    private fun unaSsa(m: ModeloReacciones, x0: LongArray, rejilla: DoubleArray, rng: Rng, tray: Array<DoubleArray>, ctx: ContextoCalculo, restantes: Long): Long {
        val nr = m.red.reacciones.size
        val x = DoubleArray(x0.size) { x0[it].toDouble() }
        val a = DoubleArray(nr)
        var t = 0.0
        var k = 0
        var eventos = 0L
        val t1 = rejilla.last()
        while (true) {
            val a0 = propensiones(m, t, x, a)
            val tNuevo = if (a0 > 0) t - ln(rng.siguienteAbierto()) / a0 else Double.POSITIVE_INFINITY
            while (k < rejilla.size && rejilla[k] < tNuevo) { x.copyInto(tray[k]); k++ }
            if (tNuevo > t1 || k >= rejilla.size) break
            var u = rng.siguienteAbierto() * a0
            var j = 0
            while (j < nr - 1 && u >= a[j]) { u -= a[j]; j++ }
            while (a[j] == 0.0 && j > 0) j--
            aplicar(m, x, j, 1)
            negativas(m, x, j)
            t = tNuevo
            eventos++
            if (eventos and 1023 == 0L) ctx.punto()
            if (eventos > restantes) throw Problema(ErrorNumerico.LimiteEvaluaciones(MAX_EVENTOS))
        }
        while (k < rejilla.size) { x.copyInto(tray[k]); k++ }
        return eventos
    }

    private fun negativas(m: ModeloReacciones, x: DoubleArray, j: Int) {
        val i = x.indexOfFirst { it < 0 }
        if (i >= 0) throw Problema(ErrorNumerico.RupturaMetodo("la reacción de la línea ${m.red.reacciones[j].linea} deja negativa la especie ${m.red.especies[i]}: su velocidad debe anularse cuando faltan reactivos"))
    }

    /** El orden más alto en que interviene la especie [i] como reactivo (g_i de Cao et al., 2006), con la corrección para dos o tres moléculas iguales. */
    private fun ordenG(m: ModeloReacciones, i: Int, xi: Double): Double {
        var g = 0.0
        for (r in m.red.reacciones) {
            val nu = r.reactivos[i]
            if (nu == 0) continue
            if (!r.accionMasas) { g = max(g, 1.0); continue }
            val orden = r.reactivos.sum()
            val gi = when {
                orden == 1 -> 1.0
                orden == 2 && nu == 1 -> 2.0
                orden == 2 -> if (xi > 1) 2 + 1 / (xi - 1) else 3.0
                orden == 3 && nu == 1 -> 3.0
                orden == 3 && nu == 2 -> if (xi > 1) 1.5 * (2 + 1 / (xi - 1)) else 4.5
                orden == 3 -> if (xi > 2) 3 + 1 / (xi - 1) + 2 / (xi - 2) else 5.0
                else -> orden.toDouble()
            }
            g = max(g, gi)
        }
        return g
    }

    /** Una realización de tau-leaping; devuelve el número de pasos (saltos y pasos exactos). */
    private fun unaTau(m: ModeloReacciones, x0: LongArray, rejilla: DoubleArray, rng: Rng, tray: Array<DoubleArray>, ctx: ContextoCalculo, restantes: Long): Long {
        val nr = m.red.reacciones.size
        val ns = x0.size
        val s = m.red.estequiometria
        val x = DoubleArray(ns) { x0[it].toDouble() }
        val a = DoubleArray(nr)
        val n = LongArray(nr)
        val nuevo = DoubleArray(ns)
        val reactivo = BooleanArray(ns) { i -> m.red.reacciones.any { it.reactivos[i] > 0 } }
        var t = 0.0
        var k = 0
        var pasos = 0L
        val t1 = rejilla.last()
        fun anotarHasta(tt: Double) { while (k < rejilla.size && rejilla[k] < tt) { x.copyInto(tray[k]); k++ } }
        while (t < t1 && k < rejilla.size) {
            pasos++
            if (pasos and 255 == 0L) ctx.punto()
            if (pasos > restantes) throw Problema(ErrorNumerico.LimiteEvaluaciones(MAX_EVENTOS))
            val a0 = propensiones(m, t, x, a)
            if (a0 == 0.0) break
            // τ de Cao, Gillespie y Petzold
            var tau = Double.POSITIVE_INFINITY
            for (i in 0 until ns) {
                if (!reactivo[i]) continue
                var mu = 0.0
                var sigma2 = 0.0
                for (j in 0 until nr) { val v = s[i][j]; if (v != 0) { mu += v * a[j]; sigma2 += v.toDouble() * v * a[j] } }
                val cota = max(EPSILON * x[i] / ordenG(m, i, x[i]), 1.0)
                if (mu != 0.0) tau = min(tau, cota / abs(mu))
                if (sigma2 > 0) tau = min(tau, cota * cota / sigma2)
            }
            if (tau < 10 / a0) {
                // pasos exactos de SSA
                repeat(100) {
                    if (t >= t1) return@repeat
                    val b0 = propensiones(m, t, x, a)
                    val tNuevo = if (b0 > 0) t - ln(rng.siguienteAbierto()) / b0 else Double.POSITIVE_INFINITY
                    anotarHasta(min(tNuevo, Double.MAX_VALUE))
                    if (tNuevo > t1) { t = t1; return@repeat }
                    var u = rng.siguienteAbierto() * b0
                    var j = 0
                    while (j < nr - 1 && u >= a[j]) { u -= a[j]; j++ }
                    while (a[j] == 0.0 && j > 0) j--
                    aplicar(m, x, j, 1)
                    negativas(m, x, j)
                    t = tNuevo
                }
                continue
            }
            tau = min(tau, t1 - t)
            while (true) {
                for (j in 0 until nr) n[j] = poisson(rng, a[j] * tau)
                for (i in 0 until ns) { var v = x[i]; for (j in 0 until nr) if (s[i][j] != 0) v += s[i][j] * n[j].toDouble(); nuevo[i] = v }
                if (nuevo.all { it >= 0 }) break
                tau /= 2
            }
            anotarHasta(t + tau)
            nuevo.copyInto(x)
            t += tau
        }
        while (k < rejilla.size) { x.copyInto(tray[k]); k++ }
        return pasos
    }
}
