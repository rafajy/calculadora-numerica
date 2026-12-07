package es.rafael.calcnumerica.core.csv

import es.rafael.calcnumerica.core.recursoDePrueba
import java.lang.Math
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Rng
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.sparse.Coo
import es.rafael.calcnumerica.core.sparse.Csr
import es.rafael.calcnumerica.core.sparse.Dispersas
import es.rafael.calcnumerica.core.sparse.OpcionesDispersas
import es.rafael.calcnumerica.core.sparse.Pcg
import es.rafael.calcnumerica.core.sparse.TipoPrecondicionador
import kotlin.math.abs
import kotlin.math.max
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Fase 21B: el formato Matrix Market (`.mtx`, NIST) de ida y vuelta, sus variantes, sus errores con la línea y su límite de tamaño. */
class MatrixMarketTest {
    private fun <T> ok(r: ResultadoCsv<T>): T = when (r) {
        is ResultadoCsv.Ok -> r.valor
        is ResultadoCsv.Fallo -> throw AssertionError("se esperaba éxito: ${r.error.mensaje}")
    }

    private fun fallo(r: ResultadoCsv<*>): ErrorCsv = assertIs<ResultadoCsv.Fallo>(r, "se esperaba un error").error

    private fun recurso(nombre: String): String =
        assertNotNull(recursoDePrueba("/matrixmarket/$nombre"), "falta el recurso $nombre")

    @Test
    fun `bcsstk01 de Harwell-Boeing tiene n = 48, 224 entradas en el triangulo y 400 en total, y PCG lo resuelve`() {
        val m = ok(MatrixMarket.leer(recurso("bcsstk01.mtx")))
        assertEquals(FormatoMM.COORDENADAS, m.cabecera.formato)
        assertEquals(CampoMM.REAL, m.cabecera.campo)
        assertEquals(SimetriaMM.SIMETRICA, m.cabecera.simetria)
        assertEquals(48, m.csr.filas)
        assertEquals(48, m.csr.columnas)
        assertEquals(224L, m.cabecera.entradas)
        assertEquals(400, m.csr.nnz)
        assertTrue(m.csr.esSimetrica(0.0))
        assertEquals(2.8322685185200e+06, m.csr[0, 0], 0.0)
        assertEquals(1.0e+06, m.csr[0, 4], 0.0, "la simétrica guarda (5, 1) y se despliega en (1, 5)")
        // b = A·(1, …, 1): PCG con IC(0) y el residuo VERDADERO recalculado aquí, con la matriz leída
        val unos = DoubleArray(48) { 1.0 }
        val b = m.csr.multiplicar(unos)
        val r = Pcg.resolver(m.csr, b, OpcionesDispersas(tolerancia = 1e-12, maxIteraciones = 2000, precondicionador = TipoPrecondicionador.IC0))
        val x = assertIs<Resultado.Exito<*>>(r, (r as? Resultado.Fallo)?.error?.mensaje).let { (it.valor as es.rafael.calcnumerica.core.linalg.SolucionSistema).x }
        val ax = m.csr.multiplicar(DoubleArray(48) { x[it] })
        var res = 0.0
        var nb = 0.0
        var nx = 0.0
        for (i in 0 until 48) { res = max(res, abs(b[i] - ax[i])); nb = max(nb, abs(b[i])); nx = max(nx, abs(x[i])) }
        val eta = res / (m.csr.normaInf() * nx + nb)
        assertTrue(eta <= 1e-12, "error hacia atrás verdadero $eta")
    }

