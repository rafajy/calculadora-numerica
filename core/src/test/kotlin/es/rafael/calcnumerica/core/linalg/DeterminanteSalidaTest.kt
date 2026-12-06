package es.rafael.calcnumerica.core.linalg

import kotlin.test.Test
import kotlin.test.assertEquals

/** La salida del determinante se nombra como las demás de Matrices («A⁻¹», «κ₁(A)»): «det(A)», que es lo que se lee sobre la cifra. */
class DeterminanteSalidaTest {
    @Test
    fun laSalidaSeLlamaDetDeA() {
        assertEquals("det(A)", Determinante(-306.0, exacto = true).salidas().single().nombre)
    }
}
