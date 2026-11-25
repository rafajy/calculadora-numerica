package es.rafael.calcnumerica.nativa.ui.iteraciones

import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.expr.Interprete
import es.rafael.calcnumerica.core.series.Bifurcacion
import es.rafael.calcnumerica.core.series.Orbita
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
import kotlin.math.sqrt
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Módulo Iteraciones (fase 19H). */
@OptIn(ExperimentalCoroutinesApi::class)
class IteracionesViewModelTest {
    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    private fun fallo(e: EntradaIteraciones, contexto: Contexto = Contexto()) = assertNotNull(InterpreteIteraciones.planear(e, contexto).second)

    @Test
    fun `cada campo con error se senala`() {
        val g = EntradaIteraciones(funcion = "r*x*(1-x)")
        assertEquals(CampoIteracion.FUNCION, fallo(g.copy(funcion = "")).campo)
        assertEquals(Motivo.Falta, fallo(g.copy(funcion = " ")).motivo)
        assertEquals(CampoIteracion.FUNCION, fallo(g.copy(funcion = "x +* 2")).campo)
        assertEquals(CampoIteracion.FUNCION, fallo(g.copy(funcion = "q*x")).campo) // q no existe
        assertEquals(CampoIteracion.X0, fallo(g.copy(x0 = "uno")).campo)
        assertEquals(CampoIteracion.PARAMETRO, fallo(g.copy(r = "")).campo)
        assertEquals(CampoIteracion.N, fallo(g.copy(n = "2.5")).campo)
        assertEquals(CampoIteracion.N, fallo(g.copy(n = "20000")).campo)
        assertEquals(CampoIteracion.DESDE, fallo(g.copy(desde = "")).campo) // uno vacío y el otro no
        assertEquals(CampoIteracion.HASTA, fallo(g.copy(desde = "1", hasta = "1")).campo)
        val b = g.copy(operacion = OperacionIteracion.BIFURCACION)
        assertEquals(CampoIteracion.R_HASTA, fallo(b.copy(rDesde = "3", rHasta = "3")).campo)
        assertEquals(CampoIteracion.VALORES_R, fallo(b.copy(valoresR = "1")).campo)
        assertEquals(CampoIteracion.TRANSITORIO, fallo(b.copy(transitorio = "-1")).campo)
        assertEquals(CampoIteracion.PUNTOS, fallo(b.copy(puntos = "0")).campo)
        // la bifurcación necesita r; la órbita no (y entonces r se ignora aunque esté vacío)
        val sinR = fallo(b.copy(funcion = "cos(x)"))
        assertEquals(CampoIteracion.FUNCION, sinR.campo)
        assertTrue((sinR.motivo as Motivo.Texto).mensaje.contains("r"))
        assertNull(InterpreteIteraciones.planear(EntradaIteraciones(funcion = "cos(x)", r = "", desde = "", hasta = ""), Contexto()).second)
        // valen las variables y funciones de la sesión, y los números son expresiones; r tapa a una variable r
        val contexto = Contexto()
        Interprete(contexto).apply { definir("f(x) = x*(1-x)"); definir("r = 100") }
        val (plan, sinError) = InterpreteIteraciones.planear(EntradaIteraciones(funcion = "r*f(x)", r = "1 + sqrt(6) - 0.01", x0 = "1/5"), contexto)
        assertNull(sinError)
        assertEquals(1 + sqrt(6.0) - 0.01, assertNotNull(plan).r)
    }

    @Test
    fun `el ejemplo de la orbita da el ciclo 2 y sus graficas`(): Unit = runBlocking {
        val vm = IteracionesViewModel(SesionCalculo())
        vm.ejemplo()
        vm.calcular()
        val s = withTimeout(30_000) { vm.estado.first { !it.enCurso && it.salida != SalidaIteraciones.Nada }.salida }
        val t = assertIs<SalidaIteraciones.Terminada>(s)
        val r = assertIs<Resultado.Exito<*>>(t.resultado, t.resultado.toString())
        val o = assertIs<Orbita>(r.valor)
        assertEquals(2, o.ciclo?.periodo)
        assertEquals(listOf("it_grafica_telarana", "it_grafica_serie"), t.graficos.map { it.etiqueta })
        assertEquals(51, (r.valor.salidas()[1].valor as Valor.Vector).tamano)
        assertEquals("orbita", vm.nombreSugerido())
    }

