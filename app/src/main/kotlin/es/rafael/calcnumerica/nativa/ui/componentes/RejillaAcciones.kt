package es.rafael.calcnumerica.nativa.ui.componentes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Propuestas de A (lote 5: A-027, A-029, A-030, A-031): [cuantas] acciones o modos en una rejilla de [columnas] columnas del mismo ancho, cada
 * celda de al menos 48 dp de alto y del alto de la más alta de su fila (el texto entero, sin cortar). Una fila incompleta reparte su ancho entre
 * las que tiene: nada queda a media anchura sin otro al lado (rft.txt, regla 2). [celda] recibe el índice y el modificador que debe aplicar.
 */
@Composable
fun RejillaAcciones(
    cuantas: Int,
    modifier: Modifier = Modifier,
    columnas: Int = 2,
    hueco: Dp = 8.dp,
    celda: @Composable (indice: Int, modifier: Modifier) -> Unit,
) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(hueco)) {
        for (inicio in 0 until cuantas step columnas.coerceAtLeast(1)) {
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(hueco)) {
                for (k in inicio until minOf(inicio + columnas, cuantas)) celda(k, Modifier.weight(1f).fillMaxHeight().heightIn(min = 48.dp))
            }
        }
    }
}

/**
 * Propuestas de A (A-027): los modos de un módulo de gráficos ([cuantos] chips) en una [RejillaAcciones] etiquetada [etiqueta]: tres columnas desde
 * 400 dp de ancho y dos por debajo, para que cada nombre quepa entero.
 */
@Composable
fun RejillaModos(cuantos: Int, etiqueta: String, celda: @Composable (indice: Int, modifier: Modifier) -> Unit) {
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().testTag(etiqueta)) {
        RejillaAcciones(cuantos, columnas = if (maxWidth >= 400.dp) 3 else 2, hueco = 6.dp, celda = celda)
    }
}
