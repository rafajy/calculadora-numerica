package es.rafael.calcnumerica.nativa.ui.bio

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
import es.rafael.calcnumerica.core.bio.MedidaEcologica
import es.rafael.calcnumerica.core.bio.SimulacionEcologica
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Sensibilidad
import es.rafael.calcnumerica.core.ode.PlanoFases
import es.rafael.calcnumerica.core.ode.TipoEquilibrio
import es.rafael.calcnumerica.core.plot.Graficos2D
import es.rafael.calcnumerica.core.plot.GraficosEdo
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
import es.rafael.calcnumerica.nativa.ui.componentes.cifras
import es.rafael.calcnumerica.nativa.ui.componentes.textosRecursos
import es.rafael.calcnumerica.nativa.ui.conIndices
import es.rafael.calcnumerica.nativa.ui.edo.nombre
import es.rafael.calcnumerica.nativa.ui.graficos.LinePlot
import es.rafael.calcnumerica.nativa.ui.nombreRes
import es.rafael.calcnumerica.nativa.ui.paraInforme
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
import es.rafael.calcnumerica.nativa.ui.viewModelConSesion
import kotlin.math.abs

/** Módulo «Ecología» (fase 24E, nivel Intermedio). */
@Composable
fun EcologiaScreen(onVolver: () -> Unit, viewModel: EcologiaViewModel = viewModelConSesion { EcologiaViewModel(it) }) {
    val estado by viewModel.estado.collectAsState()
    RecordarFormulario(estado.entrada, Formularios.ECOLOGIA, viewModel, viewModel::cambiar)
    EcologiaContenido(estado, viewModel::cambiar, viewModel::modelo, viewModel::calcular, viewModel::cancelar, viewModel::ejemplo, AccionGuardar(viewModel::nombreSugerido, viewModel::guardarComoVariable), onVolver)
}

