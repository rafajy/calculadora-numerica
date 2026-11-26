package es.rafael.calcnumerica.nativa.ui.raices

import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.expr.ModoAngulo
import es.rafael.calcnumerica.core.roots.Raiz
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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import kotlin.test.assertIs

@OptIn(ExperimentalCoroutinesApi::class)
class RaicesViewModelTest {
    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    private val ejemplo = EntradaRaices(funcion = "x^3-2*x-5", metodo = MetodoId.BRENT, a = "2", b = "3", x0 = "2", x1 = "3")

    private fun planear(e: EntradaRaices, contexto: Contexto = Contexto()) = InterpreteRaices.planear(e, contexto)

    private fun fallo(e: EntradaRaices, contexto: Contexto = Contexto()) = planear(e, contexto).second!!

    // ---------- interpretación del formulario ----------

    @Test
    fun `un formulario correcto se interpreta y los numeros pueden ser expresiones`() {
        val (plan, fallo) = planear(ejemplo.copy(a = "pi/2", b = "2*pi", tolAbs = "1e-9", maxIter = "50"))
        assertNull(fallo)
        assertEquals(Math.PI / 2, plan!!.a!!, 0.0)
        assertEquals(2 * Math.PI, plan.b!!, 0.0)
        assertEquals(50, plan.parametros.maxIter)
        assertEquals(1e-9, plan.parametros.tolAbs, 0.0)
    }

    @Test
    fun `solo se leen los campos que el metodo usa`() {
        // la bisección no usa x0, derivada... aunque tengan basura
        val (plan, fallo) = planear(ejemplo.copy(metodo = MetodoId.BISECCION, x0 = "basura!", derivada = "2+*", segunda = "###", multiplicidad = "uno"))
        assertNull(fallo)
        assertNotNull(plan)
        // y Newton no usa el intervalo
        assertNull(planear(EntradaRaices(funcion = "x^2-2", metodo = MetodoId.NEWTON_NUMERICO, x0 = "1", a = "mal", b = "peor")).second)
    }

    @Test
    fun `los campos obligatorios que faltan se senalan`() {
        assertEquals(CampoRaices.FUNCION to Motivo.Falta, fallo(ejemplo.copy(funcion = "  ")).let { it.campo to it.motivo })
        assertEquals(CampoRaices.A, fallo(ejemplo.copy(a = "")).campo)
        assertEquals(CampoRaices.B, fallo(ejemplo.copy(b = "")).campo)
        assertEquals(CampoRaices.X0, fallo(ejemplo.copy(metodo = MetodoId.NEWTON, x0 = "")).campo)
        assertEquals(CampoRaices.X1, fallo(ejemplo.copy(metodo = MetodoId.SECANTE, x1 = "")).campo)
        assertEquals(CampoRaices.MAX_ITER, fallo(ejemplo.copy(maxIter = "")).campo)
        assertEquals(CampoRaices.TOL_ABS, fallo(ejemplo.copy(tolAbs = "")).campo)
    }

    @Test
    fun `el automatico admite un intervalo o un punto y pide uno de los dos`() {
        assertNull(planear(EntradaRaices(funcion = "x-1", a = "0", b = "3")).second)
        assertNull(planear(EntradaRaices(funcion = "x-1", x0 = "0")).second)
        assertTrue(planear(EntradaRaices(funcion = "x-1")).second != null)
    }

    @Test
    fun `una funcion con error de sintaxis o de nombre da el mensaje del analizador`() {
        val sintaxis = fallo(ejemplo.copy(funcion = "x^3-*5"))
        assertEquals(CampoRaices.FUNCION, sintaxis.campo)
        assertTrue((sintaxis.motivo as Motivo.Texto).mensaje.contains("carácter"))
        assertTrue((fallo(ejemplo.copy(funcion = "x+zz")).motivo as Motivo.Texto).mensaje.contains("zz"))
        assertEquals(CampoRaices.DERIVADA, fallo(ejemplo.copy(metodo = MetodoId.NEWTON, derivada = "3x^2-")).campo)
    }

    @Test
    fun `numeros invalidos, enteros invalidos y parametros fuera de rango se senalan`() {
        assertEquals(Motivo.NoEsNumero, fallo(ejemplo.copy(a = "dos")).motivo)
        assertEquals("1/0 no es un número finito", Motivo.NoEsNumero, fallo(ejemplo.copy(a = "1/0")).motivo)
        assertEquals(Motivo.NoEsEntero, fallo(ejemplo.copy(maxIter = "10.5")).motivo)
        assertEquals(Motivo.NoEsEntero, fallo(ejemplo.copy(metodo = MetodoId.NEWTON_MODIFICADO, multiplicidad = "dos")).motivo)
        val negativa = fallo(ejemplo.copy(tolAbs = "-1"))
        assertEquals(CampoRaices.TOL_ABS, negativa.campo)
        assertEquals(CampoRaices.MAX_ITER, fallo(ejemplo.copy(maxIter = "0")).campo)
        assertEquals(CampoRaices.TOL_REL, fallo(ejemplo.copy(tolAbs = "0", tolRel = "1e-20")).campo)
    }

