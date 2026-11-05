package es.rafael.calcnumerica.nativa.sesion

import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.DefinicionGuardada
import es.rafael.calcnumerica.core.expr.Interprete
import es.rafael.calcnumerica.nativa.datos.AlmacenEnMemoria
import es.rafael.calcnumerica.nativa.datos.AlmacenSesion
import es.rafael.calcnumerica.nativa.datos.PoliticaRecientes
import es.rafael.calcnumerica.nativa.datos.Reciente
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Una variable tal como la ve la interfaz: [fuente] es su expresión si es viva, `null` si guarda un valor fijo. */
data class VariableVista(val nombre: String, val fuente: String?, val valor: Valor?)

data class FuncionVista(val nombre: String, val parametros: List<String>, val cuerpo: String) {
    val descripcion: String get() = "$nombre(${parametros.joinToString(", ")}) = $cuerpo"
}

data class Definiciones(val variables: List<VariableVista> = emptyList(), val funciones: List<FuncionVista> = emptyList())

/** El resultado de duplicar: el nombre nuevo y, si falló, el error. */
data class Duplicado(val nombre: String, val error: ErrorNumerico?)

/**
 * La sesión de cálculo de la app: UN intérprete (variables, funciones, `Ans`, `e1…`) compartido por la calculadora, el
 * gestor de variables y funciones y los demás módulos, más su persistencia: las definiciones y los resultados
 * recientes sobreviven a cerrar la app (las variables vivas se guardan como expresión, las fijas con todos sus
 * bits). `Ans` y `e1, e2…` NO persisten (SPEC §3).
 *
 * Cada operación que cambia definiciones termina en [sincronizar], que publica el estado nuevo y lo guarda solo si
 * cambió algo. Hasta que termina [cargar], quien necesite las definiciones espera en [esperarCarga].
 */
