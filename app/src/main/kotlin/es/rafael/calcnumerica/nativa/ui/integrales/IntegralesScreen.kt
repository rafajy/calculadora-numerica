package es.rafael.calcnumerica.nativa.ui.integrales

import es.rafael.calcnumerica.nativa.plataforma.DespachadorES
import es.rafael.calcnumerica.nativa.ui.componentes.resumenDe
import es.rafael.calcnumerica.nativa.ui.componentes.GraficaResultado
import es.rafael.calcnumerica.nativa.ui.componentes.ResultadoModulo
import es.rafael.calcnumerica.nativa.ui.componentes.EjemploUi
import es.rafael.calcnumerica.nativa.ui.componentes.PantallaModulo
import es.rafael.calcnumerica.nativa.ui.componentes.BotonAbrirEn
import es.rafael.calcnumerica.nativa.sesion.DestinoApertura
import es.rafael.calcnumerica.nativa.sesion.Apertura
import androidx.compose.runtime.LaunchedEffect
import es.rafael.calcnumerica.nativa.ui.componentes.AyudaMetodo
import es.rafael.calcnumerica.nativa.ui.componentes.ProblemaAsistente
import es.rafael.calcnumerica.nativa.ui.componentes.SeccionResultado
import es.rafael.calcnumerica.nativa.ui.componentes.CabeceraModulo
import es.rafael.calcnumerica.nativa.ui.Formularios
import es.rafael.calcnumerica.nativa.ui.RecordarFormulario
import es.rafael.calcnumerica.nativa.ui.delNivel
import es.rafael.calcnumerica.nativa.ui.conIndices
import es.rafael.calcnumerica.nativa.ui.paraInforme
import es.rafael.calcnumerica.nativa.ui.componentes.textosRecursos
import es.rafael.calcnumerica.nativa.informes.DatosInforme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.ParametroId
import es.rafael.calcnumerica.core.quad.PesoGauss
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.csv.CsvEscritor
import es.rafael.calcnumerica.core.quad.Acumulada
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.plataforma.ArchivoNoLegible
import es.rafael.calcnumerica.nativa.plataforma.Documentos
import es.rafael.calcnumerica.nativa.plataforma.rememberCrearDocumento
import es.rafael.calcnumerica.nativa.ui.componentes.AccionGuardar
import es.rafael.calcnumerica.nativa.ui.csv.DialogoExportarCsv
import es.rafael.calcnumerica.nativa.ui.componentes.CampoTexto
import es.rafael.calcnumerica.nativa.ui.componentes.OpcionesPlegables
import es.rafael.calcnumerica.nativa.ui.componentes.ParteFormulario
import es.rafael.calcnumerica.nativa.ui.componentes.TituloParte
import es.rafael.calcnumerica.nativa.ui.componentes.resumenOpciones
import androidx.compose.ui.platform.LocalResources
import es.rafael.calcnumerica.nativa.ui.componentes.ResultadoCard
import es.rafael.calcnumerica.nativa.ui.componentes.TablaTraza
import es.rafael.calcnumerica.nativa.ui.graficos.LinePlot
import es.rafael.calcnumerica.nativa.ui.nombreRes
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
import es.rafael.calcnumerica.nativa.ui.viewModelConSesion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Módulo Integrales 1D (SPEC §6). */
@Composable
fun IntegralesScreen(onVolver: () -> Unit, viewModel: IntegralesViewModel = viewModelConSesion { IntegralesViewModel(it) }) {
    val estado by viewModel.estado.collectAsState()
    RecordarFormulario(estado.entrada, Formularios.INTEGRALES, viewModel, viewModel::cambiar) // vuelve tras un cierre de la app en segundo plano
    androidx.compose.runtime.LaunchedEffect(Unit) { viewModel.recibirMetodo() } // fase 29B: el método elegido en la búsqueda
    LaunchedEffect(Unit) { viewModel.recibirApertura() } // fase 28G: lo que otro módulo dejó con «Abrir en…»
    val resolver = LocalContext.current.contentResolver
    val ambito = rememberCoroutineScope()
    var exportando by remember { mutableStateOf(false) }
    var csvAEscribir by remember { mutableStateOf<String?>(null) }
    var errorArchivo by remember { mutableStateOf<String?>(null) }
    val crearCsv = rememberCrearDocumento("text/csv") { uri ->
        val texto = csvAEscribir
        csvAEscribir = null
        if (uri != null && texto != null) {
            ambito.launch {
                try {
                    withContext(DespachadorES) { Documentos.escribirTexto(resolver, uri, texto) }
                } catch (e: ArchivoNoLegible) {
                    errorArchivo = e.message
                }
            }
        }
    }
    IntegralesContenido(
        estado = estado,
        onEntrada = viewModel::cambiar,
        onCalcular = viewModel::calcular,
        onCancelar = viewModel::cancelar,
        onEjemplo = viewModel::ejemploActual,
        guardar = AccionGuardar(viewModel::nombreSugerido, viewModel::guardarComoVariable),
        onVolver = onVolver,
        onExportarCsv = { exportando = true },
        errorArchivo = errorArchivo,
        asistente = viewModel::problemaAsistente,
        vistaPrevia = viewModel::preparaVista,
        onEjemploDe = { viewModel.ejemplo(it) },
    )
    if (exportando) {
        val tabla = ((estado.salida as? SalidaInteg.Terminada)?.resultado as? Resultado.Exito<*>)?.valor?.let { (it as? Acumulada)?.salidas()?.get(1)?.valor }
        DialogoExportarCsv(
            onExportar = { opciones, bom ->
                val csv = tabla?.let { CsvEscritor.deValor(it, opciones, bom) }
                if (csv != null) {
                    csvAEscribir = csv
                    crearCsv("acumulada.csv")
                }
            },
            onCerrar = { exportando = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IntegralesContenido(
    estado: EstadoInteg,
    onEntrada: (EntradaInteg) -> Unit,
    onCalcular: () -> Unit,
    onCancelar: () -> Unit,
    onEjemplo: () -> Unit,
    guardar: AccionGuardar?,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier,
    /** Fase 21L: el problema escrito, para el asistente «¿qué método uso?» (`null`: sin asistente). */
    asistente: (() -> ProblemaAsistente)? = null,
    onExportarCsv: (() -> Unit)? = null,
    errorArchivo: String? = null,
    /** Fase 29D: los ejemplos con nombre. */
    onEjemploDe: (EjemploIntegralesNombrado) -> Unit = {},
    /** Fase 30D: prepara la minigráfica de f(x) de unos datos (`null`: sin minigráfica). */
    vistaPrevia: ((EntradaInteg) -> (() -> es.rafael.calcnumerica.core.plot.PlotScene)?)? = null,
) {
    val e = estado.entrada
    val usa = e.metodo.parametros
    val error = estado.salida as? SalidaInteg.ErrorEntrada
    @Composable
    fun campo(etiqueta: Int, valor: String, tag: String, culpable: CampoInteg, mod: Modifier = Modifier, habilitado: Boolean = true, motivoNo: Int? = null, ayuda: Int? = null, alCambiar: (String) -> Unit) {
        CampoTexto(
            etiqueta = stringResource(etiqueta), valor = valor, etiquetaTest = tag, modifier = mod, habilitado = habilitado, motivoNo = motivoNo?.let { stringResource(it) },
            mensajeError = error?.takeIf { it.campo == culpable }?.let { textoDelError(it) }, etiquetaError = "ig_error_entrada", ayuda = ayuda?.let { stringResource(it) }, alCambiar = alCambiar,
        )
    }
    val tolerancias = ParametroId.TOLERANCIA_RELATIVA in usa
    val esRegla = e.metodo in REGLAS_INTEGRACION
    val simple = esRegla && e.reglaSimple
    PantallaModulo(
        titulo = stringResource(R.string.ig_titulo), etiquetaPantalla = "pantalla_integrales", prefijo = "ig", textoCalcular = stringResource(R.string.ig_calcular),
        onVolver = onVolver, onCalcular = onCalcular, calculando = estado.enCurso, onCancelar = onCancelar,
        resumen = resumenDe(e.funcion, "[${e.a}, ${e.b}]", stringResource(e.metodo.nombreRes())), claveResultado = (estado.salida as? SalidaInteg.Terminada)?.takeIf { it.resultado is Resultado.Exito },
        modifier = modifier, abrirFormulario = error != null,
        ejemplos = listOf(EjemploUi(stringResource(R.string.pm_ej_actual), "ig_ejemplo", stringResource(R.string.pm_ej_actual_qm)) { onEjemplo() }) + EjemploIntegralesNombrado.entries.map { ej -> EjemploUi(stringResource(ej.nombre), "ig_ej_${ej.name.lowercase()}", stringResource(ej.queMuestra)) { onEjemploDe(ej) } },
        formulario = {
            // 1 · el problema: qué se integra y dónde
            TituloParte(ParteFormulario.PROBLEMA)
            val etiquetaFuncion = when (e.metodo) {
                MetodoId.INTEG_VALOR_PRINCIPAL -> R.string.ig_funcion_g
                MetodoId.INTEG_GAUSS_PESO -> R.string.ig_funcion_peso
                else -> R.string.ig_funcion
            }
            campo(etiquetaFuncion, e.funcion, "ig_funcion", CampoInteg.FUNCION, ayuda = R.string.ig_funcion_ayuda) { onEntrada(e.copy(funcion = it)) }
            if (vistaPrevia != null) es.rafael.calcnumerica.nativa.ui.componentes.MiniGrafica(stringResource(R.string.ig_minigrafica), "ig_minigrafica", e.funcion, e.a, e.b, e.metodo) { vistaPrevia(e) }
            if (ParametroId.INTERVALO in usa) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    campo(R.string.ig_a, e.a, "ig_a", CampoInteg.A, Modifier.weight(1f)) { onEntrada(e.copy(a = it)) }
                    campo(R.string.ig_b, e.b, "ig_b", CampoInteg.B, Modifier.weight(1f)) { onEntrada(e.copy(b = it)) }
                }
            } else {
                // fase 28B: el intervalo lo fija el peso
                Text(stringResource(R.string.ig_dominio_peso), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.testTag("ig_dominio_peso"))
            }
            // 2 · el método y lo que él necesita
            TituloParte(ParteFormulario.METODO)
            SelectorMetodo(e.metodo) { onEntrada(e.copy(metodo = it)) }
            AyudaMetodo(e.metodo, asistente) { onEntrada(e.copy(metodo = it)) }
            Text(stringResource(ayudaDe(e.metodo)).conIndices(), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("ig_ayuda"))
            if (esRegla) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = simple, onClick = { onEntrada(e.copy(reglaSimple = true)) }, label = { Text(stringResource(R.string.ig_regla_simple)) }, modifier = Modifier.testTag("ig_regla_simple"))
                    FilterChip(selected = !simple, onClick = { onEntrada(e.copy(reglaSimple = false)) }, label = { Text(stringResource(R.string.ig_regla_compuesta)) }, modifier = Modifier.testTag("ig_regla_compuesta"))
                }
                Text(stringResource(if (simple) R.string.ig_ayuda_regla_simple else R.string.ig_ayuda_regla_compuesta), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.testTag("ig_ayuda_regla"))
            }
            campo(
                if (e.metodo == MetodoId.INTEG_FILON) R.string.ig_n_filon else R.string.ig_n, e.n, "ig_n", CampoInteg.N,
                habilitado = ParametroId.NUM_SUBINTERVALOS in usa && !simple, motivoNo = if (simple) R.string.ig_no_n_simple else R.string.ig_no_n,
            ) { onEntrada(e.copy(n = it)) }
            campo(R.string.ig_omega, e.omega, "ig_omega", CampoInteg.OMEGA, habilitado = ParametroId.FRECUENCIA in usa, motivoNo = R.string.ig_no_omega) { onEntrada(e.copy(omega = it)) }
            if (ParametroId.TIPO_OSCILACION in usa) {
                Column {
                    Text(stringResource(R.string.ig_tipo), style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = e.seno, onClick = { onEntrada(e.copy(seno = true)) }, label = { Text(stringResource(R.string.ig_tipo_seno)) }, modifier = Modifier.testTag("ig_tipo_seno"))
                        FilterChip(selected = !e.seno, onClick = { onEntrada(e.copy(seno = false)) }, label = { Text(stringResource(R.string.ig_tipo_coseno)) }, modifier = Modifier.testTag("ig_tipo_coseno"))
                    }
                }
            } else {
                // fase 30D: plegado en «Otros datos», como los campos que no se usan
                es.rafael.calcnumerica.nativa.ui.componentes.DatoSinUsoEnFormulario(stringResource(R.string.ig_tipo), "ig_tipo", stringResource(R.string.ig_no_tipo))
            }
            campo(R.string.ig_singular, e.singular, "ig_singular", CampoInteg.SINGULAR, habilitado = ParametroId.PUNTO_SINGULAR in usa, motivoNo = R.string.ig_no_singular) { onEntrada(e.copy(singular = it)) }
            campo(R.string.ig_puntos_especiales, e.puntosEspeciales, "ig_puntos_especiales", CampoInteg.PUNTOS_ESPECIALES, habilitado = ParametroId.PUNTOS_ESPECIALES in usa, motivoNo = R.string.ig_no_puntos_especiales, ayuda = if (ParametroId.PUNTOS_ESPECIALES in usa) R.string.ig_ayuda_puntos_especiales else null) { onEntrada(e.copy(puntosEspeciales = it)) }
            campo(R.string.ig_puntos_salida, e.puntosSalida, "ig_puntos_salida", CampoInteg.PUNTOS_SALIDA, habilitado = ParametroId.NUM_PUNTOS_SALIDA in usa, motivoNo = R.string.ig_no_puntos_salida) { onEntrada(e.copy(puntosSalida = it)) }
            if (ParametroId.PESO_GAUSS in usa) {
                // fase 28B: el peso, sus exponentes y los nodos
                Column {
                    Text(stringResource(R.string.ig_peso), style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for ((p, texto) in listOf(PesoGauss.LAGUERRE to R.string.ig_peso_laguerre, PesoGauss.HERMITE to R.string.ig_peso_hermite, PesoGauss.JACOBI to R.string.ig_peso_jacobi)) {
                            FilterChip(selected = e.peso == p, onClick = { onEntrada(e.copy(peso = p)) }, label = { Text(stringResource(texto)) }, modifier = Modifier.testTag("ig_peso_${p.name.lowercase()}"))
                        }
                    }
                    Text(stringResource(pesoTexto(e.peso)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.testTag("ig_peso_formula"))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    campo(R.string.ig_alfa, e.alfa, "ig_alfa", CampoInteg.ALFA, Modifier.weight(1f), habilitado = e.peso != PesoGauss.HERMITE, motivoNo = R.string.ig_no_alfa) { onEntrada(e.copy(alfa = it)) }
                    campo(R.string.ig_beta, e.beta, "ig_beta", CampoInteg.BETA, Modifier.weight(1f), habilitado = e.peso == PesoGauss.JACOBI, motivoNo = R.string.ig_no_beta) { onEntrada(e.copy(beta = it)) }
                }
                campo(R.string.ig_nodos, e.nodos, "ig_nodos", CampoInteg.NODOS, ayuda = R.string.ig_ayuda_nodos) { onEntrada(e.copy(nodos = it)) }
            }
            if (ParametroId.NUM_MUESTRAS in usa) {
                // fase 19F: solo con Monte Carlo (en los demás métodos serían tres líneas «no se usa» más)
                campo(R.string.mc_muestras, e.muestras, "ig_muestras", CampoInteg.MUESTRAS, ayuda = R.string.mc_ayuda_muestras) { onEntrada(e.copy(muestras = it)) }
                SelectorMuestreo(e.halton, "ig") { onEntrada(e.copy(halton = it)) }
                campo(R.string.mc_semilla, e.semilla, "ig_semilla", CampoInteg.SEMILLA, habilitado = !e.halton, motivoNo = R.string.mc_no_semilla) { onEntrada(e.copy(semilla = it)) }
            }
            // 3 · opciones finas, plegadas
            val textos = LocalResources.current
            val resumen = resumenOpciones(
                *listOfNotNull(
                    if (tolerancias) textos.getString(R.string.rz_tol_abs) to e.tolAbs else null,
                    if (tolerancias) textos.getString(R.string.rz_tol_rel) to e.tolRel else null,
                    if (ParametroId.MAX_SUBDIVISIONES in usa) textos.getString(R.string.ig_max_sub) to e.maxSubdivisiones else null,
                    if (ParametroId.NIVELES_RICHARDSON in usa) textos.getString(R.string.ig_niveles) to e.niveles else null,
                ).toTypedArray(),
            ).ifEmpty { stringResource(R.string.form_sin_opciones) }
            val culpableEnOpciones = error?.campo in setOf(CampoInteg.TOL_ABS, CampoInteg.TOL_REL, CampoInteg.MAX_SUB, CampoInteg.NIVELES)
            OpcionesPlegables(resumen, abrir = culpableEnOpciones) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    campo(R.string.rz_tol_abs, e.tolAbs, "ig_tol_abs", CampoInteg.TOL_ABS, Modifier.weight(1f), habilitado = tolerancias, motivoNo = R.string.ig_no_tol) { onEntrada(e.copy(tolAbs = it)) }
                    campo(R.string.rz_tol_rel, e.tolRel, "ig_tol_rel", CampoInteg.TOL_REL, Modifier.weight(1f), habilitado = tolerancias, motivoNo = R.string.ig_no_tol) { onEntrada(e.copy(tolRel = it)) }
                }
                campo(R.string.ig_max_sub, e.maxSubdivisiones, "ig_max_sub", CampoInteg.MAX_SUB, habilitado = ParametroId.MAX_SUBDIVISIONES in usa, motivoNo = R.string.ig_no_max_sub) { onEntrada(e.copy(maxSubdivisiones = it)) }
                campo(R.string.ig_niveles, e.niveles, "ig_niveles", CampoInteg.NIVELES, habilitado = ParametroId.NIVELES_RICHARDSON in usa, motivoNo = R.string.ig_no_niveles) { onEntrada(e.copy(niveles = it)) }
            }
        },
        resultado = {
            errorArchivo?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("ig_error_archivo")) }
            (estado.salida as? SalidaInteg.Terminada)?.let { Resultados(it, guardar, onExportarCsv) }

        },
    )
}

