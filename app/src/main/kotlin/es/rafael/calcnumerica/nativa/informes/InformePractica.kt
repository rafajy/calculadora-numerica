package es.rafael.calcnumerica.nativa.informes

import es.rafael.calcnumerica.core.teaching.Practica
import es.rafael.calcnumerica.core.teaching.Pregunta
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.ui.aTexto
import kotlin.math.log10
import kotlin.math.roundToInt

/**
 * El PDF de una práctica (SPEC §15, «PDF con/sin soluciones»): título con la semilla, la dificultad y los temas (con eso se vuelve a generar la
 * misma práctica), y cada ejercicio con su enunciado y sus preguntas. Sin soluciones, cada pregunta tiene un hueco para la respuesta; con
 * soluciones, el valor (con todas sus cifras), lo que se admite como correcto y las pistas.
 */
object InformePractica {
    /** «6 cifras significativas» (error relativo 10⁻⁶) o «error ≤ 10⁻⁹» si la pregunta solo tiene tolerancia absoluta que importe. */
    internal fun tolerancia(q: Pregunta, t: TextosInforme): String {
        val cifras = (-log10(q.tolRel)).roundToInt()
        return t.texto(R.string.pr_tolerancia_cifras, cifras)
    }

    fun modelo(p: Practica, conSoluciones: Boolean, t: TextosInforme, fecha: String): ModeloInforme {
        val bloques = ArrayList<BloqueInforme>()
        bloques.add(BloqueInforme.Parrafo(t.texto(R.string.pr_pdf_instrucciones), EstiloTexto.PEQUENO))
        for ((i, e) in p.ejercicios.withIndex()) {
            bloques.add(BloqueInforme.Seccion(t.texto(R.string.pr_ejercicio_titulo, i + 1, e.titulo)))
            bloques.add(BloqueInforme.Parrafo(e.enunciado))
            val filas = e.preguntas.map { q ->
                q.texto to if (conSoluciones) t.texto(R.string.pr_pdf_solucion, q.solucion.aTexto(), tolerancia(q, t)) else "______________________"
            }
            bloques.add(BloqueInforme.Datos(filas))
            if (conSoluciones && e.pistas.isNotEmpty()) {
                bloques.add(BloqueInforme.Parrafo(t.texto(R.string.pr_pistas), EstiloTexto.PEQUENO))
                for (h in e.pistas) bloques.add(BloqueInforme.Parrafo("• $h", EstiloTexto.PEQUENO))
            }
        }
        val titulo = t.texto(if (conSoluciones) R.string.pr_pdf_titulo_soluciones else R.string.pr_pdf_titulo)
        val subtitulo = t.texto(R.string.pr_pdf_subtitulo, p.semilla, p.dificultad.nombre, p.temas.joinToString(", ") { it.nombre }, p.ejercicios.size)
        return ModeloInforme(
            titulo, subtitulo, t.texto(R.string.inf_pie, fecha), bloques,
            paginaDe = { i, n -> t.texto(R.string.inf_pagina, i, n) },
            continua = { if (it.isEmpty()) t.texto(R.string.inf_continua_sin_titulo) else t.texto(R.string.inf_continua, it) },
            columnasDe = { a, b, n -> t.texto(R.string.inf_columnas, a, b, n) },
        )
    }
}
