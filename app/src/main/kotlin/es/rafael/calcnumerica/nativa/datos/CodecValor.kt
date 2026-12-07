package es.rafael.calcnumerica.nativa.datos

import es.rafael.calcnumerica.core.common.Dimension
import es.rafael.calcnumerica.core.common.Exacto
import es.rafael.calcnumerica.core.common.Fuente
import es.rafael.calcnumerica.core.common.ResumenMonteCarlo
import es.rafael.calcnumerica.core.common.UnidadMostrada
import es.rafael.calcnumerica.core.common.Valor
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/**
 * Guarda y lee un [Valor] como texto JSON SIN PERDER NI UN BIT («precisión interna completa aunque se muestre
 * redondeado», SPEC §3): cada `double` se escribe como sus 64 bits en hexadecimal (16 cifras), así que `0.1+0.2`,
 * `-0.0`, los subnormales y los infinitos vuelven idénticos. Los vectores y matrices concatenan sus palabras en
 * una sola cadena. La etiqueta exacta (`3/10`, `π/6`) se guarda aparte.
 *
 * Todo error de formato (texto corrupto, versión futura, tipo desconocido) es `IllegalArgumentException`:
 * quien lee decide qué hacer con un dato ilegible (el almacén lo omite, no tumba la app).
 */
object CodecValor {
    const val VERSION = 1

    fun codificar(valor: Valor): String = when (valor) {
        is Valor.Escalar -> objeto("E") {
            put("x", bits(valor.valor))
            valor.exacto?.let { put("e", exacto(it)) }
        }
        is Valor.Complejo -> objeto("C") {
            put("re", bits(valor.re))
            put("im", bits(valor.im))
            valor.exactoRe?.let { put("er", exacto(it)) }
            valor.exactoIm?.let { put("ei", exacto(it)) }
        }
        is Valor.Vector -> objeto("V") { put("d", bits(valor.aArray())) }
        is Valor.VectorComplejo -> objeto("VC") {
            put("re", bits(DoubleArray(valor.tamano) { valor.re(it) }))
            put("im", bits(DoubleArray(valor.tamano) { valor.im(it) }))
        }
        is Valor.Matriz -> objeto("M") {
            put("f", valor.filas)
            put("c", valor.columnas)
            put("d", bits(valor.aArray()))
        }
        is Valor.Tabla -> objeto("T") {
            put("cols", JsonArray(valor.columnas.map { JsonPrimitive(it) }))
            put("f", valor.numFilas)
            put("d", bits(DoubleArray(valor.numFilas * valor.columnas.size) { valor[it / valor.columnas.size, it % valor.columnas.size] }))
        }
        is Valor.FuncionTabulada -> objeto("FT") {
            put("x", bits(valor.xs()))
            put("y", bits(valor.ys()))
            valor.segundas()?.let { put("m", bits(it)) } // spline cúbico (fase 9A); sin «m», lineal por tramos
        }
        is Valor.FuncionDefinida -> throw IllegalArgumentException("una función definida no es un valor guardable: se guarda como función")
        // fase 17H: el valor SI, los 8 exponentes de la dimensión, la unidad con que se muestra (texto, factor y desplazamiento) y el número en ella
        is Valor.Magnitud -> objeto("U") {
            put("x", bits(valor.valor))
            put("dim", JsonArray(with(valor.dimension) { listOf(m, kg, s, a, k, mol, cd, b) }.map { JsonPrimitive(it) }))
            valor.unidad?.let { u ->
                put("u", u.texto)
                put("uf", bits(u.factor))
                put("ud", bits(u.desplazamiento))
            }
            valor.enUnidad?.let { put("en", bits(it)) }
            if (valor.afin) put("afin", true)
            if (valor.angulo) put("ang", true)
        }
        // fase 19G: el valor central (un escalar o una magnitud, codificado dentro), cada entrada con su id (las dependencias se siguen por él),
        // su valor, su incertidumbre y su nombre, la derivada respecto a cada una y, si se hizo, la comprobación de Monte Carlo
        is Valor.Incierto -> objeto("I") {
            put("c", codificar(valor.central))
            put("f", JsonArray(valor.fuentes.map { f ->
                buildJsonObject {
                    put("id", f.id.toString())
                    put("x", bits(f.valor))
                    put("u", bits(f.incertidumbre))
                    f.etiqueta?.let { put("et", it) }
                }
            }))
            put("d", bits(DoubleArray(valor.fuentes.size) { valor.derivada(it) }))
            valor.monteCarlo?.let { m ->
                put("mc", buildJsonObject {
                    put("n", m.muestras)
                    put("ok", m.validas)
                    put("r", bits(doubleArrayOf(m.media, m.desviacion, m.inferior, m.superior)))
                    put("aparta", m.apartaLineal)
                })
            }
        }
    }

