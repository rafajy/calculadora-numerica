package es.rafael.calcnumerica.core.plot

import es.rafael.calcnumerica.core.plataforma.toDouble
import java.lang.Math
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.csv.CsvEscritor
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.CompiladorReal
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.expr.Indefinicion
import kotlin.math.ln
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Fase 19C: la tabla de valores (abscisas exactas, puntos no definidos con su motivo, límites, lo que se guarda y se exporta). */
class TablaValoresTest {
    private val contexto = Contexto()

    private fun xs(a: Double, b: Double, paso: TablaValores.Paso): DoubleArray {
        val r = TablaValores.abscisas(a, b, paso)
        assertNull(r.error, r.error?.mensaje)
        return r.xs!!
    }

    private fun columna(fuente: String): TablaValores.Columna {
        val f = (CompiladorReal.compilar(fuente, listOf("x"), contexto) as Analizado.Ok).valor
        return TablaValores.Columna(fuente, { x -> f.evaluar(x) }) { x -> Indefinicion.motivo(fuente, "x", x, contexto) }
    }

    @Test
    fun `las abscisas son a + k·h en decimal, sin acumular el paso`() {
        // 3·0,1 en double es 0,30000000000000004: aquí sale 0,3, el double más cercano al decimal
        val d = xs(0.0, 1.0, TablaValores.Paso.Fijo(0.1))
        assertEquals(11, d.size)
        for (k in 0..10) assertEquals("0.$k".let { if (k == 10) "1.0" else it }.toDouble(), d[k], "x$k")
        assertEquals(0.3, d[3], 0.0)
        // el extremo b solo si b − a es múltiplo del paso
        assertContentEquals(doubleArrayOf(0.0, 0.3, 0.6, 0.9), xs(0.0, 1.0, TablaValores.Paso.Fijo(0.3)))
        // con un número de puntos el extremo b sale siempre exacto
        assertContentEquals(d, xs(0.0, 1.0, TablaValores.Paso.Puntos(11)))
        val tercios = xs(0.0, 1.0, TablaValores.Paso.Puntos(4))
        assertContentEquals(doubleArrayOf(0.0, 1.0 / 3, 2.0 / 3, 1.0), tercios)
        // de b hacia a con paso negativo
        assertContentEquals(doubleArrayOf(1.0, 0.75, 0.5, 0.25, 0.0), xs(1.0, 0.0, TablaValores.Paso.Fijo(-0.25)))
        assertContentEquals(doubleArrayOf(2.0), xs(2.0, 2.0, TablaValores.Paso.Fijo(0.5)))
        assertContentEquals(doubleArrayOf(-1.0, -0.5, 0.0, 0.5, 1.0), xs(-1.0, 1.0, TablaValores.Paso.Fijo(0.5)))
        // un paso que no es decimal (π/4) llega redondeado: 4·h en decimal se pasa de π en 1e-17, y aun así b entra (y es b exacto)
        val cuartos = xs(0.0, Math.PI, TablaValores.Paso.Fijo(Math.PI / 4))
        assertEquals(5, cuartos.size)
        assertEquals(Math.PI, cuartos[4], 0.0)
        assertEquals(Math.PI / 2, cuartos[2], 1e-15)
        // pero un b que de verdad no es múltiplo (por 1e-12) no
        assertEquals(10, xs(0.0, 1.0 - 1e-12, TablaValores.Paso.Fijo(0.1)).size)
    }

    @Test
    fun `escala 1e-8 y 1e8`() {
        val chicas = xs(1e-8, 2e-8, TablaValores.Paso.Fijo(1e-9))
        assertEquals(11, chicas.size)
        assertEquals(1.3e-8, chicas[3], 0.0)
        assertEquals(2e-8, chicas[10], 0.0)
        val grandes = xs(1e8, 2e8, TablaValores.Paso.Fijo(1e7))
        assertEquals(11, grandes.size)
        assertEquals(1.3e8, grandes[3], 0.0)
        val r = ok(TablaValores.tabular(listOf(columna("1e-8*x^2"), columna("1e8*x")), chicas))
        assertEquals(1e-8 * 1.3e-8 * 1.3e-8, r.valor.y(0, 3)!!, 1e-15 * 1e-8 * 1.69e-16)
        assertEquals(1.3, r.valor.y(1, 3)!!, 1e-15)
    }

