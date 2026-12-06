package es.rafael.calcnumerica.nativa.ui.componentes

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.dominio.TituloGrafica
import es.rafael.calcnumerica.nativa.ui.conIndices
import es.rafael.calcnumerica.nativa.ui.iconos.Iconos

/** Fase 29A: las gráficas de un resultado en carrusel (`true`, por omisión) o una debajo de otra, como antes (lo elige Ajustes). */
val LocalGraficasEnCarrusel = staticCompositionLocalOf { true }

/** Alto de una gráfica del carrusel en su tamaño normal. */
private val ALTO_NORMAL = 240.dp

/**
 * Fase 29A: las gráficas de un resultado en un carrusel, en lugar de una debajo de otra: una a la vista, se desliza a la siguiente (o se toca su
 * pestaña, `pestana_<etiqueta>`). No es un `HorizontalPager`: un contenedor desplazable dentro de la columna desplazable de la pantalla impide que
 * «desplazar hasta» (TalkBack, pruebas) llegue a la gráfica; aquí el deslizamiento solo cambia de pestaña. «Ampliar» la hace tan alta como la pantalla menos las barras, sin salir de la pantalla del módulo: la barra de la
 * app (con la Calculadora) sigue arriba.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun CarruselGraficas(graficas: List<GraficaResultado>, sufijo: String = "", clave: Int = 0) {
    if (graficas.isEmpty()) return
    if (!LocalGraficasEnCarrusel.current) {
        GraficasApiladas(graficas, sufijo)
        return
    }
    // cada resultado nuevo ([clave]) empieza por su primera gráfica
    var pagina by rememberSaveable(clave) { mutableIntStateOf(0) }
    if (pagina >= graficas.size) pagina = 0
    var ampliada by rememberSaveable { mutableStateOf(false) }
    val altoPantalla = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    val alto = if (ampliada) maxOf(ALTO_NORMAL, altoPantalla - 200.dp) else ALTO_NORMAL
    OutlinedCard(Modifier.fillMaxWidth().testTag("carrusel$sufijo")) {
        Column(Modifier.padding(start = 8.dp, end = 8.dp, bottom = 8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (graficas.size == 1) {
                    Text(graficas[0].titulo.conIndices(), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f).padding(start = 4.dp).tituloDeCaja())
                } else {
                    // las pestañas se parten en líneas si no caben (sin desplazamiento propio dentro de la columna de la pantalla)
                    FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for ((k, g) in graficas.withIndex()) {
                            FilterChip(
                                selected = pagina == k,
                                onClick = { pagina = k },
                                // fase 30E: el título corto (cabe en una línea); el completo va encima de la gráfica
                                label = { Text(TituloGrafica.corto(g.titulo).conIndices(), fontSize = 14.sp, maxLines = 1) },
                                modifier = Modifier.heightIn(min = 48.dp).testTag("pestana_${g.etiqueta}"),
                            )
                        }
                    }
                }
                val descripcion = stringResource(if (ampliada) R.string.res_reducir else R.string.res_ampliar)
                IconButton(onClick = { ampliada = !ampliada }, modifier = Modifier.size(48.dp).semantics { contentDescription = descripcion }.testTag("ampliar$sufijo")) {
                    Icon(if (ampliada) Iconos.Reducir else Iconos.Ampliar, contentDescription = null, modifier = Modifier.size(20.dp))
                }
            }
            // fase 30E: el título completo de la gráfica elegida, con su leyenda; desde 2026-12-06, siempre (es el título del recuadro: todo
            // recuadro dice qué tiene dentro)
            graficas.getOrNull(pagina)?.takeIf { graficas.size > 1 }?.let { g ->
                Text(
                    g.titulo.conIndices(), style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.fillMaxWidth().padding(start = 4.dp, top = 2.dp, bottom = 4.dp).tituloDeCaja().testTag("titulo_grafica$sufijo"),
                )
            }
            // deslizar a la izquierda o a la derecha cambia de gráfica (un control de dentro, como el deslizador de una animación, se queda el gesto)
            var arrastre by remember { mutableFloatStateOf(0f) }
            val umbral = with(LocalDensity.current) { 56.dp.toPx() }
            AnimatedContent(
                pagina,
                transitionSpec = {
                    val adelante = targetState > initialState
                    slideInHorizontally { if (adelante) it else -it } togetherWith slideOutHorizontally { if (adelante) -it else it }
                },
                modifier = Modifier.fillMaxWidth().pointerInput(graficas.size) {
                    detectHorizontalDragGestures(
                        onDragStart = { arrastre = 0f },
                        onDragEnd = {
                            if (arrastre < -umbral && pagina < graficas.size - 1) pagina++
                            if (arrastre > umbral && pagina > 0) pagina--
                        },
                    ) { cambio, dx -> cambio.consume(); arrastre += dx }
                },
            ) { k ->
                // durante la transición la página que sale puede ser de un resultado anterior con más gráficas: no se dibuja si ya no existe
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) { graficas.getOrNull(k)?.contenido(alto) }
            }
            if (graficas.size > 1) {
                Text(
                    stringResource(R.string.res_grafica_n, pagina + 1, graficas.size), style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 4.dp),
                )
            }
        }
    }
}

/** Las gráficas una debajo de otra, cada una con su título (el comportamiento de antes de la 29A, si se elige en Ajustes). */
@Composable
private fun GraficasApiladas(graficas: List<GraficaResultado>, sufijo: String) {
    Column(Modifier.fillMaxWidth().testTag("graficas_apiladas$sufijo"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (g in graficas) {
            OutlinedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(g.titulo.conIndices(), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(start = 4.dp))
                    g.contenido(ALTO_NORMAL)
                }
            }
        }
    }
}
