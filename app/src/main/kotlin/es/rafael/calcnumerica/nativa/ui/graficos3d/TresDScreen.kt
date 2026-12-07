package es.rafael.calcnumerica.nativa.ui.graficos3d

import es.rafael.calcnumerica.core.plataforma.toDouble
import java.lang.Math
import es.rafael.calcnumerica.core.formato.formatearRaiz
import es.rafael.calcnumerica.nativa.ui.componentes.GraficaResultado
import es.rafael.calcnumerica.nativa.ui.componentes.EjemploUi
import es.rafael.calcnumerica.nativa.ui.componentes.PantallaModulo
import es.rafael.calcnumerica.nativa.ui.componentes.resumenDe
import es.rafael.calcnumerica.nativa.ui.componentes.siUsa
import es.rafael.calcnumerica.nativa.ui.conSeparador
import es.rafael.calcnumerica.nativa.ui.componentes.CabeceraModulo
import es.rafael.calcnumerica.nativa.ui.Formularios
import es.rafael.calcnumerica.nativa.ui.RecordarFormulario
import es.rafael.calcnumerica.nativa.ui.paraInforme
import es.rafael.calcnumerica.nativa.ui.componentes.textosRecursos
import es.rafael.calcnumerica.nativa.informes.DatosInforme
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import es.rafael.calcnumerica.core.plot.Malla3D
import es.rafael.calcnumerica.core.plot.Flechas3D
import es.rafael.calcnumerica.nativa.ui.componentes.BotonExportarPngBytes
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.plot.Camara
import es.rafael.calcnumerica.core.plot.Curva3D
import es.rafael.calcnumerica.core.plot.Superficie3D
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.ui.componentes.SeccionEjemplos
import es.rafael.calcnumerica.core.interp.FormulaLegible
import es.rafael.calcnumerica.nativa.ui.componentes.AccionGuardar
import es.rafael.calcnumerica.nativa.ui.componentes.CampoTexto
import es.rafael.calcnumerica.nativa.ui.componentes.ResultadoModulo
import es.rafael.calcnumerica.nativa.ui.graficos.TemaGrafico
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
import es.rafael.calcnumerica.nativa.ui.viewModelConSesion
import java.util.Locale
import kotlin.math.PI

