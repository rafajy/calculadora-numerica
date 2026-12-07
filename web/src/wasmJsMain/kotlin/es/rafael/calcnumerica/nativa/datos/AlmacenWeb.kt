package es.rafael.calcnumerica.nativa.datos

import es.rafael.calcnumerica.core.common.Nivel
import es.rafael.calcnumerica.core.expr.DefinicionGuardada
import es.rafael.calcnumerica.core.expr.ModoAngulo
import es.rafael.calcnumerica.core.notebook.TipoCelda
import es.rafael.calcnumerica.nativa.web.Navegador
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.longOrNull

/**
 * Los datos de la sesión en la web (lo que en Android guarda Room): proyectos, ajustes, variables y funciones, recientes, cuaderno y progreso
 * de las prácticas, en el almacenamiento del navegador (localStorage, clave [CLAVE]) como un documento JSON que se reescribe tras cada
 * cambio y se lee al abrir la página. Los valores van con [CodecValor], el mismo formato que en la base de datos de Android. Si el navegador
 * no deja guardar (modo privado, sin espacio), la app sigue funcionando con los datos en memoria.
 */
class AlmacenWeb(private val clave: String = CLAVE) : AlmacenSesion {
    private val definiciones = HashMap<Long, List<DefinicionGuardada>>()
    private val recientes = HashMap<Long, List<Reciente>>()
    private val cuadernos = HashMap<Long, List<CeldaGuardada>>()
    private val progreso = LinkedHashMap<Pair<Long, String>, MutableMap<Pair<Int, Int>, FilaProgreso>>()
    private val listaProyectos = ArrayList<Proyecto>()
    private val ajustes = LinkedHashMap<String, String>()
    private var activo: Long? = null
    private var siguienteId = 1L

    init {
        if (!leer()) reiniciar()
    }

    private fun reiniciar() {
        definiciones.clear()
        recientes.clear()
        cuadernos.clear()
        progreso.clear()
        ajustes.clear()
        listaProyectos.clear()
        siguienteId = 1L
        listaProyectos.add(Proyecto(siguienteId++, AppDatabase.NOMBRE_PROYECTO_INICIAL))
        activo = listaProyectos[0].id
    }

    override suspend fun proyectos(): List<Proyecto> = listaProyectos.toList()
    override suspend fun proyectoActivo(): Long? = activo

    override suspend fun establecerProyectoActivo(id: Long) {
        activo = id
        guardar()
    }

    override suspend fun crearProyecto(nombre: String, modoAngulo: ModoAngulo, nivel: Nivel): Proyecto =
        Proyecto(siguienteId++, nombre, modoAngulo, nivel).also {
            listaProyectos.add(it)
            guardar()
        }

    private fun cambiarProyecto(id: Long, f: (Proyecto) -> Proyecto) {
        for (i in listaProyectos.indices) if (listaProyectos[i].id == id) listaProyectos[i] = f(listaProyectos[i])
        guardar()
    }

    override suspend fun renombrarProyecto(id: Long, nombre: String) = cambiarProyecto(id) { it.copy(nombre = nombre) }
    override suspend fun guardarModoAngulo(id: Long, modo: ModoAngulo) = cambiarProyecto(id) { it.copy(modoAngulo = modo) }
    override suspend fun guardarNivel(id: Long, nivel: Nivel) = cambiarProyecto(id) { it.copy(nivel = nivel) }

    override suspend fun leerAjustes(): Map<String, String> = ajustes.toMap()

    override suspend fun guardarAjustes(ajustes: Map<String, String>) {
        this.ajustes.putAll(ajustes)
        guardar()
    }

    override suspend fun borrarProyecto(id: Long) {
        listaProyectos.removeAll { it.id == id }
        definiciones.remove(id)
        recientes.remove(id)
        cuadernos.remove(id)
        progreso.keys.removeAll { it.first == id }
        guardar()
    }

    override suspend fun cargarDefiniciones(proyecto: Long) = definiciones[proyecto].orEmpty()

    override suspend fun guardarDefiniciones(proyecto: Long, definiciones: List<DefinicionGuardada>) {
        this.definiciones[proyecto] = definiciones
        guardar()
    }

