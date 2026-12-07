package es.rafael.calcnumerica.nativa.ui

import java.lang.System
import es.rafael.calcnumerica.core.poly.OperacionPolinomio
import es.rafael.calcnumerica.nativa.ui.aproximacion.EntradaAprox
import es.rafael.calcnumerica.nativa.ui.aproximacion.MetodoAprox
import es.rafael.calcnumerica.nativa.ui.edp.EntradaEdp
import es.rafael.calcnumerica.nativa.ui.edp.TipoEdp
import es.rafael.calcnumerica.nativa.ui.edp.TipoFrontera
import es.rafael.calcnumerica.nativa.ui.fourier.EntradaFourier
import es.rafael.calcnumerica.nativa.ui.fourier.FuenteSenal
import es.rafael.calcnumerica.nativa.ui.fourier.OperacionFourier
import es.rafael.calcnumerica.core.series.LadoLimite
import es.rafael.calcnumerica.core.series.MetodoSerie
import es.rafael.calcnumerica.core.pde.EsquemaCalor
import es.rafael.calcnumerica.core.signal.TipoFiltro
import es.rafael.calcnumerica.core.signal.Ventana
import es.rafael.calcnumerica.nativa.ui.series.EntradaSeries
import es.rafael.calcnumerica.nativa.ui.tabla.EntradaTabla
import es.rafael.calcnumerica.nativa.ui.tabla.ModoPaso
import es.rafael.calcnumerica.nativa.ui.iteraciones.EntradaIteraciones
import es.rafael.calcnumerica.nativa.ui.iteraciones.OperacionIteracion
import es.rafael.calcnumerica.nativa.ui.laplace.EntradaLaplace
import es.rafael.calcnumerica.nativa.ui.enteros.EntradaEnteros
import es.rafael.calcnumerica.nativa.ui.comaflotante.EntradaComaFlotante
import es.rafael.calcnumerica.nativa.ui.comaflotante.OperacionComaFlotante
import es.rafael.calcnumerica.nativa.ui.enteros.OperacionEnteros
import es.rafael.calcnumerica.nativa.ui.laplace.ModoLaplace
import es.rafael.calcnumerica.nativa.ui.laplace.OperacionLaplace
import es.rafael.calcnumerica.nativa.ui.series.OperacionSeries
import es.rafael.calcnumerica.core.stats.TipoDistribucion
import es.rafael.calcnumerica.nativa.ui.estadistica.EntradaEstad
import es.rafael.calcnumerica.nativa.ui.estadistica.OperacionEstad
import es.rafael.calcnumerica.nativa.ui.polinomios.EntradaPolinomios

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.nativa.ui.comparaciones.AreaCmp
import es.rafael.calcnumerica.nativa.ui.comparaciones.EntradaCmp
import es.rafael.calcnumerica.nativa.ui.comparaciones.Herramienta
import es.rafael.calcnumerica.nativa.ui.contorno.EntradaCondicion
import es.rafael.calcnumerica.nativa.ui.contorno.EntradaContorno
import es.rafael.calcnumerica.nativa.ui.contorno.TipoCondicion
import es.rafael.calcnumerica.nativa.ui.conversor.EntradaConversor
import es.rafael.calcnumerica.nativa.ui.derivadas.EntradaDeriv
import es.rafael.calcnumerica.nativa.ui.dispersos.EntradaDispersa
import es.rafael.calcnumerica.nativa.ui.dispersos.OrigenB
import es.rafael.calcnumerica.nativa.ui.dispersos.TipoEntradaDispersa
import es.rafael.calcnumerica.nativa.ui.dispersos.TipoGeneradorDisperso
import es.rafael.calcnumerica.nativa.ui.edo.EntradaEdo
import es.rafael.calcnumerica.nativa.ui.graficos.EntradaGraficos
import es.rafael.calcnumerica.nativa.ui.graficos.ModoGrafico
import es.rafael.calcnumerica.nativa.ui.graficos3d.EntradaTresD
import es.rafael.calcnumerica.nativa.ui.graficos3d.TipoTresD
import es.rafael.calcnumerica.nativa.ui.integrales.EntradaInteg
import es.rafael.calcnumerica.nativa.ui.interpolacion.EntradaInterp
import es.rafael.calcnumerica.nativa.ui.interpolacion.FuenteDatos
import es.rafael.calcnumerica.nativa.ui.matrices.EntradaMatrices
import es.rafael.calcnumerica.nativa.ui.matrices.GrillaMatriz
import es.rafael.calcnumerica.nativa.ui.multiples.EntradaMultiple
import es.rafael.calcnumerica.nativa.ui.nolineales.EntradaNoLineal
import es.rafael.calcnumerica.nativa.ui.optimizacion.EntradaOptimizacion
import es.rafael.calcnumerica.nativa.ui.raices.EntradaLab
import es.rafael.calcnumerica.nativa.ui.raices.EntradaRaices
import es.rafael.calcnumerica.nativa.ui.raices.ModoLab
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/**
 * Un campo de un formulario: cómo se lee ([leer]) y se escribe ([poner]) en JSON, y una forma de [cambiar]lo por otro valor válido (la usa la prueba
 * que exige que cada formulario guarde TODOS sus campos).
 */
class Campo<T>(val nombre: String, val leer: (T) -> JsonElement, val poner: (T, JsonElement) -> T, val cambiar: (T) -> T)

/**
 * Lo escrito en un formulario como texto JSON, para que sobreviva a que Android cierre la app en segundo plano (PLAN 15B, R12: «restaurar tras
 * cierre»). Sin reflexión: cada formulario declara sus campos (y R8 puede renombrar lo que quiera). Un campo que falta o no se entiende queda con
 * el valor de [base]; un texto que no es JSON da `null`.
 */
class Formulario<T>(private val base: T, val campos: List<Campo<T>>) {
    /** Fase 29E: el nombre del formulario (el de su entrada), para guardar los últimos cálculos de cada módulo. */
    val clave: String get() = base!!::class.simpleName.orEmpty()

    fun guardar(e: T): String = JsonObject(campos.associate { it.nombre to it.leer(e) }).toString()

    fun restaurar(texto: String): T? = try {
        val o = Json.parseToJsonElement(texto).jsonObject
        campos.fold(base) { acc, c ->
            val v = o[c.nombre] ?: return@fold acc
            try {
                c.poner(acc, v)
            } catch (e: RuntimeException) { // un tipo distinto, una clave que falta, una matriz que no cuadra…
                acc
            }
        }
    } catch (e: RuntimeException) {
        null
    }

    companion object {
        /** Lo que se guarda como mucho por formulario (el estado guardado de una actividad no debe pasar de unos cientos de KB). */
        const val MAX_CARACTERES = 50_000
    }
}

/** Construye un [Formulario] campo a campo (con el tipo de la entrada fijado por el receptor). */
class ConstructorFormulario<T> {
    internal val campos = ArrayList<Campo<T>>()

    fun agregar(c: Campo<T>) {
        campos.add(c)
    }

    fun texto(n: String, get: (T) -> String, set: (T, String) -> T) = agregar(Campo(n, { JsonPrimitive(get(it)) }, { e, j -> set(e, j.jsonPrimitive.content) }, { set(it, get(it) + "1") }))

    fun booleano(n: String, get: (T) -> Boolean, set: (T, Boolean) -> T) = agregar(Campo(n, { JsonPrimitive(get(it)) }, { e, j -> set(e, j.jsonPrimitive.boolean) }, { set(it, !get(it)) }))

    fun entero(n: String, get: (T) -> Int, set: (T, Int) -> T, otro: (Int) -> Int = { it + 1 }) = agregar(Campo(n, { JsonPrimitive(get(it)) }, { e, j -> set(e, j.jsonPrimitive.int) }, { set(it, otro(get(it))) }))

    fun <E : Enum<E>> enumerado(n: String, valores: List<E>, get: (T) -> E, set: (T, E) -> T) = agregar(Campo<T>(
        n, { JsonPrimitive(get(it).name) },
        { e, j -> set(e, valores.firstOrNull { it.name == j.jsonPrimitive.content } ?: throw IllegalArgumentException(n)) },
        { set(it, valores[(get(it).ordinal + 1) % valores.size]) },
    ))

    fun metodo(n: String, get: (T) -> MetodoId, set: (T, MetodoId) -> T) = enumerado(n, MetodoId.entries, get, set)

    fun textos(n: String, get: (T) -> List<String>, set: (T, List<String>) -> T) = agregar(Campo(
        n, { JsonArray(get(it).map(::JsonPrimitive)) }, { e, j -> set(e, j.jsonArray.map { it.jsonPrimitive.content }) }, { set(it, get(it) + "x") },
    ))

    fun metodos(n: String, get: (T) -> List<MetodoId>, set: (T, List<MetodoId>) -> T) = agregar(Campo(
        n, { JsonArray(get(it).map { m -> JsonPrimitive(m.name) }) },
        { e, j -> set(e, j.jsonArray.mapNotNull { x -> MetodoId.entries.firstOrNull { it.name == x.jsonPrimitive.content } }) },
        { set(it, get(it).drop(1)) },
    ))

    fun grilla(n: String, get: (T) -> GrillaMatriz, set: (T, GrillaMatriz) -> T) = agregar(Campo(
        n,
        { buildJsonObject {
            val g = get(it)
            put("filas", g.filas); put("columnas", g.columnas)
            // fase 21B: una matriz importada grande se recuerda por su variable (sus 40 000 celdas no caben en el estado guardado)
            val variable = g.variable
            if ((g.soloLectura || g.pendiente) && variable != null) put("variable", variable)
            put("celdas", JsonArray(if (g.soloLectura || g.pendiente) emptyList() else g.celdas.map(::JsonPrimitive)))
        } },
        { e, j ->
            val o = j.jsonObject
            val filas = o.getValue("filas").jsonPrimitive.int
            val columnas = o.getValue("columnas").jsonPrimitive.int
            val variable = o["variable"]?.jsonPrimitive?.content
            if (variable != null) set(e, GrillaMatriz.pendienteDe(filas, columnas, variable))
            else set(e, GrillaMatriz(filas, columnas, o.getValue("celdas").jsonArray.map { it.jsonPrimitive.content }))
        },
        { set(it, GrillaMatriz(1, 3, listOf("7", "8", "9"))) },
    ))

    fun <S> anidado(n: String, sub: Formulario<S>, get: (T) -> S, set: (T, S) -> T) = agregar(Campo(
        n, { Json.parseToJsonElement(sub.guardar(get(it))) }, { e, j -> set(e, sub.restaurar(j.toString()) ?: get(e)) },
        { e -> set(e, sub.campos.fold(get(e)) { acc, c -> c.cambiar(acc) }) },
    ))
}

private fun <T> formulario(base: T, bloque: ConstructorFormulario<T>.() -> Unit): Formulario<T> = Formulario(base, ConstructorFormulario<T>().apply(bloque).campos)

/** Lo que se guarda de la calculadora: el texto del editor, el cursor y si está en el modo Historial (el historial y `Ans` son de la sesión). */
data class EditorGuardado(val texto: String = "", val cursor: Int = 0, val historial: Boolean = false)

/** Los formularios de cada módulo (todos sus campos: `FormulariosTest` lo comprueba). */
object Formularios {
    val CALCULADORA = formulario(EditorGuardado()) {
        texto("texto", { it.texto }) { e, v -> e.copy(texto = v) }
        entero("cursor", { it.cursor }, { e, v -> e.copy(cursor = v) })
        booleano("historial", { it.historial }) { e, v -> e.copy(historial = v) }
    }

    val RAICES = formulario(EntradaRaices()) {
        texto("funcion", { it.funcion }) { e, v -> e.copy(funcion = v) }
        metodo("metodo", { it.metodo }) { e, v -> e.copy(metodo = v) }
        texto("a", { it.a }) { e, v -> e.copy(a = v) }
        texto("b", { it.b }) { e, v -> e.copy(b = v) }
        texto("x0", { it.x0 }) { e, v -> e.copy(x0 = v) }
        texto("x1", { it.x1 }) { e, v -> e.copy(x1 = v) }
        texto("derivada", { it.derivada }) { e, v -> e.copy(derivada = v) }
        texto("segunda", { it.segunda }) { e, v -> e.copy(segunda = v) }
        texto("multiplicidad", { it.multiplicidad }) { e, v -> e.copy(multiplicidad = v) }
        texto("tolAbs", { it.tolAbs }) { e, v -> e.copy(tolAbs = v) }
        texto("tolRel", { it.tolRel }) { e, v -> e.copy(tolRel = v) }
        texto("maxIter", { it.maxIter }) { e, v -> e.copy(maxIter = v) }
        booleano("derivadaAutomatica", { it.derivadaAutomatica }) { e, v -> e.copy(derivadaAutomatica = v) }
        enumerado("buscar", es.rafael.calcnumerica.nativa.ui.raices.BuscarRaiz.entries, { it.buscar }) { e, v -> e.copy(buscar = v) }
    }

    val LABORATORIO = formulario(EntradaLab()) {
        enumerado("modo", ModoLab.entries, { it.modo }) { e, v -> e.copy(modo = v) }
        texto("funcion", { it.funcion }) { e, v -> e.copy(funcion = v) }
        texto("a", { it.a }) { e, v -> e.copy(a = v) }
        texto("b", { it.b }) { e, v -> e.copy(b = v) }
        texto("x0", { it.x0 }) { e, v -> e.copy(x0 = v) }
        metodo("metodo", { it.metodo }) { e, v -> e.copy(metodo = v) }
        texto("derivada", { it.derivada }) { e, v -> e.copy(derivada = v) }
        texto("puntos", { it.puntos }) { e, v -> e.copy(puntos = v) }
        texto("parametro", { it.parametro }) { e, v -> e.copy(parametro = v) }
        texto("desde", { it.desde }) { e, v -> e.copy(desde = v) }
        texto("hasta", { it.hasta }) { e, v -> e.copy(hasta = v) }
        texto("pasos", { it.pasos }) { e, v -> e.copy(pasos = v) }
        texto("tolAbs", { it.tolAbs }) { e, v -> e.copy(tolAbs = v) }
        texto("tolRel", { it.tolRel }) { e, v -> e.copy(tolRel = v) }
        texto("maxIter", { it.maxIter }) { e, v -> e.copy(maxIter = v) }
    }

