package es.rafael.calcnumerica.nativa.ui.teclado

import androidx.annotation.StringRes
import es.rafael.calcnumerica.nativa.R

/** Lo que hace una tecla al pulsarla. */
sealed interface AccionTecla {
    data class Insertar(val texto: String) : AccionTecla
    data object Borrar : AccionTecla
    data object Limpiar : AccionTecla
    data object Izquierda : AccionTecla
    data object Derecha : AccionTecla

    /** Cambia entre minúsculas y mayúsculas en el teclado de letras. */
    data object Mayusculas : AccionTecla
}

/**
 * Una tecla: [etiqueta] es lo que se ve (notación matemática, no texto de interfaz) y [descripcion] el texto
 * de accesibilidad (`null` = se lee la etiqueta). [marcada]: un interruptor encendido (las mayúsculas).
 */
data class Tecla(
    val etiqueta: String,
    val accion: AccionTecla,
    @StringRes val descripcion: Int? = null,
    val activa: Boolean = true,
    val marcada: Boolean = false,
) {
    /** El nombre de función que inserta (`sin`), para marcarla como favorita; `null` si no inserta una función. */
    val funcion: String?
        get() = (accion as? AccionTecla.Insertar)?.texto?.takeIf { it.endsWith("(") && it.length > 1 }?.dropLast(1)
}

/**
 * Las familias del teclado (SPEC §3; ampliadas en la fase 16B): cambian las 2 filas científicas; ABC cambia además las 3 siguientes por las letras.
 * [nombre] es el nombre completo (accesibilidad) y [corto] lo que cabe en la pestaña.
 */
enum class FamiliaTeclas(@StringRes val nombre: Int, @StringRes val corto: Int, val clave: String) {
    TRIG(R.string.familia_trig, R.string.familia_trig, "trig"),
    HIPERB(R.string.familia_hiperb, R.string.familia_hiperb, "hiperb"),
    POT_LOG(R.string.familia_pot_log, R.string.familia_pot_log, "pot_log"),
    COMPLEJOS(R.string.familia_complejos, R.string.pestana_complejos, "complejos"),
    ENTEROS(R.string.familia_enteros, R.string.familia_enteros, "enteros"),
    ESTAD(R.string.familia_estadistica, R.string.pestana_estadistica, "estad"),
    MATRICES(R.string.grupo_matrices, R.string.grupo_matrices, "matrices"),
    POLINOMIOS(R.string.familia_polinomios, R.string.pestana_polinomios, "polinomios"),
    /** Fase 17H: unidades entre llaves, conversión y constantes físicas (en el perfil «Ciencias», en lugar de Polinomios). */
    FISICA(R.string.familia_fisica, R.string.familia_fisica, "fisica"),
    MIS_FX(R.string.familia_mis_fx, R.string.familia_mis_fx, "mis_fx"),
    MIS_VAR(R.string.familia_mis_var, R.string.pestana_mis_var, "mis_var"),
    ABC(R.string.familia_abc, R.string.pestana_abc, "abc"),
}

/**
 * La disposición del teclado: 7 filas × 6 columnas = 42 teclas. Las filas 0 y 1 son científicas y dependen de
 * la [FamiliaTeclas]; las filas 2 a 6 son fijas (cifras, `e`, operadores, paréntesis y edición), salvo en ABC, donde las 5 primeras son letras.
 */
object DisposicionTeclado {
    const val FILAS = 7
    const val COLUMNAS = 6
    const val FILAS_CIENTIFICAS = 2

    /** Las filas de letras del teclado ABC. */
    const val FILAS_LETRAS = 5

    private fun f(nombre: String) = Tecla(nombre, AccionTecla.Insertar("$nombre("))
    private fun s(texto: String) = Tecla(texto, AccionTecla.Insertar(texto), DESCRIPCION_SIMBOLO[texto])

