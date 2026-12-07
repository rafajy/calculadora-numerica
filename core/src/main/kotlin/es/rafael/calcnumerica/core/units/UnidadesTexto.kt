package es.rafael.calcnumerica.core.units

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.common.Dimension
import es.rafael.calcnumerica.core.common.UnidadMostrada
import java.math.BigDecimal
import java.math.MathContext

/** Una unidad leída de un texto entre llaves: su relación con el SI, `SI = (x + desplazamiento)·factor`, y su dimensión. */
class UnidadLeida internal constructor(
    val texto: String,
    /** El factor y el desplazamiento EXACTOS en decimal (los del conversor; 34 cifras en las compuestas). */
    val factorExacto: BigDecimal,
    val desplazamientoExacto: BigDecimal,
    val dimension: Dimension,
    /** Solo unidades de ángulo (rad, °, ′, ″, gon, vuelta). */
    val angulo: Boolean,
    /** Una diferencia de temperatura (ΔK, Δ°C…), que no es una temperatura absoluta. */
    val diferencia: Boolean,
) {
    val factor: Double get() = factorExacto.toDouble()
    val desplazamiento: Double get() = desplazamientoExacto.toDouble()
    val afin: Boolean get() = desplazamientoExacto.signum() != 0

    /** x en esta unidad, en SI, con un solo redondeo. */
    fun aSI(x: Double): Double = BigDecimal(x).add(desplazamientoExacto).multiply(factorExacto, UnidadesTexto.MC).toDouble()

    /** Un valor SI exacto (como decimal) en esta unidad, con un solo redondeo. */
    fun desdeSI(si: BigDecimal): Double = si.divide(factorExacto, UnidadesTexto.MC).subtract(desplazamientoExacto).toDouble()

    fun mostrada(): UnidadMostrada = UnidadMostrada(texto, factor, desplazamiento)
}

/** Error al leer una unidad, con la posición dentro del texto entre llaves. */
class UnidadNoValida(val posicion: Int, mensaje: String) : Exception(mensaje)

/**
 * Las unidades del lenguaje de la calculadora (fase 17H): las de las 23 magnitudes del conversor ([Magnitud]), las del SI con sus prefijos y lo que
 * se forma con ellas: `km/h`, `kg·m/s^2`, `m s^-2`, `m/s²`, `J/(kg·K)`, `kWh`, `mA`, `GiB`… Las temperaturas con el cero desplazado (°C, °F) solo
 * pueden ir solas. Referencia: BIPM, *Le Système international d’unités* (9.ª ed., 2019), tablas 2, 4 y 7.
 */
object UnidadesTexto {
    private class Simbolo(val factor: BigDecimal, val desplazamiento: BigDecimal, val dimension: Dimension, val angulo: Boolean, val diferencia: Boolean, val prefijable: Boolean)

    private val tabla = HashMap<String, Simbolo>()

    private fun si(simbolo: String, dimension: Dimension, factor: String = "1", prefijable: Boolean = true, angulo: Boolean = false) {
        tabla.getOrPut(simbolo) { Simbolo(BigDecimal(factor), BigDecimal.ZERO, dimension, angulo, false, prefijable) }
    }

    /** Prefijos del SI (y los binarios de la información), del más largo al más corto. */
    private val PREFIJOS: List<Pair<String, BigDecimal>> = listOf(
        "da" to "1e1", "Ki" to "1024", "Mi" to "1048576", "Gi" to "1073741824", "Ti" to "1099511627776",
        "Q" to "1e30", "R" to "1e27", "Y" to "1e24", "Z" to "1e21", "E" to "1e18", "P" to "1e15", "T" to "1e12", "G" to "1e9", "M" to "1e6", "k" to "1e3", "h" to "1e2",
        "d" to "1e-1", "c" to "1e-2", "m" to "1e-3", "µ" to "1e-6", "μ" to "1e-6", "u" to "1e-6", "n" to "1e-9", "p" to "1e-12", "f" to "1e-15", "a" to "1e-18",
        "z" to "1e-21", "y" to "1e-24", "r" to "1e-27", "q" to "1e-30",
    ).map { it.first to BigDecimal(it.second) }

    internal val MC: MathContext = MathContext.DECIMAL128

