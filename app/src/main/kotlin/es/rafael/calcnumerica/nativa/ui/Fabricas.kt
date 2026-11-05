package es.rafael.calcnumerica.nativa.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import es.rafael.calcnumerica.nativa.CalculadoraApp
import es.rafael.calcnumerica.nativa.sesion.SesionCalculo

/** Crea (o recupera) un ViewModel que recibe la sesión de cálculo de la aplicación. */
@Composable
inline fun <reified VM : ViewModel> viewModelConSesion(crossinline crear: (SesionCalculo) -> VM): VM {
    val app = LocalContext.current.applicationContext as CalculadoraApp
    return viewModel(factory = viewModelFactory { initializer { crear(app.sesion) } })
}
