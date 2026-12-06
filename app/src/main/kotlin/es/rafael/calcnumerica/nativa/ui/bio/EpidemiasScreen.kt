package es.rafael.calcnumerica.nativa.ui.bio

import es.rafael.calcnumerica.nativa.ui.componentes.resumenDe
import es.rafael.calcnumerica.nativa.ui.componentes.GraficaResultado
import es.rafael.calcnumerica.nativa.ui.componentes.ResultadoModulo
import es.rafael.calcnumerica.nativa.ui.componentes.EjemploUi
import es.rafael.calcnumerica.nativa.ui.componentes.PantallaModulo
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import es.rafael.calcnumerica.core.bio.EpidemiaEstocastica
import es.rafael.calcnumerica.core.bio.MedidaEpidemia
import es.rafael.calcnumerica.core.bio.ModeloEpidemia
import es.rafael.calcnumerica.core.bio.SimulacionEpidemia
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Sensibilidad
import es.rafael.calcnumerica.core.plot.Graficos2D
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.informes.DatosInforme
import es.rafael.calcnumerica.nativa.ui.Formularios
import es.rafael.calcnumerica.nativa.ui.RecordarFormulario
import es.rafael.calcnumerica.nativa.ui.componentes.AccionGuardar
import es.rafael.calcnumerica.nativa.ui.componentes.CabeceraModulo
import es.rafael.calcnumerica.nativa.ui.componentes.CampoTexto
import es.rafael.calcnumerica.nativa.ui.componentes.EnlaceFicha
import es.rafael.calcnumerica.nativa.ui.componentes.ParteFormulario
import es.rafael.calcnumerica.nativa.ui.componentes.ResultadoCard
import es.rafael.calcnumerica.nativa.ui.componentes.SeccionEjemplos
import es.rafael.calcnumerica.nativa.ui.componentes.SeccionResultado
import es.rafael.calcnumerica.nativa.ui.componentes.TablaTraza
import es.rafael.calcnumerica.nativa.ui.componentes.TituloParte
import es.rafael.calcnumerica.nativa.ui.componentes.cifras
import es.rafael.calcnumerica.nativa.ui.componentes.textosRecursos
import es.rafael.calcnumerica.nativa.ui.graficos.LinePlot
import es.rafael.calcnumerica.nativa.ui.nombreRes
import es.rafael.calcnumerica.nativa.ui.paraInforme
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
import es.rafael.calcnumerica.nativa.ui.viewModelConSesion

/** Módulo «Epidemias» (fase 24F, nivel Intermedio). */
@Composable
fun EpidemiasScreen(onVolver: () -> Unit, viewModel: EpidemiasViewModel = viewModelConSesion { EpidemiasViewModel(it) }) {
    val estado by viewModel.estado.collectAsState()
    RecordarFormulario(estado.entrada, Formularios.EPIDEMIAS, viewModel, viewModel::cambiar)
    EpidemiasContenido(estado, viewModel::cambiar, viewModel::modelo, viewModel::vital, viewModel::calcular, viewModel::cancelar, viewModel::ejemplo, AccionGuardar(viewModel::nombreSugerido, viewModel::guardarComoVariable), onVolver)
}

private fun nombreMedida(m: MedidaEpidemia): Int = when (m) {
    MedidaEpidemia.PICO -> R.string.ep_medida_pico
    MedidaEpidemia.T_PICO -> R.string.ep_medida_t_pico
    MedidaEpidemia.TAMANO_FINAL -> R.string.ep_medida_tamano
}

