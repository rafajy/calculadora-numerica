package es.rafael.calcnumerica.nativa.ui

import androidx.compose.runtime.LaunchedEffect
import es.rafael.calcnumerica.core.expr.ModoAngulo
import es.rafael.calcnumerica.nativa.ui.componentes.LocalModoAngulo

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.navigation.NavType
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.navArgument
import es.rafael.calcnumerica.nativa.ui.busqueda.BusquedaScreen
import es.rafael.calcnumerica.nativa.ui.componentes.LocalNavegacion
import es.rafael.calcnumerica.nativa.ui.componentes.LocalSeccion
import es.rafael.calcnumerica.nativa.ui.componentes.Navegacion
import es.rafael.calcnumerica.nativa.ui.componentes.SeccionApp
import es.rafael.calcnumerica.core.common.Nivel
import kotlinx.coroutines.launch
import androidx.compose.ui.platform.LocalContext
import es.rafael.calcnumerica.nativa.CalculadoraApp
import es.rafael.calcnumerica.nativa.dominio.RUTA_AJUSTES
import es.rafael.calcnumerica.nativa.dominio.RUTA_AYUDA
import es.rafael.calcnumerica.nativa.dominio.RUTA_ESPECIALIZADOS
import es.rafael.calcnumerica.nativa.ui.ajustes.AjustesScreen
import es.rafael.calcnumerica.nativa.ui.ayuda.AyudaScreen
import es.rafael.calcnumerica.nativa.ui.modulos.EspecializadosScreen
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
import es.rafael.calcnumerica.nativa.dominio.RUTA_POLINOMIOS
import es.rafael.calcnumerica.nativa.dominio.RUTA_ESTADISTICA
import es.rafael.calcnumerica.nativa.dominio.RUTA_SERIES
import es.rafael.calcnumerica.nativa.dominio.RUTA_TABLA_VALORES
import es.rafael.calcnumerica.nativa.dominio.RUTA_ITERACIONES
import es.rafael.calcnumerica.nativa.dominio.RUTA_LAPLACE
import es.rafael.calcnumerica.nativa.dominio.RUTA_STURM_LIOUVILLE
import es.rafael.calcnumerica.nativa.dominio.RUTA_SCHRODINGER
import es.rafael.calcnumerica.nativa.dominio.RUTA_OSCILADORES
import es.rafael.calcnumerica.nativa.dominio.RUTA_CIRCUITOS
import es.rafael.calcnumerica.nativa.dominio.RUTA_MECANICA
import es.rafael.calcnumerica.nativa.dominio.RUTA_ELECTROSTATICA
import es.rafael.calcnumerica.nativa.dominio.RUTA_GENETICA
import es.rafael.calcnumerica.nativa.dominio.RUTA_NEURONAS
import es.rafael.calcnumerica.nativa.dominio.RUTA_SCHRODINGER_TIEMPO
import es.rafael.calcnumerica.nativa.dominio.RUTA_TUBERIAS
import es.rafael.calcnumerica.nativa.ui.fisica.TuberiasScreen
import es.rafael.calcnumerica.nativa.ui.fisica.SchrodingerTiempoScreen
import es.rafael.calcnumerica.nativa.ui.bio.NeuronasScreen
import es.rafael.calcnumerica.nativa.ui.bio.GeneticaScreen
import es.rafael.calcnumerica.nativa.ui.fisica.ElectrostaticaScreen
import es.rafael.calcnumerica.nativa.ui.fisica.MecanicaScreen
import es.rafael.calcnumerica.nativa.dominio.RUTA_CALOR_FISICO
import es.rafael.calcnumerica.nativa.dominio.RUTA_CRECIMIENTO
import es.rafael.calcnumerica.nativa.dominio.RUTA_ECOLOGIA
import es.rafael.calcnumerica.nativa.dominio.RUTA_EPIDEMIAS
import es.rafael.calcnumerica.nativa.dominio.RUTA_TEJIDO
import es.rafael.calcnumerica.nativa.dominio.RUTA_VECTORIAL
import es.rafael.calcnumerica.nativa.dominio.RUTA_PROGRAMAS
import es.rafael.calcnumerica.nativa.dominio.RUTA_COMBINATORIA
import es.rafael.calcnumerica.nativa.dominio.RUTA_MULTIVARIANTE
import es.rafael.calcnumerica.nativa.dominio.RUTA_EC_INTEGRAL
import es.rafael.calcnumerica.nativa.dominio.RUTA_EDO_EXACTA
import es.rafael.calcnumerica.nativa.dominio.RUTA_PRIMITIVAS
import es.rafael.calcnumerica.nativa.dominio.RUTA_ALGEBRA_POLI
import es.rafael.calcnumerica.nativa.dominio.RUTA_COMPLEJA
import es.rafael.calcnumerica.nativa.dominio.RUTA_QUE_NUMERO
import es.rafael.calcnumerica.nativa.dominio.RUTA_GRAFOS
import es.rafael.calcnumerica.nativa.dominio.RUTA_RETARDOS
import es.rafael.calcnumerica.nativa.dominio.RUTA_CAOS
import es.rafael.calcnumerica.nativa.dominio.RUTA_ORBITAL
import es.rafael.calcnumerica.nativa.dominio.RUTA_ELEMENTOS_FINITOS
import es.rafael.calcnumerica.nativa.ui.fem.ElementosFinitosScreen
import es.rafael.calcnumerica.nativa.ui.fisica.OrbitalScreen
import es.rafael.calcnumerica.nativa.ui.fisica.OsciladoresScreen
import es.rafael.calcnumerica.nativa.ui.fisica.CircuitosScreen
import es.rafael.calcnumerica.nativa.ui.fisica.CalorFisicoScreen
import es.rafael.calcnumerica.nativa.ui.bio.CrecimientoScreen
import es.rafael.calcnumerica.nativa.ui.bio.EcologiaScreen
import es.rafael.calcnumerica.nativa.ui.bio.EpidemiasScreen
import es.rafael.calcnumerica.nativa.ui.bio.TejidoScreen
import es.rafael.calcnumerica.nativa.ui.vectorial.VectorialScreen
import es.rafael.calcnumerica.nativa.ui.compleja.ComplejaScreen
import es.rafael.calcnumerica.nativa.ui.quenumero.QueNumeroScreen
import es.rafael.calcnumerica.nativa.ui.grafos.GrafosScreen
import es.rafael.calcnumerica.nativa.ui.retardos.RetardosScreen
import es.rafael.calcnumerica.nativa.ui.caos.CaosScreen
import es.rafael.calcnumerica.nativa.ui.espectral.SchrodingerScreen
import es.rafael.calcnumerica.nativa.ui.espectral.SturmLiouvilleScreen
import es.rafael.calcnumerica.nativa.dominio.RUTA_ENTEROS
import es.rafael.calcnumerica.nativa.dominio.RUTA_COMA_FLOTANTE
import es.rafael.calcnumerica.nativa.dominio.RUTA_FINANZAS
import es.rafael.calcnumerica.nativa.dominio.RUTA_APLICACIONES_INTEGRAL
import es.rafael.calcnumerica.nativa.dominio.RUTA_ALGEBRA_EXACTA
import es.rafael.calcnumerica.nativa.dominio.RUTA_ESTEQUIOMETRIA
import es.rafael.calcnumerica.nativa.dominio.RUTA_SIMPLIFICACION
import es.rafael.calcnumerica.nativa.ui.simplificacion.SimplificacionScreen
import es.rafael.calcnumerica.nativa.ui.quimica.QuimicaScreen
import es.rafael.calcnumerica.nativa.ui.exacta.ExactaScreen
import es.rafael.calcnumerica.nativa.ui.aplicaciones.AplicacionesScreen
import es.rafael.calcnumerica.nativa.ui.finanzas.FinanzasScreen
import es.rafael.calcnumerica.nativa.ui.comaflotante.ComaFlotanteScreen
import es.rafael.calcnumerica.nativa.ui.enteros.EnterosScreen
import es.rafael.calcnumerica.nativa.ui.laplace.LaplaceScreen
import es.rafael.calcnumerica.nativa.ui.iteraciones.IteracionesScreen
import es.rafael.calcnumerica.nativa.ui.tabla.TablaValoresScreen
import es.rafael.calcnumerica.nativa.dominio.RUTA_APROXIMACION
import es.rafael.calcnumerica.nativa.dominio.RUTA_FOURIER
import es.rafael.calcnumerica.nativa.dominio.RUTA_EDP
import es.rafael.calcnumerica.nativa.ui.aproximacion.AproximacionScreen
import es.rafael.calcnumerica.nativa.ui.fourier.FourierScreen
import es.rafael.calcnumerica.nativa.ui.edp.EdpScreen
import es.rafael.calcnumerica.nativa.ui.series.SeriesScreen
import es.rafael.calcnumerica.nativa.ui.estadistica.EstadisticaScreen
import es.rafael.calcnumerica.nativa.ui.polinomios.PolinomiosScreen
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
import es.rafael.calcnumerica.nativa.ui.diagnostico.AutoverificacionScreen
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
    /** Fase 30A: la pantalla de Inicio. */
    const val INICIO = "inicio"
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
    const val POLINOMIOS = RUTA_POLINOMIOS
    const val ESTADISTICA = RUTA_ESTADISTICA
    const val SERIES = RUTA_SERIES
    const val TABLA_VALORES = RUTA_TABLA_VALORES
    const val ITERACIONES = RUTA_ITERACIONES
    const val LAPLACE = RUTA_LAPLACE
    const val STURM_LIOUVILLE = RUTA_STURM_LIOUVILLE
    const val SCHRODINGER = RUTA_SCHRODINGER
    const val OSCILADORES = RUTA_OSCILADORES
    const val ORBITAL = RUTA_ORBITAL
    const val CIRCUITOS = RUTA_CIRCUITOS
    const val MECANICA = RUTA_MECANICA
    const val ELECTROSTATICA = RUTA_ELECTROSTATICA
    const val GENETICA = RUTA_GENETICA
    const val NEURONAS = RUTA_NEURONAS
    const val SCHRODINGER_TIEMPO = RUTA_SCHRODINGER_TIEMPO
    const val TUBERIAS = RUTA_TUBERIAS
    const val FISICA_ESTADISTICA = es.rafael.calcnumerica.nativa.dominio.RUTA_FISICA_ESTADISTICA
    const val REACCION_DIFUSION = es.rafael.calcnumerica.nativa.dominio.RUTA_REACCION_DIFUSION
    const val TERMODINAMICA = es.rafael.calcnumerica.nativa.dominio.RUTA_TERMODINAMICA
    const val OPTICA = es.rafael.calcnumerica.nativa.dominio.RUTA_OPTICA
    const val CINETICA_QUIMICA = es.rafael.calcnumerica.nativa.dominio.RUTA_CINETICA_QUIMICA
    const val FARMACOCINETICA = es.rafael.calcnumerica.nativa.dominio.RUTA_FARMACOCINETICA
    const val ACIDO_BASE = es.rafael.calcnumerica.nativa.dominio.RUTA_ACIDO_BASE
    const val ENZIMAS = es.rafael.calcnumerica.nativa.dominio.RUTA_ENZIMAS
    const val CALOR_FISICO = RUTA_CALOR_FISICO
    const val CRECIMIENTO = RUTA_CRECIMIENTO
    const val ECOLOGIA = RUTA_ECOLOGIA
    const val EPIDEMIAS = RUTA_EPIDEMIAS
    const val TEJIDO = RUTA_TEJIDO
    const val VECTORIAL = RUTA_VECTORIAL
    const val PROGRAMAS = RUTA_PROGRAMAS
    const val COMBINATORIA = RUTA_COMBINATORIA
    const val MULTIVARIANTE = RUTA_MULTIVARIANTE
    const val EC_INTEGRAL = RUTA_EC_INTEGRAL
    const val EDO_EXACTA = RUTA_EDO_EXACTA
    const val PRIMITIVAS = RUTA_PRIMITIVAS
    const val ALGEBRA_POLI = RUTA_ALGEBRA_POLI
    const val COMPLEJA = RUTA_COMPLEJA
    const val QUE_NUMERO = RUTA_QUE_NUMERO
    const val GRAFOS = RUTA_GRAFOS
    const val RETARDOS = RUTA_RETARDOS
    const val CAOS = RUTA_CAOS
    const val ELEMENTOS_FINITOS = RUTA_ELEMENTOS_FINITOS
    const val ENTEROS = RUTA_ENTEROS
    const val COMA_FLOTANTE = RUTA_COMA_FLOTANTE
    const val FINANZAS = RUTA_FINANZAS
    const val APLICACIONES_INTEGRAL = RUTA_APLICACIONES_INTEGRAL
    const val ALGEBRA_EXACTA = RUTA_ALGEBRA_EXACTA
    const val ESTEQUIOMETRIA = RUTA_ESTEQUIOMETRIA
    const val SIMPLIFICACION = RUTA_SIMPLIFICACION
    const val APROXIMACION = RUTA_APROXIMACION
    const val FOURIER = RUTA_FOURIER
    const val EDP_PARCIALES = RUTA_EDP
    const val CUADERNO = RUTA_CUADERNO
    const val COMPARACIONES = RUTA_COMPARACIONES
    const val DOCENTE = RUTA_DOCENTE
    const val PRACTICAS = RUTA_PRACTICAS
    const val ALGEBRA_DISPERSA = RUTA_ALGEBRA_DISPERSA
    const val ENTORNO = "entorno"
    const val AJUSTES = RUTA_AJUSTES
    /** «Comprobar este móvil» (21E); `?ya=true` la empieza al abrirse. */
    const val AUTOVERIFICACION = "autoverificacion"
    const val AYUDA = RUTA_AYUDA
    const val ESPECIALIZADOS = RUTA_ESPECIALIZADOS
    const val FUNCIONES = "funciones"
    const val BUSQUEDA = "busqueda"
    /** Fase 30B: «Mis datos» (variables, funciones, proyectos y recientes). */
    const val MIS_DATOS = "mis_datos"
}

