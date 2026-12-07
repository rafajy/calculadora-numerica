package es.rafael.calcnumerica.core.opt

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.formato.formatearRaiz
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.Comprobacion
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Residuo
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Trabajo
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.common.ejecutarProtegido
import es.rafael.calcnumerica.core.deriv.FuncionMultivariable
import kotlin.math.abs
import kotlin.math.max

/** El sentido de una restricción lineal a·x (≤, ≥ o =) b. */
enum class SentidoRestriccion(val simbolo: String) { MENOR_IGUAL("≤"), MAYOR_IGUAL("≥"), IGUAL("=") }

/** Una restricción lineal Σ aⱼ·xⱼ (≤, ≥ o =) b. */
class RestriccionLineal(coeficientes: DoubleArray, val sentido: SentidoRestriccion, val termino: Double) {
    val coeficientes: DoubleArray = coeficientes.copyOf()
}

/**
 * Un problema de programación lineal: maximizar o minimizar Σ cⱼ·xⱼ + constante con [restricciones] lineales. Las variables son ≥ 0 salvo las de [libres] (índices);
 * las de [enteras] solo cuentan para la ramificación y poda.
 */
class ProblemaLineal(
    val nombres: List<String>,
    objetivo: DoubleArray,
    val maximizar: Boolean,
    val restricciones: List<RestriccionLineal>,
    val constante: Double = 0.0,
    val libres: Set<Int> = emptySet(),
    val enteras: Set<Int> = emptySet(),
) {
    val objetivo: DoubleArray = objetivo.copyOf()
    val n: Int get() = nombres.size

    /** El valor del objetivo en x. */
    fun valor(x: DoubleArray): Double {
        var s = constante
        for (j in 0 until n) s += objetivo[j] * x[j]
        return s
    }

    internal fun conRestricciones(extra: List<RestriccionLineal>) = ProblemaLineal(nombres, objetivo, maximizar, restricciones + extra, constante, libres, enteras)
}

/** Los coeficientes de una función lineal f(x) = Σ cⱼ·xⱼ + constante. */
class CoeficientesLineales(coeficientes: DoubleArray, val constante: Double) {
    val coeficientes: DoubleArray = coeficientes.copyOf()
}

/**
 * La solución óptima de un problema lineal con su análisis de sensibilidad: [holguras] (≥ 0 si la restricción se cumple), [preciosSombra] (∂z/∂bᵢ: las variables
 * duales en el sentido del problema), [costesReducidos] (∂z/∂xⱼ al forzar una variable no básica) y los rangos de cada coeficiente del objetivo y de cada término
 * independiente dentro de los que la base óptima no cambia (±∞ si no hay límite; fuera de [salidas], que no admiten infinitos).
 */
class ResultadoLineal internal constructor(
    val nombres: List<String>,
    x: DoubleArray,
    val z: Double,
    val actividad: DoubleArray,
    val terminos: DoubleArray,
    val sentidos: List<SentidoRestriccion>,
    val holguras: DoubleArray,
    val preciosSombra: DoubleArray,
    val costesReducidos: DoubleArray,
    val coeficienteMin: DoubleArray,
    val coeficienteMax: DoubleArray,
    val terminoMin: DoubleArray,
    val terminoMax: DoubleArray,
    val basicas: BooleanArray,
    val multiples: Boolean,
    val degenerada: Boolean,
) : ConSalidas {
    val x: DoubleArray = x.copyOf()

    override fun salidas(): List<Salida> = buildList {
        add(Salida("x", Valor.Vector(x)))
        add(Salida("z", Valor.Escalar(z)))
        if (actividad.isNotEmpty()) {
            add(Salida("restricciones", Valor.Tabla(listOf("a·x", "b", "holgura", "precio sombra"), List(actividad.size) { doubleArrayOf(actividad[it], terminos[it], holguras[it], preciosSombra[it]) })))
        }
        add(Salida("variables", Valor.Tabla(listOf("valor", "coste reducido"), List(x.size) { doubleArrayOf(x[it], costesReducidos[it]) })))
    }

    override fun toString() = "ResultadoLineal(z=$z, x=${x.joinToString()})"
}

