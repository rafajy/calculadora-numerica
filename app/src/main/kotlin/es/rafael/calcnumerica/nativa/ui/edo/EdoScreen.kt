package es.rafael.calcnumerica.nativa.ui.edo

import es.rafael.calcnumerica.core.formato.formatearRaiz
import es.rafael.calcnumerica.nativa.ui.componentes.resumenDe
import es.rafael.calcnumerica.nativa.ui.componentes.GraficaResultado
import es.rafael.calcnumerica.nativa.ui.componentes.ResultadoModulo
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.nativa.ui.componentes.EjemploUi
import es.rafael.calcnumerica.nativa.ui.componentes.PantallaModulo
import es.rafael.calcnumerica.nativa.ui.componentes.BotonAbrirEn
import es.rafael.calcnumerica.nativa.sesion.senalDeSolucion
import es.rafael.calcnumerica.nativa.sesion.DestinoApertura
import es.rafael.calcnumerica.nativa.ui.componentes.AyudaMetodo
import es.rafael.calcnumerica.nativa.ui.componentes.ProblemaAsistente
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
import es.rafael.calcnumerica.nativa.ui.conIndices
import es.rafael.calcnumerica.nativa.ui.paraInforme
import es.rafael.calcnumerica.nativa.ui.componentes.textosRecursos
import es.rafael.calcnumerica.nativa.informes.DatosInforme
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.Role
import es.rafael.calcnumerica.core.ode.Integrador
import es.rafael.calcnumerica.core.ode.PlanoFases
import es.rafael.calcnumerica.core.ode.SolucionEdo
import es.rafael.calcnumerica.core.ode.TipoEquilibrio
import es.rafael.calcnumerica.core.plot.PlotScene
import es.rafael.calcnumerica.nativa.ui.componentes.cifras
import kotlin.math.abs
import es.rafael.calcnumerica.nativa.ui.componentes.TablaComparacion
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Traza
import es.rafael.calcnumerica.core.plot.Graficos2D
import es.rafael.calcnumerica.core.plot.GraficosEdo
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.ui.componentes.SeccionEjemplos
import es.rafael.calcnumerica.nativa.ui.componentes.AccionGuardar
import es.rafael.calcnumerica.nativa.ui.componentes.CampoTexto
import es.rafael.calcnumerica.nativa.ui.componentes.ResultadoCard
import es.rafael.calcnumerica.nativa.ui.componentes.TablaTraza
import es.rafael.calcnumerica.nativa.ui.graficos.LinePlot
import es.rafael.calcnumerica.nativa.ui.nombreRes
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
import es.rafael.calcnumerica.nativa.ui.viewModelConSesion

/** Módulo EDO de valor inicial (SPEC §13, fase 10A: métodos explícitos y multipaso). */
@Composable
fun EdoScreen(onVolver: () -> Unit, viewModel: EdoViewModel = viewModelConSesion { EdoViewModel(it) }) {
    val estado by viewModel.estado.collectAsState()
    RecordarFormulario(estado.entrada, Formularios.EDO, viewModel, viewModel::cambiar) // vuelve tras un cierre de la app en segundo plano
    androidx.compose.runtime.LaunchedEffect(Unit) { viewModel.recibirMetodo() } // fase 29B: el método elegido en la búsqueda
    EdoContenido(
        estado = estado,
        onEntrada = viewModel::cambiar,
        onCalcular = viewModel::calcular,
        onCancelar = viewModel::cancelar,
        onEjemplo = viewModel::ejemplo,
        guardar = AccionGuardar(viewModel::nombreSugerido, viewModel::guardarComoVariable),
        onVolver = onVolver,
        onAlternarEsquema = viewModel::alternarEsquema,
        campo = AccionesCampo(viewModel::trazar, viewModel::trazarPuntoEscrito, viewModel::borrarTrayectorias),
        asistente = viewModel::problemaAsistente,
    )
}

