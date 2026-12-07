package es.rafael.calcnumerica.nativa.ui.espectral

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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import es.rafael.calcnumerica.core.bvp.AutovaloresSturmLiouville
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.plot.Graficos2D
import es.rafael.calcnumerica.core.plot.GraficosEspectrales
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

/** Módulo «Sturm–Liouville» (fase 23B, nivel Avanzado). */
@Composable
fun SturmLiouvilleScreen(onVolver: () -> Unit, viewModel: SturmLiouvilleViewModel = viewModelConSesion { SturmLiouvilleViewModel(it) }) {
    val estado by viewModel.estado.collectAsState()
    RecordarFormulario(estado.entrada, Formularios.STURM_LIOUVILLE, viewModel, viewModel::cambiar)
    SturmLiouvilleContenido(estado, viewModel::cambiar, viewModel::calcular, viewModel::cancelar, viewModel::ejemplo, AccionGuardar(viewModel::nombreSugerido, viewModel::guardarComoVariable), onVolver)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SturmLiouvilleContenido(
    estado: EstadoSturmLiouville,
    onEntrada: (EntradaSturmLiouville) -> Unit,
    onCalcular: () -> Unit,
    onCancelar: () -> Unit,
    onEjemplo: (EjemploSturmLiouville) -> Unit,
    guardar: AccionGuardar?,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val e = estado.entrada
    val error = estado.salida as? SalidaSturmLiouville.ErrorEntrada
    @Composable
    fun campo(etiqueta: Int, valor: String, tag: String, culpable: CampoSturmLiouville, mod: Modifier = Modifier, ayuda: Int? = null, alCambiar: (String) -> Unit) {
        CampoTexto(
            etiqueta = stringResource(etiqueta), valor = valor, etiquetaTest = tag, modifier = mod,
            mensajeError = error?.takeIf { it.campo == culpable }?.let { textoDelError(it) }, etiquetaError = "sl_error_entrada",
            ayuda = ayuda?.let { stringResource(it) }, alCambiar = alCambiar,
        )
    }
    PantallaModulo(
        titulo = stringResource(R.string.mod_sturm_liouville), etiquetaPantalla = "pantalla_sturm_liouville", prefijo = "sl", textoCalcular = stringResource(R.string.sl_calcular),
        onVolver = onVolver, onCalcular = onCalcular, calculando = estado.enCurso, onCancelar = onCancelar,
        resumen = resumenDe(e.p, e.q, e.w, "[${e.a}, ${e.b}]"), claveResultado = (estado.salida as? SalidaSturmLiouville.Terminada)?.takeIf { it.resultado is Resultado.Exito },
        modifier = modifier, abrirFormulario = error != null,
        ejemplos = EjemploSturmLiouville.entries.map { ej -> EjemploUi(stringResource(ej.nombre), "sl_ej_${ej.name.lowercase()}", stringResource(ej.queMuestra)) { onEjemplo(ej) } },
        formulario = {
            Text(stringResource(R.string.sl_ayuda), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("sl_ayuda"))
            TituloParte(ParteFormulario.PROBLEMA)
            Text(stringResource(R.string.sl_forma), style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                campo(R.string.sl_p, e.p, "sl_p", CampoSturmLiouville.P, Modifier.weight(1f)) { onEntrada(e.copy(p = it)) }
                campo(R.string.sl_q, e.q, "sl_q", CampoSturmLiouville.Q, Modifier.weight(1f)) { onEntrada(e.copy(q = it)) }
                campo(R.string.sl_w, e.w, "sl_w", CampoSturmLiouville.W, Modifier.weight(1f)) { onEntrada(e.copy(w = it)) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                campo(R.string.ct_a, e.a, "sl_a", CampoSturmLiouville.A, Modifier.weight(1f)) { onEntrada(e.copy(a = it)) }
                campo(R.string.ct_b, e.b, "sl_b", CampoSturmLiouville.B, Modifier.weight(1f)) { onEntrada(e.copy(b = it)) }
            }
            SelectorCondicionHomogenea(stringResource(R.string.ct_en_a), "sl_izq", e.izquierda, error?.takeIf { it.campo == CampoSturmLiouville.IZQUIERDA }?.let { textoDelError(it) }) { onEntrada(e.copy(izquierda = it)) }
            SelectorCondicionHomogenea(stringResource(R.string.ct_en_b), "sl_der", e.derecha, error?.takeIf { it.campo == CampoSturmLiouville.DERECHA }?.let { textoDelError(it) }) { onEntrada(e.copy(derecha = it)) }
            TituloParte(ParteFormulario.METODO)
            Text(stringResource(R.string.sl_metodo_ayuda), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("sl_metodo_ayuda"))
            EnlaceFicha(MetodoId.SL_DIFERENCIAS)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                campo(R.string.sl_n, e.n, "sl_n", CampoSturmLiouville.N, Modifier.weight(1f), ayuda = R.string.sl_n_ayuda) { onEntrada(e.copy(n = it)) }
                campo(R.string.sl_k, e.k, "sl_k", CampoSturmLiouville.K, Modifier.weight(1f)) { onEntrada(e.copy(k = it)) }
            }
        },
        resultado = {
            (estado.salida as? SalidaSturmLiouville.Terminada)?.let { Resultados(it, guardar) }

        },
    )
}

@Composable
private fun textoDelError(e: SalidaSturmLiouville.ErrorEntrada): String {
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
private fun Resultados(s: SalidaSturmLiouville.Terminada, guardar: AccionGuardar?) {
    val escena = s.presentacion?.escena
    val informe = DatosInforme(R.string.mod_sturm_liouville, s.entrada?.paraInforme(textosRecursos()).orEmpty(), listOfNotNull(escena?.let { R.string.sl_grafica to it }))
    val r = (s.resultado as? Resultado.Exito)?.valor as? AutovaloresSturmLiouville
    val graficasAntes = buildList {                    if (r != null) {
                        escena?.let {
                            add(GraficaResultado(stringResource(R.string.sl_grafica), "sl_grafica") { alto ->
                 Column {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.testTag("sl_leyenda")) {
                                    for (i in 0 until minOf(r.valores.tamano, GraficosEspectrales.MAX_CURVAS)) Text(stringResource(R.string.sl_leyenda_y, i + 1), color = Color(Graficos2D.color(i)), fontSize = 13.sp)
                                }
                                LinePlot(it, stringResource(R.string.rz_grafica_descripcion, stringResource(R.string.sl_grafica)), Modifier.testTag("sl_grafica"), alto = alto)
                            }
                })
        }
        }
    }
    ResultadoModulo(s.resultado, s.duracionMs, sufijo = "_sl", guardar = guardar, informe = informe, graficas = graficasAntes, hayDetalles = true) {
        if (r != null) {
            SeccionResultado(stringResource(R.string.sl_autovalores)) {
                TablaAutovalores(
                    List(r.valores.tamano) { i -> FilaAutovalor(i + 1, r.valores[i], r.errores[i], r.extrapolados[i], r.ordenes[i], r.nodos[i]) },
                    stringResource(R.string.sl_simbolo),
                )
                Text(stringResource(R.string.sl_ortogonalidad, "%.1e".formatearRaiz(r.ortogonalidad).replace('.', ',')), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("sl_ortogonalidad"))
                Text(stringResource(R.string.sl_tabla_ayuda), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
