package es.rafael.calcnumerica.nativa.ui.matrices

import es.rafael.calcnumerica.nativa.plataforma.DespachadorES
import es.rafael.calcnumerica.nativa.ui.componentes.resumenDe
import es.rafael.calcnumerica.nativa.ui.componentes.GraficaResultado
import es.rafael.calcnumerica.nativa.ui.componentes.ResultadoModulo
import es.rafael.calcnumerica.nativa.ui.componentes.SeccionResultado
import es.rafael.calcnumerica.nativa.ui.componentes.EjemploUi
import es.rafael.calcnumerica.nativa.ui.componentes.PantallaModulo
import es.rafael.calcnumerica.nativa.ui.componentes.EnlaceFicha
import es.rafael.calcnumerica.nativa.ui.componentes.CabeceraModulo
import es.rafael.calcnumerica.nativa.ui.componentes.OpcionesPlegables
import es.rafael.calcnumerica.nativa.ui.componentes.ParteFormulario
import es.rafael.calcnumerica.nativa.ui.componentes.TituloParte
import es.rafael.calcnumerica.nativa.ui.componentes.resumenOpciones
import es.rafael.calcnumerica.nativa.ui.Formularios
import es.rafael.calcnumerica.nativa.ui.RecordarFormulario
import es.rafael.calcnumerica.nativa.ui.delNivel
import es.rafael.calcnumerica.nativa.ui.conIndices
import es.rafael.calcnumerica.nativa.ui.paraInforme
import es.rafael.calcnumerica.nativa.ui.componentes.textosRecursos
import es.rafael.calcnumerica.nativa.informes.DatosInforme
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
import es.rafael.calcnumerica.core.linalg.ComparacionDescomposiciones
import es.rafael.calcnumerica.core.linalg.ComparacionSistemas
import es.rafael.calcnumerica.core.linalg.Determinante
import es.rafael.calcnumerica.core.linalg.EstadisticasMatriz
import es.rafael.calcnumerica.core.linalg.Recomendacion
import es.rafael.calcnumerica.core.linalg.TipoNorma
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.ui.componentes.AccionGuardar
import es.rafael.calcnumerica.nativa.ui.componentes.CampoTexto
import es.rafael.calcnumerica.nativa.ui.componentes.DialogoGuardarVariable
import es.rafael.calcnumerica.nativa.ui.componentes.ResultadoCard
import es.rafael.calcnumerica.nativa.ui.nombreRes
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
import es.rafael.calcnumerica.nativa.ui.viewModelConSesion
import es.rafael.calcnumerica.nativa.plataforma.ArchivoNoLegible
import es.rafael.calcnumerica.nativa.plataforma.Documentos
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Los tipos de archivo que ofrece el selector al importar una matriz: CSV y Matrix Market (que no tiene tipo MIME propio). */
internal val TIPOS_MATRIZ = arrayOf("text/csv", "text/comma-separated-values", "text/plain", "application/vnd.ms-excel", "application/octet-stream", "*/*")

/** Módulo «Álgebra +» (SPEC §9, nivel Avanzado): espacios fundamentales, proyección, mínimos cuadrados de norma mínima, perturbación, comparación, mapa de calor y patrón. */
@Composable
fun AlgebraMasScreen(onVolver: () -> Unit, viewModel: MatricesViewModel = viewModelConSesion { MatricesViewModel(it, METODOS_ALGEBRA_MAS_PUBLICOS.first()) }) {
    MatricesScreen(onVolver, viewModel, operaciones = METODOS_ALGEBRA_MAS_PUBLICOS, titulo = R.string.aa_titulo, etiqueta = "pantalla_algebra_mas")
}

/**
 * Módulo «Sistemas de ecuaciones» (SPEC §10, lineales): Gauss/LU, QR y mínimos cuadrados, Jacobi, Gauss-Seidel, SOR (con exploración de ω), gradiente
 * conjugado, recomendador de método, comparación, sensibilidad y diagnóstico de una solución dada. Abre con el ejemplo del plan: solución (2, 3, −1).
 */
