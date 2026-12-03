package es.rafael.calcnumerica.nativa.ui.componentes

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import es.rafael.calcnumerica.nativa.ui.conIndices
import kotlin.math.sin

/** Fase 30B: el dibujo de un estado vacío (vectorial, del color del tema). */
enum class DibujoVacio { VARIABLES, FUNCIONES, BUSCAR }

/**
 * Fase 30B (usabilidad, U11 y decisión 12): una pantalla vacía con un dibujo sencillo, un título, qué es lo que falta y, si lo hay, un botón que lo
 * crea de ejemplo. [etiqueta] marca el texto (las pruebas de siempre lo buscan: `sin_variables`, `sin_funciones`); el botón es `<etiqueta>_boton`.
 */
@Composable
fun EstadoVacio(dibujo: DibujoVacio, titulo: String, texto: String, etiqueta: String, modifier: Modifier = Modifier, boton: String? = null, onBoton: () -> Unit = {}) {
    Column(modifier.fillMaxWidth().padding(vertical = 16.dp, horizontal = 8.dp).testTag("vacio_$etiqueta"), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        DibujoEstado(dibujo, Modifier.size(width = 160.dp, height = 110.dp))
        Text(titulo, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Text(texto.conIndices(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.testTag(etiqueta))
        boton?.let { FilledTonalButton(onClick = onBoton, modifier = Modifier.heightIn(min = 48.dp).testTag("${etiqueta}_boton")) { Text(it) } }
    }
}

/** Los dibujos: una caja con «a = 3» y una flecha, una curva que corta el eje, una lupa sobre una lista. */
@Composable
fun DibujoEstado(dibujo: DibujoVacio, modifier: Modifier) {
    val primario = MaterialTheme.colorScheme.primary
    val suave = MaterialTheme.colorScheme.primaryContainer
    val linea = MaterialTheme.colorScheme.outline
    Canvas(modifier) {
        when (dibujo) {
            DibujoVacio.VARIABLES -> variables(primario, suave, linea)
            DibujoVacio.FUNCIONES -> funciones(primario, suave, linea)
            DibujoVacio.BUSCAR -> buscar(primario, suave, linea)
        }
    }
}

private fun DrawScope.variables(primario: Color, suave: Color, linea: Color) {
    val w = size.width
    val h = size.height
    val g = 3.dp.toPx()
    // dos cajas con nombre (etiqueta arriba) y una tercera en contorno: «lo que aún no hay»
    for ((k, x) in listOf(0.06f, 0.38f, 0.70f).withIndex()) {
        val izq = Offset(w * x, h * 0.30f)
        val tam = Size(w * 0.24f, h * 0.50f)
        if (k < 2) {
            drawRoundRect(suave, izq, tam, CornerRadius(10.dp.toPx()))
            drawRoundRect(primario, izq, tam, CornerRadius(10.dp.toPx()), style = Stroke(g))
            drawLine(primario, Offset(izq.x + tam.width * 0.25f, izq.y + tam.height * 0.55f), Offset(izq.x + tam.width * 0.75f, izq.y + tam.height * 0.55f), g, StrokeCap.Round)
        } else {
            drawRoundRect(linea, izq, tam, CornerRadius(10.dp.toPx()), style = Stroke(g, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(10f, 8f))))
            drawLine(primario, Offset(izq.x + tam.width / 2, izq.y + tam.height * 0.3f), Offset(izq.x + tam.width / 2, izq.y + tam.height * 0.7f), g, StrokeCap.Round)
            drawLine(primario, Offset(izq.x + tam.width * 0.3f, izq.y + tam.height / 2), Offset(izq.x + tam.width * 0.7f, izq.y + tam.height / 2), g, StrokeCap.Round)
        }
        drawCircle(primario, 5.dp.toPx(), Offset(izq.x + tam.width / 2, h * 0.16f))
    }
}

private fun DrawScope.funciones(primario: Color, suave: Color, linea: Color) {
    val w = size.width
    val h = size.height
    val g = 3.dp.toPx()
    drawLine(linea, Offset(0f, h * 0.62f), Offset(w, h * 0.62f), 2.dp.toPx())
    drawLine(linea, Offset(w * 0.2f, h * 0.05f), Offset(w * 0.2f, h * 0.95f), 2.dp.toPx())
    val curva = Path()
    val n = 48
    for (i in 0..n) {
        val t = i / n.toFloat()
        val x = w * (0.04f + 0.92f * t)
        val y = h * (0.62f - 0.42f * sin(t * 5.2f - 0.6f) * (0.5f + t * 0.6f))
        if (i == 0) curva.moveTo(x, y) else curva.lineTo(x, y)
    }
    drawPath(curva, primario, style = Stroke(g, cap = StrokeCap.Round))
    // los cortes con el eje, marcados: lo que buscan Raíces y Gráficos
    for (x in listOf(0.155f, 0.74f)) drawCircle(suave, 7.dp.toPx(), Offset(w * x, h * 0.62f))
    for (x in listOf(0.155f, 0.74f)) drawCircle(primario, 7.dp.toPx(), Offset(w * x, h * 0.62f), style = Stroke(2.dp.toPx()))
}

private fun DrawScope.buscar(primario: Color, suave: Color, linea: Color) {
    val w = size.width
    val h = size.height
    val g = 3.dp.toPx()
    // una lista (renglones) y una lupa encima
    for (k in 0..3) {
        val y = h * (0.18f + 0.2f * k)
        drawRoundRect(if (k == 1) suave else linea.copy(alpha = 0.35f), Offset(w * 0.08f, y), Size(w * (if (k % 2 == 0) 0.62f else 0.5f), h * 0.1f), CornerRadius(6.dp.toPx()))
    }
    val centro = Offset(w * 0.66f, h * 0.45f)
    val r = h * 0.24f
    drawCircle(suave.copy(alpha = 0.6f), r, centro)
    drawCircle(primario, r, centro, style = Stroke(g * 1.3f))
    drawLine(primario, Offset(centro.x + r * 0.7f, centro.y + r * 0.7f), Offset(centro.x + r * 1.5f, centro.y + r * 1.5f), g * 2f, StrokeCap.Round)
}
