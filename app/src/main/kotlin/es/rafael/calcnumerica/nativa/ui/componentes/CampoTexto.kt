package es.rafael.calcnumerica.nativa.ui.componentes

import androidx.compose.material.icons.outlined.Close
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.heightIn
import es.rafael.calcnumerica.nativa.ui.conIndices
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.sp
import es.rafael.calcnumerica.nativa.dominio.EtiquetaCorta
import es.rafael.calcnumerica.nativa.dominio.FormulaCampo
import es.rafael.calcnumerica.nativa.ui.LocalAjustesApp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.dominio.NivelPrecision
import es.rafael.calcnumerica.nativa.ui.teclado.CampoConTecladoApp
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType

/**
 * Un campo de texto de un formulario de módulo: se DESHABILITA, con el [motivoNo] debajo, si el método no lo usa (SPEC §6), y señala el
 * [mensajeError] si es el culpable del error de entrada ([etiquetaError] es su etiqueta de prueba). Sin sugerencias ni mayúsculas automáticas.
 * Deshabilitado no se dibuja como un campo vacío sino como una línea compacta con su nombre y el motivo (fase 16D): el formulario se lee mejor.
 * Un campo de tolerancia dice debajo su sentido llano con su valor («Precisión alta: tolerancia 1e-12», fase 30C).
 */
