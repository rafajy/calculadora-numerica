package es.rafael.calcnumerica.nativa.ui.finanzas

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.formato.formatearRaiz
import es.rafael.calcnumerica.nativa.ui.componentes.divisorDeFila
import es.rafael.calcnumerica.nativa.ui.componentes.GraficaResultado
import es.rafael.calcnumerica.nativa.ui.componentes.CarruselGraficas
import es.rafael.calcnumerica.nativa.ui.componentes.resumenDe
import es.rafael.calcnumerica.nativa.ui.componentes.siUsa
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.nativa.ui.componentes.EjemploUi
import es.rafael.calcnumerica.nativa.ui.componentes.PantallaModulo
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import es.rafael.calcnumerica.core.csv.CsvEscritor
import es.rafael.calcnumerica.core.finance.SistemaAmortizacion
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.informes.InformeFinanzas
import es.rafael.calcnumerica.nativa.informes.TextosInforme
import es.rafael.calcnumerica.nativa.ui.Formularios
import es.rafael.calcnumerica.nativa.ui.RecordarFormulario
import es.rafael.calcnumerica.nativa.ui.componentes.AccionGuardar
import es.rafael.calcnumerica.nativa.ui.componentes.BotonExportarCsv
import es.rafael.calcnumerica.nativa.ui.componentes.BotonInformePdf
import es.rafael.calcnumerica.nativa.ui.componentes.CabeceraModulo
import es.rafael.calcnumerica.nativa.ui.componentes.CampoTexto
import es.rafael.calcnumerica.nativa.ui.componentes.AccionesResultado
import es.rafael.calcnumerica.nativa.informes.ResumenResultado
import es.rafael.calcnumerica.nativa.informes.TablaResumen
import es.rafael.calcnumerica.nativa.ui.componentes.ParteFormulario
import es.rafael.calcnumerica.nativa.ui.componentes.SeccionResultado
import es.rafael.calcnumerica.nativa.ui.componentes.TituloParte
import es.rafael.calcnumerica.nativa.ui.componentes.fechaInforme
import es.rafael.calcnumerica.nativa.ui.graficos.LinePlot
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
import es.rafael.calcnumerica.nativa.ui.theme.EstiloNumerico
import es.rafael.calcnumerica.nativa.ui.viewModelConSesion

/** Módulo «Finanzas» (fase 21F). */
@Composable
fun FinanzasScreen(onVolver: () -> Unit, viewModel: FinanzasViewModel = viewModelConSesion { FinanzasViewModel(it) }) {
    val estado by viewModel.estado.collectAsState()
    RecordarFormulario(estado.entrada, Formularios.FINANZAS, viewModel, viewModel::cambiar)
    FinanzasContenido(estado, viewModel::cambiar, viewModel::calcular, viewModel::cancelar, viewModel::ejemploActual, AccionGuardar(viewModel::nombreSugerido, viewModel::guardarComoVariable), onVolver, onEjemploDe = { viewModel.ejemplo(it) })
}

private fun OperacionFinanzas.nombreRes(): Int = when (this) {
    OperacionFinanzas.PRESTAMO -> R.string.fi_op_prestamo
    OperacionFinanzas.TIPOS -> R.string.fi_op_tipos
    OperacionFinanzas.CAPITAL -> R.string.fi_op_capital
    OperacionFinanzas.RENTA -> R.string.fi_op_renta
    OperacionFinanzas.VAN_TIR -> R.string.fi_op_van_tir
    OperacionFinanzas.BONO -> R.string.fi_op_bono
    OperacionFinanzas.OPCIONES -> R.string.fi_op_opciones
}

private fun OperacionFinanzas.ayudaRes(): Int = when (this) {
    OperacionFinanzas.PRESTAMO -> R.string.fi_ayuda_prestamo
    OperacionFinanzas.TIPOS -> R.string.fi_ayuda_tipos
    OperacionFinanzas.CAPITAL -> R.string.fi_ayuda_capital
    OperacionFinanzas.RENTA -> R.string.fi_ayuda_renta
    OperacionFinanzas.VAN_TIR -> R.string.fi_ayuda_van_tir
    OperacionFinanzas.BONO -> R.string.fi_ayuda_bono
    OperacionFinanzas.OPCIONES -> R.string.fi_ayuda_opciones
}

