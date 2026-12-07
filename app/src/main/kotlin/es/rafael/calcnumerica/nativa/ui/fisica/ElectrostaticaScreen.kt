package es.rafael.calcnumerica.nativa.ui.fisica

import es.rafael.calcnumerica.core.formato.formatearRaiz
import es.rafael.calcnumerica.nativa.ui.componentes.resumenDe
import es.rafael.calcnumerica.nativa.ui.componentes.GraficaResultado
import es.rafael.calcnumerica.nativa.ui.componentes.ResultadoModulo
import es.rafael.calcnumerica.nativa.ui.componentes.EjemploUi
import es.rafael.calcnumerica.nativa.ui.componentes.PantallaModulo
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.physics.CampoPlano
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.informes.DatosInforme
import es.rafael.calcnumerica.nativa.ui.Formularios
import es.rafael.calcnumerica.nativa.ui.RecordarFormulario
import es.rafael.calcnumerica.nativa.ui.componentes.AccionGuardar
import es.rafael.calcnumerica.nativa.ui.componentes.CabeceraModulo
import es.rafael.calcnumerica.nativa.ui.componentes.CampoTexto
import es.rafael.calcnumerica.nativa.ui.componentes.EnlaceFicha
import es.rafael.calcnumerica.nativa.ui.componentes.ParteFormulario
import es.rafael.calcnumerica.nativa.ui.componentes.ResultadoCard
import es.rafael.calcnumerica.nativa.ui.componentes.SeccionEjemplos
import es.rafael.calcnumerica.nativa.ui.componentes.SeccionResultado
import es.rafael.calcnumerica.nativa.ui.componentes.TituloParte
import es.rafael.calcnumerica.nativa.ui.componentes.textosRecursos
import es.rafael.calcnumerica.nativa.ui.graficos.LinePlot
import es.rafael.calcnumerica.nativa.ui.nombreRes
import es.rafael.calcnumerica.nativa.ui.paraInforme
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
import es.rafael.calcnumerica.nativa.ui.viewModelConSesion

