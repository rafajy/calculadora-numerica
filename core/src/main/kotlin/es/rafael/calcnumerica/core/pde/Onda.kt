package es.rafael.calcnumerica.core.pde

import es.rafael.calcnumerica.core.plataforma.toDouble
import java.lang.Math
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.Comprobacion
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorEstimado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.OrigenError
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.linalg.contextoPorOmision
import kotlin.math.abs
import kotlin.math.max

/** u_tt = c²·u_xx en [a, b] × [0, t], con u(x, 0) = [inicial], u_t(x, 0) = [velocidad] y una condición en cada extremo (funciones de t). */
data class ProblemaOnda(
    val c: Double,
    val a: Double,
    val b: Double,
    val t: Double,
    val inicial: (Double) -> Double,
    val velocidad: (Double) -> Double,
    val izquierda: Frontera,
    val derecha: Frontera,
)

/**
 * Ecuación de onda 1D con el esquema de salto de rana (centrado en x y en t, orden 2):
 *   u^{n+1} = 2u^n − u^{n−1} + C²·δ²u^n,  C = c·Δt/Δx (número de Courant),
 * y el primer paso por Taylor, u¹ = u⁰ + Δt·v + (C²/2)·δ²u⁰. Estable si C ≤ 1 (condición de Courant-Friedrichs-Lewy, 1928); con C = 1 es exacto en
 * los nodos. Neumann y Robin con un punto fantasma; con Robin que disipa, C²·(1 + Δx·s/2) ≤ 1 (ver [Edp.disipacion]). LeVeque, «Finite Difference
 * Methods for ODEs and PDEs», cap. 10.
 */
object Onda {
    private class Integrada(val final: DoubleArray, val tiempos: DoubleArray, val perfiles: List<DoubleArray>)

    fun resolver(problema: ProblemaOnda, nx: Int, nt: Int, ctx: ContextoCalculo = contextoPorOmision()): Resultado<SolucionEvolucion> {
        validar(problema, nx, nt)?.let { return Resultado.fallo(it) }
        val p = problema.copy(izquierda = Edp.normalizar(problema.izquierda), derecha = Edp.normalizar(problema.derecha))
        val h = (p.b - p.a) / nx
        val dt = p.t / nt
        val courant = p.c * dt / h
        val avisos = ArrayList<Aviso>()
        val s = Edp.disipacion(p.izquierda, p.derecha)
        val factor = 1 + h * s / 2
        val limite = 1 / kotlin.math.sqrt(factor)
        val conRobin = if (s > 0) " (con la condición de Robin, C ≤ 1/√(1 + Δx·|c_u/c_d|/2) = ${Calor.redondeo(limite)})" else ""
        if (courant * courant * factor > 1 + 1e-12) {
            val pasos = Math.ceil(p.c * p.t / (h * limite)).toLong()
            avisos.add(Aviso(CodigoAviso.GENERAL, "Número de Courant C = c·Δt/Δx = ${Calor.redondeo(courant)}${if (s > 0) conRobin else " > 1"}: el salto de rana es inestable. Use al menos $pasos pasos de tiempo."))
        }
        avisos.addAll(Edp.avisosEnergia(listOf(Triple(p.izquierda, true, "del extremo izquierdo"), Triple(p.derecha, false, "del extremo derecho")), "la oscilación puede crecer con el tiempo."))
        val principal = try {
            integrar(p, nx, nt, guardar = true, ctx)
        } catch (e: Edp.NoDefinida) {
            return Resultado.fallo(e.error)
        } catch (e: Calor.Inestable) {
            return Resultado.fallo(
                ErrorNumerico.RupturaMetodo(
                    "la solución crece sin control (${e.donde}): el número de Courant C = c·Δt/Δx = ${Calor.redondeo(courant)}" +
                        when {
                            courant * courant * factor <= 1 + 1e-12 -> ""
                            s > 0 -> "$conRobin es demasiado grande; use más pasos de tiempo"
                            else -> " es mayor que 1; use más pasos de tiempo"
                        },
                ),
                avisos = avisos,
            )
        }
        var errorEst: ErrorEstimado? = null
        var comprobacion: Comprobacion? = null
        if ((2L * nx + 1) * 2 * nt <= Calor.MAX_TRABAJO) {
            try {
                val fina = integrar(p, 2 * nx, 2 * nt, guardar = false, ctx)
                val diff = (0..nx).maxOf { abs(principal.final[it] - fina.final[2 * it]) }
                val escala = max(Edp.maxAbs(principal.final), Edp.maxAbs(fina.final))
                errorEst = ErrorEstimado(diff, if (escala > 0) diff / escala else null, OrigenError.DIFERENCIA_ENTRE_MALLAS)
                comprobacion = Comprobacion("malla de ${2 * nx} intervalos y ${2 * nt} pasos", diff <= 0.01 * escala || diff == 0.0, if (escala > 0) diff / escala else diff)
            } catch (e: Edp.NoDefinida) {
                avisos.add(Aviso(CodigoAviso.GENERAL, "No se pudo comparar con una malla más fina: ${e.error.mensaje}"))
            } catch (_: Calor.Inestable) {
                avisos.add(Aviso(CodigoAviso.GENERAL, "En la malla más fina el esquema es inestable: no hay error estimado."))
            }
        } else {
            avisos.add(Aviso(CodigoAviso.GENERAL, "La malla es demasiado grande para repetirla más fina: no hay error estimado."))
        }
        val x = DoubleArray(nx + 1) { p.a + it * h }
        return Resultado.exito(
            SolucionEvolucion(x, principal.tiempos, principal.perfiles, principal.final, p.t, courant, nt),
            CriterioParada.PasosFijos(nt.toLong()), MetodoId.EDP_ONDA,
            errorEstimado = errorEst, iteraciones = nt, evaluaciones = ctx.evaluaciones, avisos = avisos, comprobacion = comprobacion,
        )
    }

