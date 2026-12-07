package es.rafael.calcnumerica.core.common

import java.lang.ThreadLocal
import java.lang.StackOverflowError
import es.rafael.calcnumerica.core.plataforma.ErrorLigero
import java.lang.System

/** Fuente de tiempo inyectable (las pruebas usan un reloj falso). */
fun interface Reloj {
    /** Instante monótono en nanosegundos; solo sirve para restar. */
    fun nanos(): Long

    companion object {
        val Sistema: Reloj = Reloj { System.nanoTime() }
    }
}

/**
 * Límites de un cálculo (PLAN.md, decisión 5). Se aplican a través de [ContextoCalculo].
 *
 * @property maxCeldas tope de elementos de memoria (matrices, mallas) que un cálculo puede reservar.
 */
data class Limites(val maxEvaluaciones: Long, val maxTiempoMs: Long, val maxCeldas: Long) {
    init {
        require(maxEvaluaciones > 0L && maxTiempoMs > 0L && maxCeldas > 0L) { "Los límites deben ser positivos" }
    }

    companion object {
        /** 10⁷ evaluaciones, 30 s y 5·10⁶ celdas (40 MB de doubles); configurables en Ajustes. */
        val Predeterminados = Limites(maxEvaluaciones = 10_000_000L, maxTiempoMs = 30_000L, maxCeldas = 5_000_000L)
    }
}

/**
 * Única puerta entre un algoritmo de `:core` y el mundo exterior: cancelación, límites y progreso.
 * No depende de corrutinas ni de Android, así que se prueba con un reloj falso.
 *
 * Contrato para quien escribe un método: llamar a [punto] en CADA iteración (o cada bloque corto de
 * trabajo) y a [contarEvaluaciones] por cada evaluación de la función del usuario. Un bucle sin
 * [punto] no se puede cancelar.
 */
interface ContextoCalculo {
    /** Evaluaciones contadas hasta ahora (acumuladas en todo el contexto). */
    val evaluaciones: Long

    /** Lanza [InterrupcionCalculo] si hay que cancelar o se superó un límite. */
    fun punto()

    fun contarEvaluaciones(n: Int = 1)

    /** Avisa del avance. [fraccion] en [0, 1] o `null` si es indeterminado. */
    fun progreso(fraccion: Double?, etapa: String? = null)

    /** Declara que se van a reservar [n] celdas de memoria; falla antes de reservarlas si exceden el límite. */
    fun reservarCeldas(n: Long)
}

/**
 * Interrupción de un cálculo (cancelación o límite superado). Extiende [Error] a propósito: así un
 * `catch (e: Exception)` dentro de un método no puede tragarse una cancelación. No uses `runCatching`
 * ni `catch (Throwable)` dentro de un [Trabajo]. [ejecutarProtegido] la convierte en un [Resultado.Fallo].
 */
class InterrupcionCalculo(val error: ErrorNumerico) : ErrorLigero(error.mensaje)

/**
 * Implementación estándar de [ContextoCalculo].
 *
 * @param cancelado se consulta en cada [punto]; debe ser barato.
 * @param alProgreso recibe el avance ya acotado a [0, 1]; la limitación de frecuencia es cosa de quien la usa.
 * @param intervaloTiempo el reloj se lee solo cada tantos [punto] para no frenar los bucles internos.
 */
class ContextoLimitado(
    private val limites: Limites,
    private val reloj: Reloj = Reloj.Sistema,
    private val cancelado: () -> Boolean = { false },
    private val alProgreso: (fraccion: Double?, etapa: String?) -> Unit = { _, _ -> },
    private val intervaloTiempo: Int = 64,
) : ContextoCalculo {
    init {
        require(intervaloTiempo >= 1) { "intervaloTiempo debe ser >= 1" }
    }

    private val inicioNs: Long = reloj.nanos()
    private var puntos: Int = 0

    override var evaluaciones: Long = 0L
        private set

    override fun punto() {
        if (cancelado()) throw InterrupcionCalculo(ErrorNumerico.Cancelado)
        if (evaluaciones > limites.maxEvaluaciones) {
            throw InterrupcionCalculo(ErrorNumerico.LimiteEvaluaciones(limites.maxEvaluaciones))
        }
        if (++puntos % intervaloTiempo == 0) {
            val transcurridoMs = (reloj.nanos() - inicioNs) / 1_000_000L
            if (transcurridoMs > limites.maxTiempoMs) {
                throw InterrupcionCalculo(ErrorNumerico.LimiteTiempo(limites.maxTiempoMs))
            }
        }
    }

    override fun contarEvaluaciones(n: Int) {
        require(n >= 0) { "n negativo: $n" }
        evaluaciones += n
    }

    override fun progreso(fraccion: Double?, etapa: String?) {
        val f = fraccion?.takeIf { !it.isNaN() }?.coerceIn(0.0, 1.0)
        alProgreso(f, etapa)
    }

    override fun reservarCeldas(n: Long) {
        if (n > limites.maxCeldas) {
            throw InterrupcionCalculo(
                ErrorNumerico.MemoriaInsuficiente("se necesitan $n celdas y el máximo permitido es ${limites.maxCeldas}"),
            )
        }
    }
}

/** Un cálculo cancelable. No toca hilos: quien lo ejecuta decide dónde. */
fun interface Trabajo<out V : ConSalidas> {
    fun ejecutar(ctx: ContextoCalculo): Resultado<V>
}

/**
 * Ejecuta [trabajo] convirtiendo cancelación, límites, falta de memoria y fallos inesperados en un
 * [Resultado.Fallo] tipado. Nada escapa como excepción.
 */
fun <V : ConSalidas> ejecutarProtegido(trabajo: Trabajo<V>, ctx: ContextoCalculo): Resultado<V> {
    val anterior = ContextoActual.local.get()
    ContextoActual.local.set(ctx)
    try {
        return ejecutarSinContexto(trabajo, ctx)
    } finally {
        ContextoActual.local.set(anterior)
    }
}

/**
 * El [ContextoCalculo] del trabajo que se está ejecutando en este hilo (fase 19A), o `null` fuera de [ejecutarProtegido]. Lo usan los métodos
 * numéricos escritos dentro de una expresión compilada (`integral(…)` en una función que se dibuja o se optimiza): la función compilada no recibe
 * contexto, y así sus evaluaciones cuentan y se cancelan con las del trabajo que la llama.
 */
object ContextoActual {
    internal val local = ThreadLocal<ContextoCalculo?>()

    fun obtener(): ContextoCalculo? = local.get()
}

private fun <V : ConSalidas> ejecutarSinContexto(trabajo: Trabajo<V>, ctx: ContextoCalculo): Resultado<V> =
    try {
        trabajo.ejecutar(ctx)
    } catch (e: InterrupcionCalculo) {
        Resultado.fallo(e.error, evaluaciones = ctx.evaluaciones)
    } catch (e: OutOfMemoryError) {
        Resultado.fallo(ErrorNumerico.MemoriaInsuficiente(e.message ?: "OutOfMemoryError"), evaluaciones = ctx.evaluaciones)
    } catch (e: StackOverflowError) {
        Resultado.fallo(ErrorNumerico.ErrorInterno("desbordamiento de pila", e), evaluaciones = ctx.evaluaciones)
    } catch (e: Exception) {
        Resultado.fallo(ErrorNumerico.ErrorInterno(e.message ?: e::class.simpleName.orEmpty(), e), evaluaciones = ctx.evaluaciones)
    }
