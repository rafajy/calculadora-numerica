package es.rafael.calcnumerica.nativa.ui.proyectos

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import es.rafael.calcnumerica.nativa.datos.ExportImportJson
import es.rafael.calcnumerica.nativa.datos.ImportacionInvalida
import es.rafael.calcnumerica.nativa.datos.InfoCopia
import es.rafael.calcnumerica.nativa.datos.Proyecto
import es.rafael.calcnumerica.nativa.sesion.SesionCalculo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Lo que la pantalla de proyectos cuenta al usuario tras una acción (se muestra una vez). */
sealed interface Aviso {
    data class Hecho(val clave: ClaveAviso, val nombre: String = "", val detalle: String = "") : Aviso
    data class Error(val mensaje: String) : Aviso
}

enum class ClaveAviso { CREADO, ABIERTO, RENOMBRADO, DUPLICADO, BORRADO, EXPORTADO, IMPORTADO, FUSIONADO, RESTAURADO, ULTIMO_NO_SE_BORRA }

/** Gestión de proyectos (SPEC §3): crear, abrir, renombrar, duplicar, borrar, exportar/importar JSON, copias de recuperación. */
class ProyectosViewModel(private val sesion: SesionCalculo = SesionCalculo()) : ViewModel() {
    val proyectos: StateFlow<List<Proyecto>> = sesion.proyectos
    val activo: StateFlow<Proyecto> = sesion.proyectoActivo

    private val _copias = MutableStateFlow<List<InfoCopia>>(emptyList())
    val copias: StateFlow<List<InfoCopia>> = _copias

    private val _aviso = MutableStateFlow<Aviso?>(null)
    val aviso: StateFlow<Aviso?> = _aviso

    init {
        refrescarCopias()
    }

    fun avisoMostrado() = _aviso.update { null }

    fun refrescarCopias() {
        viewModelScope.launch { _copias.value = sesion.listarCopias() }
    }

    /**
     * Ejecuta [accion]. Un error (nombre no válido, archivo no válido…) se muestra como aviso, o, si quien llama pasa
     * [alTerminar] (un diálogo que debe quedarse abierto con el motivo), se le entrega a él.
     */
    private fun lanzar(alTerminar: ((String?) -> Unit)? = null, accion: suspend () -> Aviso?) {
        viewModelScope.launch {
            try {
                val aviso = accion()
                alTerminar?.invoke(null)
                _aviso.value = aviso
            } catch (e: IllegalArgumentException) {
                error(e.message ?: "operación no válida", alTerminar)
            } catch (e: ImportacionInvalida) {
                error(e.message ?: "archivo no válido", alTerminar)
            } catch (e: java.io.IOException) {
                error(e.message ?: "error de lectura o escritura", alTerminar)
            }
        }
    }

    private fun error(mensaje: String, alTerminar: ((String?) -> Unit)?) {
        if (alTerminar != null) alTerminar(mensaje) else _aviso.value = Aviso.Error(conMayuscula(mensaje))
    }

    /** Auditoría 2026-11-29 (BUG-004): los motivos de los errores de importación empiezan en minúscula («el archivo no es un JSON válido»). */
    private fun conMayuscula(m: String) = m.replaceFirstChar { it.uppercaseChar() }

    /**
     * Auditoría 2026-11-29 (BUG-004): comprueba el archivo elegido ANTES de preguntar qué hacer con él (antes se decía «El archivo es un proyecto
     * válido» y el error llegaba después). Es la misma validación completa que al importar (formato, versión, nombres, ciclos). Si no vale, deja el
     * error y devuelve false; no cambia nada.
     */
    fun validarImportacion(texto: String): Boolean = try {
        ExportImportJson.decodificar(texto)
        true
    } catch (e: ImportacionInvalida) {
        _aviso.value = Aviso.Error(conMayuscula(e.message ?: "archivo no válido"))
        false
    } catch (e: IllegalArgumentException) {
        _aviso.value = Aviso.Error(conMayuscula(e.message ?: "archivo no válido"))
        false
    }

    fun crear(nombre: String, alTerminar: (String?) -> Unit) = lanzar(alTerminar) { Aviso.Hecho(ClaveAviso.CREADO, sesion.crearProyecto(nombre).nombre) }

    fun abrir(id: Long) = lanzar {
        sesion.cambiarProyecto(id)
        Aviso.Hecho(ClaveAviso.ABIERTO, sesion.proyectoActivo.value.nombre)
    }

    fun renombrar(id: Long, nombre: String, alTerminar: (String?) -> Unit) = lanzar(alTerminar) {
        sesion.renombrarProyecto(id, nombre)
        Aviso.Hecho(ClaveAviso.RENOMBRADO, nombre.trim())
    }

    fun duplicar(id: Long) = lanzar { Aviso.Hecho(ClaveAviso.DUPLICADO, sesion.duplicarProyecto(id).nombre) }

    fun borrar(id: Long) = lanzar {
        val nombre = sesion.proyectos.value.firstOrNull { it.id == id }?.nombre.orEmpty()
        if (sesion.borrarProyecto(id)) Aviso.Hecho(ClaveAviso.BORRADO, nombre) else Aviso.Hecho(ClaveAviso.ULTIMO_NO_SE_BORRA)
    }

    /** El JSON del proyecto, para que la pantalla lo escriba en el archivo que elija el usuario. */
    fun exportar(id: Long, alTener: (nombre: String, json: String) -> Unit) {
        viewModelScope.launch {
            try {
                val nombre = sesion.proyectos.value.firstOrNull { it.id == id }?.nombre.orEmpty()
                alTener(nombre, sesion.exportarProyecto(id))
            } catch (e: Exception) {
                _aviso.value = Aviso.Error(e.message ?: "no se pudo exportar")
            }
        }
    }

    fun exportado(nombre: String) {
        _aviso.value = Aviso.Hecho(ClaveAviso.EXPORTADO, nombre)
    }

    fun avisarError(mensaje: String) {
        _aviso.value = Aviso.Error(conMayuscula(mensaje))
    }

    fun importarComoNuevo(texto: String, abrir: Boolean) = lanzar { Aviso.Hecho(ClaveAviso.IMPORTADO, sesion.importarComoNuevo(texto, abrir).nombre) }

    fun fusionar(texto: String) = lanzar {
        val r = sesion.fusionarEnActivo(texto)
        Aviso.Hecho(ClaveAviso.FUSIONADO, r.anadidas.size.toString(), r.renombradas.entries.joinToString(", ") { "${it.key} → ${it.value}" })
    }

    fun restaurar(copia: InfoCopia) = lanzar { Aviso.Hecho(ClaveAviso.RESTAURADO, sesion.restaurarCopia(copia).nombre) }
}
