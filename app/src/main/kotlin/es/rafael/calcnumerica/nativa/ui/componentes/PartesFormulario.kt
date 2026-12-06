package es.rafael.calcnumerica.nativa.ui.componentes

import androidx.compose.ui.unit.sp
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.dominio.NivelPrecision
import es.rafael.calcnumerica.nativa.ui.conIndices

/** Las tres partes de un formulario de módulo (fase 16D), siempre en este orden: qué se resuelve, con qué método y los ajustes finos. */
enum class ParteFormulario(val titulo: Int, val etiqueta: String) {
    PROBLEMA(R.string.form_problema, "parte_problema"),
    METODO(R.string.form_metodo, "parte_metodo"),
}

/**
 * El título de una parte del formulario: «Problema» o «Método» (las opciones van en [OpcionesPlegables]). A-008 (propuestas de A): a 17 sp, para
 * que cada bloque del formulario se vea de un vistazo.
 */
@Composable
fun TituloParte(parte: ParteFormulario, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(top = 4.dp).testTag(parte.etiqueta)) {
        Text(
            stringResource(parte.titulo), style = MaterialTheme.typography.titleMedium.copy(fontSize = 17.sp, lineHeight = 22.sp), color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.semantics { heading() },
        )
        HorizontalDivider(Modifier.padding(top = 2.dp), color = MaterialTheme.colorScheme.outlineVariant)
    }
}

/**
 * «Opciones» del método (tolerancias, iteraciones, niveles…), plegadas al empezar: casi nunca hay que tocarlas y así el formulario se queda en lo
 * que importa. Plegadas muestran un [resumen] de sus valores; se abren solas si una de ellas tiene un error ([abrir]).
 */
@Composable
fun OpcionesPlegables(resumen: String, modifier: Modifier = Modifier, abrir: Boolean = false, contenido: @Composable ColumnScope.() -> Unit) {
    var abiertas by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(abrir) { if (abrir) abiertas = true }
    val estado = stringResource(if (abiertas) R.string.seccion_abierta else R.string.seccion_cerrada)
    OutlinedCard(modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button) { abiertas = !abiertas }
                .semantics { stateDescription = estado }
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .testTag(ETIQUETA_OPCIONES),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.form_opciones), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.tituloDeCaja())
                if (!abiertas && resumen.isNotBlank()) {
                    // fase 30C: cada tolerancia con su sentido delante («Precisión alta: tolerancia relativa 1e-10»)
                    val niveles = NivelPrecision.entries.associateWith { stringResource(it.texto) }
                    Text(NivelPrecision.anotar(resumen) { niveles.getValue(it) }.conIndices(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.testTag("opciones_resumen"))
                }
            }
            Text(stringResource(if (abiertas) R.string.ay_cerrar else R.string.ay_abrir), style = MaterialTheme.typography.titleMedium)
        }
        if (abiertas) {
            Column(Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, bottom = 10.dp).testTag("opciones_contenido"), verticalArrangement = Arrangement.spacedBy(8.dp)) { contenido() }
        }
    }
}

/** Etiqueta de prueba de la cabecera de [OpcionesPlegables] (una por pantalla). */
const val ETIQUETA_OPCIONES = "opciones_metodo"

/** «Nombre: valor · nombre: valor» para el resumen de las opciones plegadas. */
fun resumenOpciones(vararg pares: Pair<String, String>): String = pares.filter { it.second.isNotBlank() }.joinToString(" · ") { (n, v) -> "$n: ${v.trim()}" }

/**
 * Fase 20E: los ejemplos de un módulo que tiene varios, en una parte plegable «Ejemplos (N)», cerrada al empezar, que va DESPUÉS del formulario y del
 * botón Calcular (no al comienzo de la pantalla). Etiquetas de prueba: `seccion_ejemplos` (el encabezado) y las de cada ejemplo.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SeccionEjemplos(numero: Int, modifier: Modifier = Modifier, contenido: @Composable FlowRowScope.() -> Unit) {
    var abierta by rememberSaveable { mutableStateOf(false) }
    val estado = stringResource(if (abierta) R.string.seccion_abierta else R.string.seccion_cerrada)
    OutlinedCard(modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button) { abierta = !abierta }
                .semantics { stateDescription = estado }
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .testTag("seccion_ejemplos"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.ejemplos_n, numero), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Text(stringResource(if (abierta) R.string.ay_cerrar else R.string.ay_abrir), style = MaterialTheme.typography.titleMedium)
        }
        if (abierta) {
            FlowRow(
                Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 10.dp).testTag("lista_ejemplos"),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                content = contenido,
            )
        }
    }
}
