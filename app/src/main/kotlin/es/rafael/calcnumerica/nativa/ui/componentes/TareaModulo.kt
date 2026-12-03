package es.rafael.calcnumerica.nativa.ui.componentes

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.navigation.NavBackStackEntry
import es.rafael.calcnumerica.nativa.dominio.Campo
import es.rafael.calcnumerica.nativa.dominio.CatalogoPersonal
import es.rafael.calcnumerica.nativa.dominio.Modulo
import es.rafael.calcnumerica.nativa.dominio.tarea
import es.rafael.calcnumerica.nativa.ui.iconos.icono
import es.rafael.calcnumerica.nativa.ui.modulos.colorDe

/**
 * Fase 30C: el módulo de la pantalla que se está dibujando, según la ruta de SU entrada de navegación (no la de la pantalla visible: durante la
 * transición entre dos módulos cada uno conserva el suyo). `null` fuera de la navegación (pruebas de un componente suelto).
 */
@Composable
fun moduloDePantalla(): Modulo? = (LocalViewModelStoreOwner.current as? NavBackStackEntry)?.destination?.route?.let { CatalogoPersonal.moduloDeRuta(it) }

/** Fase 30C (decisión 14): el icono de [modulo] en un círculo del color de su campo (`icono_modulo_<módulo>`). */
@Composable
fun IconoModulo(modulo: Modulo, tamano: Dp, modifier: Modifier = Modifier) {
    val color = colorDe(Campo.de(modulo))
    Box(
        modifier.size(tamano).background(color.copy(alpha = 0.14f), CircleShape).testTag("icono_modulo_${modulo.name.lowercase()}"),
        contentAlignment = Alignment.Center,
    ) {
        Icon(modulo.icono, contentDescription = null, tint = color, modifier = Modifier.size(tamano * 0.58f))
    }
}

/**
 * Fase 30C (decisión D5): lo que hace un módulo, arriba de su formulario, en dos líneas: la [tarea] en palabras llanas (`tarea_modulo`) y, debajo y
 * más pequeña, sus [metodos] (`metodos_modulo`), con los términos técnicos explicados al tocarlos. El lenguaje de tarea acompaña al de método.
 */
@Composable
fun TareaModulo(modulo: Modulo?, tarea: String, metodos: String?, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        if (modulo != null) IconoModulo(modulo, 36.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            TextoConGlosario(tarea, MaterialTheme.typography.bodyMedium, Modifier.fillMaxWidth().testTag("tarea_modulo"), color = MaterialTheme.colorScheme.onSurface)
            if (metodos != null) {
                TextoConGlosario(metodos, MaterialTheme.typography.bodySmall, Modifier.fillMaxWidth().testTag("metodos_modulo"), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Fase 30C: la tarea de [modulo] con sus métodos, para las pantallas de módulo que no usan [PantallaModulo] (Gráficos, Conversor, Cuaderno…). */
@Composable
fun TareaDeModulo(modulo: Modulo, modifier: Modifier = Modifier) {
    TareaModulo(modulo, androidx.compose.ui.res.stringResource(modulo.tarea), androidx.compose.ui.res.stringResource(modulo.descripcion), modifier)
}
