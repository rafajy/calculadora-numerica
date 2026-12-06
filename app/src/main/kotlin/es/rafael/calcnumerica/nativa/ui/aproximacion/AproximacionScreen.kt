package es.rafael.calcnumerica.nativa.ui.aproximacion

import es.rafael.calcnumerica.nativa.ui.componentes.resumenDe
import es.rafael.calcnumerica.nativa.ui.componentes.GraficaResultado
import es.rafael.calcnumerica.nativa.ui.componentes.ResultadoModulo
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import es.rafael.calcnumerica.core.approx.AproxChebyshev
import es.rafael.calcnumerica.core.approx.AproxPade
import es.rafael.calcnumerica.core.approx.AproxTaylor
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.poly.Polinomio
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.informes.DatosInforme
import es.rafael.calcnumerica.nativa.ui.Formularios
import es.rafael.calcnumerica.nativa.ui.RecordarFormulario
import es.rafael.calcnumerica.nativa.ui.aTexto
import es.rafael.calcnumerica.nativa.ui.componentes.AccionGuardar
import es.rafael.calcnumerica.nativa.ui.componentes.CabeceraModulo
import es.rafael.calcnumerica.nativa.ui.componentes.CampoTexto
import es.rafael.calcnumerica.nativa.ui.componentes.DialogoGuardarVariable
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
import es.rafael.calcnumerica.nativa.ui.polinomios.FormulaPolinomio
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
import es.rafael.calcnumerica.nativa.ui.theme.EstiloNumerico
import es.rafael.calcnumerica.nativa.ui.viewModelConSesion

/** Las acciones de la pantalla que no son del formulario. */
class AccionesAprox(
    val guardar: AccionGuardar? = null,
    val nombreFuncion: () -> String = { "p" },
    val onGuardarFuncion: (String, (ErrorNumerico?) -> Unit) -> Unit = { _, f -> f(null) },
)

/** Módulo Aproximación de funciones (fase 17E). */
@Composable
fun AproximacionScreen(onVolver: () -> Unit, viewModel: AproximacionViewModel = viewModelConSesion { AproximacionViewModel(it) }) {
    val estado by viewModel.estado.collectAsState()
    RecordarFormulario(estado.entrada, Formularios.APROXIMACION, viewModel, viewModel::cambiar) // vuelve tras un cierre de la app en segundo plano
    AproximacionContenido(
        estado, viewModel::cambiar, viewModel::calcular, viewModel::cancelar, viewModel::ejemploActual, onVolver,
        acciones = AccionesAprox(AccionGuardar(viewModel::nombreSugerido, viewModel::guardarComoVariable), viewModel::nombreFuncion, viewModel::guardarComoFuncion),
        onEjemploDe = { viewModel.ejemplo(it) },
    )
}

internal fun MetodoAprox.nombreRes(): Int = when (this) {
    MetodoAprox.TAYLOR -> R.string.ap_metodo_taylor
    MetodoAprox.CHEBYSHEV -> R.string.ap_metodo_chebyshev
    MetodoAprox.PADE -> R.string.ap_metodo_pade
}

