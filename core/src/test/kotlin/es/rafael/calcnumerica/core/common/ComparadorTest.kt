package es.rafael.calcnumerica.core.common

import es.rafael.calcnumerica.core.roots.Raiz
import org.junit.Test
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** El comparador de métodos genérico (PLAN: se usa en raíces, y después en sistemas, optimización y EDO). */
class ComparadorTest {
    private fun contexto() = ContextoLimitado(Limites.Predeterminados)

    private fun raiz(x: Double, metodo: MetodoId, iter: Int, evals: Long, residuo: Double = 0.0, error: Double? = 1e-12): Resultado<Raiz> =
        Resultado.exito(
            Raiz(x, residuo), CriterioParada.ToleranciaAbsoluta(1e-12), metodo,
            errorEstimado = error?.let { ErrorEstimado(it, null, OrigenError.PASO_SUCESIVO) },
            residuo = Residuo(abs(residuo), 1.0, "|f(x)|"), iteraciones = iter, evaluaciones = evals,
        )

    private val distancia = { a: Raiz, b: Raiz -> abs(a.x - b.x) }

    private fun candidato(id: MetodoId, r: Resultado<Raiz>) = Candidato(id, Trabajo { r })

    @Test
    fun `compara los metodos y marca la discrepancia con el de menor residuo`() {
        val c = Comparador.comparar(
            listOf(
                candidato(MetodoId.BISECCION, raiz(2.0945514815, MetodoId.BISECCION, 40, 42, residuo = 1e-10)),
                candidato(MetodoId.BRENT, raiz(2.0945514815423265, MetodoId.BRENT, 7, 9, residuo = 1e-15)),
                candidato(MetodoId.NEWTON, raiz(2.0945514815423267, MetodoId.NEWTON, 5, 10, residuo = 3e-15)),
            ),
            contexto(), distancia,
        )
        assertEquals(3, c.filas.size)
        assertEquals(MetodoId.BRENT, c.referencia!!.metodo, "la referencia es la de menor residuo")
        assertEquals(0.0, c.filas[1].discrepancia)
        assertEquals(4.2e-11, c.filas[0].discrepancia!!, 1e-10)
        assertTrue(c.filas.all { it.exito })
        assertEquals(MetodoId.BRENT, c.masRapido(porEvaluaciones = true)!!.metodo)
        assertEquals(MetodoId.NEWTON, c.masRapido(porEvaluaciones = false)!!.metodo)
    }

    @Test
    fun `un fallo es una fila mas con su mensaje y no entra en la referencia`() {
        val fallo = Resultado.fallo(ErrorNumerico.NoConverge(100, 100), evaluaciones = 300, iteraciones = 100)
        val c = Comparador.comparar(
            listOf(candidato(MetodoId.SECANTE, fallo), candidato(MetodoId.BRENT, raiz(1.0, MetodoId.BRENT, 6, 8))),
            contexto(), distancia,
        )
        assertEquals(false, c.filas[0].exito)
        assertNotNull(c.filas[0].mensaje)
        assertNull(c.filas[0].discrepancia)
        assertNull(c.filas[0].valorPrincipal)
        assertEquals(MetodoId.BRENT, c.referencia!!.metodo)
        assertEquals(300L, c.filas[0].evaluaciones)
    }

    @Test
    fun `si todos fallan no hay referencia ni discrepancias`() {
        val c = Comparador.comparar(
            listOf(candidato(MetodoId.NEWTON, Resultado.fallo(ErrorNumerico.RupturaMetodo("f' = 0")))),
            contexto(), distancia,
        )
        assertNull(c.referencia)
        assertNull(c.masRapido(true))
    }

    @Test
    fun `una excepcion o un limite en un metodo no tira la comparacion entera`() {
        val ctx = ContextoLimitado(Limites(Long.MAX_VALUE, Long.MAX_VALUE, 1_000_000L))
        val c = Comparador.comparar(
            listOf(
                Candidato<Raiz>(MetodoId.NEWTON, Trabajo { throw IllegalStateException("fallo interno") }),
                candidato(MetodoId.BRENT, raiz(1.0, MetodoId.BRENT, 6, 8)),
            ),
            ctx, distancia,
        )
        assertIs<ErrorNumerico.ErrorInterno>(assertIs<Resultado.Fallo>(c.filas[0].resultado).error)
        assertTrue(c.filas[1].exito)
    }

    @Test
    fun `la cancelacion SI corta toda la comparacion`() {
        var cancelar = false
        val ctx = ContextoLimitado(Limites.Predeterminados, cancelado = { cancelar })
        val r = ejecutarProtegido(
            Trabajo<es.rafael.calcnumerica.core.roots.Raiz> { c ->
                Comparador.comparar(
                    listOf(
                        Candidato(MetodoId.NEWTON, Trabajo { cc -> cancelar = true; cc.punto(); raiz(1.0, MetodoId.NEWTON, 1, 1) }),
                        Candidato(MetodoId.BRENT, Trabajo { raiz(1.0, MetodoId.BRENT, 1, 1) }),
                    ),
                    c, distancia,
                )
                raiz(0.0, MetodoId.BRENT, 0, 0)
            },
            ctx,
        )
        assertEquals(ErrorNumerico.Cancelado, assertIs<Resultado.Fallo>(r).error)
    }

    @Test
    fun `las filas guardan el tiempo y los contadores de cada metodo`() {
        val c = Comparador.comparar(listOf(candidato(MetodoId.BRENT, raiz(1.0, MetodoId.BRENT, 6, 8, error = null))), contexto(), distancia)
        val f = c.filas[0]
        assertTrue(f.tiempoMs >= 0L)
        assertEquals(6, f.iteraciones)
        assertEquals(8L, f.evaluaciones)
        assertNull(f.errorAbsoluto)
        assertEquals(1.0, f.valorPrincipal)
    }

    @Test
    fun `una lista vacia da una comparacion vacia sin referencia`() {
        val c = Comparador.comparar(emptyList<Candidato<Raiz>>(), contexto(), distancia)
        assertTrue(c.filas.isEmpty())
        assertNull(c.referencia)
    }
}
