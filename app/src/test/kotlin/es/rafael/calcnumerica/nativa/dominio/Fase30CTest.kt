package es.rafael.calcnumerica.nativa.dominio

import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.Nivel
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test

/**
 * Fase 30C (usabilidad, lenguaje y catálogo): cada módulo dice su tarea en palabras llanas además de sus métodos; la tolerancia lleva su sentido
 * delante («Precisión alta: tolerancia 1e-12»); el veredicto dice cómo se comprobó sin jerga (y sin quitar el nombre técnico); el glosario
 * explica más términos; y la frase de precisión sale en todos los módulos que dan un error estimado o una tolerancia.
 */
class Fase30CTest {
    private val xml = File("src/main/res/values/strings.xml").readText()

    /** El texto de la cadena [nombre] de strings.xml (sin desescapar). */
    private fun cadena(nombre: String): String? = Regex("<string name=\"$nombre\">(.*?)</string>").find(xml)?.groupValues?.get(1)

    @Test
    fun `cada modulo tiene su tarea en palabras llanas, distinta de sus metodos`() {
        val tareas = HashSet<String>()
        for (m in Modulo.entries) {
            val t = cadena(m.claveTarea)
            assertTrue(t != null && t.isNotBlank(), "falta ${m.claveTarea}")
            assertTrue(t.length <= 80, "${m.claveTarea} es demasiado larga: $t")
            assertTrue(t.first().isUpperCase(), "${m.claveTarea} empieza en mayúscula")
            assertTrue(!t.endsWith("."), "${m.claveTarea} sin punto final")
            assertTrue(tareas.add(t), "tarea repetida: $t")
            assertTrue(t != cadena("mod_${m.claveTarea.removePrefix("tarea_")}_desc"), "la tarea no repite los métodos: ${m.name}")
        }
    }

    @Test
    fun `el buscador del catalogo tambien busca en la tarea`() {
        val textos = mapOf(
            Modulo.INTEGRALES.nombre to "Integrales",
            Modulo.INTEGRALES.descripcion to "Reglas compuestas y adaptativos",
            Modulo.INTEGRALES.tarea to "Calcula el área bajo una curva",
        )
        val texto: (Int) -> String = { textos[it] ?: "#$it" }
        assertEquals(listOf(Modulo.INTEGRALES), ListaModulos.visibles(Nivel.AVANZADO, emptySet(), "area bajo", texto))
        // y el buscador de la app (Inicio, Buscar): la tarea va en sus claves
        val indice = IndiceBusqueda.construir(texto, emptyList(), es.rafael.calcnumerica.nativa.sesion.Definiciones(emptyList(), emptyList()))
        assertTrue("Calcula el área bajo una curva" in indice.single { it.tipo == TipoHallazgo.MODULO && it.titulo == "Integrales" }.claves)
    }

    @Test
    fun `la tolerancia lleva su sentido delante`() {
        assertEquals(NivelPrecision.MAXIMA, NivelPrecision.de(1e-15))
        assertEquals(NivelPrecision.ALTA, NivelPrecision.de(1e-12))
        assertEquals(NivelPrecision.ALTA, NivelPrecision.de(1e-10))
        assertEquals(NivelPrecision.MEDIA, NivelPrecision.de(1e-6))
        assertEquals(NivelPrecision.BAJA, NivelPrecision.de(1e-3))
        assertEquals(NivelPrecision.MUY_BAJA, NivelPrecision.de(0.5))
        assertNull(NivelPrecision.de(0.0))
        assertNull(NivelPrecision.de(Double.NaN))
        // del texto del campo: número, con espacios; lo que no es un número, nada (el campo dirá su error al calcular)
        assertEquals(NivelPrecision.ALTA, NivelPrecision.deTexto(" 1e-12 "))
        assertNull(NivelPrecision.deTexto("abc"))
        assertNull(NivelPrecision.deTexto(""))
        // y sus textos, con el valor técnico detrás
        assertEquals("%1\$s: tolerancia %2\$s", cadena("prec_formato"))
        assertEquals("Precisión alta", cadena("prec_alta"))
        for (n in NivelPrecision.entries) assertTrue(cadena(n.clave) != null, n.clave)
        // solo los campos de tolerancia
        assertTrue(NivelPrecision.esTolerancia("Tolerancia absoluta"))
        assertTrue(NivelPrecision.esTolerancia("Tolerancia relativa (por ejemplo 1e-8)"))
        assertTrue(!NivelPrecision.esTolerancia("Tolerancia (ulps)"))
        assertTrue(!NivelPrecision.esTolerancia("Paso h"))
        // el resumen de las opciones plegadas, igual: «Precisión alta: tolerancia relativa 1e-10»; lo demás, como estaba
        val nombre: (NivelPrecision) -> String = { if (it == NivelPrecision.ALTA) "Precisión alta" else it.name }
        assertEquals(
            "Tolerancia absoluta: 0 · Precisión alta: tolerancia relativa 1e-10 · Subdivisiones: 200",
            NivelPrecision.anotar("Tolerancia absoluta: 0 · Tolerancia relativa: 1e-10 · Subdivisiones: 200", nombre),
        )
        assertEquals("Sin opciones", NivelPrecision.anotar("Sin opciones", nombre))
    }

