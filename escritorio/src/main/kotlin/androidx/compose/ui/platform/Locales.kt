package androidx.compose.ui.platform

import android.content.Context
import android.content.res.Resources
import android.view.View
import androidx.compose.runtime.staticCompositionLocalOf

// Capa de compatibilidad (ordenador): los `CompositionLocal` de Android que usan las pantallas.

/** El contexto: la aplicación (la provee la ventana principal). */
val LocalContext = staticCompositionLocalOf<Context> { error("LocalContext sin proveer") }

/** Los recursos (los textos de la app). */
val LocalResources = staticCompositionLocalOf { Resources.instancia }

/** La vista (en ordenador solo sirve para pedir una vibración que no hace nada). */
val LocalView = staticCompositionLocalOf { View() }
