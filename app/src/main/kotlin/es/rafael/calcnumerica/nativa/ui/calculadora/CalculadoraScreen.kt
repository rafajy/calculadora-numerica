package es.rafael.calcnumerica.nativa.ui.calculadora

import java.lang.Math
import es.rafael.calcnumerica.nativa.ui.recorrido.objetivoRecorrido
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import es.rafael.calcnumerica.nativa.ui.conCifras
import es.rafael.calcnumerica.nativa.ui.nombreRes
import es.rafael.calcnumerica.nativa.ui.teclado.PaletaFunciones
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.IconToggleButton
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Box
import es.rafael.calcnumerica.nativa.ui.iconos.Iconos
import es.rafael.calcnumerica.nativa.ui.componentes.BotonBarra
import es.rafael.calcnumerica.nativa.ui.componentes.BarraApp
import es.rafael.calcnumerica.nativa.ui.componentes.MenuBarra
import es.rafael.calcnumerica.nativa.ui.EditorGuardado
import es.rafael.calcnumerica.nativa.ui.Formularios
import es.rafael.calcnumerica.nativa.ui.RecordarFormulario
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.ModoAngulo
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.datos.Reciente
import es.rafael.calcnumerica.nativa.ui.componentes.AccionGuardar
import es.rafael.calcnumerica.nativa.ui.componentes.DialogoGuardarVariable
import es.rafael.calcnumerica.nativa.ui.viewModelConSesion
import es.rafael.calcnumerica.nativa.ui.comoTexto
import es.rafael.calcnumerica.nativa.ui.agrupado
import es.rafael.calcnumerica.nativa.ui.unidadMostrada
import es.rafael.calcnumerica.nativa.ui.valorMostrado
import es.rafael.calcnumerica.nativa.ui.incertidumbreMostrada
import es.rafael.calcnumerica.nativa.ui.textoALaPosicionDe
import es.rafael.calcnumerica.nativa.ui.textoConIncertidumbre
import es.rafael.calcnumerica.nativa.ui.diagnostico.ErrorConPosicion
import es.rafael.calcnumerica.nativa.ui.diagnostico.SalidaExpresion
import es.rafael.calcnumerica.nativa.ui.diagnostico.posicionDelError
import es.rafael.calcnumerica.nativa.ui.exactoComoTexto
import es.rafael.calcnumerica.nativa.ui.teclado.AccionTecla
import es.rafael.calcnumerica.nativa.ui.teclado.FamiliaTeclas
import es.rafael.calcnumerica.nativa.ui.teclado.PerfilTeclado
import es.rafael.calcnumerica.nativa.ui.teclado.Teclado
import es.rafael.calcnumerica.nativa.ui.theme.EstiloNumerico

/** Lo que la calculadora puede pedir. Todo es opcional: las pruebas de diseño usan [Vacias]. */
class AccionesCalculadora(
    val onTecla: (AccionTecla) -> Unit = {},
    val onCursor: (Int) -> Unit = {},
    val onTexto: (String, Int) -> Unit = { _, _ -> },
    val onCalcular: () -> Unit = {},
    val onDeshacer: () -> Unit = {},
    val onRehacer: () -> Unit = {},
    val onFamilia: (FamiliaTeclas) -> Unit = {},
    val onPerfil: (PerfilTeclado) -> Unit = {},
    val onTecladoSistema: () -> Unit = {},
    val onModoAngulo: (ModoAngulo) -> Unit = {},
    val onModo: (ModoCalculadora) -> Unit = {},
    val onFavorita: (String) -> Unit = {},
    val onInsertarFavorita: (String) -> Unit = {},
    val onInsertarSesion: (Int) -> Unit = {},
    val onModulos: () -> Unit = {},
    /** «Guardar en variable» (salida simple, entradas del historial y recientes). */
    val guardar: AccionGuardar? = null,
    val onInsertarReciente: (Reciente) -> Unit = {},
    val onFijarReciente: (Long, Boolean) -> Unit = { _, _ -> },
    val onQuitarReciente: (Long) -> Unit = {},
    val onAjustes: () -> Unit = {},
    val onAyuda: () -> Unit = {},
    /** Fase 19G: «Comprobar con Monte Carlo» bajo un resultado con incertidumbre. */
    val onMonteCarlo: () -> Unit = {},
    /** Fase 25D: «¿Qué número es?» bajo un resultado real (abre el módulo con Ans). */
    val onQueNumero: (() -> Unit)? = null,
) {
    companion object {
        val Vacias = AccionesCalculadora()
    }
}

