package es.rafael.calcnumerica.nativa.dominio

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.plataforma.toDoubleOrNull
import es.rafael.calcnumerica.nativa.ui.estadistica.EntradaEstad
import es.rafael.calcnumerica.nativa.ui.aproximacion.EntradaAprox
import es.rafael.calcnumerica.nativa.ui.aproximacion.InterpreteAprox
import es.rafael.calcnumerica.nativa.ui.edp.EntradaEdp
import es.rafael.calcnumerica.nativa.ui.edp.InterpreteEdp
import es.rafael.calcnumerica.nativa.ui.fourier.EntradaFourier
import es.rafael.calcnumerica.nativa.ui.fourier.InterpreteFourier
import es.rafael.calcnumerica.nativa.ui.series.EntradaSeries
import es.rafael.calcnumerica.nativa.ui.iteraciones.EntradaIteraciones
import es.rafael.calcnumerica.nativa.ui.iteraciones.InterpreteIteraciones
import es.rafael.calcnumerica.nativa.ui.laplace.EntradaLaplace
import es.rafael.calcnumerica.nativa.ui.laplace.InterpreteLaplace
import es.rafael.calcnumerica.nativa.ui.laplace.OperacionLaplace
import es.rafael.calcnumerica.nativa.ui.tabla.EntradaTabla
import es.rafael.calcnumerica.nativa.ui.tabla.InterpreteTabla
import es.rafael.calcnumerica.core.plot.TablaValores
import es.rafael.calcnumerica.nativa.ui.series.InterpreteSeries
import es.rafael.calcnumerica.nativa.ui.estadistica.InterpreteEstad
import es.rafael.calcnumerica.nativa.ui.polinomios.EntradaPolinomios
import es.rafael.calcnumerica.nativa.ui.polinomios.InterpretePoli

import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.common.SumaCompensada
import es.rafael.calcnumerica.core.deriv.Esquema
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.expr.Interprete
import es.rafael.calcnumerica.core.interp.Perdida
import es.rafael.calcnumerica.core.linalg.Thomas
import es.rafael.calcnumerica.core.linalg.TipoNorma
import es.rafael.calcnumerica.core.multi.Coordenadas
import es.rafael.calcnumerica.core.notebook.CeldaFuente
import es.rafael.calcnumerica.core.notebook.Cuaderno
import es.rafael.calcnumerica.core.notebook.EstadoCelda
import es.rafael.calcnumerica.core.notebook.TipoCelda
import es.rafael.calcnumerica.core.plot.Explorador
import es.rafael.calcnumerica.core.roots.ParametrosRaiz
import es.rafael.calcnumerica.core.sparse.TipoPrecondicionador
import es.rafael.calcnumerica.core.units.Conversor
import es.rafael.calcnumerica.core.units.Magnitud
import es.rafael.calcnumerica.nativa.ui.comparaciones.AreaCmp
import es.rafael.calcnumerica.nativa.ui.comparaciones.EntradaCmp
import es.rafael.calcnumerica.nativa.ui.comparaciones.Herramienta
import es.rafael.calcnumerica.nativa.ui.comparaciones.InterpreteCmp
import es.rafael.calcnumerica.nativa.ui.contorno.EntradaCondicion
import es.rafael.calcnumerica.nativa.ui.contorno.EntradaContorno
import es.rafael.calcnumerica.nativa.ui.contorno.InterpreteContorno
import es.rafael.calcnumerica.nativa.ui.contorno.TipoCondicion
import es.rafael.calcnumerica.nativa.ui.conversor.InterpreteConversor
import es.rafael.calcnumerica.nativa.ui.derivadas.EntradaDeriv
import es.rafael.calcnumerica.nativa.ui.derivadas.InterpreteDeriv
import es.rafael.calcnumerica.nativa.ui.dispersos.EntradaDispersa
import es.rafael.calcnumerica.nativa.ui.dispersos.InterpreteDispersos
import es.rafael.calcnumerica.nativa.ui.dispersos.OrigenB
import es.rafael.calcnumerica.nativa.ui.dispersos.TipoEntradaDispersa
import es.rafael.calcnumerica.nativa.ui.dispersos.TipoGeneradorDisperso
import es.rafael.calcnumerica.nativa.ui.edo.EntradaEdo
import es.rafael.calcnumerica.nativa.ui.edo.InterpreteEdo
import es.rafael.calcnumerica.nativa.ui.graficos3d.EntradaTresD
import es.rafael.calcnumerica.nativa.ui.graficos3d.InterpreteTresD
import es.rafael.calcnumerica.nativa.ui.graficos3d.TipoTresD
import es.rafael.calcnumerica.nativa.ui.integrales.EntradaInteg
import es.rafael.calcnumerica.nativa.ui.integrales.InterpreteInteg
import es.rafael.calcnumerica.nativa.ui.interpolacion.EntradaInterp
import es.rafael.calcnumerica.nativa.ui.interpolacion.FuenteDatos
import es.rafael.calcnumerica.nativa.ui.interpolacion.InterpreteInterp
import es.rafael.calcnumerica.nativa.ui.matrices.EntradaMatrices
import es.rafael.calcnumerica.nativa.ui.matrices.GrillaMatriz
import es.rafael.calcnumerica.nativa.ui.matrices.InterpreteMatrices
import es.rafael.calcnumerica.nativa.ui.multiples.EntradaMultiple
import es.rafael.calcnumerica.nativa.ui.multiples.InterpreteMultiple
import es.rafael.calcnumerica.nativa.ui.nolineales.EntradaNoLineal
import es.rafael.calcnumerica.nativa.ui.nolineales.InterpreteNoLineales
import es.rafael.calcnumerica.nativa.ui.optimizacion.EntradaOptimizacion
import es.rafael.calcnumerica.nativa.ui.optimizacion.InterpreteOptimizacion
import es.rafael.calcnumerica.nativa.ui.raices.EntradaLab
import es.rafael.calcnumerica.nativa.ui.raices.EntradaRaices
import es.rafael.calcnumerica.nativa.ui.raices.InterpreteLab
import es.rafael.calcnumerica.nativa.ui.raices.InterpreteRaices
import es.rafael.calcnumerica.nativa.ui.raices.ModoLab

/** Un ejemplo que no se pudo ni plantear (un campo mal escrito en la ficha): es un fallo de la ficha, no del método. */
class EjemploInvalido(mensaje: String) : IllegalArgumentException(mensaje)

/**
 * Calcula el ejemplo de una ficha con el MISMO intérprete que su módulo: los campos de la ficha se vuelcan en la `Entrada…` del módulo (lo
 * que no se da conserva su valor por omisión), se planea con las variables y funciones de [contexto] y se ejecuta. Así el ejemplo de la ficha
 * da exactamente lo que daría el módulo con esos datos, y las pruebas lo comprueban para todas las fichas.
 */
object EjecutorEjemplos {
    private class Campos(private val m: Map<String, String>, private val ficha: MetodoId) {
        operator fun invoke(clave: String, porOmision: String): String = m[clave] ?: porOmision
        fun metodo(clave: String, porOmision: MetodoId): MetodoId = m[clave]?.let { n -> MetodoId.entries.firstOrNull { it.name == n } ?: invalido("método «$n»") } ?: porOmision
        inline fun <reified E : Enum<E>> enum(clave: String, porOmision: E): E =
            m[clave]?.let { n -> enumValues<E>().firstOrNull { it.name == n } ?: invalido("valor «$n» de $clave") } ?: porOmision
        fun invalido(que: String): Nothing = throw EjemploInvalido("ficha $ficha: $que no válido")
    }

    /** Una matriz escrita por filas: «1, 2; 3, 4». */
    private fun grilla(texto: String): GrillaMatriz {
        val filas = texto.split(';').map { f -> f.split(',').map { it.trim() } }
        require(filas.all { it.size == filas[0].size }) { "filas de distinta longitud en «$texto»" }
        return GrillaMatriz(filas.size, filas[0].size, filas.flatten())
    }

    private fun <P> plan(par: Pair<P?, Any?>, ficha: MetodoId): P = par.first ?: throw EjemploInvalido("ficha $ficha: el ejemplo no se puede plantear (${par.second})")

