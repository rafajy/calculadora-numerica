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
import es.rafael.calcnumerica.core.bio.AjusteDosis
import es.rafael.calcnumerica.core.bio.AjusteEnzima
import es.rafael.calcnumerica.core.bio.ModeloEnzima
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
import es.rafael.calcnumerica.nativa.ui.graficos.LinePlot
import es.rafael.calcnumerica.nativa.ui.nombreRes
import es.rafael.calcnumerica.nativa.ui.paraInforme
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
import es.rafael.calcnumerica.nativa.ui.viewModelConSesion

/** Módulo «Cinética enzimática» (fase 26C, nivel Simple). */
@Composable
fun EnzimasScreen(onVolver: () -> Unit, viewModel: EnzimasViewModel = viewModelConSesion { EnzimasViewModel(it) }) {
    val estado by viewModel.estado.collectAsState()
    RecordarFormulario(estado.entrada, Formularios.ENZIMAS, viewModel, viewModel::cambiar)
    EnzimasContenido(estado, viewModel::cambiar, viewModel::calcular, viewModel::cancelar, viewModel::ejemplo, AccionGuardar({ viewModel.nombreSugerido() }, viewModel::guardarComoVariable), onVolver)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EnzimasContenido(
    estado: EstadoEnzimas,
    onEntrada: (EntradaEnzimas) -> Unit,
    onCalcular: () -> Unit,
    onCancelar: () -> Unit,
    onEjemplo: (EjemploEnz) -> Unit,
    guardar: AccionGuardar?,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val e = estado.entrada
    val error = estado.salida as? SalidaEnz.ErrorEntrada
    val dosis = e.operacion == MetodoId.BIO_DOSIS_RESPUESTA
    @Composable
    fun campo(etiqueta: Int, valor: String, tag: String, culpable: CampoEnz, mod: Modifier = Modifier, ayuda: String? = null, lineas: Int = 1, alCambiar: (String) -> Unit) {
        CampoTexto(
            etiqueta = stringResource(etiqueta), valor = valor, etiquetaTest = tag, modifier = mod,
            mensajeError = error?.takeIf { it.campo == culpable }?.let { textoDelError(it) }, etiquetaError = "en_error_entrada",
            ayuda = ayuda, lineas = lineas, alCambiar = alCambiar,
        )
    }
    PantallaModulo(
        titulo = stringResource(R.string.mod_enzimas), etiquetaPantalla = "pantalla_enzimas", prefijo = "en", textoCalcular = stringResource(R.string.en_calcular),
        onVolver = onVolver, onCalcular = onCalcular, calculando = estado.enCurso, onCancelar = onCancelar,
        resumen = resumenDe(stringResource(e.operacion.nombreRes()), if (dosis) "" else stringResource(e.modelo.nombreRes), (if (dosis) e.dosis else e.datos).lines().size.toString()),
        claveResultado = (estado.salida as? SalidaEnz.Terminada)?.takeIf { it.resultado is Resultado.Exito },
        modifier = modifier, abrirFormulario = error != null, usaAngulos = false,
        ejemplos = EjemploEnz.entries.map { ej -> EjemploUi(stringResource(ej.nombre), "en_ej_${ej.name.lowercase()}", stringResource(ej.queMuestra)) { onEjemplo(ej) } },
        formulario = {
            Text(stringResource(R.string.en_ayuda), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("en_ayuda"))
            TituloParte(ParteFormulario.METODO)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("en_operaciones")) {
                for (m in OPERACIONES_ENZIMAS) FilterChip(selected = e.operacion == m, onClick = { onEntrada(e.copy(operacion = m)) }, label = { Text(stringResource(m.nombreRes()), fontSize = 12.sp, maxLines = 1) }, modifier = Modifier.testTag("en_op_${m.name.lowercase()}"))
            }
            if (!dosis) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("en_modelos")) {
                    for (m in ModeloEnzima.entries) FilterChip(selected = e.modelo == m, onClick = { onEntrada(e.copy(modelo = m)) }, label = { Text(stringResource(m.nombreRes), fontSize = 12.sp, maxLines = 1) }, modifier = Modifier.testTag("en_modelo_${m.name.lowercase()}"))
                }
            }
            EnlaceFicha(e.operacion)
            TituloParte(ParteFormulario.PROBLEMA)
            if (dosis) {
                campo(R.string.en_dosis, e.dosis, "en_dosis", CampoEnz.DOSIS, ayuda = stringResource(R.string.en_dosis_ayuda), lineas = 6) { onEntrada(e.copy(dosis = it)) }
            } else {
                Text(stringResource(R.string.en_formula, stringResource(e.modelo.formula)), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("en_formula"))
                campo(
                    R.string.en_datos, e.datos, "en_datos", CampoEnz.DATOS, lineas = 6,
                    ayuda = stringResource(if (e.modelo.conInhibidor) R.string.en_datos_ayuda_inhibidor else R.string.en_datos_ayuda),
                ) { onEntrada(e.copy(datos = it)) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                campo(R.string.en_nivel, e.nivel, "en_nivel", CampoEnz.NIVEL, Modifier.weight(1f)) { onEntrada(e.copy(nivel = it)) }
            }
        },
        resultado = { (estado.salida as? SalidaEnz.Terminada)?.let { Resultados(it, guardar) } },
    )
}

