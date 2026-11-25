package es.rafael.calcnumerica.core.bio

import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.testutil.ReferenciasFase26
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Fase 26H (PB05): neuronas excitables. Validación del fichero: con los parámetros de Hodgkin–Huxley (1952) el reposo y la forma del potencial de
 * acción coinciden con la literatura; FitzHugh–Nagumo: el equilibrio pasa de estable a inestable donde la traza del jacobiano se anula. Más: el
 * reposo y el Hopf de HH contra mpmath (9,7754 µA/cm², el de Rinzel y Miller), la frecuencia de disparo, el umbral y los errores.
 */
class NeuronasTest {
    private fun <V : es.rafael.calcnumerica.core.common.ConSalidas> exito(r: Resultado<V>) = assertIs<Resultado.Exito<V>>(r, r.toString())
    private val ctx get() = ContextoLimitado(Limites.Predeterminados)

    @Test
    fun `el reposo de Hodgkin-Huxley es -65 mV`() {
        val eq = Neuronas.equilibrio(ModeloNeurona.HODGKIN_HUXLEY, 0.0)
        assertEquals(ReferenciasFase26.HH_REPOSO, eq[0], 1e-9)
        assertTrue(Neuronas.maxParteReal(ModeloNeurona.HODGKIN_HUXLEY, 0.0, eq, ctx) < 0)
        // sin estímulo no dispara
        val r = exito(Neuronas.simular(ModeloNeurona.HODGKIN_HUXLEY, 0.0, 50.0))
        assertEquals(0, r.valor.disparos.size)
        assertTrue(r.comprobacion!!.superada)
        assertEquals(MetodoId.BIO_NEURONA_HH, r.metodo)
    }

    @Test
    fun `potencial de accion y disparo repetitivo de Hodgkin-Huxley`() {
        val r = exito(Neuronas.simular(ModeloNeurona.HODGKIN_HUXLEY, 10.0, 200.0))
        val v = r.valor
        // pico del potencial de acción ≈ +40 mV (Ermentrout y Terman, fig. 1.8); disparo repetitivo a ≈ 68 Hz con I = 10 µA/cm²
        val pico = assertNotNull(v.pico)
        assertTrue(pico in 30.0..50.0, "pico $pico")
        assertTrue(v.frecuencia in 60.0..80.0, "frecuencia ${v.frecuencia}")
        // el mínimo tras el potencial (hiperpolarización) baja de −70 mV, cerca de E_K
        assertTrue(v.v.min() < -70 && v.v.min() > -77)
        // por debajo del umbral de disparo repetitivo (≈ 6,3) no hay régimen de disparos
        assertEquals(0.0, exito(Neuronas.simular(ModeloNeurona.HODGKIN_HUXLEY, 3.0, 200.0)).valor.frecuencia)
    }

    @Test
    fun `el Hopf de Hodgkin-Huxley frente a mpmath`() {
        val r = exito(Neuronas.barrido(ModeloNeurona.HODGKIN_HUXLEY, 8.0, 11.0, 4, 100.0))
        assertEquals(ReferenciasFase26.HH_HOPF, assertNotNull(r.valor.hopf), 1e-7)
        // la curva f–I: dispara en todo el intervalo (está por encima del umbral) y la frecuencia crece con I
        assertTrue(r.valor.frecuencias.all { it > 40 }, r.valor.frecuencias.toList().toString())
        assertTrue(r.valor.frecuencias.last() > r.valor.frecuencias.first())
    }

    @Test
    fun `FitzHugh-Nagumo cambia de estabilidad donde la traza se anula`() {
        assertEquals(ReferenciasFase26.FHN_HOPF, Neuronas.hopfFhnCerrado(), 1e-15)
        val r = exito(Neuronas.barrido(ModeloNeurona.FITZHUGH_NAGUMO, 0.0, 1.0, 11, 300.0))
        assertEquals(ReferenciasFase26.FHN_HOPF, assertNotNull(r.valor.hopf), 1e-9)
        assertTrue(r.comprobacion!!.superada)
        // a la izquierda del Hopf reposa; a la derecha oscila
        assertEquals(0.0, r.valor.frecuencias[0])
        assertTrue(r.valor.frecuencias[5] > 0)
        // la traza del jacobiano en el equilibrio del Hopf es 0
        val eq = Neuronas.equilibrio(ModeloNeurona.FITZHUGH_NAGUMO, ReferenciasFase26.FHN_HOPF)
        assertEquals(0.0, 1 - eq[0] * eq[0] - Neuronas.EPS_FHN * Neuronas.B_FHN, 1e-12)
        assertEquals(MetodoId.BIO_NEURONA_FHN, r.metodo)
    }

    @Test
    fun `FitzHugh-Nagumo con un estimulo oscila en un ciclo limite`() {
        val r = exito(Neuronas.simular(ModeloNeurona.FITZHUGH_NAGUMO, 0.5, 400.0))
        assertTrue(r.valor.disparos.size >= 8)
        assertEquals(false, r.valor.reposoEstable)
        // el periodo es regular en la segunda mitad
        val d = r.valor.disparos.filter { it > 200 }
        val periodos = d.zipWithNext { a, b -> b - a }
        assertTrue(periodos.max() - periodos.min() < 1e-3 * periodos.average(), "$periodos")
    }

    @Test
    fun `errores de entrada`() {
        assertIs<ErrorNumerico.ParametroInvalido>((Neuronas.simular(ModeloNeurona.HODGKIN_HUXLEY, 10.0, -1.0) as Resultado.Fallo).error)
        assertIs<ErrorNumerico.ParametroInvalido>((Neuronas.simular(ModeloNeurona.FITZHUGH_NAGUMO, 1e6, 10.0) as Resultado.Fallo).error)
        assertIs<ErrorNumerico.ParametroInvalido>((Neuronas.barrido(ModeloNeurona.FITZHUGH_NAGUMO, 1.0, 0.0, 5, 10.0) as Resultado.Fallo).error)
        assertIs<ErrorNumerico.ParametroInvalido>((Neuronas.barrido(ModeloNeurona.FITZHUGH_NAGUMO, 0.0, 1.0, 1, 10.0) as Resultado.Fallo).error)
        assertIs<ErrorNumerico.ParametroInvalido>((Neuronas.simular(ModeloNeurona.FITZHUGH_NAGUMO, 0.5, 10.0, doubleArrayOf(1.0)) as Resultado.Fallo).error)
    }
}
