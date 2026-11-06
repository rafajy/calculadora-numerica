package es.rafael.calcnumerica.nativa.ui.componentes

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue

/**
 * El valor de un campo de texto cuyo texto vive en un ViewModel (un `StateFlow`), con las dos protecciones que un `TextField` necesita para no
 * perder pulsaciones del teclado de Android:
 *
 * - Un `TextField` exige que su valor se actualice de forma SÍNCRONA. Un valor que llega del `StateFlow` llega un instante después, y una
 *   pulsación rápida se procesa contra el valor viejo: el eco atrasado de la anterior pisa el texto y «el carácter no entra», a veces sí y a
 *   veces no según la velocidad de escritura.
 * - Reconstruir un `TextFieldValue` en cada recomposición pierde la región de composición del teclado (autocorrector, predicción).
 *
 * Por eso aquí el campo tiene su PROPIO [TextFieldValue] local, que se actualiza al instante en `onValueChange` (conservando la composición) y se
 * comunica con [alCambiar]; lo que vuelve del ViewModel en [texto] solo se aplica si es un cambio de FUERA (otro botón, «Ejemplo», cargar una
 * variable…), no el eco de un texto que el propio campo ya envió (se recuerdan los textos enviados y se descarta el eco de cualquiera de ellos).
 *
 * @return el valor para el campo y su `onValueChange`.
 */
@Composable
fun rememberCampoSincrono(texto: String, alCambiar: (String) -> Unit): Pair<TextFieldValue, (TextFieldValue) -> Unit> {
    var valor by remember { mutableStateOf(TextFieldValue(texto, TextRange(texto.length))) }
    val enviados = remember { ArrayDeque<String>() }
    val avisar by rememberUpdatedState(alCambiar)
    LaunchedEffect(texto) {
        val i = enviados.indexOfLast { it == texto }
        if (i >= 0) {
            repeat(i + 1) { enviados.removeFirst() }
        } else {
            enviados.clear()
            if (valor.text != texto) valor = TextFieldValue(texto, TextRange(texto.length))
        }
    }
    return valor to { nuevo ->
        val cambioDeTexto = nuevo.text != valor.text
        valor = nuevo
        if (cambioDeTexto) {
            enviados.addLast(nuevo.text)
            while (enviados.size > 64) enviados.removeFirst()
            avisar(nuevo.text)
        }
    }
}
