package es.rafael.calcnumerica.nativa.ui.recorrido

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.dominio.Recorrido

/**
 * Fase 30B (usabilidad, decisión 11): el estado del recorrido con globos. Los elementos que señala se apuntan solos con [objetivoRecorrido] (su
 * rectángulo en la ventana); [empezar] lo abre desde la bienvenida, Inicio o Ajustes y [terminar] lo cierra.
 */
class EstadoRecorrido {
    private class Apunte(val dueno: Any, val rect: Rect)

    private val apuntes = mutableStateMapOf<String, Apunte>()
    var activo by mutableStateOf(false)
        private set
    /** El paso guardado (no su posición en la lista, que cambia cuando un elemento aparece o desaparece): ver [Recorrido.visible]. */
    var paso by mutableStateOf(Recorrido.Paso.entries.first())
        private set

    /** Los elementos a la vista ahora mismo, por etiqueta. */
    val objetivos: Map<String, Rect> get() = apuntes.mapValues { it.value.rect }

    /** Abre el recorrido en su primer paso. */
    fun empezar() {
        paso = Recorrido.Paso.entries.first()
        activo = true
    }

    /**
     * Pasa al paso posterior al [visto] (el que enseñaba el globo al tocar «Siguiente»), o cierra el recorrido tras el último. Dos toques
     * seguidos sobre el mismo globo avanzan uno: los dos parten del mismo [visto].
     */
    fun siguiente(visto: Recorrido.Paso = Recorrido.visible(paso, objetivos.keys)) {
        val nuevo = Recorrido.siguiente(visto, objetivos.keys)
        if (nuevo == null) terminar() else if (nuevo.ordinal > paso.ordinal) paso = nuevo
    }

    /** Cierra el recorrido. */
    fun terminar() {
        activo = false
        paso = Recorrido.Paso.entries.first()
    }

    internal fun apuntar(clave: String, dueno: Any, rect: Rect) {
        if (apuntes[clave]?.let { it.dueno === dueno && it.rect == rect } != true) apuntes[clave] = Apunte(dueno, rect)
    }

    /** Solo borra el apunte si es suyo: al cambiar de pantalla, la barra nueva puede apuntarse antes de que se vaya la vieja. */
    internal fun olvidar(clave: String, dueno: Any) {
        if (apuntes[clave]?.dueno === dueno) apuntes.remove(clave)
    }
}

/** El recorrido de la app (lo da `MainActivity`; en una pantalla suelta de prueba, uno que nadie enseña). */
val LocalRecorrido = staticCompositionLocalOf { EstadoRecorrido() }

private val CLAVES = Recorrido.Paso.entries.mapNotNull { it.objetivo }.toSet()

/** Apunta este elemento como objetivo [clave] del recorrido (solo si algún paso lo señala). */
fun Modifier.objetivoRecorrido(clave: String): Modifier = if (clave !in CLAVES) this else composed {
    val recorrido = LocalRecorrido.current
    val dueno = remember { Any() }
    DisposableEffect(clave) { onDispose { recorrido.olvidar(clave, dueno) } }
    onGloballyPositioned { recorrido.apuntar(clave, dueno, it.boundsInRoot()) }
}

/**
 * La capa del recorrido, encima de toda la app: oscurece la pantalla menos el elemento del paso (con un anillo del color principal) y pone al lado
 * el globo («Paso k de n», qué es y para qué sirve, «Salir del recorrido» y «Siguiente»). Tapa los toques: durante el recorrido no se cambia nada.
 * Atrás lo cierra.
 */
