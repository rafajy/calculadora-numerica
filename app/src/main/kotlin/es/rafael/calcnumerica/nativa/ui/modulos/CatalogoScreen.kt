package es.rafael.calcnumerica.nativa.ui.modulos

import es.rafael.calcnumerica.nativa.ui.componentes.CabeceraModulo
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.OutlinedCard
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import es.rafael.calcnumerica.nativa.dominio.ListaModulos
import es.rafael.calcnumerica.nativa.ui.componentes.CampoTexto
import es.rafael.calcnumerica.nativa.ui.componentes.textosRecursos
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import es.rafael.calcnumerica.core.common.Nivel
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.dominio.Modulo
import es.rafael.calcnumerica.nativa.dominio.Niveles
import es.rafael.calcnumerica.nativa.dominio.nombreRes
import es.rafael.calcnumerica.nativa.ui.SelectorNivel

/**
 * Catálogo de módulos (SPEC §2): el nivel de uso del proyecto abierto (se cambia aquí mismo, es reversible), Ayuda y Ajustes, un buscador (fase 20B) y
 * los módulos de ese nivel agrupados por nivel, sin los desactivados en Ajustes ([ocultos]). Detallada: cada módulo con una línea que dice qué hace;
 * [compacta]: solo los nombres, en una rejilla. Al final, qué añadiría el nivel siguiente.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CatalogoScreen(
    onVolver: () -> Unit,
    onAbrir: (String) -> Unit,
    modifier: Modifier = Modifier,
    proyectoActivo: String? = null,
    nivel: Nivel = Nivel.AVANZADO,
    onNivel: (Nivel) -> Unit = {},
    onAyuda: () -> Unit = {},
    onAjustes: () -> Unit = {},
    ocultos: Set<Modulo> = emptySet(),
    compacta: Boolean = false,
) {
    var consulta by rememberSaveable { mutableStateOf("") }
    val t = textosRecursos()
    val visibles = remember(nivel, ocultos, consulta) { ListaModulos.visibles(nivel, ocultos, consulta, t) }
    Scaffold(
        modifier = modifier.testTag("pantalla_catalogo"),
        topBar = {
            CabeceraModulo(stringResource(R.string.cat_titulo), onVolver = onVolver)
        },
    ) { relleno ->
        // Son ~30 filas: una columna con desplazamiento (no perezosa) mantiene todas accesibles a las pruebas.
        Column(Modifier.fillMaxSize().padding(relleno).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
            CampoTexto(etiqueta = stringResource(R.string.cat_buscar), valor = consulta, etiquetaTest = "cat_buscar", modifier = Modifier.fillMaxWidth()) { consulta = it }
            if (consulta.isBlank()) {
                Text(
                    if (proyectoActivo != null) stringResource(R.string.cat_nivel_de, proyectoActivo) else stringResource(R.string.cat_nivel),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(top = 8.dp),
                )
                SelectorNivel(nivel, onNivel, Modifier.fillMaxWidth().padding(vertical = 4.dp))
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onAyuda, modifier = Modifier.weight(1f).testTag("boton_ayuda")) { Text(stringResource(R.string.cat_ayuda)) }
                    OutlinedButton(onClick = onAjustes, modifier = Modifier.weight(1f).testTag("boton_ajustes")) { Text(stringResource(R.string.cat_ajustes)) }
                }
            }
            if (visibles.isEmpty()) Text(stringResource(R.string.cat_sin_resultados), Modifier.padding(top = 12.dp).testTag("cat_sin_resultados"))
            for (n in Nivel.entries.filter { it <= nivel }) {
                val delNivel = visibles.filter { it.nivel == n }
                if (delNivel.isEmpty()) continue
                Text(stringResource(n.nombreRes()), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))
                HorizontalDivider()
                if (compacta) RejillaModulos(delNivel, onAbrir) else for (modulo in delNivel) FilaModulo(modulo, proyectoActivo, onAbrir)
            }
            val desactivados = ocultos.count { it.nivel <= nivel }
            if (desactivados > 0 && consulta.isBlank()) {
                Text(
                    stringResource(R.string.cat_ocultos, desactivados), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 16.dp).testTag("cat_ocultos"),
                )
            }
            val siguientes = Niveles.anade(nivel)
            if (siguientes.isNotEmpty() && consulta.isBlank()) {
                val siguiente = Nivel.entries[nivel.ordinal + 1]
                Text(
                    stringResource(R.string.cat_mas_en, stringResource(siguiente.nombreRes()), siguientes.map { stringResource(it.nombre) }.joinToString(", ")),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 16.dp).testTag("cat_mas"),
                )
            }
        }
    }
}

/** Un módulo en la lista detallada: su nombre y qué hace. */
@Composable
private fun FilaModulo(modulo: Modulo, proyectoActivo: String?, onAbrir: (String) -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clickable { onAbrir(modulo.ruta) }
            .padding(vertical = 10.dp)
            .testTag("modulo_${modulo.name.lowercase()}"),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(stringResource(modulo.nombre), style = MaterialTheme.typography.bodyLarge)
        Text(
            if (modulo == Modulo.PROYECTOS && proyectoActivo != null) stringResource(R.string.cat_proyecto_abierto, proyectoActivo) else stringResource(modulo.descripcion),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Fase 20B: la lista compacta, solo los nombres en una rejilla de 2 columnas (3 si hay al menos 480 dp). */
@Composable
private fun RejillaModulos(modulos: List<Modulo>, onAbrir: (String) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        val columnas = if (maxWidth >= 480.dp) 3 else 2
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (fila in modulos.chunked(columnas)) {
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (m in fila) {
                        OutlinedCard(
                            onClick = { onAbrir(m.ruta) },
                            modifier = Modifier.weight(1f).fillMaxHeight().heightIn(min = 48.dp).testTag("modulo_${m.name.lowercase()}"),
                        ) {
                            Box(Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 8.dp), contentAlignment = Alignment.CenterStart) {
                                Text(stringResource(m.nombre), style = MaterialTheme.typography.bodyMedium, maxLines = 3)
                            }
                        }
                    }
                    repeat(columnas - fila.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}
