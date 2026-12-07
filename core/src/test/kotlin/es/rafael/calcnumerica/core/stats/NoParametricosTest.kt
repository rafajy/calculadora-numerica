package es.rafael.calcnumerica.core.stats

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.recursoDePrueba
import java.lang.Math
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Rng
import es.rafael.calcnumerica.core.expr.Interprete
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Fase 21K: distribuciones nuevas, contrastes de rangos, bootstrap y Q–Q. Referencias: `src/test/resources/referencias/distribuciones.csv`
 * (`tools/referencia/distribuciones.py`, mpmath a 50 dígitos) y las p exactas por enumeración de `tools/referencia/no_parametricos.py`.
 */
class NoParametricosTest {
    private val ctx get() = ContextoLimitado(Limites.Predeterminados)

    private fun tipo(nombre: String) = when (nombre) {
        "unif" -> TipoDistribucion.UNIFORME; "exp" -> TipoDistribucion.EXPONENCIAL; "gamma" -> TipoDistribucion.GAMMA; "beta" -> TipoDistribucion.BETA
        "f" -> TipoDistribucion.F; "logn" -> TipoDistribucion.LOGNORMAL; "weibull" -> TipoDistribucion.WEIBULL; "geo" -> TipoDistribucion.GEOMETRICA
        "hyge" -> TipoDistribucion.HIPERGEOMETRICA; "nbin" -> TipoDistribucion.BINOMIAL_NEGATIVA; else -> error(nombre)
    }

    private fun relativo(esperado: Double, obtenido: Double): Double = if (esperado == 0.0) abs(obtenido) else abs(obtenido - esperado) / abs(esperado)

    @Test
    fun `las diez distribuciones nuevas frente a mpmath - densidad, F, cola y cuantiles a 1e-11`() {
        val lineas = checkNotNull(recursoDePrueba("/referencias/distribuciones.csv")).lines().filter { !it.startsWith("#") && it.isNotBlank() }
        assertTrue(lineas.size > 130)
        val errores = ArrayList<String>()
        for (l in lineas) {
            val c = l.split(';')
            val par = c[2].split(',').map { it.toDouble() }
            val t = tipo(c[1])
            assertEquals(null, CalculoDistribucion.motivoParametros(t, par[0], par.getOrElse(1) { 0.0 }, par.getOrElse(2) { 0.0 }), l)
            val d = t.crear(par[0], par.getOrElse(1) { 0.0 }, par.getOrElse(2) { 0.0 })
            val x = c[3].toDouble()
            if (c[0] == "P") {
                for ((que, obtenido, esperado) in listOf(Triple("densidad", d.densidad(x), c[4].toDouble()), Triple("F", d.cdf(x), c[5].toDouble()), Triple("S", d.supervivencia(x), c[6].toDouble()))) {
                    if (relativo(esperado, obtenido) > 1e-11) errores.add("$l: $que = $obtenido (error ${relativo(esperado, obtenido)})")
                }
            } else {
                val q = d.cuantil(x)
                val esperado = c[4].toDouble()
                if (relativo(esperado, q) > 1e-11) errores.add("$l: cuantil = $q (error ${relativo(esperado, q)})")
            }
        }
        assertTrue(errores.isEmpty(), "fuera de 1e-11 (${errores.size}):\n" + errores.joinToString("\n"))
    }

