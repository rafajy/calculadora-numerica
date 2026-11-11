package es.rafael.calcnumerica.core.csv

import es.rafael.calcnumerica.core.common.Valor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

private val BOM: String = Char(0xFEFF).toString()

class CsvTest {
    private fun tabla(texto: String, o: OpcionesCsv): Valor.Tabla = (CsvLector.leer(texto, o) as ResultadoCsv.Ok).valor

    private fun error(texto: String, o: OpcionesCsv): ErrorCsv = (CsvLector.leer(texto, o) as ResultadoCsv.Fallo).error

    private fun filas(t: Valor.Tabla) = List(t.numFilas) { t.fila(it).toList() }

    @Test
    fun `coma decimal con punto y coma, cabecera opcional`() {
        val t = tabla("x;y\n1,5;2\n3;4,25\n", OpcionesCsv(';', ',', true))
        assertEquals(listOf("x", "y"), t.columnas)
        assertEquals(listOf(listOf(1.5, 2.0), listOf(3.0, 4.25)), filas(t))
        val sin = tabla("1,5;2\n3;4,25", OpcionesCsv(';', ',', false))
        assertEquals(listOf("c1", "c2"), sin.columnas)
        assertEquals(2, sin.numFilas)
    }

    @Test
    fun `punto decimal con coma de separador y con tabulador`() {
        assertEquals(listOf(listOf(1.5, 2.0)), filas(tabla("a,b\n1.5,2", OpcionesCsv(',', '.', true))))
        assertEquals(listOf(listOf(0.001, -3.0)), filas(tabla("1e-3\t-3", OpcionesCsv('\t', '.', false))))
        assertEquals(listOf(listOf(2.5E10)), filas(tabla("2,5E10", OpcionesCsv(';', ',', false))))
    }

    @Test
    fun `BOM, finales de linea mezclados y lineas en blanco`() {
        val t = tabla("${BOM}x;y\r\n1;2\r\n\r\n3;4\n\n5;6\r", OpcionesCsv(';', ',', true))
        assertEquals(listOf("x", "y"), t.columnas)
        assertEquals(3, t.numFilas)
        assertEquals(listOf(5.0, 6.0), t.fila(2).toList())
    }

    @Test
    fun `campos entre comillas con separadores, saltos y comillas dobles`() {
        val crudo = (CsvLector.separar("\"a;b\";\"dos\nlineas\";\"di \"\"hola\"\"\"\n1;2;3", ';') as ResultadoCsv.Ok).valor
        assertEquals(listOf(listOf("a;b", "dos\nlineas", "di \"hola\""), listOf("1", "2", "3")), crudo.filas)
        assertTrue(CsvLector.separar("\"abierta;1\n2;3", ';') is ResultadoCsv.Fallo)
    }

    @Test
    fun `errores con su fila y su columna`() {
        val o = OpcionesCsv(';', ',', true)
        assertEquals(3 to 2, error("x;y\n1;2\n3;abc", o).let { it.fila to it.columna })
        assertEquals(2 to 2, error("x;y\n1;", o).let { it.fila to it.columna })
        assertEquals(3, error("x;y\n1;2\n3;4;5", o).fila)
        assertTrue("no es un número" in error("x\n1.5", o).mensaje, "con decimal «,» un punto no es válido (podría ser un separador de miles)")
        assertTrue("no es un número" in error("x\nNaN", o).mensaje)
        assertTrue("no es un número" in error("x\ninf", o).mensaje)
        assertTrue("no es un número" in error("x\n1e999", o).mensaje, "fuera de rango")
        assertTrue("vacío" in error("", o).mensaje)
        assertTrue("cabecera" in error("x;y\n", o).mensaje)
        assertFailsWith<IllegalArgumentException> { OpcionesCsv(',', ',') }
    }

