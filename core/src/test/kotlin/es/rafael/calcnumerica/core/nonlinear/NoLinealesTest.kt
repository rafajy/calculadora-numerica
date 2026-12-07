package es.rafael.calcnumerica.core.nonlinear

import java.lang.Math
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.deriv.CampoVectorial
import es.rafael.calcnumerica.core.testutil.CasosDeEscala
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Sistemas no lineales F(x) = 0 (SPEC §10): Newton amortiguado, Broyden, Levenberg-Marquardt, dogleg y continuación; un jacobiano singular no certifica una raíz. */
class NoLinealesTest {
    private val raiz2 = sqrt(2.0)

    private fun circulo(escala: Double = 1.0) = CampoVectorial { v -> doubleArrayOf(escala * (v[0] * v[0] + v[1] * v[1] - 4.0), escala * (v[0] - v[1])) }

    private val rosenbrock = CampoVectorial { v -> doubleArrayOf(10.0 * (v[1] - v[0] * v[0]), 1.0 - v[0]) }

    private val dobleRaiz = CampoVectorial { v -> doubleArrayOf(v[0] * v[0], v[1] * v[1]) }

    private fun metodos(f: CampoVectorial, x0: DoubleArray, op: OpcionesNoLineales = OpcionesNoLineales()): List<Pair<MetodoId, Resultado<SolucionNoLineal>>> = listOf(
        MetodoId.NOLINEAL_NEWTON to NewtonAmortiguado.resolver(f, x0, op),
        MetodoId.NOLINEAL_BROYDEN to Broyden.resolver(f, x0, op),
        MetodoId.NOLINEAL_LM to LevenbergMarquardt.resolver(f, x0, op),
        MetodoId.NOLINEAL_DOGLEG to Dogleg.resolver(f, x0, op),
    )

    private fun exito(r: Resultado<SolucionNoLineal>): Resultado.Exito<SolucionNoLineal> = assertIs<Resultado.Exito<SolucionNoLineal>>(r, r.toString())

    private fun fallo(r: Resultado<*>): ErrorNumerico = assertIs<Resultado.Fallo>(r, r.toString()).error

    // ---------- referencias ----------

    @Test
    fun `x2 mas y2 igual 4 con x igual y desde 1 y 0,5 da raiz de 2 con los cuatro metodos y trae todo el formato comun`() {
        for ((id, r) in metodos(circulo(), doubleArrayOf(1.0, 0.5), OpcionesNoLineales(maxIteraciones = 200))) {
            val e = exito(r)
            assertEquals(raiz2, e.valor.x[0], 1e-8, "$id x"); assertEquals(raiz2, e.valor.x[1], 1e-8, "$id y")
            assertEquals(id, e.metodo)
            assertIs<CriterioParada.ToleranciaRelativa>(e.criterioParada, "$id")
            assertTrue(e.comprobacion!!.superada, "$id: jacobiano regular en la raíz")
            assertNotNull(e.errorEstimado); assertNotNull(e.residuo)
            assertTrue(e.iteraciones in 1..60 && e.evaluaciones > 0 && e.traza != null, "$id: ${e.iteraciones} iteraciones")
            assertTrue(e.valor.normaF < 1e-8)
            assertEquals("x", e.valor.salidas().first().nombre)
        }
    }

    @Test
    fun `Rosenbrock como sistema desde menos 1,2 y 1 llega a 1, 1`() {
        for ((id, r) in metodos(rosenbrock, doubleArrayOf(-1.2, 1.0), OpcionesNoLineales(maxIteraciones = 200))) {
            val x = exito(r).valor.x
            assertEquals(1.0, x[0], 1e-7, "$id"); assertEquals(1.0, x[1], 1e-7, "$id")
        }
    }

    @Test
    fun `Newton converge cuadraticamente cerca de la raiz`() {
        val e = exito(NewtonAmortiguado.resolver(circulo(), doubleArrayOf(1.4, 1.4), OpcionesNoLineales(tolerancia = 1e-12)))
        assertTrue(e.iteraciones <= 6, "iteraciones: ${e.iteraciones}")
        val normas = e.traza!!.filas.map { it[1] }
        val ultimas = normas.takeLast(3)
        assertTrue(ultimas[2] <= ultimas[1] * ultimas[1] * 10.0 + 1e-16, "‖F‖ cae cuadráticamente: $ultimas")
    }

