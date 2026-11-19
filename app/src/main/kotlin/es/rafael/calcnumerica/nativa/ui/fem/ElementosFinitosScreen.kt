package es.rafael.calcnumerica.nativa.ui.fem

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Traza
import es.rafael.calcnumerica.core.fem.EstudioFem2D
import es.rafael.calcnumerica.core.fem.ModosFem
import es.rafael.calcnumerica.core.fem.SolucionFem1D
import es.rafael.calcnumerica.core.mesh.Malla
import es.rafael.calcnumerica.core.plot.GraficosMalla
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.informes.DatosInforme
import es.rafael.calcnumerica.nativa.ui.Formularios
import es.rafael.calcnumerica.nativa.ui.RecordarFormulario
import es.rafael.calcnumerica.nativa.ui.componentes.AccionGuardar
import es.rafael.calcnumerica.nativa.ui.componentes.CabeceraModulo
import es.rafael.calcnumerica.nativa.ui.componentes.CampoTexto
import es.rafael.calcnumerica.nativa.ui.componentes.EnlaceFicha
import es.rafael.calcnumerica.nativa.ui.componentes.OpcionesPlegables
import es.rafael.calcnumerica.nativa.ui.componentes.ParteFormulario
import es.rafael.calcnumerica.nativa.ui.componentes.ResultadoCard
import es.rafael.calcnumerica.nativa.ui.componentes.SeccionEjemplos
import es.rafael.calcnumerica.nativa.ui.componentes.SeccionResultado
import es.rafael.calcnumerica.nativa.ui.componentes.TablaTraza
import es.rafael.calcnumerica.nativa.ui.componentes.TituloParte
import es.rafael.calcnumerica.nativa.ui.componentes.resumenOpciones
import es.rafael.calcnumerica.nativa.ui.componentes.textosRecursos
import es.rafael.calcnumerica.nativa.ui.graficos.LinePlot
import es.rafael.calcnumerica.nativa.ui.nombreRes
import es.rafael.calcnumerica.nativa.ui.paraInforme
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
import es.rafael.calcnumerica.nativa.ui.viewModelConSesion

