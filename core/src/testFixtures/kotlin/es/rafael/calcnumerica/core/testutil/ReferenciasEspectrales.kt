package es.rafael.calcnumerica.core.testutil

/** Generado por tools/referencia/espectrales.py (mpmath 50 dígitos): NO editar a mano. */
object ReferenciasEspectrales {
    /** 23A: el par denso K, M (5×5) y sus valores propios generalizados ascendentes. */
    val K5: Array<DoubleArray> = arrayOf(doubleArrayOf(4.0, -1.0, 0.0, 2.0, 1.0), doubleArrayOf(-1.0, 3.0, 1.0, 0.0, -2.0), doubleArrayOf(0.0, 1.0, -2.0, 1.0, 0.0), doubleArrayOf(2.0, 0.0, 1.0, 5.0, -1.0), doubleArrayOf(1.0, -2.0, 0.0, -1.0, 1.0))
    val M5: Array<DoubleArray> = arrayOf(doubleArrayOf(3.0, 1.0, 0.0, 0.0, 0.0), doubleArrayOf(1.0, 4.0, 1.0, 0.0, 0.0), doubleArrayOf(0.0, 1.0, 5.0, 1.0, 0.0), doubleArrayOf(0.0, 0.0, 1.0, 4.0, 1.0), doubleArrayOf(0.0, 0.0, 0.0, 1.0, 2.0))
    val LAMBDA5: DoubleArray = doubleArrayOf(-0.648279478023154979960708940626, -0.092523961143897372066223133428, 0.423934238619773768453005066491, 2.1510574696301664499125739705, 2.40557781278845716290111911894)
    /** 23B: los 4 primeros λ de −y″ = λy, y′(0) = 0, y(1) + y′(1) = 0 (√λ·tan√λ = 1). */
    val ROBIN: DoubleArray = doubleArrayOf(0.740173884394967042223846743758, 11.734861829941968342819886884, 41.4388078475704658106189964775, 90.8082142092152484553814544499)
    /** 23B: los 4 primeros λ de −((1 + x)y′)′ = λ(1 + x)y en [0, 1] con Dirichlet (cruce de Bessel J₀Y₀). */
    val BESSEL: DoubleArray = doubleArrayOf(9.75332212475071491068952390873, 39.3559956575925814570718298872, 88.7026333089244898036851843887, 157.789352445854160949793499013)
    /** 23B: los 4 primeros λ de −y″ = λy con y′(0) = y(0) e y(1) = 0 (tan√λ = −√λ). */
    val ROBIN_IZQUIERDA: DoubleArray = doubleArrayOf(4.11585836569452283734264484895, 24.1393420304455567876654101275, 63.6591065504386866335317652199, 122.889161761920545822734691731)
    /** 23C: las energías ligadas del pozo finito |x| < 1 de profundidad 10 (ħ = m = 1). */
    val POZO_FINITO: DoubleArray = doubleArrayOf(0.81974007376663247125159956911, 3.22093997858959120150534879482, 6.94576649122618555886120837154)
    /** 23C: las energías del pozo triangular V = x con pared en x = 0 (ceros de Airy). */
    val TRIANGULAR: DoubleArray = doubleArrayOf(1.85575708148923847841656312059, 3.24460762400315952155940336926, 4.38167123928613010279218734931, 5.38661378079050005409154962853)
}
