package es.rafael.calcnumerica.nativa.ui

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Nivel
import es.rafael.calcnumerica.nativa.dominio.Niveles
import es.rafael.calcnumerica.nativa.dominio.nombreRes

/**
 * El nivel de uso del proyecto abierto (SPEC §2), para que cada pantalla ofrezca solo lo de su nivel. La raíz de la app lo da; sin nadie que lo dé
 * (las pruebas que muestran una pantalla suelta) es Avanzado: se ve todo.
 */
val LocalNivel = compositionLocalOf { Nivel.AVANZADO }

/** Los métodos de esta lista que se ofrecen con el nivel actual, en el mismo orden. El que ya esté elegido se sigue viendo en su botón. */
@Composable
fun List<MetodoId>.delNivel(): List<MetodoId> {
    val nivel = LocalNivel.current
    return remember(this, nivel) { Niveles.visibles(this, nivel) }
}

/** ¿Se ve, con el nivel actual, lo que pide el nivel [minimo]? */
@Composable
fun conNivel(minimo: Nivel): Boolean = LocalNivel.current >= minimo

/** Los tres niveles en botones segmentados (catálogo y Ajustes). Etiquetas de prueba `nivel_simple`, `nivel_intermedio`, `nivel_avanzado`. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SelectorNivel(nivel: Nivel, onNivel: (Nivel) -> Unit, modifier: Modifier = Modifier) {
    SingleChoiceSegmentedButtonRow(modifier.testTag("selector_nivel")) {
        for ((i, n) in Nivel.entries.withIndex()) {
            SegmentedButton(
                selected = n == nivel,
                onClick = { onNivel(n) },
                shape = SegmentedButtonDefaults.itemShape(i, Nivel.entries.size),
                icon = {},
                modifier = Modifier.testTag("nivel_${n.name.lowercase()}"),
            ) { Text(stringResource(n.nombreRes()), maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    }
}
