package es.rafael.calcnumerica.nativa.ui.raices

import es.rafael.calcnumerica.core.formato.formatearEs
import es.rafael.calcnumerica.nativa.ui.componentes.resumenDe
import es.rafael.calcnumerica.nativa.ui.componentes.GraficaResultado
import es.rafael.calcnumerica.nativa.ui.componentes.ResultadoModulo
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.nativa.ui.componentes.EjemploUi
import es.rafael.calcnumerica.nativa.ui.componentes.PantallaModulo
import es.rafael.calcnumerica.nativa.ui.componentes.SeccionResultado
import es.rafael.calcnumerica.nativa.ui.componentes.CabeceraModulo
import es.rafael.calcnumerica.nativa.ui.componentes.OpcionesPlegables
import es.rafael.calcnumerica.nativa.ui.componentes.resumenOpciones
import es.rafael.calcnumerica.nativa.ui.Formularios
import es.rafael.calcnumerica.nativa.ui.RecordarFormulario
import es.rafael.calcnumerica.nativa.ui.paraInforme
import es.rafael.calcnumerica.nativa.ui.componentes.textosRecursos
import es.rafael.calcnumerica.nativa.informes.DatosInforme
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.plot.GraficosRaiz
import es.rafael.calcnumerica.core.roots.ComparacionRaices
import es.rafael.calcnumerica.core.roots.RegionesAtraccion
import es.rafael.calcnumerica.core.roots.SensibilidadRaiz
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.ui.componentes.AccionGuardar
import es.rafael.calcnumerica.nativa.ui.componentes.CampoTexto
import es.rafael.calcnumerica.nativa.ui.componentes.ResultadoCard
import es.rafael.calcnumerica.nativa.ui.componentes.TablaComparacion
import es.rafael.calcnumerica.nativa.ui.componentes.TablaTraza
import es.rafael.calcnumerica.nativa.ui.componentes.cifras
import es.rafael.calcnumerica.nativa.ui.graficos.LinePlot
import es.rafael.calcnumerica.nativa.ui.nombreRes
import es.rafael.calcnumerica.nativa.ui.viewModelConSesion
import es.rafael.calcnumerica.nativa.ui.theme.EstiloNumerico
import java.util.Locale