    /** La dimensión de cada magnitud del conversor. */
    fun dimension(m: Magnitud): Dimension = when (m) {
        Magnitud.LONGITUD -> Dimension.LONGITUD
        Magnitud.SUPERFICIE -> Dimension.SUPERFICIE
        Magnitud.VOLUMEN -> Dimension.VOLUMEN
        Magnitud.MASA -> Dimension.MASA
        Magnitud.TEMPERATURA, Magnitud.DIFERENCIA_TEMPERATURA -> Dimension.TEMPERATURA
        Magnitud.TIEMPO -> Dimension.TIEMPO
        Magnitud.VELOCIDAD -> Dimension.VELOCIDAD
        Magnitud.ACELERACION -> Dimension.ACELERACION
        Magnitud.FUERZA -> Dimension.FUERZA
        Magnitud.PRESION -> Dimension.PRESION
        Magnitud.ENERGIA -> Dimension.ENERGIA
        Magnitud.POTENCIA -> Dimension.POTENCIA
        Magnitud.ANGULO -> Dimension.SIN
        Magnitud.FRECUENCIA -> Dimension.FRECUENCIA
        Magnitud.INFORMACION -> Dimension.INFORMACION
        Magnitud.DENSIDAD -> Dimension.DENSIDAD
        Magnitud.CAUDAL -> Dimension.CAUDAL
        Magnitud.CONCENTRACION_MOLAR -> Dimension.CONCENTRACION_MOLAR
        Magnitud.CORRIENTE -> Dimension.CORRIENTE
        Magnitud.TENSION -> Dimension.TENSION
        Magnitud.RESISTENCIA -> Dimension.RESISTENCIA
        Magnitud.CARGA -> Dimension.CARGA
    }

    init {
        // 1) las unidades básicas y derivadas del SI (con prefijos); ganan a las del conversor: C es el culombio, F el faradio, T el tesla
        si("m", Dimension.LONGITUD); si("g", Dimension.MASA, "1e-3"); si("s", Dimension.TIEMPO); si("A", Dimension.CORRIENTE)
        si("K", Dimension.TEMPERATURA); si("mol", Dimension.CANTIDAD); si("cd", Dimension.INTENSIDAD_LUMINOSA)
        si("N", Dimension.FUERZA); si("J", Dimension.ENERGIA); si("W", Dimension.POTENCIA); si("Pa", Dimension.PRESION); si("Hz", Dimension.FRECUENCIA)
        si("C", Dimension.CARGA); si("V", Dimension.TENSION); si("Ω", Dimension.RESISTENCIA); si("ohm", Dimension.RESISTENCIA)
        si("F", Dimension.CAPACIDAD); si("H", Dimension.INDUCTANCIA); si("T", Dimension.CAMPO_MAGNETICO); si("Wb", Dimension.FLUJO_MAGNETICO)
        si("S", Dimension.CONDUCTANCIA); si("L", Dimension.VOLUMEN, "1e-3"); si("l", Dimension.VOLUMEN, "1e-3")
        si("eV", Dimension.ENERGIA, "1.602176634e-19"); si("Wh", Dimension.ENERGIA, "3600"); si("bar", Dimension.PRESION, "1e5"); si("cal", Dimension.ENERGIA, "4.184")
        si("B", Dimension.INFORMACION); si("bit", Dimension.INFORMACION, "0.125"); si("rad", Dimension.SIN, angulo = true)
        si("t", Dimension.MASA, "1000", prefijable = false)
        // 2) los nombres que pisarían otra unidad: a es el año (no el área), M el molar (no la milla náutica, que es nmi)
        tabla["a"] = Simbolo(BigDecimal(31557600), BigDecimal.ZERO, Dimension.TIEMPO, false, false, false)
        tabla["M"] = Simbolo(BigDecimal(1000), BigDecimal.ZERO, Dimension.CONCENTRACION_MOLAR, false, false, false)
        // 3) las del conversor, por su símbolo y por su identificador (sin espacios; las compuestas como km/h se leen también por partes)
        for (mag in Magnitud.entries) for (u in mag.unidades) {
            val s = Simbolo(u.mul.divide(u.div, MC), u.desplazamiento, dimension(mag), mag == Magnitud.ANGULO, mag == Magnitud.DIFERENCIA_TEMPERATURA, false)
            for (clave in listOf(u.simbolo, u.id)) if (' ' !in clave && '(' !in clave) tabla.getOrPut(clave) { s }
        }
    }

    private fun esLetraDeUnidad(c: Char) = c.isLetter() || c == '°' || c == '′' || c == '″' || c == '₀'

    private val SUPERINDICES = "⁰¹²³⁴⁵⁶⁷⁸⁹"

    /** Busca un símbolo: tal cual o con un prefijo del SI delante de una unidad que lo admite. */
    private fun simbolo(texto: String): Simbolo? {
        tabla[texto]?.let { return it }
        for ((p, f) in PREFIJOS) {
            if (texto.length > p.length && texto.startsWith(p)) {
                val base = tabla[texto.substring(p.length)] ?: continue
                if (!base.prefijable) continue
                // los binarios (Ki, Mi, Gi, Ti) solo con la información
                if (p.endsWith("i") && base.dimension != Dimension.INFORMACION) continue
                return Simbolo(base.factor.multiply(f), BigDecimal.ZERO, base.dimension, base.angulo, false, false)
            }
        }
        return null
    }

