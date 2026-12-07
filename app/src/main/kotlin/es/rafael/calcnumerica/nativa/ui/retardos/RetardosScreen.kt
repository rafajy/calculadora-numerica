package es.rafael.calcnumerica.nativa.ui.retardos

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
import es.rafael.calcnumerica.core.ode.EsquemaEde
import es.rafael.calcnumerica.core.ode.OrdenesEde
import es.rafael.calcnumerica.core.ode.SimulacionEde
import es.rafael.calcnumerica.core.ode.SolucionRetardo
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

/** Módulo «Retardos y EDE» (fase 25F, nivel Avanzado). */
@Composable
fun RetardosScreen(onVolver: () -> Unit, viewModel: RetardosViewModel = viewModelConSesion { RetardosViewModel(it) }) {
    val estado by viewModel.estado.collectAsState()
    RecordarFormulario(estado.entrada, Formularios.RETARDOS, viewModel, viewModel::cambiar)
    androidx.compose.runtime.LaunchedEffect(Unit) { viewModel.recibirMetodo() } // fase 29B: el método elegido en la búsqueda
    RetardosContenido(estado, viewModel::cambiar, viewModel::calcular, viewModel::cancelar, viewModel::ejemplo, AccionGuardar(viewModel::nombreSugerido, viewModel::guardarComoVariable), onVolver)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RetardosContenido(
    estado: EstadoRetardo,
    onEntrada: (EntradaRetardo) -> Unit,
    onCalcular: () -> Unit,
    onCancelar: () -> Unit,
    onEjemplo: (EjemploRetardo) -> Unit,
    guardar: AccionGuardar?,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val e = estado.entrada
    val op = e.operacion
    val error = estado.salida as? SalidaRetardo.ErrorEntrada
    @Composable
    fun campo(culpable: CampoRetardo, valor: String, tag: String, mod: Modifier = Modifier, ayuda: Int? = null, alCambiar: (String) -> Unit) {
        CampoTexto(
            etiqueta = stringResource(culpable.nombre), valor = valor, etiquetaTest = tag, modifier = mod,
            mensajeError = error?.takeIf { it.campo == culpable }?.let { textoDelError(it) }, etiquetaError = "re_error_entrada",
            ayuda = ayuda?.let { stringResource(it) }, alCambiar = alCambiar,
        )
    }
    PantallaModulo(
        titulo = stringResource(R.string.mod_retardos), etiquetaPantalla = "pantalla_retardos", prefijo = "re", textoCalcular = stringResource(R.string.re_calcular),
        onVolver = onVolver, onCalcular = onCalcular, calculando = estado.enCurso, onCancelar = onCancelar,
        resumen = resumenDe(e.deriva.replace("\n", "; "), e.retardos, "[${e.t0}, ${e.t1}]"), claveResultado = (estado.salida as? SalidaRetardo.Terminada)?.takeIf { it.resultado is Resultado.Exito },
        modifier = modifier, abrirFormulario = error != null, usaAngulos = false,
        ejemplos = EjemploRetardo.entries.map { ej -> EjemploUi(stringResource(ej.nombre), "re_ej_${ej.name.lowercase()}", stringResource(ej.queMuestra)) { onEjemplo(ej) } },
        formulario = {
            Text(stringResource(if (op.estocastica) R.string.re_ayuda_ede else R.string.re_ayuda_retardo), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("re_ayuda"))
            TituloParte(ParteFormulario.METODO)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("re_operaciones")) {
                for (o in OperacionRetardo.entries) FilterChip(
                    selected = op == o, onClick = { onEntrada(e.copy(operacion = o)) }, label = { Text(stringResource(o.nombre), fontSize = 12.sp, maxLines = 1) },
                    modifier = Modifier.testTag("re_op_${o.name.lowercase()}"),
                )
            }
            EnlaceFicha(op.metodo)
            TituloParte(ParteFormulario.PROBLEMA)
            campo(CampoRetardo.ESTADOS, e.estados, "re_estados") { onEntrada(e.copy(estados = it)) }
            campo(CampoRetardo.DERIVA, e.deriva, "re_deriva", ayuda = if (op.estocastica) R.string.re_deriva_ayuda_ede else R.string.re_deriva_ayuda) { onEntrada(e.copy(deriva = it)) }
            if (op.estocastica) {
                campo(CampoRetardo.DIFUSION, e.difusion, "re_difusion") { onEntrada(e.copy(difusion = it)) }
                campo(CampoRetardo.X0, e.x0, "re_x0") { onEntrada(e.copy(x0 = it)) }
            } else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                campo(CampoRetardo.RETARDOS, e.retardos, "re_retardos", Modifier.weight(1f)) { onEntrada(e.copy(retardos = it)) }
                campo(CampoRetardo.HISTORIA, e.historia, "re_historia", Modifier.weight(1f)) { onEntrada(e.copy(historia = it)) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                campo(CampoRetardo.T0, e.t0, "re_t0", Modifier.weight(1f)) { onEntrada(e.copy(t0 = it)) }
                campo(CampoRetardo.T1, e.t1, "re_t1", Modifier.weight(1f)) { onEntrada(e.copy(t1 = it)) }
            }
            if (op.estocastica) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (op != OperacionRetardo.ORDENES) campo(CampoRetardo.PASOS, e.pasos, "re_pasos", Modifier.weight(1f)) { onEntrada(e.copy(pasos = it)) }
                campo(CampoRetardo.TRAYECTORIAS, e.trayectorias, "re_trayectorias", Modifier.weight(1f)) { onEntrada(e.copy(trayectorias = it)) }
                campo(CampoRetardo.SEMILLA, e.semilla, "re_semilla", Modifier.weight(1f)) { onEntrada(e.copy(semilla = it)) }
            }
        },
        resultado = {
            (estado.salida as? SalidaRetardo.Terminada)?.let { Resultados(it, guardar) }

        },
    )
}

