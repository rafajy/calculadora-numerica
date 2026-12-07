package es.rafael.calcnumerica.nativa.ui.optimizacion

import es.rafael.calcnumerica.core.formato.formatearRaiz
import es.rafael.calcnumerica.nativa.ui.componentes.resumenDe
import es.rafael.calcnumerica.nativa.ui.componentes.GraficaResultado
import es.rafael.calcnumerica.nativa.ui.componentes.ResultadoModulo
import es.rafael.calcnumerica.nativa.ui.componentes.EjemploUi
import es.rafael.calcnumerica.nativa.ui.componentes.PantallaModulo
import es.rafael.calcnumerica.nativa.ui.componentes.AyudaMetodo
import es.rafael.calcnumerica.nativa.ui.componentes.ProblemaAsistente
import es.rafael.calcnumerica.nativa.ui.conSeparador
import es.rafael.calcnumerica.nativa.ui.componentes.SeccionResultado
import es.rafael.calcnumerica.nativa.ui.componentes.CabeceraModulo
import es.rafael.calcnumerica.nativa.ui.componentes.OpcionesPlegables
import es.rafael.calcnumerica.nativa.ui.componentes.ParteFormulario
import es.rafael.calcnumerica.nativa.ui.componentes.TituloParte
import es.rafael.calcnumerica.nativa.ui.componentes.resumenOpciones
import es.rafael.calcnumerica.nativa.ui.Formularios
import es.rafael.calcnumerica.nativa.ui.RecordarFormulario
import es.rafael.calcnumerica.nativa.dominio.Niveles
import es.rafael.calcnumerica.nativa.ui.LocalNivel
import es.rafael.calcnumerica.nativa.ui.delNivel
import es.rafael.calcnumerica.nativa.ui.paraInforme
import es.rafael.calcnumerica.nativa.ui.componentes.textosRecursos
import es.rafael.calcnumerica.nativa.informes.DatosInforme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.opt.ComparacionOptimizacion
import es.rafael.calcnumerica.core.opt.ComparacionRestringida
import es.rafael.calcnumerica.core.opt.ResultadoClasificacion
import es.rafael.calcnumerica.core.opt.ResultadoMultinicio
import es.rafael.calcnumerica.core.opt.ResultadoEntero
import es.rafael.calcnumerica.core.opt.ResultadoLineal
import es.rafael.calcnumerica.nativa.ui.conCifras
import es.rafael.calcnumerica.nativa.ui.graficos.LinePlot
import es.rafael.calcnumerica.core.opt.ResultadoRestringido
import es.rafael.calcnumerica.core.opt.ResultadoOptimizacion
import es.rafael.calcnumerica.core.opt.TipoPunto
import es.rafael.calcnumerica.core.plot.GraficosRaiz
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.ui.componentes.SeccionEjemplos
import es.rafael.calcnumerica.nativa.ui.componentes.AccionGuardar
import es.rafael.calcnumerica.nativa.ui.componentes.CampoTexto
import es.rafael.calcnumerica.nativa.ui.componentes.ResultadoCard
import es.rafael.calcnumerica.nativa.ui.nombreRes
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
import es.rafael.calcnumerica.nativa.ui.theme.EstiloNumerico
import es.rafael.calcnumerica.nativa.ui.viewModelConSesion
import java.util.Locale

/** «Optimización» (SPEC §11, sin restricciones): de una variable en un intervalo y de varias desde un punto inicial; siempre «mínimo local candidato». */
@Composable
fun OptimizacionScreen(onVolver: () -> Unit, viewModel: OptimizacionViewModel = viewModelConSesion { OptimizacionViewModel(it) }) {
    val estado by viewModel.estado.collectAsState()
    RecordarFormulario(estado.entrada, Formularios.OPTIMIZACION, viewModel, viewModel::cambiar) // vuelve tras un cierre de la app en segundo plano
    androidx.compose.runtime.LaunchedEffect(Unit) { viewModel.recibirMetodo() } // fase 29B: el método elegido en la búsqueda
    OptimizacionContenido(
        estado = estado, onEntrada = viewModel::cambiar, onEjemplo = viewModel::cargarEjemplo, onCalcular = viewModel::calcular, onCancelar = viewModel::cancelar,
        onVolver = onVolver, guardar = AccionGuardar(viewModel::nombreSugerido, viewModel::guardarComoVariable),
        asistente = viewModel::problemaAsistente,
        vistaPrevia = viewModel::preparaVista,
    )
}

