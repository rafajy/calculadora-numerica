package es.rafael.calcnumerica.core.expr

import es.rafael.calcnumerica.core.plataforma.toDouble
import java.lang.Math
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.Exacto
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.linalg.Condicion
import es.rafael.calcnumerica.core.linalg.LU
import es.rafael.calcnumerica.core.linalg.Rango
import es.rafael.calcnumerica.core.linalg.TipoNorma
import es.rafael.calcnumerica.core.linalg.Operaciones as OperacionesLineales
import kotlin.math.PI
import kotlin.math.abs

/** Una función integrada. [cuerpo] recibe los argumentos ya evaluados, la posición de la llamada y los [Ajustes]. */
internal class Funcion(val nombre: String, val minArgs: Int, val maxArgs: Int, val cuerpo: (List<Valor>, Int, Ajustes) -> Valor)

/**
 * Las funciones integradas de SPEC §3 (46 nombres). Todas devuelven un número finito o fallan con un
 * error de dominio en español; nunca un NaN ni un infinito en silencio. Las funciones de variable real
 * (`sqrt`, `ln`, `asin`, `acosh`…) se extienden al plano complejo con la rama principal cuando el argumento
 * real queda fuera de su dominio (`sqrt(-4) = 2i`); el resto solo admite reales. Las que necesitan el módulo
 * de matrices (fase 6) responden con un error claro mientras no exista.
 *
 * Valores exactos (SPEC §3): `sin(pi) = 0`, `atan(1) = pi/4`… salen de la etiqueta [Exacto] del argumento
 * (ver [TablaExacta]); sin etiqueta, o con `Ajustes.exactos = false`, el resultado es IEEE puro.
 */
/** Las funciones del lenguaje añadidas en la fase 17 (polinomios…), fuera de la lista de SPEC §3: para que la app las enseñe y las pruebe. */
val funcionesAmpliadas: Set<String> get() = Funciones.AMPLIACIONES

internal object Funciones {
    private val tabla: Map<String, Funcion> = construir()

    fun buscar(nombre: String): Funcion? = tabla[nombre]
    fun existe(nombre: String): Boolean = nombre in tabla
    fun nombres(): Set<String> = tabla.keys

    /** Las funciones añadidas en las fases 17 y 19, además de las 46 de SPEC §3. */
    val AMPLIACIONES: Set<String> get() = FuncionesPolinomios.NOMBRES + FuncionesEstadistica.NOMBRES + FuncionesSeries.NOMBRES + FuncionesMetodos.NOMBRES + FuncionesEspeciales.NOMBRES + FuncionesVectores.NOMBRES + FuncionesAleatorias.NOMBRES + FuncionesIncertidumbre.NOMBRES +
        FuncionesLogicas.NOMBRES + FuncionesEnteras.NOMBRES + FuncionesComaFlotante.NOMBRES + MATRICIALES

    /** Fase 28D: las funciones de matrices de la calculadora (fuera de la lista de SPEC §3). */
    val MATRICIALES: Set<String> = setOf("expm", "sqrtm", "logm")

    private fun plural(k: Int) = if (k == 1) "1 argumento" else "$k argumentos"

    fun comprobarAridad(f: Funcion, recibidos: Int, pos: Int) {
        if (recibidos in f.minArgs..f.maxArgs) return
        val esperado = when {
            f.maxArgs == Int.MAX_VALUE -> "necesita al menos ${plural(f.minArgs)}"
            f.minArgs == f.maxArgs -> "espera ${plural(f.minArgs)}"
            else -> "espera de ${f.minArgs} a ${plural(f.maxArgs)}"
        }
        falla(pos, "${f.nombre} $esperado, pero recibió $recibidos")
    }

    // ---------- argumentos ----------

    /** Un argumento que debe ser un número real (los complejos se rechazan con un mensaje propio). */
    private fun real(nombre: String, v: Valor, pos: Int): Valor.Escalar = when (v) {
        is Valor.Escalar -> v
        is Valor.Complejo -> falla(pos, "«$nombre» solo admite números reales")
        else -> falla(pos, "$nombre espera un número, no ${Tipos.nombre(v)}")
    }

