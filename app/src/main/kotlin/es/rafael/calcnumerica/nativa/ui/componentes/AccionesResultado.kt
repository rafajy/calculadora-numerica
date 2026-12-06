package es.rafael.calcnumerica.nativa.ui.componentes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.informes.ResumenResultado
import es.rafael.calcnumerica.nativa.informes.TextosInforme
import es.rafael.calcnumerica.nativa.ui.theme.formaContenido

/**
 * rft 3 (2026-12-05): las acciones del resultado de un módulo que lo dibuja a mano, iguales que las del armazón común (`ResultadoModulo`):
 * Guardar, Copiar (LaTeX o Markdown), Informe PDF, las propias del módulo ([acciones]) y Exportar CSV, en ese orden, en la misma franja y con las
 * mismas etiquetas de prueba (`acciones_resultado<sufijo>`, `boton_guardar<sufijo>`, `boton_copiar<sufijo>`, `boton_pdf<sufijo>`,
 * `boton_csv<sufijo>`). Guardar sale si el módulo guarda ([guardar]) y está desactivado si este resultado no cabe en una variable ([valor] nulo).
 * CSV sale si el resumen tiene tablas.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AccionesResultado(
    resumen: ResumenResultado,
    sufijo: String,
    guardar: AccionGuardar? = null,
    valor: Valor? = null,
    /** Un informe propio más completo que el del resumen (el cuadro de amortización de Finanzas, los pasos de Exacta). */
    informe: (() -> es.rafael.calcnumerica.nativa.informes.ModeloInforme)? = null,
    acciones: @Composable RowScope.() -> Unit = {},
) {
    var guardando by remember { mutableStateOf(false) }
    val recursos = LocalResources.current
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = formaContenido(10.dp), modifier = Modifier.fillMaxWidth().testTag("acciones_resultado$sufijo")) {
        Column {
        // como en [BarraAcciones]: todo recuadro dice qué tiene dentro
        Text(stringResource(R.string.res_acciones_titulo), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 12.dp, top = 8.dp).tituloDeCaja())
        FlowRow(Modifier.padding(horizontal = 4.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(0.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (guardar != null) {
                BotonAccion(stringResource(R.string.res_accion_guardar), androidx.compose.material.icons.Icons.Outlined.Save, "boton_guardar$sufijo", enabled = valor != null) { guardando = true }
            }
            BotonCopiarTexto({ resumen.latex() }, { resumen.markdown() }, sufijo)
            BotonInformePdf("boton_pdf$sufijo") { informe?.invoke() ?: resumen.modelo(TextosInforme.deRecursos(recursos), fechaInforme()) }
            acciones()
            val tablas = resumen.tablas.mapIndexed { k, t -> TablaCsv(t.titulo, nombreArchivoCsv(t.titulo), "boton_csv${sufijo}_$k") { op, bom -> t.csv(op, bom) } }
            ExportarCsv(tablas, "boton_csv$sufijo")
        }
        }
    }
    if (guardando && guardar != null && valor != null) {
        DialogoGuardarVariable(sugerencia = guardar.nombreSugerido(), onGuardar = { nombre, alTerminar -> guardar.onGuardar(nombre, valor, alTerminar) }, onCerrar = { guardando = false })
    }
}
