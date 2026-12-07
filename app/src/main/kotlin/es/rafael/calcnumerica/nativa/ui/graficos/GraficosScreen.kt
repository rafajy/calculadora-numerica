package es.rafael.calcnumerica.nativa.ui.graficos

import es.rafael.calcnumerica.nativa.plataforma.DespachadorES
import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.plataforma.toDoubleOrNull
import es.rafael.calcnumerica.core.formato.formatearRaiz
import es.rafael.calcnumerica.nativa.ui.componentes.SeccionResultado
import es.rafael.calcnumerica.nativa.ui.conSeparador
import es.rafael.calcnumerica.nativa.ui.Formularios
import es.rafael.calcnumerica.nativa.ui.RecordarFormulario
import es.rafael.calcnumerica.core.common.Nivel
import es.rafael.calcnumerica.nativa.ui.conNivel
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ColumnScope
import es.rafael.calcnumerica.nativa.ui.componentes.EjemploUi
import es.rafael.calcnumerica.nativa.ui.componentes.PantallaModulo
import es.rafael.calcnumerica.nativa.ui.componentes.resumenDe
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import es.rafael.calcnumerica.nativa.ui.componentes.RejillaModos
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import kotlinx.coroutines.delay
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import es.rafael.calcnumerica.core.csv.CsvEscritor
import es.rafael.calcnumerica.nativa.plataforma.ArchivoNoLegible
import es.rafael.calcnumerica.nativa.plataforma.Documentos
import es.rafael.calcnumerica.nativa.plataforma.rememberCrearDocumento
import es.rafael.calcnumerica.nativa.ui.componentes.AccionGuardar
import es.rafael.calcnumerica.nativa.ui.csv.DialogoExportarCsv
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import es.rafael.calcnumerica.core.plot.Graficos2D
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.ui.aTexto
import es.rafael.calcnumerica.nativa.ui.componentes.CampoTexto
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
import es.rafael.calcnumerica.nativa.ui.theme.EstiloNumerico
import es.rafael.calcnumerica.nativa.ui.viewModelConSesion
import androidx.compose.ui.res.pluralStringResource

/** Módulo Gráficos 2D (SPEC §8). */
@Composable
fun GraficosScreen(onVolver: () -> Unit, viewModel: GraficosViewModel = viewModelConSesion { GraficosViewModel(it) }) {
    val estado by viewModel.estado.collectAsState()
    RecordarFormulario(estado.entrada, Formularios.GRAFICOS, viewModel, viewModel::cambiar) // vuelve tras un cierre de la app en segundo plano
    LaunchedEffect(Unit) { viewModel.recibirApertura() } // fase 28G: lo que otro módulo dejó con «Abrir en…»
    val resolver = LocalContext.current.contentResolver
    val ambito = rememberCoroutineScope()
    val sinDatos = stringResource(R.string.gr_exportar_sin_datos)
    val guardado = stringResource(R.string.gr_exportado)
    var mensaje by remember { mutableStateOf<String?>(null) }
    var exportandoCsv by remember { mutableStateOf(false) }
    var pendiente by remember { mutableStateOf<ByteArray?>(null) }
    val escribir: (android.net.Uri?) -> Unit = { uri ->
        val bytes = pendiente
        pendiente = null
        if (uri != null && bytes != null) {
            ambito.launch {
                mensaje = try {
                    withContext(DespachadorES) { Documentos.escribirBytes(resolver, uri, bytes) }
                    guardado
                } catch (e: ArchivoNoLegible) {
                    e.message
                }
            }
        }
    }
    val crearPng = rememberCrearDocumento("image/png", escribir)
    val crearCsv = rememberCrearDocumento("text/csv", escribir)
    GraficosContenido(
        estado = estado,
        onEntrada = viewModel::cambiar,
        onGraficar = viewModel::graficar,
        onEjemplo = viewModel::ejemplo,
        onAjustar = viewModel::ajustar,
        onIgualar = viewModel::igualarEjes,
        onTransformar = viewModel::transformar,
        onTocar = viewModel::tocar,
        onTamano = viewModel::fijarTamano,
        onParametro = viewModel::cambiarParametro,
        onRango = viewModel::cambiarRango,
        onVolver = onVolver,
        acciones = AccionesGraficos(
            onExplorar = viewModel::explorar,
            onExportarPng = {
                mensaje = null
                // el PNG se dibuja y se codifica fuera del hilo de la interfaz con la escena de este momento (marcadores incluidos)
                val escena = estado.escena()
                ambito.launch {
                    pendiente = withContext(Dispatchers.Default) { ExportarPng.bytes(escena) }
                    crearPng("grafico.png")
                }
            },
            onExportarCsv = {
                mensaje = null
                if (viewModel.tablaDeCurvas() == null) mensaje = sinDatos else exportandoCsv = true
            },
            guardar = AccionGuardar(viewModel::nombreSugerido, viewModel::guardarComoVariable),
            mensajeExportar = mensaje,
        ),
    )
    if (exportandoCsv) {
        DialogoExportarCsv(
            onExportar = { opciones, bom ->
                val csv = viewModel.tablaDeCurvas()?.let { CsvEscritor.deValor(it, opciones, bom) }
                if (csv != null) {
                    pendiente = csv.encodeToByteArray()
                    crearCsv("grafico.csv")
                }
            },
            onCerrar = { exportandoCsv = false },
        )
    }
}

