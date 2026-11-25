package es.rafael.calcnumerica.nativa.ui.finanzas

import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.expr.Interprete
import es.rafael.calcnumerica.core.finance.SistemaAmortizacion
import es.rafael.calcnumerica.nativa.informes.BloqueInforme
import es.rafael.calcnumerica.nativa.informes.InformeFinanzas
import es.rafael.calcnumerica.nativa.informes.TextosInforme
import es.rafael.calcnumerica.nativa.sesion.SesionCalculo
import es.rafael.calcnumerica.nativa.ui.Formularios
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
import java.math.BigDecimal
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** Módulo «Finanzas» (fase 21F): las seis operaciones con las referencias del plan, los errores de cada campo, guardar, el PDF y el formulario. */
@OptIn(ExperimentalCoroutinesApi::class)
class FinanzasViewModelTest {
    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    private fun calcular(e: EntradaFinanzas, contexto: Contexto = Contexto()) = InterpreteFinanzas.calcular(e, contexto, ContextoLimitado(Limites.Predeterminados))
    private fun error(e: EntradaFinanzas) = assertIs<SalidaFinanzas.ErrorEntrada>(calcular(e))
    private val base = EntradaFinanzas()

    @Test
    fun `prestamo - la hipoteca del plan da 421,60 y el cuadro, la grafica, la tabla guardable y el PDF`() {
        val p = assertIs<SalidaFinanzas.Prestamo>(calcular(base))
        assertEquals(BigDecimal("421.60"), p.cuadro.filas.first().cuota)
        assertEquals(0, BigDecimal("100000.00").compareTo(p.cuadro.totalAmortizado))
        assertEquals(0.03, p.tin, 1e-15)
        assertEquals(0.030415956913506, p.tae, 1e-13)
        assertEquals(360, p.cuadro.filas.size)
        val t = assertIs<Valor.Tabla>(InterpreteFinanzas.comoValor(p))
        assertEquals(listOf("periodo", "cuota", "interes", "amortizacion", "pendiente"), t.columnas)
        assertEquals(360, t.numFilas)
        val pdf = InformeFinanzas.modelo(p, TextosInforme { id, a -> "$id ${a.joinToString()}" }, "17/11/2026")
        assertEquals(360, pdf.bloques.filterIsInstance<BloqueInforme.Tabla>().single().filas.size)
        assertEquals(1, pdf.bloques.count { it is BloqueInforme.Grafico })
        // dando la TAE se obtiene el mismo préstamo
        val tae = assertIs<SalidaFinanzas.Prestamo>(calcular(base.copy(tipo = (p.tae * 100).toString(), tipoEsTae = true)))
        assertEquals(BigDecimal("421.60"), tae.cuadro.filas.first().cuota)
        // alemán y sin céntimos
        val al = assertIs<SalidaFinanzas.Prestamo>(calcular(base.copy(sistema = SistemaAmortizacion.ALEMAN, centimos = false, anos = "1")))
        assertEquals(12, al.cuadro.filas.size)
        assertEquals(0, BigDecimal.ZERO.compareTo(al.cuadro.filas.last().pendiente))
    }

    @Test
    fun `tipos, capitalizacion y rentas`() {
        val t = assertIs<SalidaFinanzas.Tipos>(calcular(base.copy(operacion = OperacionFinanzas.TIPOS)))
        assertEquals(0.0025, t.i, 1e-16)
        assertEquals(0.030415956913506, t.tae, 1e-13)
        val c = assertIs<SalidaFinanzas.Capital>(calcular(base.copy(operacion = OperacionFinanzas.CAPITAL, capital = "1000", tipo = "5", anos = "3")))
        assertEquals(listOf(1150.0, 1157.625), listOf(c.simple, c.compuesta).map { Math.round(it * 1000) / 1000.0 })
        assertEquals(3, (InterpreteFinanzas.comoValor(c) as Valor.Vector).aArray().size)
        val r = assertIs<SalidaFinanzas.Renta>(calcular(base.copy(operacion = OperacionFinanzas.RENTA, cuota = "1", tipo = "5", terminos = "10")))
        assertEquals(7.721734929184818, r.actual, 1e-12)
    }

    @Test
    fun `VAN y TIR - el 10 y el 20 por ciento, sin TIR y los flujos de tres formas`() {
        val v = assertIs<SalidaFinanzas.VanTir>(calcular(base.copy(operacion = OperacionFinanzas.VAN_TIR)))
        assertEquals(2, v.tir.tirs.size)
        assertEquals(0.1, v.tir.tirs[0], 1e-10)
        assertEquals(0.2, v.tir.tirs[1], 1e-10)
        assertEquals(listOf(v.van) + v.tir.tirs, (InterpreteFinanzas.comoValor(v) as Valor.Vector).aArray().toList())
        val ctx = Contexto()
        val sesion = Interprete(ctx)
        sesion.ejecutar("fl = [-100, 110]")
        for (texto in listOf("-100; 110", "-100\n110", "-100, 110", "[-100, 110]", "fl", "-100;110,0")) {
            assertEquals(listOf(-100.0, 110.0), InterpreteFinanzas.leerFlujos(texto, ctx).toList(), texto)
        }
        val nada = assertIs<SalidaFinanzas.VanTir>(calcular(base.copy(operacion = OperacionFinanzas.VAN_TIR, flujos = "100; 50")))
        assertTrue(nada.tir.tirs.isEmpty())
        assertEquals(0, nada.tir.cotaDescartes)
    }

