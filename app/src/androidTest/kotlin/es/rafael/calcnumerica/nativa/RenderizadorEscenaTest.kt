package es.rafael.calcnumerica.nativa

import android.graphics.Bitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import es.rafael.calcnumerica.core.common.Traza
import es.rafael.calcnumerica.core.plot.EjeSpec
import es.rafael.calcnumerica.core.plot.GraficosRaiz
import es.rafael.calcnumerica.core.plot.LineaHorizontal
import es.rafael.calcnumerica.core.plot.LineaVertical
import es.rafael.calcnumerica.core.plot.PlotScene
import es.rafael.calcnumerica.core.plot.Polilinea
import es.rafael.calcnumerica.core.plot.Puntos
import es.rafael.calcnumerica.core.plot.TipoEscala
import es.rafael.calcnumerica.nativa.ui.graficos.RenderizadorEscena
import es.rafael.calcnumerica.nativa.ui.graficos.TemaGrafico
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** El renderizador único de gráficos (pantalla, PNG y PDF) probado sobre un `Bitmap`, sin interfaz. */
@RunWith(AndroidJUnit4::class)
class RenderizadorEscenaTest {
    private val ROJO = 0xFFC62828.toInt()
    private val AZUL = 0xFF1F4E8C.toInt()
    private val VERDE = 0xFF2E7D32.toInt()

    private fun Bitmap.contar(color: Int, tolerancia: Int = 24): Int {
        var n = 0
        val pixeles = IntArray(width * height)
        getPixels(pixeles, 0, width, 0, 0, width, height)
        for (p in pixeles) {
            if (cerca(p, color, tolerancia)) n++
        }
        return n
    }

    private fun cerca(a: Int, b: Int, t: Int) =
        Math.abs(((a shr 16) and 255) - ((b shr 16) and 255)) <= t && Math.abs(((a shr 8) and 255) - ((b shr 8) and 255)) <= t && Math.abs((a and 255) - (b and 255)) <= t

    private fun recta() = PlotScene(
        listOf(Polilinea(doubleArrayOf(0.0, 1.0, 2.0, 3.0), doubleArrayOf(0.0, 1.0, 4.0, 9.0), AZUL, 2f), Puntos(doubleArrayOf(1.0, 2.0), doubleArrayOf(1.0, 4.0), ROJO, 4f), LineaVertical(1.5, VERDE)),
        EjeSpec("x"), EjeSpec("y"), "Parábola",
    )

    @Test
    fun dibujaLaCurvaLosPuntosLaLineaVerticalYElFondo() {
        val b = RenderizadorEscena.aBitmap(recta(), 600, 400, 2f)
        assertEquals("el fondo es el del tema", TemaGrafico.Claro.fondo, b.getPixel(2, 2))
        assertTrue("curva azul", b.contar(AZUL) > 300)
        assertTrue("puntos rojos", b.contar(ROJO) > 40)
        assertTrue("línea verde (discontinua)", b.contar(VERDE) > 60)
        assertTrue("texto, ejes y rejilla en gris/negro", b.contar(0xFF212121.toInt(), 40) > 150)
    }

