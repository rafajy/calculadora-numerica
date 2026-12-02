package es.rafael.calcnumerica.nativa.ui.graficos

import es.rafael.calcnumerica.nativa.sesion.DestinoApertura
import es.rafael.calcnumerica.nativa.sesion.Apertura
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.InterrupcionCalculo
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import es.rafael.calcnumerica.core.roots.ParametrosRaiz
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.CompiladorReal
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.expr.FuncionReal
import es.rafael.calcnumerica.core.plot.Contorno
import es.rafael.calcnumerica.core.plot.Curva
import es.rafael.calcnumerica.core.plot.Curva2D
import es.rafael.calcnumerica.core.plot.Graficos2D
import es.rafael.calcnumerica.core.plot.GraficosEstadisticos
import es.rafael.calcnumerica.core.plot.Inecuaciones
import es.rafael.calcnumerica.core.plot.MuestreoAdaptativo
import es.rafael.calcnumerica.core.plot.Parametrica
import es.rafael.calcnumerica.core.plot.ParametrosLibres
import es.rafael.calcnumerica.core.plot.PlotScene
import es.rafael.calcnumerica.core.plot.Polar
import es.rafael.calcnumerica.core.plot.Polilinea
import es.rafael.calcnumerica.core.plot.Primitiva
import es.rafael.calcnumerica.core.plot.Puntos
import es.rafael.calcnumerica.core.plot.Texto
import es.rafael.calcnumerica.core.plot.Explorador
import es.rafael.calcnumerica.core.plot.Hallazgos
import es.rafael.calcnumerica.core.plot.Marcador
import es.rafael.calcnumerica.core.plot.TablaDeCurvas
import es.rafael.calcnumerica.core.plot.TipoMarcador
import es.rafael.calcnumerica.core.plot.Toque
import es.rafael.calcnumerica.core.plot.Vista
import es.rafael.calcnumerica.core.plot.Vistas
import es.rafael.calcnumerica.core.plot.MarchingSquares
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.sesion.SesionCalculo
import es.rafael.calcnumerica.nativa.sesion.SolicitudGrafica
import es.rafael.calcnumerica.nativa.ui.aTexto
import es.rafael.calcnumerica.nativa.ui.raices.InterpreteRaices
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext

/** Los tipos de gráfico 2D de SPEC §8. */
enum class ModoGrafico(@StringRes val nombre: Int) {
    CARTESIANAS(R.string.gr_modo_cartesianas),
    PARAMETRICAS(R.string.gr_modo_parametricas),
    POLARES(R.string.gr_modo_polares),
    IMPLICITAS(R.string.gr_modo_implicitas),
    CONTORNO(R.string.gr_modo_contorno),
    /** Fase 27H: regiones {gᵢ(x, y) ≤ 0} y diagramas de caja o de dispersión de datos. */
    INECUACIONES(R.string.gr_modo_inecuaciones),
    DATOS(R.string.gr_modo_datos),
}

/** Los textos del formulario (se interpretan al graficar). */
data class EntradaGraficos(
    val modo: ModoGrafico = ModoGrafico.CARTESIANAS,
    /** Cartesianas: hasta [MAX_CURVAS] expresiones en x. En los demás modos solo se usa la primera (r(t), F(x, y), f(x, y)). */
    val curvas: List<String> = listOf(""),
    val xt: String = "",
    val yt: String = "",
    val tMin: String = "0",
    val tMax: String = "2*pi",
    val niveles: String = "8",
    /** Nombres (separados por comas) que llevan deslizador aunque ya existan como variables de la sesión. */
    val deslizar: String = "",
    /** Explorador: intervalo de x (vacío = lo que se ve) y las curvas (desde 0) sobre las que se explora. */
    val desde: String = "",
    val hasta: String = "",
    val curvaA: Int = 0,
    val curvaB: Int = 1,
    /** Fase 20F: el intervalo de dibujo (cartesianas, implícitas y contorno); vacíos = la ventana automática. */
    val xDesde: String = "",
    val xHasta: String = "",
    val yDesde: String = "",
    val yHasta: String = "",
    /** Fase 27H, modo Datos: dispersión (curvas 1 y 2 = x e y) en vez de diagramas de caja (una caja por serie). */
    val dispersion: Boolean = false,
) {
    companion object {
        const val MAX_CURVAS = 6
    }
}

enum class CampoGrafico { CURVA, XT, YT, T_MIN, T_MAX, NIVELES, PARAMETROS, DESDE, HASTA, CURVA_B, X_DESDE, X_HASTA, Y_DESDE, Y_HASTA }

/** Un campo del formulario que no se pudo interpretar; [indice] es la curva (en cartesianas). */
data class ErrorGraficos(val campo: CampoGrafico, val indice: Int, val motivo: Motivo)

/** Un parámetro libre con su deslizador. */
data class Deslizador(val nombre: String, val valor: Double, val min: Double = -5.0, val max: Double = 5.0)

/** Qué busca el explorador sobre una curva cartesiana. */
enum class AccionExplorador { RAICES, EXTREMOS, INTERSECCIONES }

/** Lo que halló el explorador en [a], [b] sobre la curva [curva] (desde 0) y, en intersecciones, la [otra]. */
class Exploracion(val accion: AccionExplorador, val resultado: Resultado<Hallazgos>, val duracionMs: Long, val a: Double, val b: Double, val curva: Int, val otra: Int)

/** El punto que muestra la lectura al tocar: sobre una curva ([enCurva]) o en el punto tocado. */
data class Lectura(val x: Double, val y: Double, val enCurva: Boolean, val curva: Int)

