package es.rafael.calcnumerica.core.notebook

import es.rafael.calcnumerica.core.plataforma.ExcepcionLigera
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.deriv.Derivacion
import es.rafael.calcnumerica.core.deriv.ParametrosDerivada
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.CompiladorReal
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.expr.Interprete
import es.rafael.calcnumerica.core.expr.Parseo
import es.rafael.calcnumerica.core.expr.Parser
import es.rafael.calcnumerica.core.expr.SentenciaExpresion
import es.rafael.calcnumerica.core.expr.referencias
import es.rafael.calcnumerica.core.opt.BrentMin
import es.rafael.calcnumerica.core.plot.Graficos2D
import es.rafael.calcnumerica.core.plot.MuestreoAdaptativo
import es.rafael.calcnumerica.core.plot.PlotScene
import es.rafael.calcnumerica.core.plot.Polilinea
import es.rafael.calcnumerica.core.plot.Primitiva
import es.rafael.calcnumerica.core.plot.Vistas
import es.rafael.calcnumerica.core.quad.GaussKronrodGlobal
import es.rafael.calcnumerica.core.quad.ParametrosIntegral
import es.rafael.calcnumerica.core.roots.Automatico
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import es.rafael.calcnumerica.core.roots.ParametrosRaiz

/**
 * Las celdas de **gráfica** y de **método** del cuaderno (fase 27I, PH09). Dependen de sus nombres como las de expresión, así que el recálculo
 * reactivo de [Cuaderno] las redibuja o recalcula solo si cambia algo que usan.
 * - Gráfica: `f(x); g(x); [a, b]`, hasta 6 expresiones en x separadas por «;» y la ventana opcional (de −10 a 10 si no se da); a y b pueden usar
 *   nombres del cuaderno.
 * - Método: `[nombre =] raiz(f(x), a, b)` (automático protegido, 3A), `integral(f(x), a, b)` (Gauss-Kronrod global, 4B), `minimo(f(x), a, b)`
 *   (Brent, 5B) o `derivada(f(x), x0)` (diferencias centradas con paso automático, 4A). Si lleva nombre, las demás celdas lo pueden usar.
 */
internal object CeldasEspeciales {
    val METODOS = mapOf("raiz" to 3, "integral" to 3, "minimo" to 3, "derivada" to 2)

    sealed interface Analizada {
        class Ok(val partes: List<String>, val referencias: Set<String>, val nombre: String? = null, val metodo: String? = null) : Analizada
        class Error(val error: ErrorNumerico) : Analizada
    }

    sealed interface Salida {
        class Escena(val escena: PlotScene, val expresiones: List<String>) : Salida
        class Numero(val valor: Double, val errorEstimado: Double?) : Salida
        class Error(val error: ErrorNumerico) : Salida
    }

    /** Parte [texto] por [sep] fuera de paréntesis y corchetes. */
    fun partir(texto: String, sep: Char): List<String> {
        val r = ArrayList<String>(); var nivel = 0; val b = StringBuilder()
        for (c in texto) {
            when (c) { '(', '[' -> nivel++; ')', ']' -> nivel-- }
            if (c == sep && nivel == 0) { r.add(b.toString().trim()); b.clear() } else b.append(c)
        }
        r.add(b.toString().trim())
        return r
    }

    private fun refs(expr: String, ligadas: Set<String>): Set<String>? {
        val p = Parser.parsear(expr) as? Parseo.Ok ?: return null
        val s = p.sentencias.singleOrNull() as? SentenciaExpresion ?: return null
        return s.nodo.referencias() - ligadas
    }

    private fun mal(detalle: String) = Analizada.Error(ErrorNumerico.ExpresionInvalida(0, detalle))

    fun analizarGrafica(texto: String): Analizada {
        val trozos = partir(texto, ';').filter { it.isNotEmpty() }
        val ventana = trozos.lastOrNull()?.takeIf { it.startsWith("[") && it.endsWith("]") }
        val exprs = if (ventana != null) trozos.dropLast(1) else trozos
        if (exprs.isEmpty()) return mal("escriba al menos una expresión en x, como sin(x); x^2; [-3, 3]")
        if (exprs.size > 6) return mal("como mucho 6 expresiones por gráfica")
        val r = HashSet<String>()
        for (e in exprs) r += refs(e, setOf("x")) ?: return mal("«$e» no es una expresión válida")
        val limites = ventana?.let { partir(it.substring(1, it.length - 1), ',') } ?: listOf("-10", "10")
        if (limites.size != 2) return mal("la ventana se escribe [a, b]")
        for (l in limites) r += refs(l, emptySet()) ?: return mal("«$l» no es un límite válido")
        return Analizada.Ok(exprs + limites, r)
    }

