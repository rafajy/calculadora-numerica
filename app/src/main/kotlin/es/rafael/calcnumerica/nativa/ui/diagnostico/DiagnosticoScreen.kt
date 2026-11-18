package es.rafael.calcnumerica.nativa.ui.diagnostico

import es.rafael.calcnumerica.nativa.ui.componentes.CabeceraModulo
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import es.rafael.calcnumerica.core.expr.ModoAngulo
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.ui.viewModelConSesion
import es.rafael.calcnumerica.nativa.ejecucion.EstadoTrabajo
import es.rafael.calcnumerica.nativa.ui.componentes.AccionGuardar
import es.rafael.calcnumerica.nativa.ui.componentes.ResultadoCard

/** Lo que la pantalla puede pedir; agrupado para no pasar seis lambdas sueltas. */
class AccionesDiagnostico(
    val onCalcular: (String) -> Unit,
    val onSumar1e7: () -> Unit,
    val onSumar1e9: () -> Unit,
    val onSumar1e9ConLimite: () -> Unit,
    val onCancelar: () -> Unit,
    val onEntorno: () -> Unit,
    val onModoAngulo: (ModoAngulo) -> Unit = {},
    val guardar: AccionGuardar? = null,
    /** `null`: sin botón «Volver» (se vuelve con el Atrás del sistema). */
    val onVolver: (() -> Unit)? = null,
    /** «Comprobar este móvil» (21E); `null`: sin botón. */
    val onComprobarMovil: (() -> Unit)? = null,
) {
    companion object {
        val Vacias = AccionesDiagnostico({}, {}, {}, {}, {}, {}, {})
    }
}

/** Pantalla de diagnóstico, con estado propio (ViewModel). */
@Composable
fun DiagnosticoScreen(onEntorno: () -> Unit, onVolver: (() -> Unit)? = null, onComprobarMovil: (() -> Unit)? = null, viewModel: DiagnosticoViewModel = viewModelConSesion { DiagnosticoViewModel(it) }) {
    val estado by viewModel.estado.collectAsState()
    DiagnosticoContenido(
        estado = estado,
        acciones = AccionesDiagnostico(
            onCalcular = viewModel::calcular,
            onSumar1e7 = { viewModel.sumar(DiagnosticoViewModel.DIEZ_A_LA_7) },
            onSumar1e9 = { viewModel.sumar(DiagnosticoViewModel.DIEZ_A_LA_9) },
            onSumar1e9ConLimite = { viewModel.sumar(DiagnosticoViewModel.DIEZ_A_LA_9, maxTiempoMs = 2_000L) },
            onCancelar = viewModel::cancelar,
            onEntorno = onEntorno,
            onModoAngulo = viewModel::cambiarModoAngulo,
            guardar = AccionGuardar(viewModel::nombreSugerido, viewModel::guardarComoVariable),
            onVolver = onVolver,
            onComprobarMovil = onComprobarMovil,
        ),
    )
}

/** Contenido sin estado propio: así se prueba con cualquier estado y tamaño de pantalla. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiagnosticoContenido(
    estado: EstadoDiagnostico,
    acciones: AccionesDiagnostico,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier,
        topBar = {
            CabeceraModulo(stringResource(R.string.diag_titulo), onVolver = acciones.onVolver) {
                TextButton(onClick = acciones.onEntorno, modifier = Modifier.testTag("boton_entorno")) {
                    Text(stringResource(R.string.diag_entorno))
                }
            }
        },
    ) { relleno ->
        val enCurso = estado.trabajo is EstadoTrabajo.EnCurso
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(relleno)
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SeccionExpresion(estado, acciones.onCalcular, onModoAngulo = acciones.onModoAngulo, guardar = acciones.guardar)
            HorizontalDivider()
            Text(stringResource(R.string.diag_sumas_titulo), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.diag_intro), style = MaterialTheme.typography.bodyMedium)
            Button(onClick = acciones.onSumar1e7, enabled = !enCurso, modifier = Modifier.fillMaxWidth().testTag("boton_1e7")) {
                Text(stringResource(R.string.diag_sumar_1e7))
            }
            Button(onClick = acciones.onSumar1e9, enabled = !enCurso, modifier = Modifier.fillMaxWidth().testTag("boton_1e9")) {
                Text(stringResource(R.string.diag_sumar_1e9))
            }
            OutlinedButton(onClick = acciones.onSumar1e9ConLimite, enabled = !enCurso, modifier = Modifier.fillMaxWidth().testTag("boton_1e9_limite")) {
                Text(stringResource(R.string.diag_sumar_1e9_limite))
            }
            when (val t = estado.trabajo) {
                EstadoTrabajo.Inactivo -> Unit
                is EstadoTrabajo.EnCurso -> TarjetaProgreso(t, acciones.onCancelar)
                is EstadoTrabajo.Terminado -> ResultadoCard(t.resultado, estado.duracionMs, referencia = estado.referencia, guardar = acciones.guardar, desplazarAlAparecer = false)
            }
            acciones.onComprobarMovil?.let { comprobar ->
                HorizontalDivider()
                OutlinedButton(onClick = comprobar, modifier = Modifier.fillMaxWidth().testTag("diag_comprobar_movil")) {
                    Text(stringResource(R.string.diag_comprobar_movil))
                }
            }
        }
    }
}

@Composable
private fun TarjetaProgreso(t: EstadoTrabajo.EnCurso, onCancelar: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth().testTag("tarjeta_progreso")) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val f = t.fraccion
            if (f == null) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                Text(t.etapa ?: stringResource(R.string.diag_calculando))
            } else {
                LinearProgressIndicator(progress = { f.toFloat() }, modifier = Modifier.fillMaxWidth())
                Text(
                    stringResource(R.string.diag_progreso, t.etapa ?: stringResource(R.string.diag_calculando), (f * 100).toInt()),
                    modifier = Modifier.testTag("texto_progreso"),
                )
            }
            OutlinedButton(onClick = onCancelar, modifier = Modifier.fillMaxWidth().testTag("boton_cancelar")) {
                Text(stringResource(R.string.diag_cancelar))
            }
        }
    }
}