    @Test
    fun `pasos y puntos no validos y el limite de filas dan un error claro`() {
        fun error(a: Double, b: Double, p: TablaValores.Paso) = assertNotNull(TablaValores.abscisas(a, b, p).error, "$a $b $p")
        assertEquals(TablaValores.CampoAbscisas.PASO, error(0.0, 1.0, TablaValores.Paso.Fijo(0.0)).campo)
        assertTrue("hacia" in error(0.0, 1.0, TablaValores.Paso.Fijo(-0.1)).mensaje)
        assertEquals(TablaValores.CampoAbscisas.PUNTOS, error(0.0, 1.0, TablaValores.Paso.Puntos(1)).campo)
        val muchas = error(0.0, 1.0, TablaValores.Paso.Fijo(1e-5))
        assertEquals(TablaValores.CampoAbscisas.PASO, muchas.campo)
        assertTrue("100001" in muchas.mensaje.replace(" ", "") && "10000" in muchas.mensaje.replace(" ", ""), muchas.mensaje)
        assertEquals(TablaValores.CampoAbscisas.PUNTOS, error(0.0, 1.0, TablaValores.Paso.Puntos(TablaValores.MAX_FILAS + 1)).campo)
        assertEquals(TablaValores.MAX_FILAS, xs(0.0, 1.0, TablaValores.Paso.Puntos(TablaValores.MAX_FILAS)).size)
        // un paso absurdo frente al intervalo no cuelga: se cuenta en decimal sin generar las filas
        assertEquals(TablaValores.CampoAbscisas.PASO, error(-1e300, 1e300, TablaValores.Paso.Fijo(1e-300)).campo)
        assertEquals(TablaValores.CampoAbscisas.DESDE, error(Double.NaN, 1.0, TablaValores.Paso.Fijo(0.1)).campo)
    }

    private fun ok(r: Resultado<TablaDeValores>) = assertIs<Resultado.Exito<TablaDeValores>>(r, r.toString())

    @Test
    fun `los puntos no definidos salen como hueco con su motivo, nunca como NaN guardado`() {
        val x = xs(-1.0, 1.0, TablaValores.Paso.Fijo(0.5))
        val r = ok(TablaValores.tabular(listOf(columna("ln(x)"), columna("x^2")), x))
        assertEquals(MetodoId.TABLA_VALORES, r.metodo)
        val t = r.valor
        assertEquals(5, t.numFilas)
        assertEquals(listOf("ln(x)", "x^2"), t.nombres)
        for (i in 0..2) assertNull(t.y(0, i), "ln en ${x[i]}")
        assertEquals(ln(0.5), t.y(0, 3)!!, 0.0)
        assertEquals(0.0, t.y(0, 4)!!, 0.0)
        for (i in 0..4) assertEquals(x[i] * x[i], t.y(1, i)!!, 0.0)
        // los tres seguidos (−1, −0,5 y 0) son un hueco, con el motivo del primero
        val h = t.huecos.single()
        assertEquals(0, h.funcion)
        assertEquals(-1.0, h.desde)
        assertEquals(0.0, h.hasta)
        assertEquals(3, h.puntos)
        assertTrue("complejo" in h.motivo, h.motivo)
        assertEquals(3, t.filasConHuecos)
        // lo que se guarda en una variable: las filas completas (una tabla no guarda huecos), y un aviso lo dice
        val guardada = t.salidas().first().valor as Valor.Tabla
        assertEquals(listOf("x", "ln(x)", "x^2"), guardada.columnas)
        assertEquals(2, guardada.numFilas)
        assertContentEquals(doubleArrayOf(0.5, ln(0.5), 0.25), guardada.fila(0))
        assertTrue(r.avisos.any { "3" in it.mensaje && "fila" in it.mensaje }, r.avisos.toString())
        // el CSV lleva todas las filas, con el hueco vacío y los números a precisión completa
        val csv = CsvEscritor.escribirCeldas(t.columnasCsv(), t.celdas(), es.rafael.calcnumerica.core.csv.OpcionesCsv(separador = ',', decimal = '.'))
        val lineas = csv.trim().lines()
        assertEquals("x,ln(x),x^2", lineas[0])
        assertEquals("-1,,1", lineas[1])
        assertEquals("0.5,${ln(0.5)},0.25", lineas[4])
        assertEquals(r.evaluaciones, 10L)
        // la tabla entera va como traza (para la pantalla y el PDF), con NaN = «—» en el hueco
        val traza = r.traza!!
        assertEquals(t.columnasCsv(), traza.columnas)
        assertEquals(5, traza.filas.size)
        assertTrue(traza.filas[0][1].isNaN())
        // la gráfica: una línea (cortada en el hueco) y los puntos de cada función
        val escena = assertNotNull(TablaValores.escena(t))
        assertEquals(4, escena.primitivas.size)
    }