/**
 * Programación lineal por el **símplex de dos fases con la regla de Bland** (Bland, 1977: entra la variable de menor índice con coste reducido negativo y sale, en caso
 * de empate en el cociente, la básica de menor índice; así el método no cicla, ni siquiera en el ejemplo de Beale, 1955), sobre la tabla completa de la forma estándar
 * (variables libres como diferencia de dos, holguras, excesos y artificiales). Antes se **escalan** las filas y las columnas (equilibrado por el máximo) y se normalizan
 * b y c, así que las tolerancias son absolutas sobre números de orden 1 y el resultado no depende de la escala de los datos. La solución, las variables duales y los
 * costes reducidos se recalculan al final con la base óptima sobre los datos SIN escalar (factorización LU de B), y de ahí salen los rangos de sensibilidad
 * (Chvátal, *Linear Programming*, 1983, cap. 10; Hillier y Lieberman, *Introduction to Operations Research*, §6.7 y §7.2).
 */
object ProgramacionLineal {
    private const val TOL_COSTE = 1e-9
    private const val TOL_PIVOTE = 1e-9
    private const val TOL_FACTIBLE = 1e-8
    private const val TOL_NULO = 1e-9
    private const val MAX_PIVOTES = 200_000

    private fun contexto(): ContextoCalculo = ContextoLimitado(Limites.Predeterminados)

    /**
     * Los coeficientes de f si es lineal (afín): cⱼ = f(eⱼ) − f(0); se comprueba en dos puntos más que f(x) = c·x + f(0) a 1e-9 relativo. `null` si no es lineal o no
     * está definida en esos puntos.
     */
    fun coeficientes(f: FuncionMultivariable, n: Int): CoeficientesLineales? {
        val cero = DoubleArray(n)
        val f0 = f.evaluar(cero)
        if (!f0.isFinite()) return null
        val c = DoubleArray(n) { j ->
            val e = DoubleArray(n).also { it[j] = 1.0 }
            val v = f.evaluar(e)
            if (!v.isFinite()) return null
            v - f0
        }
        for (prueba in listOf(DoubleArray(n) { 1.75 - 0.5 * it }, DoubleArray(n) { -2.25 + 0.75 * (it % 3) })) {
            val v = f.evaluar(prueba)
            if (!v.isFinite()) return null
            var lineal = f0
            var escala = abs(f0)
            for (j in 0 until n) {
                lineal += c[j] * prueba[j]
                escala += abs(c[j] * prueba[j])
            }
            if (abs(v - lineal) > 1e-9 * max(escala, Double.MIN_VALUE)) return null
        }
        return CoeficientesLineales(c, f0)
    }

    /** Resuelve el problema lineal (las variables [ProblemaLineal.enteras] se tratan como continuas). */
    fun resolver(p: ProblemaLineal, ctx: ContextoCalculo = contexto()): Resultado<ResultadoLineal> = ejecutarProtegido(Trabajo { c -> resolverSinProteger(p, c) }, ctx)

    private fun resolverSinProteger(p: ProblemaLineal, ctx: ContextoCalculo): Resultado<ResultadoLineal> {
        validar(p)?.let { return Resultado.fallo(it) }
        val r = simplex(p, ctx)
        val sol = when (r) {
            is Simplex.Infactible -> return Resultado.fallo(infactible(r), iteraciones = r.pivotes)
            is Simplex.NoAcotado -> return Resultado.fallo(noAcotado(p), iteraciones = r.pivotes)
            is Simplex.Limite -> return Resultado.fallo(ErrorNumerico.NoConverge(r.pivotes, MAX_PIVOTES, "el símplex no terminó en $MAX_PIVOTES pivotes"), iteraciones = r.pivotes)
            is Simplex.Optimo -> r
        }
        return analizar(p, sol)
    }

    internal fun infactible(r: Simplex.Infactible) = ErrorNumerico.ProblemaIncompatible(
        "es infactible: ninguna x cumple a la vez todas las restricciones (la fase 1 del símplex termina con una infactibilidad de ${"%.3g".formatearRaiz(r.infactibilidad)} en unidades normalizadas)",
    )

    internal fun noAcotado(p: ProblemaLineal) = ErrorNumerico.NoAcotado(
        "el objetivo puede ${if (p.maximizar) "crecer" else "decrecer"} sin límite dentro de la región factible (una arista de la región lo mejora indefinidamente)",
    )

