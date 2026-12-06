package es.rafael.calcnumerica.nativa.ui.simplificacion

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
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.symbolic.Formato
import es.rafael.calcnumerica.core.symbolic.Simbolico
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
import es.rafael.calcnumerica.nativa.ui.componentes.SeccionResultado
import es.rafael.calcnumerica.nativa.ui.componentes.TituloParte
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
import es.rafael.calcnumerica.nativa.ui.theme.EstiloNumerico
import es.rafael.calcnumerica.nativa.ui.viewModelConSesion

/** Módulo «Simplificación» (fase 22B). */
@Composable
fun SimplificacionScreen(onVolver: () -> Unit, viewModel: SimplificacionViewModel = viewModelConSesion { SimplificacionViewModel(it) }) {
    val estado by viewModel.estado.collectAsState()
    RecordarFormulario(estado.entrada, Formularios.SIMPLIFICACION, viewModel, viewModel::cambiar)
    SimplificacionContenido(
        estado, viewModel::cambiar, viewModel::calcular, viewModel::cancelar, viewModel::ejemploActual,
        AccionGuardar(viewModel::nombreSugerido, viewModel::guardarComoVariable), viewModel::guardarComoFuncion, onVolver,
        onEjemploDe = { viewModel.ejemplo(it) },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SimplificacionContenido(
    estado: EstadoSimplificacion,
    onEntrada: (EntradaSimplificacion) -> Unit,
    onCalcular: () -> Unit,
    onCancelar: () -> Unit,
    onEjemplo: () -> Unit,
    guardar: AccionGuardar?,
    onGuardarFuncion: ((String, (ErrorNumerico?) -> Unit) -> Unit)?,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier,
    /** Fase 29D: los ejemplos con nombre. */
    onEjemploDe: (EjemploSimplificacionNombrado) -> Unit = {},
) {
    val e = estado.entrada
    val error = estado.salida as? SalidaSimplificacion.ErrorEntrada
    @Composable
    fun campo(c: CampoSimplificacion, etiqueta: Int, valor: String, ayuda: Int, lineas: Int = 1, alCambiar: (String) -> Unit) {
        CampoTexto(
            etiqueta = stringResource(etiqueta), valor = valor, etiquetaTest = "sp_${c.name.lowercase()}", lineas = lineas,
            mensajeError = error?.takeIf { it.campo == c }?.let { textoDelError(it) }, etiquetaError = "sp_error_entrada", ayuda = stringResource(ayuda),
            alCambiar = alCambiar,
        )
    }
    PantallaModulo(
        titulo = stringResource(R.string.mod_simplificacion), etiquetaPantalla = "pantalla_simplificacion", prefijo = "sp", textoCalcular = stringResource(R.string.sp_simplificar),
        onVolver = onVolver, onCalcular = onCalcular, calculando = estado.enCurso, onCancelar = onCancelar,
        resumen = resumenDe(e.expresion), claveResultado = (estado.salida as? SalidaSimplificacion.Terminada)?.takeIf { it.resultado is Resultado.Exito },
        modifier = modifier, abrirFormulario = error != null,
        ejemplos = listOf(EjemploUi(stringResource(R.string.pm_ej_actual), "sp_ejemplo", stringResource(R.string.pm_ej_actual_qm)) { onEjemplo() }) + EjemploSimplificacionNombrado.entries.map { ej -> EjemploUi(stringResource(ej.nombre), "sp_ej_${ej.name.lowercase()}", stringResource(ej.queMuestra)) { onEjemploDe(ej) } },
        formulario = {
            Text(stringResource(R.string.sp_ayuda), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("sp_ayuda"))
            TituloParte(ParteFormulario.PROBLEMA)
            campo(CampoSimplificacion.EXPRESION, R.string.sp_expresion, e.expresion, R.string.sp_expresion_ayuda, lineas = 2) { onEntrada(e.copy(expresion = it)) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) { campo(CampoSimplificacion.POSITIVAS, R.string.sp_positivas, e.positivas, R.string.sp_positivas_ayuda) { onEntrada(e.copy(positivas = it)) } }
                Column(Modifier.weight(1f)) { campo(CampoSimplificacion.NO_NULAS, R.string.sp_no_nulas, e.noNulas, R.string.sp_no_nulas_ayuda) { onEntrada(e.copy(noNulas = it)) } }
            }
            TituloParte(ParteFormulario.METODO)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("sp_formatos")) {
                for (f in Formato.entries) {
                    FilterChip(
                        e.formato == f, { onEntrada(e.copy(formato = f)) },
                        label = { Text(stringResource(if (f == Formato.DESARROLLADO) R.string.sp_desarrollado else R.string.sp_factorizado), maxLines = 1) },
                        modifier = Modifier.testTag("sp_formato_${f.name.lowercase()}"),
                    )
                }
            }
            EnlaceFicha(MetodoId.SIMB_SIMPLIFICAR)
        },
        resultado = {
            (estado.salida as? SalidaSimplificacion.Terminada)?.let { Resultados(it, guardar, onGuardarFuncion) }

        },
    )
}

