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
import kotlin.math.cbrt
import kotlin.math.max

/** Una función f(x, p) con un parámetro p. */
fun interface FuncionParametrica {
    fun evaluar(x: DoubleArray, p: Double): Double
}

/** Opciones de la sensibilidad: cuántos [puntos] de p y las opciones del optimizador local (BFGS). */
class OpcionesSensibilidad(val puntos: Int = 21, val local: OpcionesOptimizacion = OpcionesOptimizacion())

/** Un punto del barrido: el parámetro [p], el minimizador x*(p), f*(p) y la [derivada] d(f*)/dp por el teorema de la envolvente. */
class PuntoSensibilidad internal constructor(val p: Double, val x: DoubleArray, val fx: Double, val derivada: Double)

/** El barrido: los [puntos] y los valores de p donde el mínimo [saltos] de pozo. */
class ResultadoSensibilidad internal constructor(val puntos: List<PuntoSensibilidad>, val saltos: List<Double>, val fallidos: Int) : ConSalidas {
    override fun salidas(): List<Salida> {
        val n = puntos.first().x.size
        val columnas = listOf("p", "f*(p)", "df*/dp") + (1..n).map { "x$it*" }
        return listOf(Salida("sensibilidad", Valor.Tabla(columnas, puntos.map { q -> doubleArrayOf(q.p, q.fx, q.derivada) + q.x })))
    }

    override fun toString() = "ResultadoSensibilidad(${puntos.size} puntos, ${saltos.size} saltos)"
}

/**
 * **Sensibilidad paramétrica** (SPEC §11; Fiacco, *Introduction to Sensitivity and Stability Analysis in Nonlinear Programming*, 1983): para p = p₀, …, p₁ se minimiza f(·, p)
 * con BFGS partiendo del mínimo del p anterior (seguimiento por continuación), y se da x*(p), f*(p) y la derivada d(f*)/dp = ∂f/∂p(x*(p), p) por el **teorema de la
 * envolvente** (en un mínimo, ∇ₓf = 0, así que la variación de x* no aporta a primer orden). Si el mínimo seguido desaparece y el método cae en otro pozo, x*(p) da un
 * salto (‖Δx*‖ ≫ los pasos habituales) y se avisa: ahí f*(p) deja de ser derivable.
 */
object SensibilidadParametrica {
    fun barrer(f: FuncionParametrica, x0: DoubleArray, desde: Double, hasta: Double, op: OpcionesSensibilidad = OpcionesSensibilidad(), ctx: ContextoCalculo = contextoPorOmision()): Resultado<ResultadoSensibilidad> {
        Validacion.entrada(x0, op.local)?.let { return Resultado.fallo(it) }
        if (!desde.isFinite() || !hasta.isFinite() || desde == hasta) return Resultado.fallo(ErrorNumerico.ParametroInvalido("intervalo de p", "hacen falta dos valores finitos y distintos"))
        if (op.puntos !in 2..10_000) return Resultado.fallo(ErrorNumerico.ParametroInvalido("puntos", "debe ser un entero entre 2 y 10 000"))
        val puntos = ArrayList<PuntoSensibilidad>()
        var x = x0.copyOf()
        var fallidos = 0
        var evaluaciones = 0L
        for (i in 0 until op.puntos) {
            ctx.punto()
            ctx.progreso(i.toDouble() / op.puntos, null)
            val p = desde + (hasta - desde) * i / (op.puntos - 1)
            val r = Bfgs.minimizar(FuncionMultivariable { z -> f.evaluar(z, p) }, x, op.local, ctx)
            evaluaciones += r.evaluaciones
            val e = r as? Resultado.Exito
            if (e == null || e.valor.clasificacion == TipoPunto.MAXIMO_LOCAL || e.valor.clasificacion == TipoPunto.SILLA) { fallidos++; continue }
            x = e.valor.x.aArray()
            val h = cbrt(2.220446049250313E-16) * max(1.0, abs(p))
            val d = (f.evaluar(x, p + h) - f.evaluar(x, p - h)) / (2.0 * h)
            evaluaciones += 2
            puntos.add(PuntoSensibilidad(p, x, e.valor.fx, d))
        }
        if (puntos.size < 2) return Resultado.fallo(ErrorNumerico.NoConverge(op.puntos, op.puntos, "solo ${puntos.size} valores de p dieron un mínimo: no hay curva que seguir"))
        // saltos: ‖Δx*‖∞ mucho mayor que el paso habitual
        val pasos = puntos.zipWithNext().map { (a, b) -> (0 until a.x.size).maxOf { abs(a.x[it] - b.x[it]) } }
        val mediana = pasos.sorted()[pasos.size / 2]
        val saltos = puntos.zipWithNext().withIndex().filter { (k, par) -> pasos[k] > max(10.0 * mediana, 1e-3 * (1.0 + normaInf(par.first.x))) }.map { (_, par) -> 0.5 * (par.first.p + par.second.p) }
        val avisos = ArrayList<Aviso>()
        if (saltos.isNotEmpty()) avisos.add(Aviso(CodigoAviso.GENERAL, "El mínimo seguido salta a otro pozo cerca de p = ${saltos.joinToString(", ") { f3(it) }}: ahí x*(p) es discontinua y f*(p) deja de ser derivable."))
        if (fallidos > 0) avisos.add(Aviso(CodigoAviso.GENERAL, "En $fallidos valores de p no se encontró un mínimo (se omiten)."))
        avisos.add(Aviso(CodigoAviso.MINIMO_LOCAL_CANDIDATO, "Cada x*(p) es un mínimo local candidato seguido por continuación desde el anterior, no necesariamente el global para ese p."))
        return Resultado.exito(ResultadoSensibilidad(puntos, saltos, fallidos), CriterioParada.PasosFijos(op.puntos.toLong()), MetodoId.OPT_SENSIBILIDAD, iteraciones = op.puntos, evaluaciones = evaluaciones, avisos = avisos)
    }
}
