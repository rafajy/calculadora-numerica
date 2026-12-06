package es.rafael.calcnumerica.nativa.ui.tabla

import es.rafael.calcnumerica.nativa.ui.componentes.CarruselGraficas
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
import androidx.compose.material3.Button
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.plot.TablaDeValores
import es.rafael.calcnumerica.core.plot.TablaValores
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

/** Módulo Tabla de valores (fase 19C). [onGrafica] abre el módulo Gráficos (las funciones ya se le han pedido a la sesión). */
@Composable
fun TablaValoresScreen(onVolver: () -> Unit, onGrafica: () -> Unit = {}, viewModel: TablaValoresViewModel = viewModelConSesion { TablaValoresViewModel(it) }) {
    val estado by viewModel.estado.collectAsState()
    RecordarFormulario(estado.entrada, Formularios.TABLA_VALORES, viewModel, viewModel::cambiar)
    TablaValoresContenido(
        estado, viewModel::cambiar, viewModel::calcular, viewModel::cancelar, viewModel::ejemploActual, viewModel::anadirFuncion, viewModel::quitarFuncion,
        AccionGuardar(viewModel::nombreSugerido, viewModel::guardarComoVariable),
        onAbrirGraficos = {
            viewModel.abrirEnGraficos()
            onGrafica()
        },
        onVolver = onVolver,
        onEjemploDe = { viewModel.ejemplo(it) },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TablaValoresContenido(
    estado: EstadoTabla,
    onEntrada: (EntradaTabla) -> Unit,
    onCalcular: () -> Unit,
    onCancelar: () -> Unit,
    onEjemplo: () -> Unit,
    onAnadir: () -> Unit,
    onQuitar: (Int) -> Unit,
    guardar: AccionGuardar?,
    onAbrirGraficos: () -> Unit,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier,
    /** Fase 29D: los ejemplos con nombre. */
    onEjemploDe: (EjemploTablaValoresNombrado) -> Unit = {},
) {
    val e = estado.entrada
    val error = estado.salida as? SalidaTabla.ErrorEntrada
    fun errorDe(campo: CampoTabla, indice: Int = 0) = error?.takeIf { it.campo == campo && (campo != CampoTabla.FUNCION || it.indice == indice) }

    @Composable
    fun campo(etiqueta: String, valor: String, tag: String, culpable: CampoTabla, indice: Int = 0, ayuda: String? = null, mod: Modifier = Modifier, alCambiar: (String) -> Unit) {
        CampoTexto(
            etiqueta = etiqueta, valor = valor, etiquetaTest = tag, modifier = mod,
            mensajeError = errorDe(culpable, indice)?.let { textoDelError(it) }, etiquetaError = "tv_error_entrada", ayuda = ayuda, alCambiar = alCambiar,
        )
    }
    PantallaModulo(
        titulo = stringResource(R.string.tv_titulo), etiquetaPantalla = "pantalla_tabla_valores", prefijo = "tv", textoCalcular = stringResource(R.string.cabecera_calcular),
        onVolver = onVolver, onCalcular = onCalcular, calculando = estado.enCurso, onCancelar = onCancelar,
        resumen = resumenDe(e.funciones.filter { it.isNotBlank() }.joinToString(", "), "[${e.desde}, ${e.hasta}]"), claveResultado = (estado.salida as? SalidaTabla.Terminada)?.takeIf { it.resultado is Resultado.Exito },
        modifier = modifier, abrirFormulario = error != null,
        ejemplos = listOf(EjemploUi(stringResource(R.string.pm_ej_actual), "tv_ejemplo", stringResource(R.string.pm_ej_actual_qm)) { onEjemplo() }) + EjemploTablaValoresNombrado.entries.map { ej -> EjemploUi(stringResource(ej.nombre), "tv_ej_${ej.name.lowercase()}", stringResource(ej.queMuestra)) { onEjemploDe(ej) } },
        formulario = {
            TituloParte(ParteFormulario.PROBLEMA)
            for ((i, f) in e.funciones.withIndex()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    campo(
                        stringResource(R.string.tv_funcion, i + 1), f, "tv_funcion_$i", CampoTabla.FUNCION, i,
                        ayuda = if (i == 0) stringResource(R.string.tv_funcion_ayuda) else null, mod = Modifier.weight(1f),
                    ) { v -> onEntrada(e.copy(funciones = e.funciones.mapIndexed { k, old -> if (k == i) v else old })) }
                    if (e.funciones.size > 1) TextButton(onClick = { onQuitar(i) }, modifier = Modifier.testTag("tv_quitar_$i")) { Text(stringResource(R.string.tv_quitar)) }
                }
            }
            if (e.funciones.size < TablaValores.MAX_FUNCIONES) {
                TextButton(onClick = onAnadir, modifier = Modifier.testTag("tv_anadir")) { Text(stringResource(R.string.tv_anadir)) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                campo(stringResource(R.string.tv_desde), e.desde, "tv_desde", CampoTabla.DESDE, mod = Modifier.weight(1f)) { onEntrada(e.copy(desde = it)) }
                campo(stringResource(R.string.tv_hasta), e.hasta, "tv_hasta", CampoTabla.HASTA, mod = Modifier.weight(1f)) { onEntrada(e.copy(hasta = it)) }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("tv_modos")) {
                for (m in ModoPaso.entries) {
                    FilterChip(selected = e.modo == m, onClick = { onEntrada(e.copy(modo = m)) }, label = { Text(stringResource(m.nombreRes())) }, modifier = Modifier.testTag("tv_modo_${m.name.lowercase()}"))
                }
            }
            when (e.modo) {
                ModoPaso.PASO -> campo(stringResource(R.string.tv_paso), e.paso, "tv_paso", CampoTabla.PASO, ayuda = stringResource(R.string.tv_ayuda_paso)) { onEntrada(e.copy(paso = it)) }
                ModoPaso.PUNTOS -> campo(stringResource(R.string.tv_puntos), e.puntos, "tv_puntos", CampoTabla.PUNTOS, ayuda = stringResource(R.string.tv_ayuda_puntos)) { onEntrada(e.copy(puntos = it)) }
            }
        },
        resultado = {
            (estado.salida as? SalidaTabla.Terminada)?.let { Resultados(it, guardar, onAbrirGraficos) }

        },
    )
}

internal fun ModoPaso.nombreRes(): Int = when (this) {
    ModoPaso.PASO -> R.string.tv_modo_paso
    ModoPaso.PUNTOS -> R.string.tv_modo_puntos
}

@Composable
private fun textoDelError(e: SalidaTabla.ErrorEntrada): String {
    val motivo = when (val m = e.motivo) {
        Motivo.Falta -> stringResource(R.string.rz_falta)
        Motivo.NoEsNumero -> stringResource(R.string.rz_no_numero)
        Motivo.NoEsEntero -> stringResource(R.string.rz_no_entero)
        is Motivo.Texto -> m.mensaje
    }
    val nombre = if (e.campo == CampoTabla.FUNCION) stringResource(R.string.tv_campo_funcion_n, e.indice + 1) else stringResource(e.campo.nombre)
    return stringResource(R.string.rz_error_campo, nombre, motivo)
}

/** Las líneas de los puntos no definidos: «ln(x), de x = −1 a 0: el resultado es un número complejo, no real». */
@Composable
private fun lineasHuecos(t: TablaDeValores): List<String> = t.huecos.map { h ->
    val f = t.nombres[h.funcion]
    if (h.puntos == 1) stringResource(R.string.tv_hueco_punto, f, h.desde.cifras(), h.motivo)
    else stringResource(R.string.tv_hueco_tramo, f, h.desde.cifras(), h.hasta.cifras(), h.motivo)
}

@Composable
private fun Resultados(s: SalidaTabla.Terminada, guardar: AccionGuardar?, onAbrirGraficos: () -> Unit) {
    val t = textosRecursos()
    val exito = s.resultado as? Resultado.Exito<*>
    val tabla = exito?.valor as? TablaDeValores
    val huecos = tabla?.let { lineasHuecos(it) }.orEmpty()
    val masHuecos = tabla?.huecosSinMotivo?.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.tv_huecos_mas, it, it) }
    val entradas = s.entrada?.let { en ->
        listOf(
            R.string.tv_campo_funcion to en.funciones.filter { it.isNotBlank() }.joinToString("; "),
            R.string.tv_campo_desde to en.desde,
            R.string.tv_campo_hasta to en.hasta,
            R.string.tv_campo_modo to t(en.modo.nombreRes()),
            if (en.modo == ModoPaso.PASO) R.string.tv_campo_paso to en.paso else R.string.tv_campo_puntos to en.puntos,
        )
    }.orEmpty()
    val informe = DatosInforme(
        R.string.mod_tabla_valores, entradas, listOfNotNull(s.escena?.let { R.string.tv_grafica to it }),
        notas = huecos + listOfNotNull(masHuecos), tituloTraza = R.string.tv_tabla, conSalidas = false,
    )
    ResultadoModulo(s.resultado, s.duracionMs, sufijo = "_tv", guardar = guardar, informe = informe, hayDetalles = true) {
        exito?.traza?.takeIf { it.filas.isNotEmpty() }?.let { traza ->
            val titulo = stringResource(R.string.rz_titulo_con_filas, stringResource(R.string.tv_tabla), pluralStringResource(R.plurals.tv_filas, traza.filas.size, traza.filas.size))
            SeccionResultado(titulo) {
                TablaTraza(traza, primeraEntera = false, maxFilas = 200, exportar = "tabla_valores.csv")
            }
        }
        if (huecos.isNotEmpty()) {
            SeccionResultado(stringResource(R.string.tv_no_definidos)) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.testTag("tv_huecos")) {
                    huecos.forEachIndexed { k, linea -> Text(linea.conIndices(), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("tv_hueco_$k")) }
                    masHuecos?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                }
            }
        }
        if (tabla != null) {
            // corrección tras la 30E: la gráfica con el aspecto del carrusel común, como en los demás módulos
            s.escena?.let { esc ->
                CarruselGraficas(listOf(GraficaResultado(stringResource(R.string.tv_grafica), "tv_grafica") { alto ->
                    LinePlot(esc, stringResource(R.string.rz_grafica_descripcion, stringResource(R.string.tv_grafica)), Modifier.testTag("tv_grafica"), alto = alto)
                }), "_tv")
            }
            OutlinedButton(onClick = onAbrirGraficos, modifier = Modifier.testTag("tv_abrir_graficos")) { Text(stringResource(R.string.tv_abrir_graficos)) }
        }
    }
}