private fun cientifico(x: Double?): String = if (x == null) "—" else "%.2e".formatearRaiz(x).conSeparador()

@Composable
private fun textoMotivo(m: Motivo): String = when (m) {
    Motivo.Falta -> stringResource(R.string.rz_falta)
    Motivo.NoEsNumero -> stringResource(R.string.rz_no_numero)
    Motivo.NoEsEntero -> stringResource(R.string.rz_no_entero)
    is Motivo.Texto -> m.mensaje
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun OptimizacionContenido(
    estado: EstadoOptimizacion,
    onEntrada: (EntradaOptimizacion) -> Unit,
    onEjemplo: (EjemploOptimizacion) -> Unit,
    onCalcular: () -> Unit,
    onCancelar: () -> Unit,
    onVolver: () -> Unit,
    guardar: AccionGuardar?,
    modifier: Modifier = Modifier,
    /** Fase 21L: el problema escrito, para el asistente «¿qué método uso?» (`null`: sin asistente). */
    asistente: (() -> ProblemaAsistente)? = null,
    /** Fase 30D: prepara la minigráfica de f(x) de unos datos (`null`: sin minigráfica). */
    vistaPrevia: ((EntradaOptimizacion) -> (() -> es.rafael.calcnumerica.core.plot.PlotScene)?)? = null,
) {
    val e = estado.entrada
    val error = (estado.salida as? SalidaOptimizacion.ErrorEntrada)?.error
    val una = esUnaVariable(e.operacion)
    val ejemplos = EjemploOptimizacion.entries.filter { ej -> Niveles.ve(LocalNivel.current, ej.entrada.operacion) }
    PantallaModulo(
        titulo = stringResource(R.string.ot_titulo), etiquetaPantalla = "pantalla_optimizacion", prefijo = "ot", textoCalcular = stringResource(R.string.ot_calcular),
        onVolver = onVolver, onCalcular = onCalcular, calculando = estado.enCurso, onCancelar = onCancelar,
        resumen = resumenDe(e.funcion, e.restricciones.replace("\n", "; "), e.punto.takeIf { it.isNotBlank() }?.let { "x₀ = $it" }, stringResource(e.operacion.nombreRes())), claveResultado = (estado.salida as? SalidaOptimizacion.Terminada)?.takeIf { it.resultado is Resultado.Exito },
        modifier = modifier, abrirFormulario = error != null,
        ejemplos = ejemplos.map { ej -> EjemploUi(stringResource(ej.nombre), "ot_ej_${ej.name.lowercase()}", stringResource(ej.queMuestra)) { onEjemplo(ej) } },
        formulario = {
            Text(stringResource(R.string.ot_ayuda), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.testTag("ot_ayuda"))
            TituloParte(ParteFormulario.PROBLEMA)
            fun errorDe(c: CampoOptimizacion) = error?.takeIf { it.campo == c }
            val op = e.operacion
            val lin = esLineal(op)
            if (lin) Text(stringResource(R.string.ot_ayuda_lineal), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.testTag("ot_ayuda_lineal"))
            Campo(stringResource(if (lin) R.string.ot_funcion_lineal else R.string.ot_funcion), e.funcion, "ot_funcion", errorDe(CampoOptimizacion.FUNCION)) { onEntrada(e.copy(funcion = it)) }
            if (lin) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = e.maximizar, onClick = { onEntrada(e.copy(maximizar = true)) }, label = { Text(stringResource(R.string.ot_maximizar)) }, modifier = Modifier.testTag("ot_maximizar"))
                    FilterChip(selected = !e.maximizar, onClick = { onEntrada(e.copy(maximizar = false)) }, label = { Text(stringResource(R.string.ot_minimizar)) }, modifier = Modifier.testTag("ot_minimizar"))
                }
            }
            if (esPareto(op)) Campo(stringResource(R.string.ot_funcion2), e.segundaFuncion, "ot_funcion2", errorDe(CampoOptimizacion.FUNCION2)) { onEntrada(e.copy(segundaFuncion = it)) }
            if (una) {
                Campo(stringResource(R.string.ot_a), e.a, "ot_a", errorDe(CampoOptimizacion.A)) { onEntrada(e.copy(a = it)) }
                Campo(stringResource(R.string.ot_b), e.b, "ot_b", errorDe(CampoOptimizacion.B)) { onEntrada(e.copy(b = it)) }
                if (vistaPrevia != null) es.rafael.calcnumerica.nativa.ui.componentes.MiniGrafica(stringResource(R.string.ig_minigrafica), "ot_minigrafica", e.funcion, e.a, e.b, e.operacion) { vistaPrevia(e) }
            } else {
                Campo(stringResource(R.string.ot_variables), e.variables, "ot_variables", errorDe(CampoOptimizacion.VARIABLES)) { onEntrada(e.copy(variables = it)) }
                if (!enCaja(op) && !lin) {
                    Campo(stringResource(if (op == MetodoId.OPT_CLASIFICAR) R.string.ot_punto_clasificar else R.string.ot_punto), e.punto, "ot_punto", errorDe(CampoOptimizacion.PUNTO)) { onEntrada(e.copy(punto = it)) }
                }
            }
            if (op == MetodoId.OPT_SENSIBILIDAD) {
                Campo(stringResource(R.string.ot_parametro), e.parametro, "ot_parametro", errorDe(CampoOptimizacion.PARAMETRO)) { onEntrada(e.copy(parametro = it)) }
                Campo(stringResource(R.string.ot_p0), e.p0, "ot_p0", errorDe(CampoOptimizacion.P0)) { onEntrada(e.copy(p0 = it)) }
                Campo(stringResource(R.string.ot_p1), e.p1, "ot_p1", errorDe(CampoOptimizacion.P1)) { onEntrada(e.copy(p1 = it)) }
            }
            if (conRestricciones(op) || lin) {
                Campo(stringResource(if (lin) R.string.ot_restricciones_lineales else R.string.ot_restricciones), e.restricciones, "ot_restricciones", errorDe(CampoOptimizacion.RESTRICCIONES), lineas = 3) { onEntrada(e.copy(restricciones = it)) }
            }
            if (lin) {
                Campo(stringResource(R.string.ot_libres), e.libres, "ot_libres", errorDe(CampoOptimizacion.LIBRES)) { onEntrada(e.copy(libres = it)) }
                if (op == MetodoId.OPT_PROGRAMACION_ENTERA) Campo(stringResource(R.string.ot_enteras), e.enteras, "ot_enteras", errorDe(CampoOptimizacion.ENTERAS)) { onEntrada(e.copy(enteras = it)) }
            }
            if (conCotas(op)) {
                val multinicio = enCaja(op)
                Campo(stringResource(if (multinicio) R.string.ot_caja_inferior else R.string.ot_inferiores), e.inferiores, "ot_inferiores", errorDe(CampoOptimizacion.INFERIORES)) { onEntrada(e.copy(inferiores = it)) }
                Campo(stringResource(if (multinicio) R.string.ot_caja_superior else R.string.ot_superiores), e.superiores, "ot_superiores", errorDe(CampoOptimizacion.SUPERIORES)) { onEntrada(e.copy(superiores = it)) }
            }
            TituloParte(ParteFormulario.METODO)
            Selector(stringResource(R.string.ot_metodo), e.operacion, METODOS_OPTIMIZACION_PUBLICOS) { onEntrada(e.copy(operacion = it)) }
            AyudaMetodo(e.operacion, asistente) { onEntrada(e.copy(operacion = it)) }
            // fase 22D: los métodos con gradiente o hessiana (no los de una variable, ni los sin derivadas, ni la programación lineal)
            if (!una && e.operacion !in setOf(MetodoId.OPT_NELDER_MEAD, MetodoId.OPT_COORDENADAS, MetodoId.OPT_PROGRAMACION_LINEAL, MetodoId.OPT_PROGRAMACION_ENTERA, MetodoId.OPT_SENSIBILIDAD) && !esGlobal(e.operacion)) {
                es.rafael.calcnumerica.nativa.ui.componentes.SelectorDerivada(e.derivadaAutomatica, { onEntrada(e.copy(derivadaAutomatica = it)) })
            }
            if (op == MetodoId.OPT_MULTINICIO) Campo(stringResource(R.string.ot_arranques), e.arranques, "ot_arranques", errorDe(CampoOptimizacion.ARRANQUES)) { onEntrada(e.copy(arranques = it)) }
            if (enCaja(op)) Campo(stringResource(R.string.ot_semilla), e.semilla, "ot_semilla", errorDe(CampoOptimizacion.SEMILLA)) { onEntrada(e.copy(semilla = it)) }
            if (esPareto(op) || op == MetodoId.OPT_SENSIBILIDAD) Campo(stringResource(R.string.ot_puntos), e.puntos, "ot_puntos", errorDe(CampoOptimizacion.PUNTOS)) { onEntrada(e.copy(puntos = it)) }
            if (op == MetodoId.OPT_PROGRAMACION_ENTERA) Campo(stringResource(R.string.ot_max_nodos), e.maxNodos, "ot_max_nodos", errorDe(CampoOptimizacion.MAX_NODOS)) { onEntrada(e.copy(maxNodos = it)) }
            if (op != MetodoId.OPT_CLASIFICAR && !lin && !esGlobal(op)) {
                OpcionesPlegables(
                    resumenOpciones(stringResource(R.string.ot_tolerancia) to e.tolerancia, stringResource(R.string.ot_max_iter) to e.maxIteraciones),
                    abrir = error?.campo == CampoOptimizacion.TOLERANCIA || error?.campo == CampoOptimizacion.MAX_ITER,
                ) {
                    Campo(stringResource(R.string.ot_tolerancia), e.tolerancia, "ot_tolerancia", errorDe(CampoOptimizacion.TOLERANCIA)) { onEntrada(e.copy(tolerancia = it)) }
                    Campo(stringResource(R.string.ot_max_iter), e.maxIteraciones, "ot_max_iter", errorDe(CampoOptimizacion.MAX_ITER)) { onEntrada(e.copy(maxIteraciones = it)) }
                }
            }
            if (error != null) {
                Text(stringResource(R.string.ot_error_campo, stringResource(error.campo.nombre), textoMotivo(error.motivo)), color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("ot_error_entrada"))
            }
        },
        resultado = {

            (estado.salida as? SalidaOptimizacion.Terminada)?.let { Resultados(it, guardar) }

        },
    )
}

