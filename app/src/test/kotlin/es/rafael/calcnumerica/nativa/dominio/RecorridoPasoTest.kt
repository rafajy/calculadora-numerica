package es.rafael.calcnumerica.nativa.dominio

import es.rafael.calcnumerica.nativa.dominio.Recorrido.Paso
import kotlin.test.assertEquals
import org.junit.Test

/**
 * Hallado en el móvil tras los lotes 5 y 6: a veces había que pulsar «Siguiente» varias veces. El paso se guardaba como una posición en la lista
 * de pasos, que se rehace cada vez que un elemento señalado aparece o desaparece: si la lista crecía entre dos toques, la posición nueva volvía
 * a caer en el mismo paso. Ahora se guarda el paso mismo.
 */
class RecorridoPasoTest {
    private val barra = setOf("barra_inicio", "barra_calculadora", "boton_modulos", "barra_mis_datos", "barra_buscar", "boton_perfil")

    @Test
    fun `Siguiente va siempre al paso posterior al que se ve, aunque aparezcan elementos nuevos`() {
        // se ve «Módulos»; antes del toque aparecen el editor y Calcular (que van antes en el orden): sigue «Mis datos», no se repite «Módulos»
        val ahora = barra + "editor_propio" + "boton_calcular_abajo"
        assertEquals(Paso.MIS_DATOS, Recorrido.siguiente(Paso.MODULOS, ahora))
        // y si desaparece el siguiente, se salta al que haya
        assertEquals(Paso.BUSCAR, Recorrido.siguiente(Paso.MODULOS, ahora - "barra_mis_datos"))
        // el último siempre es el cierre
        assertEquals(Paso.FIN, Recorrido.siguiente(Paso.MAS, barra))
        assertEquals(null, Recorrido.siguiente(Paso.FIN, barra))
    }

    @Test
    fun `se ve el paso guardado si su elemento esta y si no el siguiente que lo este`() {
        assertEquals(Paso.MODULOS, Recorrido.visible(Paso.MODULOS, barra))
        assertEquals(Paso.MODULOS, Recorrido.visible(Paso.EDITOR, barra))
        assertEquals(Paso.FIN, Recorrido.visible(Paso.INICIO, emptySet()))
    }

    @Test
    fun `cada toque cambia de paso y el recorrido entero pasa por todos los disponibles una vez`() {
        val disponibles = barra + "editor_propio"
        val vistos = generateSequence(Recorrido.visible(Paso.INICIO, disponibles)) { Recorrido.siguiente(it, disponibles) }.toList()
        assertEquals(Recorrido.pasos(disponibles), vistos)
    }
}
