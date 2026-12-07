package es.rafael.calcnumerica.nativa.plataforma

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.web.CopiaDatos
import es.rafael.calcnumerica.nativa.web.CopiaDatos.Enlace
import es.rafael.calcnumerica.nativa.web.Navegador
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.js.JsAny

/** Una copia elegida, a la espera de que se confirme que se carga (con el asa si es un archivo de datos). */
private class CopiaPorCargar(val resumen: CopiaDatos.Resumen, val asa: JsAny?)

/**
 * «Tus datos» en Ajustes (solo web): dónde se guardan en este navegador, el archivo de datos que se reescribe solo (Chrome, Edge, Opera) y
 * descargar o cargar una copia de todo (cualquier navegador). Cargar una copia pide confirmación: sustituye todo.
 */
@Composable
fun DatosDeLaPlataforma() {
    val alcance = rememberCoroutineScope()
    val enlace by CopiaDatos.enlace.collectAsState()
    var porCargar by remember { mutableStateOf<CopiaPorCargar?>(null) }
    var fallo by remember { mutableStateOf<String?>(null) }
    var vuelta by remember { mutableIntStateOf(0) }
    val noValida = stringResource(R.string.web_copia_no_valida, "%s")
    fun revisar(texto: String?, asa: JsAny?) {
        if (texto == null) return
        CopiaDatos.leerCopia(texto).onSuccess { porCargar = CopiaPorCargar(it, asa) }.onFailure { fallo = noValida.replace("%s", it.message.orEmpty()) }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.web_datos_titulo), style = MaterialTheme.typography.titleMedium)
        val donde = when (Navegador.Almacen.modo) {
            Navegador.Almacen.Modo.INDEXEDDB -> R.string.web_datos_indexeddb
            Navegador.Almacen.Modo.LOCALSTORAGE -> R.string.web_datos_localstorage
            Navegador.Almacen.Modo.MEMORIA -> R.string.web_datos_memoria
        }
        Nota(stringResource(donde), "web_datos_donde")
        if (CopiaDatos.puedeEnlazar && Navegador.Almacen.modo == Navegador.Almacen.Modo.INDEXEDDB) {
            Nota(stringResource(R.string.web_archivo_explicacion), "web_archivo_explicacion")
            when (val e = enlace) {
                Enlace.Ninguno -> {
                    Button(onClick = { alcance.launch { CopiaDatos.enlazarNuevo() } }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("web_archivo_vincular")) {
                        Text(stringResource(R.string.web_archivo_vincular))
                    }
                    OutlinedButton(
                        onClick = { alcance.launch { CopiaDatos.elegirArchivoDeDatos()?.let { (t, h) -> revisar(t, h) } } },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("web_archivo_abrir"),
                    ) { Text(stringResource(R.string.web_archivo_abrir)) }
                }
                is Enlace.Conectado -> {
                    Text(
                        if (e.ultimo != null) stringResource(R.string.web_archivo_conectado, e.nombre, e.ultimo) else stringResource(R.string.web_archivo_conectado_aun_no, e.nombre),
                        style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("web_archivo_estado"),
                    )
                    e.error?.let { Text(stringResource(R.string.web_archivo_fallo, e.nombre, it), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
                    OutlinedButton(onClick = { alcance.launch { CopiaDatos.desenlazar() } }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("web_archivo_desvincular")) {
                        Text(stringResource(R.string.web_archivo_desvincular))
                    }
                }
                is Enlace.SinPermiso -> {
                    Text(stringResource(R.string.web_archivo_sin_permiso, e.nombre), style = MaterialTheme.typography.bodyMedium)
                    Button(onClick = { alcance.launch { CopiaDatos.pedirPermiso() } }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("web_archivo_permitir")) {
                        Text(stringResource(R.string.web_archivo_permitir, e.nombre))
                    }
                    OutlinedButton(onClick = { alcance.launch { CopiaDatos.desenlazar() } }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.web_archivo_desvincular))
                    }
                }
            }
        } else {
            Nota(stringResource(R.string.web_copia_sin_archivo), "web_copia_sin_archivo")
        }
        OutlinedButton(onClick = { CopiaDatos.descargar(); vuelta++ }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("web_copia_descargar")) {
            Text(stringResource(R.string.web_copia_descargar))
        }
        OutlinedButton(onClick = { alcance.launch { revisar(CopiaDatos.elegirCopia(), null) } }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("web_copia_cargar")) {
            Text(stringResource(R.string.web_copia_cargar))
        }
        val ultima = remember(vuelta) { CopiaDatos.ultimaDescarga }
        Nota(if (ultima != null) stringResource(R.string.web_copia_ultima, ultima) else stringResource(R.string.web_copia_nunca), "web_copia_ultima")
    }
    porCargar?.let { c ->
        AlertDialog(
            onDismissRequest = { porCargar = null },
            title = { Text(stringResource(R.string.web_copia_confirmar_titulo)) },
            text = { Text(stringResource(R.string.web_copia_confirmar_texto, c.resumen.fecha, c.resumen.proyectos)) },
            confirmButton = {
                TextButton(onClick = {
                    porCargar = null
                    alcance.launch { if (c.asa != null) CopiaDatos.cargarArchivoDeDatos(c.resumen, c.asa) else CopiaDatos.cargarYReabrir(c.resumen) }
                }, modifier = Modifier.testTag("web_copia_confirmar")) { Text(stringResource(R.string.web_copia_confirmar_si)) }
            },
            dismissButton = { TextButton(onClick = { porCargar = null }) { Text(stringResource(R.string.accion_cancelar)) } },
        )
    }
    fallo?.let { f ->
        AlertDialog(onDismissRequest = { fallo = null }, text = { Text(f) }, confirmButton = { TextButton(onClick = { fallo = null }) { Text(stringResource(R.string.accion_cerrar)) } })
    }
}

