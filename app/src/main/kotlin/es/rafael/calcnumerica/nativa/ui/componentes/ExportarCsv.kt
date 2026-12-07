package es.rafael.calcnumerica.nativa.ui.componentes

import es.rafael.calcnumerica.nativa.plataforma.DespachadorES
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import es.rafael.calcnumerica.nativa.ui.conIndices
import androidx.compose.material3.MaterialTheme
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

/** Una tabla que se puede exportar: [nombre], lo que se ve en el botón o en el menú (`null`: «Exportar CSV» a secas, bajo su tabla). */
class TablaCsv(val nombre: String?, val archivo: String, val etiquetaTest: String, val generar: (OpcionesCsv, Boolean) -> String?)

/**
 * «Exportar CSV» de cualquier tabla (SPEC §15): pide separador, decimal (coma española por omisión), cabecera y BOM, abre el selector
 * de documentos del sistema y escribe lo que devuelve [generar] (o nada si devuelve `null`). Sin permisos de almacenamiento. Con [que], el botón
 * dice qué exporta («Exportar CSV: cuadro de amortización»; corrección tras la 30E: con varios botones iguales no se sabía cuál era cuál).
 */
@Composable
fun BotonExportarCsv(nombreArchivo: String, etiquetaTest: String = "boton_exportar_csv", que: String? = null, generar: (OpcionesCsv, Boolean) -> String?) =
    ExportarCsv(listOf(TablaCsv(que, nombreArchivo, etiquetaTest, generar)), etiquetaTest)

/**
 * Exportar en CSV una de [tablas]: con una, un botón; con varias (corrección tras la 30E: Schrödinger 1D con 4 estados ponía 7 «Exportar CSV»
 * iguales), un solo «Exportar CSV ▾» ([etiquetaTest]) con un menú que nombra cada tabla (cada opción, con la etiqueta de su tabla).
 */
@Composable
fun ExportarCsv(tablas: List<TablaCsv>, etiquetaTest: String) {
    if (tablas.isEmpty()) return
    val resolver = LocalContext.current.contentResolver
    val ambito = rememberCoroutineScope()
    var elegida by remember { mutableStateOf<TablaCsv?>(null) }
    var menu by remember { mutableStateOf(false) }
    var pendiente by remember { mutableStateOf<String?>(null) }
    var mensaje by remember { mutableStateOf<String?>(null) }
    val guardadoTexto = stringResource(R.string.csv_guardado)
    val crear = rememberCrearDocumento("text/csv") { uri ->
        val texto = pendiente
        pendiente = null
        if (uri != null && texto != null) {
            ambito.launch {
                mensaje = try {
                    withContext(DespachadorES) { Documentos.escribirTexto(resolver, uri, texto) }
                    guardadoTexto
                } catch (e: ArchivoNoLegible) {
                    e.message
                }
            }
        }
    }
    val icono = androidx.compose.material.icons.Icons.Outlined.TableChart
    Column {
        if (tablas.size == 1) {
            val t = tablas[0]
            // fase 30E: con su icono, como las demás acciones
            val texto = t.nombre?.let { stringResource(R.string.csv_exportar_de, it) } ?: stringResource(R.string.csv_exportar_tabla)
            BotonAccion(texto, icono, t.etiquetaTest) { mensaje = null; elegida = t }
        } else {
            Box {
                BotonAccion(stringResource(R.string.csv_exportar_tabla) + " ▾", icono, etiquetaTest) { mensaje = null; menu = true }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, modifier = Modifier.testTag("${etiquetaTest}_menu")) {
                    for (t in tablas) {
                        DropdownMenuItem(
                            text = { Text((t.nombre ?: t.archivo).conIndices()) }, onClick = { menu = false; elegida = t },
                            modifier = Modifier.heightIn(min = 48.dp).testTag(t.etiquetaTest),
                        )
                    }
                }
            }
        }
        mensaje?.let { Text(it, style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("${etiquetaTest}_mensaje")) }
    }
    elegida?.let { t ->
        DialogoExportarCsv(
            onExportar = { opciones, bom ->
                t.generar(opciones, bom)?.let {
                    pendiente = it
                    crear(t.archivo)
                }
            },
            onCerrar = { elegida = null },
            que = t.nombre,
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

/** ¿Se puede exportar [this] como tabla CSV? (tablas, matrices, funciones tabuladas y vectores de más de un elemento). */
fun es.rafael.calcnumerica.core.common.Valor.esTabular(): Boolean = when (this) {
    is es.rafael.calcnumerica.core.common.Valor.Tabla, is es.rafael.calcnumerica.core.common.Valor.Matriz, is es.rafael.calcnumerica.core.common.Valor.FuncionTabulada -> true
    is es.rafael.calcnumerica.core.common.Valor.Vector -> tamano > 1
    else -> false
}
