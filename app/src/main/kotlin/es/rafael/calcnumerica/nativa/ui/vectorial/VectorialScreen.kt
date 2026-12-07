package es.rafael.calcnumerica.nativa.ui.vectorial

import es.rafael.calcnumerica.core.formato.formatearRaiz
import es.rafael.calcnumerica.nativa.ui.componentes.resumenDe
import es.rafael.calcnumerica.nativa.ui.componentes.siUsa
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.multi.CampoConservativo
import es.rafael.calcnumerica.core.multi.TeoremaVectorial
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
import es.rafael.calcnumerica.nativa.ui.multiples.coordenadasDe
import es.rafael.calcnumerica.nativa.ui.multiples.jacobianoDe
import es.rafael.calcnumerica.nativa.ui.multiples.nombreDe
import es.rafael.calcnumerica.nativa.ui.multiples.simbolo
import es.rafael.calcnumerica.nativa.ui.paraInforme
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
import es.rafael.calcnumerica.nativa.ui.viewModelConSesion

/** Módulo «Cálculo vectorial» (fase 25B, nivel Intermedio). */
@Composable
fun VectorialScreen(onVolver: () -> Unit, viewModel: VectorialViewModel = viewModelConSesion { VectorialViewModel(it) }) {
    val estado by viewModel.estado.collectAsState()
    RecordarFormulario(estado.entrada, Formularios.VECTORIAL, viewModel, viewModel::cambiar)
    androidx.compose.runtime.LaunchedEffect(Unit) { viewModel.recibirMetodo() } // fase 29B: el método elegido en la búsqueda
    VectorialContenido(estado, viewModel::cambiar, viewModel::operacion, viewModel::calcular, viewModel::cancelar, viewModel::ejemplo, AccionGuardar(viewModel::nombreSugerido, viewModel::guardarComoVariable), onVolver)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VectorialContenido(
    estado: EstadoVectorial,
    onEntrada: (EntradaVectorial) -> Unit,
    onOperacion: (OperacionVectorial) -> Unit,
    onCalcular: () -> Unit,
    onCancelar: () -> Unit,
    onEjemplo: (EjemploVectorial) -> Unit,
    guardar: AccionGuardar?,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val e = estado.entrada
    val op = e.operacion
    val error = estado.salida as? SalidaVectorial.ErrorEntrada
    @Composable
    fun campo(etiqueta: String, valor: String, tag: String, culpable: CampoVect, mod: Modifier = Modifier, ayuda: Int? = null, alCambiar: (String) -> Unit) {
        CampoTexto(
            etiqueta = etiqueta, valor = valor, etiquetaTest = tag, modifier = mod,
            mensajeError = error?.takeIf { it.campo == culpable }?.let { textoDelError(it) }, etiquetaError = "cv_error_entrada",
            ayuda = ayuda?.let { stringResource(it) }, alCambiar = alCambiar,
        )
    }
    PantallaModulo(
        titulo = stringResource(R.string.mod_vectorial), etiquetaPantalla = "pantalla_vectorial", prefijo = "cv", textoCalcular = stringResource(R.string.cv_calcular),
        onVolver = onVolver, onCalcular = onCalcular, calculando = estado.enCurso, onCancelar = onCancelar,
        resumen = resumenDe(e.funcion.siUsa(op.usaFuncion), e.campo.siUsa(op.usaCampo), e.curva.siUsa(op.usaCurva), e.superficie.siUsa(op.usaSuperficie), e.punto.siUsa(op.usaPunto)), claveResultado = (estado.salida as? SalidaVectorial.Terminada)?.takeIf { it.resultado is Resultado.Exito },
        modifier = modifier, abrirFormulario = error != null, usaAngulos = false,
        ejemplos = EjemploVectorial.entries.map { ej -> EjemploUi(stringResource(ej.nombre), "cv_ej_${ej.name.lowercase()}", stringResource(ej.queMuestra)) { onEjemplo(ej) } },
        formulario = {
            Text(stringResource(R.string.cv_ayuda), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("cv_ayuda"))
            TituloParte(ParteFormulario.METODO)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("cv_operaciones")) {
                for (o in OperacionVectorial.entries) FilterChip(
                    selected = op == o, onClick = { onOperacion(o) }, label = { Text(stringResource(o.nombre), fontSize = 12.sp, maxLines = 1) },
                    modifier = Modifier.testTag("cv_op_${o.name.lowercase()}"),
                )
            }
            EnlaceFicha(op.metodo)
            TituloParte(ParteFormulario.PROBLEMA)
            if (op.usaFuncion) campo(stringResource(R.string.cv_funcion), e.funcion, "cv_funcion", CampoVect.FUNCION, ayuda = R.string.cv_funcion_ayuda) { onEntrada(e.copy(funcion = it)) }
            if (op.usaCampo) campo(stringResource(R.string.cv_campo), e.campo, "cv_campo", CampoVect.CAMPO, ayuda = R.string.cv_campo_ayuda) { onEntrada(e.copy(campo = it)) }
            if (op.usaPunto) campo(stringResource(R.string.cv_punto), e.punto, "cv_punto", CampoVect.PUNTO, ayuda = R.string.cv_punto_ayuda) { onEntrada(e.copy(punto = it)) }
            if (op.usaCurva) {
                campo(stringResource(R.string.cv_curva), e.curva, "cv_curva", CampoVect.CURVA, ayuda = if (op == OperacionVectorial.STOKES) R.string.cv_curva_stokes else R.string.cv_curva_ayuda) { onEntrada(e.copy(curva = it)) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    campo(stringResource(R.string.cv_t_a), e.tA, "cv_t_a", CampoVect.T_A, Modifier.weight(1f)) { onEntrada(e.copy(tA = it)) }
                    campo(stringResource(R.string.cv_t_b), e.tB, "cv_t_b", CampoVect.T_B, Modifier.weight(1f)) { onEntrada(e.copy(tB = it)) }
                }
            }
            if (op.usaSuperficie) {
                campo(stringResource(R.string.cv_superficie), e.superficie, "cv_superficie", CampoVect.SUPERFICIE, ayuda = R.string.cv_superficie_ayuda) { onEntrada(e.copy(superficie = it)) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    campo(stringResource(R.string.cv_u_a), e.uA, "cv_u_a", CampoVect.U_A, Modifier.weight(1f)) { onEntrada(e.copy(uA = it)) }
                    campo(stringResource(R.string.cv_u_b), e.uB, "cv_u_b", CampoVect.U_B, Modifier.weight(1f)) { onEntrada(e.copy(uB = it)) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    campo(stringResource(R.string.cv_v_a), e.vA, "cv_v_a", CampoVect.V_A, Modifier.weight(1f)) { onEntrada(e.copy(vA = it)) }
                    campo(stringResource(R.string.cv_v_b), e.vB, "cv_v_b", CampoVect.V_B, Modifier.weight(1f)) { onEntrada(e.copy(vB = it)) }
                }
            }
            if (op.usaRegion) {
                val d = op.dimensionRegion
                Text(stringResource(if (d == 2) R.string.cv_region_plano else R.string.cv_region_espacio), style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (c in coordenadasDe(d)) FilterChip(
                        selected = e.coordenadas == c, onClick = { onEntrada(e.copy(coordenadas = c)) }, label = { Text(stringResource(nombreDe(c)), fontSize = 12.sp) },
                        modifier = Modifier.testTag("cv_coord_${c.name.lowercase()}"),
                    )
                }
                if (e.coordenadas.admite(d)) {
                    Text(stringResource(jacobianoDe(e.coordenadas)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    val vars = e.coordenadas.variables(d)
                    val culpables = listOf(CampoVect.LIM1_A to CampoVect.LIM1_B, CampoVect.LIM2_A to CampoVect.LIM2_B, CampoVect.LIM3_A to CampoVect.LIM3_B)
                    for (j in 0 until d) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val v = simbolo(vars[j])
                        fun cambiarLim(inf: String?, sup: String?) = onEntrada(e.copy(limites = e.limites.mapIndexed { k, p -> if (k == j) (inf ?: p.first) to (sup ?: p.second) else p }))
                        campo(stringResource(R.string.cv_desde, v), e.limites[j].first, "cv_lim${j + 1}_a", culpables[j].first, Modifier.weight(1f)) { cambiarLim(it, null) }
                        campo(stringResource(R.string.cv_hasta, v), e.limites[j].second, "cv_lim${j + 1}_b", culpables[j].second, Modifier.weight(1f)) { cambiarLim(null, it) }
                    }
                }
            }
            if (op.usaCaja) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                campo(stringResource(R.string.cv_caja_min), e.cajaMin, "cv_caja_min", CampoVect.CAJA_MIN, Modifier.weight(1f)) { onEntrada(e.copy(cajaMin = it)) }
                campo(stringResource(R.string.cv_caja_max), e.cajaMax, "cv_caja_max", CampoVect.CAJA_MAX, Modifier.weight(1f)) { onEntrada(e.copy(cajaMax = it)) }
            }
        },
        resultado = {
            (estado.salida as? SalidaVectorial.Terminada)?.let { Resultados(it, guardar) }

        },
    )
}

@Composable
private fun textoDelError(e: SalidaVectorial.ErrorEntrada): String {
    val motivo = when (val m = e.motivo) {
        Motivo.Falta -> stringResource(R.string.rz_falta)
        Motivo.NoEsNumero -> stringResource(R.string.rz_no_numero)
        Motivo.NoEsEntero -> stringResource(R.string.rz_no_entero)
        is Motivo.Texto -> m.mensaje
    }
    return stringResource(R.string.rz_error_campo, stringResource(e.campo.nombre), motivo)
}

private fun fmt(x: Double) = "%.10g".formatearRaiz(x).replace('.', ',')

@Composable
private fun Resultados(s: SalidaVectorial.Terminada, guardar: AccionGuardar?) {
    val graficas = listOfNotNull(s.dibujo?.let { R.string.cv_grafica to it })
    val informe = DatosInforme(R.string.mod_vectorial, s.entrada?.paraInforme(textosRecursos()).orEmpty(), graficas)
    val graficasAntes = buildList {                    s.dibujo?.let { esc ->

                        add(GraficaResultado(stringResource(R.string.cv_grafica), "cv_grafica") { alto ->
                 Column {
                            LinePlot(esc, stringResource(R.string.rz_grafica_descripcion, stringResource(R.string.cv_grafica)), Modifier.testTag("cv_grafica"), alto = alto)
                        }
                })
        }
    }
    ResultadoModulo(s.resultado, s.duracionMs, sufijo = "_cv", guardar = guardar, informe = informe, graficas = graficasAntes, explicacion = {
            when (val v = (s.resultado as? Resultado.Exito)?.valor) {
                is TeoremaVectorial -> Text(
                    stringResource(R.string.cv_teorema, v.teorema, fmt(v.frontera), fmt(v.interior)),
                    style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("cv_teorema"),
                )
                is CampoConservativo -> Text(
                    stringResource(if (v.conservativo) R.string.cv_es_conservativo else R.string.cv_no_conservativo, fmt(v.rotacionalRelativo)),
                    style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("cv_conservativo"),
                )
                else -> Unit
            }
        })
}
