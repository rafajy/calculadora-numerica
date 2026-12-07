package es.rafael.calcnumerica.nativa.ui.quimica

import java.lang.Math
import es.rafael.calcnumerica.nativa.ui.componentes.divisorDeFila
import es.rafael.calcnumerica.nativa.ui.componentes.resumenDe
import es.rafael.calcnumerica.nativa.ui.componentes.siUsa
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.nativa.ui.componentes.EjemploUi
import es.rafael.calcnumerica.nativa.ui.componentes.PantallaModulo
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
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
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.ui.Formularios
import es.rafael.calcnumerica.nativa.ui.RecordarFormulario
import es.rafael.calcnumerica.nativa.ui.componentes.AccionGuardar
import es.rafael.calcnumerica.nativa.ui.componentes.CabeceraModulo
import es.rafael.calcnumerica.nativa.ui.componentes.CampoTexto
import es.rafael.calcnumerica.nativa.ui.componentes.AccionesResultado
import es.rafael.calcnumerica.nativa.informes.ResumenResultado
import es.rafael.calcnumerica.nativa.informes.TablaResumen
import es.rafael.calcnumerica.nativa.ui.componentes.ParteFormulario
import es.rafael.calcnumerica.nativa.ui.componentes.SeccionResultado
import es.rafael.calcnumerica.nativa.ui.componentes.TituloParte
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
import es.rafael.calcnumerica.nativa.ui.viewModelConSesion
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

/** Módulo «Estequiometría» (fase 21I). */
@Composable
fun QuimicaScreen(onVolver: () -> Unit, viewModel: QuimicaViewModel = viewModelConSesion { QuimicaViewModel(it) }) {
    val estado by viewModel.estado.collectAsState()
    RecordarFormulario(estado.entrada, Formularios.ESTEQUIOMETRIA, viewModel, viewModel::cambiar)
    QuimicaContenido(estado, viewModel::cambiar, viewModel::calcular, viewModel::cancelar, viewModel::ejemploActual, AccionGuardar(viewModel::nombreSugerido, viewModel::guardarComoVariable), onVolver, onEjemploDe = { viewModel.ejemplo(it) })
}

private fun OperacionQuimica.nombreRes(): Int = when (this) {
    OperacionQuimica.AJUSTAR -> R.string.qu_op_ajustar
    OperacionQuimica.MASA_MOLAR -> R.string.qu_op_masa
    OperacionQuimica.CANTIDADES -> R.string.qu_op_cantidades
}

private fun OperacionQuimica.ayudaRes(): Int = when (this) {
    OperacionQuimica.AJUSTAR -> R.string.qu_ayuda_ajustar
    OperacionQuimica.MASA_MOLAR -> R.string.qu_ayuda_masa
    OperacionQuimica.CANTIDADES -> R.string.qu_ayuda_cantidades
}

private fun CampoQuimica.ayudaRes(): Int = when (this) {
    CampoQuimica.REACCION -> R.string.qu_ayuda_reaccion
    CampoQuimica.FORMULA -> R.string.qu_ayuda_formula
    CampoQuimica.CANTIDADES -> R.string.qu_ayuda_campo_cantidades
    CampoQuimica.RENDIMIENTO -> R.string.qu_ayuda_rendimiento
}

/**
 * Una fórmula o una ecuación con los subíndices y las cargas como texto pequeño desplazado (no con los caracteres índice de Unicode, que en el
 * móvil del usuario salen como rectángulos): las cifras tras un símbolo o un paréntesis bajan; la carga (+3, −2, +, −) sube como 3+, 2−.
 */