@Composable
private fun Campo(etiqueta: String, valor: String, tag: String, error: ErrorEntradaOptimizacion?, lineas: Int = 1, alCambiar: (String) -> Unit) {
    CampoTexto(etiqueta = etiqueta, valor = valor, etiquetaTest = tag, mensajeError = error?.let { textoMotivo(it.motivo) }, etiquetaError = "${tag}_error", lineas = lineas, alCambiar = alCambiar)
}

@Composable
private fun Selector(titulo: String, actual: MetodoId, opciones: List<MetodoId>, alElegir: (MetodoId) -> Unit) {
    var abierto by remember { mutableStateOf(false) }
    Column {
        Text(titulo, style = MaterialTheme.typography.labelMedium)
        OutlinedButton(onClick = { abierto = true }, modifier = Modifier.fillMaxWidth().testTag("ot_operacion")) { Text(stringResource(actual.nombreRes()) + "  ▾", maxLines = 1) }
        DropdownMenu(expanded = abierto, onDismissRequest = { abierto = false }) {
            for (m in opciones.delNivel()) DropdownMenuItem(text = { Text(stringResource(m.nombreRes())) }, onClick = { abierto = false; alElegir(m) }, modifier = Modifier.testTag("ot_op_${m.name.lowercase()}"))
        }
    }
}

