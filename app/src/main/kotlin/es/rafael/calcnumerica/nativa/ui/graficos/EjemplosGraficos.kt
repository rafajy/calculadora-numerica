package es.rafael.calcnumerica.nativa.ui.graficos

import androidx.annotation.StringRes
import es.rafael.calcnumerica.nativa.R

/**
 * Los ejemplos de Gráficos 2D en la línea «Ejemplos para probar» del armazón común (hallado en el móvil tras los lotes 5 y 6: solo había un
 * botón «Ejemplo» que rellenaba uno por modo). Cada uno pone su [modo] y sus datos con [aplicar], sin tocar el explorador; [etiqueta] es la de
 * las pruebas. Los de modos distintos de cartesianas solo se ofrecen desde el nivel Intermedio, como esos modos.
 */
enum class EjemploGrafico(@StringRes val nombre: Int, @StringRes val queMuestra: Int, val modo: ModoGrafico, private val datos: (EntradaGraficos) -> EntradaGraficos) {
    ONDAS(R.string.gr_ej_ondas, R.string.gr_ej_ondas_que, ModoGrafico.CARTESIANAS, { it.copy(curvas = listOf("sin(x)", "a*cos(b*x)"), deslizar = "a, b") }),
    CUBICA(R.string.gr_ej_cubica, R.string.gr_ej_cubica_que, ModoGrafico.CARTESIANAS, { it.copy(curvas = listOf("x^3 - 3*x"), xDesde = "-3", xHasta = "3") }),
    AMORTIGUADA(R.string.gr_ej_amortiguada, R.string.gr_ej_amortiguada_que, ModoGrafico.CARTESIANAS, { it.copy(curvas = listOf("exp(-x/4)*sin(3*x)"), xDesde = "0", xHasta = "12") }),
    LISSAJOUS(R.string.gr_ej_lissajous, R.string.gr_ej_lissajous_que, ModoGrafico.PARAMETRICAS, { it.copy(xt = "cos(3*t)", yt = "sin(2*t)", tMin = "0", tMax = "2*pi") }),
    ROSA(R.string.gr_ej_rosa, R.string.gr_ej_rosa_que, ModoGrafico.POLARES, { it.copy(curvas = listOf("cos(4*t)"), tMin = "0", tMax = "2*pi") }),
    CIRCULO(R.string.gr_ej_circulo, R.string.gr_ej_circulo_que, ModoGrafico.IMPLICITAS, { it.copy(curvas = listOf("x^2+y^2=4")) }),
    RELIEVE(R.string.gr_ej_relieve, R.string.gr_ej_relieve_que, ModoGrafico.CONTORNO, { it.copy(curvas = listOf("sin(x)*cos(y)"), niveles = "8") }),
    REGION(R.string.gr_ej_region, R.string.gr_ej_region_que, ModoGrafico.INECUACIONES, { it.copy(curvas = listOf("x^2 + y^2 <= a^2", "y >= x"), deslizar = "a") }),
    CAJAS(R.string.gr_ej_cajas, R.string.gr_ej_cajas_que, ModoGrafico.DATOS, { it.copy(curvas = listOf("1, 2, 3, 4, 5, 6, 7, 8, 9, 40", "2, 4, 4, 5, 5, 6, 7, 9"), dispersion = false) }),
    DISPERSION(R.string.gr_ej_dispersion, R.string.gr_ej_dispersion_que, ModoGrafico.DATOS, { it.copy(curvas = listOf("1, 2, 3, 4, 5, 6", "2, 4, 5, 8, 9, 12"), dispersion = true) }),
    ;

    /** La etiqueta de prueba del ejemplo (`grafico_ej_<nombre>`). */
    val etiqueta: String get() = "grafico_ej_${name.lowercase()}"

    /**
     * La [entrada] con este ejemplo: su modo y sus datos; el intervalo de dibujo y los deslizadores forzados que no pone, vacíos (que no se
     * arrastren los del anterior). Las opciones del explorador quedan como estaban.
     */
    fun aplicar(entrada: EntradaGraficos): EntradaGraficos =
        datos(entrada.copy(modo = modo, deslizar = "", xDesde = "", xHasta = "", yDesde = "", yHasta = ""))
}
