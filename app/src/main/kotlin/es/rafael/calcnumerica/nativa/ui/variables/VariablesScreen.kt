package es.rafael.calcnumerica.nativa.ui.variables

import es.rafael.calcnumerica.nativa.plataforma.DespachadorES
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.heightIn
import es.rafael.calcnumerica.nativa.ui.componentes.BotonBorrarCampo
import es.rafael.calcnumerica.nativa.dominio.EstadosVacios
import es.rafael.calcnumerica.nativa.ui.componentes.DibujoVacio
import es.rafael.calcnumerica.nativa.ui.componentes.EstadoVacio
import es.rafael.calcnumerica.nativa.ui.componentes.CabeceraModulo
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import es.rafael.calcnumerica.nativa.dominio.Buscador
import es.rafael.calcnumerica.nativa.ui.componentes.CampoTexto
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.ui.teclado.CampoConTecladoApp
import es.rafael.calcnumerica.nativa.ui.componentes.DialogoEditor
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.TextRange
import es.rafael.calcnumerica.core.csv.CsvEscritor
import es.rafael.calcnumerica.nativa.plataforma.ArchivoNoLegible
import es.rafael.calcnumerica.nativa.plataforma.Documentos
import es.rafael.calcnumerica.nativa.plataforma.rememberAbrirDocumento
import es.rafael.calcnumerica.nativa.plataforma.rememberCrearDocumento
import es.rafael.calcnumerica.nativa.sesion.Definiciones
import es.rafael.calcnumerica.nativa.sesion.FuncionVista
import es.rafael.calcnumerica.nativa.sesion.VariableVista
import es.rafael.calcnumerica.nativa.ui.comoExpresion
import es.rafael.calcnumerica.nativa.ui.csv.DialogoExportarCsv
import es.rafael.calcnumerica.nativa.ui.csv.DialogoImportarCsv
import es.rafael.calcnumerica.nativa.ui.comoTexto
import es.rafael.calcnumerica.nativa.ui.funciones.DialogoFuncion
import es.rafael.calcnumerica.nativa.ui.funciones.FuncionesLista
import es.rafael.calcnumerica.nativa.ui.theme.EstiloNumerico
import es.rafael.calcnumerica.nativa.ui.viewModelConSesion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Variables y funciones (SPEC §3): ver, crear, editar, duplicar, eliminar e insertar en la calculadora. */
@Composable
fun VariablesFuncionesScreen(onVolver: () -> Unit, onInsertado: () -> Unit, onGrafica: () -> Unit = {}, pestanaInicial: Int = 0, viewModel: GestorViewModel = viewModelConSesion { GestorViewModel(it) }) {
    val definiciones by viewModel.definiciones.collectAsState()
    val resolver = LocalContext.current.contentResolver
    val ambito = rememberCoroutineScope()
    var csvLeido by remember { mutableStateOf<String?>(null) } // texto del CSV a importar
    var exportando by remember { mutableStateOf<VariableVista?>(null) } // variable cuyo CSV se va a escribir
    var csvAEscribir by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val crearCsv = rememberCrearDocumento("text/csv") { uri ->
        val texto = csvAEscribir
        csvAEscribir = null
        if (uri != null && texto != null) {
            ambito.launch {
                try {
                    withContext(DespachadorES) { Documentos.escribirTexto(resolver, uri, texto) }
                } catch (e: ArchivoNoLegible) {
                    error = e.message
                }
            }
        }
    }
    val abrirCsv = rememberAbrirDocumento(arrayOf("text/csv", "text/comma-separated-values", "text/plain", "application/vnd.ms-excel", "*/*")) { uri ->
        if (uri != null) {
            ambito.launch {
                try {
                    csvLeido = withContext(DespachadorES) { Documentos.leerTexto(resolver, uri) }
                } catch (e: ArchivoNoLegible) {
                    error = e.message
                }
            }
        }
    }
    VariablesFuncionesContenido(
        onImportarCsv = abrirCsv,
        onExportarCsv = { exportando = it },
        errorArchivo = error,
        definiciones = definiciones,
        onVolver = onVolver,
        onInsertar = { texto ->
            viewModel.insertar(texto)
            onInsertado()
        },
        onDefinir = viewModel::definir,
        onEliminar = viewModel::eliminar,
        onDuplicar = { viewModel.duplicar(it) },
        onGrafica = { f ->
            viewModel.pedirGrafica(f)
            onGrafica()
        },
        pestanaInicial = pestanaInicial,
    )
    csvLeido?.let { texto ->
        DialogoImportarCsv(
            texto = texto,
            sugerencia = viewModel.nombreSugerido("datos"),
            onGuardar = viewModel::guardarComoVariable,
            onCerrar = { csvLeido = null },
        )
    }
    exportando?.let { v ->
        DialogoExportarCsv(
            onExportar = { opciones, bom ->
                val csv = v.valor?.let { CsvEscritor.deValor(it, opciones, bom) }
                if (csv != null) {
                    csvAEscribir = csv
                    crearCsv("${v.nombre}.csv")
                }
            },
            onCerrar = { exportando = null },
        )
    }
}

