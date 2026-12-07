package es.rafael.calcnumerica.core.plot

import java.lang.Math
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.common.ErrorNumerico
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.assertIs

class VistasToqueTest {
    @Test
    fun `el zoom deja fijo el punto bajo el dedo`() {
        val v = Vista(0.0, 10.0, 0.0, 4.0)
        val z = Vistas.zoom(v, 0.25, 0.5, 2.0)
        // el punto de datos de la fracción (0,25; 0,5) es el mismo antes y después
        assertEquals(v.xMin + 0.25 * 10.0, z.xMin + 0.25 * (z.xMax - z.xMin), 1e-12)
        assertEquals(v.yMin + 0.5 * 4.0, z.yMin + 0.5 * (z.yMax - z.yMin), 1e-12)
        assertEquals(5.0, z.xMax - z.xMin, 1e-12)
    }

    @Test
    fun `desplazar mueve la vista una fraccion de su tamano`() {
        val d = Vistas.desplazar(Vista(0.0, 10.0, 0.0, 4.0), 0.1, -0.5)
        assertEquals(1.0, d.xMin, 1e-12); assertEquals(11.0, d.xMax, 1e-12)
        assertEquals(-2.0, d.yMin, 1e-12); assertEquals(2.0, d.yMax, 1e-12)
    }

    @Test
    fun `un zoom no representable deja la vista como estaba`() {
        val v = Vista(1.0, 2.0, 1.0, 2.0)
        var z = v
        repeat(60) { z = Vistas.zoom(z, 0.5, 0.5, 10.0) }
        assertTrue(Vistas.esValida(z))
        assertTrue(z.xMax - z.xMin >= 1e-12 * 1.0, "la anchura no baja de la precisión de los números: ${z.xMax - z.xMin}")
        var lejos = v
        repeat(40) { lejos = Vistas.zoom(lejos, 0.5, 0.5, 0.1) }
        assertTrue(lejos.xMax - lejos.xMin <= 1e15)
        assertEquals(v, Vistas.zoom(v, 0.5, 0.5, Double.NaN))
        assertEquals(v, Vistas.zoom(v, 0.5, 0.5, 0.0))
    }

    @Test
    fun `igualar da la proporcion de la pantalla conservando el centro y sin recortar`() {
        val v = Vista(-1.0, 1.0, -5.0, 5.0)
        val i = Vistas.igualar(v, 2.0)
        assertEquals(2.0, (i.xMax - i.xMin) / (i.yMax - i.yMin), 1e-12)
        assertEquals(0.0, 0.5 * (i.xMin + i.xMax), 1e-12)
        assertTrue(i.xMin <= v.xMin && i.xMax >= v.xMax && i.yMin <= v.yMin && i.yMax >= v.yMax)
        val ancha = Vistas.igualar(Vista(-10.0, 10.0, -1.0, 1.0), 1.0)
        assertEquals(1.0, (ancha.xMax - ancha.xMin) / (ancha.yMax - ancha.yMin), 1e-12)
    }

    @Test
    fun `ajustar puntos da margen y una vista valida incluso con un solo punto`() {
        val v = Vistas.ajustarPuntos(doubleArrayOf(0.0, 2.0, Double.NaN), doubleArrayOf(1.0, 3.0, 5.0))!!
        assertTrue(v.xMin < 0.0 && v.xMax > 2.0 && v.yMin < 1.0 && v.yMax > 3.0)
        assertTrue(Vistas.esValida(Vistas.ajustarPuntos(doubleArrayOf(3.0), doubleArrayOf(3.0))!!))
        assertNull(Vistas.ajustarPuntos(doubleArrayOf(Double.NaN), doubleArrayOf(1.0)))
    }

    @Test
    fun `ajustar cartesianas incluye sin completa y recorta los polos de tan`() {
        val s = Vistas.ajustarCartesianas(listOf({ x: Double -> Math.sin(x) }), -10.0, 10.0)
        assertTrue(s.yMin < -1.0 && s.yMax > 1.0 && s.yMax < 1.5)
        val t = Vistas.ajustarCartesianas(listOf({ x: Double -> Math.tan(x) }), -10.0, 10.0)
        assertTrue(t.yMax < 100.0 && t.yMin > -100.0, "ventana de tan: $t")
        val nada = Vistas.ajustarCartesianas(listOf({ _: Double -> Double.NaN }), -1.0, 1.0)
        assertEquals(-10.0, nada.yMin, 0.0)
    }

    @Test
    fun `el toque halla el punto mas cercano proyectando sobre el segmento`() {
        val p = Polilinea(doubleArrayOf(0.0, 10.0), doubleArrayOf(0.0, 10.0), 0)
        val q = Toque.masCercano(listOf(p), 5.0, 6.0, 0.1, 0.1, 30.0)!!
        assertEquals(5.5, q.x, 1e-9); assertEquals(5.5, q.y, 1e-9)
        assertEquals(0, q.curva)
        assertNull(Toque.masCercano(listOf(p), 5.0, 9.0, 0.1, 0.1, 20.0), "a 28,3 px de la recta: fuera de 20")
    }

