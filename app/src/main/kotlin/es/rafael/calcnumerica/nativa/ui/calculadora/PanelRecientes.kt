package es.rafael.calcnumerica.nativa.ui.calculadora

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.datos.PoliticaRecientes
import es.rafael.calcnumerica.nativa.datos.Reciente
import es.rafael.calcnumerica.nativa.ui.comoExpresion
import es.rafael.calcnumerica.nativa.ui.comoTexto
import es.rafael.calcnumerica.nativa.ui.theme.EstiloNumerico

/**
 * Panel de los 5 resultados recientes/fijados (SPEC §3), en un diálogo: cada uno se puede insertar en el editor
 * (con todos sus decimales), guardar en una variable, fijar (no sale al llegar resultados nuevos) o quitar. Se abre
 * desde el menú ⋮ y no ocupa sitio en la pantalla.
 */
@Composable
fun PanelRecientes(
    recientes: List<Reciente>,
    onInsertar: (Reciente) -> Unit,
    onGuardar: (Reciente) -> Unit,
    onFijar: (Long, Boolean) -> Unit,
    onQuitar: (Long) -> Unit,
    onCerrar: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onCerrar,
        modifier = Modifier.testTag("panel_recientes"),
        title = { Text(stringResource(R.string.recientes_titulo, PoliticaRecientes.CAPACIDAD)) },
        text = {
            if (recientes.isEmpty()) {
                Text(stringResource(R.string.recientes_vacio), modifier = Modifier.testTag("recientes_vacio"))
            } else {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    recientes.forEachIndexed { k, r ->
                        if (k > 0) HorizontalDivider()
                        Column(Modifier.fillMaxWidth().padding(vertical = 6.dp).testTag("reciente_${r.id}")) {
                            r.expresion?.let {
                                Text(it, style = EstiloNumerico.copy(fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant), maxLines = 1)
                            }
                            Text(r.valor.comoTexto(), style = EstiloNumerico.copy(fontSize = 16.sp), modifier = Modifier.testTag("reciente_valor_${r.id}"))
                            Row(horizontalArrangement = Arrangement.spacedBy(0.dp)) {
                                if (r.valor.comoExpresion() != null) {
                                    TextButton(onClick = { onInsertar(r) }, modifier = Modifier.testTag("reciente_insertar_${r.id}")) { Text(stringResource(R.string.accion_insertar), fontSize = 12.sp) }
                                }
                                TextButton(onClick = { onGuardar(r) }, modifier = Modifier.testTag("reciente_guardar_${r.id}")) { Text(stringResource(R.string.accion_guardar), fontSize = 12.sp) }
                                TextButton(onClick = { onFijar(r.id, !r.fijado) }, modifier = Modifier.testTag("reciente_fijar_${r.id}")) {
                                    Text(stringResource(if (r.fijado) R.string.accion_desfijar else R.string.accion_fijar), fontSize = 12.sp)
                                }
                                TextButton(onClick = { onQuitar(r.id) }, modifier = Modifier.testTag("reciente_quitar_${r.id}")) { Text(stringResource(R.string.accion_quitar), fontSize = 12.sp) }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onCerrar, modifier = Modifier.testTag("boton_cerrar_recientes")) { Text(stringResource(R.string.accion_cerrar)) } },
    )
}