/** Lo que se puede hacer sobre el campo de direcciones (fase 19I): trazar por un punto tocado o escrito y borrar las trayectorias. */
class AccionesCampo(val trazar: (Double, Double) -> Unit, val trazarEscrito: () -> Unit, val borrar: () -> Unit)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EdoContenido(
    estado: EstadoEdo,
    onEntrada: (EntradaEdo) -> Unit,
    onCalcular: () -> Unit,
    onCancelar: () -> Unit,
    onEjemplo: (EjemploEdo) -> Unit,
    guardar: AccionGuardar?,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier,
    /** Fase 21L: el problema escrito, para el asistente «¿qué método uso?» (`null`: sin asistente). */
    asistente: (() -> ProblemaAsistente)? = null,
    onAlternarEsquema: (MetodoId) -> Unit = {},
    campo: AccionesCampo? = null,
) {
    val e = estado.entrada
    val error = estado.salida as? SalidaEdo.ErrorEntrada
    @Composable
    fun campo(etiqueta: Int, valor: String, tag: String, culpable: CampoEdo, mod: Modifier = Modifier, ayuda: String? = null, lineas: Int = 1, alCambiar: (String) -> Unit) {
        CampoTexto(
            etiqueta = stringResource(etiqueta), valor = valor, etiquetaTest = tag, modifier = mod,
            mensajeError = error?.takeIf { it.campo == culpable }?.let { textoDelError(it) }, etiquetaError = "ed_error_entrada",
            // fase 18C: la tecla ′ en los campos donde se escriben derivadas
            ayuda = ayuda, lineas = lineas, prima = culpable == CampoEdo.ECUACIONES || culpable == CampoEdo.EVENTO, alCambiar = alCambiar,
        )
    }
    val ejemplos = EjemploEdo.entries.filter { ej -> ej.metodo == null || Niveles.ve(LocalNivel.current, ej.metodo) }
    PantallaModulo(
        titulo = stringResource(R.string.ed_titulo), etiquetaPantalla = "pantalla_edo", prefijo = "ed", textoCalcular = stringResource(R.string.ed_calcular),
        onVolver = onVolver, onCalcular = onCalcular, calculando = estado.enCurso, onCancelar = onCancelar,
        resumen = resumenDe(e.ecuaciones.replace("\n", "; "), e.iniciales, "[${e.t0}, ${e.t1}]", stringResource(e.metodo.nombreRes())), claveResultado = (estado.salida as? SalidaEdo.Terminada)?.takeIf { it.resultado is Resultado.Exito },
        modifier = modifier, abrirFormulario = error != null,
        ejemplos = ejemplos.map { ej -> EjemploUi(stringResource(ej.nombre), "ed_ej_${ej.name.lowercase()}", stringResource(ej.queMuestra)) { onEjemplo(ej) } },
        formulario = {
            TituloParte(ParteFormulario.PROBLEMA)
            campo(R.string.ed_ecuaciones, e.ecuaciones, "ed_ecuaciones", CampoEdo.ECUACIONES, ayuda = stringResource(R.string.ed_ecuaciones_ayuda), lineas = 3) { onEntrada(e.copy(ecuaciones = it)) }
            val estados = estado.estados
            if (e.metodo.esCampo()) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    campo(R.string.ed_x_desde, e.xDesde, "ed_x_desde", CampoEdo.X_DESDE, Modifier.weight(1f)) { onEntrada(e.copy(xDesde = it)) }
                    campo(R.string.ed_x_hasta, e.xHasta, "ed_x_hasta", CampoEdo.X_HASTA, Modifier.weight(1f)) { onEntrada(e.copy(xHasta = it)) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    campo(R.string.ed_y_desde, e.yDesde, "ed_y_desde", CampoEdo.Y_DESDE, Modifier.weight(1f)) { onEntrada(e.copy(yDesde = it)) }
                    campo(R.string.ed_y_hasta, e.yHasta, "ed_y_hasta", CampoEdo.Y_HASTA, Modifier.weight(1f)) { onEntrada(e.copy(yHasta = it)) }
                }
                Text(stringResource(R.string.ed_ventana_ayuda), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                campo(R.string.ed_malla, e.malla, "ed_malla", CampoEdo.MALLA, ayuda = stringResource(R.string.ed_malla_ayuda)) { onEntrada(e.copy(malla = it)) }
                // las isoclinas son de una ecuación y el tiempo de un sistema; sin saber cuántos estados hay, se ven los dos
                if (estados == null || estados.size == 1) campo(R.string.ed_isoclinas, e.isoclinas, "ed_isoclinas", CampoEdo.ISOCLINAS, ayuda = stringResource(R.string.ed_isoclinas_ayuda)) { onEntrada(e.copy(isoclinas = it)) }
                if (estados == null || estados.size == 2) campo(R.string.ed_tiempo, e.tiempo, "ed_tiempo", CampoEdo.TIEMPO, ayuda = stringResource(R.string.ed_tiempo_ayuda)) { onEntrada(e.copy(tiempo = it)) }
            } else {
                campo(
                    R.string.ed_iniciales, e.iniciales, "ed_iniciales", CampoEdo.INICIALES,
                    ayuda = if (estados != null) stringResource(R.string.ed_iniciales_estados, estados.joinToString(", ")) else stringResource(R.string.ed_iniciales_ayuda),
                ) { onEntrada(e.copy(iniciales = it)) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    campo(R.string.ed_t0, e.t0, "ed_t0", CampoEdo.T0, Modifier.weight(1f)) { onEntrada(e.copy(t0 = it)) }
                    campo(R.string.ed_t1, e.t1, "ed_t1", CampoEdo.T1, Modifier.weight(1f)) { onEntrada(e.copy(t1 = it)) }
                }
            }
            if (e.metodo.esIntegrador()) {
                campo(R.string.ed_evento, e.evento, "ed_evento", CampoEdo.EVENTO, ayuda = stringResource(R.string.ed_evento_ayuda)) { onEntrada(e.copy(evento = it)) }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().toggleable(value = e.eventoTerminal, role = Role.Checkbox, onValueChange = { onEntrada(e.copy(eventoTerminal = it)) }).testTag("ed_evento_terminal")) {
                    Checkbox(checked = e.eventoTerminal, onCheckedChange = null)
                    Text(stringResource(R.string.ed_evento_terminal), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 6.dp))
                }
                // fase 23D: una cantidad que debería conservarse (la energía), cuya deriva se dibuja
                campo(R.string.ed_conservada, e.conservada, "ed_conservada", CampoEdo.CONSERVADA, ayuda = stringResource(R.string.ed_conservada_ayuda)) { onEntrada(e.copy(conservada = it)) }
            }
            TituloParte(ParteFormulario.METODO)
            SelectorMetodo(e.metodo) { onEntrada(e.copy(metodo = it)) }
            AyudaMetodo(e.metodo, asistente) { onEntrada(e.copy(metodo = it)) }
            Text(stringResource(ayudaDe(e.metodo)).conIndices(), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("ed_ayuda"))
            if (e.metodo == MetodoId.EDO_REFINAMIENTO) {
                SelectorBase(e.base) { onEntrada(e.copy(base = it)) }
                campo(R.string.ed_niveles, e.niveles, "ed_niveles", CampoEdo.NIVELES, ayuda = stringResource(R.string.ed_niveles_ayuda)) { onEntrada(e.copy(niveles = it)) }
            }
            if (e.metodo == MetodoId.EDO_COMPARATIVA) {
                Text(stringResource(R.string.ed_esquemas), style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("ed_esquemas")) {
                    for (m in Integrador.METODOS.delNivel()) {
                        FilterChip(selected = m in e.esquemas, onClick = { onAlternarEsquema(m) }, label = { Text(stringResource(m.nombreRes()), fontSize = 11.sp, maxLines = 1) }, modifier = Modifier.testTag("ed_esquema_${m.name.lowercase()}"))
                    }
                }
                error?.takeIf { it.campo == CampoEdo.ESQUEMAS }?.let { Text(textoDelError(it), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("ed_error_entrada")) }
            }
            if (e.metodo.pideH()) {
                campo(R.string.ed_paso, e.paso, "ed_paso", CampoEdo.PASO, ayuda = stringResource(if (e.metodo == MetodoId.EDO_COMPARATIVA) R.string.ed_paso_ayuda_comparativa else R.string.ed_paso_ayuda)) { onEntrada(e.copy(paso = it)) }
            }
            if (e.metodo.pideTolerancia() || Integrador.esAdaptativo(e.metodo)) {
                val resumen = resumenOpciones(
                    *listOfNotNull(
                        if (e.metodo.pideTolerancia()) stringResource(R.string.ed_rtol) to e.rtol else null,
                        if (e.metodo.pideTolerancia()) stringResource(R.string.ed_atol) to e.atol else null,
                        if (Integrador.esAdaptativo(e.metodo)) stringResource(R.string.ed_puntos) to e.puntos else null,
                    ).toTypedArray(),
                )
                OpcionesPlegables(resumen, abrir = error?.campo in setOf(CampoEdo.RTOL, CampoEdo.ATOL, CampoEdo.PUNTOS)) {
                    if (e.metodo.pideTolerancia()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            campo(R.string.ed_rtol, e.rtol, "ed_rtol", CampoEdo.RTOL, Modifier.weight(1f)) { onEntrada(e.copy(rtol = it)) }
                            campo(R.string.ed_atol, e.atol, "ed_atol", CampoEdo.ATOL, Modifier.weight(1f)) { onEntrada(e.copy(atol = it)) }
                        }
                        Text(stringResource(R.string.ed_atol_ayuda), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (Integrador.esAdaptativo(e.metodo)) {
                        campo(R.string.ed_puntos, e.puntos, "ed_puntos", CampoEdo.PUNTOS, ayuda = stringResource(R.string.ed_puntos_ayuda)) { onEntrada(e.copy(puntos = it)) }
                    }
                }
            }
        },
        resultado = {

            (estado.salida as? SalidaEdo.Terminada)?.let { Resultados(it, guardar, estado, campo, { p -> onEntrada(e.copy(punto = p)) }) }

        },
    )
}

