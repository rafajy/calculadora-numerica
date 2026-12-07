package es.rafael.calcnumerica.nativa.sesion

import es.rafael.calcnumerica.nativa.plataforma.DespachadorES
import es.rafael.calcnumerica.nativa.datos.FilaProgreso
import es.rafael.calcnumerica.nativa.datos.AjustesApp
import es.rafael.calcnumerica.nativa.dominio.FormatoActual
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.Nivel
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.DefinicionGuardada
import es.rafael.calcnumerica.core.expr.Fusion
import es.rafael.calcnumerica.core.expr.Interprete
import es.rafael.calcnumerica.core.expr.ModoAngulo
import es.rafael.calcnumerica.nativa.datos.AlmacenEnMemoria
import es.rafael.calcnumerica.nativa.datos.AlmacenSesion
import es.rafael.calcnumerica.nativa.datos.CeldaGuardada
import es.rafael.calcnumerica.nativa.datos.CopiaRecuperacion
import es.rafael.calcnumerica.nativa.datos.ExportImportJson
import es.rafael.calcnumerica.nativa.datos.ImportacionInvalida
import es.rafael.calcnumerica.nativa.datos.InfoCopia
import es.rafael.calcnumerica.nativa.datos.Proyecto
import es.rafael.calcnumerica.nativa.datos.ProyectoRepositorio
import es.rafael.calcnumerica.nativa.datos.ResultadoFusion
import es.rafael.calcnumerica.nativa.datos.PoliticaRecientes
import es.rafael.calcnumerica.nativa.datos.Reciente
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Una variable tal como la ve la interfaz: [fuente] es su expresión si es viva, `null` si guarda un valor fijo. */
data class VariableVista(val nombre: String, val fuente: String?, val valor: Valor?)

data class FuncionVista(val nombre: String, val parametros: List<String>, val cuerpo: String) {
    val descripcion: String get() = "$nombre(${parametros.joinToString(", ")}) = $cuerpo"
}

/**
 * Lo que el editor de funciones pide al módulo Gráficos con «Gráfica»: la [expresion] a dibujar (`f(x)`, `g(x, a)`) y si es una función de dos
 * variables [contorno] (`h(x, y)`, que se dibuja como curvas de nivel). [deslizadores] son los parámetros que llevan deslizador aunque exista una
 * variable con su nombre.
 *
 * Fase 19C: la tabla de valores pide además [otras] curvas cartesianas y el [intervalo] de x que se ve al ajustar.
 */
data class SolicitudGrafica(
    val expresion: String,
    val contorno: Boolean = false,
    val deslizadores: List<String> = emptyList(),
    val otras: List<String> = emptyList(),
    val intervalo: Pair<Double, Double>? = null,
) {
    companion object {
        /** La solicitud para la función [f]: 1 parámetro → `f(x)`; (x, y) → contorno; si no, `f(x, a, b…)` con los demás como deslizadores. */
        fun de(f: FuncionVista): SolicitudGrafica {
            val p = f.parametros
            return when {
                p.size == 2 && p[0] == "x" && p[1] == "y" -> SolicitudGrafica("${f.nombre}(x, y)", contorno = true)
                p.isEmpty() -> SolicitudGrafica(f.nombre + "()")
                else -> SolicitudGrafica("${f.nombre}(${(listOf("x") + p.drop(1)).joinToString(", ")})", deslizadores = p.drop(1))
            }
        }
    }
}

data class Definiciones(val variables: List<VariableVista> = emptyList(), val funciones: List<FuncionVista> = emptyList())

/** El resultado de duplicar: el nombre nuevo y, si falló, el error. */
data class Duplicado(val nombre: String, val error: ErrorNumerico?)

/**
 * La sesión de cálculo de la app: UN intérprete (variables, funciones, `Ans`, `e1…`) compartido por la calculadora, el
 * gestor de variables y funciones y los demás módulos, más su persistencia por PROYECTO (SPEC §3): cada proyecto tiene sus
 * variables, funciones, recientes y unidad de ángulo, aislados de los demás; solo uno está activo. Las definiciones y los
 * recientes sobreviven a cerrar la app (las variables vivas se guardan como expresión, las fijas con todos sus bits).
 * `Ans` y `e1, e2…` NO persisten y se vacían al cambiar de proyecto.
 *
 * Cada operación que cambia definiciones termina en [sincronizar], que publica el estado nuevo y lo guarda solo si
 * cambió algo. Hasta que termina [cargar], quien necesite las definiciones espera en [esperarCarga].
 */
