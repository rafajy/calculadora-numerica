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
}

/**
 * Una tecla: [etiqueta] es lo que se ve (notación matemática, no texto de interfaz) y [descripcion] el texto
 * de accesibilidad (`null` = se lee la etiqueta). [favorita] se usa para listar las favoritas de la sesión.
 */
data class Tecla(
    val etiqueta: String,
    val accion: AccionTecla,
    @StringRes val descripcion: Int? = null,
    val activa: Boolean = true,
) {
    /** El nombre de función que inserta (`sin`), para marcarla como favorita; `null` si no inserta una función. */
    val funcion: String?
        get() = (accion as? AccionTecla.Insertar)?.texto?.takeIf { it.endsWith("(") && it.length > 1 }?.dropLast(1)
}

/** Las 8 familias de SPEC §3: cambian las 2 filas científicas; las otras 5 filas son siempre las mismas. */
enum class FamiliaTeclas(@StringRes val nombre: Int, val clave: String) {
    TRIG(R.string.familia_trig, "trig"),
    HIPERB(R.string.familia_hiperb, "hiperb"),
    POT_LOG(R.string.familia_pot_log, "pot_log"),
    COMPLEJOS(R.string.familia_complejos, "complejos"),
    ENTEROS(R.string.familia_enteros, "enteros"),
    COMBIN(R.string.familia_combin, "combin"),
    MIS_FX(R.string.familia_mis_fx, "mis_fx"),
    SIMBOLOS(R.string.familia_simbolos, "simbolos"),
}

/**
 * La disposición del teclado: 7 filas × 6 columnas = 42 teclas. Las filas 0 y 1 son científicas y dependen de
 * la [FamiliaTeclas]; las filas 2 a 6 son fijas (cifras, `e`, operadores, paréntesis y edición).
 */
object DisposicionTeclado {
    const val FILAS = 7
    const val COLUMNAS = 6
    const val FILAS_CIENTIFICAS = 2

    private fun f(nombre: String) = Tecla(nombre, AccionTecla.Insertar("$nombre("))
    private fun s(texto: String) = Tecla(texto, AccionTecla.Insertar(texto), DESCRIPCION_SIMBOLO[texto])

    /** Lo que TalkBack dice de las teclas que son solo un símbolo. */
    private val DESCRIPCION_SIMBOLO: Map<String, Int> = mapOf(
        "(" to R.string.tecla_abre, ")" to R.string.tecla_cierra, "×" to R.string.tecla_por, "÷" to R.string.tecla_entre, "+" to R.string.tecla_suma,
        "−" to R.string.tecla_resta, "." to R.string.tecla_punto, "," to R.string.tecla_coma, "^" to R.string.tecla_potencia, "!" to R.string.tecla_factorial,
        "%" to R.string.tecla_porcentaje, "=" to R.string.tecla_igual,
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
        FamiliaTeclas.ENTEROS to listOf(
            listOf(f("floor"), f("ceil"), f("round"), f("trunc"), f("sign"), f("abs")),
            listOf(f("mod"), f("rem"), f("max"), f("min"), f("fact"), f("sqrt")),
        ),
        FamiliaTeclas.COMBIN to listOf(
            listOf(f("nCr"), f("nPr"), f("fact"), f("max"), f("min"), f("mod")),
            listOf(f("rem"), f("floor"), f("ceil"), f("round"), f("trunc"), f("sign")),
        ),
        FamiliaTeclas.SIMBOLOS to listOf(
            listOf(s("y"), s("z"), s("a"), s("b"), s("c"), s("t")),
            listOf(s(";"), s("["), s("]"), s("i"), s("d"), s("n")),
        ),
    )

    /** Cuántas teclas «Mis f/x» caben (2 filas de 6). */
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

    /** Las 7 filas de la [familia]; [misFunciones] son los nombres de las funciones definidas (familia «Mis f/x»). */
    fun filas(familia: FamiliaTeclas, misFunciones: List<String> = emptyList()): List<List<Tecla>> {
        val cientificas = if (familia == FamiliaTeclas.MIS_FX) {
            val teclas = misFunciones.take(MAX_MIS_FUNCIONES).map { f(it) }
            val vacias = List(MAX_MIS_FUNCIONES - teclas.size) { Tecla("—", AccionTecla.Insertar(""), R.string.tecla_sin_funcion, activa = false) }
            (teclas + vacias).chunked(COLUMNAS)
        } else {
            familias.getValue(familia)
        }
        return cientificas + fijas
    }
}
