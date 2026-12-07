package es.rafael.calcnumerica.nativa

import android.app.Application
import es.rafael.calcnumerica.nativa.datos.AlmacenEnMemoria
import es.rafael.calcnumerica.nativa.datos.CopiaRecuperacion
import es.rafael.calcnumerica.nativa.sesion.SesionCalculo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * La aplicación en la web: LA sesión de cálculo, como `CalculadoraApp` en Android. Las pantallas la encuentran igual:
 * `LocalContext.current.applicationContext as CalculadoraApp`. Los datos, por ahora en memoria (fase W4: en el navegador).
 */
class CalculadoraApp : Application() {
    private val ambito = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val sesion: SesionCalculo = SesionCalculo(almacen = AlmacenEnMemoria(), esperaCarga = true, copias = CopiaRecuperacion())
        .also { s -> ambito.launch { s.cargar() } }

    /** El recorrido con globos (uno para toda la app). */
    val recorrido = es.rafael.calcnumerica.nativa.ui.recorrido.EstadoRecorrido()

    /** Los ajustes que en la web empiezan distinto que en el móvil: los campos se escriben con el teclado del sistema. */
    suspend fun aplicarAjustesDeNavegador() {
        sesion.cambiarAjustes { it.copy(tecladoAppEnModulos = false) }
    }
}