private fun ayudaDe(m: MetodoId): Int = when (m) {
    MetodoId.EDO_RK45 -> R.string.ed_ayuda_rk45
    MetodoId.EDO_EULER_IMPLICITO, MetodoId.EDO_TRAPECIO_IMPLICITO, MetodoId.EDO_BDF2 -> R.string.ed_ayuda_implicito
    MetodoId.EDO_TRAPECIO_ADAPTATIVO, MetodoId.EDO_BDF2_ADAPTATIVO -> R.string.ed_ayuda_implicito_adaptativo
    MetodoId.EDO_REFINAMIENTO -> R.string.ed_ayuda_refinamiento
    MetodoId.EDO_COMPARATIVA -> R.string.ed_ayuda_comparativa
    MetodoId.EDO_CAMPO_DIRECCIONES -> R.string.ed_ayuda_campo
    MetodoId.EDO_AB2, MetodoId.EDO_AB4 -> R.string.ed_ayuda_adams
    MetodoId.EDO_AB2_AM2, MetodoId.EDO_AB4_AM4 -> R.string.ed_ayuda_pc
    MetodoId.EDO_VERLET, MetodoId.EDO_YOSHIDA4 -> R.string.ed_ayuda_verlet
    MetodoId.EDO_PUNTO_MEDIO_IMPLICITO -> R.string.ed_ayuda_punto_medio_implicito
    else -> R.string.ed_ayuda_rk
}

