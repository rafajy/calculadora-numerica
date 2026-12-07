package es.rafael.calcnumerica.core.plot

import es.rafael.calcnumerica.core.plataforma.toDouble
import java.lang.Math
import es.rafael.calcnumerica.core.common.Traza
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlotTest {
    private fun valores(m: List<Marca>) = m.map { it.valor }

    @Test
    fun `marcas lineales con numeros redondos`() {
        assertEquals(listOf(0.0, 0.2, 0.4, 0.6, 0.8, 1.0), valores(Ejes.marcasLineales(0.0, 1.0, 6)).map { Math.round(it * 10) / 10.0 })
        assertEquals(listOf(0.0, 2.0, 4.0, 6.0, 8.0, 10.0), valores(Ejes.marcasLineales(0.0, 10.0, 6)))
        assertEquals(listOf(-1.0, -0.5, 0.0, 0.5, 1.0), valores(Ejes.marcasLineales(-1.0, 1.0, 5)).map { Math.round(it * 10) / 10.0 })
        assertEquals(listOf(0.2, 0.4, 0.6), valores(Ejes.marcasLineales(0.13, 0.77, 5)).map { Math.round(it * 10) / 10.0 }, "0,13…0,77 con pasos de 0,2")
        assertEquals(listOf(100.0, 150.0, 200.0), valores(Ejes.marcasLineales(95.0, 205.0, 4)))
        assertEquals(listOf(-30.0, -20.0, -10.0, 0.0), valores(Ejes.marcasLineales(-33.0, 1.0, 5)))
    }

    @Test
    fun `todas las marcas caen dentro del rango y el paso es 1, 2 o 5 por una potencia de 10`() {
        val azar = java.util.Random(5)
        repeat(500) {
            val a = (azar.nextDouble() - 0.5) * Math.pow(10.0, azar.nextInt(10) - 4.0)
            val b = a + Math.abs(azar.nextDouble()) * Math.pow(10.0, azar.nextInt(10) - 4.0) + 1e-9
            val m = Ejes.marcasLineales(a, b, 6)
            assertTrue(m.all { it.valor >= a - 1e-9 * (b - a) && it.valor <= b + 1e-9 * (b - a) }, "[$a, $b]")
            assertTrue(m.size <= 12, "[$a, $b] → ${m.size} marcas")
            if (m.size >= 2) {
                val paso = m[1].valor - m[0].valor
                val mantisa = paso / Math.pow(10.0, Math.floor(Math.log10(paso)))
                assertTrue(listOf(1.0, 2.0, 5.0, 10.0).any { Math.abs(mantisa - it) < 1e-3 }, "paso $paso en [$a, $b]")
            }
        }
    }

    @Test
    fun `rangos degenerados no dan marcas ni se cuelgan`() {
        assertTrue(Ejes.marcasLineales(1.0, 1.0).isEmpty())
        assertTrue(Ejes.marcasLineales(2.0, 1.0).isEmpty())
        assertTrue(Ejes.marcasLineales(Double.NaN, 1.0).isEmpty())
        assertTrue(Ejes.marcasLineales(0.0, Double.POSITIVE_INFINITY).isEmpty())
        assertTrue(Ejes.marcasLogaritmicas(0.0, 10.0).isEmpty())
        assertTrue(Ejes.marcasLogaritmicas(-1.0, 10.0).isEmpty())
    }

    @Test
    fun `etiquetas con los decimales justos, coma decimal y notacion cientifica`() {
        assertEquals("0,5", Ejes.etiqueta(0.5, 0.1))
        assertEquals("2", Ejes.etiqueta(2.0, 1.0))
        assertEquals("0,25", Ejes.etiqueta(0.25, 0.05))
        assertEquals("0.5", Ejes.etiqueta(0.5, 0.1, '.'))
        assertEquals("0", Ejes.etiqueta(1e-17, 0.1))
        assertEquals("1e-5", Ejes.etiqueta(1e-5, 1e-5))
        assertEquals("2,5e7", Ejes.etiqueta(2.5e7, 5e6))
        assertEquals("-3", Ejes.etiqueta(-3.0, 1.0))
    }

    @Test
    fun `marcas logaritmicas por decada, con 2 y 5 cuando hay pocas decadas`() {
        assertEquals(listOf("1e-3", "1e-2", "1e-1", "1e0", "1e1"), Ejes.marcasLogaritmicas(1e-3, 10.0).filter { it.principal }.map { it.etiqueta }.also { assertEquals(5, it.size) })
        val pocas = Ejes.marcasLogaritmicas(1.0, 100.0)
        assertTrue(pocas.any { !it.principal && it.valor == 2.0 } && pocas.any { !it.principal && it.valor == 50.0 })
        val muchas = Ejes.marcasLogaritmicas(1e-12, 1e3)
        assertTrue(muchas.all { it.principal }, "con muchas décadas solo las potencias de 10")
    }

    @Test
    fun `fraccion lineal y logaritmica`() {
        assertEquals(0.25, Ejes.fraccion(2.5, 0.0, 10.0, TipoEscala.LINEAL))
        assertEquals(0.5, Ejes.fraccion(10.0, 1.0, 100.0, TipoEscala.LOGARITMICA)!!, 1e-12)
        assertNull(Ejes.fraccion(0.0, 1.0, 100.0, TipoEscala.LOGARITMICA))
        assertNull(Ejes.fraccion(-1.0, 1.0, 100.0, TipoEscala.LOGARITMICA))
        assertNull(Ejes.fraccion(Double.NaN, 0.0, 1.0, TipoEscala.LINEAL))
        assertEquals(-0.5, Ejes.fraccion(-5.0, 0.0, 10.0, TipoEscala.LINEAL), "fuera del rango se sale: lo recorta el dibujo")
    }

    @Test
    fun `la vista abarca los datos con margen, ignora NaN y no es nunca degenerada`() {
        val escena = PlotScene(listOf(Polilinea(doubleArrayOf(0.0, 1.0, Double.NaN, 2.0), doubleArrayOf(0.0, 5.0, Double.NaN, 10.0), 0)))
        val v = escena.vista()
        assertTrue(v.xMin < 0.0 && v.xMax > 2.0 && v.yMin < 0.0 && v.yMax > 10.0)
        val unPunto = PlotScene(listOf(Puntos(doubleArrayOf(3.0), doubleArrayOf(3.0), 0))).vista()
        assertTrue(unPunto.xMax > unPunto.xMin && unPunto.yMax > unPunto.yMin)
        val vacia = PlotScene(emptyList()).vista()
        assertTrue(vacia.xMax > vacia.xMin && vacia.yMax > vacia.yMin)
        val fija = PlotScene(listOf(Polilinea(doubleArrayOf(0.0, 1.0), doubleArrayOf(0.0, 1.0), 0)), EjeSpec(min = -5.0, max = 5.0)).vista()
        assertEquals(-5.0 to 5.0, fija.xMin to fija.xMax)
        val log = PlotScene(listOf(Polilinea(doubleArrayOf(0.0, 1.0, 2.0), doubleArrayOf(1e-10, 1e-3, 0.0), 0)), ejeY = EjeSpec(escala = TipoEscala.LOGARITMICA)).vista()
        assertTrue(log.yMin > 0.0 && log.yMin < 1e-10 && log.yMax > 1e-3, "el 0 no cuenta en una escala logarítmica: $log")
    }

    @Test
    fun `el grafico del residuo usa escala logaritmica, omite los ceros y trae sus ejes`() {
        val traza = Traza(listOf("k", "x", "f(x)", "otra"), listOf(
            doubleArrayOf(0.0, 2.0, 1.0, 0.0), doubleArrayOf(1.0, 1.5, 1e-3, 0.0), doubleArrayOf(2.0, 1.4, 1e-8, 0.0), doubleArrayOf(3.0, 1.4, 0.0, 0.0),
        ))
        val escena = GraficosRaiz.residuo(traza)!!
        assertEquals(TipoEscala.LOGARITMICA, escena.ejeY.escala)
        val linea = escena.primitivas.filterIsInstance<Polilinea>().single()
        assertEquals(listOf(0.0, 1.0, 2.0), linea.xs.toList(), "el residuo 0 no se puede dibujar en escala logarítmica")
        assertEquals(listOf(1.0, 1e-3, 1e-8), linea.ys.toList())
        assertNull(GraficosRaiz.residuo(Traza(listOf("a", "b"), listOf(doubleArrayOf(1.0, 2.0)))), "sin columnas k y f(x) no hay gráfica")
        assertNull(GraficosRaiz.residuo(Traza(listOf("k", "x", "f(x)"), emptyList())))
    }

    @Test
    fun `el grafico de la funcion corta la curva donde no esta definida y marca iteraciones y raiz`() {
        val traza = Traza(listOf("k", "x", "f(x)"), listOf(doubleArrayOf(0.0, 2.0, 4.0), doubleArrayOf(1.0, 1.0, 0.0)))
        val escena = GraficosRaiz.funcion(FuncionEscalar { Math.sqrt(it) - 1 }, -1.0, 4.0, traza, 1.0, muestras = 101)
        val curva = escena.primitivas.filterIsInstance<Polilinea>().single()
        assertTrue(curva.ys.take(20).all { it.isNaN() }, "para x < 0 la raíz cuadrada no existe: NaN corta la línea")
        assertTrue(curva.ys.last().isFinite())
        assertEquals(1, escena.primitivas.filterIsInstance<Puntos>().size)
        assertEquals(1.0, escena.primitivas.filterIsInstance<LineaVertical>().single().x)
        assertNotNull(escena.vista())
    }

    @Test
    fun `la ventana abarca iteraciones, intervalo y raiz con margen`() {
        val traza = Traza(listOf("k", "x", "f(x)"), listOf(doubleArrayOf(0.0, 2.0, 4.0), doubleArrayOf(1.0, 3.0, 1.0)))
        val (a, b) = GraficosRaiz.ventana(traza, 2.5, 1.0 to 3.5)
        assertTrue(a < 1.0 && b > 3.5)
        val (c, d) = GraficosRaiz.ventana(null, 5.0, null)
        assertTrue(c < 5.0 && d > 5.0)
        assertEquals(-1.0 to 1.0, GraficosRaiz.ventana(null, null, null))
    }
}

