package es.rafael.calcnumerica.core.plot

import java.lang.System
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Trabajo
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.common.ejecutarProtegido
import es.rafael.calcnumerica.core.deriv.FuncionMultivariable
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class Graficos3DTest {

    private fun superficie(f: (Double, Double) -> Double, a: Double, b: Double, n: Int): Superficie3D =
        (MallaSuperficie.muestrear(FuncionMultivariable { f(it[0], it[1]) }, a, b, a, b, n) as Resultado.Exito).valor

    // ---------- proyección de puntos conocidos ----------

    @Test
    fun `la proyeccion ortografica de los ejes con azimut y elevacion conocidos`() {
        val frente = Camara(azimut = 0.0, elevacion = 0.0, perspectiva = 0.0)
        // de frente: x a la derecha, z arriba, y hacia el fondo (−y se acerca)
        assertPunto(frente.proyectar(1.0, 0.0, 0.0), 1.0, 0.0, 0.0)
        assertPunto(frente.proyectar(0.0, 0.0, 1.0), 0.0, 1.0, 0.0)
        assertPunto(frente.proyectar(0.0, 1.0, 0.0), 0.0, 0.0, -1.0)
        // desde arriba: x a la derecha, y arriba, z hacia el observador
        val arriba = Camara(azimut = 0.0, elevacion = PI / 2, perspectiva = 0.0)
        assertPunto(arriba.proyectar(0.0, 1.0, 0.0), 0.0, 1.0, 0.0)
        assertPunto(arriba.proyectar(0.0, 0.0, 1.0), 0.0, 0.0, 1.0)
        // girar 90°: el eje x pasa a apuntar hacia el fondo… y el y a la izquierda
        val girada = Camara(azimut = PI / 2, elevacion = 0.0, perspectiva = 0.0)
        assertPunto(girada.proyectar(0.0, 1.0, 0.0), -1.0, 0.0, 0.0)
        assertPunto(girada.proyectar(1.0, 0.0, 0.0), 0.0, 0.0, -1.0)
        // el zoom escala la pantalla, no la profundidad
        assertPunto(Camara(0.0, 0.0, zoom = 2.0, perspectiva = 0.0).proyectar(1.0, 0.0, 1.0), 2.0, 2.0, 0.0)
    }

    @Test
    fun `la ortografica conserva las distancias en pantalla de un giro y la perspectiva agranda lo cercano`() {
        val c = Camara(azimut = 0.7, elevacion = 0.4, perspectiva = 0.0)
        val p = c.proyectar(0.3, -0.5, 0.8)
        val norma = sqrt(p[0] * p[0] + p[1] * p[1] + p[2] * p[2])
        assertEquals(sqrt(0.09 + 0.25 + 0.64), norma, 1e-15) // una rotación conserva la norma
        val per = Camara(azimut = 0.0, elevacion = 0.0, perspectiva = 0.3)
        val cerca = per.proyectar(1.0, -1.0, 0.0) // y = −1: más cerca
        val lejos = per.proyectar(1.0, 1.0, 0.0)
        assertTrue(cerca[0] > 1.0 && lejos[0] < 1.0, "cerca ${cerca[0]}, lejos ${lejos[0]}")
    }

    private fun assertPunto(p: DoubleArray, x: Double, y: Double, d: Double) {
        assertEquals(x, p[0], 1e-15, "pantalla x")
        assertEquals(y, p[1], 1e-15, "pantalla y")
        assertEquals(d, p[2], 1e-15, "profundidad")
    }

    // ---------- orden del pintor ----------

    @Test
    fun `el orden del pintor dibuja primero lo mas lejano`() {
        assertEquals(listOf(2, 0, 3, 1), OrdenPintor.orden(doubleArrayOf(-0.5, 0.9, -1.2, 0.1)).toList())
        // un plano inclinado z = x visto desde arriba: se pinta de abajo arriba; desde abajo, de arriba abajo
        val s = superficie({ x, _ -> x }, -1.0, 1.0, 4)
        val arriba = s.fotograma(Camara(0.0, PI / 2, perspectiva = 0.0)).ordenCeldas.map { s.alturaMedia(it) }
        val abajo = s.fotograma(Camara(0.0, -PI / 2, perspectiva = 0.0)).ordenCeldas.map { s.alturaMedia(it) }
        assertEquals(16, arriba.size)
        assertEquals(arriba.sorted(), arriba)
        assertEquals(abajo.sortedDescending(), abajo)
        assertTrue(arriba.first() < 0 && abajo.first() > 0)
    }

    // ---------- malla, sombreado y fotograma ----------

    @Test
    fun `la superficie sin x cos y en una malla de 60 por 60`() {
        val s = superficie({ x, y -> sin(x) * cos(y) }, -PI, PI, 60)
        assertEquals(61, s.n + 1)
        assertEquals(-1.0, s.zMin, 1e-3)
        assertEquals(1.0, s.zMax, 1e-3)
        val f = s.fotograma(Camara(0.6, 0.5))
        assertEquals(60 * 60, f.ordenCeldas.size)
        assertEquals(60 * 60 * 6 * 2, f.vertices.size) // dos triángulos (6 vértices, x e y) por celda
        assertEquals(60 * 60 * 6, f.colores.size)
        assertTrue(f.vertices.all { it.isFinite() && abs(it) < 10 })
        assertTrue(f.colores.all { (it ushr 24) == 0xFF }) // opacos
        assertEquals(12 * 4, f.ejes.size) // las 12 aristas de la caja
        assertTrue(f.etiquetas.map { it.texto }.containsAll(listOf("x", "y", "z")))
        // los colores cambian con la altura y con la luz (no es un color plano)
        assertTrue(f.colores.toSet().size > 100)
    }

    @Test
    fun `la silla x2 - y2 y los huecos donde f no esta definida`() {
        val silla = superficie({ x, y -> x * x - y * y }, -2.0, 2.0, 40)
        assertEquals(-4.0, silla.zMin, 1e-12)
        assertEquals(4.0, silla.zMax, 1e-12)
        val hueco = superficie({ x, y -> sqrt(1 - x * x - y * y) }, -1.0, 1.0, 40) // la semiesfera: fuera del disco no hay superficie
        val celdas = hueco.fotograma(Camara(0.3, 0.6)).ordenCeldas.size
        assertTrue(celdas in 1 until 40 * 40, "$celdas celdas")
        val nada = MallaSuperficie.muestrear(FuncionMultivariable { Double.NaN }, 0.0, 1.0, 0.0, 1.0, 10)
        assertIs<ErrorNumerico.FuncionNoDefinida>((nada as Resultado.Fallo).error)
        assertIs<ErrorNumerico.ParametroInvalido>((MallaSuperficie.muestrear(FuncionMultivariable { 0.0 }, 1.0, 1.0, 0.0, 1.0, 10) as Resultado.Fallo).error)
        assertIs<ErrorNumerico.ParametroInvalido>((MallaSuperficie.muestrear(FuncionMultivariable { 0.0 }, 0.0, 1.0, 0.0, 1.0, 1) as Resultado.Fallo).error)
    }

    @Test
    fun `un polo no aplasta la superficie (ventana robusta en z)`() {
        val s = superficie({ x, y -> 1 / (x * x + y * y) }, -1.0, 1.0, 41) // con un nodo en el origen: infinito → hueco
        assertTrue(s.zMax < 1e4, "zMax ${s.zMax}")
    }

    @Test
    fun `la helice cos t, sin t, t`() {
        val c = (Curva3D.muestrear(FuncionEscalar { cos(it) }, FuncionEscalar { sin(it) }, FuncionEscalar { it }, 0.0, 4 * PI, 400) as Resultado.Exito).valor
        assertEquals(400, c.t.size)
        for (k in c.t.indices) assertEquals(1.0, c.x[k] * c.x[k] + c.y[k] * c.y[k], 1e-12)
        val f = c.fotograma(Camara(0.4, 0.3))
        assertEquals(399 * 4, f.segmentos.size) // 399 segmentos de (x0, y0, x1, y1)
        assertTrue(f.segmentos.all { it.isFinite() })
        // un hueco corta la curva
        val rota = (Curva3D.muestrear(FuncionEscalar { it }, FuncionEscalar { sqrt(it) }, FuncionEscalar { 0.0 }, -1.0, 1.0, 21) as Resultado.Exito).valor
        assertTrue(rota.fotograma(Camara(0.0, 0.0)).segmentos.size / 4 < 20)
    }

    @Test
    fun `las salidas son tablas guardables`() {
        val s = superficie({ x, y -> x + y }, 0.0, 1.0, 4)
        val t = s.salidas().first().valor
        assertIs<Valor.Tabla>(t)
        assertEquals(listOf("x", "y", "z"), t.columnas)
        assertEquals(25, t.numFilas)
    }

    // ---------- muestreo cancelable y rendimiento ----------

    @Test
    fun `el muestreo es cancelable`() {
        var llamadas = 0
        val ctx = ContextoLimitado(Limites.Predeterminados, cancelado = { ++llamadas > 3 }, intervaloTiempo = 1)
        val r = ejecutarProtegido(Trabajo { c -> MallaSuperficie.muestrear(FuncionMultivariable { sin(it[0]) }, 0.0, 1.0, 0.0, 1.0, 200, c) }, ctx)
        assertIs<ErrorNumerico.Cancelado>(assertIs<Resultado.Fallo>(r).error)
        val r2 = ejecutarProtegido(Trabajo { c -> Curva3D.muestrear(FuncionEscalar { it }, FuncionEscalar { it }, FuncionEscalar { it }, 0.0, 1.0, 100_000, c) }, ContextoLimitado(Limites.Predeterminados, cancelado = { true }, intervaloTiempo = 1))
        assertIs<ErrorNumerico.Cancelado>(assertIs<Resultado.Fallo>(r2).error)
    }

    @Test
    fun `un fotograma de 60 por 60 se calcula en pocos milisegundos`() {
        val s = superficie({ x, y -> sin(x) * cos(y) }, -PI, PI, 60)
        repeat(20) { s.fotograma(Camara(it * 0.1, 0.5)) } // calentamiento
        val tiempos = (0 until 30).map { k ->
            val t0 = System.nanoTime()
            s.fotograma(Camara(k * 0.07, 0.4 + 0.01 * k))
            System.nanoTime() - t0
        }.sorted()
        val mediana = tiempos[tiempos.size / 2] / 1e6
        assertTrue(mediana < 10.0, "mediana $mediana ms")
    }
}