    /** Los datos tienen la forma correcta y son finitos; si no, el error. */
    internal fun validar(p: ProblemaLineal): ErrorNumerico? {
        val n = p.n
        if (n == 0) return ErrorNumerico.ParametroInvalido("variables", "hace falta al menos una variable")
        if (p.objetivo.size != n) return ErrorNumerico.ParametroInvalido("objetivo", "tiene ${p.objetivo.size} coeficientes y hay $n variables")
        if (p.objetivo.any { !it.isFinite() } || !p.constante.isFinite()) return ErrorNumerico.ParametroInvalido("objetivo", "los coeficientes deben ser números finitos")
        for ((i, r) in p.restricciones.withIndex()) {
            if (r.coeficientes.size != n) return ErrorNumerico.ParametroInvalido("restricción ${i + 1}", "tiene ${r.coeficientes.size} coeficientes y hay $n variables")
            if (r.coeficientes.any { !it.isFinite() } || !r.termino.isFinite()) return ErrorNumerico.ParametroInvalido("restricción ${i + 1}", "los coeficientes y el término deben ser números finitos")
        }
        if ((p.libres + p.enteras).any { it !in 0 until n }) return ErrorNumerico.ParametroInvalido("variables", "índice de variable fuera de rango")
        return null
    }

    // ------------------------------------------------------------------ forma estándar

    /**
     * min c̃·x̃ con Ã·x̃ = b̃ ≥ 0 y x̃ ≥ 0: cada variable libre es x⁺ − x⁻, cada fila con b < 0 se multiplica por −1 (σᵢ = −1), ≤ lleva holgura, ≥ exceso y artificial,
     * = artificial. Al maximizar c̃ = −c.
     */
    internal class FormaEstandar(p: ProblemaLineal) {
        val m = p.restricciones.size
        val signoObjetivo = if (p.maximizar) -1.0 else 1.0
        val sigma = DoubleArray(m)
        val sentidos = ArrayList<SentidoRestriccion>(m)
        val colPos = IntArray(p.n)
        val colNeg = IntArray(p.n) { -1 }
        val nEstructurales: Int
        val total: Int
        val a: Array<DoubleArray>
        val b = DoubleArray(m)
        val c: DoubleArray
        val artificial: BooleanArray
        val holguraDeFila = IntArray(m) { -1 }
        val baseInicial = IntArray(m)

        init {
            var k = 0
            for (j in 0 until p.n) {
                colPos[j] = k++
                if (j in p.libres) colNeg[j] = k++
            }
            nEstructurales = k
            for (i in 0 until m) {
                val r = p.restricciones[i]
                sigma[i] = if (r.termino < 0.0) -1.0 else 1.0
                sentidos.add(
                    if (sigma[i] > 0.0) r.sentido else when (r.sentido) {
                        SentidoRestriccion.MENOR_IGUAL -> SentidoRestriccion.MAYOR_IGUAL
                        SentidoRestriccion.MAYOR_IGUAL -> SentidoRestriccion.MENOR_IGUAL
                        SentidoRestriccion.IGUAL -> SentidoRestriccion.IGUAL
                    },
                )
            }
            var nHolguras = 0
            var nArtificiales = 0
            for (s in sentidos) {
                if (s != SentidoRestriccion.IGUAL) nHolguras++
                if (s != SentidoRestriccion.MENOR_IGUAL) nArtificiales++
            }
            total = nEstructurales + nHolguras + nArtificiales
            a = Array(m) { DoubleArray(total) }
            c = DoubleArray(total)
            artificial = BooleanArray(total)
            for (j in 0 until p.n) {
                c[colPos[j]] = signoObjetivo * p.objetivo[j]
                if (colNeg[j] >= 0) c[colNeg[j]] = -signoObjetivo * p.objetivo[j]
            }
            var h = nEstructurales
            var art = nEstructurales + nHolguras
            for (i in 0 until m) {
                val r = p.restricciones[i]
                for (j in 0 until p.n) {
                    a[i][colPos[j]] = sigma[i] * r.coeficientes[j]
                    if (colNeg[j] >= 0) a[i][colNeg[j]] = -sigma[i] * r.coeficientes[j]
                }
                b[i] = sigma[i] * r.termino
                when (sentidos[i]) {
                    SentidoRestriccion.MENOR_IGUAL -> { a[i][h] = 1.0; holguraDeFila[i] = h; baseInicial[i] = h; h++ }
                    SentidoRestriccion.MAYOR_IGUAL -> { a[i][h] = -1.0; holguraDeFila[i] = h; h++; a[i][art] = 1.0; artificial[art] = true; baseInicial[i] = art; art++ }
                    SentidoRestriccion.IGUAL -> { a[i][art] = 1.0; artificial[art] = true; baseInicial[i] = art; art++ }
                }
            }
        }
    }

