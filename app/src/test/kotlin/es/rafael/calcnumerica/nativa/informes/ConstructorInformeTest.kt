package es.rafael.calcnumerica.nativa.informes

import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorEstimado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.OrigenError
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Traza
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.plot.PlotScene
import es.rafael.calcnumerica.core.plot.Polilinea
import es.rafael.calcnumerica.nativa.R
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * El contenido del informe sale del resultado común (valor, error estimado, residuo, iteraciones, criterio, avisos, traza) más lo que añade
 * cada módulo (datos usados y gráficas). Los textos se sustituyen por «#id argumentos» para poder comprobarlos sin recursos de Android.
 */
class ConstructorInformeTest {
    private val textos = TextosInforme { id, args -> "#$id" + args.joinToString("") { " $it" } }

    private fun texto(id: Int, vararg args: Any) = textos.texto(id, *args)

    private fun todo(m: ModeloInforme): List<String> = m.bloques.flatMap { b ->
        when (b) {
            is BloqueInforme.Seccion -> listOf(b.titulo)
            is BloqueInforme.Parrafo -> listOf(b.texto)
            is BloqueInforme.Datos -> b.filas.flatMap { listOf(it.first, it.second) }
            is BloqueInforme.Tabla -> listOfNotNull(b.titulo) + b.columnas + b.filas.flatten()
            is BloqueInforme.Grafico -> listOfNotNull(b.titulo)
        }
    }

    private val traza = Traza(listOf("k", "x", "f(x)"), List(3) { k -> doubleArrayOf(k.toDouble(), 2.0 + k * 0.1, 1.0 / (k + 1)) })

    private fun exito(valor: ConSalidas = Valor.Escalar(2.0945514815423265)) = Resultado.exito(
        valor, CriterioParada.ToleranciaAbsoluta(1e-12), MetodoId.BRENT,
        errorEstimado = ErrorEstimado(1e-13, null, OrigenError.COTA_ENCIERRO), iteraciones = 7, evaluaciones = 9,
        avisos = listOf(Aviso(CodigoAviso.GENERAL, "un aviso con ñ")), traza = traza,
    )

    @Test
    fun informeDeUnExitoLlevaValorCompletoCalidadAvisosYTraza() {
        val m = ConstructorInforme.construir(exito(), 12, null, textos, "11/11/2026")
        val t = todo(m)
        assertEquals(texto(R.string.metodo_brent), m.titulo)
        assertTrue(t.any { "2,0945514815423265" in it }, "el valor va con toda la precisión")
        assertTrue(t.contains(texto(R.string.inf_resultado)))
        assertTrue(t.contains(texto(R.string.res_iteraciones, 7)))
        assertTrue(t.contains(texto(R.string.res_evaluaciones, 9L)))
        assertTrue(t.any { it.startsWith("#${R.string.res_criterio}") })
        assertTrue(t.any { "un aviso con ñ" in it })
        val tabla = m.bloques.filterIsInstance<BloqueInforme.Tabla>().single()
        assertEquals(listOf("k", "x", "f(x)"), tabla.columnas)
        assertEquals(listOf("2", "2,2", "0,3333333333"), tabla.filas[2])
        assertEquals(texto(R.string.inf_pie, "11/11/2026"), m.pie)
        assertTrue(t.any { it == texto(R.string.res_tiempo, "0,01") })
    }

    @Test
    fun conDatosDelModuloElTituloEsElModuloYLlevaEntradasYGraficas() {
        val escena = PlotScene(listOf(Polilinea(doubleArrayOf(0.0, 1.0), doubleArrayOf(0.0, 1.0), 0xFF000000.toInt())))
        val datos = DatosInforme(R.string.mod_raices, listOf(R.string.rz_campo_funcion to "x^3-2*x-5", R.string.rz_campo_a to "2", R.string.rz_campo_b to " "), listOf(R.string.rz_grafica_funcion to escena), listOf("orden 2,00"))
        val m = ConstructorInforme.construir(exito(), null, datos, textos, "hoy")
        assertEquals(texto(R.string.mod_raices), m.titulo)
        assertEquals(texto(R.string.metodo_brent), m.subtitulo)
        val entradas = m.bloques.filterIsInstance<BloqueInforme.Datos>().first()
        assertEquals(listOf(texto(R.string.rz_campo_funcion) to "x^3-2*x-5", texto(R.string.rz_campo_a) to "2"), entradas.filas, "los campos vacíos no salen")
        // los datos van antes del resultado y las gráficas después
        val iDatos = m.bloques.indexOf(entradas)
        val iResultado = m.bloques.indexOfFirst { it is BloqueInforme.Seccion && it.titulo == texto(R.string.inf_resultado) }
        val iGrafico = m.bloques.indexOfFirst { it is BloqueInforme.Grafico }
        assertTrue(iDatos in 0 until iResultado && iResultado < iGrafico)
        assertEquals(texto(R.string.rz_grafica_funcion), (m.bloques[iGrafico] as BloqueInforme.Grafico).titulo)
        assertTrue(todo(m).contains("orden 2,00"))
    }

