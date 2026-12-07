package es.rafael.calcnumerica.core.series

import es.rafael.calcnumerica.core.formato.formatearRaiz
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Trabajo
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.common.ejecutarProtegido
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.CompiladorReal
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.expr.ReferenciasExpresion
import es.rafael.calcnumerica.core.plot.GraficosIteraciones
import es.rafael.calcnumerica.core.plot.Polilinea
import es.rafael.calcnumerica.core.plot.Puntos
import es.rafael.calcnumerica.core.testutil.CasosDeEscala
import es.rafael.calcnumerica.core.testutil.assertCercano
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Fase 19H: iteraciones xₙ₊₁ = g(xₙ) (órbita, puntos fijos con su estabilidad, ciclos, exponente de Lyapunov) y el diagrama de bifurcación.
 * Referencias analíticas de la logística g(x) = r·x·(1 − x) (May, 1976; Strogatz, *Nonlinear Dynamics and Chaos*, §10.2–10.5):
 * - puntos fijos 0 (g′ = r) y 1 − 1/r (g′ = 2 − r): estable si 1 < r < 3; en r = 3, |g′| = 1 (primera bifurcación);
 * - ciclo 2 en x = ((r + 1) ± √((r − 3)(r + 1)))/(2r), multiplicador μ = 4 + 2r − r², que vale −1 en r = 1 + √6 (segunda bifurcación);
 * - λ = ln|g′(x*)| en un punto fijo estable, ln|μ|/2 en el ciclo 2 y ln 2 en r = 4.
 */
class IteracionesTest {
    private val logistica = Aplicacion { x, r -> r * x * (1 - x) }
    private fun ctx() = ContextoLimitado(Limites.Predeterminados)

    private fun orbita(g: Aplicacion, r: Double, x0: Double, n: Int = 50, a: Double? = 0.0, b: Double? = 1.0): Orbita {
        val res = Iteraciones.orbita(g, r, x0, n, a, b, ctx())
        assertIs<Resultado.Exito<Orbita>>(res, (res as? Resultado.Fallo)?.error?.mensaje)
        assertEquals(MetodoId.ITERACION_ORBITA, res.metodo)
        return res.valor
    }

    @Test
    fun `con r = 2,5 el punto fijo 0,6 es estable y la orbita converge a el`() {
        val o = orbita(logistica, 2.5, 0.1)
        assertEquals(51, o.iterados.size)
        assertEquals(0.1, o.iterados[0])
        assertCercano(0.225, o.iterados[1], 1e-15)
        assertEquals(2, o.puntosFijos.size)
        val (cero, seis) = o.puntosFijos.sortedBy { it.x }
        assertCercano(0.0, cero.x, 0.0, 1e-12)
        assertCercano(2.5, assertNotNull(cero.derivada), 1e-9)
        assertEquals(Estabilidad.INESTABLE, cero.estabilidad)
        assertCercano(0.6, seis.x, 1e-12)
        assertCercano(-0.5, assertNotNull(seis.derivada), 1e-9)
        assertEquals(Estabilidad.ESTABLE, seis.estabilidad)
        val ciclo = assertNotNull(o.ciclo)
        assertEquals(1, ciclo.periodo)
        assertCercano(0.6, ciclo.puntos[0], 1e-14)
        assertCercano(-0.5, assertNotNull(ciclo.multiplicador), 1e-9)
        assertCercano(ln(0.5), assertNotNull(o.lyapunov), 1e-8)
    }

