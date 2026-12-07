package es.rafael.calcnumerica.core.plot

import es.rafael.calcnumerica.core.plataforma.toDouble
import java.lang.Math
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.CompiladorReal
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import es.rafael.calcnumerica.core.roots.ParametrosRaiz
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** El explorador de raíces, extremos e intersecciones (SPEC §8): casos de PLAN 5B y los falsos positivos que debe rechazar. */
class ExploradorTest {
    private fun ctx() = ContextoLimitado(Limites.Predeterminados)

    private fun f(texto: String): FuncionEscalar {
        val fr = (CompiladorReal.compilar(texto, listOf("x")) as Analizado.Ok).valor
        return FuncionEscalar { fr.evaluar(it) }
    }

    private fun marcas(r: Resultado<Hallazgos>): List<Marcador> = assertIs<Resultado.Exito<Hallazgos>>(r, r.toString()).valor.marcadores

    private fun extremos(texto: String, a: Double, b: Double) = marcas(Explorador.extremos(f(texto), a, b, ParametrosRaiz(), ctx()))

    @Test
    fun `x menos 2 al cuadrado mas 1 en 0 a 5 tiene un unico minimo en x igual 2 con f igual 1`() {
        val m = extremos("(x-2)^2+1", 0.0, 5.0)
        assertEquals(1, m.size, "sólo el mínimo interior (los extremos del intervalo no se buscan)")
        assertEquals(TipoMarcador.MINIMO, m[0].tipo)
        assertEquals(2.0, m[0].x, 1e-7)
        assertEquals(1.0, m[0].y, 1e-13)
    }

    @Test
    fun `sin x en 0 a 2 pi tiene el maximo en pi medios y el minimo en 3 pi medios`() {
        val m = extremos("sin(x)", 0.0, 2 * PI)
        assertEquals(listOf(TipoMarcador.MAXIMO, TipoMarcador.MINIMO), m.map { it.tipo })
        assertEquals(PI / 2, m[0].x, 1e-7); assertEquals(1.0, m[0].y, 1e-14)
        assertEquals(3 * PI / 2, m[1].x, 1e-7); assertEquals(-1.0, m[1].y, 1e-14)
        assertTrue(m.all { it.residuo < 1e-6 }, "residuo (|f′| normalizado) de cada marcador: ${m.map { it.residuo }}")
    }

    @Test
    fun `el coseno en menos 10 a 10 tiene 3 maximos y 4 minimos`() {
        val m = extremos("cos(x)", -10.0, 10.0)
        assertEquals(listOf(-3, -1, 1, 3).map { it * PI }, m.filter { it.tipo == TipoMarcador.MINIMO }.map { it.x }.sorted().let { xs -> xs.map { Math.round(it / PI) * PI } })
        assertEquals(3, m.count { it.tipo == TipoMarcador.MAXIMO })
        assertEquals(4, m.count { it.tipo == TipoMarcador.MINIMO })
        for (e in m) assertEquals(cos(e.x), e.y, 1e-14)
        assertEquals(m.sortedBy { it.x }, m, "salen ordenados por x")
    }

    @Test
    fun `x al cubo menos 3x en menos 3 a 3 tiene un maximo en menos 1 y un minimo en 1`() {
        val m = extremos("x^3-3*x", -3.0, 3.0)
        assertEquals(2, m.size)
        assertEquals(TipoMarcador.MAXIMO, m[0].tipo); assertEquals(-1.0, m[0].x, 1e-7); assertEquals(2.0, m[0].y, 1e-13)
        assertEquals(TipoMarcador.MINIMO, m[1].tipo); assertEquals(1.0, m[1].x, 1e-7); assertEquals(-2.0, m[1].y, 1e-13)
    }

