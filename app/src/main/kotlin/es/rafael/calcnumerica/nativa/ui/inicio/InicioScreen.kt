package es.rafael.calcnumerica.nativa.ui.inicio

import java.lang.System
import es.rafael.calcnumerica.nativa.ui.theme.rellenoContenido
import es.rafael.calcnumerica.nativa.ui.theme.huecoContenido
import es.rafael.calcnumerica.nativa.ui.theme.margenContenido
import es.rafael.calcnumerica.nativa.ui.theme.formaContenido
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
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
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.AreaChart
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.GridOn
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.automirrored.outlined.ShowChart
import androidx.compose.material.icons.outlined.Timeline
import androidx.compose.material.icons.outlined.TrackChanges
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import es.rafael.calcnumerica.core.common.Nivel
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.dominio.Inicio
import es.rafael.calcnumerica.nativa.dominio.Modulo
import es.rafael.calcnumerica.nativa.ui.componentes.CabeceraModulo
import es.rafael.calcnumerica.nativa.ui.conIndices

/**
 * Fase 30A (usabilidad, U1): la pantalla de Inicio, primera pestaña de la barra (la app sigue abriendo en la Calculadora). Responde a «¿qué
 * puedo hacer aquí?»: un buscador, las tareas frecuentes en palabras de tarea con sus métodos, «Seguir donde lo dejé», los favoritos y «Prueba
 * esto», una propuesta diaria que abre su módulo con los datos puestos. Fase 30B: «Tus datos» (a «Mis datos») y el recorrido guiado.
 */
@Composable
fun InicioScreen(
    nivel: Nivel,
    ocultos: Set<Modulo>,
    recientes: List<Modulo>,
    favoritos: List<Modulo>,
    onAbrir: (String) -> Unit,
    onCatalogo: () -> Unit,
    onBuscar: () -> Unit,
    onPrueba: (Inicio.Prueba) -> Unit,
    /** Fase 30B: «Tus datos» (cuántas variables y funciones y el proyecto abierto), que abre «Mis datos». */
    datos: TusDatos? = null,
    onMisDatos: () -> Unit = {},
    dia: Long = System.currentTimeMillis() / 86_400_000L,
) {
    val prueba = remember(dia) { Inicio.pruebaDelDia(dia) }
    Scaffold(modifier = Modifier.testTag("pantalla_inicio"), topBar = { CabeceraModulo(stringResource(R.string.ini_titulo), onVolver = null, usaAngulos = false) }) { relleno ->
        Column(
            Modifier.fillMaxSize().padding(relleno).verticalScroll(rememberScrollState()).padding(horizontal = margenContenido(16.dp), vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(huecoContenido(16.dp)),
        ) {
            Text(stringResource(R.string.ini_pregunta), style = MaterialTheme.typography.headlineSmall)
            Buscador(onBuscar)
            Seccion(stringResource(R.string.ini_tareas))
            Tareas(Inicio.tareas(nivel, ocultos), onAbrir, onCatalogo)
            if (recientes.isNotEmpty()) {
                Seccion(stringResource(R.string.ini_seguir))
                Chips(recientes.filter { it !in ocultos }, "ini_reciente", onAbrir)
            }
            if (favoritos.isNotEmpty()) {
                Seccion(stringResource(R.string.ini_favoritos))
                Chips(favoritos.filter { it !in ocultos }, "ini_favorito", onAbrir)
            }
            datos?.let { TarjetaTusDatos(it, onMisDatos) }
            PruebaEsto(prueba) { onPrueba(prueba) }
            // fase 30B: el recorrido con globos, a mano para quien empieza
            val recorrido = es.rafael.calcnumerica.nativa.ui.recorrido.LocalRecorrido.current
            androidx.compose.material3.TextButton(onClick = recorrido::empezar, modifier = Modifier.heightIn(min = 48.dp).testTag("ini_recorrido")) {
                Icon(Icons.Outlined.Explore, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.ini_recorrido))
            }
        }
    }
}

@Composable
private fun Seccion(titulo: String) = Text(titulo, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)

/**
 * Un buscador «de mentira»: al tocarlo se abre la búsqueda de siempre (módulos, métodos, funciones y variables). A-005 (propuestas de A): destacado
 * con el contorno del color principal, justo bajo la pregunta.
 */
