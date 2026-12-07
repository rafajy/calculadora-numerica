package es.rafael.calcnumerica.nativa.ui.fisica

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.formato.formatearRaiz
import es.rafael.calcnumerica.nativa.ui.componentes.resumenDe
import es.rafael.calcnumerica.nativa.ui.componentes.GraficaResultado
import es.rafael.calcnumerica.nativa.ui.componentes.ResultadoModulo
import es.rafael.calcnumerica.nativa.ui.componentes.EjemploUi
import es.rafael.calcnumerica.nativa.ui.componentes.PantallaModulo
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.interp.FormulaLegible
import es.rafael.calcnumerica.core.physics.OrbitasNCuerpos
import es.rafael.calcnumerica.core.physics.TipoEventoOrbital
import es.rafael.calcnumerica.core.plot.Camara
import es.rafael.calcnumerica.core.plot.Graficos2D
import es.rafael.calcnumerica.core.plot.Orbitas3D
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
import es.rafael.calcnumerica.nativa.ui.conSeparador
import es.rafael.calcnumerica.nativa.ui.componentes.textosRecursos
import es.rafael.calcnumerica.nativa.ui.graficos.LinePlot
import es.rafael.calcnumerica.nativa.ui.graficos.TemaGrafico
import es.rafael.calcnumerica.nativa.ui.graficos3d.RenderizadorTresD
import es.rafael.calcnumerica.nativa.ui.nombreRes
import es.rafael.calcnumerica.nativa.ui.paraInforme
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
import es.rafael.calcnumerica.nativa.ui.viewModelConSesion
import kotlin.math.PI
import kotlin.math.abs

/** Módulo «Mecánica orbital» (fase 23F, nivel Intermedio). */
@Composable
fun OrbitalScreen(onVolver: () -> Unit, viewModel: OrbitalViewModel = viewModelConSesion { OrbitalViewModel(it) }) {
    val estado by viewModel.estado.collectAsState()
    RecordarFormulario(estado.entrada, Formularios.ORBITAL, viewModel, viewModel::cambiar)
    OrbitalContenido(estado, viewModel::cambiar, viewModel::calcular, viewModel::cancelar, viewModel::ejemplo, AccionGuardar(viewModel::nombreSugerido, viewModel::guardarComoVariable), onVolver)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OrbitalContenido(
    estado: EstadoOrbital,
    onEntrada: (EntradaOrbital) -> Unit,
    onCalcular: () -> Unit,
    onCancelar: () -> Unit,
    onEjemplo: (EjemploOrbital) -> Unit,
    guardar: AccionGuardar?,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val e = estado.entrada
    val error = estado.salida as? SalidaOrbital.ErrorEntrada
    val rk = e.metodo == MetodoId.EDO_RK45
    @Composable
    fun campo(etiqueta: Int, valor: String, tag: String, culpable: CampoOrbital, mod: Modifier = Modifier, ayuda: String? = null, lineas: Int = 1, alCambiar: (String) -> Unit) {
        CampoTexto(
            etiqueta = stringResource(etiqueta), valor = valor, etiquetaTest = tag, modifier = mod,
            mensajeError = error?.takeIf { it.campo == culpable }?.let { textoDelError(it) }, etiquetaError = "ob_error_entrada",
            ayuda = ayuda, lineas = lineas, alCambiar = alCambiar,
        )
    }
    PantallaModulo(
        titulo = stringResource(R.string.mod_orbital), etiquetaPantalla = "pantalla_orbital", prefijo = "ob", textoCalcular = stringResource(R.string.ob_calcular),
        onVolver = onVolver, onCalcular = onCalcular, calculando = estado.enCurso, onCancelar = onCancelar,
        resumen = resumenDe(e.cuerpos.lineSequence().take(2).joinToString("; "), e.t1), claveResultado = (estado.salida as? SalidaOrbital.Terminada)?.takeIf { it.resultado is Resultado.Exito },
        modifier = modifier, abrirFormulario = error != null, usaAngulos = false,
        ejemplos = EjemploOrbital.entries.map { ej -> EjemploUi(stringResource(ej.nombre), "ob_ej_${ej.name.lowercase()}", stringResource(ej.queMuestra)) { onEjemplo(ej) } },
        formulario = {
            Text(stringResource(R.string.ob_ayuda), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("ob_ayuda"))
            TituloParte(ParteFormulario.PROBLEMA)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (d in listOf(2, 3)) FilterChip(selected = e.dimension == d, onClick = { onEntrada(e.copy(dimension = d)) }, label = { Text(stringResource(if (d == 2) R.string.ob_2d else R.string.ob_3d), fontSize = 12.sp) }, modifier = Modifier.testTag("ob_dim_$d"))
            }
            campo(R.string.ob_cuerpos, e.cuerpos, "ob_cuerpos", CampoOrbital.CUERPOS, ayuda = stringResource(if (e.dimension == 2) R.string.ob_cuerpos_ayuda_2d else R.string.ob_cuerpos_ayuda_3d), lineas = 4) { onEntrada(e.copy(cuerpos = it)) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                campo(R.string.ob_g, e.g, "ob_g", CampoOrbital.G, Modifier.weight(1f)) { onEntrada(e.copy(g = it)) }
                campo(R.string.ob_suavizado, e.suavizado, "ob_suavizado", CampoOrbital.SUAVIZADO, Modifier.weight(1f)) { onEntrada(e.copy(suavizado = it)) }
            }
            Text(stringResource(R.string.ob_g_ayuda), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            TituloParte(ParteFormulario.METODO)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("ob_metodos")) {
                for (m in METODOS_ORBITAL) FilterChip(selected = e.metodo == m, onClick = { onEntrada(e.copy(metodo = m)) }, label = { Text(stringResource(m.nombreRes()), fontSize = 12.sp, maxLines = 1) }, modifier = Modifier.testTag("ob_metodo_${m.name.lowercase()}"))
            }
            Text(stringResource(if (rk) R.string.ob_ayuda_rk45 else R.string.ob_ayuda_simplectico), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("ob_ayuda_metodo"))
            EnlaceFicha(MetodoId.FIS_N_CUERPOS)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                campo(R.string.ob_t1, e.t1, "ob_t1", CampoOrbital.T1, Modifier.weight(1f)) { onEntrada(e.copy(t1 = it)) }
                if (rk) {
                    campo(R.string.ob_rtol, e.rtol, "ob_rtol", CampoOrbital.RTOL, Modifier.weight(1f)) { onEntrada(e.copy(rtol = it)) }
                    campo(R.string.ob_puntos, e.puntos, "ob_puntos", CampoOrbital.PUNTOS, Modifier.weight(1f)) { onEntrada(e.copy(puntos = it)) }
                } else campo(R.string.ob_paso, e.paso, "ob_paso", CampoOrbital.PASO, Modifier.weight(1f)) { onEntrada(e.copy(paso = it)) }
            }
        },
        resultado = {
            (estado.salida as? SalidaOrbital.Terminada)?.let { Resultados(it, guardar) }

        },
    )
}

