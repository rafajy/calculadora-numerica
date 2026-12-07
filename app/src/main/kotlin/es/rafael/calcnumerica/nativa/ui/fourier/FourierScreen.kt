package es.rafael.calcnumerica.nativa.ui.fourier

import es.rafael.calcnumerica.nativa.plataforma.DespachadorES
import es.rafael.calcnumerica.nativa.ui.componentes.resumenDe
import es.rafael.calcnumerica.nativa.ui.componentes.siUsa
import es.rafael.calcnumerica.nativa.ui.componentes.GraficaResultado
import es.rafael.calcnumerica.nativa.ui.componentes.ResultadoModulo
import es.rafael.calcnumerica.nativa.ui.componentes.EjemploUi
import es.rafael.calcnumerica.nativa.ui.componentes.PantallaModulo
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Traza
import es.rafael.calcnumerica.core.signal.Espectro
import es.rafael.calcnumerica.core.signal.SenalFiltrada
import es.rafael.calcnumerica.core.signal.TipoFiltro
import es.rafael.calcnumerica.core.signal.Ventana
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.informes.DatosInforme
import es.rafael.calcnumerica.nativa.plataforma.ArchivoNoLegible
import es.rafael.calcnumerica.nativa.plataforma.Documentos
import es.rafael.calcnumerica.nativa.plataforma.rememberAbrirDocumento
import es.rafael.calcnumerica.nativa.ui.Formularios
import es.rafael.calcnumerica.nativa.ui.RecordarFormulario
import es.rafael.calcnumerica.nativa.ui.aTexto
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
import es.rafael.calcnumerica.nativa.ui.csv.DialogoImportarCsv
import es.rafael.calcnumerica.nativa.ui.graficos.LinePlot
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
import es.rafael.calcnumerica.nativa.ui.viewModelConSesion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Módulo Fourier y señales (fase 17F). */
@Composable
fun FourierScreen(onVolver: () -> Unit, viewModel: FourierViewModel = viewModelConSesion { FourierViewModel(it) }) {
    val estado by viewModel.estado.collectAsState()
    RecordarFormulario(estado.entrada, Formularios.FOURIER, viewModel, viewModel::cambiar) // vuelve tras un cierre de la app en segundo plano
    androidx.compose.runtime.LaunchedEffect(Unit) { viewModel.recibirMetodo() } // fase 29B: el método elegido en la búsqueda
    LaunchedEffect(Unit) { viewModel.recibirApertura() } // fase 28G: lo que otro módulo dejó con «Abrir en…»
    val resolver = LocalContext.current.contentResolver
    val ambito = rememberCoroutineScope()
    var csvLeido by remember { mutableStateOf<String?>(null) }
    var errorArchivo by remember { mutableStateOf<String?>(null) }
    val abrirCsv = rememberAbrirDocumento(arrayOf("text/csv", "text/comma-separated-values", "text/plain", "application/vnd.ms-excel", "*/*")) { uri ->
        if (uri != null) {
            ambito.launch {
                try {
                    csvLeido = withContext(DespachadorES) { Documentos.leerTexto(resolver, uri) }
                    errorArchivo = null
                } catch (e: ArchivoNoLegible) {
                    errorArchivo = e.message
                }
            }
        }
    }
    FourierContenido(
        estado, viewModel::cambiar, viewModel::calcular, viewModel::cancelar, viewModel::ejemploActual, onVolver,
        guardar = AccionGuardar({ viewModel.nombreSugerido() }, viewModel::guardarComoVariable),
        onImportarCsv = abrirCsv, errorArchivo = errorArchivo,
        onEjemploDe = { viewModel.ejemplo(it) },
    )
    csvLeido?.let { texto ->
        DialogoImportarCsv(texto = texto, sugerencia = viewModel.nombreSugerido("datos"), onGuardar = viewModel::guardarDatosImportados, onCerrar = { csvLeido = null })
    }
}

internal fun OperacionFourier.nombreRes(): Int = when (this) {
    OperacionFourier.ESPECTRO -> R.string.fo_op_espectro
    OperacionFourier.FILTRO -> R.string.fo_op_filtro
    OperacionFourier.DFT -> R.string.fo_op_dft
    OperacionFourier.FIR -> R.string.fo_op_fir
    OperacionFourier.IIR -> R.string.fo_op_iir
    OperacionFourier.CONVOLUCION -> R.string.fo_op_convolucion
    OperacionFourier.ESPECTROGRAMA -> R.string.fo_op_espectrograma
    OperacionFourier.ONDICULAS -> R.string.fo_op_ondiculas
}

