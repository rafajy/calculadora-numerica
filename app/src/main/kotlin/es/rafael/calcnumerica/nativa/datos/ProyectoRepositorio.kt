package es.rafael.calcnumerica.nativa.datos

import es.rafael.calcnumerica.core.common.Nivel
import es.rafael.calcnumerica.core.expr.DefinicionGuardada
import es.rafael.calcnumerica.core.expr.Fusion
import es.rafael.calcnumerica.core.expr.ModoAngulo

/** El resultado de fusionar un archivo con un proyecto: lo añadido y lo que hubo que renombrar para no sobrescribir. */
class ResultadoFusion(val anadidas: List<DefinicionGuardada>, val renombradas: Map<String, String>)

/**
 * Operaciones sobre los proyectos (SPEC §3): crear, duplicar, renombrar, borrar, exportar e importar JSON y fusionar. Los
 * nombres de proyecto son únicos (sin distinguir mayúsculas): al crear, duplicar o importar se añade ` (2)` si hace falta.
 * Trabaja sobre el [AlmacenSesion], es decir, sobre lo GUARDADO; la sesión en marcha ([es.rafael.calcnumerica.nativa.sesion.SesionCalculo])
 * se ocupa de tener guardado lo último antes de llamar aquí.
 */
class ProyectoRepositorio(private val almacen: AlmacenSesion) {

    suspend fun listar(): List<Proyecto> = almacen.proyectos()

    private suspend fun nombreLibre(base: String) = NombresProyecto.libre(base, almacen.proyectos().map { it.nombre })

    /** Crea un proyecto vacío. Un nombre no válido lanza [IllegalArgumentException] con el motivo. */
    suspend fun crear(nombre: String, modoAngulo: ModoAngulo = ModoAngulo.RADIANES, nivel: Nivel = Nivel.SIMPLE): Proyecto {
        NombresProyecto.motivoInvalido(nombre)?.let { throw IllegalArgumentException(it) }
        return almacen.crearProyecto(nombreLibre(nombre), modoAngulo, nivel)
    }

    /** Copia el proyecto [id] (variables, funciones, recientes, cuaderno, unidad de ángulo y nivel) con otro nombre. */
    suspend fun duplicar(id: Long): Proyecto {
        val origen = almacen.proyectos().first { it.id == id }
        val copia = almacen.crearProyecto(nombreLibre("${origen.nombre} (copia)"), origen.modoAngulo, origen.nivel)
        almacen.guardarDefiniciones(copia.id, almacen.cargarDefiniciones(id))
        almacen.guardarRecientes(copia.id, almacen.cargarRecientes(id))
        almacen.guardarCuaderno(copia.id, almacen.cargarCuaderno(id))
        return copia
    }

    /** Cambia el nombre; un nombre no válido o ya usado por OTRO proyecto lanza [IllegalArgumentException] con el motivo. */
    suspend fun renombrar(id: Long, nombre: String) {
        NombresProyecto.motivoInvalido(nombre)?.let { throw IllegalArgumentException(it) }
        val limpio = nombre.trim()
        if (almacen.proyectos().any { it.id != id && it.nombre.trim().equals(limpio, ignoreCase = true) }) {
            throw IllegalArgumentException("ya hay un proyecto llamado «$limpio»")
        }
        almacen.renombrarProyecto(id, limpio)
    }

    /** Borra el proyecto y todo lo suyo. El último proyecto no se puede borrar (devuelve `false`). */
    suspend fun borrar(id: Long): Boolean {
        if (almacen.proyectos().size <= 1) return false
        almacen.borrarProyecto(id)
        return true
    }

    /** El proyecto [id], tal como está guardado, como texto JSON. */
    suspend fun exportar(id: Long): String {
        val p = almacen.proyectos().first { it.id == id }
        return ExportImportJson.codificar(ProyectoExportado(p.nombre, p.modoAngulo, almacen.cargarDefiniciones(id), almacen.cargarRecientes(id), almacen.cargarCuaderno(id), p.nivel))
    }

    /**
     * Crea un proyecto NUEVO con el contenido de [texto] (con su nivel; si el archivo no lo trae, [nivelPorOmision]). Lanza [ImportacionInvalida]
     * (sin cambiar nada) si no es válido.
     */
    suspend fun importarComoNuevo(texto: String, nivelPorOmision: Nivel = Nivel.SIMPLE): Proyecto {
        val p = ExportImportJson.decodificar(texto)
        val nuevo = almacen.crearProyecto(nombreLibre(p.nombre), p.modoAngulo, p.nivel ?: nivelPorOmision)
        almacen.guardarDefiniciones(nuevo.id, p.definiciones)
        almacen.guardarRecientes(nuevo.id, p.recientes)
        almacen.guardarCuaderno(nuevo.id, p.cuaderno)
        return nuevo
    }

    /**
     * Fusiona el archivo [texto] en el proyecto [id] SIN sobrescribir nada: lo que choca de nombre se renombra (`a` → `a_2`, y
     * sus referencias). Las celdas del cuaderno importado se añaden al final del cuaderno del proyecto, con las referencias
     * renombradas igual. Lanza [ImportacionInvalida] (sin cambiar nada) si el archivo no es válido o si el cuaderno juntado
     * pasaría de [ExportImportJson.MAX_CELDAS] celdas.
     */
    suspend fun fusionar(id: Long, texto: String): ResultadoFusion {
        val importado = ExportImportJson.decodificar(texto)
        val actuales = almacen.cargarDefiniciones(id)
        val cuaderno = almacen.cargarCuaderno(id)
        if (cuaderno.size + importado.cuaderno.size > ExportImportJson.MAX_CELDAS) {
            throw ImportacionInvalida("el cuaderno juntado tendría más de ${ExportImportJson.MAX_CELDAS} celdas (hay ${cuaderno.size} y se importan ${importado.cuaderno.size})")
        }
        val fusion = Fusion.fusionar(actuales.map { it.nombre }.toSet(), importado.definiciones)
        almacen.guardarDefiniciones(id, actuales + fusion.definiciones)
        if (importado.cuaderno.isNotEmpty()) {
            almacen.guardarCuaderno(id, cuaderno + importado.cuaderno.map { it.copy(texto = Fusion.renombrarCelda(it.texto, fusion.renombradas)) })
        }
        return ResultadoFusion(fusion.definiciones, fusion.renombradas)
    }
}