    @Test
    fun `en r = 3 el punto fijo es indiferente, primera bifurcacion`() {
        val o = orbita(logistica, 3.0, 0.2)
        val fijo = o.puntosFijos.single { it.x > 0.5 }
        assertCercano(2.0 / 3.0, fijo.x, 1e-12)
        assertCercano(-1.0, assertNotNull(fijo.derivada), 1e-9)
        assertEquals(Estabilidad.INDIFERENTE, fijo.estabilidad)
        // justo antes, estable; justo después, inestable y aparece el ciclo 2
        assertEquals(Estabilidad.ESTABLE, orbita(logistica, 2.99, 0.2).puntosFijos.single { it.x > 0.5 }.estabilidad)
        val despues = orbita(logistica, 3.01, 0.2)
        assertEquals(Estabilidad.INESTABLE, despues.puntosFijos.single { it.x > 0.5 }.estabilidad)
        assertEquals(2, assertNotNull(despues.ciclo).periodo)
        assertEquals(1, assertNotNull(orbita(logistica, 2.99, 0.2).ciclo).periodo)
    }

    @Test
    fun `con r = 3,2 la orbita acaba en el ciclo 2 de 0,5130 y 0,7995`() {
        val r = 3.2
        val o = orbita(logistica, r, 0.1)
        val ciclo = assertNotNull(o.ciclo)
        assertEquals(2, ciclo.periodo)
        val raiz = sqrt((r - 3) * (r + 1))
        assertCercano((r + 1 - raiz) / (2 * r), ciclo.puntos[0], 1e-13)
        assertCercano((r + 1 + raiz) / (2 * r), ciclo.puntos[1], 1e-13)
        assertEquals("0.5130", "%.4f".formatearRaiz(ciclo.puntos[0]))
        assertEquals("0.7995", "%.4f".formatearRaiz(ciclo.puntos[1]))
        assertCercano(4 + 2 * r - r * r, assertNotNull(ciclo.multiplicador), 1e-8)
        assertEquals(Estabilidad.ESTABLE, ciclo.estabilidad)
        assertCercano(ln(abs(4 + 2 * r - r * r)) / 2, assertNotNull(o.lyapunov), 1e-7)
        // los dos puntos fijos son inestables
        assertTrue(o.puntosFijos.all { it.estabilidad == Estabilidad.INESTABLE })
        assertCercano(1 - 1 / r, o.puntosFijos.maxOf { it.x }, 1e-12)
    }

    @Test
    fun `la segunda bifurcacion es en 1 + raiz de 6, donde el multiplicador del ciclo 2 vale -1`() {
        val r2 = 1 + sqrt(6.0)
        val antes = orbita(logistica, r2 - 0.01, 0.2)
        val c = assertNotNull(antes.ciclo)
        assertEquals(2, c.periodo)
        val r = r2 - 0.01
        assertCercano(4 + 2 * r - r * r, assertNotNull(c.multiplicador), 1e-7)
        assertTrue(assertNotNull(c.multiplicador) > -1)
        assertEquals(4, assertNotNull(orbita(logistica, r2 + 0.01, 0.2).ciclo).periodo)
        assertEquals(3, assertNotNull(orbita(logistica, 3.83, 0.2).ciclo).periodo)
    }

    @Test
    fun `con r = 4 la orbita es caotica y lambda vale ln 2`() {
        val o = orbita(logistica, 4.0, 0.3)
        assertNull(o.ciclo)
        assertCercano(ln(2.0), assertNotNull(o.lyapunov), 0.0, 0.01)
        assertTrue(assertNotNull(o.lyapunov) > 0)
    }

    @Test
    fun `cos x converge al punto fijo de Dottie con la ventana automatica`() {
        val o = orbita(Aplicacion { x, _ -> cos(x) }, 0.0, 1.0, n = 30, a = null, b = null)
        val dottie = 0.7390851332151607
        assertCercano(dottie, assertNotNull(o.ciclo).puntos[0], 1e-15)
        assertCercano(dottie, o.puntosFijos.single().x, 1e-14)
        assertEquals(Estabilidad.ESTABLE, o.puntosFijos.single().estabilidad)
        assertCercano(ln(sin(dottie)), assertNotNull(o.lyapunov), 1e-8)
        assertTrue(o.a < 0.5 && o.b > 1.0) // la ventana abarca los iterados
    }

