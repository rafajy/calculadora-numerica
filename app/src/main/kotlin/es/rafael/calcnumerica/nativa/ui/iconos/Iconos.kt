package es.rafael.calcnumerica.nativa.ui.iconos

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * Los iconos de la barra (fase 16A), dibujados aquí con trazos en un lienzo de 24 × 24 (sin librería de iconos: decisión tuya). Son negros y el
 * `Icon` de Material los tiñe con el color que toque, así que valen para el tema claro y el oscuro.
 */
object Iconos {
    private fun icono(nombre: String, trazos: String, rellenos: String = ""): ImageVector =
        ImageVector.Builder(nombre, 24.dp, 24.dp, 24f, 24f).apply {
            addPath(addPathNodes(trazos), stroke = SolidColor(Color.Black), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
            if (rellenos.isNotEmpty()) addPath(addPathNodes(rellenos), fill = SolidColor(Color.Black))
        }.build()

    /** Una calculadora: el cuerpo, la pantalla y seis teclas. */
    val Calculadora: ImageVector by lazy {
        icono(
            "calculadora",
            "M7,2.5 H17 A2,2 0 0 1 19,4.5 V19.5 A2,2 0 0 1 17,21.5 H7 A2,2 0 0 1 5,19.5 V4.5 A2,2 0 0 1 7,2.5 Z M8,6 H16 V9.5 H8 Z",
            "M8.8,13 m-1.3,0 a1.3,1.3 0 1,0 2.6,0 a1.3,1.3 0 1,0 -2.6,0 M12,13 m-1.3,0 a1.3,1.3 0 1,0 2.6,0 a1.3,1.3 0 1,0 -2.6,0 " +
                "M15.2,13 m-1.3,0 a1.3,1.3 0 1,0 2.6,0 a1.3,1.3 0 1,0 -2.6,0 M8.8,17 m-1.3,0 a1.3,1.3 0 1,0 2.6,0 a1.3,1.3 0 1,0 -2.6,0 " +
                "M12,17 m-1.3,0 a1.3,1.3 0 1,0 2.6,0 a1.3,1.3 0 1,0 -2.6,0 M15.2,17 m-1.3,0 a1.3,1.3 0 1,0 2.6,0 a1.3,1.3 0 1,0 -2.6,0",
        )
    }

    /** «x =»: las variables. */
    val Variables: ImageVector by lazy { icono("variables", "M3.5,7 L10,16 M10,7 L3.5,16 M13.5,9.5 H20.5 M13.5,13.5 H20.5") }

    /** Unos ejes y una curva: las funciones. */
    val Funciones: ImageVector by lazy { icono("funciones", "M3.5,20.5 H21 M3.5,20.5 V3 M5,17 C9,17 9,6 13,8.5 S17,15 20.5,5") }

    /** Cuatro casillas: el catálogo de módulos. */
    val Modulos: ImageVector by lazy { icono("modulos", "M4,4 H10 V10 H4 Z M14,4 H20 V10 H14 Z M4,14 H10 V20 H4 Z M14,14 H20 V20 H14 Z") }

    /** Una lupa. */
    val Buscar: ImageVector by lazy { icono("buscar", "M16,10 A6,6 0 1 1 4,10 A6,6 0 1 1 16,10 Z M14.5,14.5 L20.5,20.5") }

    /** Una flecha hacia la izquierda. */
    val Volver: ImageVector by lazy { icono("volver", "M15,4.5 L7.5,12 L15,19.5") }

    /** Tres puntos en vertical: el menú. */
    val Menu: ImageVector by lazy {
        icono(
            "menu", "",
            "M12,5 m-1.9,0 a1.9,1.9 0 1,0 3.8,0 a1.9,1.9 0 1,0 -3.8,0 M12,12 m-1.9,0 a1.9,1.9 0 1,0 3.8,0 a1.9,1.9 0 1,0 -3.8,0 " +
                "M12,19 m-1.9,0 a1.9,1.9 0 1,0 3.8,0 a1.9,1.9 0 1,0 -3.8,0",
        )
    }

    /** Fase 29A: una «i» en un círculo: la ayuda de la pantalla. */
    val Info: ImageVector by lazy { icono("info", "M21,12 A9,9 0 1 1 3,12 A9,9 0 1 1 21,12 Z M12,11 V17", "M12,7.5 m-1.3,0 a1.3,1.3 0 1,0 2.6,0 a1.3,1.3 0 1,0 -2.6,0") }

    /** Fase 29A: cuatro esquinas hacia fuera: ampliar una gráfica. */
    val Ampliar: ImageVector by lazy { icono("ampliar", "M4,9 V4 H9 M15,4 H20 V9 M20,15 V20 H15 M9,20 H4 V15") }

    /** Fase 29A: cuatro esquinas hacia dentro: volver al tamaño normal. */
    val Reducir: ImageVector by lazy { icono("reducir", "M9,4 V9 H4 M20,9 H15 V4 M15,20 V15 H20 M4,15 H9 V20") }

    /** Fase 29A, tras el piloto: un triángulo de «reproducir»: el botón Calcular. */
    val Ejecutar: ImageVector by lazy { icono("ejecutar", "M7.5,4.5 L19,12 L7.5,19.5 Z", "M7.5,4.5 L19,12 L7.5,19.5 Z") }

    /** Fase 29B: Ayuda (un interrogante en un círculo) y Ajustes (un engranaje), para la cabecera compacta del catálogo. */
    val Ayuda: ImageVector by lazy { icono("ayuda", "M21,12 A9,9 0 1 1 3,12 A9,9 0 1 1 21,12 Z M9.5,9.5 A2.5,2.5 0 1 1 13,11.8 C12.3,12.2 12,12.7 12,13.5 V14", "M12,17 m-1.2,0 a1.2,1.2 0 1,0 2.4,0 a1.2,1.2 0 1,0 -2.4,0") }
    val Ajustes: ImageVector by lazy { icono("ajustes", "M15.5,12 A3.5,3.5 0 1 1 8.5,12 A3.5,3.5 0 1 1 15.5,12 Z M12,2.5 V5.5 M12,18.5 V21.5 M2.5,12 H5.5 M18.5,12 H21.5 M5.3,5.3 L7.4,7.4 M16.6,16.6 L18.7,18.7 M5.3,18.7 L7.4,16.6 M16.6,7.4 L18.7,5.3") }

    /** Fase 29B: una estrella vacía (marcar como favorito) y rellena (favorito). */
    val Estrella: ImageVector by lazy { icono("estrella", ESTRELLA) }
    val EstrellaLlena: ImageVector by lazy { icono("estrella_llena", ESTRELLA, ESTRELLA) }

    /** Fase 29A: un lápiz: editar el formulario plegado. */
    val Editar: ImageVector by lazy { icono("editar", "M4,20 L5,15.5 L15.5,5 A2.1,2.1 0 0 1 19,8.5 L8.5,19 Z M13.5,7 L17,10.5") }
}

private const val ESTRELLA = "M12,3.5 L14.5,8.9 L20.4,9.6 L16,13.6 L17.2,19.5 L12,16.5 L6.8,19.5 L8,13.6 L3.6,9.6 L9.5,8.9 Z"
