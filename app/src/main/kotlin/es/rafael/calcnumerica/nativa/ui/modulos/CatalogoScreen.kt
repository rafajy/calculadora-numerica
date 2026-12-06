package es.rafael.calcnumerica.nativa.ui.modulos

import es.rafael.calcnumerica.nativa.ui.theme.rellenoContenido
import es.rafael.calcnumerica.nativa.ui.theme.margenContenido
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.SuggestionChip
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import es.rafael.calcnumerica.core.common.Nivel
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.dominio.Campo
import es.rafael.calcnumerica.nativa.dominio.ListaModulos
import es.rafael.calcnumerica.nativa.dominio.Modulo
import es.rafael.calcnumerica.nativa.dominio.Niveles
import es.rafael.calcnumerica.nativa.dominio.nombreRes
import es.rafael.calcnumerica.nativa.ui.SelectorNivel
import es.rafael.calcnumerica.nativa.ui.componentes.CabeceraModulo
import es.rafael.calcnumerica.nativa.ui.componentes.IconoModulo
import es.rafael.calcnumerica.nativa.dominio.tarea
import es.rafael.calcnumerica.nativa.ui.componentes.CampoTexto
import es.rafael.calcnumerica.nativa.ui.componentes.textosRecursos
import es.rafael.calcnumerica.nativa.ui.iconos.Iconos

