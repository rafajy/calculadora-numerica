package es.rafael.calcnumerica.nativa.ui.componentes

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.ui.conIndices

/**
 * Una parte del resultado de un módulo (fase 16C): una tabla, una gráfica, una leyenda… en su propio recuadro, con su [titulo] arriba y plegable con
 * un toque (abierta al empezar). Así la salida se lee por partes, en vez de una sucesión de texto.
 */
@Composable
fun SeccionResultado(titulo: String, modifier: Modifier = Modifier, abiertaAlEmpezar: Boolean = true, contenido: @Composable ColumnScope.() -> Unit) {
    var abierta by rememberSaveable(titulo) { mutableStateOf(abiertaAlEmpezar) }
    val estado = stringResource(if (abierta) R.string.seccion_abierta else R.string.seccion_cerrada)
    OutlinedCard(modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable(role = Role.Button) { abierta = !abierta }
                .semantics { stateDescription = estado }
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .testTag("seccion_${titulo.take(24)}"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(titulo.conIndices(), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f).tituloDeCaja())
            Text(stringResource(if (abierta) R.string.ay_cerrar else R.string.ay_abrir), style = MaterialTheme.typography.titleMedium)
        }
        if (abierta) {
            Column(Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { contenido() }
        }
    }
}
