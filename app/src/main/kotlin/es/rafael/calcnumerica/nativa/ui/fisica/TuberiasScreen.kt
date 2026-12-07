package es.rafael.calcnumerica.nativa.ui.fisica

import es.rafael.calcnumerica.core.formato.formatearRaiz
import es.rafael.calcnumerica.nativa.ui.componentes.resumenDe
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
import es.rafael.calcnumerica.core.physics.FriccionTuberia
import es.rafael.calcnumerica.core.physics.RedTuberias
import es.rafael.calcnumerica.core.physics.RegimenFlujo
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

/** Módulo «Tuberías» (fase 26N, nivel Intermedio). */
@Composable
fun TuberiasScreen(onVolver: () -> Unit, viewModel: TuberiasViewModel = viewModelConSesion { TuberiasViewModel(it) }) {
    val estado by viewModel.estado.collectAsState()
    RecordarFormulario(estado.entrada, Formularios.TUBERIAS, viewModel, viewModel::cambiar)
    TuberiasContenido(estado, viewModel::cambiar, viewModel::calcular, viewModel::cancelar, viewModel::ejemplo, AccionGuardar({ viewModel.nombreSugerido() }, viewModel::guardarComoVariable), onVolver)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TuberiasContenido(
    estado: EstadoTuberias,
    onEntrada: (EntradaTuberias) -> Unit,
    onCalcular: () -> Unit,
    onCancelar: () -> Unit,
    onEjemplo: (EjemploTub) -> Unit,
    guardar: AccionGuardar?,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val e = estado.entrada
    val error = estado.salida as? SalidaTub.ErrorEntrada
    @Composable
    fun campo(etiqueta: Int, valor: String, tag: String, culpable: CampoTub, mod: Modifier = Modifier, ayuda: Int? = null, lineas: Int = 1, alCambiar: (String) -> Unit) {
        CampoTexto(
            etiqueta = stringResource(etiqueta), valor = valor, etiquetaTest = tag, modifier = mod,
            mensajeError = error?.takeIf { it.campo == culpable }?.let { textoDelError(it) }, etiquetaError = "tu_error_entrada",
            ayuda = ayuda?.let { stringResource(it) }, lineas = lineas, alCambiar = alCambiar,
        )
    }
    PantallaModulo(
        titulo = stringResource(R.string.mod_tuberias), etiquetaPantalla = "pantalla_tuberias", prefijo = "tu", textoCalcular = stringResource(R.string.tu_calcular),
        onVolver = onVolver, onCalcular = onCalcular, calculando = estado.enCurso, onCancelar = onCancelar,
        resumen = resumenDe(e.diametro, e.caudal, e.longitud, stringResource(e.operacion.nombreRes())), claveResultado = (estado.salida as? SalidaTub.Terminada)?.takeIf { it.resultado is Resultado.Exito },
        modifier = modifier, abrirFormulario = error != null, usaAngulos = false,
        ejemplos = EjemploTub.entries.map { ej -> EjemploUi(stringResource(ej.nombre), "tu_ej_${ej.name.lowercase()}", stringResource(ej.queMuestra)) { onEjemplo(ej) } },
        formulario = {
            Text(stringResource(R.string.tu_ayuda), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("tu_ayuda"))
            TituloParte(ParteFormulario.METODO)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("tu_operaciones")) {
                for (m in OPERACIONES_TUBERIAS) FilterChip(selected = e.operacion == m, onClick = { onEntrada(e.copy(operacion = m)) }, label = { Text(stringResource(m.nombreRes()), fontSize = 12.sp, maxLines = 1) }, modifier = Modifier.testTag("tu_op_${m.name.lowercase()}"))
            }
            EnlaceFicha(e.operacion)
            TituloParte(ParteFormulario.PROBLEMA)
            if (e.operacion == MetodoId.FIS_TUBERIA) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    campo(R.string.tu_diametro, e.diametro, "tu_diametro", CampoTub.DIAMETRO, Modifier.weight(1f)) { onEntrada(e.copy(diametro = it)) }
                    campo(R.string.tu_rugosidad, e.rugosidad, "tu_rugosidad", CampoTub.RUGOSIDAD, Modifier.weight(1f)) { onEntrada(e.copy(rugosidad = it)) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    campo(R.string.tu_caudal, e.caudal, "tu_caudal", CampoTub.CAUDAL, Modifier.weight(1f)) { onEntrada(e.copy(caudal = it)) }
                    campo(R.string.tu_longitud, e.longitud, "tu_longitud", CampoTub.LONGITUD, Modifier.weight(1f)) { onEntrada(e.copy(longitud = it)) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    campo(R.string.tu_viscosidad, e.viscosidad, "tu_viscosidad", CampoTub.VISCOSIDAD, Modifier.weight(1f)) { onEntrada(e.copy(viscosidad = it)) }
                    campo(R.string.tu_densidad, e.densidad, "tu_densidad", CampoTub.DENSIDAD, Modifier.weight(1f)) { onEntrada(e.copy(densidad = it)) }
                }
            } else {
                campo(R.string.tu_nudos, e.nudos, "tu_nudos", CampoTub.NUDOS, ayuda = R.string.tu_nudos_ayuda, lineas = 4) { onEntrada(e.copy(nudos = it)) }
                campo(R.string.tu_tramos, e.tramos, "tu_tramos", CampoTub.TRAMOS, ayuda = R.string.tu_tramos_ayuda, lineas = 4) { onEntrada(e.copy(tramos = it)) }
                campo(R.string.tu_viscosidad, e.viscosidad, "tu_viscosidad", CampoTub.VISCOSIDAD) { onEntrada(e.copy(viscosidad = it)) }
            }
        },
        resultado = {
            (estado.salida as? SalidaTub.Terminada)?.let { Resultados(it, guardar) }

        },
    )
}