    @Test
    fun `el resultado no depende de la escala de F`() {
        for ((id, base) in metodos(circulo(), doubleArrayOf(1.0, 0.5), OpcionesNoLineales(maxIteraciones = 200))) {
            val ref = exito(base)
            CasosDeEscala.paraCadaEscala { s ->
                val m = metodos(circulo(s), doubleArrayOf(1.0, 0.5), OpcionesNoLineales(maxIteraciones = 200)).first { it.first == id }.second
                val r = exito(m)
                assertEquals(raiz2, r.valor.x[0], 1e-8, "$id a escala $s")
                assertTrue(abs(r.iteraciones - ref.iteraciones) <= 1, "$id a escala $s: ${r.iteraciones} frente a ${ref.iteraciones}")
            }
        }
    }

    @Test
    fun `Broyden gasta menos evaluaciones que Newton en un sistema de 8 incognitas`() {
        val n = 8
        val bratu = CampoVectorial { v ->
            DoubleArray(n) { i ->
                val h = 1.0 / (n + 1)
                val izq = if (i > 0) v[i - 1] else 0.0
                val der = if (i < n - 1) v[i + 1] else 0.0
                (izq - 2.0 * v[i] + der) / (h * h) + 1.0 * Math.exp(v[i])
            }
        }
        val x0 = DoubleArray(n)
        val newton = exito(NewtonAmortiguado.resolver(bratu, x0, OpcionesNoLineales(tolerancia = 1e-10)))
        val broyden = exito(Broyden.resolver(bratu, x0, OpcionesNoLineales(tolerancia = 1e-10, maxIteraciones = 200)))
        for (i in 0 until n) assertEquals(newton.valor.x[i], broyden.valor.x[i], 1e-6)
        assertTrue(broyden.evaluaciones < newton.evaluaciones, "Broyden ${broyden.evaluaciones} frente a Newton ${newton.evaluaciones}")
    }

    // ---------- un jacobiano singular NO certifica una raíz ----------

    @Test
    fun `x2 igual 0 e y2 igual 0 converge pero avisa de que el jacobiano es singular y no certifica la raiz`() {
        for ((id, r) in metodos(dobleRaiz, doubleArrayOf(1.0, 1.0), OpcionesNoLineales(maxIteraciones = 500))) {
            val e = exito(r)
            assertTrue(e.avisos.any { it.codigo == CodigoAviso.JACOBIANO_SINGULAR }, "$id: ${e.avisos}")
            assertTrue(!e.comprobacion!!.superada, "$id: la comprobación del jacobiano regular no se supera")
            assertNull(e.errorEstimado, "$id: no se afirma un error de x si J es singular")
            assertTrue(abs(e.valor.x[0]) < 1e-3 && abs(e.valor.x[1]) < 1e-3, "$id: x = ${e.valor.x.aArray().toList()}")
        }
        // y empezar exactamente en la raíz múltiple: residuo 0, pero tampoco se certifica
        val e0 = exito(NewtonAmortiguado.resolver(dobleRaiz, doubleArrayOf(0.0, 0.0)))
        assertEquals(CriterioParada.Exacto, e0.criterioParada)
        assertTrue(e0.avisos.any { it.codigo == CodigoAviso.JACOBIANO_SINGULAR })
    }

    @Test
    fun `sin raiz real el residuo no baja y los metodos fallan en vez de dar un minimo local como solucion`() {
        val sinRaiz = CampoVectorial { v -> doubleArrayOf(v[0] * v[0] + 1.0) }
        for ((id, r) in metodos(sinRaiz, doubleArrayOf(2.0), OpcionesNoLineales(maxIteraciones = 300))) {
            val e = fallo(r)
            assertIs<ErrorNumerico.NoConverge>(e, "$id")
            assertNotNull((r as Resultado.Fallo).mejorParcial, "$id")
        }
    }

    // ---------- sobredeterminados ----------

    @Test
    fun `Levenberg-Marquardt resuelve un sobredeterminado compatible y los demas piden un sistema cuadrado`() {
        val f = CampoVectorial { v -> doubleArrayOf(v[0] + v[1] - 2.0, v[0] - v[1], 2.0 * v[0] - 2.0) }
        val x = exito(LevenbergMarquardt.resolver(f, doubleArrayOf(0.0, 0.0))).valor.x
        assertEquals(1.0, x[0], 1e-8); assertEquals(1.0, x[1], 1e-8)
        for (r in listOf(NewtonAmortiguado.resolver(f, doubleArrayOf(0.0, 0.0)), Broyden.resolver(f, doubleArrayOf(0.0, 0.0)), Dogleg.resolver(f, doubleArrayOf(0.0, 0.0)))) {
            assertIs<ErrorNumerico.ProblemaIncompatible>(fallo(r))
        }
        val incompatible = CampoVectorial { v -> doubleArrayOf(v[0] - 1.0, v[0] - 2.0) }
        assertIs<ErrorNumerico.NoConverge>(fallo(LevenbergMarquardt.resolver(incompatible, doubleArrayOf(0.0))))
    }