    @Test
    fun `inversa de F es la identidad, y los parametros extremos`() {
        val rng = Rng(21)
        val continuas = listOf(
            TipoDistribucion.UNIFORME to doubleArrayOf(-3.0, 7.0), TipoDistribucion.EXPONENCIAL to doubleArrayOf(1e-8, 0.0), TipoDistribucion.EXPONENCIAL to doubleArrayOf(1e8, 0.0),
            TipoDistribucion.GAMMA to doubleArrayOf(0.05, 1e8), TipoDistribucion.GAMMA to doubleArrayOf(400.0, 1e-8), TipoDistribucion.BETA to doubleArrayOf(0.1, 0.1),
            TipoDistribucion.BETA to doubleArrayOf(200.0, 3.0), TipoDistribucion.F to doubleArrayOf(0.5, 300.0), TipoDistribucion.F to doubleArrayOf(1000.0, 1000.0),
            TipoDistribucion.LOGNORMAL to doubleArrayOf(-20.0, 3.0), TipoDistribucion.WEIBULL to doubleArrayOf(0.2, 1e-8), TipoDistribucion.WEIBULL to doubleArrayOf(20.0, 1e8),
        )
        for ((t, par) in continuas) {
            val d = t.crear(par[0], par[1])
            repeat(25) {
                val p = rng.siguienteDouble(0.001, 0.999)
                val q = d.cuantil(p)
                assertTrue(q.isFinite(), "$t ${par.toList()} p = $p")
                // el cuantil es el mejor double: p queda entre F en el anterior y F en el siguiente (con la cola de arriba si p > ½); así no
                // se le exige al cuantil más de lo que permite su representación (en Beta(0,1; 0,1) está a 1e-13 de 1)
                val (antes, despues) = if (p > 0.5) (1 - p) to (1 - p) else p to p
                if (p > 0.5) {
                    assertTrue(d.supervivencia(Math.nextDown(q)) >= despues * (1 - 1e-11) && d.supervivencia(Math.nextUp(q)) <= antes * (1 + 1e-11), "$t ${par.toList()}: S alrededor de F⁻¹($p) = $q")
                } else {
                    assertTrue(d.cdf(Math.nextDown(q)) <= antes * (1 + 1e-11) && d.cdf(Math.nextUp(q)) >= despues * (1 - 1e-11), "$t ${par.toList()}: F alrededor de F⁻¹($p) = $q")
                }
            }
            // la cola de arriba no se pierde: S en el cuantil 1 − 1e-12
            val pa = 1 - 1e-12
            val q = d.cuantil(pa)
            // 1 − pa es exacto (Sterbenz); en la uniforme el cuantil está a 1e-11 de b = 7 y su propio redondeo (ε·7) ya es un 1e-4 relativo de b − q
            val tol = if (t == TipoDistribucion.UNIFORME) 1e-3 else 1e-9
            // (en Beta(0,1; 0,1) ese cuantil está a 1e-120 de 1: el double es 1 y no hay cola que comprobar)
            if (q < 1.0 || t != TipoDistribucion.BETA) assertEquals(1 - pa, d.supervivencia(q), tol * (1 - pa), "$t ${par.toList()}")
        }
        // discretas: el menor k con F(k) ≥ p
        val discretas = listOf(
            TipoDistribucion.GEOMETRICA to doubleArrayOf(1e-6, 0.0, 0.0), TipoDistribucion.GEOMETRICA to doubleArrayOf(1.0, 0.0, 0.0),
            TipoDistribucion.HIPERGEOMETRICA to doubleArrayOf(1e9, 3e8, 1000.0), TipoDistribucion.HIPERGEOMETRICA to doubleArrayOf(20.0, 20.0, 5.0),
            TipoDistribucion.BINOMIAL_NEGATIVA to doubleArrayOf(0.01, 0.5, 0.0), TipoDistribucion.BINOMIAL_NEGATIVA to doubleArrayOf(500.0, 0.99, 0.0),
        )
        for ((t, par) in discretas) {
            val d = t.crear(par[0], par[1], par[2])
            repeat(15) {
                val p = rng.siguienteDouble(0.01, 0.99)
                val k = d.cuantil(p)
                assertTrue(d.cdf(k) >= p * (1 - 1e-14) && d.cdf(k - 1) < p, "$t ${par.toList()}: k = $k, p = $p")
            }
            // las probabilidades suman 1
            val k0 = d.cuantil(1e-6)
            val k1 = d.cuantil(1 - 1e-12)
            var s = 0.0
            var k = k0
            while (k <= k1) { s += d.densidad(k); k += 1.0 }
            assertEquals(1.0, s + d.cdf(k0 - 1) + d.supervivencia(k1), 1e-9, "$t ${par.toList()}")
        }
        // hipergeométrica sin variedad: K = N → siempre n éxitos
        assertEquals(1.0, TipoDistribucion.HIPERGEOMETRICA.crear(20.0, 20.0, 5.0).densidad(5.0))
        // parámetros fuera de dominio: un motivo, nunca un NaN
        for ((t, par) in listOf(TipoDistribucion.UNIFORME to doubleArrayOf(2.0, 1.0, 0.0), TipoDistribucion.GAMMA to doubleArrayOf(0.0, 1.0, 0.0), TipoDistribucion.HIPERGEOMETRICA to doubleArrayOf(10.0, 11.0, 2.0),
            TipoDistribucion.HIPERGEOMETRICA to doubleArrayOf(10.0, 3.0, 2.5), TipoDistribucion.GEOMETRICA to doubleArrayOf(0.0, 0.0, 0.0), TipoDistribucion.BINOMIAL_NEGATIVA to doubleArrayOf(2.0, 1.5, 0.0))) {
            assertNotNull(CalculoDistribucion.motivoParametros(t, par[0], par[1], par[2]), "$t ${par.toList()}")
            assertIs<Resultado.Fallo>(CalculoDistribucion.evaluar(t, par[0], par[1], 1.0, null, par[2]))
        }
        // en el módulo: F y el cuantil con su comprobación
        val r = assertIs<Resultado.Exito<EvaluacionDistribucion>>(CalculoDistribucion.evaluar(TipoDistribucion.F, 3.0, 10.0, 6.55, 0.95))
        assertEquals(3.708264819046844, r.valor.cuantil!!, 1e-12)
        assertTrue(r.comprobacion!!.superada)
        val h = assertIs<Resultado.Exito<EvaluacionDistribucion>>(CalculoDistribucion.evaluar(TipoDistribucion.HIPERGEOMETRICA, 50.0, 12.0, 2.0, 0.5, 10.0))
        assertEquals(2.0, h.valor.cuantil)
        assertEquals(10 * 12 / 50.0, h.valor.media!!, 1e-15)
        // densidad infinita en el borde: no se muestra (ni es un fallo)
        assertEquals(null, assertIs<Resultado.Exito<EvaluacionDistribucion>>(CalculoDistribucion.evaluar(TipoDistribucion.BETA, 0.5, 0.5, 0.0, null)).valor.puntual)
    }

