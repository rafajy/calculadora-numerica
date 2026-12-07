package es.rafael.calcnumerica.core.expr

import es.rafael.calcnumerica.core.plataforma.Sincronizada
import java.lang.System
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Rng
import es.rafael.calcnumerica.core.common.Valor

/**
 * Estado de una sesión de la calculadora: variables, funciones de usuario y resultados (`Ans`, `e1…`).
 *
 * **Variables vivas.** `b = a^2 + 1` guarda la EXPRESIÓN: si luego cambia `a`, `b` cambia. Por eso hay
 * dependencias, y las circulares se rechazan (SPEC §3). Las que dependen de `Ans` o de `eN` se guardan
 * como el valor del momento (SPEC: «Ans como instantánea»), igual que lo que se guarda con
 * «Guardar en variable» ([definirConstante]).
 *
 * Los métodos públicos están sincronizados: la interfaz puede leer la lista de variables mientras un
 * cálculo en segundo plano define otra.
 */
class Contexto {
    internal sealed interface Definicion {
        val dependencias: Set<String>
    }

    /** Un valor fijo (guardado desde un resultado o instantánea de `Ans`). */
    internal class Constante(val valor: Valor) : Definicion {
        override val dependencias: Set<String> = emptySet()
    }

    /** Una expresión que se reevalúa al usarla. [fuente] es el texto escrito, para guardarlo y mostrarlo. */
    internal class Viva(val nodo: Nodo, val fuente: String, override val dependencias: Set<String>) : Definicion

    internal class FuncionUsuario(
        val nombre: String,
        val parametros: List<String>,
        val cuerpo: Nodo,
        val fuente: String,
        val dependencias: Set<String>,
    )

    /**
     * Unidad de los ángulos. Se guarda por proyecto (2C). Una variable viva o una función se evalúan con el
     * modo vigente en el momento de usarlas, no con el de cuando se definieron.
     */
    var modoAngulo: ModoAngulo = ModoAngulo.RADIANES
        @Sincronizada get() = field
        @Sincronizada set(valor) {
            field = valor
        }

    private val variables = LinkedHashMap<String, Definicion>()
    private val funciones = LinkedHashMap<String, FuncionUsuario>()
    private val sesion = ArrayList<Valor>()
    private var ultimoResultado: Valor? = null

    /** El generador de `rand`, `randn` y `randi` (fase 19F): de la sesión, no se guarda; sin `seed(k)` empieza con una semilla distinta cada vez. */
    private var azar = Rng(System.nanoTime() xor (System.identityHashCode(this).toLong() shl 32))

    @Sincronizada
    internal fun generador(): Rng = azar

    /** Fase 19G: los identificadores de las entradas con incertidumbre (64 bits al azar: no chocan con los de un proyecto restaurado). */
    private val ids = Rng(System.nanoTime() * 0x9E3779B97F4A7C15uL.toLong() xor System.identityHashCode(this).toLong())

    @Sincronizada
    internal fun nuevaFuente(): Long = ids.siguienteLong()

    /** `seed(k)`: el generador vuelve a empezar con la semilla [semilla] (la misma secuencia en la JVM y en el móvil). */
    @Sincronizada
    internal fun sembrar(semilla: Long) {
        azar = Rng(semilla)
    }

    // ---------- lectura ----------

    /**
     * Último resultado (`Ans`), o `null` si todavía no hay ninguno. Puede no estar en la lista de resultados
     * de sesión `e1, e2…`: el modo simple de la calculadora actualiza `Ans` sin consumir un número `eN`.
     */
    val ans: Valor? @Sincronizada get() = ultimoResultado

    val numeroResultados: Int @Sincronizada get() = sesion.size

    /** El resultado `eN` (desde 1), o `null` si no existe. */
    @Sincronizada
    fun resultadoDeSesion(n: Int): Valor? = if (n in 1..sesion.size) sesion[n - 1] else null

    /**
     * Las definiciones actuales (primero las variables, luego las funciones, cada grupo en orden de creación) para
     * guardarlas. Ver [Interprete.restaurar].
     */
    @Sincronizada
    fun exportarDefiniciones(): List<DefinicionGuardada> =
        variables.map { (nombre, d) ->
            when (d) {
                is Constante -> DefinicionGuardada.VariableFija(nombre, d.valor)
                is Viva -> DefinicionGuardada.VariableViva(nombre, d.fuente)
            }
        } + funciones.values.map { DefinicionGuardada.Funcion(it.nombre, it.parametros, it.fuente) }

