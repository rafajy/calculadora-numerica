package es.rafael.calcnumerica.nativa.datos

import es.rafael.calcnumerica.core.common.Nivel
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.expr.DefinicionGuardada
import es.rafael.calcnumerica.core.expr.Interprete
import es.rafael.calcnumerica.core.expr.ModoAngulo
import es.rafael.calcnumerica.core.notebook.Cuaderno
import es.rafael.calcnumerica.core.notebook.TipoCelda
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/** El contenido de un archivo de proyecto. */
class ProyectoExportado(
    val nombre: String,
    val modoAngulo: ModoAngulo,
    val definiciones: List<DefinicionGuardada>,
    val recientes: List<Reciente> = emptyList(),
    val cuaderno: List<CeldaGuardada> = emptyList(),
    /** El nivel de uso; `null` si el archivo no lo trae (es de antes de la fase 15A). */
    val nivel: Nivel? = null,
)

/** Un archivo de proyecto no válido; [message] está en español y se muestra tal cual. */
class ImportacionInvalida(mensaje: String) : Exception(mensaje)

/**
 * Exportar e importar un proyecto como JSON (SPEC §3). El formato lleva su nombre y su VERSIÓN (`formato`/`version`):
 * un archivo de una versión futura se rechaza con un mensaje claro en vez de leerse a medias.
 *
 * Importar es DEFENSIVO (el archivo viene de fuera): se rechaza un archivo demasiado grande, con JSON mal formado, con
 * nombres que no sean identificadores válidos (o reservados, o repetidos), con valores ilegibles, con expresiones que no se
 * puedan leer o con dependencias circulares. Un archivo rechazado no cambia nada.
 */
object ExportImportJson {
    const val FORMATO = "calculadora-numerica-proyecto"
    /**
     * 1: fases 2C a 12B; 2: añade el cuaderno (fase 13A). Un archivo de la versión 1 se sigue leyendo (sin cuaderno). El nivel de uso (fase 15A) es
     * un campo opcional de la versión 2: un archivo sin él se lee igual.
     */
    const val VERSION = 2

    /** Más grande que esto no es un proyecto razonable (los valores grandes, p. ej. matrices de 500×500, caben de sobra). */
    const val MAX_CARACTERES = 5_000_000
    const val MAX_DEFINICIONES = 10_000
    const val MAX_RECIENTES = 50
    const val MAX_CELDAS = Cuaderno.MAX_CELDAS
    private const val MAX_TEXTO = 20_000

    private val formateador = Json { prettyPrint = true }

    fun codificar(p: ProyectoExportado): String {
        val variables = p.definiciones.filter { it !is DefinicionGuardada.Funcion }.map { d ->
            buildJsonObject {
                put("nombre", d.nombre)
                when (d) {
                    is DefinicionGuardada.VariableFija -> {
                        put("tipo", "fija")
                        put("valor", Json.parseToJsonElement(CodecValor.codificar(d.valor)))
                    }
                    is DefinicionGuardada.VariableViva -> {
                        put("tipo", "viva")
                        put("fuente", d.fuente)
                    }
                    is DefinicionGuardada.Funcion -> Unit
                }
            }
        }
        val funciones = p.definiciones.filterIsInstance<DefinicionGuardada.Funcion>().map { f ->
            buildJsonObject {
                put("nombre", f.nombre)
                put("parametros", JsonArray(f.parametros.map { JsonPrimitive(it) }))
                put("cuerpo", f.cuerpo)
            }
        }
        val recientes = p.recientes.map { r ->
            buildJsonObject {
                put("valor", Json.parseToJsonElement(CodecValor.codificar(r.valor)))
                r.expresion?.let { put("expresion", it) }
                put("fijado", r.fijado)
            }
        }
        val raiz = buildJsonObject {
            put("formato", FORMATO)
            put("version", VERSION)
            put("nombre", p.nombre)
            put("modoAngulo", p.modoAngulo.name)
            p.nivel?.let { put("nivel", it.name) }
            put("variables", JsonArray(variables))
            put("funciones", JsonArray(funciones))
            put("recientes", JsonArray(recientes))
            put(
                "cuaderno",
                JsonArray(
                    p.cuaderno.map { c ->
                        buildJsonObject {
                            put("tipo", when (c.tipo) { TipoCelda.NOTA -> "nota"; TipoCelda.EXPRESION -> "expresion"; TipoCelda.GRAFICA -> "grafica"; TipoCelda.METODO -> "metodo" })
                            put("texto", c.texto)
                        }
                    },
                ),
            )
        }
        return formateador.encodeToString(JsonElement.serializer(), raiz)
    }

