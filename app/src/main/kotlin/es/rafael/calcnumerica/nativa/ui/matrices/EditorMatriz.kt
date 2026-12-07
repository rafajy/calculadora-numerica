package es.rafael.calcnumerica.nativa.ui.matrices

import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.ui.conCifras
import es.rafael.calcnumerica.nativa.ui.theme.EstiloNumerico

/** Ancho de una celda del editor y de la rejilla de resultados. */
private val ANCHO_CELDA = 64.dp

/** A-018 (propuestas de A): cada celda editable, de 48 dp de alto (antes 40): se pulsa sin fallar. */
private val ALTO_CELDA = 48.dp

/** Una celda editable: texto numérico o expresión; el borde se pone rojo si es la que no se pudo interpretar. */
@Composable
private fun CeldaMatriz(texto: String, ancho: androidx.compose.ui.unit.Dp, error: Boolean, tag: String, onCambio: (String) -> Unit) {
    val color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline
    val (campo, alEscribir) = es.rafael.calcnumerica.nativa.ui.componentes.rememberCampoSincrono(texto, onCambio)
    // fase 18B: con el teclado de la app en los módulos, cada celda se escribe con él
    es.rafael.calcnumerica.nativa.ui.teclado.CampoConTecladoApp(campo, alEscribir, variasLineas = false) { registro ->
    BasicTextField(
        value = campo,
        onValueChange = alEscribir,
        singleLine = true,
        textStyle = EstiloNumerico.copy(fontSize = 14.sp, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurface),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false, keyboardType = KeyboardType.Text),
        modifier = Modifier.width(ancho).height(ALTO_CELDA).border(BorderStroke(if (error) 2.dp else 1.dp, color), RoundedCornerShape(4.dp)).testTag(tag).then(registro),
        decorationBox = { campo -> Box(Modifier.padding(horizontal = 4.dp), contentAlignment = Alignment.Center) { campo() } },
    )
    }
}

/** Un contador de filas o columnas: «Filas [−] 3 [+]». */
@Composable
private fun Contador(etiqueta: String, valor: Int, minimo: Int, maximo: Int, prefijo: String, onCambio: (Int) -> Unit, modifier: Modifier = Modifier) {
    val menos = stringResource(R.string.mt_contador_menos, etiqueta)
    val mas = stringResource(R.string.mt_contador_mas, etiqueta)
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(etiqueta, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(end = 4.dp))
        TextButton(onClick = { onCambio(valor - 1) }, enabled = valor > minimo, modifier = Modifier.width(40.dp).testTag("${prefijo}_menos").semantics { contentDescription = menos }, contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
            Text(stringResource(R.string.mt_menos), fontSize = 18.sp)
        }
        Text(valor.toString(), style = EstiloNumerico.copy(fontSize = 15.sp), modifier = Modifier.testTag("${prefijo}_valor"))
        TextButton(onClick = { onCambio(valor + 1) }, enabled = valor < maximo, modifier = Modifier.width(40.dp).testTag("${prefijo}_mas").semantics { contentDescription = mas }, contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
            Text(stringResource(R.string.mt_mas), fontSize = 18.sp)
        }
    }
}

