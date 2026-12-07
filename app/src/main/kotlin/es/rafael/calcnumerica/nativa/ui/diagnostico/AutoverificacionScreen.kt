package es.rafael.calcnumerica.nativa.ui.diagnostico

import es.rafael.calcnumerica.core.formato.formatearRaiz
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import es.rafael.calcnumerica.core.common.InformeBateria
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.dominio.Autoverificacion
import es.rafael.calcnumerica.nativa.dominio.Fichas
import es.rafael.calcnumerica.nativa.informes.InformeAutoverificacion
import es.rafael.calcnumerica.nativa.informes.TextosAutoverificacion
import es.rafael.calcnumerica.nativa.informes.TextosInforme
import es.rafael.calcnumerica.nativa.ui.componentes.BotonInformePdf
import es.rafael.calcnumerica.nativa.ui.componentes.CabeceraModulo
import es.rafael.calcnumerica.nativa.ui.componentes.fechaInforme
import es.rafael.calcnumerica.nativa.ui.theme.EstiloNumerico
import es.rafael.calcnumerica.nativa.ui.conSeparador

/**
 * «Comprobar este móvil» (fase 21E), dentro del módulo Diagnóstico y con un botón en Ajustes. Con [alAbrir] = true empieza nada más abrirse
 * (una sola vez: no al volver de otra pantalla ni al girar).
 */
@Composable
fun AutoverificacionScreen(onVolver: (() -> Unit)?, alAbrir: Boolean = false) {
    val app = LocalContext.current.applicationContext
    val viewModel: AutoverificacionViewModel = viewModel(factory = viewModelFactory { initializer { AutoverificacionViewModel({ Autoverificacion.casos(Fichas.cargar(app.resources).values) }) } })
    val estado by viewModel.estado.collectAsState()
    var arrancada by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (alAbrir && !arrancada) {
            arrancada = true
            viewModel.comprobar()
        }
    }
    AutoverificacionContenido(estado, movil(), viewModel::comprobar, viewModel::cancelar, onVolver)
}

/** «Móvil: Xiaomi 2201117TY · Android 16 · API 36». */
@Composable
fun movil(): String = stringResource(R.string.av_movil, "${Build.MANUFACTURER} ${Build.MODEL}", Build.VERSION.RELEASE ?: "", Build.VERSION.SDK_INT)

/** Contenido sin estado propio, para probarlo con cualquier estado y tamaño. */
@Composable
fun AutoverificacionContenido(estado: EstadoAutoverificacion, movil: String, onComprobar: () -> Unit, onCancelar: () -> Unit, onVolver: (() -> Unit)?, modifier: Modifier = Modifier) {
    val recursos = LocalResources.current
    val t = TextosInforme.deRecursos(recursos)
    Scaffold(modifier = modifier.testTag("pantalla_autoverificacion"), topBar = { CabeceraModulo(stringResource(R.string.av_titulo), onVolver = onVolver) }) { relleno ->
        Column(
            Modifier.fillMaxSize().padding(relleno).padding(horizontal = 16.dp, vertical = 8.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(stringResource(R.string.av_intro), style = MaterialTheme.typography.bodyMedium)
            Text(movil, style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("av_movil"))
            if (estado.enCurso) {
                LinearProgressIndicator(progress = { estado.fraccion.toFloat() }, modifier = Modifier.fillMaxWidth().testTag("av_progreso"))
                Text(stringResource(R.string.av_caso, estado.etapa), style = EstiloNumerico, maxLines = 2, modifier = Modifier.testTag("av_etapa"))
                OutlinedButton(onClick = onCancelar, modifier = Modifier.fillMaxWidth().testTag("av_cancelar")) { Text(stringResource(R.string.av_cancelar)) }
            } else {
                Button(onClick = onComprobar, modifier = Modifier.fillMaxWidth().testTag("av_comprobar")) {
                    Text(stringResource(if (estado.informe == null) R.string.av_comprobar else R.string.av_repetir))
                }
            }
            estado.error?.let { Text(stringResource(R.string.av_fallo, it), color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("av_fallo")) }
            estado.informe?.let { Informe(it, movil, t) }
        }
    }
}

@Composable
private fun Informe(i: InformeBateria, movil: String, t: TextosInforme) {
    val bien = !i.cancelada && i.discrepancias.isEmpty()
    Card(
        Modifier.fillMaxWidth().testTag("av_tarjeta"),
        colors = if (bien) CardDefaults.cardColors() else CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(TextosAutoverificacion.resumen(i, t), style = MaterialTheme.typography.titleMedium, modifier = Modifier.testTag("av_resumen"))
            Text(stringResource(R.string.av_tiempo, "%.1f".formatearRaiz(i.duracionMs / 1000.0).conSeparador()), style = MaterialTheme.typography.bodySmall)
            if (bien) Text(stringResource(R.string.av_todo_bien), modifier = Modifier.testTag("av_todo_bien"))
        }
    }
    Text(stringResource(R.string.av_por_areas), style = MaterialTheme.typography.titleSmall)
    for ((a, correctas, n) in TextosAutoverificacion.porAreas(i)) {
        Text(stringResource(R.string.av_area_fila, stringResource(TextosAutoverificacion.area(a)), correctas, n), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("av_area_${a.name.lowercase()}"))
    }
    val malos = i.discrepancias
    if (malos.isNotEmpty()) {
        HorizontalDivider()
        Text(stringResource(R.string.av_discrepancias), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.error)
        for ((k, r) in malos.withIndex()) {
            Column(Modifier.fillMaxWidth().testTag("av_discrepancia_$k"), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(R.string.av_discrepancia_titulo, stringResource(TextosAutoverificacion.area(r.caso.area)), TextosAutoverificacion.caso(r, t)), style = MaterialTheme.typography.labelLarge)
                for (linea in TextosAutoverificacion.detalle(r, t)) Text(linea, style = EstiloNumerico)
            }
        }
    }
    BotonInformePdf("av_pdf") { InformeAutoverificacion.modelo(i, movil, t, fechaInforme()) }
}
