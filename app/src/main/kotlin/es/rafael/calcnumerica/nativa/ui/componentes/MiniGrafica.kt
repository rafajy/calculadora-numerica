package es.rafael.calcnumerica.nativa.ui.componentes

import es.rafael.calcnumerica.nativa.ui.theme.formaContenido
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import es.rafael.calcnumerica.core.plot.PlotScene
import es.rafael.calcnumerica.nativa.ui.LocalAjustesApp
import es.rafael.calcnumerica.nativa.ui.graficos.LinePlot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Fase 30A (Raíces) y 30D (Integrales, Derivadas, Optimización), decisión 8: la minigráfica de f(x) bajo su campo, en vivo, si el ajuste
 * «Minigráfica de la función» está activado (apagado por omisión, pedido al probar la 30A). Se rehace 300 ms después de la última tecla (cuando
 * cambia alguna de las [claves]) y se dibuja en segundo plano: una función costosa no traba la escritura. Sin función válida ([preparar] da
 * `null`) no se ve. [titulo] dice qué marca en naranja; [etiqueta] es su etiqueta de prueba.
 */
@Composable
fun MiniGrafica(titulo: String, etiqueta: String, vararg claves: Any?, preparar: () -> (() -> PlotScene)?) {
    if (!LocalAjustesApp.current.minigrafica) return
    val prepararActual by rememberUpdatedState(preparar)
    val escena by produceState<PlotScene?>(null, *claves) {
        delay(300)
        val dibujo = prepararActual()
        value = if (dibujo == null) null else withContext(Dispatchers.Default) { runCatching { dibujo() }.getOrNull() }
    }
    val actual = escena ?: return
    Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, shape = formaContenido(12.dp), modifier = Modifier.fillMaxWidth().testTag(etiqueta)) {
        Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(titulo, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            LinePlot(actual, titulo, alto = 150.dp)
        }
    }
}
