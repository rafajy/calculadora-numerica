package es.rafael.calcnumerica.nativa.ui.series

import es.rafael.calcnumerica.nativa.ui.componentes.resumenDe
import es.rafael.calcnumerica.nativa.ui.componentes.siUsa
import es.rafael.calcnumerica.nativa.ui.componentes.GraficaResultado
import es.rafael.calcnumerica.nativa.ui.componentes.ResultadoModulo
import es.rafael.calcnumerica.nativa.ui.componentes.EjemploUi
import es.rafael.calcnumerica.nativa.ui.componentes.PantallaModulo
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.series.LadoLimite
import es.rafael.calcnumerica.core.series.MetodoSerie
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.informes.DatosInforme
import es.rafael.calcnumerica.nativa.ui.Formularios
import es.rafael.calcnumerica.nativa.ui.RecordarFormulario
import es.rafael.calcnumerica.nativa.ui.componentes.AccionGuardar
import es.rafael.calcnumerica.nativa.ui.componentes.CabeceraModulo
import es.rafael.calcnumerica.nativa.ui.componentes.CampoTexto
import es.rafael.calcnumerica.nativa.ui.componentes.OpcionesPlegables
import es.rafael.calcnumerica.nativa.ui.componentes.ParteFormulario
import es.rafael.calcnumerica.nativa.ui.componentes.ResultadoCard
import es.rafael.calcnumerica.nativa.ui.componentes.SeccionResultado
import es.rafael.calcnumerica.nativa.ui.componentes.TablaTraza
import es.rafael.calcnumerica.nativa.ui.componentes.TituloParte
import es.rafael.calcnumerica.nativa.ui.componentes.resumenOpciones
import es.rafael.calcnumerica.nativa.ui.componentes.textosRecursos
import es.rafael.calcnumerica.nativa.ui.conIndices
import es.rafael.calcnumerica.nativa.ui.graficos.LinePlot
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
import es.rafael.calcnumerica.nativa.ui.viewModelConSesion

/** Módulo Series y límites (fase 17D). */
@Composable
fun SeriesScreen(onVolver: () -> Unit, viewModel: SeriesViewModel = viewModelConSesion { SeriesViewModel(it) }) {
    val estado by viewModel.estado.collectAsState()
    RecordarFormulario(estado.entrada, Formularios.SERIES, viewModel, viewModel::cambiar) // vuelve tras un cierre de la app en segundo plano
    SeriesContenido(estado, viewModel::cambiar, viewModel::calcular, viewModel::cancelar, viewModel::ejemploActual, AccionGuardar(viewModel::nombreSugerido, viewModel::guardarComoVariable), onVolver, onEjemploDe = { viewModel.ejemplo(it) })
}

internal fun OperacionSeries.nombreRes(): Int = when (this) {
    OperacionSeries.SUMA -> R.string.sr_op_suma
    OperacionSeries.PRODUCTO -> R.string.sr_op_producto
    OperacionSeries.SERIE -> R.string.sr_op_serie
    OperacionSeries.LIMITE -> R.string.sr_op_limite
}

private fun OperacionSeries.ayudaRes(): Int = when (this) {
    OperacionSeries.SUMA -> R.string.sr_ayuda_suma
    OperacionSeries.PRODUCTO -> R.string.sr_ayuda_producto
    OperacionSeries.SERIE -> R.string.sr_ayuda_serie
    OperacionSeries.LIMITE -> R.string.sr_ayuda_limite
}

internal fun MetodoSerie.nombreRes(): Int = when (this) {
    MetodoSerie.AUTOMATICO -> R.string.sr_metodo_auto
    MetodoSerie.LEVIN -> R.string.sr_metodo_levin
    MetodoSerie.WYNN -> R.string.sr_metodo_wynn
    MetodoSerie.AITKEN -> R.string.sr_metodo_aitken
    MetodoSerie.RICHARDSON -> R.string.sr_metodo_richardson
}

