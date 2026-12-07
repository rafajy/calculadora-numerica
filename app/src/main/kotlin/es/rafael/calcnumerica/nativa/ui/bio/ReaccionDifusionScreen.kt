package es.rafael.calcnumerica.nativa.ui.bio

import es.rafael.calcnumerica.core.formato.formatearRaiz
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import es.rafael.calcnumerica.core.bio.DispersionTuring
import es.rafael.calcnumerica.core.bio.ModeloRD
import es.rafael.calcnumerica.core.bio.SimulacionRD
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.plot.GraficosRD
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.informes.DatosInforme
import es.rafael.calcnumerica.nativa.ui.Formularios
import es.rafael.calcnumerica.nativa.ui.RecordarFormulario
import es.rafael.calcnumerica.nativa.ui.componentes.AccionGuardar
import es.rafael.calcnumerica.nativa.ui.componentes.CampoTexto
import es.rafael.calcnumerica.nativa.ui.componentes.EjemploUi
import es.rafael.calcnumerica.nativa.ui.componentes.EnlaceFicha
import es.rafael.calcnumerica.nativa.ui.componentes.GraficaResultado
import es.rafael.calcnumerica.nativa.ui.componentes.PantallaModulo
import es.rafael.calcnumerica.nativa.ui.componentes.ParteFormulario
import es.rafael.calcnumerica.nativa.ui.componentes.Reproductor
import es.rafael.calcnumerica.nativa.ui.componentes.ResultadoModulo
import es.rafael.calcnumerica.nativa.ui.componentes.TituloParte
import es.rafael.calcnumerica.nativa.ui.componentes.resumenDe
import es.rafael.calcnumerica.nativa.ui.componentes.textosRecursos
import es.rafael.calcnumerica.nativa.ui.graficos.LinePlot
import es.rafael.calcnumerica.nativa.ui.nombreRes
import es.rafael.calcnumerica.nativa.ui.paraInforme
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
import es.rafael.calcnumerica.nativa.ui.viewModelConSesion

