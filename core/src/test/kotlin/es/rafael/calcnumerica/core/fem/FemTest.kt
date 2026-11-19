package es.rafael.calcnumerica.core.fem

import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.mesh.Malla
import es.rafael.calcnumerica.core.mesh.Mallador
import es.rafael.calcnumerica.core.mesh.OpcionesMalla
import es.rafael.calcnumerica.core.mesh.Poligono
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Fase 23H (M18): elementos finitos lineales en 1D y 2D. Validación del fichero: solución fabricada de Poisson y estudio de orden en mallas
 * regulares (L² de orden 2, H¹ de orden 1). Más: coeficientes variables, valores nodales exactos en 1D, Neumann compatible e incompatible, un
 * anillo frente a la solución radial, el modal del cuadrado (π²(m² + n²)) y la eficacia del estimador de residuo.
 */
class FemTest {
    private val cuadrado = Poligono(doubleArrayOf(0.0, 1.0, 1.0, 0.0), doubleArrayOf(0.0, 0.0, 1.0, 1.0))
    private fun malla(p: Poligono, area: Double, agujeros: List<Poligono> = emptyList()): Malla = (Mallador.generar(p, agujeros, OpcionesMalla(areaMaxima = area)) as Resultado.Exito).valor
    private fun exito(r: Resultado<SolucionFem2D>) = assertIs<Resultado.Exito<SolucionFem2D>>(r, r.toString())
    private val dirichletCero: (es.rafael.calcnumerica.core.mesh.Frontera) -> CondicionFem = { CondicionFem.Dirichlet { _, _ -> 0.0 } }

    @Test
    fun `solucion fabricada de Poisson - orden 2 en L2, orden 1 en H1 y el estimador sigue al error`() {
        val u = { x: Double, y: Double -> sin(PI * x) * sin(PI * y) }
        val f = { x: Double, y: Double -> 2 * PI * PI * sin(PI * x) * sin(PI * y) }
        var m = malla(cuadrado, 0.02)
        val l2 = ArrayList<Double>(); val h1 = ArrayList<Double>(); val eta = ArrayList<Double>(); val h = ArrayList<Double>()
        repeat(4) {
            val r = exito(Fem2D.resolver(ProblemaFem2D(m, { _, _ -> 1.0 }, { _, _ -> 0.0 }, f, dirichletCero)))
            assertEquals(MetodoId.FEM_POISSON_2D, r.metodo)
            val e = Fem2D.errores(r.valor, u)
            l2.add(e.l2); h1.add(e.h1); eta.add(r.valor.estimadorGlobal); h.add(m.tamano())
            m = m.refinarUniforme()
        }
        for (i in 1 until 4) {
            val pl2 = ln(l2[i - 1] / l2[i]) / ln(h[i - 1] / h[i])
            val ph1 = ln(h1[i - 1] / h1[i]) / ln(h[i - 1] / h[i])
            assertEquals(2.0, pl2, 0.25, "orden L² en el refinamiento $i: $l2")
            assertEquals(1.0, ph1, 0.15, "orden H¹ en el refinamiento $i: $h1")
        }
        // índice de eficacia η/|u − u_h|₁ acotado y casi constante al refinar
        val eficacia = eta.indices.map { eta[it] / h1[it] }
        assertTrue(eficacia.all { it in 0.5..30.0 }, "eficacia $eficacia")
        assertTrue(eficacia.max() / eficacia.min() < 2.0, "eficacia $eficacia")
    }

    @Test
    fun `coeficientes variables k igual a 1 mas x y c igual a 1 con Dirichlet no homogeneo`() {
        // u = x² + y²: −∇·((1 + x)∇u) + u = −(6x + 4) + x² + y²
        val u = { x: Double, y: Double -> x * x + y * y }
        val f = { x: Double, y: Double -> -(6 * x + 4) + x * x + y * y }
        var m = malla(cuadrado, 0.02)
        val l2 = ArrayList<Double>(); val h = ArrayList<Double>()
        repeat(3) {
            val r = exito(Fem2D.resolver(ProblemaFem2D(m, { x, _ -> 1 + x }, { _, _ -> 1.0 }, f, { CondicionFem.Dirichlet(u) })))
            l2.add(Fem2D.errores(r.valor, u).l2); h.add(m.tamano())
            // los nodos de Dirichlet tienen el valor exacto
            for (fr in m.fronteras) assertEquals(u(m.x[fr.a], m.y[fr.a]), r.valor.u[fr.a], 1e-14)
            m = m.refinarUniforme()
        }
        for (i in 1 until 3) assertEquals(2.0, ln(l2[i - 1] / l2[i]) / ln(h[i - 1] / h[i]), 0.25, "$l2")
    }

