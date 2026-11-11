package es.rafael.calcnumerica.nativa.datos

import es.rafael.calcnumerica.core.common.Nivel
import es.rafael.calcnumerica.core.expr.ModoAngulo

/** Un proyecto (SPEC §3): [id] es el de la base de datos; cada proyecto tiene sus variables, funciones y recientes, su unidad de ángulo y su [nivel] de uso (SPEC §2). */
data class Proyecto(val id: Long, val nombre: String, val modoAngulo: ModoAngulo = ModoAngulo.RADIANES, val nivel: Nivel = Nivel.SIMPLE)

/** Reglas de los nombres de proyecto: sin espacios sobrantes, de 1 a [MAX] caracteres y sin caracteres de control. */
object NombresProyecto {
    const val MAX = 60

    /** Por qué [nombre] no vale (en español), o `null` si vale. */
    fun motivoInvalido(nombre: String): String? {
        val t = nombre.trim()
        return when {
            t.isEmpty() -> "el nombre del proyecto no puede estar vacío"
            t.length > MAX -> "el nombre del proyecto no puede tener más de $MAX caracteres"
            t.any { it.isISOControl() } -> "el nombre del proyecto tiene caracteres no válidos"
            else -> null
        }
    }

    /** [base] si está libre; si no, `base (2)`, `base (3)`… (sin distinguir mayúsculas). */
    fun libre(base: String, existentes: Collection<String>): String {
        val usados = existentes.map { it.trim().lowercase() }.toSet()
        val limpio = base.trim().take(MAX - 5).trim()
        if (limpio.lowercase() !in usados) return limpio
        var k = 2
        while ("$limpio ($k)".lowercase() in usados) k++
        return "$limpio ($k)"
    }
}
