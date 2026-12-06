package android.content.res

import es.rafael.calcnumerica.nativa.escritorio.Textos
import java.io.InputStream

/** Capa de compatibilidad (ordenador): lo que la app usa de `Resources` de Android, sobre [Textos]. */
open class Resources {
    fun getString(id: Int): String = Textos.cadena(id)

    fun getString(id: Int, vararg args: Any?): String = Textos.cadena(id, *args)

    fun getQuantityString(id: Int, n: Int, vararg args: Any?): String = Textos.plural(id, n, *args)

    fun openRawResource(id: Int): InputStream = Resources::class.java.getResourceAsStream(Textos.rutaRaw(id))!!

    companion object {
        val instancia = Resources()
    }
}
