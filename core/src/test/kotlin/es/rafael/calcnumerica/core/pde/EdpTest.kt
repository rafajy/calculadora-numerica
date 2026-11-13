package es.rafael.calcnumerica.core.pde

import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Resultado
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sin
import kotlin.math.sinh
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** Ecuaciones en derivadas parciales (fase 17G): calor (método θ), onda (salto de rana) y Poisson/Laplace 2D. */
class EdpTest {
    private val cero = Frontera.Dirichlet { 0.0 }

    private fun calor(nx: Int, nt: Int, esquema: EsquemaCalor, t: Double = 0.1, escala: Double = 1.0) =
        assertIs<Resultado.Exito<SolucionEvolucion>>(
            Calor.resolver(ProblemaCalor(1.0, 0.0, 1.0, t, { x -> escala * sin(PI * x) }, cero, cero), nx, nt, esquema),
        )

    private fun errorFinal(s: SolucionEvolucion, exacta: (Double, Double) -> Double): Double =
        s.x.indices.maxOf { abs(s.final[it] - exacta(s.x[it], s.tFinal)) }

    @Test
    fun `calor sin(pi x) e^(-pi^2 t) con los tres esquemas y orden 2`() {
        val exacta = { x: Double, t: Double -> sin(PI * x) * exp(-PI * PI * t) }
        // Crank-Nicolson: orden 2 en x y en t (con nt ∝ nx)
        val e1 = errorFinal(calor(20, 20, EsquemaCalor.CRANK_NICOLSON).valor, exacta)
        val e2 = errorFinal(calor(40, 40, EsquemaCalor.CRANK_NICOLSON).valor, exacta)
        assertTrue(e1 < 2e-3, "CN 20: $e1")
        val orden = ln(e1 / e2) / ln(2.0)
        assertEquals(2.0, orden, 0.15, "orden observado de Crank-Nicolson")
        // explícito con r = 0,4 (estable): orden 2 en x con r fijo
        val ex1 = errorFinal(calor(20, 100, EsquemaCalor.EXPLICITO).valor, exacta)
        val ex2 = errorFinal(calor(40, 400, EsquemaCalor.EXPLICITO).valor, exacta)
        assertEquals(2.0, ln(ex1 / ex2) / ln(2.0), 0.15, "orden del explícito con r fijo")
        // implícito: orden 1 en t (con nt ∝ nx² también 2 en x)
        val im = calor(40, 400, EsquemaCalor.IMPLICITO)
        assertTrue(errorFinal(im.valor, exacta) < 2e-3)
        // el error estimado (otra malla) acota el real dentro de un factor razonable
        val r = calor(40, 40, EsquemaCalor.CRANK_NICOLSON)
        val est = r.errorEstimado!!.absoluto!!
        assertTrue(est >= 0.5 * e2 && est <= 10 * e2, "estimado $est, real $e2")
        // escala
        for (s in listOf(1e-8, 1e8)) {
            val es = errorFinal(calor(20, 20, EsquemaCalor.CRANK_NICOLSON, escala = s).valor) { x, t -> s * exacta(x, t) }
            assertEquals(e1 * s, es, 1e-6 * e1 * s)
        }
    }

    @Test
    fun `el explicito avisa con r mayor que un medio y falla si explota`() {
        // r = α·dt/dx² = 0,1/10 · 400 = 4 → explota en 10 pasos con dato no suave
        val p = ProblemaCalor(1.0, 0.0, 1.0, 0.1, { x -> if (x < 0.5) x else 1 - x }, cero, cero)
        val r = Calor.resolver(p, 20, 10, EsquemaCalor.EXPLICITO)
        when (r) {
            is Resultado.Exito -> assertTrue(r.avisos.any { "estab" in it.mensaje }, "${r.avisos}")
            is Resultado.Fallo -> assertTrue("estab" in r.error.mensaje || "r =" in r.error.mensaje, r.error.mensaje)
        }
        val mucho = Calor.resolver(ProblemaCalor(1.0, 0.0, 1.0, 1.0, { x -> if (x < 0.5) x else 1 - x }, cero, cero), 50, 100, EsquemaCalor.EXPLICITO)
        assertIs<Resultado.Fallo>(mucho, "r = 25 durante 100 pasos explota")
        // los implícitos no tienen esa limitación
        assertIs<Resultado.Exito<SolucionEvolucion>>(Calor.resolver(p, 20, 10, EsquemaCalor.IMPLICITO))
    }

