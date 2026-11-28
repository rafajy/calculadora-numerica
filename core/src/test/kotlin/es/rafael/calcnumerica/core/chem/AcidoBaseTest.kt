package es.rafael.calcnumerica.core.chem

import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.testutil.CasosDeEscala
import es.rafael.calcnumerica.core.testutil.ReferenciasFase26b as ref
import kotlin.math.abs
import kotlin.math.log10
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Fase 26F (PQ02): equilibrio ácido-base y valoraciones. Validación del fichero: HCl 0,01 M da pH 2; ácido acético 0,1 M (Ka = 1,8e-5) da
 * 2,875; tampón equimolar: pH = pKa con la corrección exacta de Kw; HCl 1e-8 M da 6,978 y no 8; H₃PO₄ con sus tres pKa; valoración de HCl con
 * NaOH: equivalencia en V = C·V₀/C′ y pH 7; las especiaciones suman 1. Las referencias, del balance de carga resuelto con mpmath a 50 dígitos
 * (tools/referencia/fase26b.py).
 */
class AcidoBaseTest {
    private fun <V : ConSalidas> exito(r: Resultado<V>) = assertIs<Resultado.Exito<V>>(r, r.toString())
    private fun error(r: Resultado<*>): ErrorNumerico = assertIs<Resultado.Fallo>(r, r.toString()).error
    private fun c(texto: String) = exito(AcidoBase.leer(texto)).valor.componentes

    private val casos = listOf(
        "ácido fuerte, 0.01",
        "ácido fuerte, 1e-8",
        "ácido, 0.1, ${-log10(1.8e-5)}",
        "ácido, 0.1, 4.76\nsal de ácido, 0.1, 4.76",
        "ácido, 0.1, 2.15, 7.20, 12.35",
        "base, 0.1, 9.25",
        "sal de ácido, 0.05, 6.35, 10.33",
        "sal de base, 0.1, 9.25",
        "base fuerte, 1e-3",
    )

    @Test
    fun `el pH de cada caso coincide con mpmath`() {
        for ((k, texto) in casos.withIndex()) {
            val r = exito(AcidoBase.ph(c(texto)))
            assertEquals(MetodoId.QUIM_PH, r.metodo)
            assertEquals(ref.PH[k], r.valor.ph, 1e-11, texto)
            assertTrue(r.comprobacion!!.superada, texto)
        }
        // los valores del fichero
        assertEquals(2.0, exito(AcidoBase.ph(c(casos[0]))).valor.ph, 1e-9)
        assertEquals(2.875, exito(AcidoBase.ph(c(casos[2]))).valor.ph, 5e-4)
        assertEquals(6.978, exito(AcidoBase.ph(c(casos[1]))).valor.ph, 5e-4)
        // tampón equimolar: pH = pKa salvo la corrección de [H⁺] y [OH⁻] (menos de 1e-3 aquí)
        assertEquals(4.76, exito(AcidoBase.ph(c(casos[3]))).valor.ph, 1e-3)
    }

    @Test
    fun `las fracciones de cada sistema suman 1 y el fosforico tiene sus tres pKa`() {
        val e = exito(AcidoBase.ph(c("ácido, 0.1, 2.15, 7.20, 12.35\nbase, 0.02, 9.25"))).valor
        for (sistema in e.especies.groupBy { it.sistema }.values) assertEquals(1.0, sistema.sumOf { it.fraccion }, 1e-14)
        // en pH = pKa₂ las dos formas H₂PO₄⁻ y HPO₄²⁻ son iguales
        val curvas = AcidoBase.especiacion(c("ácido, 1, 2.15, 7.20, 12.35")[0])
        for (pka in doubleArrayOf(2.15, 7.20, 12.35)) {
            val f = AcidoBase.fracciones(doubleArrayOf(2.15, 7.20, 12.35), pka)
            val j = doubleArrayOf(2.15, 7.20, 12.35).indexOfFirst { it == pka }
            assertEquals(f[j], f[j + 1], 1e-3)
        }
        assertEquals(4, curvas.fracciones.size)
        for (k in curvas.ph.indices) assertEquals(1.0, curvas.fracciones.sumOf { it[k] }, 1e-14)
    }

