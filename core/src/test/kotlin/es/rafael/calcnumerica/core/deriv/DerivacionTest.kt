package es.rafael.calcnumerica.core.deriv

import java.lang.Math
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Trabajo
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.common.ejecutarProtegido
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.CompiladorReal
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import es.rafael.calcnumerica.core.testutil.DerivadaReferencia
import es.rafael.calcnumerica.core.testutil.ReferenciasDerivadas
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

private fun contexto() = ContextoLimitado(Limites.Predeterminados)
private fun f(c: (Double) -> Double) = FuncionEscalar { c(it) }

/** Derivación numérica por diferencias finitas (SPEC §5) frente a las referencias de mpmath. */
@RunWith(Parameterized::class)
class DerivacionReferenciasTest(private val caso: DerivadaReferencia) {
    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun casos(): List<DerivadaReferencia> = ReferenciasDerivadas.todas()
    }

    private fun funcion(): FuncionEscalar {
        val fr = (CompiladorReal.compilar(caso.expresion, listOf("x")) as Analizado.Ok).valor
        return FuncionEscalar { fr.evaluar(it) }
    }

    @Test
    fun `el paso automatico con el esquema centrado de precision 4 da la derivada con error pequeno`() {
        val r = Derivacion.derivar(funcion(), caso.x, ParametrosDerivada(caso.orden, Esquema.CENTRADA, 4), contexto())
        val e = assertIs<Resultado.Exito<Valor.Escalar>>(r, "$caso: $r")
        val tolerancia = when (caso.orden) { 1 -> 1e-8; 2 -> 1e-6; 3 -> 1e-4; else -> 1e-3 } * maxOf(1.0, abs(caso.valor))
        assertEquals(caso.valor, e.valor.valor, tolerancia, "$caso")
        // el error estimado cubre el error real (con margen de un orden de magnitud para el ruido)
        assertTrue(abs(e.valor.valor - caso.valor) <= 20 * e.errorEstimado!!.absoluto!! + 1e-12 * maxOf(1.0, abs(caso.valor)), "$caso: error real ${abs(e.valor.valor - caso.valor)} frente a estimado ${e.errorEstimado.absoluto}")
    }
}

class DerivacionTest {
    @Test
    fun `sin' en 0 vale 1 y el resultado cumple el contrato comun`() {
        val e = assertIs<Resultado.Exito<Valor.Escalar>>(Derivacion.derivar(f { sin(it) }, 0.0, ParametrosDerivada(), contexto()))
        assertEquals(1.0, e.valor.valor, 1e-9)
        assertEquals(MetodoId.DERIV_DIFERENCIAS, e.metodo)
        assertTrue(e.evaluaciones > 10)
        assertTrue(e.errorEstimado!!.absoluto!! < 1e-8)
        assertTrue(e.comprobacion!!.superada, e.comprobacion.toString())
        assertTrue(e.avisos.any { "Paso automático" in it.mensaje })
    }

    @Test
    fun `x^3 segunda derivada en 2 vale 12 y x^4 cuarta vale 24`() {
        assertEquals(12.0, assertIs<Resultado.Exito<Valor.Escalar>>(Derivacion.derivar(f { it * it * it }, 2.0, ParametrosDerivada(2, Esquema.CENTRADA, 2), contexto())).valor.valor, 1e-5)
        assertEquals(24.0, assertIs<Resultado.Exito<Valor.Escalar>>(Derivacion.derivar(f { it * it * it * it }, 1.0, ParametrosDerivada(4, Esquema.CENTRADA, 2), contexto())).valor.valor, 1e-3)
    }

    @Test
    fun `1 sobre x en 1e-3 vale -1e6 sin que el paso grande lo estropee`() {
        val e = assertIs<Resultado.Exito<Valor.Escalar>>(Derivacion.derivar(f { 1.0 / it }, 1e-3, ParametrosDerivada(1, Esquema.CENTRADA, 4), contexto()))
        assertEquals(-1e6, e.valor.valor, 1e-3) // error relativo 1e-9
    }

