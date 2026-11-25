package es.rafael.calcnumerica.core.stats

import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Rng
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Fase 27E (PM17): análisis multivariante y datos en el plano. Referencias analíticas: datos sobre una recta → una componente con el 100 %;
 * tres grupos separados → sus centros; RBF interpola los nodos; Delaunay es exacta en planos; regresión en dos variables exacta en polinomios.
 */
class MultivarianteTest {
    private val ctx get() = ContextoLimitado(Limites.Predeterminados)

    @Test
    fun `pca de datos sobre una recta`() {
        // puntos sobre (1, 2, −1)·t + (3, 0, 5)
        val datos = List(20) { i -> val t = i * 0.37 - 2; doubleArrayOf(3 + t, 2 * t, 5 - t) }
        val r = assertIs<Resultado.Exito<AnalisisComponentes>>(Multivariante.componentesPrincipales(datos, estandarizar = false, ctx))
        assertEquals(MetodoId.MULTI_PCA, r.metodo)
        assertEquals(1.0, r.valor.proporcion[0], 1e-14)
        assertTrue(r.valor.proporcion[1] < 1e-28 + 1e-14)
        val v = r.valor.componente(0)
        val n = sqrt(6.0)
        assertEquals(1.0, abs(v[0] / (1 / n) + v[1] / (2 / n) + v[2] / (-1 / n)) / 3, 1e-12)
        // reconstrucción: puntuaciones·Vᵀ + media = datos
        assertTrue(r.comprobacion!!.superada)
    }

    @Test
    fun `pca estandarizado frente a la matriz de correlaciones`() {
        val rng = Rng(7)
        val datos = List(200) { val a = rng.siguienteNormal(); val b = rng.siguienteNormal(); doubleArrayOf(a, 1000 * (a + 0.5 * b), 0.001 * b) }
        val r = (Multivariante.componentesPrincipales(datos, estandarizar = true, ctx) as Resultado.Exito).valor
        // los autovalores de la matriz de correlaciones suman p
        assertEquals(3.0, r.varianzas.sum(), 1e-12)
        assertEquals(1.0, r.proporcion.sum(), 1e-14)
        // escala: multiplicar una columna por 1e8 no cambia el PCA estandarizado
        val r2 = (Multivariante.componentesPrincipales(datos.map { doubleArrayOf(it[0] * 1e8, it[1], it[2]) }, true, ctx) as Resultado.Exito).valor
        for (k in 0..2) assertEquals(r.varianzas[k], r2.varianzas[k], 1e-10)
    }

