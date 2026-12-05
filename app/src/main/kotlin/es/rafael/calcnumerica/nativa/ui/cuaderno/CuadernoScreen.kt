package es.rafael.calcnumerica.nativa.ui.cuaderno

import es.rafael.calcnumerica.nativa.ui.componentes.CabeceraModulo
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import es.rafael.calcnumerica.nativa.ui.componentes.RejillaAcciones
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.notebook.Cuaderno
import es.rafael.calcnumerica.core.notebook.EstadoCelda
import es.rafael.calcnumerica.core.notebook.TipoCelda
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.informes.InformeCuaderno
import es.rafael.calcnumerica.nativa.informes.TextosInforme
import es.rafael.calcnumerica.nativa.ui.componentes.BotonInformePdf
import es.rafael.calcnumerica.nativa.ui.componentes.fechaInforme
import es.rafael.calcnumerica.nativa.ui.graficos.LinePlot
import androidx.compose.ui.platform.LocalResources
import es.rafael.calcnumerica.nativa.ui.componentes.AccionGuardar
import es.rafael.calcnumerica.nativa.ui.componentes.CampoTexto
import es.rafael.calcnumerica.nativa.ui.componentes.DialogoGuardarVariable
import es.rafael.calcnumerica.nativa.ui.comoTextoResumido
import es.rafael.calcnumerica.nativa.ui.theme.EstiloNumerico
import es.rafael.calcnumerica.nativa.ui.viewModelConSesion

/** El cuaderno (SPEC §15): celdas de expresiones y notas con recálculo reactivo por dependencias. */
@Composable
fun CuadernoScreen(onVolver: () -> Unit, viewModel: CuadernoViewModel = viewModelConSesion { CuadernoViewModel(it) }) {
    val estado by viewModel.estado.collectAsState()
    CuadernoContenido(
        estado = estado,
        acciones = AccionesCuaderno(
            editar = viewModel::editar,
            cambiarBorrador = viewModel::cambiarBorrador,
            aplicar = viewModel::aplicar,
            descartar = viewModel::descartarEdicion,
            anadir = viewModel::anadir,
            eliminar = viewModel::eliminar,
            mover = viewModel::mover,
            cambiarTipo = viewModel::cambiarTipo,
            recalcularTodo = viewModel::recalcularTodo,
            cancelar = viewModel::cancelar,
        ),
        guardar = AccionGuardar(viewModel::nombreSugerido, viewModel::guardarComoVariable),
        onVolver = onVolver,
    )
}