/** Gráficos del laboratorio de raíces (3B). */
class GraficosLaboratorioTest {
    private fun ctx() = es.rafael.calcnumerica.core.common.ContextoLimitado(es.rafael.calcnumerica.core.common.Limites.Predeterminados)

    @Test
    fun `una funcion con polos tiene una ventana vertical razonable y la curva se corta en el polo`() {
        val tan = es.rafael.calcnumerica.core.roots.FuncionEscalar { kotlin.math.tan(it) }
        val escena = GraficosRaiz.funcion(tan, 0.0, 3.0, null, null)
        val minimo = assertNotNull(escena.ejeY.min)
        val maximo = assertNotNull(escena.ejeY.max)
        assertTrue(maximo < 100.0 && minimo > -100.0, "ventana $minimo..$maximo")
        assertTrue(minimo < 0.0 && maximo > 0.0, "el 0 queda dentro")
        val curva = escena.primitivas.filterIsInstance<Polilinea>().single { it.color == GraficosRaiz.COLOR_CURVA }
        assertTrue(curva.ys.any { it.isNaN() }, "el polo corta la línea")
    }

    @Test
    fun `una funcion suave no cambia su ventana`() {
        val escena = GraficosRaiz.funcion(es.rafael.calcnumerica.core.roots.FuncionEscalar { it * it - 2 }, -3.0, 3.0, null, null)
        assertNull(escena.ejeY.min)
        assertNull(escena.ejeY.max)
    }

