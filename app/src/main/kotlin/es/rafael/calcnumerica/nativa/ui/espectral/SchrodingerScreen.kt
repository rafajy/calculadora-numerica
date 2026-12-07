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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.physics.EstadosSchrodinger
import es.rafael.calcnumerica.core.physics.UnidadesSchrodinger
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

/** Módulo «Schrödinger 1D» (fase 23C, nivel Avanzado). */
@Composable
fun SchrodingerScreen(onVolver: () -> Unit, viewModel: SchrodingerViewModel = viewModelConSesion { SchrodingerViewModel(it) }) {
    val estado by viewModel.estado.collectAsState()
    RecordarFormulario(estado.entrada, Formularios.SCHRODINGER, viewModel, viewModel::cambiar)
    SchrodingerContenido(estado, viewModel::cambiar, viewModel::calcular, viewModel::cancelar, viewModel::potencial, AccionGuardar(viewModel::nombreSugerido, viewModel::guardarComoVariable), onVolver)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SchrodingerContenido(
    estado: EstadoSchrodinger,
    onEntrada: (EntradaSchrodinger) -> Unit,
    onCalcular: () -> Unit,
    onCancelar: () -> Unit,
    onPotencial: (PotencialSchrodinger) -> Unit,
    guardar: AccionGuardar?,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val e = estado.entrada
    val error = estado.salida as? SalidaSchrodinger.ErrorEntrada
    val electron = e.unidades == UnidadesSchrodinger.ELECTRON_NM_EV
    @Composable
    fun campo(etiqueta: Int, valor: String, tag: String, culpable: CampoSchrodinger, mod: Modifier = Modifier, ayuda: Int? = null, alCambiar: (String) -> Unit) {
        CampoTexto(
            etiqueta = stringResource(etiqueta), valor = valor, etiquetaTest = tag, modifier = mod,
            mensajeError = error?.takeIf { it.campo == culpable }?.let { textoDelError(it) }, etiquetaError = "sch_error_entrada",
            ayuda = ayuda?.let { stringResource(it) }, alCambiar = alCambiar,
        )
    }
    PantallaModulo(
        titulo = stringResource(R.string.mod_schrodinger), etiquetaPantalla = "pantalla_schrodinger", prefijo = "sch", textoCalcular = stringResource(R.string.sch_calcular),
        onVolver = onVolver, onCalcular = onCalcular, calculando = estado.enCurso, onCancelar = onCancelar,
        resumen = resumenDe(e.v, "[${e.a}, ${e.b}]"), claveResultado = (estado.salida as? SalidaSchrodinger.Terminada)?.takeIf { it.resultado is Resultado.Exito },
        modifier = modifier, abrirFormulario = error != null,
        ejemplos = PotencialSchrodinger.entries.map { p -> EjemploUi(stringResource(p.nombre), "sch_pot_${p.name.lowercase()}") { onPotencial(p) } },
        formulario = {
            Text(stringResource(R.string.sch_ayuda), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("sch_ayuda"))
            TituloParte(ParteFormulario.PROBLEMA)
            Text(stringResource(R.string.sch_forma), style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for ((u, nombre) in listOf(UnidadesSchrodinger.ADIMENSIONALES to R.string.sch_adimensionales, UnidadesSchrodinger.ELECTRON_NM_EV to R.string.sch_electron)) {
                    FilterChip(selected = e.unidades == u, onClick = { onEntrada(e.copy(unidades = u)) }, label = { Text(stringResource(nombre), fontSize = 12.sp) }, modifier = Modifier.testTag("sch_unidades_${u.name.lowercase()}"))
                }
            }
            campo(if (electron) R.string.sch_v_ev else R.string.sch_v, e.v, "sch_v", CampoSchrodinger.V) { onEntrada(e.copy(v = it)) }
            campo(if (electron) R.string.sch_masa_electron else R.string.sch_masa, e.masa, "sch_masa", CampoSchrodinger.MASA) { onEntrada(e.copy(masa = it)) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                campo(if (electron) R.string.sch_a_nm else R.string.ct_a, e.a, "sch_a", CampoSchrodinger.A, Modifier.weight(1f)) { onEntrada(e.copy(a = it)) }
                campo(if (electron) R.string.sch_b_nm else R.string.ct_b, e.b, "sch_b", CampoSchrodinger.B, Modifier.weight(1f)) { onEntrada(e.copy(b = it)) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(selected = e.paredA, onClick = { onEntrada(e.copy(paredA = !e.paredA)) }, label = { Text(stringResource(R.string.sch_pared_a), fontSize = 12.sp) }, modifier = Modifier.testTag("sch_pared_a"))
                FilterChip(selected = e.paredB, onClick = { onEntrada(e.copy(paredB = !e.paredB)) }, label = { Text(stringResource(R.string.sch_pared_b), fontSize = 12.sp) }, modifier = Modifier.testTag("sch_pared_b"))
            }
            Text(stringResource(R.string.sch_paredes_ayuda), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            TituloParte(ParteFormulario.METODO)
            Text(stringResource(R.string.sch_metodo_ayuda), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("sch_metodo_ayuda"))
            EnlaceFicha(MetodoId.SCHRODINGER_1D)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                campo(R.string.sl_n, e.n, "sch_n", CampoSchrodinger.N, Modifier.weight(1f), ayuda = R.string.sl_n_ayuda) { onEntrada(e.copy(n = it)) }
                campo(R.string.sch_k, e.k, "sch_k", CampoSchrodinger.K, Modifier.weight(1f)) { onEntrada(e.copy(k = it)) }
            }
        },
        resultado = {
            (estado.salida as? SalidaSchrodinger.Terminada)?.let { Resultados(it, e.densidad, { d -> onEntrada(e.copy(densidad = d)) }, guardar) }

        },
    )
}

@Composable
private fun textoDelError(e: SalidaSchrodinger.ErrorEntrada): String {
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
private fun Resultados(s: SalidaSchrodinger.Terminada, densidad: Boolean, onDensidad: (Boolean) -> Unit, guardar: AccionGuardar?) {
    val r = (s.resultado as? Resultado.Exito)?.valor as? EstadosSchrodinger
    val escena = remember(r, densidad) { r?.let { escenaSchrodinger(it, densidad) } }
    val informe = DatosInforme(R.string.mod_schrodinger, s.entrada?.paraInforme(textosRecursos()).orEmpty(), listOfNotNull(escena?.let { R.string.sch_grafica to it }))
    val graficasAntes = buildList {                    if (r != null) {
                        escena?.let {
                            add(GraficaResultado(stringResource(R.string.sch_grafica), "sch_grafica") { alto ->
                 Column {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    FilterChip(selected = !densidad, onClick = { onDensidad(false) }, label = { Text(stringResource(R.string.sch_ver_psi), fontSize = 12.sp) }, modifier = Modifier.testTag("sch_ver_psi"))
                                    FilterChip(selected = densidad, onClick = { onDensidad(true) }, label = { Text(stringResource(R.string.sch_ver_densidad), fontSize = 12.sp) }, modifier = Modifier.testTag("sch_ver_densidad"))
                                }
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.testTag("sch_leyenda")) {
                                    Text(stringResource(R.string.sch_leyenda_v), color = Color(GraficosEspectrales.COLOR_POTENCIAL), fontSize = 13.sp)
                                    for (i in 0 until minOf(r.energias.tamano, GraficosEspectrales.MAX_CURVAS)) Text(stringResource(R.string.sch_leyenda_psi, i + 1), color = Color(Graficos2D.color(i)), fontSize = 13.sp)
                                }
                                LinePlot(it, stringResource(R.string.rz_grafica_descripcion, stringResource(R.string.sch_grafica)), Modifier.testTag("sch_grafica"), alto = alto)
                            }
                })
        }
        }
    }
    ResultadoModulo(s.resultado, s.duracionMs, sufijo = "_sch", guardar = guardar, informe = informe, graficas = graficasAntes, hayDetalles = true) {
        if (r != null) {
            val electron = r.unidades == UnidadesSchrodinger.ELECTRON_NM_EV
            SeccionResultado(stringResource(R.string.sch_energias)) {
                TablaAutovalores(
                    List(r.energias.tamano) { i -> FilaAutovalor(i + 1, r.energias[i], r.errores[i], r.extrapolados[i], r.ordenes[i], r.nodos[i]) },
                    stringResource(if (electron) R.string.sch_simbolo_ev else R.string.sch_simbolo),
                )
                Text(stringResource(R.string.sl_ortogonalidad, "%.1e".formatearRaiz(r.ortogonalidad).replace('.', ',')), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("sch_ortogonalidad"))
                Text(stringResource(R.string.sch_tabla_ayuda), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
