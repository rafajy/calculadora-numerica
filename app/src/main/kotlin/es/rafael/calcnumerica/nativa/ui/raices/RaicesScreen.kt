package es.rafael.calcnumerica.nativa.ui.raices

import es.rafael.calcnumerica.nativa.ui.componentes.BotonAbrirEn
import es.rafael.calcnumerica.nativa.sesion.DestinoApertura
import es.rafael.calcnumerica.nativa.sesion.Apertura
import androidx.compose.runtime.LaunchedEffect
import es.rafael.calcnumerica.nativa.ui.componentes.AyudaMetodo
import es.rafael.calcnumerica.nativa.ui.componentes.ProblemaAsistente
import es.rafael.calcnumerica.nativa.ui.componentes.tituloTraza
import es.rafael.calcnumerica.nativa.ui.componentes.SeccionResultado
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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import es.rafael.calcnumerica.core.common.Area
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.ParametroId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.roots.TipoConvergencia
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.ui.componentes.AccionGuardar
import es.rafael.calcnumerica.nativa.ui.componentes.CampoTexto
import es.rafael.calcnumerica.nativa.ui.componentes.ResultadoCard
import es.rafael.calcnumerica.nativa.ui.componentes.TablaTraza
import es.rafael.calcnumerica.nativa.ui.graficos.LinePlot
import es.rafael.calcnumerica.nativa.ui.nombreRes
import es.rafael.calcnumerica.nativa.ui.viewModelConSesion

/** Los métodos de raíces en el orden del menú: el automático primero (es el recomendado). */
internal val METODOS_RAICES: List<MetodoId> =
    listOf(MetodoId.RAICES_AUTOMATICO, MetodoId.TODAS_LAS_RAICES) +
        MetodoId.entries.filter { it.area == Area.ROOTS && it !in setOf(MetodoId.RAICES_AUTOMATICO, MetodoId.TODAS_LAS_RAICES, MetodoId.COMPARACION_RAICES, MetodoId.REGIONES_ATRACCION, MetodoId.SENSIBILIDAD_RAIZ) }