    @Test
    fun `las funciones del lenguaje - pdf, cdf e inv de cada distribucion, tambien sobre un vector`() {
        val i = Interprete()
        fun v(t: String): Double = ((i.ejecutar(t) as Resultado.Exito).valor as es.rafael.calcnumerica.core.common.Valor.Escalar).valor
        assertEquals(0.25, v("unifcdf(1, 0, 4)"), 0.0)
        assertEquals(-ln(0.5) / 2, v("expinv(0.5, 2)"), 1e-16)
        assertEquals(3.708264819046844, v("finv(0.95, 3, 10)"), 1e-12)
        assertEquals(0.95, v("fcdf(finv(0.95, 3, 10), 3, 10)"), 1e-14)
        assertEquals(1 - exp(-1.0), v("weibullcdf(2, 1, 2)"), 1e-16)
        assertEquals(0.3 * 0.7 * 0.7, v("geopdf(2, 0.3)"), 1e-16)
        assertEquals(0.5, v("betacdf(0.5, 2, 2)"), 1e-15)
        assertEquals(1.0, v("logninv(0.5, 0, 1)"), 1e-15)
        assertEquals(4.011090470585340, v("gammainv(0.5, 3, 1.5)"), 1e-13)
        assertEquals(0.0, v("hygecdf(-1, 50, 12, 10)"), 0.0)
        assertEquals(0.4 * 0.4 * 0.4, v("nbinpdf(0, 3, 0.4)"), 1e-16)
        // las completadas de la 17C
        assertEquals(0.5, v("binompdf(1, 2, 0.5)"), 0.0)
        assertEquals(exp(-1.0), v("poisspdf(0, 1)"), 1e-16)
        assertEquals(1 / Math.PI, v("tpdf(0, 1)"), 1e-15)
        assertEquals(0.5, v("chi2pdf(0, 2)"), 0.0)
        assertEquals(7.814727903251178, v("chi2inv(0.95, 3)"), 1e-12)
        assertEquals(3.0, v("poissinv(0.5, 3.4)"), 0.0)
        // sobre un vector de puntos
        val vec = (i.ejecutar("expcdf([0, 1, 2], 1)") as Resultado.Exito).valor as es.rafael.calcnumerica.core.common.Valor.Vector
        assertEquals(1 - exp(-2.0), vec[2], 1e-16)
        // errores con mensaje
        assertIs<Resultado.Fallo>(i.ejecutar("gammacdf(1, -1, 2)"))
        assertIs<Resultado.Fallo>(i.ejecutar("finv(1.5, 3, 10)"))
        assertIs<Resultado.Fallo>(i.ejecutar("hygepdf(1, 10, 20, 2)"))
    }

