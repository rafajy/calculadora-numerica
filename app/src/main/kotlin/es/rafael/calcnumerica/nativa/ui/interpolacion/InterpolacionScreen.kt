package es.rafael.calcnumerica.nativa.ui.interpolacion

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Traza
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.plataforma.ArchivoNoLegible
import es.rafael.calcnumerica.nativa.plataforma.Documentos
import es.rafael.calcnumerica.nativa.plataforma.rememberAbrirDocumento
import es.rafael.calcnumerica.nativa.ui.componentes.AccionGuardar
import es.rafael.calcnumerica.nativa.ui.componentes.CampoTexto
import es.rafael.calcnumerica.nativa.ui.componentes.DialogoGuardarVariable
import es.rafael.calcnumerica.nativa.ui.componentes.ResultadoCard
import es.rafael.calcnumerica.nativa.ui.componentes.TablaTraza
import es.rafael.calcnumerica.nativa.ui.csv.DialogoImportarCsv
import es.rafael.calcnumerica.nativa.ui.graficos.LinePlot
import es.rafael.calcnumerica.nativa.ui.nombreRes
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
import es.rafael.calcnumerica.nativa.ui.theme.EstiloNumerico
import es.rafael.calcnumerica.nativa.ui.viewModelConSesion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Acciones propias del módulo además de «Guardar en variable». */
class AccionesInterp(
    /** Abre el selector de documentos para importar un CSV (la app lo guarda en una variable y lo toma como datos). */
    val onImportarCsv: () -> Unit,
    /** Nombre sugerido para «Guardar como función» (`p`, `s`…). */
    val nombreFuncion: (spline: Boolean) -> String,
    val onGuardarFuncion: (nombre: String, alTerminar: (ErrorNumerico?) -> Unit) -> Unit,
    val onCopiar: (String) -> Unit,
)