    @Sincronizada
    fun nombresVariables(): List<String> = variables.keys.toList()

    @Sincronizada
    fun nombresFunciones(): List<String> = funciones.keys.toList()

    /** Texto de la definición: la expresión de una variable viva o el cuerpo de una función; `null` si es un valor fijo. */
    @Sincronizada
    fun fuenteDe(nombre: String): String? = (variables[nombre] as? Viva)?.fuente ?: funciones[nombre]?.fuente

    @Sincronizada
    internal fun variable(nombre: String): Definicion? = variables[nombre]

    @Sincronizada
    internal fun funcion(nombre: String): FuncionUsuario? = funciones[nombre]

    // ---------- programas (fase 27J) ----------
    private val programas = LinkedHashMap<String, Programa>()

    /** El programa [nombre], si está definido. */
    fun programa(nombre: String): Programa? = programas[nombre]

    fun nombresProgramas(): List<String> = programas.keys.toList()

    /**
     * Registra (o sustituye) [p]. No puede llamarse como una variable, una función del usuario, una incorporada o una constante; `null` si se
     * registró, o el error.
     */
    fun definirPrograma(p: Programa): ErrorNumerico? {
        val n = p.nombre
        if (n in variables || n in funciones) return ErrorNumerico.ExpresionInvalida(0, "«$n» ya es una variable o una función del proyecto")
        if (Funciones.buscar(n) != null || FuncionesLogicas.PEREZOSAS.contains(n) || n in FuncionesMetodos.NOMBRES) return ErrorNumerico.ExpresionInvalida(0, "«$n» es una función de la calculadora: elija otro nombre")
        Nombres.motivoReservado(n)?.let { return ErrorNumerico.ExpresionInvalida(0, "«$n»: $it") }
        programas[n] = p
        return null
    }

    fun eliminarPrograma(nombre: String): Boolean = programas.remove(nombre) != null

    @Sincronizada
    internal fun esDefinido(nombre: String): Boolean = nombre in variables || nombre in funciones

    /** Por qué [nombre] no puede ser de una variable o función de usuario (no es un identificador, o está reservado), o `null`. */
    fun motivoNombreInvalido(nombre: String): String? =
        if (!Nombres.esIdentificador(nombre)) "«$nombre» no es un nombre válido" else Nombres.motivoReservado(nombre)

    /**
     * Como [motivoNombreInvalido], pero para una definición YA GUARDADA (al abrir un proyecto, importar un JSON o restaurar una copia): un nombre que
     * una fase posterior convirtió en función del lenguaje (las ampliadas: `mean` en la 17C, `gamma`, `beta` o `zeta` en la 19D…) se conserva, porque
     * cuando se guardó era válido; rechazarlo perdería datos. Los nombres de SPEC (`sin`…) y las constantes siguen siendo inválidos.
     */
    fun motivoNombreGuardadoInvalido(nombre: String): String? =
        if (Nombres.esIdentificador(nombre) && nombre in Funciones.AMPLIACIONES) null else motivoNombreInvalido(nombre)

    /** Borra todo (variables, funciones, `Ans` y `e1…`): es lo que pasa al cambiar de proyecto. El modo de ángulo no se toca. */
    @Sincronizada
    fun vaciar() {
        variables.clear()
        funciones.clear()
        programas.clear()
        sesion.clear()
        ultimoResultado = null
    }

    @Sincronizada
    internal fun nombresDefinidos(): List<String> = variables.keys.toList() + funciones.keys.toList()

    /** Quita una definición sin comprobar quién la usa (solo para descartar las defectuosas al restaurar). */
    @Sincronizada
    internal fun descartar(nombre: String) {
        variables.remove(nombre)
        funciones.remove(nombre)
    }

    @Sincronizada
    internal fun referenciasDe(nombre: String): Set<String> = dependenciasDe(nombre)

    /** ¿Hay una variable o función con ese nombre? */
    @Sincronizada
    fun esDefinidoPublico(nombre: String): Boolean = esDefinido(nombre) || Nombres.motivoReservado(nombre) != null

    // ---------- escritura ----------

    /** Guarda [valor] como `Ans` y, si [enSesion], también como el siguiente `eN`. */
    @Sincronizada
    internal fun registrar(valor: Valor, enSesion: Boolean = true) {
        ultimoResultado = valor
        if (enSesion) sesion.add(valor)
    }

