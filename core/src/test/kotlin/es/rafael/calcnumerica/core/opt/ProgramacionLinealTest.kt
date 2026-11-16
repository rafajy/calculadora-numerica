package es.rafael.calcnumerica.core.opt

import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Rng
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.deriv.FuncionMultivariable
import es.rafael.calcnumerica.core.opt.SentidoRestriccion.IGUAL
import es.rafael.calcnumerica.core.opt.SentidoRestriccion.MAYOR_IGUAL
import es.rafael.calcnumerica.core.opt.SentidoRestriccion.MENOR_IGUAL
import es.rafael.calcnumerica.core.plot.GraficosOpt
import es.rafael.calcnumerica.core.plot.Polilinea
import es.rafael.calcnumerica.core.plot.Puntos
import es.rafael.calcnumerica.core.plot.Rejilla
import es.rafael.calcnumerica.core.testutil.assertCercano
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Programación lineal (símplex de dos fases con la regla de Bland) y entera (ramificación y poda): óptimo, holguras, precios sombra, costes reducidos y rangos de
 * sensibilidad; infactible y no acotado como errores tipados; óptimos múltiples y degeneración como avisos.
 */
class ProgramacionLinealTest {
    private val INF = Double.POSITIVE_INFINITY

    private fun r(vararg a: Double, s: SentidoRestriccion, b: Double) = RestriccionLineal(a, s, b)

    /** Wyndor Glass (Hillier y Lieberman): max 3x + 5y con x ≤ 4, 2y ≤ 12, 3x + 2y ≤ 18 → (2, 6), z = 36. */
    private fun wyndor(fila: Double = 1.0, objetivo: Double = 1.0, variable: Double = 1.0, maximizar: Boolean = true) = ProblemaLineal(
        listOf("x", "y"), doubleArrayOf(3.0 * objetivo * variable, 5.0 * objetivo * variable).let { c -> if (maximizar) c else DoubleArray(2) { -c[it] } }, maximizar = maximizar,
        restricciones = listOf(
            r(fila * variable, 0.0, s = MENOR_IGUAL, b = 4.0 * fila),
            r(0.0, 2.0 * fila * variable, s = MENOR_IGUAL, b = 12.0 * fila),
            r(3.0 * fila * variable, 2.0 * fila * variable, s = MENOR_IGUAL, b = 18.0 * fila),
        ),
    )

    private fun exito(r: Resultado<ResultadoLineal>): Resultado.Exito<ResultadoLineal> = assertIs<Resultado.Exito<ResultadoLineal>>(r, r.toString())
    private fun exitoE(r: Resultado<ResultadoEntero>): Resultado.Exito<ResultadoEntero> = assertIs<Resultado.Exito<ResultadoEntero>>(r, r.toString())
    private fun fallo(r: Resultado<*>): ErrorNumerico = assertIs<Resultado.Fallo>(r, r.toString()).error

    private fun cerca(esperado: DoubleArray, real: DoubleArray, tol: Double = 1e-12, que: String = "") {
        assertEquals(esperado.size, real.size, que)
        for (i in esperado.indices) assertCercano(esperado[i], real[i], tol, tol, "$que[$i]")
    }

    @Test
    fun wyndorDaElOptimoLosPreciosSombraYLasHolgurasDelLibro() {
        val e = exito(ProgramacionLineal.resolver(wyndor()))
        val v = e.valor
        assertEquals(MetodoId.OPT_PROGRAMACION_LINEAL, e.metodo)
        cerca(doubleArrayOf(2.0, 6.0), v.x)
        assertCercano(36.0, v.z, 1e-14)
        cerca(doubleArrayOf(0.0, 1.5, 1.0), v.preciosSombra, que = "precios sombra")
        cerca(doubleArrayOf(2.0, 0.0, 0.0), v.holguras, que = "holguras")
        cerca(doubleArrayOf(0.0, 0.0), v.costesReducidos, que = "costes reducidos")
        cerca(doubleArrayOf(2.0, 12.0, 18.0), v.actividad, que = "a·x")
        assertTrue(e.comprobacion!!.superada, "igualdad primal-dual: ${e.comprobacion}")
        assertTrue(e.avisos.none { "múltiples" in it.mensaje || "degenerad" in it.mensaje }, e.avisos.toString())
    }