data class EstadoGraficos(
    val entrada: EntradaGraficos = EntradaGraficos(),
    val vista: Vista = Vista(-10.0, 10.0, -10.0, 10.0),
    /** Lo muestreado, en datos: se redibuja tal cual aunque la [vista] cambie mientras se vuelve a muestrear. */
    val primitivas: List<Primitiva> = emptyList(),
    /** Las curvas para buscar el punto más cercano a un toque. */
    val polilineas: List<Polilinea> = emptyList(),
    val deslizadores: List<Deslizador> = emptyList(),
    val error: ErrorGraficos? = null,
    val hayGrafico: Boolean = false,
    val trabajando: Boolean = false,
    val lectura: Lectura? = null,
    /** Cuántas curvas hay (cartesianas) o 1; la interfaz da a cada una su color. */
    val numeroDeCurvas: Int = 0,
    @StringRes val aviso: Int? = null,
    val avisoTexto: String? = null,
    /** Auditoría 2026-11-29, CAMBIO-01: variables del proyecto que tapan un parámetro de la curva (se avisa y se ofrece convertirlas). */
    val tapados: List<String> = emptyList(),
    /** Lo que halló el explorador (sus marcadores se dibujan sobre las curvas) y si está buscando. */
    val exploracion: Exploracion? = null,
    val explorando: Boolean = false,
    val errorExplorador: ErrorGraficos? = null,
) {
    /** Los marcadores verificados del explorador (vacío si no hay o fue un fallo). */
    val marcadores: List<Marcador> get() = (exploracion?.resultado as? Resultado.Exito)?.valor?.marcadores ?: emptyList()

    /**
     * La escena para el renderizador: las primitivas ya muestreadas, los marcadores del explorador (un punto de color por tipo, numerado como en la
     * lista) y el del toque, con los ejes fijados a la [vista].
     */
    fun escena(): PlotScene {
        val extra = ArrayList<Primitiva>()
        for ((k, m) in marcadores.withIndex()) {
            extra.add(Puntos(doubleArrayOf(m.x), doubleArrayOf(m.y), colorDe(m.tipo), 5f))
            extra.add(Texto(m.x, m.y, (k + 1).toString(), colorDe(m.tipo), 10f))
        }
        lectura?.let { extra.add(Puntos(doubleArrayOf(it.x), doubleArrayOf(it.y), MARCADOR, 4.5f)) }
        return Graficos2D.escena(primitivas + extra, vista)
    }

    companion object {
        const val MARCADOR = 0xFFD81B60.toInt()

        fun colorDe(t: TipoMarcador): Int = when (t) {
            TipoMarcador.RAIZ -> 0xFF2E7D32.toInt()
            TipoMarcador.MAXIMO -> 0xFFC62828.toInt()
            TipoMarcador.MINIMO -> 0xFF1565C0.toInt()
            TipoMarcador.INTERSECCION -> 0xFFEF6C00.toInt()
        }
    }
}

/** Lo ya interpretado del formulario. */
internal class PlanGrafico(
    val modo: ModoGrafico,
    val funciones: List<FuncionReal>,
    val parametros: List<String>,
    val tMin: Double,
    val tMax: Double,
    val niveles: Int,
    /** Fase 20F: el intervalo de x en el que se dibuja (y la ventana inicial); `null` = sin límite. */
    val intervaloX: Pair<Double, Double>? = null,
    /** Fase 20F: la ventana vertical (y, en implícitas y contorno, la región de y que se dibuja); `null` = automática. */
    val intervaloY: Pair<Double, Double>? = null,
    /** Fase 27H: las series del modo Datos. */
    val datos: List<DoubleArray> = emptyList(),
    /** Auditoría 2026-11-29, CAMBIO-01: las variables del proyecto que tapan un parámetro (usan su valor en vez de un deslizador). */
    val tapados: List<String> = emptyList(),
    val dispersion: Boolean = false,
)

internal object InterpreteGraficos {
    class Fallo(val error: ErrorGraficos)

    private val PREFIJO_Y = Regex("^\\s*(y|r|z)\\s*=(?!=)")

    /** Quita un `y =`, `r =` o `z =` del principio (`y = sin(x)` → `sin(x)`). */
    fun sinPrefijo(texto: String): String = texto.replace(PREFIJO_Y, "").trim()

    /** `izq = der` → `(izq)-(der)`; sin `=` se deja igual. `null` si hay más de un `=`. */
    fun implicita(texto: String): String? {
        val partes = texto.split('=')
        return when (partes.size) {
            1 -> texto
            2 -> if (partes[0].isBlank() || partes[1].isBlank()) null else "(${partes[0].trim()})-(${partes[1].trim()})"
            else -> null
        }
    }

