package es.rafael.calcnumerica.nativa.ui.componentes

import es.rafael.calcnumerica.core.formato.formatearEs
import es.rafael.calcnumerica.nativa.ui.conIndices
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
import es.rafael.calcnumerica.core.csv.CsvEscritor
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import es.rafael.calcnumerica.core.common.Comparacion
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.plot.GraficosRaiz
import es.rafael.calcnumerica.core.roots.OrdenObservado
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.ui.nombreRes
import es.rafael.calcnumerica.nativa.ui.theme.EstiloNumerico
import java.util.Locale
import es.rafael.calcnumerica.nativa.ui.delMotor

/**
 * La tabla de una comparación de métodos (SPEC §15): una fila por método con su valor, iteraciones, evaluaciones, error estimado,
 * residuo, discrepancia con la referencia, orden de convergencia observado y tiempo; un método que falla es una fila con su motivo.
 * Desplazable en horizontal. [ordenes] puede ser vacío (otros módulos no lo miden). El color del cuadrado inicial es el de su curva en la
 * gráfica de convergencia (posición de la fila).
 */
@Composable
fun <V : ConSalidas> TablaComparacion(comparacion: Comparacion<V>, modifier: Modifier = Modifier, ordenes: Map<MetodoId, OrdenObservado> = emptyMap(), leyenda: Int = R.string.cmp_leyenda) {
    val masRapido = comparacion.masRapido(porEvaluaciones = true)
    val columnas = listOf(R.string.cmp_metodo, R.string.cmp_valor, R.string.cmp_iter, R.string.cmp_eval, R.string.cmp_error, R.string.cmp_residuo, R.string.cmp_discrepancia, R.string.cmp_orden, R.string.cmp_tiempo)
    Column(modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).testTag("cmp_tabla")) {
        Row(Modifier.background(MaterialTheme.colorScheme.surfaceVariant)) {
            for ((j, c) in columnas.withIndex()) Celda(stringResource(c), if (j == 0) ANCHO_METODO else ANCHO, negrita = true)
        }
        for ((i, fila) in comparacion.filas.withIndex()) {
            val color = Color(GraficosRaiz.COLORES_RAICES[i % GraficosRaiz.COLORES_RAICES.size])
            Column(Modifier.testTag("cmp_fila_${fila.metodo.name.lowercase()}")) {
                Row(Modifier.divisorDeFila()) {
                    val marcas = (if (fila === masRapido) " ★" else "") + (if (fila === comparacion.referencia) " ◆" else "")
                    Celda("■ " + stringResource(fila.metodo.nombreRes()) + marcas, ANCHO_METODO, negrita = fila === masRapido, color = color)
                    if (fila.exito) {
                        Celda(fila.valorPrincipal?.cifras() ?: "—", ANCHO)
                        Celda(fila.iteraciones.toString(), ANCHO)
                        Celda(fila.evaluaciones.toString(), ANCHO)
                        Celda(fila.errorAbsoluto?.cifras() ?: "—", ANCHO)
                        Celda(fila.residuo?.cifras() ?: "—", ANCHO)
                        Celda(fila.discrepancia?.cifras() ?: "—", ANCHO)
                        Celda(ordenes[fila.metodo]?.orden?.let { "%.2f".formatearEs(it) } ?: "—", ANCHO)
                    } else {
                        Celda("—", ANCHO)
                        Celda(fila.iteraciones.toString(), ANCHO)
                        Celda(fila.evaluaciones.toString(), ANCHO)
                        for (k in 0 until 3) Celda("—", ANCHO)
                    }
                    Celda(fila.tiempoMs.toString() + " ms", ANCHO)
                }
                if (!fila.exito && fila.mensaje != null) {
                    Text(fila.mensaje!!.delMotor().conIndices(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp).width(ANCHO_METODO + ANCHO * 4).testTag("cmp_mensaje_${fila.metodo.name.lowercase()}"))
                }
            }
        }
    }
    Text(stringResource(leyenda).conIndices(), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("cmp_leyenda"))
    val cabecera = columnas.map { stringResource(it) } + stringResource(R.string.cmp_mensaje)
    val nombres = comparacion.filas.map { stringResource(it.metodo.nombreRes()) }
    BotonExportarCsv("comparacion.csv", "boton_csv_comparacion", que = stringResource(R.string.cmp_csv_que)) { op, bom ->
        CsvEscritor.escribirCeldas(
            cabecera,
            comparacion.filas.mapIndexed { i, f ->
                listOf(
                    nombres[i], f.valorPrincipal, f.iteraciones, f.evaluaciones, f.errorAbsoluto, f.residuo, f.discrepancia,
                    ordenes[f.metodo]?.orden, f.tiempoMs, f.mensaje,
                )
            },
            op, bom,
        )
    }
}

private val ANCHO_METODO = 190.dp
private val ANCHO = 104.dp

@Composable
private fun Celda(texto: String, ancho: Dp, negrita: Boolean = false, color: Color = Color.Unspecified) {
    Text(
        texto.conIndices(),
        style = EstiloNumerico.copy(fontSize = 11.sp, fontWeight = if (negrita) FontWeight.Bold else FontWeight.Normal),
        color = color,
        maxLines = 1,
        modifier = Modifier.width(ancho).padding(horizontal = 4.dp, vertical = 2.dp),
    )
}
