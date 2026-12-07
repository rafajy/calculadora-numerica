package es.rafael.calcnumerica.core.multi

import es.rafael.calcnumerica.core.plataforma.toDouble
import java.lang.Math
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.Comprobacion
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorEstimado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.OrigenError
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.deriv.CampoVectorial
import es.rafael.calcnumerica.core.deriv.FuncionMultivariable
import es.rafael.calcnumerica.core.interp.FormulaLegible
import es.rafael.calcnumerica.core.quad.GaussKronrodGlobal
import es.rafael.calcnumerica.core.quad.ParametrosIntegral
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/** Fase 25B: una integral de línea o de superficie: su [valor] y [que] es (longitud, trabajo, área, flujo…). */
class IntegralVectorial internal constructor(val valor: Double, val que: String) : ConSalidas {
    override fun salidas(): List<Salida> = listOf(Salida(que, Valor.Escalar(valor)))
    override fun toString() = "IntegralVectorial($que = $valor)"
}

/** Fase 25B: los dos lados de un teorema (Green, Stokes o Gauss), calculados por separado: la integral sobre la [frontera] y la del [interior]. */
class TeoremaVectorial internal constructor(val teorema: String, val frontera: Double, val interior: Double, val nombreFrontera: String, val nombreInterior: String) : ConSalidas {
    val diferencia: Double get() = frontera - interior
    override fun salidas(): List<Salida> = listOf(
        Salida(nombreFrontera, Valor.Escalar(frontera)),
        Salida(nombreInterior, Valor.Escalar(interior)),
        Salida("diferencia", Valor.Escalar(diferencia)),
    )
    override fun toString() = "TeoremaVectorial($teorema: $frontera, $interior)"
}

/** Fase 25B: el gradiente, la divergencia, el rotacional y el laplaciano en un punto (los que se pueden calcular con lo dado). */
class OperadoresEnPunto internal constructor(
    val punto: DoubleArray,
    val gradiente: DoubleArray?,
    val laplaciano: Double?,
    val divergencia: Double?,
    val rotacional: DoubleArray?,
) : ConSalidas {
    override fun salidas(): List<Salida> = buildList {
        gradiente?.let { add(Salida("gradiente", Valor.Vector(it))) }
        laplaciano?.let { add(Salida("laplaciano", Valor.Escalar(it))) }
        divergencia?.let { add(Salida("divergencia", Valor.Escalar(it))) }
        rotacional?.let { add(Salida("rotacional", if (it.size == 1) Valor.Escalar(it[0]) else Valor.Vector(it))) }
    }
}

/**
 * Fase 25B: si un campo es conservativo en una caja. [rotacionalRelativo] = máx|∂Fᵢ/∂xⱼ − ∂Fⱼ/∂xᵢ| / máx|∂Fᵢ/∂xⱼ| en una rejilla de la caja;
 * [conservativo] si no pasa de 1e-6. [potencial] integra F a lo largo del segmento desde el centro (φ(centro) = 0).
 */
class CampoConservativo internal constructor(
    val conservativo: Boolean,
    val rotacionalRelativo: Double,
    val centro: DoubleArray,
    private val campo: CampoVectorial,
) : ConSalidas {
    /** φ(p) = ∫₀¹ F(c + s(p − c))·(p − c) ds con c el centro; `null` si F no está definido en el segmento o la integral no converge. */
    fun potencial(p: DoubleArray): Double? {
        if (!conservativo || p.size != centro.size) return null
        val d = DoubleArray(p.size) { p[it] - centro[it] }
        val r = GaussKronrodGlobal.integrar(FuncionEscalar { s ->
            val x = DoubleArray(d.size) { centro[it] + s * d[it] }
            val f = campo.evaluar(x)
            if (f.size != d.size) Double.NaN else f.indices.sumOf { f[it] * d[it] }
        }, 0.0, 1.0, ParametrosIntegral(tolRel = 1e-12), ContextoLimitado(Limites.Predeterminados))
        return (r as? Resultado.Exito)?.valor?.valor
    }

    override fun salidas(): List<Salida> = listOf(
        Salida("conservativo", Valor.Escalar(if (conservativo) 1.0 else 0.0)),
        Salida("rotacional relativo", Valor.Escalar(rotacionalRelativo)),
    )
}

