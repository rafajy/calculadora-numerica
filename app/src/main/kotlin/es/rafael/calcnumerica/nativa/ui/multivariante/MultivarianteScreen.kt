package es.rafael.calcnumerica.nativa.ui.multivariante

import es.rafael.calcnumerica.core.plataforma.toDouble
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
import androidx.compose.material3.MaterialTheme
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
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.stats.Agrupamiento
import es.rafael.calcnumerica.core.stats.AnalisisComponentes
import es.rafael.calcnumerica.core.stats.InterpolacionPlano
import es.rafael.calcnumerica.core.plot.Camara
import es.rafael.calcnumerica.core.plot.Superficie3D
import es.rafael.calcnumerica.nativa.ui.graficos.TemaGrafico
import es.rafael.calcnumerica.nativa.ui.graficos3d.RenderizadorTresD
import es.rafael.calcnumerica.core.interp.FormulaLegible
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlin.math.PI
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
import es.rafael.calcnumerica.nativa.ui.paraInforme
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
import es.rafael.calcnumerica.nativa.ui.viewModelConSesion

/** Módulo «Multivariante» (fase 27E, nivel Avanzado). */
@Composable
fun MultivarianteScreen(onVolver: () -> Unit, viewModel: MultivarianteViewModel = viewModelConSesion { MultivarianteViewModel(it) }) {
    val estado by viewModel.estado.collectAsState()
    RecordarFormulario(estado.entrada, Formularios.MULTIVARIANTE, viewModel, viewModel::cambiar)
    MultivarianteContenido(estado, viewModel::cambiar, viewModel::calcular, viewModel::ejemplo, AccionGuardar(viewModel::nombreSugerido, viewModel::guardarComoVariable), onVolver)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MultivarianteContenido(
    estado: EstadoMultivariante,
    onEntrada: (EntradaMultivariante) -> Unit,
    onCalcular: () -> Unit,
    onEjemplo: (EjemploMultivariante) -> Unit,
    guardar: AccionGuardar?,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier,
    /** Fase 29C: el armazón lo pide; este cálculo no se cancela. */
    onCancelar: () -> Unit = {},
) {
    val e = estado.entrada
    val error = estado.salida as? SalidaMultivariante.ErrorEntrada
    @Composable
    fun campo(culpable: CampoMultivariante, valor: String, tag: String, mod: Modifier = Modifier, ayuda: Int? = null, alCambiar: (String) -> Unit) {
        CampoTexto(
            etiqueta = stringResource(culpable.nombre), valor = valor, etiquetaTest = tag, modifier = mod,
            mensajeError = error?.takeIf { it.campo == culpable }?.let { textoDelError(it) }, etiquetaError = "mv_error_entrada",
            ayuda = ayuda?.let { stringResource(it) }, alCambiar = alCambiar,
        )
    }
    PantallaModulo(
        titulo = stringResource(R.string.mod_multivariante), etiquetaPantalla = "pantalla_multivariante", prefijo = "mv", textoCalcular = stringResource(R.string.mv_calcular),
        onVolver = onVolver, onCalcular = onCalcular, calculando = estado.enCurso, onCancelar = onCancelar,
        resumen = resumenDe(e.datos.lineSequence().take(2).joinToString("; "), e.k), claveResultado = (estado.salida as? SalidaMultivariante.Terminada)?.takeIf { it.resultado is Resultado.Exito },
        modifier = modifier, abrirFormulario = error != null, usaAngulos = true,
        ejemplos = EjemploMultivariante.entries.map { ej -> EjemploUi(stringResource(ej.nombre), "mv_ej_${ej.name.lowercase()}", stringResource(ej.queMuestra)) { onEjemplo(ej) } },
        formulario = {
            Text(stringResource(R.string.mv_ayuda), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("mv_ayuda"))
            TituloParte(ParteFormulario.METODO)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("mv_operaciones")) {
                for (o in OperacionMultivariante.entries) FilterChip(
                    selected = e.operacion == o, onClick = { onEntrada(e.copy(operacion = o)) }, label = { Text(stringResource(o.nombre), fontSize = 12.sp, maxLines = 1) },
                    modifier = Modifier.testTag("mv_op_${o.name.lowercase()}"),
                )
            }
            EnlaceFicha(e.operacion.metodo)
            TituloParte(ParteFormulario.PROBLEMA)
            val op = e.operacion
            CampoTexto(
                etiqueta = stringResource(CampoMultivariante.DATOS.nombre), valor = e.datos, etiquetaTest = "mv_datos", modifier = Modifier.fillMaxWidth(), lineas = 6,
                mensajeError = error?.takeIf { it.campo == CampoMultivariante.DATOS }?.let { textoDelError(it) }, etiquetaError = "mv_error_entrada",
                ayuda = stringResource(if (op.enElPlano) R.string.mv_datos_ayuda_plano else R.string.mv_datos_ayuda), alCambiar = { onEntrada(e.copy(datos = it)) },
            )
            when (op) {
                OperacionMultivariante.PCA -> FilterChip(selected = e.estandarizar, onClick = { onEntrada(e.copy(estandarizar = !e.estandarizar)) }, label = { Text(stringResource(R.string.mv_estandarizar), fontSize = 12.sp) }, modifier = Modifier.testTag("mv_estandarizar"))
                OperacionMultivariante.KMEDIAS -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    campo(CampoMultivariante.K, e.k, "mv_k", Modifier.weight(1f)) { onEntrada(e.copy(k = it)) }
                    campo(CampoMultivariante.SEMILLA, e.semilla, "mv_semilla", Modifier.weight(1f)) { onEntrada(e.copy(semilla = it)) }
                }
                OperacionMultivariante.REGRESION -> campo(CampoMultivariante.GRADO, e.grado, "mv_grado") { onEntrada(e.copy(grado = it)) }
                else -> {}
            }
        },
        resultado = {
            (estado.salida as? SalidaMultivariante.Terminada)?.let { Resultados(it, guardar) }

        },
    )
}

