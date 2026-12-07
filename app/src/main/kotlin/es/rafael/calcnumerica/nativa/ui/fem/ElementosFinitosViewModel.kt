package es.rafael.calcnumerica.nativa.ui.fem

import es.rafael.calcnumerica.core.plataforma.ExcepcionLigera
import java.lang.Math
import java.lang.System
import es.rafael.calcnumerica.core.plataforma.sincronizado
import es.rafael.calcnumerica.core.formato.formatearRaiz
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Trabajo
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.CompiladorReal
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.fem.CondicionFem
import es.rafael.calcnumerica.core.fem.CondicionFem1D
import es.rafael.calcnumerica.core.fem.EstudioFem2D
import es.rafael.calcnumerica.core.fem.Fem1D
import es.rafael.calcnumerica.core.fem.Fem2D
import es.rafael.calcnumerica.core.fem.ModosFem
import es.rafael.calcnumerica.core.fem.ProblemaFem2D
import es.rafael.calcnumerica.core.fem.SolucionFem1D
import es.rafael.calcnumerica.core.mesh.Frontera
import es.rafael.calcnumerica.core.mesh.Malla
import es.rafael.calcnumerica.core.mesh.Mallador
import es.rafael.calcnumerica.core.mesh.OpcionesMalla
import es.rafael.calcnumerica.core.mesh.Poligono
import es.rafael.calcnumerica.core.plot.EjeSpec
import es.rafael.calcnumerica.core.plot.Graficos2D
import es.rafael.calcnumerica.core.plot.GraficosMalla
import es.rafael.calcnumerica.core.plot.PlotScene
import es.rafael.calcnumerica.core.plot.Polilinea
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.ejecucion.EjecutorCalculos
import es.rafael.calcnumerica.nativa.ejecucion.EstadoTrabajo
import es.rafael.calcnumerica.nativa.sesion.SesionCalculo
import es.rafael.calcnumerica.nativa.ui.raices.InterpreteRaices
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicReference

/** Las operaciones en 2D (en 1D solo hay «resolver»). */
val OPERACIONES_EF_2D: List<MetodoId> = listOf(MetodoId.FEM_POISSON_2D, MetodoId.FEM_MODAL, MetodoId.MALLA_DELAUNAY)

/** El formulario de «Elementos finitos» (fase 23H). En 1D, x ∈ [a, b]; en 2D, un polígono (un vértice por línea) con agujeros opcionales. */
data class EntradaEF(
    val dimension: Int = 2,
    val operacion: MetodoId = MetodoId.FEM_POISSON_2D,
    val poligono: String = "0, 0\n1, 0\n1, 1\n0, 1",
    /** Los agujeros: un vértice por línea; una línea en blanco separa dos agujeros. */
    val agujeros: String = "",
    val areaMaxima: String = "0.01",
    val anguloMinimo: String = "25",
    val k: String = "1",
    val c: String = "0",
    val f: String = "2*pi^2*sin(pi*x)*sin(pi*y)",
    /** Dirichlet u = g(x, y) en los lados que no son Neumann. */
    val dirichlet: String = "0",
    /** Los lados con Neumann: «1, 3» (lados del polígono, desde 1), «A1» (todo el agujero 1) o «A1.2» (lado 2 del agujero 1). */
    val ladosNeumann: String = "",
    /** El flujo k·∂u/∂n = h(x, y) en los lados de Neumann. */
    val flujo: String = "0",
    /** La solución exacta, si se conoce (para los errores del estudio de convergencia). */
    val exacta: String = "sin(pi*x)*sin(pi*y)",
    val refinamientos: String = "2",
    val modos: String = "4",
    // 1D
    val a: String = "0",
    val b: String = "1",
    val elementos: String = "20",
    val izqNeumann: Boolean = false,
    val izqValor: String = "0",
    val derNeumann: Boolean = false,
    val derValor: String = "0",
)

enum class CampoEF(@StringRes val nombre: Int) {
    POLIGONO(R.string.ef_campo_poligono), AGUJEROS(R.string.ef_campo_agujeros), AREA(R.string.ef_campo_area), ANGULO(R.string.ef_campo_angulo),
    K(R.string.ef_campo_k), C(R.string.ef_campo_c), F(R.string.ef_campo_f), DIRICHLET(R.string.ef_campo_dirichlet), NEUMANN(R.string.ef_campo_neumann),
    FLUJO(R.string.ef_campo_flujo), EXACTA(R.string.ef_campo_exacta), REFINAMIENTOS(R.string.ef_campo_refinamientos), MODOS(R.string.ef_campo_modos),
    A(R.string.ef_campo_a), B(R.string.ef_campo_b), ELEMENTOS(R.string.ef_campo_elementos), IZQUIERDA(R.string.ef_campo_izquierda), DERECHA(R.string.ef_campo_derecha),
}