    @Test
    fun `el toque elige la curva mas proxima y no cruza los cortes de nan`() {
        val a = Polilinea(doubleArrayOf(0.0, 1.0, Double.NaN, 5.0, 6.0), doubleArrayOf(0.0, 0.0, Double.NaN, 0.0, 0.0), 0)
        val b = Polilinea(doubleArrayOf(0.0, 6.0), doubleArrayOf(2.0, 2.0), 0)
        val q = Toque.masCercano(listOf(a, b), 3.0, 0.1, 0.01, 0.01, 50.0)
        assertTrue(q == null || q.curva == 1, "entre 1 y 5 la curva a no tiene segmento: $q")
        val r = Toque.masCercano(listOf(a, b), 0.5, 0.1, 0.01, 0.01, 50.0)!!
        assertEquals(0, r.curva)
    }

    @Test
    fun `parametros libres de a por sin b por x son a y b en orden`() {
        val ctx = Contexto()
        val r = assertIs<ParametrosLibres.Deteccion.Parametros>(ParametrosLibres.detectar(listOf("a*sin(b*x)+c"), listOf("x"), ctx))
        assertEquals(listOf("a", "b", "c"), r.nombres)
    }

    @Test
    fun `lo ya definido, las constantes y la variable no son parametros`() {
        val ctx = Contexto()
        ctx.definirConstante("k", es.rafael.calcnumerica.core.common.Valor.Escalar(2.0))
        val r = assertIs<ParametrosLibres.Deteccion.Parametros>(ParametrosLibres.detectar(listOf("k*x+pi*e"), listOf("x"), ctx))
        assertEquals(emptyList(), r.nombres)
        val dos = assertIs<ParametrosLibres.Deteccion.Parametros>(ParametrosLibres.detectar(listOf("x^2+y", "x+y*z"), listOf("x"), ctx))
        assertEquals(listOf("y", "z"), dos.nombres)
    }

    @Test
    fun `un producto sin asterisco una funcion desconocida o un error de sintaxis no son parametros`() {
        val ctx = Contexto()
        assertIs<ParametrosLibres.Deteccion.Error>(ParametrosLibres.detectar(listOf("foo(x)"), listOf("x"), ctx))
        assertIs<ParametrosLibres.Deteccion.Error>(ParametrosLibres.detectar(listOf("sin(x"), listOf("x"), ctx))
        val xy = ParametrosLibres.detectar(listOf("xy"), listOf("x", "y"), ctx)
        assertIs<ParametrosLibres.Deteccion.Error>(xy) // «xy» no es un nombre: se sugiere x*y
    }

    @Test
    fun `mas parametros que el maximo es un error`() {
        val r = ParametrosLibres.detectar(listOf("a+b+c+d+e1+f+g+h"), listOf("x"), Contexto())
        assertTrue(r is ParametrosLibres.Deteccion.Error)
    }
}

class AjusteRobustoTest {
    @Test
    fun `unos pocos puntos lejanos no aplastan la vista robusta`() {
        val xs = DoubleArray(200) { Math.cos(it * 0.1) }
        val ys = DoubleArray(200) { Math.sin(it * 0.1) }
        ys[10] = 1e9
        val normal = Vistas.ajustarPuntos(xs, ys)!!
        val robusta = Vistas.ajustarPuntos(xs, ys, robusto = true)!!
        assertTrue(normal.yMax > 1e8)
        assertTrue(robusta.yMax < 5.0, "robusta: $robusta")
    }
}

class ParametrosForzadosTest {
    @Test
    fun `un parametro forzado lo es aunque exista una variable con su nombre`() {
        val ctx = Contexto()
        ctx.definirConstante("a", es.rafael.calcnumerica.core.common.Valor.Escalar(3.0))
        val normal = assertIs<ParametrosLibres.Deteccion.Parametros>(ParametrosLibres.detectar(listOf("a*sin(b*x)"), listOf("x"), ctx))
        assertEquals(listOf("b"), normal.nombres)
        val forzado = assertIs<ParametrosLibres.Deteccion.Parametros>(ParametrosLibres.detectar(listOf("a*sin(b*x)"), listOf("x"), ctx, listOf("a")))
        assertEquals(listOf("a", "b"), forzado.nombres)
        // los que no aparecen se descartan; los reservados y la propia variable x son errores
        assertEquals(emptyList(), assertIs<ParametrosLibres.Deteccion.Parametros>(ParametrosLibres.detectar(listOf("x"), listOf("x"), ctx, listOf("q"))).nombres)
        assertIs<ParametrosLibres.Deteccion.Error>(ParametrosLibres.detectar(listOf("x"), listOf("x"), ctx, listOf("pi")))
        assertIs<ParametrosLibres.Deteccion.Error>(ParametrosLibres.detectar(listOf("x"), listOf("x"), ctx, listOf("x")))
    }
}
