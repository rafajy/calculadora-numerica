package es.rafael.calcnumerica.nativa.ui.fisica

import es.rafael.calcnumerica.core.formato.formatearRaiz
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Traza
import es.rafael.calcnumerica.core.physics.ModosNormales
import es.rafael.calcnumerica.core.physics.RespuestaFrecuencia
import es.rafael.calcnumerica.core.physics.RespuestaOsciladores
import es.rafael.calcnumerica.core.plot.Graficos2D
import es.rafael.calcnumerica.core.plot.GraficosFisica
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
import es.rafael.calcnumerica.nativa.ui.componentes.TablaTraza
import es.rafael.calcnumerica.nativa.ui.componentes.TituloParte
import es.rafael.calcnumerica.nativa.ui.componentes.textosRecursos
import es.rafael.calcnumerica.nativa.ui.graficos.LinePlot
import es.rafael.calcnumerica.nativa.ui.nombreRes
import es.rafael.calcnumerica.nativa.ui.paraInforme
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
import es.rafael.calcnumerica.nativa.ui.viewModelConSesion

/** Módulo «Osciladores acoplados» (fase 23E, nivel Intermedio). */
@Composable
fun OsciladoresScreen(onVolver: () -> Unit, viewModel: OsciladoresViewModel = viewModelConSesion { OsciladoresViewModel(it) }) {
    val estado by viewModel.estado.collectAsState()
    RecordarFormulario(estado.entrada, Formularios.OSCILADORES, viewModel, viewModel::cambiar)
    OsciladoresContenido(estado, viewModel::cambiar, viewModel::calcular, viewModel::cancelar, viewModel::ejemplo, AccionGuardar(viewModel::nombreSugerido, viewModel::guardarComoVariable), onVolver)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OsciladoresContenido(
    estado: EstadoOsciladores,
    onEntrada: (EntradaOsciladores) -> Unit,
    onCalcular: () -> Unit,
    onCancelar: () -> Unit,
    onEjemplo: (EjemploOsc) -> Unit,
    guardar: AccionGuardar?,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val e = estado.entrada
    val error = estado.salida as? SalidaOsc.ErrorEntrada
    @Composable
    fun campo(etiqueta: Int, valor: String, tag: String, culpable: CampoOsc, mod: Modifier = Modifier, ayuda: Int? = null, lineas: Int = 1, alCambiar: (String) -> Unit) {
        CampoTexto(
            etiqueta = stringResource(etiqueta), valor = valor, etiquetaTest = tag, modifier = mod,
            mensajeError = error?.takeIf { it.campo == culpable }?.let { textoDelError(it) }, etiquetaError = "os_error_entrada",
            ayuda = ayuda?.let { stringResource(it) }, lineas = lineas, alCambiar = alCambiar,
        )
    }
    PantallaModulo(
        titulo = stringResource(R.string.mod_osciladores), etiquetaPantalla = "pantalla_osciladores", prefijo = "os", textoCalcular = stringResource(R.string.os_calcular),
        onVolver = onVolver, onCalcular = onCalcular, calculando = estado.enCurso, onCancelar = onCancelar,
        resumen = resumenDe(e.masas, e.resortes, e.amortiguadores, stringResource(e.operacion.nombreRes())), claveResultado = (estado.salida as? SalidaOsc.Terminada)?.takeIf { it.resultado is Resultado.Exito },
        modifier = modifier, abrirFormulario = error != null, usaAngulos = false,
        ejemplos = EjemploOsc.entries.map { ej -> EjemploUi(stringResource(ej.nombre), "os_ej_${ej.name.lowercase()}", stringResource(ej.queMuestra)) { onEjemplo(ej) } },
        formulario = {
            Text(stringResource(R.string.os_ayuda), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("os_ayuda"))
            TituloParte(ParteFormulario.PROBLEMA)
            Text(stringResource(R.string.os_forma), style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for ((t, nombre) in listOf(TipoSistemaOsc.CADENA to R.string.os_cadena, TipoSistemaOsc.MATRICES to R.string.os_matrices)) {
                    FilterChip(selected = e.tipo == t, onClick = { onEntrada(e.copy(tipo = t)) }, label = { Text(stringResource(nombre), fontSize = 12.sp) }, modifier = Modifier.testTag("os_tipo_${t.name.lowercase()}"))
                }
            }
            if (e.tipo == TipoSistemaOsc.CADENA) {
                campo(R.string.os_masas, e.masas, "os_masas", CampoOsc.MASAS) { onEntrada(e.copy(masas = it)) }
                campo(R.string.os_resortes, e.resortes, "os_resortes", CampoOsc.RESORTES, ayuda = R.string.os_resortes_ayuda) { onEntrada(e.copy(resortes = it)) }
                campo(R.string.os_amortiguadores, e.amortiguadores, "os_amortiguadores", CampoOsc.AMORTIGUADORES, ayuda = R.string.os_amortiguadores_ayuda) { onEntrada(e.copy(amortiguadores = it)) }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = e.izquierdaFija, onClick = { onEntrada(e.copy(izquierdaFija = !e.izquierdaFija)) }, label = { Text(stringResource(R.string.os_izquierda_fija), fontSize = 12.sp) }, modifier = Modifier.testTag("os_izquierda_fija"))
                    FilterChip(selected = e.derechaFija, onClick = { onEntrada(e.copy(derechaFija = !e.derechaFija)) }, label = { Text(stringResource(R.string.os_derecha_fija), fontSize = 12.sp) }, modifier = Modifier.testTag("os_derecha_fija"))
                }
            } else {
                Text(stringResource(R.string.os_matrices_ayuda), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                campo(R.string.os_m, e.matrizM, "os_m", CampoOsc.M) { onEntrada(e.copy(matrizM = it)) }
                campo(R.string.os_k, e.matrizK, "os_k", CampoOsc.K) { onEntrada(e.copy(matrizK = it)) }
                campo(R.string.os_c, e.matrizC, "os_c", CampoOsc.C) { onEntrada(e.copy(matrizC = it)) }
            }
            TituloParte(ParteFormulario.METODO)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("os_operaciones")) {
                for (m in OPERACIONES_OSCILADORES) FilterChip(selected = e.operacion == m, onClick = { onEntrada(e.copy(operacion = m)) }, label = { Text(stringResource(m.nombreRes()), fontSize = 12.sp, maxLines = 1) }, modifier = Modifier.testTag("os_op_${m.name.lowercase()}"))
            }
            EnlaceFicha(e.operacion)
            when (e.operacion) {
                MetodoId.FIS_RESPUESTA_OSCILADORES -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        campo(R.string.os_q0, e.q0, "os_q0", CampoOsc.Q0, Modifier.weight(1f)) { onEntrada(e.copy(q0 = it)) }
                        campo(R.string.os_v0, e.v0, "os_v0", CampoOsc.V0, Modifier.weight(1f)) { onEntrada(e.copy(v0 = it)) }
                    }
                    campo(R.string.os_fuerzas, e.fuerzas, "os_fuerzas", CampoOsc.FUERZAS, ayuda = R.string.os_fuerzas_ayuda) { onEntrada(e.copy(fuerzas = it)) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        campo(R.string.os_t1, e.t1, "os_t1", CampoOsc.T1, Modifier.weight(1f)) { onEntrada(e.copy(t1 = it)) }
                        campo(R.string.os_paso, e.paso, "os_paso", CampoOsc.PASO, Modifier.weight(1f)) { onEntrada(e.copy(paso = it)) }
                    }
                    Text(stringResource(R.string.os_temporal_ayuda), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                MetodoId.FIS_RESPUESTA_FRECUENCIA -> {
                    campo(R.string.os_f0, e.f0, "os_f0", CampoOsc.F0, ayuda = R.string.os_f0_ayuda) { onEntrada(e.copy(f0 = it)) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        campo(R.string.os_w_desde, e.wDesde, "os_w_desde", CampoOsc.W_DESDE, Modifier.weight(1f)) { onEntrada(e.copy(wDesde = it)) }
                        campo(R.string.os_w_hasta, e.wHasta, "os_w_hasta", CampoOsc.W_HASTA, Modifier.weight(1f)) { onEntrada(e.copy(wHasta = it)) }
                        campo(R.string.os_puntos, e.puntos, "os_puntos", CampoOsc.PUNTOS, Modifier.weight(1f)) { onEntrada(e.copy(puntos = it)) }
                    }
                }
                else -> Text(stringResource(R.string.os_modos_ayuda), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        resultado = {
            (estado.salida as? SalidaOsc.Terminada)?.let { Resultados(it, guardar) }

        },
    )
}

@Composable
private fun textoDelError(e: SalidaOsc.ErrorEntrada): String {
    val motivo = when (val m = e.motivo) {
        Motivo.Falta -> stringResource(R.string.rz_falta)
        Motivo.NoEsNumero -> stringResource(R.string.rz_no_numero)
        Motivo.NoEsEntero -> stringResource(R.string.rz_no_entero)
        is Motivo.Texto -> m.mensaje
    }
    return stringResource(R.string.rz_error_campo, stringResource(e.campo.nombre), motivo)
}

private fun fmt(x: Double, p: Int = 6) = "%.${p}g".formatearRaiz(x).replace('.', ',')

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Resultados(s: SalidaOsc.Terminada, guardar: AccionGuardar?) {
    val p = s.presentacion
    val graficas = listOfNotNull(p?.escena?.let { R.string.os_grafica to it }, p?.escenaEnergia?.let { R.string.os_grafica_energia to it })
    val informe = DatosInforme(R.string.mod_osciladores, s.entrada?.paraInforme(textosRecursos()).orEmpty(), graficas)
    val graficasAntes = buildList {                    when (val v = (s.resultado as? Resultado.Exito)?.valor) { is ModosNormales ->
         {
                            p?.escena?.let { esc ->

                                add(GraficaResultado(stringResource(R.string.os_grafica_modos), "os_grafica") { alto ->
                 Column {
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.testTag("os_leyenda")) {
                                        for (j in 0 until minOf(v.omegas.tamano, GraficosFisica.MAX_CURVAS)) Text(stringResource(R.string.os_leyenda_modo, j + 1), color = Color(Graficos2D.color(j)), fontSize = 13.sp)
                                    }
                                    LinePlot(esc, stringResource(R.string.rz_grafica_descripcion, stringResource(R.string.os_grafica_modos)), Modifier.testTag("os_grafica"), alto = alto)
                                }
                })
        }
        }
                        is RespuestaOsciladores -> {
                            p?.escena?.let { esc ->

                                add(GraficaResultado(stringResource(R.string.os_grafica), "os_grafica") { alto ->
                 Column {
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.testTag("os_leyenda")) {
                                        for (i in 0 until minOf(v.q[0].size, GraficosFisica.MAX_CURVAS)) Text(stringResource(R.string.os_leyenda_q, i + 1), color = Color(Graficos2D.color(i)), fontSize = 13.sp)
                                    }
                                    LinePlot(esc, stringResource(R.string.rz_grafica_descripcion, stringResource(R.string.os_grafica)), Modifier.testTag("os_grafica"), alto = alto)
                                }
                })
        }
                            p?.escenaEnergia?.let { esc ->

                                add(GraficaResultado(stringResource(R.string.os_grafica_energia), "os_grafica_energia") { alto ->
                 Column {
                                    val e0 = v.energia.first()
                                    val deriva = v.energia.maxOf { kotlin.math.abs(it - e0) }
                                    Text(stringResource(R.string.os_energia_texto, fmt(e0), fmt(deriva, 3)), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("os_energia_texto"))
                                    LinePlot(esc, stringResource(R.string.rz_grafica_descripcion, stringResource(R.string.os_grafica_energia)), Modifier.testTag("os_grafica_energia"), alto = alto)
                                    if (v.energiaModal != null) Text(stringResource(R.string.os_energia_modal_ayuda), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                })
        }
        }
                        is RespuestaFrecuencia -> {
                            p?.escena?.let { esc ->

                                add(GraficaResultado(stringResource(R.string.os_grafica_resonancia), "os_grafica") { alto ->
                 Column {
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.testTag("os_leyenda")) {
                                        for (i in 0 until minOf(v.amplitud[0].size, GraficosFisica.MAX_CURVAS)) Text(stringResource(R.string.os_leyenda_amplitud, i + 1), color = Color(Graficos2D.color(i)), fontSize = 13.sp)
                                    }
                                    LinePlot(esc, stringResource(R.string.rz_grafica_descripcion, stringResource(R.string.os_grafica_resonancia)), Modifier.testTag("os_grafica"), alto = alto)
                                }
                })
        }
        }
                        else -> Unit
        }
    }
    // el integrador usado y los picos de resonancia, dentro de la tarjeta del resultado (no sueltos bajo las gráficas)
    val frase: (@Composable ColumnScope.() -> Unit)? = when (val v = (s.resultado as? Resultado.Exito)?.valor) {
        is RespuestaOsciladores -> {
            { Text(stringResource(if (v.integrador == MetodoId.EDO_VERLET) R.string.os_con_verlet else R.string.os_con_rk45), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("os_integrador")) }
        }
        is RespuestaFrecuencia -> {
            {
                Text(
                    if (v.picos.isEmpty()) stringResource(R.string.os_sin_picos) else stringResource(R.string.os_picos, v.picos.take(12).joinToString("; ") { fmt(it, 5) }),
                    style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("os_picos"),
                )
            }
        }
        else -> null
    }
    ResultadoModulo(s.resultado, s.duracionMs, sufijo = "_os", guardar = guardar, informe = informe, graficas = graficasAntes, hayDetalles = true, explicacion = frase) {
        when (val v = (s.resultado as? Resultado.Exito)?.valor) {
            is ModosNormales -> {
                SeccionResultado(stringResource(R.string.os_frecuencias)) {
                    val cols = listOf("n", "ω", "f", "T", stringResource(R.string.os_col_masa_efectiva))
                    TablaTraza(Traza(cols, List(v.omegas.tamano) { j -> doubleArrayOf(j + 1.0, v.omegas[j], v.frecuencias[j], v.periodos[j], 100 * v.masaEfectiva[j]) }), Modifier.testTag("os_tabla_modos"), exportar = "modos.csv")
                    Text(stringResource(R.string.os_ortogonalidad, fmt(v.ortogonalidad, 2)), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("os_ortogonalidad"))
                }
            }
            else -> Unit
        }
    }
}
