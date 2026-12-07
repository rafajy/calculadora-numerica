package es.rafael.calcnumerica.core.ode

import es.rafael.calcnumerica.core.plataforma.toDouble
import java.lang.Math
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Trabajo
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.common.ejecutarProtegido
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.plot.GraficosEdo
import es.rafael.calcnumerica.core.plot.Polilinea
import es.rafael.calcnumerica.core.plot.Puntos
import es.rafael.calcnumerica.core.testutil.CasosDeEscala
import es.rafael.calcnumerica.core.testutil.assertCercano
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Campo de direcciones, isoclinas, plano de fases y equilibrios (fase 19I). */
class CampoDireccionesTest {
    private fun ctx() = ContextoLimitado(Limites.Predeterminados)

    private fun <V : Any> exito(r: Resultado<*>): V {
        assertTrue(r is Resultado.Exito, "se esperaba éxito y fue $r")
        @Suppress("UNCHECKED_CAST")
        return r.valor as V
    }

    private fun sistema(texto: String): SistemaEdo = (ParserSistema.analizar(texto, Contexto()) as Analizado.Ok).valor

    private fun fases(s: SistemaEdo, v: VentanaPlano, malla: Int = 20): Resultado<PlanoFases> = CampoDirecciones.fases(s, v, malla, ctx())

    private fun lotka(a: Double, b: Double, c: Double, d: Double, s: Double = 1.0) =
        SistemaEdo(listOf("x", "y"), autonomo = true) { _, y, dy -> dy[0] = a * y[0] - b * y[0] * y[1] / s; dy[1] = d * y[0] * y[1] / s - c * y[1] }

    @Test
    fun `el analizador sabe si el sistema es autonomo`() {
        assertTrue(sistema("x' = y\ny' = -x").autonomo)
        assertTrue(sistema("x'' = -sin(x) - 0.5*x'").autonomo)
        assertFalse(sistema("y' = y - t").autonomo)
        assertFalse(sistema("x' = y\ny' = -x + cos(t)").autonomo)
        assertFalse(SistemaEdo(listOf("y")) { _, y, dy -> dy[0] = y[0] }.autonomo) // construido a mano: no se sabe, así que no
    }

    @Test
    fun `Lotka-Volterra tiene el equilibrio (c entre d, a entre b), un centro lineal, y la silla en el origen`() {
        val (a, b, c, d) = listOf(2.0 / 3, 4.0 / 3, 1.0, 1.0)
        val r = fases(lotka(a, b, c, d), VentanaPlano(-0.5, 3.0, -0.5, 2.0))
        val p = exito<PlanoFases>(r)
        assertEquals(2, p.equilibrios.size, "${p.equilibrios}")
        val origen = p.equilibrios[0]
        assertCercano(0.0, origen.x, tolRel = 0.0, tolAbs = 1e-12)
        assertCercano(0.0, origen.y, tolRel = 0.0, tolAbs = 1e-12)
        assertEquals(TipoEquilibrio.SILLA, origen.tipo)
        assertCercano(a, origen.re1, tolRel = 1e-8)
        assertCercano(-c, origen.re2, tolRel = 1e-8)
        val e = p.equilibrios[1]
        assertCercano(c / d, e.x, tolRel = 1e-12)
        assertCercano(a / b, e.y, tolRel = 1e-12)
        assertEquals(TipoEquilibrio.CENTRO, e.tipo)
        assertTrue(e.certificado)
        // valores propios ±i·√(ac)
        assertCercano(0.0, e.re1, tolRel = 0.0, tolAbs = 1e-8)
        assertCercano(sqrt(a * c), e.im1, tolRel = 1e-8)
        assertCercano(-sqrt(a * c), e.im2, tolRel = 1e-8)
        // el aviso: un centro lineal no demuestra un centro del no lineal
        val avisos = (r as Resultado.Exito).avisos
        assertTrue(avisos.any { it.mensaje.contains("centro") && it.mensaje.contains("no lineal") }, "$avisos")
        assertEquals(MetodoId.EDO_CAMPO_DIRECCIONES, r.metodo)
    }