/** Pantalla principal (SPEC §2): la calculadora, con estado propio (ViewModel). */
@Composable
fun CalculadoraScreen(
    onModulos: () -> Unit,
    onAjustes: () -> Unit = {},
    onAyuda: () -> Unit = {},
    onQueNumero: (() -> Unit)? = null,
    viewModel: CalculadoraViewModel = viewModelConSesion { CalculadoraViewModel(it) },
) {
    val estado by viewModel.estado.collectAsState()
    // el editor vuelve tras un cierre de la app en segundo plano
    RecordarFormulario(EditorGuardado(estado.editor.texto, estado.editor.cursor, estado.modo == ModoCalculadora.HISTORIAL), Formularios.CALCULADORA, viewModel, viewModel::restaurarEditor)
    CalculadoraContenido(
        estado = estado,
        acciones = AccionesCalculadora(
            onTecla = viewModel::pulsar,
            onCursor = viewModel::colocarCursor,
            onTexto = viewModel::reemplazarTexto,
            onCalcular = viewModel::calcular,
            onMonteCarlo = viewModel::comprobarMonteCarlo,
            onDeshacer = viewModel::deshacer,
            onRehacer = viewModel::rehacer,
            onFamilia = viewModel::cambiarFamilia,
            onPerfil = viewModel::cambiarPerfil,
            onTecladoSistema = viewModel::alternarTecladoSistema,
            onModoAngulo = viewModel::cambiarModoAngulo,
            onModo = viewModel::cambiarModo,
            onFavorita = viewModel::alternarFavorita,
            onInsertarFavorita = viewModel::insertarFavorita,
            onInsertarSesion = viewModel::insertarResultadoSesion,
            onModulos = onModulos,
            guardar = AccionGuardar(viewModel::nombreSugerido, viewModel::guardarComoVariable),
            onInsertarReciente = viewModel::insertarReciente,
            onFijarReciente = viewModel::fijarReciente,
            onQuitarReciente = viewModel::quitarReciente,
            onAjustes = onAjustes,
            onAyuda = onAyuda,
            onQueNumero = onQueNumero,
        ),
        recientesPedidos = viewModel.recientesPedidos.collectAsState().value,
        onRecientesAbiertos = viewModel::recientesAbiertos,
    )
}

/** Por debajo de este alto (en vertical) la calculadora se desplaza: pantalla dividida, ventanas pequeñas. */
private val ALTO_MINIMO_VERTICAL = 600.dp


/** El alto de la zona de resultados cuando la calculadora se desplaza. */
private val ALTO_SALIDA_COMPACTA = 120.dp

/**
 * Contenido sin estado propio (se prueba con cualquier estado y tamaño). En vertical: cabecera, editor,
 * salida y teclado en una columna. En horizontal: dos paneles (editor y salida a la izquierda, teclado a la
 * derecha) para que las 7 filas de teclas quepan en 320 dp de alto.
 */
