package es.rafael.calcnumerica.core.physics

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.plataforma.toDoubleOrNull
import java.lang.Math
import es.rafael.calcnumerica.core.formato.formatearRaiz
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.Comprobacion
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import es.rafael.calcnumerica.core.roots.ParametrosRaiz
import es.rafael.calcnumerica.core.roots.Toms748
import es.rafael.calcnumerica.core.signal.Fft
import es.rafael.calcnumerica.core.special.Fresnel
import java.text.Normalizer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Un elemento óptico paraxial con su matriz ABCD en la convención de ángulos reducidos (y, n·θ): el rayo atraviesa los elementos en orden.
 * [longitud]: lo que avanza a lo largo del eje (un espacio o el espesor de una lente gruesa).
 */
sealed class ElementoOptico(val longitud: Double) {
    abstract val matriz: DoubleArray

    /** Un espacio de longitud d en un medio de índice n: [[1, d/n], [0, 1]]. */
    class Espacio(val d: Double, val n: Double = 1.0) : ElementoOptico(d) {
        override val matriz get() = doubleArrayOf(1.0, d / n, 0.0, 1.0)
    }

    /** Una lente delgada de focal f (en aire): [[1, 0], [−1/f, 1]]. */
    class Lente(val f: Double) : ElementoOptico(0.0) {
        override val matriz get() = doubleArrayOf(1.0, 0.0, -1 / f, 1.0)
    }

    /** Un dioptrio esférico de radio R (R > 0: centro a la derecha) entre los índices n₁ y n₂: [[1, 0], [−(n₂ − n₁)/R, 1]]. */
    class Dioptrio(val r: Double, val n1: Double, val n2: Double) : ElementoOptico(0.0) {
        override val matriz get() = doubleArrayOf(1.0, 0.0, -(n2 - n1) / r, 1.0)
    }

    /** Una lente gruesa en aire: dioptrio R₁, espesor e en el índice n y dioptrio R₂. */
    class LenteGruesa(val r1: Double, val r2: Double, val e: Double, val n: Double) : ElementoOptico(e) {
        override val matriz get() = Optica.producto(Optica.producto(Dioptrio(r2, n, 1.0).matriz, Espacio(e, n).matriz), Dioptrio(r1, 1.0, n).matriz)
    }

    /** Un espejo esférico de radio R (desplegado: R > 0 cóncavo, convergente, de focal R/2): [[1, 0], [−2/R, 1]]. */
    class Espejo(val r: Double) : ElementoOptico(0.0) {
        override val matriz get() = doubleArrayOf(1.0, 0.0, -2 / r, 1.0)
    }
}

/** Los elementos leídos de un texto. */
class SistemaLeido internal constructor(val elementos: List<ElementoOptico>) : ConSalidas {
    override fun salidas(): List<Salida> = listOf(Salida("elementos", Valor.Escalar(elementos.size.toDouble())))
}

/** Un rayo del diagrama: los puntos (z, y) por los que pasa; [virtual]: la prolongación hacia atrás de los rayos que salen (imagen virtual). */
class RayoOptico(val z: DoubleArray, val y: DoubleArray, val virtual: Boolean)

/**
 * El sistema paraxial: la [matriz] ABCD (A, B, C, D), la [focal] efectiva (null si es afocal), las distancias focales posterior y anterior, los
 * planos principales (desde el primer y el último vértice, positivos hacia la derecha), la [imagen] s′ (desde el último elemento) y el [aumento]
 * de un objeto a [objeto] del primero, y los rayos del diagrama con las [posiciones] de los elementos.
 */
