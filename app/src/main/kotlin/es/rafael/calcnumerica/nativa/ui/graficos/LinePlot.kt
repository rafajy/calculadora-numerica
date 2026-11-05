package es.rafael.calcnumerica.nativa.ui.graficos

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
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
import es.rafael.calcnumerica.core.plot.PlotScene

/** Un gráfico de líneas: dibuja la [escena] con [RenderizadorEscena] sobre el lienzo nativo (el mismo código que el PNG y el PDF). */
@Composable
fun LinePlot(escena: PlotScene, descripcion: String, modifier: Modifier = Modifier, alto: Dp = 220.dp, oscuro: Boolean = isSystemInDarkTheme()) {
    Canvas(modifier.fillMaxWidth().height(alto).semantics { contentDescription = descripcion }) {
        drawIntoCanvas { RenderizadorEscena.dibujar(it.nativeCanvas, escena, size.width, size.height, density, if (oscuro) TemaGrafico.Oscuro else TemaGrafico.Claro) }
    }
}
