package android.content.res

import es.rafael.calcnumerica.nativa.web.Textos
import java.io.ByteArrayInputStream
import java.io.InputStream

/** Capa de compatibilidad (web): los textos y los archivos `R.raw` de la app, generados como código ([Textos]). */
open class Resources {
    fun getString(id: Int): String = Textos.cadena(id)
    fun getString(id: Int, vararg args: Any?): String = Textos.cadena(id, *args)
    fun getQuantityString(id: Int, n: Int, vararg args: Any?): String = Textos.plural(id, n, *args)
    fun openRawResource(id: Int): InputStream = ByteArrayInputStream(Textos.raw(id).encodeToByteArray())

    companion object {
        val instancia = Resources()
    }
}
