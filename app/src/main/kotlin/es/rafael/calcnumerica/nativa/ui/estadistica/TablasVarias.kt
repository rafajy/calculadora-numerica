package es.rafael.calcnumerica.nativa.ui.estadistica

import es.rafael.calcnumerica.nativa.ui.componentes.divisorDeFila
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import es.rafael.calcnumerica.core.stats.Correlaciones
import es.rafael.calcnumerica.core.stats.ModeloLineal
import es.rafael.calcnumerica.core.stats.TablaAnova
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.ui.aTexto
import es.rafael.calcnumerica.nativa.ui.componentes.SeccionResultado
import es.rafael.calcnumerica.nativa.ui.conIndices
import es.rafael.calcnumerica.nativa.ui.theme.EstiloNumerico

/** Las tablas con nombre de «Varias variables» (fase 21J): coeficientes, correlaciones y la tabla ANOVA con las medias de cada grupo. */
@Composable
internal fun TablasVarias(valor: Any?) {
    when (valor) {
        is ModeloLineal -> {
            val se = valor.errores
            val t = valor.t
            val p = valor.p
            val c = valor.coeficientes
            SeccionResultado(stringResource(R.string.st_coeficientes)) {
                TablaEtiquetada(
                    listOf(stringResource(R.string.st_col_termino), stringResource(R.string.st_col_coef), stringResource(R.string.st_col_error), "t", "p", "VIF"),
                    valor.nombres.mapIndexed { k, nombre ->
                        nombre to listOf(c[k].aTexto(), se?.get(k)?.aTexto() ?: "—", t?.get(k)?.aTexto() ?: "—", p?.get(k)?.aTexto() ?: "—", if (k == 0) "—" else valor.vif[k - 1].aTexto())
                    },
                    "st_tabla_coeficientes",
                )
            }
            // tras probar los ejemplos: el ajuste y su lectura, en su recuadro con título (antes, sueltos)
            SeccionResultado(stringResource(R.string.st_seccion_conclusion)) {
                Text(
                    stringResource(R.string.st_resumen_regresion, valor.r2.aTexto(), valor.r2Ajustado.aTexto(), valor.sigma?.aTexto() ?: "—", valor.glModelo, valor.glResiduo),
                    style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("st_resumen_regresion"),
                )
                val pF = valor.pF
                val f = valor.f
                if (pF != null && f != null) {
                    Text(
                        stringResource(if (pF < 0.05) R.string.st_conclusion_regresion_si else R.string.st_conclusion_regresion_no, f.aTexto(), pF.aTexto()),
                        style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("st_conclusion"),
                    )
                }
            }
        }
        is Correlaciones -> {
            val exacta = stringResource(R.string.st_p_exacta)
            val aprox = stringResource(R.string.st_p_aproximada)
            SeccionResultado(stringResource(R.string.st_correlaciones)) {
                TablaEtiquetada(
                    listOf(stringResource(R.string.st_col_medida), stringResource(R.string.st_col_valor), "p", stringResource(R.string.st_col_calculo_p)),
                    listOf(
                        stringResource(R.string.st_fila_pearson) to listOf(valor.pearson.aTexto(), valor.pPearson.aTexto(), stringResource(R.string.st_p_t)),
                        stringResource(R.string.st_fila_spearman) to listOf(valor.spearman.aTexto(), valor.pSpearman.aTexto(), if (valor.spearmanExacta) exacta else aprox),
                        stringResource(R.string.st_fila_kendall) to listOf(valor.kendall.aTexto(), valor.pKendall.aTexto(), if (valor.kendallExacta) exacta else aprox),
                    ),
                    "st_tabla_correlaciones",
                )
            }
        }
        is TablaAnova -> {
            SeccionResultado(stringResource(R.string.st_tabla_anova)) {
                TablaEtiquetada(
                    listOf("", "gl", "SC", "CM", "F", "p"),
                    listOf(
                        stringResource(R.string.st_fila_entre) to listOf(valor.glEntre.toString(), valor.scEntre.aTexto(), valor.cmEntre.aTexto(), valor.f.aTexto(), valor.p.aTexto()),
                        stringResource(R.string.st_fila_dentro) to listOf(valor.glDentro.toString(), valor.scDentro.aTexto(), valor.cmDentro.aTexto(), "", ""),
                        stringResource(R.string.st_fila_total) to listOf((valor.glEntre + valor.glDentro).toString(), (valor.scEntre + valor.scDentro).aTexto(), "", "", ""),
                    ),
                    "st_tabla_anova",
                )
            }
            SeccionResultado(stringResource(R.string.st_medias_grupos)) {
                val m = valor.medias
                val n = valor.tamanos
                TablaEtiquetada(
                    listOf(stringResource(R.string.st_col_grupo), "n", stringResource(R.string.st_col_media)),
                    valor.grupos.mapIndexed { i, g -> g to listOf(n[i].toString(), m[i].aTexto()) },
                    "st_tabla_grupos",
                )
            }
            SeccionResultado(stringResource(R.string.st_seccion_conclusion)) {
                Text(
                    stringResource(R.string.st_resumen_anova, valor.r2.aTexto(), valor.sigma.aTexto()),
                    style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("st_resumen_anova"),
                )
                Text(
                    stringResource(if (valor.p < 0.05) R.string.st_conclusion_anova_si else R.string.st_conclusion_anova_no, valor.p.aTexto()),
                    style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("st_conclusion"),
                )
            }
        }
        else -> Unit
    }
}

private val ANCHO_NOMBRE = 104.dp
private val ANCHO_CELDA = 112.dp

/** Una tabla con la primera columna de nombres, desplazable a los lados. */
@Composable
private fun TablaEtiquetada(columnas: List<String>, filas: List<Pair<String, List<String>>>, etiqueta: String) {
    Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.horizontalScroll(rememberScrollState()).testTag(etiqueta)) {
        Row(Modifier.background(MaterialTheme.colorScheme.surfaceVariant)) {
            columnas.forEachIndexed { i, c -> Celda(c, if (i == 0) ANCHO_NOMBRE else ANCHO_CELDA, true) }
        }
        for ((nombre, valores) in filas) {
            Row(Modifier.divisorDeFila()) {
                Celda(nombre, ANCHO_NOMBRE, true)
                for (v in valores) Celda(v, ANCHO_CELDA, false)
            }
        }
    }
}

@Composable
private fun Celda(texto: String, ancho: Dp, negrita: Boolean) {
    Text(
        texto.conIndices(),
        style = EstiloNumerico.copy(fontSize = 11.sp, fontWeight = if (negrita) FontWeight.Bold else FontWeight.Normal),
        maxLines = 1,
        modifier = Modifier.width(ancho).padding(horizontal = 4.dp, vertical = 2.dp),
    )
}
