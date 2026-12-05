package es.rafael.calcnumerica.nativa.ui.practicas

import es.rafael.calcnumerica.nativa.ui.componentes.CabeceraModulo
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import es.rafael.calcnumerica.core.teaching.Dificultad
import es.rafael.calcnumerica.core.teaching.Ejercicio
import es.rafael.calcnumerica.core.teaching.Tema
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.informes.InformePractica
import es.rafael.calcnumerica.nativa.informes.TextosInforme
import es.rafael.calcnumerica.nativa.ui.aTexto
import es.rafael.calcnumerica.nativa.ui.componentes.BotonInformePdf
import es.rafael.calcnumerica.nativa.ui.componentes.CampoTexto
import es.rafael.calcnumerica.nativa.ui.componentes.fechaInforme
import es.rafael.calcnumerica.nativa.ui.conIndices
import es.rafael.calcnumerica.nativa.ui.viewModelConSesion

/** Prácticas (SPEC §15): enunciados con semilla, autocorrección, pistas, progreso en el proyecto y PDF con o sin soluciones. */
@Composable
fun PracticasScreen(onVolver: () -> Unit, viewModel: PracticasViewModel = viewModelConSesion { PracticasViewModel(it) }) {
    val estado by viewModel.estado.collectAsState()
    PracticasContenido(
        estado = estado,
        acciones = AccionesPracticas(
            cambiar = viewModel::cambiar, nuevaSemilla = viewModel::nuevaSemilla, alternarTema = viewModel::alternarTema, generar = viewModel::generar,
            escribir = viewModel::escribir, comprobar = viewModel::comprobar, pista = viewModel::pista, verSolucion = viewModel::verSolucion,
            reiniciar = viewModel::reiniciar,
        ),
        onVolver = onVolver,
    )
}

/** Lo que la pantalla puede pedir (agrupado para no arrastrar diez parámetros). */
class AccionesPracticas(
    val cambiar: (ConfigPractica) -> Unit = {},
    val nuevaSemilla: () -> Unit = {},
    val alternarTema: (Tema) -> Unit = {},
    val generar: () -> Unit = {},
    val escribir: (Int, Int, String) -> Unit = { _, _, _ -> },
    val comprobar: (Int, Int) -> Unit = { _, _ -> },
    val pista: (Int) -> Unit = {},
    val verSolucion: (Int, Int) -> Unit = { _, _ -> },
    val reiniciar: () -> Unit = {},
)

private fun Tema.etiqueta(): Int = when (this) {
    Tema.RAICES -> R.string.pr_tema_raices
    Tema.DERIVADAS -> R.string.pr_tema_derivadas
    Tema.INTEGRALES -> R.string.pr_tema_integrales
    Tema.SISTEMAS -> R.string.pr_tema_sistemas
    Tema.EDO -> R.string.pr_tema_edo
    Tema.INTERPOLACION -> R.string.pr_tema_interpolacion
    Tema.OPTIMIZACION -> R.string.pr_tema_optimizacion
    Tema.MATRICES -> R.string.pr_tema_matrices
}

private fun Dificultad.etiqueta(): Int = when (this) {
    Dificultad.FACIL -> R.string.pr_dif_facil
    Dificultad.MEDIA -> R.string.pr_dif_media
    Dificultad.DIFICIL -> R.string.pr_dif_dificil
}