class SistemaParaxial internal constructor(
    matriz: DoubleArray,
    val focal: Double?,
    val focalPosterior: Double?,
    val focalAnterior: Double?,
    val principal1: Double?,
    val principal2: Double?,
    val objeto: Double,
    val altura: Double,
    val imagen: Double?,
    val aumento: Double?,
    val rayos: List<RayoOptico>,
    val posiciones: DoubleArray,
    val longitud: Double,
) : ConSalidas {
    private val m = matriz.copyOf()
    val matriz: DoubleArray get() = m.copyOf()

    override fun salidas(): List<Salida> = buildList {
        add(Salida("matriz ABCD", Valor.Matriz(2, 2, m)))
        focal?.let { add(Salida("focal efectiva", Valor.Escalar(it))) }
        if (imagen != null && aumento != null) add(Salida("imagen s′ y aumento", Valor.Vector(doubleArrayOf(imagen, aumento))))
    }
}

/** La refracción en una pila de medios: los [angulos] en cada uno (°), el medio en el que hay reflexión total (o null), los ángulos críticos y las reflectancias de Fresnel de la primera interfaz. */
class RefraccionSnell internal constructor(
    val indices: DoubleArray,
    val angulos: DoubleArray,
    val reflexionTotalEn: Int?,
    val criticos: List<Double?>,
    val reflectanciaS: Double,
    val reflectanciaP: Double,
    val transmitanciaS: Double,
    val transmitanciaP: Double,
    val brewster: Double,
) : ConSalidas {
    override fun salidas(): List<Salida> = listOf(
        Salida("ángulos (°)", Valor.Vector(angulos)),
        Salida("Rs, Rp, Ts, Tp", Valor.Vector(doubleArrayOf(reflectanciaS, reflectanciaP, transmitanciaS, transmitanciaP))),
    )
}

/** El tipo de abertura de Fraunhofer (cerrado). */
enum class TipoAbertura { RENDIJA, DOBLE, RED }

/** El patrón de difracción: la intensidad (relativa al máximo central) en cada ángulo (°), los mínimos de la rendija y los órdenes de la red (°, ≥ 0). */
class Difraccion internal constructor(angulos: DoubleArray, intensidad: DoubleArray, val minimos: List<Double>, val ordenes: List<Double>, val porFft: Boolean) : ConSalidas {
    private val a = angulos.copyOf()
    private val i = intensidad.copyOf()
    val angulos: DoubleArray get() = a.copyOf()
    val intensidad: DoubleArray get() = i.copyOf()

    override fun salidas(): List<Salida> = buildList {
        if (minimos.isNotEmpty()) add(Salida("mínimos de la rendija (°)", Valor.Vector(minimos.toDoubleArray())))
        if (ordenes.isNotEmpty()) add(Salida("órdenes de la red (°)", Valor.Vector(ordenes.toDoubleArray())))
        add(Salida("intensidad", Valor.Tabla(listOf("θ (°)", "I/I₀"), a.indices.map { doubleArrayOf(a[it], i[it]) })))
    }
}

/** La difracción de Fresnel por un borde recto: la intensidad relativa en cada x de la pantalla y el primer máximo. */
class BordeFresnel internal constructor(x: DoubleArray, intensidad: DoubleArray, val vMaximo: Double, val iMaximo: Double, val xMaximo: Double, val escala: Double) : ConSalidas {
    private val xs = x.copyOf()
    private val i = intensidad.copyOf()
    val x: DoubleArray get() = xs.copyOf()
    val intensidad: DoubleArray get() = i.copyOf()

    override fun salidas(): List<Salida> = listOf(
        Salida("primer máximo (x, I/I₀)", Valor.Vector(doubleArrayOf(xMaximo, iMaximo))),
        Salida("intensidad", Valor.Tabla(listOf("x", "I/I₀"), xs.indices.map { doubleArrayOf(xs[it], i[it]) })),
    )
}

