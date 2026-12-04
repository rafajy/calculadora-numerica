package es.rafael.calcnumerica.nativa.ui.componentes

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ListAlt
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.dominio.CatalogoPersonal
import es.rafael.calcnumerica.nativa.dominio.DibujoPaso
import es.rafael.calcnumerica.nativa.dominio.Modulo
import es.rafael.calcnumerica.nativa.dominio.PantallaAyuda
import es.rafael.calcnumerica.nativa.dominio.QueHagoAqui
import es.rafael.calcnumerica.nativa.dominio.tarea
import es.rafael.calcnumerica.nativa.ui.conIndices

/** Fase 30G: la ruta de la pantalla que se está viendo (la da la navegación; `null` en una pantalla suelta). */
val LocalRutaActual = staticCompositionLocalOf<String?> { null }

/**
 * Fase 30G (usabilidad): «¿Qué hago aquí?» de la pantalla actual, en tres pasos numerados, cada uno con su dibujo sencillo ([QueHagoAqui]).
 * En un módulo, el primer paso dice su tarea. Etiquetas: `que_hago_dialogo`, `que_hago_paso_<k>`, `que_hago_ayuda` (la ayuda completa) y
 * `que_hago_cerrar`.
 */
@Composable
fun DialogoQueHagoAqui(onCerrar: () -> Unit, onAyuda: () -> Unit) {
    val ruta = LocalRutaActual.current
    val modulo = ruta?.let { CatalogoPersonal.moduloDeRuta(it) }?.takeIf { it != Modulo.CALCULADORA }
    val pantalla = QueHagoAqui.pantalla(ruta, modulo != null)
    val tarea = modulo?.let { stringResource(it.tarea).trimEnd('.') }.orEmpty()
    AlertDialog(
        onDismissRequest = onCerrar,
        modifier = Modifier.testTag("que_hago_dialogo"),
        title = { Text(modulo?.let { stringResource(R.string.qh_titulo_en, stringResource(it.nombre)) } ?: stringResource(R.string.qh_titulo)) },
        text = {
            Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                for ((k, paso) in QueHagoAqui.pasos(pantalla).withIndex()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth().testTag("que_hago_paso_$k")) {
                        DibujoDePaso(paso.dibujo, k + 1)
                        Text(
                            (if (pantalla == PantallaAyuda.MODULO && k == 0) stringResource(paso.texto, tarea) else stringResource(paso.texto)).conIndices(),
                            // A-033 (propuestas de A): cuerpo de 14 sp, el diálogo cabe sin desplazarse también al 130 %
                            style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onCerrar, modifier = Modifier.heightIn(min = 48.dp).testTag("que_hago_cerrar")) { Text(stringResource(R.string.glo_cerrar)) } },
        dismissButton = { TextButton(onClick = { onCerrar(); onAyuda() }, modifier = Modifier.heightIn(min = 48.dp).testTag("que_hago_ayuda")) { Text(stringResource(R.string.qh_ayuda_completa)) } },
    )
}

/** El dibujo de un paso: su icono en un círculo del color del tema, con el número del paso en una insignia. */
@Composable
private fun DibujoDePaso(d: DibujoPaso, numero: Int) {
    val colores = MaterialTheme.colorScheme
    Box(Modifier.size(56.dp)) {
        Box(Modifier.size(52.dp).background(colores.primaryContainer, CircleShape), contentAlignment = Alignment.Center) {
            Icon(iconoDe(d), contentDescription = null, tint = colores.onPrimaryContainer, modifier = Modifier.size(28.dp))
        }
        Box(Modifier.size(22.dp).offset(x = 34.dp).background(colores.primary, CircleShape), contentAlignment = Alignment.Center) {
            Text(numero.toString(), color = colores.onPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
    }
}

private fun iconoDe(d: DibujoPaso): ImageVector = when (d) {
    DibujoPaso.ESCRIBIR -> Icons.Outlined.Edit
    DibujoPaso.ELEGIR -> Icons.AutoMirrored.Outlined.ListAlt
    DibujoPaso.CALCULAR -> Icons.Outlined.PlayArrow
    DibujoPaso.LEER -> Icons.Outlined.Insights
    DibujoPaso.BUSCAR -> Icons.Outlined.Search
    DibujoPaso.TOCAR -> Icons.Outlined.TouchApp
    DibujoPaso.GUARDAR -> Icons.Outlined.Save
    DibujoPaso.AJUSTAR -> Icons.Outlined.Tune
    DibujoPaso.ESTRELLA -> Icons.Outlined.StarOutline
}