    @Test
    fun `escala 1e-8 y 1e8`() = CasosDeEscala.paraCadaEscala { s ->
        val g = Aplicacion { x, r -> r * x * (1 - x / s) }
        val o = Iteraciones.orbita(g, 3.2, 0.1 * s, 50, 0.0, s, ctx())
        assertIs<Resultado.Exito<Orbita>>(o)
        val c = assertNotNull(o.valor.ciclo)
        assertEquals(2, c.periodo)
        assertCercano(0.5130445095326298 * s, c.puntos[0], 1e-12)
        assertCercano(0.16, assertNotNull(c.multiplicador), 1e-7)
        assertCercano(ln(0.16) / 2, assertNotNull(o.valor.lyapunov), 1e-7)
        assertEquals(2, o.valor.puntosFijos.size)
        val b = Iteraciones.bifurcacion(g, 2.8, 3.2, 41, 0.2 * s, 1000, 50, ctx())
        assertIs<Resultado.Exito<Bifurcacion>>(b)
        val cambio = b.valor.cambios.single()
        assertEquals(1, cambio.de)
        assertEquals(2, cambio.a)
        assertTrue(cambio.rDesde < 3.0 && cambio.rHasta > 3.0)
        assertTrue(b.valor.puntosX.all { it > 0.4 * s && it < 0.9 * s })
    }

    @Test
    fun `el diagrama de bifurcacion encierra r = 3 y r = 1 + raiz de 6, y lambda cambia de signo en el caos`() {
        val res = Iteraciones.bifurcacion(logistica, 2.5, 3.6, 221, 0.2, 2000, 200, ctx())
        assertIs<Resultado.Exito<Bifurcacion>>(res, (res as? Resultado.Fallo)?.error?.mensaje)
        assertEquals(MetodoId.ITERACION_BIFURCACION, res.metodo)
        val b = res.valor
        assertEquals(221, b.rs.size)
        assertEquals(221 * 200, b.puntosX.size)
        val c12 = b.cambios.first { it.de == 1 && it.a == 2 }
        assertTrue(c12.rDesde < 3.0 && 3.0 < c12.rHasta, "1 → 2 entre ${c12.rDesde} y ${c12.rHasta}")
        assertTrue(c12.rHasta - c12.rDesde <= 0.02)
        val c24 = b.cambios.first { it.de == 2 && it.a == 4 }
        val r2 = 1 + sqrt(6.0)
        assertTrue(c24.rDesde < r2 && r2 < c24.rHasta, "2 → 4 entre ${c24.rDesde} y ${c24.rHasta}")
        // λ(r) < 0 en las ventanas periódicas; en r = 3,2 vale ln(0,16)/2
        val i32 = b.rs.indices.minByOrNull { abs(b.rs[it] - 3.2) }!!
        assertCercano(ln(0.16) / 2, b.lyapunov[i32], 1e-3)
        assertEquals(2, b.periodos[i32])
        assertTrue(b.rs.indices.filter { b.rs[it] <= 3.56 }.all { b.lyapunov[it].isNaN() || b.lyapunov[it] < 0.01 })
        val caos = Iteraciones.bifurcacion(logistica, 3.9, 4.0, 11, 0.3, 500, 2000, ctx())
        assertIs<Resultado.Exito<Bifurcacion>>(caos)
        assertCercano(ln(2.0), caos.valor.lyapunov.last(), 0.0, 0.05)
        assertTrue(caos.valor.periodos.last() == 0) // sin período detectado
        // lo que se guarda: λ(r) y los puntos, como tablas
        val salidas = caos.valor.salidas()
        val tablaL = assertIs<Valor.Tabla>(salidas[0].valor)
        assertEquals(listOf("r", "λ"), tablaL.columnas)
        assertIs<Valor.Tabla>(salidas[1].valor)
    }