    // ---------- errores y límites ----------

    @Test
    fun `los datos que no valen son errores tipados y agotar las iteraciones es un fallo con la ultima aproximacion`() {
        val noDefinida = CampoVectorial { v -> doubleArrayOf(sqrt(v[0] - 5.0)) }
        assertIs<ErrorNumerico.FuncionNoDefinida>(fallo(NewtonAmortiguado.resolver(noDefinida, doubleArrayOf(0.0))))
        assertIs<ErrorNumerico.ParametroInvalido>(fallo(NewtonAmortiguado.resolver(circulo(), doubleArrayOf(1.0, Double.NaN))))
        assertIs<ErrorNumerico.ParametroInvalido>(fallo(NewtonAmortiguado.resolver(circulo(), DoubleArray(0))))
        for (t in listOf(0.0, -1.0, 1.0, 1e-20, Double.NaN)) assertIs<ErrorNumerico.ParametroInvalido>(fallo(NewtonAmortiguado.resolver(circulo(), doubleArrayOf(1.0, 0.5), OpcionesNoLineales(tolerancia = t))), "tol = $t")
        assertIs<ErrorNumerico.ParametroInvalido>(fallo(Broyden.resolver(circulo(), doubleArrayOf(1.0, 0.5), OpcionesNoLineales(maxIteraciones = 0))))
        val corto = NewtonAmortiguado.resolver(circulo(), doubleArrayOf(3.0, 0.1), OpcionesNoLineales(maxIteraciones = 2))
        assertIs<ErrorNumerico.NoConverge>(fallo(corto))
        assertNotNull((corto as Resultado.Fallo).mejorParcial)
    }

    @Test
    fun `el jacobiano central es exacto a 1e-8 incluso con variables de escala muy distinta`() {
        val f = CampoVectorial { v -> doubleArrayOf(v[0] * v[0] * v[1], 5.0 * v[0] + sin(v[1])) }
        val j = assertNotNull(JacobianoCentral.calcular(f, doubleArrayOf(1.0, 2.0)))
        assertEquals(4.0, j[0, 0], 1e-7); assertEquals(1.0, j[0, 1], 1e-7); assertEquals(5.0, j[1, 0], 1e-7); assertEquals(cos(2.0), j[1, 1], 1e-7)
        val g = CampoVectorial { v -> doubleArrayOf(v[0] * v[1]) }
        val jg = assertNotNull(JacobianoCentral.calcular(g, doubleArrayOf(1e8, 1e-8)))
        assertEquals(1e-8, jg[0, 0], 1e-8 * 1e-6); assertEquals(1e8, jg[0, 1], 1e8 * 1e-6)
        assertNull(JacobianoCentral.calcular(CampoVectorial { doubleArrayOf(sqrt(it[0])) }, doubleArrayOf(0.0)), "F no está definida a la izquierda de 0")
    }

    // ---------- comparación ----------

    @Test
    fun `comparar los cuatro metodos los pone en filas con la misma raiz y los fallos con su motivo`() {
        val c = assertIs<Resultado.Exito<ComparacionNoLineales>>(CompararNoLineales.de(circulo(), doubleArrayOf(1.0, 0.5), OpcionesNoLineales(maxIteraciones = 200))).valor.comparacion
        assertEquals(listOf(MetodoId.NOLINEAL_NEWTON, MetodoId.NOLINEAL_BROYDEN, MetodoId.NOLINEAL_LM, MetodoId.NOLINEAL_DOGLEG), c.filas.map { it.metodo })
        assertTrue(c.filas.all { it.exito && (it.discrepancia ?: 1.0) < 1e-6 })
        val sobre = CampoVectorial { v -> doubleArrayOf(v[0] + v[1] - 2.0, v[0] - v[1], 2.0 * v[0] - 2.0) }
        val d = assertIs<Resultado.Exito<ComparacionNoLineales>>(CompararNoLineales.de(sobre, doubleArrayOf(0.0, 0.0))).valor.comparacion
        assertEquals(listOf(false, false, true, false), d.filas.map { it.exito })
        assertTrue(d.filas[0].mensaje!!.contains("cuadrado") || d.filas[0].mensaje!!.contains("ecuaciones"))
        assertIs<ErrorNumerico.ProblemaIncompatible>(fallo(CompararNoLineales.de(CampoVectorial { doubleArrayOf(it[0] * it[0] + 1.0) }, doubleArrayOf(2.0), OpcionesNoLineales(maxIteraciones = 100))))
    }

