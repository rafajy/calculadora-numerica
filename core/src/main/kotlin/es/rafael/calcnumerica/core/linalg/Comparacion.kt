package es.rafael.calcnumerica.core.linalg

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.common.Candidato
import es.rafael.calcnumerica.core.common.Comparacion
import es.rafael.calcnumerica.core.common.Comparador
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Trabajo
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso

/** La comparación de varias descomposiciones de la misma matriz: [comparacion] es la tabla completa y [salidas] el residuo y el tiempo de cada una. */
class ComparacionDescomposiciones internal constructor(val comparacion: Comparacion<ConSalidas>) : ConSalidas {
    override fun salidas(): List<Salida> {
        // residuo −1: la descomposición no se aplica a esta matriz
        val filas = comparacion.filas.mapIndexed { k, f -> doubleArrayOf(k + 1.0, f.residuo ?: -1.0, f.tiempoMs.toDouble()) }
        return listOf(Salida("residuo y tiempo", Valor.Tabla(listOf("n.º", "residuo", "tiempo (ms)"), filas)))
    }

    override fun toString() = "ComparacionDescomposiciones(${comparacion.filas.size} métodos)"
}

/**
 * **Comparar descomposiciones** (SPEC §9, SPEC §15): LU, QR, QR con pivoteo, Cholesky y SVD sobre la MISMA matriz, lado a lado, con su residuo posterior
 * (‖A − factorización‖), su comprobación y el tiempo. Un método que no se aplica (LU y Cholesky piden una matriz cuadrada, Cholesky además simétrica
 * definida positiva) es una fila con su motivo, no un fallo de la comparación. La «referencia» (◆) es la de menor residuo.
 */
object CompararDescomposiciones {
    fun de(a: Valor.Matriz, ctx: ContextoCalculo = contextoPorOmision()): Resultado<ComparacionDescomposiciones> {
        Entrada.problema(a)?.let { return Resultado.fallo(it) }
        val candidatos = listOf<Candidato<ConSalidas>>(
            Candidato(MetodoId.MATRICES_LU, Trabajo { c -> LU.factorizar(a, c) }),
            Candidato(MetodoId.MATRICES_QR, Trabajo { c -> QR.factorizar(a, c) }),
            Candidato(MetodoId.MATRICES_QR_PIVOTEO, Trabajo { c -> QRPivoteo.factorizar(a, c) }),
            Candidato(MetodoId.MATRICES_CHOLESKY, Trabajo { c -> Cholesky.factorizar(a, c) }),
            Candidato(MetodoId.MATRICES_SVD, Trabajo { c -> SVD.factorizar(a, c) }),
        )
        val c = Comparador.comparar(candidatos, ctx) { _, _ -> 0.0 }
        val avisos = ArrayList<Aviso>()
        val fallidos = c.filas.filter { !it.exito }
        if (fallidos.isNotEmpty()) avisos.add(Aviso(CodigoAviso.GENERAL, "No se aplican: " + fallidos.joinToString("; ") { "${it.metodo.name.removePrefix("MATRICES_")}: ${it.mensaje}" }))
        if (c.filas.none { it.exito }) return Resultado.fallo(ErrorNumerico.ProblemaIncompatible("ninguna descomposición se pudo calcular"), avisos = avisos)
        return Resultado.exito(ComparacionDescomposiciones(c), CriterioParada.MetodoDirecto, MetodoId.MATRICES_COMPARAR, avisos = avisos)
    }
}
