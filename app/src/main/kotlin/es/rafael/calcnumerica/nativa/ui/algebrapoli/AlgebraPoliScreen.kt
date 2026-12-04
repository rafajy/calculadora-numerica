package es.rafael.calcnumerica.nativa.ui.algebrapoli

import es.rafael.calcnumerica.nativa.ui.componentes.resumenDe
import es.rafael.calcnumerica.nativa.ui.componentes.siUsa
import es.rafael.calcnumerica.nativa.ui.componentes.GraficaResultado
import es.rafael.calcnumerica.nativa.ui.componentes.ResultadoModulo
import es.rafael.calcnumerica.core.common.Resultado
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

/** Módulo «Álgebra de polinomios» (fase 27A, nivel Intermedio). */
@Composable
fun AlgebraPoliScreen(onVolver: () -> Unit, viewModel: AlgebraPoliViewModel = viewModelConSesion { AlgebraPoliViewModel(it) }) {
    val estado by viewModel.estado.collectAsState()
    RecordarFormulario(estado.entrada, Formularios.ALGEBRA_POLI, viewModel, viewModel::cambiar)
    androidx.compose.runtime.LaunchedEffect(Unit) { viewModel.recibirMetodo() } // fase 29B: el método elegido en la búsqueda
    AlgebraPoliContenido(estado, viewModel::cambiar, viewModel::calcular, viewModel::ejemplo, AccionGuardar(viewModel::nombreSugerido, viewModel::guardarComoVariable), onVolver)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AlgebraPoliContenido(
    estado: EstadoAlgebraPoli,
    onEntrada: (EntradaAlgebraPoli) -> Unit,
    onCalcular: () -> Unit,
    onEjemplo: (EjemploAlgebraPoli) -> Unit,
    guardar: AccionGuardar?,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier,
    /** Fase 29C: el armazón lo pide; este cálculo no se cancela. */
    onCancelar: () -> Unit = {},
) {
    val e = estado.entrada
    val op = e.operacion
    val error = estado.salida as? SalidaAlgebraPoli.ErrorEntrada
    @Composable
    fun campo(culpable: CampoAlgebraPoli, valor: String, tag: String, mod: Modifier = Modifier, ayuda: Int? = null, alCambiar: (String) -> Unit) {
        CampoTexto(
            etiqueta = stringResource(culpable.nombre), valor = valor, etiquetaTest = tag, modifier = mod,
            mensajeError = error?.takeIf { it.campo == culpable }?.let { textoDelError(it) }, etiquetaError = "ap_error_entrada",
            ayuda = ayuda?.let { stringResource(it) }, alCambiar = alCambiar,
        )
    }
    PantallaModulo(
        titulo = stringResource(R.string.mod_algebra_poli), etiquetaPantalla = "pantalla_algebra_poli", prefijo = "ap", textoCalcular = stringResource(R.string.ap_calcular),
        onVolver = onVolver, onCalcular = onCalcular, calculando = estado.enCurso, onCancelar = onCancelar,
        resumen = resumenDe(e.expresion, e.segunda.siUsa(op == OperacionAlgebraPoli.MCD), e.variable), claveResultado = (estado.salida as? SalidaAlgebraPoli.Terminada)?.takeIf { it.resultado is Resultado.Exito },
        modifier = modifier, abrirFormulario = error != null, usaAngulos = false,
        ejemplos = EjemploAlgebraPoli.entries.map { ej -> EjemploUi(stringResource(ej.nombre), "ap_ej_${ej.name.lowercase()}", stringResource(ej.queMuestra)) { onEjemplo(ej) } },
        formulario = {
            Text(stringResource(R.string.ap_ayuda), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("ap_ayuda"))
            TituloParte(ParteFormulario.METODO)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("ap_operaciones")) {
                for (o in OperacionAlgebraPoli.entries) FilterChip(
                    selected = op == o, onClick = { onEntrada(e.copy(operacion = o)) }, label = { Text(stringResource(o.nombre), fontSize = 12.sp, maxLines = 1) },
                    modifier = Modifier.testTag("ap_op_${o.name.lowercase()}"),
                )
            }
            EnlaceFicha(op.metodo)
            TituloParte(ParteFormulario.PROBLEMA)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                campo(CampoAlgebraPoli.EXPRESION, e.expresion, "ap_expresion", Modifier.weight(3f), if (op == OperacionAlgebraPoli.FRACCIONES) R.string.ap_expresion_ayuda_fraccion else R.string.ap_expresion_ayuda) { onEntrada(e.copy(expresion = it)) }
                campo(CampoAlgebraPoli.VARIABLE, e.variable, "ap_variable", Modifier.weight(1f)) { onEntrada(e.copy(variable = it)) }
            }
            if (op == OperacionAlgebraPoli.MCD) campo(CampoAlgebraPoli.SEGUNDA, e.segunda, "ap_segunda") { onEntrada(e.copy(segunda = it)) }
        },
        resultado = {
            (estado.salida as? SalidaAlgebraPoli.Terminada)?.let { Resultados(it, guardar) }

        },
    )
}

@Composable
private fun textoDelError(e: SalidaAlgebraPoli.ErrorEntrada): String {
    val motivo = when (val m = e.motivo) {
        Motivo.Falta -> stringResource(R.string.rz_falta)
        Motivo.NoEsNumero -> stringResource(R.string.rz_no_numero)
        Motivo.NoEsEntero -> stringResource(R.string.rz_no_entero)
        is Motivo.Texto -> m.mensaje
    }
    return stringResource(R.string.rz_error_campo, stringResource(e.campo.nombre), motivo)
}

@Composable
private fun Resultados(s: SalidaAlgebraPoli.Terminada, guardar: AccionGuardar?) {
    val op = s.entrada?.operacion
    val etiquetas = when (op) {
        OperacionAlgebraPoli.FACTORIZAR -> listOf(R.string.ap_expandido, R.string.ap_factorizado)
        OperacionAlgebraPoli.FRACCIONES -> listOf(R.string.ap_fraccion_reducida, R.string.ap_fracciones)
        OperacionAlgebraPoli.MCD -> listOf(R.string.ap_mcd, R.string.ap_mcm, R.string.ap_bezout)
        else -> emptyList()
    }
    if (s.texto.isNotEmpty()) SeccionResultado(stringResource(R.string.ap_seccion_resultado)) {
        Column(Modifier.testTag("ap_textos"), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (op == OperacionAlgebraPoli.RAICES) Text(stringResource(R.string.ap_raices), style = MaterialTheme.typography.titleSmall)
            for ((i, t) in s.texto.withIndex()) {
                etiquetas.getOrNull(i)?.let { Text(stringResource(it), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                Text(t, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.testTag("ap_texto_$i"))
            }
        }
    }
    ResultadoModulo(s.resultado, s.duracionMs, sufijo = "_ap", guardar = guardar, informe = DatosInforme(R.string.mod_algebra_poli, s.entrada?.paraInforme(textosRecursos()).orEmpty(), emptyList()))
}
