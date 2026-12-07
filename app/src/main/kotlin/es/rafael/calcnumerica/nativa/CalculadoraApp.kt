package es.rafael.calcnumerica.nativa

import es.rafael.calcnumerica.nativa.plataforma.DespachadorES
import es.rafael.calcnumerica.core.plataforma.Volatil
import android.app.Application
import es.rafael.calcnumerica.core.common.Nivel
import es.rafael.calcnumerica.nativa.datos.AlmacenRoom
import es.rafael.calcnumerica.nativa.datos.AppDatabase
import es.rafael.calcnumerica.nativa.datos.CopiaRecuperacion
import es.rafael.calcnumerica.nativa.sesion.SesionCalculo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import java.io.File

/**
 * La aplicación: abre la base de datos y crea LA sesión de cálculo, que carga lo guardado en segundo plano. Las
 * pantallas la comparten (un solo intérprete) a través de [sesion].
 */
class CalculadoraApp : Application() {
    private val ambito = CoroutineScope(SupervisorJob() + DespachadorES)
    private val base: AppDatabase by lazy { AppDatabase.abrir(this) }

    @Volatil
    lateinit var sesion: SesionCalculo
        private set

    /** Fase 30B: el recorrido con globos (uno para toda la app: lo abren la bienvenida, Inicio y Ajustes, y lo enseña `MainActivity`). */
    val recorrido = es.rafael.calcnumerica.nativa.ui.recorrido.EstadoRecorrido()

    override fun onCreate() {
        super.onCreate()
        sesion = nuevaSesion()
        vigilarFavoritosDelWidget()
    }

    /** Fase 30G: el widget de la pantalla de inicio lleva los favoritos del proyecto abierto (y el estilo): se repinta cada vez que cambian. */
    private fun vigilarFavoritosDelWidget() {
        ambito.launch {
            sesion.favoritos.collect { es.rafael.calcnumerica.nativa.widget.WidgetCalculadora.actualizarTodos(this@CalculadoraApp) }
        }
        // propuestas de A (A-035): y cuando cambia el estilo (Actual o Atlas), que da los colores de sus fondos
        ambito.launch {
            sesion.ajustes.map { it.estilo }.distinctUntilChanged().collect { es.rafael.calcnumerica.nativa.widget.WidgetCalculadora.actualizarTodos(this@CalculadoraApp) }
        }
    }

    private fun nuevaSesion(): SesionCalculo = SesionCalculo(almacen = AlmacenRoom(base), esperaCarga = true, copias = CopiaRecuperacion(File(filesDir, "recuperacion"))).also { s -> ambito.launch { s.cargar() } }

    /** Lo usan las pruebas en dispositivo: borra lo guardado y empieza una sesión vacía (como una instalación nueva), con el proyecto en el [nivel] pedido. */
    fun reiniciarSesionParaPruebas(nivel: Nivel = Nivel.SIMPLE) {
        runBlocking(DespachadorES) {
            val almacen = AlmacenRoom(base)
            almacen.borrarTodo()
            for (p in almacen.proyectos()) almacen.guardarNivel(p.id, nivel)
            File(filesDir, "recuperacion").deleteRecursively()
        }
        sesion = nuevaSesion()
    }

    /** Como cerrar y volver a abrir la app: una sesión nueva que lee lo guardado (para pruebas). */
    fun reabrirSesionParaPruebas(): SesionCalculo {
        sesion = nuevaSesion()
        return sesion
    }
}
