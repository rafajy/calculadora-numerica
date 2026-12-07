package es.rafael.calcnumerica.nativa.datos

import es.rafael.calcnumerica.core.formato.formatear
import java.io.File

/** Una copia de recuperación en disco: cuándo se hizo y de qué proyecto. */
data class InfoCopia(val archivo: File, val instante: Long, val proyecto: String)

/**
 * Copia de recuperación (SPEC §3): antes de CADA cálculo largo se guarda el proyecto activo en un archivo JSON, por si el
 * sistema mata la app a mitad (R12). Se conservan solo las [limite] últimas (rotación de 3): al hacer una nueva se
 * borran las más antiguas. Los archivos están en la carpeta privada de la app.
 *
 * El nombre `copia_<instante>_<n>.json` (con el instante y el número de orden rellenados con ceros) ordena las copias por
 * antigüedad aunque dos se hagan en el mismo milisegundo.
 */
class CopiaRecuperacion(
    private val carpeta: File,
    private val limite: Int = 3,
    private val reloj: () -> Long = System::currentTimeMillis,
) {
    init {
        require(limite >= 1) { "hay que conservar al menos una copia" }
    }

    private fun archivos(): List<File> =
        carpeta.listFiles { f -> f.isFile && NOMBRE.matches(f.name) }?.sortedBy { it.name }.orEmpty()

    /** Guarda [json] (un proyecto exportado) y borra las copias que sobren. Devuelve el archivo creado. */
    fun guardar(json: String): File {
        if (!carpeta.isDirectory && !carpeta.mkdirs()) throw java.io.IOException("no se pudo crear la carpeta de copias")
        val ultima = archivos().lastOrNull()?.let { NOMBRE.matchEntire(it.name)?.groupValues?.get(2)?.toLongOrNull() } ?: 0L
        val nuevo = File(carpeta, "copia_%013d_%06d.json".formatear(reloj(), ultima + 1))
        // se escribe en un archivo temporal y se renombra: nunca queda una copia a medias
        val temporal = File(carpeta, nuevo.name + ".tmp")
        temporal.writeText(json, Charsets.UTF_8)
        if (!temporal.renameTo(nuevo)) {
            temporal.delete()
            throw java.io.IOException("no se pudo guardar la copia")
        }
        archivos().dropLast(limite).forEach { it.delete() }
        carpeta.listFiles { f -> f.name.endsWith(".tmp") }?.forEach { it.delete() }
        return nuevo
    }

    /** Las copias, de la más nueva a la más antigua. Una ilegible no estorba: se lista con el nombre de proyecto «?». */
    fun listar(): List<InfoCopia> = archivos().asReversed().map { f ->
        val instante = NOMBRE.matchEntire(f.name)!!.groupValues[1].toLong()
        val proyecto = try {
            ExportImportJson.decodificar(f.readText(Charsets.UTF_8)).nombre
        } catch (e: Exception) {
            "?"
        }
        InfoCopia(f, instante, proyecto)
    }

    fun leer(copia: InfoCopia): String = copia.archivo.readText(Charsets.UTF_8)

    private companion object {
        val NOMBRE = Regex("""copia_(\d{13})_(\d{6})\.json""")
    }
}
