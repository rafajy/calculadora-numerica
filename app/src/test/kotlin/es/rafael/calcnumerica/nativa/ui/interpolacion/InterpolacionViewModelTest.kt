package es.rafael.calcnumerica.nativa.ui.interpolacion

import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.interp.ResultadoInterpolacion
import es.rafael.calcnumerica.nativa.sesion.SesionCalculo
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
import kotlinx.coroutines.CompletableDeferred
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
class InterpolacionViewModelTest {
    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    private suspend fun InterpolacionViewModel.resolver(entrada: EntradaInterp): SalidaInterp {
        cambiar(entrada)
        calcular()
        return withTimeout(60_000) { estado.first { !it.enCurso && it.salida != SalidaInterp.Nada }.salida }
    }

    private fun terminada(s: SalidaInterp) = assertIs<SalidaInterp.Terminada>(s)

    private fun exito(s: SalidaInterp): ResultadoInterpolacion =
        assertIs<Resultado.Exito<ConSalidas>>(terminada(s).resultado, terminada(s).resultado.toString()).valor as ResultadoInterpolacion

    private suspend fun InterpolacionViewModel.guardarFuncion(nombre: String): ErrorNumerico? {
        val d = CompletableDeferred<ErrorNumerico?>()
        guardarComoFuncion(nombre) { d.complete(it) }
        return withTimeout(10_000) { d.await() }
    }

    @Test
    fun `el ejemplo de Newton da 4,75 y se guarda como funcion que la calculadora evalua igual`() = runBlocking<Unit> {
        val sesion = SesionCalculo()
        val vm = InterpolacionViewModel(sesion)
        vm.ejemplo()
        val s = vm.resolver(vm.estado.value.entrada)
        assertEquals(4.75, exito(s).valores[0])
        val p = assertNotNull(terminada(s).presentacion)
        assertEquals(listOf("p(x) = 1 + 2·x + 1·x·(x − 1)"), p.formula)
        assertNotNull(p.escena)
        assertNull(vm.guardarFuncion("p"))
        val v = sesion.interprete.ejecutar("p(1.5)")
        assertEquals(4.75, (assertIs<Resultado.Exito<Valor>>(v).valor as Valor.Escalar).valor)
    }

    @Test
    fun `el spline se guarda como funcion tabulada que se llama igual`() = runBlocking<Unit> {
        val sesion = SesionCalculo()
        val vm = InterpolacionViewModel(sesion)
        vm.cambiar(vm.estado.value.entrada.copy(metodo = MetodoId.INTERP_SPLINE))
        vm.ejemplo()
        val s = vm.resolver(vm.estado.value.entrada)
        val r = exito(s)
        val p = assertNotNull(terminada(s).presentacion)
        assertTrue(p.esSpline)
        assertNull(p.expresion)
        assertEquals(5, p.formula.size) // un tramo por línea
        assertTrue(p.formula[0].startsWith("S₁(x) = "))
        assertTrue(p.formula[0].contains(',')) // la coma decimal de la app
        assertNull(vm.guardarFuncion("s"))
        val v = sesion.interprete.ejecutar("s(2.5)")
        assertEquals(r.valores[0], (assertIs<Resultado.Exito<Valor>>(v).valor as Valor.Escalar).valor)
    }

    @Test
    fun `Hermite pide tres columnas y se guarda como polinomio`() = runBlocking<Unit> {
        val sesion = SesionCalculo()
        val vm = InterpolacionViewModel(sesion)
        val e = EntradaInterp(metodo = MetodoId.INTERP_HERMITE, puntos = "0, 0\n1, 1")
        val err = assertIs<SalidaInterp.ErrorEntrada>(vm.resolver(e))
        assertEquals(CampoInterp.PUNTOS, err.campo)
        assertTrue((err.motivo as Motivo.Texto).mensaje.contains("3 valores"))
        vm.ejemplo()
        assertEquals(0.125, exito(vm.resolver(vm.estado.value.entrada)).valores[0], 1e-15)
        assertNull(vm.guardarFuncion("h"))
        assertEquals(0.343, (sesion.interprete.ejecutar("h(0.7)") as Resultado.Exito<Valor>).valor.let { (it as Valor.Escalar).valor }, 1e-15)
    }

