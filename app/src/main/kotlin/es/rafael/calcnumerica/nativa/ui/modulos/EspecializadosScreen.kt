package es.rafael.calcnumerica.nativa.ui.modulos

import androidx.compose.foundation.clickable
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
import es.rafael.calcnumerica.nativa.dominio.Niveles
import es.rafael.calcnumerica.nativa.ui.nombreRes

/**
 * «Métodos especializados» (SPEC §2, nivel Avanzado; la lista es la de PLAN, Decisiones): cada uno vive en el menú de su módulo; esta página los
 * reúne y abre el módulo de cada uno.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EspecializadosScreen(onVolver: () -> Unit, onAbrir: (String) -> Unit, modifier: Modifier = Modifier) {
    Scaffold(
        modifier = modifier.testTag("pantalla_especializados"),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.es_titulo)) },
                navigationIcon = { TextButton(onClick = onVolver, modifier = Modifier.testTag("boton_volver")) { Text(stringResource(R.string.accion_volver)) } },
            )
        },
    ) { relleno ->
        Column(Modifier.fillMaxSize().padding(relleno).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
            Text(stringResource(R.string.es_explicacion), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(bottom = 8.dp))
            for (m in Niveles.ESPECIALIZADOS) {
                val modulo = Niveles.moduloDe(m)
                Column(Modifier.fillMaxWidth().clickable { onAbrir(modulo.ruta) }.padding(vertical = 10.dp).testTag("es_${m.name.lowercase()}")) {
                    Text(stringResource(m.nombreRes()), style = MaterialTheme.typography.bodyLarge)
                    Text(stringResource(R.string.es_en_modulo, stringResource(modulo.nombre)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                HorizontalDivider()
            }
        }
    }
}