@Composable
fun CalculadoraContenido(
    estado: EstadoCalculadora,
    acciones: AccionesCalculadora,
    modifier: Modifier = Modifier,
    /** Fase 20A: otra pantalla pidió los recientes desde su menú ⋮; se abren y se avisa con [onRecientesAbiertos]. */
    recientesPedidos: Boolean = false,
    onRecientesAbiertos: () -> Unit = {},
) {
    var guardando by remember { mutableStateOf<Valor?>(null) }
    var recientesAbierto by remember { mutableStateOf(false) }
    LaunchedEffect(recientesPedidos) {
        if (recientesPedidos) {
            recientesAbierto = true
            onRecientesAbiertos()
        }
    }
    val abrirGuardar = { v: Valor -> if (acciones.guardar != null && v !is Valor.FuncionDefinida) guardando = v }
    Scaffold(modifier = modifier) { relleno ->
        BoxWithConstraints(Modifier.fillMaxSize().padding(relleno)) {
            val alto = maxHeight
            if (maxWidth > alto) {
                // en horizontal la barra va arriba a todo lo ancho (en medio panel sus botones no cabrían) y debajo los dos paneles
                Column(Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 4.dp)) {
                    Cabecera(acciones) { recientesAbierto = true }
                    Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            BarraDeAcciones(estado, acciones)
                            EditorExpresion(estado.editor, estado.tecladoSistema, acciones.onCursor, acciones.onTexto, acciones.onCalcular)
                            Pizarra(estado)
                            ZonaSalida(estado, acciones, Modifier.weight(1f), abrirGuardar)
                            BotonCalcular("boton_calcular_abajo", acciones.onCalcular)
                        }
                        TecladoDe(estado, acciones, Modifier.weight(1f).fillMaxHeight(), alturaFila = null)
                    }
                }
            } else if (alto < ALTO_MINIMO_VERTICAL) {
                // pantalla dividida u otra ventana baja: no caben las 7 filas, las pestañas y los dos «= Calcular»; todo va en una columna que se
                // desplaza, con las teclas de su tamaño normal (nada se recorta ni se encoge hasta no poder pulsarse)
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 4.dp).testTag("calculadora_desplazable"),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Cabecera(acciones) { recientesAbierto = true }
                    BarraDeAcciones(estado, acciones)
                    EditorExpresion(estado.editor, estado.tecladoSistema, acciones.onCursor, acciones.onTexto, acciones.onCalcular)
                    Pizarra(estado)
                    ZonaSalida(estado, acciones, Modifier.height(ALTO_SALIDA_COMPACTA), abrirGuardar)
                    TecladoDe(estado, acciones, Modifier, alturaFila = 36.dp)
                    BotonCalcular("boton_calcular_abajo", acciones.onCalcular)
                }
            } else {
                Column(Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Cabecera(acciones) { recientesAbierto = true }
                    BarraDeAcciones(estado, acciones)
                    EditorExpresion(estado.editor, estado.tecladoSistema, acciones.onCursor, acciones.onTexto, acciones.onCalcular)
                    Pizarra(estado)
                    ZonaSalida(estado, acciones, Modifier.weight(1f), abrirGuardar)
                    // las teclas son pequeñas a propósito (7 filas × 6 columnas + 8 pestañas): más altas si hay sitio
                    TecladoDe(estado, acciones, Modifier, alturaFila = if (alto >= 720.dp) 42.dp else 36.dp)
                    BotonCalcular("boton_calcular_abajo", acciones.onCalcular)
                }
            }
        }
    }
    val aGuardar = guardando
    val accionGuardar = acciones.guardar
    if (aGuardar != null && accionGuardar != null) {
        DialogoGuardarVariable(
            sugerencia = accionGuardar.nombreSugerido(),
            onGuardar = { nombre, alTerminar -> accionGuardar.onGuardar(nombre, aGuardar, alTerminar) },
            onCerrar = { guardando = null },
        )
    }
    if (recientesAbierto) {
        PanelRecientes(
            recientes = estado.recientes,
            onInsertar = {
                acciones.onInsertarReciente(it)
                recientesAbierto = false
            },
            onGuardar = {
                recientesAbierto = false
                abrirGuardar(it.valor)
            },
            onFijar = acciones.onFijarReciente,
            onQuitar = acciones.onQuitarReciente,
            onCerrar = { recientesAbierto = false },
        )
    }
}

@Composable
private fun TecladoDe(estado: EstadoCalculadora, acciones: AccionesCalculadora, modifier: Modifier, alturaFila: Dp?) {
    var paleta by remember { mutableStateOf(false) }
    Teclado(
        familia = estado.familia,
        orden = estado.perfil.orden,
        misFunciones = estado.funcionesUsuario,
        onFamilia = acciones.onFamilia,
        onTecla = acciones.onTecla,
        onFavorita = acciones.onFavorita,
        modifier = modifier,
        alturaFila = alturaFila,
        misVariables = estado.variablesUsuario,
        mayusculas = estado.mayusculas,
        onPaleta = { paleta = true },
        alternativas = estado.tecladoAlternativo,
        alternativaActiva = estado.alternativa,
        tamanoAlternativa = estado.tamanoAlternativas.sp.sp,
    )
    if (paleta) {
        PaletaFunciones(
            onElegir = { texto ->
                paleta = false
                acciones.onTecla(AccionTecla.Insertar(texto))
            },
            onCerrar = { paleta = false },
        )
    }
}

