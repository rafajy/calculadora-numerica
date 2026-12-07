package es.rafael.calcnumerica.core.symbolic

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.plataforma.ExcepcionLigera
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.expr.ModoAngulo
import es.rafael.calcnumerica.core.linalg.Racional
import java.math.BigInteger

/**
 * Una derivada simbólica (fase 22C): la función, la variable y el orden, el [resultado] simplificado, las [condiciones] de validez (|x|′ = sign x
 * solo si x ≠ 0; floor′ = 0 fuera de los enteros; las cancelaciones de la simplificación) y los pasos (las reglas aplicadas, hasta 200).
 */
class DerivadaSimbolica internal constructor(
    val funcion: Expr,
    val variable: String,
    val orden: Int,
    val resultado: Expr,
    val condiciones: List<String>,
    val reglas: List<String>,
    /** El valor de la derivada en el punto pedido (si se pidió). */
    val valor: Double? = null,
) : ConSalidas {
    val texto: String get() = Simbolico.aTexto(resultado)

    override fun salidas() = listOfNotNull(
        valor?.let { Salida("derivada en el punto", Valor.Escalar(it)) },
        Salida("orden", Valor.Escalar(orden.toDouble())),
        Salida("operaciones", Valor.Escalar(Simplificador.operaciones(resultado).toDouble())),
    )

    override fun toString() = "DerivadaSimbolica($texto)"
}

/**
 * Derivación simbólica (fase 22C) sobre el árbol canónico de la 22A: la suma, el producto (n-ario), la potencia general
 * (d(f^g) = f^g·(g′·ln f + g·f′/f), y con exponente constante n·fⁿ⁻¹·f′) y la regla de la cadena con la tabla de las funciones de SPEC §3 y de las
 * especiales de la 19D que tienen derivada cerrada (Abramowitz y Stegun, 4.4, 4.6, 7.1.19, 9.1.27, 9.6.26, 17.3.11 y 17.3.12; Corless et al.,
 * *Adv. Comput. Math.* 5, 1996, para W de Lambert). En grados, las trigonométricas llevan el factor π/180. Las funciones del usuario se sustituyen
 * por su definición; `sum` se deriva término a término. Lo que no tiene derivada simbólica aquí (gamma, zeta, max, nCr…) es un error que lo dice.
 * El resultado se simplifica con las reglas de la 22B (las cancelaciones, con su condición).
 */
object Derivar {
    const val MAX_ORDEN = 20

    private class NoDerivable(val nombre: String, val motivo: String) : ExcepcionLigera(null)

    /** Las funciones sin derivada parcial respecto a su argumento escalar en algún punto y su condición. */
    private val CONDICION_CONSTANTE = mapOf(
        "floor" to "no es entero", "ceil" to "no es entero", "round" to "no está a mitad entre dos enteros", "trunc" to "no es entero",
    )

    fun calcular(fuente: String, variable: String, orden: Int, supuestos: Supuestos, modo: ModoAngulo, contexto: Contexto?, ctx: ContextoCalculo): Resultado<DerivadaSimbolica> {
        if (orden !in 1..MAX_ORDEN) return Resultado.fallo(ErrorNumerico.ParametroInvalido("orden", "debe estar entre 1 y $MAX_ORDEN"))
        if (!Regex("[A-Za-z_][A-Za-z0-9_]*").matches(variable)) return Resultado.fallo(ErrorNumerico.ParametroInvalido("variable", "«$variable» no es un nombre de variable"))
        val f = when (val r = Simbolico.leer(fuente)) {
            is Analizado.Ok -> r.valor
            is Analizado.Error -> return Resultado.fallo(r.error)
        }
        return derivar(f, variable, orden, supuestos, modo, contexto, ctx)
    }