    @Test
    fun `los datos pueden venir de una variable (tabla de un CSV) y las expresiones valen como numeros`() = runBlocking<Unit> {
        val sesion = SesionCalculo()
        assertNull(sesion.guardarComoVariable("d", Valor.Tabla(listOf("x", "y"), listOf(doubleArrayOf(0.0, 1.0), doubleArrayOf(1.0, 3.0), doubleArrayOf(2.0, 7.0)))))
        val vm = InterpolacionViewModel(sesion)
        assertEquals(4.75, exito(vm.resolver(EntradaInterp(metodo = MetodoId.INTERP_LAGRANGE, fuente = FuenteDatos.VARIABLE, variable = "d", evaluar = "3/2"))).valores[0], 1e-15)
        // manual con expresiones, espacios como separador y comentarios
        val r = exito(vm.resolver(EntradaInterp(puntos = "# x  y\n0 1\n1 3\n\n2 2^2+3", evaluar = "1.5, pi")))
        assertEquals(4.75, r.valores[0])
        assertEquals(2, r.valores.size)
        // fallos con el campo culpable
        assertEquals(CampoInterp.VARIABLE, assertIs<SalidaInterp.ErrorEntrada>(vm.resolver(EntradaInterp(fuente = FuenteDatos.VARIABLE, variable = "nada"))).campo)
        assertEquals(CampoInterp.EVALUAR, assertIs<SalidaInterp.ErrorEntrada>(vm.resolver(EntradaInterp(puntos = "0, 1\n1, 2", evaluar = "1, abc"))).campo)
        assertEquals(Motivo.Falta, assertIs<SalidaInterp.ErrorEntrada>(vm.resolver(EntradaInterp(puntos = "  \n"))).motivo)
        val mal = assertIs<SalidaInterp.ErrorEntrada>(vm.resolver(EntradaInterp(puntos = "0, 1\n1, x")))
        assertTrue((mal.motivo as Motivo.Texto).mensaje.startsWith("línea 2"))
    }

    @Test
    fun `datos no validos son un fallo del metodo con su motivo`() = runBlocking<Unit> {
        val vm = InterpolacionViewModel(SesionCalculo())
        val f = assertIs<Resultado.Fallo>(terminada(vm.resolver(EntradaInterp(puntos = "0, 1\n0, 2"))).resultado)
        assertTrue(f.error.mensaje.contains("repetida"))
        val g = assertIs<Resultado.Fallo>(terminada(vm.resolver(EntradaInterp(metodo = MetodoId.INTERP_SPLINE, puntos = "0, 1\n1, 2", evaluar = "5"))).resultado)
        assertTrue(g.error.mensaje.contains("dominio"))
        assertNull(terminada(vm.resolver(EntradaInterp(puntos = "0, 1\n0, 2"))).presentacion)
        assertIs<ErrorNumerico.ParametroInvalido>(vm.guardarFuncion("q"))
    }

    @Test
    fun `importar un CSV guarda la variable y la toma como datos`() = runBlocking<Unit> {
        val sesion = SesionCalculo()
        val vm = InterpolacionViewModel(sesion)
        val d = CompletableDeferred<ErrorNumerico?>()
        vm.guardarDatosImportados("medidas", Valor.Tabla(listOf("x", "y"), listOf(doubleArrayOf(0.0, 0.0), doubleArrayOf(1.0, 2.0)))) { d.complete(it) }
        assertNull(withTimeout(10_000) { d.await() })
        assertEquals(FuenteDatos.VARIABLE, vm.estado.value.entrada.fuente)
        assertEquals("medidas", vm.estado.value.entrada.variable)
        assertEquals(1.0, exito(vm.resolver(vm.estado.value.entrada.copy(evaluar = "0.5"))).valores[0])
    }
}