    @Test
    fun `Neumann compatible e incompatible`() {
        // u = x² − y² es armónica: con el flujo exacto k∂u/∂n en los cuatro lados la solución es u salvo una constante
        val u = { x: Double, y: Double -> x * x - y * y }
        val m = malla(cuadrado, 0.005)
        val flujo: (es.rafael.calcnumerica.core.mesh.Frontera) -> CondicionFem = { fr ->
            when (fr.lado) {
                0 -> CondicionFem.Neumann { _, y -> 2 * y }   // y = 0, n = (0, −1): −u_y = 2y = 0
                1 -> CondicionFem.Neumann { x, _ -> 2 * x }   // x = 1, n = (1, 0): u_x = 2x
                2 -> CondicionFem.Neumann { _, y -> -2 * y }  // y = 1, n = (0, 1): u_y = −2y
                else -> CondicionFem.Neumann { x, _ -> -2 * x } // x = 0, n = (−1, 0): −u_x = −2x = 0
            }
        }
        val r = exito(Fem2D.resolver(ProblemaFem2D(m, { _, _ -> 1.0 }, { _, _ -> 0.0 }, { _, _ -> 0.0 }, flujo)))
        assertTrue(r.avisos.any { "constante" in it.mensaje }, r.avisos.toString())
        // se compara quitando la media de los dos
        val mediaH = r.valor.u.average()
        val mediaU = (0 until m.numNodos).map { u(m.x[it], m.y[it]) }.average()
        var peor = 0.0
        for (i in 0 until m.numNodos) peor = max(peor, abs((r.valor.u[i] - mediaH) - (u(m.x[i], m.y[i]) - mediaU)))
        assertTrue(peor < 2e-3, "error nodal $peor")
        // f = 1 con flujo nulo: ∫f + ∮h ≠ 0, incompatible
        val inc = Fem2D.resolver(ProblemaFem2D(m, { _, _ -> 1.0 }, { _, _ -> 0.0 }, { _, _ -> 1.0 }, { CondicionFem.Neumann { _, _ -> 0.0 } }))
        assertIs<ErrorNumerico.ProblemaIncompatible>((inc as Resultado.Fallo).error)
    }

    @Test
    fun `anillo frente a la solucion radial logaritmica`() {
        // −Δu = 0 en 1 < r < 2 con u(1) = 0 y u(2) = 1: u = ln r / ln 2 (los círculos, polígonos de 96 lados)
        val n = 96
        val ext = Poligono(DoubleArray(n) { 2 * cos(2 * PI * it / n) }, DoubleArray(n) { 2 * sin(2 * PI * it / n) })
        val int = Poligono(DoubleArray(n) { cos(2 * PI * it / n) }, DoubleArray(n) { sin(2 * PI * it / n) })
        val m = malla(ext, 0.004, listOf(int))
        val r = exito(Fem2D.resolver(ProblemaFem2D(m, { _, _ -> 1.0 }, { _, _ -> 0.0 }, { _, _ -> 0.0 }, { fr -> CondicionFem.Dirichlet { _, _ -> if (fr.contorno == 0) 1.0 else 0.0 } })))
        var peor = 0.0
        for (i in 0 until m.numNodos) peor = max(peor, abs(r.valor.u[i] - ln(sqrt(m.x[i] * m.x[i] + m.y[i] * m.y[i])) / ln(2.0)))
        assertTrue(peor < 5e-3, "error nodal $peor")
    }

    @Test
    fun `una dimension - valores nodales exactos para menos u segunda igual a f y orden 2 en L2`() {
        // u = x³ − x en [0, 1]: −u″ = −6x; Dirichlet u(0) = 0 y Neumann u′(1) = 2
        val u = { x: Double -> x * x * x - x }
        val r1 = Fem1D.resolver(0.0, 1.0, 10, { 1.0 }, { 0.0 }, { x -> -6 * x }, CondicionFem1D.Dirichlet(0.0), CondicionFem1D.Neumann(2.0))
        val s = assertIs<Resultado.Exito<SolucionFem1D>>(r1, r1.toString()).valor
        assertEquals(MetodoId.FEM_POISSON_1D, r1.metodo)
        for (i in s.x.indices) assertEquals(u(s.x[i]), s.u[i], 1e-13, "nodo ${s.x[i]}")
        // con k y c variables (u = sin x, k = 1 + x², c = x): f = −(k u′)′ + c u = −(2x cos x − (1 + x²) sin x) + x sin x
        val us = { x: Double -> sin(x) }
        val fs = { x: Double -> -(2 * x * cos(x) - (1 + x * x) * sin(x)) + x * sin(x) }
        val errores = listOf(10, 20, 40, 80).map { n ->
            val r = (Fem1D.resolver(0.0, 2.0, n, { x -> 1 + x * x }, { x -> x }, fs, CondicionFem1D.Dirichlet(0.0), CondicionFem1D.Dirichlet(sin(2.0))) as Resultado.Exito).valor
            Fem1D.errorL2(r, us)
        }
        for (i in 1 until errores.size) assertEquals(2.0, ln(errores[i - 1] / errores[i]) / ln(2.0), 0.1, "$errores")
    }

