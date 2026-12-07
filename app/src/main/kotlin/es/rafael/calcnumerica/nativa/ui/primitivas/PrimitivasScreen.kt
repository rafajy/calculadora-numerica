package es.rafael.calcnumerica.nativa.ui.primitivas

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
import androidx.compose.material3.TextButton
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
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.plot.Graficos2D
import es.rafael.calcnumerica.core.symbolic.PrimitivaSimbolica
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.informes.DatosInforme
import es.rafael.calcnumerica.nativa.ui.Formularios
import es.rafael.calcnumerica.nativa.ui.RecordarFormulario
import es.rafael.calcnumerica.nativa.ui.componentes.AccionGuardar
import es.rafael.calcnumerica.nativa.ui.componentes.CabeceraModulo
import es.rafael.calcnumerica.nativa.ui.componentes.CampoTexto
import es.rafael.calcnumerica.nativa.ui.componentes.DialogoGuardarVariable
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
import es.rafael.calcnumerica.core.common.MetodoId

/** Módulo «Primitivas» (fase 27B, nivel Avanzado). */
@Composable
fun PrimitivasScreen(onVolver: () -> Unit, viewModel: PrimitivasViewModel = viewModelConSesion { PrimitivasViewModel(it) }) {
    val estado by viewModel.estado.collectAsState()
    RecordarFormulario(estado.entrada, Formularios.PRIMITIVAS, viewModel, viewModel::cambiar)
    PrimitivasContenido(estado, viewModel::cambiar, viewModel::calcular, viewModel::ejemplo, AccionGuardar(viewModel::nombreSugerido, viewModel::guardarComoVariable), viewModel::guardarComoFuncion, onVolver)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PrimitivasContenido(
    estado: EstadoPrimitiva,
    onEntrada: (EntradaPrimitiva) -> Unit,
    onCalcular: () -> Unit,
    onEjemplo: (EjemploPrimitiva) -> Unit,
    guardar: AccionGuardar?,
    onGuardarFuncion: ((String, (ErrorNumerico?) -> Unit) -> Unit)?,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier,
    /** Fase 29C: el cálculo es inmediato; el armazón pide cómo cancelarlo. */
    onCancelar: () -> Unit = {},
) {
    val e = estado.entrada
    val error = estado.salida as? SalidaPrimitiva.ErrorEntrada
    @Composable
    fun campo(culpable: CampoPrimitiva, valor: String, tag: String, mod: Modifier = Modifier, ayuda: Int? = null, alCambiar: (String) -> Unit) {
        CampoTexto(
            etiqueta = stringResource(culpable.nombre), valor = valor, etiquetaTest = tag, modifier = mod,
            mensajeError = error?.takeIf { it.campo == culpable }?.let { textoDelError(it) }, etiquetaError = "pr_error_entrada",
            ayuda = ayuda?.let { stringResource(it) }, alCambiar = alCambiar,
        )
    }
    PantallaModulo(
        titulo = stringResource(R.string.mod_primitivas), etiquetaPantalla = "pantalla_primitivas", prefijo = "pr", textoCalcular = stringResource(R.string.pri_calcular),
        onVolver = onVolver, onCalcular = onCalcular, calculando = estado.enCurso, onCancelar = onCancelar,
        resumen = resumenDe(e.funcion, e.variable, if (e.a.isNotBlank() || e.b.isNotBlank()) "[${e.a}, ${e.b}]" else null), claveResultado = (estado.salida as? SalidaPrimitiva.Terminada)?.takeIf { it.resultado is Resultado.Exito },
        modifier = modifier, abrirFormulario = error != null, usaAngulos = true,
        ejemplos = EjemploPrimitiva.entries.map { ej -> EjemploUi(stringResource(ej.nombre), "pr_ej_${ej.name.lowercase()}", stringResource(ej.queMuestra)) { onEjemplo(ej) } },
        formulario = {
            Text(stringResource(R.string.pri_ayuda), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("pr_ayuda"))
            TituloParte(ParteFormulario.PROBLEMA)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                campo(CampoPrimitiva.FUNCION, e.funcion, "pr_funcion", Modifier.weight(3f)) { onEntrada(e.copy(funcion = it)) }
                campo(CampoPrimitiva.VARIABLE, e.variable, "pr_variable", Modifier.weight(1f)) { onEntrada(e.copy(variable = it)) }
            }
            FilterChip(selected = e.positiva, onClick = { onEntrada(e.copy(positiva = !e.positiva)) }, label = { Text(stringResource(R.string.pri_positiva, e.variable.ifBlank { "x" }), fontSize = 12.sp) }, modifier = Modifier.testTag("pr_positiva"))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                campo(CampoPrimitiva.A, e.a, "pr_a", Modifier.weight(1f), R.string.pri_limites_ayuda) { onEntrada(e.copy(a = it)) }
                campo(CampoPrimitiva.B, e.b, "pr_b", Modifier.weight(1f)) { onEntrada(e.copy(b = it)) }
            }
            TituloParte(ParteFormulario.METODO)
            EnlaceFicha(MetodoId.SIMB_PRIMITIVA)
        },
        resultado = {
            (estado.salida as? SalidaPrimitiva.Terminada)?.let { Resultados(it, guardar, onGuardarFuncion) }

        },
    )
}

