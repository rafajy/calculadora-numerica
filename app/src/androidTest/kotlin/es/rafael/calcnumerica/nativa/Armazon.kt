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

/** Toca el ejemplo [etiqueta] (los ejemplos van debajo de Calcular o, con el formulario plegado, después del resultado). */
fun SemanticsNodeInteractionsProvider.tocarEjemplo(etiqueta: String) {
    if (hay("fila_ejemplos")) onNodeWithTag("fila_ejemplos").performScrollTo()
    onNodeWithTag(etiqueta).performScrollTo().performClick()
}