/**
 * Catálogo de módulos (SPEC §2): un buscador (fase 20B), «Ordenar: por nivel | por campo» (fase 29B), Ayuda y Ajustes, los favoritos y los
 * recientes del proyecto (fase 29B) y los módulos, sin los desactivados en Ajustes ([ocultos]):
 * - **por nivel**: el nivel de uso del proyecto abierto (se cambia aquí mismo, es reversible) y los módulos de ese nivel agrupados por nivel; al
 *   final, qué añadiría el nivel siguiente;
 * - **por campo**: todos los módulos, en los 21 campos de [Campo], plegables, con su color y su número de módulos. La app usa entonces el nivel
 *   Avanzado (lo da la navegación), pero [nivel], el del proyecto, no cambia: vuelve al elegir «por nivel».
 *
 * Detallada (fase 30C): cada módulo en una tarjeta con su icono, su tarea, sus métodos y su estrella de favorito; [compacta]: una rejilla de
 * iconos con su nombre (mantener pulsado marca un favorito).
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
    porCampo: Boolean = false,
    onPorCampo: (Boolean) -> Unit = {},
    recientes: List<Modulo> = emptyList(),
    favoritos: List<Modulo> = emptyList(),
    onFavorito: (Modulo) -> Unit = {},
) {
    var consulta by rememberSaveable { mutableStateOf("") }
    var abiertos by rememberSaveable { mutableStateOf(emptyList<String>()) }
    val t = textosRecursos()
    val efectivo = if (porCampo) Nivel.AVANZADO else nivel
    val visibles = remember(efectivo, ocultos, consulta) { ListaModulos.visibles(efectivo, ocultos, consulta, t) }
    val esFavorito: (Modulo) -> Boolean = { it in favoritos }
    Scaffold(
        modifier = modifier.testTag("pantalla_catalogo"),
        topBar = {
            CabeceraModulo(stringResource(R.string.cat_titulo), onVolver = onVolver)
        },
    ) { relleno ->
        // Son ~75 filas: una columna con desplazamiento (no perezosa) mantiene todas accesibles a las pruebas.
        Column(Modifier.fillMaxSize().padding(relleno).verticalScroll(rememberScrollState()).padding(horizontal = margenContenido(16.dp), vertical = 8.dp)) {
            // fase 29B, revisada: lo de encima de los módulos en pocas líneas (buscar con Ayuda y Ajustes; niveles y «Campos» en una sola fila;
            // favoritos y recientes en chips), para que la lista empiece pronto
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                CampoTexto(etiqueta = stringResource(R.string.cat_buscar), valor = consulta, etiquetaTest = "cat_buscar", modifier = Modifier.weight(1f)) { consulta = it }
                val ayuda = stringResource(R.string.cat_ayuda)
                val ajustes = stringResource(R.string.cat_ajustes)
                IconButton(onClick = onAyuda, modifier = Modifier.size(48.dp).semantics { contentDescription = ayuda }.testTag("boton_ayuda")) { Icon(Iconos.Ayuda, contentDescription = null) }
                IconButton(onClick = onAjustes, modifier = Modifier.size(48.dp).semantics { contentDescription = ajustes }.testTag("boton_ajustes")) { Icon(Iconos.Ajustes, contentDescription = null) }
            }
            if (consulta.isBlank()) {
                SelectorVista(nivel, porCampo, { n -> onPorCampo(false); onNivel(n) }, { onPorCampo(true) }, Modifier.fillMaxWidth().padding(top = 4.dp))
                if (porCampo) {
                    Text(
                        stringResource(R.string.cat_nota_campo, stringResource(nivel.nombreRes())), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp).testTag("cat_nota_campo"),
                    )
                }
                // los favoritos y los recientes que se ven con esta vista (un módulo de un nivel superior no sale «por nivel»)
                val favoritosVisibles = favoritos.filter { it in visibles }
                val recientesVisibles = recientes.filter { it in visibles }
                if (favoritosVisibles.isEmpty()) {
                    Text(stringResource(R.string.cat_como_favorito), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp).testTag("cat_como_favorito"))
                }
                // favoritos (★) y recientes (que no sean ya favoritos), juntos en chips pequeños
                AccesosRapidos(favoritosVisibles, recientesVisibles.filter { it !in favoritosVisibles }, onAbrir)
            }
            if (visibles.isEmpty()) Text(stringResource(R.string.cat_sin_resultados), Modifier.padding(top = 12.dp).testTag("cat_sin_resultados"))
            if (porCampo) {
                for (campo in Campo.entries) {
                    val delCampo = campo.modulos.filter { it in visibles }
                    if (delCampo.isEmpty()) continue
                    // al buscar, los campos con resultados se ven abiertos
                    val abierto = consulta.isNotBlank() || campo.name in abiertos
                    CabeceraCampo(campo, delCampo.size, abierto) { abiertos = if (campo.name in abiertos) abiertos - campo.name else abiertos + campo.name }
                    if (abierto) Lista(delCampo, compacta, proyectoActivo, onAbrir, esFavorito, onFavorito)
                }
            } else {
                for (n in Nivel.entries.filter { it <= nivel }) {
                    val delNivel = visibles.filter { it.nivel == n }
                    if (delNivel.isEmpty()) continue
                    Text(stringResource(n.nombreRes()), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))
                    HorizontalDivider()
                    Lista(delNivel, compacta, proyectoActivo, onAbrir, esFavorito, onFavorito)
                }
            }
            val desactivados = ocultos.count { it.nivel <= efectivo }
            if (desactivados > 0 && consulta.isBlank()) {
                Text(
                    stringResource(R.string.cat_ocultos, desactivados), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 16.dp).testTag("cat_ocultos"),
                )
            }
            val siguientes = Niveles.anade(nivel)
            if (!porCampo && siguientes.isNotEmpty() && consulta.isBlank()) {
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

/**
 * La vista del catálogo en una sola fila: los tres niveles (elegir uno es la vista por nivel con ese nivel del proyecto) y «Campos» (la vista por
 * campo). Etiquetas `nivel_simple`, `nivel_intermedio`, `nivel_avanzado` y `cat_orden_campo`.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SelectorVista(nivel: Nivel, porCampo: Boolean, onNivel: (Nivel) -> Unit, onCampos: () -> Unit, modifier: Modifier = Modifier) {
    val total = Nivel.entries.size + 1
    SingleChoiceSegmentedButtonRow(modifier.testTag("selector_nivel")) {
        for ((i, n) in Nivel.entries.withIndex()) {
            SegmentedButton(!porCampo && n == nivel, { onNivel(n) }, SegmentedButtonDefaults.itemShape(i, total), icon = {}, modifier = Modifier.testTag("nivel_${n.name.lowercase()}")) {
                Text(stringResource(n.nombreRes()), maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 13.sp)
            }
        }
        SegmentedButton(porCampo, onCampos, SegmentedButtonDefaults.itemShape(total - 1, total), icon = {}, modifier = Modifier.testTag("cat_orden_campo")) {
            Text(stringResource(R.string.cat_campos), maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 13.sp)
        }
    }
}

/**
 * Los favoritos, en chips pequeños («★ …», `fav_modulo_…`), y los recientes en UNA línea plegada («↺ Recientes: EDO, Raíces… ▾», `cat_recientes`) que
 * al tocarla muestra sus chips (`rec_modulo_…`). Cada chip abre su módulo.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AccesosRapidos(favoritos: List<Modulo>, recientes: List<Modulo>, onAbrir: (String) -> Unit) {
    var recientesAbiertos by rememberSaveable { mutableStateOf(false) }
    val estrella = stringResource(R.string.cat_favoritos)
    @Composable
    fun Chip(m: Modulo, signo: String, prefijo: String) {
        val nombre = stringResource(m.nombre)
        val descripcion = stringResource(R.string.cat_chip, estrella, nombre)
        SuggestionChip(
            onClick = { onAbrir(m.ruta) },
            label = { Text(stringResource(R.string.cat_chip, signo, nombre), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            modifier = Modifier.widthIn(max = 200.dp).heightIn(min = 48.dp).semantics { contentDescription = descripcion }.testTag("${prefijo}modulo_${m.name.lowercase()}"),
        )
    }
    if (favoritos.isNotEmpty()) {
        FlowRow(Modifier.fillMaxWidth().padding(top = 2.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) { for (m in favoritos) Chip(m, "★", "fav_") }
    }
    if (recientes.isEmpty()) return
    val nombres = recientes.map { stringResource(it.nombre) }.joinToString(", ")
    val estado = stringResource(if (recientesAbiertos) R.string.seccion_abierta else R.string.seccion_cerrada)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 40.dp).clickable(role = Role.Button) { recientesAbiertos = !recientesAbiertos }.semantics { stateDescription = estado }.testTag("cat_recientes"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "↺ " + stringResource(R.string.cat_recientes) + " " + nombres, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f),
        )
        Text(stringResource(if (recientesAbiertos) R.string.ay_cerrar else R.string.ay_abrir), style = MaterialTheme.typography.titleMedium)
    }
    if (recientesAbiertos) FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) { for (m in recientes) Chip(m, "↺", "rec_") }
}

/** «Por nivel | Por campo» (Ajustes). Etiquetas `cat_orden_nivel` y `cat_orden_campo`. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SelectorOrden(porCampo: Boolean, onPorCampo: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    SingleChoiceSegmentedButtonRow(modifier.testTag("cat_orden")) {
        SegmentedButton(!porCampo, { onPorCampo(false) }, SegmentedButtonDefaults.itemShape(0, 2), icon = {}, modifier = Modifier.testTag("cat_orden_nivel")) { Text(stringResource(R.string.cat_por_nivel), maxLines = 1) }
        SegmentedButton(porCampo, { onPorCampo(true) }, SegmentedButtonDefaults.itemShape(1, 2), icon = {}, modifier = Modifier.testTag("cat_orden_campo")) { Text(stringResource(R.string.cat_por_campo), maxLines = 1) }
    }
}

/** El color de acento de [campo] en el tema actual (claro u oscuro). */
@Composable
fun colorDe(campo: Campo): Color = Color(if (MaterialTheme.colorScheme.surface.luminance() < 0.5f) campo.colorOscuro else campo.colorClaro)

