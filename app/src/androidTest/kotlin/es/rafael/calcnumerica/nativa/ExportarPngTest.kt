package es.rafael.calcnumerica.nativa

import android.graphics.BitmapFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import es.rafael.calcnumerica.core.plot.Graficos2D
import es.rafael.calcnumerica.core.plot.Polilinea
import es.rafael.calcnumerica.core.plot.Puntos
import es.rafael.calcnumerica.core.plot.Vista
import es.rafael.calcnumerica.nativa.ui.graficos.ExportarPng
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith

/** El PNG del gráfico (SPEC §8): es un PNG de verdad, del tamaño pedido, con el gráfico dentro y sobre fondo blanco. */
@RunWith(AndroidJUnit4::class)
class ExportarPngTest {
    private val AZUL = Graficos2D.color(0)
    private val ROJO = 0xFFC62828.toInt()

    private fun escena(): es.rafael.calcnumerica.core.plot.PlotScene {
        val xs = DoubleArray(200) { -5.0 + it * 10.0 / 199 }
        return Graficos2D.escena(
            listOf(Polilinea(xs, DoubleArray(200) { Math.sin(xs[it]) }, AZUL, 2f), Puntos(doubleArrayOf(0.0), doubleArrayOf(0.0), ROJO, 6f)),
            Vista(-5.0, 5.0, -1.5, 1.5),
        )
    }

    private fun cerca(a: Int, b: Int, t: Int = 24) =
        Math.abs(((a shr 16) and 255) - ((b shr 16) and 255)) <= t && Math.abs(((a shr 8) and 255) - ((b shr 8) and 255)) <= t && Math.abs((a and 255) - (b and 255)) <= t

    @Test
    fun esUnPngValidoDelTamanoPedidoConElGraficoDentro() {
        val bytes = ExportarPng.bytes(escena(), 1200, 800, 2f)
        // firma de un PNG: 89 50 4E 47 0D 0A 1A 0A
        assertEquals(listOf(0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A), bytes.take(8).map { it.toInt() and 255 })
        val b = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        assertNotNull(b)
        assertEquals(1200, b.width); assertEquals(800, b.height)
        assertEquals("fondo blanco (tema claro, para documentos)", 0xFFFFFFFF.toInt(), b.getPixel(3, 3))
        val pixeles = IntArray(b.width * b.height)
        b.getPixels(pixeles, 0, b.width, 0, 0, b.width, b.height)
        assertTrue("curva azul", pixeles.count { cerca(it, AZUL) } > 500)
        assertTrue("marcador rojo", pixeles.count { cerca(it, ROJO) } > 50)
        assertTrue("no está en blanco: más de 5 colores", pixeles.toHashSet().size > 5)
    }

    @Test
    fun elPngPorOmisionTiene1600Por1000YSiempreUsaElTemaClaro() {
        val bytes = ExportarPng.bytes(escena())
        val b = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        assertEquals(ExportarPng.ANCHO_PREDETERMINADO, b.width)
        assertEquals(ExportarPng.ALTO_PREDETERMINADO, b.height)
        assertEquals(0xFFFFFFFF.toInt(), b.getPixel(2, 2))
    }

    @Test
    fun unTamanoAbsurdoSeRechaza() {
        try {
            ExportarPng.bytes(escena(), 50, 50)
            fail("debía rechazar 50×50")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("tamaño"))
        }
    }
}
