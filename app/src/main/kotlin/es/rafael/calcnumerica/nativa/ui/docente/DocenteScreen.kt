package es.rafael.calcnumerica.nativa.ui.docente

import es.rafael.calcnumerica.nativa.ui.componentes.CabeceraModulo
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import es.rafael.calcnumerica.core.common.Area
import es.rafael.calcnumerica.core.common.MetodoId
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.dominio.Ficha
import es.rafael.calcnumerica.nativa.dominio.Fichas
import es.rafael.calcnumerica.nativa.dominio.PasoAPaso
import es.rafael.calcnumerica.nativa.informes.DatosInforme
import es.rafael.calcnumerica.nativa.ui.componentes.AccionGuardar
import es.rafael.calcnumerica.nativa.ui.componentes.CampoTexto
import es.rafael.calcnumerica.nativa.ui.componentes.ResultadoCard
import es.rafael.calcnumerica.nativa.ui.componentes.TablaTraza
import es.rafael.calcnumerica.nativa.ui.componentes.textosRecursos
import es.rafael.calcnumerica.nativa.ui.conIndices
import es.rafael.calcnumerica.nativa.ui.nombreRes
import es.rafael.calcnumerica.nativa.ui.theme.EstiloNumerico
import es.rafael.calcnumerica.nativa.ui.viewModelConSesion

