package es.rafael.calcnumerica.nativa

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.SumaCompensada
import es.rafael.calcnumerica.core.common.Trabajo
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.common.ejecutarProtegido
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.ode.TipoEquilibrio as V
import es.rafael.calcnumerica.core.expr.CompiladorReal
import es.rafael.calcnumerica.core.expr.Interprete
import es.rafael.calcnumerica.core.expr.ModoAngulo
import es.rafael.calcnumerica.core.testutil.ReferenciasFunciones
import es.rafael.calcnumerica.core.units.Magnitud as M
import es.rafael.calcnumerica.core.testutil.assertCercano
import es.rafael.calcnumerica.core.testutil.assertEnUlps
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * `:core` ejecutado en ART (móvil o emulador): las MISMAS referencias que en la JVM (riesgo R4 de PLAN.md).
 * Referencias de funciones elementales: tools/referencia/elementales.py (mpmath 1.4.1, correctamente redondeadas).
 */
@RunWith(AndroidJUnit4::class)
class CoreEnDispositivoTest {
    private val holgados = Limites(Long.MAX_VALUE, Long.MAX_VALUE, 1_000_000L)

    @Test
    fun funcionesElementalesAUnUlpDeLaReferencia() {
        val casos = listOf(
            Triple("sin(1)", 0.8414709848078965, Math.sin(1.0)),
            Triple("cos(1)", 0.5403023058681398, Math.cos(1.0)),
            Triple("tan(1)", 1.5574077246549023, Math.tan(1.0)),
            Triple("atan(1)", 0.7853981633974483, Math.atan(1.0)),
            Triple("exp(1)", 2.718281828459045, Math.exp(1.0)),
            Triple("exp(-20)", 2.061153622438558e-09, Math.exp(-20.0)),
            Triple("ln(2)", 0.6931471805599453, Math.log(2.0)),
            Triple("log10(3)", 0.47712125471966244, Math.log10(3.0)),
            Triple("pow(2, 0.5)", 1.4142135623730951, Math.pow(2.0, 0.5)),
            Triple("pow(10, -7.5)", 3.162277660168379e-08, Math.pow(10.0, -7.5)),
            Triple("sinh(1)", 1.1752011936438014, Math.sinh(1.0)),
            Triple("cbrt(2)", 1.2599210498948732, Math.cbrt(2.0)),
            Triple("sin(1e6)", -0.34999350217129294, Math.sin(1e6)),
        )
        for ((nombre, esperado, real) in casos) {
            Log.i("CoreEnDispositivo", "$nombre: ART=$real referencia=$esperado distancia=${(real - esperado) / Math.ulp(esperado)} ulp")
            assertEnUlps(esperado, real, maxUlps = 1, mensaje = nombre)
        }
    }

    @Test
    fun serieDeBasilea() {
        val referencias = mapOf(
            1_000L to 1.64393456668156,
            1_000_000L to 1.6449330668487265,
            10_000_000L to 1.6449339668482315,
        )
        for ((n, esperado) in referencias) {
            val r = assertIs<Resultado.Exito<Valor.Escalar>>(
                ejecutarProtegido(SumaCompensada.trabajoBasilea(n), ContextoLimitado(holgados)),
            )
            assertCercano(esperado, r.valor.valor, tolRel = 4e-16, mensaje = "N=$n")
        }
    }

    @Test
    fun cancelacionYLimitesFuncionanEnART() {
        var cancelar = false
        val cancelado = ejecutarProtegido(
            SumaCompensada.trabajoBasilea(1_000_000L, bloque = 10_000),
            ContextoLimitado(holgados, cancelado = { cancelar }, alProgreso = { f, _ -> if ((f ?: 0.0) >= 0.5) cancelar = true }),
        )
        assertEquals(ErrorNumerico.Cancelado, assertIs<Resultado.Fallo>(cancelado).error)

        val porTiempo = ejecutarProtegido(
            SumaCompensada.trabajoBasilea(1_000_000_000_000L),
            ContextoLimitado(Limites(Long.MAX_VALUE, 100L, 10L)),
        )
        assertEquals(ErrorNumerico.LimiteTiempo(100L), assertIs<Resultado.Fallo>(porTiempo).error)

        val porEvaluaciones = ejecutarProtegido(
            SumaCompensada.trabajoBasilea(1_000_000L, bloque = 100_000),
            ContextoLimitado(Limites(500_000L, 60_000L, 10L)),
        )
        assertIs<ErrorNumerico.LimiteEvaluaciones>(assertIs<Resultado.Fallo>(porEvaluaciones).error)
    }

    @Test
    fun unNaNNuncaEsUnExitoNiEnART() {
        val r = ejecutarProtegido(
            Trabajo<Valor.Escalar> { Resultado.exito(Valor.Escalar(Double.NaN), CriterioParada.Exacto, MetodoId.SUMA_COMPENSADA) },
            ContextoLimitado(holgados),
        )
        assertIs<ErrorNumerico.ResultadoNoFinito>(assertIs<Resultado.Fallo>(r).error)
    }

    @Test
    fun rendimientoDeReferencia() {
        val t0 = System.nanoTime()
        val r = ejecutarProtegido(SumaCompensada.trabajoBasilea(10_000_000L), ContextoLimitado(holgados))
        val ms = (System.nanoTime() - t0) / 1e6
        Log.i("CoreEnDispositivo", "10^7 términos en ${ms.toLong()} ms (⇒ 10^9 en ~${(ms * 100 / 1000).toLong()} s)")
        assertTrue(r is Resultado.Exito)
    }

    // ---------- intérprete de expresiones (fase 1A) en ART ----------

    private fun escalar(texto: String): Double {
        val r = assertIs<Resultado.Exito<Valor>>(Interprete().ejecutar(texto), texto)
        return assertIs<Valor.Escalar>(r.valor).valor
    }

    @Test
    fun elInterpreteDaLosMismosValoresQueLaJvm() {
        // Referencias de tools/referencia/funciones.py (mpmath); 0 ulp donde la operación es exacta.
        val exactos = listOf(
            "2^3^2" to 512.0, "-2^2" to -4.0, "5!" to 120.0, "200*10%" to 20.0, "mod(-7,3)" to 2.0, "rem(-7,3)" to -1.0,
            "log(8,2)" to 3.0, "root(27,3)" to 3.0, "nCr(60,30)" to 118264581564861424.0, "fact(170)" to 7.257415615307999E306,
            "round(-2.5)" to -3.0, "0.1+0.2" to 0.30000000000000004,
        )
        for ((t, e) in exactos) assertEnUlps(e, escalar(t), 0, mensaje = t)
    }

    @Test
    fun lasReferenciasDeMpmathCoincidenEnART() {
        // Las mismas 206 referencias que la JVM (resources/referencias/funciones.csv): R4 de PLAN.md.
        val referencias = ReferenciasFunciones.cargar()
        assertTrue(referencias.size >= 150)
        for ((expresion, esperado) in referencias) {
            assertEnUlps(esperado, escalar(expresion), ReferenciasFunciones.ulpsPara(expresion), mensaje = expresion)
        }
    }

    @Test
    fun lasVariablesLasFuncionesYLosCiclosFuncionanEnART() {
        val i = Interprete()
        assertIs<Resultado.Exito<Valor>>(i.ejecutar("a=3; b=a^2+1; f(x)=x^2+1"))
        assertEquals(50.0, (assertIs<Resultado.Exito<Valor>>(i.ejecutar("b*f(2)")).valor as Valor.Escalar).valor)
        assertIs<ErrorNumerico.DependenciaCircular>(assertIs<Resultado.Fallo>(i.ejecutar("a=b")).error)
        assertIs<ErrorNumerico.ExpresionInvalida>(assertIs<Resultado.Fallo>(i.ejecutar("2+*3")).error)
    }

    @Test
    fun losExactosLosComplejosYLosGradosFuncionanEnART() {
        val i = Interprete()
        fun valor(t: String) = (assertIs<Resultado.Exito<Valor>>(i.ejecutar(t), t)).valor
        // SPEC §3: exactos demostrables, sin redondear a 0 «porque es pequeño»
        assertEquals(0.0, (valor("sin(pi)") as Valor.Escalar).valor)
        assertEquals(0.0, (valor("cos(pi/2)") as Valor.Escalar).valor)
        assertEquals(0.5, (valor("sin(pi/6)") as Valor.Escalar).valor)
        assertEnUlps(1e-20, (valor("sin(1e-20)") as Valor.Escalar).valor, 0)
        assertEnUlps(6.123233995736766e-17, (valor("cos(1.5707963267948966)") as Valor.Escalar).valor, 1)
        assertIs<ErrorNumerico.EvaluacionFallida>(assertIs<Resultado.Fallo>(i.ejecutar("tan(pi/2)")).error)
        // complejos
        val raiz = valor("sqrt(-4)")
        assertEquals(Valor.Complejo(0.0, 2.0, es.rafael.calcnumerica.core.common.Exacto.CERO, es.rafael.calcnumerica.core.common.Exacto.Racional(2, 1)), raiz)
        assertEquals(-1.0, (valor("e^(i*pi)") as Valor.Escalar).valor)
        // grados
        i.contexto.modoAngulo = ModoAngulo.GRADOS
        assertEquals(0.5, (valor("sin(30)") as Valor.Escalar).valor)
        assertEquals(30.0, (valor("asin(0.5)") as Valor.Escalar).valor)
    }

    @Test
    fun laFuncionCompiladaDaLoMismoQueElEvaluadorEnART() {
        val i = Interprete()
        i.ejecutar("a=2; f(x)=sin(x)*exp(-x)+a*sqrt(x)")
        val f = (assertIs<Analizado.Ok<es.rafael.calcnumerica.core.expr.FuncionReal>>(CompiladorReal.compilarFuncion("f", i.contexto))).valor
        for (x in listOf(0.3, 1.0, 2.5, 7.0)) {
            val esperado = Math.sin(x) * Math.exp(-x) + 2.0 * Math.sqrt(x)
            assertEnUlps(esperado, f.evaluar(x), 4)
        }
        assertTrue(f.evaluar(-1.0).isNaN(), "fuera del dominio real: NaN")
    }

    @Test
    fun laAutoverificacionPasaEnteraEnART() {
        // la MISMA batería que «Comprobar este móvil» (21E): referencias de :core más los ejemplos de las fichas
        val res = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext.resources
        val casos = es.rafael.calcnumerica.nativa.dominio.Autoverificacion.casos(es.rafael.calcnumerica.nativa.dominio.Fichas.cargar(res).values)
        val informe = es.rafael.calcnumerica.core.common.BateriaReferencias.ejecutar(casos)
        Log.i("CoreEnDispositivo", "autoverificación: ${informe.correctas} de ${informe.total} en ${informe.duracionMs} ms")
        val malos = informe.discrepancias.joinToString("\n") { "${it.caso.area} ${it.caso.descripcion}: ${it.obtenido ?: it.error} frente a ${it.caso.esperado} (${it.ulps} ulps)" }
        assertTrue(informe.discrepancias.isEmpty(), malos)
        assertEquals(casos.size, informe.correctas)
    }

    @Test
    fun laAutoverificacionSeCancelaEnMenosDeMedioSegundoEnART() {
        val cancelar = java.util.concurrent.atomic.AtomicBoolean(false)
        val lentos = List(50) { es.rafael.calcnumerica.core.common.BateriaReferencias.casos().last { it.area == es.rafael.calcnumerica.core.common.AreaReferencia.SUMAS } }
        var informe: es.rafael.calcnumerica.core.common.InformeBateria? = null
        val hilo = Thread { informe = es.rafael.calcnumerica.core.common.BateriaReferencias.ejecutar(lentos, cancelado = { cancelar.get() }) }
        hilo.start()
        Thread.sleep(300)
        val t0 = System.nanoTime()
        cancelar.set(true)
        hilo.join(5_000)
        val ms = (System.nanoTime() - t0) / 1_000_000
        assertTrue(ms < 500, "tardó $ms ms en cancelarse")
        assertTrue(informe!!.cancelada)
    }

    @Test
    fun lasExpresionesLargasNoDesbordanLaPilaEnART() {
        var fallo: Throwable? = null
        // 1 MB: la pila de los hilos de cálculo de Android
        val hilo = Thread(null, {
            try {
                assertEquals(4001.0, escalar("1+".repeat(4000) + "1"))
                assertEquals(1.0, escalar("(".repeat(199) + "1" + ")".repeat(199)))
                assertIs<ErrorNumerico.ExpresionInvalida>(assertIs<Resultado.Fallo>(Interprete().ejecutar("(".repeat(500) + "1" + ")".repeat(500))).error)
            } catch (t: Throwable) {
                fallo = t
            }
        }, "pila-1mb", 1024L * 1024L)
        hilo.start()
        hilo.join()
        fallo?.let { throw AssertionError("falló en ART: $it", it) }
    }

    @Test
    fun elAlgebraLinealDaLasMismasReferenciasQueLaJvmYLaMismaSemillaLaMismaMatriz() {
        // determinante exacto (Bareiss) y por LU, inversa, Cholesky y QR con las referencias analíticas de la fase 6A
        val a = Valor.Matriz(2, 2, doubleArrayOf(1.0, 2.0, 3.0, 4.0))
        assertEquals(-2.0, ((es.rafael.calcnumerica.core.linalg.LU.determinante(a) as Resultado.Exito).valor.valor), 0.0)
        val inv = (es.rafael.calcnumerica.core.linalg.LU.inversa(a) as Resultado.Exito).valor.inversa
        assertEnUlps(-2.0, inv[0, 0], 8); assertEnUlps(1.5, inv[1, 0], 8); assertEnUlps(-0.5, inv[1, 1], 8)
        val l = (es.rafael.calcnumerica.core.linalg.Cholesky.factorizar(Valor.Matriz(2, 2, doubleArrayOf(4.0, 2.0, 2.0, 3.0))) as Resultado.Exito).valor.l
        assertEquals(2.0, l[0, 0], 0.0); assertEquals(1.0, l[1, 0], 0.0); assertEnUlps(Math.sqrt(2.0), l[1, 1], 2)
        assertIs<ErrorNumerico.NoSPD>(assertIs<Resultado.Fallo>(es.rafael.calcnumerica.core.linalg.Cholesky.factorizar(Valor.Matriz(2, 2, doubleArrayOf(1.0, 2.0, 2.0, 1.0)))).error)
        val qr = (es.rafael.calcnumerica.core.linalg.QR.factorizar(Valor.Matriz(3, 3, doubleArrayOf(12.0, -51.0, 4.0, 6.0, 167.0, -68.0, -4.0, 24.0, -41.0))) as Resultado.Exito).valor
        assertEquals(-14.0, qr.r[0, 0], 1e-12); assertEquals(175.0, Math.abs(qr.r[1, 1]), 1e-12)
        // SplitMix64: la secuencia es la misma en ART que en la JVM (la semilla 0 da 0xE220A8397B1DCDAF)
        assertEquals(-0x1DDF57C684E23251L, es.rafael.calcnumerica.core.common.Rng(0L).siguienteLong())
        val m1 = es.rafael.calcnumerica.core.linalg.Generadores.aleatoria(3, 3, 12345L)
        assertEquals(m1, es.rafael.calcnumerica.core.linalg.Generadores.aleatoria(3, 3, 12345L))
        // y desde la calculadora: det, trace y A^-1
        assertEquals(-2.0, escalar("det([[1,2],[3,4]])"))
        assertEquals(5.0, escalar("trace([[1,2],[3,4]])"))
    }

    @Test
    fun laSvdLaExponencialYElRangoDanEnARTLasReferenciasDeMpmath() {
        val h5 = es.rafael.calcnumerica.core.linalg.Generadores.hilbert(5)
        val esperados = es.rafael.calcnumerica.core.testutil.ReferenciasMatrices.SINGULARES.getValue("hilbert5")
        val s = (es.rafael.calcnumerica.core.linalg.SVD.factorizar(h5) as Resultado.Exito).valor.s
        for (i in esperados.indices) assertCercano(esperados[i], s[i], tolRel = 1e-9, tolAbs = 1e-15)
        assertCercano(es.rafael.calcnumerica.core.testutil.ReferenciasMatrices.COND2_HILBERT5, ((es.rafael.calcnumerica.core.linalg.Condicion.de(h5, es.rafael.calcnumerica.core.linalg.TipoNorma.DOS) as Resultado.Exito).valor.valor), tolRel = 1e-9)
        // exp(rotación de π) = −I y exp de una nilpotente
        val rot = (es.rafael.calcnumerica.core.linalg.Expm.de(Valor.Matriz(2, 2, doubleArrayOf(0.0, -Math.PI, Math.PI, 0.0))) as Resultado.Exito).valor.exponencial
        assertEquals(-1.0, rot[0, 0], 1e-14); assertEquals(0.0, rot[0, 1], 1e-14)
        val nil = (es.rafael.calcnumerica.core.linalg.Expm.de(Valor.Matriz(2, 2, doubleArrayOf(0.0, 1.0, 0.0, 0.0))) as Resultado.Exito).valor.exponencial
        assertEquals(1.0, nil[0, 1], 1e-15)
        // el rango de A y de 1e-8·A es el mismo; y desde la calculadora
        val a = Valor.Matriz(3, 3, doubleArrayOf(1.0, 2.0, 3.0, 4.0, 5.0, 6.0, 7.0, 8.0, 9.0))
        val pequena = Valor.Matriz(3, 3, a.aArray().map { it * 1e-8 }.toDoubleArray())
        assertEquals(2, (es.rafael.calcnumerica.core.linalg.Rango.de(a) as Resultado.Exito).valor.rango)
        assertEquals(2, (es.rafael.calcnumerica.core.linalg.Rango.de(pequena) as Resultado.Exito).valor.rango)
        assertEquals(2.0, escalar("rank([[1,2,3],[4,5,6],[7,8,9]])"))
        assertCercano(14.933034373659268, escalar("cond([[1,2],[3,4]])"), tolRel = 1e-12)
    }