    @Test
    fun `una orbita que escapa o sale del dominio no se da como resultado`() {
        val cuadrado = Aplicacion { x, _ -> x * x }
        val escapa = Iteraciones.orbita(cuadrado, 0.0, 2.0, 50, -3.0, 3.0, ctx())
        val f = assertIs<Resultado.Fallo>(escapa)
        val e = assertIs<ErrorNumerico.NoConverge>(f.error)
        assertTrue(e.diverge)
        assertTrue(f.error.mensaje.contains("escapa"), f.error.mensaje)
        assertNotNull(f.traza) // la tabla de lo iterado hasta entonces
        // si escapa después de las n pedidas: la órbita vale, sin ciclo ni λ, con un aviso
        val tarde = Iteraciones.orbita(cuadrado, 0.0, 2.0, 5, -3.0, 3.0, ctx())
        assertIs<Resultado.Exito<Orbita>>(tarde)
        assertNull(tarde.valor.ciclo)
        assertNull(tarde.valor.lyapunov)
        assertTrue(tarde.avisos.any { it.mensaje.contains("escapa") })
        val raiz = Aplicacion { x, _ -> sqrt(x) - 1 }
        val fuera = Iteraciones.orbita(raiz, 0.0, 0.5, 10, 0.0, 1.0, ctx())
        assertIs<ErrorNumerico.FuncionNoDefinida>(assertIs<Resultado.Fallo>(fuera).error)
        // en la bifurcación, los r donde escapa se cuentan y no rompen el resto
        val b = Iteraciones.bifurcacion(logistica, 3.5, 4.5, 11, 0.2, 200, 50, ctx())
        assertIs<Resultado.Exito<Bifurcacion>>(b)
        assertTrue(b.valor.periodos.last() == Bifurcacion.ESCAPA)
        assertTrue(b.valor.lyapunov.last().isNaN())
        assertTrue(b.avisos.any { it.mensaje.contains("escapa") })
        val nada = Iteraciones.bifurcacion(cuadrado, 1.0, 2.0, 5, 2.0, 200, 50, ctx())
        assertIs<Resultado.Fallo>(nada)
    }

