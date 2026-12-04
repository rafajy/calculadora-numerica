package es.rafael.calcnumerica.nativa.ui.funciones

import es.rafael.calcnumerica.nativa.ui.componentes.BotonBorrarCampo
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.ui.teclado.CampoConTecladoApp
import es.rafael.calcnumerica.nativa.ui.componentes.DialogoEditor
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.TextRange
import es.rafael.calcnumerica.nativa.sesion.FuncionVista
import es.rafael.calcnumerica.nativa.ui.theme.EstiloNumerico
import es.rafael.calcnumerica.nativa.ui.variables.AccionesFila

/** Lista de funciones definidas: Insertar · Editar · Duplicar · Gráfica · Eliminar. */
@Composable
fun FuncionesLista(
    funciones: List<FuncionVista>,
    onInsertar: (String) -> Unit,
    onEditar: (FuncionVista) -> Unit,
    onDuplicar: (FuncionVista) -> Unit,
    onEliminar: (FuncionVista) -> Unit,
    onGrafica: (FuncionVista) -> Unit = {},
) {
    for (f in funciones) {
        Card(Modifier.fillMaxWidth().testTag("funcion_${f.nombre}")) {
            Column(Modifier.padding(12.dp)) {
                Text(f.descripcion, style = EstiloNumerico.copy(fontSize = 14.sp), modifier = Modifier.testTag("funcion_texto_${f.nombre}"))
                AccionesFila(
                    nombre = f.nombre,
                    prefijo = "funcion",
                    puedeEditar = true,
                    onInsertar = { onInsertar(f.nombre) },
                    onEditar = { onEditar(f) },
                    onDuplicar = { onDuplicar(f) },
                    onEliminar = { onEliminar(f) },
                    extra = {
                        TextButton(onClick = { onGrafica(f) }, modifier = Modifier.testTag("funcion_grafica_${f.nombre}")) { Text(stringResource(R.string.accion_grafica), fontSize = 12.sp) }
                    },
                )
            }
        }
    }
}

/**
 * Crear una función nueva (nombre, parámetros y cuerpo) o editar los parámetros y el cuerpo de una existente. El cuerpo se escribe con el teclado de
 * la app si así está en Ajustes (fase 18B); el nombre y los parámetros, con el de Android.
 */
@Composable
fun DialogoFuncion(original: FuncionVista?, onDefinir: (String, (ErrorNumerico?) -> Unit) -> Unit, onCerrar: () -> Unit) {
    var nombre by remember { mutableStateOf(original?.nombre ?: "") }
    var parametros by remember { mutableStateOf(original?.parametros?.joinToString(", ") ?: "x") }
    var cuerpo by remember { (original?.cuerpo ?: "").let { mutableStateOf(TextFieldValue(it, TextRange(it.length))) } }
    var mensaje by remember { mutableStateOf<String?>(null) }
    val opciones = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false, keyboardType = KeyboardType.Text, imeAction = ImeAction.Done)
    DialogoEditor(
        titulo = stringResource(if (original == null) R.string.vf_nueva_funcion else R.string.vf_editar_funcion),
        etiquetaTest = "dialogo_funcion",
        onCerrar = onCerrar,
        botones = {
            TextButton(onClick = onCerrar, modifier = Modifier.testTag("boton_definicion_cancelar")) { Text(stringResource(R.string.accion_cancelar)) }
            TextButton(
                onClick = {
                    val parametrosLimpios = parametros.split(',').map { it.trim() }.filter { it.isNotEmpty() }.joinToString(",")
                    onDefinir("${nombre.trim()}($parametrosLimpios)=${cuerpo.text.trim()}") { error -> if (error == null) onCerrar() else mensaje = error.mensaje }
                },
                modifier = Modifier.testTag("boton_definicion_guardar"),
            ) { Text(stringResource(R.string.guardar_confirmar)) }
        },
    ) {
        OutlinedTextField(
            value = nombre,
            onValueChange = { nombre = it; mensaje = null },
            label = { Text(stringResource(R.string.guardar_nombre)) },
            enabled = original == null,
            singleLine = true,
            keyboardOptions = opciones,
            trailingIcon = if (nombre.isNotEmpty()) { { BotonBorrarCampo("campo_funcion_nombre_borrar") { nombre = ""; mensaje = null } } } else null,
            modifier = Modifier.fillMaxWidth().testTag("campo_funcion_nombre"),
        )
        OutlinedTextField(
            value = parametros,
            onValueChange = { parametros = it; mensaje = null },
            label = { Text(stringResource(R.string.vf_parametros)) },
            singleLine = true,
            keyboardOptions = opciones,
            trailingIcon = if (parametros.isNotEmpty()) { { BotonBorrarCampo("campo_funcion_parametros_borrar") { parametros = ""; mensaje = null } } } else null,
            modifier = Modifier.fillMaxWidth().testTag("campo_funcion_parametros"),
        )
        val alEscribir = { v: TextFieldValue -> if (v.text != cuerpo.text) mensaje = null; cuerpo = v }
        CampoConTecladoApp(cuerpo, alEscribir, variasLineas = false) { registro ->
            OutlinedTextField(
                value = cuerpo,
                onValueChange = alEscribir,
                label = { Text(stringResource(R.string.vf_cuerpo)) },
                isError = mensaje != null,
                keyboardOptions = opciones,
                trailingIcon = if (cuerpo.text.isNotEmpty()) { { BotonBorrarCampo("campo_funcion_cuerpo_borrar") { alEscribir(androidx.compose.ui.text.input.TextFieldValue("")) } } } else null,
                modifier = Modifier.fillMaxWidth().testTag("campo_funcion_cuerpo").then(registro),
            )
        }
        mensaje?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("texto_error_definicion")) }
    }
}
