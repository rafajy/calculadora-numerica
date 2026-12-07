package es.rafael.calcnumerica.nativa.ui.interpolacion

import es.rafael.calcnumerica.nativa.plataforma.portapapeles
import es.rafael.calcnumerica.nativa.plataforma.DespachadorES
import es.rafael.calcnumerica.nativa.ui.componentes.resumenDe
import es.rafael.calcnumerica.nativa.ui.componentes.GraficaResultado
import es.rafael.calcnumerica.nativa.ui.componentes.ResultadoModulo
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.nativa.ui.componentes.EjemploUi
import es.rafael.calcnumerica.nativa.ui.componentes.PantallaModulo
import es.rafael.calcnumerica.nativa.ui.componentes.BotonAbrirEn
import es.rafael.calcnumerica.nativa.sesion.DestinoApertura
import es.rafael.calcnumerica.nativa.ui.componentes.EnlaceFicha
import es.rafael.calcnumerica.nativa.ui.componentes.SeccionResultado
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
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Traza
import es.rafael.calcnumerica.core.interp.Perdida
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
    RecordarFormulario(estado.entrada, Formularios.INTERPOLACION, viewModel, viewModel::cambiar) // vuelve tras un cierre de la app en segundo plano
    androidx.compose.runtime.LaunchedEffect(Unit) { viewModel.recibirMetodo() } // fase 29B: el método elegido en la búsqueda
    val contexto = LocalContext.current
    val resolver = contexto.contentResolver
    val ambito = rememberCoroutineScope()
    var csvLeido by remember { mutableStateOf<String?>(null) }
    var errorArchivo by remember { mutableStateOf<String?>(null) }
    val abrirCsv = rememberAbrirDocumento(arrayOf("text/csv", "text/comma-separated-values", "text/plain", "application/vnd.ms-excel", "*/*")) { uri ->
        if (uri != null) {
            ambito.launch {
                try {
                    csvLeido = withContext(DespachadorES) { Documentos.leerTexto(resolver, uri) }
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
        onEjemplo = viewModel::ejemploActual,
        guardar = AccionGuardar({ viewModel.nombreSugerido("interp") }, viewModel::guardarComoVariable),
        acciones = AccionesInterp(
            onImportarCsv = abrirCsv,
            nombreFuncion = { viewModel.nombreSugerido(if (it) "s" else "p") },
            onGuardarFuncion = viewModel::guardarComoFuncion,
            onCopiar = { texto -> portapapeles(contexto)?.setPrimaryClip(ClipData.newPlainText(etiquetaPortapapeles, texto)) },
        ),
        errorArchivo = errorArchivo,
        onVolver = onVolver,
        onEjemploDe = { viewModel.ejemplo(it) },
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
    /** Fase 29D: los ejemplos con nombre. */
    onEjemploDe: (EjemploInterpolacionNombrado) -> Unit = {},
) {
    val e = estado.entrada
    val error = estado.salida as? SalidaInterp.ErrorEntrada
    val hermite = e.metodo == MetodoId.INTERP_HERMITE
    val ajuste = e.metodo.esAjuste()
    val suavizado = e.metodo.esSuavizado()
    val pesos = ajuste && e.conPesos
    @Composable
    fun campo(etiqueta: Int, valor: String, tag: String, culpable: CampoInterp, ayuda: Int? = null, lineas: Int = 1, alCambiar: (String) -> Unit) {
        CampoTexto(
            etiqueta = stringResource(etiqueta), valor = valor, etiquetaTest = tag,
            mensajeError = error?.takeIf { it.campo == culpable }?.let { textoDelError(it) }, etiquetaError = "ip_error_entrada",
            ayuda = ayuda?.let { stringResource(it) }, lineas = lineas, alCambiar = alCambiar,
        )
    }
    PantallaModulo(
        titulo = stringResource(R.string.ip_titulo), etiquetaPantalla = "pantalla_interpolacion", prefijo = "ip", textoCalcular = stringResource(R.string.ip_calcular),
        onVolver = onVolver, onCalcular = onCalcular, calculando = estado.enCurso, onCancelar = onCancelar,
        resumen = resumenDe(e.puntos.lineSequence().take(3).joinToString("; "), e.modelo, stringResource(e.metodo.nombreRes())), claveResultado = (estado.salida as? SalidaInterp.Terminada)?.takeIf { it.resultado is Resultado.Exito },
        modifier = modifier, abrirFormulario = error != null,
        ejemplos = listOf(EjemploUi(stringResource(R.string.pm_ej_actual), "ip_ejemplo", stringResource(R.string.pm_ej_actual_qm)) { onEjemplo() }) + EjemploInterpolacionNombrado.entries.map { ej -> EjemploUi(stringResource(ej.nombre), "ip_ej_${ej.name.lowercase()}", stringResource(ej.queMuestra)) { onEjemploDe(ej) } },
        formulario = {
            TituloParte(ParteFormulario.PROBLEMA)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(selected = e.fuente == FuenteDatos.MANUAL, onClick = { onEntrada(e.copy(fuente = FuenteDatos.MANUAL)) }, label = { Text(stringResource(R.string.ip_fuente_manual), fontSize = 12.sp) }, modifier = Modifier.testTag("ip_fuente_manual"))
                FilterChip(selected = e.fuente == FuenteDatos.VARIABLE, onClick = { onEntrada(e.copy(fuente = FuenteDatos.VARIABLE)) }, label = { Text(stringResource(R.string.ip_fuente_variable), fontSize = 12.sp) }, modifier = Modifier.testTag("ip_fuente_variable"))
            }
            if (e.fuente == FuenteDatos.MANUAL) {
                val etiqueta = when { hermite -> R.string.ip_puntos_hermite; pesos -> R.string.ip_puntos_pesos; else -> R.string.ip_puntos }
                val ayuda = when { hermite -> R.string.ip_puntos_hermite_ayuda; pesos -> R.string.ip_puntos_pesos_ayuda; else -> R.string.ip_puntos_ayuda }
                campo(etiqueta, e.puntos, "ip_puntos", CampoInterp.PUNTOS, ayuda, lineas = 5) { onEntrada(e.copy(puntos = it)) }
            } else {
                val ayuda = when { hermite -> R.string.ip_variable_hermite_ayuda; pesos -> R.string.ip_variable_pesos_ayuda; else -> R.string.ip_variable_ayuda }
                campo(R.string.ip_variable, e.variable, "ip_variable", CampoInterp.VARIABLE, ayuda) { onEntrada(e.copy(variable = it)) }
            }
            if (acciones != null) {
                OutlinedButton(onClick = acciones.onImportarCsv, modifier = Modifier.fillMaxWidth().testTag("ip_importar_csv")) { Text(stringResource(R.string.ip_importar_csv), maxLines = 1) }
            }
            errorArchivo?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("ip_error_archivo")) }
            if (!suavizado) {
                campo(R.string.ip_evaluar, e.evaluar, "ip_evaluar", CampoInterp.EVALUAR, when { e.metodo == MetodoId.INTERP_SPLINE -> R.string.ip_evaluar_ayuda_spline; ajuste -> R.string.ip_evaluar_ayuda_ajuste; else -> R.string.ip_evaluar_ayuda }) { onEntrada(e.copy(evaluar = it)) }
            }
            TituloParte(ParteFormulario.METODO)
            SelectorMetodo(e.metodo) { onEntrada(e.copy(metodo = it)) }
            EnlaceFicha(e.metodo)
            Text(stringResource(ayudaDe(e.metodo)), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("ip_ayuda"))
            if (ajuste) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().toggleable(value = e.conPesos, role = Role.Checkbox, onValueChange = { onEntrada(e.copy(conPesos = it)) }).testTag("ip_con_pesos")) {
                    Checkbox(checked = e.conPesos, onCheckedChange = null)
                    Text(stringResource(R.string.ip_con_pesos), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 6.dp))
                }
                if (e.metodo == MetodoId.AJUSTE_BASES) {
                    campo(R.string.ip_bases, e.bases, "ip_bases", CampoInterp.BASES, R.string.ip_bases_ayuda, lineas = 4) { onEntrada(e.copy(bases = it)) }
                    Text(stringResource(R.string.ip_perdida_bases), style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(selected = !e.robusta, onClick = { onEntrada(e.copy(robusta = false)) }, label = { Text(stringResource(R.string.ip_perdida_cuadratica), fontSize = 12.sp) }, modifier = Modifier.testTag("ip_perdida_cuadratica"))
                        for (p in Perdida.entries) {
                            FilterChip(selected = e.robusta && e.perdida == p, onClick = { onEntrada(e.copy(robusta = true, perdida = p)) }, label = { Text(stringResource(if (p == Perdida.HUBER) R.string.ip_perdida_huber else R.string.ip_perdida_soft_l1), fontSize = 12.sp) }, modifier = Modifier.testTag("ip_perdida_${p.name.lowercase()}"))
                        }
                    }
                } else if (e.metodo == MetodoId.AJUSTE_NO_LINEAL) {
                    campo(R.string.ip_modelo, e.modelo, "ip_modelo", CampoInterp.MODELO, R.string.ip_modelo_ayuda) { onEntrada(e.copy(modelo = it)) }
                    campo(R.string.ip_parametros, e.parametros, "ip_parametros", CampoInterp.PARAMETROS, R.string.ip_parametros_ayuda) { onEntrada(e.copy(parametros = it)) }
                } else {
                    campo(R.string.ip_grado, e.grado, "ip_grado", CampoInterp.GRADO) { onEntrada(e.copy(grado = it)) }
                }
                if (e.metodo == MetodoId.AJUSTE_ROBUSTO) {
                    Text(stringResource(R.string.ip_perdida), style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (p in Perdida.entries) {
                            FilterChip(selected = e.perdida == p, onClick = { onEntrada(e.copy(perdida = p)) }, label = { Text(stringResource(if (p == Perdida.HUBER) R.string.ip_perdida_huber else R.string.ip_perdida_soft_l1), fontSize = 12.sp) }, modifier = Modifier.testTag("ip_perdida_${p.name.lowercase()}"))
                        }
                    }
                }
            }
            if (suavizado) {
                if (e.metodo == MetodoId.SUAVIZADO_SPLINE) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(selected = e.lambdaAuto, onClick = { onEntrada(e.copy(lambdaAuto = true)) }, label = { Text(stringResource(R.string.ip_lambda_gcv), fontSize = 12.sp) }, modifier = Modifier.testTag("ip_lambda_gcv"))
                        FilterChip(selected = !e.lambdaAuto, onClick = { onEntrada(e.copy(lambdaAuto = false)) }, label = { Text(stringResource(R.string.ip_lambda_manual), fontSize = 12.sp) }, modifier = Modifier.testTag("ip_lambda_manual"))
                    }
                    if (!e.lambdaAuto) campo(R.string.ip_lambda, e.lambda, "ip_lambda", CampoInterp.LAMBDA) { onEntrada(e.copy(lambda = it)) }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(Modifier.weight(1f)) { campo(R.string.ip_ventana, e.ventana, "ip_ventana", CampoInterp.VENTANA) { onEntrada(e.copy(ventana = it)) } }
                        if (e.metodo == MetodoId.SUAVIZADO_SAVITZKY_GOLAY) Column(Modifier.weight(1f)) { campo(R.string.ip_grado, e.grado, "ip_grado", CampoInterp.GRADO) { onEntrada(e.copy(grado = it)) } }
                    }
                }
            }
            if (ajuste && e.iterativo()) {
                OpcionesPlegables(
                    resumenOpciones(stringResource(R.string.ip_tolerancia) to e.tolerancia, stringResource(R.string.ip_iteraciones) to e.maxIteraciones),
                    abrir = error?.campo == CampoInterp.TOLERANCIA || error?.campo == CampoInterp.ITERACIONES,
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(Modifier.weight(1f)) { campo(R.string.ip_tolerancia, e.tolerancia, "ip_tolerancia", CampoInterp.TOLERANCIA) { onEntrada(e.copy(tolerancia = it)) } }
                        Column(Modifier.weight(1f)) { campo(R.string.ip_iteraciones, e.maxIteraciones, "ip_iteraciones", CampoInterp.ITERACIONES) { onEntrada(e.copy(maxIteraciones = it)) } }
                    }
                }
            }
        },
        resultado = {
            (estado.salida as? SalidaInterp.Terminada)?.let { Resultados(it, guardar, acciones) }

        },
    )
}

