package es.rafael.calcnumerica.core.series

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

/** Por dónde se acerca x al punto. */
enum class LadoLimite { IZQUIERDA, DERECHA, AMBOS }

/** Un límite y, si se calcularon los dos, los laterales. */
class ValorLimite internal constructor(val valor: Double, val izquierda: Double?, val derecha: Double?) : ConSalidas {
    override fun salidas() = listOfNotNull(
        Salida("límite", Valor.Escalar(valor)),
        izquierda?.let { Salida("por la izquierda", Valor.Escalar(it)) },
        derecha?.let { Salida("por la derecha", Valor.Escalar(it)) },
    )

    override fun toString() = "ValorLimite($valor)"
}

/**
 * Límites numéricos (fase 17D): f(c ± h) con h = h₀·2⁻ʲ y extrapolación de Richardson suponiendo f(c ± h) = L + a₁h + a₂h² + … (en ±∞, x = ±1/h). Se
 * para cuando la diferencia diagonal deja de bajar (ahí empieza a mandar el redondeo). Se contrasta con otra sucesión (h₀/3). Un límite infinito, unos
 * laterales distintos o una función que oscila sin parar (sin(1/x)) son errores tipados, nunca un número.
 */
object Limites {
    private const val PASOS = 22

    private class Lateral(val valor: Double, val error: Double, val convergio: Boolean, val infinito: Int, val filas: List<DoubleArray>, val sinExtrapolar: Boolean = false)

    fun limite(f: (Double) -> Double, c: Double, lado: LadoLimite, tolRel: Double = 1e-8, ctx: ContextoCalculo = contextoPorOmision()): Resultado<ValorLimite> {
        if (c.isNaN()) return Resultado.fallo(ErrorNumerico.ParametroInvalido("punto", "no es un número"))
        val lados = when {
            c == Double.POSITIVE_INFINITY -> listOf(-1)
            c == Double.NEGATIVE_INFINITY -> listOf(1)
            lado == LadoLimite.IZQUIERDA -> listOf(-1)
            lado == LadoLimite.DERECHA -> listOf(1)
            else -> listOf(-1, 1)
        }
        val res = HashMap<Int, Lateral>()
        var comprobacion: Comprobacion? = null
        for (s in lados) {
            val g = punto(c, s)
            val principal = lateral(f, g, 0.125, tolRel, ctx) ?: return Resultado.fallo(ErrorNumerico.FuncionNoDefinida(null, "f no está definida cerca de ${texto(c)} ${if (s < 0) "por la izquierda" else "por la derecha"}"))
            if (principal.infinito != 0) {
                return Resultado.fallo(ErrorNumerico.NoConverge(0, 0, "el límite no es finito: f(x) → ${if (principal.infinito > 0) "+∞" else "−∞"}${if (lados.size == 2) (if (s < 0) " por la izquierda" else " por la derecha") else ""}", diverge = true))
            }
            if (!principal.convergio) {
                return Resultado.fallo(ErrorNumerico.NoConverge(0, 0, "f(x) no se estabiliza al acercarse a ${texto(c)} (¿oscila, como sin(1/x)?)"), mejorParcial = Valor.Escalar(principal.valor))
            }
            val otra = lateral(f, g, 0.125 / 3, tolRel, ctx)
            if (otra != null && otra.convergio) {
                val disc = abs(otra.valor - principal.valor) / max(abs(principal.valor), 1.0)
                val c2 = Comprobacion("otra sucesión de puntos (h₀/3) da lo mismo", disc <= max(100 * tolRel, 10 * (principal.error + otra.error)), disc)
                comprobacion = if (comprobacion == null || !c2.superada) c2 else comprobacion
            }
            res[s] = principal
        }
        val izq = res[-1]
        val der = res[1]
        val valor: Double
        val error: Double
        if (izq != null && der != null) {
            val dif = abs(izq.valor - der.valor)
            if (dif > max(10 * (izq.error + der.error), tolRel * max(max(abs(izq.valor), abs(der.valor)), 1.0))) {
                return Resultado.fallo(ErrorNumerico.ProblemaIncompatible("los límites laterales no coinciden: por la izquierda ${izq.valor}, por la derecha ${der.valor}; el límite no existe"))
            }
            valor = 0.5 * (izq.valor + der.valor)
            error = max(izq.error, der.error) + 0.5 * dif
        } else {
            val l = izq ?: der!!
            valor = l.valor
            error = l.error
        }
        val filas = (izq ?: der)!!.filas
        val avisos = if (res.values.any { it.sinExtrapolar }) listOf(Aviso(CodigoAviso.PRECISION_LIMITADA, "f oscila al acercarse al punto: no se puede extrapolar y el límite es el último valor calculado, con su dispersión como error (convergencia lenta).")) else emptyList()
        return Resultado.exito(
            ValorLimite(valor + 0.0, izq?.valor, der?.valor), CriterioParada.ToleranciaRelativa(tolRel), MetodoId.SERIES_LIMITE,
            errorEstimado = ErrorEstimado(error, if (valor != 0.0) error / abs(valor) else null, OrigenError.PASO_SUCESIVO),
            comprobacion = comprobacion, avisos = avisos,
            traza = Traza(listOf("h", "f", "extrapolado", "diferencia"), filas),
        )
    }

