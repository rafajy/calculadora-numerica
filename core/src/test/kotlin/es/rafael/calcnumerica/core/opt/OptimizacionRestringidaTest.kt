package es.rafael.calcnumerica.core.opt

import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Rng
import es.rafael.calcnumerica.core.deriv.FuncionMultivariable
import es.rafael.calcnumerica.core.testutil.CasosDeEscala
import kotlin.math.abs
import kotlin.math.max
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Optimización con restricciones (SPEC §11): penalización, Lagrangiano aumentado, L-BFGS-B, SQP y región de confianza. Toda solución pasa la comprobación KKT,
 * unas restricciones incumplidas dan aviso y un problema infactible es un error tipado.
 */
class OptimizacionRestringidaTest {
    private fun fm(c: (DoubleArray) -> Double) = FuncionMultivariable { c(it) }

    private val INF = Double.POSITIVE_INFINITY

    /** x² + y² con x + y = 1 → (½, ½), f = ½, λ = −1. */
    private fun igualdad(s: Double = 1.0) = ProblemaRestringido(fm { s * (it[0] * it[0] + it[1] * it[1]) }, igualdades = listOf(fm { s * (it[0] + it[1] - 1.0) }))

    /** (x − 3)² + (y + 1)² en [0, 2]² → (2, 0), f = 2. */
    private val cotas = ProblemaRestringido(fm { (it[0] - 3.0) * (it[0] - 3.0) + (it[1] + 1.0) * (it[1] + 1.0) }, inferior = doubleArrayOf(0.0, 0.0), superior = doubleArrayOf(2.0, 2.0))

    /** (x − 1)² + (y − 2)² con x + y ≤ 2, x, y ≥ 0 → (½, 3/2), f = ½, ν = 1. */
    private fun desigualdad(s: Double = 1.0) = ProblemaRestringido(
        fm { s * ((it[0] - 1.0) * (it[0] - 1.0) + (it[1] - 2.0) * (it[1] - 2.0)) },
        desigualdades = listOf(fm { s * (it[0] + it[1] - 2.0) }), inferior = doubleArrayOf(0.0, 0.0), superior = doubleArrayOf(INF, INF),
    )

    private val generales = listOf(MetodoId.OPT_PENALIZACION, MetodoId.OPT_LAGRANGIANO, MetodoId.OPT_SQP)
    private val todos = generales + listOf(MetodoId.OPT_LBFGSB, MetodoId.OPT_REGION_CONFIANZA)

    private fun metodo(id: MetodoId, p: ProblemaRestringido, x0: DoubleArray, op: OpcionesRestringidas = OpcionesRestringidas()): Resultado<ResultadoRestringido> = when (id) {
        MetodoId.OPT_PENALIZACION -> Penalizacion.minimizar(p, x0, op)
        MetodoId.OPT_LAGRANGIANO -> LagrangianoAumentado.minimizar(p, x0, op)
        MetodoId.OPT_SQP -> Sqp.minimizar(p, x0, op)
        MetodoId.OPT_LBFGSB -> LBfgsB.minimizar(p, x0, op)
        MetodoId.OPT_REGION_CONFIANZA -> RegionConfianza.minimizar(p, x0, op)
        else -> error("$id")
    }

    private fun exito(r: Resultado<ResultadoRestringido>): Resultado.Exito<ResultadoRestringido> = assertIs<Resultado.Exito<ResultadoRestringido>>(r, r.toString())

    private fun fallo(r: Resultado<*>): ErrorNumerico = assertIs<Resultado.Fallo>(r, r.toString()).error

    private fun tolerancia(id: MetodoId) = if (id == MetodoId.OPT_PENALIZACION) 1e-5 else 1e-6

    private fun comprobarComun(id: MetodoId, e: Resultado.Exito<ResultadoRestringido>) {
        assertEquals(id, e.metodo)
        assertTrue(e.comprobacion!!.superada, "$id: la comprobación KKT se supera: ${e.comprobacion}")
        assertTrue(e.valor.kkt.cumple, "$id: ${e.valor.kkt}")
        assertTrue(e.avisos.any { it.codigo == CodigoAviso.MINIMO_LOCAL_CANDIDATO && "mínimo local candidato" in it.mensaje }, "$id: ${e.avisos}")
        for (a in e.avisos) assertTrue("es el mínimo global" !in a.mensaje && "óptimo global" !in a.mensaje, a.mensaje)
        assertTrue(e.valor.violacion <= 1e-6, "$id: violación ${e.valor.violacion}")
        assertTrue(e.iteraciones >= 1 && e.evaluaciones > 0 && e.traza != null, "$id")
        assertEquals("x", e.valor.salidas().first().nombre)
    }

