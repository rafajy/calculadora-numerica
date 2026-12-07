package es.rafael.calcnumerica.nativa.ui.componentes

import es.rafael.calcnumerica.nativa.plataforma.DespachadorES
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import es.rafael.calcnumerica.core.plot.PlotScene
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.plataforma.ArchivoNoLegible
import es.rafael.calcnumerica.nativa.plataforma.Documentos
import es.rafael.calcnumerica.nativa.plataforma.rememberCrearDocumento
import es.rafael.calcnumerica.nativa.ui.graficos.ExportarPng
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Un botón que guarda una escena como PNG con el selector de documentos del sistema (fase 24G: el fotograma de una rejilla; lo puede usar
 * cualquier módulo). La escena se pide al pulsar ([escena]) y se dibuja fuera del hilo de la interfaz.
 */
@Composable
fun BotonExportarPng(escena: () -> PlotScene, nombreArchivo: String, etiqueta: String, modifier: Modifier = Modifier) =
    BotonExportarPngBytes({ ExportarPng.bytes(escena()) }, nombreArchivo, etiqueta, modifier)

/** Fase 27G: lo mismo con los bytes del PNG ya preparados por quien llama (se piden al pulsar y se calculan fuera del hilo de la interfaz). */
@Composable
fun BotonExportarPngBytes(bytes: () -> ByteArray, nombreArchivo: String, etiqueta: String, modifier: Modifier = Modifier) {
    val resolver = LocalContext.current.contentResolver
    val ambito = rememberCoroutineScope()
    val guardado = stringResource(R.string.gr_exportado)
    var pendiente by remember { mutableStateOf<ByteArray?>(null) }
    var mensaje by remember { mutableStateOf<String?>(null) }
    val crear = rememberCrearDocumento("image/png") { uri ->
        val bytes = pendiente
        pendiente = null
        if (uri != null && bytes != null) {
            ambito.launch {
                mensaje = try {
                    withContext(DespachadorES) { Documentos.escribirBytes(resolver, uri, bytes) }
                    guardado
                } catch (e: ArchivoNoLegible) {
                    e.message
                }
            }
        }
    }
    Column(modifier) {
        OutlinedButton(onClick = {
            mensaje = null
            ambito.launch {
                pendiente = withContext(Dispatchers.Default) { bytes() }
                crear(nombreArchivo)
            }
        }, modifier = Modifier.testTag(etiqueta)) { Text(stringResource(R.string.rep_exportar_png), maxLines = 1) }
        mensaje?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
    }
}
