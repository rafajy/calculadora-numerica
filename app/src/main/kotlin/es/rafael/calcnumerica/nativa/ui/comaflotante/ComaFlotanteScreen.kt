package es.rafael.calcnumerica.nativa.ui.comaflotante

import es.rafael.calcnumerica.nativa.ui.componentes.GraficaResultado
import es.rafael.calcnumerica.nativa.ui.componentes.CarruselGraficas
import es.rafael.calcnumerica.nativa.ui.componentes.resumenDe
import es.rafael.calcnumerica.nativa.ui.componentes.siUsa
import es.rafael.calcnumerica.nativa.ui.componentes.EjemploUi
import es.rafael.calcnumerica.nativa.ui.componentes.PantallaModulo
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import es.rafael.calcnumerica.core.common.AnatomiaDouble
import es.rafael.calcnumerica.core.common.ClaseDouble
import es.rafael.calcnumerica.core.common.ComaFlotante
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.ui.Formularios
import es.rafael.calcnumerica.nativa.ui.RecordarFormulario
import es.rafael.calcnumerica.nativa.ui.aTexto
import es.rafael.calcnumerica.nativa.ui.componentes.AccionGuardar
import es.rafael.calcnumerica.nativa.ui.componentes.CabeceraModulo
import es.rafael.calcnumerica.nativa.ui.componentes.CampoTexto
import es.rafael.calcnumerica.nativa.ui.componentes.AccionesResultado
import es.rafael.calcnumerica.nativa.informes.ResumenResultado
import es.rafael.calcnumerica.nativa.informes.TablaResumen
import es.rafael.calcnumerica.nativa.ui.componentes.ParteFormulario
import es.rafael.calcnumerica.nativa.ui.componentes.SeccionResultado
import es.rafael.calcnumerica.nativa.ui.componentes.TituloParte
import es.rafael.calcnumerica.nativa.ui.conCifras
import es.rafael.calcnumerica.nativa.ui.graficos.LinePlot
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
import es.rafael.calcnumerica.nativa.ui.theme.EstiloNumerico
import es.rafael.calcnumerica.nativa.ui.viewModelConSesion

/** Módulo «Coma flotante» (fase 21D). */
@Composable
fun ComaFlotanteScreen(onVolver: () -> Unit, viewModel: ComaFlotanteViewModel = viewModelConSesion { ComaFlotanteViewModel(it) }) {
    val estado by viewModel.estado.collectAsState()
    RecordarFormulario(estado.entrada, Formularios.COMA_FLOTANTE, viewModel, viewModel::cambiar)
    ComaFlotanteContenido(estado, viewModel::cambiar, viewModel::calcular, viewModel::cancelar, viewModel::ejemplo, AccionGuardar(viewModel::nombreSugerido, viewModel::guardarComoVariable), onVolver)
}

internal fun OperacionComaFlotante.nombreRes(): Int = when (this) {
    OperacionComaFlotante.NUMERO -> R.string.cf_op_numero
    OperacionComaFlotante.FORMULAS -> R.string.cf_op_formulas
    OperacionComaFlotante.SUMA -> R.string.cf_op_suma
}

private fun OperacionComaFlotante.ayudaRes(): Int = when (this) {
    OperacionComaFlotante.NUMERO -> R.string.cf_ayuda_numero
    OperacionComaFlotante.FORMULAS -> R.string.cf_ayuda_formulas
    OperacionComaFlotante.SUMA -> R.string.cf_ayuda_suma
}

private fun DemoComaFlotante.nombreRes(): Int = when (this) {
    DemoComaFlotante.DECIMAL -> R.string.cf_demo_decimal
    DemoComaFlotante.CANCELACION -> R.string.cf_demo_cancelacion
    DemoComaFlotante.SUMA -> R.string.cf_demo_suma
    DemoComaFlotante.SUBNORMALES -> R.string.cf_demo_subnormales
    DemoComaFlotante.EPSILON -> R.string.cf_demo_epsilon
    DemoComaFlotante.BASILEA -> R.string.cf_demo_basilea
}