/** Módulo Raíces de f(x) = 0 (SPEC §4). */
@Composable
fun RaicesScreen(onVolver: () -> Unit, onLaboratorio: (() -> Unit)? = {}, viewModel: RaicesViewModel = viewModelConSesion { RaicesViewModel(it) }) {
    val estado by viewModel.estado.collectAsState()
    RecordarFormulario(estado.entrada, Formularios.RAICES, viewModel, viewModel::cambiar) // vuelve tras un cierre de la app en segundo plano
    LaunchedEffect(Unit) { viewModel.recibirApertura() } // fase 28G: lo que otro módulo dejó con «Abrir en…»
    RaicesContenido(
        estado = estado,
        onEntrada = viewModel::cambiar,
        onCalcular = viewModel::calcular,
        onCancelar = viewModel::cancelar,
        onEjemplo = viewModel::ejemplo,
        guardar = AccionGuardar(viewModel::nombreSugerido, viewModel::guardarComoVariable),
        onVolver = onVolver,
        onLaboratorio = onLaboratorio,
        asistente = viewModel::problemaAsistente,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RaicesContenido(
    estado: EstadoRaices,
    onEntrada: (EntradaRaices) -> Unit,
    onCalcular: () -> Unit,
    onCancelar: () -> Unit,
    onEjemplo: () -> Unit,
    guardar: AccionGuardar?,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier,
    /** Fase 21L: el problema escrito, para el asistente «¿qué método uso?» (`null`: sin asistente). */
    asistente: (() -> ProblemaAsistente)? = null,
    /** `null`: el nivel del proyecto no llega al laboratorio (Avanzado) y su botón no se muestra. */
    onLaboratorio: (() -> Unit)? = {},
) {
    val e = estado.entrada
    val usa = e.metodo.parametros
    val error = (estado.salida as? SalidaRaices.ErrorEntrada)
    Scaffold(
        modifier = modifier.testTag("pantalla_raices"),
        topBar = {
            CabeceraModulo(stringResource(R.string.rz_titulo), onVolver = onVolver, onCalcular = onCalcular, calculando = estado.enCurso)
        },
    ) { relleno ->
        Column(
            Modifier.fillMaxSize().padding(relleno).verticalScroll(rememberScrollState()).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TituloParte(ParteFormulario.PROBLEMA)
            Campo(
                etiqueta = stringResource(if (e.metodo == MetodoId.PUNTO_FIJO) R.string.rz_funcion_g else R.string.rz_funcion),
                valor = e.funcion, etiquetaTest = "rz_funcion", error = error?.takeIf { it.campo == CampoRaices.FUNCION },
                ayuda = stringResource(R.string.rz_funcion_ayuda),
            ) { onEntrada(e.copy(funcion = it)) }
            TituloParte(ParteFormulario.METODO)
            SelectorMetodo(e.metodo) { onEntrada(e.copy(metodo = it)) }
            AyudaMetodo(e.metodo, asistente) { onEntrada(e.copy(metodo = it)) }
            if (e.metodo == MetodoId.RAICES_AUTOMATICO) Text(stringResource(R.string.rz_ayuda_automatico), style = MaterialTheme.typography.bodySmall)
            if (e.metodo == MetodoId.PUNTO_FIJO) Text(stringResource(R.string.rz_ayuda_punto_fijo), style = MaterialTheme.typography.bodySmall)
            if (e.metodo == MetodoId.TODAS_LAS_RAICES) Text(stringResource(R.string.rz_ayuda_todas), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("rz_ayuda_todas"))

            val intervalo = ParametroId.INTERVALO in usa
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Campo(stringResource(R.string.rz_a), e.a, "rz_a", Modifier.weight(1f), habilitado = intervalo, motivoNo = R.string.rz_no_intervalo, error = error?.takeIf { it.campo == CampoRaices.A }) { onEntrada(e.copy(a = it)) }
                Campo(stringResource(R.string.rz_b), e.b, "rz_b", Modifier.weight(1f), habilitado = intervalo, motivoNo = R.string.rz_no_intervalo, error = error?.takeIf { it.campo == CampoRaices.B }) { onEntrada(e.copy(b = it)) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Campo(stringResource(R.string.rz_x0), e.x0, "rz_x0", Modifier.weight(1f), habilitado = ParametroId.PUNTO_INICIAL in usa, motivoNo = R.string.rz_no_x0, error = error?.takeIf { it.campo == CampoRaices.X0 }) { onEntrada(e.copy(x0 = it)) }
                Campo(stringResource(R.string.rz_x1), e.x1, "rz_x1", Modifier.weight(1f), habilitado = ParametroId.SEGUNDO_PUNTO in usa, motivoNo = R.string.rz_no_x1, error = error?.takeIf { it.campo == CampoRaices.X1 }) { onEntrada(e.copy(x1 = it)) }
            }
            Campo(stringResource(R.string.rz_derivada), e.derivada, "rz_derivada", habilitado = ParametroId.DERIVADA in usa, motivoNo = R.string.rz_no_derivada, error = error?.takeIf { it.campo == CampoRaices.DERIVADA }) { onEntrada(e.copy(derivada = it)) }
            Campo(stringResource(R.string.rz_segunda), e.segunda, "rz_segunda", habilitado = ParametroId.SEGUNDA_DERIVADA in usa, motivoNo = R.string.rz_no_segunda, error = error?.takeIf { it.campo == CampoRaices.SEGUNDA }) { onEntrada(e.copy(segunda = it)) }
            if (ParametroId.DERIVADA in usa || ParametroId.SEGUNDA_DERIVADA in usa) {
                es.rafael.calcnumerica.nativa.ui.componentes.SelectorDerivada(e.derivadaAutomatica, { onEntrada(e.copy(derivadaAutomatica = it)) })
            }
            Campo(stringResource(R.string.rz_multiplicidad), e.multiplicidad, "rz_multiplicidad", habilitado = ParametroId.MULTIPLICIDAD in usa, motivoNo = R.string.rz_no_multiplicidad, error = error?.takeIf { it.campo == CampoRaices.MULTIPLICIDAD }) { onEntrada(e.copy(multiplicidad = it)) }
            val resumen = resumenOpciones(stringResource(R.string.rz_tol_abs) to e.tolAbs, stringResource(R.string.rz_tol_rel) to e.tolRel, stringResource(R.string.rz_max_iter) to e.maxIter)
            OpcionesPlegables(resumen, abrir = error?.campo in setOf(CampoRaices.TOL_ABS, CampoRaices.TOL_REL, CampoRaices.MAX_ITER)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Campo(stringResource(R.string.rz_tol_abs), e.tolAbs, "rz_tol_abs", Modifier.weight(1f), error = error?.takeIf { it.campo == CampoRaices.TOL_ABS }) { onEntrada(e.copy(tolAbs = it)) }
                    Campo(stringResource(R.string.rz_tol_rel), e.tolRel, "rz_tol_rel", Modifier.weight(1f), error = error?.takeIf { it.campo == CampoRaices.TOL_REL }) { onEntrada(e.copy(tolRel = it)) }
                }
                Campo(stringResource(R.string.rz_max_iter), e.maxIter, "rz_max_iter", error = error?.takeIf { it.campo == CampoRaices.MAX_ITER }) { onEntrada(e.copy(maxIter = it)) }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onCalcular, enabled = !estado.enCurso, modifier = Modifier.weight(1f).testTag("rz_calcular")) { Text(stringResource(R.string.rz_calcular), maxLines = 1) }
                OutlinedButton(onClick = onEjemplo, modifier = Modifier.testTag("rz_ejemplo")) { Text(stringResource(R.string.rz_ejemplo)) }
            }
            if (onLaboratorio != null) OutlinedButton(onClick = onLaboratorio, modifier = Modifier.fillMaxWidth().testTag("rz_laboratorio")) { Text(stringResource(R.string.rz_laboratorio), maxLines = 2) }
            if (estado.enCurso) {
                LinearProgressIndicator(Modifier.fillMaxWidth().testTag("rz_progreso"))
                OutlinedButton(onClick = onCancelar, modifier = Modifier.fillMaxWidth().testTag("rz_cancelar")) { Text(stringResource(R.string.rz_cancelar)) }
            }
            when (val s = estado.salida) {
                SalidaRaices.Nada, is SalidaRaices.ErrorEntrada -> Unit
                is SalidaRaices.Terminada -> Resultados(s, guardar)
            }
        }
    }
}

