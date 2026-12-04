package es.rafael.calcnumerica.nativa.ui.componentes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.LastPage
import androidx.compose.material.icons.outlined.FirstPage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.dominio.ComoFunciona
import es.rafael.calcnumerica.nativa.dominio.DibujoMetodo
import es.rafael.calcnumerica.nativa.dominio.Ficha
import es.rafael.calcnumerica.nativa.dominio.FichasEnMemoria
import es.rafael.calcnumerica.nativa.dominio.PasoAPaso
import es.rafael.calcnumerica.nativa.ui.conIndices
import es.rafael.calcnumerica.nativa.ui.theme.EstiloNumerico
import es.rafael.calcnumerica.nativa.ui.graficos.LinePlot
import es.rafael.calcnumerica.nativa.ui.nombreRes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Fase 30F: la ficha de [metodo], leída fuera del hilo principal (`null` mientras se lee). */
@Composable
private fun rememberFicha(metodo: MetodoId): Ficha? {
    val res = LocalResources.current
    val ficha by produceState<Ficha?>(null, metodo) { value = withContext(Dispatchers.Default) { FichasEnMemoria.de(res)[metodo] } }
    return ficha
}

/**
 * Fase 30F (usabilidad, decisión 9b): «Cómo funciona», junto a «Ficha del método» en todos los módulos. Un diálogo breve con el dibujo de su
 * familia, si lo hay ([ComoFunciona]), con lo que se ve contado en llano; la idea de la ficha, su fórmula y cuándo conviene; y el paso a la ficha
 * completa (hipótesis, convergencia, referencia y un ejemplo que se ejecuta).
 */
