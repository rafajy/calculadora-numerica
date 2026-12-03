package es.rafael.calcnumerica.nativa.ui.componentes

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.dominio.Glosario
import es.rafael.calcnumerica.nativa.ui.conIndices

/**
 * Fase 30A (usabilidad, decisión 10): un texto con sus términos técnicos subrayados ([Glosario]); al tocar uno se abre su explicación. El texto no
 * cambia (lo que lee TalkBack y lo que comprueban las pruebas es el mismo); solo se añaden los enlaces.
 */
@Composable
fun TextoConGlosario(texto: String, style: TextStyle, modifier: Modifier = Modifier, color: Color = Color.Unspecified) {
    var abierto by remember { mutableStateOf<Glosario.Termino?>(null) }
    val base = texto.conIndices()
    val enlace = TextLinkStyles(SpanStyle(textDecoration = TextDecoration.Underline, color = MaterialTheme.colorScheme.primary))
    val conEnlaces: AnnotatedString = remember(base, enlace) {
        val hallazgos = Glosario.buscar(base.text)
        if (hallazgos.isEmpty()) base else buildAnnotatedString {
            append(base)
            for (h in hallazgos) addLink(LinkAnnotation.Clickable("glo_${h.termino.name}", enlace) { abierto = h.termino }, h.inicio, h.fin)
        }
    }
    Text(conEnlaces, style = style, color = color, modifier = modifier)
    abierto?.let { t ->
        AlertDialog(
            onDismissRequest = { abierto = null },
            title = { Text(stringResource(t.titulo)) },
            text = { Text(stringResource(t.def).conIndices(), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.testTag("glosario_def")) },
            confirmButton = { TextButton(onClick = { abierto = null }, modifier = Modifier.testTag("glosario_cerrar")) { Text(stringResource(R.string.glo_cerrar)) } },
            modifier = Modifier.testTag("glosario_${t.name.lowercase()}"),
        )
    }
}
