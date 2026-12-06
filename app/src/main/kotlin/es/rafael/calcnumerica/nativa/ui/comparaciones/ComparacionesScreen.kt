package es.rafael.calcnumerica.nativa.ui.comparaciones

import es.rafael.calcnumerica.nativa.ui.componentes.resumenDe
import es.rafael.calcnumerica.nativa.ui.componentes.siUsa
import es.rafael.calcnumerica.nativa.ui.componentes.GraficaResultado
import es.rafael.calcnumerica.nativa.ui.componentes.ResultadoModulo
import es.rafael.calcnumerica.nativa.ui.componentes.EjemploUi
import es.rafael.calcnumerica.nativa.ui.componentes.PantallaModulo
import es.rafael.calcnumerica.nativa.ui.componentes.SeccionResultado
import es.rafael.calcnumerica.nativa.ui.componentes.CabeceraModulo
import es.rafael.calcnumerica.nativa.ui.Formularios
import es.rafael.calcnumerica.nativa.ui.RecordarFormulario
import es.rafael.calcnumerica.core.common.Nivel
import es.rafael.calcnumerica.nativa.ui.conNivel
import es.rafael.calcnumerica.nativa.ui.delNivel
import es.rafael.calcnumerica.nativa.ui.paraInforme
import es.rafael.calcnumerica.nativa.ui.componentes.textosRecursos
import es.rafael.calcnumerica.nativa.informes.DatosInforme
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import es.rafael.calcnumerica.core.common.ComparacionMetodos
import es.rafael.calcnumerica.core.common.EstudioConvergencia
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Sensibilidad
import es.rafael.calcnumerica.core.ode.ComparativaEdo
import es.rafael.calcnumerica.core.plot.GraficosLaboratorio
import es.rafael.calcnumerica.core.roots.ComparacionRaices
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.ui.componentes.AccionGuardar
import es.rafael.calcnumerica.nativa.ui.componentes.CampoTexto
import es.rafael.calcnumerica.nativa.ui.componentes.ResultadoCard
import es.rafael.calcnumerica.nativa.ui.componentes.TablaComparacion
import es.rafael.calcnumerica.nativa.ui.componentes.TablaTraza
import es.rafael.calcnumerica.nativa.ui.graficos.LinePlot
import es.rafael.calcnumerica.nativa.ui.nombreRes
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
import es.rafael.calcnumerica.nativa.ui.viewModelConSesion