/** Fase 25B: tolerancia relativa de las integrales y número máximo de mallas de las de superficie y volumen. */
data class OpcionesVectorial(val tolRel: Double = 1e-11, val maxNiveles: Int = 8)

/**
 * **Cálculo vectorial** (fase 25B, PM05; Marsden y Tromba, *Vector Calculus*, 6.ª ed., caps. 4, 7 y 8):
 * - operadores diferenciales (gradiente, divergencia, rotacional, laplaciano) por diferencias centradas de orden 6 (Fornberg, 1988), con paso
 *   ε^(1/7) × la escala del problema;
 * - integrales de línea ∫ f ds y ∫ F·dr sobre r(t), por Gauss-Kronrod global (4B) con r′(t) por las mismas diferencias (laterales de orden 4 en
 *   un borde del dominio);
 * - área y flujo ∬ F·(r_u × r_v) de una superficie r(u, v), por Gauss-Legendre en producto tensorial (12A);
 * - los teoremas de **Green**, **Stokes** y **Gauss** calculando sus dos lados por separado (la comprobación es que coincidan);
 * - indicador de campo **conservativo**: rotacional relativo en una rejilla de la caja y potencial por integración desde el centro.
 * Una curva o una superficie se dan como funciones del parámetro: así sirven las expresiones del usuario y las de las pruebas.
 */
object CalculoVectorial {
    private const val EPS = 2.220446049250313e-16
    private val H7 = EPS.pow(1.0 / 7)
    private val CENTRAL = doubleArrayOf(-1.0, 9.0, -45.0, 0.0, 45.0, -9.0, 1.0) // /60h, desplazamientos −3…3
    private val SEGUNDA = doubleArrayOf(2.0, -27.0, 270.0, -490.0, 270.0, -27.0, 2.0) // /180h²
    private val LATERAL = doubleArrayOf(-25.0, 48.0, -36.0, 16.0, -3.0) // /12h, desplazamientos 0…4
    private const val UMBRAL_CONSERVATIVO = 1e-6
    private fun ctx0(): ContextoCalculo = ContextoLimitado(Limites.Predeterminados)

    // ---------- derivadas ----------

    /** El paso para derivar respecto a una coordenada que vale [x] en un problema de tamaño [escala]: ε^(1/7)·escala, y no menos de 1000 ulp de x. */
    internal fun paso(x: Double, escala: Double): Double {
        val h = max(H7 * escala, 1e3 * Math.ulp(x))
        return (x + h) - x // exactamente representable
    }

    /** g′(t) (vectorial) por diferencias centradas de orden 6; si g no está definida a un lado, laterales de orden 4; null si tampoco. */
    internal fun derivada(g: (Double) -> DoubleArray, t: Double, h: Double): DoubleArray? {
        val c = arrayOfNulls<DoubleArray>(7)
        var ok = true
        for (k in -3..3) if (k != 0) {
            val v = g(t + k * h)
            if (v.any { !it.isFinite() }) { ok = false; break }
            c[k + 3] = v
        }
        if (ok) {
            val n = c[0]!!.size
            return DoubleArray(n) { i -> (0..6).filter { it != 3 }.sumOf { CENTRAL[it] * c[it]!![i] } / (60 * h) }
        }
        for (signo in intArrayOf(1, -1)) {
            val v = (0..4).map { g(t + signo * it * h) }
            if (v.any { w -> w.any { !it.isFinite() } }) continue
            return DoubleArray(v[0].size) { i -> signo * (0..4).sumOf { LATERAL[it] * v[it][i] } / (12 * h) }
        }
        return null
    }

    private fun parcialVector(F: CampoVectorial, p: DoubleArray, j: Int, escala: Double): DoubleArray? =
        derivada({ t -> val x = p.copyOf(); x[j] = t; F.evaluar(x) }, p[j], paso(p[j], escala))

    /** La matriz jacobiana ∂Fᵢ/∂xⱼ (por columnas: [j][i]); null si F no está definido alrededor de [p]. */
    private fun jacobiano(F: CampoVectorial, p: DoubleArray, escala: Double): Array<DoubleArray>? {
        val cols = Array(p.size) { j -> parcialVector(F, p, j, escala) ?: return null }
        return cols
    }

