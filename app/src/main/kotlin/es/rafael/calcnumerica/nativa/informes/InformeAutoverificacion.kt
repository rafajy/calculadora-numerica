package es.rafael.calcnumerica.nativa.informes

import es.rafael.calcnumerica.core.formato.formatearRaiz
import androidx.annotation.StringRes
import es.rafael.calcnumerica.core.common.AreaReferencia
import es.rafael.calcnumerica.core.common.InformeBateria
import es.rafael.calcnumerica.core.common.ResultadoCaso
import es.rafael.calcnumerica.core.common.ToleranciaCaso
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.ui.nombreRes
import es.rafael.calcnumerica.nativa.ui.conSeparador

/** Textos de la autoverificación (fase 21E) compartidos por la pantalla y el PDF. */
object TextosAutoverificacion {
    @StringRes
    fun area(a: AreaReferencia): Int = when (a) {
        AreaReferencia.FUNCIONES -> R.string.av_area_funciones
        AreaReferencia.EXACTOS -> R.string.av_area_exactos
        AreaReferencia.INTEGRALES -> R.string.av_area_integrales
        AreaReferencia.IMPROPIAS -> R.string.av_area_impropias
        AreaReferencia.DERIVADAS -> R.string.av_area_derivadas
        AreaReferencia.RAICES -> R.string.av_area_raices
        AreaReferencia.ALGEBRA -> R.string.av_area_algebra
        AreaReferencia.SUMAS -> R.string.av_area_sumas
        AreaReferencia.FICHAS -> R.string.av_area_fichas
    }

    /** El caso como se lee: la expresión, o el nombre del método en el caso de una ficha. */
    fun caso(r: ResultadoCaso, t: TextosInforme): String =
        if (r.caso.area == AreaReferencia.FICHAS) MetodoId.entries.firstOrNull { it.name == r.caso.descripcion }?.let { t.texto(it.nombreRes()) } ?: r.caso.descripcion
        else r.caso.descripcion

    fun numeros(v: List<Double>): String = v.joinToString(", ") { it.toString() }

    /** Resumen de una línea: «Correctas en este móvil: N de N» o el de una cancelada. */
    fun resumen(i: InformeBateria, t: TextosInforme): String =
        if (i.cancelada) t.texto(R.string.av_resumen_cancelada, i.correctas, i.resultados.size, i.total)
        else t.texto(R.string.av_resumen, i.correctas, i.total)

    /** (área, correctas, comprobadas), en el orden de [AreaReferencia]. */
    fun porAreas(i: InformeBateria): List<Triple<AreaReferencia, Int, Int>> =
        i.resultados.groupBy { it.caso.area }.entries.sortedBy { it.key }.map { (a, l) -> Triple(a, l.count { it.correcto }, l.size) }

    /** Las líneas de detalle de una discrepancia: lo obtenido o el error, la referencia, la distancia y la tolerancia. */
    fun detalle(r: ResultadoCaso, t: TextosInforme): List<String> = buildList {
        val obtenido = r.obtenido
        if (obtenido != null) add(t.texto(R.string.av_obtenido, numeros(obtenido)))
        r.error?.let { add(t.texto(R.string.av_error, it)) }
        add(t.texto(R.string.av_referencia, numeros(r.caso.esperado)))
        r.ulps?.let { add(t.texto(R.string.av_ulps, it)) }
        r.errorRelativo?.let { add(t.texto(R.string.av_error_relativo, "%.3g".formatearRaiz(it))) }
        add(
            when (val tol = r.caso.tolerancia) {
                is ToleranciaCaso.Ulps -> t.texto(R.string.av_tolerancia_ulps, tol.n)
                is ToleranciaCaso.Relativa -> t.texto(R.string.av_tolerancia_relativa, tol.r.toString())
            },
        )
    }
}

/** El PDF de la autoverificación: el móvil, el resumen, la tabla por áreas y las discrepancias (o que no las hay). */
object InformeAutoverificacion {
    fun modelo(i: InformeBateria, movil: String, t: TextosInforme, fecha: String): ModeloInforme {
        val bloques = ArrayList<BloqueInforme>()
        bloques.add(BloqueInforme.Parrafo(movil))
        bloques.add(BloqueInforme.Parrafo(TextosAutoverificacion.resumen(i, t)))
        bloques.add(BloqueInforme.Parrafo(t.texto(R.string.av_tiempo, "%.1f".formatearRaiz(i.duracionMs / 1000.0).conSeparador()), EstiloTexto.PEQUENO))
        bloques.add(BloqueInforme.Seccion(t.texto(R.string.av_por_areas)))
        bloques.add(BloqueInforme.Datos(TextosAutoverificacion.porAreas(i).map { (a, bien, n) -> t.texto(TextosAutoverificacion.area(a)) to "$bien / $n" }))
        val malos = i.discrepancias
        if (malos.isEmpty()) {
            if (!i.cancelada) bloques.add(BloqueInforme.Parrafo(t.texto(R.string.av_todo_bien)))
        } else {
            bloques.add(BloqueInforme.Seccion(t.texto(R.string.av_discrepancias)))
            bloques.add(
                BloqueInforme.Tabla(
                    listOf(t.texto(R.string.av_col_area), t.texto(R.string.av_col_caso), t.texto(R.string.av_col_obtenido), t.texto(R.string.av_col_referencia), t.texto(R.string.av_col_ulps)),
                    malos.map { r ->
                        listOf(
                            t.texto(TextosAutoverificacion.area(r.caso.area)),
                            TextosAutoverificacion.caso(r, t),
                            r.obtenido?.let(TextosAutoverificacion::numeros) ?: (r.error ?: ""),
                            TextosAutoverificacion.numeros(r.caso.esperado),
                            r.ulps?.toString() ?: "",
                        )
                    },
                ),
            )
        }
        return ModeloInforme(
            t.texto(R.string.av_informe_titulo), fecha, t.texto(R.string.inf_pie, fecha), bloques,
            paginaDe = { a, b -> t.texto(R.string.inf_pagina, a, b) },
            continua = { if (it.isEmpty()) t.texto(R.string.inf_continua_sin_titulo) else t.texto(R.string.inf_continua, it) },
            columnasDe = { a, b, n -> t.texto(R.string.inf_columnas, a, b, n) },
        )
    }
}