/** Laboratorio de raíces (SPEC §4 y §15): comparar métodos, regiones de atracción y sensibilidad a un parámetro. */
@Composable
fun LaboratorioScreen(onVolver: () -> Unit, viewModel: LaboratorioViewModel = viewModelConSesion { LaboratorioViewModel(it) }) {
    val estado by viewModel.estado.collectAsState()
    RecordarFormulario(estado.entrada, Formularios.LABORATORIO, viewModel, viewModel::cambiar) // vuelve tras un cierre de la app en segundo plano
    LaboratorioContenido(
        estado = estado,
        onEntrada = viewModel::cambiar,
        onCalcular = viewModel::calcular,
        onCancelar = viewModel::cancelar,
        onEjemplo = viewModel::ejemploActual,
        guardar = AccionGuardar(viewModel::nombreSugerido, viewModel::guardarComoVariable),
        onVolver = onVolver,
        onEjemploDe = { viewModel.ejemplo(it) },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LaboratorioContenido(
    estado: EstadoLab,
    onEntrada: (EntradaLab) -> Unit,
    onCalcular: () -> Unit,
    onCancelar: () -> Unit,
    onEjemplo: () -> Unit,
    guardar: AccionGuardar?,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier,
    /** Fase 29D: los ejemplos con nombre. */
    onEjemploDe: (EjemploLaboratorioNombrado) -> Unit = {},
) {
    val e = estado.entrada
    val error = estado.salida as? SalidaLab.ErrorEntrada
    @Composable
    fun campo(etiqueta: Int, valor: String, tag: String, culpable: CampoLab, mod: Modifier = Modifier, habilitado: Boolean = true, motivoNo: Int? = null, ayuda: Int? = null, alCambiar: (String) -> Unit) {
        CampoTexto(
            etiqueta = stringResource(etiqueta), valor = valor, etiquetaTest = tag, modifier = mod, habilitado = habilitado, motivoNo = motivoNo?.let { stringResource(it) },
            mensajeError = error?.takeIf { it.campo == culpable }?.let { textoDelErrorLab(it) }, etiquetaError = "lab_error_entrada", ayuda = ayuda?.let { stringResource(it) }, alCambiar = alCambiar,
        )
    }
    PantallaModulo(
        titulo = stringResource(R.string.lab_titulo), etiquetaPantalla = "pantalla_laboratorio", prefijo = "lab", textoCalcular = stringResource(R.string.lab_calcular),
        onVolver = onVolver, onCalcular = onCalcular, calculando = estado.enCurso, onCancelar = onCancelar,
        resumen = resumenDe(e.funcion, "[${e.a}, ${e.b}]", stringResource(e.metodo.nombreRes())), claveResultado = (estado.salida as? SalidaLab.Terminada)?.takeIf { it.resultado is Resultado.Exito },
        modifier = modifier, abrirFormulario = error != null,
        ejemplos = listOf(EjemploUi(stringResource(R.string.pm_ej_actual), "lab_ejemplo", stringResource(R.string.pm_ej_actual_qm)) { onEjemplo() }) + EjemploLaboratorioNombrado.entries.map { ej -> EjemploUi(stringResource(ej.nombre), "lab_ej_${ej.name.lowercase()}", stringResource(ej.queMuestra)) { onEjemploDe(ej) } },
        formulario = {
            SelectorModo(e.modo) { onEntrada(e.copy(modo = it)) }
            Text(
                stringResource(when (e.modo) { ModoLab.COMPARAR -> R.string.lab_ayuda_comparar; ModoLab.REGIONES -> R.string.lab_ayuda_regiones; ModoLab.SENSIBILIDAD -> R.string.lab_ayuda_sensibilidad }),
                style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("lab_ayuda"),
            )
            campo(if (e.modo == ModoLab.SENSIBILIDAD) R.string.lab_funcion_parametro else R.string.rz_funcion, e.funcion, "lab_funcion", CampoLab.FUNCION, ayuda = R.string.rz_funcion_ayuda) { onEntrada(e.copy(funcion = it)) }
            when (e.modo) {
                ModoLab.COMPARAR -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        campo(R.string.rz_a, e.a, "lab_a", CampoLab.A, Modifier.weight(1f)) { onEntrada(e.copy(a = it)) }
                        campo(R.string.rz_b, e.b, "lab_b", CampoLab.B, Modifier.weight(1f)) { onEntrada(e.copy(b = it)) }
                    }
                    campo(R.string.lab_x0_opcional, e.x0, "lab_x0", CampoLab.X0) { onEntrada(e.copy(x0 = it)) }
                }
                ModoLab.REGIONES -> {
                    SelectorMetodoRegiones(e.metodo) { onEntrada(e.copy(metodo = it)) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        campo(R.string.lab_x0_desde, e.a, "lab_a", CampoLab.A, Modifier.weight(1f)) { onEntrada(e.copy(a = it)) }
                        campo(R.string.lab_x0_hasta, e.b, "lab_b", CampoLab.B, Modifier.weight(1f)) { onEntrada(e.copy(b = it)) }
                    }
                    campo(R.string.rz_derivada, e.derivada, "lab_derivada", CampoLab.DERIVADA, habilitado = e.metodo == MetodoId.NEWTON, motivoNo = R.string.lab_no_derivada) { onEntrada(e.copy(derivada = it)) }
                    campo(R.string.lab_puntos, e.puntos, "lab_puntos", CampoLab.PUNTOS) { onEntrada(e.copy(puntos = it)) }
                }
                ModoLab.SENSIBILIDAD -> {
                    campo(R.string.lab_parametro, e.parametro, "lab_parametro", CampoLab.PARAMETRO) { onEntrada(e.copy(parametro = it)) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        campo(R.string.lab_desde, e.desde, "lab_desde", CampoLab.DESDE, Modifier.weight(1f)) { onEntrada(e.copy(desde = it)) }
                        campo(R.string.lab_hasta, e.hasta, "lab_hasta", CampoLab.HASTA, Modifier.weight(1f)) { onEntrada(e.copy(hasta = it)) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        campo(R.string.lab_pasos, e.pasos, "lab_pasos", CampoLab.PASOS, Modifier.weight(1f)) { onEntrada(e.copy(pasos = it)) }
                        campo(R.string.rz_x0, e.x0, "lab_x0", CampoLab.X0, Modifier.weight(1f)) { onEntrada(e.copy(x0 = it)) }
                    }
                }
            }
            val resumen = resumenOpciones(stringResource(R.string.rz_tol_abs) to e.tolAbs, stringResource(R.string.rz_tol_rel) to e.tolRel, stringResource(R.string.rz_max_iter) to e.maxIter)
            OpcionesPlegables(resumen, abrir = error?.campo in setOf(CampoLab.TOL_ABS, CampoLab.TOL_REL, CampoLab.MAX_ITER)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    campo(R.string.rz_tol_abs, e.tolAbs, "lab_tol_abs", CampoLab.TOL_ABS, Modifier.weight(1f)) { onEntrada(e.copy(tolAbs = it)) }
                    campo(R.string.rz_tol_rel, e.tolRel, "lab_tol_rel", CampoLab.TOL_REL, Modifier.weight(1f)) { onEntrada(e.copy(tolRel = it)) }
                }
                campo(R.string.rz_max_iter, e.maxIter, "lab_max_iter", CampoLab.MAX_ITER) { onEntrada(e.copy(maxIter = it)) }
            }
        },
        resultado = {
            (estado.salida as? SalidaLab.Terminada)?.let { Resultados(it, guardar) }

        },
    )
}

