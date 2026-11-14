package es.rafael.calcnumerica.nativa.ui.teclado

import es.rafael.calcnumerica.nativa.R
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import es.rafael.calcnumerica.nativa.ui.theme.EstiloNumerico

/**
 * Teclado propio: las 10 pestañas de familia y «Todas f(x)» (el buscador de funciones), en dos filas de 6, y 7 filas × 6 columnas. Con [alturaFila] = `null` las filas se reparten
 * el alto disponible (disposición horizontal); si no, cada fila mide [alturaFila].
 *
 * Una pulsación larga sobre una tecla de función la marca (o desmarca) como favorita.
 */
@Composable
fun Teclado(
    familia: FamiliaTeclas,
    orden: List<FamiliaTeclas>,
    misFunciones: List<String>,
    onFamilia: (FamiliaTeclas) -> Unit,
    onTecla: (AccionTecla) -> Unit,
    onFavorita: (String) -> Unit,
    modifier: Modifier = Modifier,
    alturaFila: Dp? = 42.dp,
    misVariables: List<String> = emptyList(),
    mayusculas: Boolean = false,
    onPaleta: () -> Unit = {},
    /** Fase 18A: el teclado alternativo de Ajustes (tecla ⇧ y alternativas en pequeño). */
    alternativas: Boolean = true,
    /** La ⇧ está pulsada: cada tecla muestra en grande su alternativa, y la principal en pequeño. */
    alternativaActiva: Boolean = false,
    /** Fase 18B: el tamaño de las alternativas dibujadas en pequeño (Ajustes → Teclado). */
    tamanoAlternativa: TextUnit = TAMANO_ALTERNATIVA,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(ESPACIO)) {
        // las 10 familias y «Todas f(x)» a la vez, en dos filas de 6: nada que desplazar
        val grupos = orden.chunked(PESTANAS_POR_FILA)
        for ((k, grupo) in grupos.withIndex()) {
            Row(Modifier.fillMaxWidth().testTag("familias_${grupo.first().clave}"), horizontalArrangement = Arrangement.spacedBy(ESPACIO)) {
                for (f in grupo) {
                    val nombre = stringResource(f.nombre)
                    PestanaFamilia(f == familia, stringResource(f.corto), { onFamilia(f) }, Modifier.weight(1f).semantics { contentDescription = nombre }.testTag("familia_${f.clave}"))
                }
                if (k == grupos.lastIndex) {
                    val todas = stringResource(R.string.pestana_todas_desc)
                    PestanaFamilia(
                        false, stringResource(R.string.pestana_todas), onPaleta,
                        Modifier.weight((PESTANAS_POR_FILA - grupo.size).coerceAtLeast(1).toFloat()).semantics { contentDescription = todas }.testTag("familia_todas"),
                        destacada = true,
                    )
                }
            }
        }
        val filas = DisposicionTeclado.filas(familia, misFunciones, misVariables, mayusculas, alternativas, alternativaActiva)
        val conColorCientifico = DisposicionTeclado.filasColorCientifico(familia)
        Column(
            Modifier.fillMaxWidth().then(if (alturaFila == null) Modifier.weight(1f) else Modifier),
            verticalArrangement = Arrangement.spacedBy(ESPACIO),
        ) {
            filas.forEachIndexed { i, fila ->
                Row(
                    Modifier.fillMaxWidth().then(if (alturaFila == null) Modifier.weight(1f) else Modifier.height(alturaFila)),
                    horizontalArrangement = Arrangement.spacedBy(ESPACIO),
                ) {
                    fila.forEachIndexed { j, tecla ->
                        TeclaVista(
                            tecla = tecla,
                            cientifica = i in conColorCientifico,
                            alternativaActiva = alternativaActiva,
                            tamanoAlternativa = tamanoAlternativa,
                            onTecla = onTecla,
                            onFavorita = onFavorita,
                            etiquetaTest = "tecla_${i}_$j",
                            modifier = Modifier.weight(tecla.ancho.toFloat()).fillMaxSize().testTag("tecla_${i}_$j"),
                        )
                    }
                }
            }
        }
    }
}

