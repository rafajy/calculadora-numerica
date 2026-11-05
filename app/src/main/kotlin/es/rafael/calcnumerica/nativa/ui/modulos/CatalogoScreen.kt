package es.rafael.calcnumerica.nativa.ui.modulos

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.dominio.Modulo
import es.rafael.calcnumerica.nativa.dominio.Nivel

/** Catálogo de módulos (SPEC §2), agrupado por nivel. Los que aún no existen se ven como «Próximamente». */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CatalogoScreen(onVolver: () -> Unit, onAbrir: (String) -> Unit, modifier: Modifier = Modifier, proyectoActivo: String? = null) {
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
            for (nivel in Nivel.entries) {
                Text(stringResource(nivel.nombre), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))
                HorizontalDivider()
                for (modulo in Modulo.entries.filter { it.nivel == nivel }) {
                    val ruta = modulo.ruta
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .then(if (ruta != null) Modifier.clickable { onAbrir(ruta) } else Modifier)
                            .padding(vertical = 10.dp)
                            .testTag("modulo_${modulo.name.lowercase()}"),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            stringResource(modulo.nombre),
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (modulo.disponible) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            when {
                                modulo == Modulo.PROYECTOS && proyectoActivo != null -> stringResource(R.string.cat_proyecto_abierto, proyectoActivo)
                                modulo.disponible -> stringResource(R.string.cat_disponible)
                                else -> stringResource(R.string.cat_proximamente)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
