package es.rafael.calcnumerica.core.testutil

/** Generado por tools/referencia/fase26b.py (mpmath a 50 dígitos): NO editar a mano. */
object ReferenciasFase26b {
    // ---------- 26F: ácido-base (pKw = 14) ----------
    /** El pH de cada caso de CASOS (en el orden de fase26b.py). */
    val PH = doubleArrayOf(1.999999999956570551816189, 6.978294313542888072650626, 2.875277060319266536333955, 4.760150886030822648217683, 1.632606649007388541987179, 11.1221043177036009100602, 11.50029122570771104294451, 5.124977667989282432842907, 11.00000000434294475388835)
    /** Acético 0,1 M (25 mL, pKa 4,76) con NaOH 0,1 M: el volumen del máximo de dpH/dV y el pH en la equivalencia (25 mL). */
    val VALORACION_ACETICO = doubleArrayOf(24.99999856120753040065308, 8.729537177573083815173123)
    /** H3PO4 0,1 M (10 mL) con NaOH 0,1 M: los dos primeros máximos de dpH/dV. */
    val VALORACION_FOSFORICO = doubleArrayOf(10.00004627829735072453191, 19.99970664134145540133834)

    // ---------- 26K: óptica ----------
    /** Borde recto de Fresnel: v e I/I₀ del primer máximo, e I/I₀ en v = −1, 0, 1 y 2. */
    val BORDE_FRESNEL = doubleArrayOf(1.217198250744315138778276, 1.370442919703110362047961, 0.04107612422773319135614757, 0.25, 1.259228671994910786907111, 0.8439974005646048168429899)
    /** Ángulo crítico vidrio (n = 1,5)–aire en grados. */
    val ANGULO_CRITICO = 41.81031489577859806585792

    // ---------- 26L: termodinámica (bar, L/mol, K; R = 0,08314462618 L·bar/(mol·K)) ----------
    /** CO₂ de van der Waals (a = 3,640, b = 0,04267) a 280 K: presión de vapor por áreas iguales, V líquido y V gas. */
    val MAXWELL_CO2 = doubleArrayOf(52.84264895308165060347731, 0.08087722612223909559778025, 0.2654435274267594838716328)
}
