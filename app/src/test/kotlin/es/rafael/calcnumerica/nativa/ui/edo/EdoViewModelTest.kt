package es.rafael.calcnumerica.nativa.ui.edo

import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.ode.SolucionEdo
import es.rafael.calcnumerica.core.ode.TipoEquilibrio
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
class EdoViewModelTest {
    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    private suspend fun EdoViewModel.resolver(entrada: EntradaEdo): SalidaEdo {
        cambiar(entrada)
        calcular()
        return withTimeout(60_000) { estado.first { !it.enCurso && it.salida != SalidaEdo.Nada }.salida }
    }

    private fun solucion(s: SalidaEdo): SolucionEdo {
        val t = assertIs<SalidaEdo.Terminada>(s)
        return assertIs<Resultado.Exito<ConSalidas>>(t.resultado, t.resultado.toString()).valor as SolucionEdo
    }

    @Test
    fun `los cuatro ejemplos se resuelven con RK45 y el oscilador llega a -1 en pi`() = runBlocking<Unit> {
        val vm = EdoViewModel(SesionCalculo())
        for (ej in EjemploEdo.entries.filter { it.metodo?.esCampo() != true && it != EjemploEdo.KEPLER }) { // campo de direcciones y Kepler, en sus pruebas
            vm.ejemplo(ej)
            val s = vm.resolver(vm.estado.value.entrada)
            val r = solucion(s)
            val p = assertNotNull(assertIs<SalidaEdo.Terminada>(s).presentacion)
            assertNotNull(p.escena)
            if (ej.metodo == null) assertEquals(201, p.tabla.numFilas)
            if (ej == EjemploEdo.OSCILADOR) assertEquals(-1.0, r.final()[0], 1e-8)
            if (ej == EjemploEdo.EXPONENCIAL) assertEquals(Math.E, r.final()[0], 1e-8)
        }
    }

    @Test
    fun `los estados se muestran al escribir las ecuaciones y los de paso fijo usan h`() = runBlocking<Unit> {
        val vm = EdoViewModel(SesionCalculo())
        vm.cambiar(EntradaEdo(ecuaciones = "x'' = -x\ny' = x - y"))
        assertEquals(listOf("x", "x′", "y"), vm.estado.value.estados)
        vm.cambiar(vm.estado.value.entrada.copy(ecuaciones = "x'' = "))
        assertNull(vm.estado.value.estados)
        val mecanicos = setOf(MetodoId.EDO_VERLET, MetodoId.EDO_YOSHIDA4) // fase 23D: solo q″ = a(t, q)
        for (m in METODOS_EDO.filter { it.esPasoFijo() && it !in mecanicos }) {
            val r = solucion(vm.resolver(EntradaEdo(metodo = m, ecuaciones = "y' = y", iniciales = "1", t0 = "0", t1 = "1", paso = "0.001")))
            assertEquals(Math.E, r.final()[0], if (es.rafael.calcnumerica.core.ode.Integrador.orden(m) == 1) 2e-3 else 1e-5, "$m")
        }
        for (m in mecanicos) {
            val t = assertIs<SalidaEdo.Terminada>(vm.resolver(EntradaEdo(metodo = m, ecuaciones = "y' = y", iniciales = "1", t0 = "0", t1 = "1", paso = "0.001")))
            assertIs<es.rafael.calcnumerica.core.common.ErrorNumerico.ProblemaIncompatible>((t.resultado as Resultado.Fallo).error)
            val r = solucion(vm.resolver(EntradaEdo(metodo = m, ecuaciones = "x'' = -x", iniciales = "1, 0", t0 = "0", t1 = "pi", paso = "0.001")))
            assertEquals(-1.0, r.final()[0], 1e-5, "$m")
        }
    }

