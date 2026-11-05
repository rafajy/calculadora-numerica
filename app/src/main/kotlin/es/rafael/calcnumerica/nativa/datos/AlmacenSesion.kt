package es.rafael.calcnumerica.nativa.datos

import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.DefinicionGuardada

/**
 * Un resultado de los «recientes/fijados» (SPEC §3): [expresion] es lo que se escribió para obtenerlo (`null` si no
 * se conoce) y [fijado] lo protege de salir cuando entran resultados nuevos. [id] es único y creciente.
 */
data class Reciente(val id: Long, val valor: Valor, val expresion: String?, val fijado: Boolean)

/**
 * Dónde se guarda la sesión: variables, funciones y resultados recientes. La app usa Room ([AlmacenRoom]);
 * las pruebas en JVM usan [AlmacenEnMemoria]. Guardar es SIEMPRE reemplazar todo el conjunto, de una vez (son pocos
 * datos y así no quedan estados a medias).
 */
interface AlmacenSesion {
    suspend fun cargarDefiniciones(): List<DefinicionGuardada>
    suspend fun guardarDefiniciones(definiciones: List<DefinicionGuardada>)
    suspend fun cargarRecientes(): List<Reciente>
    suspend fun guardarRecientes(recientes: List<Reciente>)
    suspend fun borrarTodo()
}

class AlmacenEnMemoria : AlmacenSesion {
    private var definiciones: List<DefinicionGuardada> = emptyList()
    private var recientes: List<Reciente> = emptyList()
    var escrituras: Int = 0
        private set

    override suspend fun cargarDefiniciones() = definiciones
    override suspend fun guardarDefiniciones(definiciones: List<DefinicionGuardada>) {
        this.definiciones = definiciones
        escrituras++
    }

    override suspend fun cargarRecientes() = recientes
    override suspend fun guardarRecientes(recientes: List<Reciente>) {
        this.recientes = recientes
    }

    override suspend fun borrarTodo() {
        definiciones = emptyList()
        recientes = emptyList()
    }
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
