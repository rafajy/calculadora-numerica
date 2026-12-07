package es.rafael.calcnumerica.nativa.ui.graficos

import es.rafael.calcnumerica.core.plataforma.toDouble
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.input.pointer.pointerInput
import es.rafael.calcnumerica.core.plot.PlotScene
import es.rafael.calcnumerica.core.plot.TipoEscala

/**
 * Un gráfico de líneas: dibuja la [escena] con [RenderizadorEscena] sobre el lienzo nativo (el mismo código que el PNG y el PDF). Con [onTocar], un
 * toque dentro de la zona de dibujo llega en coordenadas de datos (ejes lineales), con la misma geometría que el dibujo.
 */
@Composable
fun LinePlot(
    escena: PlotScene,
    descripcion: String,
    modifier: Modifier = Modifier,
    alto: Dp = 220.dp,
    oscuro: Boolean = temaOscuro(),
    onTocar: ((Double, Double) -> Unit)? = null,
) {
    // fase 29E: los colores de la paleta (el tema de la app); un [oscuro] distinto del de la app usa los fijos de siempre
    val delTema = temaGraficoActual()
    val tema = if (oscuro == temaOscuro()) delTema else if (oscuro) TemaGrafico.Oscuro else TemaGrafico.Claro
    val actual by rememberUpdatedState(escena)
    val tocar by rememberUpdatedState(onTocar)
    val conToque = if (onTocar == null) Modifier else Modifier.pointerInput(Unit) {
        detectTapGestures { p ->
            val e = actual
            val z = RenderizadorEscena.zonaDeDibujo(e, size.width.toFloat(), size.height.toFloat(), density) ?: return@detectTapGestures
            if (p.x !in z.left..z.right || p.y !in z.top..z.bottom || e.ejeX.escala != TipoEscala.LINEAL || e.ejeY.escala != TipoEscala.LINEAL) return@detectTapGestures
            val v = e.vista()
            val fx = ((p.x - z.left) / z.width()).toDouble()
            val fy = 1.0 - ((p.y - z.top) / z.height()).toDouble()
            tocar?.invoke(v.xMin + fx * (v.xMax - v.xMin), v.yMin + fy * (v.yMax - v.yMin))
        }
    }
    Canvas(modifier.fillMaxWidth().height(alto).then(conToque).semantics { contentDescription = descripcion }) {
        drawIntoCanvas { RenderizadorEscena.dibujar(it.nativeCanvas, escena, size.width, size.height, density, tema) }
    }
}
