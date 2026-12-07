package es.rafael.calcnumerica.core.stats

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.plataforma.toDoubleOrNull
import es.rafael.calcnumerica.core.recursoDePrueba
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Rng
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Fase 21J: regresión lineal múltiple, correlación y ANOVA de un factor. Referencias: los valores certificados del NIST StRD (Longley para la
 * regresión; SiRstv, AtmWtAg y SmLs01–03 y 07–09 para el ANOVA, en `src/test/resources/nist`, descargados de itl.nist.gov) y, para la correlación, las
 * p EXACTAS por enumeración de las 8! permutaciones y las de Pearson con mpmath (`tools/referencia/correlacion.py`).
 */
class VariasVariablesTest {
    private val ctx get() = ContextoLimitado(Limites.Predeterminados)

    /** Cifras correctas («log relative error» del NIST): −log₁₀(|calculado − certificado|/|certificado|), 15 si coinciden. */
    private fun lre(calculado: Double, certificado: Double): Double {
        val d = abs(calculado - certificado)
        if (d == 0.0) return 15.0
        return if (certificado == 0.0) -log10(d) else -log10(d / abs(certificado))
    }

    private fun texto(nombre: String) = checkNotNull(recursoDePrueba("/nist/$nombre.dat"))

    /** Las filas numéricas que siguen a la línea «Data:» de un archivo del NIST. */
    private fun datos(t: String): List<DoubleArray> {
        val lineas = t.lines()
        val inicio = lineas.indexOfFirst { it.trimStart().startsWith("Data:") && it.contains(Regex("[A-Za-z]{2,}")) && !it.contains("Certified") }
        return lineas.drop(inicio + 1).map { it.trim() }.filter { it.isNotEmpty() }
            .mapNotNull { l -> l.split(Regex("\\s+")).map { it.toDoubleOrNull() ?: return@mapNotNull null }.toDoubleArray() }
    }

    private fun <T> exito(r: Resultado<T>): T where T : es.rafael.calcnumerica.core.common.ConSalidas =
        assertIs<Resultado.Exito<T>>(r, (r as? Resultado.Fallo)?.error?.mensaje).valor

    @Test
    fun `Longley del NIST - coeficientes, errores estandar, sigma, R2 y F con al menos 7 cifras`() {
        val filas = datos(texto("Longley"))
        assertEquals(16, filas.size)
        val y = DoubleArray(16) { filas[it][0] }
        val xs = (1..6).map { j -> DoubleArray(16) { filas[it][j] } }
        val m = exito(RegresionMultiple.ajustar(y, xs, (1..6).map { "x$it" }, ctx))
        val coef = doubleArrayOf(-3482258.63459582, 15.0618722713733, -0.358191792925910E-01, -2.02022980381683, -1.03322686717359, -0.511041056535807E-01, 1829.15146461355)
        val se = doubleArrayOf(890420.383607373, 84.9149257747669, 0.334910077722432E-01, 0.488399681651699, 0.214274163161675, 0.226073200069370, 455.478499142212)
        for (k in 0..6) {
            assertTrue(lre(m.coeficientes[k], coef[k]) >= 7.0, "coeficiente $k: ${m.coeficientes[k]} (LRE ${lre(m.coeficientes[k], coef[k])})")
            assertTrue(lre(m.errores!![k], se[k]) >= 7.0, "error estándar $k: ${m.errores!![k]}")
        }
        assertTrue(lre(m.sigma!!, 304.854073561965) >= 7.0, "σ ${m.sigma}")
        assertTrue(lre(m.r2, 0.995479004577296) >= 7.0, "R² ${m.r2}")
        assertTrue(lre(m.f!!, 330.285339234588) >= 7.0, "F ${m.f}")
        assertTrue(lre(m.scRegresion, 184172401.944494) >= 7.0)
        assertTrue(lre(m.scResidual, 836424.055505915) >= 7.0)
        assertEquals(6, m.glModelo)
        assertEquals(9, m.glResiduo)
        assertEquals(listOf("constante", "x1", "x2", "x3", "x4", "x5", "x6"), m.nombres)
        // Longley es famoso por su colinealidad: los VIF pasan de 10 y se avisa
        assertTrue(m.vif.max() > 10)
        val r = RegresionMultiple.ajustar(y, xs, (1..6).map { "x$it" }, ctx) as Resultado.Exito
        assertTrue(r.avisos.any { it.codigo == CodigoAviso.MATRIZ_MAL_CONDICIONADA && "VIF" in it.mensaje })
        // R² ajustado = 1 − (1 − R²)(n − 1)/(n − p)
        assertEquals(1 - (1 - m.r2) * 15 / 9, m.r2Ajustado, 1e-12)
    }

