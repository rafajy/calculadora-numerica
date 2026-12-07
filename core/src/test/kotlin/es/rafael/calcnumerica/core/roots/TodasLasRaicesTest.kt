package es.rafael.calcnumerica.core.roots

import java.lang.Math
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** SPEC §4: todas las raíces en [a, b] (malla, cambios de signo, refinado, raíces tangenciales, discontinuidades y falsos positivos). */
class TodasLasRaicesTest {
    private fun buscar(g: FuncionEscalar, a: Double, b: Double, p: ParametrosRaiz = ParametrosRaiz(), malla: Int = 2000) =
        TodasLasRaices.buscar(g, a, b, p, contexto(), malla)

    private fun Resultado<ListaRaices>.lista(): ListaRaices = assertIs<Resultado.Exito<ListaRaices>>(this, toString()).valor

    private fun Resultado<ListaRaices>.sinRaices(): Resultado.Fallo = assertIs<Resultado.Fallo>(this, toString()).also {
        assertIs<ErrorNumerico.SinRaices>(it.error, it.toString())
    }

    private fun mensajes(r: Resultado<ListaRaices>) = r.avisos.map { it.mensaje }

    @Test
    fun `sin x en 0 a 10 tiene las raices 0, pi, 2pi y 3pi`() {
        val l = buscar(f { sin(it) }, 0.0, 10.0).lista()
        assertEquals(4, l.raices.size, "${l.raices.map { it.x }}")
        for ((k, r) in l.raices.withIndex()) assertEquals(k * PI, r.x, 1e-11, "raíz $k")
        assertTrue(l.raices.all { abs(it.fx) < 1e-12 })
        assertTrue(l.raices.all { it.tipo == TipoRaiz.CAMBIO_DE_SIGNO })
    }

    @Test
    fun `x^2 tangencial se encuentra aunque no cambie de signo y se avisa de su precision`() {
        val r = buscar(f { (it - 0.3).pow(2) }, 0.0, 1.0)
        val l = r.lista()
        assertEquals(1, l.raices.size)
        assertEquals(0.3, l.raices[0].x, 1e-6)
        assertEquals(TipoRaiz.TANGENCIAL, l.raices[0].tipo)
        assertTrue(r.avisos.any { it.codigo == CodigoAviso.RAIZ_MULTIPLE_SOSPECHADA }, "${mensajes(r)}")
    }

    @Test
    fun `un cero exacto en un nodo con vecinos del mismo signo es tangencial`() {
        val l = buscar(f { it * it }, -1.0, 1.0).lista() // 0 es un nodo de la malla
        assertEquals(1, l.raices.size)
        assertEquals(0.0, l.raices[0].x, 1e-12)
        assertEquals(TipoRaiz.TANGENCIAL, l.raices[0].tipo)
    }

    @Test
    fun `una funcion sin raices da un fallo tipado y no una lista vacia`() {
        for ((nombre, g) in listOf("x²+1" to f { it * it + 1 }, "eˣ" to f { kotlin.math.exp(it) })) {
            val e = buscar(g, -3.0, 3.0).sinRaices().error as ErrorNumerico.SinRaices
            assertEquals(2000 + 1, e.puntos, nombre)
        }
    }

    @Test
    fun `tan x en 1 a 2 rechaza el polo, no es una raiz`() {
        val r = buscar(f { tan(it) }, 1.0, 2.0)
        r.sinRaices()
        assertTrue(mensajes(r).any { "discontinuidad" in it }, "${mensajes(r)}")
        assertTrue(mensajes(r).any { "1.57" in it }, "el aviso dice dónde está el polo: ${mensajes(r)}")
    }

    @Test
    fun `tan x en 0 a 2 da solo la raiz 0 y descarta el polo`() {
        val r = buscar(f { tan(it) }, 0.0, 2.0)
        val l = r.lista()
        assertEquals(listOf(0.0), l.raices.map { it.x })
        assertEquals(1, l.descartadas.size)
        assertEquals(PI / 2, l.descartadas[0].x, 1e-6)
        assertTrue("discontinuidad" in l.descartadas[0].motivo)
    }

