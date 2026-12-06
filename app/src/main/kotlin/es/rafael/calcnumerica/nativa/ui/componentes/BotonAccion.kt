package es.rafael.calcnumerica.nativa.ui.componentes

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import es.rafael.calcnumerica.nativa.ui.conIndices

/**
 * Fase 30E (usabilidad, U14): una acción del resultado (Guardar, CSV, Informe PDF, Copiar, Abrir en…) como botón tonal con su [icono] y su
 * [texto], en lugar de un enlace de texto pequeño. Al menos 48 dp de alto; [etiquetaTest] es la de siempre y el icono es `icono_<etiquetaTest>`
 * (decorativo: TalkBack lee el texto). [modifier], para colocarlo en una rejilla ([RejillaAcciones]).
 */
@Composable
fun BotonAccion(texto: String, icono: ImageVector, etiquetaTest: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    FilledTonalButton(
        onClick = onClick, enabled = enabled, contentPadding = PaddingValues(start = 12.dp, end = 14.dp),
        modifier = modifier.padding(horizontal = 3.dp).heightIn(min = 48.dp).testTag(etiquetaTest),
    ) {
        Icon(icono, contentDescription = null, modifier = Modifier.size(18.dp).testTag("icono_$etiquetaTest"))
        Spacer(Modifier.width(6.dp))
        Text(texto.conIndices(), maxLines = 2, fontSize = 13.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}
