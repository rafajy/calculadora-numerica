package es.rafael.calcnumerica.nativa.ui.componentes

import es.rafael.calcnumerica.nativa.plataforma.portapapeles
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.heightIn
import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.sp
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.Latex
import es.rafael.calcnumerica.core.common.Markdown
import es.rafael.calcnumerica.nativa.R

/**
 * Fase 25I (PH06): el resultado de cualquier módulo como texto LaTeX o Markdown, con todas las cifras (la ida y vuelta conserva el double). Con
 * varias salidas, cada una lleva su nombre (un comentario `%` en LaTeX, negrita en Markdown).
 */
object CopiaResultado {
    fun latex(v: ConSalidas): String {
        val s = v.salidas()
        if (s.size == 1) return Latex.valor(s[0].valor)
        return s.joinToString("\n\n") { "% ${it.nombre}\n" + Latex.valor(it.valor) }
    }

    fun markdown(v: ConSalidas): String {
        val s = v.salidas()
        if (s.size == 1) return Markdown.valor(s[0].valor)
        return s.joinToString("\n\n") { sal ->
            val t = Markdown.valor(sal.valor)
            "**${Markdown.escapar(sal.nombre)}**" + if ('\n' in t || t.startsWith("|")) "\n\n$t" else ": $t"
        }
    }
}

/**
 * «Copiar ▾» de la tarjeta de resultado: un menú con «Como LaTeX» y «Como Markdown». Va en la misma fila que «Informe PDF», para que la tarjeta no
 * crezca (una fila más la sacaba del marco en 320×640 y movía el desplazamiento automático de Comparaciones).
 */
@Composable
fun BotonCopiar(valor: ConSalidas, sufijo: String) = BotonCopiarTexto({ CopiaResultado.latex(valor) }, { CopiaResultado.markdown(valor) }, sufijo)

/** «Copiar ▾» con los textos ya armados ([latex] y [markdown], al pulsar): lo usan también los módulos que dibujan su resultado a mano (rft 3). */
@Composable
fun BotonCopiarTexto(latex: () -> String, markdown: () -> String, sufijo: String) {
    val contexto = LocalContext.current
    var copiado by remember { mutableStateOf<Int?>(null) }
    var abierto by remember { mutableStateOf(false) }
    val nombreClip = stringResource(R.string.res_portapapeles)
    fun copiar(texto: String, etiqueta: Int) {
        portapapeles(contexto)?.setPrimaryClip(ClipData.newPlainText(nombreClip, texto))
        copiado = etiqueta
        abierto = false
    }
    Column {
        Box {
            BotonAccion(stringResource(R.string.res_copiar), androidx.compose.material.icons.Icons.Outlined.ContentCopy, "boton_copiar$sufijo") { abierto = true } // fase 30E
            DropdownMenu(expanded = abierto, onDismissRequest = { abierto = false }) {
                DropdownMenuItem(text = { Text(stringResource(R.string.res_copiar_latex)) }, onClick = { copiar(latex(), R.string.res_copiado_latex) }, modifier = Modifier.testTag("boton_latex$sufijo"))
                DropdownMenuItem(text = { Text(stringResource(R.string.res_copiar_markdown)) }, onClick = { copiar(markdown(), R.string.res_copiado_markdown) }, modifier = Modifier.testTag("boton_markdown$sufijo"))
            }
        }
        copiado?.let { Text(stringResource(it), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("copiado$sufijo")) }
    }
}
