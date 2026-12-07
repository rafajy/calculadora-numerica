package es.rafael.calcnumerica.core.linalg

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor
import kotlin.math.abs
import kotlin.math.max

/**
 * Lo que dicen del contenido de una matriz el mapa de calor y el patrón de dispersión: los extremos, cuántos elementos son «no nulos», la densidad y el
 * ancho de banda. Un elemento es NULO si |aᵢⱼ| ≤ [tolerancia]·máx|aᵢⱼ| (el ruido de redondeo de una factorización no cuenta como no nulo).
 */
class EstadisticasMatriz internal constructor(
    val filas: Int,
    val columnas: Int,
    val minimo: Double,
    val maximo: Double,
    val noNulos: Long,
    val bandaInferior: Int,
    val bandaSuperior: Int,
    val simetrica: Boolean,
    val tolerancia: Double,
    internal val metodo: MetodoId,
) : ConSalidas {
    val densidad: Double get() = noNulos.toDouble() / (filas.toLong() * columnas)

    override fun salidas(): List<Salida> = listOf(
        Salida("mínimo", Valor.Escalar(minimo)), Salida("máximo", Valor.Escalar(maximo)),
        Salida("elementos no nulos", Valor.Escalar(noNulos.toDouble())), Salida("densidad", Valor.Escalar(densidad)),
        Salida("ancho de banda inferior", Valor.Escalar(bandaInferior.toDouble())), Salida("ancho de banda superior", Valor.Escalar(bandaSuperior.toDouble())),
    )

    override fun toString() = "EstadisticasMatriz(${filas}×$columnas, $noNulos no nulos)"
}

object Estadisticas {
    /** Elementos con |a| ≤ 1e-14·máx|a| se consideran nulos en el patrón de dispersión. */
    const val TOLERANCIA_PATRON = 1e-14

    /** Estadísticas de [a]; [metodo] es `MATRICES_MAPA_CALOR` o `MATRICES_PATRON` (solo cambia la etiqueta del resultado). */
    fun de(a: Valor.Matriz, metodo: MetodoId = MetodoId.MATRICES_PATRON, tolerancia: Double = TOLERANCIA_PATRON, ctx: ContextoCalculo = contextoPorOmision()): Resultado<EstadisticasMatriz> {
        Entrada.problema(a)?.let { return Resultado.fallo(it) }
        ctx.punto()
        var minimo = Double.POSITIVE_INFINITY
        var maximo = Double.NEGATIVE_INFINITY
        var escala = 0.0
        for (i in 0 until a.filas) for (j in 0 until a.columnas) {
            val v = a[i, j]
            if (v < minimo) minimo = v
            if (v > maximo) maximo = v
            escala = max(escala, abs(v))
        }
        var noNulos = 0L
        var inferior = 0
        var superior = 0
        for (i in 0 until a.filas) for (j in 0 until a.columnas) {
            if (abs(a[i, j]) > tolerancia * escala && a[i, j] != 0.0) {
                noNulos++
                if (i > j) inferior = max(inferior, i - j) else superior = max(superior, j - i)
            }
        }
        var simetrica = a.filas == a.columnas
        if (simetrica) loop@ for (i in 0 until a.filas) for (j in 0 until i) if (abs(a[i, j] - a[j, i]) > 1e-12 * escala) { simetrica = false; break@loop }
        return Resultado.exito(EstadisticasMatriz(a.filas, a.columnas, minimo, maximo, noNulos, inferior, superior, simetrica, tolerancia, metodo), CriterioParada.MetodoDirecto, metodo)
    }
}
