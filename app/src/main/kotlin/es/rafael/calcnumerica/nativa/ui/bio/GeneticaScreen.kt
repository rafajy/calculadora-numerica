package es.rafael.calcnumerica.nativa.ui.bio

import es.rafael.calcnumerica.core.formato.formatearRaiz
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
import es.rafael.calcnumerica.core.bio.ContrasteHardyWeinberg
import es.rafael.calcnumerica.core.bio.SeleccionGenetica
import es.rafael.calcnumerica.core.bio.WrightFisher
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

/** Módulo «Genética de poblaciones» (fase 26G, nivel Intermedio). */
@Composable
fun GeneticaScreen(onVolver: () -> Unit, viewModel: GeneticaViewModel = viewModelConSesion { GeneticaViewModel(it) }) {
    val estado by viewModel.estado.collectAsState()
    RecordarFormulario(estado.entrada, Formularios.GENETICA, viewModel, viewModel::cambiar)
    GeneticaContenido(estado, viewModel::cambiar, viewModel::calcular, viewModel::cancelar, viewModel::ejemplo, AccionGuardar({ viewModel.nombreSugerido() }, viewModel::guardarComoVariable), onVolver)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GeneticaContenido(
    estado: EstadoGenetica,
    onEntrada: (EntradaGenetica) -> Unit,
    onCalcular: () -> Unit,
    onCancelar: () -> Unit,
    onEjemplo: (EjemploGen) -> Unit,
    guardar: AccionGuardar?,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val e = estado.entrada
    val error = estado.salida as? SalidaGen.ErrorEntrada
    @Composable
    fun campo(etiqueta: Int, valor: String, tag: String, culpable: CampoGen, mod: Modifier = Modifier, ayuda: Int? = null, alCambiar: (String) -> Unit) {
        CampoTexto(
            etiqueta = stringResource(etiqueta), valor = valor, etiquetaTest = tag, modifier = mod,
            mensajeError = error?.takeIf { it.campo == culpable }?.let { textoDelError(it) }, etiquetaError = "ge_error_entrada",
            ayuda = ayuda?.let { stringResource(it) }, alCambiar = alCambiar,
        )
    }
    PantallaModulo(
        titulo = stringResource(R.string.mod_genetica), etiquetaPantalla = "pantalla_genetica", prefijo = "ge", textoCalcular = stringResource(R.string.ge_calcular),
        onVolver = onVolver, onCalcular = onCalcular, calculando = estado.enCurso, onCancelar = onCancelar,
        resumen = resumenDe(e.nAA.siUsa(e.operacion == MetodoId.BIO_HARDY_WEINBERG), e.nAa.siUsa(e.operacion == MetodoId.BIO_HARDY_WEINBERG), e.naa.siUsa(e.operacion == MetodoId.BIO_HARDY_WEINBERG), e.p0.siUsa(e.operacion != MetodoId.BIO_HARDY_WEINBERG), stringResource(e.operacion.nombreRes())), claveResultado = (estado.salida as? SalidaGen.Terminada)?.takeIf { it.resultado is Resultado.Exito },
        modifier = modifier, abrirFormulario = error != null, usaAngulos = false,
        ejemplos = EjemploGen.entries.map { ej -> EjemploUi(stringResource(ej.nombre), "ge_ej_${ej.name.lowercase()}", stringResource(ej.queMuestra)) { onEjemplo(ej) } },
        formulario = {
            Text(stringResource(R.string.ge_ayuda), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("ge_ayuda"))
            TituloParte(ParteFormulario.METODO)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("ge_operaciones")) {
                for (m in OPERACIONES_GENETICA) FilterChip(selected = e.operacion == m, onClick = { onEntrada(e.copy(operacion = m)) }, label = { Text(stringResource(m.nombreRes()), fontSize = 12.sp, maxLines = 1) }, modifier = Modifier.testTag("ge_op_${m.name.lowercase()}"))
            }
            EnlaceFicha(e.operacion)
            TituloParte(ParteFormulario.PROBLEMA)
            if (e.operacion == MetodoId.BIO_HARDY_WEINBERG) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    campo(R.string.ge_naa, e.nAA, "ge_naa", CampoGen.N_AA, Modifier.weight(1f)) { onEntrada(e.copy(nAA = it)) }
                    campo(R.string.ge_naa_het, e.nAa, "ge_naa_het", CampoGen.N_AA_HET, Modifier.weight(1f)) { onEntrada(e.copy(nAa = it)) }
                    campo(R.string.ge_naa_rec, e.naa, "ge_naa_rec", CampoGen.N_AA_REC, Modifier.weight(1f)) { onEntrada(e.copy(naa = it)) }
                }
            } else {
                Text(stringResource(R.string.ge_formula_seleccion), style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    campo(R.string.ge_p0, e.p0, "ge_p0", CampoGen.P0, Modifier.weight(1f)) { onEntrada(e.copy(p0 = it)) }
                    campo(R.string.ge_eficacias, e.eficacias, "ge_eficacias", CampoGen.EFICACIAS, Modifier.weight(2f)) { onEntrada(e.copy(eficacias = it)) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    campo(R.string.ge_mu, e.mu, "ge_mu", CampoGen.MU, Modifier.weight(1f)) { onEntrada(e.copy(mu = it)) }
                    campo(R.string.ge_nu, e.nu, "ge_nu", CampoGen.NU, Modifier.weight(1f)) { onEntrada(e.copy(nu = it)) }
                    campo(R.string.ge_generaciones, e.generaciones, "ge_generaciones", CampoGen.GENERACIONES, Modifier.weight(1f)) { onEntrada(e.copy(generaciones = it)) }
                }
                if (e.operacion == MetodoId.BIO_WRIGHT_FISHER) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        campo(R.string.ge_n, e.n, "ge_n", CampoGen.N, Modifier.weight(1f)) { onEntrada(e.copy(n = it)) }
                        campo(R.string.ge_replicas, e.replicas, "ge_replicas", CampoGen.REPLICAS, Modifier.weight(1f)) { onEntrada(e.copy(replicas = it)) }
                        campo(R.string.ge_semilla, e.semilla, "ge_semilla", CampoGen.SEMILLA, Modifier.weight(1f)) { onEntrada(e.copy(semilla = it)) }
                    }
                }
            }
        },
        resultado = {
            (estado.salida as? SalidaGen.Terminada)?.let { Resultados(it, guardar) }

        },
    )
}