@Composable
private fun Nota(texto: String, etiqueta: String) =
    Text(texto, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.testTag(etiqueta))

private class Aviso(val motivo: String, val texto: String, val boton: String, val accion: () -> Unit)

/**
 * El aviso de abajo (solo web, y solo cuando hace falta): el archivo de datos necesita permiso otra vez, o el navegador no pudo guardar los
 * últimos cambios. Se mira cada 2 s; «Ahora no» lo oculta hasta que cambie el motivo.
 */
@Composable
fun AvisoGuardado(modifier: Modifier = Modifier) {
    val alcance = rememberCoroutineScope()
    val enlace by CopiaDatos.enlace.collectAsState()
    var errorAlmacen by remember { mutableStateOf("") }
    var oculto by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        while (true) {
            errorAlmacen = Navegador.Almacen.error
            delay(2000)
        }
    }
    val aviso = when {
        errorAlmacen.isNotEmpty() -> Aviso("error:$errorAlmacen", stringResource(R.string.web_aviso_error, errorAlmacen), stringResource(R.string.web_aviso_descargar)) { CopiaDatos.descargar() }
        enlace is Enlace.SinPermiso -> (enlace as Enlace.SinPermiso).nombre.let { n ->
            Aviso("permiso:$n", stringResource(R.string.web_aviso_permiso, n), stringResource(R.string.web_aviso_permitir)) { alcance.launch { CopiaDatos.pedirPermiso() } }
        }
        else -> return
    }
    val motivo = aviso.motivo
    if (oculto == motivo) return
    Surface(color = MaterialTheme.colorScheme.inverseSurface, contentColor = MaterialTheme.colorScheme.inverseOnSurface, shape = MaterialTheme.shapes.medium, modifier = modifier.padding(12.dp).testTag("web_aviso_guardado")) {
        Column(Modifier.padding(12.dp)) {
            Text(aviso.texto, style = MaterialTheme.typography.bodyMedium)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { oculto = motivo }) { Text(stringResource(R.string.web_aviso_ahora_no), color = MaterialTheme.colorScheme.inversePrimary) }
                TextButton(onClick = { aviso.accion() }, modifier = Modifier.testTag("web_aviso_accion")) { Text(aviso.boton, color = MaterialTheme.colorScheme.inversePrimary) }
            }
        }
    }
}
