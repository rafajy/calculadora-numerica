package es.rafael.calcnumerica.core.opt

import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.deriv.FuncionMultivariable
import es.rafael.calcnumerica.core.testutil.CasosDeEscala
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Optimización sin restricciones en varias variables (SPEC §11): gradiente, Newton con hessiana numérica, BFGS, Nelder-Mead y coordenadas; «mínimo local candidato», nunca global. */
class OptimizacionNdTest {
    private fun rosenbrock(escala: Double = 1.0) = FuncionMultivariable { v -> escala * (100.0 * (v[1] - v[0] * v[0]).let { it * it } + (1.0 - v[0]).let { it * it }) }

    private val cuadratica = FuncionMultivariable { v -> v[0] * v[0] + 1000.0 * v[1] * v[1] }

    private val todos = listOf(
        MetodoId.OPT_GRADIENTE to { f: FuncionMultivariable, x0: DoubleArray, op: OpcionesOptimizacion -> Gradiente.minimizar(f, x0, op) },
        MetodoId.OPT_NEWTON to { f: FuncionMultivariable, x0: DoubleArray, op: OpcionesOptimizacion -> NewtonHessiano.minimizar(f, x0, op) },
        MetodoId.OPT_BFGS to { f: FuncionMultivariable, x0: DoubleArray, op: OpcionesOptimizacion -> Bfgs.minimizar(f, x0, op) },
        MetodoId.OPT_NELDER_MEAD to { f: FuncionMultivariable, x0: DoubleArray, op: OpcionesOptimizacion -> NelderMead.minimizar(f, x0, op) },
        MetodoId.OPT_COORDENADAS to { f: FuncionMultivariable, x0: DoubleArray, op: OpcionesOptimizacion -> Coordenadas.minimizar(f, x0, op) },
    )

    private val op = OpcionesOptimizacion(maxIteraciones = 5000)

    private fun exito(r: Resultado<ResultadoOptimizacion>): Resultado.Exito<ResultadoOptimizacion> = assertIs<Resultado.Exito<ResultadoOptimizacion>>(r, r.toString())

    private fun fallo(r: Resultado<*>): ErrorNumerico = assertIs<Resultado.Fallo>(r, r.toString()).error

    // ---------- referencias ----------

    @Test
    fun `Rosenbrock desde menos 1,2 y 1 llega a 1, 1 con f igual 0 con los cinco metodos y trae todo el formato comun`() {
        for ((id, m) in todos) {
            val e = exito(m(rosenbrock(), doubleArrayOf(-1.2, 1.0), op))
            assertEquals(1.0, e.valor.x[0], 1e-4, "$id x"); assertEquals(1.0, e.valor.x[1], 2e-4, "$id y")
            assertTrue(e.valor.fx < 1e-8, "$id: f = ${e.valor.fx}")
            assertEquals(id, e.metodo)
            assertEquals(TipoPunto.MINIMO_LOCAL, e.valor.clasificacion, "$id")
            assertTrue(e.avisos.any { it.codigo == CodigoAviso.MINIMO_LOCAL_CANDIDATO && "mínimo local candidato" in it.mensaje }, "$id: ${e.avisos}")
            assertTrue(e.comprobacion!!.superada && e.residuo != null && e.errorEstimado != null && e.traza != null && e.evaluaciones > 0, "$id")
            assertEquals("x", e.valor.salidas().first().nombre)
            val a = e.valor.autovalores!!
            assertTrue(a[0] > 0.0 && a[1] > a[0], "$id: autovalores de la hessiana ${a.aArray().toList()}")
        }
    }

    @Test
    fun `una cuadratica mal condicionada x2 mas 1000 y2 llega al origen con los cinco metodos`() {
        for ((id, m) in todos) {
            val e = exito(m(cuadratica, doubleArrayOf(1.0, 1.0), op))
            assertTrue(abs(e.valor.x[0]) < 1e-3 && abs(e.valor.x[1]) < 1e-4, "$id: ${e.valor.x.aArray().toList()}")
        }
    }

    @Test
    fun `Newton resuelve una cuadratica en un paso y converge cuadraticamente en Rosenbrock`() {
        val q = exito(NewtonHessiano.minimizar(FuncionMultivariable { v -> (v[0] - 3.0) * (v[0] - 3.0) + (v[1] + 1.0) * (v[1] + 1.0) }, doubleArrayOf(0.0, 0.0)))
        assertTrue(q.iteraciones <= 2, "iteraciones: ${q.iteraciones}")
        assertEquals(3.0, q.valor.x[0], 1e-6); assertEquals(-1.0, q.valor.x[1], 1e-6)
        val r = exito(NewtonHessiano.minimizar(rosenbrock(), doubleArrayOf(-1.2, 1.0)))
        assertTrue(r.iteraciones <= 40, "iteraciones: ${r.iteraciones}")
    }