@Composable
private fun Buscador(onBuscar: () -> Unit) {
    Surface(
        onClick = onBuscar, shape = formaContenido(28.dp), color = MaterialTheme.colorScheme.surface,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("ini_buscar"),
    ) {
        Row(Modifier.padding(horizontal = 18.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Search, contentDescription = null)
            Spacer(Modifier.width(12.dp))
            Text(stringResource(R.string.ini_buscar), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun icono(t: Inicio.Tarea): ImageVector = when (t) {
    Inicio.Tarea.CUENTA -> Icons.Outlined.Calculate
    Inicio.Tarea.ECUACION -> Icons.Outlined.TrackChanges
    Inicio.Tarea.DIBUJAR -> Icons.AutoMirrored.Outlined.ShowChart
    Inicio.Tarea.DERIVAR -> Icons.AutoMirrored.Outlined.TrendingUp
    Inicio.Tarea.INTEGRAR -> Icons.Outlined.AreaChart
    Inicio.Tarea.MATRICES -> Icons.Outlined.GridOn
    Inicio.Tarea.ESTADISTICA -> Icons.Outlined.BarChart
    Inicio.Tarea.EDO -> Icons.Outlined.Timeline
    Inicio.Tarea.TODO -> Icons.Outlined.Apps
}

/**
 * Las tareas en tarjetas de dos columnas de igual ancho (tres desde 600 dp), filas de igual alto: icono, la tarea y sus métodos. A-005 (propuestas
 * de A): con contorno sobre la superficie, el alto que pida su texto (entero, sin «…») y una sola columna si en dos no queda sitio para leerlo
 * (320 dp con la interfaz al 130 %).
 */
@Composable
private fun Tareas(tareas: List<Inicio.Tarea>, onAbrir: (String) -> Unit, onCatalogo: () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val hueco = huecoContenido(10.dp)
        val columnas = when {
            maxWidth >= 600.dp -> 3
            (maxWidth - hueco) / 2 >= ANCHO_MINIMO_TAREA -> 2
            else -> 1
        }
        Column(verticalArrangement = Arrangement.spacedBy(hueco)) {
            for (fila in tareas.chunked(columnas)) {
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(hueco)) {
                    for (t in fila) {
                        Surface(
                            onClick = { t.modulo?.let { onAbrir(it.ruta) } ?: onCatalogo() },
                            shape = formaContenido(16.dp), color = MaterialTheme.colorScheme.surface, contentColor = MaterialTheme.colorScheme.onSurface,
                            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.weight(1f).fillMaxHeight().heightIn(min = 48.dp).testTag("ini_tarea_${t.name.lowercase()}"),
                        ) {
                            Column(Modifier.padding(rellenoContenido(12.dp)), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Icon(icono(t), contentDescription = null, modifier = Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
                                Text(stringResource(t.titulo), style = MaterialTheme.typography.titleSmall)
                                Text(
                                    stringResource(t.metodos).conIndices(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.testTag("ini_tarea_${t.name.lowercase()}_metodos"),
                                )
                            }
                        }
                    }
                    // rft 2 (2026-12-05): sin hueco de relleno; la última, si va sola en su fila, la ocupa entera
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Chips(modulos: List<Modulo>, prefijo: String, onAbrir: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (m in modulos) {
            AssistChip(onClick = { onAbrir(m.ruta) }, label = { Text(stringResource(m.nombre), maxLines = 1) }, modifier = Modifier.heightIn(min = 48.dp).testTag("${prefijo}_${m.name.lowercase()}"))
        }
    }
}

/** Fase 30B: lo que hay en «Mis datos», para la tarjeta de Inicio. */
data class TusDatos(val variables: Int, val funciones: Int, val proyecto: String)

/** Fase 30B: «Tus datos» en una línea (variables · funciones · proyecto); al tocarla, «Mis datos». */
@Composable
private fun TarjetaTusDatos(d: TusDatos, onAbrir: () -> Unit) {
    Surface(
        onClick = onAbrir, shape = formaContenido(16.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp).testTag("ini_mis_datos"),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.FolderOpen, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.ini_tus_datos), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.ini_tus_datos_resumen, d.variables, d.funciones, d.proyecto), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** La propuesta del día, en una tarjeta de color: la pregunta y «Probar», que abre su módulo con la función y el intervalo puestos. */
@Composable
private fun PruebaEsto(p: Inicio.Prueba, onProbar: () -> Unit) {
    Surface(
        shape = formaContenido(16.dp), color = MaterialTheme.colorScheme.tertiaryContainer, contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        modifier = Modifier.fillMaxWidth().testTag("ini_prueba"),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Lightbulb, contentDescription = null)
                Spacer(Modifier.width(10.dp))
                Text(stringResource(R.string.ini_prueba), style = MaterialTheme.typography.titleMedium)
            }
            Text(stringResource(p.pregunta).conIndices(), style = MaterialTheme.typography.bodyLarge)
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                FilledTonalButton(onClick = onProbar, modifier = Modifier.heightIn(min = 48.dp).testTag("ini_prueba_abrir")) {
                    Text(stringResource(R.string.ini_prueba_abrir) + " · " + stringResource(p.destino.nombre))
                }
            }
        }
    }
}

/** A-005: el ancho mínimo de una tarjeta de tarea para ir en dos columnas (si no, una). */
private val ANCHO_MINIMO_TAREA = 136.dp

