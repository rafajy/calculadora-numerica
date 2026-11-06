package es.rafael.calcnumerica.nativa.ui.matrices

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.ParametroId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.linalg.TipoNorma
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.ui.componentes.AccionGuardar
import es.rafael.calcnumerica.nativa.ui.componentes.CampoTexto
import es.rafael.calcnumerica.nativa.ui.componentes.DialogoGuardarVariable
import es.rafael.calcnumerica.nativa.ui.componentes.ResultadoCard
import es.rafael.calcnumerica.nativa.ui.nombreRes
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
import es.rafael.calcnumerica.nativa.ui.viewModelConSesion

/** Módulo Matrices (SPEC §9): editor por celdas, generadores, operaciones y descomposiciones. */
@Composable
fun MatricesScreen(onVolver: () -> Unit, viewModel: MatricesViewModel = viewModelConSesion { MatricesViewModel(it) }) {
    val estado by viewModel.estado.collectAsState()
    var generando by remember { mutableStateOf<Destino?>(null) }
    var guardando by remember { mutableStateOf<Destino?>(null) }
    var aviso by remember { mutableStateOf<String?>(null) }
    MatricesContenido(
        estado = estado,
        variables = viewModel.variablesMatriz(),
        onEntrada = viewModel::cambiar,
        onCelda = viewModel::cambiarCelda,
        onTamano = viewModel::redimensionar,
        onGenerar = { generando = it },
        onCargar = { d, nombre -> aviso = viewModel.cargarVariable(d, nombre) },
        onGuardar = { guardando = it },
        onCalcular = viewModel::calcular,
        onCancelar = viewModel::cancelar,
        onUsarComoA = { aviso = viewModel.usarComoA(it) },
        guardar = AccionGuardar(viewModel::nombreSugerido, viewModel::guardarComoVariable),
        avisoLocal = aviso,
        onVolver = onVolver,
    )
    generando?.let { d ->
        DialogoGenerador(d, onGenerar = { p -> viewModel.generar(d, p).also { error -> if (error == null) { generando = null; aviso = null } } }, onCerrar = { generando = null })
    }
    guardando?.let { d ->
        DialogoGuardarVariable(
            sugerencia = viewModel.nombreSugerido(),
            onGuardar = { nombre, alTerminar -> viewModel.guardarGrilla(d, nombre, alTerminar) },
            onCerrar = { guardando = null },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MatricesContenido(
    estado: EstadoMatrices,
    variables: List<Pair<String, Valor.Matriz>>,
    onEntrada: (EntradaMatrices) -> Unit,
    onCelda: (Destino, Int, Int, String) -> Unit,
    onTamano: (Destino, Int, Int) -> Unit,
    onGenerar: (Destino) -> Unit,
    onCargar: (Destino, String) -> Unit,
    onGuardar: (Destino) -> Unit,
    onCalcular: () -> Unit,
    onCancelar: () -> Unit,
    onUsarComoA: (Valor.Matriz) -> Unit,
    guardar: AccionGuardar?,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier,
    avisoLocal: String? = null,
) {
    val e = estado.entrada
    val usa = e.operacion.parametros
    val error = (estado.salida as? SalidaMatrices.ErrorEntrada)?.error
    Scaffold(
        modifier = modifier.testTag("pantalla_matrices"),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.mt_titulo)) },
                navigationIcon = { TextButton(onClick = onVolver, modifier = Modifier.testTag("boton_volver")) { Text(stringResource(R.string.accion_volver)) } },
            )
        },
    ) { relleno ->
        Column(Modifier.fillMaxSize().padding(relleno).verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SelectorOperacion(e.operacion) { onEntrada(e.copy(operacion = it)) }
            Text(stringResource(R.string.mt_ayuda_celdas), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            EditorMatriz(
                titulo = stringResource(R.string.mt_matriz_a), prefijo = "mt_a", grilla = e.a,
                celdaConError = error?.takeIf { it.destino == Destino.A }?.let { it.fila to it.columna },
                variables = variables,
                onCelda = { i, j, t -> onCelda(Destino.A, i, j, t) }, onTamano = { f, c -> onTamano(Destino.A, f, c) },
                onGenerar = { onGenerar(Destino.A) }, onCargar = { onCargar(Destino.A, it) }, onGuardar = { onGuardar(Destino.A) },
            )
            if (ParametroId.MATRIZ_B in usa) {
                EditorMatriz(
                    titulo = stringResource(R.string.mt_matriz_b), prefijo = "mt_b", grilla = e.b,
                    celdaConError = error?.takeIf { it.destino == Destino.B }?.let { it.fila to it.columna },
                    variables = variables,
                    onCelda = { i, j, t -> onCelda(Destino.B, i, j, t) }, onTamano = { f, c -> onTamano(Destino.B, f, c) },
                    onGenerar = { onGenerar(Destino.B) }, onCargar = { onCargar(Destino.B, it) }, onGuardar = { onGuardar(Destino.B) },
                )
            } else {
                Text(stringResource(R.string.mt_solo_a), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.testTag("mt_solo_a"))
            }
            if (ParametroId.EXPONENTE_MATRIZ in usa) {
                CampoTexto(
                    etiqueta = stringResource(R.string.mt_exponente), valor = e.exponente, etiquetaTest = "mt_exponente",
                    mensajeError = error?.takeIf { it.destino == null }?.let { textoMotivo(it.motivo) }, etiquetaError = "mt_error_exponente",
                ) { onEntrada(e.copy(exponente = it)) }
            }
            if (ParametroId.TIPO_NORMA in usa) {
                Text(stringResource(R.string.mt_norma), style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for ((tipo, texto) in listOf(TipoNorma.UNO to R.string.mt_norma_1, TipoNorma.DOS to R.string.mt_norma_2, TipoNorma.INFINITO to R.string.mt_norma_inf, TipoNorma.FROBENIUS to R.string.mt_norma_fro)) {
                        FilterChip(selected = e.norma == tipo, onClick = { onEntrada(e.copy(norma = tipo)) }, label = { Text(stringResource(texto), fontSize = 12.sp) }, modifier = Modifier.testTag("mt_norma_${tipo.name.lowercase()}"))
                    }
                }
            }
            if (error != null) {
                Text(
                    if (error.destino == null) stringResource(R.string.mt_error_exponente, textoMotivo(error.motivo))
                    else stringResource(R.string.mt_error_celda, error.fila + 1, error.columna + 1, error.destino.name, textoMotivo(error.motivo)),
                    color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("mt_error_entrada"),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(onClick = onCalcular, enabled = !estado.enCurso, modifier = Modifier.weight(1f).testTag("mt_calcular")) { Text(stringResource(R.string.mt_calcular)) }
                if (estado.enCurso) OutlinedButton(onClick = onCancelar, modifier = Modifier.weight(1f).testTag("mt_cancelar")) { Text(stringResource(R.string.accion_cancelar)) }
            }
            Box(Modifier.fillMaxWidth().height(4.dp)) { if (estado.enCurso) LinearProgressIndicator(Modifier.fillMaxWidth().testTag("mt_progreso")) }
            avisoLocal?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("mt_aviso")) }
            (estado.salida as? SalidaMatrices.Terminada)?.let { Resultados(it, guardar, onUsarComoA) }
        }
    }
}