fun quimica(texto: String): AnnotatedString = buildAnnotatedString {
    val sub = SpanStyle(baselineShift = BaselineShift(-0.25f), fontSize = 0.72.em)
    val sup = SpanStyle(baselineShift = BaselineShift(0.45f), fontSize = 0.72.em)
    var i = 0
    while (i < texto.length) {
        val c = texto[i]
        val anterior = if (i > 0) texto[i - 1] else ' '
        when {
            c.isDigit() && (anterior.isLetter() || anterior == ')' || anterior == ']') -> {
                val ini = i
                while (i < texto.length && texto[i].isDigit()) i++
                withStyle(sub) { append(texto.substring(ini, i)) }
                continue
            }
            (c == '+' || c == '-' || c == '−') && (anterior.isLetterOrDigit() || anterior == ')' || anterior == ']') -> {
                // la carga de una especie: hasta el final de la palabra
                val ini = i
                i++
                while (i < texto.length && (texto[i].isDigit() || texto[i] == c)) i++
                val carga = texto.substring(ini, i)
                val numero = carga.drop(1).filter { it.isDigit() }
                val signo = if (c == '+') "+" else "−"
                val veces = carga.count { it == c }
                withStyle(sup) { append(if (numero.isNotEmpty()) numero + signo else if (veces > 1) veces.toString() + signo else signo) }
                continue
            }
            else -> append(c)
        }
        i++
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuimicaContenido(
    estado: EstadoQuimica,
    onEntrada: (EntradaQuimica) -> Unit,
    onCalcular: () -> Unit,
    onCancelar: () -> Unit,
    onEjemplo: () -> Unit,
    guardar: AccionGuardar?,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier,
    /** Fase 29D: los ejemplos con nombre. */
    onEjemploDe: (EjemploQuimicaNombrado) -> Unit = {},
) {
    val e = estado.entrada
    val error = estado.salida as? SalidaQuimica.ErrorEntrada
    PantallaModulo(
        titulo = stringResource(R.string.mod_estequiometria), etiquetaPantalla = "pantalla_quimica", prefijo = "qu", textoCalcular = stringResource(R.string.cabecera_calcular),
        onVolver = onVolver, onCalcular = onCalcular, calculando = estado.enCurso, onCancelar = onCancelar,
        resumen = e.campos().let { c -> resumenDe(e.reaccion.siUsa(CampoQuimica.REACCION in c), e.formula.siUsa(CampoQuimica.FORMULA in c), e.cantidades.siUsa(CampoQuimica.CANTIDADES in c)) }, claveResultado = estado.salida.takeIf { it !is SalidaQuimica.Nada && it !is SalidaQuimica.ErrorEntrada && it !is SalidaQuimica.Interrumpido },
        modifier = modifier, abrirFormulario = error != null, usaAngulos = false,
        ejemplos = listOf(EjemploUi(stringResource(R.string.pm_ej_actual), "qu_ejemplo", stringResource(R.string.pm_ej_actual_qm)) { onEjemplo() }) + EjemploQuimicaNombrado.entries.map { ej -> EjemploUi(stringResource(ej.nombre), "qu_ej_${ej.name.lowercase()}", stringResource(ej.queMuestra)) { onEjemploDe(ej) } },
        formulario = {
            TituloParte(ParteFormulario.METODO)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("qu_operaciones")) {
                for (op in OperacionQuimica.entries) {
                    FilterChip(e.operacion == op, { onEntrada(e.copy(operacion = op)) }, label = { Text(stringResource(op.nombreRes()), maxLines = 1) }, modifier = Modifier.testTag("qu_op_${op.name.lowercase()}"))
                }
            }
            Text(stringResource(e.operacion.ayudaRes()), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("qu_ayuda"))
            TituloParte(ParteFormulario.PROBLEMA)
            for (c in e.campos()) {
                CampoTexto(
                    etiqueta = stringResource(c.nombre), valor = e.valor(c), etiquetaTest = "qu_${c.name.lowercase()}",
                    mensajeError = error?.takeIf { it.campo == c }?.let { textoDelError(it) }, etiquetaError = "qu_error_entrada",
                    ayuda = stringResource(c.ayudaRes()), alCambiar = { onEntrada(e.con(c, it)) },
                )
            }
        },
        resultado = {
            Resultado(estado.salida, guardar)

        },
    )
}

@Composable
private fun textoDelError(e: SalidaQuimica.ErrorEntrada): String {
    val motivo = when (val m = e.motivo) {
        Motivo.Falta -> stringResource(R.string.rz_falta)
        Motivo.NoEsNumero -> stringResource(R.string.rz_no_numero)
        Motivo.NoEsEntero -> stringResource(R.string.rz_no_entero)
        is Motivo.Texto -> m.mensaje
    }
    return stringResource(R.string.rz_error_campo, stringResource(e.campo.nombre), motivo)
}

private val simbolos = DecimalFormatSymbols(Locale.forLanguageTag("es-ES")).apply { minusSign = '−' }

/** Hasta 4 decimales (las masas, los moles y los gramos de la tabla). */
fun cifras(x: Double): String = if (x != 0.0 && (Math.abs(x) < 1e-4 || Math.abs(x) >= 1e12)) DecimalFormat("0.####E0", simbolos).format(x) else DecimalFormat("#,##0.####", simbolos).format(x)

@Composable
private fun Celda(texto: AnnotatedString, ancho: Int, negrita: Boolean = false) {
    Text(texto, fontSize = 12.sp, fontWeight = if (negrita) FontWeight.Bold else FontWeight.Normal, maxLines = 1, modifier = Modifier.width(ancho.dp).padding(horizontal = 4.dp, vertical = 2.dp))
}

@Composable
private fun Resultado(s: SalidaQuimica, guardar: AccionGuardar?) {
    when (s) {
        SalidaQuimica.Nada, is SalidaQuimica.ErrorEntrada -> return
        is SalidaQuimica.Interrumpido -> SeccionResultado(stringResource(R.string.res_no_termino)) { Text(s.mensaje, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("qu_interrumpido")) }
        is SalidaQuimica.Ajuste -> SeccionResultado(stringResource(R.string.qu_resultado)) {
            SelectionContainer { Text(quimica(s.r.texto()), style = MaterialTheme.typography.titleMedium, modifier = Modifier.testTag("qu_ecuacion")) }
            Text(stringResource(R.string.qu_balance), style = MaterialTheme.typography.labelLarge)
            Column(Modifier.testTag("qu_balance")) {
                for ((el, izq, der) in s.balance) {
                    val nombre = if (el == "carga") stringResource(R.string.qu_carga) else el
                    Text(stringResource(R.string.qu_linea_balance, nombre, izq, der), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        is SalidaQuimica.Masa -> SeccionResultado(stringResource(R.string.qu_resultado)) {
            SelectionContainer { Text(quimica(s.f.texto), style = MaterialTheme.typography.titleMedium) }
            Text(stringResource(R.string.qu_masa_molar, cifras(s.f.masaMolar)), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.testTag("qu_masa"))
            Column(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).testTag("qu_composicion")) {
                Row(Modifier.background(MaterialTheme.colorScheme.surfaceVariant)) {
                    for ((t, a) in listOf(R.string.qu_col_elemento to 72, R.string.qu_col_atomos to 64, R.string.qu_col_aporta to 96, R.string.qu_col_porcentaje to 80)) Celda(AnnotatedString(stringResource(t)), a, true)
                }
                for (c in s.composicion) Row(Modifier.divisorDeFila()) {
                    Celda(AnnotatedString(c.elemento), 72); Celda(AnnotatedString(c.atomos.toString()), 64); Celda(AnnotatedString(cifras(c.masa)), 96); Celda(AnnotatedString(cifras(c.porcentaje)), 80)
                }
            }
        }
        is SalidaQuimica.Cantidades -> SeccionResultado(stringResource(R.string.qu_resultado)) {
            SelectionContainer { Text(quimica(s.r.texto()), style = MaterialTheme.typography.titleMedium, modifier = Modifier.testTag("qu_ecuacion")) }
            val lim = s.e.filas[s.e.limitante].especie.texto
            Text(buildAnnotatedString { append(stringResource(R.string.qu_limitante)); append(" "); append(quimica(lim)) }, modifier = Modifier.testTag("qu_limitante"))
            Text(stringResource(R.string.qu_avance, cifras(s.e.avance), cifras(100 * s.e.rendimiento)), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("qu_avance"))
            Column(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).testTag("qu_tabla")) {
                val cabeceras = listOf(R.string.qu_col_especie to 96, R.string.qu_col_coeficiente to 44, R.string.qu_col_masa to 80, R.string.qu_col_inicio to 88, R.string.qu_col_cambio to 88, R.string.qu_col_final to 88, R.string.qu_col_gramos to 96)
                Row(Modifier.background(MaterialTheme.colorScheme.surfaceVariant)) { for ((t, a) in cabeceras) Celda(AnnotatedString(stringResource(t)), a, true) }
                for ((k, f) in s.e.filas.withIndex()) Row(Modifier.divisorDeFila().testTag("qu_fila_$k")) {
                    Celda(quimica(f.especie.texto), 96, k == s.e.limitante)
                    Celda(AnnotatedString(f.coeficiente.toString()), 44)
                    Celda(AnnotatedString(cifras(f.masaMolar)), 80)
                    Celda(AnnotatedString(cifras(f.molesIniciales)), 88)
                    Celda(AnnotatedString((if (f.esReactivo) "−" else "+") + cifras(f.molesReaccion)), 88)
                    Celda(AnnotatedString(cifras(f.molesFinales)), 88)
                    Celda(AnnotatedString(cifras(f.gramosFinales)), 96)
                }
            }
        }
    }
    // rft 3: las mismas acciones que los demás módulos (Guardar, Copiar, Informe PDF y CSV)
    if (s !is SalidaQuimica.Interrumpido) resumenDe(s)?.let { AccionesResultado(it, "_qu", guardar, InterpreteQuimica.comoValor(s)) }
}

/** rft 3: el resultado de Estequiometría como datos, para Copiar, el informe PDF y el CSV (la composición y la tabla de cantidades). */
@Composable
private fun resumenDe(s: SalidaQuimica): ResumenResultado? {
    val res = stringResource(R.string.qu_resultado)
    val (lineas, tablas) = when (s) {
        is SalidaQuimica.Ajuste -> (listOf(res to s.r.texto()) + s.balance.map { (el, izq, der) ->
            stringResource(R.string.qu_balance) to stringResource(R.string.qu_linea_balance, if (el == "carga") stringResource(R.string.qu_carga) else el, izq, der)
        }) to emptyList()
        is SalidaQuimica.Masa -> listOf(res to s.f.texto, stringResource(R.string.qu_masa_molar, cifras(s.f.masaMolar)).let { it.substringBefore(": ") to it.substringAfter(": ") }) to listOf(
            TablaResumen(
                s.f.texto, listOf(R.string.qu_col_elemento, R.string.qu_col_atomos, R.string.qu_col_aporta, R.string.qu_col_porcentaje).map { stringResource(it) },
                s.composicion.map { c -> listOf<Any?>(c.elemento, c.atomos, c.masa, c.porcentaje) },
            ),
        )
        is SalidaQuimica.Cantidades -> listOf(
            res to s.r.texto(), stringResource(R.string.qu_limitante) to s.e.filas[s.e.limitante].especie.texto, res to stringResource(R.string.qu_avance, cifras(s.e.avance), cifras(100 * s.e.rendimiento)),
        ) to listOf(
            TablaResumen(
                s.r.texto(),
                listOf(R.string.qu_col_especie, R.string.qu_col_coeficiente, R.string.qu_col_masa, R.string.qu_col_inicio, R.string.qu_col_cambio, R.string.qu_col_final, R.string.qu_col_gramos).map { stringResource(it) },
                s.e.filas.map { f -> listOf<Any?>(f.especie.texto, f.coeficiente, f.masaMolar, f.molesIniciales, (if (f.esReactivo) -1 else 1) * f.molesReaccion, f.molesFinales, f.gramosFinales) },
            ),
        )
        else -> return null
    }
    return ResumenResultado(stringResource(R.string.mod_estequiometria), lineas = lineas, tablas = tablas)
}
