package es.rafael.calcnumerica.core.expr

import es.rafael.calcnumerica.core.plataforma.sincronizado
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Trabajo
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.common.ejecutarProtegido

/**
 * Ejecuta lo que se escribe en la calculadora sobre un [Contexto]:
 *
 * - una expresión (`2+3`, `f(3)`), que se guarda como resultado (`Ans`, `e1…`);
 * - una asignación (`b = a^2 + 1`) o una definición de función (`f(x) = x^2 + 1`);
 * - varias separadas por `;` (`a=3; b=a^2+1`): se ejecutan en orden y se devuelve la última.
 *
 * Si una sentencia falla, las anteriores ya ejecutadas se conservan y las siguientes no se ejecutan,
 * igual que si se hubieran escrito por separado. Es seguro llamarlo desde varios hilos (se serializa).
 */
class Interprete(val contexto: Contexto = Contexto()) {

    /**
     * Ejecuta [texto]. Con [enSesion] = `false` (modo simple de la calculadora) el resultado actualiza `Ans` pero no
     * consume un número `e1, e2…`.
     */
    fun ejecutar(texto: String, ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados), enSesion: Boolean = true): Resultado<Valor> =
        sincronizado(contexto) { ejecutarProtegido(Trabajo { c -> ejecutarTexto(texto, c, enSesion) }, ctx) }

    /**
     * Evalúa UNA expresión sin efectos: no toca `Ans`, `e1, e2…` ni las definiciones. Es lo que usan los formularios de los módulos que admiten un
     * vector o una variable de la sesión (fase 17B: los coeficientes de un polinomio).
     */
    fun evaluar(texto: String, ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados)): Resultado<Valor> = sincronizado(contexto) {
        val nodo = when (val parseo = Parser.parsear(texto)) {
            is Parseo.Error -> return@sincronizado Resultado.fallo(parseo.error)
            is Parseo.Ok -> (parseo.sentencias.singleOrNull() as? SentenciaExpresion)?.nodo
                ?: return@sincronizado Resultado.fallo(ErrorNumerico.ExpresionInvalida(0, "se esperaba una sola expresión, sin asignaciones ni definiciones"))
        }
        ejecutarProtegido(
            Trabajo { c ->
                try {
                    Resultado.exito(Evaluador(contexto, c).evaluar(nodo), CriterioParada.MetodoDirecto, MetodoId.EVALUAR_EXPRESION)
                } catch (e: ErrorEvaluacion) {
                    Resultado.fallo(e.error)
                }
            },
            ctx,
        )
    }

    /**
     * Fase 19G: la comprobación de Monte Carlo de la ÚLTIMA sentencia de [texto] (su expresión, o la de la derecha si es una asignación), sin efectos:
     * es `mc(…)` sobre ella, lo que hace el botón «Comprobar con Monte Carlo» de la calculadora. Las sentencias anteriores ya se ejecutaron al calcular.
     */
    fun monteCarlo(texto: String, ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados)): Resultado<Valor> = sincronizado(contexto) {
        val nodo = when (val parseo = Parser.parsear(texto)) {
            is Parseo.Error -> return@sincronizado Resultado.fallo(parseo.error)
            is Parseo.Ok -> when (val s = parseo.sentencias.last()) {
                is SentenciaExpresion -> s.nodo
                is SentenciaAsignacion -> s.nodo
                is SentenciaFuncion -> return@sincronizado Resultado.fallo(ErrorNumerico.ExpresionInvalida(s.pos, "Monte Carlo comprueba un cálculo, no la definición de una función"))
            }
        }
        val llamada = if (nodo is Llamada && nodo.nombre in FuncionesIncertidumbre.NOMBRES) nodo else Llamada(nodo.pos, "mc", listOf(nodo))
        ejecutarProtegido(
            Trabajo { c ->
                try {
                    Resultado.exito(Evaluador(contexto, c).evaluar(llamada), CriterioParada.MetodoDirecto, MetodoId.EVALUAR_EXPRESION)
                } catch (e: ErrorEvaluacion) {
                    Resultado.fallo(e.error)
                }
            },
            ctx,
        )
    }

    /**
     * Ejecuta SOLO definiciones (`nombre = expresión` o `f(x) = …`, separadas por `;`) sin tocar `Ans` ni `e1, e2…`:
     * es lo que usa el gestor de variables y funciones. Devuelve el error (con su posición) o `null` si fue bien.
     */
    fun definir(texto: String, ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados)): ErrorNumerico? =
        sincronizado(contexto) {
            val sentencias = when (val parseo = Parser.parsear(texto)) {
                is Parseo.Error -> return@sincronizado parseo.error
                is Parseo.Ok -> parseo.sentencias
            }
            for (s in sentencias) {
                if (s is SentenciaExpresion) {
                    return@sincronizado ErrorNumerico.ExpresionInvalida(s.pos, "solo se admiten definiciones: nombre = expresión, o f(x) = expresión")
                }
            }
            val resultado = ejecutarProtegido(
                Trabajo { c ->
                    for (s in sentencias) {
                        try {
                            when (s) {
                                is SentenciaAsignacion -> asignar(s, c, enSesion = false, registrar = false)
                                is SentenciaFuncion -> definirFuncion(s)
                                is SentenciaExpresion -> Unit
                            }
                        } catch (e: ErrorEvaluacion) {
                            return@Trabajo Resultado.fallo(e.error)
                        }
                    }
                    Resultado.exito(Valor.Escalar(0.0), CriterioParada.MetodoDirecto, MetodoId.EVALUAR_EXPRESION)
                },
                ctx,
            )
            (resultado as? Resultado.Fallo)?.error
        }

    /**
     * Restaura definiciones guardadas (en cualquier orden: ya se validaron al crearlas, así que no se vuelven a
     * evaluar; las variables vivas se evalúan al usarlas). Devuelve los nombres que no se pudieron restaurar
     * (texto corrupto), que se omiten.
     */
    fun restaurar(definiciones: List<DefinicionGuardada>): List<String> = sincronizado(contexto) {
        val omitidas = ArrayList<String>()
        for (d in definiciones) {
            val ok = when (d) {
                is DefinicionGuardada.VariableFija -> {
                    // un nombre que una fase posterior ha hecho función del lenguaje (gamma, beta, zeta… en la 19D) se conserva: al guardarse era válido
                    val valido = contexto.motivoNombreGuardadoInvalido(d.nombre) == null
                    if (valido) contexto.guardarVariable(d.nombre, Contexto.Constante(d.valor))
                    valido
                }
                is DefinicionGuardada.VariableViva -> restaurarViva(d)
                is DefinicionGuardada.Funcion -> restaurarFuncion(d)
            }
            if (!ok) omitidas.add(d.nombre)
        }
        // un archivo manipulado podría traer ciclos (a = b, b = a): las definiciones que están en un ciclo se descartan
        val enCiclo = contexto.nombresDefinidos().filter { contexto.rutaCircular(it, contexto.referenciasDe(it)) != null }
        for (nombre in enCiclo) {
            contexto.descartar(nombre)
            omitidas.add(nombre)
        }
        omitidas
    }

    private fun restaurarViva(d: DefinicionGuardada.VariableViva): Boolean {
        val s = (Parser.parsear("${d.nombre}=${d.fuente}") as? Parseo.Ok)?.sentencias?.singleOrNull() as? SentenciaAsignacion ?: return false
        if (s.nombre != d.nombre) return false
        contexto.guardarVariable(d.nombre, Contexto.Viva(s.nodo, s.fuente, s.nodo.referencias()))
        return true
    }

    private fun restaurarFuncion(d: DefinicionGuardada.Funcion): Boolean {
        val texto = "${d.nombre}(${d.parametros.joinToString(",")})=${d.cuerpo}"
        val s = (Parser.parsear(texto) as? Parseo.Ok)?.sentencias?.singleOrNull() as? SentenciaFuncion ?: return false
        if (s.nombre != d.nombre) return false
        contexto.guardarFuncion(Contexto.FuncionUsuario(s.nombre, s.parametros, s.cuerpo, s.fuente, s.cuerpo.referencias(s.parametros.toSet())))
        return true
    }

    /**
     * Fase 21A: si la última sentencia de [texto] es una condición (una comparación, `and`, `or`, `not`, `ind` o `isclose`): su 1 o 0 se lee como
     * verdadero o falso.
     */
    fun esLogica(texto: String): Boolean {
        val s = (Parser.parsear(texto) as? Parseo.Ok)?.sentencias?.lastOrNull() ?: return false
        val n = (s as? SentenciaExpresion)?.nodo ?: (s as? SentenciaAsignacion)?.nodo ?: return false
        return n is Comparacion || n is Logico || n is Negacion || (n is Llamada && (n.nombre == "ind" || n.nombre == "isclose") && sincronizado(contexto) { contexto.funcion(n.nombre) } == null)
    }

    /** Valor actual de una variable o función por su nombre, sin tocar el historial; `null` si no existe o falla. */
    fun valorDe(nombre: String): Valor? = sincronizado(contexto) {
        try {
            Evaluador(contexto, ContextoLimitado(Limites.Predeterminados)).evaluar(Identificador(0, nombre))
        } catch (e: ErrorEvaluacion) {
            null
        }
    }

    private fun ejecutarTexto(texto: String, ctx: ContextoCalculo, enSesion: Boolean): Resultado<Valor> {
        val sentencias = when (val parseo = Parser.parsear(texto)) {
            is Parseo.Error -> return Resultado.fallo(parseo.error)
            is Parseo.Ok -> parseo.sentencias
        }
        val evaluacionesIniciales = ctx.evaluaciones
        var ultimo: Valor? = null
        var salida: SalidaMetodo? = null
        val avisos = ArrayList<String>()
        for (s in sentencias) {
            try {
                salidaMetodo = null
                avisosSentencia = emptyList()
                ultimo = ejecutarSentencia(s, ctx, enSesion)
                // fase 19A: si la sentencia ES un método (`solve(…)` o `r = integral(…)`), su error estimado y su método van con el resultado
                val nodo = (s as? SentenciaExpresion)?.nodo ?: (s as? SentenciaAsignacion)?.nodo
                salida = if (nodo is Llamada && nodo.nombre in FuncionesMetodos.NOMBRES) salidaMetodo else null
                avisos.addAll(avisosSentencia)
            } catch (e: ErrorEvaluacion) {
                return Resultado.fallo(e.error, evaluaciones = ctx.evaluaciones - evaluacionesIniciales)
            }
        }
        return Resultado.exito(
            valor = ultimo!!,
            criterioParada = CriterioParada.MetodoDirecto,
            metodo = salida?.metodo ?: MetodoId.EVALUAR_EXPRESION,
            errorEstimado = salida?.error,
            evaluaciones = ctx.evaluaciones - evaluacionesIniciales,
            avisos = avisos.distinct().map { Aviso(CodigoAviso.COMA_FLOTANTE, it) },
        )
    }

    /** Fase 21A: los avisos de la última sentencia evaluada. */
    private var avisosSentencia: List<String> = emptyList()

    /** Lo que dio el método más externo de la última sentencia evaluada (fase 19A). */
    private var salidaMetodo: SalidaMetodo? = null

    private fun ejecutarSentencia(s: Sentencia, ctx: ContextoCalculo, enSesion: Boolean): Valor = when (s) {
        is SentenciaExpresion -> {
            val evaluador = Evaluador(contexto, ctx)
            val v = evaluador.evaluar(s.nodo)
            salidaMetodo = evaluador.ultimaSalidaMetodo
            avisosSentencia = evaluador.avisos.toList()
            if (v !is Valor.FuncionDefinida) contexto.registrar(v, enSesion)
            v
        }
        is SentenciaAsignacion -> asignar(s, ctx, enSesion)
        is SentenciaFuncion -> definirFuncion(s)
    }

    private fun asignar(s: SentenciaAsignacion, ctx: ContextoCalculo, enSesion: Boolean, registrar: Boolean = true): Valor {
        contexto.validarNombreNuevo(s.nombre, s.posNombre, esFuncion = false)?.let { throw ErrorEvaluacion(it) }
        val referencias = s.nodo.referencias()
        contexto.rutaCircular(s.nombre, referencias)?.let { throw ErrorEvaluacion(ErrorNumerico.DependenciaCircular(it)) }
        val evaluador = Evaluador(contexto, ctx)
        val valor0 = evaluador.evaluar(s.nodo) // valida la expresión antes de guardar nada
        salidaMetodo = evaluador.ultimaSalidaMetodo
        avisosSentencia = evaluador.avisos.toList()
        if (valor0 is Valor.FuncionDefinida) falla(s.nodo.pos, "una función no se puede guardar en una variable")
        // fase 19G: si la expresión crea UNA entrada con incertidumbre (x = 9.81±0.02), la entrada se llama como la variable
        val creadas = evaluador.fuentesCreadas
        val valor = if (valor0 is Valor.Incierto && creadas.size == 1) valor0.reetiquetar(creadas[0].id, s.nombre) else valor0
        // con Ans o eN, o si ha sorteado números aleatorios (x = rand()), se guarda el valor del momento: si no, cada uso volvería a sortear; igual si
        // crea entradas con incertidumbre (cada evaluación sería una entrada nueva e independiente: x − x no daría 0) o si es un Monte Carlo
        val instantanea = referencias.any { Nombres.esDeSesion(it) } || evaluador.sorteos > 0 || creadas.isNotEmpty() ||
            (valor as? Valor.Incierto)?.monteCarlo != null
        contexto.guardarVariable(
            s.nombre,
            if (instantanea) Contexto.Constante(valor) else Contexto.Viva(s.nodo, s.fuente, referencias),
        )
        if (registrar) contexto.registrar(valor, enSesion)
        return valor
    }

    private fun definirFuncion(s: SentenciaFuncion): Valor {
        contexto.validarNombreNuevo(s.nombre, s.posNombre, esFuncion = true)?.let { throw ErrorEvaluacion(it) }
        s.parametros.forEachIndexed { k, p ->
            Nombres.motivoReservado(p)?.let { throw ErrorEvaluacion(ErrorNumerico.ExpresionInvalida(s.posParametros[k], it)) }
        }
        val locales = s.parametros.toSet()
        val referencias = s.cuerpo.referencias(locales)
        contexto.rutaCircular(s.nombre, referencias)?.let { throw ErrorEvaluacion(ErrorNumerico.DependenciaCircular(it)) }
        validarCuerpo(s.cuerpo, locales)
        contexto.guardarFuncion(Contexto.FuncionUsuario(s.nombre, s.parametros, s.cuerpo, s.fuente, referencias))
        return Valor.FuncionDefinida(s.nombre, s.parametros, s.fuente)
    }

    // ---------- validación estática del cuerpo de una función ----------

    private fun validarCuerpo(cuerpo: Nodo, locales: Set<String>) {
        cuerpo.recorrerConLigadas { n, ligadas ->
            when (n) {
                is Identificador -> validarIdentificador(n.nombre, n.pos, locales + ligadas)
                is Llamada -> validarLlamada(n, locales + ligadas)
                else -> Unit
            }
        }
    }

    private fun sesionNoPermitida(pos: Int): Nothing = throw ErrorEvaluacion(
        ErrorNumerico.ExpresionInvalida(pos, "las funciones no pueden usar Ans ni e1, e2… (cambian con la sesión)"),
    )

    private fun validarIdentificador(nombre: String, pos: Int, locales: Set<String>) {
        if (nombre in locales) return
        if (Nombres.esDeSesion(nombre)) sesionNoPermitida(pos)
        if (Nombres.esConstante(nombre) || contexto.esDefinido(nombre) || Funciones.existe(nombre)) return
        val sugerencia = Nombres.sugerirProducto(nombre) { it in locales || contexto.variable(it) != null || it == "pi" || it == "e" }
        throw ErrorEvaluacion(ErrorNumerico.NombreNoDefinido(pos, nombre, sugerencia))
    }

    private fun validarLlamada(n: Llamada, locales: Set<String>) {
        val nombre = n.nombre
        if (nombre in locales) return // producto implícito con un parámetro
        if (Nombres.esDeSesion(nombre)) sesionNoPermitida(n.pos)
        contexto.funcion(nombre)?.let { f ->
            if (n.args.size != f.parametros.size) {
                falla(n.pos, "$nombre espera ${if (f.parametros.size == 1) "1 argumento" else "${f.parametros.size} argumentos"}, pero recibió ${n.args.size}")
            }
            return
        }
        Funciones.buscar(nombre)?.let { f ->
            Funciones.comprobarAridad(f, n.args.size, n.pos)
            return
        }
        contexto.programa(nombre)?.let { p -> // fase 27J
            if (n.args.size != p.parametros.size) falla(n.pos, "${p.nombre} espera ${p.parametros.size} argumentos, pero recibió ${n.args.size}")
            return
        }
        if (Nombres.esConstante(nombre) || contexto.variable(nombre) != null) {
            if (n.args.size != 1) falla(n.pos, "«$nombre» es una variable, no una función (para multiplicar usa *)")
            return
        }
        throw ErrorEvaluacion(ErrorNumerico.NombreNoDefinido(n.pos, nombre, null))
    }
}