/** Pestaña compacta (30 dp): las 11 caben a la vez a 320 dp de ancho, que no es el caso de un `FilterChip`. */
@Composable
private fun PestanaFamilia(seleccionada: Boolean, nombre: String, onClick: () -> Unit, modifier: Modifier, destacada: Boolean = false) {
    val colores = MaterialTheme.colorScheme
    Surface(
        selected = seleccionada,
        onClick = onClick,
        color = when {
            seleccionada -> colores.secondaryContainer
            destacada -> colores.tertiaryContainer
            else -> colores.surface
        },
        contentColor = when {
            seleccionada -> colores.onSecondaryContainer
            destacada -> colores.onTertiaryContainer
            else -> colores.onSurface
        },
        border = if (seleccionada) null else androidx.compose.foundation.BorderStroke(1.dp, colores.outline),
        shape = RoundedCornerShape(8.dp),
        modifier = modifier.height(ALTURA_PESTANA).semantics { role = Role.Tab },
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(nombre, fontSize = 11.sp, maxLines = 1, softWrap = false, textAlign = TextAlign.Center)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TeclaVista(
    tecla: Tecla,
    cientifica: Boolean,
    alternativaActiva: Boolean,
    tamanoAlternativa: TextUnit,
    onTecla: (AccionTecla) -> Unit,
    onFavorita: (String) -> Unit,
    etiquetaTest: String,
    modifier: Modifier,
) {
    val colores = MaterialTheme.colorScheme
    val esCifra = tecla.accion is AccionTecla.Insertar && tecla.etiqueta.length == 1 && tecla.etiqueta[0].isDigit()
    val fondo = when {
        !tecla.activa -> colores.surfaceVariant.copy(alpha = 0.4f)
        tecla.marcada -> colores.primary
        cientifica -> colores.primaryContainer
        esCifra -> colores.surfaceVariant
        else -> colores.secondaryContainer
    }
    val texto = when {
        !tecla.activa -> colores.onSurfaceVariant.copy(alpha = 0.5f)
        tecla.marcada -> colores.onPrimary
        cientifica -> colores.onPrimaryContainer
        esCifra -> colores.onSurfaceVariant
        else -> colores.onSecondaryContainer
    }
    // fase 18A: con la ⇧ pulsada vale (y se ve en grande) la alternativa; la otra etiqueta va en pequeño en la esquina
    val alternativa = tecla.alternativa
    val efectiva = tecla.efectiva(alternativaActiva)
    // la barra espaciadora (fase 18D) se ve con su nombre, no con el espacio que escribe
    val visible = efectiva.etiquetaVista?.let { stringResource(it) } ?: efectiva.etiqueta
    val pequena = when {
        alternativa == null -> null
        alternativaActiva -> tecla.etiqueta
        else -> alternativa.etiqueta
    }
    val propia = tecla.descripcion?.let { stringResource(it) } ?: tecla.etiqueta
    val descripcion = when {
        alternativa == null -> propia
        alternativaActiva -> alternativa.descripcion?.let { stringResource(it) } ?: alternativa.etiqueta
        else -> stringResource(R.string.tecla_con_alternativa, propia, alternativa.descripcion?.let { stringResource(it) } ?: alternativa.etiqueta)
    }
    val haptico = LocalHapticFeedback.current
    Surface(
        color = fondo,
        shape = RoundedCornerShape(8.dp),
        modifier = modifier
            .semantics { contentDescription = descripcion }
            .combinedClickable(
                enabled = tecla.activa,
                role = Role.Button,
                onClick = { onTecla(efectiva.accion) },
                onLongClick = efectiva.funcion?.let { nombre ->
                    {
                        haptico.performHapticFeedback(HapticFeedbackType.LongPress)
                        onFavorita(nombre)
                    }
                },
            ),
    ) {
        EtiquetasTecla(visible, pequena, texto, etiquetaTest, tamanoAlternativa)
    }
}

/** El tamaño de la etiqueta principal según su longitud. */
private fun tamanoEtiqueta(etiqueta: String): TextUnit = when {
    etiqueta.length <= 3 -> 16.sp
    etiqueta.length <= 5 -> 12.sp
    else -> 9.sp
}

/**
 * Las etiquetas de una tecla (fase 18A): la [grande] centrada y, si hay, la [pequena] arriba a la derecha. La grande baja lo justo para no tocar la
 * pequeña y, si no cabe en lo que queda (teclas bajas: 30 dp en 320×640), se encoge; así nunca se tapan, en ningún tamaño de pantalla.
 * Sus nodos son `<etiquetaTest>_texto` y `<etiquetaTest>_alt` (las pruebas de diseño comprueban que no se solapan).
 */
@Composable
private fun EtiquetasTecla(grande: String, pequena: String?, color: Color, etiquetaTest: String, tamanoAlternativa: TextUnit) {
    val tamano = tamanoEtiqueta(grande)
    // sin TextAlign: lo centra el contenedor (con Center el párrafo ocupa todo el ancho permitido y se mide como desbordado)
    val estilo = EstiloNumerico.copy(color = color, fontSize = tamano)
    if (pequena == null) {
        // se encoge si no cabe (Ans en las teclas estrechas de ABC, fase 18D)
        Box(Modifier.fillMaxSize().padding(horizontal = 1.dp), contentAlignment = Alignment.Center) {
            BasicText(
                grande, Modifier.testTag("${etiquetaTest}_texto"), style = estilo, maxLines = 1, softWrap = false,
                autoSize = TextAutoSize.StepBased(minFontSize = 7.sp, maxFontSize = tamano, stepSize = 0.5.sp),
            )
        }
        return
    }
    Layout(
        content = {
            BasicText(
                grande, Modifier.testTag("${etiquetaTest}_texto"), style = estilo, maxLines = 1, softWrap = false,
                autoSize = TextAutoSize.StepBased(minFontSize = 7.sp, maxFontSize = tamano, stepSize = 0.5.sp),
            )
            BasicText(
                pequena, Modifier.testTag("${etiquetaTest}_alt"), style = estilo.copy(fontSize = tamanoAlternativa, color = color.copy(alpha = 0.7f)), maxLines = 1, softWrap = false,
                // con «Grande» en una tecla baja o estrecha se reduce lo justo (nunca tapa la principal)
                autoSize = TextAutoSize.StepBased(minFontSize = 6.sp, maxFontSize = tamanoAlternativa, stepSize = 0.5.sp),
            )
        },
        modifier = Modifier.fillMaxSize().padding(horizontal = 3.dp, vertical = 1.dp),
    ) { medibles, c ->
        val w = c.maxWidth
        val h = c.maxHeight
        val alt = medibles[1].measure(Constraints(maxWidth = w, maxHeight = h / 2))
        val principal = medibles[0].measure(Constraints(maxWidth = w, maxHeight = (h - alt.height).coerceAtLeast(1)))
        layout(w, h) {
            alt.place(w - alt.width, 0)
            // centrada si cabe por debajo de la pequeña; si no, justo debajo
            principal.place((w - principal.width) / 2, maxOf(alt.height, (h - principal.height) / 2))
        }
    }
}

/** El tamaño por omisión de las alternativas: «Mediano» (fase 18B). */
private val TAMANO_ALTERNATIVA = 11.sp

private val ESPACIO = 3.dp
private val ALTURA_PESTANA = 30.dp
private const val PESTANAS_POR_FILA = 6
