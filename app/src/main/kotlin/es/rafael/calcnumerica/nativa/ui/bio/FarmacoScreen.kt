package es.rafael.calcnumerica.nativa.ui.bio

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
import es.rafael.calcnumerica.core.bio.AjustePK
import es.rafael.calcnumerica.core.bio.ModeloPK
import es.rafael.calcnumerica.core.bio.SimulacionPK
import es.rafael.calcnumerica.core.bio.ViaPK
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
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
import kotlin.math.ln

/** Módulo «Farmacocinética» (fase 26A, nivel Intermedio). */
@Composable
fun FarmacoScreen(onVolver: () -> Unit, viewModel: FarmacoViewModel = viewModelConSesion { FarmacoViewModel(it) }) {
    val estado by viewModel.estado.collectAsState()
    RecordarFormulario(estado.entrada, Formularios.FARMACOCINETICA, viewModel, viewModel::cambiar)
    FarmacoContenido(estado, viewModel::cambiar, viewModel::calcular, viewModel::cancelar, viewModel::ejemplo, AccionGuardar({ viewModel.nombreSugerido() }, viewModel::guardarComoVariable), onVolver)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FarmacoContenido(
    estado: EstadoFarmaco,
    onEntrada: (EntradaFarmaco) -> Unit,
    onCalcular: () -> Unit,
    onCancelar: () -> Unit,
    onEjemplo: (EjemploPK) -> Unit,
    guardar: AccionGuardar?,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val e = estado.entrada
    val error = estado.salida as? SalidaPK.ErrorEntrada
    val ajuste = e.operacion == MetodoId.BIO_FARMACO_AJUSTE
    val dos = e.modelo == ModeloPK.DOS_COMPARTIMENTOS
    @Composable
    fun campo(etiqueta: Int, valor: String, tag: String, culpable: CampoPK, mod: Modifier = Modifier, ayuda: String? = null, lineas: Int = 1, alCambiar: (String) -> Unit) {
        CampoTexto(
            etiqueta = stringResource(etiqueta), valor = valor, etiquetaTest = tag, modifier = mod,
            mensajeError = error?.takeIf { it.campo == culpable }?.let { textoDelError(it) }, etiquetaError = "pk_error_entrada",
            ayuda = ayuda, lineas = lineas, alCambiar = alCambiar,
        )
    }
    PantallaModulo(
        titulo = stringResource(R.string.mod_farmacocinetica), etiquetaPantalla = "pantalla_farmacocinetica", prefijo = "pk", textoCalcular = stringResource(R.string.pk_calcular),
        onVolver = onVolver, onCalcular = onCalcular, calculando = estado.enCurso, onCancelar = onCancelar,
        resumen = resumenDe(stringResource(e.operacion.nombreRes()), stringResource(e.modelo.nombreRes), stringResource(e.via.nombreRes), e.cantidad),
        claveResultado = (estado.salida as? SalidaPK.Terminada)?.takeIf { it.resultado is Resultado.Exito },
        modifier = modifier, abrirFormulario = error != null, usaAngulos = false,
        ejemplos = EjemploPK.entries.map { ej -> EjemploUi(stringResource(ej.nombre), "pk_ej_${ej.name.lowercase()}", stringResource(ej.queMuestra)) { onEjemplo(ej) } },
        formulario = {
            Text(stringResource(R.string.pk_aviso), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("pk_aviso"))
            TituloParte(ParteFormulario.METODO)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("pk_operaciones")) {
                for (m in OPERACIONES_FARMACO) FilterChip(selected = e.operacion == m, onClick = { onEntrada(e.copy(operacion = m)) }, label = { Text(stringResource(m.nombreRes()), fontSize = 12.sp, maxLines = 1) }, modifier = Modifier.testTag("pk_op_${m.name.lowercase()}"))
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("pk_modelos")) {
                for (m in ModeloPK.entries) FilterChip(selected = e.modelo == m, onClick = { onEntrada(e.copy(modelo = m)) }, label = { Text(stringResource(m.nombreRes), fontSize = 12.sp, maxLines = 1) }, modifier = Modifier.testTag("pk_modelo_${m.name.lowercase()}"))
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("pk_vias")) {
                for (v in ViaPK.entries) FilterChip(selected = e.via == v, onClick = { onEntrada(e.copy(via = v)) }, label = { Text(stringResource(v.nombreRes), fontSize = 12.sp, maxLines = 1) }, modifier = Modifier.testTag("pk_via_${v.name.lowercase()}"))
            }
            EnlaceFicha(e.operacion)
            TituloParte(ParteFormulario.PROBLEMA)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                campo(R.string.pk_cantidad, e.cantidad, "pk_cantidad", CampoPK.CANTIDAD, Modifier.weight(1f)) { onEntrada(e.copy(cantidad = it)) }
                if (e.via == ViaPK.INFUSION) campo(R.string.pk_duracion, e.duracion, "pk_duracion", CampoPK.DURACION, Modifier.weight(1f)) { onEntrada(e.copy(duracion = it)) }
                if (e.via == ViaPK.ORAL) campo(R.string.pk_f, e.f, "pk_f", CampoPK.F, Modifier.weight(1f)) { onEntrada(e.copy(f = it)) }
            }
            if (ajuste) {
                campo(R.string.pk_datos, e.datos, "pk_datos", CampoPK.DATOS, ayuda = stringResource(R.string.pk_datos_ayuda), lineas = 6) { onEntrada(e.copy(datos = it)) }
                campo(R.string.pk_nivel, e.nivel, "pk_nivel", CampoPK.NIVEL) { onEntrada(e.copy(nivel = it)) }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    campo(R.string.pk_n_dosis, e.nDosis, "pk_n_dosis", CampoPK.N_DOSIS, Modifier.weight(1f)) { onEntrada(e.copy(nDosis = it)) }
                    campo(R.string.pk_intervalo, e.intervalo, "pk_intervalo", CampoPK.INTERVALO, Modifier.weight(1f)) { onEntrada(e.copy(intervalo = it)) }
                    campo(R.string.pk_t_final, e.tFinal, "pk_t_final", CampoPK.T_FINAL, Modifier.weight(1f)) { onEntrada(e.copy(tFinal = it)) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    campo(R.string.pk_k10, e.k10, "pk_k10", CampoPK.K10, Modifier.weight(1f)) { onEntrada(e.copy(k10 = it)) }
                    campo(R.string.pk_v, e.v, "pk_v", CampoPK.V, Modifier.weight(1f)) { onEntrada(e.copy(v = it)) }
                    if (e.via == ViaPK.ORAL) campo(R.string.pk_ka, e.ka, "pk_ka", CampoPK.KA, Modifier.weight(1f)) { onEntrada(e.copy(ka = it)) }
                }
                if (dos) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        campo(R.string.pk_k12, e.k12, "pk_k12", CampoPK.K12, Modifier.weight(1f)) { onEntrada(e.copy(k12 = it)) }
                        campo(R.string.pk_k21, e.k21, "pk_k21", CampoPK.K21, Modifier.weight(1f)) { onEntrada(e.copy(k21 = it)) }
                    }
                }
            }
        },
        resultado = { (estado.salida as? SalidaPK.Terminada)?.let { Resultados(it, guardar) } },
    )
}