/** Qué muestra cada demostración (la línea bajo «Ejemplos para probar» al elegirla). */
private fun DemoComaFlotante.queMuestraRes(): Int = when (this) {
    DemoComaFlotante.DECIMAL -> R.string.cf_demo_decimal_que
    DemoComaFlotante.CANCELACION -> R.string.cf_demo_cancelacion_que
    DemoComaFlotante.SUMA -> R.string.cf_demo_suma_que
    DemoComaFlotante.SUBNORMALES -> R.string.cf_demo_subnormales_que
    DemoComaFlotante.EPSILON -> R.string.cf_demo_epsilon_que
    DemoComaFlotante.BASILEA -> R.string.cf_demo_basilea_que
}

private fun CampoComaFlotante.ayudaRes(): Int? = when (this) {
    CampoComaFlotante.X -> R.string.cf_ayuda_x
    CampoComaFlotante.Y -> R.string.cf_ayuda_y
    CampoComaFlotante.REFERENCIA -> R.string.cf_ayuda_referencia
    CampoComaFlotante.TERMINO -> R.string.cf_ayuda_termino
    else -> null
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ComaFlotanteContenido(
    estado: EstadoComaFlotante,
    onEntrada: (EntradaComaFlotante) -> Unit,
    onCalcular: () -> Unit,
    onCancelar: () -> Unit,
    onDemo: (DemoComaFlotante) -> Unit,
    guardar: AccionGuardar?,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val e = estado.entrada
    val error = estado.salida as? SalidaComaFlotante.ErrorEntrada
    @Composable
    fun campo(c: CampoComaFlotante, mod: Modifier = Modifier) {
        CampoTexto(
            etiqueta = stringResource(c.nombre), valor = e.valor(c), etiquetaTest = "cf_${c.name.lowercase()}", modifier = mod,
            mensajeError = error?.takeIf { it.campo == c }?.let { textoDelError(it) }, etiquetaError = "cf_error_entrada", ayuda = c.ayudaRes()?.let { stringResource(it) },
            alCambiar = { onEntrada(e.con(c, it)) },
        )
    }
    PantallaModulo(
        titulo = stringResource(R.string.mod_coma_flotante), etiquetaPantalla = "pantalla_coma_flotante", prefijo = "cf", textoCalcular = stringResource(R.string.cabecera_calcular),
        onVolver = onVolver, onCalcular = onCalcular, calculando = estado.enCurso, onCancelar = onCancelar,
        resumen = resumenDe(e.x.siUsa(e.operacion == OperacionComaFlotante.NUMERO), e.y.siUsa(e.operacion == OperacionComaFlotante.NUMERO), e.f1.siUsa(e.operacion == OperacionComaFlotante.FORMULAS), e.f2.siUsa(e.operacion == OperacionComaFlotante.FORMULAS), e.termino.siUsa(e.operacion == OperacionComaFlotante.SUMA)), claveResultado = estado.salida.takeIf { it !is SalidaComaFlotante.Nada && it !is SalidaComaFlotante.ErrorEntrada && it !is SalidaComaFlotante.Interrumpido },
        modifier = modifier, abrirFormulario = error != null,
        
        // tras los lotes 5 y 6: las demostraciones, en la línea de ejemplos común (antes eran botones dentro del formulario que siempre calculaban)
        ejemplos = DemoComaFlotante.entries.map { d -> EjemploUi(stringResource(d.nombreRes()), d.etiqueta, stringResource(d.queMuestraRes())) { onDemo(d) } },
        formulario = {
            TituloParte(ParteFormulario.METODO)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("cf_operaciones")) {
                for (op in OperacionComaFlotante.entries) {
                    FilterChip(selected = e.operacion == op, onClick = { onEntrada(e.copy(operacion = op)) }, label = { Text(stringResource(op.nombreRes())) }, modifier = Modifier.testTag("cf_op_${op.name.lowercase()}"))
                }
            }
            Text(stringResource(e.operacion.ayudaRes()), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("cf_ayuda"))
            TituloParte(ParteFormulario.PROBLEMA)
            when (e.operacion) {
                OperacionComaFlotante.NUMERO -> { campo(CampoComaFlotante.X); campo(CampoComaFlotante.Y) }
                OperacionComaFlotante.FORMULAS -> {
                    campo(CampoComaFlotante.F1); campo(CampoComaFlotante.F2); campo(CampoComaFlotante.REFERENCIA); campo(CampoComaFlotante.PUNTO)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        campo(CampoComaFlotante.DESDE, Modifier.weight(1f))
                        campo(CampoComaFlotante.HASTA, Modifier.weight(1f))
                        campo(CampoComaFlotante.PUNTOS, Modifier.weight(1f))
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(selected = e.logaritmica, onClick = { onEntrada(e.copy(logaritmica = true)) }, label = { Text(stringResource(R.string.cf_escala_log)) }, modifier = Modifier.testTag("cf_escala_log"))
                        FilterChip(selected = !e.logaritmica, onClick = { onEntrada(e.copy(logaritmica = false)) }, label = { Text(stringResource(R.string.cf_escala_lineal)) }, modifier = Modifier.testTag("cf_escala_lineal"))
                    }
                }
                OperacionComaFlotante.SUMA -> { campo(CampoComaFlotante.TERMINO); campo(CampoComaFlotante.N) }
            }
        },
        resultado = {
            Resultado(estado.salida, guardar)

        },
    )
}