    fun derivar(f0: Expr, variable: String, orden: Int, supuestos: Supuestos, modo: ModoAngulo, contexto: Contexto?, ctx: ContextoCalculo): Resultado<DerivadaSimbolica> {
        val condiciones = LinkedHashSet<String>()
        val reglas = ArrayList<String>()
        val f = if (contexto != null) expandirFunciones(f0, contexto, 0) else f0
        var actual = f
        try {
            repeat(orden) {
                ctx.punto()
                actual = derivada(actual, variable, modo, condiciones, reglas)
                val s = Simbolico.simplificar(actual, supuestos, Simplificador.reglas(modo))
                for (p in s.pasos) p.condicion?.let { condiciones.add(it) }
                actual = s.expr
            }
        } catch (e: NoDerivable) {
            return Resultado.fallo(ErrorNumerico.ParametroInvalido(e.nombre, "${e.motivo}: no tiene derivada simbólica aquí (usa las numéricas del módulo Derivadas)"))
        }
        return Resultado.exito(
            DerivadaSimbolica(f0, variable, orden, actual, condiciones.toList(), reglas.take(200)),
            CriterioParada.MetodoDirecto, MetodoId.DERIV_SIMBOLICA,
        )
    }

    /**
     * La derivada de orden [orden] respecto a la variable [indice] de [variables], evaluada en [punto] (las demás fijas) y COMPROBADA: con el paso
     * complejo de la 4A si es de orden 1 y la expresión es analítica (precisión de máquina); si no, con diferencias centradas de precisión 4 y paso
     * automático. La discrepancia relativa debe ser ≤ 1e-10 (paso complejo) o ≤ 1e-5 (diferencias).
     */
    fun calcularEnPunto(
        fuente: String, variables: List<String>, punto: DoubleArray, indice: Int, orden: Int, supuestos: Supuestos, contexto: Contexto, ctx: ContextoCalculo,
    ): Resultado<DerivadaSimbolica> {
        val modo = contexto.modoAngulo
        val d = when (val r = calcular(fuente, variables[indice], orden, supuestos, modo, contexto, ctx)) {
            is Resultado.Exito -> r.valor
            is Resultado.Fallo -> return r
        }
        val texto = d.texto
        val fd = when (val c = es.rafael.calcnumerica.core.expr.CompiladorReal.compilar(texto, variables, contexto)) {
            is Analizado.Ok -> c.valor
            is Analizado.Error -> return Resultado.fallo(c.error)
        }
        val valor = fd.evaluar(punto)
        if (!valor.isFinite()) return Resultado.fallo(ErrorNumerico.FuncionNoDefinida(punto[indice], "la derivada no está definida en el punto"))
        val conValor = DerivadaSimbolica(d.funcion, d.variable, d.orden, d.resultado, d.condiciones, d.reglas, valor)
        val analitica = (es.rafael.calcnumerica.core.expr.Analiticidad.analizar(fuente, variables, contexto) as? Analizado.Ok)?.valor?.analitica == true
        val (metodo, referencia, tol) = if (orden == 1 && analitica) {
            Triple("paso complejo (4A)", (es.rafael.calcnumerica.core.deriv.PasoComplejo.derivar(fuente, variables, punto, indice, contexto, ctx) as? Resultado.Exito)?.valor?.valor, 1e-10)
        } else {
            val f = (es.rafael.calcnumerica.core.expr.CompiladorReal.compilar(fuente, variables, contexto) as? Analizado.Ok)?.valor
            val num = f?.let { g ->
                val parcial = es.rafael.calcnumerica.core.deriv.Parciales.parcial({ v -> g.evaluar(v) }, punto, indice)
                val p = es.rafael.calcnumerica.core.deriv.ParametrosDerivada(orden, es.rafael.calcnumerica.core.deriv.Esquema.CENTRADA, if (orden <= 2) 4 else 2)
                (es.rafael.calcnumerica.core.deriv.Derivacion.derivar(parcial, punto[indice], p, ctx) as? Resultado.Exito)?.valor?.valor
            }
            Triple("diferencias centradas de precisión 4 (4A)", num, 1e-5)
        }
        // discrepancia relativa a máx(1, |referencia|): una derivada nula no hace infinito el cociente
        val comprobacion = referencia?.let { ref ->
            val disc = kotlin.math.abs(valor - ref) / kotlin.math.max(1.0, kotlin.math.abs(ref))
            es.rafael.calcnumerica.core.common.Comprobacion(metodo, disc <= tol, disc)
        }
        return Resultado.exito(conValor, CriterioParada.MetodoDirecto, MetodoId.DERIV_SIMBOLICA, comprobacion = comprobacion)
    }

