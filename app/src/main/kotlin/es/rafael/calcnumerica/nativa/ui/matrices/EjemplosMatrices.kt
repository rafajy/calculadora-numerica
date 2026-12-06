package es.rafael.calcnumerica.nativa.ui.matrices

import androidx.annotation.StringRes
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.linalg.TipoNorma
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.dominio.Modulo

/** Una matriz para un ejemplo, por filas: cada fila, sus celdas separadas por espacios (`"2 1 -1"`; una celda puede ser `1/3`). */
private fun filas(vararg f: String): GrillaMatriz {
    val celdas = f.map { it.trim().split(Regex("\\s+")) }
    return GrillaMatriz(celdas.size, celdas[0].size, celdas.flatten())
}

/** Un vector columna para un ejemplo (`b` o `x`). */
private fun columna(vararg v: String): GrillaMatriz = GrillaMatriz(v.size, 1, v.toList())

/** La matriz de Hilbert de orden [n] (hᵢⱼ = 1/(i + j − 1)), con sus celdas como fracciones. */
private fun hilbert(n: Int): GrillaMatriz = GrillaMatriz(n, n, List(n * n) { k -> val d = k / n + k % n + 1; if (d == 1) "1" else "1/$d" })

/**
 * Los ejemplos de Matrices, Sistemas y Álgebra + (las tres pantallas comparten el formulario de [MatricesContenido]), en la línea «Ejemplos para
 * probar» del armazón común: pedidos tras la prueba de uniformidad, al menos cinco en cada [modulo]. Cada uno pone su operación y sus matrices; los
 * valores de referencia están en `EjemplosMatricesTest`.
 */
enum class EjemploMatrices(val modulo: Modulo, @StringRes val nombre: Int, @StringRes val queMuestra: Int, private val crear: () -> EntradaMatrices) {
    // Matrices
    DETERMINANTE(Modulo.MATRICES, R.string.mt_ej_determinante, R.string.mt_ej_determinante_que, { EntradaMatrices(MetodoId.MATRICES_DET, a = filas("6 1 1", "4 -2 5", "2 8 7")) }),
    INVERSA(Modulo.MATRICES, R.string.mt_ej_inversa, R.string.mt_ej_inversa_que, { EntradaMatrices(MetodoId.MATRICES_INV, a = filas("4 7", "2 6")) }),
    PRODUCTO(Modulo.MATRICES, R.string.mt_ej_producto, R.string.mt_ej_producto_que, { EntradaMatrices(MetodoId.MATRICES_PRODUCTO, a = filas("1 2 3", "4 5 6"), b = filas("7 8", "9 10", "11 12")) }),
    FIBONACCI(Modulo.MATRICES, R.string.mt_ej_fibonacci, R.string.mt_ej_fibonacci_que, { EntradaMatrices(MetodoId.MATRICES_POTENCIA, a = filas("1 1", "1 0"), exponente = "10") }),
    AUTOVALORES(Modulo.MATRICES, R.string.mt_ej_autovalores, R.string.mt_ej_autovalores_que, { EntradaMatrices(MetodoId.MATRICES_EIG_SIMETRICA, a = filas("2 -1 0", "-1 2 -1", "0 -1 2")) }),
    CHOLESKY(Modulo.MATRICES, R.string.mt_ej_cholesky, R.string.mt_ej_cholesky_que, { EntradaMatrices(MetodoId.MATRICES_CHOLESKY, a = filas("4 12 -16", "12 37 -43", "-16 -43 98")) }),
    HILBERT(Modulo.MATRICES, R.string.mt_ej_hilbert, R.string.mt_ej_hilbert_que, { EntradaMatrices(MetodoId.MATRICES_COND, a = hilbert(4), norma = TipoNorma.UNO) }),

