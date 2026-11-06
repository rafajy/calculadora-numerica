package es.rafael.calcnumerica.core.quad

import es.rafael.calcnumerica.core.common.AcumuladorNeumaier
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.roots.FuncionContada
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import kotlin.math.abs

/**
 * **Simpson adaptativo** (SPEC §6; Lyness, «Notes on the adaptive Simpson quadrature routine», *J. ACM* 16(3), 1969). En cada región [a, b] se comparan
 * la regla de Simpson simple S y la suma de las de sus dos mitades S₁ + S₂: el error de S₁ + S₂ es ≈ |S₁ + S₂ − S|/15 (porque el error de Simpson baja
 * 16 veces al partir a la mitad), y se acepta con la corrección de Richardson `S₁ + S₂ + (S₁ + S₂ − S)/15` si ese error es ≤ tol·(longitud región / longitud total).
 * Si no, se parte (profundidad máxima [PROFUNDIDAD]).
 *
 * Como cualquier regla adaptativa de bisección, empieza con [Adaptativos.PANELES_INICIALES] × 2 paneles: con una sola región, un integrando que se anula en los 5
 * nodos de partida (por ejemplo una campana estrecha entre ellos) se daría por «exacto». Reutiliza las evaluaciones: cada partición cuesta 2 evaluaciones nuevas.
 */
object SimpsonAdaptativo {
    const val PROFUNDIDAD = 50
    private const val PANELES = 8

    fun integrar(f: FuncionEscalar, a: Double, b: Double, p: ParametrosIntegral, ctx: ContextoCalculo): Resultado<Integral> =
        Adaptativos.ejecutar(MetodoId.INTEG_SIMPSON_ADAPTATIVO, f, a, b, p, ctx, usadoGk = false) { c, x, y, pp, cc -> nucleo(c, x, y, pp, cc) }

    private class Region(val a: Double, val b: Double, val fa: Double, val fm: Double, val fb: Double, val s: Double, val profundidad: Int)

    private fun simpson(a: Double, b: Double, fa: Double, fm: Double, fb: Double) = (b - a) / 6.0 * (fa + 4.0 * fm + fb)

    internal fun nucleo(f: FuncionContada, a: Double, b: Double, p: ParametrosIntegral, ctx: ContextoCalculo): Nucleo {
        val longitud = b - a
        // paneles iniciales con sus tres valores
        val iniciales = ArrayList<Region>()
        val valoresX = DoubleArray(PANELES + 1) { nodo(a, b, it, PANELES) }
        val fx = DoubleArray(PANELES + 1) { f.en(valoresX[it]) }
        var i0 = 0.0
        var s0 = 0.0
        for (k in 0 until PANELES) {
            val x = valoresX[k]
            val y = valoresX[k + 1]
            val m = 0.5 * (x + y)
            val fm = f.en(m)
            val s = simpson(x, y, fx[k], fm, fx[k + 1])
            iniciales.add(Region(x, y, fx[k], fm, fx[k + 1], s, 0))
            i0 += s
            s0 += (y - x) / 6.0 * (abs(fx[k]) + 4.0 * abs(fm) + abs(fx[k + 1]))
        }
        val tol = tolerancia(p, i0, s0)
        val pila = ArrayDeque<Region>()
        for (r in iniciales.reversed()) pila.addLast(r)
        val valor = AcumuladorNeumaier()
        val error = AcumuladorNeumaier()
        val escala = AcumuladorNeumaier()
        val aceptadas = ArrayList<Triple<Double, Double, DoubleArray>>()
        var subdivisiones = 0
        var cumplida = true
        var motivo: String? = null
        while (pila.isNotEmpty()) {
            ctx.punto()
            val r = pila.removeLast()
            val m = 0.5 * (r.a + r.b)
            val fd = f.en(0.5 * (r.a + m))
            val fe = f.en(0.5 * (m + r.b))
            val s1 = simpson(r.a, m, r.fa, fd, r.fm)
            val s2 = simpson(m, r.b, r.fm, fe, r.fb)
            val dif = s1 + s2 - r.s
            val errorRegion = abs(dif) / 15.0
            val cuota = tol * (r.b - r.a) / longitud
            val sinSitio = 0.5 * (r.a + m) <= r.a || 0.5 * (m + r.b) >= r.b
            val escalaRegion = (r.b - r.a) / 12.0 * (abs(r.fa) + 4.0 * abs(fd) + 2.0 * abs(r.fm) + 4.0 * abs(fe) + abs(r.fb))
            val enElRuido = errorRegion <= 8.0 * EPS * escalaRegion // la diferencia S₁ + S₂ − S ya es redondeo: no se puede mejorar
            if (errorRegion <= cuota || enElRuido || r.profundidad >= PROFUNDIDAD || sinSitio || subdivisiones >= p.maxSubdivisiones) {
                if (errorRegion > cuota && !enElRuido) {
                    cumplida = false
                    motivo = if (sinSitio) "un subintervalo ya no se puede partir en x = ${r.a} (¿una singularidad?)" else null
                }
                valor.sumar(s1 + s2 + dif / 15.0)
                error.sumar(errorRegion)
                escala.sumar(escalaRegion)
                aceptadas.add(Triple(r.a, r.b, doubleArrayOf(r.a, r.b, s1 + s2 + dif / 15.0, errorRegion)))
                continue
            }
            subdivisiones++
            pila.addLast(Region(m, r.b, r.fm, fe, r.fb, s2, r.profundidad + 1))
            pila.addLast(Region(r.a, m, r.fa, fd, r.fm, s1, r.profundidad + 1))
        }
        aceptadas.sortBy { it.first }
        val bordes = DoubleArray(aceptadas.size + 1) { if (it < aceptadas.size) aceptadas[it].first else b }
        return Nucleo(valor.total(), error.total(), escala.total(), bordes, subdivisiones, cumplida, listOf("a", "b", "integral", "error"), aceptadas.map { it.third }, motivo)
    }
}
