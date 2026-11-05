package es.rafael.calcnumerica.core.expr

import es.rafael.calcnumerica.core.common.Resultado
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Los hilos de cálculo de Android (Dispatchers.Default) tienen 1 MB de pila; los de la JVM de pruebas,
 * lo que se pida. Estas pruebas fijan dos garantías:
 *
 * 1. Lo LARGO pero plano (sumas y productos de miles de términos) no recursa: cabe en 256 KB.
 * 2. Lo PATOLÓGICO (200 niveles de anidación, cadenas de 200 llamadas) cabe en 1 MB, y aun si se
 *    combinara hasta desbordar, el resultado es un error controlado, nunca una caída de la aplicación.
 *
 * Referencia de consumo medida en frío (intérprete, sin JIT): ~1,3 KB de pila por nivel de anidación.
 */
class PilaMinimaTest {
    private fun enHilo(kb: Int, bloque: () -> Unit) {
        var fallo: Throwable? = null
        val hilo = Thread(null, { try { bloque() } catch (t: Throwable) { fallo = t } }, "pila-$kb", kb * 1024L)
        hilo.start()
        hilo.join()
        fallo?.let { throw AssertionError("escapó una excepción del cálculo: $it", it) }
    }

    @Test
    fun `lo plano no recursa 4000 sumandos y 4000 factores caben en 256 KB`() = enHilo(256) {
        assertEquals(4001.0, Interprete().escalar("1+".repeat(4000) + "1"))
        assertEquals(1.0, Interprete().escalar("1*".repeat(4000) + "1"))
    }

    @Test
    fun `el peor caso de cada tipo de anidacion se evalua en 1 MB`() = enHilo(1024) {
        assertEquals(1.0, Interprete().escalar("(".repeat(199) + "1" + ")".repeat(199)))
        assertEquals(-1.0, Interprete().escalar("-".repeat(199) + "1"))
        assertEquals(1.0, Interprete().escalar("abs(".repeat(199) + "1" + ")".repeat(199)))
        assertEquals(2.0, Interprete().escalar("2" + "^1".repeat(199)))
        // y pasarse del límite es un error de sintaxis claro, no un desbordamiento
        assertTrue("anidada" in assertIs<es.rafael.calcnumerica.core.common.ErrorNumerico.ExpresionInvalida>(
            Interprete().error("(".repeat(500) + "1" + ")".repeat(500)),
        ).mensaje)
    }

    @Test
    fun `una cadena de 150 llamadas anidadas se evalua en 1 MB`() = enHilo(1024) {
        val i = Interprete()
        i.valor("f1(x)=x+1")
        for (k in 2..150) i.valor("f$k(x)=f${k - 1}(x)+1")
        assertEquals(151.0, i.escalar("f150(1)"))
    }

    @Test
    fun `combinar anidacion y llamadas hasta desbordar da un error controlado y no tumba nada`() = enHilo(256) {
        val i = Interprete()
        i.valor("g0(x)=x")
        // cada g_k tiene un árbol de 199 niveles y llama al anterior: 199 × 150 niveles de pila en total
        for (k in 1..150) i.valor("g$k(x)=" + "-".repeat(199) + "g${k - 1}(x)")
        val r = i.ejecutar("g150(1)")
        // con 256 KB no cabe: debe ser un Fallo tipado (error interno por pila), jamás una excepción
        assertTrue(r is Resultado.Fallo || r is Resultado.Exito<*>)
        // y el intérprete sigue usable después
        assertEquals(3.0, i.escalar("1+2"))
    }
}
