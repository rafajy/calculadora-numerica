package es.rafael.calcnumerica.core.signal

import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.linalg.contextoPorOmision
import kotlin.math.abs

/** n muestras y_k = f(t₀ + k/fs). */
class SenalMuestreada internal constructor(val t0: Double, val fs: Double, y: DoubleArray) : ConSalidas {
    val y: DoubleArray = y.copyOf()
    val tiempos: DoubleArray get() = DoubleArray(y.size) { t0 + it / fs }

    override fun salidas() = listOf(
        Salida("muestras", Valor.Vector(y)),
        Salida("tabla (t, y)", Valor.Tabla(listOf("t", "y"), y.indices.map { doubleArrayOf(t0 + it / fs, y[it]) })),
    )
}

/** De dónde salen las muestras: una función evaluada con paso constante o una columna de tiempos equiespaciados. */
object Muestreo {
    /** Máximo de muestras de una función (la FFT de Bluestein necesita ≈ 7·2ⁿ⁺¹ números). */
    const val MAX_MUESTRAS = 1 shl 20

    /** Muestrea [f] en t₀, t₀ + 1/fs, …; un punto no definido es un error con su instante. */
    fun funcion(f: (Double) -> Double, t0: Double, fs: Double, n: Int, ctx: ContextoCalculo = contextoPorOmision()): Resultado<SenalMuestreada> {
        if (!(fs.isFinite() && fs > 0)) return Resultado.fallo(ErrorNumerico.ParametroInvalido("frecuencia de muestreo", "debe ser un número positivo (es $fs)"))
        if (!t0.isFinite()) return Resultado.fallo(ErrorNumerico.ParametroInvalido("instante inicial", "debe ser un número finito"))
        if (n < 2 || n > MAX_MUESTRAS) return Resultado.fallo(ErrorNumerico.ParametroInvalido("número de muestras", "debe estar entre 2 y $MAX_MUESTRAS (es $n)"))
        ctx.reservarCeldas(n.toLong())
        val y = DoubleArray(n)
        for (k in 0 until n) {
            if (k % 1024 == 0) ctx.punto()
            val t = t0 + k / fs
            val v = f(t)
            ctx.contarEvaluaciones()
            if (!v.isFinite()) return Resultado.fallo(ErrorNumerico.FuncionNoDefinida(t, "la señal no está definida en el instante t = $t"), evaluaciones = (k + 1).toLong())
            y[k] = v
        }
        return Resultado.exito(SenalMuestreada(t0, fs, y), CriterioParada.MetodoDirecto, MetodoId.SENAL_ESPECTRO, evaluaciones = n.toLong())
    }

    /** Frecuencia de muestreo 1/Δt de una columna de tiempos; deben ser crecientes y equiespaciados (a 1e-6 del paso). */
    fun frecuenciaDeTiempos(t: DoubleArray): Resultado<Valor.Escalar> {
        if (t.size < 2) return Resultado.fallo(ErrorNumerico.ParametroInvalido("tiempos", "hacen falta al menos 2"))
        if (t.any { !it.isFinite() }) return Resultado.fallo(ErrorNumerico.ParametroInvalido("tiempos", "hay un tiempo que no es un número finito"))
        val paso = (t.last() - t[0]) / (t.size - 1)
        if (!(paso > 0)) return Resultado.fallo(ErrorNumerico.ParametroInvalido("tiempos", "deben ir en orden creciente"))
        for (i in t.indices) {
            if (abs(t[i] - (t[0] + i * paso)) > 1e-6 * paso) {
                return Resultado.fallo(ErrorNumerico.ParametroInvalido("tiempos", "no están equiespaciados: la fila ${i + 1} (t = ${t[i]}) se aparta del paso medio ${paso}; la FFT necesita muestras con paso constante"))
            }
        }
        return Resultado.exito(Valor.Escalar(1 / paso), CriterioParada.MetodoDirecto, MetodoId.SENAL_ESPECTRO)
    }
}
