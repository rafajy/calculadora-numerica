package es.rafael.calcnumerica.nativa.ui.componentes

import es.rafael.calcnumerica.nativa.ui.theme.formaContenido
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import es.rafael.calcnumerica.core.common.ComparacionExacta
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.sesion.ValoresExactos
import es.rafael.calcnumerica.nativa.ui.conCifras
import es.rafael.calcnumerica.nativa.ui.conIndices
import es.rafael.calcnumerica.nativa.ui.theme.EstiloNumerico
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Los valores exactos de la sesión (fase 19B); `null` = la tarjeta no ofrece comparar (pruebas de un componente suelto, diagnóstico). */
val LocalValoresExactos = staticCompositionLocalOf<ValoresExactos?> { null }

/**
 * Fase 19B: «Comparar con el valor exacto» en la tarjeta de un resultado. Se escribe el exacto (una expresión, con las variables del proyecto) y se
 * muestra el error real, absoluto y relativo, junto al estimado, cuántas veces es el uno del otro y si la estimación es honesta; si el real supera
 * claramente al estimado, un aviso lo dice. El exacto se guarda por módulo ([clave]): al recalcular se compara otra vez.
 */
@Composable
internal fun CompararConExacto(resultado: Resultado.Exito<ConSalidas>, clave: String) {
    val exactos = LocalValoresExactos.current ?: return
    val aplicado = exactos.texto(clave)
    var abierto by rememberSaveable(clave) { mutableStateOf(aplicado.isNotEmpty()) }
    var escrito by rememberSaveable(clave) { mutableStateOf(aplicado) }
    var estado by remember { mutableStateOf<ValoresExactos.Estado?>(null) }
    LaunchedEffect(resultado, aplicado) {
        // la expresión del exacto puede ser cara (una integral): fuera del hilo de la interfaz
        estado = if (aplicado.isEmpty()) null else withContext(Dispatchers.Default) { exactos.comparar(aplicado, resultado) }
    }
    if (!abierto) {
        TextButton(onClick = { abierto = true }, modifier = Modifier.heightIn(min = 48.dp).testTag("comparar_exacto$clave")) { Text(stringResource(R.string.exacto_comparar)) }
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth().testTag("seccion_exacto$clave")) {
        CampoTexto(stringResource(R.string.exacto_campo), escrito, "campo_exacto$clave", ayuda = stringResource(R.string.exacto_ayuda)) { escrito = it }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { exactos.aplicar(clave, escrito) }, modifier = Modifier.heightIn(min = 48.dp).testTag("boton_exacto$clave")) { Text(stringResource(R.string.exacto_boton)) }
            TextButton(
                onClick = {
                    exactos.aplicar(clave, "")
                    escrito = ""
                    abierto = false
                },
                modifier = Modifier.testTag("quitar_exacto$clave"),
            ) { Text(stringResource(R.string.exacto_quitar)) }
        }
        when (val e = estado) {
            null -> Unit
            is ValoresExactos.Estado.NoValido -> Text(
                stringResource(R.string.exacto_no_valido, e.mensaje).conIndices(),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.testTag("error_exacto$clave"),
            )
            is ValoresExactos.Estado.Comparado -> Comparacion(e.comparacion, varias = resultado.valor.salidas().size > 1, clave)
        }
    }
}

@Composable
private fun Comparacion(c: ComparacionExacta.Comparada, varias: Boolean, clave: String) {
    val colores = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (varias) Text(stringResource(R.string.exacto_salida, c.salida).conIndices(), style = MaterialTheme.typography.labelMedium, color = colores.onSurfaceVariant)
        Column(Modifier.testTag("dato_error_real$clave")) {
            Text(stringResource(R.string.exacto_error_real), style = MaterialTheme.typography.labelSmall, color = colores.onSurfaceVariant)
            Text(
                stringResource(R.string.exacto_error_real_valor, c.absoluto.conCifras(3), c.relativo?.conCifras(3) ?: stringResource(R.string.res_sin_dato)),
                style = EstiloNumerico,
            )
        }
        val cociente = c.cociente?.let { stringResource(R.string.exacto_cociente, it.conCifras(2)) }
        val veredicto = when (c.veredicto) {
            null -> stringResource(R.string.exacto_sin_estimado)
            ComparacionExacta.Veredicto.HONESTA ->
                if (c.estimado != null && c.absoluto > c.estimado!!) stringResource(R.string.exacto_redondeo) else stringResource(R.string.exacto_honesta)
            ComparacionExacta.Veredicto.CERCANA -> stringResource(R.string.exacto_cercana)
            ComparacionExacta.Veredicto.OPTIMISTA -> null
        }
        if (veredicto != null) {
            Text(listOfNotNull(cociente, veredicto).joinToString("; ").replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("veredicto_exacto$clave"))
        } else {
            // el real supera claramente al estimado: lo que interesa enseñar, destacado como un aviso
            val texto = if (cociente != null) stringResource(R.string.exacto_optimista, c.cociente!!.conCifras(2)) else stringResource(R.string.exacto_optimista_cero)
            Surface(color = colores.tertiaryContainer, contentColor = colores.onTertiaryContainer, shape = formaContenido(8.dp), modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.res_aviso, texto), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(10.dp).testTag("aviso_exacto$clave"))
            }
        }
    }
}
