package es.rafael.calcnumerica.nativa.ui.calculadora

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Trabajo
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.ModoAngulo
import es.rafael.calcnumerica.nativa.datos.Reciente
import es.rafael.calcnumerica.nativa.ejecucion.EjecutorCalculos
import es.rafael.calcnumerica.nativa.ejecucion.EstadoTrabajo
import es.rafael.calcnumerica.nativa.sesion.SesionCalculo
import es.rafael.calcnumerica.nativa.ui.comoExpresion
import es.rafael.calcnumerica.nativa.ui.diagnostico.SalidaExpresion
import es.rafael.calcnumerica.nativa.ui.teclado.AccionTecla
import es.rafael.calcnumerica.nativa.ui.teclado.FamiliaTeclas
import es.rafael.calcnumerica.nativa.ui.teclado.PerfilTeclado
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Los dos modos de cálculo:
 * - [SIMPLE]: se escribe una expresión y, al calcular, desaparece y queda su resultado; el resultado actualiza
 *   `Ans` pero NO consume un número `e1, e2…`.
 * - [HISTORIAL]: cada expresión calculada queda en pantalla con su resultado debajo como `eN = …` (pulsable).
 */
enum class ModoCalculadora { SIMPLE, HISTORIAL }

/** Una línea del historial: la expresión (`null` si es un resultado traído del modo simple) y su resultado `eN` (`null` si no es un resultado, p. ej. definir `f(x)=…`). */
data class EntradaHistorial(val expresion: String?, val valor: Valor, val k: Int?, val estimacion: Estimacion? = null, val nota: NotaResultado? = null)

/** Fase 21A: si el resultado es una condición (su 1 o 0 se lee como verdadero o falso) y los avisos del cálculo (`0.1 + 0.2 == 0.3`). */
data class NotaResultado(val logico: Boolean?, val avisos: List<String>) {
    companion object {
        fun de(r: Resultado.Exito<Valor>, esLogica: Boolean): NotaResultado? {
            val logico = if (esLogica) (r.valor as? Valor.Escalar)?.valor?.let { it != 0.0 } else null
            val avisos = r.avisos.map { it.mensaje }
            return if (logico == null && avisos.isEmpty()) null else NotaResultado(logico, avisos)
        }
    }
}

/** Fase 19A: el error estimado y el método de un resultado que es un `solve`, `integral` o `deriv`. */
data class Estimacion(val errorAbsoluto: Double?, val metodo: es.rafael.calcnumerica.core.common.MetodoId) {
    companion object {
        /** La del resultado, si lo calculó un método (no la simple evaluación de una expresión). */
        fun de(r: Resultado.Exito<*>): Estimacion? =
            if (r.metodo == es.rafael.calcnumerica.core.common.MetodoId.EVALUAR_EXPRESION) null else Estimacion(r.errorEstimado?.absoluto, r.metodo)
    }
}

