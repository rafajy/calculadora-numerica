package android.view

/** Capa de compatibilidad (ordenador): un ordenador no vibra. */
object HapticFeedbackConstants {
    const val KEYBOARD_TAP = 3
}

/** Capa de compatibilidad (ordenador): la vista no hace nada al pedirle vibrar. */
class View {
    @Suppress("UNUSED_PARAMETER", "FunctionOnlyReturningConstant")
    fun performHapticFeedback(constante: Int): Boolean = false
}