    /** Un argumento que puede ser real o complejo. */
    private fun numero(nombre: String, v: Valor, pos: Int): Valor =
        if (esNumero(v)) v else falla(pos, "$nombre espera un número, no ${Tipos.nombre(v)}")

    private fun escalar(r: Double, pos: Int, exacto: Exacto? = null): Valor = Valor.Escalar(Mat.finito(r, pos), exacto)

    private fun esCero(e: Exacto?) = e != null && e.num == 0L

    // ---------- ángulos ----------

    /** El ángulo de un argumento trigonométrico, en radianes y exacto si se conoce (0 o múltiplo de π). */
    private fun anguloExacto(tag: Exacto?, aj: Ajustes): Exacto? = when {
        tag == null -> null
        tag.num == 0L -> Exacto.CERO
        aj.modoAngulo == ModoAngulo.RADIANES -> tag as? Exacto.MultiploDePi
        tag is Exacto.Racional -> ExactoOps.multiplicar(tag, Exacto.MultiploDePi(1, 180))
        else -> null
    }

    /** Un ángulo resultado: radianes, o grados si ese es el modo; [exacto] (en radianes) lo hace exacto. */
    private fun resultadoAngulo(radianes: Double, exacto: Exacto?, pos: Int, aj: Ajustes): Valor {
        if (aj.modoAngulo == ModoAngulo.RADIANES) {
            return if (exacto != null) Valor.Escalar(ExactoOps.valor(exacto), exacto) else escalar(radianes, pos)
        }
        val grados = ExactoOps.aGrados(exacto)
        return if (grados != null) Valor.Escalar(ExactoOps.valor(grados), grados) else escalar(radianes * GRADOS_POR_RADIAN, pos)
    }

    private fun aGradosSiHaceFalta(z: Cx, aj: Ajustes) =
        if (aj.modoAngulo == ModoAngulo.GRADOS) Cx(z.re * GRADOS_POR_RADIAN, z.im * GRADOS_POR_RADIAN) else z

    private fun aRadianesSiHaceFalta(z: Cx, aj: Ajustes) =
        if (aj.modoAngulo == ModoAngulo.GRADOS) Cx(z.re * RADIANES_POR_GRADO, z.im * RADIANES_POR_GRADO) else z

    /** sin (0), cos (1) o tan (2) de un número real o complejo, con la tabla exacta de los múltiplos de π/12. */
    private fun trigonometrica(nombre: String, clase: Int, v: Valor, pos: Int, aj: Ajustes): Valor {
        if (v is Valor.Escalar) {
            val k = anguloExacto(v.exacto, aj)?.let { TablaExacta.doceavos(it) }
            if (k != null) {
                val r = when (clase) {
                    0 -> TablaExacta.sin(k)
                    1 -> TablaExacta.cos(k)
                    else -> TablaExacta.tan(k) ?: falla(pos, "tan(x) no está definida: el ángulo es un polo (π/2 + nπ)")
                }
                return Valor.Escalar(r.valor, r.exacto)
            }
            val x = if (aj.modoAngulo == ModoAngulo.GRADOS) v.valor * RADIANES_POR_GRADO else v.valor
            return escalar(when (clase) { 0 -> Math.sin(x); 1 -> Math.cos(x); else -> Math.tan(x) }, pos)
        }
        val z = aRadianesSiHaceFalta(v.aCx(), aj)
        return valorDeCx(when (clase) { 0 -> FuncionesComplejas.sin(z); 1 -> FuncionesComplejas.cos(z); else -> FuncionesComplejas.tan(z) }, null, null, pos)
    }