/**
 * **Óptica geométrica y ondulatoria** (fase 26K, PF04; Hecht, *Optics*, 5.ª ed., 2017, cap. 4–6 y 10; Born y Wolf, *Principles of Optics*,
 * 7.ª ed., 1999, §8.3 y 8.7):
 * - **Paraxial**: el producto de las matrices ABCD (ángulos reducidos n·θ). Focal efectiva −1/C, distancias focales −A/C y D/C, planos
 *   principales (D − 1)/C y (1 − A)/C, e imagen s′ = −(A·s + B)/(C·s + D) con aumento A + C·s′.
 * - **Snell exacto** en una pila de medios: n₁ sin θ₁ = nᵢ sin θᵢ, con reflexión total si sin θᵢ > 1; reflectancias de Fresnel (s y p).
 * - **Fraunhofer** cerrado: rendija sinc²(β), β = πa·sin θ/λ; doble rendija cos²(πd·sin θ/λ)·sinc²(β); red sinc²(β)·[sin(Nγ)/(N sin γ)]².
 *   Para una abertura escrita, la FFT (17F) de su transmisión promediada en cada celda, con el espectro interpolado en u = sin θ/λ.
 * - **Fresnel** de un borde recto: I/I₀ = ½[(C(v) + ½)² + (S(v) + ½)²], v = x·√(2/(λz)), con las integrales de Fresnel de la 28A.
 */
object Optica {
    const val MAX_ELEMENTOS = 50
    const val MAX_ANGULOS = 4001

    internal fun producto(a: DoubleArray, b: DoubleArray) = doubleArrayOf(
        a[0] * b[0] + a[1] * b[2], a[0] * b[1] + a[1] * b[3], a[2] * b[0] + a[3] * b[2], a[2] * b[1] + a[3] * b[3],
    )