    /** Lo que TalkBack dice de las teclas que son solo un símbolo. */
    private val DESCRIPCION_SIMBOLO: Map<String, Int> = mapOf(
        "(" to R.string.tecla_abre, ")" to R.string.tecla_cierra, "×" to R.string.tecla_por, "÷" to R.string.tecla_entre, "+" to R.string.tecla_suma,
        "−" to R.string.tecla_resta, "." to R.string.tecla_punto, "," to R.string.tecla_coma, "^" to R.string.tecla_potencia, "!" to R.string.tecla_factorial,
        "%" to R.string.tecla_porcentaje, "=" to R.string.tecla_igual, "[" to R.string.tecla_abre_corchete, "]" to R.string.tecla_cierra_corchete,
        ";" to R.string.tecla_punto_y_coma, "[[" to R.string.tecla_abre_matriz, "]]" to R.string.tecla_cierra_matriz, "^-1" to R.string.tecla_inversa,
        "^2" to R.string.tecla_cuadrado, "_" to R.string.tecla_guion_bajo,
        "{" to R.string.tecla_abre_llave, "}" to R.string.tecla_cierra_llave, "→{" to R.string.tecla_convertir,
    )

    private val familias: Map<FamiliaTeclas, List<List<Tecla>>> = mapOf(
        FamiliaTeclas.TRIG to listOf(
            listOf(f("sin"), f("cos"), f("tan"), f("asin"), f("acos"), f("atan")),
            listOf(f("atan2"), f("deg"), f("rad"), f("hypot"), f("abs"), f("sqrt")),
        ),
        FamiliaTeclas.HIPERB to listOf(
            listOf(f("sinh"), f("cosh"), f("tanh"), f("asinh"), f("acosh"), f("atanh")),
            listOf(f("exp"), f("ln"), f("log"), f("log2"), f("sqrt"), f("cbrt")),
        ),
        FamiliaTeclas.POT_LOG to listOf(
            listOf(f("sqrt"), f("cbrt"), f("root"), f("pow"), s("^2"), f("hypot")),
            listOf(f("exp"), f("ln"), f("log"), f("log2"), f("abs"), f("sign")),
        ),
        FamiliaTeclas.COMPLEJOS to listOf(
            listOf(s("i"), f("re"), f("im"), f("conj"), f("arg"), f("abs")),
            listOf(f("sqrt"), f("exp"), f("ln"), f("pow"), f("cbrt"), f("root")),
        ),
        // fase 17C: «Combin.» repetía 10 de sus 12 teclas con Enteros; nCr y nPr pasan aquí y su pestaña es ahora «Estad.»
        FamiliaTeclas.ENTEROS to listOf(
            listOf(f("floor"), f("ceil"), f("round"), f("trunc"), f("sign"), f("mod")),
            listOf(f("rem"), f("max"), f("min"), f("fact"), f("nCr"), f("nPr")),
        ),
        FamiliaTeclas.ESTAD to listOf(
            listOf(f("mean"), f("median"), f("std"), f("var"), f("normcdf"), f("norminv")),
            listOf(f("normpdf"), f("tcdf"), f("tinv"), f("chi2cdf"), f("binomcdf"), f("poisscdf")),
        ),
        FamiliaTeclas.MATRICES to listOf(
            listOf(f("det"), f("trace"), f("rank"), f("cond"), f("matnorm"), s("^-1")),
            listOf(s("[["), s("]]"), s("["), s("]"), s(";"), s("^2")),
        ),
        // fase 17B: un polinomio es [coeficientes de mayor a menor grado]
        FamiliaTeclas.POLINOMIOS to listOf(
            listOf(f("roots"), f("polyval"), f("polyder"), f("polyint"), f("polyadd"), f("polymul")),
            // fase 17D: sum y prod en lugar de i y ^ (que ya están en Complejos y en las teclas fijas)
            listOf(f("polydiv"), f("polyrem"), s("["), s("]"), f("sum"), f("prod")),
        ),
        // fase 17H: 3{km/h} →{m/s}; las 18 constantes están en «Todas f(x)»
        FamiliaTeclas.FISICA to listOf(
            listOf(s("{"), s("}"), s("→{"), s("_c"), s("_h"), s("_hbar")),
            listOf(s("_e"), s("_kB"), s("_NA"), s("_G"), s("_me"), s("_g0")),
        ),
    )