    override suspend fun cargarRecientes(proyecto: Long) = recientes[proyecto].orEmpty()

    override suspend fun guardarRecientes(proyecto: Long, recientes: List<Reciente>) {
        this.recientes[proyecto] = recientes
        guardar()
    }

    override suspend fun cargarCuaderno(proyecto: Long) = cuadernos[proyecto].orEmpty()

    override suspend fun guardarCuaderno(proyecto: Long, celdas: List<CeldaGuardada>) {
        cuadernos[proyecto] = celdas
        guardar()
    }

    override suspend fun cargarProgreso(proyecto: Long, clave: String) =
        progreso[proyecto to clave]?.values?.sortedWith(compareBy({ it.ejercicio }, { it.pregunta })).orEmpty()

    override suspend fun guardarProgreso(proyecto: Long, clave: String, fila: FilaProgreso) {
        progreso.getOrPut(proyecto to clave) { LinkedHashMap() }[fila.ejercicio to fila.pregunta] = fila
        guardar()
    }

    override suspend fun borrarProgreso(proyecto: Long, clave: String) {
        progreso.remove(proyecto to clave)
        guardar()
    }

    override suspend fun progresoDelProyecto(proyecto: Long): Map<String, List<FilaProgreso>> =
        progreso.filterKeys { it.first == proyecto }.map { (k, v) -> k.second to v.values.toList() }.toMap()

    override suspend fun borrarTodo() {
        reiniciar()
        guardar()
    }

    // ---------- el documento JSON ----------

    private fun texto(s: String?) = JsonPrimitive(s)

    private fun definicion(d: DefinicionGuardada): JsonElement = when (d) {
        is DefinicionGuardada.VariableFija -> JsonObject(mapOf("t" to texto("fija"), "n" to texto(d.nombre), "v" to texto(CodecValor.codificar(d.valor))))
        is DefinicionGuardada.VariableViva -> JsonObject(mapOf("t" to texto("viva"), "n" to texto(d.nombre), "f" to texto(d.fuente)))
        is DefinicionGuardada.Funcion -> JsonObject(mapOf("t" to texto("funcion"), "n" to texto(d.nombre), "p" to JsonArray(d.parametros.map { texto(it) }), "c" to texto(d.cuerpo)))
    }

    private fun fila(f: FilaProgreso): JsonElement = JsonObject(
        mapOf(
            "e" to JsonPrimitive(f.ejercicio), "q" to JsonPrimitive(f.pregunta), "r" to texto(f.respuesta), "ok" to JsonPrimitive(f.correcta),
            "i" to JsonPrimitive(f.intentos), "pi" to JsonPrimitive(f.pistas), "s" to JsonPrimitive(f.solucionVista), "m" to JsonPrimitive(f.momento),
        ),
    )

    /** El estado entero como documento JSON. */
    internal fun documento(): String {
        val doc = JsonObject(
            mapOf(
                "version" to JsonPrimitive(1),
                "siguienteId" to JsonPrimitive(siguienteId),
                "activo" to JsonPrimitive(activo),
                "proyectos" to JsonArray(listaProyectos.map { JsonObject(mapOf("id" to JsonPrimitive(it.id), "nombre" to texto(it.nombre), "angulo" to texto(it.modoAngulo.name), "nivel" to texto(it.nivel.name))) }),
                "ajustes" to JsonObject(ajustes.mapValues { texto(it.value) }),
                "definiciones" to JsonObject(definiciones.map { (p, l) -> p.toString() to JsonArray(l.map { definicion(it) }) }.toMap()),
                "recientes" to JsonObject(recientes.map { (p, l) -> p.toString() to JsonArray(l.map { JsonObject(mapOf("id" to JsonPrimitive(it.id), "v" to texto(CodecValor.codificar(it.valor)), "x" to texto(it.expresion), "f" to JsonPrimitive(it.fijado))) }) }.toMap()),
                "cuadernos" to JsonObject(cuadernos.map { (p, l) -> p.toString() to JsonArray(l.map { JsonObject(mapOf("t" to texto(it.tipo.name), "x" to texto(it.texto))) }) }.toMap()),
                "progreso" to JsonArray(progreso.map { (k, v) -> JsonObject(mapOf("p" to JsonPrimitive(k.first), "c" to texto(k.second), "filas" to JsonArray(v.values.map { fila(it) }))) }),
            ),
        )
        return doc.toString()
    }