/** Todo lo que la pantalla de la calculadora necesita pintar. */
data class EstadoCalculadora(
    val editor: TextoEditable = TextoEditable(),
    val puedeDeshacer: Boolean = false,
    val puedeRehacer: Boolean = false,
    val perfil: PerfilTeclado = PerfilTeclado.GENERAL,
    val familia: FamiliaTeclas = PerfilTeclado.GENERAL.inicial,
    val tecladoSistema: Boolean = false,
    val modoAngulo: ModoAngulo = ModoAngulo.RADIANES,
    val modo: ModoCalculadora = ModoCalculadora.SIMPLE,
    /** Modo simple: el resultado que queda en pantalla. */
    val salidaSimple: Valor? = null,
    /** Fase 19A: el error estimado y el método de [salidaSimple], si es un `solve`, `integral` o `deriv`. */
    val estimacionSimple: Estimacion? = null,
    /** Fase 21A: verdadero/falso y avisos de [salidaSimple]. */
    val notaSimple: NotaResultado? = null,
    /** Fase 19G: el texto que dio [salidaSimple] (para la comprobación de Monte Carlo); `null` si vino del historial sin expresión. */
    val textoSimple: String? = null,
    /** Fase 19G: la comprobación de Monte Carlo de [salidaSimple] está en marcha. */
    val monteCarloEnCurso: Boolean = false,
    /** Fase 19G: por qué falló la comprobación de Monte Carlo. */
    val errorMonteCarlo: String? = null,
    /** Modo historial: las expresiones calculadas con sus resultados (no persistente). */
    val historial: List<EntradaHistorial> = emptyList(),
    /** El último error (con el texto tal como se evaluó, para señalar el carácter); se borra al editar. */
    val error: SalidaExpresion? = null,
    val ans: Valor? = null,
    val funcionesUsuario: List<String> = emptyList(),
    /** Las variables del proyecto (familia «Mis variables»). */
    val variablesUsuario: List<String> = emptyList(),
    /** El teclado de letras está en mayúsculas. */
    val mayusculas: Boolean = false,
    /** Fase 18A: el teclado tiene la tecla ⇧ (ajuste de la app). */
    val tecladoAlternativo: Boolean = true,
    /** Fase 18B: el tamaño de las alternativas (Ajustes → Teclado). */
    val tamanoAlternativas: es.rafael.calcnumerica.nativa.datos.TamanoAlternativas = es.rafael.calcnumerica.nativa.datos.TamanoAlternativas.MEDIANO,
    /** La ⇧ está pulsada: la siguiente tecla da su alternativa. */
    val alternativa: Boolean = false,
    val favoritas: Set<String> = emptySet(),
    /** Panel de recientes/fijados (fijados primero). */
    val recientes: List<Reciente> = emptyList(),
    /** Cuántos cálculos han terminado (con éxito o con error): para saber cuándo hay una salida nueva. */
    val calculos: Int = 0,
    /** Fase 30A: el valor de lo que se está escribiendo, en vivo («= 2,828427…»); `null` si no hay vista previa (ver `VistaPreviaExpresion`). */
    val vistaPrevia: Double? = null,
)

/**
 * Estado y lógica de la calculadora (MVVM): el texto se edita con las teclas propias o con el teclado del
 * sistema (a petición), con deshacer/rehacer de 80 pasos. No se evalúa NADA mientras se escribe: los errores
 * solo aparecen al calcular (SPEC §3).
 */
class CalculadoraViewModel(private val sesion: SesionCalculo = SesionCalculo()) : ViewModel() {
    /** Fase 20A: los recientes pedidos desde el menú ⋮ de otra pantalla. */
    val recientesPedidos: kotlinx.coroutines.flow.StateFlow<Boolean> get() = sesion.recientesPedidos

    fun recientesAbiertos() = sesion.consumirRecientes()

    private val ejecutor = EjecutorCalculos(viewModelScope)
    private val interprete = sesion.interprete
    private val historial = DeshacerRehacer<TextoEditable>(PASOS_DESHACER)

    /** Si ya se aplicó el modo guardado en los ajustes (CAMBIO-02); va antes de `init`, que lo usa. */
    private var modoRestaurado = false
    private val _estado = MutableStateFlow(EstadoCalculadora())
    val estado: StateFlow<EstadoCalculadora> = _estado
    private var observador: Job? = null

