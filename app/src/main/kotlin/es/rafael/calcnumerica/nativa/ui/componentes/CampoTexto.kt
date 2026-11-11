package es.rafael.calcnumerica.nativa.ui.componentes

import es.rafael.calcnumerica.nativa.ui.conIndices
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType

/**
 * Un campo de texto de un formulario de módulo: se DESHABILITA, con el [motivoNo] debajo, si el método no lo usa (SPEC §6), y señala el
 * [mensajeError] si es el culpable del error de entrada ([etiquetaError] es su etiqueta de prueba). Sin sugerencias ni mayúsculas automáticas.
 */
@Composable
fun CampoTexto(
    etiqueta: String,
    valor: String,
    etiquetaTest: String,
    modifier: Modifier = Modifier,
    habilitado: Boolean = true,
    motivoNo: String? = null,
    mensajeError: String? = null,
    etiquetaError: String = "error_entrada",
    ayuda: String? = null,
    /** Líneas visibles: con más de 1 el campo es de varias líneas (Intro añade una línea). */
    lineas: Int = 1,
    alCambiar: (String) -> Unit,
) {
    val (campo, alEscribir) = rememberCampoSincrono(valor, alCambiar)
    Column(modifier) {
        OutlinedTextField(
            value = campo,
            onValueChange = alEscribir,
            label = { Text(etiqueta.conIndices(), maxLines = 1) },
            enabled = habilitado,
            isError = mensajeError != null,
            singleLine = lineas <= 1,
            minLines = lineas.coerceAtLeast(1),
            maxLines = if (lineas <= 1) 1 else lineas + 4,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false, keyboardType = KeyboardType.Text, imeAction = if (lineas <= 1) ImeAction.Next else ImeAction.Default),
            modifier = Modifier.fillMaxWidth().testTag(etiquetaTest),
        )
        when {
            mensajeError != null -> Text(mensajeError.conIndices(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag(etiquetaError))
            !habilitado && motivoNo != null -> Text(motivoNo.conIndices(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.testTag("${etiquetaTest}_motivo"))
            ayuda != null -> Text(ayuda.conIndices(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
