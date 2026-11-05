package es.rafael.calcnumerica.nativa.datos

import androidx.room.withTransaction
import es.rafael.calcnumerica.core.expr.DefinicionGuardada

/** [AlmacenSesion] sobre Room. Un dato ilegible (texto corrupto) se omite en vez de tumbar la carga. */
class AlmacenRoom(private val db: AppDatabase, private val proyecto: Long = PROYECTO_PREDETERMINADO) : AlmacenSesion {

    override suspend fun cargarDefiniciones(): List<DefinicionGuardada> {
        val variables = db.variables().todas(proyecto).mapNotNull { v ->
            try {
                when (v.tipo) {
                    TipoVariable.FIJA -> DefinicionGuardada.VariableFija(v.nombre, CodecValor.decodificar(requireNotNull(v.valorJson)))
                    TipoVariable.VIVA -> DefinicionGuardada.VariableViva(v.nombre, requireNotNull(v.fuente))
                    else -> null
                }
            } catch (e: IllegalArgumentException) {
                null
            }
        }
        val funciones = db.funciones().todas(proyecto).map {
            DefinicionGuardada.Funcion(it.nombre, if (it.parametros.isEmpty()) emptyList() else it.parametros.split(','), it.cuerpo)
        }
        return variables + funciones
    }

    override suspend fun guardarDefiniciones(definiciones: List<DefinicionGuardada>) {
        val variables = definiciones.filter { it !is DefinicionGuardada.Funcion }.mapIndexed { orden, d ->
            when (d) {
                is DefinicionGuardada.VariableFija -> VariableEntidad(proyecto, d.nombre, TipoVariable.FIJA, null, CodecValor.codificar(d.valor), orden)
                is DefinicionGuardada.VariableViva -> VariableEntidad(proyecto, d.nombre, TipoVariable.VIVA, d.fuente, null, orden)
                is DefinicionGuardada.Funcion -> error("filtrada arriba")
            }
        }
        val funciones = definiciones.filterIsInstance<DefinicionGuardada.Funcion>().mapIndexed { orden, f ->
            FuncionEntidad(proyecto, f.nombre, f.parametros.joinToString(","), f.cuerpo, orden)
        }
        db.withTransaction {
            db.variables().borrarTodas(proyecto)
            db.funciones().borrarTodas(proyecto)
            db.variables().insertar(variables)
            db.funciones().insertar(funciones)
        }
    }

    override suspend fun cargarRecientes(): List<Reciente> = db.recientes().todos(proyecto).mapNotNull { r ->
        try {
            Reciente(r.id, CodecValor.decodificar(r.valorJson), r.expresion, r.fijado)
        } catch (e: IllegalArgumentException) {
            null
        }
    }

    override suspend fun guardarRecientes(recientes: List<Reciente>) {
        val filas = recientes.mapIndexed { orden, r -> RecienteEntidad(proyecto, r.id, CodecValor.codificar(r.valor), r.expresion, r.fijado, orden) }
        db.withTransaction {
            db.recientes().borrarTodos(proyecto)
            db.recientes().insertar(filas)
        }
    }

    override suspend fun borrarTodo() {
        db.withTransaction {
            db.variables().borrarTodas(proyecto)
            db.funciones().borrarTodas(proyecto)
            db.recientes().borrarTodos(proyecto)
        }
    }
}