@Composable
private fun textoDelError(e: SalidaOrbital.ErrorEntrada): String {
    val motivo = when (val m = e.motivo) {
        Motivo.Falta -> stringResource(R.string.rz_falta)
        Motivo.NoEsNumero -> stringResource(R.string.rz_no_numero)
        Motivo.NoEsEntero -> stringResource(R.string.rz_no_entero)
        is Motivo.Texto -> m.mensaje
    }
    return stringResource(R.string.rz_error_campo, stringResource(e.campo.nombre), motivo)
}

private fun fmt(x: Double, p: Int = 6) = "%.${p}g".formatearRaiz(x).replace('.', ',')

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Resultados(s: SalidaOrbital.Terminada, guardar: AccionGuardar?) {
    val p = s.presentacion
    val informe = DatosInforme(R.string.mod_orbital, s.entrada?.paraInforme(textosRecursos()).orEmpty(), listOfNotNull(p?.orbitas?.let { R.string.ob_grafica to it }, p?.conservacion?.let { R.string.ob_grafica_conservacion to it }))
    val o = (s.resultado as? Resultado.Exito)?.valor as? OrbitasNCuerpos
    val graficasAntes = buildList {                    if (o != null) {
                        add(GraficaResultado(stringResource(R.string.ob_conservacion), "ob_grafica_conservacion") { alto ->
                 Column {
                            p?.conservacion?.let {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text(stringResource(R.string.ob_leyenda_e), color = Color(Graficos2D.color(0)), fontSize = 13.sp)
                                    Text(stringResource(R.string.ob_leyenda_l), color = Color(Graficos2D.color(1)), fontSize = 13.sp)
                                }
                                LinePlot(it, stringResource(R.string.rz_grafica_descripcion, stringResource(R.string.ob_grafica_conservacion)), Modifier.testTag("ob_grafica_conservacion"), alto = alto)
                            }
                        }
                })
                        p?.orbitas?.let {
                            add(GraficaResultado(stringResource(if (o.dimension == 3) R.string.ob_grafica_xy else R.string.ob_grafica), "ob_grafica") { alto ->
                 Column {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.testTag("ob_leyenda")) {
                                    for (b in 0 until minOf(o.n, 12)) Text(stringResource(R.string.ob_leyenda_cuerpo, b + 1), color = Color(Graficos2D.color(b)), fontSize = 13.sp)
                                }
                                LinePlot(it, stringResource(R.string.rz_grafica_descripcion, stringResource(R.string.ob_grafica)), Modifier.testTag("ob_grafica"), alto = alto)
                            }
                })
        }
        }
    }
    ResultadoModulo(s.resultado, s.duracionMs, sufijo = "_ob", guardar = guardar, informe = informe, graficas = graficasAntes, hayDetalles = true, explicacion = {
            if (o != null) {
                            val e0 = o.energia[0]
                            val l0 = o.momentoAngular[0]
                            val de = o.energia.maxOf { abs(it - e0) } / (if (e0 != 0.0) abs(e0) else 1.0)
                            val dl = o.momentoAngular.maxOf { abs(it - l0) } / (if (l0 != 0.0) abs(l0) else 1.0)
                            Text(stringResource(R.string.ob_energia, fmt(e0), fmt(de, 2)), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("ob_energia"))
                            Text(stringResource(R.string.ob_angular, fmt(l0), fmt(dl, 2)), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("ob_angular"))
                            Text(stringResource(R.string.ob_integrador, stringResource(o.integrador.nombreRes())), style = MaterialTheme.typography.bodySmall)
                            o.elementos?.let { el ->
                                val periodo = el.periodo
                                Text(
                                    if (periodo != null) stringResource(R.string.ob_elementos, fmt(el.semieje), fmt(el.excentricidad, 5), fmt(periodo), fmt(el.periastro ?: 0.0))
                                    else stringResource(R.string.ob_elementos_abierta, fmt(el.excentricidad, 5)),
                                    style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("ob_elementos"),
                                )
                            }
            }
        }) {
        if (o != null) {
            if (o.eventos.isNotEmpty()) {
                SeccionResultado(stringResource(R.string.ob_eventos)) {
                    val nombres = mapOf(TipoEventoOrbital.COLISION to stringResource(R.string.ob_colision), TipoEventoOrbital.PERIASTRO to stringResource(R.string.ob_periastro), TipoEventoOrbital.APOASTRO to stringResource(R.string.ob_apoastro))
                    Column(Modifier.testTag("ob_eventos")) {
                        for (ev in o.eventos.take(40)) Text(stringResource(R.string.ob_evento, nombres.getValue(ev.tipo), fmt(ev.t, 8), fmt(ev.distancia, 8)), style = MaterialTheme.typography.bodySmall)
                        if (o.eventos.size > 40) Text(stringResource(R.string.ob_mas_eventos, o.eventos.size - 40), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            p?.tresD?.let { SeccionResultado(stringResource(R.string.ob_grafica_3d)) { LienzoOrbitas3D(it) } }
        }
    }
}

/** Las órbitas en 3D con el renderizador de la 12B: arrastrar gira, pellizcar acerca, doble toque vuelve a la vista inicial. */
@Composable
private fun LienzoOrbitas3D(orbitas: Orbitas3D) {
    val temaGrafico = es.rafael.calcnumerica.nativa.ui.graficos.temaGraficoActual()
    val inicial = Camara(-PI / 4, PI / 6)
    var camara by remember(orbitas) { mutableStateOf(inicial) }
    val formato = remember { { v: Double -> FormulaLegible.corto(v).conSeparador().replace('-', '−') } }
    val descripcion = stringResource(R.string.ob_grafica_3d)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val lado = min(maxWidth, 420.dp)
        Canvas(
            Modifier.fillMaxWidth().height(lado).testTag("ob_lienzo_3d").semantics { contentDescription = descripcion }
                .pointerInput(orbitas) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        camara = camara.conGiro(-pan.x / size.width * PI, pan.y / size.height * PI).let { c -> if (zoom != 1f) c.conZoom(zoom.toDouble()) else c }
                    }
                }
                .pointerInput(orbitas) { detectTapGestures(onDoubleTap = { camara = inicial }) },
        ) {
            val f = orbitas.fotograma(camara)
            drawIntoCanvas { RenderizadorTresD.dibujar(it.nativeCanvas, null, f, size.width, size.height, density, temaGrafico, formato) }
        }
    }
}
