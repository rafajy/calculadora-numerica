package es.rafael.calcnumerica.core.common

/** De dónde sale la estimación del error (SPEC §1: valor, error estimado, residuo, iteraciones, criterio). */
enum class OrigenError {
    DIFERENCIA_ENTRE_MALLAS,
    DIFERENCIA_ENTRE_METODOS,
    EMBEBIDO,
    PASO_SUCESIVO,
    COTA_ENCIERRO,
    COTA_TEORICA,

    /** Error estándar de un ajuste por mínimos cuadrados (derivación de datos, regresión). */
    ERROR_ESTANDAR,

    /** Semiancho del intervalo de confianza del 95 % de una media muestral: 1,96·σ/√N (Monte Carlo, fase 19F). */
    INTERVALO_CONFIANZA,

    /** El doble de la diferencia entre la estimación con N puntos y con N/2 (Monte Carlo cuasialeatorio de Halton, fase 19F). */
    DIFERENCIA_ENTRE_MUESTRAS,
}

/** Error absoluto y/o relativo estimado. `null` significa "no disponible"; nunca NaN. */
data class ErrorEstimado(val absoluto: Double?, val relativo: Double?, val origen: OrigenError) {
    init {
        require(absoluto != null || relativo != null) { "Hace falta al menos una estimación (absoluta o relativa)" }
        require(absoluto == null || (absoluto.isFinite() && absoluto >= 0.0)) { "Error absoluto no válido: $absoluto" }
        require(relativo == null || (relativo.isFinite() && relativo >= 0.0)) { "Error relativo no válido: $relativo" }
    }
}

/**
 * Residuo del problema original (no del método): `‖F(x)‖`, `‖Ax−b‖`… junto con la [escala] con la que
 * hay que compararlo (p. ej. `‖b‖`), para que la valoración no dependa de las unidades.
 */
data class Residuo(val norma: Double, val escala: Double, val definicion: String) {
    init {
        require(norma.isFinite() && norma >= 0.0) { "Norma del residuo no válida: $norma" }
        require(escala.isFinite() && escala >= 0.0) { "Escala del residuo no válida: $escala" }
    }

    /** `norma / escala`, o `null` si la escala es 0 (residuo relativo no definido). */
    val relativo: Double? get() = if (escala > 0.0) norma / escala else null
}

/** Por qué se detuvo el método. Solo los criterios de éxito pueden acompañar a un [Resultado.Exito]. */
sealed interface CriterioParada {
    val descripcion: String

    data class ToleranciaAbsoluta(val tol: Double) : CriterioParada {
        override val descripcion get() = "Tolerancia absoluta $tol"
    }

    data class ToleranciaRelativa(val tol: Double) : CriterioParada {
        override val descripcion get() = "Tolerancia relativa $tol"
    }

    data class ToleranciaCombinada(val tolAbs: Double, val tolRel: Double) : CriterioParada {
        override val descripcion get() = "Tolerancia combinada (abs $tolAbs, rel $tolRel)"
    }

    data class ResiduoPequeno(val umbral: Double) : CriterioParada {
        override val descripcion get() = "Residuo por debajo de $umbral"
    }

    /** El resultado es exacto en aritmética de doble precisión (p. ej. f(x) = 0 exactamente). */
    data object Exacto : CriterioParada {
        override val descripcion get() = "Solución exacta en doble precisión"
    }

    /** El encierro se redujo a dos números consecutivos: no se puede ganar más precisión. */
    data object PrecisionMaquina : CriterioParada {
        override val descripcion get() = "Precisión de máquina alcanzada"
    }

    /** Reglas con número de pasos prefijado (no iterativas). */
    data class PasosFijos(val pasos: Long) : CriterioParada {
        override val descripcion get() = "Número de pasos prefijado ($pasos)"
    }

    /** Métodos directos (LU, QR…): no hay criterio de parada. */
    data object MetodoDirecto : CriterioParada {
        override val descripcion get() = "Método directo"
    }

    /**
     * Se agotó el máximo de iteraciones. NO es un criterio de éxito: [Resultado.exito] lo convierte
     * en un [Resultado.Fallo] con [ErrorNumerico.NoConverge].
     */
    data class MaxIteraciones(val maximo: Int) : CriterioParada {
        override val descripcion get() = "Máximo de $maximo iteraciones alcanzado"
    }
}

enum class CodigoAviso {
    GENERAL,
    DESBORDAMIENTO,
    PRECISION_LIMITADA,
    MATRIZ_MAL_CONDICIONADA,
    RAIZ_MULTIPLE_SOSPECHADA,
    MINIMO_LOCAL_CANDIDATO,
    JACOBIANO_SINGULAR,
    RIGIDEZ,

    /** La solución propuesta incumple alguna restricción de un problema de optimización. */
    RESTRICCIONES_INCUMPLIDAS,

    /** Fase 21A: una igualdad entre números que solo difieren por el redondeo de la coma flotante (`0.1 + 0.2 == 0.3`). */
    COMA_FLOTANTE,
}

/** Advertencia que acompaña a un resultado (o a un fallo). El texto va en español. */
data class Aviso(val codigo: CodigoAviso, val mensaje: String)

/** Resultado de la comprobación posterior automática (reevaluar residuo, otro paso, otra cuadratura…). */
data class Comprobacion(val metodo: String, val superada: Boolean, val discrepancia: Double)

/** Tabla de iteraciones o de laboratorio: una fila por iteración. */
class Traza(val columnas: List<String>, val filas: List<DoubleArray>) {
    init {
        filas.forEachIndexed { i, f ->
            require(f.size == columnas.size) { "La fila $i de la traza tiene ${f.size} valores y hay ${columnas.size} columnas" }
        }
    }

