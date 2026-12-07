package es.rafael.calcnumerica.nativa.ui.proyectos

import es.rafael.calcnumerica.nativa.plataforma.DespachadorES
import es.rafael.calcnumerica.nativa.ui.componentes.BotonBorrarCampo
import es.rafael.calcnumerica.nativa.ui.componentes.CabeceraModulo
import android.content.ContentResolver
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import es.rafael.calcnumerica.nativa.ui.componentes.RejillaAcciones
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import es.rafael.calcnumerica.core.expr.ModoAngulo
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.datos.InfoCopia
import es.rafael.calcnumerica.nativa.datos.Proyecto
import es.rafael.calcnumerica.nativa.plataforma.ArchivoNoLegible
import es.rafael.calcnumerica.nativa.plataforma.Documentos
import es.rafael.calcnumerica.nativa.plataforma.rememberAbrirDocumento
import es.rafael.calcnumerica.nativa.plataforma.rememberCrearDocumento
import es.rafael.calcnumerica.nativa.ui.viewModelConSesion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Proyectos (SPEC §3), con el selector de documentos del sistema para exportar e importar JSON. */
@Composable
fun ProyectosScreen(onVolver: () -> Unit, viewModel: ProyectosViewModel = viewModelConSesion { ProyectosViewModel(it) }) {
    val proyectos by viewModel.proyectos.collectAsState()
    val activo by viewModel.activo.collectAsState()
    val copias by viewModel.copias.collectAsState()
    val aviso by viewModel.aviso.collectAsState()
    val resolver: ContentResolver = LocalContext.current.contentResolver
    val ambito = rememberCoroutineScope()
    var exportando by remember { mutableStateOf<Pair<String, String>?>(null) } // (nombre, json) a escribir en el archivo que se elija
    var importado by remember { mutableStateOf<String?>(null) } // texto leído, a la espera de elegir qué hacer con él
    val crearDocumento = rememberCrearDocumento("application/json") { uri ->
        val pendiente = exportando
        exportando = null
        if (uri != null && pendiente != null) {
            ambito.launch {
                try {
                    withContext(DespachadorES) { Documentos.escribirTexto(resolver, uri, pendiente.second) }
                    viewModel.exportado(pendiente.first)
                } catch (e: ArchivoNoLegible) {
                    viewModel.avisarError(e.message ?: "no se pudo guardar")
                }
            }
        }
    }
    val abrirDocumento = rememberAbrirDocumento(arrayOf("application/json", "text/plain", "application/octet-stream", "*/*")) { uri ->
        if (uri != null) {
            ambito.launch {
                try {
                    val texto = withContext(DespachadorES) { Documentos.leerTexto(resolver, uri) }
                    // auditoría 2026-11-29 (BUG-004): solo se pregunta qué hacer con él si es un proyecto válido
                    if (viewModel.validarImportacion(texto)) importado = texto
                } catch (e: ArchivoNoLegible) {
                    viewModel.avisarError(e.message ?: "no se pudo leer")
                }
            }
        }
    }
    ProyectosContenido(
        proyectos = proyectos,
        activo = activo,
        copias = copias,
        aviso = aviso,
        hayArchivoPendiente = importado != null,
        onVolver = onVolver,
        onCrear = viewModel::crear,
        onAbrir = viewModel::abrir,
        onRenombrar = viewModel::renombrar,
        onDuplicar = viewModel::duplicar,
        onBorrar = viewModel::borrar,
        onExportar = { id ->
            viewModel.exportar(id) { nombre, json ->
                exportando = nombre to json
                crearDocumento("${nombre.replace(Regex("""[\\/:*?"<>|]"""), "_")}.json")
            }
        },
        onElegirArchivo = abrirDocumento,
        onImportarComoNuevo = {
            importado?.let { viewModel.importarComoNuevo(it, abrir = true) }
            importado = null
        },
        onFusionar = {
            importado?.let { viewModel.fusionar(it) }
            importado = null
        },
        onCancelarImportacion = { importado = null },
        onRestaurar = viewModel::restaurar,
        onAvisoMostrado = viewModel::avisoMostrado,
    )
}

