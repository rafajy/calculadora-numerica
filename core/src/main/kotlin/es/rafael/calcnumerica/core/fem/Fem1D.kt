package es.rafael.calcnumerica.core.fem

import es.rafael.calcnumerica.core.formato.formatearRaiz
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.linalg.Thomas
import es.rafael.calcnumerica.core.mesh.Cuadratura
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/** La condición en un extremo: Dirichlet u = valor, o Neumann u′ = valor (derivada respecto a x, el convenio de la fase 11). */
sealed interface CondicionFem1D {
    class Dirichlet(val valor: Double) : CondicionFem1D
    class Neumann(val valor: Double) : CondicionFem1D
}

/** La solución nodal en la malla uniforme [x]; con el error estimado por la malla de la mitad de elementos. */
class SolucionFem1D internal constructor(x: DoubleArray, u: DoubleArray) : ConSalidas {
    private val xs = x.copyOf()
    private val us = u.copyOf()
    val x: DoubleArray get() = xs
    val u: DoubleArray get() = us
    override fun salidas(): List<Salida> = listOf(
        Salida("u", Valor.Vector(us)),
        Salida("tabla", Valor.Tabla(listOf("x", "u"), xs.indices.map { doubleArrayOf(xs[it], us[it]) })),
        Salida("u(x)", Valor.FuncionTabulada(xs, us)),
    )
}

/**
 * **Elementos finitos lineales en 1D** (fase 23H; Becker, Carey y Oden, *Finite Elements: An Introduction*, 1981) para −(k u′)′ + c·u = f en
 * [a, b] con [n] elementos iguales: rigidez ∫ k φᵢ′φⱼ′, masa ∫ c φᵢφⱼ y carga ∫ f φᵢ con Gauss-Legendre de 5 puntos por elemento; Neumann
 * entra como el término de frontera [k u′ v]ₐᵇ; el sistema tridiagonal SPD con Thomas (6A). Con k constante y c = 0 los valores NODALES son exactos
 * (la función de Green de −u″ es lineal a trozos); en general, orden 2 en L².
 */
object Fem1D {
    const val MAX_ELEMENTOS = 2_000_000

