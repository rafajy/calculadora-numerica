package es.rafael.calcnumerica.nativa.informes

import es.rafael.calcnumerica.core.linalg.MatrizRacional
import es.rafael.calcnumerica.core.linalg.Reduccion
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.ui.exacta.InterpreteExacta

/** El PDF de Gauss–Jordan paso a paso (fase 21H): la matriz de partida y, por cada operación elemental, la matriz que deja. */
object InformeExacta {
    private fun tabla(m: MatrizRacional, titulo: String): BloqueInforme.Tabla =
        BloqueInforme.Tabla((1..m.columnas).map { "c$it" }, (0 until m.filas).map { i -> m.fila(i).map(InterpreteExacta::numero) }, titulo)

    fun modelo(r: Reduccion, resumen: List<String>, t: TextosInforme, fecha: String): ModeloInforme {
        val bloques = ArrayList<BloqueInforme>()
        bloques.add(BloqueInforme.Seccion(t.texto(R.string.ex_informe_resultado)))
        for (linea in resumen) bloques.add(BloqueInforme.Parrafo(linea, EstiloTexto.NUMERICO))
        bloques.add(BloqueInforme.Seccion(t.texto(R.string.ex_informe_pasos)))
        bloques.add(tabla(r.original, t.texto(R.string.ex_paso_inicial)))
        for ((k, p) in r.pasos.withIndex()) bloques.add(tabla(p.matriz, t.texto(R.string.ex_paso_n, k + 1, InterpreteExacta.texto(p.operacion))))
        return ModeloInforme(
            t.texto(R.string.ex_informe_titulo), fecha, t.texto(R.string.inf_pie, fecha), bloques,
            paginaDe = { a, b -> t.texto(R.string.inf_pagina, a, b) },
            continua = { if (it.isEmpty()) t.texto(R.string.inf_continua_sin_titulo) else t.texto(R.string.inf_continua, it) },
            columnasDe = { a, b, n -> t.texto(R.string.inf_columnas, a, b, n) },
        )
    }
}
