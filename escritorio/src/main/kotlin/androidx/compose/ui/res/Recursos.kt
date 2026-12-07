package androidx.compose.ui.res

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import es.rafael.calcnumerica.nativa.escritorio.Textos

// Capa de compatibilidad (ordenador): las funciones de recursos de Compose para Android, sobre los mismos textos.

@Composable
@ReadOnlyComposable
fun stringResource(id: Int): String = Textos.cadena(id)

@Composable
@ReadOnlyComposable
fun stringResource(id: Int, vararg formatArgs: Any): String = Textos.cadena(id, *formatArgs)

@Composable
@ReadOnlyComposable
fun pluralStringResource(id: Int, count: Int): String = Textos.plural(id, count)

@Composable
@ReadOnlyComposable
fun pluralStringResource(id: Int, count: Int, vararg formatArgs: Any): String = Textos.plural(id, count, *formatArgs)
