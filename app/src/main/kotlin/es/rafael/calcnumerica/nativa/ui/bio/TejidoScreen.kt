package es.rafael.calcnumerica.nativa.ui.bio

import es.rafael.calcnumerica.core.plataforma.toDouble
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import es.rafael.calcnumerica.core.bio.SimulacionTejido
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Traza
import es.rafael.calcnumerica.core.plot.Graficos2D
import es.rafael.calcnumerica.core.plot.GraficosRejilla
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.informes.DatosInforme
import es.rafael.calcnumerica.nativa.ui.Formularios
import es.rafael.calcnumerica.nativa.ui.RecordarFormulario
import es.rafael.calcnumerica.nativa.ui.componentes.AccionGuardar
import es.rafael.calcnumerica.nativa.ui.componentes.BotonExportarPng
import es.rafael.calcnumerica.nativa.ui.componentes.CabeceraModulo
import es.rafael.calcnumerica.nativa.ui.componentes.CampoTexto
import es.rafael.calcnumerica.nativa.ui.componentes.EnlaceFicha
import es.rafael.calcnumerica.nativa.ui.componentes.ParteFormulario
import es.rafael.calcnumerica.nativa.ui.componentes.Reproductor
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

/** Módulo «Autómatas y tejidos» (fases 24G y 24H, nivel Avanzado). */
@Composable
fun TejidoScreen(onVolver: () -> Unit, viewModel: TejidoViewModel = viewModelConSesion { TejidoViewModel(it) }) {
    val estado by viewModel.estado.collectAsState()
    RecordarFormulario(estado.entrada, Formularios.TEJIDO, viewModel, viewModel::cambiar)
    TejidoContenido(estado, viewModel::cambiar, viewModel::calcular, viewModel::cancelar, viewModel::ejemplo, AccionGuardar(viewModel::nombreSugerido, viewModel::guardarComoVariable), onVolver)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TejidoContenido(
    estado: EstadoTejido,
    onEntrada: (EntradaTejido) -> Unit,
    onCalcular: () -> Unit,
    onCancelar: () -> Unit,
    onEjemplo: (EjemploTej) -> Unit,
    guardar: AccionGuardar?,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val e = estado.entrada
    val error = estado.salida as? SalidaTej.ErrorEntrada
    @Composable
    fun campo(etiqueta: Int, valor: String, tag: String, culpable: CampoTej, mod: Modifier = Modifier, ayuda: Int? = null, alCambiar: (String) -> Unit) {
        CampoTexto(
            etiqueta = stringResource(etiqueta), valor = valor, etiquetaTest = tag, modifier = mod,
            mensajeError = error?.takeIf { it.campo == culpable }?.let { textoDelError(it) }, etiquetaError = "te_error_entrada",
            ayuda = ayuda?.let { stringResource(it) }, alCambiar = alCambiar,
        )
    }
    val automata = e.operacion == MetodoId.REJILLA_AUTOMATA
    PantallaModulo(
        titulo = stringResource(R.string.mod_tejido), etiquetaPantalla = "pantalla_tejido", prefijo = "te", textoCalcular = stringResource(R.string.te_calcular),
        onVolver = onVolver, onCalcular = onCalcular, calculando = estado.enCurso, onCancelar = onCancelar,
        resumen = resumenDe("${e.filas}×${e.columnas}", e.pasos, stringResource(e.operacion.nombreRes())), claveResultado = (estado.salida as? SalidaTej.Terminada)?.takeIf { it.resultado is Resultado.Exito },
        modifier = modifier, abrirFormulario = error != null, usaAngulos = false,
        ejemplos = EjemploTej.entries.map { ej -> EjemploUi(stringResource(ej.nombre), "te_ej_${ej.name.lowercase()}", stringResource(ej.queMuestra)) { onEjemplo(ej) } },
        formulario = {
            Text(stringResource(R.string.te_ayuda), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("te_ayuda"))
            TituloParte(ParteFormulario.METODO)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("te_operaciones")) {
                for (m in OPERACIONES_TEJIDO) FilterChip(selected = e.operacion == m, onClick = { onEntrada(e.copy(operacion = m)) }, label = { Text(stringResource(m.nombreRes()), fontSize = 12.sp, maxLines = 1) }, modifier = Modifier.testTag("te_op_${m.name.lowercase()}"))
            }
            EnlaceFicha(e.operacion)
            TituloParte(ParteFormulario.PROBLEMA)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                campo(R.string.te_filas, e.filas, "te_filas", CampoTej.FILAS, Modifier.weight(1f)) { onEntrada(e.copy(filas = it)) }
                campo(R.string.te_columnas, e.columnas, "te_columnas", CampoTej.COLUMNAS, Modifier.weight(1f)) { onEntrada(e.copy(columnas = it)) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                campo(if (automata) R.string.te_generaciones else R.string.te_barridos, e.pasos, "te_pasos", CampoTej.PASOS, Modifier.weight(1f)) { onEntrada(e.copy(pasos = it)) }
                campo(R.string.te_semilla, e.semilla, "te_semilla", CampoTej.SEMILLA, Modifier.weight(1f)) { onEntrada(e.copy(semilla = it)) }
            }
            FilterChip(selected = e.periodico, onClick = { onEntrada(e.copy(periodico = !e.periodico)) }, label = { Text(stringResource(R.string.te_periodico), fontSize = 12.sp) }, modifier = Modifier.testTag("te_periodico"))
            if (automata) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    campo(R.string.te_regla, e.regla, "te_regla", CampoTej.REGLA, Modifier.weight(1f), ayuda = R.string.te_regla_ayuda) { onEntrada(e.copy(regla = it)) }
                    campo(R.string.te_densidad, e.densidad, "te_densidad", CampoTej.DENSIDAD, Modifier.weight(1f)) { onEntrada(e.copy(densidad = it)) }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("te_patrones")) {
                    for (p in PatronVida.entries) FilterChip(selected = e.patron == p, onClick = { onEntrada(e.copy(patron = p)) }, label = { Text(stringResource(p.nombre), fontSize = 12.sp, maxLines = 1) }, modifier = Modifier.testTag("te_patron_${p.name.lowercase()}"))
                }
                FilterChip(selected = e.vonNeumann, onClick = { onEntrada(e.copy(vonNeumann = !e.vonNeumann)) }, label = { Text(stringResource(R.string.te_von_neumann), fontSize = 12.sp) }, modifier = Modifier.testTag("te_von_neumann"))
            } else {
                Text(stringResource(R.string.te_tejido_ayuda), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    campo(R.string.te_division_a, e.divisionA, "te_division_a", CampoTej.DIVISION_A, Modifier.weight(1f)) { onEntrada(e.copy(divisionA = it)) }
                    campo(R.string.te_muerte_a, e.muerteA, "te_muerte_a", CampoTej.MUERTE_A, Modifier.weight(1f)) { onEntrada(e.copy(muerteA = it)) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    campo(R.string.te_division_b, e.divisionB, "te_division_b", CampoTej.DIVISION_B, Modifier.weight(1f)) { onEntrada(e.copy(divisionB = it)) }
                    campo(R.string.te_muerte_b, e.muerteB, "te_muerte_b", CampoTej.MUERTE_B, Modifier.weight(1f)) { onEntrada(e.copy(muerteB = it)) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    campo(R.string.te_migracion, e.migracion, "te_migracion", CampoTej.MIGRACION, Modifier.weight(1f)) { onEntrada(e.copy(migracion = it)) }
                    campo(R.string.te_fraccion_b, e.fraccionB, "te_fraccion_b", CampoTej.FRACCION_B, Modifier.weight(1f)) { onEntrada(e.copy(fraccionB = it)) }
                    campo(R.string.te_radio, e.radio, "te_radio", CampoTej.RADIO, Modifier.weight(1f)) { onEntrada(e.copy(radio = it)) }
                }
                Text(stringResource(R.string.te_adhesion_ayuda), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    campo(R.string.te_j_aa, e.jAA, "te_j_aa", CampoTej.J_AA, Modifier.weight(1f)) { onEntrada(e.copy(jAA = it)) }
                    campo(R.string.te_j_bb, e.jBB, "te_j_bb", CampoTej.J_BB, Modifier.weight(1f)) { onEntrada(e.copy(jBB = it)) }
                    campo(R.string.te_j_ab, e.jAB, "te_j_ab", CampoTej.J_AB, Modifier.weight(1f)) { onEntrada(e.copy(jAB = it)) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    campo(R.string.te_j_medio, e.jMedio, "te_j_medio", CampoTej.J_MEDIO, Modifier.weight(1f)) { onEntrada(e.copy(jMedio = it)) }
                    campo(R.string.te_temperatura, e.temperatura, "te_temperatura", CampoTej.TEMPERATURA, Modifier.weight(1f)) { onEntrada(e.copy(temperatura = it)) }
                }
            }
        },
        resultado = {
            (estado.salida as? SalidaTej.Terminada)?.let { Resultados(it, guardar) }

        },
    )
}

@Composable
private fun textoDelError(e: SalidaTej.ErrorEntrada): String {
    val motivo = when (val m = e.motivo) {
        Motivo.Falta -> stringResource(R.string.rz_falta)
        Motivo.NoEsNumero -> stringResource(R.string.rz_no_numero)
        Motivo.NoEsEntero -> stringResource(R.string.rz_no_entero)
        is Motivo.Texto -> m.mensaje
    }
    return stringResource(R.string.rz_error_campo, stringResource(e.campo.nombre), motivo)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Resultados(s: SalidaTej.Terminada, guardar: AccionGuardar?) {
    val p = s.presentacion
    val graficas = listOfNotNull(p?.let { R.string.te_grafica_recuentos to it.recuentos }, p?.crecimiento?.let { R.string.te_grafica_crecimiento to it }, p?.forma?.let { R.string.te_grafica_forma to it }, p?.grupos?.let { R.string.te_grafica_grupos to it })
    val informe = DatosInforme(R.string.mod_tejido, s.entrada?.paraInforme(textosRecursos()).orEmpty(), graficas)
    val tejido = (s.resultado as? Resultado.Exito)?.valor as? SimulacionTejido
    val graficasAntes = buildList {                    if (p != null) {
                        val ev = p.evolucion
                        val automata = s.metodo == MetodoId.REJILLA_AUTOMATA
                        add(GraficaResultado(stringResource(R.string.te_grafica_rejilla), "te_grafica_rejilla") { alto ->
                 Column {
                            var k by remember(ev) { mutableIntStateOf(ev.fotogramas.size - 1) }
                            val escena = remember(ev, k) { GraficosRejilla.fotograma(ev, k) }
                            Text(stringResource(if (automata) R.string.te_instante_generacion else R.string.te_instante_barrido, ev.pasos[k], ev.recuentos[ev.pasos[k]].drop(1).sum()), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("te_instante"))
                            LinePlot(escena, stringResource(R.string.rz_grafica_descripcion, stringResource(R.string.te_grafica_rejilla)), Modifier.testTag("te_grafica_rejilla"), alto = alto)
                            Reproductor(ev.fotogramas.size, k, { k = it }, "te", clave = ev)
                            BotonExportarPng({ GraficosRejilla.fotograma(ev, k) }, "rejilla.png", "te_exportar_png")
                        }
                })
                        add(GraficaResultado(stringResource(R.string.te_grafica_recuentos), "te_grafica_recuentos") { alto ->
                 Column {
                            if (!automata) FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(stringResource(R.string.te_leyenda_a), color = Color(GraficosRejilla.paleta(3)[1]), fontSize = 13.sp)
                                Text(stringResource(R.string.te_leyenda_b), color = Color(GraficosRejilla.paleta(3)[2]), fontSize = 13.sp)
                            }
                            LinePlot(p.recuentos, stringResource(R.string.rz_grafica_descripcion, stringResource(R.string.te_grafica_recuentos)), Modifier.testTag("te_grafica_recuentos"), alto = alto)
                            val cols = listOf(stringResource(R.string.te_col_paso)) + (0 until ev.estados).map { stringResource(R.string.te_col_estado, it) }
                            TablaTraza(Traza(cols, ev.recuentos.indices.map { k -> DoubleArray(ev.estados + 1) { c -> if (c == 0) k.toDouble() else ev.recuentos[k][c - 1].toDouble() } }), Modifier.testTag("te_tabla_recuentos"), maxFilas = 50, exportar = "recuentos.csv")
                        }
                })
                        if (tejido != null) {
                            p.crecimiento?.let { esc ->

                                add(GraficaResultado(stringResource(R.string.te_grafica_crecimiento), "te_grafica_crecimiento") { alto ->
                 Column {
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Text(stringResource(R.string.te_leyenda_area), color = Color(Graficos2D.color(0)), fontSize = 13.sp)
                                        Text(stringResource(R.string.te_leyenda_nacimientos), color = Color(Graficos2D.color(2)), fontSize = 13.sp)
                                        Text(stringResource(R.string.te_leyenda_muertes), color = Color(Graficos2D.color(3)), fontSize = 13.sp)
                                    }
                                    LinePlot(esc, stringResource(R.string.rz_grafica_descripcion, stringResource(R.string.te_grafica_crecimiento)), Modifier.testTag("te_grafica_crecimiento"), alto = alto)
                                }
                })
        }
                            p.forma?.let { esc ->

                                add(GraficaResultado(stringResource(R.string.te_grafica_forma), "te_grafica_forma") { alto ->
                 Column {
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Text(stringResource(R.string.te_leyenda_compacidad), color = Color(Graficos2D.color(4)), fontSize = 13.sp)
                                        if (tejido.mezcla != null) Text(stringResource(R.string.te_leyenda_mezcla), color = Color(Graficos2D.color(1)), fontSize = 13.sp)
                                    }
                                    LinePlot(esc, stringResource(R.string.rz_grafica_descripcion, stringResource(R.string.te_grafica_forma)), Modifier.testTag("te_grafica_forma"), alto = alto)
                                }
                })
        }
                            p.grupos?.let { esc ->
         add(GraficaResultado(stringResource(R.string.te_grafica_grupos), "te_grafica_grupos") { alto ->
                 Column { LinePlot(esc, stringResource(R.string.rz_grafica_descripcion, stringResource(R.string.te_grafica_grupos)), Modifier.testTag("te_grafica_grupos"), alto = alto) }
                }) 
        }
        }
        }
    }
    // el resumen de células y el índice de mezcla, dentro de la tarjeta del resultado (no sueltos bajo las gráficas)
    ResultadoModulo(
        s.resultado, s.duracionMs, sufijo = "_te", guardar = guardar, informe = informe, graficas = graficasAntes,
        explicacion = if (p != null && tejido != null) ({
            val ultimo = tejido.area.size - 1
            Text(
                stringResource(R.string.te_resumen, tejido.area[0], tejido.area[ultimo], tejido.nacimientos[ultimo], tejido.muertes[ultimo], tejido.compacidad[ultimo].cifras(), tejido.grupos.size),
                style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("te_resumen"),
            )
            tejido.mezcla?.let { Text(stringResource(R.string.te_mezcla, it.first().cifras(), it.last().cifras()), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("te_mezcla")) }
        }) else null,
    )
}