    @Test
    fun wyndorDaLosRangosDeSensibilidadDelLibro() {
        val v = exito(ProgramacionLineal.resolver(wyndor())).valor
        // Hillier y Lieberman, §7.2: 0 ≤ c₁ ≤ 7,5; c₂ ≥ 2; b₁ ≥ 2; 6 ≤ b₂ ≤ 18; 12 ≤ b₃ ≤ 24.
        cerca(doubleArrayOf(0.0, 2.0), v.coeficienteMin, que = "c mín")
        assertCercano(7.5, v.coeficienteMax[0], 1e-12)
        assertEquals(INF, v.coeficienteMax[1])
        cerca(doubleArrayOf(2.0, 6.0, 12.0), v.terminoMin, que = "b mín")
        assertEquals(INF, v.terminoMax[0])
        assertCercano(18.0, v.terminoMax[1], 1e-12)
        assertCercano(24.0, v.terminoMax[2], 1e-12)
    }

    @Test
    fun losRangosSonLosLimitesDondeCambiaLaBase() {
        // Dentro del rango la solución no cambia; justo fuera, sí.
        val base = exito(ProgramacionLineal.resolver(wyndor())).valor
        fun con(c1: Double) = exito(ProgramacionLineal.resolver(ProblemaLineal(listOf("x", "y"), doubleArrayOf(c1, 5.0), maximizar = true, restricciones = wyndor().restricciones))).valor
        cerca(base.x, con(7.4).x, 1e-12, "c₁ = 7,4")
        cerca(base.x, con(0.1).x, 1e-12, "c₁ = 0,1")
        assertFalse(abs(con(7.6).x[0] - 2.0) < 1e-6, "c₁ = 7,6 cambia la base")
        // b₂ dentro de [6, 18]: el precio sombra predice z.
        fun conB2(b2: Double) = exito(ProgramacionLineal.resolver(wyndor().let { p -> ProblemaLineal(p.nombres, p.objetivo, maximizar = true, restricciones = listOf(p.restricciones[0], r(0.0, 2.0, s = MENOR_IGUAL, b = b2), p.restricciones[2])) })).valor
        assertCercano(36.0 + 1.5 * 4.0, conB2(16.0).z, 1e-13)
        assertCercano(36.0 - 1.5 * 5.0, conB2(7.0).z, 1e-13)
    }

    @Test
    fun minimizarEsLoMismoConElSignoCambiado() {
        val v = exito(ProgramacionLineal.resolver(wyndor(maximizar = false))).valor
        cerca(doubleArrayOf(2.0, 6.0), v.x)
        assertCercano(-36.0, v.z, 1e-14)
        cerca(doubleArrayOf(0.0, -1.5, -1.0), v.preciosSombra)
    }

    @Test
    fun elEjemploDeCicladoDeBealeTerminaConBland() {
        // Beale (1955): el símplex con la regla de Dantzig cicla; con Bland termina. min −¾a + 20b − ½c + 6d → z = −5/4 en (1, 0, 1, 0).
        val p = ProblemaLineal(
            listOf("a", "b", "c", "d"), doubleArrayOf(-0.75, 20.0, -0.5, 6.0), maximizar = false,
            restricciones = listOf(
                r(0.25, -8.0, -1.0, 9.0, s = MENOR_IGUAL, b = 0.0),
                r(0.5, -12.0, -0.5, 3.0, s = MENOR_IGUAL, b = 0.0),
                r(0.0, 0.0, 1.0, 0.0, s = MENOR_IGUAL, b = 1.0),
            ),
        )
        val e = exito(ProgramacionLineal.resolver(p))
        assertCercano(-1.25, e.valor.z, 1e-14)
        cerca(doubleArrayOf(1.0, 0.0, 1.0, 0.0), e.valor.x)
        assertTrue(e.iteraciones < 50, "pivotes: ${e.iteraciones}")
        assertTrue(e.comprobacion!!.superada)
    }

