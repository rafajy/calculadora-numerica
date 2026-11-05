package es.rafael.calcnumerica.nativa

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * App 100 % offline y sin permisos (CLAUDE.md). Esta prueba mira el manifiesto de origen; la
 * comprobación del manifiesto FUSIONADO (que incluye lo que añadan las librerías) está en
 * PermisosEnDispositivoTest, que se ejecuta en el móvil o emulador.
 */
class ManifiestoTest {
    private val manifiesto = File("src/main/AndroidManifest.xml")

    @Test
    fun `el manifiesto de origen no declara ningun permiso`() {
        assertTrue("no se encuentra ${manifiesto.absolutePath}", manifiesto.exists())
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(manifiesto)
        val permisos = (0 until doc.getElementsByTagName("uses-permission").length).map {
            doc.getElementsByTagName("uses-permission").item(it).attributes.getNamedItem("android:name").nodeValue
        }
        assertEquals("el manifiesto no debe pedir permisos", emptyList<String>(), permisos)
        assertEquals(0, doc.getElementsByTagName("uses-permission-sdk-23").length)
    }

    @Test
    fun `no se permiten copias de seguridad automaticas`() {
        val texto = manifiesto.readText()
        assertTrue("android:allowBackup=\"false\"" in texto)
    }
}
