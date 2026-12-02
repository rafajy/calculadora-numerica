package es.rafael.calcnumerica.nativa.dominio

import es.rafael.calcnumerica.nativa.datos.AjustesApp
import org.junit.Test
import kotlin.test.assertEquals

/** Formato de números configurable (fase 17A): cifras significativas, notación y separador decimal. */
class FormatoNumerosTest {
    private fun f(x: Double, cifras: Int = 0, notacion: Notacion = Notacion.AUTOMATICA, coma: Boolean = true) =
        FormatoNumeros(cifras, notacion, coma).formatear(x)

    @Test
    fun `por omision es la representacion completa de siempre`() {
        // la misma salida que antes de la fase 17A: precisión completa, enteros sin «,0», coma decimal
        assertEquals("512", f(512.0))
        assertEquals("0,30000000000000004", f(0.1 + 0.2))
        assertEquals("-1,5", f(-1.5))
        assertEquals("0", f(-0.0))
        // auditoría 2026-11-29 (BUG-007): sin el «,0» sobrante de Double.toString antes de la E
        assertEquals("1E-5", f(1e-5))
        assertEquals("1E20", f(1e20))
        assertEquals("1,5E-8", f(1.5e-8))
        assertEquals("123456789012345", f(123456789012345.0))
        assertEquals("NaN", f(Double.NaN))
        assertEquals("Infinity", f(Double.POSITIVE_INFINITY))
    }

    @Test
    fun `el punto decimal se puede elegir`() {
        assertEquals("0.30000000000000004", f(0.1 + 0.2, coma = false))
        assertEquals("1.25", f(1.25, cifras = 3, coma = false))
        assertEquals("1.23E-7", f(1.234e-7, cifras = 3, coma = false))
    }

    @Test
    fun `las cifras significativas redondean el valor binario exacto`() {
        assertEquals("3,14159", f(Math.PI, cifras = 6))
        assertEquals("0,3", f(0.1 + 0.2, cifras = 15))
        // 2,675 es en binario 2,67499999…: a 3 cifras es 2,67 (no 2,68)
        assertEquals("2,67", f(2.675, cifras = 3))
        // la mitad exacta (0,125 es exacto en binario) sube
        assertEquals("0,13", f(0.125, cifras = 2))
        // 9,9999 a 3 cifras es 10: el exponente se cuenta tras redondear
        assertEquals("10", f(9.9999, cifras = 3))
        assertEquals("-2,72", f(-Math.E, cifras = 3))
        assertEquals("0", f(0.0, cifras = 5))
        assertEquals("0", f(-0.0, cifras = 5, notacion = Notacion.CIENTIFICA))
    }

    @Test
    fun `la notacion automatica pasa a cientifica cuando el numero no cabe en las cifras`() {
        assertEquals("1230", f(1234.0, cifras = 3))
        assertEquals("1,23E6", f(1234567.0, cifras = 3))
        assertEquals("0,0000123", f(1.23e-5, cifras = 3))
        assertEquals("1,23E-6", f(1.23e-6, cifras = 3))
        assertEquals("100", f(100.0, cifras = 10))
    }

    @Test
    fun `notacion normal cientifica e ingenieria`() {
        assertEquals("1234,57", f(1234.567, cifras = 6, notacion = Notacion.NORMAL))
        assertEquals("0,000001234", f(1.234e-6, cifras = 4, notacion = Notacion.NORMAL))
        // la normal no escribe 300 cifras: fuera de su rango usa la científica
        assertEquals("1E300", f(1e300, cifras = 4, notacion = Notacion.NORMAL))
        assertEquals("1,23457E3", f(1234.567, cifras = 6, notacion = Notacion.CIENTIFICA))
        assertEquals("5E0", f(5.0, cifras = 6, notacion = Notacion.CIENTIFICA))
        assertEquals("-2,5E-3", f(-0.0025, notacion = Notacion.CIENTIFICA))
        // ingeniería: exponente múltiplo de 3 y mantisa en [1, 1000)
        assertEquals("1,23457E3", f(1234.567, cifras = 6, notacion = Notacion.INGENIERIA))
        assertEquals("12,3457E3", f(12345.67, cifras = 6, notacion = Notacion.INGENIERIA))
        assertEquals("123,457E3", f(123456.7, cifras = 6, notacion = Notacion.INGENIERIA))
        assertEquals("4,7E-9", f(4.7e-9, notacion = Notacion.INGENIERIA))
        assertEquals("470E-12", f(4.7e-10, notacion = Notacion.INGENIERIA))
        assertEquals("1E0", f(1.0, notacion = Notacion.INGENIERIA))
        // sin límite de cifras se usan las de la representación más corta, sin inventar
        assertEquals("3,0000000000000004E-1", f(0.1 + 0.2, notacion = Notacion.CIENTIFICA))
    }

