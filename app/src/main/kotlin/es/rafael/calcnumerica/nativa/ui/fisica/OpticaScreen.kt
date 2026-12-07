package es.rafael.calcnumerica.nativa.ui.fisica

import es.rafael.calcnumerica.core.formato.formatearRaiz
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.physics.BordeFresnel
import es.rafael.calcnumerica.core.physics.Difraccion
import es.rafael.calcnumerica.core.physics.Optica
import es.rafael.calcnumerica.core.physics.RefraccionSnell
import es.rafael.calcnumerica.core.physics.SistemaParaxial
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
import es.rafael.calcnumerica.nativa.ui.componentes.ResultadoModulo
import es.rafael.calcnumerica.nativa.ui.componentes.TituloParte
import es.rafael.calcnumerica.nativa.ui.componentes.resumenDe
import es.rafael.calcnumerica.nativa.ui.componentes.textosRecursos
import es.rafael.calcnumerica.nativa.ui.conIndices
import es.rafael.calcnumerica.nativa.ui.graficos.LinePlot
import es.rafael.calcnumerica.nativa.ui.nombreRes
import es.rafael.calcnumerica.nativa.ui.paraInforme
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
import es.rafael.calcnumerica.nativa.ui.viewModelConSesion

/** Módulo «Óptica» (fase 26K, nivel Intermedio). */
@Composable
fun OpticaScreen(onVolver: () -> Unit, viewModel: OpticaViewModel = viewModelConSesion { OpticaViewModel(it) }) {
    val estado by viewModel.estado.collectAsState()
    RecordarFormulario(estado.entrada, Formularios.OPTICA, viewModel, viewModel::cambiar)
    OpticaContenido(estado, viewModel::cambiar, viewModel::calcular, viewModel::cancelar, viewModel::ejemplo, AccionGuardar({ viewModel.nombreSugerido() }, viewModel::guardarComoVariable), onVolver)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OpticaContenido(
    estado: EstadoOptica,
    onEntrada: (EntradaOptica) -> Unit,
    onCalcular: () -> Unit,
    onCancelar: () -> Unit,
    onEjemplo: (EjemploOpt) -> Unit,
    guardar: AccionGuardar?,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val e = estado.entrada
    val error = estado.salida as? SalidaOpt.ErrorEntrada
    @Composable
    fun campo(etiqueta: Int, valor: String, tag: String, culpable: CampoOpt, mod: Modifier = Modifier, ayuda: String? = null, lineas: Int = 1, alCambiar: (String) -> Unit) {
        CampoTexto(
            etiqueta = stringResource(etiqueta), valor = valor, etiquetaTest = tag, modifier = mod,
            mensajeError = error?.takeIf { it.campo == culpable }?.let { textoDelError(it) }, etiquetaError = "op_error_entrada",
            ayuda = ayuda, lineas = lineas, alCambiar = alCambiar,
        )
    }
    PantallaModulo(
        titulo = stringResource(R.string.mod_optica), etiquetaPantalla = "pantalla_optica", prefijo = "op", textoCalcular = stringResource(R.string.op_calcular),
        onVolver = onVolver, onCalcular = onCalcular, calculando = estado.enCurso, onCancelar = onCancelar,
        resumen = resumenDe(stringResource(e.operacion.nombreRes()), when (e.operacion) { MetodoId.FIS_OPTICA_PARAXIAL -> e.elementos.lines().firstOrNull(); MetodoId.FIS_OPTICA_SNELL -> e.indices; else -> "λ = ${e.lambda}" }),
        claveResultado = (estado.salida as? SalidaOpt.Terminada)?.takeIf { it.resultado is Resultado.Exito },
        modifier = modifier, abrirFormulario = error != null, usaAngulos = false,
        ejemplos = EjemploOpt.entries.map { ej -> EjemploUi(stringResource(ej.nombre), "op_ej_${ej.name.lowercase()}", stringResource(ej.queMuestra)) { onEjemplo(ej) } },
        formulario = {
            TituloParte(ParteFormulario.METODO)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("op_operaciones")) {
                for (m in OPERACIONES_OPTICA) FilterChip(selected = e.operacion == m, onClick = { onEntrada(e.copy(operacion = m)) }, label = { Text(stringResource(m.nombreRes()), fontSize = 12.sp, maxLines = 1) }, modifier = Modifier.testTag("op_op_${m.name.lowercase()}"))
            }
            if (e.operacion == MetodoId.FIS_FRAUNHOFER) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("op_aberturas")) {
                    for (a in ModoAbertura.entries) FilterChip(selected = e.abertura == a, onClick = { onEntrada(e.copy(abertura = a)) }, label = { Text(stringResource(a.nombre), fontSize = 12.sp, maxLines = 1) }, modifier = Modifier.testTag("op_abertura_${a.name.lowercase()}"))
                }
            }
            EnlaceFicha(e.operacion)
            TituloParte(ParteFormulario.PROBLEMA)
            when (e.operacion) {
                MetodoId.FIS_OPTICA_SNELL -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    campo(R.string.op_indices, e.indices, "op_indices", CampoOpt.INDICES, Modifier.weight(2f)) { onEntrada(e.copy(indices = it)) }
                    campo(R.string.op_angulo, e.angulo, "op_angulo", CampoOpt.ANGULO, Modifier.weight(1f)) { onEntrada(e.copy(angulo = it)) }
                }
                MetodoId.FIS_FRAUNHOFER -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        campo(R.string.op_lambda, e.lambda, "op_lambda", CampoOpt.LAMBDA, Modifier.weight(1f)) { onEntrada(e.copy(lambda = it)) }
                        campo(R.string.op_maximo, e.maximo, "op_maximo", CampoOpt.MAXIMO, Modifier.weight(1f)) { onEntrada(e.copy(maximo = it)) }
                    }
                    if (e.abertura == ModoAbertura.ESCRITA) {
                        campo(R.string.op_tramos, e.tramos, "op_tramos", CampoOpt.TRAMOS, ayuda = stringResource(R.string.op_tramos_ayuda)) { onEntrada(e.copy(tramos = it)) }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            campo(R.string.op_a, e.a, "op_a", CampoOpt.A, Modifier.weight(1f)) { onEntrada(e.copy(a = it)) }
                            if (e.abertura != ModoAbertura.RENDIJA) campo(R.string.op_d, e.d, "op_d", CampoOpt.D, Modifier.weight(1f)) { onEntrada(e.copy(d = it)) }
                            if (e.abertura == ModoAbertura.RED) campo(R.string.op_n, e.n, "op_n", CampoOpt.N, Modifier.weight(1f)) { onEntrada(e.copy(n = it)) }
                        }
                    }
                }
                MetodoId.FIS_FRESNEL_BORDE -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        campo(R.string.op_lambda, e.lambda, "op_lambda", CampoOpt.LAMBDA, Modifier.weight(1f)) { onEntrada(e.copy(lambda = it)) }
                        campo(R.string.op_z, e.z, "op_z", CampoOpt.Z, Modifier.weight(1f)) { onEntrada(e.copy(z = it)) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        campo(R.string.op_x_min, e.xMin, "op_x_min", CampoOpt.X_MIN, Modifier.weight(1f)) { onEntrada(e.copy(xMin = it)) }
                        campo(R.string.op_x_max, e.xMax, "op_x_max", CampoOpt.X_MAX, Modifier.weight(1f)) { onEntrada(e.copy(xMax = it)) }
                    }
                }
                else -> {
                    campo(R.string.op_elementos, e.elementos, "op_elementos", CampoOpt.ELEMENTOS, ayuda = stringResource(R.string.op_elementos_ayuda), lineas = 4) { onEntrada(e.copy(elementos = it)) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        campo(R.string.op_objeto, e.objeto, "op_objeto", CampoOpt.OBJETO, Modifier.weight(1f)) { onEntrada(e.copy(objeto = it)) }
                        campo(R.string.op_altura, e.altura, "op_altura", CampoOpt.ALTURA, Modifier.weight(1f)) { onEntrada(e.copy(altura = it)) }
                    }
                }
            }
        },
        resultado = { (estado.salida as? SalidaOpt.Terminada)?.let { Resultados(it, guardar) } },
    )
}

