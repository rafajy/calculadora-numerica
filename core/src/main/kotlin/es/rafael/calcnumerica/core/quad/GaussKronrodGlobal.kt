package es.rafael.calcnumerica.core.quad

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.common.AcumuladorNeumaier
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.roots.FuncionContada
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import java.util.PriorityQueue

/**
 * **Gauss-Kronrod 15/7 global con cola de prioridad** (SPEC §6; es el algoritmo QAG de QUADPACK): todas las regiones están en una cola ordenada
 * por error estimado, y en cada paso se parte la región de MAYOR error. Así el esfuerzo se concentra donde el integrando es difícil
 * (singularidades, picos) y no se refina lo que ya está bien. Termina cuando el error TOTAL (la suma de los de las regiones) es ≤ max(tolAbs, tolRel·|I|, 50ε∫|f|)
 * o se agotan [ParametrosIntegral.maxSubdivisiones] regiones (entonces es un fallo `NoConverge` con la mejor estimación).
 *
 * La traza guarda la evolución (subdivisión, integral, error, evaluaciones): su curva es la de convergencia del método.
 */
object GaussKronrodGlobal {
    fun integrar(f: FuncionEscalar, a: Double, b: Double, p: ParametrosIntegral, ctx: ContextoCalculo): Resultado<Integral> = integrar(f, a, b, p, ctx, abierta = false)

    /** Con [abierta] la comprobación posterior usa una regla que no evalúa en los extremos (tanh-sinh): para un integrando transformado no definido en ellos. */
    internal fun integrar(f: FuncionEscalar, a: Double, b: Double, p: ParametrosIntegral, ctx: ContextoCalculo, abierta: Boolean): Resultado<Integral> =
        Adaptativos.ejecutar(MetodoId.INTEG_GK_GLOBAL, f, a, b, p, ctx, usadoGk = true, abierta = abierta) { c, x, y, pp, cc -> nucleo(c, x, y, pp, cc) }

    private class Region(val a: Double, val b: Double, val r: ResultadoGk)

    /** [paneles] es el número de regiones iniciales: más de una evita que un integrando que se anula en los nodos de una sola regla se dé por cero. */
    internal fun nucleo(f: FuncionContada, a: Double, b: Double, p: ParametrosIntegral, ctx: ContextoCalculo, paneles: Int = Adaptativos.PANELES_INICIALES): Nucleo {
        val cola = PriorityQueue<Region>(compareByDescending<Region> { it.r.error })
        val integral = AcumuladorNeumaier()
        val error = AcumuladorNeumaier()
        val escala = AcumuladorNeumaier()
        fun agregar(g: Region, signo: Double) {
            integral.sumar(signo * g.r.integral)
            error.sumar(signo * g.r.error)
            escala.sumar(signo * g.r.absoluto)
        }
        val n0 = paneles
        for (k in 0 until n0) {
            val g = Region(nodo(a, b, k, n0), nodo(a, b, k + 1, n0), Gk15.evaluar(f, nodo(a, b, k, n0), nodo(a, b, k + 1, n0)))
            cola.add(g)
            agregar(g, 1.0)
        }
        val evaluacionesIniciales = ctx.evaluaciones - 15L * n0
        val filas = ArrayList<DoubleArray>()
        var subdivisiones = 0
        var motivo: String? = null
        var tol = tolerancia(p, integral.total(), escala.total())
        filas.add(doubleArrayOf(0.0, integral.total(), error.total(), (ctx.evaluaciones - evaluacionesIniciales).toDouble())) // el estado tras los paneles iniciales
        while (error.total() > tol && subdivisiones < p.maxSubdivisiones) {
            ctx.punto()
            if (subdivisiones % 16 == 0) ctx.progreso(subdivisiones.toDouble() / p.maxSubdivisiones, "subdivisiones")
            val peor = cola.poll() ?: break
            val medio = 0.5 * (peor.a + peor.b)
            if (medio <= peor.a || medio >= peor.b) {
                cola.add(peor)
                motivo = "la región de mayor error ya no se puede partir en x = ${peor.a} (¿una singularidad?)"
                break
            }
            val izq = Region(peor.a, medio, Gk15.evaluar(f, peor.a, medio))
            val der = Region(medio, peor.b, Gk15.evaluar(f, medio, peor.b))
            agregar(peor, -1.0)
            agregar(izq, 1.0)
            agregar(der, 1.0)
            cola.add(izq)
            cola.add(der)
            subdivisiones++
            tol = tolerancia(p, integral.total(), escala.total())
            filas.add(doubleArrayOf(subdivisiones.toDouble(), integral.total(), error.total(), (ctx.evaluaciones - evaluacionesIniciales).toDouble()))
        }
        // totales finales sin la deriva de restar y sumar: se recalculan de las regiones vivas
        val regiones = cola.toList().sortedBy { it.a }
        val v = AcumuladorNeumaier()
        val e = AcumuladorNeumaier()
        val s = AcumuladorNeumaier()
        for (g in regiones) { v.sumar(g.r.integral); e.sumar(g.r.error); s.sumar(g.r.absoluto) }
        val bordes = DoubleArray(regiones.size + 1) { if (it < regiones.size) regiones[it].a else b }
        val total = e.total()
        val limite = tolerancia(p, v.total(), s.total())
        val paso = maxOf(1, filas.size / 300) // la traza no pasa de unas 300 filas
        val traza = filas.filterIndexed { i, _ -> i % paso == 0 || i == filas.size - 1 }
        return Nucleo(v.total(), total, s.total(), bordes, subdivisiones, total <= limite && motivo == null, listOf("subdivisión", "integral", "error estimado", "evaluaciones"), traza, motivo)
    }
}