    @Test
    fun `la funcion usa las variables, las funciones y la unidad de angulo de la sesion`() = runBlocking<Unit> {
        val sesion = SesionCalculo()
        sesion.definir("k=2; g(t)=t^2-k")
        val (plan, fallo) = planear(EntradaRaices(funcion = "g(x)", metodo = MetodoId.BRENT, a = "0", b = "k"), sesion.interprete.contexto)
        assertNull(fallo)
        assertEquals(2.0, plan!!.b!!, 0.0)
        assertEquals(0.0, plan.f.evaluar(Math.sqrt(2.0)), 1e-15)
        sesion.cambiarModoAngulo(ModoAngulo.GRADOS)
        val (enGrados, _) = planear(EntradaRaices(funcion = "sin(x)-0.5", metodo = MetodoId.BRENT, a = "0", b = "90"), sesion.interprete.contexto)
        assertEquals("sin(30°) − 0,5 = 0", 0.0, enGrados!!.f.evaluar(30.0), 1e-12)
    }

    // ---------- cálculo ----------

    private suspend fun RaicesViewModel.calcularYEsperar(): SalidaRaices {
        calcular()
        return withTimeout(10_000) { estado.first { !it.enCurso && it.salida !is SalidaRaices.Nada || it.salida is SalidaRaices.ErrorEntrada } }.salida
    }

    @Test
    fun `calcular el ejemplo da la raiz, la traza y las dos graficas`() = runBlocking<Unit> {
        val vm = RaicesViewModel(SesionCalculo())
        vm.ejemplo()
        val s = assertIs<SalidaRaices.Terminada>(vm.calcularYEsperar())
        val exito = assertIs<Resultado.Exito<Raiz>>(s.resultado)
        assertEquals(2.0945514815423265, exito.valor.x, 1e-11)
        assertTrue(exito.traza!!.filas.isNotEmpty())
        assertNotNull(s.graficoResiduo)
        assertNotNull(s.graficoFuncion)
        assertEquals(MetodoId.RAICES_AUTOMATICO, s.metodo)
    }

    @Test
    fun `cada metodo de raices se puede lanzar desde el formulario`() = runBlocking<Unit> {
        val vm = RaicesViewModel(SesionCalculo())
        for (m in METODOS_RAICES.filter { it != MetodoId.TODAS_LAS_RAICES }) { // las raíces de un intervalo tienen su propia prueba
            val entrada = EntradaRaices(
                funcion = if (m == MetodoId.PUNTO_FIJO) "cos(x)" else "x^3-2*x-5", metodo = m,
                a = "2", b = "3", x0 = if (m == MetodoId.PUNTO_FIJO) "1" else "2.5", x1 = "3",
                derivada = if (m == MetodoId.NEWTON) "3*x^2-2" else "", segunda = if (m == MetodoId.HALLEY) "6*x" else "",
            )
            vm.cambiar(entrada)
            val s = assertIs<SalidaRaices.Terminada>(vm.calcularYEsperar(), m.name)
            val r = assertIs<Resultado.Exito<*>>(s.resultado, "$m: ${s.resultado}")
            val esperado = if (m == MetodoId.PUNTO_FIJO) 0.7390851332151607 else 2.0945514815423265
            assertEquals("$m", esperado, (r.valor as Raiz).x, 1e-9)
        }
    }

    @Test
    fun `un error de entrada no calcula y se senala el campo`() = runBlocking<Unit> {
        val vm = RaicesViewModel(SesionCalculo())
        vm.cambiar(EntradaRaices(funcion = "x-", metodo = MetodoId.BRENT))
        val s = assertIs<SalidaRaices.ErrorEntrada>(vm.calcularYEsperar())
        assertEquals(CampoRaices.FUNCION, s.campo)
        assertTrue(!vm.estado.value.enCurso)
    }

