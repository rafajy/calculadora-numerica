package es.rafael.calcnumerica.core.opt

import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.deriv.FuncionMultivariable
import es.rafael.calcnumerica.core.plot.GraficosOpt
import es.rafael.calcnumerica.core.plot.Polilinea
import es.rafael.calcnumerica.core.plot.Puntos
import es.rafael.calcnumerica.core.testutil.CasosDeEscala
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** Multinicio, frente de Pareto, clasificación de puntos estacionarios, sensibilidad paramétrica y trayectorias (SPEC §11). */
class OptimizacionAnalisisTest {
    private fun fm(c: (DoubleArray) -> Double) = FuncionMultivariable { c(it) }

    private val himmelblau = fm { (it[0] * it[0] + it[1] - 11.0).let { a -> a * a } + (it[0] + it[1] * it[1] - 7.0).let { b -> b * b } }

    private val minimosHimmelblau = listOf(3.0 to 2.0, -2.805118 to 3.131312, -3.779310 to -3.283186, 3.584428 to -1.848126)

    // ---------- multinicio ----------

    @Test
    fun `el multinicio encuentra los cuatro minimos de Himmelblau con f igual 0 y no afirma que el mejor sea el global`() {
        val r = assertIs<Resultado.Exito<ResultadoMultinicio>>(Multinicio.minimizar(himmelblau, doubleArrayOf(-5.0, -5.0), doubleArrayOf(5.0, 5.0), OpcionesMultinicio(arranques = 40, semilla = 3L)))
        val m = r.valor.minimos
        assertEquals(4, m.size, m.joinToString { "(${it.x.toList()}, f=${it.fx}, ${it.veces})" })
        for ((a, b) in minimosHimmelblau) {
            assertTrue(m.any { abs(it.x[0] - a) < 1e-4 && abs(it.x[1] - b) < 1e-4 }, "falta ($a, $b)")
        }
        assertTrue(m.all { it.fx < 1e-9 && it.clasificacion == TipoPunto.MINIMO_LOCAL })
        assertEquals(40, m.sumOf { it.veces } + r.valor.otros + r.valor.fallidos)
        assertEquals(MetodoId.OPT_MULTINICIO, r.metodo)
        assertTrue(r.avisos.any { it.codigo == CodigoAviso.MINIMO_LOCAL_CANDIDATO && "no se garantiza" in it.mensaje && "global" in it.mensaje }, r.avisos.toString())
        for (a in r.avisos) assertTrue("es el mínimo global" !in a.mensaje && "óptimo global" !in a.mensaje, a.mensaje)
        assertTrue(r.comprobacion!!.superada)
    }