private fun periodicidadRes(m: Int): Int = when (m) {
    1 -> R.string.fi_anual
    2 -> R.string.fi_semestral
    4 -> R.string.fi_trimestral
    else -> R.string.fi_mensual
}

private fun CampoFinanzas.ayudaRes(): Int? = when (this) {
    CampoFinanzas.TIPO, CampoFinanzas.TASA, CampoFinanzas.CUPON, CampoFinanzas.RENDIMIENTO -> R.string.fi_ayuda_porcentaje
    CampoFinanzas.FLUJOS -> R.string.fi_ayuda_flujos
    else -> null
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FinanzasContenido(
    estado: EstadoFinanzas,
    onEntrada: (EntradaFinanzas) -> Unit,
    onCalcular: () -> Unit,
    onCancelar: () -> Unit,
    onEjemplo: () -> Unit,
    guardar: AccionGuardar?,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier,
    /** Fase 29D: los ejemplos con nombre. */
    onEjemploDe: (EjemploFinanzasNombrado) -> Unit = {},
) {
    val e = estado.entrada
    val error = estado.salida as? SalidaFinanzas.ErrorEntrada
    @Composable
    fun opcion(seleccionada: Boolean, texto: Int, etiqueta: String, alPulsar: () -> Unit) =
        FilterChip(seleccionada, alPulsar, label = { Text(stringResource(texto), maxLines = 1) }, modifier = Modifier.testTag(etiqueta))
    PantallaModulo(
        titulo = stringResource(R.string.mod_finanzas), etiquetaPantalla = "pantalla_finanzas", prefijo = "fi", textoCalcular = stringResource(R.string.cabecera_calcular),
        onVolver = onVolver, onCalcular = onCalcular, calculando = estado.enCurso, onCancelar = onCancelar,
        resumen = resumenDe(*e.campos().map { e.valor(it).take(40) }.toTypedArray()), claveResultado = estado.salida.takeIf { it !is SalidaFinanzas.Nada && it !is SalidaFinanzas.ErrorEntrada && it !is SalidaFinanzas.Interrumpido },
        modifier = modifier, abrirFormulario = error != null, usaAngulos = false,
        ejemplos = listOf(EjemploUi(stringResource(R.string.pm_ej_actual), "fi_ejemplo", stringResource(R.string.pm_ej_actual_qm)) { onEjemplo() }) + EjemploFinanzasNombrado.entries.map { ej -> EjemploUi(stringResource(ej.nombre), "fi_ej_${ej.name.lowercase()}", stringResource(ej.queMuestra)) { onEjemploDe(ej) } },
        formulario = {
            TituloParte(ParteFormulario.METODO)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("fi_operaciones")) {
                // las opciones (26P) son de nivel Avanzado; la elegida se sigue viendo
                val avanzado = es.rafael.calcnumerica.nativa.ui.conNivel(es.rafael.calcnumerica.core.common.Nivel.AVANZADO)
                for (op in OperacionFinanzas.entries) {
                    if (op == OperacionFinanzas.OPCIONES && !avanzado && e.operacion != op) continue
                    opcion(e.operacion == op, op.nombreRes(), "fi_op_${op.name.lowercase()}") { onEntrada(e.copy(operacion = op)) }
                }
            }
            Text(stringResource(e.operacion.ayudaRes()), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("fi_ayuda"))
            TituloParte(ParteFormulario.PROBLEMA)
            for (c in e.campos()) {
                CampoTexto(
                    etiqueta = stringResource(c.nombre), valor = e.valor(c), etiquetaTest = "fi_${c.name.lowercase()}",
                    mensajeError = error?.takeIf { it.campo == c }?.let { textoDelError(it) }, etiquetaError = "fi_error_entrada",
                    ayuda = c.ayudaRes()?.let { stringResource(it) }, lineas = if (c == CampoFinanzas.FLUJOS) 3 else 1,
                    alCambiar = { onEntrada(e.con(c, it)) },
                )
            }
            // opciones de cada operación
            if (e.operacion in listOf(OperacionFinanzas.PRESTAMO, OperacionFinanzas.TIPOS)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("fi_clase_tipo")) {
                    opcion(!e.tipoEsTae, R.string.fi_es_tin, "fi_es_tin") { onEntrada(e.copy(tipoEsTae = false)) }
                    opcion(e.tipoEsTae, R.string.fi_es_tae, "fi_es_tae") { onEntrada(e.copy(tipoEsTae = true)) }
                }
            }
            if (e.operacion in listOf(OperacionFinanzas.PRESTAMO, OperacionFinanzas.TIPOS, OperacionFinanzas.BONO)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("fi_periodicidad")) {
                    for (m in PERIODICIDADES) opcion(e.periodos == m, periodicidadRes(m), "fi_periodos_$m") { onEntrada(e.copy(periodos = m)) }
                }
            }
            when (e.operacion) {
                OperacionFinanzas.PRESTAMO -> {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("fi_sistemas")) {
                        for (s in SistemaAmortizacion.entries) opcion(e.sistema == s, InformeFinanzas.sistema(s), "fi_sistema_${s.name.lowercase()}") { onEntrada(e.copy(sistema = s)) }
                    }
                    opcion(e.centimos, R.string.fi_centimos, "fi_centimos") { onEntrada(e.copy(centimos = !e.centimos)) }
                }
                OperacionFinanzas.RENTA -> FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    opcion(!e.prepagable, R.string.fi_pospagable, "fi_pospagable") { onEntrada(e.copy(prepagable = false)) }
                    opcion(e.prepagable, R.string.fi_prepagable, "fi_prepagable") { onEntrada(e.copy(prepagable = true)) }
                }
                OperacionFinanzas.BONO -> FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    opcion(!e.desdePrecio, R.string.fi_dar_rendimiento, "fi_dar_rendimiento") { onEntrada(e.copy(desdePrecio = false)) }
                    opcion(e.desdePrecio, R.string.fi_dar_precio, "fi_dar_precio") { onEntrada(e.copy(desdePrecio = true)) }
                }
                OperacionFinanzas.OPCIONES -> FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("fi_clase_opcion")) {
                    opcion(e.call, R.string.fi_call, "fi_call") { onEntrada(e.copy(call = true)) }
                    opcion(!e.call, R.string.fi_put, "fi_put") { onEntrada(e.copy(call = false)) }
                    opcion(!e.americana, R.string.fi_europea, "fi_europea") { onEntrada(e.copy(americana = false)) }
                    opcion(e.americana, R.string.fi_americana, "fi_americana") { onEntrada(e.copy(americana = true)) }
                }
                else -> Unit
            }
        },
        resultado = {
            Resultado(estado.salida, guardar)

        },
    )
}