    @Test
    fun `ventanaY ignora unos pocos valores enormes pero no una funcion normal`() {
        assertNull(GraficosRaiz.ventanaY(DoubleArray(100) { it.toDouble() }))
        assertNull(GraficosRaiz.ventanaY(DoubleArray(5) { it.toDouble() }))
        val conPolo = DoubleArray(200) { kotlin.math.sin(it / 10.0) }.also { it[100] = 1e12; it[101] = -1e12 }
        val v = GraficosRaiz.ventanaY(conPolo)!!
        assertTrue(v.first < -1.0 && v.second > 1.0 && v.second < 5.0, "$v")
    }

    @Test
    fun `todas marca las raices por tipo y los descartes`() {
        val f = es.rafael.calcnumerica.core.roots.FuncionEscalar { kotlin.math.tan(it) }
        val r = es.rafael.calcnumerica.core.roots.TodasLasRaices.buscar(f, 0.0, 2.0, es.rafael.calcnumerica.core.roots.ParametrosRaiz(), ctx())
        val lista = (r as es.rafael.calcnumerica.core.common.Resultado.Exito).valor
        val escena = GraficosRaiz.todas(f, 0.0, 2.0, lista)
        assertEquals(1, escena.primitivas.filterIsInstance<LineaVertical>().size, "el polo descartado")
        assertEquals(1, escena.primitivas.filterIsInstance<Puntos>().size)
    }

