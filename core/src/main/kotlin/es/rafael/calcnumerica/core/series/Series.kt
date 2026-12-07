package es.rafael.calcnumerica.core.series

import es.rafael.calcnumerica.core.plataforma.toDouble
import java.lang.Math
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.Comprobacion
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorEstimado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.OrigenError
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Traza
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.linalg.contextoPorOmision
import kotlin.math.abs
import kotlin.math.max

/** El término k-ésimo de una serie (NaN o infinito = no definido). */
fun interface Termino {
    fun en(k: Long): Double
}

/** Cómo se acelera una serie infinita (fase 17D). */
enum class MetodoSerie(val metodo: MetodoId?) {
    /** Prueba todas, se queda con la de menor error y la contrasta con otra. */
    AUTOMATICO(null),
    LEVIN(MetodoId.SERIES_LEVIN),
    WYNN(MetodoId.SERIES_WYNN),
    AITKEN(MetodoId.SERIES_AITKEN),
    RICHARDSON(MetodoId.SERIES_RICHARDSON),
}

/** El valor de una suma (o producto) con los términos usados. */
class SumaSerie internal constructor(val valor: Double, val terminos: Long) : ConSalidas {
    override fun salidas() = listOf(Salida("suma", Valor.Escalar(valor)), Salida("términos", Valor.Escalar(terminos.toDouble())))
    override fun toString() = "SumaSerie($valor, $terminos términos)"
}

/**
 * Sumas finitas y series infinitas (fase 17D). Una serie infinita se suma con transformaciones de sucesiones que extrapolan sus sumas parciales:
 * - **Levin u** (Levin, 1973; Fessler, Ford y Smith, 1983): la más general, acelera tanto las alternadas como las de convergencia logarítmica (Σ1/k²);
 * - **épsilon de Wynn** (Wynn, 1956) y **Δ² de Aitken iterado**: muy buenas en las alternadas y geométricas, inútiles en las logarítmicas;
 * - **Richardson** en n = 2ʲ: supone que la cola es una serie de potencias de 1/n.
 *
 * Una serie divergente NO se da como convergente: si los términos no tienden a 0 se dice; si ninguna transformación se estabiliza (la armónica), es un
 * fallo. En automático se elige la estimación de menor error y se contrasta con la de otro método.
 */
object Series {
    private const val EPS = 2.220446049250313e-16
    const val MAX_TERMINOS_FINITA = 10_000_000L

    /** Σ a(k) para k = [desde]…[hasta], con suma compensada de Neumaier. */
    fun finita(termino: Termino, desde: Long, hasta: Long, ctx: ContextoCalculo = contextoPorOmision()): Resultado<SumaSerie> {
        val n = hasta - desde + 1
        if (n <= 0) return Resultado.exito(SumaSerie(0.0, 0), CriterioParada.MetodoDirecto, MetodoId.SERIES_SUMA_FINITA)
        if (n > MAX_TERMINOS_FINITA) return Resultado.fallo(ErrorNumerico.ParametroInvalido("términos", "como mucho $MAX_TERMINOS_FINITA (hay $n)"))
        var s = 0.0
        var c = 0.0
        for (k in desde..hasta) {
            if ((k - desde) % 4096 == 0L) ctx.punto()
            val a = termino.en(k)
            if (!a.isFinite()) return Resultado.fallo(ErrorNumerico.FuncionNoDefinida(k.toDouble(), "el término de k = $k no está definido"))
            val t = s + a
            c += if (abs(s) >= abs(a)) (s - t) + a else (a - t) + s
            s = t
        }
        ctx.contarEvaluaciones(n.toInt())
        return Resultado.exito(SumaSerie(s + c, n), CriterioParada.MetodoDirecto, MetodoId.SERIES_SUMA_FINITA)
    }

    /** Π a(k) para k = [desde]…[hasta]. */
    fun producto(termino: Termino, desde: Long, hasta: Long, ctx: ContextoCalculo = contextoPorOmision()): Resultado<SumaSerie> {
        val n = hasta - desde + 1
        if (n <= 0) return Resultado.exito(SumaSerie(1.0, 0), CriterioParada.MetodoDirecto, MetodoId.SERIES_SUMA_FINITA)
        if (n > MAX_TERMINOS_FINITA) return Resultado.fallo(ErrorNumerico.ParametroInvalido("términos", "como mucho $MAX_TERMINOS_FINITA (hay $n)"))
        var p = 1.0
        for (k in desde..hasta) {
            if ((k - desde) % 4096 == 0L) ctx.punto()
            val a = termino.en(k)
            if (!a.isFinite()) return Resultado.fallo(ErrorNumerico.FuncionNoDefinida(k.toDouble(), "el factor de k = $k no está definido"))
            p *= a
        }
        if (!p.isFinite()) return Resultado.fallo(ErrorNumerico.ResultadoNoFinito("el producto se desborda"))
        return Resultado.exito(SumaSerie(p, n), CriterioParada.MetodoDirecto, MetodoId.SERIES_SUMA_FINITA)
    }