@Composable
private fun BotonCalcular(etiqueta: String, onCalcular: () -> Unit, modifier: Modifier = Modifier) {
    // fase 30A: el único «Calcular», grande, con el triángulo de «ejecutar» como en los módulos
    Button(onClick = onCalcular, modifier = modifier.fillMaxWidth().height(52.dp).objetivoRecorrido(etiqueta).testTag(etiqueta)) {
        Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(8.dp))
        Text(stringResource(R.string.calc_calcular_grande), style = MaterialTheme.typography.titleMedium)
    }
}

/**
 * Fase 30A (usabilidad, decisiones 1 y 15): bajo el editor, lo que se está escribiendo en notación matemática (si está activado en Ajustes) y su
 * valor en vivo («= 2,828427…», en gris: aún no es un resultado). Si no se puede leer o calcular, no se ve nada (los errores salen al calcular).
 */
@Composable
private fun Pizarra(estado: EstadoCalculadora) {
    val texto = estado.editor.texto
    if (texto.isBlank()) return
    val bonita = es.rafael.calcnumerica.nativa.ui.LocalAjustesApp.current.formulaBonita
    val previa = estado.vistaPrevia?.takeIf { es.rafael.calcnumerica.nativa.ui.LocalAjustesApp.current.vistaPrevia }
    Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalAlignment = androidx.compose.ui.Alignment.End) {
        if (bonita) es.rafael.calcnumerica.nativa.ui.componentes.FormulaDe(texto, Modifier.fillMaxWidth(), tamano = 22.sp, etiqueta = "formula_calculadora")
        previa?.let {
            Text(
                "= " + Valor.Escalar(it).comoTexto(), style = es.rafael.calcnumerica.nativa.ui.theme.EstiloCifra.copy(fontSize = 22.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, modifier = Modifier.testTag("vista_previa"),
            )
        }
    }
}

/** La barra fija de la app (fase 16A), la misma de todas las pantallas (20A); aquí los recientes se abren en la propia calculadora. */
@Composable
private fun Cabecera(acciones: AccionesCalculadora, onRecientes: () -> Unit) {
    BarraApp(menu = MenuBarra(onRecientes, acciones.onAjustes, acciones.onAyuda, acciones.onPerfil))
}

/** «= Calcular» (arriba), unidad de ángulo, modo Simple/Historial, deshacer, rehacer y teclado del sistema, en una fila. */
@Composable
private fun BarraDeAcciones(estado: EstadoCalculadora, acciones: AccionesCalculadora) {
    val deshacer = stringResource(R.string.calc_deshacer)
    val rehacer = stringResource(R.string.calc_rehacer)
    val sistema = stringResource(R.string.calc_teclado_sistema)
    val compacto = PaddingValues(horizontal = 6.dp)
    // si la fila es estrecha (medio panel en horizontal, pantalla dividida), «= Calcular» va solo en su fila y los demás debajo
    // fase 30A (usabilidad, decisión 1): un solo «Calcular», el grande de abajo; esta fila queda para los modos y la edición
    Box(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            val grados = estado.modoAngulo == ModoAngulo.GRADOS
            TextButton(onClick = { acciones.onModoAngulo(if (grados) ModoAngulo.RADIANES else ModoAngulo.GRADOS) }, contentPadding = compacto, modifier = Modifier.testTag("boton_angulo")) {
                Text(stringResource(if (grados) R.string.angulo_corto_grados else R.string.angulo_corto_radianes))
            }
            // el historial se enciende y se apaga (apagado = modo simple: solo el último resultado); «Simple» se reserva al nivel de uso
            val historial = estado.modo == ModoCalculadora.HISTORIAL
            val estadoHistorial = stringResource(if (historial) R.string.modo_historial_activo else R.string.modo_historial_inactivo)
            // fase 30A: un interruptor con su nombre entero (antes «Hist.» tachado para decir «apagado»)
            FilterChip(
                selected = historial,
                onClick = { acciones.onModo(if (historial) ModoCalculadora.SIMPLE else ModoCalculadora.HISTORIAL) },
                label = { Text(stringResource(R.string.modo_historial_largo), maxLines = 1) },
                leadingIcon = if (historial) ({ Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }) else null,
                modifier = Modifier.testTag("boton_modo").semantics { stateDescription = estadoHistorial },
            )
            Spacer(Modifier.weight(1f))
            IconButton(onClick = acciones.onDeshacer, enabled = estado.puedeDeshacer, modifier = Modifier.size(44.dp).testTag("boton_deshacer").semantics { contentDescription = deshacer }) {
                Icon(Icons.AutoMirrored.Outlined.Undo, contentDescription = null)
            }
            IconButton(onClick = acciones.onRehacer, enabled = estado.puedeRehacer, modifier = Modifier.size(44.dp).testTag("boton_rehacer").semantics { contentDescription = rehacer }) {
                Icon(Icons.AutoMirrored.Outlined.Redo, contentDescription = null)
            }
            IconToggleButton(
                checked = estado.tecladoSistema,
                onCheckedChange = { acciones.onTecladoSistema() },
                modifier = Modifier.size(44.dp).testTag("boton_teclado_sistema").semantics { contentDescription = sistema },
            ) {
                Icon(Icons.Outlined.Keyboard, contentDescription = null, tint = if (estado.tecladoSistema) MaterialTheme.colorScheme.primary else LocalContentColor.current)
            }
        }
    }
}