    @Test
    fun `el pendulo amortiguado tiene un foco estable en 0 y sillas en mas y menos pi`() {
        val p = exito<PlanoFases>(fases(sistema("x'' = -sin(x) - 0.5*x'"), VentanaPlano(-4.0, 4.0, -3.0, 3.0)))
        assertEquals(listOf("x", "x′"), p.nombres)
        assertEquals(3, p.equilibrios.size, "${p.equilibrios}")
        val (izq, centro, der) = p.equilibrios
        assertCercano(-PI, izq.x, tolRel = 1e-12)
        assertCercano(PI, der.x, tolRel = 1e-12)
        assertEquals(TipoEquilibrio.SILLA, izq.tipo)
        assertEquals(TipoEquilibrio.SILLA, der.tipo)
        assertCercano(0.0, centro.x, tolRel = 0.0, tolAbs = 1e-12)
        assertEquals(TipoEquilibrio.FOCO_ESTABLE, centro.tipo)
        // λ = −1/4 ± i·√(1 − 1/16)
        assertCercano(-0.25, centro.re1, tolRel = 1e-8)
        assertCercano(sqrt(1 - 1.0 / 16), centro.im1, tolRel = 1e-8)
        // sin centros no hay aviso de centro
        val r = fases(sistema("x'' = -sin(x) - 0.5*x'"), VentanaPlano(-4.0, 4.0, -3.0, 3.0)) as Resultado.Exito
        assertFalse(r.avisos.any { it.mensaje.contains("centro") })
    }

    @Test
    fun `x' = x, y' = -y es una silla, y se distinguen los nodos y los focos inestables`() {
        val silla = exito<PlanoFases>(fases(sistema("x' = x\ny' = -y"), VentanaPlano(-1.0, 1.0, -1.0, 1.0))).equilibrios.single()
        assertEquals(TipoEquilibrio.SILLA, silla.tipo)
        assertCercano(1.0, silla.re1, tolRel = 1e-9)
        assertCercano(-1.0, silla.re2, tolRel = 1e-9)
        assertEquals(0.0, silla.im1)
        fun tipo(texto: String) = exito<PlanoFases>(fases(sistema(texto), VentanaPlano(-1.0, 1.0, -1.0, 1.0))).equilibrios.single().tipo
        assertEquals(TipoEquilibrio.NODO_ESTABLE, tipo("x' = -x\ny' = -2*y"))
        assertEquals(TipoEquilibrio.NODO_INESTABLE, tipo("x' = x + y\ny' = 2*y"))
        assertEquals(TipoEquilibrio.FOCO_INESTABLE, tipo("x' = 0.1*x - y\ny' = x + 0.1*y"))
        assertEquals(TipoEquilibrio.CENTRO, tipo("x' = y\ny' = -4*x"))
        // valor propio nulo: el linealizado no decide (x′ = x², y′ = −y)
        val r = fases(sistema("x' = x^2\ny' = -y"), VentanaPlano(-1.0, 1.0, -1.0, 1.0))
        val nh = exito<PlanoFases>(r).equilibrios
        assertTrue(nh.isNotEmpty() && nh.all { it.tipo == TipoEquilibrio.NO_HIPERBOLICO && abs(it.x) < 1e-3 }, "$nh")
        assertTrue((r as Resultado.Exito).avisos.any { it.mensaje.contains("valor propio nulo") }, "${r.avisos}")
    }

    @Test
    fun `las nulclinas de Lotka-Volterra son las rectas x = 0, y = a entre b, y = 0 y x = c entre d`() {
        val p = exito<PlanoFases>(fases(lotka(1.0, 2.0, 1.5, 1.0), VentanaPlano(-0.37, 3.0, -0.41, 2.0)))
        // x′ = x(1 − 2y) = 0 en x = 0 o y = 1/2; y′ = y(x − 1,5) = 0 en y = 0 o x = 1,5
        for ((xs, ys) in listOf(p.nulclinaX.xs to p.nulclinaX.ys)) for (k in xs.indices) if (!xs[k].isNaN()) assertTrue(abs(xs[k]) < 1e-9 || abs(ys[k] - 0.5) < 1e-9, "(${xs[k]}, ${ys[k]})")
        for (k in p.nulclinaY.xs.indices) if (!p.nulclinaY.xs[k].isNaN()) assertTrue(abs(p.nulclinaY.ys[k]) < 1e-9 || abs(p.nulclinaY.xs[k] - 1.5) < 1e-9)
        assertTrue(p.nulclinaX.xs.count { !it.isNaN() } > 20 && p.nulclinaY.xs.count { !it.isNaN() } > 20)
        // los equilibrios están en el cruce de una nulclina de cada
        assertEquals(listOf(0.0 to 0.0, 1.5 to 0.5), p.equilibrios.map { (Math.round(it.x * 1e9) / 1e9) to (Math.round(it.y * 1e9) / 1e9) })
    }