@Composable
private fun textoMotivo(m: Motivo): String = when (m) {
    Motivo.Falta -> stringResource(R.string.rz_falta)
    Motivo.NoEsNumero -> stringResource(R.string.rz_no_numero)
    Motivo.NoEsEntero -> stringResource(R.string.rz_no_entero)
    is Motivo.Texto -> m.mensaje
}

@Composable
private fun SelectorOperacion(operacion: MetodoId, onElegir: (MetodoId) -> Unit) {
    var abierto by remember { mutableStateOf(false) }
    Column {
        Text(stringResource(R.string.mt_operacion), style = MaterialTheme.typography.labelMedium)
        OutlinedButton(onClick = { abierto = true }, modifier = Modifier.fillMaxWidth().testTag("mt_operacion")) { Text(stringResource(operacion.nombreRes()) + "  ▾", maxLines = 1) }
        DropdownMenu(expanded = abierto, onDismissRequest = { abierto = false }) {
            for (m in METODOS_MATRICES) {
                DropdownMenuItem(text = { Text(stringResource(m.nombreRes())) }, onClick = { abierto = false; onElegir(m) }, modifier = Modifier.testTag("mt_op_${m.name.lowercase()}"))
            }
        }
    }
}

/** El resultado: la tarjeta de siempre y, de cada salida que es una matriz, su rejilla con «Usar como A». */
@Composable
private fun Resultados(s: SalidaMatrices.Terminada, guardar: AccionGuardar?, onUsarComoA: (Valor.Matriz) -> Unit) {
    ResultadoCard(s.resultado, s.duracionMs, sufijo = "_mt", guardar = guardar, resumirMatrices = true)
    val exito = s.resultado as? Resultado.Exito<ConSalidas> ?: return
    for ((k, salida) in exito.valor.salidas().withIndex()) {
        val m = salida.valor as? Valor.Matriz ?: continue
        Text(stringResource(R.string.mt_resultado_matriz, salida.nombre, m.filas, m.columnas), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 4.dp))
        MatrizSoloLectura(m, "mt_res_$k")
        TextButton(onClick = { onUsarComoA(m) }, modifier = Modifier.testTag("mt_usar_como_a_$k")) { Text(stringResource(R.string.mt_usar_como_a)) }
    }
}