    fun planear(entrada: EntradaGraficos, contexto: Contexto): Pair<PlanGrafico?, Fallo?> {
        fun fallo(campo: CampoGrafico, indice: Int, motivo: Motivo) = null to Fallo(ErrorGraficos(campo, indice, motivo))
        val modo = entrada.modo
        // (campo, índice, texto) de cada expresión y las variables de la gráfica
        val fuentes = ArrayList<Triple<CampoGrafico, Int, String>>()
        val fijas: List<String>
        if (modo == ModoGrafico.DATOS) {
            val series = ArrayList<DoubleArray>()
            for ((i, c) in entrada.curvas.withIndex()) {
                if (c.isBlank()) continue
                val v = c.split(',', ';', ' ', '\t').map { it.trim() }.filter { it.isNotEmpty() }.map { InterpreteRaices.escalar(it, contexto) ?: return fallo(CampoGrafico.CURVA, i, Motivo.NoEsNumero) }
                if (v.size < 2) return fallo(CampoGrafico.CURVA, i, Motivo.Texto("al menos dos datos separados por comas"))
                series.add(v.toDoubleArray())
            }
            if (series.isEmpty()) return fallo(CampoGrafico.CURVA, 0, Motivo.Falta)
            if (entrada.dispersion) {
                if (series.size < 2) return fallo(CampoGrafico.CURVA, 1, Motivo.Texto("la dispersión necesita las x (serie 1) y las y (serie 2)"))
                if (series[0].size != series[1].size) return fallo(CampoGrafico.CURVA, 1, Motivo.Texto("tantas y como x (${series[0].size})"))
            }
            return PlanGrafico(modo, emptyList(), emptyList(), 0.0, 1.0, 0, datos = series, dispersion = entrada.dispersion) to null
        }
        when (modo) {
            ModoGrafico.DATOS -> error("tratado arriba")
            ModoGrafico.INECUACIONES -> {
                entrada.curvas.forEachIndexed { i, c ->
                    if (c.isNotBlank()) fuentes.add(Triple(CampoGrafico.CURVA, i, Inecuaciones.normalizar(c) ?: return fallo(CampoGrafico.CURVA, i, Motivo.Texto("escribe una desigualdad con un solo signo: ≤, ≥, < o >"))))
                }
                if (fuentes.isEmpty()) return fallo(CampoGrafico.CURVA, 0, Motivo.Falta)
                fijas = listOf("x", "y")
            }
            ModoGrafico.CARTESIANAS -> {
                entrada.curvas.forEachIndexed { i, c -> if (c.isNotBlank()) fuentes.add(Triple(CampoGrafico.CURVA, i, sinPrefijo(c))) }
                if (fuentes.isEmpty()) return fallo(CampoGrafico.CURVA, 0, Motivo.Falta)
                fijas = listOf("x")
            }
            ModoGrafico.PARAMETRICAS -> {
                if (entrada.xt.isBlank()) return fallo(CampoGrafico.XT, 0, Motivo.Falta)
                if (entrada.yt.isBlank()) return fallo(CampoGrafico.YT, 0, Motivo.Falta)
                fuentes.add(Triple(CampoGrafico.XT, 0, entrada.xt))
                fuentes.add(Triple(CampoGrafico.YT, 0, entrada.yt))
                fijas = listOf("t")
            }
            ModoGrafico.POLARES -> {
                val c = entrada.curvas.firstOrNull().orEmpty()
                if (c.isBlank()) return fallo(CampoGrafico.CURVA, 0, Motivo.Falta)
                fuentes.add(Triple(CampoGrafico.CURVA, 0, sinPrefijo(c)))
                fijas = listOf("t")
            }
            ModoGrafico.IMPLICITAS -> {
                val c = entrada.curvas.firstOrNull().orEmpty()
                if (c.isBlank()) return fallo(CampoGrafico.CURVA, 0, Motivo.Falta)
                val f = implicita(c) ?: return fallo(CampoGrafico.CURVA, 0, Motivo.Texto("escribe F(x, y) o «izquierda = derecha» (un solo «=»)"))
                fuentes.add(Triple(CampoGrafico.CURVA, 0, f))
                fijas = listOf("x", "y")
            }
            ModoGrafico.CONTORNO -> {
                val c = entrada.curvas.firstOrNull().orEmpty()
                if (c.isBlank()) return fallo(CampoGrafico.CURVA, 0, Motivo.Falta)
                fuentes.add(Triple(CampoGrafico.CURVA, 0, sinPrefijo(c)))
                fijas = listOf("x", "y")
            }
        }
        var tMin = 0.0
        var tMax = 1.0
        if (modo == ModoGrafico.PARAMETRICAS || modo == ModoGrafico.POLARES) {
            if (entrada.tMin.isBlank()) return fallo(CampoGrafico.T_MIN, 0, Motivo.Falta)
            if (entrada.tMax.isBlank()) return fallo(CampoGrafico.T_MAX, 0, Motivo.Falta)
            tMin = InterpreteRaices.escalar(entrada.tMin, contexto) ?: return fallo(CampoGrafico.T_MIN, 0, Motivo.NoEsNumero)
            tMax = InterpreteRaices.escalar(entrada.tMax, contexto) ?: return fallo(CampoGrafico.T_MAX, 0, Motivo.NoEsNumero)
            if (!(tMax > tMin)) return fallo(CampoGrafico.T_MAX, 0, Motivo.Texto("t máx debe ser mayor que t mín"))
        }
        // fase 20F: el intervalo de dibujo (en paramétricas y polares manda el de t)
        var intervaloX: Pair<Double, Double>? = null
        var intervaloY: Pair<Double, Double>? = null
        if (modo == ModoGrafico.CARTESIANAS || modo == ModoGrafico.IMPLICITAS || modo == ModoGrafico.CONTORNO || modo == ModoGrafico.INECUACIONES) {
            when (val r = intervalo(entrada.xDesde, entrada.xHasta, CampoGrafico.X_DESDE, CampoGrafico.X_HASTA, "x", contexto)) {
                is Intervalo.Mal -> return null to r.fallo
                is Intervalo.Bien -> intervaloX = r.valor
            }
            when (val r = intervalo(entrada.yDesde, entrada.yHasta, CampoGrafico.Y_DESDE, CampoGrafico.Y_HASTA, "y", contexto)) {
                is Intervalo.Mal -> return null to r.fallo
                is Intervalo.Bien -> intervaloY = r.valor
            }
        }
        var niveles = 0
        if (modo == ModoGrafico.CONTORNO) {
            niveles = entrada.niveles.trim().toIntOrNull() ?: return fallo(CampoGrafico.NIVELES, 0, if (entrada.niveles.isBlank()) Motivo.Falta else Motivo.NoEsEntero)
            if (niveles !in 1..30) return fallo(CampoGrafico.NIVELES, 0, Motivo.Texto("entre 1 y 30 niveles"))
        }
        val forzados = entrada.deslizar.split(',', ';', ' ').map { it.trim() }.filter { it.isNotEmpty() }
        val libres = when (val d = ParametrosLibres.detectar(fuentes.map { it.third }, fijas, contexto, forzados)) {
            is ParametrosLibres.Deteccion.Parametros -> d.nombres
            is ParametrosLibres.Deteccion.Error -> {
                if (d.error is es.rafael.calcnumerica.core.common.ErrorNumerico.ParametroInvalido) return fallo(CampoGrafico.PARAMETROS, 0, Motivo.Texto(d.error.mensaje))
                val culpable = fuentes.firstOrNull { it.third == d.fuente } ?: fuentes.first()
                return fallo(culpable.first, culpable.second, Motivo.Texto(d.error.mensaje))
            }
        }
        val funciones = ArrayList<FuncionReal>()
        for ((campo, i, texto) in fuentes) {
            when (val r = CompiladorReal.compilar(texto, fijas + libres, contexto)) {
                is Analizado.Ok -> funciones.add(r.valor)
                is Analizado.Error -> return fallo(campo, i, Motivo.Texto(r.error.mensaje))
            }
        }
        val tapados = ParametrosLibres.tapados(fuentes.map { it.third }, fijas, contexto, forzados)
        return PlanGrafico(modo, funciones, libres, tMin, tMax, niveles, intervaloX, intervaloY, tapados = tapados) to null
    }

