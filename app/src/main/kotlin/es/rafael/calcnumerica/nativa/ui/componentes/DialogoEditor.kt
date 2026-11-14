package es.rafael.calcnumerica.nativa.ui.componentes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import es.rafael.calcnumerica.nativa.CalculadoraApp
import es.rafael.calcnumerica.nativa.ui.teclado.HostTecladoApp

/**
 * Un diálogo con campos de expresiones (crear o editar una variable o una función). Con el teclado de la app en los módulos (fase 18B) ocupa toda la
 * ventana para que el teclado de la calculadora quepa debajo del recuadro (un teclado dibujado detrás de un diálogo no se podría pulsar); con el
 * de Android es el `AlertDialog` de siempre. El recuadro lleva la etiqueta [etiquetaTest].
 */
@Composable
fun DialogoEditor(
    titulo: String,
    etiquetaTest: String,
    onCerrar: () -> Unit,
    botones: @Composable RowScope.() -> Unit,
    contenido: @Composable ColumnScope.() -> Unit,
) {
    val sesion = (LocalContext.current.applicationContext as CalculadoraApp).sesion
    val ajustes by sesion.ajustes.collectAsState()
    if (!ajustes.tecladoAppEnModulos) {
        AlertDialog(
            onDismissRequest = onCerrar,
            modifier = Modifier.testTag(etiquetaTest),
            title = { Text(titulo) },
            text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp), content = contenido) },
            confirmButton = { Row(content = botones) },
        )
        return
    }
    Dialog(onDismissRequest = onCerrar, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        HostTecladoApp(sesion, Modifier.fillMaxSize().imePadding()) {
            Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
                Surface(Modifier.widthIn(max = 560.dp).fillMaxWidth().testTag(etiquetaTest), shape = MaterialTheme.shapes.extraLarge, tonalElevation = 6.dp) {
                    Column(Modifier.verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(titulo, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(bottom = 8.dp))
                        contenido()
                        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.End, content = botones)
                    }
                }
            }
        }
    }
}