    @Test
    fun `bono a la par, desde el precio y cupon cero`() {
        val b = assertIs<SalidaFinanzas.Bono>(calcular(base.copy(operacion = OperacionFinanzas.BONO, periodos = 2)))
        assertEquals(1000.0, b.precio, 1e-9)
        val d = assertIs<SalidaFinanzas.Bono>(calcular(base.copy(operacion = OperacionFinanzas.BONO, periodos = 2, desdePrecio = true, precio = "1000")))
        assertEquals(0.05, d.rendimiento, 1e-12)
        val cero = assertIs<SalidaFinanzas.Bono>(calcular(base.copy(operacion = OperacionFinanzas.BONO, periodos = 1, cupon = "0", anos = "7", rendimiento = "4")))
        assertEquals(7.0, cero.macaulay, 1e-12)
    }

    @Test
    fun `cada campo con error se senala`() {
        assertEquals(Motivo.Falta, error(base.copy(capital = "")).motivo)
        assertEquals(CampoFinanzas.CAPITAL, error(base.copy(capital = "-5")).campo)
        assertEquals(CampoFinanzas.TIPO, error(base.copy(tipo = "-1")).campo)
        assertEquals(CampoFinanzas.ANOS, error(base.copy(anos = "2.55")).campo) // 30,6 cuotas
        assertEquals(CampoFinanzas.ANOS, error(base.copy(anos = "200")).campo)
        assertEquals(CampoFinanzas.CAPITAL, error(base.copy(capital = "0.001")).campo) // menos de un céntimo
        val v = base.copy(operacion = OperacionFinanzas.VAN_TIR)
        assertEquals(CampoFinanzas.FLUJOS, error(v.copy(flujos = "5")).campo)
        assertEquals(CampoFinanzas.FLUJOS, error(v.copy(flujos = "-100; q")).campo)
        assertEquals(CampoFinanzas.PRECIO, error(base.copy(operacion = OperacionFinanzas.BONO, desdePrecio = true, precio = "1e300")).campo)
        assertEquals(CampoFinanzas.TERMINOS, error(base.copy(operacion = OperacionFinanzas.RENTA, terminos = "2.5")).campo)
    }

    @Test
    fun `el ViewModel calcula el ejemplo y el formulario guarda todos sus campos`() = runBlocking {
        val vm = FinanzasViewModel(SesionCalculo())
        vm.cambiar(base.copy(operacion = OperacionFinanzas.VAN_TIR))
        vm.ejemplo()
        vm.calcular()
        val s = assertIs<SalidaFinanzas.VanTir>(withTimeout(30_000) { vm.estado.first { !it.enCurso && it.salida != SalidaFinanzas.Nada }.salida })
        assertEquals(2, s.tir.tirs.size)
        assertEquals("vantir", vm.nombreSugerido())
        val e = EntradaFinanzas(OperacionFinanzas.BONO, "a", "b", true, 4, "c", SistemaAmortizacion.AMERICANO, false, "d", "e", true, "f", "g", "h", "i", "j", "k", true)
        assertEquals(e, Formularios.FINANZAS.restaurar(Formularios.FINANZAS.guardar(e)))
    }

    @Test
    fun `opciones por la interfaz la call del fichero la put americana y los errores`() {
        val base = EntradaFinanzas(operacion = OperacionFinanzas.OPCIONES)
        val c = calcular(base) as SalidaFinanzas.Opciones
        kotlin.test.assertEquals(10.4506, c.v.precio, 5e-5)
        kotlin.test.assertTrue(c.avisos.any { "asesoramiento" in it })
        val p = calcular(base.copy(call = false, americana = true, simulaciones = "0")) as SalidaFinanzas.Opciones
        kotlin.test.assertTrue(p.v.arbol > p.v.blackScholes)
        val vi = calcular(base.copy(precioMercado = "10.4506", simulaciones = "0")) as SalidaFinanzas.Opciones
        kotlin.test.assertEquals(0.2, vi.v.volatilidadImplicita!!, 1e-5)
        fun campo(e: EntradaFinanzas) = (calcular(e) as SalidaFinanzas.ErrorEntrada).campo
        kotlin.test.assertEquals(CampoFinanzas.SPOT, campo(base.copy(spot = "0")))
        kotlin.test.assertEquals(CampoFinanzas.VOLATILIDAD, campo(base.copy(volatilidad = "-5")))
        kotlin.test.assertEquals(CampoFinanzas.PASOS, campo(base.copy(pasos = "0")))
        kotlin.test.assertEquals(CampoFinanzas.SEMILLA, campo(base.copy(semilla = "x")))
        kotlin.test.assertEquals(CampoFinanzas.TASA, campo(base.copy(tasa = "300")))
        // como variable: el precio y las griegas
        kotlin.test.assertEquals(6, (InterpreteFinanzas.comoValor(c) as es.rafael.calcnumerica.core.common.Valor.Vector).tamano)
    }
}