    @Test
    fun `modal del cuadrado - pi cuadrado por m cuadrado mas n cuadrado con orden 2`() {
        val exactos = listOf(2.0, 5.0, 5.0, 8.0).map { it * PI * PI }
        var m = malla(cuadrado, 0.002)
        val errores = ArrayList<Double>(); val h = ArrayList<Double>()
        repeat(3) {
            val r = Fem2D.modal(m, { _, _ -> 1.0 }, { CondicionFem.Dirichlet { _, _ -> 0.0 } }, 4)
            val modos = assertIs<Resultado.Exito<ModosFem>>(r, r.toString()).valor
            assertEquals(MetodoId.FEM_MODAL, r.metodo)
            // P1 con masa consistente sobrestima (con h ≈ 0,15 el cuarto modo iría un 14 % alto); con h ≈ 0,07, menos del 5 %, y baja con orden 2
            for (j in 0 until 4) assertTrue(abs(modos.valores[j] - exactos[j]) < 0.05 * exactos[j], "λ${j + 1} = ${modos.valores[j]}")
            // el valor doble 5π² sale como dos valores casi iguales (la malla no estructurada rompe un poco la simetría)
            assertTrue(abs(modos.valores[1] - modos.valores[2]) < 0.05 * exactos[1], "λ2 = ${modos.valores[1]}, λ3 = ${modos.valores[2]}")
            errores.add(abs(modos.valores[0] - exactos[0])); h.add(m.tamano())
            m = m.refinarUniforme()
        }
        for (i in 1 until 3) assertEquals(2.0, ln(errores[i - 1] / errores[i]) / ln(h[i - 1] / h[i]), 0.25, "$errores")
    }

    @Test
    fun `errores tipados`() {
        val m = malla(cuadrado, 0.05)
        fun error(r: Resultado<SolucionFem2D>) = (r as Resultado.Fallo).error
        assertIs<ErrorNumerico.ParametroInvalido>(error(Fem2D.resolver(ProblemaFem2D(m, { x, _ -> x - 0.5 }, { _, _ -> 0.0 }, { _, _ -> 1.0 }, dirichletCero))), "k no positiva")
        assertIs<ErrorNumerico.FuncionNoDefinida>(error(Fem2D.resolver(ProblemaFem2D(m, { _, _ -> 1.0 }, { _, _ -> 0.0 }, { x, _ -> if (x > 0.5) Double.NaN else 1.0 }, dirichletCero))))
        assertIs<ErrorNumerico.ParametroInvalido>((Fem1D.resolver(0.0, 1.0, 0, { 1.0 }, { 0.0 }, { 0.0 }, CondicionFem1D.Dirichlet(0.0), CondicionFem1D.Dirichlet(0.0)) as Resultado.Fallo).error)
    }

    @Test
    fun `el estudio de convergencia da las filas y los ordenes observados`() {
        val u = { x: Double, y: Double -> sin(PI * x) * sin(PI * y) }
        val f = { x: Double, y: Double -> 2 * PI * PI * sin(PI * x) * sin(PI * y) }
        val r = Fem2D.estudio(ProblemaFem2D(malla(cuadrado, 0.02), { _, _ -> 1.0 }, { _, _ -> 0.0 }, f, dirichletCero), 3, u)
        val e = assertIs<Resultado.Exito<EstudioFem2D>>(r, r.toString()).valor
        assertEquals(4, e.filas.size)
        assertEquals(2.0, e.orden(3) { it.errores?.l2 }!!, 0.25)
        assertEquals(1.0, e.orden(3) { it.errores?.h1 }!!, 0.15)
        assertEquals(1.0, e.orden(3) { it.eta }!!, 0.2)
        assertEquals(e.filas.last().nodos, e.solucion.u.size)
    }
}
