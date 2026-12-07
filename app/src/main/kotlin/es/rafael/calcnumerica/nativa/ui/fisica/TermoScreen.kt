package es.rafael.calcnumerica.nativa.ui.fisica

import es.rafael.calcnumerica.core.formato.formatearRaiz
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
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
import es.rafael.calcnumerica.core.physics.CicloTermo
import es.rafael.calcnumerica.core.physics.EcuacionEstado
import es.rafael.calcnumerica.core.physics.IsotermasGas
import es.rafael.calcnumerica.core.physics.Proceso
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.informes.DatosInforme
import es.rafael.calcnumerica.nativa.ui.Formularios
import es.rafael.calcnumerica.nativa.ui.RecordarFormulario
import es.rafael.calcnumerica.nativa.ui.componentes.AccionGuardar
import es.rafael.calcnumerica.nativa.ui.componentes.CampoTexto
import es.rafael.calcnumerica.nativa.ui.componentes.EjemploUi
import es.rafael.calcnumerica.nativa.ui.componentes.EnlaceFicha
import es.rafael.calcnumerica.nativa.ui.componentes.GraficaResultado
import es.rafael.calcnumerica.nativa.ui.componentes.PantallaModulo
import es.rafael.calcnumerica.nativa.ui.componentes.ParteFormulario
import es.rafael.calcnumerica.nativa.ui.componentes.ResultadoModulo
import es.rafael.calcnumerica.nativa.ui.componentes.TituloParte
import es.rafael.calcnumerica.nativa.ui.componentes.resumenDe
import es.rafael.calcnumerica.nativa.ui.componentes.textosRecursos
import es.rafael.calcnumerica.nativa.ui.conIndices
import es.rafael.calcnumerica.nativa.ui.graficos.LinePlot
import es.rafael.calcnumerica.nativa.ui.nombreRes
import es.rafael.calcnumerica.nativa.ui.paraInforme
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
import es.rafael.calcnumerica.nativa.ui.viewModelConSesion

