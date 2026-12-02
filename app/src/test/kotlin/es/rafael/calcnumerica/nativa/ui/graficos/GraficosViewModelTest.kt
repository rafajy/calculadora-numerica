package es.rafael.calcnumerica.nativa.ui.graficos

import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.plot.Polilinea
import es.rafael.calcnumerica.nativa.sesion.FuncionVista
import es.rafael.calcnumerica.nativa.sesion.SesionCalculo
import es.rafael.calcnumerica.nativa.sesion.SolicitudGrafica
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class GraficosViewModelTest {
    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    /** Un ViewModel síncrono: todo se calcula en el hilo de la prueba y sin retardo de agrupación. */
    private fun vm(sesion: SesionCalculo = SesionCalculo()) = GraficosViewModel(sesion, UnconfinedTestDispatcher(), retardoMs = 0L).also { it.fijarTamano(720, 480) }

    private fun GraficosViewModel.con(entrada: EntradaGraficos): GraficosViewModel {
        cambiar(entrada)
        graficar()
        return this
    }

    private fun lineas(vm: GraficosViewModel) = vm.estado.value.primitivas.filterIsInstance<Polilinea>()

    @Test
    fun `sin x se grafica con una vista que la contiene entera`() {
        val v = vm().con(EntradaGraficos(curvas = listOf("sin(x)")))
        val s = v.estado.value
        assertTrue(s.hayGrafico); assertNull(s.error); assertFalse(s.trabajando)
        assertEquals(1, s.numeroDeCurvas)
        assertTrue(s.vista.yMin < -1.0 && s.vista.yMax > 1.0 && s.vista.yMax < 1.6, "vista ${s.vista}")
        val p = lineas(v).single()
        assertEquals(s.vista.xMin, p.xs.first(), 1e-9)
        assertEquals(s.vista.xMax, p.xs.last(), 1e-9)
        for (i in p.xs.indices) assertEquals(sin(p.xs[i]), p.ys[i], 0.0)
    }

    @Test
    fun `varias curvas llevan cada una su polilinea y el prefijo y igual se admite`() {
        val v = vm().con(EntradaGraficos(curvas = listOf("y = sin(x)", "cos(x)", "", "x/4")))
        assertEquals(3, v.estado.value.numeroDeCurvas)
        assertEquals(3, v.estado.value.polilineas.size)
        assertEquals(3, lineas(v).map { it.color }.toSet().size, "tres colores distintos")
    }

    @Test
    fun `un campo vacio o mal escrito se senala por su campo y su curva`() {
        val vacio = vm().con(EntradaGraficos(curvas = listOf("")))
        assertEquals(ErrorGraficos(CampoGrafico.CURVA, 0, Motivo.Falta), vacio.estado.value.error)
        assertFalse(vacio.estado.value.hayGrafico)
        val mal = vm().con(EntradaGraficos(curvas = listOf("sin(x)", "sin(x")))
        val e = assertNotNull(mal.estado.value.error)
        assertEquals(CampoGrafico.CURVA, e.campo); assertEquals(1, e.indice); assertIs<Motivo.Texto>(e.motivo)
        val producto = vm().con(EntradaGraficos(modo = ModoGrafico.IMPLICITAS, curvas = listOf("xy=1")))
        assertIs<Motivo.Texto>(producto.estado.value.error!!.motivo)
        assertTrue((producto.estado.value.error!!.motivo as Motivo.Texto).mensaje.contains("x*y"))
    }

    @Test
    fun `los parametros libres dan un deslizador y moverlo cambia la curva sin cambiar la vista`() {
        val v = vm().con(EntradaGraficos(curvas = listOf("a*sin(b*x)")))
        assertEquals(listOf("a", "b"), v.estado.value.deslizadores.map { it.nombre })
        assertTrue(v.estado.value.deslizadores.all { it.valor == 1.0 })
        val vista = v.estado.value.vista
        v.cambiarParametro("a", 3.0)
        assertEquals(vista, v.estado.value.vista)
        assertEquals(3.0, lineas(v).single().ys.max(), 0.05)
        v.cambiarParametro("b", 0.0)
        assertTrue(lineas(v).single().ys.all { abs(it) < 1e-12 })
        // el valor se acota al rango
        v.cambiarParametro("a", 99.0)
        assertEquals(5.0, v.estado.value.deslizadores.first { it.nombre == "a" }.valor, 0.0)
        v.cambiarRango("a", 0.0, 100.0)
        v.cambiarParametro("a", 99.0)
        assertEquals(99.0, v.estado.value.deslizadores.first { it.nombre == "a" }.valor, 0.0)
        v.cambiarRango("a", 10.0, 1.0) // inválido: se ignora
        assertEquals(100.0, v.estado.value.deslizadores.first { it.nombre == "a" }.max, 0.0)
    }

    /**
     * Auditoría 2026-11-29, CAMBIO-01 (DUDA-03): con `a = 3` en el proyecto, `a*sin(b*x)` usa el valor de `a` (las variables mandan) y solo `b` es
     * deslizador; el estado dice qué variables tapan un parámetro, y convertirlas las añade a «Con deslizador aunque ya sean variables».
     */
    @Test
    fun `las variables del proyecto que tapan un parametro se avisan y se pueden convertir en deslizadores`() {
        val sesion = SesionCalculo()
        sesion.interprete.definir("a = 3")
        val v = vm(sesion).con(EntradaGraficos(curvas = listOf("a*sin(b*x)")))
        assertEquals(listOf("b"), v.estado.value.deslizadores.map { it.nombre })
        assertEquals(listOf("a"), v.estado.value.tapados)
        v.deslizarTapados()
        assertEquals("a", v.estado.value.entrada.deslizar)
        assertEquals(listOf("a", "b"), v.estado.value.deslizadores.map { it.nombre })
        assertEquals(emptyList(), v.estado.value.tapados)
        // la variable x de la gráfica y las funciones no son «tapadas»
        sesion.interprete.definir("x = 4")
        sesion.interprete.definir("f(t) = t^2")
        val w = vm(sesion).con(EntradaGraficos(curvas = listOf("f(x) + c")))
        assertEquals(emptyList(), w.estado.value.tapados)
    }

    @Test
    fun `volver a graficar conserva el valor de un deslizador que sigue existiendo`() {
        val v = vm().con(EntradaGraficos(curvas = listOf("a*x")))
        v.cambiarParametro("a", 2.5)
        v.graficar()
        assertEquals(2.5, v.estado.value.deslizadores.single().valor, 0.0)
    }

    @Test
    fun `el zoom y el arrastre cambian la vista y la curva se vuelve a muestrear para ella`() {
        val v = vm().con(EntradaGraficos(curvas = listOf("sin(x)")))
        val antes = v.estado.value.vista
        v.transformar(0.5, 0.5, 4.0, 0.0, 0.0)
        val z = v.estado.value.vista
        assertEquals((antes.xMax - antes.xMin) / 4, z.xMax - z.xMin, 1e-9)
        val p = lineas(v).single()
        assertEquals(z.xMin, p.xs.first(), 1e-9); assertEquals(z.xMax, p.xs.last(), 1e-9)
        v.transformar(0.5, 0.5, 1.0, 0.5, 0.0) // medio ancho a la derecha
        val d = v.estado.value.vista
        assertEquals(z.xMin + 0.5 * (z.xMax - z.xMin), d.xMin, 1e-9)
        assertEquals(d.xMin, lineas(v).single().xs.first(), 1e-9)
        v.ajustar()
        assertEquals(antes, v.estado.value.vista)
    }

    @Test
    fun `sin gráfica los gestos no hacen nada`() {
        val v = vm()
        val antes = v.estado.value.vista
        v.transformar(0.5, 0.5, 3.0, 0.1, 0.1)
        assertEquals(antes, v.estado.value.vista)
    }

    @Test
    fun `una y igual a tan x no une las ramas y deja sus asintotas`() {
        val v = vm().con(EntradaGraficos(curvas = listOf("tan(x)")))
        val s = v.estado.value
        assertTrue(s.vista.yMax < 100 && s.vista.yMin > -100, "ventana ${s.vista}")
        assertTrue(s.primitivas.size > 3, "polos como verticales discontinuas además de la curva")
    }

    @Test
    fun `parametrica lissajous y polar rosa se grafican con ejes iguales`() {
        val par = vm().con(EntradaGraficos(modo = ModoGrafico.PARAMETRICAS, xt = "cos(3*t)", yt = "sin(2*t)"))
        val vp = par.estado.value.vista
        assertEquals(720.0 / 480.0, (vp.xMax - vp.xMin) / (vp.yMax - vp.yMin), 1e-9, "proporción de la pantalla")
        for (p in lineas(par)) for (i in p.xs.indices) assertTrue(abs(p.xs[i]) <= 1.0 + 1e-12 && abs(p.ys[i]) <= 1.0 + 1e-12)
        val rosa = vm().con(EntradaGraficos(modo = ModoGrafico.POLARES, curvas = listOf("cos(4*t)")))
        val d = lineas(rosa).single().let { p -> p.xs.indices.map { hypot(p.xs[it], p.ys[it]) }.filter { it.isFinite() } }
        assertEquals(1.0, d.max(), 1e-6)
    }

    /** Fase 20F: con «x desde» y «x hasta» la función se dibuja solo en ese intervalo, que es la ventana inicial y la de «Ajustar». */
    @Test
    fun `el intervalo de x limita el dibujo y es la ventana inicial`() {
        val v = vm().con(EntradaGraficos(curvas = listOf("sin(x)", "x/4"), xDesde = "0", xHasta = "2*pi"))
        assertNull(v.estado.value.error)
        val vista = v.estado.value.vista
        assertEquals(0.0, vista.xMin, 1e-12)
        assertEquals(2 * Math.PI, vista.xMax, 1e-12)
        // al alejarse, la curva no sale de [0, 2π]
        v.zoom(1.0 / 8)
        for (p in lineas(v)) {
            val xs = p.xs.filter { it.isFinite() }
            assertTrue(xs.min() >= 0.0 && xs.max() <= 2 * Math.PI, "la curva sale del intervalo: ${xs.min()}…${xs.max()}")
            assertEquals(0.0, xs.min(), 1e-9)
            assertEquals(2 * Math.PI, xs.max(), 1e-9)
        }
        // «Ajustar» vuelve al intervalo
        v.ajustar()
        assertEquals(vista, v.estado.value.vista)
        // escala 1e-8 y 1e8 en el intervalo
        for (e in listOf(1e-8, 1e8)) {
            val w = vm().con(EntradaGraficos(curvas = listOf("x^2"), xDesde = "${-3 * e}", xHasta = "${2 * e}"))
            assertEquals(-3 * e, w.estado.value.vista.xMin, 1e-12 * e)
            assertEquals(2 * e, w.estado.value.vista.xMax, 1e-12 * e)
            val ys = lineas(w).single().ys.filter { it.isFinite() }
            assertEquals(9 * e * e, ys.max(), 1e-6 * e * e)
            assertTrue(w.estado.value.vista.yMax >= 9 * e * e)
        }
    }

    @Test
    fun `el intervalo de y fija la ventana vertical`() {
        val v = vm().con(EntradaGraficos(curvas = listOf("x^3"), xDesde = "-2", xHasta = "2", yDesde = "-1", yHasta = "3"))
        val vista = v.estado.value.vista
        assertEquals(-2.0, vista.xMin, 1e-12); assertEquals(2.0, vista.xMax, 1e-12)
        assertEquals(-1.0, vista.yMin, 1e-12); assertEquals(3.0, vista.yMax, 1e-12)
        // en implícitas y contorno, la región dibujada es la de los intervalos
        val c = vm().con(EntradaGraficos(modo = ModoGrafico.IMPLICITAS, curvas = listOf("x^2+y^2=4"), xDesde = "0", xHasta = "3", yDesde = "0", yHasta = "3"))
        assertNull(c.estado.value.error)
        c.zoom(1.0 / 4)
        val p = lineas(c).single()
        var n = 0
        for (i in p.xs.indices) if (p.xs[i].isFinite()) {
            assertTrue(p.xs[i] >= -1e-9 && p.ys[i] >= -1e-9, "punto fuera del cuadrante: ${p.xs[i]}, ${p.ys[i]}")
            n++
        }
        assertTrue(n > 10)
    }

    @Test
    fun `los intervalos de dibujo se validan`() {
        assertEquals(CampoGrafico.X_HASTA, vm().con(EntradaGraficos(curvas = listOf("x"), xDesde = "3", xHasta = "1")).estado.value.error!!.campo)
        assertEquals(ErrorGraficos(CampoGrafico.X_HASTA, 0, Motivo.Falta), vm().con(EntradaGraficos(curvas = listOf("x"), xDesde = "1")).estado.value.error)
        assertEquals(ErrorGraficos(CampoGrafico.X_DESDE, 0, Motivo.Falta), vm().con(EntradaGraficos(curvas = listOf("x"), xHasta = "1")).estado.value.error)
        assertEquals(ErrorGraficos(CampoGrafico.Y_DESDE, 0, Motivo.NoEsNumero), vm().con(EntradaGraficos(curvas = listOf("x"), yDesde = "abc", yHasta = "1")).estado.value.error)
        assertEquals(CampoGrafico.Y_HASTA, vm().con(EntradaGraficos(curvas = listOf("x"), yDesde = "2", yHasta = "2")).estado.value.error!!.campo)
        // vacíos: la ventana automática de siempre
        val auto = vm().con(EntradaGraficos(curvas = listOf("sin(x)")))
        assertEquals(-10.0, auto.estado.value.vista.xMin, 1e-12)
    }

    @Test
    fun `el intervalo de t se valida`() {
        val v = vm().con(EntradaGraficos(modo = ModoGrafico.PARAMETRICAS, xt = "t", yt = "t", tMin = "3", tMax = "1"))
        assertEquals(CampoGrafico.T_MAX, v.estado.value.error!!.campo)
        val w = vm().con(EntradaGraficos(modo = ModoGrafico.POLARES, curvas = listOf("1"), tMin = "abc"))
        assertEquals(ErrorGraficos(CampoGrafico.T_MIN, 0, Motivo.NoEsNumero), w.estado.value.error)
    }

    @Test
    fun `una implicita admite izquierda igual derecha y sus puntos estan sobre la curva`() {
        val v = vm().con(EntradaGraficos(modo = ModoGrafico.IMPLICITAS, curvas = listOf("x^2+y^2=4")))
        assertNull(v.estado.value.error)
        val p = lineas(v).single()
        var n = 0
        for (i in p.xs.indices) if (p.xs[i].isFinite()) { assertEquals(2.0, hypot(p.xs[i], p.ys[i]), 0.03); n++ }
        assertTrue(n > 100)
        val parabola = vm().con(EntradaGraficos(modo = ModoGrafico.IMPLICITAS, curvas = listOf("y = x^2")))
        val q = lineas(parabola).single()
        for (i in q.xs.indices) if (q.xs[i].isFinite()) assertEquals(q.xs[i] * q.xs[i], q.ys[i], 0.05)
        val dos = vm().con(EntradaGraficos(modo = ModoGrafico.IMPLICITAS, curvas = listOf("x=y=1")))
        assertIs<Motivo.Texto>(dos.estado.value.error!!.motivo)
    }

    @Test
    fun `una implicita fuera de la vista avisa de que no hay curva`() {
        val v = vm().con(EntradaGraficos(modo = ModoGrafico.IMPLICITAS, curvas = listOf("x^2+y^2=-1")))
        assertNotNull(v.estado.value.aviso)
    }

    @Test
    fun `el contorno dibuja varios niveles con etiquetas y una vista cuadrada`() {
        val v = vm().con(EntradaGraficos(modo = ModoGrafico.CONTORNO, curvas = listOf("x^2+y^2"), niveles = "6"))
        val s = v.estado.value
        assertTrue(s.polilineas.size in 3..10, "niveles: ${s.polilineas.size}")
        assertTrue(s.primitivas.any { it is es.rafael.calcnumerica.core.plot.Texto })
        assertTrue(vm().con(EntradaGraficos(modo = ModoGrafico.CONTORNO, curvas = listOf("x"), niveles = "0")).estado.value.error!!.campo == CampoGrafico.NIVELES)
    }

    @Test
    fun `un toque cerca de la curva da su punto y lejos da el punto tocado`() {
        val v = vm().con(EntradaGraficos(curvas = listOf("x^2"), ))
        val s = v.estado.value
        // tocar donde está x = 3: la fracción x correspondiente; y sobre la curva en 9
        val fx = (3.0 - s.vista.xMin) / (s.vista.xMax - s.vista.xMin)
        val fy = (9.0 - s.vista.yMin) / (s.vista.yMax - s.vista.yMin)
        v.tocar(fx, fy, 600f, 400f, 24f)
        val l = assertNotNull(v.estado.value.lectura)
        assertTrue(l.enCurva); assertEquals(9.0, l.y, 0.2); assertEquals(l.x * l.x, l.y, 0.1)
        v.tocar(fx, 0.0, 600f, 400f, 5f) // abajo del todo, muy lejos de la parábola
        val m = assertNotNull(v.estado.value.lectura)
        assertFalse(m.enCurva)
        v.limpiarLectura()
        assertNull(v.estado.value.lectura)
    }

    @Test
    fun `el boton Grafica de una funcion pide su grafica y el modulo la toma al abrirse`() = runBlocking {
        val sesion = SesionCalculo()
        sesion.definir("f(x)=x^2-2")
        sesion.pedirGrafica(SolicitudGrafica.de(FuncionVista("f", listOf("x"), "x^2-2")))
        val v = vm(sesion)
        assertEquals(listOf("f(x)"), v.estado.value.entrada.curvas)
        assertTrue(v.estado.value.hayGrafico)
        assertEquals(1, v.estado.value.numeroDeCurvas)
        assertNull(sesion.graficaPendiente.value, "se consume")
        // para una función con parámetros: f(x, a) deja a como deslizador
        sesion.definir("g(x,a)=a*x")
        sesion.pedirGrafica(SolicitudGrafica.de(FuncionVista("g", listOf("x", "a"), "a*x")))
        val w = vm(sesion)
        assertEquals(listOf("a"), w.estado.value.deslizadores.map { it.nombre })
        // y (x, y) es un contorno
        sesion.definir("h(x,y)=x*y")
        sesion.pedirGrafica(SolicitudGrafica.de(FuncionVista("h", listOf("x", "y"), "x*y")))
        val h = vm(sesion)
        assertEquals(ModoGrafico.CONTORNO, h.estado.value.entrada.modo)
        assertTrue(h.estado.value.hayGrafico)
    }

    @Test
    fun `la solicitud de una funcion se construye segun sus parametros`() {
        assertEquals(SolicitudGrafica("f(x)"), SolicitudGrafica.de(FuncionVista("f", listOf("x"), "x")))
        assertEquals(SolicitudGrafica("f(x)"), SolicitudGrafica.de(FuncionVista("f", listOf("t"), "t")))
        assertEquals(SolicitudGrafica("g(x, a, b)", deslizadores = listOf("a", "b")), SolicitudGrafica.de(FuncionVista("g", listOf("t", "a", "b"), "t")))
        assertEquals(SolicitudGrafica("h(x, y)", contorno = true), SolicitudGrafica.de(FuncionVista("h", listOf("x", "y"), "x")))
    }

    @Test
    fun `una variable de la sesion con el nombre del parametro no quita el deslizador si se pide`() = runBlocking {
        val sesion = SesionCalculo()
        sesion.definir("a=3")
        // sin pedirlo, a es la variable (valor 3) y solo b es deslizador
        val sin = vm(sesion).con(EntradaGraficos(curvas = listOf("a*cos(b*x)")))
        assertEquals(listOf("b"), sin.estado.value.deslizadores.map { it.nombre })
        // pidiéndolo, a también (y vale 1 hasta que se mueve, no 3)
        val con = vm(sesion).con(EntradaGraficos(curvas = listOf("a*cos(b*x)"), deslizar = "a, b"))
        assertEquals(listOf("a", "b"), con.estado.value.deslizadores.map { it.nombre })
        assertEquals(1.0, lineas(con).single().ys.max(), 0.01)
        con.cambiarParametro("a", 4.0)
        assertEquals(4.0, lineas(con).single().ys.max(), 0.05)
        // un nombre pedido que no aparece se ignora; uno no válido es un error del campo
        val ignorado = vm(sesion).con(EntradaGraficos(curvas = listOf("x"), deslizar = "q"))
        assertTrue(ignorado.estado.value.deslizadores.isEmpty())
        val malo = vm(sesion).con(EntradaGraficos(curvas = listOf("x"), deslizar = "2x"))
        assertEquals(CampoGrafico.PARAMETROS, malo.estado.value.error!!.campo)
        val reservado = vm(sesion).con(EntradaGraficos(curvas = listOf("x"), deslizar = "pi"))
        assertEquals(CampoGrafico.PARAMETROS, reservado.estado.value.error!!.campo)
        Unit
    }

    @Test
    fun `el boton Grafica fuerza el deslizador del parametro aunque exista una variable con su nombre`() = runBlocking {
        val sesion = SesionCalculo()
        sesion.definir("a=3")
        sesion.definir("onda(t,a)=a*sin(t)")
        sesion.pedirGrafica(SolicitudGrafica.de(FuncionVista("onda", listOf("t", "a"), "a*sin(t)")))
        val v = vm(sesion)
        assertEquals(listOf("a"), v.estado.value.deslizadores.map { it.nombre })
        assertEquals(1.0, lineas(v).single().ys.max(), 0.01)
    }

    @Test
    fun `implicita y sinPrefijo`() {
        assertEquals("(x^2+y^2)-(4)", InterpreteGraficos.implicita("x^2+y^2 = 4"))
        assertEquals("x*y-1", InterpreteGraficos.implicita("x*y-1"))
        assertNull(InterpreteGraficos.implicita("a=b=c"))
        assertNull(InterpreteGraficos.implicita("=3"))
        assertEquals("sin(x)", InterpreteGraficos.sinPrefijo("  y = sin(x)"))
        assertEquals("sin(x)", InterpreteGraficos.sinPrefijo("sin(x)"))
        assertEquals("cos(t)", InterpreteGraficos.sinPrefijo("r=cos(t)"))
    }

    @Test
    fun `una variable de la sesion no es un parametro`() = runBlocking {
        val sesion = SesionCalculo()
        sesion.definir("k=3")
        val v = vm(sesion).con(EntradaGraficos(curvas = listOf("k*x")))
        assertTrue(v.estado.value.deslizadores.isEmpty())
        assertEquals(3 * lineas(v).single().xs[10], lineas(v).single().ys[10], 1e-12)
    }

    @Test
    fun `igualar los ejes da la proporcion de la pantalla`() {
        val v = vm().con(EntradaGraficos(curvas = listOf("sin(x)")))
        v.fijarTamano(600, 300)
        v.igualarEjes()
        val s = v.estado.value.vista
        assertEquals(2.0, (s.xMax - s.xMin) / (s.yMax - s.yMin), 1e-9)
    }

    @Test
    fun `el planificador usa el contexto de la sesion para las funciones del usuario`() = runBlocking {
        val sesion = SesionCalculo()
        sesion.definir("f(x)=x^3-x")
        val (plan, fallo) = InterpreteGraficos.planear(EntradaGraficos(curvas = listOf("f(x)")), sesion.interprete.contexto)
        assertNull(fallo); assertNotNull(plan)
        assertEquals(0.0, plan.funciones[0].evaluar(1.0), 0.0)
        val (_, f2) = InterpreteGraficos.planear(EntradaGraficos(curvas = listOf("f(x)")), Contexto())
        assertNotNull(f2, "sin la función definida es un error (foo(x) no es un parámetro)")
        Unit
    }

    // ---------- explorador (fase 5B) ----------

    private fun GraficosViewModel.marcas() = estado.value.marcadores

    @Test
    fun `el explorador halla el maximo y el minimo de sin x en 0 a 2 pi y los marca en la escena`() {
        val v = vm().con(EntradaGraficos(curvas = listOf("sin(x)"), desde = "0", hasta = "2*pi"))
        v.explorar(AccionExplorador.EXTREMOS)
        val m = v.marcas()
        assertEquals(2, m.size)
        assertEquals(es.rafael.calcnumerica.core.plot.TipoMarcador.MAXIMO, m[0].tipo)
        assertEquals(Math.PI / 2, m[0].x, 1e-7); assertEquals(1.0, m[0].y, 1e-13)
        assertEquals(3 * Math.PI / 2, m[1].x, 1e-7)
        assertFalse(v.estado.value.explorando)
        // la escena lleva un punto y una etiqueta numerada por marcador, además de las curvas y los ejes
        val prim = v.estado.value.escena().primitivas
        assertEquals(2, prim.count { it is es.rafael.calcnumerica.core.plot.Puntos && it.radio == 5f })
        assertTrue(prim.filterIsInstance<es.rafael.calcnumerica.core.plot.Texto>().map { it.texto }.containsAll(listOf("1", "2")))
    }

    @Test
    fun `sin intervalo el explorador usa lo que se ve y halla las 7 raices de sin x entre -10 y 10`() {
        val v = vm().con(EntradaGraficos(curvas = listOf("sin(x)")))
        v.explorar(AccionExplorador.RAICES)
        assertEquals(7, v.marcas().size)
        assertTrue(v.marcas().all { abs(it.y) < 1e-12 })
        // si se acerca la vista, explora solo esa parte
        v.transformar(0.5, 0.5, 5.0, 0.0, 0.0)
        v.explorar(AccionExplorador.RAICES)
        assertTrue(v.marcas().size in 1..2, "raíces dentro de la vista acercada: ${v.marcas().size}")
    }

    @Test
    fun `las intersecciones de dos curvas son las de f menos g y piden dos curvas distintas`() {
        val v = vm().con(EntradaGraficos(curvas = listOf("x^2", "x+2"), desde = "-3", hasta = "3", curvaA = 0, curvaB = 1))
        v.explorar(AccionExplorador.INTERSECCIONES)
        val m = v.marcas()
        assertEquals(listOf(-1.0, 2.0), m.map { Math.round(it.x * 1e6) / 1e6 })
        assertEquals(listOf(1.0, 4.0), m.map { Math.round(it.y * 1e6) / 1e6 })
        v.cambiar(v.estado.value.entrada.copy(curvaB = 0))
        v.explorar(AccionExplorador.INTERSECCIONES)
        assertEquals(CampoGrafico.CURVA_B, v.estado.value.errorExplorador!!.campo)
        v.cambiar(v.estado.value.entrada.copy(curvaB = 7))
        v.explorar(AccionExplorador.INTERSECCIONES)
        assertEquals(CampoGrafico.CURVA_B, v.estado.value.errorExplorador!!.campo)
    }

    @Test
    fun `el intervalo del explorador se valida`() {
        val v = vm().con(EntradaGraficos(curvas = listOf("sin(x)"), desde = "abc"))
        v.explorar(AccionExplorador.RAICES)
        assertEquals(ErrorGraficos(CampoGrafico.DESDE, 0, Motivo.NoEsNumero), v.estado.value.errorExplorador)
        v.cambiar(v.estado.value.entrada.copy(desde = "3", hasta = "1"))
        v.explorar(AccionExplorador.RAICES)
        assertEquals(CampoGrafico.HASTA, v.estado.value.errorExplorador!!.campo)
        assertNull(v.estado.value.exploracion)
        // corregido, el error desaparece
        v.cambiar(v.estado.value.entrada.copy(desde = "0", hasta = "7"))
        v.explorar(AccionExplorador.RAICES)
        assertNull(v.estado.value.errorExplorador)
        assertEquals(3, v.marcas().size)
    }

    @Test
    fun `un fallo del explorador se conserva con su motivo y no pone marcadores`() {
        val v = vm().con(EntradaGraficos(curvas = listOf("x^2+1"), desde = "-3", hasta = "3"))
        v.explorar(AccionExplorador.RAICES)
        val ex = v.estado.value.exploracion!!
        assertIs<es.rafael.calcnumerica.core.common.Resultado.Fallo>(ex.resultado)
        assertTrue(v.marcas().isEmpty())
    }

    @Test
    fun `mover un deslizador o graficar de nuevo borra los marcadores y los parametros cuentan`() {
        val v = vm().con(EntradaGraficos(curvas = listOf("a*sin(x)"), desde = "0", hasta = "2*pi"))
        v.cambiarParametro("a", 2.0)
        v.explorar(AccionExplorador.EXTREMOS)
        assertEquals(2.0, v.marcas()[0].y, 1e-12)
        v.cambiarParametro("a", 3.0)
        assertNull(v.estado.value.exploracion, "con otro valor de a los marcadores ya no valen")
        v.explorar(AccionExplorador.EXTREMOS)
        assertEquals(3.0, v.marcas()[0].y, 1e-12)
        v.graficar()
        assertNull(v.estado.value.exploracion)
    }

    @Test
    fun `fuera de las cartesianas el explorador no hace nada`() {
        val v = vm().con(EntradaGraficos(modo = ModoGrafico.IMPLICITAS, curvas = listOf("x^2+y^2=4")))
        v.explorar(AccionExplorador.RAICES)
        assertNull(v.estado.value.exploracion)
    }

    @Test
    fun `la tabla de curvas para el CSV son los puntos dibujados`() {
        val v = vm().con(EntradaGraficos(curvas = listOf("sin(x)", "cos(x)")))
        val t = assertNotNull(v.tablaDeCurvas())
        assertEquals(listOf("curva", "x", "y"), t.columnas)
        assertTrue(t.numFilas > 400)
        assertEquals(setOf(1.0, 2.0), (0 until t.numFilas).map { t[it, 0] }.toSet())
        assertNull(vm().tablaDeCurvas())
        val circulo = vm().con(EntradaGraficos(modo = ModoGrafico.IMPLICITAS, curvas = listOf("x^2+y^2=4")))
        assertTrue(circulo.tablaDeCurvas()!!.numFilas > 100)
    }

    @Test
    fun `fase 27H la region de un sistema de inecuaciones se sombrea y su frontera es la circunferencia`() {
        val v = vm().con(EntradaGraficos(modo = ModoGrafico.INECUACIONES, curvas = listOf("x^2 + y^2 <= 4", "y >= 0"), xDesde = "-3", xHasta = "3", yDesde = "-3", yHasta = "3"))
        val e = v.estado.value
        assertEquals(null, e.error)
        val t = e.primitivas.filterIsInstance<es.rafael.calcnumerica.core.plot.Triangulos>().single()
        // todos los vértices sombreados en el semidisco (con la tolerancia de un rectángulo)
        for (i in t.xs.indices) assertTrue(t.ys[i] >= -0.2 && Math.hypot(t.xs[i], t.ys[i]) <= 2.2, "(${t.xs[i]}, ${t.ys[i]})")
        // la frontera: puntos de la circunferencia con y ≥ 0 y del eje y = 0 con |x| ≤ 2
        for (l in lineas(v)) for (i in l.xs.indices) if (l.xs[i].isFinite()) assertTrue(Math.abs(Math.hypot(l.xs[i], l.ys[i]) - 2) < 0.05 || (Math.abs(l.ys[i]) < 1e-9 && Math.abs(l.xs[i]) <= 2.05), "(${l.xs[i]}, ${l.ys[i]})")
        // errores: sin desigualdad
        assertEquals(CampoGrafico.CURVA, vm().con(EntradaGraficos(modo = ModoGrafico.INECUACIONES, curvas = listOf("x = y"))).estado.value.error?.campo)
    }

    @Test
    fun `fase 27H datos en cajas y en dispersion`() {
        val v = vm().con(EntradaGraficos(modo = ModoGrafico.DATOS, curvas = listOf("1, 2, 3, 4, 5, 6, 7, 8, 9, 40", "2, 4, 4, 5")))
        assertEquals(null, v.estado.value.error)
        assertTrue(v.estado.value.primitivas.any { it is es.rafael.calcnumerica.core.plot.Puntos }) // el atípico 40
        val d = vm().con(EntradaGraficos(modo = ModoGrafico.DATOS, dispersion = true, curvas = listOf("1, 2, 3", "2, 4, 6")))
        assertEquals(null, d.estado.value.error)
        assertEquals(1, lineas(d).size) // la recta
        assertEquals(CampoGrafico.CURVA, vm().con(EntradaGraficos(modo = ModoGrafico.DATOS, dispersion = true, curvas = listOf("1, 2, 3", "2, 4"))).estado.value.error?.campo)
        assertEquals(CampoGrafico.CURVA, vm().con(EntradaGraficos(modo = ModoGrafico.DATOS, curvas = listOf("1, x"))).estado.value.error?.campo)
    }
}
