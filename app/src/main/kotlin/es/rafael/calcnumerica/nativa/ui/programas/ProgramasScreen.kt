package es.rafael.calcnumerica.nativa.ui.programas

import es.rafael.calcnumerica.nativa.ui.componentes.resumenDe
import es.rafael.calcnumerica.nativa.ui.componentes.GraficaResultado
import es.rafael.calcnumerica.nativa.ui.componentes.ResultadoModulo
import es.rafael.calcnumerica.nativa.ui.componentes.EjemploUi
import es.rafael.calcnumerica.nativa.ui.componentes.PantallaModulo
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import es.rafael.calcnumerica.nativa.ui.componentes.RejillaAcciones
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.expr.EjecucionPrograma
import es.rafael.calcnumerica.core.expr.Programas
import es.rafael.calcnumerica.nativa.ui.theme.EstiloNumerico
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.LinearProgressIndicator
import es.rafael.calcnumerica.nativa.ui.comoTextoResumido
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
import es.rafael.calcnumerica.nativa.ui.paraInforme
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
import es.rafael.calcnumerica.nativa.ui.viewModelConSesion
import es.rafael.calcnumerica.core.common.MetodoId

/** Módulo «Programas» (fase 27J, nivel Avanzado). */
@Composable
fun ProgramasScreen(onVolver: () -> Unit, viewModel: ProgramasViewModel = viewModelConSesion { ProgramasViewModel(it) }) {
    val estado by viewModel.estado.collectAsState()
    val guardados by viewModel.programas.collectAsState()
    RecordarFormulario(estado.entrada, Formularios.PROGRAMAS, viewModel, viewModel::cambiar)
    ProgramasContenido(
        estado, guardados, AccionesProgramas(viewModel::cambiar, viewModel::calcular, viewModel::ejemplo, viewModel::guardar, viewModel::abrir, viewModel::eliminar, viewModel::nuevo, viewModel::cancelar),
        AccionGuardar(viewModel::nombreSugerido, viewModel::guardarComoVariable), onVolver,
    )
}

/** Lo que la pantalla puede pedir al ViewModel. */
class AccionesProgramas(
    val cambiar: (EntradaProgramas) -> Unit = {},
    val ejecutar: () -> Unit = {},
    val ejemplo: (EjemploProgramas) -> Unit = {},
    val guardar: () -> Unit = {},
    val abrir: (String) -> Unit = {},
    val eliminar: (String) -> Unit = {},
    val nuevo: () -> Unit = {},
    val cancelar: () -> Unit = {},
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProgramasContenido(
    estado: EstadoProgramas,
    guardados: List<String>,
    acciones: AccionesProgramas,
    guardar: AccionGuardar?,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val e = estado.entrada
    val error = estado.salida as? SalidaProgramas.ErrorEntrada
    PantallaModulo(
        titulo = stringResource(R.string.mod_programas), etiquetaPantalla = "pantalla_programas", prefijo = "pg", textoCalcular = stringResource(R.string.pg_calcular),
        onVolver = onVolver, onCalcular = acciones.ejecutar, calculando = estado.enCurso, onCancelar = acciones.cancelar,
        resumen = resumenDe(e.fuente.lineSequence().firstOrNull(), e.argumentos), claveResultado = (estado.salida as? SalidaProgramas.Terminada)?.takeIf { it.resultado is Resultado.Exito },
        modifier = modifier, abrirFormulario = error != null, usaAngulos = true,
        ejemplos = EjemploProgramas.entries.map { ej -> EjemploUi(stringResource(ej.nombre), "pg_ej_${ej.name.lowercase()}", stringResource(ej.queMuestra)) { acciones.ejemplo(ej) } },
        formulario = {
            Text(stringResource(R.string.pg_ayuda), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("pg_ayuda"))
            if (guardados.isNotEmpty()) {
                TituloParte(ParteFormulario.PROBLEMA)
                Text(stringResource(R.string.pg_guardados), style = MaterialTheme.typography.titleSmall)
                for ((k, f) in guardados.withIndex()) {
                    val firma = (Programas.analizar(f) as? es.rafael.calcnumerica.core.expr.Analizado.Ok)?.valor?.firma ?: continue
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().testTag("pg_guardado_$k")) {
                        Text(firma, style = EstiloNumerico, modifier = Modifier.weight(1f))
                        TextButton(onClick = { acciones.abrir(f) }, modifier = Modifier.heightIn(min = 48.dp).testTag("pg_abrir_$k")) { Text(stringResource(R.string.pg_abrir), maxLines = 1) }
                        TextButton(onClick = { acciones.eliminar(f) }, modifier = Modifier.heightIn(min = 48.dp).testTag("pg_eliminar_$k")) { Text(stringResource(R.string.pg_eliminar), maxLines = 1) }
                    }
                }
            }
            TituloParte(ParteFormulario.METODO)
            EnlaceFicha(MetodoId.PROGRAMA)
            CampoTexto(
                etiqueta = stringResource(R.string.pg_fuente), valor = e.fuente, etiquetaTest = "pg_fuente", modifier = Modifier.fillMaxWidth(), lineas = 12, monoespaciada = true,
                mensajeError = error?.takeIf { it.campo == CampoProgramas.FUENTE }?.let { textoDelError(it) }, etiquetaError = "pg_error_entrada",
                ayuda = stringResource(R.string.pg_fuente_ayuda), alCambiar = { acciones.cambiar(e.copy(fuente = it)) },
            )
            // propuestas de A (A-031): el código en monoespaciada (las sangrías se ven) y, debajo, Guardar y Nuevo en una fila a lo ancho de 48 dp
            RejillaAcciones(2, Modifier.testTag("pg_acciones_fuente")) { k, mod ->
                if (k == 0) OutlinedButton(onClick = acciones.guardar, modifier = mod.testTag("pg_guardar")) { Text(stringResource(R.string.pg_guardar), textAlign = TextAlign.Center) }
                else OutlinedButton(onClick = acciones.nuevo, modifier = mod.testTag("pg_nuevo")) { Text(stringResource(R.string.pg_nuevo), textAlign = TextAlign.Center) }
            }
            estado.guardado?.let { Text(stringResource(R.string.pg_guardado_ok, it), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.testTag("pg_guardado_ok")) }
            CampoTexto(
                etiqueta = stringResource(R.string.pg_argumentos), valor = e.argumentos, etiquetaTest = "pg_argumentos", modifier = Modifier.fillMaxWidth(),
                mensajeError = error?.takeIf { it.campo == CampoProgramas.ARGUMENTOS }?.let { textoDelError(it) }, etiquetaError = "pg_error_entrada",
                alCambiar = { acciones.cambiar(e.copy(argumentos = it)) },
            )
            FilterChip(selected = e.pasoAPaso, onClick = { acciones.cambiar(e.copy(pasoAPaso = !e.pasoAPaso)) }, label = { Text(stringResource(R.string.pg_paso_a_paso), fontSize = 12.sp) }, modifier = Modifier.heightIn(min = 48.dp).testTag("pg_paso_a_paso"))
        },
        resultado = {
            (estado.salida as? SalidaProgramas.Terminada)?.let { Resultados(it, guardar) }

        },
    )
}

