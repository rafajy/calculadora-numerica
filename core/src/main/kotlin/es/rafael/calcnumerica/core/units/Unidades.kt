package es.rafael.calcnumerica.core.units

import java.math.BigDecimal

/**
 * Una unidad de medida. Su relación con la unidad base de su magnitud es AFÍN y se guarda en decimal EXACTO:
 * `base = (valor + desplazamiento) · mul / div`. Las definiciones son las legales o convencionales (pie = 0,3048 m
 * exactos, libra = 0,45359237 kg, caloría termoquímica = 4,184 J, atmósfera = 101 325 Pa, °F = (K·9/5) − 459,67…);
 * las que son cocientes (km/h = 1000/3600 m/s, grado = π/180 rad) se escriben como cociente para no redondear
 * antes de tiempo. Referencia: BIPM, *Le Système international d’unités* (9.ª ed., 2019) y NIST SP 811 (2008), apéndice B.
 *
 * [id] es estable (lo usan las pruebas y la app para recordar la elección); [simbolo] y [nombre] son lo que se muestra.
 */
class Unidad internal constructor(
    val id: String,
    val simbolo: String,
    val nombre: String,
    internal val mul: BigDecimal,
    internal val div: BigDecimal,
    internal val desplazamiento: BigDecimal,
) {
    override fun toString() = simbolo
}

private val PI_DECIMAL = BigDecimal("3.14159265358979323846264338327950288419716939937510582097494459")
private val DOS_PI = PI_DECIMAL.multiply(BigDecimal(2))

private fun un(id: String, simbolo: String, nombre: String, mul: String = "1", div: String = "1", desp: String = "0") =
    Unidad(id, simbolo, nombre, BigDecimal(mul), BigDecimal(div), BigDecimal(desp))

private fun un(id: String, simbolo: String, nombre: String, mul: BigDecimal, div: BigDecimal) =
    Unidad(id, simbolo, nombre, mul, div, BigDecimal.ZERO)

/**
 * Las 23 magnitudes del conversor (SPEC §15). La primera unidad de cada una es su unidad BASE (la del SI, o el byte en
 * información y el kelvin en temperatura). [absoluta]: la magnitud tiene un cero absoluto (temperatura): un valor por
 * debajo es un error, no un número. Una diferencia de temperatura no lo tiene.
 */