/**
 * La pantalla de Gráficos 2D con el armazón común de los módulos ([PantallaModulo]; hallado en el móvil tras los lotes 5 y 6: era la única con
 * cabecera y botones propios y un solo ejemplo). El formulario (modos, expresiones e intervalo) con «Graficar» y los ejemplos ([EjemploGrafico])
 * debajo; el lienzo, los deslizadores, el explorador y la exportación son el resultado: al dibujar, el formulario se pliega en su resumen y el
 * lienzo queda arriba. Al llegar con una gráfica pedida desde otro módulo, entra ya plegado.
 */
@Composable
fun GraficosContenido(
    estado: EstadoGraficos,
    onEntrada: (EntradaGraficos) -> Unit,
    onGraficar: () -> Unit,
    onEjemplo: (EjemploGrafico) -> Unit,
    onAjustar: () -> Unit,
    onIgualar: () -> Unit,
    onTransformar: (fx: Double, fy: Double, factor: Double, dx: Double, dy: Double) -> Unit,
    onTocar: (fx: Double, fy: Double, ancho: Float, alto: Float, radio: Float) -> Unit,
    onTamano: (Int, Int) -> Unit,
    onParametro: (String, Double) -> Unit,
    onRango: (String, Double, Double) -> Unit,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier,
    acciones: AccionesGraficos = AccionesGraficos(),
) {
    val e = estado.entrada
    val intermedio = conNivel(Nivel.INTERMEDIO)
    val ejemplos = EjemploGrafico.entries.filter { it.modo == ModoGrafico.CARTESIANAS || intermedio }
    val modo = stringResource(e.modo.nombre)
    val resumen = when (e.modo) {
        ModoGrafico.PARAMETRICAS -> resumenDe(modo, e.xt, e.yt)
        ModoGrafico.CONTORNO -> resumenDe(modo, e.curvas.firstOrNull())
        else -> resumenDe(modo, *e.curvas.toTypedArray())
    }
    BoxWithConstraints(modifier.fillMaxSize()) {
        // el lienzo, del 62 % del alto que deja la cabecera (entre 240 y 560 dp): con el formulario plegado cabe entero con sus botones de zoom
        val altoGrafico = ((maxHeight - 64.dp) * 0.62f).coerceIn(240.dp, 560.dp)
        PantallaModulo(
            titulo = stringResource(R.string.gr_titulo), etiquetaPantalla = "pantalla_graficos", prefijo = "grafico", textoCalcular = stringResource(R.string.gr_graficar),
            onVolver = onVolver, onCalcular = onGraficar, calculando = false, onCancelar = {},
            resumen = resumen, claveResultado = estado.dibujo, abrirFormulario = estado.error != null,
            etiquetaCalcular = "grafico_graficar", textoCabecera = stringResource(R.string.gr_graficar),
            ejemplos = ejemplos.map { ej -> EjemploUi(stringResource(ej.nombre), ej.etiqueta, stringResource(ej.queMuestra)) { onEjemplo(ej) } },
            plegadoAlEntrar = remember { estado.dibujo != null },
            formulario = { FormularioGrafico(estado, onEntrada) },
            resultado = {
                // tras probar los ejemplos: la gráfica (con su lectura y el zoom), en su recuadro con título (antes, la lectura suelta)
                SeccionResultado(stringResource(R.string.gr_seccion_grafica), Modifier.testTag("seccion_grafica")) {
                    PanelGrafico(estado, onAjustar, onIgualar, onTransformar, onTocar, onTamano, Modifier.fillMaxWidth().height(altoGrafico))
                }
                ResultadoGrafico(estado, onEntrada, onGraficar, onParametro, onRango, acciones)
            },
        )
    }
}