@Composable
fun CampoTexto(
    etiqueta: String,
    valor: String,
    etiquetaTest: String,
    modifier: Modifier = Modifier,
    habilitado: Boolean = true,
    motivoNo: String? = null,
    mensajeError: String? = null,
    etiquetaError: String = "error_entrada",
    ayuda: String? = null,
    /** Líneas visibles: con más de 1 el campo es de varias líneas (Intro añade una línea). */
    lineas: Int = 1,
    /** Fase 18C: el campo admite derivadas (y′): el teclado de la app ofrece la tecla ′. */
    prima: Boolean = false,
    /** Propuestas de A (A-031): el texto en letra monoespaciada (el código de Programas, para que se vean las sangrías). */
    monoespaciada: Boolean = false,
    alCambiar: (String) -> Unit,
) {
    val (campo, alEscribir) = rememberCampoSincrono(valor, alCambiar)
    val registro = LocalRegistroFormulario.current
    if (!habilitado && mensajeError == null) {
        if (registro != null) {
            // fase 30D: en el armazón común, plegado con los demás en «Otros datos de otros métodos»
            DisposableEffect(registro, etiquetaTest, etiqueta, motivoNo) {
                registro.anotarSinUso(DatoSinUso(etiquetaTest, etiqueta, motivoNo))
                onDispose { registro.quitarSinUso(etiquetaTest) }
            }
        } else {
            CampoSinUso(etiqueta, etiquetaTest, motivoNo, modifier)
        }
        return
    }
    if (registro != null) {
        val vacio = valor.isBlank()
        DisposableEffect(registro, etiquetaTest) { onDispose { registro.quitarCampo(etiquetaTest) } }
        SideEffect { registro.anotarCampo(etiquetaTest, vacio) }
    }
    // fase 30D (U13): una etiqueta larga se queda en lo corto; su explicación va debajo del campo
    val (corta, apoyo) = remember(etiqueta) { EtiquetaCorta.partir(etiqueta) }
    val formula = if (LocalAjustesApp.current.formulaBonita && habilitado) remember(valor) { FormulaCampo.caja(valor) } else null
    Column(modifier) {
        // fase 18B: con el teclado de la app en los módulos, el campo se escribe con él
        CampoConTecladoApp(campo, alEscribir, variasLineas = lineas > 1, prima = prima) { registro ->
        OutlinedTextField(
            value = campo,
            onValueChange = alEscribir,
            label = { Text(corta.conIndices(), maxLines = 1, overflow = TextOverflow.Ellipsis) }, // auditoría BUG-002: con «…» si no cabe
            enabled = habilitado,
            isError = mensajeError != null,
            singleLine = lineas <= 1,
            textStyle = if (monoespaciada) androidx.compose.material3.LocalTextStyle.current.merge(es.rafael.calcnumerica.nativa.ui.theme.EstiloNumerico) else androidx.compose.material3.LocalTextStyle.current,
            minLines = lineas.coerceAtLeast(1),
            maxLines = if (lineas <= 1) 1 else lineas + 4,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false, keyboardType = KeyboardType.Text, imeAction = if (lineas <= 1) ImeAction.Next else ImeAction.Default),
            // corrección tras la 30F: ✕ al final del campo borra todo lo escrito de una vez
            trailingIcon = if (campo.text.isNotEmpty() && habilitado) { { BotonBorrarCampo("${etiquetaTest}_borrar") { alEscribir(androidx.compose.ui.text.input.TextFieldValue("")) } } } else null,
            modifier = Modifier.fillMaxWidth().testTag(etiquetaTest).then(registro),
        )
        }
        // fase 30D (decisión 15): lo escrito en notación matemática, si aporta algo (fracciones, potencias, raíces…)
        formula?.let { Formula(it, valor, Modifier.fillMaxWidth().padding(start = 4.dp, top = 2.dp).testTag("${etiquetaTest}_formula"), tamano = 18.sp) }
        apoyo?.let { Text(it.conIndices(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp).testTag("${etiquetaTest}_apoyo")) }
        when {
            mensajeError != null -> {
                Text(mensajeError.conIndices(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag(etiquetaError))
                // fase 29E: si el error tiene arreglo evidente, un botón lo aplica
                PropuestaError.para(valor, mensajeError)?.let { propuesta ->
                    androidx.compose.material3.TextButton(onClick = { alCambiar(propuesta) }, modifier = Modifier.heightIn(min = 48.dp).testTag("${etiquetaError}_propuesta")) {
                        Text(androidx.compose.ui.res.stringResource(es.rafael.calcnumerica.nativa.R.string.err_aplicar, propuesta).conIndices(), maxLines = 2)
                    }
                }
            }
            !habilitado && motivoNo != null -> Text(motivoNo.conIndices(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.testTag("${etiquetaTest}_motivo"))
            ayuda != null -> Text(ayuda.conIndices(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            // fase 30C: un campo de tolerancia dice su sentido delante de su valor: «Precisión alta: tolerancia 1e-12»
            NivelPrecision.esTolerancia(etiqueta) -> NivelPrecision.deTexto(valor)?.let { n ->
                Text(
                    stringResource(R.string.prec_formato, stringResource(n.texto), valor.trim()), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.testTag("${etiquetaTest}_precision"),
                )
            }
        }
    }
}

/**
 * Un campo que el método elegido no usa (fase 16D): una línea discreta «nombre: no se usa» con el motivo debajo, en lugar de un cuadro de texto
 * apagado del mismo tamaño que los que sí se rellenan. Sigue siendo el nodo [etiquetaTest], deshabilitado para la accesibilidad.
 */
@Composable
internal fun CampoSinUso(etiqueta: String, etiquetaTest: String, motivoNo: String?, modifier: Modifier) {
    Column(modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp)) {
        Text(
            stringResource(R.string.form_no_se_usa, etiqueta).conIndices(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag(etiquetaTest).semantics { disabled() },
        )
        if (motivoNo != null) {
            Text(motivoNo.conIndices(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline, modifier = Modifier.testTag("${etiquetaTest}_motivo"))
        }
    }
}

/**
 * Fase 29E: el arreglo de un error de entrada cuando es evidente:
 * - «¿Quisiste decir x*y?» del lenguaje (`xy` → `x*y`): se cambia ese nombre, como palabra entera;
 * - un número con coma decimal (`2,5`), que la app no lee: `2.5`.
 * `null` si no hay ninguno.
 */
object PropuestaError {
    private val sugerencia = Regex("«([^»]+)» no está definido.*¿Quisiste decir ([^?]+)\\?")
    private val comaDecimal = Regex("^\\s*-?\\d+,\\d+\\s*$")

    fun para(valor: String, mensaje: String): String? {
        sugerencia.find(mensaje)?.let { m ->
            val nombre = m.groupValues[1]
            val cambio = Regex("(?<![\\w.])" + Regex.escape(nombre) + "(?![\\w(])").replace(valor, Regex.escapeReplacement(m.groupValues[2].trim()))
            return cambio.takeIf { it != valor }
        }
        if (comaDecimal.matches(valor)) return valor.trim().replace(',', '.')
        return null
    }
}

/**
 * Corrección tras la 30F (pedida al probar): el ✕ al final de un campo de texto (buscador, fórmula, nombre) que borra todo lo escrito de una vez,
 * sin pulsar muchas veces la tecla de borrar. 48 dp; TalkBack lo lee «Borrar todo el campo».
 */
@Composable
fun BotonBorrarCampo(etiqueta: String, onBorrar: () -> Unit) {
    androidx.compose.material3.IconButton(onClick = onBorrar, modifier = Modifier.size(48.dp).testTag(etiqueta)) {
        androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Outlined.Close, contentDescription = androidx.compose.ui.res.stringResource(es.rafael.calcnumerica.nativa.R.string.campo_borrar))
    }
}