/**
 * Las salidas. Modo simple: solo el último resultado, grande y a la derecha. Modo historial: cada expresión con su
 * `eN = resultado` debajo (pulsable para insertar `eN`). El error (si lo hay) va debajo, con el carácter señalado.
 */
@Composable
private fun ZonaSalida(estado: EstadoCalculadora, acciones: AccionesCalculadora, modifier: Modifier, onGuardar: (Valor) -> Unit) {
    val desplazamiento = rememberScrollState()
    // lo último escrito/calculado siempre a la vista
    LaunchedEffect(estado.historial.size, estado.modo, estado.error) { desplazamiento.scrollTo(desplazamiento.maxValue) }
    Column(modifier.fillMaxWidth().verticalScroll(desplazamiento).testTag("zona_salida"), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (estado.favoritas.isNotEmpty()) {
            Row(Modifier.horizontalScroll(rememberScrollState()).testTag("favoritas"), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (nombre in estado.favoritas.sorted()) {
                    AssistChip(onClick = { acciones.onInsertarFavorita(nombre) }, label = { Text(nombre) }, modifier = Modifier.testTag("favorita_$nombre"))
                }
            }
        }
        when (estado.modo) {
            ModoCalculadora.SIMPLE -> estado.salidaSimple?.let {
                SalidaSimple(it, estado.estimacionSimple, estado.notaSimple, acciones.guardar != null, onGuardar, acciones.onQueNumero)
                if (it is Valor.Incierto) DetalleIncertidumbre(it, estado.monteCarloEnCurso, estado.errorMonteCarlo, acciones.onMonteCarlo.takeIf { estado.textoSimple != null })
            }
            ModoCalculadora.HISTORIAL -> for ((i, entrada) in estado.historial.withIndex()) EntradaVista(entrada, acciones.onInsertarSesion, onGuardar, ultima = i == estado.historial.lastIndex)
        }
        estado.error?.let { ErrorDeCalculo(it) }
    }
}

@Composable
private fun SalidaSimple(valor: Valor, estimacion: Estimacion?, nota: NotaResultado?, puedeGuardar: Boolean, onGuardar: (Valor) -> Unit, onQueNumero: (() -> Unit)? = null) {
    Column(Modifier.fillMaxWidth().padding(end = 4.dp), horizontalAlignment = androidx.compose.ui.Alignment.End) {
        // fase 30A: grande y en Inter con cifras tabulares; si no cabe, se encoge hasta 20 sp antes de partirse
        androidx.compose.foundation.text.BasicText(
            valor.comoTexto(),
            style = es.rafael.calcnumerica.nativa.ui.theme.EstiloCifra.copy(color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.End),
            autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 20.sp, maxFontSize = 40.sp, stepSize = 1.sp),
            modifier = Modifier.fillMaxWidth().testTag("salida_simple"),
        )
        valor.exactoComoTexto()?.let {
            Text(stringResource(R.string.res_exacto, it), style = EstiloNumerico, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.testTag("salida_exacta"))
        }
        estimacion?.let { TextoEstimacion(it, EstiloNumerico, "salida_estimacion") }
        nota?.let { TextoNota(it, EstiloNumerico, "salida") }
        if (puedeGuardar && valor !is Valor.FuncionDefinida) {
            TextButton(onClick = { onGuardar(valor) }, modifier = Modifier.testTag("boton_guardar_salida")) { Text(stringResource(R.string.guardar_boton)) }
        }
        if (onQueNumero != null && valor is Valor.Escalar && valor.valor.isFinite()) {
            TextButton(onClick = onQueNumero, modifier = Modifier.testTag("boton_que_numero")) { Text(stringResource(R.string.qn_desde_calculadora)) }
        }
    }
}

