package es.rafael.calcnumerica.nativa.ui.ayuda

import kotlinx.coroutines.launch
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.material3.AssistChip
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import es.rafael.calcnumerica.nativa.ui.componentes.CampoTexto
import es.rafael.calcnumerica.nativa.ui.componentes.CabeceraModulo
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import es.rafael.calcnumerica.core.common.Nivel
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.dominio.Ayuda
import es.rafael.calcnumerica.nativa.dominio.EjemploAyuda
import es.rafael.calcnumerica.nativa.dominio.Modulo
import es.rafael.calcnumerica.nativa.dominio.SeccionAyuda
import es.rafael.calcnumerica.nativa.dominio.nombreRes
import es.rafael.calcnumerica.nativa.ui.LocalNivel
import es.rafael.calcnumerica.nativa.ui.theme.EstiloNumerico

/** Ayuda con ejemplos (SPEC §2): las secciones de `ayuda.json` y los módulos de cada nivel. */
@Composable
fun AyudaScreen(onVolver: () -> Unit, onProbar: (String) -> Unit, onAbrir: (String) -> Unit, seccion: String? = null) {
    val res = LocalResources.current
    val secciones = remember(res) { Ayuda.cargar(res) }
    // desde la búsqueda se llega a una sección concreta: esa es la que se abre
    if (seccion != null) AyudaContenido(secciones, onVolver, onProbar, onAbrir, abiertasAlEntrar = setOf(seccion))
    else AyudaContenido(secciones, onVolver, onProbar, onAbrir)
}

/**
 * [secciones] desplegables (la primera abierta); cada ejemplo con su resultado y «Probar», que lo escribe en la calculadora. Al final, los módulos
 * por nivel: los que se ven con el nivel del proyecto tienen «Abrir».
 */
@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun AyudaContenido(
    secciones: List<SeccionAyuda>,
    onVolver: () -> Unit,
    onProbar: (String) -> Unit,
    onAbrir: (String) -> Unit,
    modifier: Modifier = Modifier,
    /** Las secciones abiertas al entrar (por omisión, la primera). */
    abiertasAlEntrar: Set<String> = setOfNotNull(secciones.firstOrNull()?.id),
) {
    var abiertas by rememberSaveable { mutableStateOf(abiertasAlEntrar) }
    fun alternar(id: String) {
        abiertas = if (id in abiertas) abiertas - id else abiertas + id
    }
    Scaffold(
        modifier = modifier.testTag("pantalla_ayuda"),
        topBar = {
            CabeceraModulo(stringResource(R.string.ay_titulo), onVolver = onVolver)
        },
    ) { relleno ->
        Column(Modifier.fillMaxSize().padding(relleno).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
            // fase 30G (usabilidad): la ayuda larga, como referencia con buscador e índice
            var consulta by rememberSaveable { mutableStateOf("") }
            CampoTexto(etiqueta = stringResource(R.string.ay_buscar), valor = consulta, etiquetaTest = "ay_buscar", modifier = Modifier.fillMaxWidth()) { consulta = it }
            val buscando = consulta.isNotBlank()
            val visibles = remember(secciones, consulta) { Ayuda.filtrar(secciones, consulta) }
            val ir = remember(secciones) { secciones.associate { it.id to BringIntoViewRequester() } }
            val ambito = rememberCoroutineScope()
            if (!buscando) {
                Text(stringResource(R.string.ay_indice), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth().testTag("ay_indice")) {
                    for (s in secciones) {
                        AssistChip(
                            onClick = { abiertas = abiertas + s.id; ambito.launch { withFrameNanos { }; ir.getValue(s.id).bringIntoView() } },
                            label = { Text(s.titulo, maxLines = 1) }, modifier = Modifier.heightIn(min = 48.dp).testTag("ay_ir_${s.id}"),
                        )
                    }
                }
            } else if (visibles.isEmpty()) {
                Text(stringResource(R.string.ay_sin_resultados, consulta.trim()), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 12.dp).testTag("ay_sin_resultados"))
            }
            for (s in visibles) {
                // buscando, las secciones que coinciden salen abiertas
                val abierta = buscando || s.id in abiertas
                Box(Modifier.bringIntoViewRequester(ir.getValue(s.id))) { Cabecera(s.titulo, abierta, "ay_seccion_${s.id}") { alternar(s.id) } }
                if (abierta) {
                    Column(Modifier.padding(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (p in s.parrafos) Text(p, style = MaterialTheme.typography.bodyMedium)
                        for ((k, e) in s.ejemplos.withIndex()) Ejemplo(e, "ay_ejemplo_${s.id}_$k") { onProbar(e.entrada) }
                    }
                }
                HorizontalDivider()
            }
            if (!buscando) {
                Cabecera(stringResource(R.string.ay_modulos), MODULOS in abiertas, "ay_seccion_$MODULOS") { alternar(MODULOS) }
                if (MODULOS in abiertas) Modulos(onAbrir)
            }
        }
    }
}

/** La sección final con los módulos por nivel (no viene del JSON). */
const val SECCION_MODULOS = "modulos"

private const val MODULOS = SECCION_MODULOS

@Composable
private fun Cabecera(titulo: String, abierta: Boolean, etiqueta: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp).testTag(etiqueta), verticalAlignment = Alignment.CenterVertically) {
        Text(titulo, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        Text(stringResource(if (abierta) R.string.ay_cerrar else R.string.ay_abrir), style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun Ejemplo(e: EjemploAyuda, etiqueta: String, onProbar: () -> Unit) {
    Surface(tonalElevation = 2.dp, shape = MaterialTheme.shapes.small, modifier = Modifier.fillMaxWidth().testTag(etiqueta)) {
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(e.entrada, style = EstiloNumerico, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.ay_da, e.esperado), style = EstiloNumerico, modifier = Modifier.testTag("${etiqueta}_resultado"))
                e.exacto?.let { Text(stringResource(R.string.ay_exacto, it), style = MaterialTheme.typography.bodySmall) }
                e.nota?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            OutlinedButton(onClick = onProbar, modifier = Modifier.testTag("${etiqueta}_probar")) { Text(stringResource(R.string.ay_probar)) }
        }
    }
}

/** Los módulos de cada nivel, con su descripción; los que se ven con el nivel actual se pueden abrir. */
@Composable
private fun Modulos(onAbrir: (String) -> Unit) {
    val nivel = LocalNivel.current
    Column(Modifier.padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(R.string.ay_modulos_explicacion, stringResource(nivel.nombreRes())), style = MaterialTheme.typography.bodyMedium)
        for (n in Nivel.entries) {
            Text(stringResource(n.nombreRes()), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
            for (m in Modulo.entries.filter { it.nivel == n }) {
                Row(Modifier.fillMaxWidth().testTag("ay_modulo_${m.name.lowercase()}"), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(m.nombre), style = MaterialTheme.typography.bodyMedium)
                        Text(stringResource(m.descripcion), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (m.nivel <= nivel) TextButton(onClick = { onAbrir(m.ruta) }, modifier = Modifier.testTag("ay_abrir_${m.name.lowercase()}")) { Text(stringResource(R.string.ay_abrir_modulo)) }
                }
            }
        }
    }
}