private fun ayudaDe(m: MetodoId): Int = when (m) {
    MetodoId.INTERP_NEWTON -> R.string.ip_ayuda_newton
    MetodoId.INTERP_LAGRANGE -> R.string.ip_ayuda_lagrange
    MetodoId.INTERP_HERMITE -> R.string.ip_ayuda_hermite
    MetodoId.AJUSTE_POLINOMICO -> R.string.ip_ayuda_polinomico
    MetodoId.AJUSTE_ROBUSTO -> R.string.ip_ayuda_robusto
    MetodoId.AJUSTE_NO_LINEAL -> R.string.ip_ayuda_no_lineal
    MetodoId.AJUSTE_BASES -> R.string.ip_ayuda_bases
    MetodoId.SUAVIZADO_MEDIA_MOVIL -> R.string.ip_ayuda_media_movil
    MetodoId.SUAVIZADO_SAVITZKY_GOLAY -> R.string.ip_ayuda_savitzky_golay
    MetodoId.SUAVIZADO_SPLINE -> R.string.ip_ayuda_spline_suavizado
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
    val pr = s.presentacion
    val tituloGrafica = when { pr?.esSuavizado == true -> R.string.ip_grafica_suavizado; pr?.parametros.isNullOrEmpty() -> R.string.ip_grafica; else -> R.string.ip_grafica_ajuste }
    val graficos = listOfNotNull(pr?.escena?.let { tituloGrafica to it }, pr?.escenaResiduos?.let { R.string.ip_grafica_residuos to it })
    val informe = DatosInforme(R.string.mod_interpolacion, s.entrada?.paraInforme(textosRecursos()).orEmpty(), graficos, pr?.formula.orEmpty())
    // sin presentación (un fallo), solo la tarjeta: el error y la mejor aproximación
    val p = s.presentacion ?: run {
        ResultadoModulo(s.resultado, s.duracionMs, sufijo = "_ip", guardar = guardar, resumirVectores = true, informe = informe)
        return
    }
    var guardandoFuncion by remember { mutableStateOf(false) }
    var copiado by remember(s) { mutableStateOf(false) }
        val graficasDetalles = buildList {
                p.escena?.let {
                    add(GraficaResultado(stringResource(tituloGrafica), "ip_grafica") { alto ->
         Column {
                        LinePlot(it, stringResource(R.string.rz_grafica_descripcion, stringResource(tituloGrafica)), Modifier.testTag("ip_grafica"), alto = alto)
                    }
        })
                }
                p.escenaResiduos?.let {
                    add(GraficaResultado(stringResource(R.string.ip_grafica_residuos), "ip_grafica_residuos") { alto ->
         Column {
                        LinePlot(it, stringResource(R.string.rz_grafica_descripcion, stringResource(R.string.ip_grafica_residuos)), Modifier.testTag("ip_grafica_residuos"), alto = alto)
                    }
        })
                }
    }
    ResultadoModulo(s.resultado, s.duracionMs, sufijo = "_ip", guardar = guardar, resumirVectores = true, informe = informe, hayDetalles = true, acciones = {
            if (p.esSuavizado) {
                p.estadisticos?.let { est ->
                    SeccionResultado(stringResource(R.string.ip_estadisticos_suavizado)) {
                        Text(est.conIndices(), style = EstiloNumerico.copy(fontSize = 13.sp), modifier = Modifier.testTag("ip_estadisticos"))
                        if (acciones != null) {
                            Button(onClick = { guardandoFuncion = true }, enabled = p.funcionSpline != null, modifier = Modifier.fillMaxWidth().testTag("ip_guardar_funcion")) { Text(stringResource(R.string.ip_guardar_funcion), maxLines = 2, fontSize = 13.sp) }
                            Text(stringResource(R.string.ip_suavizado_como_funcion), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (guardandoFuncion) {
                                DialogoGuardarVariable(sugerencia = remember { acciones.nombreFuncion(true) }, onGuardar = acciones.onGuardarFuncion, onCerrar = { guardandoFuncion = false })
                            }
                        }
                    }
                }
            } else SeccionResultado(stringResource(if (p.esSpline) R.string.ip_formula_tramos else R.string.ip_formula)) {
                Column(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).testTag("ip_formula")) {
                    for (linea in p.formula) Text(linea.conIndices(), style = EstiloNumerico.copy(fontSize = 13.sp))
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
                    // fase 28G: la función interpolada (o el spline) a Integrales, Raíces o Gráficos, sin guardarla antes
                    BotonAbrirEn(p.apertura, listOf(DestinoApertura.INTEGRALES, DestinoApertura.RAICES, DestinoApertura.GRAFICOS), stringResource(R.string.abrir_en_sin_funcion), "_ip", compacto = true)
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
            }
        }, graficas = graficasDetalles) {
        if (p.parametros.isNotEmpty()) {
            SeccionResultado(stringResource(R.string.ip_parametros_ajustados)) {
                Column(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).testTag("ip_parametros_ajustados")) {
                    for (linea in p.parametros) Text(linea.conIndices(), style = EstiloNumerico.copy(fontSize = 13.sp))
                }
                p.estadisticos?.let { Text(it.conIndices(), style = EstiloNumerico.copy(fontSize = 13.sp), modifier = Modifier.testTag("ip_estadisticos")) }
            }
        }
        p.tramos?.let { t ->
            SeccionResultado(stringResource(R.string.ip_tabla_tramos)) {
                TablaTraza(Traza(t.columnas, List(t.numFilas) { t.fila(it) }), primeraEntera = false, maxFilas = 60)
            }
        }
        p.tablaCoeficientes?.let { t ->
            SeccionResultado(stringResource(R.string.ip_tabla_coeficientes)) {
                TablaTraza(Traza(t.columnas, List(t.numFilas) { t.fila(it) }), Modifier.testTag("ip_tabla_coeficientes"), primeraEntera = true, maxFilas = 60)
            }
        }
        p.suavizado?.let { t ->
            SeccionResultado(stringResource(R.string.ip_tabla_suavizado)) {
                TablaTraza(Traza(t.columnas, List(t.numFilas) { t.fila(it) }), Modifier.testTag("ip_tabla_suavizado"), primeraEntera = false, maxFilas = 60, exportar = "suavizado.csv")
            }
        }
        p.residuos?.let { t ->
            SeccionResultado(stringResource(R.string.ip_tabla_residuos)) {
                TablaTraza(Traza(t.columnas, List(t.numFilas) { t.fila(it) }), Modifier.testTag("ip_tabla_residuos"), primeraEntera = false, maxFilas = 60)
            }
        }
    }
}

@Composable
private fun SelectorMetodo(metodo: MetodoId, onElegir: (MetodoId) -> Unit) {
    var abierto by remember { mutableStateOf(false) }
    Column {
        Text(stringResource(R.string.ip_metodo), style = MaterialTheme.typography.labelMedium)
        OutlinedButton(onClick = { abierto = true }, modifier = Modifier.fillMaxWidth().testTag("ip_metodo")) { Text(stringResource(metodo.nombreRes()) + "  ▾", maxLines = 1) }
        DropdownMenu(expanded = abierto, onDismissRequest = { abierto = false }) {
            var seccion = false
            for (m in METODOS_INTERPOLACION.delNivel()) {
                if (m.esSuavizado() && !seccion) {
                    seccion = true
                    HorizontalDivider()
                    Text(stringResource(R.string.ip_seccion_suavizado), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp).testTag("ip_seccion_suavizado"))
                }
                DropdownMenuItem(text = { Text(stringResource(m.nombreRes())) }, onClick = { abierto = false; onElegir(m) }, modifier = Modifier.testTag("ip_metodo_${m.name.lowercase()}"))
            }
        }
    }
}

