package es.rafael.calcnumerica.nativa.datos

import es.rafael.calcnumerica.core.common.Nivel
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.DefinicionGuardada
import es.rafael.calcnumerica.core.expr.ModoAngulo
import es.rafael.calcnumerica.core.notebook.TipoCelda

/**
 * Un resultado de los «recientes/fijados» (SPEC §3): [expresion] es lo que se escribió para obtenerlo (`null` si no se
 * conoce) y [fijado] lo protege de salir cuando entran resultados nuevos. [id] es único y creciente.
 */
data class Reciente(val id: Long, val valor: Valor, val expresion: String?, val fijado: Boolean)

/**
 * Una fila del progreso de una práctica: la última [respuesta] a la pregunta [pregunta] del ejercicio [ejercicio], si era [correcta], los
 * [intentos] y si se vio la solución. Con `pregunta = −1` es la fila del ejercicio y guarda las [pistas] vistas. [momento] en ms.
 */
data class FilaProgreso(
    val ejercicio: Int,
    val pregunta: Int,
    val respuesta: String = "",
    val correcta: Boolean = false,
    val intentos: Int = 0,
    val pistas: Int = 0,
    val solucionVista: Boolean = false,
    val momento: Long = 0,
)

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
    suspend fun crearProyecto(nombre: String, modoAngulo: ModoAngulo, nivel: Nivel = Nivel.SIMPLE): Proyecto
    suspend fun renombrarProyecto(id: Long, nombre: String)
    suspend fun guardarModoAngulo(id: Long, modo: ModoAngulo)
    suspend fun guardarNivel(id: Long, nivel: Nivel)

    /** Los ajustes de la aplicación guardados ([AjustesApp.CLAVES]). */
    suspend fun leerAjustes(): Map<String, String>

    /** Guarda (reemplaza) estos ajustes de la aplicación. */
    suspend fun guardarAjustes(ajustes: Map<String, String>)

    /** Borra el proyecto y todo lo suyo. */
    suspend fun borrarProyecto(id: Long)

    suspend fun cargarDefiniciones(proyecto: Long): List<DefinicionGuardada>
    suspend fun guardarDefiniciones(proyecto: Long, definiciones: List<DefinicionGuardada>)
    suspend fun cargarRecientes(proyecto: Long): List<Reciente>
    suspend fun guardarRecientes(proyecto: Long, recientes: List<Reciente>)
    suspend fun cargarCuaderno(proyecto: Long): List<CeldaGuardada>
    suspend fun guardarCuaderno(proyecto: Long, celdas: List<CeldaGuardada>)

    /** El progreso guardado de la práctica [clave] en el proyecto. */
    suspend fun cargarProgreso(proyecto: Long, clave: String): List<FilaProgreso>

    /** Guarda (reemplaza) una fila del progreso. */
    suspend fun guardarProgreso(proyecto: Long, clave: String, fila: FilaProgreso)

    suspend fun borrarProgreso(proyecto: Long, clave: String)

    /** Todo el progreso del proyecto, por práctica (para el resumen). */
    suspend fun progresoDelProyecto(proyecto: Long): Map<String, List<FilaProgreso>>

    /** Lo deja como una instalación nueva: un solo proyecto vacío, «Proyecto 1», activo y en el nivel Simple, y los ajustes por omisión. */
    suspend fun borrarTodo()
}

class AlmacenEnMemoria : AlmacenSesion {
    private val definiciones = HashMap<Long, List<DefinicionGuardada>>()
    private val recientes = HashMap<Long, List<Reciente>>()
    private val cuadernos = HashMap<Long, List<CeldaGuardada>>()
    private val progreso = HashMap<Pair<Long, String>, MutableMap<Pair<Int, Int>, FilaProgreso>>()
    private val listaProyectos = ArrayList<Proyecto>()
    private val ajustes = HashMap<String, String>()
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
        progreso.clear()
        ajustes.clear()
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

    override suspend fun crearProyecto(nombre: String, modoAngulo: ModoAngulo, nivel: Nivel): Proyecto =
        Proyecto(siguienteId++, nombre, modoAngulo, nivel).also { listaProyectos.add(it) }

    override suspend fun renombrarProyecto(id: Long, nombre: String) {
        listaProyectos.cambiarCada { if (it.id == id) it.copy(nombre = nombre) else it }
    }

    override suspend fun guardarModoAngulo(id: Long, modo: ModoAngulo) {
        listaProyectos.cambiarCada { if (it.id == id) it.copy(modoAngulo = modo) else it }
    }

    override suspend fun guardarNivel(id: Long, nivel: Nivel) {
        listaProyectos.cambiarCada { if (it.id == id) it.copy(nivel = nivel) else it }
    }

    override suspend fun leerAjustes(): Map<String, String> = ajustes.toMap()

    override suspend fun guardarAjustes(ajustes: Map<String, String>) {
        this.ajustes.putAll(ajustes)
    }

    override suspend fun borrarProyecto(id: Long) {
        listaProyectos.removeAll { it.id == id }
        definiciones.remove(id)
        recientes.remove(id)
        cuadernos.remove(id)
        progreso.keys.removeAll { it.first == id }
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

    override suspend fun cargarProgreso(proyecto: Long, clave: String) =
        progreso[proyecto to clave]?.values?.sortedWith(compareBy({ it.ejercicio }, { it.pregunta })).orEmpty()

    override suspend fun guardarProgreso(proyecto: Long, clave: String, fila: FilaProgreso) {
        progreso.getOrPut(proyecto to clave) { HashMap() }[fila.ejercicio to fila.pregunta] = fila
    }

    override suspend fun borrarProgreso(proyecto: Long, clave: String) {
        progreso.remove(proyecto to clave)
    }

    override suspend fun progresoDelProyecto(proyecto: Long): Map<String, List<FilaProgreso>> =
        progreso.filterKeys { it.first == proyecto }.map { (k, v) -> k.second to v.values.toList() }.toMap()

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

/** Cambia cada elemento por [f] de él (lo que hace `replaceAll` de Java, que no existe en la web). */
private inline fun <T> MutableList<T>.cambiarCada(f: (T) -> T) {
    for (i in indices) this[i] = f(this[i])
}
