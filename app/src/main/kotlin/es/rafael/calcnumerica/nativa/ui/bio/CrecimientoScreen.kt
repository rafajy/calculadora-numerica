package es.rafael.calcnumerica.nativa.ui.bio

import es.rafael.calcnumerica.nativa.plataforma.DespachadorES
import es.rafael.calcnumerica.core.formato.formatearRaiz
import es.rafael.calcnumerica.nativa.ui.componentes.CarruselGraficas
import es.rafael.calcnumerica.nativa.ui.componentes.resumenDe
import es.rafael.calcnumerica.nativa.ui.componentes.siUsa
import es.rafael.calcnumerica.nativa.ui.componentes.GraficaResultado
import es.rafael.calcnumerica.nativa.ui.componentes.ResultadoModulo
import es.rafael.calcnumerica.nativa.ui.componentes.EjemploUi
import es.rafael.calcnumerica.nativa.ui.componentes.PantallaModulo
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import kotlin.math.abs
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import es.rafael.calcnumerica.core.bio.ComparacionCrecimiento
import es.rafael.calcnumerica.core.bio.ModeloCrecimiento
import es.rafael.calcnumerica.core.bio.ModeloLeslie
import es.rafael.calcnumerica.core.bio.SimulacionCrecimiento
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.plot.Graficos2D
import es.rafael.calcnumerica.core.plot.GraficosBio
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.informes.DatosInforme
import es.rafael.calcnumerica.nativa.plataforma.ArchivoNoLegible
import es.rafael.calcnumerica.nativa.plataforma.Documentos
import es.rafael.calcnumerica.nativa.plataforma.rememberAbrirDocumento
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
import es.rafael.calcnumerica.nativa.ui.csv.DialogoImportarCsv
import es.rafael.calcnumerica.nativa.ui.graficos.LinePlot
import es.rafael.calcnumerica.nativa.ui.nombreRes
import es.rafael.calcnumerica.nativa.ui.paraInforme
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
import es.rafael.calcnumerica.nativa.ui.viewModelConSesion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Módulo «Crecimiento poblacional» (fase 24C, nivel Intermedio). */
@Composable
fun CrecimientoScreen(onVolver: () -> Unit, viewModel: CrecimientoViewModel = viewModelConSesion { CrecimientoViewModel(it) }) {
    val estado by viewModel.estado.collectAsState()
    RecordarFormulario(estado.entrada, Formularios.CRECIMIENTO, viewModel, viewModel::cambiar)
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
    CrecimientoContenido(estado, viewModel::cambiar, viewModel::calcular, viewModel::cancelar, viewModel::ejemplo, abrirCsv, errorArchivo, AccionGuardar({ viewModel.nombreSugerido() }, viewModel::guardarComoVariable), onVolver)
    csvLeido?.let { texto ->
        DialogoImportarCsv(texto = texto, sugerencia = viewModel.nombreSugerido("datos"), onGuardar = viewModel::guardarDatosImportados, onCerrar = { csvLeido = null })
    }
}

