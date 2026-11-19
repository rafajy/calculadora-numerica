package es.rafael.calcnumerica.core.stats

import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.testutil.ReferenciasEstadistica as R
import kotlin.math.abs
import kotlin.math.max
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** Estadística y probabilidad (fase 17C) contra referencias de mpmath a 50 dígitos (`tools/referencia/estadistica.py`). */
class EstadisticaTest {
    private fun cerca(esperado: Double, real: Double, rel: Double, que: String) {
        val err = abs(real - esperado) / max(abs(esperado), Double.MIN_VALUE)
        assertTrue(err <= rel || abs(real - esperado) <= 1e-300, "$que: $real frente a $esperado (error relativo $err)")
    }

    @Test
    fun `gamma incompleta regularizada`() {
        for ((a, x, p) in R.GAMMA_P) {
            cerca(p, FuncionesGamma.p(a, x), 1e-13, "P($a, $x)")
            cerca(1 - p, FuncionesGamma.q(a, x), 1e-12, "Q($a, $x)")
        }
    }

    @Test
    fun `normal distribucion y cuantiles hasta las colas`() {
        for ((x, f) in R.NORMAL_CDF) cerca(f, Normal.cdf(x), 1e-13, "Φ($x)")
        for ((p, x) in R.NORMAL_CUANTIL) {
            if (abs(x) < 1e-20) assertEquals(0.0, Normal.cuantil(p), 1e-15) else cerca(x, Normal.cuantil(p), 2e-14, "Φ⁻¹($p)")
        }
        // con media y desviación, y la densidad
        assertEquals(0.5, Normal.cdf(10.0, 10.0, 3.0), 1e-16)
        cerca(10.0 + 3 * 1.959963984540054, Normal.cuantil(0.975, 10.0, 3.0), 1e-14, "cuantil con μ y σ")
        cerca(0.3989422804014327, Normal.densidad(0.0), 1e-15, "φ(0)")
    }

    @Test
    fun `chi cuadrado distribucion y cuantiles`() {
        for ((x, k, f) in R.CHI2_CDF) cerca(f, ChiCuadrado.cdf(x, k), 1e-12, "F($x; $k)")
        for ((p, k, x) in R.CHI2_CUANTIL) cerca(x, ChiCuadrado.cuantil(p, k), 1e-11, "x_$p($k)")
    }

    @Test
    fun `binomial y poisson`() {
        for (c in R.BINOMIAL) {
            val (k, n, p) = Triple(c[0].toInt(), c[1].toInt(), c[2])
            cerca(c[3], Binomial.probabilidad(k, n, p), 1e-12, "P(X = $k), B($n, $p)")
            cerca(c[4], Binomial.cdf(k, n, p), 1e-12, "P(X ≤ $k), B($n, $p)")
        }
        for (c in R.POISSON) {
            val (k, l) = c[0].toInt() to c[1]
            cerca(c[2], Poisson.probabilidad(k, l), 1e-12, "P(X = $k), Po($l)")
            cerca(c[3], Poisson.cdf(k, l), 1e-12, "P(X ≤ $k), Po($l)")
        }
        // cuantiles discretos: el menor k con F(k) ≥ q
        assertEquals(3, Binomial.cuantil(0.5, 10, 0.3))
        assertEquals(0, Binomial.cuantil(0.0, 10, 0.3))
        assertEquals(10, Binomial.cuantil(1.0, 10, 0.3))
        assertEquals(100, Poisson.cuantil(Poisson.cdf(100, 100.0), 100.0))
    }

    @Test
    fun `descriptiva de un conjunto de datos`() {
        val r = assertIs<Resultado.Exito<Descripcion>>(Descriptiva.de(R.DATOS)).valor
        assertEquals(12, r.n)
        cerca(R.DATOS_MEDIA, r.media, 1e-15, "media")
        cerca(R.DATOS_VARIANZA, r.varianza, 1e-14, "varianza")
        cerca(R.DATOS_MEDIANA, r.mediana, 1e-15, "mediana")
        cerca(R.DATOS_Q1, r.q1, 1e-15, "Q1")
        cerca(R.DATOS_Q3, r.q3, 1e-15, "Q3")
        assertEquals(1.8, r.minimo, 0.0)
        assertEquals(6.0, r.maximo, 0.0)
        // el histograma reparte todos los datos
        assertEquals(12, r.histograma.cuentas.sum())
        // un solo dato: sin varianza (n − 1 = 0), con aviso
        val uno = assertIs<Resultado.Exito<Descripcion>>(Descriptiva.de(doubleArrayOf(3.0))).valor
        assertEquals(null, uno.varianzaOpcional)
        assertIs<ErrorNumerico.ParametroInvalido>((Descriptiva.de(DoubleArray(0)) as Resultado.Fallo).error)
    }

