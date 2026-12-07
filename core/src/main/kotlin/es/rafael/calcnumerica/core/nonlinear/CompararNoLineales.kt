package es.rafael.calcnumerica.core.nonlinear

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.Candidato
import es.rafael.calcnumerica.core.common.CodigoAviso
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
import es.rafael.calcnumerica.core.deriv.CampoVectorial
import es.rafael.calcnumerica.core.linalg.contextoPorOmision
import kotlin.math.abs
import kotlin.math.max

/** La comparación de los métodos para F(x) = 0 desde el mismo punto inicial; en las salidas, −1 es «no se aplica o no converge». */
class ComparacionNoLineales internal constructor(val comparacion: Comparacion<SolucionNoLineal>) : ConSalidas {
    override fun salidas(): List<Salida> {
        val filas = comparacion.filas.mapIndexed { k, f ->
            doubleArrayOf(k + 1.0, f.residuo ?: -1.0, if (f.exito) f.iteraciones.toDouble() else -1.0, if (f.exito) f.evaluaciones.toDouble() else -1.0, f.tiempoMs.toDouble(), f.discrepancia ?: -1.0)
        }
        return listOf(Salida("comparación", Valor.Tabla(listOf("n.º", "residuo ‖F‖₂", "iteraciones", "evaluaciones de F", "tiempo (ms)", "discrepancia"), filas)))
    }

    override fun toString() = "ComparacionNoLineales(${comparacion.filas.size} métodos)"
}

/**
 * **Comparación de métodos para sistemas no lineales** (SPEC §15): Newton amortiguado, Broyden, Levenberg-Marquardt y dogleg desde el mismo x₀, con su residuo,
 * iteraciones, evaluaciones de F (aquí se ve lo que ahorra Broyden), tiempo y la discrepancia ‖x − x◆‖∞/(1 + ‖x◆‖∞) con el de menor residuo (◆). Lo que no se
 * aplica o no converge es una fila con su motivo.
 */
object CompararNoLineales {
    fun de(f: CampoVectorial, x0: DoubleArray, op: OpcionesNoLineales = OpcionesNoLineales(), ctx: ContextoCalculo = contextoPorOmision()): Resultado<ComparacionNoLineales> {
        Validacion.entrada(x0, op)?.let { return Resultado.fallo(it) }
        val candidatos = listOf<Candidato<SolucionNoLineal>>(
            Candidato(MetodoId.NOLINEAL_NEWTON, Trabajo { c -> NewtonAmortiguado.resolver(f, x0, op, c) }),
            Candidato(MetodoId.NOLINEAL_BROYDEN, Trabajo { c -> Broyden.resolver(f, x0, op, c) }),
            Candidato(MetodoId.NOLINEAL_LM, Trabajo { c -> LevenbergMarquardt.resolver(f, x0, op, c) }),
            Candidato(MetodoId.NOLINEAL_DOGLEG, Trabajo { c -> Dogleg.resolver(f, x0, op, c) }),
        )
        val c = Comparador.comparar(candidatos, ctx) { v, ref ->
            var d = 0.0
            var norma = 0.0
            for (i in 0 until v.x.tamano) { d = max(d, abs(v.x[i] - ref.x[i])); norma = max(norma, abs(ref.x[i])) }
            d / (1.0 + norma)
        }
        if (c.filas.none { it.exito }) {
            return Resultado.fallo(ErrorNumerico.ProblemaIncompatible("ningún método encontró una raíz desde ese punto inicial: ${c.filas.mapNotNull { it.mensaje }.firstOrNull() ?: ""}"))
        }
        val fallidos = c.filas.filter { !it.exito }
        val avisos = if (fallidos.isEmpty()) emptyList() else listOf(Aviso(CodigoAviso.GENERAL, "No se aplican o no convergen: " + fallidos.joinToString("; ") { "${it.metodo.name.removePrefix("NOLINEAL_")}: ${it.mensaje}" }))
        return Resultado.exito(ComparacionNoLineales(c), CriterioParada.MetodoDirecto, MetodoId.NOLINEAL_COMPARAR, avisos = avisos)
    }
}
