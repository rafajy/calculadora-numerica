package es.rafael.calcnumerica.core.common

/**
 * Error tipado de un cálculo. Si un método no converge o no puede continuar, devuelve uno de estos
 * (nunca un NaN en silencio). Los mensajes están en español porque `:core` no accede a `strings.xml`.
 */
sealed class ErrorNumerico {
    abstract val mensaje: String

    override fun toString(): String = "${this::class.simpleName}: $mensaje"

    /**
     * El método agotó [maxIteraciones] sin cumplir el criterio de convergencia, o (con [diverge]) se detuvo antes, tras [iteraciones], porque el
     * residuo crecía sin control: seguir iterando no habría servido.
     */
    data class NoConverge(val iteraciones: Int, val maxIteraciones: Int, val detalle: String? = null, val diverge: Boolean = false) : ErrorNumerico() {
        override val mensaje: String
            get() = if (diverge) {
                "El método diverge: se detuvo tras $iteraciones iteraciones" + (detalle?.let { " ($it)" } ?: "") + "."
            } else {
                "El método no converge: se alcanzó el máximo de $maxIteraciones iteraciones sin cumplir la tolerancia" + (detalle?.let { " ($it)" } ?: "") + "."
            }
    }

    /** No hay cambio de signo en el intervalo: no se puede garantizar una raíz. */
    data class SinEncierro(val a: Double, val b: Double, val fa: Double, val fb: Double) : ErrorNumerico() {
        override val mensaje: String
            get() = "No hay cambio de signo en [$a, $b] (f(a) = $fa, f(b) = $fb); no se puede encerrar una raíz."
    }

    /**
     * El método terminó pero el resultado NO pasa la comprobación posterior (SPEC §15): el valor [x] no es una raíz (el residuo
     * [residuo] es grande, o el «cambio de signo» es una discontinuidad). Nunca se presenta como resultado.
     */
    data class RaizNoVerificada(val x: Double, val residuo: Double, val detalle: String) : ErrorNumerico() {
        override val mensaje: String
            get() = "x = $x no es una raíz verificada (|f(x)| = $residuo): $detalle."
    }

    /**
     * La búsqueda de todas las raíces no encontró ninguna. No prueba que no existan: la búsqueda usa una malla de [puntos] puntos
     * y pueden escaparse dos raíces dentro de una misma celda.
     */
    data class SinRaices(val a: Double, val b: Double, val puntos: Int) : ErrorNumerico() {
        override val mensaje: String
            get() = "No se encontró ninguna raíz en [$a, $b] con una malla de $puntos puntos (no prueba que no exista: " +
                "dos raíces dentro de una misma celda de la malla pueden pasar desapercibidas)."
    }

    /** El explorador no halló [que] en [a, b] (una malla no prueba que no existan). */
    data class SinHallazgos(val que: String, val a: Double, val b: Double, val puntos: Int) : ErrorNumerico() {
        override val mensaje: String
            get() = "No se encontró ningún $que en [$a, $b] con una malla de $puntos puntos (no prueba que no exista: " +
                "dos coincidencias dentro de una misma celda de la malla pueden pasar desapercibidas)."
    }

    /** La función no está definida (o no es real) en [x]. */
    data class FuncionNoDefinida(val x: Double?, val detalle: String) : ErrorNumerico() {
        override val mensaje: String
            get() = "La función no está definida" + (x?.let { " en x = $it" } ?: "") + ": $detalle."
    }

    data class MatrizSingular(val detalle: String) : ErrorNumerico() {
        override val mensaje: String get() = "La matriz es singular o está demasiado cerca de serlo ($detalle)."
    }

    data class JacobianoSingular(val detalle: String) : ErrorNumerico() {
        override val mensaje: String get() = "El jacobiano es singular ($detalle); un residuo pequeño no certifica una solución."
    }

    data class NoSPD(val detalle: String) : ErrorNumerico() {
        override val mensaje: String get() = "La matriz no es simétrica definida positiva ($detalle)."
    }

