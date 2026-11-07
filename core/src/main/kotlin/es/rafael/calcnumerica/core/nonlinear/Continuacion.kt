package es.rafael.calcnumerica.core.nonlinear

import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Residuo
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.deriv.CampoVectorial
import es.rafael.calcnumerica.core.linalg.LU
import es.rafael.calcnumerica.core.linalg.contextoPorOmision
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign

/**
 * Opciones de la continuación: la [tolerancia] relativa del corrector de Newton (paso ≤ tolerancia·(1 + ‖x‖∞)), los [pasos] iniciales en que se divide el
 * intervalo de λ (el paso se adapta), el máximo de iteraciones del corrector y el máximo de puntos de la rama.
 */
class OpcionesContinuacion(val tolerancia: Double = 1e-10, val pasos: Int = 20, val maxIteracionesCorrector: Int = 20, val maxPuntos: Int = 100_000)

/** La solución de F(x, λ₁) = 0 y la [rama] recorrida: una fila por punto (λ, x₁…xₙ, ‖F‖∞). */
class RamaContinuacion internal constructor(val x: Valor.Vector, val lambdaFinal: Double, val rama: List<DoubleArray>, val normaF: Double, val condicionJ: Double?) : ConSalidas {
    override fun salidas(): List<Salida> {
        val n = x.tamano
        val columnas = listOf("λ") + (1..n).map { "x$it" } + listOf("‖F‖∞")
        return listOf(Salida("x", x), Salida("rama", Valor.Tabla(columnas, rama)))
    }

    override fun toString() = "RamaContinuacion(λ=$lambdaFinal, ${rama.size} puntos)"
}

/**
 * **Continuación en un parámetro** (SPEC §10; Allgower y Georg, *Numerical Continuation Methods*, 1990; Kelley, *Solving Nonlinear Equations with Newton's Method*, §8):
 * sigue la solución x(λ) de F(x, λ) = 0 desde λ₀ hasta λ₁. Parte de una solución en λ₀ (el x₀ dado se CORRIGE con Newton hasta que lo sea) y en cada paso
 * PREDICE con la secante de los dos últimos puntos y CORRIGE con Newton (jacobiano central) en el nuevo λ. El paso se agranda si el corrector converge en pocas
 * iteraciones y se divide por dos si falla; si baja de 1e-9 del intervalo se rinde.
 *
 * Es continuación en el parámetro NATURAL: no puede pasar un punto de retorno (donde ∂F/∂x es singular y la rama da la vuelta, como x² = λ en λ = 0); se
 * detiene ahí con un fallo que lo dice y la última solución como aproximación parcial. Para pasarlo haría falta continuación por longitud de arco.
 */