    val DERIVADAS = formulario(EntradaDeriv()) {
        metodo("metodo", { it.metodo }) { e, v -> e.copy(metodo = v) }
        texto("funcion", { it.funcion }) { e, v -> e.copy(funcion = v) }
        texto("variables", { it.variables }) { e, v -> e.copy(variables = v) }
        texto("punto", { it.punto }) { e, v -> e.copy(punto = v) }
        texto("respecto", { it.respecto }) { e, v -> e.copy(respecto = v) }
        texto("orden", { it.orden }) { e, v -> e.copy(orden = v) }
        enumerado("esquema", es.rafael.calcnumerica.core.deriv.Esquema.entries, { it.esquema }) { e, v -> e.copy(esquema = v) }
        texto("precision", { it.precision }) { e, v -> e.copy(precision = v) }
        texto("h", { it.h }) { e, v -> e.copy(h = v) }
        texto("niveles", { it.niveles }) { e, v -> e.copy(niveles = v) }
        texto("tabla", { it.tabla }) { e, v -> e.copy(tabla = v) }
        texto("grado", { it.grado }) { e, v -> e.copy(grado = v) }
        texto("ventana", { it.ventana }) { e, v -> e.copy(ventana = v) }
    }

    val INTEGRALES = formulario(EntradaInteg()) {
        metodo("metodo", { it.metodo }) { e, v -> e.copy(metodo = v) }
        texto("funcion", { it.funcion }) { e, v -> e.copy(funcion = v) }
        texto("a", { it.a }) { e, v -> e.copy(a = v) }
        texto("b", { it.b }) { e, v -> e.copy(b = v) }
        texto("n", { it.n }) { e, v -> e.copy(n = v) }
        texto("tolAbs", { it.tolAbs }) { e, v -> e.copy(tolAbs = v) }
        texto("tolRel", { it.tolRel }) { e, v -> e.copy(tolRel = v) }
        texto("maxSubdivisiones", { it.maxSubdivisiones }) { e, v -> e.copy(maxSubdivisiones = v) }
        texto("niveles", { it.niveles }) { e, v -> e.copy(niveles = v) }
        texto("omega", { it.omega }) { e, v -> e.copy(omega = v) }
        booleano("seno", { it.seno }) { e, v -> e.copy(seno = v) }
        texto("singular", { it.singular }) { e, v -> e.copy(singular = v) }
        texto("puntosEspeciales", { it.puntosEspeciales }) { e, v -> e.copy(puntosEspeciales = v) }
        texto("puntosSalida", { it.puntosSalida }) { e, v -> e.copy(puntosSalida = v) }
        booleano("reglaSimple", { it.reglaSimple }) { e, v -> e.copy(reglaSimple = v) }
        texto("muestras", { it.muestras }) { e, v -> e.copy(muestras = v) }
        texto("semilla", { it.semilla }) { e, v -> e.copy(semilla = v) }
        booleano("halton", { it.halton }) { e, v -> e.copy(halton = v) }
        enumerado("peso", es.rafael.calcnumerica.core.quad.PesoGauss.entries, { it.peso }) { e, v -> e.copy(peso = v) } // fase 28B
        texto("alfa", { it.alfa }) { e, v -> e.copy(alfa = v) }
        texto("beta", { it.beta }) { e, v -> e.copy(beta = v) }
        texto("nodos", { it.nodos }) { e, v -> e.copy(nodos = v) }
    }

    val POLINOMIOS = formulario(EntradaPolinomios()) {
        enumerado("operacion", OperacionPolinomio.entries, { it.operacion }) { e, v -> e.copy(operacion = v) }
        texto("p", { it.p }) { e, v -> e.copy(p = v) }
        texto("q", { it.q }) { e, v -> e.copy(q = v) }
        texto("x", { it.x }) { e, v -> e.copy(x = v) }
    }

    val ESTADISTICA = formulario(EntradaEstad()) {
        enumerado("operacion", OperacionEstad.entries, { it.operacion }) { e, v -> e.copy(operacion = v) }
        enumerado("distribucion", TipoDistribucion.entries, { it.distribucion }) { e, v -> e.copy(distribucion = v) }
        texto("datos", { it.datos }) { e, v -> e.copy(datos = v) }
        texto("datos2", { it.datos2 }) { e, v -> e.copy(datos2 = v) }
        texto("a", { it.a }) { e, v -> e.copy(a = v) }
        texto("b", { it.b }) { e, v -> e.copy(b = v) }
        texto("x", { it.x }) { e, v -> e.copy(x = v) }
        texto("p", { it.p }) { e, v -> e.copy(p = v) }
        texto("nivel", { it.nivel }) { e, v -> e.copy(nivel = v) }
        texto("mu0", { it.mu0 }) { e, v -> e.copy(mu0 = v) }
        texto("exitos", { it.exitos }) { e, v -> e.copy(exitos = v) }
        texto("n", { it.n }) { e, v -> e.copy(n = v) }
        texto("esperados", { it.esperados }) { e, v -> e.copy(esperados = v) }
        texto("c", { it.c }) { e, v -> e.copy(c = v) }
        enumerado("estadistico", es.rafael.calcnumerica.core.stats.EstadisticoBootstrap.entries, { it.estadistico }) { e, v -> e.copy(estadistico = v) }
        texto("replicas", { it.replicas }) { e, v -> e.copy(replicas = v) }
        texto("semilla", { it.semilla }) { e, v -> e.copy(semilla = v) }
        texto("tabla", { it.tabla }) { e, v -> e.copy(tabla = v) }
        texto("columnaY", { it.columnaY }) { e, v -> e.copy(columnaY = v) }
        texto("columnasX", { it.columnasX }) { e, v -> e.copy(columnasX = v) }
        texto("grupos", { it.grupos }) { e, v -> e.copy(grupos = v) }
    }

    val TABLA_VALORES = formulario(EntradaTabla()) {
        textos("funciones", { it.funciones }) { e, v -> e.copy(funciones = v.ifEmpty { listOf("") }.take(4)) }
        texto("desde", { it.desde }) { e, v -> e.copy(desde = v) }
        texto("hasta", { it.hasta }) { e, v -> e.copy(hasta = v) }
        enumerado("modo", ModoPaso.entries, { it.modo }) { e, v -> e.copy(modo = v) }
        texto("paso", { it.paso }) { e, v -> e.copy(paso = v) }
        texto("puntos", { it.puntos }) { e, v -> e.copy(puntos = v) }
    }

    val ITERACIONES = formulario(EntradaIteraciones()) {
        enumerado("operacion", OperacionIteracion.entries, { it.operacion }) { e, v -> e.copy(operacion = v) }
        texto("funcion", { it.funcion }) { e, v -> e.copy(funcion = v) }
        texto("r", { it.r }) { e, v -> e.copy(r = v) }
        texto("x0", { it.x0 }) { e, v -> e.copy(x0 = v) }
        texto("n", { it.n }) { e, v -> e.copy(n = v) }
        texto("desde", { it.desde }) { e, v -> e.copy(desde = v) }
        texto("hasta", { it.hasta }) { e, v -> e.copy(hasta = v) }
        texto("rDesde", { it.rDesde }) { e, v -> e.copy(rDesde = v) }
        texto("rHasta", { it.rHasta }) { e, v -> e.copy(rHasta = v) }
        texto("valoresR", { it.valoresR }) { e, v -> e.copy(valoresR = v) }
        texto("transitorio", { it.transitorio }) { e, v -> e.copy(transitorio = v) }
        texto("puntos", { it.puntos }) { e, v -> e.copy(puntos = v) }
        texto("coeficientes", { it.coeficientes }) { e, v -> e.copy(coeficientes = v) } // fase 28E
        texto("iniciales", { it.iniciales }) { e, v -> e.copy(iniciales = v) }
        texto("matriz", { it.matriz }) { e, v -> e.copy(matriz = v) }
        texto("vectorX0", { it.vectorX0 }) { e, v -> e.copy(vectorX0 = v) }
    }

    /** Fase 21C: módulo «Números enteros». */
    val ENTEROS = formulario(EntradaEnteros()) {
        enumerado("operacion", OperacionEnteros.entries, { it.operacion }) { e, v -> e.copy(operacion = v) }
        texto("n", { it.n }) { e, v -> e.copy(n = v) }
        texto("a", { it.a }) { e, v -> e.copy(a = v) }
        texto("b", { it.b }) { e, v -> e.copy(b = v) }
        texto("x", { it.x }) { e, v -> e.copy(x = v) }
        texto("terminos", { it.terminos }) { e, v -> e.copy(terminos = v) }
        texto("numero", { it.numero }) { e, v -> e.copy(numero = v) }
        texto("deBase", { it.deBase }) { e, v -> e.copy(deBase = v) }
        texto("aBase", { it.aBase }) { e, v -> e.copy(aBase = v) }
    }

    /** Fase 21D: laboratorio de coma flotante. */
    val COMA_FLOTANTE = formulario(EntradaComaFlotante()) {
        enumerado("operacion", OperacionComaFlotante.entries, { it.operacion }) { e, v -> e.copy(operacion = v) }
        texto("x", { it.x }) { e, v -> e.copy(x = v) }
        texto("y", { it.y }) { e, v -> e.copy(y = v) }
        texto("f1", { it.f1 }) { e, v -> e.copy(f1 = v) }
        texto("f2", { it.f2 }) { e, v -> e.copy(f2 = v) }
        texto("referencia", { it.referencia }) { e, v -> e.copy(referencia = v) }
        texto("punto", { it.punto }) { e, v -> e.copy(punto = v) }
        texto("desde", { it.desde }) { e, v -> e.copy(desde = v) }
        texto("hasta", { it.hasta }) { e, v -> e.copy(hasta = v) }
        texto("puntos", { it.puntos }) { e, v -> e.copy(puntos = v) }
        booleano("logaritmica", { it.logaritmica }) { e, v -> e.copy(logaritmica = v) }
        texto("termino", { it.termino }) { e, v -> e.copy(termino = v) }
        texto("n", { it.n }) { e, v -> e.copy(n = v) }
    }

    /** Fase 21F: módulo «Finanzas». */
    val FINANZAS = formulario(es.rafael.calcnumerica.nativa.ui.finanzas.EntradaFinanzas()) {
        // fase 26P
        texto("spot", { it.spot }) { e, v -> e.copy(spot = v) }
        texto("strike", { it.strike }) { e, v -> e.copy(strike = v) }
        texto("volatilidad", { it.volatilidad }) { e, v -> e.copy(volatilidad = v) }
        texto("vencimiento", { it.vencimiento }) { e, v -> e.copy(vencimiento = v) }
        texto("pasos", { it.pasos }) { e, v -> e.copy(pasos = v) }
        texto("simulaciones", { it.simulaciones }) { e, v -> e.copy(simulaciones = v) }
        texto("semilla", { it.semilla }) { e, v -> e.copy(semilla = v) }
        texto("precioMercado", { it.precioMercado }) { e, v -> e.copy(precioMercado = v) }
        booleano("call", { it.call }) { e, v -> e.copy(call = v) }
        booleano("americana", { it.americana }) { e, v -> e.copy(americana = v) }
        enumerado("operacion", es.rafael.calcnumerica.nativa.ui.finanzas.OperacionFinanzas.entries, { it.operacion }) { e, v -> e.copy(operacion = v) }
        texto("capital", { it.capital }) { e, v -> e.copy(capital = v) }
        texto("tipo", { it.tipo }) { e, v -> e.copy(tipo = v) }
        booleano("tipoEsTae", { it.tipoEsTae }) { e, v -> e.copy(tipoEsTae = v) }
        entero("periodos", { it.periodos }, { e, v -> e.copy(periodos = v) }) { if (it == 12) 1 else 12 }
        texto("anos", { it.anos }) { e, v -> e.copy(anos = v) }
        enumerado("sistema", es.rafael.calcnumerica.core.finance.SistemaAmortizacion.entries, { it.sistema }) { e, v -> e.copy(sistema = v) }
        booleano("centimos", { it.centimos }) { e, v -> e.copy(centimos = v) }
        texto("cuota", { it.cuota }) { e, v -> e.copy(cuota = v) }
        texto("terminos", { it.terminos }) { e, v -> e.copy(terminos = v) }
        booleano("prepagable", { it.prepagable }) { e, v -> e.copy(prepagable = v) }
        texto("flujos", { it.flujos }) { e, v -> e.copy(flujos = v) }
        texto("tasa", { it.tasa }) { e, v -> e.copy(tasa = v) }
        texto("nominal", { it.nominal }) { e, v -> e.copy(nominal = v) }
        texto("cupon", { it.cupon }) { e, v -> e.copy(cupon = v) }
        texto("rendimiento", { it.rendimiento }) { e, v -> e.copy(rendimiento = v) }
        texto("precio", { it.precio }) { e, v -> e.copy(precio = v) }
        booleano("desdePrecio", { it.desdePrecio }) { e, v -> e.copy(desdePrecio = v) }
    }

    /** Fase 21G: «Aplicaciones de la integral». */
    val APLICACIONES_INTEGRAL = formulario(es.rafael.calcnumerica.nativa.ui.aplicaciones.EntradaAplicacion()) {
        enumerado("operacion", es.rafael.calcnumerica.nativa.ui.aplicaciones.OperacionIntegral.entries, { it.operacion }) { e, v -> e.copy(operacion = v) }
        enumerado("curva", es.rafael.calcnumerica.nativa.ui.aplicaciones.TipoCurva.entries, { it.curva }) { e, v -> e.copy(curva = v) }
        texto("f", { it.f }) { e, v -> e.copy(f = v) }
        texto("g", { it.g }) { e, v -> e.copy(g = v) }
        texto("xt", { it.xt }) { e, v -> e.copy(xt = v) }
        texto("yt", { it.yt }) { e, v -> e.copy(yt = v) }
        texto("r", { it.r }) { e, v -> e.copy(r = v) }
        texto("a", { it.a }) { e, v -> e.copy(a = v) }
        texto("b", { it.b }) { e, v -> e.copy(b = v) }
        enumerado("metodo", es.rafael.calcnumerica.nativa.ui.aplicaciones.MetodoVolumen.entries, { it.metodo }) { e, v -> e.copy(metodo = v) }
        texto("c", { it.c }) { e, v -> e.copy(c = v) }
        texto("t0", { it.t0 }) { e, v -> e.copy(t0 = v) }
        entero("n", { it.n }, { e, v -> e.copy(n = v) })
        enumerado("riemann", es.rafael.calcnumerica.core.plot.TipoRiemann.entries, { it.riemann }) { e, v -> e.copy(riemann = v) }
    }

