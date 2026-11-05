package es.rafael.calcnumerica.nativa

import android.app.Application
import es.rafael.calcnumerica.nativa.datos.AlmacenRoom
import es.rafael.calcnumerica.nativa.datos.AppDatabase
import es.rafael.calcnumerica.nativa.sesion.SesionCalculo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

/**
 * La aplicación: abre la base de datos y crea LA sesión de cálculo, que carga lo guardado en segundo plano. Las
 * pantallas la comparten (un solo intérprete) a través de [sesion].
 */
class CalculadoraApp : Application() {
    private val ambito = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val base: AppDatabase by lazy { AppDatabase.abrir(this) }

    @Volatile
    lateinit var sesion: SesionCalculo
        private set

    override fun onCreate() {
        super.onCreate()
        sesion = nuevaSesion()
    }

    private fun nuevaSesion(): SesionCalculo = SesionCalculo(almacen = AlmacenRoom(base), esperaCarga = true).also { s -> ambito.launch { s.cargar() } }

    /** Lo usan las pruebas en dispositivo: borra lo guardado y empieza una sesión vacía (como una instalación nueva). */
    fun reiniciarSesionParaPruebas() {
        runBlocking(Dispatchers.IO) { AlmacenRoom(base).borrarTodo() }
        sesion = nuevaSesion()
    }

    /** Como cerrar y volver a abrir la app: una sesión nueva que lee lo guardado (para pruebas). */
    fun reabrirSesionParaPruebas(): SesionCalculo {
        sesion = nuevaSesion()
        return sesion
    }
}