@Composable
private fun textoDelError(e: SalidaFinanzas.ErrorEntrada): String {
    val motivo = when (val m = e.motivo) {
        Motivo.Falta -> stringResource(R.string.rz_falta)
        Motivo.NoEsNumero -> stringResource(R.string.rz_no_numero)
        Motivo.NoEsEntero -> stringResource(R.string.rz_no_entero)
        is Motivo.Texto -> m.mensaje
    }
    return stringResource(R.string.rz_error_campo, stringResource(e.campo.nombre), motivo)
}

/** Una línea «etiqueta: valor» seleccionable. */
@Composable
private fun Linea(texto: String, etiqueta: String) {
    SelectionContainer(Modifier.fillMaxWidth()) { Text(texto, style = EstiloNumerico, modifier = Modifier.testTag(etiqueta)) }
}

@Composable
private fun Resultado(s: SalidaFinanzas, guardar: AccionGuardar?) {
    when (s) {
        SalidaFinanzas.Nada, is SalidaFinanzas.ErrorEntrada -> return
        is SalidaFinanzas.Interrumpido -> SeccionResultado(stringResource(R.string.res_no_termino)) { Text(s.mensaje, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("fi_interrumpido")) }
        is SalidaFinanzas.Prestamo -> Prestamo(s)
        is SalidaFinanzas.Tipos -> SeccionResultado(stringResource(R.string.fi_resultado)) {
            Linea(stringResource(R.string.fi_linea_tin, FormatoFinanzas.porcentaje(s.tin)), "fi_tin")
            Linea(stringResource(R.string.fi_linea_tae, FormatoFinanzas.porcentaje(s.tae)), "fi_tae")
            Linea(stringResource(R.string.fi_linea_periodo, FormatoFinanzas.porcentaje(s.i), s.periodos), "fi_tipo_periodo")
            Linea(stringResource(R.string.fi_linea_continuo, FormatoFinanzas.porcentaje(s.continuo)), "fi_continuo")
        }
        is SalidaFinanzas.Capital -> SeccionResultado(stringResource(R.string.fi_resultado)) {
            Linea(stringResource(R.string.fi_linea_simple, FormatoFinanzas.euros(s.simple)), "fi_simple")
            Linea(stringResource(R.string.fi_linea_compuesta, FormatoFinanzas.euros(s.compuesta)), "fi_compuesta")
            Linea(stringResource(R.string.fi_linea_continua, FormatoFinanzas.euros(s.continua)), "fi_continua")
        }
        is SalidaFinanzas.Renta -> SeccionResultado(stringResource(R.string.fi_resultado)) {
            Linea(stringResource(R.string.fi_linea_actual, FormatoFinanzas.euros(s.actual)), "fi_valor_actual")
            Linea(stringResource(R.string.fi_linea_final, FormatoFinanzas.euros(s.final)), "fi_valor_final")
        }
        is SalidaFinanzas.VanTir -> VanTir(s)
        is SalidaFinanzas.Opciones -> OpcionesResultado(s)
        is SalidaFinanzas.Bono -> SeccionResultado(stringResource(R.string.fi_resultado)) {
            Linea(stringResource(R.string.fi_linea_precio, FormatoFinanzas.euros(s.precio)), "fi_precio_resultado")
            Linea(stringResource(R.string.fi_linea_rendimiento, FormatoFinanzas.porcentaje(s.rendimiento)), "fi_rendimiento_resultado")
            Linea(stringResource(R.string.fi_linea_macaulay, FormatoFinanzas.numero(s.macaulay)), "fi_macaulay")
            Linea(stringResource(R.string.fi_linea_modificada, FormatoFinanzas.numero(s.modificada)), "fi_modificada")
            Linea(stringResource(R.string.fi_linea_convexidad, FormatoFinanzas.numero(s.convexidad)), "fi_convexidad")
        }
    }
    // rft 3: las mismas acciones que los demás módulos (Guardar, Copiar, Informe PDF y CSV); el préstamo, con su informe y su cuadro
    if (s !is SalidaFinanzas.Interrumpido) resumenDe(s)?.let { r ->
        val recursos = LocalResources.current
        val informe: (() -> es.rafael.calcnumerica.nativa.informes.ModeloInforme)? =
            (s as? SalidaFinanzas.Prestamo)?.let { pr -> { InformeFinanzas.modelo(pr, TextosInforme.deRecursos(recursos), fechaInforme()) } }
        AccionesResultado(r, "_fi", guardar, InterpreteFinanzas.comoValor(s), informe)
    }
}