    @Test
    fun `la media y la varianza no pierden cifras con un desplazamiento grande`() {
        // 1e9 + {4, 7, 13, 16}: la fórmula ingenua Σx²/n − x̄² pierde todo; Welford no
        val d = doubleArrayOf(1e9 + 4, 1e9 + 7, 1e9 + 13, 1e9 + 16)
        val r = (Descriptiva.de(d) as Resultado.Exito).valor
        assertEquals(30.0, r.varianza, 1e-6)
        // escala 1e-8 y 1e8: la varianza escala con el cuadrado
        for (s in listOf(1e-8, 1e8)) {
            val e = (Descriptiva.de(R.DATOS.map { it * s }.toDoubleArray()) as Resultado.Exito).valor
            cerca(R.DATOS_VARIANZA * s * s, e.varianza, 1e-13, "varianza ×$s")
        }
    }

    @Test
    fun `intervalos de confianza y contrastes`() {
        val ic = (Inferencia.intervaloMedia(R.DATOS, 0.95) as Resultado.Exito).valor
        cerca(R.IC_MEDIA_INF, ic.inferior, 1e-13, "IC inf")
        cerca(R.IC_MEDIA_SUP, ic.superior, 1e-13, "IC sup")
        val w = (Inferencia.intervaloProporcion(37, 50, 0.95) as Resultado.Exito).valor
        cerca(R.WILSON_INF, w.inferior, 1e-13, "Wilson inf")
        cerca(R.WILSON_SUP, w.superior, 1e-13, "Wilson sup")
        val t1 = (Inferencia.tUnaMuestra(R.DATOS, 3.0) as Resultado.Exito).valor
        cerca(R.T1_ESTADISTICO, t1.estadistico, 1e-13, "t")
        cerca(R.T1_P, t1.p, 1e-11, "p de una muestra")
        val tw = (Inferencia.tWelch(R.DATOS, R.OTROS) as Resultado.Exito).valor
        cerca(R.WELCH_T, tw.estadistico, 1e-13, "t de Welch")
        cerca(R.WELCH_GL, tw.gradosLibertad, 1e-13, "gl de Welch")
        cerca(R.WELCH_P, tw.p, 1e-11, "p de Welch")
        val chi = (Inferencia.chiBondad(R.DADO, null) as Resultado.Exito).valor
        cerca(R.DADO_CHI2, chi.estadistico, 1e-15, "χ² del dado")
        cerca(R.DADO_P, chi.p, 1e-12, "p del dado")
        assertEquals(5.0, chi.gradosLibertad, 0.0)
    }

    @Test
    fun `los parametros imposibles son errores tipados`() {
        assertIs<Resultado.Fallo>(Inferencia.intervaloMedia(doubleArrayOf(1.0), 0.95))
        assertIs<Resultado.Fallo>(Inferencia.intervaloMedia(R.DATOS, 1.5))
        assertIs<Resultado.Fallo>(Inferencia.intervaloProporcion(60, 50, 0.95))
        assertIs<Resultado.Fallo>(Inferencia.chiBondad(doubleArrayOf(10.0, 20.0), doubleArrayOf(15.0, 0.0)))
        assertIs<Resultado.Fallo>(Inferencia.tWelch(doubleArrayOf(1.0), R.OTROS))
        // valores fuera de dominio de las distribuciones: NaN que el lenguaje convierte en error
        assertTrue(Normal.cuantil(1.5).isNaN())
        assertTrue(ChiCuadrado.cdf(1.0, -2.0).isNaN())
    }
}

/** La evaluación de una distribución del módulo (fase 17C). */
class CalculoDistribucionTest {
    private fun ok(r: Resultado<EvaluacionDistribucion>) = assertIs<Resultado.Exito<EvaluacionDistribucion>>(r)

