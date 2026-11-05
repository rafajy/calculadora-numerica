package es.rafael.calcnumerica.core.common

/** Niveles de uso (SPEC §2). El orden de declaración es el de complejidad creciente. */
enum class Nivel { SIMPLE, INTERMEDIO, AVANZADO }

/** Un paquete de algoritmos de `:core` (CLAUDE.md). */
enum class Area { COMUN, EXPR, ROOTS, DERIV, QUAD, MULTI, LINALG, SPARSE, NONLINEAR, OPT, INTERP, ODE, BVP, UNITS }

/** Parámetros que un formulario puede habilitar o deshabilitar según el método (SPEC §6). */
enum class ParametroId { TOLERANCIA_ABSOLUTA, TOLERANCIA_RELATIVA, MAX_ITERACIONES, NUM_TERMINOS }

/**
 * Identificador y descriptor de cada método numérico. Lo consumen los formularios (qué parámetros
 * habilitar), el catálogo y los niveles, la comparación y las fichas docentes.
 *
 * Cada fase añade sus entradas aquí. El nombre visible de cada método vive en `strings.xml` con la
 * clave [claveRecurso]; una prueba de `:app` exige que exista.
 */
enum class MetodoId(
    val area: Area,
    val nivelMinimo: Nivel,
    val parametros: Set<ParametroId> = emptySet(),
) {
    /** Suma compensada de Neumaier: módulo de ejemplo de la fase 0 (serie de Basilea). */
    SUMA_COMPENSADA(Area.COMUN, Nivel.AVANZADO, setOf(ParametroId.NUM_TERMINOS)),

    /** Intérprete de expresiones de la calculadora (analizador + evaluador sobre el AST propio). */
    EVALUAR_EXPRESION(Area.EXPR, Nivel.SIMPLE),
    ;

    /** Clave del recurso de texto con el nombre del método: `metodo_<id en minúsculas>`. */
    val claveRecurso: String get() = "metodo_" + name.lowercase()
}