    @Test
    fun losValoresPropiosLaFormaDeSchurYLosEspaciosDanEnARTLasReferencias() {
        val refs = es.rafael.calcnumerica.core.testutil.ReferenciasMatrices
        // Jacobi: Hilbert 5 y el Laplaciano
        for ((nombre, esperados) in refs.AUTOVALORES_SIMETRICOS) {
            val a = Valor.Matriz(esperados.size, esperados.size, refs.ENTRADAS_SIMETRICAS.getValue(nombre).flatMap { it.toList() }.toDoubleArray())
            val r = (es.rafael.calcnumerica.core.linalg.JacobiSimetrica.de(a) as Resultado.Exito).valor
            for (i in esperados.indices) assertCercano(esperados[i], r.valores[i], tolRel = 1e-8, tolAbs = 1e-15)
        }
        // Schur real: una 5×5 con dos pares complejos
        val entrada = refs.ENTRADAS_GENERALES.getValue("g5")
        val g5 = Valor.Matriz(5, 5, entrada.flatMap { it.toList() }.toDoubleArray())
        val schur = (es.rafael.calcnumerica.core.linalg.SchurReal.factorizar(g5) as Resultado.Exito).valor
        val esperados = refs.AUTOVALORES_GENERALES.getValue("g5")
        val obtenidos = (0 until 5).map { schur.valores.re(it) to schur.valores.im(it) }.sortedWith(compareBy({ it.first }, { it.second }))
        for (i in 0 until 5) { assertCercano(esperados[i][0], obtenidos[i].first, tolRel = 1e-9, tolAbs = 1e-12); assertCercano(esperados[i][1], obtenidos[i].second, tolRel = 1e-9, tolAbs = 1e-12) }
        // espacios fundamentales de [[1,2],[2,4]]: rango 1 y Nul(A) ∝ (2, −1)
        val e = (es.rafael.calcnumerica.core.linalg.EspaciosFundamentales.de(Valor.Matriz(2, 2, doubleArrayOf(1.0, 2.0, 2.0, 4.0))) as Resultado.Exito).valor
        assertEquals(1, e.rango)
        assertEquals(2.0 / Math.sqrt(5.0), Math.abs(e.nulo!![0, 0]), 1e-14)
    }

    @Test
    fun losSistemasLinealesDanEnARTLasReferenciasDeMpmath() {
        val refs = es.rafael.calcnumerica.core.testutil.ReferenciasMatrices
        for (nombre in listOf("ejemplo3", "tridiagonal6", "dominante4")) {
            val filas = refs.SISTEMAS_A.getValue(nombre)
            val a = Valor.Matriz(filas.size, filas[0].size, filas.flatMap { it.toList() }.toDoubleArray())
            val b = refs.SISTEMAS_B.getValue(nombre)
            val esperado = refs.SISTEMAS_X.getValue(nombre)
            // (los iterativos solo valen donde convergen: la del ejemplo no es dominante ni SPD)
            val metodos = listOf(es.rafael.calcnumerica.core.linalg.SistemasLineales.lu(a, b), es.rafael.calcnumerica.core.linalg.SistemasLineales.qr(a, b)) +
                if (nombre == "ejemplo3") emptyList() else listOf(es.rafael.calcnumerica.core.linalg.GaussSeidel.resolver(a, b), es.rafael.calcnumerica.core.linalg.GradienteConjugado.resolver(a, b))
            for ((k, r) in metodos.withIndex()) {
                val x = (r as Resultado.Exito).valor.x
                for (i in esperado.indices) assertCercano(esperado[i], x[i], tolRel = 1e-6, tolAbs = 1e-9, mensaje = "$nombre, método $k")
            }
        }
        // mínimos cuadrados de la parábola ajustada a 6 puntos
        val filas = refs.SISTEMAS_A.getValue("ajuste6x3")
        val a = Valor.Matriz(6, 3, filas.flatMap { it.toList() }.toDoubleArray())
        val x = (es.rafael.calcnumerica.core.linalg.SistemasLineales.qr(a, refs.SISTEMAS_B.getValue("ajuste6x3")) as Resultado.Exito).valor.x
        val esperado = refs.SISTEMAS_X.getValue("ajuste6x3")
        for (i in 0 until 3) assertCercano(esperado[i], x[i], tolRel = 1e-12, tolAbs = 1e-14)
    }

    @Test
    fun losSistemasDispersosDanEnARTLaSolucionFabricadaConElResiduoVerdadero() {
        val a = (es.rafael.calcnumerica.core.sparse.Dispersas.poisson2D(25)).csr!!
        val rng = es.rafael.calcnumerica.core.common.Rng(11L)
        val xs = DoubleArray(a.filas) { 1.0 + rng.siguienteDouble(-1.0, 1.0) }
        val b = a.multiplicar(xs)
        val metodos = listOf<(es.rafael.calcnumerica.core.sparse.OpcionesDispersas) -> Resultado<es.rafael.calcnumerica.core.linalg.SolucionSistema>>(
            { o -> es.rafael.calcnumerica.core.sparse.Pcg.resolver(a, b, o) }, { o -> es.rafael.calcnumerica.core.sparse.Minres.resolver(a, b, o) },
            { o -> es.rafael.calcnumerica.core.sparse.Gmres.resolver(a, b, o) }, { o -> es.rafael.calcnumerica.core.sparse.BiCgStab.resolver(a, b, o) },
        )
        for ((k, m) in metodos.withIndex()) {
            val o = es.rafael.calcnumerica.core.sparse.OpcionesDispersas(tolerancia = 1e-10, maxIteraciones = 5000, reinicio = 100)
            val r = m(o) as Resultado.Exito
            val x = r.valor.x
            for (i in xs.indices) assertCercano(xs[i], x[i], tolRel = 1e-6, tolAbs = 1e-8, mensaje = "método $k, componente $i")
        }
        // IC(0) acelera el gradiente conjugado y en una tridiagonal es exacto
        val ic = (es.rafael.calcnumerica.core.sparse.Pcg.resolver(a, b, es.rafael.calcnumerica.core.sparse.OpcionesDispersas(precondicionador = es.rafael.calcnumerica.core.sparse.TipoPrecondicionador.IC0)) as Resultado.Exito).iteraciones
        val sin = (es.rafael.calcnumerica.core.sparse.Pcg.resolver(a, b) as Resultado.Exito).iteraciones
        assertTrue(ic < sin, "IC(0): $ic frente a $sin")
    }

    @Test
    fun losSistemasNoLinealesDanEnARTLaRaizDeLosCuatroMetodosYLaContinuacion() {
        val f = es.rafael.calcnumerica.core.deriv.CampoVectorial { v -> doubleArrayOf(v[0] * v[0] + v[1] * v[1] - 4.0, v[0] - v[1]) }
        val x0 = doubleArrayOf(1.0, 0.5)
        val op = es.rafael.calcnumerica.core.nonlinear.OpcionesNoLineales(maxIteraciones = 200)
        val resultados = listOf(
            es.rafael.calcnumerica.core.nonlinear.NewtonAmortiguado.resolver(f, x0, op), es.rafael.calcnumerica.core.nonlinear.Broyden.resolver(f, x0, op),
            es.rafael.calcnumerica.core.nonlinear.LevenbergMarquardt.resolver(f, x0, op), es.rafael.calcnumerica.core.nonlinear.Dogleg.resolver(f, x0, op),
        )
        for ((k, r) in resultados.withIndex()) {
            val e = r as Resultado.Exito
            assertCercano(Math.sqrt(2.0), e.valor.x[0], tolRel = 1e-8, mensaje = "método $k")
            assertTrue(e.valor.certificada, "método $k: el jacobiano es regular en la raíz")
        }
        val rama = es.rafael.calcnumerica.core.nonlinear.Continuacion.seguir(es.rafael.calcnumerica.core.nonlinear.CampoParametrico { x, l -> doubleArrayOf(x[0] * x[0] - l) }, doubleArrayOf(1.0), 1.0, 4.0) as Resultado.Exito
        assertCercano(2.0, rama.valor.x[0], tolRel = 1e-8)
        val doble = es.rafael.calcnumerica.core.nonlinear.NewtonAmortiguado.resolver(es.rafael.calcnumerica.core.deriv.CampoVectorial { v -> doubleArrayOf(v[0] * v[0], v[1] * v[1]) }, doubleArrayOf(1.0, 1.0), es.rafael.calcnumerica.core.nonlinear.OpcionesNoLineales(maxIteraciones = 500)) as Resultado.Exito
        assertTrue(!doble.valor.certificada, "una raíz doble no se certifica")
    }

    @Test
    fun laOptimizacionSinRestriccionesDaEnARTElMinimoDeRosenbrockYClasificaLosPuntos() {
        val ros = es.rafael.calcnumerica.core.deriv.FuncionMultivariable { v -> 100.0 * (v[1] - v[0] * v[0]) * (v[1] - v[0] * v[0]) + (1.0 - v[0]) * (1.0 - v[0]) }
        val op = es.rafael.calcnumerica.core.opt.OpcionesOptimizacion(maxIteraciones = 5000)
        val x0 = doubleArrayOf(-1.2, 1.0)
        val resultados = listOf(
            es.rafael.calcnumerica.core.opt.Gradiente.minimizar(ros, x0, op), es.rafael.calcnumerica.core.opt.NewtonHessiano.minimizar(ros, x0, op), es.rafael.calcnumerica.core.opt.Bfgs.minimizar(ros, x0, op),
            es.rafael.calcnumerica.core.opt.NelderMead.minimizar(ros, x0, op), es.rafael.calcnumerica.core.opt.Coordenadas.minimizar(ros, x0, op),
        )
        for ((k, r) in resultados.withIndex()) {
            val e = r as Resultado.Exito
            assertCercano(1.0, e.valor.x[0], tolRel = 2e-4, mensaje = "método $k")
            assertTrue(e.valor.clasificacion == es.rafael.calcnumerica.core.opt.TipoPunto.MINIMO_LOCAL, "método $k")
        }
        val silla = es.rafael.calcnumerica.core.opt.Diagnostico.clasificar(es.rafael.calcnumerica.core.deriv.FuncionMultivariable { it[0] * it[0] - it[1] * it[1] }, doubleArrayOf(0.0, 0.0))!!
        assertTrue(silla.tipo == es.rafael.calcnumerica.core.opt.TipoPunto.SILLA)
    }

    @Test
    fun laProgramacionLinealYLaEnteraDanEnARTWyndorBealeYLaMochila() {
        val le = es.rafael.calcnumerica.core.opt.SentidoRestriccion.MENOR_IGUAL
        fun fila(vararg a: Double, b: Double) = es.rafael.calcnumerica.core.opt.RestriccionLineal(a, le, b)
        val wyndor = es.rafael.calcnumerica.core.opt.ProblemaLineal(listOf("x", "y"), doubleArrayOf(3.0, 5.0), true, listOf(fila(1.0, 0.0, b = 4.0), fila(0.0, 2.0, b = 12.0), fila(3.0, 2.0, b = 18.0)))
        val w = es.rafael.calcnumerica.core.opt.ProgramacionLineal.resolver(wyndor) as Resultado.Exito
        assertEquals(2.0, w.valor.x[0], 1e-12)
        assertEquals(6.0, w.valor.x[1], 1e-12)
        assertEquals(36.0, w.valor.z, 1e-12)
        for ((i, p) in listOf(0.0, 1.5, 1.0).withIndex()) assertEquals(p, w.valor.preciosSombra[i], 1e-12, "precio $i")
        assertEquals(7.5, w.valor.coeficienteMax[0], 1e-12)
        assertEquals(24.0, w.valor.terminoMax[2], 1e-12)
        assertTrue(w.comprobacion!!.superada)
        val beale = es.rafael.calcnumerica.core.opt.ProblemaLineal(
            listOf("a", "b", "c", "d"), doubleArrayOf(-0.75, 20.0, -0.5, 6.0), false,
            listOf(fila(0.25, -8.0, -1.0, 9.0, b = 0.0), fila(0.5, -12.0, -0.5, 3.0, b = 0.0), fila(0.0, 0.0, 1.0, 0.0, b = 1.0)),
        )
        assertEquals(-1.25, (es.rafael.calcnumerica.core.opt.ProgramacionLineal.resolver(beale) as Resultado.Exito).valor.z, 1e-12)
        val mochila = es.rafael.calcnumerica.core.opt.ProblemaLineal(
            listOf("a", "b", "c", "d"), doubleArrayOf(8.0, 11.0, 6.0, 4.0), true,
            listOf(fila(5.0, 7.0, 4.0, 3.0, b = 14.0)) + List(4) { j -> fila(*DoubleArray(4) { if (it == j) 1.0 else 0.0 }, b = 1.0) }, enteras = setOf(0, 1, 2, 3),
        )
        val m = es.rafael.calcnumerica.core.opt.RamificacionYPoda.resolver(mochila) as Resultado.Exito
        assertEquals(21.0, m.valor.z, 1e-12)
        assertEquals(listOf(0.0, 1.0, 1.0, 1.0), m.valor.x.toList())
    }

    @Test
    fun losSuavizadosDanEnARTLosCoeficientesDeSavitzkyGolayYLosLimitesDelSpline() {
        val sg = es.rafael.calcnumerica.core.interp.Suavizado
        val c = sg.coeficientesSavitzkyGolay(5, 2)
        for ((k, v) in listOf(-3.0, 12.0, 17.0, 12.0, -3.0).withIndex()) assertEquals(v / 35, c[k], 1e-14, "coeficiente $k")
        val x = DoubleArray(41) { it * 0.25 }
        val rnd = es.rafael.calcnumerica.core.common.Rng(19L)
        val y = DoubleArray(41) { Math.sin(x[it]) + 0.1 * (rnd.siguienteDouble() - 0.5) }
        // un polinomio del grado elegido pasa sin cambios
        val p = DoubleArray(41) { 1 - x[it] + 0.2 * x[it] * x[it] }
        val r = (sg.savitzkyGolay(x, p, 7, 2) as Resultado.Exito).valor
        for (i in 0 until 41) assertEquals(p[i], r.suavizado[i], 1e-12)
        // λ → 0 interpola y λ → ∞ da la recta de regresión
        val cero = (sg.splineSuavizado(x, y, 1e-14) as Resultado.Exito).valor
        for (i in 0 until 41) assertEquals(y[i], cero.suavizado[i], 1e-8)
        val inf = (sg.splineSuavizado(x, y, 1e14) as Resultado.Exito).valor
        val recta = (es.rafael.calcnumerica.core.interp.RegresionPolinomica.ajustar(x, y, 1) as Resultado.Exito).valor
        for (i in 0 until 41) assertEquals(recta.modelo.evaluar(x[i]), inf.suavizado[i], 1e-7)
        val gcv = sg.splineSuavizado(x, y, null) as Resultado.Exito
        assertTrue(gcv.comprobacion!!.superada)
        assertTrue(gcv.valor.gradosEfectivos!! in 2.0..41.0)
        val mm = (sg.mediaMovil(x, y, 5) as Resultado.Exito).valor
        assertEquals(y[0], mm.suavizado[0], 0.0)
        assertEquals((y[3] + y[4] + y[5] + y[6] + y[7]) / 5, mm.suavizado[5], 1e-15)
    }

    @Test
    fun laTransformadaDeLaplaceDaEnARTLasReferenciasDelPlan() {
        val i = es.rafael.calcnumerica.core.expr.Interprete()
        fun v(t: String) = ((i.ejecutar(t) as Resultado.Exito).valor as Valor.Escalar).valor
        // Talbot (evaluador complejo en ART): error ≤ 1e-8
        assertEquals(Math.exp(-1.0), v("ilaplace(1/(s+1), s, 1)"), 1e-10)
        assertEquals(Math.sin(2.0), v("ilaplace(1/(s^2+1), s, 2)"), 1e-10)
        assertEquals(3.0, v("ilaplace(1/s^2, s, 3)"), 1e-10)
        assertEquals(1 / Math.sqrt(Math.PI * 0.5), v("ilaplace(1/sqrt(s), s, 0.5)"), 1e-10)
        assertEquals(1.0, v("ilaplace(exp(-s)/s, s, 3)"), 1e-8)
        // antes del salto del escalón retardado no hay valor
        assertTrue(i.ejecutar("ilaplace(exp(-s)/s, s, 0.5)") is Resultado.Fallo)
        // la directa y Stehfest (≤ 1e-4 en funciones suaves)
        assertEquals(0.2, v("laplace(sin(t), t, 2)"), 1e-11)
        val f = es.rafael.calcnumerica.core.transform.FuncionDeS { re, im -> val d = (re + 1) * (re + 1) + im * im; doubleArrayOf((re + 1) / d, -im / d) }
        val st = es.rafael.calcnumerica.core.transform.Laplace.stehfest(f, 1.0, 14, es.rafael.calcnumerica.core.common.ContextoLimitado(es.rafael.calcnumerica.core.common.Limites.Predeterminados)).first!!
        assertEquals(Math.exp(-1.0), st.valor, 1e-4)
        assertEquals(-2.0, es.rafael.calcnumerica.core.transform.Laplace.coeficientesStehfest(4)[0], 0.0)
    }

