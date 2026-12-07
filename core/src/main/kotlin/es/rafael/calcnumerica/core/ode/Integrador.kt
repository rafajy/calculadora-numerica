package es.rafael.calcnumerica.core.ode

import es.rafael.calcnumerica.core.plataforma.ExcepcionLigera
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.Comprobacion
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorEstimado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.OrigenError
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.interp.FormulaLegible
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.pow

/**
 * Integra y′ = f(t, y), y(t₀) = y₀ de t₀ a t₁ (también hacia atrás) con el método elegido (SPEC §13):
 * - de paso fijo (h = (t₁ − t₀)/n): Runge-Kutta explícitos, Adams y predictor-corrector, y los implícitos Euler, trapecio y BDF2 (Newton interno);
 * - adaptativos: Dormand-Prince (con detector de rigidez) y trapecio y BDF2 de paso variable.
 * Eventos g(t, y) = 0 en todos (con la salida densa propia o la de Hermite). Error estimado: los de paso fijo repiten con h/2 (Richardson);
 * los adaptativos, con tolerancias 10 veces menores. Una función no definida, una solución que explota o un Newton interno que no converge
 * son fallos tipados, nunca un NaN.
 */
object Integrador {
    /** Como mucho se guardan unos tantos instantes de un método de paso fijo (los demás pasos se calculan pero no se guardan). */
    const val MAX_SALIDA_FIJO = 2000

    val METODOS: List<MetodoId> = listOf(
        MetodoId.EDO_EULER, MetodoId.EDO_RALSTON, MetodoId.EDO_HEUN, MetodoId.EDO_PUNTO_MEDIO, MetodoId.EDO_RK4, MetodoId.EDO_RK45,
        MetodoId.EDO_AB2, MetodoId.EDO_AB4, MetodoId.EDO_AB2_AM2, MetodoId.EDO_AB4_AM4,
        MetodoId.EDO_EULER_IMPLICITO, MetodoId.EDO_TRAPECIO_IMPLICITO, MetodoId.EDO_BDF2, MetodoId.EDO_TRAPECIO_ADAPTATIVO, MetodoId.EDO_BDF2_ADAPTATIVO,
        MetodoId.EDO_VERLET, MetodoId.EDO_YOSHIDA4, MetodoId.EDO_PUNTO_MEDIO_IMPLICITO, // fase 23D
    )

    /** Los de paso variable (piden tolerancias en lugar de h). */
    fun esAdaptativo(m: MetodoId): Boolean = m == MetodoId.EDO_RK45 || m == MetodoId.EDO_TRAPECIO_ADAPTATIVO || m == MetodoId.EDO_BDF2_ADAPTATIVO

    /** El orden teórico de cada método (en RK45, el de la solución que se propaga). */
    fun orden(m: MetodoId): Int = TableroRK.de(m)?.orden ?: Adams.de(m)?.orden ?: when (m) {
        MetodoId.EDO_RK45 -> 5
        MetodoId.EDO_EULER_IMPLICITO -> 1
        MetodoId.EDO_TRAPECIO_IMPLICITO, MetodoId.EDO_BDF2, MetodoId.EDO_TRAPECIO_ADAPTATIVO, MetodoId.EDO_BDF2_ADAPTATIVO -> 2
        MetodoId.EDO_VERLET, MetodoId.EDO_PUNTO_MEDIO_IMPLICITO -> 2
        MetodoId.EDO_YOSHIDA4 -> 4
        else -> throw IllegalArgumentException("$m no es un método de EDO")
    }

    /** Auditoría 2026-11-29 (BUG-001): el aviso de los estados que tapan variables o funciones de la sesión. */
    fun avisoTapadas(tapadas: List<String>) = Aviso(
        CodigoAviso.GENERAL,
        tapadas.joinToString(", ") { "«$it»" } + (if (tapadas.size == 1) " es un estado de la EDO y tapa" else " son estados de la EDO y tapan") +
            " a la variable o función de la sesión con el mismo nombre (dentro de la EDO vale el estado)",
    )

