package es.rafael.calcnumerica.nativa.ui.grafos

import es.rafael.calcnumerica.core.formato.formatear
import es.rafael.calcnumerica.core.formato.formatearRaiz
import es.rafael.calcnumerica.nativa.ui.componentes.resumenDe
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
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.graph.AbsorcionMarkov
import es.rafael.calcnumerica.core.graph.ArbolMinimo
import es.rafael.calcnumerica.core.graph.CaminosMinimos
import es.rafael.calcnumerica.core.graph.ClasificacionMarkov
import es.rafael.calcnumerica.core.graph.Componentes
import es.rafael.calcnumerica.core.graph.EspectroLaplaciano
import es.rafael.calcnumerica.core.graph.FlujoMaximo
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
import es.rafael.calcnumerica.nativa.ui.paraInforme
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
import es.rafael.calcnumerica.nativa.ui.viewModelConSesion

/** Módulo «Grafos y Markov» (fase 25E, nivel Intermedio). */
@Composable
fun GrafosScreen(onVolver: () -> Unit, viewModel: GrafosViewModel = viewModelConSesion { GrafosViewModel(it) }) {
    val estado by viewModel.estado.collectAsState()
    RecordarFormulario(estado.entrada, Formularios.GRAFOS, viewModel, viewModel::cambiar)
    GrafosContenido(estado, viewModel::cambiar, viewModel::calcular, viewModel::cancelar, viewModel::ejemplo, AccionGuardar(viewModel::nombreSugerido, viewModel::guardarComoVariable), onVolver)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GrafosContenido(
    estado: EstadoGrafo,
    onEntrada: (EntradaGrafo) -> Unit,
    onCalcular: () -> Unit,
    onCancelar: () -> Unit,
    onEjemplo: (EjemploGrafo) -> Unit,
    guardar: AccionGuardar?,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val e = estado.entrada
    val op = e.operacion
    val error = estado.salida as? SalidaGrafo.ErrorEntrada
    @Composable
    fun campo(culpable: CampoGrafo, valor: String, tag: String, mod: Modifier = Modifier, ayuda: Int? = null, lineas: Int = 1, alCambiar: (String) -> Unit) {
        CampoTexto(
            etiqueta = stringResource(culpable.nombre), valor = valor, etiquetaTest = tag, modifier = mod, lineas = lineas,
            mensajeError = error?.takeIf { it.campo == culpable }?.let { textoDelError(it) }, etiquetaError = "gr_error_entrada",
            ayuda = ayuda?.let { stringResource(it) }, alCambiar = alCambiar,
        )
    }
    PantallaModulo(
        titulo = stringResource(R.string.mod_grafos), etiquetaPantalla = "pantalla_grafos", prefijo = "gr", textoCalcular = stringResource(R.string.gr_calcular),
        onVolver = onVolver, onCalcular = onCalcular, calculando = estado.enCurso, onCancelar = onCancelar,
        resumen = resumenDe(e.aristas.lineSequence().take(2).joinToString("; "), e.matriz.lineSequence().firstOrNull(), e.origen, e.destino), claveResultado = (estado.salida as? SalidaGrafo.Terminada)?.takeIf { it.resultado is Resultado.Exito },
        modifier = modifier, abrirFormulario = error != null, usaAngulos = false,
        ejemplos = EjemploGrafo.entries.map { ej -> EjemploUi(stringResource(ej.nombre), "gr_ej_${ej.name.lowercase()}", stringResource(ej.queMuestra)) { onEjemplo(ej) } },
        formulario = {
            Text(stringResource(R.string.gr_ayuda), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("gr_ayuda"))
            TituloParte(ParteFormulario.METODO)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("gr_operaciones")) {
                for (o in OperacionGrafo.entries) FilterChip(
                    selected = op == o, onClick = { onEntrada(e.copy(operacion = o)) }, label = { Text(stringResource(o.nombre), fontSize = 12.sp, maxLines = 1) },
                    modifier = Modifier.testTag("gr_op_${o.name.lowercase()}"),
                )
            }
            EnlaceFicha(op.metodo)
            TituloParte(ParteFormulario.PROBLEMA)
            if (op.esMarkov) {
                campo(CampoGrafo.MATRIZ, e.matriz, "gr_matriz", ayuda = R.string.gr_matriz_ayuda, lineas = 4) { onEntrada(e.copy(matriz = it)) }
                if (op == OperacionGrafo.MARKOV_PASOS) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    campo(CampoGrafo.INICIAL, e.inicial, "gr_inicial", Modifier.weight(2f)) { onEntrada(e.copy(inicial = it)) }
                    campo(CampoGrafo.PASOS, e.pasos, "gr_pasos", Modifier.weight(1f)) { onEntrada(e.copy(pasos = it)) }
                }
            } else {
                campo(CampoGrafo.ARISTAS, e.aristas, "gr_aristas", ayuda = R.string.gr_aristas_ayuda, lineas = 5) { onEntrada(e.copy(aristas = it)) }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = e.dirigido, onClick = { onEntrada(e.copy(dirigido = true)) }, label = { Text(stringResource(R.string.gr_dirigido), fontSize = 12.sp) }, modifier = Modifier.testTag("gr_dirigido"))
                    FilterChip(selected = !e.dirigido, onClick = { onEntrada(e.copy(dirigido = false)) }, label = { Text(stringResource(R.string.gr_no_dirigido), fontSize = 12.sp) }, modifier = Modifier.testTag("gr_no_dirigido"))
                }
                if (op.usaOrigen) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    campo(CampoGrafo.ORIGEN, e.origen, "gr_origen", Modifier.weight(1f)) { onEntrada(e.copy(origen = it)) }
                    campo(CampoGrafo.DESTINO, e.destino, "gr_destino", Modifier.weight(1f)) { onEntrada(e.copy(destino = it)) }
                }
            }
        },
        resultado = {
            (estado.salida as? SalidaGrafo.Terminada)?.let { Resultados(it, guardar) }

        },
    )
}