    @Test
    fun laOptimizacionConRestriccionesDaEnARTLasReferenciasDelPlanYCumpleKkt() {
        val inf = Double.POSITIVE_INFINITY
        val igualdad = es.rafael.calcnumerica.core.opt.ProblemaRestringido(
            es.rafael.calcnumerica.core.deriv.FuncionMultivariable { it[0] * it[0] + it[1] * it[1] }, igualdades = listOf(es.rafael.calcnumerica.core.deriv.FuncionMultivariable { it[0] + it[1] - 1.0 }),
        )
        val caja = es.rafael.calcnumerica.core.opt.ProblemaRestringido(es.rafael.calcnumerica.core.deriv.FuncionMultivariable { (it[0] - 3.0) * (it[0] - 3.0) + (it[1] + 1.0) * (it[1] + 1.0) }, inferior = doubleArrayOf(0.0, 0.0), superior = doubleArrayOf(2.0, 2.0))
        val desigualdad = es.rafael.calcnumerica.core.opt.ProblemaRestringido(
            es.rafael.calcnumerica.core.deriv.FuncionMultivariable { (it[0] - 1.0) * (it[0] - 1.0) + (it[1] - 2.0) * (it[1] - 2.0) }, desigualdades = listOf(es.rafael.calcnumerica.core.deriv.FuncionMultivariable { it[0] + it[1] - 2.0 }),
            inferior = doubleArrayOf(0.0, 0.0), superior = doubleArrayOf(inf, inf),
        )
        val casos = listOf(
            Triple(es.rafael.calcnumerica.core.opt.LagrangianoAumentado.minimizar(igualdad, doubleArrayOf(2.0, -1.0)), 0.5, 0.5),
            Triple(es.rafael.calcnumerica.core.opt.Sqp.minimizar(igualdad, doubleArrayOf(2.0, -1.0)), 0.5, 0.5),
            Triple(es.rafael.calcnumerica.core.opt.LBfgsB.minimizar(caja, doubleArrayOf(1.0, 1.0)), 2.0, 0.0),
            Triple(es.rafael.calcnumerica.core.opt.RegionConfianza.minimizar(caja, doubleArrayOf(1.0, 1.0)), 2.0, 0.0),
            Triple(es.rafael.calcnumerica.core.opt.Sqp.minimizar(desigualdad, doubleArrayOf(0.0, 0.0)), 0.5, 1.5),
            Triple(es.rafael.calcnumerica.core.opt.Penalizacion.minimizar(desigualdad, doubleArrayOf(0.0, 0.0)), 0.5, 1.5),
        )
        for ((k, caso) in casos.withIndex()) {
            val e = caso.first as Resultado.Exito
            assertEquals(caso.second, e.valor.x[0], 1e-5, "caso $k")
            assertEquals(caso.third, e.valor.x[1], 1e-5, "caso $k")
            assertTrue(e.valor.kkt.cumple, "caso $k: KKT")
        }
    }

    @Test
    fun elMultinicioParetoLaClasificacionYLaSensibilidadDanEnARTLasReferencias() {
        val himmel = es.rafael.calcnumerica.core.deriv.FuncionMultivariable { (it[0] * it[0] + it[1] - 11.0).let { a -> a * a } + (it[0] + it[1] * it[1] - 7.0).let { b -> b * b } }
        val m = (es.rafael.calcnumerica.core.opt.Multinicio.minimizar(himmel, doubleArrayOf(-5.0, -5.0), doubleArrayOf(5.0, 5.0), es.rafael.calcnumerica.core.opt.OpcionesMultinicio(arranques = 40, semilla = 3L)) as Resultado.Exito).valor
        assertEquals(4, m.minimos.size)
        val f1 = es.rafael.calcnumerica.core.deriv.FuncionMultivariable { it[0] * it[0] }
        val f2 = es.rafael.calcnumerica.core.deriv.FuncionMultivariable { (it[0] - 2.0) * (it[0] - 2.0) }
        val sp = (es.rafael.calcnumerica.core.opt.Pareto.sumaPonderada(f1, f2, doubleArrayOf(1.0), es.rafael.calcnumerica.core.opt.OpcionesPareto(puntos = 11)) as Resultado.Exito).valor
        for (p in sp.puntos) assertEquals(2.0 * (1.0 - p.parametro), p.x[0], 1e-5)
        val silla = (es.rafael.calcnumerica.core.opt.ClasificarEstacionario.sinRestricciones(es.rafael.calcnumerica.core.deriv.FuncionMultivariable { it[0] * it[0] - it[1] * it[1] }, doubleArrayOf(0.0, 0.0)) as Resultado.Exito).valor
        assertTrue(silla.tipo == es.rafael.calcnumerica.core.opt.TipoPunto.SILLA)
        val s = (es.rafael.calcnumerica.core.opt.SensibilidadParametrica.barrer({ x, p -> (x[0] - p) * (x[0] - p) + p * p }, doubleArrayOf(0.0), -1.0, 1.0) as Resultado.Exito).valor
        for (q in s.puntos) assertEquals(2.0 * q.p, q.derivada, 1e-5)
    }

    @Test
    fun laInterpolacionDaEnARTLasReferenciasYLaCopiaCompletaReproduceLosValores() {
        val x = doubleArrayOf(0.0, 1.0, 2.0)
        val y = doubleArrayOf(1.0, 3.0, 7.0)
        assertEquals(4.75, (es.rafael.calcnumerica.core.interp.Newton.interpolar(x, y, doubleArrayOf(1.5)) as Resultado.Exito).valor.valores[0])
        assertEquals(4.75, (es.rafael.calcnumerica.core.interp.LagrangeBaricentrico.interpolar(x, y, doubleArrayOf(1.5)) as Resultado.Exito).valor.valores[0], 1e-15)
        val h = (es.rafael.calcnumerica.core.interp.Hermite.interpolar(doubleArrayOf(0.0, 1.0), doubleArrayOf(0.0, 1.0), doubleArrayOf(0.0, 3.0)) as Resultado.Exito).valor.interpolante
        for (k in 0..16) { val t = k / 8.0; assertEquals(t * t * t, h.evaluar(t)) }
        val s = (es.rafael.calcnumerica.core.interp.SplineNatural.interpolar(x, y, doubleArrayOf(1.5)) as Resultado.Exito).valor
        assertEquals(4.8125, s.valores[0], 1e-15)
        // la copia a precisión completa del polinomio, definida en el intérprete, da los mismos bits en ART
        val azar = java.util.Random(5)
        val xs = DoubleArray(7) { it + 0.4 * azar.nextDouble() }
        val ys = DoubleArray(7) { azar.nextGaussian() }
        val p = (es.rafael.calcnumerica.core.interp.Newton.interpolar(xs, ys) as Resultado.Exito).valor.interpolante
        val i = Interprete()
        assertEquals(null, i.definir("p(x) = ${p.expresion()}"))
        val f = (CompiladorReal.compilar("p(t)", listOf("t"), i.contexto) as Analizado.Ok).valor
        for (k in 0..60) { val t = k * 0.11; assertEquals(java.lang.Double.doubleToRawLongBits(p.evaluar(t)), java.lang.Double.doubleToRawLongBits(f.evaluar(t))) }
    }

    @Test
    fun laRegresionLaTDeStudentYLevenbergMarquardtDanEnARTLasReferencias() {
        val ref = es.rafael.calcnumerica.core.testutil.ReferenciasRegresion
        for ((nu, p, q) in ref.CUANTILES_T) assertCercano(q, es.rafael.calcnumerica.core.interp.DistribucionT.cuantil(p, nu), tolRel = 1e-11, tolAbs = 1e-14)
        val recta = (es.rafael.calcnumerica.core.interp.RegresionPolinomica.ajustar(ref.RECTA_X, ref.RECTA_Y, 1) as Resultado.Exito).valor
        for (k in 0..1) {
            assertCercano(ref.RECTA_COEF[k], recta.coeficientes[k], tolRel = 1e-12)
            assertCercano(ref.RECTA_SE[k], recta.erroresEstandar!![k], tolRel = 1e-10)
        }
        val f = (CompiladorReal.compilar("b1*(1-exp(-b2*x))", listOf("x", "b1", "b2")) as Analizado.Ok).valor
        val modelo = es.rafael.calcnumerica.core.interp.ModeloParametrico { x, p -> f.evaluar(doubleArrayOf(x) + p) }
        val misra = (es.rafael.calcnumerica.core.interp.AjusteNoLineal.ajustar("b1*(1-exp(-b2*x))", modelo, listOf("b1", "b2"), doubleArrayOf(500.0, 1e-4), ref.MISRA1A_X, ref.MISRA1A_Y) as Resultado.Exito).valor
        for (k in 0..1) {
            assertCercano(ref.MISRA1A_P[k], misra.coeficientes[k], tolRel = 1e-8)
            assertCercano(ref.MISRA1A_SE[k], misra.erroresEstandar!![k], tolRel = 1e-6)
        }
    }

    @Test
    fun elAjusteConFuncionesBaseDaEnARTLasReferenciasDelPlan() {
        // fase 19M: datos exactos de 2·sin x + 0,5·eˣ − 1, Wampler1 con la base de potencias y la base que sobra
        fun bases(vararg t: String) = t.map { texto ->
            val f = (CompiladorReal.compilar(texto, listOf("x")) as Analizado.Ok).valor
            es.rafael.calcnumerica.core.interp.FuncionBase(texto, es.rafael.calcnumerica.core.roots.FuncionEscalar { v -> f.evaluar(doubleArrayOf(v)) })
        }
        val aj = es.rafael.calcnumerica.core.interp.AjusteBase
        val x = DoubleArray(41) { it * 0.1 }
        val r = (aj.ajustar(bases("sin(x)", "exp(x)", "1"), x, DoubleArray(41) { 2 * kotlin.math.sin(x[it]) + 0.5 * kotlin.math.exp(x[it]) - 1 }) as Resultado.Exito).valor
        for ((k, v) in doubleArrayOf(2.0, 0.5, -1.0).withIndex()) assertCercano(v, r.coeficientes[k], tolRel = 1e-12)
        val xw = DoubleArray(21) { it.toDouble() }
        val w = (aj.ajustar(bases("1", "x", "x^2", "x^3", "x^4", "x^5"), xw, DoubleArray(21) { i -> (0..5).sumOf { k -> Math.pow(i.toDouble(), k.toDouble()) } }) as Resultado.Exito).valor
        for (k in 0..5) assertCercano(1.0, w.coeficientes[k], tolRel = 1e-8)
        val dep = aj.ajustar(bases("sin(x)^2", "cos(x)^2", "1"), x, DoubleArray(41) { x[it] }) as Resultado.Fallo
        assertTrue("«1»" in dep.error.mensaje, dep.error.mensaje)
    }

    @Test
    fun lasEdoDanEnARTLasReferenciasYElOrdenDeRk4() {
        val c = es.rafael.calcnumerica.core.expr.Contexto()
        val exp1 = (es.rafael.calcnumerica.core.ode.ParserSistema.analizar("y' = y", c) as Analizado.Ok).valor
        val r = (es.rafael.calcnumerica.core.ode.Integrador.resolver(MetodoId.EDO_RK45, exp1, 0.0, 1.0, doubleArrayOf(1.0)) as Resultado.Exito).valor
        assertTrue(kotlin.math.abs(r.final()[0] - Math.E) < 1e-8)
        val osc = (es.rafael.calcnumerica.core.ode.ParserSistema.analizar("y'' = -y", c) as Analizado.Ok).valor
        for (m in es.rafael.calcnumerica.core.ode.Integrador.METODOS) {
            val o = es.rafael.calcnumerica.core.ode.OpcionesEdo(paso = Math.PI / 4000)
            val s = (es.rafael.calcnumerica.core.ode.Integrador.resolver(m, osc, 0.0, Math.PI, doubleArrayOf(1.0, 0.0), o) as Resultado.Exito).valor
            val tol = when (es.rafael.calcnumerica.core.ode.Integrador.orden(m)) { 1 -> 2e-3; 2 -> 2e-6; else -> 1e-9 }
            assertCercano(-1.0, s.final()[0], tolRel = tol, mensaje = "$m")
        }
    }

    @Test
    fun laRigidaElEventoYLaRigidezDanEnARTLasReferenciasDelPlan() {
        val rigida = es.rafael.calcnumerica.core.ode.SistemaEdo(listOf("y")) { t, y, dy -> dy[0] = -1000 * y[0] + 3000 - 2000 * kotlin.math.exp(-t) }
        val exacta = 3 - 2000.0 / 999 * kotlin.math.exp(-1.0) - 997.0 / 999 * kotlin.math.exp(-1000.0)
        val bdf = (es.rafael.calcnumerica.core.ode.Integrador.resolver(MetodoId.EDO_BDF2_ADAPTATIVO, rigida, 0.0, 1.0, doubleArrayOf(0.0), es.rafael.calcnumerica.core.ode.OpcionesEdo(rtol = 1e-8)) as Resultado.Exito).valor
        assertCercano(exacta, bdf.final()[0], tolRel = 1e-6)
        val rk45 = es.rafael.calcnumerica.core.ode.Integrador.resolver(MetodoId.EDO_RK45, rigida, 0.0, 1.0, doubleArrayOf(0.0), es.rafael.calcnumerica.core.ode.OpcionesEdo(rtol = 1e-6)) as Resultado.Exito
        assertTrue(rk45.avisos.any { it.codigo == es.rafael.calcnumerica.core.common.CodigoAviso.RIGIDEZ })
        val c = es.rafael.calcnumerica.core.expr.Contexto()
        val s = (es.rafael.calcnumerica.core.ode.ParserSistema.analizar("y' = y", c) as Analizado.Ok).valor
        val ev = (es.rafael.calcnumerica.core.ode.Integrador.resolver(MetodoId.EDO_RK45, s, 0.0, 1.0, doubleArrayOf(1.0), es.rafael.calcnumerica.core.ode.OpcionesEdo(evento = es.rafael.calcnumerica.core.ode.FuncionEvento { _, y -> y[0] - 2 })) as Resultado.Exito).valor
        assertEquals(kotlin.math.ln(2.0), ev.eventos.single().t, 1e-8)
        assertTrue(ev.eventos.single().residuo < 1e-9)
    }

    @Test
    fun losProblemasDeContornoDanEnARTLasReferenciasDelPlan() {
        val c = es.rafael.calcnumerica.core.bvp.Condicion
        val pr = es.rafael.calcnumerica.core.bvp.ProblemaContorno(0.0, Math.PI / 2, c.dirichlet(0.0), c.dirichlet(1.0))
        val df = (es.rafael.calcnumerica.core.bvp.DiferenciasFinitas.resolver(es.rafael.calcnumerica.core.bvp.EcuacionLineal({ 0.0 }, { -1.0 }, { 0.0 }), pr, 1000, doubleArrayOf(Math.PI / 4)) as Resultado.Exito).valor
        assertCercano(0.7071067812, df.valores[0], tolRel = 1e-6)
        val sis = es.rafael.calcnumerica.core.ode.SistemaEdo(listOf("y", "y′")) { _, v, d -> d[0] = v[1]; d[1] = -v[0] }
        val dp = (es.rafael.calcnumerica.core.bvp.Disparo.resolver(sis, pr, 100, doubleArrayOf(Math.PI / 4)) as Resultado.Exito).valor
        assertCercano(0.7071067812, dp.valores[0], tolRel = 1e-8)
        val nn = es.rafael.calcnumerica.core.bvp.ProblemaContorno(0.0, 1.0, c.neumann(0.0), c.neumann(0.0))
        val inc = es.rafael.calcnumerica.core.bvp.DiferenciasFinitas.resolver(es.rafael.calcnumerica.core.bvp.EcuacionLineal({ 0.0 }, { 0.0 }, { 1.0 }), nn, 100) as Resultado.Fallo
        assertTrue(inc.error is es.rafael.calcnumerica.core.common.ErrorNumerico.ProblemaIncompatible)
        val nu = es.rafael.calcnumerica.core.bvp.DiferenciasFinitas.resolver(es.rafael.calcnumerica.core.bvp.EcuacionLineal({ 0.0 }, { 0.0 }, { 0.0 }), nn, 100) as Resultado.Fallo
        assertTrue(nu.error is es.rafael.calcnumerica.core.common.ErrorNumerico.SinUnicidad)
    }