/** Lo que la pantalla puede pedir al cuaderno. */
class AccionesCuaderno(
    val editar: (Long) -> Unit = {},
    val cambiarBorrador: (String) -> Unit = {},
    val aplicar: () -> Unit = {},
    val descartar: () -> Unit = {},
    val anadir: (TipoCelda, Long?) -> Unit = { _, _ -> },
    val eliminar: (Long) -> Unit = {},
    val mover: (Long, Int) -> Unit = { _, _ -> },
    val cambiarTipo: (Long) -> Unit = {},
    val recalcularTodo: () -> Unit = {},
    val cancelar: () -> Unit = {},
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CuadernoContenido(estado: EstadoCuaderno, acciones: AccionesCuaderno, guardar: AccionGuardar?, onVolver: () -> Unit, modifier: Modifier = Modifier) {
    var guardando by remember { mutableStateOf<Valor?>(null) }
    Scaffold(
        modifier = modifier.testTag("pantalla_cuaderno"),
        topBar = {
            CabeceraModulo(stringResource(R.string.cu_titulo), onVolver = { acciones.aplicar(); onVolver() })
        },
    ) { relleno ->
        LazyColumn(
            Modifier.fillMaxSize().padding(relleno).testTag("cu_lista"),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item { es.rafael.calcnumerica.nativa.ui.componentes.TareaDeModulo(es.rafael.calcnumerica.nativa.dominio.Modulo.CUADERNO) }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(R.string.cu_explicacion), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    val recalculadas = estado.recalculadas
                    Text(
                        if (recalculadas == null) stringResource(R.string.cu_cuenta, estado.celdas.size, Cuaderno.MAX_CELDAS)
                        else stringResource(R.string.cu_cuenta_recalculo, estado.celdas.size, Cuaderno.MAX_CELDAS, recalculadas),
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.testTag("cu_estado"),
                    )
                    if (estado.enCurso) {
                        LinearProgressIndicator(Modifier.fillMaxWidth().testTag("cu_progreso"))
                        OutlinedButton(onClick = acciones.cancelar, modifier = Modifier.fillMaxWidth().testTag("cu_cancelar")) { Text(stringResource(R.string.rz_cancelar)) }
                    }
                    estado.fallo?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("cu_fallo")) }
                }
            }
            itemsIndexed(estado.celdas, key = { _, c -> c.id }) { k, c ->
                Celda(k + 1, c, estado.editando == c.id, estado.borrador, acciones, onGuardar = if (guardar != null) { v -> guardando = v } else null)
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    estado.aviso?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("cu_aviso")) }
                    // propuestas de A (A-029): los cuatro «+» en dos columnas; «Recalcular todo» y «Exportar a PDF» aparte, debajo. Todos de 48 dp y con su texto
                    // entero
                    val tipos = listOf(
                        Triple(TipoCelda.EXPRESION, R.string.cu_anadir_expresion, "cu_anadir_expresion"), Triple(TipoCelda.NOTA, R.string.cu_anadir_nota, "cu_anadir_nota"),
                        Triple(TipoCelda.GRAFICA, R.string.cu_anadir_grafica, "cu_anadir_grafica"), Triple(TipoCelda.METODO, R.string.cu_anadir_metodo, "cu_anadir_metodo"),
                    )
                    Column(Modifier.testTag("cu_acciones"), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        RejillaAcciones(tipos.size) { k, mod ->
                            val (tipo, texto, etiqueta) = tipos[k]
                            if (k == 0) Button(onClick = { acciones.anadir(tipo, null) }, modifier = mod.testTag(etiqueta)) { Text(stringResource(texto), textAlign = TextAlign.Center) }
                            else OutlinedButton(onClick = { acciones.anadir(tipo, null) }, modifier = mod.testTag(etiqueta)) { Text(stringResource(texto), textAlign = TextAlign.Center) }
                        }
                        val recursos = LocalResources.current
                        RejillaAcciones(2) { k, mod ->
                            if (k == 0) OutlinedButton(onClick = acciones.recalcularTodo, enabled = !estado.enCurso, modifier = mod.testTag("cu_recalcular_todo")) { Text(stringResource(R.string.cu_recalcular_todo), textAlign = TextAlign.Center) }
                            else BotonInformePdf("cu_pdf", etiqueta = R.string.cu_exportar_pdf, modifier = mod) { InformeCuaderno.modelo(estado.celdas, TextosInforme.deRecursos(recursos), fechaInforme()) }
                        }
                    }
                }
            }
        }
    }
    val v = guardando
    if (v != null && guardar != null) {
        DialogoGuardarVariable(
            sugerencia = remember(v) { guardar.nombreSugerido() },
            onGuardar = { nombre, alTerminar -> guardar.onGuardar(nombre, v, alTerminar) },
            onCerrar = { guardando = null },
        )
    }
}

@Composable
private fun Celda(numero: Int, c: CeldaVista, editando: Boolean, borrador: String, acciones: AccionesCuaderno, onGuardar: ((Valor) -> Unit)?) {
    val nota = c.tipo == TipoCelda.NOTA
    Card(
        Modifier.fillMaxWidth().testTag("cu_celda_${c.id}"),
        colors = if (nota) CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant) else CardDefaults.cardColors(),
    ) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(when (c.tipo) { TipoCelda.NOTA -> R.string.cu_numero_nota; TipoCelda.GRAFICA -> R.string.cu_numero_grafica; TipoCelda.METODO -> R.string.cu_numero_metodo; else -> R.string.cu_numero }, numero),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                MenuCelda(c, acciones)
            }
            if (editando) {
                CampoTexto(
                    etiqueta = stringResource(if (nota) R.string.cu_editor_nota else R.string.cu_editor_expresion),
                    valor = borrador, etiquetaTest = "cu_editor", lineas = if (nota) 3 else 1,
                    ayuda = when (c.tipo) { TipoCelda.NOTA -> null; TipoCelda.GRAFICA -> stringResource(R.string.cu_ayuda_grafica); TipoCelda.METODO -> stringResource(R.string.cu_ayuda_metodo); else -> stringResource(R.string.cu_ayuda_editor) },
                    alCambiar = acciones.cambiarBorrador,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = acciones.aplicar, modifier = Modifier.testTag("cu_aplicar")) { Text(stringResource(R.string.cu_aplicar), maxLines = 1) }
                    TextButton(onClick = acciones.descartar, modifier = Modifier.testTag("cu_descartar")) { Text(stringResource(R.string.accion_cancelar), maxLines = 1) }
                }
            } else {
                Box(Modifier.fillMaxWidth().clickable { acciones.editar(c.id) }.testTag("cu_texto_${c.id}")) {
                    if (c.texto.isBlank()) {
                        Text(stringResource(R.string.cu_vacia), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        Text(c.texto, style = if (nota) MaterialTheme.typography.bodyMedium else EstiloNumerico.copy(fontSize = 16.sp))
                    }
                }
            }
            if (!nota) Resultado(c, onGuardar)
        }
    }
}

