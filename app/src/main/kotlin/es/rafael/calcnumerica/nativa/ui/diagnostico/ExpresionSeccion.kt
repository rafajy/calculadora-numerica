package es.rafael.calcnumerica.nativa.ui.diagnostico

import es.rafael.calcnumerica.nativa.ui.componentes.BotonBorrarCampo
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.expr.ModoAngulo
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.ui.comoTexto
import es.rafael.calcnumerica.nativa.ui.componentes.AccionGuardar
import es.rafael.calcnumerica.nativa.ui.componentes.ResultadoCard
import es.rafael.calcnumerica.nativa.ui.theme.EstiloNumerico

/** Campo de expresión, su resultado (o el error señalando el carácter) y el estado de la sesión. */
@Composable
fun SeccionExpresion(
    estado: EstadoDiagnostico,
    onCalcular: (String) -> Unit,
    modifier: Modifier = Modifier,
    onModoAngulo: (ModoAngulo) -> Unit = {},
    guardar: AccionGuardar? = null,
) {
    // El texto vive aquí (no en el ViewModel): así el cursor no salta al teclear y sobrevive a la rotación.
    var campo by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue("")) }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.expr_titulo), style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(
            value = campo,
            onValueChange = { campo = it },
            label = { Text(stringResource(R.string.expr_etiqueta)) },
            supportingText = { Text(stringResource(R.string.expr_ayuda)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.None,
                autoCorrectEnabled = false,
                keyboardType = KeyboardType.Text,
                imeAction = ImeAction.Go,
            ),
            keyboardActions = KeyboardActions(onGo = { onCalcular(campo.text) }),
            trailingIcon = if (campo.text.isNotEmpty()) { { BotonBorrarCampo("campo_expresion_borrar") { campo = androidx.compose.ui.text.input.TextFieldValue("") } } } else null,
            modifier = Modifier.fillMaxWidth().testTag("campo_expresion"),
        )
        SelectorAngulo(estado.modoAngulo, onModoAngulo)
        Button(onClick = { onCalcular(campo.text) }, modifier = Modifier.fillMaxWidth().testTag("boton_calcular")) {
            Text(stringResource(R.string.expr_calcular))
        }
        estado.salidaExpresion?.let { SalidaExpresionVista(it, guardar) }
        if (estado.ans != null || estado.variables.isNotEmpty() || estado.funciones.isNotEmpty()) TarjetaSesion(estado)
    }
}

/** Radianes / Grados: dos opciones excluyentes, cada una con su nombre (no solo un color) para accesibilidad. */
@Composable
internal fun SelectorAngulo(modo: ModoAngulo, onModoAngulo: (ModoAngulo) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.angulo_titulo), style = MaterialTheme.typography.labelLarge)
        FilterChip(
            selected = modo == ModoAngulo.RADIANES,
            onClick = { onModoAngulo(ModoAngulo.RADIANES) },
            label = { Text(stringResource(R.string.angulo_radianes)) },
            modifier = Modifier.testTag("modo_radianes"),
        )
        FilterChip(
            selected = modo == ModoAngulo.GRADOS,
            onClick = { onModoAngulo(ModoAngulo.GRADOS) },
            label = { Text(stringResource(R.string.angulo_grados)) },
            modifier = Modifier.testTag("modo_grados"),
        )
    }
}

/** Posición (desde 0) del carácter responsable de un error de expresión, o `null` si el error no tiene. */
internal fun posicionDelError(error: ErrorNumerico): Int? = when (error) {
    is ErrorNumerico.ExpresionInvalida -> error.posicion
    is ErrorNumerico.EvaluacionFallida -> error.posicion
    is ErrorNumerico.NombreNoDefinido -> error.posicion
    else -> null
}

@Composable
internal fun SalidaExpresionVista(salida: SalidaExpresion, guardar: AccionGuardar? = null) {
    val resultado = salida.resultado
    val posicion = (resultado as? Resultado.Fallo)?.let { posicionDelError(it.error) }
    if (resultado is Resultado.Fallo && posicion != null) {
        ErrorConPosicion(texto = salida.texto, posicion = posicion, mensaje = resultado.error.mensaje)
    } else {
        ResultadoCard(resultado, duracionMs = null, sufijo = "_expr", guardar = guardar, desplazarAlAparecer = false) // el campo de arriba debe seguir a la vista
    }
}

/** Muestra lo escrito y, debajo, un `^` en la columna del carácter que causó el error. */
@Composable
internal fun ErrorConPosicion(texto: String, posicion: Int, mensaje: String) {
    val marcador = " ".repeat(posicion.coerceIn(0, texto.length)) + "^"
    Card(
        modifier = Modifier.fillMaxWidth().testTag("tarjeta_error_expresion"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.expr_error_titulo), style = MaterialTheme.typography.titleMedium)
            Text(mensaje, modifier = Modifier.testTag("texto_error_expr"))
            Column(Modifier.horizontalScroll(rememberScrollState())) {
                Text(texto, style = EstiloNumerico, modifier = Modifier.testTag("texto_expresion_evaluada"))
                Text(marcador, style = EstiloNumerico, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("marcador_error"))
            }
        }
    }
}

@Composable
private fun TarjetaSesion(estado: EstadoDiagnostico) {
    Card(modifier = Modifier.fillMaxWidth().testTag("tarjeta_sesion")) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(stringResource(R.string.sesion_titulo), style = MaterialTheme.typography.titleMedium)
            estado.ans?.let { Text(stringResource(R.string.sesion_ans, it.comoTexto()), style = EstiloNumerico, modifier = Modifier.testTag("sesion_ans")) }
            val sinValor = stringResource(R.string.sesion_sin_valor)
            for (v in estado.variables) {
                val valor = v.valor?.comoTexto() ?: sinValor
                // «a = 3 → 3» sería redundante: si la expresión ya es el valor, se muestra una sola vez
                val repetida = v.fuente != null && v.fuente.filterNot { it.isWhitespace() } == valor.filterNot { it.isWhitespace() }
                val texto = if (v.fuente != null && !repetida) {
                    stringResource(R.string.sesion_variable_viva, v.nombre, v.fuente, valor)
                } else {
                    stringResource(R.string.sesion_variable, v.nombre, valor)
                }
                Text(texto, style = EstiloNumerico, modifier = Modifier.testTag("variable_${v.nombre}"))
            }
            for (f in estado.funciones) Text(f, style = EstiloNumerico)
        }
    }
}
