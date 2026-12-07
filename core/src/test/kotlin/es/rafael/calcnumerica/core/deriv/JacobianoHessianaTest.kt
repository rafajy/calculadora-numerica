package es.rafael.calcnumerica.core.deriv

import java.lang.Math
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Trabajo
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.common.ejecutarProtegido
import org.junit.Test
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

private fun ctx() = ContextoLimitado(Limites.Predeterminados)

/** SPEC §5: derivadas parciales (argumento elegible), jacobiano de F y hessiana de f. */
class ParcialesTest {
    @Test
    fun `la derivada parcial respecto al argumento elegido`() {
        val g = FuncionMultivariable { x -> x[0] * x[0] * x[1] + sin(x[1]) }
        val p = doubleArrayOf(2.0, 1.0)
        val dx = assertIs<Resultado.Exito<Valor.Escalar>>(Parciales.derivar(g, p, 0, ParametrosDerivada(1, Esquema.CENTRADA, 4), ctx()))
        val dy = assertIs<Resultado.Exito<Valor.Escalar>>(Parciales.derivar(g, p, 1, ParametrosDerivada(1, Esquema.CENTRADA, 4), ctx()))
        assertEquals(4.0, dx.valor.valor, 1e-8)
        assertEquals(4.0 + cos(1.0), dy.valor.valor, 1e-8)
        // segunda parcial mixta no es de este objeto, pero la segunda pura sí: ∂²/∂y² = −sin y
        val dyy = assertIs<Resultado.Exito<Valor.Escalar>>(Parciales.derivar(g, p, 1, ParametrosDerivada(2, Esquema.CENTRADA, 4), ctx()))
        assertEquals(-sin(1.0), dyy.valor.valor, 1e-5)
    }

    @Test
    fun `el punto de las demas variables no se modifica y los argumentos se validan`() {
        val vistos = ArrayList<List<Double>>()
        val g = FuncionMultivariable { x -> vistos.add(x.toList()); x[0] + x[1] }
        val p = doubleArrayOf(2.0, 1.0)
        Parciales.derivar(g, p, 0, ParametrosDerivada(), ctx())
        assertTrue(vistos.all { it[1] == 1.0 }, "la segunda variable queda fija")
        assertEquals(listOf(2.0, 1.0), p.toList(), "no se toca el punto del llamador")
        for (r in listOf(Parciales.derivar(g, p, 2, ParametrosDerivada(), ctx()), Parciales.derivar(g, p, -1, ParametrosDerivada(), ctx()), Parciales.derivar(g, doubleArrayOf(), 0, ParametrosDerivada(), ctx()), Parciales.derivar(g, doubleArrayOf(1.0, Double.NaN), 0, ParametrosDerivada(), ctx()))) {
            assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(r).error)
        }
    }
}

class JacobianoTest {
    private fun jacobiano(f: CampoVectorial, x: DoubleArray, h: Double? = null) = Jacobiano.calcular(f, x, h, ctx())

    @Test
    fun `el jacobiano de un campo 2 por 2`() {
        val f = CampoVectorial { v -> doubleArrayOf(v[0] * v[0] * v[1], 5 * v[0] + sin(v[1])) }
        val e = assertIs<Resultado.Exito<Valor.Matriz>>(jacobiano(f, doubleArrayOf(1.0, 2.0)))
        val j = e.valor
        assertEquals(2, j.filas)
        assertEquals(2, j.columnas)
        assertEquals(4.0, j[0, 0], 1e-8)
        assertEquals(1.0, j[0, 1], 1e-8)
        assertEquals(5.0, j[1, 0], 1e-8)
        assertEquals(cos(2.0), j[1, 1], 1e-8)
        assertEquals(MetodoId.DERIV_JACOBIANO, e.metodo)
        assertTrue(e.comprobacion!!.superada, e.comprobacion.toString())
        assertTrue(e.errorEstimado!!.absoluto!! < 1e-8)
    }

