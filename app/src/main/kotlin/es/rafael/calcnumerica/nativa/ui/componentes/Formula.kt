package es.rafael.calcnumerica.nativa.ui.componentes

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import es.rafael.calcnumerica.core.expr.FormulaCajas
import es.rafael.calcnumerica.core.expr.FormulaCajas.Caja
import es.rafael.calcnumerica.nativa.dominio.FormatoActual
import es.rafael.calcnumerica.nativa.ui.theme.FamiliaInter

/**
 * Fase 30A (usabilidad, decisión 15): una fórmula en notación matemática, dibujada a partir de las cajas de [FormulaCajas] (fracciones apiladas,
 * potencias, raíces con su barra, delimitadores del alto de lo que encierran). Si es más ancha que el sitio, se desliza a lo ancho. TalkBack lee el
 * texto escrito ([descripcion]), no los trozos.
 */
@Composable
fun Formula(caja: Caja, descripcion: String, modifier: Modifier = Modifier, tamano: TextUnit = 22.sp, color: Color = LocalContentColor.current) {
    Box(modifier.horizontalScroll(rememberScrollState()).semantics(mergeDescendants = true) { contentDescription = descripcion }) {
        Dibujar(caja, tamano, color)
    }
}

/** La fórmula de [texto], si se puede leer y no es solo un número o un nombre suelto (ahí no aporta nada); si no, nada. */
@Composable
fun FormulaDe(texto: String, modifier: Modifier = Modifier, prefijo: String? = null, tamano: TextUnit = 22.sp, etiqueta: String = "formula") {
    val caja = remember(texto, prefijo) {
        FormulaCajas.deTexto(texto)?.takeIf { it !is FormulaCajas.Texto }?.let { c ->
            if (prefijo == null) c else FormulaCajas.Fila(listOf(FormulaCajas.Texto(prefijo, FormulaCajas.TipoTexto.FUNCION), FormulaCajas.Texto("=", FormulaCajas.TipoTexto.OPERADOR), c))
        }
    } ?: return
    Formula(caja, texto, modifier.testTag(etiqueta), tamano)
}

private fun alta(c: Caja): Boolean = when (c) {
    is FormulaCajas.Fraccion, is FormulaCajas.Matriz -> true
    is FormulaCajas.Fila -> c.hijos.any { alta(it) }
    is FormulaCajas.Potencia -> alta(c.base) || alta(c.exp)
    is FormulaCajas.Subindice -> alta(c.base)
    is FormulaCajas.Raiz -> alta(c.dentro)
    is FormulaCajas.Delimitado -> alta(c.dentro)
    is FormulaCajas.Texto -> false
}