    private fun sinTildes(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{M}"), "").lowercase()

    /**
     * Lee los elementos, uno por línea: «espacio d [n]», «lente f», «lente gruesa R₁ R₂ e n», «dioptrio R n₁ n₂» o «espejo R» (comas o
     * espacios; «#» comenta).
     */
    fun leer(texto: String): Resultado<SistemaLeido> {
        val lista = ArrayList<ElementoOptico>()
        for ((k, bruta) in texto.lines().withIndex()) {
            val linea = sinTildes(bruta.substringBefore('#')).trim()
            if (linea.isEmpty()) continue
            fun falla(m: String) = Resultado.fallo(ErrorNumerico.ParametroInvalido("línea ${k + 1}", m))
            val (tipo, resto) = when {
                linea.startsWith("lente gruesa") -> "gruesa" to linea.removePrefix("lente gruesa")
                linea.startsWith("lente") -> "lente" to linea.removePrefix("lente")
                linea.startsWith("espacio") -> "espacio" to linea.removePrefix("espacio")
                linea.startsWith("dioptrio") -> "dioptrio" to linea.removePrefix("dioptrio")
                linea.startsWith("espejo") -> "espejo" to linea.removePrefix("espejo")
                else -> return falla("debe empezar por «espacio», «lente», «lente gruesa», «dioptrio» o «espejo»")
            }
            val n = resto.split(',', ';', ' ', '\t').filter { it.isNotBlank() }.map { it.trim().toDoubleOrNull() ?: return falla("«${it.trim()}» no es un número") }
            if (n.any { !it.isFinite() }) return falla("los valores deben ser finitos")
            lista.add(when (tipo) {
                "espacio" -> {
                    if (n.size !in 1..2) return falla("«espacio d» o «espacio d n»")
                    if (n[0] < 0) return falla("la distancia no puede ser negativa")
                    if (n.size == 2 && !(n[1] >= 1)) return falla("el índice de refracción debe ser ≥ 1")
                    ElementoOptico.Espacio(n[0], n.getOrElse(1) { 1.0 })
                }
                "lente" -> {
                    if (n.size != 1) return falla("«lente f»")
                    if (n[0] == 0.0) return falla("la focal no puede ser 0")
                    ElementoOptico.Lente(n[0])
                }
                "gruesa" -> {
                    if (n.size != 4) return falla("«lente gruesa R₁ R₂ e n»")
                    if (n[0] == 0.0 || n[1] == 0.0) return falla("los radios no pueden ser 0 (un plano es un radio muy grande, como 1e12)")
                    if (n[2] < 0 || !(n[3] >= 1)) return falla("espesor ≥ 0 e índice ≥ 1")
                    ElementoOptico.LenteGruesa(n[0], n[1], n[2], n[3])
                }
                "dioptrio" -> {
                    if (n.size != 3) return falla("«dioptrio R n₁ n₂»")
                    if (n[0] == 0.0) return falla("el radio no puede ser 0")
                    if (!(n[1] >= 1 && n[2] >= 1)) return falla("los índices deben ser ≥ 1")
                    ElementoOptico.Dioptrio(n[0], n[1], n[2])
                }
                else -> {
                    if (n.size != 1) return falla("«espejo R»")
                    if (n[0] == 0.0) return falla("el radio no puede ser 0")
                    ElementoOptico.Espejo(n[0])
                }
            })
        }
        if (lista.isEmpty()) return Resultado.fallo(ErrorNumerico.ParametroInvalido("elementos", "escribe al menos un elemento"))
        if (lista.size > MAX_ELEMENTOS) return Resultado.fallo(ErrorNumerico.ParametroInvalido("elementos", "como mucho $MAX_ELEMENTOS"))
        return Resultado.exito(SistemaLeido(lista), CriterioParada.MetodoDirecto, MetodoId.FIS_OPTICA_PARAXIAL)
    }

    /**
     * El sistema paraxial de [elementos] con un objeto de altura [altura] a [objeto] del primero (en aire). Los rayos del diagrama salen del
     * extremo del objeto hacia cinco alturas del primer elemento.
     */
    fun paraxial(elementos: List<ElementoOptico>, objeto: Double, altura: Double): Resultado<SistemaParaxial> {
        if (elementos.isEmpty()) return Resultado.fallo(ErrorNumerico.ParametroInvalido("elementos", "escribe al menos un elemento"))
        if (!(objeto > 0 && objeto.isFinite())) return Resultado.fallo(ErrorNumerico.ParametroInvalido("objeto", "la distancia del objeto debe ser positiva (real, delante del primer elemento)"))
        if (!(altura != 0.0 && altura.isFinite())) return Resultado.fallo(ErrorNumerico.ParametroInvalido("altura", "la altura del objeto debe ser distinta de 0"))
        var m = doubleArrayOf(1.0, 0.0, 0.0, 1.0)
        for (e in elementos) m = producto(e.matriz, m)
        val (a, b, c, d) = m.toList()
        val longitud = elementos.sumOf { it.longitud }
        val escalaC = elementos.maxOf { e -> abs(e.matriz[2]) }.let { if (it > 0) it else 1.0 }
        val afocal = abs(c) <= 1e-12 * escalaC
        val focal = if (afocal) null else -1 / c
        val bfd = if (afocal) null else -a / c
        val ffd = if (afocal) null else d / c * -1
        val h1 = if (afocal) null else (d - 1) / c
        val h2 = if (afocal) null else (1 - a) / c
        val den = c * objeto + d
        val imagen = if (abs(den) <= 1e-12 * (abs(c * objeto) + abs(d))) null else -(a * objeto + b) / den
        val aumento = imagen?.let { a + c * it }
        // posiciones a lo largo del eje: el objeto en −s y cada elemento donde empieza
        val pos = DoubleArray(elementos.size)
        var z = 0.0
        for ((k, e) in elementos.withIndex()) { pos[k] = z; z += e.longitud }
        // rayos: del extremo del objeto a cinco alturas del primer elemento, propagados elemento a elemento
        val alturas = doubleArrayOf(-1.0, -0.5, 0.0, 0.5, 1.0).map { it * max(abs(altura) * 1.5, 1e-300) }
        val zFin = longitud + (imagen?.takeIf { it > 0 } ?: max(objeto, abs(focal ?: objeto)))
        val rayos = ArrayList<RayoOptico>()
        for (hy in alturas) {
            val zs = ArrayList<Double>()
            val ys = ArrayList<Double>()
            zs.add(-objeto); ys.add(altura)
            var y = hy
            var u = (hy - altura) / objeto // ángulo reducido en aire
            zs.add(0.0); ys.add(y)
            var zz = 0.0
            for (e in elementos) {
                when (e) {
                    is ElementoOptico.Espacio -> { y += e.d / e.n * u; zz += e.d; zs.add(zz); ys.add(y) }
                    is ElementoOptico.LenteGruesa -> {
                        u += ElementoOptico.Dioptrio(e.r1, 1.0, e.n).matriz[2] * y
                        y += e.e / e.n * u; zz += e.e; zs.add(zz); ys.add(y)
                        u += ElementoOptico.Dioptrio(e.r2, e.n, 1.0).matriz[2] * y
                    }
                    else -> u += e.matriz[2] * y
                }
            }
            zs.add(zFin); ys.add(y + (zFin - zz) * u)
            rayos.add(RayoOptico(zs.toDoubleArray(), ys.toDoubleArray(), false))
            // imagen virtual: la prolongación hacia atrás de cada rayo que sale
            if (imagen != null && imagen < 0) rayos.add(RayoOptico(doubleArrayOf(zz, zz + imagen), doubleArrayOf(y, y + imagen * u), true))
        }
        val avisos = ArrayList<Aviso>()
        if (afocal) avisos.add(Aviso(CodigoAviso.GENERAL, "sistema afocal (C = 0): no tiene focal; el aumento angular es D = ${"%.6g".formatearRaiz(d)}"))
        if (imagen != null && imagen < 0) avisos.add(Aviso(CodigoAviso.GENERAL, "la imagen es virtual: está ${"%.6g".formatearRaiz(-imagen)} antes del último elemento"))
        if (imagen == null) avisos.add(Aviso(CodigoAviso.GENERAL, "el objeto está en el foco anterior: la imagen se forma en el infinito"))
        // comprobación: det M = 1 (entra y sale en aire, ángulos reducidos)
        val det = a * d - b * c
        return Resultado.exito(
            SistemaParaxial(m, focal, bfd, ffd, h1, h2, objeto, altura, imagen, aumento, rayos, pos, longitud),
            CriterioParada.MetodoDirecto, MetodoId.FIS_OPTICA_PARAXIAL, avisos = avisos,
            comprobacion = Comprobacion("det(ABCD) = 1 (los índices de entrada y de salida son los del aire)", abs(det - 1) <= 1e-10, abs(det - 1)),
        )
    }

    /** La refracción de un rayo con ángulo [angulo] (°) en el primero de los [indices] a través de los demás (interfaces planas paralelas). */
    fun snell(indices: DoubleArray, angulo: Double): Resultado<RefraccionSnell> {
        if (indices.size < 2) return Resultado.fallo(ErrorNumerico.ParametroInvalido("índices", "hacen falta al menos dos medios"))
        if (indices.size > MAX_ELEMENTOS) return Resultado.fallo(ErrorNumerico.ParametroInvalido("índices", "como mucho $MAX_ELEMENTOS medios"))
        if (indices.any { !(it >= 1 && it.isFinite()) }) return Resultado.fallo(ErrorNumerico.ParametroInvalido("índices", "deben ser ≥ 1"))
        if (!(angulo >= 0 && angulo < 90)) return Resultado.fallo(ErrorNumerico.ParametroInvalido("ángulo", "entre 0° y 90° (sin llegar)"))
        val invariante = indices[0] * sin(Math.toRadians(angulo))
        val ang = ArrayList<Double>()
        ang.add(angulo)
        var total: Int? = null
        for (i in 1 until indices.size) {
            val s = invariante / indices[i]
            if (s > 1) { total = i - 1; break }
            ang.add(Math.toDegrees(asin(s)))
        }
        val criticos = (0 until indices.size - 1).map { i -> if (indices[i + 1] < indices[i]) Math.toDegrees(asin(indices[i + 1] / indices[i])) else null }
        // Fresnel en la primera interfaz (intensidades)
        val n1 = indices[0]
        val n2 = indices[1]
        val ci = cos(Math.toRadians(angulo))
        val st = invariante / n2
        val (rs, rp) = if (st > 1) 1.0 to 1.0 else {
            val ct = sqrt(1 - st * st)
            val a = (n1 * ci - n2 * ct) / (n1 * ci + n2 * ct)
            val b = (n2 * ci - n1 * ct) / (n2 * ci + n1 * ct)
            a * a to b * b
        }
        return Resultado.exito(
            RefraccionSnell(indices.copyOf(), ang.toDoubleArray(), total, criticos, rs, rp, 1 - rs, 1 - rp, Math.toDegrees(kotlin.math.atan(n2 / n1))),
            CriterioParada.MetodoDirecto, MetodoId.FIS_OPTICA_SNELL,
            avisos = if (total != null) listOf(Aviso(CodigoAviso.GENERAL, "reflexión total en la interfaz ${total + 1}: el ángulo supera el crítico")) else emptyList(),
        )
    }

    private fun sinc(x: Double) = if (abs(x) < 1e-8) 1 - x * x / 6 else sin(x) / x

    /** La intensidad de Fraunhofer (relativa al máximo central) en [angulo] (°): rendija de anchura [a]; doble rendija o red de [n] con separación [d]. */
    fun intensidad(tipo: TipoAbertura, a: Double, d: Double, n: Int, lambda: Double, angulo: Double): Double {
        val s = sin(Math.toRadians(angulo))
        val beta = PI * a * s / lambda
        val forma = sinc(beta).let { it * it }
        return when (tipo) {
            TipoAbertura.RENDIJA -> forma
            TipoAbertura.DOBLE -> cos(PI * d * s / lambda).let { it * it } * forma
            TipoAbertura.RED -> {
                val g = PI * d * s / lambda
                val sg = sin(g)
                val f = if (abs(sg) < 1e-9) cos(n * g) / cos(g) else sin(n * g) / (n * sg)
                f * f * forma
            }
        }
    }

    private fun angulos(maximo: Double, puntos: Int) = DoubleArray(puntos) { -maximo + 2 * maximo * it / (puntos - 1) }

    /** El patrón cerrado de Fraunhofer de −[maximo] a [maximo] grados. */
    fun fraunhofer(tipo: TipoAbertura, a: Double, d: Double, n: Int, lambda: Double, maximo: Double, puntos: Int = 1201): Resultado<Difraccion> {
        if (!(a > 0 && a.isFinite())) return Resultado.fallo(ErrorNumerico.ParametroInvalido("a", "la anchura de la rendija debe ser positiva"))
        if (!(lambda > 0 && lambda.isFinite())) return Resultado.fallo(ErrorNumerico.ParametroInvalido("λ", "la longitud de onda debe ser positiva"))
        if (!(maximo > 0 && maximo < 90)) return Resultado.fallo(ErrorNumerico.ParametroInvalido("ángulo máximo", "entre 0° y 90°"))
        if (puntos !in 21..MAX_ANGULOS) return Resultado.fallo(ErrorNumerico.ParametroInvalido("puntos", "entre 21 y $MAX_ANGULOS"))
        if (tipo != TipoAbertura.RENDIJA && !(d > a)) return Resultado.fallo(ErrorNumerico.ParametroInvalido("d", "la separación debe ser mayor que la anchura de cada rendija"))
        if (tipo == TipoAbertura.RED && n !in 2..100_000) return Resultado.fallo(ErrorNumerico.ParametroInvalido("N", "entre 2 y 100000 rendijas"))
        val th = angulos(maximo, puntos)
        val i = DoubleArray(puntos) { intensidad(tipo, a, d, n, lambda, th[it]) }
        val tope = sin(Math.toRadians(maximo)) * (1 + 1e-12)
        val minimos = generateSequence(1) { it + 1 }.map { it * lambda / a }.takeWhile { it <= tope }.map { Math.toDegrees(asin(min(it, 1.0))) }.toList()
        val ordenes = if (tipo == TipoAbertura.RENDIJA) emptyList() else generateSequence(0) { it + 1 }.map { it * lambda / d }.takeWhile { it <= tope }.map { Math.toDegrees(asin(min(it, 1.0))) }.toList()
        val avisos = if (tipo == TipoAbertura.RED && n > 2 && puntos < 20 * n * maximo * d / 90) listOf(Aviso(CodigoAviso.PRECISION_LIMITADA, "los máximos de la red son muy estrechos para tan pocos puntos: puede que la curva no los muestre enteros")) else emptyList()
        return Resultado.exito(Difraccion(th, i, minimos, ordenes, false), CriterioParada.MetodoDirecto, MetodoId.FIS_FRAUNHOFER, avisos = avisos)
    }

    /**
     * Fraunhofer de una abertura dada por sus [tramos] abiertos (x₁, x₂) por FFT: la transmisión promediada en cada celda de una rejilla de
     * [nFft] puntos (la abertura ocupa 1/64 de la ventana), su transformada, y |F(u)|² interpolada en u = sin θ/λ, relativa a u = 0.
     */
    fun fraunhoferAbertura(tramos: List<Pair<Double, Double>>, lambda: Double, maximo: Double, nFft: Int = 1 shl 15, puntos: Int = 1201): Resultado<Difraccion> {
        if (tramos.isEmpty()) return Resultado.fallo(ErrorNumerico.ParametroInvalido("abertura", "escribe al menos un tramo abierto"))
        if (tramos.any { !(it.second > it.first) || !it.first.isFinite() || !it.second.isFinite() }) return Resultado.fallo(ErrorNumerico.ParametroInvalido("abertura", "cada tramo es «x₁ x₂» con x₁ < x₂"))
        if (!(lambda > 0 && lambda.isFinite())) return Resultado.fallo(ErrorNumerico.ParametroInvalido("λ", "la longitud de onda debe ser positiva"))
        if (!(maximo > 0 && maximo < 90)) return Resultado.fallo(ErrorNumerico.ParametroInvalido("ángulo máximo", "entre 0° y 90°"))
        if (nFft < 1024 || nFft > (1 shl 20) || nFft and (nFft - 1) != 0) return Resultado.fallo(ErrorNumerico.ParametroInvalido("puntos de la FFT", "una potencia de 2 entre 1024 y 2²⁰"))
        val x0 = tramos.minOf { it.first }
        val x1 = tramos.maxOf { it.second }
        val ancho = x1 - x0
        val m = nFft / 64
        val dx = ancho / m
        val uMax = sin(Math.toRadians(maximo)) / lambda
        if (uMax > 0.25 / dx) return Resultado.fallo(ErrorNumerico.ParametroInvalido("puntos de la FFT", "con tan pocos puntos la rejilla no resuelve ángulos tan grandes: sube los puntos de la FFT"))
        // la transmisión promediada en cada celda [x₀ + kΔx, x₀ + (k+1)Δx): la fracción abierta
        val re = DoubleArray(nFft)
        for (k in 0 until m) {
            val a = x0 + k * dx
            val b = a + dx
            var abierto = 0.0
            for ((p, q) in tramos) abierto += max(0.0, min(b, q) - max(a, p))
            re[k] = abierto / dx
        }
        val (fr, fi) = Fft.transformar(re, DoubleArray(nFft))
        val pot = DoubleArray(nFft) { fr[it] * fr[it] + fi[it] * fi[it] }
        val centro = pot[0]
        if (!(centro > 0)) return Resultado.fallo(ErrorNumerico.ProblemaIncompatible("la abertura no deja pasar luz"))
        val du = 1 / (nFft * dx)
        // u = sin θ/λ → índice u/Δu (con los negativos al final); la fase lineal del origen no cambia |F|²
        fun en(u: Double): Double {
            val pos = u / du
            val k0 = kotlin.math.floor(pos).toInt()
            val f = pos - k0
            val a = pot[((k0 % nFft) + nFft) % nFft]
            val b = pot[(((k0 + 1) % nFft) + nFft) % nFft]
            return ((1 - f) * a + f * b) / centro
        }
        val th = angulos(maximo, puntos)
        val i = DoubleArray(puntos) { en(sin(Math.toRadians(th[it])) / lambda) }
        // Parseval: Σ|t|²Δx = Σ|F|²·Δx²·Δu (con la F de la FFT sin normalizar)
        val energiaX = re.sumOf { it * it } * dx
        val energiaU = pot.sum() * dx * dx * du
        val disc = abs(energiaX - energiaU) / energiaX
        return Resultado.exito(
            Difraccion(th, i, emptyList(), emptyList(), true), CriterioParada.MetodoDirecto, MetodoId.FIS_FRAUNHOFER,
            comprobacion = Comprobacion("Parseval: la energía de la abertura y la del espectro coinciden", disc <= 1e-10, disc),
        )
    }

    /** I/I₀ del borde recto en el parámetro de Fresnel [v] (v > 0: lado iluminado). */
    fun intensidadBorde(v: Double): Double {
        val cs = Fresnel.calcular(v)
        return ((cs[0] + 0.5) * (cs[0] + 0.5) + (cs[1] + 0.5) * (cs[1] + 0.5)) / 2
    }

    /** La difracción de un borde recto a la distancia [z] con la longitud de onda [lambda], en x de [xMin] a [xMax] (x > 0: lado iluminado). */
    fun bordeFresnel(lambda: Double, z: Double, xMin: Double, xMax: Double, puntos: Int = 1001, ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados)): Resultado<BordeFresnel> {
        if (!(lambda > 0 && lambda.isFinite())) return Resultado.fallo(ErrorNumerico.ParametroInvalido("λ", "la longitud de onda debe ser positiva"))
        if (!(z > 0 && z.isFinite())) return Resultado.fallo(ErrorNumerico.ParametroInvalido("z", "la distancia a la pantalla debe ser positiva"))
        if (!(xMax > xMin) || !xMin.isFinite() || !xMax.isFinite()) return Resultado.fallo(ErrorNumerico.ParametroInvalido("intervalo", "x mínimo < x máximo"))
        if (puntos !in 21..MAX_ANGULOS) return Resultado.fallo(ErrorNumerico.ParametroInvalido("puntos", "entre 21 y $MAX_ANGULOS"))
        val escala = sqrt(2 / (lambda * z))
        val x = DoubleArray(puntos) { xMin + (xMax - xMin) * it / (puntos - 1) }
        val i = DoubleArray(puntos) { intensidadBorde(x[it] * escala) }
        // el primer máximo: dI/dv = (C + ½)cos(πv²/2) + (S + ½)sin(πv²/2) = 0 entre v = 1 y 1,5
        val d = FuncionEscalar { v -> val cs = Fresnel.calcular(v); (cs[0] + 0.5) * cos(PI * v * v / 2) + (cs[1] + 0.5) * sin(PI * v * v / 2) }
        val vMax = (Toms748.resolver(d, 1.0, 1.5, ParametrosRaiz(1e-15, 1e-15, 200), ctx) as? Resultado.Exito)?.valor?.x
            ?: return Resultado.fallo(ErrorNumerico.NoConverge(0, 0, "no se encontró el primer máximo"))
        return Resultado.exito(BordeFresnel(x, i, vMax, intensidadBorde(vMax), vMax / escala, escala), CriterioParada.ToleranciaAbsoluta(1e-15), MetodoId.FIS_FRESNEL_BORDE)
    }
}