    /** El valor exacto (en múltiplos de π) de asin/acos/atan en x = tag, como (p, q) con ángulo pπ/q; `null` si no hay. */
    private fun inversaExacta(clase: Int, tag: Exacto?): Pair<Long, Long>? {
        if (tag !is Exacto.Racional) return null
        val n = tag.num
        val d = tag.den
        return when (clase) {
            0 -> when { // asin
                n == 0L -> 0L to 1L
                d == 2L && n == 1L -> 1L to 6L
                d == 2L && n == -1L -> -1L to 6L
                d == 1L && n == 1L -> 1L to 2L
                d == 1L && n == -1L -> -1L to 2L
                else -> null
            }
            1 -> when { // acos
                n == 0L -> 1L to 2L
                d == 2L && n == 1L -> 1L to 3L
                d == 2L && n == -1L -> 2L to 3L
                d == 1L && n == 1L -> 0L to 1L
                d == 1L && n == -1L -> 1L to 1L
                else -> null
            }
            else -> when { // atan
                n == 0L -> 0L to 1L
                d == 1L && n == 1L -> 1L to 4L
                d == 1L && n == -1L -> -1L to 4L
                else -> null
            }
        }
    }

    private fun exactoDe(p: Long, q: Long): Exacto? = Exacto.multiploDePi(p, q)

    /** asin (0), acos (1) o atan (2). */
    private fun inversaTrigonometrica(nombre: String, clase: Int, v: Valor, pos: Int, aj: Ajustes): Valor {
        if (v is Valor.Escalar && (clase == 2 || abs(v.valor) <= 1.0)) {
            val ex = inversaExacta(clase, v.exacto)
            if (ex != null) return resultadoAngulo(0.0, exactoDe(ex.first, ex.second), pos, aj)
            val r = when (clase) { 0 -> Math.asin(v.valor); 1 -> Math.acos(v.valor); else -> Math.atan(v.valor) }
            return resultadoAngulo(r, null, pos, aj)
        }
        val z = v.aCx()
        if (clase == 2 && z.re == 0.0 && abs(z.im) == 1.0) falla(pos, "atan(x) no está definida en x = ±i")
        val r = when (clase) { 0 -> FuncionesComplejas.asin(z); 1 -> FuncionesComplejas.acos(z); else -> FuncionesComplejas.atan(z) }
        return valorDeCx(aGradosSiHaceFalta(r, aj), null, null, pos)
    }

    private fun signo(e: Exacto) = java.lang.Long.signum(e.num)

    /** El ángulo exacto (p, q) de atan2(y, x) cuando el punto está sobre un eje o una diagonal, o `null`. */
    private fun anguloAtan2Exacto(y: Exacto?, x: Exacto?): Pair<Long, Long>? {
        if (y !is Exacto.Racional || x !is Exacto.Racional) return null
        val sy = signo(y)
        val sx = signo(x)
        if (sy == 0 && sx == 0) return null
        if (sy == 0) return if (sx > 0) 0L to 1L else 1L to 1L
        if (sx == 0) return if (sy > 0) 1L to 2L else -1L to 2L
        if (abs(y.num) != abs(x.num) || y.den != x.den) return null
        return when {
            sy > 0 && sx > 0 -> 1L to 4L
            sy > 0 -> 3L to 4L
            sx < 0 -> -3L to 4L
            else -> -1L to 4L
        }
    }

    private fun atan2(y: Double, x: Double, ty: Exacto?, tx: Exacto?, pos: Int, aj: Ajustes): Valor {
        val ex = anguloAtan2Exacto(ty, tx)
        if (ex != null) return resultadoAngulo(0.0, exactoDe(ex.first, ex.second), pos, aj)
        return resultadoAngulo(Math.atan2(y, x), null, pos, aj)
    }

    private fun argumento(v: Valor, pos: Int, aj: Ajustes): Valor = when (v) {
        is Valor.Escalar ->
            if (v.valor < 0.0) resultadoAngulo(PI, Exacto.PI, pos, aj) else resultadoAngulo(0.0, Exacto.CERO, pos, aj)
        is Valor.Complejo -> atan2(v.im, v.re, v.exactoIm, v.exactoRe, pos, aj)
        else -> falla(pos, "arg espera un número, no ${Tipos.nombre(v)}")
    }

    // ---------- exponencial y logaritmos ----------