    @Test
    fun `un mtx simetrico escrito y leido conserva n, nnz, la simetria y cada valor bit a bit`() {
        val leida = ok(MatrixMarket.leer(recurso("bcsstk01.mtx"))).csr
        val texto = MatrixMarket.escribir(leida, SimetriaMM.SIMETRICA)
        assertTrue(texto.startsWith("%%MatrixMarket matrix coordinate real symmetric\n48 48 224\n"), texto.take(80))
        val otra = ok(MatrixMarket.leer(texto))
        assertEquals(SimetriaMM.SIMETRICA, otra.cabecera.simetria)
        assertEquals(224L, otra.cabecera.entradas)
        assertEquals(400, otra.csr.nnz)
        for (i in 0 until 48) for (j in 0 until 48) assertEquals(leida[i, j].toRawBits(), otra.csr[i, j].toRawBits(), "($i, $j)")
        // general: todas las entradas
        val general = ok(MatrixMarket.leer(MatrixMarket.escribir(leida)))
        assertEquals(SimetriaMM.GENERAL, general.cabecera.simetria)
        assertEquals(400L, general.cabecera.entradas)
    }

    @Test
    fun `ida y vuelta de una dispersa aleatoria no simetrica con valores de todas las escalas`() {
        val rng = Rng(7)
        val n = 300
        val k = 2000
        val fi = IntArray(k) { rng.siguienteInt(n) }
        val co = IntArray(k) { rng.siguienteInt(n - 10) }
        val va = DoubleArray(k) { (if (rng.siguienteInt(2) == 0) -1.0 else 1.0) * rng.siguienteAbierto() * Math.pow(10.0, rng.siguienteInt(41) - 20.0) }
        val a = assertNotNull(Coo(n, n, fi, co, va).aCsr().csr)
        val texto = MatrixMarket.escribir(a)
        val b = ok(MatrixMarket.leer(texto)).csr
        assertEquals(n, b.filas)
        assertEquals(n, b.columnas, "las 10 últimas columnas vacías siguen ahí: la cabecera da el tamaño")
        assertEquals(a.nnz, b.nnz)
        assertTrue(a.ptrFila.contentEquals(b.ptrFila) && a.colInd.contentEquals(b.colInd))
        for (p in 0 until a.nnz) assertEquals(a.valores[p].toRawBits(), b.valores[p].toRawBits())
    }

    @Test
    fun `variantes del formato - entero, patron, antisimetrica, array y comentarios`() {
        val entero = ok(MatrixMarket.leer("%%MatrixMarket matrix coordinate integer general\n% un comentario\n\n2 3 2\n1 3 7\n2 1 -4\n"))
        assertEquals(CampoMM.ENTERO, entero.cabecera.campo)
        assertEquals(7.0, entero.csr[0, 2], 0.0)
        assertEquals(-4.0, entero.csr[1, 0], 0.0)
        val patron = ok(MatrixMarket.leer("%%MatrixMarket matrix coordinate pattern symmetric\n3 3 3\n1 1\n2 1\n3 3\n"))
        assertEquals(CampoMM.PATRON, patron.cabecera.campo)
        assertEquals(4, patron.csr.nnz)
        assertEquals(1.0, patron.csr[0, 1], 0.0, "un patrón guarda 1 en cada posición")
        val anti = ok(MatrixMarket.leer("%%MatrixMarket matrix coordinate real skew-symmetric\n3 3 2\n2 1 5\n3 2 -1.5\n"))
        assertEquals(SimetriaMM.ANTISIMETRICA, anti.cabecera.simetria)
        assertEquals(5.0, anti.csr[1, 0], 0.0)
        assertEquals(-5.0, anti.csr[0, 1], 0.0)
        assertEquals(1.5, anti.csr[1, 2], 0.0)
        // array: por COLUMNAS
        val densa = ok(MatrixMarket.leerDensa("%%MatrixMarket matrix array real general\n2 3\n1\n4\n2\n5\n3\n6\n"))
        assertEquals(listOf(1.0, 2.0, 3.0, 4.0, 5.0, 6.0), (0 until 6).map { densa[it / 3, it % 3] })
        // array simétrica: el triángulo inferior por columnas
        val sim = ok(MatrixMarket.leerDensa("%%MatrixMarket matrix array real symmetric\n3 3\n1\n2\n3\n4\n5\n6\n"))
        assertEquals(listOf(1.0, 2.0, 3.0, 2.0, 4.0, 5.0, 3.0, 5.0, 6.0), (0 until 9).map { sim[it / 3, it % 3] })
        // mayúsculas en la cabecera y números como .5, 1E3
        val mayus = ok(MatrixMarket.leer("%%MatrixMarket MATRIX Coordinate Real General\n1 2 2\n1 1 .5\n1 2 1E3\n"))
        assertEquals(1000.0, mayus.csr[0, 1], 0.0)
        // un coordinate también se lee como densa y un array como dispersa (sin los ceros)
        assertEquals(-4.0, ok(MatrixMarket.leerDensa("%%MatrixMarket matrix coordinate integer general\n2 3 1\n2 1 -4\n"))[1, 0], 0.0)
        assertEquals(6, ok(MatrixMarket.leer("%%MatrixMarket matrix array real general\n2 3\n1\n4\n2\n5\n3\n6\n")).csr.nnz)
        assertEquals(1, ok(MatrixMarket.leer("%%MatrixMarket matrix array real general\n1 2\n0\n3\n")).csr.nnz)
    }