    @Test
    fun `y' = y - t tiene isoclinas rectas y la solucion por (0, 1) es y = t + 1`() {
        val s = sistema("y' = y - t")
        val v = VentanaPlano(-2.0, 2.0, -2.0, 3.0)
        val c = exito<CampoPendientes>(CampoDirecciones.pendientes(s, v, 15, doubleArrayOf(-1.0, 0.0, 1.0, 2.0), ctx()))
        assertEquals(4, c.isoclinas.size)
        for (iso in c.isoclinas) {
            val n = iso.xs.count { !it.isNaN() }
            assertTrue(n > 10, "la isoclina ${iso.nivel} tiene $n puntos")
            // la isoclina f = c es la recta y = t + c
            for (k in iso.xs.indices) if (!iso.xs[k].isNaN()) assertCercano(iso.xs[k] + iso.nivel, iso.ys[k], tolRel = 0.0, tolAbs = 1e-9)
        }
        // la pendiente en cada nodo es f(t, y)
        assertEquals(15 * 15, c.pendientes.size)
        for (k in 0 until 15 * 15) assertCercano(c.ys[k / 15] - c.ts[k % 15], c.pendientes[k], tolRel = 1e-15, tolAbs = 1e-15)
        // la solución por (0, 1): la isoclina c = 1, que es solución, y va de t = −2 a t = 2
        val tr = exito<Trayectoria>(CampoDirecciones.trayectoria(s, v, 0.0, 1.0, null, ctx()))
        assertCercano(-2.0, tr.xs.first(), tolRel = 1e-12)
        assertCercano(2.0, tr.xs.last(), tolRel = 1e-12)
        for (k in tr.xs.indices) assertCercano(tr.xs[k] + 1, tr.ys[k], tolRel = 1e-7, tolAbs = 1e-7)
        assertTrue(tr.xs.toList().zipWithNext().all { (p, q) -> q > p }, "t crece de un extremo al otro")
    }

    @Test
    fun `la trayectoria por un punto va hacia delante y hacia atras, y se detiene al salir de la ventana`() {
        val (a, b, c, d) = listOf(2.0 / 3, 4.0 / 3, 1.0, 1.0)
        val s = lotka(a, b, c, d)
        val v = VentanaPlano(-0.5, 3.0, -0.5, 2.0)
        val tr = exito<Trayectoria>(CampoDirecciones.trayectoria(s, v, 1.5, 1.0, 10.0, ctx()))
        // la cantidad conservada V = d·x − c·ln x + b·y − a·ln y
        fun conservada(x: Double, y: Double) = d * x - c * ln(x) + b * y - a * ln(y)
        val v0 = conservada(1.5, 1.0)
        for (k in tr.xs.indices) assertCercano(v0, conservada(tr.xs[k], tr.ys[k]), tolRel = 1e-6)
        assertCercano(-10.0, tr.ts.first(), tolRel = 1e-12)
        assertCercano(10.0, tr.ts.last(), tolRel = 1e-12)
        val inicio = tr.ts.indexOfFirst { it == 0.0 }
        assertTrue(inicio > 0)
        assertEquals(1.5, tr.xs[inicio])
        // el péndulo amortiguado cae al foco
        val pend = exito<Trayectoria>(CampoDirecciones.trayectoria(sistema("x'' = -sin(x) - 0.5*x'"), VentanaPlano(-4.0, 4.0, -3.0, 3.0), 1.0, 0.0, 40.0, ctx()))
        assertTrue(abs(pend.xs.last()) < 1e-3 && abs(pend.ys.last()) < 1e-3, "(${pend.xs.last()}, ${pend.ys.last()})")
        // hacia atrás, la silla x′ = x, y′ = −y se va de la ventana (más el margen): se para allí, sin llegar a t = −T
        val silla = exito<Trayectoria>(CampoDirecciones.trayectoria(sistema("x' = x\ny' = -y"), VentanaPlano(-1.0, 1.0, -1.0, 1.0), 0.5, 0.5, 20.0, ctx()))
        assertTrue(silla.ts.first() > -20.0 && silla.ts.last() < 20.0, "${silla.ts.first()} … ${silla.ts.last()}")
        assertTrue(abs(silla.ys.first()) <= CampoDirecciones.MARGEN_TRAYECTORIA + 1e-6 && abs(silla.xs.last()) <= CampoDirecciones.MARGEN_TRAYECTORIA + 1e-6)
        // las salidas: la tabla (t, x, y)
        val tabla = assertIs<Valor.Tabla>(tr.salidas()[0].valor)
        assertEquals(listOf("t", "x", "y"), tabla.columnas)
        assertEquals(tr.xs.size, tabla.numFilas)
    }

