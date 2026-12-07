package es.rafael.calcnumerica.core.notebook

import es.rafael.calcnumerica.core.plataforma.Volatil
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.InterrupcionCalculo
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.expr.DefinicionGuardada
import es.rafael.calcnumerica.core.expr.Interprete
import es.rafael.calcnumerica.core.expr.ModoAngulo
import es.rafael.calcnumerica.core.expr.Nombres
import es.rafael.calcnumerica.core.expr.Parseo
import es.rafael.calcnumerica.core.expr.Parser
import es.rafael.calcnumerica.core.expr.SentenciaAsignacion
import es.rafael.calcnumerica.core.expr.SentenciaExpresion
import es.rafael.calcnumerica.core.expr.SentenciaFuncion
import es.rafael.calcnumerica.core.expr.referencias
import es.rafael.calcnumerica.core.plot.PlotScene

/** Fase 27I: GRAFICA («f(x); g(x); [a, b]») y METODO («r = raiz(f(x), a, b)», «integral(…)», «minimo(…)», «derivada(f(x), x0)»). */
enum class TipoCelda { EXPRESION, NOTA, GRAFICA, METODO }

/** Una celda tal como la escribe el usuario. [id] es estable mientras la celda exista (no depende de su posición). */
data class CeldaFuente(val id: Long, val tipo: TipoCelda, val texto: String)

/** Lo que muestra una celda. */
sealed interface EstadoCelda {
    data object Nota : EstadoCelda
    data object Vacia : EstadoCelda

    /** Por calcular (un recálculo cancelado deja así lo que no llegó a hacer). */
    data object Pendiente : EstadoCelda

    /** Un valor; [nombre] es la variable que define la celda (`a = …`), o `null` si es una expresión suelta. */
    data class Calculada(val valor: Valor, val nombre: String?) : EstadoCelda

    /** Una función definida (`f(x) = …`); [firma] es `f(x)`. */
    data class Funcion(val firma: String) : EstadoCelda

    data class Fallida(val error: ErrorNumerico) : EstadoCelda

    /** Fase 27I: una gráfica de las expresiones en x sobre su ventana. */
    data class Grafica(val escena: PlotScene, val expresiones: List<String>) : EstadoCelda

    /** Fase 27I: el resultado de un método; [nombre] si la celda lo guarda (`r = raiz(…)`); [errorEstimado] si el método lo da. */
    data class Metodo(val valor: Double, val nombre: String?, val metodo: String, val errorEstimado: Double?) : EstadoCelda
}

/**
 * El cuaderno (SPEC §15): hasta [MAX_CELDAS] celdas de expresiones y notas con **recálculo reactivo por dependencias**.
 *
 * - Cada celda de expresión es UNA sentencia: una expresión (`b + 1`), una variable (`a = 2`) o una función (`f(x) = …`).
 *   Las celdas se evalúan en el orden de sus DEPENDENCIAS, no en el de la pantalla: una celda puede usar un nombre
 *   definido más abajo. Ven además las variables y funciones del proyecto ([sincronizar] `base`), que no pueden redefinir.
 * - [sincronizar] recibe el cuaderno entero, lo compara con el anterior y marca como pendientes solo las celdas
 *   AFECTADAS: las cambiadas y las que usan, directa o indirectamente, un nombre que han definido o dejado de definir.
 *   Mover celdas no recalcula nada.
 * - [recalcular] evalúa las pendientes en orden topológico. Cada variable del cuaderno se guarda con su VALOR (no se
 *   reevalúa su expresión al usarla): por eso recalcular una celda cuesta lo mismo esté donde esté en la cadena.
 * - Ciclos (`a = b`, `b = a`), nombres definidos en dos celdas, `Ans`/`e1…` (dependen del orden de la sesión) y varias
 *   sentencias en una celda son errores de esas celdas; quien use su nombre muestra un error que lo dice.
 * - Cada celda tiene sus propios [Limites] (una celda pesada no impide calcular las demás). Cancelar deja las celdas no
 *   calculadas como [EstadoCelda.Pendiente]; el siguiente [recalcular] las completa.
 *
 * No es seguro entre hilos: quien lo use debe llamarlo siempre desde el mismo hilo (o en serie). [estados] sí se puede
 * leer desde cualquier hilo (es una instantánea inmutable).
 */
