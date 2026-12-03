package es.rafael.calcnumerica.nativa.ui.componentes

import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.unit.sp
import es.rafael.calcnumerica.core.csv.OpcionesCsv
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.plataforma.ArchivoNoLegible
import es.rafael.calcnumerica.nativa.plataforma.Documentos
import es.rafael.calcnumerica.nativa.plataforma.rememberCrearDocumento
import es.rafael.calcnumerica.nativa.ui.csv.DialogoExportarCsv
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * «Exportar CSV» de cualquier tabla (SPEC §15): pide separador, decimal (coma española por omisión), cabecera y BOM, abre el selector
 * de documentos del sistema y escribe lo que devuelve [generar] (o nada si devuelve `null`). Sin permisos de almacenamiento.
 */
@Composable
fun BotonExportarCsv(nombreArchivo: String, etiquetaTest: String = "boton_exportar_csv", generar: (OpcionesCsv, Boolean) -> String?) {
    val resolver = LocalContext.current.contentResolver
    val ambito = rememberCoroutineScope()
    var dialogo by remember { mutableStateOf(false) }
    var pendiente by remember { mutableStateOf<String?>(null) }
    var mensaje by remember { mutableStateOf<String?>(null) }
    val guardadoTexto = stringResource(R.string.csv_guardado)
    val crear = rememberCrearDocumento("text/csv") { uri ->
        val texto = pendiente
        pendiente = null
        if (uri != null && texto != null) {
            ambito.launch {
                mensaje = try {
                    withContext(Dispatchers.IO) { Documentos.escribirTexto(resolver, uri, texto) }
                    guardadoTexto
                } catch (e: ArchivoNoLegible) {
                    e.message
                }
            }
        }
    }
    Column {
        // fase 30E: con su icono, como las demás acciones
        BotonAccion(stringResource(R.string.csv_exportar_tabla), androidx.compose.material.icons.Icons.Outlined.TableChart, etiquetaTest) { mensaje = null; dialogo = true }
        mensaje?.let { Text(it, style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("${etiquetaTest}_mensaje")) }
    }
    if (dialogo) {
        DialogoExportarCsv(
            onExportar = { opciones, bom ->
                generar(opciones, bom)?.let {
                    pendiente = it
                    crear(nombreArchivo)
                }
            },
            onCerrar = { dialogo = false },
        )
    }
}

/** Un nombre de archivo razonable a partir de un título («raíz de referencia» → «raiz_de_referencia.csv»). */
fun nombreArchivoCsv(titulo: String): String = nombreArchivo(titulo, "csv", "tabla")

/** «Raíces de ecuaciones» → «raices_de_ecuaciones.[extension]» (sin acentos ni símbolos, como mucho 40 caracteres). */
fun nombreArchivo(titulo: String, extension: String, porOmision: String): String {
    val base = java.text.Normalizer.normalize(titulo, java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
        .lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').take(40)
    return (base.ifEmpty { porOmision }) + "." + extension
}
