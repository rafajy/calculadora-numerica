package es.rafael.calcnumerica.nativa.ui.laplace

import es.rafael.calcnumerica.nativa.ui.componentes.resumenDe
import es.rafael.calcnumerica.nativa.ui.componentes.siUsa
import es.rafael.calcnumerica.nativa.ui.componentes.GraficaResultado
import es.rafael.calcnumerica.nativa.ui.componentes.ResultadoModulo
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.nativa.ui.componentes.EjemploUi
import es.rafael.calcnumerica.nativa.ui.componentes.PantallaModulo
import es.rafael.calcnumerica.nativa.ui.componentes.EnlaceFicha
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
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.informes.DatosInforme
import es.rafael.calcnumerica.nativa.ui.Formularios
import es.rafael.calcnumerica.nativa.ui.RecordarFormulario
import es.rafael.calcnumerica.nativa.ui.componentes.AccionGuardar
import es.rafael.calcnumerica.nativa.ui.componentes.CabeceraModulo
import es.rafael.calcnumerica.nativa.ui.componentes.CampoTexto
import es.rafael.calcnumerica.nativa.ui.componentes.OpcionesPlegables
import es.rafael.calcnumerica.nativa.ui.componentes.ParteFormulario
import es.rafael.calcnumerica.nativa.ui.componentes.ResultadoCard
import es.rafael.calcnumerica.nativa.ui.componentes.SeccionResultado
import es.rafael.calcnumerica.nativa.ui.componentes.TablaTraza
import es.rafael.calcnumerica.nativa.ui.componentes.TituloParte
import es.rafael.calcnumerica.nativa.ui.componentes.resumenOpciones
import es.rafael.calcnumerica.nativa.ui.componentes.textosRecursos
import es.rafael.calcnumerica.nativa.ui.conIndices
import es.rafael.calcnumerica.nativa.ui.graficos.LinePlot
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
import es.rafael.calcnumerica.nativa.ui.viewModelConSesion

/** Módulo Transformada de Laplace (fase 19L). */
@Composable
fun LaplaceScreen(onVolver: () -> Unit, viewModel: LaplaceViewModel = viewModelConSesion { LaplaceViewModel(it) }) {
    val estado by viewModel.estado.collectAsState()
    RecordarFormulario(estado.entrada, Formularios.LAPLACE, viewModel, viewModel::cambiar) // vuelve tras un cierre de la app en segundo plano
    androidx.compose.runtime.LaunchedEffect(Unit) { viewModel.recibirMetodo() } // fase 29B: el método elegido en la búsqueda
    LaplaceContenido(estado, viewModel::cambiar, viewModel::calcular, viewModel::cancelar, viewModel::ejemploActual, AccionGuardar(viewModel::nombreSugerido, viewModel::guardarComoVariable), onVolver, onEjemploDe = { viewModel.ejemplo(it) })
}

internal fun OperacionLaplace.nombreRes(): Int = when (this) {
    OperacionLaplace.TALBOT -> R.string.lp_op_talbot
    OperacionLaplace.STEHFEST -> R.string.lp_op_stehfest
    OperacionLaplace.DIRECTA -> R.string.lp_op_directa
}

private fun OperacionLaplace.ayudaRes(): Int = when (this) {
    OperacionLaplace.TALBOT -> R.string.lp_ayuda_talbot
    OperacionLaplace.STEHFEST -> R.string.lp_ayuda_stehfest
    OperacionLaplace.DIRECTA -> R.string.lp_ayuda_directa
}

internal fun ModoLaplace.nombreRes(): Int = when (this) {
    ModoLaplace.PUNTO -> R.string.lp_modo_punto
    ModoLaplace.TABLA -> R.string.lp_modo_tabla
}

private fun CampoLaplace.etiquetaRes(inversa: Boolean): Int = when (this) {
    CampoLaplace.FUNCION -> if (inversa) R.string.lp_funcion_inversa else R.string.lp_funcion_directa
    CampoLaplace.PUNTO -> if (inversa) R.string.lp_t else R.string.lp_s
    CampoLaplace.DESDE -> if (inversa) R.string.lp_t_desde else R.string.lp_s_desde
    CampoLaplace.HASTA -> if (inversa) R.string.lp_t_hasta else R.string.lp_s_hasta
    CampoLaplace.PUNTOS -> R.string.lp_puntos
    CampoLaplace.SIGMA -> R.string.lp_sigma
    CampoLaplace.N -> R.string.lp_n
}