    init {
        // lo que otras pantallas cambian en la sesión (funciones definidas, recientes, textos a insertar)
        viewModelScope.launch {
            sesion.definiciones.collect { d -> _estado.update { it.copy(funcionesUsuario = d.funciones.map { f -> f.nombre }, variablesUsuario = d.variables.map { v -> v.nombre }) } }
        }
        viewModelScope.launch { sesion.recientes.collect { r -> _estado.update { it.copy(recientes = r) } } }
        // perfil de teclado y favoritas: son ajustes de la app (se guardan y vuelven al abrirla)
        viewModelScope.launch {
            sesion.ajustes.collect { a ->
                // auditoría 2026-11-29, CAMBIO-02: al abrir, el modo guardado (una sola vez: después manda lo que se pulse)
                if (!modoRestaurado && a.modoHistorial) {
                    modoRestaurado = true
                    if (_estado.value.modo != ModoCalculadora.HISTORIAL) cambiarModo(ModoCalculadora.HISTORIAL)
                }
                val perfil = PerfilTeclado.entries.firstOrNull { it.name == a.perfilTeclado } ?: PerfilTeclado.GENERAL
                _estado.update { e ->
                    val conAjustes = e.copy(favoritas = a.favoritas, tecladoAlternativo = a.tecladoAlternativo, tamanoAlternativas = a.tamanoAlternativas, alternativa = e.alternativa && a.tecladoAlternativo)
                    if (e.perfil != perfil) conAjustes.copy(perfil = perfil, familia = perfil.inicial, alternativa = false) else conAjustes
                }
            }
        }
        // al abrir otro proyecto la pantalla empieza limpia (Ans, e1… y el historial son de la sesión, no del proyecto) y toma su unidad de ángulo
        viewModelScope.launch {
            var visto: Long? = null
            sesion.proyectoActivo.collect { p ->
                if (p.id == 0L) return@collect // aún no cargado
                val cambio = visto != null && visto != p.id
                visto = p.id
                if (cambio) pendienteSimple = false
                _estado.update {
                    if (cambio) it.copy(historial = emptyList(), salidaSimple = null, estimacionSimple = null, notaSimple = null, textoSimple = null, errorMonteCarlo = null, error = null, ans = null, modoAngulo = p.modoAngulo)
                    else it.copy(modoAngulo = p.modoAngulo)
                }
            }
        }
        viewModelScope.launch {
            sesion.insercionPendiente.collect { texto ->
                if (texto != null) {
                    sesion.consumirInsercion()
                    cambiar(_estado.value.editor.insertar(texto))
                }
            }
        }
    }

    /** El resultado simple que todavía no se ha convertido en `eN` (se convierte al pasar al historial). */
    private var pendienteSimple = false

    /** Fase 30A: la vista previa en curso (se cancela al escribir otra tecla). */
    private var previa: Job? = null

    /**
     * Fase 30A (decisión 1): recalcula la vista previa de [texto] 200 ms después de la última tecla: se compila aquí (con el contexto de la sesión)
     * y se evalúa en segundo plano con 300 ms como mucho; sin efectos en la sesión y sin errores (si no hay valor, no se ve nada). Solo con el
     * ajuste «Resultado mientras escribes» activado (por omisión, apagado: pedido al probar la 30A).
     */
    private fun programarVistaPrevia(texto: String) {
        previa?.cancel()
        if (texto.isBlank() || !sesion.ajustes.value.vistaPrevia) {
            _estado.update { it.copy(vistaPrevia = null) }
            return
        }
        previa = viewModelScope.launch {
            delay(200)
            val preparada = es.rafael.calcnumerica.core.expr.VistaPreviaExpresion.preparar(texto, interprete.contexto)
            val valor = preparada?.let { f -> withTimeoutOrNull(300) { withContext(Dispatchers.Default) { f() } } }
            _estado.update { if (it.editor.texto == texto) it.copy(vistaPrevia = valor) else it }
        }
    }

    private fun cambiar(nuevo: TextoEditable) {
        val actual = _estado.value.editor
        if (nuevo.texto != actual.texto) programarVistaPrevia(nuevo.texto)
        if (nuevo.texto != actual.texto) historial.registrar(actual)
        _estado.update {
            it.copy(
                editor = nuevo,
                puedeDeshacer = historial.puedeDeshacer,
                puedeRehacer = historial.puedeRehacer,
                error = if (nuevo.texto != actual.texto) null else it.error, // el marcador del error ya no encajaría
            )
        }
    }