@Composable
private fun textoDelError(e: SalidaComaFlotante.ErrorEntrada): String {
    val motivo = when (val m = e.motivo) {
        Motivo.Falta -> stringResource(R.string.rz_falta)
        Motivo.NoEsNumero -> stringResource(R.string.rz_no_numero)
        Motivo.NoEsEntero -> stringResource(R.string.rz_no_entero)
        is Motivo.Texto -> m.mensaje
    }
    return stringResource(R.string.rz_error_campo, stringResource(e.campo.nombre), motivo)
}

/** Una línea que se desplaza en horizontal si no cabe (el decimal exacto de MIN_VALUE tiene 1074 cifras). */
@Composable
private fun Linea(texto: String, etiqueta: String) {
    SelectionContainer(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
        Text(texto, style = EstiloNumerico, softWrap = false, modifier = Modifier.testTag(etiqueta))
    }
}

@Composable
private fun Resultado(s: SalidaComaFlotante, guardar: AccionGuardar?) {
    when (s) {
        SalidaComaFlotante.Nada, is SalidaComaFlotante.ErrorEntrada -> return
        is SalidaComaFlotante.Interrumpido -> SeccionResultado(stringResource(R.string.res_no_termino)) {
            Text(s.mensaje, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("cf_interrumpido"))
        }
        is SalidaComaFlotante.Numero -> Numero(s)
        is SalidaComaFlotante.Formulas -> Formulas(s)
        is SalidaComaFlotante.Suma -> Suma(s)
    }
    // rft 3: las mismas acciones que los demás módulos (Guardar, Copiar, Informe PDF y CSV)
    if (s !is SalidaComaFlotante.Interrumpido) resumenDe(s)?.let { AccionesResultado(it, "_cf", guardar, InterpreteComaFlotante.comoValor(s)) }
}