private fun nombreMedida(m: MedidaEcologica): Int = when (m) {
    MedidaEcologica.FINAL_PRIMERA -> R.string.ec_medida_final_x
    MedidaEcologica.FINAL_SEGUNDA -> R.string.ec_medida_final_y
    MedidaEcologica.MAXIMO_PRIMERA -> R.string.ec_medida_maximo_x
    MedidaEcologica.PERIODO -> R.string.ec_medida_periodo
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EcologiaContenido(
    estado: EstadoEcologia,
    onEntrada: (EntradaEcologia) -> Unit,
    onModelo: (TipoModeloEco) -> Unit,
    onCalcular: () -> Unit,
    onCancelar: () -> Unit,
    onEjemplo: (EjemploEco) -> Unit,
    guardar: AccionGuardar?,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val e = estado.entrada
    val error = estado.salida as? SalidaEco.ErrorEntrada
    @Composable
    fun campo(etiqueta: Int, valor: String, tag: String, culpable: CampoEco, mod: Modifier = Modifier, ayuda: Int? = null, lineas: Int = 1, alCambiar: (String) -> Unit) {
        CampoTexto(
            etiqueta = stringResource(etiqueta), valor = valor, etiquetaTest = tag, modifier = mod,
            mensajeError = error?.takeIf { it.campo == culpable }?.let { textoDelError(it) }, etiquetaError = "ec_error_entrada",
            ayuda = ayuda?.let { stringResource(it) }, lineas = lineas, alCambiar = alCambiar,
        )
    }
    PantallaModulo(
        titulo = stringResource(R.string.mod_ecologia), etiquetaPantalla = "pantalla_ecologia", prefijo = "ec", textoCalcular = stringResource(R.string.ec_calcular),
        onVolver = onVolver, onCalcular = onCalcular, calculando = estado.enCurso, onCancelar = onCancelar,
        resumen = resumenDe(e.parametros, e.ecuaciones.replace("\n", "; "), e.x0), claveResultado = (estado.salida as? SalidaEco.Terminada)?.takeIf { it.resultado is Resultado.Exito },
        modifier = modifier, abrirFormulario = error != null, usaAngulos = false,
        ejemplos = EjemploEco.entries.map { ej -> EjemploUi(stringResource(ej.nombre), "ec_ej_${ej.name.lowercase()}", stringResource(ej.queMuestra)) { onEjemplo(ej) } },
        formulario = {
            Text(stringResource(R.string.ec_ayuda), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("ec_ayuda"))
            TituloParte(ParteFormulario.PROBLEMA)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("ec_modelos")) {
                for (t in TipoModeloEco.entries) FilterChip(selected = e.tipo == t, onClick = { onModelo(t) }, label = { Text(stringResource(t.nombre), fontSize = 12.sp, maxLines = 1) }, modifier = Modifier.testTag("ec_modelo_${t.name.lowercase()}"))
            }
            if (e.tipo == TipoModeloEco.ESCRITO) {
                campo(R.string.ec_ecuaciones, e.ecuaciones, "ec_ecuaciones", CampoEco.ECUACIONES, ayuda = R.string.ec_ecuaciones_ayuda, lineas = 3) { onEntrada(e.copy(ecuaciones = it)) }
            } else {
                Text(stringResource(formula(e.tipo)), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("ec_formula"))
                campo(R.string.ec_parametros, e.parametros, "ec_parametros", CampoEco.PARAMETROS, lineas = 2) { onEntrada(e.copy(parametros = it)) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                campo(R.string.ec_x0, e.x0, "ec_x0", CampoEco.X0, Modifier.weight(1f)) { onEntrada(e.copy(x0 = it)) }
                campo(R.string.ec_t1, e.t1, "ec_t1", CampoEco.T1, Modifier.weight(1f)) { onEntrada(e.copy(t1 = it)) }
            }
            TituloParte(ParteFormulario.METODO)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("ec_operaciones")) {
                for (m in OPERACIONES_ECOLOGIA) FilterChip(selected = e.operacion == m, onClick = { onEntrada(e.copy(operacion = m)) }, label = { Text(stringResource(m.nombreRes()), fontSize = 12.sp, maxLines = 1) }, modifier = Modifier.testTag("ec_op_${m.name.lowercase()}"))
            }
            EnlaceFicha(e.operacion)
            if (e.operacion == MetodoId.BIO_ECOLOGIA_BARRIDO) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    campo(R.string.ec_parametro_barrido, e.parametroBarrido, "ec_parametro_barrido", CampoEco.PARAMETRO_BARRIDO, Modifier.weight(1f)) { onEntrada(e.copy(parametroBarrido = it)) }
                    campo(R.string.ec_puntos, e.puntos, "ec_puntos", CampoEco.PUNTOS, Modifier.weight(1f)) { onEntrada(e.copy(puntos = it)) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    campo(R.string.ec_desde, e.desde, "ec_desde", CampoEco.DESDE, Modifier.weight(1f)) { onEntrada(e.copy(desde = it)) }
                    campo(R.string.ec_hasta, e.hasta, "ec_hasta", CampoEco.HASTA, Modifier.weight(1f)) { onEntrada(e.copy(hasta = it)) }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("ec_medidas")) {
                    for (m in MedidaEcologica.entries) FilterChip(selected = e.medida == m, onClick = { onEntrada(e.copy(medida = m)) }, label = { Text(stringResource(nombreMedida(m)), fontSize = 12.sp, maxLines = 1) }, modifier = Modifier.testTag("ec_medida_${m.name.lowercase()}"))
                }
                Text(stringResource(R.string.ec_barrido_ayuda), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        resultado = {
            (estado.salida as? SalidaEco.Terminada)?.let { Resultados(it, guardar) }

        },
    )
}

private fun formula(t: TipoModeloEco): Int = when (t) {
    TipoModeloEco.LOTKA_VOLTERRA -> R.string.ec_formula_lv
    TipoModeloEco.PRESA_LOGISTICA -> R.string.ec_formula_presa
    TipoModeloEco.HOLLING -> R.string.ec_formula_holling
    TipoModeloEco.COMPETENCIA -> R.string.ec_formula_competencia
    TipoModeloEco.MUTUALISMO -> R.string.ec_formula_mutualismo
    TipoModeloEco.ESCRITO -> R.string.ec_ecuaciones_ayuda
}

@Composable
private fun textoDelError(e: SalidaEco.ErrorEntrada): String {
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
private fun Resultados(s: SalidaEco.Terminada, guardar: AccionGuardar?) {
    val p = s.presentacion
    val graficas = listOfNotNull(p?.series?.let { R.string.ec_grafica_series to it }, p?.fases?.let { R.string.ec_grafica_fases to it }, p?.invariante?.let { R.string.ec_grafica_invariante to it }, p?.barrido?.let { R.string.ec_grafica_barrido to it })
    val informe = DatosInforme(R.string.mod_ecologia, s.entrada?.paraInforme(textosRecursos()).orEmpty(), graficas)
    val graficasAntes = buildList {                    when (val v = (s.resultado as? Resultado.Exito)?.valor) { is SimulacionEcologica ->
         {
                            p?.series?.let { esc ->

                                add(GraficaResultado(stringResource(R.string.ec_grafica_series), "ec_grafica_series") { alto ->
                 Column {
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        for ((i, n) in v.nombres.withIndex()) Text(n, color = Color(Graficos2D.color(i)), fontSize = 13.sp)
                                    }
                                    LinePlot(esc, stringResource(R.string.rz_grafica_descripcion, stringResource(R.string.ec_grafica_series)), Modifier.testTag("ec_grafica_series"), alto = alto)
                                }
                })
        }
                            p?.fases?.let { esc ->

                                val f = v.plano!!
                                add(GraficaResultado(stringResource(R.string.ec_grafica_fases), "ec_grafica_fases") { alto ->
                 Column {
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Text(stringResource(R.string.ed_leyenda_nulclina, PlanoFases.prima(f.nombres[0])).conIndices(), color = Color(GraficosEdo.COLOR_NULCLINA_X), fontSize = 13.sp)
                                        Text(stringResource(R.string.ed_leyenda_nulclina, PlanoFases.prima(f.nombres[1])).conIndices(), color = Color(GraficosEdo.COLOR_NULCLINA_Y), fontSize = 13.sp)
                                        Text(stringResource(R.string.ec_leyenda_trayectoria), color = Color(Graficos2D.color(1)), fontSize = 13.sp)
                                    }
                                    LinePlot(esc, stringResource(R.string.rz_grafica_descripcion, stringResource(R.string.ec_grafica_fases)), Modifier.testTag("ec_grafica_fases"), alto = alto)
                                    for ((k, q) in f.equilibrios.withIndex()) {
                                        val lambda = if (q.im1 != 0.0) stringResource(R.string.ed_lambda_complejos, q.re1.cifras(), abs(q.im1).cifras()) else stringResource(R.string.ed_lambda_reales, q.re1.cifras(), q.re2.cifras())
                                        Text(stringResource(R.string.ed_linea_equilibrio, q.x.cifras(), q.y.cifras(), stringResource(q.tipo.nombre()), lambda), color = Color(GraficosEdo.colorEquilibrio(q.tipo)), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("ec_equilibrio_$k"))
                                    }
                                    if (f.equilibrios.any { it.tipo == TipoEquilibrio.CENTRO }) Text(stringResource(R.string.ed_aviso_centro), style = MaterialTheme.typography.bodySmall)
                                }
                })
        }
                            p?.invariante?.let { esc ->

                                add(GraficaResultado(stringResource(R.string.ec_grafica_invariante), "ec_grafica_invariante") { alto ->
                 Column { LinePlot(esc, stringResource(R.string.rz_grafica_descripcion, stringResource(R.string.ec_grafica_invariante)), Modifier.testTag("ec_grafica_invariante"), alto = alto) }
                })
        }
        }
                        is Sensibilidad -> {
                            p?.barrido?.let { esc ->

                                add(GraficaResultado(stringResource(R.string.ec_grafica_barrido), "ec_grafica_barrido") { alto ->
                 Column { LinePlot(esc, stringResource(R.string.rz_grafica_descripcion, stringResource(R.string.ec_grafica_barrido)), Modifier.testTag("ec_grafica_barrido"), alto = alto) }
                })
        }
        }
                        else -> Unit
        }
    }
    // el periodo, la deriva del invariante y el estado final, dentro de la tarjeta del resultado (no sueltos bajo las ecuaciones)
    val frase: (@Composable ColumnScope.() -> Unit)? = when (val v = (s.resultado as? Resultado.Exito)?.valor) {
        is SimulacionEcologica -> {
            {
                    val periodo = v.periodo
                    Text(
                        when {
                            periodo == null -> stringResource(R.string.ec_sin_periodo)
                            v.periodica -> stringResource(R.string.ec_periodica, periodo.cifras())
                            else -> stringResource(R.string.ec_oscila, periodo.cifras())
                        },
                        style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("ec_periodo"),
                    )
                    v.derivaInvariante?.let { Text(stringResource(R.string.ec_invariante, it.cifras()), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("ec_invariante")) }
                    Text(stringResource(R.string.ec_final, v.nombres.indices.joinToString(", ") { "${v.nombres[it]} = ${v.final[it].cifras()}" }), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("ec_final"))
            }
        }
        else -> null
    }
    ResultadoModulo(s.resultado, s.duracionMs, sufijo = "_ec", guardar = guardar, informe = informe, graficas = graficasAntes, hayDetalles = true, explicacion = frase) {
        when (val v = (s.resultado as? Resultado.Exito)?.valor) {
            is SimulacionEcologica -> {
                SeccionResultado(stringResource(R.string.ec_ecuaciones_resultado)) {
                    for (l in v.ecuaciones) Text(l, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("ec_ecuacion"))
                }
            }
            is Sensibilidad -> {
                SeccionResultado(stringResource(R.string.ec_tabla_barrido)) { TablaTraza(v.traza(), Modifier.testTag("ec_tabla_barrido"), primeraEntera = false, exportar = "barrido.csv") }
            }
            else -> Unit
        }
    }
}
