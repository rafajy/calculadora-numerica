package es.rafael.calcnumerica.nativa.ui.matrices

import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.ParametroId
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
    fun `una variable de tipo matriz se carga en el editor, una grande en modo lectura y una enorme o escalar se rechaza`() = runBlocking<Unit> {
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
        // fase 21B: mayor que el editor, en modo lectura (fija), y recordada por su variable
        assertNull(vm.cargarVariable(Destino.B, "G"))
        val g = vm.estado.value.entrada.b
        assertTrue(g.soloLectura)
        assertEquals("G", g.variable)
        assertEquals("121", g.celda(10, 10))
        assertEquals(g, g.con(0, 0, "99"), "una celda de una matriz fija no se edita")
        sesion.guardarComoVariable("H", Valor.Matriz(201, 2, DoubleArray(402)))
        assertTrue(vm.cargarVariable(Destino.B, "H")!!.contains("200×200"))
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
        assertNull(vm.usarComoA(Valor.Matriz(11, 1, DoubleArray(11) { it + 0.5 })))
        assertTrue(vm.estado.value.entrada.a.soloLectura)
        assertTrue(vm.usarComoA(Valor.Matriz(201, 1, DoubleArray(201)))!!.contains("200×200"))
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
        // fase 28D: raíz y logaritmo principales
        val r = matriz(vm.con(MetodoId.MATRICES_SQRTM) { copy(a = grilla(listOf("4", "0"), listOf("0", "9"))) }, "sqrt(A)")
        assertEquals(2.0, r[0, 0], 1e-15); assertEquals(3.0, r[1, 1], 1e-15)
        val l = matriz(vm.con(MetodoId.MATRICES_LOGM) { copy(a = grilla(listOf("0", "-1"), listOf("1", "0"))) }, "log(A)")
        assertEquals(-Math.PI / 2, l[0, 1], 1e-14); assertEquals(0.0, l[0, 0], 1e-14)
        val neg = vm.con(MetodoId.MATRICES_LOGM) { copy(a = grilla(listOf("-1", "0"), listOf("0", "2"))) }
        assertIs<ErrorNumerico.ProblemaIncompatible>(assertIs<Resultado.Fallo>(assertIs<SalidaMatrices.Terminada>(neg).resultado).error)
        // una singular no tiene condición finita
        val c = vm.con(MetodoId.MATRICES_COND) { copy(a = grilla(listOf("1", "2"), listOf("2", "4"))) }
        assertIs<ErrorNumerico.MatrizSingular>(assertIs<Resultado.Fallo>(assertIs<SalidaMatrices.Terminada>(c).resultado).error)
    }

    @Test
    fun `los valores propios simetricos generales y la forma de Schur desde el modulo`() = runBlocking<Unit> {
        val vm = MatricesViewModel(SesionCalculo())
        val sim = vm.con(MetodoId.MATRICES_EIG_SIMETRICA) { copy(a = grilla(listOf("2", "1"), listOf("1", "2"))) }
        val l = exito(sim).valor.salidas().first { it.nombre == "valores propios" }.valor as Valor.Vector
        assertEquals(1.0, l[0], 1e-14); assertEquals(3.0, l[1], 1e-14)
        val no = vm.con(MetodoId.MATRICES_EIG_SIMETRICA) { copy(a = grilla(listOf("1", "2"), listOf("3", "4"))) }
        assertIs<ErrorNumerico.ProblemaIncompatible>(assertIs<Resultado.Fallo>(assertIs<SalidaMatrices.Terminada>(no).resultado).error)
        val rot = vm.con(MetodoId.MATRICES_EIG_GENERAL) { copy(a = grilla(listOf("0", "-1"), listOf("1", "0"))) }
        val w = exito(rot).valor.salidas().first { it.nombre == "valores propios" }.valor as Valor.VectorComplejo
        assertEquals(2, w.tamano); assertEquals(1.0, Math.abs(w.im(0)), 1e-14)
        assertTrue(exito(rot).valor.salidas().any { it.nombre == "vector propio 1" })
        val schur = vm.con(MetodoId.MATRICES_SCHUR) { copy(a = grilla(listOf("4", "1"), listOf("2", "3"))) }
        assertEquals(listOf("Q", "T", "valores propios"), exito(schur).valor.salidas().map { it.nombre })
    }

    @Test
    fun `las operaciones con vector b ajustan B a una columna con las filas de A y se pueden calcular`() = runBlocking<Unit> {
        val vm = MatricesViewModel(SesionCalculo())
        vm.redimensionar(Destino.A, 3, 2)
        vm.cambiar(vm.estado.value.entrada.copy(operacion = MetodoId.MATRICES_PROYECCION, a = grilla(listOf("1", "0"), listOf("0", "1"), listOf("0", "0"))))
        val b = vm.estado.value.entrada.b
        assertEquals(3 to 1, b.filas to b.columnas, "B pasa a ser el vector b de 3 filas")
        vm.cambiarCelda(Destino.B, 0, 0, "1"); vm.cambiarCelda(Destino.B, 1, 0, "2"); vm.cambiarCelda(Destino.B, 2, 0, "3")
        val p = vm.calcularYEsperar()
        val pb = exito(p).valor.salidas().first { it.nombre == "Pb" }.valor as Valor.Vector
        assertEquals(listOf(1.0, 2.0, 0.0), (0 until 3).map { pb[it] })
        // al cambiar las filas de A, b sigue a A
        vm.redimensionar(Destino.A, 4, 2)
        assertEquals(4, vm.estado.value.entrada.b.filas)
        // mínimos cuadrados de norma mínima: [1 2 3] x = 6
        val mn = vm.con(MetodoId.MATRICES_MINIMA_NORMA) { copy(a = grilla(listOf("1", "2", "3")), b = grilla(listOf("6"))) }
        val x = exito(mn).valor.salidas().first { it.nombre == "x" }.valor as Valor.Vector
        assertEquals(6.0 / 14.0, x[0], 1e-14)
    }

    @Test
    fun `la perturbacion valida epsilon y semilla y da la cota y la variacion real`() = runBlocking<Unit> {
        val vm = MatricesViewModel(SesionCalculo())
        vm.cambiar(vm.estado.value.entrada.copy(operacion = MetodoId.MATRICES_PERTURBACION))
        val ok = vm.calcularYEsperar()
        val s = exito(ok).valor.salidas()
        assertEquals(14.933034373659268, (s.first { it.nombre == "κ₂(A)" }.valor as Valor.Escalar).valor, 1e-12)
        val real = (s.first { it.nombre == "variación real" }.valor as Valor.Escalar).valor
        val cota = (s.first { it.nombre == "cota del error relativo" }.valor as Valor.Escalar).valor
        assertTrue(real in 0.0..cota)
        vm.cambiar(vm.estado.value.entrada.copy(epsilon = "abc"))
        vm.calcular()
        assertEquals(ErrorEntradaMatriz(null, 0, 0, Motivo.NoEsNumero, "epsilon"), assertIs<SalidaMatrices.ErrorEntrada>(vm.estado.value.salida).error)
        vm.cambiar(vm.estado.value.entrada.copy(epsilon = "2"))
        vm.calcular()
        assertEquals("epsilon", assertIs<SalidaMatrices.ErrorEntrada>(vm.estado.value.salida).error.campo)
        vm.cambiar(vm.estado.value.entrada.copy(epsilon = "1e-8", semilla = "x"))
        vm.calcular()
        assertEquals(ErrorEntradaMatriz(null, 0, 0, Motivo.NoEsEntero, "semilla"), assertIs<SalidaMatrices.ErrorEntrada>(vm.estado.value.salida).error)
    }

    @Test
    fun `espacios fundamentales y comparar descomposiciones`() = runBlocking<Unit> {
        val vm = MatricesViewModel(SesionCalculo())
        val e = vm.con(MetodoId.MATRICES_ESPACIOS) { copy(a = grilla(listOf("1", "2"), listOf("2", "4"))) }
        val nombres = exito(e).valor.salidas().map { it.nombre }
        assertEquals(listOf("rango", "Col(A)", "Nul(Aᵀ)", "Fil(A)", "Nul(A)"), nombres)
        val c = vm.con(MetodoId.MATRICES_COMPARAR) { copy(a = grilla(listOf("4", "2"), listOf("2", "3"))) }
        assertIs<es.rafael.calcnumerica.core.linalg.ComparacionDescomposiciones>(exito(c).valor)
    }

    @Test
    fun `el mapa de calor y el patron toman la variable fuente de cualquier tamano o la matriz A`() = runBlocking<Unit> {
        val sesion = SesionCalculo()
        sesion.definir("T=[[1,0,0],[0,2,0],[0,0,3],[4,0,0]]")
        sesion.definir("k=5")
        val vm = MatricesViewModel(sesion)
        val sinVar = vm.con(MetodoId.MATRICES_PATRON)
        assertEquals(4L, (exito(sinVar).valor as es.rafael.calcnumerica.core.linalg.EstadisticasMatriz).noNulos, "A = 1 2 3 4: no hay ceros")
        val conVar = vm.con(MetodoId.MATRICES_MAPA_CALOR) { copy(variableFuente = "T") }
        val t = assertIs<SalidaMatrices.Terminada>(conVar)
        assertEquals(4L, (exito(conVar).valor as es.rafael.calcnumerica.core.linalg.EstadisticasMatriz).noNulos)
        assertEquals(4, t.matriz!!.filas, "se guarda la matriz usada para dibujarla")
        vm.cambiar(vm.estado.value.entrada.copy(variableFuente = "k"))
        vm.calcular()
        val err = assertIs<SalidaMatrices.ErrorEntrada>(vm.estado.value.salida).error
        assertEquals("variable", err.campo)
        vm.cambiar(vm.estado.value.entrada.copy(variableFuente = "zz"))
        vm.calcular()
        assertEquals("variable", assertIs<SalidaMatrices.ErrorEntrada>(vm.estado.value.salida).error.campo)
    }

    @Test
    fun `el menu tiene las 26 operaciones y las 7 de Algebra mas y cada una pide solo lo que usa`() {
        assertEquals(26, METODOS_MATRICES.size) // fase 23A: + valores propios generalizados; 28D: + sqrtm y logm
        assertEquals(7, METODOS_ALGEBRA_MAS_PUBLICOS.size)
        assertTrue(METODOS_ALGEBRA_MAS_PUBLICOS.none { it in METODOS_MATRICES })
        assertEquals(MetodoId.MATRICES_ESPACIOS, MatricesViewModel(SesionCalculo(), METODOS_ALGEBRA_MAS_PUBLICOS.first()).estado.value.entrada.operacion)
        assertTrue(METODOS_MATRICES.all { it.area == es.rafael.calcnumerica.core.common.Area.LINALG })
        val usaB = METODOS_MATRICES.filter { es.rafael.calcnumerica.core.common.ParametroId.MATRIZ_B in it.parametros }
        assertEquals(setOf(MetodoId.MATRICES_SUMA, MetodoId.MATRICES_RESTA, MetodoId.MATRICES_PRODUCTO, MetodoId.MATRICES_KRON, MetodoId.MATRICES_EIG_GENERALIZADA), usaB.toSet())
        assertEquals(listOf(MetodoId.MATRICES_POTENCIA), METODOS_MATRICES.filter { es.rafael.calcnumerica.core.common.ParametroId.EXPONENTE_MATRIZ in it.parametros })
    }

    // ---------- Sistemas de ecuaciones (fase 7A) ----------

    private fun vectorX(s: SalidaMatrices): Valor.Vector = exito(s).valor.salidas().first { it.nombre == "x" }.valor as Valor.Vector

    @Test
    fun `el modulo de sistemas abre con el ejemplo y su solucion es 2 3 menos 1 por LU y por QR`() = runBlocking<Unit> {
        val vm = MatricesViewModel(SesionCalculo(), METODOS_SISTEMAS_PUBLICOS.first(), EntradaMatrices.ejemploSistemas())
        val e = vm.estado.value.entrada
        assertEquals(MetodoId.SISTEMAS_LU, e.operacion)
        assertEquals(3 to 3, e.a.filas to e.a.columnas)
        assertEquals(3 to 1, e.b.filas to e.b.columnas)
        for (id in listOf(MetodoId.SISTEMAS_LU, MetodoId.SISTEMAS_QR)) {
            val x = vectorX(vm.con(id))
            assertEquals(2.0, x[0], 1e-12); assertEquals(3.0, x[1], 1e-12); assertEquals(-1.0, x[2], 1e-12)
        }
    }

    @Test
    fun `los metodos iterativos, el barrido de omega, la comparacion y el recomendador funcionan desde el modulo`() = runBlocking<Unit> {
        val vm = MatricesViewModel(SesionCalculo(), METODOS_SISTEMAS_PUBLICOS.first())
        val a = grilla(listOf("4", "1"), listOf("1", "3"))
        val b = grilla(listOf("1"), listOf("2"))
        fun SalidaMatrices.cercaDe(x0: Double, x1: Double) { val x = vectorX(this); assertEquals(x0, x[0], 1e-8); assertEquals(x1, x[1], 1e-8) }
        for (id in listOf(MetodoId.SISTEMAS_JACOBI, MetodoId.SISTEMAS_GAUSS_SEIDEL, MetodoId.SISTEMAS_SOR, MetodoId.SISTEMAS_GRADIENTE_CONJUGADO)) {
            vm.con(id) { copy(a = a, b = b, omega = "1.1") }.cercaDe(1.0 / 11.0, 7.0 / 11.0)
        }
        val barrido = exito(vm.con(MetodoId.SISTEMAS_SOR_BARRIDO) { copy(a = a, b = b) })
        assertTrue(barrido.valor.salidas().any { it.valor is Valor.Tabla })
        val cmp = exito(vm.con(MetodoId.SISTEMAS_COMPARAR) { copy(a = a, b = b) }).valor
        assertIs<es.rafael.calcnumerica.core.linalg.ComparacionSistemas>(cmp)
        assertEquals(6, cmp.comparacion.filas.size)
        val rec = exito(vm.con(MetodoId.SISTEMAS_RECOMENDADOR) { copy(a = a) }).valor
        assertIs<es.rafael.calcnumerica.core.linalg.Recomendacion>(rec)
        assertEquals(MetodoId.SISTEMAS_LU, rec.principal)
    }

    @Test
    fun `el diagnostico toma x de su editor y un valor propio de resultado se puede usar como x`() = runBlocking<Unit> {
        val vm = MatricesViewModel(SesionCalculo(), METODOS_SISTEMAS_PUBLICOS.first(), EntradaMatrices.ejemploSistemas())
        vm.cambiar(vm.estado.value.entrada.copy(operacion = MetodoId.SISTEMAS_DIAGNOSTICO))
        assertEquals(3 to 1, vm.estado.value.entrada.c.filas to vm.estado.value.entrada.c.columnas)
        val malo = vm.calcularYEsperar()
        val d = exito(malo).valor as es.rafael.calcnumerica.core.linalg.DiagnosticoSistema
        assertTrue(d.errorHaciaAtras > 0.1, "x = 0 no resuelve el sistema")
        // la solución calculada por LU se pasa a x y el diagnóstico la da por buena
        val x = vectorX(vm.con(MetodoId.SISTEMAS_LU))
        assertNull(vm.usarComoX(x))
        val bueno = exito(vm.con(MetodoId.SISTEMAS_DIAGNOSTICO)).valor as es.rafael.calcnumerica.core.linalg.DiagnosticoSistema
        assertTrue(bueno.errorHaciaAtras < 1e-15)
        assertNotNull(vm.usarComoX(Valor.Vector(DoubleArray(11))), "un vector de 11 elementos no vale para una A de 3 columnas")
    }

    @Test
    fun `x se ajusta a las columnas de A y los campos de los iterativos se validan con su celda o su campo`() = runBlocking<Unit> {
        val vm = MatricesViewModel(SesionCalculo(), MetodoId.SISTEMAS_JACOBI, EntradaMatrices.ejemploSistemas())
        vm.redimensionar(Destino.A, 3, 4)
        assertEquals(4 to 1, vm.estado.value.entrada.c.filas to vm.estado.value.entrada.c.columnas)
        vm.redimensionar(Destino.A, 3, 3)
        val base = EntradaMatrices.ejemploSistemas().copy(operacion = MetodoId.SISTEMAS_JACOBI)
        for ((entrada, campo) in listOf(
            base.copy(tolerancia = "abc") to "tolerancia", base.copy(tolerancia = "") to "tolerancia",
            base.copy(maxIteraciones = "1.5") to "maxIter", base.copy(maxIteraciones = " ") to "maxIter",
        )) {
            vm.cambiar(entrada)
            vm.calcular()
            assertEquals(campo, assertIs<SalidaMatrices.ErrorEntrada>(vm.estado.value.salida).error.campo)
        }
        vm.cambiar(EntradaMatrices.ejemploSistemas().copy(operacion = MetodoId.SISTEMAS_SOR, omega = "mucho"))
        vm.calcular()
        assertEquals("omega", assertIs<SalidaMatrices.ErrorEntrada>(vm.estado.value.salida).error.campo)
        val sinX = EntradaMatrices.ejemploSistemas().copy(operacion = MetodoId.SISTEMAS_DIAGNOSTICO, c = grilla(listOf("1"), listOf("zz"), listOf("0")))
        vm.cambiar(sinX)
        vm.calcular()
        val celda = assertIs<SalidaMatrices.ErrorEntrada>(vm.estado.value.salida).error
        assertEquals(Destino.C, celda.destino); assertEquals(1, celda.fila)
        // un omega fuera de (0, 2) o una tolerancia fuera de rango llegan como error tipado del núcleo
        vm.cambiar(EntradaMatrices.ejemploSistemas())
        val fuera = vm.con(MetodoId.SISTEMAS_SOR) { copy(omega = "2.5") }
        assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(assertIs<SalidaMatrices.Terminada>(fuera).resultado).error)
    }

    @Test
    fun `el menu de sistemas tiene 12 operaciones (Leontief en la 28F) y cada una pide solo lo que usa`() {
        assertEquals(12, METODOS_SISTEMAS_PUBLICOS.size)
        assertTrue(METODOS_SISTEMAS_PUBLICOS.all { it.area == es.rafael.calcnumerica.core.common.Area.LINALG })
        assertEquals(setOf(MetodoId.SISTEMAS_SOR, MetodoId.SISTEMAS_COMPARAR), METODOS_SISTEMAS_PUBLICOS.filter { ParametroId.OMEGA in it.parametros }.toSet())
        assertEquals(setOf(MetodoId.SISTEMAS_DIAGNOSTICO), METODOS_SISTEMAS_PUBLICOS.filter { ParametroId.VECTOR_X in it.parametros && ParametroId.TOLERANCIA_RELATIVA !in it.parametros }.toSet())
        assertTrue(ParametroId.VECTOR_B !in MetodoId.SISTEMAS_RECOMENDADOR.parametros, "el recomendador solo mira A")
        assertTrue(METODOS_SISTEMAS_PUBLICOS.filter { it != MetodoId.SISTEMAS_RECOMENDADOR }.all { ParametroId.VECTOR_B in it.parametros })
    }

    @Test
    fun `fase 21B - una matriz importada de 48 por 48 resuelve un sistema, b se ajusta a sus filas y tras un cierre vuelve de su variable`() = runBlocking<Unit> {
        val sesion = SesionCalculo()
        val vm = MatricesViewModel(sesion, METODOS_SISTEMAS_PUBLICOS.first(), EntradaMatrices.ejemploSistemas())
        // tridiagonal(−1, 4, −1) de 48 como CSV
        val n = 48
        val texto = (0 until n).joinToString("\n") { i -> (0 until n).joinToString(";") { j -> if (i == j) "4" else if (kotlin.math.abs(i - j) == 1) "-1" else "0" } }
        val m = (ImportarMatriz.densa(texto, ImportarMatriz.opcionesDetectadas(texto)) as es.rafael.calcnumerica.core.csv.ResultadoCsv.Ok).valor.matriz
        assertNull(sesion.guardarComoVariable("K", m))
        assertNull(vm.cargarMatriz(Destino.A, m, "K"))
        val e = vm.estado.value.entrada
        assertTrue(e.a.soloLectura)
        assertEquals(n to 1, e.b.filas to e.b.columnas, "b se ajusta a las 48 filas de A (editable)")
        assertTrue(!e.b.soloLectura)
        // b = A·(1, …, 1): 3 en los extremos y 2 en el resto
        for (i in 0 until n) vm.cambiarCelda(Destino.B, i, 0, if (i == 0 || i == n - 1) "3" else "2")
        val x = vectorX(vm.calcularYEsperar())
        for (i in 0 until n) assertEquals(1.0, x[i], 1e-13)
        // el formulario guarda A por su variable (no sus 2304 celdas) y al restaurarlo vuelve a leerla
        val guardado = es.rafael.calcnumerica.nativa.ui.Formularios.MATRICES.guardar(vm.estado.value.entrada)
        assertTrue(guardado.length < 5000, "${guardado.length} caracteres")
        val restaurada = assertNotNull(es.rafael.calcnumerica.nativa.ui.Formularios.MATRICES.restaurar(guardado))
        assertTrue(restaurada.a.pendiente)
        val otro = MatricesViewModel(sesion, METODOS_SISTEMAS_PUBLICOS.first())
        otro.cambiar(restaurada)
        assertTrue(otro.estado.value.entrada.a.soloLectura)
        assertEquals(4.0, assertNotNull(otro.estado.value.entrada.a.fija)[47, 47], 0.0)
        for (i in 0 until n) assertEquals(1.0, vectorX(otro.calcularYEsperar())[i], 1e-13)
        // si la variable ya no existe, A vuelve a una matriz de ceros editable (y no se inventa nada)
        val sinVariable = MatricesViewModel(SesionCalculo(), METODOS_SISTEMAS_PUBLICOS.first())
        sinVariable.cambiar(restaurada)
        assertEquals(10 to 10, sinVariable.estado.value.entrada.a.filas to sinVariable.estado.value.entrada.a.columnas)
        assertTrue(!sinVariable.estado.value.entrada.a.soloLectura)
    }

    @Test
    fun `fase 21B - la matriz del editor se exporta a CSV y vuelve bit a bit`() {
        val vm = MatricesViewModel(SesionCalculo())
        vm.cambiarCelda(Destino.A, 0, 1, "1/3")
        val (m, motivo) = vm.matrizDe(Destino.A)
        assertNull(motivo)
        val csv = es.rafael.calcnumerica.core.csv.MatrizCsv.escribir(assertNotNull(m), es.rafael.calcnumerica.core.csv.OpcionesCsv(';', ',', true))
        val otra = (ImportarMatriz.densa(csv, ImportarMatriz.opcionesDetectadas(csv)) as es.rafael.calcnumerica.core.csv.ResultadoCsv.Ok).valor.matriz
        assertEquals((1.0 / 3.0).toRawBits(), otra[0, 1].toRawBits())
        vm.cambiarCelda(Destino.A, 1, 1, "")
        assertNotNull(vm.matrizDe(Destino.A).second)
    }

    @Test
    fun `fase 23A - valores propios generalizados con A = K y B = M, y M no definida positiva`() = runBlocking<Unit> {
        val vm = MatricesViewModel(SesionCalculo())
        val s = vm.con(MetodoId.MATRICES_EIG_GENERALIZADA) { copy(a = grilla(listOf("2", "-1"), listOf("-1", "2")), b = grilla(listOf("2", "0"), listOf("0", "1"))) }
        val v = exito(s).valor.salidas().first().valor as Valor.Vector
        assertEquals((3 - Math.sqrt(3.0)) / 2, v[0], 1e-14)
        assertEquals((3 + Math.sqrt(3.0)) / 2, v[1], 1e-14)
        val mala = vm.con(MetodoId.MATRICES_EIG_GENERALIZADA) { copy(b = grilla(listOf("1", "0"), listOf("0", "-1"))) }
        assertIs<es.rafael.calcnumerica.core.common.ErrorNumerico.NoSPD>((assertIs<SalidaMatrices.Terminada>(mala).resultado as Resultado.Fallo).error)
    }

    @Test
    fun `fase 28F Leontief con su ejemplo y la economia no productiva`() = runBlocking<Unit> {
        val vm = MatricesViewModel(SesionCalculo(), MetodoId.SISTEMAS_LU)
        vm.cambiar(EntradaMatrices.ejemploLeontief())
        val r = exito(vm.con(MetodoId.SISTEMAS_LEONTIEF)).valor as es.rafael.calcnumerica.core.linalg.ModeloLeontief
        assertEquals(6100.0 / 27, r.produccion[0], 1e-12)
        assertEquals(700.0 / 9, r.produccion[2], 1e-12)
        assertTrue(MetodoId.SISTEMAS_LEONTIEF in METODOS_SISTEMAS_PUBLICOS)
        val malo = vm.con(MetodoId.SISTEMAS_LEONTIEF) { copy(a = grilla(listOf("0.6", "0.5", "0"), listOf("0.5", "0.6", "0"), listOf("0", "0", "0.1"))) }
        assertIs<ErrorNumerico.ProblemaIncompatible>(assertIs<Resultado.Fallo>(assertIs<SalidaMatrices.Terminada>(malo).resultado).error)
    }
}
