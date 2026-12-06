package es.rafael.calcnumerica.nativa.ui

import androidx.savedstate.SavedState
import androidx.savedstate.read

// Capa de compatibilidad (ordenador): en Android los argumentos de una ruta son un `Bundle` (`getString`, `getBoolean`); en la navegación
// multiplataforma son un `SavedState`, que se lee con `read { }`. Con el mismo nombre y en el mismo paquete que `AppNav`, lo ve sin importarlo.

/** Como `Bundle.getString`: el texto de [clave] o `null`. */
fun SavedState.getString(clave: String): String? = read { getStringOrNull(clave) }

/** Como `Bundle.getBoolean`: el valor de [clave] o `false`. */
fun SavedState.getBoolean(clave: String): Boolean = read { getBooleanOrNull(clave) ?: false }