class Cuaderno {
    private class Analisis(
        val celda: CeldaFuente,
        /** Nombre que define (válido) o `null`. */
        val define: String?,
        val referencias: Set<String>,
        /** Error que no depende de las demás celdas. */
        val errorPropio: ErrorNumerico?,
        val esFuncion: Boolean,
        val firma: String?,
        /** Fase 27I: las partes ya separadas de una celda de gráfica (expresiones y ventana) o de método (método y argumentos). */
        val partes: List<String> = emptyList(),
        val metodo: String? = null,
    )

    private var contexto = Contexto()
    private var base: List<DefinicionGuardada>? = null
    private var nombresBase: Set<String> = emptySet()
    private var analisis: List<Analisis> = emptyList()
    private var grafo = GrafoDependencias(0, { null }, { emptySet() })
    private var orden: List<Int> = emptyList()
    private var errorDeGrafo: Map<Int, ErrorNumerico> = emptyMap()

    /** Nombres que el cuaderno ha guardado en su contexto (los del proyecto nunca se tocan). */
    private val registrados = HashSet<String>()

    private val _pendientes = LinkedHashSet<Long>()

    /** Las celdas por calcular. */
    val pendientes: Set<Long> get() = _pendientes.toSet()

    /** El estado de cada celda, por su id. */
    @Volatil
    var estados: Map<Long, EstadoCelda> = emptyMap()
        private set

    /**
     * Pone el cuaderno al día con [celdas] (todas, en su orden), las definiciones del proyecto [base] y el [modo] de ángulo.
     * Devuelve los ids que han quedado por recalcular. Más de [MAX_CELDAS] celdas o ids repetidos lanzan
     * [IllegalArgumentException].
     */
    fun sincronizar(celdas: List<CeldaFuente>, base: List<DefinicionGuardada> = emptyList(), modo: ModoAngulo = ModoAngulo.RADIANES): Set<Long> {
        require(celdas.size <= MAX_CELDAS) { "un cuaderno admite como mucho $MAX_CELDAS celdas" }
        require(celdas.map { it.id }.toSet().size == celdas.size) { "ids de celda repetidos" }
        val todoCambia = base != this.base || modo != contexto.modoAngulo
        if (todoCambia) {
            contexto = Contexto().also { it.modoAngulo = modo }
            Interprete(contexto).restaurar(base)
            this.base = base
            nombresBase = base.map { it.nombre }.toSet()
            registrados.clear()
        }
        val anteriores = if (todoCambia) emptyMap() else analisis.associateBy { it.celda.id }
        val nuevos = celdas.map { c -> anteriores[c.id]?.takeIf { it.celda == c } ?: analizar(c) }
        val cambiadas = if (todoCambia) celdas.map { it.id }.toSet() else nuevos.filter { anteriores[it.celda.id]?.celda != it.celda }.map { it.celda.id }.toSet()
        val idsNuevos = celdas.map { it.id }.toSet()
        val nombresCambiados = HashSet<String>()
        for (a in anteriores.values) if (a.celda.id !in idsNuevos || a.celda.id in cambiadas) a.define?.let { nombresCambiados.add(it) }
        for (a in nuevos) if (a.celda.id in cambiadas) a.define?.let { nombresCambiados.add(it) }

        analisis = nuevos
        grafo = GrafoDependencias(nuevos.size, { nuevos[it].define }, { nuevos[it].referencias })
        val ciclos = grafo.enCiclo()
        orden = grafo.ordenTopologico(ciclos.keys)
        errorDeGrafo = buildMap {
            for ((i, ruta) in ciclos) put(i, ErrorNumerico.DependenciaCircular(ruta))
            for ((i, a) in nuevos.withIndex()) if (a.define != null && a.define in grafo.duplicados) {
                put(i, ErrorNumerico.ExpresionInvalida(0, "«${a.define}» se define en más de una celda: deje solo una"))
            }
        }

        val posicion = nuevos.withIndex().associate { (i, a) -> a.celda.id to i }
        val sucias = HashSet<Long>(cambiadas)
        for (i in grafo.afectados(nombresCambiados)) sucias.add(nuevos[i].celda.id)
        // lo que se va a recalcular sale del contexto hasta que se calcule (así nadie usa un valor viejo)
        for (id in sucias) nuevos[posicion.getValue(id)].define?.let { descartar(it) }
        for (nombre in nombresCambiados) descartar(nombre)

        _pendientes.retainAll(idsNuevos)
        val nuevosEstados = HashMap<Long, EstadoCelda>()
        for ((i, a) in nuevos.withIndex()) {
            val id = a.celda.id
            if (id !in sucias && id !in _pendientes) {
                estados[id]?.let { nuevosEstados[id] = it }
                continue
            }
            _pendientes.remove(id)
            nuevosEstados[id] = when {
                a.celda.tipo == TipoCelda.NOTA -> EstadoCelda.Nota
                a.celda.texto.isBlank() -> EstadoCelda.Vacia
                a.errorPropio != null -> EstadoCelda.Fallida(a.errorPropio)
                i in errorDeGrafo -> EstadoCelda.Fallida(errorDeGrafo.getValue(i))
                else -> {
                    _pendientes.add(id)
                    EstadoCelda.Pendiente
                }
            }
        }
        estados = nuevosEstados
        return sucias.filter { it in idsNuevos }.toSet()
    }