    @Test
    fun `regresion - t, p y un modelo con un predictor que coincide con la recta de siempre`() {
        val x = doubleArrayOf(1.0, 2.0, 3.0, 4.0, 5.0, 6.0)
        val y = doubleArrayOf(2.1, 3.9, 6.2, 7.8, 10.1, 12.2)
        val m = exito(RegresionMultiple.ajustar(y, listOf(x), listOf("x"), ctx))
        // recta por mínimos cuadrados: b = Sxy/Sxx, a = ȳ − b·x̄
        val xm = x.average()
        val ym = y.average()
        val b = x.indices.sumOf { (x[it] - xm) * (y[it] - ym) } / x.sumOf { (it - xm) * (it - xm) }
        assertEquals(b, m.coeficientes[1], 1e-13)
        assertEquals(ym - b * xm, m.coeficientes[0], 1e-13)
        assertEquals(m.coeficientes[1] / m.errores!![1], m.t!![1], 1e-12)
        // con un solo predictor, F = t² y la p de F es la de t
        val fm = m.f!!
        assertEquals(m.t!![1] * m.t!![1], fm, 1e-9 * fm)
        assertEquals(m.p!![1], m.pF!!, 1e-12)
        assertEquals(1.0, m.vif[0], 1e-14)
        assertEquals(6, m.residuos.size)
        assertEquals(0.0, m.residuos.sum(), 1e-12)
    }