    @Test
    fun `un campo no cuadrado y el gradiente como jacobiano de una funcion escalar`() {
        val f = CampoVectorial { v -> doubleArrayOf(v[0] + v[1], v[0] * v[1], exp(v[0])) } // 3 × 2
        val j = assertIs<Resultado.Exito<Valor.Matriz>>(jacobiano(f, doubleArrayOf(0.5, 2.0))).valor
        assertEquals(3, j.filas)
        assertEquals(2, j.columnas)
        assertEquals(2.0, j[1, 0], 1e-8)
        assertEquals(0.5, j[1, 1], 1e-8)
        assertEquals(exp(0.5), j[2, 0], 1e-8)
        assertEquals(0.0, j[2, 1], 1e-9)
        val gradiente = assertIs<Resultado.Exito<Valor.Matriz>>(jacobiano(CampoVectorial { v -> doubleArrayOf(v[0] * v[0] + 3 * v[1]) }, doubleArrayOf(2.0, 1.0))).valor
        assertEquals(1, gradiente.filas)
        assertEquals(4.0, gradiente[0, 0], 1e-8)
        assertEquals(3.0, gradiente[0, 1], 1e-8)
    }

    @Test
    fun `con paso manual el error estimado es del orden del error real`() {
        val f = CampoVectorial { v -> doubleArrayOf(exp(v[0])) }
        val e = assertIs<Resultado.Exito<Valor.Matriz>>(jacobiano(f, doubleArrayOf(1.0), h = 0.1))
        val real = abs(e.valor[0, 0] - exp(1.0))
        val estimado = e.errorEstimado!!.absoluto!!
        assertTrue(estimado in real / 2..real * 2, "estimado $estimado, real $real")
    }

    @Test
    fun `con variables de magnitudes muy distintas el paso se escala por variable`() {
        // F = (x², y²) en (1e8, 1e-8): cada componente depende de una sola variable (una suma x² + y² perdería y² por absorción)
        val f = CampoVectorial { v -> doubleArrayOf(v[0] * v[0], v[1] * v[1]) }
        val j = assertIs<Resultado.Exito<Valor.Matriz>>(jacobiano(f, doubleArrayOf(1e8, 1e-8))).valor
        assertEquals(2e8, j[0, 0], 2e8 * 1e-8)
        assertEquals(2e-8, j[1, 1], 1e-9)
        assertEquals(0.0, j[0, 1], 1e-3)
        assertEquals(0.0, j[1, 0], 1e-9)
    }

    @Test
    fun `da lo mismo con F multiplicada por 1e-8 y por 1e8`() {
        for (k in listOf(1e-8, 1e8)) {
            val j = assertIs<Resultado.Exito<Valor.Matriz>>(jacobiano(CampoVectorial { v -> doubleArrayOf(k * sin(v[0]) * v[1]) }, doubleArrayOf(1.0, 2.0))).valor
            assertEquals(k * cos(1.0) * 2.0, j[0, 0], abs(k) * 1e-8)
            assertEquals(k * sin(1.0), j[0, 1], abs(k) * 1e-8)
        }
    }

