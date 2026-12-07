package es.rafael.calcnumerica.nativa.ui.quimica

import es.rafael.calcnumerica.core.formato.formatear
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
import es.rafael.calcnumerica.core.chem.EquilibrioAB
import es.rafael.calcnumerica.core.chem.ValoracionAB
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

/** Módulo «Ácido-base» (fase 26F, nivel Intermedio). */
@Composable
fun AcidoBaseScreen(onVolver: () -> Unit, viewModel: AcidoBaseViewModel = viewModelConSesion { AcidoBaseViewModel(it) }) {
    val estado by viewModel.estado.collectAsState()
    RecordarFormulario(estado.entrada, Formularios.ACIDO_BASE, viewModel, viewModel::cambiar)
    AcidoBaseContenido(estado, viewModel::cambiar, viewModel::calcular, viewModel::cancelar, viewModel::ejemplo, AccionGuardar({ viewModel.nombreSugerido() }, viewModel::guardarComoVariable), onVolver)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AcidoBaseContenido(
    estado: EstadoAcidoBase,
    onEntrada: (EntradaAcidoBase) -> Unit,
    onCalcular: () -> Unit,
    onCancelar: () -> Unit,
    onEjemplo: (EjemploAB) -> Unit,
    guardar: AccionGuardar?,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val e = estado.entrada
    val error = estado.salida as? SalidaAB.ErrorEntrada
    val valorar = e.operacion == MetodoId.QUIM_VALORACION
    @Composable
    fun campo(etiqueta: Int, valor: String, tag: String, culpable: CampoAB, mod: Modifier = Modifier, ayuda: String? = null, lineas: Int = 1, alCambiar: (String) -> Unit) {
        CampoTexto(
            etiqueta = stringResource(etiqueta), valor = valor, etiquetaTest = tag, modifier = mod,
            mensajeError = error?.takeIf { it.campo == culpable }?.let { textoDelError(it) }, etiquetaError = "ab_error_entrada",
            ayuda = ayuda, lineas = lineas, alCambiar = alCambiar,
        )
    }
    PantallaModulo(
        titulo = stringResource(R.string.mod_acido_base), etiquetaPantalla = "pantalla_acido_base", prefijo = "ab", textoCalcular = stringResource(R.string.ab_calcular),
        onVolver = onVolver, onCalcular = onCalcular, calculando = estado.enCurso, onCancelar = onCancelar,
        resumen = resumenDe(stringResource(e.operacion.nombreRes()), e.componentes.lines().firstOrNull(), if (valorar) e.titulante else null),
        claveResultado = (estado.salida as? SalidaAB.Terminada)?.takeIf { it.resultado is Resultado.Exito },
        modifier = modifier, abrirFormulario = error != null, usaAngulos = false,
        ejemplos = EjemploAB.entries.map { ej -> EjemploUi(stringResource(ej.nombre), "ab_ej_${ej.name.lowercase()}", stringResource(ej.queMuestra)) { onEjemplo(ej) } },
        formulario = {
            Text(stringResource(R.string.ab_ayuda), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("ab_ayuda"))
            TituloParte(ParteFormulario.METODO)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("ab_operaciones")) {
                for (m in OPERACIONES_ACIDO_BASE) FilterChip(selected = e.operacion == m, onClick = { onEntrada(e.copy(operacion = m)) }, label = { Text(stringResource(m.nombreRes()), fontSize = 12.sp, maxLines = 1) }, modifier = Modifier.testTag("ab_op_${m.name.lowercase()}"))
            }
            EnlaceFicha(e.operacion)
            TituloParte(ParteFormulario.PROBLEMA)
            campo(if (valorar) R.string.ab_analito else R.string.ab_componentes, e.componentes, "ab_componentes", CampoAB.COMPONENTES, ayuda = stringResource(R.string.ab_componentes_ayuda), lineas = 4) { onEntrada(e.copy(componentes = it)) }
            if (valorar) {
                campo(R.string.ab_titulante, e.titulante, "ab_titulante", CampoAB.TITULANTE) { onEntrada(e.copy(titulante = it)) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    campo(R.string.ab_v0, e.v0, "ab_v0", CampoAB.V0, Modifier.weight(1f)) { onEntrada(e.copy(v0 = it)) }
                    campo(R.string.ab_v_final, e.vFinal, "ab_v_final", CampoAB.V_FINAL, Modifier.weight(1f)) { onEntrada(e.copy(vFinal = it)) }
                    campo(R.string.ab_puntos, e.puntos, "ab_puntos", CampoAB.PUNTOS, Modifier.weight(1f)) { onEntrada(e.copy(puntos = it)) }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                campo(R.string.ab_pkw, e.pKw, "ab_pkw", CampoAB.PKW, Modifier.weight(1f), ayuda = stringResource(R.string.ab_pkw_ayuda)) { onEntrada(e.copy(pKw = it)) }
            }
        },
        resultado = { (estado.salida as? SalidaAB.Terminada)?.let { Resultados(it, guardar) } },
    )
}

@Composable
private fun textoDelError(e: SalidaAB.ErrorEntrada): String {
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
private fun Resultados(s: SalidaAB.Terminada, guardar: AccionGuardar?) {
    val p = s.presentacion
    val titulos = if (s.metodo == MetodoId.QUIM_VALORACION) R.string.ab_grafica_curva to R.string.ab_grafica_derivada else R.string.ab_grafica_especiacion to R.string.ab_grafica_especiacion
    val informe = DatosInforme(R.string.mod_acido_base, s.entrada?.paraInforme(textosRecursos()).orEmpty(), listOfNotNull(p?.primera?.let { titulos.first to it }, p?.segunda?.let { titulos.second to it }))
    val graficas = listOfNotNull(
        p?.primera?.let { GraficaResultado(stringResource(titulos.first), "ab_grafica_1") { alto -> LinePlot(it, stringResource(R.string.rz_grafica_descripcion, stringResource(titulos.first)), Modifier.testTag("ab_grafica_1"), alto = alto) } },
        p?.segunda?.let { GraficaResultado(stringResource(titulos.second), "ab_grafica_2") { alto -> LinePlot(it, stringResource(R.string.rz_grafica_descripcion, stringResource(titulos.second)), Modifier.testTag("ab_grafica_2"), alto = alto) } },
    )
    ResultadoModulo(s.resultado, s.duracionMs, sufijo = "_ab", guardar = guardar, informe = informe, graficas = graficas, explicacion = {
        when (val v = (s.resultado as? Resultado.Exito)?.valor) {
            is EquilibrioAB -> {
                Text(stringResource(R.string.ab_res_ph, fmt(v.ph, 6)), style = MaterialTheme.typography.titleMedium, modifier = Modifier.testTag("ab_res_ph"))
                Text(stringResource(R.string.ab_res_iones, fmt(v.h, 4), fmt(v.oh, 4), fmt(v.fuerzaIonica, 3)), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("ab_res_iones"))
                if (v.especies.isNotEmpty()) {
                    Text(stringResource(R.string.ab_res_especies), style = MaterialTheme.typography.labelLarge, modifier = Modifier.testTag("ab_res_especies"))
                    for ((k, esp) in v.especies.withIndex()) {
                        Text(stringResource(R.string.ab_res_especie, esp.nombre, fmt(esp.concentracion, 4), fmt(esp.fraccion * 100, 4)).conIndices(), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("ab_res_especie_$k"))
                    }
                }
            }
            is ValoracionAB -> {
                val plantilla = stringResource(R.string.ab_res_equivalencia)
                if (v.equivalencias.isEmpty()) Text(stringResource(R.string.ab_res_sin_equivalencia), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("ab_res_equivalencias"))
                else Text(
                    stringResource(R.string.ab_res_equivalencias, v.equivalencias.joinToString("; ") { plantilla.formatear(fmt(it.volumen, 6), fmt(it.ph, 4)) }),
                    style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("ab_res_equivalencias"),
                )
                Text(stringResource(R.string.ab_res_extremos, fmt(v.ph.first(), 4), fmt(v.ph.last(), 4)), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("ab_res_extremos"))
            }
            else -> Unit
        }
    })
}