    @Test
    fun noPintaFueraDeSuRecuadro() {
        // En la pantalla el lienzo es toda la ventana: el gráfico solo puede tocar su propio recuadro (regresión de la 3A: el fondo tapaba la pantalla)
        val b = Bitmap.createBitmap(400, 400, Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(b)
        c.drawColor(0xFFFF00FF.toInt())
        RenderizadorEscena.dibujar(c, recta(), 200f, 200f, 2f, TemaGrafico.Claro)
        assertEquals(0xFFFF00FF.toInt(), b.getPixel(300, 300))
        assertEquals(0xFFFF00FF.toInt(), b.getPixel(250, 50))
        assertEquals(0xFFFF00FF.toInt(), b.getPixel(50, 250))
        assertEquals(TemaGrafico.Claro.fondo, b.getPixel(2, 2))
    }

    @Test
    fun elTemaOscuroCambiaElFondoYLosTextos() {
        val b = RenderizadorEscena.aBitmap(recta(), 600, 400, 2f, TemaGrafico.Oscuro)
        assertEquals(TemaGrafico.Oscuro.fondo, b.getPixel(2, 2))
        // fase 29E: en oscuro la curva azul se aclara hasta verse (contraste 3:1 sobre el fondo)
        assertTrue(b.contar(TemaGrafico.Oscuro.serie(AZUL)) > 300)
        assertTrue("texto claro sobre fondo oscuro", b.contar(0xFFE6E1E5.toInt(), 30) > 100)
    }

    /**
     * Auditoría 2026-12-02, BUG-012: el diagrama de bifurcación (40 000 puntos) bloqueaba el hilo principal varios segundos por fotograma en
     * Android 7 («Skipped 2310 frames»), porque cada punto era un `drawCircle`. Una nube de puntos se dibuja en UNA llamada a `drawPoints`,
     * con el extremo redondo para que cada punto siga siendo un círculo.
     */
    @Test
    fun unaNubeDePuntosSeDibujaDeUnaVezYSiguenSiendoCirculos() {
        val n = 40_000
        val xs = DoubleArray(n) { it / (n - 1.0) }
        val ys = DoubleArray(n) { (it * 7919 % n) / (n - 1.0) }
        val escena = PlotScene(listOf(Puntos(xs, ys, ROJO, 0.8f)), EjeSpec("r"), EjeSpec("x"))
        var circulos = 0
        var llamadasPuntos = 0
        var puntos = 0
        var redondo = false
        val b = Bitmap.createBitmap(600, 400, Bitmap.Config.ARGB_8888)
        val lienzo = object : android.graphics.Canvas(b) {
            override fun drawCircle(cx: Float, cy: Float, radius: Float, paint: android.graphics.Paint) { circulos++; super.drawCircle(cx, cy, radius, paint) }
            override fun drawPoints(pts: FloatArray, offset: Int, count: Int, paint: android.graphics.Paint) {
                llamadasPuntos++; puntos += count / 2; redondo = paint.strokeCap == android.graphics.Paint.Cap.ROUND
                super.drawPoints(pts, offset, count, paint)
            }
        }
        RenderizadorEscena.dibujar(lienzo, escena, 600f, 400f, 2f, TemaGrafico.Claro)
        assertEquals("ni un drawCircle por punto", 0, circulos)
        assertEquals("una sola llamada para toda la nube", 1, llamadasPuntos)
        assertEquals(n, puntos)
        assertTrue("extremo redondo: cada punto es un círculo", redondo)
        assertTrue("los puntos se ven", b.contar(ROJO) > 1000)
    }

    @Test
    fun laMismaEscenaDaLaMismaImagenYUnaDensidadMayorLaAgranda() {
        val a = RenderizadorEscena.aBitmap(recta(), 600, 400, 2f)
        val b = RenderizadorEscena.aBitmap(recta(), 600, 400, 2f)
        assertTrue("determinista", a.sameAs(b))
        val grande = RenderizadorEscena.aBitmap(recta(), 1200, 800, 4f)
        assertTrue("el doble de resolución, el doble de trazo", grande.contar(AZUL) > 3 * a.contar(AZUL))
    }

    @Test
    fun unNaNCortaLaLineaYTodoNaNNoDibujaNiFalla() {
        val cortada = PlotScene(listOf(Polilinea(doubleArrayOf(0.0, 1.0, 2.0, 3.0, 4.0), doubleArrayOf(0.0, 1.0, Double.NaN, 1.0, 0.0), AZUL, 2f)))
        val conHueco = RenderizadorEscena.aBitmap(cortada, 600, 400, 2f)
        val continua = RenderizadorEscena.aBitmap(PlotScene(listOf(Polilinea(doubleArrayOf(0.0, 1.0, 2.0, 3.0, 4.0), doubleArrayOf(0.0, 1.0, 0.5, 1.0, 0.0), AZUL, 2f))), 600, 400, 2f)
        assertTrue("sin el punto central hay menos trazo", conHueco.contar(AZUL) < continua.contar(AZUL))
        val vacia = RenderizadorEscena.aBitmap(PlotScene(listOf(Polilinea(doubleArrayOf(Double.NaN, Double.NaN), doubleArrayOf(Double.NaN, Double.NaN), AZUL))), 600, 400, 2f)
        assertEquals(0, vacia.contar(AZUL))
        val sinNada = RenderizadorEscena.aBitmap(PlotScene(emptyList()), 600, 400, 2f)
        assertEquals(TemaGrafico.Claro.fondo, sinNada.getPixel(300, 200))
    }

    @Test
    fun valoresEnormesNoRompenElDibujo() {
        val e = PlotScene(listOf(Polilinea(doubleArrayOf(0.0, 1.0, 2.0), doubleArrayOf(1e300, -1e300, 5.0), AZUL, 2f), LineaHorizontal(1e308, VERDE)))
        RenderizadorEscena.aBitmap(e, 600, 400, 2f)
    }

    @Test
    fun unLienzoDemasiadoPequenoSeDejaEnBlancoSinFallar() {
        val b = RenderizadorEscena.aBitmap(recta(), 80, 60, 2f)
        assertEquals(0, b.contar(AZUL))
    }

    @Test
    fun elResiduoEnEscalaLogaritmicaDibujaUnaCurvaDescendente() {
        val traza = Traza(listOf("k", "x", "f(x)"), List(8) { k -> doubleArrayOf(k.toDouble(), 2.0, Math.pow(10.0, -2.0 * k)) })
        val escena = GraficosRaiz.residuo(traza)!!
        assertEquals(TipoEscala.LOGARITMICA, escena.ejeY.escala)
        val b = RenderizadorEscena.aBitmap(escena, 600, 400, 2f)
        assertTrue(b.contar(GraficosRaiz.COLOR_CURVA) > 200)
        assertTrue(b.contar(GraficosRaiz.COLOR_PUNTOS) > 60)
        // en escala logarítmica una caída geométrica es una RECTA: el primer y el último punto rojos quedan en esquinas opuestas
        val pixeles = IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }
        var izqArriba = false
        var derAbajo = false
        for (y in 0 until b.height) for (x in 0 until b.width) {
            if (cerca(pixeles[y * b.width + x], GraficosRaiz.COLOR_PUNTOS, 24)) {
                if (x < b.width / 3 && y < b.height / 3) izqArriba = true
                if (x > 2 * b.width / 3 && y > 2 * b.height / 3) derAbajo = true
            }
        }
        assertTrue("el residuo empieza arriba a la izquierda y acaba abajo a la derecha", izqArriba && derAbajo)
    }

