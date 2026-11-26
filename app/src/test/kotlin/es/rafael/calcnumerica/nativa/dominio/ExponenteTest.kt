package es.rafael.calcnumerica.nativa.dominio

import es.rafael.calcnumerica.nativa.datos.AjustesApp
import es.rafael.calcnumerica.nativa.datos.Paleta
import org.junit.Test
import kotlin.test.assertEquals

/** Fase 29A: el exponente como potencia de 10 (solo lo que se ve) y los ajustes nuevos (paleta, exponente y qué hace un ejemplo). */
class ExponenteTest {
    private fun p(s: String) = FormatoNumeros.conPotencias(s)

    @Test
    fun `los numeros en notacion E pasan a potencia de 10`() {
        assertEquals("1,5×10⁻⁸", p("1,5E-8"))
        assertEquals("1,0×10⁻⁵", p("1,0E-5"))
        assertEquals("2×10⁵", p("2e+05"))
        assertEquals("6.02214076×10²³", p("6.02214076E23")) // la mantisa no cambia (su separador es el del texto)
        assertEquals("1,23457×10⁻⁵", p("1,23457e-05"))
        assertEquals("3", p("3E0"))
        assertEquals("−4,5×10¹²", p("−4,5E12"))
    }

    @Test
    fun `dentro de un texto solo se cambian los numeros`() {
        assertEquals("error ≈ 2,1×10⁻¹⁶ · iteraciones: 7", p("error ≈ 2,1E-16 · iteraciones: 7"))
        assertEquals("[1×10⁻³, 2,5×10⁻³]", p("[1e-3, 2,5e-3]"))
        // no son números en notación E: nombres, hexadecimal, e sola, la constante e, exp
        assertEquals("x1e2 + 0x1E5", p("x1e2 + 0x1E5"))
        assertEquals("2e + e^2 + exp(-x)", p("2e + e^2 + exp(-x)"))
        assertEquals("tabla 201×3 (t, θ, θ′)", p("tabla 201×3 (t, θ, θ′)"))
        assertEquals("sin cambios", p("sin cambios"))
    }

    @Test
    fun `los ajustes nuevos se guardan y se leen`() {
        val a = AjustesApp(paleta = Paleta.TINTA_AMBAR, ejemploCalcula = true, formato = FormatoNumeros(exponente = Exponente.POTENCIA), graficasEnCarrusel = false, catalogoPorCampo = true)
        assertEquals(a, AjustesApp.desde(a.aClaves()))
        // cada paleta (también las tres añadidas tras el piloto) se guarda y se lee
        for (p in Paleta.entries) assertEquals(p, AjustesApp.desde(AjustesApp(paleta = p).aClaves()).paleta)
        // por omisión: azul pizarra, «rellena», E y gráficas en carrusel
        val d = AjustesApp.desde(emptyMap())
        assertEquals(Paleta.AZUL_PIZARRA, d.paleta)
        assertEquals(false, d.ejemploCalcula)
        assertEquals(Exponente.E, d.formato.exponente)
        assertEquals(true, d.graficasEnCarrusel)
        assertEquals(false, d.catalogoPorCampo)
        // lo que no se entiende se lee como el valor por omisión
        val raro = AjustesApp.desde(mapOf(AjustesApp.PALETA to "ROSA", AjustesApp.EJEMPLO to "quizá", AjustesApp.EXPONENTE to "x", AjustesApp.GRAFICAS to "en fila"))
        assertEquals(d, raro)
    }
}
