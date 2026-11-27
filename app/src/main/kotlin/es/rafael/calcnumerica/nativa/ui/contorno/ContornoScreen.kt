package es.rafael.calcnumerica.nativa.ui.contorno

import es.rafael.calcnumerica.nativa.ui.componentes.resumenDe
import es.rafael.calcnumerica.nativa.ui.componentes.GraficaResultado
import es.rafael.calcnumerica.nativa.ui.componentes.ResultadoModulo
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.nativa.ui.componentes.EjemploUi
import es.rafael.calcnumerica.nativa.ui.componentes.PantallaModulo
import es.rafael.calcnumerica.nativa.ui.componentes.EnlaceFicha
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Traza
import es.rafael.calcnumerica.core.plot.Graficos2D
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

/** Página de problemas de contorno (SPEC §14), separada de las EDO de valor inicial y con sus propios parámetros. */
@Composable
fun ContornoScreen(onVolver: () -> Unit, viewModel: ContornoViewModel = viewModelConSesion { ContornoViewModel(it) }) {
    val estado by viewModel.estado.collectAsState()
    RecordarFormulario(estado.entrada, Formularios.CONTORNO, viewModel, viewModel::cambiar) // vuelve tras un cierre de la app en segundo plano
    androidx.compose.runtime.LaunchedEffect(Unit) { viewModel.recibirMetodo() } // fase 29B: el método elegido en la búsqueda
    ContornoContenido(
        estado = estado,
        onEntrada = viewModel::cambiar,
        onCalcular = viewModel::calcular,
        onCancelar = viewModel::cancelar,
        onEjemplo = viewModel::ejemplo,
        guardar = AccionGuardar(viewModel::nombreSugerido, viewModel::guardarComoVariable),
        onVolver = onVolver,
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ContornoContenido(
    estado: EstadoContorno,
    onEntrada: (EntradaContorno) -> Unit,
    onCalcular: () -> Unit,
    onCancelar: () -> Unit,
    onEjemplo: (EjemploContorno) -> Unit,
    guardar: AccionGuardar?,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val e = estado.entrada
    val error = estado.salida as? SalidaContorno.ErrorEntrada
    val disparo = e.metodo == MetodoId.BVP_DISPARO
    @Composable
    fun campo(etiqueta: Int, valor: String, tag: String, culpable: CampoContorno, mod: Modifier = Modifier, ayuda: Int? = null, alCambiar: (String) -> Unit) {
        CampoTexto(
            etiqueta = stringResource(etiqueta), valor = valor, etiquetaTest = tag, modifier = mod,
            mensajeError = error?.takeIf { it.campo == culpable }?.let { textoDelError(it) }, etiquetaError = "ct_error_entrada",
            // fase 18C: la tecla ′ en g(t, y, y′) del disparo
            ayuda = ayuda?.let { stringResource(it) }, prima = culpable == CampoContorno.G, alCambiar = alCambiar,
        )
    }
    @Composable
    fun extremo(titulo: Int, prefijo: String, c: EntradaCondicion, culpable: CampoContorno, cambiar: (EntradaCondicion) -> Unit) {
        Text(stringResource(titulo), style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (t in TipoCondicion.entries) {
                FilterChip(
                    selected = c.tipo == t, onClick = { cambiar(c.copy(tipo = t)) },
                    label = { Text(stringResource(when (t) { TipoCondicion.DIRICHLET -> R.string.ct_dirichlet; TipoCondicion.NEUMANN -> R.string.ct_neumann; TipoCondicion.ROBIN -> R.string.ct_robin }), fontSize = 12.sp) },
                    modifier = Modifier.testTag("${prefijo}_${t.name.lowercase()}"),
                )
            }
        }
        when (c.tipo) {
            TipoCondicion.DIRICHLET -> campo(R.string.ct_valor_y, c.valor, "${prefijo}_valor", culpable) { cambiar(c.copy(valor = it)) }
            TipoCondicion.NEUMANN -> campo(R.string.ct_valor_dy, c.valor, "${prefijo}_valor", culpable) { cambiar(c.copy(valor = it)) }
            TipoCondicion.ROBIN -> {
                Text(stringResource(R.string.ct_robin_forma), style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    campo(R.string.ct_cy, c.cy, "${prefijo}_cy", culpable, Modifier.weight(1f)) { cambiar(c.copy(cy = it)) }
                    campo(R.string.ct_cd, c.cd, "${prefijo}_cd", culpable, Modifier.weight(1f)) { cambiar(c.copy(cd = it)) }
                    campo(R.string.ct_gamma, c.gamma, "${prefijo}_gamma", culpable, Modifier.weight(1f)) { cambiar(c.copy(gamma = it)) }
                }
            }
        }
    }
    val ejemplos = EjemploContorno.entries.filter { ej -> ej.metodo == null || Niveles.ve(LocalNivel.current, ej.metodo) }
    PantallaModulo(
        titulo = stringResource(R.string.ct_titulo), etiquetaPantalla = "pantalla_contorno", prefijo = "ct", textoCalcular = stringResource(R.string.ct_calcular),
        onVolver = onVolver, onCalcular = onCalcular, calculando = estado.enCurso, onCancelar = onCancelar,
        resumen = resumenDe(e.g.ifBlank { null }, "[${e.a}, ${e.b}]", stringResource(e.metodo.nombreRes())), claveResultado = (estado.salida as? SalidaContorno.Terminada)?.takeIf { it.resultado is Resultado.Exito },
        modifier = modifier, abrirFormulario = error != null,
        ejemplos = ejemplos.map { ej -> EjemploUi(stringResource(ej.nombre), "ct_ej_${ej.name.lowercase()}", stringResource(ej.queMuestra)) { onEjemplo(ej) } },
        formulario = {
            TituloParte(ParteFormulario.PROBLEMA)
            if (disparo) {
                campo(R.string.ct_g, e.g, "ct_g", CampoContorno.G, ayuda = R.string.ct_g_ayuda) { onEntrada(e.copy(g = it)) }
            } else {
                Text(stringResource(R.string.ct_forma_lineal), style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    campo(R.string.ct_p, e.p, "ct_p", CampoContorno.P, Modifier.weight(1f)) { onEntrada(e.copy(p = it)) }
                    campo(R.string.ct_q, e.q, "ct_q", CampoContorno.Q, Modifier.weight(1f)) { onEntrada(e.copy(q = it)) }
                    campo(R.string.ct_r, e.r, "ct_r", CampoContorno.R_, Modifier.weight(1f)) { onEntrada(e.copy(r = it)) }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                campo(R.string.ct_a, e.a, "ct_a", CampoContorno.A, Modifier.weight(1f)) { onEntrada(e.copy(a = it)) }
                campo(R.string.ct_b, e.b, "ct_b", CampoContorno.B, Modifier.weight(1f)) { onEntrada(e.copy(b = it)) }
            }
            extremo(R.string.ct_en_a, "ct_a_cond", e.izquierda, CampoContorno.IZQUIERDA) { onEntrada(e.copy(izquierda = it)) }
            extremo(R.string.ct_en_b, "ct_b_cond", e.derecha, CampoContorno.DERECHA) { onEntrada(e.copy(derecha = it)) }
            campo(R.string.ct_evaluar, e.evaluar, "ct_evaluar", CampoContorno.EVALUAR) { onEntrada(e.copy(evaluar = it)) }
            TituloParte(ParteFormulario.METODO)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (m in METODOS_CONTORNO.delNivel()) FilterChip(selected = e.metodo == m, onClick = { onEntrada(e.copy(metodo = m)) }, label = { Text(stringResource(m.nombreRes()), fontSize = 12.sp, maxLines = 1) }, modifier = Modifier.testTag("ct_metodo_${m.name.lowercase()}"))
            }
            Text(stringResource(if (disparo) R.string.ct_ayuda_disparo else R.string.ct_ayuda_diferencias), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("ct_ayuda"))
            EnlaceFicha(e.metodo)
            campo(R.string.ct_n, e.n, "ct_n", CampoContorno.N, ayuda = if (disparo) R.string.ct_n_ayuda_disparo else R.string.ct_n_ayuda) { onEntrada(e.copy(n = it)) }
            if (disparo) {
                OpcionesPlegables(
                    resumenOpciones(stringResource(R.string.ct_rtol) to e.rtol, stringResource(R.string.ct_estimacion) to e.estimacion),
                    abrir = error?.campo == CampoContorno.RTOL || error?.campo == CampoContorno.ESTIMACION,
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        campo(R.string.ct_rtol, e.rtol, "ct_rtol", CampoContorno.RTOL, Modifier.weight(1f)) { onEntrada(e.copy(rtol = it)) }
                        campo(R.string.ct_estimacion, e.estimacion, "ct_estimacion", CampoContorno.ESTIMACION, Modifier.weight(1f)) { onEntrada(e.copy(estimacion = it)) }
                    }
                    Text(stringResource(R.string.ct_estimacion_ayuda), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
        resultado = {

            (estado.salida as? SalidaContorno.Terminada)?.let { Resultados(it, guardar) }

        },
    )
}

@Composable
private fun textoDelError(e: SalidaContorno.ErrorEntrada): String {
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
private fun Resultados(s: SalidaContorno.Terminada, guardar: AccionGuardar?) {
    val informe = DatosInforme(R.string.mod_contorno, s.entrada?.paraInforme(textosRecursos()).orEmpty(), listOfNotNull(s.presentacion?.escena?.let { R.string.ct_grafica to it }))
    // fase 29C: la gráfica de y e y′, en el carrusel
    val graficas = listOfNotNull(
        s.presentacion?.escena?.let { esc ->
            GraficaResultado(stringResource(R.string.ct_grafica), "ct_grafica") { alto ->
                Column {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.testTag("ct_leyenda")) {
                        Text(stringResource(R.string.ct_leyenda_y), color = Color(Graficos2D.color(0)), fontSize = 13.sp)
                        Text(stringResource(R.string.ct_leyenda_dy), color = Color(Graficos2D.color(1)), fontSize = 13.sp)
                    }
                    LinePlot(esc, stringResource(R.string.rz_grafica_descripcion, stringResource(R.string.ct_grafica)), Modifier.testTag("ct_grafica"), alto = alto)
                }
            }
        },
    )
    ResultadoModulo(s.resultado, s.duracionMs, sufijo = "_ct", guardar = guardar, informe = informe, graficas = graficas, hayDetalles = true) {
        val p = s.presentacion ?: return@ResultadoModulo
        SeccionResultado(stringResource(R.string.ct_tabla)) {
            TablaTraza(Traza(p.tabla.columnas, List(p.tabla.numFilas) { p.tabla.fila(it) }), Modifier.testTag("ct_tabla"), primeraEntera = false, maxFilas = 60)
        }
    }
}