    @Test
    fun `la misma semilla da los mismos arranques y los datos que no valen son errores tipados`() {
        val a = assertIs<Resultado.Exito<ResultadoMultinicio>>(Multinicio.minimizar(himmelblau, doubleArrayOf(-5.0, -5.0), doubleArrayOf(5.0, 5.0), OpcionesMultinicio(arranques = 12, semilla = 7L))).valor
        val b = assertIs<Resultado.Exito<ResultadoMultinicio>>(Multinicio.minimizar(himmelblau, doubleArrayOf(-5.0, -5.0), doubleArrayOf(5.0, 5.0), OpcionesMultinicio(arranques = 12, semilla = 7L))).valor
        assertEquals(a.minimos.map { it.veces }, b.minimos.map { it.veces })
        assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(Multinicio.minimizar(himmelblau, doubleArrayOf(-5.0), doubleArrayOf(5.0, 5.0))).error)
        assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(Multinicio.minimizar(himmelblau, doubleArrayOf(1.0, -5.0), doubleArrayOf(0.0, 5.0))).error)
        assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(Multinicio.minimizar(himmelblau, doubleArrayOf(-5.0, -5.0), doubleArrayOf(5.0, Double.POSITIVE_INFINITY))).error)
        assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(Multinicio.minimizar(himmelblau, doubleArrayOf(-5.0, -5.0), doubleArrayOf(5.0, 5.0), OpcionesMultinicio(arranques = 0))).error)
        // una función no acotada: ningún mínimo
        assertIs<ErrorNumerico.NoConverge>(assertIs<Resultado.Fallo>(Multinicio.minimizar(fm { -it[0] * it[0] }, doubleArrayOf(-1.0), doubleArrayOf(1.0), OpcionesMultinicio(arranques = 5))).error)
    }

    // ---------- frente de Pareto ----------

    @Test
    fun `suma ponderada de x2 y x menos 2 al cuadrado da x igual 2 por 1 menos w y la epsilon restriccion cae en el mismo frente`() {
        val f1 = fm { it[0] * it[0] }
        val f2 = fm { (it[0] - 2.0) * (it[0] - 2.0) }
        val sp = assertIs<Resultado.Exito<FrenteDePareto>>(Pareto.sumaPonderada(f1, f2, doubleArrayOf(1.0), OpcionesPareto(puntos = 11))).valor
        assertEquals(11, sp.puntos.size)
        for (p in sp.puntos) {
            assertEquals(2.0 * (1.0 - p.parametro), p.x[0], 1e-5, "w = ${p.parametro}")
            assertEquals(2.0, sqrt(p.f1) + sqrt(p.f2), 1e-5)
        }
        val ep = assertIs<Resultado.Exito<FrenteDePareto>>(Pareto.epsilonRestriccion(f1, f2, doubleArrayOf(1.0), OpcionesPareto(puntos = 11))).valor
        assertTrue(ep.puntos.size >= 10)
        for (p in ep.puntos) assertEquals(2.0, sqrt(p.f1) + sqrt(p.f2), 1e-4, "ε = ${p.parametro}: f₁ = ${p.f1}, f₂ = ${p.f2}")
        // el frente está ordenado por f₁ y ningún punto domina a otro
        for (fr in listOf(sp, ep)) {
            assertTrue(fr.puntos.zipWithNext().all { (a, b) -> a.f1 <= b.f1 + 1e-12 && a.f2 >= b.f2 - 1e-12 })
        }
        assertEquals(MetodoId.OPT_PARETO_PONDERADA, (Pareto.sumaPonderada(f1, f2, doubleArrayOf(1.0)) as Resultado.Exito).metodo)
    }

    @Test
    fun `el frente de dos objetivos en el plano es el segmento entre los dos minimos y no depende de la escala de los objetivos`() {
        CasosDeEscala.paraCadaEscala { s ->
            val f1 = fm { s * ((it[0] - 1.0) * (it[0] - 1.0) + it[1] * it[1]) }
            val f2 = fm { (it[0] + 1.0) * (it[0] + 1.0) + it[1] * it[1] }
            for (r in listOf(Pareto.sumaPonderada(f1, f2, doubleArrayOf(0.0, 1.0)), Pareto.epsilonRestriccion(f1, f2, doubleArrayOf(0.0, 1.0)))) {
                val fr = assertIs<Resultado.Exito<FrenteDePareto>>(r, r.toString()).valor
                for (p in fr.puntos) {
                    assertTrue(abs(p.x[1]) < 1e-4 && p.x[0] in -1.0001..1.0001, "escala $s: ${p.x.toList()}")
                }
                assertTrue(fr.puntos.first().x[0] > 0.99 && fr.puntos.last().x[0] < -0.99, "va de un extremo al otro (escala $s)")
            }
        }
    }

    // ---------- clasificación ----------

    @Test
    fun `x2 menos y2 en el origen es silla, pero sobre la recta y igual 0 es un minimo`() {
        val f = fm { it[0] * it[0] - it[1] * it[1] }
        val libre = assertIs<Resultado.Exito<ResultadoClasificacion>>(ClasificarEstacionario.sinRestricciones(f, doubleArrayOf(0.0, 0.0))).valor
        assertEquals(TipoPunto.SILLA, libre.tipo)
        assertTrue(libre.estacionario)
        assertEquals(-2.0, libre.autovalores[0], 1e-4); assertEquals(2.0, libre.autovalores[1], 1e-4)
        val conRecta = assertIs<Resultado.Exito<ResultadoClasificacion>>(ClasificarEstacionario.conRestricciones(ProblemaRestringido(f, igualdades = listOf(fm { it[1] })), doubleArrayOf(0.0, 0.0))).valor
        assertEquals(TipoPunto.MINIMO_LOCAL, conRecta.tipo)
        assertEquals(1, conRecta.autovalores.size, "el espacio tangente a y = 0 es la recta x")
        assertEquals(2.0, conRecta.autovalores[0], 1e-4)
    }

    @Test
    fun `en la circunferencia x mas y tiene un minimo en menos 1, menos 1 y un maximo en 1, 1 segun la hessiana reducida`() {
        val p = ProblemaRestringido(fm { it[0] + it[1] }, igualdades = listOf(fm { it[0] * it[0] + it[1] * it[1] - 2.0 }))
        val min = assertIs<Resultado.Exito<ResultadoClasificacion>>(ClasificarEstacionario.conRestricciones(p, doubleArrayOf(-1.0, -1.0))).valor
        val max = assertIs<Resultado.Exito<ResultadoClasificacion>>(ClasificarEstacionario.conRestricciones(p, doubleArrayOf(1.0, 1.0))).valor
        assertEquals(TipoPunto.MINIMO_LOCAL, min.tipo)
        assertEquals(TipoPunto.MAXIMO_LOCAL, max.tipo)
        assertTrue(min.estacionario && max.estacionario, "los dos son puntos KKT (λ de signo libre en una igualdad)")
    }

    @Test
    fun `un punto que no es estacionario se dice y no se clasifica como minimo`() {
        val r = assertIs<Resultado.Exito<ResultadoClasificacion>>(ClasificarEstacionario.sinRestricciones(fm { it[0] * it[0] + it[1] * it[1] }, doubleArrayOf(1.0, 0.0)))
        assertTrue(!r.valor.estacionario)
        assertTrue(!r.comprobacion!!.superada)
        assertTrue(r.avisos.any { "no es un punto estacionario" in it.mensaje }, r.avisos.toString())
        val rr = assertIs<Resultado.Exito<ResultadoClasificacion>>(ClasificarEstacionario.conRestricciones(ProblemaRestringido(fm { it[0] * it[0] + it[1] * it[1] }, igualdades = listOf(fm { it[0] + it[1] - 1.0 })), doubleArrayOf(1.0, 0.0)))
        assertTrue(!rr.valor.estacionario)
    }

    // ---------- sensibilidad paramétrica ----------

    @Test
    fun `la sensibilidad de x menos p al cuadrado mas p2 da x igual p, f igual p2 y df dp igual 2p`() {
        val f = FuncionParametrica { x, p -> (x[0] - p) * (x[0] - p) + p * p }
        val r = assertIs<Resultado.Exito<ResultadoSensibilidad>>(SensibilidadParametrica.barrer(f, doubleArrayOf(0.0), -1.0, 1.0, OpcionesSensibilidad(puntos = 21))).valor
        assertEquals(21, r.puntos.size)
        for (q in r.puntos) {
            assertEquals(q.p, q.x[0], 1e-5)
            assertEquals(q.p * q.p, q.fx, 1e-9)
            assertEquals(2.0 * q.p, q.derivada, 1e-5, "teorema de la envolvente en p = ${q.p}")
        }
        assertTrue(r.saltos.isEmpty())
    }

    @Test
    fun `si el minimo cambia de pozo al variar p se avisa del salto`() {
        // dos pozos en x = ±1 inclinados por p: el mínimo global pasa de x ≈ 1 a x ≈ −1 cuando p cambia de signo; empezando en el pozo derecho, el seguimiento
        // se queda en él mientras exista y salta cuando desaparece (p grande)
        val f = FuncionParametrica { x, p -> (x[0] * x[0] - 1.0).let { it * it } + p * x[0] }
        val r = assertIs<Resultado.Exito<ResultadoSensibilidad>>(SensibilidadParametrica.barrer(f, doubleArrayOf(1.0), 0.0, 3.0, OpcionesSensibilidad(puntos = 31))).valor
        assertTrue(r.saltos.isNotEmpty(), "el pozo derecho desaparece para p > 4/(3√3) ≈ 0,77")
        val e = SensibilidadParametrica.barrer(f, doubleArrayOf(1.0), 0.0, 3.0, OpcionesSensibilidad(puntos = 31)) as Resultado.Exito
        assertTrue(e.avisos.any { "salta" in it.mensaje })
        assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(SensibilidadParametrica.barrer(f, doubleArrayOf(1.0), 1.0, 1.0)).error)
    }

    // ---------- trayectoria y gráficos ----------

    @Test
    fun `cada metodo guarda su trayectoria que empieza en x0 y acaba en la solucion`() {
        val ros = fm { 100.0 * (it[1] - it[0] * it[0]).let { a -> a * a } + (1.0 - it[0]).let { b -> b * b } }
        for (r in listOf(Gradiente.minimizar(ros, doubleArrayOf(-1.2, 1.0), OpcionesOptimizacion(maxIteraciones = 5000)), NewtonHessiano.minimizar(ros, doubleArrayOf(-1.2, 1.0)), Bfgs.minimizar(ros, doubleArrayOf(-1.2, 1.0)), NelderMead.minimizar(ros, doubleArrayOf(-1.2, 1.0), OpcionesOptimizacion(maxIteraciones = 5000)), Coordenadas.minimizar(ros, doubleArrayOf(-1.2, 1.0), OpcionesOptimizacion(maxIteraciones = 5000)))) {
            val e = assertIs<Resultado.Exito<ResultadoOptimizacion>>(r)
            val t = e.valor.trayectoria
            assertTrue(t.size >= 3, "${e.metodo}: ${t.size} puntos")
            assertEquals(-1.2, t.first()[0], 1e-12); assertEquals(1.0, t.first()[1], 1e-12)
            assertEquals(e.valor.x[0], t.last()[0], 1e-12)
        }
        val sqp = assertIs<Resultado.Exito<ResultadoRestringido>>(Sqp.minimizar(ProblemaRestringido(fm { it[0] * it[0] + it[1] * it[1] }, igualdades = listOf(fm { it[0] + it[1] - 1.0 })), doubleArrayOf(2.0, -1.0)))
        assertTrue(sqp.valor.trayectoria.size >= 2)
    }

    @Test
    fun `la escena de curvas de nivel con trayectoria tiene las curvas, el camino, el inicio, el final y las restricciones`() {
        val ros = { x: Double, y: Double -> 100.0 * (y - x * x) * (y - x * x) + (1.0 - x) * (1.0 - x) }
        val camino = listOf(doubleArrayOf(-1.2, 1.0), doubleArrayOf(-1.0, 1.1), doubleArrayOf(0.5, 0.3), doubleArrayOf(1.0, 1.0))
        val escena = GraficosOpt.curvasConTrayectoria(ros, camino, restricciones = listOf { x, y -> x + y - 1.0 })
        val polis = escena.primitivas.filterIsInstance<Polilinea>()
        assertTrue(polis.size >= 4, "curvas de nivel, la restricción y el camino: ${polis.size}")
        assertTrue(polis.any { p -> p.xs.size == camino.size && p.xs[0] == -1.2 }, "el camino es una polilínea con los puntos de la trayectoria")
        val puntos = escena.primitivas.filterIsInstance<Puntos>()
        assertTrue(puntos.any { p -> p.xs.any { it == -1.2 } } && puntos.any { p -> p.xs.any { it == 1.0 } }, "inicio y final marcados")
        val v = escena.vista()
        assertTrue(v.xMin <= -1.2 && v.xMax >= 1.0 && v.yMin <= 0.3 && v.yMax >= 1.1, "la vista abarca la trayectoria: $v")
        val frente = GraficosOpt.frentePareto(listOf(0.0 to 4.0, 1.0 to 1.0, 4.0 to 0.0))
        assertTrue(frente.primitivas.any { it is Puntos } && frente.primitivas.any { it is Polilinea })
    }
}
