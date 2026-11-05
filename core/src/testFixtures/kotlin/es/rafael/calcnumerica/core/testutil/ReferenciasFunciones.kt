package es.rafael.calcnumerica.core.testutil

/**
 * Valores de referencia de las funciones del lenguaje (resources/referencias/funciones.csv), generados por
 * tools/referencia/funciones.py con mpmath y redondeados correctamente a double. Los comparten las pruebas de
 * la JVM y las de dispositivo (ART): nunca se teclean a mano.
 */
object ReferenciasFunciones {
    /** Funciones cuyo resultado debe coincidir bit a bit con la referencia. */
    private val EXACTAS = setOf("round", "floor", "ceil", "trunc", "mod", "rem", "fact", "nCr", "nPr", "abs", "sign")

    /** Tolerancia en ulps: las funciones del sistema aseguran 1 ulp; asinh/acosh/atanh y log(x,b) son propias. */
    fun ulpsPara(expresion: String): Int = if (expresion.substringBefore('(') in EXACTAS) 0 else 4

    /** Pares (expresión, valor esperado). */
    fun cargar(): List<Pair<String, Double>> {
        val flujo = ReferenciasFunciones::class.java.getResourceAsStream("/referencias/funciones.csv")
            ?: throw IllegalStateException("falta referencias/funciones.csv (ejecuta tools/referencia/funciones.py)")
        val filas = flujo.bufferedReader(Charsets.UTF_8).use { it.readLines() }.filter { it.isNotBlank() }
        check(filas.size >= 150) { "se esperaban al menos 150 referencias y hay ${filas.size}" }
        return filas.map { linea ->
            val partes = linea.split(';')
            partes[0] to partes[1].toDouble()
        }
    }
}
