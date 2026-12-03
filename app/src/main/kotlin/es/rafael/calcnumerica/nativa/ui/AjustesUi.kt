package es.rafael.calcnumerica.nativa.ui

import androidx.compose.runtime.staticCompositionLocalOf
import es.rafael.calcnumerica.nativa.datos.AjustesApp

/**
 * Fase 30A: los ajustes de la app, al alcance de cualquier pantalla (cifras del resultado, minigráfica, fórmula en notación matemática,
 * vibración…). Los da `MainActivity`; en las pruebas de una pantalla suelta valen los de por omisión.
 */
val LocalAjustesApp = staticCompositionLocalOf { AjustesApp() }
