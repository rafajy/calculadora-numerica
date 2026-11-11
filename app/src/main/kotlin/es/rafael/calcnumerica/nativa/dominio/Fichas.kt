package es.rafael.calcnumerica.nativa.dominio

import android.content.res.Resources
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.nativa.R
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlin.math.abs
import kotlin.math.max

/**
 * El ejemplo de una ficha: se calcula con el MISMO intérprete que el [modulo] (los [campos] son los del formulario, por el nombre del campo de
 * su `Entrada…`), y el resultado debe coincidir con [esperado] (los números de la salida [salida]: un escalar, las componentes de un vector,
 * una matriz o una tabla por filas, un complejo como re, im) con tolerancia relativa [tolerancia]. Sin [esperado] solo se exige que termine con éxito.
 */
class EjemploFicha(
    val modulo: String,
    val descripcion: String,
    val campos: Map<String, String>,
    val esperado: List<Double>?,
    val salida: Int = 0,
    val tolerancia: Double = 1e-8,
    /** En una tabla, qué columnas (desde 0) se comparan, fila a fila (`null`: todas). Así no se exige el residuo, que es ruido. */
    val columnas: List<Int>? = null,
)

/**
 * La ficha docente de un método (SPEC §15): la [idea] en dos frases, la [formula] (texto con notación matemática Unicode), las [hipotesis]
 * que necesita, su [convergencia] (orden, coste), [cuando] usarlo y cuándo no, la [referencia] bibliográfica, un [ejemplo] ejecutable y, si
 * el método itera, una [plantilla] del paso a paso con `{columna}` de su tabla de iteraciones.
 */
class Ficha(
    val metodo: MetodoId,
    val idea: String,
    val formula: String,
    val hipotesis: List<String>,
    val convergencia: String,
    val cuando: List<String>,
    val referencia: String,
    val ejemplo: EjemploFicha?,
    val plantilla: String?,
)

/** Las fichas de `res/raw/fichas.json` (una por [MetodoId]). Un archivo mal formado es un error de programación: lo detectan las pruebas. */
object Fichas {
    const val VERSION = 1

    fun leer(texto: String): List<Ficha> {
        val raiz = Json.parseToJsonElement(texto) as JsonObject
        require((raiz["version"] as? JsonPrimitive)?.intOrNull == VERSION) { "versión de fichas no admitida" }
        return (raiz["fichas"] as JsonArray).map { e -> ficha(e as JsonObject) }
    }

    private fun JsonObject.texto(clave: String): String? = (this[clave] as? JsonPrimitive)?.contentOrNull
    private fun JsonObject.obligatorio(clave: String, de: String): String = requireNotNull(texto(clave)) { "a la ficha $de le falta «$clave»" }
    private fun JsonObject.lista(clave: String): List<String> = (this[clave] as? JsonArray)?.map { (it as JsonPrimitive).content }.orEmpty()

    private fun ficha(o: JsonObject): Ficha {
        val nombre = requireNotNull(o.texto("metodo")) { "ficha sin «metodo»" }
        val metodo = MetodoId.entries.firstOrNull { it.name == nombre } ?: throw IllegalArgumentException("método desconocido: $nombre")
        val ejemplo = (o["ejemplo"] as? JsonObject)?.let { e ->
            EjemploFicha(
                modulo = e.obligatorio("modulo", nombre),
                descripcion = e.obligatorio("descripcion", nombre),
                campos = (e["campos"] as? JsonObject)?.mapValues { (it.value as JsonPrimitive).content }.orEmpty(),
                esperado = (e["esperado"] as? JsonArray)?.map { requireNotNull((it as JsonPrimitive).doubleOrNull) { "esperado no numérico en $nombre" } },
                salida = (e["salida"] as? JsonPrimitive)?.intOrNull ?: 0,
                tolerancia = (e["tolerancia"] as? JsonPrimitive)?.doubleOrNull ?: 1e-8,
                columnas = (e["columnas"] as? JsonArray)?.map { requireNotNull((it as JsonPrimitive).intOrNull) { "columna no entera en $nombre" } },
            )
        }
        return Ficha(
            metodo, o.obligatorio("idea", nombre), o.obligatorio("formula", nombre), o.lista("hipotesis"), o.obligatorio("convergencia", nombre),
            o.lista("cuando"), o.obligatorio("referencia", nombre), ejemplo, o.texto("paso"),
        )
    }

    /** Lee las fichas de los recursos (una vez por llamada: quien las use las guarda). */
    fun cargar(res: Resources): Map<MetodoId, Ficha> =
        res.openRawResource(R.raw.fichas).bufferedReader(Charsets.UTF_8).use { leer(it.readText()) }.associateBy { it.metodo }

    /** Los números de un valor en el orden en que se declaran en [EjemploFicha.esperado] (`null` si el valor no es numérico). */
    fun numeros(v: Valor, columnas: List<Int>? = null): List<Double>? = when (v) {
        is Valor.Escalar -> listOf(v.valor)
        is Valor.Complejo -> listOf(v.re, v.im)
        is Valor.Vector -> List(v.tamano) { v[it] }
        is Valor.Matriz -> List(v.filas * v.columnas) { v[it / v.columnas, it % v.columnas] }
        is Valor.VectorComplejo -> List(2 * v.tamano) { if (it % 2 == 0) v.re(it / 2) else v.im(it / 2) }
        is Valor.Tabla -> {
            val cols = columnas ?: v.columnas.indices.toList()
            if (cols.any { it !in v.columnas.indices }) null else List(v.numFilas * cols.size) { v[it / cols.size, cols[it % cols.size]] }
        }
        else -> null
    }

    /** ¿Coinciden [obtenido] y [esperado] componente a componente, con error relativo ≤ [tol] (absoluto por debajo de 1)? */
    fun coincide(obtenido: List<Double>, esperado: List<Double>, tol: Double): Boolean =
        obtenido.size == esperado.size && obtenido.indices.all { abs(obtenido[it] - esperado[it]) <= tol * max(1.0, abs(esperado[it])) }
}
