package es.rafael.calcnumerica.nativa.ui.inicio

import es.rafael.calcnumerica.nativa.plataforma.pruebasInstrumentadas
import java.lang.Math
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.ui.theme.coloresApp
import kotlinx.coroutines.launch
import kotlin.math.sin

/** Fase 30A: ¿corre la app bajo las pruebas instrumentadas? Entonces la bienvenida no sale sola (taparía cada prueba); su prueba la dibuja aparte. */
object EnPruebas {
    val activas: Boolean by lazy { pruebasInstrumentadas() }
}

/**
 * Fase 30A (usabilidad, decisión 11): la bienvenida de la primera vez, en tres pantallas que se deslizan: qué es la app, cómo se lee un resultado
 * (✓ / ⚠ / ✗) y el nivel de uso. «Saltar» está siempre a mano; al terminar (o saltar) no vuelve a salir sola, y se puede volver a ver desde Ayuda.
 * Fase 30B: en la última, [onRecorrido] ofrece además el recorrido con globos.
 */
@Composable
fun Bienvenida(onTerminar: () -> Unit, onRecorrido: (() -> Unit)? = null) {
    val paginas = listOf(
        Triple(R.string.bv_1_titulo, R.string.bv_1_texto, 0),
        Triple(R.string.bv_2_titulo, R.string.bv_2_texto, 1),
        Triple(R.string.bv_3_titulo, R.string.bv_3_texto, 2),
    )
    val estado = rememberPagerState { paginas.size }
    androidx.activity.compose.BackHandler(onBack = onTerminar) // Atrás es «Saltar»
    val alcance = rememberCoroutineScope()
    Surface(Modifier.fillMaxSize().testTag("bienvenida"), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 24.dp, vertical = 12.dp)) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                TextButton(onClick = onTerminar, modifier = Modifier.heightIn(min = 48.dp).testTag("bienvenida_saltar")) { Text(stringResource(R.string.bv_saltar)) }
            }
            HorizontalPager(estado, Modifier.fillMaxWidth().weight(1f)) { k ->
                val (titulo, texto, dibujo) = paginas[k]
                Column(Modifier.fillMaxSize().testTag("bienvenida_pagina_$k"), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Dibujo(dibujo, Modifier.fillMaxWidth().height(200.dp))
                    Spacer(Modifier.height(28.dp))
                    Text(stringResource(titulo), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(12.dp))
                    Text(stringResource(texto), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.Center) {
                for (k in paginas.indices) {
                    val color = if (k == estado.currentPage) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                    Box(Modifier.padding(4.dp).size(if (k == estado.currentPage) 10.dp else 8.dp).background(color, CircleShape))
                }
            }
            val ultima = estado.currentPage == paginas.lastIndex
            Button(
                onClick = { if (ultima) onTerminar() else alcance.launch { estado.animateScrollToPage(estado.currentPage + 1) } },
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag(if (ultima) "bienvenida_empezar" else "bienvenida_siguiente"),
            ) { Text(stringResource(if (ultima) R.string.bv_empezar else R.string.bv_siguiente), style = MaterialTheme.typography.titleMedium) }
            // fase 30B: al final, el recorrido con globos sobre la pantalla real (opcional)
            if (ultima && onRecorrido != null) {
                Spacer(Modifier.height(8.dp))
                androidx.compose.material3.OutlinedButton(onClick = onRecorrido, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("bienvenida_recorrido")) {
                    Text(stringResource(R.string.bv_recorrido))
                }
            }
        }
    }
}

/** Los dibujos de las tres pantallas, sencillos y con los colores del tema. */
@Composable
private fun Dibujo(cual: Int, modifier: Modifier) {
    val primario = MaterialTheme.colorScheme.primary
    val contenedor = MaterialTheme.colorScheme.primaryContainer
    val terciario = MaterialTheme.colorScheme.tertiary
    val app = MaterialTheme.coloresApp
    val error = MaterialTheme.colorScheme.error
    val borde = MaterialTheme.colorScheme.outline
    Canvas(modifier) {
        when (cual) {
            0 -> curvaYCalculadora(primario, contenedor, terciario, borde)
            1 -> {
                val colores = listOf(app.exito, app.aviso, error)
                val alto = size.height / 4.2f
                for ((i, c) in colores.withIndex()) {
                    val y = i * alto * 1.35f + alto * 0.2f
                    drawRoundRect(c.copy(alpha = 0.22f), Offset(size.width * 0.12f, y), Size(size.width * 0.76f, alto), CornerRadius(alto / 2.5f))
                    drawCircle(c, alto * 0.28f, Offset(size.width * 0.12f + alto * 0.6f, y + alto / 2))
                    drawLine(c.copy(alpha = 0.6f), Offset(size.width * 0.12f + alto * 1.2f, y + alto / 2), Offset(size.width * (0.75f - 0.12f * i), y + alto / 2), alto * 0.16f)
                }
            }
            else -> {
                val r = size.height * 0.2f
                val colores = listOf(contenedor, primario.copy(alpha = 0.55f), primario)
                for (i in 0..2) {
                    val c = Offset(size.width * (0.25f + 0.25f * i), size.height * (0.72f - 0.22f * i))
                    drawCircle(colores[i], r * (0.8f + 0.15f * i), c)
                    drawCircle(borde, r * (0.8f + 0.15f * i), c, style = Stroke(2.dp.toPx()))
                }
            }
        }
    }
}

private fun DrawScope.curvaYCalculadora(primario: Color, contenedor: Color, acento: Color, borde: Color) {
    val w = size.width
    val h = size.height
    // una calculadora a la izquierda
    drawRoundRect(contenedor, Offset(w * 0.08f, h * 0.12f), Size(w * 0.3f, h * 0.76f), CornerRadius(18f))
    drawRoundRect(primario.copy(alpha = 0.35f), Offset(w * 0.12f, h * 0.18f), Size(w * 0.22f, h * 0.16f), CornerRadius(8f))
    for (f in 0..2) for (c in 0..2) {
        drawRoundRect(primario.copy(alpha = 0.6f), Offset(w * (0.12f + 0.075f * c), h * (0.42f + 0.14f * f)), Size(w * 0.055f, h * 0.1f), CornerRadius(6f))
    }
    // y una curva con su raíz marcada a la derecha
    val x0 = w * 0.46f
    val ancho = w * 0.48f
    drawLine(borde, Offset(x0, h * 0.55f), Offset(x0 + ancho, h * 0.55f), 2f)
    val camino = Path()
    for (i in 0..60) {
        val t = i / 60f
        val x = x0 + ancho * t
        val y = h * 0.55f - h * 0.32f * sin(t * 5.2f - 1.2f) * (0.6f + t * 0.4f)
        if (i == 0) camino.moveTo(x, y) else camino.lineTo(x, y)
    }
    drawPath(camino, primario, style = Stroke(6f))
    drawCircle(acento, 12f, Offset(x0 + ancho * ((1.2f + Math.PI.toFloat()) / 5.2f), h * 0.55f))
}
