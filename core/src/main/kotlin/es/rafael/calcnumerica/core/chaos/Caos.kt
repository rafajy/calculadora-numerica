package es.rafael.calcnumerica.core.chaos

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.plataforma.ExcepcionLigera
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
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.sqrt

/** El espectro de Lyapunov (de mayor a menor), si es [caotico] (λ₁ > 0) y la dimensión de Kaplan–Yorke; [trayectoria]: una muestra del atractor. */
class EspectroLyapunov internal constructor(val exponentes: DoubleArray, val trayectoria: List<DoubleArray>, val evolucion: List<DoubleArray>, val tiempos: DoubleArray) : ConSalidas {
    val caotico: Boolean get() = exponentes[0] > 0.01
    /** D = j + (λ₁ + … + λⱼ)/|λⱼ₊₁| con j el mayor índice de suma ≥ 0. */
    val dimensionKaplanYorke: Double get() {
        var s = 0.0
        for (j in exponentes.indices) {
            if (s + exponentes[j] < 0) return j + s / abs(exponentes[j])
            s += exponentes[j]
        }
        return exponentes.size.toDouble()
    }

    override fun salidas(): List<Salida> = listOf(Salida("exponentes de Lyapunov", Valor.Vector(exponentes)), Salida("dimensión de Kaplan–Yorke", Valor.Escalar(dimensionKaplanYorke)))
}

/** Los cortes con la sección de Poincaré: [puntos] (estado completo) y sus [tiempos]. */
class SeccionPoincare internal constructor(val puntos: List<DoubleArray>, val tiempos: DoubleArray, val trayectoria: List<DoubleArray>) : ConSalidas {
    override fun salidas(): List<Salida> = listOf(
        Salida("cortes", Valor.Escalar(puntos.size.toDouble())),
        Salida("puntos", Valor.Tabla(listOf("t") + (puntos.firstOrNull()?.indices ?: 0 until 1).map { "y${it + 1}" }, puntos.indices.map { doubleArrayOf(tiempos[it]) + puntos[it] })),
    )
}

/** La órbita del mapa de Hénon ([xs], [ys]) y sus dos exponentes de Lyapunov. */
class OrbitaHenon internal constructor(val xs: DoubleArray, val ys: DoubleArray, val exponentes: DoubleArray) : ConSalidas {
    override fun salidas(): List<Salida> = listOf(Salida("exponentes de Lyapunov", Valor.Vector(exponentes)))
}

/**
 * **Caos en sistemas continuos** (fase 25G, PM10; Benettin, Galgani, Giorgilli y Strelcyn, Meccanica 15, 1980; Wolf, Swift, Swinney y Vastano,
 * Physica D 16, 1985; Strogatz, *Nonlinear Dynamics and Chaos*, caps. 9–12): el espectro de Lyapunov de y′ = f(t, y) integrando con RK4 la
 * ecuación variacional V′ = J·V (J·v por diferencias centradas direccionales) y reortonormalizando V por Gram–Schmidt en cada paso; la sección
 * de Poincaré (cortes de un plano yᵢ = c en sentido creciente, afinados por bisección del paso); el mapa de Hénon y sus exponentes.
 */
object Caos {
    private const val MAX_PASOS = 5_000_000L

    private fun rk4(f: (Double, DoubleArray) -> DoubleArray, t: Double, y: DoubleArray, h: Double): DoubleArray {
        val n = y.size
        val k1 = f(t, y)
        val y2 = DoubleArray(n) { y[it] + 0.5 * h * k1[it] }
        val k2 = f(t + 0.5 * h, y2)
        val y3 = DoubleArray(n) { y[it] + 0.5 * h * k2[it] }
        val k3 = f(t + 0.5 * h, y3)
        val y4 = DoubleArray(n) { y[it] + h * k3[it] }
        val k4 = f(t + h, y4)
        return DoubleArray(n) { y[it] + h / 6 * (k1[it] + 2 * k2[it] + 2 * k3[it] + k4[it]) }
    }

    private fun validar(y0: DoubleArray, paso: Double, tiempo: Double): ErrorNumerico.ParametroInvalido? = when {
        y0.isEmpty() || y0.any { !it.isFinite() } -> ErrorNumerico.ParametroInvalido("estado inicial", "un valor finito por variable")
        !(paso > 0) || !paso.isFinite() -> ErrorNumerico.ParametroInvalido("paso", "debe ser positivo")
        !(tiempo > 0) || !tiempo.isFinite() -> ErrorNumerico.ParametroInvalido("tiempo", "debe ser positivo")
        tiempo / paso > MAX_PASOS -> ErrorNumerico.ParametroInvalido("paso", "como mucho $MAX_PASOS pasos (tiempo/paso)")
        else -> null
    }

    private class Explota(val t: Double) : ExcepcionLigera(null)