/** rft 3: el resultado de Finanzas como datos, para Copiar, el informe PDF y el CSV (el cuadro de amortización). */
@Composable
private fun resumenDe(s: SalidaFinanzas): ResumenResultado? {
    val titulo = stringResource(R.string.mod_finanzas)
    val res = stringResource(R.string.fi_resultado)
    fun n(x: Double, p: Int = 6) = "%.${p}g".formatearRaiz(x).replace('.', ',')
    val lineas: List<String> = when (s) {
        is SalidaFinanzas.Prestamo -> listOfNotNull(
            stringResource(R.string.fi_linea_cuota, FormatoFinanzas.euros(s.cuadro.filas.first().cuota)),
            if (s.cuadro.sistema == SistemaAmortizacion.FRANCES) stringResource(R.string.fi_linea_cuota_exacta, FormatoFinanzas.importe(s.cuotaExacta)) else null,
            stringResource(R.string.fi_linea_ultima, FormatoFinanzas.euros(s.cuadro.filas.last().cuota)),
            stringResource(R.string.fi_linea_tin, FormatoFinanzas.porcentaje(s.tin)),
            stringResource(R.string.fi_linea_tae, FormatoFinanzas.porcentaje(s.tae)),
            stringResource(R.string.fi_linea_intereses, FormatoFinanzas.euros(s.cuadro.totalIntereses)),
            stringResource(R.string.fi_linea_pagado, FormatoFinanzas.euros(s.cuadro.totalCuotas)),
        )
        is SalidaFinanzas.Tipos -> listOf(
            stringResource(R.string.fi_linea_tin, FormatoFinanzas.porcentaje(s.tin)), stringResource(R.string.fi_linea_tae, FormatoFinanzas.porcentaje(s.tae)),
            stringResource(R.string.fi_linea_periodo, FormatoFinanzas.porcentaje(s.i), s.periodos), stringResource(R.string.fi_linea_continuo, FormatoFinanzas.porcentaje(s.continuo)),
        )
        is SalidaFinanzas.Capital -> listOf(
            stringResource(R.string.fi_linea_simple, FormatoFinanzas.euros(s.simple)), stringResource(R.string.fi_linea_compuesta, FormatoFinanzas.euros(s.compuesta)),
            stringResource(R.string.fi_linea_continua, FormatoFinanzas.euros(s.continua)),
        )
        is SalidaFinanzas.Renta -> listOf(stringResource(R.string.fi_linea_actual, FormatoFinanzas.euros(s.actual)), stringResource(R.string.fi_linea_final, FormatoFinanzas.euros(s.final)))
        is SalidaFinanzas.VanTir -> listOf(stringResource(R.string.fi_linea_van, FormatoFinanzas.porcentaje(s.tasa), FormatoFinanzas.euros(s.van))) +
            s.tir.tirs.mapIndexed { k, r -> stringResource(R.string.fi_linea_tir, k + 1, FormatoFinanzas.porcentaje(r), FormatoFinanzas.importe(s.tir.vanEnTir[k])) }
        is SalidaFinanzas.Opciones -> {
            val v = s.v
            listOfNotNull(
                stringResource(R.string.fi_linea_opcion_precio, n(v.precio, 8)), stringResource(R.string.fi_linea_opcion_bs, n(v.blackScholes, 10)),
                stringResource(R.string.fi_linea_opcion_arbol, v.pasos, n(v.arbol, 10)),
                v.monteCarlo?.let { mc -> stringResource(R.string.fi_linea_opcion_mc, n(mc, 8), n(1.959963984540054 * (v.errorMonteCarlo ?: 0.0), 3)) },
                stringResource(R.string.fi_linea_opcion_griegas, n(v.griegas.delta, 5), n(v.griegas.gamma, 5), n(v.griegas.vega, 5), n(v.griegas.theta, 5), n(v.griegas.rho, 5)),
                v.volatilidadImplicita?.let { stringResource(R.string.fi_linea_opcion_vi, FormatoFinanzas.porcentaje(it)) },
            )
        }
        is SalidaFinanzas.Bono -> listOf(
            stringResource(R.string.fi_linea_precio, FormatoFinanzas.euros(s.precio)), stringResource(R.string.fi_linea_rendimiento, FormatoFinanzas.porcentaje(s.rendimiento)),
            stringResource(R.string.fi_linea_macaulay, FormatoFinanzas.numero(s.macaulay)), stringResource(R.string.fi_linea_modificada, FormatoFinanzas.numero(s.modificada)),
            stringResource(R.string.fi_linea_convexidad, FormatoFinanzas.numero(s.convexidad)),
        )
        else -> return null
    }
    // cada línea ya dice «nombre: valor»; se separan para Copiar y el informe
    val pares = lineas.map { l -> if (": " in l) l.substringBefore(": ") to l.substringAfter(": ") else res to l }
    val tablas = (s as? SalidaFinanzas.Prestamo)?.let { pr ->
        listOf(
            TablaResumen(
                stringResource(R.string.fi_cuadro_n, pr.cuadro.filas.size),
                listOf(R.string.fi_col_periodo, R.string.fi_col_cuota, R.string.fi_col_interes, R.string.fi_col_amortizacion, R.string.fi_col_pendiente).map { stringResource(it) },
                pr.cuadro.filas.map { f -> listOf<Any?>(f.periodo, f.cuota.toDouble(), f.interes.toDouble(), f.amortizacion.toDouble(), f.pendiente.toDouble()) },
                columnasCsv = listOf("periodo", "cuota", "interes", "amortizacion", "pendiente"),
            ),
        )
    }.orEmpty()
    val graficas = listOfNotNull(
        (s as? SalidaFinanzas.Prestamo)?.let { stringResource(R.string.fi_grafica) to it.escena },
        (s as? SalidaFinanzas.Opciones)?.let { stringResource(R.string.fi_grafica_convergencia) to it.escena },
    )
    return ResumenResultado(titulo, lineas = pares, tablas = tablas, graficas = graficas)
}