@Composable
fun CapaRecorrido(estado: EstadoRecorrido) {
    if (!estado.activo) return
    val pasos = Recorrido.pasos(estado.objetivos.keys)
    val paso = Recorrido.visible(estado.paso, estado.objetivos.keys)
    val k = pasos.indexOf(paso)
    BackHandler(onBack = estado::terminar)
    var origen by remember { mutableStateOf(Offset.Zero) }
    val hueco = paso.objetivo?.let { estado.objetivos[it] }?.translate(-origen)
    val anillo = MaterialTheme.colorScheme.primary
    Box(
        Modifier.fillMaxSize().onGloballyPositioned { origen = it.boundsInRoot().topLeft }.pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } }
            .testTag("recorrido"),
    ) {
        Canvas(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
            drawRect(Color.Black.copy(alpha = 0.62f))
            hueco?.let { r ->
                val margen = 6.dp.toPx()
                val h = r.inflate(margen)
                drawRoundRect(Color.Transparent, h.topLeft, h.size, CornerRadius(14.dp.toPx()), blendMode = BlendMode.Clear)
                drawRoundRect(anillo, h.topLeft, h.size, CornerRadius(14.dp.toPx()), style = Stroke(3.dp.toPx()))
            }
        }
        Layout(content = { Globo(paso, k, pasos.size, ultimo = k == pasos.lastIndex, onSiguiente = { estado.siguiente(paso) }, onSalir = estado::terminar) }) { medibles, limites ->
            val margen = 16.dp.roundToPx()
            val separacion = 14.dp.roundToPx()
            val ancho = minOf(limites.maxWidth - 2 * margen, 380.dp.roundToPx())
            val lado = Recorrido.lado(hueco?.top, hueco?.bottom, limites.maxHeight.toFloat())
            // propuestas de A (A-034): el globo cabe en su lado sin tapar el objetivo (con un mínimo para sus botones); si no, su texto se desplaza
            val disponible = Recorrido.altoDisponible(lado, hueco?.top, hueco?.bottom, limites.maxHeight.toFloat(), margen.toFloat(), separacion.toFloat()).toInt()
            val alto = disponible.coerceAtLeast(160.dp.roundToPx()).coerceAtMost(limites.maxHeight)
            val globo = medibles.first().measure(limites.copy(minWidth = ancho, maxWidth = ancho, minHeight = 0, maxHeight = alto))
            layout(limites.maxWidth, limites.maxHeight) {
                val x = hueco?.let { (it.center.x - ancho / 2f).toInt().coerceIn(margen, limites.maxWidth - margen - ancho) } ?: ((limites.maxWidth - ancho) / 2)
                val y = when (lado) {
                    Recorrido.Lado.ABAJO -> hueco!!.bottom.toInt() + separacion
                    Recorrido.Lado.ARRIBA -> hueco!!.top.toInt() - separacion - globo.height
                    Recorrido.Lado.CENTRO -> (limites.maxHeight - globo.height) / 2
                }.coerceIn(margen, (limites.maxHeight - margen - globo.height).coerceAtLeast(margen))
                globo.place(x, y)
            }
        }
    }
}

@Composable
private fun Globo(paso: Recorrido.Paso, k: Int, n: Int, ultimo: Boolean, onSiguiente: () -> Unit, onSalir: () -> Unit) {
    Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface, tonalElevation = 6.dp, shadowElevation = 8.dp, modifier = Modifier.testTag("recorrido_globo")) {
        Column(Modifier.padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            // A-034: con poco sitio (320 dp, letra al 130 %), el texto se desplaza y «Salir» y «Siguiente» quedan siempre a la vista
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(stringResource(R.string.rec_paso, k + 1, n), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.testTag("recorrido_paso"))
                Text(stringResource(paso.titulo), style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading(); liveRegion = LiveRegionMode.Polite }.testTag("recorrido_titulo"))
                Text(stringResource(paso.texto), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("recorrido_texto"))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                if (!ultimo) TextButton(onClick = onSalir, modifier = Modifier.heightIn(min = 48.dp).testTag("recorrido_saltar")) { Text(stringResource(R.string.rec_saltar)) } else Box(Modifier)
                Button(onClick = onSiguiente, modifier = Modifier.heightIn(min = 48.dp).testTag("recorrido_siguiente")) {
                    Text(stringResource(if (ultimo) R.string.rec_terminar else R.string.rec_siguiente))
                }
            }
        }
    }
}
