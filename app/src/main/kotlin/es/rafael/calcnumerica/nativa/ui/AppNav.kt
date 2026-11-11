package es.rafael.calcnumerica.nativa.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import es.rafael.calcnumerica.nativa.dominio.RUTA_CALCULADORA
import es.rafael.calcnumerica.nativa.dominio.RUTA_DIAGNOSTICO
import es.rafael.calcnumerica.nativa.dominio.RUTA_PROYECTOS
import es.rafael.calcnumerica.nativa.dominio.RUTA_DERIVADAS
import es.rafael.calcnumerica.nativa.dominio.RUTA_GRAFICOS
import es.rafael.calcnumerica.nativa.dominio.RUTA_ALGEBRA_MAS
import es.rafael.calcnumerica.nativa.dominio.RUTA_SISTEMAS
import es.rafael.calcnumerica.nativa.dominio.RUTA_NO_LINEALES
import es.rafael.calcnumerica.nativa.dominio.RUTA_OPTIMIZACION
import es.rafael.calcnumerica.nativa.dominio.RUTA_INTERPOLACION
import es.rafael.calcnumerica.nativa.dominio.RUTA_EDO
import es.rafael.calcnumerica.nativa.dominio.RUTA_CONTORNO
import es.rafael.calcnumerica.nativa.dominio.RUTA_MULTIPLES
import es.rafael.calcnumerica.nativa.dominio.RUTA_GRAFICOS_3D
import es.rafael.calcnumerica.nativa.dominio.RUTA_CONVERSOR
import es.rafael.calcnumerica.nativa.dominio.RUTA_CUADERNO
import es.rafael.calcnumerica.nativa.dominio.RUTA_COMPARACIONES
import es.rafael.calcnumerica.nativa.dominio.RUTA_DOCENTE
import es.rafael.calcnumerica.nativa.dominio.RUTA_PRACTICAS
import es.rafael.calcnumerica.nativa.ui.practicas.PracticasScreen
import es.rafael.calcnumerica.nativa.ui.docente.DocenteScreen
import es.rafael.calcnumerica.nativa.dominio.RUTA_ALGEBRA_DISPERSA
import es.rafael.calcnumerica.nativa.dominio.RUTA_MATRICES
import es.rafael.calcnumerica.nativa.dominio.RUTA_INTEGRALES
import es.rafael.calcnumerica.nativa.dominio.RUTA_LABORATORIO
import es.rafael.calcnumerica.nativa.dominio.RUTA_RAICES
import es.rafael.calcnumerica.nativa.dominio.RUTA_VARIABLES
import es.rafael.calcnumerica.nativa.ui.calculadora.CalculadoraScreen
import es.rafael.calcnumerica.nativa.ui.diagnostico.DiagnosticoScreen
import es.rafael.calcnumerica.nativa.ui.diagnostico.EntornoScreen
import es.rafael.calcnumerica.nativa.ui.modulos.CatalogoScreen
import es.rafael.calcnumerica.nativa.ui.proyectos.ProyectosScreen
import es.rafael.calcnumerica.nativa.ui.derivadas.DerivadasScreen
import es.rafael.calcnumerica.nativa.ui.graficos.GraficosScreen
import es.rafael.calcnumerica.nativa.ui.matrices.AlgebraMasScreen
import es.rafael.calcnumerica.nativa.ui.matrices.MatricesScreen
import es.rafael.calcnumerica.nativa.ui.matrices.SistemasScreen
import es.rafael.calcnumerica.nativa.ui.nolineales.NoLinealesScreen
import es.rafael.calcnumerica.nativa.ui.optimizacion.OptimizacionScreen
import es.rafael.calcnumerica.nativa.ui.interpolacion.InterpolacionScreen
import es.rafael.calcnumerica.nativa.ui.edo.EdoScreen
import es.rafael.calcnumerica.nativa.ui.contorno.ContornoScreen
import es.rafael.calcnumerica.nativa.ui.multiples.MultiplesScreen
import es.rafael.calcnumerica.nativa.ui.graficos3d.TresDScreen
import es.rafael.calcnumerica.nativa.ui.conversor.ConversorScreen
import es.rafael.calcnumerica.nativa.ui.cuaderno.CuadernoScreen
import es.rafael.calcnumerica.nativa.ui.comparaciones.ComparacionesScreen
import es.rafael.calcnumerica.nativa.ui.dispersos.DispersosScreen
import es.rafael.calcnumerica.nativa.ui.integrales.IntegralesScreen
import es.rafael.calcnumerica.nativa.ui.raices.LaboratorioScreen
import es.rafael.calcnumerica.nativa.ui.raices.RaicesScreen
import es.rafael.calcnumerica.nativa.ui.variables.VariablesFuncionesScreen

