package es.rafael.calcnumerica.core.plot

import es.rafael.calcnumerica.core.transform.TransformadaLaplace

/** La gráfica del módulo Transformada de Laplace (fase 19L): el método elegido (línea continua, con huecos donde no hay valor) y la comparación. */
object GraficosLaplace {
    const val COLOR_VALOR = GraficosRaiz.COLOR_CURVA
    const val COLOR_COMPARACION = 0xFFE65100.toInt()

    /** f(t) o F(s) frente a t o s; con más de un punto. La comparación (el otro método) va discontinua y más fina. */
    fun transformada(r: TransformadaLaplace): PlotScene? {
        val x = r.abscisas
        if (x.size < 2 || r.valores.all { it == null }) return null
        val y = DoubleArray(x.size) { r.valores[it] ?: Double.NaN }
        val primitivas = ArrayList<Primitiva>()
        primitivas.add(Polilinea(x.copyOf(), y, COLOR_VALOR, 2f))
        if (r.comparacion.any { it != null }) {
            val c = DoubleArray(x.size) { r.comparacion[it] ?: Double.NaN }
            primitivas.add(Polilinea(x.copyOf(), c, COLOR_COMPARACION, 1.2f, discontinua = true))
        }
        // un punto aislado entre huecos no tiene segmento: se marca
        val aislados = x.indices.filter { i -> r.valores[i] != null && (i == 0 || r.valores[i - 1] == null) && (i == x.size - 1 || r.valores[i + 1] == null) }
        if (aislados.isNotEmpty()) primitivas.add(Puntos(DoubleArray(aislados.size) { x[aislados[it]] }, DoubleArray(aislados.size) { y[aislados[it]] }, COLOR_VALOR, 3f))
        return PlotScene(primitivas, EjeSpec(r.nombreAbscisa), EjeSpec(r.nombreValor))
    }
}