class SesionCalculo(
    val interprete: Interprete = Interprete(),
    private val almacen: AlmacenSesion = AlmacenEnMemoria(),
    /** `true` si quien la crea va a llamar a [cargar]: hasta entonces [esperarCarga] espera. Si no, ya está lista. */
    esperaCarga: Boolean = false,
) {
    private val _definiciones = MutableStateFlow(Definiciones())
    val definiciones: StateFlow<Definiciones> = _definiciones

    private val _recientes = MutableStateFlow<List<Reciente>>(emptyList())

    /** Los recientes en el orden en que se muestran: fijados primero. */
    val recientes: StateFlow<List<Reciente>> = _recientes

    private val _insercion = MutableStateFlow<String?>(null)

    /** Texto que otra pantalla (variables, recientes…) pide insertar en el editor de la calculadora. */
    val insercionPendiente: StateFlow<String?> = _insercion

    private val cerrojo = Mutex()
    private val cargada = CompletableDeferred<Unit>().also { if (!esperaCarga) it.complete(Unit) }
    private var ultimoGuardado: List<DefinicionGuardada>? = null
    private var recientesBase: List<Reciente> = emptyList()
    private var siguienteId = 1L

    suspend fun esperarCarga() = cargada.await()

    /** Carga lo guardado en el intérprete. Una definición ilegible se omite. */
    suspend fun cargar() {
        try {
            cerrojo.withLock {
                interprete.restaurar(almacen.cargarDefiniciones())
                recientesBase = almacen.cargarRecientes()
                siguienteId = (recientesBase.maxOfOrNull { it.id } ?: 0L) + 1
                ultimoGuardado = interprete.contexto.exportarDefiniciones()
                _recientes.value = PoliticaRecientes.paraMostrar(recientesBase)
            }
            publicar()
        } finally {
            cargada.complete(Unit) // (si falla la lectura, la app sigue con una sesión vacía en vez de bloquearse)
        }
    }

    // ---------- definiciones ----------

    private fun publicar() {
        val c = interprete.contexto
        val definiciones = c.exportarDefiniciones()
        _definiciones.value = Definiciones(
            variables = definiciones.filter { it !is DefinicionGuardada.Funcion }.map {
                when (it) {
                    is DefinicionGuardada.VariableFija -> VariableVista(it.nombre, null, it.valor)
                    is DefinicionGuardada.VariableViva -> VariableVista(it.nombre, it.fuente, interprete.valorDe(it.nombre))
                    is DefinicionGuardada.Funcion -> error("filtrada")
                }
            },
            funciones = definiciones.filterIsInstance<DefinicionGuardada.Funcion>().map { FuncionVista(it.nombre, it.parametros, it.cuerpo) },
        )
    }

    /** Publica las definiciones actuales y las guarda si cambiaron. Llamar tras cualquier cambio. */
    suspend fun sincronizar() {
        cerrojo.withLock {
            val actuales = interprete.contexto.exportarDefiniciones()
            if (actuales != ultimoGuardado) {
                almacen.guardarDefiniciones(actuales)
                ultimoGuardado = actuales
            }
        }
        publicar()
    }

    /** «Guardar en variable»: guarda [valor] a precisión completa con el nombre [nombre]. */
    suspend fun guardarComoVariable(nombre: String, valor: Valor): ErrorNumerico? {
        val error = interprete.contexto.definirConstante(nombre.trim(), valor)
        sincronizar()
        return error
    }

    /** Crea o redefine con texto (`a = 3`, `f(x) = x^2`); no toca `Ans` ni `e1…`. */
    suspend fun definir(texto: String): ErrorNumerico? {
        val error = interprete.definir(texto)
        sincronizar()
        return error
    }

    suspend fun eliminar(nombre: String): ErrorNumerico? {
        val error = interprete.contexto.eliminar(nombre)
        sincronizar()
        return error
    }

    /** Un nombre libre que empieza por [base]: `r`, `r_2`, `r_3`… */
    fun nombreLibre(base: String): String {
        val c = interprete.contexto
        if (!c.esDefinidoPublico(base)) return base
        var k = 2
        while (c.esDefinidoPublico("${base}_$k")) k++
        return "${base}_$k"
    }

    /** Crea una copia de [nombre] con un nombre nuevo (`nombre_2`…). */
    suspend fun duplicar(nombre: String): Duplicado {
        val original = interprete.contexto.exportarDefiniciones().firstOrNull { it.nombre == nombre }
            ?: return Duplicado(nombre, ErrorNumerico.NombreNoDefinido(0, nombre, null))
        val nuevo = nombreLibre(nombre)
        val error = when (original) {
            is DefinicionGuardada.VariableFija -> interprete.contexto.definirConstante(nuevo, original.valor)
            is DefinicionGuardada.VariableViva -> interprete.definir("$nuevo=${original.fuente}")
            is DefinicionGuardada.Funcion -> interprete.definir("$nuevo(${original.parametros.joinToString(",")})=${original.cuerpo}")
        }
        sincronizar()
        return Duplicado(nuevo, error)
    }

    // ---------- recientes ----------

    /** Anota [valor] (obtenido con [expresion]) en el panel de recientes, según [PoliticaRecientes]. */
    suspend fun registrarReciente(valor: Valor, expresion: String?) {
        cerrojo.withLock {
            val nuevo = Reciente(siguienteId, valor, expresion, fijado = false)
            val lista = PoliticaRecientes.anadir(recientesBase, nuevo)
            if (lista !== recientesBase) siguienteId++
            guardarRecientes(lista)
        }
    }

    suspend fun fijarReciente(id: Long, fijado: Boolean) {
        cerrojo.withLock { guardarRecientes(recientesBase.map { if (it.id == id) it.copy(fijado = fijado) else it }) }
    }

    suspend fun quitarReciente(id: Long) {
        cerrojo.withLock { guardarRecientes(recientesBase.filter { it.id != id }) }
    }

    private suspend fun guardarRecientes(lista: List<Reciente>) {
        recientesBase = lista
        _recientes.value = PoliticaRecientes.paraMostrar(lista)
        almacen.guardarRecientes(lista)
    }

    // ---------- inserción en el editor ----------

    fun pedirInsercion(texto: String) {
        _insercion.value = texto
    }

    fun consumirInsercion() = _insercion.update { null }

    /** Borra todo lo guardado (para pruebas y para «borrar datos»). */
    suspend fun borrarTodo() {
        cerrojo.withLock {
            almacen.borrarTodo()
            ultimoGuardado = null
            recientesBase = emptyList()
            _recientes.value = emptyList()
        }
    }
}
