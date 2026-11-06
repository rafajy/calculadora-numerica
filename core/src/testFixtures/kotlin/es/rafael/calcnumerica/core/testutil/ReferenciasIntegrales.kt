package es.rafael.calcnumerica.core.testutil

/** Una integral de referencia (integrales.csv, de tools/referencia/integrales.py): `expresion` es la de la calculadora. */
class IntegralReferencia(val expresion: String, val a: Double, val b: Double, val valor: Double) {
    override fun toString() = "∫ $expresion en [$a, $b]"
}

/** Un nodo de la regla de Gauss–Kronrod 15/7 (gk15.csv, de tools/referencia/gauss_kronrod.py), con x ≥ 0 (la regla es simétrica). */
class NodoGk(val x: Double, val pesoKronrod: Double, val pesoGauss: Double)

object ReferenciasIntegrales {
    private fun lineas(recurso: String, ejecutar: String): List<List<String>> {
        val flujo = ReferenciasIntegrales::class.java.getResourceAsStream("/referencias/$recurso")
            ?: throw IllegalStateException("falta referencias/$recurso (ejecuta tools/referencia/$ejecutar)")
        return flujo.bufferedReader(Charsets.UTF_8).use { it.readLines() }.filter { it.isNotBlank() }.map { it.split(';') }
    }

    fun todas(): List<IntegralReferencia> = lineas("integrales.csv", "integrales.py").map { IntegralReferencia(it[0], it[1].toDouble(), it[2].toDouble(), it[3].toDouble()) }

    fun gk15(): List<NodoGk> = lineas("gk15.csv", "gauss_kronrod.py").map { NodoGk(it[0].toDouble(), it[1].toDouble(), it[2].toDouble()) }
}