/**
 * Fase 19G: bajo un resultado con incertidumbre, la contribución de cada entrada (si hay más de una: GUM §5.1.3, cᵢ = ∂f/∂xᵢ·u(xᵢ) y su parte de
 * u², de la mayor a la menor) y la comprobación de Monte Carlo (botón, o su resumen si ya se hizo).
 */
@Composable
private fun DetalleIncertidumbre(v: Valor.Incierto, enCurso: Boolean, error: String?, onMonteCarlo: (() -> Unit)?) {
    val gris = MaterialTheme.colorScheme.onSurfaceVariant
    val estilo = EstiloNumerico.copy(fontSize = 14.sp)
    Column(Modifier.fillMaxWidth().padding(end = 4.dp).testTag("detalle_incertidumbre"), horizontalAlignment = androidx.compose.ui.Alignment.End) {
        val u = v.incertidumbre
        if (v.fuentes.size > 1 && u > 0) {
            Text(stringResource(R.string.inc_contribuciones), style = MaterialTheme.typography.labelMedium, color = gris)
            for ((k, c) in v.contribuciones().withIndex()) {
                val f = c.fuente
                val nombre = f.etiqueta ?: textoConIncertidumbre(f.valor, f.incertidumbre)
                val parte = (100 * (c.valor / u) * (c.valor / u)).let { Math.round(it).toInt() }
                Text(
                    stringResource(R.string.inc_contribucion, nombre, kotlin.math.abs(v.incertidumbreMostrada(c.valor)).conCifras(2), parte),
                    style = estilo, color = gris, textAlign = TextAlign.End, modifier = Modifier.testTag("contribucion_$k"),
                )
            }
        }
        val mc = v.monteCarlo
        when {
            mc != null -> {
                val unidad = v.unidadMostrada()
                val sd = v.incertidumbreMostrada(mc.desviacion)
                Text(
                    stringResource(R.string.inc_mc_resumen, mc.muestras.toLong().agrupado(), textoConIncertidumbre(v.valorMostrado(mc.media), sd, unidad)),
                    style = estilo, textAlign = TextAlign.End, modifier = Modifier.testTag("mc_resumen"),
                )
                Text(
                    stringResource(R.string.inc_mc_intervalo, textoALaPosicionDe(v.valorMostrado(mc.inferior), sd), textoALaPosicionDe(v.valorMostrado(mc.superior), sd)) +
                        (unidad?.let { " $it" } ?: ""),
                    style = estilo, color = gris, textAlign = TextAlign.End, modifier = Modifier.testTag("mc_intervalo"),
                )
                if (mc.validas < mc.muestras) {
                    Text(
                        stringResource(R.string.inc_mc_fuera, (mc.muestras - mc.validas).toLong().agrupado(), mc.muestras.toLong().agrupado()),
                        style = estilo, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.End, modifier = Modifier.testTag("mc_fuera"),
                    )
                }
                Text(
                    stringResource(if (mc.apartaLineal) R.string.inc_mc_aparta else R.string.inc_mc_coincide),
                    style = estilo, color = if (mc.apartaLineal) MaterialTheme.colorScheme.error else gris, textAlign = TextAlign.End,
                    modifier = Modifier.testTag(if (mc.apartaLineal) "mc_aparta" else "mc_coincide"),
                )
            }
            enCurso -> Text(stringResource(R.string.inc_monte_carlo_calculando), style = estilo, color = gris, modifier = Modifier.testTag("mc_en_curso"))
            onMonteCarlo != null -> TextButton(onClick = onMonteCarlo, modifier = Modifier.testTag("boton_monte_carlo")) { Text(stringResource(R.string.inc_monte_carlo_boton)) }
        }
        error?.let { Text(it, style = estilo, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.End, modifier = Modifier.testTag("mc_error")) }
    }
}

/** Fase 19A: «± 3,1e-15 · TOMS 748» bajo un resultado de `solve`, `integral` o `deriv` (sin el «±» si el método no da error estimado). */
@Composable
private fun TextoEstimacion(e: Estimacion, estilo: androidx.compose.ui.text.TextStyle, etiqueta: String) {
    val metodo = stringResource(e.metodo.nombreRes())
    Text(
        e.errorAbsoluto?.let { stringResource(R.string.res_estimacion, it.conCifras(2), metodo) } ?: metodo,
        style = estilo,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.End,
        modifier = Modifier.testTag(etiqueta),
    )
}