    @Test
    fun `valoracion de HCl con NaOH equivalencia en C V0 sobre C prima y pH 7`() {
        val v = exito(AcidoBase.valorar(c("ácido fuerte, 0.1"), 25.0, c("base fuerte, 0.08")[0], 60.0, 241)).valor
        assertEquals(MetodoId.QUIM_VALORACION, exito(AcidoBase.valorar(c("ácido fuerte, 0.1"), 25.0, c("base fuerte, 0.08")[0], 60.0, 241)).metodo)
        assertEquals(1, v.equivalencias.size)
        assertEquals(0.1 * 25 / 0.08, v.equivalencias[0].volumen, 1e-6 * 31.25)
        assertEquals(7.0, v.equivalencias[0].ph, 1e-5)
        // el pH en la equivalencia exacta es 7 (pKw = 14)
        assertEquals(7.0, AcidoBase.phValoracion(c("ácido fuerte, 0.1"), 25.0, c("base fuerte, 0.08")[0], 31.25), 1e-9)
    }

    @Test
    fun `valoraciones de un acido debil y del fosforico frente a mpmath`() {
        val a = exito(AcidoBase.valorar(c("ácido, 0.1, 4.76"), 25.0, c("base fuerte, 0.1")[0], 50.0, 201)).valor
        assertEquals(1, a.equivalencias.size)
        assertEquals(ref.VALORACION_ACETICO[0], a.equivalencias[0].volumen, 1e-5)
        assertEquals(ref.VALORACION_ACETICO[1], AcidoBase.phValoracion(c("ácido, 0.1, 4.76"), 25.0, c("base fuerte, 0.1")[0], 25.0), 1e-10)
        // a mitad de camino, pH ≈ pKa
        assertEquals(4.76, AcidoBase.phValoracion(c("ácido, 0.1, 4.76"), 25.0, c("base fuerte, 0.1")[0], 12.5), 2e-3)
        val f = exito(AcidoBase.valorar(c("ácido, 0.1, 2.15, 7.20, 12.35"), 10.0, c("base fuerte, 0.1")[0], 35.0, 351)).valor
        // el tercer protón (pKa 12,35) no da salto visible: dos equivalencias
        assertEquals(2, f.equivalencias.size, f.equivalencias.toString())
        assertEquals(ref.VALORACION_FOSFORICO[0], f.equivalencias[0].volumen, 1e-4)
        assertEquals(ref.VALORACION_FOSFORICO[1], f.equivalencias[1].volumen, 1e-4)
    }

    @Test
    fun `escala de los volumenes`() {
        CasosDeEscala.paraCadaEscala { s ->
            val v = exito(AcidoBase.valorar(c("ácido, 0.1, 4.76"), 25.0 * s, c("base fuerte, 0.1")[0], 50.0 * s, 201)).valor
            assertEquals(1.0, v.equivalencias[0].volumen / (ref.VALORACION_ACETICO[0] * s), 1e-6)
        }
    }

    @Test
    fun `lectura de los componentes y errores`() {
        val l = c("# un tampón\nÁcido, 0.1, 4.76   # acético\nsal de acido; 0.1; 4.76\nBASE FUERTE 0.01")
        assertEquals(listOf(TipoComponente.ACIDO, TipoComponente.SAL_ACIDO, TipoComponente.BASE_FUERTE), l.map { it.tipo })
        assertIs<ErrorNumerico.ParametroInvalido>(error(AcidoBase.leer("vinagre, 0.1")))
        assertIs<ErrorNumerico.ParametroInvalido>(error(AcidoBase.leer("ácido, 0.1")))
        assertIs<ErrorNumerico.ParametroInvalido>(error(AcidoBase.leer("ácido, -0.1, 4")))
        assertIs<ErrorNumerico.ParametroInvalido>(error(AcidoBase.leer("ácido, 0.1, 1, 2, 3, 4, 5")))
        assertIs<ErrorNumerico.ParametroInvalido>(error(AcidoBase.leer("ácido, 0.1, 7, 4")))
        assertIs<ErrorNumerico.ParametroInvalido>(error(AcidoBase.leer("")))
        // una valoración con un titulante que no es ácido ni base fuerte también vale (base débil), pero el volumen debe ser positivo
        assertIs<ErrorNumerico.ParametroInvalido>(error(AcidoBase.valorar(c("ácido fuerte, 0.1"), 0.0, c("base fuerte, 0.1")[0], 10.0, 100)))
        assertTrue(abs(exito(AcidoBase.ph(c("ácido fuerte, 0"))).valor.ph - 7.0) < 1e-12)
    }
}
