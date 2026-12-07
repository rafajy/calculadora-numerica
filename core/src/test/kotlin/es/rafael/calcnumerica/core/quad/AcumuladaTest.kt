package es.rafael.calcnumerica.core.quad

import java.lang.Math
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Trabajo
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.common.ejecutarProtegido
import es.rafael.calcnumerica.core.csv.CsvEscritor
import es.rafael.calcnumerica.core.csv.OpcionesCsv
import es.rafael.calcnumerica.core.expr.Interprete
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

private fun ctx() = ContextoLimitado(Limites.Predeterminados)
private fun f(c: (Double) -> Double) = FuncionEscalar { c(it) }

/** SPEC §6: la función acumulada F(x) = ∫ₐˣ f (tabla, gráfica, CSV y guardado como función tabulada). */
class AcumuladaTest {
    private fun acumulada(g: FuncionEscalar, a: Double, b: Double, puntos: Int, p: ParametrosIntegral = ParametrosIntegral()) = FuncionAcumulada.calcular(g, a, b, puntos, p, ctx())

    private fun Resultado<Acumulada>.acum(): Acumulada = assertIs<Resultado.Exito<Acumulada>>(this, toString()).valor

    @Test
    fun `la acumulada de cos es sin en todos los puntos con error de maquina`() {
        val a = acumulada(f { cos(it) }, 0.0, 2 * PI, 201).acum()
        assertEquals(201, a.x.size)
        assertEquals(0.0, a.x.first())
        assertEquals(2 * PI, a.x.last())
        for (i in a.x.indices) assertEquals(sin(a.x[i]), a.f[i], 1e-13, "x=${a.x[i]}")
        assertEquals(0.0, a.f[0], 0.0, "F(a) = 0")
    }

    @Test
    fun `la acumulada de exp(-x^2) coincide con la funcion de error`() {
        val a = acumulada(f { exp(-it * it) }, 0.0, 3.0, 61).acum()
        // ∫₀ˣ e^(−t²) dt = (√π/2)·erf(x): la referencia en x = 1 es 0,7468241328124270 (y en 3, 0,8862073482595214)
        val i1 = a.x.indexOfFirst { abs(it - 1.0) < 1e-12 }
        assertEquals(0.7468241328124270, a.f[i1], 1e-13)
        assertEquals(0.8862073482595214, a.f.last(), 1e-13)
    }

    @Test
    fun `las salidas son una funcion tabulada guardable y la tabla para el CSV`() {
        val e = assertIs<Resultado.Exito<Acumulada>>(acumulada(f { cos(it) }, 0.0, 2 * PI, 201))
        val salidas = e.valor.salidas()
        assertEquals("F(x) como función tabulada", salidas[0].nombre)
        val tab = assertIs<Valor.FuncionTabulada>(salidas[0].valor)
        assertEquals(201, tab.numPuntos)
        assertEquals("Tabla (x, F(x))", salidas[1].nombre)
        val tabla = assertIs<Valor.Tabla>(salidas[1].valor)
        assertEquals(listOf("x", "F(x)"), tabla.columnas)
        assertEquals(201, tabla.numFilas)
        assertEquals(MetodoId.INTEG_ACUMULADA, e.metodo)
    }

    @Test
    fun `guardada como funcion tabulada se puede llamar en la calculadora`() {
        val tab = assertIs<Valor.FuncionTabulada>(acumulada(f { cos(it) }, 0.0, 2 * PI, 201).acum().salidas()[0].valor)
        val i = Interprete()
        assertEquals(null, i.contexto.definirConstante("F", tab))
        // en un nodo es exacta; entre nodos, interpolación lineal (error ≤ h²/8·max|F''| = (2π/200)²/8 ≈ 1,2e-4)
        val nodo = assertIs<Resultado.Exito<Valor>>(i.ejecutar("F(${tab.xs()[50]})"))
        assertEquals(sin(tab.xs()[50]), (nodo.valor as Valor.Escalar).valor, 1e-13)
        val medio = assertIs<Resultado.Exito<Valor>>(i.ejecutar("F(1.0)"))
        assertEquals(sin(1.0), (medio.valor as Valor.Escalar).valor, 2e-4)
        // fuera del dominio no hay extrapolación
        assertIs<Resultado.Fallo>(i.ejecutar("F(7.0)"))
        // se compone con otras funciones del lenguaje
        assertEquals(2.0 * sin(tab.xs()[100]), ((i.ejecutar("2*F(${tab.xs()[100]})") as Resultado.Exito).valor as Valor.Escalar).valor, 1e-13)
    }