@Composable
private fun textoDelError(e: SalidaPK.ErrorEntrada): String {
    val motivo = when (val m = e.motivo) {
        Motivo.Falta -> stringResource(R.string.rz_falta)
        Motivo.NoEsNumero -> stringResource(R.string.rz_no_numero)
        Motivo.NoEsEntero -> stringResource(R.string.rz_no_entero)
        is Motivo.Texto -> m.mensaje
    }
    return stringResource(R.string.rz_error_campo, stringResource(e.campo.nombre), motivo)
}

private fun fmt(x: Double?, p: Int = 5) = x?.let { "%.${p}g".formatearRaiz(it).replace('.', ',') } ?: "—"

@Composable
private fun Resultados(s: SalidaPK.Terminada, guardar: AccionGuardar?) {
    val p = s.presentacion
    val titulos = if (s.metodo == MetodoId.BIO_FARMACO_AJUSTE) R.string.pk_grafica_ajuste to R.string.pk_grafica_ajuste_log else R.string.pk_grafica_curva to R.string.pk_grafica_curva_log
    val informe = DatosInforme(R.string.mod_farmacocinetica, s.entrada?.paraInforme(textosRecursos()).orEmpty(), listOfNotNull(p?.primera?.let { titulos.first to it }, p?.segunda?.let { titulos.second to it }))
    val graficas = listOfNotNull(
        p?.primera?.let { GraficaResultado(stringResource(titulos.first), "pk_grafica_1") { alto -> LinePlot(it, stringResource(R.string.rz_grafica_descripcion, stringResource(titulos.first)), Modifier.testTag("pk_grafica_1"), alto = alto) } },
        p?.segunda?.let { GraficaResultado(stringResource(titulos.second), "pk_grafica_2") { alto -> LinePlot(it, stringResource(R.string.rz_grafica_descripcion, stringResource(titulos.second)), Modifier.testTag("pk_grafica_2"), alto = alto) } },
    )
    ResultadoModulo(s.resultado, s.duracionMs, sufijo = "_pk", guardar = guardar, informe = informe, graficas = graficas, explicacion = {
        when (val v = (s.resultado as? Resultado.Exito)?.valor) {
            is SimulacionPK -> {
                Text(stringResource(R.string.pk_res_cmax, fmt(v.cmax), fmt(v.tmax, 4)), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("pk_res_cmax"))
                Text(stringResource(R.string.pk_res_auc, fmt(v.semivida, 4), fmt(v.aucTrapecio), fmt(v.aucInfinito)), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("pk_res_auc"))
                v.estacionario?.let { ss ->
                    Text(stringResource(R.string.pk_res_estacionario, fmt(ss.cmax), fmt(ss.cmin), fmt(ss.cmedia), fmt(v.acumulacion, 4)), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("pk_res_estacionario"))
                }
            }
            is AjustePK -> {
                for (k in v.parametros.indices) {
                    val ic = v.intervalos
                    val texto = if (ic != null) stringResource(R.string.en_res_parametro_ic, v.nombres[k], fmt(v.parametros[k]), fmt(v.nivel * 100, 3), fmt(ic[k].first), fmt(ic[k].second))
                    else stringResource(R.string.en_res_parametro, v.nombres[k], fmt(v.parametros[k]))
                    Text(texto.conIndices(), style = if (k == 0) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("pk_res_param_$k"))
                }
                val terminal = if (v.modelo == ModeloPK.UN_COMPARTIMENTO) v.pk.k10 else es.rafael.calcnumerica.core.bio.Farmacocinetica.exponentes(v.pk).second
                Text(stringResource(R.string.pk_res_derivados, fmt(ln(2.0) / terminal, 4), fmt(v.pk.aclaramiento), fmt(v.r2, 6)), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("pk_res_derivados"))
            }
            else -> Unit
        }
    })
}
