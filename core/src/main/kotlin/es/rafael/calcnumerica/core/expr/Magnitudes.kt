package es.rafael.calcnumerica.core.expr

import es.rafael.calcnumerica.core.plataforma.toDouble
import java.lang.Math
import es.rafael.calcnumerica.core.common.Dimension
import es.rafael.calcnumerica.core.common.UnidadMostrada
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.units.ConstanteFisica
import es.rafael.calcnumerica.core.units.UnidadLeida
import es.rafael.calcnumerica.core.units.UnidadNoValida
import es.rafael.calcnumerica.core.units.UnidadesTexto
import java.math.BigDecimal
import kotlin.math.abs
import kotlin.math.cbrt
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.sqrt

/**
 * La aritmética de las magnitudes con unidad del lenguaje (fase 17H): se opera en SI y se comprueban las dimensiones (sumar metros y segundos es
 * un error, multiplicarlos da m·s). Una magnitud sin dimensiones se convierte en un número al operar (los ángulos, según el modo vigente). Las
 * temperaturas con el cero desplazado (°C, °F) solo se convierten.
 */
internal object Magnitudes {
    /** Lee la unidad de un nodo; un error se señala en su carácter dentro de las llaves. */
    fun leer(texto: String, posLlave: Int): UnidadLeida = try {
        UnidadesTexto.leer(texto)
    } catch (e: UnidadNoValida) {
        falla(posLlave + 1 + e.posicion + (texto.length - texto.trimStart().length), e.message ?: "unidad no válida")
    }

    private fun describir(d: Dimension) = UnidadesTexto.describir(d)

    /** Cómo se lee una magnitud en un mensaje: «3 km/h». */
    fun texto(m: Valor.Magnitud): String = "${Mat.texto(m.enSuUnidad)} ${m.unidad?.texto ?: UnidadesTexto.textoSI(m.dimension)}"

    /** `x{u}`: el número [v] (o 1 si es `{u}` suelto) en la unidad [u]. */
    fun literal(v: Valor?, u: UnidadLeida, pos: Int): Valor {
        val x = when (v) {
            null -> 1.0
            is Valor.Escalar -> v.valor
            is Valor.Magnitud -> falla(pos, "${texto(v)} ya tiene unidad: para cambiarla usa → {${u.texto}}")
            else -> falla(pos, "solo un número real puede llevar unidad, no ${Tipos.nombre(v)}")
        }
        val si = Mat.finito(u.aSI(x), pos)
        return when {
            u.angulo -> Valor.Magnitud(si, Dimension.SIN, u.mostrada(), angulo = true, enUnidad = x)
            u.dimension.esAdimensional -> Valor.Escalar(si)
            else -> Valor.Magnitud(si, u.dimension, u.mostrada(), afin = u.afin, enUnidad = x)
        }
    }

    /** `v → {u}`. */
    fun convertir(v: Valor, u: UnidadLeida, pos: Int, modo: ModoAngulo): Valor = when (v) {
        is Valor.Escalar -> when {
            // un número suelto es un ángulo en la unidad del modo vigente
            u.angulo -> {
                val origen = if (modo == ModoAngulo.GRADOS) UnidadesTexto.leer("°") else UnidadesTexto.leer("rad")
                val si = BigDecimal(v.valor).multiply(origen.factorExacto)
                Valor.Magnitud(si.toDouble(), Dimension.SIN, u.mostrada(), angulo = true, enUnidad = Mat.finito(u.desdeSI(si), pos))
            }
            u.dimension.esAdimensional -> Valor.Magnitud(v.valor, Dimension.SIN, u.mostrada(), enUnidad = Mat.finito(u.desdeSI(BigDecimal(v.valor)), pos))
            else -> falla(pos, "${Mat.texto(v.valor)} no tiene unidades: para convertir, escribe la de origen, como ${Mat.texto(v.valor)}{km} → {${u.texto}}")
        }
        is Valor.Magnitud -> {
            if (v.dimension != u.dimension) {
                falla(pos, "dimensiones incompatibles: ${texto(v)} es ${describir(v.dimension)} y ${u.texto} es ${describir(u.dimension)}")
            }
            if (v.afin && u.diferencia) falla(pos, "${texto(v)} es una temperatura, no una diferencia de temperatura: conviértela a K o °F, no a ${u.texto}")
            Valor.Magnitud(v.valor, v.dimension, u.mostrada(), afin = u.afin, angulo = u.angulo || v.angulo, enUnidad = Mat.finito(u.desdeSI(siExacto(v)), pos))
        }
        else -> falla(pos, "solo se puede convertir una magnitud con unidad, no ${Tipos.nombre(v)}")
    }