    @Test
    fun `1 sobre x en -1 a 1 no tiene raices y avisa de donde no esta definida`() {
        val r = buscar(f { 1.0 / it }, -1.0, 1.0)
        r.sinRaices()
        assertTrue(mensajes(r).any { "no está definida" in it }, "${mensajes(r)}")
    }

    @Test
    fun `1 sobre x en -1 a 2 se queda con una discontinuidad y sin raices`() {
        // la malla no cae en 0: el cambio de signo es real, pero un polo
        val r = buscar(f { 1.0 / it }, -1.0, 2.0)
        r.sinRaices()
        assertTrue(mensajes(r).any { "discontinuidad" in it }, "${mensajes(r)}")
    }

    @Test
    fun `un salto de signo no es una raiz`() {
        val r = buscar(f { if (it < 0.3) -1.0 else 1.0 }, 0.0, 1.0)
        r.sinRaices()
        assertTrue(mensajes(r).any { "0.3" in it }, "${mensajes(r)}")
    }

    @Test
    fun `dos raices muy proximas dentro de una misma celda se separan`() {
        // h = 0,0005: las raíces 0,3002 y 0,3004 caen en la celda [0,3; 0,3005]; f es positiva en sus dos extremos
        val l = buscar(f { (it - 0.3002) * (it - 0.3004) }, 0.0, 1.0).lista()
        assertEquals(2, l.raices.size, "${l.raices.map { it.x }}")
        assertEquals(0.3002, l.raices[0].x, 1e-10)
        assertEquals(0.3004, l.raices[1].x, 1e-10)
        assertTrue(l.raices.all { it.tipo == TipoRaiz.CAMBIO_DE_SIGNO })
    }

    @Test
    fun `los ceros exactos en nodos de la malla se cuentan una sola vez`() {
        val l = buscar(f { it * (it - 1) * (it - 2) }, 0.0, 2.0).lista()
        assertEquals(listOf(0.0, 1.0, 2.0), l.raices.map { it.x })
    }

    @Test
    fun `una raiz triple se refina aunque Brent necesite muchas iteraciones`() {
        val l = buscar(f { it * it * it }, -1.0, 2.0).lista()
        assertEquals(1, l.raices.size)
        assertEquals(0.0, l.raices[0].x, 1e-11)
    }

    @Test
    fun `donde f no esta definida se avisa y se buscan las raices del resto`() {
        val r = buscar(f { sqrt(it) - 0.5 }, -1.0, 1.0)
        val l = r.lista()
        assertEquals(listOf(0.25), l.raices.map { it.x.let { x -> Math.round(x * 1e9) / 1e9 } })
        assertTrue(l.sinDefinir.isNotEmpty())
        assertTrue(mensajes(r).any { "no está definida" in it }, "${mensajes(r)}")
    }

    @Test
    fun `si f no esta definida en ningun punto es un fallo de funcion no definida`() {
        val e = assertIs<Resultado.Fallo>(buscar(f { sqrt(it) }, -5.0, -1.0))
        assertIs<ErrorNumerico.FuncionNoDefinida>(e.error)
    }

    @Test
    fun `da las mismas raices con f multiplicada por 1e-8 y por 1e8`() {
        val base = buscar(f { sin(it) }, 0.5, 10.0).lista().raices.map { it.x }
        for (k in listOf(1e-8, 1e8)) {
            val l = buscar(f { k * sin(it) }, 0.5, 10.0).lista()
            assertEquals(base.size, l.raices.size, "k=$k")
            for (i in base.indices) assertEquals(base[i], l.raices[i].x, 1e-11, "k=$k")
        }
    }

