package es.rafael.calcnumerica.nativa.plataforma

import android.content.ClipboardManager
import android.content.Context

/** El portapapeles del sistema (`getSystemService`). La versión web trae el suyo (el del navegador). */
fun portapapeles(contexto: Context): ClipboardManager? = contexto.getSystemService(ClipboardManager::class.java)

/** ¿Corre la app bajo las pruebas instrumentadas de Android? (está su registro en el classpath). En la web, nunca. */
fun pruebasInstrumentadas(): Boolean = runCatching { Class.forName("androidx.test.platform.app.InstrumentationRegistry") }.isSuccess