/** La cabecera plegable de un campo: su color, su nombre y cuántos módulos tiene (`campo_<nombre>`). */
@Composable
private fun CabeceraCampo(campo: Campo, numero: Int, abierto: Boolean, onAlternar: () -> Unit) {
    val estado = stringResource(if (abierto) R.string.seccion_abierta else R.string.seccion_cerrada)
    Row(
        Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onAlternar).semantics { stateDescription = estado }
            .testTag("campo_${campo.name.lowercase()}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(6.dp).height(32.dp).background(colorDe(campo), RoundedCornerShape(3.dp)))
        Text(
            stringResource(R.string.cat_campo_n, stringResource(campo.nombre), numero), style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f).padding(horizontal = 10.dp),
        )
        Text(stringResource(if (abierto) R.string.ay_cerrar else R.string.ay_abrir), style = MaterialTheme.typography.titleMedium)
    }
    HorizontalDivider()
}

/** [modulos] como lista detallada o como rejilla. [prefijo] distingue las etiquetas de prueba de favoritos y recientes (`fav_modulo_…`). */
@Composable
private fun Lista(
    modulos: List<Modulo>, compacta: Boolean, proyectoActivo: String?, onAbrir: (String) -> Unit,
    esFavorito: (Modulo) -> Boolean, onFavorito: (Modulo) -> Unit, prefijo: String = "",
) {
    if (compacta) RejillaModulos(modulos, onAbrir, esFavorito, onFavorito, prefijo)
    else for (m in modulos) FilaModulo(m, proyectoActivo, onAbrir, esFavorito(m), onFavorito, prefijo)
}