    private fun exito(r: Resultado<ContrasteRangos>) = assertIs<Resultado.Exito<ContrasteRangos>>(r, (r as? Resultado.Fallo)?.error?.mensaje).valor

    @Test
    fun `Mann-Whitney y Wilcoxon - p exactas sin empates y aproximadas con empates, frente a la enumeracion`() {
        val x = doubleArrayOf(8.50, 9.48, 8.65, 8.16, 8.83, 7.76, 8.63)
        val y = doubleArrayOf(8.27, 8.20, 8.25, 8.14, 9.00, 8.10, 7.20, 8.32, 7.70)
        val mw = exito(NoParametricos.mannWhitney(x, y, ctx))
        assertEquals(47.0, mw.estadistico)
        assertTrue(mw.exacta)
        assertEquals(653.0 / 5720, mw.p, 1e-15)
        val e = exito(NoParametricos.mannWhitney(doubleArrayOf(3.0, 4.0, 2.0, 6.0, 2.0, 5.0), doubleArrayOf(9.0, 7.0, 5.0, 10.0, 6.0, 8.0), ctx))
        assertEquals(2.0, e.estadistico)
        assertTrue(!e.exacta)
        assertEquals(0.012591911490379704022, e.p, 1e-13)
        // la distribución de U suma C(m + n, m) y es simétrica
        val u = NoParametricos.distribucionU(20, 20)
        assertEquals(137846528820L, u.sum())
        for (k in u.indices) assertEquals(u[k], u[u.size - 1 - k])
        // Wilcoxon pareado (Hollander y Wolfe): W⁺ = 40, p = 5/128
        val hx = doubleArrayOf(1.83, 0.50, 1.62, 2.48, 1.68, 1.88, 1.55, 3.06, 1.30)
        val hy = doubleArrayOf(0.878, 0.647, 0.598, 2.05, 1.06, 1.29, 1.06, 3.14, 1.29)
        val w = exito(NoParametricos.wilcoxon(hx, hy, 0.0, ctx))
        assertEquals(40.0, w.estadistico)
        assertTrue(w.exacta)
        assertEquals(5.0 / 128, w.p, 1e-16)
        // una muestra frente a μ₀ con ceros y empates
        val w1 = NoParametricos.wilcoxon(doubleArrayOf(5.0, 7.0, 7.0, 3.0, 9.0, 6.0, 6.0, 8.0, 10.0, 4.0, 7.0, 6.0), null, 6.0, ctx) as Resultado.Exito
        assertEquals(29.5, w1.valor.estadistico)
        assertEquals(9, w1.valor.n)
        assertEquals(0.43639828036617025996, w1.valor.p, 1e-13)
        assertTrue(w1.avisos.any { "nulas" in it.mensaje })
        assertEquals(1L shl 20, NoParametricos.distribucionW(20).sum())
        // escala: los rangos no cambian
        for (s in doubleArrayOf(1e-8, 1e8)) assertEquals(mw.p, exito(NoParametricos.mannWhitney(DoubleArray(7) { x[it] * s }, DoubleArray(9) { y[it] * s }, ctx)).p)
        // errores
        assertIs<Resultado.Fallo>(NoParametricos.wilcoxon(doubleArrayOf(2.0, 2.0), null, 2.0, ctx))
        assertIs<Resultado.Fallo>(NoParametricos.wilcoxon(doubleArrayOf(1.0, 2.0), doubleArrayOf(1.0), 0.0, ctx))
        assertIs<Resultado.Fallo>(NoParametricos.mannWhitney(doubleArrayOf(1.0, 1.0), doubleArrayOf(1.0, 1.0), ctx))
    }

