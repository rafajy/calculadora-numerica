package es.rafael.calcnumerica.nativa.ui.derivadas

import es.rafael.calcnumerica.nativa.ui.componentes.resumenDe
import es.rafael.calcnumerica.nativa.ui.componentes.GraficaResultado
import es.rafael.calcnumerica.nativa.ui.componentes.ResultadoModulo
import es.rafael.calcnumerica.nativa.ui.componentes.EjemploUi
import es.rafael.calcnumerica.nativa.ui.componentes.PantallaModulo
import es.rafael.calcnumerica.nativa.ui.componentes.BotonAbrirEn
import es.rafael.calcnumerica.nativa.sesion.DestinoApertura
import es.rafael.calcnumerica.nativa.sesion.Apertura
import es.rafael.calcnumerica.nativa.ui.componentes.EnlaceFicha
import es.rafael.calcnumerica.nativa.ui.componentes.SeccionResultado
import es.rafael.calcnumerica.nativa.ui.componentes.CabeceraModulo
import es.rafael.calcnumerica.nativa.ui.componentes.OpcionesPlegables
import es.rafael.calcnumerica.nativa.ui.componentes.ParteFormulario
import es.rafael.calcnumerica.nativa.ui.componentes.TituloParte
import es.rafael.calcnumerica.nativa.ui.componentes.resumenOpciones
import es.rafael.calcnumerica.nativa.ui.Formularios
import es.rafael.calcnumerica.nativa.ui.RecordarFormulario
import es.rafael.calcnumerica.nativa.ui.delNivel
import es.rafael.calcnumerica.nativa.ui.paraInforme
import es.rafael.calcnumerica.nativa.ui.componentes.textosRecursos
import es.rafael.calcnumerica.nativa.informes.DatosInforme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.ParametroId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Traza
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.deriv.Esquema
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.ui.componentes.AccionGuardar
import es.rafael.calcnumerica.nativa.ui.componentes.CampoTexto
import es.rafael.calcnumerica.nativa.ui.componentes.ResultadoCard
import es.rafael.calcnumerica.nativa.ui.componentes.TablaTraza
import es.rafael.calcnumerica.nativa.ui.graficos.LinePlot
import es.rafael.calcnumerica.nativa.ui.nombreRes
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
import es.rafael.calcnumerica.nativa.ui.viewModelConSesion