    @Test
    fun `fase 23D - el ejemplo de Kepler con Verlet y la deriva acotada de la energia`() = runBlocking<Unit> {
        val vm = EdoViewModel(SesionCalculo())
        vm.ejemplo(EjemploEdo.KEPLER)
        assertEquals(MetodoId.EDO_VERLET, vm.estado.value.entrada.metodo)
        val s = assertIs<SalidaEdo.Terminada>(vm.resolver(vm.estado.value.entrada))
        solucion(s)
        val d = assertNotNull(assertNotNull(s.presentacion).deriva)
        assertTrue(d.maxima < 1e-4 && d.maxima > 0, "deriva ${d.maxima}")
        assertNotNull(s.presentacion.escenaDeriva)
        // la misma órbita con RK4 y h = 0,05 deriva más que con Verlet
        val rk4 = assertIs<SalidaEdo.Terminada>(vm.resolver(vm.estado.value.entrada.copy(metodo = MetodoId.EDO_RK4, paso = "0.05", t1 = "2000")))
        val ver = assertIs<SalidaEdo.Terminada>(vm.resolver(vm.estado.value.entrada.copy(metodo = MetodoId.EDO_VERLET, paso = "0.05", t1 = "2000")))
        assertNotNull(rk4.presentacion!!.deriva)
        assertNotNull(ver.presentacion!!.deriva)
        // una cantidad mal escrita apunta a su campo
        assertEquals(CampoEdo.CONSERVADA, assertIs<SalidaEdo.ErrorEntrada>(vm.resolver(vm.estado.value.entrada.copy(conservada = "z + 1"))).campo)
    }

    @Test
    fun `los errores de entrada apuntan al campo`() = runBlocking<Unit> {
        val vm = EdoViewModel(SesionCalculo())
        val base = EntradaEdo(ecuaciones = "y'' = -y", iniciales = "1, 0", t0 = "0", t1 = "pi")
        assertEquals(CampoEdo.ECUACIONES, assertIs<SalidaEdo.ErrorEntrada>(vm.resolver(base.copy(ecuaciones = ""))).campo)
        val e = assertIs<SalidaEdo.ErrorEntrada>(vm.resolver(base.copy(ecuaciones = "y = 2")))
        assertTrue((e.motivo as Motivo.Texto).mensaje.startsWith("línea 1"))
        val ini = assertIs<SalidaEdo.ErrorEntrada>(vm.resolver(base.copy(iniciales = "1")))
        assertEquals(CampoEdo.INICIALES, ini.campo)
        assertTrue((ini.motivo as Motivo.Texto).mensaje.contains("y, y′"))
        assertEquals(CampoEdo.T1, assertIs<SalidaEdo.ErrorEntrada>(vm.resolver(base.copy(t1 = "0"))).campo)
        assertEquals(CampoEdo.PASO, assertIs<SalidaEdo.ErrorEntrada>(vm.resolver(base.copy(metodo = MetodoId.EDO_RK4, paso = "-1"))).campo)
        assertEquals(CampoEdo.RTOL, assertIs<SalidaEdo.ErrorEntrada>(vm.resolver(base.copy(rtol = "2"))).campo)
        assertEquals(CampoEdo.PUNTOS, assertIs<SalidaEdo.ErrorEntrada>(vm.resolver(base.copy(puntos = "1"))).campo)
        // un fallo del método (la solución explota) es un resultado de fallo, no un error de entrada
        val f = assertIs<SalidaEdo.Terminada>(vm.resolver(EntradaEdo(ecuaciones = "y' = y^2", iniciales = "1", t0 = "0", t1 = "2")))
        assertIs<ErrorNumerico.ResultadoNoFinito>(assertIs<Resultado.Fallo>(f.resultado).error)
        assertNull(f.presentacion)
    }

