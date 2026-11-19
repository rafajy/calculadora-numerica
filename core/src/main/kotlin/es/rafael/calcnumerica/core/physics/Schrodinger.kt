package es.rafael.calcnumerica.core.physics

import es.rafael.calcnumerica.core.bvp.Condicion
import es.rafael.calcnumerica.core.bvp.ProblemaSturmLiouville
import es.rafael.calcnumerica.core.bvp.SturmLiouville
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.units.ConstantesFisicas
import kotlin.math.abs
import kotlin.math.max

/**
 * Las unidades del problema: adimensionales (ħ = m = 1, la opción por omisión del fichero) o las del electrón (x en nm, V y E en eV, la masa en
 * masas del electrón), con las constantes CODATA de la fase 17H.
 */
enum class UnidadesSchrodinger { ADIMENSIONALES, ELECTRON_NM_EV }

/**
 * −(ħ²/2m)ψ″ + V(x)ψ = Eψ en [[a], [b]] con ψ = 0 en los dos extremos. [paredA] y [paredB] dicen si cada extremo es una PARED física (pozo infinito,
 * pozo triangular): si no lo es, el extremo es solo el final del dominio truncado y se comprueba que ψ sea despreciable cerca de él.
 */
class ProblemaSchrodinger(
    val v: (Double) -> Double,
    val masa: Double,
    val unidades: UnidadesSchrodinger,
    val a: Double,
    val b: Double,
    val paredA: Boolean,
    val paredB: Boolean,
)

/** Las energías ligadas (ascendentes) con su error de malla, y las ψₙ reales normalizadas (∫ψ² = 1) en la malla [x], con V en los nodos. */
class EstadosSchrodinger internal constructor(
    val energias: Valor.Vector,
    val errores: DoubleArray,
    val extrapolados: DoubleArray,
    val ordenes: Array<Double?>,
    val nodos: IntArray,
    val x: DoubleArray,
    val funciones: List<DoubleArray>,
    val v: DoubleArray,
    val ortogonalidad: Double,
    val residuos: DoubleArray,
    val unidades: UnidadesSchrodinger,
) : ConSalidas {
    override fun salidas(): List<Salida> {
        val r = ArrayList<Salida>()
        r.add(Salida("energías", energias))
        val columnas = listOf("x", "V") + funciones.indices.map { "ψ${it + 1}" }
        r.add(Salida("tabla", Valor.Tabla(columnas, x.indices.map { i -> DoubleArray(columnas.size) { c -> when (c) { 0 -> x[i]; 1 -> v[i]; else -> funciones[c - 2][i] } } })))
        for ((k, y) in funciones.withIndex()) r.add(Salida("ψ${k + 1}", Valor.FuncionTabulada(x, y)))
        return r
    }
}

/**
 * **Ecuación de Schrödinger estacionaria 1D** para estados ligados (Griffiths, *Introduction to Quantum Mechanics*, cap. 2; Thijssen, *Computational
 * Physics*, cap. 3): es el problema de Sturm–Liouville con p = ħ²/2m, q = V y w = 1, así que se resuelve con [SturmLiouville] (diferencias de orden 2,
 * hamiltoniano tridiagonal simétrico, bisección de Sturm para las energías bajas y error por las mallas N/4, N/2, N), sin duplicar nada.
 */
object Schrodinger {
    /** ħ²/(2mₑ) en eV·nm² con las constantes de la 17H (≈ 0,0380998). */
    val HBAR2_2ME_EV_NM2: Double by lazy {
        val hbar = ConstantesFisicas.buscar("_hbar")!!.valor
        val me = ConstantesFisicas.buscar("_me")!!.valor
        hbar * hbar / (2 * me) / (ELECTRONVOLTIO * 1e-18)
    }

    /** 1 eV en julios (exacto desde 2019). */
    const val ELECTRONVOLTIO = 1.602176634e-19