@Composable
private fun textoDelError(e: SalidaOpt.ErrorEntrada): String {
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
private fun Resultados(s: SalidaOpt.Terminada, guardar: AccionGuardar?) {
    val titulo = when (s.metodo) {
        MetodoId.FIS_OPTICA_SNELL -> R.string.op_grafica_snell
        MetodoId.FIS_FRAUNHOFER -> R.string.op_grafica_fraunhofer
        MetodoId.FIS_FRESNEL_BORDE -> R.string.op_grafica_borde
        else -> R.string.op_grafica_rayos
    }
    val escena = s.presentacion?.primera
    val informe = DatosInforme(R.string.mod_optica, s.entrada?.paraInforme(textosRecursos()).orEmpty(), listOfNotNull(escena?.let { titulo to it }))
    val graficas = listOfNotNull(escena?.let { GraficaResultado(stringResource(titulo), "op_grafica") { alto -> LinePlot(it, stringResource(R.string.rz_grafica_descripcion, stringResource(titulo)), Modifier.testTag("op_grafica"), alto = alto) } })
    ResultadoModulo(s.resultado, s.duracionMs, sufijo = "_op", guardar = guardar, informe = informe, graficas = graficas, explicacion = {
        when (val v = (s.resultado as? Resultado.Exito)?.valor) {
            is SistemaParaxial -> {
                val im = v.imagen
                val m = v.aumento
                if (im != null && m != null) {
                    Text(
                        stringResource(R.string.op_res_imagen, fmt(im, 6), stringResource(if (im > 0) R.string.op_real else R.string.op_virtual), fmt(m, 5), stringResource(if (m < 0) R.string.op_invertida else R.string.op_derecha)),
                        style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("op_res_imagen"),
                    )
                } else Text(stringResource(R.string.op_res_infinito), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("op_res_imagen"))
                val f = v.focal
                if (f != null) Text(stringResource(R.string.op_res_focal, fmt(f, 6), fmt(v.focalPosterior, 5), fmt(v.principal1, 4), fmt(v.principal2, 4)), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("op_res_focal"))
                else Text(stringResource(R.string.op_res_afocal, fmt(v.matriz[3], 5)), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("op_res_focal"))
                val mm = v.matriz
                Text(stringResource(R.string.op_res_matriz, fmt(mm[0], 4), fmt(mm[1], 4), fmt(mm[2], 4), fmt(mm[3], 4)), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("op_res_matriz"))
            }
            is RefraccionSnell -> {
                Text(stringResource(R.string.op_res_angulos, v.angulos.withIndex().joinToString("; ") { (i, a) -> "θ${i + 1} = ${fmt(a, 6)}°" }).conIndices(), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("op_res_angulos"))
                v.reflexionTotalEn?.let { Text(stringResource(R.string.op_res_total, it + 1), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("op_res_total")) }
                val criticos = v.criticos.withIndex().filter { it.value != null }
                if (criticos.isNotEmpty()) Text(stringResource(R.string.op_res_criticos, criticos.joinToString("; ") { (i, c) -> "${i + 1}: ${fmt(c, 6)}°" }), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("op_res_criticos"))
                Text(stringResource(R.string.op_res_fresnel, fmt(v.reflectanciaS, 4), fmt(v.reflectanciaP, 4), fmt(v.brewster, 5)), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("op_res_fresnel"))
            }
            is Difraccion -> {
                if (v.minimos.isNotEmpty()) Text(stringResource(R.string.op_res_minimos, v.minimos.joinToString("; ") { fmt(it, 5) }), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("op_res_minimos"))
                if (v.ordenes.isNotEmpty()) Text(stringResource(R.string.op_res_ordenes, v.ordenes.joinToString("; ") { fmt(it, 5) }), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("op_res_ordenes"))
                if (v.porFft) Text(stringResource(R.string.op_res_fft), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("op_res_fft"))
            }
            is BordeFresnel -> {
                Text(stringResource(R.string.op_res_borde, fmt(v.xMaximo, 5), fmt(v.iMaximo, 5), fmt(Optica.intensidadBorde(0.0), 3)), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("op_res_borde"))
            }
            else -> Unit
        }
    })
}
