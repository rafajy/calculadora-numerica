package es.rafael.calcnumerica.core.expr

import kotlin.test.Test
import kotlin.test.assertEquals

class FuncionesIntegradasTest {
    /** La lista literal de SPEC.md §3 («Funciones: …»): 46 nombres. */
    private val especificacion = (
        "abs acos acosh arg asin asinh atan atan2 atanh cbrt ceil cond conj cos cosh det deg exp fact floor hypot im ln log " +
            "log2 matnorm max min mod nCr nPr pow rad rank re rem root round sign sin sinh sqrt tan tanh trace trunc"
        ).split(" ").toSet()

    @Test
    fun `estan todas las funciones de la especificacion y ninguna mas`() {
        assertEquals(46, especificacion.size)
        assertEquals(especificacion, Funciones.nombres())
    }

    @Test
    fun `los nombres de funciones integradas estan reservados`() {
        for (n in especificacion) {
            assertEquals(true, Nombres.motivoReservado(n) != null, n)
        }
    }
}