@Composable
private fun textoDelError(e: SalidaPrimitiva.ErrorEntrada): String {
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
private fun Resultados(s: SalidaPrimitiva.Terminada, guardar: AccionGuardar?, onGuardarFuncion: ((String, (ErrorNumerico?) -> Unit) -> Unit)?) {
    val p = (s.resultado as? Resultado.Exito)?.valor as? PrimitivaSimbolica
    var dialogo by remember { mutableStateOf(false) }
    if (p != null) {
        SeccionResultado(stringResource(R.string.pri_seccion_primitiva)) {
            Text(stringResource(R.string.pri_enunciado, s.entrada?.funcion.orEmpty(), p.variable), style = MaterialTheme.typography.bodyMedium)
            Text(p.texto + " + C", style = MaterialTheme.typography.titleMedium, modifier = Modifier.testTag("pr_primitiva"))
            p.valor?.let { Text(stringResource(R.string.pri_definida, s.entrada?.a.orEmpty(), s.entrada?.b.orEmpty(), "%.15g".formatearRaiz(it).replace('.', ',')), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("pr_definida")) }
            if (onGuardarFuncion != null) TextButton(onClick = { dialogo = true }, modifier = Modifier.testTag("pr_guardar_funcion")) { Text(stringResource(R.string.pri_guardar_funcion)) }
        }
        if (p.pasos.isNotEmpty()) SeccionResultado(stringResource(R.string.pri_seccion_pasos), abiertaAlEmpezar = false) {
            Column(Modifier.testTag("pr_pasos")) { for (paso in p.pasos.distinct().take(30)) Text(stringResource(R.string.pri_paso, paso), style = MaterialTheme.typography.bodySmall) }
        }
    }
    // corrección tras la 30E: la gráfica en el carrusel común del resultado, como en los demás módulos
    val graficas = listOfNotNull(s.grafica?.takeIf { p != null }?.let { g ->
        GraficaResultado(stringResource(R.string.pri_grafica), "pr_grafica") { alto ->
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.pri_leyenda_f), color = Color(Graficos2D.color(0)), fontSize = 13.sp)
                Text(stringResource(R.string.pri_leyenda_primitiva), color = Color(Graficos2D.color(2)), fontSize = 13.sp)
            }
            LinePlot(g, stringResource(R.string.rz_grafica_descripcion, stringResource(R.string.pri_grafica)), Modifier.testTag("pr_grafica"), alto = alto)
        }
    })
    ResultadoModulo(s.resultado, s.duracionMs, sufijo = "_pr", guardar = guardar, graficas = graficas, informe = DatosInforme(R.string.mod_primitivas, s.entrada?.paraInforme(textosRecursos()).orEmpty(), listOfNotNull(s.grafica?.let { R.string.pri_grafica to it })), hayDetalles = true) {
        if (dialogo && onGuardarFuncion != null) DialogoGuardarVariable(sugerencia = "F", onGuardar = onGuardarFuncion, onCerrar = { dialogo = false })
    }
}
