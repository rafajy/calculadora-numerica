package es.rafael.calcnumerica.core.opt

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.deriv.FuncionMultivariable
import es.rafael.calcnumerica.core.linalg.contextoPorOmision
import kotlin.math.abs
import kotlin.math.max

/** Opciones del frente de Pareto: cuántos [puntos] (pesos o valores de ε) y las opciones del optimizador de cada punto. */
class OpcionesPareto(val puntos: Int = 21, val local: OpcionesOptimizacion = OpcionesOptimizacion())

/** Un punto del frente: el [parametro] que lo generó (el peso w de f₁, o el ε de f₂ ≤ ε), su [x] y los dos objetivos. */
class PuntoPareto internal constructor(val parametro: Double, val x: DoubleArray, val f1: Double, val f2: Double)

/** El frente de Pareto: los puntos no dominados ordenados por f₁ creciente (y f₂ decreciente); [descartados] = puntos dominados o que no convergieron. */
class FrenteDePareto internal constructor(val metodo: MetodoId, val puntos: List<PuntoPareto>, val descartados: Int) : ConSalidas {
    override fun salidas(): List<Salida> {
        val n = puntos.first().x.size
        val parametro = if (metodo == MetodoId.OPT_PARETO_PONDERADA) "w (peso de f₁)" else "ε (f₂ ≤ ε)"
        val columnas = listOf(parametro, "f₁", "f₂") + (1..n).map { "x$it" }
        return listOf(Salida("frente de Pareto", Valor.Tabla(columnas, puntos.map { p -> doubleArrayOf(p.parametro, p.f1, p.f2) + p.x })))
    }

    override fun toString() = "FrenteDePareto($metodo, ${puntos.size} puntos)"
}

/**
 * **Frente de Pareto de dos objetivos** (SPEC §11; Miettinen, *Nonlinear Multiobjective Optimization*, 1999). Primero se calculan los dos «anclajes»: x₁* que minimiza f₁ y
 * x₂* que minimiza f₂ (con BFGS), que dan el punto utopía (f₁(x₁*), f₂(x₂*)) y el nadir (f₁(x₂*), f₂(x₁*)). Después:
 *
 * - [sumaPonderada]: para w = 1, …, 0 se minimiza w·f̂₁ + (1 − w)·f̂₂ con los objetivos NORMALIZADOS f̂ = (f − utopía)/(nadir − utopía) (así el peso significa lo mismo
 *   aunque un objetivo valga mil veces más que el otro). Solo alcanza la parte CONVEXA del frente;
 * - [epsilonRestriccion]: para ε entre f₂(x₂*) y f₂(x₁*) se minimiza f₁ con f₂ ≤ ε por SQP ([Sqp]); alcanza también las partes no convexas.
 *
 * Cada punto parte del anterior. Se descartan los dominados. Cada punto es un óptimo de Pareto LOCAL candidato.
 */
object Pareto {
    fun sumaPonderada(f1: FuncionMultivariable, f2: FuncionMultivariable, x0: DoubleArray, op: OpcionesPareto = OpcionesPareto(), ctx: ContextoCalculo = contextoPorOmision()): Resultado<FrenteDePareto> =
        frente(f1, f2, x0, op, ctx, MetodoId.OPT_PARETO_PONDERADA)

    fun epsilonRestriccion(f1: FuncionMultivariable, f2: FuncionMultivariable, x0: DoubleArray, op: OpcionesPareto = OpcionesPareto(), ctx: ContextoCalculo = contextoPorOmision()): Resultado<FrenteDePareto> =
        frente(f1, f2, x0, op, ctx, MetodoId.OPT_PARETO_EPSILON)