private fun ayudaDe(m: MetodoId): Int = when (m) {
    MetodoId.INTEG_RECT_IZQUIERDO, MetodoId.INTEG_RECT_DERECHO -> R.string.ig_ayuda_rectangulo
    MetodoId.INTEG_PUNTO_MEDIO -> R.string.ig_ayuda_punto_medio
    MetodoId.INTEG_TRAPECIO -> R.string.ig_ayuda_trapecio
    MetodoId.INTEG_SIMPSON_13 -> R.string.ig_ayuda_simpson_13
    MetodoId.INTEG_SIMPSON_38 -> R.string.ig_ayuda_simpson_38
    MetodoId.INTEG_GAUSS_LEGENDRE5 -> R.string.ig_ayuda_gauss_legendre
    MetodoId.INTEG_SIMPSON_ADAPTATIVO -> R.string.ig_ayuda_simpson_adaptativo
    MetodoId.INTEG_ROMBERG -> R.string.ig_ayuda_romberg
    MetodoId.INTEG_GK_ADAPTATIVO -> R.string.ig_ayuda_gk_adaptativo
    MetodoId.INTEG_TANH_SINH -> R.string.ig_ayuda_tanh_sinh
    MetodoId.INTEG_INFINITOS -> R.string.ig_ayuda_infinitos
    MetodoId.INTEG_FILON -> R.string.ig_ayuda_filon
    MetodoId.INTEG_VALOR_PRINCIPAL -> R.string.ig_ayuda_valor_principal
    MetodoId.INTEG_ACUMULADA -> R.string.ig_ayuda_acumulada
    MetodoId.INTEG_MONTE_CARLO -> R.string.ig_ayuda_monte_carlo
    MetodoId.INTEG_GAUSS_PESO -> R.string.ig_ayuda_gauss_peso
    MetodoId.INTEG_OSCILATORIA_INFINITA -> R.string.ig_ayuda_oscilatoria
    else -> R.string.ig_ayuda_gk_global
}