/** El nombre de cada modelo. */
fun nombreModelo(m: ModeloCrecimiento): Int = when (m) {
    ModeloCrecimiento.EXPONENCIAL -> R.string.cr_modelo_exponencial
    ModeloCrecimiento.LOGISTICO -> R.string.cr_modelo_logistico
    ModeloCrecimiento.GOMPERTZ -> R.string.cr_modelo_gompertz
    ModeloCrecimiento.RICHARDS -> R.string.cr_modelo_richards
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CrecimientoContenido(
    estado: EstadoCrecimiento,
    onEntrada: (EntradaCrecimiento) -> Unit,
    onCalcular: () -> Unit,
    onCancelar: () -> Unit,
    onEjemplo: (EjemploCrec) -> Unit,
    onImportarCsv: () -> Unit,
    errorArchivo: String?,
    guardar: AccionGuardar?,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val e = estado.entrada
    val error = estado.salida as? SalidaCrec.ErrorEntrada
    @Composable
    fun campo(etiqueta: Int, valor: String, tag: String, culpable: CampoCrec, mod: Modifier = Modifier, ayuda: Int? = null, lineas: Int = 1, alCambiar: (String) -> Unit) {
        CampoTexto(
            etiqueta = stringResource(etiqueta), valor = valor, etiquetaTest = tag, modifier = mod,
            mensajeError = error?.takeIf { it.campo == culpable }?.let { textoDelError(it) }, etiquetaError = "cr_error_entrada",
            ayuda = ayuda?.let { stringResource(it) }, lineas = lineas, alCambiar = alCambiar,
        )
    }
    val ajuste = e.operacion == MetodoId.BIO_CRECIMIENTO_AJUSTE
    val leslie = e.operacion == MetodoId.BIO_LESLIE
    PantallaModulo(
        titulo = stringResource(R.string.mod_crecimiento), etiquetaPantalla = "pantalla_crecimiento", prefijo = "cr", textoCalcular = stringResource(R.string.cr_calcular),
        onVolver = onVolver, onCalcular = onCalcular, calculando = estado.enCurso, onCancelar = onCancelar,
        resumen = resumenDe(e.n0.siUsa(!ajuste && !leslie), e.r.siUsa(!ajuste && !leslie), e.k.siUsa(!ajuste && !leslie), e.datos.take(40).siUsa(ajuste), stringResource(e.operacion.nombreRes())), claveResultado = (estado.salida as? SalidaCrec.Terminada)?.takeIf { it.resultado is Resultado.Exito },
        modifier = modifier, abrirFormulario = error != null, usaAngulos = false,
        ejemplos = EjemploCrec.entries.map { ej -> EjemploUi(stringResource(ej.nombre), "cr_ej_${ej.name.lowercase()}", stringResource(ej.queMuestra)) { onEjemplo(ej) } },
        formulario = {
            Text(stringResource(R.string.cr_ayuda), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("cr_ayuda"))
            TituloParte(ParteFormulario.METODO)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("cr_operaciones")) {
                for (m in OPERACIONES_CRECIMIENTO) FilterChip(selected = e.operacion == m, onClick = { onEntrada(e.copy(operacion = m)) }, label = { Text(stringResource(m.nombreRes()), fontSize = 12.sp, maxLines = 1) }, modifier = Modifier.testTag("cr_op_${m.name.lowercase()}"))
            }
            EnlaceFicha(e.operacion)
            TituloParte(ParteFormulario.PROBLEMA)
            if (leslie) {
                Text(stringResource(R.string.cr_leslie_ayuda), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("cr_leslie_ayuda"))
                campo(R.string.cr_fecundidades, e.fecundidades, "cr_fecundidades", CampoCrec.FECUNDIDADES, ayuda = R.string.cr_fecundidades_ayuda) { onEntrada(e.copy(fecundidades = it)) }
                campo(R.string.cr_supervivencias, e.supervivencias, "cr_supervivencias", CampoCrec.SUPERVIVENCIAS, ayuda = R.string.cr_supervivencias_ayuda) { onEntrada(e.copy(supervivencias = it)) }
                campo(R.string.cr_matriz_l, e.matrizLeslie, "cr_matriz_l", CampoCrec.MATRIZ_L, ayuda = R.string.cr_matriz_l_ayuda, lineas = 3) { onEntrada(e.copy(matrizLeslie = it)) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    campo(R.string.cr_poblacion, e.poblacion, "cr_poblacion", CampoCrec.POBLACION, Modifier.weight(2f)) { onEntrada(e.copy(poblacion = it)) }
                    campo(R.string.cr_generaciones, e.generaciones, "cr_generaciones", CampoCrec.GENERACIONES, Modifier.weight(1f)) { onEntrada(e.copy(generaciones = it)) }
                }
            } else {
                Text(stringResource(R.string.cr_modelos), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("cr_modelos")) {
                    for (m in ModeloCrecimiento.entries) {
                        val sel = when (m) { ModeloCrecimiento.EXPONENCIAL -> e.exponencial; ModeloCrecimiento.LOGISTICO -> e.logistico; ModeloCrecimiento.GOMPERTZ -> e.gompertz; ModeloCrecimiento.RICHARDS -> e.richards }
                        FilterChip(
                            selected = sel,
                            onClick = {
                                onEntrada(when (m) { ModeloCrecimiento.EXPONENCIAL -> e.copy(exponencial = !sel); ModeloCrecimiento.LOGISTICO -> e.copy(logistico = !sel); ModeloCrecimiento.GOMPERTZ -> e.copy(gompertz = !sel); ModeloCrecimiento.RICHARDS -> e.copy(richards = !sel) })
                            },
                            label = { Text(stringResource(nombreModelo(m)), fontSize = 12.sp, color = if (sel) Color(GraficosBio.color(m)) else Color.Unspecified) },
                            modifier = Modifier.testTag("cr_modelo_${m.name.lowercase()}"),
                        )
                    }
                }
                error?.takeIf { it.campo == CampoCrec.MODELOS }?.let { Text(textoDelError(it), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("cr_error_entrada")) }
                Text(stringResource(R.string.cr_formulas), style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Default)
            }
            if (ajuste) {
                campo(R.string.cr_datos, e.datos, "cr_datos", CampoCrec.DATOS, ayuda = R.string.cr_datos_ayuda, lineas = 6) { onEntrada(e.copy(datos = it)) }
                OutlinedButton(onClick = onImportarCsv, modifier = Modifier.fillMaxWidth().testTag("cr_importar_csv")) { Text(stringResource(R.string.cr_importar_csv), maxLines = 1) }
                errorArchivo?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    campo(R.string.cr_variable, e.variable, "cr_variable", CampoCrec.VARIABLE, Modifier.weight(1f), ayuda = R.string.cr_variable_ayuda) { onEntrada(e.copy(variable = it)) }
                    campo(R.string.cr_nivel, e.nivel, "cr_nivel", CampoCrec.NIVEL, Modifier.weight(1f)) { onEntrada(e.copy(nivel = it)) }
                }
            } else if (!leslie) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    campo(R.string.cr_n0, e.n0, "cr_n0", CampoCrec.N0, Modifier.weight(1f)) { onEntrada(e.copy(n0 = it)) }
                    campo(R.string.cr_r, e.r, "cr_r", CampoCrec.TASA, Modifier.weight(1f)) { onEntrada(e.copy(r = it)) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    campo(R.string.cr_k, e.k, "cr_k", CampoCrec.K, Modifier.weight(1f)) { onEntrada(e.copy(k = it)) }
                    campo(R.string.cr_nu, e.nu, "cr_nu", CampoCrec.NU, Modifier.weight(1f)) { onEntrada(e.copy(nu = it)) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    campo(R.string.cr_t_final, e.tFinal, "cr_t_final", CampoCrec.T_FINAL, Modifier.weight(1f)) { onEntrada(e.copy(tFinal = it)) }
                    campo(R.string.cr_puntos, e.puntos, "cr_puntos", CampoCrec.PUNTOS, Modifier.weight(1f)) { onEntrada(e.copy(puntos = it)) }
                }
            }
        },
        resultado = {
            (estado.salida as? SalidaCrec.Terminada)?.let { Resultados(it, guardar) }

        },
    )
}

