package es.rafael.calcnumerica.core.testutil

import java.lang.Math

/** Una fila de complejas.csv: f(re + im·i) = reEsperado + imEsperado·i (las entradas pueden llevar cero con signo). */
class FilaCompleja(val funcion: String, val re: Double, val im: Double, val reEsperado: Double, val imEsperado: Double) {
    override fun toString() = "$funcion(${re}${if (im.isSign()) "-" else "+"}${Math.abs(im)}i)"

    private fun Double.isSign() = this < 0 || (this == 0.0 && 1.0 / this < 0)
}

/** z^w = esperado (potencias_complejas.csv). */
class FilaPotencia(val re: Double, val im: Double, val wRe: Double, val wIm: Double, val reEsperado: Double, val imEsperado: Double)

/**
 * Referencias de las funciones complejas, generadas con mpmath por tools/referencia/complejas.py. Un cero con
 * signo en la entrada (`-0.0`) elige el lado del corte de rama: el valor esperado es el de ese lado.
 */
object ReferenciasComplejas {
    private fun lineas(nombre: String): List<List<String>> {
        val flujo = ReferenciasComplejas::class.java.getResourceAsStream("/referencias/$nombre")
            ?: throw IllegalStateException("falta referencias/$nombre (ejecuta tools/referencia/complejas.py)")
        return flujo.bufferedReader(Charsets.UTF_8).use { it.readLines() }.filter { it.isNotBlank() }.map { it.split(';') }
    }

    fun funciones(): List<FilaCompleja> = lineas("complejas.csv").map {
        FilaCompleja(it[0], it[1].toDouble(), it[2].toDouble(), it[3].toDouble(), it[4].toDouble())
    }

    fun potencias(): List<FilaPotencia> = lineas("potencias_complejas.csv").map {
        FilaPotencia(it[1].toDouble(), it[2].toDouble(), it[3].toDouble(), it[4].toDouble(), it[5].toDouble(), it[6].toDouble())
    }
}
