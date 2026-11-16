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

    private fun ajuste(s: SalidaInterp): es.rafael.calcnumerica.core.interp.ResultadoAjuste =
        assertIs<Resultado.Exito<ConSalidas>>(terminada(s).resultado, terminada(s).resultado.toString()).valor as es.rafael.calcnumerica.core.interp.ResultadoAjuste

    @Test
    fun `la regresion del ejemplo da la recta de referencia con errores e IC y se guarda como funcion`() = runBlocking<Unit> {
        val sesion = SesionCalculo()
        val vm = InterpolacionViewModel(sesion)
        vm.cambiar(EntradaInterp(metodo = MetodoId.AJUSTE_POLINOMICO))
        vm.ejemplo()
        val s = vm.resolver(vm.estado.value.entrada)
        val r = ajuste(s)
        assertEquals(1.07333333333333333, r.coeficientes[0], 1e-12)
        assertEquals(1.99393939393939394, r.coeficientes[1], 1e-12)
        val p = assertNotNull(terminada(s).presentacion)
        assertEquals(2, p.parametros.size)
        assertTrue(p.parametros[1].startsWith("a1 = 1,99394 ± 0,026428"), p.parametros[1])
        assertTrue(p.parametros[1].contains("IC 95 %"))
        assertNotNull(p.tablaCoeficientes)
        assertNotNull(p.escenaResiduos)
        assertTrue(p.estadisticos!!.contains("R²"))
        assertNull(vm.guardarFuncion("recta"))
        assertEquals(r.valores[0], (sesion.interprete.ejecutar("recta(11)") as Resultado.Exito<Valor>).valor.let { (it as Valor.Escalar).valor })
    }

    @Test
    fun `la robusta del ejemplo baja el peso de los tres atipicos`() = runBlocking<Unit> {
        val vm = InterpolacionViewModel(SesionCalculo())
        for (perdida in es.rafael.calcnumerica.core.interp.Perdida.entries) {
            vm.cambiar(EntradaInterp(metodo = MetodoId.AJUSTE_ROBUSTO))
            vm.ejemplo()
            val r = ajuste(vm.resolver(vm.estado.value.entrada.copy(perdida = perdida)))
            assertEquals(2.0, r.coeficientes[0], 0.2)
            assertEquals(3.0, r.coeficientes[1], 0.05)
            val w = assertNotNull(r.pesosFinales)
            for (k in intArrayOf(3, 8, 12)) assertTrue(w[k] < 0.2, "$perdida: peso $k = ${w[k]}")
        }
    }

    @Test
    fun `el ajuste no lineal del ejemplo da la exponencial de referencia y valida sus campos`() = runBlocking<Unit> {
        val sesion = SesionCalculo()
        val vm = InterpolacionViewModel(sesion)
        vm.cambiar(EntradaInterp(metodo = MetodoId.AJUSTE_NO_LINEAL))
        vm.ejemplo()
        val s = vm.resolver(vm.estado.value.entrada)
        val r = ajuste(s)
        assertEquals(1.995719429, r.coeficientes[0], 1e-8)
        assertEquals(0.5008919752, r.coeficientes[1], 1e-9)
        assertEquals(listOf("y(x) = 1,99572*exp(0,500892*x)"), assertNotNull(terminada(s).presentacion).formula)
        assertNull(vm.guardarFuncion("g"))
        assertEquals(r.valores[0], (sesion.interprete.ejecutar("g(6)") as Resultado.Exito<Valor>).valor.let { (it as Valor.Escalar).valor })
        val e = vm.estado.value.entrada
        assertEquals(CampoInterp.PARAMETROS, assertIs<SalidaInterp.ErrorEntrada>(vm.resolver(e.copy(parametros = "a 1"))).campo)
        assertEquals(CampoInterp.PARAMETROS, assertIs<SalidaInterp.ErrorEntrada>(vm.resolver(e.copy(parametros = "a = 1, a = 2"))).campo)
        assertEquals(CampoInterp.PARAMETROS, assertIs<SalidaInterp.ErrorEntrada>(vm.resolver(e.copy(parametros = "x = 1"))).campo)
        assertEquals(CampoInterp.MODELO, assertIs<SalidaInterp.ErrorEntrada>(vm.resolver(e.copy(modelo = "a*exp(b*x"))).campo)
        assertEquals(CampoInterp.ITERACIONES, assertIs<SalidaInterp.ErrorEntrada>(vm.resolver(e.copy(maxIteraciones = "0"))).campo)
        // «y = …» delante del modelo vale
        assertEquals(1.995719429, ajuste(vm.resolver(e.copy(modelo = "y = a*exp(b*x)"))).coeficientes[0], 1e-8)
    }

    @Test
    fun `el ajuste con funciones base del ejemplo da la referencia de mpmath y se guarda como funcion`() = runBlocking<Unit> {
        val sesion = SesionCalculo()
        val vm = InterpolacionViewModel(sesion)
        vm.cambiar(EntradaInterp(metodo = MetodoId.AJUSTE_BASES))
        vm.ejemplo()
        val s = vm.resolver(vm.estado.value.entrada)
        assertEquals(MetodoId.AJUSTE_BASES, (terminada(s).resultado as Resultado.Exito).metodo)
        val r = ajuste(s)
        // tools/referencia/ajuste_bases.py (50 dígitos)
        val ref = doubleArrayOf(2.0676050521715924, 0.50309974946253332, -1.0710235419213605)
        val se = doubleArrayOf(0.042375079272526344, 0.0014893651907546331, 0.037482964006573725)
        for (k in 0..2) {
            assertEquals(ref[k], r.coeficientes[k], 1e-12 * maxOf(1.0, kotlin.math.abs(ref[k])), "a${k + 1}")
            assertEquals(se[k], assertNotNull(r.erroresEstandar)[k], 1e-10 * se[k], "se${k + 1}")
        }
        assertEquals(0.052214520143640878, assertNotNull(r.sigma), 1e-12)
        assertEquals(6.295390146270688, r.valores[0], 1e-11)
        val p = assertNotNull(terminada(s).presentacion)
        assertEquals(listOf("y(x) = 2,06761·sin(x) + 0,5031·exp(x) − 1,07102"), p.formula)
        assertTrue(p.parametros[0].startsWith("a1 (sin(x)) = 2,0676"), p.parametros[0])
        assertNull(vm.guardarFuncion("q"))
        assertEquals(r.valores[0], ((sesion.interprete.ejecutar("q(2.5)") as Resultado.Exito<Valor>).valor as Valor.Escalar).valor)
    }

    @Test
    fun `las funciones base se validan y la robusta usa la perdida elegida`() = runBlocking<Unit> {
        val sesion = SesionCalculo()
        sesion.interprete.definir("g(x) = x^2")
        val vm = InterpolacionViewModel(sesion)
        val e = EntradaInterp(metodo = MetodoId.AJUSTE_BASES, puntos = EJEMPLO_ATIPICOS)
        assertEquals(CampoInterp.BASES, assertIs<SalidaInterp.ErrorEntrada>(vm.resolver(e.copy(bases = "\n# nada\n"))).campo)
        val malo = assertIs<SalidaInterp.ErrorEntrada>(vm.resolver(e.copy(bases = "1\nsin(x")))
        assertEquals(CampoInterp.BASES, malo.campo)
        assertTrue((malo.motivo as Motivo.Texto).mensaje.startsWith("línea 2"), malo.motivo.toString())
        assertEquals(CampoInterp.BASES, assertIs<SalidaInterp.ErrorEntrada>(vm.resolver(e.copy(bases = "1\nq(x)"))).campo)
        // dependientes: fallo del método que nombra la sobrante
        val dep = assertIs<Resultado.Fallo>(terminada(vm.resolver(e.copy(bases = "x\n3*x"))).resultado)
        assertTrue("«3*x»" in dep.error.mensaje, dep.error.mensaje)
        // los prefijos «φ1 =» y las funciones de la sesión valen; sin robusta no hay tolerancia que validar
        val mco = ajuste(vm.resolver(e.copy(bases = "φ1 = 1\nphi2 = x\ng(x)", tolerancia = "")))
        assertEquals(3, mco.coeficientes.size)
        assertNull(mco.pesosFinales)
        // robusta: Huber deja los atípicos con poco peso y queda cerca de 2 + 3x
        assertEquals(CampoInterp.TOLERANCIA, assertIs<SalidaInterp.ErrorEntrada>(vm.resolver(e.copy(bases = "1\nx", robusta = true, tolerancia = ""))).campo)
        val rob = ajuste(vm.resolver(e.copy(bases = "1\nx", robusta = true, perdida = es.rafael.calcnumerica.core.interp.Perdida.HUBER)))
        assertEquals(3.0, rob.coeficientes[1], 0.05)
        val w = assertNotNull(rob.pesosFinales)
        for (k in intArrayOf(3, 8, 12)) assertTrue(w[k] < 0.2, "peso $k = ${w[k]}")
    }

    @Test
    fun `los pesos son la tercera columna solo si se pide`() = runBlocking<Unit> {
        val vm = InterpolacionViewModel(SesionCalculo())
        val datos = "0, 1, 1\n1, 2.5, 2\n2, 2.9, 1\n3, 4.4, 1\n4, 6.1, 1"
        val sin = assertIs<SalidaInterp.ErrorEntrada>(vm.resolver(EntradaInterp(metodo = MetodoId.AJUSTE_POLINOMICO, grado = "2", puntos = datos)))
        assertTrue((sin.motivo as Motivo.Texto).mensaje.contains("2 valores"))
        val con = ajuste(vm.resolver(EntradaInterp(metodo = MetodoId.AJUSTE_POLINOMICO, grado = "2", puntos = datos, conPesos = true)))
        val repetido = ajuste(vm.resolver(EntradaInterp(metodo = MetodoId.AJUSTE_POLINOMICO, grado = "2", puntos = "0, 1\n1, 2.5\n1, 2.5\n2, 2.9\n3, 4.4\n4, 6.1")))
        for (k in 0..2) assertEquals(repetido.coeficientes[k], con.coeficientes[k], 1e-12)
        assertEquals(CampoInterp.GRADO, assertIs<SalidaInterp.ErrorEntrada>(vm.resolver(EntradaInterp(metodo = MetodoId.AJUSTE_POLINOMICO, grado = "dos", puntos = "0, 1\n1, 2"))).campo)
    }

    private fun suavizado(s: SalidaInterp): es.rafael.calcnumerica.core.interp.ResultadoSuavizado =
        assertIs<Resultado.Exito<ConSalidas>>(terminada(s).resultado, terminada(s).resultado.toString()).valor as es.rafael.calcnumerica.core.interp.ResultadoSuavizado

    @Test
    fun `los tres suavizados del ejemplo dan tabla, graficas y se guardan como funcion tabulada`() = runBlocking<Unit> {
        val sesion = SesionCalculo()
        val vm = InterpolacionViewModel(sesion)
        for (m in listOf(MetodoId.SUAVIZADO_MEDIA_MOVIL, MetodoId.SUAVIZADO_SAVITZKY_GOLAY, MetodoId.SUAVIZADO_SPLINE)) {
            vm.cambiar(EntradaInterp(metodo = m))
            vm.ejemplo()
            val s = vm.resolver(vm.estado.value.entrada)
            val r = suavizado(s)
            assertEquals(41, r.x.size)
            // el ruido baja: lo suavizado se parece más a sin x que los datos
            val errDatos = r.x.indices.sumOf { (r.y[it] - kotlin.math.sin(r.x[it])).let { e -> e * e } }
            val errSuave = r.x.indices.sumOf { (r.suavizado[it] - kotlin.math.sin(r.x[it])).let { e -> e * e } }
            assertTrue(errSuave < 0.6 * errDatos, "$m: $errSuave frente a $errDatos")
            val p = assertNotNull(terminada(s).presentacion)
            assertTrue(p.esSuavizado)
            assertNotNull(p.escena)
            assertNotNull(p.escenaResiduos)
            assertEquals(41, assertNotNull(p.suavizado).numFilas)
            val nombre = "s_${m.ordinal}"
            assertNull(vm.guardarFuncion(nombre))
            val v = sesion.interprete.ejecutar("$nombre(2.25)")
            assertEquals(r.suavizado[9], (assertIs<Resultado.Exito<Valor>>(v).valor as Valor.Escalar).valor, 1e-15)
        }
        // el spline por GCV dice su λ y sus grados de libertad
        vm.cambiar(EntradaInterp(metodo = MetodoId.SUAVIZADO_SPLINE))
        vm.ejemplo()
        val p = assertNotNull(terminada(vm.resolver(vm.estado.value.entrada)).presentacion)
        assertTrue(p.estadisticos!!.contains("λ"), p.estadisticos)
    }

    @Test
    fun `los campos del suavizado se validan`() = runBlocking<Unit> {
        val vm = InterpolacionViewModel(SesionCalculo())
        vm.cambiar(EntradaInterp(metodo = MetodoId.SUAVIZADO_SAVITZKY_GOLAY))
        vm.ejemplo()
        val e = vm.estado.value.entrada
        assertEquals(CampoInterp.VENTANA, assertIs<SalidaInterp.ErrorEntrada>(vm.resolver(e.copy(ventana = "cinco"))).campo)
        assertEquals(CampoInterp.VENTANA, assertIs<SalidaInterp.ErrorEntrada>(vm.resolver(e.copy(ventana = "1"))).campo)
        assertEquals(CampoInterp.GRADO, assertIs<SalidaInterp.ErrorEntrada>(vm.resolver(e.copy(grado = ""))).campo)
        // una ventana par es un fallo del método con su motivo
        val par = terminada(vm.resolver(e.copy(ventana = "6"))).resultado
        assertTrue(par is Resultado.Fallo && par.error.mensaje.contains("impar"), "$par")
        // el spline a mano: λ obligatorio y ≥ 0; λ = 0 interpola
        val sp = EntradaInterp(metodo = MetodoId.SUAVIZADO_SPLINE, puntos = "0, 1\n1, 3\n2, 2\n3, 5", lambdaAuto = false)
        assertEquals(CampoInterp.LAMBDA, assertIs<SalidaInterp.ErrorEntrada>(vm.resolver(sp)).campo)
        assertEquals(CampoInterp.LAMBDA, assertIs<SalidaInterp.ErrorEntrada>(vm.resolver(sp.copy(lambda = "-1"))).campo)
        val r = suavizado(vm.resolver(sp.copy(lambda = "0")))
        for (i in 0 until 4) assertEquals(r.y[i], r.suavizado[i], 1e-12)
        // el punto de evaluación no se usa en el suavizado (aunque tenga basura)
        assertTrue(terminada(vm.resolver(sp.copy(lambda = "0.1", evaluar = "basura"))).resultado is Resultado.Exito)
    }
}
