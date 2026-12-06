package es.rafael.calcnumerica.nativa.ui.iteraciones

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
import es.rafael.calcnumerica.core.series.Bifurcacion
import es.rafael.calcnumerica.core.series.Estabilidad
import es.rafael.calcnumerica.core.series.ComportamientoRecurrencia
import es.rafael.calcnumerica.core.series.Orbita
import es.rafael.calcnumerica.core.series.Recurrencia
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
import es.rafael.calcnumerica.nativa.ui.componentes.cifras
import es.rafael.calcnumerica.nativa.ui.componentes.textosRecursos
import es.rafael.calcnumerica.nativa.ui.conIndices
import es.rafael.calcnumerica.nativa.ui.graficos.LinePlot
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
import es.rafael.calcnumerica.nativa.ui.viewModelConSesion

/** Módulo Iteraciones (fase 19H). */
@Composable
fun IteracionesScreen(onVolver: () -> Unit, viewModel: IteracionesViewModel = viewModelConSesion { IteracionesViewModel(it) }) {
    val estado by viewModel.estado.collectAsState()
    RecordarFormulario(estado.entrada, Formularios.ITERACIONES, viewModel, viewModel::cambiar) // vuelve tras un cierre de la app en segundo plano
    IteracionesContenido(estado, viewModel::cambiar, viewModel::calcular, viewModel::cancelar, viewModel::ejemploActual, AccionGuardar(viewModel::nombreSugerido, viewModel::guardarComoVariable), onVolver, onEjemploDe = { viewModel.ejemplo(it) })
}

internal fun OperacionIteracion.nombreRes(): Int = when (this) {
    OperacionIteracion.ORBITA -> R.string.it_op_orbita
    OperacionIteracion.BIFURCACION -> R.string.it_op_bifurcacion
    OperacionIteracion.RECURRENCIA -> R.string.it_op_recurrencia
    OperacionIteracion.RECURRENCIA_MATRICIAL -> R.string.it_op_recurrencia_matricial
}

private fun OperacionIteracion.ayudaRes(): Int = when (this) {
    OperacionIteracion.ORBITA -> R.string.it_ayuda_orbita
    OperacionIteracion.BIFURCACION -> R.string.it_ayuda_bifurcacion
    OperacionIteracion.RECURRENCIA -> R.string.it_ayuda_recurrencia
    OperacionIteracion.RECURRENCIA_MATRICIAL -> R.string.it_ayuda_recurrencia_matricial
}

private fun CampoIteracion.etiquetaRes(): Int = when (this) {
    CampoIteracion.FUNCION -> R.string.it_funcion
    CampoIteracion.PARAMETRO -> R.string.it_r
    CampoIteracion.X0 -> R.string.it_x0
    CampoIteracion.N -> R.string.it_n
    CampoIteracion.DESDE -> R.string.it_desde
    CampoIteracion.HASTA -> R.string.it_hasta
    CampoIteracion.R_DESDE -> R.string.it_r_desde
    CampoIteracion.R_HASTA -> R.string.it_r_hasta
    CampoIteracion.VALORES_R -> R.string.it_valores_r
    CampoIteracion.TRANSITORIO -> R.string.it_transitorio
    CampoIteracion.PUNTOS -> R.string.it_puntos
    CampoIteracion.COEFICIENTES -> R.string.it_coeficientes
    CampoIteracion.INICIALES -> R.string.it_iniciales
    CampoIteracion.MATRIZ -> R.string.it_matriz
    CampoIteracion.VECTOR_X0 -> R.string.it_vector_x0
}