    @Test
    fun `Kruskal-Wallis con empates frente a la referencia, y con dos grupos coincide con Mann-Whitney aproximado`() {
        val g = listOf(
            doubleArrayOf(83.0, 91.0, 94.0, 89.0, 89.0, 96.0, 91.0, 92.0, 90.0), doubleArrayOf(91.0, 90.0, 81.0, 83.0, 84.0, 83.0, 88.0, 91.0, 89.0, 84.0),
            doubleArrayOf(101.0, 100.0, 91.0, 93.0, 96.0, 95.0, 94.0), doubleArrayOf(78.0, 82.0, 81.0, 77.0, 79.0, 81.0, 80.0, 81.0),
        )
        val k = exito(NoParametricos.kruskalWallis(g, ctx))
        assertEquals(25.628835866962500824, k.estadistico, 1e-12)
        assertEquals(0.00001140572777028788018, k.p, 1e-11 * 1.14e-5)
        assertEquals(3, k.gradosLibertad)
        // dos grupos sin empates: H = z² de Mann–Whitney sin corrección de continuidad
        val a = doubleArrayOf(1.1, 2.3, 3.7, 4.2, 5.9, 6.4)
        val b = doubleArrayOf(2.0, 7.5, 8.1, 9.3, 10.6)
        val h = exito(NoParametricos.kruskalWallis(listOf(a, b), ctx)).estadistico
        val u = exito(NoParametricos.mannWhitney(a, b, ctx)).estadistico
        val z = (u - 15.0) / Math.sqrt(30.0 * 12 / 12)
        assertEquals(z * z, h, 1e-12)
        assertIs<Resultado.Fallo>(NoParametricos.kruskalWallis(listOf(a), ctx))
    }