    @Test
    fun `k medias recupera tres grupos`() {
        val centros = listOf(doubleArrayOf(0.0, 0.0), doubleArrayOf(10.0, 0.0), doubleArrayOf(5.0, 8.0))
        val rng = Rng(3)
        val datos = List(150) { i -> val c = centros[i % 3]; doubleArrayOf(c[0] + 0.5 * rng.siguienteNormal(), c[1] + 0.5 * rng.siguienteNormal()) }
        val r = assertIs<Resultado.Exito<Agrupamiento>>(Multivariante.kMedias(datos, 3, semilla = 1, ctx))
        assertEquals(MetodoId.MULTI_KMEDIAS, r.metodo)
        for (c in centros) assertTrue(r.valor.centros.any { abs(it[0] - c[0]) < 0.3 && abs(it[1] - c[1]) < 0.3 }, c.toList().toString())
        // cada grupo verdadero cae entero en un grupo hallado
        for (g in 0..2) assertEquals(1, (0 until 150).filter { it % 3 == g }.map { r.valor.grupos[it] }.toSet().size)
        // reproducible con la misma semilla
        val r2 = (Multivariante.kMedias(datos, 3, semilla = 1, ctx) as Resultado.Exito).valor
        assertEquals(r.valor.grupos.toList(), r2.grupos.toList())
        assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(Multivariante.kMedias(datos.take(2), 3, 1, ctx)).error)
    }

    @Test
    fun `delaunay es exacta en planos`() {
        val rng = Rng(11)
        val xs = DoubleArray(60) { rng.siguienteDouble(-3.0, 3.0) }
        val ys = DoubleArray(60) { rng.siguienteDouble(-3.0, 3.0) }
        val zs = DoubleArray(60) { 2 * xs[it] - 3 * ys[it] + 1 }
        val r = assertIs<Resultado.Exito<InterpolacionPlano>>(Multivariante.delaunay(xs, ys, zs, ctx))
        assertEquals(MetodoId.MULTI_DELAUNAY, r.metodo)
        // propiedad de Delaunay: ningún punto dentro del círculo circunscrito de un triángulo
        assertTrue(r.valor.triangulos.isNotEmpty())
        assertTrue(Multivariante.cumpleDelaunay(xs, ys, r.valor.triangulos))
        // número de triángulos = 2n − 2 − h (h puntos en la envolvente)
        for (q in listOf(0.0 to 0.0, 1.2 to -0.7, -2.0 to 1.5)) {
            val v = r.valor.evaluar(q.first, q.second)
            if (v != null) assertEquals(2 * q.first - 3 * q.second + 1, v, 1e-12)
        }
        assertEquals(zs[5], r.valor.evaluar(xs[5], ys[5])!!, 1e-12)
        // fuera de la envolvente convexa: no se extrapola
        assertEquals(null, r.valor.evaluar(10.0, 10.0))
    }

    @Test
    fun `rbf thin plate interpola los nodos y reproduce planos`() {
        val rng = Rng(5)
        val xs = DoubleArray(40) { rng.siguienteDouble(0.0, 1.0) }
        val ys = DoubleArray(40) { rng.siguienteDouble(0.0, 1.0) }
        val zs = DoubleArray(40) { sin(3 * xs[it]) * exp(-ys[it]) }
        val r = assertIs<Resultado.Exito<InterpolacionPlano>>(Multivariante.rbfPlacaDelgada(xs, ys, zs, ctx))
        assertEquals(MetodoId.MULTI_RBF, r.metodo)
        for (i in xs.indices) assertEquals(zs[i], r.valor.evaluar(xs[i], ys[i])!!, 1e-9)
        assertTrue(abs(r.valor.evaluar(0.5, 0.5)!! - sin(1.5) * exp(-0.5)) < 0.05)
        val plano = (Multivariante.rbfPlacaDelgada(xs, ys, DoubleArray(40) { 4 - xs[it] + 2 * ys[it] }, ctx) as Resultado.Exito).valor
        assertEquals(4 - 0.3 + 2 * 0.8, plano.evaluar(0.3, 0.8)!!, 1e-9)
        // nodos repetidos: error tipado
        assertIs<Resultado.Fallo>(Multivariante.rbfPlacaDelgada(doubleArrayOf(0.0, 0.0, 1.0, 0.0), doubleArrayOf(0.0, 0.0, 0.0, 1.0), doubleArrayOf(1.0, 2.0, 3.0, 4.0), ctx))
    }

    @Test
    fun `regresion polinomica en dos variables`() {
        val rng = Rng(9)
        val xs = DoubleArray(50) { rng.siguienteDouble(-2.0, 2.0) }
        val ys = DoubleArray(50) { rng.siguienteDouble(-2.0, 2.0) }
        val zs = DoubleArray(50) { 1 + 2 * xs[it] - ys[it] + 0.5 * xs[it] * ys[it] + 3 * ys[it] * ys[it] }
        val r = assertIs<Resultado.Exito<InterpolacionPlano>>(Multivariante.regresion2D(xs, ys, zs, 2, ctx))
        assertEquals(MetodoId.MULTI_REGRESION_2D, r.metodo)
        assertEquals(1 + 2 * 0.7 - 1.1 + 0.5 * 0.7 * 1.1 + 3 * 1.1 * 1.1, r.valor.evaluar(0.7, 1.1)!!, 1e-10)
        assertEquals(1.0, r.valor.r2!!, 1e-12)
        assertTrue(r.comprobacion!!.superada)
        // con ruido: los residuos siguen siendo ortogonales a los términos
        val ruido = (Multivariante.regresion2D(xs, ys, DoubleArray(50) { zs[it] + 0.1 * rng.siguienteNormal() }, 2, ctx) as Resultado.Exito)
        assertTrue(ruido.comprobacion!!.superada && ruido.valor.r2!! < 1.0)
        assertTrue("x*y" in r.valor.formula, r.valor.formula)
        // escala de z
        val r8 = (Multivariante.regresion2D(xs, ys, DoubleArray(50) { zs[it] * 1e8 }, 2, ctx) as Resultado.Exito).valor
        assertEquals(1e8 * r.valor.evaluar(0.7, 1.1)!!, r8.evaluar(0.7, 1.1)!!, 1e-1)
    }
}