private fun MetodoAprox.ayudaRes(): Int = when (this) {
    MetodoAprox.TAYLOR -> R.string.ap_ayuda_taylor
    MetodoAprox.CHEBYSHEV -> R.string.ap_ayuda_chebyshev
    MetodoAprox.PADE -> R.string.ap_ayuda_pade
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AproximacionContenido(
    estado: EstadoAprox,
    onEntrada: (EntradaAprox) -> Unit,
    onCalcular: () -> Unit,
    onCancelar: () -> Unit,
    onEjemplo: () -> Unit,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier,
    acciones: AccionesAprox = AccionesAprox(),
    /** Fase 29D: los ejemplos con nombre. */
    onEjemploDe: (EjemploAproximacionNombrado) -> Unit = {},
) {
    val e = estado.entrada
    val error = estado.salida as? SalidaAprox.ErrorEntrada
    val adaptativo = e.metodo == MetodoAprox.CHEBYSHEV && e.grado.isBlank()
    @Composable
    fun campo(etiqueta: Int, valor: String, tag: String, culpable: CampoAprox, mod: Modifier = Modifier, ayuda: Int? = null, alCambiar: (String) -> Unit) {
        CampoTexto(
            etiqueta = stringResource(etiqueta), valor = valor, etiquetaTest = tag, modifier = mod,
            mensajeError = error?.takeIf { it.campo == culpable }?.let { textoDelError(it) }, etiquetaError = "ap_error_entrada", ayuda = ayuda?.let { stringResource(it) },
            alCambiar = alCambiar,
        )
    }
    PantallaModulo(
        titulo = stringResource(R.string.ap_titulo), etiquetaPantalla = "pantalla_aproximacion", prefijo = "ap", textoCalcular = stringResource(R.string.cabecera_calcular),
        onVolver = onVolver, onCalcular = onCalcular, calculando = estado.enCurso, onCancelar = onCancelar,
        resumen = resumenDe(e.funcion, e.centro, if (e.a.isNotBlank() || e.b.isNotBlank()) "[${e.a}, ${e.b}]" else null), claveResultado = (estado.salida as? SalidaAprox.Terminada)?.takeIf { it.resultado is Resultado.Exito },
        modifier = modifier, abrirFormulario = error != null,
        ejemplos = listOf(EjemploUi(stringResource(R.string.pm_ej_actual), "ap_ejemplo", stringResource(R.string.pm_ej_actual_qm)) { onEjemplo() }) + EjemploAproximacionNombrado.entries.map { ej -> EjemploUi(stringResource(ej.nombre), "apx_ej_${ej.name.lowercase()}", stringResource(ej.queMuestra)) { onEjemploDe(ej) } },
        formulario = {
            TituloParte(ParteFormulario.PROBLEMA)
            campo(R.string.ap_funcion, e.funcion, "ap_funcion", CampoAprox.FUNCION) { onEntrada(e.copy(funcion = it)) }
            if (e.metodo != MetodoAprox.CHEBYSHEV) campo(R.string.ap_centro, e.centro, "ap_centro", CampoAprox.CENTRO) { onEntrada(e.copy(centro = it)) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                campo(R.string.ap_a, e.a, "ap_a", CampoAprox.A, Modifier.weight(1f)) { onEntrada(e.copy(a = it)) }
                campo(R.string.ap_b, e.b, "ap_b", CampoAprox.B, Modifier.weight(1f)) { onEntrada(e.copy(b = it)) }
            }
            Text(stringResource(if (e.metodo == MetodoAprox.CHEBYSHEV) R.string.ap_intervalo_chebyshev else R.string.ap_intervalo_grafica), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

            TituloParte(ParteFormulario.METODO)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("ap_metodos")) {
                for (m in MetodoAprox.entries) FilterChip(selected = e.metodo == m, onClick = { onEntrada(e.copy(metodo = m)) }, label = { Text(stringResource(m.nombreRes())) }, modifier = Modifier.testTag("ap_metodo_${m.name.lowercase()}"))
            }
            Text(stringResource(e.metodo.ayudaRes()).conIndices(), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("ap_ayuda"))
            EnlaceFicha(e.metodo.metodo)
            when (e.metodo) {
                MetodoAprox.TAYLOR -> campo(R.string.ap_grado, e.grado, "ap_grado", CampoAprox.GRADO) { onEntrada(e.copy(grado = it)) }
                MetodoAprox.CHEBYSHEV -> campo(R.string.ap_grado_chebyshev, e.grado, "ap_grado", CampoAprox.GRADO, ayuda = R.string.ap_grado_chebyshev_ayuda) { onEntrada(e.copy(grado = it)) }
                MetodoAprox.PADE -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    campo(R.string.ap_l, e.l, "ap_l", CampoAprox.L, Modifier.weight(1f)) { onEntrada(e.copy(l = it)) }
                    campo(R.string.ap_m, e.m, "ap_m", CampoAprox.M, Modifier.weight(1f)) { onEntrada(e.copy(m = it)) }
                }
            }
            if (adaptativo) {
                OpcionesPlegables(resumenOpciones(stringResource(R.string.ap_tolerancia) to e.tolerancia), abrir = error?.campo == CampoAprox.TOLERANCIA) {
                    campo(R.string.ap_tolerancia, e.tolerancia, "ap_tolerancia", CampoAprox.TOLERANCIA) { onEntrada(e.copy(tolerancia = it)) }
                }
            }
        },
        resultado = {
            (estado.salida as? SalidaAprox.Terminada)?.let { Resultados(it, acciones) }

        },
    )
}

