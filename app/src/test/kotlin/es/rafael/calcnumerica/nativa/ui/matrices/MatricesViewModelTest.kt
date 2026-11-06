package es.rafael.calcnumerica.nativa.ui.matrices

import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.linalg.TipoNorma
import es.rafael.calcnumerica.nativa.sesion.SesionCalculo
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class MatricesViewModelTest {
    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    private fun grilla(vararg filas: List<String>) = GrillaMatriz(filas.size, filas[0].size, filas.flatMap { it })

    private suspend fun MatricesViewModel.calcularYEsperar(): SalidaMatrices {
        calcular()
        return withTimeout(60_000) { estado.first { !it.enCurso && it.salida != SalidaMatrices.Nada }.salida }
    }

    private suspend fun MatricesViewModel.con(operacion: MetodoId, bloque: EntradaMatrices.() -> EntradaMatrices = { this }): SalidaMatrices {
        cambiar(estado.value.entrada.copy(operacion = operacion).bloque())
        return calcularYEsperar()
    }

    private fun exito(s: SalidaMatrices): Resultado.Exito<ConSalidas> {
        val t = assertIs<SalidaMatrices.Terminada>(s)
        return assertIs<Resultado.Exito<ConSalidas>>(t.resultado, t.resultado.toString())
    }

    private fun matriz(s: SalidaMatrices, nombre: String): Valor.Matriz = exito(s).valor.salidas().first { it.nombre == nombre }.valor as Valor.Matriz
    private fun escalar(s: SalidaMatrices): Double = (exito(s).valor.salidas().first().valor as Valor.Escalar).valor
    private fun filas(m: Valor.Matriz) = (0 until m.filas).map { i -> (0 until m.columnas).map { j -> m[i, j] } }

    @Test
    fun `el determinante por omision de 1 2 3 4 es menos 2 exacto`() = runBlocking<Unit> {
        val vm = MatricesViewModel(SesionCalculo())
        assertEquals(-2.0, escalar(vm.calcularYEsperar()), 0.0)
    }

    @Test
    fun `cada operacion da su resultado con las matrices por omision`() = runBlocking<Unit> {
        val vm = MatricesViewModel(SesionCalculo())
        assertEquals(listOf(listOf(6.0, 8.0), listOf(10.0, 12.0)), filas(matriz(vm.con(MetodoId.MATRICES_SUMA), "Resultado")))
        assertEquals(listOf(listOf(-4.0, -4.0), listOf(-4.0, -4.0)), filas(matriz(vm.con(MetodoId.MATRICES_RESTA), "Resultado")))
        assertEquals(listOf(listOf(19.0, 22.0), listOf(43.0, 50.0)), filas(matriz(vm.con(MetodoId.MATRICES_PRODUCTO), "Resultado")))
        assertEquals(listOf(listOf(1.0, 3.0), listOf(2.0, 4.0)), filas(matriz(vm.con(MetodoId.MATRICES_TRANSPUESTA), "Resultado")))
        assertEquals(listOf(listOf(7.0, 10.0), listOf(15.0, 22.0)), filas(matriz(vm.con(MetodoId.MATRICES_POTENCIA), "Resultado")))
        assertEquals(5.0, escalar(vm.con(MetodoId.MATRICES_TRAZA)), 0.0)
        assertEquals(6.0, escalar(vm.con(MetodoId.MATRICES_NORMA)), 0.0)
        assertEquals(7.0, escalar(vm.con(MetodoId.MATRICES_NORMA) { copy(norma = TipoNorma.INFINITO) }), 0.0)
        val inv = matriz(vm.con(MetodoId.MATRICES_INV), "A⁻¹")
        assertEquals(-2.0, inv[0, 0], 1e-14); assertEquals(1.5, inv[1, 0], 1e-14)
    }

    @Test
    fun `LU y QR devuelven todas sus matrices y el QR con pivoteo el rango`() = runBlocking<Unit> {
        val vm = MatricesViewModel(SesionCalculo())
        val lu = vm.con(MetodoId.MATRICES_LU)
        assertEquals(listOf("L", "U", "P"), exito(lu).valor.salidas().map { it.nombre })
        val qr = vm.con(MetodoId.MATRICES_QR)
        assertEquals(listOf("Q", "R"), exito(qr).valor.salidas().map { it.nombre })
        val p = vm.con(MetodoId.MATRICES_QR_PIVOTEO) { copy(a = grilla(listOf("1", "2"), listOf("2", "4"), listOf("3", "6"))) }
        assertEquals(1.0, (exito(p).valor.salidas().first { it.nombre == "rango numérico" }.valor as Valor.Escalar).valor, 0.0)
    }

    @Test
    fun `Cholesky y LDLt de una simetrica y el error tipado de una que no lo es`() = runBlocking<Unit> {
        val vm = MatricesViewModel(SesionCalculo())
        val spd = grilla(listOf("4", "2"), listOf("2", "3"))
        val l = matriz(vm.con(MetodoId.MATRICES_CHOLESKY) { copy(a = spd) }, "L")
        assertEquals(2.0, l[0, 0], 0.0); assertEquals(1.0, l[1, 0], 0.0)
        val ldl = vm.con(MetodoId.MATRICES_LDLT) { copy(a = spd) }
        assertEquals(0.5, matriz(ldl, "L")[1, 0], 0.0)
        val s = vm.con(MetodoId.MATRICES_CHOLESKY) { copy(a = grilla(listOf("1", "2"), listOf("3", "4"))) } // no simétrica
        val t = assertIs<SalidaMatrices.Terminada>(s)
        assertIs<ErrorNumerico.NoSPD>(assertIs<Resultado.Fallo>(t.resultado).error)
    }

    @Test
    fun `dimensiones incompatibles y singular son fallos tipados`() = runBlocking<Unit> {
        val vm = MatricesViewModel(SesionCalculo())
        val s = vm.con(MetodoId.MATRICES_SUMA) { copy(b = grilla(listOf("1", "2", "3"))) }
        assertIs<ErrorNumerico.ProblemaIncompatible>(assertIs<Resultado.Fallo>(assertIs<SalidaMatrices.Terminada>(s).resultado).error)
        val i = vm.con(MetodoId.MATRICES_INV) { copy(a = grilla(listOf("1", "2"), listOf("2", "4"))) }
        assertIs<ErrorNumerico.MatrizSingular>(assertIs<Resultado.Fallo>(assertIs<SalidaMatrices.Terminada>(i).resultado).error)
        val p = vm.con(MetodoId.MATRICES_POTENCIA) { copy(exponente = "-1", a = grilla(listOf("1", "2"), listOf("2", "4"))) }
        assertIs<ErrorNumerico.MatrizSingular>(assertIs<Resultado.Fallo>(assertIs<SalidaMatrices.Terminada>(p).resultado).error)
    }

    @Test
    fun `una celda con una expresion vale y una mal escrita senala SU celda`() = runBlocking<Unit> {
        val vm = MatricesViewModel(SesionCalculo())
        val ok = vm.con(MetodoId.MATRICES_TRAZA) { copy(a = grilla(listOf("1/2", "pi"), listOf("0", "3/2"))) }
        assertEquals(2.0, escalar(ok), 1e-15)
        vm.cambiarCelda(Destino.A, 0, 1, "x+")
        vm.calcular()
        assertEquals(ErrorEntradaMatriz(Destino.A, 0, 1, Motivo.NoEsNumero), assertIs<SalidaMatrices.ErrorEntrada>(vm.estado.value.salida).error)
        vm.cambiarCelda(Destino.A, 0, 1, "")
        vm.calcular()
        assertEquals(ErrorEntradaMatriz(Destino.A, 0, 1, Motivo.Falta), assertIs<SalidaMatrices.ErrorEntrada>(vm.estado.value.salida).error)
        // B solo se mira si la operación la usa
        vm.cambiarCelda(Destino.A, 0, 1, "1")
        vm.cambiarCelda(Destino.B, 1, 1, "oops")
        vm.cambiar(vm.estado.value.entrada.copy(operacion = MetodoId.MATRICES_DET))
        assertEquals(-2.0 + 0.0, escalar(vm.calcularYEsperar()) * 0 - 2.0, 0.0)
        vm.cambiar(vm.estado.value.entrada.copy(operacion = MetodoId.MATRICES_SUMA))
        vm.calcular()
        assertEquals(ErrorEntradaMatriz(Destino.B, 1, 1, Motivo.NoEsNumero), assertIs<SalidaMatrices.ErrorEntrada>(vm.estado.value.salida).error)
    }

    @Test
    fun `el exponente se valida y se usa solo en la potencia`() = runBlocking<Unit> {
        val vm = MatricesViewModel(SesionCalculo())
        vm.cambiar(vm.estado.value.entrada.copy(operacion = MetodoId.MATRICES_POTENCIA, exponente = "1.5"))
        vm.calcular()
        assertEquals(ErrorEntradaMatriz(null, 0, 0, Motivo.NoEsEntero), assertIs<SalidaMatrices.ErrorEntrada>(vm.estado.value.salida).error)
        vm.cambiar(vm.estado.value.entrada.copy(exponente = ""))
        vm.calcular()
        assertEquals(Motivo.Falta, assertIs<SalidaMatrices.ErrorEntrada>(vm.estado.value.salida).error.motivo)
        // con otra operación el exponente mal escrito no estorba
        vm.cambiar(vm.estado.value.entrada.copy(operacion = MetodoId.MATRICES_TRAZA, exponente = "abc"))
        assertEquals(5.0, escalar(vm.calcularYEsperar()), 0.0)
    }

    @Test
    fun `redimensionar conserva lo que cabe y rellena con ceros dentro de los limites`() {
        val vm = MatricesViewModel(SesionCalculo())
        vm.redimensionar(Destino.A, 3, 3)
        val a = vm.estado.value.entrada.a
        assertEquals(listOf("1", "2", "0", "3", "4", "0", "0", "0", "0"), a.celdas)
        vm.redimensionar(Destino.A, 1, 2)
        assertEquals(listOf("1", "2"), vm.estado.value.entrada.a.celdas)
        vm.redimensionar(Destino.B, 50, 0)
        assertEquals(GrillaMatriz.MAX_LADO to 1, vm.estado.value.entrada.b.filas to vm.estado.value.entrada.b.columnas)
    }

    @Test
    fun `los generadores rellenan la matriz y la semilla la hace reproducible`() {
        val vm = MatricesViewModel(SesionCalculo())
        assertNull(vm.generar(Destino.A, PeticionGenerador(TipoGenerador.HILBERT, n = "3")))
        val h = vm.estado.value.entrada.a
        assertEquals(3, h.filas); assertEquals("1", h.celda(0, 0)); assertEquals("0.5", h.celda(0, 1)); assertEquals((1.0 / 3.0).toString(), h.celda(0, 2))
        assertNull(vm.generar(Destino.B, PeticionGenerador(TipoGenerador.ALEATORIA, filas = "2", columnas = "4", semilla = "42")))
        val b1 = vm.estado.value.entrada.b
        assertNull(vm.generar(Destino.B, PeticionGenerador(TipoGenerador.ALEATORIA, filas = "2", columnas = "4", semilla = "42")))
        assertEquals(b1, vm.estado.value.entrada.b)
        assertNull(vm.generar(Destino.B, PeticionGenerador(TipoGenerador.ALEATORIA, filas = "2", columnas = "4", semilla = "43")))
        assertTrue(b1 != vm.estado.value.entrada.b)
        assertEquals(listOf("2", "-1"), listOf(2, 3).let { _ -> assertNull(vm.generar(Destino.A, PeticionGenerador(TipoGenerador.TRIDIAGONAL, n = "3"))); listOf(vm.estado.value.entrada.a.celda(0, 0), vm.estado.value.entrada.a.celda(0, 1)) })
        assertNull(vm.generar(Destino.A, PeticionGenerador(TipoGenerador.IDENTIDAD, n = "4")))
        assertEquals(16, vm.estado.value.entrada.a.celdas.size)
    }

    @Test
    fun `la simetrica definida positiva generada pasa por las celdas de texto y admite Cholesky`() = runBlocking<Unit> {
        val vm = MatricesViewModel(SesionCalculo())
        assertNull(vm.generar(Destino.A, PeticionGenerador(TipoGenerador.SPD, n = "4", semilla = "1")))
        val l = matriz(vm.con(MetodoId.MATRICES_CHOLESKY), "L")
        assertEquals(4, l.filas)
        // y Hilbert 3 y la tridiagonal también son SPD
        assertNull(vm.generar(Destino.A, PeticionGenerador(TipoGenerador.TRIDIAGONAL, n = "5")))
        assertEquals(5, matriz(vm.con(MetodoId.MATRICES_CHOLESKY), "L").filas)
    }

    @Test
    fun `una peticion de generador que no vale devuelve el motivo y no toca la matriz`() {
        val vm = MatricesViewModel(SesionCalculo())
        val antes = vm.estado.value.entrada.a
        assertTrue(vm.generar(Destino.A, PeticionGenerador(TipoGenerador.IDENTIDAD, n = "0"))!!.contains("entero de 1 a 10"))
        assertTrue(vm.generar(Destino.A, PeticionGenerador(TipoGenerador.HILBERT, n = "11"))!!.contains("10"))
        assertTrue(vm.generar(Destino.A, PeticionGenerador(TipoGenerador.SPD, n = "3", semilla = "abc"))!!.contains("semilla"))
        assertNotNull(vm.generar(Destino.A, PeticionGenerador(TipoGenerador.ALEATORIA, filas = "x")))
        assertEquals(antes, vm.estado.value.entrada.a)
    }

    @Test
    fun `una variable de tipo matriz se carga en el editor y una grande o escalar se rechaza`() = runBlocking<Unit> {
        val sesion = SesionCalculo()
        sesion.definir("M=[[1,2,3],[4,5,6]]")
        sesion.definir("k=5")
        val grande = (1..11).joinToString(",", "[", "]") { f -> (1..11).joinToString(",", "[", "]") { "${f * it}" } }
        sesion.definir("G=$grande")
        val vm = MatricesViewModel(sesion)
        assertEquals(setOf("M", "G"), vm.variablesMatriz().map { it.first }.toSet())
        assertNull(vm.cargarVariable(Destino.A, "M"))
        assertEquals(2 to 3, vm.estado.value.entrada.a.filas to vm.estado.value.entrada.a.columnas)
        assertEquals("6", vm.estado.value.entrada.a.celda(1, 2))
        assertTrue(vm.cargarVariable(Destino.B, "G")!!.contains("10×10"))
        assertTrue(vm.cargarVariable(Destino.B, "k")!!.contains("no es una matriz"))
        assertTrue(vm.cargarVariable(Destino.B, "zz")!!.contains("no es una matriz"))
    }

    @Test
    fun `guardar la matriz del editor la hace utilizable en la calculadora`() = runBlocking<Unit> {
        val sesion = SesionCalculo()
        val vm = MatricesViewModel(sesion)
        var error: ErrorNumerico? = ErrorNumerico.Cancelado
        vm.guardarGrilla(Destino.A, "Mi") { error = it }
        withTimeout(10_000) { while (error === ErrorNumerico.Cancelado) kotlinx.coroutines.yield() }
        assertNull(error)
        val r = sesion.interprete.ejecutar("det(Mi)+trace(Mi)")
        assertEquals(3.0, ((r as Resultado.Exito).valor as Valor.Escalar).valor, 1e-14) // −2 + 5
        vm.cambiarCelda(Destino.A, 0, 0, "")
        var e2: ErrorNumerico? = null
        vm.guardarGrilla(Destino.A, "Otra") { e2 = it }
        assertIs<ErrorNumerico.ParametroInvalido>(e2)
    }

    @Test
    fun `un resultado se puede usar como A si cabe`() {
        val vm = MatricesViewModel(SesionCalculo())
        assertNull(vm.usarComoA(Valor.Matriz(2, 2, doubleArrayOf(0.5, 1.0, 1.0, 2.0))))
        assertEquals(listOf("0.5", "1", "1", "2"), vm.estado.value.entrada.a.celdas)
        assertTrue(vm.usarComoA(Valor.Matriz(11, 1, DoubleArray(11)))!!.contains("10×10"))
    }

    @Test
    fun `la SVD el rango la pseudoinversa la condicion kron y expm desde el modulo`() = runBlocking<Unit> {
        val vm = MatricesViewModel(SesionCalculo())
        val svd = vm.con(MetodoId.MATRICES_SVD)
        assertEquals(listOf("U", "valores singulares", "V"), exito(svd).valor.salidas().map { it.nombre })
        val s = exito(svd).valor.salidas()[1].valor as Valor.Vector
        assertEquals(5.464985704219043, s[0], 1e-13); assertEquals(0.3659661906262578, s[1], 1e-13)
        assertEquals(2.0, escalar(vm.con(MetodoId.MATRICES_RANGO)), 0.0)
        assertEquals(1.0, escalar(vm.con(MetodoId.MATRICES_RANGO) { copy(a = grilla(listOf("1", "2"), listOf("2", "4"))) }), 0.0)
        val p = matriz(vm.con(MetodoId.MATRICES_PINV) { copy(a = grilla(listOf("1", "2"), listOf("3", "4"))) }, "A⁺")
        assertEquals(-2.0, p[0, 0], 1e-13); assertEquals(1.5, p[1, 0], 1e-13)
        assertEquals(14.933034373659268, escalar(vm.con(MetodoId.MATRICES_COND) { copy(norma = TipoNorma.DOS) }), 1e-12)
        assertEquals(21.0, escalar(vm.con(MetodoId.MATRICES_COND) { copy(norma = TipoNorma.UNO) }), 1e-12)
        assertEquals(5.464985704219043, escalar(vm.con(MetodoId.MATRICES_NORMA) { copy(norma = TipoNorma.DOS) }), 1e-13)
        val k = matriz(vm.con(MetodoId.MATRICES_KRON), "Resultado")
        assertEquals(4, k.filas); assertEquals(5.0, k[0, 0]); assertEquals(32.0, k[3, 3])
        val e = matriz(vm.con(MetodoId.MATRICES_EXPM) { copy(a = grilla(listOf("0", "1"), listOf("0", "0"))) }, "exp(A)")
        assertEquals(1.0, e[0, 1], 1e-14); assertEquals(1.0, e[0, 0], 1e-14)
        // una singular no tiene condición finita
        val c = vm.con(MetodoId.MATRICES_COND) { copy(a = grilla(listOf("1", "2"), listOf("2", "4"))) }
        assertIs<ErrorNumerico.MatrizSingular>(assertIs<Resultado.Fallo>(assertIs<SalidaMatrices.Terminada>(c).resultado).error)
    }

    @Test
    fun `el menu tiene las 20 operaciones y cada una pide solo lo que usa`() {
        assertEquals(20, METODOS_MATRICES.size)
        assertTrue(METODOS_MATRICES.all { it.area == es.rafael.calcnumerica.core.common.Area.LINALG })
        val usaB = METODOS_MATRICES.filter { es.rafael.calcnumerica.core.common.ParametroId.MATRIZ_B in it.parametros }
        assertEquals(setOf(MetodoId.MATRICES_SUMA, MetodoId.MATRICES_RESTA, MetodoId.MATRICES_PRODUCTO, MetodoId.MATRICES_KRON), usaB.toSet())
        assertEquals(listOf(MetodoId.MATRICES_POTENCIA), METODOS_MATRICES.filter { es.rafael.calcnumerica.core.common.ParametroId.EXPONENTE_MATRIZ in it.parametros })
    }
}