class SesionCalculo(
    val interprete: Interprete = Interprete(),
    private val almacen: AlmacenSesion = AlmacenEnMemoria(),
    /** `true` si quien la crea va a llamar a [cargar]: hasta entonces [esperarCarga] espera. Si no, ya está lista. */
    esperaCarga: Boolean = false,
    /** Dónde se guardan las copias de recuperación (`null`: no se hacen). */
    val copias: CopiaRecuperacion? = null,
) {
    private val repositorio = ProyectoRepositorio(almacen)

    /** Fase 19B: el valor exacto escrito en cada módulo para compararlo con su resultado. */
    val valoresExactos = ValoresExactos { interprete.evaluar(it) }

    private val _definiciones = MutableStateFlow(Definiciones())
    val definiciones: StateFlow<Definiciones> = _definiciones

    private val _recientes = MutableStateFlow<List<Reciente>>(emptyList())

    /** Los recientes en el orden en que se muestran: fijados primero. */
    val recientes: StateFlow<List<Reciente>> = _recientes

    private val _proyectoActivo = MutableStateFlow(Proyecto(0L, ""))

    /** El proyecto abierto (su unidad de ángulo incluida). Cambia cuando se abre otro proyecto. */
    val proyectoActivo: StateFlow<Proyecto> = _proyectoActivo

    private val _proyectos = MutableStateFlow<List<Proyecto>>(emptyList())
    val proyectos: StateFlow<List<Proyecto>> = _proyectos

    private val _cuaderno = MutableStateFlow<List<CeldaGuardada>>(emptyList())

    /** El cuaderno del proyecto abierto (lo guardado). */
    val cuaderno: StateFlow<List<CeldaGuardada>> = _cuaderno

    private val _ajustes = MutableStateFlow(AjustesApp())

    /** Los ajustes de la aplicación (tema, escala, límites, teclado): son de la app, no de un proyecto. */
    val ajustes: StateFlow<AjustesApp> = _ajustes

    /** Publica los ajustes; el formato de los números se aplica a toda la app al momento (fase 17A). */
    private fun publicarAjustes(a: AjustesApp) {
        _ajustes.value = a
        FormatoActual.formato = a.formato
    }

    /** Los límites que aplica cada cálculo de los módulos (Ajustes; PLAN, decisión 5). */
    val limites: Limites get() = _ajustes.value.limites

    private val _insercion = MutableStateFlow<String?>(null)

    /** Texto que otra pantalla (variables, recientes…) pide insertar en el editor de la calculadora. */
    val insercionPendiente: StateFlow<String?> = _insercion

    private val cerrojo = Mutex()
    private val cargada = CompletableDeferred<Unit>().also { if (!esperaCarga) it.complete(Unit) }
    private var ultimoGuardado: List<DefinicionGuardada>? = null
    private var recientesBase: List<Reciente> = emptyList()
    private var siguienteId = 1L
    private var idActivo = 0L

    suspend fun esperarCarga() = cargada.await()

    /** Carga lo guardado: el proyecto activo en el intérprete. Una definición ilegible se omite. */
    suspend fun cargar() {
        try {
            cerrojo.withLock {
                var lista = almacen.proyectos()
                if (lista.isEmpty()) lista = listOf(almacen.crearProyecto(es.rafael.calcnumerica.nativa.datos.AppDatabase.NOMBRE_PROYECTO_INICIAL, ModoAngulo.RADIANES))
                val activo = lista.firstOrNull { it.id == almacen.proyectoActivo() } ?: lista.first()
                almacen.establecerProyectoActivo(activo.id)
                abrir(activo, lista)
                publicarAjustes(AjustesApp.desde(almacen.leerAjustes()))
            }
            publicar()
        } finally {
            cargada.complete(Unit)
        }
    }

    /** Pone [p] como proyecto abierto: vacía el intérprete y carga sus definiciones, recientes y unidad de ángulo. Con el cerrojo tomado. */
    private suspend fun abrir(p: Proyecto, lista: List<Proyecto>) {
        interprete.contexto.vaciar()
        interprete.contexto.modoAngulo = p.modoAngulo
        interprete.restaurar(almacen.cargarDefiniciones(p.id))
        recientesBase = almacen.cargarRecientes(p.id)
        _cuaderno.value = almacen.cargarCuaderno(p.id)
        cargarProgramas(p.id)
        cargarCatalogo(p.id)
        cargarHistoriales(p.id)
        siguienteId = (recientesBase.maxOfOrNull { it.id } ?: 0L) + 1
        ultimoGuardado = interprete.contexto.exportarDefiniciones()
        idActivo = p.id
        _proyectoActivo.value = p
        _proyectos.value = lista
        _recientes.value = PoliticaRecientes.paraMostrar(recientesBase)
    }

    // ---------- definiciones ----------

    private fun publicar() {
        val c = interprete.contexto
        val definiciones = c.exportarDefiniciones()
        _definiciones.value = Definiciones(
            variables = definiciones.filter { it !is DefinicionGuardada.Funcion }.map {
                when (it) {
                    is DefinicionGuardada.VariableFija -> VariableVista(it.nombre, null, it.valor)
                    is DefinicionGuardada.VariableViva -> VariableVista(it.nombre, it.fuente, interprete.valorDe(it.nombre))
                    is DefinicionGuardada.Funcion -> error("filtrada")
                }
            },
            funciones = definiciones.filterIsInstance<DefinicionGuardada.Funcion>().map { FuncionVista(it.nombre, it.parametros, it.cuerpo) },
        )
    }

    private suspend fun guardarDefinicionesSiCambiaron() {
        val actuales = interprete.contexto.exportarDefiniciones()
        if (actuales != ultimoGuardado) {
            almacen.guardarDefiniciones(idActivo, actuales)
            ultimoGuardado = actuales
        }
    }

    /** Publica las definiciones actuales y las guarda si cambiaron. Llamar tras cualquier cambio. */
    suspend fun sincronizar() {
        cerrojo.withLock { guardarDefinicionesSiCambiaron() }
        publicar()
    }

    /** «Guardar en variable»: guarda [valor] a precisión completa con el nombre [nombre]. */
    suspend fun guardarComoVariable(nombre: String, valor: Valor): ErrorNumerico? {
        val error = interprete.contexto.definirConstante(nombre.trim(), valor)
        sincronizar()
        return error
    }

    /** Crea o redefine con texto (`a = 3`, `f(x) = x^2`); no toca `Ans` ni `e1…`. */
    suspend fun definir(texto: String): ErrorNumerico? {
        val error = interprete.definir(texto)
        sincronizar()
        return error
    }

    suspend fun eliminar(nombre: String): ErrorNumerico? {
        val error = interprete.contexto.eliminar(nombre)
        sincronizar()
        return error
    }

    /** Un nombre libre que empieza por [base]: `r`, `r_2`, `r_3`… */
    fun nombreLibre(base: String): String {
        val c = interprete.contexto
        if (!c.esDefinidoPublico(base)) return base
        var k = 2
        while (c.esDefinidoPublico("${base}_$k")) k++
        return "${base}_$k"
    }

    /** Crea una copia de [nombre] con un nombre nuevo (`nombre_2`…). */
    suspend fun duplicar(nombre: String): Duplicado {
        val original = interprete.contexto.exportarDefiniciones().firstOrNull { it.nombre == nombre }
            ?: return Duplicado(nombre, ErrorNumerico.NombreNoDefinido(0, nombre, null))
        val nuevo = nombreLibre(nombre)
        val error = when (original) {
            is DefinicionGuardada.VariableFija -> interprete.contexto.definirConstante(nuevo, original.valor)
            is DefinicionGuardada.VariableViva -> interprete.definir("$nuevo=${original.fuente}")
            is DefinicionGuardada.Funcion -> interprete.definir("$nuevo(${original.parametros.joinToString(",")})=${original.cuerpo}")
        }
        sincronizar()
        return Duplicado(nuevo, error)
    }

    // ---------- recientes ----------

    /** Anota [valor] (obtenido con [expresion]) en el panel de recientes del proyecto activo, según [PoliticaRecientes]. */
    suspend fun registrarReciente(valor: Valor, expresion: String?) {
        cerrojo.withLock {
            val nuevo = Reciente(siguienteId, valor, expresion, fijado = false)
            val lista = PoliticaRecientes.anadir(recientesBase, nuevo)
            if (lista !== recientesBase) siguienteId++
            guardarRecientes(lista)
        }
    }

    suspend fun fijarReciente(id: Long, fijado: Boolean) {
        cerrojo.withLock { guardarRecientes(recientesBase.map { if (it.id == id) it.copy(fijado = fijado) else it }) }
    }

    suspend fun quitarReciente(id: Long) {
        cerrojo.withLock { guardarRecientes(recientesBase.filter { it.id != id }) }
    }

    private suspend fun guardarRecientes(lista: List<Reciente>) {
        recientesBase = lista
        _recientes.value = PoliticaRecientes.paraMostrar(lista)
        almacen.guardarRecientes(idActivo, lista)
    }

    // ---------- inserción en el editor ----------

    fun pedirInsercion(texto: String) {
        _insercion.value = texto
    }

    fun consumirInsercion() = _insercion.update { null }

    // ---------- fase 28G: «Abrir en…» ----------

    private val aperturas = java.util.concurrent.ConcurrentHashMap<DestinoApertura, Apertura>()

    /** Deja [apertura] para que la recoja el módulo [destino] al abrirse (sustituye a una anterior sin recoger). */
    fun pedirApertura(destino: DestinoApertura, apertura: Apertura) {
        aperturas[destino] = apertura
    }

    /** Lo que otro módulo dejó para [destino], o `null`; se recoge una sola vez. */
    fun tomarApertura(destino: DestinoApertura): Apertura? = aperturas.remove(destino)

    // ---------- fase 28H: accesos directos ----------

    private val _rutaPendiente = MutableStateFlow<String?>(null)

    /** La pantalla que pidió un acceso directo de Android (la navegación la abre y la consume). */
    val rutaPendiente: StateFlow<String?> = _rutaPendiente

    fun pedirRuta(ruta: String) {
        _rutaPendiente.value = ruta
    }

    fun consumirRuta() = _rutaPendiente.update { null }

    private val _recientesPedidos = MutableStateFlow(false)

    /** Fase 20A: «Resultados recientes» del menú ⋮ de cualquier pantalla; la calculadora abre su panel y lo consume. */
    val recientesPedidos: StateFlow<Boolean> = _recientesPedidos

    fun pedirRecientes() {
        _recientesPedidos.value = true
    }

    fun consumirRecientes() {
        _recientesPedidos.value = false
    }

    private val _grafica = MutableStateFlow<SolicitudGrafica?>(null)

    /** La función que el usuario quiere dibujar desde el editor de funciones; el módulo Gráficos la toma con [tomarSolicitudGrafica]. */
    val graficaPendiente: StateFlow<SolicitudGrafica?> = _grafica

    fun pedirGrafica(solicitud: SolicitudGrafica) {
        _grafica.value = solicitud
    }

    /** Devuelve la solicitud pendiente (si hay) y la borra. */
    fun tomarSolicitudGrafica(): SolicitudGrafica? {
        val s = _grafica.value
        _grafica.value = null
        return s
    }

    // ---------- unidad de ángulo (por proyecto) ----------

    /** Radianes o grados para el proyecto activo; se guarda con el proyecto. */
    suspend fun cambiarModoAngulo(modo: ModoAngulo) {
        interprete.contexto.modoAngulo = modo
        cerrojo.withLock { almacen.guardarModoAngulo(idActivo, modo) }
        _proyectoActivo.update { it.copy(modoAngulo = modo) }
        _proyectos.update { lista -> lista.map { if (it.id == idActivo) it.copy(modoAngulo = modo) else it } }
    }

    // ---------- nivel de uso (por proyecto) y ajustes de la app ----------

    /** Cambia el nivel de uso del proyecto abierto (SPEC §2: reversible). Solo cambia lo que se ofrece: no borra nada. */
    suspend fun cambiarNivel(nivel: Nivel) {
        cerrojo.withLock { almacen.guardarNivel(idActivo, nivel) }
        _proyectoActivo.update { it.copy(nivel = nivel) }
        _proyectos.update { lista -> lista.map { if (it.id == idActivo) it.copy(nivel = nivel) else it } }
    }

    /** Cambia los ajustes de la aplicación con [cambio] y los guarda. */
    suspend fun cambiarAjustes(cambio: (AjustesApp) -> AjustesApp) {
        cerrojo.withLock {
            val nuevos = cambio(_ajustes.value)
            if (nuevos != _ajustes.value) {
                almacen.guardarAjustes(nuevos.aClaves())
                publicarAjustes(nuevos)
            }
        }
    }

    // ---------- proyectos ----------

    private suspend fun refrescarProyectos() {
        val lista = almacen.proyectos()
        _proyectos.value = lista
        lista.firstOrNull { it.id == idActivo }?.let { _proyectoActivo.value = it }
    }

    /** Abre el proyecto [id]: guarda el actual, vacía el intérprete (también `Ans` y `e1…`) y carga el otro. */
    suspend fun cambiarProyecto(id: Long) {
        if (id == idActivo) return
        sincronizar()
        cerrojo.withLock {
            val lista = almacen.proyectos()
            val p = lista.firstOrNull { it.id == id } ?: return
            almacen.establecerProyectoActivo(id)
            abrir(p, lista)
        }
        publicar()
    }

    /**
     * Crea un proyecto vacío, con el nivel de uso del proyecto abierto; con [activar] se abre. Un nombre no válido lanza [IllegalArgumentException]
     * con el motivo.
     */
    suspend fun crearProyecto(nombre: String, activar: Boolean = true): Proyecto {
        val p = repositorio.crear(nombre, nivel = _proyectoActivo.value.nivel)
        refrescarProyectos()
        if (activar) cambiarProyecto(p.id)
        return p
    }

    suspend fun duplicarProyecto(id: Long): Proyecto {
        sincronizar()
        val p = repositorio.duplicar(id)
        refrescarProyectos()
        return p
    }

    /** Cambia el nombre; un nombre no válido o repetido lanza [IllegalArgumentException] con el motivo. */
    suspend fun renombrarProyecto(id: Long, nombre: String) {
        repositorio.renombrar(id, nombre)
        refrescarProyectos()
    }

    /** Borra el proyecto [id] y todo lo suyo (si es el abierto, se abre otro antes). `false` si es el único. */
    suspend fun borrarProyecto(id: Long): Boolean {
        val lista = almacen.proyectos()
        if (lista.size <= 1) return false
        if (id == idActivo) cambiarProyecto(lista.first { it.id != id }.id)
        val borrado = repositorio.borrar(id)
        refrescarProyectos()
        return borrado
    }

    /** El proyecto [id] como texto JSON (lo último guardado). */
    suspend fun exportarProyecto(id: Long): String {
        sincronizar()
        return repositorio.exportar(id)
    }

    /** Crea un proyecto nuevo con el contenido de [texto]. Lanza [ImportacionInvalida] (sin cambiar nada) si no es válido. */
    suspend fun importarComoNuevo(texto: String, activar: Boolean = false): Proyecto {
        sincronizar()
        val p = repositorio.importarComoNuevo(texto, _proyectoActivo.value.nivel)
        refrescarProyectos()
        if (activar) cambiarProyecto(p.id)
        return p
    }

    /**
     * Fusiona el proyecto de [texto] en el ABIERTO sin sobrescribir nada: lo que choca de nombre se renombra (`a` → `a_2`) y
     * sus referencias con él; las celdas de su cuaderno se añaden al final del abierto. Lanza [ImportacionInvalida] (sin
     * cambiar nada) si no es válido.
     */
    suspend fun fusionarEnActivo(texto: String): ResultadoFusion {
        sincronizar()
        val importado = ExportImportJson.decodificar(texto)
        val cuaderno = _cuaderno.value
        if (cuaderno.size + importado.cuaderno.size > ExportImportJson.MAX_CELDAS) {
            throw ImportacionInvalida("el cuaderno juntado tendría más de ${ExportImportJson.MAX_CELDAS} celdas (hay ${cuaderno.size} y se importan ${importado.cuaderno.size})")
        }
        val fusion = Fusion.fusionar(interprete.contexto.exportarDefiniciones().map { it.nombre }.toSet(), importado.definiciones)
        interprete.restaurar(fusion.definiciones)
        sincronizar()
        if (importado.cuaderno.isNotEmpty()) {
            guardarCuaderno(cuaderno + importado.cuaderno.map { it.copy(texto = Fusion.renombrarCelda(it.texto, fusion.renombradas)) })
        }
        return ResultadoFusion(fusion.definiciones, fusion.renombradas)
    }

    // ---------- catálogo: módulos recientes y favoritos, por proyecto (fase 29B) ----------

    private val _modulosRecientes = MutableStateFlow<List<es.rafael.calcnumerica.nativa.dominio.Modulo>>(emptyList())
    private val _favoritos = MutableStateFlow<List<es.rafael.calcnumerica.nativa.dominio.Modulo>>(emptyList())

    /** Los últimos módulos abiertos en el proyecto, el más reciente primero. */
    val modulosRecientes: StateFlow<List<es.rafael.calcnumerica.nativa.dominio.Modulo>> = _modulosRecientes

    /** Los módulos marcados con la estrella en el proyecto, en el orden en que se marcaron. */
    val favoritos: StateFlow<List<es.rafael.calcnumerica.nativa.dominio.Modulo>> = _favoritos

    private fun claveModulosRecientes(id: Long) = "modulos_recientes_$id"
    private fun claveFavoritos(id: Long) = "modulos_favoritos_$id"

    /** Con el cerrojo tomado. */
    private suspend fun cargarCatalogo(id: Long) {
        val a = almacen.leerAjustes()
        _modulosRecientes.value = es.rafael.calcnumerica.nativa.dominio.CatalogoPersonal.leer(a[claveModulosRecientes(id)])
        _favoritos.value = es.rafael.calcnumerica.nativa.dominio.CatalogoPersonal.leer(a[claveFavoritos(id)])
    }

    /** [modulo] se acaba de abrir: pasa a ser el más reciente del proyecto. */
    suspend fun registrarModulo(modulo: es.rafael.calcnumerica.nativa.dominio.Modulo) = cerrojo.withLock {
        val nueva = es.rafael.calcnumerica.nativa.dominio.CatalogoPersonal.anadirReciente(_modulosRecientes.value, modulo)
        if (nueva != _modulosRecientes.value) {
            almacen.guardarAjustes(mapOf(claveModulosRecientes(idActivo) to es.rafael.calcnumerica.nativa.dominio.CatalogoPersonal.escribir(nueva)))
            _modulosRecientes.value = nueva
        }
    }

    /** Marca [modulo] como favorito del proyecto, o le quita la marca. */
    suspend fun alternarFavorito(modulo: es.rafael.calcnumerica.nativa.dominio.Modulo) = cerrojo.withLock {
        val nueva = es.rafael.calcnumerica.nativa.dominio.CatalogoPersonal.alternarFavorito(_favoritos.value, modulo)
        almacen.guardarAjustes(mapOf(claveFavoritos(idActivo) to es.rafael.calcnumerica.nativa.dominio.CatalogoPersonal.escribir(nueva)))
        _favoritos.value = nueva
    }

    // ---------- los últimos cálculos de cada módulo, por proyecto (fase 29E) ----------

    private val _historiales = MutableStateFlow<Map<String, List<CalculoAnterior>>>(emptyMap())

    /** Por cada formulario (su clave), sus últimos cálculos, el más reciente primero. */
    val historiales: StateFlow<Map<String, List<CalculoAnterior>>> = _historiales

    private fun claveHistorial(formulario: String, id: Long) = "historial_${formulario}_$id"

    /** Con el cerrojo tomado. */
    private suspend fun cargarHistoriales(id: Long) {
        val sufijo = "_$id"
        _historiales.value = almacen.leerAjustes().filterKeys { it.startsWith("historial_") && it.endsWith(sufijo) }
            .mapKeys { it.key.removePrefix("historial_").removeSuffix(sufijo) }
            .mapValues { CalculoAnterior.leer(it.value) }
    }

    /** Anota un cálculo del formulario [formulario] (sus [datos] y su [resumen]); se quedan los [CalculoAnterior.MAXIMO] últimos, sin repetir datos. */
    suspend fun anotarEnHistorial(formulario: String, resumen: String, datos: String) = cerrojo.withLock {
        val antes = _historiales.value[formulario].orEmpty()
        val lista = (listOf(CalculoAnterior(resumen, datos)) + antes.filter { it.datos != datos }).take(CalculoAnterior.MAXIMO)
        almacen.guardarAjustes(mapOf(claveHistorial(formulario, idActivo) to CalculoAnterior.escribir(lista)))
        _historiales.value = _historiales.value + (formulario to lista)
    }

    // ---------- abrir un módulo con un método elegido (búsqueda por método, fase 29B) ----------

    private val metodosPedidos = java.util.concurrent.ConcurrentHashMap<es.rafael.calcnumerica.nativa.dominio.Modulo, es.rafael.calcnumerica.core.common.MetodoId>()

    /** Deja [metodo] para que lo elija su módulo al abrirse (sustituye a uno anterior sin recoger). */
    fun pedirMetodo(metodo: es.rafael.calcnumerica.core.common.MetodoId) {
        metodosPedidos[es.rafael.calcnumerica.nativa.dominio.Niveles.moduloDe(metodo)] = metodo
    }

    /** El método pedido para [modulo], una sola vez (`null` si no hay). */
    fun tomarMetodo(modulo: es.rafael.calcnumerica.nativa.dominio.Modulo): es.rafael.calcnumerica.core.common.MetodoId? = metodosPedidos.remove(modulo)

    // ---------- programas (fase 27J) ----------

    private val _programas = MutableStateFlow<List<String>>(emptyList())

    /** Las fuentes de los programas del proyecto abierto (registrados en el intérprete). */
    val programas: StateFlow<List<String>> = _programas

    private fun claveProgramas(id: Long) = "programas_$id"

    /** Con el cerrojo tomado: lee los programas del proyecto [id] y registra los que se analizan bien. */
    private suspend fun cargarProgramas(id: Long) {
        val fuentes = almacen.leerAjustes()[claveProgramas(id)]?.split(SEPARADOR_PROGRAMAS)?.filter { it.isNotBlank() }.orEmpty()
        for (f in fuentes) (es.rafael.calcnumerica.core.expr.Programas.analizar(f) as? es.rafael.calcnumerica.core.expr.Analizado.Ok)?.let { interprete.contexto.definirPrograma(it.valor) }
        _programas.value = fuentes
    }

    private suspend fun guardarProgramas(fuentes: List<String>) {
        val ajustes = almacen.leerAjustes().toMutableMap()
        ajustes[claveProgramas(idActivo)] = fuentes.joinToString(SEPARADOR_PROGRAMAS)
        almacen.guardarAjustes(ajustes)
        _programas.value = fuentes
    }

    /** Analiza [fuente], la registra (sustituye a la del mismo nombre, o a [anterior] si se renombró) y la guarda; `null` o el error. */
    suspend fun guardarPrograma(fuente: String, anterior: String? = null): es.rafael.calcnumerica.core.common.ErrorNumerico? = cerrojo.withLock {
        val p = when (val a = es.rafael.calcnumerica.core.expr.Programas.analizar(fuente)) {
            is es.rafael.calcnumerica.core.expr.Analizado.Ok -> a.valor
            is es.rafael.calcnumerica.core.expr.Analizado.Error -> return@withLock a.error
        }
        val previo = anterior?.let { interprete.contexto.programa(it) }
        if (anterior != null && anterior != p.nombre) interprete.contexto.eliminarPrograma(anterior)
        interprete.contexto.definirPrograma(p)?.let { e -> previo?.let { interprete.contexto.definirPrograma(it) }; return@withLock e }
        val resto = _programas.value.filter { f -> nombreDe(f) != p.nombre && nombreDe(f) != anterior }
        guardarProgramas(resto + fuente)
        null
    }

    suspend fun eliminarPrograma(nombre: String) = cerrojo.withLock {
        interprete.contexto.eliminarPrograma(nombre)
        guardarProgramas(_programas.value.filter { nombreDe(it) != nombre })
    }

    private fun nombreDe(fuente: String): String? = (es.rafael.calcnumerica.core.expr.Programas.analizar(fuente) as? es.rafael.calcnumerica.core.expr.Analizado.Ok)?.valor?.nombre

    // ---------- cuaderno ----------

    /** Guarda el cuaderno del proyecto abierto (todas sus celdas, en orden). */
    suspend fun guardarCuaderno(celdas: List<CeldaGuardada>) {
        cerrojo.withLock { almacen.guardarCuaderno(idActivo, celdas) }
        _cuaderno.value = celdas
    }

    // ---------- prácticas ----------

    /** El progreso de la práctica [clave] en el proyecto abierto. */
    suspend fun progresoPractica(clave: String): List<FilaProgreso> = cerrojo.withLock { almacen.cargarProgreso(idActivo, clave) }

    suspend fun guardarProgresoPractica(clave: String, fila: FilaProgreso) = cerrojo.withLock { almacen.guardarProgreso(idActivo, clave, fila) }

    suspend fun borrarProgresoPractica(clave: String) = cerrojo.withLock { almacen.borrarProgreso(idActivo, clave) }

    /** Todo el progreso de prácticas del proyecto abierto, por práctica. */
    suspend fun progresoPracticas(): Map<String, List<FilaProgreso>> = cerrojo.withLock { almacen.progresoDelProyecto(idActivo) }

    // ---------- copia de recuperación ----------

    /** Guarda el proyecto abierto en una copia de recuperación (rotación de 3). Antes de cada cálculo largo. Un fallo de disco no detiene el cálculo. */
    suspend fun hacerCopiaDeRecuperacion() {
        val c = copias ?: return
        sincronizar()
        try {
            val json = repositorio.exportar(idActivo)
            withContext(DespachadorES) { c.guardar(json) }
        } catch (e: java.io.IOException) {
            // sin sitio o sin permisos: se sigue calculando sin copia
        }
    }

    suspend fun listarCopias(): List<InfoCopia> = copias?.let { withContext(DespachadorES) { it.listar() } }.orEmpty()

    /** Restaura una copia como proyecto NUEVO y lo abre. */
    suspend fun restaurarCopia(copia: InfoCopia): Proyecto {
        val texto = withContext(DespachadorES) { copias!!.leer(copia) }
        return importarComoNuevo(texto, activar = true)
    }

    /** Lo deja como una instalación nueva (para pruebas y «borrar datos»). */
    suspend fun borrarTodo() {
        cerrojo.withLock {
            almacen.borrarTodo()
            val lista = almacen.proyectos()
            abrir(lista.first(), lista)
            publicarAjustes(AjustesApp.desde(almacen.leerAjustes()))
        }
        publicar()
    }
}

