package es.rafael.calcnumerica.nativa

import android.content.pm.PackageManager
import android.content.pm.PermissionInfo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import es.rafael.calcnumerica.nativa.plataforma.leerInfoEntorno
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import org.junit.Test
import org.junit.runner.RunWith

/**
 * El manifiesto FUSIONADO (con lo que añadan las librerías) cumple la norma de CLAUDE.md: app 100 %
 * offline, sin INTERNET ni permisos peligrosos. Hay un permiso propio de AndroidX Core
 * (`<appId>.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`) que es de nivel firma y solo protege receptores internos.
 */
@RunWith(AndroidJUnit4::class)
class PermisosEnDispositivoTest {
    private val contexto get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun laAplicacionInstaladaNoSolicitaPermisosAjenos() {
        val info = leerInfoEntorno(contexto)
        assertEquals("es.rafael.calcnumerica.nativa", info.applicationId)
        assertEquals(emptyList(), info.permisosAjenos, "permisos ajenos solicitados (INTERNET, cámara, ubicación…)")
        assertFalse("android.permission.INTERNET" in info.permisos)
    }

    @Suppress("DEPRECATION")
    @Test
    fun losPermisosPropiosSonDeNivelFirma() {
        val paquete = contexto.packageManager.getPackageInfo(contexto.packageName, PackageManager.GET_PERMISSIONS)
        for (declarado in paquete.permissions ?: emptyArray()) {
            assertEquals(
                PermissionInfo.PROTECTION_SIGNATURE,
                declarado.protectionLevel and PermissionInfo.PROTECTION_MASK_BASE,
                "${declarado.name} debe ser de nivel firma",
            )
        }
    }
}
