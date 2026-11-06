package es.rafael.calcnumerica.core.testutil

/** Una derivada de referencia (derivadas.csv, de tools/referencia/derivadas.py): `expresion` es la de la calculadora. */
class DerivadaReferencia(val expresion: String, val x: Double, val orden: Int, val valor: Double) {
    override fun toString() = "$expresion, orden $orden en x = $x"
}

object ReferenciasDerivadas {
    fun todas(): List<DerivadaReferencia> {
        val flujo = ReferenciasDerivadas::class.java.getResourceAsStream("/referencias/derivadas.csv")
            ?: throw IllegalStateException("falta referencias/derivadas.csv (ejecuta tools/referencia/derivadas.py)")
        return flujo.bufferedReader(Charsets.UTF_8).use { it.readLines() }.filter { it.isNotBlank() }.map { linea ->
            val p = linea.split(';')
            DerivadaReferencia(p[0], p[1].toDouble(), p[2].toInt(), p[3].toDouble())
        }
    }
}
