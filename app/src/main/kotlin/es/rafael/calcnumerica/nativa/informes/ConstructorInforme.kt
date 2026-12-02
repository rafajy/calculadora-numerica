package es.rafael.calcnumerica.nativa.informes

import android.content.res.Resources
import androidx.annotation.StringRes
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.plot.PlotScene
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.ui.aTexto
import es.rafael.calcnumerica.nativa.ui.comoTexto
import es.rafael.calcnumerica.nativa.ui.componentes.cifras
import es.rafael.calcnumerica.nativa.ui.componentes.textoRes
import es.rafael.calcnumerica.nativa.ui.conDecimales
import es.rafael.calcnumerica.nativa.ui.exactoComoTexto
import es.rafael.calcnumerica.nativa.ui.nombreRes
import es.rafael.calcnumerica.nativa.ui.delMotor

/** De dónde salen los textos del informe: `strings.xml` en la app ([deRecursos]) o uno falso en las pruebas. */
fun interface TextosInforme {
    fun texto(@StringRes id: Int, vararg args: Any): String

    companion object {
        fun deRecursos(res: Resources) = TextosInforme { id, args -> if (args.isEmpty()) res.getString(id) else res.getString(id, *args) }
    }
}

/**
 * Lo que un módulo añade al informe además del resultado: su nombre ([modulo], el título), los datos con que se calculó ([entradas]:
 * nombre del campo y lo escrito; los vacíos no salen), sus gráficas ([graficos], con su título) y notas sueltas ([notas], p. ej. el orden
 * de convergencia observado). Las entradas son las del CÁLCULO, no las que haya ahora en el formulario.
 */
class DatosInforme(
    @param:StringRes val modulo: Int,
    val entradas: List<Pair<Int, String>> = emptyList(),
    val graficos: List<Pair<Int, PlotScene>> = emptyList(),
    val notas: List<String> = emptyList(),
    /** Fase 19C: el título de la tabla de la traza si no es de iteraciones («Tabla» en la tabla de valores). */
    @param:StringRes val tituloTraza: Int? = null,
    /** Fase 19C: `false` si la traza ya es el resultado (la tabla de valores): no se repiten las salidas guardables. */
    val conSalidas: Boolean = true,
)

/**
 * Arma el [ModeloInforme] de cualquier resultado (SPEC §15, «informes PDF offline»): datos del problema, resultado (o, si falló, el motivo y
 * la mejor aproximación marcada como no convergida: nunca como resultado), fiabilidad (error estimado, residuo, iteraciones, evaluaciones,
 * criterio de parada, método, comprobación posterior y tiempo), avisos, tabla de iteraciones y gráficas.
 *
 * Los escalares van con toda la precisión (los 17 dígitos que reproducen el double); las tablas, con 10 cifras como en pantalla. Una tabla de
 * más de [MAX_FILAS] filas se recorta a las primeras y las últimas, y se dice cuántas faltan: la completa se exporta en CSV.
 */
object ConstructorInforme {
    const val MAX_FILAS = 1000
    private const val MAX_VECTOR_EN_LINEA = 10

    fun construir(resultado: Resultado<ConSalidas>, duracionMs: Long?, datos: DatosInforme?, t: TextosInforme, fecha: String): ModeloInforme {
        val bloques = ArrayList<BloqueInforme>()
        val metodo = (resultado as? Resultado.Exito)?.metodo?.let { t.texto(it.nombreRes()) }

        val entradas = datos?.entradas.orEmpty().filter { it.second.isNotBlank() }.map { t.texto(it.first) to it.second.trim() }
        if (entradas.isNotEmpty()) {
            bloques.add(BloqueInforme.Seccion(t.texto(R.string.inf_datos)))
            bloques.add(BloqueInforme.Datos(entradas))
        }

        when (resultado) {
            is Resultado.Exito -> {
                bloques.add(BloqueInforme.Seccion(t.texto(R.string.inf_resultado)))
                if (datos?.conSalidas != false) salidas(resultado.valor, t, bloques)
                datos?.notas?.forEach { bloques.add(BloqueInforme.Parrafo(it)) }
                bloques.add(BloqueInforme.Seccion(t.texto(R.string.inf_fiabilidad)))
                val sinDato = t.texto(R.string.res_sin_dato)
                resultado.errorEstimado?.let { e ->
                    bloques.add(BloqueInforme.Parrafo(t.texto(R.string.res_error_estimado, e.absoluto?.aTexto() ?: sinDato, e.relativo?.aTexto() ?: sinDato, t.texto(e.origen.textoRes()))))
                }
                resultado.residuo?.let { bloques.add(BloqueInforme.Parrafo(t.texto(R.string.res_residuo, "${it.norma.aTexto()} (${it.definicion.delMotor()})"))) }
                bloques.add(BloqueInforme.Parrafo(t.texto(R.string.res_iteraciones, resultado.iteraciones)))
                bloques.add(BloqueInforme.Parrafo(t.texto(R.string.res_evaluaciones, resultado.evaluaciones)))
                bloques.add(BloqueInforme.Parrafo(t.texto(R.string.res_criterio, resultado.criterioParada.descripcion.delMotor())))
                bloques.add(BloqueInforme.Parrafo(t.texto(R.string.res_metodo, metodo!!)))
                resultado.comprobacion?.let { c ->
                    val estado = t.texto(if (c.superada) R.string.res_comprobacion_ok else R.string.res_comprobacion_mal)
                    bloques.add(BloqueInforme.Parrafo(t.texto(R.string.res_comprobacion, c.metodo.delMotor(), estado)))
                }
                duracionMs?.let { bloques.add(BloqueInforme.Parrafo(t.texto(R.string.res_tiempo, (it / 1000.0).conDecimales(2)))) }
            }
            is Resultado.Fallo -> {
                bloques.add(BloqueInforme.Seccion(t.texto(R.string.inf_sin_resultado)))
                bloques.add(BloqueInforme.Parrafo(resultado.error.mensaje.delMotor(), EstiloTexto.AVISO))
                resultado.mejorParcial?.let { bloques.add(BloqueInforme.Parrafo(t.texto(R.string.res_parcial, it.comoTexto()), EstiloTexto.NUMERICO)) }
                bloques.add(BloqueInforme.Parrafo(t.texto(R.string.res_iteraciones, resultado.iteraciones)))
                bloques.add(BloqueInforme.Parrafo(t.texto(R.string.res_evaluaciones, resultado.evaluaciones)))
                duracionMs?.let { bloques.add(BloqueInforme.Parrafo(t.texto(R.string.res_tiempo, (it / 1000.0).conDecimales(2)))) }
            }
        }

        if (resultado.avisos.isNotEmpty()) {
            bloques.add(BloqueInforme.Seccion(t.texto(R.string.res_avisos)))
            for (a in resultado.avisos) bloques.add(BloqueInforme.Parrafo("• " + a.mensaje.delMotor(), EstiloTexto.AVISO))
        }
        resultado.traza?.takeIf { it.filas.isNotEmpty() }?.let { traza ->
            bloques.add(BloqueInforme.Seccion(t.texto(datos?.tituloTraza ?: R.string.inf_traza)))
            tabla(traza.columnas, traza.filas.size, { i -> traza.filas[i].map { it.cifras() } }, null, t, bloques)
        }
        val graficos = datos?.graficos.orEmpty()
        if (graficos.isNotEmpty()) {
            bloques.add(BloqueInforme.Seccion(t.texto(R.string.inf_graficas)))
            for ((titulo, escena) in graficos) bloques.add(BloqueInforme.Grafico(escena, t.texto(titulo)))
        }

        val titulo = datos?.let { t.texto(it.modulo) } ?: metodo ?: t.texto(R.string.inf_titulo)
        val subtitulo = if (datos != null) metodo else null
        return ModeloInforme(
            titulo, subtitulo, t.texto(R.string.inf_pie, fecha), bloques,
            paginaDe = { i, n -> t.texto(R.string.inf_pagina, i, n) },
            continua = { if (it.isEmpty()) t.texto(R.string.inf_continua_sin_titulo) else t.texto(R.string.inf_continua, it) },
            columnasDe = { a, b, n -> t.texto(R.string.inf_columnas, a, b, n) },
        )
    }

