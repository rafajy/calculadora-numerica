package es.rafael.calcnumerica.nativa.datos

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Tablas de la base de datos (versión 1). Todas llevan `proyectoId` desde ya (siempre [PROYECTO_PREDETERMINADO]
 * hasta la fase 2C, que añade los proyectos): así 2C no tiene que reescribir los datos.
 */
const val PROYECTO_PREDETERMINADO = 1L

/** Una variable: [tipo] `FIJA` guarda el valor en [valorJson] (ver [CodecValor]); `VIVA` guarda su expresión en [fuente]. */
@Entity(tableName = "variables", primaryKeys = ["proyectoId", "nombre"])
data class VariableEntidad(
    val proyectoId: Long,
    val nombre: String,
    val tipo: String,
    val fuente: String?,
    val valorJson: String?,
    /** Orden de creación, para listarlas y restaurarlas como estaban. */
    val orden: Int,
)

@Entity(tableName = "funciones", primaryKeys = ["proyectoId", "nombre"])
data class FuncionEntidad(
    val proyectoId: Long,
    val nombre: String,
    /** Parámetros separados por coma (son identificadores: no contienen comas). */
    val parametros: String,
    val cuerpo: String,
    val orden: Int,
)

@Entity(tableName = "recientes", primaryKeys = ["proyectoId", "id"])
data class RecienteEntidad(
    val proyectoId: Long,
    val id: Long,
    val valorJson: String,
    val expresion: String?,
    val fijado: Boolean,
    @ColumnInfo(defaultValue = "0") val orden: Int,
)

object TipoVariable {
    const val FIJA = "FIJA"
    const val VIVA = "VIVA"
}