    /** ∇f(p) por diferencias centradas de orden 6 (NaN en las componentes donde f no está definida alrededor). */
    fun gradiente(f: FuncionMultivariable, p: DoubleArray, escala: Double = 1.0): DoubleArray =
        DoubleArray(p.size) { j -> parcialVector(CampoVectorial { x -> doubleArrayOf(f.evaluar(x)) }, p, j, escala)?.get(0) ?: Double.NaN }

    /** Δf(p) = Σ ∂²f/∂xⱼ² por diferencias centradas de orden 6. */
    fun laplaciano(f: FuncionMultivariable, p: DoubleArray, escala: Double = 1.0): Double {
        var s = 0.0
        for (j in p.indices) {
            val h = paso(p[j], escala)
            var d = 0.0
            for (k in -3..3) {
                val x = p.copyOf(); x[j] = p[j] + k * h
                d += SEGUNDA[k + 3] * f.evaluar(x)
            }
            s += d / (180 * h * h)
        }
        return s
    }

    /** div F(p) = Σ ∂Fᵢ/∂xᵢ. */
    fun divergencia(F: CampoVectorial, p: DoubleArray, escala: Double = 1.0): Double {
        val J = jacobiano(F, p, escala) ?: return Double.NaN
        return p.indices.sumOf { J[it][it] }
    }

    /** rot F(p): en 3D el vector (∂F₃/∂y − ∂F₂/∂z, ∂F₁/∂z − ∂F₃/∂x, ∂F₂/∂x − ∂F₁/∂y); en 2D un solo valor, ∂Q/∂x − ∂P/∂y. */
    fun rotacional(F: CampoVectorial, p: DoubleArray, escala: Double = 1.0): DoubleArray {
        require(p.size == 2 || p.size == 3) { "el rotacional es de campos de 2 o 3 componentes" }
        val J = jacobiano(F, p, escala) ?: return DoubleArray(if (p.size == 2) 1 else 3) { Double.NaN }
        return if (p.size == 2) doubleArrayOf(J[0][1] - J[1][0])
        else doubleArrayOf(J[1][2] - J[2][1], J[2][0] - J[0][2], J[0][1] - J[1][0])
    }

    /** Los operadores en un punto, como resultado del módulo: los de [f] si se da, y los de [F] si se da (y tiene tantas componentes como variables). */
    fun enPunto(f: FuncionMultivariable?, F: CampoVectorial?, p: DoubleArray): Resultado<OperadoresEnPunto> {
        if (p.isEmpty() || p.any { !it.isFinite() }) return Resultado.fallo(ErrorNumerico.ParametroInvalido("punto", "hace falta un número finito por variable"))
        if (f == null && F == null) return Resultado.fallo(ErrorNumerico.ParametroInvalido("función", "escribe una función escalar, un campo o los dos"))
        val escala = max(1.0, p.maxOf { abs(it) })
        var grad: DoubleArray? = null
        var lap: Double? = null
        if (f != null) {
            grad = gradiente(f, p, escala)
            lap = laplaciano(f, p, escala)
            if (grad.any { !it.isFinite() } || !lap.isFinite()) return noDefinida(p, "la función")
        }
        var div: Double? = null
        var rot: DoubleArray? = null
        if (F != null) {
            val v = F.evaluar(p)
            if (v.size != p.size) return Resultado.fallo(ErrorNumerico.ParametroInvalido("campo", "el campo tiene ${v.size} componentes y hay ${p.size} variables"))
            div = divergencia(F, p, escala)
            if (!div.isFinite()) return noDefinida(p, "el campo")
            if (p.size == 2 || p.size == 3) rot = rotacional(F, p, escala)
        }
        return Resultado.exito(OperadoresEnPunto(p.copyOf(), grad, lap, div, rot), CriterioParada.PasosFijos(1L), MetodoId.CALC_VECTORIAL_OPERADORES)
    }

    private fun noDefinida(p: DoubleArray, que: String): Resultado.Fallo =
        Resultado.fallo(ErrorNumerico.FuncionNoDefinida(p.firstOrNull(), "$que no está definida alrededor de (${p.joinToString(", ") { FormulaLegible.corto(it) }})"))

