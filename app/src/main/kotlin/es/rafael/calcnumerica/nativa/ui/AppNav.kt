package es.rafael.calcnumerica.nativa.ui

import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import es.rafael.calcnumerica.nativa.dominio.RUTA_CALCULADORA
import es.rafael.calcnumerica.nativa.dominio.RUTA_DIAGNOSTICO
import es.rafael.calcnumerica.nativa.dominio.RUTA_VARIABLES
import es.rafael.calcnumerica.nativa.ui.calculadora.CalculadoraScreen
import es.rafael.calcnumerica.nativa.ui.diagnostico.DiagnosticoScreen
import es.rafael.calcnumerica.nativa.ui.diagnostico.EntornoScreen
import es.rafael.calcnumerica.nativa.ui.modulos.CatalogoScreen
import es.rafael.calcnumerica.nativa.ui.variables.VariablesFuncionesScreen

object Rutas {
    const val CALCULADORA = RUTA_CALCULADORA
    const val CATALOGO = "catalogo"
    const val DIAGNOSTICO = RUTA_DIAGNOSTICO
    const val VARIABLES = RUTA_VARIABLES
    const val ENTORNO = "entorno"
}

/**
 * Navegación de la aplicación. El botón Atrás del sistema lo gestiona NavHost: en una pantalla interior
 * vuelve a la anterior, y en la raíz cierra la aplicación.
 */
@Composable
fun AppNav(navController: NavHostController = rememberNavController()) {
    NavHost(navController = navController, startDestination = Rutas.CALCULADORA) {
        composable(Rutas.CALCULADORA) {
            CalculadoraScreen(onModulos = { navController.navigate(Rutas.CATALOGO) })
        }
        composable(Rutas.CATALOGO) {
            CatalogoScreen(
                onVolver = { navController.popBackStack() },
                onAbrir = { ruta -> if (ruta == Rutas.CALCULADORA) navController.popBackStack(Rutas.CALCULADORA, false) else navController.navigate(ruta) },
            )
        }
        composable(Rutas.VARIABLES) {
            VariablesFuncionesScreen(
                onVolver = { navController.popBackStack() },
                onInsertado = { navController.popBackStack(Rutas.CALCULADORA, false) }, // «Insertar» vuelve a la calculadora
            )
        }
        composable(Rutas.DIAGNOSTICO) {
            DiagnosticoScreen(onEntorno = { navController.navigate(Rutas.ENTORNO) })
        }
        composable(Rutas.ENTORNO) {
            EntornoScreen(onVolver = { navController.popBackStack() })
        }
    }
}