    /** El resultado parcial del análisis: factor, dimensión y si solo hay ángulos / una única unidad sin exponente. */
    private class Parcial(val factor: BigDecimal, val dimension: Dimension, val soloAngulos: Boolean, val unico: Simbolo?)

    /** Lee [texto] (lo que va entre las llaves). @throws UnidadNoValida con un mensaje en español. */
    fun leer(texto: String): UnidadLeida {
        // las teclas del teclado propio: ÷ y × (y el − del exponente) valen como / y *
        val t = texto.trim().replace('÷', '/').replace('∕', '/').replace('−', '-')
        if (t.isEmpty()) throw UnidadNoValida(0, "las llaves están vacías: escribe una unidad, como {m} o {km/h}")
        // unidades del conversor escritas tal cual (km/h, m/s², BTU/h, rad/s…)
        tabla[t]?.let { s -> return UnidadLeida(normalizar(t), s.factor, s.desplazamiento, s.dimension, s.angulo, s.diferencia) }
        val l = Lector(t)
        val p = l.producto()
        if (l.i < t.length) throw UnidadNoValida(l.i, "no se esperaba «${t[l.i]}» en la unidad «$t»")
        val unico = p.unico
        if (unico == null) {
            // una temperatura con el cero desplazado no se puede combinar
            if (l.usoAfin != null) throw UnidadNoValida(0, "«${l.usoAfin}» tiene el cero desplazado y no se puede combinar con otras unidades ni elevar: use K (o Δ°C para diferencias)")
            return UnidadLeida(normalizar(t), p.factor, BigDecimal.ZERO, p.dimension, p.soloAngulos && p.dimension.esAdimensional, false)
        }
        return UnidadLeida(normalizar(t), unico.factor, unico.desplazamiento, unico.dimension, unico.angulo, unico.diferencia)
    }

    /** Lo que se muestra: `*` como `·`; el resto tal cual. */
    private fun normalizar(t: String) = t.replace("*", "·").replace(Regex("\\s+"), " ")

    private class Lector(val t: String) {
        var i = 0
        var usoAfin: String? = null

        fun blancos() { while (i < t.length && t[i] == ' ') i++ }

        /** producto := potencia ((· | * | / | espacio) potencia)* */
        fun producto(): Parcial {
            var acc = potencia()
            while (true) {
                val antes = i
                blancos()
                if (i >= t.length || t[i] == ')') { i = maxOf(antes, i); break }
                val c = t[i]
                val divide = c == '/'
                if (c == '*' || c == '·' || c == '⋅' || c == '×' || c == '/') i++ else if (i == antes) throw UnidadNoValida(i, "no se esperaba «$c» en la unidad «$t»")
                blancos()
                val der = potencia()
                acc = Parcial(
                    if (divide) acc.factor.divide(der.factor, MC) else acc.factor.multiply(der.factor, MC),
                    if (divide) acc.dimension - der.dimension else acc.dimension + der.dimension,
                    acc.soloAngulos && der.soloAngulos, null,
                )
            }
            return acc
        }

        /** potencia := átomo [^ entero | superíndice | cifras] */
        fun potencia(): Parcial {
            val inicio = i
            val (base, simbolo) = atomo()
            var exp: Int? = null
            if (i < t.length && t[i] == '^') {
                i++
                val ini = i
                if (i < t.length && (t[i] == '-' || t[i] == '−')) i++
                while (i < t.length && t[i].isDigit()) i++
                exp = t.substring(ini, i).replace('−', '-').toIntOrNull() ?: throw UnidadNoValida(ini, "después de ^ va un exponente entero")
            } else if (i < t.length && (t[i] in SUPERINDICES || t[i] == '⁻')) {
                val negativo = t[i] == '⁻'
                if (negativo) i++
                val ini = i
                while (i < t.length && t[i] in SUPERINDICES) i++
                if (i == ini) throw UnidadNoValida(ini, "falta el exponente")
                exp = t.substring(ini, i).map { SUPERINDICES.indexOf(it) }.joinToString("").toInt().let { if (negativo) -it else it }
            } else if (i < t.length && t[i].isDigit() && simbolo != null) {
                val ini = i
                while (i < t.length && t[i].isDigit()) i++
                exp = t.substring(ini, i).toInt()
            }
            if (exp == null) return base
            if (simbolo != null && simbolo.desplazamiento.signum() != 0) usoAfin = t.substring(inicio, i)
            val f = if (exp >= 0) base.factor.pow(exp, MC) else BigDecimal.ONE.divide(base.factor.pow(-exp, MC), MC)
            return Parcial(f, base.dimension * exp, base.soloAngulos, null)
        }

