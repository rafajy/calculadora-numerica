package es.rafael.calcnumerica.nativa.ui.caos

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
import es.rafael.calcnumerica.core.chaos.CuencasNewton
import es.rafael.calcnumerica.core.chaos.EspectroLyapunov
import es.rafael.calcnumerica.core.chaos.ImagenFractal
import es.rafael.calcnumerica.core.chaos.OrbitaHenon
import es.rafael.calcnumerica.core.chaos.SeccionPoincare
import es.rafael.calcnumerica.core.common.Resultado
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

/** Módulo «Caos y fractales» (fase 25G, nivel Avanzado). */
@Composable
fun CaosScreen(onVolver: () -> Unit, viewModel: CaosViewModel = viewModelConSesion { CaosViewModel(it) }) {
    val estado by viewModel.estado.collectAsState()
    RecordarFormulario(estado.entrada, Formularios.CAOS, viewModel, viewModel::cambiar)
    androidx.compose.runtime.LaunchedEffect(Unit) { viewModel.recibirMetodo() } // fase 29B: el método elegido en la búsqueda
    CaosContenido(estado, viewModel::cambiar, viewModel::calcular, viewModel::cancelar, viewModel::ejemplo, AccionGuardar(viewModel::nombreSugerido, viewModel::guardarComoVariable), onVolver)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CaosContenido(
    estado: EstadoCaos,
    onEntrada: (EntradaCaos) -> Unit,
    onCalcular: () -> Unit,
    onCancelar: () -> Unit,
    onEjemplo: (EjemploCaos) -> Unit,
    guardar: AccionGuardar?,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val e = estado.entrada
    val op = e.operacion
    val error = estado.salida as? SalidaCaos.ErrorEntrada
    @Composable
    fun campo(culpable: CampoCaos, valor: String, tag: String, mod: Modifier = Modifier, etiqueta: Int = culpable.nombre, ayuda: Int? = null, alCambiar: (String) -> Unit) {
        CampoTexto(
            etiqueta = stringResource(etiqueta), valor = valor, etiquetaTest = tag, modifier = mod,
            mensajeError = error?.takeIf { it.campo == culpable }?.let { textoDelError(it) }, etiquetaError = "ca2_error_entrada",
            ayuda = ayuda?.let { stringResource(it) }, alCambiar = alCambiar,
        )
    }
    PantallaModulo(
        titulo = stringResource(R.string.mod_caos), etiquetaPantalla = "pantalla_caos", prefijo = "ca2", textoCalcular = stringResource(R.string.ca2_calcular),
        onVolver = onVolver, onCalcular = onCalcular, calculando = estado.enCurso, onCancelar = onCancelar,
        resumen = resumenDe(e.ecuaciones.replace("\n", "; "), e.inicial), claveResultado = (estado.salida as? SalidaCaos.Terminada)?.takeIf { it.resultado is Resultado.Exito },
        modifier = modifier, abrirFormulario = error != null, usaAngulos = false,
        ejemplos = EjemploCaos.entries.map { ej -> EjemploUi(stringResource(ej.nombre), "ca2_ej_${ej.name.lowercase()}", stringResource(ej.queMuestra)) { onEjemplo(ej) } },
        formulario = {
            Text(stringResource(R.string.ca2_ayuda), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("ca2_ayuda"))
            TituloParte(ParteFormulario.METODO)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("ca2_operaciones")) {
                for (o in OperacionCaos.entries) FilterChip(
                    selected = op == o, onClick = { onEntrada(e.copy(operacion = o)) }, label = { Text(stringResource(o.nombre), fontSize = 12.sp, maxLines = 1) },
                    modifier = Modifier.testTag("ca2_op_${o.name.lowercase()}"),
                )
            }
            EnlaceFicha(op.metodo)
            TituloParte(ParteFormulario.PROBLEMA)
            when {
                op.usaEdo -> {
                    campo(CampoCaos.ESTADOS, e.estados, "ca2_estados") { onEntrada(e.copy(estados = it)) }
                    campo(CampoCaos.ECUACIONES, e.ecuaciones, "ca2_ecuaciones", ayuda = R.string.ca2_ecuaciones_ayuda) { onEntrada(e.copy(ecuaciones = it)) }
                    campo(CampoCaos.INICIAL, e.inicial, "ca2_inicial") { onEntrada(e.copy(inicial = it)) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        campo(CampoCaos.PASO, e.paso, "ca2_paso", Modifier.weight(1f)) { onEntrada(e.copy(paso = it)) }
                        if (op == OperacionCaos.LYAPUNOV) campo(CampoCaos.TRANSITORIO, e.transitorio, "ca2_transitorio", Modifier.weight(1f)) { onEntrada(e.copy(transitorio = it)) }
                        campo(CampoCaos.TIEMPO, e.tiempo, "ca2_tiempo", Modifier.weight(1f)) { onEntrada(e.copy(tiempo = it)) }
                    }
                    if (op == OperacionCaos.POINCARE) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        campo(CampoCaos.PLANO, e.plano, "ca2_plano", Modifier.weight(1f)) { onEntrada(e.copy(plano = it)) }
                        campo(CampoCaos.VALOR_PLANO, e.valorPlano, "ca2_valor_plano", Modifier.weight(1f)) { onEntrada(e.copy(valorPlano = it)) }
                    }
                }
                op == OperacionCaos.HENON -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    campo(CampoCaos.A, e.a, "ca2_a", Modifier.weight(1f)) { onEntrada(e.copy(a = it)) }
                    campo(CampoCaos.B, e.b, "ca2_b", Modifier.weight(1f)) { onEntrada(e.copy(b = it)) }
                    campo(CampoCaos.ITERACIONES, e.iteraciones, "ca2_iteraciones", Modifier.weight(1.4f)) { onEntrada(e.copy(iteraciones = it)) }
                }
                else -> {
                    if (op == OperacionCaos.JULIA) campo(CampoCaos.C, e.c, "ca2_c", ayuda = R.string.ca2_c_ayuda) { onEntrada(e.copy(c = it)) }
                    if (op == OperacionCaos.NEWTON) campo(CampoCaos.POLINOMIO, e.polinomio, "ca2_polinomio", ayuda = R.string.ca2_polinomio_ayuda) { onEntrada(e.copy(polinomio = it)) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        campo(CampoCaos.VENTANA, e.x0, "ca2_x0", Modifier.weight(1f), R.string.ca2_x0) { onEntrada(e.copy(x0 = it)) }
                        campo(CampoCaos.VENTANA, e.x1, "ca2_x1", Modifier.weight(1f), R.string.ca2_x1) { onEntrada(e.copy(x1 = it)) }
                        campo(CampoCaos.VENTANA, e.y0, "ca2_y0", Modifier.weight(1f), R.string.ca2_y0) { onEntrada(e.copy(y0 = it)) }
                        campo(CampoCaos.VENTANA, e.y1, "ca2_y1", Modifier.weight(1f), R.string.ca2_y1) { onEntrada(e.copy(y1 = it)) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        campo(CampoCaos.RESOLUCION, e.resolucion, "ca2_resolucion", Modifier.weight(1f)) { onEntrada(e.copy(resolucion = it)) }
                        if (op != OperacionCaos.NEWTON) campo(CampoCaos.MAX_ITER, e.maxIter, "ca2_max_iter", Modifier.weight(1f)) { onEntrada(e.copy(maxIter = it)) }
                    }
                }
            }
        },
        resultado = {
            (estado.salida as? SalidaCaos.Terminada)?.let { Resultados(it, guardar) }

        },
    )
}