/** Módulo «Elementos finitos» (fase 23H, nivel Avanzado). */
@Composable
fun ElementosFinitosScreen(onVolver: () -> Unit, viewModel: ElementosFinitosViewModel = viewModelConSesion { ElementosFinitosViewModel(it) }) {
    val estado by viewModel.estado.collectAsState()
    RecordarFormulario(estado.entrada, Formularios.ELEMENTOS_FINITOS, viewModel, viewModel::cambiar)
    ElementosFinitosContenido(estado, viewModel::cambiar, viewModel::calcular, viewModel::cancelar, viewModel::ejemplo, AccionGuardar(viewModel::nombreSugerido, viewModel::guardarComoVariable), onVolver)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ElementosFinitosContenido(
    estado: EstadoEF,
    onEntrada: (EntradaEF) -> Unit,
    onCalcular: () -> Unit,
    onCancelar: () -> Unit,
    onEjemplo: (EjemploEF) -> Unit,
    guardar: AccionGuardar?,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val e = estado.entrada
    val error = estado.salida as? SalidaEF.ErrorEntrada
    val dos = e.dimension == 2
    val op = if (dos) e.operacion.takeIf { it in OPERACIONES_EF_2D } ?: MetodoId.FEM_POISSON_2D else MetodoId.FEM_POISSON_1D
    @Composable
    fun campo(etiqueta: Int, valor: String, tag: String, culpable: CampoEF, mod: Modifier = Modifier, ayuda: Int? = null, lineas: Int = 1, alCambiar: (String) -> Unit) {
        CampoTexto(
            etiqueta = stringResource(etiqueta), valor = valor, etiquetaTest = tag, modifier = mod,
            mensajeError = error?.takeIf { it.campo == culpable }?.let { textoDelError(it) }, etiquetaError = "ef_error_entrada",
            ayuda = ayuda?.let { stringResource(it) }, lineas = lineas, alCambiar = alCambiar,
        )
    }
    Scaffold(
        modifier = modifier.testTag("pantalla_elementos_finitos"),
        topBar = { CabeceraModulo(stringResource(R.string.mod_elementos_finitos), onVolver = onVolver, onCalcular = onCalcular, calculando = estado.enCurso) },
    ) { relleno ->
        Column(Modifier.fillMaxSize().padding(relleno).verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.ef_ayuda), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("ef_ayuda"))
            TituloParte(ParteFormulario.PROBLEMA)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (d in listOf(1, 2)) FilterChip(selected = e.dimension == d, onClick = { onEntrada(conDimension(e, d)) }, label = { Text(stringResource(if (d == 1) R.string.ef_1d else R.string.ef_2d), fontSize = 12.sp) }, modifier = Modifier.testTag("ef_dim_$d"))
            }
            Text(stringResource(if (dos) R.string.ef_forma_2d else R.string.ef_forma_1d), style = MaterialTheme.typography.bodyMedium)
            if (dos) {
                campo(R.string.ef_poligono, e.poligono, "ef_poligono", CampoEF.POLIGONO, ayuda = R.string.ef_poligono_ayuda, lineas = 4) { onEntrada(e.copy(poligono = it)) }
                campo(R.string.ef_agujeros, e.agujeros, "ef_agujeros", CampoEF.AGUJEROS, ayuda = R.string.ef_agujeros_ayuda, lineas = 3) { onEntrada(e.copy(agujeros = it)) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    campo(R.string.ef_area, e.areaMaxima, "ef_area", CampoEF.AREA, Modifier.weight(1f)) { onEntrada(e.copy(areaMaxima = it)) }
                    campo(R.string.ef_angulo, e.anguloMinimo, "ef_angulo", CampoEF.ANGULO, Modifier.weight(1f)) { onEntrada(e.copy(anguloMinimo = it)) }
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    campo(R.string.ct_a, e.a, "ef_a", CampoEF.A, Modifier.weight(1f)) { onEntrada(e.copy(a = it)) }
                    campo(R.string.ct_b, e.b, "ef_b", CampoEF.B, Modifier.weight(1f)) { onEntrada(e.copy(b = it)) }
                    campo(R.string.ef_elementos, e.elementos, "ef_elementos", CampoEF.ELEMENTOS, Modifier.weight(1f)) { onEntrada(e.copy(elementos = it)) }
                }
            }
            if (op != MetodoId.MALLA_DELAUNAY) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    campo(R.string.ef_k, e.k, "ef_k", CampoEF.K, Modifier.weight(1f)) { onEntrada(e.copy(k = it)) }
                    if (op != MetodoId.FEM_MODAL) campo(R.string.ef_c, e.c, "ef_c", CampoEF.C, Modifier.weight(1f)) { onEntrada(e.copy(c = it)) }
                }
                if (op != MetodoId.FEM_MODAL) campo(R.string.ef_f, e.f, "ef_f", CampoEF.F) { onEntrada(e.copy(f = it)) }
                if (dos) {
                    campo(R.string.ef_dirichlet, e.dirichlet, "ef_dirichlet", CampoEF.DIRICHLET, ayuda = R.string.ef_dirichlet_ayuda) { onEntrada(e.copy(dirichlet = it)) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        campo(R.string.ef_neumann, e.ladosNeumann, "ef_neumann", CampoEF.NEUMANN, Modifier.weight(1f)) { onEntrada(e.copy(ladosNeumann = it)) }
                        campo(R.string.ef_flujo, e.flujo, "ef_flujo", CampoEF.FLUJO, Modifier.weight(1f)) { onEntrada(e.copy(flujo = it)) }
                    }
                    Text(stringResource(R.string.ef_neumann_ayuda), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    for ((izq, neumann, valor) in listOf(Triple(true, e.izqNeumann, e.izqValor), Triple(false, e.derNeumann, e.derValor))) {
                        Text(stringResource(if (izq) R.string.ct_en_a else R.string.ct_en_b), style = MaterialTheme.typography.labelLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(selected = !neumann, onClick = { onEntrada(if (izq) e.copy(izqNeumann = false) else e.copy(derNeumann = false)) }, label = { Text(stringResource(R.string.ct_dirichlet), fontSize = 12.sp) }, modifier = Modifier.testTag("ef_${if (izq) "izq" else "der"}_dirichlet"))
                            FilterChip(selected = neumann, onClick = { onEntrada(if (izq) e.copy(izqNeumann = true) else e.copy(derNeumann = true)) }, label = { Text(stringResource(R.string.ct_neumann), fontSize = 12.sp) }, modifier = Modifier.testTag("ef_${if (izq) "izq" else "der"}_neumann"))
                        }
                        campo(if (neumann) R.string.ct_valor_dy else R.string.ct_valor_y, valor, "ef_${if (izq) "izq" else "der"}_valor", if (izq) CampoEF.IZQUIERDA else CampoEF.DERECHA) {
                            onEntrada(if (izq) e.copy(izqValor = it) else e.copy(derValor = it))
                        }
                    }
                }
            }
            TituloParte(ParteFormulario.METODO)
            if (dos) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("ef_operaciones")) {
                for (m in OPERACIONES_EF_2D) FilterChip(selected = op == m, onClick = { onEntrada(e.copy(operacion = m)) }, label = { Text(stringResource(m.nombreRes()), fontSize = 12.sp, maxLines = 1) }, modifier = Modifier.testTag("ef_op_${m.name.lowercase()}"))
            }
            Text(stringResource(when (op) { MetodoId.FEM_MODAL -> R.string.ef_ayuda_modal; MetodoId.MALLA_DELAUNAY -> R.string.ef_ayuda_malla; MetodoId.FEM_POISSON_1D -> R.string.ef_ayuda_1d; else -> R.string.ef_ayuda_2d }), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("ef_ayuda_metodo"))
            EnlaceFicha(op)
            when (op) {
                MetodoId.FEM_MODAL -> campo(R.string.ef_modos, e.modos, "ef_modos", CampoEF.MODOS) { onEntrada(e.copy(modos = it)) }
                MetodoId.MALLA_DELAUNAY -> Unit
                else -> {
                    campo(R.string.ef_exacta, e.exacta, "ef_exacta", CampoEF.EXACTA, ayuda = R.string.ef_exacta_ayuda) { onEntrada(e.copy(exacta = it)) }
                    if (dos) OpcionesPlegables(resumenOpciones(stringResource(R.string.ef_refinamientos) to e.refinamientos), abrir = error?.campo == CampoEF.REFINAMIENTOS) {
                        campo(R.string.ef_refinamientos, e.refinamientos, "ef_refinamientos", CampoEF.REFINAMIENTOS, ayuda = R.string.ef_refinamientos_ayuda) { onEntrada(e.copy(refinamientos = it)) }
                    }
                }
            }
            Button(onClick = onCalcular, enabled = !estado.enCurso, modifier = Modifier.fillMaxWidth().testTag("ef_calcular")) { Text(stringResource(R.string.ef_calcular), maxLines = 1) }
            if (estado.enCurso) {
                LinearProgressIndicator(Modifier.fillMaxWidth().testTag("ef_progreso"))
                OutlinedButton(onClick = onCancelar, modifier = Modifier.fillMaxWidth().testTag("ef_cancelar")) { Text(stringResource(R.string.rz_cancelar)) }
            }
            SeccionEjemplos(EjemploEF.entries.size) {
                for (ej in EjemploEF.entries) AssistChip(onClick = { onEjemplo(ej) }, label = { Text(stringResource(ej.nombre), fontSize = 12.sp) }, modifier = Modifier.testTag("ef_ej_${ej.name.lowercase()}"))
            }
            (estado.salida as? SalidaEF.Terminada)?.let { Resultados(it, guardar) }
        }
    }
}