    private sealed interface Intervalo {
        class Bien(val valor: Pair<Double, Double>?) : Intervalo
        class Mal(val fallo: Fallo) : Intervalo
    }

    /** Fase 20F: «desde» y «hasta» de un eje: los dos vacíos = sin intervalo; uno solo, o «hasta» ≤ «desde», es un error en su campo. */
    private fun intervalo(desde: String, hasta: String, campoDesde: CampoGrafico, campoHasta: CampoGrafico, eje: String, contexto: Contexto): Intervalo {
        fun mal(c: CampoGrafico, m: Motivo) = Intervalo.Mal(Fallo(ErrorGraficos(c, 0, m)))
        if (desde.isBlank() && hasta.isBlank()) return Intervalo.Bien(null)
        if (desde.isBlank()) return mal(campoDesde, Motivo.Falta)
        if (hasta.isBlank()) return mal(campoHasta, Motivo.Falta)
        val a = InterpreteRaices.escalar(desde, contexto)?.takeIf { it.isFinite() } ?: return mal(campoDesde, Motivo.NoEsNumero)
        val b = InterpreteRaices.escalar(hasta, contexto)?.takeIf { it.isFinite() } ?: return mal(campoHasta, Motivo.NoEsNumero)
        if (!(b > a)) return mal(campoHasta, Motivo.Texto("«$eje hasta» debe ser mayor que «$eje desde»"))
        return Intervalo.Bien(a to b)
    }
}

/** Resultado de muestrear un gráfico para una vista. */
internal class Muestra(val primitivas: List<Primitiva>, val polilineas: List<Polilinea>, val vista: Vista, val numeroDeCurvas: Int, @StringRes val aviso: Int?)

internal object Muestreo {
    private fun valores(plan: PlanGrafico, params: DoubleArray, fijas: Int): DoubleArray = DoubleArray(fijas + plan.parametros.size).also { a -> params.copyInto(a, fijas) }

    /** La vista que se ve «entera» la primera vez (o con «Ajustar»). [proporcion] = ancho/alto de la zona de dibujo en píxeles. */
    fun vistaAjustada(plan: PlanGrafico, params: DoubleArray, proporcion: Double, intervalo: Pair<Double, Double>? = null): Vista = when (plan.modo) {
        ModoGrafico.CARTESIANAS -> {
            val fs = plan.funciones.map { fr -> val a = valores(plan, params, 1); { x: Double -> a[0] = x; fr.evaluar(a) } }
            val x = plan.intervaloX ?: intervalo
            val v = Vistas.ajustarCartesianas(fs, x?.first ?: -10.0, x?.second ?: 10.0)
            plan.intervaloY?.let { (ya, yb) -> Vista(v.xMin, v.xMax, ya, yb) } ?: v
        }
        ModoGrafico.PARAMETRICAS, ModoGrafico.POLARES -> {
            val n = 1000
            val ts = DoubleArray(n) { plan.tMin + (plan.tMax - plan.tMin) * it / (n - 1) }
            val xs = DoubleArray(n)
            val ys = DoubleArray(n)
            val a = valores(plan, params, 1)
            for (i in 0 until n) {
                a[0] = ts[i]
                if (plan.modo == ModoGrafico.PARAMETRICAS) {
                    xs[i] = plan.funciones[0].evaluar(a)
                    ys[i] = plan.funciones[1].evaluar(a)
                } else {
                    val r = plan.funciones[0].evaluar(a)
                    xs[i] = r * Math.cos(ts[i])
                    ys[i] = r * Math.sin(ts[i])
                }
            }
            Vistas.igualar(Vistas.ajustarPuntos(xs, ys, 0.1, robusto = true) ?: Vista(-5.0, 5.0, -5.0, 5.0), proporcion)
        }
        ModoGrafico.DATOS -> escenaDatos(plan).vista()
        ModoGrafico.IMPLICITAS, ModoGrafico.CONTORNO, ModoGrafico.INECUACIONES -> {
            val x = plan.intervaloX
            val y = plan.intervaloY
            if (x != null && y != null) {
                Vista(x.first, x.second, y.first, y.second)
            } else {
                Vistas.igualar(Vista(x?.first ?: -5.0, x?.second ?: 5.0, y?.first ?: -5.0, y?.second ?: 5.0), proporcion)
            }
        }
    }