    @Test
    fun `cada distribucion da sus probabilidades y su cuantil comprobado`() {
        val n = ok(CalculoDistribucion.evaluar(TipoDistribucion.NORMAL, 0.0, 1.0, 1.96, 0.975))
        assertEquals(0.9750021048517795, n.valor.acumulada!!, 1e-15)
        assertEquals(1.959963984540054, n.valor.cuantil!!, 1e-14)
        assertTrue(n.comprobacion!!.superada)
        for (tipo in TipoDistribucion.entries) {
            val (a, b, x) = when (tipo) {
                TipoDistribucion.NORMAL -> Triple(2.0, 3.0, 1.0)
                TipoDistribucion.T -> Triple(5.0, 0.0, 1.5)
                TipoDistribucion.CHI2 -> Triple(4.0, 0.0, 3.0)
                TipoDistribucion.BINOMIAL -> Triple(10.0, 0.3, 3.0)
                TipoDistribucion.POISSON -> Triple(4.0, 0.0, 2.0)
                // fase 21K
                TipoDistribucion.UNIFORME -> Triple(-1.0, 2.0, 0.5)
                TipoDistribucion.EXPONENCIAL -> Triple(2.0, 0.0, 0.4)
                TipoDistribucion.GAMMA -> Triple(2.5, 1.5, 3.0)
                TipoDistribucion.BETA -> Triple(2.0, 3.0, 0.4)
                TipoDistribucion.F -> Triple(4.0, 9.0, 1.2)
                TipoDistribucion.LOGNORMAL -> Triple(0.5, 0.8, 2.0)
                TipoDistribucion.WEIBULL -> Triple(1.5, 2.0, 1.0)
                TipoDistribucion.GEOMETRICA -> Triple(0.2, 0.0, 3.0)
                TipoDistribucion.HIPERGEOMETRICA -> Triple(40.0, 15.0, 4.0)
                TipoDistribucion.BINOMIAL_NEGATIVA -> Triple(3.0, 0.4, 5.0)
            }
            val c = if (tipo == TipoDistribucion.HIPERGEOMETRICA) 10.0 else 0.0
            val r = ok(CalculoDistribucion.evaluar(tipo, a, b, x, 0.3, c))
            assertEquals(1.0, r.valor.acumulada!! + r.valor.supervivencia!!, 1e-14, "$tipo")
            assertTrue(r.comprobacion!!.superada, "$tipo")
        }
        // binomial discreta: x no entero es un error; parámetros imposibles también
        assertIs<Resultado.Fallo>(CalculoDistribucion.evaluar(TipoDistribucion.BINOMIAL, 10.0, 0.3, 2.5, null))
        assertIs<Resultado.Fallo>(CalculoDistribucion.evaluar(TipoDistribucion.NORMAL, 0.0, -1.0, 1.0, null))
        assertIs<Resultado.Fallo>(CalculoDistribucion.evaluar(TipoDistribucion.T, 3.0, 0.0, null, 1.0))
        assertIs<Resultado.Fallo>(CalculoDistribucion.evaluar(TipoDistribucion.POISSON, 3.0, 0.0, null, null))
    }
}

/** Gráficas del módulo Estadística (fase 17C). */
class GraficosEstadTest {
    @Test
    fun `histograma y distribuciones se dibujan`() {
        val d = (Descriptiva.de(R.DATOS) as Resultado.Exito).valor
        val h = es.rafael.calcnumerica.core.plot.GraficosEstad.histograma(d.histograma)!!
        assertEquals(d.histograma.cuentas.size, h.primitivas.size)
        for (t in TipoDistribucion.entries) {
            val (a, b) = when (t) {
                TipoDistribucion.NORMAL -> 0.0 to 1.0; TipoDistribucion.BINOMIAL -> 20.0 to 0.4
                TipoDistribucion.UNIFORME -> 0.0 to 4.0; TipoDistribucion.GAMMA, TipoDistribucion.WEIBULL, TipoDistribucion.LOGNORMAL -> 1.5 to 2.0
                TipoDistribucion.BETA -> 0.5 to 0.5; TipoDistribucion.F -> 3.0 to 10.0; TipoDistribucion.GEOMETRICA -> 0.3 to 0.0
                TipoDistribucion.HIPERGEOMETRICA -> 50.0 to 12.0; TipoDistribucion.BINOMIAL_NEGATIVA -> 3.0 to 0.4
                else -> 3.0 to 0.0
            }
            val e = es.rafael.calcnumerica.core.plot.GraficosEstad.distribucion(t, a, b, 1.0, 2.0, if (t == TipoDistribucion.HIPERGEOMETRICA) 10.0 else 0.0)
            assertTrue(e != null && e.primitivas.size >= 3, "$t")
        }
    }
}
