package es.rafael.calcnumerica.core.sparse

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Rng
import es.rafael.calcnumerica.core.linalg.SolucionSistema
import es.rafael.calcnumerica.core.testutil.CasosDeEscala
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** PCG, MINRES, GMRES(m) y BiCGSTAB con los precondicionadores Jacobi, ILU(0) e IC(0) (SPEC §10): siempre se comprueba el residuo VERDADERO. */
class KrylovDispersosTest {
    private fun csr(c: Construccion): Csr = assertNotNull(c.csr, c.error?.mensaje)

    private fun exito(r: Resultado<SolucionSistema>): Resultado.Exito<SolucionSistema> = assertIs<Resultado.Exito<SolucionSistema>>(r, r.toString())

    private fun fallo(r: Resultado<*>): ErrorNumerico = assertIs<Resultado.Fallo>(r, r.toString()).error

    private fun resolver(metodo: MetodoId, a: Csr, b: DoubleArray, op: OpcionesDispersas): Resultado<SolucionSistema> = when (metodo) {
        MetodoId.SPARSE_PCG -> Pcg.resolver(a, b, op)
        MetodoId.SPARSE_MINRES -> Minres.resolver(a, b, op)
        MetodoId.SPARSE_GMRES -> Gmres.resolver(a, b, op)
        MetodoId.SPARSE_BICGSTAB -> BiCgStab.resolver(a, b, op)
        else -> error("$metodo")
    }

    /** El error hacia atrás calculado aparte con la matriz densa, sin fiarse del método. */
    private fun etaDenso(a: Csr, x: DoubleArray, b: DoubleArray): Double {
        val d = a.aDensa()
        var r = 0.0
        var an = 0.0
        for (i in 0 until a.filas) {
            var s = b[i]
            var fila = 0.0
            for (j in 0 until a.columnas) { s -= d[i, j] * x[j]; fila += abs(d[i, j]) }
            r = max(r, abs(s)); an = max(an, fila)
        }
        return r / (an * x.maxOf { abs(it) } + b.maxOf { abs(it) })
    }

    private fun errorRel(x: DoubleArray, ref: DoubleArray): Double = x.indices.maxOf { abs(x[it] - ref[it]) } / ref.maxOf { abs(it) }

    /** La solución fabricada: componentes pseudoaleatorias con semilla (una combinación de pocos autovectores se resolvería en pocos pasos y no probaría nada). */
    private fun solucionPoisson1D(n: Int) = Rng(7L).let { r -> DoubleArray(n) { 1.0 + r.siguienteDouble(-1.0, 1.0) } }

    private fun solucionPoisson2D(m: Int) = Rng(9L).let { r -> DoubleArray(m * m) { 1.0 + r.siguienteDouble(-1.0, 1.0) } }

    private val op = OpcionesDispersas(tolerancia = 1e-12, maxIteraciones = 5000)

    // ---------- Poisson con solución fabricada ----------

    @Test
    fun `Poisson 1D con solucion fabricada la resuelven los cuatro metodos y el error hacia atras verdadero cumple la tolerancia`() {
        val n = 100
        val a = csr(Dispersas.poisson1D(n))
        val xs = solucionPoisson1D(n)
        val b = a.multiplicar(xs)
        for (m in listOf(MetodoId.SPARSE_PCG, MetodoId.SPARSE_MINRES, MetodoId.SPARSE_GMRES, MetodoId.SPARSE_BICGSTAB)) {
            for (tipo in TipoPrecondicionador.entries) {
                val o = OpcionesDispersas(tolerancia = 1e-12, maxIteraciones = 5000, reinicio = n, precondicionador = tipo)
                val r = resolver(m, a, b, o)
                if (r is Resultado.Fallo) {
                    // lo único admisible es que el precondicionador no valga para ese método (ILU(0) no es simétrico: PCG y MINRES lo rechazan)
                    assertTrue(tipo == TipoPrecondicionador.ILU0 && (m == MetodoId.SPARSE_PCG || m == MetodoId.SPARSE_MINRES), "$m con $tipo: ${r.error.mensaje}")
                    continue
                }
                val x = (r as Resultado.Exito).valor.x.aArray()
                assertTrue(etaDenso(a, x, b) <= 1e-12 * 1.001, "$m con $tipo: η = ${etaDenso(a, x, b)}")
                assertTrue(errorRel(x, xs) < 1e-7, "$m con $tipo: error ${errorRel(x, xs)}")
                assertEquals(m, r.metodo)
                assertIs<CriterioParada.ResiduoPequeno>(r.criterioParada)
                assertTrue(r.comprobacion!!.superada && r.evaluaciones > 0 && r.traza != null)
            }
        }
    }

