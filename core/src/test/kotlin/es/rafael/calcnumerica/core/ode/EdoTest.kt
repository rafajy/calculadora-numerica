package es.rafael.calcnumerica.core.ode

import java.lang.Math
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.testutil.CasosDeEscala
import es.rafael.calcnumerica.core.testutil.assertCercano
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class EdoTest {

    private fun exito(r: Resultado<SolucionEdo>): SolucionEdo {
        assertTrue(r is Resultado.Exito, "se esperaba éxito y fue $r")
        return r.valor
    }

    private fun sistema(texto: String, contexto: Contexto = Contexto()): SistemaEdo =
        (ParserSistema.analizar(texto, contexto) as? Analizado.Ok)?.valor ?: throw AssertionError("no se analizó: ${ParserSistema.analizar(texto, contexto)}")

    /** y′ = y·cos t, y(0) = 1: y = exp(sin t). */
    private val expSin = SistemaEdo(listOf("y")) { t, y, dy -> dy[0] = y[0] * cos(t) }

    private val fijos = mapOf(
        MetodoId.EDO_EULER to 1, MetodoId.EDO_RALSTON to 2, MetodoId.EDO_HEUN to 2, MetodoId.EDO_PUNTO_MEDIO to 2, MetodoId.EDO_RK4 to 4,
        MetodoId.EDO_AB2 to 2, MetodoId.EDO_AB4 to 4, MetodoId.EDO_AB2_AM2 to 2, MetodoId.EDO_AB4_AM4 to 4,
    )

    // ---------- referencias del plan ----------

    @Test
    fun `y' = y con y(0) = 1 en t = 1 es e con error menor que 1e-8`() {
        val s = sistema("y' = y")
        val rk45 = exito(Integrador.resolver(MetodoId.EDO_RK45, s, 0.0, 1.0, doubleArrayOf(1.0)))
        assertTrue(abs(rk45.final()[0] - Math.E) < 1e-8, "RK45: ${rk45.final()[0]}")
        val rk4 = exito(Integrador.resolver(MetodoId.EDO_RK4, s, 0.0, 1.0, doubleArrayOf(1.0), OpcionesEdo(paso = 0.01)))
        assertTrue(abs(rk4.final()[0] - Math.E) < 1e-8, "RK4: ${rk4.final()[0]}")
    }

    @Test
    fun `y'' + y = 0 con y(0) = 1 y y'(0) = 0 en pi es -1`() {
        val s = sistema("y'' = -y")
        assertEquals(listOf("y", "y′"), s.nombres)
        for (m in listOf(MetodoId.EDO_RK45, MetodoId.EDO_RK4, MetodoId.EDO_AB4_AM4)) {
            val r = exito(Integrador.resolver(m, s, 0.0, Math.PI, doubleArrayOf(1.0, 0.0), OpcionesEdo(paso = Math.PI / 2000)))
            assertCercano(-1.0, r.final()[0], tolRel = 1e-8, mensaje = "$m")
            assertEquals(0.0, r.final()[1], 1e-7, "$m: y′(π)")
        }
    }

    // ---------- orden observado ----------

    @Test
    fun `el orden observado es el teorico en los nueve metodos de paso fijo`() {
        val exacta = exp(sin(2.0))
        for ((m, p) in fijos) {
            val n = if (p == 1) 256 else 64 // los multipaso de orden 4 tardan en entrar en el régimen asintótico (con n = 16 dan 4,4)
            fun error(pasos: Int) = abs(exito(Integrador.resolver(m, expSin, 0.0, 2.0, doubleArrayOf(1.0), OpcionesEdo(paso = 2.0 / pasos, comprobar = false))).final()[0] - exacta)
            val orden = ln(error(n) / error(2 * n)) / ln(2.0)
            assertTrue(abs(orden - p) < 0.25, "$m: orden observado $orden, teórico $p")
        }
    }

    @Test
    fun `RK45 adaptativo llega a la tolerancia pedida y su salida densa tambien`() {
        for (rtol in doubleArrayOf(1e-4, 1e-7, 1e-10)) {
            val r = exito(Integrador.resolver(MetodoId.EDO_RK45, expSin, 0.0, 6.0, doubleArrayOf(1.0), OpcionesEdo(rtol = rtol, puntosSalida = 301)))
            var peor = 0.0
            for (k in r.t.indices) peor = maxOf(peor, abs(r.y[k][0] - exp(sin(r.t[k]))))
            // la salida densa de DOPRI5 es de orden 4 (error local O(h⁵)): menos precisa que la solución de orden 5 en los pasos
            assertTrue(peor < 100 * rtol * Math.E, "rtol $rtol: error máximo en la salida densa $peor")
            assertTrue(abs(r.final()[0] - exp(sin(6.0))) < 10 * rtol, "rtol $rtol: error final ${abs(r.final()[0] - exp(sin(6.0)))}")
            assertEquals(301, r.t.size)
            assertEquals(6.0, r.t.last(), 0.0)
            assertTrue(r.pasosAceptados > 0)
        }
        // menos tolerancia, menos pasos
        val grueso = exito(Integrador.resolver(MetodoId.EDO_RK45, expSin, 0.0, 6.0, doubleArrayOf(1.0), OpcionesEdo(rtol = 1e-4))).pasosAceptados
        val fino = exito(Integrador.resolver(MetodoId.EDO_RK45, expSin, 0.0, 6.0, doubleArrayOf(1.0), OpcionesEdo(rtol = 1e-10))).pasosAceptados
        assertTrue(fino > 3 * grueso, "pasos: $grueso con 1e-4 y $fino con 1e-10")
    }

    @Test
    fun `RK45 con condicion inicial nula`() {
        val r = exito(Integrador.resolver(MetodoId.EDO_RK45, sistema("y' = cos(t)"), 0.0, 10.0, doubleArrayOf(0.0)))
        for (k in r.t.indices) assertEquals(sin(r.t[k]), r.y[k][0], 1e-8)
        // f = 0 e y = 0: la solución es 0 y no se queda atascado
        val cero = exito(Integrador.resolver(MetodoId.EDO_RK45, sistema("y' = -y"), 0.0, 5.0, doubleArrayOf(0.0)))
        assertEquals(0.0, cero.final()[0], 0.0)
        assertTrue(cero.pasosAceptados < 50, "pasos ${cero.pasosAceptados}")
    }

    // ---------- escala ----------

    @Test
    fun `la escala de y no cambia los pasos ni el error relativo`() {
        val s = sistema("y' = -2*t*y")
        val base = exito(Integrador.resolver(MetodoId.EDO_RK45, s, 0.0, 2.0, doubleArrayOf(1.0)))
        CasosDeEscala.paraCadaEscala { e ->
            val r = exito(Integrador.resolver(MetodoId.EDO_RK45, s, 0.0, 2.0, doubleArrayOf(e)))
            assertEquals(base.pasosAceptados, r.pasosAceptados, "escala $e")
            assertCercano(exp(-4.0) * e, r.final()[0], tolRel = 1e-8)
            for (m in fijos.keys) {
                val f = exito(Integrador.resolver(m, s, 0.0, 2.0, doubleArrayOf(e), OpcionesEdo(paso = 0.01, comprobar = false)))
                val g = exito(Integrador.resolver(m, s, 0.0, 2.0, doubleArrayOf(1.0), OpcionesEdo(paso = 0.01, comprobar = false)))
                assertCercano(g.final()[0] * e, f.final()[0], tolRel = 1e-12, mensaje = "$m")
            }
        }
    }

    // ---------- sistemas y analizador ----------

    @Test
    fun `un sistema de primer orden con estados y1 y2 y el de orden superior dan lo mismo`() {
        val a = exito(Integrador.resolver(MetodoId.EDO_RK45, sistema("y1' = y2\ny2' = -y1 - 0.1*y2"), 0.0, 10.0, doubleArrayOf(1.0, 0.0)))
        val b = exito(Integrador.resolver(MetodoId.EDO_RK45, sistema("x'' = -x - 0.1*x'"), 0.0, 10.0, doubleArrayOf(1.0, 0.0)))
        assertCercano(a.final()[0], b.final()[0], tolRel = 1e-9, tolAbs = 1e-12)
        assertCercano(a.final()[1], b.final()[1], tolRel = 1e-9, tolAbs = 1e-12)
    }

    @Test
    fun `Lotka-Volterra conserva su invariante`() {
        val s = sistema("x' = x - x*y; y' = x*y - y")
        val r = exito(Integrador.resolver(MetodoId.EDO_RK45, s, 0.0, 20.0, doubleArrayOf(2.0, 1.0)))
        fun v(x: Double, y: Double) = x - ln(x) + y - ln(y)
        val v0 = v(2.0, 1.0)
        for (k in r.t.indices) assertCercano(v0, v(r.y[k][0], r.y[k][1]), tolRel = 1e-8)
    }

    @Test
    fun `el analizador entiende orden superior, mezcla de ecuaciones, primas tipograficas y variables de la sesion`() {
        val c = Contexto()
        assertTrue(es.rafael.calcnumerica.core.expr.Interprete(c).definir("w = 2") == null)
        val s = sistema("u″ = -w^2*u\nv′ = u′ - v", c)
        assertEquals(listOf("u", "u′", "v"), s.nombres)
        val dy = DoubleArray(3)
        s.campo.evaluar(0.0, doubleArrayOf(1.0, 3.0, 0.5), dy)
        assertEquals(listOf(3.0, -4.0, 2.5), dy.toList())
        assertEquals(3, s.dimension)
    }

    /** Auditoría 2026-11-29, BUG-001: un estado con el nombre de una variable de la sesión la tapa dentro de la EDO (con un aviso), no es un error. */
    @Test
    fun `un estado tapa a una variable de la sesion con el mismo nombre y se avisa`() {
        val c = Contexto()
        assertTrue(es.rafael.calcnumerica.core.expr.Interprete(c).definir("y = 2") == null)
        assertTrue(es.rafael.calcnumerica.core.expr.Interprete(c).definir("x = 4") == null)
        val s = sistema("y' = y", c)
        assertEquals(listOf("y"), s.tapadas)
        val r = Integrador.resolver(MetodoId.EDO_RK45, s, 0.0, 1.0, doubleArrayOf(1.0))
        assertTrue(r is Resultado.Exito, "$r")
        assertTrue(abs(r.valor.final()[0] - Math.E) < 1e-8, "y(1) = ${r.valor.final()[0]}")
        assertTrue(r.avisos.any { it.mensaje.contains("«y»") && it.mensaje.contains("tapa") }, "${r.avisos}")
        // un sistema de orden 2 en x con la variable x = 4 de la sesión: x″ = −x da cos t
        val o = sistema("x'' = -x", c)
        assertEquals(listOf("x"), o.tapadas)
        val ro = exito(Integrador.resolver(MetodoId.EDO_RK45, o, 0.0, Math.PI, doubleArrayOf(1.0, 0.0)))
        assertCercano(-1.0, ro.final()[0], tolRel = 1e-8)
        // las demás variables de la sesión siguen visibles en el lado derecho
        val w = sistema("z' = -y*z", c)
        assertEquals(emptyList(), w.tapadas)
        val dz = DoubleArray(1)
        w.campo.evaluar(0.0, doubleArrayOf(3.0), dz)
        assertEquals(-6.0, dz[0])
    }

    @Test
    fun `los errores del analizador dicen la linea`() {
        fun error(texto: String) = (ParserSistema.analizar(texto, Contexto()) as Analizado.Error).error.mensaje
        assertTrue(error("").contains("ecuación"), error(""))
        assertTrue(error("y = 2").contains("línea 1"), error("y = 2"))
        assertTrue(error("y' = y\ny' = 2").contains("dos ecuaciones"), error("y' = y\ny' = 2"))
        assertTrue(error("y'' = y''").contains("y″"), error("y'' = y''"))
        assertTrue(error("y' = y +").contains("línea 1"), error("y' = y +"))
        assertTrue(error("t' = 1").contains("«t»"), error("t' = 1"))
        assertTrue(error("y' = z").contains("z"), error("y' = z"))
    }

    // ---------- tabla, avisos y fallos ----------

    @Test
    fun `la solucion es una tabla t, estados y el valor final es guardable`() {
        val r = exito(Integrador.resolver(MetodoId.EDO_RK4, sistema("y'' = -y"), 0.0, 1.0, doubleArrayOf(1.0, 0.0), OpcionesEdo(paso = 0.1)))
        assertEquals(11, r.t.size)
        val tabla = r.salidas().map { it.valor }.filterIsInstance<Valor.Tabla>().single()
        assertEquals(listOf("t", "y", "y′"), tabla.columnas)
        assertEquals(11, tabla.numFilas)
        assertIs<Valor.Vector>(r.salidas().first().valor)
    }

    @Test
    fun `el paso que no divide el intervalo se ajusta y se avisa`() {
        val r = Integrador.resolver(MetodoId.EDO_RK4, expSin, 0.0, 1.0, doubleArrayOf(1.0), OpcionesEdo(paso = 0.3))
        val e = assertIs<Resultado.Exito<SolucionEdo>>(r)
        assertEquals(4, e.valor.pasosAceptados)
        assertTrue(e.avisos.any { it.mensaje.contains("paso") }, e.avisos.toString())
        assertEquals(1.0, e.valor.t.last(), 0.0)
    }

    @Test
    fun `el paso fijo estima su error con h-2 y RK45 con una tolerancia menor`() {
        val r = assertIs<Resultado.Exito<SolucionEdo>>(Integrador.resolver(MetodoId.EDO_RK4, expSin, 0.0, 2.0, doubleArrayOf(1.0), OpcionesEdo(paso = 0.1)))
        val est = assertNotNull(r.errorEstimado?.absoluto)
        val real = abs(r.valor.final()[0] - exp(sin(2.0)))
        assertTrue(est in real / 3..real * 3, "estimado $est, real $real")
        val a = assertIs<Resultado.Exito<SolucionEdo>>(Integrador.resolver(MetodoId.EDO_RK45, expSin, 0.0, 2.0, doubleArrayOf(1.0), OpcionesEdo(rtol = 1e-6)))
        val estA = assertNotNull(a.errorEstimado?.absoluto)
        val realA = abs(a.valor.final()[0] - exp(sin(2.0)))
        assertTrue(estA >= realA / 3 && estA <= 1e-4, "estimado $estA, real $realA")
        assertNotNull(a.comprobacion)
    }

    @Test
    fun `integrar hacia atras tambien funciona`() {
        val r = exito(Integrador.resolver(MetodoId.EDO_RK45, sistema("y' = y"), 1.0, 0.0, doubleArrayOf(Math.E)))
        assertCercano(1.0, r.final()[0], tolRel = 1e-8)
        val f = exito(Integrador.resolver(MetodoId.EDO_AB4, sistema("y' = y"), 1.0, 0.0, doubleArrayOf(Math.E), OpcionesEdo(paso = 0.001)))
        assertCercano(1.0, f.final()[0], tolRel = 1e-8)
    }

    @Test
    fun `una solucion que explota o una funcion no definida son fallos tipados`() {
        val explota = Integrador.resolver(MetodoId.EDO_RK45, sistema("y' = y^2"), 0.0, 2.0, doubleArrayOf(1.0)) // y = 1/(1 − t): polo en t = 1
        val f = assertIs<Resultado.Fallo>(explota)
        assertTrue(f.error.mensaje.contains("t ≈ 1") || f.error.mensaje.contains("t = 1") || f.error.mensaje.contains("singular"), f.error.mensaje)
        val noDef = assertIs<Resultado.Fallo>(Integrador.resolver(MetodoId.EDO_RK4, sistema("y' = sqrt(1 - t)"), 0.0, 2.0, doubleArrayOf(0.0), OpcionesEdo(paso = 0.1)))
        assertIs<ErrorNumerico.FuncionNoDefinida>(noDef.error)
        assertIs<ErrorNumerico.ParametroInvalido>((Integrador.resolver(MetodoId.EDO_RK4, expSin, 0.0, 1.0, doubleArrayOf(1.0, 2.0)) as Resultado.Fallo).error)
        assertIs<ErrorNumerico.ParametroInvalido>((Integrador.resolver(MetodoId.EDO_RK4, expSin, 0.0, 1.0, doubleArrayOf(1.0), OpcionesEdo(paso = 0.0)) as Resultado.Fallo).error)
        assertIs<ErrorNumerico.ParametroInvalido>((Integrador.resolver(MetodoId.EDO_RK4, expSin, 0.0, 0.0, doubleArrayOf(1.0)) as Resultado.Fallo).error)
        assertIs<ErrorNumerico.ParametroInvalido>((Integrador.resolver(MetodoId.EDO_RK4, expSin, 0.0, 1.0, doubleArrayOf(1.0), OpcionesEdo(paso = 1e-9)) as Resultado.Fallo).error) // 10⁹ pasos
    }
}