    @Test
    fun `motivos de puntos no definidos`() {
        assertTrue("complejo" in Indefinicion.motivo("sqrt(x)", "x", -4.0, contexto))
        val cero = Indefinicion.motivo("1/x", "x", 0.0, contexto)
        assertTrue(cero.isNotBlank() && "NaN" !in cero, cero)
        val grande = Indefinicion.motivo("exp(x)", "x", 1000.0, contexto)
        assertTrue("finit" in grande || "desborda" in grande || "rango" in grande, grande)
        assertTrue(Indefinicion.motivo("ln(x)", "x", 0.0, contexto).isNotBlank())
    }

    @Test
    fun `huecos separados y una funcion sin ningun punto definido`() {
        // tan no está definida (da un número enorme, no un NaN) en π/2, pero 1/(x-1) sí deja un hueco en 1 y otro en 3 con 1/((x-1)(x-3))
        val x = xs(0.0, 4.0, TablaValores.Paso.Fijo(1.0))
        val t = ok(TablaValores.tabular(listOf(columna("1/((x-1)*(x-3))")), x)).valor
        assertEquals(listOf(1.0, 3.0), t.huecos.map { it.desde })
        assertEquals(listOf(1, 1), t.huecos.map { it.puntos })
        // si ninguna función está definida en ningún punto no hay tabla que enseñar
        val nada = TablaValores.tabular(listOf(columna("ln(x)")), xs(-2.0, -1.0, TablaValores.Paso.Fijo(0.5)))
        assertIs<ErrorNumerico.FuncionNoDefinida>((nada as Resultado.Fallo).error)
        // pero si otra sí lo está, la tabla sale (y lo guardado no tiene filas completas)
        val media = ok(TablaValores.tabular(listOf(columna("ln(x)"), columna("x")), xs(-2.0, -1.0, TablaValores.Paso.Fijo(0.5)))).valor
        assertEquals(0, (media.salidas().first().valor as Valor.Tabla).numFilas)
    }

    @Test
    fun `como mucho cuatro funciones y se puede cancelar`() {
        val x = xs(0.0, 1.0, TablaValores.Paso.Fijo(0.5))
        val cinco = TablaValores.tabular(List(5) { columna("x") }, x)
        assertIs<ErrorNumerico.ParametroInvalido>((cinco as Resultado.Fallo).error)
        var llamadas = 0
        val cancelado = ContextoLimitado(Limites.Predeterminados, cancelado = { ++llamadas > 3 }, intervaloTiempo = 1)
        val r = es.rafael.calcnumerica.core.common.ejecutarProtegido({ c -> TablaValores.tabular(listOf(columna("x")), xs(0.0, 1.0, TablaValores.Paso.Puntos(5000)), c) }, cancelado)
        assertIs<ErrorNumerico.Cancelado>((r as Resultado.Fallo).error)
    }
}