/** El lienzo con sus gestos, la lectura de coordenadas y los botones de zoom. */
@Composable
private fun PanelGrafico(
    estado: EstadoGraficos,
    onAjustar: () -> Unit,
    onIgualar: () -> Unit,
    onTransformar: (Double, Double, Double, Double, Double) -> Unit,
    onTocar: (Double, Double, Float, Float, Float) -> Unit,
    onTamano: (Int, Int) -> Unit,
    modifier: Modifier,
) {
    val temaGrafico = es.rafael.calcnumerica.nativa.ui.graficos.temaGraficoActual()
    val actual by rememberUpdatedState(estado)
    var ancho by remember { mutableFloatStateOf(0f) }
    var alto by remember { mutableFloatStateOf(0f) }
    val densidad = androidx.compose.ui.platform.LocalDensity.current.density
    val descripcionGrafico = stringResource(R.string.gr_descripcion)
    val v = estado.vista
    val descripcionVista = stringResource(R.string.gr_vista_descripcion, v.xMin.aTexto4(), v.xMax.aTexto4(), v.yMin.aTexto4(), v.yMax.aTexto4())
    val zoomMas = { onTransformar(0.5, 0.5, 1.5, 0.0, 0.0) }
    val zoomMenos = { onTransformar(0.5, 0.5, 1 / 1.5, 0.0, 0.0) }

    /** La zona de dibujo con la escena VIGENTE (las marcas de los ejes cambian su ancho). */
    fun zona() = RenderizadorEscena.zonaDeDibujo(actual.escena(), ancho, alto, densidad)

    Column(modifier) {
        Canvas(
            Modifier.weight(1f).fillMaxWidth()
                .testTag("grafico_lienzo")
                .onSizeChanged { ancho = it.width.toFloat(); alto = it.height.toFloat() }
                .semantics {
                    contentDescription = descripcionGrafico
                    stateDescription = descripcionVista
                }
                .pointerInput(Unit) {
                    detectTransformGestures { centro, pan, zoom, _ ->
                        val z = zona() ?: return@detectTransformGestures
                        val fx = ((centro.x - z.left) / z.width()).toDouble().coerceIn(0.0, 1.0)
                        val fy = (1.0 - (centro.y - z.top) / z.height()).coerceIn(0.0, 1.0)
                        // el contenido sigue al dedo: la vista se mueve al revés; en pantalla la y crece hacia abajo
                        onTransformar(fx, fy, zoom.toDouble(), (-pan.x / z.width()).toDouble(), (pan.y / z.height()).toDouble())
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { p ->
                            val z = zona() ?: return@detectTapGestures
                            if (p.x in z.left..z.right && p.y in z.top..z.bottom) {
                                onTocar(((p.x - z.left) / z.width()).toDouble(), (1.0 - (p.y - z.top) / z.height()), z.width(), z.height(), 24f * densidad)
                            }
                        },
                        onDoubleTap = { onAjustar() },
                    )
                },
        ) {
            drawIntoCanvas { RenderizadorEscena.dibujar(it.nativeCanvas, estado.escena(), size.width, size.height, density, temaGrafico) }
        }
        LaunchedEffectTamano(estado.vista, ancho, alto, densidad, ::zona, onTamano)
        val lectura = estado.lectura
        Text(
            when {
                lectura == null -> stringResource(R.string.gr_ayuda_toque)
                lectura.enCurva -> stringResource(R.string.gr_lectura_curva, lectura.x.aTexto4(), lectura.y.aTexto4(), lectura.curva + 1)
                else -> stringResource(R.string.gr_lectura_punto, lectura.x.aTexto4(), lectura.y.aTexto4())
            },
            style = if (lectura == null) MaterialTheme.typography.bodySmall else EstiloNumerico.copy(fontSize = 13.sp),
            color = if (lectura == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp).testTag("grafico_lectura"),
        )
        val acercar = stringResource(R.string.gr_acercar)
        val alejar = stringResource(R.string.gr_alejar)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            OutlinedButton(onClick = zoomMas, modifier = Modifier.weight(1f).testTag("grafico_zoom_mas").semantics { contentDescription = acercar }) { Text(stringResource(R.string.gr_zoom_mas), fontSize = 14.sp) }
            OutlinedButton(onClick = zoomMenos, modifier = Modifier.weight(1f).testTag("grafico_zoom_menos").semantics { contentDescription = alejar }) { Text(stringResource(R.string.gr_zoom_menos), fontSize = 14.sp) }
            OutlinedButton(onClick = { zona()?.let { onTamano(it.width().toInt(), it.height().toInt()) }; onAjustar() }, modifier = Modifier.weight(2f).testTag("grafico_ajustar")) { Text(stringResource(R.string.gr_ajustar), fontSize = 12.sp, maxLines = 1) }
            OutlinedButton(onClick = { zona()?.let { onTamano(it.width().toInt(), it.height().toInt()) }; onIgualar() }, modifier = Modifier.weight(1.4f).testTag("grafico_igualar")) { Text(stringResource(R.string.gr_igualar), fontSize = 12.sp, maxLines = 1) }
        }
    }
}