    @Test
    fun `Poisson 2D, IC(0) reduce las iteraciones del gradiente conjugado y Jacobi no cambia nada porque la diagonal es constante`() {
        val m = 30
        val a = csr(Dispersas.poisson2D(m))
        val xs = solucionPoisson2D(m)
        val b = a.multiplicar(xs)
        fun pasos(t: TipoPrecondicionador) = exito(Pcg.resolver(a, b, OpcionesDispersas(tolerancia = 1e-10, maxIteraciones = 2000, precondicionador = t))).also {
            assertTrue(errorRel(it.valor.x.aArray(), xs) < 1e-7, "$t")
        }.iteraciones
        val ninguno = pasos(TipoPrecondicionador.NINGUNO)
        val jacobi = pasos(TipoPrecondicionador.JACOBI)
        val ic0 = pasos(TipoPrecondicionador.IC0)
        assertTrue(abs(ninguno - jacobi) <= 1, "sin: $ninguno, Jacobi: $jacobi")
        assertTrue(ic0 * 10 < ninguno * 6, "IC(0): $ic0 frente a $ninguno")
    }

    @Test
    fun `con IC(0) en una tridiagonal SPD el gradiente conjugado acaba en un paso y con ILU(0) GMRES y BiCGSTAB tambien`() {
        val spd = csr(Dispersas.poisson1D(500))
        val bs = spd.multiplicar(solucionPoisson1D(500))
        assertTrue(exito(Pcg.resolver(spd, bs, OpcionesDispersas(precondicionador = TipoPrecondicionador.IC0))).iteraciones <= 2)
        val no = csr(Dispersas.convDifusion(500, 0.5))
        val bn = no.multiplicar(DoubleArray(500) { 1.0 })
        assertTrue(exito(Gmres.resolver(no, bn, OpcionesDispersas(precondicionador = TipoPrecondicionador.ILU0))).iteraciones <= 2)
        assertTrue(exito(BiCgStab.resolver(no, bn, OpcionesDispersas(precondicionador = TipoPrecondicionador.ILU0))).iteraciones <= 2)
    }

    // ---------- simétrica indefinida y no simétrica ----------

    @Test
    fun `MINRES resuelve una simetrica indefinida y el gradiente conjugado, o falla o cumple el residuo verdadero`() {
        val n = 30
        val base = csr(Dispersas.poisson1D(n))
        val shift = csr(Dispersas.tridiagonal(n, -1.0, 2.0 - 1.2, -1.0)) // Poisson − 1,2·I: autovalores de los dos signos
        assertTrue(base.esSimetrica(1e-12) && shift.esSimetrica(1e-12))
        val xs = DoubleArray(n) { 1.0 + it % 3 }
        val b = shift.multiplicar(xs)
        val r = exito(Minres.resolver(shift, b, OpcionesDispersas(tolerancia = 1e-12, maxIteraciones = 500)))
        assertTrue(etaDenso(shift, r.valor.x.aArray(), b) <= 1e-12 * 1.001)
        assertTrue(errorRel(r.valor.x.aArray(), xs) < 1e-8)
        assertTrue(r.iteraciones <= n + 5, "MINRES termina en ≤ n pasos: ${r.iteraciones}")
        when (val c = Pcg.resolver(shift, b, OpcionesDispersas(tolerancia = 1e-12, maxIteraciones = 500))) {
            is Resultado.Exito -> assertTrue(etaDenso(shift, c.valor.x.aArray(), b) <= 1e-12 * 1.001, "no inventa un residuo")
            is Resultado.Fallo -> assertTrue(c.error is ErrorNumerico.RupturaMetodo || c.error is ErrorNumerico.NoConverge || c.error is ErrorNumerico.NoSPD, c.error.mensaje)
        }
    }

    @Test
    fun `convection-difusion no simetrica la resuelven GMRES con reinicio y BiCGSTAB y la rechazan PCG y MINRES`() {
        val n = 200
        val a = csr(Dispersas.convDifusion(n, 0.5))
        val xs = DoubleArray(n) { 1.0 + sin(it * 0.1) }
        val b = a.multiplicar(xs)
        val o = OpcionesDispersas(tolerancia = 1e-10, maxIteraciones = 20_000, reinicio = 20)
        for (r in listOf(Gmres.resolver(a, b, o), BiCgStab.resolver(a, b, o), Gmres.resolver(a, b, OpcionesDispersas(1e-10, 20_000, 20, precondicionador = TipoPrecondicionador.JACOBI)))) {
            val x = exito(r).valor.x.aArray()
            assertTrue(etaDenso(a, x, b) <= 1e-10 * 1.001)
            assertTrue(errorRel(x, xs) < 1e-6)
        }
        assertIs<ErrorNumerico.NoSPD>(fallo(Pcg.resolver(a, b, o)))
        assertIs<ErrorNumerico.ProblemaIncompatible>(fallo(Minres.resolver(a, b, o)))
    }