    // ---------- referencias del plan ----------

    @Test
    fun `x2 mas y2 con x mas y igual 1 da un medio y un medio con lambda menos 1`() {
        for (id in generales) {
            val e = exito(metodo(id, igualdad(), doubleArrayOf(2.0, -1.0)))
            assertEquals(0.5, e.valor.x[0], tolerancia(id), "$id"); assertEquals(0.5, e.valor.x[1], tolerancia(id), "$id")
            assertEquals(0.5, e.valor.fx, 1e-5, "$id")
            comprobarComun(id, e)
            assertEquals(-1.0, e.valor.kkt.multiplicadoresIgualdad[0], 1e-3, "$id: λ de la comprobación KKT")
        }
        // L-BFGS-B y la región de confianza solo admiten cotas
        for (id in listOf(MetodoId.OPT_LBFGSB, MetodoId.OPT_REGION_CONFIANZA)) {
            val e = fallo(metodo(id, igualdad(), doubleArrayOf(2.0, -1.0)))
            assertIs<ErrorNumerico.ProblemaIncompatible>(e, "$id")
            assertTrue("cotas" in e.mensaje, e.mensaje)
        }
    }

    @Test
    fun `x menos 3 al cuadrado mas y mas 1 al cuadrado en el cuadrado 0, 2 da 2, 0 con los cinco metodos`() {
        for (id in todos) {
            val e = exito(metodo(id, cotas, doubleArrayOf(1.0, 1.0)))
            assertEquals(2.0, e.valor.x[0], tolerancia(id), "$id"); assertEquals(0.0, e.valor.x[1], tolerancia(id), "$id")
            assertEquals(2.0, e.valor.fx, 1e-5, "$id")
            comprobarComun(id, e)
            // los multiplicadores de las cotas activas: 2(x − 3) + z = 0 en x = 2 → z = 2 (cota superior); 2(y + 1) − z = 0 en y = 0 → z = 2 (cota inferior)
            val z = e.valor.kkt.multiplicadoresCotas
            assertEquals(2.0, z[0], 1e-3, "$id"); assertEquals(2.0, z[1], 1e-3, "$id")
        }
    }

    @Test
    fun `x menos 1 al cuadrado mas y menos 2 al cuadrado con x mas y menor que 2 y cotas da un medio y tres medios con nu 1`() {
        for (id in generales) {
            val e = exito(metodo(id, desigualdad(), doubleArrayOf(0.0, 0.0)))
            assertEquals(0.5, e.valor.x[0], tolerancia(id), "$id"); assertEquals(1.5, e.valor.x[1], tolerancia(id), "$id")
            assertEquals(0.5, e.valor.fx, 1e-5, "$id")
            comprobarComun(id, e)
            assertEquals(1.0, e.valor.kkt.multiplicadoresDesigualdad[0], 1e-3, "$id: ν")
        }
    }

    @Test
    fun `dos problemas no lineales clasicos`() {
        // (x − 2)² + (y − 1)² con x² ≤ y, x + y ≤ 2 → (1, 1), f = 1
        val p = ProblemaRestringido(fm { (it[0] - 2.0) * (it[0] - 2.0) + (it[1] - 1.0) * (it[1] - 1.0) }, desigualdades = listOf(fm { it[0] * it[0] - it[1] }, fm { it[0] + it[1] - 2.0 }))
        for (id in generales) {
            val e = exito(metodo(id, p, doubleArrayOf(0.0, 0.0)))
            assertEquals(1.0, e.valor.x[0], 1e-5, "$id"); assertEquals(1.0, e.valor.x[1], 1e-5, "$id")
            comprobarComun(id, e)
        }
        // x + y en la circunferencia x² + y² = 2 → (−1, −1), f = −2
        val q = ProblemaRestringido(fm { it[0] + it[1] }, igualdades = listOf(fm { it[0] * it[0] + it[1] * it[1] - 2.0 }))
        for (id in generales) {
            val e = exito(metodo(id, q, doubleArrayOf(-0.5, -1.5)))
            assertEquals(-1.0, e.valor.x[0], 1e-5, "$id"); assertEquals(-1.0, e.valor.x[1], 1e-5, "$id")
            comprobarComun(id, e)
        }
    }

