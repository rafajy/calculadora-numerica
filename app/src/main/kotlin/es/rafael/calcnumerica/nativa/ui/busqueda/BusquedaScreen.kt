package es.rafael.calcnumerica.nativa.ui.busqueda

import androidx.compose.foundation.layout.Box
import es.rafael.calcnumerica.nativa.ui.theme.margenContenido
import es.rafael.calcnumerica.nativa.ui.componentes.BotonBorrarCampo
import es.rafael.calcnumerica.nativa.dominio.EstadosVacios
import es.rafael.calcnumerica.nativa.ui.componentes.DibujoVacio
import es.rafael.calcnumerica.nativa.ui.componentes.EstadoVacio
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import es.rafael.calcnumerica.nativa.CalculadoraApp
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.dominio.AccionHallazgo
import es.rafael.calcnumerica.nativa.dominio.Ayuda
import es.rafael.calcnumerica.nativa.dominio.Buscador
import es.rafael.calcnumerica.nativa.dominio.Hallazgo
import es.rafael.calcnumerica.nativa.dominio.IndiceBusqueda
import es.rafael.calcnumerica.nativa.dominio.TipoHallazgo
import es.rafael.calcnumerica.nativa.dominio.nombreRes
import es.rafael.calcnumerica.nativa.ui.LocalNivel
import es.rafael.calcnumerica.nativa.ui.componentes.CabeceraModulo
import es.rafael.calcnumerica.nativa.ui.conIndices
import es.rafael.calcnumerica.nativa.ui.iconos.Iconos

/** Cuántos resultados se muestran como mucho (si hay más, se pide afinar). */
private const val MAX_RESULTADOS = 60

/** La búsqueda de la barra (fase 16A): módulos, métodos, funciones del lenguaje, lo del proyecto abierto y la Ayuda. */
@Composable
fun BusquedaScreen(onVolver: () -> Unit, onAbrir: (String) -> Unit, onInsertar: (String) -> Unit) {
    val app = LocalContext.current.applicationContext as CalculadoraApp
    val definiciones by app.sesion.definiciones.collectAsState()
    val res = LocalResources.current
    val ayuda = remember(res) { Ayuda.cargar(res) }
    val ajustes by app.sesion.ajustes.collectAsState()
    val ocultos = ajustes.ocultos
    val indice = remember(res, ayuda, definiciones, ocultos) { IndiceBusqueda.construir(res::getString, ayuda, definiciones, ocultos) }
    // fase 29B: un método se abre en su módulo con ese método elegido
    BusquedaContenido(indice, onVolver, onAbrir, onInsertar, onMetodo = app.sesion::pedirMetodo)
}

