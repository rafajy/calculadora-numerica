package es.rafael.calcnumerica.nativa.ui.bio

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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.bio.CurvaFI
import es.rafael.calcnumerica.core.bio.SimulacionNeurona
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
import es.rafael.calcnumerica.nativa.ui.componentes.TituloParte
import es.rafael.calcnumerica.nativa.ui.componentes.textosRecursos
import es.rafael.calcnumerica.nativa.ui.graficos.LinePlot
import es.rafael.calcnumerica.nativa.ui.nombreRes
import es.rafael.calcnumerica.nativa.ui.paraInforme
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
import es.rafael.calcnumerica.nativa.ui.viewModelConSesion

/** Módulo «Neuronas» (fase 26H, nivel Avanzado). */
@Composable
fun NeuronasScreen(onVolver: () -> Unit, viewModel: NeuronasViewModel = viewModelConSesion { NeuronasViewModel(it) }) {
    val estado by viewModel.estado.collectAsState()
    RecordarFormulario(estado.entrada, Formularios.NEURONAS, viewModel, viewModel::cambiar)
    NeuronasContenido(estado, viewModel::cambiar, viewModel::calcular, viewModel::cancelar, viewModel::ejemplo, AccionGuardar({ viewModel.nombreSugerido() }, viewModel::guardarComoVariable), onVolver)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NeuronasContenido(
    estado: EstadoNeuronas,
    onEntrada: (EntradaNeuronas) -> Unit,
    onCalcular: () -> Unit,
    onCancelar: () -> Unit,
    onEjemplo: (EjemploNeu) -> Unit,
    guardar: AccionGuardar?,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val e = estado.entrada
    val error = estado.salida as? SalidaNeu.ErrorEntrada
    @Composable
    fun campo(etiqueta: Int, valor: String, tag: String, culpable: CampoNeu, mod: Modifier = Modifier, alCambiar: (String) -> Unit) {
        CampoTexto(
            etiqueta = stringResource(etiqueta), valor = valor, etiquetaTest = tag, modifier = mod,
            mensajeError = error?.takeIf { it.campo == culpable }?.let { textoDelError(it) }, etiquetaError = "ne_error_entrada", alCambiar = alCambiar,
        )
    }
    val hh = e.operacion == MetodoId.BIO_NEURONA_HH
    Scaffold(
        modifier = modifier.testTag("pantalla_neuronas"),
        topBar = { CabeceraModulo(stringResource(R.string.mod_neuronas), onVolver = onVolver, onCalcular = onCalcular, calculando = estado.enCurso, usaAngulos = false) },
    ) { relleno ->
        Column(Modifier.fillMaxSize().padding(relleno).verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.ne_ayuda), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("ne_ayuda"))
            TituloParte(ParteFormulario.METODO)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("ne_operaciones")) {
                for (m in OPERACIONES_NEURONAS) FilterChip(selected = e.operacion == m, onClick = { onEntrada(e.copy(operacion = m)) }, label = { Text(stringResource(m.nombreRes()), fontSize = 12.sp, maxLines = 1) }, modifier = Modifier.testTag("ne_op_${m.name.lowercase()}"))
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("ne_modos")) {
                for (m in ModoNeurona.entries) FilterChip(selected = e.modo == m, onClick = { onEntrada(e.copy(modo = m)) }, label = { Text(stringResource(m.nombre), fontSize = 12.sp, maxLines = 1) }, modifier = Modifier.testTag("ne_modo_${m.name.lowercase()}"))
            }
            EnlaceFicha(e.operacion)
            TituloParte(ParteFormulario.PROBLEMA)
            Text(stringResource(if (hh) R.string.ne_formula_hh else R.string.ne_formula_fhn), style = MaterialTheme.typography.bodySmall)
            if (e.modo == ModoNeurona.SIMULAR) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    campo(if (hh) R.string.ne_corriente_hh else R.string.ne_corriente, e.corriente, "ne_corriente", CampoNeu.CORRIENTE, Modifier.weight(1f)) { onEntrada(e.copy(corriente = it)) }
                    campo(if (hh) R.string.ne_t_final_hh else R.string.ne_t_final, e.tFinal, "ne_t_final", CampoNeu.T_FINAL, Modifier.weight(1f)) { onEntrada(e.copy(tFinal = it)) }
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    campo(R.string.ne_i_min, e.iMin, "ne_i_min", CampoNeu.I_MIN, Modifier.weight(1f)) { onEntrada(e.copy(iMin = it)) }
                    campo(R.string.ne_i_max, e.iMax, "ne_i_max", CampoNeu.I_MAX, Modifier.weight(1f)) { onEntrada(e.copy(iMax = it)) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    campo(R.string.ne_puntos, e.puntos, "ne_puntos", CampoNeu.PUNTOS, Modifier.weight(1f)) { onEntrada(e.copy(puntos = it)) }
                    campo(if (hh) R.string.ne_t_final_hh else R.string.ne_t_final, e.tFinal, "ne_t_final", CampoNeu.T_FINAL, Modifier.weight(1f)) { onEntrada(e.copy(tFinal = it)) }
                }
            }
            Button(onClick = onCalcular, enabled = !estado.enCurso, modifier = Modifier.fillMaxWidth().testTag("ne_calcular")) { Text(stringResource(R.string.ne_calcular), maxLines = 1) }
            if (estado.enCurso) {
                LinearProgressIndicator(Modifier.fillMaxWidth().testTag("ne_progreso"))
                OutlinedButton(onClick = onCancelar, modifier = Modifier.fillMaxWidth().testTag("ne_cancelar")) { Text(stringResource(R.string.rz_cancelar)) }
            }
            SeccionEjemplos(EjemploNeu.entries.size) {
                for (ej in EjemploNeu.entries) AssistChip(onClick = { onEjemplo(ej) }, label = { Text(stringResource(ej.nombre), fontSize = 12.sp) }, modifier = Modifier.testTag("ne_ej_${ej.name.lowercase()}"))
            }
            (estado.salida as? SalidaNeu.Terminada)?.let { Resultados(it, guardar) }
        }
    }
}