    @Test
    fun mayorIgualIgualdadTerminosNegativosYVariablesLibres() {
        // min 2x + 3y con x + y ≥ 4 y x − y = 1 → (5/2, 3/2), z = 19/2; precios 5/2 (la ≥) y −1/2 (la =).
        val p = ProblemaLineal(listOf("x", "y"), doubleArrayOf(2.0, 3.0), maximizar = false, restricciones = listOf(r(1.0, 1.0, s = MAYOR_IGUAL, b = 4.0), r(1.0, -1.0, s = IGUAL, b = 1.0)))
        val v = exito(ProgramacionLineal.resolver(p)).valor
        cerca(doubleArrayOf(2.5, 1.5), v.x)
        assertCercano(9.5, v.z, 1e-14)
        cerca(doubleArrayOf(2.5, -0.5), v.preciosSombra)
        cerca(doubleArrayOf(0.0, 0.0), v.holguras)
        // La misma ≥ escrita como −x − y ≤ −4 (término negativo): mismo óptimo y precio −5/2.
        val q = ProblemaLineal(listOf("x", "y"), doubleArrayOf(2.0, 3.0), maximizar = false, restricciones = listOf(r(-1.0, -1.0, s = MENOR_IGUAL, b = -4.0), r(1.0, -1.0, s = IGUAL, b = 1.0)))
        val w = exito(ProgramacionLineal.resolver(q)).valor
        cerca(doubleArrayOf(2.5, 1.5), w.x)
        cerca(doubleArrayOf(-2.5, -0.5), w.preciosSombra)
        // Una variable libre puede ser negativa: min x + y con x ≥ −5 (x libre), y ≥ 0 → x = −5.
        val l = ProblemaLineal(listOf("x", "y"), doubleArrayOf(1.0, 1.0), maximizar = false, restricciones = listOf(r(1.0, 0.0, s = MAYOR_IGUAL, b = -5.0)), libres = setOf(0))
        val lv = exito(ProgramacionLineal.resolver(l))
        cerca(doubleArrayOf(-5.0, 0.0), lv.valor.x)
        assertCercano(-5.0, lv.valor.z, 1e-14)
        cerca(doubleArrayOf(1.0), lv.valor.preciosSombra)
        cerca(doubleArrayOf(0.0, 1.0), lv.valor.costesReducidos)
        assertTrue(lv.comprobacion!!.superada)
        // Sin la declaración de libre, x ≥ 0 manda.
        cerca(doubleArrayOf(0.0, 0.0), exito(ProgramacionLineal.resolver(ProblemaLineal(l.nombres, l.objetivo, maximizar = false, restricciones = l.restricciones))).valor.x)
    }

    @Test
    fun lasFilasRedundantesNoRompenNada() {
        // x + y = 2 y 2x + 2y = 4 son la misma recta: min x → (0, 2).
        val p = ProblemaLineal(listOf("x", "y"), doubleArrayOf(1.0, 0.0), maximizar = false, restricciones = listOf(r(1.0, 1.0, s = IGUAL, b = 2.0), r(2.0, 2.0, s = IGUAL, b = 4.0)))
        val e = exito(ProgramacionLineal.resolver(p))
        cerca(doubleArrayOf(0.0, 2.0), e.valor.x)
        assertTrue(e.comprobacion!!.superada, e.comprobacion.toString())
    }