    @Test
    fun `el ejemplo de la bifurcacion da el diagrama, lambda y los cambios de periodo`(): Unit = runBlocking {
        val vm = IteracionesViewModel(SesionCalculo())
        vm.cambiar(vm.estado.value.entrada.copy(operacion = OperacionIteracion.BIFURCACION))
        vm.ejemplo()
        assertEquals("r*x*(1-x)", vm.estado.value.entrada.funcion)
        vm.calcular()
        val s = withTimeout(60_000) { vm.estado.first { !it.enCurso && it.salida != SalidaIteraciones.Nada }.salida }
        val t = assertIs<SalidaIteraciones.Terminada>(s)
        val r = assertIs<Resultado.Exito<*>>(t.resultado, t.resultado.toString())
        val b = assertIs<Bifurcacion>(r.valor)
        assertEquals(400, b.rs.size)
        assertTrue(b.cambios.any { it.de == 1 && it.a == 2 && it.rDesde < 3 && it.rHasta > 3 })
        assertEquals(listOf("it_grafica_bifurcacion", "it_grafica_lyapunov"), t.graficos.map { it.etiqueta })
        assertEquals("bif", vm.nombreSugerido())
    }

    @Test
    fun `fase 28E la recurrencia escalar y la matricial`(): Unit = runBlocking {
        // los campos: sin función; coeficientes, iniciales (tantos como coeficientes), matriz cuadrada y x₀ de su tamaño
        val base = EntradaIteraciones(operacion = OperacionIteracion.RECURRENCIA, funcion = "", coeficientes = "1, 1", iniciales = "0, 1", n = "30")
        assertNull(InterpreteIteraciones.planear(base, Contexto()).second)
        assertEquals(CampoIteracion.INICIALES, fallo(base.copy(iniciales = "0")).campo)
        assertEquals(CampoIteracion.COEFICIENTES, fallo(base.copy(coeficientes = "1, 0")).campo)
        assertEquals(CampoIteracion.COEFICIENTES, fallo(base.copy(coeficientes = "1, x?")).campo)
        assertEquals(CampoIteracion.N, fallo(base.copy(n = "0")).campo)
        val mat = base.copy(operacion = OperacionIteracion.RECURRENCIA_MATRICIAL, matriz = "[[1, 1], [1, 0]]", vectorX0 = "1, 0")
        assertNull(InterpreteIteraciones.planear(mat, Contexto()).second)
        assertNull(InterpreteIteraciones.planear(mat.copy(matriz = "1, 1; 1, 0"), Contexto()).second)
        assertEquals(CampoIteracion.MATRIZ, fallo(mat.copy(matriz = "1, 1; 1")).campo)
        assertEquals(CampoIteracion.MATRIZ, fallo(mat.copy(matriz = "1, 2, 3; 4, 5, 6")).campo)
        assertEquals(CampoIteracion.VECTOR_X0, fallo(mat.copy(vectorX0 = "1")).campo)
        // el ejemplo: Fibonacci, F₃₀ = 832040, ρ = φ, con la fórmula de Binet y la gráfica
        val vm = IteracionesViewModel(SesionCalculo())
        vm.cambiar(EntradaIteraciones(operacion = OperacionIteracion.RECURRENCIA))
        vm.ejemplo()
        vm.calcular()
        val t = assertIs<SalidaIteraciones.Terminada>(withTimeout(30_000) { vm.estado.first { !it.enCurso && it.salida != SalidaIteraciones.Nada }.salida })
        val r = assertIs<Resultado.Exito<*>>(t.resultado, t.resultado.toString())
        val rec = assertIs<es.rafael.calcnumerica.core.series.Recurrencia>(r.valor)
        assertEquals(832040.0, rec.orbita[30][0])
        assertEquals((1 + sqrt(5.0)) / 2, rec.radio, 1e-15)
        assertEquals(1, rec.formula.size)
        assertEquals(listOf("it_grafica_recurrencia"), t.graficos.map { it.etiqueta })
        assertEquals("rec", vm.nombreSugerido())
        // la matricial del ejemplo converge a 0
        vm.cambiar(EntradaIteraciones(operacion = OperacionIteracion.RECURRENCIA_MATRICIAL))
        vm.ejemplo()
        vm.calcular()
        val t2 = assertIs<SalidaIteraciones.Terminada>(withTimeout(30_000) { vm.estado.first { !it.enCurso && it.salida != SalidaIteraciones.Nada && (it.salida as? SalidaIteraciones.Terminada)?.operacion == OperacionIteracion.RECURRENCIA_MATRICIAL }.salida })
        val m = assertIs<es.rafael.calcnumerica.core.series.Recurrencia>((t2.resultado as Resultado.Exito<*>).valor)
        assertEquals(es.rafael.calcnumerica.core.series.ComportamientoRecurrencia.CONVERGE_A_CERO, m.comportamiento)
    }
}
