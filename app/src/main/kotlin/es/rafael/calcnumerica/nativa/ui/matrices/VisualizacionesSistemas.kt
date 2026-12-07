package es.rafael.calcnumerica.nativa.ui.matrices

import es.rafael.calcnumerica.core.formato.formatearRaiz
import es.rafael.calcnumerica.nativa.ui.conSeparador
import es.rafael.calcnumerica.nativa.ui.conIndices
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.linalg.ComparacionSistemas
import es.rafael.calcnumerica.core.linalg.Recomendacion
import es.rafael.calcnumerica.core.plot.GraficosRaiz
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.ui.nombreRes
import es.rafael.calcnumerica.nativa.ui.theme.EstiloNumerico
import java.util.Locale

private fun cientifico(x: Double?): String = if (x == null) "—" else "%.2e".formatearRaiz(x).conSeparador()

/**
 * La tabla de «comparar métodos» de sistemas lineales (SPEC §10): una fila por método con su residuo, y debajo las iteraciones (o «método directo»), el
 * tiempo y la discrepancia con la solución de menor residuo (◆); un método que no se aplica o diverge lleva su motivo.
 */
@Composable
fun TablaSistemas(c: ComparacionSistemas, modifier: Modifier = Modifier) {
    val comparacion = c.comparacion
    Column(modifier.fillMaxWidth().testTag("sc_tabla")) {
        Row(Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.sc_metodo), style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
            Text(stringResource(R.string.sc_residuo), style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(0.9f))
        }
        for ((i, fila) in comparacion.filas.withIndex()) {
            val color = Color(GraficosRaiz.COLORES_RAICES[i % GraficosRaiz.COLORES_RAICES.size])
            Column(Modifier.padding(top = 4.dp).testTag("sc_fila_${fila.metodo.name.lowercase()}")) {
                Row(Modifier.fillMaxWidth()) {
                    Text(stringResource(if (fila === comparacion.referencia) R.string.sc_fila_referencia else R.string.sc_fila_titulo, stringResource(fila.metodo.nombreRes())), color = color, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    Text(if (fila.exito) cientifico(fila.residuo) else "—", style = EstiloNumerico.copy(fontSize = 12.sp), modifier = Modifier.weight(0.9f))
                }
                if (fila.exito) {
                    val directo = (fila.resultado as? Resultado.Exito<*>)?.criterioParada is es.rafael.calcnumerica.core.common.CriterioParada.MetodoDirecto
                    Text(
                        if (directo) stringResource(R.string.sc_detalle_directo, fila.tiempoMs, cientifico(fila.discrepancia))
                        else stringResource(R.string.sc_detalle, fila.iteraciones.toString(), fila.tiempoMs, cientifico(fila.discrepancia)),
                        fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Text(stringResource(R.string.sc_no_aplica, fila.mensaje ?: ""), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Text(stringResource(R.string.sc_leyenda), style = MaterialTheme.typography.bodySmall, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp))
    }
}

/** La recomendación de método: cuál, por qué, cuáles se aplican y cuáles no (con el motivo). */
@Composable
fun PanelRecomendacion(r: Recomendacion, modifier: Modifier = Modifier) {
    val si = stringResource(R.string.rc_si)
    val no = stringResource(R.string.rc_no)
    fun sn(b: Boolean) = if (b) si else no
    Column(modifier.fillMaxWidth().testTag("rc_panel"), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(4.dp)) {
        Text(stringResource(R.string.rc_principal, stringResource(r.principal.nombreRes())), style = MaterialTheme.typography.titleSmall, modifier = Modifier.testTag("rc_principal"))
        Text(
            stringResource(R.string.rc_propiedades, r.filas, r.columnas, r.rango, sn(r.simetrica), sn(r.definidaPositiva), sn(r.dominanteFilas), sn(r.dominanteColumnas)),
            style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("rc_propiedades"),
        )
        Text(stringResource(R.string.rc_porque), style = MaterialTheme.typography.labelMedium)
        Column(Modifier.testTag("rc_razones")) { for (razon in r.razones) Text(stringResource(R.string.rc_punto, razon), style = MaterialTheme.typography.bodySmall) }
        if (r.aplicables.isNotEmpty()) {
            Text(stringResource(R.string.rc_aplicables), style = MaterialTheme.typography.labelMedium)
            Text(r.aplicables.map { stringResource(it.nombreRes()) }.joinToString(", ").conIndices(), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("rc_aplicables"))
        }
        if (r.noAplicables.isNotEmpty()) {
            Text(stringResource(R.string.rc_no_aplicables), style = MaterialTheme.typography.labelMedium)
            Column(Modifier.testTag("rc_no_aplicables")) {
                for ((id, motivo) in r.noAplicables) Text(stringResource(R.string.rc_punto, stringResource(R.string.rc_no_aplica_item, stringResource(id.nombreRes()), motivo)).conIndices(), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