private fun formulaR0(m: ModeloEpidemia?): Int = when (m) {
    ModeloEpidemia.SEIR -> R.string.ep_r0_seir
    ModeloEpidemia.SIRD -> R.string.ep_r0_sird
    else -> R.string.ep_r0_sir
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EpidemiasContenido(
    estado: EstadoEpidemias,
    onEntrada: (EntradaEpidemia) -> Unit,
    onModelo: (TipoModeloEpi) -> Unit,
    onVital: (Boolean) -> Unit,
    onCalcular: () -> Unit,
    onCancelar: () -> Unit,
    onEjemplo: (EjemploEpi) -> Unit,
    guardar: AccionGuardar?,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val e = estado.entrada
    val error = estado.salida as? SalidaEpi.ErrorEntrada
    @Composable
    fun campo(etiqueta: Int, valor: String, tag: String, culpable: CampoEpi, mod: Modifier = Modifier, ayuda: Int? = null, lineas: Int = 1, alCambiar: (String) -> Unit) {
        CampoTexto(
            etiqueta = stringResource(etiqueta), valor = valor, etiquetaTest = tag, modifier = mod,
            mensajeError = error?.takeIf { it.campo == culpable }?.let { textoDelError(it) }, etiquetaError = "ep_error_entrada",
            ayuda = ayuda?.let { stringResource(it) }, lineas = lineas, alCambiar = alCambiar,
        )
    }
    val estocastico = e.operacion == MetodoId.REAC_GILLESPIE || e.operacion == MetodoId.REAC_TAU_LEAPING
    PantallaModulo(
        titulo = stringResource(R.string.mod_epidemias), etiquetaPantalla = "pantalla_epidemias", prefijo = "ep", textoCalcular = stringResource(R.string.ep_calcular),
        onVolver = onVolver, onCalcular = onCalcular, calculando = estado.enCurso, onCancelar = onCancelar,
        resumen = resumenDe(e.parametros, e.n, e.iniciales), claveResultado = (estado.salida as? SalidaEpi.Terminada)?.takeIf { it.resultado is Resultado.Exito },
        modifier = modifier, abrirFormulario = error != null, usaAngulos = false,
        ejemplos = EjemploEpi.entries.map { ej -> EjemploUi(stringResource(ej.nombre), "ep_ej_${ej.name.lowercase()}", stringResource(ej.queMuestra)) { onEjemplo(ej) } },
        formulario = {
            Text(stringResource(R.string.ep_aviso), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("ep_aviso"))
            Text(stringResource(R.string.ep_ayuda), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("ep_ayuda"))
            TituloParte(ParteFormulario.PROBLEMA)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("ep_modelos")) {
                for (t in TipoModeloEpi.entries) FilterChip(selected = e.tipo == t, onClick = { onModelo(t) }, label = { Text(stringResource(t.nombre), fontSize = 12.sp, maxLines = 1) }, modifier = Modifier.testTag("ep_modelo_${t.name.lowercase()}"))
            }
            if (e.tipo == TipoModeloEpi.ESCRITO) {
                campo(R.string.ep_reacciones, e.reacciones, "ep_reacciones", CampoEpi.REACCIONES, ayuda = R.string.ep_reacciones_ayuda, lineas = 4) { onEntrada(e.copy(reacciones = it)) }
            } else {
                FilterChip(selected = e.vital, onClick = { onVital(!e.vital) }, label = { Text(stringResource(R.string.ep_vital), fontSize = 12.sp) }, modifier = Modifier.testTag("ep_vital"))
            }
            campo(R.string.ep_parametros, e.parametros, "ep_parametros", CampoEpi.PARAMETROS, ayuda = if (e.tipo == TipoModeloEpi.ESCRITO) null else R.string.ep_parametros_ayuda, lineas = 2) { onEntrada(e.copy(parametros = it)) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                campo(R.string.ep_n, e.n, "ep_n", CampoEpi.N, Modifier.weight(1f)) { onEntrada(e.copy(n = it)) }
                campo(R.string.ep_t1, e.t1, "ep_t1", CampoEpi.T1, Modifier.weight(1f)) { onEntrada(e.copy(t1 = it)) }
            }
            campo(R.string.ep_iniciales, e.iniciales, "ep_iniciales", CampoEpi.INICIALES, ayuda = R.string.ep_iniciales_ayuda) { onEntrada(e.copy(iniciales = it)) }
            if (e.tipo != TipoModeloEpi.ESCRITO) campo(R.string.ep_intervenciones, e.intervenciones, "ep_intervenciones", CampoEpi.INTERVENCIONES, ayuda = R.string.ep_intervenciones_ayuda, lineas = 2) { onEntrada(e.copy(intervenciones = it)) }
            TituloParte(ParteFormulario.METODO)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("ep_operaciones")) {
                for (m in OPERACIONES_EPIDEMIAS) FilterChip(selected = e.operacion == m, onClick = { onEntrada(e.copy(operacion = m)) }, label = { Text(stringResource(m.nombreRes()), fontSize = 12.sp, maxLines = 1) }, modifier = Modifier.testTag("ep_op_${m.name.lowercase()}"))
            }
            EnlaceFicha(e.operacion)
            if (estocastico) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    campo(R.string.ep_realizaciones, e.realizaciones, "ep_realizaciones", CampoEpi.REALIZACIONES, Modifier.weight(1f)) { onEntrada(e.copy(realizaciones = it)) }
                    campo(R.string.ep_semilla, e.semilla, "ep_semilla", CampoEpi.SEMILLA, Modifier.weight(1f)) { onEntrada(e.copy(semilla = it)) }
                }
                Text(stringResource(R.string.ep_estocastico_ayuda), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (e.operacion == MetodoId.BIO_EPIDEMIA_BARRIDO) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    campo(R.string.ep_parametro_barrido, e.parametroBarrido, "ep_parametro_barrido", CampoEpi.PARAMETRO_BARRIDO, Modifier.weight(1f)) { onEntrada(e.copy(parametroBarrido = it)) }
                    campo(R.string.ep_puntos, e.puntos, "ep_puntos", CampoEpi.PUNTOS, Modifier.weight(1f)) { onEntrada(e.copy(puntos = it)) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    campo(R.string.ep_desde, e.desde, "ep_desde", CampoEpi.DESDE, Modifier.weight(1f)) { onEntrada(e.copy(desde = it)) }
                    campo(R.string.ep_hasta, e.hasta, "ep_hasta", CampoEpi.HASTA, Modifier.weight(1f)) { onEntrada(e.copy(hasta = it)) }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("ep_medidas")) {
                    for (m in MedidaEpidemia.entries) FilterChip(selected = e.medida == m, onClick = { onEntrada(e.copy(medida = m)) }, label = { Text(stringResource(nombreMedida(m)), fontSize = 12.sp, maxLines = 1) }, modifier = Modifier.testTag("ep_medida_${m.name.lowercase()}"))
                }
            }
        },
        resultado = {
            (estado.salida as? SalidaEpi.Terminada)?.let { Resultados(it, guardar) }

        },
    )
}

