package es.rafael.calcnumerica.nativa.ui.laplace

import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.expr.Interprete
import es.rafael.calcnumerica.core.transform.TransformadaLaplace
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
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Módulo Transformada de Laplace (fase 19L). */
@OptIn(ExperimentalCoroutinesApi::class)
class LaplaceViewModelTest {
    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    private fun fallo(e: EntradaLaplace, contexto: Contexto = Contexto()) = assertNotNull(InterpreteLaplace.planear(e, contexto).second)

    private fun ejecutar(e: EntradaLaplace, contexto: Contexto = Contexto()): Resultado<*> {
        val (plan, f) = InterpreteLaplace.planear(e, contexto)
        assertNull(f, f?.motivo?.toString())
        return plan!!.ejecutar(ContextoLimitado(Limites.Predeterminados))
    }

    @Test
    fun `cada campo con error se senala`() {
        val i = EntradaLaplace(funcion = "1/(s+1)")
        assertEquals(Motivo.Falta, fallo(i.copy(funcion = " ")).motivo)
        assertEquals(CampoLaplace.FUNCION, fallo(i.copy(funcion = "1/(s+q)")).campo) // q no existe
        assertEquals(CampoLaplace.PUNTO, fallo(i.copy(punto = "0")).campo) // t > 0
        assertEquals(CampoLaplace.PUNTO, fallo(i.copy(punto = "uno")).campo)
        assertEquals(CampoLaplace.N, fallo(i.copy(n = "13")).campo)
        assertEquals(CampoLaplace.N, fallo(i.copy(n = "18")).campo)
        assertEquals(CampoLaplace.SIGMA, fallo(i.copy(sigma = "")).campo)
        val tabla = i.copy(modo = ModoLaplace.TABLA)
        assertEquals(CampoLaplace.DESDE, fallo(tabla.copy(desde = "0")).campo)
        assertEquals(CampoLaplace.HASTA, fallo(tabla.copy(desde = "2", hasta = "1")).campo)
        assertEquals(CampoLaplace.PUNTOS, fallo(tabla.copy(puntos = "1")).campo)
        assertEquals(CampoLaplace.PUNTOS, fallo(tabla.copy(puntos = "501")).campo)
        // Talbot necesita F analítica: con abs se remite a Stehfest, que sí la acepta (sin comparación)
        val noAnalitica = fallo(i.copy(funcion = "1/(abs(s)+1)"))
        assertEquals(CampoLaplace.FUNCION, noAnalitica.campo)
        assertTrue("Stehfest" in (noAnalitica.motivo as Motivo.Texto).mensaje)
        val r = assertIs<Resultado.Exito<*>>(ejecutar(i.copy(funcion = "1/(abs(s)+1)", operacion = OperacionLaplace.STEHFEST)))
        assertTrue(r.avisos.any { "Sin comparación con Talbot" in it.mensaje && "abs" in it.mensaje })
        // la directa: s puede ser cualquiera (también ≤ 0), pero f debe ser de t
        val d = EntradaLaplace(operacion = OperacionLaplace.DIRECTA, funcion = "exp(-t)")
        assertNull(InterpreteLaplace.planear(d.copy(punto = "-0.5"), Contexto()).second)
        assertEquals(CampoLaplace.FUNCION, fallo(d.copy(funcion = "exp(-s)")).campo)
    }

    @Test
    fun `los prefijos F(s) = y f(t) = y las variables de la sesion valen`() {
        val contexto = Contexto()
        Interprete(contexto).apply { definir("a = 2"); definir("g(s) = 1/(s+a)") }
        val r = assertIs<Resultado.Exito<*>>(ejecutar(EntradaLaplace(funcion = "F(s) = g(s)", punto = "1/2"), contexto))
        assertEquals(MetodoId.LAPLACE_TALBOT, r.metodo)
        assertTrue(abs((r.valor.salidas().single().valor as Valor.Escalar).valor - exp(-1.0)) < 1e-10)
        val d = assertIs<Resultado.Exito<*>>(ejecutar(EntradaLaplace(operacion = OperacionLaplace.DIRECTA, funcion = "f(t) = exp(-a*t)", punto = "a"), contexto))
        assertTrue(abs((d.valor.salidas().single().valor as Valor.Escalar).valor - 0.25) < 1e-11)
    }