@Composable
fun SistemasScreen(
    onVolver: () -> Unit,
    onNoLineales: (() -> Unit)? = null,
    viewModel: MatricesViewModel = viewModelConSesion { MatricesViewModel(it, METODOS_SISTEMAS_PUBLICOS.first(), EntradaMatrices.ejemploSistemas()) },
) {
    MatricesScreen(onVolver, viewModel, operaciones = METODOS_SISTEMAS_PUBLICOS, titulo = R.string.ss_titulo, etiqueta = "pantalla_sistemas", onNoLineales = onNoLineales)
}

/** Módulo Matrices (SPEC §9): editor por celdas, generadores, operaciones y descomposiciones. */
@Composable
fun MatricesScreen(
    onVolver: () -> Unit,
    viewModel: MatricesViewModel = viewModelConSesion { MatricesViewModel(it) },
    operaciones: List<MetodoId> = METODOS_MATRICES_PUBLICOS,
    titulo: Int = R.string.mt_titulo,
    etiqueta: String = "pantalla_matrices",
    onNoLineales: (() -> Unit)? = null,
) {
    val estado by viewModel.estado.collectAsState()
    RecordarFormulario(estado.entrada, Formularios.MATRICES, viewModel, viewModel::cambiar) // vuelve tras un cierre de la app en segundo plano
    // fase 29B: el método elegido en la búsqueda, si es de esta pantalla
    val modulo = when (etiqueta) {
        "pantalla_algebra_mas" -> es.rafael.calcnumerica.nativa.dominio.Modulo.ALGEBRA_MAS
        "pantalla_sistemas" -> es.rafael.calcnumerica.nativa.dominio.Modulo.SISTEMAS
        else -> es.rafael.calcnumerica.nativa.dominio.Modulo.MATRICES
    }
    androidx.compose.runtime.LaunchedEffect(Unit) { viewModel.recibirMetodo(modulo, operaciones) }
    var generando by remember { mutableStateOf<Destino?>(null) }
    var guardando by remember { mutableStateOf<Destino?>(null) }
    var aviso by remember { mutableStateOf<String?>(null) }
    // fase 21B: importar (CSV o Matrix Market) en A, B o x, y exportar como CSV
    val resolver = androidx.compose.ui.platform.LocalContext.current.contentResolver
    val ambito = androidx.compose.runtime.rememberCoroutineScope()
    var importandoEn by remember { mutableStateOf<Destino?>(null) }
    var textoImportado by remember { mutableStateOf<String?>(null) }
    var exportandoDe by remember { mutableStateOf<Pair<Destino, Valor.Matriz>?>(null) }
    var csvAEscribir by remember { mutableStateOf<String?>(null) }
    val abrir = es.rafael.calcnumerica.nativa.plataforma.rememberAbrirDocumento(TIPOS_MATRIZ) { uri ->
        if (uri == null) importandoEn = null
        else ambito.launch {
            try {
                textoImportado = withContext(DespachadorES) { Documentos.leerTexto(resolver, uri) }
            } catch (ex: ArchivoNoLegible) {
                aviso = ex.message
                importandoEn = null
            }
        }
    }
    val crear = es.rafael.calcnumerica.nativa.plataforma.rememberCrearDocumento("text/csv") { uri ->
        val texto = csvAEscribir
        csvAEscribir = null
        if (uri != null && texto != null) {
            ambito.launch {
                try {
                    withContext(DespachadorES) { Documentos.escribirTexto(resolver, uri, texto) }
                } catch (ex: ArchivoNoLegible) {
                    aviso = ex.message
                }
            }
        }
    }
    MatricesContenido(
        onImportar = { d -> importandoEn = d; abrir() },
        onExportar = { d ->
            val (m, motivo) = viewModel.matrizDe(d)
            if (m != null) exportandoDe = d to m else aviso = motivo
        },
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
        onUsarComoX = { aviso = viewModel.usarComoX(it) },
        guardar = AccionGuardar(viewModel::nombreSugerido, viewModel::guardarComoVariable),
        avisoLocal = aviso,
        onVolver = onVolver,
        operaciones = operaciones,
        titulo = titulo,
        etiqueta = etiqueta,
        onNoLineales = onNoLineales,
        ejemplos = EjemploMatrices.de(modulo),
        onEjemplo = viewModel::ejemplo,
    )
    generando?.let { d ->
        DialogoGenerador(d, onGenerar = { p -> viewModel.generar(d, p).also { error -> if (error == null) { generando = null; aviso = null } } }, onCerrar = { generando = null })
    }
    val destinoImportacion = importandoEn
    val texto = textoImportado
    if (destinoImportacion != null && texto != null) {
        DialogoImportarMatriz(
            texto = texto, dispersa = false, sugerencia = viewModel.nombreSugerido(),
            onAceptar = { leida, nombre, alTerminar ->
                val m = (leida as MatrizLeida.Densa).matriz
                viewModel.guardarComoVariable(nombre, m) { error ->
                    if (error != null) alTerminar(error.mensaje) else { aviso = viewModel.cargarMatriz(destinoImportacion, m, nombre); alTerminar(null) }
                }
            },
            onCerrar = { importandoEn = null; textoImportado = null },
        )
    }
    exportandoDe?.let { (d, m) ->
        es.rafael.calcnumerica.nativa.ui.csv.DialogoExportarCsv(
            onExportar = { opciones, bom ->
                csvAEscribir = es.rafael.calcnumerica.core.csv.MatrizCsv.escribir(m, opciones, bom)
                crear(if (d == Destino.C) "x.csv" else "${d.name}.csv")
            },
            onCerrar = { exportandoDe = null },
        )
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
    onUsarComoX: (Valor.Vector) -> Unit = {},
    operaciones: List<MetodoId> = METODOS_MATRICES_PUBLICOS,
    titulo: Int = R.string.mt_titulo,
    etiqueta: String = "pantalla_matrices",
    onNoLineales: (() -> Unit)? = null,
    onImportar: (Destino) -> Unit = {},
    onExportar: (Destino) -> Unit = {},
    /** Los ejemplos de esta pantalla ([EjemploMatrices.de] su módulo); se ofrecen los de las operaciones del nivel elegido. */
    ejemplos: List<EjemploMatrices> = emptyList(),
    onEjemplo: (EjemploMatrices) -> Unit = {},
) {
    val e = estado.entrada
    val delNivel = operaciones.delNivel()
    val usa = e.operacion.parametros
    val error = (estado.salida as? SalidaMatrices.ErrorEntrada)?.error
    PantallaModulo(
        titulo = stringResource(titulo), etiquetaPantalla = etiqueta, prefijo = "mt", textoCalcular = stringResource(R.string.mt_calcular),
        onVolver = onVolver, onCalcular = onCalcular, calculando = estado.enCurso, onCancelar = onCancelar,
        resumen = resumenDe("A: ${e.a.filas}×${e.a.columnas}", stringResource(e.operacion.nombreRes())), claveResultado = (estado.salida as? SalidaMatrices.Terminada)?.takeIf { it.resultado is Resultado.Exito },
        modifier = modifier, abrirFormulario = error != null, usaAngulos = false,
        ejemplos = ejemplos.filter { it.operacion in delNivel }.map { ej -> EjemploUi(stringResource(ej.nombre), ej.etiqueta, stringResource(ej.queMuestra)) { onEjemplo(ej) } },
        formulario = {
            if (onNoLineales != null) OutlinedButton(onClick = onNoLineales, modifier = Modifier.fillMaxWidth().testTag("ss_ir_no_lineales")) { Text(stringResource(R.string.ss_no_lineales)) }
            TituloParte(ParteFormulario.PROBLEMA)
            Text(stringResource(R.string.mt_ayuda_celdas), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            EditorMatriz(
                titulo = stringResource(R.string.mt_matriz_a), prefijo = "mt_a", grilla = e.a,
                celdaConError = error?.takeIf { it.destino == Destino.A }?.let { it.fila to it.columna },
                variables = variables,
                onCelda = { i, j, t -> onCelda(Destino.A, i, j, t) }, onTamano = { f, c -> onTamano(Destino.A, f, c) },
                onGenerar = { onGenerar(Destino.A) }, onCargar = { onCargar(Destino.A, it) }, onGuardar = { onGuardar(Destino.A) },
                onImportar = { onImportar(Destino.A) }, onExportar = { onExportar(Destino.A) },
            )
            if (ParametroId.MATRIZ_B in usa || ParametroId.VECTOR_B in usa) {
                val vector = ParametroId.VECTOR_B in usa
                EditorMatriz(
                    titulo = stringResource(if (vector) R.string.mt_vector_b else R.string.mt_matriz_b), prefijo = "mt_b", grilla = e.b, columnasFijas = vector,
                    celdaConError = error?.takeIf { it.destino == Destino.B }?.let { it.fila to it.columna },
                    variables = variables,
                    onCelda = { i, j, t -> onCelda(Destino.B, i, j, t) }, onTamano = { f, c -> onTamano(Destino.B, f, c) },
                    onGenerar = { onGenerar(Destino.B) }, onCargar = { onCargar(Destino.B, it) }, onGuardar = { onGuardar(Destino.B) },
                onImportar = { onImportar(Destino.B) }, onExportar = { onExportar(Destino.B) },
                )
            } else if (ParametroId.VARIABLE_FUENTE !in usa) {
                Text(stringResource(R.string.mt_solo_a), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.testTag("mt_solo_a"))
            }
            if (ParametroId.VECTOR_X in usa) {
                EditorMatriz(
                    titulo = stringResource(if (e.operacion == MetodoId.SISTEMAS_DIAGNOSTICO) R.string.mt_x_diagnostico else R.string.mt_x0), prefijo = "mt_c", grilla = e.c, columnasFijas = true,
                    celdaConError = error?.takeIf { it.destino == Destino.C }?.let { it.fila to it.columna },
                    variables = variables,
                    onCelda = { i, j, t -> onCelda(Destino.C, i, j, t) }, onTamano = { f, c -> onTamano(Destino.C, f, c) },
                    onGenerar = { onGenerar(Destino.C) }, onCargar = { onCargar(Destino.C, it) }, onGuardar = { onGuardar(Destino.C) },
                onImportar = { onImportar(Destino.C) }, onExportar = { onExportar(Destino.C) },
                )
            }
            if (ParametroId.VARIABLE_FUENTE in usa) {
                CampoTexto(
                    etiqueta = stringResource(R.string.mt_variable_fuente), valor = e.variableFuente, etiquetaTest = "mt_variable_fuente",
                    mensajeError = error?.takeIf { it.destino == null && it.campo == "variable" }?.let { textoMotivo(it.motivo) }, etiquetaError = "mt_error_variable",
                ) { onEntrada(e.copy(variableFuente = it)) }
            }
            TituloParte(ParteFormulario.METODO)
            SelectorOperacion(e.operacion, operaciones) { onEntrada(e.copy(operacion = it)) }
            EnlaceFicha(e.operacion)
            if (e.operacion in METODOS_SISTEMAS_PUBLICOS) Text(stringResource(R.string.ss_ayuda), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.testTag("ss_ayuda"))
            if (e.operacion == MetodoId.SISTEMAS_LEONTIEF) {
                // fase 28F: qué es A y qué es b en el modelo, y el ejemplo de tres sectores
                Text(stringResource(R.string.ss_ayuda_leontief), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("ss_ayuda_leontief"))
                OutlinedButton(onClick = { onEntrada(EntradaMatrices.ejemploLeontief()) }, modifier = Modifier.fillMaxWidth().testTag("ss_ejemplo_leontief")) { Text(stringResource(R.string.ss_ejemplo_leontief)) }
            }
            if (ParametroId.OMEGA in usa) {
                CampoTexto(
                    etiqueta = stringResource(R.string.mt_omega), valor = e.omega, etiquetaTest = "mt_omega",
                    mensajeError = error?.takeIf { it.destino == null && it.campo == "omega" }?.let { textoMotivo(it.motivo) }, etiquetaError = "mt_error_omega",
                ) { onEntrada(e.copy(omega = it)) }
            }
            if (ParametroId.EXPONENTE_MATRIZ in usa) {
                CampoTexto(
                    etiqueta = stringResource(R.string.mt_exponente), valor = e.exponente, etiquetaTest = "mt_exponente",
                    mensajeError = error?.takeIf { it.destino == null && it.campo == "exponente" }?.let { textoMotivo(it.motivo) }, etiquetaError = "mt_error_exponente",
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
            if (ParametroId.PERTURBACION in usa) {
                CampoTexto(
                    etiqueta = stringResource(R.string.mt_epsilon), valor = e.epsilon, etiquetaTest = "mt_epsilon",
                    mensajeError = error?.takeIf { it.destino == null && it.campo == "epsilon" }?.let { textoMotivo(it.motivo) }, etiquetaError = "mt_error_epsilon",
                ) { onEntrada(e.copy(epsilon = it)) }
            }
            if (ParametroId.SEMILLA in usa) {
                CampoTexto(
                    etiqueta = stringResource(R.string.mt_semilla), valor = e.semilla, etiquetaTest = "mt_semilla",
                    mensajeError = error?.takeIf { it.destino == null && it.campo == "semilla" }?.let { textoMotivo(it.motivo) }, etiquetaError = "mt_error_semilla",
                ) { onEntrada(e.copy(semilla = it)) }
            }
            if (ParametroId.TOLERANCIA_RELATIVA in usa || ParametroId.MAX_ITERACIONES in usa) {
                val resumen = resumenOpciones(
                    *listOfNotNull(
                        if (ParametroId.TOLERANCIA_RELATIVA in usa) stringResource(R.string.mt_tolerancia) to e.tolerancia else null,
                        if (ParametroId.MAX_ITERACIONES in usa) stringResource(R.string.mt_max_iter) to e.maxIteraciones else null,
                    ).toTypedArray(),
                )
                OpcionesPlegables(resumen, abrir = error?.takeIf { it.destino == null }?.campo in setOf("tolerancia", "maxIter")) {
                if (ParametroId.TOLERANCIA_RELATIVA in usa) {
                    CampoTexto(
                        etiqueta = stringResource(R.string.mt_tolerancia), valor = e.tolerancia, etiquetaTest = "mt_tolerancia",
                        mensajeError = error?.takeIf { it.destino == null && it.campo == "tolerancia" }?.let { textoMotivo(it.motivo) }, etiquetaError = "mt_error_tolerancia",
                    ) { onEntrada(e.copy(tolerancia = it)) }
                }
                if (ParametroId.MAX_ITERACIONES in usa) {
                    CampoTexto(
                        etiqueta = stringResource(R.string.mt_max_iter), valor = e.maxIteraciones, etiquetaTest = "mt_max_iter",
                        mensajeError = error?.takeIf { it.destino == null && it.campo == "maxIter" }?.let { textoMotivo(it.motivo) }, etiquetaError = "mt_error_max_iter",
                    ) { onEntrada(e.copy(maxIteraciones = it)) }
                }
                }
            }
            if (error != null) {
                Text(
                    if (error.destino == null) stringResource(R.string.mt_error_campo, stringResource(when (error.campo) { "epsilon" -> R.string.mt_campo_epsilon; "semilla" -> R.string.mt_campo_semilla; "variable" -> R.string.mt_campo_variable; "omega" -> R.string.mt_campo_omega; "tolerancia" -> R.string.mt_campo_tolerancia; "maxIter" -> R.string.mt_campo_max_iter; else -> R.string.mt_exponente }), textoMotivo(error.motivo))
                    else stringResource(R.string.mt_error_celda, error.fila + 1, error.columna + 1, error.destino.name, textoMotivo(error.motivo)),
                    color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("mt_error_entrada"),
                )
            }
        },
        resultado = {
            avisoLocal?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("mt_aviso")) }
            (estado.salida as? SalidaMatrices.Terminada)?.let { Resultados(it, guardar, onUsarComoA, onUsarComoX) }

        },
    )
}

@Composable
private fun textoMotivo(m: Motivo): String = when (m) {
    Motivo.Falta -> stringResource(R.string.rz_falta)
    Motivo.NoEsNumero -> stringResource(R.string.rz_no_numero)
    Motivo.NoEsEntero -> stringResource(R.string.rz_no_entero)
    is Motivo.Texto -> m.mensaje
}

@Composable
private fun SelectorOperacion(operacion: MetodoId, operaciones: List<MetodoId>, onElegir: (MetodoId) -> Unit) {
    var abierto by remember { mutableStateOf(false) }
    Column {
        Text(stringResource(R.string.mt_operacion), style = MaterialTheme.typography.labelMedium)
        OutlinedButton(onClick = { abierto = true }, modifier = Modifier.fillMaxWidth().testTag("mt_operacion")) { Text((stringResource(operacion.nombreRes()) + "  ▾").conIndices(), maxLines = 1) }
        DropdownMenu(expanded = abierto, onDismissRequest = { abierto = false }) {
            for (m in operaciones.delNivel()) {
                DropdownMenuItem(text = { Text(stringResource(m.nombreRes()).conIndices()) }, onClick = { abierto = false; onElegir(m) }, modifier = Modifier.testTag("mt_op_${m.name.lowercase()}"))
            }
        }
    }
}

/** El resultado: la tarjeta de siempre y, de cada salida que es una matriz, su rejilla con «Usar como A». */
@Composable
private fun Resultados(s: SalidaMatrices.Terminada, guardar: AccionGuardar?, onUsarComoA: (Valor.Matriz) -> Unit, onUsarComoX: (Valor.Vector) -> Unit) {
    val modulo = if (s.metodo in METODOS_SISTEMAS_PUBLICOS) R.string.mod_sistemas else R.string.mod_matrices
    // corrección tras la 30E: el mapa de calor y el patrón de dispersión en el carrusel común, como las gráficas de los demás módulos
    val stats = (s.resultado as? Resultado.Exito<ConSalidas>)?.valor as? EstadisticasMatriz
    val graficas = if (stats != null && s.matriz != null) listOf(
        GraficaResultado(stringResource(s.metodo.nombreRes()), "mt_visualizacion") { _ ->
            if (s.metodo == MetodoId.MATRICES_MAPA_CALOR) MapaCalor(s.matriz, stats) else PatronDispersion(s.matriz, stats)
        },
    ) else emptyList()
    // «Qué significa» el determinante (invertible, casi singular o singular): los métodos directos no tienen frase de precisión
    val det = (s.resultado as? Resultado.Exito<ConSalidas>)?.valor as? Determinante
    val sentido = if (det != null && s.matriz != null) stringResource(SentidoDeterminante.de(det.valor, s.matriz).frase) else null
    ResultadoModulo(
        s.resultado, s.duracionMs, sufijo = "_mt", guardar = guardar, resumirMatrices = true, informe = DatosInforme(modulo, s.entrada?.paraInforme(textosRecursos()).orEmpty()),
        interpretacion = sentido, graficas = graficas, hayDetalles = true,
    ) {
        val exito = s.resultado as? Resultado.Exito<ConSalidas> ?: return@ResultadoModulo
        val valor = exito.valor
        // tras probar los ejemplos: cada tabla, panel y matriz del resultado en su recuadro con título (antes, sueltos tras «Paso a paso»)
        if (valor is ComparacionDescomposiciones) SeccionResultado(stringResource(R.string.mt_seccion_descomposiciones)) { TablaDescomposiciones(valor) }
        if (valor is ComparacionSistemas) SeccionResultado(stringResource(R.string.mt_seccion_comparacion)) { TablaSistemas(valor) }
        if (valor is Recomendacion) SeccionResultado(stringResource(R.string.mt_seccion_recomendacion)) { PanelRecomendacion(valor) }
        for ((k, salida) in valor.salidas().withIndex()) {
            val v = salida.valor as? Valor.Vector ?: continue
            if (salida.nombre.startsWith("x")) TextButton(onClick = { onUsarComoX(v) }, modifier = Modifier.testTag("mt_usar_como_x_$k")) { Text(stringResource(R.string.mt_usar_como_x) + " (" + salida.nombre + ")") }
        }
        for ((k, salida) in exito.valor.salidas().withIndex()) {
            val m = salida.valor as? Valor.Matriz ?: continue
            SeccionResultado(stringResource(R.string.mt_resultado_matriz, salida.nombre, m.filas, m.columnas)) {
                MatrizSoloLectura(m, "mt_res_$k")
                TextButton(onClick = { onUsarComoA(m) }, modifier = Modifier.testTag("mt_usar_como_a_$k")) { Text(stringResource(R.string.mt_usar_como_a)) }
            }
        }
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
