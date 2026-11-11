package es.rafael.calcnumerica.core.teaching

import es.rafael.calcnumerica.core.common.MetodoId
import kotlin.math.abs
import kotlin.math.max

/** La dificultad de una práctica: cambia los datos (tamaño, número de pasos, funciones) y la precisión que se pide. */
enum class Dificultad(val nombre: String) { FACIL("fácil"), MEDIA("media"), DIFICIL("difícil") }

/** Los temas de las prácticas (SPEC §15): uno por área numérica. */
enum class Tema(val nombre: String) {
    RAICES("Raíces"),
    DERIVADAS("Derivación numérica"),
    INTEGRALES("Integración"),
    SISTEMAS("Sistemas lineales"),
    EDO("EDO de valor inicial"),
    INTERPOLACION("Interpolación"),
    OPTIMIZACION("Optimización"),
    MATRICES("Matrices"),
}

/**
 * Una pregunta con respuesta numérica: la [solucion] (la calcula el propio motor) y cuánto se admite de diferencia: la respuesta vale si
 * |r − s| ≤ máx([tolAbs], [tolRel]·|s|).
 */
class Pregunta(val texto: String, val solucion: Double, val tolAbs: Double, val tolRel: Double) {
    fun admite(r: Double): Boolean = r.isFinite() && abs(r - solucion) <= max(tolAbs, tolRel * abs(solucion))
}

/** Un ejercicio: su [enunciado] (con los datos), las [preguntas] y las [pistas], de la más general a la más concreta. */
class Ejercicio(
    val tema: Tema,
    val metodo: MetodoId,
    val titulo: String,
    val enunciado: String,
    val preguntas: List<Pregunta>,
    val pistas: List<String>,
)

/**
 * Una práctica generada con [semilla]: la misma semilla, [dificultad], [temas] y número de ejercicios dan SIEMPRE los mismos enunciados (también
 * en el móvil: el generador es `common.Rng`, SplitMix64, y los datos son enteros o racionales).
 */
class Practica(val semilla: Long, val dificultad: Dificultad, val temas: List<Tema>, val ejercicios: List<Ejercicio>) {
    /** Lo que identifica a la práctica para guardar el progreso. */
    val clave: String get() = "v1|$semilla|${dificultad.name}|${temas.joinToString(",") { it.name }}|${ejercicios.size}"

    val numPreguntas: Int get() = ejercicios.sumOf { it.preguntas.size }
}