    @Test
    fun `convergencia dibuja una linea por metodo y omite las trazas sin datos`() {
        val t = es.rafael.calcnumerica.core.common.Traza(listOf("k", "x", "f(x)"), List(4) { k -> doubleArrayOf(k.toDouble(), 1.0, Math.pow(10.0, -k.toDouble())) })
        val sin = es.rafael.calcnumerica.core.common.Traza(listOf("k", "y"), emptyList())
        val escena = GraficosRaiz.convergencia(listOf(t, sin, t))!!
        assertEquals(4, escena.primitivas.size)
        assertEquals(TipoEscala.LOGARITMICA, escena.ejeY.escala)
        assertNull(GraficosRaiz.convergencia(listOf(sin)))
    }

    @Test
    fun `sensibilidad dibuja la raiz y la condicion y omite lo que no existe`() {
        val l = doubleArrayOf(1.0, 2.0, 3.0)
        val s = es.rafael.calcnumerica.core.roots.SensibilidadRaiz(l, doubleArrayOf(1.0, Double.NaN, 1.7), doubleArrayOf(0.5, Double.NaN, 0.3), doubleArrayOf(0.5, Double.NaN, Double.NaN))
        val (raiz, condicion) = GraficosRaiz.sensibilidad(s)
        assertEquals(2, (raiz!!.primitivas[0] as Polilinea).xs.size)
        assertEquals(1, (condicion!!.primitivas[0] as Polilinea).xs.size)
        assertNull(GraficosRaiz.sensibilidad(es.rafael.calcnumerica.core.roots.SensibilidadRaiz(l, DoubleArray(3) { Double.NaN }, DoubleArray(3) { Double.NaN }, DoubleArray(3) { Double.NaN })).first)
    }
}

/** Gráficos de derivadas (4A). */
class GraficosDerivadasTest {
    private fun ctx() = es.rafael.calcnumerica.core.common.ContextoLimitado(es.rafael.calcnumerica.core.common.Limites.Predeterminados)

    @Test
    fun `el barrido de h dibuja tres curvas y el mejor paso en log-log`() {
        val r = (es.rafael.calcnumerica.core.deriv.BarridoH.barrer(es.rafael.calcnumerica.core.roots.FuncionEscalar { kotlin.math.sin(it) }, 1.0, es.rafael.calcnumerica.core.deriv.ParametrosDerivada(), ctx()) as es.rafael.calcnumerica.core.common.Resultado.Exito).valor
        val escena = GraficosDeriv.barrido(r)!!
        assertEquals(3, escena.primitivas.filterIsInstance<Polilinea>().size)
        assertEquals(1, escena.primitivas.filterIsInstance<LineaVertical>().size)
        assertEquals(TipoEscala.LOGARITMICA, escena.ejeX.escala)
        assertEquals(TipoEscala.LOGARITMICA, escena.ejeY.escala)
    }