    /**
     * El valor SI de [m] como decimal: si se sabe el número tal como se escribió en una unidad que se puede volver a leer, desde él (sin el
     * redondeo del paso a SI: 25 °C → 77 °F exactos); si no, el SI guardado.
     */
    private fun siExacto(m: Valor.Magnitud): BigDecimal {
        val x = m.enUnidad
        val texto = m.unidad?.texto
        if (x != null && texto != null) {
            val u = try { UnidadesTexto.leer(texto) } catch (_: UnidadNoValida) { null }
            if (u != null && u.dimension == m.dimension) return BigDecimal(x).add(u.desplazamientoExacto).multiply(u.factorExacto)
        }
        return BigDecimal(m.valor)
    }

    /** Una constante física como magnitud (o como número si no tiene dimensiones). */
    fun constante(c: ConstanteFisica): Valor =
        if (c.dimension.esAdimensional) Valor.Escalar(c.valor) else Valor.Magnitud(c.valor, c.dimension, UnidadMostrada(c.unidad, 1.0))

    /** Una magnitud sin dimensiones se opera como el número que es (un ángulo, en la unidad del modo vigente). */
    fun normalizar(v: Valor, modo: ModoAngulo): Valor =
        if (v is Valor.Magnitud && v.dimension.esAdimensional) {
            Valor.Escalar(if (v.angulo && modo == ModoAngulo.GRADOS) v.valor * GRADOS_POR_RADIAN else v.valor)
        } else {
            v
        }

    private fun comprobarNoAfin(v: Valor, pos: Int) {
        if (v is Valor.Magnitud && v.afin) {
            falla(pos, "${texto(v)} es una temperatura con el cero desplazado y no se puede operar: conviértela antes a kelvin (→ {K}) o usa Δ${v.unidad?.texto} para diferencias")
        }
    }

    /**
     * Auditoría 2026-11-29 (BUG-006): una unidad compuesta en unidades SI coherentes (factor 1) se escribe con su nombre SI si es más corto:
     * m/s·s → m, m/s^2·kg → N. Las que no son coherentes (kW·h) o ya son el nombre SI (m·s) no cambian.
     */
    private fun simplificada(u: UnidadMostrada, d: Dimension): UnidadMostrada {
        if (u.factor != 1.0) return u
        val si = UnidadesTexto.textoSI(d)
        return if (si.length < u.texto.length) UnidadMostrada(si, 1.0) else u
    }

    private fun envolver(t: String) = if (t.any { it == '/' || it == '·' || it == ' ' || it == '^' }) "($t)" else t

    private fun unidadDe(m: Valor.Magnitud) = m.unidad ?: UnidadMostrada(UnidadesTexto.textoSI(m.dimension), 1.0)

    private fun resultado(si: Double, d: Dimension, u: UnidadMostrada?, pos: Int, enUnidad: Double? = null): Valor {
        val v = Mat.finito(si, pos)
        return if (d.esAdimensional) Valor.Escalar(v) else Valor.Magnitud(v, d, u, enUnidad = enUnidad?.takeIf { it.isFinite() })
    }

