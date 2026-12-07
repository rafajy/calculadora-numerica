package es.rafael.calcnumerica.core.interp

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.testutil.CasosDeEscala
import es.rafael.calcnumerica.core.testutil.assertCercano
import java.util.Random
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SuavizadoTest {

    private fun exito(r: Resultado<ResultadoSuavizado>): ResultadoSuavizado {
        assertTrue(r is Resultado.Exito, "se esperaba éxito y fue $r")
        return r.valor
    }

    private fun maxDif(a: DoubleArray, b: DoubleArray) = a.indices.maxOf { abs(a[it] - b[it]) }
    private fun rms(a: DoubleArray, b: DoubleArray) = sqrt(a.indices.sumOf { (a[it] - b[it]) * (a[it] - b[it]) } / a.size)

    /** Un seno con ruido gaussiano de semilla fija: 101 puntos en [0, 2π], σ = 0,1. */
    private val xSeno = DoubleArray(101) { 2 * PI * it / 100 }
    private val senoLimpio = DoubleArray(101) { sin(xSeno[it]) }
    private val senoRuidoso = Random(20261116L).let { rnd -> DoubleArray(101) { senoLimpio[it] + 0.1 * rnd.nextGaussian() } }

    // ---------- Savitzky–Golay ----------

    @Test
    fun `los coeficientes de Savitzky-Golay de 5 puntos y grado 2 son los del articulo`() {
        val c = Suavizado.coeficientesSavitzkyGolay(5, 2)
        val esperado = doubleArrayOf(-3.0, 12.0, 17.0, 12.0, -3.0).map { it / 35 }
        for (k in 0 until 5) assertCercano(esperado[k], c[k], tolRel = 1e-13, tolAbs = 1e-15)
        val c7 = Suavizado.coeficientesSavitzkyGolay(7, 2)
        val e7 = doubleArrayOf(-2.0, 3.0, 6.0, 7.0, 6.0, 3.0, -2.0).map { it / 21 }
        for (k in 0 until 7) assertCercano(e7[k], c7[k], tolRel = 1e-13, tolAbs = 1e-15)
        // la derivada primera de 5 puntos y grado 2: (−2, −1, 0, 1, 2)/10 (con paso 1)
        val d = Suavizado.coeficientesSavitzkyGolay(5, 2, derivada = 1)
        val ed = doubleArrayOf(-2.0, -1.0, 0.0, 1.0, 2.0).map { it / 10 }
        for (k in 0 until 5) assertCercano(ed[k], d[k], tolRel = 1e-13, tolAbs = 1e-15)
    }

    @Test
    fun `un polinomio de grado menor o igual que el elegido no cambia, tampoco en los bordes ni con abscisas irregulares`() {
        val x = DoubleArray(30) { val t = it / 29.0; 3 * t + 0.4 * t * t + 0.05 * sin(7.0 * it) } // crecientes, no equiespaciadas
        val p = { v: Double -> 2 - v + 0.5 * v * v - 0.1 * v * v * v }
        val dp = { v: Double -> -1 + v - 0.3 * v * v }
        val y = DoubleArray(x.size) { p(x[it]) }
        val r = exito(Suavizado.savitzkyGolay(x, y, ventana = 7, grado = 3))
        assertTrue(maxDif(r.suavizado, y) <= 1e-12 * y.maxOf { abs(it) }, "dif ${maxDif(r.suavizado, y)}")
        val der = assertNotNull(r.derivada)
        for (i in x.indices) assertCercano(dp(x[i]), der[i], tolRel = 1e-9, tolAbs = 1e-10)
        // y con un grado mayor que el del polinomio, también
        val r5 = exito(Suavizado.savitzkyGolay(x, y, ventana = 9, grado = 4))
        assertTrue(maxDif(r5.suavizado, y) <= 1e-11 * y.maxOf { abs(it) })
    }

    @Test
    fun `Savitzky-Golay recupera un seno con ruido y su derivada`() {
        val r = exito(Suavizado.savitzkyGolay(xSeno, senoRuidoso, ventana = 15, grado = 3))
        assertTrue(rms(r.suavizado, senoLimpio) < 0.05, "rms ${rms(r.suavizado, senoLimpio)}") // el ruido es 0,1
        assertTrue(rms(r.suavizado, senoLimpio) < 0.6 * rms(senoRuidoso, senoLimpio))
        // la derivada amplifica el ruido: con una ventana más ancha (21 puntos, grado 2) su error es ≈ σ/(h·√770) ≈ 0,06
        val der = assertNotNull(exito(Suavizado.savitzkyGolay(xSeno, senoRuidoso, ventana = 21, grado = 2)).derivada)
        val coseno = DoubleArray(101) { cos(xSeno[it]) }
        val interior = 10..90
        assertTrue(interior.maxOf { abs(der[it] - coseno[it]) } < 0.25, "derivada ${interior.maxOf { abs(der[it] - coseno[it]) }}")
        assertEquals(MetodoId.SUAVIZADO_SAVITZKY_GOLAY, (Suavizado.savitzkyGolay(xSeno, senoRuidoso, 15, 3) as Resultado.Exito).metodo)
    }

    @Test
    fun `la comprobacion de Savitzky-Golay reproduce un polinomio del grado elegido`() {
        val r = Suavizado.savitzkyGolay(xSeno, senoRuidoso, 11, 2) as Resultado.Exito
        val c = assertNotNull(r.comprobacion)
        assertTrue(c.superada, "$c")
        assertTrue(c.discrepancia < 1e-10)
    }

    @Test
    fun `con grado 0 Savitzky-Golay no da derivada`() {
        val r = exito(Suavizado.savitzkyGolay(xSeno, senoRuidoso, 5, 0))
        assertNull(r.derivada)
        assertEquals(4, (r.salidas()[0].valor as Valor.Tabla).columnas.size)
    }

    // ---------- media móvil ----------

    @Test
    fun `la media movil centrada conserva una recta y no desplaza los bordes`() {
        val x = DoubleArray(20) { 0.5 * it }
        val y = DoubleArray(20) { 3 - 2 * x[it] }
        val r = exito(Suavizado.mediaMovil(x, y, ventana = 5))
        assertTrue(maxDif(r.suavizado, y) <= 1e-13 * 20, "dif ${maxDif(r.suavizado, y)}")
        // en los bordes la ventana se acorta de forma simétrica: los extremos quedan igual
        val ruido = DoubleArray(20) { y[it] + if (it % 2 == 0) 0.3 else -0.3 }
        val s = exito(Suavizado.mediaMovil(x, ruido, 5)).suavizado
        assertEquals(ruido[0], s[0])
        assertEquals(ruido[19], s[19])
        assertCercano((ruido[0] + ruido[1] + ruido[2]) / 3, s[1], tolRel = 1e-15)
        assertCercano((ruido[3] + ruido[4] + ruido[5] + ruido[6] + ruido[7]) / 5, s[5], tolRel = 1e-15)
    }

    @Test
    fun `la media movil recupera un seno con ruido`() {
        val r = Suavizado.mediaMovil(xSeno, senoRuidoso, 9) as Resultado.Exito
        assertTrue(rms(r.valor.suavizado, senoLimpio) < 0.06, "rms ${rms(r.valor.suavizado, senoLimpio)}")
        assertNull(r.valor.derivada)
        assertEquals(MetodoId.SUAVIZADO_MEDIA_MOVIL, r.metodo)
        assertTrue(assertNotNull(r.comprobacion).superada)
    }

    @Test
    fun `la media movil avisa si las abscisas no son equiespaciadas`() {
        val x = doubleArrayOf(0.0, 1.0, 3.0, 4.0, 7.0, 8.0)
        val r = Suavizado.mediaMovil(x, doubleArrayOf(1.0, 2.0, 1.0, 2.0, 1.0, 2.0), 3) as Resultado.Exito
        assertTrue(r.avisos.any { "equiespaciad" in it.mensaje }, "${r.avisos}")
        assertNull(r.comprobacion)
    }

    // ---------- spline de suavizado (Reinsch) ----------

    @Test
    fun `con lambda tendiendo a 0 el spline interpola los datos`() {
        val r = exito(Suavizado.splineSuavizado(xSeno, senoRuidoso, lambda = 1e-14))
        assertTrue(maxDif(r.suavizado, senoRuidoso) < 1e-6, "dif ${maxDif(r.suavizado, senoRuidoso)}")
        assertTrue(abs(assertNotNull(r.gradosEfectivos) - 101) < 1e-3)
    }

    @Test
    fun `con lambda tendiendo a infinito el spline tiende a la recta de regresion`() {
        val r = exito(Suavizado.splineSuavizado(xSeno, senoRuidoso, lambda = 1e14))
        val recta = (RegresionPolinomica.ajustar(xSeno, senoRuidoso, 1) as Resultado.Exito).valor
        val enX = DoubleArray(101) { recta.modelo.evaluar(xSeno[it]) }
        assertTrue(maxDif(r.suavizado, enX) < 1e-6, "dif ${maxDif(r.suavizado, enX)}")
        assertTrue(abs(assertNotNull(r.gradosEfectivos) - 2) < 1e-3)
    }

    @Test
    fun `una recta no cambia con ningun lambda`() {
        val x = doubleArrayOf(0.0, 0.3, 1.0, 1.1, 2.5, 4.0, 4.2)
        val y = DoubleArray(x.size) { 1.5 * x[it] - 4 }
        for (l in doubleArrayOf(1e-6, 1.0, 1e6)) {
            val r = exito(Suavizado.splineSuavizado(x, y, l))
            assertTrue(maxDif(r.suavizado, y) < 1e-12 * 10, "λ = $l: ${maxDif(r.suavizado, y)}")
        }
    }

    @Test
    fun `el spline por GCV recupera un seno con ruido y no desplaza los bordes`() {
        val r = Suavizado.splineSuavizado(xSeno, senoRuidoso, lambda = null) as Resultado.Exito
        val v = r.valor
        assertTrue(v.porGcv)
        assertTrue(rms(v.suavizado, senoLimpio) < 0.04, "rms ${rms(v.suavizado, senoLimpio)}")
        // los bordes: sin sesgo hacia dentro (la media móvil o un filtro causal los desplazarían)
        assertTrue(abs(v.suavizado[0] - senoLimpio[0]) < 0.1 && abs(v.suavizado[100] - senoLimpio[100]) < 0.1, "${v.suavizado[0]} ${v.suavizado[100]}")
        val gl = assertNotNull(v.gradosEfectivos)
        assertTrue(gl > 3 && gl < 20, "grados de libertad efectivos $gl")
        assertTrue(assertNotNull(r.comprobacion).superada, "${r.comprobacion}")
        assertEquals(MetodoId.SUAVIZADO_SPLINE, r.metodo)
        // la derivada del spline se parece al coseno
        val der = assertNotNull(v.derivada)
        assertTrue((5..95).maxOf { abs(der[it] - cos(xSeno[it])) } < 0.2)
    }

    @Test
    fun `el spline elegido por GCV minimiza GCV calculada con la matriz sombrero completa`() {
        val rnd = Random(7)
        val x = DoubleArray(18) { it + 0.3 * rnd.nextDouble() }
        val y = DoubleArray(18) { sin(0.5 * x[it]) + 0.2 * rnd.nextGaussian() }
        val n = x.size
        // la matriz sombrero A(λ) por columnas: suavizar cada eⱼ (el suavizador es lineal en y)
        fun gcvDensa(l: Double): Pair<Double, Double> {
            var traza = 0.0
            for (j in 0 until n) {
                val e = DoubleArray(n).also { it[j] = 1.0 }
                traza += exito(Suavizado.splineSuavizado(x, e, l)).suavizado[j]
            }
            val g = exito(Suavizado.splineSuavizado(x, y, l)).suavizado
            val rss = (0 until n).sumOf { (y[it] - g[it]) * (y[it] - g[it]) }
            return n * rss / ((n - traza) * (n - traza)) to traza
        }
        val r = exito(Suavizado.splineSuavizado(x, y, null))
        val l = assertNotNull(r.lambda)
        val (v, traza) = gcvDensa(l)
        assertCercano(traza, assertNotNull(r.gradosEfectivos), tolRel = 1e-9)
        assertCercano(v, assertNotNull(r.gcv), tolRel = 1e-8)
        for (f in doubleArrayOf(0.5, 0.8, 1.25, 2.0)) assertTrue(gcvDensa(l * f).first >= v * (1 - 1e-9), "λ·$f da menos GCV")
    }

    @Test
    fun `la funcion del spline de suavizado es un spline natural que pasa por lo suavizado`() {
        val r = exito(Suavizado.splineSuavizado(xSeno, senoRuidoso, 0.05))
        val f = r.funcion
        assertTrue(f.esSpline)
        for (i in xSeno.indices) assertEquals(r.suavizado[i], f.evaluar(xSeno[i]))
        val m = assertNotNull(f.segundas())
        assertEquals(0.0, m.first())
        assertEquals(0.0, m.last())
        // la derivada de la tabla es la de la función
        val der = assertNotNull(r.derivada)
        val h = 1e-6
        for (i in listOf(3, 50, 97)) assertCercano((f.evaluar(xSeno[i] + h)!! - f.evaluar(xSeno[i] - h)!!) / (2 * h), der[i], tolRel = 1e-6, tolAbs = 1e-6)
        assertCercano((f.evaluar(xSeno[100])!! - f.evaluar(xSeno[100] - h)!!) / h, der[100], tolRel = 1e-4, tolAbs = 1e-5)
    }

    @Test
    fun `media movil y Savitzky-Golay se guardan como funcion tabulada lineal`() {
        val r = exito(Suavizado.savitzkyGolay(xSeno, senoRuidoso, 9, 2))
        assertTrue(!r.funcion.esSpline)
        assertEquals(r.suavizado[10], r.funcion.evaluar(xSeno[10]))
    }

    // ---------- escala ----------

    @Test
    fun `los tres suavizados escalan con x e y de 1e-8 a 1e8`() {
        val base = listOf(
            exito(Suavizado.mediaMovil(xSeno, senoRuidoso, 7)),
            exito(Suavizado.savitzkyGolay(xSeno, senoRuidoso, 11, 3)),
            exito(Suavizado.splineSuavizado(xSeno, senoRuidoso, 0.02)),
        )
        val gcv = exito(Suavizado.splineSuavizado(xSeno, senoRuidoso, null))
        CasosDeEscala.paraCadaEscala { sx ->
            for (sy in CasosDeEscala.ESCALAS) {
                val x = DoubleArray(101) { xSeno[it] * sx }
                val y = DoubleArray(101) { senoRuidoso[it] * sy }
                val rs = listOf(
                    exito(Suavizado.mediaMovil(x, y, 7)),
                    exito(Suavizado.savitzkyGolay(x, y, 11, 3)),
                    exito(Suavizado.splineSuavizado(x, y, 0.02 * sx * sx * sx)), // λ tiene unidades de x³
                )
                for (k in rs.indices) {
                    for (i in 0 until 101) assertCercano(base[k].suavizado[i] * sy, rs[k].suavizado[i], tolRel = 1e-9, tolAbs = 1e-9 * sy, mensaje = "método $k, sy = $sy, i = $i")
                    base[k].derivada?.let { d -> for (i in 0 until 101) assertCercano(d[i] * sy / sx, rs[k].derivada!![i], tolRel = 1e-7, tolAbs = 1e-7 * sy / sx) }
                }
                assertCercano(base[2].gradosEfectivos!!, rs[2].gradosEfectivos!!, tolRel = 1e-9)
                // por GCV el óptimo se fija con la tolerancia de la búsqueda (1e-6 en log λ): se compara con esa precisión
                val g = exito(Suavizado.splineSuavizado(x, y, null))
                assertCercano(gcv.lambda!! * sx * sx * sx, g.lambda!!, tolRel = 1e-4)
                assertCercano(gcv.gradosEfectivos!!, g.gradosEfectivos!!, tolRel = 1e-5)
                for (i in 0 until 101) assertCercano(gcv.suavizado[i] * sy, g.suavizado[i], tolRel = 1e-6, tolAbs = 1e-6 * sy)
            }
        }
    }

    // ---------- salidas y errores ----------

    @Test
    fun `las salidas son la tabla y la funcion tabulada`() {
        val r = exito(Suavizado.savitzkyGolay(xSeno, senoRuidoso, 7, 2))
        val s = r.salidas()
        assertEquals(listOf("suavizado", "funcion"), s.map { it.nombre })
        val t = assertIs<Valor.Tabla>(s[0].valor)
        assertEquals(listOf("x", "y", "suavizado", "residuo", "derivada"), t.columnas)
        assertEquals(101, t.numFilas)
        assertEquals(senoRuidoso[3] - r.suavizado[3], t[3, 3])
        assertIs<Valor.FuncionTabulada>(s[1].valor)
        val m = exito(Suavizado.mediaMovil(xSeno, senoRuidoso, 3))
        assertEquals(listOf("x", "y", "suavizado", "residuo"), (m.salidas()[0].valor as Valor.Tabla).columnas)
    }

    @Test
    fun `los datos y parametros invalidos dan error tipado`() {
        val x = doubleArrayOf(0.0, 1.0, 2.0, 3.0, 4.0)
        val y = doubleArrayOf(1.0, 2.0, 1.0, 3.0, 2.0)
        fun invalido(r: Resultado<ResultadoSuavizado>, texto: String) {
            assertTrue(r is Resultado.Fallo, "se esperaba fallo: $r")
            val e = assertIs<ErrorNumerico.ParametroInvalido>(r.error)
            assertTrue(texto in e.mensaje, "«$texto» no está en «${e.mensaje}»")
        }
        invalido(Suavizado.mediaMovil(x, y, 4), "impar")
        invalido(Suavizado.mediaMovil(x, y, 7), "mayor que el número de datos")
        invalido(Suavizado.mediaMovil(x, y, 1), "al menos 3")
        invalido(Suavizado.savitzkyGolay(x, y, 5, 5), "menor que la ventana")
        invalido(Suavizado.savitzkyGolay(x, y, 5, -1), "grado")
        invalido(Suavizado.splineSuavizado(x, y, -1.0), "λ")
        invalido(Suavizado.splineSuavizado(x, y, Double.NaN), "λ")
        invalido(Suavizado.splineSuavizado(doubleArrayOf(0.0, 1.0), doubleArrayOf(1.0, 2.0), null), "al menos 3")
        invalido(Suavizado.splineSuavizado(doubleArrayOf(0.0, 2.0, 1.0), doubleArrayOf(1.0, 2.0, 3.0), null), "crecientes")
        invalido(Suavizado.mediaMovil(x, doubleArrayOf(1.0, Double.NaN, 1.0, 1.0, 1.0), 3), "finito")
        invalido(Suavizado.savitzkyGolay(x, doubleArrayOf(1.0, 2.0), 3, 1), "ordenadas")
    }

    @Test
    fun `el calculo se puede cancelar`() {
        val n = 20_000
        val x = DoubleArray(n) { it.toDouble() }
        val y = DoubleArray(n) { sin(0.01 * it) }
        for (f in listOf<(ContextoLimitado) -> Resultado<ResultadoSuavizado>>(
            { Suavizado.mediaMovil(x, y, 101, it) },
            { Suavizado.savitzkyGolay(x, y, 51, 3, it) },
            { Suavizado.splineSuavizado(x, y, null, it) },
        )) {
            val r = f(ContextoLimitado(Limites.Predeterminados, cancelado = { true }))
            assertTrue(r is Resultado.Fallo && r.error is ErrorNumerico.Cancelado, "$r")
        }
    }

    @Test
    fun `el aviso del spline dice el lambda y los grados de libertad efectivos`() {
        val r = Suavizado.splineSuavizado(xSeno, senoRuidoso, null) as Resultado.Exito
        assertTrue(r.avisos.any { "GCV" in it.mensaje && "grados de libertad" in it.mensaje }, "${r.avisos}")
        val m = Suavizado.splineSuavizado(xSeno, senoRuidoso, 0.1) as Resultado.Exito
        assertTrue(!m.valor.porGcv)
        assertTrue(m.avisos.none { "GCV" in it.mensaje && "elegido" in it.mensaje })
    }

    @Test
    fun `la grafica tiene los datos y la curva suavizada`() {
        val sp = exito(Suavizado.splineSuavizado(xSeno, senoRuidoso, null))
        val e = assertNotNull(es.rafael.calcnumerica.core.plot.GraficosInterp.suavizado(sp))
        val linea = e.primitivas.filterIsInstance<es.rafael.calcnumerica.core.plot.Polilinea>().single()
        assertTrue(linea.xs.size > 101) // el spline se muestrea entre los nodos
        val puntos = e.primitivas.filterIsInstance<es.rafael.calcnumerica.core.plot.Puntos>().single()
        assertEquals(101, puntos.xs.size)
        val mm = exito(Suavizado.mediaMovil(xSeno, senoRuidoso, 5))
        val l2 = es.rafael.calcnumerica.core.plot.GraficosInterp.suavizado(mm)!!.primitivas.filterIsInstance<es.rafael.calcnumerica.core.plot.Polilinea>().single()
        assertEquals(101, l2.xs.size)
        assertEquals(mm.suavizado[7], l2.ys[7])
    }
}