    @Test
    fun `escala 1e-8 y 1e8`() = CasosDeEscala.paraCadaEscala { s ->
        val p = exito<PlanoFases>(fases(lotka(1.0, 1.0, 1.0, 1.0, s), VentanaPlano(-0.5 * s, 3.0 * s, -0.5 * s, 3.0 * s)))
        assertEquals(2, p.equilibrios.size, "escala $s: ${p.equilibrios}")
        assertCercano(s, p.equilibrios[1].x, tolRel = 1e-10)
        assertCercano(s, p.equilibrios[1].y, tolRel = 1e-10)
        assertEquals(TipoEquilibrio.CENTRO, p.equilibrios[1].tipo)
        assertEquals(TipoEquilibrio.SILLA, p.equilibrios[0].tipo)
        assertTrue(abs(p.equilibrios[0].x) < 1e-10 * s)
        // la pendiente: y′ = y − t con t = s·T e y = s·Y es y′ = (y − t)/s; su isoclina f = 1 es la recta y = t + s, que es solución
        val sis = SistemaEdo(listOf("y")) { t, y, dy -> dy[0] = (y[0] - t) / s }
        val v = VentanaPlano(-2.0 * s, 2.0 * s, -2.0 * s, 3.0 * s)
        val c = exito<CampoPendientes>(CampoDirecciones.pendientes(sis, v, 10, doubleArrayOf(1.0), ctx()))
        for (k in c.isoclinas[0].xs.indices) if (!c.isoclinas[0].xs[k].isNaN()) assertCercano(c.isoclinas[0].xs[k] + s, c.isoclinas[0].ys[k], tolRel = 1e-9, tolAbs = 1e-9 * s)
        val tr = exito<Trayectoria>(CampoDirecciones.trayectoria(sis, v, 0.0, s, null, ctx()))
        for (k in tr.xs.indices) assertCercano(tr.xs[k] + s, tr.ys[k], tolRel = 1e-7, tolAbs = 1e-7 * s)
    }

