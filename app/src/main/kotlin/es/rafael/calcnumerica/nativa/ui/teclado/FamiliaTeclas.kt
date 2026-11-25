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

    /** La tecla ⇧ (fase 18A): la siguiente pulsación da la alternativa de la tecla; pulsada otra vez, vuelve al teclado normal. */
    data object Alternativa : AccionTecla

    /** El cursor al principio o al final del texto (las alternativas de ← y →). */
    data object Inicio : AccionTecla
    data object Fin : AccionTecla
}

/**
 * Una tecla: [etiqueta] es lo que se ve (notación matemática, no texto de interfaz) y [descripcion] el texto
 * de accesibilidad (`null` = se lee la etiqueta). [marcada]: un interruptor encendido (las mayúsculas, la ⇧).
 * [alternativa]: lo que da con la tecla ⇧ (fase 18A), que se dibuja en pequeño en una esquina.
 * [ancho]: cuántas columnas ocupa (la barra espaciadora de ABC, fase 18D); [etiquetaVista]: un texto de interfaz que se ve en lugar de la
 * [etiqueta] (la barra espaciadora, cuya etiqueta es el propio espacio).
 */
data class Tecla(
    val etiqueta: String,
    val accion: AccionTecla,
    @StringRes val descripcion: Int? = null,
    val activa: Boolean = true,
    val marcada: Boolean = false,
    val alternativa: Tecla? = null,
    val ancho: Int = 1,
    @StringRes val etiquetaVista: Int? = null,
) {
    /** El nombre de función que inserta (`sin`), para marcarla como favorita; `null` si no inserta una función. */
    val funcion: String?
        get() = (accion as? AccionTecla.Insertar)?.texto?.takeIf { it.endsWith("(") && it.length > 1 }?.dropLast(1)

    /** La tecla que vale al pulsarla: su alternativa si la ⇧ está [activa] y la tiene; si no, ella misma. */
    fun efectiva(activa: Boolean): Tecla = if (activa) alternativa ?: this else this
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
    /** Fase 21C: teoría de números (mcd, primos, factorización, aritmética modular, resto chino, fracciones continuas y bits). */
    TEORIA(R.string.familia_teoria, R.string.pestana_teoria, "teoria"),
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
 * la [FamiliaTeclas]; las filas 2 a 6 son fijas (cifras, `e`, operadores, paréntesis y edición). ABC es otro teclado (fase 18D): 7 filas × 10, con
 * cifras, letras, operadores y edición a la vez.
 */
object DisposicionTeclado {
    const val FILAS = 7
    const val COLUMNAS = 6
    const val FILAS_CIENTIFICAS = 2

    /** Las columnas del teclado ABC (fase 18D), como el teclado de letras de un móvil. */
    const val COLUMNAS_ABC = 10

    /** Las filas que se pintan con el color de las científicas: en ABC, las de letras. */
    fun filasColorCientifico(familia: FamiliaTeclas): IntRange = if (familia == FamiliaTeclas.ABC) 1..3 else 0 until FILAS_CIENTIFICAS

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
        "<" to R.string.tecla_menor, ">" to R.string.tecla_mayor,
        "^3" to R.string.tecla_cubo, "±" to R.string.tecla_mas_menos, "10^" to R.string.tecla_diez_elevado, "2^" to R.string.tecla_dos_elevado,
    )

    /** Una tecla de función (`sin` → `sin(`) o de símbolo (`^2`, `_c`, `[[`), según su etiqueta. */
    private fun k(etiqueta: String): Tecla = if (etiqueta.first().isLetter()) f(etiqueta) else s(etiqueta)

    /** Una tecla con su alternativa (fase 18A): `p("sin", "asin")`. */
    private fun p(principal: String, alternativa: String): Tecla = k(principal).copy(alternativa = k(alternativa))

    /**
     * Fase 18B: las filas científicas con el teclado alternativo. Lo que ya es la alternativa de otra tecla a la vista (también de las fijas: `[ ] { } ;
     * _ →{ √ i % y`) no tiene además tecla propia, y los huecos se llenan con funciones de otras familias que se usan con las de esta (así se cambia
     * menos de pestaña). Cada tecla lleva su alternativa: la inversa o la pareja natural.
     */
    private val familiasConAlternativas: Map<FamiliaTeclas, List<List<Tecla>>> by lazy {
        mapOf(
            FamiliaTeclas.TRIG to listOf(
                listOf(p("sin", "asin"), p("cos", "acos"), p("tan", "atan"), p("atan2", "hypot"), p("deg", "rad"), p("abs", "arg")),
                listOf(p("sinh", "asinh"), p("cosh", "acosh"), p("tanh", "atanh"), p("exp", "ln"), p("^2", "^3"), p("log", "10^")),
            ),
            FamiliaTeclas.HIPERB to listOf(
                listOf(p("sinh", "asinh"), p("cosh", "acosh"), p("tanh", "atanh"), p("exp", "ln"), p("log", "10^"), p("log2", "2^")),
                listOf(p("sin", "asin"), p("cos", "acos"), p("tan", "atan"), p("^2", "^3"), p("cbrt", "root"), p("abs", "sign")),
            ),
            FamiliaTeclas.POT_LOG to listOf(
                listOf(p("^2", "^3"), p("cbrt", "root"), p("pow", "hypot"), p("exp", "ln"), p("log", "10^"), p("log2", "2^")),
                listOf(p("abs", "sign"), p("floor", "ceil"), p("round", "trunc"), p("mod", "rem"), p("max", "min"), p("nCr", "nPr")),
            ),
            FamiliaTeclas.COMPLEJOS to listOf(
                listOf(p("re", "im"), p("abs", "arg"), p("conj", "sign"), p("exp", "ln"), p("pow", "root"), p("^2", "^3")),
                listOf(p("sin", "asin"), p("cos", "acos"), p("tan", "atan"), p("sinh", "asinh"), p("cosh", "acosh"), p("log", "10^")),
            ),
            FamiliaTeclas.ENTEROS to listOf(
                listOf(p("floor", "ceil"), p("round", "trunc"), p("mod", "rem"), p("max", "min"), p("nCr", "nPr"), p("fact", "sign")),
                listOf(p("sum", "prod"), p("abs", "hypot"), p("^2", "^3"), p("log", "10^"), p("log2", "2^"), p("exp", "ln")),
            ),
            // fase 21C: con la ⇧, también las operaciones de bits
            FamiliaTeclas.TEORIA to listOf(
                listOf(p("gcd", "lcm"), p("egcd", "modinv"), p("isprime", "nextprime"), p("factor", "divisors"), p("modpow", "totient"), p("crt", "mod")),
                listOf(p("cf", "rat"), p("band", "bor"), p("bxor", "shl"), p("shr", "floor"), p("round", "fact"), p("nCr", "nPr")),
            ),
            FamiliaTeclas.ESTAD to listOf(
                listOf(p("mean", "median"), p("std", "var"), p("normcdf", "norminv"), p("normpdf", "chi2cdf"), p("tcdf", "tinv"), p("binomcdf", "poisscdf")),
                listOf(p("sum", "prod"), p("max", "min"), p("nCr", "nPr"), p("floor", "ceil"), p("round", "trunc"), p("^2", "^3")),
            ),
            FamiliaTeclas.MATRICES to listOf(
                listOf(p("det", "trace"), p("rank", "cond"), p("matnorm", "abs"), p("^-1", "^2"), p("[[", "]]"), p("max", "min")),
                // fase 28D: expm, sqrtm y logm en lugar de los redondeos (que están en Enteros)
                listOf(p("mean", "median"), p("std", "var"), p("expm", "sqrtm"), p("logm", "round"), p("exp", "ln"), p("log", "10^")),
            ),
            FamiliaTeclas.POLINOMIOS to listOf(
                listOf(p("roots", "polyval"), p("polyder", "polyint"), p("polyadd", "polyrem"), p("polymul", "polydiv"), p("sum", "prod"), p("re", "im")),
                listOf(p("abs", "arg"), p("conj", "sign"), p("^2", "^3"), p("max", "min"), p("round", "trunc"), p("exp", "ln")),
            ),
            // las 18 constantes: las de siempre con las que no tenían tecla (R = N_A·k_B, F = N_A·e, u = (1 g/mol)/N_A…)
            FamiliaTeclas.FISICA to listOf(
                listOf(p("_c", "_alpha"), p("_h", "_hbar"), p("_e", "_F"), p("_kB", "_R"), p("_NA", "_u"), p("_G", "_g0")),
                // fase 19G: ± para los valores con incertidumbre, (9.81±0.02){m/s^2}
                listOf(p("_me", "_mp"), p("_eps0", "_mu0"), p("_sigma", "_a0"), p("±", "^2"), p("exp", "ln"), p("log", "10^")),
            ),
        )
    }

    /** La raíz cuadrada como alternativa de ^ y de ^2: se ve √ y escribe `sqrt(`. */
    private val RAIZ = Tecla("√", AccionTecla.Insertar("sqrt("), R.string.tecla_raiz)

    /**
     * Fase 18A: las alternativas de las teclas fijas (las cifras, C, ⌫, e y = no tienen). `<` y `>` (comparaciones de la 21A) van en la coma y el
     * punto, como ⇧+, y ⇧+. en el teclado de un ordenador.
     */
    private val ALTERNATIVAS_FIJAS: Map<String, Tecla> by lazy {
        mapOf(
            "(" to s("["), ")" to s("]"), "×" to s("{"), "÷" to s("}"), "+" to s(";"), "−" to s("_"), "Ans" to s("→{"), "^" to RAIZ,
            "π" to s("i"), "!" to s("%"), "x" to s("y"), "," to s("<"), "." to s(">"),
            "←" to Tecla("⇤", AccionTecla.Inicio, R.string.tecla_inicio), "→" to Tecla("⇥", AccionTecla.Fin, R.string.tecla_fin),
        )
    }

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
            // fase 21C: cf en lugar de sign (que está en Pot/Log)
            listOf(f("floor"), f("ceil"), f("round"), f("trunc"), f("cf"), f("mod")),
            listOf(f("rem"), f("max"), f("min"), f("fact"), f("nCr"), f("nPr")),
        ),
        // fase 21C: teoría de números; las de bits, con la ⇧ o en «Todas f(x)»
        FamiliaTeclas.TEORIA to listOf(
            listOf(f("gcd"), f("lcm"), f("egcd"), f("isprime"), f("nextprime"), f("factor")),
            listOf(f("divisors"), f("totient"), f("modpow"), f("modinv"), f("crt"), f("rat")),
        ),
        FamiliaTeclas.ESTAD to listOf(
            listOf(f("mean"), f("median"), f("std"), f("var"), f("normcdf"), f("norminv")),
            listOf(f("normpdf"), f("tcdf"), f("tinv"), f("chi2cdf"), f("binomcdf"), f("poisscdf")),
        ),
        FamiliaTeclas.MATRICES to listOf(
            listOf(f("det"), f("trace"), f("rank"), f("cond"), f("matnorm"), s("^-1")),
            // fase 28D: expm, sqrtm y logm solo con la ⇧ (como los bits en Teoría) y en «Todas f(x)»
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

    /** Las teclas fijas (filas 2 a 6), sin alternativas: como antes de la fase 18A. */
    private val fijasSimples: List<List<Tecla>> = listOf(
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

    /** La tecla ⇧, encendida o no. */
    private fun teclaAlternativa(activa: Boolean) =
        Tecla("⇧", AccionTecla.Alternativa, if (activa) R.string.tecla_alternativas_activadas else R.string.tecla_alternativas, marcada = activa)

    /** Las teclas fijas con el teclado alternativo: ⇧ en lugar de % (que pasa a ser la alternativa de !) y las alternativas de cada tecla. */
    private fun fijasConAlternativas(activa: Boolean): List<List<Tecla>> = fijasSimples.map { fila ->
        fila.map { t -> if (t.etiqueta == "%") teclaAlternativa(activa) else t.copy(alternativa = ALTERNATIVAS_FIJAS[t.etiqueta]) }
    }

    private fun fijas(alternativas: Boolean, activa: Boolean) = if (alternativas) fijasConAlternativas(activa) else fijasSimples

    /** Las filas científicas de una familia: con el teclado alternativo, las de la fase 18B (sin repetir); sin él, las de siempre. */
    private fun cientificas(familia: FamiliaTeclas, alternativas: Boolean) =
        if (alternativas) familiasConAlternativas.getValue(familia) else familias.getValue(familia)

    private fun letras(fila: String, mayusculas: Boolean): List<Tecla> =
        fila.map { c -> (if (mayusculas) c.uppercaseChar() else c).toString().let { Tecla(it, AccionTecla.Insertar(it)) } }

    /**
     * El teclado ABC (fase 18D, `correcciones.txt`): 7 filas × 10, como el de un móvil, para escribir `f(x, y) = sin(x)/(1+x^2 exp(-x))`,
     * `[[1,2],[2,3]]` o `3{km/h} →{m/s}` sin cambiar de teclado. Cifras; las 27 letras en QWERTY español con ⇪, el guion bajo y ⌫;
     * paréntesis, corchetes, llaves, separadores, = y ^; operadores, punto, !, %, π, Ans y C; y la edición con la barra espaciadora, < y >.
     * Todo tiene tecla propia, así que no lleva ⇧ ni alternativas.
     */
    private fun abc(mayusculas: Boolean): List<List<Tecla>> = listOf(
        "1234567890".map { s(it.toString()) },
        letras("qwertyuiop", mayusculas),
        letras("asdfghjklñ", mayusculas),
        // ⇪ (bloqueo de mayúsculas), para no confundirla con la ⇧ de las alternativas (fase 18A)
        listOf(Tecla("⇪", AccionTecla.Mayusculas, if (mayusculas) R.string.tecla_mayusculas_activadas else R.string.tecla_mayusculas, marcada = mayusculas)) +
            letras("zxcvbnm", mayusculas) + s("_") + Tecla("⌫", AccionTecla.Borrar, R.string.tecla_borrar),
        listOf("(", ")", "[", "]", "{", "}", ",", ";", "=", "^").map { s(it) },
        listOf("+", "−", "×", "÷", ".", "!", "%", "π", "Ans").map { s(it) } + Tecla("C", AccionTecla.Limpiar, R.string.tecla_limpiar),
        listOf(
            Tecla("⇤", AccionTecla.Inicio, R.string.tecla_inicio),
            Tecla("←", AccionTecla.Izquierda, R.string.tecla_izquierda),
            // `<` y `>` (comparaciones de la 21A) le quitan dos columnas a la barra espaciadora
            Tecla(" ", AccionTecla.Insertar(" "), R.string.tecla_espacio, ancho = 3, etiquetaVista = R.string.tecla_espacio_etiqueta),
            Tecla("→", AccionTecla.Derecha, R.string.tecla_derecha),
            Tecla("⇥", AccionTecla.Fin, R.string.tecla_fin),
            s("<"), s(">"),
            s("→{"),
        ),
    )

    /** 12 teclas para una lista de nombres del usuario (las que faltan, desactivadas). */
    private fun propias(teclas: List<Tecla>, vacia: Int): List<List<Tecla>> {
        val usadas = teclas.take(MAX_MIS_FUNCIONES)
        val vacias = List(MAX_MIS_FUNCIONES - usadas.size) { Tecla("—", AccionTecla.Insertar(""), vacia, activa = false) }
        return (usadas + vacias).chunked(COLUMNAS)
    }

    /**
     * Las 7 filas de la [familia]; [misFunciones] y [misVariables] son los nombres definidos en el proyecto (familias «Mis f/x» y «Mis variables»),
     * [mayusculas], si el teclado de letras está en mayúsculas, [alternativas], si está activado el teclado alternativo de Ajustes (con la tecla ⇧,
     * fase 18A), y [alternativaActiva], si la ⇧ está pulsada (solo cambia cómo se ve la propia ⇧).
     */
    fun filas(
        familia: FamiliaTeclas,
        misFunciones: List<String> = emptyList(),
        misVariables: List<String> = emptyList(),
        mayusculas: Boolean = false,
        alternativas: Boolean = true,
        alternativaActiva: Boolean = false,
    ): List<List<Tecla>> {
        val fijas = fijas(alternativas, alternativaActiva && alternativas)
        return when (familia) {
            FamiliaTeclas.ABC -> abc(mayusculas)
            FamiliaTeclas.MIS_FX -> propias(misFunciones.map { f(it) }, R.string.tecla_sin_funcion) + fijas
            FamiliaTeclas.MIS_VAR -> propias(misVariables.map { Tecla(it, AccionTecla.Insertar(it)) }, R.string.tecla_sin_variable) + fijas
            else -> cientificas(familia, alternativas) + fijas
        }
    }
}