    @Test
    fun `el veredicto dice como se comprobo sin jerga`() {
        assertEquals(Comprobado.SUSTITUYENDO, Comprobado.de("Reevaluación de f(x): Brent"))
        assertEquals(Comprobado.SUSTITUYENDO, Comprobado.de("residuo del sistema"))
        assertEquals(Comprobado.SUSTITUYENDO, Comprobado.de("sustituida en la ecuación"))
        assertEquals(Comprobado.REPITIENDO, Comprobado.de("repetir con tolerancias 10 veces menores"))
        assertEquals(Comprobado.REPITIENDO, Comprobado.de("el trapecio con la mitad de puntos"))
        assertEquals(Comprobado.REPITIENDO, Comprobado.de("Gauss-Legendre de 3 puntos con su propia malla"))
        assertEquals(Comprobado.DERIVANDO, Comprobado.de("la derivada de la primitiva es p"))
        assertEquals(Comprobado.RECOMPONIENDO, Comprobado.de("recomponer los factores da el polinomio exacto"))
        assertEquals(Comprobado.OTRA, Comprobado.de("flujo máximo = capacidad del corte mínimo"))
        // el nombre de otro método: se repitió el cálculo con él
        assertEquals(Comprobado.REPITIENDO, Comprobado.de("Simpson adaptativo"))
        // cada forma, con su texto de «comprobado» y de «sin confirmar», y siempre con el método técnico (%1$s)
        for (c in Comprobado.entries) {
            assertTrue(cadena(c.clave)?.contains("%1\$s") == true, c.clave)
            assertTrue(cadena(c.claveNo)?.contains("%1\$s") == true, c.claveNo)
        }
        assertEquals("comprobado sustituyendo la solución (%1\$s)", cadena("ver_comp_sustituyendo"))
    }

    @Test
    fun `el glosario explica tambien los terminos de los metodos`() {
        fun terminos(t: String) = Glosario.buscar(t).map { it.termino }
        assertEquals(listOf(Glosario.Termino.JACOBIANO, Glosario.Termino.HESSIANA), terminos("Diferencias, jacobiano y hessiana"))
        assertEquals(listOf(Glosario.Termino.AUTOVALOR), terminos("SVD y valores propios"))
        assertEquals(listOf(Glosario.Termino.MINIMOS_CUADRADOS), terminos("ajuste por mínimos cuadrados"))
        assertEquals(listOf(Glosario.Termino.DIFERENCIAS_FINITAS, Glosario.Termino.RICHARDSON), terminos("Diferencias finitas, Richardson"))
        assertEquals(listOf(Glosario.Termino.RIGIDEZ), terminos("eventos y rigidez"))
        assertTrue(Glosario.Termino.entries.size >= 24)
    }

    @Test
    fun `la frase de precision toma la tolerancia del criterio de parada`() {
        assertEquals(Tolerancias(1e-10, null), Tolerancias.de(CriterioParada.ToleranciaAbsoluta(1e-10)))
        assertEquals(Tolerancias(null, 1e-8), Tolerancias.de(CriterioParada.ToleranciaRelativa(1e-8)))
        assertEquals(Tolerancias(1e-12, 1e-6), Tolerancias.de(CriterioParada.ToleranciaCombinada(1e-12, 1e-6)))
        // una tolerancia 0 es «no se usa»: no se dice
        assertEquals(Tolerancias(null, 1e-10), Tolerancias.de(CriterioParada.ToleranciaCombinada(0.0, 1e-10)))
        assertNull(Tolerancias.de(CriterioParada.MetodoDirecto))
        assertNull(Tolerancias.de(CriterioParada.PasosFijos(10)))
        // y se escribe como a mano
        assertEquals("1e-10", toleranciaCompacta("1,00e-10"))
        assertEquals("2,5e-8", toleranciaCompacta("2,50e-8"))
        assertEquals("1,25e-6", toleranciaCompacta("1,25e-6"))
        assertEquals("0,001", toleranciaCompacta("0,001"))
    }
}