private fun EntradaIteraciones.con(c: CampoIteracion, v: String): EntradaIteraciones = when (c) {
    CampoIteracion.FUNCION -> copy(funcion = v); CampoIteracion.PARAMETRO -> copy(r = v); CampoIteracion.X0 -> copy(x0 = v); CampoIteracion.N -> copy(n = v)
    CampoIteracion.DESDE -> copy(desde = v); CampoIteracion.HASTA -> copy(hasta = v); CampoIteracion.R_DESDE -> copy(rDesde = v)
    CampoIteracion.R_HASTA -> copy(rHasta = v); CampoIteracion.VALORES_R -> copy(valoresR = v); CampoIteracion.TRANSITORIO -> copy(transitorio = v)
    CampoIteracion.PUNTOS -> copy(puntos = v)
    CampoIteracion.COEFICIENTES -> copy(coeficientes = v); CampoIteracion.INICIALES -> copy(iniciales = v); CampoIteracion.MATRIZ -> copy(matriz = v)
    CampoIteracion.VECTOR_X0 -> copy(vectorX0 = v)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun IteracionesContenido(
    estado: EstadoIteraciones,
    onEntrada: (EntradaIteraciones) -> Unit,
    onCalcular: () -> Unit,
    onCancelar: () -> Unit,
    onEjemplo: () -> Unit,
    guardar: AccionGuardar?,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier,
    /** Fase 29D: los ejemplos con nombre. */
    onEjemploDe: (EjemploIteracionesNombrado) -> Unit = {},
) {
    val e = estado.entrada
    val error = estado.salida as? SalidaIteraciones.ErrorEntrada
    @Composable
    fun campo(c: CampoIteracion, ayuda: Int? = null, mod: Modifier = Modifier) {
        CampoTexto(
            etiqueta = stringResource(c.etiquetaRes()), valor = e.valor(c), etiquetaTest = "it_${c.name.lowercase()}", modifier = mod,
            mensajeError = error?.takeIf { it.campo == c }?.let { textoDelError(it) }, etiquetaError = "it_error_entrada", ayuda = ayuda?.let { stringResource(it) },
            alCambiar = { onEntrada(e.con(c, it)) },
        )
    }
    PantallaModulo(
        titulo = stringResource(R.string.it_titulo), etiquetaPantalla = "pantalla_iteraciones", prefijo = "it", textoCalcular = stringResource(R.string.cabecera_calcular),
        onVolver = onVolver, onCalcular = onCalcular, calculando = estado.enCurso, onCancelar = onCancelar,
        resumen = e.operacion.campos().let { c -> resumenDe(e.funcion.siUsa(CampoIteracion.FUNCION in c), e.x0.siUsa(CampoIteracion.X0 in c), e.r.siUsa(CampoIteracion.PARAMETRO in c)) }, claveResultado = (estado.salida as? SalidaIteraciones.Terminada)?.takeIf { it.resultado is Resultado.Exito },
        modifier = modifier, abrirFormulario = error != null,
        ejemplos = listOf(EjemploUi(stringResource(R.string.pm_ej_actual), "it_ejemplo", stringResource(R.string.pm_ej_actual_qm)) { onEjemplo() }) + EjemploIteracionesNombrado.entries.map { ej -> EjemploUi(stringResource(ej.nombre), "it_ej_${ej.name.lowercase()}", stringResource(ej.queMuestra)) { onEjemploDe(ej) } },
        formulario = {
            TituloParte(ParteFormulario.METODO)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("it_operaciones")) {
                for (op in OperacionIteracion.entries) {
                    FilterChip(selected = e.operacion == op, onClick = { onEntrada(e.copy(operacion = op)) }, label = { Text(stringResource(op.nombreRes())) }, modifier = Modifier.testTag("it_op_${op.name.lowercase()}"))
                }
            }
            Text(stringResource(e.operacion.ayudaRes()).conIndices(), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("it_ayuda"))
            TituloParte(ParteFormulario.PROBLEMA)
            val lineal = e.operacion == OperacionIteracion.RECURRENCIA || e.operacion == OperacionIteracion.RECURRENCIA_MATRICIAL
            if (!lineal) campo(CampoIteracion.FUNCION, R.string.it_funcion_ayuda)
            when (e.operacion) {
                OperacionIteracion.ORBITA -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        campo(CampoIteracion.PARAMETRO, mod = Modifier.weight(1f))
                        campo(CampoIteracion.X0, mod = Modifier.weight(1f))
                        campo(CampoIteracion.N, mod = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        campo(CampoIteracion.DESDE, mod = Modifier.weight(1f))
                        campo(CampoIteracion.HASTA, mod = Modifier.weight(1f))
                    }
                    Text(stringResource(R.string.it_ventana_ayuda), style = MaterialTheme.typography.bodySmall)
                }
                OperacionIteracion.BIFURCACION -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        campo(CampoIteracion.X0, mod = Modifier.weight(1f))
                        campo(CampoIteracion.R_DESDE, mod = Modifier.weight(1f))
                        campo(CampoIteracion.R_HASTA, mod = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        campo(CampoIteracion.VALORES_R, mod = Modifier.weight(1f))
                        campo(CampoIteracion.TRANSITORIO, mod = Modifier.weight(1f))
                        campo(CampoIteracion.PUNTOS, mod = Modifier.weight(1f))
                    }
                    Text(stringResource(R.string.it_bifurcacion_campos_ayuda), style = MaterialTheme.typography.bodySmall)
                }
                // fase 28E
                OperacionIteracion.RECURRENCIA -> {
                    campo(CampoIteracion.COEFICIENTES, R.string.it_coeficientes_ayuda)
                    campo(CampoIteracion.INICIALES, R.string.it_iniciales_ayuda)
                    campo(CampoIteracion.N)
                }
                OperacionIteracion.RECURRENCIA_MATRICIAL -> {
                    campo(CampoIteracion.MATRIZ, R.string.it_matriz_ayuda)
                    campo(CampoIteracion.VECTOR_X0)
                    campo(CampoIteracion.N)
                }
            }
        },
        resultado = {
            (estado.salida as? SalidaIteraciones.Terminada)?.let { Resultados(it, guardar) }

        },
    )
}