    // ---------- escala ----------

    @Test
    fun `el resultado no depende de la escala de f ni de las restricciones`() {
        for (id in generales) {
            val ref = exito(metodo(id, desigualdad(), doubleArrayOf(0.0, 0.0)))
            CasosDeEscala.paraCadaEscala { s ->
                val e = exito(metodo(id, desigualdad(s), doubleArrayOf(0.0, 0.0)))
                assertEquals(0.5, e.valor.x[0], tolerancia(id) * 2, "$id a escala $s")
                assertTrue(abs(e.iteraciones - ref.iteraciones) <= max(3, ref.iteraciones / 3), "$id a escala $s: ${e.iteraciones} frente a ${ref.iteraciones}")
            }
        }
    }

    // ---------- infactibles, incumplidas y no acotadas ----------

    @Test
    fun `un problema infactible es un error tipado y no un resultado`() {
        val f = fm { it[0] * it[0] + it[1] * it[1] }
        val lineal = ProblemaRestringido(f, desigualdades = listOf(fm { 3.0 - it[0] - it[1] }, fm { it[0] + it[1] - 1.0 }))
        val noLineal = ProblemaRestringido(f, desigualdades = listOf(fm { it[0] * it[0] + it[1] * it[1] + 1.0 }))
        for (p in listOf(lineal, noLineal)) for (id in generales) {
            val e = fallo(metodo(id, p, doubleArrayOf(0.3, 0.2)))
            assertIs<ErrorNumerico.ProblemaIncompatible>(e, "$id: $e")
            assertTrue("infactible" in e.mensaje, "$id: ${e.mensaje}")
        }
        val cotasCruzadas = ProblemaRestringido(f, inferior = doubleArrayOf(1.0, 0.0), superior = doubleArrayOf(0.0, 1.0))
        for (id in todos) {
            val e = fallo(metodo(id, cotasCruzadas, doubleArrayOf(0.5, 0.5)))
            assertIs<ErrorNumerico.ProblemaIncompatible>(e, "$id")
            assertTrue("infactible" in e.mensaje, e.mensaje)
        }
    }

    @Test
    fun `si se agotan las iteraciones con las restricciones incumplidas hay un aviso y la ultima aproximacion`() {
        val r = Penalizacion.minimizar(igualdad(), doubleArrayOf(2.0, -1.0), OpcionesRestringidas(maxIteraciones = 1))
        val f = assertIs<Resultado.Fallo>(r)
        assertIs<ErrorNumerico.NoConverge>(f.error)
        assertTrue(f.avisos.any { it.codigo == CodigoAviso.RESTRICCIONES_INCUMPLIDAS }, f.avisos.toString())
        assertNotNull(f.mejorParcial)
    }

    @Test
    fun `una funcion no acotada en la region factible es un fallo`() {
        val p = ProblemaRestringido(fm { -it[0] - it[1] }, inferior = doubleArrayOf(0.0, 0.0), superior = doubleArrayOf(INF, INF))
        for (id in todos) {
            val e = fallo(metodo(id, p, doubleArrayOf(1.0, 1.0), OpcionesRestringidas(maxIteraciones = 500)))
            assertTrue("acotada" in e.mensaje, "$id: ${e.mensaje}")
        }
    }