/** El diálogo del generador: tipo, tamaño y semilla; el error (si la petición no vale) se muestra sin cerrarlo. */
@Composable
fun DialogoGenerador(destino: Destino, onGenerar: (PeticionGenerador) -> String?, onCerrar: () -> Unit) {
    var p by remember { mutableStateOf(PeticionGenerador()) }
    var error by remember { mutableStateOf<String?>(null) }
    var menu by remember { mutableStateOf(false) }
    fun nombre(t: TipoGenerador) = when (t) {
        TipoGenerador.IDENTIDAD -> R.string.mt_gen_identidad
        TipoGenerador.DIAGONAL -> R.string.mt_gen_diagonal
        TipoGenerador.HILBERT -> R.string.mt_gen_hilbert
        TipoGenerador.VANDERMONDE -> R.string.mt_gen_vandermonde
        TipoGenerador.TRIDIAGONAL -> R.string.mt_gen_tridiagonal
        TipoGenerador.SPD -> R.string.mt_gen_spd
        TipoGenerador.ALEATORIA -> R.string.mt_gen_aleatoria
    }
    AlertDialog(
        onDismissRequest = onCerrar,
        modifier = Modifier.testTag("dialogo_generador"),
        title = { Text(stringResource(R.string.mt_gen_titulo)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.mt_gen_destino, destino.name), style = MaterialTheme.typography.bodySmall)
                OutlinedButton(onClick = { menu = true }, modifier = Modifier.fillMaxWidth().testTag("mt_gen_tipo")) { Text(stringResource(nombre(p.tipo)) + "  ▾", maxLines = 2, fontSize = 13.sp) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    for (t in TipoGenerador.entries) DropdownMenuItem(text = { Text(stringResource(nombre(t))) }, onClick = { menu = false; p = p.copy(tipo = t) }, modifier = Modifier.testTag("mt_gen_tipo_${t.name.lowercase()}"))
                }
                if (p.tipo == TipoGenerador.ALEATORIA) {
                    CampoTexto(stringResource(R.string.mt_gen_filas), p.filas, "mt_gen_filas") { p = p.copy(filas = it) }
                    CampoTexto(stringResource(R.string.mt_gen_columnas), p.columnas, "mt_gen_columnas") { p = p.copy(columnas = it) }
                } else {
                    CampoTexto(stringResource(R.string.mt_gen_n), p.n, "mt_gen_n") { p = p.copy(n = it) }
                }
                if (p.tipo == TipoGenerador.ALEATORIA || p.tipo == TipoGenerador.SPD) CampoTexto(stringResource(R.string.mt_gen_semilla), p.semilla, "mt_gen_semilla") { p = p.copy(semilla = it) }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("mt_gen_error")) }
            }
        },
        confirmButton = { TextButton(onClick = { error = onGenerar(p) }, modifier = Modifier.testTag("mt_gen_aplicar")) { Text(stringResource(R.string.mt_gen_aplicar)) } },
        dismissButton = { TextButton(onClick = onCerrar) { Text(stringResource(R.string.accion_cancelar)) } },
    )
}
