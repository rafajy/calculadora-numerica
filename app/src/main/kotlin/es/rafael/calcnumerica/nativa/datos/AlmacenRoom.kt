package es.rafael.calcnumerica.nativa.datos

import androidx.room.withTransaction
import es.rafael.calcnumerica.core.common.Nivel
import es.rafael.calcnumerica.core.expr.DefinicionGuardada
import es.rafael.calcnumerica.core.expr.ModoAngulo
import es.rafael.calcnumerica.core.notebook.TipoCelda

/** [AlmacenSesion] sobre Room. Un dato ilegible (texto corrupto) se omite en vez de tumbar la carga. */
class AlmacenRoom(private val db: AppDatabase, private val reloj: () -> Long = System::currentTimeMillis) : AlmacenSesion {

    private fun modo(texto: String) = if (texto == ModoAngulo.GRADOS.name) ModoAngulo.GRADOS else ModoAngulo.RADIANES

    private fun nivel(texto: String) = Nivel.entries.firstOrNull { it.name == texto } ?: Nivel.AVANZADO

    private fun ProyectoEntidad.aProyecto() = Proyecto(id, nombre, modo(modoAngulo), nivel(nivel))

    override suspend fun proyectos(): List<Proyecto> = db.proyectos().todos().map { it.aProyecto() }

    override suspend fun proyectoActivo(): Long? = db.ajustes().obtener(ClaveAjuste.PROYECTO_ACTIVO)?.toLongOrNull()

    override suspend fun establecerProyectoActivo(id: Long) = db.ajustes().poner(AjusteEntidad(ClaveAjuste.PROYECTO_ACTIVO, id.toString()))

    override suspend fun crearProyecto(nombre: String, modoAngulo: ModoAngulo, nivel: Nivel): Proyecto {
        val ahora = reloj()
        val id = db.proyectos().insertar(ProyectoEntidad(nombre = nombre, modoAngulo = modoAngulo.name, creado = ahora, modificado = ahora, nivel = nivel.name))
        return Proyecto(id, nombre, modoAngulo, nivel)
    }

    override suspend fun renombrarProyecto(id: Long, nombre: String) = db.proyectos().renombrar(id, nombre, reloj())

    override suspend fun guardarModoAngulo(id: Long, modo: ModoAngulo) = db.proyectos().cambiarModoAngulo(id, modo.name, reloj())

    override suspend fun guardarNivel(id: Long, nivel: Nivel) = db.proyectos().cambiarNivel(id, nivel.name, reloj())

    /**
     * Los ajustes de la app y los guardados por proyecto en la misma tabla (programas, recientes y favoritos del catálogo); no el proyecto activo,
     * que tiene su propia lectura. (Hasta la fase 29B se leían solo los de la app y los programas de la 27J no sobrevivían a cerrar la app.)
     */
    override suspend fun leerAjustes(): Map<String, String> = db.ajustes().todos().filter { it.clave != ClaveAjuste.PROYECTO_ACTIVO }.associate { it.clave to it.valor }

    override suspend fun guardarAjustes(ajustes: Map<String, String>) {
        db.withTransaction { for ((k, v) in ajustes) db.ajustes().poner(AjusteEntidad(k, v)) }
    }

    override suspend fun borrarProyecto(id: Long) {
        db.withTransaction {
            db.variables().borrarTodas(id)
            db.funciones().borrarTodas(id)
            db.recientes().borrarTodos(id)
            db.cuaderno().borrarTodas(id)
            db.practicas().borrarDelProyecto(id)
            db.proyectos().borrar(id)
        }
    }

    override suspend fun cargarDefiniciones(proyecto: Long): List<DefinicionGuardada> {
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

    override suspend fun guardarDefiniciones(proyecto: Long, definiciones: List<DefinicionGuardada>) {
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

    override suspend fun cargarRecientes(proyecto: Long): List<Reciente> = db.recientes().todos(proyecto).mapNotNull { r ->
        try {
            Reciente(r.id, CodecValor.decodificar(r.valorJson), r.expresion, r.fijado)
        } catch (e: IllegalArgumentException) {
            null
        }
    }

    override suspend fun guardarRecientes(proyecto: Long, recientes: List<Reciente>) {
        val filas = recientes.mapIndexed { orden, r -> RecienteEntidad(proyecto, r.id, CodecValor.codificar(r.valor), r.expresion, r.fijado, orden) }
        db.withTransaction {
            db.recientes().borrarTodos(proyecto)
            db.recientes().insertar(filas)
        }
    }

    override suspend fun cargarCuaderno(proyecto: Long): List<CeldaGuardada> = db.cuaderno().todas(proyecto).map {
        CeldaGuardada(TipoCelda.entries.firstOrNull { t -> t.name == it.tipo } ?: TipoCelda.EXPRESION, it.texto) // fase 27I: también GRAFICA y METODO
    }

    override suspend fun guardarCuaderno(proyecto: Long, celdas: List<CeldaGuardada>) {
        val filas = celdas.mapIndexed { orden, c -> CeldaCuadernoEntidad(proyecto, orden, c.tipo.name, c.texto) }
        db.withTransaction {
            db.cuaderno().borrarTodas(proyecto)
            db.cuaderno().insertar(filas)
        }
    }

    private fun ProgresoPracticaEntidad.fila() = FilaProgreso(ejercicio, pregunta, respuesta, correcta, intentos, pistas, solucionVista, momento)

    override suspend fun cargarProgreso(proyecto: Long, clave: String): List<FilaProgreso> = db.practicas().de(proyecto, clave).map { it.fila() }

    override suspend fun guardarProgreso(proyecto: Long, clave: String, fila: FilaProgreso) = db.practicas().poner(
        ProgresoPracticaEntidad(proyecto, clave, fila.ejercicio, fila.pregunta, fila.respuesta, fila.correcta, fila.intentos, fila.pistas, fila.solucionVista, fila.momento),
    )

    override suspend fun borrarProgreso(proyecto: Long, clave: String) = db.practicas().borrar(proyecto, clave)

    override suspend fun progresoDelProyecto(proyecto: Long): Map<String, List<FilaProgreso>> =
        db.practicas().todas(proyecto).groupBy({ it.clave }, { it.fila() })

    override suspend fun borrarTodo() {
        db.withTransaction {
            db.cuaderno().borrarTodasLasDeTodos()
            db.practicas().borrarTodas()
            db.variables().borrarTodasLasDeTodos()
            db.funciones().borrarTodasLasDeTodos()
            db.recientes().borrarTodosLosDeTodos()
            db.proyectos().borrarTodos()
            db.ajustes().borrarTodos()
            val ahora = reloj()
            val id = db.proyectos().insertar(ProyectoEntidad(nombre = AppDatabase.NOMBRE_PROYECTO_INICIAL, modoAngulo = ModoAngulo.RADIANES.name, creado = ahora, modificado = ahora, nivel = Nivel.SIMPLE.name))
            db.ajustes().poner(AjusteEntidad(ClaveAjuste.PROYECTO_ACTIVO, id.toString()))
        }
    }
}