    /** Una estimación de una transformación: valor, error (diferencia de las dos últimas) y la tabla de lo hecho. */
    private class Estimacion(val metodo: MetodoSerie, val valor: Double, val error: Double, val convergio: Boolean, val terminos: Long, val traza: Traza)

    /** Σ_{k ≥ desde} a(k), con [metodo] y tolerancia relativa [tolRel]. */
    fun infinita(termino: Termino, desde: Long, metodo: MetodoSerie, tolRel: Double = 1e-10, ctx: ContextoCalculo = contextoPorOmision()): Resultado<SumaSerie> {
        if (!(tolRel > 0 && tolRel < 1)) return Resultado.fallo(ErrorNumerico.ParametroInvalido("tolerancia", "debe estar entre 0 y 1"))
        // términos que no tienden a 0: diverge seguro
        val lejos = doubleArrayOf(termino.en(desde + 1000), termino.en(desde + 100_000))
        if (lejos.all { it.isFinite() } && abs(lejos[1]) > 0 && abs(lejos[1]) >= abs(lejos[0])) {
            return Resultado.fallo(ErrorNumerico.NoConverge(0, 0, "los términos no tienden a 0 (a(${desde + 100_000}) = ${lejos[1]}): la serie diverge", diverge = true))
        }
        // las sumas parciales que necesitan Levin, Wynn y Aitken (60) y Richardson (2¹⁷)
        val n = 1 shl 17
        val parciales = DoubleArray(n + 1)
        val terminos = DoubleArray(64)
        val modulos = DoubleArray(n)
        var s = 0.0
        var c = 0.0
        var util = n
        for (i in 0 until n) {
            if (i % 4096 == 0) ctx.punto()
            val a = termino.en(desde + i)
            if (!a.isFinite()) {
                if (i < 64) return Resultado.fallo(ErrorNumerico.FuncionNoDefinida((desde + i).toDouble(), "el término de k = ${desde + i} no está definido"))
                util = i // un término se desborda lejos (2ᵏ/k! con k grande): Richardson usa lo que hay
                break
            }
            if (i < 64) terminos[i] = a
            modulos[i] = abs(a)
            val t = s + a
            c += if (abs(s) >= abs(a)) (s - t) + a else (a - t) + s
            s = t
            parciales[i] = s + c
        }
        ctx.contarEvaluaciones(util)
        // términos que crecen o no bajan (2ᵏ, constantes): diverge, aunque las transformaciones darían un «antilímite» (Σ2ᵏ «= −1»)
        val inicio = (0 until max(1, util / 16)).maxOf { modulos[it] }
        val final = (util / 2 until util).maxOfOrNull { modulos[it] } ?: 0.0
        if (inicio > 0 && final >= inicio) {
            return Resultado.fallo(ErrorNumerico.NoConverge(0, 0, "los términos no tienden a 0 (no bajan a lo largo de $util términos): la serie diverge", diverge = true))
        }
        // Aitken y Wynn no aceleran la convergencia logarítmica (aₙ₊₁/aₙ → 1 sin alternar, como Σ1/k²): ahí se estancan en un valor FALSO con diferencias
        // diminutas; solo se usan si los términos alternan o bajan al menos geométricamente
        val razon = (62 downTo 1).firstOrNull { terminos[it - 1] != 0.0 && terminos[it] != 0.0 }?.let { terminos[it] / terminos[it - 1] }
        val logaritmica = razon != null && razon > 0.9
        val todas = listOfNotNull(
            levin(parciales, terminos, tolRel),
            if (logaritmica) null else wynn(parciales, tolRel),
            if (logaritmica) null else aitken(parciales, tolRel),
            richardson(parciales, util, tolRel),
        )
        val convergidas = todas.filter { it.convergio }.sortedBy { it.error / max(abs(it.valor), Double.MIN_VALUE) }
        fun coinciden(a: Estimacion, b: Estimacion): Boolean {
            val escala = max(abs(a.valor), Double.MIN_VALUE)
            return abs(a.valor - b.valor) / escala <= max(1e3 * tolRel, 10 * (a.error + b.error) / escala)
        }
        if (metodo != MetodoSerie.AUTOMATICO && logaritmica && (metodo == MetodoSerie.WYNN || metodo == MetodoSerie.AITKEN)) {
            return Resultado.fallo(ErrorNumerico.NoConverge(0, 0, "${nombre(metodo)} no sirve para series de convergencia lenta como esta (aₙ₊₁/aₙ → 1): prueba Levin o Richardson"))
        }
        // en automático, la estimación de menor error que COINCIDE con la de otro método (si solo una convergió, esa, con aviso)
        val elegida = if (metodo == MetodoSerie.AUTOMATICO) {
            convergidas.firstOrNull { e -> convergidas.any { it !== e && coinciden(e, it) } } ?: convergidas.singleOrNull()
                ?: if (convergidas.size >= 2) return Resultado.fallo(ErrorNumerico.NoConverge(0, 0, "las aceleraciones no coinciden entre sí: el resultado no es fiable (¿diverge o converge demasiado despacio?)")) else null
        } else todas.firstOrNull { it.metodo == metodo }
        if (elegida == null || !elegida.convergio) {
            val mejor = elegida ?: todas.minByOrNull { it.error }
            val detalle = if (metodo == MetodoSerie.AUTOMATICO) "ninguna aceleración se estabiliza: la serie diverge o converge demasiado despacio"
            else "${nombre(metodo)} no se estabiliza con esta serie" + (convergidas.firstOrNull()?.let { "; prueba ${nombre(it.metodo)}" } ?: ": la serie puede diverger")
            return Resultado.fallo(ErrorNumerico.NoConverge(0, 0, detalle), mejorParcial = mejor?.let { Valor.Escalar(it.valor) }, traza = mejor?.traza)
        }
        val otra = convergidas.firstOrNull { it !== elegida }
        val avisos = ArrayList<Aviso>()
        val comprobacion = otra?.let {
            val disc = abs(it.valor - elegida.valor) / max(abs(elegida.valor), Double.MIN_VALUE)
            Comprobacion("${nombre(it.metodo)} da lo mismo", disc <= max(1e3 * tolRel, 10 * (elegida.error + it.error) / max(abs(elegida.valor), Double.MIN_VALUE)), disc)
        }
        if (otra == null) avisos.add(Aviso(CodigoAviso.PRECISION_LIMITADA, "Solo ${nombre(elegida.metodo)} se ha estabilizado: el resultado no se ha podido contrastar con otro método."))
        val v = elegida.valor
        return Resultado.exito(
            SumaSerie(v, elegida.terminos), CriterioParada.ToleranciaRelativa(tolRel), elegida.metodo.metodo!!,
            errorEstimado = ErrorEstimado(elegida.error, if (v != 0.0) elegida.error / abs(v) else null, OrigenError.PASO_SUCESIVO),
            avisos = avisos, comprobacion = comprobacion, traza = elegida.traza,
        )
    }