    @Test
    fun lasIntegralesMultiplesDanEnARTLasReferenciasDelPlan() {
        val uno = es.rafael.calcnumerica.core.deriv.FuncionMultivariable { 1.0 }
        fun lim(a: Double, b: Double) = es.rafael.calcnumerica.core.multi.Limite(es.rafael.calcnumerica.core.deriv.FuncionMultivariable { a }, es.rafael.calcnumerica.core.deriv.FuncionMultivariable { b })
        val bola = (es.rafael.calcnumerica.core.multi.IntegralMultiple.integrar(uno, listOf(lim(0.0, 2 * Math.PI), lim(0.0, Math.PI), lim(0.0, 1.0)), es.rafael.calcnumerica.core.multi.Coordenadas.ESFERICAS) as Resultado.Exito).valor.valor
        assertCercano(4 * Math.PI / 3, bola, tolRel = 1e-10)
        val piramide = (es.rafael.calcnumerica.core.multi.IntegralMultiple.integrar(uno, listOf(lim(0.0, 1.0), es.rafael.calcnumerica.core.multi.Limite(es.rafael.calcnumerica.core.deriv.FuncionMultivariable { 0.0 }, es.rafael.calcnumerica.core.deriv.FuncionMultivariable { it[0] }), es.rafael.calcnumerica.core.multi.Limite(es.rafael.calcnumerica.core.deriv.FuncionMultivariable { 0.0 }, es.rafael.calcnumerica.core.deriv.FuncionMultivariable { it[1] })), es.rafael.calcnumerica.core.multi.Coordenadas.CARTESIANAS) as Resultado.Exito).valor.valor
        assertEquals(1.0 / 6, piramide, 1e-14)
        val disco = (es.rafael.calcnumerica.core.multi.IntegralMultiple.integrar(uno, listOf(lim(0.0, 2 * Math.PI), lim(0.0, 1.0)), es.rafael.calcnumerica.core.multi.Coordenadas.POLARES) as Resultado.Exito).valor.valor
        assertEquals(Math.PI, disco, 1e-13)
    }

    @Test
    fun laProyeccion3DYElOrdenDelPintorDanEnARTLoMismoQueEnLaJvm() {
        val frente = es.rafael.calcnumerica.core.plot.Camara(0.0, 0.0, perspectiva = 0.0)
        val p = frente.proyectar(1.0, 0.0, 1.0)
        assertEquals(1.0, p[0], 1e-15); assertEquals(1.0, p[1], 1e-15); assertEquals(0.0, p[2], 1e-15)
        assertEquals(listOf(2, 0, 3, 1), es.rafael.calcnumerica.core.plot.OrdenPintor.orden(doubleArrayOf(-0.5, 0.9, -1.2, 0.1)).toList())
        val s = (es.rafael.calcnumerica.core.plot.MallaSuperficie.muestrear(es.rafael.calcnumerica.core.deriv.FuncionMultivariable { kotlin.math.sin(it[0]) * kotlin.math.cos(it[1]) }, -Math.PI, Math.PI, -Math.PI, Math.PI, 60) as Resultado.Exito).valor
        assertEquals(3600, s.fotograma(es.rafael.calcnumerica.core.plot.Camara.Inicial).ordenCeldas.size)
    }

    @Test
    fun elConversorYElCuadernoDanEnARTLoMismoQueEnLaJvm() {
        // el conversor depende de Double.toString y de leer decimales: en ART deben dar el redondeo correcto
        fun conv(v: Double, m: M, de: String, a: String) =
            (es.rafael.calcnumerica.core.units.Conversor.convertir(v, m.unidad(de)!!, m.unidad(a)!!) as Resultado.Exito).valor.valor
        assertEquals(77.0, conv(25.0, M.TEMPERATURA, "C", "F"))
        assertEquals(3.6e6, conv(1.0, M.ENERGIA, "kWh", "J"))
        assertEquals(10.0, conv(18.0, M.DIFERENCIA_TEMPERATURA, "dF", "dC"))
        assertEquals(1024.0, conv(1.0, M.INFORMACION, "KiB", "B"))
        assertEquals(1000.0, conv(1.0, M.INFORMACION, "kB", "B"))
        assertEquals(1609.344, conv(1.0, M.LONGITUD, "mi", "m"))
        assertEquals(101325.0, conv(1.0, M.PRESION, "atm", "Pa"))
        assertEquals(100.0, conv(0.1, M.LONGITUD, "km", "m"))
        assertEquals(Math.PI, conv(180.0, M.ANGULO, "deg", "rad"))
        assertIs<Resultado.Fallo>(es.rafael.calcnumerica.core.units.Conversor.convertir(-300.0, M.TEMPERATURA.unidad("C")!!, M.TEMPERATURA.unidad("K")!!))
        val rng = es.rafael.calcnumerica.core.common.Rng(7)
        for (m in M.entries) for (de in m.unidades) for (a in m.unidades) {
            val v = if (m == M.TEMPERATURA) conv(1.0 + 999.0 * rng.siguienteDouble(), m, "K", de.id) else 1e-6 + 1e6 * rng.siguienteDouble()
            val vuelta = conv(conv(v, m, de.id, a.id), m, a.id, de.id)
            assertTrue(Math.abs(vuelta - v) <= 8 * Math.ulp(if (m == M.TEMPERATURA) maxOf(Math.abs(v), 500.0) else v), "$m ${de.id} ${a.id}")
        }
        // el cuaderno: una cadena de 250 celdas y el recálculo de solo lo afectado
        val c = es.rafael.calcnumerica.core.notebook.Cuaderno()
        val T = es.rafael.calcnumerica.core.notebook.TipoCelda.EXPRESION
        var celdas = (1..250).map { k -> es.rafael.calcnumerica.core.notebook.CeldaFuente(k.toLong(), T, if (k == 1) "c1 = 1" else "c$k = c${k - 1} + 1") }
        c.sincronizar(celdas)
        assertEquals(250, c.recalcular().size)
        celdas = celdas.toMutableList().also { it[199] = it[199].copy(texto = "c200 = 0") }
        c.sincronizar(celdas)
        assertEquals(51, c.recalcular().size)
        val ultima = c.estados[250L] as es.rafael.calcnumerica.core.notebook.EstadoCelda.Calculada
        assertEquals(50.0, (ultima.valor as Valor.Escalar).valor)
    }

    @Test
    fun elLaboratorioDeConvergenciaYLaSensibilidadDanEnARTLoMismoQueEnLaJvm() {
        val trapecio = es.rafael.calcnumerica.core.common.LaboratorioConvergencia.estudiar(
            MetodoId.INTEG_TRAPECIO, 2, 8,
            paso = { k -> val n = 2L shl k; 1.0 / n to n },
            aproximar = { _, n -> Trabajo { c -> es.rafael.calcnumerica.core.quad.Compuestas.integrar(MetodoId.INTEG_TRAPECIO, es.rafael.calcnumerica.core.roots.FuncionEscalar { Math.exp(it) }, 0.0, 1.0, n!!.toInt(), c) } },
            referencia = Math.E - 1, ctx = ContextoLimitado(Limites.Predeterminados),
        ) as Resultado.Exito
        assertEquals(2.0, trapecio.valor.ordenFinal!!, 0.02)
        val raiz = es.rafael.calcnumerica.core.common.AnalisisSensibilidad.barrer(
            "λ", 1.0, 9.0, 5, MetodoId.BRENT,
            problema = { l -> Trabajo { c -> es.rafael.calcnumerica.core.roots.Brent.resolver(es.rafael.calcnumerica.core.roots.FuncionEscalar { it * it - l }, 0.0, 10.0, es.rafael.calcnumerica.core.roots.ParametrosRaiz(), c) } },
            ctx = ContextoLimitado(Limites.Predeterminados),
        ) as Resultado.Exito
        for (p in raiz.valor.puntos) assertEquals(0.5, p.condicion!!, 1e-6)
    }

    /** Prácticas (fase 14B): la misma semilla da en ART exactamente la misma práctica que en la JVM (la huella guardada desde la JVM). */
    @Test
    fun lasPracticasConSemillaSonLasMismasQueEnLaJvm() {
        assertEquals(es.rafael.calcnumerica.core.testutil.HuellaPractica.guardada(), es.rafael.calcnumerica.core.testutil.HuellaPractica.de(es.rafael.calcnumerica.core.testutil.HuellaPractica.referencia()))
    }

    /** Fourier (fase 17F): la FFT de Bluestein con n primo coincide con la DFT directa en ART, y el pico y el filtro dan lo de la JVM. */
    @Test
    fun laFftElEspectroYElFiltroFuncionanEnArt() {
        val n = 97
        val y = DoubleArray(n) { Math.sin(0.3 * it * it) }
        val (fr, fi) = es.rafael.calcnumerica.core.signal.Fft.transformar(y, DoubleArray(n))
        for (k in 0 until n) {
            var r = 0.0
            var i = 0.0
            for (j in 0 until n) { val a = -2 * Math.PI * ((k.toLong() * j) % n) / n; r += y[j] * Math.cos(a); i += y[j] * Math.sin(a) }
            assertTrue(Math.hypot(fr[k] - r, fi[k] - i) < 1e-11, "k = $k")
        }
        val s = DoubleArray(200) { Math.sin(2 * Math.PI * 5 * it / 100.0) + 0.5 * Math.sin(2 * Math.PI * 30 * it / 100.0) }
        val e = (es.rafael.calcnumerica.core.signal.Espectros.calcular(s, 100.0, es.rafael.calcnumerica.core.signal.Ventana.HANN) as Resultado.Exito).valor
        assertEquals(5.0, e.frecuenciaDominante, 1e-9)
        assertEquals(1.0, e.amplitudDominante, 1e-9)
        val f = (es.rafael.calcnumerica.core.signal.Filtros.filtrar(s, 100.0, es.rafael.calcnumerica.core.signal.TipoFiltro.PASO_BAJO, 10.0, null) as Resultado.Exito).valor
        for (k in 0 until 200) assertEquals(Math.sin(2 * Math.PI * 5 * k / 100.0), f.filtrada[k], 1e-10)
    }

    /** EDP (fase 17G): Crank–Nicolson, salto de rana y Poisson dan en ART las soluciones de referencia. */
    @Test
    fun lasEdpDanLasSolucionesDeReferenciaEnArt() {
        val cero = es.rafael.calcnumerica.core.pde.Frontera.Dirichlet { 0.0 }
        val calor = (es.rafael.calcnumerica.core.pde.Calor.resolver(
            es.rafael.calcnumerica.core.pde.ProblemaCalor(1.0, 0.0, 1.0, 0.1, { x -> Math.sin(Math.PI * x) }, cero, cero), 40, 40,
            es.rafael.calcnumerica.core.pde.EsquemaCalor.CRANK_NICOLSON,
        ) as Resultado.Exito).valor
        assertEquals(Math.exp(-Math.PI * Math.PI * 0.1), calor.final[20], 1e-3)
        val onda = (es.rafael.calcnumerica.core.pde.Onda.resolver(
            es.rafael.calcnumerica.core.pde.ProblemaOnda(1.0, 0.0, 1.0, 1.0, { x -> Math.sin(Math.PI * x) }, { 0.0 }, cero, cero), 4, 4,
        ) as Resultado.Exito).valor
        assertEquals(-1.0, onda.final[2], 1e-12) // C = 1: exacto en los nodos
        val poisson = (es.rafael.calcnumerica.core.pde.Poisson.resolver(
            es.rafael.calcnumerica.core.pde.ProblemaPoisson(0.0, 1.0, 0.0, 1.0, { _, _ -> 4.0 }, es.rafael.calcnumerica.core.pde.Frontera.Dirichlet { y -> y * y },
                es.rafael.calcnumerica.core.pde.Frontera.Dirichlet { y -> 1 + y * y }, es.rafael.calcnumerica.core.pde.Frontera.Dirichlet { x -> x * x },
                es.rafael.calcnumerica.core.pde.Frontera.Dirichlet { x -> x * x + 1 }), 8, 8,
        ) as Resultado.Exito).valor
        for (j in 0..8) for (i in 0..8) assertEquals(poisson.x[i] * poisson.x[i] + poisson.y[j] * poisson.y[j], poisson.u[j][i], 1e-10)
    }

    /** Fase 19D: las funciones especiales en ART frente a mpmath, con la misma tolerancia que en la JVM (1e-14 relativo; absoluto cerca de los ceros). */
    @Test
    fun lasFuncionesEspecialesDanLasReferenciasEnArt() {
        val r = es.rafael.calcnumerica.core.testutil.ReferenciasEspeciales
        val tablas = listOf(
            Triple("gamma", 1, r.GAMMA), Triple("lgamma", 1, r.LGAMMA), Triple("beta", 2, r.BETA), Triple("erf", 1, r.ERF), Triple("erfc", 1, r.ERFC),
            Triple("erfinv", 1, r.ERFINV), Triple("besselj", 2, r.BESSEL_J), Triple("bessely", 2, r.BESSEL_Y), Triple("besseli", 2, r.BESSEL_I),
            Triple("besselk", 2, r.BESSEL_K), Triple("zeta", 1, r.ZETA), Triple("ellipk", 1, r.ELLIP_K), Triple("ellipe", 1, r.ELLIP_E),
        )
        var puntos = 0
        for ((nombre, aridad, filas) in tablas) for (fila in filas) {
            val args = fila.copyOfRange(0, aridad)
            val v = es.rafael.calcnumerica.core.special.Especiales.evaluar(nombre, args)
            assertCercano(fila[aridad], v, tolRel = 1e-14, tolAbs = 2e-15 * fila[aridad + 1], mensaje = "$nombre(${args.joinToString()}) en ART")
            puntos++
        }
        for ((rama, filas) in listOf(0 to r.LAMBERT_W0, -1 to r.LAMBERT_WM1)) for (fila in filas) {
            assertCercano(fila[1], es.rafael.calcnumerica.core.special.LambertW.w(fila[0], rama), tolRel = 1e-14, tolAbs = 2e-15 * fila[2], mensaje = "lambertw(${fila[0]}, $rama) en ART")
            puntos++
        }
        assertTrue(puntos > 450)
        // y por el intérprete, con el error del polo
        val i = Interprete()
        assertCercano(2.404825557695773, (i.ejecutar("solve(besselj(0, x), x, 2, 3)") as Resultado.Exito).valor.let { (it as Valor.Escalar).valor }, tolRel = 1e-15)
        assertTrue("polo" in (i.ejecutar("gamma(-2)") as Resultado.Fallo).error.mensaje)
    }

    /** Fase 28A: las especiales nuevas en ART frente a mpmath (los polinomios, frente a su fórmula exacta), con las tolerancias de la JVM. */
    @Test
    fun lasEspecialesDeLa28ADanLasReferenciasEnArt() {
        val r = es.rafael.calcnumerica.core.testutil.ReferenciasEspeciales28
        val tablas = listOf(
            Triple("fresnelc", 1, r.FRESNEL_C), Triple("fresnels", 1, r.FRESNEL_S), Triple("airyai", 1, r.AIRY_AI), Triple("airybi", 1, r.AIRY_BI),
            Triple("ei", 1, r.EI), Triple("expint", 1, r.E1), Triple("sinint", 1, r.SI), Triple("cosint", 1, r.CI), Triple("digamma", 1, r.DIGAMMA),
            Triple("legendre", 2, r.LEGENDRE), Triple("chebyshevt", 2, r.CHEBYSHEV_T), Triple("chebyshevu", 2, r.CHEBYSHEV_U),
            Triple("hermite", 2, r.HERMITE), Triple("laguerre", 2, r.LAGUERRE),
        )
        var puntos = 0
        for ((nombre, aridad, filas) in tablas) for (fila in filas) {
            val args = fila.copyOfRange(0, aridad)
            val v = es.rafael.calcnumerica.core.special.Especiales.evaluar(nombre, args)
            val tol = if (aridad == 2) 4 * (args[0] + 1) * 2.2e-16 else 1e-14
            assertCercano(fila[aridad], v, tolRel = tol, tolAbs = tol / 5 * fila[aridad + 1], mensaje = "$nombre(${args.joinToString()}) en ART")
            puntos++
        }
        assertTrue(puntos > 400)
        val i = Interprete()
        assertCercano(-2.338107410459767, (i.ejecutar("solve(airyai(x), x, -3, -2)") as Resultado.Exito).valor.let { (it as Valor.Escalar).valor }, tolRel = 1e-15)
        assertTrue("x > 0" in (i.ejecutar("expint(-1)") as Resultado.Fallo).error.mensaje)
    }

    /** Fase 28B–28F en ART: Gauss con peso y oscilatorias frente a mpmath, sqrtm y logm, Fibonacci y Leontief, con las tolerancias de la JVM. */
    @Test
    fun lasHerramientasDeLa28DanLoMismoEnArt() {
        val ctx = es.rafael.calcnumerica.core.common.ContextoLimitado(es.rafael.calcnumerica.core.common.Limites.Predeterminados)
        val contexto = es.rafael.calcnumerica.core.expr.Contexto()
        fun f(t: String): es.rafael.calcnumerica.core.roots.FuncionEscalar {
            val c = (es.rafael.calcnumerica.core.expr.CompiladorReal.compilar(t, listOf("x"), contexto) as es.rafael.calcnumerica.core.expr.Analizado.Ok).valor
            return es.rafael.calcnumerica.core.roots.FuncionEscalar { x -> c.evaluar(doubleArrayOf(x)) }
        }
        val q = es.rafael.calcnumerica.core.testutil.ReferenciasCuadraturas28
        for (caso in q.INTEGRALES) {
            val r = es.rafael.calcnumerica.core.quad.GaussPeso.integrar(f(caso[4] as String), es.rafael.calcnumerica.core.quad.PesoGauss.valueOf(caso[0] as String), caso[3] as Int, caso[1] as Double, caso[2] as Double, ctx)
            val v = (r as Resultado.Exito).valor.valor
            assertTrue(Math.abs(v - caso[5] as Double) <= r.errorEstimado!!.absoluto!! + 4e-16 * Math.abs(caso[5] as Double), "${caso[4]} en ART: $v")
        }
        for (caso in q.OSCILATORIAS) {
            val r = es.rafael.calcnumerica.core.quad.OscilatoriaInfinita.integrar(f(caso[3] as String), caso[0] as Double, caso[1] as Double, caso[2] as Boolean, es.rafael.calcnumerica.core.quad.ParametrosIntegral(0.0, 1e-10), ctx)
            assertCercano(caso[4] as Double, (r as Resultado.Exito).valor.valor, tolRel = 1e-9, tolAbs = 1e-9, mensaje = "oscilatoria ${caso[3]} en ART")
        }
        val giro = Valor.Matriz(2, 2, doubleArrayOf(0.0, -1.0, 1.0, 0.0))
        val l = (es.rafael.calcnumerica.core.linalg.FuncionesMatriz.logm(giro) as Resultado.Exito).valor.valor
        assertEquals(Math.PI / 2, l[1, 0], 1e-14)
        val raiz = (es.rafael.calcnumerica.core.linalg.FuncionesMatriz.sqrtm(Valor.Matriz(2, 2, doubleArrayOf(5.0, 1.0, -2.0, 4.0))) as Resultado.Exito)
        assertTrue(raiz.comprobacion!!.superada)
        val fib = (es.rafael.calcnumerica.core.series.Recurrencias.escalar(doubleArrayOf(1.0, 1.0), doubleArrayOf(0.0, 1.0), 70, ctx) as Resultado.Exito).valor
        assertEquals(190392490709135.0, fib.orbita[70][0], 0.0)
        assertCercano(190392490709135.0, fib.cerrada(70)!!, tolRel = 1e-14)
        val leo = (es.rafael.calcnumerica.core.linalg.Leontief.resolver(Valor.Matriz(3, 3, doubleArrayOf(0.5, 0.4, 0.2, 0.2, 0.3, 0.1, 0.1, 0.1, 0.3)), doubleArrayOf(50.0, 30.0, 20.0)) as Resultado.Exito).valor
        assertCercano(6100.0 / 27, leo.produccion[0], tolRel = 1e-13)
    }