@Composable
private fun textoDelError(e: SalidaSimplificacion.ErrorEntrada): String {
    val motivo = when (val m = e.motivo) {
        Motivo.Falta -> stringResource(R.string.rz_falta)
        Motivo.NoEsNumero -> stringResource(R.string.rz_no_numero)
        Motivo.NoEsEntero -> stringResource(R.string.rz_no_entero)
        is Motivo.Texto -> m.mensaje
    }
    return stringResource(R.string.rz_error_campo, stringResource(e.campo.nombre), motivo)
}

@Composable
private fun Resultados(s: SalidaSimplificacion.Terminada, guardar: AccionGuardar?, onGuardarFuncion: ((String, (ErrorNumerico?) -> Unit) -> Unit)?) {
    val r = (s.resultado as? Resultado.Exito)?.valor
    if (r != null) {
        SeccionResultado(stringResource(R.string.sp_resultado)) {
            Text(stringResource(R.string.sp_antes), style = MaterialTheme.typography.labelMedium)
            SelectionContainer { Text(Simbolico.aTexto(r.original), style = EstiloNumerico, modifier = Modifier.testTag("sp_antes")) }
            Text(stringResource(R.string.sp_despues), style = MaterialTheme.typography.labelMedium)
            SelectionContainer { Text(r.texto, style = EstiloNumerico.copy(fontSize = MaterialTheme.typography.titleMedium.fontSize), modifier = Modifier.testTag("sp_despues")) }
            Text(
                if (r.condiciones.isEmpty()) stringResource(R.string.sp_sin_condiciones) else stringResource(R.string.sp_condiciones, r.condiciones.joinToString("; ")),
                style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("sp_condiciones"),
            )
            Text(stringResource(R.string.sp_operaciones, r.operacionesAntes, r.operacionesDespues), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("sp_operaciones"))
            Text(
                stringResource(if (r.comprobacion.exacta) R.string.sp_comprobacion_exacta else R.string.sp_comprobacion, r.comprobacion.puntos),
                style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("sp_comprobacion"),
            )
        }
        if (r.pasos.isNotEmpty()) {
            var abiertos by remember { mutableStateOf(false) }
            TextButton(onClick = { abiertos = !abiertos }, modifier = Modifier.testTag("sp_ver_pasos")) { Text(stringResource(if (abiertos) R.string.sp_ocultar_pasos else R.string.sp_ver_pasos, r.pasos.size)) }
            if (abiertos) Column(Modifier.testTag("sp_pasos"), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                for ((k, p) in r.pasos.withIndex()) {
                    Text(stringResource(R.string.sp_paso, k + 1, p.regla), style = MaterialTheme.typography.labelMedium)
                    Text(stringResource(R.string.sp_transformacion, Simbolico.aTexto(p.antes), Simbolico.aTexto(p.despues)), style = EstiloNumerico)
                    p.condicion?.let { Text(stringResource(R.string.sp_si, it), style = MaterialTheme.typography.bodySmall) }
                }
            }
        }
        if (onGuardarFuncion != null) {
            var abierto by remember { mutableStateOf(false) }
            OutlinedButton(onClick = { abierto = true }, modifier = Modifier.fillMaxWidth().testTag("sp_guardar_funcion")) { Text(stringResource(R.string.sp_guardar_funcion)) }
            if (abierto) DialogoGuardarVariable("f", { nombre, fin -> onGuardarFuncion(nombre, fin) }, { abierto = false })
        }
    }
    val e = s.entrada
    ResultadoModulo(
        s.resultado, s.duracionMs, sufijo = "_sp", guardar = guardar,
        informe = DatosInforme(R.string.mod_simplificacion, listOf(R.string.sp_campo_expresion to e.expresion, R.string.sp_campo_positivas to e.positivas, R.string.sp_campo_no_nulas to e.noNulas), emptyList()))
}
