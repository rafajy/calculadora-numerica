package es.rafael.calcnumerica.nativa.ui.teclado

import es.rafael.calcnumerica.nativa.ui.componentes.BotonBorrarCampo
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.dominio.FuncionLenguaje
import es.rafael.calcnumerica.nativa.dominio.FuncionesLenguaje
import es.rafael.calcnumerica.nativa.dominio.GrupoFuncion
import es.rafael.calcnumerica.nativa.ui.componentes.textosRecursos
import es.rafael.calcnumerica.nativa.ui.conIndices
import es.rafael.calcnumerica.nativa.ui.theme.EstiloNumerico

/**
 * «Todas f(x)» (fase 16B): todas las funciones y constantes de la calculadora, por grupos, cada una con cómo se escribe, qué hace y un ejemplo con
 * su resultado. Al elegir una se inserta en el editor; se filtra por grupo con un toque, sin necesidad del teclado de Android.
 */
@Composable
fun PaletaFunciones(onElegir: (String) -> Unit, onCerrar: () -> Unit) {
    var grupo by rememberSaveable { mutableStateOf<GrupoFuncion?>(null) }
    var consulta by rememberSaveable { mutableStateOf("") }
    val t = textosRecursos()
    val encontradas = remember(consulta, grupo) { FuncionesLenguaje.buscar(consulta, t, grupo) }
    Dialog(onDismissRequest = onCerrar, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize().padding(8.dp).testTag("paleta_funciones"), shape = MaterialTheme.shapes.large, tonalElevation = 6.dp) {
            Column(Modifier.padding(12.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.paleta_titulo), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    TextButton(onClick = onCerrar, modifier = Modifier.testTag("paleta_cerrar")) { Text(stringResource(R.string.paleta_cerrar)) }
                }
                // fase 20C: buscador por nombre, firma o descripción (se combina con el grupo elegido)
                // con el teclado de Android, como Buscar: el de la app quedaría detrás de este diálogo a pantalla completa
                OutlinedTextField(
                    value = consulta,
                    onValueChange = { consulta = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.paleta_buscar)) },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false, imeAction = ImeAction.Search),
                    trailingIcon = if (consulta.isNotEmpty()) { { BotonBorrarCampo("paleta_buscar_borrar") { consulta = "" } } } else null,
                    modifier = Modifier.fillMaxWidth().testTag("paleta_buscar"),
                )
                // los grupos en UNA fila que se desplaza de lado (pedido al probar la 21C: en varias filas apenas dejaban ver las funciones)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 2.dp).testTag("paleta_grupos"), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(grupo == null, { grupo = null }, label = { Text(stringResource(R.string.paleta_todas)) }, modifier = Modifier.testTag("paleta_grupo_todas"))
                    for (g in GrupoFuncion.entries) {
                        FilterChip(grupo == g, { grupo = g }, label = { Text(stringResource(g.nombre)) }, modifier = Modifier.testTag("paleta_grupo_${g.name.lowercase()}"))
                    }
                }
                HorizontalDivider()
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).testTag("paleta_lista")) {
                    if (encontradas.isEmpty()) Text(stringResource(R.string.paleta_sin_resultados), Modifier.padding(top = 12.dp).testTag("paleta_sin_resultados"))
                    for (g in GrupoFuncion.entries.filter { grupo == null || it == grupo }) {
                        val delGrupo = encontradas.filter { it.grupo == g }
                        if (delGrupo.isEmpty()) continue
                        if (grupo == null) Text(stringResource(g.nombre), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 12.dp, bottom = 2.dp))
                        for (f in delGrupo) Entrada(f) { onElegir(f.insertar) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Entrada(f: FuncionLenguaje, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 8.dp).testTag("paleta_fn_${f.nombre}"), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(f.firma.conIndices(), style = EstiloNumerico, fontWeight = FontWeight.Bold)
        Text(stringResource(f.descripcion), style = MaterialTheme.typography.bodyMedium)
        Text(stringResource(R.string.paleta_ejemplo, f.ejemplo, f.resultado), style = EstiloNumerico.copy(fontSize = MaterialTheme.typography.bodySmall.fontSize), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    HorizontalDivider()
}