    /**
     * Fase 26 en ART: Leslie, el péndulo exacto y la energía del doble péndulo, Gauss con hilos, la binomial con semilla (la misma secuencia que en
     * la JVM), Hardy–Weinberg, Hodgkin–Huxley y FitzHugh–Nagumo, Crank–Nicolson, Colebrook y Black–Scholes, con las tolerancias de la JVM.
     */
    @Test
    fun lasHerramientasDeLa26DanLoMismoEnArt() {
        val ctx = es.rafael.calcnumerica.core.common.ContextoLimitado(es.rafael.calcnumerica.core.common.Limites.Predeterminados)
        val ref = es.rafael.calcnumerica.core.testutil.ReferenciasFase26
        // 26B
        val l = (es.rafael.calcnumerica.core.bio.Leslie.analizar(Valor.Matriz(4, 4, ref.LESLIE_EDADES4), doubleArrayOf(1.0, 1.0, 1.0, 1.0), 50) as Resultado.Exito).valor
        assertEquals(ref.LESLIE_EDADES4_LAMBDA, l.lambda, 1e-14 * l.lambda)
        assertEquals(1.0, l.elasticidades.aArray().sum(), 1e-14)
        // 26D
        val p = (es.rafael.calcnumerica.core.physics.Mecanica.pendulo(1.0, 9.81, Math.PI / 2) as Resultado.Exito)
        assertEquals(ref.PENDULO_COCIENTES[3][1], p.valor.cociente, 1e-14)
        assertTrue(p.comprobacion!!.superada)
        val dp = (es.rafael.calcnumerica.core.physics.Mecanica.doblePendulo(es.rafael.calcnumerica.core.physics.ParametrosDoblePendulo(1.0, 1.0, 1.0, 1.0, 9.81), 2.0, -0.5, 0.0, 0.0, 10.0, 1e-3) as Resultado.Exito).valor
        assertTrue(dp.derivaMaxima < 1e-9, "deriva en ART ${dp.derivaMaxima}")
        // 26E
        val g = (es.rafael.calcnumerica.core.physics.Electrostatica.campo(emptyList(), listOf(es.rafael.calcnumerica.core.physics.Fuente(0.0, 0.0, 2e-9), es.rafael.calcnumerica.core.physics.Fuente(0.3, 0.2, -1e-9)), false, es.rafael.calcnumerica.core.plot.Vista(-2.0, 2.0, -2.0, 2.0), circulo = doubleArrayOf(0.0, 0.0, 1.0)) as Resultado.Exito)
        assertTrue(g.comprobacion!!.superada)
        // 26G: la binomial con semilla da en ART la secuencia de la JVM
        val rng = es.rafael.calcnumerica.core.common.Rng(2026)
        assertEquals(listOf(399, 422, 402, 399, 393, 399, 392, 396, 7, 4, 4, 5), List(8) { rng.siguienteBinomial(1000, 0.4) } + List(4) { rng.siguienteBinomial(20, 0.3) })
        for (f in ref.HARDY_WEINBERG) {
            val hw = (es.rafael.calcnumerica.core.bio.Genetica.hardyWeinberg(f[0].toLong(), f[1].toLong(), f[2].toLong()) as Resultado.Exito).valor
            assertEquals(f[5], hw.pValorExacto, 1e-11)
        }
        // 26H
        assertEquals(ref.HH_REPOSO, es.rafael.calcnumerica.core.bio.Neuronas.equilibrio(es.rafael.calcnumerica.core.bio.ModeloNeurona.HODGKIN_HUXLEY, 0.0)[0], 1e-9)
        val fhn = (es.rafael.calcnumerica.core.bio.Neuronas.barrido(es.rafael.calcnumerica.core.bio.ModeloNeurona.FITZHUGH_NAGUMO, 0.0, 1.0, 5, 100.0) as Resultado.Exito).valor
        assertEquals(ref.FHN_HOPF, fhn.hopf!!, 1e-9)
        // 26J
        val sch = (es.rafael.calcnumerica.core.physics.SchrodingerTiempo.evolucionar({ 0.0 }, 1.0, -30.0, 30.0, 600, es.rafael.calcnumerica.core.physics.PaqueteGaussiano(0.0, 2.0, 1.0), 0.02, 5.0, false, 0.0) as Resultado.Exito)
        assertTrue(sch.comprobacion!!.superada, sch.comprobacion.toString())
        // 26N
        for (f in ref.COLEBROOK) assertEquals(f[2], es.rafael.calcnumerica.core.physics.Tuberias.colebrook(f[0], f[1], ctx)!!, 1e-14 * f[2])
        // 26P
        for (f in ref.BLACK_SCHOLES) {
            val o = es.rafael.calcnumerica.core.finance.Opcion(f[0], f[1], f[2], f[3], f[4], call = f[5] == 1.0, americana = false)
            assertEquals(f[6], es.rafael.calcnumerica.core.finance.Opciones.blackScholes(o), 1e-13 * f[6])
        }
    }

    /** Fase 19E: vectores y datos en ART (producto exacto de Dekker, escalado por potencias de 2, ángulo de Kahan y sumas compensadas). */
    @Test
    fun lasFuncionesDeVectoresDanLoMismoEnArt() {
        val i = Interprete()
        fun numero(t: String) = ((i.ejecutar(t) as Resultado.Exito).valor as Valor.Escalar).valor
        fun vector(t: String) = ((i.ejecutar(t) as Resultado.Exito).valor as Valor.Vector).aArray()
        assertEquals(1.0, numero("dot([1e16, 1, -1e16], [1, 1, 1])"))
        assertEquals(2.0, numero("dot([1e300, 1, -1e300], [1, 2, 1])"))
        assertEquals(listOf(-3.0, 6.0, -3.0), vector("cross([1, 2, 3], [4, 5, 6])").toList())
        assertCercano(1e200 * Math.sqrt(2.0), numero("norm([1e200, 1e200])"), tolRel = 2.3e-16)
        assertEquals(5e-320, numero("norm([3e-320, 4e-320])"), 1e-323)
        assertEquals(4.0, numero("norm([3, -4], inf)"))
        assertEquals(Math.PI / 2, numero("angle([1, 0, 0], [0, 3, 0])"))
        assertCercano(1e-10, numero("angle([1, 0], [1, 1e-10])"), tolRel = 1e-15)
        assertEquals(listOf(-1.0, -0.5, 0.0, 0.5, 1.0), vector("linspace(-1, 1, 5)").toList())
        val x = vector("linspace(0.1, 0.7, 7)")
        assertEquals(0.1, x.first())
        assertEquals(0.7, x.last())
        assertEquals(1.0, vector("cumsum([0.1, 0.1, 0.1, 0.1, 0.1, 0.1, 0.1, 0.1, 0.1, 0.1])").last())
        assertCercano(3.5, numero("x = linspace(0, 1, 10001); trapz(x, 3x + linspace(2, 2, 10001))"), tolRel = 4.5e-16)
        assertTrue("longitud" in (i.ejecutar("dot([1, 2], [1, 2, 3])") as Resultado.Fallo).error.mensaje)
    }

    @Test
    fun losNumerosAleatoriosYMonteCarloDanLosMismosBitsQueEnLaJvm() {
        // fase 19F: SplitMix64 con la normal de Marsaglia (StrictMath.log) y los enteros sin sesgo: las referencias son las de la JVM, bit a bit
        val r = es.rafael.calcnumerica.core.common.Rng(7)
        assertEquals(listOf(0.3898297483912715, 0.01678829452815611, 0.9007606806068834), List(3) { r.siguienteDouble() })
        val n = es.rafael.calcnumerica.core.common.Rng(7)
        var s = 0.0
        repeat(10_000) { s += n.siguienteNormal() }
        assertEquals(-4583671281094679325L, s.toRawBits())
        val q = es.rafael.calcnumerica.core.common.Rng(7)
        var e = 0L
        repeat(10_000) { e += q.siguienteEntre(-1000, 1000) }
        assertEquals(-41598L, e)
        val i = Interprete()
        fun numero(t: String) = ((i.ejecutar(t) as Resultado.Exito).valor as Valor.Escalar).valor
        assertEquals(0.3898297483912715, numero("seed(7); rand()"))
        assertEquals(-0.04174152338145233, numero("seed(7); randn()"))
        assertEquals(2.0, numero("seed(7); randi(1, 6)"))
        assertTrue("aleatori" in ((es.rafael.calcnumerica.core.expr.CompiladorReal.compilar("x + rand()", listOf("x"), i.contexto)) as es.rafael.calcnumerica.core.expr.Analizado.Error).error.mensaje)
        // Monte Carlo 1D con semilla y la bola con Halton
        val ctx = es.rafael.calcnumerica.core.common.ContextoLimitado(es.rafael.calcnumerica.core.common.Limites.Predeterminados)
        val mc = es.rafael.calcnumerica.core.quad.MonteCarlo.integrar(
            es.rafael.calcnumerica.core.roots.FuncionEscalar { Math.exp(-it * it) }, 0.0, 1.0, es.rafael.calcnumerica.core.quad.OpcionesMonteCarlo(10_000, 3), ctx,
        ) as Resultado.Exito
        // exp es de la biblioteca (no StrictMath): ART y la JVM pueden diferir en el último bit de alguna evaluación, así que no se exigen los bits
        assertCercano(0.7502220457715325, mc.valor.valor, tolRel = 1e-14)
        val c = es.rafael.calcnumerica.core.deriv.FuncionMultivariable { 1.0 }
        fun k(v: Double) = es.rafael.calcnumerica.core.deriv.FuncionMultivariable { v }
        val bola = es.rafael.calcnumerica.core.multi.MonteCarloMultiple.integrar(
            c, listOf(es.rafael.calcnumerica.core.multi.Limite(k(0.0), k(2 * Math.PI)), es.rafael.calcnumerica.core.multi.Limite(k(0.0), k(Math.PI)), es.rafael.calcnumerica.core.multi.Limite(k(0.0), k(1.0))),
            es.rafael.calcnumerica.core.multi.Coordenadas.ESFERICAS, es.rafael.calcnumerica.core.quad.OpcionesMonteCarlo(10_000, 3, es.rafael.calcnumerica.core.quad.Muestreo.HALTON), ctx,
        ) as Resultado.Exito
        assertCercano(4.186975552470885, bola.valor.valor, tolRel = 1e-14)
    }

    @Test
    fun lasIteracionesDeLaLogisticaDanLasReferenciasAnaliticas() {
        // fase 19H: el ciclo 2 con r = 3,2, su multiplicador, λ = ln 2 con r = 4 y los cambios de período 1 → 2 → 4 (en ART)
        val g = es.rafael.calcnumerica.core.series.Aplicacion { x, r -> r * x * (1 - x) }
        val ctx = { ContextoLimitado(Limites.Predeterminados) }
        val o = (es.rafael.calcnumerica.core.series.Iteraciones.orbita(g, 3.2, 0.1, 50, 0.0, 1.0, ctx()) as Resultado.Exito).valor
        val raiz = Math.sqrt(0.2 * 4.2)
        assertEquals(2, o.ciclo!!.periodo)
        assertCercano((4.2 - raiz) / 6.4, o.ciclo!!.puntos[0], tolRel = 1e-13)
        assertCercano((4.2 + raiz) / 6.4, o.ciclo!!.puntos[1], tolRel = 1e-13)
        assertCercano(0.16, o.ciclo!!.multiplicador!!, tolRel = 1e-8)
        assertCercano(Math.log(0.16) / 2, o.lyapunov!!, tolRel = 1e-7)
        val caos = (es.rafael.calcnumerica.core.series.Iteraciones.orbita(g, 4.0, 0.3, 50, 0.0, 1.0, ctx()) as Resultado.Exito).valor
        assertCercano(Math.log(2.0), caos.lyapunov!!, tolRel = 0.0, tolAbs = 0.01)
        val b = (es.rafael.calcnumerica.core.series.Iteraciones.bifurcacion(g, 2.5, 3.6, 221, 0.2, 2000, 200, ctx()) as Resultado.Exito).valor
        val c12 = b.cambios.first { it.de == 1 && it.a == 2 }
        assertTrue(c12.rDesde < 3.0 && 3.0 < c12.rHasta)
        val c24 = b.cambios.first { it.de == 2 && it.a == 4 }
        assertTrue(c24.rDesde < 1 + Math.sqrt(6.0) && 1 + Math.sqrt(6.0) < c24.rHasta)
    }

    @Test
    fun elCampoDeDireccionesClasificaLosEquilibriosDeLasReferencias() {
        // fase 19I: Lotka-Volterra (centro lineal en (c/d, a/b) y silla en el origen), péndulo amortiguado (foco estable y sillas en ±π),
        // la silla x′ = x, y′ = −y y la solución y = t + 1 de y′ = y − t por (0, 1), en ART
        val ctx = { ContextoLimitado(Limites.Predeterminados) }
        fun sis(t: String) = (es.rafael.calcnumerica.core.ode.ParserSistema.analizar(t, es.rafael.calcnumerica.core.expr.Contexto()) as Analizado.Ok).valor
        val cd = es.rafael.calcnumerica.core.ode.CampoDirecciones
        val lv = (cd.fases(sis("x' = 2/3*x - 4/3*x*y\ny' = x*y - y"), es.rafael.calcnumerica.core.ode.VentanaPlano(-0.25, 3.0, -0.25, 2.0), 20, ctx()) as Resultado.Exito).valor
        assertEquals(listOf(V.SILLA, V.CENTRO), lv.equilibrios.map { it.tipo })
        assertCercano(1.0, lv.equilibrios[1].x, tolRel = 1e-12)
        assertCercano(0.5, lv.equilibrios[1].y, tolRel = 1e-12)
        assertCercano(Math.sqrt(2.0 / 3), lv.equilibrios[1].im1, tolRel = 1e-8)
        val pe = (cd.fases(sis("x'' = -sin(x) - 0.5*x'"), es.rafael.calcnumerica.core.ode.VentanaPlano(-4.0, 4.0, -3.0, 3.0), 20, ctx()) as Resultado.Exito).valor
        assertEquals(listOf(V.SILLA, V.FOCO_ESTABLE, V.SILLA), pe.equilibrios.map { it.tipo })
        assertCercano(Math.PI, pe.equilibrios[2].x, tolRel = 1e-12)
        assertCercano(-0.25, pe.equilibrios[1].re1, tolRel = 1e-8)
        val si = (cd.fases(sis("x' = x\ny' = -y"), es.rafael.calcnumerica.core.ode.VentanaPlano(-1.0, 1.0, -1.0, 1.0), 20, ctx()) as Resultado.Exito).valor
        assertEquals(V.SILLA, si.equilibrios.single().tipo)
        val s1 = sis("y' = y - t")
        val tr = (cd.trayectoria(s1, es.rafael.calcnumerica.core.ode.VentanaPlano(-2.0, 2.0, -2.0, 3.0), 0.0, 1.0, null, ctx()) as Resultado.Exito).valor
        for (k in tr.xs.indices) assertCercano(tr.xs[k] + 1, tr.ys[k], tolRel = 1e-7, tolAbs = 1e-7)
    }