    fun analizarMetodo(texto: String): Analizada {
        val m = Regex("^\\s*(?:([A-Za-z_][A-Za-z0-9_]*)\\s*=\\s*)?([a-z]+)\\s*\\((.*)\\)\\s*$").matchEntire(texto) ?: return mal("escriba un método, como r = raiz(x^2 - 2, 0, 2)")
        val nombre = m.groupValues[1].ifEmpty { null }
        val metodo = m.groupValues[2]
        val n = METODOS[metodo] ?: return mal("métodos: raiz(f, a, b), integral(f, a, b), minimo(f, a, b), derivada(f, x0)")
        val args = partir(m.groupValues[3], ',')
        if (args.size != n || args.any { it.isEmpty() }) return mal("$metodo necesita $n argumentos: " + if (n == 3) "la función de x, a y b" else "la función de x y el punto")
        val r = HashSet<String>()
        r += refs(args[0], setOf("x")) ?: return mal("«${args[0]}» no es una expresión válida")
        for (a in args.drop(1)) r += refs(a, emptySet()) ?: return mal("«$a» no es un número o una expresión válida")
        if (nombre != null && nombre in r) return Analizada.Error(ErrorNumerico.DependenciaCircular(listOf(nombre, nombre)))
        return Analizada.Ok(args, r, nombre, metodo)
    }

    private fun escalar(expr: String, contexto: Contexto, ctx: ContextoCalculo): Double? =
        ((Interprete(contexto).ejecutar(expr, ctx, enSesion = false) as? Resultado.Exito)?.valor as? Valor.Escalar)?.valor?.takeIf { it.isFinite() }

    private class Falla(val error: ErrorNumerico) : ExcepcionLigera(null)

    private fun funcion(expr: String, contexto: Contexto): FuncionEscalar = when (val c = CompiladorReal.compilar(expr, listOf("x"), contexto)) {
        is Analizado.Ok -> FuncionEscalar { x -> c.valor.evaluar(doubleArrayOf(x)) }
        is Analizado.Error -> throw Falla(c.error)
    }

    private fun limite(expr: String, contexto: Contexto, ctx: ContextoCalculo): Double =
        escalar(expr, contexto, ctx) ?: throw Falla(ErrorNumerico.ParametroInvalido("límite", "«$expr» no da un número real finito"))

    fun grafica(partes: List<String>, contexto: Contexto, ctx: ContextoCalculo): Salida = try {
        val exprs = partes.dropLast(2)
        val a = limite(partes[partes.size - 2], contexto, ctx); val b = limite(partes.last(), contexto, ctx)
        if (!(b > a)) throw Falla(ErrorNumerico.ParametroInvalido("ventana", "hace falta a < b"))
        val fs = exprs.map { funcion(it, contexto) }
        val vista = Vistas.ajustarCartesianas(fs.map { f -> { x: Double -> f.evaluar(x) } }, a, b)
        val prims = ArrayList<Primitiva>()
        for ((k, f) in fs.withIndex()) prims += Graficos2D.primitivas(MuestreoAdaptativo.muestrear({ x -> f.evaluar(x) }, a, b, vista.yMin, vista.yMax, ctx = ctx), Graficos2D.color(k))
        if (prims.none { p -> p is Polilinea && p.ys.any { it.isFinite() } }) throw Falla(ErrorNumerico.FuncionNoDefinida(null, "ninguna expresión está definida en [$a, $b]"))
        Salida.Escena(Graficos2D.escena(prims, vista), exprs)
    } catch (f: Falla) {
        Salida.Error(f.error)
    }

    fun metodo(metodo: String, args: List<String>, contexto: Contexto, ctx: ContextoCalculo): Salida = try {
        val f = funcion(args[0], contexto)
        val r = when (metodo) {
            "raiz" -> Automatico.resolver(f, limite(args[1], contexto, ctx), limite(args[2], contexto, ctx), null, ParametrosRaiz(), ctx).let { r -> if (r is Resultado.Exito) Salida.Numero(r.valor.x, r.errorEstimado?.absoluto) else Salida.Error((r as Resultado.Fallo).error) }
            "integral" -> GaussKronrodGlobal.integrar(f, limite(args[1], contexto, ctx), limite(args[2], contexto, ctx), ParametrosIntegral(), ctx).let { r -> if (r is Resultado.Exito) Salida.Numero(r.valor.valor, r.errorEstimado?.absoluto) else Salida.Error((r as Resultado.Fallo).error) }
            "minimo" -> BrentMin.minimizar(f, limite(args[1], contexto, ctx), limite(args[2], contexto, ctx), ctx = ctx).let { r -> if (r is Resultado.Exito) Salida.Numero(r.valor.x, r.errorEstimado?.absoluto) else Salida.Error((r as Resultado.Fallo).error) }
            "derivada" -> Derivacion.derivar(f, limite(args[1], contexto, ctx), ParametrosDerivada(precision = 4), ctx).let { r -> if (r is Resultado.Exito) Salida.Numero(r.valor.valor, r.errorEstimado?.absoluto) else Salida.Error((r as Resultado.Fallo).error) }
            else -> Salida.Error(ErrorNumerico.ParametroInvalido("método", metodo))
        }
        r
    } catch (f: Falla) {
        Salida.Error(f.error)
    }
}
