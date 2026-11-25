package es.rafael.calcnumerica.nativa.ui.integrales

import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.quad.Integral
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
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class IntegralesViewModelTest {
    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    private val base = EntradaInteg(funcion = "exp(-x^2)", a = "0", b = "1")

    private fun planear(e: EntradaInteg, c: Contexto = Contexto()) = InterpreteInteg.planear(e, c)
    private fun fallo(e: EntradaInteg) = planear(e).second!!

    private suspend fun IntegralesViewModel.calcularYEsperar(): SalidaInteg {
        calcular()
        return withTimeout(60_000) { estado.first { !it.enCurso && it.salida != SalidaInteg.Nada }.salida }
    }

    private fun valor(s: SalidaInteg): Double {
        val t = assertIs<SalidaInteg.Terminada>(s)
        return (assertIs<Resultado.Exito<*>>(t.resultado, t.resultado.toString()).valor as Integral).valor
    }

    @Test
    fun `cada metodo se interpreta con su formulario`() {
        for (m in METODOS_INTEGRACION) {
            val n = if (m == MetodoId.INTEG_SIMPSON_38) "9" else "8"
            val e = base.copy(metodo = m, n = n, omega = "10", singular = "0.5", puntosSalida = "11", b = if (m == MetodoId.INTEG_OSCILATORIA_INFINITA) "inf" else base.b)
            assertNull(planear(e).second, m.name)
        }
    }

    @Test
    fun `los campos mal escritos se senalan por su nombre`() {
        assertEquals(CampoInteg.FUNCION, fallo(base.copy(funcion = "")).campo)
        assertEquals(CampoInteg.FUNCION, fallo(base.copy(funcion = "x^")).campo)
        assertEquals(CampoInteg.A, fallo(base.copy(a = "")).campo)
        assertEquals(CampoInteg.B, fallo(base.copy(b = "basura!")).campo)
        assertEquals(CampoInteg.N, fallo(base.copy(metodo = MetodoId.INTEG_TRAPECIO, n = "0")).campo)
        assertEquals(CampoInteg.N, fallo(base.copy(metodo = MetodoId.INTEG_TRAPECIO, n = "x")).campo)
        assertEquals(CampoInteg.N, fallo(base.copy(metodo = MetodoId.INTEG_SIMPSON_13, n = "3")).campo)
        assertEquals(CampoInteg.N, fallo(base.copy(metodo = MetodoId.INTEG_SIMPSON_38, n = "4")).campo)
        assertEquals(CampoInteg.N, fallo(base.copy(metodo = MetodoId.INTEG_TRAPECIO, n = "99999999")).campo)
        assertEquals(CampoInteg.TOL_REL, fallo(base.copy(tolRel = "2")).campo)
        assertEquals(CampoInteg.TOL_ABS, fallo(base.copy(tolAbs = "-1")).campo)
        assertEquals(CampoInteg.MAX_SUB, fallo(base.copy(maxSubdivisiones = "0")).campo)
        assertEquals(CampoInteg.NIVELES, fallo(base.copy(metodo = MetodoId.INTEG_ROMBERG, niveles = "1")).campo)
    }

    @Test
    fun `solo se leen los campos que el metodo usa`() {
        // una regla con n fijo no usa tolerancias, subdivisiones ni niveles; un adaptativo no usa n
        assertNull(planear(base.copy(metodo = MetodoId.INTEG_TRAPECIO, n = "8", tolAbs = "?", tolRel = "?", maxSubdivisiones = "?", niveles = "?")).second)
        assertNull(planear(base.copy(metodo = MetodoId.INTEG_GK_GLOBAL, n = "basura", niveles = "basura")).second)
        assertNull(planear(base.copy(metodo = MetodoId.INTEG_ROMBERG, n = "x", maxSubdivisiones = "x")).second)
    }

    @Test
    fun `los limites admiten expresiones`() {
        val (plan, _) = planear(base.copy(a = "0", b = "pi", funcion = "sin(x)"))
        assertEquals(Math.PI, plan!!.b, 0.0)
    }

    @Test
    fun `cada metodo calcula su ejemplo con el valor correcto y sus graficas`() = runBlocking<Unit> {
        for (m in METODOS_INTEGRACION) {
            val vm = IntegralesViewModel(SesionCalculo())
            vm.cambiar(EntradaInteg(metodo = m))
            vm.ejemplo()
            val s = assertIs<SalidaInteg.Terminada>(vm.calcularYEsperar(), m.name)
            if (m in setOf(MetodoId.INTEG_FILON, MetodoId.INTEG_VALOR_PRINCIPAL, MetodoId.INTEG_ACUMULADA, MetodoId.INTEG_INFINITOS, MetodoId.INTEG_TANH_SINH, MetodoId.INTEG_GAUSS_PESO, MetodoId.INTEG_OSCILATORIA_INFINITA)) {
                assertIs<Resultado.Exito<*>>(s.resultado, "$m: ${s.resultado}")
                continue // su ejemplo no es la gaussiana en [0, 1]: tienen prueba propia
            }
            val tolerancia = when (m) {
                MetodoId.INTEG_RECT_IZQUIERDO, MetodoId.INTEG_RECT_DERECHO -> 0.05
                MetodoId.INTEG_PUNTO_MEDIO, MetodoId.INTEG_TRAPECIO -> 1e-3
                MetodoId.INTEG_SIMPSON_13, MetodoId.INTEG_SIMPSON_38 -> 1e-5
                MetodoId.INTEG_MONTE_CARLO -> 5e-3 // 10⁵ puntos al azar: ±1,96·σ/√N ≈ 1,2·10⁻³
                else -> 1e-9
            }
            assertEquals(0.7468241328124270, valor(s), tolerancia, m.name)
            assertTrue(s.graficos.any { it.etiqueta == "ig_grafica_funcion" }, "$m: dibuja la función")
        }
    }

    @Test
    fun `las reglas dan tabla de convergencia y curva y los adaptativos la particion`() = runBlocking<Unit> {
        val vm = IntegralesViewModel(SesionCalculo())
        vm.cambiar(base.copy(metodo = MetodoId.INTEG_SIMPSON_13, n = "8"))
        val regla = assertIs<SalidaInteg.Terminada>(vm.calcularYEsperar())
        assertEquals(listOf("ig_grafica_convergencia", "ig_grafica_funcion"), regla.graficos.map { it.etiqueta })
        assertEquals(listOf("n", "I(n)", "diferencia", "orden"), regla.resultado.traza!!.columnas)
        vm.cambiar(base.copy(metodo = MetodoId.INTEG_GK_ADAPTATIVO))
        val gk = assertIs<SalidaInteg.Terminada>(vm.calcularYEsperar())
        assertEquals(listOf("ig_grafica_funcion"), gk.graficos.map { it.etiqueta })
        vm.cambiar(base.copy(metodo = MetodoId.INTEG_ROMBERG))
        assertEquals(listOf("ig_grafica_convergencia", "ig_grafica_funcion"), assertIs<SalidaInteg.Terminada>(vm.calcularYEsperar()).graficos.map { it.etiqueta })
    }

    @Test
    fun `Monte Carlo lee N, la semilla y Halton, y es reproducible`() = runBlocking<Unit> {
        // fase 19F
        val mc = base.copy(metodo = MetodoId.INTEG_MONTE_CARLO, muestras = "20000", semilla = "5")
        assertEquals(CampoInteg.MUESTRAS, fallo(mc.copy(muestras = "10")).campo)
        assertEquals(CampoInteg.MUESTRAS, fallo(mc.copy(muestras = "1e5")).campo)
        assertEquals(CampoInteg.SEMILLA, fallo(mc.copy(semilla = "1.5")).campo)
        assertEquals(CampoInteg.A, fallo(mc.copy(a = "-inf")).campo)
        // con Halton la semilla no se lee; los campos de los demás métodos tampoco
        assertNull(planear(mc.copy(halton = true, semilla = "basura", n = "x", tolRel = "?")).second)
        val vm = IntegralesViewModel(SesionCalculo())
        vm.cambiar(mc)
        val a = assertIs<SalidaInteg.Terminada>(vm.calcularYEsperar())
        val b = assertIs<SalidaInteg.Terminada>(vm.calcularYEsperar())
        assertEquals(valor(a), valor(b), 0.0)
        assertEquals(0.7468241328124270, valor(a), 0.01)
        assertEquals(listOf("muestras", "integral", "error estimado"), a.resultado.traza!!.columnas)
        assertEquals(listOf("ig_grafica_convergencia", "ig_grafica_funcion"), a.graficos.map { it.etiqueta })
        vm.cambiar(mc.copy(halton = true))
        assertEquals(0.7468241328124270, valor(vm.calcularYEsperar()), 1e-4)
        vm.cambiar(mc.copy(semilla = "6"))
        assertTrue(valor(vm.calcularYEsperar()) != valor(a))
    }

    @Test
    fun `una integral que no converge se muestra como fallo con su motivo`() = runBlocking<Unit> {
        val vm = IntegralesViewModel(SesionCalculo())
        vm.cambiar(base.copy(metodo = MetodoId.INTEG_GK_GLOBAL, funcion = "cos(1/(x+1e-9))", maxSubdivisiones = "10"))
        val s = assertIs<SalidaInteg.Terminada>(vm.calcularYEsperar())
        assertIs<ErrorNumerico.NoConverge>(assertIs<Resultado.Fallo>(s.resultado).error)
    }

    @Test
    fun `un error de entrada no calcula`() = runBlocking<Unit> {
        val vm = IntegralesViewModel(SesionCalculo())
        vm.cambiar(base.copy(funcion = ""))
        assertEquals(CampoInteg.FUNCION, assertIs<SalidaInteg.ErrorEntrada>(vm.calcularYEsperar()).campo)
        assertTrue(!vm.estado.value.enCurso)
    }

    @Test
    fun `guardar la integral en una variable y usarla`() = runBlocking<Unit> {
        val sesion = SesionCalculo()
        val vm = IntegralesViewModel(sesion)
        vm.cambiar(base)
        val s = assertIs<SalidaInteg.Terminada>(vm.calcularYEsperar())
        val v = Valor.Escalar(((s.resultado as Resultado.Exito<*>).valor as Integral).valor)
        var error: ErrorNumerico? = ErrorNumerico.Cancelado
        vm.guardarComoVariable("I1", v) { error = it }
        assertNull(error)
        assertEquals(v.valor, (sesion.interprete.valorDe("I1") as Valor.Escalar).valor, 0.0)
        assertNotNull(vm.nombreSugerido())
    }

    @Test
    fun `el menu ofrece los diecinueve metodos de integracion (Monte Carlo en la 19F, Gauss con peso y oscilatoria en la 28)`() {
        assertEquals(19, METODOS_INTEGRACION.size)
        assertEquals(MetodoId.INTEG_GK_ADAPTATIVO, METODOS_INTEGRACION[0])
        assertTrue(METODOS_INTEGRACION.all { it.area == es.rafael.calcnumerica.core.common.Area.QUAD })
    }

    // ---------- 28B y 28C ----------

    @Test
    fun `Gauss con peso lee el peso, alfa, beta y los nodos, sin intervalo`() = runBlocking<Unit> {
        val g = base.copy(metodo = MetodoId.INTEG_GAUSS_PESO, funcion = "cos(x)", peso = es.rafael.calcnumerica.core.quad.PesoGauss.JACOBI, alfa = "-0.5", beta = "-0.5", nodos = "12")
        // a y b no se leen (el peso fija el intervalo); con Hermite tampoco α ni β, y con Laguerre no β
        assertNull(planear(g.copy(a = "basura", b = "")).second)
        assertNull(planear(g.copy(peso = es.rafael.calcnumerica.core.quad.PesoGauss.HERMITE, alfa = "x", beta = "x")).second)
        assertNull(planear(g.copy(peso = es.rafael.calcnumerica.core.quad.PesoGauss.LAGUERRE, beta = "x")).second)
        assertEquals(CampoInteg.ALFA, fallo(g.copy(alfa = "-1")).campo)
        assertEquals(CampoInteg.BETA, fallo(g.copy(beta = "-2")).campo)
        assertEquals(CampoInteg.NODOS, fallo(g.copy(nodos = "0")).campo)
        assertEquals(CampoInteg.NODOS, fallo(g.copy(nodos = "201")).campo)
        val vm = IntegralesViewModel(SesionCalculo())
        vm.cambiar(g)
        val s = assertIs<SalidaInteg.Terminada>(vm.calcularYEsperar())
        val r = assertIs<Resultado.Exito<*>>(s.resultado)
        // ∫₋₁¹ cos x/√(1 − x²) = π·J₀(1)
        assertEquals(Math.PI * 0.7651976865579666, (r.valor as es.rafael.calcnumerica.core.quad.IntegralConPeso).valor, 1e-14)
        assertEquals(listOf("i", "xᵢ", "wᵢ", "f(xᵢ)"), r.traza!!.columnas)
        assertTrue(r.comprobacion!!.superada)
        // el ejemplo: Hermite con cos x
        vm.cambiar(EntradaInteg(metodo = MetodoId.INTEG_GAUSS_PESO))
        vm.ejemplo()
        val ej = assertIs<Resultado.Exito<*>>(assertIs<SalidaInteg.Terminada>(vm.calcularYEsperar()).resultado)
        assertEquals(Math.sqrt(Math.PI) * Math.exp(-0.25), (ej.valor as es.rafael.calcnumerica.core.quad.IntegralConPeso).valor, 1e-14)
    }

    @Test
    fun `la oscilatoria exige b infinito y da pi medios en su ejemplo`() = runBlocking<Unit> {
        val o = base.copy(metodo = MetodoId.INTEG_OSCILATORIA_INFINITA, funcion = "1/x", a = "0", b = "inf", omega = "1")
        assertNull(planear(o).second)
        assertEquals(CampoInteg.B, fallo(o.copy(b = "10")).campo)
        assertEquals(CampoInteg.A, fallo(o.copy(a = "-inf")).campo)
        assertEquals(CampoInteg.OMEGA, fallo(o.copy(omega = "")).campo)
        val vm = IntegralesViewModel(SesionCalculo())
        vm.cambiar(EntradaInteg(metodo = MetodoId.INTEG_OSCILATORIA_INFINITA))
        vm.ejemplo()
        val s = assertIs<SalidaInteg.Terminada>(vm.calcularYEsperar())
        assertEquals(Math.PI / 2, valor(s), 1e-9)
        assertEquals(listOf("ig_grafica_convergencia"), s.graficos.map { it.etiqueta }) // la de Wynn; la función no (intervalo infinito)
        // f = 1: la integral no existe y lo dice
        vm.cambiar(o.copy(funcion = "1"))
        assertIs<Resultado.Fallo>(assertIs<SalidaInteg.Terminada>(vm.calcularYEsperar()).resultado)
    }

    // ---------- 4C ----------

    @Test
    fun `los limites infinitos se escriben inf o menos inf y solo los admite el metodo de limites infinitos`() {
        val inf = base.copy(metodo = MetodoId.INTEG_INFINITOS, a = "-inf", b = "inf")
        val (plan, fallo) = planear(inf)
        assertNull(fallo)
        assertEquals(Double.NEGATIVE_INFINITY, plan!!.a)
        assertEquals(Double.POSITIVE_INFINITY, plan.b)
        assertEquals(Double.POSITIVE_INFINITY, planear(inf.copy(a = "0", b = "∞")).first!!.b)
        assertEquals(Double.NEGATIVE_INFINITY, planear(inf.copy(a = "−∞", b = "0")).first!!.a, "con el signo menos tipográfico del teclado")
        assertEquals(CampoInteg.B, fallo(base.copy(b = "inf")).campo, "una regla no admite un límite infinito")
        assertEquals(CampoInteg.A, fallo(base.copy(metodo = MetodoId.INTEG_TANH_SINH, a = "-inf")).campo)
        assertEquals(CampoInteg.B, fallo(inf.copy(a = "inf", b = "inf")).campo)
    }

    @Test
    fun `los campos nuevos se validan cuando el metodo los usa`() {
        val filon = base.copy(metodo = MetodoId.INTEG_FILON, n = "16", omega = "100")
        assertNull(planear(filon).second)
        assertEquals(CampoInteg.OMEGA, fallo(filon.copy(omega = "")).campo)
        assertEquals(CampoInteg.OMEGA, fallo(filon.copy(omega = "x")).campo)
        assertEquals(CampoInteg.N, fallo(filon.copy(n = "0")).campo)
        val vp = base.copy(metodo = MetodoId.INTEG_VALOR_PRINCIPAL, singular = "0.5")
        assertNull(planear(vp).second)
        for (c in listOf("", "x", "0", "1", "2", "-1")) assertEquals(CampoInteg.SINGULAR, fallo(vp.copy(singular = c)).campo, "c=$c")
        val ac = base.copy(metodo = MetodoId.INTEG_ACUMULADA, puntosSalida = "51")
        assertNull(planear(ac).second)
        for (k in listOf("", "x", "1", "1000000")) assertEquals(CampoInteg.PUNTOS_SALIDA, fallo(ac.copy(puntosSalida = k)).campo, "k=$k")
        assertEquals(CampoInteg.B, fallo(ac.copy(a = "1", b = "0")).campo, "la tabla va de a hacia b")
    }

    @Test
    fun `los puntos especiales se leen como expresiones y deben estar dentro del intervalo`() {
        val e = base.copy(metodo = MetodoId.INTEG_GK_GLOBAL, a = "0", b = "pi", puntosEspeciales = "1, pi/2")
        val (plan, fallo) = planear(e)
        assertNull(fallo)
        assertEquals(listOf(1.0, Math.PI / 2), plan!!.puntosEspeciales.toList())
        for (p in listOf("x", "0", "pi", "4", "1,, 5")) assertEquals(CampoInteg.PUNTOS_ESPECIALES, fallo(e.copy(puntosEspeciales = p)).campo, "puntos=$p")
        // un método que no los usa los ignora aunque haya basura
        assertNull(planear(e.copy(metodo = MetodoId.INTEG_FILON, omega = "1", n = "16", puntosEspeciales = "basura!")).second)
    }

    @Test
    fun `cada metodo nuevo calcula su ejemplo con el valor correcto`() = runBlocking<Unit> {
        val esperado = mapOf(
            MetodoId.INTEG_TANH_SINH to 2.0, MetodoId.INTEG_INFINITOS to Math.sqrt(Math.PI), MetodoId.INTEG_VALOR_PRINCIPAL to 2.114501750751457,
            MetodoId.INTEG_FILON to (Math.E * (Math.cos(1000.0) + 1000 * Math.sin(1000.0)) - 1) / (1 + 1e6),
        )
        for ((m, v) in esperado) {
            val vm = IntegralesViewModel(SesionCalculo())
            vm.cambiar(EntradaInteg(metodo = m))
            vm.ejemplo()
            assertEquals(v, valor(vm.calcularYEsperar()), 1e-9, m.name)
        }
    }

    @Test
    fun `la acumulada da una funcion tabulada guardable, llamable en la calculadora, y su grafica`() = runBlocking<Unit> {
        val sesion = SesionCalculo()
        val vm = IntegralesViewModel(sesion)
        vm.cambiar(EntradaInteg(metodo = MetodoId.INTEG_ACUMULADA))
        vm.ejemplo()
        val s = assertIs<SalidaInteg.Terminada>(vm.calcularYEsperar())
        val acumulada = assertIs<es.rafael.calcnumerica.core.quad.Acumulada>(assertIs<Resultado.Exito<*>>(s.resultado).valor)
        assertEquals(101, acumulada.x.size)
        assertEquals(listOf("ig_grafica_acumulada"), s.graficos.map { it.etiqueta })
        var error: ErrorNumerico? = ErrorNumerico.Cancelado
        vm.guardarComoVariable("F", acumulada.salidas()[0].valor) { error = it }
        assertNull(error)
        val llamada = assertIs<Resultado.Exito<Valor>>(sesion.interprete.ejecutar("F(1.5)"))
        assertEquals(Math.sin(1.5), (llamada.valor as Valor.Escalar).valor, 1e-3)
    }

    @Test
    fun `los puntos especiales dividen la integral y la tabla es por tramos`() = runBlocking<Unit> {
        val vm = IntegralesViewModel(SesionCalculo())
        vm.cambiar(EntradaInteg(metodo = MetodoId.INTEG_GK_ADAPTATIVO, funcion = "floor(x)", a = "0", b = "3", puntosEspeciales = "1, 2"))
        val s = assertIs<SalidaInteg.Terminada>(vm.calcularYEsperar())
        assertEquals(3.0, valor(s), 1e-12)
        assertEquals(listOf("a", "b", "integral", "error", "evaluaciones"), s.resultado.traza!!.columnas)
        assertEquals(3, s.resultado.traza!!.filas.size)
        assertEquals(listOf("ig_grafica_funcion"), s.graficos.map { it.etiqueta })
    }

    @Test
    fun `una integral impropia divergente se muestra como fallo y un limite infinito no dibuja la funcion`() = runBlocking<Unit> {
        val vm = IntegralesViewModel(SesionCalculo())
        vm.cambiar(EntradaInteg(metodo = MetodoId.INTEG_INFINITOS, funcion = "1/x", a = "1", b = "inf", maxSubdivisiones = "200"))
        val s = assertIs<SalidaInteg.Terminada>(vm.calcularYEsperar())
        assertTrue(assertIs<Resultado.Fallo>(s.resultado).error.mensaje.contains("diverge", ignoreCase = true))
        vm.cambiar(EntradaInteg(metodo = MetodoId.INTEG_INFINITOS, funcion = "exp(-x)", a = "0", b = "inf"))
        val ok = assertIs<SalidaInteg.Terminada>(vm.calcularYEsperar())
        assertEquals(1.0, valor(ok), 1e-10)
        assertTrue(ok.graficos.none { it.etiqueta == "ig_grafica_funcion" }, "no hay intervalo finito que dibujar")
    }

    @Test
    fun `los modulos aplican los limites de Ajustes`() = runBlocking<Unit> {
        // 1,5 millones de evaluaciones: pasa con el tope por omisión (10 millones) y no con 1 millón
        val sesion = SesionCalculo()
        val vm = IntegralesViewModel(sesion)
        vm.cambiar(base.copy(funcion = "x", metodo = MetodoId.INTEG_TRAPECIO, n = "1500000"))
        assertEquals(0.5, valor(vm.calcularYEsperar()), 1e-12)
        sesion.cambiarAjustes { it.copy(evaluacionesMaximas = 1_000_000L) }
        val t = assertIs<SalidaInteg.Terminada>(vm.calcularYEsperar())
        val f = assertIs<Resultado.Fallo>(t.resultado)
        assertEquals(ErrorNumerico.LimiteEvaluaciones(1_000_000L), f.error)
    }

    @Test
    fun `una regla simple usa un solo panel de la regla y no lee n`() {
        // fase 16D: «regla simple» frente a «regla compuesta»; la simple es la de un panel (Simpson 1/3 toma 2 subintervalos y 3/8, 3)
        val esperado = mapOf(
            MetodoId.INTEG_RECT_IZQUIERDO to 1, MetodoId.INTEG_RECT_DERECHO to 1, MetodoId.INTEG_PUNTO_MEDIO to 1, MetodoId.INTEG_TRAPECIO to 1,
            MetodoId.INTEG_SIMPSON_13 to 2, MetodoId.INTEG_SIMPSON_38 to 3, MetodoId.INTEG_GAUSS_LEGENDRE5 to 1,
        )
        assertEquals(esperado.keys, REGLAS_INTEGRACION)
        for ((m, n) in esperado) {
            val plan = assertNotNull(planear(base.copy(metodo = m, reglaSimple = true, n = "basura")).first, m.name)
            assertEquals(n, plan.n, m.name)
            assertEquals(n, nReglaSimple(m), m.name)
            // compuesta: se lee n
            assertEquals(12, assertNotNull(planear(base.copy(metodo = m, reglaSimple = false, n = "12")).first).n, m.name)
        }
        // Filon también usa n, pero no es una «regla»: la marca no le afecta
        assertEquals(CampoInteg.N, fallo(base.copy(metodo = MetodoId.INTEG_FILON, omega = "10", reglaSimple = true, n = "basura")).campo)
    }

    @Test
    fun `el trapecio simple da el valor de la formula de un panel`() {
        val plan = assertNotNull(planear(EntradaInteg(metodo = MetodoId.INTEG_TRAPECIO, funcion = "x^2", a = "0", b = "2", reglaSimple = true)).first)
        val r = assertIs<Resultado.Exito<*>>(plan.ejecutar(es.rafael.calcnumerica.core.common.ContextoLimitado(es.rafael.calcnumerica.core.common.Limites.Predeterminados)))
        assertEquals(4.0, (r.valor as Integral).valor, 1e-15) // (b − a)·(f(a) + f(b))/2 = 2·4/2
    }

    @Test
    fun `los metodos se agrupan en reglas, adaptativos y casos especiales`() {
        assertEquals(METODOS_INTEGRACION.toSet(), GrupoInteg.entries.flatMap { g -> METODOS_INTEGRACION.filter { grupoDe(it) == g } }.toSet())
        assertEquals(GrupoInteg.REGLAS, grupoDe(MetodoId.INTEG_TRAPECIO))
        assertEquals(GrupoInteg.ADAPTATIVOS, grupoDe(MetodoId.INTEG_ROMBERG))
        assertEquals(GrupoInteg.ESPECIALES, grupoDe(MetodoId.INTEG_FILON))
        assertTrue(METODOS_INTEGRACION.filter { grupoDe(it) == GrupoInteg.REGLAS }.toSet() == REGLAS_INTEGRACION)
    }

    @Test
    fun `una funcion a trozos parte sola el intervalo en sus saltos con los adaptativos de regla abierta`() = runBlocking<Unit> {
        // fase 21A: ∫₀³ heaviside(x − 1) dx = 2
        val e = base.copy(funcion = "heaviside(x - 1)", a = "0", b = "3")
        for (m in listOf(MetodoId.INTEG_GK_ADAPTATIVO, MetodoId.INTEG_GK_GLOBAL, MetodoId.INTEG_TANH_SINH)) {
            val plan = planear(e.copy(metodo = m)).first!!
            assertEquals(listOf(1.0), plan.saltos.toList(), m.name)
            val r = plan.ejecutar(es.rafael.calcnumerica.core.common.ContextoLimitado(es.rafael.calcnumerica.core.common.Limites.Predeterminados))
            val exito = assertIs<Resultado.Exito<*>>(r, r.toString())
            assertEquals(2.0, (exito.valor as Integral).valor, 1e-12, m.name)
            assertTrue(exito.avisos.any { "salto" in it.mensaje && "x = 1" in it.mensaje }, m.name)
        }
        // con puntos especiales escritos, mandan ellos; las reglas cerradas no parten solas; sin condiciones, no hay saltos
        assertTrue(planear(e.copy(metodo = MetodoId.INTEG_GK_ADAPTATIVO, puntosEspeciales = "2")).first!!.saltos.isEmpty())
        assertTrue(planear(e.copy(metodo = MetodoId.INTEG_ROMBERG)).first!!.saltos.isEmpty())
        assertTrue(planear(base.copy(metodo = MetodoId.INTEG_GK_ADAPTATIVO)).first!!.saltos.isEmpty())
    }
}