    @Test
    fun `GMRES sin reinicio termina en como mucho n pasos`() {
        val n = 40
        val a = csr(Dispersas.convDifusion(n, 0.8))
        val b = a.multiplicar(DoubleArray(n) { it + 1.0 })
        val r = exito(Gmres.resolver(a, b, OpcionesDispersas(tolerancia = 1e-10, maxIteraciones = 500, reinicio = n)))
        assertTrue(r.iteraciones <= n, "${r.iteraciones}")
    }

    // ---------- rupturas y errores tipados ----------

    @Test
    fun `una direccion de curvatura negativa es una ruptura del gradiente conjugado y BiCGSTAB se rompe con una antisimetrica`() {
        val indef = csr(Coo(2, 2, intArrayOf(0, 1), intArrayOf(1, 0), doubleArrayOf(1.0, 1.0)).aCsr())
        assertIs<ErrorNumerico.RupturaMetodo>(fallo(Pcg.resolver(indef, doubleArrayOf(1.0, -1.0), OpcionesDispersas())))
        val antisim = csr(Coo(2, 2, intArrayOf(0, 1), intArrayOf(1, 0), doubleArrayOf(1.0, -1.0)).aCsr())
        assertIs<ErrorNumerico.RupturaMetodo>(fallo(BiCgStab.resolver(antisim, doubleArrayOf(1.0, 0.0), OpcionesDispersas())))
    }

    @Test
    fun `agotar las iteraciones es un fallo con la ultima aproximacion y los parametros mal puestos son errores tipados`() {
        val a = csr(Dispersas.poisson2D(20))
        val b = DoubleArray(400) { 1.0 }
        val r = Pcg.resolver(a, b, OpcionesDispersas(maxIteraciones = 3))
        assertIs<ErrorNumerico.NoConverge>(fallo(r))
        assertNotNull((r as Resultado.Fallo).mejorParcial)
        assertIs<ErrorNumerico.ParametroInvalido>(fallo(Pcg.resolver(a, b, OpcionesDispersas(tolerancia = 1e-17))))
        assertIs<ErrorNumerico.ParametroInvalido>(fallo(Pcg.resolver(a, b, OpcionesDispersas(maxIteraciones = 0))))
        assertIs<ErrorNumerico.ParametroInvalido>(fallo(Gmres.resolver(a, b, OpcionesDispersas(reinicio = 0))))
        assertIs<ErrorNumerico.ProblemaIncompatible>(fallo(Pcg.resolver(a, DoubleArray(3), OpcionesDispersas())))
        assertIs<ErrorNumerico.ProblemaIncompatible>(fallo(Pcg.resolver(a, b, OpcionesDispersas(x0 = DoubleArray(5)))))
        assertIs<ErrorNumerico.ParametroInvalido>(fallo(Pcg.resolver(a, DoubleArray(400) { Double.NaN }, OpcionesDispersas())))
        val rect = csr(Coo(2, 3, intArrayOf(0), intArrayOf(0), doubleArrayOf(1.0)).aCsr())
        assertIs<ErrorNumerico.ProblemaIncompatible>(fallo(Gmres.resolver(rect, DoubleArray(2) { 1.0 }, OpcionesDispersas())))
        // IC(0) en una no simétrica y el precondicionador ILU(0) con PCG/MINRES
        val no = csr(Dispersas.convDifusion(10, 0.5))
        assertIs<ErrorNumerico.NoSPD>(fallo(Gmres.resolver(no, DoubleArray(10) { 1.0 }, OpcionesDispersas(precondicionador = TipoPrecondicionador.IC0))))
        assertIs<ErrorNumerico.ProblemaIncompatible>(fallo(Pcg.resolver(csr(Dispersas.poisson1D(10)), DoubleArray(10) { 1.0 }, OpcionesDispersas(precondicionador = TipoPrecondicionador.ILU0))))
    }

    @Test
    fun `b nulo da x nulo exacto`() {
        val r = exito(Pcg.resolver(csr(Dispersas.poisson1D(10)), DoubleArray(10), OpcionesDispersas()))
        assertEquals(0, r.iteraciones)
        assertTrue(r.valor.x.aArray().all { it == 0.0 })
        assertEquals(CriterioParada.Exacto, r.criterioParada)
    }

    // ---------- escala, memoria y reinicio de la deriva ----------