@Composable
private fun Resultados(s: SalidaOptimizacion.Terminada, guardar: AccionGuardar?) {
    val tituloGrafica = when {
        esPareto(s.metodo) -> R.string.ot_grafica_pareto
        s.metodo == MetodoId.OPT_SENSIBILIDAD -> R.string.ot_grafica_sensibilidad
        s.metodo == MetodoId.OPT_MULTINICIO -> R.string.ot_grafica_multinicio
        esGlobal(s.metodo) -> R.string.ot_grafica_historia
        esLineal(s.metodo) -> R.string.ot_grafica_lineal
        else -> R.string.ot_grafica_curvas
    }
    val informe = DatosInforme(R.string.mod_optimizacion, s.entrada?.paraInforme(textosRecursos()).orEmpty(), listOfNotNull(s.escena?.let { tituloGrafica to it }))
    val graficas = listOfNotNull(
        s.escena?.let { escena ->
            GraficaResultado(stringResource(tituloGrafica), "ot_grafica") { alto -> LinePlot(escena, stringResource(tituloGrafica), Modifier.fillMaxWidth().testTag("ot_grafica"), alto = alto) }
        },
    )
    val valor = (s.resultado as? Resultado.Exito<ConSalidas>)?.valor
    // los veredictos (diagnóstico, KKT, relajación), dentro de la tarjeta del resultado; las tablas, en los detalles
    val veredicto: (@Composable ColumnScope.() -> Unit)? = when {
        (valor as? ResultadoOptimizacion)?.clasificacion != null || valor is ResultadoRestringido || valor is ResultadoEntero || valor is ResultadoClasificacion -> {
            { Veredicto(valor) }
        }
        else -> null
    }
    ResultadoModulo(s.resultado, s.duracionMs, sufijo = "_ot", guardar = guardar, informe = informe, graficas = graficas, hayDetalles = true, explicacion = veredicto) {
        val exito = s.resultado as? Resultado.Exito<ConSalidas> ?: return@ResultadoModulo
        (exito.valor as? ComparacionOptimizacion)?.let { TablaOptimizacion(it, Modifier.padding(top = 4.dp)) }
        (exito.valor as? ComparacionRestringida)?.let { TablaRestringida(it, Modifier.padding(top = 4.dp)) }
        (exito.valor as? ResultadoLineal)?.let { ResultadosLineales(it) }
        (exito.valor as? ResultadoEntero)?.let { v ->
            if (v.actividad.isNotEmpty()) {
                SeccionResultado(stringResource(R.string.ot_lp_restricciones)) {
                    Column(Modifier.testTag("ot_lp_restricciones")) {
                        for (i in v.actividad.indices) {
                            Text(stringResource(R.string.ot_lp_fila_entera, (i + 1).toString(), v.actividad[i].conCifras(8), v.terminos[i].conCifras(8), v.holguras[i].conCifras(6)), style = EstiloNumerico.copy(fontSize = 12.sp), modifier = Modifier.testTag("ot_lp_restriccion_$i"))
                        }
                    }
                }
            }
        }
        (exito.valor as? ResultadoMultinicio)?.let { m ->
            SeccionResultado(stringResource(R.string.ot_minimos_titulo)) {
                Column(Modifier.testTag("ot_minimos")) {
                    for ((i, min) in m.minimos.withIndex()) {
                        Text(stringResource(R.string.ot_minimo_fila, i + 1, min.x.joinToString(", ", "(", ")") { it.conCifras(6) }, min.fx.conCifras(4), pluralStringResource(R.plurals.ot_arranques, min.veces, min.veces)), style = EstiloNumerico.copy(fontSize = 12.sp))
                    }
                }
            }
        }
    }
}