    /**
     * Convierte `Ans` en el siguiente `eN` libre y devuelve N. `null` si no hay `Ans` o si ya es el último `eN`
     * (no se duplica). Es lo que pasa al cambiar del modo simple al del historial.
     */
    @Sincronizada
    fun promoverAnsASesion(): Int? {
        val ultimo = ultimoResultado ?: return null
        if (sesion.lastOrNull() === ultimo) return null
        sesion.add(ultimo)
        return sesion.size
    }

    @Sincronizada
    internal fun guardarVariable(nombre: String, definicion: Definicion) {
        variables[nombre] = definicion
    }

    @Sincronizada
    internal fun guardarFuncion(f: FuncionUsuario) {
        funciones[f.nombre] = f
    }

    /** Comprueba que [nombre] pueda ser una variable o función nueva; si no, el error apunta a [pos]. */
    @Sincronizada
    internal fun validarNombreNuevo(nombre: String, pos: Int, esFuncion: Boolean): ErrorNumerico.ExpresionInvalida? {
        Nombres.motivoReservado(nombre)?.let { return ErrorNumerico.ExpresionInvalida(pos, it) }
        if (esFuncion && nombre in variables) {
            return ErrorNumerico.ExpresionInvalida(pos, "«$nombre» ya es una variable; elimínala para usar ese nombre como función")
        }
        if (!esFuncion && nombre in funciones) {
            return ErrorNumerico.ExpresionInvalida(pos, "«$nombre» ya es una función; elimínala para usar ese nombre como variable")
        }
        return null
    }

    /**
     * «Guardar en variable»: guarda [valor] a precisión completa como valor fijo. `null` si fue bien.
     */
    @Sincronizada
    fun definirConstante(nombre: String, valor: Valor): ErrorNumerico? {
        if (!Nombres.esIdentificador(nombre)) return ErrorNumerico.ExpresionInvalida(0, "«$nombre» no es un nombre válido")
        validarNombreNuevo(nombre, 0, esFuncion = false)?.let { return it }
        if (!valor.esFinito()) return ErrorNumerico.ResultadoNoFinito("«$nombre» no puede guardar un valor no finito")
        // fase 19G: una entrada con incertidumbre sin nombre pasa a llamarse como la variable (así se ve en las contribuciones)
        val f = (valor as? Valor.Incierto)?.fuentes?.singleOrNull()
        variables[nombre] = Constante(if (f != null && f.etiqueta == null) valor.reetiquetar(f.id, nombre) else valor)
        return null
    }

    /** Elimina una variable o función; falla si otras definiciones la usan. */
    @Sincronizada
    fun eliminar(nombre: String): ErrorNumerico? {
        if (!esDefinido(nombre)) return ErrorNumerico.NombreNoDefinido(0, nombre, null)
        val usuarios = (variables.filterValues { nombre in it.dependencias }.keys + funciones.filterValues { nombre in it.dependencias }.keys)
            .filter { it != nombre }
        if (usuarios.isNotEmpty()) {
            return ErrorNumerico.ProblemaIncompatible("no se puede eliminar «$nombre» porque la usan: ${usuarios.joinToString(", ")}")
        }
        variables.remove(nombre)
        funciones.remove(nombre)
        return null
    }

    // ---------- dependencias ----------

    private fun dependenciasDe(nombre: String): Set<String> = variables[nombre]?.dependencias ?: funciones[nombre]?.dependencias ?: emptySet()

    /**
     * Si definir [nuevo] con las referencias [refs] crearía un ciclo, devuelve la ruta (`a → b → a`).
     * Búsqueda en profundidad sin recursión: la cadena de dependencias puede ser larga.
     */
    @Sincronizada
    internal fun rutaCircular(nuevo: String, refs: Set<String>): List<String>? {
        if (nuevo in refs) return listOf(nuevo, nuevo)
        val visitados = HashSet<String>()
        for (inicio in refs) {
            if (!esDefinido(inicio) || !visitados.add(inicio)) continue
            val camino = ArrayList<String>()
            val iteradores = ArrayList<Iterator<String>>()
            camino.add(inicio)
            iteradores.add(dependenciasDe(inicio).iterator())
            while (camino.isNotEmpty()) {
                val it = iteradores[iteradores.size - 1]
                if (it.hasNext()) {
                    val siguiente = it.next()
                    if (siguiente == nuevo) return listOf(nuevo) + camino + nuevo
                    if (esDefinido(siguiente) && visitados.add(siguiente)) {
                        camino.add(siguiente)
                        iteradores.add(dependenciasDe(siguiente).iterator())
                    }
                } else {
                    camino.removeAt(camino.size - 1)
                    iteradores.removeAt(iteradores.size - 1)
                }
            }
        }
        return null
    }
}
