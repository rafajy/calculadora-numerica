package es.rafael.calcnumerica.core.sparse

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
import es.rafael.calcnumerica.core.linalg.SolucionSistema
import es.rafael.calcnumerica.core.linalg.contextoPorOmision
import kotlin.math.abs
import kotlin.math.max

/** La comparación de métodos o de precondicionadores sobre el mismo sistema disperso: [precondicionadores] es el de cada fila; en las salidas, −1 es «no se aplica». */
class ComparacionDispersos internal constructor(val comparacion: Comparacion<SolucionSistema>, val precondicionadores: List<TipoPrecondicionador>) : ConSalidas {
    override fun salidas(): List<Salida> {
        val filas = comparacion.filas.mapIndexed { k, f ->
            doubleArrayOf(k + 1.0, f.residuo ?: -1.0, if (f.exito) f.iteraciones.toDouble() else -1.0, if (f.exito) f.evaluaciones.toDouble() else -1.0, f.tiempoMs.toDouble(), f.discrepancia ?: -1.0)
        }
        return listOf(Salida("comparación", Valor.Tabla(listOf("n.º", "residuo ‖b − A·x‖₂", "iteraciones", "productos A·v", "tiempo (ms)", "discrepancia"), filas)))
    }

    override fun toString() = "ComparacionDispersos(${comparacion.filas.size} filas)"
}

/**
 * **Comparación para sistemas dispersos** (SPEC §10, §15): [metodos] pone PCG, MINRES, GMRES(m) y BiCGSTAB con el precondicionador elegido; [precondicionadores]
 * pone un método con ninguno, Jacobi, ILU(0) e IC(0). Cada fila trae su residuo verdadero, iteraciones, productos matriz-vector, tiempo y la discrepancia
 * ‖x − x◆‖∞/‖x◆‖∞ con la de menor residuo (◆); lo que no se aplica (PCG con una matriz no simétrica, ILU(0) con PCG…) es una fila con su motivo.
 */
object CompararDispersos {
    private fun resolver(metodo: MetodoId, a: Csr, b: DoubleArray, op: OpcionesDispersas, ctx: ContextoCalculo): Resultado<SolucionSistema> = when (metodo) {
        MetodoId.SPARSE_PCG -> Pcg.resolver(a, b, op, ctx)
        MetodoId.SPARSE_MINRES -> Minres.resolver(a, b, op, ctx)
        MetodoId.SPARSE_GMRES -> Gmres.resolver(a, b, op, ctx)
        MetodoId.SPARSE_BICGSTAB -> BiCgStab.resolver(a, b, op, ctx)
        else -> Resultado.fallo(ErrorNumerico.ParametroInvalido("método", "$metodo no es un método para sistemas dispersos"))
    }

    private fun distancia(v: SolucionSistema, ref: SolucionSistema): Double {
        val x = v.x
        val y = ref.x
        var d = 0.0
        var norma = 0.0
        for (i in 0 until x.tamano) { d = max(d, abs(x[i] - y[i])); norma = max(norma, abs(y[i])) }
        return if (norma == 0.0) d else d / norma
    }

    private fun comparar(candidatos: List<Candidato<SolucionSistema>>, etiquetas: List<TipoPrecondicionador>, metodo: MetodoId, ctx: ContextoCalculo): Resultado<ComparacionDispersos> {
        val c = Comparador.comparar(candidatos, ctx, ::distancia)
        if (c.filas.none { it.exito }) return Resultado.fallo(ErrorNumerico.ProblemaIncompatible("ninguna combinación pudo resolver el sistema: ${c.filas.mapNotNull { it.mensaje }.firstOrNull() ?: ""}"))
        val fallidos = c.filas.withIndex().filter { !it.value.exito }
        val avisos = if (fallidos.isEmpty()) emptyList() else listOf(Aviso(CodigoAviso.GENERAL, "No se aplican o no convergen: " + fallidos.joinToString("; ") { "fila ${it.index + 1}: ${it.value.mensaje}" }))
        return Resultado.exito(ComparacionDispersos(c, etiquetas), CriterioParada.MetodoDirecto, metodo, avisos = avisos)
    }

    fun metodos(a: Csr, b: DoubleArray, opciones: OpcionesDispersas = OpcionesDispersas(), ctx: ContextoCalculo = contextoPorOmision()): Resultado<ComparacionDispersos> {
        val ids = listOf(MetodoId.SPARSE_PCG, MetodoId.SPARSE_MINRES, MetodoId.SPARSE_GMRES, MetodoId.SPARSE_BICGSTAB)
        return comparar(ids.map { id -> Candidato(id, Trabajo { c -> resolver(id, a, b, opciones, c) }) }, ids.map { opciones.precondicionador }, MetodoId.SPARSE_COMPARAR, ctx)
    }

    fun precondicionadores(metodo: MetodoId, a: Csr, b: DoubleArray, opciones: OpcionesDispersas = OpcionesDispersas(), ctx: ContextoCalculo = contextoPorOmision()): Resultado<ComparacionDispersos> {
        val tipos = TipoPrecondicionador.entries
        val candidatos = tipos.map { t ->
            val o = OpcionesDispersas(opciones.tolerancia, opciones.maxIteraciones, opciones.reinicio, t, opciones.x0)
            Candidato(metodo, Trabajo { c -> resolver(metodo, a, b, o, c) })
        }
        return comparar(candidatos, tipos, MetodoId.SPARSE_COMPARAR_PREC, ctx)
    }
}