    /** La fracción exterior del dominio (en cada extremo sin pared) donde ψ debe ser despreciable. */
    private const val BORDE = 0.05

    fun resolver(p: ProblemaSchrodinger, n: Int, k: Int, ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados)): Resultado<EstadosSchrodinger> {
        if (!(p.masa > 0 && p.masa.isFinite())) return Resultado.fallo(ErrorNumerico.ParametroInvalido("masa", "debe ser positiva"))
        if (!(p.a.isFinite() && p.b.isFinite() && p.a < p.b)) return Resultado.fallo(ErrorNumerico.ParametroInvalido("intervalo", "hace falta a < b, los dos finitos"))
        val coef = when (p.unidades) {
            UnidadesSchrodinger.ADIMENSIONALES -> 1.0 / (2 * p.masa)
            UnidadesSchrodinger.ELECTRON_NM_EV -> HBAR2_2ME_EV_NM2 / p.masa
        }
        val dir = Condicion.dirichlet(0.0)
        val r = SturmLiouville.resolver(ProblemaSturmLiouville({ coef }, p.v, { 1.0 }, p.a, p.b, dir, dir), n, k, ctx)
        val sl = when (r) {
            is Resultado.Exito -> r
            is Resultado.Fallo -> return Resultado.fallo(r.error, r.mejorParcial, r.iteraciones, r.evaluaciones, r.avisos)
        }
        val e = sl.valor
        // V en la tabla: la media de cada celda, la misma que se usó al discretizar (un V singular en un nodo, como −1/|x|, no da un NaN)
        val hMalla = e.x[1] - e.x[0]
        val v = DoubleArray(e.x.size) { i ->
            val desde = if (i == 0) e.x[0] else e.x[i] - 0.5 * hMalla
            val hasta = if (i == e.x.size - 1) e.x[i] else e.x[i] + 0.5 * hMalla
            (SturmLiouville.mediaCelda(p.v, desde, hasta) as? SturmLiouville.Media.Ok)?.valor ?: 0.0
        }
        val avisos = ArrayList(sl.avisos.map { Aviso(it.codigo, it.mensaje.replace("autovalor", "nivel de energía").replace("autofunción", "función de onda")) })
        // ¿ψ es despreciable cerca de los extremos que no son paredes? Si no, el dominio truncado sube la energía
        val ancho = p.b - p.a
        for ((nEstado, psi) in e.funciones.withIndex()) {
            var m = 0.0
            for (t in psi) m = max(m, abs(t))
            var izq = 0.0
            var der = 0.0
            for (i in e.x.indices) {
                if (!p.paredA && e.x[i] <= p.a + BORDE * ancho) izq = max(izq, abs(psi[i]))
                if (!p.paredB && e.x[i] >= p.b - BORDE * ancho) der = max(der, abs(psi[i]))
            }
            if (izq > 1e-3 * m || der > 1e-3 * m) {
                val donde = if (izq > 1e-3 * m && der > 1e-3 * m) "en los dos extremos" else if (izq > 1e-3 * m) "cerca de x = a" else "cerca de x = b"
                avisos.add(Aviso(CodigoAviso.PRECISION_LIMITADA, "el dominio es demasiado pequeño para el estado ${nEstado + 1}: ψ no es despreciable $donde y la pared artificial sube su energía; amplía [a, b] (o marca ese extremo como pared si lo es)"))
                break
            }
        }
        val estados = EstadosSchrodinger(e.valores, e.errores, e.extrapolados, e.ordenes, e.nodos, e.x, e.funciones, v, e.ortogonalidad, e.residuos, p.unidades)
        return Resultado.exito(
            estados, sl.criterioParada, MetodoId.SCHRODINGER_1D,
            errorEstimado = sl.errorEstimado, residuo = sl.residuo, iteraciones = sl.iteraciones, evaluaciones = sl.evaluaciones,
            avisos = avisos, comprobacion = sl.comprobacion,
        )
    }
}