    private fun frente(f1: FuncionMultivariable, f2: FuncionMultivariable, x0: DoubleArray, op: OpcionesPareto, ctx: ContextoCalculo, metodo: MetodoId): Resultado<FrenteDePareto> {
        Validacion.entrada(x0, op.local)?.let { return Resultado.fallo(it) }
        if (op.puntos !in 2..1000) return Resultado.fallo(ErrorNumerico.ParametroInvalido("puntos", "debe ser un entero entre 2 y 1000"))
        var evaluaciones = 0L
        fun anclaje(f: FuncionMultivariable, nombre: String): DoubleArray? {
            val r = Bfgs.minimizar(f, x0, op.local, ctx)
            evaluaciones += r.evaluaciones
            return (r as? Resultado.Exito)?.valor?.takeIf { it.clasificacion != TipoPunto.MAXIMO_LOCAL && it.clasificacion != TipoPunto.SILLA }?.x?.aArray().also { if (it == null && nombre.isEmpty()) Unit }
        }
        val a1 = anclaje(f1, "f₁") ?: return Resultado.fallo(ErrorNumerico.NoConverge(0, op.local.maxIteraciones, "no se pudo minimizar f₁ por separado (¿no está acotada?): sin ese extremo no hay frente"))
        val a2 = anclaje(f2, "f₂") ?: return Resultado.fallo(ErrorNumerico.NoConverge(0, op.local.maxIteraciones, "no se pudo minimizar f₂ por separado (¿no está acotada?): sin ese extremo no hay frente"))
        val u1 = f1.evaluar(a1); val n1 = f1.evaluar(a2)
        val u2 = f2.evaluar(a2); val n2 = f2.evaluar(a1)
        val avisos = ArrayList<Aviso>()
        val puntos = ArrayList<PuntoPareto>()
        var descartados = 0
        val k = op.puntos
        if (!(n1 - u1 > 1e-12 * max(abs(u1), abs(n1)) && n2 - u2 > 1e-12 * max(abs(u2), abs(n2)))) {
            avisos.add(Aviso(CodigoAviso.GENERAL, "Los dos objetivos tienen (casi) el mismo mínimo: no hay conflicto entre ellos y el frente es un solo punto."))
            puntos.add(PuntoPareto(1.0, a1, u1, f2.evaluar(a1)))
        } else if (metodo == MetodoId.OPT_PARETO_PONDERADA) {
            var x = a1
            for (i in 0 until k) {
                ctx.punto()
                ctx.progreso(i.toDouble() / k, "punto ${i + 1} de $k")
                val w = 1.0 - i.toDouble() / (k - 1)
                // los extremos son los anclajes (volver a minimizar desde el propio mínimo no aporta nada)
                if (i == 0) { puntos.add(PuntoPareto(1.0, a1, u1, n2)); continue }
                if (i == k - 1) { puntos.add(PuntoPareto(0.0, a2, n1, u2)); continue }
                val phi = FuncionMultivariable { z -> w * (f1.evaluar(z) - u1) / (n1 - u1) + (1.0 - w) * (f2.evaluar(z) - u2) / (n2 - u2) }
                val r = Bfgs.minimizar(phi, x, op.local, ctx)
                evaluaciones += r.evaluaciones
                val e = r as? Resultado.Exito
                if (e == null) { descartados++; continue }
                x = e.valor.x.aArray()
                puntos.add(PuntoPareto(w, x, f1.evaluar(x), f2.evaluar(x)))
            }
            avisos.add(Aviso(CodigoAviso.GENERAL, "La suma ponderada (de los objetivos normalizados entre su mínimo y su valor en el mínimo del otro) solo encuentra la parte CONVEXA del frente; si el frente es no convexo, use la ε-restricción."))
        } else {
            puntos.add(PuntoPareto(n2, a1, u1, n2))
            var x = a1
            for (i in k - 2 downTo 1) {
                ctx.punto()
                ctx.progreso((k - 1 - i).toDouble() / k, "punto ${k - i} de $k")
                val eps = u2 + (n2 - u2) * i / (k - 1)
                val p = ProblemaRestringido(f1, desigualdades = listOf(FuncionMultivariable { z -> f2.evaluar(z) - eps }))
                val r = Sqp.minimizar(p, x, OpcionesRestringidas(tolerancia = op.local.tolerancia, maxIteraciones = op.local.maxIteraciones), ctx)
                evaluaciones += r.evaluaciones
                val e = r as? Resultado.Exito
                if (e == null || !e.valor.kkt.cumple) { descartados++; continue }
                x = e.valor.x.aArray()
                puntos.add(PuntoPareto(eps, x, f1.evaluar(x), f2.evaluar(x)))
            }
            puntos.add(PuntoPareto(u2, a2, n1, u2))
            avisos.add(Aviso(CodigoAviso.GENERAL, "Cada punto minimiza f₁ con f₂ ≤ ε (SQP con comprobación KKT); la ε-restricción alcanza también las partes no convexas del frente."))
        }
        // sin dominados, ordenado por f₁
        val ordenados = puntos.sortedWith(compareBy({ it.f1 }, { it.f2 }))
        val frente = ArrayList<PuntoPareto>()
        for (p in ordenados) {
            val tol = 1e-9 * (1.0 + abs(p.f2))
            if (frente.isEmpty() || p.f2 < frente.last().f2 - tol) frente.add(p) else descartados++
        }
        avisos.add(Aviso(CodigoAviso.MINIMO_LOCAL_CANDIDATO, "Cada punto es un óptimo de Pareto local candidato (ningún otro punto CERCANO mejora los dos objetivos a la vez); no se garantiza que el frente sea el global."))
        return Resultado.exito(FrenteDePareto(metodo, frente, descartados), CriterioParada.PasosFijos(k.toLong()), metodo, iteraciones = k, evaluaciones = evaluaciones, avisos = avisos)
    }
}