private fun LadoLimite.nombreRes(): Int = when (this) {
    LadoLimite.IZQUIERDA -> R.string.sr_lado_izquierda
    LadoLimite.DERECHA -> R.string.sr_lado_derecha
    LadoLimite.AMBOS -> R.string.sr_lado_ambos
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SeriesContenido(
    estado: EstadoSeries,
    onEntrada: (EntradaSeries) -> Unit,
    onCalcular: () -> Unit,
    onCancelar: () -> Unit,
    onEjemplo: () -> Unit,
    guardar: AccionGuardar?,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier,
    /** Fase 29D: los ejemplos con nombre. */
    onEjemploDe: (EjemploSeriesNombrado) -> Unit = {},
) {
    val e = estado.entrada
    val usa = e.operacion.campos()
    val error = estado.salida as? SalidaSeries.ErrorEntrada
    @Composable
    fun campo(etiqueta: Int, valor: String, tag: String, culpable: CampoSeries, ayuda: Int? = null, mod: Modifier = Modifier, alCambiar: (String) -> Unit) {
        if (culpable !in usa) return
        CampoTexto(
            etiqueta = stringResource(etiqueta), valor = valor, etiquetaTest = tag, modifier = mod,
            mensajeError = error?.takeIf { it.campo == culpable }?.let { textoDelError(it) }, etiquetaError = "sr_error_entrada", ayuda = ayuda?.let { stringResource(it) },
            alCambiar = alCambiar,
        )
    }
    PantallaModulo(
        titulo = stringResource(R.string.sr_titulo), etiquetaPantalla = "pantalla_series", prefijo = "sr", textoCalcular = stringResource(R.string.cabecera_calcular),
        onVolver = onVolver, onCalcular = onCalcular, calculando = estado.enCurso, onCancelar = onCancelar,
        resumen = resumenDe(e.termino.siUsa(CampoSeries.TERMINO in usa), e.funcion.siUsa(CampoSeries.FUNCION in usa), e.punto.siUsa(CampoSeries.PUNTO in usa), stringResource(e.operacion.nombreRes())), claveResultado = (estado.salida as? SalidaSeries.Terminada)?.takeIf { it.resultado is Resultado.Exito },
        modifier = modifier, abrirFormulario = error != null,
        ejemplos = listOf(EjemploUi(stringResource(R.string.pm_ej_actual), "sr_ejemplo", stringResource(R.string.pm_ej_actual_qm)) { onEjemplo() }) + EjemploSeriesNombrado.entries.map { ej -> EjemploUi(stringResource(ej.nombre), "sr_ej_${ej.name.lowercase()}", stringResource(ej.queMuestra)) { onEjemploDe(ej) } },
        formulario = {
            TituloParte(ParteFormulario.PROBLEMA)
            campo(if (e.operacion == OperacionSeries.PRODUCTO) R.string.sr_factor else R.string.sr_termino, e.termino, "sr_termino", CampoSeries.TERMINO, R.string.sr_termino_ayuda) { onEntrada(e.copy(termino = it)) }
            if (CampoSeries.INDICE in usa) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.weight(1f)) { campo(R.string.sr_indice, e.indice, "sr_indice", CampoSeries.INDICE) { onEntrada(e.copy(indice = it)) } }
                    Column(Modifier.weight(1f)) { campo(R.string.sr_desde, e.desde, "sr_desde", CampoSeries.DESDE) { onEntrada(e.copy(desde = it)) } }
                    if (CampoSeries.HASTA in usa) Column(Modifier.weight(1f)) { campo(R.string.sr_hasta, e.hasta, "sr_hasta", CampoSeries.HASTA) { onEntrada(e.copy(hasta = it)) } }
                }
            }
            campo(R.string.sr_funcion, e.funcion, "sr_funcion", CampoSeries.FUNCION) { onEntrada(e.copy(funcion = it)) }
            campo(R.string.sr_punto, e.punto, "sr_punto", CampoSeries.PUNTO, R.string.sr_punto_ayuda) { onEntrada(e.copy(punto = it)) }
            if (e.operacion == OperacionSeries.LIMITE) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("sr_lados")) {
                    for (l in LadoLimite.entries) FilterChip(selected = e.lado == l, onClick = { onEntrada(e.copy(lado = l)) }, label = { Text(stringResource(l.nombreRes())) }, modifier = Modifier.testTag("sr_lado_${l.name.lowercase()}"))
                }
            }

            TituloParte(ParteFormulario.METODO)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("sr_operaciones")) {
                for (op in OperacionSeries.entries) FilterChip(selected = e.operacion == op, onClick = { onEntrada(e.copy(operacion = op)) }, label = { Text(stringResource(op.nombreRes())) }, modifier = Modifier.testTag("sr_op_${op.name.lowercase()}"))
            }
            if (e.operacion == OperacionSeries.SERIE) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("sr_metodos")) {
                    for (m in MetodoSerie.entries) FilterChip(selected = e.metodo == m, onClick = { onEntrada(e.copy(metodo = m)) }, label = { Text(stringResource(m.nombreRes())) }, modifier = Modifier.testTag("sr_metodo_${m.name.lowercase()}"))
                }
            }
            Text(stringResource(e.operacion.ayudaRes()).conIndices(), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("sr_ayuda"))
            if (CampoSeries.TOLERANCIA in usa) {
                OpcionesPlegables(resumenOpciones(stringResource(R.string.sr_tolerancia) to e.tolerancia), abrir = error?.campo == CampoSeries.TOLERANCIA) {
                    campo(R.string.sr_tolerancia, e.tolerancia, "sr_tolerancia", CampoSeries.TOLERANCIA) { onEntrada(e.copy(tolerancia = it)) }
                }
            }
        },
        resultado = {
            (estado.salida as? SalidaSeries.Terminada)?.let { Resultados(it, guardar) }

        },
    )
}