    @Test
    fun laPropagacionDeIncertidumbresYSuMonteCarloDanLoMismoQueEnLaJvm() {
        // fase 19G: el péndulo con unidades, las dependencias y Monte Carlo (SplitMix64 + Marsaglia con StrictMath: las muestras son las de la JVM;
        // pow y la división pueden diferir en el último bit, así que se compara a 1e-12)
        val i = Interprete()
        i.ejecutar("L = (1.000±0.002){m}; T = (2.006±0.004){s}")
        val g = (i.ejecutar("mc(4*pi^2*L/T^2, 20000)") as Resultado.Exito).valor as Valor.Incierto
        assertTrue(g.central is Valor.Magnitud)
        assertCercano(9.810652192067229, g.valorSI, tolRel = 1e-14)
        assertCercano(0.04376961786951374, g.incertidumbre, tolRel = 1e-12)
        val m = g.monteCarlo!!
        assertEquals(20_000, m.validas)
        assertCercano(9.810470179874473, m.media, tolRel = 1e-12)
        assertCercano(0.043551318848363094, m.desviacion, tolRel = 1e-9)
        assertCercano(9.726341151284657, m.inferior, tolRel = 1e-12)
        assertCercano(9.896179845391968, m.superior, tolRel = 1e-12)
        assertTrue(!m.apartaLineal)
        val z = (i.ejecutar("z = 0.1±0.05; mc(1/z, 20000)") as Resultado.Exito).valor as Valor.Incierto
        assertEquals(5.0, z.incertidumbre)
        assertTrue(z.monteCarlo!!.apartaLineal)
        assertCercano(14.98524886490334, z.monteCarlo!!.media, tolRel = 1e-9)
        // x − x es exacto
        val d = (i.ejecutar("L - L") as Resultado.Exito).valor as Valor.Incierto
        assertEquals(0.0, d.incertidumbre)
    }

    @Test
    fun laRegresionMultipleLaCorrelacionYElAnovaDanLoCertificadoEnArt() {
        // fase 21J: Longley y SiRstv del NIST StRD, y las p exactas por permutación
        val ctx = { ContextoLimitado(Limites.Predeterminados) }
        fun tabla(t: String) = t.lines().drop(1).map { l -> l.split(',').map { it.toDouble() } }
        val l = tabla(es.rafael.calcnumerica.nativa.ui.estadistica.EJEMPLO_LONGLEY)
        val y = DoubleArray(l.size) { l[it][0] }
        val xs = (1..6).map { j -> DoubleArray(l.size) { l[it][j] } }
        val m = (es.rafael.calcnumerica.core.stats.RegresionMultiple.ajustar(y, xs, (1..6).map { "x$it" }, ctx()) as Resultado.Exito).valor
        val coef = doubleArrayOf(-3482258.63459582, 15.0618722713733, -0.358191792925910E-01, -2.02022980381683, -1.03322686717359, -0.511041056535807E-01, 1829.15146461355)
        for (k in 0..6) assertCercano(coef[k], m.coeficientes[k], tolRel = 1e-7)
        assertCercano(304.854073561965, m.sigma!!, tolRel = 1e-8)
        val a = tabla(es.rafael.calcnumerica.nativa.ui.estadistica.EJEMPLO_ANOVA)
        val an = (es.rafael.calcnumerica.core.stats.Anova.deColumnas(DoubleArray(a.size) { a[it][1] }, DoubleArray(a.size) { a[it][0] }, ctx()) as Resultado.Exito).valor
        assertCercano(1.18046237440255, an.f, tolRel = 1e-9)
        assertCercano(5.11462616000000E-02, an.scEntre, tolRel = 1e-9)
        val c = tabla(es.rafael.calcnumerica.nativa.ui.estadistica.EJEMPLO_CORRELACION)
        val co = (es.rafael.calcnumerica.core.stats.Correlacion.calcular(DoubleArray(c.size) { c[it][0] }, DoubleArray(c.size) { c[it][1] }, ctx()) as Resultado.Exito).valor
        assertCercano(23.0 / 5040, co.pSpearman, tolRel = 1e-14)
        assertCercano(37.0 / 6720, co.pKendall, tolRel = 1e-13)
        assertCercano(0.001643791099857062004, co.pPearson, tolRel = 1e-11)
    }

    @Test
    fun elNucleoSimbolicoDaLaMismaFormaCanonicaYLaMismaEquivalenciaEnArt() {
        // fase 22A: la forma canónica, la ida y vuelta al lenguaje y la comprobación por evaluación (doubles en ART, racionales exactos)
        fun e(t: String) = (es.rafael.calcnumerica.core.symbolic.Simbolico.leer(t) as es.rafael.calcnumerica.core.expr.Analizado.Ok).valor
        assertEquals(e("4x + 2y"), e("x + 2*y + 3*x"))
        assertEquals(es.rafael.calcnumerica.core.symbolic.Expr.CERO, e("(x + 1) - (1 + x)"))
        assertEquals("x^2 - 3*x + 2", es.rafael.calcnumerica.core.symbolic.Simbolico.aTexto(e("2 - 3x + x^2")))
        val s = es.rafael.calcnumerica.core.symbolic.Supuestos()
        assertTrue(es.rafael.calcnumerica.core.symbolic.Equivalencia.comprobar(e("sin(x)^2 + cos(x)^2"), e("1"), s).equivalentes)
        assertTrue(es.rafael.calcnumerica.core.symbolic.Equivalencia.comprobar(e("(x + 1)^3"), es.rafael.calcnumerica.core.symbolic.Simbolico.expandir(e("(x + 1)^3")), s).exacta)
        assertTrue(!es.rafael.calcnumerica.core.symbolic.Equivalencia.comprobar(e("sqrt(x^2)"), e("x"), s).equivalentes)
    }

    @Test
    fun elAutoproblemaGeneralizadoDaLoMismoEnArt() {
        // fase 23A: el par denso de mpmath, la bisección de Sturm (Toeplitz) y Lanczos con los valores dobles de Poisson 2D
        val r = es.rafael.calcnumerica.core.testutil.ReferenciasEspectrales
        fun m(a: Array<DoubleArray>) = Valor.Matriz(a.size, a.size, DoubleArray(a.size * a.size) { a[it / a.size][it % a.size] })
        val d = (es.rafael.calcnumerica.core.linalg.Generalizado.denso(m(r.K5), m(r.M5)) as Resultado.Exito).valor
        for (i in 0 until 5) assertCercano(r.LAMBDA5[i], d.valores[i], tolRel = 1e-13)
        val n = 200
        val t = (es.rafael.calcnumerica.core.linalg.Generalizado.tridiagonal(DoubleArray(n) { 2.0 }, DoubleArray(n - 1) { -1.0 }, DoubleArray(n) { 1.0 }, null, es.rafael.calcnumerica.core.linalg.SeleccionAutovalores.Menores(4)) as Resultado.Exito).valor
        for (k in 1..4) assertCercano(4 * Math.sin(k * Math.PI / (2.0 * (n + 1))).let { it * it }, t.valores[k - 1], tolRel = 1e-12)
        val p2 = es.rafael.calcnumerica.core.sparse.Dispersas.poisson2D(15).csr!!
        val l = (es.rafael.calcnumerica.core.sparse.Lanczos.resolver(p2, null, es.rafael.calcnumerica.core.linalg.SeleccionAutovalores.Menores(4)) as Resultado.Exito).valor
        val esperados = (1..15).flatMap { i -> (1..15).map { j -> 4 - 2 * Math.cos(i * Math.PI / 16) - 2 * Math.cos(j * Math.PI / 16) } }.sorted()
        for (k in 0 until 4) assertCercano(esperados[k], l.valores[k], tolRel = 1e-11)
    }

    @Test
    fun sturmLiouvilleDaLoMismoEnArt() {
        // fase 23B: −y″ = λy (n²π²) y p = w = 1 + x frente al cruce de Bessel de mpmath, con su extrapolación
        val d = es.rafael.calcnumerica.core.bvp.Condicion.dirichlet(0.0)
        val r = (es.rafael.calcnumerica.core.bvp.SturmLiouville.resolver(es.rafael.calcnumerica.core.bvp.ProblemaSturmLiouville({ 1.0 }, { 0.0 }, { 1.0 }, 0.0, 1.0, d, d), 400, 3) as Resultado.Exito).valor
        for (n in 1..3) assertCercano(n * n * Math.PI * Math.PI, r.valores[n - 1], tolRel = 1e-4)
        val b = (es.rafael.calcnumerica.core.bvp.SturmLiouville.resolver(es.rafael.calcnumerica.core.bvp.ProblemaSturmLiouville({ 1 + it }, { 0.0 }, { 1 + it }, 0.0, 1.0, d, d), 400, 3) as Resultado.Exito).valor
        for (n in 0 until 3) assertCercano(es.rafael.calcnumerica.core.testutil.ReferenciasEspectrales.BESSEL[n], b.extrapolados[n], tolRel = 1e-7)
    }

    @Test
    fun schrodingerDaLoMismoEnArt() {
        // fase 23C: el oscilador (n + ½), el pozo finito de mpmath y el electrón en 1 nm
        val S = es.rafael.calcnumerica.core.physics.Schrodinger
        val os = (S.resolver(es.rafael.calcnumerica.core.physics.ProblemaSchrodinger({ 0.5 * it * it }, 1.0, es.rafael.calcnumerica.core.physics.UnidadesSchrodinger.ADIMENSIONALES, -10.0, 10.0, false, false), 1600, 3) as Resultado.Exito).valor
        for (n in 0..2) assertCercano(n + 0.5, os.energias[n], tolRel = 1e-4)
        val pf = (S.resolver(es.rafael.calcnumerica.core.physics.ProblemaSchrodinger({ if (Math.abs(it) < 1) 0.0 else 10.0 }, 1.0, es.rafael.calcnumerica.core.physics.UnidadesSchrodinger.ADIMENSIONALES, -6.0, 6.0, false, false), 2400, 3) as Resultado.Exito).valor
        for (n in 0..2) assertCercano(es.rafael.calcnumerica.core.testutil.ReferenciasEspectrales.POZO_FINITO[n], pf.energias[n], tolRel = 2e-3)
        val el = (S.resolver(es.rafael.calcnumerica.core.physics.ProblemaSchrodinger({ 0.0 }, 1.0, es.rafael.calcnumerica.core.physics.UnidadesSchrodinger.ELECTRON_NM_EV, 0.0, 1.0, true, true), 800, 1) as Resultado.Exito).valor
        assertCercano(0.37603, el.energias[0], tolRel = 1e-4)
    }

    @Test
    fun losIntegradoresSimplecticosDanLoMismoEnArt() {
        // fase 23D: Verlet, Yoshida y el punto medio en x″ = −x (sus matrices exactas, mpmath) y la reversibilidad de Kepler
        val ctx = { ContextoLimitado(Limites.Predeterminados) }
        val osc = (es.rafael.calcnumerica.core.ode.ParserSistema.analizar("x'' = -x", es.rafael.calcnumerica.core.expr.Contexto()) as Analizado.Ok).valor
        val esperado = mapOf(
            es.rafael.calcnumerica.core.common.MetodoId.EDO_VERLET to 0.53995125093350849,
            es.rafael.calcnumerica.core.common.MetodoId.EDO_YOSHIDA4 to 0.54030788088984056005,
            es.rafael.calcnumerica.core.common.MetodoId.EDO_PUNTO_MEDIO_IMPLICITO to 0.54100229460035896608,
        )
        for ((m, x) in esperado) {
            val r = (es.rafael.calcnumerica.core.ode.Integrador.resolver(m, osc, 0.0, 1.0, doubleArrayOf(1.0, 0.0), es.rafael.calcnumerica.core.ode.OpcionesEdo(paso = 0.1, comprobar = false), ctx()) as Resultado.Exito).valor
            assertCercano(x, r.final()[0], tolRel = 1e-9)
        }
        val kep = (es.rafael.calcnumerica.core.ode.ParserSistema.analizar("x'' = -x/(x^2 + y^2)^1.5\ny'' = -y/(x^2 + y^2)^1.5", es.rafael.calcnumerica.core.expr.Contexto()) as Analizado.Ok).valor
        val o = es.rafael.calcnumerica.core.ode.OpcionesEdo(paso = 0.01, comprobar = false)
        val ida = (es.rafael.calcnumerica.core.ode.Integrador.resolver(es.rafael.calcnumerica.core.common.MetodoId.EDO_VERLET, kep, 0.0, 10.0, doubleArrayOf(1.0, 0.0, 0.0, 1.2), o, ctx()) as Resultado.Exito).valor.final()
        val vuelta = (es.rafael.calcnumerica.core.ode.Integrador.resolver(es.rafael.calcnumerica.core.common.MetodoId.EDO_VERLET, kep, 10.0, 0.0, ida, o, ctx()) as Resultado.Exito).valor.final()
        for ((i, v) in doubleArrayOf(1.0, 0.0, 0.0, 1.2).withIndex()) assertEquals(v, vuelta[i], 1e-12)
    }

    @Test
    fun losOsciladoresAcopladosDanLoMismoEnArt() {
        // fase 23E: la cadena de 8 masas (fórmula cerrada) y la curva de resonancia de un grado de libertad
        val O = es.rafael.calcnumerica.core.physics.Osciladores
        val cad = O.cadena(DoubleArray(8) { 1.0 }, DoubleArray(9) { 1.0 }, null, true, true).sistema!!
        val m = (O.modos(cad.m, cad.k) as Resultado.Exito).valor
        for (j in 1..8) assertCercano(2 * Math.sin(j * Math.PI / 18), m.omegas[j - 1], tolRel = 1e-13)
        val fr = (O.frecuencia(Valor.Matriz(1, 1, doubleArrayOf(2.0)), Valor.Matriz(1, 1, doubleArrayOf(8.0)), Valor.Matriz(1, 1, doubleArrayOf(0.4)), doubleArrayOf(3.0), 1.7, 2.7, 2) as Resultado.Exito).valor
        assertCercano(3 / Math.sqrt((8 - 2 * 1.7 * 1.7) * (8 - 2 * 1.7 * 1.7) + 0.68 * 0.68), fr.amplitud[0][0], tolRel = 1e-12)
    }

    @Test
    fun losNCuerposDanLoMismoEnArt() {
        // fase 23F: Kepler circular (periodo y vuelta) y la colisión frontal en el instante de la caída radial
        val N = es.rafael.calcnumerica.core.physics.NCuerpos
        val C = { m: Double, x: Double, vy: Double, r: Double -> es.rafael.calcnumerica.core.physics.Cuerpo(m, doubleArrayOf(x, 0.0), doubleArrayOf(0.0, vy), r) }
        val kep = listOf(C(1.0, -0.5, -Math.sqrt(2.0) / 2, 0.0), C(1.0, 0.5, Math.sqrt(2.0) / 2, 0.0))
        val o = (N.integrar(es.rafael.calcnumerica.core.physics.ProblemaNCuerpos(kep, 2, 1.0), es.rafael.calcnumerica.core.common.MetodoId.EDO_RK45, 2 * Math.PI * Math.sqrt(0.5), rtol = 1e-11) as Resultado.Exito).valor
        assertCercano(0.5, o.posiciones.last()[2], tolRel = 1e-7)
        val col = listOf(C(1.0, -5.0, 0.0, 0.5), C(1.0, 5.0, 0.0, 0.5))
        val c = (N.integrar(es.rafael.calcnumerica.core.physics.ProblemaNCuerpos(col, 2, 1.0), es.rafael.calcnumerica.core.common.MetodoId.EDO_RK45, 40.0, rtol = 1e-11) as Resultado.Exito).valor
        val x = 0.1
        assertCercano(Math.sqrt(1000.0 / 4) * (Math.sqrt(x * (1 - x)) + Math.acos(Math.sqrt(x))), c.eventos.single().t, tolRel = 1e-7)
    }

    @Test
    fun laMallaYLosElementosFinitosDanLoMismoEnArt() {
        // fases 23G y 23H: la malla del cuadrado con agujero (áreas, Euler, ángulo) y Poisson fabricado con orden 2 en L²
        val ext = es.rafael.calcnumerica.core.mesh.Poligono(doubleArrayOf(0.0, 1.0, 1.0, 0.0), doubleArrayOf(0.0, 0.0, 1.0, 1.0))
        val ag = es.rafael.calcnumerica.core.mesh.Poligono(doubleArrayOf(0.4, 0.4, 0.6, 0.6), doubleArrayOf(0.4, 0.6, 0.6, 0.4))
        val m = (es.rafael.calcnumerica.core.mesh.Mallador.generar(ext, listOf(ag), es.rafael.calcnumerica.core.mesh.OpcionesMalla(areaMaxima = 0.01)) as Resultado.Exito).valor
        assertCercano(0.96, m.areaTotal(), tolRel = 1e-12)
        assertEquals(2, m.numNodos - m.numAristas + m.numTriangulos + 2)
        assertTrue(m.anguloMinimo() >= 20.0)
        val f = { x: Double, y: Double -> 2 * Math.PI * Math.PI * Math.sin(Math.PI * x) * Math.sin(Math.PI * y) }
        val u = { x: Double, y: Double -> Math.sin(Math.PI * x) * Math.sin(Math.PI * y) }
        val base = (es.rafael.calcnumerica.core.mesh.Mallador.generar(ext, emptyList(), es.rafael.calcnumerica.core.mesh.OpcionesMalla(areaMaxima = 0.02)) as Resultado.Exito).valor
        val est = (es.rafael.calcnumerica.core.fem.Fem2D.estudio(es.rafael.calcnumerica.core.fem.ProblemaFem2D(base, { _, _ -> 1.0 }, { _, _ -> 0.0 }, f, { es.rafael.calcnumerica.core.fem.CondicionFem.Dirichlet { _, _ -> 0.0 } }), 2, u) as Resultado.Exito).valor
        assertEquals(2.0, est.orden(2) { it.errores?.l2 }!!, 0.3)
    }

