package es.rafael.calcnumerica.core.symbolic

import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.deriv.CampoVectorial
import es.rafael.calcnumerica.core.deriv.ConGradiente
import es.rafael.calcnumerica.core.deriv.ConJacobiano
import es.rafael.calcnumerica.core.deriv.FuncionMultivariable
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.CompiladorReal
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.expr.FuncionReal
import es.rafael.calcnumerica.core.roots.FuncionEscalar

/**
 * Una función de n variables con su gradiente y su hessiana EXACTOS (fase 22D): las derivadas parciales se obtienen UNA vez con la derivación
 * simbólica de la 22C y se compilan con el compilador real de siempre (misma semántica de la calculadora: grados, funciones del usuario,
 * especiales). Después, cada gradiente es una evaluación de n fórmulas, sin paso h ni error de truncamiento. La hessiana se deriva al pedirla por
 * primera vez (n² fórmulas).
 */
class FuncionExacta internal constructor(
    private val f: FuncionReal,
    private val parciales: List<Expr>,
    private val gradientes: List<FuncionReal>,
    private val variables: List<String>,
    private val contexto: Contexto,
) : FuncionMultivariable, ConGradiente {
    override fun evaluar(x: DoubleArray): Double = f.evaluar(x)

    override fun gradiente(x: DoubleArray): DoubleArray? = DoubleArray(gradientes.size) { gradientes[it].evaluar(x) }.takeIf { g -> g.all { it.isFinite() } }

    private val segundas: List<FuncionReal>? by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        val ctx = ContextoLimitado(Limites.Predeterminados)
        val r = ArrayList<FuncionReal>()
        for (p in parciales) for (v in variables) {
            val d = (Derivar.derivar(p, v, 1, Supuestos(), contexto.modoAngulo, contexto, ctx) as? Resultado.Exito)?.valor ?: return@lazy null
            r.add((CompiladorReal.compilar(d.texto, variables, contexto) as? Analizado.Ok)?.valor ?: return@lazy null)
        }
        r
    }

    override fun hessiana(x: DoubleArray): DoubleArray? = segundas?.let { s -> DoubleArray(s.size) { s[it].evaluar(x) }.takeIf { h -> h.all { it.isFinite() } } }

    /** La derivada parcial respecto a la variable [i] como función de una variable (para Newton y Halley en una dimensión). */
    fun derivada(i: Int): FuncionEscalar = FuncionEscalar { t -> gradientes[i].evaluar(doubleArrayOf(t)) }

    /** La parcial [i] escrita (para mostrarla). */
    fun texto(i: Int): String = Simbolico.aTexto(parciales[i])
}

/** Un campo F: ℝⁿ → ℝᵐ con su jacobiano EXACTO (fase 22D): m·n parciales derivadas una vez y compiladas. */
class CampoExacto internal constructor(private val componentes: List<FuncionReal>, private val jacobiano: List<FuncionReal>, private val n: Int) : CampoVectorial, ConJacobiano {
    override fun evaluar(x: DoubleArray): DoubleArray = DoubleArray(componentes.size) { componentes[it].evaluar(x) }

    override fun jacobiano(x: DoubleArray): Valor.Matriz? {
        val d = DoubleArray(jacobiano.size) { jacobiano[it].evaluar(x) }
        return if (d.all { it.isFinite() }) Valor.Matriz(componentes.size, n, d) else null
    }
}

/**
 * Derivadas exactas para los métodos (fase 22D, revisión de la decisión 10 del plan): sustituyen las diferencias finitas en Newton y Halley (3A),
 * el jacobiano de los sistemas no lineales (7C) y el gradiente y la hessiana de la optimización (8A). Si la expresión no se puede derivar
 * simbólicamente (una función especial sin derivada cerrada, una tabulada…), es un error y el método sigue con diferencias, avisándolo.
 */
object DerivadaAutomatica {
    fun funcion(fuente: String, variables: List<String>, contexto: Contexto): Analizado<FuncionExacta> {
        val f = when (val c = CompiladorReal.compilar(fuente, variables, contexto)) {
            is Analizado.Ok -> c.valor
            is Analizado.Error -> return c
        }
        val expr = when (val r = Simbolico.leer(fuente)) {
            is Analizado.Ok -> r.valor
            is Analizado.Error -> return r
        }
        val ctx = ContextoLimitado(Limites.Predeterminados)
        val parciales = ArrayList<Expr>()
        val compiladas = ArrayList<FuncionReal>()
        for (v in variables) {
            val d = when (val r = Derivar.derivar(expr, v, 1, Supuestos(), contexto.modoAngulo, contexto, ctx)) {
                is Resultado.Exito -> r.valor
                is Resultado.Fallo -> return Analizado.Error(r.error)
            }
            parciales.add(d.resultado)
            compiladas.add(
                when (val c = CompiladorReal.compilar(d.texto, variables, contexto)) {
                    is Analizado.Ok -> c.valor
                    is Analizado.Error -> return Analizado.Error(ErrorNumerico.ParametroInvalido("derivada", "la derivada de «$fuente» respecto a $v no se compila: ${c.error.mensaje}"))
                },
            )
        }
        return Analizado.Ok(FuncionExacta(f, parciales, compiladas, variables, contexto))
    }

    fun campo(fuentes: List<String>, variables: List<String>, contexto: Contexto): Analizado<CampoExacto> {
        val componentes = ArrayList<FuncionReal>()
        val jac = ArrayList<FuncionReal>()
        for (fuente in fuentes) {
            val fe = when (val r = funcion(fuente, variables, contexto)) {
                is Analizado.Ok -> r.valor
                is Analizado.Error -> return r
            }
            componentes.add((CompiladorReal.compilar(fuente, variables, contexto) as Analizado.Ok).valor)
            for (i in variables.indices) jac.add((CompiladorReal.compilar(fe.texto(i), variables, contexto) as Analizado.Ok).valor)
        }
        return Analizado.Ok(CampoExacto(componentes, jac, variables.size))
    }
}
