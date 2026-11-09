package es.rafael.calcnumerica.nativa.ui.edo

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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Traza
import es.rafael.calcnumerica.core.plot.Graficos2D
import es.rafael.calcnumerica.core.plot.GraficosEdo
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.ui.componentes.AccionGuardar
import es.rafael.calcnumerica.nativa.ui.componentes.CampoTexto
import es.rafael.calcnumerica.nativa.ui.componentes.ResultadoCard
import es.rafael.calcnumerica.nativa.ui.componentes.TablaTraza
import es.rafael.calcnumerica.nativa.ui.graficos.LinePlot
import es.rafael.calcnumerica.nativa.ui.nombreRes
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
import es.rafael.calcnumerica.nativa.ui.viewModelConSesion

/** Módulo EDO de valor inicial (SPEC §13, fase 10A: métodos explícitos y multipaso). */
@Composable
fun EdoScreen(onVolver: () -> Unit, viewModel: EdoViewModel = viewModelConSesion { EdoViewModel(it) }) {
    val estado by viewModel.estado.collectAsState()
    EdoContenido(
        estado = estado,
        onEntrada = viewModel::cambiar,
        onCalcular = viewModel::calcular,
        onCancelar = viewModel::cancelar,
        onEjemplo = viewModel::ejemplo,
        guardar = AccionGuardar(viewModel::nombreSugerido, viewModel::guardarComoVariable),
        onVolver = onVolver,
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EdoContenido(
    estado: EstadoEdo,
    onEntrada: (EntradaEdo) -> Unit,
    onCalcular: () -> Unit,
    onCancelar: () -> Unit,
    onEjemplo: (EjemploEdo) -> Unit,
    guardar: AccionGuardar?,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val e = estado.entrada
    val error = estado.salida as? SalidaEdo.ErrorEntrada
    @Composable
    fun campo(etiqueta: Int, valor: String, tag: String, culpable: CampoEdo, mod: Modifier = Modifier, ayuda: String? = null, lineas: Int = 1, alCambiar: (String) -> Unit) {
        CampoTexto(
            etiqueta = stringResource(etiqueta), valor = valor, etiquetaTest = tag, modifier = mod,
            mensajeError = error?.takeIf { it.campo == culpable }?.let { textoDelError(it) }, etiquetaError = "ed_error_entrada",
            ayuda = ayuda, lineas = lineas, alCambiar = alCambiar,
        )
    }
    Scaffold(
        modifier = modifier.testTag("pantalla_edo"),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.ed_titulo)) },
                navigationIcon = { TextButton(onClick = onVolver, modifier = Modifier.testTag("boton_volver")) { Text(stringResource(R.string.accion_volver)) } },
            )
        },
    ) { relleno ->
        Column(
            Modifier.fillMaxSize().padding(relleno).verticalScroll(rememberScrollState()).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SelectorMetodo(e.metodo) { onEntrada(e.copy(metodo = it)) }
            Text(stringResource(ayudaDe(e.metodo)), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("ed_ayuda"))
            Text(stringResource(R.string.ed_ejemplos), style = MaterialTheme.typography.labelMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (ej in EjemploEdo.entries) AssistChip(onClick = { onEjemplo(ej) }, label = { Text(stringResource(ej.nombre), fontSize = 12.sp) }, modifier = Modifier.testTag("ed_ej_${ej.name.lowercase()}"))
            }
            campo(R.string.ed_ecuaciones, e.ecuaciones, "ed_ecuaciones", CampoEdo.ECUACIONES, ayuda = stringResource(R.string.ed_ecuaciones_ayuda), lineas = 3) { onEntrada(e.copy(ecuaciones = it)) }
            val estados = estado.estados
            campo(
                R.string.ed_iniciales, e.iniciales, "ed_iniciales", CampoEdo.INICIALES,
                ayuda = if (estados != null) stringResource(R.string.ed_iniciales_estados, estados.joinToString(", ")) else stringResource(R.string.ed_iniciales_ayuda),
            ) { onEntrada(e.copy(iniciales = it)) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                campo(R.string.ed_t0, e.t0, "ed_t0", CampoEdo.T0, Modifier.weight(1f)) { onEntrada(e.copy(t0 = it)) }
                campo(R.string.ed_t1, e.t1, "ed_t1", CampoEdo.T1, Modifier.weight(1f)) { onEntrada(e.copy(t1 = it)) }
            }
            if (e.metodo.esPasoFijo()) {
                campo(R.string.ed_paso, e.paso, "ed_paso", CampoEdo.PASO, ayuda = stringResource(R.string.ed_paso_ayuda)) { onEntrada(e.copy(paso = it)) }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    campo(R.string.ed_rtol, e.rtol, "ed_rtol", CampoEdo.RTOL, Modifier.weight(1f)) { onEntrada(e.copy(rtol = it)) }
                    campo(R.string.ed_atol, e.atol, "ed_atol", CampoEdo.ATOL, Modifier.weight(1f)) { onEntrada(e.copy(atol = it)) }
                }
                Text(stringResource(R.string.ed_atol_ayuda), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                campo(R.string.ed_puntos, e.puntos, "ed_puntos", CampoEdo.PUNTOS, ayuda = stringResource(R.string.ed_puntos_ayuda)) { onEntrada(e.copy(puntos = it)) }
            }
            Button(onClick = onCalcular, enabled = !estado.enCurso, modifier = Modifier.fillMaxWidth().testTag("ed_calcular")) { Text(stringResource(R.string.ed_calcular), maxLines = 1) }
            if (estado.enCurso) {
                LinearProgressIndicator(Modifier.fillMaxWidth().testTag("ed_progreso"))
                OutlinedButton(onClick = onCancelar, modifier = Modifier.fillMaxWidth().testTag("ed_cancelar")) { Text(stringResource(R.string.rz_cancelar)) }
            }
            (estado.salida as? SalidaEdo.Terminada)?.let { Resultados(it, guardar) }
        }
    }
}