    @Test
    fun `bootstrap - reproducible con la semilla, escala exacta y BCa frente a percentil`() {
        val rng = Rng(3)
        val x = DoubleArray(40) { -ln(rng.siguienteAbierto()) } // exponencial: asimétrica a la derecha
        val r1 = assertIs<Resultado.Exito<IntervaloBootstrap>>(Bootstrap.intervalo(x, EstadisticoBootstrap.MEDIA, 0.95, 2000, 42, ctx)).valor
        val r2 = assertIs<Resultado.Exito<IntervaloBootstrap>>(Bootstrap.intervalo(x, EstadisticoBootstrap.MEDIA, 0.95, 2000, 42, ctx)).valor
        assertEquals(r1.percentil, r2.percentil)
        assertEquals(r1.bca, r2.bca)
        assertEquals(r1.replicas.toList(), r2.replicas.toList())
        val r3 = assertIs<Resultado.Exito<IntervaloBootstrap>>(Bootstrap.intervalo(x, EstadisticoBootstrap.MEDIA, 0.95, 2000, 43, ctx)).valor
        assertNotEquals(r1.percentil, r3.percentil)
        // la media de una asimétrica a la derecha: el BCa se desplaza hacia arriba respecto al percentil
        val bca = r1.bca!!
        assertTrue(bca.second > r1.percentil.second && bca.first > r1.percentil.first, "BCa $bca, percentil ${r1.percentil}")
        assertTrue(r1.aceleracion!! > 0)
        // y contiene la media muestral; el error estándar ≈ s/√n
        assertTrue(r1.estimacion in r1.percentil.first..r1.percentil.second)
        val s = Math.sqrt(x.sumOf { (it - x.average()) * (it - x.average()) } / 39)
        assertEquals(s / Math.sqrt(40.0), r1.errorEstandar, 0.1 * s / Math.sqrt(40.0))
        // escala: las mismas remuestras, el intervalo escalado
        for (k in doubleArrayOf(1e-8, 1e8)) {
            val e = assertIs<Resultado.Exito<IntervaloBootstrap>>(Bootstrap.intervalo(DoubleArray(40) { x[it] * k }, EstadisticoBootstrap.MEDIA, 0.95, 2000, 42, ctx)).valor
            assertEquals(r1.percentil.first * k, e.percentil.first, 1e-12 * r1.percentil.first * k)
            assertEquals(bca.second * k, e.bca!!.second, 1e-9 * bca.second * k)
        }
        // la mediana y la desviación; datos simétricos: BCa ≈ percentil
        val simetricos = DoubleArray(200) { rng.siguienteNormal() }
        val m = assertIs<Resultado.Exito<IntervaloBootstrap>>(Bootstrap.intervalo(simetricos, EstadisticoBootstrap.MEDIA, 0.9, 4000, 7, ctx)).valor
        assertEquals(m.percentil.first, m.bca!!.first, 0.02)
        assertIs<Resultado.Exito<IntervaloBootstrap>>(Bootstrap.intervalo(simetricos, EstadisticoBootstrap.MEDIANA, 0.9, 1000, 7, ctx))
        assertIs<Resultado.Exito<IntervaloBootstrap>>(Bootstrap.intervalo(simetricos, EstadisticoBootstrap.DESVIACION, 0.9, 1000, 7, ctx))
        // errores
        assertIs<Resultado.Fallo>(Bootstrap.intervalo(doubleArrayOf(1.0), EstadisticoBootstrap.MEDIA, 0.95, 1000, 1, ctx))
        assertIs<Resultado.Fallo>(Bootstrap.intervalo(x, EstadisticoBootstrap.MEDIA, 1.5, 1000, 1, ctx))
        assertIs<Resultado.Fallo>(Bootstrap.intervalo(x, EstadisticoBootstrap.MEDIA, 0.95, 10, 1, ctx))
        // todos iguales: sin BCa (todas las réplicas son la estimación… pero cuentan la mitad), con su aviso, nunca NaN
        val c = Bootstrap.intervalo(DoubleArray(10) { 3.0 }, EstadisticoBootstrap.MEDIA, 0.95, 200, 1, ctx)
        assertIs<Resultado.Exito<IntervaloBootstrap>>(c)
    }

    @Test
    fun `Q-Q - los cuantiles exactos caen en la recta y una muestra de otra distribucion se aparta`() {
        val d = TipoDistribucion.GAMMA.crear(2.0, 3.0)
        val n = 30
        val exactos = DoubleArray(n) { d.cuantil((it + 0.5) / n) }
        val q = assertIs<Resultado.Exito<PuntosQQ>>(GraficoQQ.calcular(exactos.reversedArray(), d)).valor
        assertEquals(1.0, q.correlacion, 1e-14)
        for (i in 0 until n) assertEquals(q.teoricos[i], q.datos[i], 1e-12 * q.datos[i])
        assertEquals(2, q.escena().primitivas.size)
        // con pocos datos, las posiciones de Blom (a = 3/8)
        val pocos = assertIs<Resultado.Exito<PuntosQQ>>(GraficoQQ.calcular(doubleArrayOf(1.0, 2.0, 3.0), TipoDistribucion.NORMAL.crear(0.0, 1.0))).valor
        assertEquals(Normal.cuantil(0.625 / 3.25), pocos.teoricos[0], 1e-15)
        // una muestra exponencial frente a la normal: r claramente menor que frente a su propia distribución
        val rng = Rng(11)
        val e = DoubleArray(200) { -ln(rng.siguienteAbierto()) }
        val frenteNormal = (GraficoQQ.calcular(e, TipoDistribucion.NORMAL.crear(1.0, 1.0)) as Resultado.Exito).valor.correlacion
        val frenteExp = (GraficoQQ.calcular(e, TipoDistribucion.EXPONENCIAL.crear(1.0)) as Resultado.Exito).valor.correlacion
        assertTrue(frenteExp > 0.95 && frenteNormal < frenteExp - 0.1, "$frenteNormal, $frenteExp")
        assertIs<Resultado.Fallo>(GraficoQQ.calcular(doubleArrayOf(1.0, 2.0), d))
    }
}
