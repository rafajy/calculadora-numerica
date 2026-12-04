package es.rafael.calcnumerica.nativa.ui.componentes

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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import es.rafael.calcnumerica.core.common.Traza
import es.rafael.calcnumerica.core.csv.CsvEscritor
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.dominio.FormatoActual
import es.rafael.calcnumerica.nativa.ui.conSeparador
import es.rafael.calcnumerica.nativa.ui.theme.EstiloNumerico
import java.math.BigDecimal
import java.math.MathContext

/** [x] con 10 cifras significativas y coma decimal (una tabla de iteraciones no necesita los 17 dígitos; «Guardar» y «Copiar» sí los llevan completos). */
internal fun Double.cifras(): String = when {
    isNaN() -> "—"
    isInfinite() -> if (this > 0) "∞" else "−∞"
    this == 0.0 -> "0"
    // con un formato elegido en Ajustes (fase 17A), el suyo, sin pasar de 10 cifras
    !FormatoActual.formato.esPorOmision -> FormatoActual.formato.let { f -> f.copy(cifras = if (f.cifras == 0) 10 else minOf(10, f.cifras)).formatear(this) }
    else -> BigDecimal(this).round(MathContext(10)).stripTrailingZeros().let { b ->
        val t = if (b.scale() < -5 || b.precision() - b.scale() > 8 || b.precision() - b.scale() < -3) b.toString() else b.toPlainString()
        t.conSeparador().replace("E+", "e").replace("E", "e")
    }
}

/**
 * La tabla de iteraciones (SPEC §4): una fila por iteración, desplazable en horizontal. La primera columna (k) es entera salvo que
 * [primeraEntera] sea `false` (en las tablas de laboratorio la primera columna puede ser x₀ o λ). Si hay más de [maxFilas]
 * se muestran las primeras y las últimas (las del medio no aportan: la convergencia se lee al principio y al final).
 */
@Composable
fun TablaTraza(traza: Traza, modifier: Modifier = Modifier, maxFilas: Int = 200, primeraEntera: Boolean = true, exportar: String? = "tabla.csv") {
    val filas = traza.filas
    val mostrar: List<DoubleArray?> = if (filas.size <= maxFilas) filas else filas.take(maxFilas / 2) + listOf(null) + filas.takeLast(maxFilas / 2)
    Column(modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).testTag("rz_tabla_traza")) {
        Row(Modifier.background(MaterialTheme.colorScheme.surfaceVariant)) {
            for (c in traza.columnas) Celda(c, ANCHO, negrita = true)
        }
        for (fila in mostrar) {
            Row {
                if (fila == null) {
                    Celda("…", ANCHO * traza.columnas.size, negrita = false)
                } else {
                    fila.forEachIndexed { j, v -> Celda(if (j == 0 && primeraEntera) v.toLong().toString() else v.cifras(), ANCHO, negrita = false) }
                }
            }
        }
    }
    // la tabla entera (también las filas que no se muestran), con toda la precisión
    if (exportar != null) BotonExportarCsv(exportar, "boton_csv_traza", que = stringResource(R.string.csv_esta_tabla)) { op, bom -> CsvEscritor.deTraza(traza, op, bom) }
}

private val ANCHO = 112.dp

@Composable
private fun Celda(texto: String, ancho: androidx.compose.ui.unit.Dp, negrita: Boolean) {
    Text(
        texto.conIndices(),
        style = EstiloNumerico.copy(fontSize = 11.sp, fontWeight = if (negrita) FontWeight.Bold else FontWeight.Normal),
        maxLines = 1,
        modifier = Modifier.width(ancho).padding(horizontal = 4.dp, vertical = 2.dp),
    )
}

@Composable
fun tituloTraza(filas: Int, raices: Boolean = false): String {
    val titulo = stringResource(if (raices) R.string.rz_raices_titulo else R.string.rz_traza_titulo)
    val cuantas = pluralStringResource(if (raices) R.plurals.rz_raices_filas else R.plurals.rz_traza_filas, filas, filas)
    return stringResource(R.string.rz_titulo_con_filas, titulo, cuantas)
}