private sealed interface DialogoProyecto {
    data object Nuevo : DialogoProyecto
    data class Renombrar(val proyecto: Proyecto) : DialogoProyecto
    data class Borrar(val proyecto: Proyecto) : DialogoProyecto
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProyectosContenido(
    proyectos: List<Proyecto>,
    activo: Proyecto,
    copias: List<InfoCopia>,
    aviso: Aviso?,
    hayArchivoPendiente: Boolean,
    onVolver: () -> Unit,
    onCrear: (String, (String?) -> Unit) -> Unit,
    onAbrir: (Long) -> Unit,
    onRenombrar: (Long, String, (String?) -> Unit) -> Unit,
    onDuplicar: (Long) -> Unit,
    onBorrar: (Long) -> Unit,
    onExportar: (Long) -> Unit,
    onElegirArchivo: () -> Unit,
    onImportarComoNuevo: () -> Unit,
    onFusionar: () -> Unit,
    onCancelarImportacion: () -> Unit,
    onRestaurar: (InfoCopia) -> Unit,
    onAvisoMostrado: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var dialogo by remember { mutableStateOf<DialogoProyecto?>(null) }
    Scaffold(
        modifier = modifier.testTag("pantalla_proyectos"),
        topBar = {
            CabeceraModulo(stringResource(R.string.proy_titulo), onVolver = onVolver)
        },
    ) { relleno ->
        Column(Modifier.fillMaxSize().padding(relleno).verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                // propuestas de A (A-030): crear e importar arriba, de 48 dp y con el texto entero
                Button(onClick = { dialogo = DialogoProyecto.Nuevo }, modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("boton_nuevo_proyecto")) { Text(stringResource(R.string.proy_nuevo), textAlign = TextAlign.Center) }
                OutlinedButton(onClick = onElegirArchivo, modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("boton_importar_json")) { Text(stringResource(R.string.proy_importar), textAlign = TextAlign.Center) }
            }
            aviso?.let { AvisoVista(it, onAvisoMostrado) }
            for (p in proyectos) TarjetaProyecto(p, p.id == activo.id, proyectos.size > 1, onAbrir, { dialogo = DialogoProyecto.Renombrar(p) }, onDuplicar, onExportar, { dialogo = DialogoProyecto.Borrar(p) })
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            Text(stringResource(R.string.copias_titulo), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.copias_texto), style = MaterialTheme.typography.bodySmall)
            if (copias.isEmpty()) Text(stringResource(R.string.copias_vacio), modifier = Modifier.testTag("sin_copias"))
            val formato = remember { SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.forLanguageTag("es-ES")) }
            copias.forEachIndexed { k, c ->
                Row(Modifier.fillMaxWidth().testTag("copia_$k"), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text(stringResource(R.string.copias_item, c.proyecto, formato.format(Date(c.instante))), modifier = Modifier.weight(1f), fontSize = 13.sp)
                    TextButton(onClick = { onRestaurar(c) }, modifier = Modifier.testTag("copia_restaurar_$k")) { Text(stringResource(R.string.copias_restaurar)) }
                }
            }
        }
    }
    when (val d = dialogo) {
        DialogoProyecto.Nuevo -> DialogoNombre(R.string.proy_nuevo_titulo, "", { nombre, fin -> onCrear(nombre, fin) }) { dialogo = null }
        is DialogoProyecto.Renombrar -> DialogoNombre(R.string.proy_renombrar_titulo, d.proyecto.nombre, { nombre, fin -> onRenombrar(d.proyecto.id, nombre, fin) }) { dialogo = null }
        is DialogoProyecto.Borrar -> AlertDialog(
            onDismissRequest = { dialogo = null },
            modifier = Modifier.testTag("dialogo_borrar_proyecto"),
            title = { Text(stringResource(R.string.proy_borrar_titulo, d.proyecto.nombre)) },
            text = { Text(stringResource(R.string.proy_borrar_texto)) },
            confirmButton = {
                TextButton(onClick = { onBorrar(d.proyecto.id); dialogo = null }, modifier = Modifier.testTag("boton_borrar_proyecto_confirmar")) { Text(stringResource(R.string.proy_borrar)) }
            },
            dismissButton = { TextButton(onClick = { dialogo = null }) { Text(stringResource(R.string.accion_cancelar)) } },
        )
        null -> Unit
    }
    if (hayArchivoPendiente) {
        AlertDialog(
            onDismissRequest = onCancelarImportacion,
            modifier = Modifier.testTag("dialogo_importar"),
            title = { Text(stringResource(R.string.proy_importar_titulo)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.proy_importar_texto))
                    Text(stringResource(R.string.proy_importar_fusionar_ayuda), style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = { TextButton(onClick = onImportarComoNuevo, modifier = Modifier.testTag("importar_nuevo")) { Text(stringResource(R.string.proy_importar_nuevo)) } },
            dismissButton = { TextButton(onClick = onFusionar, modifier = Modifier.testTag("importar_fusionar")) { Text(stringResource(R.string.proy_importar_fusionar)) } },
        )
    }
}