@Composable
private fun Resultados(s: SalidaRaices.Terminada, guardar: AccionGuardar?) {
    val todas = s.metodo == MetodoId.TODAS_LAS_RAICES
    val ordenTexto = s.orden?.let { o ->
        val tipo = when (o.tipo) {
            TipoConvergencia.LINEAL -> R.string.rz_orden_lineal
            TipoConvergencia.SUPERLINEAL -> R.string.rz_orden_superlineal
            TipoConvergencia.CUADRATICA -> R.string.rz_orden_cuadratica
            TipoConvergencia.CUBICA_O_MAS -> R.string.rz_orden_cubica
            else -> R.string.rz_orden_no_converge
        }
        stringResource(R.string.rz_orden, o.orden.formatoOrden(), stringResource(tipo))
    }
    val graficos = listOfNotNull(s.graficoResiduo?.let { R.string.rz_grafica_residuo to it }, s.graficoFuncion?.let { (if (todas) R.string.rz_grafica_todas else R.string.rz_grafica_funcion) to it })
    val informe = DatosInforme(R.string.mod_raices, s.entrada?.paraInforme(textosRecursos()).orEmpty(), graficos, listOfNotNull(ordenTexto))
    ResultadoCard(s.resultado, s.duracionMs, sufijo = "_rz", guardar = guardar, informe = informe)
    // fase 28G: la función a Gráficos o a Integrales, con el intervalo de búsqueda
    s.entrada?.takeIf { it.funcion.isNotBlank() }?.let { en ->
        BotonAbrirEn(Apertura.Funcion(en.funcion, en.a.ifBlank { null }, en.b.ifBlank { null }), listOf(DestinoApertura.GRAFICOS, DestinoApertura.INTEGRALES), sufijo = "_rz")
    }
    ordenTexto?.let { Text(it, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("rz_orden")) }
    s.resultado.traza?.takeIf { it.filas.isNotEmpty() }?.let { traza ->
        SeccionResultado(tituloTraza(traza.filas.size, raices = todas)) {
            TablaTraza(traza)
            if (todas) Text(stringResource(R.string.rz_tipo_leyenda), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("rz_tipo_leyenda"))
        }
    }
    s.graficoResiduo?.let {
        SeccionResultado(stringResource(R.string.rz_grafica_residuo)) {
            LinePlot(it, stringResource(R.string.rz_grafica_descripcion, stringResource(R.string.rz_grafica_residuo)), Modifier.testTag("rz_grafica_residuo"))
        }
    }
    s.graficoFuncion?.let {
        val titulo = stringResource(if (todas) R.string.rz_grafica_todas else R.string.rz_grafica_funcion)
        SeccionResultado(titulo) {
            LinePlot(it, stringResource(R.string.rz_grafica_descripcion, titulo), Modifier.testTag("rz_grafica_funcion"))
        }
    }
    if (!todas && s.graficoResiduo == null && s.resultado is Resultado.Exito) Text(stringResource(R.string.rz_sin_grafica), style = MaterialTheme.typography.bodySmall)
}