    /** Lee y VALIDA [texto]; lanza [ImportacionInvalida] con el motivo si no es un proyecto válido. */
    fun decodificar(texto: String): ProyectoExportado {
        if (texto.length > MAX_CARACTERES) {
            throw ImportacionInvalida("el archivo es demasiado grande (más de ${MAX_CARACTERES / 1_000_000} millones de caracteres)")
        }
        val raiz = try {
            Json.parseToJsonElement(texto).jsonObject
        } catch (e: Exception) {
            throw ImportacionInvalida("el archivo no es un JSON válido")
        }
        try {
            return leer(raiz)
        } catch (e: ImportacionInvalida) {
            throw e
        } catch (e: Exception) { // campos que faltan o de otro tipo
            throw ImportacionInvalida("el archivo no tiene el formato de un proyecto (${e.message ?: e::class.simpleName.orEmpty()})")
        }
    }

    private fun leer(raiz: JsonObject): ProyectoExportado {
        if (raiz["formato"]?.jsonPrimitive?.contentOrNull != FORMATO) throw ImportacionInvalida("el archivo no es un proyecto de esta calculadora")
        val version = raiz["version"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: throw ImportacionInvalida("falta la versión del formato")
        if (version > VERSION) throw ImportacionInvalida("el proyecto se creó con una versión más nueva de la aplicación (formato $version; esta entiende hasta el $VERSION)")
        if (version < 1) throw ImportacionInvalida("versión de formato no válida ($version)")
        val nombre = raiz["nombre"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty().ifEmpty { "Proyecto importado" }
        NombresProyecto.motivoInvalido(nombre)?.let { throw ImportacionInvalida(it) }
        val modo = if (raiz["modoAngulo"]?.jsonPrimitive?.contentOrNull == ModoAngulo.GRADOS.name) ModoAngulo.GRADOS else ModoAngulo.RADIANES
        val nivel = raiz["nivel"]?.jsonPrimitive?.contentOrNull?.let { n -> Nivel.entries.firstOrNull { it.name == n } }

        val variables = raiz["variables"]?.jsonArray ?: JsonArray(emptyList())
        val funciones = raiz["funciones"]?.jsonArray ?: JsonArray(emptyList())
        if (variables.size + funciones.size > MAX_DEFINICIONES) throw ImportacionInvalida("demasiadas definiciones (más de $MAX_DEFINICIONES)")
        val definiciones = ArrayList<DefinicionGuardada>()
        for (e in variables) {
            val o = e.jsonObject
            val n = nombreValido(o)
            definiciones.add(
                when (val tipo = o["tipo"]?.jsonPrimitive?.contentOrNull) {
                    "fija" -> DefinicionGuardada.VariableFija(
                        n,
                        try {
                            CodecValor.decodificar(o.getValue("valor").toString())
                        } catch (ex: IllegalArgumentException) {
                            throw ImportacionInvalida("el valor de «$n» no se puede leer (${ex.message})")
                        },
                    )
                    "viva" -> DefinicionGuardada.VariableViva(n, texto(o, "fuente", n))
                    else -> throw ImportacionInvalida("«$n» tiene un tipo desconocido («$tipo»)")
                },
            )
        }
        for (e in funciones) {
            val o = e.jsonObject
            val n = nombreValido(o)
            val parametros = o.getValue("parametros").jsonArray.map { it.jsonPrimitive.content }
            for (p in parametros) Contexto().motivoNombreGuardadoInvalido(p)?.let { throw ImportacionInvalida("la función «$n» tiene un parámetro no válido: $it") }
            if (parametros.toSet().size != parametros.size) throw ImportacionInvalida("la función «$n» repite parámetros")
            definiciones.add(DefinicionGuardada.Funcion(n, parametros, texto(o, "cuerpo", n)))
        }
        val repetidos = definiciones.groupBy { it.nombre }.filterValues { it.size > 1 }.keys
        if (repetidos.isNotEmpty()) throw ImportacionInvalida("nombres repetidos: ${repetidos.joinToString(", ")}")

        val recientes = (raiz["recientes"]?.jsonArray ?: JsonArray(emptyList())).take(MAX_RECIENTES).mapIndexed { k, e ->
            val o = e.jsonObject
            Reciente(
                id = (k + 1).toLong(),
                valor = try {
                    CodecValor.decodificar(o.getValue("valor").toString())
                } catch (ex: IllegalArgumentException) {
                    throw ImportacionInvalida("un resultado reciente no se puede leer (${ex.message})")
                },
                expresion = o["expresion"]?.jsonPrimitive?.contentOrNull?.take(MAX_TEXTO),
                fijado = o["fijado"]?.jsonPrimitive?.booleanOrNull ?: false,
            )
        }

        val celdas = raiz["cuaderno"]?.jsonArray ?: JsonArray(emptyList())
        if (celdas.size > MAX_CELDAS) throw ImportacionInvalida("el cuaderno tiene más de $MAX_CELDAS celdas")
        val cuaderno = celdas.map { e ->
            val o = e.jsonObject
            val tipo = when (val t = o["tipo"]?.jsonPrimitive?.contentOrNull) {
                "nota" -> TipoCelda.NOTA
                "expresion" -> TipoCelda.EXPRESION
                "grafica" -> TipoCelda.GRAFICA
                "metodo" -> TipoCelda.METODO
                else -> throw ImportacionInvalida("una celda del cuaderno tiene un tipo desconocido («$t»)")
            }
            val t = o["texto"]?.jsonPrimitive?.contentOrNull ?: throw ImportacionInvalida("una celda del cuaderno no tiene texto")
            if (t.length > MAX_TEXTO) throw ImportacionInvalida("una celda del cuaderno es demasiado larga")
            CeldaGuardada(tipo, t)
        }

        // las expresiones se leen de verdad y los ciclos se detectan: lo que no se pueda restaurar se rechaza
        val omitidas = Interprete().restaurar(definiciones)
        if (omitidas.isNotEmpty()) throw ImportacionInvalida("no se pueden leer o forman un ciclo: ${omitidas.joinToString(", ")}")
        return ProyectoExportado(nombre, modo, definiciones, recientes, cuaderno, nivel)
    }

    private fun nombreValido(o: JsonObject): String {
        val n = o["nombre"]?.jsonPrimitive?.contentOrNull ?: throw ImportacionInvalida("hay una definición sin nombre")
        // un nombre que después se hizo función del lenguaje (gamma, beta… en la 19D) se acepta: el archivo puede ser de antes
        Contexto().motivoNombreGuardadoInvalido(n)?.let { throw ImportacionInvalida("nombre no válido «$n»: $it") }
        return n
    }

    private fun texto(o: JsonObject, campo: String, nombre: String): String {
        val t = o[campo]?.jsonPrimitive?.contentOrNull ?: throw ImportacionInvalida("«$nombre» no tiene $campo")
        if (t.length > MAX_TEXTO) throw ImportacionInvalida("el texto de «$nombre» es demasiado largo")
        return t
    }
}