    private fun guardar() {
        runCatching { Navegador.Almacen.escribir(clave, documento()) }
    }

    /** Lee el documento guardado; `false` si no hay o no se puede leer (entonces se empieza de cero). */
    private fun leer(): Boolean {
        val t = runCatching { Navegador.Almacen.leer(clave) }.getOrNull() ?: return false
        return runCatching {
            val d = Json.parseToJsonElement(t).jsonObject
            val proyectos = d.getValue("proyectos").jsonArray.map { p ->
                val o = p.jsonObject
                Proyecto(o.getValue("id").jsonPrimitive.long, o.getValue("nombre").jsonPrimitive.content, ModoAngulo.valueOf(o.getValue("angulo").jsonPrimitive.content), Nivel.valueOf(o.getValue("nivel").jsonPrimitive.content))
            }
            check(proyectos.isNotEmpty())
            listaProyectos.clear()
            listaProyectos.addAll(proyectos)
            siguienteId = d.getValue("siguienteId").jsonPrimitive.long
            activo = d["activo"]?.jsonPrimitive?.longOrNull
            ajustes.clear()
            d.getValue("ajustes").jsonObject.forEach { (k, v) -> ajustes[k] = v.jsonPrimitive.content }
            definiciones.clear()
            d.getValue("definiciones").jsonObject.forEach { (p, l) ->
                definiciones[p.toLong()] = l.jsonArray.map { e ->
                    val o = e.jsonObject
                    val nombre = o.getValue("n").jsonPrimitive.content
                    when (o.getValue("t").jsonPrimitive.content) {
                        "fija" -> DefinicionGuardada.VariableFija(nombre, CodecValor.decodificar(o.getValue("v").jsonPrimitive.content))
                        "viva" -> DefinicionGuardada.VariableViva(nombre, o.getValue("f").jsonPrimitive.content)
                        else -> DefinicionGuardada.Funcion(nombre, o.getValue("p").jsonArray.map { it.jsonPrimitive.content }, o.getValue("c").jsonPrimitive.content)
                    }
                }
            }
            recientes.clear()
            d.getValue("recientes").jsonObject.forEach { (p, l) ->
                recientes[p.toLong()] = l.jsonArray.map { e ->
                    val o = e.jsonObject
                    val x = o.getValue("x").jsonPrimitive
                    Reciente(o.getValue("id").jsonPrimitive.long, CodecValor.decodificar(o.getValue("v").jsonPrimitive.content), if (x.isString) x.content else null, o.getValue("f").jsonPrimitive.boolean)
                }
            }
            cuadernos.clear()
            d.getValue("cuadernos").jsonObject.forEach { (p, l) ->
                cuadernos[p.toLong()] = l.jsonArray.map { e -> CeldaGuardada(TipoCelda.valueOf(e.jsonObject.getValue("t").jsonPrimitive.content), e.jsonObject.getValue("x").jsonPrimitive.content) }
            }
            progreso.clear()
            d.getValue("progreso").jsonArray.forEach { e ->
                val o = e.jsonObject
                val m = LinkedHashMap<Pair<Int, Int>, FilaProgreso>()
                o.getValue("filas").jsonArray.forEach { f ->
                    val q = f.jsonObject
                    val fila = FilaProgreso(
                        q.getValue("e").jsonPrimitive.int, q.getValue("q").jsonPrimitive.int, q.getValue("r").jsonPrimitive.content, q.getValue("ok").jsonPrimitive.boolean,
                        q.getValue("i").jsonPrimitive.int, q.getValue("pi").jsonPrimitive.int, q.getValue("s").jsonPrimitive.boolean, q.getValue("m").jsonPrimitive.long,
                    )
                    m[fila.ejercicio to fila.pregunta] = fila
                }
                progreso[o.getValue("p").jsonPrimitive.long to o.getValue("c").jsonPrimitive.content] = m
            }
            true
        }.getOrDefault(false)
    }

    companion object {
        const val CLAVE = "calculadora/datos"
    }
}
