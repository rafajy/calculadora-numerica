package es.rafael.calcnumerica.nativa.ui.comparaciones

import es.rafael.calcnumerica.core.common.ComparacionMetodos
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.EstudioConvergencia
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Sensibilidad
import es.rafael.calcnumerica.core.common.primerEscalar
import es.rafael.calcnumerica.core.csv.CsvEscritor
import es.rafael.calcnumerica.core.csv.OpcionesCsv
import es.rafael.calcnumerica.core.ode.ComparativaEdo
import es.rafael.calcnumerica.core.ode.SolucionEdo
import es.rafael.calcnumerica.core.roots.ComparacionRaices
import es.rafael.calcnumerica.nativa.sesion.SesionCalculo
import es.rafael.calcnumerica.nativa.ui.edo.EdoViewModel
import es.rafael.calcnumerica.nativa.ui.edo.EntradaEdo
import es.rafael.calcnumerica.nativa.ui.edo.SalidaEdo
import es.rafael.calcnumerica.nativa.ui.integrales.EntradaInteg
import es.rafael.calcnumerica.nativa.ui.integrales.IntegralesViewModel
import es.rafael.calcnumerica.nativa.ui.integrales.SalidaInteg
import es.rafael.calcnumerica.nativa.ui.raices.EntradaRaices
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
import es.rafael.calcnumerica.nativa.ui.raices.RaicesViewModel
import es.rafael.calcnumerica.nativa.ui.raices.SalidaRaices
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
import kotlin.math.E
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ComparacionesViewModelTest {
    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    private suspend fun ComparacionesViewModel.resolver(e: EntradaCmp): ConSalidas {
        cambiar(e)
        calcular()
        val s = withTimeout(60_000) { estado.first { !it.enCurso && it.salida != SalidaCmp.Nada }.salida }
        val t = assertIs<SalidaCmp.Terminada>(s, s.toString())
        return assertIs<Resultado.Exito<ConSalidas>>(t.resultado, t.resultado.toString()).valor
    }

    private suspend fun <S> esperar(flujo: kotlinx.coroutines.flow.StateFlow<S>, listo: (S) -> Boolean): S = withTimeout(60_000) { flujo.first(listo) }

    // ---------- la comparación global da lo mismo que cada módulo con los mismos datos ----------

    @Test
    fun `comparar raices da en cada metodo lo mismo que el modulo Raices`() = runBlocking<Unit> {
        val sesion = SesionCalculo()
        val c = assertIs<ComparacionRaices>(ComparacionesViewModel(sesion).resolver(EntradaCmp(herramienta = Herramienta.COMPARAR, area = AreaCmp.RAICES, funcion = "x^3 - 2*x - 5", a = "2", b = "3")))
        assertEquals(2.0945514815423265, c.raizReferencia, 1e-15)
        for (m in listOf(MetodoId.BISECCION, MetodoId.BRENT, MetodoId.TOMS748, MetodoId.ILLINOIS)) {
            val modulo = RaicesViewModel(sesion)
            modulo.cambiar(EntradaRaices(funcion = "x^3 - 2*x - 5", metodo = m, a = "2", b = "3"))
            modulo.calcular()
            val s = esperar(modulo.estado) { it.salida is SalidaRaices.Terminada }.salida as SalidaRaices.Terminada
            val delModulo = primerEscalar((s.resultado as Resultado.Exito).valor)
            val fila = c.comparacion.filas.first { it.metodo == m }
            assertEquals(delModulo, fila.valorPrincipal, "$m")
            assertEquals(s.resultado.iteraciones, fila.iteraciones, "$m")
        }
    }

    @Test
    fun `comparar integrales da en cada metodo lo mismo que el modulo Integrales`() = runBlocking<Unit> {
        val sesion = SesionCalculo()
        val c = assertIs<ComparacionMetodos>(ComparacionesViewModel(sesion).resolver(EntradaCmp(herramienta = Herramienta.COMPARAR, area = AreaCmp.INTEGRALES, funcion = "exp(-x^2)", a = "0", b = "1")))
        assertEquals(InterpreteCmp.INTEGRALES, c.comparacion.filas.map { it.metodo })
        for (m in listOf(MetodoId.INTEG_GK_GLOBAL, MetodoId.INTEG_SIMPSON_ADAPTATIVO, MetodoId.INTEG_ROMBERG, MetodoId.INTEG_TANH_SINH)) {
            val modulo = IntegralesViewModel(sesion)
            modulo.cambiar(EntradaInteg(metodo = m, funcion = "exp(-x^2)", a = "0", b = "1"))
            modulo.calcular()
            val s = esperar(modulo.estado) { it.salida is SalidaInteg.Terminada }.salida as SalidaInteg.Terminada
            assertEquals(primerEscalar((s.resultado as Resultado.Exito).valor), c.comparacion.filas.first { it.metodo == m }.valorPrincipal, "$m")
        }
        // la referencia es la de menor error estimado, y todas coinciden con el valor conocido
        for (f in c.comparacion.filas) assertEquals(0.7468241328124270, f.valorPrincipal!!, 1e-9, "${f.metodo}")
    }

    @Test
    fun `comparar EDO da en cada esquema lo mismo que el modulo EDO`() = runBlocking<Unit> {
        val sesion = SesionCalculo()
        val c = assertIs<ComparativaEdo>(ComparacionesViewModel(sesion).resolver(EntradaCmp(herramienta = Herramienta.COMPARAR, area = AreaCmp.EDO, ecuacion = "y' = -2*t*y", y0 = "1", t0 = "0", t1 = "1", h = "0.1")))
        for (m in listOf(MetodoId.EDO_EULER, MetodoId.EDO_RK4, MetodoId.EDO_AB4_AM4)) {
            val modulo = EdoViewModel(sesion)
            modulo.cambiar(EntradaEdo(metodo = m, ecuaciones = "y' = -2*t*y", iniciales = "1", t0 = "0", t1 = "1", paso = "0.1"))
            modulo.calcular()
            val s = esperar(modulo.estado) { it.salida is SalidaEdo.Terminada }.salida as SalidaEdo.Terminada
            val delModulo = ((s.resultado as Resultado.Exito).valor as SolucionEdo).final()[0]
            val fila = c.comparacion.filas.first { it.metodo == m }
            assertEquals(delModulo, ((fila.resultado as Resultado.Exito).valor).final()[0], "$m")
        }
    }

    @Test
    fun `comparar derivadas pone los tres metodos y la referencia es la de menor error`() = runBlocking<Unit> {
        val c = assertIs<ComparacionMetodos>(ComparacionesViewModel(SesionCalculo()).resolver(EntradaCmp(herramienta = Herramienta.COMPARAR, area = AreaCmp.DERIVADAS, funcion = "sin(x)*exp(x)", punto = "1")))
        val exacta = (Math.sin(1.0) + Math.cos(1.0)) * E
        assertEquals(3, c.comparacion.filas.size)
        for (f in c.comparacion.filas) assertEquals(exacta, f.valorPrincipal!!, 1e-6, "${f.metodo}")
        assertEquals(MetodoId.DERIV_PASO_COMPLEJO, c.comparacion.referencia?.metodo)
    }

    // ---------- sensibilidad y laboratorio desde el módulo ----------

    @Test
    fun `los ejemplos de sensibilidad dan la derivada conocida`() = runBlocking<Unit> {
        val vm = ComparacionesViewModel(SesionCalculo())
        vm.elegir(Herramienta.SENSIBILIDAD, AreaCmp.RAICES)
        val r = assertIs<Sensibilidad>(vm.resolver(vm.estado.value.entrada))
        for (p in r.puntos) assertEquals(0.5, p.condicion!!, 1e-6)
        vm.elegir(Herramienta.SENSIBILIDAD, AreaCmp.EDO) // y′ = −k·y: y(1) = e^(−k), dy/dk = −e^(−k)
        val s = assertIs<Sensibilidad>(vm.resolver(vm.estado.value.entrada))
        for (p in s.puntos) assertEquals(-Math.exp(-p.p), p.derivada!!, 1e-5)
        vm.elegir(Herramienta.SENSIBILIDAD, AreaCmp.DERIVADAS) // d/da [a·cos(a·x)] en x = 1
        val d = assertIs<Sensibilidad>(vm.resolver(vm.estado.value.entrada))
        for (p in d.puntos) assertEquals(Math.cos(p.p) - p.p * Math.sin(p.p), p.derivada!!, 1e-4)
    }

    @Test
    fun `los ejemplos del laboratorio dan el orden teorico y la tabla se exporta con coma decimal`() = runBlocking<Unit> {
        val vm = ComparacionesViewModel(SesionCalculo())
        for ((area, orden) in listOf(AreaCmp.INTEGRALES to 2.0, AreaCmp.EDO to 4.0, AreaCmp.DERIVADAS to 2.0)) {
            vm.elegir(Herramienta.CONVERGENCIA, area)
            val e = assertIs<EstudioConvergencia>(vm.resolver(vm.estado.value.entrada))
            assertEquals(orden, e.ordenFinal!!, 0.1, "$area")
        }
        vm.elegir(Herramienta.CONVERGENCIA, AreaCmp.INTEGRALES)
        val e = assertIs<EstudioConvergencia>(vm.resolver(vm.estado.value.entrada))
        val csv = CsvEscritor.deTraza(e.traza(), OpcionesCsv(';', ',', true))
        val lineas = csv.trim().split("\r\n")
        assertEquals("k;n;h;valor;|Δ|;error real;orden", lineas[0])
        assertEquals(9, lineas.size)
        assertTrue(lineas[1].startsWith("0;2;0,5;1,75"), lineas[1]) // trapecio con n = 2 de eˣ en [0, 1]
        assertTrue(";;" in lineas[1]) // sin diferencia ni orden en el primer nivel
    }

    @Test
    fun `errores de entrada y la herramienta que no admite raices`() = runBlocking<Unit> {
        val vm = ComparacionesViewModel(SesionCalculo())
        vm.elegir(Herramienta.CONVERGENCIA, AreaCmp.RAICES)
        assertEquals(AreaCmp.INTEGRALES, vm.estado.value.entrada.area) // raíces no tiene laboratorio: se pasa a integrales
        vm.cambiar(vm.estado.value.entrada.copy(niveles = "1"))
        vm.calcular()
        assertEquals(CampoCmp.NIVELES, assertIs<SalidaCmp.ErrorEntrada>(vm.estado.value.salida).campo)
        vm.elegir(Herramienta.SENSIBILIDAD, AreaCmp.INTEGRALES)
        vm.cambiar(vm.estado.value.entrada.copy(parametro = "x"))
        vm.calcular()
        assertEquals(CampoCmp.PARAMETRO, assertIs<SalidaCmp.ErrorEntrada>(vm.estado.value.salida).campo)
        vm.cambiar(vm.estado.value.entrada.copy(parametro = "a", funcion = "2 +"))
        vm.calcular()
        assertIs<Motivo.Texto>(assertIs<SalidaCmp.ErrorEntrada>(vm.estado.value.salida).motivo)
    }
}