/** Separa las fuentes de los programas guardadas en los ajustes (un carácter que no se escribe con el teclado). */
private const val SEPARADOR_PROGRAMAS = "\u001E"

/** Fase 29E: un cálculo anterior de un módulo: el [resumen] que se ve y los [datos] del formulario (su JSON). */
data class CalculoAnterior(val resumen: String, val datos: String) {
    companion object {
        const val MAXIMO = 5

        fun escribir(lista: List<CalculoAnterior>): String =
            kotlinx.serialization.json.JsonArray(lista.map { kotlinx.serialization.json.JsonObject(mapOf("r" to kotlinx.serialization.json.JsonPrimitive(it.resumen), "d" to kotlinx.serialization.json.JsonPrimitive(it.datos))) }).toString()

        /** Lo que no se entienda (otra versión, texto corrupto) se omite. */
        fun leer(texto: String): List<CalculoAnterior> = try {
            kotlinx.serialization.json.Json.parseToJsonElement(texto).let { it as kotlinx.serialization.json.JsonArray }.mapNotNull { e ->
                val o = e as? kotlinx.serialization.json.JsonObject ?: return@mapNotNull null
                val r = (o["r"] as? kotlinx.serialization.json.JsonPrimitive)?.content ?: return@mapNotNull null
                val d = (o["d"] as? kotlinx.serialization.json.JsonPrimitive)?.content ?: return@mapNotNull null
                CalculoAnterior(r, d)
            }.take(MAXIMO)
        } catch (e: RuntimeException) {
            emptyList()
        }
    }
}