@Composable
private fun textoDelError(e: SalidaIteraciones.ErrorEntrada): String {
    val motivo = when (val m = e.motivo) {
        Motivo.Falta -> stringResource(R.string.rz_falta)
        Motivo.NoEsNumero -> stringResource(R.string.rz_no_numero)
        Motivo.NoEsEntero -> stringResource(R.string.rz_no_entero)
        is Motivo.Texto -> m.mensaje
    }
    return stringResource(R.string.rz_error_campo, stringResource(e.campo.nombre), motivo)
}

@Composable
private fun Estabilidad.texto(): String = stringResource(
    when (this) {
        Estabilidad.ESTABLE -> R.string.it_estable
        Estabilidad.INESTABLE -> R.string.it_inestable
        Estabilidad.INDIFERENTE -> R.string.it_indiferente
        Estabilidad.DESCONOCIDA -> R.string.it_desconocida
    },
)

/** Las líneas del análisis de una órbita: cada punto fijo con g′ y su estabilidad, el ciclo con μ y λ con lo que significa. */
@Composable
private fun lineasOrbita(o: Orbita): List<Pair<String, String>> = buildList {
    val sinDato = stringResource(R.string.res_sin_dato)
    o.puntosFijos.forEachIndexed { k, p ->
        add("it_fijo_$k" to stringResource(R.string.it_linea_fijo, p.x.cifras(), p.derivada?.cifras() ?: sinDato, p.estabilidad.texto()))
    }
    o.ciclo?.let { c ->
        val texto = if (c.periodo == 1) stringResource(R.string.it_linea_converge, c.puntos[0].cifras(), c.multiplicador?.cifras() ?: sinDato, c.estabilidad.texto())
        else stringResource(R.string.it_linea_ciclo, c.periodo, c.puntos.joinToString("; ") { it.cifras() }, c.multiplicador?.cifras() ?: sinDato, c.estabilidad.texto())
        add("it_ciclo" to texto)
    }
    val lambda = o.lyapunov
    when {
        lambda != null -> add("it_lyapunov" to stringResource(if (lambda > 0) R.string.it_linea_lyapunov_caos else R.string.it_linea_lyapunov_periodico, lambda.cifras()))
        o.superestable -> add("it_lyapunov" to stringResource(R.string.it_linea_lyapunov_menos_infinito))
    }
}