/** Módulo «Termodinámica» (fase 26L, nivel Intermedio). */
@Composable
fun TermoScreen(onVolver: () -> Unit, viewModel: TermoViewModel = viewModelConSesion { TermoViewModel(it) }) {
    val estado by viewModel.estado.collectAsState()
    RecordarFormulario(estado.entrada, Formularios.TERMODINAMICA, viewModel, viewModel::cambiar)
    TermoContenido(estado, viewModel::cambiar, viewModel::calcular, viewModel::cancelar, viewModel::ejemplo, AccionGuardar({ viewModel.nombreSugerido() }, viewModel::guardarComoVariable), onVolver)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TermoContenido(
    estado: EstadoTermo,
    onEntrada: (EntradaTermo) -> Unit,
    onCalcular: () -> Unit,
    onCancelar: () -> Unit,
    onEjemplo: (EjemploTm) -> Unit,
    guardar: AccionGuardar?,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val e = estado.entrada
    val error = estado.salida as? SalidaTm.ErrorEntrada
    @Composable
    fun campo(etiqueta: Int, valor: String, tag: String, culpable: CampoTm, mod: Modifier = Modifier, ayuda: String? = null, lineas: Int = 1, alCambiar: (String) -> Unit) {
        CampoTexto(
            etiqueta = stringResource(etiqueta), valor = valor, etiquetaTest = tag, modifier = mod,
            mensajeError = error?.takeIf { it.campo == culpable }?.let { textoDelError(it) }, etiquetaError = "tm_error_entrada",
            ayuda = ayuda, lineas = lineas, alCambiar = alCambiar,
        )
    }
    val ciclo = e.operacion == MetodoId.FIS_TERMO_CICLO
    PantallaModulo(
        titulo = stringResource(R.string.mod_termodinamica), etiquetaPantalla = "pantalla_termodinamica", prefijo = "tm", textoCalcular = stringResource(R.string.tm_calcular),
        onVolver = onVolver, onCalcular = onCalcular, calculando = estado.enCurso, onCancelar = onCancelar,
        resumen = resumenDe(stringResource(e.operacion.nombreRes()), if (ciclo) stringResource(e.ciclo.nombre) else stringResource(e.ecuacion.nombreRes), if (ciclo) "γ = ${e.gamma}" else e.temperaturas),
        claveResultado = (estado.salida as? SalidaTm.Terminada)?.takeIf { it.resultado is Resultado.Exito },
        modifier = modifier, abrirFormulario = error != null, usaAngulos = false,
        ejemplos = EjemploTm.entries.map { ej -> EjemploUi(stringResource(ej.nombre), "tm_ej_${ej.name.lowercase()}", stringResource(ej.queMuestra)) { onEjemplo(ej) } },
        formulario = {
            Text(stringResource(R.string.tm_unidades), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("tm_unidades"))
            TituloParte(ParteFormulario.METODO)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("tm_operaciones")) {
                for (m in OPERACIONES_TERMO) FilterChip(selected = e.operacion == m, onClick = { onEntrada(e.copy(operacion = m)) }, label = { Text(stringResource(m.nombreRes()), fontSize = 12.sp, maxLines = 1) }, modifier = Modifier.testTag("tm_op_${m.name.lowercase()}"))
            }
            if (ciclo) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("tm_ciclos")) {
                    for (c in TipoCiclo.entries) FilterChip(selected = e.ciclo == c, onClick = { onEntrada(e.copy(ciclo = c)) }, label = { Text(stringResource(c.nombre), fontSize = 12.sp, maxLines = 1) }, modifier = Modifier.testTag("tm_ciclo_${c.name.lowercase()}"))
                }
            } else {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("tm_ecuaciones")) {
                    for (c in EcuacionEstado.entries) FilterChip(selected = e.ecuacion == c, onClick = { onEntrada(e.copy(ecuacion = c)) }, label = { Text(stringResource(c.nombreRes), fontSize = 12.sp, maxLines = 1) }, modifier = Modifier.testTag("tm_ec_${c.name.lowercase()}"))
                }
            }
            EnlaceFicha(e.operacion)
            TituloParte(ParteFormulario.PROBLEMA)
            if (ciclo) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    campo(R.string.tm_gamma, e.gamma, "tm_gamma", CampoTm.GAMMA, Modifier.weight(1f)) { onEntrada(e.copy(gamma = it)) }
                    campo(R.string.tm_n, e.n, "tm_n", CampoTm.N, Modifier.weight(1f)) { onEntrada(e.copy(n = it)) }
                }
                when (e.ciclo) {
                    TipoCiclo.CARNOT -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            campo(R.string.tm_tc, e.tc, "tm_tc", CampoTm.TC, Modifier.weight(1f)) { onEntrada(e.copy(tc = it)) }
                            campo(R.string.tm_tf, e.tf, "tm_tf", CampoTm.TF, Modifier.weight(1f)) { onEntrada(e.copy(tf = it)) }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            campo(R.string.tm_v1, e.v1, "tm_v1", CampoTm.V1, Modifier.weight(1f)) { onEntrada(e.copy(v1 = it)) }
                            campo(R.string.tm_v2, e.v2, "tm_v2", CampoTm.V2, Modifier.weight(1f)) { onEntrada(e.copy(v2 = it)) }
                        }
                    }
                    TipoCiclo.ESCRITO -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            campo(R.string.tm_p_inicial, e.pInicial, "tm_p_inicial", CampoTm.P_INICIAL, Modifier.weight(1f)) { onEntrada(e.copy(pInicial = it)) }
                            campo(R.string.tm_v_inicial, e.vInicial, "tm_v_inicial", CampoTm.V_INICIAL, Modifier.weight(1f)) { onEntrada(e.copy(vInicial = it)) }
                        }
                        campo(R.string.tm_procesos, e.procesos, "tm_procesos", CampoTm.PROCESOS, ayuda = stringResource(R.string.tm_procesos_ayuda), lineas = 4) { onEntrada(e.copy(procesos = it)) }
                    }
                    else -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        campo(R.string.tm_t1, e.t1, "tm_t1", CampoTm.T1, Modifier.weight(1f)) { onEntrada(e.copy(t1 = it)) }
                        when (e.ciclo) {
                            TipoCiclo.OTTO -> {
                                campo(R.string.tm_r, e.r, "tm_r", CampoTm.R_COMP, Modifier.weight(1f)) { onEntrada(e.copy(r = it)) }
                                campo(R.string.tm_t3, e.t3, "tm_t3", CampoTm.T3, Modifier.weight(1f)) { onEntrada(e.copy(t3 = it)) }
                            }
                            TipoCiclo.DIESEL -> {
                                campo(R.string.tm_r, e.r, "tm_r", CampoTm.R_COMP, Modifier.weight(1f)) { onEntrada(e.copy(r = it)) }
                                campo(R.string.tm_rc, e.rc, "tm_rc", CampoTm.RC, Modifier.weight(1f)) { onEntrada(e.copy(rc = it)) }
                            }
                            else -> {
                                campo(R.string.tm_rp, e.rp, "tm_rp", CampoTm.RP, Modifier.weight(1f)) { onEntrada(e.copy(rp = it)) }
                                campo(R.string.tm_t3, e.t3, "tm_t3", CampoTm.T3, Modifier.weight(1f)) { onEntrada(e.copy(t3 = it)) }
                            }
                        }
                    }
                }
            } else {
                if (e.ecuacion != EcuacionEstado.IDEAL) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        campo(R.string.tm_a, e.a, "tm_a", CampoTm.A, Modifier.weight(1f)) { onEntrada(e.copy(a = it)) }
                        campo(R.string.tm_b, e.b, "tm_b", CampoTm.B, Modifier.weight(1f)) { onEntrada(e.copy(b = it)) }
                    }
                }
                campo(R.string.tm_temperaturas, e.temperaturas, "tm_temperaturas", CampoTm.TEMPERATURAS) { onEntrada(e.copy(temperaturas = it)) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    campo(R.string.tm_v_min, e.vMin, "tm_v_min", CampoTm.V_MIN, Modifier.weight(1f)) { onEntrada(e.copy(vMin = it)) }
                    campo(R.string.tm_v_max, e.vMax, "tm_v_max", CampoTm.V_MAX, Modifier.weight(1f)) { onEntrada(e.copy(vMax = it)) }
                }
            }
        },
        resultado = { (estado.salida as? SalidaTm.Terminada)?.let { Resultados(it, guardar) } },
    )
}

