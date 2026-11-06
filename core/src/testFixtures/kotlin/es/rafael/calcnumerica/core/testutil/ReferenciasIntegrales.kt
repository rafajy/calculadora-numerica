package es.rafael.calcnumerica.core.testutil

/** Una integral de referencia (integrales.csv, de tools/referencia/integrales.py): `expresion` es la de la calculadora. */
class IntegralReferencia(val expresion: String, val a: Double, val b: Double, val valor: Double) {
    override fun toString() = "∫ $expresion en [$a, $b]"
}

/** Un nodo de la regla de Gauss–Kronrod 15/7 (gk15.csv, de tools/referencia/gauss_kronrod.py), con x ≥ 0 (la regla es simétrica). */
class NodoGk(val x: Double, val pesoKronrod: Double, val pesoGauss: Double)

/** Una integral oscilante ∫ f(x)·sin(ωx) o f(x)·cos(ωx) (oscilatorias.csv). */
class OscilatoriaReferencia(val expresion: String, val a: Double, val b: Double, val omega: Double, val seno: Boolean, val valor: Double) {
    override fun toString() = "∫ $expresion·${if (seno) "sin" else "cos"}(${omega}x) en [$a, $b]"
}

/** Un valor principal de Cauchy PV ∫ g(x)/(x − c) dx (valor_principal.csv). */
class PrincipalReferencia(val expresion: String, val a: Double, val b: Double, val c: Double, val valor: Double) {
    override fun toString() = "VP ∫ $expresion/(x − $c) en [$a, $b]"
}

/** Los coeficientes de Filon (filon_coeficientes.csv, de tools/referencia/filon.py): fórmula cerrada en mpmath a 60 dígitos. */
class FilonCoeficientes(val theta: Double, val alfa: Double, val beta: Double, val gamma: Double)

object ReferenciasIntegrales {
    private fun lineas(recurso: String, ejecutar: String): List<List<String>> {
        val flujo = ReferenciasIntegrales::class.java.getResourceAsStream("/referencias/$recurso")
            ?: throw IllegalStateException("falta referencias/$recurso (ejecuta tools/referencia/$ejecutar)")
        return flujo.bufferedReader(Charsets.UTF_8).use { it.readLines() }.filter { it.isNotBlank() }.map { it.split(';') }
    }

    fun todas(): List<IntegralReferencia> = lineas("integrales.csv", "integrales.py").map { IntegralReferencia(it[0], it[1].toDouble(), it[2].toDouble(), it[3].toDouble()) }

    fun gk15(): List<NodoGk> = lineas("gk15.csv", "gauss_kronrod.py").map { NodoGk(it[0].toDouble(), it[1].toDouble(), it[2].toDouble()) }

    private fun limite(t: String): Double = when (t) { "inf" -> Double.POSITIVE_INFINITY; "-inf" -> Double.NEGATIVE_INFINITY; else -> t.toDouble() }

    /** Integrales impropias (impropias.csv): los límites pueden ser infinitos. */
    fun impropias(): List<IntegralReferencia> = lineas("impropias.csv", "integrales_especiales.py").map { IntegralReferencia(it[0], limite(it[1]), limite(it[2]), it[3].toDouble()) }

    /** Integrales con una singularidad integrable en un extremo (singulares.csv). */
    fun singulares(): List<IntegralReferencia> = lineas("singulares.csv", "integrales_especiales.py").map { IntegralReferencia(it[0], it[1].toDouble(), it[2].toDouble(), it[3].toDouble()) }

    fun oscilatorias(): List<OscilatoriaReferencia> =
        lineas("oscilatorias.csv", "integrales_especiales.py").map { OscilatoriaReferencia(it[0], it[1].toDouble(), it[2].toDouble(), it[3].toDouble(), it[4] == "seno", it[5].toDouble()) }

    fun valoresPrincipales(): List<PrincipalReferencia> =
        lineas("valor_principal.csv", "integrales_especiales.py").map { PrincipalReferencia(it[0], it[1].toDouble(), it[2].toDouble(), it[3].toDouble(), it[4].toDouble()) }

    fun filon(): List<FilonCoeficientes> = lineas("filon_coeficientes.csv", "filon.py").map { FilonCoeficientes(it[0].toDouble(), it[1].toDouble(), it[2].toDouble(), it[3].toDouble()) }
}
