package es.rafael.calcnumerica.nativa.datos

import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.DefinicionGuardada
import es.rafael.calcnumerica.core.expr.ModoAngulo
import es.rafael.calcnumerica.core.notebook.TipoCelda

/**
 * Un resultado de los «recientes/fijados» (SPEC §3): [expresion] es lo que se escribió para obtenerlo (`null` si no se
 * conoce) y [fijado] lo protege de salir cuando entran resultados nuevos. [id] es único y creciente.
 */
data class Reciente(val id: Long, val valor: Valor, val expresion: String?, val fijado: Boolean)

/** Una celda del cuaderno tal como se guarda (su posición es la de la lista). */
data class CeldaGuardada(val tipo: TipoCelda, val texto: String)

/**
 * Dónde se guardan los proyectos y, de cada uno, sus variables, funciones y resultados recientes. La app usa Room
 * ([AlmacenRoom]); las pruebas en JVM usan [AlmacenEnMemoria]. Guardar es SIEMPRE reemplazar todo el conjunto de ese
 * proyecto, de una vez (son pocos datos y así no quedan estados a medias). Los proyectos están aislados: nada de uno se
 * ve en otro.
 */
interface AlmacenSesion {
    /** Todos los proyectos (siempre hay al menos uno). */
    suspend fun proyectos(): List<Proyecto>
    suspend fun proyectoActivo(): Long?
    suspend fun establecerProyectoActivo(id: Long)
    suspend fun crearProyecto(nombre: String, modoAngulo: ModoAngulo): Proyecto
    suspend fun renombrarProyecto(id: Long, nombre: String)
    suspend fun guardarModoAngulo(id: Long, modo: ModoAngulo)

    /** Borra el proyecto y todo lo suyo. */
    suspend fun borrarProyecto(id: Long)

    suspend fun cargarDefiniciones(proyecto: Long): List<DefinicionGuardada>
    suspend fun guardarDefiniciones(proyecto: Long, definiciones: List<DefinicionGuardada>)
    suspend fun cargarRecientes(proyecto: Long): List<Reciente>
    suspend fun guardarRecientes(proyecto: Long, recientes: List<Reciente>)
    suspend fun cargarCuaderno(proyecto: Long): List<CeldaGuardada>
    suspend fun guardarCuaderno(proyecto: Long, celdas: List<CeldaGuardada>)

    /** Lo deja como una instalación nueva: un solo proyecto vacío, «Proyecto 1», activo. */
    suspend fun borrarTodo()
}

class AlmacenEnMemoria : AlmacenSesion {
    private val definiciones = HashMap<Long, List<DefinicionGuardada>>()
    private val recientes = HashMap<Long, List<Reciente>>()
    private val cuadernos = HashMap<Long, List<CeldaGuardada>>()
    private val listaProyectos = ArrayList<Proyecto>()
    private var activo: Long? = null
    private var siguienteId = 1L

    /** Cuántas veces se han escrito definiciones (las pruebas comprueban que no se reescribe sin cambios). */
    var escrituras: Int = 0
        private set

    init {
        reiniciar()
    }

    private fun reiniciar() {
        definiciones.clear()
        recientes.clear()
        cuadernos.clear()
        listaProyectos.clear()
        siguienteId = 1L
        listaProyectos.add(Proyecto(siguienteId++, AppDatabase.NOMBRE_PROYECTO_INICIAL))
        activo = listaProyectos[0].id
    }

    override suspend fun proyectos(): List<Proyecto> = listaProyectos.toList()
    override suspend fun proyectoActivo(): Long? = activo
    override suspend fun establecerProyectoActivo(id: Long) {
        activo = id
    }

    override suspend fun crearProyecto(nombre: String, modoAngulo: ModoAngulo): Proyecto =
        Proyecto(siguienteId++, nombre, modoAngulo).also { listaProyectos.add(it) }

    override suspend fun renombrarProyecto(id: Long, nombre: String) {
        listaProyectos.replaceAll { if (it.id == id) it.copy(nombre = nombre) else it }
    }

    override suspend fun guardarModoAngulo(id: Long, modo: ModoAngulo) {
        listaProyectos.replaceAll { if (it.id == id) it.copy(modoAngulo = modo) else it }
    }

    override suspend fun borrarProyecto(id: Long) {
        listaProyectos.removeAll { it.id == id }
        definiciones.remove(id)
        recientes.remove(id)
        cuadernos.remove(id)
    }

    override suspend fun cargarDefiniciones(proyecto: Long) = definiciones[proyecto].orEmpty()
    override suspend fun guardarDefiniciones(proyecto: Long, definiciones: List<DefinicionGuardada>) {
        this.definiciones[proyecto] = definiciones
        escrituras++
    }

    override suspend fun cargarRecientes(proyecto: Long) = recientes[proyecto].orEmpty()
    override suspend fun guardarRecientes(proyecto: Long, recientes: List<Reciente>) {
        this.recientes[proyecto] = recientes
    }

    override suspend fun cargarCuaderno(proyecto: Long) = cuadernos[proyecto].orEmpty()
    override suspend fun guardarCuaderno(proyecto: Long, celdas: List<CeldaGuardada>) {
        cuadernos[proyecto] = celdas
    }

    override suspend fun borrarTodo() = reiniciar()
}

/**
 * Política del panel de recientes: caben [CAPACIDAD] resultados. Un resultado nuevo entra el primero y expulsa al
 * más antiguo NO fijado; los fijados nunca salen solos. Si los cinco están fijados, no entra ninguno hasta que se
 * desfije alguno. La lista se guarda de más nuevo a más antiguo.
 */
object PoliticaRecientes {
    const val CAPACIDAD = 5

    fun anadir(actuales: List<Reciente>, nuevo: Reciente): List<Reciente> {
        var lista = actuales
        if (lista.size >= CAPACIDAD) {
            val salida = lista.lastOrNull { !it.fijado } ?: return actuales
            lista = lista - salida
        }
        return listOf(nuevo) + lista
    }

    /** Fijados primero, luego los demás; cada grupo de más nuevo a más antiguo. */
    fun paraMostrar(recientes: List<Reciente>): List<Reciente> = recientes.filter { it.fijado } + recientes.filter { !it.fijado }
}