    @Test
    fun infactibleYNoAcotadoSonErroresTipados() {
        val inf = ProblemaLineal(listOf("x", "y"), doubleArrayOf(1.0, 1.0), maximizar = true, restricciones = listOf(r(1.0, 1.0, s = MENOR_IGUAL, b = 1.0), r(1.0, 1.0, s = MAYOR_IGUAL, b = 3.0)))
        val e1 = assertIs<ErrorNumerico.ProblemaIncompatible>(fallo(ProgramacionLineal.resolver(inf)))
        assertTrue("infactible" in e1.mensaje, e1.mensaje)
        val noAc = ProblemaLineal(listOf("x", "y"), doubleArrayOf(1.0, 1.0), maximizar = true, restricciones = listOf(r(1.0, -1.0, s = MENOR_IGUAL, b = 1.0)))
        val e2 = assertIs<ErrorNumerico.NoAcotado>(fallo(ProgramacionLineal.resolver(noAc)))
        assertTrue("acotado" in e2.mensaje, e2.mensaje)
        // Con la misma región, minimizar sí tiene solución.
        assertCercano(0.0, exito(ProgramacionLineal.resolver(ProblemaLineal(noAc.nombres, noAc.objetivo, maximizar = false, restricciones = noAc.restricciones))).valor.z, 0.0, 1e-15)
    }

    @Test
    fun avisaDeOptimosMultiplesYDeDegeneracion() {
        // max 3x + 2y en la región de Wyndor: todo el lado 3x + 2y = 18 entre (2, 6) y (4, 3) es óptimo.
        val m = ProblemaLineal(listOf("x", "y"), doubleArrayOf(3.0, 2.0), maximizar = true, restricciones = wyndor().restricciones)
        val em = exito(ProgramacionLineal.resolver(m))
        assertCercano(18.0, em.valor.z, 1e-14)
        assertTrue(em.valor.multiples)
        assertTrue(em.avisos.any { "óptimos múltiples" in it.mensaje }, em.avisos.toString())
        // max x + y con x ≤ 1, y ≤ 1, x + y ≤ 2: tres restricciones activas en un vértice de dos variables.
        val d = ProblemaLineal(listOf("x", "y"), doubleArrayOf(1.0, 1.0), maximizar = true, restricciones = listOf(r(1.0, 0.0, s = MENOR_IGUAL, b = 1.0), r(0.0, 1.0, s = MENOR_IGUAL, b = 1.0), r(1.0, 1.0, s = MENOR_IGUAL, b = 2.0)))
        val ed = exito(ProgramacionLineal.resolver(d))
        assertCercano(2.0, ed.valor.z, 1e-14)
        assertTrue(ed.valor.degenerada)
        assertTrue(ed.avisos.any { "degenerad" in it.mensaje }, ed.avisos.toString())
        assertTrue(ed.comprobacion!!.superada)
    }

    @Test
    fun igualdadPrimalDualEnProblemasAleatorios() {
        val rng = Rng(19L)
        repeat(40) { k ->
            val n = 2 + rng.siguienteInt(6)
            val m = 1 + rng.siguienteInt(7)
            val filas = List(m) { RestriccionLineal(DoubleArray(n) { rng.siguienteDouble(0.1, 5.0) }, MENOR_IGUAL, rng.siguienteDouble(1.0, 20.0)) }
            val c = DoubleArray(n) { rng.siguienteDouble(-1.0, 4.0) }
            val v = exito(ProgramacionLineal.resolver(ProblemaLineal(List(n) { "x$it" }, c, maximizar = true, restricciones = filas))).valor
            val dual = filas.indices.sumOf { v.preciosSombra[it] * filas[it].termino }
            assertCercano(v.z, dual, 1e-12, 1e-12, "caso $k: z = Σ precio·b")
            // Factibilidad dual: precios ≥ 0 y costes reducidos ≤ 0 al maximizar; holgura complementaria.
            for (i in filas.indices) {
                assertTrue(v.preciosSombra[i] >= -1e-12, "caso $k: precio $i = ${v.preciosSombra[i]}")
                assertTrue(abs(v.preciosSombra[i] * v.holguras[i]) <= 1e-10, "caso $k: holgura complementaria $i")
            }
            for (j in 0 until n) {
                assertTrue(v.costesReducidos[j] <= 1e-12, "caso $k: coste reducido $j = ${v.costesReducidos[j]}")
                assertTrue(v.x[j] >= -1e-12)
                assertTrue(abs(v.costesReducidos[j] * v.x[j]) <= 1e-10, "caso $k: holgura complementaria de x$j")
            }
        }
    }

