package es.rafael.calcnumerica.nativa

import android.app.Application
import es.rafael.calcnumerica.nativa.datos.AlmacenWeb
import es.rafael.calcnumerica.nativa.datos.CopiaRecuperacion
import es.rafael.calcnumerica.nativa.sesion.SesionCalculo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * La aplicación en la web: LA sesión de cálculo, como `CalculadoraApp` en Android. Las pantallas la encuentran igual:
 * `LocalContext.current.applicationContext as CalculadoraApp`. Los datos se guardan en el navegador ([AlmacenWeb]).
 */
class CalculadoraApp : Application() {
    private val ambito = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val sesion: SesionCalculo = SesionCalculo(almacen = AlmacenWeb(), esperaCarga = true, copias = CopiaRecuperacion())
        .also { s -> ambito.launch { s.cargar() } }

    /** El recorrido con globos (uno para toda la app). */
    val recorrido = es.rafael.calcnumerica.nativa.ui.recorrido.EstadoRecorrido()

    /**
     * Los ajustes que en la web empiezan distinto que en el móvil, aplicados UNA vez (lo recuerda el navegador): los campos se escriben con
     * el teclado del sistema. Si luego se vuelve a encender el de la app en Ajustes, se respeta.
     */
    suspend fun aplicarAjustesDeNavegador() {
        if (es.rafael.calcnumerica.nativa.web.Navegador.Almacen.leer(MARCA_AJUSTES) != null) return
        sesion.cambiarAjustes { it.copy(tecladoAppEnModulos = false) }
        runCatching { es.rafael.calcnumerica.nativa.web.Navegador.Almacen.escribir(MARCA_AJUSTES, "tecladoAppEnModulos=false") }
    }

    companion object {
        const val MARCA_AJUSTES = "calculadora/ajustes-web"
    }
}
