package es.rafael.calcnumerica.nativa.ui.graficos

import es.rafael.calcnumerica.nativa.ui.componentes.SeccionResultado
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material.icons.outlined.Image
import es.rafael.calcnumerica.nativa.informes.ResumenResultado
import es.rafael.calcnumerica.nativa.ui.componentes.BotonAccion
import es.rafael.calcnumerica.nativa.ui.componentes.AccionesResultado
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.plot.TipoMarcador
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.ui.aTexto
import es.rafael.calcnumerica.nativa.ui.componentes.AccionGuardar
import es.rafael.calcnumerica.nativa.ui.componentes.CampoTexto
import es.rafael.calcnumerica.nativa.ui.componentes.ResultadoCard
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
import es.rafael.calcnumerica.nativa.ui.theme.EstiloNumerico

/** Las acciones del módulo Gráficos que necesitan al sistema (explorar, exportar). Con los valores por omisión no hacen nada (pruebas de diseño). */
class AccionesGraficos(
    val onExplorar: (AccionExplorador) -> Unit = {},
    val onExportarPng: () -> Unit = {},
    val onExportarCsv: () -> Unit = {},
    val guardar: AccionGuardar? = null,
    /** El resultado del último intento de exportar («Guardado.» o el motivo del fallo). */
    val mensajeExportar: String? = null,
)

/**
 * El explorador de raíces, extremos e intersecciones de las curvas cartesianas (SPEC §8). Los marcadores salen en el gráfico (puntos numerados
 * del color de su tipo) y en una lista con su residuo; el resultado completo (avisos, criterio, comprobación) va en la tarjeta de siempre, con
 * la tabla de marcadores guardable en una variable.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExploradorPanel(estado: EstadoGraficos, onEntrada: (EntradaGraficos) -> Unit, acciones: AccionesGraficos, modifier: Modifier = Modifier) {
    val e = estado.entrada
    val n = estado.numeroDeCurvas
    val error = estado.errorExplorador
    @Composable
    fun motivo(m: Motivo): String = when (m) {
        Motivo.Falta -> stringResource(R.string.rz_falta)
        Motivo.NoEsNumero -> stringResource(R.string.rz_no_numero)
        Motivo.NoEsEntero -> stringResource(R.string.rz_no_entero)
        is Motivo.Texto -> m.mensaje
    }
    // tras probar los ejemplos: el explorador, en su recuadro con título (antes, su título y sus campos sueltos bajo la gráfica)
    SeccionResultado(stringResource(R.string.gr_exp_titulo), modifier.testTag("grafico_explorador")) {
        if (e.modo != ModoGrafico.CARTESIANAS) {
            Text(stringResource(R.string.gr_exp_solo_cartesianas), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.testTag("grafico_exp_solo_cartesianas"))
            return@SeccionResultado
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CampoTexto(
                stringResource(R.string.gr_exp_desde), e.desde, "grafico_exp_desde", Modifier.weight(1f),
                mensajeError = error?.takeIf { it.campo == CampoGrafico.DESDE }?.let { motivo(it.motivo) }, etiquetaError = "gr_error_exp_desde",
            ) { onEntrada(e.copy(desde = it)) }
            CampoTexto(
                stringResource(R.string.gr_exp_hasta), e.hasta, "grafico_exp_hasta", Modifier.weight(1f),
                mensajeError = error?.takeIf { it.campo == CampoGrafico.HASTA }?.let { motivo(it.motivo) }, etiquetaError = "gr_error_exp_hasta",
            ) { onEntrada(e.copy(hasta = it)) }
        }
        if (n >= 1) {
            Text(stringResource(R.string.gr_exp_curva), style = MaterialTheme.typography.bodySmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (k in 0 until n) FilterChip(selected = e.curvaA == k, onClick = { onEntrada(e.copy(curvaA = k)) }, label = { Text((k + 1).toString(), fontSize = 12.sp) }, modifier = Modifier.testTag("grafico_exp_a_$k"))
            }
        }
        if (n >= 2) {
            Text(stringResource(R.string.gr_exp_con), style = MaterialTheme.typography.bodySmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (k in 0 until n) FilterChip(selected = e.curvaB == k, onClick = { onEntrada(e.copy(curvaB = k)) }, label = { Text((k + 1).toString(), fontSize = 12.sp) }, modifier = Modifier.testTag("grafico_exp_b_$k"))
            }
            error?.takeIf { it.campo == CampoGrafico.CURVA_B }?.let { Text(motivo(it.motivo), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("gr_error_exp_curva_b")) }
        }
        error?.takeIf { it.campo == CampoGrafico.CURVA }?.let { Text(motivo(it.motivo), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("gr_error_exp_curva")) }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            Button(onClick = { acciones.onExplorar(AccionExplorador.RAICES) }, modifier = Modifier.weight(1f).testTag("grafico_exp_raices"), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp)) {
                Text(stringResource(R.string.gr_exp_raices), fontSize = 12.sp, maxLines = 1)
            }
            Button(onClick = { acciones.onExplorar(AccionExplorador.EXTREMOS) }, modifier = Modifier.weight(1f).testTag("grafico_exp_extremos"), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp)) {
                Text(stringResource(R.string.gr_exp_extremos), fontSize = 12.sp, maxLines = 1)
            }
            Button(onClick = { acciones.onExplorar(AccionExplorador.INTERSECCIONES) }, enabled = n >= 2, modifier = Modifier.weight(1.4f).testTag("grafico_exp_intersecciones"), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp)) {
                Text(stringResource(R.string.gr_exp_intersecciones), fontSize = 12.sp, maxLines = 1)
            }
        }
        Box(Modifier.fillMaxWidth().height(4.dp)) { if (estado.explorando) LinearProgressIndicator(Modifier.fillMaxWidth().testTag("grafico_exp_progreso")) }
        val ex = estado.exploracion
        if (ex != null) {
            if (ex.resultado is Resultado.Exito) {
                for ((k, m) in estado.marcadores.withIndex()) {
                    val nombre = stringResource(
                        when (m.tipo) {
                            TipoMarcador.RAIZ -> R.string.gr_tipo_raiz
                            TipoMarcador.MAXIMO -> R.string.gr_tipo_maximo
                            TipoMarcador.MINIMO -> R.string.gr_tipo_minimo
                            TipoMarcador.INTERSECCION -> R.string.gr_tipo_interseccion
                        },
                    )
                    Text(
                        stringResource(R.string.gr_marcador, k + 1, nombre, m.x.aTexto(), m.y.aTexto(), m.residuo.aTexto()),
                        style = EstiloNumerico.copy(fontSize = 13.sp),
                        color = Color(EstadoGraficos.colorDe(m.tipo)),
                        modifier = Modifier.testTag("grafico_exp_marcador_$k"),
                    )
                }
            }
            ResultadoCard(ex.resultado, ex.duracionMs, Modifier.padding(top = 4.dp), sufijo = "_gr", guardar = acciones.guardar)
        }
    }
}

/**
 * Exportar el gráfico. rft 3 (2026-12-05): la franja de acciones común de todos los módulos: Copiar (las expresiones), Informe PDF (el gráfico en
 * vectorial), Imagen PNG y Datos CSV (sus puntos). Sin gráfico, PNG y CSV se ven desactivados.
 */
