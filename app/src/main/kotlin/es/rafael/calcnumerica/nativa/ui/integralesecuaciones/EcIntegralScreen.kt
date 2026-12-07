package es.rafael.calcnumerica.nativa.ui.integralesecuaciones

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
import androidx.compose.material3.MaterialTheme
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
import es.rafael.calcnumerica.core.quad.ValoresNucleo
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

/** Módulo «Ecuaciones integrales» (fase 27D, nivel Avanzado). */
@Composable
fun EcIntegralScreen(onVolver: () -> Unit, viewModel: EcIntegralViewModel = viewModelConSesion { EcIntegralViewModel(it) }) {
    val estado by viewModel.estado.collectAsState()
    RecordarFormulario(estado.entrada, Formularios.EC_INTEGRAL, viewModel, viewModel::cambiar)
    androidx.compose.runtime.LaunchedEffect(Unit) { viewModel.recibirMetodo() } // fase 29B: el método elegido en la búsqueda
    EcIntegralContenido(estado, viewModel::cambiar, viewModel::calcular, viewModel::ejemplo, AccionGuardar(viewModel::nombreSugerido, viewModel::guardarComoVariable), onVolver)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EcIntegralContenido(
    estado: EstadoEcIntegral,
    onEntrada: (EntradaEcIntegral) -> Unit,
    onCalcular: () -> Unit,
    onEjemplo: (EjemploEcIntegral) -> Unit,
    guardar: AccionGuardar?,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier,
    /** Fase 29C: el armazón lo pide; este cálculo no se cancela. */
    onCancelar: () -> Unit = {},
) {
    val e = estado.entrada
    val error = estado.salida as? SalidaEcIntegral.ErrorEntrada
    @Composable
    fun campo(culpable: CampoEcIntegral, valor: String, tag: String, mod: Modifier = Modifier, ayuda: Int? = null, alCambiar: (String) -> Unit) {
        CampoTexto(
            etiqueta = stringResource(culpable.nombre), valor = valor, etiquetaTest = tag, modifier = mod,
            mensajeError = error?.takeIf { it.campo == culpable }?.let { textoDelError(it) }, etiquetaError = "ei_error_entrada",
            ayuda = ayuda?.let { stringResource(it) }, alCambiar = alCambiar,
        )
    }
    PantallaModulo(
        titulo = stringResource(R.string.mod_ec_integral), etiquetaPantalla = "pantalla_ec_integral", prefijo = "ei", textoCalcular = stringResource(R.string.ei_calcular),
        onVolver = onVolver, onCalcular = onCalcular, calculando = estado.enCurso, onCancelar = onCancelar,
        resumen = resumenDe(e.f, e.nucleo, "[${e.a}, ${e.b}]"), claveResultado = (estado.salida as? SalidaEcIntegral.Terminada)?.takeIf { it.resultado is Resultado.Exito },
        modifier = modifier, abrirFormulario = error != null, usaAngulos = true,
        ejemplos = EjemploEcIntegral.entries.map { ej -> EjemploUi(stringResource(ej.nombre), "ei_ej_${ej.name.lowercase()}", stringResource(ej.queMuestra)) { onEjemplo(ej) } },
        formulario = {
            Text(stringResource(R.string.ei_ayuda), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("ei_ayuda"))
            TituloParte(ParteFormulario.METODO)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("ei_operaciones")) {
                for (o in OperacionEcIntegral.entries) FilterChip(
                    selected = e.operacion == o, onClick = { onEntrada(e.copy(operacion = o)) }, label = { Text(stringResource(o.nombre), fontSize = 12.sp, maxLines = 1) },
                    modifier = Modifier.testTag("ei_op_${o.name.lowercase()}"),
                )
            }
            Text(stringResource(if (e.operacion == OperacionEcIntegral.VOLTERRA) R.string.ei_forma_volterra else if (e.operacion == OperacionEcIntegral.FREDHOLM) R.string.ei_forma_fredholm else R.string.ei_forma_valores), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("ei_forma"))
            EnlaceFicha(e.operacion.metodo)
            TituloParte(ParteFormulario.PROBLEMA)
            val op = e.operacion
            if (op != OperacionEcIntegral.VALORES) campo(CampoEcIntegral.F, e.f, "ei_f", Modifier.fillMaxWidth()) { onEntrada(e.copy(f = it)) }
            campo(CampoEcIntegral.NUCLEO, e.nucleo, "ei_nucleo", Modifier.fillMaxWidth(), R.string.ei_nucleo_ayuda) { onEntrada(e.copy(nucleo = it)) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (op != OperacionEcIntegral.VALORES) campo(CampoEcIntegral.LAMBDA, e.lambda, "ei_lambda", Modifier.weight(1f)) { onEntrada(e.copy(lambda = it)) }
                else campo(CampoEcIntegral.CUANTOS, e.cuantos, "ei_cuantos", Modifier.weight(1f)) { onEntrada(e.copy(cuantos = it)) }
                campo(CampoEcIntegral.A, e.a, "ei_a", Modifier.weight(1f)) { onEntrada(e.copy(a = it)) }
                campo(CampoEcIntegral.B, e.b, "ei_b", Modifier.weight(1f)) { onEntrada(e.copy(b = it)) }
            }
        },
        resultado = {
            (estado.salida as? SalidaEcIntegral.Terminada)?.let { Resultados(it, guardar) }

        },
    )
}

@Composable
private fun textoDelError(e: SalidaEcIntegral.ErrorEntrada): String {
    val motivo = when (val m = e.motivo) {
        Motivo.Falta -> stringResource(R.string.rz_falta)
        Motivo.NoEsNumero -> stringResource(R.string.rz_no_numero)
        Motivo.NoEsEntero -> stringResource(R.string.rz_no_entero)
        is Motivo.Texto -> m.mensaje
    }
    return stringResource(R.string.rz_error_campo, stringResource(e.campo.nombre), motivo)
}

@Composable
private fun Resultados(s: SalidaEcIntegral.Terminada, guardar: AccionGuardar?) {
    val valor = (s.resultado as? Resultado.Exito)?.valor
    val graficasAntes = buildList {                    s.grafica?.let { g ->

                        add(GraficaResultado(stringResource(R.string.ei_grafica), "ei_grafica") { alto ->
                 Column {
                            Text(stringResource(R.string.ei_guardar_ayuda), style = MaterialTheme.typography.bodySmall)
                            LinePlot(g, stringResource(R.string.rz_grafica_descripcion, stringResource(R.string.ei_grafica)), Modifier.testTag("ei_grafica"), alto = alto)
                        }
                })
        }
    }
    ResultadoModulo(s.resultado, s.duracionMs, sufijo = "_ei", guardar = guardar, informe = DatosInforme(R.string.mod_ec_integral, s.entrada?.paraInforme(textosRecursos()).orEmpty(), listOfNotNull(s.grafica?.let { R.string.ei_grafica to it })), graficas = graficasAntes, explicacion = {
            (valor as? ValoresNucleo)?.let { v ->
                SeccionResultado(stringResource(R.string.ei_seccion_valores)) {
                    Column(Modifier.testTag("ei_valores")) {
                        for ((i, l) in v.caracteristicos.withIndex()) Text(stringResource(R.string.ei_valor_k, i + 1, "%.12g".formatearRaiz(l).replace('.', ',')), style = MaterialTheme.typography.bodyMedium)
                        Text(stringResource(if (v.simetrico) R.string.ei_simetrico else R.string.ei_no_simetrico), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        })
}