    @Test
    fun `con paso manual da esa aproximacion y estima el error con h entre 2`() {
        val e = assertIs<Resultado.Exito<Valor.Escalar>>(Derivacion.derivar(f { exp(it) }, 1.0, ParametrosDerivada(1, Esquema.CENTRADA, 2, h = 0.1), contexto()))
        val esperado = (exp(1.1) - exp(0.9)) / 0.2
        assertEquals(esperado, e.valor.valor, 1e-13)
        // el error real del esquema con h = 0,1 es h²/6·f''' = e·0,01/6 ≈ 4,5e-3: el estimado debe ser de ese orden
        val real = abs(esperado - exp(1.0))
        val estimado = e.errorEstimado!!.absoluto!!
        assertTrue(estimado in real / 2..real * 2, "estimado $estimado, real $real")
        assertTrue(e.avisos.none { "Paso automático" in it.mensaje })
    }

    @Test
    fun `una funcion no derivable en el punto no se da por comprobada`() {
        val e = assertIs<Resultado.Exito<Valor.Escalar>>(Derivacion.derivar(f { abs(it) }, 0.0, ParametrosDerivada(), contexto()))
        assertTrue(!e.comprobacion!!.superada, "|x| en 0 no tiene derivada")
        assertTrue(e.avisos.any { it.codigo == CodigoAviso.PRECISION_LIMITADA && "esquinas" in it.mensaje })
    }

    @Test
    fun `una derivada que vale 0 se comprueba contra el ruido y no contra cero`() {
        val e = assertIs<Resultado.Exito<Valor.Escalar>>(Derivacion.derivar(f { sin(it) }, Math.PI / 2, ParametrosDerivada(), contexto()))
        assertEquals(0.0, e.valor.valor, 1e-9)
        assertTrue(e.comprobacion!!.superada)
    }

    @Test
    fun `los esquemas progresivo y regresivo funcionan en el borde del dominio`() {
        // √x en x = 0,25 con paso manual grande: los nodos de la regresiva se salen del dominio, la progresiva no
        val sqrt = f { Math.sqrt(it) }
        val prog = assertIs<Resultado.Exito<Valor.Escalar>>(Derivacion.derivar(sqrt, 1e-6, ParametrosDerivada(1, Esquema.PROGRESIVA, 2), contexto()))
        assertEquals(0.5 / Math.sqrt(1e-6), prog.valor.valor, 0.5 / Math.sqrt(1e-6) * 1e-3)
        val regresiva = Derivacion.derivar(sqrt, 0.0, ParametrosDerivada(1, Esquema.REGRESIVA, 2, h = 0.1), contexto())
        assertIs<ErrorNumerico.FuncionNoDefinida>(assertIs<Resultado.Fallo>(regresiva).error)
    }

    @Test
    fun `da lo mismo con f multiplicada por 1e-8 y por 1e8 salvo ese factor`() {
        val base = assertIs<Resultado.Exito<Valor.Escalar>>(Derivacion.derivar(f { sin(it) }, 1.0, ParametrosDerivada(1, Esquema.CENTRADA, 4), contexto())).valor.valor
        for (k in listOf(1e-8, 1e8)) {
            val e = assertIs<Resultado.Exito<Valor.Escalar>>(Derivacion.derivar(f { k * sin(it) }, 1.0, ParametrosDerivada(1, Esquema.CENTRADA, 4), contexto()))
            assertEquals(k * cos(1.0), e.valor.valor, abs(k) * 1e-9, "k=$k")
            assertEquals(base * k, e.valor.valor, abs(k) * 1e-9)
        }
    }

    @Test
    fun `y con x muy grande o muy pequena`() {
        assertEquals(2e8, assertIs<Resultado.Exito<Valor.Escalar>>(Derivacion.derivar(f { it * it }, 1e8, ParametrosDerivada(), contexto())).valor.valor, 2e8 * 1e-8)
        assertEquals(2e-8, assertIs<Resultado.Exito<Valor.Escalar>>(Derivacion.derivar(f { it * it }, 1e-8, ParametrosDerivada(), contexto())).valor.valor, 1e-9)
    }