private fun EntradaLaplace.con(c: CampoLaplace, v: String): EntradaLaplace = when (c) {
    CampoLaplace.FUNCION -> copy(funcion = v); CampoLaplace.PUNTO -> copy(punto = v); CampoLaplace.DESDE -> copy(desde = v); CampoLaplace.HASTA -> copy(hasta = v)
    CampoLaplace.PUNTOS -> copy(puntos = v); CampoLaplace.SIGMA -> copy(sigma = v); CampoLaplace.N -> copy(n = v)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LaplaceContenido(
    estado: EstadoLaplace,
    onEntrada: (EntradaLaplace) -> Unit,
    onCalcular: () -> Unit,
    onCancelar: () -> Unit,
    onEjemplo: () -> Unit,
    guardar: AccionGuardar?,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier,
    /** Fase 29D: los ejemplos con nombre. */
    onEjemploDe: (EjemploLaplaceNombrado) -> Unit = {},
) {
    val e = estado.entrada
    val inversa = e.operacion.inversa
    val error = estado.salida as? SalidaLaplace.ErrorEntrada
    @Composable
    fun campo(c: CampoLaplace, ayuda: Int? = null, mod: Modifier = Modifier) {
        CampoTexto(
            etiqueta = stringResource(c.etiquetaRes(inversa)), valor = e.valor(c), etiquetaTest = "lp_${c.name.lowercase()}", modifier = mod,
            mensajeError = error?.takeIf { it.campo == c }?.let { textoDelError(it) }, etiquetaError = "lp_error_entrada", ayuda = ayuda?.let { stringResource(it) },
            alCambiar = { onEntrada(e.con(c, it)) },
        )
    }
    PantallaModulo(
        titulo = stringResource(R.string.lp_titulo), etiquetaPantalla = "pantalla_laplace", prefijo = "lp", textoCalcular = stringResource(R.string.cabecera_calcular),
        onVolver = onVolver, onCalcular = onCalcular, calculando = estado.enCurso, onCancelar = onCancelar,
        resumen = resumenDe(e.funcion, e.punto.siUsa(e.modo == ModoLaplace.PUNTO)), claveResultado = (estado.salida as? SalidaLaplace.Terminada)?.takeIf { it.resultado is Resultado.Exito },
        modifier = modifier, abrirFormulario = error != null,
        ejemplos = listOf(EjemploUi(stringResource(R.string.pm_ej_actual), "lp_ejemplo", stringResource(R.string.pm_ej_actual_qm)) { onEjemplo() }) + EjemploLaplaceNombrado.entries.map { ej -> EjemploUi(stringResource(ej.nombre), "lp_ej_${ej.name.lowercase()}", stringResource(ej.queMuestra)) { onEjemploDe(ej) } },
        formulario = {
            TituloParte(ParteFormulario.METODO)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("lp_operaciones")) {
                for (op in OperacionLaplace.entries) {
                    FilterChip(selected = e.operacion == op, onClick = { onEntrada(e.copy(operacion = op)) }, label = { Text(stringResource(op.nombreRes())) }, modifier = Modifier.testTag("lp_op_${op.name.lowercase()}"))
                }
            }
            Text(stringResource(e.operacion.ayudaRes()).conIndices(), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("lp_ayuda"))
            EnlaceFicha(e.operacion.metodo)
            TituloParte(ParteFormulario.PROBLEMA)
            campo(CampoLaplace.FUNCION, if (inversa) R.string.lp_funcion_inversa_ayuda else R.string.lp_funcion_directa_ayuda)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("lp_modos")) {
                for (m in ModoLaplace.entries) {
                    FilterChip(selected = e.modo == m, onClick = { onEntrada(e.copy(modo = m)) }, label = { Text(stringResource(m.nombreRes())) }, modifier = Modifier.testTag("lp_modo_${m.name.lowercase()}"))
                }
            }
            when (e.modo) {
                ModoLaplace.PUNTO -> campo(CampoLaplace.PUNTO)
                ModoLaplace.TABLA -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    campo(CampoLaplace.DESDE, mod = Modifier.weight(1f))
                    campo(CampoLaplace.HASTA, mod = Modifier.weight(1f))
                    campo(CampoLaplace.PUNTOS, mod = Modifier.weight(1f))
                }
            }
            if (inversa) {
                val abrir = error?.campo == CampoLaplace.SIGMA || error?.campo == CampoLaplace.N
                OpcionesPlegables(resumenOpciones(stringResource(R.string.lp_sigma) to e.sigma, stringResource(R.string.lp_n) to e.n), abrir = abrir, modifier = Modifier.testTag("lp_opciones")) {
                    campo(CampoLaplace.SIGMA, R.string.lp_sigma_ayuda)
                    campo(CampoLaplace.N, R.string.lp_n_ayuda)
                }
            }
        },
        resultado = {
            (estado.salida as? SalidaLaplace.Terminada)?.let { Resultados(it, guardar) }

        },
    )
}

@Composable
private fun textoDelError(e: SalidaLaplace.ErrorEntrada): String {
    val motivo = when (val m = e.motivo) {
        Motivo.Falta -> stringResource(R.string.rz_falta)
        Motivo.NoEsNumero -> stringResource(R.string.rz_no_numero)
        Motivo.NoEsEntero -> stringResource(R.string.rz_no_entero)
        is Motivo.Texto -> m.mensaje
    }
    return stringResource(R.string.rz_error_campo, stringResource(e.campo.nombre), motivo)
}

@Composable
private fun Resultados(s: SalidaLaplace.Terminada, guardar: AccionGuardar?) {
    val t = textosRecursos()
    val entradas = s.entrada?.let { en ->
        listOf(R.string.lp_campo_operacion to t(en.operacion.nombreRes()), R.string.lp_campo_modo to t(en.modo.nombreRes())) + en.campos().map { c -> c.nombre to en.valor(c) }
    }.orEmpty()
    ResultadoModulo(
        s.resultado, s.duracionMs, sufijo = "_lp", guardar = guardar,
        informe = DatosInforme(R.string.mod_laplace, entradas, s.graficos.map { it.titulo to it.escena }), graficas = s.graficos.map { g -> GraficaResultado(stringResource(g.titulo), g.etiqueta) { alto -> LinePlot(g.escena, stringResource(R.string.rz_grafica_descripcion, stringResource(g.titulo)), Modifier.testTag(g.etiqueta), alto = alto) } }, hayDetalles = true) {
        s.tabla?.takeIf { it.filas.isNotEmpty() }?.let { traza ->
            SeccionResultado(stringResource(R.string.lp_tabla), abiertaAlEmpezar = false) {
                TablaTraza(traza, primeraEntera = false, maxFilas = 200, exportar = "laplace.csv", modifier = Modifier.testTag("lp_tabla"))
            }
        }
    }
}