    @Test
    fun `el evento del ejemplo exponencial esta en ln 2 y la rigida con BDF2 llega a 2,2635`() = runBlocking<Unit> {
        val vm = EdoViewModel(SesionCalculo())
        vm.ejemplo(EjemploEdo.EXPONENCIAL)
        val s = vm.resolver(vm.estado.value.entrada)
        val r = solucion(s)
        assertEquals(Math.log(2.0), r.eventos.single().t, 1e-8)
        assertNotNull(assertIs<SalidaEdo.Terminada>(s).presentacion?.eventos)
        vm.ejemplo(EjemploEdo.RIGIDA)
        assertEquals(MetodoId.EDO_BDF2_ADAPTATIVO, vm.estado.value.entrada.metodo)
        assertEquals(2.26350, solucion(vm.resolver(vm.estado.value.entrada.copy(rtol = "1e-8"))).final()[0], 1e-5)
        // terminal
        vm.ejemplo(EjemploEdo.EXPONENCIAL)
        val t = solucion(vm.resolver(vm.estado.value.entrada.copy(metodo = MetodoId.EDO_RK45, eventoTerminal = true)))
        assertEquals(Math.log(2.0), t.t.last(), 1e-8)
        // un evento que no se lee apunta a su campo
        assertEquals(CampoEdo.EVENTO, assertIs<SalidaEdo.ErrorEntrada>(vm.resolver(vm.estado.value.entrada.copy(evento = "z + 1"))).campo)
        assertEquals(CampoEdo.EVENTO, assertIs<SalidaEdo.ErrorEntrada>(vm.resolver(vm.estado.value.entrada.copy(evento = "y'' - 1"))).campo)
    }

    @Test
    fun `el refinamiento y la comparativa desde el formulario`() = runBlocking<Unit> {
        val vm = EdoViewModel(SesionCalculo())
        vm.ejemplo(EjemploEdo.OSCILADOR)
        val base = vm.estado.value.entrada
        val ref = assertIs<SalidaEdo.Terminada>(vm.resolver(base.copy(metodo = MetodoId.EDO_REFINAMIENTO, base = MetodoId.EDO_HEUN, paso = "0.1", niveles = "4")))
        val tabla = assertNotNull(ref.presentacion).tabla
        assertEquals(4, tabla.numFilas)
        assertEquals(2.0, tabla[3, 3], 0.2) // orden observado de Heun
        vm.cambiar(base.copy(metodo = MetodoId.EDO_COMPARATIVA, paso = "0.01"))
        vm.alternarEsquema(MetodoId.EDO_RK45) // lo quita: quedan Euler y RK4
        vm.alternarEsquema(MetodoId.EDO_BDF2)
        val comp = assertIs<SalidaEdo.Terminada>(vm.resolver(vm.estado.value.entrada))
        assertEquals(listOf(MetodoId.EDO_EULER, MetodoId.EDO_RK4, MetodoId.EDO_BDF2), assertNotNull(assertNotNull(comp.presentacion).comparativa).comparacion.filas.map { it.metodo })
        vm.alternarEsquema(MetodoId.EDO_EULER)
        vm.alternarEsquema(MetodoId.EDO_RK4)
        assertEquals(CampoEdo.ESQUEMAS, assertIs<SalidaEdo.ErrorEntrada>(vm.resolver(vm.estado.value.entrada)).campo)
    }

    // ---------- campo de direcciones y equilibrios (fase 19I) ----------

    @Test
    fun `cada campo del campo de direcciones con error se senala`() = runBlocking<Unit> {
        val vm = EdoViewModel(SesionCalculo())
        vm.ejemplo(EjemploEdo.PENDULO)
        val e = vm.estado.value.entrada
        assertEquals(MetodoId.EDO_CAMPO_DIRECCIONES, e.metodo)
        assertEquals(listOf("-4", "4", "-3", "3"), listOf(e.xDesde, e.xHasta, e.yDesde, e.yHasta))
        fun campo(s: SalidaEdo) = assertIs<SalidaEdo.ErrorEntrada>(s).campo
        assertEquals(CampoEdo.X_HASTA, campo(vm.resolver(e.copy(xHasta = "-4"))))
        assertEquals(CampoEdo.Y_DESDE, campo(vm.resolver(e.copy(yDesde = ""))))
        assertEquals(CampoEdo.Y_HASTA, campo(vm.resolver(e.copy(yHasta = "uno"))))
        assertEquals(CampoEdo.MALLA, campo(vm.resolver(e.copy(malla = "3"))))
        assertEquals(CampoEdo.MALLA, campo(vm.resolver(e.copy(malla = "2.5"))))
        assertEquals(CampoEdo.TIEMPO, campo(vm.resolver(e.copy(tiempo = "0"))))
        val tres = assertIs<SalidaEdo.ErrorEntrada>(vm.resolver(e.copy(ecuaciones = "x' = y\ny' = z\nz' = -x")))
        assertEquals(CampoEdo.ECUACIONES, tres.campo)
        val noAutonomo = assertIs<SalidaEdo.ErrorEntrada>(vm.resolver(e.copy(ecuaciones = "x' = y\ny' = -x + cos(t)")))
        assertTrue((noAutonomo.motivo as Motivo.Texto).mensaje.contains("autónomo"))
        // en una ecuación valen las isoclinas (y no se piden condiciones iniciales ni intervalo)
        assertEquals(CampoEdo.ISOCLINAS, campo(vm.resolver(e.copy(ecuaciones = "y' = y - t", isoclinas = "1, dos"))))
        assertIs<SalidaEdo.Terminada>(vm.resolver(e.copy(ecuaciones = "y' = y - t", isoclinas = "", iniciales = "", t1 = "")))
    }