@Composable
private fun textoDelError(e: SalidaEpi.ErrorEntrada): String {
    val motivo = when (val m = e.motivo) {
        Motivo.Falta -> stringResource(R.string.rz_falta)
        Motivo.NoEsNumero -> stringResource(R.string.rz_no_numero)
        Motivo.NoEsEntero -> stringResource(R.string.rz_no_entero)
        is Motivo.Texto -> m.mensaje
    }
    return stringResource(R.string.rz_error_campo, stringResource(e.campo.nombre), motivo)
}

private fun pc(x: Double) = (x * 100).cifras()

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Resultados(s: SalidaEpi.Terminada, guardar: AccionGuardar?) {
    val p = s.presentacion
    val graficas = listOfNotNull(p?.principal?.let { R.string.ep_grafica_principal to it }, p?.incidencia?.let { R.string.ep_grafica_incidencia to it }, p?.rt?.let { R.string.ep_grafica_rt to it }, p?.susceptibles?.let { R.string.ep_grafica_susceptibles to it })
    val informe = DatosInforme(R.string.mod_epidemias, s.entrada?.paraInforme(textosRecursos()).orEmpty(), graficas)
    val v0 = (s.resultado as? Resultado.Exito)?.valor
    // corrección tras la 30E: las gráficas en el carrusel común (o una debajo de otra, según Ajustes), como en los demás módulos
    @Composable
    fun grafica(titulo: Int, tag: String, esc: es.rafael.calcnumerica.core.plot.PlotScene?, leyenda: @Composable () -> Unit = {}): GraficaResultado? {
        esc ?: return null
        val nombre = stringResource(titulo)
        return GraficaResultado(nombre, tag) { alto ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                leyenda()
                LinePlot(esc, stringResource(R.string.rz_grafica_descripcion, nombre), Modifier.testTag(tag), alto = alto)
            }
        }
    }
    val graficasUi = when (v0) {
        is SimulacionEpidemia -> listOfNotNull(
            grafica(R.string.ep_grafica_principal, "ep_grafica_principal", p?.principal) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) { for ((i, c) in v0.compartimentos.withIndex()) Text(c, color = Color(Graficos2D.color(i)), fontSize = 13.sp) }
            },
            grafica(R.string.ep_grafica_incidencia, "ep_grafica_incidencia", p?.incidencia),
            grafica(R.string.ep_grafica_rt, "ep_grafica_rt", p?.rt) { Text(stringResource(R.string.ep_rt_ayuda), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) },
        )
        is EpidemiaEstocastica -> listOfNotNull(
            grafica(R.string.ep_grafica_principal, "ep_grafica_principal", p?.principal),
            grafica(R.string.ep_grafica_susceptibles, "ep_grafica_susceptibles", p?.susceptibles),
        )
        is Sensibilidad -> listOfNotNull(grafica(R.string.ep_grafica_barrido, "ep_grafica_barrido", p?.principal))
        else -> emptyList()
    }
    // R₀, el pico y el tamaño final (o, en la versión estocástica, cuántas se extinguen), dentro de la tarjeta del resultado
    val frase: (@Composable ColumnScope.() -> Unit)? = when (val v = (s.resultado as? Resultado.Exito)?.valor) {
        is SimulacionEpidemia -> {
            {
                    v.r0?.let { Text(stringResource(R.string.ep_r0, stringResource(formulaR0(s.entrada?.tipo?.modelo)), it.cifras()), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("ep_r0")) }
                    Text(
                        v.pico?.let { stringResource(R.string.ep_pico, it.valor.cifras(), it.t.cifras()) } ?: stringResource(R.string.ep_sin_pico),
                        style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("ep_pico"),
                    )
                    Text(
                        v.tamanoFinalTeorico?.let { stringResource(R.string.ep_tamano_teorico, pc(v.tamanoFinal), pc(it)) } ?: stringResource(R.string.ep_tamano, pc(v.tamanoFinal)),
                        style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("ep_tamano"),
                    )
            }
        }
        is EpidemiaEstocastica -> {
            {
                    Text(stringResource(R.string.ep_extinguidas, pc(v.fraccionExtinguida)), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("ep_extinguidas"))
                    if (v.conBrotes) Text(stringResource(R.string.ep_sin_brote, pc(v.fraccionSinBrote), pc(v.tamanoFinalMedioBrotes)), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("ep_sin_brote"))
                    Text(stringResource(R.string.ep_bandas), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        else -> null
    }
    ResultadoModulo(s.resultado, s.duracionMs, sufijo = "_ep", guardar = guardar, informe = informe, graficas = graficasUi, hayDetalles = true, explicacion = frase) {
        when (val v = (s.resultado as? Resultado.Exito)?.valor) {
            is SimulacionEpidemia -> {
                SeccionResultado(stringResource(R.string.ep_ecuaciones)) { for (l in v.ecuaciones) Text(l, style = MaterialTheme.typography.bodySmall) }
            }
            is Sensibilidad -> {
                SeccionResultado(stringResource(R.string.ep_tabla_barrido)) { TablaTraza(v.traza(), Modifier.testTag("ep_tabla_barrido"), primeraEntera = false, exportar = "barrido.csv") }
            }
            else -> Unit
        }
    }
}