    /** Sustituye las llamadas a funciones del usuario por su definición (con los argumentos), hasta 50 niveles. */
    internal fun expandirFunciones(e: Expr, contexto: Contexto, nivel: Int): Expr {
        if (nivel > 50) return e
        val r = Simbolico.reconstruir(e) { expandirFunciones(it, contexto, nivel) }
        if (r is Expr.Fun) {
            val def = contexto.funcion(r.nombre) ?: return r
            if (def.parametros.size != r.args.size) return r
            // un cuerpo sin forma simbólica (una matriz, una comparación…) deja la llamada como está: derivarla dirá que no se puede
            var cuerpo = try { Simbolico.convertir(def.cuerpo) } catch (_: RuntimeException) { return r }
            // sustitución simultánea: primero a nombres temporales que no chocan
            val temporales = def.parametros.indices.map { "__p$it" }
            for ((p, t) in def.parametros.zip(temporales)) cuerpo = Simbolico.sustituir(cuerpo, p, Expr.Sym(t))
            for ((t, a) in temporales.zip(r.args)) cuerpo = Simbolico.sustituir(cuerpo, t, a)
            return expandirFunciones(cuerpo, contexto, nivel + 1)
        }
        return r
    }

    private fun depende(e: Expr, x: String): Boolean = when (e) {
        is Expr.Sym -> e.nombre == x
        is Expr.Num, is Expr.Const -> false
        else -> Simbolico.reconstruirHijos(e).any { depende(it, x) }
    }

    private fun q(p: Long, d: Long) = Expr.Num(Racional(BigInteger.valueOf(p), BigInteger.valueOf(d)))
    private val MEDIO = q(1, 2)
    private fun ln(u: Expr) = Expr.`fun`("ln", listOf(u))
    private fun f(nombre: String, vararg a: Expr) = Expr.`fun`(nombre, a.toList())

    /** d[e]/dx. */
    private fun derivada(e: Expr, x: String, modo: ModoAngulo, cond: MutableSet<String>, reglas: MutableList<String>): Expr {
        if (!depende(e, x)) return Expr.CERO
        return when (e) {
            is Expr.Sym -> Expr.UNO
            is Expr.Num, is Expr.Const -> Expr.CERO
            is Expr.Suma -> { reglas.add("suma"); Expr.suma(e.terminos.map { derivada(it, x, modo, cond, reglas) }) }
            is Expr.Prod -> {
                reglas.add("producto")
                Expr.suma(e.factores.indices.map { i -> Expr.prod(e.factores.mapIndexed { j, g -> if (i == j) derivada(g, x, modo, cond, reglas) else g }) })
            }
            is Expr.Pot -> potencia(e, x, modo, cond, reglas)
            is Expr.Fun -> funcion(e, x, modo, cond, reglas)
        }
    }

    private fun potencia(e: Expr.Pot, x: String, modo: ModoAngulo, cond: MutableSet<String>, reglas: MutableList<String>): Expr {
        val b = e.base
        val g = e.exp
        val db = derivada(b, x, modo, cond, reglas)
        return when {
            !depende(g, x) -> { reglas.add("potencia"); Expr.prod(g, Expr.pot(b, Expr.resta(g, Expr.UNO)), db) }
            !depende(b, x) -> { reglas.add("exponencial"); Expr.prod(e, if (b == Expr.E) Expr.UNO else ln(b), derivada(g, x, modo, cond, reglas)) }
            else -> {
                reglas.add("potencia general (f^g)′ = f^g·(g′·ln f + g·f′/f)")
                Expr.prod(e, Expr.suma(Expr.prod(derivada(g, x, modo, cond, reglas), ln(b)), Expr.prod(g, db, Expr.pot(b, Expr.MENOS_UNO))))
            }
        }
    }