    private fun descartar(nombre: String) {
        if (registrados.remove(nombre)) contexto.descartar(nombre)
    }

    /**
     * Calcula las celdas pendientes en el orden de sus dependencias y devuelve sus ids en el orden en que se calcularon.
     * [ctx] sirve para cancelar (y para el límite global); cada celda tiene además sus [limitesCelda]. Si [ctx] se
     * cancela, lanza [InterrupcionCalculo] y lo no calculado queda pendiente.
     */
    fun recalcular(ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados), limitesCelda: Limites = Limites.Predeterminados): List<Long> {
        val hechas = ArrayList<Long>()
        for (i in orden) {
            val a = analisis[i]
            val id = a.celda.id
            if (id !in _pendientes) continue
            ctx.punto()
            val estado = evaluar(a, ctx, limitesCelda)
            _pendientes.remove(id)
            estados = estados + (id to estado)
            hechas.add(id)
        }
        return hechas
    }

    private fun evaluar(a: Analisis, ctx: ContextoCalculo, limitesCelda: Limites): EstadoCelda {
        for (r in a.referencias) {
            if (r in grafo.duplicados) return fallo("usa «$r», que se define en más de una celda")
            val d = grafo.definidor[r] ?: continue
            if (estados[analisis[d].celda.id] is EstadoCelda.Fallida) return fallo("usa «$r», cuya celda tiene un error")
        }
        val interno = ContextoLimitado(limitesCelda, cancelado = { estaCancelado(ctx) })
        if (a.celda.tipo == TipoCelda.GRAFICA) return CeldasEspeciales.grafica(a.partes, contexto, interno).let { r ->
            when (r) { is CeldasEspeciales.Salida.Error -> { if (r.error == ErrorNumerico.Cancelado) ctx.punto(); EstadoCelda.Fallida(r.error) }; is CeldasEspeciales.Salida.Escena -> EstadoCelda.Grafica(r.escena, r.expresiones); else -> error("") }
        }
        if (a.celda.tipo == TipoCelda.METODO) return when (val r = CeldasEspeciales.metodo(checkNotNull(a.metodo), a.partes, contexto, interno)) {
            is CeldasEspeciales.Salida.Error -> {
                if (r.error == ErrorNumerico.Cancelado) ctx.punto()
                if (a.define != null) descartar(a.define)
                EstadoCelda.Fallida(r.error)
            }
            is CeldasEspeciales.Salida.Numero -> {
                if (a.define != null) {
                    contexto.guardarVariable(a.define, Contexto.Constante(Valor.Escalar(r.valor)))
                    registrados.add(a.define)
                }
                EstadoCelda.Metodo(r.valor, a.define, a.metodo, r.errorEstimado)
            }
            else -> error("")
        }
        return when (val r = Interprete(contexto).ejecutar(a.celda.texto, interno, enSesion = false)) {
            is Resultado.Exito -> when {
                a.esFuncion -> {
                    registrados.add(a.define!!)
                    EstadoCelda.Funcion(a.firma!!)
                }
                a.define != null -> {
                    // la variable queda con su VALOR: quien la use no reevalúa su expresión
                    contexto.guardarVariable(a.define, Contexto.Constante(r.valor))
                    registrados.add(a.define)
                    EstadoCelda.Calculada(r.valor, a.define)
                }
                else -> EstadoCelda.Calculada(r.valor, null)
            }
            is Resultado.Fallo -> {
                if (r.error == ErrorNumerico.Cancelado) ctx.punto() // la cancelación es del cálculo entero: se propaga
                if (a.define != null) contexto.descartar(a.define) // por si quedó a medias
                EstadoCelda.Fallida(r.error)
            }
        }
    }

    private fun fallo(detalle: String) = EstadoCelda.Fallida(ErrorNumerico.EvaluacionFallida(0, detalle))

    /** ¿Se ha cancelado [ctx] (o superado su límite)? Consultarlo cuenta como un punto de control suyo. */
    private fun estaCancelado(ctx: ContextoCalculo): Boolean = try {
        ctx.punto()
        false
    } catch (e: InterrupcionCalculo) {
        true
    }

    private fun analizar(c: CeldaFuente): Analisis {
        fun error(e: ErrorNumerico) = Analisis(c, null, emptySet(), e, false, null)
        if (c.tipo == TipoCelda.NOTA || c.texto.isBlank()) return Analisis(c, null, emptySet(), null, false, null)
        if (c.tipo == TipoCelda.GRAFICA) return when (val g = CeldasEspeciales.analizarGrafica(c.texto)) {
            is CeldasEspeciales.Analizada.Error -> error(g.error)
            is CeldasEspeciales.Analizada.Ok -> Analisis(c, null, g.referencias, null, false, null, g.partes)
        }
        if (c.tipo == TipoCelda.METODO) return when (val m = CeldasEspeciales.analizarMetodo(c.texto)) {
            is CeldasEspeciales.Analizada.Error -> error(m.error)
            is CeldasEspeciales.Analizada.Ok -> {
                m.nombre?.let { n ->
                    contexto.motivoNombreInvalido(n)?.let { return error(ErrorNumerico.ExpresionInvalida(0, it)) }
                    if (n in nombresBase) return error(ErrorNumerico.ExpresionInvalida(0, "«$n» ya es un nombre del proyecto: en el cuaderno use otro"))
                }
                Analisis(c, m.nombre, m.referencias, null, false, null, m.partes, m.metodo)
            }
        }
        val sentencias = when (val p = Parser.parsear(c.texto)) {
            is Parseo.Error -> return error(p.error)
            is Parseo.Ok -> p.sentencias
        }
        if (sentencias.size != 1) {
            return error(ErrorNumerico.ExpresionInvalida(sentencias.getOrNull(1)?.pos ?: 0, "una celda admite una sola expresión o definición: use otra celda para cada una"))
        }
        val s = sentencias[0]
        val (define, refs) = when (s) {
            is SentenciaExpresion -> null to s.nodo.referencias()
            is SentenciaAsignacion -> s.nombre to s.nodo.referencias()
            is SentenciaFuncion -> s.nombre to s.cuerpo.referencias(s.parametros.toSet())
        }
        refs.firstOrNull { Nombres.esDeSesion(it) }?.let {
            return error(ErrorNumerico.ExpresionInvalida(s.pos, "en el cuaderno no se usan Ans ni e1, e2…: dé nombre al valor (r = …) y use ese nombre"))
        }
        if (define != null) {
            val pos = (s as? SentenciaAsignacion)?.posNombre ?: (s as SentenciaFuncion).posNombre
            contexto.motivoNombreInvalido(define)?.let { return error(ErrorNumerico.ExpresionInvalida(pos, it)) }
            if (define in nombresBase) {
                val que = if (base.orEmpty().first { it.nombre == define } is DefinicionGuardada.Funcion) "función" else "variable"
                return error(ErrorNumerico.ExpresionInvalida(pos, "«$define» ya es una $que del proyecto: en el cuaderno use otro nombre"))
            }
        }
        val firma = (s as? SentenciaFuncion)?.let { "${it.nombre}(${it.parametros.joinToString(", ")})" }
        return Analisis(c, define, refs, null, s is SentenciaFuncion, firma)
    }

    companion object {
        /** SPEC §15: hasta 250 celdas. */
        const val MAX_CELDAS = 250
    }
}