/** El orden p con dos decimales y coma. */
internal fun Double?.formatoOrden(): String = if (this == null) "?" else "%.2f".format(java.util.Locale.forLanguageTag("es"), this)

@Composable
private fun SelectorMetodo(metodo: MetodoId, onElegir: (MetodoId) -> Unit) {
    var abierto by remember { mutableStateOf(false) }
    Column {
        OutlinedButton(onClick = { abierto = true }, modifier = Modifier.fillMaxWidth().testTag("rz_metodo")) { Text(stringResource(metodo.nombreRes()) + "  ▾", maxLines = 1) }
        DropdownMenu(expanded = abierto, onDismissRequest = { abierto = false }) {
            for (m in METODOS_RAICES.delNivel()) {
                DropdownMenuItem(
                    text = { Text(stringResource(m.nombreRes())) },
                    onClick = {
                        abierto = false
                        onElegir(m)
                    },
                    modifier = Modifier.testTag("rz_metodo_${m.name.lowercase()}"),
                )
            }
        }
    }
}

/** Un campo del formulario de Raíces: [CampoTexto] con el error de entrada que le toque. */
@Composable
private fun Campo(
    etiqueta: String,
    valor: String,
    etiquetaTest: String,
    modifier: Modifier = Modifier,
    habilitado: Boolean = true,
    motivoNo: Int? = null,
    error: SalidaRaices.ErrorEntrada? = null,
    ayuda: String? = null,
    alCambiar: (String) -> Unit,
) {
    CampoTexto(etiqueta, valor, etiquetaTest, modifier, habilitado, motivoNo?.let { stringResource(it) }, error?.let { textoDelError(it) }, "rz_error_entrada", ayuda, alCambiar = alCambiar)
}

@Composable
private fun textoDelError(e: SalidaRaices.ErrorEntrada): String {
    val motivo = when (val m = e.motivo) {
        Motivo.Falta -> stringResource(R.string.rz_falta)
        Motivo.NoEsNumero -> stringResource(R.string.rz_no_numero)
        Motivo.NoEsEntero -> stringResource(R.string.rz_no_entero)
        is Motivo.Texto -> m.mensaje
    }
    return stringResource(R.string.rz_error_campo, stringResource(e.campo.nombre), motivo)
}