    @Test
    fun `un campo no definido en el punto o en su entorno es un fallo tipado y los argumentos se validan`() {
        assertIs<ErrorNumerico.FuncionNoDefinida>(assertIs<Resultado.Fallo>(jacobiano(CampoVectorial { v -> doubleArrayOf(1 / v[0]) }, doubleArrayOf(0.0))).error)
        assertIs<ErrorNumerico.FuncionNoDefinida>(assertIs<Resultado.Fallo>(jacobiano(CampoVectorial { v -> doubleArrayOf(Math.sqrt(v[0])) }, doubleArrayOf(0.0))).error)
        for (r in listOf(jacobiano(CampoVectorial { v -> v }, doubleArrayOf()), jacobiano(CampoVectorial { v -> v }, doubleArrayOf(Double.NaN)), jacobiano(CampoVectorial { v -> v }, doubleArrayOf(1.0), h = -1.0), jacobiano(CampoVectorial { _ -> doubleArrayOf() }, doubleArrayOf(1.0)))) {
            assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(r).error)
        }
        // si F cambia de dimensión entre llamadas, es un error del usuario y no un fallo silencioso
        var n = 0
        assertIs<ErrorNumerico.FuncionNoDefinida>(assertIs<Resultado.Fallo>(jacobiano(CampoVectorial { v -> if (n++ == 0) doubleArrayOf(v[0], v[0]) else doubleArrayOf(v[0]) }, doubleArrayOf(1.0))).error)
    }

    @Test
    fun `respeta el limite de evaluaciones`() {
        val c = ContextoLimitado(Limites(10L, 30_000L, 1_000_000L))
        val r = ejecutarProtegido(Trabajo { cc -> Jacobiano.calcular(CampoVectorial { v -> doubleArrayOf(sin(v[0]), cos(v[1]), v[2]) }, doubleArrayOf(1.0, 2.0, 3.0), null, cc) }, c)
        assertIs<ErrorNumerico.LimiteEvaluaciones>(assertIs<Resultado.Fallo>(r).error)
    }
}

class HessianaTest {
    private fun hessiana(f: FuncionMultivariable, x: DoubleArray, h: Double? = null) = Hessiana.calcular(f, x, h, ctx())

    @Test
    fun `la hessiana de una forma cuadratica es su matriz`() {
        val f = FuncionMultivariable { v -> v[0] * v[0] + 3 * v[0] * v[1] + 2 * v[1] * v[1] }
        val e = assertIs<Resultado.Exito<Valor.Matriz>>(hessiana(f, doubleArrayOf(0.7, -1.2)))
        val h = e.valor
        assertEquals(2.0, h[0, 0], 1e-6)
        assertEquals(3.0, h[0, 1], 1e-6)
        assertEquals(3.0, h[1, 0], 1e-6)
        assertEquals(4.0, h[1, 1], 1e-6)
        assertEquals(MetodoId.DERIV_HESSIANA, e.metodo)
    }

    @Test
    fun `la hessiana de una funcion de tres variables coincide con la analitica`() {
        val f = FuncionMultivariable { v -> v[0] * v[0] * v[1] + sin(v[1] * v[2]) + exp(v[2]) }
        val x = doubleArrayOf(1.0, 2.0, 0.5)
        val h = assertIs<Resultado.Exito<Valor.Matriz>>(hessiana(f, x)).valor
        val (y, z) = x[1] to x[2]
        val esperada = arrayOf(
            doubleArrayOf(2 * y, 2 * x[0], 0.0),
            doubleArrayOf(2 * x[0], -z * z * sin(y * z), cos(y * z) - y * z * sin(y * z)),
            doubleArrayOf(0.0, cos(y * z) - y * z * sin(y * z), -y * y * sin(y * z) + exp(z)),
        )
        for (i in 0..2) for (j in 0..2) assertEquals(esperada[i][j], h[i, j], 1e-5, "H[$i,$j]")
        for (i in 0..2) for (j in 0..2) assertEquals(h[i, j], h[j, i], 0.0, "simetría exacta")
    }

    @Test
    fun `el error estimado y la comprobacion con medio paso`() {
        val f = FuncionMultivariable { v -> exp(v[0]) * v[1] }
        val e = assertIs<Resultado.Exito<Valor.Matriz>>(hessiana(f, doubleArrayOf(0.0, 1.0), h = 0.2))
        val real = maxOf(abs(e.valor[0, 0] - 1.0), abs(e.valor[0, 1] - 1.0))
        assertTrue(real > 1e-4)
        assertTrue(e.errorEstimado!!.absoluto!! in real / 3..real * 3, "estimado ${e.errorEstimado.absoluto} frente a real $real")
        val bueno = assertIs<Resultado.Exito<Valor.Matriz>>(hessiana(f, doubleArrayOf(0.0, 1.0)))
        assertTrue(bueno.comprobacion!!.superada, bueno.comprobacion.toString())
    }

