package es.rafael.calcnumerica.nativa.ui.teclado

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.sp
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.sesion.SesionCalculo
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Fase 18B: el contenedor de una pantalla (o de un diálogo) cuyos campos se escriben con el teclado de la app. Con Ajustes → «Teclado en los
 * módulos: el de la app», al dar el foco a un campo registrado ([CampoConTecladoApp]) aparece debajo (en horizontal, a la derecha) el teclado de la
 * calculadora con su barra («⌨ Android», «↵», «Siguiente», «Ocultar»), y el contenido se encoge por encima. Con «el de Android» no hace nada.
 *
 * El contenido ocupa SIEMPRE el mismo sitio del árbol: mostrar u ocultar el teclado no lo vuelve a crear (perdería el foco del campo).
 */
@Composable
fun HostTecladoApp(
    sesion: SesionCalculo,
    modifier: Modifier = Modifier,
    /** El tamaño de la pantalla (`null` = el real): decide la orientación y el alto de las teclas; lo fijan las pruebas de diseño. */
    pantalla: DpSize? = null,
    content: @Composable () -> Unit,
) {
    val ajustes by sesion.ajustes.collectAsState()
    val control = remember { ControlTecladoApp() }
    control.tecladoAlternativo = ajustes.tecladoAlternativo
    val activo = control.takeIf { ajustes.tecladoAppEnModulos }
    // la orientación de la ventana entera (no del hueco que queda al encogerse el contenido por el teclado)
    val ventana = LocalWindowInfo.current.containerSize
    val densidad = LocalDensity.current
    val anchoPantalla = pantalla?.width ?: with(densidad) { ventana.width.toDp() }
    val altoPantalla = pantalla?.height ?: with(densidad) { ventana.height.toDp() }
    val horizontal = anchoPantalla > altoPantalla
    val conCampo = activo?.destino != null
    val teclas = activo?.tecladoVisible == true
    // al cambiar a «⌨ Android», que se abra su teclado (el campo ya tiene el foco)
    val tecladoAndroid = LocalSoftwareKeyboardController.current
    LaunchedEffect(activo?.android) {
        if (activo?.android == true) {
            withFrameNanos { }
            withFrameNanos { }
            tecladoAndroid?.show()
        }
    }
    val foco = LocalFocusManager.current
    val origen = remember { arrayOf(Offset.Zero) }
    // ocultar = dar el foco a un destino vacío del propio contenedor, no quitarlo: en Android < 9, al quitar el foco la vista lo devuelve al
    // primer elemento enfocable, que es el primer campo del formulario (y el teclado volvía a salir en él)
    val sumidero = remember { FocusRequester() }
    val ocultar: () -> Unit = remember(foco) { { if (!sumidero.requestFocus()) foco.clearFocus() } }
    control.ocultar = ocultar
    CompositionLocalProvider(LocalTecladoApp provides activo) {
        Column(modifier.fillMaxSize()) {
            Row(Modifier.weight(1f).fillMaxWidth()) {
                Box(
                    Modifier.weight(1f).fillMaxHeight().then(
                        when {
                            !teclas -> Modifier
                            // lo que queda bajo el teclado (la barra de navegación) ya no es del contenido
                            horizontal -> Modifier.consumeWindowInsets(WindowInsets.safeDrawing.only(WindowInsetsSides.End))
                            else -> Modifier.consumeWindowInsets(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
                        },
                    )
                        .onGloballyPositioned { origen[0] = it.positionInRoot() }
                        // tocar fuera del campo (un botón, la gráfica, el fondo) oculta el teclado; arrastrar (desplazar el formulario) no
                        .pointerInput(activo, ocultar) { if (activo != null) ocultarAlTocarFuera(activo, origen, ocultar) },
                ) {
                    Box(Modifier.focusRequester(sumidero).focusTarget())
                    content()
                }
                if (horizontal && teclas) {
                    PanelTecladoApp(
                        activo, sesion, ocultar, alturaFila = null,
                        Modifier.weight(1f).fillMaxHeight().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.End + WindowInsetsSides.Bottom)),
                    )
                }
            }
            if (activo != null && conCampo && (!horizontal || !teclas)) {
                if (teclas) {
                    PanelTecladoApp(
                        activo, sesion, ocultar, alturaFila = if (altoPantalla >= 720.dp) 36.dp else 30.dp,
                        Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)),
                    )
                } else {
                    // con el de Android abierto queda la barra, encima de él, para volver al de la app
                    BarraTecladoApp(activo, ocultar, Modifier.fillMaxWidth())
                }
            }
        }
    }
}

/**
 * Un toque (sin arrastre ni segundo dedo) fuera del campo con el foco le quita el foco, y así se oculta el teclado: al pulsar «Calcular» se ve el
 * resultado. Se mira en la pasada inicial sin consumir nada: el botón tocado sigue recibiendo su pulsación.
 */
