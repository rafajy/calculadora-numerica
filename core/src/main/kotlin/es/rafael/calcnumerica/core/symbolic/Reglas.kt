package es.rafael.calcnumerica.core.symbolic

import es.rafael.calcnumerica.core.linalg.Racional

/**
 * Los supuestos de dominio (fase 22A): todas las variables son reales; las de [positivos] son > 0 y las de [noNulos], ≠ 0. Una regla que necesita
 * una hipótesis solo se aplica si estos supuestos la garantizan (análisis de signo conservador: «no sé» es «no»).
 */
data class Supuestos(val positivos: Set<String> = emptySet(), val noNulos: Set<String> = emptySet()) {
    /** ¿Es seguro que [e] > 0 para todos los valores permitidos? */
    fun positivo(e: Expr): Boolean = when (e) {
        is Expr.Num -> e.v.signo > 0
        is Expr.Const -> true
        is Expr.Sym -> e.nombre in positivos
        is Expr.Suma -> e.terminos.all { positivo(it) }
        is Expr.Prod -> e.factores.all { positivo(it) }
        is Expr.Pot -> positivo(e.base) || e.base == Expr.E || e.exp.let { x -> x is Expr.Num && x.v.esEntero && !x.v.p.testBit(0) && noNulo(e.base) }
        is Expr.Fun -> when (e.nombre) {
            "abs" -> noNulo(e.args[0])
            "cosh" -> true
            "exp" -> true
            else -> false
        }
    }

    /** ¿Es seguro que [e] ≠ 0? */
    fun noNulo(e: Expr): Boolean = when (e) {
        is Expr.Num -> !e.v.esCero
        is Expr.Sym -> e.nombre in noNulos || e.nombre in positivos
        is Expr.Prod -> e.factores.all { noNulo(it) }
        is Expr.Pot -> noNulo(e.base) || e.base == Expr.E
        else -> positivo(e)
    }
}

/** Un paso de una simplificación: la regla, su condición (si la tiene: «x > 0»), y el antes y el después. */
class Paso(val regla: String, val condicion: String?, val antes: Expr, val despues: Expr) {
    override fun toString() = "$regla: ${Simbolico.aTexto(antes)} → ${Simbolico.aTexto(despues)}" + (condicion?.let { " (si $it)" } ?: "")
}

class Simplificacion(val expr: Expr, val pasos: List<Paso>) {
    /** Las condiciones de validez de todos los pasos (sin repetir). */
    val condiciones: List<String> get() = pasos.mapNotNull { it.condicion }.distinct()
}

/**
 * Una regla de reescritura con su hipótesis explícita ([hipotesis] en palabras; `null` si vale siempre en los reales). [aplicar] devuelve el nodo
 * reescrito y la condición concreta que ha usado («x > 0»), o `null` si no se aplica: la hipótesis la comprueba la propia regla con los supuestos.
 * [ejemplo] y [supuestosEjemplo] documentan (y prueban) la regla.
 */
class Regla(
    val nombre: String,
    val hipotesis: String?,
    val ejemplo: Pair<String, String>?,
    val supuestosEjemplo: Supuestos = Supuestos(),
    val aplicar: (Expr, Supuestos) -> Pair<Expr, String?>?,
)

/** Las reglas con hipótesis del núcleo (22A); la simplificación de la 22B añade las suyas. */
object Reglas {
    private val MEDIO = Expr.Num(Racional(java.math.BigInteger.ONE, java.math.BigInteger.valueOf(2)))

    private fun t(e: Expr) = Simbolico.aTexto(e)

    /** √(x²) = |x| en los reales (y en general (x^(2k))^(1/2) = |x|^k). */
    val RAIZ_DE_CUADRADO = Regla("√(x²) = |x|", null, "sqrt(x^2)" to "abs(x)") { e, _ ->
        val b = (e as? Expr.Pot)?.base
        if (e is Expr.Pot && e.exp == MEDIO && b is Expr.Pot) {
            val k = (b.exp as? Expr.Num)?.v
            if (k != null && k.esEntero && !k.p.testBit(0)) {
                Expr.pot(Expr.`fun`("abs", listOf(b.base)), Expr.Num(Racional(k.p.shiftRight(1), java.math.BigInteger.ONE))) to null
            } else null
        } else null
    }

    val ABS_DE_POSITIVO = Regla("|x| = x si x > 0", "el argumento es positivo", "abs(x)" to "x", Supuestos(positivos = setOf("x"))) { e, s ->
        if (e is Expr.Fun && e.nombre == "abs" && s.positivo(e.args[0])) e.args[0] to "${t(e.args[0])} > 0" else null
    }

    val EXP_DE_LN = Regla("e^(ln x) = x si x > 0", "x > 0", "exp(ln(x))" to "x", Supuestos(positivos = setOf("x"))) { e, s ->
        val l = (e as? Expr.Pot)?.exp
        if (e is Expr.Pot && e.base == Expr.E && l is Expr.Fun && l.nombre == "ln") {
            val x = l.args[0]
            if (s.positivo(x)) x to "${t(x)} > 0" else null
        } else null
    }

    val LN_DE_EXP = Regla("ln(eˣ) = x", null, "ln(exp(x))" to "x") { e, _ ->
        val a = (e as? Expr.Fun)?.args?.getOrNull(0)
        if (e is Expr.Fun && e.nombre == "ln" && a is Expr.Pot && a.base == Expr.E) a.exp to null else null
    }

    val POTENCIA_DE_POTENCIA = Regla("(xᵃ)ᵇ = x^(ab) si x > 0", "la base es positiva", "(x^2)^(1/3)" to "x^(2/3)", Supuestos(positivos = setOf("x"))) { e, s ->
        val b = (e as? Expr.Pot)?.base
        if (e is Expr.Pot && b is Expr.Pot && s.positivo(b.base)) {
            Expr.pot(b.base, Expr.prod(b.exp, e.exp)) to "${t(b.base)} > 0"
        } else null
    }

    /** xᵃ·xᵇ = x^(a+b) cuando el constructor no lo hace (cambia el dominio): con x > 0, o con x ≠ 0 si los exponentes son enteros. */
    val PRODUCTO_DE_POTENCIAS = Regla("xᵃ·xᵇ = x^(a+b)", "x > 0 (o x ≠ 0 con exponentes enteros)", "sqrt(x)*x^(1/3)*x^-2" to "x^(-7/6)", Supuestos(positivos = setOf("x"))) { e, s ->
        if (e !is Expr.Prod) return@Regla null
        val grupos = e.factores.filter { it !is Expr.Num }.groupBy { if (it is Expr.Pot) it.base else it }
        val (base, fs) = grupos.entries.firstOrNull { it.value.size > 1 }?.toPair() ?: return@Regla null
        val exps = fs.map { if (it is Expr.Pot) it.exp else Expr.UNO }
        val enteros = exps.all { it is Expr.Num && it.v.esEntero }
        val cond = when {
            s.positivo(base) -> "${t(base)} > 0"
            enteros && s.noNulo(base) -> "${t(base)} ≠ 0"
            else -> return@Regla null
        }
        val resto = e.factores.filter { it !in fs }
        Expr.prod(resto + Expr.pot(base, Expr.suma(exps))) to cond
    }

    val TODAS: List<Regla> = listOf(RAIZ_DE_CUADRADO, ABS_DE_POSITIVO, EXP_DE_LN, LN_DE_EXP, POTENCIA_DE_POTENCIA, PRODUCTO_DE_POTENCIAS)
}