@Composable
private fun textoDelError(e: SalidaSeries.ErrorEntrada): String {
    val motivo = when (val m = e.motivo) {
        Motivo.Falta -> stringResource(R.string.rz_falta)
        Motivo.NoEsNumero -> stringResource(R.string.rz_no_numero)
        Motivo.NoEsEntero -> stringResource(R.string.rz_no_entero)
        is Motivo.Texto -> m.mensaje
    }
    return stringResource(R.string.rz_error_campo, stringResource(e.campo.nombre), motivo)
}

@Composable
private fun Resultados(s: SalidaSeries.Terminada, guardar: AccionGuardar?) {
    val t = textosRecursos()
    val entradas = s.entrada?.let { en ->
        listOf(R.string.sr_campo_operacion to t(en.operacion.nombreRes())) + en.operacion.campos().map { c ->
            c.nombre to when (c) {
                CampoSeries.TERMINO -> en.termino; CampoSeries.INDICE -> en.indice; CampoSeries.DESDE -> en.desde; CampoSeries.HASTA -> en.hasta
                CampoSeries.FUNCION -> en.funcion; CampoSeries.PUNTO -> en.punto; CampoSeries.TOLERANCIA -> en.tolerancia
            }
        }
    }.orEmpty()
    ResultadoModulo(s.resultado, s.duracionMs, sufijo = "_sr", guardar = guardar, informe = DatosInforme(R.string.mod_series, entradas, s.graficos.map { it.titulo to it.escena }), graficas = s.graficos.map { g -> GraficaResultado(stringResource(g.titulo), g.etiqueta) { alto -> LinePlot(g.escena, stringResource(R.string.rz_grafica_descripcion, stringResource(g.titulo)), Modifier.testTag(g.etiqueta), alto = alto) } }, hayDetalles = true) {
        (s.resultado as? Resultado.Exito<*>)?.traza?.takeIf { it.filas.isNotEmpty() }?.let { traza ->
            SeccionResultado(stringResource(if (s.operacion == OperacionSeries.LIMITE) R.string.sr_tabla_limite else R.string.sr_tabla_serie), abiertaAlEmpezar = false) {
                TablaTraza(traza, primeraEntera = s.operacion != OperacionSeries.LIMITE, maxFilas = 80)
            }
        }
    }
}