    private fun validar(p: ProblemaOnda, nx: Int, nt: Int): ErrorNumerico? {
        if (!(p.c.isFinite() && p.c > 0)) return ErrorNumerico.ParametroInvalido("c", "debe ser positiva (es ${p.c})")
        Edp.intervalo("[a, b]", p.a, p.b)?.let { return it }
        if (!(p.t.isFinite() && p.t > 0)) return ErrorNumerico.ParametroInvalido("tiempo final", "debe ser positivo (es ${p.t})")
        if (nx < 2 || nx > 100_000) return ErrorNumerico.ParametroInvalido("intervalos en x", "debe estar entre 2 y 100000 (es $nx)")
        if (nt < 1 || nt > 10_000_000) return ErrorNumerico.ParametroInvalido("pasos de tiempo", "debe estar entre 1 y 10⁷ (es $nt)")
        if ((nx + 1L) * nt > Calor.MAX_TRABAJO) return ErrorNumerico.ParametroInvalido("malla", "(intervalos + 1) × pasos no puede pasar de ${Calor.MAX_TRABAJO}")
        return Edp.validar(p.izquierda, "izquierda") ?: Edp.validar(p.derecha, "derecha")
    }

    private fun integrar(p: ProblemaOnda, nx: Int, nt: Int, guardar: Boolean, ctx: ContextoCalculo): Integrada {
        val n = nx + 1
        val h = (p.b - p.a) / nx
        val dt = p.t / nt
        val c2 = (p.c * dt / h).let { it * it }
        val x = DoubleArray(n) { p.a + it * h }
        val dirIzq = p.izquierda is Frontera.Dirichlet
        val dirDer = p.derecha is Frontera.Dirichlet
        var escala = 0.0
        fun dato(v: Double, factor: Double = 1.0): Double { escala = max(escala, abs(v) * factor); return v }
        /** El valor de Dirichlet, o el γ de Neumann y Robin (u′ = γ − σ·u). */
        fun borde(f: Frontera, t: Double, lado: String): Double {
            val g = Edp.evaluar(f.valor, t, "la condición $lado", ctx)
            escala = max(escala, Edp.magnitud(f, g, p.b - p.a))
            return if (f is Frontera.Dirichlet) g else Edp.gamma(f, g)
        }
        val sIzq = Edp.sigma(p.izquierda)
        val sDer = Edp.sigma(p.derecha)
        val u0 = DoubleArray(n) { dato(Edp.evaluar(p.inicial, x[it], "la posición inicial", ctx)) }
        val v0 = DoubleArray(n) { dato(Edp.evaluar(p.velocidad, x[it], "la velocidad inicial", ctx), p.t) }
        if (dirIzq) u0[0] = borde(p.izquierda, 0.0, "izquierda")
        if (dirDer) u0[nx] = borde(p.derecha, 0.0, "derecha")
        /** δ²u con los puntos fantasma de Neumann y Robin (u_x = γ − σ·u en el extremo, con γ en el instante t). */
        fun lap(u: DoubleArray, i: Int, gIzq: Double, gDer: Double): Double = when (i) {
            0 -> 2 * u[1] - (2 - 2 * h * sIzq) * u[0] - 2 * h * gIzq
            nx -> 2 * u[nx - 1] - (2 + 2 * h * sDer) * u[nx] + 2 * h * gDer
            else -> u[i - 1] - 2 * u[i] + u[i + 1]
        }
        val guardados = if (guardar) Edp.pasosGuardados(nt) else intArrayOf(nt)
        val tiempos = DoubleArray(guardados.size) { guardados[it] * dt }
        val perfiles = ArrayList<DoubleArray>(guardados.size)
        var siguiente = 0
        if (guardados[0] == 0) { if (guardar) perfiles.add(u0.copyOf()); siguiente = 1 }
        var gIzq = if (!dirIzq) borde(p.izquierda, 0.0, "izquierda") else 0.0
        var gDer = if (!dirDer) borde(p.derecha, 0.0, "derecha") else 0.0
        var anterior = u0
        var actual = DoubleArray(n)
        for (k in 0 until nt) {
            if (k and 63 == 0) { ctx.punto(); ctx.progreso(k.toDouble() / nt, null) }
            val t1 = if (k == nt - 1) p.t else (k + 1) * dt
            val nuevo = DoubleArray(n)
            if (k == 0) {
                for (i in 0 until n) nuevo[i] = u0[i] + dt * v0[i] + 0.5 * c2 * lap(u0, i, gIzq, gDer)
            } else {
                for (i in 0 until n) nuevo[i] = 2 * actual[i] - anterior[i] + c2 * lap(actual, i, gIzq, gDer)
            }
            if (dirIzq) nuevo[0] = borde(p.izquierda, t1, "izquierda") else gIzq = borde(p.izquierda, t1, "izquierda")
            if (dirDer) nuevo[nx] = borde(p.derecha, t1, "derecha") else gDer = borde(p.derecha, t1, "derecha")
            val m = Edp.maxAbs(nuevo)
            if (!m.isFinite() || m > Edp.CRECIMIENTO_INESTABLE * max(escala, Double.MIN_VALUE)) throw Calor.Inestable("|u| = $m en t = $t1")
            if (k == 0) { actual = nuevo } else { anterior = actual; actual = nuevo }
            if (siguiente < guardados.size && guardados[siguiente] == k + 1) { if (guardar) perfiles.add(actual.copyOf()); siguiente++ }
        }
        return Integrada(if (nt == 0) u0 else actual, tiempos, perfiles)
    }
}