/** Modo docente (SPEC §15): las fichas de todos los métodos, con su ejemplo ejecutable y el paso a paso. */
@Composable
fun DocenteScreen(onVolver: () -> Unit, metodo: MetodoId? = null) {
    val app = LocalContext.current.applicationContext
    val viewModel: DocenteViewModel = viewModelConSesion { DocenteViewModel(it) { Fichas.cargar(app.resources) } }
    val estado by viewModel.estado.collectAsState()
    // fase 21L: abierta desde un módulo, la ficha de su método; al cerrarla se vuelve al módulo
    var abiertaDesdeModulo by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(estado.cargando, metodo) {
        if (!estado.cargando && metodo != null && !abiertaDesdeModulo) {
            abiertaDesdeModulo = true
            viewModel.abrir(metodo)
        }
    }
    DocenteContenido(
        estado = estado,
        onBuscar = viewModel::buscar,
        onAbrir = viewModel::abrir,
        onCerrar = { if (metodo != null && estado.abierta == metodo) onVolver() else viewModel.cerrar() },
        onEjecutar = viewModel::ejecutarEjemplo,
        onCancelar = viewModel::cancelar,
        onPaso = viewModel::irAPaso,
        guardar = AccionGuardar(viewModel::nombreSugerido, viewModel::guardarComoVariable),
        onVolver = onVolver,
        onArea = viewModel::alternarArea,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocenteContenido(
    estado: EstadoDocente,
    onBuscar: (String) -> Unit,
    onAbrir: (MetodoId) -> Unit,
    onCerrar: () -> Unit,
    onEjecutar: () -> Unit,
    onCancelar: () -> Unit,
    onPaso: (Int) -> Unit,
    guardar: AccionGuardar?,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier,
    onArea: (Area) -> Unit = {},
) {
    val abierta = estado.abierta?.let { estado.fichas[it] }
    BackHandler(enabled = abierta != null) { onCerrar() }
    Scaffold(
        modifier = modifier.testTag("pantalla_docente"),
        topBar = {
            CabeceraModulo(if (abierta != null) stringResource(abierta.metodo.nombreRes()) else stringResource(R.string.doc_titulo), onVolver = { if (abierta != null) onCerrar() else onVolver() })
        },
    ) { relleno ->
        val base = Modifier.fillMaxSize().padding(relleno)
        when {
            estado.cargando -> Column(base.padding(12.dp)) { LinearProgressIndicator(Modifier.fillMaxWidth().testTag("doc_cargando")) }
            estado.errorCarga != null -> Text(stringResource(R.string.doc_error_carga, estado.errorCarga), base.padding(12.dp))
            abierta != null -> DetalleFicha(abierta, estado, onEjecutar, onCancelar, onPaso, guardar, base)
            else -> ListaFichas(estado, onBuscar, onAbrir, onArea, base)
        }
    }
}

private fun Area.nombre(): Int = when (this) {
    Area.EXPR -> R.string.doc_area_expr
    Area.ROOTS -> R.string.doc_area_roots
    Area.DERIV -> R.string.doc_area_deriv
    Area.QUAD -> R.string.doc_area_quad
    Area.MULTI -> R.string.doc_area_multi
    Area.LINALG -> R.string.doc_area_linalg
    Area.SPARSE -> R.string.doc_area_sparse
    Area.NONLINEAR -> R.string.doc_area_nonlinear
    Area.OPT -> R.string.doc_area_opt
    Area.INTERP -> R.string.doc_area_interp
    Area.ODE -> R.string.doc_area_ode
    Area.BVP -> R.string.doc_area_bvp
    Area.UNITS -> R.string.doc_area_units
    Area.COMUN -> R.string.doc_area_comun
    Area.POLY -> R.string.doc_area_poly
    Area.STATS -> R.string.doc_area_stats
    Area.SERIES -> R.string.doc_area_series
    Area.APPROX -> R.string.doc_area_approx
    Area.SIGNAL -> R.string.doc_area_signal
    Area.PDE -> R.string.doc_area_pde
    Area.PHYSICS -> R.string.doc_area_physics
    Area.FEM -> R.string.doc_area_fem
    Area.BIO -> R.string.doc_area_bio
    Area.COMPLEX -> R.string.doc_area_complex
    Area.GRAPH -> R.string.doc_area_graph
    Area.CHAOS -> R.string.doc_area_chaos
}

/**
 * La lista de fichas (fase 20D): un encabezado por módulo (área) con el número de fichas, que se abre y se cierra con sus métodos dentro. Empiezan
 * cerrados; al buscar se ven abiertos todos los que tienen coincidencias.
 */
@Composable
private fun ListaFichas(estado: EstadoDocente, onBuscar: (String) -> Unit, onAbrir: (MetodoId) -> Unit, onArea: (Area) -> Unit, modifier: Modifier) {
    val t = textosRecursos()
    val grupos = remember(estado.fichas, estado.busqueda) { fichasFiltradas(estado.fichas, estado.busqueda) { t(it.nombreRes()) } }
    val buscando = estado.busqueda.isNotBlank()
    Column(modifier.padding(horizontal = 12.dp)) {
        es.rafael.calcnumerica.nativa.ui.componentes.TareaDeModulo(es.rafael.calcnumerica.nativa.dominio.Modulo.MODO_DOCENTE)
        CampoTexto(etiqueta = stringResource(R.string.doc_buscar), valor = estado.busqueda, etiquetaTest = "doc_buscar", ayuda = stringResource(R.string.doc_ayuda)) { onBuscar(it) }
        if (grupos.isEmpty()) Text(stringResource(R.string.doc_sin_resultados), Modifier.padding(top = 12.dp).testTag("doc_sin_resultados"))
        LazyColumn(Modifier.fillMaxSize().testTag("doc_lista")) {
            for ((area, ids) in grupos) {
                val abierta = buscando || area in estado.abiertas
                item(key = "area_$area") {
                    val estadoTexto = stringResource(if (abierta) R.string.seccion_abierta else R.string.seccion_cerrada)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable(enabled = !buscando, role = Role.Button) { onArea(area) }
                            .semantics { stateDescription = estadoTexto }
                            .padding(top = 6.dp, bottom = 6.dp, start = 4.dp)
                            .testTag("doc_area_${area.name.lowercase()}"),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(stringResource(R.string.doc_area_n, stringResource(area.nombre()), ids.size), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                        if (!buscando) Text(stringResource(if (abierta) R.string.ay_cerrar else R.string.ay_abrir), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                    }
                    HorizontalDivider()
                }
                if (abierta) {
                    items(ids, key = { it.name }) { id ->
                        // propuestas de A (A-032): cada ficha, una fila de al menos 48 dp que crece con el nombre
                        Box(
                            Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button) { onAbrir(id) }.padding(vertical = 10.dp, horizontal = 16.dp).testTag("doc_ficha_${id.name.lowercase()}"),
                            contentAlignment = Alignment.CenterStart,
                        ) { Text(stringResource(id.nombreRes()).conIndices()) }
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}

@Composable
private fun Apartado(titulo: Int, contenido: @Composable () -> Unit) {
    Text(stringResource(titulo), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 6.dp))
    contenido()
}

@Composable
private fun Vinetas(lineas: List<String>, etiqueta: String) {
    Column(Modifier.testTag(etiqueta)) { for (l in lineas) Text(stringResource(R.string.doc_vineta, l).conIndices(), style = MaterialTheme.typography.bodyMedium) }
}

@Composable
private fun DetalleFicha(
    f: Ficha,
    estado: EstadoDocente,
    onEjecutar: () -> Unit,
    onCancelar: () -> Unit,
    onPaso: (Int) -> Unit,
    guardar: AccionGuardar?,
    modifier: Modifier,
) {
    Column(modifier.verticalScroll(rememberScrollState()).padding(12.dp).testTag("doc_detalle"), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(f.idea.conIndices(), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.testTag("doc_idea"))
        Apartado(R.string.doc_formula) {
            Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = MaterialTheme.shapes.small, modifier = Modifier.fillMaxWidth()) {
                Text(f.formula.conIndices(), style = EstiloNumerico, modifier = Modifier.padding(10.dp).testTag("doc_formula"))
            }
        }
        Apartado(R.string.doc_hipotesis) { Vinetas(f.hipotesis, "doc_hipotesis") }
        Apartado(R.string.doc_convergencia) { Text(f.convergencia.conIndices(), modifier = Modifier.testTag("doc_convergencia")) }
        Apartado(R.string.doc_cuando) { Vinetas(f.cuando, "doc_cuando") }
        Apartado(R.string.doc_referencia) { Text(f.referencia.conIndices(), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("doc_referencia")) }
        val ejemplo = f.ejemplo ?: return@Column
        Apartado(R.string.doc_ejemplo) { Text(ejemplo.descripcion.conIndices(), modifier = Modifier.testTag("doc_ejemplo")) }
        when (val ej = estado.ejecucion) {
            EjecucionEjemplo.EnCurso -> {
                LinearProgressIndicator(Modifier.fillMaxWidth().testTag("doc_progreso"))
                OutlinedButton(onClick = onCancelar, modifier = Modifier.fillMaxWidth().testTag("doc_cancelar")) { Text(stringResource(R.string.doc_cancelar)) }
            }
            else -> Button(onClick = onEjecutar, modifier = Modifier.fillMaxWidth().testTag("doc_ejecutar")) { Text(stringResource(R.string.doc_ejecutar)) }
        }
        val terminado = estado.ejecucion as? EjecucionEjemplo.Terminado ?: return@Column
        ResultadoCard(
            terminado.resultado, terminado.duracionMs, sufijo = "_doc", guardar = guardar, resumirVectores = true,
            informe = DatosInforme(R.string.mod_modo_docente, notas = listOf(ejemplo.descripcion)),
        )
        terminado.pasos?.let { PasoAPasoPanel(it, estado.paso, onPaso) }
    }
}

@Composable
private fun PasoAPasoPanel(pasos: PasoAPaso, indice: Int, onPaso: (Int) -> Unit) {
    val p = pasos.paso(indice.coerceIn(0, pasos.total - 1))
    Text(stringResource(R.string.doc_paso_a_paso), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 10.dp))
    Text(stringResource(R.string.doc_paso, p.numero, pasos.total), fontWeight = FontWeight.Bold, modifier = Modifier.testTag("doc_paso_numero"))
    p.explicacion?.let { Text(it.conIndices(), modifier = Modifier.testTag("doc_paso_texto")) }
    Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = MaterialTheme.shapes.small, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(10.dp).testTag("doc_paso_valores")) {
            for ((c, v) in p.valores) Text(stringResource(R.string.doc_valor_paso, c, v).conIndices(), style = EstiloNumerico)
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
        OutlinedButton(onClick = { onPaso(0) }, enabled = p.numero > 1, modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("doc_paso_primero")) { Text(stringResource(R.string.doc_primero), maxLines = 1) }
        OutlinedButton(onClick = { onPaso(p.numero - 2) }, enabled = p.numero > 1, modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("doc_paso_anterior")) { Text(stringResource(R.string.doc_anterior), maxLines = 1) }
        OutlinedButton(onClick = { onPaso(p.numero) }, enabled = p.numero < pasos.total, modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("doc_paso_siguiente")) { Text(stringResource(R.string.doc_siguiente), maxLines = 1) }
        OutlinedButton(onClick = { onPaso(pasos.total - 1) }, enabled = p.numero < pasos.total, modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("doc_paso_ultimo")) { Text(stringResource(R.string.doc_ultimo), maxLines = 1) }
    }
    var tabla by remember(pasos) { mutableStateOf(false) }
    TextButton(onClick = { tabla = !tabla }, modifier = Modifier.heightIn(min = 48.dp).testTag("doc_ver_tabla")) { Text(stringResource(if (tabla) R.string.doc_ocultar_tabla else R.string.doc_ver_tabla)) }
    if (tabla) TablaTraza(pasos.traza, primeraEntera = false, exportar = "pasos.csv")
}