/**
 * El editor por celdas de una matriz (SPEC §9): tamaño con contadores, una rejilla de celdas (desplazable en horizontal si hay muchas columnas)
 * y las acciones Generar…, Cargar variable… y Guardar como variable. [prefijo] (`mt_a`, `mt_b`) da las etiquetas de prueba.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditorMatriz(
    titulo: String,
    prefijo: String,
    grilla: GrillaMatriz,
    celdaConError: Pair<Int, Int>?,
    variables: List<Pair<String, es.rafael.calcnumerica.core.common.Valor.Matriz>>,
    onCelda: (Int, Int, String) -> Unit,
    onTamano: (filas: Int, columnas: Int) -> Unit,
    onGenerar: () -> Unit,
    onCargar: (String) -> Unit,
    onGuardar: () -> Unit,
    modifier: Modifier = Modifier,
    /** Una sola columna (un vector b): no se ofrece el contador de columnas. */
    columnasFijas: Boolean = false,
    /** Fase 21B: importar una matriz de un archivo (CSV o Matrix Market) y exportar esta como CSV. */
    onImportar: (() -> Unit)? = null,
    onExportar: (() -> Unit)? = null,
) {
    Column(modifier.testTag("${prefijo}_editor"), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(titulo, style = MaterialTheme.typography.titleSmall)
        val fija = grilla.fija
        if (fija != null) {
            Text(
                if (grilla.variable != null) stringResource(R.string.mt_solo_lectura_variable, grilla.variable, fija.filas, fija.columnas)
                else stringResource(R.string.mt_solo_lectura, fija.filas, fija.columnas),
                style = MaterialTheme.typography.labelMedium, modifier = Modifier.testTag("${prefijo}_solo_lectura"),
            )
            MatrizGrandeLectura(fija, "${prefijo}_lectura")
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Contador(stringResource(R.string.mt_filas), grilla.filas, 1, maxOf(GrillaMatriz.MAX_LADO, grilla.filas), "${prefijo}_filas", { onTamano(it, grilla.columnas) })
                if (!columnasFijas) Contador(stringResource(R.string.mt_columnas), grilla.columnas, 1, GrillaMatriz.MAX_LADO, "${prefijo}_columnas", { onTamano(grilla.filas, it) })
            }
            // cada columna es tan ancha como su texto más largo (entre 64 y 170 dp): un número generado de 17 cifras se ve entero
            val anchos = List(grilla.columnas) { j -> ((0 until grilla.filas).maxOf { grilla.celda(it, j).length } * 8.6f + 16f).dp.coerceIn(ANCHO_CELDA, 170.dp) }
            Column(Modifier.horizontalScroll(rememberScrollState()).testTag("${prefijo}_rejilla"), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                for (i in 0 until grilla.filas) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        for (j in 0 until grilla.columnas) {
                            CeldaMatriz(grilla.celda(i, j), anchos[j], celdaConError == i to j, "${prefijo}_celda_${i}_$j") { onCelda(i, j, it) }
                        }
                    }
                }
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(onClick = onGenerar, modifier = Modifier.heightIn(min = 48.dp).testTag("${prefijo}_generar"), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp)) {
                Text(stringResource(R.string.mt_generar), fontSize = 12.sp, maxLines = 1)
            }
            var abierto by remember { mutableStateOf(false) }
            Box {
                OutlinedButton(onClick = { abierto = true }, modifier = Modifier.heightIn(min = 48.dp).testTag("${prefijo}_cargar"), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp)) {
                    Text(stringResource(R.string.mt_cargar), fontSize = 12.sp, maxLines = 1)
                }
                DropdownMenu(expanded = abierto, onDismissRequest = { abierto = false }) {
                    if (variables.isEmpty()) {
                        DropdownMenuItem(text = { Text(stringResource(R.string.mt_sin_variables), fontSize = 12.sp) }, onClick = { abierto = false }, modifier = Modifier.testTag("${prefijo}_sin_variables"))
                    }
                    for ((nombre, m) in variables) {
                        DropdownMenuItem(text = { Text(stringResource(R.string.mt_variable_item, nombre, m.filas, m.columnas)) }, onClick = { abierto = false; onCargar(nombre) }, modifier = Modifier.testTag("${prefijo}_var_$nombre"))
                    }
                }
            }
            OutlinedButton(onClick = onGuardar, modifier = Modifier.heightIn(min = 48.dp).testTag("${prefijo}_guardar"), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp)) {
                Text(stringResource(R.string.mt_guardar_matriz), fontSize = 12.sp, maxLines = 1)
            }
            if (onImportar != null) {
                OutlinedButton(onClick = onImportar, modifier = Modifier.heightIn(min = 48.dp).testTag("${prefijo}_importar"), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp)) {
                    Text(stringResource(R.string.mt_importar), fontSize = 12.sp, maxLines = 1)
                }
            }
            if (onExportar != null) {
                OutlinedButton(onClick = onExportar, modifier = Modifier.heightIn(min = 48.dp).testTag("${prefijo}_exportar"), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp)) {
                    Text(stringResource(R.string.mt_exportar), fontSize = 12.sp, maxLines = 1)
                }
            }
        }
    }
}

/** Una matriz de solo lectura (un resultado): cifras significativas, desplazable en horizontal. */
@Composable
fun MatrizSoloLectura(m: es.rafael.calcnumerica.core.common.Valor.Matriz, prefijo: String, modifier: Modifier = Modifier) {
    Column(modifier.horizontalScroll(rememberScrollState()).testTag("${prefijo}_rejilla"), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        for (i in 0 until m.filas) {
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                for (j in 0 until m.columnas) {
                    // A-014: las cifras alineadas a la derecha en su columna (se comparan órdenes de magnitud)
                    Box(Modifier.width(ANCHO_CELDA + 12.dp).height(32.dp).border(BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), RoundedCornerShape(4.dp)).padding(horizontal = 6.dp), contentAlignment = Alignment.CenterEnd) {
                        Text(m[i, j].conCifras(6), style = EstiloNumerico.copy(fontSize = 12.sp), maxLines = 1, modifier = Modifier.testTag("${prefijo}_${i}_$j"))
                    }
                }
            }
        }
    }
}

/** Alto máximo de la vista de una matriz grande en modo lectura: se desplaza dentro (sin alargar la página). */
private val ALTO_LECTURA = 260.dp

/**
 * Una matriz grande (hasta 200×200) en modo lectura (fase 21B): una línea de texto monoespaciado por fila, en una lista perezosa con
 * desplazamiento vertical propio y horizontal común. Así 40 000 celdas no crean 40 000 elementos de interfaz.
 */
@Composable
fun MatrizGrandeLectura(m: es.rafael.calcnumerica.core.common.Valor.Matriz, prefijo: String, modifier: Modifier = Modifier) {
    val ancho = 12
    val horizontal = rememberScrollState()
    androidx.compose.foundation.lazy.LazyColumn(
        modifier.fillMaxWidth().heightIn(max = ALTO_LECTURA).border(BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), RoundedCornerShape(4.dp))
            .padding(4.dp).horizontalScroll(horizontal).testTag(prefijo),
    ) {
        items(m.filas) { i ->
            val linea = buildString { for (j in 0 until m.columnas) append(m[i, j].conCifras(6).padStart(ancho)) }
            Text(linea, style = EstiloNumerico.copy(fontSize = 12.sp, fontFamily = es.rafael.calcnumerica.nativa.plataforma.FamiliaMonoespaciada), maxLines = 1, softWrap = false, modifier = Modifier.testTag("${prefijo}_fila_$i"))
        }
    }
}