/** Módulo Derivadas (SPEC §5). */
@Composable
fun DerivadasScreen(onVolver: () -> Unit, viewModel: DerivadasViewModel = viewModelConSesion { DerivadasViewModel(it) }) {
    val estado by viewModel.estado.collectAsState()
    RecordarFormulario(estado.entrada, Formularios.DERIVADAS, viewModel, viewModel::cambiar) // vuelve tras un cierre de la app en segundo plano
    androidx.compose.runtime.LaunchedEffect(Unit) { viewModel.recibirMetodo() } // fase 29B: el método elegido en la búsqueda
    DerivadasContenido(
        estado = estado,
        onEntrada = viewModel::cambiar,
        onCalcular = viewModel::calcular,
        onCancelar = viewModel::cancelar,
        onEjemplo = viewModel::ejemploActual,
        guardar = AccionGuardar(viewModel::nombreSugerido, viewModel::guardarComoVariable),
        onVolver = onVolver,
        onGuardarFuncion = viewModel::guardarComoFuncion,
        vistaPrevia = viewModel::preparaVista,
        onEjemploDe = { viewModel.ejemplo(it) },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DerivadasContenido(
    estado: EstadoDeriv,
    onEntrada: (EntradaDeriv) -> Unit,
    onCalcular: () -> Unit,
    onCancelar: () -> Unit,
    onEjemplo: () -> Unit,
    guardar: AccionGuardar?,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier,
    /** Fase 22C: guardar la derivada simbólica como función de la sesión. */
    onGuardarFuncion: ((String, (es.rafael.calcnumerica.core.common.ErrorNumerico?) -> Unit) -> Unit)? = null,
    /** Fase 29D: los ejemplos con nombre. */
    onEjemploDe: (EjemploDerivadasNombrado) -> Unit = {},
    /** Fase 30D: prepara la minigráfica de f de unos datos (`null`: sin minigráfica). */
    vistaPrevia: ((EntradaDeriv) -> (() -> es.rafael.calcnumerica.core.plot.PlotScene)?)? = null,
) {
    val e = estado.entrada
    val usa = e.metodo.parametros
    val datos = e.metodo == MetodoId.DERIV_DATOS
    val error = estado.salida as? SalidaDeriv.ErrorEntrada
    @Composable
    fun campo(etiqueta: Int, valor: String, tag: String, culpable: CampoDeriv, mod: Modifier = Modifier, habilitado: Boolean = true, motivoNo: Int? = null, ayuda: Int? = null, alCambiar: (String) -> Unit) {
        CampoTexto(
            etiqueta = stringResource(etiqueta), valor = valor, etiquetaTest = tag, modifier = mod, habilitado = habilitado, motivoNo = motivoNo?.let { stringResource(it) },
            mensajeError = error?.takeIf { it.campo == culpable }?.let { textoDelError(it) }, etiquetaError = "dv_error_entrada", ayuda = ayuda?.let { stringResource(it) }, alCambiar = alCambiar,
        )
    }
    PantallaModulo(
        titulo = stringResource(R.string.dv_titulo), etiquetaPantalla = "pantalla_derivadas", prefijo = "dv", textoCalcular = stringResource(R.string.dv_calcular),
        onVolver = onVolver, onCalcular = onCalcular, calculando = estado.enCurso, onCancelar = onCancelar,
        resumen = resumenDe(if (datos) e.tabla else e.funcion, e.punto.takeIf { !datos }?.let { "x₀ = $it" }, stringResource(e.metodo.nombreRes())), claveResultado = (estado.salida as? SalidaDeriv.Terminada)?.takeIf { it.resultado is Resultado.Exito },
        modifier = modifier, abrirFormulario = error != null,
        ejemplos = listOf(EjemploUi(stringResource(R.string.pm_ej_actual), "dv_ejemplo", stringResource(R.string.pm_ej_actual_qm)) { onEjemplo() }) + EjemploDerivadasNombrado.entries.map { ej -> EjemploUi(stringResource(ej.nombre), "dv_ej_${ej.name.lowercase()}", stringResource(ej.queMuestra)) { onEjemploDe(ej) } },
        formulario = {
            TituloParte(ParteFormulario.PROBLEMA)
            if (datos) {
                campo(R.string.dv_tabla, e.tabla, "dv_tabla", CampoDeriv.TABLA) { onEntrada(e.copy(tabla = it)) }
            } else {
                campo(if (e.metodo == MetodoId.DERIV_JACOBIANO) R.string.dv_funcion_jacobiano else R.string.dv_funcion, e.funcion, "dv_funcion", CampoDeriv.FUNCION, ayuda = R.string.dv_funcion_ayuda) { onEntrada(e.copy(funcion = it)) }
                campo(R.string.dv_variables, e.variables, "dv_variables", CampoDeriv.VARIABLES) { onEntrada(e.copy(variables = it)) }
                campo(R.string.dv_punto, e.punto, "dv_punto", CampoDeriv.PUNTO) { onEntrada(e.copy(punto = it)) }
                if (vistaPrevia != null) es.rafael.calcnumerica.nativa.ui.componentes.MiniGrafica(stringResource(R.string.dv_minigrafica), "dv_minigrafica", e.funcion, e.variables, e.punto, e.metodo) { vistaPrevia(e) }
            }
            TituloParte(ParteFormulario.METODO)
            SelectorMetodo(e.metodo) { onEntrada(e.copy(metodo = it)) }
            EnlaceFicha(e.metodo)
            Text(stringResource(ayudaDe(e.metodo)), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("dv_ayuda"))
            if (datos) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    campo(R.string.dv_orden, e.orden, "dv_orden", CampoDeriv.ORDEN, Modifier.weight(1f)) { onEntrada(e.copy(orden = it)) }
                    campo(R.string.dv_grado, e.grado, "dv_grado", CampoDeriv.GRADO, Modifier.weight(1f)) { onEntrada(e.copy(grado = it)) }
                }
                campo(R.string.dv_ventana, e.ventana, "dv_ventana", CampoDeriv.VENTANA) { onEntrada(e.copy(ventana = it)) }
            } else {
                campo(R.string.dv_respecto, e.respecto, "dv_respecto", CampoDeriv.RESPECTO, habilitado = ParametroId.VARIABLE_PARCIAL in usa, motivoNo = R.string.dv_no_respecto) { onEntrada(e.copy(respecto = it)) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    campo(R.string.dv_orden, e.orden, "dv_orden", CampoDeriv.ORDEN, Modifier.weight(1f), habilitado = ParametroId.ORDEN_DERIVADA in usa, motivoNo = R.string.dv_no_orden) { onEntrada(e.copy(orden = it)) }
                    campo(R.string.dv_precision, e.precision, "dv_precision", CampoDeriv.PRECISION, Modifier.weight(1f), habilitado = ParametroId.ORDEN_PRECISION in usa, motivoNo = R.string.dv_no_precision) { onEntrada(e.copy(precision = it)) }
                }
                // fase 30D: sin uso, plegado en «Otros datos», como los campos que no se usan
                if (ParametroId.ESQUEMA_DIFERENCIAS in usa) SelectorEsquema(e.esquema, habilitado = true) { onEntrada(e.copy(esquema = it)) }
                else es.rafael.calcnumerica.nativa.ui.componentes.DatoSinUsoEnFormulario(stringResource(R.string.dv_esquema), "dv_esquema", stringResource(R.string.dv_no_esquema))
                campo(R.string.dv_h, e.h, "dv_h", CampoDeriv.H, habilitado = ParametroId.PASO_H in usa, motivoNo = R.string.dv_no_h) { onEntrada(e.copy(h = it)) }
                val niveles = ParametroId.NIVELES_RICHARDSON in usa
                OpcionesPlegables(
                    if (niveles) resumenOpciones(stringResource(R.string.dv_niveles) to e.niveles) else stringResource(R.string.form_sin_opciones),
                    abrir = error?.campo == CampoDeriv.NIVELES,
                ) {
                    campo(R.string.dv_niveles, e.niveles, "dv_niveles", CampoDeriv.NIVELES, habilitado = niveles, motivoNo = R.string.dv_no_niveles) { onEntrada(e.copy(niveles = it)) }
                }
            }
        },
        resultado = {
            (estado.salida as? SalidaDeriv.Terminada)?.let { Resultados(it, guardar, onGuardarFuncion) }

        },
    )
}

