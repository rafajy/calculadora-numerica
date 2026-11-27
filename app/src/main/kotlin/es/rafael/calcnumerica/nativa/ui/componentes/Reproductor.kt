package es.rafael.calcnumerica.nativa.ui.componentes

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import es.rafael.calcnumerica.nativa.R
import kotlinx.coroutines.delay

/** Las velocidades del reproductor (multiplicadores de 60 ms por fotograma). */
private val VELOCIDADES = listOf(0.5, 1.0, 2.0, 4.0)

/**
 * El reproductor común de animaciones (fase 24G, T7; lo usan el calor físico, la EDP, los autómatas y los tejidos): ▶/pausa, un paso, la velocidad
 * (×0,5, ×1, ×2, ×4) y un deslizador con el fotograma [indice] de [fotogramas]. Al llegar al final se detiene; ▶ desde el final vuelve a empezar.
 * Las etiquetas de prueba llevan el prefijo [etiqueta] (`…_reproducir`, `…_paso`, `…_velocidad`, `…_deslizador`).
 */
@Composable
fun Reproductor(fotogramas: Int, indice: Int, onIndice: (Int) -> Unit, etiqueta: String, modifier: Modifier = Modifier, clave: Any? = null) {
    var reproduciendo by remember(clave) { mutableStateOf(false) }
    var velocidad by remember(clave) { mutableIntStateOf(1) }
    val actual by rememberUpdatedState(indice)
    val alCambiar by rememberUpdatedState(onIndice)
    val ultimo = (fotogramas - 1).coerceAtLeast(0)
    LaunchedEffect(reproduciendo, clave) {
        if (reproduciendo) {
            var k = if (actual >= ultimo) 0 else actual
            alCambiar(k)
            while (k < ultimo) {
                delay((60 / VELOCIDADES[velocidad]).toLong())
                k++
                alCambiar(k)
            }
            reproduciendo = false
        }
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(onClick = { reproduciendo = !reproduciendo }, modifier = Modifier.heightIn(min = 48.dp).testTag("${etiqueta}_reproducir")) {
                Text(stringResource(if (reproduciendo) R.string.rep_pausa else R.string.rep_reproducir), maxLines = 1)
            }
            TextButton(onClick = { reproduciendo = false; alCambiar((actual + 1).coerceAtMost(ultimo)) }, enabled = indice < ultimo, modifier = Modifier.heightIn(min = 48.dp).testTag("${etiqueta}_paso")) {
                Text(stringResource(R.string.rep_paso), maxLines = 1)
            }
            TextButton(onClick = { velocidad = (velocidad + 1) % VELOCIDADES.size }, modifier = Modifier.heightIn(min = 48.dp).testTag("${etiqueta}_velocidad")) {
                Text(stringResource(R.string.rep_velocidad, VELOCIDADES[velocidad].let { if (it == 0.5) "0,5" else it.toInt().toString() }), maxLines = 1)
            }
        }
        Slider(
            value = indice.toFloat(), onValueChange = { reproduciendo = false; alCambiar(it.toInt().coerceIn(0, ultimo)) },
            valueRange = 0f..ultimo.coerceAtLeast(1).toFloat(),
            modifier = Modifier.fillMaxWidth().testTag("${etiqueta}_deslizador").semantics { stateDescription = "$indice" },
        )
    }
}
