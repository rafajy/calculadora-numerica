package es.rafael.calcnumerica.nativa.ui.componentes

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import es.rafael.calcnumerica.nativa.R

/**
 * Fase 30A (usabilidad, decisión 6): los [cuantos] datos del formulario que el método elegido no usa, plegados en una línea «Otros datos de otros
 * métodos (N) ▾». Al abrirla se ven como antes (desactivados, con su «no se usa» y su porqué). Sus valores se conservan por si se cambia de método.
 */
@Composable
fun OtrosDatos(cuantos: Int, contenido: @Composable ColumnScope.() -> Unit) {
    if (cuantos == 0) return
    var abierto by rememberSaveable { mutableStateOf(false) }
    val colores = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button) { abierto = !abierto }.testTag("otros_datos").padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(pluralStringResource(R.plurals.otros_datos, cuantos, cuantos), style = MaterialTheme.typography.labelLarge, color = colores.onSurfaceVariant, modifier = Modifier.weight(1f))
            Icon(if (abierto) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, contentDescription = null, tint = colores.onSurfaceVariant)
        }
        AnimatedVisibility(abierto) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.otros_datos_nota), style = MaterialTheme.typography.bodySmall, color = colores.onSurfaceVariant)
                contenido()
            }
        }
    }
}