/** Cambia de 1D a 2D (o al revés): lo escrito en x e y no vale en 1D, así que f, k, c y la exacta que usan y vuelven a sus valores sencillos. */
internal fun conDimension(e: EntradaEF, d: Int): EntradaEF {
    if (d == e.dimension) return e
    val usaY = Regex("\\by\\b")
    fun limpia(t: String, porOmision: String) = if (d == 1 && usaY.containsMatchIn(t)) porOmision else t
    return e.copy(
        dimension = d, operacion = if (d == 1) MetodoId.FEM_POISSON_1D else MetodoId.FEM_POISSON_2D,
        f = limpia(e.f, "1"), k = limpia(e.k, "1"), c = limpia(e.c, "0"), exacta = limpia(e.exacta, ""),
    )
}

@Composable
private fun textoDelError(e: SalidaEF.ErrorEntrada): String {
    val motivo = when (val m = e.motivo) {
        Motivo.Falta -> stringResource(R.string.rz_falta)
        Motivo.NoEsNumero -> stringResource(R.string.rz_no_numero)
        Motivo.NoEsEntero -> stringResource(R.string.rz_no_entero)
        is Motivo.Texto -> m.mensaje
    }
    return stringResource(R.string.rz_error_campo, stringResource(e.campo.nombre), motivo)
}

