package es.rafael.calcnumerica.core.plot

import es.rafael.calcnumerica.core.formato.formatearRaiz
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow

/**
 * Marcas de los ejes con números «redondos» (1, 2, 5 × 10ⁿ), según el algoritmo de Heckbert («Nice numbers for graph labels», *Graphics
 * Gems*, 1990), y mapeo de un valor a su posición (0 a 1) en una escala lineal o logarítmica.
 */
object Ejes {
    /**
     * Marcas lineales en [min, max]: el paso es 1, 2 o 5 por una potencia de 10, de modo que haya unas [maxMarcas] como mucho; todas las marcas caen
     * dentro de [min, max]. Con rango degenerado o no finito devuelve una lista vacía.
     */
    fun marcasLineales(min: Double, max: Double, maxMarcas: Int = 6, decimal: Char = ','): List<Marca> {
        if (!min.isFinite() || !max.isFinite() || max <= min || maxMarcas < 2) return emptyList()
        val paso = numeroRedondo((max - min) / (maxMarcas - 1), redondear = true)
        val primera = ceil(min / paso - 1e-9) * paso
        val marcas = ArrayList<Marca>()
        var k = 0
        while (primera + k * paso <= max + paso * 1e-9 && k < 1000) {
            val v = primera + k * paso
            marcas.add(Marca(if (abs(v) < paso * 1e-9) 0.0 else v, etiqueta(v, paso, decimal)))
            k++
        }
        return marcas
    }

    /**
     * Marcas logarítmicas en [min, max] (ambos > 0): una por década (10ⁿ) y, si caben menos de 4 décadas, también 2·10ⁿ y 5·10ⁿ como secundarias
     * (sin etiqueta mayor).
     */
    fun marcasLogaritmicas(min: Double, max: Double, decimal: Char = ','): List<Marca> {
        if (!(min > 0.0) || !max.isFinite() || max <= min) return emptyList()
        val d0 = floor(log10(min)).toInt()
        val d1 = ceil(log10(max)).toInt()
        val conIntermedias = d1 - d0 < 4
        val marcas = ArrayList<Marca>()
        for (d in d0..d1) {
            for ((factor, principal) in listOf(1.0 to true, 2.0 to false, 5.0 to false)) {
                if (!principal && !conIntermedias) continue
                val v = factor * 10.0.pow(d)
                if (v >= min * (1 - 1e-12) && v <= max * (1 + 1e-12)) marcas.add(Marca(v, etiquetaLog(v, decimal), principal))
            }
        }
        return marcas
    }

    /** Posición de [v] en [min, max] de 0 a 1 (fuera del rango puede salirse), o `null` si no se puede (NaN; ≤ 0 en una escala logarítmica). */
    fun fraccion(v: Double, min: Double, max: Double, escala: TipoEscala): Double? = when {
        v.isNaN() || !v.isFinite() -> null
        escala == TipoEscala.LINEAL -> (v - min) / (max - min)
        v <= 0.0 -> null
        else -> (log10(v) - log10(min)) / (log10(max) - log10(min))
    }

    /** El «número redondo» (1, 2, 5, 10 × 10ⁿ) más cercano a [x] ([redondear]) o el menor que lo cubre (si no). */
    fun numeroRedondo(x: Double, redondear: Boolean): Double {
        val exponente = floor(log10(x))
        val fraccion = x / 10.0.pow(exponente)
        val redondo = if (redondear) {
            when {
                fraccion < 1.5 -> 1.0
                fraccion < 3.0 -> 2.0
                fraccion < 7.0 -> 5.0
                else -> 10.0
            }
        } else {
            when {
                fraccion <= 1.0 -> 1.0
                fraccion <= 2.0 -> 2.0
                fraccion <= 5.0 -> 5.0
                else -> 10.0
            }
        }
        return redondo * 10.0.pow(exponente)
    }

    /** El texto de una marca: los decimales justos para distinguir el paso; notación científica si es muy grande o muy pequeña. */
    fun etiqueta(v: Double, paso: Double, decimal: Char = ','): String {
        if (v == 0.0 || abs(v) < paso * 1e-9) return "0"
        val magnitud = abs(v)
        if (magnitud >= 1e6 || magnitud < 1e-4) return cientifica(v, paso, decimal)
        val decimales = max(0, -floor(log10(paso)).toInt()).coerceAtMost(10)
        return "%.${decimales}f".formatearRaiz(v).replace('.', decimal)
    }

    private fun cientifica(v: Double, paso: Double, decimal: Char): String {
        val e = floor(log10(abs(v))).toInt()
        val mantisa = v / 10.0.pow(e)
        val cifras = max(0, (e - floor(log10(paso)).toInt())).coerceAtMost(6)
        val m = "%.${cifras}f".formatearRaiz(mantisa).trimEnd('0').trimEnd('.').replace('.', decimal)
        return "${m}e$e"
    }

    private fun etiquetaLog(v: Double, decimal: Char): String {
        val e = floor(log10(v) + 1e-9).toInt()
        val mantisa = v / 10.0.pow(e)
        return if (abs(mantisa - 1.0) < 1e-9) "1e$e" else "${mantisa.toInt()}e$e"
    }
}
