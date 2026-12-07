package es.rafael.calcnumerica.nativa

import android.app.Application
import es.rafael.calcnumerica.nativa.datos.AlmacenRoom
import es.rafael.calcnumerica.nativa.datos.AppDatabase
import es.rafael.calcnumerica.nativa.datos.CopiaRecuperacion
import es.rafael.calcnumerica.nativa.sesion.SesionCalculo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File

/**
 * La aplicación en ordenador: abre la base de datos (en `~/.calculadora-numerica`) y crea LA sesión de cálculo, como `CalculadoraApp` en
 * Android. Las pantallas la encuentran igual: `LocalContext.current.applicationContext as CalculadoraApp`.
 */
class CalculadoraApp : Application() {
    private val ambito = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val base: AppDatabase by lazy { AppDatabase.abrir(File(filesDir, AppDatabase.NOMBRE)) }

    val sesion: SesionCalculo = SesionCalculo(almacen = AlmacenRoom(base), esperaCarga = true, copias = CopiaRecuperacion(File(filesDir, "recuperacion")))
        .also { s -> ambito.launch { s.cargar() } }

    /** El recorrido con globos (uno para toda la app). */
    val recorrido = es.rafael.calcnumerica.nativa.ui.recorrido.EstadoRecorrido()

    /**
     * Los ajustes que en ordenador empiezan distinto que en el móvil, aplicados UNA vez (la primera que se abre la versión de ordenador con estos
     * datos; lo recuerda el archivo `ajustes-ordenador`): los campos de los módulos se escriben con el teclado físico, sin el teclado de la app
     * (que sigue en Ajustes para quien lo quiera, y entonces se respeta). Se llama con la sesión ya cargada.
     */
    suspend fun aplicarAjustesDeOrdenador() {
        val hecho = File(filesDir, "ajustes-ordenador")
        if (hecho.exists()) return
        sesion.cambiarAjustes { it.copy(tecladoAppEnModulos = false) }
        runCatching { hecho.writeText("tecladoAppEnModulos=false\n") }
    }

    /** Cierra la base de datos (al salir, y en las pruebas antes de volver a abrir los mismos datos). */
    fun cerrar() {
        base.close()
    }
}