    @Test
    fun `la tabla se exporta a CSV con coma decimal y cabecera`() {
        val tabla = assertIs<Valor.Tabla>(acumulada(f { cos(it) }, 0.0, 1.0, 5).acum().salidas()[1].valor)
        val csv = assertNotNull(CsvEscritor.deValor(tabla, OpcionesCsv(';', ',', true), false))
        val lineas = csv.trim().lines()
        assertEquals("x;F(x)", lineas[0])
        assertEquals(6, lineas.size)
        assertTrue(lineas[1].startsWith("0;0") || lineas[1].startsWith("0,0;0,0") || lineas[1].startsWith("0;"), lineas[1])
        assertTrue(lineas[2].contains(','), "coma decimal: ${lineas[2]}")
    }

    @Test
    fun `cumple el contrato comun con el error acumulado y la comprobacion de la integral total con otra regla`() {
        val e = assertIs<Resultado.Exito<Acumulada>>(acumulada(f { exp(-it * it) }, 0.0, 3.0, 31))
        assertEquals(listOf("x", "F(x)", "error acumulado"), e.traza!!.columnas)
        assertEquals(31, e.traza.filas.size)
        assertTrue(e.traza.filas.zipWithNext().all { (p, q) -> q[2] >= p[2] }, "el error acumulado no decrece")
        assertTrue(abs(e.valor.f.last() - 0.8862073482595214) <= 20 * e.errorEstimado!!.absoluto!! + 1e-13)
        assertTrue(e.comprobacion!!.superada, e.comprobacion.toString())
        assertTrue(e.evaluaciones > 31 * 15 / 2)
    }

    @Test
    fun `da lo mismo con f multiplicada por 1e-8 y por 1e8 y con integrandos que cambian de signo`() {
        for (k in listOf(1e-8, 1e8)) {
            val a = acumulada(f { k * cos(it) }, 0.0, 2 * PI, 101).acum()
            for (i in a.x.indices) assertEquals(k * sin(a.x[i]), a.f[i], abs(k) * 1e-12, "k=$k")
        }
    }

    @Test
    fun `una estructura estrecha entre los puntos de salida no se pierde`() {
        // una campana de ancho 0,01 en x = 4,3 con solo 11 puntos de salida en [0, 10]: la acumulada debe subir 0,01·√π en esa zona
        val a = acumulada(f { exp(-((it - 4.3) / 0.01).let { u -> u * u }) }, 0.0, 10.0, 11).acum()
        assertEquals(0.0, a.f[4], 1e-12)
        assertEquals(0.01 * sqrt(PI), a.f[5], 1e-10)
    }

    @Test
    fun `valida los parametros`() {
        val g = f { it }
        for (r in listOf(acumulada(g, 1.0, 1.0, 10), acumulada(g, 2.0, 1.0, 10), acumulada(g, 0.0, 1.0, 1), acumulada(g, 0.0, 1.0, 1_000_000), acumulada(g, Double.NaN, 1.0, 10), acumulada(g, 0.0, Double.POSITIVE_INFINITY, 10), acumulada(g, 0.0, 1.0, 10, ParametrosIntegral(tolRel = 2.0)))) {
            assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(r).error)
        }
        assertIs<ErrorNumerico.FuncionNoDefinida>(assertIs<Resultado.Fallo>(acumulada(f { 1 / it }, 0.0, 1.0, 10)).error)
        val c = ContextoLimitado(Limites(100L, 30_000L, 1_000_000L))
        assertIs<ErrorNumerico.LimiteEvaluaciones>(assertIs<Resultado.Fallo>(ejecutarProtegido(Trabajo { cc -> FuncionAcumulada.calcular(f { sin(it) }, 0.0, 1.0, 100, ParametrosIntegral(), cc) }, c)).error)
    }

    @Test
    fun `si un tramo no converge el fallo dice cual`() {
        val r = acumulada(f { Math.cos(1 / (it + 1e-9)) }, 0.0, 1.0, 5, ParametrosIntegral(maxSubdivisiones = 5))
        val e = assertIs<ErrorNumerico.NoConverge>(assertIs<Resultado.Fallo>(r).error)
        assertTrue("tramo" in (e.detalle ?: ""), e.detalle)
    }

    private fun sqrt(x: Double) = Math.sqrt(x)
}
