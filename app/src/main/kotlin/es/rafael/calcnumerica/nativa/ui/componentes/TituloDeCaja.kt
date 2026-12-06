package es.rafael.calcnumerica.nativa.ui.componentes

import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics

/**
 * Marca el texto como el título de su recuadro. Norma del dueño (2026-12-06): todo recuadro de la app dice qué tiene dentro con un título.
 * En la semántica es un encabezado (`heading`): TalkBack lo anuncia como tal y permite saltar de recuadro en recuadro, y `ResultadoEnCajasTest`
 * exige uno en cada recuadro de las pantallas de módulo.
 */
fun Modifier.tituloDeCaja(): Modifier = semantics { heading() }