/** Comparaciones, sensibilidad y laboratorio de convergencia (SPEC §15), unificados para raíces, derivadas, integrales y EDO. */
@Composable
fun ComparacionesScreen(onVolver: () -> Unit, viewModel: ComparacionesViewModel = viewModelConSesion { ComparacionesViewModel(it) }) {
    val estado by viewModel.estado.collectAsState()
    RecordarFormulario(estado.entrada, Formularios.COMPARACIONES, viewModel, viewModel::cambiar) // vuelve tras un cierre de la app en segundo plano
    ComparacionesContenido(
        estado = estado,
        onEntrada = viewModel::cambiar,
        onElegir = { h, a -> viewModel.elegir(h, a) },
        onEjemplo = viewModel::ejemploActual,
        onCalcular = viewModel::calcular,
        onCancelar = viewModel::cancelar,
        guardar = AccionGuardar(viewModel::nombreSugerido, viewModel::guardarComoVariable),
        onVolver = onVolver,
        onEjemploDe = { viewModel.ejemplo(it) },
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ComparacionesContenido(
    estado: EstadoCmp,
    onEntrada: (EntradaCmp) -> Unit,
    onElegir: (Herramienta, AreaCmp) -> Unit,
    onEjemplo: () -> Unit,
    onCalcular: () -> Unit,
    onCancelar: () -> Unit,
    guardar: AccionGuardar?,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier,
    /** Fase 29D: los ejemplos con nombre. */
    onEjemploDe: (EjemploComparacionesNombrado) -> Unit = {},
) {
    val e = estado.entrada
    val error = estado.salida as? SalidaCmp.ErrorEntrada

    @Composable
    fun campo(culpable: CampoCmp, valor: String, mod: Modifier = Modifier, etiqueta: Int = culpable.nombre, ayuda: String? = null, alCambiar: (String) -> Unit) {
        CampoTexto(
            etiqueta = stringResource(etiqueta), valor = valor, etiquetaTest = "cp_${culpable.name.lowercase()}", modifier = mod, ayuda = ayuda,
            mensajeError = error?.takeIf { it.campo == culpable }?.let { textoDelError(it) }, etiquetaError = "cp_error_entrada",
            prima = culpable == CampoCmp.ECUACION, alCambiar = alCambiar, // fase 18C: la tecla ′ en la ecuación de la EDO
        )
    }
    PantallaModulo(
        titulo = stringResource(R.string.cp_titulo), etiquetaPantalla = "pantalla_comparaciones", prefijo = "cp", textoCalcular = stringResource(R.string.cp_calcular),
        onVolver = onVolver, onCalcular = onCalcular, calculando = estado.enCurso, onCancelar = onCancelar,
        resumen = resumenDe(e.funcion.siUsa(e.area != AreaCmp.EDO), e.ecuacion.siUsa(e.area == AreaCmp.EDO), if (e.area != AreaCmp.EDO && e.area != AreaCmp.DERIVADAS && (e.a.isNotBlank() || e.b.isNotBlank())) "[${e.a}, ${e.b}]" else null, e.punto.siUsa(e.area == AreaCmp.DERIVADAS || (e.area == AreaCmp.RAICES && e.herramienta == Herramienta.COMPARAR))), claveResultado = (estado.salida as? SalidaCmp.Terminada)?.takeIf { it.resultado is Resultado.Exito },
        modifier = modifier, abrirFormulario = error != null,
        
        ejemplos = listOf(EjemploUi(stringResource(R.string.pm_ej_actual), "cp_ejemplo", stringResource(R.string.pm_ej_actual_qm)) { onEjemplo() }) + EjemploComparacionesNombrado.entries.map { ej -> EjemploUi(stringResource(ej.nombre), "cp_ej_${ej.name.lowercase()}", stringResource(ej.queMuestra)) { onEjemploDe(ej) } },
        formulario = {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (h in Herramienta.entries.filter { it != Herramienta.CONVERGENCIA || conNivel(Nivel.AVANZADO) }) FilterChip(
                    selected = e.herramienta == h, onClick = { onElegir(h, e.area) },
                    label = { Text(stringResource(h.nombre), fontSize = 12.sp) }, modifier = Modifier.testTag("cp_h_${h.name.lowercase()}"),
                )
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (a in AreaCmp.entries) FilterChip(
                    selected = e.area == a, onClick = { onElegir(e.herramienta, a) }, enabled = a.admite(e.herramienta),
                    label = { Text(stringResource(a.nombre), fontSize = 12.sp) }, modifier = Modifier.testTag("cp_area_${a.name.lowercase()}"),
                )
            }
            Text(
                stringResource(
                    when (e.herramienta) {
                        Herramienta.COMPARAR -> R.string.cp_explica_comparar
                        Herramienta.SENSIBILIDAD -> R.string.cp_explica_sensibilidad
                        Herramienta.CONVERGENCIA -> R.string.cp_explica_convergencia
                    },
                ),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (e.area == AreaCmp.EDO) {
                campo(CampoCmp.ECUACION, e.ecuacion, ayuda = stringResource(R.string.cp_ayuda_ecuacion)) { onEntrada(e.copy(ecuacion = it)) }
                campo(CampoCmp.Y0, e.y0) { onEntrada(e.copy(y0 = it)) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    campo(CampoCmp.T0, e.t0, Modifier.weight(1f)) { onEntrada(e.copy(t0 = it)) }
                    campo(CampoCmp.T1, e.t1, Modifier.weight(1f)) { onEntrada(e.copy(t1 = it)) }
                }
                if (e.herramienta == Herramienta.COMPARAR) campo(CampoCmp.H, e.h, ayuda = stringResource(R.string.cp_ayuda_h)) { onEntrada(e.copy(h = it)) }
            } else {
                campo(CampoCmp.FUNCION, e.funcion, ayuda = if (e.herramienta == Herramienta.SENSIBILIDAD) stringResource(R.string.cp_ayuda_parametro, e.parametro) else null) { onEntrada(e.copy(funcion = it)) }
                if (e.area != AreaCmp.DERIVADAS) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        campo(CampoCmp.A, e.a, Modifier.weight(1f)) { onEntrada(e.copy(a = it)) }
                        campo(CampoCmp.B, e.b, Modifier.weight(1f)) { onEntrada(e.copy(b = it)) }
                    }
                }
                if (e.area == AreaCmp.DERIVADAS) campo(CampoCmp.PUNTO, e.punto) { onEntrada(e.copy(punto = it)) }
                if (e.area == AreaCmp.RAICES && e.herramienta == Herramienta.COMPARAR) campo(CampoCmp.PUNTO, e.punto, etiqueta = R.string.cp_x0) { onEntrada(e.copy(punto = it)) }
            }
            when (e.herramienta) {
                Herramienta.COMPARAR -> Unit
                Herramienta.SENSIBILIDAD -> {
                    campo(CampoCmp.PARAMETRO, e.parametro) { onEntrada(e.copy(parametro = it)) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        campo(CampoCmp.DESDE, e.desde, Modifier.weight(1f)) { onEntrada(e.copy(desde = it)) }
                        campo(CampoCmp.HASTA, e.hasta, Modifier.weight(1f)) { onEntrada(e.copy(hasta = it)) }
                    }
                    campo(CampoCmp.PUNTOS, e.puntos) { onEntrada(e.copy(puntos = it)) }
                }
                Herramienta.CONVERGENCIA -> {
                    val metodos = MetodosLaboratorio.de(e.area)
                    if (metodos.size > 1) SelectorMetodo(e.metodo.takeIf { it in metodos } ?: metodos.first(), metodos) { onEntrada(e.copy(metodo = it)) }
                    if (e.area == AreaCmp.DERIVADAS) campo(CampoCmp.PRECISION, e.precision) { onEntrada(e.copy(precision = it)) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        campo(CampoCmp.INICIAL, e.inicial, Modifier.weight(1f), etiqueta = if (e.area == AreaCmp.DERIVADAS) R.string.cp_h_inicial else R.string.cp_n_inicial) { onEntrada(e.copy(inicial = it)) }
                        campo(CampoCmp.NIVELES, e.niveles, Modifier.weight(1f)) { onEntrada(e.copy(niveles = it)) }
                    }
                    campo(CampoCmp.EXACTO, e.exacto, ayuda = stringResource(R.string.cp_ayuda_exacto)) { onEntrada(e.copy(exacto = it)) }
                }
            }
        },
        resultado = {
            (estado.salida as? SalidaCmp.Terminada)?.let { s -> Resultados(s, guardar) }

        },
    )
}