    @Test
    fun noDependeDeLaEscala() {
        val ref = exito(ProgramacionLineal.resolver(wyndor())).valor
        for (s in doubleArrayOf(1e-8, 1e8)) {
            // Filas por s: mismo óptimo, precios / s.
            val f = exito(ProgramacionLineal.resolver(wyndor(fila = s))).valor
            cerca(ref.x, f.x, 1e-12, "filas × $s")
            assertCercano(36.0, f.z, 1e-12)
            cerca(DoubleArray(3) { ref.preciosSombra[it] / s }, f.preciosSombra, 1e-12, "precios, filas × $s")
            // Objetivo por s: z × s.
            val o = exito(ProgramacionLineal.resolver(wyndor(objetivo = s))).valor
            cerca(ref.x, o.x, 1e-12, "objetivo × $s")
            assertCercano(36.0 * s, o.z, 1e-12)
            cerca(DoubleArray(3) { ref.preciosSombra[it] * s }, o.preciosSombra, 1e-12, "precios, objetivo × $s")
            // Variables x = s·u: u = x/s.
            val u = exito(ProgramacionLineal.resolver(wyndor(variable = s))).valor
            cerca(DoubleArray(2) { ref.x[it] / s }, u.x, 1e-12, "variables × $s")
            assertCercano(36.0, u.z, 1e-12)
        }
    }

    @Test
    fun laMochilaEnteraDaSuOptimoConocido() {
        // max 8a + 11b + 6c + 4d con 5a + 7b + 4c + 3d ≤ 14 y cada una ≤ 1, enteras: (0, 1, 1, 1), z = 21 (la relajación da 22).
        val filas = listOf(r(5.0, 7.0, 4.0, 3.0, s = MENOR_IGUAL, b = 14.0)) + List(4) { j -> RestriccionLineal(DoubleArray(4) { if (it == j) 1.0 else 0.0 }, MENOR_IGUAL, 1.0) }
        val p = ProblemaLineal(listOf("a", "b", "c", "d"), doubleArrayOf(8.0, 11.0, 6.0, 4.0), maximizar = true, restricciones = filas, enteras = setOf(0, 1, 2, 3))
        val e = exitoE(RamificacionYPoda.resolver(p))
        assertEquals(MetodoId.OPT_PROGRAMACION_ENTERA, e.metodo)
        cerca(doubleArrayOf(0.0, 1.0, 1.0, 1.0), e.valor.x)
        assertCercano(21.0, e.valor.z, 1e-14)
        assertCercano(22.0, e.valor.relajacion, 1e-12)
        assertTrue(e.valor.nodos > 1)
        assertEquals(0.0, e.valor.diferencia)
        cerca(doubleArrayOf(0.0, 1.0, 0.0, 0.0, 0.0), e.valor.holguras, que = "holguras")
    }

    @Test
    fun elEjemploClasicoDeRedondeoYElMixto() {
        // max 5x + 8y con x + y ≤ 6, 5x + 9y ≤ 45: la relajación da (2,25; 3,75), z = 41,25; el óptimo entero es (0, 5), z = 40 (redondear no sirve).
        val p = ProblemaLineal(listOf("x", "y"), doubleArrayOf(5.0, 8.0), maximizar = true, restricciones = listOf(r(1.0, 1.0, s = MENOR_IGUAL, b = 6.0), r(5.0, 9.0, s = MENOR_IGUAL, b = 45.0)), enteras = setOf(0, 1))
        val e = exitoE(RamificacionYPoda.resolver(p))
        cerca(doubleArrayOf(0.0, 5.0), e.valor.x)
        assertCercano(40.0, e.valor.z, 1e-14)
        assertCercano(41.25, e.valor.relajacion, 1e-12)
        // Mixto: solo x entera. max x + y con x + 2y ≤ 3,5 y x ≤ 2,5 → x = 2, y = 0,75.
        val q = ProblemaLineal(listOf("x", "y"), doubleArrayOf(1.0, 1.0), maximizar = true, restricciones = listOf(r(1.0, 2.0, s = MENOR_IGUAL, b = 3.5), r(1.0, 0.0, s = MENOR_IGUAL, b = 2.5)), enteras = setOf(0))
        val f = exitoE(RamificacionYPoda.resolver(q))
        cerca(doubleArrayOf(2.0, 0.75), f.valor.x)
        assertCercano(2.75, f.valor.z, 1e-14)
    }

