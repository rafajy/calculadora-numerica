package es.rafael.calcnumerica.nativa.ui.polinomios

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.nativa.ui.componentes.resumenDe
import es.rafael.calcnumerica.nativa.ui.componentes.siUsa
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
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Traza
import es.rafael.calcnumerica.core.poly.OperacionPolinomio
import es.rafael.calcnumerica.core.poly.PolinomiosCalculados
import es.rafael.calcnumerica.core.poly.RaicesDePolinomio
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.informes.DatosInforme
import es.rafael.calcnumerica.nativa.ui.Formularios
import es.rafael.calcnumerica.nativa.ui.RecordarFormulario
import es.rafael.calcnumerica.nativa.ui.componentes.AccionGuardar
import es.rafael.calcnumerica.nativa.ui.componentes.CabeceraModulo
import es.rafael.calcnumerica.nativa.ui.componentes.CampoTexto
import es.rafael.calcnumerica.nativa.ui.componentes.ParteFormulario
import es.rafael.calcnumerica.nativa.ui.componentes.ResultadoCard
import es.rafael.calcnumerica.nativa.ui.componentes.SeccionResultado
import es.rafael.calcnumerica.nativa.ui.componentes.TablaTraza
import es.rafael.calcnumerica.nativa.ui.componentes.TituloParte
import es.rafael.calcnumerica.nativa.ui.componentes.textosRecursos
import es.rafael.calcnumerica.nativa.ui.conIndices
import es.rafael.calcnumerica.nativa.ui.graficos.LinePlot
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
import es.rafael.calcnumerica.nativa.ui.theme.EstiloNumerico
import es.rafael.calcnumerica.nativa.ui.viewModelConSesion