    fun nombre(m: MetodoSerie): String = when (m) {
        MetodoSerie.AUTOMATICO -> "el modo automático"
        MetodoSerie.LEVIN -> "la transformación u de Levin"
        MetodoSerie.WYNN -> "el algoritmo épsilon de Wynn"
        MetodoSerie.AITKEN -> "el Δ² de Aitken iterado"
        MetodoSerie.RICHARDSON -> "la extrapolación de Richardson"
    }

    /**
     * Elige entre las estimaciones sucesivas [t] (con [ns] términos cada una) la primera que, con la anterior, difiere menos que tolRel·|t|, y la
     * siguiente también lo confirma (dos seguidas); si ninguna, la de menor diferencia (no convergida).
     */
    private fun decidir(m: MetodoSerie, t: List<Double>, ns: List<Long>, parciales: DoubleArray, tolRel: Double): Estimacion? {
        if (t.size < 3) return null
        val filas = ArrayList<DoubleArray>()
        var mejor = -1
        var mejorErr = Double.MAX_VALUE
        var conv = -1
        for (i in 1 until t.size) {
            val err = abs(t[i] - t[i - 1])
            filas.add(doubleArrayOf(ns[i].toDouble(), parciales[(ns[i] - 1).toInt()], t[i], err))
            if (err.isFinite() && err < mejorErr) { mejorErr = err; mejor = i }
            val escala = max(abs(t[i]), 1e-300)
            if (conv < 0 && i >= 2 && err <= tolRel * escala && abs(t[i - 1] - t[i - 2]) <= 100 * tolRel * escala) conv = i
        }
        val traza = Traza(listOf("n", "suma parcial", "estimación", "diferencia"), filas)
        if (conv > 0) {
            // ya convergió: se sigue mientras la diferencia baje y se toma el mejor punto (antes de que mande el redondeo)
            var i = conv
            while (i + 1 < t.size && abs(t[i + 1] - t[i]) < abs(t[i] - t[i - 1])) i++
            val err = abs(t[i] - t[i - 1])
            return Estimacion(m, t[i], max(err, EPS * abs(t[i])), true, ns[i], traza)
        }
        return if (mejor > 0) Estimacion(m, t[mejor], mejorErr, false, ns[mejor], traza) else null
    }

