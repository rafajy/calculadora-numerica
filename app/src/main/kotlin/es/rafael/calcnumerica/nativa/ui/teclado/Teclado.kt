package es.rafael.calcnumerica.nativa.ui.teclado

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
import es.rafael.calcnumerica.nativa.ui.theme.EstiloNumerico

/**
 * Teclado propio: las 8 pestañas de familia (dos filas de 4) y 7 filas × 6 columnas. Con [alturaFila] = `null` las filas se reparten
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
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(ESPACIO)) {
        // Las 8 familias a la vez, en dos filas de 4: nada que desplazar
        for (grupo in orden.chunked(PESTANAS_POR_FILA)) {
            Row(Modifier.fillMaxWidth().testTag("familias_${grupo.first().clave}"), horizontalArrangement = Arrangement.spacedBy(ESPACIO)) {
                for (f in grupo) {
                    PestanaFamilia(f == familia, stringResource(f.nombre), { onFamilia(f) }, Modifier.weight(1f).testTag("familia_${f.clave}"))
                }
            }
        }
        val filas = DisposicionTeclado.filas(familia, misFunciones)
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
                            cientifica = i < DisposicionTeclado.FILAS_CIENTIFICAS,
                            onTecla = onTecla,
                            onFavorita = onFavorita,
                            modifier = Modifier.weight(1f).fillMaxSize().testTag("tecla_${i}_$j"),
                        )
                    }
                }
            }
        }
    }
}

/** Pestaña compacta (30 dp): las 8 caben a la vez a 320 dp de ancho, que no es el caso de un `FilterChip`. */
@Composable
private fun PestanaFamilia(seleccionada: Boolean, nombre: String, onClick: () -> Unit, modifier: Modifier) {
    val colores = MaterialTheme.colorScheme
    Surface(
        selected = seleccionada,
        onClick = onClick,
        color = if (seleccionada) colores.secondaryContainer else colores.surface,
        contentColor = if (seleccionada) colores.onSecondaryContainer else colores.onSurface,
        border = if (seleccionada) null else androidx.compose.foundation.BorderStroke(1.dp, colores.outline),
        shape = RoundedCornerShape(8.dp),
        modifier = modifier.height(ALTURA_PESTANA).semantics { role = Role.Tab },
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(nombre, fontSize = 12.sp, maxLines = 1, softWrap = false, textAlign = TextAlign.Center)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TeclaVista(
    tecla: Tecla,
    cientifica: Boolean,
    onTecla: (AccionTecla) -> Unit,
    onFavorita: (String) -> Unit,
    modifier: Modifier,
) {
    val colores = MaterialTheme.colorScheme
    val esCifra = tecla.accion is AccionTecla.Insertar && tecla.etiqueta.length == 1 && tecla.etiqueta[0].isDigit()
    val fondo = when {
        !tecla.activa -> colores.surfaceVariant.copy(alpha = 0.4f)
        cientifica -> colores.primaryContainer
        esCifra -> colores.surfaceVariant
        else -> colores.secondaryContainer
    }
    val texto = when {
        !tecla.activa -> colores.onSurfaceVariant.copy(alpha = 0.5f)
        cientifica -> colores.onPrimaryContainer
        esCifra -> colores.onSurfaceVariant
        else -> colores.onSecondaryContainer
    }
    val descripcion = tecla.descripcion?.let { stringResource(it) } ?: tecla.etiqueta
    val haptico = LocalHapticFeedback.current
    Surface(
        color = fondo,
        shape = RoundedCornerShape(8.dp),
        modifier = modifier
            .semantics { contentDescription = descripcion }
            .combinedClickable(
                enabled = tecla.activa,
                role = Role.Button,
                onClick = { onTecla(tecla.accion) },
                onLongClick = tecla.funcion?.let { nombre ->
                    {
                        haptico.performHapticFeedback(HapticFeedbackType.LongPress)
                        onFavorita(nombre)
                    }
                },
            ),
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                tecla.etiqueta,
                color = texto,
                style = EstiloNumerico,
                fontSize = when {
                    tecla.etiqueta.length <= 3 -> 16.sp
                    tecla.etiqueta.length <= 5 -> 12.sp
                    else -> 9.sp
                },
                maxLines = 1,
                softWrap = false,
                textAlign = TextAlign.Center,
            )
        }
    }
}

private val ESPACIO = 3.dp
private val ALTURA_PESTANA = 30.dp
private const val PESTANAS_POR_FILA = 4