/** El veredicto del resultado [valor] (qué tipo de punto es, si cumple KKT, la relajación lineal), que va dentro de la tarjeta del resultado. */
@Composable
private fun Veredicto(valor: Any?) {
    (valor as? ResultadoOptimizacion)?.clasificacion?.let { tipo ->
        val nombre = when (tipo) {
            TipoPunto.MINIMO_LOCAL -> R.string.ot_clase_minimo
            TipoPunto.MAXIMO_LOCAL -> R.string.ot_clase_maximo
            TipoPunto.SILLA -> R.string.ot_clase_silla
            TipoPunto.INDETERMINADO -> R.string.ot_clase_indeterminado
        }
        Text(stringResource(R.string.ot_clase_titulo, stringResource(nombre)), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 4.dp).testTag("ot_clasificacion"))
    }
    (valor as? ResultadoRestringido)?.let { r ->
        Text(
            if (r.kkt.cumple) stringResource(R.string.ot_kkt_cumple) else stringResource(R.string.ot_kkt_no_cumple, r.kkt.motivo ?: ""),
            style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 4.dp).testTag("ot_kkt"),
        )
    }
    (valor as? ResultadoEntero)?.let { v ->
        Text(stringResource(R.string.ot_lp_nodos, v.relajacion.conCifras(8), v.nodos), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 4.dp).testTag("ot_lp_nodos"))
    }
    (valor as? ResultadoClasificacion)?.let { c ->
        val tipo = c.tipo
        val texto = if (tipo == null) stringResource(R.string.ot_no_estacionario) else stringResource(R.string.ot_clase_titulo, stringResource(nombreTipo(tipo)))
        Text(texto, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 4.dp).testTag("ot_clasificacion"))
    }
}