@Composable
private fun textoDelError(e: SalidaRetardo.ErrorEntrada): String {
    val motivo = when (val m = e.motivo) {
        Motivo.Falta -> stringResource(R.string.rz_falta)
        Motivo.NoEsNumero -> stringResource(R.string.rz_no_numero)
        Motivo.NoEsEntero -> stringResource(R.string.rz_no_entero)
        is Motivo.Texto -> m.mensaje
    }
    return stringResource(R.string.rz_error_campo, stringResource(e.campo.nombre), motivo)
}

private fun fmt(x: Double) = "%.6g".formatearRaiz(x).replace('.', ',')

@Composable
private fun Resultados(s: SalidaRetardo.Terminada, guardar: AccionGuardar?) {
    val d = s.dibujos
    val graficas = listOfNotNull(d?.principal?.let { R.string.re_grafica to it }, d?.histograma?.let { R.string.re_histograma to it })
    val informe = DatosInforme(R.string.mod_retardos, s.entrada?.paraInforme(textosRecursos()).orEmpty(), graficas)
    val resumen = when (val v = (s.resultado as? Resultado.Exito)?.valor) {
        is SolucionRetardo -> stringResource(R.string.re_resumen_retardo, v.pasos, v.rechazados, v.discontinuidades.size)
        is SimulacionEde -> stringResource(R.string.re_resumen_ede, fmt(v.media.last()[0]), fmt(v.p05.last()[0]), fmt(v.p95.last()[0]))
        is OrdenesEde -> stringResource(R.string.re_resumen_ordenes, fmt(v.ordenFuerte[EsquemaEde.EULER_MARUYAMA]!!), fmt(v.ordenFuerte[EsquemaEde.MILSTEIN]!!))
        else -> null
    }
    val graficasAntes = buildList {                    d?.let {
                        add(GraficaResultado(stringResource(R.string.re_grafica), "re_grafica") { alto ->
                 Column {
                            if (s.entrada?.operacion?.estocastica == true && s.entrada.operacion != OperacionRetardo.ORDENES) Text(stringResource(R.string.re_leyenda_ede), style = MaterialTheme.typography.bodySmall)
                            LinePlot(it.principal, stringResource(R.string.rz_grafica_descripcion, stringResource(R.string.re_grafica)), Modifier.testTag("re_grafica"), alto = alto)
                        }
                })
                        it.histograma?.let { h ->

                            add(GraficaResultado(stringResource(R.string.re_histograma), "re_histograma") { alto ->
                 Column {
                                LinePlot(h, stringResource(R.string.rz_grafica_descripcion, stringResource(R.string.re_histograma)), Modifier.testTag("re_histograma"), alto = alto)
                            }
                })
        }
        }
    }
    ResultadoModulo(s.resultado, s.duracionMs, sufijo = "_re", guardar = guardar, informe = informe, graficas = graficasAntes, explicacion = {
            resumen?.let { Text(it, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("re_resumen")) }
        })
}