    @Test
    fun `una funcion no definida en ningun nodo es un fallo tipado`() {
        val e = assertIs<Resultado.Fallo>(Derivacion.derivar(f { Math.sqrt(it) }, -5.0, ParametrosDerivada(), contexto()))
        assertIs<ErrorNumerico.FuncionNoDefinida>(e.error)
    }

    @Test
    fun `valida los parametros`() {
        for (p in listOf(ParametrosDerivada(orden = 0), ParametrosDerivada(orden = 5), ParametrosDerivada(precision = 3), ParametrosDerivada(precision = 0), ParametrosDerivada(h = 0.0), ParametrosDerivada(h = -1.0), ParametrosDerivada(h = Double.NaN))) {
            assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(Derivacion.derivar(f { it }, 1.0, p, contexto())).error, "$p")
        }
        assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(Derivacion.derivar(f { it }, Double.NaN, ParametrosDerivada(), contexto())).error)
        assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(Derivacion.derivar(f { it }, Double.POSITIVE_INFINITY, ParametrosDerivada(), contexto())).error)
    }

    @Test
    fun `respeta el limite de evaluaciones`() {
        val ctx = ContextoLimitado(Limites(20L, 30_000L, 1_000_000L))
        val r = ejecutarProtegido(Trabajo { c -> Derivacion.derivar(f { sin(it) }, 1.0, ParametrosDerivada(), c) }, ctx)
        assertIs<ErrorNumerico.LimiteEvaluaciones>(assertIs<Resultado.Fallo>(r).error)
    }

    // ---------- barrido de h ----------

    @Test
    fun `el barrido de h tiene forma de V y su mejor paso da la derivada`() {
        val r = assertIs<Resultado.Exito<ResultadoBarrido>>(BarridoH.barrer(f { sin(it) }, 1.0, ParametrosDerivada(), contexto()))
        val b = r.valor
        assertEquals(cos(1.0), b.filas[b.mejor].valor, 1e-9)
        assertEquals(listOf("h", "D(h)", "discrepancia", "redondeo", "error"), r.traza!!.columnas)
        assertEquals(40, r.traza.filas.size)
        // a la izquierda del fondo el error baja (truncamiento) y a la derecha sube (redondeo)
        val errores = b.filas.map { abs(it.valor - cos(1.0)) }
        assertTrue(errores[b.mejor] < errores[2] / 1e3, "el fondo es mucho mejor que el paso grande")
        assertTrue(errores.last() > 1e3 * errores[b.mejor], "con h ≈ 1e-13 el redondeo estropea: ${errores.last()}")
        assertTrue(b.filas.last().redondeo > b.filas[b.mejor].redondeo)
        assertTrue(b.filas[1].discrepancia > b.filas[b.mejor].discrepancia)
        assertEquals(2, r.valor.salidas().size)
    }

    @Test
    fun `el barrido de h tambien se hace con derivadas segundas y esquemas laterales`() {
        for ((d, esq) in listOf(2 to Esquema.CENTRADA, 1 to Esquema.PROGRESIVA, 1 to Esquema.REGRESIVA)) {
            val r = assertIs<Resultado.Exito<ResultadoBarrido>>(BarridoH.barrer(f { exp(it) }, 0.5, ParametrosDerivada(d, esq, if (esq == Esquema.CENTRADA) 2 else 2), contexto()))
            assertEquals(exp(0.5), r.valor.filas[r.valor.mejor].valor, 1e-5, "$esq d=$d")
        }
    }

    @Test
    fun `el barrido de h valida y no acepta una funcion siempre indefinida`() {
        assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(BarridoH.barrer(f { it }, 1.0, ParametrosDerivada(), contexto(), niveles = 1)).error)
        assertIs<ErrorNumerico.FuncionNoDefinida>(assertIs<Resultado.Fallo>(BarridoH.barrer(f { Double.NaN }, 1.0, ParametrosDerivada(), contexto())).error)
    }
}
