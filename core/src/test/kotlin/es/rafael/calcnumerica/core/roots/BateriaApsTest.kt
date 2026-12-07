package es.rafael.calcnumerica.core.roots

import java.lang.Math
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.testutil.ProblemaAps
import es.rafael.calcnumerica.core.testutil.ReferenciasRaices
import es.rafael.calcnumerica.core.testutil.assertEnUlps
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * La batería de problemas de Alefeld, Potra y Shi (1995) con las raíces de mpmath (tools/referencia/raices.py): cada método con encierro
 * debe encontrar la raíz de cada uno, y TOMS 748 y Brent con menos evaluaciones que la bisección.
 */
@RunWith(Parameterized::class)
class BateriaApsTest(private val nombreMetodo: String, private val resolver: (FuncionEscalar, Double, Double, ParametrosRaiz, es.rafael.calcnumerica.core.common.ContextoCalculo) -> Resultado<Raiz>) {
    private val precisa = ParametrosRaiz(tolAbs = 1e-15, tolRel = 4e-16, maxIter = 3000)

    @Test
    fun `cada problema da su raiz de referencia`() {
        val fallos = ArrayList<String>()
        for (problema in ReferenciasRaices.aps()) {
            val g = problema.funcion()
            val res = resolver(f { g(it) }, problema.a, problema.b, precisa, contexto())
            if (res !is Resultado.Exito<Raiz>) {
                fallos.add("${problema.nombre}: $res")
                continue
            }
            val x = res.valor.x
            // p6 y p8 restan cantidades casi iguales cerca de la raíz: el propio f en double tiene ruido y la raíz «calculada» difiere
            // de la exacta (~1e-10 relativo) sea cual sea el método. El resto debe acertar a unos pocos ulp.
            val malCondicionado = problema.problema == "p6" || problema.problema == "p8"
            val ok = when {
                problema.raiz == 0.0 || abs(problema.raiz) < 1e-100 -> abs(x) <= 1e-13
                malCondicionado -> abs(x - problema.raiz) <= 1e-9 * abs(problema.raiz)
                else -> abs(x - problema.raiz) <= 64 * Math.ulp(problema.raiz)
            }
            if (!ok) fallos.add("${problema.nombre}: x=$x, referencia=${problema.raiz}")
        }
        assertTrue(fallos.isEmpty(), "$nombreMetodo falla en ${fallos.size} problemas:\n" + fallos.joinToString("\n"))
    }

    companion object {
        /** Evaluaciones totales de cada método en la batería (lo comparan las pruebas de eficiencia). */
        fun totalDeEvaluaciones(metodo: (FuncionEscalar, Double, Double, ParametrosRaiz, es.rafael.calcnumerica.core.common.ContextoCalculo) -> Resultado<Raiz>): Long {
            val p = ParametrosRaiz(tolAbs = 1e-15, tolRel = 4e-16, maxIter = 3000)
            var total = 0L
            for (problema in ReferenciasRaices.aps()) {
                val g = problema.funcion()
                val e = (metodo(f { g(it) }, problema.a, problema.b, p, contexto()) as Resultado.Exito<Raiz>).evaluaciones
                total += e
            }
            return total
        }

        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun metodos(): List<Array<Any>> = listOf(
            arrayOf("bisección", { f: FuncionEscalar, a: Double, b: Double, p: ParametrosRaiz, c: es.rafael.calcnumerica.core.common.ContextoCalculo -> Biseccion.resolver(f, a, b, p, c) }),
            arrayOf("Illinois", { f: FuncionEscalar, a: Double, b: Double, p: ParametrosRaiz, c: es.rafael.calcnumerica.core.common.ContextoCalculo -> Illinois.resolver(f, a, b, p, c) }),
            arrayOf("Brent", { f: FuncionEscalar, a: Double, b: Double, p: ParametrosRaiz, c: es.rafael.calcnumerica.core.common.ContextoCalculo -> Brent.resolver(f, a, b, p, c) }),
            arrayOf("TOMS 748", { f: FuncionEscalar, a: Double, b: Double, p: ParametrosRaiz, c: es.rafael.calcnumerica.core.common.ContextoCalculo -> Toms748.resolver(f, a, b, p, c) }),
        )
    }
}

class EficienciaApsTest {
    @Test
    fun `TOMS 748 y Brent necesitan muchas menos evaluaciones que la biseccion en la bateria`() {
        val biseccion = BateriaApsTest.totalDeEvaluaciones { f, a, b, p, c -> Biseccion.resolver(f, a, b, p, c) }
        val brent = BateriaApsTest.totalDeEvaluaciones { f, a, b, p, c -> Brent.resolver(f, a, b, p, c) }
        val toms = BateriaApsTest.totalDeEvaluaciones { f, a, b, p, c -> Toms748.resolver(f, a, b, p, c) }
        println("evaluaciones en la batería APS (43 problemas): bisección=$biseccion Brent=$brent TOMS748=$toms")
        assertTrue(brent < biseccion / 2, "Brent ($brent) debería ser mucho más eficiente que la bisección ($biseccion)")
        assertTrue(toms < biseccion / 2, "TOMS 748 ($toms) debería ser mucho más eficiente que la bisección ($biseccion)")
        assertTrue(toms <= brent * 11 / 10, "TOMS 748 ($toms) no debería necesitar más evaluaciones que Brent ($brent)")
    }
}