    /** e^v: con la parte imaginaria exacta (múltiplo de π/12) sale de la tabla: `e^(iπ) = −1`, no `−1 + 1,2e-16i`. */
    fun exp(v: Valor, pos: Int): Valor {
        if (v is Valor.Escalar) {
            return escalar(Math.exp(v.valor), pos, if (esCero(v.exacto)) Exacto.UNO else null)
        }
        val c = v as Valor.Complejo
        val k = c.exactoIm?.let { if (it.num == 0L || it is Exacto.MultiploDePi) TablaExacta.doceavos(it) else null }
        if (k == null) return valorDeCx(FuncionesComplejas.exp(c.aCx()), null, null, pos)
        val modulo = Math.exp(c.re)
        val cs = TablaExacta.cos(k)
        val sn = TablaExacta.sin(k)
        val moduloUno = esCero(c.exactoRe)
        fun etiqueta(t: ValorExacto) = if (moduloUno) t.exacto else if (esCero(t.exacto)) Exacto.CERO else null
        return valorDeCx(Cx(modulo * cs.valor, modulo * sn.valor), etiqueta(cs), etiqueta(sn), pos)
    }

    private val LN10 = Math.log(10.0)
    private const val LN2 = 0.6931471805599453

    /** ln del número real o complejo [v] (rama principal); 0 no tiene logaritmo. [base] 10 o 2 divide ambas partes (log, log2); 0 es el natural. */
    private fun logaritmo(nombre: String, v: Valor, pos: Int, base: Int): Cx {
        val z = v.aCx()
        if (z.re == 0.0 && z.im == 0.0) falla(pos, "$nombre(0) no está definido")
        if (v is Valor.Escalar) {
            val x = v.valor
            val modulo = when (base) { 10 -> Math.log10(abs(x)); 2 -> Mat.log2(abs(x)); else -> Math.log(abs(x)) }
            val angulo = if (x < 0.0) PI / (when (base) { 10 -> LN10; 2 -> LN2; else -> 1.0 }) else 0.0
            return Cx(modulo, angulo)
        }
        val l = FuncionesComplejas.ln(z)
        return when (base) { 10 -> Cx(l.re / LN10, l.im / LN10); 2 -> Cx(l.re / LN2, l.im / LN2); else -> l }
    }

    private fun logaritmoNatural(v: Valor, pos: Int): Valor {
        if (v is Valor.Escalar && v.valor > 0.0) {
            return escalar(Math.log(v.valor), pos, if (v.exacto == Exacto.UNO) Exacto.CERO else null)
        }
        val l = logaritmo("ln", v, pos, 0)
        val esMenosUno = v is Valor.Escalar && v.exacto == Exacto.Racional(-1, 1)
        return valorDeCx(l, if (esMenosUno) Exacto.CERO else null, if (v is Valor.Escalar) Exacto.PI else null, pos)
    }

    private fun logaritmoGeneral(nombre: String, v: Valor, base: Int, pos: Int): Valor {
        if (v is Valor.Escalar && v.valor > 0.0) {
            return escalar(if (base == 10) Math.log10(v.valor) else Mat.log2(v.valor), pos)
        }
        return valorDeCx(logaritmo(nombre, v, pos, base), null, null, pos)
    }

    private fun logaritmoEnBase(x: Valor, b: Valor, pos: Int): Valor {
        if (x is Valor.Escalar && b is Valor.Escalar && x.valor > 0.0 && b.valor > 0.0) {
            if (b.valor == 1.0) falla(pos, "la base del logaritmo debe ser distinta de 1")
            return escalar(Mat.logBase(x.valor, b.valor), pos)
        }
        if (b.aCx().let { it.re == 0.0 && it.im == 0.0 }) falla(pos, "la base del logaritmo no puede ser 0")
        val lx = logaritmo("log", x, pos, 0)
        val lb = logaritmo("log", b, pos, 0)
        if (lb.re == 0.0 && lb.im == 0.0) falla(pos, "la base del logaritmo debe ser distinta de 1")
        return valorDeCx(FuncionesComplejas.dividir(lx, lb), null, null, pos)
    }

    // ---------- raíces ----------