private val VERDE = Color(0xFF2E7D32)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PracticasContenido(estado: EstadoPracticas, acciones: AccionesPracticas, onVolver: () -> Unit, modifier: Modifier = Modifier) {
    val c = estado.config
    Scaffold(
        modifier = modifier.testTag("pantalla_practicas"),
        topBar = {
            CabeceraModulo(stringResource(R.string.pr_titulo), onVolver = onVolver)
        },
    ) { relleno ->
        Column(Modifier.fillMaxSize().padding(relleno).verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            es.rafael.calcnumerica.nativa.ui.componentes.TareaDeModulo(es.rafael.calcnumerica.nativa.dominio.Modulo.PRACTICAS)
            Text(stringResource(R.string.pr_ayuda), style = MaterialTheme.typography.bodySmall)
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CampoTexto(
                    stringResource(R.string.pr_semilla), c.semilla, "pr_semilla", Modifier.weight(1f),
                    mensajeError = if (estado.problema == ProblemaConfig.SEMILLA) stringResource(R.string.pr_error_semilla) else null,
                ) { acciones.cambiar(c.copy(semilla = it)) }
                OutlinedButton(onClick = acciones.nuevaSemilla, modifier = Modifier.heightIn(min = 48.dp).testTag("pr_nueva_semilla")) { Text(stringResource(R.string.pr_nueva_semilla), maxLines = 1) }
            }
            Text(stringResource(R.string.pr_dificultad), style = MaterialTheme.typography.labelMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (d in Dificultad.entries) FilterChip(
                    selected = c.dificultad == d, onClick = { acciones.cambiar(c.copy(dificultad = d)) },
                    label = { Text(stringResource(d.etiqueta())) }, modifier = Modifier.testTag("pr_dif_${d.name.lowercase()}"),
                )
            }
            Text(stringResource(R.string.pr_temas), style = MaterialTheme.typography.labelMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (t in Tema.entries) FilterChip(
                    selected = t in c.temas, onClick = { acciones.alternarTema(t) },
                    label = { Text(stringResource(t.etiqueta()), fontSize = 12.sp) }, modifier = Modifier.testTag("pr_tema_${t.name.lowercase()}"),
                )
            }
            if (estado.problema == ProblemaConfig.TEMAS) Text(stringResource(R.string.pr_error_temas), color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("pr_error_temas"))
            CampoTexto(
                stringResource(R.string.pr_ejercicios), c.ejercicios, "pr_ejercicios",
                mensajeError = if (estado.problema == ProblemaConfig.EJERCICIOS) stringResource(R.string.pr_error_ejercicios) else null,
            ) { acciones.cambiar(c.copy(ejercicios = it)) }
            Button(onClick = acciones.generar, enabled = !estado.generando, modifier = Modifier.fillMaxWidth().testTag("pr_generar")) { Text(stringResource(R.string.pr_generar)) }
            if (estado.generando) LinearProgressIndicator(Modifier.fillMaxWidth().testTag("pr_generando"))
            val p = estado.practica ?: return@Column
            val recursos = LocalResources.current
            Text(
                stringResource(R.string.pr_resumen, estado.correctas, p.numPreguntas),
                style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp).testTag("pr_resumen"),
            )
            Text(stringResource(R.string.pr_clave, p.semilla, stringResource(p.dificultad.etiqueta())), style = MaterialTheme.typography.bodySmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                BotonInformePdf("pr_pdf") { InformePractica.modelo(p, false, TextosInforme.deRecursos(recursos), fechaInforme()) }
                BotonInformePdf("pr_pdf_soluciones", etiqueta = R.string.pr_pdf_con_soluciones) { InformePractica.modelo(p, true, TextosInforme.deRecursos(recursos), fechaInforme()) }
                TextButton(onClick = acciones.reiniciar, modifier = Modifier.heightIn(min = 48.dp).testTag("pr_reiniciar")) { Text(stringResource(R.string.pr_reiniciar), maxLines = 1) }
            }
            for ((i, e) in p.ejercicios.withIndex()) TarjetaEjercicio(i, e, estado, acciones)
        }
    }
}

@Composable
private fun TarjetaEjercicio(i: Int, e: Ejercicio, estado: EstadoPracticas, acciones: AccionesPracticas) {
    Card(Modifier.fillMaxWidth().testTag("pr_ejercicio_$i")) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(R.string.pr_ejercicio_titulo, i + 1, e.titulo).conIndices(), style = MaterialTheme.typography.titleSmall)
            Text(e.enunciado.conIndices(), modifier = Modifier.testTag("pr_enunciado_$i"))
            for ((q, pregunta) in e.preguntas.withIndex()) {
                val r = estado.respuesta(i, q)
                Text(pregunta.texto.conIndices(), fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 4.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CampoTexto(stringResource(R.string.pr_respuesta), r.texto, "pr_resp_${i}_$q", Modifier.weight(1f)) { acciones.escribir(i, q, it) }
                    OutlinedButton(onClick = { acciones.comprobar(i, q) }, modifier = Modifier.heightIn(min = 48.dp).testTag("pr_comprobar_${i}_$q")) { Text(stringResource(R.string.pr_comprobar), maxLines = 1) }
                }
                when {
                    r.problema != null -> Text(r.problema, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("pr_fb_${i}_$q"))
                    r.correcta == true -> Text(stringResource(R.string.pr_correcta, r.intentos), color = VERDE, modifier = Modifier.testTag("pr_fb_${i}_$q"))
                    r.correcta == false -> Text(stringResource(R.string.pr_incorrecta), color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("pr_fb_${i}_$q"))
                }
                if (r.solucionVista) {
                    Text(
                        stringResource(R.string.pr_solucion, pregunta.solucion.aTexto(), InformePractica.tolerancia(pregunta, TextosInforme.deRecursos(LocalResources.current))),
                        style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("pr_solucion_${i}_$q"),
                    )
                } else {
                    TextButton(onClick = { acciones.verSolucion(i, q) }, modifier = Modifier.heightIn(min = 48.dp).testTag("pr_ver_solucion_${i}_$q")) { Text(stringResource(R.string.pr_ver_solucion), fontSize = 12.sp) }
                }
            }
            val vistas = estado.pistas[i] ?: 0
            Column(Modifier.testTag("pr_pistas_$i")) {
                for (h in e.pistas.take(vistas)) Text(stringResource(R.string.pr_pista_item, h).conIndices(), style = MaterialTheme.typography.bodySmall)
            }
            if (vistas < e.pistas.size) {
                TextButton(onClick = { acciones.pista(i) }, modifier = Modifier.heightIn(min = 48.dp).testTag("pr_pista_$i")) { Text(stringResource(R.string.pr_pista, vistas + 1, e.pistas.size)) }
            }
        }
    }
}
