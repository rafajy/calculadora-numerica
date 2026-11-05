package es.rafael.calcnumerica.nativa.ui.diagnostico

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.plataforma.InfoEntorno
import es.rafael.calcnumerica.nativa.plataforma.leerInfoEntorno

/** Segunda pantalla de la fase 0: datos de la app y del dispositivo (y prueba de la navegación Atrás). */
@Composable
fun EntornoScreen(onVolver: () -> Unit) {
    val contexto = LocalContext.current
    val info = remember(contexto) { leerInfoEntorno(contexto) }
    EntornoContenido(info = info, oscuro = isSystemInDarkTheme(), onVolver = onVolver)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EntornoContenido(info: InfoEntorno, oscuro: Boolean, onVolver: () -> Unit, modifier: Modifier = Modifier) {
    Scaffold(
        modifier = modifier.testTag("pantalla_entorno"),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.entorno_titulo)) },
                navigationIcon = {
                    TextButton(onClick = onVolver, modifier = Modifier.testTag("boton_volver")) {
                        Text(stringResource(R.string.accion_volver))
                    }
                },
            )
        },
    ) { relleno ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(relleno)
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(stringResource(R.string.entorno_aplicacion), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.entorno_version, info.versionName, info.versionCode))
            Text(stringResource(R.string.entorno_identificador, info.applicationId))
            Text(
                stringResource(R.string.entorno_tema, stringResource(if (oscuro) R.string.tema_oscuro else R.string.tema_claro)),
                modifier = Modifier.testTag("texto_tema"),
            )
            Text(stringResource(R.string.entorno_dispositivo), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 12.dp))
            Text(stringResource(R.string.entorno_modelo, info.modelo))
            Text(stringResource(R.string.entorno_android, info.release, info.api))
            Text(stringResource(R.string.entorno_abi, info.abi))
            Text(stringResource(R.string.entorno_permisos), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 12.dp))
            if (info.permisosAjenos.isEmpty()) {
                Text(stringResource(R.string.entorno_sin_permisos), modifier = Modifier.testTag("texto_sin_permisos"))
            } else {
                for (p in info.permisosAjenos) Text(p)
            }
            if (info.permisosPropios.isNotEmpty()) {
                Text(stringResource(R.string.entorno_permisos_propios, info.permisosPropios.joinToString()), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