    internal sealed interface Simplex {
        val pivotes: Int

        class Optimo(
            val forma: FormaEstandar, val base: IntArray, val escalaFila: DoubleArray, val escalaColumna: DoubleArray, val escalaB: Double, val escalaC: Double,
            val redundantes: Int, override val pivotes: Int,
        ) : Simplex
        class Infactible(val infactibilidad: Double, override val pivotes: Int) : Simplex
        class NoAcotado(override val pivotes: Int) : Simplex
        class Limite(override val pivotes: Int) : Simplex
    }

    /** El símplex de dos fases con la regla de Bland sobre la forma estándar escalada; devuelve la base óptima (o por qué no la hay). */
    internal fun simplex(p: ProblemaLineal, ctx: ContextoCalculo): Simplex {
        val f = FormaEstandar(p)
        val m = f.m
        val total = f.total
        ctx.reservarCeldas(2L * m * (total + 1) + 4L * total)
        // Escalado: filas por su máximo, columnas por su máximo tras las filas; holguras y artificiales siguen siendo ±1.
        val escalaFila = DoubleArray(m) { i ->
            var mx = 0.0
            for (k in 0 until f.nEstructurales) mx = max(mx, abs(f.a[i][k]))
            if (mx > 0.0) 1.0 / mx else 1.0
        }
        val escalaColumna = DoubleArray(total) { 1.0 }
        for (k in 0 until f.nEstructurales) {
            var mx = 0.0
            for (i in 0 until m) mx = max(mx, abs(f.a[i][k]) * escalaFila[i])
            escalaColumna[k] = if (mx > 0.0) 1.0 / mx else 1.0
        }
        for (k in f.nEstructurales until total) {
            val i = (0 until m).first { f.a[it][k] != 0.0 }
            escalaColumna[k] = 1.0 / escalaFila[i]
        }
        var escalaB = 0.0
        for (i in 0 until m) escalaB = max(escalaB, abs(f.b[i]) * escalaFila[i])
        if (escalaB == 0.0) escalaB = 1.0
        var escalaC = 0.0
        for (k in 0 until total) escalaC = max(escalaC, abs(f.c[k]) * escalaColumna[k])
        if (escalaC == 0.0) escalaC = 1.0
        val t = Array(m) { i -> DoubleArray(total + 1) { k -> if (k < total) f.a[i][k] * escalaFila[i] * escalaColumna[k] else f.b[i] * escalaFila[i] / escalaB } }
        val base = f.baseInicial.copyOf()
        var pivotes = 0

        fun pivotar(r: Int, k: Int, d: DoubleArray) {
            val fila = t[r]
            val piv = fila[k]
            for (q in 0..total) fila[q] /= piv
            fila[k] = 1.0
            for (i in 0 until m) {
                if (i == r) continue
                val factor = t[i][k]
                if (factor == 0.0) continue
                val otra = t[i]
                for (q in 0..total) otra[q] -= factor * fila[q]
                otra[k] = 0.0
            }
            val factor = d[k]
            if (factor != 0.0) {
                for (q in 0..total) d[q] -= factor * fila[q]
                d[k] = 0.0
            }
            base[r] = k
            pivotes++
        }

        /** Costes reducidos (y −valor en la última posición) para el coste [coste]. */
        fun reducidos(coste: DoubleArray): DoubleArray {
            val d = DoubleArray(total + 1)
            for (k in 0 until total) d[k] = coste[k]
            for (i in 0 until m) {
                val cb = coste[base[i]]
                if (cb == 0.0) continue
                for (q in 0..total) d[q] -= cb * t[i][q]
            }
            return d
        }

        /** Itera con la regla de Bland: entra la de menor índice con coste reducido negativo; en el cociente mínimo, a igualdad, sale la básica de menor índice. */
        fun iterar(d: DoubleArray): Fin {
            while (true) {
                ctx.punto()
                if (pivotes >= MAX_PIVOTES) return Fin.LIMITE
                var entra = -1
                for (k in 0 until total) if (!f.artificial[k] && d[k] < -TOL_COSTE) { entra = k; break }
                if (entra < 0) return Fin.OPTIMO
                var sale = -1
                var mejor = Double.POSITIVE_INFINITY
                for (i in 0 until m) {
                    val aik = t[i][entra]
                    if (aik <= TOL_PIVOTE) continue
                    val cociente = t[i][total] / aik
                    val holgura = 1e-12 * (1.0 + abs(mejor))
                    if (sale < 0 || cociente < mejor - holgura) {
                        sale = i
                        mejor = cociente
                    } else if (cociente <= mejor + holgura && base[i] < base[sale]) {
                        sale = i
                        mejor = minOf(mejor, cociente)
                    }
                }
                if (sale < 0) return Fin.NO_ACOTADO
                pivotar(sale, entra, d)
            }
        }

        // Fase 1: minimizar la suma de las artificiales.
        if (f.artificial.any { it }) {
            val coste1 = DoubleArray(total) { if (f.artificial[it]) 1.0 else 0.0 }
            val d1 = reducidos(coste1)
            if (iterar(d1) == Fin.LIMITE) return Simplex.Limite(pivotes)
            var infact = 0.0
            for (i in 0 until m) if (f.artificial[base[i]]) infact += t[i][total]
            if (infact > TOL_FACTIBLE * max(1.0, m.toDouble())) return Simplex.Infactible(infact, pivotes)
            // Sacar de la base las artificiales que quedan (a nivel 0); si su fila no tiene otra columna, es redundante.
            for (i in 0 until m) {
                if (!f.artificial[base[i]]) continue
                t[i][total] = 0.0
                var mejorK = -1
                var mejorV = 1e-7
                for (k in 0 until total) if (!f.artificial[k] && abs(t[i][k]) > mejorV) { mejorV = abs(t[i][k]); mejorK = k }
                if (mejorK >= 0) pivotar(i, mejorK, d1)
            }
        }
        val redundantes = (0 until m).count { f.artificial[base[it]] }
        // Fase 2: el objetivo escalado.
        val coste2 = DoubleArray(total) { if (f.artificial[it]) 0.0 else f.c[it] * escalaColumna[it] / escalaC }
        val d2 = reducidos(coste2)
        when (iterar(d2)) {
            Fin.NO_ACOTADO -> return Simplex.NoAcotado(pivotes)
            Fin.LIMITE -> return Simplex.Limite(pivotes)
            Fin.OPTIMO -> {}
        }
        return Simplex.Optimo(f, base, escalaFila, escalaColumna, escalaB, escalaC, redundantes, pivotes)
    }