    /** Fase 20F: la parte de la [vista] que cae dentro de los intervalos de dibujo del [plan]; `null` si no se tocan. */
    fun region(plan: PlanGrafico, vista: Vista): Vista? {
        val x0 = maxOf(vista.xMin, plan.intervaloX?.first ?: vista.xMin)
        val x1 = minOf(vista.xMax, plan.intervaloX?.second ?: vista.xMax)
        val conY = plan.modo == ModoGrafico.IMPLICITAS || plan.modo == ModoGrafico.CONTORNO || plan.modo == ModoGrafico.INECUACIONES
        val y0 = if (conY) maxOf(vista.yMin, plan.intervaloY?.first ?: vista.yMin) else vista.yMin
        val y1 = if (conY) minOf(vista.yMax, plan.intervaloY?.second ?: vista.yMax) else vista.yMax
        return if (x1 > x0 && y1 > y0) Vista(x0, x1, y0, y1) else null
    }

    /** Fase 27H: los diagramas de caja (una por serie) o la dispersión de la serie 2 frente a la 1 con su recta. */
    fun escenaDatos(plan: PlanGrafico): PlotScene =
        if (plan.dispersion) GraficosEstadisticos.escenaDispersion(plan.datos[0], plan.datos[1], conRecta = true)
        else GraficosEstadisticos.escenaCajas(plan.datos.mapIndexedNotNull { i, d -> GraficosEstadisticos.caja((i + 1).toString(), d) })

    fun muestrear(plan: PlanGrafico, params: DoubleArray, vista: Vista, anchoPx: Int, altoPx: Int, ctx: ContextoCalculo): Muestra {
        val celdasX = Contorno.celdasPara(anchoPx)
        val celdasY = Contorno.celdasPara(altoPx)
        when (plan.modo) {
            ModoGrafico.DATOS -> {
                val e = escenaDatos(plan)
                return Muestra(e.primitivas, e.primitivas.filterIsInstance<Polilinea>(), vista, plan.datos.size, null)
            }
            ModoGrafico.INECUACIONES -> {
                val r = region(plan, vista) ?: return Muestra(emptyList(), emptyList(), vista, 1, R.string.gr_aviso_sin_region)
                val gs = plan.funciones.map { fr -> val a = valores(plan, params, 2); { x: Double, y: Double -> a[0] = x; a[1] = y; fr.evaluar(a) } }
                val reg = Inecuaciones.region(gs, r, (celdasX / 8).coerceAtLeast(8), (celdasY / 8).coerceAtLeast(8), ctx, profundidad = 3)
                val prim = reg.primitivas(0x553F7FBF, Graficos2D.color(0))
                return Muestra(prim, prim.filterIsInstance<Polilinea>(), vista, 1, if (reg.vacia) R.string.gr_aviso_sin_region else null)
            }
            ModoGrafico.CARTESIANAS -> {
                val prim = ArrayList<Primitiva>()
                val lineas = ArrayList<Polilinea>()
                // fase 20F: solo dentro del intervalo de x (si lo hay)
                val r = region(plan, vista) ?: return Muestra(emptyList(), emptyList(), vista, plan.funciones.size, null)
                for ((k, fr) in plan.funciones.withIndex()) {
                    val a = valores(plan, params, 1)
                    // fase 21A: una función a trozos no une sus saltos (los declaran sus condiciones)
                    val saltos = fr.saltos(r.xMin, r.xMax, a.copyOfRange(1, a.size))
                    val c: Curva = MuestreoAdaptativo.muestrear(
                        { x -> a[0] = x; fr.evaluar(a) }, r.xMin, r.xMax, vista.yMin, vista.yMax, muestras = (anchoPx / 2).coerceIn(200, 800), ctx = ctx, saltos = saltos,
                    )
                    val p = Graficos2D.primitivas(c, Graficos2D.color(k))
                    prim.addAll(p)
                    lineas.add(p.last() as Polilinea)
                }
                return Muestra(prim, lineas, vista, plan.funciones.size, null)
            }
            ModoGrafico.PARAMETRICAS -> {
                val a = valores(plan, params, 1)
                val c = Parametrica.muestrear(Curva2D { t, s -> a[0] = t; s[0] = plan.funciones[0].evaluar(a); s[1] = plan.funciones[1].evaluar(a) }, plan.tMin, plan.tMax, vista, ctx = ctx)
                val p = Graficos2D.primitivas(c, Graficos2D.color(0), conAsintotas = false)
                return Muestra(p, p.filterIsInstance<Polilinea>(), vista, 1, null)
            }
            ModoGrafico.POLARES -> {
                val a = valores(plan, params, 1)
                val c = Polar.muestrear({ t -> a[0] = t; plan.funciones[0].evaluar(a) }, plan.tMin, plan.tMax, vista, ctx = ctx)
                val p = Graficos2D.primitivas(c, Graficos2D.color(0), conAsintotas = false)
                return Muestra(p, p.filterIsInstance<Polilinea>(), vista, 1, null)
            }
            ModoGrafico.IMPLICITAS -> {
                val a = valores(plan, params, 2)
                val r = region(plan, vista) ?: return Muestra(emptyList(), emptyList(), vista, 1, R.string.gr_aviso_sin_curva)
                val t = Contorno.implicita({ x, y -> a[0] = x; a[1] = y; plan.funciones[0].evaluar(a) }, r, celdasX, celdasY, ctx)
                val linea = Polilinea(t.xs, t.ys, Graficos2D.color(0), 1.8f)
                return Muestra(listOf(linea), listOf(linea), vista, 1, if (t.vacio) R.string.gr_aviso_sin_curva else null)
            }
            ModoGrafico.CONTORNO -> {
                val a = valores(plan, params, 2)
                val r = region(plan, vista) ?: return Muestra(emptyList(), emptyList(), vista, 1, R.string.gr_aviso_sin_curva)
                val niveles = Contorno.niveles({ x, y -> a[0] = x; a[1] = y; plan.funciones[0].evaluar(a) }, r, plan.niveles, celdasX, celdasY, ctx)
                val prim = ArrayList<Primitiva>()
                val lineas = ArrayList<Polilinea>()
                for ((k, n) in niveles.withIndex()) {
                    val color = Contorno.colorNivel(if (niveles.size > 1) k.toDouble() / (niveles.size - 1) else 0.0)
                    val linea = Polilinea(n.trazado.xs, n.trazado.ys, color, 1.5f)
                    prim.add(linea)
                    lineas.add(linea)
                    // la etiqueta del nivel en el vértice más cercano al centro de la vista (así no se amontonan en los bordes)
                    val cx = 0.5 * (vista.xMin + vista.xMax)
                    val cy = 0.5 * (vista.yMin + vista.yMax)
                    var mejor = -1
                    var distancia = Double.POSITIVE_INFINITY
                    for (i in n.trazado.xs.indices) {
                        if (!n.trazado.xs[i].isFinite()) continue
                        val d = Math.hypot((n.trazado.xs[i] - cx) / (vista.xMax - vista.xMin), (n.trazado.ys[i] - cy) / (vista.yMax - vista.yMin))
                        if (d < distancia) { distancia = d; mejor = i }
                    }
                    if (mejor >= 0) prim.add(Texto(n.trazado.xs[mejor], n.trazado.ys[mejor], n.nivel.aTexto4(), color, 9f))
                }
                return Muestra(prim, lineas, vista, 1, if (niveles.isEmpty()) R.string.gr_aviso_sin_curva else null)
            }
        }
    }
}