    private fun raizCuadrada(v: Valor, pos: Int): Valor {
        if (v is Valor.Escalar) {
            if (v.valor >= 0.0) return escalar(Math.sqrt(v.valor), pos, ExactoOps.raizExacta(v.exacto))
            return valorDeCx(Cx(0.0, Math.sqrt(-v.valor)), Exacto.CERO, ExactoOps.raizExacta(ExactoOps.negar(v.exacto)), pos)
        }
        return valorDeCx(FuncionesComplejas.sqrt(v.aCx()), null, null, pos)
    }

    private fun raiz(x: Valor, n: Valor, pos: Int): Valor {
        if (x is Valor.Escalar && n is Valor.Escalar) {
            if (n.valor == 0.0) falla(pos, "el índice de la raíz no puede ser 0")
            val enteroImpar = n.valor == Math.floor(n.valor) && n.valor % 2.0 != 0.0
            if (x.valor >= 0.0 || enteroImpar) return escalar(Mat.raiz(x.valor, n.valor, pos), pos)
        }
        if (n.aCx().let { it.re == 0.0 && it.im == 0.0 }) falla(pos, "el índice de la raíz no puede ser 0")
        return Operaciones.potencia(x, Operaciones.dividir(Valor.Escalar(1.0, Exacto.UNO), n, pos), pos)
    }

    // ---------- construcción de la tabla ----------