private suspend fun androidx.compose.ui.input.pointer.PointerInputScope.ocultarAlTocarFuera(control: ControlTecladoApp, origen: Array<Offset>, ocultar: () -> Unit) {
    val holgura = viewConfiguration.touchSlop
    awaitEachGesture {
        val abajo = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        val destino = control.destino ?: return@awaitEachGesture
        if (destino.limites?.contains(abajo.position + origen[0]) == true) return@awaitEachGesture
        var toque = true
        while (true) {
            val evento = awaitPointerEvent(PointerEventPass.Initial)
            if (evento.changes.size > 1) toque = false
            val c = evento.changes.firstOrNull { it.id == abajo.id } ?: break
            if ((c.position - abajo.position).getDistance() > holgura) toque = false
            if (!c.pressed) break
        }
        if (toque && control.destino === destino) ocultar()
    }
}

/** La barra y el teclado de la calculadora, escribiendo en el campo con el foco. */
@Composable
private fun PanelTecladoApp(control: ControlTecladoApp, sesion: SesionCalculo, ocultar: () -> Unit, alturaFila: androidx.compose.ui.unit.Dp?, modifier: Modifier) {
    val ajustes by sesion.ajustes.collectAsState()
    val definiciones by sesion.definiciones.collectAsState()
    val alcance = rememberCoroutineScope()
    val perfil = PerfilTeclado.entries.firstOrNull { it.name == ajustes.perfilTeclado } ?: PerfilTeclado.GENERAL
    val familia = control.familia?.takeIf { it in perfil.orden } ?: perfil.inicial
    var paleta by remember { mutableStateOf(false) }
    Surface(modifier.testTag("teclado_app"), color = MaterialTheme.colorScheme.surfaceContainer, tonalElevation = 3.dp) {
        Column(Modifier.padding(horizontal = 6.dp, vertical = 2.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            BarraTecladoApp(control, ocultar, Modifier.fillMaxWidth())
            Teclado(
                familia = familia,
                orden = perfil.orden,
                misFunciones = definiciones.funciones.map { it.nombre },
                onFamilia = control::cambiarFamilia,
                onTecla = control::pulsar,
                onFavorita = { nombre ->
                    alcance.launch { sesion.cambiarAjustes { a -> a.copy(favoritas = if (nombre in a.favoritas) a.favoritas - nombre else a.favoritas + nombre) } }
                },
                modifier = if (alturaFila == null) Modifier.weight(1f) else Modifier,
                alturaFila = alturaFila,
                misVariables = definiciones.variables.map { it.nombre },
                mayusculas = control.mayusculas,
                onPaleta = { paleta = true },
                alternativas = ajustes.tecladoAlternativo,
                alternativaActiva = control.alternativa,
                tamanoAlternativa = ajustes.tamanoAlternativas.sp.sp,
            )
        }
    }
    if (paleta) {
        PaletaFunciones(
            onElegir = { texto ->
                paleta = false
                control.pulsar(AccionTecla.Insertar(texto))
            },
            onCerrar = { paleta = false },
        )
    }
}

/** «⌨ Android» (o «⌨ App» si ya se usa el de Android), «↵» en los campos de varias líneas, «Siguiente» y «Ocultar». */
@Composable
private fun BarraTecladoApp(control: ControlTecladoApp, ocultar: () -> Unit, modifier: Modifier) {
    val foco = LocalFocusManager.current
    val compacto = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
    Row(modifier.height(36.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        if (control.android) {
            OutlinedButton(onClick = control::usarApp, contentPadding = compacto, modifier = Modifier.testTag("teclado_app_volver")) {
                Text(stringResource(R.string.teclado_app_volver), fontSize = 12.sp, maxLines = 1)
            }
        } else {
            OutlinedButton(onClick = control::usarAndroid, contentPadding = compacto, modifier = Modifier.testTag("teclado_app_android")) {
                Text(stringResource(R.string.teclado_app_android), fontSize = 12.sp, maxLines = 1)
            }
        }
        if (control.admiteSaltoDeLinea && !control.android) {
            val descripcion = stringResource(R.string.teclado_app_salto_desc)
            OutlinedButton(onClick = control::saltoDeLinea, contentPadding = compacto, modifier = Modifier.testTag("teclado_app_salto").semantics { contentDescription = descripcion }) {
                Text(stringResource(R.string.teclado_app_salto), fontSize = 14.sp, maxLines = 1)
            }
        }
        // fase 18C: la prima de las derivadas (y′), en los campos de EDO y contorno
        if (control.admitePrima) {
            val descripcion = stringResource(R.string.teclado_app_prima_desc)
            OutlinedButton(onClick = control::prima, contentPadding = compacto, modifier = Modifier.testTag("teclado_app_prima").semantics { contentDescription = descripcion }) {
                Text(stringResource(R.string.teclado_app_prima), fontSize = 18.sp, maxLines = 1)
            }
        }
        Spacer(Modifier.weight(1f))
        TextButton(onClick = { foco.moveFocus(FocusDirection.Next) }, contentPadding = compacto, modifier = Modifier.testTag("teclado_app_siguiente")) {
            Text(stringResource(R.string.teclado_app_siguiente), fontSize = 12.sp, maxLines = 1)
        }
        TextButton(onClick = ocultar, contentPadding = compacto, modifier = Modifier.testTag("teclado_app_ocultar")) {
            Text(stringResource(R.string.teclado_app_ocultar), fontSize = 12.sp, maxLines = 1)
        }
    }
}

/**
 * Fase 18B: un campo de texto que se escribe con el teclado de la app si su pantalla lo tiene ([LocalTecladoApp]). [content] dibuja el campo con el
 * `Modifier` que recibe (el que lo registra al recibir el foco). La petición de teclado del campo se intercepta: el de Android no se abre, pero el
 * campo conserva el foco y el cursor; solo si se pide «⌨ Android» para ESE campo se le deja pasar.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun CampoConTecladoApp(valor: TextFieldValue, alEscribir: (TextFieldValue) -> Unit, variasLineas: Boolean, prima: Boolean = false, content: @Composable (Modifier) -> Unit) {
    val control = LocalTecladoApp.current
    // versión de ordenador: el campo avisa al registro de atajos de teclado (RegistroAtajos) de cuándo tiene el foco y de si es de varias líneas,
    // para que Intro calcule desde él (o añada una línea). En Android no hay registro y no se añade nada
    val atajos = es.rafael.calcnumerica.nativa.ui.LocalAtajos.current
    val campoAtajos = remember { Any() }
    if (atajos != null) DisposableEffect(atajos, campoAtajos) { onDispose { atajos.desenfocado(campoAtajos) } }
    val focoAtajos = if (atajos == null) Modifier else Modifier.onFocusChanged { if (it.hasFocus) atajos.enfocado(campoAtajos, variasLineas) else atajos.desenfocado(campoAtajos) }
    if (control == null) {
        content(focoAtajos)
        return
    }
    val escribir by rememberUpdatedState(alEscribir)
    // el valor más reciente: el de la composición o el último que escribió el teclado (dos pulsaciones antes de recomponer no pierden la primera)
    val ultimo = remember { arrayOf(valor) }
    ultimo[0] = valor
    val destino = remember(variasLineas, prima) {
        DestinoTeclado(
            variasLineas,
            prima = prima,
            leer = { ultimo[0].let { TextoConSeleccion(it.text, it.selection.start, it.selection.end) } },
            escribir = { t ->
                val nuevo = TextFieldValue(t.texto, TextRange(t.inicio, t.fin))
                ultimo[0] = nuevo
                escribir(nuevo)
            },
        )
    }
    DisposableEffect(control, destino) { onDispose { control.desenfocado(destino) } }
    // fase 19B: la flecha Atrás del sistema, con el foco en este campo, cierra el teclado (el de la app o su barra con el de Android), no la pantalla.
    // Va en el campo y no en el contenedor: así se registra después que la navegación (y que el diálogo) y se atiende antes
    BackHandler(enabled = control.destino === destino) { control.ocultar() }
    // al aparecer el teclado el formulario se encoge: el campo con el foco vuelve a la vista (por encima del teclado), con un margen debajo para
    // el botón que suele seguirle («Aplicar» en el cuaderno, «Calcular» en los formularios)
    val traer = remember { BringIntoViewRequester() }
    val tamano = remember { arrayOf(IntSize.Zero) }
    val margen = with(LocalDensity.current) { MARGEN_BAJO_CAMPO.toPx() }
    val activoConTeclado = control.destino === destino && control.tecladoVisible
    LaunchedEffect(activoConTeclado) {
        if (activoConTeclado) {
            repeat(3) { withFrameNanos { } }
            traer.bringIntoView(Rect(0f, 0f, tamano[0].width.toFloat(), tamano[0].height + margen))
        }
    }
    InterceptPlatformTextInput(
        interceptor = { peticion, siguiente ->
            // el teclado de Android solo si se ha pedido para este campo; si se vuelve al de la app, se cierra (se cancela su sesión)
            snapshotFlow { control.android && control.destino === destino }.collectLatest { android ->
                if (android) siguiente.startInputMethod(peticion)
            }
            awaitCancellation()
        },
    ) {
        content(Modifier.bringIntoViewRequester(traer).onGloballyPositioned { destino.limites = it.boundsInRoot(); tamano[0] = it.size }.onFocusChanged { if (it.hasFocus) control.enfocado(destino) else control.desenfocado(destino) }.then(focoAtajos))
    }
}

/** Lo que se deja a la vista por debajo del campo con el foco al abrir el teclado de la app. */
private val MARGEN_BAJO_CAMPO = 56.dp