    fun decodificar(texto: String): Valor {
        try {
            val o = Json.parseToJsonElement(texto).jsonObject
            val version = o.getValue("v").jsonPrimitive.int
            require(version <= VERSION) { "formato $version más nuevo que el que entiende esta versión ($VERSION)" }
            return when (val tipo = o.getValue("t").jsonPrimitive.content) {
                "E" -> Valor.Escalar(doubles(o, "x").single(), o.exactoOpcional("e"))
                "C" -> Valor.Complejo(doubles(o, "re").single(), doubles(o, "im").single(), o.exactoOpcional("er"), o.exactoOpcional("ei"))
                "V" -> Valor.Vector(doubles(o, "d"))
                "VC" -> Valor.VectorComplejo(doubles(o, "re"), doubles(o, "im"))
                "M" -> Valor.Matriz(o.getValue("f").jsonPrimitive.int, o.getValue("c").jsonPrimitive.int, doubles(o, "d"))
                "T" -> {
                    val columnas = o.getValue("cols").jsonArray.map { it.jsonPrimitive.content }
                    val filas = o.getValue("f").jsonPrimitive.int
                    val d = doubles(o, "d")
                    require(d.size == filas * columnas.size) { "tabla con datos de más o de menos" }
                    Valor.Tabla(columnas, List(filas) { i -> DoubleArray(columnas.size) { j -> d[i * columnas.size + j] } })
                }
                "U" -> {
                    val d = o.getValue("dim").jsonArray.map { it.jsonPrimitive.int }
                    require(d.size == 8) { "dimensión con ${d.size} exponentes" }
                    val unidad = o["u"]?.jsonPrimitive?.contentOrNull?.let { UnidadMostrada(it, doubles(o, "uf").single(), doubles(o, "ud").single()) }
                    Valor.Magnitud(
                        doubles(o, "x").single(), Dimension(d[0], d[1], d[2], d[3], d[4], d[5], d[6], d[7]), unidad,
                        afin = o["afin"]?.jsonPrimitive?.contentOrNull == "true", angulo = o["ang"]?.jsonPrimitive?.contentOrNull == "true",
                        enUnidad = if (o.containsKey("en")) doubles(o, "en").single() else null,
                    )
                }
                "I" -> {
                    val central = decodificar(o.getValue("c").jsonPrimitive.content)
                    val fuentes = o.getValue("f").jsonArray.map { e ->
                        val f = e.jsonObject
                        Fuente(f.getValue("id").jsonPrimitive.content.toLong(), doubles(f, "x").single(), doubles(f, "u").single(), f["et"]?.jsonPrimitive?.contentOrNull)
                    }
                    val mc = o["mc"]?.jsonObject?.let { m ->
                        val r = doubles(m, "r")
                        require(r.size == 4) { "Monte Carlo con ${r.size} números" }
                        ResumenMonteCarlo(m.getValue("n").jsonPrimitive.int, m.getValue("ok").jsonPrimitive.int, r[0], r[1], r[2], r[3], m.getValue("aparta").jsonPrimitive.content == "true")
                    }
                    Valor.Incierto(central, fuentes, doubles(o, "d"), mc)
                }
                "FT" -> Valor.FuncionTabulada(doubles(o, "x"), doubles(o, "y"), if (o.containsKey("m")) doubles(o, "m") else null)
                else -> throw IllegalArgumentException("tipo de valor desconocido «$tipo»")
            }
        } catch (e: IllegalArgumentException) {
            throw e
        } catch (e: Exception) { // JSON mal formado, campos que faltan, números que no son números…
            throw IllegalArgumentException("valor guardado ilegible: ${e.message}", e)
        }
    }

    // ---------- piezas ----------

    private fun objeto(tipo: String, cuerpo: kotlinx.serialization.json.JsonObjectBuilder.() -> Unit): String =
        buildJsonObject {
            put("v", VERSION)
            put("t", tipo)
            cuerpo()
        }.toString()

    /** 16 cifras hexadecimales por `double`: los 64 bits de IEEE-754, sin pérdida. */
    private fun bits(x: Double): String = bits(doubleArrayOf(x))

    private fun bits(xs: DoubleArray): String {
        val sb = StringBuilder(xs.size * 16)
        for (x in xs) {
            val b = java.lang.Double.doubleToRawLongBits(x)
            val alto = (b ushr 32).toInt()
            val bajo = b.toInt()
            sb.append(hex8(alto)).append(hex8(bajo))
        }
        return sb.toString()
    }

    private fun hex8(x: Int): String = java.lang.Integer.toHexString(x).padStart(8, '0')

    private fun doubles(o: JsonObject, campo: String): DoubleArray {
        val s = o.getValue(campo).jsonPrimitive.content
        require(s.length % 16 == 0) { "campo «$campo» con longitud ${s.length}, no múltiplo de 16" }
        return DoubleArray(s.length / 16) { k ->
            val alto = java.lang.Long.parseLong(s.substring(16 * k, 16 * k + 8), 16)
            val bajo = java.lang.Long.parseLong(s.substring(16 * k + 8, 16 * k + 16), 16)
            java.lang.Double.longBitsToDouble((alto shl 32) or bajo)
        }
    }

    /** `r:3/10` (racional) o `p:1/6` (múltiplo de π). */
    private fun exacto(e: Exacto): String = (if (e is Exacto.MultiploDePi) "p:" else "r:") + "${e.num}/${e.den}"

    private fun JsonObject.exactoOpcional(campo: String): Exacto? {
        val s = this[campo]?.jsonPrimitive?.contentOrNull ?: return null
        val (tipo, resto) = s.split(':', limit = 2).also { require(it.size == 2) { "exacto «$s» mal formado" } }
        val (n, d) = resto.split('/', limit = 2).also { require(it.size == 2) { "exacto «$s» mal formado" } }
        val num = n.toLong()
        val den = d.toLong()
        return when (tipo) {
            "r" -> requireNotNull(Exacto.racional(num, den)) { "racional inválido «$s»" }
            "p" -> requireNotNull(Exacto.multiploDePi(num, den)) { "múltiplo de π inválido «$s»" }
            else -> throw IllegalArgumentException("exacto «$s» de tipo desconocido")
        }
    }
}