object Rutas {
    const val CALCULADORA = RUTA_CALCULADORA
    const val CATALOGO = "catalogo"
    const val DIAGNOSTICO = RUTA_DIAGNOSTICO
    const val VARIABLES = RUTA_VARIABLES
    const val PROYECTOS = RUTA_PROYECTOS
    const val RAICES = RUTA_RAICES
    const val LABORATORIO = RUTA_LABORATORIO
    const val DERIVADAS = RUTA_DERIVADAS
    const val INTEGRALES = RUTA_INTEGRALES
    const val GRAFICOS = RUTA_GRAFICOS
    const val MATRICES = RUTA_MATRICES
    const val ALGEBRA_MAS = RUTA_ALGEBRA_MAS
    const val SISTEMAS = RUTA_SISTEMAS
    const val NO_LINEALES = RUTA_NO_LINEALES
    const val OPTIMIZACION = RUTA_OPTIMIZACION
    const val INTERPOLACION = RUTA_INTERPOLACION
    const val EDO = RUTA_EDO
    const val CONTORNO = RUTA_CONTORNO
    const val MULTIPLES = RUTA_MULTIPLES
    const val GRAFICOS_3D = RUTA_GRAFICOS_3D
    const val CONVERSOR = RUTA_CONVERSOR
    const val CUADERNO = RUTA_CUADERNO
    const val COMPARACIONES = RUTA_COMPARACIONES
    const val DOCENTE = RUTA_DOCENTE
    const val PRACTICAS = RUTA_PRACTICAS
    const val ALGEBRA_DISPERSA = RUTA_ALGEBRA_DISPERSA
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
            val app = androidx.compose.ui.platform.LocalContext.current.applicationContext as es.rafael.calcnumerica.nativa.CalculadoraApp
            val activo by app.sesion.proyectoActivo.collectAsState()
            CatalogoScreen(
                proyectoActivo = activo.nombre.ifEmpty { null },
                onVolver = { navController.popBackStack() },
                onAbrir = { ruta -> if (ruta == Rutas.CALCULADORA) navController.popBackStack(Rutas.CALCULADORA, false) else navController.navigate(ruta) },
            )
        }
        composable(Rutas.RAICES) {
            RaicesScreen(onVolver = { navController.popBackStack() }, onLaboratorio = { navController.navigate(Rutas.LABORATORIO) })
        }
        composable(Rutas.INTEGRALES) {
            IntegralesScreen(onVolver = { navController.popBackStack() })
        }
        composable(Rutas.DERIVADAS) {
            DerivadasScreen(onVolver = { navController.popBackStack() })
        }
        composable(Rutas.ALGEBRA_DISPERSA) {
            DispersosScreen(onVolver = { navController.popBackStack() })
        }
        composable(Rutas.SISTEMAS) {
            SistemasScreen(onVolver = { navController.popBackStack() }, onNoLineales = { navController.navigate(Rutas.NO_LINEALES) })
        }
        composable(Rutas.OPTIMIZACION) {
            OptimizacionScreen(onVolver = { navController.popBackStack() })
        }
        composable(Rutas.INTERPOLACION) {
            InterpolacionScreen(onVolver = { navController.popBackStack() })
        }
        composable(Rutas.EDO) {
            EdoScreen(onVolver = { navController.popBackStack() })
        }
        composable(Rutas.CONTORNO) {
            ContornoScreen(onVolver = { navController.popBackStack() })
        }
        composable(Rutas.MULTIPLES) {
            MultiplesScreen(onVolver = { navController.popBackStack() })
        }
        composable(Rutas.GRAFICOS_3D) {
            TresDScreen(onVolver = { navController.popBackStack() })
        }
        composable(Rutas.CONVERSOR) {
            ConversorScreen(onVolver = { navController.popBackStack() })
        }
        composable(Rutas.CUADERNO) {
            CuadernoScreen(onVolver = { navController.popBackStack() })
        }
        composable(Rutas.PRACTICAS) {
            PracticasScreen(onVolver = { navController.popBackStack() })
        }
        composable(Rutas.DOCENTE) {
            DocenteScreen(onVolver = { navController.popBackStack() })
        }
        composable(Rutas.COMPARACIONES) {
            ComparacionesScreen(onVolver = { navController.popBackStack() })
        }
        composable(Rutas.NO_LINEALES) {
            NoLinealesScreen(onVolver = { navController.popBackStack() })
        }
        composable(Rutas.ALGEBRA_MAS) {
            AlgebraMasScreen(onVolver = { navController.popBackStack() })
        }
        composable(Rutas.MATRICES) {
            MatricesScreen(onVolver = { navController.popBackStack() })
        }
        composable(Rutas.GRAFICOS) {
            GraficosScreen(onVolver = { navController.popBackStack() })
        }
        composable(Rutas.LABORATORIO) {
            LaboratorioScreen(onVolver = { navController.popBackStack() })
        }
        composable(Rutas.PROYECTOS) {
            ProyectosScreen(onVolver = { navController.popBackStack() })
        }
        composable(Rutas.VARIABLES) {
            VariablesFuncionesScreen(
                onVolver = { navController.popBackStack() },
                onInsertado = { navController.popBackStack(Rutas.CALCULADORA, false) }, // «Insertar» vuelve a la calculadora
                onGrafica = { navController.navigate(Rutas.GRAFICOS) }, // «Gráfica» abre el módulo Gráficos con la función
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