@Composable
private fun textoDelError(e: SalidaGrafo.ErrorEntrada): String {
    val motivo = when (val m = e.motivo) {
        Motivo.Falta -> stringResource(R.string.rz_falta)
        Motivo.NoEsNumero -> stringResource(R.string.rz_no_numero)
        Motivo.NoEsEntero -> stringResource(R.string.rz_no_entero)
        is Motivo.Texto -> m.mensaje
    }
    return stringResource(R.string.rz_error_campo, stringResource(e.campo.nombre), motivo)
}

private fun fmt(x: Double) = if (x.isFinite()) "%.8g".formatearRaiz(x).replace('.', ',').let { if (',' in it && 'e' !in it) it.trimEnd('0').trimEnd(',') else it } else "∞"

@Composable
private fun Resultados(s: SalidaGrafo.Terminada, guardar: AccionGuardar?) {
    val graficas = listOfNotNull(s.dibujo?.let { R.string.gr_grafica to it })
    val informe = DatosInforme(R.string.mod_grafos, s.entrada?.paraInforme(textosRecursos()).orEmpty(), graficas)
    val n = s.nombres
    val resumen: String? = when (val v = (s.resultado as? Resultado.Exito)?.valor) {
        is CaminosMinimos -> {
            val destino = s.entrada?.destino?.trim()?.let { n.indexOf(it) } ?: -1
            val c = if (destino >= 0) v.camino(destino) else null
            if (c == null) stringResource(R.string.gr_sin_camino) else stringResource(R.string.gr_camino, c.joinToString(" → ") { n[it] }, fmt(v.distancias[destino]))
        }
        is ArbolMinimo -> stringResource(R.string.gr_arbol, fmt(v.peso), v.aristas.size)
        is FlujoMaximo -> stringResource(R.string.gr_flujo, fmt(v.valor), v.ladoFuente.sorted().joinToString(", ") { n[it] })
        is Componentes -> stringResource(R.string.gr_componentes, v.fuertes.joinToString("  ") { k -> "{" + k.joinToString(", ") { n[it] } + "}" }) +
            (v.ordenTopologico?.let { o -> "\n" + stringResource(R.string.gr_topologico, o.joinToString(" → ") { n[it] }) } ?: "")
        is EspectroLaplaciano -> stringResource(R.string.gr_laplaciano, v.componentes, fmt(v.conectividad))
        is ClasificacionMarkov -> {
            val rec = stringResource(R.string.gr_clase_recurrente)
            val tra = stringResource(R.string.gr_clase_transitoria)
            v.clases.joinToString("\n") { c -> (if (c.recurrente) rec else tra).formatear(c.estados.joinToString(", ") { "${it + 1}" }, c.periodo) }
        }
        is AbsorcionMarkov -> stringResource(R.string.gr_absorcion, v.absorbentes.joinToString(", ") { "${it + 1}" })
        else -> null
    }
    // corrección tras la 30E: el dibujo en el carrusel común del resultado, como en los demás módulos
    val graficasUi = listOfNotNull(s.dibujo?.let { esc ->
        GraficaResultado(stringResource(R.string.gr_grafica), "gr_grafica") { alto -> LinePlot(esc, stringResource(R.string.rz_grafica_descripcion, stringResource(R.string.gr_grafica)), Modifier.testTag("gr_grafica"), alto = alto) }
    })
    // el resumen (camino, árbol, flujo…) dentro de la tarjeta del resultado, no suelto encima de ella
    ResultadoModulo(
        s.resultado, s.duracionMs, sufijo = "_gr", guardar = guardar, informe = informe, graficas = graficasUi,
        explicacion = resumen?.let { r -> { Text(r, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("gr_resumen")) } },
    )
}