/** Módulo «Electrostática» (fase 26E, nivel Intermedio). */
@Composable
fun ElectrostaticaScreen(onVolver: () -> Unit, viewModel: ElectrostaticaViewModel = viewModelConSesion { ElectrostaticaViewModel(it) }) {
    val estado by viewModel.estado.collectAsState()
    RecordarFormulario(estado.entrada, Formularios.ELECTROSTATICA, viewModel, viewModel::cambiar)
    ElectrostaticaContenido(estado, viewModel::cambiar, viewModel::calcular, viewModel::cancelar, viewModel::ejemplo, AccionGuardar({ viewModel.nombreSugerido() }, viewModel::guardarComoVariable), onVolver)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ElectrostaticaContenido(
    estado: EstadoElectrostatica,
    onEntrada: (EntradaElectrostatica) -> Unit,
    onCalcular: () -> Unit,
    onCancelar: () -> Unit,
    onEjemplo: (EjemploElec) -> Unit,
    guardar: AccionGuardar?,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val e = estado.entrada
    val error = estado.salida as? SalidaElec.ErrorEntrada
    @Composable
    fun campo(etiqueta: Int, valor: String, tag: String, culpable: CampoElec, mod: Modifier = Modifier, ayuda: Int? = null, lineas: Int = 1, alCambiar: (String) -> Unit) {
        CampoTexto(
            etiqueta = stringResource(etiqueta), valor = valor, etiquetaTest = tag, modifier = mod,
            mensajeError = error?.takeIf { it.campo == culpable }?.let { textoDelError(it) }, etiquetaError = "el_error_entrada",
            ayuda = ayuda?.let { stringResource(it) }, lineas = lineas, alCambiar = alCambiar,
        )
    }
    PantallaModulo(
        titulo = stringResource(R.string.mod_electrostatica), etiquetaPantalla = "pantalla_electrostatica", prefijo = "el", textoCalcular = stringResource(R.string.el_calcular),
        onVolver = onVolver, onCalcular = onCalcular, calculando = estado.enCurso, onCancelar = onCancelar,
        resumen = resumenDe(e.cargas.take(40), e.hilos.take(40), e.conductores.take(40), stringResource(e.operacion.nombreRes())), claveResultado = (estado.salida as? SalidaElec.Terminada)?.takeIf { it.resultado is Resultado.Exito },
        modifier = modifier, abrirFormulario = error != null, usaAngulos = false,
        ejemplos = EjemploElec.entries.map { ej -> EjemploUi(stringResource(ej.nombre), "el_ej_${ej.name.lowercase()}", stringResource(ej.queMuestra)) { onEjemplo(ej) } },
        formulario = {
            Text(stringResource(R.string.el_ayuda), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("el_ayuda"))
            TituloParte(ParteFormulario.METODO)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("el_operaciones")) {
                for (m in OPERACIONES_ELECTROSTATICA) FilterChip(selected = e.operacion == m, onClick = { onEntrada(e.copy(operacion = m)) }, label = { Text(stringResource(m.nombreRes()), fontSize = 12.sp, maxLines = 1) }, modifier = Modifier.testTag("el_op_${m.name.lowercase()}"))
            }
            EnlaceFicha(e.operacion)
            TituloParte(ParteFormulario.PROBLEMA)
            when (e.operacion) {
                MetodoId.FIS_ELECTROSTATICA -> {
                    campo(R.string.el_cargas, e.cargas, "el_cargas", CampoElec.CARGAS, ayuda = R.string.el_cargas_ayuda, lineas = 3) { onEntrada(e.copy(cargas = it)) }
                    campo(R.string.el_hilos, e.hilos, "el_hilos", CampoElec.HILOS, ayuda = R.string.el_hilos_ayuda, lineas = 3) { onEntrada(e.copy(hilos = it)) }
                }
                MetodoId.FIS_MAGNETOSTATICA -> campo(R.string.el_corrientes, e.corrientes, "el_corrientes", CampoElec.CORRIENTES, ayuda = R.string.el_corrientes_ayuda, lineas = 3) { onEntrada(e.copy(corrientes = it)) }
                else -> campo(R.string.el_conductores, e.conductores, "el_conductores", CampoElec.CONDUCTORES, ayuda = R.string.el_conductores_ayuda, lineas = 3) { onEntrada(e.copy(conductores = it)) }
            }
            campo(R.string.el_vista, e.vista, "el_vista", CampoElec.VISTA, ayuda = if (e.operacion == MetodoId.FIS_CONDUCTORES) R.string.el_vista_caja else null) { onEntrada(e.copy(vista = it)) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                campo(R.string.el_punto, e.punto, "el_punto", CampoElec.PUNTO, Modifier.weight(1f)) { onEntrada(e.copy(punto = it)) }
                if (e.operacion != MetodoId.FIS_CONDUCTORES) campo(R.string.el_circulo, e.circulo, "el_circulo", CampoElec.CIRCULO, Modifier.weight(1f)) { onEntrada(e.copy(circulo = it)) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                campo(R.string.el_celdas, e.celdas, "el_celdas", CampoElec.CELDAS, Modifier.weight(1f)) { onEntrada(e.copy(celdas = it)) }
                if (e.operacion != MetodoId.FIS_MAGNETOSTATICA) campo(R.string.el_lineas, e.lineas, "el_lineas", CampoElec.LINEAS, Modifier.weight(1f)) { onEntrada(e.copy(lineas = it)) }
            }
        },
        resultado = {
            (estado.salida as? SalidaElec.Terminada)?.let { Resultados(it, guardar) }

        },
    )
}

@Composable
private fun textoDelError(e: SalidaElec.ErrorEntrada): String {
    val motivo = when (val m = e.motivo) {
        Motivo.Falta -> stringResource(R.string.rz_falta)
        Motivo.NoEsNumero -> stringResource(R.string.rz_no_numero)
        Motivo.NoEsEntero -> stringResource(R.string.rz_no_entero)
        is Motivo.Texto -> m.mensaje
    }
    return stringResource(R.string.rz_error_campo, stringResource(e.campo.nombre), motivo)
}

private fun fmt(x: Double?, p: Int = 6) = x?.let { "%.${p}g".formatearRaiz(it).replace('.', ',') } ?: "—"

@Composable
private fun Resultados(s: SalidaElec.Terminada, guardar: AccionGuardar?) {
    val titulo = if (s.metodo == MetodoId.FIS_MAGNETOSTATICA) R.string.el_grafica_b else R.string.el_grafica_e
    val informe = DatosInforme(R.string.mod_electrostatica, s.entrada?.paraInforme(textosRecursos()).orEmpty(), listOfNotNull(s.mapa?.let { titulo to it }))
    val v = (s.resultado as? Resultado.Exito)?.valor as? CampoPlano
    val graficasAntes = buildList {                    s.mapa?.let {
         add(GraficaResultado(stringResource(titulo), "el_grafica") { alto ->
                 Column { LinePlot(it, stringResource(R.string.rz_grafica_descripcion, stringResource(titulo)), Modifier.testTag("el_grafica"), alto = alto) }
                }) 
        }
    }
    ResultadoModulo(s.resultado, s.duracionMs, sufijo = "_el", guardar = guardar, informe = informe, graficas = graficasAntes, explicacion = {
            if (v != null) {
                v.campo?.let { c ->
                    Text(
                        stringResource(if (v.magnetico) R.string.el_res_b else R.string.el_res_e, fmt(c[0]), fmt(c[1]), fmt(v.modulo), fmt(v.potencial)),
                        style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("el_res_punto"),
                    )
                }
                if (v.flujo != null && v.flujoLey != null) {
                    Text(stringResource(if (v.magnetico) R.string.el_res_ampere else R.string.el_res_gauss, fmt(v.flujo, 10), fmt(v.flujoLey, 10)), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("el_res_ley"))
                }
                v.cargas?.let { q -> Text(stringResource(R.string.el_res_cargas, q.joinToString("; ") { fmt(it, 5) }), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("el_res_cargas")) }
                v.capacidad?.let { c -> Text(stringResource(R.string.el_res_capacidad, fmt(c, 6), fmt(v.capacidadEnergia, 6)), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("el_res_capacidad")) }
            }
        })
}
