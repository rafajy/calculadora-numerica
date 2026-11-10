package es.rafael.calcnumerica.nativa

import android.graphics.Bitmap
import android.graphics.Canvas
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.deriv.FuncionMultivariable
import es.rafael.calcnumerica.core.plot.Camara
import es.rafael.calcnumerica.core.plot.MallaSuperficie
import es.rafael.calcnumerica.nativa.ui.graficos.TemaGrafico
import es.rafael.calcnumerica.nativa.ui.graficos3d.RenderizadorTresD
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.cos
import kotlin.math.sin

/** PLAN 12B: «marco < 32 ms con malla de 60×60 en emulador»: proyectar, ordenar, sombrear y dibujar un fotograma en un Bitmap de 1000×1000. */
@RunWith(AndroidJUnit4::class)
class TresDRendimientoTest {
    @Test
    fun unFotogramaDe60Por60TardaMenosDe32Ms() {
        val s = (MallaSuperficie.muestrear(FuncionMultivariable { sin(it[0]) * cos(it[1]) }, -Math.PI, Math.PI, -Math.PI, Math.PI, 60) as Resultado.Exito).valor
        val bitmap = Bitmap.createBitmap(1000, 1000, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val formato = { v: Double -> v.toString() }
        fun fotograma(k: Int) {
            val f = s.fotograma(Camara(-0.6 + 0.05 * k, 0.45 + 0.01 * k))
            RenderizadorTresD.dibujar(canvas, f, null, 1000f, 1000f, 2.6f, TemaGrafico.Claro, formato)
        }
        repeat(10) { fotograma(it) } // calentamiento
        val tiempos = (0 until 30).map { k -> val t0 = System.nanoTime(); fotograma(k); (System.nanoTime() - t0) / 1e6 }.sorted()
        val mediana = tiempos[tiempos.size / 2]
        Log.i("TresDRendimiento", "mediana ${"%.1f".format(mediana)} ms; máximo ${"%.1f".format(tiempos.last())} ms")
        assertTrue("mediana $mediana ms", mediana < 32.0)
        // se ha pintado la superficie (píxeles de colores, no solo el fondo y la caja)
        val colores = HashSet<Int>()
        for (y in 0 until 1000 step 20) for (x in 0 until 1000 step 20) colores.add(bitmap.getPixel(x, y))
        assertTrue("${colores.size} colores", colores.size > 30)
    }
}