    /** Fase 21H: «Álgebra exacta». */
    val ALGEBRA_EXACTA = formulario(es.rafael.calcnumerica.nativa.ui.exacta.EntradaExacta()) {
        enumerado("operacion", es.rafael.calcnumerica.nativa.ui.exacta.OperacionExacta.entries, { it.operacion }) { e, v -> e.copy(operacion = v) }
        texto("a", { it.a }) { e, v -> e.copy(a = v) }
        texto("b", { it.b }) { e, v -> e.copy(b = v) }
        booleano("pasos", { it.pasos }) { e, v -> e.copy(pasos = v) }
    }

    /** Fase 21I: «Estequiometría». */
    val SIMPLIFICACION = formulario(es.rafael.calcnumerica.nativa.ui.simplificacion.EntradaSimplificacion()) {
        texto("expresion", { it.expresion }) { e, v -> e.copy(expresion = v) }
        texto("positivas", { it.positivas }) { e, v -> e.copy(positivas = v) }
        texto("noNulas", { it.noNulas }) { e, v -> e.copy(noNulas = v) }
        enumerado("formato", es.rafael.calcnumerica.core.symbolic.Formato.entries, { it.formato }) { e, v -> e.copy(formato = v) }
    }

    val ESTEQUIOMETRIA = formulario(es.rafael.calcnumerica.nativa.ui.quimica.EntradaQuimica()) {
        enumerado("operacion", es.rafael.calcnumerica.nativa.ui.quimica.OperacionQuimica.entries, { it.operacion }) { e, v -> e.copy(operacion = v) }
        texto("reaccion", { it.reaccion }) { e, v -> e.copy(reaccion = v) }
        texto("formula", { it.formula }) { e, v -> e.copy(formula = v) }
        texto("cantidades", { it.cantidades }) { e, v -> e.copy(cantidades = v) }
        texto("rendimiento", { it.rendimiento }) { e, v -> e.copy(rendimiento = v) }
    }

    val LAPLACE = formulario(EntradaLaplace()) {
        enumerado("operacion", OperacionLaplace.entries, { it.operacion }) { e, v -> e.copy(operacion = v) }
        enumerado("modo", ModoLaplace.entries, { it.modo }) { e, v -> e.copy(modo = v) }
        texto("funcion", { it.funcion }) { e, v -> e.copy(funcion = v) }
        texto("punto", { it.punto }) { e, v -> e.copy(punto = v) }
        texto("desde", { it.desde }) { e, v -> e.copy(desde = v) }
        texto("hasta", { it.hasta }) { e, v -> e.copy(hasta = v) }
        texto("puntos", { it.puntos }) { e, v -> e.copy(puntos = v) }
        texto("sigma", { it.sigma }) { e, v -> e.copy(sigma = v) }
        texto("n", { it.n }) { e, v -> e.copy(n = v) }
    }

    val SERIES = formulario(EntradaSeries()) {
        enumerado("operacion", OperacionSeries.entries, { it.operacion }) { e, v -> e.copy(operacion = v) }
        texto("termino", { it.termino }) { e, v -> e.copy(termino = v) }
        texto("indice", { it.indice }) { e, v -> e.copy(indice = v) }
        texto("desde", { it.desde }) { e, v -> e.copy(desde = v) }
        texto("hasta", { it.hasta }) { e, v -> e.copy(hasta = v) }
        enumerado("metodo", MetodoSerie.entries, { it.metodo }) { e, v -> e.copy(metodo = v) }
        texto("funcion", { it.funcion }) { e, v -> e.copy(funcion = v) }
        texto("punto", { it.punto }) { e, v -> e.copy(punto = v) }
        enumerado("lado", LadoLimite.entries, { it.lado }) { e, v -> e.copy(lado = v) }
        texto("tolerancia", { it.tolerancia }) { e, v -> e.copy(tolerancia = v) }
    }

    val APROXIMACION = formulario(EntradaAprox()) {
        enumerado("metodo", MetodoAprox.entries, { it.metodo }) { e, v -> e.copy(metodo = v) }
        texto("funcion", { it.funcion }) { e, v -> e.copy(funcion = v) }
        texto("centro", { it.centro }) { e, v -> e.copy(centro = v) }
        texto("a", { it.a }) { e, v -> e.copy(a = v) }
        texto("b", { it.b }) { e, v -> e.copy(b = v) }
        texto("grado", { it.grado }) { e, v -> e.copy(grado = v) }
        texto("l", { it.l }) { e, v -> e.copy(l = v) }
        texto("m", { it.m }) { e, v -> e.copy(m = v) }
        texto("tolerancia", { it.tolerancia }) { e, v -> e.copy(tolerancia = v) }
    }

    val FOURIER = formulario(EntradaFourier()) {
        enumerado("operacion", OperacionFourier.entries, { it.operacion }) { e, v -> e.copy(operacion = v) }
        enumerado("fuente", FuenteSenal.entries, { it.fuente }) { e, v -> e.copy(fuente = v) }
        texto("funcion", { it.funcion }) { e, v -> e.copy(funcion = v) }
        texto("t0", { it.t0 }) { e, v -> e.copy(t0 = v) }
        texto("fs", { it.fs }) { e, v -> e.copy(fs = v) }
        texto("n", { it.n }) { e, v -> e.copy(n = v) }
        texto("datos", { it.datos }) { e, v -> e.copy(datos = v) }
        texto("fsDatos", { it.fsDatos }) { e, v -> e.copy(fsDatos = v) }
        enumerado("ventana", Ventana.entries, { it.ventana }) { e, v -> e.copy(ventana = v) }
        enumerado("tipoFiltro", TipoFiltro.entries, { it.tipoFiltro }) { e, v -> e.copy(tipoFiltro = v) }
        texto("f1", { it.f1 }) { e, v -> e.copy(f1 = v) }
        texto("f2", { it.f2 }) { e, v -> e.copy(f2 = v) }
        // fase 25H
        enumerado("tipoDigital", es.rafael.calcnumerica.core.signal.TipoFiltroDigital.entries, { it.tipoDigital }) { e, v -> e.copy(tipoDigital = v) }
        texto("orden", { it.orden }) { e, v -> e.copy(orden = v) }
        enumerado("familiaIir", es.rafael.calcnumerica.core.signal.FamiliaIir.entries, { it.familiaIir }) { e, v -> e.copy(familiaIir = v) }
        texto("rizado", { it.rizado }) { e, v -> e.copy(rizado = v) }
        texto("datos2", { it.datos2 }) { e, v -> e.copy(datos2 = v) }
        booleano("correlacion", { it.correlacion }) { e, v -> e.copy(correlacion = v) }
        texto("longitud", { it.longitud }) { e, v -> e.copy(longitud = v) }
        texto("salto", { it.salto }) { e, v -> e.copy(salto = v) }
        enumerado("ondicula", es.rafael.calcnumerica.core.signal.FamiliaOndicula.entries, { it.ondicula }) { e, v -> e.copy(ondicula = v) }
        texto("niveles", { it.niveles }) { e, v -> e.copy(niveles = v) }
    }

    val EDP = formulario(EntradaEdp()) {
        enumerado("tipo", TipoEdp.entries, { it.tipo }) { e, v -> e.copy(tipo = v) }
        enumerado("esquema", EsquemaCalor.entries, { it.esquema }) { e, v -> e.copy(esquema = v) }
        texto("coeficiente", { it.coeficiente }) { e, v -> e.copy(coeficiente = v) }
        texto("a", { it.a }) { e, v -> e.copy(a = v) }
        texto("b", { it.b }) { e, v -> e.copy(b = v) }
        texto("c", { it.c }) { e, v -> e.copy(c = v) }
        texto("d", { it.d }) { e, v -> e.copy(d = v) }
        texto("t", { it.t }) { e, v -> e.copy(t = v) }
        texto("inicial", { it.inicial }) { e, v -> e.copy(inicial = v) }
        texto("velocidad", { it.velocidad }) { e, v -> e.copy(velocidad = v) }
        texto("fuente", { it.fuente }) { e, v -> e.copy(fuente = v) }
        texto("fPoisson", { it.fPoisson }) { e, v -> e.copy(fPoisson = v) }
        enumerado("tipoIzq", TipoFrontera.entries, { it.tipoIzq }) { e, v -> e.copy(tipoIzq = v) }
        texto("valorIzq", { it.valorIzq }) { e, v -> e.copy(valorIzq = v) }
        enumerado("tipoDer", TipoFrontera.entries, { it.tipoDer }) { e, v -> e.copy(tipoDer = v) }
        texto("valorDer", { it.valorDer }) { e, v -> e.copy(valorDer = v) }
        enumerado("tipoAbajo", TipoFrontera.entries, { it.tipoAbajo }) { e, v -> e.copy(tipoAbajo = v) }
        texto("valorAbajo", { it.valorAbajo }) { e, v -> e.copy(valorAbajo = v) }
        enumerado("tipoArriba", TipoFrontera.entries, { it.tipoArriba }) { e, v -> e.copy(tipoArriba = v) }
        texto("valorArriba", { it.valorArriba }) { e, v -> e.copy(valorArriba = v) }
        texto("cuIzq", { it.cuIzq }) { e, v -> e.copy(cuIzq = v) }
        texto("cdIzq", { it.cdIzq }) { e, v -> e.copy(cdIzq = v) }
        texto("cuDer", { it.cuDer }) { e, v -> e.copy(cuDer = v) }
        texto("cdDer", { it.cdDer }) { e, v -> e.copy(cdDer = v) }
        texto("cuAbajo", { it.cuAbajo }) { e, v -> e.copy(cuAbajo = v) }
        texto("cdAbajo", { it.cdAbajo }) { e, v -> e.copy(cdAbajo = v) }
        texto("cuArriba", { it.cuArriba }) { e, v -> e.copy(cuArriba = v) }
        texto("cdArriba", { it.cdArriba }) { e, v -> e.copy(cdArriba = v) }
        texto("nx", { it.nx }) { e, v -> e.copy(nx = v) }
        texto("ny", { it.ny }) { e, v -> e.copy(ny = v) }
        texto("nt", { it.nt }) { e, v -> e.copy(nt = v) }
    }

    val GRAFICOS = formulario(EntradaGraficos()) {
        enumerado("modo", ModoGrafico.entries, { it.modo }) { e, v -> e.copy(modo = v) }
        textos("curvas", { it.curvas }) { e, v -> e.copy(curvas = v) }
        texto("xt", { it.xt }) { e, v -> e.copy(xt = v) }
        texto("yt", { it.yt }) { e, v -> e.copy(yt = v) }
        texto("tMin", { it.tMin }) { e, v -> e.copy(tMin = v) }
        texto("tMax", { it.tMax }) { e, v -> e.copy(tMax = v) }
        texto("niveles", { it.niveles }) { e, v -> e.copy(niveles = v) }
        texto("deslizar", { it.deslizar }) { e, v -> e.copy(deslizar = v) }
        texto("desde", { it.desde }) { e, v -> e.copy(desde = v) }
        texto("hasta", { it.hasta }) { e, v -> e.copy(hasta = v) }
        entero("curvaA", { it.curvaA }, { e, v -> e.copy(curvaA = v) })
        entero("curvaB", { it.curvaB }, { e, v -> e.copy(curvaB = v) })
        texto("xDesde", { it.xDesde }) { e, v -> e.copy(xDesde = v) }
        texto("xHasta", { it.xHasta }) { e, v -> e.copy(xHasta = v) }
        texto("yDesde", { it.yDesde }) { e, v -> e.copy(yDesde = v) }
        texto("yHasta", { it.yHasta }) { e, v -> e.copy(yHasta = v) }
        booleano("dispersion", { it.dispersion }) { e, v -> e.copy(dispersion = v) }
    }

    val MATRICES = formulario(EntradaMatrices()) {
        metodo("operacion", { it.operacion }) { e, v -> e.copy(operacion = v) }
        grilla("a", { it.a }) { e, v -> e.copy(a = v) }
        grilla("b", { it.b }) { e, v -> e.copy(b = v) }
        texto("exponente", { it.exponente }) { e, v -> e.copy(exponente = v) }
        enumerado("norma", es.rafael.calcnumerica.core.linalg.TipoNorma.entries, { it.norma }) { e, v -> e.copy(norma = v) }
        texto("epsilon", { it.epsilon }) { e, v -> e.copy(epsilon = v) }
        texto("semilla", { it.semilla }) { e, v -> e.copy(semilla = v) }
        texto("variableFuente", { it.variableFuente }) { e, v -> e.copy(variableFuente = v) }
        grilla("c", { it.c }) { e, v -> e.copy(c = v) }
        texto("omega", { it.omega }) { e, v -> e.copy(omega = v) }
        texto("tolerancia", { it.tolerancia }) { e, v -> e.copy(tolerancia = v) }
        texto("maxIteraciones", { it.maxIteraciones }) { e, v -> e.copy(maxIteraciones = v) }
    }

