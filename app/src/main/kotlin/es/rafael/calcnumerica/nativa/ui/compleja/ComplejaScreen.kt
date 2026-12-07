package es.rafael.calcnumerica.nativa.ui.compleja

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
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.complex.CerosYPolos
import es.rafael.calcnumerica.core.complex.ResiduoComplejo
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

/** Módulo «Variable compleja» (fase 25C, nivel Avanzado). */
@Composable
fun ComplejaScreen(onVolver: () -> Unit, viewModel: ComplejaViewModel = viewModelConSesion { ComplejaViewModel(it) }) {
    val estado by viewModel.estado.collectAsState()
    RecordarFormulario(estado.entrada, Formularios.COMPLEJA, viewModel, viewModel::cambiar)
    androidx.compose.runtime.LaunchedEffect(Unit) { viewModel.recibirMetodo() } // fase 29B: el método elegido en la búsqueda
    ComplejaContenido(estado, viewModel::cambiar, viewModel::calcular, viewModel::cancelar, viewModel::ejemplo, AccionGuardar(viewModel::nombreSugerido, viewModel::guardarComoVariable), onVolver)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ComplejaContenido(
    estado: EstadoCompleja,
    onEntrada: (EntradaCompleja) -> Unit,
    onCalcular: () -> Unit,
    onCancelar: () -> Unit,
    onEjemplo: (EjemploCompleja) -> Unit,
    guardar: AccionGuardar?,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val e = estado.entrada
    val op = e.operacion
    val error = estado.salida as? SalidaCompleja.ErrorEntrada
    @Composable
    fun campo(etiqueta: Int, valor: String, tag: String, culpable: CampoCompleja, mod: Modifier = Modifier, ayuda: Int? = null, alCambiar: (String) -> Unit) {
        CampoTexto(
            etiqueta = stringResource(etiqueta), valor = valor, etiquetaTest = tag, modifier = mod,
            mensajeError = error?.takeIf { it.campo == culpable }?.let { textoDelError(it) }, etiquetaError = "vc_error_entrada",
            ayuda = ayuda?.let { stringResource(it) }, alCambiar = alCambiar,
        )
    }
    PantallaModulo(
        titulo = stringResource(R.string.mod_compleja), etiquetaPantalla = "pantalla_compleja", prefijo = "vc", textoCalcular = stringResource(R.string.vc_calcular),
        onVolver = onVolver, onCalcular = onCalcular, calculando = estado.enCurso, onCancelar = onCancelar,
        resumen = resumenDe(e.funcion, e.curva.siUsa(op.usaContorno && e.tipo == TipoContorno.PARAMETRICO)), claveResultado = (estado.salida as? SalidaCompleja.Terminada)?.takeIf { it.resultado is Resultado.Exito },
        modifier = modifier, abrirFormulario = error != null, usaAngulos = false,
        ejemplos = EjemploCompleja.entries.map { ej -> EjemploUi(stringResource(ej.nombre), "vc_ej_${ej.name.lowercase()}", stringResource(ej.queMuestra)) { onEjemplo(ej) } },
        formulario = {
            Text(stringResource(R.string.vc_ayuda), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("vc_ayuda"))
            TituloParte(ParteFormulario.METODO)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("vc_operaciones")) {
                for (o in OperacionCompleja.entries) FilterChip(
                    selected = op == o, onClick = { onEntrada(e.copy(operacion = o)) }, label = { Text(stringResource(o.nombre), fontSize = 12.sp, maxLines = 1) },
                    modifier = Modifier.testTag("vc_op_${o.name.lowercase()}"),
                )
            }
            EnlaceFicha(op.metodo)
            TituloParte(ParteFormulario.PROBLEMA)
            campo(R.string.vc_funcion, e.funcion, "vc_funcion", CampoCompleja.FUNCION, ayuda = R.string.vc_funcion_ayuda) { onEntrada(e.copy(funcion = it)) }
            if (op.usaContorno) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("vc_tipos")) {
                    for (t in TipoContorno.entries) FilterChip(
                        selected = e.tipo == t, onClick = { onEntrada(e.copy(tipo = t)) }, label = { Text(stringResource(t.nombre), fontSize = 12.sp) },
                        modifier = Modifier.testTag("vc_tipo_${t.name.lowercase()}"),
                    )
                }
                when (e.tipo) {
                    TipoContorno.CIRCULO -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        campo(R.string.vc_centro, e.centro, "vc_centro", CampoCompleja.CENTRO, Modifier.weight(1f)) { onEntrada(e.copy(centro = it)) }
                        campo(R.string.vc_radio, e.radio, "vc_radio", CampoCompleja.RADIO, Modifier.weight(1f)) { onEntrada(e.copy(radio = it)) }
                    }
                    TipoContorno.RECTANGULO -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            campo(R.string.vc_x0, e.x0, "vc_x0", CampoCompleja.X0, Modifier.weight(1f)) { onEntrada(e.copy(x0 = it)) }
                            campo(R.string.vc_x1, e.x1, "vc_x1", CampoCompleja.X1, Modifier.weight(1f)) { onEntrada(e.copy(x1 = it)) }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            campo(R.string.vc_y0, e.y0, "vc_y0", CampoCompleja.Y0, Modifier.weight(1f)) { onEntrada(e.copy(y0 = it)) }
                            campo(R.string.vc_y1, e.y1, "vc_y1", CampoCompleja.Y1, Modifier.weight(1f)) { onEntrada(e.copy(y1 = it)) }
                        }
                    }
                    TipoContorno.PARAMETRICO -> {
                        campo(R.string.vc_curva, e.curva, "vc_curva", CampoCompleja.CURVA, ayuda = R.string.vc_curva_ayuda) { onEntrada(e.copy(curva = it)) }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            campo(R.string.vc_t_a, e.tA, "vc_t_a", CampoCompleja.T_A, Modifier.weight(1f)) { onEntrada(e.copy(tA = it)) }
                            campo(R.string.vc_t_b, e.tB, "vc_t_b", CampoCompleja.T_B, Modifier.weight(1f)) { onEntrada(e.copy(tB = it)) }
                        }
                    }
                }
            }
            if (op == OperacionCompleja.RESIDUO) campo(R.string.vc_punto, e.punto, "vc_punto", CampoCompleja.PUNTO, ayuda = R.string.vc_punto_ayuda) { onEntrada(e.copy(punto = it)) }
            if (op == OperacionCompleja.INTEGRAL_REAL) campo(R.string.vc_r, e.r, "vc_r", CampoCompleja.BUSQUEDA, ayuda = R.string.vc_r_ayuda) { onEntrada(e.copy(r = it)) }
            Text(stringResource(R.string.vc_ventana_titulo), style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                campo(R.string.vc_vx0, e.vx0, "vc_vx0", CampoCompleja.VX0, Modifier.weight(1f)) { onEntrada(e.copy(vx0 = it)) }
                campo(R.string.vc_vx1, e.vx1, "vc_vx1", CampoCompleja.VX1, Modifier.weight(1f)) { onEntrada(e.copy(vx1 = it)) }
                campo(R.string.vc_vy0, e.vy0, "vc_vy0", CampoCompleja.VY0, Modifier.weight(1f)) { onEntrada(e.copy(vy0 = it)) }
                campo(R.string.vc_vy1, e.vy1, "vc_vy1", CampoCompleja.VY1, Modifier.weight(1f)) { onEntrada(e.copy(vy1 = it)) }
            }
        },
        resultado = {
            (estado.salida as? SalidaCompleja.Terminada)?.let { Resultados(it, guardar) }

        },
    )
}