/**
 * Un módulo en la lista detallada (fase 30C, decisión 14): una tarjeta con su icono en el color de su campo, su nombre, su tarea en palabras llanas y,
 * más pequeños, sus métodos; y su estrella de favorito (`<prefijo>favorito_…`). Toda la tarjeta, salvo la estrella, abre el módulo. A-006 (propuestas
 * de A): más baja (nombre a 14 sp, tarea a 12 sp y métodos a 11 sp, enteros; el relleno, el de la densidad) y la estrella de 48 dp.
 */
@Composable
private fun FilaModulo(modulo: Modulo, proyectoActivo: String?, onAbrir: (String) -> Unit, favorito: Boolean, onFavorito: (Modulo) -> Unit, prefijo: String) {
    val nombre = stringResource(modulo.nombre)
    OutlinedCard(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier
                    .weight(1f)
                    .clickable { onAbrir(modulo.ruta) }
                    .heightIn(min = 48.dp)
                    .padding(start = rellenoContenido(10.dp), top = rellenoContenido(8.dp), bottom = rellenoContenido(8.dp))
                    .testTag("${prefijo}modulo_${modulo.name.lowercase()}"),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconoModulo(modulo, 36.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(nombre, style = MaterialTheme.typography.titleSmall)
                    Text(stringResource(modulo.tarea), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("${prefijo}tarea_modulo_${modulo.name.lowercase()}"))
                    Text(
                        if (modulo == Modulo.PROYECTOS && proyectoActivo != null) stringResource(R.string.cat_proyecto_abierto, proyectoActivo) else stringResource(modulo.descripcion),
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp, lineHeight = 14.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Estrella(modulo, favorito, onFavorito, prefijo)
        }
    }
}

/** La estrella de favorito de un módulo (`<prefijo>favorito_…`): vacía o rellena. */
@Composable
private fun Estrella(modulo: Modulo, favorito: Boolean, onFavorito: (Modulo) -> Unit, prefijo: String) {
    val descripcion = stringResource(if (favorito) R.string.cat_quitar_favorito else R.string.cat_marcar_favorito, stringResource(modulo.nombre))
    IconButton(onClick = { onFavorito(modulo) }, modifier = Modifier.size(48.dp).semantics { contentDescription = descripcion }.testTag("${prefijo}favorito_${modulo.name.lowercase()}")) {
        Icon(
            if (favorito) Iconos.EstrellaLlena else Iconos.Estrella, contentDescription = null, modifier = Modifier.size(22.dp),
            tint = if (favorito) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Fase 20B: la lista compacta, solo los nombres en una rejilla de 2 columnas (3 si hay al menos 480 dp); mantener pulsado marca un favorito (★). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RejillaModulos(modulos: List<Modulo>, onAbrir: (String) -> Unit, esFavorito: (Modulo) -> Boolean, onFavorito: (Modulo) -> Unit, prefijo: String) {
    BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        val columnas = if (maxWidth >= 480.dp) 3 else 2
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (fila in modulos.chunked(columnas)) {
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (m in fila) {
                        OutlinedCard(Modifier.weight(1f).fillMaxHeight().heightIn(min = 48.dp)) {
                            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                                // fase 30C: la rejilla de iconos, cada uno en el color de su campo, con el nombre debajo
                                Column(
                                    Modifier.weight(1f).fillMaxHeight().combinedClickable(onLongClick = { onFavorito(m) }) { onAbrir(m.ruta) }.padding(start = 8.dp, top = 8.dp, bottom = 8.dp)
                                        .testTag("${prefijo}modulo_${m.name.lowercase()}"),
                                    verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
                                ) {
                                    IconoModulo(m, 32.dp)
                                    Text(stringResource(m.nombre), style = MaterialTheme.typography.bodyMedium, maxLines = 3)
                                }
                                Estrella(m, esFavorito(m), onFavorito, prefijo)
                            }
                        }
                    }
                    // rft 2 (2026-12-05): sin hueco de relleno; la última, si va sola en su fila, la ocupa entera
                }
            }
        }
    }
}
