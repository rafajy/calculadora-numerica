package es.rafael.calcnumerica.core.testutil

import es.rafael.calcnumerica.core.teaching.Dificultad
import es.rafael.calcnumerica.core.teaching.GeneradorPracticas
import es.rafael.calcnumerica.core.teaching.Practica
import es.rafael.calcnumerica.core.teaching.Tema

/**
 * La huella de una práctica: todo su texto (títulos, enunciados, preguntas y pistas) y las soluciones redondeadas a 9 cifras. La misma semilla
 * debe dar exactamente la misma huella en la JVM y en ART (PLAN 14B); la de referencia está en `resources/practicas/huella_2026.txt`.
 */
object HuellaPractica {
    /** La práctica de referencia: todos los temas, las tres dificultades, semilla 2026, ocho ejercicios. */
    fun referencia(): List<Practica> = Dificultad.entries.map { GeneradorPracticas.generar(2026, it, Tema.entries, 8) }

    fun de(practicas: List<Practica>): String = buildString {
        for (p in practicas) {
            append("## ${p.clave}\n")
            for (e in p.ejercicios) {
                append("# ${e.tema} ${e.metodo} ${e.titulo}\n${e.enunciado}\n")
                for (q in e.preguntas) append("? ${q.texto} = ${"%.9g".format(java.util.Locale.ROOT, q.solucion)}\n")
                for (h in e.pistas) append("· $h\n")
            }
        }
    }

    fun guardada(): String = HuellaPractica::class.java.getResourceAsStream("/practicas/huella_2026.txt")!!.bufferedReader(Charsets.UTF_8).use { it.readText() }
}