    fun ejecutar(metodo: MetodoId, ejemplo: EjemploFicha, contexto: Contexto, ctx: ContextoCalculo): Resultado<ConSalidas> {
        val c = Campos(ejemplo.campos, metodo)
        val interprete = Interprete(contexto)
        // definiciones previas del ejemplo (una tabla de datos, una variable): en un contexto propio, nunca en el del usuario
        ejemplo.campos["definir"]?.let { d -> interprete.definir(d)?.let { throw EjemploInvalido("ficha $metodo: no se puede definir «$d»: ${it.mensaje}") } }
        return when (ejemplo.modulo) {
            "raices" -> EntradaRaices().let { d ->
                val e = EntradaRaices(
                    funcion = c("funcion", d.funcion), metodo = metodo, a = c("a", d.a), b = c("b", d.b), x0 = c("x0", d.x0), x1 = c("x1", d.x1),
                    derivada = c("derivada", d.derivada), segunda = c("segunda", d.segunda), multiplicidad = c("multiplicidad", d.multiplicidad),
                    tolAbs = c("tolAbs", d.tolAbs), tolRel = c("tolRel", d.tolRel), maxIter = c("maxIter", d.maxIter),
                )
                plan(InterpreteRaices.planear(e, contexto), metodo).resolver(ctx)
            }
            "laboratorio" -> EntradaLab().let { d ->
                val modo = when (metodo) { MetodoId.REGIONES_ATRACCION -> ModoLab.REGIONES; MetodoId.SENSIBILIDAD_RAIZ -> ModoLab.SENSIBILIDAD; else -> ModoLab.COMPARAR }
                val e = EntradaLab(
                    modo = modo, funcion = c("funcion", d.funcion), a = c("a", d.a), b = c("b", d.b), x0 = c("x0", d.x0), metodo = c.metodo("metodo", d.metodo),
                    derivada = c("derivada", d.derivada), puntos = c("puntos", d.puntos), parametro = c("parametro", d.parametro), desde = c("desde", d.desde),
                    hasta = c("hasta", d.hasta), pasos = c("pasos", d.pasos), tolAbs = c("tolAbs", d.tolAbs), tolRel = c("tolRel", d.tolRel), maxIter = c("maxIter", d.maxIter),
                )
                plan(InterpreteLab.planear(e, contexto), metodo).ejecutar(ctx)
            }
            "derivadas" -> EntradaDeriv().let { d ->
                val e = EntradaDeriv(
                    metodo = metodo, funcion = c("funcion", d.funcion), variables = c("variables", d.variables), punto = c("punto", d.punto),
                    respecto = c("respecto", d.respecto), orden = c("orden", d.orden), esquema = c.enum("esquema", Esquema.CENTRADA), precision = c("precision", d.precision),
                    h = c("h", d.h), niveles = c("niveles", d.niveles), tabla = c("tabla", d.tabla), grado = c("grado", d.grado), ventana = c("ventana", d.ventana),
                )
                plan(InterpreteDeriv.planear(e, contexto, interprete::valorDe), metodo).ejecutar(ctx)
            }
            "integrales" -> EntradaInteg().let { d ->
                val e = EntradaInteg(
                    metodo = metodo, funcion = c("funcion", d.funcion), a = c("a", d.a), b = c("b", d.b), n = c("n", d.n), tolAbs = c("tolAbs", d.tolAbs),
                    tolRel = c("tolRel", d.tolRel), maxSubdivisiones = c("maxSubdivisiones", d.maxSubdivisiones), niveles = c("niveles", d.niveles),
                    omega = c("omega", d.omega), seno = c("seno", "${d.seno}") == "true", singular = c("singular", d.singular),
                    puntosEspeciales = c("puntosEspeciales", d.puntosEspeciales), puntosSalida = c("puntosSalida", d.puntosSalida),
                    muestras = c("muestras", d.muestras), semilla = c("semilla", d.semilla), halton = c("halton", "${d.halton}") == "true",
                    peso = es.rafael.calcnumerica.core.quad.PesoGauss.valueOf(c("peso", d.peso.name)), alfa = c("alfa", d.alfa), beta = c("beta", d.beta),
                    nodos = c("nodos", d.nodos), // fase 28B
                )
                plan(InterpreteInteg.planear(e, contexto), metodo).ejecutar(ctx)
            }
            "edo" -> EntradaEdo().let { d ->
                val e = EntradaEdo(
                    metodo = metodo, ecuaciones = c("ecuaciones", d.ecuaciones), iniciales = c("iniciales", d.iniciales), t0 = c("t0", d.t0), t1 = c("t1", d.t1),
                    paso = c("paso", d.paso), rtol = c("rtol", d.rtol), atol = c("atol", d.atol), puntos = c("puntos", d.puntos), evento = c("evento", d.evento),
                    eventoTerminal = c("eventoTerminal", "${d.eventoTerminal}") == "true", base = c.metodo("base", d.base), niveles = c("niveles", d.niveles),
                    esquemas = ejemplo.campos["esquemas"]?.split(',')?.map { n -> MetodoId.valueOf(n.trim()) } ?: d.esquemas,
                    xDesde = c("xDesde", d.xDesde), xHasta = c("xHasta", d.xHasta), yDesde = c("yDesde", d.yDesde), yHasta = c("yHasta", d.yHasta),
                    malla = c("malla", d.malla), isoclinas = c("isoclinas", d.isoclinas), tiempo = c("tiempo", d.tiempo),
                )
                plan(InterpreteEdo.planear(e, contexto), metodo).ejecutar(ctx)
            }
            "contorno" -> EntradaContorno().let { d ->
                fun cond(lado: String, def: EntradaCondicion) = EntradaCondicion(
                    c.enum("${lado}_tipo", def.tipo), c("${lado}_valor", def.valor), c("${lado}_cy", def.cy), c("${lado}_cd", def.cd), c("${lado}_gamma", def.gamma),
                )
                val e = EntradaContorno(
                    metodo = metodo, g = c("g", d.g), p = c("p", d.p), q = c("q", d.q), r = c("r", d.r), a = c("a", d.a), b = c("b", d.b),
                    izquierda = cond("izq", EntradaCondicion(TipoCondicion.DIRICHLET)), derecha = cond("der", EntradaCondicion(TipoCondicion.DIRICHLET)),
                    n = c("n", d.n), rtol = c("rtol", d.rtol), estimacion = c("estimacion", d.estimacion), evaluar = c("evaluar", d.evaluar),
                )
                plan(InterpreteContorno.planear(e, contexto), metodo).ejecutar(ctx)
            }
            "multiples" -> EntradaMultiple().let { d ->
                // Monte Carlo (fase 19F) sirve para dobles y triples: la dimensión es la de los límites del ejemplo
                val dim = if (metodo == MetodoId.MULTI_TRIPLE || (metodo == MetodoId.MULTI_MONTE_CARLO && ejemplo.campos.containsKey("inf3"))) 3 else 2
                val e = EntradaMultiple(
                    dimension = dim, coordenadas = c.enum("coordenadas", Coordenadas.CARTESIANAS), integrando = c("integrando", d.integrando),
                    limites = List(3) { i -> c("inf${i + 1}", "") to c("sup${i + 1}", "") }, puntos = c("puntos", "${d.puntos}").toInt(), tolRel = c("tolRel", d.tolRel),
                    montecarlo = metodo == MetodoId.MULTI_MONTE_CARLO, muestras = c("muestras", d.muestras), semilla = c("semilla", d.semilla),
                    halton = c("halton", "${d.halton}") == "true",
                )
                plan(InterpreteMultiple.planear(e, contexto), metodo).ejecutar(ctx)
            }
            "interpolacion" -> EntradaInterp().let { d ->
                val e = EntradaInterp(
                    metodo = metodo, fuente = FuenteDatos.MANUAL, puntos = c("puntos", d.puntos), evaluar = c("evaluar", d.evaluar),
                    conPesos = c("conPesos", "${d.conPesos}") == "true", grado = c("grado", d.grado), perdida = c.enum("perdida", Perdida.HUBER),
                    modelo = c("modelo", d.modelo), parametros = c("parametros", d.parametros), tolerancia = c("tolerancia", d.tolerancia), maxIteraciones = c("maxIteraciones", d.maxIteraciones),
                    ventana = c("ventana", d.ventana), lambdaAuto = c("lambdaAuto", "${d.lambdaAuto}") == "true", lambda = c("lambda", d.lambda),
                    bases = c("bases", d.bases), robusta = c("robusta", "${d.robusta}") == "true",
                )
                plan(InterpreteInterp.planear(e, contexto, interprete::valorDe), metodo).ejecutar(ctx)
            }
            "optimizacion" -> EntradaOptimizacion().let { d ->
                val e = EntradaOptimizacion(
                    operacion = metodo, funcion = c("funcion", d.funcion), variables = c("variables", d.variables), punto = c("punto", d.punto), a = c("a", d.a), b = c("b", d.b),
                    tolerancia = c("tolerancia", d.tolerancia), maxIteraciones = c("maxIteraciones", d.maxIteraciones), restricciones = c("restricciones", d.restricciones),
                    inferiores = c("inferiores", d.inferiores), superiores = c("superiores", d.superiores), segundaFuncion = c("segundaFuncion", d.segundaFuncion),
                    arranques = c("arranques", d.arranques), semilla = c("semilla", d.semilla), puntos = c("puntos", d.puntos), parametro = c("parametro", d.parametro),
                    p0 = c("p0", d.p0), p1 = c("p1", d.p1), maximizar = c("maximizar", "${d.maximizar}") == "true", libres = c("libres", d.libres),
                    enteras = c("enteras", d.enteras), maxNodos = c("maxNodos", d.maxNodos),
                )
                plan(InterpreteOptimizacion.planear(e, contexto), metodo).ejecutar(ctx)
            }
            "nolineales" -> EntradaNoLineal().let { d ->
                val e = EntradaNoLineal(
                    operacion = metodo, ecuaciones = c("ecuaciones", d.ecuaciones), variables = c("variables", d.variables), punto = c("punto", d.punto),
                    tolerancia = c("tolerancia", d.tolerancia), maxIteraciones = c("maxIteraciones", d.maxIteraciones), parametro = c("parametro", d.parametro),
                    lambda0 = c("lambda0", d.lambda0), lambda1 = c("lambda1", d.lambda1), pasos = c("pasos", d.pasos),
                )
                plan(InterpreteNoLineales.planear(e, contexto), metodo).ejecutar(ctx)
            }
            "dispersos" -> EntradaDispersa().let { d ->
                val e = EntradaDispersa(
                    operacion = metodo, metodoBase = c.metodo("metodoBase", d.metodoBase), tipoEntrada = c.enum("tipoEntrada", d.tipoEntrada),
                    generador = c.enum("generador", d.generador), tamano = c("tamano", d.tamano), peclet = c("peclet", d.peclet), n = c("n", d.n),
                    inferior = c("inferior", d.inferior), diagonal = c("diagonal", d.diagonal), superior = c("superior", d.superior),
                    coo = c("coo", d.coo).replace(";", "\n"), cooFilas = c("cooFilas", d.cooFilas), cooColumnas = c("cooColumnas", d.cooColumnas),
                    origenB = c.enum("origenB", d.origenB), listaB = c("listaB", d.listaB), precondicionador = c.enum("precondicionador", d.precondicionador),
                    tolerancia = c("tolerancia", d.tolerancia), maxIteraciones = c("maxIteraciones", d.maxIteraciones), reinicio = c("reinicio", d.reinicio),
                    numeroAutovalores = c("numeroAutovalores", d.numeroAutovalores), sigma = c("sigma", d.sigma),
                )
                plan(InterpreteDispersos.planear(e, contexto), metodo).ejecutar(ctx) {}
            }
            "matrices" -> EntradaMatrices().let { d ->
                val e = EntradaMatrices(
                    operacion = metodo, a = ejemplo.campos["a"]?.let(::grilla) ?: d.a, b = ejemplo.campos["b"]?.let(::grilla) ?: d.b,
                    exponente = c("exponente", d.exponente), norma = c.enum("norma", TipoNorma.UNO), epsilon = c("epsilon", d.epsilon), semilla = c("semilla", d.semilla),
                    c = ejemplo.campos["x"]?.let(::grilla) ?: d.c, omega = c("omega", d.omega), tolerancia = c("tolerancia", d.tolerancia), maxIteraciones = c("maxIteraciones", d.maxIteraciones),
                )
                plan(InterpreteMatrices.planear(e, contexto, interprete::valorDe), metodo).ejecutar(ctx)
            }
            "comparaciones" -> EntradaCmp().let { d ->
                val herramienta = when (metodo) { MetodoId.ANALISIS_SENSIBILIDAD -> Herramienta.SENSIBILIDAD; MetodoId.LABORATORIO_CONVERGENCIA -> Herramienta.CONVERGENCIA; else -> Herramienta.COMPARAR }
                val e = EntradaCmp(
                    herramienta = herramienta, area = c.enum("area", AreaCmp.RAICES), funcion = c("funcion", d.funcion), a = c("a", d.a), b = c("b", d.b),
                    punto = c("punto", d.punto), ecuacion = c("ecuacion", d.ecuacion), y0 = c("y0", d.y0), t0 = c("t0", d.t0), t1 = c("t1", d.t1), h = c("h", d.h),
                    parametro = c("parametro", d.parametro), desde = c("desde", d.desde), hasta = c("hasta", d.hasta), puntos = c("puntos", d.puntos),
                    metodo = c.metodo("metodo", d.metodo), precision = c("precision", d.precision), niveles = c("niveles", d.niveles), inicial = c("inicial", d.inicial),
                    exacto = c("exacto", d.exacto),
                )
                plan(InterpreteCmp.planear(e, contexto), metodo).ejecutar(ctx)
            }
            "tresd" -> EntradaTresD().let { d ->
                val e = EntradaTresD(
                    tipo = TipoTresD.entries.first { it.metodo == metodo }, funcion = c("funcion", d.funcion),
                    xMin = c("xMin", d.xMin), xMax = c("xMax", d.xMax), yMin = c("yMin", d.yMin), yMax = c("yMax", d.yMax), malla = c("malla", d.malla),
                    fx = c("fx", d.fx), fy = c("fy", d.fy), fz = c("fz", d.fz), t0 = c("t0", d.t0), t1 = c("t1", d.t1), puntos = c("puntos", d.puntos),
                    zMin = c("zMin", d.zMin), zMax = c("zMax", d.zMax), u0 = c("u0", d.u0), u1 = c("u1", d.u1), v0 = c("v0", d.v0), v1 = c("v1", d.v1),
                )
                plan(InterpreteTresD.planear(e, contexto), metodo).second.ejecutar(ctx)
            }
            "conversor" -> {
                val magnitud = c.enum("magnitud", Magnitud.LONGITUD)
                val v = InterpreteConversor.valor(c("valor", "1"), contexto).first ?: c.invalido("valor")
                Conversor.convertir(v, magnitud.unidad(c("de", "")) ?: c.invalido("unidad de origen"), magnitud.unidad(c("a", "")) ?: c.invalido("unidad de destino"))
            }
            "calculadora" -> interprete.ejecutar(c("expresion", ""), ctx, enSesion = false)
            // fase 21D: el laboratorio de coma flotante (número → x; fórmulas → [f1, f2, ref] en el punto; suma → [ingenua, Kahan, Neumaier, exacta])
            "coma_flotante" -> es.rafael.calcnumerica.nativa.ui.comaflotante.EntradaComaFlotante().let { d ->
                val e = d.copy(
                    operacion = c.enum("operacion", d.operacion), x = c("x", d.x), y = c("y", ""), f1 = c("f1", d.f1), f2 = c("f2", d.f2),
                    referencia = c("referencia", d.referencia), punto = c("punto", d.punto), termino = c("termino", d.termino), n = c("n", d.n),
                )
                val valor = when (val s = es.rafael.calcnumerica.nativa.ui.comaflotante.InterpreteComaFlotante.calcular(e, contexto, ctx)) {
                    is es.rafael.calcnumerica.nativa.ui.comaflotante.SalidaComaFlotante.Numero -> Valor.Escalar(s.x.x)
                    is es.rafael.calcnumerica.nativa.ui.comaflotante.SalidaComaFlotante.Formulas -> Valor.Vector(doubleArrayOf(s.enPunto.f1, s.enPunto.f2, s.enPunto.referencia))
                    is es.rafael.calcnumerica.nativa.ui.comaflotante.SalidaComaFlotante.Suma ->
                        Valor.Vector(doubleArrayOf(s.sumas.ingenua, s.sumas.kahan, s.sumas.neumaier, s.sumas.exactaRedondeada))
                    else -> c.invalido("el ejemplo ($s)")
                }
                Resultado.exito(valor, es.rafael.calcnumerica.core.common.CriterioParada.MetodoDirecto, metodo)
            }
            "aproximacion" -> EntradaAprox().let { d ->
                val e = EntradaAprox(
                    metodo = c.enum("metodo", d.metodo), funcion = c("funcion", d.funcion), centro = c("centro", d.centro), a = c("a", d.a), b = c("b", d.b),
                    grado = c("grado", d.grado), l = c("l", d.l), m = c("m", d.m), tolerancia = c("tolerancia", d.tolerancia),
                )
                plan(InterpreteAprox.planear(e, contexto).let { it.first to it.second?.motivo }, metodo).ejecutar(contexto, ctx)
            }
            "edp" -> EntradaEdp().let { d ->
                val e = EntradaEdp(
                    tipo = c.enum("tipo", d.tipo), esquema = c.enum("esquema", d.esquema), coeficiente = c("coeficiente", d.coeficiente), a = c("a", d.a), b = c("b", d.b),
                    c = c("c", d.c), d = c("d", d.d), t = c("t", d.t), inicial = c("inicial", d.inicial), velocidad = c("velocidad", d.velocidad), fuente = c("fuente", d.fuente),
                    fPoisson = c("fPoisson", d.fPoisson), tipoIzq = c.enum("tipoIzq", d.tipoIzq), valorIzq = c("valorIzq", d.valorIzq), tipoDer = c.enum("tipoDer", d.tipoDer),
                    valorDer = c("valorDer", d.valorDer), tipoAbajo = c.enum("tipoAbajo", d.tipoAbajo), valorAbajo = c("valorAbajo", d.valorAbajo),
                    tipoArriba = c.enum("tipoArriba", d.tipoArriba), valorArriba = c("valorArriba", d.valorArriba), nx = c("nx", d.nx), ny = c("ny", d.ny), nt = c("nt", d.nt),
                )
                plan(InterpreteEdp.planear(e, contexto).let { it.first to it.second?.motivo }, metodo).ejecutar(ctx)
            }
            "fourier" -> EntradaFourier().let { d ->
                val e = EntradaFourier(
                    operacion = c.enum("operacion", d.operacion), fuente = c.enum("fuente", d.fuente), funcion = c("funcion", d.funcion), t0 = c("t0", d.t0),
                    fs = c("fs", d.fs), n = c("n", d.n), datos = c("datos", d.datos), fsDatos = c("fsDatos", d.fsDatos), ventana = c.enum("ventana", d.ventana),
                    tipoFiltro = c.enum("tipoFiltro", d.tipoFiltro), f1 = c("f1", d.f1), f2 = c("f2", d.f2),
                    tipoDigital = c.enum("tipoDigital", d.tipoDigital), orden = c("orden", d.orden), familiaIir = c.enum("familiaIir", d.familiaIir), rizado = c("rizado", d.rizado),
                    datos2 = c("datos2", d.datos2), correlacion = c("correlacion", d.correlacion.toString()).toBoolean(), longitud = c("longitud", d.longitud), salto = c("salto", d.salto),
                    ondicula = c.enum("ondicula", d.ondicula), niveles = c("niveles", d.niveles),
                )
                plan(InterpreteFourier.planear(e, interprete).let { it.first to it.second?.motivo }, metodo).ejecutar(ctx)
            }
            "tabla" -> EntradaTabla().let { d ->
                // las funciones van separadas por «;» en la ficha
                val e = EntradaTabla(
                    funciones = c("funciones", "").split(';').map { it.trim() }, desde = c("desde", d.desde), hasta = c("hasta", d.hasta),
                    modo = c.enum("modo", d.modo), paso = c("paso", d.paso), puntos = c("puntos", d.puntos),
                )
                val p = plan(InterpreteTabla.planear(e, contexto).let { it.first to it.second?.motivo }, metodo)
                TablaValores.tabular(p.columnas, p.xs, ctx)
            }
            "iteraciones" -> EntradaIteraciones().let { d ->
                val e = EntradaIteraciones(
                    operacion = c.enum("operacion", d.operacion), funcion = c("funcion", d.funcion), r = c("r", d.r), x0 = c("x0", d.x0), n = c("n", d.n),
                    desde = c("desde", d.desde), hasta = c("hasta", d.hasta), rDesde = c("rDesde", d.rDesde), rHasta = c("rHasta", d.rHasta),
                    valoresR = c("valoresR", d.valoresR), transitorio = c("transitorio", d.transitorio), puntos = c("puntos", d.puntos),
                    coeficientes = c("coeficientes", d.coeficientes), iniciales = c("iniciales", d.iniciales), matriz = c("matriz", d.matriz),
                    vectorX0 = c("vectorX0", d.vectorX0), // fase 28E
                )
                plan(InterpreteIteraciones.planear(e, contexto).let { it.first to it.second?.motivo }, metodo).ejecutar(ctx)
            }
            "laplace" -> EntradaLaplace().let { d ->
                val e = EntradaLaplace(
                    operacion = OperacionLaplace.entries.firstOrNull { it.metodo == metodo } ?: c.invalido("método de Laplace"), modo = c.enum("modo", d.modo),
                    funcion = c("funcion", d.funcion), punto = c("punto", d.punto), desde = c("desde", d.desde), hasta = c("hasta", d.hasta),
                    puntos = c("puntos", d.puntos), sigma = c("sigma", d.sigma), n = c("n", d.n),
                )
                plan(InterpreteLaplace.planear(e, contexto).let { it.first to it.second?.motivo }, metodo).ejecutar(ctx)
            }
            "series" -> EntradaSeries().let { d ->
                val e = EntradaSeries(
                    operacion = c.enum("operacion", d.operacion), termino = c("termino", d.termino), indice = c("indice", d.indice), desde = c("desde", d.desde),
                    hasta = c("hasta", d.hasta), metodo = c.enum("metodo", d.metodo), funcion = c("funcion", d.funcion), punto = c("punto", d.punto),
                    lado = c.enum("lado", d.lado), tolerancia = c("tolerancia", d.tolerancia),
                )
                plan(InterpreteSeries.planear(e, contexto).let { it.first to it.second?.motivo }, metodo).ejecutar(ctx)
            }
            "simplificacion" -> es.rafael.calcnumerica.nativa.ui.simplificacion.EntradaSimplificacion().let { d ->
                val e = es.rafael.calcnumerica.nativa.ui.simplificacion.EntradaSimplificacion(
                    expresion = c("expresion", d.expresion), positivas = c("positivas", d.positivas), noNulas = c("noNulas", d.noNulas), formato = c.enum("formato", d.formato),
                )
                when (val s = es.rafael.calcnumerica.nativa.ui.simplificacion.InterpreteSimplificacion.calcular(e, contexto, ctx)) {
                    is es.rafael.calcnumerica.nativa.ui.simplificacion.SalidaSimplificacion.Terminada -> s.resultado
                    is es.rafael.calcnumerica.nativa.ui.simplificacion.SalidaSimplificacion.ErrorEntrada -> c.invalido("${s.campo}: ${s.motivo}")
                    else -> c.invalido("sin resultado")
                }
            }
            "estadistica" -> EntradaEstad().let { d ->
                val e = EntradaEstad(
                    operacion = c.enum("operacion", d.operacion), datos = c("datos", d.datos), datos2 = c("datos2", d.datos2), distribucion = c.enum("distribucion", d.distribucion),
                    a = c("a", d.a), b = c("b", d.b), x = c("x", d.x), p = c("p", d.p), nivel = c("nivel", d.nivel), mu0 = c("mu0", d.mu0),
                    exitos = c("exitos", d.exitos), n = c("n", d.n), esperados = c("esperados", d.esperados),
                    c = c("c", d.c), estadistico = c.enum("estadistico", d.estadistico), replicas = c("replicas", d.replicas), semilla = c("semilla", d.semilla),
                    tabla = c("tabla", d.tabla), columnaY = c("columnaY", d.columnaY), columnasX = c("columnasX", d.columnasX), grupos = c("grupos", d.grupos),
                )
                plan(InterpreteEstad.planear(e, interprete).let { it.first to it.second?.motivo }, metodo).ejecutar(ctx)
            }
            "polinomios" -> EntradaPolinomios().let { d ->
                val e = EntradaPolinomios(operacion = c.enum("operacion", d.operacion), p = c("p", d.p), q = c("q", d.q), x = c("x", d.x))
                plan(InterpretePoli.planear(e, interprete).let { it.first to it.second?.motivo }, metodo).ejecutar(ctx)
            }
            "explorador" -> {
                val f = InterpreteRaices.compilar(c("funcion", ""), contexto) ?: c.invalido("función")
                val a = c("a", "").toDouble()
                val b = c("b", "").toDouble()
                when (metodo) {
                    MetodoId.EXPLORADOR_EXTREMOS -> Explorador.extremos(f, a, b, ParametrosRaiz(), ctx)
                    MetodoId.EXPLORADOR_INTERSECCIONES -> Explorador.intersecciones(f, InterpreteRaices.compilar(c("funcion2", ""), contexto) ?: c.invalido("función 2"), a, b, ParametrosRaiz(), ctx)
                    else -> Explorador.raices(f, a, b, ParametrosRaiz(), ctx)
                }
            }
            "sturm_liouville" -> es.rafael.calcnumerica.nativa.ui.espectral.EntradaSturmLiouville().let { d ->
                val e = d.copy(p = c("p", d.p), q = c("q", d.q), w = c("w", d.w), a = c("a", d.a), b = c("b", d.b), n = c("n", d.n), k = c("k", d.k))
                val (plan, fallo) = es.rafael.calcnumerica.nativa.ui.espectral.InterpreteSturmLiouville.planear(e, contexto)
                plan?.ejecutar(ctx) ?: c.invalido("${fallo?.campo}: ${fallo?.motivo}")
            }
            "schrodinger" -> es.rafael.calcnumerica.nativa.ui.espectral.EntradaSchrodinger().let { d ->
                val e = d.copy(
                    v = c("v", d.v), masa = c("masa", d.masa), unidades = c.enum("unidades", d.unidades), a = c("a", d.a), b = c("b", d.b),
                    paredA = c("paredA", d.paredA.toString()).toBoolean(), paredB = c("paredB", d.paredB.toString()).toBoolean(), n = c("n", d.n), k = c("k", d.k),
                )
                val (plan, fallo) = es.rafael.calcnumerica.nativa.ui.espectral.InterpreteSchrodinger.planear(e, contexto)
                plan?.ejecutar(ctx) ?: c.invalido("${fallo?.campo}: ${fallo?.motivo}")
            }
            "osciladores" -> es.rafael.calcnumerica.nativa.ui.fisica.EntradaOsciladores().let { d ->
                val e = d.copy(
                    operacion = metodo, tipo = c.enum("tipo", d.tipo), masas = c("masas", d.masas), resortes = c("resortes", d.resortes), amortiguadores = c("amortiguadores", d.amortiguadores),
                    izquierdaFija = c("izquierdaFija", d.izquierdaFija.toString()).toBoolean(), derechaFija = c("derechaFija", d.derechaFija.toString()).toBoolean(),
                    q0 = c("q0", d.q0), v0 = c("v0", d.v0), fuerzas = c("fuerzas", d.fuerzas), t1 = c("t1", d.t1), paso = c("paso", d.paso),
                    f0 = c("f0", d.f0), wDesde = c("wDesde", d.wDesde), wHasta = c("wHasta", d.wHasta), puntos = c("puntos", d.puntos),
                )
                val (plan, fallo) = es.rafael.calcnumerica.nativa.ui.fisica.InterpreteOsc.planear(e, contexto)
                plan?.ejecutar(ctx) ?: c.invalido("${fallo?.campo}: ${fallo?.motivo}")
            }
            "circuitos" -> es.rafael.calcnumerica.nativa.ui.fisica.EntradaCircuitos().let { d ->
                val e = d.copy(
                    operacion = metodo, netlist = c("netlist", d.netlist).replace(";", "\n"), frecuencia = c("frecuencia", d.frecuencia), entrada = c("entrada", d.entrada), salida = c("salida", d.salida),
                    fMin = c("fMin", d.fMin), fMax = c("fMax", d.fMax), puntos = c("puntos", d.puntos), tFinal = c("tFinal", d.tFinal), paso = c("paso", d.paso),
                    desdeContinua = c("desdeContinua", d.desdeContinua.toString()).toBoolean(),
                )
                val (plan, fallo) = es.rafael.calcnumerica.nativa.ui.fisica.InterpreteCirc.planear(e, contexto)
                plan?.ejecutar(ctx) ?: c.invalido("${fallo?.campo}: ${fallo?.motivo}")
            }
            "caos" -> es.rafael.calcnumerica.nativa.ui.caos.EntradaCaos().let { d -> // fase 25G
                val e = d.copy(
                    operacion = es.rafael.calcnumerica.nativa.ui.caos.OperacionCaos.entries.first { it.metodo == metodo },
                    estados = c("estados", d.estados),
                    ecuaciones = c("ecuaciones", d.ecuaciones),
                    inicial = c("inicial", d.inicial),
                    paso = c("paso", d.paso),
                    transitorio = c("transitorio", d.transitorio),
                    tiempo = c("tiempo", d.tiempo),
                    plano = c("plano", d.plano),
                    valorPlano = c("valorPlano", d.valorPlano),
                    a = c("a", d.a),
                    b = c("b", d.b),
                    iteraciones = c("iteraciones", d.iteraciones),
                    x0 = c("x0", d.x0),
                    x1 = c("x1", d.x1),
                    y0 = c("y0", d.y0),
                    y1 = c("y1", d.y1),
                    resolucion = c("resolucion", d.resolucion),
                    maxIter = c("maxIter", d.maxIter),
                    c = c("c", d.c),
                    polinomio = c("polinomio", d.polinomio),
                )
                val (plan, fallo) = es.rafael.calcnumerica.nativa.ui.caos.InterpreteCaos.planear(e, contexto)
                plan?.ejecutar(ctx) ?: c.invalido("${fallo?.campo}: ${fallo?.motivo}")
            }
            "retardos" -> es.rafael.calcnumerica.nativa.ui.retardos.EntradaRetardo().let { d -> // fase 25F
                val e = d.copy(
                    operacion = es.rafael.calcnumerica.nativa.ui.retardos.OperacionRetardo.entries.first { it.metodo == metodo },
                    estados = c("estados", d.estados), deriva = c("deriva", d.deriva), difusion = c("difusion", d.difusion), retardos = c("retardos", d.retardos), historia = c("historia", d.historia),
                    x0 = c("x0", d.x0), t0 = c("t0", d.t0), t1 = c("t1", d.t1), pasos = c("pasos", d.pasos), trayectorias = c("trayectorias", d.trayectorias), semilla = c("semilla", d.semilla),
                )
                val (plan, fallo) = es.rafael.calcnumerica.nativa.ui.retardos.InterpreteRetardo.planear(e, contexto)
                plan?.ejecutar(ctx) ?: c.invalido("${fallo?.campo}: ${fallo?.motivo}")
            }
            "grafos" -> es.rafael.calcnumerica.nativa.ui.grafos.EntradaGrafo().let { d -> // fase 25E
                val e = d.copy(
                    operacion = es.rafael.calcnumerica.nativa.ui.grafos.OperacionGrafo.entries.first { it.metodo == metodo },
                    aristas = c("aristas", d.aristas).replace(";", "\n"), dirigido = c("dirigido", d.dirigido.toString()).toBoolean(), origen = c("origen", d.origen), destino = c("destino", d.destino),
                    matriz = c("matriz", d.matriz).replace(";", "\n"), inicial = c("inicial", d.inicial), pasos = c("pasos", d.pasos),
                )
                val (plan, fallo) = es.rafael.calcnumerica.nativa.ui.grafos.InterpreteGrafo.planear(e, contexto)
                plan?.ejecutar() ?: c.invalido("${fallo?.campo}: ${fallo?.motivo}")
            }
            "algebra_poli" -> es.rafael.calcnumerica.nativa.ui.algebrapoli.EntradaAlgebraPoli().let { d -> // fase 27A
                val e = d.copy(
                    operacion = es.rafael.calcnumerica.nativa.ui.algebrapoli.OperacionAlgebraPoli.entries.first { it.metodo == metodo },
                    expresion = c("expresion", d.expresion),
                    segunda = c("segunda", d.segunda),
                    variable = c("variable", d.variable),
                )
                val (plan, fallo) = es.rafael.calcnumerica.nativa.ui.algebrapoli.InterpreteAlgebraPoli.planear(e)
                plan?.ejecutar() ?: c.invalido("${fallo?.campo}: ${fallo?.motivo}")
            }
            "primitivas" -> es.rafael.calcnumerica.nativa.ui.primitivas.EntradaPrimitiva().let { d -> // fase 27B
                val e = d.copy(
                    funcion = c("funcion", d.funcion),
                    variable = c("variable", d.variable),
                    positiva = c("positiva", d.positiva.toString()).toBoolean(),
                    a = c("a", d.a),
                    b = c("b", d.b),
                )
                val (plan, fallo) = es.rafael.calcnumerica.nativa.ui.primitivas.InterpretePrimitiva.planear(e, contexto)
                plan?.ejecutar(ctx) ?: c.invalido("${fallo?.campo}: ${fallo?.motivo}")
            }
            "edo_exacta" -> es.rafael.calcnumerica.nativa.ui.edoexacta.EntradaEdoExacta().let { d -> // fase 27C
                val e = d.copy(
                    ecuacion = c("ecuacion", d.ecuacion),
                    tiempo = c("tiempo", d.tiempo),
                    incognita = c("incognita", d.incognita),
                    t0 = c("t0", d.t0),
                    valores = c("valores", d.valores),
                )
                val (plan, fallo) = es.rafael.calcnumerica.nativa.ui.edoexacta.InterpreteEdoExacta.planear(e, contexto)
                plan?.ejecutar(ctx) ?: c.invalido("${fallo?.campo}: ${fallo?.motivo}")
            }
            "ecuaciones_integrales" -> es.rafael.calcnumerica.nativa.ui.integralesecuaciones.EntradaEcIntegral().let { d -> // fase 27D
                val e = d.copy(
                    operacion = es.rafael.calcnumerica.nativa.ui.integralesecuaciones.OperacionEcIntegral.entries.first { it.metodo == metodo },
                    f = c("f", d.f),
                    nucleo = c("nucleo", d.nucleo),
                    lambda = c("lambda", d.lambda),
                    a = c("a", d.a),
                    b = c("b", d.b),
                    cuantos = c("cuantos", d.cuantos),
                )
                val (plan, fallo) = es.rafael.calcnumerica.nativa.ui.integralesecuaciones.InterpreteEcIntegral.planear(e, contexto)
                plan?.ejecutar(ctx) ?: c.invalido("${fallo?.campo}: ${fallo?.motivo}")
            }
            "multivariante" -> es.rafael.calcnumerica.nativa.ui.multivariante.EntradaMultivariante().let { d -> // fase 27E
                val e = d.copy(
                    operacion = es.rafael.calcnumerica.nativa.ui.multivariante.OperacionMultivariante.entries.first { it.metodo == metodo },
                    datos = c("datos", d.datos),
                    estandarizar = c("estandarizar", d.estandarizar.toString()).toBoolean(),
                    k = c("k", d.k),
                    semilla = c("semilla", d.semilla),
                    grado = c("grado", d.grado),
                )
                val (plan, fallo) = es.rafael.calcnumerica.nativa.ui.multivariante.InterpreteMultivariante.planear(e, contexto)
                plan?.ejecutar(ctx) ?: c.invalido("${fallo?.campo}: ${fallo?.motivo}")
            }
            "combinatoria" -> es.rafael.calcnumerica.nativa.ui.combinatoria.EntradaCombinatoria().let { d -> // fase 27F
                val e = d.copy(
                    operacion = es.rafael.calcnumerica.nativa.ui.combinatoria.OperacionCombinatoria.entries.first { it.metodo == metodo },
                    matriz = c("matriz", d.matriz),
                    vector1 = c("vector1", d.vector1),
                    vector2 = c("vector2", d.vector2),
                    igualdades = c("igualdades", d.igualdades),
                    desigualdades = c("desigualdades", d.desigualdades),
                    maximizar = c("maximizar", d.maximizar.toString()).toBoolean(),
                )
                val (plan, fallo) = es.rafael.calcnumerica.nativa.ui.combinatoria.InterpreteCombinatoria.planear(e, contexto)
                plan?.ejecutar(ctx) ?: c.invalido("${fallo?.campo}: ${fallo?.motivo}")
            }
            "programas" -> es.rafael.calcnumerica.nativa.ui.programas.EntradaProgramas().let { d -> // fase 27J
                val e = d.copy(
                    fuente = c("fuente", d.fuente),
                    argumentos = c("argumentos", d.argumentos),
                    pasoAPaso = c("pasoAPaso", d.pasoAPaso.toString()).toBoolean(),
                )
                val (plan, fallo) = es.rafael.calcnumerica.nativa.ui.programas.InterpreteProgramas.planear(e, contexto)
                plan?.ejecutar(ctx) ?: c.invalido("${fallo?.campo}: ${fallo?.motivo}")
            }
            "que_numero" -> es.rafael.calcnumerica.nativa.ui.quenumero.EntradaQueNumero().let { d -> // fase 25D
                val e = d.copy(numero = c("numero", d.numero), cifras = c("cifras", d.cifras))
                val (plan, fallo) = es.rafael.calcnumerica.nativa.ui.quenumero.InterpreteQueNumero.planear(e, contexto)
                plan?.ejecutar(ctx) ?: c.invalido("${fallo?.campo}: ${fallo?.motivo}")
            }
            "compleja" -> es.rafael.calcnumerica.nativa.ui.compleja.EntradaCompleja().let { d -> // fase 25C
                val e = d.copy(
                    operacion = es.rafael.calcnumerica.nativa.ui.compleja.OperacionCompleja.entries.first { it.metodo == metodo }, tipo = c.enum("tipo", d.tipo),
                    funcion = c("funcion", d.funcion), centro = c("centro", d.centro), radio = c("radio", d.radio), x0 = c("x0", d.x0), x1 = c("x1", d.x1), y0 = c("y0", d.y0), y1 = c("y1", d.y1),
                    curva = c("curva", d.curva), tA = c("tA", d.tA), tB = c("tB", d.tB), punto = c("punto", d.punto), r = c("r", d.r),
                )
                val (plan, fallo) = es.rafael.calcnumerica.nativa.ui.compleja.InterpreteCompleja.planear(e, contexto)
                plan?.ejecutar(ctx) ?: c.invalido("${fallo?.campo}: ${fallo?.motivo}")
            }
            "vectorial" -> es.rafael.calcnumerica.nativa.ui.vectorial.EntradaVectorial().let { d -> // fase 25B
                val e = d.copy(
                    operacion = c.enum("operacion", es.rafael.calcnumerica.nativa.ui.vectorial.OperacionVectorial.entries.first { it.metodo == metodo }),
                    funcion = c("funcion", d.funcion), campo = c("campo", d.campo), punto = c("punto", d.punto), curva = c("curva", d.curva), tA = c("tA", d.tA), tB = c("tB", d.tB),
                    superficie = c("superficie", d.superficie), uA = c("uA", d.uA), uB = c("uB", d.uB), vA = c("vA", d.vA), vB = c("vB", d.vB),
                    coordenadas = c.enum("coordenadas", d.coordenadas), limites = List(3) { i -> c("inf${i + 1}", d.limites[i].first) to c("sup${i + 1}", d.limites[i].second) },
                    cajaMin = c("cajaMin", d.cajaMin), cajaMax = c("cajaMax", d.cajaMax),
                )
                val (plan, fallo) = es.rafael.calcnumerica.nativa.ui.vectorial.InterpreteVectorial.planear(e, contexto)
                plan?.ejecutar(ctx) ?: c.invalido("${fallo?.campo}: ${fallo?.motivo}")
            }
            "calor_fisico" -> es.rafael.calcnumerica.nativa.ui.fisica.EntradaCalor().let { d ->
                val e = d.copy(
                    l = c("l", d.l), k = c("k", d.k), rho = c("rho", d.rho), c = c("c", d.c), kelvin = c("kelvin", d.kelvin.toString()).toBoolean(), inicial = c("inicial", d.inicial), fuente = c("fuente", d.fuente),
                    izqTipo = c.enum("izqTipo", d.izqTipo), izqValor = c("izqValor", d.izqValor), izqH = c("izqH", d.izqH), izqTInf = c("izqTInf", d.izqTInf), izqEps = c("izqEps", d.izqEps),
                    derTipo = c.enum("derTipo", d.derTipo), derValor = c("derValor", d.derValor), derH = c("derH", d.derH), derTInf = c("derTInf", d.derTInf), derEps = c("derEps", d.derEps),
                    tFinal = c("tFinal", d.tFinal), nx = c("nx", d.nx), nt = c("nt", d.nt), crankNicolson = c("crankNicolson", d.crankNicolson.toString()).toBoolean(),
                )
                val (plan, fallo) = es.rafael.calcnumerica.nativa.ui.fisica.InterpreteCalor.planear(e, contexto)
                plan?.ejecutar(ctx) ?: c.invalido("${fallo?.campo}: ${fallo?.motivo}")
            }
            "opciones" -> {
                // fase 26P: «Opciones» es una operación de Finanzas, que no usa el contrato Resultado; la ficha llama al motor directamente
                fun n(clave: String, defecto: String) = c(clave, defecto).trim().toDoubleOrNull() ?: c.invalido("número en «$clave»")
                val o = es.rafael.calcnumerica.core.finance.Opcion(
                    n("spot", "100"), n("strike", "100"), n("tasa", "5") / 100, n("volatilidad", "20") / 100, n("vencimiento", "1"),
                    call = c("call", "true").toBoolean(), americana = c("americana", "false").toBoolean(),
                )
                es.rafael.calcnumerica.core.finance.Opciones.valorar(o, n("pasos", "1000").toInt(), n("simulaciones", "0").toInt(), n("semilla", "1").toLong(), null, ctx)
            }
            "tuberias" -> es.rafael.calcnumerica.nativa.ui.fisica.EntradaTuberias().let { d ->
                val e = d.copy(
                    operacion = metodo, diametro = c("diametro", d.diametro), rugosidad = c("rugosidad", d.rugosidad), caudal = c("caudal", d.caudal),
                    viscosidad = c("viscosidad", d.viscosidad), longitud = c("longitud", d.longitud), densidad = c("densidad", d.densidad),
                    nudos = c("nudos", d.nudos).replace("|", "\n"), tramos = c("tramos", d.tramos).replace("|", "\n"),
                )
                val (plan, fallo) = es.rafael.calcnumerica.nativa.ui.fisica.InterpreteTub.planear(e, contexto)
                plan?.ejecutar(ctx) ?: c.invalido("${fallo?.campo}: ${fallo?.motivo}")
            }
            "schrodinger_tiempo" -> es.rafael.calcnumerica.nativa.ui.fisica.EntradaSchrodingerTiempo().let { d ->
                val e = d.copy(
                    potencial = c("potencial", d.potencial), masa = c("masa", d.masa), a = c("a", d.a), b = c("b", d.b), n = c("n", d.n), x0 = c("x0", d.x0),
                    sigma0 = c("sigma0", d.sigma0), k0 = c("k0", d.k0), dt = c("dt", d.dt), tFinal = c("tFinal", d.tFinal),
                    absorbente = c("absorbente", d.absorbente.toString()).toBoolean(), umbral = c("umbral", d.umbral),
                )
                val (plan, fallo) = es.rafael.calcnumerica.nativa.ui.fisica.InterpreteSchT.planear(e, contexto)
                plan?.ejecutar(ctx) ?: c.invalido("${fallo?.campo}: ${fallo?.motivo}")
            }
            "neuronas" -> es.rafael.calcnumerica.nativa.ui.bio.EntradaNeuronas().let { d ->
                val e = d.copy(
                    operacion = metodo, modo = c.enum("modo", d.modo), corriente = c("corriente", d.corriente), tFinal = c("tFinal", d.tFinal),
                    iMin = c("iMin", d.iMin), iMax = c("iMax", d.iMax), puntos = c("puntos", d.puntos),
                )
                val (plan, fallo) = es.rafael.calcnumerica.nativa.ui.bio.InterpreteNeu.planear(e, contexto)
                plan?.ejecutar(ctx) ?: c.invalido("${fallo?.campo}: ${fallo?.motivo}")
            }
            "enzimas" -> es.rafael.calcnumerica.nativa.ui.bio.EntradaEnzimas().let { d ->
                val e = d.copy(
                    operacion = metodo, modelo = c.enum("modelo", d.modelo), datos = c("datos", d.datos).replace(";", "\n"), dosis = c("dosis", d.dosis).replace(";", "\n"),
                    nivel = c("nivel", d.nivel),
                )
                val (plan, fallo) = es.rafael.calcnumerica.nativa.ui.bio.InterpreteEnz.planear(e, contexto)
                plan?.ejecutar(ctx) ?: c.invalido("${fallo?.campo}: ${fallo?.motivo}")
            }
            "acido_base" -> es.rafael.calcnumerica.nativa.ui.quimica.EntradaAcidoBase().let { d ->
                val e = d.copy(
                    operacion = metodo, componentes = c("componentes", d.componentes).replace(";", "\n"), titulante = c("titulante", d.titulante),
                    v0 = c("v0", d.v0), vFinal = c("vFinal", d.vFinal), puntos = c("puntos", d.puntos), pKw = c("pKw", d.pKw),
                )
                val (plan, fallo) = es.rafael.calcnumerica.nativa.ui.quimica.InterpreteAB.planear(e, contexto)
                plan?.ejecutar(ctx) ?: c.invalido("${fallo?.campo}: ${fallo?.motivo}")
            }
            "farmacocinetica" -> es.rafael.calcnumerica.nativa.ui.bio.EntradaFarmaco().let { d ->
                val e = d.copy(
                    operacion = metodo, modelo = c.enum("modelo", d.modelo), via = c.enum("via", d.via), cantidad = c("cantidad", d.cantidad), duracion = c("duracion", d.duracion),
                    nDosis = c("nDosis", d.nDosis), intervalo = c("intervalo", d.intervalo), k10 = c("k10", d.k10), v = c("v", d.v), k12 = c("k12", d.k12), k21 = c("k21", d.k21),
                    ka = c("ka", d.ka), f = c("f", d.f), tFinal = c("tFinal", d.tFinal), datos = c("datos", d.datos).replace(";", "\n"), nivel = c("nivel", d.nivel),
                )
                val (plan, fallo) = es.rafael.calcnumerica.nativa.ui.bio.InterpretePK.planear(e, contexto)
                plan?.ejecutar(ctx) ?: c.invalido("${fallo?.campo}: ${fallo?.motivo}")
            }
            "cinetica_quimica" -> es.rafael.calcnumerica.nativa.ui.quimica.EntradaCinetica().let { d ->
                val e = d.copy(
                    operacion = metodo, mecanismo = c("mecanismo", d.mecanismo).replace(";", "\n"), parametros = c("parametros", d.parametros), iniciales = c("iniciales", d.iniciales),
                    tFinal = c("tFinal", d.tFinal), puntos = c("puntos", d.puntos), metodo = c.enum("integrador", d.metodo), logaritmico = c("logaritmico", d.logaritmico.toString()).toBoolean(),
                    intermedias = c("intermedias", d.intermedias), ajustar = c("ajustar", d.ajustar), observadas = c("observadas", d.observadas),
                    datos = c("datos", d.datos).replace(";", "\n"), realizaciones = c("realizaciones", d.realizaciones), semilla = c("semilla", d.semilla), nivel = c("nivel", d.nivel),
                )
                val (plan, fallo) = es.rafael.calcnumerica.nativa.ui.quimica.InterpreteCin.planear(e, contexto)
                plan?.ejecutar(ctx) ?: c.invalido("${fallo?.campo}: ${fallo?.motivo}")
            }
            "optica" -> es.rafael.calcnumerica.nativa.ui.fisica.EntradaOptica().let { d ->
                val e = d.copy(
                    operacion = metodo, elementos = c("elementos", d.elementos).replace(";", "\n"), objeto = c("objeto", d.objeto), altura = c("altura", d.altura),
                    indices = c("indices", d.indices), angulo = c("angulo", d.angulo), abertura = c.enum("abertura", d.abertura), a = c("a", d.a), d = c("d", d.d), n = c("n", d.n),
                    lambda = c("lambda", d.lambda), maximo = c("maximo", d.maximo), tramos = c("tramos", d.tramos), z = c("z", d.z), xMin = c("xMin", d.xMin), xMax = c("xMax", d.xMax),
                )
                val (plan, fallo) = es.rafael.calcnumerica.nativa.ui.fisica.InterpreteOpt.planear(e, contexto)
                plan?.ejecutar(ctx) ?: c.invalido("${fallo?.campo}: ${fallo?.motivo}")
            }
            "termodinamica" -> es.rafael.calcnumerica.nativa.ui.fisica.EntradaTermo().let { d ->
                val e = d.copy(
                    operacion = metodo, ecuacion = c.enum("ecuacion", d.ecuacion), a = c("a", d.a), b = c("b", d.b), temperaturas = c("temperaturas", d.temperaturas),
                    vMin = c("vMin", d.vMin), vMax = c("vMax", d.vMax), ciclo = c.enum("ciclo", d.ciclo), gamma = c("gamma", d.gamma), n = c("n", d.n), tc = c("tc", d.tc), tf = c("tf", d.tf),
                    v1 = c("v1", d.v1), v2 = c("v2", d.v2), t1 = c("t1", d.t1), r = c("r", d.r), t3 = c("t3", d.t3), rc = c("rc", d.rc), rp = c("rp", d.rp),
                    pInicial = c("pInicial", d.pInicial), vInicial = c("vInicial", d.vInicial), procesos = c("procesos", d.procesos).replace(";", "\n"),
                )
                val (plan, fallo) = es.rafael.calcnumerica.nativa.ui.fisica.InterpreteTm.planear(e, contexto)
                plan?.ejecutar(ctx) ?: c.invalido("${fallo?.campo}: ${fallo?.motivo}")
            }
            "reaccion_difusion" -> es.rafael.calcnumerica.nativa.ui.bio.EntradaRD().let { d ->
                val e = d.copy(
                    operacion = metodo, modelo = c.enum("modelo", d.modelo), parametros = c("parametros", d.parametros), du = c("du", d.du), dv = c("dv", d.dv), f = c("f", d.f), g = c("g", d.g),
                    dosD = c("dosD", d.dosD.toString()).toBoolean(), periodico = c("periodico", d.periodico.toString()).toBoolean(), celdas = c("celdas", d.celdas), longitud = c("longitud", d.longitud),
                    dt = c("dt", d.dt), tFinal = c("tFinal", d.tFinal), fotogramas = c("fotogramas", d.fotogramas), semilla = c("semilla", d.semilla),
                )
                val (plan, fallo) = es.rafael.calcnumerica.nativa.ui.bio.InterpreteRD.planear(e, contexto)
                plan?.ejecutar(ctx) ?: c.invalido("${fallo?.campo}: ${fallo?.motivo}")
            }
            "fisica_estadistica" -> es.rafael.calcnumerica.nativa.ui.fisica.EntradaMC().let { d ->
                val e = d.copy(
                    operacion = metodo, lado = c("lado", d.lado), temperatura = c("temperatura", d.temperatura), campo = c("campo", d.campo), barridos = c("barridos", d.barridos),
                    dinamica = c.enum("dinamica", d.dinamica), fotogramas = c("fotogramas", d.fotogramas), semilla = c("semilla", d.semilla), tMin = c("tMin", d.tMin), tMax = c("tMax", d.tMax),
                    nT = c("nT", d.nT), termalizacion = c("termalizacion", d.termalizacion), medida = c("medida", d.medida), dimension = c("dimension", d.dimension), pasos = c("pasos", d.pasos),
                    caminantes = c("caminantes", d.caminantes), p = c("p", d.p), replicas = c("replicas", d.replicas), pMin = c("pMin", d.pMin), pMax = c("pMax", d.pMax), puntos = c("puntos", d.puntos),
                )
                val (plan, fallo) = es.rafael.calcnumerica.nativa.ui.fisica.InterpreteMC.planear(e, contexto)
                plan?.ejecutar(ctx) ?: c.invalido("${fallo?.campo}: ${fallo?.motivo}")
            }
            "genetica" -> es.rafael.calcnumerica.nativa.ui.bio.EntradaGenetica().let { d ->
                val e = d.copy(
                    operacion = metodo, nAA = c("nAA", d.nAA), nAa = c("nAa", d.nAa), naa = c("naa", d.naa), p0 = c("p0", d.p0), eficacias = c("eficacias", d.eficacias),
                    mu = c("mu", d.mu), nu = c("nu", d.nu), generaciones = c("generaciones", d.generaciones), n = c("n", d.n), replicas = c("replicas", d.replicas), semilla = c("semilla", d.semilla),
                )
                val (plan, fallo) = es.rafael.calcnumerica.nativa.ui.bio.InterpreteGen.planear(e, contexto)
                plan?.ejecutar(ctx) ?: c.invalido("${fallo?.campo}: ${fallo?.motivo}")
            }
            "electrostatica" -> es.rafael.calcnumerica.nativa.ui.fisica.EntradaElectrostatica().let { d ->
                val e = d.copy(
                    operacion = metodo, cargas = c("cargas", d.cargas).replace(";", "\n"), hilos = c("hilos", d.hilos).replace(";", "\n"),
                    corrientes = c("corrientes", d.corrientes).replace(";", "\n"), conductores = c("conductores", d.conductores).replace(";", "\n"),
                    vista = c("vista", d.vista), punto = c("punto", d.punto), circulo = c("circulo", d.circulo), celdas = c("celdas", d.celdas), lineas = c("lineas", d.lineas),
                )
                val (plan, fallo) = es.rafael.calcnumerica.nativa.ui.fisica.InterpreteElec.planear(e, contexto)
                plan?.ejecutar(ctx) ?: c.invalido("${fallo?.campo}: ${fallo?.motivo}")
            }
            "mecanica" -> es.rafael.calcnumerica.nativa.ui.fisica.EntradaMecanica().let { d ->
                val e = d.copy(
                    operacion = metodo, gravedad = c("gravedad", d.gravedad), longitud = c("longitud", d.longitud), amplitud = c("amplitud", d.amplitud),
                    m1 = c("m1", d.m1), m2 = c("m2", d.m2), l1 = c("l1", d.l1), l2 = c("l2", d.l2), theta1 = c("theta1", d.theta1), theta2 = c("theta2", d.theta2),
                    omega1 = c("omega1", d.omega1), omega2 = c("omega2", d.omega2), tFinal = c("tFinal", d.tFinal), paso = c("paso", d.paso), delta = c("delta", d.delta),
                    v0 = c("v0", d.v0), angulo = c("angulo", d.angulo), rozamiento = c.enum("rozamiento", d.rozamiento), k = c("k", d.k),
                )
                val (plan, fallo) = es.rafael.calcnumerica.nativa.ui.fisica.InterpreteMec.planear(e, contexto)
                plan?.ejecutar(ctx) ?: c.invalido("${fallo?.campo}: ${fallo?.motivo}")
            }
            "crecimiento" -> es.rafael.calcnumerica.nativa.ui.bio.EntradaCrecimiento().let { d ->
                val e = d.copy(
                    operacion = metodo, exponencial = c("exponencial", d.exponencial.toString()).toBoolean(), logistico = c("logistico", d.logistico.toString()).toBoolean(),
                    gompertz = c("gompertz", d.gompertz.toString()).toBoolean(), richards = c("richards", d.richards.toString()).toBoolean(),
                    n0 = c("n0", d.n0), r = c("r", d.r), k = c("k", d.k), nu = c("nu", d.nu), tFinal = c("tFinal", d.tFinal), puntos = c("puntos", d.puntos),
                    datos = c("datos", d.datos).replace(";", "\n"), nivel = c("nivel", d.nivel),
                    fecundidades = c("fecundidades", d.fecundidades), supervivencias = c("supervivencias", d.supervivencias),
                    matrizLeslie = c("matrizLeslie", d.matrizLeslie).replace(";", "\n"), poblacion = c("poblacion", d.poblacion), generaciones = c("generaciones", d.generaciones),
                )
                val (plan, fallo) = es.rafael.calcnumerica.nativa.ui.bio.InterpreteCrec.planear(e, contexto)
                plan?.ejecutar(ctx) ?: c.invalido("${fallo?.campo}: ${fallo?.motivo}")
            }
            "ecologia" -> es.rafael.calcnumerica.nativa.ui.bio.EntradaEcologia().let { d ->
                val e = d.copy(
                    operacion = metodo, tipo = c.enum("tipo", d.tipo), parametros = c("parametros", d.parametros), ecuaciones = c("ecuaciones", d.ecuaciones).replace(";", "\n"),
                    x0 = c("x0", d.x0), t1 = c("t1", d.t1), parametroBarrido = c("parametroBarrido", d.parametroBarrido), desde = c("desde", d.desde), hasta = c("hasta", d.hasta),
                    puntos = c("puntos", d.puntos), medida = c.enum("medida", d.medida),
                )
                val (plan, fallo) = es.rafael.calcnumerica.nativa.ui.bio.InterpreteEco.planear(e, contexto)
                plan?.ejecutar(ctx) ?: c.invalido("${fallo?.campo}: ${fallo?.motivo}")
            }
            "epidemias" -> es.rafael.calcnumerica.nativa.ui.bio.EntradaEpidemia().let { d ->
                val e = d.copy(
                    operacion = metodo, tipo = c.enum("tipo", d.tipo), vital = c("vital", d.vital.toString()).toBoolean(), parametros = c("parametros", d.parametros), n = c("n", d.n),
                    iniciales = c("iniciales", d.iniciales), intervenciones = c("intervenciones", d.intervenciones).replace(";", "\n"), reacciones = c("reacciones", d.reacciones).replace(";", "\n"),
                    t1 = c("t1", d.t1), realizaciones = c("realizaciones", d.realizaciones), semilla = c("semilla", d.semilla), parametroBarrido = c("parametroBarrido", d.parametroBarrido),
                    desde = c("desde", d.desde), hasta = c("hasta", d.hasta), puntos = c("puntos", d.puntos), medida = c.enum("medida", d.medida),
                )
                val (plan, fallo) = es.rafael.calcnumerica.nativa.ui.bio.InterpreteEpi.planear(e, contexto)
                plan?.ejecutar(ctx) ?: c.invalido("${fallo?.campo}: ${fallo?.motivo}")
            }
            "tejido" -> es.rafael.calcnumerica.nativa.ui.bio.EntradaTejido().let { d ->
                val e = d.copy(
                    operacion = metodo, filas = c("filas", d.filas), columnas = c("columnas", d.columnas), pasos = c("pasos", d.pasos), semilla = c("semilla", d.semilla),
                    periodico = c("periodico", d.periodico.toString()).toBoolean(), divisionA = c("divisionA", d.divisionA), divisionB = c("divisionB", d.divisionB),
                    muerteA = c("muerteA", d.muerteA), muerteB = c("muerteB", d.muerteB), migracion = c("migracion", d.migracion), fraccionB = c("fraccionB", d.fraccionB), radio = c("radio", d.radio),
                    jAA = c("jAA", d.jAA), jBB = c("jBB", d.jBB), jAB = c("jAB", d.jAB), jMedio = c("jMedio", d.jMedio), temperatura = c("temperatura", d.temperatura),
                    regla = c("regla", d.regla), densidad = c("densidad", d.densidad), patron = c.enum("patron", d.patron), vonNeumann = c("vonNeumann", d.vonNeumann.toString()).toBoolean(),
                )
                val (plan, fallo) = es.rafael.calcnumerica.nativa.ui.bio.InterpreteTej.planear(e, contexto)
                plan?.ejecutar(ctx) ?: c.invalido("${fallo?.campo}: ${fallo?.motivo}")
            }
            "orbital" -> es.rafael.calcnumerica.nativa.ui.fisica.EntradaOrbital().let { d ->
                val e = d.copy(
                    dimension = c("dimension", d.dimension.toString()).toIntOrNull() ?: c.invalido("dimensión"), cuerpos = c("cuerpos", d.cuerpos).replace(";", "\n"), g = c("g", d.g),
                    suavizado = c("suavizado", d.suavizado), metodo = c.metodo("metodo", d.metodo), t1 = c("t1", d.t1), paso = c("paso", d.paso), rtol = c("rtol", d.rtol), puntos = c("puntos", d.puntos),
                )
                val (plan, fallo) = es.rafael.calcnumerica.nativa.ui.fisica.InterpreteOrbital.planear(e, contexto)
                plan?.ejecutar(ctx) ?: c.invalido("${fallo?.campo}: ${fallo?.motivo}")
            }
            "elementos_finitos" -> es.rafael.calcnumerica.nativa.ui.fem.EntradaEF().let { d ->
                val e = d.copy(
                    dimension = c("dimension", d.dimension.toString()).toIntOrNull() ?: c.invalido("dimensión"), operacion = metodo,
                    poligono = c("poligono", d.poligono).replace(";", "\n"), agujeros = c("agujeros", d.agujeros).replace(";", "\n"), areaMaxima = c("areaMaxima", d.areaMaxima),
                    anguloMinimo = c("anguloMinimo", d.anguloMinimo), k = c("k", d.k), c = c("c", d.c), f = c("f", d.f), dirichlet = c("dirichlet", d.dirichlet),
                    ladosNeumann = c("ladosNeumann", d.ladosNeumann), flujo = c("flujo", d.flujo), exacta = c("exacta", d.exacta), refinamientos = c("refinamientos", d.refinamientos),
                    modos = c("modos", d.modos), a = c("a", d.a), b = c("b", d.b), elementos = c("elementos", d.elementos),
                    izqNeumann = c("izqNeumann", d.izqNeumann.toString()).toBoolean(), izqValor = c("izqValor", d.izqValor),
                    derNeumann = c("derNeumann", d.derNeumann.toString()).toBoolean(), derValor = c("derValor", d.derValor),
                )
                val (plan, fallo) = es.rafael.calcnumerica.nativa.ui.fem.InterpreteEF.planear(e, contexto)
                plan?.calcular?.invoke(ctx) ?: c.invalido("${fallo?.campo}: ${fallo?.motivo}")
            }
            "eig_tridiagonal" -> {
                fun lista(clave: String) = c(clave, "").split(',').map { it.trim().toDoubleOrNull() ?: c.invalido("número en «$clave»") }.toDoubleArray()
                val k = c("k", "").trim()
                val sel = if (k.isEmpty()) es.rafael.calcnumerica.core.linalg.SeleccionAutovalores.Todos else es.rafael.calcnumerica.core.linalg.SeleccionAutovalores.Menores(k.toIntOrNull() ?: c.invalido("entero en «k»"))
                val m = c("mDiagonal", "").trim()
                val kd = lista("diagonal")
                es.rafael.calcnumerica.core.linalg.Generalizado.tridiagonal(kd, lista("subdiagonal"), if (m.isEmpty()) DoubleArray(kd.size) { 1.0 } else lista("mDiagonal"), null, sel, ctx)
            }
            "thomas" -> {
                fun lista(clave: String) = c(clave, "").split(',').map { it.trim().toDoubleOrNull() ?: c.invalido("número en «$clave»") }.toDoubleArray()
                Thomas.resolver(lista("inferior"), lista("diagonal"), lista("superior"), lista("d"), ctx)
            }
            "suma" -> SumaCompensada.trabajoBasilea(c("terminos", "1000").toLong()).ejecutar(ctx)
            "cuaderno" -> {
                val cuaderno = Cuaderno()
                val celdas = c("celdas", "").split('\n').mapIndexed { i, t -> CeldaFuente(i + 1L, TipoCelda.EXPRESION, t) }
                cuaderno.sincronizar(celdas)
                cuaderno.recalcular(ctx)
                when (val ultimo = cuaderno.estados[celdas.last().id]) {
                    is EstadoCelda.Calculada -> Resultado.exito(ultimo.valor, CriterioParada.MetodoDirecto, MetodoId.CUADERNO)
                    is EstadoCelda.Fallida -> Resultado.fallo(ultimo.error)
                    else -> Resultado.fallo(ErrorNumerico.ProblemaIncompatible("la última celda no tiene valor ($ultimo)"))
                }
            }
            else -> throw EjemploInvalido("ficha $metodo: módulo «${ejemplo.modulo}» desconocido")
        }
    }

}
