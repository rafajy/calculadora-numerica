package es.rafael.calcnumerica.nativa.ui.dispersos

import es.rafael.calcnumerica.core.common.Area
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.linalg.SolucionSistema
import es.rafael.calcnumerica.core.sparse.ComparacionDispersos
import es.rafael.calcnumerica.core.sparse.TipoPrecondicionador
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
class DispersosViewModelTest {
    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    private suspend fun DispersosViewModel.resolver(bloque: EntradaDispersa.() -> EntradaDispersa = { this }): SalidaDispersa {
        cambiar(estado.value.entrada.bloque())
        calcular()
        return withTimeout(60_000) { estado.first { !it.enCurso && it.salida != SalidaDispersa.Nada }.salida }
    }

    private fun terminada(s: SalidaDispersa) = assertIs<SalidaDispersa.Terminada>(s)

    private fun exito(s: SalidaDispersa): Resultado.Exito<ConSalidas> = assertIs<Resultado.Exito<ConSalidas>>(terminada(s).resultado, terminada(s).resultado.toString())

    @Test
    fun `por omision se resuelve Poisson 2D con b = A por unos y el error frente a la solucion conocida es pequeno`() = runBlocking<Unit> {
        val vm = DispersosViewModel(SesionCalculo())
        val s = vm.resolver()
        val e = exito(s)
        assertEquals(MetodoId.SPARSE_PCG, e.metodo)
        val info = assertNotNull(terminada(s).info)
        assertEquals(2500, info.filas)
        assertEquals(5 * 2500 - 4 * 50, info.nnz)
        assertTrue(assertNotNull(terminada(s).errorConocido) < 1e-6)
        assertTrue((e.valor as SolucionSistema).x.tamano == 2500)
    }

    @Test
    fun `los cuatro metodos con cada precondicionador valido resuelven el ejemplo y los que no valen dan su error tipado`() = runBlocking<Unit> {
        val vm = DispersosViewModel(SesionCalculo())
        for (m in METODOS_BASE_DISPERSOS) for (p in TipoPrecondicionador.entries) {
            val s = vm.resolver { copy(operacion = m, precondicionador = p, tamano = "12", reinicio = "144") }
            val r = terminada(s).resultado
            if (r is Resultado.Fallo) {
                assertTrue(p == TipoPrecondicionador.ILU0 && (m == MetodoId.SPARSE_PCG || m == MetodoId.SPARSE_MINRES), "$m con $p: ${r.error.mensaje}")
                assertIs<ErrorNumerico.ProblemaIncompatible>(r.error)
            } else {
                assertTrue(assertNotNull(terminada(s).errorConocido) < 1e-5, "$m con $p")
            }
        }
    }

    @Test
    fun `la tridiagonal con constantes o con listas, y una lista de longitud mala es un error`() = runBlocking<Unit> {
        val vm = DispersosViewModel(SesionCalculo())
        val base: EntradaDispersa.() -> EntradaDispersa = { copy(tipoEntrada = TipoEntradaDispersa.TRIDIAGONAL, n = "100", operacion = MetodoId.SPARSE_GMRES, reinicio = "100") }
        assertTrue(assertNotNull(terminada(vm.resolver(base)).errorConocido) < 1e-6)
        val lista = vm.resolver { base().copy(n = "3", diagonal = "4, 5, 6", inferior = "1, 1", superior = "2, 2") }
        assertEquals(3, assertNotNull(terminada(lista).info).filas)
        val mala = vm.resolver { base().copy(n = "4", diagonal = "4, 5, 6", inferior = "-1", superior = "-1") }
        assertIs<ErrorNumerico.ProblemaIncompatible>(assertIs<Resultado.Fallo>(terminada(mala).resultado).error)
    }

