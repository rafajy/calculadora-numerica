package es.rafael.calcnumerica.core.pde

import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Resultado
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Fase 18C: condición de Robin c_u·u + c_d·∂u/∂x = g en las EDP (la derivada respecto a la variable del eje, como Neumann), con soluciones
 * fabricadas en el calor (los tres esquemas), la onda y Poisson.
 */
class EdpRobinTest {
    // u = e^(−t)·cos(x + ½) cumple u_t = u_xx (y u = cos(t)·cos(x + ½), u_tt = u_xx)
    private val fase = 0.5
    private fun ux(x: Double) = -sin(x + fase)
    private fun u(x: Double) = cos(x + fase)

    /** Robin en x0 con (cu, cd) para la solución que en el tiempo vale amplitud(t)·cos(x + ½). */
    private fun robin(cu: Double, cd: Double, x0: Double, amplitud: (Double) -> Double, escala: Double = 1.0) =
        Frontera.Robin(cu, cd) { t -> escala * amplitud(t) * (cu * u(x0) + cd * ux(x0)) }

    private fun errorFinal(s: SolucionEvolucion, exacta: (Double, Double) -> Double): Double = s.x.indices.maxOf { abs(s.final[it] - exacta(s.x[it], s.tFinal)) }

    private fun calor(nx: Int, nt: Int, esquema: EsquemaCalor, escala: Double = 1.0): Double {
        val amp = { t: Double -> exp(-t) }
        // izquierda disipativa (c_u/c_d < 0 en x = a) y derecha disipativa (c_u/c_d > 0 en x = b)
        val p = ProblemaCalor(1.0, 0.0, 1.0, 0.2, { x -> escala * u(x) }, robin(1.0, -1.0, 0.0, amp, escala), robin(2.0, 1.0, 1.0, amp, escala))
        val r = assertIs<Resultado.Exito<SolucionEvolucion>>(Calor.resolver(p, nx, nt, esquema), "$esquema $nx×$nt")
        return errorFinal(r.valor) { x, t -> escala * amp(t) * u(x) }
    }

    @Test
    fun `calor con robin en los dos extremos y orden 2 en los tres esquemas`() {
        val cn1 = calor(20, 20, EsquemaCalor.CRANK_NICOLSON)
        val cn2 = calor(40, 40, EsquemaCalor.CRANK_NICOLSON)
        assertTrue(cn1 < 1e-3, "CN: $cn1")
        assertEquals(2.0, ln(cn1 / cn2) / ln(2.0), 0.2, "orden de Crank-Nicolson con Robin")
        // explícito con r = 0,2 fijo (el término de Robin baja algo el límite, pero 0,2·(1 + h·2/2) ≤ ½ con h = 1/20)
        val ex1 = calor(20, 400, EsquemaCalor.EXPLICITO)
        val ex2 = calor(40, 1600, EsquemaCalor.EXPLICITO)
        assertEquals(2.0, ln(ex1 / ex2) / ln(2.0), 0.2, "orden del explícito con Robin")
        // implícito con nt ∝ nx²: orden 2 en x
        val im1 = calor(20, 400, EsquemaCalor.IMPLICITO)
        val im2 = calor(40, 1600, EsquemaCalor.IMPLICITO)
        assertEquals(2.0, ln(im1 / im2) / ln(2.0), 0.2, "orden del implícito con Robin")
        // escala de los datos: el error relativo no cambia
        for (s in listOf(1e-8, 1e8)) assertEquals(cn1 * s, calor(20, 20, EsquemaCalor.CRANK_NICOLSON, s), 1e-6 * cn1 * s)
    }

