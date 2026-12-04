package es.rafael.calcnumerica.nativa.ui.csv

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.csv.CsvEscritor
import es.rafael.calcnumerica.core.csv.CsvLector
import es.rafael.calcnumerica.core.csv.ImportadorCsv
import es.rafael.calcnumerica.core.csv.ModoImportacion
import es.rafael.calcnumerica.core.csv.OpcionesCsv
import es.rafael.calcnumerica.core.csv.ResultadoCsv
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.ui.conIndices
import es.rafael.calcnumerica.nativa.ui.theme.EstiloNumerico
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role

/** Las opciones con otro separador; si coincide con el decimal, el decimal pasa al otro carácter (no pueden ser el mismo). */
internal fun OpcionesCsv.conSeparador(s: Char) = copy(separador = s, decimal = if (decimal == s) (if (s == ',') '.' else ',') else decimal)

/** Las opciones con otro decimal; si coincide con el separador, el separador pasa a «;». */
internal fun OpcionesCsv.conDecimal(d: Char) = copy(decimal = d, separador = if (separador == d) ';' else separador)

@Composable
internal fun ElegirOpciones(opciones: OpcionesCsv, alCambiar: (OpcionesCsv) -> Unit, prefijo: String) {
    val separadores = listOf(';' to R.string.csv_sep_puntocoma, ',' to R.string.csv_sep_coma, '\t' to R.string.csv_sep_tab, '|' to R.string.csv_sep_barra)
    Text(stringResource(R.string.csv_separador), style = MaterialTheme.typography.labelMedium)
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for ((c, nombre) in separadores) {
            FilterChip(selected = opciones.separador == c, onClick = { alCambiar(opciones.conSeparador(c)) }, label = { Text(stringResource(nombre), fontSize = 12.sp) }, modifier = Modifier.testTag("${prefijo}_sep_${if (c == '\t') "tab" else c}"))
        }
    }
    Text(stringResource(R.string.csv_decimal), style = MaterialTheme.typography.labelMedium)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        FilterChip(selected = opciones.decimal == ',', onClick = { alCambiar(opciones.conDecimal(',')) }, label = { Text(stringResource(R.string.csv_dec_coma), fontSize = 12.sp) }, modifier = Modifier.testTag("${prefijo}_dec_coma"))
        FilterChip(selected = opciones.decimal == '.', onClick = { alCambiar(opciones.conDecimal('.')) }, label = { Text(stringResource(R.string.csv_dec_punto), fontSize = 12.sp) }, modifier = Modifier.testTag("${prefijo}_dec_punto"))
    }
    // auditoría 2026-11-29 (BUG-010): toda la fila (casilla y texto) cambia la opción, no solo el cuadro
    Row(
        Modifier.fillMaxWidth().toggleable(value = opciones.cabecera, role = Role.Checkbox) { alCambiar(opciones.copy(cabecera = it)) }.testTag("${prefijo}_cabecera"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = opciones.cabecera, onCheckedChange = null)
        Text(stringResource(R.string.csv_cabecera), fontSize = 14.sp)
    }
}

/**
 * Importar un CSV (SPEC §15): separador, decimal y cabecera configurables (con lo detectado de entrada), vista previa en
 * directo y error con su fila y columna. Se guarda en una variable como TABLA o como FUNCIÓN TABULADA (dos columnas, interpolación lineal
 * por tramos, dominio explícito).
 */