/** Avisa al ViewModel del tamaño de la zona de dibujo (para el 1:1 y la resolución de las mallas). */
@Composable
private fun LaunchedEffectTamano(vista: Any, ancho: Float, alto: Float, densidad: Float, zona: () -> android.graphics.RectF?, onTamano: (Int, Int) -> Unit) {
    androidx.compose.runtime.LaunchedEffect(ancho, alto, densidad) {
        zona()?.let { onTamano(it.width().toInt(), it.height().toInt()) }
    }
}

/** Un número con 4 cifras significativas para la lectura (coma decimal). */
internal fun Double.aTexto4(): String {
    if (this == 0.0) return "0"
    val t = java.math.BigDecimal(this).round(java.math.MathContext(4)).stripTrailingZeros()
    val a = kotlin.math.abs(this)
    val s = if (a >= 1e6 || a < 1e-4) "%.3e".formatearRaiz(this) else t.toPlainString()
    return s.conSeparador()
}

@OptIn(ExperimentalLayoutApi::class)
/** El formulario de Gráficos 2D: los modos (en rejilla, A-027), las expresiones del modo, el intervalo de dibujo y los deslizadores forzados. */
@Composable
private fun ColumnScope.FormularioGrafico(estado: EstadoGraficos, onEntrada: (EntradaGraficos) -> Unit) {
    val e = estado.entrada
    val error = estado.error
    @Composable
    fun motivo(m: Motivo): String = when (m) {
        Motivo.Falta -> stringResource(R.string.rz_falta)
        Motivo.NoEsNumero -> stringResource(R.string.rz_no_numero)
        Motivo.NoEsEntero -> stringResource(R.string.rz_no_entero)
        is Motivo.Texto -> m.mensaje
    }
    @Composable
    fun campo(etiqueta: String, valor: String, tag: String, culpable: CampoGrafico, indice: Int = 0, mod: Modifier = Modifier, alCambiar: (String) -> Unit) {
        CampoTexto(
            etiqueta = etiqueta, valor = valor, etiquetaTest = tag, modifier = mod,
            mensajeError = error?.takeIf { it.campo == culpable && it.indice == indice }?.let { motivo(it.motivo) }, etiquetaError = "gr_error_$tag", alCambiar = alCambiar,
        )
    }
    run { // (un bloque: los campos van en la columna del armazón)
        // nivel Simple: solo cartesianas (las demás son «Gráficos avanzados», Intermedio). Propuestas de A (A-027): los modos en una rejilla de 48 dp
        val modos = ModoGrafico.entries.filter { it == ModoGrafico.CARTESIANAS || conNivel(Nivel.INTERMEDIO) }
        RejillaModos(modos.size, "grafico_modos") { k, mod ->
            val m = modos[k]
            FilterChip(
                selected = e.modo == m,
                onClick = { onEntrada(e.copy(modo = m)) },
                label = { Text(stringResource(m.nombre), fontSize = 12.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.fillMaxWidth()) },
                modifier = mod.testTag("grafico_modo_${m.name}"),
            )
        }
        when (e.modo) {
            ModoGrafico.CARTESIANAS, ModoGrafico.INECUACIONES, ModoGrafico.DATOS -> {
                if (e.modo == ModoGrafico.DATOS) {
                    FilterChip(selected = e.dispersion, onClick = { onEntrada(e.copy(dispersion = !e.dispersion)) }, label = { Text(stringResource(R.string.gr_dispersion), fontSize = 12.sp) }, modifier = Modifier.testTag("grafico_dispersion"))
                    Text(stringResource(if (e.dispersion) R.string.gr_datos_ayuda_dispersion else R.string.gr_datos_ayuda_cajas), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                val (unaRes, variasRes) = when (e.modo) {
                    ModoGrafico.INECUACIONES -> R.string.gr_campo_inecuacion to R.string.gr_campo_inecuacion_n
                    ModoGrafico.DATOS -> R.string.gr_campo_serie to R.string.gr_campo_serie_n
                    else -> R.string.gr_campo_curva to R.string.gr_campo_curva_n
                }
                e.curvas.forEachIndexed { i, texto ->
                    Row(verticalAlignment = androidx.compose.ui.Alignment.Top, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(Modifier.padding(top = 22.dp).size(12.dp).background(Color(Graficos2D.color(i))))
                        campo(
                            if (e.curvas.size == 1) stringResource(unaRes) else stringResource(variasRes, i + 1),
                            texto, "grafico_curva_$i", CampoGrafico.CURVA, i, Modifier.weight(1f),
                        ) { nuevo -> onEntrada(e.copy(curvas = e.curvas.toMutableList().also { it[i] = nuevo })) }
                        if (e.curvas.size > 1) {
                            TextButton(onClick = { onEntrada(e.copy(curvas = e.curvas.toMutableList().also { it.removeAt(i) })) }, modifier = Modifier.padding(top = 6.dp).testTag("grafico_quitar_$i")) {
                                Text(stringResource(R.string.gr_quitar_curva), fontSize = 14.sp)
                            }
                        }
                    }
                }
                if (e.curvas.size < EntradaGraficos.MAX_CURVAS) {
                    OutlinedButton(onClick = { onEntrada(e.copy(curvas = e.curvas + "")) }, modifier = Modifier.fillMaxWidth().testTag("grafico_anadir_curva")) { Text(stringResource(R.string.gr_anadir_curva)) }
                }
            }
            ModoGrafico.PARAMETRICAS -> {
                campo(stringResource(R.string.gr_campo_xt), e.xt, "grafico_xt", CampoGrafico.XT) { onEntrada(e.copy(xt = it)) }
                campo(stringResource(R.string.gr_campo_yt), e.yt, "grafico_yt", CampoGrafico.YT) { onEntrada(e.copy(yt = it)) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    campo(stringResource(R.string.gr_campo_tmin), e.tMin, "grafico_tmin", CampoGrafico.T_MIN, mod = Modifier.weight(1f)) { onEntrada(e.copy(tMin = it)) }
                    campo(stringResource(R.string.gr_campo_tmax), e.tMax, "grafico_tmax", CampoGrafico.T_MAX, mod = Modifier.weight(1f)) { onEntrada(e.copy(tMax = it)) }
                }
            }
            ModoGrafico.POLARES -> {
                campo(stringResource(R.string.gr_campo_polar), e.curvas.firstOrNull().orEmpty(), "grafico_curva_0", CampoGrafico.CURVA) { onEntrada(e.copy(curvas = listOf(it))) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    campo(stringResource(R.string.gr_campo_tmin), e.tMin, "grafico_tmin", CampoGrafico.T_MIN, mod = Modifier.weight(1f)) { onEntrada(e.copy(tMin = it)) }
                    campo(stringResource(R.string.gr_campo_tmax), e.tMax, "grafico_tmax", CampoGrafico.T_MAX, mod = Modifier.weight(1f)) { onEntrada(e.copy(tMax = it)) }
                }
            }
            ModoGrafico.IMPLICITAS -> campo(stringResource(R.string.gr_campo_implicita), e.curvas.firstOrNull().orEmpty(), "grafico_curva_0", CampoGrafico.CURVA) { onEntrada(e.copy(curvas = listOf(it))) }
            ModoGrafico.CONTORNO -> {
                campo(stringResource(R.string.gr_campo_contorno), e.curvas.firstOrNull().orEmpty(), "grafico_curva_0", CampoGrafico.CURVA) { onEntrada(e.copy(curvas = listOf(it))) }
                campo(stringResource(R.string.gr_campo_niveles), e.niveles, "grafico_niveles", CampoGrafico.NIVELES) { onEntrada(e.copy(niveles = it)) }
            }
        }
        // fase 20F: el intervalo de dibujo (en paramétricas y polares manda el de t)
        if (e.modo == ModoGrafico.CARTESIANAS || e.modo == ModoGrafico.IMPLICITAS || e.modo == ModoGrafico.CONTORNO || e.modo == ModoGrafico.INECUACIONES) {
            Text(stringResource(R.string.gr_intervalo_ayuda), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.testTag("grafico_intervalo_ayuda"))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                campo(stringResource(R.string.gr_campo_xdesde), e.xDesde, "grafico_xdesde", CampoGrafico.X_DESDE, mod = Modifier.weight(1f)) { onEntrada(e.copy(xDesde = it)) }
                campo(stringResource(R.string.gr_campo_xhasta), e.xHasta, "grafico_xhasta", CampoGrafico.X_HASTA, mod = Modifier.weight(1f)) { onEntrada(e.copy(xHasta = it)) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                campo(stringResource(R.string.gr_campo_ydesde), e.yDesde, "grafico_ydesde", CampoGrafico.Y_DESDE, mod = Modifier.weight(1f)) { onEntrada(e.copy(yDesde = it)) }
                campo(stringResource(R.string.gr_campo_yhasta), e.yHasta, "grafico_yhasta", CampoGrafico.Y_HASTA, mod = Modifier.weight(1f)) { onEntrada(e.copy(yHasta = it)) }
            }
        }
        campo(stringResource(R.string.gr_campo_deslizar), e.deslizar, "grafico_deslizar", CampoGrafico.PARAMETROS) { onEntrada(e.copy(deslizar = it)) }
    }
}

/**
 * Lo que acompaña al lienzo en el resultado de Gráficos 2D: el progreso del muestreo, los avisos, las variables que tapan un parámetro, los
 * deslizadores, el explorador (con una gráfica) y la exportación.
 */
@Composable
private fun ResultadoGrafico(
    estado: EstadoGraficos,
    onEntrada: (EntradaGraficos) -> Unit,
    onGraficar: () -> Unit,
    onParametro: (String, Double) -> Unit,
    onRango: (String, Double, Double) -> Unit,
    acciones: AccionesGraficos,
) {
    val e = estado.entrada
    Column(Modifier.fillMaxWidth().testTag("grafico_controles"), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        // el espacio de la barra está siempre reservado: que aparezca y desaparezca no mueve los controles
        Box(Modifier.fillMaxWidth().height(4.dp)) { if (estado.trabajando) LinearProgressIndicator(Modifier.fillMaxWidth().testTag("grafico_progreso")) }
        val aviso = estado.aviso?.let { stringResource(it) } ?: estado.avisoTexto
        if (aviso != null) SeccionResultado(stringResource(R.string.res_aviso_titulo)) {
            Text(aviso, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("grafico_aviso"))
        }
        // auditoría 2026-11-29, CAMBIO-01: variables del proyecto que tapan un parámetro de la curva, con un botón que las convierte en deslizadores
        if (estado.tapados.isNotEmpty()) {
            val lista = estado.tapados.joinToString(", ") { "«$it»" }
            SeccionResultado(stringResource(R.string.res_aviso_titulo), Modifier.testTag("grafico_tapados")) {
                Text(pluralStringResource(R.plurals.gr_tapados, estado.tapados.size, estado.tapados.size, lista), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                TextButton(
                    onClick = {
                        val forzados = e.deslizar.split(',', ';', ' ').map { it.trim() }.filter { it.isNotEmpty() }
                        onEntrada(e.copy(deslizar = (forzados + estado.tapados).distinct().joinToString(", ")))
                        onGraficar()
                    },
                    modifier = Modifier.testTag("grafico_tapados_convertir"),
                ) { Text(stringResource(R.string.gr_tapados_convertir)) }
            }
        }
        if (estado.deslizadores.isNotEmpty()) SeccionResultado(stringResource(R.string.gr_parametros), Modifier.testTag("seccion_parametros")) {
            for (d in estado.deslizadores) FilaDeslizador(d, onParametro, onRango)
        }
        if (estado.hayGrafico) ExploradorPanel(estado, onEntrada, acciones)
        ExportarFila(estado, acciones)
    }
}

/** Un deslizador de un parámetro libre, con su rango editable. */
@Composable
internal fun FilaDeslizador(d: Deslizador, onParametro: (String, Double) -> Unit, onRango: (String, Double, Double) -> Unit) {
    var textoMin by remember(d.nombre, d.min) { mutableStateOf(d.min.aTexto()) }
    var textoMax by remember(d.nombre, d.max) { mutableStateOf(d.max.aTexto()) }
    fun numero(t: String) = t.replace(',', '.').trim().toDoubleOrNull()
    // fase 27H: ▶ recorre el rango del deslizador en 60 pasos (animación del parámetro, al ritmo del reproductor de la 24)
    var animando by remember(d.nombre) { mutableStateOf(false) }
    val actual by rememberUpdatedState(d)
    val alCambiar by rememberUpdatedState(onParametro)
    LaunchedEffect(animando) {
        if (animando) {
            val (a, b) = actual.min to actual.max
            for (k in 0..60) { alCambiar(actual.nombre, a + (b - a) * k / 60); delay(90) }
            animando = false
        }
    }
    Column(Modifier.fillMaxWidth().testTag("grafico_param_${d.nombre}")) {
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.gr_parametro_valor, d.nombre, d.valor.aTexto4()), style = EstiloNumerico.copy(fontSize = 14.sp), modifier = Modifier.weight(1f).testTag("grafico_param_valor_${d.nombre}"))
            TextButton(onClick = { animando = !animando }, modifier = Modifier.testTag("grafico_animar_${d.nombre}")) { Text(stringResource(if (animando) R.string.rep_pausa else R.string.rep_reproducir), maxLines = 1) }
        }
        Slider(
            value = d.valor.toFloat().coerceIn(d.min.toFloat(), d.max.toFloat()),
            onValueChange = { onParametro(d.nombre, it.toDouble()) },
            valueRange = d.min.toFloat()..d.max.toFloat(),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).testTag("grafico_deslizador_${d.nombre}"), // el pulgar sobresale de la pista
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CampoTexto(
                etiqueta = stringResource(R.string.gr_rango_min), valor = textoMin, etiquetaTest = "grafico_rango_min_${d.nombre}", modifier = Modifier.weight(1f),
            ) { t ->
                textoMin = t
                val v = numero(t)
                if (v != null) onRango(d.nombre, v, d.max)
            }
            CampoTexto(
                etiqueta = stringResource(R.string.gr_rango_max), valor = textoMax, etiquetaTest = "grafico_rango_max_${d.nombre}", modifier = Modifier.weight(1f),
            ) { t ->
                textoMax = t
                val v = numero(t)
                if (v != null) onRango(d.nombre, d.min, v)
            }
        }
    }
}
