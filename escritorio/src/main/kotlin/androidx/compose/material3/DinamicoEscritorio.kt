package androidx.compose.material3

import android.content.Context

// Capa de compatibilidad (ordenador): los colores del fondo de pantalla (Material You) son de Android 12+. En ordenador `Build.VERSION.SDK_INT`
// vale 0 y el tema no los pide nunca; si los pidiera, son los de Material.

@Suppress("UNUSED_PARAMETER")
fun dynamicLightColorScheme(context: Context): ColorScheme = lightColorScheme()

@Suppress("UNUSED_PARAMETER")
fun dynamicDarkColorScheme(context: Context): ColorScheme = darkColorScheme()