@Composable
private fun Resultado(c: CeldaVista, onGuardar: ((Valor) -> Unit)?) {
    when (val e = c.estado) {
        is EstadoCelda.Calculada -> Row(verticalAlignment = Alignment.CenterVertically) {
            val texto = e.valor.comoTextoResumido()
            val nombre = e.nombre
            Text(
                if (nombre != null) stringResource(R.string.cu_resultado_nombre, nombre, texto) else stringResource(R.string.cu_resultado, texto),
                style = EstiloNumerico.copy(fontSize = 15.sp),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f).testTag("cu_resultado_${c.id}"),
            )
            if (onGuardar != null) TextButton(onClick = { onGuardar(e.valor) }, modifier = Modifier.testTag("cu_guardar_${c.id}")) { Text(stringResource(R.string.cu_guardar), maxLines = 1, fontSize = 12.sp) }
        }
        is EstadoCelda.Grafica -> LinePlot(e.escena, stringResource(R.string.rz_grafica_descripcion, e.expresiones.joinToString("; ")), Modifier.testTag("cu_grafica_${c.id}"))
        is EstadoCelda.Metodo -> Row(verticalAlignment = Alignment.CenterVertically) {
            val recursos = LocalResources.current
            Text(InformeCuaderno.texto(e, TextosInforme.deRecursos(recursos)), style = EstiloNumerico.copy(fontSize = 15.sp), color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f).testTag("cu_resultado_${c.id}"))
            if (onGuardar != null) TextButton(onClick = { onGuardar(Valor.Escalar(e.valor)) }, modifier = Modifier.testTag("cu_guardar_${c.id}")) { Text(stringResource(R.string.cu_guardar), maxLines = 1, fontSize = 12.sp) }
        }
        is EstadoCelda.Funcion -> Text(stringResource(R.string.cu_funcion, e.firma), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.testTag("cu_resultado_${c.id}"))
        is EstadoCelda.Fallida -> Text(e.error.mensaje, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("cu_error_${c.id}"))
        EstadoCelda.Pendiente, null -> if (c.texto.isNotBlank()) Text(stringResource(R.string.cu_pendiente), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.testTag("cu_pendiente_${c.id}"))
        EstadoCelda.Vacia, EstadoCelda.Nota -> Unit
    }
}

@Composable
private fun MenuCelda(c: CeldaVista, acciones: AccionesCuaderno) {
    var abierto by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { abierto = true }, modifier = Modifier.testTag("cu_menu_${c.id}")) { Text(stringResource(R.string.cu_menu), fontSize = 16.sp) }
        DropdownMenu(expanded = abierto, onDismissRequest = { abierto = false }) {
            DropdownMenuItem(text = { Text(stringResource(R.string.cu_insertar_debajo)) }, onClick = { abierto = false; acciones.anadir(TipoCelda.EXPRESION, c.id) }, modifier = Modifier.testTag("cu_insertar_${c.id}"))
            DropdownMenuItem(text = { Text(stringResource(R.string.cu_subir)) }, onClick = { abierto = false; acciones.mover(c.id, -1) }, modifier = Modifier.testTag("cu_subir_${c.id}"))
            DropdownMenuItem(text = { Text(stringResource(R.string.cu_bajar)) }, onClick = { abierto = false; acciones.mover(c.id, 1) }, modifier = Modifier.testTag("cu_bajar_${c.id}"))
            DropdownMenuItem(
                text = { Text(stringResource(if (c.tipo == TipoCelda.NOTA) R.string.cu_a_expresion else R.string.cu_a_nota)) },
                onClick = { abierto = false; acciones.cambiarTipo(c.id) },
                modifier = Modifier.testTag("cu_tipo_${c.id}"),
            )
            DropdownMenuItem(text = { Text(stringResource(R.string.cu_eliminar)) }, onClick = { abierto = false; acciones.eliminar(c.id) }, modifier = Modifier.testTag("cu_eliminar_${c.id}"))
        }
    }
}