    // ---------- integrales de línea ----------

    private fun escalaParametro(a: Double, b: Double) = min(1.0, abs(b - a))

    private fun intervaloInvalido(a: Double, b: Double): Resultado.Fallo? =
        if (!a.isFinite() || !b.isFinite() || a == b) Resultado.fallo(ErrorNumerico.ParametroInvalido("intervalo", "t va de a a b, finitos y distintos")) else null

    private fun linea(que: String, a: Double, b: Double, o: OpcionesVectorial, ctx: ContextoCalculo, integrando: (Double) -> Double): Resultado<IntegralVectorial> {
        val r = GaussKronrodGlobal.integrar(FuncionEscalar { integrando(it) }, a, b, ParametrosIntegral(tolRel = o.tolRel), ctx)
        return when (r) {
            is Resultado.Fallo -> r
            is Resultado.Exito -> Resultado.exito(
                IntegralVectorial(r.valor.valor, que), r.criterioParada, MetodoId.CALC_VECTORIAL_LINEA, r.errorEstimado, r.residuo,
                r.iteraciones, r.evaluaciones, r.avisos, r.comprobacion, r.traza,
            )
        }
    }

    private fun norma(v: DoubleArray) = sqrt(v.sumOf { it * it })

    /** La longitud ∫ₐᵇ |r′(t)| dt de la curva [r]. */
    fun longitud(r: (Double) -> DoubleArray, a: Double, b: Double, o: OpcionesVectorial = OpcionesVectorial(), ctx: ContextoCalculo = ctx0()): Resultado<IntegralVectorial> {
        intervaloInvalido(a, b)?.let { return it }
        val L = escalaParametro(a, b)
        return linea("longitud", a, b, o, ctx) { t -> derivada(r, t, paso(t, L))?.let { norma(it) } ?: Double.NaN }
    }

    /** La integral de línea escalar ∫ f(r(t)) |r′(t)| dt. */
    fun lineaEscalar(f: FuncionMultivariable, r: (Double) -> DoubleArray, a: Double, b: Double, o: OpcionesVectorial = OpcionesVectorial(), ctx: ContextoCalculo = ctx0()): Resultado<IntegralVectorial> {
        intervaloInvalido(a, b)?.let { return it }
        val L = escalaParametro(a, b)
        return linea("integral de línea", a, b, o, ctx) { t ->
            val d = derivada(r, t, paso(t, L)) ?: return@linea Double.NaN
            f.evaluar(r(t)) * norma(d)
        }
    }

    /** El trabajo (circulación) ∫ F(r(t))·r′(t) dt; F debe tener tantas componentes como r. */
    fun trabajo(F: CampoVectorial, r: (Double) -> DoubleArray, a: Double, b: Double, o: OpcionesVectorial = OpcionesVectorial(), ctx: ContextoCalculo = ctx0()): Resultado<IntegralVectorial> {
        intervaloInvalido(a, b)?.let { return it }
        dimensionCampo(F, r(a))?.let { return it }
        val L = escalaParametro(a, b)
        return linea("trabajo", a, b, o, ctx) { t ->
            val d = derivada(r, t, paso(t, L)) ?: return@linea Double.NaN
            val v = F.evaluar(r(t))
            if (v.size != d.size) Double.NaN else d.indices.sumOf { v[it] * d[it] }
        }
    }

    private fun dimensionCampo(F: CampoVectorial, x: DoubleArray): Resultado.Fallo? {
        if (x.size !in 2..3) return Resultado.fallo(ErrorNumerico.ParametroInvalido("curva", "r(t) debe tener 2 o 3 componentes, no ${x.size}"))
        val n = F.evaluar(x).size
        return if (n != x.size) Resultado.fallo(ErrorNumerico.ParametroInvalido("campo", "el campo tiene $n componentes y la curva ${x.size}")) else null
    }

    // ---------- integrales de superficie ----------

    private fun rectanguloInvalido(u0: Double, u1: Double, v0: Double, v1: Double): Resultado.Fallo? =
        if (listOf(u0, u1, v0, v1).any { !it.isFinite() } || u0 == u1 || v0 == v1) Resultado.fallo(ErrorNumerico.ParametroInvalido("parámetros", "u y v van entre límites finitos y distintos")) else null

