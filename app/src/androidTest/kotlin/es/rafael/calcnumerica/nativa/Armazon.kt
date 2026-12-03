package es.rafael.calcnumerica.nativa

import androidx.compose.ui.test.SemanticsNodeInteractionsProvider
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo

/*
 * Fase 29A: ayudas para las pantallas con el armazón común (`PantallaModulo`): tras calcular, el formulario queda plegado en una línea de resumen,
 * y las gráficas de un resultado van en un carrusel (solo la de la pestaña elegida está compuesta).
 */

private fun SemanticsNodeInteractionsProvider.hay(etiqueta: String) = onAllNodesWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

/** Si el formulario está plegado, lo abre (toca su resumen). */
fun SemanticsNodeInteractionsProvider.abrirFormulario() {
    if (hay("formulario_resumen")) onNodeWithTag("formulario_resumen").performScrollTo().performClick()
}

/** Muestra la gráfica [etiqueta] del carrusel (toca su pestaña, si hay varias). */
fun SemanticsNodeInteractionsProvider.verGrafica(etiqueta: String) {
    if (hay("pestana_$etiqueta")) onNodeWithTag("pestana_$etiqueta").performScrollTo().performClick()
}

/**
 * Toca el ejemplo [etiqueta]: los ejemplos van debajo de Calcular (o, con el formulario plegado, después del resultado), plegados en una línea que
 * hay que desplegar primero (salvo que el módulo tenga uno solo).
 */
fun SemanticsNodeInteractionsProvider.tocarEjemplo(etiqueta: String) {
    if (!hay(etiqueta) && hay("seccion_ejemplos")) onNodeWithTag("seccion_ejemplos").performScrollTo().performClick()
    onNodeWithTag(etiqueta).performScrollTo().performClick()
}

/**
 * Fase 29C: un nodo del formulario de un módulo con el armazón común; si el formulario está plegado (tras calcular), lo abre antes (es lo que haría
 * quien usa la app: «Cambiar los datos»).
 */
fun SemanticsNodeInteractionsProvider.enFormulario(etiqueta: String, useUnmergedTree: Boolean = false): androidx.compose.ui.test.SemanticsNodeInteraction {
    if (!hay(etiqueta)) {
        // una gráfica del carrusel que no es la de la pestaña elegida: se elige su pestaña; si no, es del formulario plegado
        if (hay("pestana_$etiqueta")) verGrafica(etiqueta) else abrirFormulario()
    }
    // fase 29D: un ejemplo, dentro de la línea de ejemplos plegada
    if (!hay(etiqueta) && hay("seccion_ejemplos")) onNodeWithTag("seccion_ejemplos").performScrollTo().performClick()
    // fase 30A: un dato que el método no usa, dentro de «Otros datos de otros métodos», plegada
    if (!hay(etiqueta) && hay("otros_datos")) onNodeWithTag("otros_datos").performScrollTo().performClick()
    return onNodeWithTag(etiqueta, useUnmergedTree)
}

/** Fase 29C: «Guardar» la salida [k] del resultado [sufijo]: con varias salidas, Guardar es un menú y la salida, una de sus opciones. */
fun SemanticsNodeInteractionsProvider.guardarSalida(sufijo: String, k: Int) {
    if (!hay("boton_guardar${sufijo}_$k") && hay("boton_guardar$sufijo")) onNodeWithTag("boton_guardar$sufijo").performScrollTo().performClick()
    onNodeWithTag("boton_guardar${sufijo}_$k").let { if (hay("boton_guardar$sufijo")) it.performClick() else it.performScrollTo().performClick() }
}

/**
 * Fase 29C: ¿[b] es al menos tan alto como el marco [dentro] y se ve una parte? Un resultado más alto que la pantalla (la tarjeta en su panel, en
 * horizontal) no puede empezar dentro del marco después de desplazarse hasta él: basta con que se vea.
 */
fun masAltoQueElMarco(b: androidx.compose.ui.unit.DpRect, dentro: androidx.compose.ui.unit.DpRect): Boolean =
    b.bottom - b.top >= dentro.bottom - dentro.top - androidx.compose.ui.unit.Dp(1f) && b.bottom > dentro.top && b.top < dentro.bottom