    @Test
    fun `el resultado no depende de la escala de f`() {
        for ((id, m) in todos) {
            val ref = exito(m(rosenbrock(), doubleArrayOf(-1.2, 1.0), op))
            CasosDeEscala.paraCadaEscala { s ->
                val e = exito(m(rosenbrock(s), doubleArrayOf(-1.2, 1.0), op))
                assertEquals(1.0, e.valor.x[0], 2e-4, "$id a escala $s")
                val margen = maxOf(4, ref.iteraciones / 5)
                assertTrue(abs(e.iteraciones - ref.iteraciones) <= margen, "$id a escala $s: ${e.iteraciones} frente a ${ref.iteraciones}")
            }
        }
    }

    // ---------- lo que NO es un mínimo ----------

    @Test
    fun `una funcion no acotada inferiormente es un fallo en los cinco metodos, nunca un minimo`() {
        for (f in listOf(FuncionMultivariable { v -> -(v[0] * v[0] + v[1] * v[1]) }, FuncionMultivariable { v -> v[0] + 2.0 * v[1] })) {
            for ((id, m) in todos) {
                val r = m(f, doubleArrayOf(1.0, 1.0), OpcionesOptimizacion(maxIteraciones = 3000))
                val e = fallo(r)
                assertIs<ErrorNumerico.NoConverge>(e, "$id")
                assertTrue("acotada" in e.mensaje, "$id: ${e.mensaje}")
                assertNotNull((r as Resultado.Fallo).mejorParcial, "$id")
            }
        }
    }

    @Test
    fun `un punto de silla no se presenta como minimo`() {
        val silla = FuncionMultivariable { v -> v[0] * v[0] - v[1] * v[1] }
        val e = exito(NewtonHessiano.minimizar(silla, doubleArrayOf(0.0, 0.0)))
        assertEquals(TipoPunto.SILLA, e.valor.clasificacion)
        assertTrue(e.avisos.none { it.codigo == CodigoAviso.MINIMO_LOCAL_CANDIDATO })
        assertTrue(e.avisos.any { "silla" in it.mensaje })
        assertTrue(!e.comprobacion!!.superada)
        assertNull2(e.errorEstimado)
        val a = e.valor.autovalores!!
        assertEquals(-2.0, a[0], 1e-4); assertEquals(2.0, a[1], 1e-4)
        // un máximo: el gradiente es 0 pero es lo contrario de un mínimo
        val max = exito(Bfgs.minimizar(FuncionMultivariable { v -> -(v[0] * v[0]) - v[1] * v[1] }, doubleArrayOf(0.0, 0.0)))
        assertEquals(TipoPunto.MAXIMO_LOCAL, max.valor.clasificacion)
        assertTrue(max.avisos.none { it.codigo == CodigoAviso.MINIMO_LOCAL_CANDIDATO })
    }

    private fun assertNull2(x: Any?) = assertTrue(x == null, "se esperaba null y es $x")

    @Test
    fun `con dos minimos locales se queda en el que le toca y solo promete un minimo local candidato`() {
        val dosPozos = FuncionMultivariable { v -> (v[0] * v[0] - 1.0).let { it * it } + 0.3 * v[0] + v[1] * v[1] }
        for (id in listOf(MetodoId.OPT_GRADIENTE, MetodoId.OPT_NEWTON, MetodoId.OPT_BFGS)) {
            val e = exito(todos.first { it.first == id }.second(dosPozos, doubleArrayOf(1.2, 0.5), op))
            assertTrue(e.valor.x[0] in 0.8..1.0, "$id se queda en el pozo de la derecha: x = ${e.valor.x[0]}")
            for (a in e.avisos) assertTrue("es el mínimo global" !in a.mensaje && "óptimo global" !in a.mensaje, a.mensaje)
            assertTrue(e.avisos.any { "no se garantiza" in it.mensaje && "global" in it.mensaje }, "$id debe decir que no se garantiza que sea el global")
        }
        // y el otro pozo, más profundo, si se empieza a la izquierda
        assertTrue(exito(Bfgs.minimizar(dosPozos, doubleArrayOf(-1.2, 0.5))).valor.x[0] < -0.9)
    }

    // ---------- funciones con huecos, errores y límites ----------

