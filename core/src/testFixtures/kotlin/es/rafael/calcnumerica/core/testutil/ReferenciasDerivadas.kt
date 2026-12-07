package es.rafael.calcnumerica.core.testutil

import es.rafael.calcnumerica.core.plataforma.toDouble

/** Una derivada de referencia (derivadas.csv, de tools/referencia/derivadas.py): `expresion` es la de la calculadora. */
class DerivadaReferencia(val expresion: String, val x: Double, val orden: Int, val valor: Double) {
    override fun toString() = "$expresion, orden $orden en x = $x"
}

object ReferenciasDerivadas {
    fun todas(): List<DerivadaReferencia> {
        val flujo = textoRecurso("/referencias/derivadas.csv")
            ?: throw IllegalStateException("falta referencias/derivadas.csv (ejecuta tools/referencia/derivadas.py)")
        return flujo.lines().filter { it.isNotBlank() }.map { linea ->
            val p = linea.split(';')
            DerivadaReferencia(p[0], p[1].toDouble(), p[2].toInt(), p[3].toDouble())
        }
    }
}