enum class Magnitud(val unidades: List<Unidad>, val absoluta: Boolean = false) {
    LONGITUD(
        listOf(
            un("m", "m", "metro"), un("km", "km", "kilómetro", "1000"), un("cm", "cm", "centímetro", div = "100"),
            un("mm", "mm", "milímetro", div = "1000"), un("um", "µm", "micrómetro", "1e-6"), un("nm", "nm", "nanómetro", "1e-9"),
            un("in", "in", "pulgada", "0.0254"), un("ft", "ft", "pie", "0.3048"), un("yd", "yd", "yarda", "0.9144"),
            un("mi", "mi", "milla", "1609.344"), un("nmi", "M", "milla náutica", "1852"), un("ly", "al", "año luz", "9460730472580800"),
        ),
    ),
    SUPERFICIE(
        listOf(
            un("m2", "m²", "metro cuadrado"), un("km2", "km²", "kilómetro cuadrado", "1e6"), un("cm2", "cm²", "centímetro cuadrado", div = "1e4"),
            un("mm2", "mm²", "milímetro cuadrado", div = "1e6"), un("ha", "ha", "hectárea", "1e4"), un("a", "a", "área", "100"),
            un("in2", "in²", "pulgada cuadrada", "0.00064516"), un("ft2", "ft²", "pie cuadrado", "0.09290304"),
            un("yd2", "yd²", "yarda cuadrada", "0.83612736"), un("acre", "acre", "acre", "4046.8564224"),
            un("mi2", "mi²", "milla cuadrada", "2589988.110336"),
        ),
    ),
    VOLUMEN(
        listOf(
            un("m3", "m³", "metro cúbico"), un("L", "L", "litro", div = "1000"), un("mL", "mL", "mililitro", div = "1e6"),
            un("dm3", "dm³", "decímetro cúbico", div = "1000"), un("cm3", "cm³", "centímetro cúbico", div = "1e6"),
            un("galUS", "gal (EE. UU.)", "galón estadounidense", "0.003785411784"), un("galUK", "gal (R. U.)", "galón imperial", "0.00454609"),
            un("ptUS", "pt (EE. UU.)", "pinta estadounidense", "0.000473176473"), un("flozUS", "fl oz (EE. UU.)", "onza líquida estadounidense", "0.0000295735295625"),
            un("ft3", "ft³", "pie cúbico", "0.028316846592"), un("in3", "in³", "pulgada cúbica", "0.000016387064"),
        ),
    ),
    MASA(
        listOf(
            un("kg", "kg", "kilogramo"), un("g", "g", "gramo", div = "1000"), un("mg", "mg", "miligramo", div = "1e6"),
            un("ug", "µg", "microgramo", div = "1e9"), un("t", "t", "tonelada", "1000"), un("lb", "lb", "libra", "0.45359237"),
            un("oz", "oz", "onza", "0.028349523125"), un("st", "st", "stone", "6.35029318"),
        ),
    ),
    TEMPERATURA(
        listOf(
            un("K", "K", "kelvin"), un("C", "°C", "grado Celsius", desp = "273.15"),
            un("F", "°F", "grado Fahrenheit", "5", "9", "459.67"), un("R", "°R", "grado Rankine", "5", "9"),
        ),
        absoluta = true,
    ),
    DIFERENCIA_TEMPERATURA(
        listOf(
            un("dK", "ΔK", "kelvin (diferencia)"), un("dC", "Δ°C", "grado Celsius (diferencia)"),
            un("dF", "Δ°F", "grado Fahrenheit (diferencia)", "5", "9"), un("dR", "Δ°R", "grado Rankine (diferencia)", "5", "9"),
        ),
    ),
    TIEMPO(
        listOf(
            un("s", "s", "segundo"), un("ms", "ms", "milisegundo", div = "1000"), un("us", "µs", "microsegundo", div = "1e6"),
            un("ns", "ns", "nanosegundo", div = "1e9"), un("min", "min", "minuto", "60"), un("h", "h", "hora", "3600"),
            un("d", "d", "día", "86400"), un("sem", "sem", "semana", "604800"), un("a", "a", "año juliano (365,25 d)", "31557600"),
        ),
    ),
    VELOCIDAD(
        listOf(
            un("m/s", "m/s", "metro por segundo"), un("km/h", "km/h", "kilómetro por hora", "1000", "3600"),
            un("mi/h", "mi/h", "milla por hora", "1609.344", "3600"), un("kn", "kn", "nudo", "1852", "3600"),
            un("ft/s", "ft/s", "pie por segundo", "0.3048"),
        ),
    ),
    ACELERACION(
        listOf(
            un("m/s2", "m/s²", "metro por segundo al cuadrado"), un("g0", "g₀", "gravedad estándar", "9.80665"),
            un("ft/s2", "ft/s²", "pie por segundo al cuadrado", "0.3048"), un("Gal", "Gal", "gal (cm/s²)", div = "100"),
        ),
    ),
    FUERZA(
        listOf(
            un("N", "N", "newton"), un("kN", "kN", "kilonewton", "1000"), un("dyn", "dyn", "dina", "1e-5"),
            un("kgf", "kgf", "kilogramo-fuerza", "9.80665"), un("lbf", "lbf", "libra-fuerza", "4.4482216152605"),
        ),
    ),
    PRESION(
        listOf(
            un("Pa", "Pa", "pascal"), un("hPa", "hPa", "hectopascal", "100"), un("kPa", "kPa", "kilopascal", "1000"),
            un("MPa", "MPa", "megapascal", "1e6"), un("bar", "bar", "bar", "1e5"), un("mbar", "mbar", "milibar", "100"),
            un("atm", "atm", "atmósfera", "101325"), un("Torr", "Torr", "torr", "101325", "760"),
            un("mmHg", "mmHg", "milímetro de mercurio", "133.322387415"), un("psi", "psi", "libra por pulgada cuadrada", "4.4482216152605", "0.00064516"),
        ),
    ),
    ENERGIA(
        listOf(
            un("J", "J", "julio"), un("kJ", "kJ", "kilojulio", "1000"), un("MJ", "MJ", "megajulio", "1e6"),
            un("cal", "cal", "caloría", "4.184"), un("kcal", "kcal", "kilocaloría", "4184"), un("Wh", "Wh", "vatio hora", "3600"),
            un("kWh", "kWh", "kilovatio hora", "3.6e6"), un("eV", "eV", "electronvoltio", "1.602176634e-19"),
            un("BTU", "BTU", "unidad térmica británica", "1055.05585262"), un("erg", "erg", "ergio", "1e-7"),
        ),
    ),
    POTENCIA(
        listOf(
            un("W", "W", "vatio"), un("kW", "kW", "kilovatio", "1000"), un("MW", "MW", "megavatio", "1e6"),
            un("CV", "CV", "caballo de vapor", "735.49875"),
            // 1 hp = 550 ft·lbf/s
            un("hp", "hp", "caballo de potencia (hp)", BigDecimal("550").multiply(BigDecimal("0.3048")).multiply(BigDecimal("4.4482216152605")), BigDecimal.ONE),
            un("BTU/h", "BTU/h", "BTU por hora", "1055.05585262", "3600"),
        ),
    ),
    ANGULO(
        listOf(
            un("rad", "rad", "radián"), un("deg", "°", "grado sexagesimal", PI_DECIMAL, BigDecimal(180)),
            un("arcmin", "′", "minuto de arco", PI_DECIMAL, BigDecimal(10800)), un("arcsec", "″", "segundo de arco", PI_DECIMAL, BigDecimal(648000)),
            un("grad", "gon", "gradián", PI_DECIMAL, BigDecimal(200)), un("rev", "rev", "vuelta", DOS_PI, BigDecimal.ONE),
        ),
    ),
    FRECUENCIA(
        listOf(
            un("Hz", "Hz", "hercio"), un("kHz", "kHz", "kilohercio", "1000"), un("MHz", "MHz", "megahercio", "1e6"),
            un("GHz", "GHz", "gigahercio", "1e9"), un("rpm", "rpm", "revolución por minuto", div = "60"),
            un("rad/s", "rad/s", "radián por segundo", BigDecimal.ONE, DOS_PI),
        ),
    ),
    INFORMACION(
        listOf(
            un("B", "B", "byte"), un("bit", "bit", "bit", div = "8"), un("kbit", "kbit", "kilobit", "125"), un("Mbit", "Mbit", "megabit", "125000"),
            un("kB", "kB", "kilobyte (1000 B)", "1000"), un("MB", "MB", "megabyte (10⁶ B)", "1e6"), un("GB", "GB", "gigabyte (10⁹ B)", "1e9"),
            un("TB", "TB", "terabyte (10¹² B)", "1e12"), un("KiB", "KiB", "kibibyte (1024 B)", "1024"), un("MiB", "MiB", "mebibyte (1024² B)", "1048576"),
            un("GiB", "GiB", "gibibyte (1024³ B)", "1073741824"), un("TiB", "TiB", "tebibyte (1024⁴ B)", "1099511627776"),
        ),
    ),
    DENSIDAD(
        listOf(
            un("kg/m3", "kg/m³", "kilogramo por metro cúbico"), un("g/cm3", "g/cm³", "gramo por centímetro cúbico", "1000"),
            un("g/L", "g/L", "gramo por litro"), un("kg/L", "kg/L", "kilogramo por litro", "1000"),
            un("lb/ft3", "lb/ft³", "libra por pie cúbico", "0.45359237", "0.028316846592"),
        ),
    ),
    CAUDAL(
        listOf(
            un("m3/s", "m³/s", "metro cúbico por segundo"), un("L/s", "L/s", "litro por segundo", div = "1000"),
            un("L/min", "L/min", "litro por minuto", div = "60000"), un("m3/h", "m³/h", "metro cúbico por hora", div = "3600"),
            un("galUS/min", "gal/min (EE. UU.)", "galón estadounidense por minuto", "0.003785411784", "60"),
            un("ft3/s", "ft³/s", "pie cúbico por segundo", "0.028316846592"),
        ),
    ),
    CONCENTRACION_MOLAR(
        listOf(
            un("mol/m3", "mol/m³", "mol por metro cúbico"), un("M", "mol/L", "molar (mol por litro)", "1000"),
            un("mM", "mmol/L", "milimolar"), un("uM", "µmol/L", "micromolar", div = "1000"), un("nM", "nmol/L", "nanomolar", div = "1e6"),
        ),
    ),
    CORRIENTE(
        listOf(
            un("A", "A", "amperio"), un("mA", "mA", "miliamperio", div = "1000"), un("uA", "µA", "microamperio", div = "1e6"),
            un("nA", "nA", "nanoamperio", div = "1e9"), un("kA", "kA", "kiloamperio", "1000"),
        ),
    ),
    TENSION(
        listOf(
            un("V", "V", "voltio"), un("mV", "mV", "milivoltio", div = "1000"), un("uV", "µV", "microvoltio", div = "1e6"),
            un("kV", "kV", "kilovoltio", "1000"), un("MV", "MV", "megavoltio", "1e6"),
        ),
    ),
    RESISTENCIA(
        listOf(
            un("ohm", "Ω", "ohmio"), un("mohm", "mΩ", "miliohmio", div = "1000"), un("kohm", "kΩ", "kiloohmio", "1000"),
            un("Mohm", "MΩ", "megaohmio", "1e6"), un("Gohm", "GΩ", "gigaohmio", "1e9"),
        ),
    ),
    CARGA(
        listOf(
            un("C", "C", "culombio"), un("mC", "mC", "miliculombio", div = "1000"), un("uC", "µC", "microculombio", div = "1e6"),
            un("nC", "nC", "nanoculombio", div = "1e9"), un("Ah", "Ah", "amperio hora", "3600"), un("mAh", "mAh", "miliamperio hora", "3.6"),
            un("e", "e", "carga elemental", "1.602176634e-19"),
        ),
    ),
    ;

    /** La unidad base (la primera). */
    val base: Unidad get() = unidades[0]

    /** La unidad con ese [id], o `null` si no es de esta magnitud. */
    fun unidad(id: String): Unidad? = unidades.firstOrNull { it.id == id }
}
