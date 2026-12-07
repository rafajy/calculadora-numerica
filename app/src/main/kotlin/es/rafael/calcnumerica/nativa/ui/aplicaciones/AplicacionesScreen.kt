package es.rafael.calcnumerica.nativa.ui.aplicaciones

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.nativa.ui.componentes.GraficaResultado
import es.rafael.calcnumerica.nativa.ui.componentes.CarruselGraficas
import es.rafael.calcnumerica.nativa.ui.componentes.resumenDe
import es.rafael.calcnumerica.nativa.ui.componentes.siUsa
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
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import es.rafael.calcnumerica.core.interp.FormulaLegible
import es.rafael.calcnumerica.core.plot.Camara
import es.rafael.calcnumerica.core.plot.SolidoRevolucion
import es.rafael.calcnumerica.core.plot.TipoRiemann
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.ui.Formularios
import es.rafael.calcnumerica.nativa.ui.RecordarFormulario
import es.rafael.calcnumerica.nativa.ui.componentes.AccionGuardar
import es.rafael.calcnumerica.nativa.ui.componentes.CabeceraModulo
import es.rafael.calcnumerica.nativa.ui.componentes.CampoTexto
import es.rafael.calcnumerica.nativa.ui.componentes.AccionesResultado
import es.rafael.calcnumerica.nativa.informes.ResumenResultado
import es.rafael.calcnumerica.nativa.informes.paresDeFrases
import es.rafael.calcnumerica.nativa.ui.componentes.ParteFormulario
import es.rafael.calcnumerica.nativa.ui.componentes.SeccionResultado
import es.rafael.calcnumerica.nativa.ui.componentes.TituloParte
import es.rafael.calcnumerica.nativa.ui.conSeparador
import es.rafael.calcnumerica.nativa.ui.graficos.LinePlot
import es.rafael.calcnumerica.nativa.ui.graficos.TemaGrafico
import es.rafael.calcnumerica.nativa.ui.graficos3d.RenderizadorTresD
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
import es.rafael.calcnumerica.nativa.ui.theme.EstiloNumerico
import es.rafael.calcnumerica.nativa.ui.viewModelConSesion
import kotlin.math.PI

import kotlin.math.roundToInt

/** Módulo «Aplicaciones de la integral» (fase 21G). */
@Composable
fun AplicacionesScreen(onVolver: () -> Unit, viewModel: AplicacionesViewModel = viewModelConSesion { AplicacionesViewModel(it) }) {
    val estado by viewModel.estado.collectAsState()
    RecordarFormulario(estado.entrada, Formularios.APLICACIONES_INTEGRAL, viewModel, viewModel::cambiar)
    AplicacionesContenido(estado, viewModel::cambiar, viewModel::calcular, viewModel::cancelar, viewModel::ejemploActual, viewModel::cambiarN, AccionGuardar(viewModel::nombreSugerido, viewModel::guardarComoVariable), onVolver, onEjemploDe = { viewModel.ejemplo(it) })
}

private fun OperacionIntegral.nombreRes(): Int = when (this) {
    OperacionIntegral.AREA -> R.string.ai_op_area
    OperacionIntegral.VOLUMEN -> R.string.ai_op_volumen
    OperacionIntegral.LONGITUD -> R.string.ai_op_longitud
    OperacionIntegral.CURVATURA -> R.string.ai_op_curvatura
    OperacionIntegral.CENTROIDE -> R.string.ai_op_centroide
    OperacionIntegral.RIEMANN -> R.string.ai_op_riemann
}

private fun OperacionIntegral.ayudaRes(): Int = when (this) {
    OperacionIntegral.AREA -> R.string.ai_ayuda_area
    OperacionIntegral.VOLUMEN -> R.string.ai_ayuda_volumen
    OperacionIntegral.LONGITUD -> R.string.ai_ayuda_longitud
    OperacionIntegral.CURVATURA -> R.string.ai_ayuda_curvatura
    OperacionIntegral.CENTROIDE -> R.string.ai_ayuda_centroide
    OperacionIntegral.RIEMANN -> R.string.ai_ayuda_riemann
}

private fun TipoCurva.nombreRes(): Int = when (this) {
    TipoCurva.CARTESIANA -> R.string.ai_cartesiana
    TipoCurva.PARAMETRICA -> R.string.ai_parametrica
    TipoCurva.POLAR -> R.string.ai_polar
}