    val DISPERSOS = formulario(EntradaDispersa()) {
        metodo("operacion", { it.operacion }) { e, v -> e.copy(operacion = v) }
        metodo("metodoBase", { it.metodoBase }) { e, v -> e.copy(metodoBase = v) }
        enumerado("tipoEntrada", TipoEntradaDispersa.entries, { it.tipoEntrada }) { e, v -> e.copy(tipoEntrada = v) }
        enumerado("generador", TipoGeneradorDisperso.entries, { it.generador }) { e, v -> e.copy(generador = v) }
        texto("tamano", { it.tamano }) { e, v -> e.copy(tamano = v) }
        texto("peclet", { it.peclet }) { e, v -> e.copy(peclet = v) }
        texto("n", { it.n }) { e, v -> e.copy(n = v) }
        texto("inferior", { it.inferior }) { e, v -> e.copy(inferior = v) }
        texto("diagonal", { it.diagonal }) { e, v -> e.copy(diagonal = v) }
        texto("superior", { it.superior }) { e, v -> e.copy(superior = v) }
        texto("coo", { it.coo }) { e, v -> e.copy(coo = v) }
        texto("cooFilas", { it.cooFilas }) { e, v -> e.copy(cooFilas = v) }
        texto("cooColumnas", { it.cooColumnas }) { e, v -> e.copy(cooColumnas = v) }
        enumerado("origenB", OrigenB.entries, { it.origenB }) { e, v -> e.copy(origenB = v) }
        texto("listaB", { it.listaB }) { e, v -> e.copy(listaB = v) }
        enumerado("precondicionador", es.rafael.calcnumerica.core.sparse.TipoPrecondicionador.entries, { it.precondicionador }) { e, v -> e.copy(precondicionador = v) }
        texto("tolerancia", { it.tolerancia }) { e, v -> e.copy(tolerancia = v) }
        texto("maxIteraciones", { it.maxIteraciones }) { e, v -> e.copy(maxIteraciones = v) }
        texto("reinicio", { it.reinicio }) { e, v -> e.copy(reinicio = v) }
        texto("nombreArchivo", { it.nombreArchivo }) { e, v -> e.copy(nombreArchivo = v) }
        texto("numeroAutovalores", { it.numeroAutovalores }) { e, v -> e.copy(numeroAutovalores = v) }
        texto("sigma", { it.sigma }) { e, v -> e.copy(sigma = v) }
    }

    val NO_LINEALES = formulario(EntradaNoLineal()) {
        metodo("operacion", { it.operacion }) { e, v -> e.copy(operacion = v) }
        texto("ecuaciones", { it.ecuaciones }) { e, v -> e.copy(ecuaciones = v) }
        texto("variables", { it.variables }) { e, v -> e.copy(variables = v) }
        texto("punto", { it.punto }) { e, v -> e.copy(punto = v) }
        texto("tolerancia", { it.tolerancia }) { e, v -> e.copy(tolerancia = v) }
        texto("maxIteraciones", { it.maxIteraciones }) { e, v -> e.copy(maxIteraciones = v) }
        texto("parametro", { it.parametro }) { e, v -> e.copy(parametro = v) }
        texto("lambda0", { it.lambda0 }) { e, v -> e.copy(lambda0 = v) }
        texto("lambda1", { it.lambda1 }) { e, v -> e.copy(lambda1 = v) }
        texto("pasos", { it.pasos }) { e, v -> e.copy(pasos = v) }
        booleano("derivadaAutomatica", { it.derivadaAutomatica }) { e, v -> e.copy(derivadaAutomatica = v) }
    }

    val OPTIMIZACION = formulario(EntradaOptimizacion()) {
        metodo("operacion", { it.operacion }) { e, v -> e.copy(operacion = v) }
        texto("funcion", { it.funcion }) { e, v -> e.copy(funcion = v) }
        texto("variables", { it.variables }) { e, v -> e.copy(variables = v) }
        texto("punto", { it.punto }) { e, v -> e.copy(punto = v) }
        texto("a", { it.a }) { e, v -> e.copy(a = v) }
        texto("b", { it.b }) { e, v -> e.copy(b = v) }
        texto("tolerancia", { it.tolerancia }) { e, v -> e.copy(tolerancia = v) }
        texto("maxIteraciones", { it.maxIteraciones }) { e, v -> e.copy(maxIteraciones = v) }
        texto("restricciones", { it.restricciones }) { e, v -> e.copy(restricciones = v) }
        texto("inferiores", { it.inferiores }) { e, v -> e.copy(inferiores = v) }
        texto("superiores", { it.superiores }) { e, v -> e.copy(superiores = v) }
        texto("segundaFuncion", { it.segundaFuncion }) { e, v -> e.copy(segundaFuncion = v) }
        texto("arranques", { it.arranques }) { e, v -> e.copy(arranques = v) }
        texto("semilla", { it.semilla }) { e, v -> e.copy(semilla = v) }
        texto("puntos", { it.puntos }) { e, v -> e.copy(puntos = v) }
        texto("parametro", { it.parametro }) { e, v -> e.copy(parametro = v) }
        texto("p0", { it.p0 }) { e, v -> e.copy(p0 = v) }
        texto("p1", { it.p1 }) { e, v -> e.copy(p1 = v) }
        booleano("maximizar", { it.maximizar }) { e, v -> e.copy(maximizar = v) }
        texto("libres", { it.libres }) { e, v -> e.copy(libres = v) }
        texto("enteras", { it.enteras }) { e, v -> e.copy(enteras = v) }
        texto("maxNodos", { it.maxNodos }) { e, v -> e.copy(maxNodos = v) }
        booleano("derivadaAutomatica", { it.derivadaAutomatica }) { e, v -> e.copy(derivadaAutomatica = v) }
    }

    val INTERPOLACION = formulario(EntradaInterp()) {
        metodo("metodo", { it.metodo }) { e, v -> e.copy(metodo = v) }
        enumerado("fuente", FuenteDatos.entries, { it.fuente }) { e, v -> e.copy(fuente = v) }
        texto("puntos", { it.puntos }) { e, v -> e.copy(puntos = v) }
        texto("variable", { it.variable }) { e, v -> e.copy(variable = v) }
        texto("evaluar", { it.evaluar }) { e, v -> e.copy(evaluar = v) }
        booleano("conPesos", { it.conPesos }) { e, v -> e.copy(conPesos = v) }
        texto("grado", { it.grado }) { e, v -> e.copy(grado = v) }
        enumerado("perdida", es.rafael.calcnumerica.core.interp.Perdida.entries, { it.perdida }) { e, v -> e.copy(perdida = v) }
        texto("modelo", { it.modelo }) { e, v -> e.copy(modelo = v) }
        texto("parametros", { it.parametros }) { e, v -> e.copy(parametros = v) }
        texto("tolerancia", { it.tolerancia }) { e, v -> e.copy(tolerancia = v) }
        texto("maxIteraciones", { it.maxIteraciones }) { e, v -> e.copy(maxIteraciones = v) }
        texto("ventana", { it.ventana }) { e, v -> e.copy(ventana = v) }
        booleano("lambdaAuto", { it.lambdaAuto }) { e, v -> e.copy(lambdaAuto = v) }
        texto("lambda", { it.lambda }) { e, v -> e.copy(lambda = v) }
        texto("bases", { it.bases }) { e, v -> e.copy(bases = v) }
        booleano("robusta", { it.robusta }) { e, v -> e.copy(robusta = v) }
    }

    val EDO = formulario(EntradaEdo()) {
        metodo("metodo", { it.metodo }) { e, v -> e.copy(metodo = v) }
        texto("ecuaciones", { it.ecuaciones }) { e, v -> e.copy(ecuaciones = v) }
        texto("iniciales", { it.iniciales }) { e, v -> e.copy(iniciales = v) }
        texto("t0", { it.t0 }) { e, v -> e.copy(t0 = v) }
        texto("t1", { it.t1 }) { e, v -> e.copy(t1 = v) }
        texto("paso", { it.paso }) { e, v -> e.copy(paso = v) }
        texto("rtol", { it.rtol }) { e, v -> e.copy(rtol = v) }
        texto("atol", { it.atol }) { e, v -> e.copy(atol = v) }
        texto("puntos", { it.puntos }) { e, v -> e.copy(puntos = v) }
        texto("evento", { it.evento }) { e, v -> e.copy(evento = v) }
        booleano("eventoTerminal", { it.eventoTerminal }) { e, v -> e.copy(eventoTerminal = v) }
        metodo("base", { it.base }) { e, v -> e.copy(base = v) }
        texto("niveles", { it.niveles }) { e, v -> e.copy(niveles = v) }
        metodos("esquemas", { it.esquemas }) { e, v -> e.copy(esquemas = v) }
        texto("xDesde", { it.xDesde }) { e, v -> e.copy(xDesde = v) }
        texto("xHasta", { it.xHasta }) { e, v -> e.copy(xHasta = v) }
        texto("yDesde", { it.yDesde }) { e, v -> e.copy(yDesde = v) }
        texto("yHasta", { it.yHasta }) { e, v -> e.copy(yHasta = v) }
        texto("malla", { it.malla }) { e, v -> e.copy(malla = v) }
        texto("isoclinas", { it.isoclinas }) { e, v -> e.copy(isoclinas = v) }
        texto("tiempo", { it.tiempo }) { e, v -> e.copy(tiempo = v) }
        texto("punto", { it.punto }) { e, v -> e.copy(punto = v) }
        texto("conservada", { it.conservada }) { e, v -> e.copy(conservada = v) }
    }

    private val CONDICION = formulario(EntradaCondicion()) {
        enumerado("tipo", TipoCondicion.entries, { it.tipo }) { e, v -> e.copy(tipo = v) }
        texto("valor", { it.valor }) { e, v -> e.copy(valor = v) }
        texto("cy", { it.cy }) { e, v -> e.copy(cy = v) }
        texto("cd", { it.cd }) { e, v -> e.copy(cd = v) }
        texto("gamma", { it.gamma }) { e, v -> e.copy(gamma = v) }
    }

    val CONTORNO = formulario(EntradaContorno()) {
        metodo("metodo", { it.metodo }) { e, v -> e.copy(metodo = v) }
        texto("g", { it.g }) { e, v -> e.copy(g = v) }
        texto("p", { it.p }) { e, v -> e.copy(p = v) }
        texto("q", { it.q }) { e, v -> e.copy(q = v) }
        texto("r", { it.r }) { e, v -> e.copy(r = v) }
        texto("a", { it.a }) { e, v -> e.copy(a = v) }
        texto("b", { it.b }) { e, v -> e.copy(b = v) }
        anidado("izquierda", CONDICION, { it.izquierda }) { e, v -> e.copy(izquierda = v) }
        anidado("derecha", CONDICION, { it.derecha }) { e, v -> e.copy(derecha = v) }
        texto("n", { it.n }) { e, v -> e.copy(n = v) }
        texto("rtol", { it.rtol }) { e, v -> e.copy(rtol = v) }
        texto("estimacion", { it.estimacion }) { e, v -> e.copy(estimacion = v) }
        texto("evaluar", { it.evaluar }) { e, v -> e.copy(evaluar = v) }
    }

    private val CONDICION_HOMOGENEA = formulario(es.rafael.calcnumerica.nativa.ui.espectral.CondicionHomogenea()) {
        enumerado("tipo", TipoCondicion.entries, { it.tipo }) { e, v -> e.copy(tipo = v) }
        texto("cy", { it.cy }) { e, v -> e.copy(cy = v) }
        texto("cd", { it.cd }) { e, v -> e.copy(cd = v) }
    }

    /** Fase 23B. */
    val STURM_LIOUVILLE = formulario(es.rafael.calcnumerica.nativa.ui.espectral.EntradaSturmLiouville()) {
        texto("p", { it.p }) { e, v -> e.copy(p = v) }
        texto("q", { it.q }) { e, v -> e.copy(q = v) }
        texto("w", { it.w }) { e, v -> e.copy(w = v) }
        texto("a", { it.a }) { e, v -> e.copy(a = v) }
        texto("b", { it.b }) { e, v -> e.copy(b = v) }
        anidado("izquierda", CONDICION_HOMOGENEA, { it.izquierda }) { e, v -> e.copy(izquierda = v) }
        anidado("derecha", CONDICION_HOMOGENEA, { it.derecha }) { e, v -> e.copy(derecha = v) }
        texto("n", { it.n }) { e, v -> e.copy(n = v) }
        texto("k", { it.k }) { e, v -> e.copy(k = v) }
    }

    /** Fase 23C. */
    val SCHRODINGER = formulario(es.rafael.calcnumerica.nativa.ui.espectral.EntradaSchrodinger()) {
        texto("v", { it.v }) { e, v -> e.copy(v = v) }
        texto("masa", { it.masa }) { e, v -> e.copy(masa = v) }
        enumerado("unidades", es.rafael.calcnumerica.core.physics.UnidadesSchrodinger.entries, { it.unidades }) { e, v -> e.copy(unidades = v) }
        texto("a", { it.a }) { e, v -> e.copy(a = v) }
        texto("b", { it.b }) { e, v -> e.copy(b = v) }
        booleano("paredA", { it.paredA }) { e, v -> e.copy(paredA = v) }
        booleano("paredB", { it.paredB }) { e, v -> e.copy(paredB = v) }
        texto("n", { it.n }) { e, v -> e.copy(n = v) }
        texto("k", { it.k }) { e, v -> e.copy(k = v) }
        booleano("densidad", { it.densidad }) { e, v -> e.copy(densidad = v) }
    }

