package es.rafael.calcnumerica.core.pde

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.formato.formatearRaiz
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

/** u_t = α·u_xx + f(x, t) en [a, b] × [0, t], con u(x, 0) = [inicial] y una condición en cada extremo (funciones de t). */
data class ProblemaCalor(
    val alfa: Double,
    val a: Double,
    val b: Double,
    val t: Double,
    val inicial: (Double) -> Double,
    val izquierda: Frontera,
    val derecha: Frontera,
    val fuente: ((Double, Double) -> Double)? = null,
)

/** Los tres casos del método θ: explícito (θ = 0), implícito (θ = 1) y Crank–Nicolson (θ = ½). */
enum class EsquemaCalor(val theta: Double, val metodo: MetodoId) {
    EXPLICITO(0.0, MetodoId.EDP_CALOR_EXPLICITO),
    IMPLICITO(1.0, MetodoId.EDP_CALOR_IMPLICITO),
    CRANK_NICOLSON(0.5, MetodoId.EDP_CALOR_CRANK_NICOLSON),
}

/**
 * Ecuación del calor 1D por diferencias finitas: δ²u centrada en x (orden 2) y el método θ en t,
 *   (u^{n+1} − u^n)/Δt = α·[θ·δ²u^{n+1} + (1 − θ)·δ²u^n]/Δx² + θ·f^{n+1} + (1 − θ)·f^n,
 * con un sistema tridiagonal (Thomas) por paso. Neumann y Robin con un punto fantasma (orden 2). Estable sin condición si θ ≥ ½; con θ < ½ exige
 * r·(1 − 2θ)·(1 + Δx·s/2) ≤ ½, r = α·Δt/Δx², con s el |c_u/c_d| de un borde de Robin que disipa (0 sin Robin; ver [Edp.disipacion]).
 * Crank (1947); Morton y Mayers, «Numerical Solution of PDEs», cap. 2.
 */
object Calor {
    /** Como mucho, nodos × pasos de una resolución (más es lento en un móvil). */
    const val MAX_TRABAJO = 50_000_000L

    private class Integrada(val final: DoubleArray, val tiempos: DoubleArray, val perfiles: List<DoubleArray>)