    @Test
    fun `robin con c_d igual a 0 coincide con dirichlet y con los dos nulos da error`() {
        val g = { t: Double -> 1 + t }
        val dir = ProblemaCalor(1.0, 0.0, 1.0, 0.1, { x -> 1 + x }, Frontera.Dirichlet(g), Frontera.Dirichlet { 2.0 })
        val rob = dir.copy(izquierda = Frontera.Robin(3.0, 0.0) { t -> 3 * g(t) }, derecha = Frontera.Robin(-0.5, 0.0) { -1.0 })
        for (e in EsquemaCalor.entries) {
            val a = (Calor.resolver(dir, 20, 100, e) as Resultado.Exito).valor.final
            val b = assertIs<Resultado.Exito<SolucionEvolucion>>(Calor.resolver(rob, 20, 100, e)).valor.final
            for (i in a.indices) assertEquals(a[i], b[i], 1e-14 * (1 + abs(a[i])), "$e, nodo $i")
        }
        val nula = dir.copy(derecha = Frontera.Robin(0.0, 0.0) { 0.0 })
        val f = assertIs<Resultado.Fallo>(Calor.resolver(nula, 20, 100, EsquemaCalor.IMPLICITO))
        assertIs<ErrorNumerico.ParametroInvalido>(f.error)
        assertTrue("derecha" in f.error.mensaje && "c_u" in f.error.mensaje, f.error.mensaje)
        assertIs<Resultado.Fallo>(Onda.resolver(ProblemaOnda(1.0, 0.0, 1.0, 1.0, { 0.0 }, { 0.0 }, Frontera.Robin(0.0, 0.0) { 0.0 }, Frontera.Dirichlet { 0.0 }), 10, 20))
        assertIs<Resultado.Fallo>(Calor.resolver(dir.copy(izquierda = Frontera.Robin(Double.NaN, 1.0) { 0.0 }), 20, 100, EsquemaCalor.IMPLICITO))
    }

    @Test
    fun `el limite de estabilidad del explicito tiene en cuenta robin`() {
        // h = 0,1 y c_u/c_d = −100 a la izquierda: el límite pasa de r ≤ ½ a r·(1 + h·100/2) ≤ ½, es decir, r ≤ 1/12
        val p = ProblemaCalor(1.0, 0.0, 1.0, 0.02, { 1.0 }, Frontera.Robin(100.0, -1.0) { 0.0 }, Frontera.Neumann { 0.0 })
        // r = 0,4: estable sin Robin, pero no con él
        when (val r = Calor.resolver(p, 10, 5, EsquemaCalor.EXPLICITO)) {
            is Resultado.Exito -> assertTrue(r.avisos.any { "Robin" in it.mensaje }, "${r.avisos}")
            is Resultado.Fallo -> assertTrue("Robin" in r.error.mensaje, r.error.mensaje)
        }
        assertIs<Resultado.Fallo>(Calor.resolver(p.copy(t = 1.0), 10, 250, EsquemaCalor.EXPLICITO), "r = 0,4 > 1/12 durante 250 pasos explota")
        // r = 0,08 < 1/12: sin aviso de estabilidad y la solución no crece
        val bien = assertIs<Resultado.Exito<SolucionEvolucion>>(Calor.resolver(p, 10, 25, EsquemaCalor.EXPLICITO))
        assertTrue(bien.avisos.none { "inestable" in it.mensaje }, "${bien.avisos}")
        assertTrue(bien.valor.final.all { abs(it) <= 1.5 }, bien.valor.final.joinToString())
        // los implícitos, sin limitación
        assertIs<Resultado.Exito<SolucionEvolucion>>(Calor.resolver(p.copy(t = 1.0), 10, 10, EsquemaCalor.IMPLICITO))
    }

    @Test
    fun `una condicion de robin que aporta energia avisa`() {
        // c_u/c_d > 0 a la izquierda (con la derivada respecto a x) hace crecer la solución: es un problema legítimo, pero se avisa
        val p = ProblemaCalor(1.0, 0.0, 1.0, 0.1, { 1.0 }, Frontera.Robin(1.0, 1.0) { 0.0 }, Frontera.Dirichlet { 1.0 })
        val r = assertIs<Resultado.Exito<SolucionEvolucion>>(Calor.resolver(p, 20, 40, EsquemaCalor.CRANK_NICOLSON))
        assertTrue(r.avisos.any { "Robin" in it.mensaje && "izquierd" in it.mensaje }, "${r.avisos}")
    }