    /** Ruptura numérica del método (división por ~0 en un recurrencia, estancamiento…). */
    data class RupturaMetodo(val detalle: String) : ErrorNumerico() {
        override val mensaje: String get() = "El método se ha roto numéricamente: $detalle."
    }

    /** Los datos del problema son incompatibles (p. ej. Neumann-Neumann sin solución). */
    data class ProblemaIncompatible(val detalle: String) : ErrorNumerico() {
        override val mensaje: String get() = "El problema es incompatible: $detalle."
    }

    /** El objetivo puede mejorar sin límite dentro de la región factible (programación lineal no acotada). */
    data class NoAcotado(val detalle: String) : ErrorNumerico() {
        override val mensaje: String get() = "El problema no está acotado: $detalle."
    }

    /** El problema tiene infinitas soluciones (p. ej. un problema de contorno con Neumann en los dos extremos y q ≡ 0, o un valor propio). */
    data class SinUnicidad(val detalle: String) : ErrorNumerico() {
        override val mensaje: String get() = "El problema no tiene solución única (sin unicidad): $detalle."
    }

    data class ParametroInvalido(val parametro: String, val motivo: String) : ErrorNumerico() {
        override val mensaje: String get() = "Parámetro «$parametro» no válido: $motivo."
    }

    /**
     * Error de SINTAXIS en una expresión. [posicion] es el índice (desde 0) del carácter responsable;
     * el mensaje lo muestra desde 1 ("carácter 5" es el quinto), que es como cuenta una persona.
     */
    data class ExpresionInvalida(val posicion: Int, val detalle: String) : ErrorNumerico() {
        override val mensaje: String get() = "Expresión no válida en el carácter ${posicion + 1}: $detalle."
    }

    /** Error al EVALUAR una expresión correcta (división por cero, fuera del dominio, tamaños incompatibles…). */
    data class EvaluacionFallida(val posicion: Int, val detalle: String) : ErrorNumerico() {
        override val mensaje: String get() = "No se puede calcular (carácter ${posicion + 1}): $detalle."
    }

    /** Variable o función inexistente; [sugerencia] propone un producto si el nombre es de varios conocidos (`xy` → `x*y`). */
    data class NombreNoDefinido(val posicion: Int, val nombre: String, val sugerencia: String?) : ErrorNumerico() {
        override val mensaje: String
            get() = "«$nombre» no está definido (carácter ${posicion + 1})." + (sugerencia?.let { " ¿Quisiste decir $it?" } ?: "")
    }

    /** La definición crearía una dependencia circular; [ruta] es el ciclo, p. ej. `a → b → a`. */
    data class DependenciaCircular(val ruta: List<String>) : ErrorNumerico() {
        override val mensaje: String get() = "Dependencia circular: ${ruta.joinToString(" → ")}."
    }

    data object Cancelado : ErrorNumerico() {
        override val mensaje: String get() = "Cálculo cancelado por el usuario."
    }

    data class LimiteTiempo(val maxMs: Long) : ErrorNumerico() {
        override val mensaje: String get() = "Se superó el límite de tiempo (${maxMs / 1000.0} s)."
    }

    data class LimiteEvaluaciones(val max: Long) : ErrorNumerico() {
        override val mensaje: String get() = "Se superó el límite de $max evaluaciones de la función."
    }

    data class MemoriaInsuficiente(val detalle: String) : ErrorNumerico() {
        override val mensaje: String get() = "No hay memoria suficiente para este cálculo ($detalle)."
    }

    /** Un método produjo un valor no finito: no se presenta como resultado. */
    data class ResultadoNoFinito(val descripcion: String) : ErrorNumerico() {
        override val mensaje: String get() = "El cálculo produjo un valor no finito ($descripcion); no se presenta como resultado."
    }

    /** Fallo inesperado (un defecto del programa, no del problema). Conserva la causa para el registro. */
    class ErrorInterno(val detalle: String, val causa: Throwable?) : ErrorNumerico() {
        override val mensaje: String get() = "Error interno: $detalle."
    }
}