    fun resolver(problema: ProblemaCalor, nx: Int, nt: Int, esquema: EsquemaCalor, ctx: ContextoCalculo = contextoPorOmision()): Resultado<SolucionEvolucion> {
        validar(problema, nx, nt)?.let { return Resultado.fallo(it) }
        val p = problema.copy(izquierda = Edp.normalizar(problema.izquierda), derecha = Edp.normalizar(problema.derecha))
        val h = (p.b - p.a) / nx
        val dt = p.t / nt
        val r = p.alfa * dt / (h * h)
        val theta = esquema.theta
        val avisos = ArrayList<Aviso>()
        // con Robin que disipa, el autovalor extremo crece: el límite pasa de r ≤ ½ a r·(1 + Δx·s/2) ≤ ½
        val s = Edp.disipacion(p.izquierda, p.derecha)
        val factor = 1 + h * s / 2
        val limiteRobin = if (s > 0) " (con la condición de Robin, r ≤ 1/(2 + Δx·|c_u/c_d|) = ${redondeo(0.5 / factor)})" else ""
        if (r * (1 - 2 * theta) * factor > 0.5) {
            val cota = if (s > 0) "Δt ≤ Δx²/(α·(2 + Δx·|c_u/c_d|))" else "Δt ≤ Δx²/(2α)"
            avisos.add(Aviso(CodigoAviso.GENERAL, "r = α·Δt/Δx² = ${redondeo(r)}$limiteRobin: el esquema explícito es inestable con este paso. Use más pasos de tiempo ($cota) o un esquema implícito."))
        }
        avisos.addAll(Edp.avisosEnergia(listOf(Triple(p.izquierda, true, "del extremo izquierdo"), Triple(p.derecha, false, "del extremo derecho")), "la solución puede crecer con el tiempo."))
        if (theta == 0.5 && r > 1) {
            avisos.add(Aviso(CodigoAviso.GENERAL, "Crank–Nicolson con r = ${redondeo(r)} > 1 puede oscilar al principio si el dato inicial no es suave (esquinas o saltos)."))
        }
        val principal = try {
            integrar(p, nx, nt, theta, guardar = true, ctx)
        } catch (e: Edp.NoDefinida) {
            return Resultado.fallo(e.error)
        } catch (e: Inestable) {
            val consejo = when {
                theta >= 0.5 -> ""
                s > 0 -> "$limiteRobin; use más pasos de tiempo o un esquema implícito"
                else -> " > ½; use Δt ≤ Δx²/(2α) o un esquema implícito"
            }
            return Resultado.fallo(ErrorNumerico.RupturaMetodo("la solución crece sin control (${e.donde}): el esquema es inestable con r = α·Δt/Δx² = ${redondeo(r)}$consejo"), avisos = avisos)
        }
        // error estimado: la misma ecuación en una malla el doble de fina (y Δt que mantiene la razón de los errores)
        val factorT = if (theta == 0.5) 2 else 4
        var errorEst: ErrorEstimado? = null
        var comprobacion: Comprobacion? = null
        if ((2L * nx + 1) * nt * factorT <= MAX_TRABAJO) {
            try {
                val fina = integrar(p, 2 * nx, nt * factorT, theta, guardar = false, ctx)
                val diff = (0..nx).maxOf { abs(principal.final[it] - fina.final[2 * it]) }
                val escala = max(Edp.maxAbs(principal.final), Edp.maxAbs(fina.final))
                errorEst = ErrorEstimado(diff, if (escala > 0) diff / escala else null, OrigenError.DIFERENCIA_ENTRE_MALLAS)
                comprobacion = Comprobacion("malla de ${2 * nx} intervalos y ${nt * factorT} pasos", diff <= 0.01 * escala || diff == 0.0, if (escala > 0) diff / escala else diff)
            } catch (e: Edp.NoDefinida) {
                avisos.add(Aviso(CodigoAviso.GENERAL, "No se pudo comparar con una malla más fina: ${e.error.mensaje}"))
            } catch (_: Inestable) {
                avisos.add(Aviso(CodigoAviso.GENERAL, "En la malla más fina el esquema es inestable: no hay error estimado."))
            }
        } else {
            avisos.add(Aviso(CodigoAviso.GENERAL, "La malla es demasiado grande para repetirla más fina: no hay error estimado."))
        }
        val x = DoubleArray(nx + 1) { p.a + it * h }
        return Resultado.exito(
            SolucionEvolucion(x, principal.tiempos, principal.perfiles, principal.final, p.t, r, nt),
            CriterioParada.PasosFijos(nt.toLong()), esquema.metodo,
            errorEstimado = errorEst, iteraciones = nt, evaluaciones = ctx.evaluaciones, avisos = avisos, comprobacion = comprobacion,
        )
    }

    private fun validar(p: ProblemaCalor, nx: Int, nt: Int): ErrorNumerico? {
        if (!(p.alfa.isFinite() && p.alfa > 0)) return ErrorNumerico.ParametroInvalido("α", "debe ser positiva (es ${p.alfa})")
        Edp.intervalo("[a, b]", p.a, p.b)?.let { return it }
        if (!(p.t.isFinite() && p.t > 0)) return ErrorNumerico.ParametroInvalido("tiempo final", "debe ser positivo (es ${p.t})")
        if (nx < 2 || nx > 100_000) return ErrorNumerico.ParametroInvalido("intervalos en x", "debe estar entre 2 y 100000 (es $nx)")
        if (nt < 1 || nt > 10_000_000) return ErrorNumerico.ParametroInvalido("pasos de tiempo", "debe estar entre 1 y 10⁷ (es $nt)")
        if ((nx + 1L) * nt > MAX_TRABAJO) return ErrorNumerico.ParametroInvalido("malla", "(intervalos + 1) × pasos no puede pasar de $MAX_TRABAJO")
        return Edp.validar(p.izquierda, "izquierda") ?: Edp.validar(p.derecha, "derecha")
    }

    internal class Inestable(val donde: String) : Exception()