    @Test
    fun `lo que no se puede dibujar es un error claro`() {
        fun invalido(r: Resultado<*>, texto: String? = null) {
            val e = assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(r).error)
            if (texto != null) assertTrue(e.mensaje.contains(texto), e.mensaje)
        }
        val v = VentanaPlano(-1.0, 1.0, -1.0, 1.0)
        invalido(fases(sistema("x' = y\ny' = -x + cos(t)"), v), "autónomo")
        invalido(fases(sistema("x' = y\ny' = z\nz' = -x"), v), "2")
        invalido(fases(sistema("y' = -y"), v))
        invalido(CampoDirecciones.pendientes(sistema("x' = y\ny' = -x"), v, 10, DoubleArray(0), ctx()))
        invalido(fases(sistema("x' = y\ny' = -x"), VentanaPlano(1.0, 1.0, -1.0, 1.0)))
        invalido(fases(sistema("x' = y\ny' = -x"), VentanaPlano(-1.0, 1.0, 2.0, 1.0)))
        invalido(fases(sistema("x' = y\ny' = -x"), VentanaPlano(-1.0, Double.POSITIVE_INFINITY, -1.0, 1.0)))
        invalido(fases(sistema("x' = y\ny' = -x"), v, CampoDirecciones.MIN_MALLA - 1))
        invalido(fases(sistema("x' = y\ny' = -x"), v, CampoDirecciones.MAX_MALLA + 1))
        invalido(CampoDirecciones.pendientes(sistema("y' = -y"), v, 10, DoubleArray(CampoDirecciones.MAX_ISOCLINAS + 1) { it.toDouble() }, ctx()))
        invalido(CampoDirecciones.trayectoria(sistema("x' = y\ny' = -x"), v, 0.5, 0.5, null, ctx()), "tiempo")
        invalido(CampoDirecciones.trayectoria(sistema("x' = y\ny' = -x"), v, 0.5, 0.5, -1.0, ctx()), "tiempo")
        invalido(CampoDirecciones.trayectoria(sistema("x' = y\ny' = -x"), v, 5.0, 0.5, 1.0, ctx()), "ventana")
        // un campo sin definir en ninguna parte, o una trayectoria desde un punto donde no está definido, es un fallo y no un dibujo vacío
        assertIs<Resultado.Fallo>(fases(sistema("x' = sqrt(-1 - x^2)\ny' = 1"), v))
        assertIs<Resultado.Fallo>(CampoDirecciones.trayectoria(sistema("y' = sqrt(y)"), VentanaPlano(0.0, 1.0, -1.0, 1.0), 0.5, -0.5, null, ctx()))
        // sin equilibrios en la ventana: éxito con un aviso
        val r = fases(sistema("x' = 1\ny' = x"), v)
        assertTrue(exito<PlanoFases>(r).equilibrios.isEmpty())
        assertTrue((r as Resultado.Exito).avisos.any { it.mensaje.contains("ningún equilibrio") })
    }

    @Test
    fun `cancelacion y limite de celdas`() {
        val s = sistema("x'' = -sin(x) - 0.5*x'")
        val v = VentanaPlano(-4.0, 4.0, -3.0, 3.0)
        val cancelado = ContextoLimitado(Limites.Predeterminados, cancelado = { true })
        assertIs<ErrorNumerico.Cancelado>(assertIs<Resultado.Fallo>(ejecutarProtegido(Trabajo { c -> CampoDirecciones.fases(s, v, 20, c) }, cancelado)).error)
        val pocas = ContextoLimitado(Limites(10_000_000L, 30_000L, 1000L))
        assertIs<ErrorNumerico.MemoriaInsuficiente>(assertIs<Resultado.Fallo>(ejecutarProtegido(Trabajo { c -> CampoDirecciones.fases(s, v, 20, c) }, pocas)).error)
    }

    @Test
    fun `las salidas y las graficas`() {
        val r = fases(lotka(1.0, 1.0, 1.0, 1.0), VentanaPlano(-0.5, 3.0, -0.5, 3.0), 12)
        val p = exito<PlanoFases>(r)
        val salidas = p.salidas()
        val eq = assertIs<Valor.Tabla>(salidas[0].valor)
        assertEquals(listOf("x", "y", "Re λ1", "Im λ1", "Re λ2", "Im λ2"), eq.columnas)
        assertEquals(2, eq.numFilas)
        assertIs<Valor.Vector>(salidas[1].valor) // el primer equilibrio
        val campo = salidas.last { it.valor is Valor.Tabla }.valor as Valor.Tabla
        assertEquals(listOf("x", "y", "x′", "y′"), campo.columnas)
        assertEquals(144, campo.numFilas)
        // la gráfica: las flechas (una polilínea cortada por NaN), las dos nulclinas, los equilibrios y las trayectorias trazadas
        val tr = exito<Trayectoria>(CampoDirecciones.trayectoria(lotka(1.0, 1.0, 1.0, 1.0), p.ventana, 2.0, 1.0, 10.0, ctx()))
        val escena = GraficosEdo.planoFases(p, listOf(tr))
        assertEquals(-0.5, escena.ejeX.min)
        assertEquals(3.0, escena.ejeY.max)
        assertEquals("x", escena.ejeX.etiqueta)
        val lineas = escena.primitivas.filterIsInstance<Polilinea>()
        assertTrue(lineas.size >= 4, "flechas, 2 nulclinas y la trayectoria")
        assertTrue(lineas.any { l -> l.xs.count { it.isNaN() } >= 144 }, "una flecha por nodo")
        assertTrue(lineas.any { it.xs.contentEquals(tr.xs) })
        assertTrue(escena.primitivas.filterIsInstance<Puntos>().sumOf { it.xs.size } >= 2)
        // la de pendientes: segmentos e isoclinas
        val c = exito<CampoPendientes>(CampoDirecciones.pendientes(sistema("y' = y - t"), VentanaPlano(-2.0, 2.0, -2.0, 3.0), 10, doubleArrayOf(0.0, 1.0), ctx()))
        val e2 = GraficosEdo.pendientes(c, emptyList())
        assertEquals("t", e2.ejeX.etiqueta)
        assertEquals("y", e2.ejeY.etiqueta)
        assertTrue(e2.primitivas.filterIsInstance<Polilinea>().size >= 3)
        val s2 = c.salidas()
        assertEquals(listOf("t", "y", "f(t, y)"), (s2[0].valor as Valor.Tabla).columnas)
    }
}