    /** Fase 23E. */
    val OSCILADORES = formulario(es.rafael.calcnumerica.nativa.ui.fisica.EntradaOsciladores()) {
        metodo("operacion", { it.operacion }) { e, v -> e.copy(operacion = v) }
        enumerado("tipo", es.rafael.calcnumerica.nativa.ui.fisica.TipoSistemaOsc.entries, { it.tipo }) { e, v -> e.copy(tipo = v) }
        texto("masas", { it.masas }) { e, v -> e.copy(masas = v) }
        texto("resortes", { it.resortes }) { e, v -> e.copy(resortes = v) }
        texto("amortiguadores", { it.amortiguadores }) { e, v -> e.copy(amortiguadores = v) }
        booleano("izquierdaFija", { it.izquierdaFija }) { e, v -> e.copy(izquierdaFija = v) }
        booleano("derechaFija", { it.derechaFija }) { e, v -> e.copy(derechaFija = v) }
        texto("matrizM", { it.matrizM }) { e, v -> e.copy(matrizM = v) }
        texto("matrizK", { it.matrizK }) { e, v -> e.copy(matrizK = v) }
        texto("matrizC", { it.matrizC }) { e, v -> e.copy(matrizC = v) }
        texto("q0", { it.q0 }) { e, v -> e.copy(q0 = v) }
        texto("v0", { it.v0 }) { e, v -> e.copy(v0 = v) }
        texto("fuerzas", { it.fuerzas }) { e, v -> e.copy(fuerzas = v) }
        texto("t1", { it.t1 }) { e, v -> e.copy(t1 = v) }
        texto("paso", { it.paso }) { e, v -> e.copy(paso = v) }
        texto("f0", { it.f0 }) { e, v -> e.copy(f0 = v) }
        texto("wDesde", { it.wDesde }) { e, v -> e.copy(wDesde = v) }
        texto("wHasta", { it.wHasta }) { e, v -> e.copy(wHasta = v) }
        texto("puntos", { it.puntos }) { e, v -> e.copy(puntos = v) }
    }

    /** Fase 24A. */
    val CIRCUITOS = formulario(es.rafael.calcnumerica.nativa.ui.fisica.EntradaCircuitos()) {
        metodo("operacion", { it.operacion }) { e, v -> e.copy(operacion = v) }
        texto("netlist", { it.netlist }) { e, v -> e.copy(netlist = v) }
        texto("frecuencia", { it.frecuencia }) { e, v -> e.copy(frecuencia = v) }
        texto("entrada", { it.entrada }) { e, v -> e.copy(entrada = v) }
        texto("salida", { it.salida }) { e, v -> e.copy(salida = v) }
        texto("fMin", { it.fMin }) { e, v -> e.copy(fMin = v) }
        texto("fMax", { it.fMax }) { e, v -> e.copy(fMax = v) }
        texto("puntos", { it.puntos }) { e, v -> e.copy(puntos = v) }
        texto("tFinal", { it.tFinal }) { e, v -> e.copy(tFinal = v) }
        texto("paso", { it.paso }) { e, v -> e.copy(paso = v) }
        booleano("desdeContinua", { it.desdeContinua }) { e, v -> e.copy(desdeContinua = v) }
    }

    /** Fase 25G. */
    val CAOS = formulario(es.rafael.calcnumerica.nativa.ui.caos.EntradaCaos()) {
        enumerado("operacion", es.rafael.calcnumerica.nativa.ui.caos.OperacionCaos.entries, { it.operacion }) { e, v -> e.copy(operacion = v) }
        texto("estados", { it.estados }) { e, v -> e.copy(estados = v) }
        texto("ecuaciones", { it.ecuaciones }) { e, v -> e.copy(ecuaciones = v) }
        texto("inicial", { it.inicial }) { e, v -> e.copy(inicial = v) }
        texto("paso", { it.paso }) { e, v -> e.copy(paso = v) }
        texto("transitorio", { it.transitorio }) { e, v -> e.copy(transitorio = v) }
        texto("tiempo", { it.tiempo }) { e, v -> e.copy(tiempo = v) }
        texto("plano", { it.plano }) { e, v -> e.copy(plano = v) }
        texto("valorPlano", { it.valorPlano }) { e, v -> e.copy(valorPlano = v) }
        texto("a", { it.a }) { e, v -> e.copy(a = v) }
        texto("b", { it.b }) { e, v -> e.copy(b = v) }
        texto("iteraciones", { it.iteraciones }) { e, v -> e.copy(iteraciones = v) }
        texto("x0", { it.x0 }) { e, v -> e.copy(x0 = v) }
        texto("x1", { it.x1 }) { e, v -> e.copy(x1 = v) }
        texto("y0", { it.y0 }) { e, v -> e.copy(y0 = v) }
        texto("y1", { it.y1 }) { e, v -> e.copy(y1 = v) }
        texto("resolucion", { it.resolucion }) { e, v -> e.copy(resolucion = v) }
        texto("maxIter", { it.maxIter }) { e, v -> e.copy(maxIter = v) }
        texto("c", { it.c }) { e, v -> e.copy(c = v) }
        texto("polinomio", { it.polinomio }) { e, v -> e.copy(polinomio = v) }
    }

    /** Fase 25F. */
    val RETARDOS = formulario(es.rafael.calcnumerica.nativa.ui.retardos.EntradaRetardo()) {
        enumerado("operacion", es.rafael.calcnumerica.nativa.ui.retardos.OperacionRetardo.entries, { it.operacion }) { e, v -> e.copy(operacion = v) }
        texto("estados", { it.estados }) { e, v -> e.copy(estados = v) }
        texto("deriva", { it.deriva }) { e, v -> e.copy(deriva = v) }
        texto("difusion", { it.difusion }) { e, v -> e.copy(difusion = v) }
        texto("retardos", { it.retardos }) { e, v -> e.copy(retardos = v) }
        texto("historia", { it.historia }) { e, v -> e.copy(historia = v) }
        texto("x0", { it.x0 }) { e, v -> e.copy(x0 = v) }
        texto("t0", { it.t0 }) { e, v -> e.copy(t0 = v) }
        texto("t1", { it.t1 }) { e, v -> e.copy(t1 = v) }
        texto("pasos", { it.pasos }) { e, v -> e.copy(pasos = v) }
        texto("trayectorias", { it.trayectorias }) { e, v -> e.copy(trayectorias = v) }
        texto("semilla", { it.semilla }) { e, v -> e.copy(semilla = v) }
    }

    /** Fase 25E. */
    val GRAFOS = formulario(es.rafael.calcnumerica.nativa.ui.grafos.EntradaGrafo()) {
        enumerado("operacion", es.rafael.calcnumerica.nativa.ui.grafos.OperacionGrafo.entries, { it.operacion }) { e, v -> e.copy(operacion = v) }
        texto("aristas", { it.aristas }) { e, v -> e.copy(aristas = v) }
        booleano("dirigido", { it.dirigido }) { e, v -> e.copy(dirigido = v) }
        texto("origen", { it.origen }) { e, v -> e.copy(origen = v) }
        texto("destino", { it.destino }) { e, v -> e.copy(destino = v) }
        texto("matriz", { it.matriz }) { e, v -> e.copy(matriz = v) }
        texto("inicial", { it.inicial }) { e, v -> e.copy(inicial = v) }
        texto("pasos", { it.pasos }) { e, v -> e.copy(pasos = v) }
    }

    /** Fase 27A. */
    val ALGEBRA_POLI = formulario(es.rafael.calcnumerica.nativa.ui.algebrapoli.EntradaAlgebraPoli()) {
        enumerado("operacion", es.rafael.calcnumerica.nativa.ui.algebrapoli.OperacionAlgebraPoli.entries, { it.operacion }) { e, v -> e.copy(operacion = v) }
        texto("expresion", { it.expresion }) { e, v -> e.copy(expresion = v) }
        texto("segunda", { it.segunda }) { e, v -> e.copy(segunda = v) }
        texto("variable", { it.variable }) { e, v -> e.copy(variable = v) }
    }

    /** Fase 27B. */
    val PRIMITIVAS = formulario(es.rafael.calcnumerica.nativa.ui.primitivas.EntradaPrimitiva()) {
        texto("funcion", { it.funcion }) { e, v -> e.copy(funcion = v) }
        texto("variable", { it.variable }) { e, v -> e.copy(variable = v) }
        booleano("positiva", { it.positiva }) { e, v -> e.copy(positiva = v) }
        texto("a", { it.a }) { e, v -> e.copy(a = v) }
        texto("b", { it.b }) { e, v -> e.copy(b = v) }
    }

    /** Fase 27C. */
    val EDO_EXACTA = formulario(es.rafael.calcnumerica.nativa.ui.edoexacta.EntradaEdoExacta()) {
        texto("ecuacion", { it.ecuacion }) { e, v -> e.copy(ecuacion = v) }
        texto("tiempo", { it.tiempo }) { e, v -> e.copy(tiempo = v) }
        texto("incognita", { it.incognita }) { e, v -> e.copy(incognita = v) }
        texto("t0", { it.t0 }) { e, v -> e.copy(t0 = v) }
        texto("valores", { it.valores }) { e, v -> e.copy(valores = v) }
    }

    /** Fase 27D. */
    val EC_INTEGRAL = formulario(es.rafael.calcnumerica.nativa.ui.integralesecuaciones.EntradaEcIntegral()) {
        enumerado("operacion", es.rafael.calcnumerica.nativa.ui.integralesecuaciones.OperacionEcIntegral.entries, { it.operacion }) { e, v -> e.copy(operacion = v) }
        texto("f", { it.f }) { e, v -> e.copy(f = v) }
        texto("nucleo", { it.nucleo }) { e, v -> e.copy(nucleo = v) }
        texto("lambda", { it.lambda }) { e, v -> e.copy(lambda = v) }
        texto("a", { it.a }) { e, v -> e.copy(a = v) }
        texto("b", { it.b }) { e, v -> e.copy(b = v) }
        texto("cuantos", { it.cuantos }) { e, v -> e.copy(cuantos = v) }
    }

    /** Fase 27E. */
    val MULTIVARIANTE = formulario(es.rafael.calcnumerica.nativa.ui.multivariante.EntradaMultivariante()) {
        enumerado("operacion", es.rafael.calcnumerica.nativa.ui.multivariante.OperacionMultivariante.entries, { it.operacion }) { e, v -> e.copy(operacion = v) }
        texto("datos", { it.datos }) { e, v -> e.copy(datos = v) }
        booleano("estandarizar", { it.estandarizar }) { e, v -> e.copy(estandarizar = v) }
        texto("k", { it.k }) { e, v -> e.copy(k = v) }
        texto("semilla", { it.semilla }) { e, v -> e.copy(semilla = v) }
        texto("grado", { it.grado }) { e, v -> e.copy(grado = v) }
    }

    /** Fase 27F. */
    val COMBINATORIA = formulario(es.rafael.calcnumerica.nativa.ui.combinatoria.EntradaCombinatoria()) {
        enumerado("operacion", es.rafael.calcnumerica.nativa.ui.combinatoria.OperacionCombinatoria.entries, { it.operacion }) { e, v -> e.copy(operacion = v) }
        texto("matriz", { it.matriz }) { e, v -> e.copy(matriz = v) }
        texto("vector1", { it.vector1 }) { e, v -> e.copy(vector1 = v) }
        texto("vector2", { it.vector2 }) { e, v -> e.copy(vector2 = v) }
        texto("igualdades", { it.igualdades }) { e, v -> e.copy(igualdades = v) }
        texto("desigualdades", { it.desigualdades }) { e, v -> e.copy(desigualdades = v) }
        booleano("maximizar", { it.maximizar }) { e, v -> e.copy(maximizar = v) }
    }

    /** Fase 27J. */
    val PROGRAMAS = formulario(es.rafael.calcnumerica.nativa.ui.programas.EntradaProgramas()) {
        texto("fuente", { it.fuente }) { e, v -> e.copy(fuente = v) }
        texto("argumentos", { it.argumentos }) { e, v -> e.copy(argumentos = v) }
        booleano("pasoAPaso", { it.pasoAPaso }) { e, v -> e.copy(pasoAPaso = v) }
        texto("editando", { it.editando.orEmpty() }) { e, v -> e.copy(editando = v.ifEmpty { null }) }
    }

    /** Fase 25D. */
    val QUE_NUMERO = formulario(es.rafael.calcnumerica.nativa.ui.quenumero.EntradaQueNumero()) {
        texto("numero", { it.numero }) { e, v -> e.copy(numero = v) }
        texto("cifras", { it.cifras }) { e, v -> e.copy(cifras = v) }
    }

    /** Fase 25C. */
    val COMPLEJA = formulario(es.rafael.calcnumerica.nativa.ui.compleja.EntradaCompleja()) {
        enumerado("operacion", es.rafael.calcnumerica.nativa.ui.compleja.OperacionCompleja.entries, { it.operacion }) { e, v -> e.copy(operacion = v) }
        enumerado("tipo", es.rafael.calcnumerica.nativa.ui.compleja.TipoContorno.entries, { it.tipo }) { e, v -> e.copy(tipo = v) }
        texto("funcion", { it.funcion }) { e, v -> e.copy(funcion = v) }
        texto("centro", { it.centro }) { e, v -> e.copy(centro = v) }
        texto("radio", { it.radio }) { e, v -> e.copy(radio = v) }
        texto("x0", { it.x0 }) { e, v -> e.copy(x0 = v) }
        texto("x1", { it.x1 }) { e, v -> e.copy(x1 = v) }
        texto("y0", { it.y0 }) { e, v -> e.copy(y0 = v) }
        texto("y1", { it.y1 }) { e, v -> e.copy(y1 = v) }
        texto("curva", { it.curva }) { e, v -> e.copy(curva = v) }
        texto("tA", { it.tA }) { e, v -> e.copy(tA = v) }
        texto("tB", { it.tB }) { e, v -> e.copy(tB = v) }
        texto("punto", { it.punto }) { e, v -> e.copy(punto = v) }
        texto("r", { it.r }) { e, v -> e.copy(r = v) }
        texto("vx0", { it.vx0 }) { e, v -> e.copy(vx0 = v) }
        texto("vx1", { it.vx1 }) { e, v -> e.copy(vx1 = v) }
        texto("vy0", { it.vy0 }) { e, v -> e.copy(vy0 = v) }
        texto("vy1", { it.vy1 }) { e, v -> e.copy(vy1 = v) }
    }