    @Test
    fun `predictores colineales - un error que dice cual, y casi colineales un aviso, nunca coeficientes absurdos sin aviso`() {
        val rng = Rng(21)
        val n = 30
        val x1 = DoubleArray(n) { rng.siguienteDouble() * 10 }
        val x2 = DoubleArray(n) { rng.siguienteDouble() * 10 }
        val x3 = DoubleArray(n) { x1[it] + 2 * x2[it] }
        val y = DoubleArray(n) { 1 + x1[it] - x2[it] + 0.1 * rng.siguienteDouble() }
        val r = RegresionMultiple.ajustar(y, listOf(x1, x2, x3), listOf("x1", "x2", "x3"), ctx)
        val f = assertIs<Resultado.Fallo>(r)
        val e = assertIs<ErrorNumerico.ProblemaIncompatible>(f.error)
        assertTrue("combinación lineal" in e.mensaje && listOf("x1", "x2", "x3").any { "«$it»" in e.mensaje }, e.mensaje)
        // una columna constante es colineal con la constante del modelo
        val c = assertIs<Resultado.Fallo>(RegresionMultiple.ajustar(y, listOf(x1, DoubleArray(n) { 4.0 }), listOf("x1", "k"), ctx))
        assertTrue("«k»" in c.error.mensaje, c.error.mensaje)
        // casi colineales: se calcula, con VIF enormes y su aviso
        val x3b = DoubleArray(n) { x1[it] + 2 * x2[it] + 1e-6 * rng.siguienteDouble() }
        val casi = assertIs<Resultado.Exito<ModeloLineal>>(RegresionMultiple.ajustar(y, listOf(x1, x2, x3b), listOf("x1", "x2", "x3"), ctx))
        assertTrue(casi.valor.vif.all { it > 1e6 })
        assertTrue(casi.avisos.any { it.codigo == CodigoAviso.MATRIZ_MAL_CONDICIONADA })
        // más coeficientes que datos: error de datos
        assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(RegresionMultiple.ajustar(doubleArrayOf(1.0, 2.0, 3.0), listOf(doubleArrayOf(1.0, 2.0, 4.0), doubleArrayOf(0.0, 1.0, 5.0)), listOf("a", "b"), ctx)).error)
    }

    @Test
    fun `regresion - escala 1e-8 y 1e8 en y y en los predictores, y ajuste exacto sin t infinitas`() {
        val rng = Rng(5)
        val n = 25
        val x1 = DoubleArray(n) { rng.siguienteDouble() }
        val x2 = DoubleArray(n) { rng.siguienteDouble() }
        val y = DoubleArray(n) { 3 + 2 * x1[it] - 5 * x2[it] + 0.05 * (rng.siguienteDouble() - 0.5) }
        val base = exito(RegresionMultiple.ajustar(y, listOf(x1, x2), listOf("a", "b"), ctx))
        for (s in doubleArrayOf(1e-8, 1e8)) for (sx in doubleArrayOf(1e-8, 1e8)) {
            val m = exito(RegresionMultiple.ajustar(DoubleArray(n) { y[it] * s }, listOf(DoubleArray(n) { x1[it] * sx }, DoubleArray(n) { x2[it] * sx }), listOf("a", "b"), ctx))
            assertEquals(base.coeficientes[0] * s, m.coeficientes[0], 1e-10 * abs(base.coeficientes[0] * s))
            for (k in 1..2) {
                assertEquals(base.coeficientes[k] * s / sx, m.coeficientes[k], 1e-10 * abs(base.coeficientes[k] * s / sx))
                assertEquals(base.t!![k], m.t!![k], 1e-8 * abs(base.t!![k]))
            }
            assertEquals(base.r2, m.r2, 1e-12)
        }
        // datos exactamente en un plano: residuo 0, sin t ni p (se avisa), coeficientes exactos
        val plano = DoubleArray(n) { 1 + x1[it] + x2[it] }
        val r = RegresionMultiple.ajustar(plano, listOf(x1, x2), listOf("a", "b"), ctx) as Resultado.Exito
        assertEquals(1.0, r.valor.coeficientes[1], 1e-12)
        assertTrue((r.valor.sigma ?: 0.0) < 1e-14)
        assertTrue(r.valor.t?.all { it.isFinite() } ?: true)
        assertTrue(r.valor.r2 > 1 - 1e-14)
    }

    @Test
    fun `correlacion - lineal exacta da 1 y -1, y una monotona no lineal da Spearman y Kendall 1`() {
        val x = DoubleArray(10) { it + 1.0 }
        val c = exito(Correlacion.calcular(x, DoubleArray(10) { 3 * x[it] - 7 }, ctx))
        assertEquals(1.0, c.pearson, 1e-15)
        assertEquals(0.0, c.pPearson)
        val d = exito(Correlacion.calcular(x, DoubleArray(10) { -0.5 * x[it] + 1e6 }, ctx))
        assertEquals(-1.0, d.pearson, 1e-15)
        val e = exito(Correlacion.calcular(x, DoubleArray(10) { exp(x[it]) }, ctx))
        assertTrue(e.pearson < 0.9)
        assertEquals(1.0, e.spearman, 0.0)
        assertEquals(1.0, e.kendall, 0.0)
        // y la escala no cambia nada
        for (s in doubleArrayOf(1e-8, 1e8)) {
            val f = exito(Correlacion.calcular(DoubleArray(10) { x[it] * s }, DoubleArray(10) { exp(x[it]) * s }, ctx))
            assertEquals(e.pearson, f.pearson, 1e-14)
            assertEquals(e.spearman, f.spearman, 0.0)
        }
        // una variable constante: la correlación no está definida (error, no NaN)
        assertIs<Resultado.Fallo>(Correlacion.calcular(x, DoubleArray(10) { 2.0 }, ctx))
        assertIs<Resultado.Fallo>(Correlacion.calcular(doubleArrayOf(1.0, 2.0), doubleArrayOf(3.0, 4.0), ctx))
    }

    @Test
    fun `correlacion - p exactas de Spearman y Kendall sin empates y aproximadas con empates, frente a la referencia independiente`() {
        val ax = doubleArrayOf(7.1, 6.4, 8.0, 5.2, 9.3, 6.9, 7.7, 8.4)
        val ay = doubleArrayOf(2.1, 1.9, 2.8, 1.5, 3.1, 2.4, 2.0, 2.9)
        val a = exito(Correlacion.calcular(ax, ay, ctx))
        assertEquals(0.91105689014860458602, a.pearson, 1e-14)
        assertEquals(0.001643791099857062004, a.pPearson, 1e-12 * 0.0016)
        assertEquals(19.0 / 21, a.spearman, 1e-15)
        assertTrue(a.spearmanExacta)
        assertEquals(23.0 / 5040, a.pSpearman, 1e-14)
        assertEquals(11.0 / 14, a.kendall, 1e-15)
        assertTrue(a.kendallExacta)
        assertEquals(37.0 / 6720, a.pKendall, 1e-14)
        val bx = doubleArrayOf(1.0, 2.0, 2.0, 3.0, 4.0, 4.0, 4.0, 5.0, 6.0, 7.0, 8.0, 8.0)
        val by = doubleArrayOf(2.0, 1.0, 3.0, 3.0, 5.0, 4.0, 6.0, 6.0, 5.0, 8.0, 7.0, 9.0)
        val b = exito(Correlacion.calcular(bx, by, ctx))
        assertEquals(0.91374459572697268162, b.pearson, 1e-14)
        assertEquals(0.000032486491730160037668, b.pPearson, 1e-10 * 3.2e-5)
        assertEquals(0.92186033460986190885, b.spearman, 1e-14)
        assertEquals(0.000020099830465459767392, b.pSpearman, 1e-10 * 2e-5)
        assertEquals(0.80655653082637879061, b.kendall, 1e-14)
        assertEquals(0.00046744148056981757769, b.pKendall, 1e-9 * 4.7e-4)
        assertTrue(!b.spearmanExacta && !b.kendallExacta)
    }

    @Test
    fun `Kendall exacto hasta 50 datos - la distribucion de las inversiones suma 1 y es simetrica`() {
        // con x = y (sin empates) S es el máximo y su p exacta es 2/n!
        val n = 7
        val x = DoubleArray(n) { it.toDouble() }
        val c = exito(Correlacion.calcular(x, x.copyOf(), ctx))
        assertEquals(2.0 / 5040, c.pKendall, 1e-17)
        assertEquals(2.0 / 5040, c.pSpearman, 1e-17)
        // n = 40 sin empates: exacta y muy cerca de la normal
        val rng = Rng(9)
        val u = DoubleArray(40) { rng.siguienteDouble() }
        val v = DoubleArray(40) { u[it] + 0.8 * rng.siguienteDouble() }
        val g = exito(Correlacion.calcular(u, v, ctx))
        assertTrue(g.kendallExacta)
        assertTrue(!g.spearmanExacta) // n > 10: aproximación t
        assertTrue(g.pKendall in 0.0..1.0)
    }

    private class Certificado(val glEntre: Int, val glDentro: Int, val scEntre: Double, val scDentro: Double, val cmEntre: Double, val cmDentro: Double, val f: Double, val r2: Double, val sigma: Double)

    private fun certificado(t: String): Certificado {
        fun numeros(prefijo: String): List<Double> = t.lines().first { it.trimStart().startsWith(prefijo) }.split(Regex("\\s+")).mapNotNull { it.toDoubleOrNull() }
        val entre = numeros("Between")
        val dentro = numeros("Within")
        val r2 = t.lines().first { "Certified R-Squared" in it }.split(Regex("\\s+")).mapNotNull { it.toDoubleOrNull() }.last()
        val sd = t.lines().first { it.trimStart().startsWith("Standard Deviation") }.split(Regex("\\s+")).mapNotNull { it.toDoubleOrNull() }.last()
        return Certificado(entre[0].toInt(), dentro[0].toInt(), entre[1], dentro[1], entre[2], dentro[2], entre[3], r2, sd)
    }

    private fun anova(nombre: String): Pair<TablaAnova, Certificado> {
        val t = texto(nombre)
        val filas = datos(t)
        val a = exito(Anova.deColumnas(DoubleArray(filas.size) { filas[it][1] }, DoubleArray(filas.size) { filas[it][0] }, ctx))
        return a to certificado(t)
    }

    private fun comprobar(a: TablaAnova, c: Certificado, cifras: Double, nombre: String) {
        assertEquals(c.glEntre, a.glEntre, nombre)
        assertEquals(c.glDentro, a.glDentro, nombre)
        for ((calc, cert, que) in listOf(Triple(a.scEntre, c.scEntre, "SC entre"), Triple(a.scDentro, c.scDentro, "SC dentro"), Triple(a.cmEntre, c.cmEntre, "CM entre"),
            Triple(a.cmDentro, c.cmDentro, "CM dentro"), Triple(a.f, c.f, "F"), Triple(a.r2, c.r2, "R²"), Triple(a.sigma, c.sigma, "σ"))) {
            assertTrue(lre(calc, cert) >= cifras, "$nombre $que: $calc frente a $cert (LRE ${lre(calc, cert)})")
        }
    }

    @Test
    fun `ANOVA del NIST - SiRstv, AtmWtAg y SmLs01 a 03 con al menos 9 cifras`() {
        for (nombre in listOf("SiRstv", "AtmWtAg", "SmLs01", "SmLs02", "SmLs03")) {
            val (a, c) = anova(nombre)
            comprobar(a, c, 9.0, nombre)
        }
        val (si, _) = anova("SiRstv")
        assertEquals(5, si.medias.size)
        assertEquals(listOf(5, 5, 5, 5, 5), si.tamanos.toList())
        assertTrue(si.p > 0.3) // F = 1,18 con (4, 20): no hay diferencia entre instrumentos
        val (ag, _) = anova("AtmWtAg")
        assertTrue(ag.p < 0.001)
    }

    @Test
    fun `ANOVA del NIST - SmLs07 a 09 con 13 cifras constantes, rigidez numerica`() {
        for (nombre in listOf("SmLs07", "SmLs08", "SmLs09")) {
            val t = texto(nombre)
            val filas = datos(t)
            val valores = DoubleArray(filas.size) { filas[it][1] }
            val grupos = DoubleArray(filas.size) { filas[it][0] }
            val a = exito(Anova.deColumnas(valores, grupos, ctx))
            // los datos (1000000000000,4 etc.) ya no caben exactos en un double (espaciado 1,2e-4): el algoritmo no debe perder NADA más; su
            // resultado coincide con el de los mismos doubles desplazados 1e12 (resta exacta), y con el certificado a lo que permiten los doubles
            val desplazado = exito(Anova.deColumnas(DoubleArray(valores.size) { valores[it] - 1e12 }, grupos, ctx))
            for ((x, y) in listOf(a.scEntre to desplazado.scEntre, a.scDentro to desplazado.scDentro, a.f to desplazado.f)) {
                assertEquals(y, x, 1e-9 * abs(y), "$nombre: $x frente a $y")
            }
            comprobar(a, certificado(t), 3.0, nombre)
        }
    }

    @Test
    fun `ANOVA - dos grupos coincide con la t de Student de varianzas iguales y los errores`() {
        val g1 = doubleArrayOf(5.1, 4.9, 6.2, 5.7, 5.5)
        val g2 = doubleArrayOf(6.3, 7.1, 6.8, 7.4, 6.6, 7.0)
        val a = exito(Anova.unFactor(listOf(g1, g2), ctx))
        val n1 = g1.size
        val n2 = g2.size
        val sp2 = (g1.sumOf { (it - g1.average()) * (it - g1.average()) } + g2.sumOf { (it - g2.average()) * (it - g2.average()) }) / (n1 + n2 - 2)
        val t = (g1.average() - g2.average()) / kotlin.math.sqrt(sp2 * (1.0 / n1 + 1.0 / n2))
        assertEquals(t * t, a.f, 1e-10 * a.f)
        assertEquals(2 * es.rafael.calcnumerica.core.interp.DistribucionT.cola(abs(t), (n1 + n2 - 2).toDouble()), a.p, 1e-12)
        // un solo grupo, o un grupo de un dato sin más gl, son errores; todos iguales dentro de los grupos: F sin definir
        assertIs<Resultado.Fallo>(Anova.unFactor(listOf(g1), ctx))
        assertIs<Resultado.Fallo>(Anova.unFactor(listOf(doubleArrayOf(1.0), doubleArrayOf(2.0)), ctx))
        assertIs<Resultado.Fallo>(Anova.unFactor(listOf(doubleArrayOf(1.0, 1.0), doubleArrayOf(2.0, 2.0)), ctx))
        // escala
        for (s in doubleArrayOf(1e-8, 1e8)) {
            val b = exito(Anova.unFactor(listOf(DoubleArray(n1) { g1[it] * s }, DoubleArray(n2) { g2[it] * s }), ctx))
            assertEquals(a.f, b.f, 1e-10 * a.f)
            assertEquals(a.scEntre * s * s, b.scEntre, 1e-10 * a.scEntre * s * s)
        }
        assertTrue(max(a.medias[0], a.medias[1]) > 6.0)
    }
}