    /** Pulsa una tecla del teclado propio. */
    fun pulsar(accion: AccionTecla) {
        when (accion) {
            AccionTecla.Mayusculas -> {
                _estado.update { it.copy(mayusculas = !it.mayusculas, alternativa = false) }
                return
            }
            // la ⇧ vale para una pulsación: otra ⇧ la apaga (fase 18A)
            AccionTecla.Alternativa -> {
                _estado.update { it.copy(alternativa = !it.alternativa && it.tecladoAlternativo) }
                return
            }
            else -> if (_estado.value.alternativa) _estado.update { it.copy(alternativa = false) }
        }
        val e = _estado.value.editor
        cambiar(
            when (accion) {
                is AccionTecla.Insertar -> e.insertar(prefijoAns(e, accion.texto) + accion.texto)
                AccionTecla.Borrar -> e.borrarAtras()
                AccionTecla.Limpiar -> e.vaciar()
                AccionTecla.Izquierda -> e.izquierda()
                AccionTecla.Derecha -> e.derecha()
                AccionTecla.Inicio -> e.colocar(0)
                AccionTecla.Fin -> e.colocar(e.texto.length)
                AccionTecla.Mayusculas, AccionTecla.Alternativa -> e
            },
        )
    }

    /** Un operador binario al principio de una expresión vacía continúa desde el último resultado: `+5` → `Ans+5`. */
    private fun prefijoAns(e: TextoEditable, texto: String): String =
        if (e.texto.isEmpty() && texto in OPERADORES_BINARIOS && _estado.value.ans != null) "Ans" else ""

    /** Coloca el cursor (toque en el texto). No es un paso de deshacer. */
    fun colocarCursor(posicion: Int) = cambiar(_estado.value.editor.colocar(posicion))

    /** Edición desde el teclado del sistema. */
    fun reemplazarTexto(texto: String, cursor: Int) = cambiar(TextoEditable(texto, cursor.coerceIn(0, texto.length)))

    /** Lo que había en el editor (y el modo) antes de que Android cerrase la app en segundo plano. */
    fun restaurarEditor(e: es.rafael.calcnumerica.nativa.ui.EditorGuardado) {
        if (e.historial != (_estado.value.modo == ModoCalculadora.HISTORIAL)) cambiarModo(if (e.historial) ModoCalculadora.HISTORIAL else ModoCalculadora.SIMPLE)
        if (e.texto != _estado.value.editor.texto) reemplazarTexto(e.texto, e.cursor)
    }

    /** Inserta `e<N>` (un resultado de la sesión) en el cursor. */
    fun insertarResultadoSesion(k: Int) = cambiar(_estado.value.editor.insertar("e$k"))

    // ---------- salidas reutilizables ----------

    /** Un nombre libre para sugerir al guardar un resultado en una variable. */
    fun nombreSugerido(): String = sesion.nombreLibre("r")

    /** «Guardar en variable»: guarda [valor] a precisión completa. [alTerminar] recibe el error (con mensaje en español) o `null`. */
    fun guardarComoVariable(nombre: String, valor: Valor, alTerminar: (ErrorNumerico?) -> Unit) {
        viewModelScope.launch { alTerminar(sesion.guardarComoVariable(nombre, valor)) }
    }

    /** Inserta en el cursor el valor de un reciente (a precisión completa, como expresión). */
    fun insertarReciente(r: Reciente) {
        r.valor.comoExpresion()?.let { cambiar(_estado.value.editor.insertar(it)) }
    }

    fun fijarReciente(id: Long, fijado: Boolean) {
        viewModelScope.launch { sesion.fijarReciente(id, fijado) }
    }

    fun quitarReciente(id: Long) {
        viewModelScope.launch { sesion.quitarReciente(id) }
    }

    /** Inserta una función favorita (`sin(`) en el cursor. */
    fun insertarFavorita(nombre: String) = cambiar(_estado.value.editor.insertar("$nombre("))

    fun deshacer() {
        val previo = historial.deshacer(_estado.value.editor) ?: return
        _estado.update { it.copy(editor = previo, puedeDeshacer = historial.puedeDeshacer, puedeRehacer = historial.puedeRehacer) }
    }

