package es.rafael.calcnumerica.nativa.ui

import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import es.rafael.calcnumerica.nativa.ui.diagnostico.DiagnosticoScreen
import es.rafael.calcnumerica.nativa.ui.diagnostico.EntornoScreen

object Rutas {
    const val DIAGNOSTICO = "diagnostico"
    const val ENTORNO = "entorno"
}

/**
 * Navegación de la aplicación. El botón Atrás del sistema lo gestiona NavHost: en una pantalla interior
 * vuelve a la anterior, y en la raíz cierra la aplicación.
 */
@Composable
fun AppNav(navController: NavHostController = rememberNavController()) {
    NavHost(navController = navController, startDestination = Rutas.DIAGNOSTICO) {
        composable(Rutas.DIAGNOSTICO) {
            DiagnosticoScreen(onEntorno = { navController.navigate(Rutas.ENTORNO) })
        }
        composable(Rutas.ENTORNO) {
            EntornoScreen(onVolver = { navController.popBackStack() })
        }
    }
}