/** Módulo Interpolación (SPEC §12). */
@Composable
fun InterpolacionScreen(onVolver: () -> Unit, viewModel: InterpolacionViewModel = viewModelConSesion { InterpolacionViewModel(it) }) {
    val estado by viewModel.estado.collectAsState()
    val contexto = LocalContext.current
    val resolver = contexto.contentResolver
    val ambito = rememberCoroutineScope()
    var csvLeido by remember { mutableStateOf<String?>(null) }
    var errorArchivo by remember { mutableStateOf<String?>(null) }
    val abrirCsv = rememberAbrirDocumento(arrayOf("text/csv", "text/comma-separated-values", "text/plain", "application/vnd.ms-excel", "*/*")) { uri ->
        if (uri != null) {
            ambito.launch {
                try {
                    csvLeido = withContext(Dispatchers.IO) { Documentos.leerTexto(resolver, uri) }
                    errorArchivo = null
                } catch (e: ArchivoNoLegible) {
                    errorArchivo = e.message
                }
            }
        }
    }
    val etiquetaPortapapeles = stringResource(R.string.ip_portapapeles)
    InterpolacionContenido(
        estado = estado,
        onEntrada = viewModel::cambiar,
        onCalcular = viewModel::calcular,
        onCancelar = viewModel::cancelar,
        onEjemplo = viewModel::ejemplo,
        guardar = AccionGuardar({ viewModel.nombreSugerido("interp") }, viewModel::guardarComoVariable),
        acciones = AccionesInterp(
            onImportarCsv = abrirCsv,
            nombreFuncion = { viewModel.nombreSugerido(if (it) "s" else "p") },
            onGuardarFuncion = viewModel::guardarComoFuncion,
            onCopiar = { texto -> contexto.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText(etiquetaPortapapeles, texto)) },
        ),
        errorArchivo = errorArchivo,
        onVolver = onVolver,
    )
    csvLeido?.let { texto ->
        DialogoImportarCsv(texto = texto, sugerencia = viewModel.nombreSugerido("datos"), onGuardar = viewModel::guardarDatosImportados, onCerrar = { csvLeido = null })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InterpolacionContenido(
    estado: EstadoInterp,
    onEntrada: (EntradaInterp) -> Unit,
    onCalcular: () -> Unit,
    onCancelar: () -> Unit,
    onEjemplo: () -> Unit,
    guardar: AccionGuardar?,
    acciones: AccionesInterp?,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier,
    errorArchivo: String? = null,
) {
    val e = estado.entrada
    val error = estado.salida as? SalidaInterp.ErrorEntrada
    val hermite = e.metodo == MetodoId.INTERP_HERMITE
    @Composable
    fun campo(etiqueta: Int, valor: String, tag: String, culpable: CampoInterp, ayuda: Int? = null, lineas: Int = 1, alCambiar: (String) -> Unit) {
        CampoTexto(
            etiqueta = stringResource(etiqueta), valor = valor, etiquetaTest = tag,
            mensajeError = error?.takeIf { it.campo == culpable }?.let { textoDelError(it) }, etiquetaError = "ip_error_entrada",
            ayuda = ayuda?.let { stringResource(it) }, lineas = lineas, alCambiar = alCambiar,
        )
    }
    Scaffold(
        modifier = modifier.testTag("pantalla_interpolacion"),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.ip_titulo)) },
                navigationIcon = { TextButton(onClick = onVolver, modifier = Modifier.testTag("boton_volver")) { Text(stringResource(R.string.accion_volver)) } },
            )
        },
    ) { relleno ->
        Column(
            Modifier.fillMaxSize().padding(relleno).verticalScroll(rememberScrollState()).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SelectorMetodo(e.metodo) { onEntrada(e.copy(metodo = it)) }
            Text(stringResource(ayudaDe(e.metodo)), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("ip_ayuda"))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(selected = e.fuente == FuenteDatos.MANUAL, onClick = { onEntrada(e.copy(fuente = FuenteDatos.MANUAL)) }, label = { Text(stringResource(R.string.ip_fuente_manual), fontSize = 12.sp) }, modifier = Modifier.testTag("ip_fuente_manual"))
                FilterChip(selected = e.fuente == FuenteDatos.VARIABLE, onClick = { onEntrada(e.copy(fuente = FuenteDatos.VARIABLE)) }, label = { Text(stringResource(R.string.ip_fuente_variable), fontSize = 12.sp) }, modifier = Modifier.testTag("ip_fuente_variable"))
            }
            if (e.fuente == FuenteDatos.MANUAL) {
                campo(if (hermite) R.string.ip_puntos_hermite else R.string.ip_puntos, e.puntos, "ip_puntos", CampoInterp.PUNTOS, if (hermite) R.string.ip_puntos_hermite_ayuda else R.string.ip_puntos_ayuda, lineas = 5) { onEntrada(e.copy(puntos = it)) }
            } else {
                campo(R.string.ip_variable, e.variable, "ip_variable", CampoInterp.VARIABLE, if (hermite) R.string.ip_variable_hermite_ayuda else R.string.ip_variable_ayuda) { onEntrada(e.copy(variable = it)) }
            }
            if (acciones != null) {
                OutlinedButton(onClick = acciones.onImportarCsv, modifier = Modifier.fillMaxWidth().testTag("ip_importar_csv")) { Text(stringResource(R.string.ip_importar_csv), maxLines = 1) }
            }
            errorArchivo?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("ip_error_archivo")) }
            campo(R.string.ip_evaluar, e.evaluar, "ip_evaluar", CampoInterp.EVALUAR, if (e.metodo == MetodoId.INTERP_SPLINE) R.string.ip_evaluar_ayuda_spline else R.string.ip_evaluar_ayuda) { onEntrada(e.copy(evaluar = it)) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onCalcular, enabled = !estado.enCurso, modifier = Modifier.weight(1f).testTag("ip_calcular")) { Text(stringResource(R.string.ip_calcular), maxLines = 1) }
                OutlinedButton(onClick = onEjemplo, modifier = Modifier.testTag("ip_ejemplo")) { Text(stringResource(R.string.rz_ejemplo)) }
            }
            if (estado.enCurso) {
                LinearProgressIndicator(Modifier.fillMaxWidth().testTag("ip_progreso"))
                OutlinedButton(onClick = onCancelar, modifier = Modifier.fillMaxWidth().testTag("ip_cancelar")) { Text(stringResource(R.string.rz_cancelar)) }
            }
            (estado.salida as? SalidaInterp.Terminada)?.let { Resultados(it, guardar, acciones) }
        }
    }
}