    @Test
    fun `el numero de pasos no depende de la escala de A y b`() {
        val a0 = csr(Dispersas.poisson2D(15))
        val xs = solucionPoisson2D(15)
        val base = exito(Pcg.resolver(a0, a0.multiplicar(xs), OpcionesDispersas(tolerancia = 1e-10))).iteraciones
        CasosDeEscala.paraCadaEscala { s ->
            val a = Csr(a0.filas, a0.columnas, a0.ptrFila, a0.colInd, a0.valores.map { it * s }.toDoubleArray())
            for (m in listOf(MetodoId.SPARSE_PCG, MetodoId.SPARSE_MINRES, MetodoId.SPARSE_GMRES, MetodoId.SPARSE_BICGSTAB)) {
                val r = exito(resolver(m, a, a.multiplicar(xs), OpcionesDispersas(tolerancia = 1e-10, maxIteraciones = 5000, reinicio = 100)))
                assertTrue(errorRel(r.valor.x.aArray(), xs) < 1e-6, "$m a escala $s")
                if (m == MetodoId.SPARSE_PCG) assertTrue(abs(r.iteraciones - base) <= 1, "escala $s: ${r.iteraciones} frente a $base")
            }
        }
    }

    @Test
    fun `un sistema de 300 mil incognitas cabe en memoria y se resuelve con IC(0) y el gradiente conjugado`() {
        val n = 300_000
        val a = csr(Dispersas.poisson1D(n))
        val b = DoubleArray(n) { 1.0 }
        val r = exito(Pcg.resolver(a, b, OpcionesDispersas(tolerancia = 1e-10, precondicionador = TipoPrecondicionador.IC0)))
        assertTrue(r.iteraciones <= 2)
        // la solución exacta de A·x = 1 (−x'' = 1 discreto) es x_i = i(n + 1 − i)/2, con i desde 1
        val x = r.valor.x
        assertEquals(n / 2.0, x[0], 1e-3 * n / 2.0)
        val k = n / 2
        val esperado = k.toDouble() * (n + 1 - k) / 2.0
        assertEquals(esperado, x[k - 1], 1e-3 * esperado)
    }

    @Test
    fun `GMRES con demasiadas direcciones de Krylov para la memoria se rechaza con un error tipado`() {
        val a = csr(Dispersas.poisson1D(300_000))
        val e = runCatching { Gmres.resolver(a, DoubleArray(300_000) { 1.0 }, OpcionesDispersas(reinicio = 50)) }.exceptionOrNull()
        assertIs<es.rafael.calcnumerica.core.common.InterrupcionCalculo>(e)
        assertIs<ErrorNumerico.MemoriaInsuficiente>(e.error)
    }

    // ---------- comparaciones ----------

    @Test
    fun `comparar metodos y precondicionadores pone cada combinacion en su fila con su motivo si no se aplica`() {
        val a = csr(Dispersas.poisson1D(60))
        val b = a.multiplicar(solucionPoisson1D(60))
        val o = OpcionesDispersas(tolerancia = 1e-10, maxIteraciones = 5000, reinicio = 60)
        val metodos = assertIs<Resultado.Exito<ComparacionDispersos>>(CompararDispersos.metodos(a, b, o)).valor
        assertEquals(listOf(MetodoId.SPARSE_PCG, MetodoId.SPARSE_MINRES, MetodoId.SPARSE_GMRES, MetodoId.SPARSE_BICGSTAB), metodos.comparacion.filas.map { it.metodo })
        assertTrue(metodos.comparacion.filas.all { it.exito })
        val conIlu = assertIs<Resultado.Exito<ComparacionDispersos>>(CompararDispersos.metodos(a, b, OpcionesDispersas(1e-10, 5000, 60, precondicionador = TipoPrecondicionador.ILU0))).valor
        assertEquals(listOf(false, false, true, true), conIlu.comparacion.filas.map { it.exito })
        assertTrue(conIlu.comparacion.filas[0].mensaje!!.contains("simétrico"))
        val precs = assertIs<Resultado.Exito<ComparacionDispersos>>(CompararDispersos.precondicionadores(MetodoId.SPARSE_PCG, a, b, o)).valor
        assertEquals(TipoPrecondicionador.entries.toList(), precs.precondicionadores)
        assertEquals(listOf(true, true, false, true), precs.comparacion.filas.map { it.exito })
        assertEquals(60, (precs.comparacion.filas[0].resultado as Resultado.Exito).valor.x.tamano)
        assertTrue(precs.comparacion.filas.filter { it.exito }.all { (it.discrepancia ?: 1.0) < 1e-6 })
    }
}
