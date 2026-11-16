package es.rafael.calcnumerica.nativa

import androidx.compose.ui.test.SemanticsNodeInteractionsProvider
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo

/** Fase 20E: elige el ejemplo [etiqueta]; si los ejemplos están plegados («Ejemplos (N)», cerrada al empezar), abre antes la sección. */
internal fun SemanticsNodeInteractionsProvider.elegirEjemplo(etiqueta: String) {
    if (onAllNodesWithTag(etiqueta).fetchSemanticsNodes().isEmpty()) onNodeWithTag("seccion_ejemplos").performScrollTo().performClick()
    onNodeWithTag(etiqueta).performScrollTo().performClick()
}