    override fun toString() = "Traza(${columnas.joinToString()}; ${filas.size} filas)"
}

/**
 * Formato común de resultados de TODOS los módulos (CLAUDE.md). Se construye SOLO con [exito] y [fallo]:
 *
 * - Un [Exito] garantiza un valor sin NaN, un criterio de éxito cumplido y contadores válidos.
 * - Un resultado no convergido es un [Fallo]; su [Fallo.mejorParcial] se muestra como "no convergido",
 *   nunca como resultado.
 */
sealed interface Resultado<out V : ConSalidas> {
    val iteraciones: Int
    val evaluaciones: Long
    val avisos: List<Aviso>
    val traza: Traza?

    class Exito<out V : ConSalidas> internal constructor(
        val valor: V,
        val errorEstimado: ErrorEstimado?,
        val residuo: Residuo?,
        override val iteraciones: Int,
        override val evaluaciones: Long,
        val criterioParada: CriterioParada,
        override val avisos: List<Aviso>,
        val comprobacion: Comprobacion?,
        override val traza: Traza?,
        val metodo: MetodoId,
    ) : Resultado<V> {
        override fun toString() = "Exito(valor=$valor, método=$metodo, iteraciones=$iteraciones, criterio=${criterioParada.descripcion})"
    }

    class Fallo internal constructor(
        val error: ErrorNumerico,
        val mejorParcial: Valor?,
        override val iteraciones: Int,
        override val evaluaciones: Long,
        override val avisos: List<Aviso>,
        override val traza: Traza?,
    ) : Resultado<Nothing> {
        override fun toString() = "Fallo(${error.mensaje})"
    }

    /** El mismo resultado con [aviso] añadido al final (auditoría 2026-11-29: avisos que añade quien llama, sin rehacer el cálculo). */
    fun conAviso(aviso: Aviso): Resultado<V> = when (this) {
        is Exito -> Exito(valor, errorEstimado, residuo, iteraciones, evaluaciones, criterioParada, avisos + aviso, comprobacion, traza, metodo)
        is Fallo -> Fallo(error, mejorParcial, iteraciones, evaluaciones, avisos + aviso, traza)
    }

    companion object {
        /**
         * Construye un éxito. Devuelve [Fallo] (en lugar de un resultado engañoso) si:
         * - el valor contiene NaN, o infinitos sin un aviso [CodigoAviso.DESBORDAMIENTO] explícito;
         * - el criterio es [CriterioParada.MaxIteraciones].
         *
         * @throws IllegalArgumentException si los contadores son negativos (error de programación).
         */
        fun <V : ConSalidas> exito(
            valor: V,
            criterioParada: CriterioParada,
            metodo: MetodoId,
            errorEstimado: ErrorEstimado? = null,
            residuo: Residuo? = null,
            iteraciones: Int = 0,
            evaluaciones: Long = 0L,
            avisos: List<Aviso> = emptyList(),
            comprobacion: Comprobacion? = null,
            traza: Traza? = null,
        ): Resultado<V> {
            require(iteraciones >= 0) { "iteraciones negativas: $iteraciones" }
            require(evaluaciones >= 0L) { "evaluaciones negativas: $evaluaciones" }
            val salidas = valor.salidas()
            salidas.firstOrNull { it.valor.tieneNaN() }?.let {
                return fallo(ErrorNumerico.ResultadoNoFinito("NaN en «${it.nombre}»"), null, iteraciones, evaluaciones, avisos, traza)
            }
            val desbordamientoAvisado = avisos.any { it.codigo == CodigoAviso.DESBORDAMIENTO }
            salidas.firstOrNull { !it.valor.esFinito() }?.let {
                if (!desbordamientoAvisado) {
                    return fallo(
                        ErrorNumerico.ResultadoNoFinito("infinito en «${it.nombre}» sin aviso de desbordamiento"),
                        null, iteraciones, evaluaciones, avisos, traza,
                    )
                }
            }
            if (criterioParada is CriterioParada.MaxIteraciones) {
                return fallo(
                    ErrorNumerico.NoConverge(iteraciones, criterioParada.maximo),
                    salidas.first().valor, iteraciones, evaluaciones, avisos, traza,
                )
            }
            return Exito(valor, errorEstimado, residuo, iteraciones, evaluaciones, criterioParada, avisos, comprobacion, traza, metodo)
        }

        /**
         * Construye un fallo. Un [mejorParcial] con valores no finitos se descarta (nunca se muestra un NaN).
         *
         * @throws IllegalArgumentException si los contadores son negativos (error de programación).
         */
        fun fallo(
            error: ErrorNumerico,
            mejorParcial: Valor? = null,
            iteraciones: Int = 0,
            evaluaciones: Long = 0L,
            avisos: List<Aviso> = emptyList(),
            traza: Traza? = null,
        ): Fallo {
            require(iteraciones >= 0) { "iteraciones negativas: $iteraciones" }
            require(evaluaciones >= 0L) { "evaluaciones negativas: $evaluaciones" }
            return Fallo(error, mejorParcial?.takeIf { it.esFinito() }, iteraciones, evaluaciones, avisos, traza)
        }
    }
}

/** Fase 21A: el mismo resultado con [extra] añadidos a sus avisos. */
fun <V : ConSalidas> Resultado<V>.conAvisos(extra: List<Aviso>): Resultado<V> = if (extra.isEmpty()) this else when (this) {
    is Resultado.Exito -> Resultado.Exito(valor, errorEstimado, residuo, iteraciones, evaluaciones, criterioParada, avisos + extra, comprobacion, traza, metodo)
    is Resultado.Fallo -> Resultado.Fallo(error, mejorParcial, iteraciones, evaluaciones, avisos + extra, traza)
}