/** Qué diálogo hay abierto (si hay alguno). */
private sealed interface Dialogo {
    data class Variable(val original: VariableVista?) : Dialogo
    data class Funcion(val original: FuncionVista?) : Dialogo
    data class Eliminar(val nombre: String) : Dialogo
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VariablesFuncionesContenido(
    definiciones: Definiciones,
    onVolver: () -> Unit,
    onInsertar: (String) -> Unit,
    onDefinir: (String, (ErrorNumerico?) -> Unit) -> Unit,
    onEliminar: (String, (ErrorNumerico?) -> Unit) -> Unit,
    onDuplicar: (String) -> Unit,
    modifier: Modifier = Modifier,
    onGrafica: (FuncionVista) -> Unit = {},
    onImportarCsv: () -> Unit = {},
    onExportarCsv: (VariableVista) -> Unit = {},
    errorArchivo: String? = null,
    /** 0 = variables, 1 = funciones (la barra lleva a una u otra). */
    pestanaInicial: Int = 0,
) {
    var pestana by remember { mutableIntStateOf(pestanaInicial) }
    var consultaFunciones by rememberSaveable { mutableStateOf("") }
    var dialogo by remember { mutableStateOf<Dialogo?>(null) }
    Scaffold(
        modifier = modifier.testTag("pantalla_variables"),
        topBar = {
            CabeceraModulo(stringResource(R.string.vf_titulo), onVolver = onVolver)
        },
    ) { relleno ->
        Column(Modifier.fillMaxSize().padding(relleno)) {
            PrimaryTabRow(selectedTabIndex = pestana) {
                Tab(selected = pestana == 0, onClick = { pestana = 0 }, text = { Text(stringResource(R.string.vf_variables, definiciones.variables.size)) }, modifier = Modifier.testTag("pestana_variables"))
                Tab(selected = pestana == 1, onClick = { pestana = 1 }, text = { Text(stringResource(R.string.vf_funciones, definiciones.funciones.size)) }, modifier = Modifier.testTag("pestana_funciones"))
            }
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (pestana == 0) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        // A-019 (propuestas de A): crear es la acción principal; las dos, de 48 dp, con su icono y el texto entero (a 130 % parte en dos líneas)
                        Button(onClick = { dialogo = Dialogo.Variable(null) }, modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("boton_nueva_variable")) {
                            Icon(androidx.compose.material.icons.Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.vf_nueva_variable))
                        }
                        OutlinedButton(onClick = onImportarCsv, modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("boton_importar_csv")) {
                            Icon(androidx.compose.material.icons.Icons.Outlined.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.csv_importar))
                        }
                    }
                    errorArchivo?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("error_archivo")) }
                    // fase 30B: vacía, con su dibujo y un ejemplo que se crea con un toque
                    if (definiciones.variables.isEmpty()) {
                        EstadoVacio(
                            DibujoVacio.VARIABLES, stringResource(R.string.vacio_variables_titulo), stringResource(R.string.vacio_variables_texto), "sin_variables",
                            boton = stringResource(R.string.vacio_variables_boton), onBoton = { onDefinir(EstadosVacios.VARIABLE_EJEMPLO) {} },
                        )
                    }
                    for (v in definiciones.variables) {
                        TarjetaVariable(
                            v,
                            onInsertar = { onInsertar(v.nombre) },
                            onEditar = { dialogo = Dialogo.Variable(v) },
                            onDuplicar = { onDuplicar(v.nombre) },
                            onEliminar = { dialogo = Dialogo.Eliminar(v.nombre) },
                            onCsv = if (v.valor != null && CsvEscritor.deValor(v.valor) != null) ({ onExportarCsv(v) }) else null,
                        )
                    }
                } else {
                    Button(onClick = { dialogo = Dialogo.Funcion(null) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("boton_nueva_funcion")) {
                        Icon(androidx.compose.material.icons.Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.vf_nueva_funcion))
                    }
                    if (definiciones.funciones.isEmpty()) {
                        EstadoVacio(
                            DibujoVacio.FUNCIONES, stringResource(R.string.vacio_funciones_titulo), stringResource(R.string.vacio_funciones_texto), "sin_funciones",
                            boton = stringResource(R.string.vacio_funciones_boton), onBoton = { onDefinir(EstadosVacios.FUNCION_EJEMPLO) {} },
                        )
                    }
                    // fase 20C: buscador en la lista de funciones
                    if (definiciones.funciones.isNotEmpty()) {
                        CampoTexto(etiqueta = stringResource(R.string.vf_buscar_funcion), valor = consultaFunciones, etiquetaTest = "funciones_buscar", modifier = Modifier.fillMaxWidth()) { consultaFunciones = it }
                    }
                    val funciones = Buscador.filtrarFunciones(definiciones.funciones, consultaFunciones)
                    if (definiciones.funciones.isNotEmpty() && funciones.isEmpty()) Text(stringResource(R.string.vf_sin_coincidencias), modifier = Modifier.testTag("funciones_sin_resultados"))
                    FuncionesLista(
                        funciones,
                        onInsertar = { onInsertar("$it(") },
                        onEditar = { dialogo = Dialogo.Funcion(it) },
                        onDuplicar = { onDuplicar(it.nombre) },
                        onEliminar = { dialogo = Dialogo.Eliminar(it.nombre) },
                        onGrafica = onGrafica,
                    )
                }
            }
        }
    }
    when (val d = dialogo) {
        is Dialogo.Variable -> DialogoVariable(d.original, onDefinir) { dialogo = null }
        is Dialogo.Funcion -> DialogoFuncion(d.original, onDefinir) { dialogo = null }
        is Dialogo.Eliminar -> DialogoEliminar(d.nombre, onEliminar) { dialogo = null }
        null -> Unit
    }
}

