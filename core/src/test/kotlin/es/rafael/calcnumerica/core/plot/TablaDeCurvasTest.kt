package es.rafael.calcnumerica.core.plot

import java.lang.Math
import es.rafael.calcnumerica.core.csv.CsvEscritor
import es.rafael.calcnumerica.core.csv.CsvLector
import es.rafael.calcnumerica.core.csv.OpcionesCsv
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TablaDeCurvasTest {
    private val a = Polilinea(doubleArrayOf(0.0, 1.0, Double.NaN, 3.0), doubleArrayOf(0.0, 1.5, Double.NaN, 4.5), 0)
    private val b = Polilinea(doubleArrayOf(0.5, 2.0), doubleArrayOf(-1.0, Double.POSITIVE_INFINITY), 0)

    @Test
    fun `una fila por vertice finito con el numero de curva desde 1`() {
        val t = assertNotNull(TablaDeCurvas.deCurvas(listOf(a, b)))
        assertEquals(listOf("curva", "x", "y"), t.columnas)
        assertEquals(4, t.numFilas, "tres de a y uno de b (el NaN y el infinito no son datos)")
        assertEquals(listOf(1.0, 0.0, 0.0), t.fila(0).toList())
        assertEquals(listOf(1.0, 3.0, 4.5), t.fila(2).toList())
        assertEquals(listOf(2.0, 0.5, -1.0), t.fila(3).toList())
        assertTrue(t.esFinito())
    }

    @Test
    fun `sin puntos finitos no hay tabla`() {
        assertNull(TablaDeCurvas.deCurvas(emptyList()))
        assertNull(TablaDeCurvas.deCurvas(listOf(Polilinea(doubleArrayOf(Double.NaN), doubleArrayOf(1.0), 0))))
    }

    @Test
    fun `el CSV con coma decimal y punto y coma conserva los doce digitos y se vuelve a leer`() {
        val t = TablaDeCurvas.deCurvas(listOf(Polilinea(doubleArrayOf(0.1, 0.30000000000000004), doubleArrayOf(Math.PI, -1e-8), 0)))!!
        val csv = assertNotNull(CsvEscritor.deValor(t, OpcionesCsv(';', ',', true), bom = true))
        assertTrue(csv.startsWith("﻿"), "BOM")
        assertTrue(csv.contains("curva;x;y"))
        assertTrue(csv.contains("1;0,1;3,141592653589793"), csv)
        val leido = (CsvLector.leer(csv) as es.rafael.calcnumerica.core.csv.ResultadoCsv.Ok).valor
        assertEquals(2, leido.numFilas)
        assertEquals(0.30000000000000004, leido[1, 1], 0.0)
        assertEquals(-1e-8, leido[1, 2], 0.0)
    }
}