    // ---------- continuación en un parámetro ----------

    @Test
    fun `la continuacion de x2 menos lambda desde lambda 1 hasta 4 llega a x igual 2 y la rama es la raiz cuadrada`() {
        val f = CampoParametrico { x, l -> doubleArrayOf(x[0] * x[0] - l) }
        val r = exito2(Continuacion.seguir(f, doubleArrayOf(1.0), 1.0, 4.0))
        assertEquals(2.0, r.valor.x[0], 1e-8)
        assertEquals(MetodoId.NOLINEAL_CONTINUACION, r.metodo)
        val rama = r.valor.rama
        assertEquals(1.0, rama[0][0], 0.0); assertEquals(4.0, rama.last()[0], 1e-12)
        for (fila in rama) assertEquals(sqrt(fila[0]), fila[1], 1e-7, "x(λ) = √λ en λ = ${fila[0]}")
        assertTrue(rama.zipWithNext().all { (a, b) -> b[0] > a[0] }, "λ crece")
        // la otra rama
        assertEquals(-2.0, exito2(Continuacion.seguir(f, doubleArrayOf(-1.0), 1.0, 4.0)).valor.x[0], 1e-8)
        // y hacia atrás
        assertEquals(1.0, exito2(Continuacion.seguir(f, doubleArrayOf(2.0), 4.0, 1.0)).valor.x[0], 1e-8)
    }

    @Test
    fun `un punto de retorno detiene la continuacion con un fallo que lo explica`() {
        val f = CampoParametrico { x, l -> doubleArrayOf(x[0] * x[0] - l) }
        val r = Continuacion.seguir(f, doubleArrayOf(1.0), 1.0, -1.0)
        val e = fallo(r)
        assertIs<ErrorNumerico.NoConverge>(e)
        assertTrue("retorno" in e.mensaje, e.mensaje)
        val parcial = assertNotNull((r as Resultado.Fallo).mejorParcial)
        assertTrue(abs((parcial as es.rafael.calcnumerica.core.common.Valor.Vector)[0]) < 0.5, "se llegó cerca de x = 0, λ = 0")
    }

    @Test
    fun `la continuacion de un sistema de dos incognitas y sus errores`() {
        // x² + y² = λ, x = y: la rama x = y = √(λ/2)
        val f = CampoParametrico { v, l -> doubleArrayOf(v[0] * v[0] + v[1] * v[1] - l, v[0] - v[1]) }
        val r = exito2(Continuacion.seguir(f, doubleArrayOf(1.0, 1.0), 2.0, 8.0))
        assertEquals(2.0, r.valor.x[0], 1e-8); assertEquals(2.0, r.valor.x[1], 1e-8)
        val g = CampoParametrico { x, l -> doubleArrayOf(x[0] - l) }
        assertIs<ErrorNumerico.ParametroInvalido>(fallo(Continuacion.seguir(g, doubleArrayOf(0.0), 1.0, 1.0)))
        assertIs<ErrorNumerico.ParametroInvalido>(fallo(Continuacion.seguir(g, doubleArrayOf(0.0), 0.0, 1.0, OpcionesContinuacion(pasos = 0))))
        assertIs<ErrorNumerico.ParametroInvalido>(fallo(Continuacion.seguir(g, doubleArrayOf(0.0), Double.NaN, 1.0)))
        // un x inicial que no está en la rama se corrige antes de empezar
        val corregido = exito2(Continuacion.seguir(CampoParametrico { x, l -> doubleArrayOf(x[0] * x[0] - l) }, doubleArrayOf(1.3), 1.0, 4.0))
        assertEquals(2.0, corregido.valor.x[0], 1e-8)
    }

    private fun exito2(r: Resultado<RamaContinuacion>): Resultado.Exito<RamaContinuacion> = assertIs<Resultado.Exito<RamaContinuacion>>(r, r.toString())
}