    /** r_u × r_v en (u, v); null si r no está definida alrededor. */
    private fun normal(s: (Double, Double) -> DoubleArray, u: Double, v: Double, Lu: Double, Lv: Double): DoubleArray? {
        val ru = derivada({ t -> s(t, v) }, u, paso(u, Lu)) ?: return null
        val rv = derivada({ t -> s(u, t) }, v, paso(v, Lv)) ?: return null
        return doubleArrayOf(ru[1] * rv[2] - ru[2] * rv[1], ru[2] * rv[0] - ru[0] * rv[2], ru[0] * rv[1] - ru[1] * rv[0])
    }

    private fun superficie(
        que: String, u0: Double, u1: Double, v0: Double, v1: Double, o: OpcionesVectorial, ctx: ContextoCalculo, integrando: (Double, Double) -> Double,
    ): Resultado<IntegralVectorial> {
        val limites = listOf(Limite({ _ -> u0 }, { _ -> u1 }), Limite({ _ -> v0 }, { _ -> v1 }))
        val r = integrarMultiple(FuncionMultivariable { x -> integrando(x[0], x[1]) }, limites, Coordenadas.CARTESIANAS, o, ctx)
        return when (r) {
            is Resultado.Fallo -> r
            is Resultado.Exito -> Resultado.exito(
                IntegralVectorial(r.valor.valor, que), r.criterioParada, MetodoId.CALC_VECTORIAL_SUPERFICIE, r.errorEstimado, r.residuo,
                r.iteraciones, r.evaluaciones, r.avisos, r.comprobacion, r.traza,
            )
        }
    }

    /**
     * La integral doble o triple por Gauss-Legendre de 5 puntos (12A) con una comprobación INDEPENDIENTE: la misma integral con la regla de 3
     * puntos, que duplica su propia malla hasta converger. (La comprobación de la 12A usa la regla de 3 puntos en la malla final de la de 5, que
     * con tolerancias finas aún no ha convergido.)
     */
    private fun integrarMultiple(f: FuncionMultivariable, limites: List<Limite>, c: Coordenadas, o: OpcionesVectorial, ctx: ContextoCalculo): Resultado<ResultadoMultiple> {
        val r = IntegralMultiple.integrar(f, limites, c, OpcionesMultiple(puntos = 5, tolRel = o.tolRel, maxNiveles = o.maxNiveles, comprobar = false), ctx)
        if (r !is Resultado.Exito) return r
        val r3 = IntegralMultiple.integrar(f, limites, c, OpcionesMultiple(puntos = 3, tolRel = o.tolRel, maxNiveles = o.maxNiveles + 2, comprobar = false), ctx)
        val comprobacion = (r3 as? Resultado.Exito)?.let { otra ->
            val dif = abs(otra.valor.valor - r.valor.valor)
            val tol = 10 * ((r.errorEstimado?.absoluto ?: 0.0) + (otra.errorEstimado?.absoluto ?: 0.0)) + 1e-12 * abs(r.valor.valor)
            Comprobacion("Gauss-Legendre de 3 puntos con su propia malla", dif <= tol, dif)
        }
        return Resultado.exito(r.valor, r.criterioParada, r.metodo, r.errorEstimado, r.residuo, r.iteraciones, r.evaluaciones + r3.evaluaciones, r.avisos, comprobacion, r.traza)
    }

    private fun superficie3(s: (Double, Double) -> DoubleArray, u0: Double, v0: Double): Resultado.Fallo? {
        val n = s(u0, v0).size
        return if (n != 3) Resultado.fallo(ErrorNumerico.ParametroInvalido("superficie", "r(u, v) debe tener 3 componentes, no $n")) else null
    }

    /** El área ∬ |r_u × r_v| du dv de la superficie [s] con u ∈ [u0, u1] y v ∈ [v0, v1]. */
    fun area(s: (Double, Double) -> DoubleArray, u0: Double, u1: Double, v0: Double, v1: Double, o: OpcionesVectorial = OpcionesVectorial(), ctx: ContextoCalculo = ctx0()): Resultado<IntegralVectorial> {
        rectanguloInvalido(u0, u1, v0, v1)?.let { return it }
        superficie3(s, u0, v0)?.let { return it }
        val Lu = escalaParametro(u0, u1)
        val Lv = escalaParametro(v0, v1)
        return superficie("área", u0, u1, v0, v1, o, ctx) { u, v -> normal(s, u, v, Lu, Lv)?.let { norma(it) } ?: Double.NaN }
    }