/** rft 3: el resultado de Coma flotante como datos (para Copiar, el informe PDF y el CSV del barrido de las dos fórmulas). */
@Composable
private fun resumenDe(s: SalidaComaFlotante): ResumenResultado? {
    val titulo = stringResource(R.string.mod_coma_flotante)
    @Composable
    fun anatomia(a: AnatomiaDouble, nombre: String): List<Pair<String, String>> = buildList {
        add(nombre to a.x.toString())
        add(nombre to a.binario)
        add(nombre to a.hexadecimal)
        add(nombre to claseTexto(a))
        a.decimalExacto?.let { add(nombre to it) }
        if (a.x.isFinite()) add(nombre to stringResource(R.string.cf_ulp, ComaFlotante.ulp(a.x).toString()))
    }
    return when (s) {
        is SalidaComaFlotante.Numero -> {
            val lineas = anatomia(s.x, stringResource(R.string.cf_resultado_x)).toMutableList()
            s.y?.let { y ->
                lineas += anatomia(y, stringResource(R.string.cf_resultado_y))
                val d = s.distanciaUlps
                lineas += stringResource(R.string.cf_resultado_y) to when {
                    d == null -> stringResource(R.string.cf_distancia_no)
                    d == 0L -> stringResource(R.string.cf_iguales)
                    else -> stringResource(R.string.cf_distancia, kotlin.math.abs(d))
                }
            }
            ResumenResultado(titulo, lineas = lineas)
        }
        is SalidaComaFlotante.Formulas -> {
            val p = s.enPunto
            val punto = stringResource(R.string.cf_resultado_punto, p.x.toString())
            ResumenResultado(
                titulo,
                lineas = listOf(
                    punto to stringResource(R.string.cf_valor_f1, p.f1.toString(), p.error1.conCifras(3)),
                    punto to stringResource(R.string.cf_valor_f2, p.f2.toString(), p.error2.conCifras(3)),
                    punto to stringResource(R.string.cf_valor_ref, p.referencia.toString()),
                    punto to (s.kappa?.let { stringResource(R.string.cf_kappa, it.conCifras(3), (it * ComaFlotante.U).conCifras(2)) } ?: stringResource(R.string.cf_kappa_no)),
                ),
                tablas = if (s.barrido.isEmpty()) emptyList() else listOf(
                    TablaResumen(stringResource(R.string.cf_grafica), listOf("x", "f1", "f2", stringResource(R.string.cf_col_referencia), stringResource(R.string.cf_col_error1), stringResource(R.string.cf_col_error2)),
                        s.barrido.map { f -> listOf<Any?>(f.x, f.f1, f.f2, f.referencia, f.error1, f.error2) }),
                ),
                graficas = listOfNotNull(s.grafica?.let { stringResource(R.string.cf_grafica) to it }),
            )
        }
        is SalidaComaFlotante.Suma -> {
            val v = s.sumas
            val nombre = stringResource(R.string.cf_resultado_suma, v.n)
            ResumenResultado(
                titulo,
                lineas = listOf(
                    nombre to stringResource(R.string.cf_suma_ingenua, v.ingenua.toString(), v.error(v.ingenua).conCifras(3)),
                    nombre to stringResource(R.string.cf_suma_kahan, v.kahan.toString(), v.error(v.kahan).conCifras(3)),
                    nombre to stringResource(R.string.cf_suma_neumaier, v.neumaier.toString(), v.error(v.neumaier).conCifras(3)),
                    nombre to stringResource(R.string.cf_suma_exacta, v.exactaRedondeada.aTexto()),
                    stringResource(R.string.cf_suma_exacta_decimal) to v.exacta.stripTrailingZeros().toPlainString(),
                ),
            )
        }
        else -> null
    }
}

private val COLOR_SIGNO = Color(0xFFD32F2F)
private val COLOR_EXPONENTE = Color(0xFF1976D2)
private val COLOR_FRACCION = Color(0xFF388E3C)