@Composable
private fun Resultados(s: SalidaCmp.Terminada, guardar: AccionGuardar?) {    val grafico = when (val v = (s.resultado as? Resultado.Exito)?.valor) {
        is Sensibilidad -> GraficosLaboratorio.sensibilidad(v)?.let { R.string.cp_grafica_sensibilidad to it }
        is EstudioConvergencia -> GraficosLaboratorio.convergencia(v)?.let { R.string.cp_grafica_convergencia to it }
        else -> null
    }
    val informe = DatosInforme(R.string.mod_comparaciones, s.entrada?.paraInforme(textosRecursos()).orEmpty(), listOfNotNull(grafico))
    val graficasAntes = buildList {
        when (val v = (s.resultado as? Resultado.Exito)?.valor) { is ComparacionRaices -> {}
                        is Sensibilidad -> {
                            GraficosLaboratorio.sensibilidad(v)?.let {
         add(GraficaResultado(stringResource(R.string.cp_grafica_sensibilidad), "cp_grafica") { alto ->
                 Column { LinePlot(it, stringResource(R.string.cp_grafica_sensibilidad), Modifier.testTag("cp_grafica"), alto = alto) }
                }) 
        }
        }
                        is EstudioConvergencia -> {
                            GraficosLaboratorio.convergencia(v)?.let {
         add(GraficaResultado(stringResource(R.string.cp_grafica_convergencia), "cp_grafica") { alto ->
                 Column { LinePlot(it, stringResource(R.string.cp_grafica_convergencia), Modifier.testTag("cp_grafica"), alto = alto) }
                }) 
        }
        }
                        else -> Unit
        }
    }
    ResultadoModulo(s.resultado, s.duracionMs, sufijo = "_cp", guardar = guardar, informe = informe, graficas = graficasAntes, hayDetalles = true) {
        when (val v = (s.resultado as? Resultado.Exito)?.valor) {
            // tras probar los ejemplos: la tabla en su recuadro con título, como en Raíces y EDO (antes, suelta)
            is ComparacionRaices -> SeccionResultado(stringResource(R.string.cmp_titulo)) { TablaComparacion(v.comparacion, ordenes = v.ordenes) }
            is ComparacionMetodos -> SeccionResultado(stringResource(R.string.cmp_titulo)) { TablaComparacion(v.comparacion, leyenda = R.string.cp_leyenda_error) }
            is ComparativaEdo -> SeccionResultado(stringResource(R.string.cmp_titulo)) { TablaComparacion(v.comparacion, leyenda = R.string.cp_leyenda_edo) }
            is Sensibilidad -> {
                SeccionResultado(stringResource(R.string.cp_tabla_sensibilidad)) {
                    TablaTraza(v.traza(), primeraEntera = false, exportar = "sensibilidad.csv")
                }
            }
            is EstudioConvergencia -> {
                SeccionResultado(stringResource(R.string.cp_tabla_convergencia, stringResource(v.metodo.nombreRes()))) {
                    TablaTraza(v.traza(), exportar = "convergencia.csv")
                }
            }
            else -> Unit
        }
    }
}