@Composable
private fun TarjetaProyecto(
    p: Proyecto,
    abierto: Boolean,
    puedeBorrar: Boolean,
    onAbrir: (Long) -> Unit,
    onRenombrar: () -> Unit,
    onDuplicar: (Long) -> Unit,
    onExportar: (Long) -> Unit,
    onBorrar: () -> Unit,
) {
    Card(
        Modifier.fillMaxWidth().testTag("proyecto_${p.id}"),
        colors = CardDefaults.cardColors(containerColor = if (abierto) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(
                if (abierto) "${p.nombre}  (${stringResource(R.string.proy_abierto)})" else p.nombre,
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.testTag("proyecto_nombre_${p.id}"),
            )
            Text(stringResource(if (p.modoAngulo == ModoAngulo.GRADOS) R.string.angulo_grados else R.string.angulo_radianes), style = MaterialTheme.typography.bodySmall)
            // propuestas de A (A-030): las acciones del proyecto en una rejilla de dos columnas de 48 dp; Borrar sigue desactivado si es el único
            val acciones = buildList<Triple<Int, String, () -> Unit>> {
                if (!abierto) add(Triple(R.string.proy_abrir, "proyecto_abrir_${p.id}") { onAbrir(p.id) })
                add(Triple(R.string.proy_renombrar, "proyecto_renombrar_${p.id}", onRenombrar))
                add(Triple(R.string.proy_duplicar, "proyecto_duplicar_${p.id}") { onDuplicar(p.id) })
                add(Triple(R.string.proy_exportar, "proyecto_exportar_${p.id}") { onExportar(p.id) })
                add(Triple(R.string.proy_borrar, "proyecto_borrar_${p.id}", onBorrar))
            }
            RejillaAcciones(acciones.size, Modifier.padding(top = 8.dp).testTag("proyecto_acciones_${p.id}")) { k, mod ->
                val (texto, etiqueta, accion) = acciones[k]
                OutlinedButton(onClick = accion, enabled = etiqueta != "proyecto_borrar_${p.id}" || puedeBorrar, modifier = mod.testTag(etiqueta)) {
                    Text(stringResource(texto), textAlign = TextAlign.Center)
                }
            }
        }
    }
}

@Composable
private fun AvisoVista(aviso: Aviso, onMostrado: () -> Unit) {
    val texto = when (aviso) {
        is Aviso.Error -> stringResource(R.string.aviso_error, aviso.mensaje)
        is Aviso.Hecho -> when (aviso.clave) {
            ClaveAviso.CREADO -> stringResource(R.string.aviso_creado, aviso.nombre)
            ClaveAviso.ABIERTO -> stringResource(R.string.aviso_abierto, aviso.nombre)
            ClaveAviso.RENOMBRADO -> stringResource(R.string.aviso_renombrado, aviso.nombre)
            ClaveAviso.DUPLICADO -> stringResource(R.string.aviso_duplicado, aviso.nombre)
            ClaveAviso.BORRADO -> stringResource(R.string.aviso_borrado, aviso.nombre)
            ClaveAviso.EXPORTADO -> stringResource(R.string.aviso_exportado, aviso.nombre)
            ClaveAviso.IMPORTADO -> stringResource(R.string.aviso_importado, aviso.nombre)
            ClaveAviso.FUSIONADO ->
                if (aviso.detalle.isEmpty()) stringResource(R.string.aviso_fusionado, aviso.nombre) else stringResource(R.string.aviso_fusionado_renombradas, aviso.nombre, aviso.detalle)
            ClaveAviso.RESTAURADO -> stringResource(R.string.aviso_restaurado, aviso.nombre)
            ClaveAviso.ULTIMO_NO_SE_BORRA -> stringResource(R.string.aviso_ultimo)
        }
    }
    val esError = aviso is Aviso.Error
    Card(
        Modifier.fillMaxWidth().testTag("aviso_proyectos"),
        colors = CardDefaults.cardColors(containerColor = if (esError) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.tertiaryContainer),
    ) {
        Row(Modifier.padding(start = 12.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text(texto, modifier = Modifier.weight(1f).testTag("aviso_texto"))
            TextButton(onClick = onMostrado, modifier = Modifier.testTag("aviso_cerrar")) { Text(stringResource(R.string.accion_cerrar)) }
        }
    }
}

/** Pide un nombre de proyecto; se queda abierto, con el motivo, hasta que el nombre sea válido. */
@Composable
private fun DialogoNombre(titulo: Int, inicial: String, onAceptar: (String, (String?) -> Unit) -> Unit, onCerrar: () -> Unit) {
    var nombre by remember { mutableStateOf(inicial) }
    var mensaje by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onCerrar,
        modifier = Modifier.testTag("dialogo_proyecto"),
        title = { Text(stringResource(titulo)) },
        text = {
            Column {
                OutlinedTextField(
                    value = nombre,
                    onValueChange = { nombre = it; mensaje = null },
                    label = { Text(stringResource(R.string.proy_nombre)) },
                    singleLine = true,
                    isError = mensaje != null,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, keyboardType = KeyboardType.Text, imeAction = ImeAction.Done),
                    trailingIcon = if (nombre.isNotEmpty()) { { BotonBorrarCampo("campo_proyecto_nombre_borrar") { nombre = ""; mensaje = null } } } else null,
                    modifier = Modifier.fillMaxWidth().testTag("campo_proyecto_nombre"),
                )
                mensaje?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp).testTag("texto_error_proyecto")) }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onAceptar(nombre) { error -> if (error == null) onCerrar() else mensaje = error } },
                modifier = Modifier.testTag("boton_proyecto_guardar"),
            ) { Text(stringResource(R.string.guardar_confirmar)) }
        },
        dismissButton = { TextButton(onClick = onCerrar) { Text(stringResource(R.string.accion_cancelar)) } },
    )
}
