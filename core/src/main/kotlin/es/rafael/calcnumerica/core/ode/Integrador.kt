package es.rafael.calcnumerica.core.ode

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
 * Integra y′ = f(t, y), y(t₀) = y₀ de t₀ a t₁ (también hacia atrás) con el método elegido (SPEC §13): los de paso fijo con h = (t₁ − t₀)/n,
 * Dormand-Prince adaptativo con salida densa. Error estimado: los de paso fijo repiten con h/2 (Richardson: (yₕ − y_{h/2})·2ᵖ/(2ᵖ − 1));
 * RK45 repite con rtol/10 y compara. Una función no definida o una solución que explota (singularidad) son fallos tipados, nunca un NaN.
 */
object Integrador {
    /** Como mucho se guardan unos tantos instantes de un método de paso fijo (los demás pasos se calculan pero no se guardan). */
    const val MAX_SALIDA_FIJO = 2000

    val METODOS: List<MetodoId> = listOf(
        MetodoId.EDO_EULER, MetodoId.EDO_RALSTON, MetodoId.EDO_HEUN, MetodoId.EDO_PUNTO_MEDIO, MetodoId.EDO_RK4, MetodoId.EDO_RK45,
        MetodoId.EDO_AB2, MetodoId.EDO_AB4, MetodoId.EDO_AB2_AM2, MetodoId.EDO_AB4_AM4,
    )

