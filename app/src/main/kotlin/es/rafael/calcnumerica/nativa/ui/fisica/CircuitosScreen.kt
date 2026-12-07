package es.rafael.calcnumerica.nativa.ui.fisica

import es.rafael.calcnumerica.core.formato.formatearRaiz
import es.rafael.calcnumerica.nativa.ui.componentes.resumenDe
import es.rafael.calcnumerica.nativa.ui.componentes.GraficaResultado
import es.rafael.calcnumerica.nativa.ui.componentes.ResultadoModulo
import es.rafael.calcnumerica.nativa.ui.componentes.EjemploUi
import es.rafael.calcnumerica.nativa.ui.componentes.PantallaModulo
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.physics.DiagramaBode
import es.rafael.calcnumerica.core.physics.SolucionAlterna
import es.rafael.calcnumerica.core.physics.SolucionContinua
import es.rafael.calcnumerica.core.physics.SolucionTransitoria
import es.rafael.calcnumerica.core.plot.Graficos2D
import es.rafael.calcnumerica.core.plot.GraficosCircuitos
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
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.hypot

/** Módulo «Circuitos» (fase 24A, nivel Intermedio). */
@Composable
fun CircuitosScreen(onVolver: () -> Unit, viewModel: CircuitosViewModel = viewModelConSesion { CircuitosViewModel(it) }) {
    val estado by viewModel.estado.collectAsState()
    RecordarFormulario(estado.entrada, Formularios.CIRCUITOS, viewModel, viewModel::cambiar)
    CircuitosContenido(estado, viewModel::cambiar, viewModel::calcular, viewModel::cancelar, viewModel::ejemplo, AccionGuardar(viewModel::nombreSugerido, viewModel::guardarComoVariable), onVolver)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CircuitosContenido(
    estado: EstadoCircuitos,
    onEntrada: (EntradaCircuitos) -> Unit,
    onCalcular: () -> Unit,
    onCancelar: () -> Unit,
    onEjemplo: (EjemploCirc) -> Unit,
    guardar: AccionGuardar?,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val e = estado.entrada
    val error = estado.salida as? SalidaCirc.ErrorEntrada
    @Composable
    fun campo(etiqueta: Int, valor: String, tag: String, culpable: CampoCirc, mod: Modifier = Modifier, ayuda: Int? = null, lineas: Int = 1, alCambiar: (String) -> Unit) {
        CampoTexto(
            etiqueta = stringResource(etiqueta), valor = valor, etiquetaTest = tag, modifier = mod,
            mensajeError = error?.takeIf { it.campo == culpable }?.let { textoDelError(it) }, etiquetaError = "ci_error_entrada",
            ayuda = ayuda?.let { stringResource(it) }, lineas = lineas, alCambiar = alCambiar,
        )
    }
    PantallaModulo(
        titulo = stringResource(R.string.mod_circuitos), etiquetaPantalla = "pantalla_circuitos", prefijo = "ci", textoCalcular = stringResource(R.string.ci_calcular),
        onVolver = onVolver, onCalcular = onCalcular, calculando = estado.enCurso, onCancelar = onCancelar,
        resumen = resumenDe(e.netlist.lineSequence().take(2).joinToString("; "), stringResource(e.operacion.nombreRes())), claveResultado = (estado.salida as? SalidaCirc.Terminada)?.takeIf { it.resultado is Resultado.Exito },
        modifier = modifier, abrirFormulario = error != null, usaAngulos = false,
        ejemplos = EjemploCirc.entries.map { ej -> EjemploUi(stringResource(ej.nombre), "ci_ej_${ej.name.lowercase()}", stringResource(ej.queMuestra)) { onEjemplo(ej) } },
        formulario = {
            Text(stringResource(R.string.ci_ayuda), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("ci_ayuda"))
            TituloParte(ParteFormulario.PROBLEMA)
            campo(R.string.ci_netlist, e.netlist, "ci_netlist", CampoCirc.NETLIST, ayuda = R.string.ci_netlist_ayuda, lineas = 6) { onEntrada(e.copy(netlist = it)) }
            TituloParte(ParteFormulario.METODO)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("ci_operaciones")) {
                for (m in OPERACIONES_CIRCUITOS) FilterChip(selected = e.operacion == m, onClick = { onEntrada(e.copy(operacion = m)) }, label = { Text(stringResource(m.nombreRes()), fontSize = 12.sp, maxLines = 1) }, modifier = Modifier.testTag("ci_op_${m.name.lowercase()}"))
            }
            EnlaceFicha(e.operacion)
            when (e.operacion) {
                MetodoId.CIRC_ALTERNA -> campo(R.string.ci_frecuencia, e.frecuencia, "ci_frecuencia", CampoCirc.FRECUENCIA, ayuda = R.string.ci_frecuencia_ayuda) { onEntrada(e.copy(frecuencia = it)) }
                MetodoId.CIRC_BODE -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        campo(R.string.ci_entrada, e.entrada, "ci_entrada", CampoCirc.ENTRADA, Modifier.weight(1f), ayuda = R.string.ci_entrada_ayuda) { onEntrada(e.copy(entrada = it)) }
                        campo(R.string.ci_salida, e.salida, "ci_salida", CampoCirc.SALIDA, Modifier.weight(1f), ayuda = R.string.ci_salida_ayuda) { onEntrada(e.copy(salida = it)) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        campo(R.string.ci_f_min, e.fMin, "ci_f_min", CampoCirc.F_MIN, Modifier.weight(1f)) { onEntrada(e.copy(fMin = it)) }
                        campo(R.string.ci_f_max, e.fMax, "ci_f_max", CampoCirc.F_MAX, Modifier.weight(1f)) { onEntrada(e.copy(fMax = it)) }
                        campo(R.string.ci_puntos, e.puntos, "ci_puntos", CampoCirc.PUNTOS, Modifier.weight(1f)) { onEntrada(e.copy(puntos = it)) }
                    }
                }
                MetodoId.CIRC_TRANSITORIO -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        campo(R.string.ci_t_final, e.tFinal, "ci_t_final", CampoCirc.T_FINAL, Modifier.weight(1f)) { onEntrada(e.copy(tFinal = it)) }
                        campo(R.string.ci_paso, e.paso, "ci_paso", CampoCirc.PASO, Modifier.weight(1f)) { onEntrada(e.copy(paso = it)) }
                    }
                    FilterChip(selected = e.desdeContinua, onClick = { onEntrada(e.copy(desdeContinua = !e.desdeContinua)) }, label = { Text(stringResource(R.string.ci_desde_continua), fontSize = 12.sp) }, modifier = Modifier.testTag("ci_desde_continua"))
                    Text(stringResource(R.string.ci_transitorio_ayuda), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                else -> Text(stringResource(R.string.ci_continua_ayuda), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        resultado = {
            (estado.salida as? SalidaCirc.Terminada)?.let { Resultados(it, guardar) }

        },
    )
}

@Composable
private fun textoDelError(e: SalidaCirc.ErrorEntrada): String {
    val motivo = when (val m = e.motivo) {
        Motivo.Falta -> stringResource(R.string.rz_falta)
        Motivo.NoEsNumero -> stringResource(R.string.rz_no_numero)
        Motivo.NoEsEntero -> stringResource(R.string.rz_no_entero)
        is Motivo.Texto -> m.mensaje
    }
    return stringResource(R.string.rz_error_campo, stringResource(e.campo.nombre), motivo)
}

private fun fmt(x: Double, p: Int = 6) = "%.${p}g".formatearRaiz(x).replace('.', ',')

private fun etiquetaGrafica(titulo: Int): String = when (titulo) {
    R.string.ci_grafica_magnitud -> "ci_grafica_magnitud"
    R.string.ci_grafica_fase -> "ci_grafica_fase"
    R.string.ci_grafica_tensiones -> "ci_grafica_tensiones"
    R.string.ci_grafica_corrientes -> "ci_grafica_corrientes"
    else -> "ci_grafica_energia"
}

private fun grados(re: Double, im: Double) = if (re == 0.0 && im == 0.0) 0.0 else atan2(im, re) * 180 / PI

/** Una tabla de texto (la primera columna son nombres) que se desplaza en horizontal. */
@Composable
private fun TablaNombres(cabecera: List<String>, filas: List<List<String>>, tag: String) {
    Column(Modifier.horizontalScroll(rememberScrollState()).testTag(tag)) {
        val anchos = cabecera.indices.map { c -> if (c == 0) 72.dp else 108.dp }
        Row { cabecera.forEachIndexed { c, t -> Text(t, Modifier.width(anchos[c]), fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1) } }
        for (f in filas) Row { f.forEachIndexed { c, t -> Text(t, Modifier.width(anchos[c]), fontFamily = if (c == 0) FontFamily.Default else es.rafael.calcnumerica.nativa.plataforma.FamiliaMonoespaciada, fontSize = 13.sp, maxLines = 1) } }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Resultados(s: SalidaCirc.Terminada, guardar: AccionGuardar?) {
    val p = s.presentacion
    val informe = DatosInforme(R.string.mod_circuitos, s.entrada?.paraInforme(textosRecursos()).orEmpty(), p?.escenas.orEmpty())
    // fase 29C: las gráficas (Bode y transitorio), en el carrusel
    val graficasAntes = buildList {
        when (val v = (s.resultado as? Resultado.Exito)?.valor) {
            is DiagramaBode -> p?.escenas?.forEach { (titulo, esc) ->
                add(GraficaResultado(stringResource(titulo), etiquetaGrafica(titulo)) { alto -> LinePlot(esc, stringResource(R.string.rz_grafica_descripcion, stringResource(titulo)), Modifier.testTag(etiquetaGrafica(titulo)), alto = alto) })
            }
            is SolucionTransitoria -> p?.escenas?.forEach { (titulo, esc) ->
                add(GraficaResultado(stringResource(titulo), etiquetaGrafica(titulo)) { alto ->
                    Column {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            when (titulo) {
                                R.string.ci_grafica_tensiones -> v.circuito.nodos.take(GraficosCircuitos.MAX_CURVAS).forEachIndexed { j, n -> Text(stringResource(R.string.ci_leyenda_v, n), color = Color(Graficos2D.color(j)), fontSize = 13.sp) }
                                R.string.ci_grafica_corrientes -> v.circuito.elementos.take(GraficosCircuitos.MAX_CURVAS).forEachIndexed { j, el -> Text(stringResource(R.string.ci_leyenda_i, el.nombre), color = Color(Graficos2D.color(j)), fontSize = 13.sp) }
                                else -> listOf(R.string.ci_leyenda_fuentes, R.string.ci_leyenda_disipada, R.string.ci_leyenda_almacenada, R.string.ci_leyenda_suma).forEachIndexed { j, t -> Text(stringResource(t), color = Color(Graficos2D.color(j)), fontSize = 13.sp) }
                            }
                        }
                        LinePlot(esc, stringResource(R.string.rz_grafica_descripcion, stringResource(titulo)), Modifier.testTag(etiquetaGrafica(titulo)), alto = alto)
                    }
                })
            }
            else -> Unit
        }
    }
    // las cifras de resumen (frecuencia, impedancia, potencias, pico, cortes, Q, balance de energía), dentro de la tarjeta del resultado; las
    // tablas de nodos y elementos, en los detalles
    val frase: (@Composable ColumnScope.() -> Unit)? = when (val v = (s.resultado as? Resultado.Exito)?.valor) {
        is SolucionAlterna -> {
            {
                    Text(stringResource(R.string.ci_frecuencia_usada, fmt(v.frecuencia)), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("ci_frecuencia_usada"))
                    v.impedanciaEntrada?.let { z ->
                        Text(
                            stringResource(R.string.ci_impedancia, v.fuenteEntrada.orEmpty(), fmt(z.re), fmt(z.im), fmt(hypot(z.re, z.im)), fmt(grados(z.re, z.im), 5)),
                            style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("ci_impedancia"),
                        )
                    }
                    Text(
                        stringResource(R.string.ci_potencias, fmt(v.potenciaActiva), fmt(v.potenciaReactiva), v.factorPotencia?.let { fmt(it, 5) } ?: "—"),
                        style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("ci_potencias"),
                    )
            }
        }
        is DiagramaBode -> {
            {
                    Text(stringResource(R.string.ci_bode_de, v.salida, v.entrada), style = MaterialTheme.typography.bodyMedium)
                    Text(
                        v.pico?.let { stringResource(R.string.ci_pico, fmt(it.frecuencia, 7), fmt(it.db, 4)) } ?: stringResource(R.string.ci_sin_pico),
                        style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("ci_pico"),
                    )
                    Text(
                        if (v.cortes.isEmpty()) stringResource(R.string.ci_sin_cortes) else stringResource(R.string.ci_cortes, v.cortes.joinToString("; ") { fmt(it, 6) }),
                        style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("ci_cortes"),
                    )
                    v.q?.let { Text(stringResource(R.string.ci_q, fmt(it, 5)), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("ci_q")) }
            }
        }
        is SolucionTransitoria -> {
            {
                    val k = v.t.size - 1
                    Text(
                        stringResource(R.string.ci_energia_texto, fmt(v.energiaFuentes[k]), fmt(v.energiaDisipada[k]), fmt(v.energiaAlmacenada[k]), fmt(v.residuoBalance, 2)),
                        style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("ci_energia_texto"),
                    )
                    Text(stringResource(R.string.ci_resumen_transitorio, v.pasos, fmt(v.paso, 4)), style = MaterialTheme.typography.bodySmall)
            }
        }
        else -> null
    }
    ResultadoModulo(s.resultado, s.duracionMs, sufijo = "_ci", guardar = guardar, informe = informe, graficas = graficasAntes, hayDetalles = true, explicacion = frase) {
        when (val v = (s.resultado as? Resultado.Exito)?.valor) {
            is SolucionContinua -> {
                SeccionResultado(stringResource(R.string.ci_nodos)) {
                    TablaNombres(
                        listOf(stringResource(R.string.ci_col_nodo), stringResource(R.string.ci_col_v)),
                        v.circuito.nodos.map { listOf(it, fmt(v.tension(it)!!)) }, "ci_tabla_nodos",
                    )
                }
                SeccionResultado(stringResource(R.string.ci_elementos)) {
                    TablaNombres(
                        listOf(stringResource(R.string.ci_col_elemento), stringResource(R.string.ci_col_v), stringResource(R.string.ci_col_i), stringResource(R.string.ci_col_p)),
                        v.circuito.elementos.map { el -> listOf(el.nombre, fmt(v.tensionElemento(el.nombre)!!), fmt(v.corriente(el.nombre)!!), fmt(v.potencia(el.nombre)!!)) }, "ci_tabla_elementos",
                    )
                    Text(stringResource(R.string.ci_convenio), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            is SolucionAlterna -> {
                SeccionResultado(stringResource(R.string.ci_nodos)) {
                    TablaNombres(
                        listOf(stringResource(R.string.ci_col_nodo), stringResource(R.string.ci_col_modulo), stringResource(R.string.ci_col_fase)),
                        v.circuito.nodos.map { n -> v.tension(n)!!.let { listOf(n, fmt(hypot(it.re, it.im)), fmt(grados(it.re, it.im), 5)) } }, "ci_tabla_nodos",
                    )
                }
                SeccionResultado(stringResource(R.string.ci_elementos)) {
                    TablaNombres(
                        listOf(stringResource(R.string.ci_col_elemento), stringResource(R.string.ci_col_mod_v), stringResource(R.string.ci_col_mod_i), stringResource(R.string.ci_col_fase_i), stringResource(R.string.ci_col_p), stringResource(R.string.ci_col_q)),
                        v.circuito.elementos.map { el ->
                            val vv = v.tensionElemento(el.nombre)!!
                            val ii = v.corriente(el.nombre)!!
                            val ss = v.potenciaCompleja(el.nombre)!!
                            listOf(el.nombre, fmt(hypot(vv.re, vv.im)), fmt(hypot(ii.re, ii.im)), fmt(grados(ii.re, ii.im), 5), fmt(ss.re), fmt(ss.im))
                        }, "ci_tabla_elementos",
                    )
                    Text(stringResource(R.string.ci_convenio_alterna), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            is DiagramaBode -> {
                p?.escenas?.forEach { (titulo, esc) ->

                }
            }
            is SolucionTransitoria -> {
                p?.escenas?.forEach { (titulo, esc) ->

                }
            }
            else -> Unit
        }
    }
}