/** La fórmula de cada modelo (bajo los modelos). */
private val ModeloEnzima.formula: Int
    get() = when (this) {
        ModeloEnzima.MICHAELIS_MENTEN -> R.string.en_formula_mm
        ModeloEnzima.COMPETITIVA -> R.string.en_formula_competitiva
        ModeloEnzima.NO_COMPETITIVA -> R.string.en_formula_no_competitiva
        ModeloEnzima.ACOMPETITIVA -> R.string.en_formula_acompetitiva
        ModeloEnzima.HILL -> R.string.en_formula_hill
    }

@Composable
private fun textoDelError(e: SalidaEnz.ErrorEntrada): String {
    val motivo = when (val m = e.motivo) {
        Motivo.Falta -> stringResource(R.string.rz_falta)
        Motivo.NoEsNumero -> stringResource(R.string.rz_no_numero)
        Motivo.NoEsEntero -> stringResource(R.string.rz_no_entero)
        is Motivo.Texto -> m.mensaje
    }
    return stringResource(R.string.rz_error_campo, stringResource(e.campo.nombre), motivo)
}

private fun fmt(x: Double?, p: Int = 5) = x?.let { "%.${p}g".formatearRaiz(it).replace('.', ',') } ?: "—"

/** «nombre = valor (IC n %: a … b)» de cada parámetro. */
@Composable
private fun Parametros(nombres: List<String>, p: DoubleArray, ic: List<Pair<Double, Double>>?, nivel: Double, tag: String) {
    for (k in p.indices) {
        val texto = ic?.let { stringResource(R.string.en_res_parametro_ic, nombres[k], fmt(p[k]), fmt(nivel * 100, 3), fmt(it[k].first), fmt(it[k].second)) }
            ?: stringResource(R.string.en_res_parametro, nombres[k], fmt(p[k]))
        Text(texto, style = if (k == 0) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("${tag}_$k"))
    }
}

@Composable
private fun Resultados(s: SalidaEnz.Terminada, guardar: AccionGuardar?) {
    val p = s.presentacion
    val titulos = if (s.metodo == MetodoId.BIO_DOSIS_RESPUESTA) R.string.en_grafica_dosis to R.string.en_grafica_dosis else R.string.en_grafica_velocidad to R.string.en_grafica_reciproca
    val informe = DatosInforme(R.string.mod_enzimas, s.entrada?.paraInforme(textosRecursos()).orEmpty(), listOfNotNull(p?.primera?.let { titulos.first to it }, p?.segunda?.let { titulos.second to it }))
    val graficas = listOfNotNull(
        p?.primera?.let { GraficaResultado(stringResource(titulos.first), "en_grafica_1") { alto -> LinePlot(it, stringResource(R.string.rz_grafica_descripcion, stringResource(titulos.first)), Modifier.testTag("en_grafica_1"), alto = alto) } },
        p?.segunda?.let { GraficaResultado(stringResource(titulos.second), "en_grafica_2") { alto -> LinePlot(it, stringResource(R.string.rz_grafica_descripcion, stringResource(titulos.second)), Modifier.testTag("en_grafica_2"), alto = alto) } },
    )
    ResultadoModulo(s.resultado, s.duracionMs, sufijo = "_en", guardar = guardar, informe = informe, graficas = graficas, explicacion = {
        when (val v = (s.resultado as? Resultado.Exito)?.valor) {
            is AjusteEnzima -> {
                Parametros(v.modelo.nombres, v.parametros, v.intervalos, v.nivel, "en_res_param")
                Text(stringResource(R.string.en_res_ajuste, fmt(v.r2, 6), fmt(v.sumaCuadrados, 4), v.v.size), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("en_res_ajuste"))
                if (v.modelo == ModeloEnzima.MICHAELIS_MENTEN) {
                    val lb = v.lineweaverBurk
                    val eh = v.eadieHofstee
                    Text(
                        stringResource(R.string.en_res_linealizadas, lb?.let { fmt(it[0]) } ?: "—", lb?.let { fmt(it[1]) } ?: "—", eh?.let { fmt(it[0]) } ?: "—", eh?.let { fmt(it[1]) } ?: "—"),
                        style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("en_res_linealizadas"),
                    )
                    Text(stringResource(R.string.en_res_recomendacion), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            is AjusteDosis -> {
                val nombres = listOf(stringResource(R.string.en_minimo), stringResource(R.string.en_maximo), if (v.creciente) "EC50" else "IC50", stringResource(R.string.en_pendiente))
                // la EC50 primero (es el resultado principal)
                val orden = intArrayOf(2, 3, 0, 1)
                Parametros(orden.map { nombres[it] }, DoubleArray(4) { v.parametros[orden[it]] }, v.intervalos?.let { ic -> orden.map { ic[it] } }, v.nivel, "en_res_dosis")
                Text(stringResource(R.string.en_res_ajuste, fmt(v.r2, 6), fmt(v.sumaCuadrados, 4), v.respuesta.size), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("en_res_ajuste"))
            }
            else -> Unit
        }
    })
}
