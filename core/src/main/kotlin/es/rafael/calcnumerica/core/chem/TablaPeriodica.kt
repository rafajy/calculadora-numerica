package es.rafael.calcnumerica.core.chem

import es.rafael.calcnumerica.core.plataforma.toDouble

/** Un elemento: número atómico, símbolo y masa atómica en g/mol. */
class Elemento(val z: Int, val simbolo: String, val masa: Double)

/**
 * Los elementos 1 a 103 con su masa atómica (fase 21I): el valor convencional o abreviado de IUPAC («Standard atomic weights of the elements
 * 2021», *Pure Appl. Chem.* 95, 2023; tabla abreviada de la CIAAW), con hasta 3 decimales: H = 1,008, C = 12,011. Los elementos sin isótopos
 * estables (Tc, Pm y del Po en adelante salvo Th, Pa y U) llevan el número másico de su isótopo más estable, como en las tablas escolares
 * (Tc = 98). Del 104 en adelante no hay masa útil.
 */
object TablaPeriodica {
    private const val DATOS = """
        1 H 1.008; 2 He 4.003; 3 Li 6.94; 4 Be 9.012; 5 B 10.81; 6 C 12.011; 7 N 14.007; 8 O 15.999; 9 F 18.998; 10 Ne 20.180;
        11 Na 22.990; 12 Mg 24.305; 13 Al 26.982; 14 Si 28.085; 15 P 30.974; 16 S 32.06; 17 Cl 35.45; 18 Ar 39.95; 19 K 39.098; 20 Ca 40.078;
        21 Sc 44.956; 22 Ti 47.867; 23 V 50.942; 24 Cr 51.996; 25 Mn 54.938; 26 Fe 55.845; 27 Co 58.933; 28 Ni 58.693; 29 Cu 63.546; 30 Zn 65.38;
        31 Ga 69.723; 32 Ge 72.630; 33 As 74.922; 34 Se 78.971; 35 Br 79.904; 36 Kr 83.798; 37 Rb 85.468; 38 Sr 87.62; 39 Y 88.906; 40 Zr 91.224;
        41 Nb 92.906; 42 Mo 95.95; 43 Tc 98; 44 Ru 101.07; 45 Rh 102.906; 46 Pd 106.42; 47 Ag 107.868; 48 Cd 112.414; 49 In 114.818; 50 Sn 118.710;
        51 Sb 121.760; 52 Te 127.60; 53 I 126.904; 54 Xe 131.293; 55 Cs 132.905; 56 Ba 137.327; 57 La 138.905; 58 Ce 140.116; 59 Pr 140.908; 60 Nd 144.242;
        61 Pm 145; 62 Sm 150.36; 63 Eu 151.964; 64 Gd 157.25; 65 Tb 158.925; 66 Dy 162.500; 67 Ho 164.930; 68 Er 167.259; 69 Tm 168.934; 70 Yb 173.045;
        71 Lu 174.967; 72 Hf 178.486; 73 Ta 180.948; 74 W 183.84; 75 Re 186.207; 76 Os 190.23; 77 Ir 192.217; 78 Pt 195.084; 79 Au 196.967; 80 Hg 200.592;
        81 Tl 204.38; 82 Pb 207.2; 83 Bi 208.980; 84 Po 209; 85 At 210; 86 Rn 222; 87 Fr 223; 88 Ra 226; 89 Ac 227; 90 Th 232.038;
        91 Pa 231.036; 92 U 238.029; 93 Np 237; 94 Pu 244; 95 Am 243; 96 Cm 247; 97 Bk 247; 98 Cf 251; 99 Es 252; 100 Fm 257;
        101 Md 258; 102 No 259; 103 Lr 262
    """

    val elementos: List<Elemento> = DATOS.split(';').map { it.trim().split(Regex("""\s+""")) }.map { Elemento(it[0].toInt(), it[1], it[2].toDouble()) }

    private val porSimbolo: Map<String, Elemento> = elementos.associateBy { it.simbolo }

    fun elemento(simbolo: String): Elemento? = porSimbolo[simbolo]

    fun masa(simbolo: String): Double = porSimbolo[simbolo]?.masa ?: throw IllegalArgumentException("«$simbolo» no es un elemento")
}