    /**
     * Un operador binario con alguna magnitud: `null` si ninguno de los dos operandos (ya normalizados) es una magnitud (lo hace la aritmética de
     * siempre).
     */
    fun aplicar(op: OpBinario, a0: Valor, b0: Valor, pos: Int, modo: ModoAngulo): Valor? {
        val a = normalizar(a0, modo)
        val b = normalizar(b0, modo)
        if (a !is Valor.Magnitud && b !is Valor.Magnitud) return if (a === a0 && b === b0) null else Operaciones.aplicar(op, a, b, pos)
        comprobarNoAfin(a, pos)
        comprobarNoAfin(b, pos)
        for (x in listOf(a, b)) if (x !is Valor.Magnitud && x !is Valor.Escalar) falla(pos, "no se puede operar una magnitud con unidad con ${Tipos.nombre(x)}")
        return when (op) {
            OpBinario.SUMA, OpBinario.RESTA -> {
                val verbo = if (op == OpBinario.SUMA) "sumar" else "restar"
                if (a !is Valor.Magnitud || b !is Valor.Magnitud) {
                    val m = (if (a is Valor.Magnitud) a else b) as Valor.Magnitud
                    falla(pos, "no se puede $verbo una magnitud con unidades (${texto(m)}) y un número sin unidades")
                }
                if (a.dimension != b.dimension) falla(pos, "no se pueden $verbo magnitudes de dimensiones distintas: ${describir(a.dimension)} y ${describir(b.dimension)}")
                // con la misma unidad y los dos números conocidos en ella, también se suman en ella (sin el redondeo del paso a SI)
                val ea = a.enUnidad
                val eb = b.enUnidad
                val enU = if (ea != null && eb != null && a.unidad != null && a.unidad == b.unidad) (if (op == OpBinario.SUMA) ea + eb else ea - eb) else null
                resultado(if (op == OpBinario.SUMA) a.valor + b.valor else a.valor - b.valor, a.dimension, a.unidad ?: b.unidad, pos, enU)
            }
            OpBinario.MULT -> when {
                a is Valor.Magnitud && b is Valor.Magnitud -> {
                    val ua = unidadDe(a)
                    val ub = unidadDe(b)
                    val u = if (a.unidad == null && b.unidad == null) null else simplificada(UnidadMostrada("${ua.texto}·${ub.texto}", ua.factor * ub.factor), a.dimension + b.dimension)
                    resultado(a.valor * b.valor, a.dimension + b.dimension, u, pos)
                }
                a is Valor.Magnitud -> (b as Valor.Escalar).valor.let { k -> resultado(a.valor * k, a.dimension, a.unidad, pos, a.enUnidad?.let { it * k }) }
                else -> (a as Valor.Escalar).valor.let { k -> resultado(k * (b as Valor.Magnitud).valor, b.dimension, b.unidad, pos, b.enUnidad?.let { k * it }) }
            }
            OpBinario.DIV -> when {
                a is Valor.Magnitud && b is Valor.Magnitud -> {
                    if (b.valor == 0.0) falla(pos, "división por cero")
                    val ua = unidadDe(a)
                    val ub = unidadDe(b)
                    val u = if (a.unidad == null && b.unidad == null) null else simplificada(UnidadMostrada("${ua.texto}/${envolver(ub.texto)}", ua.factor / ub.factor), a.dimension - b.dimension)
                    resultado(a.valor / b.valor, a.dimension - b.dimension, u, pos)
                }
                a is Valor.Magnitud -> {
                    val k = (b as Valor.Escalar).valor
                    if (k == 0.0) falla(pos, "división por cero")
                    resultado(a.valor / k, a.dimension, a.unidad, pos, a.enUnidad?.let { it / k })
                }
                else -> {
                    val m = b as Valor.Magnitud
                    if (m.valor == 0.0) falla(pos, "división por cero")
                    val u = m.unidad?.let { UnidadMostrada("1/${envolver(it.texto)}", 1 / it.factor) }
                    resultado((a as Valor.Escalar).valor / m.valor, Dimension.SIN - m.dimension, u, pos)
                }
            }
            OpBinario.POT -> {
                if (b is Valor.Magnitud) falla(pos, "el exponente no puede tener unidades (${texto(b)})")
                val m = a as Valor.Magnitud
                val p = (b as Valor.Escalar).valor
                val (num, den) = racional(p) ?: falla(pos, "${texto(m)} solo se puede elevar a un exponente entero o a una fracción sencilla")
                val d = m.dimension.potencia(num, den)
                    ?: falla(pos, "(${texto(m)})^${Mat.texto(p)} no tiene unidades con sentido: los exponentes de ${describir(m.dimension)} no son múltiplos de $den")
                val um = unidadDe(m)
                val e = if (den == 1) "$num" else "($num/$den)"
                val u = if (m.unidad == null) null else UnidadMostrada("${envolver(um.texto)}^$e", um.factor.pow(p))
                resultado(m.valor.pow(p), d, u, pos)
            }
        }
    }