    @Test
    fun `una densa escrita como array vuelve igual`() {
        val m = Valor.Matriz(3, 2, doubleArrayOf(1.0, -0.0, 1e-300, 0.1 + 0.2, 4.0, -7.25e8))
        val texto = MatrixMarket.escribirDensa(m)
        assertTrue(texto.startsWith("%%MatrixMarket matrix array real general\n3 2\n"))
        val otra = ok(MatrixMarket.leerDensa(texto))
        for (k in 0 until 6) assertEquals(m[k / 2, k % 2].toRawBits(), otra[k / 2, k % 2].toRawBits())
    }

    @Test
    fun `un archivo mal formado se rechaza con la linea del error`() {
        assertTrue("MatrixMarket" in fallo(MatrixMarket.leer("1 1 1\n1 1 2\n")).mensaje)
        assertTrue("complej" in fallo(MatrixMarket.leer("%%MatrixMarket matrix coordinate complex general\n1 1 1\n1 1 2 3\n")).mensaje)
        assertTrue("herm" in fallo(MatrixMarket.leer("%%MatrixMarket matrix coordinate real hermitian\n1 1 1\n1 1 2\n")).mensaje)
        assertTrue("vector" in fallo(MatrixMarket.leer("%%MatrixMarket vector coordinate real general\n1 1 1\n1 1 2\n")).mensaje)
        val fuera = fallo(MatrixMarket.leer("%%MatrixMarket matrix coordinate real general\n% c\n2 2 2\n1 1 1\n3 1 2\n"))
        assertEquals(5, fuera.fila)
        assertTrue("fuera" in fuera.mensaje, fuera.mensaje)
        val numero = fallo(MatrixMarket.leer("%%MatrixMarket matrix coordinate real general\n2 2 2\n1 1 1\n2 2 abc\n"))
        assertEquals(4, numero.fila)
        val faltan = fallo(MatrixMarket.leer("%%MatrixMarket matrix coordinate real general\n2 2 3\n1 1 1\n2 2 1\n"))
        assertTrue("3" in faltan.mensaje && "2" in faltan.mensaje, faltan.mensaje)
        val sobran = fallo(MatrixMarket.leer("%%MatrixMarket matrix coordinate real general\n2 2 1\n1 1 1\n2 2 1\n"))
        assertEquals(4, sobran.fila)
        val superior = fallo(MatrixMarket.leer("%%MatrixMarket matrix coordinate real symmetric\n2 2 1\n1 2 1\n"))
        assertEquals(3, superior.fila)
        assertTrue("triángulo inferior" in superior.mensaje, superior.mensaje)
        assertEquals(3, fallo(MatrixMarket.leer("%%MatrixMarket matrix coordinate real skew-symmetric\n2 2 1\n1 1 1\n")).fila)
        assertEquals(3, fallo(MatrixMarket.leer("%%MatrixMarket matrix coordinate integer general\n2 2 1\n1 1 1.5\n")).fila)
        assertEquals(3, fallo(MatrixMarket.leer("%%MatrixMarket matrix coordinate real general\n2 2 1\n1 1 1e999\n")).fila, "un infinito no es un dato")
        assertEquals(2, fallo(MatrixMarket.leer("%%MatrixMarket matrix coordinate real symmetric\n2 3 1\n1 1 1\n")).fila, "una simétrica es cuadrada")
        assertEquals(3, fallo(MatrixMarket.leer("%%MatrixMarket matrix coordinate real general\n2 2 1\n1 1\n")).fila, "falta el valor")
        assertEquals(2, fallo(MatrixMarket.leer("%%MatrixMarket matrix coordinate real general\n2 x 1\n")).fila)
    }