    @Test
    fun enteraInfactibleNoAcotadaYLimiteDeNodos() {
        val inf = ProblemaLineal(listOf("x"), doubleArrayOf(1.0), maximizar = false, restricciones = listOf(r(2.0, s = IGUAL, b = 1.0)), enteras = setOf(0))
        val e = assertIs<ErrorNumerico.ProblemaIncompatible>(fallo(RamificacionYPoda.resolver(inf)))
        assertTrue("entera" in e.mensaje, e.mensaje)
        val noAc = ProblemaLineal(listOf("x", "y"), doubleArrayOf(1.0, 1.0), maximizar = true, restricciones = listOf(r(1.0, -1.0, s = MENOR_IGUAL, b = 1.0)), enteras = setOf(0, 1))
        assertIs<ErrorNumerico.NoAcotado>(fallo(RamificacionYPoda.resolver(noAc)))
        // Con un solo nodo la mochila no se demuestra: fallo con la mejor solución encontrada (si la hay) y la diferencia con la cota.
        val filas = listOf(r(5.0, 7.0, 4.0, 3.0, s = MENOR_IGUAL, b = 14.0)) + List(4) { j -> RestriccionLineal(DoubleArray(4) { if (it == j) 1.0 else 0.0 }, MENOR_IGUAL, 1.0) }
        val p = ProblemaLineal(listOf("a", "b", "c", "d"), doubleArrayOf(8.0, 11.0, 6.0, 4.0), maximizar = true, restricciones = filas, enteras = setOf(0, 1, 2, 3))
        val lim = assertIs<Resultado.Fallo>(RamificacionYPoda.resolver(p, OpcionesEnteras(maxNodos = 3)))
        assertTrue("nodos" in lim.error.mensaje, lim.error.mensaje)
    }

    @Test
    fun extraeLosCoeficientesDeUnaFuncionLineal() {
        val c = assertNotNull(ProgramacionLineal.coeficientes(FuncionMultivariable { 2.0 * it[0] + 3.0 * it[1] - 1.0 }, 2))
        cerca(doubleArrayOf(2.0, 3.0), c.coeficientes)
        assertEquals(-1.0, c.constante)
        assertNull(ProgramacionLineal.coeficientes(FuncionMultivariable { it[0] * it[1] }, 2))
        assertNull(ProgramacionLineal.coeficientes(FuncionMultivariable { kotlin.math.sin(it[0]) }, 1))
        assertNull(ProgramacionLineal.coeficientes(FuncionMultivariable { kotlin.math.sqrt(it[0]) }, 1))
        // Coeficientes de 1e8 y de 1e-8 se extraen igual.
        val g = assertNotNull(ProgramacionLineal.coeficientes(FuncionMultivariable { 1e8 * it[0] + 1e-8 * it[1] }, 2))
        cerca(doubleArrayOf(1e8, 1e-8), g.coeficientes, 1e-9)
    }