    @Test
    fun `detecta separador, decimal y cabecera`() {
        assertEquals(OpcionesCsv(';', ',', true), CsvLector.detectar("x;y\n1,5;2\n3;4,25"))
        assertEquals(OpcionesCsv(',', '.', true), CsvLector.detectar("x,y\n1.5,2\n3,4.25"))
        assertEquals(OpcionesCsv('\t', '.', false), CsvLector.detectar("1.5\t2\n3\t4"))
        assertEquals(OpcionesCsv(';', ',', false), CsvLector.detectar("1,5;2\n3;4"))
        assertEquals(OpcionesCsv(';', ',', true), CsvLector.detectar("${BOM}t;y\n0;1\n1;2"))
        assertEquals(OpcionesCsv('|', '.', true), CsvLector.detectar("a|b\n1.5|2"))
    }

    @Test
    fun `escribir y leer son inversos, a precision completa`() {
        val original = Valor.Tabla(listOf("t", "y(t)", "con;punto y coma"), listOf(doubleArrayOf(0.0, 0.1 + 0.2, -1e-300), doubleArrayOf(1.0, 1.0 / 3.0, 1e300)))
        for (o in listOf(OpcionesCsv(';', ',', true), OpcionesCsv(',', '.', true), OpcionesCsv('\t', ',', true))) {
            for (bom in listOf(false, true)) {
                val texto = CsvEscritor.deValor(original, o, bom)!!
                assertEquals(bom, texto.startsWith(BOM))
                val leida = tabla(texto, o)
                assertEquals(original, leida, "ida y vuelta con $o")
            }
        }
        assertEquals("x;y\r\n1;2,5\r\n", CsvEscritor.escribir(listOf("x", "y"), listOf(doubleArrayOf(1.0, 2.5)), OpcionesCsv(';', ',', true)))
        assertEquals("1.5,2\r\n", CsvEscritor.escribir(listOf("x", "y"), listOf(doubleArrayOf(1.5, 2.0)), OpcionesCsv(',', '.', false)))
    }

    @Test
    fun `vectores matrices y funciones tabuladas se escriben como tablas`() {
        assertEquals("x\r\n1\r\n2,5\r\n", CsvEscritor.deValor(Valor.Vector(doubleArrayOf(1.0, 2.5)))!!.let { it.replace("x\r\n", "x\r\n") })
        assertEquals("c1;c2\r\n1;2\r\n3;4\r\n", CsvEscritor.deValor(Valor.Matriz(2, 2, doubleArrayOf(1.0, 2.0, 3.0, 4.0))))
        assertEquals("x;y\r\n0;0\r\n1;2\r\n", CsvEscritor.deValor(Valor.FuncionTabulada(doubleArrayOf(0.0, 1.0), doubleArrayOf(0.0, 2.0))))
        assertNull(CsvEscritor.deValor(Valor.Escalar(1.0)))
    }

    @Test
    fun `un numero demasiado grande de celdas se rechaza`() {
        val gigante = buildString { repeat(300) { append("1;2;3;4;5;6;7;8;9;10\n") } }
        assertIs<ResultadoCsv.Ok<*>>(CsvLector.separar(gigante, ';'))
        val grande = "1;".repeat(1000).dropLast(1) + "\n"
        val muchas = grande.repeat(2001) // 2.001.000 celdas
        val r = CsvLector.separar(muchas, ';')
        assertIs<ResultadoCsv.Fallo>(r)
    }
}

class ImportadorCsvTest {
    private val o = OpcionesCsv(';', ',', true)

    private fun ok(texto: String, modo: ModoImportacion): Valor = (ImportadorCsv.importar(texto, o, modo) as ResultadoCsv.Ok).valor

    private fun error(texto: String, modo: ModoImportacion): ErrorCsv = (ImportadorCsv.importar(texto, o, modo) as ResultadoCsv.Fallo).error

