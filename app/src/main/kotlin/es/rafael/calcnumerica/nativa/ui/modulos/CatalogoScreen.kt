package es.rafael.calcnumerica.nativa.ui.modulos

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
import androidx.compose.material3.OutlinedButton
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
 * Detallada: cada módulo con una línea que dice qué hace y su estrella de favorito; [compacta]: solo los nombres, en una rejilla (mantener pulsado
 * marca un favorito).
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
        Column(Modifier.fillMaxSize().padding(relleno).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
            CampoTexto(etiqueta = stringResource(R.string.cat_buscar), valor = consulta, etiquetaTest = "cat_buscar", modifier = Modifier.fillMaxWidth()) { consulta = it }
            if (consulta.isBlank()) {
                Text(stringResource(R.string.cat_ordenar), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
                SelectorOrden(porCampo, onPorCampo, Modifier.fillMaxWidth().padding(vertical = 4.dp))
                if (porCampo) {
                    Text(
                        stringResource(R.string.cat_nota_campo, stringResource(nivel.nombreRes())), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 4.dp).testTag("cat_nota_campo"),
                    )
                } else {
                    Text(
                        if (proyectoActivo != null) stringResource(R.string.cat_nivel_de, proyectoActivo) else stringResource(R.string.cat_nivel),
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                    SelectorNivel(nivel, onNivel, Modifier.fillMaxWidth().padding(vertical = 4.dp))
                }
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onAyuda, modifier = Modifier.weight(1f).testTag("boton_ayuda")) { Text(stringResource(R.string.cat_ayuda)) }
                    OutlinedButton(onClick = onAjustes, modifier = Modifier.weight(1f).testTag("boton_ajustes")) { Text(stringResource(R.string.cat_ajustes)) }
                }
                // los favoritos y los recientes que se ven con esta ordenación (un módulo de un nivel superior no sale «por nivel»)
                val favoritosVisibles = favoritos.filter { it in visibles }
                if (favoritosVisibles.isNotEmpty()) {
                    TituloSeccion(stringResource(R.string.cat_favoritos), "cat_favoritos")
                    Lista(favoritosVisibles, compacta, proyectoActivo, onAbrir, esFavorito, onFavorito, prefijo = "fav_")
                }
                val recientesVisibles = recientes.filter { it in visibles }
                if (recientesVisibles.isNotEmpty()) {
                    TituloSeccion(stringResource(R.string.cat_recientes), "cat_recientes")
                    Lista(recientesVisibles, compacta, proyectoActivo, onAbrir, esFavorito, onFavorito, prefijo = "rec_")
                }
                if (compacta && favoritos.isEmpty()) {
                    Text(stringResource(R.string.cat_favorito_largo), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
                }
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

/** «Por nivel | Por campo» (catálogo y Ajustes). Etiquetas `cat_orden_nivel` y `cat_orden_campo`. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SelectorOrden(porCampo: Boolean, onPorCampo: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    SingleChoiceSegmentedButtonRow(modifier.testTag("cat_orden")) {
        SegmentedButton(!porCampo, { onPorCampo(false) }, SegmentedButtonDefaults.itemShape(0, 2), icon = {}, modifier = Modifier.testTag("cat_orden_nivel")) { Text(stringResource(R.string.cat_por_nivel), maxLines = 1) }
        SegmentedButton(porCampo, { onPorCampo(true) }, SegmentedButtonDefaults.itemShape(1, 2), icon = {}, modifier = Modifier.testTag("cat_orden_campo")) { Text(stringResource(R.string.cat_por_campo), maxLines = 1) }
    }
}

@Composable
private fun TituloSeccion(texto: String, etiqueta: String) {
    Text(texto, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp).testTag(etiqueta))
    HorizontalDivider()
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

/** Un módulo en la lista detallada: su nombre, qué hace y su estrella de favorito (`<prefijo>favorito_…`). */
@Composable
private fun FilaModulo(modulo: Modulo, proyectoActivo: String?, onAbrir: (String) -> Unit, favorito: Boolean, onFavorito: (Modulo) -> Unit, prefijo: String) {
    val nombre = stringResource(modulo.nombre)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(
            Modifier
                .weight(1f)
                .clickable { onAbrir(modulo.ruta) }
                .padding(vertical = 10.dp)
                .testTag("${prefijo}modulo_${modulo.name.lowercase()}"),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(nombre, style = MaterialTheme.typography.bodyLarge)
            Text(
                if (modulo == Modulo.PROYECTOS && proyectoActivo != null) stringResource(R.string.cat_proyecto_abierto, proyectoActivo) else stringResource(modulo.descripcion),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        val descripcion = stringResource(if (favorito) R.string.cat_quitar_favorito else R.string.cat_marcar_favorito, nombre)
        IconButton(onClick = { onFavorito(modulo) }, modifier = Modifier.size(48.dp).semantics { contentDescription = descripcion }.testTag("${prefijo}favorito_${modulo.name.lowercase()}")) {
            Icon(
                if (favorito) Iconos.EstrellaLlena else Iconos.Estrella, contentDescription = null, modifier = Modifier.size(22.dp),
                tint = if (favorito) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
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
                            Box(
                                Modifier.fillMaxSize().combinedClickable(onLongClick = { onFavorito(m) }) { onAbrir(m.ruta) }.padding(horizontal = 10.dp, vertical = 8.dp)
                                    .testTag("${prefijo}modulo_${m.name.lowercase()}"),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                Text((if (esFavorito(m)) "★ " else "") + stringResource(m.nombre), style = MaterialTheme.typography.bodyMedium, maxLines = 3)
                            }
                        }
                    }
                    repeat(columnas - fila.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}