internal fun es.rafael.calcnumerica.core.signal.TipoFiltroDigital.nombreRes(): Int = when (this) {
    es.rafael.calcnumerica.core.signal.TipoFiltroDigital.PASO_BAJO -> R.string.fo_filtro_bajo
    es.rafael.calcnumerica.core.signal.TipoFiltroDigital.PASO_ALTO -> R.string.fo_filtro_alto
    es.rafael.calcnumerica.core.signal.TipoFiltroDigital.PASO_BANDA -> R.string.fo_filtro_banda
    es.rafael.calcnumerica.core.signal.TipoFiltroDigital.BANDA_ELIMINADA -> R.string.fo_filtro_eliminada
}

private fun OperacionFourier.ayudaRes(): Int = when (this) {
    OperacionFourier.ESPECTRO -> R.string.fo_ayuda_espectro
    OperacionFourier.FILTRO -> R.string.fo_ayuda_filtro
    OperacionFourier.DFT -> R.string.fo_ayuda_dft
    OperacionFourier.FIR -> R.string.fo_ayuda_fir
    OperacionFourier.IIR -> R.string.fo_ayuda_iir
    OperacionFourier.CONVOLUCION -> R.string.fo_ayuda_convolucion
    OperacionFourier.ESPECTROGRAMA -> R.string.fo_ayuda_espectrograma
    OperacionFourier.ONDICULAS -> R.string.fo_ayuda_ondiculas
}

internal fun Ventana.nombreRes(): Int = when (this) {
    Ventana.RECTANGULAR -> R.string.fo_ventana_rectangular
    Ventana.HANN -> R.string.fo_ventana_hann
    Ventana.HAMMING -> R.string.fo_ventana_hamming
    Ventana.BLACKMAN -> R.string.fo_ventana_blackman
}

