package es.rafael.calcnumerica.nativa.ui.combinatoria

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
import es.rafael.calcnumerica.core.opt.Asignacion
import es.rafael.calcnumerica.core.opt.PlanTransporte
import es.rafael.calcnumerica.core.opt.SolucionCuadratica
import es.rafael.calcnumerica.core.plot.Camara
import es.rafael.calcnumerica.core.plot.Superficie3D
import es.rafael.calcnumerica.nativa.ui.graficos.TemaGrafico
import es.rafael.calcnumerica.nativa.ui.graficos3d.RenderizadorTresD
import es.rafael.calcnumerica.core.interp.FormulaLegible
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlin.math.PI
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

/** Módulo «Asignación y transporte» (fase 27F, nivel Avanzado). */
@Composable
fun CombinatoriaScreen(onVolver: () -> Unit, viewModel: CombinatoriaViewModel = viewModelConSesion { CombinatoriaViewModel(it) }) {
    val estado by viewModel.estado.collectAsState()
    RecordarFormulario(estado.entrada, Formularios.COMBINATORIA, viewModel, viewModel::cambiar)
    CombinatoriaContenido(estado, viewModel::cambiar, viewModel::calcular, viewModel::ejemplo, AccionGuardar(viewModel::nombreSugerido, viewModel::guardarComoVariable), onVolver)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CombinatoriaContenido(
    estado: EstadoCombinatoria,
    onEntrada: (EntradaCombinatoria) -> Unit,
    onCalcular: () -> Unit,
    onEjemplo: (EjemploCombinatoria) -> Unit,
    guardar: AccionGuardar?,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier,
    /** Fase 29C: el armazón lo pide; este cálculo no se cancela. */
    onCancelar: () -> Unit = {},
) {
    val e = estado.entrada
    val error = estado.salida as? SalidaCombinatoria.ErrorEntrada
    @Composable
    fun campo(culpable: CampoCombinatoria, valor: String, tag: String, mod: Modifier = Modifier, ayuda: Int? = null, alCambiar: (String) -> Unit) {
        CampoTexto(
            etiqueta = stringResource(culpable.nombre), valor = valor, etiquetaTest = tag, modifier = mod,
            mensajeError = error?.takeIf { it.campo == culpable }?.let { textoDelError(it) }, etiquetaError = "cb_error_entrada",
            ayuda = ayuda?.let { stringResource(it) }, alCambiar = alCambiar,
        )
    }
    PantallaModulo(
        titulo = stringResource(R.string.mod_combinatoria), etiquetaPantalla = "pantalla_combinatoria", prefijo = "cb", textoCalcular = stringResource(R.string.cb_calcular),
        onVolver = onVolver, onCalcular = onCalcular, calculando = estado.enCurso, onCancelar = onCancelar,
        resumen = resumenDe(e.matriz.lineSequence().firstOrNull(), e.vector1, e.vector2), claveResultado = (estado.salida as? SalidaCombinatoria.Terminada)?.takeIf { it.resultado is Resultado.Exito },
        modifier = modifier, abrirFormulario = error != null, usaAngulos = true,
        ejemplos = EjemploCombinatoria.entries.map { ej -> EjemploUi(stringResource(ej.nombre), "cb_ej_${ej.name.lowercase()}", stringResource(ej.queMuestra)) { onEjemplo(ej) } },
        formulario = {
            Text(stringResource(R.string.cb_ayuda), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("cb_ayuda"))
            TituloParte(ParteFormulario.METODO)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("cb_operaciones")) {
                for (o in OperacionCombinatoria.entries) FilterChip(
                    selected = e.operacion == o, onClick = { onEntrada(e.copy(operacion = o)) }, label = { Text(stringResource(o.nombre), fontSize = 12.sp, maxLines = 1) },
                    modifier = Modifier.testTag("cb_op_${o.name.lowercase()}"),
                )
            }
            EnlaceFicha(e.operacion.metodo)
            TituloParte(ParteFormulario.PROBLEMA)
            val op = e.operacion
            CampoTexto(
                etiqueta = stringResource(when (op) { OperacionCombinatoria.QP -> R.string.cb_matriz_g; OperacionCombinatoria.NNLS -> R.string.cb_matriz_a; else -> R.string.cb_matriz }), valor = e.matriz, etiquetaTest = "cb_matriz", modifier = Modifier.fillMaxWidth(), lineas = 4,
                mensajeError = error?.takeIf { it.campo == CampoCombinatoria.MATRIZ }?.let { textoDelError(it) }, etiquetaError = "cb_error_entrada",
                ayuda = stringResource(R.string.cb_matriz_ayuda), alCambiar = { onEntrada(e.copy(matriz = it)) },
            )
            if (op == OperacionCombinatoria.HUNGARO) FilterChip(selected = e.maximizar, onClick = { onEntrada(e.copy(maximizar = !e.maximizar)) }, label = { Text(stringResource(R.string.cb_maximizar), fontSize = 12.sp) }, modifier = Modifier.testTag("cb_maximizar"))
            if (op != OperacionCombinatoria.HUNGARO) CampoTexto(
                etiqueta = stringResource(when (op) { OperacionCombinatoria.TRANSPORTE -> R.string.cb_oferta; OperacionCombinatoria.QP -> R.string.cb_c; else -> R.string.cb_b }), valor = e.vector1, etiquetaTest = "cb_vector1", modifier = Modifier.fillMaxWidth(),
                mensajeError = error?.takeIf { it.campo == CampoCombinatoria.VECTOR1 }?.let { textoDelError(it) }, etiquetaError = "cb_error_entrada", alCambiar = { onEntrada(e.copy(vector1 = it)) },
            )
            if (op == OperacionCombinatoria.TRANSPORTE) campo(CampoCombinatoria.VECTOR2, e.vector2, "cb_vector2", Modifier.fillMaxWidth()) { onEntrada(e.copy(vector2 = it)) }
            if (op == OperacionCombinatoria.QP) {
                for ((c, valor, tag) in listOf(Triple(CampoCombinatoria.IGUALDADES, e.igualdades, "cb_igualdades"), Triple(CampoCombinatoria.DESIGUALDADES, e.desigualdades, "cb_desigualdades"))) CampoTexto(
                    etiqueta = stringResource(c.nombre), valor = valor, etiquetaTest = tag, modifier = Modifier.fillMaxWidth(), lineas = 3,
                    mensajeError = error?.takeIf { it.campo == c }?.let { textoDelError(it) }, etiquetaError = "cb_error_entrada", ayuda = stringResource(R.string.cb_restricciones_ayuda),
                    alCambiar = { v -> onEntrada(if (c == CampoCombinatoria.IGUALDADES) e.copy(igualdades = v) else e.copy(desigualdades = v)) },
                )
            }
        },
        resultado = {
            (estado.salida as? SalidaCombinatoria.Terminada)?.let { Resultados(it, guardar) }

        },
    )
}

