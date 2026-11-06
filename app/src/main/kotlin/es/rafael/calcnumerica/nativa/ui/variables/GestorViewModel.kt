package es.rafael.calcnumerica.nativa.ui.variables

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.nativa.sesion.Definiciones
import es.rafael.calcnumerica.nativa.sesion.Duplicado
import es.rafael.calcnumerica.nativa.sesion.SesionCalculo
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** Gestor de variables y funciones: lo que se ve es la sesión compartida; cada acción termina guardada. */
class GestorViewModel(private val sesion: SesionCalculo = SesionCalculo()) : ViewModel() {
    val definiciones: StateFlow<Definiciones> = sesion.definiciones

    /** Pide al módulo Gráficos que dibuje la función [f] (lo hace al abrirse). */
    fun pedirGrafica(f: es.rafael.calcnumerica.nativa.sesion.FuncionVista) = sesion.pedirGrafica(es.rafael.calcnumerica.nativa.sesion.SolicitudGrafica.de(f))

    /** Crea o redefine con texto (`a = 3`, `f(x) = x^2`). [alTerminar] recibe el error o `null`. */
    fun definir(texto: String, alTerminar: (ErrorNumerico?) -> Unit) {
        viewModelScope.launch { alTerminar(sesion.definir(texto)) }
    }

    /** Elimina; si otras definiciones la usan, el error lo explica y no se borra. */
    fun eliminar(nombre: String, alTerminar: (ErrorNumerico?) -> Unit) {
        viewModelScope.launch { alTerminar(sesion.eliminar(nombre)) }
    }

    fun duplicar(nombre: String, alTerminar: (Duplicado) -> Unit = {}) {
        viewModelScope.launch { alTerminar(sesion.duplicar(nombre)) }
    }

    /** Guarda [valor] a precisión completa (p. ej. un CSV importado). [alTerminar] recibe el error o `null`. */
    fun guardarComoVariable(nombre: String, valor: es.rafael.calcnumerica.core.common.Valor, alTerminar: (ErrorNumerico?) -> Unit) {
        viewModelScope.launch { alTerminar(sesion.guardarComoVariable(nombre, valor)) }
    }

    fun nombreSugerido(base: String): String = sesion.nombreLibre(base)

    /** Pide insertar [texto] en el editor de la calculadora (la pantalla vuelve a ella). */
    fun insertar(texto: String) = sesion.pedirInsercion(texto)
}