/** Los ejemplos: la solución fabricada del fichero, una L, un anillo, Neumann, el modal y 1D. */
enum class EjemploEF(@StringRes val nombre: Int, val entrada: EntradaEF) {
    POISSON(R.string.ef_ej_poisson, EntradaEF()),
    ELE(R.string.ef_ej_ele, EntradaEF(poligono = "0, 0\n2, 0\n2, 1\n1, 1\n1, 2\n0, 2", f = "1", exacta = "", areaMaxima = "0.02", refinamientos = "2")),
    ANILLO(R.string.ef_ej_anillo, EntradaEF(
        poligono = (0 until 48).joinToString("\n") { "%.10f, %.10f".formatearRaiz(2 * Math.cos(2 * Math.PI * it / 48), 2 * Math.sin(2 * Math.PI * it / 48)) },
        agujeros = (0 until 48).joinToString("\n") { "%.10f, %.10f".formatearRaiz(Math.cos(2 * Math.PI * it / 48), Math.sin(2 * Math.PI * it / 48)) },
        f = "0", dirichlet = "if(x^2 + y^2 > 2.25, 1, 0)", exacta = "ln(sqrt(x^2 + y^2))/ln(2)", areaMaxima = "0.02", refinamientos = "1",
    )),
    NEUMANN(R.string.ef_ej_neumann, EntradaEF(f = "0", dirichlet = "x", ladosNeumann = "1, 3", flujo = "0", exacta = "x", refinamientos = "1")),
    MODOS(R.string.ef_ej_modos, EntradaEF(operacion = MetodoId.FEM_MODAL, areaMaxima = "0.005", modos = "6")),
    MALLA(R.string.ef_ej_malla, EntradaEF(operacion = MetodoId.MALLA_DELAUNAY, poligono = "0, 0\n3, 0\n3, 1\n2, 2\n0, 1.5", agujeros = "0.8, 0.5\n1.3, 0.5\n1.3, 1\n0.8, 1", areaMaxima = "0.02")),
    UNA_DIMENSION(R.string.ef_ej_1d, EntradaEF(dimension = 1, operacion = MetodoId.FEM_POISSON_1D, f = "-6*x", exacta = "x^3 - x", derNeumann = true, derValor = "2", elementos = "10")),
}

/** Fase 29D: qué muestra cada ejemplo (una línea bajo los ejemplos, al elegirlo). */
val EjemploEF.queMuestra: Int
    get() = when (this) {
    EjemploEF.POISSON -> R.string.ef_qm_poisson
    EjemploEF.ELE -> R.string.ef_qm_ele
    EjemploEF.ANILLO -> R.string.ef_qm_anillo
    EjemploEF.NEUMANN -> R.string.ef_qm_neumann
    EjemploEF.MODOS -> R.string.ef_qm_modos
    EjemploEF.MALLA -> R.string.ef_qm_malla
    EjemploEF.UNA_DIMENSION -> R.string.ef_qm_una_dimension
    }


/** Lo preparado en segundo plano: la malla, las escenas del campo, la malla, el error y la calidad (2D) o de u(x) (1D). */
class PresentacionEF(
    val malla: Malla? = null,
    val campo: PlotScene? = null,
    val escenaMalla: PlotScene? = null,
    val error: PlotScene? = null,
    val calidad: PlotScene? = null,
    val curva: PlotScene? = null,
    val errorL2: Double? = null,
)

sealed interface SalidaEF {
    data object Nada : SalidaEF
    data class ErrorEntrada(val campo: CampoEF, val motivo: Motivo) : SalidaEF
    data class Terminada(val metodo: MetodoId, val resultado: Resultado<ConSalidas>, val duracionMs: Long, val presentacion: PresentacionEF?, val entrada: EntradaEF? = null) : SalidaEF
}

data class EstadoEF(val entrada: EntradaEF = EntradaEF(), val salida: SalidaEF = SalidaEF.Nada, val enCurso: Boolean = false)

internal class PlanEF(
    val metodo: MetodoId,
    val calcular: (ContextoCalculo) -> Resultado<ConSalidas>,
    val presentar: (ConSalidas) -> PresentacionEF?,
)

internal object InterpreteEF {
    class Fallo(val campo: CampoEF, val motivo: Motivo)

