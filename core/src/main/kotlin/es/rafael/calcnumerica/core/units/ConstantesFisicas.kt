package es.rafael.calcnumerica.core.units

import java.lang.Math
import es.rafael.calcnumerica.core.common.Dimension

/**
 * Una constante física: su [nombre] en el lenguaje (empieza por `_`, como en las HP Prime, para no chocar con las variables), su [valor] en unidades
 * SI, su [dimension], el [simbolo] con que se escribe en los libros, su [descripcion] y si es [exacta] (definida en el SI desde 2019) o medida (con
 * la incertidumbre típica relativa [incertidumbre]).
 */
class ConstanteFisica internal constructor(
    val nombre: String,
    val simbolo: String,
    val descripcion: String,
    val valor: Double,
    val dimension: Dimension,
    /** La unidad SI con la que se muestra (`m/s`, `J·s`…); vacía si no tiene dimensión. */
    val unidad: String,
    val exacta: Boolean,
    val incertidumbre: Double = 0.0,
)

/**
 * Las constantes de CODATA 2022 (Mohr, Newell, Taylor y Tiesinga, «CODATA Recommended Values of the Fundamental Physical Constants: 2022», 2024;
 * physics.nist.gov/constants). Las del SI de 2019 (c, h, e, k, N_A) son exactas, y también las que se deducen solo de ellas (ħ, R, F, σ). g₀ es la
 * gravedad estándar (convencional, exacta).
 */
object ConstantesFisicas {
    private fun c(nombre: String, simbolo: String, descripcion: String, valor: Double, dimension: Dimension, unidad: String, exacta: Boolean, incertidumbre: Double = 0.0) =
        ConstanteFisica(nombre, simbolo, descripcion, valor, dimension, unidad, exacta, incertidumbre)

    private const val H = 6.62607015e-34
    private const val E = 1.602176634e-19
    private const val K_B = 1.380649e-23
    private const val N_A = 6.02214076e23

    val TODAS: List<ConstanteFisica> = listOf(
        c("_c", "c", "velocidad de la luz en el vacío", 299792458.0, Dimension.VELOCIDAD, "m/s", true),
        c("_h", "h", "constante de Planck", H, Dimension(m = 2, kg = 1, s = -1), "J·s", true),
        c("_hbar", "ħ", "constante de Planck reducida, h/2π", H / (2 * Math.PI), Dimension(m = 2, kg = 1, s = -1), "J·s", true),
        c("_e", "e", "carga elemental", E, Dimension.CARGA, "C", true),
        c("_kB", "k_B", "constante de Boltzmann", K_B, Dimension(m = 2, kg = 1, s = -2, k = -1), "J/K", true),
        c("_NA", "N_A", "constante de Avogadro", N_A, Dimension(mol = -1), "1/mol", true),
        c("_R", "R", "constante de los gases, N_A·k_B", N_A * K_B, Dimension(m = 2, kg = 1, s = -2, k = -1, mol = -1), "J/(mol·K)", true),
        c("_F", "F", "constante de Faraday, N_A·e", N_A * E, Dimension(s = 1, a = 1, mol = -1), "C/mol", true),
        c("_sigma", "σ", "constante de Stefan-Boltzmann", 5.670374419e-8, Dimension(kg = 1, s = -3, k = -4), "W/(m²·K⁴)", true),
        c("_g0", "g₀", "gravedad estándar", 9.80665, Dimension.ACELERACION, "m/s²", true),
        c("_G", "G", "constante de gravitación universal", 6.67430e-11, Dimension(m = 3, kg = -1, s = -2), "m³/(kg·s²)", false, 2.2e-5),
        c("_me", "mₑ", "masa del electrón", 9.1093837139e-31, Dimension.MASA, "kg", false, 3.1e-10),
        c("_mp", "mₚ", "masa del protón", 1.67262192595e-27, Dimension.MASA, "kg", false, 3.1e-10),
        c("_u", "u", "unidad de masa atómica", 1.66053906892e-27, Dimension.MASA, "kg", false, 3.1e-10),
        c("_eps0", "ε₀", "permitividad del vacío", 8.8541878188e-12, Dimension.CAPACIDAD + Dimension(m = -1), "F/m", false, 1.6e-10),
        c("_mu0", "μ₀", "permeabilidad del vacío", 1.25663706127e-6, Dimension.INDUCTANCIA + Dimension(m = -1), "N/A²", false, 1.6e-10),
        c("_alpha", "α", "constante de estructura fina", 7.2973525643e-3, Dimension.SIN, "", false, 1.6e-10),
        c("_a0", "a₀", "radio de Bohr", 5.29177210544e-11, Dimension.LONGITUD, "m", false, 1.6e-10),
    )

    private val porNombre = TODAS.associateBy { it.nombre }

    fun buscar(nombre: String): ConstanteFisica? = porNombre[nombre]
}