private fun fmt(x: Double, p: Int = 5) = "%.${p}g".format(java.util.Locale.ROOT, x).replace('.', ',')

@Composable
private fun DatosMalla(m: Malla) {
    val h = m.histogramaCalidad()
    Text(stringResource(R.string.ef_datos_malla, m.numNodos, m.numTriangulos, fmt(m.tamano(), 3), fmt(m.anguloMinimo(), 3)), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("ef_datos_malla"))
    Text(stringResource(R.string.ef_histograma, h[0], h[1], h[2], h[3], h[4], h[5]), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("ef_histograma"))
    m.avisoCalidad?.let { Text(it.replaceFirstChar { c -> c.uppercase() }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Resultados(s: SalidaEF.Terminada, guardar: AccionGuardar?) {
    val p = s.presentacion
    val graficas = listOfNotNull(p?.campo?.let { R.string.ef_grafica_campo to it }, p?.escenaMalla?.let { R.string.ef_grafica_malla to it }, p?.error?.let { R.string.ef_grafica_error to it }, p?.curva?.let { R.string.ef_grafica_1d to it })
    val informe = DatosInforme(R.string.mod_elementos_finitos, s.entrada?.paraInforme(textosRecursos()).orEmpty(), graficas)
    when (val v = (s.resultado as? Resultado.Exito)?.valor) {
        is EstudioFem2D -> {
            SeccionResultado(stringResource(R.string.ef_solucion)) {
                Text(stringResource(R.string.ef_resumen, fmt(v.solucion.u.minOrNull() ?: 0.0), fmt(v.solucion.u.maxOrNull() ?: 0.0), fmt(v.solucion.estimadorGlobal, 3), v.solucion.iteraciones), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("ef_resumen"))
                p?.campo?.let { LinePlot(it, stringResource(R.string.rz_grafica_descripcion, stringResource(R.string.ef_grafica_campo)), Modifier.testTag("ef_grafica")) }
                Text(stringResource(R.string.ef_escala_color), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (v.filas.size > 1 || v.filas.any { it.errores != null }) {
                SeccionResultado(stringResource(R.string.ef_convergencia)) {
                    val conError = v.filas.any { it.errores != null }
                    val cols = listOf("h", stringResource(R.string.ef_col_nodos), "η", stringResource(R.string.ef_col_orden_eta)) + (if (conError) listOf("L²", stringResource(R.string.ef_col_orden_l2), "H¹", stringResource(R.string.ef_col_orden_h1)) else emptyList())
                    val filas = v.filas.indices.map { i ->
                        val f = v.filas[i]
                        val base = doubleArrayOf(f.h, f.nodos.toDouble(), f.eta, v.orden(i) { it.eta } ?: 0.0)
                        if (conError) base + doubleArrayOf(f.errores?.l2 ?: 0.0, v.orden(i) { it.errores?.l2 } ?: 0.0, f.errores?.h1 ?: 0.0, v.orden(i) { it.errores?.h1 } ?: 0.0) else base
                    }
                    TablaTraza(Traza(cols, filas), Modifier.testTag("ef_tabla_convergencia"), primeraEntera = false, exportar = "convergencia.csv")
                    Text(stringResource(R.string.ef_convergencia_ayuda), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            p?.error?.let { SeccionResultado(stringResource(R.string.ef_grafica_error), abiertaAlEmpezar = false) { LinePlot(it, stringResource(R.string.rz_grafica_descripcion, stringResource(R.string.ef_grafica_error)), Modifier.testTag("ef_grafica_error")) } }
            p?.malla?.let { m -> SeccionResultado(stringResource(R.string.ef_grafica_malla), abiertaAlEmpezar = false) { DatosMalla(m); p.escenaMalla?.let { LinePlot(it, stringResource(R.string.rz_grafica_descripcion, stringResource(R.string.ef_grafica_malla)), Modifier.testTag("ef_grafica_malla")) } } }
        }
        is ModosFem -> {
            var modo by remember(v) { mutableIntStateOf(0) }
            val escena = remember(v, modo) { GraficosMalla.campo(v.malla, v.modos[modo]) }
            SeccionResultado(stringResource(R.string.ef_modos_titulo)) {
                TablaTraza(Traza(listOf("n", "λ", "√λ"), v.valores.indices.map { doubleArrayOf(it + 1.0, v.valores[it], kotlin.math.sqrt(kotlin.math.max(v.valores[it], 0.0))) }), Modifier.testTag("ef_tabla_modos"), exportar = "modos.csv")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("ef_selector_modo")) {
                    for (j in v.valores.indices) FilterChip(selected = modo == j, onClick = { modo = j }, label = { Text(stringResource(R.string.os_leyenda_modo, j + 1), fontSize = 12.sp) }, modifier = Modifier.testTag("ef_modo_${j + 1}"))
                }
                LinePlot(escena, stringResource(R.string.rz_grafica_descripcion, stringResource(R.string.ef_modos_titulo)), Modifier.testTag("ef_grafica"))
            }
            p?.malla?.let { m -> SeccionResultado(stringResource(R.string.ef_grafica_malla), abiertaAlEmpezar = false) { DatosMalla(m) } }
        }
        is Malla -> {
            SeccionResultado(stringResource(R.string.ef_grafica_malla)) {
                DatosMalla(v)
                p?.escenaMalla?.let { LinePlot(it, stringResource(R.string.rz_grafica_descripcion, stringResource(R.string.ef_grafica_malla)), Modifier.testTag("ef_grafica")) }
            }
            p?.calidad?.let {
                SeccionResultado(stringResource(R.string.ef_grafica_calidad)) {
                    Text(stringResource(R.string.ef_calidad_ayuda), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    LinePlot(it, stringResource(R.string.rz_grafica_descripcion, stringResource(R.string.ef_grafica_calidad)), Modifier.testTag("ef_grafica_calidad"))
                }
            }
        }
        is SolucionFem1D -> {
            SeccionResultado(stringResource(R.string.ef_solucion)) {
                p?.errorL2?.let { Text(stringResource(R.string.ef_error_l2, fmt(it, 3)), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("ef_error_l2")) }
                p?.curva?.let { LinePlot(it, stringResource(R.string.rz_grafica_descripcion, stringResource(R.string.ef_grafica_1d)), Modifier.testTag("ef_grafica")) }
            }
        }
        else -> Unit
    }
    ResultadoCard(s.resultado, s.duracionMs, sufijo = "_ef", guardar = guardar, informe = informe)
}