    @Test
    fun `uno enorme se rechaza por su cabecera, antes de leer sus entradas`() {
        // la cabecera anuncia 2 000 000 de entradas y no hay ninguna: el error es el tamaño, no las que faltan
        val e1 = fallo(MatrixMarket.leer("%%MatrixMarket matrix coordinate real general\n100000 100000 2000000\n"))
        assertTrue("2000000" in e1.mensaje.replace(" ", "") && "1000000" in e1.mensaje.replace(" ", ""), e1.mensaje)
        // una simétrica de 600 000 entradas en el triángulo puede llegar a 1,2 millones
        assertTrue("1000000" in fallo(MatrixMarket.leer("%%MatrixMarket matrix coordinate real symmetric\n9000 9000 600000\n")).mensaje.replace(" ", ""))
        // como densa: 201 × 201 no cabe aunque solo tenga 1 entrada
        val e2 = fallo(MatrixMarket.leerDensa("%%MatrixMarket matrix coordinate real general\n201 201 1\n1 1 1\n"))
        assertTrue("201" in e2.mensaje && "200" in e2.mensaje, e2.mensaje)
        // y con un límite propio
        assertTrue("10" in fallo(MatrixMarket.leer("%%MatrixMarket matrix coordinate real general\n5 5 11\n", maxEntradas = 10)).mensaje)
    }

    @Test
    fun `la cabecera se lee sola, sin las entradas`() {
        val c = ok(MatrixMarket.cabecera("%%MatrixMarket matrix coordinate pattern symmetric\n%x\n  10 10 4  \n"))
        assertEquals(10, c.filas)
        assertEquals(4L, c.entradas)
        assertTrue(MatrixMarket.esMatrixMarket("  %%matrixmarket matrix array real general\n1 1\n2\n"))
        assertFalse(MatrixMarket.esMatrixMarket("1;2\n3;4\n"))
    }

    @Test
    fun `Poisson 2D escrito como simetrica ocupa la mitad y a escala 1e-8 y 1e8 vuelve igual`() {
        val p = assertNotNull(Dispersas.poisson2D(20).csr)
        for (escala in doubleArrayOf(1e-8, 1.0, 1e8)) {
            val esc = Coo(p.filas, p.columnas, IntArray(p.nnz) { k -> fila(p, k) }, p.colInd.copyOf(), DoubleArray(p.nnz) { p.valores[it] * escala }).aCsr().csr!!
            val sim = MatrixMarket.escribir(esc, SimetriaMM.SIMETRICA)
            val leida = ok(MatrixMarket.leer(sim))
            assertEquals((p.nnz + p.filas) / 2L, leida.cabecera.entradas)
            for (k in 0 until p.nnz) assertEquals(esc.valores[k], leida.csr.valores[k], 0.0)
        }
    }

    private fun fila(a: Csr, k: Int): Int {
        var i = 0
        while (a.ptrFila[i + 1] <= k) i++
        return i
    }
}
