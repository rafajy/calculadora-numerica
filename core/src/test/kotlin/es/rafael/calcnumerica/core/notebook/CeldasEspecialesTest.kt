package es.rafael.calcnumerica.core.notebook

import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.plot.Polilinea
import kotlin.math.E
import kotlin.math.PI
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Fase 27I (PH09): celdas de gráfica y de método en el cuaderno, con recálculo reactivo. Cambiar una variable redibuja solo las gráficas que la
 * usan; los métodos dan los valores de referencia (√2, ∫₀¹ eˣ = e − 1, mínimo de (x − 1)² en 1, d/dx sin en 0 = 1) y se usan desde otras celdas.
 */
class CeldasEspecialesTest {
    private fun c(id: Long, tipo: TipoCelda, texto: String) = CeldaFuente(id, tipo, texto)

    @Test
    fun `cambiar una variable redibuja solo las graficas que la usan`() {
        val cu = Cuaderno()
        val celdas = listOf(
            c(1, TipoCelda.EXPRESION, "a = 2"),
            c(2, TipoCelda.EXPRESION, "b = 1"),
            c(3, TipoCelda.GRAFICA, "a*sin(x); x^2; [-3, 3]"),
            c(4, TipoCelda.GRAFICA, "b*cos(x); [0, 2*pi]"),
        )
        cu.sincronizar(celdas)
        cu.recalcular()
        val g3 = assertIs<EstadoCelda.Grafica>(cu.estados[3])
        assertEquals(2, g3.escena.primitivas.filterIsInstance<Polilinea>().size)
        val g4 = assertIs<EstadoCelda.Grafica>(cu.estados[4])
        // la ventana de 4 va de 0 a 2π
        val xs = g4.escena.primitivas.filterIsInstance<Polilinea>().flatMap { p -> p.xs.filter { it.isFinite() } }
        assertEquals(0.0, xs.min(), 1e-12); assertEquals(2 * PI, xs.max(), 1e-12)
        // cambiar a: solo la celda 1 y la gráfica 3
        val sucias = cu.sincronizar(listOf(c(1, TipoCelda.EXPRESION, "a = 5")) + celdas.drop(1))
        assertEquals(setOf(1L, 3L), sucias)
        assertEquals(listOf(1L, 3L), cu.recalcular())
        val nueva = assertIs<EstadoCelda.Grafica>(cu.estados[3])
        assertTrue(nueva.escena.primitivas.filterIsInstance<Polilinea>().first().ys.filter { it.isFinite() }.max() > 4.9)
        assertTrue(cu.estados[4] === g4) // no se volvió a dibujar
    }

    @Test
    fun `los metodos dan sus referencias y se usan desde otras celdas`() {
        val cu = Cuaderno()
        cu.sincronizar(listOf(
            c(1, TipoCelda.METODO, "r = raiz(x^2 - k, 0, 2)"),
            c(2, TipoCelda.EXPRESION, "k = 2"),
            c(3, TipoCelda.METODO, "integral(exp(x), 0, 1)"),
            c(4, TipoCelda.METODO, "m = minimo((x - 1)^2 + 3, -2, 4)"),
            c(5, TipoCelda.METODO, "derivada(sin(x), 0)"),
            c(6, TipoCelda.EXPRESION, "r^2 + m"),
        ))
        cu.recalcular()
        val r = assertIs<EstadoCelda.Metodo>(cu.estados[1])
        assertEquals(sqrt(2.0), r.valor, 1e-12); assertEquals("r", r.nombre)
        assertEquals(E - 1, assertIs<EstadoCelda.Metodo>(cu.estados[3]).valor, 1e-13)
        assertEquals(1.0, assertIs<EstadoCelda.Metodo>(cu.estados[4]).valor, 1e-6)
        assertEquals(1.0, assertIs<EstadoCelda.Metodo>(cu.estados[5]).valor, 1e-9)
        assertEquals(3.0, (assertIs<EstadoCelda.Calculada>(cu.estados[6]).valor as es.rafael.calcnumerica.core.common.Valor.Escalar).valor, 1e-6)
        // cambiar k recalcula la raíz y lo que la usa, no la integral
        val sucias = cu.sincronizar(listOf(
            c(1, TipoCelda.METODO, "r = raiz(x^2 - k, 0, 2)"), c(2, TipoCelda.EXPRESION, "k = 3"), c(3, TipoCelda.METODO, "integral(exp(x), 0, 1)"),
            c(4, TipoCelda.METODO, "m = minimo((x - 1)^2 + 3, -2, 4)"), c(5, TipoCelda.METODO, "derivada(sin(x), 0)"), c(6, TipoCelda.EXPRESION, "r^2 + m"),
        ))
        assertEquals(setOf(1L, 2L, 6L), sucias)
        cu.recalcular()
        assertEquals(sqrt(3.0), assertIs<EstadoCelda.Metodo>(cu.estados[1]).valor, 1e-12)
    }

    @Test
    fun `errores de las celdas nuevas`() {
        val cu = Cuaderno()
        cu.sincronizar(listOf(
            c(1, TipoCelda.METODO, "raiz(x^2 + 1, 0, 2)"), // sin raíz
            c(2, TipoCelda.METODO, "solve(x, 0, 1)"), // método desconocido
            c(3, TipoCelda.METODO, "integral(x, 0)"), // faltan argumentos
            c(4, TipoCelda.GRAFICA, "sin(x); [1]"), // ventana mal escrita
            c(5, TipoCelda.GRAFICA, "sqrt(x - 100); [0, 1]"), // no definida
            c(6, TipoCelda.METODO, "q = raiz(x - q, 0, 1)"), // se usa a sí misma
            c(7, TipoCelda.GRAFICA, "x*z; [0, 1]"), // z no existe
        ))
        cu.recalcular()
        for (id in 1L..7L) assertIs<EstadoCelda.Fallida>(cu.estados[id], "celda $id: ${cu.estados[id]}")
        assertIs<ErrorNumerico.DependenciaCircular>((cu.estados[6] as EstadoCelda.Fallida).error)
    }
}