    private class FalloCampo(val campo: CampoEF, val motivo: Motivo) : ExcepcionLigera(null)

    private fun numero(campo: CampoEF, texto: String, contexto: Contexto): Double {
        if (texto.isBlank()) throw FalloCampo(campo, Motivo.Falta)
        return InterpreteRaices.escalar(texto, contexto) ?: throw FalloCampo(campo, Motivo.NoEsNumero)
    }

    private fun entero(campo: CampoEF, texto: String, rango: IntRange): Int {
        if (texto.isBlank()) throw FalloCampo(campo, Motivo.Falta)
        val n = texto.trim().toIntOrNull() ?: throw FalloCampo(campo, Motivo.NoEsEntero)
        if (n !in rango) throw FalloCampo(campo, Motivo.Texto("debe estar entre ${rango.first} y ${rango.last}"))
        return n
    }

    private fun funcion2(campo: CampoEF, texto: String, contexto: Contexto): (Double, Double) -> Double {
        if (texto.isBlank()) throw FalloCampo(campo, Motivo.Falta)
        val f = when (val c = CompiladorReal.compilar(texto, listOf("x", "y"), contexto)) {
            is Analizado.Ok -> c.valor
            is Analizado.Error -> throw FalloCampo(campo, Motivo.Texto(c.error.mensaje))
        }
        val arg = DoubleArray(2)
        return { x, y -> sincronizado(arg) { arg[0] = x; arg[1] = y; f.evaluar(arg) } }
    }

    private fun funcion1(campo: CampoEF, texto: String, contexto: Contexto): (Double) -> Double {
        if (texto.isBlank()) throw FalloCampo(campo, Motivo.Falta)
        val f = when (val c = CompiladorReal.compilar(texto, listOf("x"), contexto)) {
            is Analizado.Ok -> c.valor
            is Analizado.Error -> throw FalloCampo(campo, Motivo.Texto(c.error.mensaje))
        }
        return { x -> f.evaluar(x) }
    }

    /** Los vértices «x, y» (uno por línea) de un contorno. */
    private fun vertices(lineas: List<String>, campo: CampoEF, contexto: Contexto): Poligono {
        val xs = ArrayList<Double>(); val ys = ArrayList<Double>()
        for ((i, l) in lineas.withIndex()) {
            val p = l.split(',', ';', ' ', '\t').map { it.trim() }.filter { it.isNotEmpty() }
            if (p.size != 2) throw FalloCampo(campo, Motivo.Texto("línea ${i + 1}: cada vértice es «x, y»"))
            xs.add(InterpreteRaices.escalar(p[0], contexto) ?: throw FalloCampo(campo, Motivo.Texto("línea ${i + 1}: «${p[0]}» no es un número")))
            ys.add(InterpreteRaices.escalar(p[1], contexto) ?: throw FalloCampo(campo, Motivo.Texto("línea ${i + 1}: «${p[1]}» no es un número")))
        }
        if (xs.size < 3) throw FalloCampo(campo, Motivo.Texto("hacen falta al menos 3 vértices"))
        return Poligono(xs.toDoubleArray(), ys.toDoubleArray())
    }

    /** «1, 3, A1, A2.4» → el conjunto de fronteras con Neumann (un agujero entero se marca con lado −1). */
    private fun neumann(texto: String, contornos: List<Poligono>): Set<Frontera> {
        val r = HashSet<Frontera>()
        for (t in texto.split(',', ';').map { it.trim() }.filter { it.isNotEmpty() }) {
            if (t.startsWith("A") || t.startsWith("a")) {
                val partes = t.substring(1).split('.')
                val h = partes[0].toIntOrNull() ?: throw FalloCampo(CampoEF.NEUMANN, Motivo.Texto("«$t»: tras la A va el número del agujero"))
                if (h !in 1 until contornos.size) throw FalloCampo(CampoEF.NEUMANN, Motivo.Texto("«$t»: no hay agujero $h"))
                if (partes.size == 1) for (l in 0 until contornos[h].n) r.add(Frontera(h, l)) else {
                    val l = partes[1].toIntOrNull() ?: throw FalloCampo(CampoEF.NEUMANN, Motivo.Texto("«$t»: el lado debe ser un número"))
                    if (l !in 1..contornos[h].n) throw FalloCampo(CampoEF.NEUMANN, Motivo.Texto("«$t»: el agujero $h tiene ${contornos[h].n} lados"))
                    r.add(Frontera(h, l - 1))
                }
            } else {
                val l = t.toIntOrNull() ?: throw FalloCampo(CampoEF.NEUMANN, Motivo.Texto("«$t» no es un lado (1, 2…, A1, A1.2)"))
                if (l !in 1..contornos[0].n) throw FalloCampo(CampoEF.NEUMANN, Motivo.Texto("el polígono tiene ${contornos[0].n} lados"))
                r.add(Frontera(0, l - 1))
            }
        }
        return r
    }

