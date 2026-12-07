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
import es.rafael.calcnumerica.core.deriv.FuncionMultivariable
import es.rafael.calcnumerica.core.linalg.contextoPorOmision
import kotlin.math.abs
import kotlin.math.max

/** La comparación de los métodos de optimización desde el mismo punto inicial; en las salidas, −1 es «no converge». */
class ComparacionOptimizacion internal constructor(val comparacion: Comparacion<ResultadoOptimizacion>) : ConSalidas {
    override fun salidas(): List<Salida> {
        val filas = comparacion.filas.mapIndexed { k, f ->
            doubleArrayOf(k + 1.0, (f.resultado as? Resultado.Exito)?.valor?.fx ?: Double.NaN, f.residuo ?: -1.0, if (f.exito) f.iteraciones.toDouble() else -1.0, if (f.exito) f.evaluaciones.toDouble() else -1.0, f.tiempoMs.toDouble(), f.discrepancia ?: -1.0)
        }.map { r -> DoubleArray(r.size) { i -> if (r[i].isNaN()) -1.0 else r[i] } }
        return listOf(Salida("comparación", Valor.Tabla(listOf("n.º", "f(x)", "‖∇f‖₂", "iteraciones", "evaluaciones de f", "tiempo (ms)", "discrepancia"), filas)))
    }

    override fun toString() = "ComparacionOptimizacion(${comparacion.filas.size} métodos)"
}

/**
 * **Comparación de métodos de optimización** (SPEC §15): gradiente, Newton, BFGS, Nelder-Mead y coordenadas desde el mismo x₀, con f(x), el gradiente final, las
 * iteraciones, las evaluaciones de f (lo que cuesta cada uno: BFGS y Newton usan derivadas, los otros no), el tiempo y la discrepancia ‖x − x◆‖∞/(1 + ‖x◆‖∞) con el de
 * menor gradiente (◆). Puede que no lleguen todos al mismo mínimo local: la discrepancia lo muestra.
 */
object CompararOptimizacion {
    fun de(f: FuncionMultivariable, x0: DoubleArray, op: OpcionesOptimizacion = OpcionesOptimizacion(), ctx: ContextoCalculo = contextoPorOmision()): Resultado<ComparacionOptimizacion> {
        Validacion.entrada(x0, op)?.let { return Resultado.fallo(it) }
        val candidatos = listOf<Candidato<ResultadoOptimizacion>>(
            Candidato(MetodoId.OPT_GRADIENTE, Trabajo { c -> Gradiente.minimizar(f, x0, op, c) }),
            Candidato(MetodoId.OPT_NEWTON, Trabajo { c -> NewtonHessiano.minimizar(f, x0, op, c) }),
            Candidato(MetodoId.OPT_BFGS, Trabajo { c -> Bfgs.minimizar(f, x0, op, c) }),
            Candidato(MetodoId.OPT_NELDER_MEAD, Trabajo { c -> NelderMead.minimizar(f, x0, op, c) }),
            Candidato(MetodoId.OPT_COORDENADAS, Trabajo { c -> Coordenadas.minimizar(f, x0, op, c) }),
        )
        val c = Comparador.comparar(candidatos, ctx) { v, ref ->
            var d = 0.0
            var norma = 0.0
            for (i in 0 until v.x.tamano) { d = max(d, abs(v.x[i] - ref.x[i])); norma = max(norma, abs(ref.x[i])) }
            d / (1.0 + norma)
        }
        if (c.filas.none { it.exito }) return Resultado.fallo(ErrorNumerico.ProblemaIncompatible("ningún método encontró un punto estacionario desde ese punto inicial: ${c.filas.mapNotNull { it.mensaje }.firstOrNull() ?: ""}"))
        val fallidos = c.filas.filter { !it.exito }
        val avisos = if (fallidos.isEmpty()) emptyList() else listOf(Aviso(CodigoAviso.GENERAL, "No convergen: " + fallidos.joinToString("; ") { "${it.metodo.name.removePrefix("OPT_")}: ${it.mensaje}" }))
        return Resultado.exito(ComparacionOptimizacion(c), CriterioParada.MetodoDirecto, MetodoId.OPT_COMPARAR, avisos = avisos)
    }
}