private fun pesoTexto(p: PesoGauss): Int = when (p) {
    PesoGauss.LAGUERRE -> R.string.ig_peso_formula_laguerre
    PesoGauss.HERMITE -> R.string.ig_peso_formula_hermite
    PesoGauss.JACOBI -> R.string.ig_peso_formula_jacobi
}

@Composable
private fun textoDelError(e: SalidaInteg.ErrorEntrada): String {
    val motivo = when (val m = e.motivo) {
        Motivo.Falta -> stringResource(R.string.rz_falta)
        Motivo.NoEsNumero -> stringResource(R.string.rz_no_numero)
        Motivo.NoEsEntero -> stringResource(R.string.rz_no_entero)
        is Motivo.Texto -> m.mensaje
    }
    return stringResource(R.string.rz_error_campo, stringResource(e.campo.nombre), motivo)
}

@Composable
private fun Resultados(s: SalidaInteg.Terminada, guardar: AccionGuardar?, onExportarCsv: (() -> Unit)?) {
    val informe = DatosInforme(R.string.mod_integrales, s.entrada?.paraInforme(textosRecursos()).orEmpty(), s.graficos.map { it.titulo to it.escena })
    // A-012: en Integrales la gráfica (la función y su partición) es lo principal tras la cifra: antes que las acciones
    ResultadoModulo(s.resultado, s.duracionMs, sufijo = "_ig", graficaPrincipal = true, guardar = guardar, informe = informe, graficas = s.graficos.map { g -> GraficaResultado(stringResource(g.titulo), g.etiqueta) { alto -> LinePlot(g.escena, stringResource(R.string.rz_grafica_descripcion, stringResource(g.titulo)), Modifier.testTag(g.etiqueta), alto = alto) } }, hayDetalles = true, acciones = {
            // fase 28G: el integrando a Gráficos o a Raíces, con [a, b] si los dos son finitos
            s.entrada?.takeIf { it.funcion.isNotBlank() }?.let { en ->
                val finito = ParametroId.INTERVALO in en.metodo.parametros && InterpreteInteg.limiteInfinito(en.a) == null && InterpreteInteg.limiteInfinito(en.b) == null
                BotonAbrirEn(
                    Apertura.Funcion(en.funcion, en.a.takeIf { finito && it.isNotBlank() }, en.b.takeIf { finito && it.isNotBlank() }),
                    listOf(DestinoApertura.GRAFICOS, DestinoApertura.RAICES), sufijo = "_ig", compacto = true,
                )
            }
        }) {
        if (onExportarCsv != null && s.metodo == MetodoId.INTEG_ACUMULADA && s.resultado is Resultado.Exito) {
            OutlinedButton(onClick = onExportarCsv, modifier = Modifier.fillMaxWidth().testTag("ig_exportar_csv")) { Text(stringResource(R.string.ig_exportar_csv)) }
        }
        s.resultado.traza?.takeIf { it.filas.isNotEmpty() }?.let { traza ->
            val enteros = traza.columnas.firstOrNull().let { it == "n" || it == "k" || it == "subdivisión" || it == "nivel" || it == "subintervalos" || it == "muestras" }
            val porTramos = traza.columnas.size == 5 && traza.columnas[0] == "a" && traza.columnas[4] == "evaluaciones" // los tramos de los puntos especiales
            SeccionResultado(stringResource(if (porTramos) R.string.ig_tabla_tramos else tituloTabla(s.metodo))) {
                TablaTraza(traza, primeraEntera = enteros, maxFilas = 60)
            }
        }
    }
}

