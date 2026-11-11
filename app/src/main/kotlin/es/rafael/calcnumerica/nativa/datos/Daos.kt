package es.rafael.calcnumerica.nativa.datos

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface VariablesDao {
    @Query("SELECT * FROM variables WHERE proyectoId = :proyecto ORDER BY orden")
    suspend fun todas(proyecto: Long): List<VariableEntidad>

    @Query("DELETE FROM variables WHERE proyectoId = :proyecto")
    suspend fun borrarTodas(proyecto: Long)

    @Query("DELETE FROM variables")
    suspend fun borrarTodasLasDeTodos()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertar(variables: List<VariableEntidad>)
}

@Dao
interface FuncionesDao {
    @Query("SELECT * FROM funciones WHERE proyectoId = :proyecto ORDER BY orden")
    suspend fun todas(proyecto: Long): List<FuncionEntidad>

    @Query("DELETE FROM funciones WHERE proyectoId = :proyecto")
    suspend fun borrarTodas(proyecto: Long)

    @Query("DELETE FROM funciones")
    suspend fun borrarTodasLasDeTodos()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertar(funciones: List<FuncionEntidad>)
}

@Dao
interface RecientesDao {
    @Query("SELECT * FROM recientes WHERE proyectoId = :proyecto ORDER BY orden")
    suspend fun todos(proyecto: Long): List<RecienteEntidad>

    @Query("DELETE FROM recientes WHERE proyectoId = :proyecto")
    suspend fun borrarTodos(proyecto: Long)

    @Query("DELETE FROM recientes")
    suspend fun borrarTodosLosDeTodos()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertar(recientes: List<RecienteEntidad>)
}

@Dao
interface CuadernoDao {
    @Query("SELECT * FROM cuaderno WHERE proyectoId = :proyecto ORDER BY orden")
    suspend fun todas(proyecto: Long): List<CeldaCuadernoEntidad>

    @Query("DELETE FROM cuaderno WHERE proyectoId = :proyecto")
    suspend fun borrarTodas(proyecto: Long)

    @Query("DELETE FROM cuaderno")
    suspend fun borrarTodasLasDeTodos()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertar(celdas: List<CeldaCuadernoEntidad>)
}

@Dao
interface PracticasDao {
    @Query("SELECT * FROM practicas WHERE proyectoId = :proyecto AND clave = :clave ORDER BY ejercicio, pregunta")
    suspend fun de(proyecto: Long, clave: String): List<ProgresoPracticaEntidad>

    @Query("SELECT * FROM practicas WHERE proyectoId = :proyecto")
    suspend fun todas(proyecto: Long): List<ProgresoPracticaEntidad>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun poner(fila: ProgresoPracticaEntidad)

    @Query("DELETE FROM practicas WHERE proyectoId = :proyecto AND clave = :clave")
    suspend fun borrar(proyecto: Long, clave: String)

    @Query("DELETE FROM practicas WHERE proyectoId = :proyecto")
    suspend fun borrarDelProyecto(proyecto: Long)

    @Query("DELETE FROM practicas")
    suspend fun borrarTodas()
}

@Dao
interface ProyectosDao {
    @Query("SELECT * FROM proyectos ORDER BY id")
    suspend fun todos(): List<ProyectoEntidad>

    @Insert
    suspend fun insertar(proyecto: ProyectoEntidad): Long

    @Query("UPDATE proyectos SET nombre = :nombre, modificado = :ahora WHERE id = :id")
    suspend fun renombrar(id: Long, nombre: String, ahora: Long)

    @Query("UPDATE proyectos SET modoAngulo = :modo, modificado = :ahora WHERE id = :id")
    suspend fun cambiarModoAngulo(id: Long, modo: String, ahora: Long)

    @Query("UPDATE proyectos SET nivel = :nivel, modificado = :ahora WHERE id = :id")
    suspend fun cambiarNivel(id: Long, nivel: String, ahora: Long)

    @Query("DELETE FROM proyectos WHERE id = :id")
    suspend fun borrar(id: Long)

    @Query("DELETE FROM proyectos")
    suspend fun borrarTodos()
}

@Dao
interface AjustesDao {
    @Query("SELECT valor FROM ajustes WHERE clave = :clave")
    suspend fun obtener(clave: String): String?

    @Query("SELECT * FROM ajustes")
    suspend fun todos(): List<AjusteEntidad>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun poner(ajuste: AjusteEntidad)

    @Query("DELETE FROM ajustes")
    suspend fun borrarTodos()
}
