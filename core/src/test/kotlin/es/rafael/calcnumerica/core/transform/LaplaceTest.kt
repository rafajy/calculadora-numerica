package es.rafael.calcnumerica.core.transform

import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import es.rafael.calcnumerica.core.testutil.CasosDeEscala
import es.rafael.calcnumerica.core.testutil.assertCercano
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LaplaceTest {
    private fun ctx() = ContextoLimitado(Limites.Predeterminados)

    // ---------- aritmética compleja mínima para escribir las F(s) de prueba ----------
    private class C(val re: Double, val im: Double) {
        operator fun plus(o: C) = C(re + o.re, im + o.im)
        operator fun plus(x: Double) = C(re + x, im)
        operator fun minus(x: Double) = C(re - x, im)
        operator fun times(o: C) = C(re * o.re - im * o.im, re * o.im + im * o.re)
        operator fun times(x: Double) = C(re * x, im * x)
        fun inv(): C { val d = re * re + im * im; return C(re / d, -im / d) }
        fun sqrt(): C { val r = hypot(re, im); val a = atan2(im, re) / 2; val m = kotlin.math.sqrt(r); return C(m * cos(a), m * sin(a)) }
        fun exp(): C { val e = kotlin.math.exp(re); return C(e * cos(im), e * sin(im)) }
    }

    private fun fs(f: (C) -> C) = FuncionDeS { re, im ->
        val v = f(C(re, im))
        if (v.re.isFinite() && v.im.isFinite()) doubleArrayOf(v.re, v.im) else null
    }

    private val unoEntreSMasUno = fs { (it + 1.0).inv() }
    private val seno = fs { (it * it + 1.0).inv() }
    private val rampa = fs { (it * it).inv() }
    private val raiz = fs { it.sqrt().inv() }
    private val escalonRetardado = fs { (it * -1.0).exp() * it.inv() }

    private fun valores(r: Resultado<TransformadaLaplace>): TransformadaLaplace {
        assertTrue(r is Resultado.Exito, "se esperaba éxito y fue $r")
        return r.valor
    }

    private fun relativo(esperado: Double, real: Double) = abs(real - esperado) / max(1.0, abs(esperado))

    // ---------- Stehfest: coeficientes ----------

    @Test
    fun losCoeficientesDeStehfestSonLosEnterosConocidos() {
        assertContentEquals(doubleArrayOf(2.0, -2.0), Laplace.coeficientesStehfest(2))
        assertContentEquals(doubleArrayOf(-2.0, 26.0, -48.0, 24.0), Laplace.coeficientesStehfest(4))
        val v8 = Laplace.coeficientesStehfest(8)
        val esperado8 = doubleArrayOf(-1.0 / 3, 145.0 / 3, -906.0, 16394.0 / 3, -43130.0 / 3, 18730.0, -35840.0 / 3, 8960.0 / 3)
        for (k in 0 until 8) assertCercano(esperado8[k], v8[k], 1e-13)
        // Σ Vₖ = 0 (F = 1/s → f = 1 exige Σ Vₖ/k·… ; la suma nula es la de F constante → f = 0 para t > 0)
        for (n in listOf(6, 10, 14, 16)) assertEquals(0.0, Laplace.coeficientesStehfest(n).sum(), 1e-6 * Laplace.coeficientesStehfest(n).maxOf { abs(it) })
    }

    // ---------- Talbot: referencias del plan ----------

    @Test
    fun talbotInvierteLasReferenciasDelPlanConErrorMenorQue1eMenos8() {
        val ts = doubleArrayOf(0.1, 0.5, 1.0, 2.0, 5.0)
        val casos = listOf<Triple<String, FuncionDeS, (Double) -> Double>>(
            Triple("1/(s+1)", unoEntreSMasUno) { t -> exp(-t) },
            Triple("1/(s²+1)", seno) { t -> sin(t) },
            Triple("1/s²", rampa) { t -> t },
            Triple("1/√s", raiz) { t -> 1 / sqrt(PI * t) },
        )
        for ((nombre, f, exacta) in casos) for (t in ts) {
            val (p, motivo) = Laplace.talbot(f, t, 0.0, ctx())
            assertNotNull(p, "$nombre en t = $t: $motivo")
            assertTrue(relativo(exacta(t), p.valor) <= 1e-8, "$nombre en t = $t: ${p.valor} frente a ${exacta(t)}")
            // el error estimado (diferencia entre dos M seguidos) no se queda corto por más de un factor 100
            assertTrue(abs(p.valor - exacta(t)) <= 100 * p.error + 1e-13 * max(1.0, abs(exacta(t))), "$nombre en t = $t: error ${abs(p.valor - exacta(t))} y estimado ${p.error}")
        }
    }

    @Test
    fun stehfestInvierteLasFuncionesSuavesConErrorMenorQue1eMenos4() {
        val casos = listOf<Triple<String, FuncionDeS, (Double) -> Double>>(
            Triple("1/(s+1)", unoEntreSMasUno) { t -> exp(-t) },
            Triple("1/s²", rampa) { t -> t },
            Triple("1/√s", raiz) { t -> 1 / sqrt(PI * t) },
            Triple("1/(s²+1)", seno) { t -> sin(t) },
        )
        for ((nombre, f, exacta) in casos) for (t in doubleArrayOf(0.5, 1.0)) {
            val (p, motivo) = Laplace.stehfest(f, t, Laplace.N_STEHFEST, ctx())
            assertNotNull(p, "$nombre en t = $t: $motivo")
            assertTrue(relativo(exacta(t), p.valor) <= 1e-4, "$nombre en t = $t: ${p.valor} frente a ${exacta(t)}")
            assertEquals(Laplace.N_STEHFEST, p.parametro)
        }
    }

    @Test
    fun laInversaEnUnPuntoDaElNumeroConStehfestComoComprobacion() {
        val r = Laplace.inversa(unoEntreSMasUno, doubleArrayOf(1.0), MetodoId.LAPLACE_TALBOT, ctx = ctx())
        assertIs<Resultado.Exito<TransformadaLaplace>>(r)
        assertEquals(MetodoId.LAPLACE_TALBOT, r.metodo)
        val s = r.valor.salidas().single()
        assertEquals("f(t)", s.nombre)
        assertCercano(exp(-1.0), (s.valor as Valor.Escalar).valor, 1e-12)
        val c = assertNotNull(r.comprobacion)
        assertTrue(c.superada, "Stehfest debería confirmar e^(−1): $c")
        assertTrue("Stehfest" in c.metodo)
        assertTrue(r.errorEstimado!!.absoluto!! < 1e-10)
        assertTrue(r.evaluaciones > 0)
    }

    @Test
    fun conStehfestComoMetodoTalbotEsLaComparacion() {
        val r = Laplace.inversa(rampa, doubleArrayOf(2.0), MetodoId.LAPLACE_STEHFEST, n = 14, ctx = ctx())
        assertIs<Resultado.Exito<TransformadaLaplace>>(r)
        assertEquals(MetodoId.LAPLACE_STEHFEST, r.metodo)
        assertCercano(2.0, r.valor.valores[0]!!, 1e-5)
        assertCercano(2.0, r.valor.comparacion[0]!!, 1e-12)
        assertEquals("Talbot", r.valor.nombreComparacion)
        assertTrue(r.comprobacion!!.superada)
    }

    @Test
    fun unaTablaDaUnaFilaPorTConLaComparacion() {
        val ts = Laplace.abscisas(0.5, 3.0, 6)
        val r = valores(Laplace.inversa(unoEntreSMasUno, ts, MetodoId.LAPLACE_TALBOT, ctx = ctx()))
        val tabla = r.salidas().single().valor as Valor.Tabla
        assertEquals(listOf("t", "f(t)", "error estimado", "Stehfest"), tabla.columnas)
        assertEquals(6, tabla.numFilas)
        for (fila in (0 until tabla.numFilas).map { tabla.fila(it) }) {
            assertCercano(exp(-fila[0]), fila[1], 1e-10)
            assertCercano(exp(-fila[0]), fila[3], 1e-3)
        }
    }

    // ---------- el escalón retardado: aviso y huecos, nunca un valor falso ----------

    @Test
    fun elEscalonRetardadoDaUnAvisoYNoDaValoresFalsosCercaDelSalto() {
        val ts = Laplace.abscisas(0.25, 3.0, 12)
        val r = Laplace.inversa(escalonRetardado, ts, MetodoId.LAPLACE_TALBOT, ctx = ctx())
        assertIs<Resultado.Exito<TransformadaLaplace>>(r)
        val v = r.valor
        // antes del salto Talbot no converge: hueco con su motivo
        for (i in ts.indices) if (ts[i] < 1.0) {
            assertNull(v.valores[i], "t = ${ts[i]}: no debería dar valor")
            assertTrue("salto" in v.motivos[i]!! || "retraso" in v.motivos[i]!!, v.motivos[i])
        }
        // los que da son buenos (lejos del salto a 1e-8, y ninguno falso)
        for (i in ts.indices) {
            val x = v.valores[i] ?: continue
            assertTrue(ts[i] > 1.0, "t = ${ts[i]} dio $x")
            assertTrue(abs(x - 1.0) <= 1e-6, "t = ${ts[i]}: $x")
            if (ts[i] >= 2.0) assertTrue(abs(x - 1.0) <= 1e-8)
        }
        assertTrue(v.valores.count { it != null } >= 4)
        assertTrue(r.avisos.any { "salto" in it.mensaje }, r.avisos.toString())
    }

    @Test
    fun elEscalonRetardadoEnUnPuntoAntesDelSaltoEsUnFalloQueLoExplica() {
        val r = Laplace.inversa(escalonRetardado, doubleArrayOf(0.5), MetodoId.LAPLACE_TALBOT, ctx = ctx())
        assertIs<Resultado.Fallo>(r)
        assertTrue("salto" in r.error.mensaje || "retraso" in r.error.mensaje, r.error.mensaje)
    }

    @Test
    fun cercaDeUnSaltoStehfestNoConfirmaYSeAvisa() {
        // t = 2,5: Talbot da 1 y Stehfest se queda en ≈ 1 ± 1 %, lejos del 0,1 % de la comparación
        val r = Laplace.inversa(escalonRetardado, doubleArrayOf(1.5, 2.0, 2.5), MetodoId.LAPLACE_TALBOT, ctx = ctx())
        assertIs<Resultado.Exito<TransformadaLaplace>>(r)
        val c = r.comprobacion!!
        assertTrue(!c.superada, "$c")
        assertTrue(r.avisos.any { "Stehfest no confirma" in it.mensaje && "salto" in it.mensaje }, r.avisos.toString())
    }

    // ---------- desplazamiento σ ----------

    @Test
    fun conElDesplazamientoSigmaSeInvierteUnaExponencialCreciente() {
        // 1/(s − 2) → e^(2t): en t = 10 el contorno sin desplazar corta el eje real en r = 2M/50 < 2 y no ve el polo
        val f = fs { (it - 2.0).inv() }
        val (p, motivo) = Laplace.talbot(f, 10.0, 3.0, ctx())
        assertNotNull(p, motivo)
        // el desplazamiento cuesta cifras: los términos pesan e^((σ + r)·t) frente a f = e^(2t)
        assertCercano(exp(20.0), p.valor, 1e-6)
        assertTrue(abs(p.valor - exp(20.0)) <= 100 * p.error, "error ${abs(p.valor - exp(20.0))} y estimado ${p.error}")
    }

    // ---------- escala ----------

    @Test
    fun laInversaYLaDirectaNoDependenDeLaEscalaDelTiempo() {
        CasosDeEscala.paraCadaEscala { c: Double ->
            // f(t) = e^(−t/c) ↔ F(s) = 1/(s + 1/c)
            val f = fs { (it + 1.0 / c).inv() }
            val r = valores(Laplace.inversa(f, doubleArrayOf(c, 2 * c), MetodoId.LAPLACE_TALBOT, ctx = ctx()))
            assertCercano(exp(-1.0), r.valores[0]!!, 1e-9)
            assertCercano(exp(-2.0), r.valores[1]!!, 1e-9)
            val d = valores(Laplace.directa(FuncionEscalar { t -> exp(-t / c) }, doubleArrayOf(1.0 / c, 3.0 / c), ctx()))
            assertCercano(c / 2, d.valores[0]!!, 1e-10)
            assertCercano(c / 4, d.valores[1]!!, 1e-10)
        }
    }

    // ---------- directa ----------

    @Test
    fun laDirectaDaLasTransformadasConocidas() {
        val casos = listOf<Triple<String, FuncionEscalar, Pair<Double, Double>>>(
            Triple("e^(−t)", FuncionEscalar { exp(-it) }, 1.0 to 0.5),
            Triple("sin t", FuncionEscalar { sin(it) }, 2.0 to 0.2),
            Triple("t", FuncionEscalar { it }, 2.0 to 0.25),
            Triple("1", FuncionEscalar { 1.0 }, 0.5 to 2.0),
            Triple("1/√t", FuncionEscalar { 1 / sqrt(it) }, 4.0 to sqrt(PI / 4)),
            Triple("e^t", FuncionEscalar { exp(it) }, 2.0 to 1.0),
            Triple("escalón en 1", FuncionEscalar { if (it < 1.0) 0.0 else 1.0 }, 1.0 to exp(-1.0)),
            Triple("e^(−2t) con s = 0", FuncionEscalar { exp(-2 * it) }, 0.0 to 0.5),
            Triple("e^(−2t) con s = −1", FuncionEscalar { exp(-2 * it) }, -1.0 to 1.0),
        )
        for ((nombre, f, sy) in casos) {
            val r = Laplace.directa(f, doubleArrayOf(sy.first), ctx())
            assertIs<Resultado.Exito<TransformadaLaplace>>(r, "$nombre: $r")
            assertEquals(MetodoId.LAPLACE_DIRECTA, r.metodo)
            assertCercano(sy.second, (r.valor.salidas().single().valor as Valor.Escalar).valor, 1e-9, mensaje = nombre)
            assertTrue(r.comprobacion!!.superada, "$nombre: ${r.comprobacion}")
        }
    }

    @Test
    fun laDirectaPorDebajoDeLaAbscisaDeConvergenciaEsUnFallo() {
        val r = Laplace.directa(FuncionEscalar { exp(it) }, doubleArrayOf(0.5), ctx())
        assertIs<Resultado.Fallo>(r)
        assertTrue("abscisa de convergencia" in r.error.mensaje || "diverge" in r.error.mensaje, r.error.mensaje)
        // en una tabla, los s malos quedan como hueco y se avisa
        val t = Laplace.directa(FuncionEscalar { exp(it) }, doubleArrayOf(0.5, 2.0, 3.0), ctx())
        assertIs<Resultado.Exito<TransformadaLaplace>>(t)
        assertNull(t.valor.valores[0])
        assertCercano(1.0, t.valor.valores[1]!!, 1e-9)
        assertCercano(0.5, t.valor.valores[2]!!, 1e-9)
        assertTrue(t.avisos.any { "no converge" in it.mensaje })
        assertEquals(2, (t.valor.salidas().single().valor as Valor.Tabla).numFilas)
    }

    // ---------- entradas, límites y cancelación ----------

    @Test
    fun lasEntradasNoValidasSonErroresTipados() {
        fun error(r: Resultado<*>) = (r as Resultado.Fallo).error
        assertIs<ErrorNumerico.ParametroInvalido>(error(Laplace.inversa(seno, doubleArrayOf(0.0), MetodoId.LAPLACE_TALBOT, ctx = ctx())))
        assertIs<ErrorNumerico.ParametroInvalido>(error(Laplace.inversa(seno, doubleArrayOf(-1.0), MetodoId.LAPLACE_TALBOT, ctx = ctx())))
        assertIs<ErrorNumerico.ParametroInvalido>(error(Laplace.inversa(seno, DoubleArray(0), MetodoId.LAPLACE_TALBOT, ctx = ctx())))
        assertIs<ErrorNumerico.ParametroInvalido>(error(Laplace.inversa(seno, doubleArrayOf(1.0), MetodoId.LAPLACE_STEHFEST, n = 13, ctx = ctx())))
        assertIs<ErrorNumerico.ParametroInvalido>(error(Laplace.inversa(seno, doubleArrayOf(1.0), MetodoId.LAPLACE_STEHFEST, n = 18, ctx = ctx())))
        assertIs<ErrorNumerico.ParametroInvalido>(error(Laplace.inversa(seno, doubleArrayOf(1.0), MetodoId.LAPLACE_DIRECTA, ctx = ctx())))
        assertIs<ErrorNumerico.ParametroInvalido>(error(Laplace.inversa(seno, doubleArrayOf(1.0), MetodoId.LAPLACE_TALBOT, sigma = Double.NaN, ctx = ctx())))
        assertIs<ErrorNumerico.ParametroInvalido>(error(Laplace.directa(FuncionEscalar { it }, doubleArrayOf(Double.POSITIVE_INFINITY), ctx())))
    }

    @Test
    fun unaFQueNoEsRealEnElEjeRealNoSirveParaStehfest() {
        val f = fs { (it - 2.0).sqrt().inv() } // √(s − 2) es imaginaria para s < 2
        val (p, motivo) = Laplace.stehfest(f, 1.0, 14, ctx())
        assertNull(p)
        assertTrue("no es real" in motivo!!, motivo)
    }

    @Test
    fun elLimiteDeEvaluacionesDetieneLaInversa() {
        val c = ContextoLimitado(Limites(maxEvaluaciones = 100L, maxTiempoMs = 30_000L, maxCeldas = 1_000_000L))
        val r = Laplace.inversa(seno, Laplace.abscisas(0.5, 5.0, 50), MetodoId.LAPLACE_TALBOT, ctx = c)
        assertIs<Resultado.Fallo>(r)
        assertIs<ErrorNumerico.LimiteEvaluaciones>(r.error)
    }

    @Test
    fun laGraficaTieneLaCurvaConHuecosYLaComparacionDiscontinua() {
        val r = valores(Laplace.inversa(escalonRetardado, Laplace.abscisas(0.25, 3.0, 12), MetodoId.LAPLACE_TALBOT, ctx = ctx()))
        val e = assertNotNull(es.rafael.calcnumerica.core.plot.GraficosLaplace.transformada(r))
        val curvas = e.primitivas.filterIsInstance<es.rafael.calcnumerica.core.plot.Polilinea>()
        assertEquals(2, curvas.size)
        assertTrue(curvas[0].ys.any { it.isNaN() } && !curvas[0].discontinua)
        assertTrue(curvas[1].discontinua)
        assertEquals("t", e.ejeX.etiqueta)
        val uno = valores(Laplace.inversa(unoEntreSMasUno, doubleArrayOf(1.0), MetodoId.LAPLACE_TALBOT, ctx = ctx()))
        assertNull(es.rafael.calcnumerica.core.plot.GraficosLaplace.transformada(uno))
    }

    @Test
    fun sinComparacionSeAvisaYNoHayComprobacion() {
        val r = Laplace.inversa(unoEntreSMasUno, doubleArrayOf(1.0, 2.0), MetodoId.LAPLACE_STEHFEST, ctx = ctx(), sinComparacion = "F(s) no es analítica")
        assertIs<Resultado.Exito<TransformadaLaplace>>(r)
        assertNull(r.comprobacion)
        assertTrue(r.valor.comparacion.all { it == null })
        assertTrue(r.avisos.any { "Sin comparación con Talbot: F(s) no es analítica" in it.mensaje })
        assertEquals(listOf("t", "f(t)", "error estimado"), (r.valor.salidas().single().valor as Valor.Tabla).columnas)
    }
}
