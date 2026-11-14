package es.rafael.calcnumerica.nativa.ui.componentes

import es.rafael.calcnumerica.nativa.ui.conIndices
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.ui.teclado.CampoConTecladoApp
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType

/**
 * Un campo de texto de un formulario de módulo: se DESHABILITA, con el [motivoNo] debajo, si el método no lo usa (SPEC §6), y señala el
 * [mensajeError] si es el culpable del error de entrada ([etiquetaError] es su etiqueta de prueba). Sin sugerencias ni mayúsculas automáticas.
 * Deshabilitado no se dibuja como un campo vacío sino como una línea compacta con su nombre y el motivo (fase 16D): el formulario se lee mejor.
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
    /** Fase 18C: el campo admite derivadas (y′): el teclado de la app ofrece la tecla ′. */
    prima: Boolean = false,
    alCambiar: (String) -> Unit,
) {
    val (campo, alEscribir) = rememberCampoSincrono(valor, alCambiar)
    if (!habilitado && mensajeError == null) {
        CampoSinUso(etiqueta, etiquetaTest, motivoNo, modifier)
        return
    }
    Column(modifier) {
        // fase 18B: con el teclado de la app en los módulos, el campo se escribe con él
        CampoConTecladoApp(campo, alEscribir, variasLineas = lineas > 1, prima = prima) { registro ->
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
            modifier = Modifier.fillMaxWidth().testTag(etiquetaTest).then(registro),
        )
        }
        when {
            mensajeError != null -> Text(mensajeError.conIndices(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag(etiquetaError))
            !habilitado && motivoNo != null -> Text(motivoNo.conIndices(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.testTag("${etiquetaTest}_motivo"))
            ayuda != null -> Text(ayuda.conIndices(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/**
 * Un campo que el método elegido no usa (fase 16D): una línea discreta «nombre: no se usa» con el motivo debajo, en lugar de un cuadro de texto
 * apagado del mismo tamaño que los que sí se rellenan. Sigue siendo el nodo [etiquetaTest], deshabilitado para la accesibilidad.
 */
@Composable
private fun CampoSinUso(etiqueta: String, etiquetaTest: String, motivoNo: String?, modifier: Modifier) {
    Column(modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp)) {
        Text(
            stringResource(R.string.form_no_se_usa, etiqueta).conIndices(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag(etiquetaTest).semantics { disabled() },
        )
        if (motivoNo != null) {
            Text(motivoNo.conIndices(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline, modifier = Modifier.testTag("${etiquetaTest}_motivo"))
        }
    }
}