/** Los 64 bits en color: signo (rojo), exponente (azul) y fracción (verde), en grupos de 4 para que se lean y se partan en líneas. */
@Composable
private fun Bits(a: AnatomiaDouble, etiqueta: String) {
    val b = a.binario
    val texto = buildAnnotatedString {
        withStyle(SpanStyle(color = COLOR_SIGNO, fontWeight = FontWeight.Bold)) { append(b.substring(0, 1)) }
        append("  ")
        withStyle(SpanStyle(color = COLOR_EXPONENTE, fontWeight = FontWeight.Bold)) { append(b.substring(1, 12).chunked(4).joinToString(" ")) }
        append("  ")
        withStyle(SpanStyle(color = COLOR_FRACCION)) { append(b.substring(12).chunked(4).joinToString(" ")) }
    }
    Text(texto, style = EstiloNumerico.copy(fontSize = 13.sp), modifier = Modifier.fillMaxWidth().testTag(etiqueta))
    Text(stringResource(R.string.cf_leyenda_bits), style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun claseTexto(a: AnatomiaDouble): String = stringResource(
    when (a.clase) {
        ClaseDouble.CERO -> if (a.signo == 1) R.string.cf_clase_menos_cero else R.string.cf_clase_cero
        ClaseDouble.SUBNORMAL -> R.string.cf_clase_subnormal
        ClaseDouble.NORMAL -> R.string.cf_clase_normal
        ClaseDouble.INFINITO -> R.string.cf_clase_infinito
        ClaseDouble.NAN -> R.string.cf_clase_nan
    },
)

@Composable
private fun Anatomia(a: AnatomiaDouble, prefijo: String) {
    Linea(a.x.toString(), "${prefijo}_valor")
    Bits(a, "${prefijo}_bits")
    Linea(a.hexadecimal, "${prefijo}_hex")
    Text(claseTexto(a), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("${prefijo}_clase"))
    a.exponente?.let { Text(stringResource(R.string.cf_exponente, a.campoExponente, it), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("${prefijo}_exponente")) }
    a.decimalExacto?.let {
        Text(stringResource(R.string.cf_decimal_exacto, it.count { c -> c.isDigit() }), style = MaterialTheme.typography.labelMedium)
        Linea(it, "${prefijo}_decimal")
    }
    if (a.x.isFinite()) {
        Linea(stringResource(R.string.cf_ulp, ComaFlotante.ulp(a.x).toString()), "${prefijo}_ulp")
        Linea(stringResource(R.string.cf_vecinos, ComaFlotante.anterior(a.x).toString(), ComaFlotante.siguiente(a.x).toString()), "${prefijo}_vecinos")
    }
}

@Composable
private fun Numero(s: SalidaComaFlotante.Numero) {
    SeccionResultado(stringResource(R.string.cf_resultado_x)) { Anatomia(s.x, "cf_x") }
    s.y?.let { y ->
        SeccionResultado(stringResource(R.string.cf_resultado_y), abiertaAlEmpezar = false) { Anatomia(y, "cf_y") }
        val d = s.distanciaUlps
        // tras probar los ejemplos: la distancia, en su recuadro con título (antes, una línea suelta)
        SeccionResultado(stringResource(R.string.cf_seccion_distancia)) {
            Text(
                when {
                    d == null -> stringResource(R.string.cf_distancia_no)
                    d == 0L -> stringResource(R.string.cf_iguales)
                    else -> stringResource(R.string.cf_distancia, kotlin.math.abs(d))
                },
                style = MaterialTheme.typography.bodyLarge, modifier = Modifier.testTag("cf_distancia"),
            )
        }
    }
}

@Composable
private fun Formulas(s: SalidaComaFlotante.Formulas) {
    val p = s.enPunto
    SeccionResultado(stringResource(R.string.cf_resultado_punto, p.x.toString())) {
        Column(Modifier.testTag("cf_en_punto")) {
            Linea(stringResource(R.string.cf_valor_f1, p.f1.toString(), p.error1.conCifras(3)), "cf_f1_valor")
            Linea(stringResource(R.string.cf_valor_f2, p.f2.toString(), p.error2.conCifras(3)), "cf_f2_valor")
            Linea(stringResource(R.string.cf_valor_ref, p.referencia.toString()), "cf_ref_valor")
        }
        Text(
            s.kappa?.let { stringResource(R.string.cf_kappa, it.conCifras(3), (it * ComaFlotante.U).conCifras(2)) } ?: stringResource(R.string.cf_kappa_no),
            style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("cf_kappa"),
        )
    }
    s.grafica?.let { g ->
        // corrección tras la 30E: la gráfica con el aspecto del carrusel común, como en los demás módulos
        CarruselGraficas(listOf(GraficaResultado(stringResource(R.string.cf_grafica), "cf_grafica") { alto ->
            LinePlot(g, stringResource(R.string.rz_grafica_descripcion, stringResource(R.string.cf_grafica)), Modifier.testTag("cf_grafica"), alto = alto)
            Text(stringResource(R.string.cf_leyenda_grafica), style = MaterialTheme.typography.bodySmall)
        }), "_cf")
    }
}

@Composable
private fun Suma(s: SalidaComaFlotante.Suma) {
    val v = s.sumas
    SeccionResultado(stringResource(R.string.cf_resultado_suma, v.n)) {
        Column(Modifier.testTag("cf_sumas")) {
            Linea(stringResource(R.string.cf_suma_ingenua, v.ingenua.toString(), v.error(v.ingenua).conCifras(3)), "cf_ingenua")
            Linea(stringResource(R.string.cf_suma_kahan, v.kahan.toString(), v.error(v.kahan).conCifras(3)), "cf_kahan")
            Linea(stringResource(R.string.cf_suma_neumaier, v.neumaier.toString(), v.error(v.neumaier).conCifras(3)), "cf_neumaier")
            Linea(stringResource(R.string.cf_suma_exacta, v.exactaRedondeada.aTexto()), "cf_exacta_redondeada")
        }
        Text(stringResource(R.string.cf_suma_exacta_decimal), style = MaterialTheme.typography.labelMedium)
        Linea(v.exacta.stripTrailingZeros().toPlainString(), "cf_exacta")
        Text(stringResource(R.string.cf_duracion, s.duracionMs), style = MaterialTheme.typography.bodySmall)
    }
}