@Composable
private fun textoDelError(e: SalidaMultivariante.ErrorEntrada): String {
    val motivo = when (val m = e.motivo) {
        Motivo.Falta -> stringResource(R.string.rz_falta)
        Motivo.NoEsNumero -> stringResource(R.string.rz_no_numero)
        Motivo.NoEsEntero -> stringResource(R.string.rz_no_entero)
        is Motivo.Texto -> m.mensaje
    }
    return stringResource(R.string.rz_error_campo, stringResource(e.campo.nombre), motivo)
}

@Composable
private fun Resultados(s: SalidaMultivariante.Terminada, guardar: AccionGuardar?) {
    val valor = (s.resultado as? Resultado.Exito)?.valor
    val graficasAntes = buildList {                    s.grafica?.escena?.let { g ->

                        add(GraficaResultado(stringResource(R.string.mv_grafica), "mv_grafica") { alto ->
                 Column {
                            LinePlot(g, stringResource(R.string.rz_grafica_descripcion, stringResource(R.string.mv_grafica)), Modifier.testTag("mv_grafica"), alto = alto)
                        }
                })
        }
    }
    ResultadoModulo(s.resultado, s.duracionMs, sufijo = "_mv", guardar = guardar, informe = DatosInforme(R.string.mod_multivariante, s.entrada?.paraInforme(textosRecursos()).orEmpty(), listOfNotNull(s.grafica?.escena?.let { R.string.mv_grafica to it })), graficas = graficasAntes, explicacion = {
            when (valor) {
                is AnalisisComponentes -> SeccionResultado(stringResource(R.string.mv_seccion_pca)) {
                    Column(Modifier.testTag("mv_varianza")) {
                        val acum = valor.acumulada
                        for (k in valor.proporcion.indices) Text(stringResource(R.string.mv_componente, k + 1, numero(100 * valor.proporcion[k]), numero(100 * acum[k])), style = MaterialTheme.typography.bodyMedium)
                    }
                }
                is Agrupamiento -> SeccionResultado(stringResource(R.string.mv_seccion_grupos)) {
                    Column(Modifier.testTag("mv_grupos")) {
                        val t = valor.tamanos
                        for (g in valor.centros.indices) Text(stringResource(R.string.mv_grupo, g + 1, t[g], valor.centros[g].joinToString("; ") { numero(it) }), style = MaterialTheme.typography.bodyMedium)
                        Text(stringResource(R.string.mv_inercia, numero(valor.inercia)), style = MaterialTheme.typography.bodySmall)
                    }
                }
                is InterpolacionPlano -> SeccionResultado(stringResource(R.string.mv_seccion_superficie)) {
                    Text(valor.formula, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("mv_formula"))
                    valor.r2?.let { Text(stringResource(R.string.mv_r2, numero(it)), style = MaterialTheme.typography.bodySmall) }
                }
                else -> {}
            }
            s.grafica?.superficie?.let { sup -> SeccionResultado(stringResource(R.string.mv_grafica_3d)) { Superficie(sup) } }
        })
}

private fun numero(v: Double): String = FormulaLegible.corto(v).replace('.', ',')

/** La superficie interpolada: arrastrar gira, pellizcar acerca y un doble toque vuelve a la vista inicial (como en Gráficos 3D). */
@Composable
private fun Superficie(sup: Superficie3D) {
    val temaGrafico = es.rafael.calcnumerica.nativa.ui.graficos.temaGraficoActual()
    var camara by remember { mutableStateOf(Camara.Inicial) }
    val actual by rememberUpdatedState(camara)
    val formato = remember { { v: Double -> numero(v) } }
    val descripcion = stringResource(R.string.mv_grafica_3d)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val lado = minOf(maxWidth, 420.dp)
        Canvas(
            Modifier.fillMaxWidth().height(lado).testTag("mv_superficie")
                .semantics { contentDescription = descripcion }
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        camara = actual.conGiro(-pan.x / size.width * PI, pan.y / size.height * PI).let { if (zoom != 1f) it.conZoom(zoom.toDouble()) else it }
                    }
                }
                .pointerInput(Unit) { detectTapGestures(onDoubleTap = { camara = Camara.Inicial }) },
        ) {
            val f = sup.fotograma(camara)
            drawIntoCanvas { RenderizadorTresD.dibujar(it.nativeCanvas, f, null, size.width, size.height, density, temaGrafico, formato) }
        }
    }
}
