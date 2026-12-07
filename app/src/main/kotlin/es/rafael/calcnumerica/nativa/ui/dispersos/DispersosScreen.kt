package es.rafael.calcnumerica.nativa.ui.dispersos

import es.rafael.calcnumerica.nativa.plataforma.DespachadorES
import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.formato.formatearRaiz
import es.rafael.calcnumerica.nativa.ui.componentes.resumenDe
import es.rafael.calcnumerica.nativa.ui.componentes.GraficaResultado
import es.rafael.calcnumerica.nativa.ui.componentes.ResultadoModulo
import es.rafael.calcnumerica.nativa.ui.componentes.SeccionResultado
import es.rafael.calcnumerica.nativa.ui.componentes.EjemploUi
import es.rafael.calcnumerica.nativa.ui.componentes.PantallaModulo
import es.rafael.calcnumerica.nativa.ui.componentes.EnlaceFicha
import es.rafael.calcnumerica.nativa.ui.conSeparador
import es.rafael.calcnumerica.nativa.ui.componentes.CabeceraModulo
import es.rafael.calcnumerica.nativa.ui.componentes.OpcionesPlegables
import es.rafael.calcnumerica.nativa.ui.componentes.ParteFormulario
import es.rafael.calcnumerica.nativa.ui.componentes.TituloParte
import es.rafael.calcnumerica.nativa.ui.componentes.resumenOpciones
import es.rafael.calcnumerica.nativa.ui.Formularios
import es.rafael.calcnumerica.nativa.ui.RecordarFormulario
import es.rafael.calcnumerica.nativa.ui.delNivel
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.plot.GraficosRaiz
import es.rafael.calcnumerica.core.sparse.ComparacionDispersos
import es.rafael.calcnumerica.core.sparse.TipoPrecondicionador
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.ui.componentes.AccionGuardar
import es.rafael.calcnumerica.nativa.ui.componentes.CampoTexto
import es.rafael.calcnumerica.nativa.ui.componentes.ResultadoCard
import es.rafael.calcnumerica.nativa.ui.nombreRes
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
import es.rafael.calcnumerica.nativa.ui.theme.EstiloNumerico
import es.rafael.calcnumerica.nativa.ui.viewModelConSesion
import java.util.Locale
import es.rafael.calcnumerica.nativa.plataforma.ArchivoNoLegible
import es.rafael.calcnumerica.nativa.plataforma.Documentos
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** «Álgebra dispersa» (SPEC §10, nivel Avanzado): sistemas A·x = b con matrices en CSR, métodos de Krylov y precondicionadores. */
@Composable
fun DispersosScreen(onVolver: () -> Unit, viewModel: DispersosViewModel = viewModelConSesion { DispersosViewModel(it) }) {
    val estado by viewModel.estado.collectAsState()
    RecordarFormulario(estado.entrada, Formularios.DISPERSOS, viewModel, viewModel::cambiar) // vuelve tras un cierre de la app en segundo plano
    androidx.compose.runtime.LaunchedEffect(Unit) { viewModel.recibirMetodo() } // fase 29B: el método elegido en la búsqueda
    // fase 21B: importar A de un archivo (Matrix Market o CSV) y exportarla como .mtx
    val resolver = androidx.compose.ui.platform.LocalContext.current.contentResolver
    val ambito = androidx.compose.runtime.rememberCoroutineScope()
    var leido by remember { mutableStateOf<Pair<String, String>?>(null) } // (nombre del archivo, texto)
    var aviso by remember { mutableStateOf<String?>(null) }
    var mtxAEscribir by remember { mutableStateOf<String?>(null) }
    val abrir = es.rafael.calcnumerica.nativa.plataforma.rememberAbrirDocumento(es.rafael.calcnumerica.nativa.ui.matrices.TIPOS_MATRIZ) { uri ->
        if (uri != null) ambito.launch {
            try {
                val (nombre, texto) = withContext(DespachadorES) { (Documentos.nombre(resolver, uri) ?: "matriz") to Documentos.leerTexto(resolver, uri) }
                aviso = null
                leido = nombre to texto
            } catch (ex: ArchivoNoLegible) {
                aviso = ex.message
            }
        }
    }
    val crear = es.rafael.calcnumerica.nativa.plataforma.rememberCrearDocumento("application/octet-stream") { uri ->
        val texto = mtxAEscribir
        mtxAEscribir = null
        if (uri != null && texto != null) ambito.launch {
            try {
                withContext(DespachadorES) { Documentos.escribirTexto(resolver, uri, texto) }
            } catch (ex: ArchivoNoLegible) {
                aviso = ex.message
            }
        }
    }
    DispersosContenido(
        estado = estado, onEntrada = viewModel::cambiar, onCalcular = viewModel::calcular, onCancelar = viewModel::cancelar, onVolver = onVolver,
        onEjemplo = viewModel::ejemplo,
        guardar = AccionGuardar(viewModel::nombreSugerido, viewModel::guardarComoVariable),
        onElegirArchivo = abrir,
        onExportarMtx = {
            ambito.launch {
                val (texto, error) = viewModel.textoMtx()
                aviso = error
                if (texto != null) {
                    mtxAEscribir = texto
                    crear(estado.archivo?.nombre?.substringBeforeLast('.')?.let { "$it.mtx" } ?: "A.mtx")
                }
            }
        },
        avisoArchivo = aviso,
    )
    leido?.let { (nombre, texto) ->
        es.rafael.calcnumerica.nativa.ui.matrices.DialogoImportarMatriz(
            texto = texto, dispersa = true, sugerencia = "",
            onAceptar = { m, _, alTerminar ->
                viewModel.usarArchivo(nombre, (m as es.rafael.calcnumerica.nativa.ui.matrices.MatrizLeida.Dispersa).csr, m.vista)
                alTerminar(null)
            },
            onCerrar = { leido = null },
        )
    }
}