    @Test
    fun laZonaDeDibujoCoincideConLaGeometriaDelDibujo() {
        // Los gestos pasan de píxeles a datos con zonaDeDibujo: una vertical en el centro de la vista debe caer en el centro de esa zona
        val vista = es.rafael.calcnumerica.core.plot.Vista(-4.0, 6.0, -1.0, 1.0)
        val escena = es.rafael.calcnumerica.core.plot.Graficos2D.escena(
            listOf(LineaVertical(1.0, VERDE, 2f, false), LineaHorizontal(0.0, ROJO, 2f, false)), vista,
        )
        val bitmap = RenderizadorEscena.aBitmap(escena, 600, 400, 2f)
        val zona = RenderizadorEscena.zonaDeDibujo(escena, 600f, 400f, 2f)!!
        // x = 1 está en la fracción 0,5 de [-4, 6]; y = 0 en la 0,5 de [-1, 1]
        val xEsperado = zona.left + 0.5f * zona.width()
        val yEsperado = zona.bottom - 0.5f * zona.height()
        fun hayColor(color: Int, x: Int, y: Int): Boolean = (-3..3).any { d -> cerca(bitmap.getPixel(x + d, y), color, 30) } || (-3..3).any { d -> cerca(bitmap.getPixel(x, y + d), color, 30) }
        assertTrue("la vertical x = 1 debe pasar por el centro de la zona (${xEsperado.toInt()})", hayColor(VERDE, xEsperado.toInt(), zona.top.toInt() + 30))
        assertTrue("la horizontal y = 0 debe pasar por el centro de la zona (${yEsperado.toInt()})", hayColor(ROJO, zona.left.toInt() + 30, yEsperado.toInt()))
        assertTrue("la zona cabe en el lienzo", zona.left > 0 && zona.top >= 0 && zona.right < 600 && zona.bottom < 400)
        assertEquals(null, RenderizadorEscena.zonaDeDibujo(escena, 100f, 80f, 2f))
    }

    @Test
    fun laVistaFijadaPorLosEjesNoSeEnsanchaConUnMargen() {
        val vista = es.rafael.calcnumerica.core.plot.Vista(0.0, 10.0, 0.0, 5.0)
        val escena = es.rafael.calcnumerica.core.plot.Graficos2D.escena(listOf(Polilinea(doubleArrayOf(0.0, 10.0), doubleArrayOf(0.0, 5.0), AZUL, 2f)), vista)
        val v = escena.vista()
        assertEquals(0.0, v.xMin, 0.0); assertEquals(10.0, v.xMax, 0.0)
        assertEquals(0.0, v.yMin, 0.0); assertEquals(5.0, v.yMax, 0.0)
    }
}