    @Test
    fun unFalloNoSePresentaComoResultado() {
        val r = Resultado.fallo(ErrorNumerico.NoConverge(100, 100), mejorParcial = Valor.Escalar(1.5), iteraciones = 100, evaluaciones = 100, traza = traza)
        val m = ConstructorInforme.construir(r, null, null, textos, "hoy")
        val t = todo(m)
        assertTrue(t.contains(texto(R.string.inf_sin_resultado)))
        assertTrue(t.none { it == texto(R.string.inf_resultado) })
        assertTrue(t.any { it == r.error.mensaje })
        assertTrue(t.any { it == texto(R.string.res_parcial, "1,5") })
        assertEquals(texto(R.string.inf_titulo), m.titulo)
        assertNotNull(m.bloques.filterIsInstance<BloqueInforme.Tabla>().singleOrNull(), "la traza de un fallo también va")
    }

    @Test
    fun vectorLargoMatrizYTablaSonTablas() {
        val valor = object : ConSalidas {
            override fun salidas() = listOf(
                Salida("x", Valor.Vector(DoubleArray(5000) { it.toDouble() })),
                Salida("A", Valor.Matriz(2, 3, doubleArrayOf(1.0, 2.0, 3.0, 4.0, 5.0, 6.0))),
                Salida("datos", Valor.Tabla(listOf("t", "y"), listOf(doubleArrayOf(0.0, 1.0), doubleArrayOf(0.5, Math.PI)))),
                Salida("corto", Valor.Vector(doubleArrayOf(1.0, 2.5))),
            )
        }
        val r = Resultado.exito(valor, CriterioParada.MetodoDirecto, MetodoId.MATRICES_LU)
        val m = ConstructorInforme.construir(r, null, null, textos, "hoy")
        val tablas = m.bloques.filterIsInstance<BloqueInforme.Tabla>()
        assertEquals(3, tablas.size)
        // el vector de 5000 se recorta a las primeras y las últimas filas y se dice cuántas se omiten
        val v = tablas[0]
        assertEquals(ConstructorInforme.MAX_FILAS + 1, v.filas.size)
        assertEquals(listOf("1", "0"), v.filas.first())
        assertEquals(listOf("5000", "4999"), v.filas.last())
        assertTrue(todo(m).any { it == texto(R.string.inf_filas_omitidas, 5000 - ConstructorInforme.MAX_FILAS) })
        assertEquals(listOf("", "1", "2", "3"), tablas[1].columnas)
        assertEquals(listOf("2", "4", "5", "6"), tablas[1].filas[1])
        assertEquals(listOf("0,5", "3,141592654"), tablas[2].filas[1])
        // un vector corto va como texto, con toda la precisión
        assertTrue(todo(m).any { it == "[1, 2,5]" })
    }

    @Test
    fun laTablaDeUnaTrazaLargaSeRecortaIgual() {
        val larga = Traza(listOf("k", "x"), List(3000) { doubleArrayOf(it.toDouble(), it * 2.0) })
        val r = Resultado.exito(Valor.Escalar(1.0), CriterioParada.PasosFijos(3000), MetodoId.BRENT, traza = larga)
        val tabla = ConstructorInforme.construir(r, null, null, textos, "hoy").bloques.filterIsInstance<BloqueInforme.Tabla>().single()
        assertEquals(ConstructorInforme.MAX_FILAS + 1, tabla.filas.size)
        assertEquals("…", tabla.filas[ConstructorInforme.MAX_FILAS / 2][0])
    }
}
