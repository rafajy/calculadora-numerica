package es.rafael.calcnumerica.core.expr

import java.lang.Math

/** Unidad de los ángulos de `sin`, `cos`, `tan`, `asin`, `acos`, `atan`, `atan2` y `arg` (SPEC §3). */
enum class ModoAngulo { RADIANES, GRADOS }

/**
 * Cómo se evalúa una sentencia: el modo de ángulo vigente y si se crean etiquetas exactas.
 * Con [exactos] = false (el compilador de funciones reales) no nace ninguna etiqueta: IEEE puro.
 */
internal class Ajustes(val modoAngulo: ModoAngulo, val exactos: Boolean = true)

internal const val GRADOS_POR_RADIAN = 180.0 / Math.PI
internal const val RADIANES_POR_GRADO = Math.PI / 180.0