@Composable
private fun TarjetaVariable(v: VariableVista, onInsertar: () -> Unit, onEditar: () -> Unit, onDuplicar: () -> Unit, onEliminar: () -> Unit, onCsv: (() -> Unit)?) {
    val sinValor = stringResource(R.string.sesion_sin_valor)
    val valor = v.valor?.comoTexto() ?: sinValor
    val texto = if (v.fuente != null) stringResource(R.string.sesion_variable_viva, v.nombre, v.fuente, valor) else stringResource(R.string.sesion_variable, v.nombre, valor)
    Card(Modifier.fillMaxWidth().testTag("variable_${v.nombre}")) {
        Column(Modifier.padding(12.dp)) {
            Text(texto, style = EstiloNumerico.copy(fontSize = 14.sp), modifier = Modifier.testTag("variable_texto_${v.nombre}"))
            AccionesFila(
                nombre = v.nombre,
                prefijo = "variable",
                puedeEditar = v.fuente != null || v.valor?.comoExpresion() != null,
                onInsertar = onInsertar, onEditar = onEditar, onDuplicar = onDuplicar, onEliminar = onEliminar,
                extra = { onCsv?.let { TextButton(onClick = it, modifier = Modifier.testTag("variable_csv_${v.nombre}")) { Text(stringResource(R.string.csv_exportar), fontSize = 12.sp) } } },
            )
        }
    }
}

/** La fila Insertar · Editar · Duplicar · Eliminar de una variable o función (las funciones añaden «Gráfica», fase 5A). */
@Composable
internal fun AccionesFila(
    nombre: String,
    prefijo: String,
    puedeEditar: Boolean,
    onInsertar: () -> Unit,
    onEditar: () -> Unit,
    onDuplicar: () -> Unit,
    onEliminar: () -> Unit,
    extra: @Composable () -> Unit = {},
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(0.dp)) {
        TextButton(onClick = onInsertar, modifier = Modifier.testTag("${prefijo}_insertar_$nombre")) { Text(stringResource(R.string.accion_insertar), fontSize = 12.sp) }
        TextButton(onClick = onEditar, enabled = puedeEditar, modifier = Modifier.testTag("${prefijo}_editar_$nombre")) { Text(stringResource(R.string.accion_editar), fontSize = 12.sp) }
        TextButton(onClick = onDuplicar, modifier = Modifier.testTag("${prefijo}_duplicar_$nombre")) { Text(stringResource(R.string.accion_duplicar), fontSize = 12.sp) }
        extra()
        TextButton(onClick = onEliminar, modifier = Modifier.testTag("${prefijo}_eliminar_$nombre")) { Text(stringResource(R.string.accion_eliminar), fontSize = 12.sp) }
    }
}