    /** Transformación u de Levin (β = 1): L_k = Σⱼ (−1)ʲ C(k, j) ((1 + j)/(1 + k))^(k−1) sⱼ/ωⱼ / Σⱼ (…)/ωⱼ, con ωⱼ = (1 + j)·aⱼ. */
    private fun levin(s: DoubleArray, a: DoubleArray, tol: Double): Estimacion? {
        val t = ArrayList<Double>()
        val ns = ArrayList<Long>()
        for (k in 1 until 50) {
            var num = 0.0
            var den = 0.0
            var binom = 1.0
            var valido = true
            for (j in 0..k) {
                if (j > 0) binom = binom * (k - j + 1) / j
                val w = (1.0 + j) * a[j]
                if (w == 0.0) { valido = false; break }
                val f = (if (j % 2 == 0) 1.0 else -1.0) * binom * Math.pow((1.0 + j) / (1.0 + k), k - 1.0)
                num += f * s[j] / w
                den += f / w
            }
            if (!valido) break
            val v = num / den
            if (!v.isFinite()) break
            t.add(v)
            ns.add(k + 1L)
        }
        return decidir(MetodoSerie.LEVIN, t, ns, s, tol)
    }

    /** Algoritmo épsilon de Wynn sobre s₀…s_N: ε_{k+1}^{(n)} = ε_{k−1}^{(n+1)} + 1/(ε_k^{(n+1)} − ε_k^{(n)}); estimación ε_{2m}^{(N−2m)}. */
    private fun wynn(s: DoubleArray, tol: Double): Estimacion? {
        val t = ArrayList<Double>()
        val ns = ArrayList<Long>()
        for (nn in 3..60) {
            var anterior = DoubleArray(nn + 1) // ε_{−1} = 0
            var actual = DoubleArray(nn) { s[it] } // ε_0
            var mejor = actual.last()
            var k = 0
            var exacta = false
            while (actual.size > 1) {
                val sig = DoubleArray(actual.size - 1)
                for (i in sig.indices) {
                    val d = actual[i + 1] - actual[i]
                    if (d == 0.0) { exacta = true; break }
                    sig[i] = anterior[i + 1] + 1.0 / d
                }
                if (exacta) { if (k % 2 == 0) mejor = actual.last(); break }
                anterior = actual
                actual = sig
                k++
                if (k % 2 == 0) mejor = actual.last()
            }
            if (!mejor.isFinite()) break
            t.add(mejor)
            ns.add(nn.toLong())
        }
        return decidir(MetodoSerie.WYNN, t, ns, s, tol)
    }

    /** Δ² de Aitken iterado: x ← x_n − (Δx_n)²/Δ²x_n, repetido mientras queden 3 términos. */
    private fun aitken(s: DoubleArray, tol: Double): Estimacion? {
        val t = ArrayList<Double>()
        val ns = ArrayList<Long>()
        for (nn in 3..60) {
            var x = DoubleArray(nn) { s[it] }
            var ultimo = x.last()
            while (x.size >= 3) {
                val y = DoubleArray(x.size - 2)
                var roto = false
                for (i in y.indices) {
                    val d2 = x[i + 2] - 2 * x[i + 1] + x[i]
                    if (d2 == 0.0) { roto = true; break }
                    y[i] = x[i + 2] - (x[i + 2] - x[i + 1]) * (x[i + 2] - x[i + 1]) / d2
                }
                if (roto) break
                x = y
                ultimo = x.last()
            }
            if (!ultimo.isFinite()) break
            t.add(ultimo)
            ns.add(nn.toLong())
        }
        return decidir(MetodoSerie.AITKEN, t, ns, s, tol)
    }

    /** Richardson sobre S(2ʲ): T_{j,m} = T_{j,m−1} + (T_{j,m−1} − T_{j−1,m−1})/(2ᵐ − 1), suponiendo que la cola es una serie de potencias de 1/n. */
    private fun richardson(s: DoubleArray, util: Int, tol: Double): Estimacion? {
        val t = ArrayList<Double>()
        val ns = ArrayList<Long>()
        var fila = DoubleArray(0)
        var j = 0
        while ((1 shl j) <= util) {
            val n = 1 shl j
            val nueva = DoubleArray(j + 1)
            nueva[0] = s[n - 1]
            for (m in 1..j) nueva[m] = nueva[m - 1] + (nueva[m - 1] - fila[m - 1]) / ((1L shl m) - 1)
            fila = nueva
            if (!nueva[j].isFinite()) break
            t.add(nueva[j])
            ns.add(n.toLong())
            j++
        }
        return decidir(MetodoSerie.RICHARDSON, t, ns, s, tol)
    }
}