    private fun integrar(p: ProblemaCalor, nx: Int, nt: Int, theta: Double, guardar: Boolean, ctx: ContextoCalculo): Integrada {
        val n = nx + 1
        val h = (p.b - p.a) / nx
        val dt = p.t / nt
        val r = p.alfa * dt / (h * h)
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
        var u = DoubleArray(n) { dato(Edp.evaluar(p.inicial, x[it], "la condición inicial", ctx)) }
        if (dirIzq) u[0] = borde(p.izquierda, 0.0, "izquierda")
        if (dirDer) u[nx] = borde(p.derecha, 0.0, "derecha")
        val fuente = p.fuente
        var fAnt = if (fuente != null) DoubleArray(n) { dato(Edp.evaluar2(fuente, x[it], 0.0, "la fuente f", ctx), p.t) } else null
        val guardados = if (guardar) Edp.pasosGuardados(nt) else intArrayOf(nt)
        val tiempos = DoubleArray(guardados.size) { guardados[it] * dt }
        val perfiles = ArrayList<DoubleArray>(guardados.size)
        var siguiente = 0
        if (guardados[0] == 0) { if (guardar) perfiles.add(u.copyOf()); siguiente = 1 }
        val ai = DoubleArray(n)
        val bi = DoubleArray(n)
        val ci = DoubleArray(n)
        val d = DoubleArray(n)
        val cp = DoubleArray(n)
        val gIzq0 = if (!dirIzq) borde(p.izquierda, 0.0, "izquierda") else 0.0
        val gDer0 = if (!dirDer) borde(p.derecha, 0.0, "derecha") else 0.0
        var gIzqAnt = gIzq0
        var gDerAnt = gDer0
        for (k in 0 until nt) {
            if (k and 63 == 0) { ctx.punto(); ctx.progreso(k.toDouble() / nt, null) }
            val t0 = k * dt
            val t1 = if (k == nt - 1) p.t else (k + 1) * dt
            val fNueva = if (fuente != null) DoubleArray(n) { dato(Edp.evaluar2(fuente, x[it], t1, "la fuente f", ctx), p.t) } else null
            val gIzq = if (!dirIzq) borde(p.izquierda, t1, "izquierda") else 0.0
            val gDer = if (!dirDer) borde(p.derecha, t1, "derecha") else 0.0
            for (i in 0 until n) {
                // δ²u^n con el punto fantasma en los extremos de Neumann y Robin
                val lap = when {
                    i == 0 -> 2 * u[1] - (2 - 2 * h * sIzq) * u[0] - 2 * h * gIzqAnt
                    i == nx -> 2 * u[nx - 1] - (2 + 2 * h * sDer) * u[nx] + 2 * h * gDerAnt
                    else -> u[i - 1] - 2 * u[i] + u[i + 1]
                }
                var e = u[i] + (1 - theta) * r * lap
                if (fuente != null) e += dt * ((1 - theta) * fAnt!![i] + theta * fNueva!![i])
                ai[i] = -theta * r; bi[i] = 1 + 2 * theta * r; ci[i] = -theta * r; d[i] = e
            }
            // extremos
            if (dirIzq) {
                ai[0] = 0.0; bi[0] = 1.0; ci[0] = 0.0; d[0] = borde(p.izquierda, t1, "izquierda")
            } else {
                bi[0] = 1 + theta * r * (2 - 2 * h * sIzq); ci[0] = -2 * theta * r; d[0] -= theta * r * 2 * h * gIzq
            }
            if (dirDer) {
                ai[nx] = 0.0; bi[nx] = 1.0; ci[nx] = 0.0; d[nx] = borde(p.derecha, t1, "derecha")
            } else {
                bi[nx] = 1 + theta * r * (2 + 2 * h * sDer); ai[nx] = -2 * theta * r; d[nx] += theta * r * 2 * h * gDer
            }
            ai[0] = 0.0
            ci[nx] = 0.0
            Edp.thomas(ai, bi, ci, d, cp)
            u = d.copyOf()
            val m = Edp.maxAbs(u)
            if (!m.isFinite() || m > Edp.CRECIMIENTO_INESTABLE * max(escala, Double.MIN_VALUE)) throw Inestable("|u| = $m en t = $t1")
            fAnt = fNueva
            gIzqAnt = gIzq
            gDerAnt = gDer
            if (siguiente < guardados.size && guardados[siguiente] == k + 1) { if (guardar) perfiles.add(u.copyOf()); siguiente++ }
        }
        return Integrada(u, tiempos, perfiles)
    }

    internal fun redondeo(v: Double): String = if (abs(v) >= 0.01 && abs(v) < 1e5) "%.3g".formatearRaiz(v) else "%.3e".formatearRaiz(v)
}