    /** La x de usuario a partir de las x̃ de la forma estándar. */
    internal fun xUsuario(p: ProblemaLineal, f: FormaEstandar, xt: DoubleArray): DoubleArray =
        DoubleArray(p.n) { j -> xt[f.colPos[j]] - (if (f.colNeg[j] >= 0) xt[f.colNeg[j]] else 0.0) }

    private enum class Fin { OPTIMO, NO_ACOTADO, LIMITE }

    /** x̃ con la base óptima sobre los datos sin escalar (B·x_B = b̃). */
    internal fun solucionEstandar(s: Simplex.Optimo): Pair<DoubleArray, BaseEscalada>? {
        val f = s.forma
        val m = f.m
        val lu = BaseEscalada.de(f, s) ?: return null
        val xb = lu.resolver(f.b)
        val xt = DoubleArray(f.total)
        for (r in 0 until m) {
            val k = s.base[r]
            // Un valor negativo diminuto (redondeo) es 0.
            xt[k] = if (xb[r] < 0.0 && -xb[r] <= TOL_NULO * s.escalaColumna[k] * s.escalaB) 0.0 else xb[r]
        }
        return xt to lu
    }

    private fun analizar(p: ProblemaLineal, s: Simplex.Optimo): Resultado<ResultadoLineal> {
        val f = s.forma
        val m = f.m
        val total = f.total
        val (xt, lu) = solucionEstandar(s) ?: return Resultado.fallo(ErrorNumerico.RupturaMetodo("la base óptima del símplex resultó singular al recalcularla"), iteraciones = s.pivotes)
        val esBasica = BooleanArray(total)
        val filaDe = IntArray(total) { -1 }
        for (r in 0 until m) { esBasica[s.base[r]] = true; filaDe[s.base[r]] = r }
        val y = lu.resolverTraspuesta(DoubleArray(m) { f.c[s.base[it]] })
        val d = DoubleArray(total) { k ->
            if (esBasica[k]) 0.0 else {
                var v = f.c[k]
                for (i in 0 until m) v -= y[i] * f.a[i][k]
                v
            }
        }
        val x = xUsuario(p, f, xt)
        val z = p.valor(x)
        val so = f.signoObjetivo
        val actividad = DoubleArray(m) { i -> p.restricciones[i].coeficientes.indices.sumOf { j -> p.restricciones[i].coeficientes[j] * x[j] } }
        val terminos = DoubleArray(m) { p.restricciones[it].termino }
        val holguras = DoubleArray(m) { i ->
            when (p.restricciones[i].sentido) {
                SentidoRestriccion.MAYOR_IGUAL -> actividad[i] - terminos[i]
                else -> terminos[i] - actividad[i]
            }
        }
        val precios = DoubleArray(m) { i -> limpio(so * f.sigma[i] * y[i]) }
        val costes = DoubleArray(p.n) { j -> limpio(so * d[f.colPos[j]]) }
        // ¿Puede la columna k entrar con d ≈ 0 y paso positivo (otro óptimo)?
        fun nula(k: Int) = abs(d[k]) * s.escalaColumna[k] / s.escalaC <= TOL_COSTE
        fun gemelaBasica(k: Int): Boolean {
            for (j in 0 until p.n) {
                if (f.colNeg[j] < 0) continue
                if (k == f.colPos[j] && esBasica[f.colNeg[j]]) return true
                if (k == f.colNeg[j] && esBasica[f.colPos[j]]) return true
            }
            return false
        }
        var multiples = false
        for (k in 0 until total) {
            if (esBasica[k] || f.artificial[k] || !nula(k) || gemelaBasica(k)) continue
            val alfa = lu.resolver(DoubleArray(m) { f.a[it][k] })
            var paso = Double.POSITIVE_INFINITY
            for (r in 0 until m) {
                val kr = s.base[r]
                if (alfa[r] * s.escalaColumna[k] / s.escalaColumna[kr] > TOL_PIVOTE) paso = minOf(paso, xt[kr] / alfa[r])
            }
            if (paso / (s.escalaColumna[k] * s.escalaB) > TOL_NULO) { multiples = true; break }
        }
        val degenerada = (0 until m).any { r -> val k = s.base[r]; !f.artificial[k] && xt[k] / (s.escalaColumna[k] * s.escalaB) <= TOL_NULO }
        // Rangos de los coeficientes del objetivo: d + Δ·g ≥ 0 en las no básicas.
        val coefMin = DoubleArray(p.n)
        val coefMax = DoubleArray(p.n)
        for (j in 0 until p.n) {
            val delta = DoubleArray(total)
            delta[f.colPos[j]] = so
            if (f.colNeg[j] >= 0) delta[f.colNeg[j]] = -so
            val w = lu.resolverTraspuesta(DoubleArray(m) { delta[s.base[it]] })
            var lo = Double.NEGATIVE_INFINITY
            var hi = Double.POSITIVE_INFINITY
            for (k in 0 until total) {
                if (esBasica[k] || f.artificial[k]) continue
                var g = delta[k]
                for (i in 0 until m) g -= w[i] * f.a[i][k]
                if (abs(g) * s.escalaColumna[k] <= 1e-10 * s.escalaColumna[f.colPos[j]]) continue
                val dk = max(d[k], 0.0)
                if (g > 0.0) lo = max(lo, -dk / g) else hi = minOf(hi, -dk / g)
            }
            coefMin[j] = p.objetivo[j] + lo
            coefMax[j] = p.objetivo[j] + hi
        }
        // Rangos de los términos: x_B + Δ·σᵢ·B⁻¹eᵢ ≥ 0.
        val termMin = DoubleArray(m)
        val termMax = DoubleArray(m)
        val escalaFila = s.escalaFila
        for (i in 0 until m) {
            val u = lu.resolver(DoubleArray(m) { if (it == i) f.sigma[i] else 0.0 })
            var lo = Double.NEGATIVE_INFINITY
            var hi = Double.POSITIVE_INFINITY
            for (r in 0 until m) {
                val kr = s.base[r]
                if (abs(u[r]) / s.escalaColumna[kr] <= 1e-10 * escalaFila[i]) continue
                if (f.artificial[kr]) { lo = max(lo, 0.0); hi = minOf(hi, 0.0); continue }
                val xr = max(xt[kr], 0.0)
                if (u[r] > 0.0) lo = max(lo, -xr / u[r]) else hi = minOf(hi, xr / -u[r])
            }
            termMin[i] = terminos[i] + lo
            termMax[i] = terminos[i] + hi
        }
        // Comprobación: factibilidad primal, factibilidad dual e igualdad z = Σ precioᵢ·bᵢ + constante.
        var violacion = 0.0
        for (i in 0 until m) {
            val r = p.restricciones[i]
            var escala = abs(r.termino)
            for (j in 0 until p.n) escala += abs(r.coeficientes[j] * x[j])
            val v = when (r.sentido) {
                SentidoRestriccion.MENOR_IGUAL -> max(0.0, actividad[i] - r.termino)
                SentidoRestriccion.MAYOR_IGUAL -> max(0.0, r.termino - actividad[i])
                SentidoRestriccion.IGUAL -> abs(actividad[i] - r.termino)
            }
            if (escala > 0.0) violacion = max(violacion, v / escala)
        }
        for (j in 0 until p.n) if (j !in p.libres && x[j] < 0.0) violacion = max(violacion, -x[j] / (s.escalaColumna[f.colPos[j]] * s.escalaB))
        var dualInfactible = 0.0
        for (k in 0 until total) if (!esBasica[k] && !f.artificial[k]) dualInfactible = max(dualInfactible, -d[k] * s.escalaColumna[k] / s.escalaC)
        val dual = p.constante + (0 until m).sumOf { precios[it] * terminos[it] }
        val escalaZ = max(abs(z - p.constante), (0 until m).sumOf { abs(precios[it] * terminos[it]) })
        val brecha = if (escalaZ > 0.0) abs(z - dual) / escalaZ else abs(z - dual)
        val superada = violacion <= 1e-9 && dualInfactible <= 1e-9 && brecha <= 1e-9
        val avisos = buildList {
            if (multiples) add(Aviso(CodigoAviso.GENERAL, "Hay óptimos múltiples: otras soluciones dan el mismo valor de z (una variable no básica tiene coste reducido nulo y puede crecer)."))
            if (degenerada) add(Aviso(CodigoAviso.GENERAL, "Solución degenerada: alguna variable básica vale 0; los precios sombra pueden no ser únicos y algún rango de sensibilidad se reduce a un solo lado."))
            if (s.redundantes > 0) add(Aviso(CodigoAviso.GENERAL, "Hay ${s.redundantes} restricción(es) redundante(s): son combinación de las demás; su precio sombra no es único."))
            if (!superada) add(Aviso(CodigoAviso.PRECISION_LIMITADA, "La comprobación posterior no se supera del todo (violación ${"%.2e".formatearRaiz(violacion)}, infactibilidad dual ${"%.2e".formatearRaiz(dualInfactible)}, diferencia primal-dual ${"%.2e".formatearRaiz(brecha)})."))
        }
        val valor = ResultadoLineal(
            p.nombres, x, z, actividad, terminos, p.restricciones.map { it.sentido }, holguras, precios, costes,
            coefMin, coefMax, termMin, termMax, BooleanArray(p.n) { j -> esBasica[f.colPos[j]] || (f.colNeg[j] >= 0 && esBasica[f.colNeg[j]]) }, multiples, degenerada,
        )
        return Resultado.exito(
            valor, CriterioParada.MetodoDirecto, MetodoId.OPT_PROGRAMACION_LINEAL,
            residuo = Residuo(violacion, 1.0, "máxima violación relativa de las restricciones"),
            iteraciones = s.pivotes, avisos = avisos,
            comprobacion = Comprobacion("igualdad primal-dual (z = suma de precio sombra × b) y factibilidad primal y dual", superada, brecha),
        )
    }