@Composable
fun BotonComoFunciona(metodo: MetodoId) {
    var abierto by remember { mutableStateOf(false) }
    TextButton(onClick = { abierto = true }, modifier = Modifier.heightIn(min = 48.dp).testTag("como_funciona")) { Text(stringResource(R.string.cf_boton), maxLines = 1) }
    if (!abierto) return
    val navegacion = LocalNavegacion.current
    val ficha = rememberFicha(metodo)
    val dibujo = ComoFunciona.dibujo(metodo)
    AlertDialog(
        onDismissRequest = { abierto = false },
        modifier = Modifier.testTag("como_funciona_dialogo"),
        title = { Text(stringResource(R.string.cf_titulo, stringResource(metodo.nombreRes())).conIndices()) },
        text = {
            Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (dibujo != null) {
                    val escena = remember(dibujo) { ComoFunciona.escena(dibujo) }
                    LinePlot(escena, stringResource(R.string.cf_dibujo), Modifier.testTag("como_funciona_dibujo"), alto = 200.dp)
                    TextoConGlosario(stringResource(pieDe(dibujo)), MaterialTheme.typography.bodyMedium, Modifier.testTag("como_funciona_pie"))
                }
                ficha?.let { f ->
                    Apartado(R.string.cf_idea)
                    TextoConGlosario(f.idea, MaterialTheme.typography.bodyMedium, Modifier.testTag("como_funciona_idea"))
                    Apartado(R.string.cf_formula)
                    Text(f.formula.conIndices(), style = MaterialTheme.typography.bodyMedium.merge(EstiloNumerico), modifier = Modifier.testTag("como_funciona_formula"))
                    f.cuando.firstOrNull()?.let {
                        Apartado(R.string.cf_cuando)
                        TextoConGlosario(it, MaterialTheme.typography.bodyMedium, Modifier.testTag("como_funciona_cuando"))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { abierto = false }, modifier = Modifier.testTag("como_funciona_cerrar")) { Text(stringResource(R.string.glo_cerrar)) } },
        dismissButton = {
            TextButton(onClick = { abierto = false; navegacion.ficha(metodo) }, modifier = Modifier.testTag("como_funciona_ficha")) { Text(stringResource(R.string.cf_ver_ficha)) }
        },
    )
}

@Composable
private fun Apartado(texto: Int) = Text(stringResource(texto), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)

/** Lo que se ve en el dibujo [d], en llano y con su nombre técnico (los de raíces son los de la 30A). */
private fun pieDe(d: DibujoMetodo): Int = when (d) {
    DibujoMetodo.RAIZ_TANGENTE -> R.string.rz_cf_tangente
    DibujoMetodo.RAIZ_SECANTE -> R.string.rz_cf_secante
    DibujoMetodo.RAIZ_ENCIERRO -> R.string.rz_cf_encierro
    DibujoMetodo.RAIZ_PUNTO_FIJO -> R.string.rz_cf_punto_fijo
    DibujoMetodo.RAIZ_AUTOMATICO -> R.string.rz_cf_automatico
    DibujoMetodo.DERIVADA -> R.string.cf_pie_derivada
    DibujoMetodo.RECTANGULOS -> R.string.cf_pie_rectangulos
    DibujoMetodo.TRAPECIOS -> R.string.cf_pie_trapecios
    DibujoMetodo.ADAPTATIVO -> R.string.cf_pie_adaptativo
    DibujoMetodo.MONTE_CARLO -> R.string.cf_pie_monte_carlo
    DibujoMetodo.SISTEMA_DIRECTO -> R.string.cf_pie_sistema_directo
    DibujoMetodo.SISTEMA_ITERATIVO -> R.string.cf_pie_sistema_iterativo
    DibujoMetodo.NO_LINEAL -> R.string.cf_pie_no_lineal
    DibujoMetodo.MINIMO_DESCENSO -> R.string.cf_pie_minimo_descenso
    DibujoMetodo.MINIMO_ENCIERRO -> R.string.cf_pie_minimo_encierro
    DibujoMetodo.INTERPOLACION -> R.string.cf_pie_interpolacion
    DibujoMetodo.AJUSTE -> R.string.cf_pie_ajuste
    DibujoMetodo.APROXIMACION -> R.string.cf_pie_aproximacion
    DibujoMetodo.EDO_PASOS -> R.string.cf_pie_edo_pasos
    DibujoMetodo.DISPARO -> R.string.cf_pie_disparo
    DibujoMetodo.SERIE -> R.string.cf_pie_serie
    DibujoMetodo.TELARANA -> R.string.cf_pie_telarana
    DibujoMetodo.CALOR -> R.string.cf_pie_calor
}

/**
 * Fase 30F (usabilidad, decisión 9a): «Paso a paso» en el resultado de cualquier método iterativo cuya ficha tiene plantilla (SPEC §15). Plegado;
 * al abrirlo, un paso a la vista (⏮ ◀ Paso k de N ▶ ⏭), contado con la frase de la ficha y los valores de su fila de la tabla de iteraciones, y la
 * gráfica de cómo avanza el método con ese paso en naranja ([PasoAPaso.escena]). El último dice por qué se para. Sale de la traza: no recalcula.
 */
@Composable
fun PasoAPasoResultado(exito: Resultado.Exito<*>, sufijo: String) {
    val traza = exito.traza ?: return
    if (traza.filas.size < 2) return
    val plantilla = rememberFicha(exito.metodo)?.plantilla ?: return
    val pasos = remember(traza, plantilla) { PasoAPaso(traza, plantilla) }
    SeccionResultado(stringResource(R.string.res_paso_a_paso, pasos.total), Modifier.testTag("seccion_pasos$sufijo"), abiertaAlEmpezar = false) {
        var i by rememberSaveable(traza) { mutableIntStateOf(0) }
        val k = i.coerceIn(0, pasos.total - 1)
        val ultimo = k == pasos.total - 1
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            BotonPaso(Icons.Outlined.FirstPage, R.string.res_paso_primero, "paso_primero$sufijo", k > 0) { i = 0 }
            BotonPaso(Icons.AutoMirrored.Outlined.ArrowBack, R.string.rz_paso_anterior, "paso_anterior$sufijo", k > 0) { i = k - 1 }
            Text(stringResource(R.string.rz_paso_de, k + 1, pasos.total), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f).testTag("paso_numero$sufijo"))
            BotonPaso(Icons.AutoMirrored.Outlined.ArrowForward, R.string.rz_paso_siguiente, "paso_siguiente$sufijo", !ultimo) { i = k + 1 }
            BotonPaso(Icons.AutoMirrored.Outlined.LastPage, R.string.res_paso_ultimo, "paso_ultimo$sufijo", !ultimo) { i = pasos.total - 1 }
        }
        val criterio = exito.criterioParada.descripcion.replaceFirstChar { it.lowercase() }.trimEnd('.')
        val para = stringResource(R.string.rz_paso_para, criterio)
        fun textoDe(j: Int): String = ((pasos.paso(j).explicacion ?: "") + if (j == pasos.total - 1) " $para" else "").trim()
        fun valoresDe(j: Int): String = pasos.paso(j).valores.joinToString("  ·  ") { (c, v) -> "$c = $v" }
        // corrección tras la 30F: el texto y los valores ocupan lo del paso más largo, para que la gráfica no se mueva al cambiar de paso
        val todosTextos = remember(pasos, para) { List(pasos.total) { textoDe(it) } }
        val todosValores = remember(pasos) { List(pasos.total) { valoresDe(it) } }
        val estiloTexto = MaterialTheme.typography.bodyLarge
        val estiloValores = MaterialTheme.typography.bodySmall.merge(EstiloNumerico)
        AltoDelMasLargo(todosTextos, estiloTexto) { TextoConGlosario(todosTextos[k], estiloTexto, Modifier.fillMaxWidth().testTag("paso_texto$sufijo")) }
        AltoDelMasLargo(todosValores, estiloValores) {
            Text(todosValores[k].conIndices(), style = estiloValores, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.fillMaxWidth().testTag("paso_valores$sufijo"))
        }
        val columna = traza.columnas[pasos.columnaProgreso]
        val pie = stringResource(if (pasos.logaritmica) R.string.res_paso_pie_log else R.string.res_paso_pie_lineal, columna)
        LinePlot(pasos.escena(k), pie, Modifier.testTag("paso_grafica$sufijo"), alto = 200.dp)
        Text(pie.conIndices(), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("paso_pie$sufijo"))
    }
}

@Composable
private fun BotonPaso(icono: ImageVector, descripcion: Int, etiqueta: String, activo: Boolean, onClick: () -> Unit) {
    FilledTonalIconButton(onClick = onClick, enabled = activo, modifier = Modifier.size(48.dp).testTag(etiqueta)) {
        Icon(icono, contentDescription = stringResource(descripcion))
    }
}