private fun ayudaDe(m: MetodoId): Int = when (m) {
    MetodoId.INTERP_NEWTON -> R.string.ip_ayuda_newton
    MetodoId.INTERP_LAGRANGE -> R.string.ip_ayuda_lagrange
    MetodoId.INTERP_HERMITE -> R.string.ip_ayuda_hermite
    else -> R.string.ip_ayuda_spline
}

@Composable
private fun textoDelError(e: SalidaInterp.ErrorEntrada): String {
    val motivo = when (val m = e.motivo) {
        Motivo.Falta -> stringResource(R.string.rz_falta)
        Motivo.NoEsNumero -> stringResource(R.string.rz_no_numero)
        Motivo.NoEsEntero -> stringResource(R.string.rz_no_entero)
        is Motivo.Texto -> m.mensaje
    }
    return stringResource(R.string.rz_error_campo, stringResource(e.campo.nombre), motivo)
}

@Composable
private fun Resultados(s: SalidaInterp.Terminada, guardar: AccionGuardar?, acciones: AccionesInterp?) {
    ResultadoCard(s.resultado, s.duracionMs, sufijo = "_ip", guardar = guardar, resumirVectores = true)
    val p = s.presentacion ?: return
    var guardandoFuncion by remember { mutableStateOf(false) }
    var copiado by remember(s) { mutableStateOf(false) }
    Text(stringResource(if (p.esSpline) R.string.ip_formula_tramos else R.string.ip_formula), style = MaterialTheme.typography.titleSmall)
    Column(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).testTag("ip_formula")) {
        for (linea in p.formula) Text(linea, style = EstiloNumerico.copy(fontSize = 13.sp))
    }
    if (acciones != null) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { p.copia?.let { acciones.onCopiar(it); copiado = true } },
                enabled = p.copia != null,
                modifier = Modifier.weight(1f).testTag("ip_copiar"),
            ) { Text(stringResource(R.string.ip_copiar), maxLines = 2, fontSize = 13.sp) }
            Button(
                onClick = { guardandoFuncion = true },
                enabled = p.esSpline || p.expresion != null,
                modifier = Modifier.weight(1f).testTag("ip_guardar_funcion"),
            ) { Text(stringResource(R.string.ip_guardar_funcion), maxLines = 2, fontSize = 13.sp) }
        }
        if (copiado) Text(stringResource(R.string.ip_copiado), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("ip_copiado"))
        if (p.copia == null) Text(stringResource(R.string.ip_sin_copia), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        when {
            p.esSpline -> Text(stringResource(R.string.ip_spline_como_funcion), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            p.expresion == null -> p.motivoSinExpresion?.let { Text(it.replaceFirstChar { c -> c.uppercase() }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.testTag("ip_sin_expresion")) }
        }
        if (guardandoFuncion) {
            DialogoGuardarVariable(sugerencia = remember { acciones.nombreFuncion(p.esSpline) }, onGuardar = acciones.onGuardarFuncion, onCerrar = { guardandoFuncion = false })
        }
    }
    p.tramos?.let { t ->
        Text(stringResource(R.string.ip_tabla_tramos), style = MaterialTheme.typography.titleSmall)
        TablaTraza(Traza(t.columnas, List(t.numFilas) { t.fila(it) }), primeraEntera = false, maxFilas = 60)
    }
    p.escena?.let {
        Text(stringResource(R.string.ip_grafica), style = MaterialTheme.typography.titleSmall)
        LinePlot(it, stringResource(R.string.rz_grafica_descripcion, stringResource(R.string.ip_grafica)), Modifier.testTag("ip_grafica"))
    }
}

@Composable
private fun SelectorMetodo(metodo: MetodoId, onElegir: (MetodoId) -> Unit) {
    var abierto by remember { mutableStateOf(false) }
    Column {
        Text(stringResource(R.string.ip_metodo), style = MaterialTheme.typography.labelMedium)
        OutlinedButton(onClick = { abierto = true }, modifier = Modifier.fillMaxWidth().testTag("ip_metodo")) { Text(stringResource(metodo.nombreRes()) + "  ▾", maxLines = 1) }
        DropdownMenu(expanded = abierto, onDismissRequest = { abierto = false }) {
            for (m in METODOS_INTERPOLACION) {
                DropdownMenuItem(text = { Text(stringResource(m.nombreRes())) }, onClick = { abierto = false; onElegir(m) }, modifier = Modifier.testTag("ip_metodo_${m.name.lowercase()}"))
            }
        }
    }
}