    fun resolver(
        a: Double, b: Double, n: Int, k: (Double) -> Double, c: (Double) -> Double, f: (Double) -> Double,
        izquierda: CondicionFem1D, derecha: CondicionFem1D, ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados),
    ): Resultado<SolucionFem1D> {
        if (!(a.isFinite() && b.isFinite() && a < b)) return Resultado.fallo(ErrorNumerico.ParametroInvalido("intervalo", "hace falta a < b, los dos finitos"))
        if (n < 1 || n > MAX_ELEMENTOS) return Resultado.fallo(ErrorNumerico.ParametroInvalido("elementos", "debe haber entre 1 y $MAX_ELEMENTOS"))
        ctx.reservarCeldas(8L * (n + 1))
        val h = (b - a) / n
        val x = DoubleArray(n + 1) { if (it == n) b else a + it * h }
        val diag = DoubleArray(n + 1); val sub = DoubleArray(n); val rhs = DoubleArray(n + 1)
        val gl = Cuadratura.segmento(5)
        var cNula = true
        for (e in 0 until n) {
            if (e % 4096 == 0) ctx.punto()
            val x0 = x[e]; val x1 = x[e + 1]; val le = x1 - x0
            var k00 = 0.0; var m00 = 0.0; var m01 = 0.0; var m11 = 0.0; var f0 = 0.0; var f1 = 0.0
            for (q in gl.nodos.indices) {
                val s = gl.nodos[q]
                val xq = x0 + s * le
                val w = gl.pesos[q] * le
                val kv = k(xq); val cv = c(xq); val fv = f(xq)
                if (!kv.isFinite() || !cv.isFinite() || !fv.isFinite()) return Resultado.fallo(ErrorNumerico.FuncionNoDefinida(xq, "una función del problema no está definida en x = $xq"))
                if (!(kv > 0)) return Resultado.fallo(ErrorNumerico.ParametroInvalido("k", "debe ser positiva en todo [a, b] y k($xq) = $kv"))
                if (cv < 0) return Resultado.fallo(ErrorNumerico.ParametroInvalido("c", "debe ser ≥ 0 en todo [a, b] y c($xq) = $cv"))
                if (cv != 0.0) cNula = false
                val p0 = 1 - s; val p1 = s
                k00 += w * kv / (le * le)
                m00 += w * cv * p0 * p0; m01 += w * cv * p0 * p1; m11 += w * cv * p1 * p1
                f0 += w * fv * p0; f1 += w * fv * p1
            }
            diag[e] += k00 + m00; diag[e + 1] += k00 + m11; sub[e] += -k00 + m01
            rhs[e] += f0; rhs[e + 1] += f1
        }
        // Neumann: + k(b)·u′(b)·v(b) y − k(a)·u′(a)·v(a)
        if (izquierda is CondicionFem1D.Neumann) rhs[0] -= k(a) * izquierda.valor
        if (derecha is CondicionFem1D.Neumann) rhs[n] += k(b) * derecha.valor
        val avisos = ArrayList<Aviso>()
        val neumannPuro = izquierda is CondicionFem1D.Neumann && derecha is CondicionFem1D.Neumann && cNula
        if (neumannPuro) {
            val suma = rhs.sum()
            if (abs(suma) > 1e-8 * max(rhs.sumOf { abs(it) }, 1e-300)) return Resultado.fallo(ErrorNumerico.ProblemaIncompatible("con Neumann en los dos extremos y c = 0 hace falta ∫f + k(b)u′(b) − k(a)u′(a) = 0 (compatibilidad) y vale ${"%.4g".formatearRaiz(suma)}"))
            avisos.add(Aviso(CodigoAviso.GENERAL, "con Neumann en los dos extremos la solución está definida salvo una constante: se da la de media nula"))
        }
        // Dirichlet por eliminación (también el nodo que se fija en Neumann puro)
        val fijoIzq = (izquierda as? CondicionFem1D.Dirichlet)?.valor ?: if (neumannPuro) 0.0 else null
        val fijoDer = (derecha as? CondicionFem1D.Dirichlet)?.valor
        val u = DoubleArray(n + 1)
        val desde = if (fijoIzq != null) 1 else 0
        val hasta = if (fijoDer != null) n - 1 else n
        fijoIzq?.let { u[0] = it; if (n >= 1) rhs[1] -= sub[0] * it }
        fijoDer?.let { u[n] = it; if (n >= 1) rhs[n - 1] -= sub[n - 1] * it }
        val m = hasta - desde + 1
        if (m > 0) {
            val inf = DoubleArray(max(0, m - 1)) { sub[desde + it] }
            val r = Thomas.resolver(inf, DoubleArray(m) { diag[desde + it] }, inf.copyOf(), DoubleArray(m) { rhs[desde + it] }, ctx)
            val sol = when (r) {
                is Resultado.Exito -> r.valor
                is Resultado.Fallo -> return Resultado.fallo(r.error)
            }
            for (i in 0 until m) u[desde + i] = sol.x[i]
        }
        if (neumannPuro) {
            // media nula (trapecio)
            var s = 0.0
            for (e in 0 until n) s += 0.5 * (u[e] + u[e + 1]) * (x[e + 1] - x[e])
            val media = s / (b - a)
            for (i in u.indices) u[i] -= media
        }
        return Resultado.exito(
            SolucionFem1D(x, u), CriterioParada.MetodoDirecto, MetodoId.FEM_POISSON_1D, avisos = avisos,
        )
    }

    /** ‖u − u_h‖ en L² con Gauss-Legendre de 5 puntos por elemento. */
    fun errorL2(s: SolucionFem1D, u: (Double) -> Double): Double {
        val gl = Cuadratura.segmento(5)
        var e2 = 0.0
        for (e in 0 until s.x.size - 1) {
            val x0 = s.x[e]; val le = s.x[e + 1] - x0
            for (q in gl.nodos.indices) {
                val t = gl.nodos[q]
                val d = u(x0 + t * le) - ((1 - t) * s.u[e] + t * s.u[e + 1])
                e2 += gl.pesos[q] * le * d * d
            }
        }
        return sqrt(e2)
    }
}