/**
 * Crear una variable nueva (nombre y expresión) o editar la expresión de una existente (el nombre no cambia). La expresión se escribe con el teclado
 * de la app si así está en Ajustes (fase 18B); el nombre, con el de Android.
 */
@Composable
private fun DialogoVariable(original: VariableVista?, onDefinir: (String, (ErrorNumerico?) -> Unit) -> Unit, onCerrar: () -> Unit) {
    var nombre by remember { mutableStateOf(original?.nombre ?: "") }
    var expresion by remember { (original?.fuente ?: original?.valor?.comoExpresion() ?: "").let { mutableStateOf(TextFieldValue(it, TextRange(it.length))) } }
    var mensaje by remember { mutableStateOf<String?>(null) }
    val opciones = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false, keyboardType = KeyboardType.Text, imeAction = ImeAction.Done)
    DialogoEditor(
        titulo = stringResource(if (original == null) R.string.vf_nueva_variable else R.string.vf_editar_variable),
        etiquetaTest = "dialogo_variable",
        onCerrar = onCerrar,
        botones = {
            TextButton(onClick = onCerrar, modifier = Modifier.testTag("boton_definicion_cancelar")) { Text(stringResource(R.string.accion_cancelar)) }
            TextButton(
                onClick = { onDefinir("${nombre.trim()}=${expresion.text.trim()}") { error -> if (error == null) onCerrar() else mensaje = error.mensaje } },
                modifier = Modifier.testTag("boton_definicion_guardar"),
            ) { Text(stringResource(R.string.guardar_confirmar)) }
        },
    ) {
        OutlinedTextField(
            value = nombre,
            onValueChange = { nombre = it; mensaje = null },
            label = { Text(stringResource(R.string.guardar_nombre)) },
            enabled = original == null,
            singleLine = true,
            keyboardOptions = opciones,
            trailingIcon = if (nombre.isNotEmpty()) { { BotonBorrarCampo("campo_variable_nombre_borrar") { nombre = ""; mensaje = null } } } else null,
            modifier = Modifier.fillMaxWidth().testTag("campo_variable_nombre"),
        )
        val alEscribir = { v: TextFieldValue -> if (v.text != expresion.text) mensaje = null; expresion = v }
        CampoConTecladoApp(expresion, alEscribir, variasLineas = false) { registro ->
            OutlinedTextField(
                value = expresion,
                onValueChange = alEscribir,
                label = { Text(stringResource(R.string.vf_expresion)) },
                isError = mensaje != null,
                keyboardOptions = opciones,
                trailingIcon = if (expresion.text.isNotEmpty()) { { BotonBorrarCampo("campo_variable_expresion_borrar") { alEscribir(androidx.compose.ui.text.input.TextFieldValue("")) } } } else null,
                modifier = Modifier.fillMaxWidth().testTag("campo_variable_expresion").then(registro),
            )
        }
        mensaje?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("texto_error_definicion")) }
    }
}

@Composable
private fun DialogoEliminar(nombre: String, onEliminar: (String, (ErrorNumerico?) -> Unit) -> Unit, onCerrar: () -> Unit) {
    var mensaje by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onCerrar,
        modifier = Modifier.testTag("dialogo_eliminar"),
        title = { Text(stringResource(R.string.vf_eliminar_titulo, nombre)) },
        text = {
            Column {
                Text(stringResource(R.string.vf_eliminar_texto))
                mensaje?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp).testTag("texto_error_eliminar")) }
            }
        },
        confirmButton = {
            TextButton(onClick = { onEliminar(nombre) { error -> if (error == null) onCerrar() else mensaje = error.mensaje } }, modifier = Modifier.testTag("boton_eliminar_confirmar")) {
                Text(stringResource(R.string.accion_eliminar))
            }
        },
        dismissButton = { TextButton(onClick = onCerrar, modifier = Modifier.testTag("boton_eliminar_cancelar")) { Text(stringResource(R.string.accion_cancelar)) } },
    )
}
