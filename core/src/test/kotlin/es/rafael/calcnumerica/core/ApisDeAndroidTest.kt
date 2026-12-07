package es.rafael.calcnumerica.core

import java.lang.Math
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Riesgo R3 de PLAN.md: `:core` se ejecuta en Android API 24 (minSdk). El compilador ya limita la API de
 * Java a la versión 8 (`-Xjdk-release=8`), pero hay APIs de Java 8 que Android no tiene hasta más tarde
 * (java.time y java.nio.file desde API 26, java.util.Base64 y String.join desde API 26). Esta prueba
 * las prohíbe en el código de producción de `:core`.
 */
class ApisDeAndroidTest {
    private val prohibidas = listOf(
        "java.time" to "API 26",
        "java.nio.file" to "API 26",
        "java.util.Base64" to "API 26",
        "String.join(" to "API 26",
        "Math.fma(" to "Java 9 / API 30",
        "kotlin.time.Clock" to "usa Reloj (inyectable) en su lugar",
        // fase 21C: aritmética de 64 bits sin signo y BigInteger de Java 9
        "Math.multiplyHigh(" to "Java 9 / API 31",
        "compareUnsigned(" to "API 26",
        "divideUnsigned(" to "API 26",
        "remainderUnsigned(" to "API 26",
        "BigInteger.TWO" to "Java 9",
        "parseUnsignedLong(" to "API 26",
    )

    @Test
    fun `el codigo de core no usa APIs ausentes en Android API 24`() {
        val fuentes = File("src/main/kotlin").walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
        assertTrue(fuentes.isNotEmpty(), "no se encuentran las fuentes de :core (¿directorio de trabajo?)")
        val culpables = fuentes.flatMap { f ->
            f.readLines().withIndex().flatMap { (i, linea) ->
                val codigo = linea.substringBefore("//")
                prohibidas.filter { (api, _) -> api in codigo }.map { (api, motivo) -> "${f.name}:${i + 1} usa $api ($motivo)" }
            }
        }
        assertTrue(culpables.isEmpty(), "APIs no disponibles en minSdk 24:\n" + culpables.joinToString("\n"))
    }
}