    @Test
    fun `donde f no esta definida se trata como infinito y los metodos no salen del dominio`() {
        val f = FuncionMultivariable { v -> v[0] - ln(v[0]) + v[1] * v[1] }
        for ((id, m) in todos) {
            val e = exito(m(f, doubleArrayOf(3.0, 1.0), op))
            assertEquals(1.0, e.valor.x[0], 1e-4, "$id")
            assertTrue(abs(e.valor.x[1]) < 1e-3, "$id")
        }
    }

    @Test
    fun `los datos que no valen son errores tipados y agotar las iteraciones es un fallo con la ultima aproximacion`() {
        val f = rosenbrock()
        for ((id, m) in todos) {
            assertIs<ErrorNumerico.ParametroInvalido>(fallo(m(f, doubleArrayOf(1.0, Double.NaN), OpcionesOptimizacion())), "$id NaN")
            assertIs<ErrorNumerico.ParametroInvalido>(fallo(m(f, DoubleArray(0), OpcionesOptimizacion())), "$id vacío")
            assertIs<ErrorNumerico.FuncionNoDefinida>(fallo(m(FuncionMultivariable { sqrt(it[0]) + it[1] }, doubleArrayOf(-1.0, 0.0), OpcionesOptimizacion())), "$id indefinida")
            for (t in listOf(0.0, -1e-3, 1.0, 1e-20, Double.NaN)) assertIs<ErrorNumerico.ParametroInvalido>(fallo(m(f, doubleArrayOf(-1.2, 1.0), OpcionesOptimizacion(tolerancia = t))), "$id tol $t")
            assertIs<ErrorNumerico.ParametroInvalido>(fallo(m(f, doubleArrayOf(-1.2, 1.0), OpcionesOptimizacion(maxIteraciones = 0))), "$id iter")
            val corto = m(f, doubleArrayOf(-1.2, 1.0), OpcionesOptimizacion(maxIteraciones = 2))
            assertIs<ErrorNumerico.NoConverge>(fallo(corto), "$id")
            assertNotNull((corto as Resultado.Fallo).mejorParcial, "$id")
        }
    }

    // ---------- diagnóstico por la hessiana ----------

    @Test
    fun `el diagnostico clasifica minimo, silla, maximo y semidefinida con los autovalores de la hessiana`() {
        val ros = assertNotNull(Diagnostico.clasificar(rosenbrock(), doubleArrayOf(1.0, 1.0)))
        assertEquals(TipoPunto.MINIMO_LOCAL, ros.tipo)
        assertEquals(0.3994, ros.autovalores[0], 1e-3); assertEquals(1001.6, ros.autovalores[1], 0.1)
        assertTrue(ros.normaGradiente < 1e-6)
        assertEquals(TipoPunto.SILLA, assertNotNull(Diagnostico.clasificar(FuncionMultivariable { it[0] * it[0] - it[1] * it[1] }, doubleArrayOf(0.0, 0.0))).tipo)
        assertEquals(TipoPunto.MAXIMO_LOCAL, assertNotNull(Diagnostico.clasificar(FuncionMultivariable { -it[0] * it[0] }, doubleArrayOf(0.0))).tipo)
        assertEquals(TipoPunto.INDETERMINADO, assertNotNull(Diagnostico.clasificar(FuncionMultivariable { it[0] * it[0] * it[0] * it[0] }, doubleArrayOf(0.0))).tipo, "x⁴ en 0: hessiana 0, no se puede decidir")
        // la clasificación no cambia con la escala de f
        CasosDeEscala.paraCadaEscala { s -> assertEquals(TipoPunto.MINIMO_LOCAL, assertNotNull(Diagnostico.clasificar(rosenbrock(s), doubleArrayOf(1.0, 1.0))).tipo, "escala $s") }
    }

    // ---------- comparación ----------

    @Test
    fun `comparar los cinco metodos los pone en filas con el mismo minimo y los fallos con su motivo`() {
        val c = assertIs<Resultado.Exito<ComparacionOptimizacion>>(CompararOptimizacion.de(rosenbrock(), doubleArrayOf(-1.2, 1.0), op)).valor.comparacion
        assertEquals(listOf(MetodoId.OPT_GRADIENTE, MetodoId.OPT_NEWTON, MetodoId.OPT_BFGS, MetodoId.OPT_NELDER_MEAD, MetodoId.OPT_COORDENADAS), c.filas.map { it.metodo })
        assertTrue(c.filas.all { it.exito && (it.discrepancia ?: 1.0) < 1e-3 }, c.filas.map { it.mensaje to it.discrepancia }.toString())
        val ilimitada = CompararOptimizacion.de(FuncionMultivariable { -it[0] * it[0] }, doubleArrayOf(1.0), OpcionesOptimizacion(maxIteraciones = 500))
        assertIs<ErrorNumerico.ProblemaIncompatible>(fallo(ilimitada))
    }
}
