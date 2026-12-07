package es.rafael.calcnumerica.web.java

/** Los dígitos más cortos de x según JavaScript (`String(x)`: la norma ECMAScript obliga a los más cortos y, entre ellos, al más cercano). */
private fun textoJs(x: Double): String = js("String(x)")

/** En la web, el `Double.toString` de Java a partir del texto de JavaScript ([TextoDoubleJava]). */
actual fun textoDoubleJava(x: Double): String = TextoDoubleJava.desdeJs(x, textoJs(x))