@Composable
private fun textoDelError(e: SalidaCaos.ErrorEntrada): String {
    val motivo = when (val m = e.motivo) {
        Motivo.Falta -> stringResource(R.string.rz_falta)
        Motivo.NoEsNumero -> stringResource(R.string.rz_no_numero)
        Motivo.NoEsEntero -> stringResource(R.string.rz_no_entero)
        is Motivo.Texto -> m.mensaje
    }
    return stringResource(R.string.rz_error_campo, stringResource(e.campo.nombre), motivo)
}

private fun fmt(x: Double) = "%.4g".formatearRaiz(x).replace('.', ',')

@Composable
private fun Resultados(s: SalidaCaos.Terminada, guardar: AccionGuardar?) {
    val d = s.dibujos
    val graficas = listOfNotNull(d?.principal?.let { R.string.ca2_grafica to it }, d?.secundario?.let { R.string.ca2_grafica_evolucion to it })
    val informe = DatosInforme(R.string.mod_caos, s.entrada?.paraInforme(textosRecursos()).orEmpty(), graficas)
    val resumen = when (val v = (s.resultado as? Resultado.Exito)?.valor) {
        is EspectroLyapunov -> stringResource(
            if (v.caotico) R.string.ca2_resumen_caotico else R.string.ca2_resumen_regular,
            v.exponentes.joinToString("; ") { fmt(it) }, fmt(v.exponentes.sum()), fmt(v.dimensionKaplanYorke),
        )
        is SeccionPoincare -> stringResource(R.string.ca2_resumen_seccion, v.puntos.size)
        is OrbitaHenon -> stringResource(R.string.ca2_resumen_henon, fmt(v.exponentes[0]), fmt(v.exponentes[1]))
        is ImagenFractal -> stringResource(R.string.ca2_resumen_fractal, fmt(100 * v.fraccionDentro))
        is CuencasNewton -> stringResource(R.string.ca2_resumen_newton, v.raices.size)
        else -> null
    }
    val graficasAntes = buildList {                    d?.let {
                        add(GraficaResultado(stringResource(R.string.ca2_grafica), "ca2_grafica") { alto ->
                 Column {
                            LinePlot(it.principal, stringResource(R.string.rz_grafica_descripcion, stringResource(R.string.ca2_grafica)), Modifier.testTag("ca2_grafica"), alto = alto)
                        }
                })
                        it.secundario?.let { sec ->

                            add(GraficaResultado(stringResource(R.string.ca2_grafica_evolucion), "ca2_grafica_evolucion") { alto ->
                 Column {
                                LinePlot(sec, stringResource(R.string.rz_grafica_descripcion, stringResource(R.string.ca2_grafica_evolucion)), Modifier.testTag("ca2_grafica_evolucion"), alto = alto)
                            }
                })
        }
        }
    }
    ResultadoModulo(s.resultado, s.duracionMs, sufijo = "_ca2", guardar = guardar, informe = informe, graficas = graficasAntes, explicacion = {
            resumen?.let { Text(it, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("ca2_resumen")) }
        })
}