    @Test
    fun `un minimo en una esquina como abs x se halla y un polo como uno partido por x no es un extremo`() {
        val esquina = extremos("abs(x)", -1.0, 1.0)
        assertEquals(1, esquina.size)
        assertEquals(0.0, esquina[0].x, 1e-7)
        // 1/(x − 0,0013) tiene un polo DENTRO de una celda de la malla (y un «mínimo» aparente junto a él) (la función se hace enorme): se descartan, no son extremos
        val r = Explorador.extremos(f("1/(x-0.0013)"), -2.0, 2.0, ParametrosRaiz(), ctx())
        assertIs<ErrorNumerico.SinHallazgos>(assertIs<Resultado.Fallo>(r, r.toString()).error)
        assertTrue(assertIs<Resultado.Fallo>(r).avisos.any { "descart" in it.mensaje }, "el aviso dice qué se descartó")
        // tan x tiene polos y ningún extremo
        assertIs<Resultado.Fallo>(Explorador.extremos(f("tan(x)"), -1.4, 1.4 + 0.2, ParametrosRaiz(), ctx()))
    }

    @Test
    fun `una funcion monotona o constante no tiene extremos interiores`() {
        assertIs<Resultado.Fallo>(Explorador.extremos(f("x"), -1.0, 1.0, ParametrosRaiz(), ctx()))
        assertIs<Resultado.Fallo>(Explorador.extremos(f("5"), -1.0, 1.0, ParametrosRaiz(), ctx()))
        assertIs<Resultado.Fallo>(Explorador.extremos(f("floor(x)"), -3.5, 3.5, ParametrosRaiz(), ctx()))
    }

    @Test
    fun `los extremos no dependen de la escala de f ni de x`() {
        for (k in listOf(1e-8, 1e8)) {
            val m = marcas(Explorador.extremos(FuncionEscalar { k * sin(it) }, 0.0, 2 * PI, ParametrosRaiz(), ctx()))
            assertEquals(2, m.size, "f×$k")
            assertEquals(PI / 2, m[0].x, 1e-6, "f×$k")
            val s = marcas(Explorador.extremos(FuncionEscalar { sin(it / k) }, 0.0, 2 * PI * k, ParametrosRaiz(), ctx()))
            assertEquals(2, s.size, "x×$k")
            assertEquals(PI / 2 * k, s[0].x, 1e-6 * k, "x×$k")
        }
    }

    @Test
    fun `las raices de sin x en 0 a 10 son 0, pi, 2 pi y 3 pi con residuo pequeno`() {
        val m = marcas(Explorador.raices(f("sin(x)"), 0.0, 10.0, ParametrosRaiz(), ctx()))
        assertEquals(listOf(0.0, PI, 2 * PI, 3 * PI), m.map { it.x }.map { if (abs(it) < 1e-9) 0.0 else it }.let { xs -> xs.mapIndexed { k, x -> if (abs(x - k * PI) < 1e-9) k * PI else x } })
        assertTrue(m.all { it.tipo == TipoMarcador.RAIZ && abs(it.y) < 1e-12 && it.residuo < 1e-12 })
    }

    @Test
    fun `tan x en 1 a 2 no tiene raices y el polo se descarta en vez de marcarse`() {
        val r = Explorador.raices(f("tan(x)"), 1.0, 2.0, ParametrosRaiz(), ctx())
        assertIs<ErrorNumerico.SinRaices>(assertIs<Resultado.Fallo>(r, r.toString()).error)
    }

    @Test
    fun `x al cuadrado y x mas 2 se cortan en menos 1 y en 2`() {
        val m = marcas(Explorador.intersecciones(f("x^2"), f("x+2"), -3.0, 3.0, ParametrosRaiz(), ctx()))
        assertEquals(2, m.size)
        assertEquals(-1.0, m[0].x, 1e-10); assertEquals(1.0, m[0].y, 1e-10)
        assertEquals(2.0, m[1].x, 1e-10); assertEquals(4.0, m[1].y, 1e-10)
        assertTrue(m.all { it.tipo == TipoMarcador.INTERSECCION && it.residuo < 1e-10 }, "residuo = |f − g|: ${m.map { it.residuo }}")
    }