@Composable
private fun textoDelError(e: SalidaEdo.ErrorEntrada): String {
    val motivo = when (val m = e.motivo) {
        Motivo.Falta -> stringResource(R.string.rz_falta)
        Motivo.NoEsNumero -> stringResource(R.string.rz_no_numero)
        Motivo.NoEsEntero -> stringResource(R.string.rz_no_entero)
        is Motivo.Texto -> m.mensaje
    }
    return stringResource(R.string.rz_error_campo, stringResource(e.campo.nombre), motivo)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Resultados(s: SalidaEdo.Terminada, guardar: AccionGuardar?, estado: EstadoEdo, acciones: AccionesCampo?, onPunto: (String) -> Unit) {
    val pc = s.presentacion
    val escenaCampo = remember(pc, estado.trayectorias) {
        pc?.pendientes?.let { GraficosEdo.pendientes(it, estado.trayectorias) } ?: pc?.fases?.let { GraficosEdo.planoFases(it, estado.trayectorias) }
    }
    val graficos = listOfNotNull(
        s.presentacion?.escena?.let { R.string.ed_grafica to it },
        s.presentacion?.solucion?.takeIf { it.nombres.size >= 2 }?.let { sol -> GraficosEdo.fases(sol, 0, 1)?.let { R.string.ed_fases to it } },
        escenaCampo?.let { R.string.ed_campo_grafica to it },
    )
    val informe = DatosInforme(R.string.mod_edo, s.entrada?.paraInforme(textosRecursos()).orEmpty(), graficos)
    // sin presentación (un fallo), solo la tarjeta: el error y la mejor aproximación
    val p = s.presentacion ?: run {
        ResultadoModulo(s.resultado, s.duracionMs, sufijo = "_ed", guardar = guardar, resumirVectores = true, informe = informe)
        return
    }
    val sol = p.solucion
    // fase 29C: la solución, en el carrusel (el campo de direcciones, la comparativa y el refinamiento tienen lo suyo en los detalles)
    val normal = escenaCampo == null && p.comparativa == null && s.metodo != MetodoId.EDO_REFINAMIENTO
    val graficas = listOfNotNull(
        p.escena?.takeIf { normal }?.let { esc ->
            GraficaResultado(stringResource(R.string.ed_grafica), "ed_grafica") { alto ->
                Column {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.testTag("ed_leyenda")) {
                    for ((i, n) in p.nombres.take(GraficosEdo.MAX_ESTADOS).withIndex()) Text(stringResource(R.string.ed_leyenda_estado, n).conIndices(), color = Color(Graficos2D.color(i)), fontSize = 13.sp)
                }
                    LinePlot(esc, stringResource(R.string.rz_grafica_descripcion, stringResource(R.string.ed_grafica)), Modifier.testTag("ed_grafica"), alto = alto)
                }
            }
        },
        // corrección tras la 30E: el campo de direcciones, el diagrama de fases y la deriva también en el carrusel común, como en los demás módulos
        escenaCampo?.let { esc -> GraficaResultado(stringResource(R.string.ed_campo_grafica), "ed_campo") { alto -> GraficaCampo(p, esc, estado, acciones, alto) } },
        sol?.takeIf { normal && it.nombres.size >= 2 }?.let { so -> GraficaResultado(stringResource(R.string.ed_fases), "ed_fases") { alto -> DiagramaFases(so, alto) } },
        p.escenaDeriva?.takeIf { normal && p.deriva != null }?.let { esc ->
            GraficaResultado(stringResource(R.string.ed_deriva), "ed_grafica_deriva") { alto -> LinePlot(esc, stringResource(R.string.rz_grafica_descripcion, stringResource(R.string.ed_deriva)), Modifier.testTag("ed_grafica_deriva"), alto = alto) }
        },
    )
    // los pasos dados (aceptados y rechazados), dentro de la tarjeta del resultado (no sueltos sobre las tablas)
    val pasos: (@Composable ColumnScope.() -> Unit)? = if (escenaCampo == null && p.comparativa == null && s.metodo != MetodoId.EDO_REFINAMIENTO) ({
        Text(
            if (Integrador.esAdaptativo(s.metodo)) stringResource(R.string.ed_pasos_adaptativo, p.pasos, p.rechazados) else pluralStringResource(R.plurals.ed_pasos_fijo, p.pasos.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(), p.pasos),
            style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("ed_pasos"),
        )
    }) else null
    ResultadoModulo(s.resultado, s.duracionMs, sufijo = "_ed", guardar = guardar, resumirVectores = true, informe = informe, graficas = graficas, hayDetalles = true, explicacion = pasos, acciones = {
            // fase 28G: la primera componente de la solución a Fourier, como señal uniforme
            p.solucion?.let { sol ->
                val senal = remember(sol) { senalDeSolucion(sol) }
                BotonAbrirEn(senal, listOf(DestinoApertura.FOURIER), stringResource(R.string.abrir_en_sin_tiempos), "_ed", compacto = true)
            }
        }) {
        if (escenaCampo != null) {
            ResultadosCampo(p, estado, acciones, onPunto)
            return@ResultadoModulo
        }
        p.comparativa?.let {
            SeccionResultado(stringResource(R.string.ed_tabla_comparativa)) {
                TablaComparacion(it.comparacion, Modifier.testTag("ed_comparativa"))
            }
            return@ResultadoModulo
        }
        if (s.metodo == MetodoId.EDO_REFINAMIENTO) {
            SeccionResultado(stringResource(R.string.ed_tabla_refinamiento)) {
                TablaTraza(Traza(p.tabla.columnas, List(p.tabla.numFilas) { p.tabla.fila(it) }), Modifier.testTag("ed_refinamiento"), primeraEntera = false, maxFilas = 60)
            }
            return@ResultadoModulo
        }
        p.deriva?.let { d ->
            SeccionResultado(stringResource(R.string.ed_deriva)) {
                Text(
                    if (d.relativa != null) stringResource(R.string.ed_deriva_maxima_rel, "%.3e".formatearRaiz(d.maxima).replace('.', ','), "%.3e".formatearRaiz(d.relativa).replace('.', ','))
                    else stringResource(R.string.ed_deriva_maxima, "%.3e".formatearRaiz(d.maxima).replace('.', ',')),
                    style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("ed_deriva_maxima"),
                )
                Text(stringResource(R.string.ed_deriva_ayuda), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        p.eventos?.let { t ->
            SeccionResultado(stringResource(R.string.ed_tabla_eventos)) {
                TablaTraza(Traza(t.columnas, List(t.numFilas) { t.fila(it) }), Modifier.testTag("ed_eventos"), primeraEntera = false, maxFilas = 60)
            }
        }
        SeccionResultado(stringResource(R.string.ed_tabla)) {
            TablaTraza(Traza(p.tabla.columnas, List(p.tabla.numFilas) { p.tabla.fila(it) }), Modifier.testTag("ed_tabla"), primeraEntera = false, maxFilas = 60)
        }
    }
}

/** El campo de direcciones (fase 19I), en el carrusel: la gráfica que se toca para trazar y su leyenda. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GraficaCampo(p: PresentacionEdo, escena: PlotScene, estado: EstadoEdo, acciones: AccionesCampo?, alto: androidx.compose.ui.unit.Dp) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(R.string.ed_campo_toque), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.testTag("ed_campo_leyenda")) {
            p.pendientes?.isoclinas?.withIndex()?.filter { it.value.xs.isNotEmpty() }?.forEach { (i, c) ->
                Text(stringResource(R.string.ed_leyenda_isoclina, c.nivel.cifras()), color = Color(Graficos2D.color(i)), fontSize = 13.sp)
            }
            p.fases?.let { f ->
                Text(stringResource(R.string.ed_leyenda_nulclina, PlanoFases.prima(f.nombres[0])).conIndices(), color = Color(GraficosEdo.COLOR_NULCLINA_X), fontSize = 13.sp)
                Text(stringResource(R.string.ed_leyenda_nulclina, PlanoFases.prima(f.nombres[1])).conIndices(), color = Color(GraficosEdo.COLOR_NULCLINA_Y), fontSize = 13.sp)
            }
            if (estado.trayectorias.isNotEmpty()) Text(stringResource(R.string.ed_leyenda_trayectoria), color = Color(GraficosEdo.COLOR_TRAYECTORIA), fontSize = 13.sp)
        }
        LinePlot(escena, stringResource(R.string.rz_grafica_descripcion, stringResource(R.string.ed_campo_grafica)), Modifier.testTag("ed_campo"), alto = maxOf(alto, 300.dp), onTocar = acciones?.trazar)
    }
}

/** El campo de direcciones (fase 19I), en los detalles: los trayectos trazados, el trazado por un punto escrito y los equilibrios. */
@Composable
private fun ResultadosCampo(p: PresentacionEdo, estado: EstadoEdo, acciones: AccionesCampo?, onPunto: (String) -> Unit) {
    SeccionResultado(stringResource(R.string.ed_trazar_titulo)) {
        Text(stringResource(R.string.ed_trayectorias, estado.trayectorias.size), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("ed_trayectorias"))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CampoTexto(
                etiqueta = stringResource(R.string.ed_punto), valor = estado.entrada.punto, etiquetaTest = "ed_punto", modifier = Modifier.weight(1f),
                ayuda = stringResource(R.string.ed_punto_ayuda), alCambiar = onPunto,
            )
            OutlinedButton(onClick = { acciones?.trazarEscrito?.invoke() }, enabled = !estado.trazando, modifier = Modifier.testTag("ed_trazar")) { Text(stringResource(R.string.ed_trazar), maxLines = 1) }
        }
        if (estado.trazando) Text(stringResource(R.string.ed_trazando), style = MaterialTheme.typography.bodySmall)
        estado.errorTrazo?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("ed_error_trazo")) }
        if (estado.trayectorias.isNotEmpty()) {
            TextButton(onClick = { acciones?.borrar?.invoke() }, modifier = Modifier.testTag("ed_borrar_trayectorias")) { Text(stringResource(R.string.ed_borrar_trayectorias)) }
        }
    }
    p.fases?.let { f ->
        SeccionResultado(stringResource(R.string.ed_equilibrios)) {
            if (f.equilibrios.isEmpty()) Text(stringResource(R.string.ed_sin_equilibrios), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("ed_sin_equilibrios"))
            for ((k, q) in f.equilibrios.withIndex()) {
                val lambda = if (q.im1 != 0.0) stringResource(R.string.ed_lambda_complejos, q.re1.cifras(), abs(q.im1).cifras()) else stringResource(R.string.ed_lambda_reales, q.re1.cifras(), q.re2.cifras())
                Text(
                    stringResource(R.string.ed_linea_equilibrio, q.x.cifras(), q.y.cifras(), stringResource(q.tipo.nombre()), lambda),
                    color = Color(GraficosEdo.colorEquilibrio(q.tipo)), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("ed_equilibrio_$k"),
                )
            }
            if (f.equilibrios.any { it.tipo == TipoEquilibrio.CENTRO }) Text(stringResource(R.string.ed_aviso_centro), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("ed_aviso_centro"))
        }
    }
}

