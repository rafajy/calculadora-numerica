package es.rafael.calcnumerica.nativa.ui.componentes

import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.ui.unit.sp
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.sesion.Apertura
import es.rafael.calcnumerica.nativa.sesion.DestinoApertura

/**
 * Fase 28G: el botón «Abrir en…» de un resultado: un menú con los módulos que pueden recibirlo. [apertura] `null` lo deshabilita y muestra
 * [motivoNo] (por ejemplo, un spline con demasiados tramos). [sufijo] distingue las etiquetas de prueba si hay varios en una pantalla.
 */
@Composable
fun BotonAbrirEn(apertura: Apertura?, destinos: List<DestinoApertura>, motivoNo: String? = null, sufijo: String = "", compacto: Boolean = false) {
    val navegacion = LocalNavegacion.current
    var abierto by remember { mutableStateOf(false) }
    Column {
        // fase 29A: [compacto], en la barra de acciones del resultado nuevo
        if (compacto) {
            // fase 30E: con su icono, como las demás acciones
            BotonAccion(stringResource(R.string.abrir_en) + " ▾", androidx.compose.material.icons.Icons.AutoMirrored.Outlined.OpenInNew, "abrir_en$sufijo", enabled = apertura != null) { abierto = true }
        } else {
            OutlinedButton(onClick = { abierto = true }, enabled = apertura != null, modifier = Modifier.fillMaxWidth().testTag("abrir_en$sufijo")) {
                Text(stringResource(R.string.abrir_en) + "  ▾", maxLines = 1)
            }
        }
        DropdownMenu(expanded = abierto, onDismissRequest = { abierto = false }) {
            for (d in destinos) {
                DropdownMenuItem(
                    text = { Text(stringResource(d.nombre)) },
                    onClick = {
                        abierto = false
                        apertura?.let { navegacion.abrirEn(d, it) }
                    },
                    modifier = Modifier.testTag("abrir_en_${d.name.lowercase()}$sufijo"),
                )
            }
        }
        if (apertura == null && motivoNo != null) Text(motivoNo, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.testTag("abrir_en_motivo$sufijo"))
    }
}
