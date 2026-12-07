package es.rafael.calcnumerica.nativa.plataforma

import android.content.res.Resources

/** El texto (UTF-8) de un recurso `R.raw.x` (la ayuda, las fichas docentes). La versión web lo lleva incrustado en el código. */
fun textoRaw(res: Resources, id: Int): String = res.openRawResource(id).use { it.readBytes().toString(Charsets.UTF_8) }