private fun ayudaDe(m: MetodoId): Int = when (m) {
    MetodoId.EDO_RK45 -> R.string.ed_ayuda_rk45
    MetodoId.EDO_AB2, MetodoId.EDO_AB4 -> R.string.ed_ayuda_adams
    MetodoId.EDO_AB2_AM2, MetodoId.EDO_AB4_AM4 -> R.string.ed_ayuda_pc
    else -> R.string.ed_ayuda_rk
}

@Composable
private fun textoDelError(e: SalidaEdo.ErrorEntrada): String {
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
private fun Resultados(s: SalidaEdo.Terminada, guardar: AccionGuardar?) {
    ResultadoCard(s.resultado, s.duracionMs, sufijo = "_ed", guardar = guardar, resumirVectores = true)
    val p = s.presentacion ?: return
    Text(
        if (s.metodo == MetodoId.EDO_RK45) stringResource(R.string.ed_pasos_adaptativo, p.pasos, p.rechazados) else stringResource(R.string.ed_pasos_fijo, p.pasos),
        style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("ed_pasos"),
    )
    p.escena?.let {
        Text(stringResource(R.string.ed_grafica), style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.testTag("ed_leyenda")) {
            for ((i, n) in p.nombres.take(GraficosEdo.MAX_ESTADOS).withIndex()) Text(stringResource(R.string.ed_leyenda_estado, n), color = Color(Graficos2D.color(i)), fontSize = 13.sp)
        }
        LinePlot(it, stringResource(R.string.rz_grafica_descripcion, stringResource(R.string.ed_grafica)), Modifier.testTag("ed_grafica"))
    }
    Text(stringResource(R.string.ed_tabla), style = MaterialTheme.typography.titleSmall)
    TablaTraza(Traza(p.tabla.columnas, List(p.tabla.numFilas) { p.tabla.fila(it) }), Modifier.testTag("ed_tabla"), primeraEntera = false, maxFilas = 60)
}

@Composable
private fun SelectorMetodo(metodo: MetodoId, onElegir: (MetodoId) -> Unit) {
    var abierto by remember { mutableStateOf(false) }
    Column {
        Text(stringResource(R.string.ed_metodo), style = MaterialTheme.typography.labelMedium)
        OutlinedButton(onClick = { abierto = true }, modifier = Modifier.fillMaxWidth().testTag("ed_metodo")) { Text(stringResource(metodo.nombreRes()) + "  ▾", maxLines = 1) }
        DropdownMenu(expanded = abierto, onDismissRequest = { abierto = false }) {
            for (m in METODOS_EDO) {
                DropdownMenuItem(text = { Text(stringResource(m.nombreRes())) }, onClick = { abierto = false; onElegir(m) }, modifier = Modifier.testTag("ed_metodo_${m.name.lowercase()}"))
            }
        }
    }
}