/** El campo de búsqueda (con el foco al entrar) y los resultados agrupados por tipo; lo de niveles superiores, a un toque. */
@Composable
fun BusquedaContenido(
    indice: List<Hallazgo>,
    onVolver: () -> Unit,
    onAbrir: (String) -> Unit,
    onInsertar: (String) -> Unit,
    modifier: Modifier = Modifier,
    /** Antes de abrir el módulo de un método: lo deja pedido para que el módulo lo elija. */
    onMetodo: (es.rafael.calcnumerica.core.common.MetodoId) -> Unit = {},
) {
    var consulta by rememberSaveable { mutableStateOf("") }
    var todos by rememberSaveable { mutableStateOf(false) }
    val nivel = LocalNivel.current
    val busqueda = remember(consulta, todos, nivel, indice) { Buscador.buscar(consulta, indice, nivel, todos) }
    val foco = remember { FocusRequester() }
    LaunchedEffect(Unit) { foco.requestFocus() }
    Scaffold(modifier = modifier.testTag("pantalla_busqueda"), topBar = { CabeceraModulo(stringResource(R.string.bus_titulo), onVolver = onVolver) }) { relleno ->
        Column(Modifier.fillMaxSize().padding(relleno).padding(horizontal = margenContenido(16.dp))) {
            OutlinedTextField(
                value = consulta,
                onValueChange = { consulta = it },
                singleLine = true,
                placeholder = { Text(stringResource(R.string.bus_pista)) },
                leadingIcon = { Icon(Iconos.Buscar, contentDescription = null) },
                trailingIcon = {
                    if (consulta.isNotEmpty()) BotonBorrarCampo("bus_borrar") { consulta = "" }
                },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false, imeAction = ImeAction.Search),
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp).focusRequester(foco).testTag("bus_campo"),
            )
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).testTag("bus_resultados")) {
                when {
                    // fase 30B: con el campo vacío o sin resultados, un dibujo y búsquedas que se pueden tocar
                    consulta.isBlank() -> {
                        EstadoVacio(DibujoVacio.BUSCAR, stringResource(R.string.vacio_buscar_titulo), stringResource(R.string.bus_explicacion), "bus_vacio")
                        Sugerencias { consulta = it }
                    }
                    busqueda.hallazgos.isEmpty() && busqueda.enNivelesSuperiores == 0 -> {
                        Nota(stringResource(R.string.bus_nada, consulta.trim()))
                        Sugerencias { consulta = it }
                    }
                    else -> {
                        val mostrados = busqueda.hallazgos.take(MAX_RESULTADOS)
                        var tipoAnterior: TipoHallazgo? = null
                        for ((i, h) in mostrados.withIndex()) {
                            if (h.tipo != tipoAnterior) {
                                Text(stringResource(nombreTipo(h.tipo)), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 12.dp, bottom = 2.dp))
                                tipoAnterior = h.tipo
                            }
                            Resultado(h, "bus_resultado_$i") {
                                when (val a = h.accion) {
                                    is AccionHallazgo.Abrir -> {
                                        a.metodo?.let(onMetodo)
                                        onAbrir(a.ruta)
                                    }
                                    is AccionHallazgo.Insertar -> onInsertar(a.texto)
                                }
                            }
                        }
                        if (busqueda.hallazgos.size > MAX_RESULTADOS) Nota(stringResource(R.string.bus_afinar, (busqueda.hallazgos.size - MAX_RESULTADOS).toString()))
                        if (busqueda.enNivelesSuperiores > 0) {
                            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    pluralStringResource(R.plurals.bus_mas_niveles, busqueda.enNivelesSuperiores, busqueda.enNivelesSuperiores, stringResource(nivel.nombreRes())),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(onClick = { todos = true }, modifier = Modifier.testTag("bus_mas_niveles")) { Text(stringResource(R.string.bus_mostrar)) }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun nombreTipo(t: TipoHallazgo): Int = when (t) {
    TipoHallazgo.MODULO -> R.string.bus_tipo_modulos
    TipoHallazgo.METODO -> R.string.bus_tipo_metodos
    TipoHallazgo.FUNCION -> R.string.bus_tipo_funciones
    TipoHallazgo.MIA -> R.string.bus_tipo_mias
    TipoHallazgo.AYUDA -> R.string.bus_tipo_ayuda
}

/**
 * Un resultado de la búsqueda: su título, su detalle y la acción («Abrir» o «Insertar»), y toda la fila se toca. A-007 (propuestas de A): título a
 * 14 sp, detalle a 12 sp entero (sin cortar), al menos 48 dp de alto y la acción alineada a la derecha; en un ancho estrecho (al 130 % en 320 dp),
 * debajo del texto.
 */
@Composable
private fun Resultado(h: Hallazgo, etiqueta: String, onClick: () -> Unit) {
    val accion: @Composable () -> Unit = {
        Text(
            stringResource(if (h.accion is AccionHallazgo.Insertar) R.string.bus_insertar else R.string.bus_abrir),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.testTag("${etiqueta}_accion"),
        )
    }
    val textos: @Composable () -> Unit = {
        Text(h.titulo.conIndices(), style = MaterialTheme.typography.titleSmall)
        if (h.detalle.isNotBlank()) {
            Text(h.detalle.conIndices(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.testTag("${etiqueta}_detalle"))
        }
    }
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClick = onClick).testTag(etiqueta)) {
        if (maxWidth < ANCHO_ACCION_DEBAJO) {
            Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                textos()
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) { accion() }
            }
        } else {
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) { textos() }
                Box(Modifier.padding(start = 12.dp)) { accion() }
            }
        }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

/** A-007: por debajo de este ancho la acción de un resultado va debajo de su texto. */
private val ANCHO_ACCION_DEBAJO = 260.dp

@Composable
private fun Nota(texto: String) =
    Text(texto, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 12.dp).testTag("bus_nota"))

/** Fase 30B: las búsquedas sugeridas, en fichas que rellenan el campo ([EstadosVacios.SUGERENCIAS_BUSQUEDA]; `bus_sugerencia_<k>`). */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun Sugerencias(onElegir: (String) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(R.string.vacio_buscar_prueba), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.testTag("bus_sugerencias")) {
            for ((k, s) in EstadosVacios.SUGERENCIAS_BUSQUEDA.withIndex()) {
                androidx.compose.material3.SuggestionChip(onClick = { onElegir(s) }, label = { Text(s) }, modifier = Modifier.heightIn(min = 48.dp).testTag("bus_sugerencia_$k"))
            }
        }
    }
}