    fun planear(e: EntradaEF, contexto: Contexto): Pair<PlanEF?, Fallo?> = try {
        if (e.dimension == 1) planear1D(e, contexto) to null else planear2D(e, contexto) to null
    } catch (f: FalloCampo) {
        null to Fallo(f.campo, f.motivo)
    }

    private fun planear1D(e: EntradaEF, contexto: Contexto): PlanEF {
        val a = numero(CampoEF.A, e.a, contexto)
        val b = numero(CampoEF.B, e.b, contexto)
        if (!(b > a)) throw FalloCampo(CampoEF.B, Motivo.Texto("debe ser mayor que a"))
        val n = entero(CampoEF.ELEMENTOS, e.elementos, 1..Fem1D.MAX_ELEMENTOS)
        val k = funcion1(CampoEF.K, e.k, contexto)
        val c = funcion1(CampoEF.C, e.c, contexto)
        val f = funcion1(CampoEF.F, e.f, contexto)
        val vi = numero(CampoEF.IZQUIERDA, e.izqValor, contexto)
        val vd = numero(CampoEF.DERECHA, e.derValor, contexto)
        val izq = if (e.izqNeumann) CondicionFem1D.Neumann(vi) else CondicionFem1D.Dirichlet(vi)
        val der = if (e.derNeumann) CondicionFem1D.Neumann(vd) else CondicionFem1D.Dirichlet(vd)
        val exacta = if (e.exacta.isBlank()) null else funcion1(CampoEF.EXACTA, e.exacta, contexto)
        return PlanEF(
            MetodoId.FEM_POISSON_1D,
            { ctx -> Fem1D.resolver(a, b, n, k, c, f, izq, der, ctx) },
            { v ->
                val s = v as SolucionFem1D
                val prim = arrayListOf<es.rafael.calcnumerica.core.plot.Primitiva>(Polilinea(s.x, s.u, Graficos2D.color(0), 2f))
                exacta?.let { u ->
                    val xs = DoubleArray(401) { a + (b - a) * it / 400 }
                    prim.add(0, Polilinea(xs, DoubleArray(xs.size) { u(xs[it]) }, Graficos2D.color(1), 1.5f, discontinua = true))
                }
                PresentacionEF(curva = PlotScene(prim, EjeSpec("x"), EjeSpec("u")), errorL2 = exacta?.let { Fem1D.errorL2(s, it) })
            },
        )
    }