    /** Cuántas teclas «Mis f/x» o «Mis variables» caben (2 filas de 6). */
    const val MAX_MIS_FUNCIONES = FILAS_CIENTIFICAS * COLUMNAS

    /** Las teclas fijas (filas 2 a 6). */
    private val fijas: List<List<Tecla>> = listOf(
        listOf(s("7"), s("8"), s("9"), s("("), s(")"), Tecla("C", AccionTecla.Limpiar, R.string.tecla_limpiar)),
        listOf(s("4"), s("5"), s("6"), s("×"), s("÷"), Tecla("⌫", AccionTecla.Borrar, R.string.tecla_borrar)),
        listOf(s("1"), s("2"), s("3"), s("+"), s("−"), s("Ans")),
        listOf(s("0"), s("."), s("e"), s(","), s("^"), s("π")),
        listOf(
            Tecla("←", AccionTecla.Izquierda, R.string.tecla_izquierda),
            Tecla("→", AccionTecla.Derecha, R.string.tecla_derecha),
            s("!"), s("%"), s("="), s("x"),
        ),
    )

    /** Las 27 letras (con la ñ) y el guion bajo, en el orden del teclado ABC. */
    private const val LETRAS = "abcdefghijklmnñopqrstuvwxyz"

    /** Las 5 filas de letras: 27 letras, el guion bajo, mayúsculas y borrar. */
    private fun letras(mayusculas: Boolean): List<List<Tecla>> {
        val teclas = LETRAS.map { c -> (if (mayusculas) c.uppercaseChar() else c).toString().let { Tecla(it, AccionTecla.Insertar(it)) } } +
            s("_") +
            Tecla("⇧", AccionTecla.Mayusculas, if (mayusculas) R.string.tecla_mayusculas_activadas else R.string.tecla_mayusculas, marcada = mayusculas) +
            Tecla("⌫", AccionTecla.Borrar, R.string.tecla_borrar)
        return teclas.chunked(COLUMNAS)
    }

    /** 12 teclas para una lista de nombres del usuario (las que faltan, desactivadas). */
    private fun propias(teclas: List<Tecla>, vacia: Int): List<List<Tecla>> {
        val usadas = teclas.take(MAX_MIS_FUNCIONES)
        val vacias = List(MAX_MIS_FUNCIONES - usadas.size) { Tecla("—", AccionTecla.Insertar(""), vacia, activa = false) }
        return (usadas + vacias).chunked(COLUMNAS)
    }

    /**
     * Las 7 filas de la [familia]; [misFunciones] y [misVariables] son los nombres definidos en el proyecto (familias «Mis f/x» y «Mis variables») y
     * [mayusculas], si el teclado de letras está en mayúsculas.
     */
    fun filas(familia: FamiliaTeclas, misFunciones: List<String> = emptyList(), misVariables: List<String> = emptyList(), mayusculas: Boolean = false): List<List<Tecla>> =
        when (familia) {
            FamiliaTeclas.ABC -> letras(mayusculas) + fijas.takeLast(FILAS - FILAS_LETRAS)
            FamiliaTeclas.MIS_FX -> propias(misFunciones.map { f(it) }, R.string.tecla_sin_funcion) + fijas
            FamiliaTeclas.MIS_VAR -> propias(misVariables.map { Tecla(it, AccionTecla.Insertar(it)) }, R.string.tecla_sin_variable) + fijas
            else -> familias.getValue(familia) + fijas
        }
}