    @Test
    fun `calor con neumann y con fuente`() {
        // u_x = 0 en los dos extremos: cos(πx)·e^(−π²t)
        val p = ProblemaCalor(1.0, 0.0, 1.0, 0.1, { x -> cos(PI * x) }, Frontera.Neumann { 0.0 }, Frontera.Neumann { 0.0 })
        val e = { n: Int -> errorFinal((Calor.resolver(p, n, n, EsquemaCalor.CRANK_NICOLSON) as Resultado.Exito).valor) { x, t -> cos(PI * x) * exp(-PI * PI * t) } }
        val e1 = e(20)
        val e2 = e(40)
        assertEquals(2.0, ln(e1 / e2) / ln(2.0), 0.2, "orden con Neumann (puntos fantasma)")
        // solución fabricada u = x²·t + 1 con u_t = u_xx + f: f = x² − 2t; Dirichlet a la izquierda (u = 1) y Neumann a la derecha (u_x = 2t)
        val q = ProblemaCalor(
            1.0, 0.0, 1.0, 0.5, { 1.0 }, Frontera.Dirichlet { 1.0 }, Frontera.Neumann { t -> 2 * t }, fuente = { x, t -> x * x - 2 * t },
        )
        val s = (Calor.resolver(q, 20, 50, EsquemaCalor.CRANK_NICOLSON) as Resultado.Exito).valor
        // lineal en t y cuadrática en x: CN y las diferencias centradas son exactos
        assertTrue(errorFinal(s) { x, t -> x * x * t + 1 } < 1e-12, "${errorFinal(s) { x, t -> x * x * t + 1 }}")
    }

    @Test
    fun `onda sin(pi x) cos(pi t) con salto de rana, orden 2 y courant`() {
        val exacta = { x: Double, t: Double -> sin(PI * x) * cos(PI * t) }
        // en t = ½ (cos(πt) cruza el 0, el error de fase se ve a primer orden; en t = 1, un extremo, solo entra al cuadrado y el orden observado es 4)
        val p = ProblemaOnda(1.0, 0.0, 1.0, 0.5, { x -> sin(PI * x) }, { 0.0 }, cero, cero)
        val s1 = assertIs<Resultado.Exito<SolucionEvolucion>>(Onda.resolver(p, 20, 20)).valor // C = 0,5
        val s2 = (Onda.resolver(p, 40, 40) as Resultado.Exito).valor
        val e1 = errorFinal(s1, exacta)
        val e2 = errorFinal(s2, exacta)
        assertTrue(e1 < 5e-3, "$e1")
        assertEquals(2.0, ln(e1 / e2) / ln(2.0), 0.2)
        // velocidad inicial: u = sin(πx)·sin(πt)/π
        val v = ProblemaOnda(1.0, 0.0, 1.0, 0.5, { 0.0 }, { x -> sin(PI * x) }, cero, cero)
        assertTrue(errorFinal((Onda.resolver(v, 40, 80) as Resultado.Exito).valor) { x, t -> sin(PI * x) * sin(PI * t) / PI } < 1e-3)
        // C > 1: aviso de Courant y, si explota, fallo que lo dice
        val r = Onda.resolver(ProblemaOnda(1.0, 0.0, 1.0, 2.0, { x -> sin(PI * x) }, { 0.0 }, cero, cero), 50, 83)
        val f = assertIs<Resultado.Fallo>(r)
        assertTrue("Courant" in f.error.mensaje, f.error.mensaje)
        // Neumann en los dos extremos: cos(πx)·cos(πt)
        val n = ProblemaOnda(1.0, 0.0, 1.0, 1.0, { x -> cos(PI * x) }, { 0.0 }, Frontera.Neumann { 0.0 }, Frontera.Neumann { 0.0 })
        assertTrue(errorFinal((Onda.resolver(n, 40, 80) as Resultado.Exito).valor) { x, t -> cos(PI * x) * cos(PI * t) } < 2e-3)
    }

    private fun errorPoisson(s: SolucionPoisson, exacta: (Double, Double) -> Double): Double {
        var m = 0.0
        for (j in s.y.indices) for (i in s.x.indices) m = maxOf(m, abs(s.u[j][i] - exacta(s.x[i], s.y[j])))
        return m
    }