@Composable
fun DialogoImportarCsv(
    texto: String,
    sugerencia: String,
    onGuardar: (nombre: String, valor: Valor, alTerminar: (ErrorNumerico?) -> Unit) -> Unit,
    onCerrar: () -> Unit,
) {
    var opciones by remember { mutableStateOf(CsvLector.detectar(texto)) }
    var comoFuncion by remember { mutableStateOf(false) }
    var columnaX by remember { mutableIntStateOf(1) }
    var columnaY by remember { mutableIntStateOf(2) }
    var nombre by remember { mutableStateOf(sugerencia) }
    var mensaje by remember { mutableStateOf<String?>(null) }
    val tabla = remember(texto, opciones) { CsvLector.leer(texto, opciones) }
    val resultado = remember(texto, opciones, comoFuncion, columnaX, columnaY) {
        ImportadorCsv.importar(texto, opciones, if (comoFuncion) ModoImportacion.FuncionTabulada(columnaX, columnaY) else ModoImportacion.Tabla)
    }
    AlertDialog(
        onDismissRequest = onCerrar,
        modifier = Modifier.testTag("dialogo_importar_csv"),
        title = { Text(stringResource(R.string.csv_importar_titulo)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ElegirOpciones(opciones, { opciones = it; mensaje = null }, "csv")
                when (tabla) {
                    is ResultadoCsv.Fallo -> Text(tabla.error.mensaje.replaceFirstChar { it.uppercase() }, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("csv_error"))
                    is ResultadoCsv.Ok -> {
                        val t = tabla.valor
                        Text(stringResource(R.string.csv_vista_previa, t.numFilas, t.columnas.size), style = MaterialTheme.typography.labelMedium, modifier = Modifier.testTag("csv_resumen"))
                        val filas = listOf(t.columnas) + (0 until minOf(5, t.numFilas)).map { i -> List(t.columnas.size) { j -> CsvEscritor.numero(t[i, j], opciones.decimal) } }
                        Column(Modifier.horizontalScroll(rememberScrollState()).testTag("csv_vista_previa")) {
                            for (f in filas) Text(f.joinToString("   "), style = EstiloNumerico.copy(fontSize = 11.sp), maxLines = 1)
                        }
                    }
                }
                Text(stringResource(R.string.csv_como), style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = !comoFuncion, onClick = { comoFuncion = false; mensaje = null }, label = { Text(stringResource(R.string.csv_como_tabla), fontSize = 12.sp) }, modifier = Modifier.testTag("csv_como_tabla"))
                    FilterChip(selected = comoFuncion, onClick = { comoFuncion = true; mensaje = null }, label = { Text(stringResource(R.string.csv_como_funcion), fontSize = 12.sp) }, modifier = Modifier.testTag("csv_como_funcion"))
                }
                if (comoFuncion) {
                    Text(stringResource(R.string.csv_funcion_ayuda), style = MaterialTheme.typography.bodySmall)
                    val nombres = (tabla as? ResultadoCsv.Ok)?.valor?.columnas.orEmpty()
                    Text(stringResource(R.string.csv_columna_x), style = MaterialTheme.typography.labelMedium)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        nombres.forEachIndexed { k, n -> FilterChip(selected = columnaX == k + 1, onClick = { columnaX = k + 1 }, label = { Text(n, fontSize = 12.sp, maxLines = 1) }, modifier = Modifier.testTag("csv_x_${k + 1}")) }
                    }
                    Text(stringResource(R.string.csv_columna_y), style = MaterialTheme.typography.labelMedium)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        nombres.forEachIndexed { k, n -> FilterChip(selected = columnaY == k + 1, onClick = { columnaY = k + 1 }, label = { Text(n, fontSize = 12.sp, maxLines = 1) }, modifier = Modifier.testTag("csv_y_${k + 1}")) }
                    }
                    if (resultado is ResultadoCsv.Fallo && tabla is ResultadoCsv.Ok) {
                        Text(resultado.error.mensaje.replaceFirstChar { it.uppercase() }, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("csv_error_funcion"))
                    }
                }
                OutlinedTextField(
                    value = nombre,
                    onValueChange = { nombre = it; mensaje = null },
                    label = { Text(stringResource(R.string.csv_variable)) },
                    singleLine = true,
                    isError = mensaje != null,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false, keyboardType = KeyboardType.Text, imeAction = ImeAction.Done),
                    modifier = Modifier.fillMaxWidth().testTag("csv_nombre"),
                )
                mensaje?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("csv_error_nombre")) }
            }
        },
        confirmButton = {
            TextButton(
                enabled = resultado is ResultadoCsv.Ok,
                onClick = { (resultado as? ResultadoCsv.Ok)?.let { r -> onGuardar(nombre.trim(), r.valor) { error -> if (error == null) onCerrar() else mensaje = error.mensaje } } },
                modifier = Modifier.testTag("csv_guardar"),
            ) { Text(stringResource(R.string.guardar_confirmar)) }
        },
        dismissButton = { TextButton(onClick = onCerrar, modifier = Modifier.testTag("csv_cancelar")) { Text(stringResource(R.string.accion_cancelar)) } },
    )
}

/** Exportar un valor tabular como CSV: separador, decimal, cabecera y BOM configurables (coma española por defecto). */
@Composable
fun DialogoExportarCsv(onExportar: (OpcionesCsv, Boolean) -> Unit, onCerrar: () -> Unit, que: String? = null) {
    var opciones by remember { mutableStateOf(OpcionesCsv(';', ',', true)) }
    var bom by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onCerrar,
        modifier = Modifier.testTag("dialogo_exportar_csv"),
        title = { Text((que?.let { stringResource(R.string.csv_exportar_de, it) } ?: stringResource(R.string.csv_exportar_titulo)).conIndices()) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ElegirOpciones(opciones, { opciones = it }, "csvx")
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp).fillMaxWidth().toggleable(value = bom, role = Role.Checkbox) { bom = it }.testTag("csvx_bom")) {
                    Checkbox(checked = bom, onCheckedChange = null)
                    Text(stringResource(R.string.csv_bom), fontSize = 14.sp)
                }
            }
        },
        confirmButton = { TextButton(onClick = { onExportar(opciones, bom); onCerrar() }, modifier = Modifier.testTag("csvx_exportar")) { Text(stringResource(R.string.guardar_confirmar)) } },
        dismissButton = { TextButton(onClick = onCerrar, modifier = Modifier.testTag("csvx_cancelar")) { Text(stringResource(R.string.accion_cancelar)) } },
    )
}
