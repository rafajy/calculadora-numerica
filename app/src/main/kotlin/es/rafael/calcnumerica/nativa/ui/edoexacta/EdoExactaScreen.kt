package es.rafael.calcnumerica.nativa.ui.edoexacta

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.symbolic.Simbolico
import es.rafael.calcnumerica.core.symbolic.SolucionEdoExacta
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

/** Módulo «EDO exactas» (fase 27C, nivel Avanzado). */
@Composable
fun EdoExactaScreen(onVolver: () -> Unit, viewModel: EdoExactaViewModel = viewModelConSesion { EdoExactaViewModel(it) }) {
    val estado by viewModel.estado.collectAsState()
    RecordarFormulario(estado.entrada, Formularios.EDO_EXACTA, viewModel, viewModel::cambiar)
    EdoExactaContenido(estado, viewModel::cambiar, viewModel::calcular, viewModel::ejemplo, AccionGuardar(viewModel::nombreSugerido, viewModel::guardarComoVariable), viewModel::guardarComoFuncion, onVolver)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EdoExactaContenido(
    estado: EstadoEdoExacta,
    onEntrada: (EntradaEdoExacta) -> Unit,
    onCalcular: () -> Unit,
    onEjemplo: (EjemploEdoExacta) -> Unit,
    guardar: AccionGuardar?,
    onGuardarFuncion: ((String, (ErrorNumerico?) -> Unit) -> Unit)?,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier,
    /** Fase 29C: el armazón lo pide; este cálculo no se cancela. */
    onCancelar: () -> Unit = {},
) {
    val e = estado.entrada
    val error = estado.salida as? SalidaEdoExacta.ErrorEntrada
    @Composable
    fun campo(culpable: CampoEdoExacta, valor: String, tag: String, mod: Modifier = Modifier, ayuda: Int? = null, alCambiar: (String) -> Unit) {
        CampoTexto(
            etiqueta = stringResource(culpable.nombre), valor = valor, etiquetaTest = tag, modifier = mod,
            mensajeError = error?.takeIf { it.campo == culpable }?.let { textoDelError(it) }, etiquetaError = "ee_error_entrada",
            ayuda = ayuda?.let { stringResource(it) }, alCambiar = alCambiar,
        )
    }
    PantallaModulo(
        titulo = stringResource(R.string.mod_edo_exacta), etiquetaPantalla = "pantalla_edo_exacta", prefijo = "ee", textoCalcular = stringResource(R.string.ee_calcular),
        onVolver = onVolver, onCalcular = onCalcular, calculando = estado.enCurso, onCancelar = onCancelar,
        resumen = resumenDe(e.ecuacion, e.valores), claveResultado = (estado.salida as? SalidaEdoExacta.Terminada)?.takeIf { it.resultado is Resultado.Exito },
        modifier = modifier, abrirFormulario = error != null, usaAngulos = false,
        ejemplos = EjemploEdoExacta.entries.map { ej -> EjemploUi(stringResource(ej.nombre), "ee_ej_${ej.name.lowercase()}", stringResource(ej.queMuestra)) { onEjemplo(ej) } },
        formulario = {
            Text(stringResource(R.string.ee_ayuda), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("ee_ayuda"))
            TituloParte(ParteFormulario.PROBLEMA)
            campo(CampoEdoExacta.ECUACION, e.ecuacion, "ee_ecuacion", Modifier.fillMaxWidth(), R.string.ee_ecuacion_ayuda) { onEntrada(e.copy(ecuacion = it)) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                campo(CampoEdoExacta.TIEMPO, e.tiempo, "ee_tiempo", Modifier.weight(1f)) { onEntrada(e.copy(tiempo = it)) }
                campo(CampoEdoExacta.INCOGNITA, e.incognita, "ee_incognita", Modifier.weight(1f)) { onEntrada(e.copy(incognita = it)) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                campo(CampoEdoExacta.T0, e.t0, "ee_t0", Modifier.weight(1f)) { onEntrada(e.copy(t0 = it)) }
                campo(CampoEdoExacta.VALORES, e.valores, "ee_valores", Modifier.weight(2f), R.string.ee_valores_ayuda) { onEntrada(e.copy(valores = it)) }
            }
            TituloParte(ParteFormulario.METODO)
            EnlaceFicha(MetodoId.EDO_EXACTA)
        },
        resultado = {
            (estado.salida as? SalidaEdoExacta.Terminada)?.let { Resultados(it, guardar, onGuardarFuncion) }

        },
    )
}

@Composable
private fun textoDelError(e: SalidaEdoExacta.ErrorEntrada): String {
    val motivo = when (val m = e.motivo) {
        Motivo.Falta -> stringResource(R.string.rz_falta)
        Motivo.NoEsNumero -> stringResource(R.string.rz_no_numero)
        Motivo.NoEsEntero -> stringResource(R.string.rz_no_entero)
        is Motivo.Texto -> m.mensaje
    }
    return stringResource(R.string.rz_error_campo, stringResource(e.campo.nombre), motivo)
}

@Composable
private fun Resultados(s: SalidaEdoExacta.Terminada, guardar: AccionGuardar?, onGuardarFuncion: ((String, (ErrorNumerico?) -> Unit) -> Unit)?) {
    val sol = (s.resultado as? Resultado.Exito)?.valor as? SolucionEdoExacta
    var dialogo by remember { mutableStateOf(false) }
    val y = s.entrada?.incognita?.trim().orEmpty(); val t = s.entrada?.tiempo?.trim().orEmpty()
    val graficasAntes = buildList {                    if (sol != null) {
                        s.grafica?.let { g ->

                            add(GraficaResultado(stringResource(R.string.ee_grafica), "ee_grafica") { alto ->
                 Column {
                                LinePlot(g, stringResource(R.string.rz_grafica_descripcion, stringResource(R.string.ee_grafica)), Modifier.testTag("ee_grafica"), alto = alto)
                            }
                })
        }
        }
    }
    ResultadoModulo(s.resultado, s.duracionMs, sufijo = "_ee", guardar = guardar, informe = DatosInforme(R.string.mod_edo_exacta, s.entrada?.paraInforme(textosRecursos()).orEmpty(), listOfNotNull(s.grafica?.let { R.string.ee_grafica to it })), hayDetalles = true, graficas = graficasAntes) {
        if (sol != null) {
            SeccionResultado(stringResource(R.string.ee_seccion_solucion)) {
                Text(stringResource(R.string.ee_metodo_usado, sol.metodo), style = MaterialTheme.typography.bodySmall)
                Text(stringResource(R.string.ee_general, y, t, Simbolico.aTexto(sol.general)), style = MaterialTheme.typography.titleMedium, modifier = Modifier.testTag("ee_general"))
                sol.particular?.let { Text(stringResource(R.string.ee_particular, y, t, Simbolico.aTexto(it)), style = MaterialTheme.typography.titleMedium, modifier = Modifier.testTag("ee_particular")) }
                Column(Modifier.testTag("ee_base")) {
                    Text(stringResource(R.string.ee_base), style = MaterialTheme.typography.bodyMedium)
                    for (b in sol.base) Text(stringResource(R.string.pri_paso, Simbolico.aTexto(b)), style = MaterialTheme.typography.bodySmall)
                }
                if (sol.particular != null && onGuardarFuncion != null) TextButton(onClick = { dialogo = true }, modifier = Modifier.testTag("ee_guardar_funcion")) { Text(stringResource(R.string.pri_guardar_funcion)) }
            }
        }
        if (dialogo && onGuardarFuncion != null) DialogoGuardarVariable(sugerencia = y.ifBlank { "y" }, onGuardar = onGuardarFuncion, onCerrar = { dialogo = false })
    }
}