@Composable
private fun textoDelError(e: SalidaTm.ErrorEntrada): String {
    val motivo = when (val m = e.motivo) {
        Motivo.Falta -> stringResource(R.string.rz_falta)
        Motivo.NoEsNumero -> stringResource(R.string.rz_no_numero)
        Motivo.NoEsEntero -> stringResource(R.string.rz_no_entero)
        is Motivo.Texto -> m.mensaje
    }
    return stringResource(R.string.rz_error_campo, stringResource(e.campo.nombre), motivo)
}

private fun fmt(x: Double?, p: Int = 5) = x?.let { "%.${p}g".formatearRaiz(it).replace('.', ',') } ?: "—"

/** El nombre corto de cada proceso. */
private val Proceso.nombreRes: Int
    get() = when (this) { Proceso.ISOTERMO -> R.string.tm_pr_isotermo; Proceso.ADIABATICO -> R.string.tm_pr_adiabatico; Proceso.ISOBARO -> R.string.tm_pr_isobaro; Proceso.ISOCORO -> R.string.tm_pr_isocoro }

@Composable
private fun Resultados(s: SalidaTm.Terminada, guardar: AccionGuardar?) {
    val titulo = if (s.metodo == MetodoId.FIS_TERMO_CICLO) R.string.tm_grafica_ciclo else R.string.tm_grafica_isotermas
    val escena = s.presentacion?.primera
    val informe = DatosInforme(R.string.mod_termodinamica, s.entrada?.paraInforme(textosRecursos()).orEmpty(), listOfNotNull(escena?.let { titulo to it }))
    val graficas = listOfNotNull(escena?.let { GraficaResultado(stringResource(titulo), "tm_grafica") { alto -> LinePlot(it, stringResource(R.string.rz_grafica_descripcion, stringResource(titulo)), Modifier.testTag("tm_grafica"), alto = alto) } })
    ResultadoModulo(s.resultado, s.duracionMs, sufijo = "_tm", guardar = guardar, informe = informe, graficas = graficas, explicacion = {
        when (val v = (s.resultado as? Resultado.Exito)?.valor) {
            is IsotermasGas -> {
                v.critico?.let { c -> Text(stringResource(R.string.tm_res_critico, fmt(c.t, 5), fmt(c.p, 5), fmt(c.v, 4)), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("tm_res_critico")) }
                for ((k, t) in v.t.withIndex()) {
                    val sat = v.saturacion[k]
                    Text(
                        if (sat != null) stringResource(R.string.tm_res_saturacion, fmt(t, 4), fmt(sat.presion, 6), fmt(sat.vLiquido, 4), fmt(sat.vGas, 4))
                        else stringResource(R.string.tm_res_sin_saturacion, fmt(t, 4)),
                        style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("tm_res_t_$k"),
                    )
                }
            }
            is CicloTermo -> {
                Text(
                    v.rendimiento?.let { stringResource(R.string.tm_res_rendimiento, fmt(it * 100, 5), fmt(v.trabajoNeto, 5), fmt(v.calorAbsorbido, 5)) } ?: stringResource(R.string.tm_res_sin_rendimiento, fmt(v.trabajoNeto, 5)),
                    style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("tm_res_rendimiento"),
                )
                for ((k, p) in v.procesos.withIndex()) {
                    val fin = if (v.cerrado && k == v.procesos.size - 1) 1 else k + 2
                    Text(stringResource(R.string.tm_res_proceso, k + 1, fin, stringResource(p.proceso.nombreRes), fmt(p.trabajo, 4), fmt(p.calor, 4)), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("tm_res_proceso_$k"))
                }
                for ((k, st) in v.estados.withIndex()) {
                    if (v.cerrado && k == v.estados.size - 1) break
                    Text(stringResource(R.string.tm_res_estado, k + 1, fmt(st.p, 4), fmt(st.v, 4), fmt(st.t, 4)).conIndices(), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("tm_res_estado_$k"))
                }
            }
            else -> Unit
        }
    })
}