/** Módulo «Reacción-difusión» (fase 26I, nivel Avanzado). */
@Composable
fun ReaccionDifusionScreen(onVolver: () -> Unit, viewModel: ReaccionDifusionViewModel = viewModelConSesion { ReaccionDifusionViewModel(it) }) {
    val estado by viewModel.estado.collectAsState()
    RecordarFormulario(estado.entrada, Formularios.REACCION_DIFUSION, viewModel, viewModel::cambiar)
    ReaccionDifusionContenido(estado, viewModel::cambiar, viewModel::calcular, viewModel::cancelar, viewModel::ejemplo, AccionGuardar({ viewModel.nombreSugerido() }, viewModel::guardarComoVariable), onVolver)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReaccionDifusionContenido(
    estado: EstadoRD,
    onEntrada: (EntradaRD) -> Unit,
    onCalcular: () -> Unit,
    onCancelar: () -> Unit,
    onEjemplo: (EjemploRD) -> Unit,
    guardar: AccionGuardar?,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val e = estado.entrada
    val error = estado.salida as? SalidaRD.ErrorEntrada
    @Composable
    fun campo(etiqueta: Int, valor: String, tag: String, culpable: CampoRD, mod: Modifier = Modifier, ayuda: String? = null, alCambiar: (String) -> Unit) {
        CampoTexto(
            etiqueta = stringResource(etiqueta), valor = valor, etiquetaTest = tag, modifier = mod,
            mensajeError = error?.takeIf { it.campo == culpable }?.let { textoDelError(it) }, etiquetaError = "rd_error_entrada",
            ayuda = ayuda, alCambiar = alCambiar,
        )
    }
    val simular = e.operacion == MetodoId.BIO_REACCION_DIFUSION
    PantallaModulo(
        titulo = stringResource(R.string.mod_reaccion_difusion), etiquetaPantalla = "pantalla_reaccion_difusion", prefijo = "rd", textoCalcular = stringResource(R.string.rd_calcular),
        onVolver = onVolver, onCalcular = onCalcular, calculando = estado.enCurso, onCancelar = onCancelar,
        resumen = resumenDe(stringResource(e.operacion.nombreRes()), stringResource(e.modelo.nombreRes), e.parametros, if (simular) (if (e.dosD) "2D" else "1D") else null),
        claveResultado = (estado.salida as? SalidaRD.Terminada)?.takeIf { it.resultado is Resultado.Exito },
        modifier = modifier, abrirFormulario = error != null, usaAngulos = false,
        ejemplos = EjemploRD.entries.map { ej -> EjemploUi(stringResource(ej.nombre), "rd_ej_${ej.name.lowercase()}", stringResource(ej.queMuestra)) { onEjemplo(ej) } },
        formulario = {
            TituloParte(ParteFormulario.METODO)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("rd_operaciones")) {
                for (m in OPERACIONES_RD) FilterChip(selected = e.operacion == m, onClick = { onEntrada(e.copy(operacion = m)) }, label = { Text(stringResource(m.nombreRes()), fontSize = 12.sp, maxLines = 1) }, modifier = Modifier.testTag("rd_op_${m.name.lowercase()}"))
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("rd_modelos")) {
                for (m in ModeloRD.entries) FilterChip(selected = e.modelo == m, onClick = { onEntrada(e.copy(modelo = m)) }, label = { Text(stringResource(m.nombreRes), fontSize = 12.sp, maxLines = 1) }, modifier = Modifier.testTag("rd_modelo_${m.name.lowercase()}"))
            }
            EnlaceFicha(e.operacion)
            TituloParte(ParteFormulario.PROBLEMA)
            Text(stringResource(e.modelo.formula), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("rd_formula"))
            campo(R.string.rd_parametros, e.parametros, "rd_parametros", CampoRD.PARAMETROS) { onEntrada(e.copy(parametros = it)) }
            if (e.modelo == ModeloRD.ESCRITO) {
                campo(R.string.rd_f, e.f, "rd_f", CampoRD.F) { onEntrada(e.copy(f = it)) }
                campo(R.string.rd_g, e.g, "rd_g", CampoRD.G) { onEntrada(e.copy(g = it)) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                campo(R.string.rd_du, e.du, "rd_du", CampoRD.DU, Modifier.weight(1f)) { onEntrada(e.copy(du = it)) }
                if (e.modelo.especies == 2) campo(R.string.rd_dv, e.dv, "rd_dv", CampoRD.DV, Modifier.weight(1f)) { onEntrada(e.copy(dv = it)) }
            }
            if (simular) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("rd_dominio")) {
                    FilterChip(selected = !e.dosD, onClick = { onEntrada(e.copy(dosD = false)) }, label = { Text(stringResource(R.string.rd_1d), fontSize = 12.sp) }, modifier = Modifier.testTag("rd_1d"))
                    FilterChip(selected = e.dosD, onClick = { onEntrada(e.copy(dosD = true)) }, label = { Text(stringResource(R.string.rd_2d), fontSize = 12.sp) }, modifier = Modifier.testTag("rd_2d"))
                    FilterChip(selected = e.periodico, onClick = { onEntrada(e.copy(periodico = !e.periodico)) }, label = { Text(stringResource(R.string.rd_periodico), fontSize = 12.sp) }, modifier = Modifier.testTag("rd_periodico"))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    campo(R.string.rd_celdas, e.celdas, "rd_celdas", CampoRD.CELDAS, Modifier.weight(1f)) { onEntrada(e.copy(celdas = it)) }
                    campo(R.string.rd_longitud, e.longitud, "rd_longitud", CampoRD.LONGITUD, Modifier.weight(1f)) { onEntrada(e.copy(longitud = it)) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    campo(R.string.rd_dt, e.dt, "rd_dt", CampoRD.DT, Modifier.weight(1f)) { onEntrada(e.copy(dt = it)) }
                    campo(R.string.rd_t_final, e.tFinal, "rd_t_final", CampoRD.T_FINAL, Modifier.weight(1f)) { onEntrada(e.copy(tFinal = it)) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    campo(R.string.rd_fotogramas, e.fotogramas, "rd_fotogramas", CampoRD.FOTOGRAMAS, Modifier.weight(1f)) { onEntrada(e.copy(fotogramas = it)) }
                    campo(R.string.rd_semilla, e.semilla, "rd_semilla", CampoRD.SEMILLA, Modifier.weight(1f)) { onEntrada(e.copy(semilla = it)) }
                }
            }
        },
        resultado = { (estado.salida as? SalidaRD.Terminada)?.let { Resultados(it, guardar) } },
    )
}

/** La ecuación de cada modelo. */
private val ModeloRD.formula: Int
    get() = when (this) { ModeloRD.FISHER_KPP -> R.string.rd_formula_fisher; ModeloRD.GRAY_SCOTT -> R.string.rd_formula_gray_scott; ModeloRD.SCHNAKENBERG -> R.string.rd_formula_schnakenberg; ModeloRD.ESCRITO -> R.string.rd_formula_escrito }

@Composable
private fun textoDelError(e: SalidaRD.ErrorEntrada): String {
    val motivo = when (val m = e.motivo) {
        Motivo.Falta -> stringResource(R.string.rz_falta)
        Motivo.NoEsNumero -> stringResource(R.string.rz_no_numero)
        Motivo.NoEsEntero -> stringResource(R.string.rz_no_entero)
        is Motivo.Texto -> m.mensaje
    }
    return stringResource(R.string.rz_error_campo, stringResource(e.campo.nombre), motivo)
}

private fun fmt(x: Double?, p: Int = 5) = x?.let { "%.${p}g".formatearRaiz(it).replace('.', ',') } ?: "—"

@Composable
private fun TextoDispersion(d: DispersionTuring) {
    Text(stringResource(R.string.rd_res_estacionario, fmt(d.estacionario[0], 5), fmt(d.estacionario[1], 5)), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("rd_res_estacionario"))
    val b = d.banda
    Text(
        if (b != null) stringResource(R.string.rd_res_banda, fmt(b.first, 4), fmt(b.second, 4), fmt(d.kDominante, 4), fmt(d.longitudOnda, 4)) else stringResource(R.string.rd_res_sin_banda),
        style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("rd_res_banda"),
    )
}

@Composable
private fun Resultados(s: SalidaRD.Terminada, guardar: AccionGuardar?) {
    val p = s.presentacion
    val sim = p?.simulacion
    val graficasInforme = listOfNotNull(
        sim?.let { R.string.rd_grafica_patron to GraficosRD.fotograma(it, it.fotogramas.size - 1) },
        p?.frente?.let { R.string.rd_grafica_frente to it },
        p?.dispersion?.let { R.string.rd_grafica_dispersion to it },
    )
    val informe = DatosInforme(R.string.mod_reaccion_difusion, s.entrada?.paraInforme(textosRecursos()).orEmpty(), graficasInforme)
    val graficas = buildList {
        if (sim != null) add(GraficaResultado(stringResource(R.string.rd_grafica_patron), "rd_grafica_patron") { alto ->
            Column {
                var k by remember(sim) { mutableIntStateOf(sim.fotogramas.size - 1) }
                val escena = remember(sim, k) { GraficosRD.fotograma(sim, k) }
                Text(stringResource(R.string.rd_instante, fmt(sim.tiempos[k], 4), fmt(sim.minimo, 3), fmt(sim.maximo, 3)), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("rd_instante"))
                LinePlot(escena, stringResource(R.string.rz_grafica_descripcion, stringResource(R.string.rd_grafica_patron)), Modifier.testTag("rd_grafica_patron"), alto = alto)
                Reproductor(sim.fotogramas.size, k, { k = it }, "rd", clave = sim)
            }
        })
        p?.frente?.let { esc -> add(GraficaResultado(stringResource(R.string.rd_grafica_frente), "rd_grafica_frente") { alto -> LinePlot(esc, stringResource(R.string.rz_grafica_descripcion, stringResource(R.string.rd_grafica_frente)), Modifier.testTag("rd_grafica_frente"), alto = alto) }) }
        p?.dispersion?.let { esc -> add(GraficaResultado(stringResource(R.string.rd_grafica_dispersion), "rd_grafica_dispersion") { alto -> LinePlot(esc, stringResource(R.string.rz_grafica_descripcion, stringResource(R.string.rd_grafica_dispersion)), Modifier.testTag("rd_grafica_dispersion"), alto = alto) }) }
    }
    ResultadoModulo(s.resultado, s.duracionMs, sufijo = "_rd", guardar = guardar, informe = informe, graficas = graficas, explicacion = {
        when (val v = (s.resultado as? Resultado.Exito)?.valor) {
            is SimulacionRD -> {
                v.velocidadFrente?.let { vel ->
                    val teorica = 2 * kotlin.math.sqrt(v.problema.parametros.getValue("r") * v.problema.du)
                    Text(stringResource(R.string.rd_res_velocidad, fmt(vel, 5), fmt(teorica, 5)), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("rd_res_velocidad"))
                }
                v.longitudOnda?.let { Text(stringResource(R.string.rd_res_onda, fmt(it, 4)), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("rd_res_onda")) }
                Text(stringResource(R.string.rd_res_pasos, v.pasos, fmt(v.derivaMasa, 2)), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("rd_res_pasos"))
                p?.datosDispersion?.let { TextoDispersion(it) }
            }
            is DispersionTuring -> TextoDispersion(v)
            else -> Unit
        }
    })
}