    @Test
    fun losCircuitosDanLoMismoEnArt() {
        // fase 24A: el puente de Wheatstone (126/17), el pico del RLC (f₀ = 1/(2π√(LC))) y la carga RC con su balance de energía
        val C = es.rafael.calcnumerica.core.physics.Circuitos
        val p = (C.leer("V1 1 0 10\nR1 1 2 100\nR2 1 3 200\nR3 2 0 300\nR4 3 0 400\nR5 2 3 500") as Resultado.Exito).valor
        assertCercano(126.0 / 17, (C.continua(p) as Resultado.Exito).valor.tension("2")!!, tolRel = 1e-13)
        val rlc = (C.leer("V1 1 0 AC 1\nR1 1 2 10\nL1 2 3 10m\nC1 3 0 10u") as Resultado.Exito).valor
        val b = (C.bode(rlc, null, "V(1,2)", 10.0, 1e5, 40) as Resultado.Exito).valor
        assertCercano(1 / (2 * Math.PI * Math.sqrt(1e-7)), b.pico!!.frecuencia, tolRel = 1e-10)
        assertCercano(Math.sqrt(1000.0) / 10, b.q!!, tolRel = 1e-9)
        val rc = (C.leer("V1 1 0 DC 5\nR1 1 2 1k\nC1 2 0 1u") as Resultado.Exito).valor
        val s = (C.transitorio(rc, 5e-3, 1e-6) as Resultado.Exito).valor
        assertCercano(5 * (1 - Math.exp(-5.0)), s.tension("2", s.t.size - 1)!!, tolRel = 1e-6)
        assertTrue(s.residuoBalance < 1e-12)
    }

    @Test
    fun elCalorFisicoDaLoMismoEnArt() {
        // fase 24B: la barra aislada conserva la energía, el estacionario con fuente es exacto y la radiación cumple su balance
        val F = es.rafael.calcnumerica.core.physics.CalorFisico
        val fija = es.rafael.calcnumerica.core.physics.FronteraTermica(es.rafael.calcnumerica.core.physics.TipoFronteraTermica.TEMPERATURA, valor = 0.0)
        val p = es.rafael.calcnumerica.core.physics.ProblemaCalorFisico(0.2, 1.5, 1000.0, 1000.0, { 0.0 }, fija, fija, { _, _ -> 5e4 }, tFinal = 2e6)
        val s = (F.resolver(p, 4, 400, crankNicolson = false) as Resultado.Exito).valor
        assertCercano(166.66666666666666, s.final[2], tolRel = 1e-12)
        val ais = es.rafael.calcnumerica.core.physics.FronteraTermica(es.rafael.calcnumerica.core.physics.TipoFronteraTermica.AISLADO)
        val a = (F.resolver(p.copy(izquierda = ais, derecha = ais, fuente = null, inicial = { 20 + 10 * Math.sin(Math.PI * it / 0.2) }, tFinal = 1e4), 50, 100) as Resultado.Exito).valor
        assertTrue(a.residuoBalance < 1e-12)
        val rad = es.rafael.calcnumerica.core.physics.FronteraTermica(es.rafael.calcnumerica.core.physics.TipoFronteraTermica.RADIACION, tInf = 300.0, emisividad = 0.8)
        val r = (F.resolver(es.rafael.calcnumerica.core.physics.ProblemaCalorFisico(0.1, 1.0, 100.0, 100.0, { 400.0 }, fija.copy(valor = 500.0), rad, tFinal = 2000.0, kelvin = true), 20, 400, crankNicolson = false) as Resultado.Exito).valor
        val tl = r.final.last()
        assertCercano(10 * (500 - tl), 0.8 * F.SIGMA * (tl * tl * tl * tl - 300.0 * 300 * 300 * 300), tolRel = 1e-8)
    }

    @Test
    fun elCrecimientoDaLoMismoEnArt() {
        // fase 24C: el logístico K = 10, r = 2, N₀ = 1 en t = 1 y su recuperación por ajuste
        val C = es.rafael.calcnumerica.core.bio.Crecimiento
        val L = es.rafael.calcnumerica.core.bio.ModeloCrecimiento.LOGISTICO
        val p = es.rafael.calcnumerica.core.bio.ParametrosCrecimiento(1.0, 2.0, 10.0)
        assertCercano(4.508530603792838, C.valor(L, p, 1.0), tolRel = 1e-14)
        val t = DoubleArray(8) { 0.5 * it }
        val n = DoubleArray(8) { C.valor(L, p, t[it]) }
        val a = (C.ajustar(t, n, listOf(L)) as Resultado.Exito).valor.ajustes.single().parametros!!
        assertCercano(10.0, a.k!!, tolRel = 1e-7)
        assertCercano(2.0, a.r, tolRel = 1e-7)
    }

    @Test
    fun lasReaccionesLaEcologiaYLasEpidemiasDanLoMismoEnArt() {
        // fases 24D, 24E y 24F: SIR como reacciones (S + I + R conservado), el equilibrio de Lotka–Volterra y el tamaño final de Kermack–McKendrick
        val red = (es.rafael.calcnumerica.core.reactions.Reacciones.leer("S + I -> 2 I : beta*S*I/N\nI -> R : gamma*I") as Resultado.Exito).valor
        assertTrue(es.rafael.calcnumerica.core.reactions.Reacciones.conservadas(red).single().contentEquals(intArrayOf(1, 1, 1)))
        val pr = (es.rafael.calcnumerica.core.bio.Ecologia.preparar(es.rafael.calcnumerica.core.bio.ModeloEcologico.LOTKA_VOLTERRA, mapOf("alfa" to 1.0, "beta" to 0.5, "gamma" to 0.75, "delta" to 0.25), es.rafael.calcnumerica.core.expr.Contexto()) as Analizado.Ok).valor
        val lv = (es.rafael.calcnumerica.core.bio.Ecologia.simular(pr, doubleArrayOf(4.0, 1.0), 30.0) as Resultado.Exito).valor
        val eq = lv.plano!!.equilibrios.first { it.x > 0.1 && it.y > 0.1 }
        assertCercano(3.0, eq.x, tolRel = 1e-8)
        assertTrue(lv.derivaInvariante!! < 1e-8)
        val p = es.rafael.calcnumerica.core.bio.ProblemaEpidemia(es.rafael.calcnumerica.core.bio.ModeloEpidemia.SIR, false, mapOf("beta" to 0.25, "gamma" to 0.1), 1000.0, doubleArrayOf(999.0, 1.0, 0.0), emptyList())
        val e = (es.rafael.calcnumerica.core.bio.Epidemias.simular(p, 600.0, es.rafael.calcnumerica.core.expr.Contexto()) as Resultado.Exito).valor
        assertCercano(0.8927914279235267, e.tamanoFinal, tolRel = 1e-6)
        val g = (es.rafael.calcnumerica.core.bio.Epidemias.estocastico(p, 100.0, 5, 3, false, es.rafael.calcnumerica.core.expr.Contexto()) as Resultado.Exito).valor
        for (y in g.ensayo.finales) assertEquals(1000.0, y.sum(), 0.0)
    }