    @Test
    fun `onda con robin y orden 2`() {
        val amp = { t: Double -> cos(t) }
        fun error(n: Int): Double {
            val p = ProblemaOnda(1.0, 0.0, 1.0, 1.0, { x -> u(x) }, { 0.0 }, robin(1.0, -2.0, 0.0, amp), robin(1.0, 1.0, 1.0, amp))
            return errorFinal(assertIs<Resultado.Exito<SolucionEvolucion>>(Onda.resolver(p, n, 2 * n)).valor) { x, t -> amp(t) * u(x) }
        }
        val e1 = error(20)
        val e2 = error(40)
        assertTrue(e1 < 2e-3, "$e1")
        assertEquals(2.0, ln(e1 / e2) / ln(2.0), 0.25, "orden de la onda con Robin")
        // Courant con Robin: C = 0,95 vale sin Robin, pero c_u/c_d = −40 con h = 0,05 lo baja a C²·(1 + 1) ≤ 1
        val q = ProblemaOnda(1.0, 0.0, 1.0, 0.95, { x -> sin(PI * x) }, { 0.0 }, Frontera.Robin(40.0, -1.0) { 0.0 }, Frontera.Dirichlet { 0.0 })
        when (val r = Onda.resolver(q, 20, 20)) {
            is Resultado.Exito -> assertTrue(r.avisos.any { "Robin" in it.mensaje }, "${r.avisos}")
            is Resultado.Fallo -> assertTrue("Robin" in r.error.mensaje, r.error.mensaje)
        }
    }

    // Poisson: u = cos(x + 0,3)·e^(y/2), Δu = −¾·u
    private fun up(x: Double, y: Double) = cos(x + 0.3) * exp(0.5 * y)
    private fun upx(x: Double, y: Double) = -sin(x + 0.3) * exp(0.5 * y)
    private fun upy(x: Double, y: Double) = 0.5 * up(x, y)

    private fun poisson(n: Int, izq: Pair<Double, Double>, der: Pair<Double, Double>, abajo: Pair<Double, Double>, arriba: Pair<Double, Double>, escala: Double = 1.0): Resultado<SolucionPoisson> {
        fun lado(c: Pair<Double, Double>, enX: Boolean, fijo: Double) = Frontera.Robin(c.first, c.second) { s ->
            val (x, y) = if (enX) fijo to s else s to fijo
            escala * (c.first * up(x, y) + c.second * (if (enX) upx(x, y) else upy(x, y)))
        }
        val p = ProblemaPoisson(
            0.0, 1.0, 0.0, 1.0, { x, y -> -0.75 * escala * up(x, y) },
            lado(izq, true, 0.0), lado(der, true, 1.0), lado(abajo, false, 0.0), lado(arriba, false, 1.0),
        )
        return Poisson.resolver(p, n, n)
    }

    private fun errorPoisson(s: SolucionPoisson, escala: Double = 1.0): Double {
        var m = 0.0
        for (j in s.y.indices) for (i in s.x.indices) m = maxOf(m, abs(s.u[j][i] - escala * up(s.x[i], s.y[j])))
        return m
    }