/** Módulo Gráficos 3D (SPEC §8): superficies z = f(x, y) y curvas (x(t), y(t), z(t)) con giro y zoom táctil. */
@Composable
fun TresDScreen(onVolver: () -> Unit, viewModel: TresDViewModel = viewModelConSesion { TresDViewModel(it) }) {
    val estado by viewModel.estado.collectAsState()
    RecordarFormulario(estado.entrada, Formularios.TRES_D, viewModel, viewModel::cambiar) // vuelve tras un cierre de la app en segundo plano
    androidx.compose.runtime.LaunchedEffect(Unit) { viewModel.recibirMetodo() } // fase 29B: el método elegido en la búsqueda
    TresDContenido(
        estado = estado,
        onEntrada = viewModel::cambiar,
        onCalcular = viewModel::calcular,
        onCancelar = viewModel::cancelar,
        onEjemplo = viewModel::ejemplo,
        onGirar = viewModel::girar,
        onAcercar = viewModel::acercar,
        onVistaInicial = viewModel::vistaInicial,
        guardar = AccionGuardar(viewModel::nombreSugerido, viewModel::guardarComoVariable),
        onVolver = onVolver,
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TresDContenido(
    estado: EstadoTresD,
    onEntrada: (EntradaTresD) -> Unit,
    onCalcular: () -> Unit,
    onCancelar: () -> Unit,
    onEjemplo: (EjemploTresD) -> Unit,
    onGirar: (Double, Double) -> Unit,
    onAcercar: (Double) -> Unit,
    onVistaInicial: () -> Unit,
    guardar: AccionGuardar?,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val e = estado.entrada
    val error = estado.salida as? SalidaTresD.ErrorEntrada
    @Composable
    fun campo(etiqueta: Int, valor: String, tag: String, culpable: CampoTresD, mod: Modifier = Modifier, alCambiar: (String) -> Unit) {
        CampoTexto(
            etiqueta = stringResource(etiqueta), valor = valor, etiquetaTest = tag, modifier = mod,
            mensajeError = error?.takeIf { it.campo == culpable }?.let { textoDelError(it) }, etiquetaError = "td_error_entrada", alCambiar = alCambiar,
        )
    }
    val ejemplos = EjemploTresD.entries
    PantallaModulo(
        titulo = stringResource(R.string.td_titulo), etiquetaPantalla = "pantalla_3d", prefijo = "td", textoCalcular = stringResource(R.string.td_dibujar),
        onVolver = onVolver, onCalcular = onCalcular, calculando = estado.enCurso, onCancelar = onCancelar,
        resumen = resumenDe(e.funcion.siUsa(e.tipo in setOf(TipoTresD.SUPERFICIE, TipoTresD.REVOLUCION, TipoTresD.IMPLICITA)), e.fx.siUsa(e.tipo in setOf(TipoTresD.PARAMETRICA, TipoTresD.CAMPO)), e.fy.siUsa(e.tipo in setOf(TipoTresD.PARAMETRICA, TipoTresD.CAMPO)), e.fz.siUsa(e.tipo in setOf(TipoTresD.PARAMETRICA, TipoTresD.CAMPO))), claveResultado = (estado.salida as? SalidaTresD.Terminada)?.takeIf { it.resultado is Resultado.Exito },
        modifier = modifier, abrirFormulario = error != null, etiquetaCalcular = "td_dibujar", textoCabecera = stringResource(R.string.td_dibujar),
        ejemplos = ejemplos.map { ej -> EjemploUi(stringResource(ej.nombre), "td_ej_${ej.name.lowercase()}", stringResource(ej.queMuestra)) { onEjemplo(ej) } },
        formulario = {
            // propuestas de A (A-027): los seis modos en una rejilla de 48 dp
            val tipos = TipoTresD.entries
            es.rafael.calcnumerica.nativa.ui.componentes.RejillaModos(tipos.size, "td_tipos") { k, mod ->
                val t = tipos[k]
                FilterChip(
                    selected = e.tipo == t, onClick = { onEntrada(e.copy(tipo = t)) },
                    label = { Text(stringResource(nombreTipo(t)), fontSize = 12.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.fillMaxWidth()) },
                    modifier = mod.testTag("td_tipo_${t.name.lowercase()}"),
                )
            }
            @Composable
            fun par(a: Int, va: String, ta: String, ca: CampoTresD, b: Int, vb: String, tb: String, cb: CampoTresD, fa: (String) -> EntradaTresD, fb: (String) -> EntradaTresD) =
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    campo(a, va, ta, ca, Modifier.weight(1f)) { onEntrada(fa(it)) }
                    campo(b, vb, tb, cb, Modifier.weight(1f)) { onEntrada(fb(it)) }
                }
            @Composable
            fun cajaCompleta() {
                par(R.string.td_x_min, e.xMin, "td_x_min", CampoTresD.X_MIN, R.string.td_x_max, e.xMax, "td_x_max", CampoTresD.X_MAX, { e.copy(xMin = it) }, { e.copy(xMax = it) })
                par(R.string.td_y_min, e.yMin, "td_y_min", CampoTresD.Y_MIN, R.string.td_y_max, e.yMax, "td_y_max", CampoTresD.Y_MAX, { e.copy(yMin = it) }, { e.copy(yMax = it) })
                par(R.string.td_z_min, e.zMin, "td_z_min", CampoTresD.Z_MIN, R.string.td_z_max, e.zMax, "td_z_max", CampoTresD.Z_MAX, { e.copy(zMin = it) }, { e.copy(zMax = it) })
            }
            when (e.tipo) {
                TipoTresD.PARAMETRICA -> {
                    campo(R.string.td_rx, e.fx, "td_fx", CampoTresD.FX) { onEntrada(e.copy(fx = it)) }
                    campo(R.string.td_ry, e.fy, "td_fy", CampoTresD.FY) { onEntrada(e.copy(fy = it)) }
                    campo(R.string.td_rz, e.fz, "td_fz", CampoTresD.FZ) { onEntrada(e.copy(fz = it)) }
                    par(R.string.td_u0, e.u0, "td_u0", CampoTresD.U0, R.string.td_u1, e.u1, "td_u1", CampoTresD.U1, { e.copy(u0 = it) }, { e.copy(u1 = it) })
                    par(R.string.td_v0, e.v0, "td_v0", CampoTresD.V0, R.string.td_v1, e.v1, "td_v1", CampoTresD.V1, { e.copy(v0 = it) }, { e.copy(v1 = it) })
                    campo(R.string.td_malla, e.malla, "td_malla", CampoTresD.MALLA) { onEntrada(e.copy(malla = it)) }
                }
                TipoTresD.REVOLUCION -> {
                    campo(R.string.td_perfil, e.funcion, "td_funcion", CampoTresD.FUNCION) { onEntrada(e.copy(funcion = it)) }
                    par(R.string.td_x_min, e.xMin, "td_x_min", CampoTresD.X_MIN, R.string.td_x_max, e.xMax, "td_x_max", CampoTresD.X_MAX, { e.copy(xMin = it) }, { e.copy(xMax = it) })
                    campo(R.string.td_malla, e.malla, "td_malla", CampoTresD.MALLA) { onEntrada(e.copy(malla = it)) }
                }
                TipoTresD.IMPLICITA -> {
                    campo(R.string.td_implicita, e.funcion, "td_funcion", CampoTresD.FUNCION) { onEntrada(e.copy(funcion = it)) }
                    cajaCompleta()
                    campo(R.string.td_cubos, e.malla, "td_malla", CampoTresD.MALLA) { onEntrada(e.copy(malla = it)) }
                }
                TipoTresD.CAMPO -> {
                    campo(R.string.td_campo_x, e.fx, "td_fx", CampoTresD.FX) { onEntrada(e.copy(fx = it)) }
                    campo(R.string.td_campo_y, e.fy, "td_fy", CampoTresD.FY) { onEntrada(e.copy(fy = it)) }
                    campo(R.string.td_campo_z, e.fz, "td_fz", CampoTresD.FZ) { onEntrada(e.copy(fz = it)) }
                    cajaCompleta()
                    campo(R.string.td_flechas, e.malla, "td_malla", CampoTresD.MALLA) { onEntrada(e.copy(malla = it)) }
                }
                else -> {}
            }
            if (e.tipo == TipoTresD.SUPERFICIE) {
                campo(R.string.td_funcion, e.funcion, "td_funcion", CampoTresD.FUNCION) { onEntrada(e.copy(funcion = it)) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    campo(R.string.td_x_min, e.xMin, "td_x_min", CampoTresD.X_MIN, Modifier.weight(1f)) { onEntrada(e.copy(xMin = it)) }
                    campo(R.string.td_x_max, e.xMax, "td_x_max", CampoTresD.X_MAX, Modifier.weight(1f)) { onEntrada(e.copy(xMax = it)) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    campo(R.string.td_y_min, e.yMin, "td_y_min", CampoTresD.Y_MIN, Modifier.weight(1f)) { onEntrada(e.copy(yMin = it)) }
                    campo(R.string.td_y_max, e.yMax, "td_y_max", CampoTresD.Y_MAX, Modifier.weight(1f)) { onEntrada(e.copy(yMax = it)) }
                }
                campo(R.string.td_malla, e.malla, "td_malla", CampoTresD.MALLA) { onEntrada(e.copy(malla = it)) }
            } else if (e.tipo == TipoTresD.CURVA) {
                campo(R.string.td_fx, e.fx, "td_fx", CampoTresD.FX) { onEntrada(e.copy(fx = it)) }
                campo(R.string.td_fy, e.fy, "td_fy", CampoTresD.FY) { onEntrada(e.copy(fy = it)) }
                campo(R.string.td_fz, e.fz, "td_fz", CampoTresD.FZ) { onEntrada(e.copy(fz = it)) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    campo(R.string.td_t0, e.t0, "td_t0", CampoTresD.T0, Modifier.weight(1f)) { onEntrada(e.copy(t0 = it)) }
                    campo(R.string.td_t1, e.t1, "td_t1", CampoTresD.T1, Modifier.weight(1f)) { onEntrada(e.copy(t1 = it)) }
                }
                campo(R.string.td_puntos, e.puntos, "td_puntos", CampoTresD.PUNTOS) { onEntrada(e.copy(puntos = it)) }
            }
        },
        resultado = {

            (estado.salida as? SalidaTresD.Terminada)?.let { s ->
                val valor = (s.resultado as? Resultado.Exito)?.valor
                // corrección tras la 30E: el dibujo en el carrusel común del resultado, como en los demás módulos (el giro con el dedo sigue siendo suyo)
                val graficas = if (valor is Superficie3D || valor is Curva3D || valor is Malla3D || valor is Flechas3D) listOf(
                    GraficaResultado(stringResource(R.string.td_titulo), "td_lienzo") { _ ->
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Lienzo3D(valor, estado.camara, onGirar, onAcercar, onVistaInicial)
                            BotonExportarPngBytes({ ExportarPng3D.bytes(valor, estado.camara) }, "grafico_3d.png", "td_exportar_png")
                            // propuestas de A (A-027): la cámara en una fila a lo ancho, de 48 dp
                            Row(Modifier.fillMaxWidth().testTag("td_camara"), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = onVistaInicial, modifier = Modifier.weight(2f).heightIn(min = 48.dp).testTag("td_vista_inicial")) { Text(stringResource(R.string.td_vista_inicial), maxLines = 1) }
                                OutlinedButton(onClick = { onAcercar(1.25) }, modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("td_acercar")) { Text(stringResource(R.string.td_mas)) }
                                OutlinedButton(onClick = { onAcercar(0.8) }, modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("td_alejar")) { Text(stringResource(R.string.td_menos)) }
                            }
                            Text(stringResource(R.string.td_gestos), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    },
                ) else emptyList()
                val escenaPdf = valor?.let { ExportarPng3D.escena(it, estado.camara) }
                ResultadoModulo(s.resultado, s.duracionMs, sufijo = "_td", guardar = guardar, graficas = graficas, informe = DatosInforme(R.string.mod_graficos_3d, s.entrada?.paraInforme(textosRecursos()).orEmpty(), listOfNotNull(escenaPdf?.let { R.string.td_titulo to it })))
            }

        },
    )
}

/** El lienzo: arrastrar gira (azimut y elevación), pellizcar acerca, doble toque vuelve a la vista inicial. */
@Composable
private fun Lienzo3D(valor: Any, camara: Camara, onGirar: (Double, Double) -> Unit, onAcercar: (Double) -> Unit, onVistaInicial: () -> Unit) {
    val temaGrafico = es.rafael.calcnumerica.nativa.ui.graficos.temaGraficoActual()
    val girar by rememberUpdatedState(onGirar)
    val acercar by rememberUpdatedState(onAcercar)
    val inicial by rememberUpdatedState(onVistaInicial)
    val formato = remember { { v: Double -> FormulaLegible.corto(v).conSeparador().replace('-', '−') } }
    val descripcion = stringResource(R.string.td_descripcion)
    val vista = "azimut %.0f°, elevación %.0f°, zoom %.2f".formatearRaiz(Math.toDegrees(camara.azimut), Math.toDegrees(camara.elevacion), camara.zoom)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val lado = min(maxWidth, 420.dp)
        Canvas(
            Modifier.fillMaxWidth().height(lado).testTag("td_lienzo")
                .semantics { contentDescription = descripcion; stateDescription = vista }
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        girar(-pan.x / size.width * PI, pan.y / size.height * PI)
                        if (zoom != 1f) acercar(zoom.toDouble())
                    }
                }
                .pointerInput(Unit) { detectTapGestures(onDoubleTap = { inicial() }) },
        ) {
            val (sup, cur) = ExportarPng3D.fotogramas(valor, camara)
            drawIntoCanvas { RenderizadorTresD.dibujar(it.nativeCanvas, sup, cur, size.width, size.height, density, temaGrafico, formato) }
        }
    }
}

private fun nombreTipo(t: TipoTresD): Int = when (t) {
    TipoTresD.SUPERFICIE -> R.string.td_superficie
    TipoTresD.CURVA -> R.string.td_curva
    TipoTresD.PARAMETRICA -> R.string.td_parametrica
    TipoTresD.REVOLUCION -> R.string.td_revolucion
    TipoTresD.IMPLICITA -> R.string.td_tipo_implicita
    TipoTresD.CAMPO -> R.string.td_tipo_campo
}

@Composable
private fun textoDelError(e: SalidaTresD.ErrorEntrada): String {
    val motivo = when (val m = e.motivo) {
        Motivo.Falta -> stringResource(R.string.rz_falta)
        Motivo.NoEsNumero -> stringResource(R.string.rz_no_numero)
        Motivo.NoEsEntero -> stringResource(R.string.rz_no_entero)
        is Motivo.Texto -> m.mensaje
    }
    return stringResource(R.string.rz_error_campo, stringResource(e.campo.nombre), motivo)
}
