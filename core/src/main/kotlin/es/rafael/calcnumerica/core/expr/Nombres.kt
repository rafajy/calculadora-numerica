package es.rafael.calcnumerica.core.expr

/** Nombres con significado propio: constantes, `Ans`, los resultados de sesión `e1, e2…` y las funciones integradas. */
internal object Nombres {
    val CONSTANTES: Set<String> = setOf("pi", "e", "i")
    const val ANS = "Ans"

    /** Fase 21A: las palabras de la lógica. */
    val PALABRAS: Set<String> = setOf("and", "or", "not")
    private val SESION = Regex("e[0-9]+")

    fun esResultadoSesion(nombre: String): Boolean = SESION.matches(nombre)

    /** Número N de `eN`, o `Int.MAX_VALUE` si las cifras no caben (nunca existirá ese resultado). */
    fun numeroSesion(nombre: String): Int = nombre.substring(1).toIntOrNull() ?: Int.MAX_VALUE

    /** `Ans` o `eN`: valores que cambian con la sesión (las funciones no pueden depender de ellos). */
    fun esDeSesion(nombre: String): Boolean = nombre == ANS || esResultadoSesion(nombre)

    fun esConstante(nombre: String): Boolean = nombre in CONSTANTES

    /** Razón por la que [nombre] no puede ser de una variable o función de usuario, o `null` si está libre. */
    fun motivoReservado(nombre: String): String? = when {
        nombre in CONSTANTES -> "«$nombre» es una constante reservada"
        nombre in PALABRAS -> "«$nombre» es una palabra del lenguaje (and, or, not)"
        es.rafael.calcnumerica.core.units.ConstantesFisicas.buscar(nombre) != null -> "«$nombre» es una constante física reservada"
        nombre == ANS -> "«Ans» está reservado para el último resultado"
        esResultadoSesion(nombre) -> "«$nombre» está reservado para los resultados de la sesión (e1, e2…)"
        Funciones.existe(nombre) -> "«$nombre» es una función integrada: es un nombre reservado"
        else -> null
    }

    /** Un identificador válido: empieza por letra o `_` y sigue con letras, cifras o `_`. */
    fun esIdentificador(nombre: String): Boolean =
        nombre.isNotEmpty() && (nombre[0].isLetter() || nombre[0] == '_') && nombre.all { it.isLetterOrDigit() || it == '_' }

    /**
     * Si [nombre] es el producto de dos o más nombres conocidos (`xy` con x e y definidos), lo propone
     * escrito con `*` (`x*y`). Prefiere los trozos más largos. `null` si no se puede descomponer.
     */
    fun sugerirProducto(nombre: String, conocido: (String) -> Boolean): String? {
        if (nombre.length < 2 || nombre.length > 64) return null
        val memo = HashMap<Int, List<String>?>()
        fun trocear(desde: Int): List<String>? {
            if (desde == nombre.length) return emptyList()
            if (memo.containsKey(desde)) return memo[desde]
            var resultado: List<String>? = null
            for (fin in nombre.length downTo desde + 1) {
                val trozo = nombre.substring(desde, fin)
                if (conocido(trozo)) {
                    val resto = trocear(fin)
                    if (resto != null) {
                        resultado = listOf(trozo) + resto
                        break
                    }
                }
            }
            memo[desde] = resultado
            return resultado
        }
        val trozos = trocear(0)
        return if (trozos != null && trozos.size >= 2) trozos.joinToString("*") else null
    }
}