    /** El flujo ∬ F(r)·(r_u × r_v) du dv: la normal es la de la parametrización (r_u × r_v). */
    fun flujo(F: CampoVectorial, s: (Double, Double) -> DoubleArray, u0: Double, u1: Double, v0: Double, v1: Double, o: OpcionesVectorial = OpcionesVectorial(), ctx: ContextoCalculo = ctx0()): Resultado<IntegralVectorial> {
        rectanguloInvalido(u0, u1, v0, v1)?.let { return it }
        superficie3(s, u0, v0)?.let { return it }
        val n = F.evaluar(s(u0, v0)).size
        if (n != 3) return Resultado.fallo(ErrorNumerico.ParametroInvalido("campo", "el flujo es de un campo de 3 componentes, no $n"))
        val Lu = escalaParametro(u0, u1)
        val Lv = escalaParametro(v0, v1)
        return superficie("flujo", u0, u1, v0, v1, o, ctx) { u, v ->
            val nn = normal(s, u, v, Lu, Lv) ?: return@superficie Double.NaN
            val f = F.evaluar(s(u, v))
            if (f.size != 3) Double.NaN else f[0] * nn[0] + f[1] * nn[1] + f[2] * nn[2]
        }
    }

    // ---------- teoremas ----------

    /** Tamaño de la geometría (para el paso de las derivadas espaciales): la mayor anchura de una muestra de puntos. */
    private fun tamano(puntos: List<DoubleArray>): Double {
        val buenos = puntos.filter { p -> p.all { it.isFinite() } }
        if (buenos.isEmpty()) return 1.0
        var t = 0.0
        for (i in buenos[0].indices) t = max(t, buenos.maxOf { it[i] } - buenos.minOf { it[i] })
        return if (t > 0) t else max(1.0, buenos.maxOf { p -> p.maxOf { abs(it) } })
    }

    private fun muestraCurva(r: (Double) -> DoubleArray, a: Double, b: Double) = (0..64).map { r(a + (b - a) * it / 64) }
    private fun muestraSuperficie(s: (Double, Double) -> DoubleArray, u0: Double, u1: Double, v0: Double, v1: Double) =
        (0..16).flatMap { i -> (0..16).map { j -> s(u0 + (u1 - u0) * i / 16, v0 + (v1 - v0) * j / 16) } }

    /** Un lado por volumen o región: ∫ g en la región dada por [limites] y [coordenadas] (g recibe el punto en cartesianas). */
    private fun region(que: String, g: (DoubleArray) -> Double, limites: List<Limite>, coordenadas: Coordenadas, o: OpcionesVectorial, ctx: ContextoCalculo): Resultado<IntegralVectorial> {
        val r = integrarMultiple(FuncionMultivariable { v -> g(coordenadas.aCartesianas(v)) }, limites, coordenadas, o, ctx)
        return when (r) {
            is Resultado.Fallo -> r
            is Resultado.Exito -> Resultado.exito(IntegralVectorial(r.valor.valor, que), r.criterioParada, MetodoId.CALC_VECTORIAL_TEOREMA, r.errorEstimado, r.residuo, r.iteraciones, r.evaluaciones, r.avisos, r.comprobacion, r.traza)
        }
    }

