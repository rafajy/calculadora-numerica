package es.rafael.calcnumerica.nativa.ui.componentes

import androidx.compose.material3.FilledTonalButton
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.ui.conIndices
import es.rafael.calcnumerica.nativa.ui.iconos.Iconos

/** Un ejemplo de un módulo, para la fila de ejemplos: su [nombre] visible, su [etiqueta] de prueba y qué hace al tocarlo. */
class EjemploUi(val nombre: String, val etiqueta: String, val alTocar: () -> Unit)

/** A partir de este ancho la pantalla del módulo se parte en dos paneles: datos a la izquierda y resultado a la derecha. */
private val ANCHO_DOS_PANELES = 600.dp

/**
 * Fase 29A: el armazón común de la pantalla de un módulo, para desplazarse lo menos posible:
 * - la cabecera de siempre (la barra de la app con la Calculadora, «Volver», el título y «Calcular»), con un botón ⓘ si hay [ayuda] (el texto de
 *   ayuda ya no ocupa el principio de la pantalla);
 * - el [formulario] y el botón Calcular (`<prefijo>_calcular`, grande y con el triángulo de «ejecutar»), con el progreso y Cancelar
 *   (`<prefijo>_progreso`, `<prefijo>_cancelar`);
 * - los [ejemplos] debajo de Calcular, en varias líneas si no caben (nunca una fila que haya que deslizar, ni al principio de la pantalla); al
 *   tocar uno, el formulario se abre (para ver lo que ha rellenado);
 * - el [resultado] (con el formulario plegado, los ejemplos van después de él: para probar otro al acabar de leerlo).
 *
 * Al llegar un resultado NUEVO ([claveResultado] cambia) el formulario se pliega en una línea con el [resumen] de los datos (`formulario_resumen`),
 * con un botón «Cambiar los datos» (`formulario_editar`), que lo abre para volver a editarlo: así el resultado ocupa la pantalla. No se pliega al entrar con un resultado que ya estaba (al girar el móvil
 * o al volver a la pantalla) ni cuando [abrirFormulario] (un error de entrada que hay que ver). A partir de 600 dp de ancho (horizontal y tabletas)
 * hay dos paneles y el formulario no se pliega nunca.
 */