    @Test
    fun `los tres ejemplos dan tabla, grafica y el metodo pedido`(): Unit = runBlocking {
        for (op in OperacionLaplace.entries) {
            val vm = LaplaceViewModel(SesionCalculo())
            vm.cambiar(vm.estado.value.entrada.copy(operacion = op))
            vm.ejemplo()
            assertEquals(ModoLaplace.TABLA, vm.estado.value.entrada.modo)
            vm.calcular()
            val s = withTimeout(60_000) { vm.estado.first { !it.enCurso && it.salida != SalidaLaplace.Nada }.salida }
            val t = assertIs<SalidaLaplace.Terminada>(s)
            val r = assertIs<Resultado.Exito<*>>(t.resultado, "$op: ${t.resultado}")
            assertEquals(op.metodo, r.metodo)
            val v = assertIs<TransformadaLaplace>(r.valor)
            assertTrue(v.valores.all { it != null }, "$op: ${v.motivos.filterNotNull()}")
            assertEquals(listOf("lp_grafica"), t.graficos.map { it.etiqueta })
            val tabla = assertNotNull(t.tabla)
            assertEquals(v.abscisas.size, tabla.filas.size)
            assertEquals(4, tabla.columnas.size)
            when (op) {
                OperacionLaplace.TALBOT -> for (f in tabla.filas) assertTrue(abs(f[1] - sin(f[0])) < 1e-8, "sin(${f[0]}) = ${f[1]}")
                OperacionLaplace.STEHFEST -> for (f in tabla.filas) assertTrue(abs(f[1] - f[0] * exp(-f[0])) < 5e-4, "t·e^(−t) en ${f[0]}: ${f[1]}") // 4 cifras (1,6e-4 en t = 4)
                OperacionLaplace.DIRECTA -> for (f in tabla.filas) assertTrue(abs(f[1] - (f[0] + 1) / ((f[0] + 1) * (f[0] + 1) + 4)) < 1e-10, "F(${f[0]}) = ${f[1]}")
            }
            assertEquals(if (op.inversa) "ft" else "Fs", vm.nombreSugerido())
        }
    }

    @Test
    fun `el escalon retardado da huecos y el aviso en vez de valores falsos`(): Unit = runBlocking {
        val vm = LaplaceViewModel(SesionCalculo())
        vm.cambiar(EntradaLaplace(funcion = "exp(-s)/s", modo = ModoLaplace.TABLA, desde = "0.25", hasta = "3", puntos = "12"))
        vm.calcular()
        val t = assertIs<SalidaLaplace.Terminada>(withTimeout(60_000) { vm.estado.first { !it.enCurso && it.salida != SalidaLaplace.Nada }.salida })
        val r = assertIs<Resultado.Exito<*>>(t.resultado)
        assertTrue(r.avisos.any { "salto" in it.mensaje })
        val tabla = assertNotNull(t.tabla)
        assertTrue(tabla.filas.isNotEmpty() && tabla.filas.all { it[0] > 1.0 && abs(it[1] - 1.0) < 1e-6 })
        // en un punto antes del salto, un fallo que lo explica
        vm.cambiar(vm.estado.value.entrada.copy(modo = ModoLaplace.PUNTO, punto = "0.5"))
        vm.calcular()
        val p = assertIs<SalidaLaplace.Terminada>(withTimeout(60_000) { vm.estado.first { !it.enCurso && it.salida != SalidaLaplace.Nada }.salida })
        val f = assertIs<Resultado.Fallo>(p.resultado)
        assertTrue("salto" in f.error.mensaje || "retraso" in f.error.mensaje, f.error.mensaje)
        assertTrue(p.graficos.isEmpty() && p.tabla == null)
    }
}