    private fun planear2D(e: EntradaEF, contexto: Contexto): PlanEF {
        val ext = vertices(e.poligono.lines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }, CampoEF.POLIGONO, contexto)
        val bloques = ArrayList<List<String>>()
        var actual = ArrayList<String>()
        for (l in e.agujeros.lines().map { it.trim() }) {
            if (l.isEmpty()) { if (actual.isNotEmpty()) { bloques.add(actual); actual = ArrayList() } } else if (!l.startsWith("#")) actual.add(l)
        }
        if (actual.isNotEmpty()) bloques.add(actual)
        val agujeros = bloques.map { vertices(it, CampoEF.AGUJEROS, contexto) }
        val area = if (e.areaMaxima.isBlank()) null else numero(CampoEF.AREA, e.areaMaxima, contexto).also { if (!(it > 0)) throw FalloCampo(CampoEF.AREA, Motivo.Texto("debe ser positiva")) }
        val angulo = numero(CampoEF.ANGULO, e.anguloMinimo, contexto)
        if (!(angulo >= 0 && angulo <= 30)) throw FalloCampo(CampoEF.ANGULO, Motivo.Texto("debe estar entre 0 y 30 grados"))
        val opciones = OpcionesMalla(area, angulo)
        fun mallar(ctx: ContextoCalculo): Resultado<Malla> = Mallador.generar(ext, agujeros, opciones, ctx)
        if (e.operacion == MetodoId.MALLA_DELAUNAY) {
            return PlanEF(MetodoId.MALLA_DELAUNAY, { ctx -> mallar(ctx) }, { v -> val m = v as Malla; PresentacionEF(m, escenaMalla = GraficosMalla.malla(m), calidad = GraficosMalla.calidad(m)) })
        }
        val k = funcion2(CampoEF.K, e.k, contexto)
        val neumann = neumann(e.ladosNeumann, listOf(ext) + agujeros)
        val g = funcion2(CampoEF.DIRICHLET, e.dirichlet, contexto)
        val h = if (neumann.isEmpty()) null else funcion2(CampoEF.FLUJO, e.flujo, contexto)
        val condiciones: (Frontera) -> CondicionFem = { fr -> if (fr in neumann) CondicionFem.Neumann(checkNotNull(h)) else CondicionFem.Dirichlet(g) }
        if (e.operacion == MetodoId.FEM_MODAL) {
            val nm = entero(CampoEF.MODOS, e.modos, 1..20)
            return PlanEF(
                MetodoId.FEM_MODAL,
                { ctx ->
                    when (val m = mallar(ctx)) {
                        is Resultado.Exito -> Fem2D.modal(m.valor, k, condiciones, nm, ctx)
                        is Resultado.Fallo -> m
                    }
                },
                { v -> val md = v as ModosFem; PresentacionEF(md.malla, campo = GraficosMalla.campo(md.malla, md.modos[0]), escenaMalla = GraficosMalla.malla(md.malla)) },
            )
        }
        val c = funcion2(CampoEF.C, e.c, contexto)
        val f = funcion2(CampoEF.F, e.f, contexto)
        val exacta = if (e.exacta.isBlank()) null else funcion2(CampoEF.EXACTA, e.exacta, contexto)
        val niveles = entero(CampoEF.REFINAMIENTOS, e.refinamientos, 0..4)
        return PlanEF(
            MetodoId.FEM_POISSON_2D,
            { ctx ->
                when (val m = mallar(ctx)) {
                    is Resultado.Exito -> Fem2D.estudio(ProblemaFem2D(m.valor, k, c, f, condiciones), niveles, exacta, ctx)
                    is Resultado.Fallo -> m
                }
            },
            { v ->
                val s = (v as EstudioFem2D).solucion
                PresentacionEF(s.malla, campo = GraficosMalla.campo(s.malla, s.u), escenaMalla = GraficosMalla.malla(s.malla), error = GraficosMalla.porTriangulo(s.malla, s.estimador))
            },
        )
    }
}

/** Módulo «Elementos finitos» (fase 23H). */
class ElementosFinitosViewModel(private val sesion: SesionCalculo = SesionCalculo()) : ViewModel() {
    private val ejecutor = EjecutorCalculos(viewModelScope)
    private val _estado = MutableStateFlow(EstadoEF())
    val estado: StateFlow<EstadoEF> = _estado
    private var observador: Job? = null

    fun cambiar(entrada: EntradaEF) = _estado.update { it.copy(entrada = entrada) }

    fun ejemplo(ej: EjemploEF) {
        cambiar(ej.entrada)
        if (sesion.ajustes.value.ejemploCalcula) calcular() // Ajustes → «Rellena y calcula»
    }

    fun nombreSugerido(): String = sesion.nombreLibre("ef")

    fun guardarComoVariable(nombre: String, valor: Valor, alTerminar: (ErrorNumerico?) -> Unit) {
        viewModelScope.launch { alTerminar(sesion.guardarComoVariable(nombre, valor)) }
    }

    fun cancelar() = ejecutor.cancelar()

    fun calcular() {
        val entrada = _estado.value.entrada
        val (plan, fallo) = InterpreteEF.planear(entrada, sesion.interprete.contexto)
        if (plan == null) {
            val f = checkNotNull(fallo)
            _estado.update { it.copy(salida = SalidaEF.ErrorEntrada(f.campo, f.motivo), enCurso = false) }
            return
        }
        val inicio = System.nanoTime()
        _estado.update { it.copy(salida = SalidaEF.Nada, enCurso = true) }
        val presentacion = AtomicReference<PresentacionEF?>(null)
        val flujo = ejecutor.lanzar(
            Trabajo<ConSalidas> { ctx ->
                val r = plan.calcular(ctx)
                if (r is Resultado.Exito) presentacion.set(plan.presentar(r.valor))
                r
            },
            sesion.limites, largo = true,
        )
        observador?.cancel()
        observador = viewModelScope.launch {
            val fin = flujo.first { it is EstadoTrabajo.Terminado } as EstadoTrabajo.Terminado<ConSalidas>
            _estado.update {
                it.copy(salida = SalidaEF.Terminada(plan.metodo, fin.resultado, (System.nanoTime() - inicio) / 1_000_000L, presentacion.get().takeIf { fin.resultado is Resultado.Exito }, entrada), enCurso = false)
            }
        }
    }
}