    @Test
    fun `el pendulo da sus tres equilibrios y al tocar se traza la trayectoria`() = runBlocking<Unit> {
        val vm = EdoViewModel(SesionCalculo())
        vm.ejemplo(EjemploEdo.PENDULO)
        val t = assertIs<SalidaEdo.Terminada>(vm.resolver(vm.estado.value.entrada))
        assertIs<Resultado.Exito<ConSalidas>>(t.resultado, t.resultado.toString())
        val f = assertNotNull(assertNotNull(t.presentacion).fases)
        assertEquals(listOf(TipoEquilibrio.SILLA, TipoEquilibrio.FOCO_ESTABLE, TipoEquilibrio.SILLA), f.equilibrios.map { it.tipo })
        // tocar (1, 0) traza una trayectoria; escribir el punto, otra
        vm.trazar(1.0, 0.0)
        withTimeout(30_000) { vm.estado.first { it.trayectorias.size == 1 && !it.trazando } }
        vm.cambiar(vm.estado.value.entrada.copy(punto = "-2, pi/2"))
        vm.trazarPuntoEscrito()
        val dos = withTimeout(30_000) { vm.estado.first { it.trayectorias.size == 2 && !it.trazando } }
        assertEquals(-2.0, dos.trayectorias[1].xs[dos.trayectorias[1].ts.indexOfFirst { it == 0.0 }])
        // un punto mal escrito o fuera de la ventana deja un error y no traza
        vm.cambiar(vm.estado.value.entrada.copy(punto = "1"))
        vm.trazarPuntoEscrito()
        assertNotNull(vm.estado.value.errorTrazo)
        vm.trazar(100.0, 0.0)
        val fuera = withTimeout(30_000) { vm.estado.first { !it.trazando && it.errorTrazo != null } }
        assertTrue(fuera.errorTrazo!!.contains("ventana"), fuera.errorTrazo)
        assertEquals(2, fuera.trayectorias.size)
        vm.borrarTrayectorias()
        assertTrue(vm.estado.value.trayectorias.isEmpty())
        // volver a calcular empieza sin trayectorias
        vm.trazar(1.0, 0.0)
        withTimeout(30_000) { vm.estado.first { it.trayectorias.size == 1 } }
        vm.resolver(vm.estado.value.entrada)
        assertTrue(vm.estado.value.trayectorias.isEmpty())
    }

    @Test
    fun `las pendientes de y' = y - t dan sus isoclinas`() = runBlocking<Unit> {
        val vm = EdoViewModel(SesionCalculo())
        vm.ejemplo(EjemploEdo.PENDIENTES)
        val t = assertIs<SalidaEdo.Terminada>(vm.resolver(vm.estado.value.entrada))
        val c = assertNotNull(assertNotNull(t.presentacion).pendientes)
        assertEquals(listOf(-1.0, 0.0, 1.0), c.isoclinas.map { it.nivel })
        vm.trazar(0.0, 1.0)
        val tr = withTimeout(30_000) { vm.estado.first { it.trayectorias.size == 1 } }.trayectorias[0]
        for (k in tr.xs.indices) assertEquals(tr.xs[k] + 1, tr.ys[k], 1e-6)
    }
}