    @Test
    fun `un fallo del metodo se conserva con su traza y sus graficas`() = runBlocking<Unit> {
        val vm = RaicesViewModel(SesionCalculo())
        vm.cambiar(EntradaRaices(funcion = "x^2+1", metodo = MetodoId.BISECCION, a = "-1", b = "2"))
        val s = assertIs<SalidaRaices.Terminada>(vm.calcularYEsperar())
        val fallo = assertIs<Resultado.Fallo>(s.resultado)
        assertIs<ErrorNumerico.SinEncierro>(fallo.error)
        // no converge con pocas iteraciones: sí hay traza que mostrar
        vm.cambiar(vm.estado.value.entrada.copy(funcion = "x^3-2*x-5", a = "2", b = "3", maxIter = "3", tolAbs = "1e-14", tolRel = "1e-14"))
        val s2 = assertIs<SalidaRaices.Terminada>(vm.calcularYEsperar())
        assertIs<ErrorNumerico.NoConverge>(assertIs<Resultado.Fallo>(s2.resultado).error)
        assertTrue(s2.resultado.traza!!.filas.isNotEmpty())
        assertNotNull(s2.graficoResiduo)
    }

    @Test
    fun `un cambio de signo en un polo no se presenta como raiz`() = runBlocking<Unit> {
        val vm = RaicesViewModel(SesionCalculo())
        vm.cambiar(EntradaRaices(funcion = "tan(x)", metodo = MetodoId.BRENT, a = "1", b = "2"))
        val s = assertIs<SalidaRaices.Terminada>(vm.calcularYEsperar())
        assertIs<ErrorNumerico.RaizNoVerificada>(assertIs<Resultado.Fallo>(s.resultado).error)
    }

    @Test
    fun `guardar la raiz en una variable y usarla en la calculadora`() = runBlocking<Unit> {
        val sesion = SesionCalculo()
        val vm = RaicesViewModel(sesion)
        vm.ejemplo()
        val s = assertIs<SalidaRaices.Terminada>(vm.calcularYEsperar())
        val valor = Valor.Escalar(((s.resultado as Resultado.Exito<*>).valor as Raiz).x)
        assertEquals("raiz", vm.nombreSugerido())
        var error: ErrorNumerico? = ErrorNumerico.Cancelado
        vm.guardarComoVariable("raiz", valor) { error = it }
        assertNull(error)
        assertEquals("raiz_2", vm.nombreSugerido())
        assertEquals(valor.valor, (sesion.interprete.valorDe("raiz") as Valor.Escalar).valor, 0.0)
    }

    @Test
    fun `los avisos de la raiz multiple llegan hasta la pantalla`() = runBlocking<Unit> {
        val vm = RaicesViewModel(SesionCalculo())
        vm.cambiar(EntradaRaices(funcion = "(x-1)^3*exp(x)", metodo = MetodoId.NEWTON_NUMERICO, x0 = "2", tolAbs = "1e-8", tolRel = "1e-8", maxIter = "300"))
        val s = assertIs<SalidaRaices.Terminada>(vm.calcularYEsperar())
        val r = assertIs<Resultado.Exito<Raiz>>(s.resultado)
        assertTrue("avisos=${r.avisos}", r.avisos.any { it.codigo == CodigoAviso.RAIZ_MULTIPLE_SOSPECHADA })
    }

    // ---------- 3B: todas las raíces y orden de convergencia ----------

    @Test
    fun `todas las raices en un intervalo da la lista, la grafica con marcas y no hay grafica del residuo`() = runBlocking<Unit> {
        val vm = RaicesViewModel(SesionCalculo())
        vm.cambiar(EntradaRaices(funcion = "sin(x)", metodo = MetodoId.TODAS_LAS_RAICES, a = "0", b = "10"))
        val s = assertIs<SalidaRaices.Terminada>(vm.calcularYEsperar())
        val lista = assertIs<es.rafael.calcnumerica.core.roots.ListaRaices>(assertIs<Resultado.Exito<*>>(s.resultado).valor)
        assertEquals(4, lista.raices.size)
        assertNull(s.graficoResiduo)
        assertNotNull(s.graficoFuncion)
        assertNull(s.orden)
    }

    @Test
    fun `todas las raices exige el intervalo y no usa el punto inicial`() {
        val f = fallo(EntradaRaices(funcion = "sin(x)", metodo = MetodoId.TODAS_LAS_RAICES, a = "0"))
        assertEquals(CampoRaices.B, f.campo)
        val (plan, sin) = planear(EntradaRaices(funcion = "sin(x)", metodo = MetodoId.TODAS_LAS_RAICES, a = "0", b = "10", x0 = "basura!"))
        assertNull(sin)
        assertNotNull(plan)
    }

