package es.rafael.calcnumerica.nativa.ui.fisica

import es.rafael.calcnumerica.core.formato.formatearRaiz
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.physics.BarridoIsing
import es.rafael.calcnumerica.core.physics.Caminatas
import es.rafael.calcnumerica.core.physics.DinamicaIsing
import es.rafael.calcnumerica.core.physics.MonteCarloFisico
import es.rafael.calcnumerica.core.physics.Percolacion
import es.rafael.calcnumerica.core.physics.SimulacionIsing
import es.rafael.calcnumerica.core.plot.GraficosMC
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
import es.rafael.calcnumerica.nativa.ui.componentes.Reproductor
import es.rafael.calcnumerica.nativa.ui.componentes.ResultadoModulo
import es.rafael.calcnumerica.nativa.ui.componentes.TituloParte
import es.rafael.calcnumerica.nativa.ui.componentes.resumenDe
import es.rafael.calcnumerica.nativa.ui.componentes.textosRecursos
import es.rafael.calcnumerica.nativa.ui.graficos.LinePlot
import es.rafael.calcnumerica.nativa.ui.nombreRes
import es.rafael.calcnumerica.nativa.ui.paraInforme
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
import es.rafael.calcnumerica.nativa.ui.viewModelConSesion

/** Módulo «Física estadística» (fase 26M, nivel Avanzado). */
@Composable
fun MonteCarloScreen(onVolver: () -> Unit, viewModel: MonteCarloViewModel = viewModelConSesion { MonteCarloViewModel(it) }) {
    val estado by viewModel.estado.collectAsState()
    RecordarFormulario(estado.entrada, Formularios.FISICA_ESTADISTICA, viewModel, viewModel::cambiar)
    MonteCarloContenido(estado, viewModel::cambiar, viewModel::calcular, viewModel::cancelar, viewModel::ejemplo, AccionGuardar({ viewModel.nombreSugerido() }, viewModel::guardarComoVariable), onVolver)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MonteCarloContenido(
    estado: EstadoMC,
    onEntrada: (EntradaMC) -> Unit,
    onCalcular: () -> Unit,
    onCancelar: () -> Unit,
    onEjemplo: (EjemploMC) -> Unit,
    guardar: AccionGuardar?,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val e = estado.entrada
    val error = estado.salida as? SalidaMC.ErrorEntrada
    @Composable
    fun campo(etiqueta: Int, valor: String, tag: String, culpable: CampoMC, mod: Modifier = Modifier, alCambiar: (String) -> Unit) {
        CampoTexto(
            etiqueta = stringResource(etiqueta), valor = valor, etiquetaTest = tag, modifier = mod,
            mensajeError = error?.takeIf { it.campo == culpable }?.let { textoDelError(it) }, etiquetaError = "mc_error_entrada", alCambiar = alCambiar,
        )
    }
    val ising = e.operacion == MetodoId.FIS_ISING || e.operacion == MetodoId.FIS_ISING_BARRIDO
    PantallaModulo(
        titulo = stringResource(R.string.mod_fisica_estadistica), etiquetaPantalla = "pantalla_fisica_estadistica", prefijo = "mc", textoCalcular = stringResource(R.string.mc_calcular),
        onVolver = onVolver, onCalcular = onCalcular, calculando = estado.enCurso, onCancelar = onCancelar,
        resumen = resumenDe(stringResource(e.operacion.nombreRes()), when (e.operacion) { MetodoId.FIS_ISING -> "L = ${e.lado}, T = ${e.temperatura}"; MetodoId.FIS_ISING_BARRIDO -> "L = ${e.lado}"; MetodoId.FIS_CAMINATA -> "${e.dimension}D"; else -> "L = ${e.lado}, p = ${e.p}" }),
        claveResultado = (estado.salida as? SalidaMC.Terminada)?.takeIf { it.resultado is Resultado.Exito },
        modifier = modifier, abrirFormulario = error != null, usaAngulos = false,
        ejemplos = EjemploMC.entries.map { ej -> EjemploUi(stringResource(ej.nombre), "mc_ej_${ej.name.lowercase()}", stringResource(ej.queMuestra)) { onEjemplo(ej) } },
        formulario = {
            TituloParte(ParteFormulario.METODO)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("mc_operaciones")) {
                for (m in OPERACIONES_MC) FilterChip(selected = e.operacion == m, onClick = { onEntrada(e.copy(operacion = m)) }, label = { Text(stringResource(m.nombreRes()), fontSize = 12.sp, maxLines = 1) }, modifier = Modifier.testTag("mc_op_${m.name.lowercase()}"))
            }
            if (ising) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("mc_dinamicas")) {
                    for (d in DinamicaIsing.entries) FilterChip(selected = e.dinamica == d, onClick = { onEntrada(e.copy(dinamica = d)) }, label = { Text(stringResource(d.nombreRes), fontSize = 12.sp, maxLines = 1) }, modifier = Modifier.testTag("mc_dinamica_${d.name.lowercase()}"))
                }
            }
            EnlaceFicha(e.operacion)
            TituloParte(ParteFormulario.PROBLEMA)
            when (e.operacion) {
                MetodoId.FIS_ISING -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        campo(R.string.mc_lado, e.lado, "mc_lado", CampoMC.LADO, Modifier.weight(1f)) { onEntrada(e.copy(lado = it)) }
                        campo(R.string.mc_temperatura, e.temperatura, "mc_temperatura", CampoMC.TEMPERATURA, Modifier.weight(1f)) { onEntrada(e.copy(temperatura = it)) }
                        campo(R.string.mc_campo, e.campo, "mc_campo", CampoMC.CAMPO, Modifier.weight(1f)) { onEntrada(e.copy(campo = it)) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        campo(R.string.mc_barridos, e.barridos, "mc_barridos", CampoMC.BARRIDOS, Modifier.weight(1f)) { onEntrada(e.copy(barridos = it)) }
                        campo(R.string.mc_fotogramas, e.fotogramas, "mc_fotogramas", CampoMC.FOTOGRAMAS, Modifier.weight(1f)) { onEntrada(e.copy(fotogramas = it)) }
                        campo(R.string.mc_semilla, e.semilla, "mc_semilla", CampoMC.SEMILLA, Modifier.weight(1f)) { onEntrada(e.copy(semilla = it)) }
                    }
                }
                MetodoId.FIS_ISING_BARRIDO -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        campo(R.string.mc_lado, e.lado, "mc_lado", CampoMC.LADO, Modifier.weight(1f)) { onEntrada(e.copy(lado = it)) }
                        campo(R.string.mc_campo, e.campo, "mc_campo", CampoMC.CAMPO, Modifier.weight(1f)) { onEntrada(e.copy(campo = it)) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        campo(R.string.mc_t_min, e.tMin, "mc_t_min", CampoMC.T_MIN, Modifier.weight(1f)) { onEntrada(e.copy(tMin = it)) }
                        campo(R.string.mc_t_max, e.tMax, "mc_t_max", CampoMC.T_MAX, Modifier.weight(1f)) { onEntrada(e.copy(tMax = it)) }
                        campo(R.string.mc_n_t, e.nT, "mc_n_t", CampoMC.N_T, Modifier.weight(1f)) { onEntrada(e.copy(nT = it)) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        campo(R.string.mc_termalizacion, e.termalizacion, "mc_termalizacion", CampoMC.TERMALIZACION, Modifier.weight(1f)) { onEntrada(e.copy(termalizacion = it)) }
                        campo(R.string.mc_medida, e.medida, "mc_medida", CampoMC.MEDIDA, Modifier.weight(1f)) { onEntrada(e.copy(medida = it)) }
                        campo(R.string.mc_semilla, e.semilla, "mc_semilla", CampoMC.SEMILLA, Modifier.weight(1f)) { onEntrada(e.copy(semilla = it)) }
                    }
                }
                MetodoId.FIS_CAMINATA -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    campo(R.string.mc_dimension, e.dimension, "mc_dimension", CampoMC.DIMENSION, Modifier.weight(1f)) { onEntrada(e.copy(dimension = it)) }
                    campo(R.string.mc_pasos, e.pasos, "mc_pasos", CampoMC.PASOS, Modifier.weight(1f)) { onEntrada(e.copy(pasos = it)) }
                    campo(R.string.mc_caminantes, e.caminantes, "mc_caminantes", CampoMC.CAMINANTES, Modifier.weight(1f)) { onEntrada(e.copy(caminantes = it)) }
                    campo(R.string.mc_semilla, e.semilla, "mc_semilla", CampoMC.SEMILLA, Modifier.weight(1f)) { onEntrada(e.copy(semilla = it)) }
                }
                else -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        campo(R.string.mc_lado, e.lado, "mc_lado", CampoMC.LADO, Modifier.weight(1f)) { onEntrada(e.copy(lado = it)) }
                        campo(R.string.mc_p, e.p, "mc_p", CampoMC.P, Modifier.weight(1f)) { onEntrada(e.copy(p = it)) }
                        campo(R.string.mc_replicas, e.replicas, "mc_replicas", CampoMC.REPLICAS, Modifier.weight(1f)) { onEntrada(e.copy(replicas = it)) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        campo(R.string.mc_p_min, e.pMin, "mc_p_min", CampoMC.P_MIN, Modifier.weight(1f)) { onEntrada(e.copy(pMin = it)) }
                        campo(R.string.mc_p_max, e.pMax, "mc_p_max", CampoMC.P_MAX, Modifier.weight(1f)) { onEntrada(e.copy(pMax = it)) }
                        campo(R.string.mc_puntos, e.puntos, "mc_puntos", CampoMC.PUNTOS, Modifier.weight(1f)) { onEntrada(e.copy(puntos = it)) }
                    }
                    campo(R.string.mc_semilla, e.semilla, "mc_semilla", CampoMC.SEMILLA) { onEntrada(e.copy(semilla = it)) }
                }
            }
        },
        resultado = { (estado.salida as? SalidaMC.Terminada)?.let { Resultados(it, guardar) } },
    )
}

