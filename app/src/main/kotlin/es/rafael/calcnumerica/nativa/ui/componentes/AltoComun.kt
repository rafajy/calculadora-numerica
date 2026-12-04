package es.rafael.calcnumerica.nativa.ui.componentes

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import es.rafael.calcnumerica.nativa.ui.conIndices

/**
 * Corrección tras la 30F (pedida al probar el «Paso a paso» de Optimización): [contenido], un texto que cambia (el de cada paso), con el alto
 * del más largo de [textos] a este ancho y con este [estilo]. Así lo que va debajo (la gráfica del paso) no se mueve al pasar de un paso a otro:
 * los pasos cortos dejan líneas en blanco.
 */
@Composable
fun AltoDelMasLargo(textos: List<String>, estilo: TextStyle, modifier: Modifier = Modifier, contenido: @Composable () -> Unit) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val medidor = rememberTextMeasurer(cacheSize = 0)
        val ancho = constraints.maxWidth
        val alto = remember(textos, ancho, estilo) {
            if (ancho == Constraints.Infinity) 0 else textos.maxOfOrNull { medidor.measure(it.conIndices(), estilo, constraints = Constraints(maxWidth = ancho)).size.height } ?: 0
        }
        Box(Modifier.fillMaxWidth().heightIn(min = with(LocalDensity.current) { alto.toDp() })) { contenido() }
    }
}