        /** átomo := símbolo | ( producto ) | 1 */
        fun atomo(): Pair<Parcial, Simbolo?> {
            blancos()
            if (i >= t.length) throw UnidadNoValida(i, "falta una unidad al final de «$t»")
            if (t[i] == '(') {
                val abre = i
                i++
                val p = producto()
                blancos()
                if (i >= t.length || t[i] != ')') throw UnidadNoValida(abre, "el paréntesis de la unidad «$t» no se cierra")
                i++
                return Parcial(p.factor, p.dimension, p.soloAngulos, null) to null
            }
            if (t[i] == '1') { i++; return Parcial(BigDecimal.ONE, Dimension.SIN, true, null) to null }
            val ini = i
            while (i < t.length && esLetraDeUnidad(t[i])) i++
            if (i == ini) throw UnidadNoValida(i, "no se esperaba «${t[i]}» en la unidad «$t»")
            var nombre = t.substring(ini, i)
            // símbolos del conversor con cifras (g0, m2, m3…): si existen tal cual, se toman enteros
            var j = i
            while (j < t.length && t[j].isDigit()) j++
            if (j > i && tabla.containsKey(t.substring(ini, j))) { nombre = t.substring(ini, j); i = j }
            val s = simbolo(nombre) ?: throw UnidadNoValida(ini, "unidad desconocida «$nombre»")
            if (s.desplazamiento.signum() != 0) usoAfin = nombre
            return Parcial(s.factor, s.dimension, s.angulo, s) to s
        }
    }

    /** Cómo se llama una dimensión en los mensajes: «velocidad (m/s)», o sus unidades SI si no tiene nombre. */
    fun describir(d: Dimension): String {
        val nombre = NOMBRES[d]
        val si = d.textoSI()
        return when {
            d.esAdimensional -> "sin dimensiones"
            nombre != null -> "$nombre ($si)"
            else -> si
        }
    }

    private val NOMBRES: Map<Dimension, String> = mapOf(
        Dimension.LONGITUD to "longitud", Dimension.SUPERFICIE to "superficie", Dimension.VOLUMEN to "volumen", Dimension.MASA to "masa",
        Dimension.TIEMPO to "tiempo", Dimension.CORRIENTE to "corriente", Dimension.TEMPERATURA to "temperatura", Dimension.CANTIDAD to "cantidad de sustancia",
        Dimension.INFORMACION to "información", Dimension.VELOCIDAD to "velocidad", Dimension.ACELERACION to "aceleración", Dimension.FUERZA to "fuerza",
        Dimension.PRESION to "presión", Dimension.ENERGIA to "energía", Dimension.POTENCIA to "potencia", Dimension.FRECUENCIA to "frecuencia",
        Dimension.DENSIDAD to "densidad", Dimension.CAUDAL to "caudal", Dimension.CONCENTRACION_MOLAR to "concentración molar", Dimension.CARGA to "carga",
        Dimension.TENSION to "tensión", Dimension.RESISTENCIA to "resistencia", Dimension.CAPACIDAD to "capacidad eléctrica",
        Dimension.INDUCTANCIA to "inductancia", Dimension.CAMPO_MAGNETICO to "campo magnético", Dimension.FLUJO_MAGNETICO to "flujo magnético",
        Dimension.CONDUCTANCIA to "conductancia",
    )

    /** Unidades SI con nombre para mostrar un resultado sin unidad elegida (N, J, W…). */
    private val DERIVADAS: Map<Dimension, String> = mapOf(
        Dimension.FUERZA to "N", Dimension.ENERGIA to "J", Dimension.POTENCIA to "W", Dimension.PRESION to "Pa", Dimension.CARGA to "C",
        Dimension.TENSION to "V", Dimension.RESISTENCIA to "Ω", Dimension.CAPACIDAD to "F", Dimension.INDUCTANCIA to "H",
        Dimension.CAMPO_MAGNETICO to "T", Dimension.FLUJO_MAGNETICO to "Wb", Dimension.CONDUCTANCIA to "S", Dimension.FRECUENCIA to "Hz",
    )

    /** El texto SI de una dimensión para mostrar: el nombre derivado si lo tiene (J), si no las unidades básicas (kg·m²/s³). */
    fun textoSI(d: Dimension): String = DERIVADAS[d] ?: d.textoSI()
}
