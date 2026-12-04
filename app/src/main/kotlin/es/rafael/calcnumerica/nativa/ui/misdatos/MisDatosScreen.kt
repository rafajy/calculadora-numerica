package es.rafael.calcnumerica.nativa.ui.misdatos

import es.rafael.calcnumerica.nativa.ui.theme.formaContenido
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ShowChart
import androidx.compose.material.icons.outlined.DataObject
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.ui.componentes.CabeceraModulo

/**
 * Fase 30B (usabilidad, decisión 5): «Mis datos», lo que el usuario guarda, en un solo sitio: variables, funciones, proyectos y los resultados
 * recientes, cada uno con cuántos hay y para qué sirve. Es el destino del botón «Mis datos» de la barra compacta y de «Tus datos» en Inicio; las
 * pantallas de siempre (Variables, Funciones, Proyectos) no cambian.
 */
@Composable
fun MisDatosScreen(
    variables: Int,
    funciones: Int,
    proyectos: Int,
    proyecto: String,
    recientes: Int,
    onVariables: () -> Unit,
    onFunciones: () -> Unit,
    onProyectos: () -> Unit,
    onRecientes: () -> Unit,
    onVolver: (() -> Unit)?,
) {
    Scaffold(modifier = Modifier.testTag("pantalla_mis_datos"), topBar = { CabeceraModulo(stringResource(R.string.md_titulo), onVolver = onVolver, usaAngulos = false) }) { relleno ->
        Column(
            Modifier.fillMaxSize().padding(relleno).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.md_intro), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Tarjeta(Icons.Outlined.DataObject, stringResource(R.string.md_variables), variables, stringResource(R.string.md_variables_nota), "md_variables", onVariables)
            Tarjeta(Icons.AutoMirrored.Outlined.ShowChart, stringResource(R.string.md_funciones), funciones, stringResource(R.string.md_funciones_nota), "md_funciones", onFunciones)
            Tarjeta(Icons.Outlined.FolderOpen, stringResource(R.string.md_proyectos), proyectos, stringResource(R.string.md_proyectos_nota, proyecto), "md_proyectos", onProyectos)
            Tarjeta(Icons.Outlined.History, stringResource(R.string.md_recientes), recientes, stringResource(R.string.md_recientes_nota), "md_recientes", onRecientes)
        }
    }
}

/** Una tarjeta: icono, nombre con su número a la derecha y una línea de para qué sirve. Toda ella se toca. */
@Composable
private fun Tarjeta(icono: ImageVector, nombre: String, cuantos: Int, nota: String, etiqueta: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick, shape = formaContenido(16.dp), color = MaterialTheme.colorScheme.secondaryContainer, contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = Modifier.fillMaxWidth().heightIn(min = 72.dp).testTag(etiqueta),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icono, contentDescription = null, modifier = Modifier.size(28.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(nombre, style = MaterialTheme.typography.titleMedium)
                Text(nota, style = MaterialTheme.typography.bodySmall)
            }
            Spacer(Modifier.width(10.dp))
            Text(cuantos.toString(), style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.testTag("${etiqueta}_n"))
        }
    }
}
