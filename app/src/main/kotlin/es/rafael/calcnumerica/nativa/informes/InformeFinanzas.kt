package es.rafael.calcnumerica.nativa.informes

import es.rafael.calcnumerica.core.finance.SistemaAmortizacion
import es.rafael.calcnumerica.core.plot.GraficosFinanzas
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.ui.finanzas.FormatoFinanzas
import es.rafael.calcnumerica.nativa.ui.finanzas.SalidaFinanzas

/** El PDF del cuadro de amortización (fase 21F): los datos del préstamo, el resumen, la gráfica del pendiente y el cuadro completo. */
object InformeFinanzas {
    fun sistema(s: SistemaAmortizacion): Int = when (s) {
        SistemaAmortizacion.FRANCES -> R.string.fi_sistema_frances
        SistemaAmortizacion.ALEMAN -> R.string.fi_sistema_aleman
        SistemaAmortizacion.AMERICANO -> R.string.fi_sistema_americano
    }

    fun modelo(p: SalidaFinanzas.Prestamo, t: TextosInforme, fecha: String): ModeloInforme {
        val c = p.cuadro
        val bloques = ArrayList<BloqueInforme>()
        bloques.add(BloqueInforme.Seccion(t.texto(R.string.fi_informe_datos)))
        bloques.add(
            BloqueInforme.Datos(
                listOf(
                    t.texto(R.string.fi_campo_capital) to FormatoFinanzas.euros(c.capital),
                    t.texto(R.string.fi_sistema) to t.texto(sistema(c.sistema)),
                    t.texto(R.string.fi_tin) to FormatoFinanzas.porcentaje(p.tin),
                    t.texto(R.string.fi_tae) to FormatoFinanzas.porcentaje(p.tae),
                    t.texto(R.string.fi_numero_cuotas) to c.filas.size.toString(),
                    t.texto(R.string.fi_primera_cuota) to FormatoFinanzas.euros(c.filas.first().cuota),
                    t.texto(R.string.fi_total_intereses) to FormatoFinanzas.euros(c.totalIntereses),
                    t.texto(R.string.fi_total_pagado) to FormatoFinanzas.euros(c.totalCuotas),
                ),
            ),
        )
        bloques.add(BloqueInforme.Grafico(GraficosFinanzas.pendiente(c), t.texto(R.string.fi_grafica)))
        bloques.add(
            BloqueInforme.Tabla(
                listOf(t.texto(R.string.fi_col_periodo), t.texto(R.string.fi_col_cuota), t.texto(R.string.fi_col_interes), t.texto(R.string.fi_col_amortizacion), t.texto(R.string.fi_col_pendiente)),
                c.filas.map { listOf(it.periodo.toString(), FormatoFinanzas.importe(it.cuota), FormatoFinanzas.importe(it.interes), FormatoFinanzas.importe(it.amortizacion), FormatoFinanzas.importe(it.pendiente)) },
                t.texto(R.string.fi_cuadro),
            ),
        )
        return ModeloInforme(
            t.texto(R.string.fi_informe_titulo), fecha, t.texto(R.string.inf_pie, fecha), bloques,
            paginaDe = { a, b -> t.texto(R.string.inf_pagina, a, b) },
            continua = { if (it.isEmpty()) t.texto(R.string.inf_continua_sin_titulo) else t.texto(R.string.inf_continua, it) },
            columnasDe = { a, b, n -> t.texto(R.string.inf_columnas, a, b, n) },
        )
    }
}