    /** −0,0 se da como 0. */
    private fun limpio(v: Double): Double = if (v == 0.0) 0.0 else v
}

/**
 * La base B del símplex (columnas de la forma estándar SIN escalar) factorizada a través de su versión escalada B′ = R·B·S_B, que tiene los números de orden 1:
 * B·x = b ⇔ x = S_B·B′⁻¹·(R·b) y Bᵀ·y = c ⇔ y = R·B′⁻ᵀ·(S_B·c).
 */
internal class BaseEscalada private constructor(private val lu: LuDensa, private val r: DoubleArray, private val sb: DoubleArray) {
    fun resolver(b: DoubleArray): DoubleArray {
        val x = lu.resolver(DoubleArray(b.size) { b[it] * r[it] })
        for (i in x.indices) x[i] *= sb[i]
        return x
    }

    fun resolverTraspuesta(c: DoubleArray): DoubleArray {
        val y = lu.resolverTraspuesta(DoubleArray(c.size) { c[it] * sb[it] })
        for (i in y.indices) y[i] *= r[i]
        return y
    }

    companion object {
        fun de(f: ProgramacionLineal.FormaEstandar, s: ProgramacionLineal.Simplex.Optimo): BaseEscalada? {
            val m = f.m
            val sb = DoubleArray(m) { s.escalaColumna[s.base[it]] }
            val lu = LuDensa.factorizar(Array(m) { i -> DoubleArray(m) { q -> f.a[i][s.base[q]] * s.escalaFila[i] * sb[q] } }) ?: return null
            return BaseEscalada(lu, s.escalaFila, sb)
        }
    }
}