    @Test
    fun `laplace con la solucion con senh y poisson fabricada, orden 2`() {
        // u(x, 1) = sin(πx), el resto 0: u = sin(πx)·sinh(πy)/sinh(π)
        val exacta = { x: Double, y: Double -> sin(PI * x) * sinh(PI * y) / sinh(PI) }
        val p = ProblemaPoisson(0.0, 1.0, 0.0, 1.0, { _, _ -> 0.0 }, cero, cero, cero, Frontera.Dirichlet { x -> sin(PI * x) })
        val e1 = errorPoisson(assertIs<Resultado.Exito<SolucionPoisson>>(Poisson.resolver(p, 16, 16)).valor, exacta)
        val r2 = assertIs<Resultado.Exito<SolucionPoisson>>(Poisson.resolver(p, 32, 32))
        val e2 = errorPoisson(r2.valor, exacta)
        assertTrue(e1 < 5e-3, "$e1")
        assertEquals(2.0, ln(e1 / e2) / ln(2.0), 0.15)
        assertTrue(r2.comprobacion!!.superada)
        // Poisson: Δu = −2π²·sin(πx)·sin(πy) con u = 0 en el borde
        val q = ProblemaPoisson(0.0, 1.0, 0.0, 1.0, { x, y -> -2 * PI * PI * sin(PI * x) * sin(PI * y) }, cero, cero, cero, cero)
        val eq = errorPoisson((Poisson.resolver(q, 32, 24) as Resultado.Exito).valor) { x, y -> sin(PI * x) * sin(PI * y) }
        assertTrue(eq < 3e-3, "$eq")
        // escala del dato
        for (s in listOf(1e-8, 1e8)) {
            val ps = ProblemaPoisson(0.0, 1.0, 0.0, 1.0, { _, _ -> 0.0 }, cero, cero, cero, Frontera.Dirichlet { x -> s * sin(PI * x) })
            val es = errorPoisson((Poisson.resolver(ps, 16, 16) as Resultado.Exito).valor) { x, y -> s * exacta(x, y) }
            assertEquals(e1 * s, es, 1e-4 * e1 * s)
        }
    }

    @Test
    fun `poisson con neumann exacto en una cuadratica y todo neumann sin unicidad`() {
        // u = x² + y²: Δu = 4; u_x = 0 en x = 0 y u_x = 2 en x = 1 (Neumann), Dirichlet abajo y arriba
        val p = ProblemaPoisson(
            0.0, 1.0, 0.0, 1.0, { _, _ -> 4.0 }, Frontera.Neumann { 0.0 }, Frontera.Neumann { 2.0 }, Frontera.Dirichlet { x -> x * x }, Frontera.Dirichlet { x -> x * x + 1 },
        )
        val s = (Poisson.resolver(p, 10, 12) as Resultado.Exito).valor
        assertTrue(errorPoisson(s) { x, y -> x * x + y * y } < 1e-9)
        // Neumann en los cuatro lados: compatible → sin unicidad; incompatible → incompatible
        val n = Frontera.Neumann { 0.0 }
        val sinUnicidad = assertIs<Resultado.Fallo>(Poisson.resolver(ProblemaPoisson(0.0, 1.0, 0.0, 1.0, { _, _ -> 0.0 }, n, n, n, n), 10, 10))
        assertIs<ErrorNumerico.SinUnicidad>(sinUnicidad.error)
        val incompatible = assertIs<Resultado.Fallo>(Poisson.resolver(ProblemaPoisson(0.0, 1.0, 0.0, 1.0, { _, _ -> 1.0 }, n, n, n, n), 10, 10))
        assertIs<ErrorNumerico.ProblemaIncompatible>(incompatible.error)
    }

    @Test
    fun `errores de entrada`() {
        val p = ProblemaCalor(1.0, 0.0, 1.0, 0.1, { x -> sin(PI * x) }, cero, cero)
        assertIs<Resultado.Fallo>(Calor.resolver(p, 1, 10, EsquemaCalor.IMPLICITO))
        assertIs<Resultado.Fallo>(Calor.resolver(p.copy(alfa = -1.0), 10, 10, EsquemaCalor.IMPLICITO))
        assertIs<Resultado.Fallo>(Calor.resolver(p.copy(b = 0.0), 10, 10, EsquemaCalor.IMPLICITO))
        // una condición inicial no definida: error con el punto
        val nd = assertIs<Resultado.Fallo>(Calor.resolver(p.copy(inicial = { x -> if (x > 0.5) Double.NaN else x }), 10, 10, EsquemaCalor.IMPLICITO))
        assertIs<ErrorNumerico.FuncionNoDefinida>(nd.error)
        assertTrue(CodigoAviso.entries.isNotEmpty())
    }
}