    @Test
    fun `los datos que no valen son errores tipados`() {
        for (id in todos) {
            assertIs<ErrorNumerico.ParametroInvalido>(fallo(metodo(id, cotas, doubleArrayOf(1.0, Double.NaN))), "$id")
            assertIs<ErrorNumerico.ProblemaIncompatible>(fallo(metodo(id, ProblemaRestringido(cotas.f, inferior = doubleArrayOf(0.0)), doubleArrayOf(1.0, 1.0))), "$id: cotas de otro tamaño")
            assertIs<ErrorNumerico.ParametroInvalido>(fallo(metodo(id, cotas, doubleArrayOf(1.0, 1.0), OpcionesRestringidas(tolerancia = 0.0))), "$id")
            assertIs<ErrorNumerico.ParametroInvalido>(fallo(metodo(id, cotas, doubleArrayOf(1.0, 1.0), OpcionesRestringidas(maxIteraciones = 0))), "$id")
            assertIs<ErrorNumerico.FuncionNoDefinida>(fallo(metodo(id, ProblemaRestringido(fm { kotlin.math.sqrt(it[0] - 5.0) }, inferior = doubleArrayOf(0.0), superior = doubleArrayOf(1.0)), doubleArrayOf(0.5))), "$id")
        }
        assertIs<ErrorNumerico.FuncionNoDefinida>(fallo(Sqp.minimizar(ProblemaRestringido(fm { it[0] * it[0] }, desigualdades = listOf(fm { kotlin.math.ln(it[0]) })), doubleArrayOf(-1.0))))
    }

    // ---------- la comprobación KKT, sola ----------

    @Test
    fun `la comprobacion KKT acepta la solucion y rechaza un punto no estacionario, uno infactible y uno con multiplicador negativo`() {
        assertTrue(Kkt.verificar(igualdad(), doubleArrayOf(0.5, 0.5)).cumple)
        val noEstacionario = Kkt.verificar(igualdad(), doubleArrayOf(0.6, 0.4))
        assertTrue(!noEstacionario.cumple && noEstacionario.estacionariedad > 1e-3, noEstacionario.toString())
        val infactible = Kkt.verificar(igualdad(), doubleArrayOf(0.5, 0.6))
        assertTrue(!infactible.cumple && infactible.factibilidad > 1e-3, infactible.toString())
        // (x − 1)² con x ≤ 2 en x = 2: la restricción está activa pero su multiplicador sería −2 < 0 (se podría bajar f entrando)
        val negativo = Kkt.verificar(ProblemaRestringido(fm { (it[0] - 1.0) * (it[0] - 1.0) }, desigualdades = listOf(fm { it[0] - 2.0 })), doubleArrayOf(2.0))
        assertTrue(!negativo.cumple && negativo.multiplicadoresDesigualdad[0] < 0.0, negativo.toString())
        assertNotNull(negativo.motivo)
        assertNull(Kkt.verificar(igualdad(), doubleArrayOf(0.5, 0.5)).motivo)
    }

    // ---------- el subproblema cuadrático ----------