    /** El orden teórico de cada método (en RK45, el de la solución que se propaga). */
    fun orden(m: MetodoId): Int = TableroRK.de(m)?.orden ?: Adams.de(m)?.orden ?: if (m == MetodoId.EDO_RK45) 5 else throw IllegalArgumentException("$m no es un método de EDO")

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
        ctx.reservarCeldas(16L * sistema.dimension)
        return try {
            if (metodo == MetodoId.EDO_RK45) adaptativo(sistema, ev, t0, t1, y0, opciones, ctx) else fijo(metodo, sistema, ev, t0, t1, y0, opciones)
        } catch (e: EvaluadorEdo.NoDefinida) {
            Resultado.fallo(ev.error(e), evaluaciones = ev.evaluaciones)
        } catch (e: Explota) {
            Resultado.fallo(ErrorNumerico.ResultadoNoFinito("la solución crece sin límite cerca de t ≈ ${FormulaLegible.corto(e.t)}: parece una singularidad (la solución explota)"), evaluaciones = ev.evaluaciones)
        } catch (e: DormandPrince.Singularidad) {
            Resultado.fallo(ErrorNumerico.ResultadoNoFinito("el paso se hace demasiado pequeño cerca de t ≈ ${FormulaLegible.corto(e.t)}: la solución parece tener una singularidad allí"), evaluaciones = ev.evaluaciones)
        } catch (e: DormandPrince.DemasiadosPasos) {
            Resultado.fallo(ErrorNumerico.NoConverge(opciones.maxPasos.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(), opciones.maxPasos.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(), "se agotaron los pasos cerca de t ≈ ${FormulaLegible.corto(e.t)}; si el problema es rígido, usa un método implícito"), evaluaciones = ev.evaluaciones)
        }
    }

    private class Explota(val t: Double) : RuntimeException(null, null, false, false)

    // ---------- paso fijo ----------

    private fun fijo(metodo: MetodoId, sistema: SistemaEdo, ev: EvaluadorEdo, t0: Double, t1: Double, y0: DoubleArray, o: OpcionesEdo): Resultado<SolucionEdo> {
        val paso = o.paso ?: return Resultado.fallo(ErrorNumerico.ParametroInvalido("paso", "los métodos de paso fijo necesitan h"))
        if (!(paso > 0) || !paso.isFinite()) return Resultado.fallo(ErrorNumerico.ParametroInvalido("paso", "h debe ser positivo"))
        val largo = abs(t1 - t0)
        val nReal = ceil(largo / paso - 1e-9)
        if (nReal > o.maxPasos) return Resultado.fallo(ErrorNumerico.ParametroInvalido("paso", "con h = ${FormulaLegible.corto(paso)} harían falta ${FormulaLegible.corto(nReal)} pasos (máximo ${o.maxPasos}): usa un paso mayor o RK45"))
        val n = max(1, nReal.toInt())
        val avisos = ArrayList<Aviso>()
        val h = (t1 - t0) / n
        if (abs(abs(h) - paso) > 1e-9 * paso) avisos.add(Aviso(CodigoAviso.GENERAL, "el paso se ajustó a h = ${FormulaLegible.corto(abs(h))} para que $n pasos lleguen exactamente a t₁"))
        val (ts, ys) = integrarFijo(metodo, ev, t0, t1, y0, n, registrar = true)
        val final = ys.last()
        val p = orden(metodo)
        var errorEstimado: ErrorEstimado? = null
        var comprobacion: Comprobacion? = null
        if (o.comprobar && 2L * n <= o.maxPasos) {
            val fino = integrarFijo(metodo, ev, t0, t1, y0, 2 * n, registrar = false).second.last()
            var dif = 0.0
            var escala = 0.0
            for (i in final.indices) { dif = max(dif, abs(final[i] - fino[i])); escala = max(escala, abs(fino[i])) }
            val absoluto = dif * 2.0.pow(p) / (2.0.pow(p) - 1)
            val relativo = if (escala > 0) absoluto / escala else null
            errorEstimado = ErrorEstimado(absoluto, relativo, OrigenError.DIFERENCIA_ENTRE_MALLAS)
            val rel = relativo ?: absoluto
            comprobacion = Comprobacion("repetir con h/2 (error estimado de Richardson con orden $p)", rel <= 1e-4, rel)
            if (rel > 1e-4) avisos.add(Aviso(CodigoAviso.PRECISION_LIMITADA, "con h/2 la solución final cambia un ${FormulaLegible.corto(rel * 100)} %: el paso es demasiado grande para esta precisión"))
        }
        return Resultado.exito(
            SolucionEdo(sistema.nombres, ts, ys, n.toLong(), 0), CriterioParada.PasosFijos(n.toLong()), metodo,
            errorEstimado = errorEstimado, iteraciones = n, evaluaciones = ev.evaluaciones, avisos = avisos, comprobacion = comprobacion,
        )
    }

    /** n pasos de h = (t₁ − t₀)/n; guarda todos los instantes (o una muestra si son más de [MAX_SALIDA_FIJO]) si [registrar]. */
    private fun integrarFijo(metodo: MetodoId, ev: EvaluadorEdo, t0: Double, t1: Double, y0: DoubleArray, n: Int, registrar: Boolean): Pair<DoubleArray, List<DoubleArray>> {
        val dim = y0.size
        val h = (t1 - t0) / n
        val cada = if (n <= MAX_SALIDA_FIJO) 1 else (n + MAX_SALIDA_FIJO - 1) / MAX_SALIDA_FIJO
        val ts = ArrayList<Double>()
        val ys = ArrayList<DoubleArray>()
        var y = y0.copyOf()
        ts.add(t0); ys.add(y.copyOf())
        fun tiempo(k: Int) = if (k == n) t1 else t0 + k * h
        fun guardar(k: Int, v: DoubleArray) {
            for (x in v) if (!x.isFinite() || abs(x) > 1e150) throw Explota(tiempo(k))
            if (k == n || (registrar && k % cada == 0)) { ts.add(tiempo(k)); ys.add(v.copyOf()) }
        }
        val rk = TableroRK.de(metodo)
        val k = Array(4) { DoubleArray(dim) }
        val aux = DoubleArray(dim)
        val nuevo = DoubleArray(dim)
        if (rk != null) {
            for (paso in 1..n) {
                rk.paso(ev, tiempo(paso - 1), y, h, k, aux, nuevo)
                y = nuevo.copyOf()
                guardar(paso, y)
            }
        } else {
            val ad = checkNotNull(Adams.de(metodo))
            val q = ad.pasos
            val f = ArrayDeque<DoubleArray>() // fₙ, fₙ₋₁, … (el más reciente primero)
            f.addFirst(DoubleArray(dim).also { ev.ev(t0, y, it) })
            var paso = 0
            // arranque con RK4 del mismo paso
            while (paso < minOf(q - 1, n)) {
                TableroRK.RK4.paso(ev, tiempo(paso), y, h, k, aux, nuevo)
                paso++
                y = nuevo.copyOf()
                guardar(paso, y)
                f.addFirst(DoubleArray(dim).also { ev.ev(tiempo(paso), y, it) })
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
                y = pred.copyOf()
                guardar(paso, y)
                f.addFirst(DoubleArray(dim).also { ev.ev(t, y, it) })
                while (f.size > q) f.removeLast()
            }
        }
        return ts.toDoubleArray() to ys
    }

    // ---------- RK45 ----------

    private fun adaptativo(sistema: SistemaEdo, ev: EvaluadorEdo, t0: Double, t1: Double, y0: DoubleArray, o: OpcionesEdo, ctx: ContextoCalculo): Resultado<SolucionEdo> {
        if (!(o.rtol >= 1e-14 && o.rtol < 1)) return Resultado.fallo(ErrorNumerico.ParametroInvalido("tolerancia relativa", "debe estar entre 1e-14 y 1"))
        if (o.atol != null && !(o.atol >= 0 && o.atol.isFinite())) return Resultado.fallo(ErrorNumerico.ParametroInvalido("tolerancia absoluta", "debe ser ≥ 0"))
        if (o.puntosSalida !in 2..100_000) return Resultado.fallo(ErrorNumerico.ParametroInvalido("puntos de salida", "deben estar entre 2 y 100000"))
        val atol = o.atol ?: (o.rtol * escala(ev, t0, t1, y0))
        if (atol == 0.0 && y0.all { it == 0.0 }) return Resultado.fallo(ErrorNumerico.ParametroInvalido("tolerancia absoluta", "con y₀ = 0 la tolerancia absoluta no puede ser 0"))
        val s = DormandPrince.integrar(ev, t0, t1, y0, o.rtol, atol, o.puntosSalida, o.maxPasos, ctx)
        val avisos = ArrayList<Aviso>()
        var errorEstimado: ErrorEstimado? = null
        var comprobacion: Comprobacion? = null
        val final = s.y.last()
        if (o.comprobar && o.rtol / 10 >= 1e-15) {
            val fino = DormandPrince.integrar(ev, t0, t1, y0, o.rtol / 10, atol / 10, 2, o.maxPasos, ctx).y.last()
            var dif = 0.0
            var esc = 0.0
            for (i in final.indices) { dif = max(dif, abs(final[i] - fino[i])); esc = max(esc, abs(fino[i])) }
            val relativo = if (esc > 0) dif / esc else null
            errorEstimado = ErrorEstimado(dif, relativo, OrigenError.DIFERENCIA_ENTRE_MALLAS)
            val rel = relativo ?: dif
            val limite = max(1000 * o.rtol, 1e-12)
            comprobacion = Comprobacion("repetir con tolerancias 10 veces menores", rel <= limite, rel)
            if (rel > limite) avisos.add(Aviso(CodigoAviso.PRECISION_LIMITADA, "con tolerancias 10 veces menores la solución final cambia un ${FormulaLegible.corto(rel * 100)} %: el problema es sensible (o mal condicionado) y el error real supera la tolerancia"))
        }
        if (s.rechazados > s.aceptados) avisos.add(Aviso(CodigoAviso.RIGIDEZ, "se rechazaron más pasos (${s.rechazados}) de los que se aceptaron (${s.aceptados}): el problema podría ser rígido"))
        return Resultado.exito(
            SolucionEdo(sistema.nombres, s.t, s.y, s.aceptados, s.rechazados), CriterioParada.ToleranciaCombinada(atol, o.rtol), MetodoId.EDO_RK45,
            errorEstimado = errorEstimado, iteraciones = s.aceptados.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(), evaluaciones = ev.evaluaciones, avisos = avisos, comprobacion = comprobacion,
        )
    }

    /** La escala del problema: máx(‖y₀‖∞, ‖f(t₀, y₀)‖∞·|t₁ − t₀|), o 1 si las dos son 0. */
    private fun escala(ev: EvaluadorEdo, t0: Double, t1: Double, y0: DoubleArray): Double {
        val f0 = DoubleArray(y0.size)
        ev.ev(t0, y0, f0)
        var s = 0.0
        for (v in y0) s = max(s, abs(v))
        for (v in f0) s = max(s, abs(v) * abs(t1 - t0))
        return if (s > 0) s else 1.0
    }
}