    /** Fase 25B. */
    val VECTORIAL = formulario(es.rafael.calcnumerica.nativa.ui.vectorial.EntradaVectorial()) {
        enumerado("operacion", es.rafael.calcnumerica.nativa.ui.vectorial.OperacionVectorial.entries, { it.operacion }) { e, v -> e.copy(operacion = v) }
        texto("funcion", { it.funcion }) { e, v -> e.copy(funcion = v) }
        texto("campo", { it.campo }) { e, v -> e.copy(campo = v) }
        texto("punto", { it.punto }) { e, v -> e.copy(punto = v) }
        texto("curva", { it.curva }) { e, v -> e.copy(curva = v) }
        texto("tA", { it.tA }) { e, v -> e.copy(tA = v) }
        texto("tB", { it.tB }) { e, v -> e.copy(tB = v) }
        texto("superficie", { it.superficie }) { e, v -> e.copy(superficie = v) }
        texto("uA", { it.uA }) { e, v -> e.copy(uA = v) }
        texto("uB", { it.uB }) { e, v -> e.copy(uB = v) }
        texto("vA", { it.vA }) { e, v -> e.copy(vA = v) }
        texto("vB", { it.vB }) { e, v -> e.copy(vB = v) }
        enumerado("coordenadas", es.rafael.calcnumerica.core.multi.Coordenadas.entries, { it.coordenadas }) { e, v -> e.copy(coordenadas = v) }
        agregar(
            Campo(
                "limites", { e -> JsonArray(e.limites.map { (a, b) -> JsonArray(listOf(JsonPrimitive(a), JsonPrimitive(b))) }) },
                { e, j -> e.copy(limites = j.jsonArray.map { p -> p.jsonArray[0].jsonPrimitive.content to p.jsonArray[1].jsonPrimitive.content }) },
                { e -> e.copy(limites = e.limites.mapIndexed { i, (a, b) -> if (i == 0) "${a}0" to "${b}1" else a to b }) },
            ),
        )
        texto("cajaMin", { it.cajaMin }) { e, v -> e.copy(cajaMin = v) }
        texto("cajaMax", { it.cajaMax }) { e, v -> e.copy(cajaMax = v) }
    }

    /** Fase 24B. */
    val CALOR_FISICO = formulario(es.rafael.calcnumerica.nativa.ui.fisica.EntradaCalor()) {
        texto("l", { it.l }) { e, v -> e.copy(l = v) }
        texto("k", { it.k }) { e, v -> e.copy(k = v) }
        texto("rho", { it.rho }) { e, v -> e.copy(rho = v) }
        texto("c", { it.c }) { e, v -> e.copy(c = v) }
        texto("inicial", { it.inicial }) { e, v -> e.copy(inicial = v) }
        texto("fuente", { it.fuente }) { e, v -> e.copy(fuente = v) }
        texto("izqValor", { it.izqValor }) { e, v -> e.copy(izqValor = v) }
        texto("izqH", { it.izqH }) { e, v -> e.copy(izqH = v) }
        texto("izqTInf", { it.izqTInf }) { e, v -> e.copy(izqTInf = v) }
        texto("izqEps", { it.izqEps }) { e, v -> e.copy(izqEps = v) }
        texto("derValor", { it.derValor }) { e, v -> e.copy(derValor = v) }
        texto("derH", { it.derH }) { e, v -> e.copy(derH = v) }
        texto("derTInf", { it.derTInf }) { e, v -> e.copy(derTInf = v) }
        texto("derEps", { it.derEps }) { e, v -> e.copy(derEps = v) }
        texto("tFinal", { it.tFinal }) { e, v -> e.copy(tFinal = v) }
        texto("nx", { it.nx }) { e, v -> e.copy(nx = v) }
        texto("nt", { it.nt }) { e, v -> e.copy(nt = v) }
        booleano("kelvin", { it.kelvin }) { e, v -> e.copy(kelvin = v) }
        booleano("crankNicolson", { it.crankNicolson }) { e, v -> e.copy(crankNicolson = v) }
        enumerado("izqTipo", es.rafael.calcnumerica.core.physics.TipoFronteraTermica.entries, { it.izqTipo }) { e, v -> e.copy(izqTipo = v) }
        enumerado("derTipo", es.rafael.calcnumerica.core.physics.TipoFronteraTermica.entries, { it.derTipo }) { e, v -> e.copy(derTipo = v) }
    }

    /** Fase 26D. */
    val MECANICA = formulario(es.rafael.calcnumerica.nativa.ui.fisica.EntradaMecanica()) {
        metodo("operacion", { it.operacion }) { e, v -> e.copy(operacion = v) }
        texto("gravedad", { it.gravedad }) { e, v -> e.copy(gravedad = v) }
        texto("longitud", { it.longitud }) { e, v -> e.copy(longitud = v) }
        texto("amplitud", { it.amplitud }) { e, v -> e.copy(amplitud = v) }
        texto("m1", { it.m1 }) { e, v -> e.copy(m1 = v) }
        texto("m2", { it.m2 }) { e, v -> e.copy(m2 = v) }
        texto("l1", { it.l1 }) { e, v -> e.copy(l1 = v) }
        texto("l2", { it.l2 }) { e, v -> e.copy(l2 = v) }
        texto("theta1", { it.theta1 }) { e, v -> e.copy(theta1 = v) }
        texto("theta2", { it.theta2 }) { e, v -> e.copy(theta2 = v) }
        texto("omega1", { it.omega1 }) { e, v -> e.copy(omega1 = v) }
        texto("omega2", { it.omega2 }) { e, v -> e.copy(omega2 = v) }
        texto("tFinal", { it.tFinal }) { e, v -> e.copy(tFinal = v) }
        texto("paso", { it.paso }) { e, v -> e.copy(paso = v) }
        texto("delta", { it.delta }) { e, v -> e.copy(delta = v) }
        texto("v0", { it.v0 }) { e, v -> e.copy(v0 = v) }
        texto("angulo", { it.angulo }) { e, v -> e.copy(angulo = v) }
        enumerado("rozamiento", es.rafael.calcnumerica.core.physics.Rozamiento.entries, { it.rozamiento }) { e, v -> e.copy(rozamiento = v) }
        texto("k", { it.k }) { e, v -> e.copy(k = v) }
    }

    /** Fase 26E. */
    val ELECTROSTATICA = formulario(es.rafael.calcnumerica.nativa.ui.fisica.EntradaElectrostatica()) {
        metodo("operacion", { it.operacion }) { e, v -> e.copy(operacion = v) }
        texto("cargas", { it.cargas }) { e, v -> e.copy(cargas = v) }
        texto("hilos", { it.hilos }) { e, v -> e.copy(hilos = v) }
        texto("corrientes", { it.corrientes }) { e, v -> e.copy(corrientes = v) }
        texto("conductores", { it.conductores }) { e, v -> e.copy(conductores = v) }
        texto("vista", { it.vista }) { e, v -> e.copy(vista = v) }
        texto("punto", { it.punto }) { e, v -> e.copy(punto = v) }
        texto("circulo", { it.circulo }) { e, v -> e.copy(circulo = v) }
        texto("celdas", { it.celdas }) { e, v -> e.copy(celdas = v) }
        texto("lineas", { it.lineas }) { e, v -> e.copy(lineas = v) }
    }

    /** Fase 26C. */
    val ENZIMAS = formulario(es.rafael.calcnumerica.nativa.ui.bio.EntradaEnzimas()) {
        metodo("operacion", { it.operacion }) { e, v -> e.copy(operacion = v) }
        enumerado("modelo", es.rafael.calcnumerica.core.bio.ModeloEnzima.entries, { it.modelo }) { e, v -> e.copy(modelo = v) }
        texto("datos", { it.datos }) { e, v -> e.copy(datos = v) }
        texto("dosis", { it.dosis }) { e, v -> e.copy(dosis = v) }
        texto("nivel", { it.nivel }) { e, v -> e.copy(nivel = v) }
    }

    /** Fase 26F. */
    val ACIDO_BASE = formulario(es.rafael.calcnumerica.nativa.ui.quimica.EntradaAcidoBase()) {
        metodo("operacion", { it.operacion }) { e, v -> e.copy(operacion = v) }
        texto("componentes", { it.componentes }) { e, v -> e.copy(componentes = v) }
        texto("titulante", { it.titulante }) { e, v -> e.copy(titulante = v) }
        texto("v0", { it.v0 }) { e, v -> e.copy(v0 = v) }
        texto("vFinal", { it.vFinal }) { e, v -> e.copy(vFinal = v) }
        texto("puntos", { it.puntos }) { e, v -> e.copy(puntos = v) }
        texto("pKw", { it.pKw }) { e, v -> e.copy(pKw = v) }
    }

    /** Fase 26A. */
    val FARMACOCINETICA = formulario(es.rafael.calcnumerica.nativa.ui.bio.EntradaFarmaco()) {
        metodo("operacion", { it.operacion }) { e, v -> e.copy(operacion = v) }
        enumerado("modelo", es.rafael.calcnumerica.core.bio.ModeloPK.entries, { it.modelo }) { e, v -> e.copy(modelo = v) }
        enumerado("via", es.rafael.calcnumerica.core.bio.ViaPK.entries, { it.via }) { e, v -> e.copy(via = v) }
        texto("cantidad", { it.cantidad }) { e, v -> e.copy(cantidad = v) }
        texto("duracion", { it.duracion }) { e, v -> e.copy(duracion = v) }
        texto("nDosis", { it.nDosis }) { e, v -> e.copy(nDosis = v) }
        texto("intervalo", { it.intervalo }) { e, v -> e.copy(intervalo = v) }
        texto("k10", { it.k10 }) { e, v -> e.copy(k10 = v) }
        texto("v", { it.v }) { e, v -> e.copy(v = v) }
        texto("k12", { it.k12 }) { e, v -> e.copy(k12 = v) }
        texto("k21", { it.k21 }) { e, v -> e.copy(k21 = v) }
        texto("ka", { it.ka }) { e, v -> e.copy(ka = v) }
        texto("f", { it.f }) { e, v -> e.copy(f = v) }
        texto("tFinal", { it.tFinal }) { e, v -> e.copy(tFinal = v) }
        texto("datos", { it.datos }) { e, v -> e.copy(datos = v) }
        texto("nivel", { it.nivel }) { e, v -> e.copy(nivel = v) }
    }

    /** Fase 26O. */
    val CINETICA_QUIMICA = formulario(es.rafael.calcnumerica.nativa.ui.quimica.EntradaCinetica()) {
        metodo("operacion", { it.operacion }) { e, v -> e.copy(operacion = v) }
        texto("mecanismo", { it.mecanismo }) { e, v -> e.copy(mecanismo = v) }
        texto("parametros", { it.parametros }) { e, v -> e.copy(parametros = v) }
        texto("iniciales", { it.iniciales }) { e, v -> e.copy(iniciales = v) }
        texto("tFinal", { it.tFinal }) { e, v -> e.copy(tFinal = v) }
        texto("puntos", { it.puntos }) { e, v -> e.copy(puntos = v) }
        metodo("integrador", { it.metodo }) { e, v -> e.copy(metodo = v) }
        booleano("logaritmico", { it.logaritmico }) { e, v -> e.copy(logaritmico = v) }
        texto("intermedias", { it.intermedias }) { e, v -> e.copy(intermedias = v) }
        texto("ajustar", { it.ajustar }) { e, v -> e.copy(ajustar = v) }
        texto("observadas", { it.observadas }) { e, v -> e.copy(observadas = v) }
        texto("datos", { it.datos }) { e, v -> e.copy(datos = v) }
        texto("realizaciones", { it.realizaciones }) { e, v -> e.copy(realizaciones = v) }
        texto("semilla", { it.semilla }) { e, v -> e.copy(semilla = v) }
        texto("nivel", { it.nivel }) { e, v -> e.copy(nivel = v) }
    }

    /** Fase 26K. */
    val OPTICA = formulario(es.rafael.calcnumerica.nativa.ui.fisica.EntradaOptica()) {
        metodo("operacion", { it.operacion }) { e, v -> e.copy(operacion = v) }
        texto("elementos", { it.elementos }) { e, v -> e.copy(elementos = v) }
        texto("objeto", { it.objeto }) { e, v -> e.copy(objeto = v) }
        texto("altura", { it.altura }) { e, v -> e.copy(altura = v) }
        texto("indices", { it.indices }) { e, v -> e.copy(indices = v) }
        texto("angulo", { it.angulo }) { e, v -> e.copy(angulo = v) }
        enumerado("abertura", es.rafael.calcnumerica.nativa.ui.fisica.ModoAbertura.entries, { it.abertura }) { e, v -> e.copy(abertura = v) }
        texto("a", { it.a }) { e, v -> e.copy(a = v) }
        texto("d", { it.d }) { e, v -> e.copy(d = v) }
        texto("n", { it.n }) { e, v -> e.copy(n = v) }
        texto("lambda", { it.lambda }) { e, v -> e.copy(lambda = v) }
        texto("maximo", { it.maximo }) { e, v -> e.copy(maximo = v) }
        texto("tramos", { it.tramos }) { e, v -> e.copy(tramos = v) }
        texto("z", { it.z }) { e, v -> e.copy(z = v) }
        texto("xMin", { it.xMin }) { e, v -> e.copy(xMin = v) }
        texto("xMax", { it.xMax }) { e, v -> e.copy(xMax = v) }
    }

    /** Fase 26L. */
    val TERMODINAMICA = formulario(es.rafael.calcnumerica.nativa.ui.fisica.EntradaTermo()) {
        metodo("operacion", { it.operacion }) { e, v -> e.copy(operacion = v) }
        enumerado("ecuacion", es.rafael.calcnumerica.core.physics.EcuacionEstado.entries, { it.ecuacion }) { e, v -> e.copy(ecuacion = v) }
        texto("a", { it.a }) { e, v -> e.copy(a = v) }
        texto("b", { it.b }) { e, v -> e.copy(b = v) }
        texto("temperaturas", { it.temperaturas }) { e, v -> e.copy(temperaturas = v) }
        texto("vMin", { it.vMin }) { e, v -> e.copy(vMin = v) }
        texto("vMax", { it.vMax }) { e, v -> e.copy(vMax = v) }
        enumerado("ciclo", es.rafael.calcnumerica.nativa.ui.fisica.TipoCiclo.entries, { it.ciclo }) { e, v -> e.copy(ciclo = v) }
        texto("gamma", { it.gamma }) { e, v -> e.copy(gamma = v) }
        texto("n", { it.n }) { e, v -> e.copy(n = v) }
        texto("tc", { it.tc }) { e, v -> e.copy(tc = v) }
        texto("tf", { it.tf }) { e, v -> e.copy(tf = v) }
        texto("v1", { it.v1 }) { e, v -> e.copy(v1 = v) }
        texto("v2", { it.v2 }) { e, v -> e.copy(v2 = v) }
        texto("t1", { it.t1 }) { e, v -> e.copy(t1 = v) }
        texto("r", { it.r }) { e, v -> e.copy(r = v) }
        texto("t3", { it.t3 }) { e, v -> e.copy(t3 = v) }
        texto("rc", { it.rc }) { e, v -> e.copy(rc = v) }
        texto("rp", { it.rp }) { e, v -> e.copy(rp = v) }
        texto("pInicial", { it.pInicial }) { e, v -> e.copy(pInicial = v) }
        texto("vInicial", { it.vInicial }) { e, v -> e.copy(vInicial = v) }
        texto("procesos", { it.procesos }) { e, v -> e.copy(procesos = v) }
    }