private fun TipoRiemann.nombreRes(): Int = when (this) {
    TipoRiemann.IZQUIERDA -> R.string.ai_riemann_izquierda
    TipoRiemann.DERECHA -> R.string.ai_riemann_derecha
    TipoRiemann.PUNTO_MEDIO -> R.string.ai_riemann_medio
    TipoRiemann.TRAPECIOS -> R.string.ai_riemann_trapecios
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AplicacionesContenido(
    estado: EstadoAplicacion,
    onEntrada: (EntradaAplicacion) -> Unit,
    onCalcular: () -> Unit,
    onCancelar: () -> Unit,
    onEjemplo: () -> Unit,
    onN: (Int) -> Unit,
    guardar: AccionGuardar?,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier,
    /** Fase 29D: los ejemplos con nombre. */
    onEjemploDe: (EjemploAplicacionesNombrado) -> Unit = {},
) {
    val e = estado.entrada
    val error = estado.salida as? SalidaAplicacion.ErrorEntrada
    @Composable
    fun opcion(seleccionada: Boolean, texto: Int, etiqueta: String, alPulsar: () -> Unit) =
        FilterChip(seleccionada, alPulsar, label = { Text(stringResource(texto), maxLines = 1) }, modifier = Modifier.testTag(etiqueta))
    PantallaModulo(
        titulo = stringResource(R.string.mod_aplicaciones_integral), etiquetaPantalla = "pantalla_aplicaciones", prefijo = "ai", textoCalcular = stringResource(R.string.cabecera_calcular),
        onVolver = onVolver, onCalcular = onCalcular, calculando = estado.enCurso, onCancelar = onCancelar,
        resumen = e.campos().let { c -> resumenDe(e.f.siUsa(CampoAplicacion.F in c), e.g.siUsa(CampoAplicacion.G in c), e.xt.siUsa(CampoAplicacion.XT in c), e.yt.siUsa(CampoAplicacion.YT in c), e.r.siUsa(CampoAplicacion.RADIO in c), "[${e.a}, ${e.b}]".siUsa(CampoAplicacion.A in c)) }, claveResultado = estado.salida.takeIf { it !is SalidaAplicacion.Nada && it !is SalidaAplicacion.ErrorEntrada && it !is SalidaAplicacion.Interrumpido },
        modifier = modifier, abrirFormulario = error != null, usaAngulos = false,
        ejemplos = listOf(EjemploUi(stringResource(R.string.pm_ej_actual), "ai_ejemplo", stringResource(R.string.pm_ej_actual_qm)) { onEjemplo() }) + EjemploAplicacionesNombrado.entries.map { ej -> EjemploUi(stringResource(ej.nombre), "ai_ej_${ej.name.lowercase()}", stringResource(ej.queMuestra)) { onEjemploDe(ej) } },
        formulario = {
            TituloParte(ParteFormulario.METODO)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("ai_operaciones")) {
                for (op in OperacionIntegral.entries) opcion(e.operacion == op, op.nombreRes(), "ai_op_${op.name.lowercase()}") { onEntrada(e.copy(operacion = op)) }
            }
            Text(stringResource(e.operacion.ayudaRes()), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("ai_ayuda"))
            TituloParte(ParteFormulario.PROBLEMA)
            if (e.admiteCurvas) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("ai_curvas")) {
                    for (c in TipoCurva.entries) opcion(e.curva == c, c.nombreRes(), "ai_curva_${c.name.lowercase()}") { onEntrada(e.copy(curva = c)) }
                }
            }
            if (e.operacion == OperacionIntegral.VOLUMEN) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("ai_metodos")) {
                    opcion(e.metodo == MetodoVolumen.DISCOS, R.string.ai_discos, "ai_discos") { onEntrada(e.copy(metodo = MetodoVolumen.DISCOS)) }
                    opcion(e.metodo == MetodoVolumen.CAPAS, R.string.ai_capas, "ai_capas") { onEntrada(e.copy(metodo = MetodoVolumen.CAPAS)) }
                }
            }
            for (k in e.campos()) {
                val etiqueta = when {
                    k == CampoAplicacion.C -> if (e.metodo == MetodoVolumen.DISCOS) R.string.ai_campo_c_horizontal else R.string.ai_campo_c_vertical
                    k == CampoAplicacion.G && e.operacion == OperacionIntegral.VOLUMEN -> R.string.ai_campo_g_opcional
                    (k == CampoAplicacion.A || k == CampoAplicacion.B) && e.curvaEfectiva != TipoCurva.CARTESIANA -> if (k == CampoAplicacion.A) R.string.ai_campo_ta else R.string.ai_campo_tb
                    else -> k.nombre
                }
                CampoTexto(
                    etiqueta = stringResource(etiqueta), valor = e.valor(k), etiquetaTest = "ai_${k.name.lowercase()}",
                    mensajeError = error?.takeIf { it.campo == k }?.let { textoDelError(it) }, etiquetaError = "ai_error_entrada",
                    alCambiar = { onEntrada(e.con(k, it)) },
                )
            }
            if (e.operacion == OperacionIntegral.RIEMANN) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("ai_tipos_riemann")) {
                    for (t in TipoRiemann.entries) opcion(e.riemann == t, t.nombreRes(), "ai_riemann_${t.name.lowercase()}") { onEntrada(e.copy(riemann = t)) }
                }
                Text(stringResource(R.string.ai_n, e.n), modifier = Modifier.testTag("ai_n_texto"))
                Slider(
                    value = e.n.toFloat(), onValueChange = { onN(it.roundToInt()) }, valueRange = 1f..MAX_N_DESLIZADOR.toFloat(), steps = MAX_N_DESLIZADOR - 2,
                    modifier = Modifier.fillMaxWidth().testTag("ai_n"),
                )
            }
        },
        resultado = {
            Resultado(estado.salida, guardar)

        },
    )
}