@Composable
private fun textoDelErrorLab(e: SalidaLab.ErrorEntrada): String {
    val motivo = when (val m = e.motivo) {
        Motivo.Falta -> stringResource(R.string.rz_falta)
        Motivo.NoEsNumero -> stringResource(R.string.rz_no_numero)
        Motivo.NoEsEntero -> stringResource(R.string.rz_no_entero)
        is Motivo.Texto -> m.mensaje
    }
    return stringResource(R.string.rz_error_campo, stringResource(e.campo.nombre), motivo)
}

@Composable
private fun Resultados(s: SalidaLab.Terminada, guardar: AccionGuardar?) {
    val informe = DatosInforme(R.string.mod_laboratorios, s.entrada?.paraInforme(textosRecursos()).orEmpty(), s.graficos.map { it.titulo to it.escena })
    val valor = (s.resultado as? es.rafael.calcnumerica.core.common.Resultado.Exito<*>)?.valor
    ResultadoModulo(s.resultado, s.duracionMs, sufijo = "_lab", guardar = guardar, informe = informe, graficas = s.graficos.map { g -> GraficaResultado(stringResource(g.titulo), g.etiqueta) { alto -> LinePlot(g.escena, stringResource(R.string.rz_grafica_descripcion, stringResource(g.titulo)), Modifier.testTag(g.etiqueta), alto = alto) } }, hayDetalles = true) {
        when (valor) {
            is ComparacionRaices -> {
                SeccionResultado(stringResource(R.string.cmp_titulo)) {
                    TablaComparacion(valor.comparacion, ordenes = valor.ordenes)
                }
            }
            is RegionesAtraccion -> TablaRegiones(valor)
            is SensibilidadRaiz -> s.resultado.traza?.let { traza ->
                SeccionResultado(stringResource(R.string.lab_tabla_sensibilidad)) {
                    TablaTraza(traza, primeraEntera = false)
                }
            }
            else -> Unit
        }
    }
}

/** Qué fracción de los puntos iniciales acaba en cada raíz (y cuántos no convergen); el cuadrado tiene el color de la gráfica. */
@Composable
private fun TablaRegiones(r: RegionesAtraccion) {
    val es = Locale.forLanguageTag("es")
    SeccionResultado(stringResource(R.string.lab_tabla_regiones)) {
        Column(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).testTag("lab_tabla_regiones")) {
            for (k in r.raices.indices) {
                val color = Color(GraficosRaiz.COLORES_RAICES[k % GraficosRaiz.COLORES_RAICES.size])
                Text(
                    "■ " + stringResource(R.string.lab_region_fila, r.raices[k].cifras(), "%.1f".formatearEs(100.0 * r.fraccion(k)), r.indiceRaiz.count { it == k }),
                    style = EstiloNumerico, color = color, modifier = Modifier.padding(vertical = 2.dp).testTag("lab_region_$k"),
                )
            }
            Text(
                "■ " + stringResource(R.string.lab_region_sin, "%.1f".formatearEs(100.0 * r.fraccionSinConvergencia), r.indiceRaiz.count { it < 0 }),
                style = EstiloNumerico, color = Color(GraficosRaiz.COLOR_SIN_CONVERGENCIA), modifier = Modifier.padding(vertical = 2.dp).testTag("lab_region_sin"),
            )
        }
    }
}

@Composable
private fun SelectorModo(modo: ModoLab, onElegir: (ModoLab) -> Unit) {
    var abierto by remember { mutableStateOf(false) }
    Column {
        Text(stringResource(R.string.lab_modo), style = MaterialTheme.typography.labelMedium)
        OutlinedButton(onClick = { abierto = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("lab_modo")) { Text(stringResource(modo.nombre) + "  ▾", maxLines = 1) }
        DropdownMenu(expanded = abierto, onDismissRequest = { abierto = false }) {
            for (m in ModoLab.entries) {
                DropdownMenuItem(text = { Text(stringResource(m.nombre)) }, onClick = { abierto = false; onElegir(m) }, modifier = Modifier.testTag("lab_modo_${m.name.lowercase()}"))
            }
        }
    }
}

@Composable
private fun SelectorMetodoRegiones(metodo: MetodoId, onElegir: (MetodoId) -> Unit) {
    var abierto by remember { mutableStateOf(false) }
    Column {
        Text(stringResource(R.string.rz_metodo), style = MaterialTheme.typography.labelMedium)
        OutlinedButton(onClick = { abierto = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("lab_metodo")) { Text(stringResource(metodo.nombreRes()) + "  ▾", maxLines = 1) }
        DropdownMenu(expanded = abierto, onDismissRequest = { abierto = false }) {
            for (m in METODOS_REGIONES) {
                DropdownMenuItem(text = { Text(stringResource(m.nombreRes())) }, onClick = { abierto = false; onElegir(m) }, modifier = Modifier.testTag("lab_metodo_${m.name.lowercase()}"))
            }
        }
    }
}