internal fun TipoFiltro.nombreRes(): Int = when (this) {
    TipoFiltro.PASO_BAJO -> R.string.fo_filtro_bajo
    TipoFiltro.PASO_ALTO -> R.string.fo_filtro_alto
    TipoFiltro.PASO_BANDA -> R.string.fo_filtro_banda
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FourierContenido(
    estado: EstadoFourier,
    onEntrada: (EntradaFourier) -> Unit,
    onCalcular: () -> Unit,
    onCancelar: () -> Unit,
    onEjemplo: () -> Unit,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier,
    guardar: AccionGuardar? = null,
    onImportarCsv: (() -> Unit)? = null,
    errorArchivo: String? = null,
    /** Fase 29D: los ejemplos con nombre. */
    onEjemploDe: (EjemploFourierNombrado) -> Unit = {},
) {
    val e = estado.entrada
    val error = estado.salida as? SalidaFourier.ErrorEntrada
    @Composable
    fun campo(etiqueta: Int, valor: String, tag: String, culpable: CampoFourier, mod: Modifier = Modifier, ayuda: Int? = null, alCambiar: (String) -> Unit) {
        CampoTexto(
            etiqueta = stringResource(etiqueta), valor = valor, etiquetaTest = tag, modifier = mod,
            mensajeError = error?.takeIf { it.campo == culpable }?.let { textoDelError(it) }, etiquetaError = "fo_error_entrada", ayuda = ayuda?.let { stringResource(it) },
            alCambiar = alCambiar,
        )
    }
    @Composable
    fun <T> chips(opciones: List<T>, elegido: T, tag: String, nombre: (T) -> Int, clave: (T) -> String, alElegir: (T) -> Unit) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag(tag)) {
            for (o in opciones) FilterChip(selected = o == elegido, onClick = { alElegir(o) }, label = { Text(stringResource(nombre(o))) }, modifier = Modifier.testTag("${tag}_${clave(o)}"))
        }
    }
    PantallaModulo(
        titulo = stringResource(R.string.fo_titulo), etiquetaPantalla = "pantalla_fourier", prefijo = "fo", textoCalcular = stringResource(R.string.cabecera_calcular),
        onVolver = onVolver, onCalcular = onCalcular, calculando = estado.enCurso, onCancelar = onCancelar,
        resumen = resumenDe(e.funcion.siUsa(e.fuente == FuenteSenal.FUNCION), e.datos.take(60).siUsa(e.fuente != FuenteSenal.FUNCION)), claveResultado = (estado.salida as? SalidaFourier.Terminada)?.takeIf { it.resultado is Resultado.Exito },
        modifier = modifier, abrirFormulario = error != null, usaAngulos = e.fuente == FuenteSenal.FUNCION,
        ejemplos = listOf(EjemploUi(stringResource(R.string.pm_ej_actual), "fo_ejemplo", stringResource(R.string.pm_ej_actual_qm)) { onEjemplo() }) + EjemploFourierNombrado.entries.map { ej -> EjemploUi(stringResource(ej.nombre), "fo_ej_${ej.name.lowercase()}", stringResource(ej.queMuestra)) { onEjemploDe(ej) } },
        formulario = {
            TituloParte(ParteFormulario.PROBLEMA)
            chips(FuenteSenal.entries, e.fuente, "fo_fuente", { if (it == FuenteSenal.FUNCION) R.string.fo_fuente_funcion else R.string.fo_fuente_datos }, { it.name.lowercase() }) { onEntrada(e.copy(fuente = it)) }
            when (e.fuente) {
                FuenteSenal.FUNCION -> {
                    campo(R.string.fo_funcion, e.funcion, "fo_funcion", CampoFourier.FUNCION) { onEntrada(e.copy(funcion = it)) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        campo(R.string.fo_t0, e.t0, "fo_t0", CampoFourier.T0, Modifier.weight(1f)) { onEntrada(e.copy(t0 = it)) }
                        campo(R.string.fo_fs, e.fs, "fo_fs", CampoFourier.FS, Modifier.weight(1f)) { onEntrada(e.copy(fs = it)) }
                        campo(R.string.fo_n, e.n, "fo_n", CampoFourier.N, Modifier.weight(1f)) { onEntrada(e.copy(n = it)) }
                    }
                }
                FuenteSenal.DATOS -> {
                    campo(R.string.fo_datos, e.datos, "fo_datos", CampoFourier.DATOS, ayuda = R.string.fo_datos_ayuda) { onEntrada(e.copy(datos = it)) }
                    campo(R.string.fo_fs, e.fsDatos, "fo_fs_datos", CampoFourier.FS_DATOS, ayuda = R.string.fo_fs_datos_ayuda) { onEntrada(e.copy(fsDatos = it)) }
                    onImportarCsv?.let { OutlinedButton(onClick = it, modifier = Modifier.fillMaxWidth().testTag("fo_importar_csv")) { Text(stringResource(R.string.fo_importar_csv), maxLines = 1) } }
                    errorArchivo?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                }
            }

            TituloParte(ParteFormulario.METODO)
            chips(OperacionFourier.entries, e.operacion, "fo_op", { it.nombreRes() }, { it.name.lowercase() }) { onEntrada(e.copy(operacion = it)) }
            EnlaceFicha(e.operacion.metodo)
            Text(stringResource(e.operacion.ayudaRes()).conIndices(), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("fo_ayuda"))
            when (e.operacion) {
                OperacionFourier.ESPECTRO -> chips(Ventana.entries, e.ventana, "fo_ventana", { it.nombreRes() }, { it.name.lowercase() }) { onEntrada(e.copy(ventana = it)) }
                OperacionFourier.FILTRO -> {
                    chips(TipoFiltro.entries, e.tipoFiltro, "fo_filtro", { it.nombreRes() }, { it.name.lowercase() }) { onEntrada(e.copy(tipoFiltro = it)) }
                    if (e.tipoFiltro == TipoFiltro.PASO_BANDA) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            campo(R.string.fo_f1_banda, e.f1, "fo_f1", CampoFourier.F1, Modifier.weight(1f)) { onEntrada(e.copy(f1 = it)) }
                            campo(R.string.fo_f2, e.f2, "fo_f2", CampoFourier.F2, Modifier.weight(1f)) { onEntrada(e.copy(f2 = it)) }
                        }
                    } else {
                        campo(R.string.fo_f1, e.f1, "fo_f1", CampoFourier.F1) { onEntrada(e.copy(f1 = it)) }
                    }
                }
                OperacionFourier.DFT -> Unit
                // fase 25H
                OperacionFourier.FIR, OperacionFourier.IIR -> {
                    val tipos = if (e.operacion == OperacionFourier.FIR) es.rafael.calcnumerica.core.signal.TipoFiltroDigital.entries.toList()
                    else listOf(es.rafael.calcnumerica.core.signal.TipoFiltroDigital.PASO_BAJO, es.rafael.calcnumerica.core.signal.TipoFiltroDigital.PASO_ALTO)
                    chips(tipos, e.tipoDigital, "fo_tipo_digital", { it.nombreRes() }, { it.name.lowercase() }) { onEntrada(e.copy(tipoDigital = it)) }
                    if (e.operacion == OperacionFourier.FIR) chips(Ventana.entries, e.ventana, "fo_ventana", { it.nombreRes() }, { it.name.lowercase() }) { onEntrada(e.copy(ventana = it)) }
                    else chips(es.rafael.calcnumerica.core.signal.FamiliaIir.entries, e.familiaIir, "fo_familia", { if (it == es.rafael.calcnumerica.core.signal.FamiliaIir.BUTTERWORTH) R.string.fo_butterworth else R.string.fo_chebyshev }, { it.name.lowercase() }) { onEntrada(e.copy(familiaIir = it)) }
                    val banda = e.operacion == OperacionFourier.FIR && (e.tipoDigital == es.rafael.calcnumerica.core.signal.TipoFiltroDigital.PASO_BANDA || e.tipoDigital == es.rafael.calcnumerica.core.signal.TipoFiltroDigital.BANDA_ELIMINADA)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        campo(R.string.fo_orden, e.orden, "fo_orden", CampoFourier.ORDEN, Modifier.weight(1f)) { onEntrada(e.copy(orden = it)) }
                        campo(if (banda) R.string.fo_f1_banda else R.string.fo_f1, e.f1, "fo_f1", CampoFourier.F1, Modifier.weight(1f)) { onEntrada(e.copy(f1 = it)) }
                        if (banda) campo(R.string.fo_f2, e.f2, "fo_f2", CampoFourier.F2, Modifier.weight(1f)) { onEntrada(e.copy(f2 = it)) }
                        if (e.operacion == OperacionFourier.IIR && e.familiaIir == es.rafael.calcnumerica.core.signal.FamiliaIir.CHEBYSHEV_I) campo(R.string.fo_rizado, e.rizado, "fo_rizado", CampoFourier.RIZADO, Modifier.weight(1f)) { onEntrada(e.copy(rizado = it)) }
                    }
                }
                OperacionFourier.CONVOLUCION -> {
                    campo(R.string.fo_datos2, e.datos2, "fo_datos2", CampoFourier.DATOS2, ayuda = R.string.fo_datos2_ayuda) { onEntrada(e.copy(datos2 = it)) }
                    chips(listOf(false, true), e.correlacion, "fo_conv", { if (it) R.string.fo_correlacion else R.string.fo_convolucion }, { if (it) "correlacion" else "convolucion" }) { onEntrada(e.copy(correlacion = it)) }
                }
                OperacionFourier.ESPECTROGRAMA -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    campo(R.string.fo_longitud, e.longitud, "fo_longitud", CampoFourier.LONGITUD, Modifier.weight(1f)) { onEntrada(e.copy(longitud = it)) }
                    campo(R.string.fo_salto, e.salto, "fo_salto", CampoFourier.SALTO, Modifier.weight(1f)) { onEntrada(e.copy(salto = it)) }
                }
                OperacionFourier.ONDICULAS -> {
                    chips(es.rafael.calcnumerica.core.signal.FamiliaOndicula.entries, e.ondicula, "fo_ondicula", { if (it == es.rafael.calcnumerica.core.signal.FamiliaOndicula.HAAR) R.string.fo_haar else R.string.fo_daubechies }, { it.name.lowercase() }) { onEntrada(e.copy(ondicula = it)) }
                    campo(R.string.fo_niveles, e.niveles, "fo_niveles", CampoFourier.NIVELES) { onEntrada(e.copy(niveles = it)) }
                }
            }
        },
        resultado = {
            (estado.salida as? SalidaFourier.Terminada)?.let { Resultados(it, guardar) }

        },
    )
}

