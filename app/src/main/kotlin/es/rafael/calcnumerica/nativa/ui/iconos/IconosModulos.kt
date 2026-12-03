package es.rafael.calcnumerica.nativa.ui.iconos

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.Air
import androidx.compose.material.icons.outlined.AllInclusive
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.AreaChart
import androidx.compose.material.icons.outlined.AutoGraph
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Biotech
import androidx.compose.material.icons.outlined.BlurOn
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.BubbleChart
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.Casino
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.ChangeHistory
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Compare
import androidx.compose.material.icons.outlined.Construction
import androidx.compose.material.icons.outlined.Coronavirus
import androidx.compose.material.icons.outlined.Cyclone
import androidx.compose.material.icons.outlined.DataObject
import androidx.compose.material.icons.outlined.Dataset
import androidx.compose.material.icons.outlined.DeviceHub
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.ElectricalServices
import androidx.compose.material.icons.outlined.Equalizer
import androidx.compose.material.icons.outlined.Euro
import androidx.compose.material.icons.outlined.FilterVintage
import androidx.compose.material.icons.outlined.Flare
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Functions
import androidx.compose.material.icons.outlined.Gesture
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.GridOn
import androidx.compose.material.icons.outlined.HealthAndSafety
import androidx.compose.material.icons.outlined.Hexagon
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Hive
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Inventory
import androidx.compose.material.icons.outlined.Landscape
import androidx.compose.material.icons.outlined.Lens
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.Loop
import androidx.compose.material.icons.outlined.Medication
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.outlined.MultilineChart
import androidx.compose.material.icons.outlined.Opacity
import androidx.compose.material.icons.outlined.Pets
import androidx.compose.material.icons.outlined.Plumbing
import androidx.compose.material.icons.outlined.Polyline
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.QuestionMark
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material.icons.outlined.ScatterPlot
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.automirrored.outlined.ShowChart
import androidx.compose.material.icons.outlined.Spa
import androidx.compose.material.icons.outlined.SportsBaseball
import androidx.compose.material.icons.outlined.SquareFoot
import androidx.compose.material.icons.outlined.StackedLineChart
import androidx.compose.material.icons.outlined.Straighten
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material.icons.outlined.Tag
import androidx.compose.material.icons.outlined.Terrain
import androidx.compose.material.icons.outlined.Thermostat
import androidx.compose.material.icons.outlined.Timeline
import androidx.compose.material.icons.outlined.Transform
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material.icons.outlined.ViewInAr
import androidx.compose.material.icons.outlined.ViewModule
import androidx.compose.material.icons.outlined.Waves
import androidx.compose.material.icons.outlined.Whatshot
import androidx.compose.ui.graphics.vector.ImageVector
import es.rafael.calcnumerica.nativa.dominio.Modulo

/**
 * Fase 30C (decisión 14): el icono de cada módulo, para las tarjetas del catálogo, su rejilla y la cabecera de la tarea del módulo. Todos de
 * `material-icons-extended` (aprobado el 2026-12-02), en su estilo de contorno; R8 quita los que no se usan. Cada módulo tiene el suyo.
 */
