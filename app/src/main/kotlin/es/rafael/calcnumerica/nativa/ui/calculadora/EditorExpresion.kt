package es.rafael.calcnumerica.nativa.ui.calculadora

import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.Key
import es.rafael.calcnumerica.nativa.ui.theme.formaContenido
import es.rafael.calcnumerica.nativa.ui.recorrido.objetivoRecorrido
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.RoundedCornerShape
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.ui.theme.EstiloNumerico
import kotlin.math.roundToInt

/**
 * Editor de la expresión, con DOS modos (riesgo R5 de PLAN.md):
 *
 * - **Propio** (por defecto): el texto se dibuja con `Text` y el cursor con una barra superpuesta colocada con
 *   `TextLayoutResult.getCursorRect`. Nada en él es un campo de texto del sistema, así que NUNCA abre el
 *   teclado de Android y el cursor se ve siempre (un `BasicTextField` en `readOnly` lo oculta). Un toque
 *   coloca el cursor.
 * - **Sistema** (a petición, botón del teclado): un `BasicTextField` con el foco, sin mayúsculas automáticas
 *   ni corrector, sobre el MISMO estado.
 */
@Composable
fun EditorExpresion(
    editor: TextoEditable,
    tecladoSistema: Boolean,
    onCursor: (Int) -> Unit,
    onTexto: (String, Int) -> Unit,
    onCalcular: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val forma = formaContenido(8.dp)
    val estilo = EstiloNumerico.copy(fontSize = 20.sp, color = MaterialTheme.colorScheme.onSurface)
    val descripcion = stringResource(R.string.editor_descripcion)
    val marco = modifier
        .fillMaxWidth()
        .heightIn(min = 56.dp, max = 96.dp)
        .clip(forma)
        .border(1.dp, MaterialTheme.colorScheme.outline, forma)
        .semantics { contentDescription = descripcion }
    if (tecladoSistema) {
        EditorDelSistema(editor, estilo, onTexto, onCalcular, marco)
    } else {
        EditorPropio(editor, estilo, onCursor, marco)
    }
}

@Composable
private fun EditorPropio(
    editor: TextoEditable,
    estilo: androidx.compose.ui.text.TextStyle,
    onCursor: (Int) -> Unit,
    modifier: Modifier,
) {
    var ultima by remember { mutableStateOf<TextLayoutResult?>(null) }
    // el layout llega un fotograma DESPUÉS del texto: solo vale si es el de este texto (si no, getCursorRect falla)
    val disposicion = ultima?.takeIf { it.layoutInput.text.text == editor.texto }
    val desplazamiento = rememberScrollState()
    val ayuda = stringResource(R.string.editor_ayuda)
    val cursorColor = MaterialTheme.colorScheme.primary
    val densidad = LocalDensity.current
    // el cursor siempre a la vista: si queda fuera del visor, se desplaza hasta él
    LaunchedEffect(editor.cursor, editor.texto, disposicion) {
        val d = disposicion ?: return@LaunchedEffect
        val r = d.getCursorRect(editor.cursor.coerceIn(0, editor.texto.length))
        val margen = with(densidad) { 12.dp.roundToPx() }
        val visorAlto = desplazamiento.viewportSize
        val inferior = r.bottom.roundToInt() + 2 * margen
        if (visorAlto > 0 && inferior > desplazamiento.value + visorAlto) desplazamiento.scrollTo(inferior - visorAlto)
        else if (r.top.roundToInt() < desplazamiento.value) desplazamiento.scrollTo(r.top.roundToInt())
    }
    Box(modifier.verticalScroll(desplazamiento).objetivoRecorrido("editor_propio").testTag("editor_propio")) {
        Box(
            Modifier
                .fillMaxWidth()
                .padding(12.dp)
                .pointerInput(editor.texto) {
                    detectTapGestures { posicion -> disposicion?.let { onCursor(it.getOffsetForPosition(posicion)) } }
                },
        ) {
            if (editor.texto.isEmpty()) {
                Text(ayuda, style = estilo.copy(color = MaterialTheme.colorScheme.onSurfaceVariant), modifier = Modifier.testTag("editor_ayuda"))
            }
            BasicText(editor.texto, style = estilo, onTextLayout = { ultima = it }, modifier = Modifier.testTag("editor_texto"))
            disposicion?.let { d ->
                val r = d.getCursorRect(editor.cursor.coerceIn(0, editor.texto.length))
                Box(
                    Modifier
                        .offset { IntOffset(r.left.roundToInt(), r.top.roundToInt()) }
                        .size(with(densidad) { 2.dp }, with(densidad) { r.height.toDp() })
                        .background(cursorColor)
                        .testTag("cursor_editor"),
                )
            }
        }
    }
}

