package es.rafael.calcnumerica.nativa.informes

import es.rafael.calcnumerica.core.formato.formatearRaiz
import es.rafael.calcnumerica.core.notebook.EstadoCelda
import es.rafael.calcnumerica.core.notebook.TipoCelda
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.ui.cuaderno.CeldaVista
import es.rafael.calcnumerica.nativa.ui.comoTextoResumido

/**
 * El PDF del cuaderno (fase 27I): todas las celdas en su orden, cada una con su texto y lo que muestra (valor, función, error o la gráfica,
 * VECTORIAL con el renderizador de siempre); las notas como párrafos.
 */
object InformeCuaderno {
    fun modelo(celdas: List<CeldaVista>, t: TextosInforme, fecha: String): ModeloInforme {
        val bloques = ArrayList<BloqueInforme>()
        for ((k, c) in celdas.withIndex()) {
            if (c.tipo == TipoCelda.NOTA) {
                if (c.texto.isNotBlank()) bloques.add(BloqueInforme.Parrafo(c.texto))
                continue
            }
            bloques.add(BloqueInforme.Parrafo(t.texto(R.string.cu_informe_celda, k + 1, c.texto.ifBlank { "—" }), EstiloTexto.NUMERICO))
            when (val e = c.estado) {
                is EstadoCelda.Calculada -> bloques.add(BloqueInforme.Parrafo(e.nombre?.let { t.texto(R.string.cu_resultado_nombre, it, e.valor.comoTextoResumido()) } ?: t.texto(R.string.cu_resultado, e.valor.comoTextoResumido()), EstiloTexto.NUMERICO))
                is EstadoCelda.Metodo -> bloques.add(BloqueInforme.Parrafo(texto(e, t), EstiloTexto.NUMERICO))
                is EstadoCelda.Funcion -> bloques.add(BloqueInforme.Parrafo(t.texto(R.string.cu_funcion, e.firma)))
                is EstadoCelda.Grafica -> bloques.add(BloqueInforme.Grafico(e.escena, e.expresiones.joinToString("; ")))
                is EstadoCelda.Fallida -> bloques.add(BloqueInforme.Parrafo(e.error.mensaje, EstiloTexto.AVISO))
                else -> {}
            }
        }
        if (bloques.isEmpty()) bloques.add(BloqueInforme.Parrafo(t.texto(R.string.cu_informe_vacio)))
        return ModeloInforme(
            t.texto(R.string.cu_informe_titulo), fecha, t.texto(R.string.inf_pie, fecha), bloques,
            paginaDe = { a, b -> t.texto(R.string.inf_pagina, a, b) },
            continua = { if (it.isEmpty()) t.texto(R.string.inf_continua_sin_titulo) else t.texto(R.string.inf_continua, it) },
            columnasDe = { a, b, n -> t.texto(R.string.inf_columnas, a, b, n) },
        )
    }

    fun texto(e: EstadoCelda.Metodo, t: TextosInforme): String {
        val v = es.rafael.calcnumerica.core.common.Valor.Escalar(e.valor).comoTextoResumido()
        val base = e.nombre?.let { t.texto(R.string.cu_resultado_nombre, it, v) } ?: t.texto(R.string.cu_resultado, v)
        return e.errorEstimado?.let { base + t.texto(R.string.cu_error_estimado, "%.2g".formatearRaiz(it).replace('.', ',')) } ?: base
    }
}
