package es.rafael.calcnumerica.nativa.ui.dispersos

import androidx.annotation.StringRes
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.sparse.TipoPrecondicionador
import es.rafael.calcnumerica.nativa.R

/**
 * Los ejemplos de Álgebra dispersa en la línea «Ejemplos para probar» del armazón común (pedidos tras la prueba de uniformidad: al menos cinco).
 * Cada uno parte del formulario por omisión y pone la matriz, el método y el lado derecho; lo que se espera de cada uno está en
 * `EjemplosDispersosTest`.
 */
enum class EjemploDisperso(@StringRes val nombre: Int, @StringRes val queMuestra: Int, private val crear: EntradaDispersa.() -> EntradaDispersa) {
    /** Poisson 2D de 2500 incógnitas por PCG con Cholesky incompleto; b = A·1, así que la solución es x = 1. */
    POISSON_2D(R.string.dp_ej_poisson_2d, R.string.dp_ej_poisson_2d_que, {
        copy(operacion = MetodoId.SPARSE_PCG, tipoEntrada = TipoEntradaDispersa.GENERADOR, generador = TipoGeneradorDisperso.POISSON_2D, tamano = "50", precondicionador = TipoPrecondicionador.IC0, origenB = OrigenB.SOLUCION_UNOS)
    }),

    /** Convección-difusión (no simétrica) por GMRES(30) con ILU(0). */
    CONVECCION(R.string.dp_ej_conveccion, R.string.dp_ej_conveccion_que, {
        copy(operacion = MetodoId.SPARSE_GMRES, tipoEntrada = TipoEntradaDispersa.GENERADOR, generador = TipoGeneradorDisperso.CONV_DIFUSION, tamano = "30", peclet = "1", precondicionador = TipoPrecondicionador.ILU0, reinicio = "30", origenB = OrigenB.SOLUCION_UNOS)
    }),

    /** La tridiagonal (−1, 1, −1) de orden 100: simétrica pero indefinida (λ entre −1 y 3), donde PCG no vale y MINRES sí. */
    INDEFINIDA(R.string.dp_ej_indefinida, R.string.dp_ej_indefinida_que, {
        copy(operacion = MetodoId.SPARSE_MINRES, tipoEntrada = TipoEntradaDispersa.TRIDIAGONAL, n = "100", inferior = "-1", diagonal = "1", superior = "-1", precondicionador = TipoPrecondicionador.NINGUNO, origenB = OrigenB.SOLUCION_UNOS)
    }),

    /** Una 3×3 escrita a mano en COO por BiCGSTAB, con b = (2, 4, 10): x = (1, 2, 3). */
    COO_PEQUENA(R.string.dp_ej_coo, R.string.dp_ej_coo_que, {
        copy(operacion = MetodoId.SPARSE_BICGSTAB, tipoEntrada = TipoEntradaDispersa.COO, coo = "1 1 4\n1 2 -1\n2 1 -1\n2 2 4\n2 3 -1\n3 2 -1\n3 3 4", cooFilas = "", cooColumnas = "", precondicionador = TipoPrecondicionador.NINGUNO, origenB = OrigenB.LISTA, listaB = "2, 4, 10")
    }),

    /** Los cuatro métodos de Krylov con Poisson 1D de orden 200. */
    COMPARAR(R.string.dp_ej_comparar, R.string.dp_ej_comparar_que, {
        copy(operacion = MetodoId.SPARSE_COMPARAR, tipoEntrada = TipoEntradaDispersa.GENERADOR, generador = TipoGeneradorDisperso.POISSON_1D, tamano = "200", precondicionador = TipoPrecondicionador.NINGUNO, reinicio = "30", origenB = OrigenB.SOLUCION_UNOS)
    }),

    /** PCG con cada precondicionador en Poisson 2D de 900 incógnitas. */
    PRECONDICIONADORES(R.string.dp_ej_precondicionadores, R.string.dp_ej_precondicionadores_que, {
        copy(operacion = MetodoId.SPARSE_COMPARAR_PREC, metodoBase = MetodoId.SPARSE_PCG, tipoEntrada = TipoEntradaDispersa.GENERADOR, generador = TipoGeneradorDisperso.POISSON_2D, tamano = "30", origenB = OrigenB.SOLUCION_UNOS)
    }),

    /** Los cuatro menores valores propios de la tridiagonal (−1, 2, −1) de orden 100 por Lanczos: 2 − 2·cos(kπ/101). */
    AUTOVALORES(R.string.dp_ej_autovalores, R.string.dp_ej_autovalores_que, {
        copy(operacion = MetodoId.SPARSE_EIGS, tipoEntrada = TipoEntradaDispersa.TRIDIAGONAL, n = "100", inferior = "-1", diagonal = "2", superior = "-1", numeroAutovalores = "4", sigma = "")
    }),
    ;

    /** La etiqueta de prueba del ejemplo (`dp_ej_<nombre>`). */
    val etiqueta: String get() = "dp_ej_${name.lowercase()}"

    /** El formulario con este ejemplo (sobre el de por omisión: tolerancia y máximo de iteraciones de siempre). */
    fun entrada(): EntradaDispersa = EntradaDispersa().crear()
}