    private fun comprobar(y: DoubleArray, t: Double) { for (v in y) if (!v.isFinite() || abs(v) > 1e100) throw Explota(t) }

    /** El espectro de Lyapunov con [paso] fijo: [transitorio] sin medir y luego [tiempo] midiendo. */
    fun lyapunov(
        f: (Double, DoubleArray) -> DoubleArray, y0: DoubleArray, paso: Double, transitorio: Double, tiempo: Double,
        ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados),
    ): Resultado<EspectroLyapunov> {
        validar(y0, paso, tiempo)?.let { return Resultado.fallo(it) }
        if (!(transitorio >= 0) || transitorio / paso > MAX_PASOS) return Resultado.fallo(ErrorNumerico.ParametroInvalido("transitorio", "debe ser ≥ 0"))
        val n = y0.size
        if (f(0.0, y0).size != n) return Resultado.fallo(ErrorNumerico.ParametroInvalido("ecuaciones", "f debe dar $n valores"))
        var y = y0.copyOf()
        var t = 0.0
        try {
            val nt = (transitorio / paso).toLong()
            for (k in 0 until nt) { if (k % 4096 == 0L) ctx.punto(); y = rk4(f, t, y, paso); t += paso; comprobar(y, t) }
            // estado aumentado: y y las n columnas de V (V = I)
            val aum = DoubleArray(n + n * n)
            for (i in 0 until n) aum[i] = y[i]
            for (j in 0 until n) aum[n + j * n + j] = 1.0
            val g = { tt: Double, z: DoubleArray ->
                val yy = z.copyOf(n)
                val fy = f(tt, yy)
                val r = DoubleArray(n + n * n)
                for (i in 0 until n) r[i] = fy[i]
                for (j in 0 until n) {
                    var nv = 0.0
                    for (i in 0 until n) nv += z[n + j * n + i] * z[n + j * n + i]
                    nv = sqrt(nv)
                    if (nv == 0.0) continue
                    val eps = 1e-6 * (1 + sqrt(yy.sumOf { it * it })) / nv
                    val ym = DoubleArray(n) { yy[it] + eps * z[n + j * n + it] }
                    val yp = DoubleArray(n) { yy[it] - eps * z[n + j * n + it] }
                    val fm = f(tt, ym); val fp = f(tt, yp)
                    for (i in 0 until n) r[n + j * n + i] = (fm[i] - fp[i]) / (2 * eps)
                }
                r
            }
            val sumas = DoubleArray(n)
            val pasos = (tiempo / paso).toLong()
            val trayectoria = ArrayList<DoubleArray>()
            val evolucion = ArrayList<DoubleArray>()
            val tiempos = ArrayList<Double>()
            val cada = max(1L, pasos / 4000)
            val cadaEvol = max(1L, pasos / 200)
            var z = aum
            val t0 = t
            for (k in 1..pasos) {
                if (k % 1024 == 0L) { ctx.punto(); ctx.contarEvaluaciones(1024 * 4 * (1 + 2 * n)) }
                z = rk4(g, t, z, paso)
                t = t0 + k * paso
                // Gram–Schmidt modificado
                for (j in 0 until n) {
                    for (q in 0 until j) {
                        var d = 0.0
                        for (i in 0 until n) d += z[n + j * n + i] * z[n + q * n + i]
                        for (i in 0 until n) z[n + j * n + i] -= d * z[n + q * n + i]
                    }
                    var nr = 0.0
                    for (i in 0 until n) nr += z[n + j * n + i] * z[n + j * n + i]
                    nr = sqrt(nr)
                    if (!(nr > 0) || !nr.isFinite()) throw Explota(t)
                    sumas[j] += ln(nr)
                    for (i in 0 until n) z[n + j * n + i] /= nr
                }
                comprobar(z.copyOf(n), t)
                if (k % cada == 0L) trayectoria.add(z.copyOf(n))
                if (k % cadaEvol == 0L) { evolucion.add(DoubleArray(n) { sumas[it] / (k * paso) }); tiempos.add(k * paso) }
            }
            val exps = DoubleArray(n) { sumas[it] / (pasos * paso) }
            return Resultado.exito(
                EspectroLyapunov(exps, trayectoria, evolucion, tiempos.toDoubleArray()), CriterioParada.PasosFijos(pasos), MetodoId.CAOS_LYAPUNOV_EDO,
                iteraciones = pasos.toInt(), evaluaciones = pasos * 4 * (1 + 2 * n),
            )
        } catch (e: Explota) {
            return Resultado.fallo(ErrorNumerico.ResultadoNoFinito("la trayectoria crece sin límite cerca de t = ${e.t}: no hay atractor acotado"))
        }
    }

    /** Los cortes con el plano y[[plano]] = [valor] en sentido creciente durante [tiempo]. */
    fun poincare(
        f: (Double, DoubleArray) -> DoubleArray, y0: DoubleArray, plano: Int, valor: Double, paso: Double, tiempo: Double,
        ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados),
    ): Resultado<SeccionPoincare> {
        validar(y0, paso, tiempo)?.let { return Resultado.fallo(it) }
        if (plano !in y0.indices) return Resultado.fallo(ErrorNumerico.ParametroInvalido("plano", "la variable ${plano + 1} no existe"))
        var y = y0.copyOf()
        var t = 0.0
        val puntos = ArrayList<DoubleArray>()
        val ts = ArrayList<Double>()
        val tray = ArrayList<DoubleArray>()
        val pasos = (tiempo / paso).toLong()
        val cada = max(1L, pasos / 4000)
        try {
            for (k in 1..pasos) {
                if (k % 4096 == 0L) ctx.punto()
                val nuevo = rk4(f, t, y, paso)
                comprobar(nuevo, t + paso)
                val g0 = y[plano] - valor
                val g1 = nuevo[plano] - valor
                if (g0 < 0 && g1 >= 0) {
                    // bisección en la fracción del paso
                    var lo = 0.0; var hi = 1.0
                    repeat(60) {
                        if (hi - lo > 1e-15) {
                            val m = (lo + hi) / 2
                            if (rk4(f, t, y, m * paso)[plano] - valor < 0) lo = m else hi = m
                        }
                    }
                    val p = rk4(f, t, y, hi * paso)
                    p[plano] = valor
                    puntos.add(p); ts.add(t + hi * paso)
                }
                y = nuevo
                t = k * paso
                if (k % cada == 0L) tray.add(y.copyOf())
            }
        } catch (e: Explota) {
            return Resultado.fallo(ErrorNumerico.ResultadoNoFinito("la trayectoria crece sin límite cerca de t = ${e.t}"))
        }
        return Resultado.exito(SeccionPoincare(puntos, ts.toDoubleArray(), tray), CriterioParada.PasosFijos(pasos), MetodoId.CAOS_POINCARE, iteraciones = pasos.toInt())
    }

    /** El mapa de Hénon x′ = 1 − a x² + y, y′ = b x: la órbita desde (0, 0) tras 1000 iteraciones de transitorio, y sus exponentes. */
    fun henon(a: Double, b: Double, iteraciones: Int, guardar: Int = 20_000): Resultado<OrbitaHenon> {
        if (!a.isFinite() || !b.isFinite() || b == 0.0) return Resultado.fallo(ErrorNumerico.ParametroInvalido("parámetros", "a y b finitos, b ≠ 0"))
        if (iteraciones !in 100..10_000_000) return Resultado.fallo(ErrorNumerico.ParametroInvalido("iteraciones", "entre 100 y 10⁷"))
        var x = 0.0; var y = 0.0
        repeat(1000) {
            val nx = 1 - a * x * x + y; y = b * x; x = nx
            if (!x.isFinite() || abs(x) > 1e6) return Resultado.fallo(ErrorNumerico.ResultadoNoFinito("la órbita escapa al infinito: con a = $a y b = $b no hay atractor acotado"))
        }
        // vectores tangentes: e1, e2 por Gram–Schmidt
        var u1 = 1.0; var u2 = 0.0; var v1 = 0.0; var v2 = 1.0
        var s1 = 0.0; var s2 = 0.0
        val g = minOf(guardar, iteraciones)
        val xs = DoubleArray(g); val ys = DoubleArray(g)
        val cada = max(1, iteraciones / g)
        var k2 = 0
        for (k in 0 until iteraciones) {
            // J = [[−2ax, 1], [b, 0]]
            val a11 = -2 * a * x
            val nu1 = a11 * u1 + u2; val nu2 = b * u1
            val nv1 = a11 * v1 + v2; val nv2 = b * v1
            val r1 = sqrt(nu1 * nu1 + nu2 * nu2)
            u1 = nu1 / r1; u2 = nu2 / r1
            val d = nv1 * u1 + nv2 * u2
            var w1 = nv1 - d * u1; var w2 = nv2 - d * u2
            val r2 = sqrt(w1 * w1 + w2 * w2)
            w1 /= r2; w2 /= r2
            v1 = w1; v2 = w2
            s1 += ln(r1); s2 += ln(r2)
            val nx = 1 - a * x * x + y; y = b * x; x = nx
            if (!x.isFinite() || abs(x) > 1e6) return Resultado.fallo(ErrorNumerico.ResultadoNoFinito("la órbita escapa al infinito"))
            if (k % cada == 0 && k2 < g) { xs[k2] = x; ys[k2] = y; k2++ }
        }
        return Resultado.exito(
            OrbitaHenon(xs.copyOf(k2), ys.copyOf(k2), doubleArrayOf(s1 / iteraciones, s2 / iteraciones)), CriterioParada.PasosFijos(iteraciones.toLong()), MetodoId.CAOS_HENON,
            iteraciones = iteraciones,
        )
    }
}