/** LU con pivoteo parcial de una matriz cuadrada pequeña (la base del símplex): resuelve B·x = b y Bᵀ·y = c. */
internal class LuDensa private constructor(private val lu: Array<DoubleArray>, private val piv: IntArray) {
    private val n = piv.size

    fun resolver(b: DoubleArray): DoubleArray {
        val x = DoubleArray(n) { b[piv[it]] }
        for (i in 0 until n) for (k in 0 until i) x[i] -= lu[i][k] * x[k]
        for (i in n - 1 downTo 0) {
            for (k in i + 1 until n) x[i] -= lu[i][k] * x[k]
            x[i] /= lu[i][i]
        }
        return x
    }

    /** Bᵀ·y = c, con P·B = L·U: Uᵀ·w = c, Lᵀ·v = w, y = Pᵀ·v. */
    fun resolverTraspuesta(c: DoubleArray): DoubleArray {
        val w = c.copyOf()
        for (i in 0 until n) {
            for (k in 0 until i) w[i] -= lu[k][i] * w[k]
            w[i] /= lu[i][i]
        }
        for (i in n - 1 downTo 0) for (k in i + 1 until n) w[i] -= lu[k][i] * w[k]
        val y = DoubleArray(n)
        for (i in 0 until n) y[piv[i]] = w[i]
        return y
    }

    companion object {
        fun factorizar(a: Array<DoubleArray>): LuDensa? {
            val n = a.size
            val lu = Array(n) { a[it].copyOf() }
            val piv = IntArray(n) { it }
            var escala = 0.0
            for (f in lu) for (v in f) escala = max(escala, abs(v))
            if (n > 0 && escala == 0.0) return null
            for (k in 0 until n) {
                var p = k
                for (i in k + 1 until n) if (abs(lu[i][k]) > abs(lu[p][k])) p = i
                if (abs(lu[p][k]) <= 1e-14 * escala) return null
                if (p != k) {
                    val t = lu[p]; lu[p] = lu[k]; lu[k] = t
                    val q = piv[p]; piv[p] = piv[k]; piv[k] = q
                }
                for (i in k + 1 until n) {
                    val l = lu[i][k] / lu[k][k]
                    lu[i][k] = l
                    if (l != 0.0) for (q in k + 1 until n) lu[i][q] -= l * lu[k][q]
                }
            }
            return LuDensa(lu, piv)
        }
    }
}