    @Test
    fun `el subproblema QP resuelve casos conocidos, detecta la infactibilidad y cumple KKT en problemas aleatorios`() {
        // min ½(d₁² + d₂²) − d₁ − d₂ con d₁ + d₂ ≤ 1 → (½, ½), μ = ½
        val s = assertNotNull(SubproblemaQP.resolver(doubleArrayOf(1.0, 0.0, 0.0, 1.0), doubleArrayOf(-1.0, -1.0), emptyList(), DoubleArray(0), listOf(doubleArrayOf(1.0, 1.0)), doubleArrayOf(1.0)))
        assertEquals(0.5, s.d[0], 1e-12); assertEquals(0.5, s.d[1], 1e-12); assertEquals(0.5, s.multIneq[0], 1e-10)
        // con además d₁ − d₂ = 0,2
        val e = assertNotNull(SubproblemaQP.resolver(doubleArrayOf(1.0, 0.0, 0.0, 1.0), doubleArrayOf(-1.0, -1.0), listOf(doubleArrayOf(1.0, -1.0)), doubleArrayOf(0.2), listOf(doubleArrayOf(1.0, 1.0)), doubleArrayOf(1.0)))
        assertEquals(0.6, e.d[0], 1e-12); assertEquals(0.4, e.d[1], 1e-12)
        // d₁ ≤ −1 y d₁ ≥ 1: infactible
        assertNull(SubproblemaQP.resolver(doubleArrayOf(1.0), doubleArrayOf(0.0), emptyList(), DoubleArray(0), listOf(doubleArrayOf(1.0), doubleArrayOf(-1.0)), doubleArrayOf(-1.0, -1.0)))
        val rng = Rng(21L)
        repeat(60) { k ->
            val n = 2 + rng.siguienteInt(5)
            val m = 1 + rng.siguienteInt(6)
            val pe = rng.siguienteInt(minOf(2, n))
            val b = DoubleArray(n * n) { rng.siguienteDouble(-1.0, 1.0) }
            val g = DoubleArray(n * n) { i -> (0 until n).sumOf { t -> b[(i / n) * n + t] * b[(i % n) * n + t] } + if (i / n == i % n) 0.5 else 0.0 }
            val c = DoubleArray(n) { rng.siguienteDouble(-2.0, 2.0) }
            val d0 = DoubleArray(n) { rng.siguienteDouble(-1.0, 1.0) }
            val ai = List(m) { DoubleArray(n) { rng.siguienteDouble(-1.0, 1.0) } }
            val bi = DoubleArray(m) { j -> ai[j].indices.sumOf { ai[j][it] * d0[it] } + rng.siguienteDouble(0.0, 0.5) }
            val ae = List(pe) { DoubleArray(n) { rng.siguienteDouble(-1.0, 1.0) } }
            val be = DoubleArray(pe) { j -> ae[j].indices.sumOf { ae[j][it] * d0[it] } }
            val sol = assertNotNull(SubproblemaQP.resolver(g, c, ae, be, ai, bi), "QP $k factible por construcción")
            val d = sol.d
            // KKT del QP: G d + c + A_Eᵀλ + A_Iᵀμ = 0, A_E d = b_E, A_I d ≤ b_I, μ ≥ 0, μ·(A_I d − b_I) = 0
            val r = DoubleArray(n) { i -> (0 until n).sumOf { g[i * n + it] * d[it] } + c[i] + (0 until pe).sumOf { ae[it][i] * sol.multEq[it] } + (0 until m).sumOf { ai[it][i] * sol.multIneq[it] } }
            assertTrue(r.all { abs(it) < 1e-8 }, "QP $k: estacionariedad ${r.toList()}")
            for (j in 0 until pe) assertEquals(be[j], ae[j].indices.sumOf { ae[j][it] * d[it] }, 1e-9)
            for (j in 0 until m) {
                val hol = ai[j].indices.sumOf { ai[j][it] * d[it] } - bi[j]
                assertTrue(hol <= 1e-9 && sol.multIneq[j] >= -1e-9 && abs(sol.multIneq[j] * hol) < 1e-8, "QP $k, restricción $j: holgura $hol, μ ${sol.multIneq[j]}")
            }
        }
    }

    @Test
    fun `NNLS de Lawson y Hanson da la solucion no negativa de minimos cuadrados`() {
        // min ‖A u − b‖ con u ≥ 0: sin la restricción u₂ sería negativo
        val a = arrayOf(doubleArrayOf(1.0, 0.0), doubleArrayOf(0.0, 1.0), doubleArrayOf(1.0, 1.0))
        val u = Nnls.resolver(a, doubleArrayOf(2.0, -1.0, 1.0))
        assertEquals(1.5, u[0], 1e-12); assertEquals(0.0, u[1], 1e-12)
        val v = Nnls.resolver(a, doubleArrayOf(1.0, 2.0, 3.0))
        assertEquals(1.0, v[0], 1e-12); assertEquals(2.0, v[1], 1e-12)
    }

    // ---------- comparación ----------

    @Test
    fun `comparar pone los cinco metodos y los que solo admiten cotas dan su motivo`() {
        val c = assertIs<Resultado.Exito<ComparacionRestringida>>(CompararRestringida.de(desigualdad(), doubleArrayOf(0.0, 0.0))).valor.comparacion
        assertEquals(listOf(MetodoId.OPT_PENALIZACION, MetodoId.OPT_LAGRANGIANO, MetodoId.OPT_SQP, MetodoId.OPT_LBFGSB, MetodoId.OPT_REGION_CONFIANZA), c.filas.map { it.metodo })
        assertEquals(listOf(true, true, true, false, false), c.filas.map { it.exito })
        assertTrue(c.filas.filter { it.exito }.all { (it.discrepancia ?: 1.0) < 1e-4 })
        val d = assertIs<Resultado.Exito<ComparacionRestringida>>(CompararRestringida.de(cotas, doubleArrayOf(1.0, 1.0))).valor.comparacion
        assertTrue(d.filas.all { it.exito }, d.filas.map { it.mensaje }.toString())
    }
}