    /** Fase 26I. */
    val REACCION_DIFUSION = formulario(es.rafael.calcnumerica.nativa.ui.bio.EntradaRD()) {
        metodo("operacion", { it.operacion }) { e, v -> e.copy(operacion = v) }
        enumerado("modelo", es.rafael.calcnumerica.core.bio.ModeloRD.entries, { it.modelo }) { e, v -> e.copy(modelo = v) }
        texto("parametros", { it.parametros }) { e, v -> e.copy(parametros = v) }
        texto("du", { it.du }) { e, v -> e.copy(du = v) }
        texto("dv", { it.dv }) { e, v -> e.copy(dv = v) }
        texto("f", { it.f }) { e, v -> e.copy(f = v) }
        texto("g", { it.g }) { e, v -> e.copy(g = v) }
        booleano("dosD", { it.dosD }) { e, v -> e.copy(dosD = v) }
        booleano("periodico", { it.periodico }) { e, v -> e.copy(periodico = v) }
        texto("celdas", { it.celdas }) { e, v -> e.copy(celdas = v) }
        texto("longitud", { it.longitud }) { e, v -> e.copy(longitud = v) }
        texto("dt", { it.dt }) { e, v -> e.copy(dt = v) }
        texto("tFinal", { it.tFinal }) { e, v -> e.copy(tFinal = v) }
        texto("fotogramas", { it.fotogramas }) { e, v -> e.copy(fotogramas = v) }
        texto("semilla", { it.semilla }) { e, v -> e.copy(semilla = v) }
    }

    /** Fase 26M. */
    val FISICA_ESTADISTICA = formulario(es.rafael.calcnumerica.nativa.ui.fisica.EntradaMC()) {
        metodo("operacion", { it.operacion }) { e, v -> e.copy(operacion = v) }
        texto("lado", { it.lado }) { e, v -> e.copy(lado = v) }
        texto("temperatura", { it.temperatura }) { e, v -> e.copy(temperatura = v) }
        texto("campo", { it.campo }) { e, v -> e.copy(campo = v) }
        texto("barridos", { it.barridos }) { e, v -> e.copy(barridos = v) }
        enumerado("dinamica", es.rafael.calcnumerica.core.physics.DinamicaIsing.entries, { it.dinamica }) { e, v -> e.copy(dinamica = v) }
        texto("fotogramas", { it.fotogramas }) { e, v -> e.copy(fotogramas = v) }
        texto("semilla", { it.semilla }) { e, v -> e.copy(semilla = v) }
        texto("tMin", { it.tMin }) { e, v -> e.copy(tMin = v) }
        texto("tMax", { it.tMax }) { e, v -> e.copy(tMax = v) }
        texto("nT", { it.nT }) { e, v -> e.copy(nT = v) }
        texto("termalizacion", { it.termalizacion }) { e, v -> e.copy(termalizacion = v) }
        texto("medida", { it.medida }) { e, v -> e.copy(medida = v) }
        texto("dimension", { it.dimension }) { e, v -> e.copy(dimension = v) }
        texto("pasos", { it.pasos }) { e, v -> e.copy(pasos = v) }
        texto("caminantes", { it.caminantes }) { e, v -> e.copy(caminantes = v) }
        texto("p", { it.p }) { e, v -> e.copy(p = v) }
        texto("replicas", { it.replicas }) { e, v -> e.copy(replicas = v) }
        texto("pMin", { it.pMin }) { e, v -> e.copy(pMin = v) }
        texto("pMax", { it.pMax }) { e, v -> e.copy(pMax = v) }
        texto("puntos", { it.puntos }) { e, v -> e.copy(puntos = v) }
    }

    /** Fase 26G. */
    val GENETICA = formulario(es.rafael.calcnumerica.nativa.ui.bio.EntradaGenetica()) {
        metodo("operacion", { it.operacion }) { e, v -> e.copy(operacion = v) }
        texto("nAA", { it.nAA }) { e, v -> e.copy(nAA = v) }
        texto("nAa", { it.nAa }) { e, v -> e.copy(nAa = v) }
        texto("naa", { it.naa }) { e, v -> e.copy(naa = v) }
        texto("p0", { it.p0 }) { e, v -> e.copy(p0 = v) }
        texto("eficacias", { it.eficacias }) { e, v -> e.copy(eficacias = v) }
        texto("mu", { it.mu }) { e, v -> e.copy(mu = v) }
        texto("nu", { it.nu }) { e, v -> e.copy(nu = v) }
        texto("generaciones", { it.generaciones }) { e, v -> e.copy(generaciones = v) }
        texto("n", { it.n }) { e, v -> e.copy(n = v) }
        texto("replicas", { it.replicas }) { e, v -> e.copy(replicas = v) }
        texto("semilla", { it.semilla }) { e, v -> e.copy(semilla = v) }
    }

    /** Fase 26H. */
    val NEURONAS = formulario(es.rafael.calcnumerica.nativa.ui.bio.EntradaNeuronas()) {
        metodo("operacion", { it.operacion }) { e, v -> e.copy(operacion = v) }
        enumerado("modo", es.rafael.calcnumerica.nativa.ui.bio.ModoNeurona.entries, { it.modo }) { e, v -> e.copy(modo = v) }
        texto("corriente", { it.corriente }) { e, v -> e.copy(corriente = v) }
        texto("tFinal", { it.tFinal }) { e, v -> e.copy(tFinal = v) }
        texto("iMin", { it.iMin }) { e, v -> e.copy(iMin = v) }
        texto("iMax", { it.iMax }) { e, v -> e.copy(iMax = v) }
        texto("puntos", { it.puntos }) { e, v -> e.copy(puntos = v) }
    }

    /** Fase 26J. */
    val SCHRODINGER_TIEMPO = formulario(es.rafael.calcnumerica.nativa.ui.fisica.EntradaSchrodingerTiempo()) {
        texto("potencial", { it.potencial }) { e, v -> e.copy(potencial = v) }
        texto("masa", { it.masa }) { e, v -> e.copy(masa = v) }
        texto("a", { it.a }) { e, v -> e.copy(a = v) }
        texto("b", { it.b }) { e, v -> e.copy(b = v) }
        texto("n", { it.n }) { e, v -> e.copy(n = v) }
        texto("x0", { it.x0 }) { e, v -> e.copy(x0 = v) }
        texto("sigma0", { it.sigma0 }) { e, v -> e.copy(sigma0 = v) }
        texto("k0", { it.k0 }) { e, v -> e.copy(k0 = v) }
        texto("dt", { it.dt }) { e, v -> e.copy(dt = v) }
        texto("tFinal", { it.tFinal }) { e, v -> e.copy(tFinal = v) }
        booleano("absorbente", { it.absorbente }) { e, v -> e.copy(absorbente = v) }
        texto("umbral", { it.umbral }) { e, v -> e.copy(umbral = v) }
    }

    /** Fase 26N. */
    val TUBERIAS = formulario(es.rafael.calcnumerica.nativa.ui.fisica.EntradaTuberias()) {
        metodo("operacion", { it.operacion }) { e, v -> e.copy(operacion = v) }
        texto("diametro", { it.diametro }) { e, v -> e.copy(diametro = v) }
        texto("rugosidad", { it.rugosidad }) { e, v -> e.copy(rugosidad = v) }
        texto("caudal", { it.caudal }) { e, v -> e.copy(caudal = v) }
        texto("viscosidad", { it.viscosidad }) { e, v -> e.copy(viscosidad = v) }
        texto("longitud", { it.longitud }) { e, v -> e.copy(longitud = v) }
        texto("densidad", { it.densidad }) { e, v -> e.copy(densidad = v) }
        texto("nudos", { it.nudos }) { e, v -> e.copy(nudos = v) }
        texto("tramos", { it.tramos }) { e, v -> e.copy(tramos = v) }
    }

    /** Fase 24C. */
    val CRECIMIENTO = formulario(es.rafael.calcnumerica.nativa.ui.bio.EntradaCrecimiento()) {
        metodo("operacion", { it.operacion }) { e, v -> e.copy(operacion = v) }
        booleano("exponencial", { it.exponencial }) { e, v -> e.copy(exponencial = v) }
        booleano("logistico", { it.logistico }) { e, v -> e.copy(logistico = v) }
        booleano("gompertz", { it.gompertz }) { e, v -> e.copy(gompertz = v) }
        booleano("richards", { it.richards }) { e, v -> e.copy(richards = v) }
        texto("n0", { it.n0 }) { e, v -> e.copy(n0 = v) }
        texto("r", { it.r }) { e, v -> e.copy(r = v) }
        texto("k", { it.k }) { e, v -> e.copy(k = v) }
        texto("nu", { it.nu }) { e, v -> e.copy(nu = v) }
        texto("tFinal", { it.tFinal }) { e, v -> e.copy(tFinal = v) }
        texto("puntos", { it.puntos }) { e, v -> e.copy(puntos = v) }
        texto("datos", { it.datos }) { e, v -> e.copy(datos = v) }
        texto("variable", { it.variable }) { e, v -> e.copy(variable = v) }
        texto("nivel", { it.nivel }) { e, v -> e.copy(nivel = v) }
        texto("fecundidades", { it.fecundidades }) { e, v -> e.copy(fecundidades = v) }
        texto("supervivencias", { it.supervivencias }) { e, v -> e.copy(supervivencias = v) }
        texto("matrizLeslie", { it.matrizLeslie }) { e, v -> e.copy(matrizLeslie = v) }
        texto("poblacion", { it.poblacion }) { e, v -> e.copy(poblacion = v) }
        texto("generaciones", { it.generaciones }) { e, v -> e.copy(generaciones = v) }
    }

    /** Fase 24E. */
    val ECOLOGIA = formulario(es.rafael.calcnumerica.nativa.ui.bio.EntradaEcologia()) {
        metodo("operacion", { it.operacion }) { e, v -> e.copy(operacion = v) }
        enumerado("tipo", es.rafael.calcnumerica.nativa.ui.bio.TipoModeloEco.entries, { it.tipo }) { e, v -> e.copy(tipo = v) }
        enumerado("medida", es.rafael.calcnumerica.core.bio.MedidaEcologica.entries, { it.medida }) { e, v -> e.copy(medida = v) }
        texto("parametros", { it.parametros }) { e, v -> e.copy(parametros = v) }
        texto("ecuaciones", { it.ecuaciones }) { e, v -> e.copy(ecuaciones = v) }
        texto("x0", { it.x0 }) { e, v -> e.copy(x0 = v) }
        texto("t1", { it.t1 }) { e, v -> e.copy(t1 = v) }
        texto("parametroBarrido", { it.parametroBarrido }) { e, v -> e.copy(parametroBarrido = v) }
        texto("desde", { it.desde }) { e, v -> e.copy(desde = v) }
        texto("hasta", { it.hasta }) { e, v -> e.copy(hasta = v) }
        texto("puntos", { it.puntos }) { e, v -> e.copy(puntos = v) }
    }

    /** Fase 24F. */
    val EPIDEMIAS = formulario(es.rafael.calcnumerica.nativa.ui.bio.EntradaEpidemia()) {
        metodo("operacion", { it.operacion }) { e, v -> e.copy(operacion = v) }
        enumerado("tipo", es.rafael.calcnumerica.nativa.ui.bio.TipoModeloEpi.entries, { it.tipo }) { e, v -> e.copy(tipo = v) }
        enumerado("medida", es.rafael.calcnumerica.core.bio.MedidaEpidemia.entries, { it.medida }) { e, v -> e.copy(medida = v) }
        booleano("vital", { it.vital }) { e, v -> e.copy(vital = v) }
        texto("parametros", { it.parametros }) { e, v -> e.copy(parametros = v) }
        texto("n", { it.n }) { e, v -> e.copy(n = v) }
        texto("iniciales", { it.iniciales }) { e, v -> e.copy(iniciales = v) }
        texto("intervenciones", { it.intervenciones }) { e, v -> e.copy(intervenciones = v) }
        texto("reacciones", { it.reacciones }) { e, v -> e.copy(reacciones = v) }
        texto("t1", { it.t1 }) { e, v -> e.copy(t1 = v) }
        texto("realizaciones", { it.realizaciones }) { e, v -> e.copy(realizaciones = v) }
        texto("semilla", { it.semilla }) { e, v -> e.copy(semilla = v) }
        texto("parametroBarrido", { it.parametroBarrido }) { e, v -> e.copy(parametroBarrido = v) }
        texto("desde", { it.desde }) { e, v -> e.copy(desde = v) }
        texto("hasta", { it.hasta }) { e, v -> e.copy(hasta = v) }
        texto("puntos", { it.puntos }) { e, v -> e.copy(puntos = v) }
    }