    @Test
    fun `50 polinomios aleatorios con raices separadas tienen todas sus raices y residuo casi nulo`() {
        val azar = Random(20260511)
        repeat(50) { caso ->
            val grado = 2 + azar.nextInt(5) // 2..6
            val raices = ArrayList<Double>()
            while (raices.size < grado) {
                val c = -5.0 + 10.0 * azar.nextDouble()
                if (raices.all { abs(it - c) > 0.25 }) raices.add(c)
            }
            raices.sort()
            // coeficientes (mayor grado primero) del producto de (x - r)
            var coef = doubleArrayOf(1.0)
            for (r in raices) {
                val nuevo = DoubleArray(coef.size + 1)
                for (i in coef.indices) {
                    nuevo[i] += coef[i]
                    nuevo[i + 1] -= r * coef[i]
                }
                coef = nuevo
            }
            val p = f { x ->
                var s = 0.0
                for (c in coef) s = s * x + c
                s
            }
            val l = buscar(p, -6.0, 6.0).lista()
            assertEquals(grado, l.raices.size, "caso $caso: raíces esperadas $raices, halladas ${l.raices.map { it.x }}")
            for (i in raices.indices) {
                assertEquals(raices[i], l.raices[i].x, 1e-7, "caso $caso, raíz $i")
                val x = l.raices[i].x
                val magnitud = coef.indices.sumOf { abs(coef[it]) * max(1.0, abs(x)).pow(coef.size - 1 - it) }
                assertTrue(abs(p.evaluar(x)) <= 1e-12 * magnitud, "caso $caso: residuo ${p.evaluar(x)} en x=$x")
            }
            assertTrue(l.raices.all { it.tipo == TipoRaiz.CAMBIO_DE_SIGNO }, "caso $caso")
        }
    }

    @Test
    fun `el resultado cumple el contrato comun`() {
        val r = buscar(f { sin(it) }, 1.0, 7.0)
        val e = assertIs<Resultado.Exito<ListaRaices>>(r)
        assertEquals(MetodoId.TODAS_LAS_RAICES, e.metodo)
        assertTrue(e.evaluaciones >= 2001)
        assertTrue(e.comprobacion!!.superada)
        assertTrue(e.residuo!!.norma < 1e-12)
        assertEquals(2, e.valor.raices.size)
        // la primera salida es el vector con todas; después cada raíz por separado
        val salidas = e.valor.salidas()
        assertEquals("Raíces", salidas[0].nombre)
        assertEquals(2, (salidas[0].valor as Valor.Vector).tamano)
        assertEquals("Raíz 1", salidas[1].nombre)
        assertTrue(e.avisos.any { "malla" in it.mensaje }, "siempre se avisa del alcance de la búsqueda")
        // la traza permite dibujar las raíces
        assertEquals(listOf("k", "x", "f(x)", "tipo"), e.traza!!.columnas)
        assertEquals(2, e.traza.filas.size)
    }

    @Test
    fun `con una sola raiz la salida principal es esa raiz`() {
        val e = assertIs<Resultado.Exito<ListaRaices>>(buscar(f { it - 0.123 }, 0.0, 1.0))
        assertEquals("Raíz", e.valor.salidas()[0].nombre)
        assertEquals(0.123, (e.valor.salidas()[0].valor as Valor.Escalar).valor, 1e-12)
    }

    @Test
    fun `un intervalo al reves se ordena y los parametros invalidos son un fallo tipado`() {
        assertEquals(1, buscar(f { it - 0.5 }, 1.0, 0.0).lista().raices.size)
        for (r in listOf(buscar(f { it }, 1.0, 1.0), buscar(f { it }, 0.0, Double.NaN), buscar(f { it }, 0.0, 1.0, malla = 3), buscar(f { it }, 0.0, 1.0, malla = 10_000_000))) {
            assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(r).error)
        }
        assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(buscar(f { it }, 0.0, 1.0, ParametrosRaiz(tolAbs = -1.0))).error)
    }

    @Test
    fun `sin x en un intervalo muy grande no se cuelga y respeta el limite de evaluaciones`() {
        val ctx = es.rafael.calcnumerica.core.common.ContextoLimitado(es.rafael.calcnumerica.core.common.Limites(500L, 30_000L, 1_000_000L))
        val r = es.rafael.calcnumerica.core.common.ejecutarProtegido(
            es.rafael.calcnumerica.core.common.Trabajo { c -> TodasLasRaices.buscar(f { sin(it) }, 0.0, 1000.0, ParametrosRaiz(), c) }, ctx,
        )
        assertIs<ErrorNumerico.LimiteEvaluaciones>(assertIs<Resultado.Fallo>(r).error)
    }

    @Test
    fun `signo de una raiz exacta en un extremo`() {
        val l = buscar(f { it }, 0.0, 1.0).lista()
        assertEquals(0.0, l.raices[0].x)
        assertEquals(0.0, sign(l.raices[0].fx))
    }
}