    fun rehacer() {
        val siguiente = historial.rehacer(_estado.value.editor) ?: return
        _estado.update { it.copy(editor = siguiente, puedeDeshacer = historial.puedeDeshacer, puedeRehacer = historial.puedeRehacer) }
    }

    fun cambiarFamilia(f: FamiliaTeclas) = _estado.update { it.copy(familia = f, alternativa = false) }
    fun cambiarPerfil(p: PerfilTeclado) {
        _estado.update { it.copy(perfil = p, familia = p.inicial, alternativa = false) }
        viewModelScope.launch { sesion.cambiarAjustes { it.copy(perfilTeclado = p.name) } }
    }
    fun alternarTecladoSistema() = _estado.update { it.copy(tecladoSistema = !it.tecladoSistema) }

    /** Radianes o grados; se guarda con el proyecto. */
    fun cambiarModoAngulo(modo: ModoAngulo) {
        viewModelScope.launch { sesion.cambiarModoAngulo(modo) }
    }

    /** Marca o desmarca [funcion] como favorita; las favoritas se guardan con los ajustes de la app. */
    fun alternarFavorita(funcion: String) {
        val nuevas = _estado.updateAndGet { it.copy(favoritas = if (funcion in it.favoritas) it.favoritas - funcion else it.favoritas + funcion) }.favoritas
        viewModelScope.launch { sesion.cambiarAjustes { it.copy(favoritas = nuevas) } }
    }

    /** Cambia entre el modo simple y el del historial (ver [ModoCalculadora]); el modo se guarda en los ajustes de la app (CAMBIO-02). */
    fun cambiarModo(nuevo: ModoCalculadora) {
        val actual = _estado.value
        if (nuevo == actual.modo) return
        modoRestaurado = true
        val historial = nuevo == ModoCalculadora.HISTORIAL
        if (sesion.ajustes.value.modoHistorial != historial) viewModelScope.launch { sesion.cambiarAjustes { it.copy(modoHistorial = historial) } }
        when (nuevo) {
            ModoCalculadora.HISTORIAL -> {
                // el último resultado simple pasa a ser el siguiente eN libre, sin línea de expresión
                val k = if (pendienteSimple) interprete.contexto.promoverAnsASesion() else null
                pendienteSimple = false
                val ans = interprete.contexto.ans
                _estado.update {
                    it.copy(modo = nuevo, historial = if (k != null && ans != null) it.historial + EntradaHistorial(null, ans, k) else it.historial)
                }
            }
            ModoCalculadora.SIMPLE -> {
                pendienteSimple = false
                // el último resultado del historial se muestra como salida, sin «e»
                _estado.update {
                    val ultima = it.historial.lastOrNull()
                    it.copy(
                        modo = nuevo, salidaSimple = ultima?.valor ?: it.salidaSimple, estimacionSimple = if (ultima != null) ultima.estimacion else it.estimacionSimple,
                        notaSimple = if (ultima != null) ultima.nota else it.notaSimple,
                        textoSimple = if (ultima != null) ultima.expresion else it.textoSimple, errorMonteCarlo = null,
                    )
                }
            }
        }
    }