/** Fase 26P: el precio por los tres métodos, las griegas, la volatilidad implícita, los avisos y la convergencia del árbol. */
@Composable
private fun OpcionesResultado(s: SalidaFinanzas.Opciones) {
    val v = s.v
    fun n(x: Double, p: Int = 6) = "%.${p}g".formatearRaiz(x).replace('.', ',')
    SeccionResultado(stringResource(R.string.fi_resultado)) {
        Linea(stringResource(R.string.fi_linea_opcion_precio, n(v.precio, 8)), "fi_opcion_precio")
        Linea(stringResource(R.string.fi_linea_opcion_bs, n(v.blackScholes, 10)), "fi_opcion_bs")
        Linea(stringResource(R.string.fi_linea_opcion_arbol, v.pasos, n(v.arbol, 10)), "fi_opcion_arbol")
        v.monteCarlo?.let { mc -> Linea(stringResource(R.string.fi_linea_opcion_mc, n(mc, 8), n(1.959963984540054 * (v.errorMonteCarlo ?: 0.0), 3)), "fi_opcion_mc") }
        Linea(stringResource(R.string.fi_linea_opcion_griegas, n(v.griegas.delta, 5), n(v.griegas.gamma, 5), n(v.griegas.vega, 5), n(v.griegas.theta, 5), n(v.griegas.rho, 5)), "fi_opcion_griegas")
        v.volatilidadImplicita?.let { Linea(stringResource(R.string.fi_linea_opcion_vi, FormatoFinanzas.porcentaje(it)), "fi_opcion_vi") }
        for (a in s.avisos) Text(a, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    // corrección tras la 30E: las gráficas con el aspecto del carrusel común, como en los demás módulos
    CarruselGraficas(listOf(GraficaResultado(stringResource(R.string.fi_grafica_convergencia), "fi_grafica_convergencia") { alto ->
        es.rafael.calcnumerica.nativa.ui.graficos.LinePlot(s.escena, stringResource(R.string.rz_grafica_descripcion, stringResource(R.string.fi_grafica_convergencia)), Modifier.testTag("fi_grafica_convergencia"), alto = alto)
    }), "_fi")
}

@Composable
private fun VanTir(s: SalidaFinanzas.VanTir) {
    SeccionResultado(stringResource(R.string.fi_resultado)) {
        Linea(stringResource(R.string.fi_linea_van, FormatoFinanzas.porcentaje(s.tasa), FormatoFinanzas.euros(s.van)), "fi_van")
        Text(stringResource(R.string.fi_descartes, s.tir.cotaDescartes), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("fi_descartes"))
        if (s.tir.tirs.isEmpty()) {
            Text(stringResource(if (s.tir.cotaDescartes == 0) R.string.fi_sin_tir_signos else R.string.fi_sin_tir), color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("fi_sin_tir"))
        } else {
            for ((k, r) in s.tir.tirs.withIndex()) {
                Linea(stringResource(R.string.fi_linea_tir, k + 1, FormatoFinanzas.porcentaje(r), FormatoFinanzas.importe(s.tir.vanEnTir[k])), "fi_tir_$k")
            }
            if (s.tir.tirs.size > 1) Text(stringResource(R.string.fi_varias_tir), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("fi_varias_tir"))
        }
    }
}

@Composable
private fun Prestamo(p: SalidaFinanzas.Prestamo) {
    val c = p.cuadro
    SeccionResultado(stringResource(R.string.fi_resultado)) {
        Linea(stringResource(R.string.fi_linea_cuota, FormatoFinanzas.euros(c.filas.first().cuota)), "fi_cuota")
        if (c.sistema == SistemaAmortizacion.FRANCES) Linea(stringResource(R.string.fi_linea_cuota_exacta, FormatoFinanzas.importe(p.cuotaExacta)), "fi_cuota_exacta")
        Linea(stringResource(R.string.fi_linea_ultima, FormatoFinanzas.euros(c.filas.last().cuota)), "fi_ultima")
        Linea(stringResource(R.string.fi_linea_tin, FormatoFinanzas.porcentaje(p.tin)), "fi_tin")
        Linea(stringResource(R.string.fi_linea_tae, FormatoFinanzas.porcentaje(p.tae)), "fi_tae")
        Linea(stringResource(R.string.fi_linea_intereses, FormatoFinanzas.euros(c.totalIntereses)), "fi_intereses")
        Linea(stringResource(R.string.fi_linea_pagado, FormatoFinanzas.euros(c.totalCuotas)), "fi_pagado")
        Text(stringResource(R.string.fi_nota_tae), style = MaterialTheme.typography.bodySmall)
    }
    CarruselGraficas(listOf(GraficaResultado(stringResource(R.string.fi_grafica), "fi_grafica") { alto ->
        LinePlot(p.escena, stringResource(R.string.rz_grafica_descripcion, stringResource(R.string.fi_grafica)), Modifier.testTag("fi_grafica"), alto = alto)
    }), "_fi")
    SeccionResultado(stringResource(R.string.fi_cuadro_n, c.filas.size)) {
        var todas by rememberSaveable { mutableStateOf(false) }
        val visibles = if (todas || c.filas.size <= 120) c.filas else c.filas.take(60) + c.filas.takeLast(12)
        Column(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).testTag("fi_tabla")) {
            Row(Modifier.background(MaterialTheme.colorScheme.surfaceVariant)) {
                for (t in listOf(R.string.fi_col_periodo, R.string.fi_col_cuota, R.string.fi_col_interes, R.string.fi_col_amortizacion, R.string.fi_col_pendiente)) {
                    Celda(stringResource(t), if (t == R.string.fi_col_periodo) 44 else 104, true)
                }
            }
            for ((k, f) in visibles.withIndex()) {
                if (k == 60 && !todas && c.filas.size > 120) Row { Celda(stringResource(R.string.fi_omitidas), 44, false) }
                Row(Modifier.divisorDeFila().testTag("fi_fila_${f.periodo}")) {
                    Celda(f.periodo.toString(), 44, false)
                    for (v in listOf(f.cuota, f.interes, f.amortizacion, f.pendiente)) Celda(FormatoFinanzas.importe(v), 104, false)
                }
            }
        }
        if (c.filas.size > 120) TextButton(onClick = { todas = !todas }, modifier = Modifier.testTag("fi_ver_todas")) { Text(stringResource(if (todas) R.string.fi_ver_menos else R.string.fi_ver_todas)) }
        // rft 3: CSV e informe, en la franja de acciones común, tras el resultado
    }
}

@Composable
private fun Celda(texto: String, ancho: Int, negrita: Boolean) {
    Text(
        texto, style = EstiloNumerico.copy(fontSize = 11.sp, fontWeight = if (negrita) FontWeight.Bold else FontWeight.Normal), maxLines = 1,
        modifier = Modifier.width(ancho.dp).padding(horizontal = 4.dp, vertical = 2.dp),
    )
}