/** La sección de la barra que corresponde a una ruta (la de la pantalla abierta). */
private fun seccionDe(ruta: String?): SeccionApp = when (ruta) {
    Rutas.INICIO -> SeccionApp.INICIO
    Rutas.CALCULADORA -> SeccionApp.CALCULADORA
    Rutas.VARIABLES -> SeccionApp.VARIABLES
    Rutas.FUNCIONES -> SeccionApp.FUNCIONES
    Rutas.CATALOGO -> SeccionApp.MODULOS
    Rutas.BUSQUEDA -> SeccionApp.BUSCAR
    Rutas.MIS_DATOS -> SeccionApp.MIS_DATOS
    Rutas.PROYECTOS -> SeccionApp.PROYECTOS
    else -> SeccionApp.OTRA
}

/**
 * Navegación de la aplicación. El botón Atrás del sistema lo gestiona NavHost: en una pantalla interior
 * vuelve a la anterior, y en la raíz cierra la aplicación. Todas las pantallas reciben el nivel de uso del
 * proyecto abierto ([LocalNivel]).
 */
@Composable
fun AppNav(navController: NavHostController = rememberNavController()) {
    val app = LocalContext.current.applicationContext as CalculadoraApp
    val activo by app.sesion.proyectoActivo.collectAsState()
    val ajustesApp by app.sesion.ajustes.collectAsState()
    val alcance = rememberCoroutineScope()
    // ir a una pantalla: a la calculadora se vuelve; a otra, si ya está abierta debajo se vuelve a ella (no se apila otra vez) y si no, se abre
    val abrir: (String) -> Unit = { ruta ->
        if (ruta == Rutas.CALCULADORA) {
            navController.popBackStack(Rutas.CALCULADORA, false)
        } else {
            navController.navigate(ruta) {
                launchSingleTop = true
                popUpTo(ruta) { inclusive = false }
            }
        }
    }
    val navegacion = remember(navController) {
        Navegacion(
            inicio = { abrir(Rutas.INICIO) },
            calculadora = { abrir(Rutas.CALCULADORA) },
            variables = { abrir(Rutas.VARIABLES) },
            funciones = { abrir(Rutas.FUNCIONES) },
            modulos = { abrir(Rutas.CATALOGO) },
            buscar = { abrir(Rutas.BUSQUEDA) },
            misDatos = { abrir(Rutas.MIS_DATOS) },
            // elegir un nivel es pedir la vista por niveles (fase 29B): el catálogo deja la vista por campo
            nivel = { n ->
                alcance.launch {
                    app.sesion.cambiarNivel(n)
                    app.sesion.cambiarAjustes { it.copy(catalogoPorCampo = false) }
                }
            },
            ajustes = { abrir(Rutas.AJUSTES) },
            radianes = { alcance.launch { app.sesion.cambiarModoAngulo(ModoAngulo.RADIANES) } },
            recientes = {
                app.sesion.pedirRecientes()
                abrir(Rutas.CALCULADORA)
            },
            ayuda = { navController.navigate(Rutas.AYUDA) { launchSingleTop = true } },
            perfil = { p -> alcance.launch { app.sesion.cambiarAjustes { it.copy(perfilTeclado = p.name) } } },
            ficha = { m -> navController.navigate("${Rutas.DOCENTE}?metodo=${m.name}") { launchSingleTop = true } },
            abrirEn = { destino, apertura ->
                app.sesion.pedirApertura(destino, apertura)
                abrir(destino.ruta)
            },
        )
    }
    val actual by navController.currentBackStackEntryAsState()
    // fase 28H: el módulo que pidió un acceso directo de Android, y el acceso dinámico «último módulo» al abrir uno
    val rutaPedida by app.sesion.rutaPendiente.collectAsState()
    LaunchedEffect(rutaPedida) {
        rutaPedida?.let { r ->
            app.sesion.consumirRuta()
            abrir(r)
        }
    }
    val rutaActual = actual?.destination?.route
    LaunchedEffect(rutaActual) {
        // fase 29B: los módulos recientes del catálogo
        es.rafael.calcnumerica.nativa.dominio.CatalogoPersonal.moduloDeRuta(rutaActual)?.let { m -> app.sesion.registrarModulo(m) }
        es.rafael.calcnumerica.nativa.plataforma.Atajos.moduloDe(rutaActual)?.let { m ->
            kotlinx.coroutines.withContext(es.rafael.calcnumerica.nativa.plataforma.DespachadorES) { es.rafael.calcnumerica.nativa.plataforma.Atajos.actualizarUltimo(app, m) }
        }
    }
    // fase 29B: con el catálogo por campo se ve todo (nivel Avanzado) sin cambiar el nivel guardado del proyecto
    val nivelEfectivo = if (ajustesApp.catalogoPorCampo) es.rafael.calcnumerica.core.common.Nivel.AVANZADO else activo.nivel
    // fase 29E: el campo del módulo abierto (el color de su cabecera); la calculadora y las pantallas generales no tienen
    val campo = es.rafael.calcnumerica.nativa.dominio.CatalogoPersonal.moduloDeRuta(rutaActual)?.takeIf { it != es.rafael.calcnumerica.nativa.dominio.Modulo.CALCULADORA }?.let { es.rafael.calcnumerica.nativa.dominio.Campo.de(it) }
    val formularioActivo = remember(app) { es.rafael.calcnumerica.nativa.ui.FormularioActivo(app.sesion) }
    CompositionLocalProvider(es.rafael.calcnumerica.nativa.ui.LocalFormularioActivo provides formularioActivo, es.rafael.calcnumerica.nativa.ui.componentes.LocalCampo provides campo, LocalNivel provides nivelEfectivo, LocalModoAngulo provides activo.modoAngulo, LocalNavegacion provides navegacion, LocalSeccion provides seccionDe(actual?.destination?.route), es.rafael.calcnumerica.nativa.ui.componentes.LocalRutaActual provides actual?.destination?.route, es.rafael.calcnumerica.nativa.ui.componentes.LocalValoresExactos provides app.sesion.valoresExactos) {
        // fase 18B: los campos de los módulos se escriben con el teclado de la app (si así está en Ajustes); la calculadora tiene el suyo
        es.rafael.calcnumerica.nativa.ui.teclado.HostTecladoApp(app.sesion) {
            Destinos(navController, app, activo.nombre.ifEmpty { null }, abrir)
        }
    }
}