    fun resolver(
        metodo: MetodoId,
        sistema: SistemaEdo,
        t0: Double,
        t1: Double,
        y0: DoubleArray,
        opciones: OpcionesEdo = OpcionesEdo(),
        ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados),
    ): Resultado<SolucionEdo> {
        require(metodo in METODOS) { "$metodo no es un método de EDO de valor inicial" }
        if (y0.size != sistema.dimension) return Resultado.fallo(ErrorNumerico.ParametroInvalido("condiciones iniciales", "hacen falta ${sistema.dimension} valores (${sistema.nombres.joinToString(", ")}) y hay ${y0.size}"))
        y0.indexOfFirst { !it.isFinite() }.takeIf { it >= 0 }?.let { return Resultado.fallo(ErrorNumerico.ParametroInvalido("condiciones iniciales", "el valor inicial de ${sistema.nombres[it]} no es finito")) }
        if (!t0.isFinite() || !t1.isFinite()) return Resultado.fallo(ErrorNumerico.ParametroInvalido("intervalo", "t₀ y t₁ deben ser finitos"))
        if (t0 == t1) return Resultado.fallo(ErrorNumerico.ParametroInvalido("intervalo", "t₀ y t₁ deben ser distintos"))
        val ev = EvaluadorEdo(sistema, ctx)
        ctx.reservarCeldas(16L * sistema.dimension * (sistema.dimension + 1))
        return try {
            val r = if (esAdaptativo(metodo)) adaptativo(metodo, sistema, ev, t0, t1, y0, opciones, ctx) else fijo(metodo, sistema, ev, t0, t1, y0, opciones, ctx)
            if (sistema.tapadas.isEmpty()) r else r.conAviso(avisoTapadas(sistema.tapadas))
        } catch (e: EvaluadorEdo.NoDefinida) {
            Resultado.fallo(ev.error(e), evaluaciones = ev.evaluaciones)
        } catch (e: EventoNoDefinido) {
            Resultado.fallo(ErrorNumerico.FuncionNoDefinida(e.t, "la función del evento no está definida (o no es finita) en t = ${FormulaLegible.corto(e.t)}"), evaluaciones = ev.evaluaciones)
        } catch (e: Explota) {
            Resultado.fallo(ErrorNumerico.ResultadoNoFinito("la solución crece sin límite cerca de t ≈ ${FormulaLegible.corto(e.t)}: parece una singularidad (la solución explota) o el paso es demasiado grande para un método explícito (¿problema rígido?)"), evaluaciones = ev.evaluaciones)
        } catch (e: NewtonNoConverge) {
            Resultado.fallo(ErrorNumerico.NoConverge(20, 20, "el Newton interno no converge en el paso que llega a t ≈ ${FormulaLegible.corto(e.t)}: reduce h o usa un método adaptativo"), evaluaciones = ev.evaluaciones)
        } catch (e: DormandPrince.Singularidad) {
            Resultado.fallo(ErrorNumerico.ResultadoNoFinito("el paso se hace demasiado pequeño cerca de t ≈ ${FormulaLegible.corto(e.t)}: la solución parece tener una singularidad allí"), evaluaciones = ev.evaluaciones)
        } catch (e: DormandPrince.DemasiadosPasos) {
            val m = opciones.maxPasos.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
            Resultado.fallo(ErrorNumerico.NoConverge(m, m, "se agotaron los pasos cerca de t ≈ ${FormulaLegible.corto(e.t)}; si el problema es rígido, usa un método implícito"), evaluaciones = ev.evaluaciones)
        }
    }

    private class Explota(val t: Double) : ExcepcionLigera(null)

    /** La escala del problema: máx(‖y₀‖∞, [factor]·‖f(t₀, y₀)‖∞·|t₁ − t₀|), o 1 si las dos son 0. */
    private fun escala(ev: EvaluadorEdo, t0: Double, t1: Double, y0: DoubleArray, factor: Double = 1.0): Double {
        val f0 = DoubleArray(y0.size)
        ev.ev(t0, y0, f0)
        var s = 0.0
        for (v in y0) s = max(s, abs(v))
        for (v in f0) s = max(s, factor * abs(v) * abs(t1 - t0))
        return if (s > 0) s else 1.0
    }

    /** f(t, y) en cada instante de salida (para guardar la solución como spline); `null` si no se puede. */
    private fun derivadas(ev: EvaluadorEdo, ts: DoubleArray, ys: List<DoubleArray>): List<DoubleArray>? = try {
        ts.indices.map { k -> DoubleArray(ys[k].size).also { ev.ev(ts[k], ys[k], it) } }
    } catch (e: EvaluadorEdo.NoDefinida) {
        null
    }

    // ---------- paso fijo ----------

    private class Recorrido(val t: DoubleArray, val y: List<DoubleArray>, val pasos: Int, val eventos: List<EventoEdo>, val detenido: Boolean)

    private fun fijo(metodo: MetodoId, sistema: SistemaEdo, ev: EvaluadorEdo, t0: Double, t1: Double, y0: DoubleArray, o: OpcionesEdo, ctx: ContextoCalculo): Resultado<SolucionEdo> {
        val paso = o.paso ?: return Resultado.fallo(ErrorNumerico.ParametroInvalido("paso", "los métodos de paso fijo necesitan h"))
        if ((metodo == MetodoId.EDO_VERLET || metodo == MetodoId.EDO_YOSHIDA4) && !sistema.mecanico) {
            return Resultado.fallo(ErrorNumerico.ProblemaIncompatible("Störmer–Verlet y Yoshida necesitan un sistema mecánico q″ = a(t, q): todas las ecuaciones de orden 2 y sin velocidades (x′) en el lado derecho; para los demás sistemas usa el punto medio implícito"))
        }
        if (!(paso > 0) || !paso.isFinite()) return Resultado.fallo(ErrorNumerico.ParametroInvalido("paso", "h debe ser positivo"))
        val largo = abs(t1 - t0)
        val nReal = ceil(largo / paso - 1e-9)
        if (nReal > o.maxPasos) return Resultado.fallo(ErrorNumerico.ParametroInvalido("paso", "con h = ${FormulaLegible.corto(paso)} harían falta ${FormulaLegible.corto(nReal)} pasos (máximo ${o.maxPasos}): usa un paso mayor o un método adaptativo"))
        val n = max(1, nReal.toInt())
        val avisos = ArrayList<Aviso>()
        val h = (t1 - t0) / n
        if (abs(abs(h) - paso) > 1e-9 * paso) avisos.add(Aviso(CodigoAviso.GENERAL, "el paso se ajustó a h = ${FormulaLegible.corto(abs(h))} para que $n pasos lleguen exactamente a t₁"))
        val esc = escala(ev, t0, t1, y0)
        val detector = o.evento?.let { DetectorEventos(it, o.eventoTerminal, ctx) }
        val r = recorrerFijo(metodo, ev, t0, t1, y0, n, registrar = true, esc, detector)
        val final = r.y.last()
        val p = orden(metodo)
        var errorEstimado: ErrorEstimado? = null
        var comprobacion: Comprobacion? = null
        if (r.detenido) {
            avisos.add(Aviso(CodigoAviso.GENERAL, "la integración se detuvo en el evento de t = ${FormulaLegible.corto(r.t.last())} (sin estimación del error con h/2)"))
        } else if (o.comprobar && 2L * n <= o.maxPasos) {
            val fino = recorrerFijo(metodo, ev, t0, t1, y0, 2 * n, registrar = false, esc, null).y.last()
            var dif = 0.0
            var escalaFinal = 0.0
            for (i in final.indices) { dif = max(dif, abs(final[i] - fino[i])); escalaFinal = max(escalaFinal, abs(fino[i])) }
            val absoluto = dif * 2.0.pow(p) / (2.0.pow(p) - 1)
            val relativo = if (escalaFinal > 0) absoluto / escalaFinal else null
            errorEstimado = ErrorEstimado(absoluto, relativo, OrigenError.DIFERENCIA_ENTRE_MALLAS)
            val rel = relativo ?: absoluto
            comprobacion = Comprobacion("repetir con h/2 (error estimado de Richardson con orden $p)", rel <= 1e-4, rel)
            if (rel > 1e-4) avisos.add(Aviso(CodigoAviso.PRECISION_LIMITADA, "con h/2 la solución final cambia un ${FormulaLegible.corto(rel * 100)} %: el paso es demasiado grande para esta precisión"))
        }
        return Resultado.exito(
            SolucionEdo(sistema.nombres, r.t, r.y, r.pasos.toLong(), 0, derivadas(ev, r.t, r.y), r.eventos), CriterioParada.PasosFijos(r.pasos.toLong()), metodo,
            errorEstimado = errorEstimado, iteraciones = r.pasos, evaluaciones = ev.evaluaciones, avisos = avisos, comprobacion = comprobacion,
        )
    }

    /** n pasos de h = (t₁ − t₀)/n; guarda todos los instantes (o una muestra) si [registrar]; para en un evento terminal. */
    private fun recorrerFijo(metodo: MetodoId, ev: EvaluadorEdo, t0: Double, t1: Double, y0: DoubleArray, n: Int, registrar: Boolean, esc: Double, detector: DetectorEventos?): Recorrido {
        val dim = y0.size
        val h = (t1 - t0) / n
        val cada = if (n <= MAX_SALIDA_FIJO) 1 else (n + MAX_SALIDA_FIJO - 1) / MAX_SALIDA_FIJO
        val ts = ArrayList<Double>()
        val ys = ArrayList<DoubleArray>()
        var y = y0.copyOf()
        ts.add(t0); ys.add(y.copyOf())
        fun tiempo(k: Int) = if (k == n) t1 else t0 + k * h
        var fActual: DoubleArray? = null
        if (detector != null) {
            detector.inicio(t0, y)
            fActual = DoubleArray(dim).also { ev.ev(t0, y, it) }
        }
        /** Guarda el paso k (y revisa los eventos con la salida densa de Hermite); devuelve el evento terminal si lo hay. */
        fun guardar(k: Int, anterior: DoubleArray, v: DoubleArray, fNueva: DoubleArray?): EventoEdo? {
            for (x in v) if (!x.isFinite() || abs(x) > 1e150) throw Explota(tiempo(k))
            if (detector != null) {
                val fb = fNueva ?: DoubleArray(dim).also { ev.ev(tiempo(k), v, it) }
                val denso = DetectorEventos.hermite(tiempo(k - 1), anterior, checkNotNull(fActual), tiempo(k), v, fb)
                fActual = fb
                val e = detector.paso(tiempo(k - 1), tiempo(k), v, denso)
                if (e != null) { ts.add(e.t); ys.add(e.y); return e }
            }
            if (k == n || (registrar && k % cada == 0)) { ts.add(tiempo(k)); ys.add(v.copyOf()) }
            return null
        }
        fun fin(pasos: Int, detenido: Boolean) = Recorrido(ts.toDoubleArray(), ys, pasos, detector?.eventos?.toList().orEmpty(), detenido)
        val rk = TableroRK.de(metodo)
        val k = Array(4) { DoubleArray(dim) }
        val aux = DoubleArray(dim)
        val nuevo = DoubleArray(dim)
        if (rk != null) {
            for (paso in 1..n) {
                rk.paso(ev, tiempo(paso - 1), y, h, k, aux, nuevo)
                val anterior = y
                y = nuevo.copyOf()
                if (guardar(paso, anterior, y, null) != null) return fin(paso, true)
            }
            return fin(n, false)
        }
        val ad = Adams.de(metodo)
        if (ad != null) {
            val q = ad.pasos
            val f = ArrayDeque<DoubleArray>() // fₙ, fₙ₋₁, … (el más reciente primero)
            f.addFirst(DoubleArray(dim).also { ev.ev(t0, y, it) })
            var paso = 0
            while (paso < minOf(q - 1, n)) { // arranque con RK4 del mismo paso
                TableroRK.RK4.paso(ev, tiempo(paso), y, h, k, aux, nuevo)
                paso++
                val anterior = y
                y = nuevo.copyOf()
                val fn = DoubleArray(dim).also { ev.ev(tiempo(paso), y, it) }
                f.addFirst(fn)
                if (guardar(paso, anterior, y, fn) != null) return fin(paso, true)
            }
            val pred = DoubleArray(dim)
            val fPred = DoubleArray(dim)
            while (paso < n) {
                for (i in 0 until dim) {
                    var s = 0.0
                    for (j in 0 until q) s += ad.explicito[j] * f[j][i]
                    pred[i] = y[i] + h * s
                }
                val t = tiempo(paso + 1)
                val am = ad.implicito
                if (am != null) {
                    ev.ev(t, pred, fPred)
                    for (i in 0 until dim) {
                        var s = am[0] * fPred[i]
                        for (j in 1 until am.size) s += am[j] * f[j - 1][i]
                        pred[i] = y[i] + h * s
                    }
                }
                paso++
                val anterior = y
                y = pred.copyOf()
                val fn = DoubleArray(dim).also { ev.ev(t, y, it) }
                f.addFirst(fn)
                while (f.size > q) f.removeLast()
                if (guardar(paso, anterior, y, fn) != null) return fin(paso, true)
            }
            return fin(n, false)
        }
        // fase 23D: los simplécticos
        if (metodo == MetodoId.EDO_VERLET || metodo == MetodoId.EDO_YOSHIDA4) {
            val pesos = if (metodo == MetodoId.EDO_VERLET) doubleArrayOf(1.0) else Simplecticos.PESOS_YOSHIDA4
            val acel = DoubleArray(dim).also { ev.ev(t0, y, it) }
            for (paso in 1..n) {
                val anterior = y
                y = y.copyOf()
                var t = tiempo(paso - 1)
                for (w in pesos) { Simplecticos.verlet(ev, t, y, w * h, acel); t += w * h }
                if (guardar(paso, anterior, y, null) != null) return fin(paso, true)
            }
            return fin(n, false)
        }
        if (metodo == MetodoId.EDO_PUNTO_MEDIO_IMPLICITO) {
            for (paso in 1..n) {
                val anterior = y
                y = Simplecticos.puntoMedio(ev, tiempo(paso - 1), y, h, esc) ?: throw NewtonNoConverge(tiempo(paso))
                if (guardar(paso, anterior, y, null) != null) return fin(paso, true)
            }
            return fin(n, false)
        }
        // implícitos de paso fijo: z = ψ + hγ·f(tₙ₊₁, z) con Newton interno; predicción de Euler
        var yPrevio: DoubleArray? = null
        var fy = DoubleArray(dim).also { ev.ev(t0, y, it) }
        for (paso in 1..n) {
            val t = tiempo(paso)
            val bdf = metodo == MetodoId.EDO_BDF2 && yPrevio != null
            val (psi, gamma) = when {
                metodo == MetodoId.EDO_EULER_IMPLICITO -> y.copyOf() to 1.0
                bdf -> { val yp = checkNotNull(yPrevio); DoubleArray(dim) { (4 * y[it] - yp[it]) / 3 } to 2.0 / 3 }
                else -> DoubleArray(dim) { y[it] + 0.5 * h * fy[it] } to 0.5 // trapecio (y primer paso de BDF2)
            }
            val pred = DoubleArray(dim) { y[it] + h * fy[it] }
            val z = NewtonInterno.resolver(ev, t, psi, h * gamma, pred, esc) ?: throw NewtonNoConverge(t)
            val fz = DoubleArray(dim).also { ev.ev(t, z, it) }
            yPrevio = y
            val anterior = y
            y = z
            fy = fz
            if (guardar(paso, anterior, y, fz) != null) return fin(paso, true)
        }
        return fin(n, false)
    }

    // ---------- adaptativos ----------

    private fun adaptativo(metodo: MetodoId, sistema: SistemaEdo, ev: EvaluadorEdo, t0: Double, t1: Double, y0: DoubleArray, o: OpcionesEdo, ctx: ContextoCalculo): Resultado<SolucionEdo> {
        if (!(o.rtol >= 1e-14 && o.rtol < 1)) return Resultado.fallo(ErrorNumerico.ParametroInvalido("tolerancia relativa", "debe estar entre 1e-14 y 1"))
        if (o.atol != null && !(o.atol >= 0 && o.atol.isFinite())) return Resultado.fallo(ErrorNumerico.ParametroInvalido("tolerancia absoluta", "debe ser ≥ 0"))
        if (o.puntosSalida !in 2..100_000) return Resultado.fallo(ErrorNumerico.ParametroInvalido("puntos de salida", "deben estar entre 2 y 100000"))
        val esc = escala(ev, t0, t1, y0)
        val inicial = escala(ev, t0, t1, y0, 1e-3)
        if (o.atol == 0.0 && y0.all { it == 0.0 }) return Resultado.fallo(ErrorNumerico.ParametroInvalido("tolerancia absoluta", "con y₀ = 0 la tolerancia absoluta no puede ser 0"))
        val atol = ToleranciaAbsoluta(o.atol, o.rtol, inicial)
        val detector = o.evento?.let { DetectorEventos(it, o.eventoTerminal, ctx) }
        class Pasada(val t: DoubleArray, val y: List<DoubleArray>, val aceptados: Long, val rechazados: Long, val rigido: Double?)
        fun pasada(rtol: Double, atol: ToleranciaAbsoluta, puntos: Int, det: DetectorEventos?): Pasada = when (metodo) {
            MetodoId.EDO_RK45 -> DormandPrince.integrar(ev, t0, t1, y0, rtol, atol, puntos, o.maxPasos, ctx, det).let { Pasada(it.t, it.y, it.aceptados, it.rechazados, it.rigidoDesde) }
            else -> AdaptativoImplicito.integrar(metodo == MetodoId.EDO_BDF2_ADAPTATIVO, ev, t0, t1, y0, rtol, atol, esc, puntos, o.maxPasos, det, ctx).let { Pasada(it.t, it.y, it.aceptados, it.rechazados, null) }
        }
        val s = pasada(o.rtol, atol, o.puntosSalida, detector)
        val avisos = ArrayList<Aviso>()
        var errorEstimado: ErrorEstimado? = null
        var comprobacion: Comprobacion? = null
        val final = s.y.last()
        val detenido = detector != null && o.eventoTerminal && detector.eventos.isNotEmpty()
        if (detenido) {
            avisos.add(Aviso(CodigoAviso.GENERAL, "la integración se detuvo en el evento de t = ${FormulaLegible.corto(s.t.last())} (sin estimación del error con tolerancias menores)"))
        } else if (o.comprobar && o.rtol / 10 >= 1e-15) {
            val fino = pasada(o.rtol / 10, ToleranciaAbsoluta(o.atol?.div(10), o.rtol / 10, inicial), 2, null).y.last()
            var dif = 0.0
            var e = 0.0
            for (i in final.indices) { dif = max(dif, abs(final[i] - fino[i])); e = max(e, abs(fino[i])) }
            val relativo = if (e > 0) dif / e else null
            errorEstimado = ErrorEstimado(dif, relativo, OrigenError.DIFERENCIA_ENTRE_MALLAS)
            val rel = relativo ?: dif
            val limite = max(1000 * o.rtol, 1e-12)
            comprobacion = Comprobacion("repetir con tolerancias 10 veces menores", rel <= limite, rel)
            if (rel > limite) avisos.add(Aviso(CodigoAviso.PRECISION_LIMITADA, "con tolerancias 10 veces menores la solución final cambia un ${FormulaLegible.corto(rel * 100)} %: el problema es sensible (o mal condicionado) y el error real supera la tolerancia"))
        }
        val rigido = s.rigido
        if (rigido != null) {
            avisos.add(Aviso(CodigoAviso.RIGIDEZ, "el problema parece rígido desde t ≈ ${FormulaLegible.corto(rigido)}: el paso lo limita la estabilidad, no la precisión; un implícito (BDF2 o trapecio adaptativos) lo resolverá con muchos menos pasos"))
        } else if (s.rechazados > s.aceptados) {
            avisos.add(Aviso(CodigoAviso.RIGIDEZ, "se rechazaron más pasos (${s.rechazados}) de los que se aceptaron (${s.aceptados}): el problema podría ser rígido"))
        }
        return Resultado.exito(
            SolucionEdo(sistema.nombres, s.t, s.y, s.aceptados, s.rechazados, derivadas(ev, s.t, s.y), detector?.eventos?.toList().orEmpty()),
            CriterioParada.ToleranciaCombinada(atol.valor(), o.rtol), metodo,
            errorEstimado = errorEstimado, iteraciones = s.aceptados.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(), evaluaciones = ev.evaluaciones, avisos = avisos, comprobacion = comprobacion,
        )
    }
}