private fun TipoPrecondicionador.nombreRes(): Int = when (this) {
    TipoPrecondicionador.NINGUNO -> R.string.dp_prec_ninguno
    TipoPrecondicionador.JACOBI -> R.string.dp_prec_jacobi
    TipoPrecondicionador.ILU0 -> R.string.dp_prec_ilu0
    TipoPrecondicionador.IC0 -> R.string.dp_prec_ic0
}

private fun cientifico(x: Double?): String = if (x == null) "—" else "%.2e".formatearRaiz(x).conSeparador()

@Composable
private fun textoMotivo(m: Motivo): String = when (m) {
    Motivo.Falta -> stringResource(R.string.rz_falta)
    Motivo.NoEsNumero -> stringResource(R.string.rz_no_numero)
    Motivo.NoEsEntero -> stringResource(R.string.rz_no_entero)
    is Motivo.Texto -> m.mensaje
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DispersosContenido(
    estado: EstadoDispersos,
    onEntrada: (EntradaDispersa) -> Unit,
    onCalcular: () -> Unit,
    onCancelar: () -> Unit,
    onVolver: () -> Unit,
    guardar: AccionGuardar?,
    modifier: Modifier = Modifier,
    onElegirArchivo: () -> Unit = {},
    onExportarMtx: () -> Unit = {},
    avisoArchivo: String? = null,
    onEjemplo: (EjemploDisperso) -> Unit = {},
) {
    val e = estado.entrada
    val delNivel = METODOS_DISPERSOS_PUBLICOS.delNivel()
    // tras los lotes 5 y 6: el resumen dice de dónde sale la matriz (antes era siempre «n = …», el campo de la tridiagonal, aunque no se usara)
    val matriz = when (e.tipoEntrada) {
        TipoEntradaDispersa.GENERADOR -> stringResource(
            when (e.generador) { TipoGeneradorDisperso.POISSON_1D -> R.string.dp_gen_poisson1d; TipoGeneradorDisperso.POISSON_2D -> R.string.dp_gen_poisson2d; TipoGeneradorDisperso.CONV_DIFUSION -> R.string.dp_gen_conv },
        ) + (if (e.generador == TipoGeneradorDisperso.POISSON_2D) ", m = " else ", n = ") + e.tamano
        TipoEntradaDispersa.TRIDIAGONAL -> stringResource(R.string.dp_entrada_tridiagonal) + ", n = " + e.n
        TipoEntradaDispersa.COO -> stringResource(R.string.dp_entrada_coo)
        TipoEntradaDispersa.ARCHIVO -> e.nombreArchivo.ifBlank { stringResource(R.string.dp_entrada_archivo) }
    }
    val error = (estado.salida as? SalidaDispersa.ErrorEntrada)?.error
    val op = e.operacion
    val comparaPrec = op == MetodoId.SPARSE_COMPARAR_PREC
    val metodoEfectivo = if (comparaPrec) e.metodoBase else op
    PantallaModulo(
        titulo = stringResource(R.string.dp_titulo), etiquetaPantalla = "pantalla_dispersos", prefijo = "dp", textoCalcular = stringResource(R.string.dp_calcular),
        onVolver = onVolver, onCalcular = onCalcular, calculando = estado.enCurso, onCancelar = onCancelar,
        resumen = resumenDe(matriz, stringResource(e.operacion.nombreRes())), claveResultado = (estado.salida as? SalidaDispersa.Terminada)?.takeIf { it.resultado is Resultado.Exito },
        modifier = modifier, abrirFormulario = error != null, usaAngulos = false,
        ejemplos = EjemploDisperso.entries.filter { it.entrada().operacion in delNivel }.map { ej -> EjemploUi(stringResource(ej.nombre), ej.etiqueta, stringResource(ej.queMuestra)) { onEjemplo(ej) } },
        formulario = {
            Text(stringResource(R.string.dp_ayuda), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.testTag("dp_ayuda"))
            TituloParte(ParteFormulario.PROBLEMA)
            Text(stringResource(R.string.dp_entrada), style = MaterialTheme.typography.labelMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for ((t, nombre) in listOf(TipoEntradaDispersa.GENERADOR to R.string.dp_entrada_generador, TipoEntradaDispersa.TRIDIAGONAL to R.string.dp_entrada_tridiagonal, TipoEntradaDispersa.COO to R.string.dp_entrada_coo, TipoEntradaDispersa.ARCHIVO to R.string.dp_entrada_archivo)) {
                    FilterChip(selected = e.tipoEntrada == t, onClick = { onEntrada(e.copy(tipoEntrada = t)) }, label = { Text(stringResource(nombre), fontSize = 12.sp) }, modifier = Modifier.testTag("dp_entrada_${t.name.lowercase()}"))
                }
            }
            fun campoError(c: CampoDisperso) = error?.takeIf { it.campo == c }
            when (e.tipoEntrada) {
                TipoEntradaDispersa.GENERADOR -> {
                    Text(stringResource(R.string.dp_gen_tipo), style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for ((g, nombre) in listOf(TipoGeneradorDisperso.POISSON_1D to R.string.dp_gen_poisson1d, TipoGeneradorDisperso.POISSON_2D to R.string.dp_gen_poisson2d, TipoGeneradorDisperso.CONV_DIFUSION to R.string.dp_gen_conv)) {
                            FilterChip(selected = e.generador == g, onClick = { onEntrada(e.copy(generador = g)) }, label = { Text(stringResource(nombre), fontSize = 12.sp) }, modifier = Modifier.testTag("dp_gen_${g.name.lowercase()}"))
                        }
                    }
                    CampoDp(stringResource(if (e.generador == TipoGeneradorDisperso.POISSON_2D) R.string.dp_tamano_2d else R.string.dp_tamano_1d), e.tamano, "dp_tamano", campoError(CampoDisperso.TAMANO)) { onEntrada(e.copy(tamano = it)) }
                    if (e.generador == TipoGeneradorDisperso.CONV_DIFUSION) CampoDp(stringResource(R.string.dp_peclet), e.peclet, "dp_peclet", campoError(CampoDisperso.PECLET)) { onEntrada(e.copy(peclet = it)) }
                }
                TipoEntradaDispersa.TRIDIAGONAL -> {
                    CampoDp(stringResource(R.string.dp_n), e.n, "dp_n", campoError(CampoDisperso.N)) { onEntrada(e.copy(n = it)) }
                    CampoDp(stringResource(R.string.dp_inferior), e.inferior, "dp_inferior", campoError(CampoDisperso.INFERIOR)) { onEntrada(e.copy(inferior = it)) }
                    CampoDp(stringResource(R.string.dp_diagonal), e.diagonal, "dp_diagonal", campoError(CampoDisperso.DIAGONAL)) { onEntrada(e.copy(diagonal = it)) }
                    CampoDp(stringResource(R.string.dp_superior), e.superior, "dp_superior", campoError(CampoDisperso.SUPERIOR)) { onEntrada(e.copy(superior = it)) }
                }
                TipoEntradaDispersa.COO -> {
                    Text(stringResource(R.string.dp_coo_ayuda), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    CampoDp(stringResource(R.string.dp_coo), e.coo, "dp_coo", campoError(CampoDisperso.COO), lineas = 5) { onEntrada(e.copy(coo = it)) }
                    CampoDp(stringResource(R.string.dp_coo_filas), e.cooFilas, "dp_coo_filas", campoError(CampoDisperso.COO_FILAS)) { onEntrada(e.copy(cooFilas = it)) }
                    CampoDp(stringResource(R.string.dp_coo_columnas), e.cooColumnas, "dp_coo_columnas", campoError(CampoDisperso.COO_COLUMNAS)) { onEntrada(e.copy(cooColumnas = it)) }
                }
                TipoEntradaDispersa.ARCHIVO -> {
                    Text(stringResource(R.string.dp_archivo_ayuda), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    val archivo = estado.archivo
                    if (archivo == null) {
                        Text(stringResource(R.string.dp_archivo_ninguno), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("dp_archivo_ninguno"))
                    } else {
                        Text(stringResource(R.string.dp_archivo_nombre, archivo.nombre), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("dp_archivo_nombre"))
                        es.rafael.calcnumerica.nativa.ui.matrices.ResumenMatrizLeida(archivo.vista, conEsquina = false, prefijo = "dp_archivo")
                    }
                    OutlinedButton(onClick = onElegirArchivo, modifier = Modifier.testTag("dp_archivo_elegir")) { Text(stringResource(R.string.dp_archivo_elegir)) }
                }
            }
            OutlinedButton(onClick = onExportarMtx, modifier = Modifier.testTag("dp_exportar_mtx")) { Text(stringResource(R.string.dp_exportar_mtx)) }
            avisoArchivo?.let { Text(it.replaceFirstChar { c -> c.uppercase() }, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("dp_aviso_archivo")) }
            val autovalores = op == MetodoId.SPARSE_EIGS
            // ---- el vector b (no lo usan los valores propios) ----
            if (!autovalores) {
            Text(stringResource(R.string.dp_b), style = MaterialTheme.typography.labelMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for ((o, nombre) in listOf(OrigenB.SOLUCION_UNOS to R.string.dp_b_solucion, OrigenB.UNOS to R.string.dp_b_unos, OrigenB.LISTA to R.string.dp_b_lista)) {
                    FilterChip(selected = e.origenB == o, onClick = { onEntrada(e.copy(origenB = o)) }, label = { Text(stringResource(nombre), fontSize = 12.sp) }, modifier = Modifier.testTag("dp_b_${o.name.lowercase()}"))
                }
            }
            if (e.origenB == OrigenB.SOLUCION_UNOS) Text(stringResource(R.string.dp_b_solucion_ayuda), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (e.origenB == OrigenB.LISTA) CampoDp(stringResource(R.string.dp_lista_b), e.listaB, "dp_lista_b", campoError(CampoDisperso.LISTA_B)) { onEntrada(e.copy(listaB = it)) }
            }
            TituloParte(ParteFormulario.METODO)
            Selector(stringResource(R.string.dp_metodo), op, METODOS_DISPERSOS_PUBLICOS, "dp_operacion", "dp_op") { onEntrada(e.copy(operacion = it)) }
            EnlaceFicha(op)
            if (comparaPrec) Selector(stringResource(R.string.dp_metodo_base), e.metodoBase, METODOS_BASE_DISPERSOS, "dp_metodo_base", "dp_base") { onEntrada(e.copy(metodoBase = it)) }
            if (autovalores) {
                Text(stringResource(R.string.dp_eigs_ayuda), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.testTag("dp_eigs_ayuda"))
                CampoDp(stringResource(R.string.dp_num_autovalores), e.numeroAutovalores, "dp_num_autovalores", campoError(CampoDisperso.NUM_AUTOVALORES)) { onEntrada(e.copy(numeroAutovalores = it)) }
                CampoDp(stringResource(R.string.dp_sigma), e.sigma, "dp_sigma", campoError(CampoDisperso.SIGMA)) { onEntrada(e.copy(sigma = it)) }
            }
            if (!comparaPrec && !autovalores) {
                Text(stringResource(R.string.dp_precond), style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (t in TipoPrecondicionador.entries) {
                        FilterChip(selected = e.precondicionador == t, onClick = { onEntrada(e.copy(precondicionador = t)) }, label = { Text(stringResource(t.nombreRes()), fontSize = 12.sp) }, modifier = Modifier.testTag("dp_prec_${t.name.lowercase()}"))
                    }
                }
            }
            val conReinicio = metodoEfectivo == MetodoId.SPARSE_GMRES || op == MetodoId.SPARSE_COMPARAR
            val resumen = resumenOpciones(
                *listOfNotNull(
                    stringResource(R.string.dp_tolerancia) to e.tolerancia, stringResource(R.string.dp_max_iter) to e.maxIteraciones,
                    if (conReinicio) stringResource(R.string.dp_reinicio) to e.reinicio else null,
                ).toTypedArray(),
            )
            if (!autovalores) OpcionesPlegables(resumen, abrir = error?.campo in setOf(CampoDisperso.TOLERANCIA, CampoDisperso.MAX_ITER, CampoDisperso.REINICIO)) {
                CampoDp(stringResource(R.string.dp_tolerancia), e.tolerancia, "dp_tolerancia", campoError(CampoDisperso.TOLERANCIA)) { onEntrada(e.copy(tolerancia = it)) }
                CampoDp(stringResource(R.string.dp_max_iter), e.maxIteraciones, "dp_max_iter", campoError(CampoDisperso.MAX_ITER)) { onEntrada(e.copy(maxIteraciones = it)) }
                if (metodoEfectivo == MetodoId.SPARSE_GMRES || op == MetodoId.SPARSE_COMPARAR) CampoDp(stringResource(R.string.dp_reinicio), e.reinicio, "dp_reinicio", campoError(CampoDisperso.REINICIO)) { onEntrada(e.copy(reinicio = it)) }
            }
            if (error != null) {
                Text(
                    if (error.linea != null) stringResource(R.string.dp_error_linea, error.linea, textoMotivo(error.motivo))
                    else stringResource(R.string.dp_error_campo, stringResource(error.campo.nombre), textoMotivo(error.motivo)),
                    color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("dp_error_entrada"),
                )
            }
        },
        resultado = {
            (estado.salida as? SalidaDispersa.Terminada)?.let { Resultados(it, guardar) }

        },
    )
}

@Composable
private fun CampoDp(etiqueta: String, valor: String, tag: String, error: ErrorEntradaDispersa?, lineas: Int = 1, alCambiar: (String) -> Unit) {
    CampoTexto(
        etiqueta = etiqueta, valor = valor, etiquetaTest = tag, mensajeError = error?.let { textoMotivo(it.motivo) }, etiquetaError = "${tag}_error", lineas = lineas, alCambiar = alCambiar,
    )
}

@Composable
private fun Selector(titulo: String, actual: MetodoId, opciones: List<MetodoId>, etiqueta: String, prefijo: String, alElegir: (MetodoId) -> Unit) {
    var abierto by remember { mutableStateOf(false) }
    Column {
        Text(titulo, style = MaterialTheme.typography.labelMedium)
        OutlinedButton(onClick = { abierto = true }, modifier = Modifier.fillMaxWidth().testTag(etiqueta)) { Text(stringResource(actual.nombreRes()) + "  ▾", maxLines = 1) }
        DropdownMenu(expanded = abierto, onDismissRequest = { abierto = false }) {
            for (m in opciones.delNivel()) DropdownMenuItem(text = { Text(stringResource(m.nombreRes())) }, onClick = { abierto = false; alElegir(m) }, modifier = Modifier.testTag("${prefijo}_${m.name.lowercase()}"))
        }
    }
}

@Composable
private fun Resultados(s: SalidaDispersa.Terminada, guardar: AccionGuardar?) {
    ResultadoModulo(s.resultado, s.duracionMs, sufijo = "_dp", guardar = guardar, resumirVectores = true, informe = DatosInforme(R.string.mod_algebra_dispersa, s.entrada?.paraInforme(textosRecursos()).orEmpty()), hayDetalles = true) {
        // tras probar los ejemplos: el tamaño, la memoria y el error conocido, en su recuadro con título (antes, texto suelto tras «Paso a paso»)
        if (s.info != null || s.errorConocido != null) SeccionResultado(stringResource(R.string.dp_seccion_matriz), Modifier.testTag("seccion_matriz_dp")) {
            s.info?.let { i ->
                val densidad = i.nnz.toDouble() / (i.filas.toDouble() * i.columnas)
                Text(
                    stringResource(R.string.dp_info, i.filas, i.columnas, i.nnz, "%.3g".formatearRaiz(densidad * 100).conSeparador(), i.celdas, "%.3g".formatearRaiz(i.filas.toDouble() * i.columnas).conSeparador()),
                    style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("dp_info"),
                )
            }
            s.errorConocido?.let { Text(stringResource(R.string.dp_error_conocido, cientifico(it)), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("dp_error_conocido")) }
        }
        val exito = s.resultado as? Resultado.Exito<ConSalidas>
        val comparacion = exito?.valor as? ComparacionDispersos
        if (comparacion != null) SeccionResultado(stringResource(R.string.dp_seccion_comparacion), Modifier.testTag("seccion_comparacion_dp")) { TablaDispersos(comparacion) }
    }
}

/** La tabla de comparación: una fila por combinación método·precondicionador con su residuo, iteraciones, productos A·v, tiempo y discrepancia; lo que no se aplica lleva su motivo. */
@Composable
fun TablaDispersos(c: ComparacionDispersos, modifier: Modifier = Modifier) {
    val filas = c.comparacion.filas
    Column(modifier.fillMaxWidth().testTag("dp_tabla")) {
        Row(Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.dp_tabla_fila), style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
            Text(stringResource(R.string.dp_tabla_residuo), style = MaterialTheme.typography.labelMedium)
        }
        for ((i, fila) in filas.withIndex()) {
            val color = Color(GraficosRaiz.COLORES_RAICES[i % GraficosRaiz.COLORES_RAICES.size])
            Column(Modifier.padding(top = 4.dp).testTag("dp_fila_${i + 1}")) {
                Row(Modifier.fillMaxWidth()) {
                    val etiqueta = stringResource(fila.metodo.nombreRes())
                    val prec = stringResource(c.precondicionadores[i].nombreRes())
                    Text(stringResource(if (fila === c.comparacion.referencia) R.string.dp_fila_referencia else R.string.dp_fila_etiqueta, etiqueta, prec), color = color, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    Text(if (fila.exito) cientifico(fila.residuo) else "—", style = EstiloNumerico.copy(fontSize = 12.sp))
                }
                if (fila.exito) {
                    Text(
                        stringResource(R.string.dp_tabla_detalle, fila.iteraciones.toString(), fila.evaluaciones.toString(), fila.tiempoMs, cientifico(fila.discrepancia)),
                        fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Text(stringResource(R.string.dp_tabla_no_aplica, fila.mensaje ?: ""), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Text(stringResource(R.string.dp_tabla_leyenda), style = MaterialTheme.typography.bodySmall, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp))
    }
}