/**
 * El campo del teclado de Android. Un `BasicTextField` exige que su valor se actualice de forma SÍNCRONA: si se le pasa un valor que viene de
 * un `StateFlow` (que llega a la composición un instante después), una pulsación rápida se procesa contra el valor viejo y el eco atrasado de la
 * anterior lo pisa: el carácter «no entra», a veces sí y a veces no según la velocidad (error visto en el móvil). Además, reconstruir el
 * `TextFieldValue` en cada recomposición pierde la región de composición del teclado (autocorrector, predicción).
 *
 * Por eso el campo tiene su PROPIO `TextFieldValue` local, que se cambia al instante en `onValueChange` (conservando la composición) y se
 * envía al ViewModel; lo que vuelve del ViewModel solo se aplica si es un cambio de FUERA (una tecla propia, deshacer, un reciente), no el eco de
 * lo que el propio campo ya envió: se recuerdan los textos enviados y el eco de cualquiera de ellos se descarta.
 */
@Composable
private fun EditorDelSistema(
    editor: TextoEditable,
    estilo: androidx.compose.ui.text.TextStyle,
    onTexto: (String, Int) -> Unit,
    onCalcular: () -> Unit,
    modifier: Modifier,
) {
    val foco = remember { FocusRequester() }
    val teclado = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) {
        foco.requestFocus()
        teclado?.show()
    }
    var valor by remember { mutableStateOf(TextFieldValue(editor.texto, TextRange(editor.cursor))) }
    val enviados = remember { ArrayDeque<String>() }
    LaunchedEffect(editor.texto, editor.cursor) {
        val i = enviados.indexOfLast { it == editor.texto }
        if (i >= 0) {
            // el eco de algo que el propio campo envió (puede ser uno atrasado: ya hay texto más nuevo en el campo): se descarta hasta él
            repeat(i + 1) { enviados.removeFirst() }
        } else {
            // un cambio de fuera (una tecla de la calculadora, deshacer, un reciente…)
            enviados.clear()
            if (valor.text != editor.texto || valor.selection.start != editor.cursor || !valor.selection.collapsed) {
                valor = TextFieldValue(editor.texto, TextRange(editor.cursor))
            }
        }
    }
    // ordenador y web (donde hay registro de atajos de teclado): Intro calcula, como «Ir» en el teclado del móvil; Mayúsculas+Intro añade
    // una línea. En Android no hay registro y no cambia nada (el teclado físico de un móvil hace lo de siempre)
    val conAtajos = es.rafael.calcnumerica.nativa.ui.LocalAtajos.current != null
    val calcular by rememberUpdatedState(onCalcular)
    val intro = if (!conAtajos) Modifier else Modifier.onPreviewKeyEvent { e ->
        val esIntro = e.key == Key.Enter || e.key == Key.NumPadEnter
        if (e.type == KeyEventType.KeyDown && esIntro && !e.isShiftPressed) {
            calcular()
            true
        } else {
            false
        }
    }
    BasicTextField(
        value = valor,
        onValueChange = { nuevo ->
            val cambio = nuevo.text != valor.text || nuevo.selection != valor.selection
            valor = nuevo
            if (cambio) {
                enviados.addLast(nuevo.text)
                while (enviados.size > 64) enviados.removeFirst()
                onTexto(nuevo.text, nuevo.selection.start)
            }
        },
        textStyle = estilo,
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.None,
            autoCorrectEnabled = false,
            keyboardType = KeyboardType.Text,
            imeAction = ImeAction.Go,
        ),
        keyboardActions = KeyboardActions(onGo = { onCalcular() }),
        modifier = modifier.padding(12.dp).focusRequester(foco).then(intro).testTag("editor_sistema"),
    )
}