@Composable
private fun textoDelError(e: SalidaCompleja.ErrorEntrada): String {
    val motivo = when (val m = e.motivo) {
        Motivo.Falta -> stringResource(R.string.rz_falta)
        Motivo.NoEsNumero -> stringResource(R.string.rz_no_numero)
        Motivo.NoEsEntero -> stringResource(R.string.rz_no_entero)
        is Motivo.Texto -> m.mensaje
    }
    return stringResource(R.string.rz_error_campo, stringResource(e.campo.nombre), motivo)
}

private fun fmt(x: Double) = "%.10g".formatearRaiz(x).replace('.', ',')

@Composable
private fun Resultados(s: SalidaCompleja.Terminada, guardar: AccionGuardar?) {
    val d = s.dibujos
    val graficas = listOfNotNull(d?.coloreado?.let { R.string.vc_grafica_coloreado to it }, d?.imagen?.let { R.string.vc_grafica_imagen to it })
    val informe = DatosInforme(R.string.mod_compleja, s.entrada?.paraInforme(textosRecursos()).orEmpty(), graficas)
    val graficasAntes = buildList {                    d?.let {
                        add(GraficaResultado(stringResource(R.string.vc_grafica_coloreado), "vc_grafica_coloreado") { alto ->
                 Column {
                            Text(stringResource(R.string.vc_leyenda_coloreado), style = MaterialTheme.typography.bodySmall)
                            LinePlot(it.coloreado, stringResource(R.string.rz_grafica_descripcion, stringResource(R.string.vc_grafica_coloreado)), Modifier.testTag("vc_grafica_coloreado"), alto = alto)
                        }
                })
                        add(GraficaResultado(stringResource(R.string.vc_grafica_imagen), "vc_grafica_imagen") { alto ->
                 Column {
                            Text(stringResource(R.string.vc_leyenda_imagen), style = MaterialTheme.typography.bodySmall)
                            LinePlot(it.imagen, stringResource(R.string.rz_grafica_descripcion, stringResource(R.string.vc_grafica_imagen)), Modifier.testTag("vc_grafica_imagen"), alto = alto)
                        }
                })
        }
    }
    ResultadoModulo(s.resultado, s.duracionMs, sufijo = "_vc", guardar = guardar, informe = informe, graficas = graficasAntes, explicacion = {
            when (val v = (s.resultado as? Resultado.Exito)?.valor) {
                is ResiduoComplejo -> Text(stringResource(R.string.vc_orden_polo, v.orden), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("vc_orden"))
                is CerosYPolos -> Column(Modifier.testTag("vc_puntos")) {
                    Text(stringResource(R.string.vc_balance, v.balance, v.ceros, v.polos), style = MaterialTheme.typography.bodyMedium)
                    for (p in v.puntos) Text(
                        stringResource(if (p.orden > 0) R.string.vc_cero else R.string.vc_polo, fmt(p.re), fmt(p.im), kotlin.math.abs(p.orden)),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                else -> Unit
            }
        })
}
