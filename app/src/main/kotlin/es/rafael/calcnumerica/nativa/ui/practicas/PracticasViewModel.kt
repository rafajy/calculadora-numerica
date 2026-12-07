package es.rafael.calcnumerica.nativa.ui.practicas

import java.lang.System
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import es.rafael.calcnumerica.core.common.Rng
import es.rafael.calcnumerica.core.teaching.Corrector
import es.rafael.calcnumerica.core.teaching.Dificultad
import es.rafael.calcnumerica.core.teaching.GeneradorPracticas
import es.rafael.calcnumerica.core.teaching.Practica
import es.rafael.calcnumerica.core.teaching.Tema
import es.rafael.calcnumerica.nativa.datos.FilaProgreso
import es.rafael.calcnumerica.nativa.sesion.SesionCalculo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Lo que se pide al generar: los textos tal como se escriben (se validan al generar). */
data class ConfigPractica(
    val semilla: String = "1",
    val dificultad: Dificultad = Dificultad.FACIL,
    val temas: Set<Tema> = Tema.entries.toSet(),
    val ejercicios: String = "6",
)

/** Por qué no se puede generar con esta configuración. */
enum class ProblemaConfig { SEMILLA, EJERCICIOS, TEMAS }

/**
 * Una respuesta en pantalla: lo escrito ([texto]) y, si se ha comprobado, si era [correcta] ([problema]: no se pudo leer). [intentos] y
 * [solucionVista] se guardan con el proyecto.
 */
data class RespuestaUi(
    val texto: String = "",
    val correcta: Boolean? = null,
    val problema: String? = null,
    val intentos: Int = 0,
    val solucionVista: Boolean = false,
)

data class EstadoPracticas(
    val config: ConfigPractica = ConfigPractica(),
    val problema: ProblemaConfig? = null,
    val generando: Boolean = false,
    val practica: Practica? = null,
    val respuestas: Map<Pair<Int, Int>, RespuestaUi> = emptyMap(),
    /** Cuántas pistas se han visto de cada ejercicio. */
    val pistas: Map<Int, Int> = emptyMap(),
) {
    fun respuesta(e: Int, q: Int): RespuestaUi = respuestas[e to q] ?: RespuestaUi()
    val correctas: Int get() = respuestas.values.count { it.correcta == true }
}

/**
 * Prácticas (SPEC §15, PLAN 14B): genera una práctica con semilla, corrige las respuestas con las tolerancias de cada pregunta, da pistas y la
 * solución si se piden, y guarda el progreso en el proyecto abierto (la misma práctica, con la misma semilla, recupera lo respondido).
 */
class PracticasViewModel(private val sesion: SesionCalculo, private val reloj: () -> Long = System::currentTimeMillis) : ViewModel() {
    private val _estado = MutableStateFlow(EstadoPracticas())
    val estado: StateFlow<EstadoPracticas> = _estado

    fun cambiar(config: ConfigPractica) = _estado.update { it.copy(config = config, problema = null) }

    /** Una semilla nueva al azar (de 1 a 999 999, fácil de copiar en una hoja). */
    fun nuevaSemilla() {
        val s = 1 + Rng(reloj() xor System.nanoTime()).siguienteInt(999_999)
        cambiar(_estado.value.config.copy(semilla = s.toString()))
    }

    fun alternarTema(t: Tema) {
        val c = _estado.value.config
        cambiar(c.copy(temas = if (t in c.temas) c.temas - t else c.temas + t))
    }

    fun generar() {
        val c = _estado.value.config
        val semilla = c.semilla.trim().toLongOrNull()?.takeIf { it >= 0 }
        val n = c.ejercicios.trim().toIntOrNull()?.takeIf { it in 1..GeneradorPracticas.MAX_EJERCICIOS }
        val problema = when {
            semilla == null -> ProblemaConfig.SEMILLA
            n == null -> ProblemaConfig.EJERCICIOS
            c.temas.isEmpty() -> ProblemaConfig.TEMAS
            else -> null
        }
        if (problema != null) {
            _estado.update { it.copy(problema = problema) }
            return
        }
        _estado.update { it.copy(generando = true, problema = null) }
        viewModelScope.launch {
            val p = withContext(Dispatchers.Default) { GeneradorPracticas.generar(semilla!!, c.dificultad, c.temas.toList(), n!!) }
            val filas = sesion.progresoPractica(p.clave)
            val respuestas = filas.filter { it.pregunta >= 0 }.associate { f ->
                (f.ejercicio to f.pregunta) to RespuestaUi(f.respuesta, if (f.intentos > 0) f.correcta else null, null, f.intentos, f.solucionVista)
            }
            val pistas = filas.filter { it.pregunta < 0 }.associate { it.ejercicio to it.pistas }
            _estado.update { it.copy(generando = false, practica = p, respuestas = respuestas, pistas = pistas) }
        }
    }

    fun escribir(e: Int, q: Int, texto: String) = _estado.update { s ->
        s.copy(respuestas = s.respuestas + ((e to q) to s.respuesta(e, q).copy(texto = texto, correcta = null, problema = null)))
    }

    /** Corrige la respuesta escrita y guarda el intento. */
    fun comprobar(e: Int, q: Int) {
        val s = _estado.value
        val p = s.practica ?: return
        val pregunta = p.ejercicios.getOrNull(e)?.preguntas?.getOrNull(q) ?: return
        val actual = s.respuesta(e, q)
        val c = Corrector.corregir(pregunta, actual.texto)
        if (c.valor == null) {
            _estado.update { it.copy(respuestas = it.respuestas + ((e to q) to actual.copy(correcta = false, problema = c.problema))) }
            return
        }
        val nueva = actual.copy(correcta = c.correcta, problema = null, intentos = actual.intentos + 1)
        _estado.update { it.copy(respuestas = it.respuestas + ((e to q) to nueva)) }
        guardar(p.clave, FilaProgreso(e, q, nueva.texto, c.correcta, nueva.intentos, 0, nueva.solucionVista, reloj()))
    }

    fun pista(e: Int) {
        val p = _estado.value.practica ?: return
        val total = p.ejercicios.getOrNull(e)?.pistas?.size ?: return
        val vistas = ((_estado.value.pistas[e] ?: 0) + 1).coerceAtMost(total)
        _estado.update { it.copy(pistas = it.pistas + (e to vistas)) }
        guardar(p.clave, FilaProgreso(e, -1, pistas = vistas, momento = reloj()))
    }

    fun verSolucion(e: Int, q: Int) {
        val p = _estado.value.practica ?: return
        val r = _estado.value.respuesta(e, q).copy(solucionVista = true)
        _estado.update { it.copy(respuestas = it.respuestas + ((e to q) to r)) }
        guardar(p.clave, FilaProgreso(e, q, r.texto, r.correcta == true, r.intentos, 0, true, reloj()))
    }

    /** Borra el progreso de esta práctica (respuestas, pistas y soluciones vistas). */
    fun reiniciar() {
        val p = _estado.value.practica ?: return
        _estado.update { it.copy(respuestas = emptyMap(), pistas = emptyMap()) }
        viewModelScope.launch { sesion.borrarProgresoPractica(p.clave) }
    }

    private fun guardar(clave: String, fila: FilaProgreso) {
        viewModelScope.launch { sesion.guardarProgresoPractica(clave, fila) }
    }
}