/** El deslizador llega a 100 subintervalos (más ya no se distinguen los rectángulos). */
const val MAX_N_DESLIZADOR = 100

@Composable
private fun textoDelError(e: SalidaAplicacion.ErrorEntrada): String {
    val motivo = when (val m = e.motivo) {
        Motivo.Falta -> stringResource(R.string.rz_falta)
        Motivo.NoEsNumero -> stringResource(R.string.rz_no_numero)
        Motivo.NoEsEntero -> stringResource(R.string.rz_no_entero)
        is Motivo.Texto -> m.mensaje
    }
    return stringResource(R.string.rz_error_campo, stringResource(e.campo.nombre), motivo)
}

private fun numero(v: Double): String = FormulaLegible.corto(v).conSeparador().replace('-', '−')

/** Un número con todas sus cifras (17 significativas), como los demás resultados. */
private fun completo(v: Double): String = v.toString().conSeparador().replace('-', '−')

@Composable
private fun Linea(texto: String, etiqueta: String) {
    SelectionContainer(Modifier.fillMaxWidth()) { Text(texto, style = EstiloNumerico, modifier = Modifier.testTag(etiqueta)) }
}

@Composable
private fun Resultado(s: SalidaAplicacion, guardar: AccionGuardar?) {
    when (s) {
        SalidaAplicacion.Nada, is SalidaAplicacion.ErrorEntrada -> return
        is SalidaAplicacion.Interrumpido -> SeccionResultado(stringResource(R.string.res_no_termino)) { Text(s.mensaje, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("ai_interrumpido")) }
        is SalidaAplicacion.Valor -> {
            SeccionResultado(stringResource(R.string.ai_resultado)) {
                Linea(s.planteamiento, "ai_planteamiento")
                val nombre = stringResource(when (s.operacion) { OperacionIntegral.VOLUMEN -> R.string.ai_volumen; OperacionIntegral.LONGITUD -> R.string.ai_longitud; else -> R.string.ai_area })
                Linea(stringResource(R.string.ai_valor, nombre, completo(s.valor)), "ai_valor")
                s.error?.let { Linea(stringResource(R.string.ai_error, numero(it)), "ai_error") }
                if (s.cortes.isNotEmpty()) Linea(stringResource(R.string.ai_cortes, s.cortes.joinToString("; ") { numero(it) }), "ai_cortes")
            }
            GraficaAplicacion(s.escena)
            s.solido?.let { solido -> SeccionResultado(stringResource(R.string.ai_solido)) { Solido(solido) } }
        }
        is SalidaAplicacion.Curvatura -> {
            SeccionResultado(stringResource(R.string.ai_resultado)) {
                Linea(stringResource(R.string.ai_punto, numero(s.c.x), numero(s.c.y)), "ai_punto")
                Linea(stringResource(R.string.ai_kappa, completo(s.c.kappa)), "ai_kappa")
                if (s.c.radio.isFinite()) {
                    Linea(stringResource(R.string.ai_radio, completo(s.c.radio)), "ai_radio")
                    Linea(stringResource(R.string.ai_centro, numero(s.c.centroX), numero(s.c.centroY)), "ai_centro")
                } else {
                    Text(stringResource(R.string.ai_recta), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("ai_recta"))
                }
            }
            GraficaAplicacion(s.escena)
        }
        is SalidaAplicacion.Centroide -> {
            SeccionResultado(stringResource(R.string.ai_resultado)) {
                Linea(s.planteamiento, "ai_planteamiento")
                Linea(stringResource(R.string.ai_valor, stringResource(R.string.ai_area), completo(s.c.area)), "ai_area")
                Linea(stringResource(R.string.ai_centro, completo(s.c.x), completo(s.c.y)), "ai_centroide")
            }
            GraficaAplicacion(s.escena)
        }
        is SalidaAplicacion.Riemann -> {
            SeccionResultado(stringResource(R.string.ai_resultado)) {
                Linea(stringResource(R.string.ai_suma, stringResource(s.tipo.nombreRes()), s.n, completo(s.suma)), "ai_suma")
                Linea(stringResource(R.string.ai_exacta, completo(s.exacta)), "ai_exacta")
                Linea(stringResource(R.string.ai_diferencia, numero(s.suma - s.exacta)), "ai_diferencia")
            }
            GraficaAplicacion(s.escena)
        }
    }
    // rft 3: las mismas acciones que los demás módulos (Guardar, Copiar, Informe PDF y CSV)
    if (s !is SalidaAplicacion.Interrumpido) resumenDe(s)?.let { AccionesResultado(it, "_ai", guardar, InterpreteAplicaciones.comoValor(s)) }
}