/** Fase 21A: «verdadero» o «falso» bajo el 1 o el 0 de una condición, y los avisos del cálculo (el de la coma flotante en `==`). */
@Composable
private fun TextoNota(n: NotaResultado, estilo: androidx.compose.ui.text.TextStyle, prefijo: String) {
    n.logico?.let {
        Text(
            stringResource(if (it) R.string.res_verdadero else R.string.res_falso),
            style = estilo,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.End,
            modifier = Modifier.testTag("${prefijo}_logico"),
        )
    }
    for ((k, a) in n.avisos.withIndex()) {
        Text(
            a,
            style = estilo.copy(fontSize = 13.sp),
            color = MaterialTheme.colorScheme.tertiary,
            textAlign = TextAlign.End,
            modifier = Modifier.testTag("${prefijo}_aviso_$k"),
        )
    }
}

/** Expresiones y resultados del historial, con la misma letra y pequeña: cabe más información en pantalla. */
private val TAMANO_HISTORIAL = 14.sp

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun EntradaVista(entrada: EntradaHistorial, onInsertar: (Int) -> Unit, onGuardar: (Valor) -> Unit, ultima: Boolean = false) {
    val k = entrada.k
    Column(
        Modifier
            .fillMaxWidth()
            // toque: inserta eN; pulsación larga: «Guardar en variable»
            .combinedClickable(onClick = { if (k != null) onInsertar(k) }, onLongClick = { onGuardar(entrada.valor) })
            .padding(end = 4.dp),
        horizontalAlignment = androidx.compose.ui.Alignment.End,
    ) {
        // fase 30A (decisión 1): la expresión en notación matemática (TalkBack lee lo escrito) y el resultado en Inter, grande en la última entrada
        entrada.expresion?.let {
            val etiqueta = "historial_expresion_${k ?: "f"}"
            val caja = if (es.rafael.calcnumerica.nativa.ui.LocalAjustesApp.current.formulaBonita) androidx.compose.runtime.remember(it) { es.rafael.calcnumerica.core.expr.FormulaCajas.deTexto(it) } else null
            if (caja != null) {
                es.rafael.calcnumerica.nativa.ui.componentes.Formula(caja, it, Modifier.testTag(etiqueta), tamano = if (ultima) 18.sp else 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Text(it, style = EstiloNumerico.copy(fontSize = TAMANO_HISTORIAL, color = MaterialTheme.colorScheme.onSurfaceVariant), textAlign = TextAlign.End, modifier = Modifier.testTag(etiqueta))
            }
        }
        val valor = entrada.valor.comoTexto()
        val estiloValor = es.rafael.calcnumerica.nativa.ui.theme.EstiloCifra.copy(color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.End)
        androidx.compose.foundation.text.BasicText(
            if (k != null) stringResource(R.string.sesion_chip, k, valor) else valor,
            style = if (ultima) estiloValor else estiloValor.copy(fontSize = 17.sp),
            autoSize = if (ultima) androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 18.sp, maxFontSize = 30.sp, stepSize = 1.sp) else null,
            modifier = Modifier.fillMaxWidth().testTag(if (k != null) "historial_e$k" else "historial_valor"),
        )
        entrada.estimacion?.let { TextoEstimacion(it, EstiloNumerico.copy(fontSize = TAMANO_HISTORIAL), "historial_estimacion_${k ?: "f"}") }
        entrada.nota?.let { TextoNota(it, EstiloNumerico.copy(fontSize = TAMANO_HISTORIAL), "historial_${k ?: "f"}") }
    }
}

@Composable
private fun ErrorDeCalculo(salida: SalidaExpresion) {
    val fallo = salida.resultado as? Resultado.Fallo ?: return
    val posicion = posicionDelError(fallo.error)
    if (posicion != null) {
        ErrorConPosicion(texto = salida.texto, posicion = posicion, mensaje = fallo.error.mensaje)
    } else {
        Card(
            modifier = Modifier.fillMaxWidth().testTag("tarjeta_error_expresion"),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
        ) {
            Text(fallo.error.mensaje, modifier = Modifier.padding(12.dp).testTag("texto_error_expr"))
        }
    }
}