object Continuacion {
    fun seguir(
        f: CampoParametrico, x0: DoubleArray, lambda0: Double, lambda1: Double,
        op: OpcionesContinuacion = OpcionesContinuacion(), ctx: ContextoCalculo = contextoPorOmision(),
    ): Resultado<RamaContinuacion> {
        if (x0.isEmpty() || x0.any { !it.isFinite() }) return Resultado.fallo(ErrorNumerico.ParametroInvalido("punto inicial", "hace falta un número finito por incógnita"))
        if (!lambda0.isFinite() || !lambda1.isFinite()) return Resultado.fallo(ErrorNumerico.ParametroInvalido("λ", "los extremos del intervalo deben ser números finitos"))
        if (lambda0 == lambda1) return Resultado.fallo(ErrorNumerico.ParametroInvalido("intervalo de λ", "λ₀ y λ₁ son iguales: no hay nada que continuar"))
        if (op.pasos !in 1..1_000_000) return Resultado.fallo(ErrorNumerico.ParametroInvalido("pasos", "debe ser un entero entre 1 y 1 000 000"))
        if (!(op.tolerancia.isFinite() && op.tolerancia >= 8.0 * EPSILON && op.tolerancia < 1.0)) return Resultado.fallo(ErrorNumerico.ParametroInvalido("tolerancia", "debe estar entre 8·ε y 1"))
        var lambda = lambda0
        val ev = Evaluador(CampoVectorial { x -> f.evaluar(x, lambda) }, ctx)
        val n = x0.size
        val inicial = corregir(ev, x0, op.tolerancia, 50, ctx)
            ?: return Resultado.fallo(
                ErrorNumerico.NoConverge(0, 50, "el punto inicial no converge a una solución de F(x, λ₀) = 0 con λ₀ = ${f3(lambda0)}: pruebe otro x₀"),
                Valor.Vector(x0), 0, ev.evaluaciones,
            )
        var x = inicial.first
        val total = abs(lambda1 - lambda0)
        val direccion = sign(lambda1 - lambda0)
        var h = total / op.pasos
        val hMin = total * 1e-9
        val hMax = 4.0 * total / op.pasos
        val rama = ArrayList<DoubleArray>()
        fun fila(l: Double, v: DoubleArray): DoubleArray {
            val fv = ev.ev(v)
            return doubleArrayOf(l) + v + doubleArrayOf(fv?.let { normaInf(it) } ?: Double.NaN)
        }
        rama.add(fila(lambda, x))
        var anterior: DoubleArray? = null
        var hAnterior = h
        var aceptados = 0
        while (abs(lambda1 - lambda) > 1e-14 * total) {
            ctx.punto()
            if (rama.size >= op.maxPuntos) {
                return Resultado.fallo(ErrorNumerico.NoConverge(aceptados, op.maxPuntos, "la rama tiene más de ${op.maxPuntos} puntos antes de llegar a λ₁ = ${f3(lambda1)}"), Valor.Vector(x), aceptados, ev.evaluaciones)
            }
            val paso = min(h, abs(lambda1 - lambda))
            val nuevo = if (abs(lambda1 - (lambda + direccion * paso)) < 1e-14 * total) lambda1 else lambda + direccion * paso
            val prediccion = anterior?.let { a -> DoubleArray(n) { x[it] + (x[it] - a[it]) * (paso / hAnterior) } } ?: x
            val previo = lambda
            lambda = nuevo
            var sol = corregir(ev, prediccion, op.tolerancia, op.maxIteracionesCorrector, ctx)
            if (sol == null && prediccion !== x) sol = corregir(ev, x, op.tolerancia, op.maxIteracionesCorrector, ctx)
            if (sol == null) {
                lambda = previo
                h = paso / 2.0
                if (h < hMin) {
                    return Resultado.fallo(
                        ErrorNumerico.NoConverge(
                            aceptados, op.maxPuntos,
                            "la continuación se detuvo en λ ≈ ${f3(lambda)}: el jacobiano ∂F/∂x se vuelve singular o la rama gira (punto de retorno) y no se puede pasar de λ = ${f3(lambda)} a λ = ${f3(nuevo)} por el parámetro natural; haría falta continuación por longitud de arco",
                        ),
                        Valor.Vector(x), aceptados, ev.evaluaciones, emptyList(),
                    )
                }
                continue
            }
            anterior = x
            hAnterior = paso
            x = sol.first
            aceptados++
            rama.add(fila(lambda, x))
            h = when {
                sol.second <= 3 -> min(h * 1.5, hMax)
                sol.second >= 8 -> max(h * 0.7, hMin)
                else -> h
            }
        }
        lambda = lambda1
        val fx = ev.ev(x) ?: return Resultado.fallo(ErrorNumerico.FuncionNoDefinida(lambda1, "F no está definida en la solución final"), Valor.Vector(x), aceptados, ev.evaluaciones)
        val cert = Certificacion.evaluar(ev, x, fx, 1.0, ctx)
        val avisos = ArrayList<Aviso>()
        avisos.add(Aviso(CodigoAviso.GENERAL, "Continuación en el parámetro natural: ${rama.size} puntos de λ = ${f3(lambda0)} a λ = ${f3(lambda1)}; predictor de secante y corrector de Newton."))
        avisos.addAll(cert.avisos)
        return Resultado.exito(
            RamaContinuacion(Valor.Vector(x), lambda1, rama, normaInf(fx), cert.condicion), CriterioParada.PasosFijos(aceptados.toLong()), MetodoId.NOLINEAL_CONTINUACION,
            errorEstimado = cert.error, residuo = Residuo(norma2(fx), normaInf(x), "‖F(x, λ₁)‖₂ frente a ‖x‖∞"),
            iteraciones = aceptados, evaluaciones = ev.evaluaciones, avisos = avisos, comprobacion = cert.comprobacion,
        )
    }

    /** Newton sin amortiguar sobre F(·, λ actual): devuelve (solución, iteraciones) o `null` si no converge, J es singular o se sale de rango. */
    private fun corregir(ev: Evaluador, x0: DoubleArray, tolerancia: Double, maxIter: Int, ctx: ContextoCalculo): Pair<DoubleArray, Int>? {
        val x = x0.copyOf()
        for (k in 1..maxIter) {
            val fx = ev.ev(x) ?: return null
            if (fx.size != x.size) return null
            val j = JacobianoCentral.calcular(ev, x, ctx) ?: return null
            val lu = LU.factorizarDensa(j.copia(), ctx)
            if (lu.singular) return null
            val delta = LU.resolver(lu, DoubleArray(x.size) { -fx[it] })
            if (delta.any { !it.isFinite() }) return null
            val tamano = normaInf(delta)
            if (tamano > 1e6 * (1.0 + normaInf(x0))) return null
            for (i in x.indices) x[i] += delta[i]
            if (tamano <= tolerancia * (1.0 + normaInf(x))) return x to k
        }
        return null
    }
}