@Composable
private fun textoDelError(e: SalidaGen.ErrorEntrada): String {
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
private fun Resultados(s: SalidaGen.Terminada, guardar: AccionGuardar?) {
    val p = s.presentacion
    val titulos = when (s.metodo) {
        MetodoId.BIO_HARDY_WEINBERG -> R.string.ge_grafica_hw to R.string.ge_grafica_hw
        MetodoId.BIO_SELECCION -> R.string.ge_grafica_seleccion to R.string.ge_grafica_seleccion
        else -> R.string.ge_grafica_trayectorias to R.string.ge_grafica_tiempos
    }
    val informe = DatosInforme(R.string.mod_genetica, s.entrada?.paraInforme(textosRecursos()).orEmpty(), listOfNotNull(p?.primera?.let { titulos.first to it }, p?.segunda?.let { titulos.second to it }))
    // fase 29C: las gráficas, en el carrusel
    val graficas = listOfNotNull(
        p?.primera?.let { GraficaResultado(stringResource(titulos.first), "ge_grafica_1") { alto -> LinePlot(it, stringResource(R.string.rz_grafica_descripcion, stringResource(titulos.first)), Modifier.testTag("ge_grafica_1"), alto = alto) } },
        p?.segunda?.let { GraficaResultado(stringResource(titulos.second), "ge_grafica_2") { alto -> LinePlot(it, stringResource(R.string.rz_grafica_descripcion, stringResource(titulos.second)), Modifier.testTag("ge_grafica_2"), alto = alto) } },
    )
    ResultadoModulo(s.resultado, s.duracionMs, sufijo = "_ge", guardar = guardar, informe = informe, graficas = graficas, explicacion = {
            when (val v = (s.resultado as? Resultado.Exito)?.valor) {
                is ContrasteHardyWeinberg -> {
                    Text(stringResource(R.string.ge_res_hw, fmt(v.p, 6), fmt(v.chi2, 5), fmt(v.pValorChi2, 4), fmt(v.pValorExacto, 4)), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("ge_res_hw"))
                    Text(stringResource(R.string.ge_res_esperados, v.esperados.joinToString("; ") { fmt(it, 6) }), style = MaterialTheme.typography.bodySmall)
                    Text(stringResource(if (v.pValorExacto < 0.05) R.string.ge_res_rechaza else R.string.ge_res_no_rechaza), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("ge_res_veredicto"))
                }
                is SeleccionGenetica -> {
                    Text(stringResource(R.string.ge_res_final, fmt(v.p.last(), 8)), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("ge_res_final"))
                    if (v.equilibrios.isNotEmpty()) {
                        val estable = stringResource(R.string.ge_estable)
                        val inestable = stringResource(R.string.ge_inestable)
                        Text(
                            stringResource(R.string.ge_res_equilibrios, v.equilibrios.joinToString("; ") { "${fmt(it.p, 6)} (" + (if (it.estable) estable else inestable) + ")" }),
                            style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("ge_res_equilibrios"),
                        )
                    }
                }
                is WrightFisher -> {
                    Text(stringResource(R.string.ge_res_fijacion, fmt(v.probabilidadFijacion, 4), fmt(v.intervalo.first, 4), fmt(v.intervalo.second, 4), v.fijadas, v.replicas), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("ge_res_fijacion"))
                    v.tiempoMedioFijacion?.let { Text(stringResource(R.string.ge_res_tiempo, fmt(it, 5)), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("ge_res_tiempo")) }
                }
                else -> Unit
            }
        })
}