    /**
     * Evalúa el texto del editor en la sesión (variables, funciones y `Ans` persisten mientras viva el
     * ViewModel). Si sale bien, la expresión desaparece del editor (modo simple: queda el resultado; historial:
     * pasa al historial); si falla, se queda para corregirla y se señala el carácter.
     */
    fun calcular() {
        val texto = _estado.value.editor.texto
        if (texto.isBlank()) return
        val modo = _estado.value.modo
        observador?.cancel()
        observador = viewModelScope.launch {
            sesion.esperarCarga() // las variables guardadas tienen que estar cargadas antes de evaluar
            val antes = interprete.contexto.numeroResultados
            val flujo = ejecutor.lanzar(
                Trabajo { ctx -> interprete.ejecutar(texto, ctx, enSesion = modo == ModoCalculadora.HISTORIAL) },
                sesion.limites,
                largo = false,
            )
            val fin = flujo.first { it is EstadoTrabajo.Terminado } as EstadoTrabajo.Terminado<Valor>
            val resultado = fin.resultado
            if (resultado is Resultado.Exito && resultado.valor !is Valor.FuncionDefinida) sesion.registrarReciente(resultado.valor, texto)
            sesion.sincronizar()
            val vista = withContext(Dispatchers.Default) { vistaSesion() }
            if (resultado is Resultado.Exito) {
                val valor = resultado.valor
                val estimacion = Estimacion.de(resultado)
                val nota = NotaResultado.de(resultado, interprete.esLogica(texto))
                if (modo == ModoCalculadora.SIMPLE) pendienteSimple = true
                cambiar(TextoEditable()) // la expresión desaparece (deshacer la recupera)
                _estado.update {
                    it.copy(
                        error = null,
                        salidaSimple = if (modo == ModoCalculadora.SIMPLE) valor else it.salidaSimple,
                        estimacionSimple = if (modo == ModoCalculadora.SIMPLE) estimacion else it.estimacionSimple,
                        notaSimple = if (modo == ModoCalculadora.SIMPLE) nota else it.notaSimple,
                        textoSimple = if (modo == ModoCalculadora.SIMPLE) texto else it.textoSimple,
                        errorMonteCarlo = null,
                        historial = if (modo == ModoCalculadora.HISTORIAL) {
                            it.historial + EntradaHistorial(texto, valor, if (vista.numero > antes) vista.numero else null, estimacion, nota)
                        } else {
                            it.historial
                        },
                        ans = vista.ans,
                        calculos = it.calculos + 1,
                    )
                }
            } else {
                _estado.update {
                    it.copy(error = SalidaExpresion(texto, resultado), ans = vista.ans, calculos = it.calculos + 1)
                }
            }
        }
    }

    /**
     * Fase 19G: «Comprobar con Monte Carlo» bajo un resultado con incertidumbre: repite la última sentencia de su texto con muestras de cada entrada
     * (`Interprete.monteCarlo`, sin efectos) y añade el resumen al MISMO resultado (con sus entradas, para que guardarlo conserve las dependencias).
     */
    fun comprobarMonteCarlo() {
        val inicial = _estado.value
        val texto = inicial.textoSimple ?: return
        val actual = inicial.salidaSimple as? Valor.Incierto ?: return
        observador?.cancel()
        _estado.update { it.copy(monteCarloEnCurso = true, errorMonteCarlo = null) }
        observador = viewModelScope.launch {
            val flujo = ejecutor.lanzar(Trabajo { ctx -> interprete.monteCarlo(texto, ctx) }, sesion.limites, largo = false)
            val r = (flujo.first { it is EstadoTrabajo.Terminado } as EstadoTrabajo.Terminado<Valor>).resultado
            _estado.update { e ->
                when {
                    e.salidaSimple !== actual -> e.copy(monteCarloEnCurso = false) // mientras tanto se calculó otra cosa
                    r is Resultado.Exito -> {
                        val mc = (r.valor as? Valor.Incierto)?.monteCarlo
                        e.copy(salidaSimple = actual.conMonteCarlo(mc), monteCarloEnCurso = false)
                    }
                    r is Resultado.Fallo -> e.copy(monteCarloEnCurso = false, errorMonteCarlo = r.error.mensaje)
                    else -> e.copy(monteCarloEnCurso = false)
                }
            }
        }
    }

    private class VistaSesion(val numero: Int, val ans: Valor?)

    private fun vistaSesion(): VistaSesion {
        val c = interprete.contexto
        return VistaSesion(numero = c.numeroResultados, ans = c.ans)
    }

    companion object {
        const val PASOS_DESHACER = 80
        private val OPERADORES_BINARIOS = setOf("+", "−", "×", "÷", "^")
    }
}