@Composable
private fun textoDelError(e: SalidaCrec.ErrorEntrada): String {
    val motivo = when (val m = e.motivo) {
        Motivo.Falta -> stringResource(R.string.rz_falta)
        Motivo.NoEsNumero -> stringResource(R.string.rz_no_numero)
        Motivo.NoEsEntero -> stringResource(R.string.rz_no_entero)
        is Motivo.Texto -> m.mensaje
    }
    return stringResource(R.string.rz_error_campo, stringResource(e.campo.nombre), motivo)
}

private fun fmt(x: Double?, p: Int = 5) = x?.let { "%.${p}g".formatearRaiz(it).replace('.', ',') } ?: "—"

/** Una tabla de texto con la primera columna de nombres; se desplaza en horizontal. */
@Composable
private fun TablaTexto(cabecera: List<String>, filas: List<List<String>>, colores: List<Color>, tag: String) {
    Column(Modifier.horizontalScroll(rememberScrollState()).testTag(tag)) {
        Row { cabecera.forEachIndexed { c, t -> Text(t, Modifier.width(if (c == 0) 92.dp else 104.dp), fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1) } }
        filas.forEachIndexed { i, f ->
            Row { f.forEachIndexed { c, t -> Text(t, Modifier.width(if (c == 0) 92.dp else 104.dp), color = if (c == 0) colores[i] else Color.Unspecified, fontFamily = if (c == 0) FontFamily.Default else es.rafael.calcnumerica.nativa.plataforma.FamiliaMonoespaciada, fontSize = 13.sp, maxLines = 1) } }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Resultados(s: SalidaCrec.Terminada, guardar: AccionGuardar?) {
    val p = s.presentacion
    val graficas = if (s.metodo == MetodoId.BIO_LESLIE) {
        listOfNotNull(p?.curvas?.let { R.string.cr_grafica_proporciones to it }, p?.segunda?.let { R.string.cr_grafica_distancia to it })
    } else {
        listOfNotNull(p?.curvas?.let { R.string.cr_grafica_curvas to it }, p?.segunda?.let { R.string.cr_grafica_tasa to it }, p?.residuos?.let { R.string.cr_grafica_residuos to it })
    }
    val informe = DatosInforme(R.string.mod_crecimiento, s.entrada?.paraInforme(textosRecursos()).orEmpty(), graficas)
    val graficasAntes = buildList {                    when (val v = (s.resultado as? Resultado.Exito)?.valor) { is SimulacionCrecimiento ->
         {
                            p?.let { pr ->

                                add(GraficaResultado(stringResource(R.string.cr_grafica_curvas), "cr_grafica_curvas") { alto ->
                 Column { LinePlot(pr.curvas, stringResource(R.string.rz_grafica_descripcion, stringResource(R.string.cr_grafica_curvas)), Modifier.testTag("cr_grafica_curvas"), alto = alto) }
                })
                                pr.segunda?.let { esc ->
         add(GraficaResultado(stringResource(R.string.cr_grafica_tasa), "cr_grafica_tasa") { alto ->
                 Column { LinePlot(esc, stringResource(R.string.rz_grafica_descripcion, stringResource(R.string.cr_grafica_tasa)), Modifier.testTag("cr_grafica_tasa"), alto = alto) }
                }) 
        }
        }
        }
                        is ComparacionCrecimiento -> {
                            p?.let { pr ->

                                add(GraficaResultado(stringResource(R.string.cr_grafica_ajuste), "cr_grafica_ajuste") { alto ->
                 Column { LinePlot(pr.curvas, stringResource(R.string.rz_grafica_descripcion, stringResource(R.string.cr_grafica_ajuste)), Modifier.testTag("cr_grafica_ajuste"), alto = alto) }
                })
                                pr.residuos?.let { esc ->
         add(GraficaResultado(stringResource(R.string.cr_grafica_residuos), "cr_grafica_residuos") { alto ->
                 Column { LinePlot(esc, stringResource(R.string.rz_grafica_descripcion, stringResource(R.string.cr_grafica_residuos)), Modifier.testTag("cr_grafica_residuos"), alto = alto) }
                }) 
        }
        }
        }
        }
    }
    // el modelo que mejor explica los datos y λ₁ de Leslie, dentro de la tarjeta del resultado (no sueltos sobre las tablas)
    val frase: (@Composable ColumnScope.() -> Unit)? = when (val v = (s.resultado as? Resultado.Exito)?.valor) {
        is ComparacionCrecimiento -> {
            { Text(stringResource(R.string.cr_mejor, stringResource(nombreModelo(v.mejor))), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("cr_mejor")) }
        }
        is ModeloLeslie -> {
            { FraseLeslie(v) }
        }
        else -> null
    }
    ResultadoModulo(s.resultado, s.duracionMs, sufijo = "_cr", guardar = guardar, informe = informe, graficas = graficasAntes, hayDetalles = true, explicacion = frase) {
        when (val v = (s.resultado as? Resultado.Exito)?.valor) {
            is SimulacionCrecimiento -> {
                SeccionResultado(stringResource(R.string.cr_derivados)) {
                    val ms = v.curvas.keys.toList()
                    TablaTexto(
                        listOf(stringResource(R.string.cr_col_modelo), stringResource(R.string.cr_col_final), stringResource(R.string.cr_col_duplicacion), stringResource(R.string.cr_col_inflexion_t), stringResource(R.string.cr_col_inflexion_n), stringResource(R.string.cr_col_edo)),
                        ms.map { m -> val c = v.curvas.getValue(m); listOf(stringResource(nombreModelo(m)), fmt(c.n.last()), fmt(c.duplicacion), fmt(c.inflexionT), fmt(c.inflexionN), fmt(c.discrepanciaEdo, 2)) },
                        ms.map { Color(GraficosBio.color(it)) }, "cr_tabla_simulacion",
                    )
                    Text(stringResource(R.string.cr_derivados_ayuda), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            is ComparacionCrecimiento -> {
                SeccionResultado(stringResource(R.string.cr_parametros, fmt(v.nivel * 100, 3))) {
                    val validos = v.ajustes
                    TablaTexto(
                        listOf(stringResource(R.string.cr_col_modelo), "N₀", "r", "K", "ν"),
                        validos.map { a ->
                            val q = a.parametros
                            if (q == null) listOf(stringResource(nombreModelo(a.modelo)), a.error ?: "—") else {
                                val ic = a.intervalos
                                fun celda(i: Int, x: Double?) = if (x == null) "—" else fmt(x) + (ic?.getOrNull(i)?.let { " [" + fmt(it.first, 4) + "; " + fmt(it.second, 4) + "]" } ?: "")
                                listOf(stringResource(nombreModelo(a.modelo)), celda(0, q.n0), celda(1, q.r), celda(2, q.k), celda(3, q.nu))
                            }
                        },
                        validos.map { Color(GraficosBio.color(it.modelo)) }, "cr_tabla_parametros",
                    )
                }
                SeccionResultado(stringResource(R.string.cr_comparacion)) {
                    val validos = v.ajustes.filter { it.rss != null }
                    TablaTexto(
                        listOf(stringResource(R.string.cr_col_modelo), "RSS", "AIC", "AICc", "BIC", "ΔAICc", stringResource(R.string.cr_col_peso), "R²"),
                        validos.map { a -> listOf(stringResource(nombreModelo(a.modelo)), fmt(a.rss), fmt(a.aic), fmt(a.aicc), fmt(a.bic), fmt(a.deltaAicc, 3), fmt(a.peso, 3), fmt(a.r2, 5)) },
                        validos.map { Color(GraficosBio.color(it.modelo)) }, "cr_tabla_comparacion",
                    )
                    Text(stringResource(R.string.cr_comparacion_ayuda), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            is ModeloLeslie -> ResultadosLeslie(v, p)
            else -> Unit
        }
    }
}

/** Leslie (26B): λ₁ con su lectura (crece, decrece o estable) y el ritmo r = ln λ₁, que van dentro de la tarjeta del resultado. */
@Composable
private fun FraseLeslie(m: ModeloLeslie) {
    val lectura = when {
        abs(m.lambda - 1) <= 1e-9 -> stringResource(R.string.cr_leslie_estable)
        m.lambda > 1 -> stringResource(R.string.cr_leslie_crece, fmt((m.lambda - 1) * 100, 4))
        else -> stringResource(R.string.cr_leslie_decrece, fmt((1 - m.lambda) * 100, 4))
    }
    Text(stringResource(R.string.cr_leslie_lambda, fmt(m.lambda, 10), lectura), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("cr_leslie_lambda"))
    Text(
        stringResource(R.string.cr_leslie_ritmo, fmt(m.tasaIntrinseca, 6), if (m.amortiguamiento.isInfinite()) "∞" else fmt(m.amortiguamiento, 5)),
        style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("cr_leslie_ritmo"),
    )
}

/** Las tablas de Leslie (distribución estable, valor reproductivo, elasticidades) y sus gráficas, en los detalles del resultado. */
@Composable
private fun ResultadosLeslie(m: ModeloLeslie, p: PresentacionCrec?) {
    val n = m.estable.size
    SeccionResultado(stringResource(R.string.cr_leslie_clases)) {
        TablaTexto(
            listOf(stringResource(R.string.cr_col_clase), stringResource(R.string.cr_col_estable), stringResource(R.string.cr_col_reproductivo), stringResource(R.string.cr_col_final)),
            (0 until n).map { i -> listOf("${i + 1}", fmt(m.estable[i], 6), fmt(m.reproductivo[i], 6), fmt(m.proyeccion[m.proyeccion.filas - 1, i], 6)) },
            List(n) { Color(Graficos2D.color(it)) }, "cr_tabla_leslie",
        )
    }
    SeccionResultado(stringResource(R.string.cr_leslie_elasticidades)) {
        TablaTexto(
            listOf("") + (1..n).map { "→ $it" },
            (0 until n).map { i -> listOf("${i + 1}") + (0 until n).map { j -> fmt(m.elasticidades[i, j], 4) } },
            List(n) { Color.Unspecified }, "cr_tabla_elasticidades",
        )
        Text(stringResource(R.string.cr_leslie_elasticidades_ayuda), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    p?.let { pr ->
        // corrección tras la 30E: las gráficas en el carrusel común, como en los demás módulos
        CarruselGraficas(listOfNotNull(
            GraficaResultado(stringResource(R.string.cr_grafica_proporciones), "cr_grafica_proporciones") { alto -> LinePlot(pr.curvas, stringResource(R.string.rz_grafica_descripcion, stringResource(R.string.cr_grafica_proporciones)), Modifier.testTag("cr_grafica_proporciones"), alto = alto) },
            pr.segunda?.let { esc -> GraficaResultado(stringResource(R.string.cr_grafica_distancia), "cr_grafica_distancia") { alto -> LinePlot(esc, stringResource(R.string.rz_grafica_descripcion, stringResource(R.string.cr_grafica_distancia)), Modifier.testTag("cr_grafica_distancia"), alto = alto) } },
        ), "_cr_leslie")
    }
}