    @Test
    fun `los no finitos no cambian con el formato`() {
        for (n in Notacion.entries) {
            assertEquals("NaN", f(Double.NaN, cifras = 4, notacion = n))
            assertEquals("-Infinity", f(Double.NEGATIVE_INFINITY, cifras = 4, notacion = n))
        }
    }

    @Test
    fun `los ajustes del formato se guardan y se leen`() {
        val a = AjustesApp(formato = FormatoNumeros(8, Notacion.INGENIERIA, comaDecimal = false))
        assertEquals(a, AjustesApp.desde(a.aClaves()))
        // lo ilegible o fuera de las opciones vuelve al de por omisión
        val raro = AjustesApp.desde(mapOf(AjustesApp.CIFRAS to "99", AjustesApp.NOTACION to "RARA", AjustesApp.SEPARADOR to "?"))
        assertEquals(FormatoNumeros(), raro.formato)
        assertEquals(FormatoNumeros(), AjustesApp().formato)
    }

    /**
     * Auditoría 2026-11-29, BUG-005: los mensajes del motor traían los números con punto y con la notación de Kotlin («2.0», «1.0E-10»). En pantalla
     * van con el formato de Ajustes; lo que va entre «…» (lo que escribió el usuario, que se lee con punto), los enteros y los nombres no cambian.
     */
    @Test
    fun `los numeros de los mensajes del motor siguen el formato de Ajustes`() {
        val coma = FormatoNumeros()
        assertEquals(
            "x = 1,570796326793586 no es una raíz verificada (|f(x)| = 7,630276533937319E11)",
            coma.numerosDelMotor("x = 1.570796326793586 no es una raíz verificada (|f(x)| = 7.630276533937319E11)"),
        )
        assertEquals("No hay cambio de signo en [-1, 1] (f(a) = 2, f(b) = 2)", coma.numerosDelMotor("No hay cambio de signo en [-1.0, 1.0] (f(a) = 2.0, f(b) = 2.0)"))
        assertEquals("Tolerancia combinada (abs 0, rel 1E-10)", coma.numerosDelMotor("Tolerancia combinada (abs 0.0, rel 1.0E-10)"))
        assertEquals("residuo relativo 7,8E-13", coma.numerosDelMotor("residuo relativo 7.8e-13"))
        assertEquals("Se superó el límite de tiempo (2 s).", coma.numerosDelMotor("Se superó el límite de tiempo (2.0 s)."))
        assertEquals("cambia 4,98093E-7, κ2 = 6,166", coma.numerosDelMotor("cambia 4.98093e-7, κ2 = 6.166"))
        // no cambian: lo citado entre «…», enteros, nombres con cifras, versiones de la fórmula
        assertEquals("«1.5+x» no está definido (carácter 3)", coma.numerosDelMotor("«1.5+x» no está definido (carácter 3)"))
        assertEquals("línea 2: «y__d1», log2(8) y x2", coma.numerosDelMotor("línea 2: «y__d1», log2(8) y x2"))
        // con punto decimal en Ajustes, solo se quita la notación de Kotlin
        assertEquals("[-1, 1.5] y 1E-10", FormatoNumeros(comaDecimal = false).numerosDelMotor("[-1.0, 1.5] y 1.0E-10"))
    }
}