@Composable
private fun Dibujar(c: Caja, t: TextUnit, color: Color) {
    when (c) {
        is FormulaCajas.Texto -> {
            val texto = if (c.tipo == FormulaCajas.TipoTexto.NUMERO) c.texto.replace('.', FormatoActual.formato.separador) else c.texto
            val margen = if (c.tipo == FormulaCajas.TipoTexto.OPERADOR) Modifier.padding(horizontal = (t.value * 0.22f).dp) else Modifier
            Text(texto, fontSize = t, color = color, fontFamily = FamiliaInter, fontStyle = if (c.tipo == FormulaCajas.TipoTexto.VARIABLE) FontStyle.Italic else FontStyle.Normal, modifier = margen, softWrap = false, maxLines = 1)
        }
        is FormulaCajas.Fila -> Row(verticalAlignment = Alignment.CenterVertically) { for (h in c.hijos) Dibujar(h, t, color) }
        is FormulaCajas.Fraccion -> Column(Modifier.width(IntrinsicSize.Max).padding(horizontal = 2.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Dibujar(c.num, t * 0.85f, color)
            Box(Modifier.fillMaxWidth().padding(vertical = 2.dp).height(1.5.dp).background(color))
            Dibujar(c.den, t * 0.85f, color)
        }
        is FormulaCajas.Potencia -> Row(verticalAlignment = Alignment.Top) {
            Dibujar(c.base, t, color)
            Box(Modifier.padding(start = 1.dp).offset(y = (-t.value * 0.18f).dp)) { Dibujar(c.exp, t * 0.68f, color) }
        }
        is FormulaCajas.Subindice -> Row(verticalAlignment = Alignment.Bottom) {
            Dibujar(c.base, t, color)
            Box(Modifier.padding(start = 1.dp)) { Dibujar(c.sub, t * 0.68f, color) }
        }
        is FormulaCajas.Raiz -> Row(verticalAlignment = Alignment.Top) {
            c.indice?.let { Box(Modifier.padding(top = 2.dp)) { Dibujar(it, t * 0.55f, color) } }
            val signo = with(LocalDensity.current) { (t.toPx() * 0.6f) }
            Box(
                Modifier.drawBehind {
                    val g = 1.5.dp.toPx()
                    val p = Path().apply {
                        moveTo(0f, size.height * 0.62f)
                        lineTo(signo * 0.28f, size.height * 0.52f)
                        lineTo(signo * 0.55f, size.height - g)
                        lineTo(signo * 0.9f, g / 2)
                        lineTo(size.width, g / 2)
                    }
                    drawPath(p, color, style = Stroke(width = g))
                }.padding(start = with(LocalDensity.current) { signo.toDp() } + 2.dp, top = 3.dp, end = 2.dp),
            ) { Dibujar(c.dentro, t, color) }
        }
        is FormulaCajas.Delimitado -> if (!alta(c.dentro)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Dibujar(FormulaCajas.Texto(c.abre, FormulaCajas.TipoTexto.SIMBOLO), t, color)
                Dibujar(c.dentro, t, color)
                Dibujar(FormulaCajas.Texto(c.cierra, FormulaCajas.TipoTexto.SIMBOLO), t, color)
            }
        } else {
            Row(Modifier.height(IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically) {
                Delimitador(c.abre, t, color, izquierdo = true)
                Dibujar(c.dentro, t, color)
                Delimitador(c.cierra, t, color, izquierdo = false)
            }
        }
        is FormulaCajas.Matriz -> Row(Modifier.height(IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically) {
            Delimitador("(", t, color, izquierdo = true)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                for (f in c.filas) Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) { for (x in f) Dibujar(x, t * 0.9f, color) }
            }
            Delimitador(")", t, color, izquierdo = false)
        }
    }
}

/** Un paréntesis, una barra o un suelo/techo del alto de lo que encierra. */
@Composable
private fun Delimitador(cual: String, t: TextUnit, color: Color, izquierdo: Boolean) {
    val ancho = (t.value * 0.4f).dp
    Canvas(Modifier.width(ancho).fillMaxHeight().padding(vertical = 2.dp)) {
        val g = 1.5.dp.toPx()
        val w = size.width
        val h = size.height
        when (cual) {
            "(", ")" -> drawArc(color, if (izquierdo) 110f else -70f, 140f, false, topLeft = Offset(if (izquierdo) w * 0.25f else -w * 0.25f, 0f), size = Size(w, h), style = Stroke(g))
            "|" -> drawLine(color, Offset(w / 2, 0f), Offset(w / 2, h), g)
            "⌊", "⌋", "⌈", "⌉" -> {
                val x = if (izquierdo) w * 0.3f else w * 0.7f
                val x2 = if (izquierdo) w * 0.85f else w * 0.15f
                drawLine(color, Offset(x, 0f), Offset(x, h), g)
                val y = if (cual == "⌊" || cual == "⌋") h else 0f
                drawLine(color, Offset(x, y), Offset(x2, y), g)
            }
            else -> drawLine(color, Offset(w / 2, 0f), Offset(w / 2, h), g)
        }
    }
}
