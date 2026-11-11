package es.rafael.calcnumerica.nativa.ui.modulos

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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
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
 * Catálogo de módulos (SPEC §2): el nivel de uso del proyecto abierto (se cambia aquí mismo, es reversible), Ayuda y Ajustes, y los módulos de
 * ese nivel agrupados por nivel, cada uno con una línea que dice qué hace. Al final, qué añadiría el nivel siguiente.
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
) {
    Scaffold(
        modifier = modifier.testTag("pantalla_catalogo"),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.cat_titulo)) },
                navigationIcon = { TextButton(onClick = onVolver, modifier = Modifier.testTag("boton_volver")) { Text(stringResource(R.string.accion_volver)) } },
            )
        },
    ) { relleno ->
        // Son ~30 filas: una columna con desplazamiento (no perezosa) mantiene todas accesibles a las pruebas.
        Column(Modifier.fillMaxSize().padding(relleno).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
            Text(
                if (proyectoActivo != null) stringResource(R.string.cat_nivel_de, proyectoActivo) else stringResource(R.string.cat_nivel),
                style = MaterialTheme.typography.labelLarge,
            )
            SelectorNivel(nivel, onNivel, Modifier.fillMaxWidth().padding(vertical = 4.dp))
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onAyuda, modifier = Modifier.weight(1f).testTag("boton_ayuda")) { Text(stringResource(R.string.cat_ayuda)) }
                OutlinedButton(onClick = onAjustes, modifier = Modifier.weight(1f).testTag("boton_ajustes")) { Text(stringResource(R.string.cat_ajustes)) }
            }
            for (n in Nivel.entries.filter { it <= nivel }) {
                Text(stringResource(n.nombreRes()), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))
                HorizontalDivider()
                for (modulo in Modulo.entries.filter { it.nivel == n }) {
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
            }
            val siguientes = Niveles.anade(nivel)
            if (siguientes.isNotEmpty()) {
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