@Composable
private fun textoDelError(e: SalidaNeu.ErrorEntrada): String {
    val motivo = when (val m = e.motivo) {
        Motivo.Falta -> stringResource(R.string.rz_falta)
        Motivo.NoEsNumero -> stringResource(R.string.rz_no_numero)
        Motivo.NoEsEntero -> stringResource(R.string.rz_no_entero)
        is Motivo.Texto -> m.mensaje
    }
    return stringResource(R.string.rz_error_campo, stringResource(e.campo.nombre), motivo)
}

private fun fmt(x: Double?, p: Int = 5) = x?.let { "%.${p}g".format(java.util.Locale.ROOT, it).replace('.', ',') } ?: "—"

@Composable
private fun Grafica(titulo: Int, escena: es.rafael.calcnumerica.core.plot.PlotScene, tag: String) {
    SeccionResultado(stringResource(titulo)) { LinePlot(escena, stringResource(R.string.rz_grafica_descripcion, stringResource(titulo)), Modifier.testTag(tag)) }
}

@Composable
private fun Resultados(s: SalidaNeu.Terminada, guardar: AccionGuardar?) {
    val p = s.presentacion
    val barrido = s.entrada?.modo == ModoNeurona.BARRIDO
    val titulos = if (barrido) listOf(R.string.ne_grafica_fi, R.string.ne_grafica_estabilidad, R.string.ne_grafica_fi) else listOf(R.string.ne_grafica_v, R.string.ne_grafica_fases, R.string.ne_grafica_compuertas)
    val informe = DatosInforme(R.string.mod_neuronas, s.entrada?.paraInforme(textosRecursos()).orEmpty(), listOfNotNull(p?.primera?.let { titulos[0] to it }, p?.segunda?.let { titulos[1] to it }, p?.tercera?.let { titulos[2] to it }))
    when (val v = (s.resultado as? Resultado.Exito)?.valor) {
        is SimulacionNeurona -> {
            Text(stringResource(R.string.ne_res_disparos, v.disparos.size, fmt(v.frecuencia, 5)), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("ne_res_disparos"))
            v.pico?.let { Text(stringResource(R.string.ne_res_pico, fmt(it, 5)), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("ne_res_pico")) }
            v.reposo?.let { Text(stringResource(if (v.reposoEstable == true) R.string.ne_res_equilibrio_estable else R.string.ne_res_equilibrio_inestable, fmt(it[0], 6)), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("ne_res_equilibrio")) }
        }
        is CurvaFI -> Text(v.hopf?.let { stringResource(R.string.ne_res_hopf, fmt(it, 8)) } ?: stringResource(R.string.ne_res_sin_hopf), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("ne_res_hopf"))
        else -> Unit
    }
    p?.primera?.let { Grafica(titulos[0], it, "ne_grafica_1") }
    p?.segunda?.let { Grafica(titulos[1], it, "ne_grafica_2") }
    p?.tercera?.let { Grafica(titulos[2], it, "ne_grafica_3") }
    ResultadoCard(s.resultado, s.duracionMs, sufijo = "_ne", guardar = guardar, informe = informe)
}