    @Test
    fun `parametros invalidos, limite de celdas y cancelacion`() {
        fun invalido(r: Resultado<*>) = assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(r).error)
        invalido(Iteraciones.orbita(logistica, 3.0, 0.1, 0, 0.0, 1.0, ctx()))
        invalido(Iteraciones.orbita(logistica, 3.0, 0.1, Iteraciones.MAX_ITERACIONES + 1, 0.0, 1.0, ctx()))
        invalido(Iteraciones.orbita(logistica, 3.0, Double.NaN, 10, 0.0, 1.0, ctx()))
        invalido(Iteraciones.orbita(logistica, 3.0, 0.1, 10, 1.0, 1.0, ctx()))
        invalido(Iteraciones.bifurcacion(logistica, 3.0, 3.0, 10, 0.1, 100, 10, ctx()))
        invalido(Iteraciones.bifurcacion(logistica, 3.0, 4.0, 1, 0.1, 100, 10, ctx()))
        invalido(Iteraciones.bifurcacion(logistica, 3.0, 4.0, 10, 0.1, -1, 10, ctx()))
        invalido(Iteraciones.bifurcacion(logistica, 3.0, 4.0, 10, 0.1, 100, 0, ctx()))
        invalido(Iteraciones.bifurcacion(logistica, 3.0, 4.0, Iteraciones.MAX_VALORES_R + 1, 0.1, 100, 10, ctx()))
        val pocasCeldas = ContextoLimitado(Limites(10_000_000L, 30_000L, 1000L))
        val celdas = ejecutarProtegido(Trabajo { c -> Iteraciones.bifurcacion(logistica, 3.0, 4.0, 100, 0.2, 10, 100, c) }, pocasCeldas)
        assertIs<ErrorNumerico.MemoriaInsuficiente>(assertIs<Resultado.Fallo>(celdas).error)
        val pocas = ContextoLimitado(Limites(5000L, 30_000L, 5_000_000L))
        val ev = ejecutarProtegido(Trabajo { c -> Iteraciones.bifurcacion(logistica, 3.0, 4.0, 400, 0.2, 1000, 100, c) }, pocas)
        assertIs<ErrorNumerico.LimiteEvaluaciones>(assertIs<Resultado.Fallo>(ev).error)
        val cancelado = ContextoLimitado(Limites.Predeterminados, cancelado = { true })
        val ca = ejecutarProtegido(Trabajo { c -> Iteraciones.orbita(logistica, 3.2, 0.1, 50, 0.0, 1.0, c) }, cancelado)
        assertIs<ErrorNumerico.Cancelado>(assertIs<Resultado.Fallo>(ca).error)
    }

    @Test
    fun `la tabla, las salidas y las graficas de la orbita`() {
        val res = Iteraciones.orbita(logistica, 3.2, 0.1, 20, 0.0, 1.0, ctx())
        assertIs<Resultado.Exito<Orbita>>(res)
        val traza = assertNotNull(res.traza)
        assertEquals(listOf("n", "x(n)", "x(n) − x(n−1)"), traza.columnas)
        assertEquals(21, traza.filas.size)
        assertEquals(0.0, traza.filas[0][0])
        assertTrue(traza.filas[0][2].isNaN())
        assertCercano(0.288, traza.filas[1][1], 1e-14)
        val nombres = res.valor.salidas().map { it.nombre }
        assertEquals(listOf("xₙ", "Iterados", "Ciclo", "Puntos fijos", "λ"), nombres)
        assertEquals(res.valor.iterados.last(), (res.valor.salidas()[0].valor as Valor.Escalar).valor)
        val g = { x: Double -> logistica.en(x, 3.2) }
        val tela = GraficosIteraciones.telarana(g, res.valor)
        val camino = tela.primitivas.filterIsInstance<Polilinea>().last()
        // (x₀, x₀) → (x₀, x₁) → (x₁, x₁) → (x₁, x₂) …
        assertEquals(0.1, camino.xs[0]); assertEquals(0.1, camino.ys[0])
        assertEquals(0.1, camino.xs[1]); assertCercano(0.288, camino.ys[1], 1e-14)
        assertCercano(0.288, camino.xs[2], 1e-14); assertCercano(0.288, camino.ys[2], 1e-14)
        assertEquals(1 + 2 * 20, camino.xs.size)
        assertTrue(tela.primitivas.filterIsInstance<Puntos>().isNotEmpty()) // puntos fijos y ciclo
        assertEquals(21, GraficosIteraciones.serieTemporal(res.valor).primitivas.filterIsInstance<Puntos>().single().xs.size)
        val b = Iteraciones.bifurcacion(logistica, 2.8, 4.0, 50, 0.2, 300, 40, ctx())
        assertIs<Resultado.Exito<Bifurcacion>>(b)
        assertEquals(50 * 40, GraficosIteraciones.bifurcacion(b.valor).primitivas.filterIsInstance<Puntos>().sumOf { it.xs.size })
        assertNotNull(GraficosIteraciones.lyapunov(b.valor))
        val trazaB = assertNotNull(b.traza)
        assertEquals(listOf("r", "período", "λ"), trazaB.columnas)
        assertEquals(50, trazaB.filas.size)
    }

    @Test
    fun `se sabe si una expresion usa el parametro`() {
        val contexto = Contexto()
        assertEquals(true, ReferenciasExpresion.usa("r*x*(1-x)", "r"))
        assertEquals(false, ReferenciasExpresion.usa("x^2 - 1", "r"))
        assertEquals(false, ReferenciasExpresion.usa("sum(r*x, r, 1, 3)", "r")) // índice ligado
        assertNull(ReferenciasExpresion.usa("x +* 2", "r"))
        // y la función compilada en (x, r) sirve de aplicación
        val f = (CompiladorReal.compilar("r*x*(1-x)", listOf("x", "r"), contexto) as Analizado.Ok).valor
        val o = orbita(Aplicacion { x, r -> f.evaluar(doubleArrayOf(x, r)) }, 3.2, 0.1)
        assertEquals(2, o.ciclo?.periodo)
        assertFalse(o.puntosFijos.isEmpty())
    }
}
