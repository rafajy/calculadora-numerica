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
}