private fun ayudaDe(m: MetodoId): Int = when (m) {
    MetodoId.DERIV_DIFERENCIAS -> R.string.dv_ayuda_diferencias
    MetodoId.DERIV_RICHARDSON -> R.string.dv_ayuda_richardson
    MetodoId.DERIV_PASO_COMPLEJO -> R.string.dv_ayuda_paso_complejo
    MetodoId.DERIV_BARRIDO_H -> R.string.dv_ayuda_barrido
    MetodoId.DERIV_ESQUINAS -> R.string.dv_ayuda_esquinas
    MetodoId.DERIV_DATOS -> R.string.dv_ayuda_datos
    MetodoId.DERIV_JACOBIANO -> R.string.dv_ayuda_jacobiano
    MetodoId.DERIV_SIMBOLICA -> R.string.dv_ayuda_simbolica
    else -> R.string.dv_ayuda_hessiana
}

@Composable
private fun textoDelError(e: SalidaDeriv.ErrorEntrada): String {
    val motivo = when (val m = e.motivo) {
        Motivo.Falta -> stringResource(R.string.rz_falta)
        Motivo.NoEsNumero -> stringResource(R.string.rz_no_numero)
        Motivo.NoEsEntero -> stringResource(R.string.rz_no_entero)
        is Motivo.Texto -> m.mensaje
    }
    return stringResource(R.string.rz_error_campo, stringResource(e.campo.nombre), motivo)
}