    /** Cada salida del resultado: los números sueltos como «nombre: valor» y lo que tiene filas como tabla. */
    private fun salidas(valor: ConSalidas, t: TextosInforme, bloques: MutableList<BloqueInforme>) {
        val pares = ArrayList<Pair<String, String>>()
        fun volcarPares() {
            if (pares.isNotEmpty()) bloques.add(BloqueInforme.Datos(pares.toList()))
            pares.clear()
        }
        val lista = valor.salidas()
        // con una sola salida, su nombre genérico («Resultado») repetiría el de la sección: se llama «Valor», como en pantalla
        fun nombre(s: Salida) = if (lista.size == 1) t.texto(R.string.inf_valor) else s.nombre
        for (s in lista) {
            when (val v = s.valor) {
                is Valor.Vector -> if (v.tamano <= MAX_VECTOR_EN_LINEA) pares.add(nombre(s) to v.comoTexto()) else {
                    volcarPares()
                    tabla(listOf("i", s.nombre), v.tamano, { i -> listOf("${i + 1}", v[i].cifras()) }, s.nombre, t, bloques)
                }
                is Valor.Matriz -> {
                    volcarPares()
                    tabla(listOf("") + List(v.columnas) { "${it + 1}" }, v.filas, { i -> listOf("${i + 1}") + List(v.columnas) { j -> v[i, j].cifras() } }, s.nombre, t, bloques)
                }
                is Valor.Tabla -> {
                    volcarPares()
                    tabla(v.columnas, v.numFilas, { i -> v.fila(i).map { it.cifras() } }, s.nombre, t, bloques)
                }
                is Valor.FuncionTabulada -> {
                    pares.add(nombre(s) to v.comoTexto())
                    volcarPares()
                    val xs = v.xs()
                    val ys = v.ys()
                    tabla(listOf("x", "y"), xs.size, { i -> listOf(xs[i].cifras(), ys[i].cifras()) }, s.nombre, t, bloques)
                }
                else -> {
                    pares.add(nombre(s) to v.comoTexto())
                    v.exactoComoTexto()?.let { pares.add(t.texto(R.string.inf_exacto) to it) }
                }
            }
        }
        volcarPares()
    }

    /** Una tabla de [n] filas (cada una la da [fila]); con más de [MAX_FILAS], las primeras y las últimas con una fila «…» entre medias. */
    private fun tabla(columnas: List<String>, n: Int, fila: (Int) -> List<String>, titulo: String?, t: TextosInforme, bloques: MutableList<BloqueInforme>) {
        val filas = if (n <= MAX_FILAS) List(n, fila) else {
            val mitad = MAX_FILAS / 2
            List(mitad, fila) + listOf(List(columnas.size) { if (it == 0) "…" else "" }) + List(mitad) { fila(n - mitad + it) }
        }
        bloques.add(BloqueInforme.Tabla(columnas, filas, titulo))
        if (n > MAX_FILAS) bloques.add(BloqueInforme.Parrafo(t.texto(R.string.inf_filas_omitidas, n - MAX_FILAS), EstiloTexto.PEQUENO))
    }
}
