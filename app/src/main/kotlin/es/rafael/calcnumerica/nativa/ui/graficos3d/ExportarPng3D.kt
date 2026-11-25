package es.rafael.calcnumerica.nativa.ui.graficos3d

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.core.graphics.createBitmap
import es.rafael.calcnumerica.core.interp.FormulaLegible
import es.rafael.calcnumerica.core.plot.Camara
import es.rafael.calcnumerica.core.plot.Curva3D
import es.rafael.calcnumerica.core.plot.Flechas3D
import es.rafael.calcnumerica.core.plot.Fotograma3D
import es.rafael.calcnumerica.core.plot.FotogramaCurva3D
import es.rafael.calcnumerica.core.plot.Malla3D
import es.rafael.calcnumerica.core.plot.PlotScene
import es.rafael.calcnumerica.core.plot.Superficie3D
import es.rafael.calcnumerica.core.plot.Superficies3D
import es.rafael.calcnumerica.nativa.ui.graficos.TemaGrafico
import java.io.ByteArrayOutputStream

/** Fase 27G: el fotograma de cualquier objeto 3D, su PNG (con el renderizador 3D) y su escena vectorial para el informe PDF. */
object ExportarPng3D {
    const val LADO = 1600

    fun fotogramas(valor: Any, cam: Camara): Pair<Fotograma3D?, FotogramaCurva3D?> = when (valor) {
        is Superficie3D -> valor.fotograma(cam) to null
        is Malla3D -> valor.fotograma(cam) to null
        is Curva3D -> null to valor.fotograma(cam)
        is Flechas3D -> null to valor.fotograma(cam)
        else -> null to null
    }

    private val formato = { v: Double -> FormulaLegible.corto(v).replace('.', ',').replace('-', '\u2212') }

    fun bytes(valor: Any, cam: Camara, lado: Int = LADO): ByteArray {
        val (sup, cur) = fotogramas(valor, cam)
        val bitmap = createBitmap(lado, lado)
        try {
            RenderizadorTresD.dibujar(Canvas(bitmap), sup, cur, lado.toFloat(), lado.toFloat(), 2f, TemaGrafico.Claro, formato)
            val salida = ByteArrayOutputStream()
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, salida)) { "no se pudo codificar el PNG" }
            return salida.toByteArray()
        } finally {
            bitmap.recycle()
        }
    }

    fun escena(valor: Any, cam: Camara): PlotScene? {
        val (sup, cur) = fotogramas(valor, cam)
        if (sup == null && cur == null) return null
        return Superficies3D.comoEscena(sup, cur, formato)
    }
}
