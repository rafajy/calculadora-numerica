package es.rafael.calcnumerica.nativa.ui.raices

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Traza
import es.rafael.calcnumerica.core.plot.EjeSpec
import es.rafael.calcnumerica.core.plot.PlotScene
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.ui.aTexto
import es.rafael.calcnumerica.nativa.ui.nombreRes
import es.rafael.calcnumerica.nativa.ui.componentes.AltoDelMasLargo
import es.rafael.calcnumerica.nativa.ui.componentes.TextoConGlosario
import es.rafael.calcnumerica.nativa.ui.graficos.LinePlot

/**
 * Fase 30A (usabilidad, decisión 9a): «Paso a paso» de un resultado de Raíces: un paso a la vista (◀ Paso k de N ▶), contado en palabras y dibujado
 * sobre la gráfica de la función ([base]) con el punto, la recta o el intervalo de ese paso. Sale de la traza: no recalcula nada.
 */
@Composable
fun PasoAPasoRaices(metodo: MetodoId, traza: Traza, base: PlotScene?, criterio: String?) {
    val pasos = remember(metodo, traza) { ExplicarRaices.pasos(metodo, traza) }
    if (pasos.isEmpty()) return
    var i by rememberSaveable(traza) { mutableIntStateOf(0) }
    val paso = pasos[i.coerceIn(0, pasos.lastIndex)]
    // propuestas de A (A-028): ◀ y ▶ de 48 dp, como en el paso a paso común; el paso solo cambia a mano
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.testTag("rz_paso_a_paso")) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalIconButton(onClick = { if (i > 0) i-- }, enabled = i > 0, modifier = Modifier.size(48.dp).testTag("rz_paso_anterior")) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.rz_paso_anterior))
            }
            Text(stringResource(R.string.rz_paso_de, i + 1, pasos.size), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f).testTag("rz_paso_numero"))
            FilledTonalIconButton(onClick = { if (i < pasos.lastIndex) i++ }, enabled = i < pasos.lastIndex, modifier = Modifier.size(48.dp).testTag("rz_paso_siguiente")) {
                Icon(Icons.AutoMirrored.Outlined.ArrowForward, contentDescription = stringResource(R.string.rz_paso_siguiente))
            }
        }
        val para = criterio?.let { stringResource(R.string.rz_paso_para, it) } ?: stringResource(R.string.rz_paso_para_sin)
        // corrección tras la 30F: el texto ocupa lo del paso más largo, para que la gráfica no se mueva al cambiar de paso
        val textos = pasos.map { p -> textoPaso(p) + if (p.ultimo) " $para" else "" }
        val texto = textos[i.coerceIn(0, pasos.lastIndex)]
        AltoDelMasLargo(textos, MaterialTheme.typography.bodyLarge) { TextoConGlosario(texto, MaterialTheme.typography.bodyLarge, Modifier.fillMaxWidth().testTag("rz_paso_texto")) }
        val escena = ExplicarRaices.dibujoPaso(base ?: PlotScene(emptyList(), EjeSpec("x"), EjeSpec("f(x)")), paso)
        LinePlot(escena, texto, Modifier.testTag("rz_paso_grafica"), alto = 220.dp)
    }
}

@Composable
private fun textoPaso(p: Paso): String = when (p.tipo) {
    TipoPaso.INICIO -> stringResource(R.string.rz_paso_inicio, p.hasta.aTexto(), p.fHasta.aTexto())
    TipoPaso.TANGENTE -> stringResource(R.string.rz_paso_tangente, p.desde.aTexto(), p.fDesde.aTexto(), p.hasta.aTexto(), p.fHasta.aTexto())
    TipoPaso.SECANTE -> stringResource(R.string.rz_paso_secante, (p.anterior ?: p.desde).aTexto(), p.desde.aTexto(), p.hasta.aTexto(), p.fHasta.aTexto())
    TipoPaso.ENCIERRO -> stringResource(R.string.rz_paso_encierro, (p.intervalo?.first ?: p.desde).aTexto(), (p.intervalo?.second ?: p.hasta).aTexto(), p.hasta.aTexto(), p.fHasta.aTexto())
    TipoPaso.PUNTO_FIJO -> stringResource(R.string.rz_paso_punto_fijo, p.desde.aTexto(), p.hasta.aTexto())
    TipoPaso.GENERICO -> stringResource(R.string.rz_paso_generico, p.desde.aTexto(), p.hasta.aTexto(), p.fHasta.aTexto())
}

/** Fase 30A (decisión 9b): el enlace «Cómo funciona» junto a la ficha del método, con el dibujo fijo y la idea del método en tres frases. */
@Composable
fun EnlaceComoFunciona(metodo: MetodoId) {
    var abierto by remember { mutableStateOf(false) }
    es.rafael.calcnumerica.nativa.ui.componentes.BotonAyudaMetodo(stringResource(R.string.rz_como_funciona), "rz_como_funciona") { abierto = true } // A-008
    if (!abierto) return
    val familia = FamiliaRaiz.de(metodo)
    AlertDialog(
        onDismissRequest = { abierto = false },
        title = { Text(stringResource(R.string.rz_como_funciona_titulo, stringResource(metodo.nombreRes()))) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LinePlot(ExplicarRaices.ilustracion(familia), stringResource(R.string.rz_como_funciona), alto = 200.dp)
                TextoConGlosario(stringResource(explicacionFamilia(familia)), MaterialTheme.typography.bodyMedium, Modifier.testTag("rz_como_funciona_texto"))
            }
        },
        confirmButton = { TextButton(onClick = { abierto = false }) { Text(stringResource(R.string.glo_cerrar)) } },
        modifier = Modifier.testTag("rz_como_funciona_dialogo"),
    )
}

private fun explicacionFamilia(f: FamiliaRaiz): Int = when (f) {
    FamiliaRaiz.TANGENTE -> R.string.rz_cf_tangente
    FamiliaRaiz.SECANTE -> R.string.rz_cf_secante
    FamiliaRaiz.ENCIERRO -> R.string.rz_cf_encierro
    FamiliaRaiz.PUNTO_FIJO -> R.string.rz_cf_punto_fijo
    FamiliaRaiz.AUTOMATICO -> R.string.rz_cf_automatico
}