/** Un rango [lo, hi] de sensibilidad en palabras (los extremos pueden ser ±∞). */
@Composable
private fun rango(lo: Double, hi: Double): String = when {
    lo.isFinite() && hi.isFinite() -> stringResource(R.string.ot_lp_rango_entre, lo.conCifras(8), hi.conCifras(8))
    lo.isFinite() -> stringResource(R.string.ot_lp_rango_desde, lo.conCifras(8))
    hi.isFinite() -> stringResource(R.string.ot_lp_rango_hasta, hi.conCifras(8))
    else -> stringResource(R.string.ot_lp_rango_libre)
}

/** Programación lineal: cada restricción con a·x, su holgura, su precio sombra y el rango de b; cada variable con su coste reducido y el rango de su coeficiente. */
@Composable
private fun ResultadosLineales(v: ResultadoLineal) {
    if (v.actividad.isNotEmpty()) {
        SeccionResultado(stringResource(R.string.ot_lp_restricciones)) {
            Column(Modifier.testTag("ot_lp_restricciones"), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                for (i in v.actividad.indices) {
                    Column {
                        Text(
                            stringResource(R.string.ot_lp_fila, (i + 1).toString(), v.actividad[i].conCifras(8), v.sentidos[i].simbolo, v.terminos[i].conCifras(8), v.holguras[i].conCifras(6), v.preciosSombra[i].conCifras(8)),
                            style = EstiloNumerico.copy(fontSize = 12.sp), modifier = Modifier.testTag("ot_lp_restriccion_$i"),
                        )
                        Text(stringResource(R.string.ot_lp_rango_b, rango(v.terminoMin[i], v.terminoMax[i])), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.testTag("ot_lp_rango_b_$i"))
                    }
                }
            }
        }
    }
    SeccionResultado(stringResource(R.string.ot_lp_variables)) {
        Column(Modifier.testTag("ot_lp_variables"), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for (j in v.x.indices) {
                Column {
                    Text(
                        stringResource(R.string.ot_lp_variable, v.nombres[j], v.x[j].conCifras(8), stringResource(if (v.basicas[j]) R.string.ot_lp_basica else R.string.ot_lp_no_basica), v.costesReducidos[j].conCifras(8)),
                        style = EstiloNumerico.copy(fontSize = 12.sp), modifier = Modifier.testTag("ot_lp_variable_$j"),
                    )
                    Text(stringResource(R.string.ot_lp_rango_c, rango(v.coeficienteMin[j], v.coeficienteMax[j])), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.testTag("ot_lp_rango_c_$j"))
                }
            }
        }
    }
}

