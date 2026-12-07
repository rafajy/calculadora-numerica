package es.rafael.calcnumerica.core.testutil

import java.lang.Math

/** Un problema de la batería de Alefeld–Potra–Shi (raices_aps.csv, de tools/referencia/raices.py). */
class ProblemaAps(val problema: String, val parametros: List<String>, val a: Double, val b: Double, val raiz: Double) {
    val nombre: String get() = problema + if (parametros.isEmpty()) "" else "(${parametros.joinToString(",")})"

    /** La función del problema (las mismas fórmulas que raices.py, en double). */
    fun funcion(): (Double) -> Double {
        val n = parametros.getOrNull(1)?.toDouble() ?: parametros.getOrNull(0)?.toDouble() ?: 0.0
        return when (problema) {
            "p1" -> { x -> Math.sin(x) - x / 2 }
            "p3" -> { x -> parametros[0].toDouble() * x * Math.exp(parametros[1].toDouble() * x) }
            "p4" -> { x -> Math.pow(x, n) - parametros[0].toDouble() }
            "p6" -> { x -> (1 + (1 - n) * (1 - n)) * x - (1 - n * x) * (1 - n * x) }
            "p7" -> { x -> x * x - Math.pow(1 - x, n) }
            "p8" -> { x -> (1 + Math.pow(1 - n, 4.0)) * x - Math.pow(1 - n * x, 4.0) }
            "p9" -> { x -> Math.exp(-n * x) * (x - 1) + Math.pow(x, n) }
            "p10" -> { x -> (n * x - 1) / ((n - 1) * x) }
            "p11" -> { x -> Math.pow(x, 1.0 / n) - Math.pow(n, 1.0 / n) }
            else -> throw IllegalArgumentException("problema desconocido $problema")
        }
    }
}

object ReferenciasRaices {
    fun aps(): List<ProblemaAps> {
        val flujo = ReferenciasRaices::class.java.getResourceAsStream("/referencias/raices_aps.csv")
            ?: throw IllegalStateException("falta referencias/raices_aps.csv (ejecuta tools/referencia/raices.py)")
        return flujo.bufferedReader(Charsets.UTF_8).use { it.readLines() }.filter { it.isNotBlank() }.map { linea ->
            val p = linea.split(';')
            ProblemaAps(p[0], if (p[1].isEmpty()) emptyList() else p[1].split(','), p[2].toDouble(), p[3].toDouble(), p[4].toDouble())
        }
    }
}