/** rft 3: el resultado de Aplicaciones de la integral como datos, para Copiar y el informe PDF (con su gráfica). */
@Composable
private fun resumenDe(s: SalidaAplicacion): ResumenResultado? {
    val (frases, escena) = when (s) {
        is SalidaAplicacion.Valor -> {
            val nombre = stringResource(when (s.operacion) { OperacionIntegral.VOLUMEN -> R.string.ai_volumen; OperacionIntegral.LONGITUD -> R.string.ai_longitud; else -> R.string.ai_area })
            listOfNotNull(
                s.planteamiento, stringResource(R.string.ai_valor, nombre, completo(s.valor)),
                s.error?.let { stringResource(R.string.ai_error, numero(it)) },
                if (s.cortes.isNotEmpty()) stringResource(R.string.ai_cortes, s.cortes.joinToString("; ") { numero(it) }) else null,
            ) to s.escena
        }
        is SalidaAplicacion.Curvatura -> listOfNotNull(
            stringResource(R.string.ai_punto, numero(s.c.x), numero(s.c.y)), stringResource(R.string.ai_kappa, completo(s.c.kappa)),
            if (s.c.radio.isFinite()) stringResource(R.string.ai_radio, completo(s.c.radio)) else stringResource(R.string.ai_recta),
            if (s.c.radio.isFinite()) stringResource(R.string.ai_centro, numero(s.c.centroX), numero(s.c.centroY)) else null,
        ) to s.escena
        is SalidaAplicacion.Centroide -> listOf(
            s.planteamiento, stringResource(R.string.ai_valor, stringResource(R.string.ai_area), completo(s.c.area)), stringResource(R.string.ai_centro, completo(s.c.x), completo(s.c.y)),
        ) to s.escena
        is SalidaAplicacion.Riemann -> listOf(
            stringResource(R.string.ai_suma, stringResource(s.tipo.nombreRes()), s.n, completo(s.suma)), stringResource(R.string.ai_exacta, completo(s.exacta)),
            stringResource(R.string.ai_diferencia, numero(s.suma - s.exacta)),
        ) to s.escena
        else -> return null
    }
    return ResumenResultado(
        stringResource(R.string.mod_aplicaciones_integral), lineas = paresDeFrases(frases, stringResource(R.string.ai_resultado)),
        graficas = listOf(stringResource(R.string.ai_grafica) to escena),
    )
}

/** El sólido: arrastrar gira, pellizcar acerca y un doble toque vuelve a la vista inicial (como en Gráficos 3D). */
@Composable
private fun Solido(solido: SolidoRevolucion) {
    val temaGrafico = es.rafael.calcnumerica.nativa.ui.graficos.temaGraficoActual()
    var camara by remember { mutableStateOf(Camara.Inicial) }
    val actual by rememberUpdatedState(camara)
    val formato = remember { { v: Double -> numero(v) } }
    val descripcion = stringResource(R.string.ai_solido_descripcion)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val lado = minOf(maxWidth, 420.dp)
        Canvas(
            Modifier.fillMaxWidth().height(lado).testTag("ai_solido")
                .semantics { contentDescription = descripcion }
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        camara = actual.conGiro(-pan.x / size.width * PI, pan.y / size.height * PI).let { if (zoom != 1f) it.conZoom(zoom.toDouble()) else it }
                    }
                }
                .pointerInput(Unit) { detectTapGestures(onDoubleTap = { camara = Camara.Inicial }) },
        ) {
            val f = solido.fotograma(camara)
            drawIntoCanvas { RenderizadorTresD.dibujar(it.nativeCanvas, f, null, size.width, size.height, density, temaGrafico, formato) }
        }
    }
}

/** La gráfica del resultado, con el aspecto del carrusel común (corrección tras la 30E: igual en todos los módulos). */
@Composable
private fun GraficaAplicacion(escena: es.rafael.calcnumerica.core.plot.PlotScene) {
    CarruselGraficas(listOf(GraficaResultado(stringResource(R.string.ai_grafica), "ai_grafica") { alto ->
        LinePlot(escena, stringResource(R.string.rz_grafica_descripcion, stringResource(R.string.ai_grafica)), Modifier.testTag("ai_grafica"), alto = alto)
    }), "_ai")
}