@Composable
private fun Resultados(s: SalidaDeriv.Terminada, guardar: AccionGuardar?, onGuardarFuncion: ((String, (es.rafael.calcnumerica.core.common.ErrorNumerico?) -> Unit) -> Unit)?) {
    val informe = DatosInforme(R.string.mod_derivadas, s.entrada?.paraInforme(textosRecursos()).orEmpty(), s.graficos.map { it.titulo to it.escena })
    val exito = s.resultado as? Resultado.Exito<*>
    val valor = exito?.valor
    // fase 22C: la derivada exacta escrita, sus condiciones y «Guardar como función»
    (valor as? es.rafael.calcnumerica.core.symbolic.DerivadaSimbolica)?.let { d ->
        SeccionResultado(stringResource(R.string.dv_formula_exacta)) {
            androidx.compose.foundation.text.selection.SelectionContainer {
                Text(d.texto, style = es.rafael.calcnumerica.nativa.ui.theme.EstiloNumerico, modifier = Modifier.testTag("dv_formula"))
            }
            Text(
                if (d.condiciones.isEmpty()) stringResource(R.string.dv_sin_condiciones) else stringResource(R.string.sp_condiciones, d.condiciones.joinToString("; ")),
                style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("dv_condiciones"),
            )
            if (onGuardarFuncion != null) {
                var abierto by remember { mutableStateOf(false) }
                OutlinedButton(onClick = { abierto = true }, modifier = Modifier.fillMaxWidth().testTag("dv_guardar_funcion")) { Text(stringResource(R.string.sp_guardar_funcion)) }
                if (abierto) es.rafael.calcnumerica.nativa.ui.componentes.DialogoGuardarVariable("df", { nombre, fin -> onGuardarFuncion(nombre, fin) }, { abierto = false })
            }
        }
    }
    ResultadoModulo(s.resultado, s.duracionMs, sufijo = "_dv", guardar = guardar, informe = informe, graficas = s.graficos.map { g -> GraficaResultado(stringResource(g.titulo), g.etiqueta) { alto -> LinePlot(g.escena, stringResource(R.string.rz_grafica_descripcion, stringResource(g.titulo)), Modifier.testTag(g.etiqueta), alto = alto) } }, hayDetalles = true, acciones = {
            // fase 28G: f a Gráficos (solo las de una variable, x)
            s.entrada?.takeIf { it.funcion.isNotBlank() && it.variables.trim() in setOf("", "x") }?.let { en ->
                BotonAbrirEn(Apertura.Funcion(en.funcion), listOf(DestinoApertura.GRAFICOS), sufijo = "_dv", compacto = true)
            }
        }) {
        when {
            // el barrido y el tablero de Richardson vienen como traza
            s.metodo == MetodoId.DERIV_BARRIDO_H || s.metodo == MetodoId.DERIV_RICHARDSON -> s.resultado.traza?.takeIf { it.filas.isNotEmpty() }?.let {
                SeccionResultado(stringResource(if (s.metodo == MetodoId.DERIV_BARRIDO_H) R.string.dv_tabla_barrido else R.string.dv_tabla_richardson)) {
                    TablaTraza(it, primeraEntera = s.metodo == MetodoId.DERIV_RICHARDSON, maxFilas = 60)
                }
            }
            valor is Valor.Tabla -> {
                SeccionResultado(stringResource(R.string.dv_tabla_datos)) {
                    TablaTraza(Traza(valor.columnas, List(valor.numFilas) { valor.fila(it) }), primeraEntera = false)
                }
            }
            valor is Valor.Matriz -> {
                SeccionResultado(stringResource(R.string.dv_tabla_matriz)) {
                    val columnas = if (s.variables.size == valor.columnas) s.variables.map { "∂/∂$it" } else List(valor.columnas) { "c${it + 1}" }
                    TablaTraza(Traza(columnas, List(valor.filas) { i -> DoubleArray(valor.columnas) { j -> valor[i, j] } }), primeraEntera = false)
                }
            }
        }
    }
}

@Composable
private fun SelectorMetodo(metodo: MetodoId, onElegir: (MetodoId) -> Unit) {
    var abierto by remember { mutableStateOf(false) }
    Column {
        OutlinedButton(onClick = { abierto = true }, modifier = Modifier.fillMaxWidth().testTag("dv_metodo")) { Text(stringResource(metodo.nombreRes()) + "  ▾", maxLines = 1) }
        DropdownMenu(expanded = abierto, onDismissRequest = { abierto = false }) {
            for (m in METODOS_DERIVACION.delNivel()) {
                DropdownMenuItem(text = { Text(stringResource(m.nombreRes())) }, onClick = { abierto = false; onElegir(m) }, modifier = Modifier.testTag("dv_metodo_${m.name.lowercase()}"))
            }
        }
    }
}

@Composable
private fun SelectorEsquema(esquema: Esquema, habilitado: Boolean, onElegir: (Esquema) -> Unit) {
    var abierto by remember { mutableStateOf(false) }
    fun nombre(e: Esquema) = when (e) { Esquema.PROGRESIVA -> R.string.dv_esquema_progresiva; Esquema.REGRESIVA -> R.string.dv_esquema_regresiva; Esquema.CENTRADA -> R.string.dv_esquema_centrada }
    Column {
        Text(stringResource(R.string.dv_esquema), style = MaterialTheme.typography.labelMedium)
        OutlinedButton(onClick = { abierto = true }, enabled = habilitado, modifier = Modifier.fillMaxWidth().testTag("dv_esquema")) { Text(stringResource(nombre(esquema)) + "  ▾", maxLines = 1) }
        DropdownMenu(expanded = abierto, onDismissRequest = { abierto = false }) {
            for (x in Esquema.entries) {
                DropdownMenuItem(text = { Text(stringResource(nombre(x))) }, onClick = { abierto = false; onElegir(x) }, modifier = Modifier.testTag("dv_esquema_${x.name.lowercase()}"))
            }
        }
    }
}