@Composable
private fun lineasBifurcacion(b: Bifurcacion): List<Pair<String, String>> =
    b.cambios.mapIndexed { k, c -> "it_cambio_$k" to stringResource(R.string.it_linea_cambio, c.de, c.a, c.rDesde.cifras(), c.rHasta.cifras()) }

/** Fase 28E: ρ y lo que implica, y la fórmula cerrada de cada componente. */
@Composable
private fun lineasRecurrencia(r: Recurrencia): List<Pair<String, String>> = buildList {
    add(
        "it_radio" to stringResource(
            when (r.comportamiento) {
                ComportamientoRecurrencia.CONVERGE_A_CERO -> R.string.it_linea_radio_converge
                ComportamientoRecurrencia.DIVERGE -> R.string.it_linea_radio_diverge
                ComportamientoRecurrencia.ACOTADA -> R.string.it_linea_radio_acotada
                ComportamientoRecurrencia.CRECE_POLINOMICAMENTE -> R.string.it_linea_radio_polinomica
            },
            r.radio.cifras(),
        ),
    )
    if (r.formula.isEmpty()) add("it_sin_formula" to stringResource(R.string.it_linea_sin_formula))
    r.formula.forEachIndexed { k, f -> add("it_formula_$k" to f) }
}

@Composable
private fun Resultados(s: SalidaIteraciones.Terminada, guardar: AccionGuardar?) {
    val t = textosRecursos()
    val exito = s.resultado as? Resultado.Exito<*>
    val lineas = when (val v = exito?.valor) {
        is Orbita -> lineasOrbita(v)
        is Bifurcacion -> lineasBifurcacion(v)
        is Recurrencia -> lineasRecurrencia(v)
        else -> emptyList()
    }
    val entradas = s.entrada?.let { en -> listOf(R.string.it_campo_operacion to t(en.operacion.nombreRes())) + en.operacion.campos().map { c -> c.nombre to en.valor(c) } }.orEmpty()
    ResultadoModulo(
        s.resultado, s.duracionMs, sufijo = "_it", guardar = guardar,
        informe = DatosInforme(R.string.mod_iteraciones, entradas, s.graficos.map { it.titulo to it.escena }, notas = lineas.map { it.second }), graficas = s.graficos.map { g -> GraficaResultado(stringResource(g.titulo), g.etiqueta) { alto -> LinePlot(g.escena, stringResource(R.string.rz_grafica_descripcion, stringResource(g.titulo)), Modifier.testTag(g.etiqueta), alto = alto) } }, hayDetalles = true) {
        if (lineas.isNotEmpty() || exito?.valor is Bifurcacion) {
            SeccionResultado(stringResource(if (s.operacion == OperacionIteracion.BIFURCACION) R.string.it_cambios else R.string.it_analisis)) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.testTag("it_analisis")) {
                    if (lineas.isEmpty()) Text(stringResource(R.string.it_sin_cambios), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("it_sin_cambios"))
                    for ((tag, linea) in lineas) Text(linea.conIndices(), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag(tag))
                }
            }
        }
        s.resultado.traza?.takeIf { it.filas.isNotEmpty() }?.let { traza ->
            val bif = s.operacion == OperacionIteracion.BIFURCACION
            SeccionResultado(stringResource(if (bif) R.string.it_tabla_bifurcacion else R.string.it_tabla_orbita), abiertaAlEmpezar = false) {
                TablaTraza(traza, primeraEntera = !bif, maxFilas = 200, exportar = if (bif) "bifurcacion.csv" else if (s.operacion == OperacionIteracion.ORBITA) "iteraciones.csv" else "recurrencia.csv")
            }
        }
    }
}
