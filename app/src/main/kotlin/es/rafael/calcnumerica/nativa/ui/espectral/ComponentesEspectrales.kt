package es.rafael.calcnumerica.nativa.ui.espectral

import es.rafael.calcnumerica.core.formato.formatearRaiz
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import es.rafael.calcnumerica.core.plot.Graficos2D
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.ui.componentes.CampoTexto
import es.rafael.calcnumerica.nativa.ui.contorno.TipoCondicion
import es.rafael.calcnumerica.nativa.ui.theme.EstiloNumerico
import es.rafael.calcnumerica.nativa.ui.componentes.cifras

/**
 * El selector de una condición HOMOGÉNEA de un extremo (fase 23): Dirichlet (y = 0), Neumann (y′ = 0) o Robin cy·y + cd·y′ = 0, con el convenio de
 * la fase 11 (la derivada es respecto al eje x).
 */
@Composable
fun SelectorCondicionHomogenea(titulo: String, prefijo: String, c: CondicionHomogenea, mensajeError: String?, cambiar: (CondicionHomogenea) -> Unit) {
    Text(titulo, style = MaterialTheme.typography.labelLarge)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (t in TipoCondicion.entries) {
            FilterChip(
                selected = c.tipo == t, onClick = { cambiar(c.copy(tipo = t)) },
                label = { Text(stringResource(when (t) { TipoCondicion.DIRICHLET -> R.string.sl_dirichlet; TipoCondicion.NEUMANN -> R.string.sl_neumann; TipoCondicion.ROBIN -> R.string.ct_robin }), fontSize = 12.sp) },
                modifier = Modifier.testTag("${prefijo}_${t.name.lowercase()}"),
            )
        }
    }
    if (c.tipo == TipoCondicion.ROBIN) {
        Text(stringResource(R.string.sl_robin_forma), style = MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Column(Modifier.weight(1f)) { CampoTexto(stringResource(R.string.ct_cy), c.cy, etiquetaTest = "${prefijo}_cy", mensajeError = mensajeError, etiquetaError = "${prefijo}_error") { cambiar(c.copy(cy = it)) } }
            Column(Modifier.weight(1f)) { CampoTexto(stringResource(R.string.ct_cd), c.cd, etiquetaTest = "${prefijo}_cd", alCambiar = { cambiar(c.copy(cd = it)) }) }
        }
    } else if (mensajeError != null) {
        Text(mensajeError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("${prefijo}_error"))
    }
}

/** Una fila de la tabla de autovalores: el número, el valor, su error estimado, el extrapolado, el orden observado y los nodos (cualquiera puede faltar). */
class FilaAutovalor(val n: Int, val valor: Double, val error: Double?, val extrapolado: Double?, val orden: Double?, val nodos: Int?)

/** La tabla de autovalores (desplazable en horizontal), con el color de cada curva de la gráfica en la columna n. */
@Composable
fun TablaAutovalores(filas: List<FilaAutovalor>, simbolo: String, modifier: Modifier = Modifier) {
    val ancho = 104.dp
    @Composable
    fun celda(t: String, negrita: Boolean = false, color: Color = Color.Unspecified, w: androidx.compose.ui.unit.Dp = ancho) =
        Text(t, style = EstiloNumerico.copy(fontSize = 12.sp, fontWeight = if (negrita) FontWeight.Bold else FontWeight.Normal), color = color, modifier = Modifier.width(w).padding(horizontal = 4.dp, vertical = 2.dp), maxLines = 1)
    val conError = filas.any { it.error != null }
    val conExtrapolado = filas.any { it.extrapolado != null }
    val conOrden = filas.any { it.orden != null }
    val conNodos = filas.any { it.nodos != null }
    Column(modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).testTag("esp_tabla")) {
        Row(Modifier.background(MaterialTheme.colorScheme.surfaceVariant)) {
            celda("n", negrita = true, w = 36.dp)
            celda(simbolo, negrita = true, w = 150.dp)
            if (conError) celda(stringResource(R.string.esp_col_error), negrita = true)
            if (conExtrapolado) celda(stringResource(R.string.esp_col_extrapolado), negrita = true, w = 150.dp)
            if (conOrden) celda(stringResource(R.string.esp_col_orden), negrita = true, w = 64.dp)
            if (conNodos) celda(stringResource(R.string.esp_col_nodos), negrita = true, w = 56.dp)
        }
        for ((i, f) in filas.withIndex()) Row(Modifier.testTag("esp_fila_${i + 1}")) {
            celda(f.n.toString(), negrita = true, color = if (i < Graficos2D.COLORES.size) Color(Graficos2D.color(i)) else Color.Unspecified, w = 36.dp)
            celda(f.valor.cifras(), w = 150.dp)
            if (conError) celda(f.error?.let { "%.2e".formatearRaiz(it).replace('.', ',') } ?: "—")
            if (conExtrapolado) celda(f.extrapolado?.cifras() ?: "—", w = 150.dp)
            if (conOrden) celda(f.orden?.let { "%.2f".formatearRaiz(it).replace('.', ',') } ?: "—", w = 64.dp)
            if (conNodos) celda(f.nodos?.toString() ?: "—", w = 56.dp)
        }
    }
}