@Composable
fun ExportarFila(estado: EstadoGraficos, acciones: AccionesGraficos, modifier: Modifier = Modifier) {
    SeccionResultado(stringResource(R.string.gr_exportar_titulo), modifier.testTag("grafico_exportar")) {
        val habilitado = estado.hayGrafico
        val propias: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {
            BotonAccion(stringResource(R.string.gr_exportar_png), androidx.compose.material.icons.Icons.Outlined.Image, "grafico_exportar_png", enabled = habilitado, onClick = acciones.onExportarPng)
            BotonAccion(stringResource(R.string.gr_exportar_csv), androidx.compose.material.icons.Icons.Outlined.TableChart, "grafico_exportar_csv", enabled = habilitado, onClick = acciones.onExportarCsv)
        }
        if (habilitado) {
            val e = estado.entrada
            val lineas = buildList {
                for ((k, c) in e.curvas.withIndex()) if (c.isNotBlank()) add("f${k + 1}" to c)
                if (e.xt.isNotBlank()) add("x(t)" to e.xt)
                if (e.yt.isNotBlank()) add("y(t)" to e.yt)
            }
            val titulo = stringResource(R.string.gr_titulo)
            AccionesResultado(ResumenResultado(titulo, lineas = lineas, graficas = listOf(titulo to estado.escena())), "_graf", acciones = propias)
        } else {
            androidx.compose.material3.Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = es.rafael.calcnumerica.nativa.ui.theme.formaContenido(10.dp), modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(4.dp)) { propias() }
            }
        }
        acciones.mensajeExportar?.let { Text(it, style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("grafico_exportar_mensaje")) }
    }
}
