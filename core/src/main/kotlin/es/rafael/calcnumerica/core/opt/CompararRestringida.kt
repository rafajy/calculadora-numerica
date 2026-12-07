package es.rafael.calcnumerica.core.opt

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
import es.rafael.calcnumerica.core.linalg.contextoPorOmision
import kotlin.math.abs
import kotlin.math.max

/** La comparación de los métodos con restricciones; en las salidas, −1 es «no se aplica o no converge». */
class ComparacionRestringida internal constructor(val comparacion: Comparacion<ResultadoRestringido>) : ConSalidas {
    override fun salidas(): List<Salida> {
        val filas = comparacion.filas.mapIndexed { k, f ->
            val r = (f.resultado as? Resultado.Exito)?.valor
            doubleArrayOf(k + 1.0, r?.fx ?: -1.0, r?.violacion ?: -1.0, f.residuo ?: -1.0, if (f.exito) f.iteraciones.toDouble() else -1.0, if (f.exito) f.evaluaciones.toDouble() else -1.0, f.tiempoMs.toDouble(), f.discrepancia ?: -1.0)
        }
        return listOf(Salida("comparación", Valor.Tabla(listOf("n.º", "f(x)", "violación", "residuo KKT", "iteraciones", "evaluaciones", "tiempo (ms)", "discrepancia"), filas)))
    }

    override fun toString() = "ComparacionRestringida(${comparacion.filas.size} métodos)"
}

/**
 * **Comparación de métodos con restricciones** (SPEC §15): penalización, Lagrangiano aumentado, SQP, L-BFGS-B y región de confianza sobre el mismo problema y el mismo
 * x₀, con f(x), la violación, el residuo KKT, iteraciones, evaluaciones, tiempo y la discrepancia ‖x − x◆‖∞/(1 + ‖x◆‖∞) con el de menor residuo KKT (◆). Los dos
 * últimos solo admiten cotas: con restricciones generales son una fila con su motivo.
 */
object CompararRestringida {
    fun de(p: ProblemaRestringido, x0: DoubleArray, op: OpcionesRestringidas = OpcionesRestringidas(), ctx: ContextoCalculo = contextoPorOmision()): Resultado<ComparacionRestringida> {
        val candidatos = listOf<Candidato<ResultadoRestringido>>(
            Candidato(MetodoId.OPT_PENALIZACION, Trabajo { c -> Penalizacion.minimizar(p, x0, op, c) }),
            Candidato(MetodoId.OPT_LAGRANGIANO, Trabajo { c -> LagrangianoAumentado.minimizar(p, x0, op, c) }),
            Candidato(MetodoId.OPT_SQP, Trabajo { c -> Sqp.minimizar(p, x0, op, c) }),
            Candidato(MetodoId.OPT_LBFGSB, Trabajo { c -> LBfgsB.minimizar(p, x0, op, c) }),
            Candidato(MetodoId.OPT_REGION_CONFIANZA, Trabajo { c -> RegionConfianza.minimizar(p, x0, op, c) }),
        )
        val c = Comparador.comparar(candidatos, ctx) { v, ref ->
            var d = 0.0
            var norma = 0.0
            for (i in 0 until v.x.tamano) { d = max(d, abs(v.x[i] - ref.x[i])); norma = max(norma, abs(ref.x[i])) }
            d / (1.0 + norma)
        }
        if (c.filas.none { it.exito }) return Resultado.fallo(ErrorNumerico.ProblemaIncompatible("ningún método resolvió el problema: ${c.filas.mapNotNull { it.mensaje }.firstOrNull() ?: ""}"))
        val fallidos = c.filas.filter { !it.exito }
        val avisos = if (fallidos.isEmpty()) emptyList() else listOf(Aviso(CodigoAviso.GENERAL, "No se aplican o no convergen: " + fallidos.joinToString("; ") { "${it.metodo.name.removePrefix("OPT_")}: ${it.mensaje}" }))
        return Resultado.exito(ComparacionRestringida(c), CriterioParada.MetodoDirecto, MetodoId.OPT_COMPARAR_RESTRINGIDO, avisos = avisos)
    }
}