val Modulo.icono: ImageVector
    get() = when (this) {
        Modulo.CALCULADORA -> Icons.Outlined.Calculate
        Modulo.VARIABLES_FUNCIONES -> Icons.Outlined.DataObject
        Modulo.RAICES -> Icons.Outlined.Functions
        Modulo.DERIVADAS -> Icons.AutoMirrored.Outlined.ShowChart
        Modulo.INTEGRALES -> Icons.Outlined.AreaChart
        Modulo.GRAFICOS -> Icons.Outlined.StackedLineChart
        Modulo.MATRICES -> Icons.Outlined.GridOn
        Modulo.SISTEMAS -> Icons.Outlined.AccountTree
        Modulo.INTERPOLACION -> Icons.Outlined.Polyline
        Modulo.POLINOMIOS -> Icons.AutoMirrored.Outlined.MultilineChart
        Modulo.ESTADISTICA -> Icons.Outlined.BarChart
        Modulo.TABLA_VALORES -> Icons.Outlined.TableChart
        Modulo.EXPLORADOR -> Icons.Outlined.TravelExplore
        Modulo.CONVERSOR -> Icons.Outlined.SwapHoriz
        Modulo.ENTEROS -> Icons.Outlined.Tag
        Modulo.COMA_FLOTANTE -> Icons.Outlined.Memory
        Modulo.FINANZAS -> Icons.Outlined.Euro
        Modulo.APLICACIONES_INTEGRAL -> Icons.Outlined.Landscape
        Modulo.ALGEBRA_EXACTA -> Icons.Outlined.ViewModule
        Modulo.ESTEQUIOMETRIA -> Icons.Outlined.Science
        Modulo.SIMPLIFICACION -> Icons.Outlined.CleaningServices
        Modulo.OPTIMIZACION -> Icons.Outlined.Terrain
        Modulo.EDO -> Icons.Outlined.Timeline
        Modulo.CONTORNO -> Icons.Outlined.Straighten
        Modulo.INTEGRALES_MULTIPLES -> Icons.Outlined.ViewInAr
        Modulo.SERIES -> Icons.Outlined.AllInclusive
        Modulo.ITERACIONES -> Icons.Outlined.Loop
        Modulo.APROXIMACION -> Icons.Outlined.AutoGraph
        Modulo.FOURIER -> Icons.Outlined.GraphicEq
        Modulo.OSCILADORES -> Icons.Outlined.Vibration
        Modulo.ORBITAL -> Icons.Outlined.Public
        Modulo.CIRCUITOS -> Icons.Outlined.ElectricalServices
        Modulo.CALOR_FISICO -> Icons.Outlined.Thermostat
        Modulo.MECANICA -> Icons.Outlined.SportsBaseball
        Modulo.ELECTROSTATICA -> Icons.Outlined.Bolt
        Modulo.SCHRODINGER_TIEMPO -> Icons.Outlined.Waves
        Modulo.TUBERIAS -> Icons.Outlined.Plumbing
        Modulo.CRECIMIENTO -> Icons.AutoMirrored.Outlined.TrendingUp
        Modulo.ECOLOGIA -> Icons.Outlined.Pets
        Modulo.EPIDEMIAS -> Icons.Outlined.Coronavirus
        Modulo.GENETICA -> Icons.Outlined.Biotech
        Modulo.NEURONAS -> Icons.Outlined.Psychology
        Modulo.ENZIMAS -> Icons.Outlined.Hive
        Modulo.ACIDO_BASE -> Icons.Outlined.Opacity
        Modulo.FARMACOCINETICA -> Icons.Outlined.Medication
        Modulo.CINETICA_QUIMICA -> Icons.Outlined.LocalFireDepartment
        Modulo.OPTICA -> Icons.Outlined.Lens
        Modulo.TERMODINAMICA -> Icons.Outlined.Whatshot
        Modulo.REACCION_DIFUSION -> Icons.Outlined.BlurOn
        Modulo.FISICA_ESTADISTICA -> Icons.Outlined.Casino
        Modulo.EDP -> Icons.Outlined.Equalizer
        Modulo.LAPLACE -> Icons.Outlined.Transform
        Modulo.STURM_LIOUVILLE -> Icons.Outlined.Hexagon
        Modulo.SCHRODINGER -> Icons.Outlined.Flare
        Modulo.ELEMENTOS_FINITOS -> Icons.Outlined.ChangeHistory
        Modulo.TEJIDO -> Icons.Outlined.Apps
        Modulo.RETARDOS -> Icons.Outlined.History
        Modulo.CAOS -> Icons.Outlined.Cyclone
        Modulo.COMPLEJA -> Icons.Outlined.FilterVintage
        Modulo.QUE_NUMERO -> Icons.Outlined.QuestionMark
        Modulo.GRAFOS -> Icons.Outlined.Hub
        Modulo.ALGEBRA_POLI -> Icons.Outlined.Category
        Modulo.PRIMITIVAS -> Icons.Outlined.Gesture
        Modulo.EDO_EXACTA -> Icons.Outlined.Spa
        Modulo.EC_INTEGRAL -> Icons.Outlined.Inventory
        Modulo.MULTIVARIANTE -> Icons.Outlined.ScatterPlot
        Modulo.COMBINATORIA -> Icons.Outlined.Route
        Modulo.PROGRAMAS -> Icons.Outlined.Code
        Modulo.VECTORIAL -> Icons.Outlined.Air
        Modulo.GRAFICOS_AVANZADOS -> Icons.Outlined.Insights
        Modulo.PROYECTOS -> Icons.Outlined.Folder
        Modulo.CUADERNO -> Icons.Outlined.EditNote
        Modulo.PARAMETROS -> Icons.Outlined.Tune
        Modulo.COMPARACIONES -> Icons.Outlined.Compare
        Modulo.LABORATORIOS -> Icons.Outlined.BubbleChart
        Modulo.ALGEBRA_MAS -> Icons.Outlined.SquareFoot
        Modulo.ALGEBRA_DISPERSA -> Icons.Outlined.Dataset
        Modulo.GRAFICOS_3D -> Icons.Outlined.DeviceHub
        Modulo.ESPECIALIZADOS -> Icons.Outlined.Construction
        Modulo.PRACTICAS -> Icons.Outlined.School
        Modulo.MODO_DOCENTE -> Icons.AutoMirrored.Outlined.MenuBook
        Modulo.DIAGNOSTICO -> Icons.Outlined.HealthAndSafety
    }
