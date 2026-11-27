package es.rafael.calcnumerica.nativa.ui.componentes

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
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.sp
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.informes.EscritorPdf
import es.rafael.calcnumerica.nativa.informes.ModeloInforme
import es.rafael.calcnumerica.nativa.plataforma.ArchivoNoLegible
import es.rafael.calcnumerica.nativa.plataforma.Documentos
import es.rafael.calcnumerica.nativa.plataforma.rememberCrearDocumento
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * «Informe PDF» (SPEC §15): [generar] arma el informe en el momento de pulsar (con el resultado que se ve), el selector de documentos del
 * sistema pide dónde guardarlo y el PDF se escribe en segundo plano, página a página, sin permisos de almacenamiento ni de red.
 */
@Composable
fun BotonInformePdf(etiquetaTest: String, @androidx.annotation.StringRes etiqueta: Int = R.string.inf_boton, generar: () -> ModeloInforme) {
    val resolver = LocalContext.current.contentResolver
    val recursos = LocalResources.current
    val ambito = rememberCoroutineScope()
    var pendiente by remember { mutableStateOf<ModeloInforme?>(null) }
    var mensaje by remember { mutableStateOf<String?>(null) }
    var trabajando by remember { mutableStateOf(false) }
    val guardado = stringResource(R.string.inf_guardado)
    val generando = stringResource(R.string.inf_generando)
    val crear = rememberCrearDocumento("application/pdf") { uri ->
        val modelo = pendiente
        pendiente = null
        if (uri != null && modelo != null) {
            trabajando = true
            mensaje = generando
            ambito.launch {
                mensaje = try {
                    withContext(Dispatchers.IO) { Documentos.escribirCon(resolver, uri) { EscritorPdf.escribir(modelo, it) } }
                    guardado
                } catch (e: ArchivoNoLegible) {
                    e.message
                } catch (e: RuntimeException) {
                    recursos.getString(R.string.inf_error, e.message ?: e::class.java.simpleName)
                } finally {
                    trabajando = false
                }
            }
        }
    }
    Column {
        TextButton(
            onClick = {
                mensaje = null
                val modelo = generar()
                pendiente = modelo
                crear(nombreArchivo(modelo.titulo, "pdf", "informe"))
            },
            enabled = !trabajando,
            modifier = Modifier.heightIn(min = 48.dp).testTag(etiquetaTest),
        ) {
            Text(stringResource(etiqueta), maxLines = 1, fontSize = 13.sp)
        }
        mensaje?.let { Text(it, style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("${etiquetaTest}_mensaje")) }
    }
}

/** La fecha y hora del informe, como se escriben en España (11/11/2026 18:05). */
fun fechaInforme(): String = java.text.SimpleDateFormat("dd/MM/yyyy HH:mm", java.util.Locale.forLanguageTag("es-ES")).format(java.util.Date())

/** Los textos de `strings.xml` como función (para armar los datos del informe dentro de un composable). */
@Composable
fun textosRecursos(): (Int) -> String {
    val recursos = LocalResources.current
    return remember(recursos) { { id: Int -> recursos.getString(id) } }
}