    private fun construir(): Map<String, Funcion> {
        val m = LinkedHashMap<String, Funcion>()

        /** Real → real, definida en todo ℝ (o con error de dominio propio). [cero] es el resultado exacto en x = 0. */
        fun f1(n: String, cero: Exacto? = null, op: (Double, Int) -> Double) {
            m[n] = Funcion(n, 1, 1) { a, p, _ ->
                val v = real(n, a[0], p)
                escalar(op(v.valor, p), p, if (cero != null && esCero(v.exacto)) cero else null)
            }
        }

        /** Una función entera de dos argumentos calculada con BigInteger: el double más cercano y, si cabe en un Long, su etiqueta exacta. */
        fun enteraExacta(n: String, op: (Double, Double, Int) -> java.math.BigInteger) {
            m[n] = Funcion(n, 2, 2) { a, p, aj ->
                val b = op(real(n, a[0], p).valor, real(n, a[1], p).valor, p)
                escalar(b.toDouble(), p, if (aj.exactos && b.bitLength() < 63) Exacto.Racional(b.toLong(), 1) else null)
            }
        }

        fun f2(n: String, op: (Double, Double, Int) -> Double) {
            m[n] = Funcion(n, 2, 2) { a, p, _ -> escalar(op(real(n, a[0], p).valor, real(n, a[1], p).valor, p), p) }
        }

        /** Función de variable real extendida a ℂ: [real] dentro de [enDominio]; fuera (y con complejos), [complejo]. */
        fun extendida(n: String, cero: Exacto?, enDominio: (Double) -> Boolean, real: (Double) -> Double, complejo: (Cx, Int) -> Cx) {
            m[n] = Funcion(n, 1, 1) { a, p, _ ->
                val v = numero(n, a[0], p)
                if (v is Valor.Escalar && enDominio(v.valor)) {
                    escalar(real(v.valor), p, if (cero != null && esCero(v.exacto)) cero else null)
                } else {
                    valorDeCx(complejo(v.aCx(), p), null, null, p)
                }
            }
        }

        /** El valor de un resultado de `linalg`, o el error de evaluación con su mensaje (en la posición [p] de la llamada). */
        fun <V : ConSalidas> unico(nombre: String, r: Resultado<V>, p: Int): V = when (r) {
            is Resultado.Exito -> r.valor
            is Resultado.Fallo -> falla(p, "«$nombre»: ${r.error.mensaje}")
        }

        /** Una matriz (o un escalar como matriz 1×1) para `rank`, `cond` y `matnorm`. */
        fun comoMatriz(nombre: String, v: Valor, p: Int): Valor.Matriz = when (v) {
            is Valor.Matriz -> v
            is Valor.Escalar -> Valor.Matriz(1, 1, doubleArrayOf(v.valor))
            else -> falla(p, "«$nombre» necesita una matriz")
        }

        /** El segundo argumento de `cond` y `matnorm`: 1 (norma 1), 2 (norma 2) o 0 (norma ∞); sin él, `cond` usa la 2 y `matnorm` la de Frobenius. */
        fun tipoDeNorma(nombre: String, v: Valor, p: Int): TipoNorma {
            val k = (v as? Valor.Escalar)?.valor
            return when (k) {
                1.0 -> TipoNorma.UNO
                2.0 -> TipoNorma.DOS
                0.0 -> TipoNorma.INFINITO
                else -> falla(p, "«$nombre»: el segundo argumento es la norma: 1, 2 o 0 (norma ∞); sin él, ${if (nombre == "cond") "κ₂" else "la norma de Frobenius"}")
            }
        }

        fun sinMatrices(n: String, min: Int, max: Int) {
            m[n] = Funcion(n, min, max) { _, p, _ -> falla(p, "«$n» necesita el módulo de matrices (aún no disponible)") }
        }

        fun agregado(n: String, elegir: (Double, Double) -> Boolean) {
            m[n] = Funcion(n, 1, Int.MAX_VALUE) { args, p, _ ->
                var mejor = Double.NaN
                var etiqueta: Exacto? = null
                var vacio = true
                fun acumular(x: Double, e: Exacto?) {
                    if (vacio || elegir(mejor, x)) {
                        mejor = x
                        etiqueta = e
                    }
                    vacio = false
                }
                for (v in args) {
                    when (v) {
                        is Valor.Escalar -> acumular(v.valor, v.exacto)
                        is Valor.Complejo -> falla(p, "«$n» solo admite números reales")
                        is Valor.Vector -> for (k in 0 until v.tamano) acumular(v[k], null)
                        is Valor.Matriz -> for (x in v.aArray()) acumular(x, null)
                        else -> falla(p, "$n espera números, vectores o matrices, no ${Tipos.nombre(v)}")
                    }
                }
                escalar(mejor, p, etiqueta)
            }
        }

        // trigonométricas (en el modo de ángulo vigente)
        for ((n, clase) in listOf("sin" to 0, "cos" to 1, "tan" to 2)) {
            m[n] = Funcion(n, 1, 1) { a, p, aj -> trigonometrica(n, clase, numero(n, a[0], p), p, aj) }
        }
        for ((n, clase) in listOf("asin" to 0, "acos" to 1, "atan" to 2)) {
            m[n] = Funcion(n, 1, 1) { a, p, aj -> inversaTrigonometrica(n, clase, numero(n, a[0], p), p, aj) }
        }
        m["atan2"] = Funcion("atan2", 2, 2) { a, p, aj ->
            val y = real("atan2", a[0], p)
            val x = real("atan2", a[1], p)
            atan2(y.valor, x.valor, y.exacto, x.exacto, p, aj)
        }
        m["arg"] = Funcion("arg", 1, 1) { a, p, aj -> argumento(numero("arg", a[0], p), p, aj) }

        // hiperbólicas (no son ángulos: no dependen del modo)
        extendida("sinh", Exacto.CERO, { true }, Math::sinh) { z, _ -> FuncionesComplejas.sinh(z) }
        extendida("cosh", Exacto.UNO, { true }, Math::cosh) { z, _ -> FuncionesComplejas.cosh(z) }
        extendida("tanh", Exacto.CERO, { true }, Math::tanh) { z, _ -> FuncionesComplejas.tanh(z) }
        extendida("asinh", Exacto.CERO, { true }, Mat::asinh) { z, _ -> FuncionesComplejas.asinh(z) }
        extendida("acosh", null, { it >= 1.0 }, Mat::acosh) { z, _ -> FuncionesComplejas.acosh(z) }
        extendida("atanh", Exacto.CERO, { abs(it) < 1.0 }, Mat::atanh) { z, p ->
            if (z.im == 0.0 && abs(z.re) == 1.0) falla(p, "atanh(x) no está definida en x = ±1 (es un polo)")
            FuncionesComplejas.atanh(z)
        }

        // conversión de ángulos
        m["deg"] = Funcion("deg", 1, 1) { a, p, _ ->
            val v = real("deg", a[0], p)
            val grados = ExactoOps.aGrados(v.exacto)
            if (grados != null) Valor.Escalar(ExactoOps.valor(grados), grados) else escalar(Math.toDegrees(v.valor), p)
        }
        m["rad"] = Funcion("rad", 1, 1) { a, p, _ ->
            val v = real("rad", a[0], p)
            val rad = ExactoOps.aRadianes(v.exacto)
            if (rad != null) Valor.Escalar(ExactoOps.valor(rad), rad) else escalar(Math.toRadians(v.valor), p)
        }

        // exponenciales, logaritmos y raíces
        m["exp"] = Funcion("exp", 1, 1) { a, p, _ -> exp(numero("exp", a[0], p), p) }
        m["ln"] = Funcion("ln", 1, 1) { a, p, _ -> logaritmoNatural(numero("ln", a[0], p), p) }
        m["log2"] = Funcion("log2", 1, 1) { a, p, _ -> logaritmoGeneral("log2", numero("log2", a[0], p), 2, p) }
        m["log"] = Funcion("log", 1, 2) { a, p, _ ->
            if (a.size == 1) logaritmoGeneral("log", numero("log", a[0], p), 10, p)
            else logaritmoEnBase(numero("log", a[0], p), numero("log", a[1], p), p)
        }
        m["sqrt"] = Funcion("sqrt", 1, 1) { a, p, _ -> raizCuadrada(numero("sqrt", a[0], p), p) }
        m["cbrt"] = Funcion("cbrt", 1, 1) { a, p, _ ->
            val v = numero("cbrt", a[0], p)
            if (v is Valor.Escalar) escalar(Math.cbrt(v.valor), p)
            else valorDeCx(FuncionesComplejas.pow(v.aCx(), Cx(1.0 / 3.0, 0.0)), null, null, p)
        }
        m["root"] = Funcion("root", 2, 2) { a, p, _ -> raiz(numero("root", a[0], p), numero("root", a[1], p), p) }
        m["pow"] = Funcion("pow", 2, 2) { a, p, _ -> Operaciones.potencia(numero("pow", a[0], p), numero("pow", a[1], p), p) }
        f2("hypot") { x, y, _ -> Math.hypot(x, y) }

        // módulo, redondeos, signo y restos
        m["abs"] = Funcion("abs", 1, 1) { a, p, _ ->
            when (val v = numero("abs", a[0], p)) {
                is Valor.Escalar -> escalar(abs(v.valor), p, ExactoOps.abs(v.exacto))
                else -> escalar(FuncionesComplejas.abs(v.aCx()), p)
            }
        }
        f1("sign") { x, _ -> if (x > 0.0) 1.0 else if (x < 0.0) -1.0 else 0.0 }
        fun redondeo(n: String, op: (Double) -> Double, exacto: (Exacto?) -> Exacto?) {
            m[n] = Funcion(n, 1, 1) { a, p, _ -> real(n, a[0], p).let { escalar(op(it.valor), p, exacto(it.exacto)) } }
        }
        redondeo("floor", Math::floor, ExactoOps::piso)
        redondeo("ceil", Math::ceil, ExactoOps::techo)
        redondeo("trunc", Mat::truncar, ExactoOps::truncar)
        redondeo("round", Mat::redondear, ExactoOps::redondear)
        f2("mod") { a, b, p -> Mat.modulo(a, b, p) }
        f2("rem") { a, b, p -> Mat.resto(a, b, p) }

        // combinatoria exacta
        f1("fact") { n, p -> Mat.factorial(n, p) }
        // auditoría 2026-11-29 (BUG-007): con su etiqueta exacta entera si cabe en 64 bits (nCr(60,30) se ve 118264581564861424, no en notación E)
        enteraExacta("nCr") { n, k, p -> Mat.combinacionesExactas(n, k, p) }
        enteraExacta("nPr") { n, k, p -> Mat.variacionesExactas(n, k, p) }

        // máximo y mínimo de números, vectores o matrices (conserva la etiqueta del elegido)
        agregado("max") { a, b -> b > a }
        agregado("min") { a, b -> b < a }

        // partes de un número complejo
        m["re"] = Funcion("re", 1, 1) { a, p, _ ->
            when (val v = numero("re", a[0], p)) {
                is Valor.Complejo -> Valor.Escalar(v.re, v.exactoRe)
                else -> v
            }
        }
        m["im"] = Funcion("im", 1, 1) { a, p, _ ->
            when (val v = numero("im", a[0], p)) {
                is Valor.Complejo -> Valor.Escalar(v.im, v.exactoIm)
                else -> Valor.Escalar(0.0, Exacto.CERO)
            }
        }
        m["conj"] = Funcion("conj", 1, 1) { a, p, _ ->
            when (val v = numero("conj", a[0], p)) {
                is Valor.Complejo -> valorDeCx(Cx(v.re, -v.im), v.exactoRe, ExactoOps.negar(v.exactoIm), p)
                else -> v
            }
        }

        // álgebra lineal: det y trace desde la fase 6A; rank, cond y matnorm llegan con la SVD (6B)
        m["det"] = Funcion("det", 1, 1) { a, p, _ ->
            when (val v = a[0]) {
                is Valor.Escalar -> v
                is Valor.Matriz -> Valor.Escalar(unico("det", LU.determinante(v), p).valor)
                else -> falla(p, "«det» necesita una matriz cuadrada")
            }
        }
        m["trace"] = Funcion("trace", 1, 1) { a, p, _ ->
            when (val v = a[0]) {
                is Valor.Escalar -> v
                is Valor.Matriz -> unico("trace", OperacionesLineales.traza(v), p).valor
                else -> falla(p, "«trace» necesita una matriz cuadrada")
            }
        }
        m["rank"] = Funcion("rank", 1, 1) { a, p, _ ->
            val matriz = comoMatriz("rank", a[0], p)
            Valor.Escalar(unico("rank", Rango.de(matriz), p).rango.toDouble())
        }
        m["cond"] = Funcion("cond", 1, 2) { a, p, _ ->
            val matriz = comoMatriz("cond", a[0], p)
            val tipo = if (a.size == 2) tipoDeNorma("cond", a[1], p) else TipoNorma.DOS
            Valor.Escalar(unico("cond", Condicion.de(matriz, tipo), p).valor)
        }
        m["matnorm"] = Funcion("matnorm", 1, 2) { a, p, _ ->
            val matriz = comoMatriz("matnorm", a[0], p)
            val tipo = if (a.size == 2) tipoDeNorma("matnorm", a[1], p) else TipoNorma.FROBENIUS
            (unico("matnorm", OperacionesLineales.norma(matriz, tipo), p).valor)
        }
        // fase 28D: funciones de matrices (expm, de la 6B, no estaba en la calculadora)
        m["expm"] = Funcion("expm", 1, 1) { a, p, _ -> unico("expm", es.rafael.calcnumerica.core.linalg.Expm.de(comoMatriz("expm", a[0], p)), p).exponencial }
        m["sqrtm"] = Funcion("sqrtm", 1, 1) { a, p, _ -> unico("sqrtm", es.rafael.calcnumerica.core.linalg.FuncionesMatriz.sqrtm(comoMatriz("sqrtm", a[0], p)), p).valor }
        m["logm"] = Funcion("logm", 1, 1) { a, p, _ -> unico("logm", es.rafael.calcnumerica.core.linalg.FuncionesMatriz.logm(comoMatriz("logm", a[0], p)), p).valor }
        // ampliaciones de la fase 17 (fuera de la lista de SPEC §3)
        FuncionesPolinomios.anadir(m)
        FuncionesEstadistica.anadir(m)
        FuncionesSeries.anadir(m)
        FuncionesMetodos.anadir(m)
        // fase 19D: funciones especiales
        FuncionesEspeciales.anadir(m)
        // fase 19E: vectores y datos
        FuncionesVectores.anadir(m)
        FuncionesAleatorias.anadir(m)
        FuncionesIncertidumbre.anadir(m)
        // fase 21A: funciones a trozos y lógica
        FuncionesLogicas.anadir(m)
        // fase 21C: teoría de números y aritmética entera
        FuncionesEnteras.anadir(m)
        // fase 21D: ulp, nextup y nextdown
        FuncionesComaFlotante.anadir(m)
        return m
    }
}