    /** Une los dos lados: la comprobación es que coincidan dentro de sus errores estimados (más 1e-8 relativo). */
    private fun teorema(teorema: String, frontera: Resultado<IntegralVectorial>, interior: Resultado<IntegralVectorial>): Resultado<TeoremaVectorial> {
        if (frontera is Resultado.Fallo) return frontera.conAviso("el lado de la frontera de $teorema no se pudo calcular")
        if (interior is Resultado.Fallo) return interior.conAviso("el lado del interior de $teorema no se pudo calcular")
        frontera as Resultado.Exito; interior as Resultado.Exito
        val a = frontera.valor.valor
        val b = interior.valor.valor
        val ea = frontera.errorEstimado?.absoluto ?: 0.0
        val eb = interior.errorEstimado?.absoluto ?: 0.0
        val dif = abs(a - b)
        val tol = 10 * (ea + eb) + 1e-8 * max(abs(a), abs(b))
        val ok = dif <= tol
        val avisos = (frontera.avisos + interior.avisos).toMutableList()
        if (!ok) {
            val msg = if (abs(a + b) <= tol && abs(a) > tol) "los dos lados tienen signo opuesto: la orientación de la frontera no es la de la región (Green: antihoraria; Stokes y Gauss: la normal de la superficie)"
            else "los dos lados difieren ${FormulaLegible.corto(dif)}: comprueba que la curva o la superficie sea exactamente la frontera de la región y que el campo sea derivable en ella"
            avisos.add(Aviso(CodigoAviso.GENERAL, msg))
        }
        return Resultado.exito(
            TeoremaVectorial(teorema, a, b, frontera.valor.que, interior.valor.que), CriterioParada.PasosFijos(2L), MetodoId.CALC_VECTORIAL_TEOREMA,
            errorEstimado = ErrorEstimado(ea + eb, null, OrigenError.DIFERENCIA_ENTRE_MALLAS),
            iteraciones = frontera.iteraciones + interior.iteraciones, evaluaciones = frontera.evaluaciones + interior.evaluaciones,
            avisos = avisos, comprobacion = Comprobacion("los dos lados del teorema de $teorema", ok, dif),
        )
    }

    private fun Resultado.Fallo.conAviso(texto: String) = Resultado.Fallo(error, mejorParcial, iteraciones, evaluaciones, avisos + Aviso(CodigoAviso.GENERAL, texto), traza)

    /**
     * **Green**: ∮ P dx + Q dy sobre la curva [r] (antihoraria) = ∬ (∂Q/∂x − ∂P/∂y) dA sobre la región ([limites] en [coordenadas], cartesianas o
     * polares).
     */
    fun green(
        F: CampoVectorial, r: (Double) -> DoubleArray, a: Double, b: Double, limites: List<Limite>, coordenadas: Coordenadas = Coordenadas.CARTESIANAS,
        o: OpcionesVectorial = OpcionesVectorial(), ctx: ContextoCalculo = ctx0(),
    ): Resultado<TeoremaVectorial> {
        intervaloInvalido(a, b)?.let { return it }
        if (r(a).size != 2 || limites.size != 2 || !coordenadas.admite(2)) return Resultado.fallo(ErrorNumerico.ParametroInvalido("dimensión", "Green es en el plano: curva de 2 componentes y región doble"))
        dimensionCampo(F, r(a))?.let { return it }
        val escala = tamano(muestraCurva(r, a, b))
        val linea = trabajo(F, r, a, b, o, ctx)
        val area = region("∬ rot F dA", { p -> rotacional(F, p, escala)[0] }, limites, coordenadas, o, ctx)
        return teorema("Green", linea, area)
    }

    /** **Stokes**: ∮ F·dr sobre la curva frontera [r] = ∬ rot F·(r_u × r_v) du dv sobre la superficie [s] (orientaciones compatibles). */
    fun stokes(
        F: CampoVectorial, s: (Double, Double) -> DoubleArray, u0: Double, u1: Double, v0: Double, v1: Double,
        r: (Double) -> DoubleArray, a: Double, b: Double, o: OpcionesVectorial = OpcionesVectorial(), ctx: ContextoCalculo = ctx0(),
    ): Resultado<TeoremaVectorial> {
        intervaloInvalido(a, b)?.let { return it }
        if (r(a).size != 3) return Resultado.fallo(ErrorNumerico.ParametroInvalido("curva", "en Stokes la curva frontera tiene 3 componentes"))
        dimensionCampo(F, r(a))?.let { return it }
        val escala = tamano(muestraSuperficie(s, u0, u1, v0, v1))
        val linea = trabajo(F, r, a, b, o, ctx)
        val rot = CampoVectorial { x -> rotacional(F, x, escala) }
        val sup = flujo(rot, s, u0, u1, v0, v1, o, ctx).let { res ->
            if (res is Resultado.Exito) Resultado.exito(IntegralVectorial(res.valor.valor, "flujo del rotacional"), res.criterioParada, res.metodo, res.errorEstimado, res.residuo, res.iteraciones, res.evaluaciones, res.avisos, res.comprobacion, res.traza) else res
        }
        return teorema("Stokes", linea, sup)
    }