private fun nombreTipo(t: TipoPunto): Int = when (t) {
    TipoPunto.MINIMO_LOCAL -> R.string.ot_clase_minimo
    TipoPunto.MAXIMO_LOCAL -> R.string.ot_clase_maximo
    TipoPunto.SILLA -> R.string.ot_clase_silla
    TipoPunto.INDETERMINADO -> R.string.ot_clase_indeterminado
}

/** La comparación de los métodos con restricciones: f(x), la violación, el residuo KKT, iteraciones, evaluaciones, tiempo y discrepancia; lo que no se aplica lleva su motivo. */
@Composable
fun TablaRestringida(c: ComparacionRestringida, modifier: Modifier = Modifier) {
    val filas = c.comparacion.filas
    Column(modifier.fillMaxWidth().testTag("ot_tabla_r")) {
        Row(Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.ot_tabla_metodo), style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
            Text(stringResource(R.string.ot_tabla_f), style = MaterialTheme.typography.labelMedium)
        }
        for ((i, fila) in filas.withIndex()) {
            val color = Color(GraficosRaiz.COLORES_RAICES[i % GraficosRaiz.COLORES_RAICES.size])
            val r = (fila.resultado as? Resultado.Exito)?.valor
            Column(Modifier.padding(top = 4.dp).testTag("ot_fila_r_${fila.metodo.name.lowercase()}")) {
                Row(Modifier.fillMaxWidth()) {
                    Text(stringResource(if (fila === c.comparacion.referencia) R.string.ot_fila_referencia else R.string.ot_fila_titulo, stringResource(fila.metodo.nombreRes())), color = color, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    Text(if (r != null) cientifico(r.fx) else "—", style = EstiloNumerico.copy(fontSize = 12.sp))
                }
                if (r != null) {
                    Text(stringResource(R.string.ot_tabla_detalle_r, cientifico(r.violacion), cientifico(fila.residuo), fila.iteraciones.toString(), fila.evaluaciones.toString(), fila.tiempoMs, cientifico(fila.discrepancia)), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    Text(stringResource(R.string.ot_tabla_no_converge, fila.mensaje ?: ""), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Text(stringResource(R.string.ot_tabla_leyenda), style = MaterialTheme.typography.bodySmall, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp))
    }
}

/** La comparación de métodos: una fila por método con f(x), el gradiente final, iteraciones, evaluaciones de f, tiempo y discrepancia; lo que no converge lleva su motivo. */
@Composable
fun TablaOptimizacion(c: ComparacionOptimizacion, modifier: Modifier = Modifier) {
    val filas = c.comparacion.filas
    Column(modifier.fillMaxWidth().testTag("ot_tabla")) {
        Row(Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.ot_tabla_metodo), style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
            Text(stringResource(R.string.ot_tabla_f), style = MaterialTheme.typography.labelMedium)
        }
        for ((i, fila) in filas.withIndex()) {
            val color = Color(GraficosRaiz.COLORES_RAICES[i % GraficosRaiz.COLORES_RAICES.size])
            val fx = ((fila.resultado as? Resultado.Exito)?.valor)?.fx
            Column(Modifier.padding(top = 4.dp).testTag("ot_fila_${fila.metodo.name.lowercase()}")) {
                Row(Modifier.fillMaxWidth()) {
                    Text(stringResource(if (fila === c.comparacion.referencia) R.string.ot_fila_referencia else R.string.ot_fila_titulo, stringResource(fila.metodo.nombreRes())), color = color, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    Text(if (fila.exito) cientifico(fx) else "—", style = EstiloNumerico.copy(fontSize = 12.sp))
                }
                if (fila.exito) {
                    Text(stringResource(R.string.ot_tabla_detalle, cientifico(fila.residuo), fila.iteraciones.toString(), fila.evaluaciones.toString(), fila.tiempoMs, cientifico(fila.discrepancia)), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    Text(stringResource(R.string.ot_tabla_no_converge, fila.mensaje ?: ""), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Text(stringResource(R.string.ot_tabla_leyenda), style = MaterialTheme.typography.bodySmall, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp))
    }
}