    @Test
    fun `sin raices en el intervalo es un fallo tipado con la grafica de f`() = runBlocking<Unit> {
        val vm = RaicesViewModel(SesionCalculo())
        vm.cambiar(EntradaRaices(funcion = "tan(x)", metodo = MetodoId.TODAS_LAS_RAICES, a = "1", b = "2"))
        val s = assertIs<SalidaRaices.Terminada>(vm.calcularYEsperar())
        assertIs<ErrorNumerico.SinRaices>(assertIs<Resultado.Fallo>(s.resultado).error)
        assertNotNull("se dibuja f para ver el polo", s.graficoFuncion)
        assertTrue(s.resultado.avisos.any { "discontinuidad" in it.mensaje })
    }

    @Test
    fun `un metodo iterativo informa del orden de convergencia observado`() = runBlocking<Unit> {
        val vm = RaicesViewModel(SesionCalculo())
        vm.cambiar(EntradaRaices(funcion = "x^3-2*x-5", metodo = MetodoId.NEWTON, x0 = "3", derivada = "3*x^2-2", tolAbs = "1e-300", tolRel = "4e-16", maxIter = "100"))
        val s = assertIs<SalidaRaices.Terminada>(vm.calcularYEsperar())
        val orden = s.orden?.orden
        assertNotNull(orden)
        assertEquals(2.0, orden!!, 0.3)
    }

    @Test
    fun `los metodos del menu son los de una raiz mas todas las raices y ninguno del laboratorio`() {
        assertEquals(MetodoId.RAICES_AUTOMATICO, METODOS_RAICES[0])
        assertEquals(MetodoId.TODAS_LAS_RAICES, METODOS_RAICES[1])
        assertEquals(12, METODOS_RAICES.size)
        assertTrue(METODOS_RAICES.none { it in setOf(MetodoId.COMPARACION_RAICES, MetodoId.REGIONES_ATRACCION, MetodoId.SENSIBILIDAD_RAIZ) })
    }

    // ---------------------------------------------------------------- fase 29A: los ejemplos con nombre

    @Test
    fun `cada ejemplo se calcula o falla como anuncia`() = runBlocking<Unit> {
        for (ej in EjemploRaices.entries) {
            val vm = RaicesViewModel(SesionCalculo())
            vm.ejemplo(ej)
            val s = assertIs<SalidaRaices.Terminada>(vm.calcularYEsperar(), "$ej")
            assertEquals("$ej", ej.falloEsperado, s.resultado is Resultado.Fallo)
        }
    }

    @Test
    fun `los ejemplos dan lo que dicen`() = runBlocking<Unit> {
        fun raiz(ej: EjemploRaices): Double = runBlocking {
            val vm = RaicesViewModel(SesionCalculo())
            vm.ejemplo(ej)
            ((assertIs<SalidaRaices.Terminada>(vm.calcularYEsperar()).resultado as Resultado.Exito).valor as Raiz).x
        }
        assertEquals(0.7390851332151607, raiz(EjemploRaices.PUNTO_FIJO), 1e-9)
        assertEquals(1.0, raiz(EjemploRaices.TRIPLE), 1e-8)
        assertEquals(Math.pow(2.0, 0.1) - 1, raiz(EjemploRaices.INTERES), 1e-12)
        val e = raiz(EjemploRaices.KEPLER)
        assertEquals(1.0, e - 0.3 * Math.sin(e), 1e-12)
    }

    @Test
    fun `el clasico conserva el metodo elegido y los demas traen el suyo`() {
        val vm = RaicesViewModel(SesionCalculo())
        vm.cambiar(vm.estado.value.entrada.copy(metodo = MetodoId.SECANTE))
        vm.ejemplo(EjemploRaices.CUBICA)
        assertEquals(MetodoId.SECANTE, vm.estado.value.entrada.metodo)
        assertEquals("x^3-2*x-5", vm.estado.value.entrada.funcion)
        vm.ejemplo(EjemploRaices.TODAS)
        assertEquals(MetodoId.TODAS_LAS_RAICES, vm.estado.value.entrada.metodo)
        assertEquals("", vm.estado.value.entrada.x0)
    }

    @Test
    fun `con rellena y calcula en Ajustes un ejemplo calcula solo`() = runBlocking<Unit> {
        val sesion = SesionCalculo()
        val vm = RaicesViewModel(sesion)
        vm.ejemplo(EjemploRaices.INTERES)
        assertEquals(SalidaRaices.Nada, vm.estado.value.salida) // por omisión solo rellena
        sesion.cambiarAjustes { it.copy(ejemploCalcula = true) }
        vm.ejemplo(EjemploRaices.KEPLER)
        val s = withTimeout(10_000) { vm.estado.first { !it.enCurso && it.salida is SalidaRaices.Terminada } }.salida
        assertIs<Resultado.Exito<*>>((s as SalidaRaices.Terminada).resultado)
        assertEquals(MetodoId.NEWTON, s.metodo)
    }
}