    @Test
    fun `la tangente pasa por el punto con la pendiente dada`() {
        val escena = GraficosDeriv.tangente(es.rafael.calcnumerica.core.roots.FuncionEscalar { it * it }, 1.0, 2.0)!!
        val tangente = escena.primitivas.filterIsInstance<Polilinea>().single { it.discontinua }
        assertEquals(1.0, tangente.ys[0] + 2.0 * (1.0 - tangente.xs[0]), 1e-12)
        assertEquals(1, escena.primitivas.filterIsInstance<Puntos>().size)
        assertNull(GraficosDeriv.tangente(es.rafael.calcnumerica.core.roots.FuncionEscalar { Double.NaN }, 1.0, 1.0))
    }

    @Test
    fun `la esquina dibuja las dos tangentes laterales`() {
        val g = es.rafael.calcnumerica.core.roots.FuncionEscalar { kotlin.math.abs(it) }
        val i = (es.rafael.calcnumerica.core.deriv.DeteccionEsquinas.analizar(g, 0.0, ctx()) as es.rafael.calcnumerica.core.common.Resultado.Exito).valor
        val escena = GraficosDeriv.esquina(g, i)!!
        assertEquals(2, escena.primitivas.filterIsInstance<Polilinea>().count { it.discontinua })
    }

    @Test
    fun `los datos se dibujan como puntos y linea y se rechazan los incoherentes`() {
        assertEquals(2, GraficosDeriv.datos(doubleArrayOf(0.0, 1.0), doubleArrayOf(1.0, 2.0), "y")!!.primitivas.size)
        assertNull(GraficosDeriv.datos(doubleArrayOf(), doubleArrayOf(), "y"))
        assertNull(GraficosDeriv.datos(doubleArrayOf(1.0), doubleArrayOf(), "y"))
    }
}

/** Gráficos de integrales (4B). */
class GraficosIntegralesTest {
    private fun ctx() = es.rafael.calcnumerica.core.common.ContextoLimitado(es.rafael.calcnumerica.core.common.Limites.Predeterminados)
    private val g = es.rafael.calcnumerica.core.roots.FuncionEscalar { kotlin.math.exp(-it * it) }

    @Test
    fun `la curva de una regla compuesta es log-log y su pendiente es menos el orden`() {
        val r = es.rafael.calcnumerica.core.quad.Compuestas.integrar(es.rafael.calcnumerica.core.common.MetodoId.INTEG_TRAPECIO, g, 0.0, 1.0, 8, ctx()) as es.rafael.calcnumerica.core.common.Resultado.Exito
        val escena = GraficosInteg.convergencia(es.rafael.calcnumerica.core.common.MetodoId.INTEG_TRAPECIO, r.traza)!!
        assertEquals(TipoEscala.LOGARITMICA, escena.ejeX.escala)
        assertEquals(TipoEscala.LOGARITMICA, escena.ejeY.escala)
        val l = escena.primitivas.filterIsInstance<Polilinea>().single()
        val pendiente = (kotlin.math.ln(l.ys[3]) - kotlin.math.ln(l.ys[1])) / (kotlin.math.ln(l.xs[3]) - kotlin.math.ln(l.xs[1]))
        assertEquals(-2.0, pendiente, 0.15)
    }