    /** p como num/den con den ≤ 12 (2, 3, ½, ⅓, −2…), o `null`. */
    private fun racional(p: Double): Pair<Int, Int>? {
        if (!p.isFinite() || abs(p) > 64) return null
        for (den in 1..12) {
            val num = p * den
            if (abs(num - round(num)) <= 1e-12 * maxOf(1.0, abs(num))) return round(num).toInt() to den
        }
        return null
    }

    /** −x y +x. */
    fun signo(negar: Boolean, v: Valor.Magnitud, pos: Int): Valor {
        if (!negar) return v
        // −40{°F} es la temperatura de −40 °F (se niega el número en su escala, no el valor absoluto en kelvin)
        if (v.afin) {
            val u = v.unidad?.texto?.let { t -> try { UnidadesTexto.leer(t) } catch (_: UnidadNoValida) { null } }
                ?: falla(pos, "no se puede cambiar el signo de ${texto(v)}")
            val x = -v.enSuUnidad
            return v.copy(valor = Mat.finito(u.aSI(x), pos), enUnidad = x)
        }
        return v.copy(valor = -v.valor, enUnidad = v.enUnidad?.let { -it })
    }

    /** x% de una magnitud: la centésima parte, con su unidad. */
    fun porcentaje(v: Valor.Magnitud, pos: Int): Valor {
        comprobarNoAfin(v, pos)
        return v.copy(valor = v.valor / 100.0, enUnidad = v.enUnidad?.let { it / 100.0 })
    }

    /**
     * Una función integrada con algún argumento con unidad: abs, sqrt, cbrt, root, min, max, hypot y sign tienen sentido; el resto pide un número
     * sin unidades.
     */
    fun funcion(nombre: String, args: List<Valor>, pos: Int): Valor {
        for (x in args) comprobarNoAfin(x, pos)
        val m = args.first { it is Valor.Magnitud } as Valor.Magnitud
        fun mismas(): List<Valor.Magnitud> {
            val ms = args.map { it as? Valor.Magnitud ?: falla(pos, "«$nombre»: todos los argumentos deben tener la misma dimensión que ${texto(m)}") }
            for (x in ms) if (x.dimension != m.dimension) falla(pos, "«$nombre»: dimensiones distintas (${describir(m.dimension)} y ${describir(x.dimension)})")
            return ms
        }
        fun raiz(q: Int): Valor {
            val d = m.dimension.potencia(1, q) ?: falla(pos, "«$nombre» de ${texto(m)} no tiene unidades con sentido (${describir(m.dimension)})")
            if (q == 2 && m.valor < 0) falla(pos, "«sqrt» de una magnitud negativa (${texto(m)})")
            val v = if (q == 2) sqrt(m.valor) else if (q == 3) cbrt(m.valor) else Math.signum(m.valor) * abs(m.valor).pow(1.0 / q)
            val u = m.unidad?.let { UnidadMostrada(if (q == 2) "√${envolver(it.texto)}" else "${envolver(it.texto)}^(1/$q)", it.factor.pow(1.0 / q)) }
            return resultado(v, d, u, pos)
        }
        return when (nombre) {
            "abs" -> m.copy(valor = abs(m.valor), enUnidad = m.enUnidad?.let { abs(it) })
            "sign" -> Valor.Escalar(Math.signum(m.valor))
            "sqrt" -> raiz(2)
            "cbrt" -> raiz(3)
            "root" -> {
                if (args[0] !is Valor.Magnitud || args[1] is Valor.Magnitud) falla(pos, "«root»: el índice no puede tener unidades")
                val q = (args[1] as? Valor.Escalar)?.valor ?: falla(pos, "«root»: el índice debe ser un número")
                if (q != round(q) || q < 1 || q > 12) falla(pos, "«root» de una magnitud: el índice debe ser un entero de 1 a 12")
                raiz(q.toInt())
            }
            "min", "max" -> {
                val ms = mismas()
                (if (nombre == "min") ms.minByOrNull { it.valor } else ms.maxByOrNull { it.valor })!!
            }
            "hypot" -> {
                val ms = mismas()
                resultado(ms.fold(0.0) { acc, x -> hypot(acc, x.valor) }, m.dimension, m.unidad, pos)
            }
            else -> falla(pos, "«$nombre» no admite magnitudes con unidad (${texto(m)}): divide por la unidad, como x/{m}, o conviértela antes")
        }
    }
}
