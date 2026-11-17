package es.rafael.calcnumerica.nativa.ui.matrices

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import es.rafael.calcnumerica.core.csv.ResultadoCsv
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.ui.conCifras
import es.rafael.calcnumerica.nativa.ui.csv.ElegirOpciones
import es.rafael.calcnumerica.nativa.ui.theme.EstiloNumerico
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** La línea «Formato…», «Tamaño…» y «Simetría…» de una vista previa; la usan este diálogo y Álgebra dispersa. */
@Composable
fun ResumenMatrizLeida(v: VistaPreviaMatriz, conEsquina: Boolean, prefijo: String) {
    Text(
        stringResource(if (v.formato == FormatoArchivoMatriz.MATRIX_MARKET) R.string.mi_formato_mtx else R.string.mi_formato_csv),
        style = MaterialTheme.typography.labelMedium, modifier = Modifier.testTag("${prefijo}_formato"),
    )
    Text(stringResource(R.string.mi_resumen, v.filas, v.columnas, v.nnz), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("${prefijo}_resumen"))
    Text(
        stringResource(
            when (v.simetria) {
                SimetriaVista.GENERAL -> R.string.mi_simetria_general
                SimetriaVista.SIMETRICA -> R.string.mi_simetria_simetrica
                SimetriaVista.ANTISIMETRICA -> R.string.mi_simetria_antisimetrica
            },
        ),
        style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("${prefijo}_simetria"),
    )
    if (conEsquina) {
        Text(stringResource(R.string.mi_esquina), style = MaterialTheme.typography.labelMedium)
        Column(Modifier.horizontalScroll(rememberScrollState()).testTag("${prefijo}_esquina")) {
            for (f in v.primeras) Text(f.joinToString("   ") { it.conCifras(6).padStart(11) }, style = EstiloNumerico.copy(fontSize = 11.sp), maxLines = 1)
        }
    }
}

/**
 * Importar una matriz de un archivo (fase 21B): CSV numérico (separador, decimal y cabecera configurables, con lo detectado de entrada) o
 * Matrix Market, que se reconoce solo. Se lee en segundo plano y se ve la vista previa (tamaño, no nulos, simetría y la esquina superior
 * izquierda) o el error con su fila o línea. Con [dispersa] se lee a CSR y no se pide nombre; si no, se pide el nombre de la variable.
 * [onAceptar] recibe la matriz y el nombre y llama a `alTerminar` con `null` si todo fue bien (el diálogo se cierra) o con el motivo.
 */
@Composable
fun DialogoImportarMatriz(
    texto: String,
    dispersa: Boolean,
    sugerencia: String,
    onAceptar: (MatrizLeida, nombre: String, alTerminar: (String?) -> Unit) -> Unit,
    onCerrar: () -> Unit,
) {
    val formato = remember(texto) { ImportarMatriz.formato(texto) }
    var opciones by remember { mutableStateOf(ImportarMatriz.opcionesDetectadas(texto)) }
    var nombre by remember { mutableStateOf(sugerencia) }
    var mensaje by remember { mutableStateOf<String?>(null) }
    val leida by produceState<ResultadoCsv<MatrizLeida>?>(null, texto, opciones, dispersa) {
        value = null
        value = withContext(Dispatchers.Default) { if (dispersa) ImportarMatriz.dispersa(texto, opciones) else ImportarMatriz.densa(texto, opciones) }
    }
    AlertDialog(
        onDismissRequest = onCerrar,
        modifier = Modifier.testTag("dialogo_importar_matriz"),
        title = { Text(stringResource(R.string.mi_titulo)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (formato == FormatoArchivoMatriz.CSV) ElegirOpciones(opciones, { opciones = it; mensaje = null }, "mi")
                when (val r = leida) {
                    null -> Text(stringResource(R.string.mi_leyendo), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("mi_leyendo"))
                    is ResultadoCsv.Fallo -> Text(r.error.mensaje.replaceFirstChar { it.uppercase() }, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("mi_error"))
                    is ResultadoCsv.Ok -> ResumenMatrizLeida(r.valor.vista, conEsquina = true, prefijo = "mi")
                }
                Text(stringResource(if (dispersa) R.string.mi_destino_dispersa else R.string.mi_destino_densa), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (!dispersa) {
                    OutlinedTextField(
                        value = nombre,
                        onValueChange = { nombre = it; mensaje = null },
                        label = { Text(stringResource(R.string.csv_variable)) },
                        singleLine = true,
                        isError = mensaje != null,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false, keyboardType = KeyboardType.Text, imeAction = ImeAction.Done),
                        modifier = Modifier.fillMaxWidth().testTag("mi_nombre"),
                    )
                }
                mensaje?.let { Text(it.replaceFirstChar { c -> c.uppercase() }, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("mi_error_aceptar")) }
            }
        },
        confirmButton = {
            val r = leida as? ResultadoCsv.Ok
            TextButton(
                enabled = r != null,
                onClick = { r?.let { onAceptar(it.valor, nombre.trim()) { error -> if (error == null) onCerrar() else mensaje = error } } },
                modifier = Modifier.testTag("mi_aceptar"),
            ) { Text(stringResource(if (dispersa) R.string.mi_usar else R.string.guardar_confirmar)) }
        },
        dismissButton = { TextButton(onClick = onCerrar, modifier = Modifier.testTag("mi_cancelar")) { Text(stringResource(R.string.accion_cancelar)) } },
    )
}
