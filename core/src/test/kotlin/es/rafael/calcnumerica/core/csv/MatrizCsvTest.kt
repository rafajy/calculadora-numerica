package es.rafael.calcnumerica.core.csv

import java.lang.Math
import es.rafael.calcnumerica.core.common.Rng
import es.rafael.calcnumerica.core.common.Valor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** Fase 21B: una matriz como CSV numérico, de ida y vuelta sin perder un bit, con sus errores y su límite de tamaño. */
class MatrizCsvTest {
    private fun <T> ok(r: ResultadoCsv<T>): T = when (r) {
        is ResultadoCsv.Ok -> r.valor
        is ResultadoCsv.Fallo -> throw AssertionError("se esperaba éxito: ${r.error.mensaje}")
    }

    private fun fallo(r: ResultadoCsv<*>): ErrorCsv = assertIs<ResultadoCsv.Fallo>(r, "se esperaba un error").error

    /** Doubles de todas las escalas: normales de 1e-300 a 1e300, subnormales, −0, enteros grandes y los de 17 cifras. */
    private fun aleatorios(n: Int, semilla: Long): DoubleArray {
        val rng = Rng(semilla)
        val especiales = doubleArrayOf(-0.0, 0.0, Double.MIN_VALUE, -Double.MIN_VALUE, Double.MAX_VALUE, 0.1, 1.0 / 3.0, 1e-8, 1e8, 123456789012345678.0, 4.9e-324, 2.2250738585072014e-308)
        return DoubleArray(n) { k ->
            if (k < especiales.size) especiales[k] else {
                val signo = if (rng.siguienteInt(2) == 0) -1.0 else 1.0
                signo * rng.siguienteAbierto() * Math.pow(10.0, rng.siguienteInt(601) - 300.0)
            }
        }
    }

    @Test
    fun `ida y vuelta CSV y matriz bit a bit con los dos decimales, con y sin cabecera`() {
        val datos = aleatorios(7 * 9, 21)
        val m = Valor.Matriz(7, 9, datos)
        for (opciones in listOf(OpcionesCsv(';', ',', false), OpcionesCsv(',', '.', false), OpcionesCsv(';', ',', true), OpcionesCsv('\t', '.', true))) {
            val texto = MatrizCsv.escribir(m, opciones)
            val leida = ok(MatrizCsv.leer(texto, opciones))
            assertEquals(7, leida.filas)
            assertEquals(9, leida.columnas)
            for (i in 0 until 7) for (j in 0 until 9) {
                assertEquals(m[i, j].toRawBits(), leida[i, j].toRawBits(), "($i, $j) = ${m[i, j]} con $opciones")
            }
            // y también adivinando las opciones, como hace el diálogo de importar
            val adivinada = ok(MatrizCsv.leer(texto))
            for (i in 0 until 7) for (j in 0 until 9) assertEquals(m[i, j].toRawBits(), adivinada[i, j].toRawBits(), "detectado ($i, $j)")
        }
    }

    @Test
    fun `se escribe con 17 cifras significativas como mucho y los enteros sin decimales`() {
        val texto = MatrizCsv.escribir(Valor.Matriz(1, 4, doubleArrayOf(0.1 + 0.2, 3.0, -0.0, 1e-8)), OpcionesCsv(';', ',', false))
        assertEquals("0,30000000000000004;3;-0;1,0E-8\r\n", texto)
    }

    @Test
    fun `un CSV mal formado se rechaza con la fila del error`() {
        val e1 = fallo(MatrizCsv.leer("1;2;3\n4;5;6\n7;8\n", OpcionesCsv(';', ',', false)))
        assertEquals(3, e1.fila)
        assertTrue("3" in e1.mensaje && "columnas" in e1.mensaje, e1.mensaje)
        val e2 = fallo(MatrizCsv.leer("1;2\n3;x\n", OpcionesCsv(';', ',', false)))
        assertEquals(2, e2.fila)
        assertEquals(2, e2.columna)
        val e3 = fallo(MatrizCsv.leer("a;b\n1;2\n3;\n", OpcionesCsv(';', ',', true)))
        assertEquals(3, e3.fila, "la fila cuenta la cabecera")
        assertTrue("falta" in e3.mensaje, e3.mensaje)
        assertTrue("vacío" in fallo(MatrizCsv.leer("\n\n", OpcionesCsv(';', ',', false))).mensaje)
    }

    @Test
    fun `una matriz demasiado grande se rechaza antes de interpretar sus celdas`() {
        // 201 filas: pasa del lado máximo aunque una fila de más abajo esté mal escrita (el error es el tamaño, no esa fila)
        val alta = buildString {
            repeat(201) { k -> append(if (k == 150) "1;x\n" else "1;2\n") }
        }
        val e1 = fallo(MatrizCsv.leer(alta, OpcionesCsv(';', ',', false)))
        assertTrue("201" in e1.mensaje && "200" in e1.mensaje, e1.mensaje)
        assertEquals(null, e1.fila)
        // 150 × 150 = 22 500 cabe; con un límite de 20 000 celdas no
        val cuadrada = (0 until 150).joinToString("\n") { (0 until 150).joinToString(";") { "1" } }
        assertEquals(150, ok(MatrizCsv.leer(cuadrada, OpcionesCsv(';', ',', false))).filas)
        val e2 = fallo(MatrizCsv.leer(cuadrada, OpcionesCsv(';', ',', false), maxCeldas = 20_000))
        assertTrue("22" in e2.mensaje && "20" in e2.mensaje, e2.mensaje)
        // la cabecera no cuenta como fila
        val conCabecera = "a;b\n" + (0 until 200).joinToString("\n") { "1;2" }
        assertEquals(200, ok(MatrizCsv.leer(conCabecera, OpcionesCsv(';', ',', true))).filas)
    }

    @Test
    fun `una matriz a escala 1e-8 y 1e8 vuelve igual`() {
        for (escala in doubleArrayOf(1e-8, 1e8)) {
            val m = Valor.Matriz(3, 3, DoubleArray(9) { (it + 1) * escala / 7.0 })
            val leida = ok(MatrizCsv.leer(MatrizCsv.escribir(m)))
            for (k in 0 until 9) assertEquals(m[k / 3, k % 3], leida[k / 3, k % 3], 0.0)
        }
    }
}