private fun tituloTabla(m: MetodoId): Int = when (m) {
    MetodoId.INTEG_ROMBERG -> R.string.ig_tabla_romberg
    MetodoId.INTEG_GK_GLOBAL -> R.string.ig_tabla_global
    MetodoId.INTEG_SIMPSON_ADAPTATIVO, MetodoId.INTEG_GK_ADAPTATIVO -> R.string.ig_tabla_particion
    MetodoId.INTEG_TANH_SINH -> R.string.ig_tabla_tanh
    MetodoId.INTEG_INFINITOS -> R.string.ig_tabla_global
    MetodoId.INTEG_FILON -> R.string.ig_tabla_filon
    MetodoId.INTEG_VALOR_PRINCIPAL -> R.string.ig_tabla_particion
    MetodoId.INTEG_ACUMULADA -> R.string.ig_tabla_acumulada
    MetodoId.INTEG_MONTE_CARLO -> R.string.mc_tabla
    MetodoId.INTEG_GAUSS_PESO -> R.string.ig_tabla_gauss_peso
    MetodoId.INTEG_OSCILATORIA_INFINITA -> R.string.ig_tabla_oscilatoria
    else -> R.string.ig_tabla_convergencia
}

@Composable
private fun SelectorMetodo(metodo: MetodoId, onElegir: (MetodoId) -> Unit) {
    var abierto by remember { mutableStateOf(false) }
    Column {
        OutlinedButton(onClick = { abierto = true }, modifier = Modifier.fillMaxWidth().testTag("ig_metodo")) { Text(stringResource(metodo.nombreRes()) + "  ▾", maxLines = 1) }
        DropdownMenu(expanded = abierto, onDismissRequest = { abierto = false }) {
            // por grupos (fase 16D): las reglas, que se usan simples o compuestas; los adaptativos; los casos especiales
            val visibles = METODOS_INTEGRACION.delNivel()
            for (g in GrupoInteg.entries) {
                val delGrupo = visibles.filter { grupoDe(it) == g }.sortedBy { if (g == GrupoInteg.REGLAS) ORDEN_REGLAS.indexOf(it) else 0 }
                if (delGrupo.isEmpty()) continue
                Text(stringResource(g.titulo), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp).testTag("ig_grupo_${g.name.lowercase()}"))
                for (m in delGrupo) {
                    DropdownMenuItem(text = { Text(stringResource(m.nombreRes())) }, onClick = { abierto = false; onElegir(m) }, modifier = Modifier.testTag("ig_metodo_${m.name.lowercase()}"))
                }
            }
        }
    }
}

