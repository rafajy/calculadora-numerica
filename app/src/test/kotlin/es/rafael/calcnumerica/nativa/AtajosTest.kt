package es.rafael.calcnumerica.nativa

import es.rafael.calcnumerica.nativa.dominio.Modulo
import es.rafael.calcnumerica.nativa.plataforma.Atajos
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Fase 28H: los accesos directos estáticos (`res/xml-v25/atajos.xml`) apuntan a la actividad de esta app con la ruta de un módulo que existe, y la
 * actividad los declara en el manifiesto. Una ruta que no es de un módulo no se abre.
 */
class AtajosTest {
    @Test
    fun `los accesos estaticos abren Raices e Integrales en esta app`() {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File("src/main/res/xml-v25/atajos.xml"))
        val atajos = doc.getElementsByTagName("shortcut")
        assertEquals(2, atajos.length)
        val rutas = (0 until atajos.length).map { i ->
            val intent = (atajos.item(i) as org.w3c.dom.Element).getElementsByTagName("intent").item(0) as org.w3c.dom.Element
            assertEquals("es.rafael.calcnumerica.nativa", intent.getAttribute("android:targetPackage"))
            assertEquals(MainActivity::class.java.name, intent.getAttribute("android:targetClass"))
            val extra = intent.getElementsByTagName("extra").item(0) as org.w3c.dom.Element
            assertEquals(Atajos.EXTRA_RUTA, extra.getAttribute("android:name"))
            extra.getAttribute("android:value")
        }
        assertEquals(listOf(Modulo.RAICES, Modulo.INTEGRALES), rutas.map { Atajos.moduloDe(it) })
        assertTrue("@xml/atajos" in File("src/main/AndroidManifest.xml").readText())
    }

    @Test
    fun `solo se abren las rutas de los modulos`() {
        assertEquals(Modulo.FOURIER, Atajos.moduloDe("fourier"))
        assertNull(Atajos.moduloDe("calculadora")) // la pantalla de inicio no es un acceso
        assertNull(Atajos.moduloDe("ajustes"))
        assertNull(Atajos.moduloDe("docente?metodo=BISECCION"))
        assertNull(Atajos.moduloDe(null))
    }
}