@Composable
fun PantallaModulo(
    titulo: String,
    etiquetaPantalla: String,
    prefijo: String,
    textoCalcular: String,
    onVolver: () -> Unit,
    onCalcular: () -> Unit,
    calculando: Boolean,
    onCancelar: () -> Unit,
    resumen: String,
    claveResultado: Any?,
    modifier: Modifier = Modifier,
    ayuda: String? = null,
    ejemplos: List<EjemploUi> = emptyList(),
    abrirFormulario: Boolean = false,
    usaAngulos: Boolean = true,
    debajoDeCalcular: @Composable ColumnScope.() -> Unit = {},
    formulario: @Composable ColumnScope.() -> Unit,
    resultado: @Composable ColumnScope.() -> Unit,
) {
    var verAyuda by rememberSaveable { mutableStateOf(false) }
    var plegado by rememberSaveable { mutableStateOf(false) }
    val clave = claveResultado?.let { System.identityHashCode(it) } ?: 0
    var ultimaClave by rememberSaveable { mutableIntStateOf(clave) }
    val desplazamiento = rememberScrollState()
    val desplazamientoResultado = rememberScrollState()
    LaunchedEffect(clave) {
        if (clave != ultimaClave) {
            ultimaClave = clave
            plegado = clave != 0
            // al plegar, arriba del todo: el resumen y el resultado entero quedan a la vista (después de que la tarjeta se haya traído a la vista)
            if (plegado) {
                withFrameNanos { }
                withFrameNanos { }
                desplazamiento.animateScrollTo(0)
            }
        }
    }
    val acciones: @Composable RowScope.() -> Unit = {
        if (ayuda != null) {
            val descripcion = stringResource(R.string.pm_ayuda)
            IconButton(onClick = { verAyuda = !verAyuda }, modifier = Modifier.size(48.dp).semantics { contentDescription = descripcion }.testTag("boton_ayuda_pantalla")) {
                Icon(Iconos.Info, contentDescription = null, modifier = Modifier.size(22.dp))
            }
        }
    }
    Scaffold(
        modifier = modifier.testTag(etiquetaPantalla),
        topBar = { CabeceraModulo(titulo, onVolver = onVolver, onCalcular = onCalcular, calculando = calculando, usaAngulos = usaAngulos, acciones = acciones) },
    ) { relleno ->
        BoxWithConstraints(Modifier.fillMaxSize().padding(relleno)) {
            val dosPaneles = maxWidth >= ANCHO_DOS_PANELES
            // con dos paneles el formulario está siempre abierto (y al pasar a uno, p. ej. al abrir el teclado de la app en horizontal, sigue abierto)
            LaunchedEffect(dosPaneles) { if (dosPaneles) plegado = false }
            val tocarEjemplo: (EjemploUi) -> Unit = { ej ->
                plegado = false
                ej.alTocar()
            }
            val cerrado = !dosPaneles && plegado && !abrirFormulario && clave != 0
            @Composable
            fun ColumnScope.datos() {
                if (verAyuda && ayuda != null) {
                    Surface(color = MaterialTheme.colorScheme.secondaryContainer, contentColor = MaterialTheme.colorScheme.onSecondaryContainer, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Text(ayuda.conIndices(), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(10.dp).testTag("ayuda_pantalla"))
                    }
                }
                if (cerrado) {
                    // plegado: solo el resumen («Calcular» sigue en la cabecera); así el resultado entero cabe sin desplazarse
                    FormularioPlegado(resumen) { plegado = false }
                } else {
                    formulario()
                    // grande, del color principal y con el triángulo de «ejecutar»: que no haya duda de dónde se calcula
                    Button(onClick = onCalcular, enabled = !calculando, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("${prefijo}_calcular")) {
                        Icon(Iconos.Ejecutar, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(textoCalcular, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                    }
                }
                if (calculando) {
                    LinearProgressIndicator(Modifier.fillMaxWidth().testTag("${prefijo}_progreso"))
                    OutlinedButton(onClick = onCancelar, modifier = Modifier.fillMaxWidth().testTag("${prefijo}_cancelar")) { Text(stringResource(R.string.rz_cancelar)) }
                }
                if (!cerrado) {
                    debajoDeCalcular()
                    if (ejemplos.isNotEmpty()) FilaEjemplos(ejemplos, tocarEjemplo)
                }
            }
            // una sola estructura para uno y dos paneles: los datos están siempre en el mismo sitio del árbol, así que al cambiar de disposición
            // (girar, abrir el teclado de la app en horizontal) el campo con el foco no se pierde
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(if (dosPaneles) 12.dp else 0.dp)) {
                Column(Modifier.weight(if (dosPaneles) 0.45f else 1f).fillMaxHeight().verticalScroll(desplazamiento).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    datos()
                    if (!dosPaneles) resultado()
                    // con el formulario plegado, los ejemplos van al final: para probar otro después de leer el resultado
                    if (cerrado && ejemplos.isNotEmpty()) FilaEjemplos(ejemplos, tocarEjemplo)
                }
                if (dosPaneles) {
                    Column(Modifier.weight(0.55f).fillMaxHeight().verticalScroll(desplazamientoResultado).padding(12.dp).testTag("panel_resultado"), verticalArrangement = Arrangement.spacedBy(8.dp)) { resultado() }
                }
            }
        }
    }
}

/** Los ejemplos: «Ejemplos para probar:» y un chip por ejemplo, en tantas líneas como hagan falta (sin desplazamiento a lo ancho). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FilaEjemplos(ejemplos: List<EjemploUi>, alTocar: (EjemploUi) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 4.dp).testTag("fila_ejemplos")) {
        Text(stringResource(R.string.pm_prueba_con), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (ej in ejemplos) {
                AssistChip(onClick = { alTocar(ej) }, label = { Text(ej.nombre.conIndices(), fontSize = 14.sp, maxLines = 1) }, modifier = Modifier.testTag(ej.etiqueta))
            }
        }
    }
}

/**
 * El formulario plegado: los datos con los que se calculó y un botón bien visible, «Cambiar los datos» (`formulario_editar`), que lo vuelve a abrir
 * (tocar el recuadro entero también lo abre).
 */
@Composable
private fun FormularioPlegado(resumen: String, onAbrir: () -> Unit) {
    Surface(
        onClick = onAbrir, color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("formulario_resumen"),
    ) {
        Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(stringResource(R.string.pm_datos), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(resumen.conIndices(), style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            FilledTonalButton(onClick = onAbrir, modifier = Modifier.padding(top = 4.dp).heightIn(min = 48.dp).testTag("formulario_editar")) {
                Icon(Iconos.Editar, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.pm_editar))
            }
        }
    }
}