    /** Fases 24G y 24H. */
    val TEJIDO = formulario(es.rafael.calcnumerica.nativa.ui.bio.EntradaTejido()) {
        metodo("operacion", { it.operacion }) { e, v -> e.copy(operacion = v) }
        enumerado("patron", es.rafael.calcnumerica.nativa.ui.bio.PatronVida.entries, { it.patron }) { e, v -> e.copy(patron = v) }
        booleano("periodico", { it.periodico }) { e, v -> e.copy(periodico = v) }
        booleano("vonNeumann", { it.vonNeumann }) { e, v -> e.copy(vonNeumann = v) }
        texto("filas", { it.filas }) { e, v -> e.copy(filas = v) }
        texto("columnas", { it.columnas }) { e, v -> e.copy(columnas = v) }
        texto("pasos", { it.pasos }) { e, v -> e.copy(pasos = v) }
        texto("semilla", { it.semilla }) { e, v -> e.copy(semilla = v) }
        texto("divisionA", { it.divisionA }) { e, v -> e.copy(divisionA = v) }
        texto("divisionB", { it.divisionB }) { e, v -> e.copy(divisionB = v) }
        texto("muerteA", { it.muerteA }) { e, v -> e.copy(muerteA = v) }
        texto("muerteB", { it.muerteB }) { e, v -> e.copy(muerteB = v) }
        texto("migracion", { it.migracion }) { e, v -> e.copy(migracion = v) }
        texto("fraccionB", { it.fraccionB }) { e, v -> e.copy(fraccionB = v) }
        texto("radio", { it.radio }) { e, v -> e.copy(radio = v) }
        texto("jAA", { it.jAA }) { e, v -> e.copy(jAA = v) }
        texto("jBB", { it.jBB }) { e, v -> e.copy(jBB = v) }
        texto("jAB", { it.jAB }) { e, v -> e.copy(jAB = v) }
        texto("jMedio", { it.jMedio }) { e, v -> e.copy(jMedio = v) }
        texto("temperatura", { it.temperatura }) { e, v -> e.copy(temperatura = v) }
        texto("regla", { it.regla }) { e, v -> e.copy(regla = v) }
        texto("densidad", { it.densidad }) { e, v -> e.copy(densidad = v) }
    }

    /** Fase 23F. */
    val ORBITAL = formulario(es.rafael.calcnumerica.nativa.ui.fisica.EntradaOrbital()) {
        entero("dimension", { it.dimension }, { e, v -> e.copy(dimension = v) }) { if (it == 2) 3 else 2 }
        texto("cuerpos", { it.cuerpos }) { e, v -> e.copy(cuerpos = v) }
        texto("g", { it.g }) { e, v -> e.copy(g = v) }
        texto("suavizado", { it.suavizado }) { e, v -> e.copy(suavizado = v) }
        metodo("metodo", { it.metodo }) { e, v -> e.copy(metodo = v) }
        texto("t1", { it.t1 }) { e, v -> e.copy(t1 = v) }
        texto("paso", { it.paso }) { e, v -> e.copy(paso = v) }
        texto("rtol", { it.rtol }) { e, v -> e.copy(rtol = v) }
        texto("puntos", { it.puntos }) { e, v -> e.copy(puntos = v) }
    }

    /** Fase 23H. */
    val ELEMENTOS_FINITOS = formulario(es.rafael.calcnumerica.nativa.ui.fem.EntradaEF()) {
        entero("dimension", { it.dimension }, { e, v -> e.copy(dimension = v) }) { if (it == 2) 1 else 2 }
        metodo("operacion", { it.operacion }) { e, v -> e.copy(operacion = v) }
        texto("poligono", { it.poligono }) { e, v -> e.copy(poligono = v) }
        texto("agujeros", { it.agujeros }) { e, v -> e.copy(agujeros = v) }
        texto("areaMaxima", { it.areaMaxima }) { e, v -> e.copy(areaMaxima = v) }
        texto("anguloMinimo", { it.anguloMinimo }) { e, v -> e.copy(anguloMinimo = v) }
        texto("k", { it.k }) { e, v -> e.copy(k = v) }
        texto("c", { it.c }) { e, v -> e.copy(c = v) }
        texto("f", { it.f }) { e, v -> e.copy(f = v) }
        texto("dirichlet", { it.dirichlet }) { e, v -> e.copy(dirichlet = v) }
        texto("ladosNeumann", { it.ladosNeumann }) { e, v -> e.copy(ladosNeumann = v) }
        texto("flujo", { it.flujo }) { e, v -> e.copy(flujo = v) }
        texto("exacta", { it.exacta }) { e, v -> e.copy(exacta = v) }
        texto("refinamientos", { it.refinamientos }) { e, v -> e.copy(refinamientos = v) }
        texto("modos", { it.modos }) { e, v -> e.copy(modos = v) }
        texto("a", { it.a }) { e, v -> e.copy(a = v) }
        texto("b", { it.b }) { e, v -> e.copy(b = v) }
        texto("elementos", { it.elementos }) { e, v -> e.copy(elementos = v) }
        booleano("izqNeumann", { it.izqNeumann }) { e, v -> e.copy(izqNeumann = v) }
        texto("izqValor", { it.izqValor }) { e, v -> e.copy(izqValor = v) }
        booleano("derNeumann", { it.derNeumann }) { e, v -> e.copy(derNeumann = v) }
        texto("derValor", { it.derValor }) { e, v -> e.copy(derValor = v) }
    }

    val MULTIPLES = formulario(EntradaMultiple()) {
        entero("dimension", { it.dimension }, { e, v -> e.copy(dimension = v) }) { if (it == 2) 3 else 2 }
        enumerado("coordenadas", es.rafael.calcnumerica.core.multi.Coordenadas.entries, { it.coordenadas }) { e, v -> e.copy(coordenadas = v) }
        texto("integrando", { it.integrando }) { e, v -> e.copy(integrando = v) }
        agregar(
            Campo(
                "limites", { e -> JsonArray(e.limites.map { (a, b) -> JsonArray(listOf(JsonPrimitive(a), JsonPrimitive(b))) }) },
                { e, j -> e.copy(limites = j.jsonArray.map { p -> p.jsonArray[0].jsonPrimitive.content to p.jsonArray[1].jsonPrimitive.content }) },
                { e -> e.copy(limites = e.limites.mapIndexed { i, (a, b) -> if (i == 0) "${a}0" to "${b}1" else a to b }) },
            ),
        )
        entero("puntos", { it.puntos }, { e, v -> e.copy(puntos = v) }) { if (it == 5) 3 else 5 }
        texto("tolRel", { it.tolRel }) { e, v -> e.copy(tolRel = v) }
        booleano("montecarlo", { it.montecarlo }) { e, v -> e.copy(montecarlo = v) }
        texto("muestras", { it.muestras }) { e, v -> e.copy(muestras = v) }
        texto("semilla", { it.semilla }) { e, v -> e.copy(semilla = v) }
        booleano("halton", { it.halton }) { e, v -> e.copy(halton = v) }
    }

    val TRES_D = formulario(EntradaTresD()) {
        enumerado("tipo", TipoTresD.entries, { it.tipo }) { e, v -> e.copy(tipo = v) }
        texto("funcion", { it.funcion }) { e, v -> e.copy(funcion = v) }
        texto("xMin", { it.xMin }) { e, v -> e.copy(xMin = v) }
        texto("xMax", { it.xMax }) { e, v -> e.copy(xMax = v) }
        texto("yMin", { it.yMin }) { e, v -> e.copy(yMin = v) }
        texto("yMax", { it.yMax }) { e, v -> e.copy(yMax = v) }
        texto("malla", { it.malla }) { e, v -> e.copy(malla = v) }
        texto("fx", { it.fx }) { e, v -> e.copy(fx = v) }
        texto("fy", { it.fy }) { e, v -> e.copy(fy = v) }
        texto("fz", { it.fz }) { e, v -> e.copy(fz = v) }
        texto("t0", { it.t0 }) { e, v -> e.copy(t0 = v) }
        texto("t1", { it.t1 }) { e, v -> e.copy(t1 = v) }
        texto("puntos", { it.puntos }) { e, v -> e.copy(puntos = v) }
        texto("zMin", { it.zMin }) { e, v -> e.copy(zMin = v) }
        texto("zMax", { it.zMax }) { e, v -> e.copy(zMax = v) }
        texto("u0", { it.u0 }) { e, v -> e.copy(u0 = v) }
        texto("u1", { it.u1 }) { e, v -> e.copy(u1 = v) }
        texto("v0", { it.v0 }) { e, v -> e.copy(v0 = v) }
        texto("v1", { it.v1 }) { e, v -> e.copy(v1 = v) }
    }

    val CONVERSOR = formulario(EntradaConversor()) {
        enumerado("magnitud", es.rafael.calcnumerica.core.units.Magnitud.entries, { it.magnitud }) { e, v -> e.copy(magnitud = v) }
        texto("valor", { it.valor }) { e, v -> e.copy(valor = v) }
        texto("de", { it.de }) { e, v -> e.copy(de = v) }
        texto("a", { it.a }) { e, v -> e.copy(a = v) }
    }

    val COMPARACIONES = formulario(EntradaCmp()) {
        enumerado("herramienta", Herramienta.entries, { it.herramienta }) { e, v -> e.copy(herramienta = v) }
        enumerado("area", AreaCmp.entries, { it.area }) { e, v -> e.copy(area = v) }
        texto("funcion", { it.funcion }) { e, v -> e.copy(funcion = v) }
        texto("a", { it.a }) { e, v -> e.copy(a = v) }
        texto("b", { it.b }) { e, v -> e.copy(b = v) }
        texto("punto", { it.punto }) { e, v -> e.copy(punto = v) }
        texto("ecuacion", { it.ecuacion }) { e, v -> e.copy(ecuacion = v) }
        texto("y0", { it.y0 }) { e, v -> e.copy(y0 = v) }
        texto("t0", { it.t0 }) { e, v -> e.copy(t0 = v) }
        texto("t1", { it.t1 }) { e, v -> e.copy(t1 = v) }
        texto("h", { it.h }) { e, v -> e.copy(h = v) }
        texto("parametro", { it.parametro }) { e, v -> e.copy(parametro = v) }
        texto("desde", { it.desde }) { e, v -> e.copy(desde = v) }
        texto("hasta", { it.hasta }) { e, v -> e.copy(hasta = v) }
        texto("puntos", { it.puntos }) { e, v -> e.copy(puntos = v) }
        metodo("metodo", { it.metodo }) { e, v -> e.copy(metodo = v) }
        texto("precision", { it.precision }) { e, v -> e.copy(precision = v) }
        texto("niveles", { it.niveles }) { e, v -> e.copy(niveles = v) }
        texto("inicial", { it.inicial }) { e, v -> e.copy(inicial = v) }
        texto("exacto", { it.exacto }) { e, v -> e.copy(exacto = v) }
    }
}

/**
 * Guarda lo escrito en un formulario ([entrada]) con el estado de la pantalla, y lo devuelve al ViewModel ([restaurar]) SOLO si ese ViewModel es
 * nuevo ([dueno] distinto del que lo guardó): pasa cuando Android cerró la app en segundo plano y la vuelve a abrir en esta pantalla. Al volver a
 * la pantalla en la misma sesión (desde otra pantalla, o tras girar el móvil) el ViewModel es el mismo y no se toca nada: así no se pisa lo que otra
 * pantalla acaba de insertar (la Ayuda o «Insertar» de Variables escriben en el editor de la calculadora).
 */
@Composable
fun <T> RecordarFormulario(entrada: T, formulario: Formulario<T>, dueno: Any, restaurar: (T) -> Unit) {
    // fase 29E: este formulario es el de la pantalla abierta (para el historial de sus cálculos)
    val activo = LocalFormularioActivo.current
    val actual = androidx.compose.runtime.rememberUpdatedState(entrada)
    val alRestaurar = androidx.compose.runtime.rememberUpdatedState(restaurar)
    androidx.compose.runtime.DisposableEffect(activo, formulario) {
        activo?.activar(formulario.clave, { formulario.guardar(actual.value).takeIf { it.length <= Formulario.MAX_CARACTERES } }) { t -> formulario.restaurar(t)?.let { alRestaurar.value(it) } }
        onDispose { activo?.soltar(formulario.clave) }
    }
    var guardado by rememberSaveable { mutableStateOf<String?>(null) }
    var duenoGuardado by rememberSaveable { mutableIntStateOf(0) }
    val id = System.identityHashCode(dueno)
    val alEntrar = remember { guardado.takeIf { duenoGuardado != id } }
    LaunchedEffect(Unit) {
        alEntrar?.let { formulario.restaurar(it) }?.let { if (it != entrada) restaurar(it) }
    }
    LaunchedEffect(entrada) {
        guardado = formulario.guardar(entrada).takeIf { it.length <= Formulario.MAX_CARACTERES }
        duenoGuardado = id
    }
}


/**
 * Fase 29E: el formulario de la pantalla abierta (lo registra [RecordarFormulario]) y los últimos cálculos de cada módulo del proyecto: el armazón
 * guarda uno al llegar un resultado pedido y los ofrece para volver a ellos. Lo da la navegación; sin ella (pruebas de una pantalla suelta), nada.
 */
class FormularioActivo(private val sesion: es.rafael.calcnumerica.nativa.sesion.SesionCalculo) {
    var clave by mutableStateOf<String?>(null)
        private set
    private var guardar: () -> String? = { null }
    private var restaurar: (String) -> Unit = {}

    /** Los últimos cálculos de cada formulario del proyecto. */
    val historiales get() = sesion.historiales

    fun activar(clave: String, guardar: () -> String?, restaurar: (String) -> Unit) {
        this.clave = clave
        this.guardar = guardar
        this.restaurar = restaurar
    }

    fun soltar(clave: String) {
        if (this.clave == clave) this.clave = null
    }

    /** Anota el formulario tal como está, con su [resumen], como el último cálculo de su módulo. */
    suspend fun anotar(resumen: String) {
        val c = clave ?: return
        val datos = guardar() ?: return
        sesion.anotarEnHistorial(c, resumen, datos)
    }

    /** Vuelve a poner en el formulario los datos de un cálculo anterior. */
    fun volverA(datos: String) = restaurar(datos)
}

val LocalFormularioActivo = androidx.compose.runtime.staticCompositionLocalOf<FormularioActivo?> { null }