    @Test
    fun `los textos de las intersecciones hablan de intersecciones y no de raices`() {
        val r = assertIs<Resultado.Exito<Hallazgos>>(Explorador.intersecciones(f("x^2"), f("x+2"), -3.0, 3.0, ParametrosRaiz(), ctx()))
        assertTrue(r.avisos.none { "raíz" in it.mensaje || "raíces" in it.mensaje }, r.avisos.toString())
        assertTrue("intersección" in r.comprobacion!!.metodo && "f − g" in r.comprobacion.metodo, r.comprobacion.toString())
    }

    @Test
    fun `seno y coseno se cortan en pi cuartos y 5 pi cuartos`() {
        val m = marcas(Explorador.intersecciones(f("sin(x)"), f("cos(x)"), 0.0, 2 * PI, ParametrosRaiz(), ctx()))
        assertEquals(2, m.size)
        assertEquals(PI / 4, m[0].x, 1e-10); assertEquals(sqrt(0.5), m[0].y, 1e-10)
        assertEquals(5 * PI / 4, m[1].x, 1e-10); assertEquals(-sqrt(0.5), m[1].y, 1e-10)
    }

    @Test
    fun `una parabola y su tangente se tocan en un punto y dos curvas paralelas no se cortan`() {
        val tangente = marcas(Explorador.intersecciones(f("x^2"), f("2*x-1"), -3.0, 3.0, ParametrosRaiz(), ctx()))
        assertEquals(1, tangente.size)
        assertEquals(1.0, tangente[0].x, 1e-6) // tangencial: precisión √ε
        val r = Explorador.intersecciones(f("x"), f("x+1"), -3.0, 3.0, ParametrosRaiz(), ctx())
        assertIs<ErrorNumerico.SinHallazgos>(assertIs<Resultado.Fallo>(r, r.toString()).error)
    }

    @Test
    fun `una interseccion en un polo se descarta`() {
        // 1/x y -1/x: la diferencia 2/x cambia de signo en 0 pero es un polo, no una intersección
        val r = Explorador.intersecciones(f("1/x"), f("-1/x"), -2.0, 2.0, ParametrosRaiz(), ctx())
        assertIs<Resultado.Fallo>(r)
    }

    @Test
    fun `el resultado lleva la tabla de marcadores guardable y un criterio con residuo`() {
        val r = assertIs<Resultado.Exito<Hallazgos>>(Explorador.extremos(f("sin(x)"), 0.0, 2 * PI, ParametrosRaiz(), ctx()))
        val tabla = r.valor.salidas().single().valor
        assertIs<Valor.Tabla>(tabla)
        assertEquals(listOf("tipo", "x", "y", "residuo"), tabla.columnas)
        assertEquals(2, tabla.numFilas)
        assertEquals(TipoMarcador.MAXIMO.codigo.toDouble(), tabla[0, 0])
        assertTrue(r.comprobacion!!.superada)
        assertTrue(r.avisos.any { "local" in it.mensaje }, "se dice que son extremos locales")
    }

    @Test
    fun `un intervalo no valido o una malla fuera de rango es un error tipado`() {
        assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(Explorador.extremos(f("x"), 1.0, 1.0, ParametrosRaiz(), ctx())).error)
        assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(Explorador.extremos(f("x"), 0.0, 1.0, ParametrosRaiz(), ctx(), malla = 2)).error)
        assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(Explorador.intersecciones(f("x"), f("x"), 0.0, Double.POSITIVE_INFINITY, ParametrosRaiz(), ctx())).error)
    }

    @Test
    fun `los extremos de una curva dentro de un intervalo dado del reves se hallan igual`() {
        val m = extremos("sin(x)", 2 * PI, 0.0)
        assertEquals(2, m.size)
    }
}