    private fun funcion(e: Expr.Fun, x: String, modo: ModoAngulo, cond: MutableSet<String>, reglas: MutableList<String>): Expr {
        val a = e.args
        val u = a.getOrNull(0) ?: throw NoDerivable(e.nombre, "«${e.nombre}» sin argumentos")
        val t = { ex: Expr -> Simbolico.aTexto(ex) }
        fun du() = derivada(u, x, modo, cond, reglas)
        // las trigonométricas en grados: d sin(u°) = (π/180)·cos(u°)·u′; las inversas devuelven grados: ·180/π
        val k: Expr = if (modo == ModoAngulo.GRADOS) Expr.prod(q(1, 180), Expr.PI) else Expr.UNO
        val kInv: Expr = if (modo == ModoAngulo.GRADOS) Expr.prod(Expr.num(180), Expr.pot(Expr.PI, Expr.MENOS_UNO)) else Expr.UNO
        fun cadena(externa: Expr): Expr { reglas.add("cadena: ${e.nombre}"); return Expr.prod(externa, du()) }
        fun soloPrimero() { if (a.drop(1).any { depende(it, x) }) throw NoDerivable(e.nombre, "«${e.nombre}» con el parámetro dependiente de $x") }
        val dos = Expr.num(2)
        return when (e.nombre) {
            "sin" -> cadena(Expr.prod(k, f("cos", u)))
            "cos" -> cadena(Expr.neg(Expr.prod(k, f("sin", u))))
            "tan" -> cadena(Expr.prod(k, Expr.pot(f("cos", u), Expr.num(-2))))
            "asin" -> cadena(Expr.prod(kInv, Expr.pot(Expr.resta(Expr.UNO, Expr.pot(u, dos)), q(-1, 2))))
            "acos" -> cadena(Expr.neg(Expr.prod(kInv, Expr.pot(Expr.resta(Expr.UNO, Expr.pot(u, dos)), q(-1, 2)))))
            "atan" -> cadena(Expr.prod(kInv, Expr.pot(Expr.suma(Expr.UNO, Expr.pot(u, dos)), Expr.MENOS_UNO)))
            "sinh" -> cadena(f("cosh", u))
            "cosh" -> cadena(f("sinh", u))
            "tanh" -> cadena(Expr.pot(f("cosh", u), Expr.num(-2)))
            "asinh" -> cadena(Expr.pot(Expr.suma(Expr.pot(u, dos), Expr.UNO), q(-1, 2)))
            "acosh" -> cadena(Expr.pot(Expr.resta(Expr.pot(u, dos), Expr.UNO), q(-1, 2)))
            "atanh" -> cadena(Expr.pot(Expr.resta(Expr.UNO, Expr.pot(u, dos)), Expr.MENOS_UNO))
            "ln" -> cadena(Expr.pot(u, Expr.MENOS_UNO))
            "log" -> if (a.size == 1) cadena(Expr.pot(Expr.prod(u, ln(Expr.num(10))), Expr.MENOS_UNO))
            else derivada(Expr.div(ln(u), ln(a[1])), x, modo, cond, reglas)
            "log2" -> cadena(Expr.pot(Expr.prod(u, ln(dos)), Expr.MENOS_UNO))
            "cbrt" -> { cond.add("${t(u)} ≠ 0"); cadena(Expr.prod(q(1, 3), Expr.pot(f("cbrt", u), Expr.num(-2)))) }
            "root" -> {
                soloPrimero()
                cond.add("${t(u)} ≠ 0")
                cadena(Expr.prod(e, Expr.pot(Expr.prod(a[1], u), Expr.MENOS_UNO)))
            }
            "abs" -> { cond.add("${t(u)} ≠ 0"); cadena(f("sign", u)) }
            "sign" -> { cond.add("${t(u)} ≠ 0"); Expr.CERO }
            in CONDICION_CONSTANTE.keys -> { cond.add("${t(u)} ${CONDICION_CONSTANTE.getValue(e.nombre)}"); Expr.CERO }
            "mod", "rem" -> {
                soloPrimero()
                cond.add("${e.nombre}(${t(u)}, ${t(a[1])}) no salta (${t(u)} no es múltiplo de ${t(a[1])})")
                du()
            }
            "hypot" -> {
                reglas.add("hypot")
                val v = a[1]
                Expr.prod(Expr.suma(Expr.prod(u, du()), Expr.prod(v, derivada(v, x, modo, cond, reglas))), Expr.pot(e, Expr.MENOS_UNO))
            }
            "atan2" -> {
                reglas.add("atan2")
                // atan2(y, x₂)′ = (x₂·y′ − y·x₂′)/(x₂² + y²)
                val v = a[1]
                val num = Expr.resta(Expr.prod(v, du()), Expr.prod(u, derivada(v, x, modo, cond, reglas)))
                Expr.prod(kInv, num, Expr.pot(Expr.suma(Expr.pot(v, dos), Expr.pot(u, dos)), Expr.MENOS_UNO))
            }
            "erf" -> cadena(Expr.prod(dos, Expr.pot(Expr.PI, q(-1, 2)), Expr.pot(Expr.E, Expr.neg(Expr.pot(u, dos)))))
            "erfc" -> cadena(Expr.neg(Expr.prod(dos, Expr.pot(Expr.PI, q(-1, 2)), Expr.pot(Expr.E, Expr.neg(Expr.pot(u, dos))))))
            "erfinv" -> cadena(Expr.prod(MEDIO, Expr.pot(Expr.PI, MEDIO), Expr.pot(Expr.E, Expr.pot(e, dos))))
            "lambertw" -> {
                if (a.size != 1) throw NoDerivable(e.nombre, "«lambertw» con rama")
                cond.add("${t(u)} ≠ 0")
                cadena(Expr.prod(e, Expr.pot(Expr.prod(u, Expr.suma(Expr.UNO, e)), Expr.MENOS_UNO)))
            }
            "besselj", "bessely", "besseli", "besselk" -> {
                // el orden es el primer argumento: f(ν, u)′ = recurrencias de A&S 9.1.27 y 9.6.26
                val nu = a[0]
                val z = a[1]
                if (depende(nu, x)) throw NoDerivable(e.nombre, "«${e.nombre}» con el orden dependiente de $x")
                val antes = f(e.nombre, Expr.resta(nu, Expr.UNO), z)
                val despues = f(e.nombre, Expr.suma(nu, Expr.UNO), z)
                val externa = when (e.nombre) {
                    "besseli" -> Expr.prod(MEDIO, Expr.suma(antes, despues))
                    "besselk" -> Expr.neg(Expr.prod(MEDIO, Expr.suma(antes, despues)))
                    else -> Expr.prod(MEDIO, Expr.resta(antes, despues))
                }
                reglas.add("cadena: ${e.nombre}")
                Expr.prod(externa, derivada(z, x, modo, cond, reglas))
            }
            "ellipk" -> {
                // K′(m) = (E(m) − (1 − m)·K(m))/(2m(1 − m))
                cond.add("${t(u)} ≠ 0")
                val unoMenos = Expr.resta(Expr.UNO, u)
                cadena(Expr.prod(Expr.resta(f("ellipe", u), Expr.prod(unoMenos, e)), Expr.pot(Expr.prod(dos, u, unoMenos), Expr.MENOS_UNO)))
            }
            "ellipe" -> {
                // E′(m) = (E(m) − K(m))/(2m)
                cond.add("${t(u)} ≠ 0")
                cadena(Expr.prod(Expr.resta(e, f("ellipk", u)), Expr.pot(Expr.prod(dos, u), Expr.MENOS_UNO)))
            }
            // fase 28A: las especiales nuevas con derivada elemental (en grados, el seno y el coseno llevan el argumento en radianes: ·180/π)
            "fresnelc" -> cadena(f("cos", Expr.prod(kInv, Expr.PI, MEDIO, Expr.pot(u, dos))))
            "fresnels" -> cadena(f("sin", Expr.prod(kInv, Expr.PI, MEDIO, Expr.pot(u, dos))))
            "ei" -> { cond.add("${t(u)} ≠ 0"); cadena(Expr.prod(Expr.pot(Expr.E, u), Expr.pot(u, Expr.MENOS_UNO))) }
            "expint" -> { cond.add("${t(u)} > 0"); cadena(Expr.neg(Expr.prod(Expr.pot(Expr.E, Expr.neg(u)), Expr.pot(u, Expr.MENOS_UNO)))) }
            "sinint" -> { cond.add("${t(u)} ≠ 0"); cadena(Expr.prod(f("sin", Expr.prod(kInv, u)), Expr.pot(u, Expr.MENOS_UNO))) }
            "cosint" -> { cond.add("${t(u)} > 0"); cadena(Expr.prod(f("cos", Expr.prod(kInv, u)), Expr.pot(u, Expr.MENOS_UNO))) }
            "legendre", "chebyshevt", "chebyshevu", "hermite", "laguerre" -> {
                // el grado es el primer argumento (A&S 22.8): P′ = n(zPₙ − Pₙ₋₁)/(z² − 1), T′ = nUₙ₋₁, U′ = ((n + 1)Tₙ₊₁ − zUₙ)/(z² − 1),
                // H′ = 2nHₙ₋₁, L′ = n(Lₙ − Lₙ₋₁)/z; de grado 0, la derivada es 0
                val n = a[0]
                val z = a[1]
                if (depende(n, x)) throw NoDerivable(e.nombre, "«${e.nombre}» con el grado dependiente de $x")
                if (n == Expr.CERO) return Expr.CERO
                val menos = Expr.resta(n, Expr.UNO)
                val z2m1 = Expr.pot(Expr.resta(Expr.pot(z, dos), Expr.UNO), Expr.MENOS_UNO)
                val externa = when (e.nombre) {
                    "legendre" -> { cond.add("${t(z)} ≠ ±1"); Expr.prod(n, Expr.resta(Expr.prod(z, e), f("legendre", menos, z)), z2m1) }
                    "chebyshevt" -> Expr.prod(n, f("chebyshevu", menos, z))
                    "chebyshevu" -> {
                        cond.add("${t(z)} ≠ ±1")
                        Expr.prod(Expr.resta(Expr.prod(Expr.suma(n, Expr.UNO), f("chebyshevt", Expr.suma(n, Expr.UNO), z)), Expr.prod(z, e)), z2m1)
                    }
                    "hermite" -> Expr.prod(dos, n, f("hermite", menos, z))
                    else -> { cond.add("${t(z)} ≠ 0"); Expr.prod(n, Expr.resta(e, f("laguerre", menos, z)), Expr.pot(z, Expr.MENOS_UNO)) }
                }
                reglas.add("cadena: ${e.nombre}")
                Expr.prod(externa, derivada(z, x, modo, cond, reglas))
            }
            "sum" -> {
                // sum(término, k, desde, hasta): término a término si los límites no dependen de x
                if (a.size != 4 || a.drop(1).any { depende(it, x) }) throw NoDerivable("sum", "«sum» con el índice o los límites dependientes de $x")
                reglas.add("suma término a término")
                f("sum", derivada(a[0], x, modo, cond, reglas), a[1], a[2], a[3])
            }
            "prod" -> {
                if (a.size != 4 || a.drop(1).any { depende(it, x) }) throw NoDerivable("prod", "«prod» con el índice o los límites dependientes de $x")
                // (Π fₖ)′ = Π fₖ · Σ fₖ′/fₖ, con todos los fₖ ≠ 0
                cond.add("ningún factor de prod es 0")
                reglas.add("producto término a término")
                Expr.prod(e, f("sum", Expr.prod(derivada(a[0], x, modo, cond, reglas), Expr.pot(a[0], Expr.MENOS_UNO)), a[1], a[2], a[3]))
            }
            else -> throw NoDerivable(e.nombre, "«${e.nombre}»")
        }
    }
}