@Composable
private fun Destinos(navController: NavHostController, app: CalculadoraApp, proyecto: String?, abrir: (String) -> Unit) {
    val alcance = rememberCoroutineScope()
    NavHost(navController = navController, startDestination = Rutas.CALCULADORA) {
        composable(Rutas.CALCULADORA) {
            CalculadoraScreen(
                onModulos = { navController.navigate(Rutas.CATALOGO) },
                onAjustes = { navController.navigate(Rutas.AJUSTES) },
                onAyuda = { navController.navigate(Rutas.AYUDA) },
                onQueNumero = { navController.navigate("${Rutas.QUE_NUMERO}?ans=true") },
            )
        }
        composable(Rutas.INICIO) {
            // fase 30A: la pantalla de Inicio; «Prueba esto» abre su módulo con la función y el intervalo puestos (como «Abrir en…», 28G)
            val ajustes by app.sesion.ajustes.collectAsState()
            val delProyecto by app.sesion.proyectoActivo.collectAsState()
            val recientes by app.sesion.modulosRecientes.collectAsState()
            val favoritos by app.sesion.favoritos.collectAsState()
            val definiciones by app.sesion.definiciones.collectAsState()
            es.rafael.calcnumerica.nativa.ui.inicio.InicioScreen(
                nivel = if (ajustes.catalogoPorCampo) es.rafael.calcnumerica.core.common.Nivel.AVANZADO else delProyecto.nivel,
                ocultos = ajustes.ocultos, recientes = recientes, favoritos = favoritos,
                onAbrir = abrir, onCatalogo = { abrir(Rutas.CATALOGO) }, onBuscar = { abrir(Rutas.BUSQUEDA) },
                onPrueba = { p ->
                    app.sesion.pedirApertura(p.destino, es.rafael.calcnumerica.nativa.sesion.Apertura.Funcion(p.funcion, p.a, p.b))
                    abrir(p.destino.ruta)
                },
                datos = es.rafael.calcnumerica.nativa.ui.inicio.TusDatos(definiciones.variables.size, definiciones.funciones.size, delProyecto.nombre),
                onMisDatos = { abrir(Rutas.MIS_DATOS) },
            )
        }
        composable(Rutas.MIS_DATOS) {
            // fase 30B: lo que se guarda, en un solo sitio (destino de «Mis datos» en la barra compacta y de «Tus datos» en Inicio)
            val definiciones by app.sesion.definiciones.collectAsState()
            val proyectos by app.sesion.proyectos.collectAsState()
            val delProyecto by app.sesion.proyectoActivo.collectAsState()
            val recientes by app.sesion.recientes.collectAsState()
            es.rafael.calcnumerica.nativa.ui.misdatos.MisDatosScreen(
                variables = definiciones.variables.size, funciones = definiciones.funciones.size, proyectos = proyectos.size, proyecto = delProyecto.nombre,
                recientes = recientes.size,
                onVariables = { abrir(Rutas.VARIABLES) }, onFunciones = { abrir(Rutas.FUNCIONES) }, onProyectos = { abrir(Rutas.PROYECTOS) },
                onRecientes = LocalNavegacion.current.recientes,
                onVolver = { navController.popBackStack() },
            )
        }
        composable(Rutas.CATALOGO) {
            val ajustes by app.sesion.ajustes.collectAsState()
            val delProyecto by app.sesion.proyectoActivo.collectAsState()
            val recientes by app.sesion.modulosRecientes.collectAsState()
            val favoritos by app.sesion.favoritos.collectAsState()
            CatalogoScreen(
                proyectoActivo = proyecto,
                nivel = delProyecto.nivel,
                onNivel = { n -> alcance.launch { app.sesion.cambiarNivel(n) } },
                porCampo = ajustes.catalogoPorCampo,
                onPorCampo = { c -> alcance.launch { app.sesion.cambiarAjustes { it.copy(catalogoPorCampo = c) } } },
                recientes = recientes,
                favoritos = favoritos,
                onFavorito = { m -> alcance.launch { app.sesion.alternarFavorito(m) } },
                onVolver = { navController.popBackStack() },
                onAbrir = abrir,
                onAyuda = { navController.navigate(Rutas.AYUDA) },
                onAjustes = { navController.navigate(Rutas.AJUSTES) },
                ocultos = ajustes.ocultos,
                compacta = ajustes.catalogoCompacto,
            )
        }
        composable(Rutas.AJUSTES) {
            AjustesScreen(onVolver = { navController.popBackStack() }, onComprobarMovil = { navController.navigate("${Rutas.AUTOVERIFICACION}?ya=true") })
        }
        composable(
            "${Rutas.AYUDA}?seccion={seccion}",
            arguments = listOf(navArgument("seccion") { type = NavType.StringType; nullable = true; defaultValue = null }),
        ) { entrada ->
            AyudaScreen(
                seccion = entrada.arguments?.getString("seccion"),
                onVolver = { navController.popBackStack() },
                onProbar = { texto ->
                    app.sesion.pedirInsercion(texto)
                    navController.popBackStack(Rutas.CALCULADORA, false)
                },
                onAbrir = abrir,
            )
        }
        composable(Rutas.ESPECIALIZADOS) {
            EspecializadosScreen(onVolver = { navController.popBackStack() }, onAbrir = abrir)
        }
        composable(Rutas.RAICES) {
            RaicesScreen(onVolver = { navController.popBackStack() }, onLaboratorio = { navController.navigate(Rutas.LABORATORIO) }.takeIf { conNivel(Nivel.AVANZADO) })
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
        composable(Rutas.POLINOMIOS) {
            PolinomiosScreen(onVolver = { navController.popBackStack() })
        }
        composable(Rutas.ESTADISTICA) {
            EstadisticaScreen(onVolver = { navController.popBackStack() })
        }
        composable(Rutas.SERIES) {
            SeriesScreen(onVolver = { navController.popBackStack() })
        }
        composable(Rutas.TABLA_VALORES) {
            TablaValoresScreen(onVolver = { navController.popBackStack() }, onGrafica = { navController.navigate(Rutas.GRAFICOS) })
        }
        composable(Rutas.ITERACIONES) {
            IteracionesScreen(onVolver = { navController.popBackStack() })
        }
        composable(Rutas.COMA_FLOTANTE) {
            ComaFlotanteScreen(onVolver = { navController.popBackStack() })
        }
        composable(Rutas.FINANZAS) {
            FinanzasScreen(onVolver = { navController.popBackStack() })
        }
        composable(Rutas.APLICACIONES_INTEGRAL) {
            AplicacionesScreen(onVolver = { navController.popBackStack() })
        }
        composable(Rutas.ALGEBRA_EXACTA) {
            ExactaScreen(onVolver = { navController.popBackStack() })
        }
        composable(Rutas.ESTEQUIOMETRIA) {
            QuimicaScreen(onVolver = { navController.popBackStack() })
        }
        composable(Rutas.SIMPLIFICACION) {
            SimplificacionScreen(onVolver = { navController.popBackStack() })
        }
        composable(Rutas.ENTEROS) {
            EnterosScreen(onVolver = { navController.popBackStack() })
        }
        composable(Rutas.LAPLACE) {
            LaplaceScreen(onVolver = { navController.popBackStack() })
        }
        composable(Rutas.STURM_LIOUVILLE) {
            SturmLiouvilleScreen(onVolver = { navController.popBackStack() })
        }
        composable(Rutas.SCHRODINGER) {
            SchrodingerScreen(onVolver = { navController.popBackStack() })
        }
        composable(Rutas.OSCILADORES) {
            OsciladoresScreen(onVolver = { navController.popBackStack() })
        }
        composable(Rutas.ORBITAL) {
            OrbitalScreen(onVolver = { navController.popBackStack() })
        }
        composable(Rutas.CIRCUITOS) {
            CircuitosScreen(onVolver = { navController.popBackStack() })
        }
        composable(Rutas.MECANICA) {
            MecanicaScreen(onVolver = { navController.popBackStack() })
        }
        composable(Rutas.ELECTROSTATICA) {
            ElectrostaticaScreen(onVolver = { navController.popBackStack() })
        }
        composable(Rutas.ENZIMAS) {
            es.rafael.calcnumerica.nativa.ui.bio.EnzimasScreen(onVolver = { navController.popBackStack() })
        }
        composable(Rutas.ACIDO_BASE) {
            es.rafael.calcnumerica.nativa.ui.quimica.AcidoBaseScreen(onVolver = { navController.popBackStack() })
        }
        composable(Rutas.FARMACOCINETICA) {
            es.rafael.calcnumerica.nativa.ui.bio.FarmacoScreen(onVolver = { navController.popBackStack() })
        }
        composable(Rutas.CINETICA_QUIMICA) {
            es.rafael.calcnumerica.nativa.ui.quimica.CineticaScreen(onVolver = { navController.popBackStack() })
        }
        composable(Rutas.OPTICA) {
            es.rafael.calcnumerica.nativa.ui.fisica.OpticaScreen(onVolver = { navController.popBackStack() })
        }
        composable(Rutas.TERMODINAMICA) {
            es.rafael.calcnumerica.nativa.ui.fisica.TermoScreen(onVolver = { navController.popBackStack() })
        }
        composable(Rutas.REACCION_DIFUSION) {
            es.rafael.calcnumerica.nativa.ui.bio.ReaccionDifusionScreen(onVolver = { navController.popBackStack() })
        }
        composable(Rutas.FISICA_ESTADISTICA) {
            es.rafael.calcnumerica.nativa.ui.fisica.MonteCarloScreen(onVolver = { navController.popBackStack() })
        }
        composable(Rutas.GENETICA) {
            GeneticaScreen(onVolver = { navController.popBackStack() })
        }
        composable(Rutas.NEURONAS) {
            NeuronasScreen(onVolver = { navController.popBackStack() })
        }
        composable(Rutas.SCHRODINGER_TIEMPO) {
            SchrodingerTiempoScreen(onVolver = { navController.popBackStack() })
        }
        composable(Rutas.TUBERIAS) {
            TuberiasScreen(onVolver = { navController.popBackStack() })
        }
        composable(Rutas.CALOR_FISICO) {
            CalorFisicoScreen(onVolver = { navController.popBackStack() })
        }
        composable(Rutas.CRECIMIENTO) {
            CrecimientoScreen(onVolver = { navController.popBackStack() })
        }
        composable(Rutas.ECOLOGIA) {
            EcologiaScreen(onVolver = { navController.popBackStack() })
        }
        composable(Rutas.EPIDEMIAS) {
            EpidemiasScreen(onVolver = { navController.popBackStack() })
        }
        composable(Rutas.TEJIDO) {
            TejidoScreen(onVolver = { navController.popBackStack() })
        }
        composable(Rutas.ALGEBRA_POLI) {
            es.rafael.calcnumerica.nativa.ui.algebrapoli.AlgebraPoliScreen(onVolver = { navController.popBackStack() })
        }
        composable(Rutas.PRIMITIVAS) {
            es.rafael.calcnumerica.nativa.ui.primitivas.PrimitivasScreen(onVolver = { navController.popBackStack() })
        }
        composable(Rutas.EDO_EXACTA) {
            es.rafael.calcnumerica.nativa.ui.edoexacta.EdoExactaScreen(onVolver = { navController.popBackStack() })
        }
        composable(Rutas.EC_INTEGRAL) {
            es.rafael.calcnumerica.nativa.ui.integralesecuaciones.EcIntegralScreen(onVolver = { navController.popBackStack() })
        }
        composable(Rutas.MULTIVARIANTE) {
            es.rafael.calcnumerica.nativa.ui.multivariante.MultivarianteScreen(onVolver = { navController.popBackStack() })
        }
        composable(Rutas.COMBINATORIA) {
            es.rafael.calcnumerica.nativa.ui.combinatoria.CombinatoriaScreen(onVolver = { navController.popBackStack() })
        }
        composable(Rutas.PROGRAMAS) {
            es.rafael.calcnumerica.nativa.ui.programas.ProgramasScreen(onVolver = { navController.popBackStack() })
        }
        composable(Rutas.VECTORIAL) {
            VectorialScreen(onVolver = { navController.popBackStack() })
        }
        composable(Rutas.COMPLEJA) {
            ComplejaScreen(onVolver = { navController.popBackStack() })
        }
        composable(Rutas.GRAFOS) {
            GrafosScreen(onVolver = { navController.popBackStack() })
        }
        composable(Rutas.RETARDOS) {
            RetardosScreen(onVolver = { navController.popBackStack() })
        }
        composable(Rutas.CAOS) {
            CaosScreen(onVolver = { navController.popBackStack() })
        }
        composable(
            "${Rutas.QUE_NUMERO}?ans={ans}",
            arguments = listOf(navArgument("ans") { type = NavType.StringType; nullable = true; defaultValue = null }),
        ) { entrada ->
            QueNumeroScreen(onVolver = { navController.popBackStack() }, desdeCalculadora = entrada.arguments?.getString("ans") == "true")
        }
        composable(Rutas.ELEMENTOS_FINITOS) {
            ElementosFinitosScreen(onVolver = { navController.popBackStack() })
        }
        composable(Rutas.APROXIMACION) {
            AproximacionScreen(onVolver = { navController.popBackStack() })
        }
        composable(Rutas.FOURIER) {
            FourierScreen(onVolver = { navController.popBackStack() })
        }
        composable(Rutas.EDP_PARCIALES) {
            EdpScreen(onVolver = { navController.popBackStack() })
        }
        composable(Rutas.CUADERNO) {
            CuadernoScreen(onVolver = { navController.popBackStack() })
        }
        composable(Rutas.PRACTICAS) {
            PracticasScreen(onVolver = { navController.popBackStack() })
        }
        composable(
            "${Rutas.DOCENTE}?metodo={metodo}",
            arguments = listOf(navArgument("metodo") { type = NavType.StringType; nullable = true; defaultValue = null }),
        ) { entrada ->
            // fase 21L: con un método (el enlace «Ficha del método» de un módulo) se abre directamente su ficha y Atrás vuelve al módulo
            DocenteScreen(onVolver = { navController.popBackStack() }, metodo = entrada.arguments?.getString("metodo")?.let { n -> es.rafael.calcnumerica.core.common.MetodoId.entries.firstOrNull { it.name == n } })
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
        composable(Rutas.FUNCIONES) {
            VariablesFuncionesScreen(
                onVolver = { navController.popBackStack() },
                onInsertado = { navController.popBackStack(Rutas.CALCULADORA, false) },
                onGrafica = { navController.navigate(Rutas.GRAFICOS) },
                pestanaInicial = 1,
            )
        }
        composable(Rutas.BUSQUEDA) {
            BusquedaScreen(
                onVolver = { navController.popBackStack() },
                onAbrir = abrir,
                onInsertar = { texto ->
                    app.sesion.pedirInsercion(texto)
                    abrir(Rutas.CALCULADORA)
                },
            )
        }
        composable(Rutas.DIAGNOSTICO) {
            DiagnosticoScreen(
                onEntorno = { navController.navigate(Rutas.ENTORNO) },
                onVolver = { navController.popBackStack() },
                onComprobarMovil = { navController.navigate(Rutas.AUTOVERIFICACION) },
            )
        }
        composable(
            "${Rutas.AUTOVERIFICACION}?ya={ya}",
            arguments = listOf(navArgument("ya") { type = NavType.BoolType; defaultValue = false }),
        ) { entrada ->
            AutoverificacionScreen(onVolver = { navController.popBackStack() }, alAbrir = entrada.arguments?.getBoolean("ya") ?: false)
        }
        composable(Rutas.ENTORNO) {
            EntornoScreen(onVolver = { navController.popBackStack() })
        }
    }
}