/** Las reglas de la más sencilla a la más precisa. */
private val ORDEN_REGLAS = listOf(
    MetodoId.INTEG_RECT_IZQUIERDO, MetodoId.INTEG_RECT_DERECHO, MetodoId.INTEG_PUNTO_MEDIO, MetodoId.INTEG_TRAPECIO,
    MetodoId.INTEG_SIMPSON_13, MetodoId.INTEG_SIMPSON_38, MetodoId.INTEG_GAUSS_LEGENDRE5,
)

/** Puntos pseudoaleatorios (con semilla) o de Halton (fase 19F): lo comparten Integrales 1D e Integrales múltiples ([prefijo] de las etiquetas de prueba). */
@Composable
internal fun SelectorMuestreo(halton: Boolean, prefijo: String, onElegir: (Boolean) -> Unit) {
    Column {
        Text(stringResource(R.string.mc_muestreo), style = MaterialTheme.typography.labelMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = !halton, onClick = { onElegir(false) }, label = { Text(stringResource(R.string.mc_aleatorio)) }, modifier = Modifier.testTag("${prefijo}_mc_aleatorio"))
            FilterChip(selected = halton, onClick = { onElegir(true) }, label = { Text(stringResource(R.string.mc_halton)) }, modifier = Modifier.testTag("${prefijo}_mc_halton"))
        }
        Text(stringResource(if (halton) R.string.mc_ayuda_halton else R.string.mc_ayuda_aleatorio), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
