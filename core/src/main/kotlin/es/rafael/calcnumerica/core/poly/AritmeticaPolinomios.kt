package es.rafael.calcnumerica.core.poly

import es.rafael.calcnumerica.core.common.Comprobacion
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorEstimado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.OrigenError
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.linalg.contextoPorOmision
import kotlin.math.abs
import kotlin.math.max

/** Lo que se puede hacer con uno o dos polinomios en el módulo Polinomios (fase 17B). */
enum class OperacionPolinomio(val metodo: MetodoId, val usaQ: Boolean = false, val usaX: Boolean = false) {
    RAICES(MetodoId.POLI_RAICES),
    EVALUAR(MetodoId.POLI_ARITMETICA, usaX = true),
    DERIVADA(MetodoId.POLI_ARITMETICA),
    PRIMITIVA(MetodoId.POLI_ARITMETICA),
    SUMA(MetodoId.POLI_ARITMETICA, usaQ = true),
    PRODUCTO(MetodoId.POLI_ARITMETICA, usaQ = true),
    DIVISION(MetodoId.POLI_ARITMETICA, usaQ = true),
}

/** Los polinomios resultantes de una operación (con su nombre) y, al evaluar, los valores. */
class PolinomiosCalculados(val polinomios: List<Pair<String, Polinomio>>, val valores: Valor? = null) : ConSalidas {
    override fun salidas(): List<Salida> =
        listOfNotNull(valores?.let { Salida("p(x)", it) }) + polinomios.map { (n, p) -> Salida(n, Valor.Vector(p.descendentes())) }

    override fun toString() = "PolinomiosCalculados(${polinomios.map { it.first }})"
}

/** Aritmética de polinomios con su comprobación (fase 17B). Las raíces van por [RaicesPolinomio]. */
object AritmeticaPolinomios {
    private const val EPS = 2.220446049250313e-16

    fun calcular(op: OperacionPolinomio, p: Polinomio, q: Polinomio? = null, x: DoubleArray? = null, ctx: ContextoCalculo = contextoPorOmision()): Resultado<ConSalidas> {
        if (op == OperacionPolinomio.RAICES) return RaicesPolinomio.calcular(p, ctx)
        if (op.usaQ && q == null) return Resultado.fallo(ErrorNumerico.ParametroInvalido("q", "esta operación necesita un segundo polinomio"))
        val metodo = op.metodo
        return when (op) {
            OperacionPolinomio.EVALUAR -> {
                val puntos = x?.takeIf { it.isNotEmpty() } ?: return Resultado.fallo(ErrorNumerico.ParametroInvalido("x", "falta el punto donde evaluar"))
                var cota = 0.0
                var mayor = 0.0
                val v = DoubleArray(puntos.size) { k ->
                    val (valor, c) = p.evaluarConCota(puntos[k])
                    cota = max(cota, c)
                    mayor = max(mayor, abs(valor))
                    valor
                }
                Resultado.exito(
                    PolinomiosCalculados(emptyList(), if (v.size == 1) Valor.Escalar(v[0]) else Valor.Vector(v)), CriterioParada.MetodoDirecto, metodo,
                    errorEstimado = ErrorEstimado(cota, if (mayor > 0) cota / mayor else null, OrigenError.COTA_TEORICA),
                )
            }
            OperacionPolinomio.DERIVADA -> Resultado.exito(PolinomiosCalculados(listOf("p′" to p.derivada())), CriterioParada.MetodoDirecto, metodo)
            OperacionPolinomio.PRIMITIVA -> {
                val f = p.integral()
                // comprobación: derivar la primitiva devuelve p
                val d = f.derivada() - p
                val disc = (0..d.grado).maxOf { abs(d[it]) } / max((0..p.grado).maxOf { abs(p[it]) }, Double.MIN_VALUE)
                Resultado.exito(
                    PolinomiosCalculados(listOf("∫p (constante 0)" to f)), CriterioParada.MetodoDirecto, metodo,
                    comprobacion = Comprobacion("la derivada de la primitiva es p", disc <= 1e3 * EPS * max(1, p.grado), disc),
                )
            }
            OperacionPolinomio.SUMA -> Resultado.exito(PolinomiosCalculados(listOf("p + q" to p + q!!)), CriterioParada.MetodoDirecto, metodo)
            OperacionPolinomio.PRODUCTO -> Resultado.exito(PolinomiosCalculados(listOf("p·q" to p * q!!)), CriterioParada.MetodoDirecto, metodo)
            OperacionPolinomio.DIVISION -> {
                if (q!!.esCero) return Resultado.fallo(ErrorNumerico.ParametroInvalido("q", "no se puede dividir entre el polinomio nulo"))
                val (cociente, resto) = p.dividir(q)
                // comprobación: p = cociente·q + resto
                val dif = p - (cociente * q + resto)
                val disc = (0..dif.grado).maxOf { abs(dif[it]) } / max((0..p.grado).maxOf { abs(p[it]) }, Double.MIN_VALUE)
                Resultado.exito(
                    PolinomiosCalculados(listOf("cociente" to cociente, "resto" to resto)), CriterioParada.MetodoDirecto, metodo,
                    comprobacion = Comprobacion("p = cociente·q + resto", disc <= 1e3 * EPS * max(1, p.grado), disc),
                )
            }
            OperacionPolinomio.RAICES -> error("ya tratado")
        }
    }
}