@Composable
private fun textoDelError(e: SalidaCombinatoria.ErrorEntrada): String {
    val motivo = when (val m = e.motivo) {
        Motivo.Falta -> stringResource(R.string.rz_falta)
        Motivo.NoEsNumero -> stringResource(R.string.rz_no_numero)
        Motivo.NoEsEntero -> stringResource(R.string.rz_no_entero)
        is Motivo.Texto -> m.mensaje
    }
    return stringResource(R.string.rz_error_campo, stringResource(e.campo.nombre), motivo)
}

@Composable
private fun Resultados(s: SalidaCombinatoria.Terminada, guardar: AccionGuardar?) {
    when (val valor = (s.resultado as? Resultado.Exito)?.valor) {
        is Asignacion -> SeccionResultado(stringResource(R.string.cb_seccion_asignacion)) {
            Column(Modifier.testTag("cb_asignacion")) {
                val c = valor.columnaDeFila
                for (i in c.indices) Text(if (c[i] >= 0) stringResource(R.string.cb_fila_columna, i + 1, c[i] + 1) else stringResource(R.string.cb_fila_libre, i + 1), style = MaterialTheme.typography.bodyMedium)
                Text(stringResource(if (valor.maximizar) R.string.cb_beneficio_total else R.string.cb_coste_total, numero(valor.coste)), style = MaterialTheme.typography.titleMedium)
            }
        }
        is PlanTransporte -> SeccionResultado(stringResource(R.string.cb_seccion_transporte)) {
            Column(Modifier.testTag("cb_transporte")) {
                for ((i, fila) in valor.envios.withIndex()) Text(stringResource(R.string.cb_envios_origen, i + 1, fila.joinToString("  ") { numero(it) }), style = MaterialTheme.typography.bodyMedium)
                Text(stringResource(R.string.cb_coste_total, numero(valor.coste)), style = MaterialTheme.typography.titleMedium)
                if (valor.sobrante.any { it > 0 }) Text(stringResource(R.string.cb_sobrante, valor.sobrante.joinToString("; ") { numero(it) }), style = MaterialTheme.typography.bodySmall)
            }
        }
        is SolucionCuadratica -> SeccionResultado(stringResource(R.string.cb_seccion_solucion)) {
            Column(Modifier.testTag("cb_solucion")) {
                Text(stringResource(R.string.cb_x, valor.x.joinToString("; ") { numero(it) }), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.cb_objetivo, numero(valor.objetivo)), style = MaterialTheme.typography.bodyMedium)
                if (valor.multiplicadores.isNotEmpty()) Text(stringResource(R.string.cb_multiplicadores, valor.multiplicadores.joinToString("; ") { numero(it) }), style = MaterialTheme.typography.bodySmall)
            }
        }
        else -> {}
    }
    ResultadoModulo(s.resultado, s.duracionMs, sufijo = "_cb", guardar = guardar, informe = DatosInforme(R.string.mod_combinatoria, s.entrada?.paraInforme(textosRecursos()).orEmpty(), emptyList()))
}

private fun numero(v: Double): String = FormulaLegible.corto(v).replace('.', ',')