@Composable
private fun SelectorMetodo(actual: MetodoId, metodos: List<MetodoId>, onElegir: (MetodoId) -> Unit) {
    var abierto by remember { mutableStateOf(false) }
    Column {
        Text(stringResource(R.string.rz_metodo), style = MaterialTheme.typography.labelMedium)
        OutlinedButton(onClick = { abierto = true }, modifier = Modifier.fillMaxWidth().testTag("cp_metodo")) { Text(stringResource(actual.nombreRes()) + "  ▾", maxLines = 1) }
        DropdownMenu(expanded = abierto, onDismissRequest = { abierto = false }) {
            for (m in metodos.delNivel()) DropdownMenuItem(text = { Text(stringResource(m.nombreRes())) }, onClick = { abierto = false; onElegir(m) }, modifier = Modifier.testTag("cp_metodo_${m.name.lowercase()}"))
        }
    }
}

@Composable
private fun textoDelError(e: SalidaCmp.ErrorEntrada): String {
    val motivo = when (val m = e.motivo) {
        Motivo.Falta -> stringResource(R.string.rz_falta)
        Motivo.NoEsNumero -> stringResource(R.string.rz_no_numero)
        Motivo.NoEsEntero -> stringResource(R.string.rz_no_entero)
        is Motivo.Texto -> m.mensaje
    }
    return stringResource(R.string.rz_error_campo, stringResource(e.campo.nombre), motivo)
}