    @Test
    fun `una tabla y una funcion tabulada desde el mismo CSV (referencia del plan)`() {
        val csv = "x;y\n0;0\n1;2\n3;3\n"
        assertEquals(3, (ok(csv, ModoImportacion.Tabla) as Valor.Tabla).numFilas)
        val f = ok(csv, ModoImportacion.FuncionTabulada()) as Valor.FuncionTabulada
        assertEquals(2.5, f.evaluar(2.0))
        assertNull(f.evaluar(4.0))
        assertEquals(0.0 to 3.0, f.dominioInicio to f.dominioFin)
    }

    @Test
    fun `se pueden elegir las columnas y con coma decimal`() {
        val f = ok("a;t;b;y\n9;0;9;10,5\n9;2;9;20\n", ModoImportacion.FuncionTabulada(columnaX = 2, columnaY = 4)) as Valor.FuncionTabulada
        assertEquals(15.25, f.evaluar(1.0))
    }

    @Test
    fun `una funcion tabulada exige abscisas crecientes, dos puntos y columnas validas`() {
        val m = error("x;y\n0;0\n2;1\n1;5\n", ModoImportacion.FuncionTabulada()).mensaje
        assertTrue("estrictamente crecientes" in m && "fila 4" in m, m)
        assertTrue("fila 3" in error("x;y\n0;0\n0;1\n", ModoImportacion.FuncionTabulada()).mensaje, "abscisas repetidas")
        assertTrue("2 puntos" in error("x;y\n0;0\n", ModoImportacion.FuncionTabulada()).mensaje)
        assertTrue("columnas" in error("x;y\n0;0\n1;1\n", ModoImportacion.FuncionTabulada(1, 1)).mensaje)
        assertTrue("columnas" in error("x;y\n0;0\n1;1\n", ModoImportacion.FuncionTabulada(1, 5)).mensaje)
        assertTrue("fila 2" in error("x;y\nabc;1\n", ModoImportacion.Tabla).mensaje, "los errores de lectura se propagan")
    }

    // ---------- tablas exportables (fase 13B) ----------

    @Test
    fun `una traza se exporta con coma decimal y los huecos quedan vacios`() {
        val t = es.rafael.calcnumerica.core.common.Traza(listOf("k", "h", "orden"), listOf(doubleArrayOf(0.0, 0.5, Double.NaN), doubleArrayOf(1.0, 0.25, 2.0000000000000004)))
        val csv = CsvEscritor.deTraza(t, OpcionesCsv(';', ',', true))
        assertEquals("k;h;orden\r\n0;0,5;\r\n1;0,25;2,0000000000000004\r\n", csv)
        // sin huecos, se vuelve a leer a precisión completa
        val lleno = CsvEscritor.deTraza(es.rafael.calcnumerica.core.common.Traza(listOf("h", "orden"), listOf(doubleArrayOf(0.25, 2.0000000000000004))), OpcionesCsv(';', ',', true))
        val tabla = (CsvLector.leer(lleno, OpcionesCsv(';', ',', true)) as ResultadoCsv.Ok).valor
        assertEquals(2.0000000000000004, tabla.fila(0)[1])
    }

    @Test
    fun `una tabla de comparacion con texto se exporta con comillas donde hace falta`() {
        val csv = CsvEscritor.escribirCeldas(
            listOf("método", "valor", "mensaje"),
            listOf(listOf("Brent", 2.0945514815423265, null), listOf("Newton; numérico", Double.NaN, "no converge \"x\"")),
            OpcionesCsv(';', ',', true),
            bom = true,
        )
        assertEquals("\uFEFFmétodo;valor;mensaje\r\nBrent;2,0945514815423265;\r\n\"Newton; numérico\";;\"no converge \"\"x\"\"\"\r\n", csv)
        assertEquals("a,b\r\n1.5,\r\n", CsvEscritor.escribirCeldas(listOf("a", "b"), listOf(listOf(1.5, null)), OpcionesCsv(',', '.', true)))
    }
}
