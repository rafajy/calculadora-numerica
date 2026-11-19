package es.rafael.calcnumerica.core.stats

import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.plot.EjeSpec
import es.rafael.calcnumerica.core.plot.GraficosEstad
import es.rafael.calcnumerica.core.plot.PlotScene
import es.rafael.calcnumerica.core.plot.Polilinea
import es.rafael.calcnumerica.core.plot.Puntos
import kotlin.math.sqrt

/** Los puntos de un gráfico Q–Q: cada dato ordenado frente al cuantil teórico de su posición, y la correlación entre ambos (1 = recta perfecta). */
class PuntosQQ internal constructor(teoricos: DoubleArray, datos: DoubleArray, val correlacion: Double) : ConSalidas {
    private val t = teoricos.copyOf()
    private val d = datos.copyOf()
    val teoricos: DoubleArray get() = t.copyOf()
    val datos: DoubleArray get() = d.copyOf()

    override fun salidas() = listOf(
        Salida("correlación del Q–Q", Valor.Escalar(correlacion)),
        Salida("puntos (teórico, dato)", Valor.Tabla(listOf("teórico", "dato"), t.indices.map { doubleArrayOf(t[it], d[it]) })),
    )

    /** Los puntos y la recta y = x (la distribución con esos parámetros): si los datos vienen de ella, los puntos caen sobre la recta. */
    fun escena(): PlotScene {
        val lo = minOf(t.first(), d.first())
        val hi = maxOf(t.last(), d.last())
        return PlotScene(
            listOf(Polilinea(doubleArrayOf(lo, hi), doubleArrayOf(lo, hi), GraficosEstad.COLOR_MARCA, 1.5f, true), Puntos(t, d, GraficosEstad.COLOR_BARRA, 3.5f)),
            EjeSpec("cuantil teórico"), EjeSpec("dato"),
        )
    }

    override fun toString() = "PuntosQQ(n=${t.size}, r=$correlacion)"
}

/**
 * Gráfico Q–Q de unos datos frente a una distribución con sus parámetros (fase 21K; Wilk y Gnanadesikan, *Biometrika* 55, 1968). Las posiciones
 * son las de `ppoints` de R: pᵢ = (i − a)/(n + 1 − 2a) con a = 3/8 si n ≤ 10 y ½ si no (Blom, 1958).
 */
object GraficoQQ {
    fun calcular(x: DoubleArray, d: Distribucion): Resultado<PuntosQQ> {
        val n = x.size
        if (n < 3) return Resultado.fallo(ErrorNumerico.ParametroInvalido("datos", "hacen falta al menos 3 datos"))
        if (x.any { !it.isFinite() }) return Resultado.fallo(ErrorNumerico.ParametroInvalido("datos", "hay un dato que no es un número finito"))
        val o = x.sortedArray()
        val a = if (n <= 10) 3.0 / 8 else 0.5
        val t = DoubleArray(n) { d.cuantil((it + 1 - a) / (n + 1 - 2 * a)) }
        if (t.any { !it.isFinite() }) return Resultado.fallo(ErrorNumerico.ResultadoNoFinito("un cuantil teórico no es finito"))
        val r = correlacion(t, o)
        val avisos = ArrayList<Aviso>()
        if (d.discreta) avisos.add(Aviso(CodigoAviso.GENERAL, "Con una distribución discreta los cuantiles teóricos son enteros y los puntos forman escalones."))
        return Resultado.exito(PuntosQQ(t, o, r), CriterioParada.MetodoDirecto, MetodoId.ESTAD_QQ, avisos = avisos)
    }

    private fun correlacion(x: DoubleArray, y: DoubleArray): Double {
        val mx = Momentos.media(x)
        val my = Momentos.media(y)
        var sxy = 0.0
        var sxx = 0.0
        var syy = 0.0
        for (i in x.indices) { val a = x[i] - mx; val b = y[i] - my; sxy += a * b; sxx += a * a; syy += b * b }
        return if (sxx == 0.0 || syy == 0.0) 0.0 else (sxy / (sqrt(sxx) * sqrt(syy))).coerceIn(-1.0, 1.0)
    }
}
