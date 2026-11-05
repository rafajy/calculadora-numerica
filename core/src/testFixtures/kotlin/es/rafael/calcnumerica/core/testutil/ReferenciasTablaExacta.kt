package es.rafael.calcnumerica.core.testutil

/** sin, cos y tan de k·π/12 (tabla_exacta.csv, de tools/referencia/tabla_exacta.py). [tan] es `null` en los polos. */
class FilaTablaExacta(val k: Int, val sin: Double, val cos: Double, val tan: Double?)

object ReferenciasTablaExacta {
    fun cargar(): List<FilaTablaExacta> {
        val flujo = ReferenciasTablaExacta::class.java.getResourceAsStream("/referencias/tabla_exacta.csv")
            ?: throw IllegalStateException("falta referencias/tabla_exacta.csv (ejecuta tools/referencia/tabla_exacta.py)")
        return flujo.bufferedReader(Charsets.UTF_8).use { it.readLines() }.filter { it.isNotBlank() }.map { linea ->
            val p = linea.split(';')
            FilaTablaExacta(p[0].toInt(), p[1].toDouble(), p[2].toDouble(), if (p[3] == "polo") null else p[3].toDouble())
        }
    }
}
