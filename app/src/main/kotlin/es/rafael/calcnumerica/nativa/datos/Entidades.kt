package es.rafael.calcnumerica.nativa.datos

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Tablas de la base de datos. Variables, funciones y recientes llevan `proyectoId` desde la versión 1 (todo era del
 * proyecto [PROYECTO_PREDETERMINADO]); la versión 2 (fase 2C) añade la tabla de proyectos y los ajustes,
 * la 3 (fase 13A) la del cuaderno, la 4 (fase 14B) la de las prácticas y la 5 (fase 15A) el nivel de uso de cada proyecto.
 */
const val PROYECTO_PREDETERMINADO = 1L

/** Un proyecto (SPEC §3): su propio conjunto de variables, funciones y recientes, su unidad de ángulo y su nivel de uso. */
@Entity(tableName = "proyectos")
data class ProyectoEntidad(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val nombre: String,
    /** `RADIANES` o `GRADOS`. */
    val modoAngulo: String,
    val creado: Long,
    val modificado: Long,
    /**
     * `SIMPLE`, `INTERMEDIO` o `AVANZADO` (v5). Los proyectos de antes de los niveles quedan en `AVANZADO` (con todo a la vista, como estaban);
     * los nuevos llevan el que se les dé.
     */
    @ColumnInfo(defaultValue = "AVANZADO") val nivel: String = "SIMPLE",
)

/** Ajustes de la app en forma clave/valor: el proyecto activo y los de [AjustesApp]. */
@Entity(tableName = "ajustes")
data class AjusteEntidad(@PrimaryKey val clave: String, val valor: String)

object ClaveAjuste {
    const val PROYECTO_ACTIVO = "proyecto_activo"
}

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

/** Una celda del cuaderno (fase 13A, base de datos v3): [tipo] `EXPRESION` o `NOTA`, en su [orden] de pantalla. */
@Entity(tableName = "cuaderno", primaryKeys = ["proyectoId", "orden"])
data class CeldaCuadernoEntidad(
    val proyectoId: Long,
    val orden: Int,
    val tipo: String,
    val texto: String,
)

/**
 * Una fila del progreso de una práctica (fase 14B), por proyecto y práctica ([clave]): la última respuesta a la pregunta [pregunta] del ejercicio
 * [ejercicio], si es [correcta], cuántos [intentos] lleva y si se vio la solución. La fila con `pregunta = −1` es la del ejercicio: guarda las
 * [pistas] vistas.
 */
@Entity(tableName = "practicas", primaryKeys = ["proyectoId", "clave", "ejercicio", "pregunta"])
data class ProgresoPracticaEntidad(
    val proyectoId: Long,
    val clave: String,
    val ejercicio: Int,
    val pregunta: Int,
    val respuesta: String,
    val correcta: Boolean,
    val intentos: Int,
    val pistas: Int,
    val solucionVista: Boolean,
    val momento: Long,
)

object TipoVariable {
    const val FIJA = "FIJA"
    const val VIVA = "VIVA"
}