/**
 * Módulo Gráficos 2D (SPEC §8): cartesianas (varias), paramétricas, polares, implícitas F(x, y) = 0 y contorno de z = f(x, y), con zoom, arrastre,
 * coordenadas al tocar y deslizadores para los parámetros libres.
 *
 * Los gestos cambian la [EstadoGraficos.vista] al instante; la escena anterior (en coordenadas de datos) se redibuja estirada mientras en segundo
 * plano se vuelve a muestrear para la vista nueva (gana siempre la última petición: la anterior se cancela). [retardoMs] agrupa las peticiones
 * de un gesto continuo.
 */
class GraficosViewModel(
    private val sesion: SesionCalculo = SesionCalculo(),
    private val despachador: CoroutineDispatcher = Dispatchers.Default,
    private val retardoMs: Long = 25L,
) : ViewModel() {
    private val _estado = MutableStateFlow(EstadoGraficos())
    val estado: StateFlow<EstadoGraficos> = _estado

    private var plan: PlanGrafico? = null
    private var trabajo: Job? = null
    private var trabajoExplorar: Job? = null
    private var anchoPx = 720
    private var altoPx = 480

    init {
        sesion.tomarSolicitudGrafica()?.let { aplicarSolicitud(it) }
    }

    /** Fase 19C: el intervalo de x que se ajusta en cartesianas (el de la tabla de valores que abrió el módulo); `null` = de −10 a 10. */
    private var intervaloAjuste: Pair<Double, Double>? = null

    private fun aplicarSolicitud(s: SolicitudGrafica) {
        val curvas = (listOf(s.expresion) + s.otras).take(EntradaGraficos.MAX_CURVAS)
        val entrada = EntradaGraficos(modo = if (s.contorno) ModoGrafico.CONTORNO else ModoGrafico.CARTESIANAS, curvas = curvas, deslizar = s.deslizadores.joinToString(", "))
        intervaloAjuste = s.intervalo
        _estado.update { it.copy(entrada = entrada) }
        graficar()
    }

    fun cambiar(entrada: EntradaGraficos) {
        // otras curvas: el intervalo de la tabla ya no es el suyo
        if (entrada.curvas != _estado.value.entrada.curvas || entrada.modo != _estado.value.entrada.modo) intervaloAjuste = null
        _estado.update { it.copy(entrada = entrada) }
    }

    /** La interfaz avisa del tamaño en píxeles de la zona de dibujo (fija la proporción 1:1 y las celdas de las mallas). */
    /** Fase 28G: la función que otro módulo dejó con «Abrir en…»: una curva cartesiana en su intervalo (o en la ventana automática), y se dibuja. */
    fun recibirApertura(): Boolean {
        val ap = sesion.tomarApertura(DestinoApertura.GRAFICOS) as? Apertura.Funcion ?: return false
        val e = _estado.value.entrada
        cambiar(
            e.copy(
                modo = ModoGrafico.CARTESIANAS, curvas = listOf(ap.expresion), xDesde = ap.a ?: "", xHasta = ap.b ?: "",
                yDesde = "", yHasta = "",
            ),
        )
        graficar()
        return true
    }

    fun fijarTamano(ancho: Int, alto: Int) {
        if (ancho > 0 && alto > 0) {
            anchoPx = ancho
            altoPx = alto
        }
    }

    private val proporcion: Double get() = anchoPx.toDouble() / altoPx

    fun ejemplo() {
        val e = _estado.value.entrada
        val nueva = when (e.modo) {
            ModoGrafico.CARTESIANAS -> e.copy(curvas = listOf("sin(x)", "a*cos(b*x)"), deslizar = "a, b")
            ModoGrafico.PARAMETRICAS -> e.copy(xt = "cos(3*t)", yt = "sin(2*t)", tMin = "0", tMax = "2*pi")
            ModoGrafico.POLARES -> e.copy(curvas = listOf("cos(4*t)"), tMin = "0", tMax = "2*pi")
            ModoGrafico.IMPLICITAS -> e.copy(curvas = listOf("x^2+y^2=4"))
            ModoGrafico.CONTORNO -> e.copy(curvas = listOf("sin(x)*cos(y)"), niveles = "8")
            ModoGrafico.INECUACIONES -> e.copy(curvas = listOf("x^2 + y^2 <= a^2", "y >= x"), deslizar = "a")
            ModoGrafico.DATOS -> e.copy(curvas = listOf("1, 2, 3, 4, 5, 6, 7, 8, 9, 40", "2, 4, 4, 5, 5, 6, 7, 9"), dispersion = false)
        }
        _estado.update { it.copy(entrada = nueva) }
    }

    /** Interpreta el formulario, ajusta la vista a lo dibujado y muestrea. */
    fun graficar() {
        val entrada = _estado.value.entrada
        val (p, fallo) = InterpreteGraficos.planear(entrada, sesion.interprete.contexto)
        if (p == null) {
            trabajo?.cancel()
            plan = null
            _estado.update { it.copy(error = fallo!!.error, hayGrafico = false, trabajando = false, primitivas = emptyList(), polilineas = emptyList(), deslizadores = emptyList(), lectura = null, aviso = null, tapados = emptyList()) }
            return
        }
        plan = p
        val anteriores = _estado.value.deslizadores.associateBy { it.nombre }
        val deslizadores = p.parametros.map { anteriores[it] ?: Deslizador(it, 1.0) }
        trabajoExplorar?.cancel()
        _estado.update { it.copy(error = null, deslizadores = deslizadores, lectura = null, hayGrafico = true, exploracion = null, explorando = false, errorExplorador = null, tapados = p.tapados) }
        remuestrear(ajustar = true)
    }

    /** Auditoría 2026-11-29, CAMBIO-01: las variables que tapan un parámetro pasan a «Con deslizador aunque ya sean variables» y se vuelve a graficar. */
    fun deslizarTapados() {
        val e = _estado.value.entrada
        val forzados = e.deslizar.split(',', ';', ' ').map { it.trim() }.filter { it.isNotEmpty() }
        val nuevos = (forzados + _estado.value.tapados).distinct()
        if (nuevos == forzados) return
        cambiar(e.copy(deslizar = nuevos.joinToString(", ")))
        graficar()
    }

    /** Vuelve a ajustar la vista a toda la gráfica. */
    fun ajustar() {
        if (plan != null) remuestrear(ajustar = true)
    }

    /** Iguala la escala de x e y (un círculo se ve redondo). */
    fun igualarEjes() {
        _estado.update { it.copy(vista = Vistas.igualar(it.vista, proporcion), lectura = null) }
        remuestrear(ajustar = false)
    }

    /** Un paso de gesto: zoom de [factor] alrededor de la fracción ([fx], [fy]) de la zona de dibujo y luego desplazamiento de ([dx], [dy]) veces su tamaño. */
    fun transformar(fx: Double, fy: Double, factor: Double, dx: Double, dy: Double) {
        if (plan == null) return
        _estado.update {
            val v = Vistas.desplazar(Vistas.zoom(it.vista, fx, fy, factor), dx, dy)
            if (v == it.vista) it else it.copy(vista = v)
        }
        remuestrear(ajustar = false)
    }

    fun zoom(factor: Double) = transformar(0.5, 0.5, factor, 0.0, 0.0)

    fun cambiarParametro(nombre: String, valor: Double) {
        if (!valor.isFinite()) return
        _estado.update { s -> s.copy(deslizadores = s.deslizadores.map { if (it.nombre == nombre) it.copy(valor = valor.coerceIn(it.min, it.max)) else it }, exploracion = null) }
        remuestrear(ajustar = false)
    }

    fun cambiarRango(nombre: String, min: Double, max: Double) {
        if (!(min.isFinite() && max.isFinite()) || min >= max) return
        _estado.update { s -> s.copy(deslizadores = s.deslizadores.map { if (it.nombre == nombre) it.copy(min = min, max = max, valor = it.valor.coerceIn(min, max)) else it }, exploracion = null) }
        remuestrear(ajustar = false)
    }

    /** Un toque en la fracción ([fx], [fy]) (desde la izquierda y desde ABAJO) de una zona de dibujo de [anchoPx] × [altoPx] píxeles. */
    fun tocar(fx: Double, fy: Double, anchoPx: Float, altoPx: Float, radioPx: Float) {
        val s = _estado.value
        if (!s.hayGrafico) return
        val v = s.vista
        val x = v.xMin + fx * (v.xMax - v.xMin)
        val y = v.yMin + fy * (v.yMax - v.yMin)
        val cerca = Toque.masCercano(s.polilineas, x, y, (v.xMax - v.xMin) / anchoPx, (v.yMax - v.yMin) / altoPx, radioPx.toDouble())
        _estado.update { it.copy(lectura = if (cerca != null) Lectura(cerca.x, cerca.y, true, cerca.curva) else Lectura(x, y, false, -1)) }
    }

    fun limpiarLectura() = _estado.update { it.copy(lectura = null) }

    /** Nombre libre para guardar una salida (la tabla de marcadores) como variable. */
    fun nombreSugerido(): String = sesion.nombreLibre("marcas")

    fun guardarComoVariable(nombre: String, valor: Valor, alTerminar: (ErrorNumerico?) -> Unit) {
        viewModelScope.launch { alTerminar(sesion.guardarComoVariable(nombre, valor)) }
    }

    /** Los puntos de las curvas dibujadas como tabla `curva, x, y` para el CSV (`null` si no hay ninguno). */
    fun tablaDeCurvas(): Valor.Tabla? = TablaDeCurvas.deCurvas(_estado.value.polilineas)

    /**
     * Busca raíces, extremos o intersecciones de las curvas cartesianas en [desde, hasta] (por omisión, lo que se ve) y los marca en el gráfico.
     * Cada marcador es un hecho verificado (ver [Explorador]); lo que no se verifica se descarta con un aviso.
     */
    fun explorar(accion: AccionExplorador) {
        val p = plan
        val s = _estado.value
        if (p == null || p.modo != ModoGrafico.CARTESIANAS || !s.hayGrafico) return
        val entrada = s.entrada
        fun fallo(campo: CampoGrafico, motivo: Motivo) = _estado.update { it.copy(errorExplorador = ErrorGraficos(campo, 0, motivo)) }
        val contexto = sesion.interprete.contexto
        val a = if (entrada.desde.isBlank()) s.vista.xMin else InterpreteRaices.escalar(entrada.desde, contexto) ?: return fallo(CampoGrafico.DESDE, Motivo.NoEsNumero)
        val b = if (entrada.hasta.isBlank()) s.vista.xMax else InterpreteRaices.escalar(entrada.hasta, contexto) ?: return fallo(CampoGrafico.HASTA, Motivo.NoEsNumero)
        if (!(b > a)) return fallo(CampoGrafico.HASTA, Motivo.Texto("«hasta» debe ser mayor que «desde»"))
        val n = p.funciones.size
        val ka = entrada.curvaA
        val kb = entrada.curvaB
        if (ka !in 0 until n) return fallo(CampoGrafico.CURVA, Motivo.Texto("esa curva no existe"))
        if (accion == AccionExplorador.INTERSECCIONES) {
            if (kb !in 0 until n) return fallo(CampoGrafico.CURVA_B, Motivo.Texto("esa curva no existe"))
            if (ka == kb) return fallo(CampoGrafico.CURVA_B, Motivo.Texto("elige dos curvas distintas"))
        }
        val params = DoubleArray(p.parametros.size) { k -> s.deslizadores.firstOrNull { it.nombre == p.parametros[k] }?.valor ?: 1.0 }
        fun funcion(k: Int): FuncionEscalar {
            val fr = p.funciones[k]
            val arr = DoubleArray(1 + params.size).also { params.copyInto(it, 1) }
            return FuncionEscalar { x -> arr[0] = x; fr.evaluar(arr) }
        }
        trabajoExplorar?.cancel()
        _estado.update { it.copy(explorando = true, errorExplorador = null) }
        trabajoExplorar = viewModelScope.launch {
            val job = coroutineContext[Job]
            val inicio = System.nanoTime()
            val resultado: Resultado<Hallazgos> = try {
                withContext(despachador) {
                    val ctx = ContextoLimitado(sesion.limites, cancelado = { job?.isActive == false })
                    when (accion) {
                        AccionExplorador.RAICES -> Explorador.raices(funcion(ka), a, b, ParametrosRaiz(), ctx)
                        AccionExplorador.EXTREMOS -> Explorador.extremos(funcion(ka), a, b, ParametrosRaiz(), ctx)
                        AccionExplorador.INTERSECCIONES -> Explorador.intersecciones(funcion(ka), funcion(kb), a, b, ParametrosRaiz(), ctx)
                    }
                }
            } catch (e: InterrupcionCalculo) {
                if (job?.isActive == true) _estado.update { it.copy(explorando = false, errorExplorador = ErrorGraficos(CampoGrafico.DESDE, 0, Motivo.Texto(e.message ?: ""))) }
                return@launch
            }
            val ms = (System.nanoTime() - inicio) / 1_000_000L
            _estado.update { it.copy(exploracion = Exploracion(accion, resultado, ms, a, b, ka, kb), explorando = false) }
        }
    }

    private fun remuestrear(ajustar: Boolean) {
        val p = plan ?: return
        val params = DoubleArray(p.parametros.size) { k -> _estado.value.deslizadores.firstOrNull { it.nombre == p.parametros[k] }?.valor ?: 1.0 }
        val vistaActual = _estado.value.vista
        val (ancho, alto) = anchoPx to altoPx
        val prop = proporcion
        trabajo?.cancel()
        _estado.update { it.copy(trabajando = true) }
        trabajo = viewModelScope.launch {
            if (retardoMs > 0) delay(retardoMs)
            val job = coroutineContext[Job]
            val muestra = try {
                withContext(despachador) {
                    val ctx = ContextoLimitado(sesion.limites, cancelado = { job?.isActive == false })
                    val vista = if (ajustar) Muestreo.vistaAjustada(p, params, prop, intervaloAjuste) else vistaActual
                    Muestreo.muestrear(p, params, vista, ancho, alto, ctx)
                }
            } catch (e: InterrupcionCalculo) {
                // cancelado o fuera de límites: si no fue una petición más nueva, se avisa
                if (job?.isActive == true) _estado.update { it.copy(trabajando = false, avisoTexto = e.message) }
                return@launch
            }
            _estado.update {
                it.copy(
                    primitivas = muestra.primitivas, polilineas = muestra.polilineas, numeroDeCurvas = muestra.numeroDeCurvas, aviso = muestra.aviso, avisoTexto = null,
                    // «ajustar» fija la vista con la que se muestreó; si no, la vista es la actual del gesto (puede haber cambiado desde entonces)
                    vista = if (ajustar) muestra.vista else it.vista, trabajando = false,
                )
            }
        }
    }
}
