package es.rafael.calcnumerica.core.expr

import es.rafael.calcnumerica.core.testutil.ReferenciasFunciones
import es.rafael.calcnumerica.core.testutil.assertEnUlps
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

/**
 * Cada fila de referencias/funciones.csv es `expresion;esperado`, generada por tools/referencia/funciones.py
 * con mpmath (60 dígitos) y redondeada correctamente a double. Ver [ReferenciasFunciones] para las tolerancias.
 */
@RunWith(Parameterized::class)
class FuncionesReferenciaTest(private val expresion: String, private val esperado: Double) {
    @Test
    fun `coincide con mpmath`() {
        assertEnUlps(esperado, Interprete().escalar(expresion), ReferenciasFunciones.ulpsPara(expresion), mensaje = expresion)
    }

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun casos(): List<Array<Any>> = ReferenciasFunciones.cargar().map { (e, v) -> arrayOf<Any>(e, v) }
    }
}