    @Test
    fun `la lista COO se resuelve, y una linea mal escrita se senala con su numero`() = runBlocking<Unit> {
        val vm = DispersosViewModel(SesionCalculo())
        val s = vm.resolver { copy(tipoEntrada = TipoEntradaDispersa.COO) }
        assertEquals(3, assertNotNull(terminada(s).info).filas)
        assertTrue(assertNotNull(terminada(s).errorConocido) < 1e-8)
        for ((texto, linea) in listOf("1 1 4\n1 2\n" to 2, "1 1 4\n# comentario\n\nuno 1 2" to 4, "1 1 4\n2 2 abc" to 2)) {
            vm.cambiar(vm.estado.value.entrada.copy(tipoEntrada = TipoEntradaDispersa.COO, coo = texto))
            vm.calcular()
            val err = assertIs<SalidaDispersa.ErrorEntrada>(vm.estado.value.salida).error
            assertEquals(CampoDisperso.COO, err.campo)
            assertEquals(linea, err.linea, texto)
        }
        // una posición fuera de la matriz declarada la rechaza el núcleo
        val fuera = vm.resolver { copy(tipoEntrada = TipoEntradaDispersa.COO, coo = "1 1 4\n3 3 4", cooFilas = "2", cooColumnas = "2") }
        assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(terminada(fuera).resultado).error)
        // una lista COO vacía
        vm.cambiar(vm.estado.value.entrada.copy(coo = "  \n# nada"))
        vm.calcular()
        assertEquals(Motivo.Falta, assertIs<SalidaDispersa.ErrorEntrada>(vm.estado.value.salida).error.motivo)
    }

    @Test
    fun `los campos mal escritos se senalan por su nombre`() = runBlocking<Unit> {
        val vm = DispersosViewModel(SesionCalculo())
        for ((cambio, campo) in listOf(
            EntradaDispersa(tamano = "abc") to CampoDisperso.TAMANO, EntradaDispersa(tamano = "") to CampoDisperso.TAMANO,
            EntradaDispersa(tolerancia = "x") to CampoDisperso.TOLERANCIA, EntradaDispersa(maxIteraciones = "1.5") to CampoDisperso.MAX_ITER,
            EntradaDispersa(operacion = MetodoId.SPARSE_GMRES, reinicio = "m") to CampoDisperso.REINICIO,
            EntradaDispersa(origenB = OrigenB.LISTA, listaB = "1, dos") to CampoDisperso.LISTA_B,
            EntradaDispersa(tipoEntrada = TipoEntradaDispersa.TRIDIAGONAL, n = "tres") to CampoDisperso.N,
            EntradaDispersa(tipoEntrada = TipoEntradaDispersa.TRIDIAGONAL, diagonal = "2, x") to CampoDisperso.DIAGONAL,
            EntradaDispersa(generador = TipoGeneradorDisperso.CONV_DIFUSION, peclet = "") to CampoDisperso.PECLET,
        )) {
            vm.cambiar(cambio)
            vm.calcular()
            assertEquals(campo, assertIs<SalidaDispersa.ErrorEntrada>(vm.estado.value.salida).error.campo, cambio.toString())
        }
        // el reinicio solo se mira si el método lo usa
        val s = vm.resolver { EntradaDispersa(operacion = MetodoId.SPARSE_PCG, reinicio = "m", tamano = "10") }
        terminada(s)
    }

    @Test
    fun `una lista b de otro tamano es un error del nucleo y una de la longitud buena se usa`() = runBlocking<Unit> {
        val vm = DispersosViewModel(SesionCalculo())
        val mala = vm.resolver { copy(tipoEntrada = TipoEntradaDispersa.GENERADOR, generador = TipoGeneradorDisperso.POISSON_1D, tamano = "4", origenB = OrigenB.LISTA, listaB = "1, 2, 3") }
        assertIs<ErrorNumerico.ProblemaIncompatible>(assertIs<Resultado.Fallo>(terminada(mala).resultado).error)
        val buena = vm.resolver { copy(generador = TipoGeneradorDisperso.POISSON_1D, tamano = "4", origenB = OrigenB.LISTA, listaB = "1, 0, 0, 1") }
        val x = (exito(buena).valor as SolucionSistema).x
        assertEquals(1.0, x[0], 1e-8) // por simetría x = (a, a, a, a) con 2a − a = 1
        assertEquals(1.0, x[3], 1e-8)
        assertNull(terminada(buena).errorConocido, "con b escrito no hay solución conocida")
    }

    @Test
    fun `comparar metodos y precondicionadores dan sus tablas`() = runBlocking<Unit> {
        val vm = DispersosViewModel(SesionCalculo())
        val metodos = exito(vm.resolver { copy(operacion = MetodoId.SPARSE_COMPARAR, tamano = "15", reinicio = "225") }).valor
        assertEquals(4, assertIs<ComparacionDispersos>(metodos).comparacion.filas.size)
        val precs = exito(vm.resolver { copy(operacion = MetodoId.SPARSE_COMPARAR_PREC, metodoBase = MetodoId.SPARSE_PCG, tamano = "15") }).valor
        assertEquals(TipoPrecondicionador.entries.toList(), assertIs<ComparacionDispersos>(precs).precondicionadores)
    }

    @Test
    fun `una matriz de 200 mil incognitas cabe y una de dos millones se rechaza por la memoria con un error tipado`() = runBlocking<Unit> {
        val vm = DispersosViewModel(SesionCalculo())
        val grande = vm.resolver { copy(tipoEntrada = TipoEntradaDispersa.TRIDIAGONAL, n = "200000", precondicionador = TipoPrecondicionador.IC0) }
        assertTrue(assertNotNull(terminada(grande).info).nnz == 3 * 200_000 - 2)
        val enorme = vm.resolver { copy(tipoEntrada = TipoEntradaDispersa.TRIDIAGONAL, n = "2000000") }
        assertIs<ErrorNumerico.MemoriaInsuficiente>(assertIs<Resultado.Fallo>(terminada(enorme).resultado).error)
    }

    @Test
    fun `el menu tiene 7 operaciones del area dispersa y cada una pide solo lo que usa`() {
        assertEquals(7, METODOS_DISPERSOS_PUBLICOS.size) // fase 23A: + valores propios (Lanczos)
        assertTrue(METODOS_DISPERSOS_PUBLICOS.all { it.area == Area.SPARSE })
        assertEquals(setOf(MetodoId.SPARSE_GMRES, MetodoId.SPARSE_COMPARAR, MetodoId.SPARSE_COMPARAR_PREC), METODOS_DISPERSOS_PUBLICOS.filter { es.rafael.calcnumerica.core.common.ParametroId.REINICIO_GMRES in it.parametros }.toSet())
        assertEquals(MetodoId.SPARSE_MINRES, DispersosViewModel(SesionCalculo(), MetodoId.SPARSE_MINRES).estado.value.entrada.operacion)
    }

    @Test
    fun `fase 21B - una matriz de un archivo mtx se resuelve sin pasar por la densa y A se exporta como mtx simetrica`() = runBlocking<Unit> {
        val vm = DispersosViewModel(SesionCalculo())
        // sin archivo, la entrada «Archivo» es un error de su campo
        val sin = assertIs<SalidaDispersa.ErrorEntrada>(vm.resolver { copy(tipoEntrada = TipoEntradaDispersa.ARCHIVO) })
        assertEquals(CampoDisperso.ARCHIVO, sin.error.campo)
        assertEquals(Motivo.Falta, sin.error.motivo)
        // Poisson 1D de 300 incógnitas escrita como Matrix Market simétrica (solo el triángulo inferior)
        val p = assertNotNull(es.rafael.calcnumerica.core.sparse.Dispersas.poisson1D(300).csr)
        val texto = es.rafael.calcnumerica.core.csv.MatrixMarket.escribir(p, es.rafael.calcnumerica.core.csv.SimetriaMM.SIMETRICA)
        val leida = assertIs<es.rafael.calcnumerica.core.csv.ResultadoCsv.Ok<es.rafael.calcnumerica.nativa.ui.matrices.MatrizLeida.Dispersa>>(
            es.rafael.calcnumerica.nativa.ui.matrices.ImportarMatriz.dispersa(texto, es.rafael.calcnumerica.core.csv.OpcionesCsv()),
        ).valor
        assertEquals(es.rafael.calcnumerica.nativa.ui.matrices.SimetriaVista.SIMETRICA, leida.vista.simetria)
        assertEquals(898L, leida.vista.nnz)
        vm.usarArchivo("poisson.mtx", leida.csr, leida.vista)
        assertEquals(TipoEntradaDispersa.ARCHIVO, vm.estado.value.entrada.tipoEntrada)
        assertEquals("poisson.mtx", vm.estado.value.entrada.nombreArchivo)
        val s = vm.resolver { copy(precondicionador = TipoPrecondicionador.IC0) }
        exito(s)
        assertEquals(300, assertNotNull(terminada(s).info).filas)
        assertTrue(assertNotNull(terminada(s).errorConocido) < 1e-8)
        // exportar: la misma matriz, simétrica, y vuelve igual
        val (mtx, error) = vm.textoMtx()
        assertNull(error)
        assertTrue(assertNotNull(mtx).startsWith("%%MatrixMarket matrix coordinate real symmetric\n300 300 599\n"), mtx.take(80))
        val otra = assertIs<es.rafael.calcnumerica.core.csv.ResultadoCsv.Ok<es.rafael.calcnumerica.core.csv.MatrizMM>>(es.rafael.calcnumerica.core.csv.MatrixMarket.leer(mtx)).valor.csr
        assertTrue(otra.valores.contentEquals(p.valores) && otra.colInd.contentEquals(p.colInd))
        // la no simétrica (convección-difusión) se exporta como «general»
        vm.cambiar(vm.estado.value.entrada.copy(tipoEntrada = TipoEntradaDispersa.GENERADOR, generador = TipoGeneradorDisperso.CONV_DIFUSION, tamano = "5"))
        assertTrue(assertNotNull(vm.textoMtx().first).startsWith("%%MatrixMarket matrix coordinate real general\n5 5 13\n"))
        // un campo mal escrito no exporta: se señala en el formulario
        vm.cambiar(vm.estado.value.entrada.copy(tamano = "x"))
        assertEquals(null to null, vm.textoMtx())
        assertEquals(CampoDisperso.TAMANO, assertIs<SalidaDispersa.ErrorEntrada>(vm.estado.value.salida).error.campo)
    }

    @Test
    fun `fase 21B - tras un cierre de la app el archivo hay que volver a elegirlo y se dice cual`() = runBlocking<Unit> {
        val vm = DispersosViewModel(SesionCalculo())
        val restaurada = es.rafael.calcnumerica.nativa.ui.Formularios.DISPERSOS.restaurar(
            es.rafael.calcnumerica.nativa.ui.Formularios.DISPERSOS.guardar(EntradaDispersa(tipoEntrada = TipoEntradaDispersa.ARCHIVO, nombreArchivo = "bcsstk01.mtx")),
        )
        vm.cambiar(assertNotNull(restaurada))
        val e = assertIs<SalidaDispersa.ErrorEntrada>(vm.resolver()).error
        assertEquals(CampoDisperso.ARCHIVO, e.campo)
        assertTrue("bcsstk01.mtx" in assertIs<Motivo.Texto>(e.motivo).mensaje)
    }

    @Test
    fun `fase 23A - los valores propios de Poisson 1D por Lanczos, los menores y cerca de sigma, y un sigma mal escrito`() = runBlocking<Unit> {
        val vm = DispersosViewModel(SesionCalculo())
        val e = exito(vm.resolver { copy(operacion = MetodoId.SPARSE_EIGS, generador = TipoGeneradorDisperso.POISSON_1D, tamano = "100", numeroAutovalores = "4", sigma = "") })
        assertEquals(MetodoId.SPARSE_EIGS, e.metodo)
        val r = e.valor as es.rafael.calcnumerica.core.linalg.AutoparesGeneralizados
        for (k in 1..4) assertEquals(4 * Math.sin(k * Math.PI / 202).let { it * it }, r.valores[k - 1], 1e-12)
        val c = exito(vm.resolver { copy(sigma = "2", numeroAutovalores = "2") }).valor as es.rafael.calcnumerica.core.linalg.AutoparesGeneralizados
        assertTrue(c.valores.aArray().all { Math.abs(it - 2.0) < 0.07 }, c.valores.aArray().toList().toString())
        assertEquals(50, c.recuento!!.porDebajo)
        val mal = assertIs<SalidaDispersa.ErrorEntrada>(vm.resolver { copy(sigma = "abc") })
        assertEquals(CampoDisperso.SIGMA, mal.error.campo)
    }
}