    @Test
    fun `poisson con robin en los cuatro lados tiene solucion unica y orden 2`() {
        val izq = 1.0 to -1.0
        val der = 1.0 to 1.0
        val abajo = 2.0 to -1.0
        val arriba = 1.0 to 2.0
        val r1 = assertIs<Resultado.Exito<SolucionPoisson>>(poisson(16, izq, der, abajo, arriba))
        val r2 = assertIs<Resultado.Exito<SolucionPoisson>>(poisson(32, izq, der, abajo, arriba))
        val e1 = errorPoisson(r1.valor)
        val e2 = errorPoisson(r2.valor)
        assertTrue(e1 < 2e-3, "$e1")
        assertEquals(2.0, ln(e1 / e2) / ln(2.0), 0.2, "orden de Poisson con Robin")
        assertTrue(r2.avisos.none { "Robin" in it.mensaje }, "${r2.avisos}")
        // escala
        for (s in listOf(1e-8, 1e8)) {
            val rs = assertIs<Resultado.Exito<SolucionPoisson>>(poisson(16, izq, der, abajo, arriba, s))
            assertEquals(e1 * s, errorPoisson(rs.valor, s), 1e-4 * e1 * s)
        }
        // Robin mezclado con Neumann (c_u = 0) y Dirichlet (c_d = 0) en los otros lados
        val m1 = errorPoisson(assertIs<Resultado.Exito<SolucionPoisson>>(poisson(16, izq, 0.0 to 1.0, 1.0 to 0.0, arriba)).valor)
        val m2 = errorPoisson(assertIs<Resultado.Exito<SolucionPoisson>>(poisson(32, izq, 0.0 to 1.0, 1.0 to 0.0, arriba)).valor)
        assertEquals(2.0, ln(m1 / m2) / ln(2.0), 0.25, "orden con Robin, Neumann y Dirichlet")
    }

    @Test
    fun `poisson con robin y c_d nulo coincide con dirichlet, y robin con neumann ya no es singular`() {
        val dir = ProblemaPoisson(0.0, 1.0, 0.0, 1.0, { _, _ -> 1.0 }, Frontera.Dirichlet { y -> y }, Frontera.Dirichlet { 0.0 }, Frontera.Dirichlet { 0.0 }, Frontera.Dirichlet { x -> x * x })
        val rob = dir.copy(izquierda = Frontera.Robin(2.0, 0.0) { y -> 2 * y }, arriba = Frontera.Robin(-1.0, 0.0) { x -> -x * x })
        val a = (Poisson.resolver(dir, 16, 16) as Resultado.Exito).valor.u
        val b = assertIs<Resultado.Exito<SolucionPoisson>>(Poisson.resolver(rob, 16, 16)).valor.u
        for (j in a.indices) for (i in a[j].indices) assertEquals(a[j][i], b[j][i], 1e-10)
        // Neumann en tres lados y Robin en el cuarto: la constante queda fijada (sin Robin sería «sin unicidad»)
        val n = Frontera.Neumann { 0.0 }
        val q = ProblemaPoisson(0.0, 1.0, 0.0, 1.0, { _, _ -> 0.0 }, n, n, n, Frontera.Robin(1.0, 1.0) { 3.0 })
        val s = assertIs<Resultado.Exito<SolucionPoisson>>(Poisson.resolver(q, 16, 16)).valor
        for (fila in s.u) for (v in fila) assertEquals(3.0, v, 1e-8) // u ≡ 3
        assertIs<Resultado.Fallo>(Poisson.resolver(q.copy(arriba = Frontera.Robin(0.0, 0.0) { 0.0 }), 16, 16))
    }

    @Test
    fun `poisson con una condicion de robin que aporta energia avisa y se resuelve`() {
        // c_u/c_d > 0 a la izquierda: la matriz deja de ser definida positiva; con un coeficiente moderado sigue teniendo solución única
        val r = assertIs<Resultado.Exito<SolucionPoisson>>(poisson(16, 1.0 to 1.0, 1.0 to 1.0, 1.0 to -1.0, 1.0 to 1.0))
        assertTrue(r.avisos.any { "Robin" in it.mensaje && "izquierd" in it.mensaje }, "${r.avisos}")
        assertTrue(errorPoisson(r.valor) < 5e-3, "${errorPoisson(r.valor)}")
    }
}
