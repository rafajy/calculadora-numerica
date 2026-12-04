package es.rafael.calcnumerica.nativa.ui.componentes

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.nativa.R

/**
 * «Guardar en variable» (SPEC §3): pide un nombre y guarda el valor a PRECISIÓN COMPLETA aunque se muestre redondeado.
 * [onGuardar] recibe el nombre y devuelve, por [alTerminar], el error (con su mensaje en español) o `null` si se
 * guardó; con error el diálogo se queda abierto para corregir el nombre.
 */
@Composable
fun DialogoGuardarVariable(
    sugerencia: String,
    onGuardar: (nombre: String, alTerminar: (ErrorNumerico?) -> Unit) -> Unit,
    onCerrar: () -> Unit,
) {
    var nombre by remember { mutableStateOf(sugerencia) }
    var mensaje by remember { mutableStateOf<String?>(null) }
    val guardar = {
        onGuardar(nombre.trim()) { error ->
            if (error == null) onCerrar() else mensaje = error.mensaje
        }
    }
    AlertDialog(
        onDismissRequest = onCerrar,
        modifier = Modifier.testTag("dialogo_guardar"),
        title = { Text(stringResource(R.string.guardar_titulo)) },
        text = {
            Column {
                OutlinedTextField(
                    value = nombre,
                    onValueChange = {
                        nombre = it
                        mensaje = null
                    },
                    label = { Text(stringResource(R.string.guardar_nombre)) },
                    singleLine = true,
                    isError = mensaje != null,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false, keyboardType = KeyboardType.Text, imeAction = ImeAction.Done),
                    trailingIcon = if (nombre.isNotEmpty()) { { BotonBorrarCampo("campo_nombre_variable_borrar") { nombre = ""; mensaje = null } } } else null,
                    modifier = Modifier.fillMaxWidth().testTag("campo_nombre_variable"),
                )
                mensaje?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp).testTag("texto_error_guardar"))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { guardar() }, modifier = Modifier.heightIn(min = 48.dp).testTag("boton_guardar_confirmar")) { Text(stringResource(R.string.guardar_confirmar)) }
        },
        dismissButton = {
            TextButton(onClick = onCerrar, modifier = Modifier.heightIn(min = 48.dp).testTag("boton_guardar_cancelar")) { Text(stringResource(R.string.accion_cancelar)) }
        },
    )
}
