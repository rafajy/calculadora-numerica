package es.rafael.calcnumerica.nativa.datos

import es.rafael.calcnumerica.core.formato.formatear
import es.rafael.calcnumerica.nativa.web.Navegador
import java.io.File

data class InfoCopia(val archivo: File, val instante: Long, val proyecto: String)

/**
 * Las copias de recuperación en la web: en el almacenamiento del navegador (localStorage), con los mismos nombres que los archivos de
 * Android («copia_<instante>_<n>.json») y como mucho [limite] (las más antiguas se borran).
 */
class CopiaRecuperacion(
    private val prefijo: String = "recuperacion/",
    private val limite: Int = 3,
    private val reloj: () -> Long = { java.lang.System.currentTimeMillis() },
) {
    private fun nombres(): List<String> =
        Navegador.Almacen.claves().filter { it.startsWith(prefijo) && NOMBRE.matches(it.removePrefix(prefijo)) }.map { it.removePrefix(prefijo) }.sorted()

    fun guardar(json: String): File {
        val ultima = nombres().lastOrNull()?.let { NOMBRE.matchEntire(it)?.groupValues?.get(2)?.toLongOrNull() } ?: 0L
        val nombre = "copia_%013d_%06d.json".formatear(reloj(), ultima + 1)
        Navegador.Almacen.escribir(prefijo + nombre, json)
        val todas = nombres()
        if (todas.size > limite) for (vieja in todas.take(todas.size - limite)) Navegador.Almacen.borrar(prefijo + vieja)
        return File(nombre)
    }

    fun listar(): List<InfoCopia> = nombres().asReversed().map { n ->
        val instante = NOMBRE.matchEntire(n)!!.groupValues[1].toLong()
        val proyecto = Regex("\"nombre\"\\s*:\\s*\"([^\"]*)\"").find(Navegador.Almacen.leer(prefijo + n).orEmpty())?.groupValues?.get(1).orEmpty()
        InfoCopia(File(n), instante, proyecto)
    }

    fun leer(copia: InfoCopia): String = Navegador.Almacen.leer(prefijo + copia.archivo.name) ?: throw java.io.IOException("la copia ya no está")

    companion object {
        val NOMBRE = Regex("""copia_(\d{13})_(\d{6})\.json""")
    }
}
