package es.rafael.calcnumerica.core.plot

import es.rafael.calcnumerica.core.deriv.InformeEsquina
import es.rafael.calcnumerica.core.deriv.ResultadoBarrido
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import kotlin.math.abs
import kotlin.math.max

/** Las gráficas del módulo de derivadas (SPEC §5). Las escenas se dibujan con el mismo renderizador que las de raíces. */
object GraficosDeriv {
    const val COLOR_FUNCION = GraficosRaiz.COLOR_CURVA
    const val COLOR_TANGENTE = 0xFFEF6C00.toInt()
    const val COLOR_PUNTO = GraficosRaiz.COLOR_PUNTOS
    const val COLOR_DERECHA = 0xFF2E7D32.toInt()
    const val COLOR_IZQUIERDA = 0xFF6A1B9A.toInt()

    /**
     * El barrido de h en escala log-log: la discrepancia con el paso doble (el truncamiento, que baja como hᵖ), el redondeo (que sube como
     * ε/hᵈ) y el error total estimado, con una línea vertical en el mejor paso. Su forma de V es la lección de la derivación numérica.
     */
    fun barrido(r: ResultadoBarrido): PlotScene? {
        val ok = r.filas.filter { !it.discrepancia.isNaN() && it.discrepancia > 0.0 && it.h > 0.0 }
        val conRuido = r.filas.filter { it.redondeo > 0.0 && it.h > 0.0 }
        if (ok.isEmpty() && conRuido.isEmpty()) return null
        val primitivas = ArrayList<Primitiva>()
        if (ok.isNotEmpty()) primitivas.add(Polilinea(DoubleArray(ok.size) { ok[it].h }, DoubleArray(ok.size) { ok[it].discrepancia }, GraficosRaiz.COLOR_CURVA, 1.5f))
        if (conRuido.isNotEmpty()) primitivas.add(Polilinea(DoubleArray(conRuido.size) { conRuido[it].h }, DoubleArray(conRuido.size) { conRuido[it].redondeo }, GraficosRaiz.COLORES_RAICES[1], 1.5f))
        val total = r.filas.filter { it.error.isFinite() && it.error > 0.0 }
        if (total.isNotEmpty()) primitivas.add(Polilinea(DoubleArray(total.size) { total[it].h }, DoubleArray(total.size) { total[it].error }, GraficosRaiz.COLORES_RAICES[2], 2.5f))
        primitivas.add(LineaVertical(r.filas[r.mejor].h, GraficosRaiz.COLOR_RAIZ, 1f, true))
        return PlotScene(primitivas, EjeSpec("paso h", TipoEscala.LOGARITMICA), EjeSpec("error", TipoEscala.LOGARITMICA), "Barrido de h")
    }

    /** f cerca de [x] con su tangente de pendiente [derivada] (naranja) y el punto. `null` si f no se puede dibujar. */
    fun tangente(f: FuncionEscalar, x: Double, derivada: Double): PlotScene? {
        val w = max(abs(x), 1.0)
        val a = x - w
        val b = x + w
        val n = 600
        val xs = DoubleArray(n) { a + (b - a) * it / (n - 1) }
        val ys = DoubleArray(n) { val v = f.evaluar(xs[it]); if (v.isFinite()) v else Double.NaN }
        val fx = f.evaluar(x)
        if (!fx.isFinite() || ys.all { it.isNaN() }) return null
        val ventana = GraficosRaiz.ventanaY(ys)
        val tx = doubleArrayOf(a, b)
        val ty = doubleArrayOf(fx + derivada * (a - x), fx + derivada * (b - x))
        return PlotScene(
            listOf(
                Polilinea(xs, ys, COLOR_FUNCION, 1.5f),
                Polilinea(tx, ty, COLOR_TANGENTE, 1.5f, discontinua = true),
                Puntos(doubleArrayOf(x), doubleArrayOf(fx), COLOR_PUNTO, 4f),
            ),
            EjeSpec("x"),
            EjeSpec("f(x)", min = ventana?.first, max = ventana?.second),
            "f y su tangente en x = $x",
        )
    }

    /** f cerca de la esquina con las dos tangentes laterales (verde: por la derecha, morado: por la izquierda). */
    fun esquina(f: FuncionEscalar, i: InformeEsquina): PlotScene? {
        val x = i.x
        val w = max(abs(x), 1.0) * 0.5
        val n = 600
        val xs = DoubleArray(n) { x - w + 2 * w * it / (n - 1) }
        val ys = DoubleArray(n) { val v = f.evaluar(xs[it]); if (v.isFinite()) v else Double.NaN }
        val fx = f.evaluar(x)
        if (!fx.isFinite() || ys.all { it.isNaN() }) return null
        val ventana = GraficosRaiz.ventanaY(ys)
        val primitivas = ArrayList<Primitiva>()
        primitivas.add(Polilinea(xs, ys, COLOR_FUNCION, 1.5f))
        i.derivadaDerecha?.let { d -> primitivas.add(Polilinea(doubleArrayOf(x, x + w), doubleArrayOf(fx, fx + d * w), COLOR_DERECHA, 1.5f, discontinua = true)) }
        i.derivadaIzquierda?.let { d -> primitivas.add(Polilinea(doubleArrayOf(x - w, x), doubleArrayOf(fx - d * w, fx), COLOR_IZQUIERDA, 1.5f, discontinua = true)) }
        primitivas.add(Puntos(doubleArrayOf(x), doubleArrayOf(fx), COLOR_PUNTO, 4f))
        return PlotScene(primitivas, EjeSpec("x"), EjeSpec("f(x)", min = ventana?.first, max = ventana?.second), "f cerca de x = $x")
    }

    /** Los datos (puntos y línea). `null` si no hay ninguno. */
    fun datos(x: DoubleArray, y: DoubleArray, titulo: String): PlotScene? {
        if (x.isEmpty() || x.size != y.size) return null
        return PlotScene(
            listOf(Polilinea(x, y, COLOR_FUNCION, 1f), Puntos(x, y, COLOR_PUNTO, 2.5f)),
            EjeSpec("x"), EjeSpec(titulo), titulo,
        )
    }

    /** f (azul) y su derivada exacta f′ (naranja) alrededor de [x] (fase 22C), con el punto marcado. */
    fun funcionYDerivada(f: FuncionEscalar, df: FuncionEscalar, x: Double): PlotScene? {
        val w = max(abs(x), 1.0)
        val a = x - w
        val b = x + w
        val n = 600
        val xs = DoubleArray(n) { a + (b - a) * it / (n - 1) }
        val ys = DoubleArray(n) { val v = f.evaluar(xs[it]); if (v.isFinite()) v else Double.NaN }
        val ds = DoubleArray(n) { val v = df.evaluar(xs[it]); if (v.isFinite()) v else Double.NaN }
        if (ys.all { it.isNaN() } && ds.all { it.isNaN() }) return null
        val ventana = GraficosRaiz.ventanaY(ys + ds)
        return PlotScene(
            listOf(Polilinea(xs, ys, COLOR_FUNCION, 1.5f), Polilinea(xs, ds, COLOR_TANGENTE, 1.5f), LineaVertical(x, COLOR_PUNTO, 1f, true)),
            EjeSpec("x", min = a, max = b), EjeSpec("y", min = ventana?.first, max = ventana?.second),
        )
    }
}