    @Test
    fun `da lo mismo con f multiplicada por 1e-8 y por 1e8 y con variables de magnitudes distintas`() {
        for (k in listOf(1e-8, 1e8)) {
            val h = assertIs<Resultado.Exito<Valor.Matriz>>(hessiana(FuncionMultivariable { v -> k * (v[0] * v[0] + v[0] * v[1]) }, doubleArrayOf(1.0, 2.0))).valor
            assertEquals(2 * k, h[0, 0], abs(k) * 1e-5)
            assertEquals(k, h[0, 1], abs(k) * 1e-5)
        }
        // f = x³y² en (1e4, 1e-4): Hxx = 6xy², Hxy = 6x²y, Hyy = 2x³
        val g = assertIs<Resultado.Exito<Valor.Matriz>>(hessiana(FuncionMultivariable { v -> v[0] * v[0] * v[0] * v[1] * v[1] }, doubleArrayOf(1e4, 1e-4))).valor
        assertEquals(6e-4, g[0, 0], 6e-4 * 1e-4)
        assertEquals(6e4, g[0, 1], 6e4 * 1e-4)
        assertEquals(2e12, g[1, 1], 2e12 * 1e-4)
    }

    @Test
    fun `valida los argumentos y los dominios`() {
        for (r in listOf(hessiana(FuncionMultivariable { 0.0 }, doubleArrayOf()), hessiana(FuncionMultivariable { 0.0 }, doubleArrayOf(Double.NaN)), hessiana(FuncionMultivariable { 0.0 }, doubleArrayOf(1.0), h = 0.0), hessiana(FuncionMultivariable { 0.0 }, DoubleArray(40)))) {
            assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(r).error)
        }
        assertIs<ErrorNumerico.FuncionNoDefinida>(assertIs<Resultado.Fallo>(hessiana(FuncionMultivariable { 1 / it[0] }, doubleArrayOf(0.0))).error)
    }
}

/** SPEC §5: la CONDICIÓN del jacobiano y de la hessiana (κ₂ por la SVD de la fase 6B) sale en un aviso. */
class CondicionJacobianoHessianaTest {
    @Test
    fun `el jacobiano diagonal 2 y 0,5 tiene condicion 4 y lo dice`() {
        val r = assertIs<Resultado.Exito<Valor.Matriz>>(Jacobiano.calcular(CampoVectorial { v -> doubleArrayOf(2 * v[0], 0.5 * v[1]) }, doubleArrayOf(1.0, 1.0), null, ctx()))
        assertTrue(r.avisos.any { "κ₂ = 4" in it.mensaje }, r.avisos.toString())
    }

    @Test
    fun `un jacobiano singular tiene condicion infinita y avisa con el codigo de jacobiano singular`() {
        val r = assertIs<Resultado.Exito<Valor.Matriz>>(Jacobiano.calcular(CampoVectorial { v -> doubleArrayOf(v[0], v[0]) }, doubleArrayOf(1.0, 1.0), null, ctx()))
        val aviso = r.avisos.single { "κ₂" in it.mensaje }
        assertEquals(es.rafael.calcnumerica.core.common.CodigoAviso.JACOBIANO_SINGULAR, aviso.codigo)
        assertTrue("∞" in aviso.mensaje, aviso.mensaje)
    }

    @Test
    fun `la hessiana de x al cuadrado mas 3 y al cuadrado tiene condicion 3`() {
        val r = assertIs<Resultado.Exito<Valor.Matriz>>(Hessiana.calcular(FuncionMultivariable { v -> v[0] * v[0] + 3 * v[1] * v[1] }, doubleArrayOf(0.5, 0.5), null, ctx()))
        assertTrue(r.avisos.any { "κ₂ = 3" in it.mensaje }, r.avisos.toString())
    }
}