    @Test
    fun `Romberg dibuja dos curvas y el global la del error contra las evaluaciones`() {
        val r = es.rafael.calcnumerica.core.quad.Romberg.integrar(es.rafael.calcnumerica.core.roots.FuncionEscalar { kotlin.math.exp(it) }, 0.0, 1.0, es.rafael.calcnumerica.core.quad.ParametrosIntegral(), ctx()) as es.rafael.calcnumerica.core.common.Resultado.Exito
        assertEquals(2, GraficosInteg.convergencia(es.rafael.calcnumerica.core.common.MetodoId.INTEG_ROMBERG, r.traza)!!.primitivas.filterIsInstance<Polilinea>().size)
        val s = es.rafael.calcnumerica.core.quad.GaussKronrodGlobal.integrar(es.rafael.calcnumerica.core.roots.FuncionEscalar { Math.sqrt(it) }, 0.0, 1.0, es.rafael.calcnumerica.core.quad.ParametrosIntegral(), ctx()) as es.rafael.calcnumerica.core.common.Resultado.Exito
        assertNotNull(GraficosInteg.convergencia(es.rafael.calcnumerica.core.common.MetodoId.INTEG_GK_GLOBAL, s.traza))
        assertNull(GraficosInteg.convergencia(es.rafael.calcnumerica.core.common.MetodoId.INTEG_SIMPSON_ADAPTATIVO, s.traza))
        assertNull(GraficosInteg.convergencia(es.rafael.calcnumerica.core.common.MetodoId.INTEG_TRAPECIO, null))
    }

    @Test
    fun `la funcion lleva la particion como lineas verticales, a lo sumo 150`() {
        val bordes = DoubleArray(1000) { it / 999.0 }
        val escena = GraficosInteg.funcion(g, 0.0, 1.0, bordes)!!
        val verticales = escena.primitivas.filterIsInstance<LineaVertical>().size
        assertTrue(verticales in 100..150, "$verticales")
        assertEquals(0, GraficosInteg.funcion(g, 0.0, 1.0, DoubleArray(0))!!.primitivas.filterIsInstance<LineaVertical>().size)
        assertNull(GraficosInteg.funcion(es.rafael.calcnumerica.core.roots.FuncionEscalar { Double.NaN }, 0.0, 1.0, bordes))
    }

    @Test
    fun `tanh-sinh y Filon tienen su curva de convergencia`() {
        val ts = es.rafael.calcnumerica.core.quad.TanhSinh.integrar(es.rafael.calcnumerica.core.roots.FuncionEscalar { 1 / kotlin.math.sqrt(it) }, 0.0, 1.0, es.rafael.calcnumerica.core.quad.ParametrosIntegral(), ctx()) as es.rafael.calcnumerica.core.common.Resultado.Exito
        assertNotNull(GraficosInteg.convergencia(es.rafael.calcnumerica.core.common.MetodoId.INTEG_TANH_SINH, ts.traza))
        val fi = es.rafael.calcnumerica.core.quad.Filon.integrar(es.rafael.calcnumerica.core.roots.FuncionEscalar { kotlin.math.exp(it) }, 0.0, 1.0, 50.0, false, 16, es.rafael.calcnumerica.core.quad.ParametrosIntegral(), ctx()) as es.rafael.calcnumerica.core.common.Resultado.Exito
        assertNotNull(GraficosInteg.convergencia(es.rafael.calcnumerica.core.common.MetodoId.INTEG_FILON, fi.traza))
    }

    @Test
    fun `la acumulada dibuja F con sus puntos y f, y se rechaza lo incoherente`() {
        val x = DoubleArray(21) { it * 0.1 }
        val escena = GraficosInteg.acumulada(x, DoubleArray(21) { kotlin.math.sin(x[it]) }, es.rafael.calcnumerica.core.roots.FuncionEscalar { kotlin.math.cos(it) })!!
        assertEquals(2, escena.primitivas.filterIsInstance<Polilinea>().size)
        assertEquals(1, escena.primitivas.filterIsInstance<Puntos>().size)
        assertNull(GraficosInteg.acumulada(DoubleArray(1), DoubleArray(1), es.rafael.calcnumerica.core.roots.FuncionEscalar { 0.0 }))
        assertNull(GraficosInteg.acumulada(x, DoubleArray(3), es.rafael.calcnumerica.core.roots.FuncionEscalar { 0.0 }))
    }
}