    /** **Gauss** (divergencia): ∯ F·n dS sobre la superficie cerrada [s] (normal exterior) = ∭ div F dV sobre la región ([limites], [coordenadas]). */
    fun gauss(
        F: CampoVectorial, s: (Double, Double) -> DoubleArray, u0: Double, u1: Double, v0: Double, v1: Double,
        limites: List<Limite>, coordenadas: Coordenadas = Coordenadas.CARTESIANAS, o: OpcionesVectorial = OpcionesVectorial(), ctx: ContextoCalculo = ctx0(),
    ): Resultado<TeoremaVectorial> {
        if (limites.size != 3 || !coordenadas.admite(3)) return Resultado.fallo(ErrorNumerico.ParametroInvalido("dimensión", "Gauss es en el espacio: región triple"))
        val escala = tamano(muestraSuperficie(s, u0, u1, v0, v1))
        val sup = flujo(F, s, u0, u1, v0, v1, o, ctx)
        val vol = region("∭ div F dV", { p -> divergencia(F, p, escala) }, limites, coordenadas, o, ctx)
        return teorema("Gauss", sup, vol)
    }

    // ---------- campos conservativos ----------

    /**
     * ¿Es F conservativo en la caja [inferior, superior]? Jacobiano en una rejilla de 5ⁿ puntos (n = 2 o 3): conservativo si su parte
     * antisimétrica es ≤ 1e-6 × su tamaño. En una caja (simplemente conexa) eso garantiza un potencial; un campo con un vórtice fuera de la caja
     * puede serlo en ella y no en todo el plano (se avisa).
     */
    fun conservativo(F: CampoVectorial, inferior: DoubleArray, superior: DoubleArray, ctx: ContextoCalculo = ctx0()): Resultado<CampoConservativo> {
        val n = inferior.size
        if (n !in 2..3 || superior.size != n) return Resultado.fallo(ErrorNumerico.ParametroInvalido("caja", "una caja de 2 o 3 dimensiones"))
        if ((0 until n).any { !inferior[it].isFinite() || !superior[it].isFinite() || inferior[it] >= superior[it] }) {
            return Resultado.fallo(ErrorNumerico.ParametroInvalido("caja", "cada mínimo debe ser menor que su máximo"))
        }
        val centro = DoubleArray(n) { (inferior[it] + superior[it]) / 2 }
        val m = F.evaluar(centro).size
        if (m != n) return Resultado.fallo(ErrorNumerico.ParametroInvalido("campo", "el campo tiene $m componentes y la caja $n dimensiones"))
        val escala = (0 until n).maxOf { superior[it] - inferior[it] }
        val k = 5
        var antisim = 0.0
        var tam = 0.0
        val total = k.toDouble().pow(n).toInt()
        for (idx in 0 until total) {
            ctx.punto()
            var r = idx
            val p = DoubleArray(n) { j -> val i = r % k; r /= k; inferior[j] + (superior[j] - inferior[j]) * (i + 0.5) / k }
            val J = jacobiano(F, p, escala) ?: return noDefinida(p, "el campo")
            ctx.contarEvaluaciones(6 * n)
            for (i in 0 until n) for (j in 0 until n) {
                tam = max(tam, abs(J[j][i]))
                if (i < j) antisim = max(antisim, abs(J[j][i] - J[i][j]))
            }
        }
        val rel = if (tam > 0) antisim / tam else 0.0
        val es = rel <= UMBRAL_CONSERVATIVO
        val avisos = if (es) listOf(Aviso(CodigoAviso.GENERAL, "el rotacional es nulo en la caja: el potencial vale en ella (simplemente conexa); fuera puede no valer")) else emptyList()
        return Resultado.exito(
            CampoConservativo(es, rel, centro, F), CriterioParada.PasosFijos(total.toLong()), MetodoId.CALC_VECTORIAL_CONSERVATIVO,
            iteraciones = total, evaluaciones = total * 6L * n, avisos = avisos,
        )
    }
}