@Composable
private fun textoDelError(e: SalidaTub.ErrorEntrada): String {
    val motivo = when (val m = e.motivo) {
        Motivo.Falta -> stringResource(R.string.rz_falta)
        Motivo.NoEsNumero -> stringResource(R.string.rz_no_numero)
        Motivo.NoEsEntero -> stringResource(R.string.rz_no_entero)
        is Motivo.Texto -> m.mensaje
    }
    return stringResource(R.string.rz_error_campo, stringResource(e.campo.nombre), motivo)
}

private fun fmt(x: Double?, p: Int = 6) = x?.let { "%.${p}g".formatearRaiz(it).replace('.', ',') } ?: "—"

@Composable
private fun Resultados(s: SalidaTub.Terminada, guardar: AccionGuardar?) {
    val titulo = if (s.metodo == MetodoId.FIS_TUBERIA) R.string.tu_grafica_moody else R.string.tu_grafica_red
    val informe = DatosInforme(R.string.mod_tuberias, s.entrada?.paraInforme(textosRecursos()).orEmpty(), listOfNotNull(s.grafica?.let { titulo to it }))
    val graficasAntes = buildList {                    s.grafica?.let {
         add(GraficaResultado(stringResource(titulo), "tu_grafica") { alto ->
                 Column { LinePlot(it, stringResource(R.string.rz_grafica_descripcion, stringResource(titulo)), Modifier.testTag("tu_grafica"), alto = alto) }
                }) 
        }
    }
    ResultadoModulo(s.resultado, s.duracionMs, sufijo = "_tu", guardar = guardar, informe = informe, graficas = graficasAntes, explicacion = {
            when (val v = (s.resultado as? Resultado.Exito)?.valor) {
                is FriccionTuberia -> {
                    val regimen = stringResource(when (v.regimen) { RegimenFlujo.LAMINAR -> R.string.tu_laminar; RegimenFlujo.TRANSICION -> R.string.tu_transicion; RegimenFlujo.TURBULENTO -> R.string.tu_turbulento })
                    Text(stringResource(R.string.tu_res_friccion, fmt(v.reynolds, 6), regimen, fmt(v.friccion, 8), fmt(v.haaland, 6)), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("tu_res_friccion"))
                    Text(stringResource(R.string.tu_res_perdida, fmt(v.velocidad, 5), fmt(v.perdidaCarga, 6), fmt(v.caidaPresion, 6)), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("tu_res_perdida"))
                }
                is RedTuberias -> {
                    Text(stringResource(R.string.tu_res_red, v.iteracionesNewton, fmt(v.continuidad, 3), v.numeroMallas, fmt(v.mallas, 3)), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("tu_res_red"))
                    Text(stringResource(R.string.tu_res_cross, v.iteracionesCross, fmt(v.discrepanciaCross, 3)), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("tu_res_cross"))
                    SeccionResultado(stringResource(R.string.tu_tabla_tramos)) {
                        for ((k, t) in v.tramos.withIndex()) {
                            Text(stringResource(R.string.tu_fila_tramo, k + 1, v.nudos[t.desde].nombre, v.nudos[t.hasta].nombre, fmt(v.caudales[k], 5), fmt(v.velocidades[k], 4), fmt(v.perdidas[k], 5)), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                else -> Unit
            }
        })
}
