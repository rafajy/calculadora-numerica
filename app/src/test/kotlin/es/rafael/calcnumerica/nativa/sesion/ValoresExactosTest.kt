package es.rafael.calcnumerica.nativa.sesion

import es.rafael.calcnumerica.core.common.ComparacionExacta
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ErrorEstimado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.OrigenError
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import kotlinx.coroutines.runBlocking
import kotlin.math.abs
import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Fase 19B: el valor exacto de cada módulo, leído con el intérprete de la sesión (con sus variables) y comparado con el resultado. */
class ValoresExactosTest {
    private fun exito(valor: Valor, estimado: ErrorEstimado?): Resultado<ConSalidas> =
        Resultado.exito(valor, es.rafael.calcnumerica.core.common.CriterioParada.Exacto, es.rafael.calcnumerica.core.common.MetodoId.EVALUAR_EXPRESION, errorEstimado = estimado)

    @Test
    fun `el exacto se lee con las variables del proyecto y se compara`() = runBlocking {
        val sesion = SesionCalculo()
        sesion.definir("r2 = sqrt(2)")
        val v = sesion.valoresExactos
        val aprox = 1.4142135
        val e = v.comparar("r2", exito(Valor.Escalar(aprox), ErrorEstimado(1e-6, null, OrigenError.COTA_ENCIERRO)))
        val c = (e as ValoresExactos.Estado.Comparado).comparacion
        assertEquals(abs(aprox - sqrt(2.0)), c.absoluto, 0.0)
        assertEquals(ComparacionExacta.Veredicto.HONESTA, c.veredicto)
    }

    @Test
    fun `se guarda por modulo y el campo vacio no cambia nada`() {
        val v = SesionCalculo().valoresExactos
        v.aplicar("_rz", " sqrt(2) ")
        v.aplicar("_ig", "2")
        assertEquals("sqrt(2)", v.texto("_rz"))
        assertEquals("2", v.texto("_ig"))
        v.aplicar("_rz", "  ")
        assertEquals("", v.texto("_rz"))
        assertNull(v.comparar("", exito(Valor.Escalar(1.0), null)))
        // un fallo no se compara
        assertNull(v.comparar("1", Resultado.fallo(ErrorNumerico.NoConverge(10, 10))))
    }

    @Test
    fun `un exacto mal escrito o de otra forma da un mensaje claro`() {
        val v = SesionCalculo().valoresExactos
        val mal = v.comparar("sqrt(", exito(Valor.Escalar(1.0), null))
        assertTrue(mal is ValoresExactos.Estado.NoValido)
        val forma = v.comparar("[1, 2]", exito(Valor.Vector(doubleArrayOf(1.0, 2.0, 3.0)), null)) as ValoresExactos.Estado.NoValido
        assertTrue(forma.mensaje, forma.mensaje.startsWith("El valor exacto es un vector de 2"))
        val noDefinido = v.comparar("q", exito(Valor.Escalar(1.0), null)) as ValoresExactos.Estado.NoValido
        assertTrue(noDefinido.mensaje, "«q»" in noDefinido.mensaje)
    }
}
