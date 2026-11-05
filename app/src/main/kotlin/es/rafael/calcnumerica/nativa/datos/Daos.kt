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

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertar(variables: List<VariableEntidad>)
}

@Dao
interface FuncionesDao {
    @Query("SELECT * FROM funciones WHERE proyectoId = :proyecto ORDER BY orden")
    suspend fun todas(proyecto: Long): List<FuncionEntidad>

    @Query("DELETE FROM funciones WHERE proyectoId = :proyecto")
    suspend fun borrarTodas(proyecto: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertar(funciones: List<FuncionEntidad>)
}

@Dao
interface RecientesDao {
    @Query("SELECT * FROM recientes WHERE proyectoId = :proyecto ORDER BY orden")
    suspend fun todos(proyecto: Long): List<RecienteEntidad>

    @Query("DELETE FROM recientes WHERE proyectoId = :proyecto")
    suspend fun borrarTodos(proyecto: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertar(recientes: List<RecienteEntidad>)
}
