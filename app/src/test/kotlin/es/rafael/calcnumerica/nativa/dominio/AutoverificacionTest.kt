package es.rafael.calcnumerica.nativa.dominio

import es.rafael.calcnumerica.core.common.AreaReferencia
import es.rafael.calcnumerica.core.common.BateriaReferencias
import es.rafael.calcnumerica.core.common.CasoReferencia
import es.rafael.calcnumerica.nativa.informes.InformeAutoverificacion
import es.rafael.calcnumerica.nativa.informes.TextosInforme
import es.rafael.calcnumerica.nativa.informes.BloqueInforme
import java.io.File
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** «Comprobar este móvil» (21E): la batería de :core más el ejemplo de cada ficha; en la JVM pasa entera, y el PDF lo cuenta. */
class AutoverificacionTest {
    private val fichas: List<Ficha> by lazy { Fichas.leer(File("src/main/res/raw/fichas.json").readText(Charsets.UTF_8)) }

    @Test
    fun `la autoverificacion es la bateria de core mas un caso por ficha con ejemplo y pasa entera en la JVM`() {
        val casos = Autoverificacion.casos(fichas)
        val conEjemplo = fichas.count { it.ejemplo != null }
        assertEquals(BateriaReferencias.casos().size + conEjemplo, casos.size)
        assertEquals(conEjemplo, casos.count { it.area == AreaReferencia.FICHAS })
        assertTrue(conEjemplo >= 100, "$conEjemplo fichas con ejemplo")
        val informe = BateriaReferencias.ejecutar(casos)
        assertTrue(informe.discrepancias.isEmpty(), informe.discrepancias.joinToString("\n") { "${it.caso.descripcion}: ${it.obtenido ?: it.error} frente a ${it.caso.esperado}" })
        assertEquals(casos.size, informe.correctas)
    }

    @Test
    fun `una ficha con el resultado cambiado es exactamente una discrepancia y el PDF la lista`() {
        val casos = Autoverificacion.casosFichas(fichas)
        val k = casos.indexOfFirst { it.descripcion == "BISECCION" }
        val bueno = casos[k]
        val malo = CasoReferencia(bueno.area, bueno.descripcion, bueno.esperado.map { it + 1.0 }, bueno.tolerancia, bueno.calcular)
        val informe = BateriaReferencias.ejecutar(casos.toMutableList().also { it[k] = malo })
        assertEquals(listOf("BISECCION"), informe.discrepancias.map { it.caso.descripcion })
        val t = TextosInforme { id, args -> "$id:${args.joinToString("|")}" }
        val pdf = InformeAutoverificacion.modelo(informe, "Móvil de prueba", t, "17/11/2026 20:00")
        val tabla = pdf.bloques.filterIsInstance<BloqueInforme.Tabla>().single()
        assertEquals(1, tabla.filas.size)
        assertEquals(5, tabla.columnas.size)
        // sin discrepancias: sin tabla
        val limpio = InformeAutoverificacion.modelo(BateriaReferencias.ejecutar(casos), "Móvil de prueba", t, "17/11/2026 20:00")
        assertTrue(limpio.bloques.none { it is BloqueInforme.Tabla })
    }
}