    // Sistemas de ecuaciones
    TRES_INCOGNITAS(Modulo.SISTEMAS, R.string.ss_ej_tres_incognitas, R.string.ss_ej_tres_incognitas_que, { EntradaMatrices.ejemploSistemas() }),
    RECTA(Modulo.SISTEMAS, R.string.ss_ej_recta, R.string.ss_ej_recta_que, { EntradaMatrices(MetodoId.SISTEMAS_QR, a = filas("1 1", "1 2", "1 3", "1 4"), b = columna("6", "5", "7", "10"), c = GrillaMatriz.ceros(2, 1)) }),
    CIRCUITO(Modulo.SISTEMAS, R.string.ss_ej_circuito, R.string.ss_ej_circuito_que, { EntradaMatrices(MetodoId.SISTEMAS_LU, a = filas("1 -1 -1", "2 3 0", "0 3 -6"), b = columna("0", "12", "0"), c = GrillaMatriz.ceros(3, 1)) }),
    PARABOLA(Modulo.SISTEMAS, R.string.ss_ej_parabola, R.string.ss_ej_parabola_que, { EntradaMatrices(MetodoId.SISTEMAS_QR, a = filas("1 1 1", "1 2 4", "1 3 9"), b = columna("2", "3", "6"), c = GrillaMatriz.ceros(3, 1)) }),
    RECOMENDAR(Modulo.SISTEMAS, R.string.ss_ej_recomendar, R.string.ss_ej_recomendar_que, {
        EntradaMatrices(MetodoId.SISTEMAS_RECOMENDADOR, a = filas("4 -1 0 0", "-1 4 -1 0", "0 -1 4 -1", "0 0 -1 4"), b = columna("1", "1", "1", "1"), c = GrillaMatriz.ceros(4, 1))
    }),
    JACOBI(Modulo.SISTEMAS, R.string.ss_ej_jacobi, R.string.ss_ej_jacobi_que, {
        EntradaMatrices(MetodoId.SISTEMAS_JACOBI, a = filas("10 -1 2 0", "-1 11 -1 3", "2 -1 10 -1", "0 3 -1 8"), b = columna("6", "25", "-11", "15"), c = GrillaMatriz.ceros(4, 1))
    }),
    GAUSS_SEIDEL(Modulo.SISTEMAS, R.string.ss_ej_gauss_seidel, R.string.ss_ej_gauss_seidel_que, {
        EntradaMatrices(MetodoId.SISTEMAS_GAUSS_SEIDEL, a = filas("4 -1 0", "-1 4 -1", "0 -1 4"), b = columna("2", "4", "10"), c = GrillaMatriz.ceros(3, 1))
    }),
    GRADIENTE(Modulo.SISTEMAS, R.string.ss_ej_gradiente, R.string.ss_ej_gradiente_que, { EntradaMatrices(MetodoId.SISTEMAS_GRADIENTE_CONJUGADO, a = filas("4 1", "1 3"), b = columna("1", "2"), c = GrillaMatriz.ceros(2, 1)) }),
    MAL_CONDICIONADO(Modulo.SISTEMAS, R.string.ss_ej_mal_condicionado, R.string.ss_ej_mal_condicionado_que, {
        EntradaMatrices(MetodoId.MATRICES_PERTURBACION, a = filas("1 1", "1 1.0001"), b = columna("2", "2.0001"), c = GrillaMatriz.ceros(2, 1), epsilon = "1e-6")
    }),
    LEONTIEF(Modulo.SISTEMAS, R.string.ss_ej_leontief_corto, R.string.ss_ej_leontief_que, { EntradaMatrices.ejemploLeontief() }),

    // Álgebra +
    ESPACIOS(Modulo.ALGEBRA_MAS, R.string.aa_ej_espacios, R.string.aa_ej_espacios_que, { EntradaMatrices(MetodoId.MATRICES_ESPACIOS, a = filas("1 2 3", "4 5 6", "7 8 9")) }),
    PROYECCION(Modulo.ALGEBRA_MAS, R.string.aa_ej_proyeccion, R.string.aa_ej_proyeccion_que, { EntradaMatrices(MetodoId.MATRICES_PROYECCION, a = filas("1 0", "1 1", "1 2"), b = columna("6", "0", "0")) }),
    MINIMA_NORMA(Modulo.ALGEBRA_MAS, R.string.aa_ej_minima_norma, R.string.aa_ej_minima_norma_que, { EntradaMatrices(MetodoId.MATRICES_MINIMA_NORMA, a = filas("1 2 3"), b = columna("14")) }),
    PERTURBACION_HILBERT(Modulo.ALGEBRA_MAS, R.string.aa_ej_perturbacion, R.string.aa_ej_perturbacion_que, {
        EntradaMatrices(MetodoId.MATRICES_PERTURBACION, a = hilbert(3), b = columna("11/6", "13/12", "47/60"), epsilon = "1e-8")
    }),
    COMPARAR(Modulo.ALGEBRA_MAS, R.string.aa_ej_comparar, R.string.aa_ej_comparar_que, { EntradaMatrices(MetodoId.MATRICES_COMPARAR, a = filas("4 1 2", "1 5 3", "2 3 6")) }),
    MAPA_CALOR(Modulo.ALGEBRA_MAS, R.string.aa_ej_mapa_calor, R.string.aa_ej_mapa_calor_que, { EntradaMatrices(MetodoId.MATRICES_MAPA_CALOR, a = filas("16 2 3 13", "5 11 10 8", "9 7 6 12", "4 14 15 1")) }),
    PATRON(Modulo.ALGEBRA_MAS, R.string.aa_ej_patron, R.string.aa_ej_patron_que, {
        EntradaMatrices(MetodoId.MATRICES_PATRON, a = filas("4 1 1 1 1 1", "1 4 0 0 0 0", "1 0 4 0 0 0", "1 0 0 4 0 0", "1 0 0 0 4 0", "1 0 0 0 0 4"))
    }),
    ;

    /** La etiqueta de prueba del ejemplo (`mt_ej_<nombre>`). */
    val etiqueta: String get() = "mt_ej_${name.lowercase()}"

    /** La operación que pone (para ofrecer solo los ejemplos de las operaciones del nivel elegido). */
    val operacion: MetodoId get() = crear().operacion

    /** El formulario con este ejemplo (b y x ya con el tamaño que pide la operación). */
    fun entrada(): EntradaMatrices = normalizar(crear())

    companion object {
        /** Los ejemplos de la pantalla de [modulo]. */
        fun de(modulo: Modulo): List<EjemploMatrices> = entries.filter { it.modulo == modulo }
    }
}