@Composable
private fun textoDelError(e: SalidaAprox.ErrorEntrada): String {
    val motivo = when (val m = e.motivo) {
        Motivo.Falta -> stringResource(R.string.rz_falta)
        Motivo.NoEsNumero -> stringResource(R.string.rz_no_numero)
        Motivo.NoEsEntero -> stringResource(R.string.rz_no_entero)
        is Motivo.Texto -> m.mensaje
    }
    return stringResource(R.string.rz_error_campo, stringResource(e.campo.nombre), motivo)
}

/** La aproximación escrita como en un libro. */
@Composable
private fun formula(v: Any?): String? = when (v) {
    is AproxTaylor -> {
        val t = if (v.centro == 0.0) "x" else "(x − ${v.centro.aTexto()})"
        "T(x) = " + FormulaPolinomio.texto(Polinomio.de(v.coeficientes), t)
    }
    is AproxPade -> {
        val t = if (v.centro == 0.0) "x" else "(x − ${v.centro.aTexto()})"
        "p(x) = ${FormulaPolinomio.texto(Polinomio.de(v.numerador), t)}\nq(x) = ${FormulaPolinomio.texto(Polinomio.de(v.denominador), t)}"
    }
    is AproxChebyshev -> stringResource(R.string.ap_formula_chebyshev, v.grado, v.a.aTexto(), v.b.aTexto())
    else -> null
}

@Composable
private fun Resultados(s: SalidaAprox.Terminada, acciones: AccionesAprox) {
    val t = textosRecursos()
    val entradas = s.entrada?.let { en ->
        listOfNotNull(
            R.string.ap_campo_metodo to t(en.metodo.nombreRes()), CampoAprox.FUNCION.nombre to en.funcion,
            if (en.metodo != MetodoAprox.CHEBYSHEV) CampoAprox.CENTRO.nombre to en.centro else null,
            CampoAprox.A.nombre to en.a, CampoAprox.B.nombre to en.b,
            when (en.metodo) { MetodoAprox.PADE -> CampoAprox.L.nombre to "${en.l} / ${en.m}"; else -> CampoAprox.GRADO.nombre to en.grado.ifBlank { "auto" } },
        )
    }.orEmpty()
    ResultadoModulo(s.resultado, s.duracionMs, sufijo = "_ap", guardar = acciones.guardar, informe = DatosInforme(R.string.mod_aproximacion, entradas, s.graficos.map { it.titulo to it.escena }), graficas = s.graficos.map { g -> GraficaResultado(stringResource(g.titulo), g.etiqueta) { alto -> LinePlot(g.escena, stringResource(R.string.rz_grafica_descripcion, stringResource(g.titulo)), Modifier.testTag(g.etiqueta), alto = alto) } }, hayDetalles = true) {
        val v = (s.resultado as? Resultado.Exito<*>)?.valor
        val p = s.presentacion
        if (v != null && p != null) {
            SeccionResultado(stringResource(R.string.ap_seccion_formula)) {
                formula(v)?.let { Text(it.conIndices(), style = EstiloNumerico, modifier = Modifier.testTag("ap_formula")) }
                p.errorMaximo?.let { Text(stringResource(R.string.ap_error_maximo, it.aTexto(), (p.enX ?: 0.0).aTexto()), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("ap_error_maximo")) }
                var guardando by remember { mutableStateOf(false) }
                if (p.expresion != null) {
                    OutlinedButton(onClick = { guardando = true }, modifier = Modifier.fillMaxWidth().testTag("ap_guardar_funcion")) { Text(stringResource(R.string.ap_guardar_funcion)) }
                } else {
                    Text(stringResource(R.string.ap_sin_formula, AproxChebyshev.GRADO_EXPRESION), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("ap_sin_formula"))
                }
                if (guardando) DialogoGuardarVariable(sugerencia = remember { acciones.nombreFuncion() }, onGuardar = acciones.onGuardarFuncion, onCerrar = { guardando = false })
            }
        }
        (s.resultado as? Resultado.Exito<*>)?.traza?.takeIf { it.filas.isNotEmpty() }?.let { traza ->
            SeccionResultado(stringResource(if (v is AproxTaylor) R.string.ap_tabla_taylor else R.string.ap_tabla_chebyshev), abiertaAlEmpezar = false) {
                TablaTraza(traza, primeraEntera = true, maxFilas = 80)
            }
        }
    }
}