    @Test
    fun datosNoValidosYCancelacion() {
        assertIs<ErrorNumerico.ParametroInvalido>(fallo(ProgramacionLineal.resolver(ProblemaLineal(listOf("x", "y"), doubleArrayOf(1.0, 1.0), maximizar = true, restricciones = listOf(r(1.0, s = MENOR_IGUAL, b = 1.0))))))
        assertIs<ErrorNumerico.ParametroInvalido>(fallo(ProgramacionLineal.resolver(ProblemaLineal(listOf("x"), doubleArrayOf(Double.NaN), maximizar = true, restricciones = emptyList()))))
        assertIs<ErrorNumerico.ParametroInvalido>(fallo(ProgramacionLineal.resolver(ProblemaLineal(listOf("x"), doubleArrayOf(1.0), maximizar = true, restricciones = listOf(r(1.0, s = MENOR_IGUAL, b = INF))))))
        val ctx = ContextoLimitado(Limites.Predeterminados, cancelado = { true })
        assertIs<ErrorNumerico.Cancelado>(fallo(ProgramacionLineal.resolver(wyndor(), ctx)))
        // Sin restricciones y con c ≥ 0, minimizar da x = 0.
        cerca(doubleArrayOf(0.0, 0.0), exito(ProgramacionLineal.resolver(ProblemaLineal(listOf("x", "y"), doubleArrayOf(1.0, 2.0), maximizar = false, restricciones = emptyList()))).valor.x)
    }

    @Test
    fun lasSalidasSonGuardables() {
        val v = exito(ProgramacionLineal.resolver(wyndor())).valor
        val s = v.salidas()
        assertEquals(listOf("x", "z", "restricciones", "variables"), s.map { it.nombre })
        val t = assertIs<Valor.Tabla>(s[2].valor)
        assertEquals(3, t.numFilas)
        assertEquals(listOf("a·x", "b", "holgura", "precio sombra"), t.columnas)
        val ent = exitoE(RamificacionYPoda.resolver(ProblemaLineal(listOf("x", "y"), doubleArrayOf(5.0, 8.0), maximizar = true, restricciones = listOf(r(1.0, 1.0, s = MENOR_IGUAL, b = 6.0), r(5.0, 9.0, s = MENOR_IGUAL, b = 45.0)), enteras = setOf(0, 1)))).valor
        assertEquals(listOf("x", "z", "restricciones"), ent.salidas().map { it.nombre })
    }

    @Test
    fun conDosVariablesHayGraficaDeLaRegionFactible() {
        val p = wyndor()
        val v = exito(ProgramacionLineal.resolver(p)).valor
        val esc = assertNotNull(GraficosOpt.programacionLineal(p, v.x, v.z))
        assertTrue(esc.primitivas.any { it is Rejilla }, "región sombreada")
        assertTrue(esc.primitivas.count { it is Polilinea } >= 4, "las tres rectas y la curva de nivel óptima")
        val punto = esc.primitivas.filterIsInstance<Puntos>().last()
        assertCercano(2.0, punto.xs[0], 1e-12)
        assertCercano(6.0, punto.ys[0], 1e-12)
        val vista = esc.vista()
        assertTrue(vista.xMin <= 0.0 && vista.xMax >= 4.0 && vista.yMin <= 0.0 && vista.yMax >= 6.0, vista.toString())
        // La rejilla marca como factible el óptimo y no un punto fuera.
        val rej = esc.primitivas.filterIsInstance<Rejilla>().single()
        fun color(x: Double, y: Double): Int {
            val c = ((x - rej.xMin) / (rej.xMax - rej.xMin) * rej.columnas).toInt().coerceIn(0, rej.columnas - 1)
            val f = ((y - rej.yMin) / (rej.yMax - rej.yMin) * rej.filas).toInt().coerceIn(0, rej.filas - 1)
            return rej.colores[f * rej.columnas + c]
        }
        assertTrue(color(1.0, 1.0) != 0, "(1, 1) es factible")
        assertEquals(0, color(4.5, 6.5), "(4,5; 6,5) no lo es")
        assertNull(GraficosOpt.programacionLineal(ProblemaLineal(listOf("a", "b", "c"), doubleArrayOf(1.0, 1.0, 1.0), maximizar = false, restricciones = emptyList()), doubleArrayOf(0.0, 0.0, 0.0), 0.0))
    }
}