@Composable
private fun textoDelError(e: SalidaProgramas.ErrorEntrada): String {
    val motivo = when (val m = e.motivo) {
        Motivo.Falta -> stringResource(R.string.rz_falta)
        Motivo.NoEsNumero -> stringResource(R.string.rz_no_numero)
        Motivo.NoEsEntero -> stringResource(R.string.rz_no_entero)
        is Motivo.Texto -> m.mensaje
    }
    return stringResource(R.string.rz_error_campo, stringResource(e.campo.nombre), motivo)
}

@Composable
private fun Resultados(s: SalidaProgramas.Terminada, guardar: AccionGuardar?) {
    val ej = (s.resultado as? Resultado.Exito)?.valor as? EjecucionPrograma
    ResultadoModulo(s.resultado, s.duracionMs, sufijo = "_pg", guardar = guardar, informe = DatosInforme(R.string.mod_programas, s.entrada?.paraInforme(textosRecursos()).orEmpty(), emptyList()), explicacion = {
            if (ej != null) {
                SeccionResultado(stringResource(R.string.pg_seccion_resultado)) {
                    Text(stringResource(R.string.pg_devuelve, ej.valor.comoTextoResumido()), style = MaterialTheme.typography.titleMedium, modifier = Modifier.testTag("pg_valor"))
                    Text(stringResource(R.string.pg_pasos, ej.pasos), style = MaterialTheme.typography.bodySmall)
                }
                if (ej.traza.isNotEmpty()) SeccionResultado(stringResource(R.string.pg_seccion_traza)) {
                    Column(Modifier.horizontalScroll(rememberScrollState()).testTag("pg_traza")) {
                        Text(stringResource(R.string.pg_traza_cabecera), style = EstiloNumerico.copy(fontSize = 12.sp))
                        for (p in ej.traza.take(300)) {
                            val vars = p.variables.entries.joinToString("  ") { (k, v) -> "$k = ${v.comoTextoResumido(8)}" }
                            Text(stringResource(R.string.pg_traza_fila, p.linea, p.texto, vars), style = EstiloNumerico.copy(fontSize = 12.sp), maxLines = 1)
                        }
                        if (ej.traza.size > 300) Text(stringResource(R.string.pg_traza_mas, ej.traza.size - 300), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        })
}
