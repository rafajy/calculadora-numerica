package es.rafael.calcnumerica.nativa.escritorio

import androidx.compose.ui.input.key.Key
import es.rafael.calcnumerica.nativa.datos.AjustesApp

/** Lo que pide un atajo de teclado en la versión de ordenador. */
enum class Atajo {
    /** Intro solo: Calcular, salvo en un campo de varias líneas (allí es un salto de línea). */
    CALCULAR_INTRO,

    /** Ctrl+Intro: Calcular siempre. */
    CALCULAR,

    /** Escape: lo que en Android es «Atrás» (cerrar el teclado de la app, un diálogo, volver a la pantalla anterior). */
    ATRAS,

    /** Ctrl + / Ctrl −: la escala de la interfaz un paso arriba o abajo (los de Ajustes); Ctrl 0: la normal. */
    AMPLIAR,
    REDUCIR,
    TAMANO_NORMAL,

    /** F11: pantalla completa (y volver). */
    PANTALLA_COMPLETA,
}

/**
 * Los atajos de teclado de la versión de ordenador: qué [Atajo] es cada tecla. Ctrl vale también por la tecla Comando de macOS (quien llama
 * pasa `ctrl = Ctrl o Comando`). Una tecla que no es atajo da `null` y sigue su camino (se escribe en el campo, mueve el foco…).
 */
object AtajosTeclado {
    private val intro = setOf(Key.Enter, Key.NumPadEnter)
    private val mas = setOf(Key.Plus, Key.Equals, Key.NumPadAdd)
    private val menos = setOf(Key.Minus, Key.NumPadSubtract)
    private val cero = setOf(Key.Zero, Key.NumPad0)

    /** El atajo de [tecla] con esos modificadores, o `null`. */
    fun de(tecla: Key, ctrl: Boolean, alt: Boolean, shift: Boolean): Atajo? {
        if (alt) return null
        return when {
            tecla == Key.Escape && !ctrl && !shift -> Atajo.ATRAS
            tecla == Key.F11 && !ctrl && !shift -> Atajo.PANTALLA_COMPLETA
            tecla in intro && !shift -> if (ctrl) Atajo.CALCULAR else Atajo.CALCULAR_INTRO
            // Ctrl + en el teclado español es Ctrl y la tecla «+» (sin Mayúsculas); en el inglés, Ctrl y «=» (con o sin Mayúsculas)
            ctrl && tecla in mas -> Atajo.AMPLIAR
            ctrl && tecla in menos && !shift -> Atajo.REDUCIR
            ctrl && tecla in cero && !shift -> Atajo.TAMANO_NORMAL
            else -> null
        }
    }

    /** La escala de la interfaz tras [atajo], por los pasos de Ajustes ([AjustesApp.ESCALAS]) sin salirse de ellos. */
    fun escala(actual: Float, atajo: Atajo): Float {
        val pasos = AjustesApp.ESCALAS
        val i = pasos.indexOf(actual).takeIf { it >= 0 } ?: pasos.indexOf(1f)
        return when (atajo) {
            Atajo.AMPLIAR -> pasos[(i + 1).coerceAtMost(pasos.lastIndex)]
            Atajo.REDUCIR -> pasos[(i - 1).coerceAtLeast(0)]
            Atajo.TAMANO_NORMAL -> 1f
            else -> actual
        }
    }
}