    /** x en función de h > 0 para acercarse a c por el lado [s] (en ±∞, x = ±1/h). */
    private fun punto(c: Double, s: Int): (Double) -> Double = when {
        c.isInfinite() -> { h -> if (c > 0) 1.0 / h else -1.0 / h }
        else -> { h -> c + s * h * max(1.0, abs(c)) }
    }

    private fun lateral(f: (Double) -> Double, x: (Double) -> Double, h0: Double, tolRel: Double, ctx: ContextoCalculo): Lateral? {
        val hs = DoubleArray(PASOS) { h0 / (1L shl it) }
        val fs = DoubleArray(PASOS) { f(x(hs[it])) }
        ctx.contarEvaluaciones(PASOS)
        ctx.punto()
        val validos = fs.count { it.isFinite() }
        if (validos < PASOS / 2) {
            // ¿crece sin límite? (los valores se desbordan o se van hacia infinito)
            return if (validos == 0) null else Lateral(Double.NaN, Double.NaN, false, signoInfinito(fs), emptyList())
        }
        // tendencia a infinito: |f| crece de forma sostenida y mucho
        val finitos = fs.filter { it.isFinite() }
        if (abs(finitos.last()) > 1e6 * max(abs(finitos.first()), 1.0) && (finitos.size >= 4 && (1 until finitos.size).count { abs(finitos[it]) > abs(finitos[it - 1]) } >= finitos.size * 3 / 4)) {
            return Lateral(Double.NaN, Double.NaN, false, if (finitos.last() > 0) 1 else -1, emptyList())
        }
        // Richardson en h (potencias enteras), en la diagonal, hasta que la diferencia deja de bajar
        val filas = ArrayList<DoubleArray>()
        var anterior = DoubleArray(0)
        var mejor = Double.NaN
        var mejorErr = Double.MAX_VALUE
        var previo = Double.NaN
        var subidas = 0
        for (j in 0 until PASOS) {
            if (!fs[j].isFinite()) break
            val fila = DoubleArray(j + 1)
            fila[0] = fs[j]
            for (m in 1..j) fila[m] = fila[m - 1] + (fila[m - 1] - anterior[m - 1]) / ((1L shl m) - 1)
            anterior = fila
            // la diagonal sube de orden hasta 8: más alto, el redondeo de la tabla manda
            val est = fila[minOf(j, 8)]
            if (!previo.isNaN()) {
                val err = abs(est - previo)
                filas.add(doubleArrayOf(hs[j], fs[j], est, err))
                if (err < mejorErr) { mejorErr = err; mejor = est; subidas = 0 } else if (++subidas >= 4 && mejorErr <= tolRel * max(abs(mejor), 1.0)) break
            } else {
                filas.add(doubleArrayOf(hs[j], fs[j], est, Double.NaN).also { it[3] = 0.0 })
            }
            previo = est
        }
        val convergio = mejor.isFinite() && mejorErr <= tolRel * max(abs(mejor), 1.0)
        if (!convergio) {
            // sin extrapolar: si los propios valores se juntan (x·sin(1/x) → 0 oscilando dentro de ±x), el último con su dispersión como error
            val ultimos = finitos.takeLast(6)
            val anteriores = finitos.dropLast(6).takeLast(6)
            val disp = ultimos.max() - ultimos.min()
            val dispAntes = if (anteriores.size == 6) anteriores.max() - anteriores.min() else Double.MAX_VALUE
            if (ultimos.size == 6 && disp <= 1e-5 * max(abs(ultimos.last()), 1.0) && disp < dispAntes / 4) {
                return Lateral(ultimos.last(), disp, true, 0, filas, sinExtrapolar = true)
            }
        }
        return Lateral(mejor, mejorErr, convergio, 0, filas)
    }

    private fun signoInfinito(fs: DoubleArray): Int = fs.lastOrNull { !it.isNaN() }?.let { if (it > 0) 1 else -1 } ?: 0

    private fun texto(c: Double) = when (c) {
        Double.POSITIVE_INFINITY -> "+∞"
        Double.NEGATIVE_INFINITY -> "−∞"
        else -> c.toString()
    }
}