/** Módulo Polinomios (fase 17B). */
@Composable
fun PolinomiosScreen(onVolver: () -> Unit, viewModel: PolinomiosViewModel = viewModelConSesion { PolinomiosViewModel(it) }) {
    val estado by viewModel.estado.collectAsState()
    RecordarFormulario(estado.entrada, Formularios.POLINOMIOS, viewModel, viewModel::cambiar) // vuelve tras un cierre de la app en segundo plano
    PolinomiosContenido(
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

/** El nombre visible de cada operación. */
internal fun OperacionPolinomio.nombreRes(): Int = when (this) {
    OperacionPolinomio.RAICES -> R.string.pl_op_raices
    OperacionPolinomio.EVALUAR -> R.string.pl_op_evaluar
    OperacionPolinomio.DERIVADA -> R.string.pl_op_derivada
    OperacionPolinomio.PRIMITIVA -> R.string.pl_op_primitiva
    OperacionPolinomio.SUMA -> R.string.pl_op_suma
    OperacionPolinomio.PRODUCTO -> R.string.pl_op_producto
    OperacionPolinomio.DIVISION -> R.string.pl_op_division
}

private fun OperacionPolinomio.ayudaRes(): Int = when (this) {
    OperacionPolinomio.RAICES -> R.string.pl_ayuda_raices
    OperacionPolinomio.EVALUAR -> R.string.pl_ayuda_evaluar
    OperacionPolinomio.DERIVADA -> R.string.pl_ayuda_derivada
    OperacionPolinomio.PRIMITIVA -> R.string.pl_ayuda_primitiva
    OperacionPolinomio.SUMA, OperacionPolinomio.PRODUCTO -> R.string.pl_ayuda_suma_producto
    OperacionPolinomio.DIVISION -> R.string.pl_ayuda_division
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PolinomiosContenido(
    estado: EstadoPolinomios,
    onEntrada: (EntradaPolinomios) -> Unit,
    onCalcular: () -> Unit,
    onCancelar: () -> Unit,
    onEjemplo: () -> Unit,
    guardar: AccionGuardar?,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier,
    /** Fase 29D: los ejemplos con nombre. */
    onEjemploDe: (EjemploPolinomiosNombrado) -> Unit = {},
) {
    val e = estado.entrada
    val error = estado.salida as? SalidaPolinomios.ErrorEntrada
    @Composable
    fun campo(etiqueta: Int, valor: String, tag: String, culpable: CampoPoli, habilitado: Boolean = true, motivoNo: Int? = null, ayuda: Int? = null, alCambiar: (String) -> Unit) {
        CampoTexto(
            etiqueta = stringResource(etiqueta), valor = valor, etiquetaTest = tag, habilitado = habilitado, motivoNo = motivoNo?.let { stringResource(it) },
            mensajeError = error?.takeIf { it.campo == culpable }?.let { textoDelError(it) }, etiquetaError = "pl_error_entrada", ayuda = ayuda?.let { stringResource(it) },
            alCambiar = alCambiar,
        )
    }
    PantallaModulo(
        titulo = stringResource(R.string.pl_titulo), etiquetaPantalla = "pantalla_polinomios", prefijo = "pl", textoCalcular = stringResource(R.string.pl_calcular),
        onVolver = onVolver, onCalcular = onCalcular, calculando = estado.enCurso, onCancelar = onCancelar,
        resumen = resumenDe(e.p, e.q.siUsa(e.operacion.usaQ), e.x.siUsa(e.operacion.usaX)), claveResultado = (estado.salida as? SalidaPolinomios.Terminada)?.takeIf { it.resultado is Resultado.Exito },
        modifier = modifier, abrirFormulario = error != null, usaAngulos = false,
        ejemplos = listOf(EjemploUi(stringResource(R.string.pm_ej_actual), "pl_ejemplo", stringResource(R.string.pm_ej_actual_qm)) { onEjemplo() }) + EjemploPolinomiosNombrado.entries.map { ej -> EjemploUi(stringResource(ej.nombre), "pl_ej_${ej.name.lowercase()}", stringResource(ej.queMuestra)) { onEjemploDe(ej) } },
        formulario = {
            TituloParte(ParteFormulario.PROBLEMA)
            campo(R.string.pl_p, e.p, "pl_p", CampoPoli.P, ayuda = R.string.pl_p_ayuda) { onEntrada(e.copy(p = it)) }
            campo(R.string.pl_q, e.q, "pl_q", CampoPoli.Q, habilitado = e.operacion.usaQ, motivoNo = R.string.pl_no_q) { onEntrada(e.copy(q = it)) }
            campo(R.string.pl_x, e.x, "pl_x", CampoPoli.X, habilitado = e.operacion.usaX, motivoNo = R.string.pl_no_x, ayuda = R.string.pl_x_ayuda) { onEntrada(e.copy(x = it)) }
            TituloParte(ParteFormulario.METODO)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("pl_operaciones")) {
                for (op in OperacionPolinomio.entries) {
                    FilterChip(
                        selected = e.operacion == op, onClick = { onEntrada(e.copy(operacion = op)) },
                        label = { Text(stringResource(op.nombreRes())) }, modifier = Modifier.testTag("pl_op_${op.name.lowercase()}"),
                    )
                }
            }
            Text(stringResource(e.operacion.ayudaRes()).conIndices(), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("pl_ayuda"))
        },
        resultado = {
            (estado.salida as? SalidaPolinomios.Terminada)?.let { Resultados(it, guardar) }

        },
    )
}

@Composable
private fun textoDelError(e: SalidaPolinomios.ErrorEntrada): String {
    val motivo = when (val m = e.motivo) {
        Motivo.Falta -> stringResource(R.string.rz_falta)
        Motivo.NoEsNumero -> stringResource(R.string.rz_no_numero)
        Motivo.NoEsEntero -> stringResource(R.string.rz_no_entero)
        is Motivo.Texto -> m.mensaje
    }
    return stringResource(R.string.rz_error_campo, stringResource(e.campo.nombre), motivo)
}

@Composable
private fun Resultados(s: SalidaPolinomios.Terminada, guardar: AccionGuardar?) {
    val t = textosRecursos()
    val entradas = s.entrada?.let { en ->
        listOfNotNull(
            R.string.pl_campo_operacion to t(s.operacion.nombreRes()),
            CampoPoli.P.nombre to en.p,
            if (s.operacion.usaQ) CampoPoli.Q.nombre to en.q else null,
            if (s.operacion.usaX) CampoPoli.X.nombre to en.x else null,
        )
    }.orEmpty()
    val informe = DatosInforme(R.string.mod_polinomios, entradas, s.graficos.map { it.titulo to it.escena })
    ResultadoModulo(s.resultado, s.duracionMs, sufijo = "_pl", guardar = guardar, informe = informe, graficas = s.graficos.map { g -> GraficaResultado(stringResource(g.titulo), g.etiqueta) { alto -> LinePlot(g.escena, stringResource(R.string.rz_grafica_descripcion, stringResource(g.titulo)), Modifier.testTag(g.etiqueta), alto = alto) } }, hayDetalles = true) {
        val valor = (s.resultado as? Resultado.Exito<*>)?.valor
        // las raíces distintas con su multiplicidad
        if (valor is RaicesDePolinomio) {
            val filas = valor.multiplicidades.indices.map { doubleArrayOf(valor.distintasRe[it], valor.distintasIm[it], valor.multiplicidades[it].toDouble()) }
            SeccionResultado(stringResource(R.string.pl_tabla_raices)) {
                TablaTraza(Traza(listOf("Re", "Im", "multiplicidad"), filas), primeraEntera = false, exportar = "raices.csv")
            }
        }
        // los polinomios resultantes, escritos como fórmula
        if (valor is PolinomiosCalculados && valor.polinomios.isNotEmpty()) {
            SeccionResultado(stringResource(R.string.pl_formulas)) {
                for ((k, par) in valor.polinomios.withIndex()) {
                    Text(stringResource(R.string.pl_formula, par.first, FormulaPolinomio.texto(par.second)).conIndices(), style = EstiloNumerico, modifier = Modifier.testTag("pl_formula_$k"))
                }
            }
        }
    }
}