@Composable
private fun textoDelError(e: SalidaFourier.ErrorEntrada): String {
    val motivo = when (val m = e.motivo) {
        Motivo.Falta -> stringResource(R.string.rz_falta)
        Motivo.NoEsNumero -> stringResource(R.string.rz_no_numero)
        Motivo.NoEsEntero -> stringResource(R.string.rz_no_entero)
        is Motivo.Texto -> m.mensaje
    }
    return stringResource(R.string.rz_error_campo, stringResource(e.campo.nombre), motivo)
}

@Composable
private fun Resultados(s: SalidaFourier.Terminada, guardar: AccionGuardar?) {
    val t = textosRecursos()
    val entradas = s.entrada?.let { en ->
        listOfNotNull(
            R.string.fo_campo_operacion to t(en.operacion.nombreRes()),
            if (en.fuente == FuenteSenal.FUNCION) CampoFourier.FUNCION.nombre to en.funcion else CampoFourier.DATOS.nombre to en.datos,
            if (en.fuente == FuenteSenal.FUNCION) CampoFourier.FS.nombre to en.fs else CampoFourier.FS_DATOS.nombre to en.fsDatos.ifBlank { "auto" },
            if (en.fuente == FuenteSenal.FUNCION) CampoFourier.N.nombre to en.n else null,
            if (en.operacion == OperacionFourier.ESPECTRO) R.string.fo_campo_ventana to t(en.ventana.nombreRes()) else null,
            if (en.operacion == OperacionFourier.FILTRO) R.string.fo_campo_filtro to t(en.tipoFiltro.nombreRes()) + " " + en.f1 + (if (en.tipoFiltro == TipoFiltro.PASO_BANDA) "–" + en.f2 else "") else null,
            if (en.operacion == OperacionFourier.FIR || en.operacion == OperacionFourier.IIR) R.string.fo_campo_filtro to t(en.tipoDigital.nombreRes()) + ", " + en.orden + ", " + en.f1 + (if (en.f2.isNotBlank()) "–" + en.f2 else "") else null,
            if (en.operacion == OperacionFourier.CONVOLUCION) CampoFourier.DATOS2.nombre to en.datos2 else null,
            if (en.operacion == OperacionFourier.ESPECTROGRAMA) CampoFourier.LONGITUD.nombre to en.longitud + " / " + en.salto else null,
            if (en.operacion == OperacionFourier.ONDICULAS) CampoFourier.NIVELES.nombre to en.niveles else null,
        )
    }.orEmpty()
    ResultadoModulo(s.resultado, s.duracionMs, sufijo = "_fo", guardar = guardar, resumirVectores = true, informe = DatosInforme(R.string.mod_fourier, entradas, s.graficos.map { it.titulo to it.escena }), graficas = s.graficos.map { g -> GraficaResultado(stringResource(g.titulo), g.etiqueta) { alto -> LinePlot(g.escena, stringResource(R.string.rz_grafica_descripcion, stringResource(g.titulo)), Modifier.testTag(g.etiqueta), alto = alto) } }, hayDetalles = true) {
        when (val v = (s.resultado as? Resultado.Exito<*>)?.valor) {
            is Espectro -> SeccionResultado(stringResource(R.string.fo_seccion_resumen)) {
                Text(stringResource(R.string.fo_dominante, v.frecuenciaDominante.aTexto(), v.amplitudDominante.aTexto()), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("fo_dominante"))
                Text(stringResource(R.string.fo_resolucion, v.resolucion.aTexto(), v.n, (v.fs / 2).aTexto()), style = MaterialTheme.typography.bodySmall)
                Text(stringResource(R.string.fo_continua, v.media.aTexto()), style = MaterialTheme.typography.bodySmall)
                if (s.picos.isNotEmpty()) {
                    Text(stringResource(R.string.fo_picos), style = MaterialTheme.typography.titleSmall)
                    TablaTraza(Traza(listOf("f", "amplitud", "fase"), s.picos.map { doubleArrayOf(it.f, it.amplitud, it.fase) }), Modifier.testTag("fo_tabla_picos"), primeraEntera = false, exportar = null)
                }
            }
            // tras probar los ejemplos: en su recuadro «Resumen», como el espectro (antes, sueltos)
            is es.rafael.calcnumerica.core.signal.FiltroDigital -> SeccionResultado(stringResource(R.string.fo_seccion_resumen)) {
                Text(
                    stringResource(if (v.estable) R.string.fo_filtro_estable else R.string.fo_filtro_inestable, v.b.size, v.a.size - 1),
                    style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("fo_resumen_filtro"),
                )
            }
            is es.rafael.calcnumerica.core.signal.TransformadaOndiculas -> SeccionResultado(stringResource(R.string.fo_seccion_resumen)) {
                Text(
                    stringResource(R.string.fo_resumen_ondiculas, (v.sigma ?: 0.0).aTexto(), (v.umbral ?: 0.0).aTexto()),
                    style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("fo_resumen_ondiculas"),
                )
            }
            is SenalFiltrada -> SeccionResultado(stringResource(R.string.fo_seccion_resumen)) {
                Text(stringResource(R.string.fo_energia, (100 * v.energiaRetenida).aTexto()), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("fo_energia"))
            }
            else -> Unit
        }
    }
}