@Composable
private fun textoDelError(e: SalidaMC.ErrorEntrada): String {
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
private fun Resultados(s: SalidaMC.Terminada, guardar: AccionGuardar?) {
    val p = s.presentacion
    val sim = p?.ising
    val informe = DatosInforme(
        R.string.mod_fisica_estadistica, s.entrada?.paraInforme(textosRecursos()).orEmpty(),
        listOfNotNull(sim?.let { R.string.mc_grafica_espines to GraficosMC.espines(it, it.fotogramas.size - 1) }) + p?.escenas.orEmpty(),
    )
    val graficas = buildList {
        if (sim != null) add(GraficaResultado(stringResource(R.string.mc_grafica_espines), "mc_grafica_espines") { alto ->
            Column {
                var k by remember(sim) { mutableIntStateOf(sim.fotogramas.size - 1) }
                val escena = remember(sim, k) { GraficosMC.espines(sim, k) }
                val b = sim.barridosFotograma[k]
                Text(stringResource(R.string.mc_instante, b, fmt(sim.m[b], 4), fmt(sim.e[b], 4)), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("mc_instante"))
                LinePlot(escena, stringResource(R.string.rz_grafica_descripcion, stringResource(R.string.mc_grafica_espines)), Modifier.testTag("mc_grafica_espines"), alto = alto)
                Reproductor(sim.fotogramas.size, k, { k = it }, "mc", clave = sim)
            }
        })
        p?.escenas?.forEachIndexed { i, (titulo, esc) ->
            add(GraficaResultado(stringResource(titulo), "mc_grafica_$i") { alto -> LinePlot(esc, stringResource(R.string.rz_grafica_descripcion, stringResource(titulo)), Modifier.testTag("mc_grafica_$i"), alto = alto) })
        }
    }
    ResultadoModulo(s.resultado, s.duracionMs, sufijo = "_mc", guardar = guardar, informe = informe, graficas = graficas, explicacion = {
        when (val v = (s.resultado as? Resultado.Exito)?.valor) {
            is SimulacionIsing -> {
                Text(stringResource(R.string.mc_res_ising, fmt(v.m.last(), 4), fmt(v.e.last(), 5), v.m.size - 1), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("mc_res_ising"))
                if (v.campo == 0.0) Text(
                    MonteCarloFisico.onsager(v.temperatura)?.let { stringResource(R.string.mc_res_onsager, fmt(it, 5)) } ?: stringResource(R.string.mc_res_sobre_tc, fmt(MonteCarloFisico.TC, 6)),
                    style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("mc_res_onsager"),
                )
            }
            is BarridoIsing -> {
                Text(stringResource(R.string.mc_res_pico, fmt(v.tPico, 4), fmt(MonteCarloFisico.TC, 6), v.lado), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("mc_res_pico"))
                val i = v.c.indices.maxBy { v.c[it] }
                Text(stringResource(R.string.mc_res_maximos, fmt(v.c[i], 4), fmt(v.cError[i], 2), fmt(v.chi.max(), 4)), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("mc_res_maximos"))
            }
            is Caminatas -> Text(stringResource(R.string.mc_res_caminata, v.pasos, fmt(v.r2.last(), 5), fmt(v.intervalo.first, 5), fmt(v.intervalo.second, 5)), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("mc_res_caminata"))
            is Percolacion -> {
                Text(stringResource(R.string.mc_res_racimos, v.racimos, v.mayor, stringResource(if (v.atraviesa) R.string.mc_si else R.string.mc_no)), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("mc_res_racimos"))
                if (v.umbral != null) Text(stringResource(R.string.mc_res_umbral, fmt(v.umbral, 5), fmt(v.errorUmbral, 2)), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("mc_res_umbral"))
            }
            else -> Unit
        }
    })
}