internal fun TipoEquilibrio.nombre(): Int = when (this) {
    TipoEquilibrio.NODO_ESTABLE -> R.string.ed_eq_nodo_estable
    TipoEquilibrio.NODO_INESTABLE -> R.string.ed_eq_nodo_inestable
    TipoEquilibrio.SILLA -> R.string.ed_eq_silla
    TipoEquilibrio.FOCO_ESTABLE -> R.string.ed_eq_foco_estable
    TipoEquilibrio.FOCO_INESTABLE -> R.string.ed_eq_foco_inestable
    TipoEquilibrio.CENTRO -> R.string.ed_eq_centro
    TipoEquilibrio.NO_HIPERBOLICO -> R.string.ed_eq_no_hiperbolico
}

/** El diagrama de fases, en el carrusel: un estado frente a otro, con los ejes elegibles. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DiagramaFases(s: SolucionEdo, alto: androidx.compose.ui.unit.Dp) {
    var ejeX by remember(s) { mutableIntStateOf(0) }
    var ejeY by remember(s) { mutableIntStateOf(1) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        for ((etiqueta, actual, cambiar) in listOf(Triple(R.string.ed_fases_x, ejeX) { v: Int -> ejeX = v }, Triple(R.string.ed_fases_y, ejeY) { v: Int -> ejeY = v })) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(stringResource(etiqueta), style = MaterialTheme.typography.labelMedium)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for ((i, n) in s.nombres.withIndex()) FilterChip(selected = actual == i, onClick = { cambiar(i) }, label = { Text(n.conIndices(), fontSize = 12.sp) }, modifier = Modifier.testTag("ed_fases_${if (etiqueta == R.string.ed_fases_x) "x" else "y"}_$i"))
                }
            }
        }
        val escena = remember(s, ejeX, ejeY) { GraficosEdo.fases(s, ejeX, ejeY) }
        escena?.let { LinePlot(it, stringResource(R.string.rz_grafica_descripcion, stringResource(R.string.ed_fases)), Modifier.testTag("ed_fases"), alto = alto) }
    }
}

@Composable
private fun SelectorBase(metodo: MetodoId, onElegir: (MetodoId) -> Unit) {
    var abierto by remember { mutableStateOf(false) }
    Column {
        Text(stringResource(R.string.ed_base), style = MaterialTheme.typography.labelMedium)
        OutlinedButton(onClick = { abierto = true }, modifier = Modifier.fillMaxWidth().testTag("ed_base")) { Text(stringResource(metodo.nombreRes()) + "  ▾", maxLines = 1) }
        DropdownMenu(expanded = abierto, onDismissRequest = { abierto = false }) {
            for (m in METODOS_PASO_FIJO.delNivel()) {
                DropdownMenuItem(text = { Text(stringResource(m.nombreRes())) }, onClick = { abierto = false; onElegir(m) }, modifier = Modifier.testTag("ed_base_${m.name.lowercase()}"))
            }
        }
    }
}

@Composable
private fun SelectorMetodo(metodo: MetodoId, onElegir: (MetodoId) -> Unit) {
    var abierto by remember { mutableStateOf(false) }
    Column {
        Text(stringResource(R.string.ed_metodo), style = MaterialTheme.typography.labelMedium)
        OutlinedButton(onClick = { abierto = true }, modifier = Modifier.fillMaxWidth().testTag("ed_metodo")) { Text(stringResource(metodo.nombreRes()) + "  ▾", maxLines = 1) }
        DropdownMenu(expanded = abierto, onDismissRequest = { abierto = false }) {
            for (m in METODOS_EDO.delNivel()) {
                DropdownMenuItem(text = { Text(stringResource(m.nombreRes())) }, onClick = { abierto = false; onElegir(m) }, modifier = Modifier.testTag("ed_metodo_${m.name.lowercase()}"))
            }
        }
    }
}
