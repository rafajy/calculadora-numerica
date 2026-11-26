package es.rafael.calcnumerica.nativa.ui.fisica

import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.physics.DoblePendulo
import es.rafael.calcnumerica.core.physics.PenduloSimple
import es.rafael.calcnumerica.core.physics.Proyectil
import es.rafael.calcnumerica.core.physics.Rozamiento
import es.rafael.calcnumerica.nativa.sesion.SesionCalculo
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
import kotlin.math.PI
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Fase 26D: el módulo «Mecánica»: los ejemplos, la validación del fichero por la interfaz y los errores de entrada en su campo. */
@OptIn(ExperimentalCoroutinesApi::class)
class MecanicaViewModelTest {
    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    private suspend fun MecanicaViewModel.resolver(bloque: EntradaMecanica.() -> EntradaMecanica = { this }): SalidaMec {
        cambiar(estado.value.entrada.bloque())
        calcular()
        return withTimeout(120_000) { estado.first { !it.enCurso && it.salida != SalidaMec.Nada }.salida }
    }

    private fun valor(s: SalidaMec): ConSalidas {
        val t = assertIs<SalidaMec.Terminada>(s)
        return assertIs<Resultado.Exito<ConSalidas>>(t.resultado, t.resultado.toString()).valor
    }

    @Test
    fun `todos los ejemplos se calculan con sus graficas`() = runBlocking<Unit> {
        val vm = MecanicaViewModel(SesionCalculo())
        for (ej in EjemploMec.entries) {
            vm.ejemplo(ej)
            val s = vm.resolver()
            valor(s)
            assertNotNull(assertIs<SalidaMec.Terminada>(s).presentacion?.primera, ej.name)
        }
    }

    @Test
    fun `la validacion del fichero por la interfaz`() = runBlocking<Unit> {
        val vm = MecanicaViewModel(SesionCalculo())
        val p = valor(vm.resolver()) as PenduloSimple
        assertEquals(1.18034, p.cociente, 5e-6)
        val pr = valor(vm.resolver { EntradaMecanica(operacion = MetodoId.FIS_PROYECTIL, v0 = "20", angulo = "30") }) as Proyectil
        assertEquals(400 / 9.81, pr.alcanceMaximo, 1e-9)
        assertEquals(PI / 4, pr.anguloOptimo, 1e-6)
        val d = valor(vm.resolver { EntradaMecanica(operacion = MetodoId.FIS_DOBLE_PENDULO, tFinal = "5") }) as DoblePendulo
        assertTrue(d.derivaMaxima < 1e-9)
        // las expresiones valen en los campos
        val q = valor(vm.resolver { EntradaMecanica(amplitud = "pi/2*180/pi", longitud = "2") }) as PenduloSimple
        assertEquals(p.cociente, q.cociente, 1e-14)
    }

    @Test
    fun `errores de entrada en su campo`() = runBlocking<Unit> {
        val vm = MecanicaViewModel(SesionCalculo())
        fun campo(s: SalidaMec) = assertIs<SalidaMec.ErrorEntrada>(s, s.toString()).campo
        assertEquals(CampoMec.AMPLITUD, campo(vm.resolver { EntradaMecanica(amplitud = "180") }))
        assertEquals(CampoMec.LONGITUD, campo(vm.resolver { EntradaMecanica(longitud = "-1") }))
        assertEquals(CampoMec.GRAVEDAD, campo(vm.resolver { EntradaMecanica(gravedad = "") }))
        val doble = EntradaMecanica(operacion = MetodoId.FIS_DOBLE_PENDULO)
        assertEquals(CampoMec.PASO, campo(vm.resolver { doble.copy(paso = "100") }))
        assertEquals(CampoMec.PASO, campo(vm.resolver { doble.copy(tFinal = "1e5", paso = "1e-3") }))
        assertEquals(CampoMec.M2, campo(vm.resolver { doble.copy(m2 = "0") }))
        assertEquals(CampoMec.DELTA, campo(vm.resolver { doble.copy(delta = "1") }))
        val tiro = EntradaMecanica(operacion = MetodoId.FIS_PROYECTIL, rozamiento = Rozamiento.LINEAL)
        assertEquals(CampoMec.ANGULO, campo(vm.resolver { tiro.copy(angulo = "90") }))
        assertEquals(CampoMec.K, campo(vm.resolver { tiro.copy(k = "-0.1") }))
        assertEquals(CampoMec.V0, campo(vm.resolver { tiro.copy(v0 = "x") }))
    }

    @Test
    fun `con rellena y calcula en Ajustes un ejemplo calcula solo (fase 29A)`() = runBlocking<Unit> {
        val sesion = SesionCalculo()
        val vm = MecanicaViewModel(sesion)
        vm.ejemplo(EjemploMec.entries.first())
        assertIs<SalidaMec.Nada>(vm.estado.value.salida)
        sesion.cambiarAjustes { it.copy(ejemploCalcula = true) }
        vm.ejemplo(EjemploMec.entries.first())
        val s = withTimeout(30_000) { vm.estado.first { !it.enCurso && it.salida is SalidaMec.Terminada } }.salida
        assertIs<Resultado.Exito<*>>((s as SalidaMec.Terminada).resultado)
    }
}
