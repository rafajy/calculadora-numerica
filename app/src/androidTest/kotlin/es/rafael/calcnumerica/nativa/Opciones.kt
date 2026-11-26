package es.rafael.calcnumerica.nativa

import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.SemanticsNodeInteractionsProvider
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import es.rafael.calcnumerica.nativa.ui.componentes.ETIQUETA_OPCIONES

/** Despliega las «Opciones» del formulario (fase 16D: plegadas al empezar), si la pantalla las tiene y están plegadas. */
fun SemanticsNodeInteractionsProvider.abrirOpciones() {
    // fase 29C: tras calcular, el formulario (con sus opciones) está plegado
    if (onAllNodesWithTag(ETIQUETA_OPCIONES).fetchSemanticsNodes().isEmpty()) abrirFormulario()
    if (onAllNodesWithTag(ETIQUETA_OPCIONES).fetchSemanticsNodes().isEmpty()) return
    if (onAllNodesWithTag("opciones_contenido").fetchSemanticsNodes().isNotEmpty()) return
    onNodeWithTag(ETIQUETA_OPCIONES).performScrollTo().performClick()
}

/** Un campo de las «Opciones»: las despliega antes si hace falta. */
fun SemanticsNodeInteractionsProvider.opcion(etiqueta: String): SemanticsNodeInteraction {
    abrirOpciones()
    return onNodeWithTag(etiqueta)
}
