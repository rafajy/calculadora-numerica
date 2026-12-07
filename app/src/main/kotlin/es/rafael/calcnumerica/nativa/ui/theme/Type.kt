package es.rafael.calcnumerica.nativa.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import es.rafael.calcnumerica.nativa.R

/**
 * Fase 30A: Inter (OFL 1.1, `assets/licencias/Inter-OFL.txt`), recortada a los caracteres que usa la app. Los que no tenga (algún símbolo raro)
 * los dibuja Android con la fuente del sistema.
 */
val FamiliaInter = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold),
)

private val base = Typography()

/** La escala de Material 3 en Inter, con más peso en los títulos y las etiquetas para que la jerarquía se vea de un vistazo. */
val Tipografia = Typography(
    displayLarge = base.displayLarge.copy(fontFamily = FamiliaInter),
    displayMedium = base.displayMedium.copy(fontFamily = FamiliaInter),
    displaySmall = base.displaySmall.copy(fontFamily = FamiliaInter),
    headlineLarge = base.headlineLarge.copy(fontFamily = FamiliaInter, fontWeight = FontWeight.SemiBold),
    headlineMedium = base.headlineMedium.copy(fontFamily = FamiliaInter, fontWeight = FontWeight.SemiBold),
    headlineSmall = base.headlineSmall.copy(fontFamily = FamiliaInter, fontWeight = FontWeight.SemiBold),
    titleLarge = base.titleLarge.copy(fontFamily = FamiliaInter, fontWeight = FontWeight.SemiBold),
    titleMedium = base.titleMedium.copy(fontFamily = FamiliaInter, fontWeight = FontWeight.SemiBold),
    titleSmall = base.titleSmall.copy(fontFamily = FamiliaInter, fontWeight = FontWeight.SemiBold),
    bodyLarge = base.bodyLarge.copy(fontFamily = FamiliaInter),
    bodyMedium = base.bodyMedium.copy(fontFamily = FamiliaInter),
    bodySmall = base.bodySmall.copy(fontFamily = FamiliaInter),
    labelLarge = base.labelLarge.copy(fontFamily = FamiliaInter, fontWeight = FontWeight.SemiBold),
    labelMedium = base.labelMedium.copy(fontFamily = FamiliaInter, fontWeight = FontWeight.Medium),
    labelSmall = base.labelSmall.copy(fontFamily = FamiliaInter, fontWeight = FontWeight.Medium),
)

/** Para tablas y el editor de expresiones: ancho fijo, así las columnas de dígitos y el cursor se alinean. */
val EstiloNumerico = TextStyle(fontFamily = es.rafael.calcnumerica.nativa.plataforma.FamiliaMonoespaciada)

/**
 * Fase 30A: para las cifras destacadas (la principal de un resultado, la de la calculadora): Inter con cifras tabulares (`tnum`, todas del mismo
 * ancho, así no bailan al cambiar) y la coma y el signo de la misma familia que el texto que las rodea.
 */
val EstiloCifra = TextStyle(fontFamily = FamiliaInter, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum")