    @Test
    fun lasRejillasYLosTejidosDanLoMismoEnArt() {
        // fases 24G y 24H: el planeador se desplaza (1, 1) en 4 generaciones y el balance de nacimientos y muertes es exacto
        val A = es.rafael.calcnumerica.core.grid.Automatas
        val r = es.rafael.calcnumerica.core.grid.Rejilla(10, 10, 2)
        for ((i, j) in listOf(0 to 1, 1 to 2, 2 to 0, 2 to 1, 2 to 2)) r[i, j] = 1
        val e = (A.vida(r, A.leerRegla("B3/S23")!!, 4, es.rafael.calcnumerica.core.grid.BordeRejilla.PERIODICO, es.rafael.calcnumerica.core.grid.Vecindad.MOORE) as Resultado.Exito).valor
        for (i in 0 until 10) for (j in 0 until 10) assertEquals(e.fotogramas[0][i * 10 + j], e.fotogramas[4][((i + 1) % 10) * 10 + (j + 1) % 10])
        val t = (es.rafael.calcnumerica.core.bio.Tejido.simular(es.rafael.calcnumerica.core.bio.ParametrosTejido(filas = 30, columnas = 30, barridos = 20, fraccionB = 0.3, muerte = doubleArrayOf(0.05, 0.05))) as Resultado.Exito).valor
        for (k in t.area.indices) assertEquals(t.area[0] + t.nacimientos[k] - t.muertes[k], t.area[k])
    }
    @Test
    fun elCalculoVectorialYElLenguajeElementoAElementoDanLoMismoEnArt() {
        // fase 25A: 0:0.1:0.3 acaba en 0,3 exacto y (1:5).^2
        val i = es.rafael.calcnumerica.core.expr.Interprete()
        val r = ((i.ejecutar("0:0.1:0.3") as Resultado.Exito).valor as es.rafael.calcnumerica.core.common.Valor.Vector)
        assertEquals(0.3, r[3], 0.0)
        val c = ((i.ejecutar("(1:5).^2") as Resultado.Exito).valor as es.rafael.calcnumerica.core.common.Valor.Vector)
        assertEquals(25.0, c[4], 0.0)
        // fase 25B: longitud 2π, área de la esfera 4π y Gauss con (x, y, z)
        val V = es.rafael.calcnumerica.core.multi.CalculoVectorial
        val circulo = { t: Double -> doubleArrayOf(kotlin.math.cos(t), kotlin.math.sin(t)) }
        assertCercano(2 * Math.PI, (V.longitud(circulo, 0.0, 2 * Math.PI) as Resultado.Exito).valor.valor, tolRel = 1e-10)
        val esfera = { u: Double, v: Double -> doubleArrayOf(kotlin.math.sin(u) * kotlin.math.cos(v), kotlin.math.sin(u) * kotlin.math.sin(v), kotlin.math.cos(u)) }
        assertCercano(4 * Math.PI, (V.area(esfera, 0.0, Math.PI, 0.0, 2 * Math.PI) as Resultado.Exito).valor.valor, tolRel = 1e-10)
        val bola = listOf(
            es.rafael.calcnumerica.core.multi.Limite({ _ -> 0.0 }, { _ -> 2 * Math.PI }), es.rafael.calcnumerica.core.multi.Limite({ _ -> 0.0 }, { _ -> Math.PI }),
            es.rafael.calcnumerica.core.multi.Limite({ _ -> 0.0 }, { _ -> 1.0 }),
        )
        val g = (V.gauss(es.rafael.calcnumerica.core.deriv.CampoVectorial { x -> x.copyOf() }, esfera, 0.0, Math.PI, 0.0, 2 * Math.PI, bola, es.rafael.calcnumerica.core.multi.Coordenadas.ESFERICAS) as Resultado.Exito)
        assertTrue(g.comprobacion!!.superada)
        assertCercano(4 * Math.PI, g.valor.interior, tolRel = 1e-9)
    }
    @Test
    fun laVariableComplejaDaLoMismoEnArt() {
        // fase 25C: residuo de 1/(z² + 1) en i = −i/2, el cero de z⁵ + 3z + 1 en |z| < 1 y ∫ dx/(1 + x²) = π por residuos
        val f = es.rafael.calcnumerica.core.complex.FuncionDeZ { x, y ->
            val br = x * x - y * y + 1; val bi = 2 * x * y; val d = br * br + bi * bi
            if (d == 0.0) null else doubleArrayOf(br / d, -bi / d)
        }
        val VC = es.rafael.calcnumerica.core.complex.VariableCompleja
        val r = (VC.residuo(f, 0.0, 1.0) as Resultado.Exito).valor
        assertEquals(-0.5, r.im, 1e-12)
        assertEquals(1, r.orden)
        val p = es.rafael.calcnumerica.core.complex.FuncionDeZ { x, y ->
            var re = 1.0; var im = 0.0
            repeat(5) { val t = re * x - im * y; im = re * y + im * x; re = t }
            doubleArrayOf(re + 3 * x + 1, im + 3 * y)
        }
        val cp = (VC.cerosYPolos(p, es.rafael.calcnumerica.core.complex.ContornoComplejo.Circulo(0.0, 0.0, 1.0)) as Resultado.Exito).valor
        assertEquals(1, cp.balance)
        assertCercano(-0.3319890295845093, cp.puntos.single().re, tolRel = 1e-12)
        assertCercano(Math.PI, (VC.integralReal(f) as Resultado.Exito).valor.re, tolRel = 1e-12)
    }
    @Test
    fun losGrafosYMarkovYElReconocimientoDanLoMismoEnArt() {
        // fase 25D: π²/6 y √2 se reconocen; fase 25E: flujo máximo 23 = corte, la estacionaria de dos estados y la ruina del jugador
        assertEquals("π²/6", (es.rafael.calcnumerica.core.numtheory.Reconocimiento.reconocer(1.6449340668482264) as Resultado.Exito).valor.candidatos.first().texto)
        assertEquals("√2", (es.rafael.calcnumerica.core.numtheory.Reconocimiento.reconocer(1.4142135623730951) as Resultado.Exito).valor.candidatos.first().texto)
        val A = es.rafael.calcnumerica.core.graph.Arista::class
        val g = es.rafael.calcnumerica.core.graph.Grafo(6, listOf(
            es.rafael.calcnumerica.core.graph.Arista(0, 1, 16.0), es.rafael.calcnumerica.core.graph.Arista(0, 2, 13.0), es.rafael.calcnumerica.core.graph.Arista(1, 3, 12.0),
            es.rafael.calcnumerica.core.graph.Arista(2, 1, 4.0), es.rafael.calcnumerica.core.graph.Arista(2, 4, 14.0), es.rafael.calcnumerica.core.graph.Arista(3, 2, 9.0),
            es.rafael.calcnumerica.core.graph.Arista(3, 5, 20.0), es.rafael.calcnumerica.core.graph.Arista(4, 3, 7.0), es.rafael.calcnumerica.core.graph.Arista(4, 5, 4.0),
        ), dirigido = true)
        assertTrue(A.simpleName != null)
        val f = es.rafael.calcnumerica.core.graph.Grafos.flujoMaximo(g, 0, 5) as Resultado.Exito
        assertEquals(23.0, f.valor.valor, 1e-12)
        assertTrue(f.comprobacion!!.superada)
        val e = (es.rafael.calcnumerica.core.graph.Markov.estacionaria(arrayOf(doubleArrayOf(0.7, 0.3), doubleArrayOf(0.1, 0.9))) as Resultado.Exito).valor
        assertCercano(0.25, e.pi[0], tolRel = 1e-14)
        val P = Array(6) { i -> DoubleArray(6) { j -> if (i == 0 || i == 5) (if (j == i) 1.0 else 0.0) else if (j == i - 1 || j == i + 1) 0.5 else 0.0 } }
        val a = (es.rafael.calcnumerica.core.graph.Markov.absorcion(P) as Resultado.Exito).valor
        assertCercano(0.6, a.probabilidades[2][1], tolRel = 1e-14)
    }
    @Test
    fun losRetardosYLasEstocasticasDanLoMismoEnArt() {
        // fase 25F: y′ = −y(t − 1) con historia 1 da y(2) = −1/2 y y(3) = −1/6; el browniano geométrico con semilla tiene media e^0,5
        val p = es.rafael.calcnumerica.core.ode.ProblemaRetardo({ _, _, r -> doubleArrayOf(-r[0][0]) }, doubleArrayOf(1.0), { doubleArrayOf(1.0) }, 0.0, 3.0)
        val s = (es.rafael.calcnumerica.core.ode.Retardo.resolver(p) as Resultado.Exito).valor
        assertEquals(-0.5, s.valor(2.0)[0], 1e-10)
        assertEquals(-1.0 / 6, s.valor(3.0)[0], 1e-9)
        val g = es.rafael.calcnumerica.core.ode.ProblemaEstocastico({ _, x -> doubleArrayOf(0.5 * x[0]) }, { _, x -> doubleArrayOf(0.3 * x[0]) }, doubleArrayOf(1.0), 0.0, 1.0)
        val m = (es.rafael.calcnumerica.core.ode.Estocasticas.simular(g, es.rafael.calcnumerica.core.ode.EsquemaEde.MILSTEIN, 200, 4000, 5) as Resultado.Exito).valor
        assertEquals(Math.exp(0.5), m.media.last()[0], 0.03)
    }
    @Test
    fun elCaosYLosFractalesDanLoMismoEnArt() {
        // fase 25G: Hénon λ₁ ≈ 0,419 con Σλ = ln 0,3; c = −1 en Mandelbrot y c = 1 escapa en 3; Lorenz con Σλ = −41/3
        val h = (es.rafael.calcnumerica.core.chaos.Caos.henon(1.4, 0.3, 100_000) as Resultado.Exito).valor
        assertEquals(0.419, h.exponentes[0], 0.01)
        assertEquals(Math.log(0.3), h.exponentes.sum(), 1e-9)
        assertEquals(500, es.rafael.calcnumerica.core.chaos.Fractales.escapeMandelbrot(-1.0, 0.0, 500))
        assertEquals(3, es.rafael.calcnumerica.core.chaos.Fractales.escapeMandelbrot(1.0, 0.0, 500))
        val lorenz = { _: Double, y: DoubleArray -> doubleArrayOf(10 * (y[1] - y[0]), y[0] * (28 - y[2]) - y[1], y[0] * y[1] - 8.0 / 3 * y[2]) }
        val l = (es.rafael.calcnumerica.core.chaos.Caos.lyapunov(lorenz, doubleArrayOf(1.0, 1.0, 1.0), 0.01, 10.0, 100.0) as Resultado.Exito).valor
        assertEquals(-41.0 / 3, l.exponentes.sum(), 1e-3)
        assertTrue(l.caotico)
    }
    @Test
    fun lasSenalesAmpliadasDanLoMismoEnArt() {
        // fase 25H: Butterworth −3 dB en el corte, convolución por FFT y Parseval en Daubechies-4
        val f = (es.rafael.calcnumerica.core.signal.DisenoFiltros.iir(es.rafael.calcnumerica.core.signal.FamiliaIir.BUTTERWORTH, es.rafael.calcnumerica.core.signal.TipoFiltroDigital.PASO_BAJO, 6, 100.0, 1000.0) as Resultado.Exito).valor
        val h = f.respuesta(100.0, 1000.0)
        assertEquals(-10 * Math.log10(2.0), 20 * Math.log10(Math.hypot(h[0], h[1])), 1e-9)
        assertTrue(f.estable)
        val c = (es.rafael.calcnumerica.core.signal.Convolucion.convolucion(doubleArrayOf(1.0, 2.0, 3.0), doubleArrayOf(0.0, 1.0, 0.5)) as Resultado.Exito).valor.valores
        for ((k, v) in doubleArrayOf(0.0, 1.0, 2.5, 4.0, 1.5).withIndex()) assertEquals(v, c[k], 1e-12)
        val x = DoubleArray(64) { Math.sin(it * 0.37) + 0.1 * it }
        val o = (es.rafael.calcnumerica.core.signal.Ondiculas.transformar(x, es.rafael.calcnumerica.core.signal.FamiliaOndicula.DAUBECHIES4, 4) as Resultado.Exito).valor
        assertEquals(x.sumOf { it * it }, o.aproximacion.sumOf { it * it } + o.detalles.sumOf { d -> d.sumOf { it * it } }, 1e-9)
    }
    @Test
    fun elAlgebraExactaDePolinomiosDaLoMismoEnArt() {
        // fase 27A: x⁴ − 1 = (x − 1)(x + 1)(x² + 1); 1/(x² − 1) = ½/(x − 1) − ½/(x + 1) (comprobado al recomponer)
        val A = es.rafael.calcnumerica.core.symbolic.AlgebraPolinomios
        val (n, _) = A.leerFraccion("x^4 - 1", "x")!!
        assertEquals("(x - 1)*(x + 1)*(x^2 + 1)", A.texto(A.factorizar(n)))
        val (a, b) = A.leerFraccion("1/(x^2 - 1)", "x")!!
        val f = A.fraccionesSimples(a, b) as Resultado.Exito
        assertEquals(2, f.valor.terminos.size)
        assertTrue(f.comprobacion!!.superada)
    }
    @Test
    fun laIntegracionSimbolicaDaLoMismoEnArt() {
        // fase 27B: ∫x·eˣ verificada, ∫₀¹ x·eˣ = 1 por Barrow y e^(x²) «no encontrada»
        val sup = es.rafael.calcnumerica.core.symbolic.Supuestos()
        val ctx = es.rafael.calcnumerica.core.common.ContextoLimitado(es.rafael.calcnumerica.core.common.Limites.Predeterminados)
        val r = es.rafael.calcnumerica.core.symbolic.Integrar.definida("x*exp(x)", "x", 0.0, 1.0, sup, es.rafael.calcnumerica.core.expr.ModoAngulo.RADIANES, null, ctx) as Resultado.Exito
        assertEquals(1.0, r.valor.valor!!, 1e-12)
        assertTrue(r.comprobacion!!.superada)
        assertTrue(es.rafael.calcnumerica.core.symbolic.Integrar.primitiva("exp(x^2)", "x", sup, es.rafael.calcnumerica.core.expr.ModoAngulo.RADIANES, null, ctx) is Resultado.Fallo)
    }
    @Test
    fun lasEdoExactasDanLoMismoEnArt() {
        // fase 27C: y″ + y = cos t, y(0) = y′(0) = 0 → t·sin(t)/2 (resonancia), comprobada al sustituirla
        val ctx = es.rafael.calcnumerica.core.common.ContextoLimitado(es.rafael.calcnumerica.core.common.Limites.Predeterminados)
        val r = es.rafael.calcnumerica.core.symbolic.EdoExacta.resolver("y'' + y = cos(t)", "t", "y", 0.0, listOf(0.0, 0.0), ctx) as Resultado.Exito
        assertTrue(r.comprobacion!!.superada)
        val f = (es.rafael.calcnumerica.core.expr.CompiladorReal.compilar(es.rafael.calcnumerica.core.symbolic.Simbolico.aTexto(r.valor.particular!!), listOf("t"), es.rafael.calcnumerica.core.expr.Contexto()) as es.rafael.calcnumerica.core.expr.Analizado.Ok).valor
        assertEquals(2.0 * kotlin.math.sin(2.0) / 2, f.evaluar(doubleArrayOf(2.0)), 1e-14)
    }
    @Test
    fun lasEcuacionesIntegralesDanLoMismoEnArt() {
        // fase 27D: u = x + ∫₀¹ x·t·u → 3x/2; u = 1 + ∫₀ˣ u → eˣ
        val ctx = es.rafael.calcnumerica.core.common.ContextoLimitado(es.rafael.calcnumerica.core.common.Limites.Predeterminados)
        val cx = es.rafael.calcnumerica.core.expr.Contexto()
        val f = es.rafael.calcnumerica.core.quad.EcuacionesIntegrales.fredholm("x", "x*t", 1.0, 0.0, 1.0, cx, ctx) as Resultado.Exito
        assertEquals(0.6, f.valor.evaluar(0.4), 1e-14)
        val v = es.rafael.calcnumerica.core.quad.EcuacionesIntegrales.volterra("1", "1", 1.0, 0.0, 1.0, cx, ctx) as Resultado.Exito
        assertEquals(kotlin.math.E, v.valor.evaluar(1.0), 1e-9)
        assertTrue(v.comprobacion!!.superada)
    }
    @Test
    fun elMultivarianteDaLoMismoEnArt() {
        // fase 27E: PCA de datos alineados (100 %) y Delaunay exacta en un plano
        val ctx = es.rafael.calcnumerica.core.common.ContextoLimitado(es.rafael.calcnumerica.core.common.Limites.Predeterminados)
        val datos = List(10) { doubleArrayOf(it.toDouble(), 2.0 * it) }
        val p = es.rafael.calcnumerica.core.stats.Multivariante.componentesPrincipales(datos, false, ctx) as Resultado.Exito
        assertEquals(1.0, p.valor.proporcion[0], 1e-14)
        val xs = doubleArrayOf(0.0, 1.0, 0.0, 1.0, 0.3); val ys = doubleArrayOf(0.0, 0.0, 1.0, 1.0, 0.6)
        val d = es.rafael.calcnumerica.core.stats.Multivariante.delaunay(xs, ys, DoubleArray(5) { xs[it] + 2 * ys[it] }, ctx) as Resultado.Exito
        assertEquals(0.4 + 2 * 0.7, d.valor.evaluar(0.4, 0.7)!!, 1e-13)
    }
    @Test
    fun laOptimizacionGlobalYCombinatoriaDaLoMismoEnArt() {
        // fase 27F: Rastrigin con evolución diferencial (semilla 42) y el húngaro 4×4 (140)
        val ctx = es.rafael.calcnumerica.core.common.ContextoLimitado(es.rafael.calcnumerica.core.common.Limites.Predeterminados)
        val f = es.rafael.calcnumerica.core.deriv.FuncionMultivariable { x -> 20 + x.sumOf { it * it - 10 * kotlin.math.cos(2 * Math.PI * it) } }
        val g = es.rafael.calcnumerica.core.opt.Global.minimizar(f, doubleArrayOf(-5.12, -5.12), doubleArrayOf(5.12, 5.12), es.rafael.calcnumerica.core.opt.MetodoGlobal.EVOLUCION_DIFERENCIAL, es.rafael.calcnumerica.core.opt.OpcionesGlobal(42), ctx) as Resultado.Exito
        assertTrue(g.valor.f < 1e-10)
        val c = arrayOf(doubleArrayOf(82.0, 83.0, 69.0, 92.0), doubleArrayOf(77.0, 37.0, 49.0, 92.0), doubleArrayOf(11.0, 69.0, 5.0, 86.0), doubleArrayOf(8.0, 9.0, 98.0, 23.0))
        assertEquals(140.0, (es.rafael.calcnumerica.core.opt.Combinatoria.asignar(c, false, ctx) as Resultado.Exito).valor.coste, 0.0)
    }
    @Test
    fun lasSuperficies3dAmpliadasDanLoMismoEnArt() {
        // fase 27G: toro (área 4π²Rr) y esfera implícita (volumen 4π/3)
        val ctx = es.rafael.calcnumerica.core.common.ContextoLimitado(es.rafael.calcnumerica.core.common.Limites.Predeterminados)
        val toro = es.rafael.calcnumerica.core.plot.Superficies3D.parametrica({ u, v -> doubleArrayOf((2 + 0.5 * kotlin.math.cos(v)) * kotlin.math.cos(u), (2 + 0.5 * kotlin.math.cos(v)) * kotlin.math.sin(u), 0.5 * kotlin.math.sin(v)) }, 0.0, 2 * Math.PI, 0.0, 2 * Math.PI, 200, 200, ctx) as Resultado.Exito
        assertEquals(4 * Math.PI * Math.PI, toro.valor.area(), 4e-3 * Math.PI * Math.PI)
        val esf = es.rafael.calcnumerica.core.plot.Superficies3D.implicita(es.rafael.calcnumerica.core.deriv.FuncionMultivariable { p -> p[0] * p[0] + p[1] * p[1] + p[2] * p[2] - 1 }, doubleArrayOf(-1.3, -1.3, -1.3), doubleArrayOf(1.3, 1.3, 1.3), 32, ctx) as Resultado.Exito
        assertEquals(4 * Math.PI / 3, esf.valor.volumen(), 0.02 * 4 * Math.PI / 3)
    }
    @Test
    fun losProgramasDanLoMismoEnArt() {
        // fase 27J: una bisección escrita como programa y un bucle sin final cortado por el límite
        val ctx = es.rafael.calcnumerica.core.common.ContextoLimitado(es.rafael.calcnumerica.core.common.Limites.Predeterminados)
        val p = (es.rafael.calcnumerica.core.expr.Programas.analizar("programa bis(a, b)\n fa = a^3 - 2*a - 5\n mientras b - a > 1e-12\n  m = (a + b)/2\n  fm = m^3 - 2*m - 5\n  si fm*fa <= 0\n   b = m\n  sino\n   a = m\n   fa = fm\n  fin\n fin\n devolver (a + b)/2\nfin") as es.rafael.calcnumerica.core.expr.Analizado.Ok).valor
        val r = es.rafael.calcnumerica.core.expr.Programas.ejecutar(p, listOf(Valor.Escalar(2.0), Valor.Escalar(3.0)), es.rafael.calcnumerica.core.expr.Contexto(), ctx) as Resultado.Exito
        assertEquals(2.0945514815423265, (r.valor.valor as Valor.Escalar).valor, 1e-11)
        val bucle = (es.rafael.calcnumerica.core.expr.Programas.analizar("programa eterno(x)\n mientras 1\n  x = x + 1\n fin\n devolver x\nfin") as es.rafael.calcnumerica.core.expr.Analizado.Ok).valor
        assertTrue(es.rafael.calcnumerica.core.expr.Programas.ejecutar(bucle, listOf(Valor.Escalar(0.0)), es.rafael.calcnumerica.core.expr.Contexto(), ctx, maxPasos = 5000) is Resultado.Fallo)
    }

    /** Las subfases aplazadas de la fase 26 (A, C, F, I, K, L, M y O) en ART: las mismas referencias que en la JVM y, con semilla, los mismos números. */
    @Test
    fun lasSubfasesAplazadasDe26DanLoMismoEnArt() {
        val ref = es.rafael.calcnumerica.core.testutil.ReferenciasFase26b
        // 26C: Michaelis–Menten exacto
        val s = doubleArrayOf(0.25, 0.5, 1.0, 2.0, 4.0, 8.0, 16.0)
        val v = DoubleArray(s.size) { 10 * s[it] / (2 + s[it]) }
        val en = (es.rafael.calcnumerica.core.bio.Enzimas.ajustar(es.rafael.calcnumerica.core.bio.ModeloEnzima.MICHAELIS_MENTEN, s, v, null) as Resultado.Exito).valor
        assertEquals(10.0, en.parametros[0], 1e-9)
        assertEquals(2.0, en.parametros[1], 1e-9)
        // 26F: el pH del acético y del HCl 1e-8 M frente a mpmath
        for ((k, texto) in listOf(2 to "ácido, 0.1, ${-kotlin.math.log10(1.8e-5)}", 1 to "ácido fuerte, 1e-8", 4 to "ácido, 0.1, 2.15, 7.20, 12.35")) {
            val c = (es.rafael.calcnumerica.core.chem.AcidoBase.leer(texto) as Resultado.Exito).valor.componentes
            assertEquals(ref.PH[k], (es.rafael.calcnumerica.core.chem.AcidoBase.ph(c) as Resultado.Exito).valor.ph, 1e-11)
        }
        // 26A: la solución cerrada y la EDO coinciden; Tmax de la vía oral
        val pk = (es.rafael.calcnumerica.core.bio.Farmacocinetica.simular(es.rafael.calcnumerica.core.bio.ParametrosPK(k10 = 0.15, v = 30.0, ka = 1.2, f = 0.8), es.rafael.calcnumerica.core.bio.PautaPK(es.rafael.calcnumerica.core.bio.ViaPK.ORAL, 200.0, dosis = 3, intervalo = 8.0), 36.0) as Resultado.Exito)
        assertTrue(pk.comprobacion!!.superada, pk.comprobacion.toString())
        // 26O: Robertson hasta 4e10 conserva la masa
        val rob = (es.rafael.calcnumerica.core.reactions.Reacciones.leer("A -> B : 0.04\n2 B -> B + C : 3e7\nB + C -> A + C : 1e4") as Resultado.Exito).valor
        val r = (es.rafael.calcnumerica.core.reactions.Cinetica.simular(rob, emptyMap(), doubleArrayOf(1.0, 0.0, 0.0), 4e10, es.rafael.calcnumerica.core.expr.Contexto(), puntos = 41, logaritmico = true) as Resultado.Exito).valor
        assertTrue(r.derivaConservadas <= 1e-10, "deriva ${r.derivaConservadas}")
        // 26K: Fresnel y el ángulo crítico
        assertEquals(ref.BORDE_FRESNEL[4], es.rafael.calcnumerica.core.physics.Optica.intensidadBorde(1.0), 1e-13)
        assertEquals(ref.ANGULO_CRITICO, (es.rafael.calcnumerica.core.physics.Optica.snell(doubleArrayOf(1.5, 1.0), 30.0) as Resultado.Exito).valor.criticos[0]!!, 1e-12)
        // 26L: la presión de vapor del CO₂ por Maxwell
        val sat = es.rafael.calcnumerica.core.physics.Termodinamica.maxwell(es.rafael.calcnumerica.core.physics.Gas(es.rafael.calcnumerica.core.physics.EcuacionEstado.VAN_DER_WAALS, 3.640, 0.04267), 280.0)!!
        assertEquals(ref.MAXWELL_CO2[0], sat.presion, 1e-10 * ref.MAXWELL_CO2[0])
        // 26I: la difusión conserva la masa
        val rd = (es.rafael.calcnumerica.core.bio.ReaccionDifusion.simular(es.rafael.calcnumerica.core.bio.ProblemaRD(es.rafael.calcnumerica.core.bio.ModeloRD.ESCRITO, f = "0", g = "0", du = 0.7, dv = 0.2, dimension = 2, celdas = 32, longitud = 10.0, dt = 0.01, tFinal = 0.5, fotogramas = 3, semilla = 3), es.rafael.calcnumerica.core.expr.Contexto()) as Resultado.Exito).valor
        assertTrue(rd.derivaMasa <= 1e-12, "masa ${rd.derivaMasa}")
        // 26M: la misma semilla da en ART los mismos números que en la JVM (redes pequeñas)
        val i = (es.rafael.calcnumerica.core.physics.MonteCarloFisico.ising(16, 2.2, 0.0, 50, es.rafael.calcnumerica.core.physics.DinamicaIsing.METROPOLIS, 2, 7) as Resultado.Exito).valor
        assertEquals(-0.8515625, i.m.last(), 0.0)
        assertEquals(-1.546875, i.e.last(), 0.0)
        val w = (es.rafael.calcnumerica.core.physics.MonteCarloFisico.ising(16, 2.2, 0.0, 50, es.rafael.calcnumerica.core.physics.DinamicaIsing.WOLFF, 2, 7) as Resultado.Exito).valor
        assertEquals(0.8203125, w.m.last(), 0.0)
        assertEquals(-1.46875, w.e.last(), 0.0)
        val pe = (es.rafael.calcnumerica.core.physics.MonteCarloFisico.percolacion(16, 0.6, 20, 0.5, 0.7, 5, 3) as Resultado.Exito).valor
        assertEquals(0.5775659634810836, pe.umbral!!, 1e-15)
        assertEquals(11, pe.racimos)
        assertEquals(139, pe.mayor)
        assertEquals(93.88, (es.rafael.calcnumerica.core.physics.MonteCarloFisico.caminatas(2, 100, 50, 5) as Resultado.Exito).valor.r2.last(), 1e-12)
    }
}
