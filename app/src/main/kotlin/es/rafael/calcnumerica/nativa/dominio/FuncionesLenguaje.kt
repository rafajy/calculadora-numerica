package es.rafael.calcnumerica.nativa.dominio

import androidx.annotation.StringRes
import es.rafael.calcnumerica.nativa.R

/** Los grupos de funciones (los mismos que las pestañas del teclado, más «Matrices»). */
enum class GrupoFuncion(@StringRes val nombre: Int) {
    TRIG(R.string.familia_trig),
    HIPERB(R.string.familia_hiperb),
    POT_LOG(R.string.familia_pot_log),
    COMPLEJOS(R.string.familia_complejos),
    ENTEROS(R.string.familia_enteros),
    COMBIN(R.string.familia_combin),
    /** Fase 21A: comparaciones, and/or/not, if, piecewise, heaviside, ind e isclose (solo en «Todas f(x)»; los operadores se insertan con espacios). */
    LOGICA(R.string.grupo_logica),
    /** Fase 21C: mcd, primos, factorización, aritmética modular, resto chino y fracciones continuas (familia «Teoría» del teclado). */
    TEORIA(R.string.familia_teoria),
    /** Fase 21C: operaciones de bits (en «Teoría» con la ⇧, o en «Todas f(x)»). */
    BITS(R.string.grupo_bits),
    /** Fase 21D: ulp, nextup y nextdown (solo en «Todas f(x)»; el laboratorio es el módulo «Coma flotante»). */
    COMA_FLOTANTE(R.string.grupo_coma_flotante),
    MATRICES(R.string.grupo_matrices),
    /** Fase 19E: dot, cross, norm, angle, proj, linspace, cumsum, diff y trapz (solo en «Todas f(x)»). */
    VECTORES(R.string.grupo_vectores),
    ALEATORIOS(R.string.grupo_aleatorios),
    /** Fase 19G: mc, la comprobación de Monte Carlo de un valor con incertidumbre (solo en «Todas f(x)»; el ± está en la familia Física). */
    INCERTIDUMBRE(R.string.grupo_incertidumbre),
    POLINOMIOS(R.string.familia_polinomios),
    ESTADISTICA(R.string.familia_estadistica),
    /** Fase 21K: pdf, cdf e inversa de las distribuciones (solo en «Todas f(x)»). */
    DISTRIBUCIONES(R.string.grupo_distribuciones),
    SERIES(R.string.grupo_series),
    /** Fase 19A: solve, integral y deriv; fase 19L: laplace e ilaplace (solo en «Todas f(x)»). */
    METODOS(R.string.grupo_metodos),
    /** Fase 19D: gamma, erf, Bessel, zeta, W de Lambert y elípticas (solo en «Todas f(x)»). */
    ESPECIALES(R.string.grupo_especiales),
    CONSTANTES(R.string.grupo_constantes),
    FISICA(R.string.familia_fisica),
}

/**
 * Una función (o constante) del lenguaje de la calculadora (SPEC §3): su [nombre], lo que se inserta al elegirla ([insertar]), cómo se escribe
 * ([firma]), qué hace ([descripcion]) y un [ejemplo] con lo que se ve al calcularlo ([resultado]). `FuncionesLenguajeTest` exige que estén las 46
 * de SPEC y que cada ejemplo dé su resultado.
 */
data class FuncionLenguaje(
    val nombre: String,
    val grupo: GrupoFuncion,
    val firma: String,
    @StringRes val descripcion: Int,
    val ejemplo: String,
    val resultado: String,
    val insertar: String = "$nombre(",
)

object FuncionesLenguaje {
    private fun f(n: String, g: GrupoFuncion, firma: String, d: Int, ej: String, res: String) = FuncionLenguaje(n, g, firma, d, ej, res)

    /** Fase 21A: un operador de comparación o lógico, que se inserta entre espacios. */
    private fun operador(n: String, firma: String, d: Int, ej: String, res: String) = FuncionLenguaje(n, GrupoFuncion.LOGICA, firma, d, ej, res, insertar = " $n ")

    /** Fase 21A: los operadores del grupo Lógica (no son funciones: no se insertan con paréntesis). */
    val OPERADORES: Set<String> = setOf("<", "<=", ">", ">=", "==", "!=", "and", "or", "not")

    val TODAS: List<FuncionLenguaje> = listOf(
        f("sin", GrupoFuncion.TRIG, "sin(x)", R.string.fn_sin, "sin(0)", "0"),
        f("cos", GrupoFuncion.TRIG, "cos(x)", R.string.fn_cos, "cos(0)", "1"),
        f("tan", GrupoFuncion.TRIG, "tan(x)", R.string.fn_tan, "tan(0)", "0"),
        f("asin", GrupoFuncion.TRIG, "asin(x)", R.string.fn_asin, "asin(1)", "1,5707963267948966"),
        f("acos", GrupoFuncion.TRIG, "acos(x)", R.string.fn_acos, "acos(1)", "0"),
        f("atan", GrupoFuncion.TRIG, "atan(x)", R.string.fn_atan, "atan(1)", "0,7853981633974483"),
        f("atan2", GrupoFuncion.TRIG, "atan2(y, x)", R.string.fn_atan2, "atan2(1, 1)", "0,7853981633974483"),
        f("deg", GrupoFuncion.TRIG, "deg(x)", R.string.fn_deg, "deg(pi)", "180"),
        f("rad", GrupoFuncion.TRIG, "rad(x)", R.string.fn_rad, "rad(180)", "3,141592653589793"),
        f("hypot", GrupoFuncion.TRIG, "hypot(x, y)", R.string.fn_hypot, "hypot(3, 4)", "5"),
        f("sinh", GrupoFuncion.HIPERB, "sinh(x)", R.string.fn_sinh, "sinh(0)", "0"),
        f("cosh", GrupoFuncion.HIPERB, "cosh(x)", R.string.fn_cosh, "cosh(0)", "1"),
        f("tanh", GrupoFuncion.HIPERB, "tanh(x)", R.string.fn_tanh, "tanh(0)", "0"),
        f("asinh", GrupoFuncion.HIPERB, "asinh(x)", R.string.fn_asinh, "asinh(0)", "0"),
        f("acosh", GrupoFuncion.HIPERB, "acosh(x)", R.string.fn_acosh, "acosh(1)", "0"),
        f("atanh", GrupoFuncion.HIPERB, "atanh(x)", R.string.fn_atanh, "atanh(0)", "0"),
        f("sqrt", GrupoFuncion.POT_LOG, "sqrt(x)", R.string.fn_sqrt, "sqrt(16)", "4"),
        f("cbrt", GrupoFuncion.POT_LOG, "cbrt(x)", R.string.fn_cbrt, "cbrt(-27)", "-3"),
        f("root", GrupoFuncion.POT_LOG, "root(x, n)", R.string.fn_root, "root(16, 4)", "2"),
        f("pow", GrupoFuncion.POT_LOG, "pow(x, y)", R.string.fn_pow, "pow(2, 10)", "1024"),
        f("exp", GrupoFuncion.POT_LOG, "exp(x)", R.string.fn_exp, "exp(0)", "1"),
        f("ln", GrupoFuncion.POT_LOG, "ln(x)", R.string.fn_ln, "ln(1)", "0"),
        f("log", GrupoFuncion.POT_LOG, "log(x) · log(x, b)", R.string.fn_log, "log(1000)", "3"),
        f("log2", GrupoFuncion.POT_LOG, "log2(x)", R.string.fn_log2, "log2(8)", "3"),
        f("abs", GrupoFuncion.POT_LOG, "abs(x)", R.string.fn_abs, "abs(-3)", "3"),
        f("sign", GrupoFuncion.POT_LOG, "sign(x)", R.string.fn_sign, "sign(-5)", "-1"),
        f("re", GrupoFuncion.COMPLEJOS, "re(z)", R.string.fn_re, "re(3 + 4i)", "3"),
        f("im", GrupoFuncion.COMPLEJOS, "im(z)", R.string.fn_im, "im(3 + 4i)", "4"),
        f("conj", GrupoFuncion.COMPLEJOS, "conj(z)", R.string.fn_conj, "conj(1 + 2i)", "1 − 2i"),
        f("arg", GrupoFuncion.COMPLEJOS, "arg(z)", R.string.fn_arg, "arg(i)", "1,5707963267948966"),
        f("floor", GrupoFuncion.ENTEROS, "floor(x)", R.string.fn_floor, "floor(2.7)", "2"),
        f("ceil", GrupoFuncion.ENTEROS, "ceil(x)", R.string.fn_ceil, "ceil(2.1)", "3"),
        f("round", GrupoFuncion.ENTEROS, "round(x)", R.string.fn_round, "round(2.5)", "3"),
        f("trunc", GrupoFuncion.ENTEROS, "trunc(x)", R.string.fn_trunc, "trunc(-2.7)", "-2"),
        f("mod", GrupoFuncion.ENTEROS, "mod(a, b)", R.string.fn_mod, "mod(-7, 3)", "2"),
        f("rem", GrupoFuncion.ENTEROS, "rem(a, b)", R.string.fn_rem, "rem(-7, 3)", "-1"),
        f("max", GrupoFuncion.ENTEROS, "max(a, b)", R.string.fn_max, "max(2, 7)", "7"),
        f("min", GrupoFuncion.ENTEROS, "min(a, b)", R.string.fn_min, "min(2, 7)", "2"),
        f("fact", GrupoFuncion.COMBIN, "fact(n) · n!", R.string.fn_fact, "fact(5)", "120"),
        f("nCr", GrupoFuncion.COMBIN, "nCr(n, k)", R.string.fn_ncr, "nCr(5, 2)", "10"),
        f("nPr", GrupoFuncion.COMBIN, "nPr(n, k)", R.string.fn_npr, "nPr(5, 2)", "20"),
        f("det", GrupoFuncion.MATRICES, "det(A)", R.string.fn_det, "det([[1, 2], [3, 4]])", "-2"),
        f("trace", GrupoFuncion.MATRICES, "trace(A)", R.string.fn_trace, "trace([[1, 2], [3, 4]])", "5"),
        f("rank", GrupoFuncion.MATRICES, "rank(A)", R.string.fn_rank, "rank([[1, 2], [2, 4]])", "1"),
        f("cond", GrupoFuncion.MATRICES, "cond(A) · cond(A, p)", R.string.fn_cond, "cond([[2, 0], [0, 1]])", "2"),
        f("matnorm", GrupoFuncion.MATRICES, "matnorm(A) · matnorm(A, p)", R.string.fn_matnorm, "matnorm([[3, 4]])", "5"),
        // fase 28D: funciones de matrices
        f("expm", GrupoFuncion.MATRICES, "expm(A)", R.string.fn_expm, "expm([[0, 1], [0, 0]])", "[[1, 1], [0, 1]]"),
        f("sqrtm", GrupoFuncion.MATRICES, "sqrtm(A)", R.string.fn_sqrtm, "sqrtm([[4, 0], [0, 9]])", "[[2, 0], [0, 3]]"),
        f("logm", GrupoFuncion.MATRICES, "logm(A)", R.string.fn_logm, "logm([[1, 1], [0, 1]])", "[[0, 1], [0, 0]]"),
        // fase 17B: un polinomio es el vector de sus coeficientes de mayor a menor grado
        f("roots", GrupoFuncion.POLINOMIOS, "roots(p)", R.string.fn_roots, "roots([1, -3, 2])", "[1, 2]"),
        f("polyval", GrupoFuncion.POLINOMIOS, "polyval(p, x)", R.string.fn_polyval, "polyval([1, -3, 2], 4)", "6"),
        f("polyder", GrupoFuncion.POLINOMIOS, "polyder(p)", R.string.fn_polyder, "polyder([1, -3, 2])", "[2, -3]"),
        f("polyint", GrupoFuncion.POLINOMIOS, "polyint(p)", R.string.fn_polyint, "polyint([3, 2])", "[1,5, 2, 0]"),
        f("polyadd", GrupoFuncion.POLINOMIOS, "polyadd(p, q)", R.string.fn_polyadd, "polyadd([1, 0, 0], [2, 1])", "[1, 2, 1]"),
        f("polymul", GrupoFuncion.POLINOMIOS, "polymul(p, q)", R.string.fn_polymul, "polymul([1, -1], [1, 1])", "[1, 0, -1]"),
        f("polydiv", GrupoFuncion.POLINOMIOS, "polydiv(p, q)", R.string.fn_polydiv, "polydiv([1, 0, -1], [1, 1])", "[1, -1]"),
        f("polyrem", GrupoFuncion.POLINOMIOS, "polyrem(p, q)", R.string.fn_polyrem, "polyrem([1, 0, 1], [1, -1])", "[2]"),
        // fase 17C: estadística (la varianza y la desviación son las MUESTRALES, con n − 1)
        f("mean", GrupoFuncion.ESTADISTICA, "mean(v) · mean(a, b, …)", R.string.fn_mean, "mean([2, 4, 9])", "5"),
        f("median", GrupoFuncion.ESTADISTICA, "median(v)", R.string.fn_median, "median([7, 1, 3, 5])", "4"),
        f("std", GrupoFuncion.ESTADISTICA, "std(v)", R.string.fn_std, "std([2, 4, 6])", "2"),
        f("var", GrupoFuncion.ESTADISTICA, "var(v)", R.string.fn_var, "var([2, 4, 6])", "4"),
        f("normcdf", GrupoFuncion.ESTADISTICA, "normcdf(x) · normcdf(x, μ, σ)", R.string.fn_normcdf, "normcdf(0)", "0,5"),
        f("norminv", GrupoFuncion.ESTADISTICA, "norminv(p) · norminv(p, μ, σ)", R.string.fn_norminv, "norminv(0.5, 10, 2)", "10"),
        f("normpdf", GrupoFuncion.ESTADISTICA, "normpdf(x) · normpdf(x, μ, σ)", R.string.fn_normpdf, "normpdf(0, 0, 0.5)", "0,7978845608028654"),
        f("tcdf", GrupoFuncion.ESTADISTICA, "tcdf(t, ν)", R.string.fn_tcdf, "tcdf(0, 5)", "0,5"),
        f("tinv", GrupoFuncion.ESTADISTICA, "tinv(p, ν)", R.string.fn_tinv, "tinv(0.5, 7)", "0"),
        f("chi2cdf", GrupoFuncion.ESTADISTICA, "chi2cdf(x, k)", R.string.fn_chi2cdf, "chi2cdf(0, 3)", "0"),
        f("binomcdf", GrupoFuncion.ESTADISTICA, "binomcdf(k, n, p)", R.string.fn_binomcdf, "binomcdf(1, 2, 0.5)", "0,75"),
        f("poisscdf", GrupoFuncion.ESTADISTICA, "poisscdf(k, λ)", R.string.fn_poisscdf, "poisscdf(0, 1)", "0,36787944117144233"),
        // fase 21K: distribuciones (pdf, cdf e inversa), con los parámetros en el orden del módulo Estadística
        f("unifpdf", GrupoFuncion.DISTRIBUCIONES, "unifpdf(x, a, b)", R.string.fn_unifpdf, "unifpdf(1, 0, 4)", "0,25"),
        f("unifcdf", GrupoFuncion.DISTRIBUCIONES, "unifcdf(x, a, b)", R.string.fn_unifcdf, "unifcdf(1, 0, 4)", "0,25"),
        f("unifinv", GrupoFuncion.DISTRIBUCIONES, "unifinv(p, a, b)", R.string.fn_unifinv, "unifinv(0.5, 0, 4)", "2"),
        f("exppdf", GrupoFuncion.DISTRIBUCIONES, "exppdf(x, λ)", R.string.fn_exppdf, "exppdf(0, 2)", "2"),
        f("expcdf", GrupoFuncion.DISTRIBUCIONES, "expcdf(x, λ)", R.string.fn_expcdf, "expcdf(0, 2)", "0"),
        f("expinv", GrupoFuncion.DISTRIBUCIONES, "expinv(p, λ)", R.string.fn_expinv, "expinv(0.5, 1)", "0,6931471805599453"),
        f("gammapdf", GrupoFuncion.DISTRIBUCIONES, "gammapdf(x, k, θ)", R.string.fn_gammapdf, "gammapdf(1, 1, 1)", "0,36787944117144233"),
        f("gammacdf", GrupoFuncion.DISTRIBUCIONES, "gammacdf(x, k, θ)", R.string.fn_gammacdf, "gammacdf(0, 2, 3)", "0"),
        f("gammainv", GrupoFuncion.DISTRIBUCIONES, "gammainv(p, k, θ)", R.string.fn_gammainv, "gammainv(0.5, 1, 2)", "1,3862943611198906"),
        f("betapdf", GrupoFuncion.DISTRIBUCIONES, "betapdf(x, α, β)", R.string.fn_betapdf, "betapdf(0.5, 1, 1)", "1"),
        f("betacdf", GrupoFuncion.DISTRIBUCIONES, "betacdf(x, α, β)", R.string.fn_betacdf, "betacdf(0.5, 1, 1)", "0,5"),
        f("betainv", GrupoFuncion.DISTRIBUCIONES, "betainv(p, α, β)", R.string.fn_betainv, "betainv(0.25, 1, 1)", "0,25"),
        f("fpdf", GrupoFuncion.DISTRIBUCIONES, "fpdf(x, d₁, d₂)", R.string.fn_fpdf, "fpdf(0, 2, 5)", "1"),
        f("fcdf", GrupoFuncion.DISTRIBUCIONES, "fcdf(x, d₁, d₂)", R.string.fn_fcdf, "fcdf(1, 1, 1)", "0,5"),
        f("finv", GrupoFuncion.DISTRIBUCIONES, "finv(p, d₁, d₂)", R.string.fn_finv, "finv(0.5, 1, 1)", "1"),
        f("lognpdf", GrupoFuncion.DISTRIBUCIONES, "lognpdf(x, μ, σ)", R.string.fn_lognpdf, "lognpdf(1, 0, 1)", "0,3989422804014327"),
        f("logncdf", GrupoFuncion.DISTRIBUCIONES, "logncdf(x, μ, σ)", R.string.fn_logncdf, "logncdf(1, 0, 1)", "0,5"),
        f("logninv", GrupoFuncion.DISTRIBUCIONES, "logninv(p, μ, σ)", R.string.fn_logninv, "logninv(0.5, 0, 1)", "1"),
        f("weibullpdf", GrupoFuncion.DISTRIBUCIONES, "weibullpdf(x, k, λ)", R.string.fn_weibullpdf, "weibullpdf(0, 1, 2)", "0,5"),
        f("weibullcdf", GrupoFuncion.DISTRIBUCIONES, "weibullcdf(x, k, λ)", R.string.fn_weibullcdf, "weibullcdf(0, 3, 2)", "0"),
        f("weibullinv", GrupoFuncion.DISTRIBUCIONES, "weibullinv(p, k, λ)", R.string.fn_weibullinv, "weibullinv(0.5, 1, 1)", "0,6931471805599453"),
        f("geopdf", GrupoFuncion.DISTRIBUCIONES, "geopdf(k, p)", R.string.fn_geopdf, "geopdf(0, 0.3)", "0,3"),
        f("geocdf", GrupoFuncion.DISTRIBUCIONES, "geocdf(k, p)", R.string.fn_geocdf, "geocdf(-1, 0.3)", "0"),
        f("geoinv", GrupoFuncion.DISTRIBUCIONES, "geoinv(q, p)", R.string.fn_geoinv, "geoinv(0.5, 0.5)", "0"),
        f("hygepdf", GrupoFuncion.DISTRIBUCIONES, "hygepdf(k, N, K, n)", R.string.fn_hygepdf, "hygepdf(1, 2, 1, 1)", "0,5"),
        f("hygecdf", GrupoFuncion.DISTRIBUCIONES, "hygecdf(k, N, K, n)", R.string.fn_hygecdf, "hygecdf(0, 2, 1, 1)", "0,5"),
        f("hygeinv", GrupoFuncion.DISTRIBUCIONES, "hygeinv(q, N, K, n)", R.string.fn_hygeinv, "hygeinv(0.5, 2, 1, 1)", "0"),
        f("nbinpdf", GrupoFuncion.DISTRIBUCIONES, "nbinpdf(k, r, p)", R.string.fn_nbinpdf, "nbinpdf(0, 1, 0.5)", "0,5"),
        f("nbincdf", GrupoFuncion.DISTRIBUCIONES, "nbincdf(k, r, p)", R.string.fn_nbincdf, "nbincdf(0, 1, 0.5)", "0,5"),
        f("nbininv", GrupoFuncion.DISTRIBUCIONES, "nbininv(q, r, p)", R.string.fn_nbininv, "nbininv(0.5, 1, 0.5)", "0"),
        f("tpdf", GrupoFuncion.DISTRIBUCIONES, "tpdf(t, ν)", R.string.fn_tpdf, "tpdf(0, 1)", "0,3183098861837907"),
        f("chi2pdf", GrupoFuncion.DISTRIBUCIONES, "chi2pdf(x, k)", R.string.fn_chi2pdf, "chi2pdf(0, 2)", "0,5"),
        f("chi2inv", GrupoFuncion.DISTRIBUCIONES, "chi2inv(p, k)", R.string.fn_chi2inv, "chi2inv(0.9, 2)", "4,605170185988092"),
        f("binompdf", GrupoFuncion.DISTRIBUCIONES, "binompdf(k, n, p)", R.string.fn_binompdf, "binompdf(1, 2, 0.5)", "0,5"),
        f("binominv", GrupoFuncion.DISTRIBUCIONES, "binominv(q, n, p)", R.string.fn_binominv, "binominv(0.5, 2, 0.5)", "1"),
        f("poisspdf", GrupoFuncion.DISTRIBUCIONES, "poisspdf(k, λ)", R.string.fn_poisspdf, "poisspdf(0, 1)", "0,36787944117144233"),
        f("poissinv", GrupoFuncion.DISTRIBUCIONES, "poissinv(q, λ)", R.string.fn_poissinv, "poissinv(0.5, 1)", "1"),
        // fase 17D: el 2.º argumento es el nombre del índice
        f("sum", GrupoFuncion.SERIES, "sum(expr, k, desde, hasta)", R.string.fn_sum, "sum(k^2, k, 1, 10)", "385"),
        f("prod", GrupoFuncion.SERIES, "prod(expr, k, desde, hasta)", R.string.fn_prod, "prod(k, k, 1, 5)", "120"),
        // fase 19A: métodos numéricos; el 2.º argumento es el nombre de la variable
        f("solve", GrupoFuncion.METODOS, "solve(expr, x, a, b) · solve(expr, x, x0)", R.string.fn_solve, "solve(x^3-2x-5, x, 2, 3)", "2,0945514815423265"),
        f("integral", GrupoFuncion.METODOS, "integral(expr, x, a, b)", R.string.fn_integral, "integral(1/(1+x^2), x, -inf, inf)", "3,141592653589793"),
        f("deriv", GrupoFuncion.METODOS, "deriv(expr, x, x0) · deriv(expr, x, x0, n)", R.string.fn_deriv, "deriv(sin(x), x, 0)", "1"),
        // fase 19L: la transformada de Laplace y su inversa; el 2.º argumento es el nombre de la variable
        f("laplace", GrupoFuncion.METODOS, "laplace(f, t, s)", R.string.fn_laplace, "laplace(exp(-t), t, 1)", "0,5"),
        f("ilaplace", GrupoFuncion.METODOS, "ilaplace(F, s, t)", R.string.fn_ilaplace, "ilaplace(1/(s+1), s, 1)", "0,36787944117159377"),
        // fase 21A: lógica y funciones a trozos (verdadero = 1, falso = 0)
        f("if", GrupoFuncion.LOGICA, "if(c, a, b)", R.string.fn_if, "if(2 > 1, 10, 20)", "10"),
        f("piecewise", GrupoFuncion.LOGICA, "piecewise(c1, v1, c2, v2, …, otro)", R.string.fn_piecewise, "x = -3; piecewise(x < 0, -x, x^2)", "3"),
        f("heaviside", GrupoFuncion.LOGICA, "heaviside(x) · heaviside(x, h0)", R.string.fn_heaviside, "heaviside(0)", "0,5"),
        f("ind", GrupoFuncion.LOGICA, "ind(c)", R.string.fn_ind, "ind(3 > 2)", "1"),
        f("isclose", GrupoFuncion.LOGICA, "isclose(a, b) · isclose(a, b, rtol, atol)", R.string.fn_isclose, "isclose(0.1 + 0.2, 0.3)", "1"),
        // fase 21C: teoría de números (enteros exactos hasta 2⁶³ − 1)
        f("gcd", GrupoFuncion.TEORIA, "gcd(a, b, …)", R.string.fn_gcd, "gcd(12, 18)", "6"),
        f("lcm", GrupoFuncion.TEORIA, "lcm(a, b, …)", R.string.fn_lcm, "lcm(12, 18)", "36"),
        f("egcd", GrupoFuncion.TEORIA, "egcd(a, b)", R.string.fn_egcd, "egcd(240, 46)", "[2, -9, 47]"),
        f("isprime", GrupoFuncion.TEORIA, "isprime(n)", R.string.fn_isprime, "isprime(2^61 - 1)", "1"),
        f("nextprime", GrupoFuncion.TEORIA, "nextprime(n)", R.string.fn_nextprime, "nextprime(100)", "101"),
        f("factor", GrupoFuncion.TEORIA, "factor(n)", R.string.fn_factor, "factor(360)", "[[2, 3], [3, 2], [5, 1]]"),
        f("divisors", GrupoFuncion.TEORIA, "divisors(n)", R.string.fn_divisors, "divisors(12)", "[1, 2, 3, 4, 6, 12]"),
        f("totient", GrupoFuncion.TEORIA, "totient(n)", R.string.fn_totient, "totient(36)", "12"),
        f("modpow", GrupoFuncion.TEORIA, "modpow(a, e, m)", R.string.fn_modpow, "modpow(2, 10, 1000)", "24"),
        f("modinv", GrupoFuncion.TEORIA, "modinv(a, m)", R.string.fn_modinv, "modinv(3, 11)", "4"),
        f("crt", GrupoFuncion.TEORIA, "crt([r1, r2, …], [m1, m2, …])", R.string.fn_crt, "crt([2, 3, 2], [3, 5, 7])", "23"),
        f("cf", GrupoFuncion.TEORIA, "cf(x) · cf(x, n)", R.string.fn_cf, "cf(pi, 5)", "[3, 7, 15, 1, 292]"),
        f("rat", GrupoFuncion.TEORIA, "rat(x) · rat(x, N)", R.string.fn_rat, "rat(0.1 + 0.2)", "0,3"),
        f("band", GrupoFuncion.BITS, "band(a, b)", R.string.fn_band, "band(12, 10)", "8"),
        f("bor", GrupoFuncion.BITS, "bor(a, b)", R.string.fn_bor, "bor(12, 10)", "14"),
        f("bxor", GrupoFuncion.BITS, "bxor(a, b)", R.string.fn_bxor, "bxor(12, 10)", "6"),
        f("shl", GrupoFuncion.BITS, "shl(a, k)", R.string.fn_shl, "shl(1, 10)", "1024"),
        f("shr", GrupoFuncion.BITS, "shr(a, k)", R.string.fn_shr, "shr(1024, 3)", "128"),
        // fase 21D: coma flotante
        f("ulp", GrupoFuncion.COMA_FLOTANTE, "ulp(x)", R.string.fn_ulp, "ulp(1)", "2,220446049250313E-16"),
        f("nextup", GrupoFuncion.COMA_FLOTANTE, "nextup(x)", R.string.fn_nextup, "nextup(1)", "1,0000000000000002"),
        f("nextdown", GrupoFuncion.COMA_FLOTANTE, "nextdown(x)", R.string.fn_nextdown, "nextdown(1)", "0,9999999999999999"),
        operador("<", "a < b", R.string.fn_op_menor, "3 < 4", "1"),
        operador("<=", "a <= b · a ≤ b", R.string.fn_op_menor_igual, "4 <= 4", "1"),
        operador(">", "a > b", R.string.fn_op_mayor, "3 > 4", "0"),
        operador(">=", "a >= b · a ≥ b", R.string.fn_op_mayor_igual, "3 >= 4", "0"),
        operador("==", "a == b", R.string.fn_op_igual, "0.1 + 0.2 == 0.3", "0"),
        operador("!=", "a != b · a ≠ b", R.string.fn_op_distinto, "5 != 120", "1"),
        operador("and", "c1 and c2", R.string.fn_op_and, "1 < 2 and 3 < 4", "1"),
        operador("or", "c1 or c2", R.string.fn_op_or, "1 > 2 or 3 < 4", "1"),
        FuncionLenguaje("not", GrupoFuncion.LOGICA, "not c", R.string.fn_op_not, "not 1 > 2", "1", insertar = "not "),
        // fase 19E: vectores y datos
        f("dot", GrupoFuncion.VECTORES, "dot(u, v)", R.string.fn_dot, "dot([1, 2, 3], [4, 5, 6])", "32"),
        f("cross", GrupoFuncion.VECTORES, "cross(u, v)", R.string.fn_cross, "cross([1, 0, 0], [0, 1, 0])", "[0, 0, 1]"),
        f("norm", GrupoFuncion.VECTORES, "norm(v) · norm(v, p)", R.string.fn_norm, "norm([3, -4])", "5"),
        f("angle", GrupoFuncion.VECTORES, "angle(u, v)", R.string.fn_angle, "angle([1, 0], [1, 1])", "0,7853981633974483"),
        f("proj", GrupoFuncion.VECTORES, "proj(u, v)", R.string.fn_proj, "proj([2, 3], [5, 0])", "[2, 0]"),
        f("linspace", GrupoFuncion.VECTORES, "linspace(a, b, n)", R.string.fn_linspace, "linspace(0, 1, 5)", "[0, 0,25, 0,5, 0,75, 1]"),
        f("cumsum", GrupoFuncion.VECTORES, "cumsum(v)", R.string.fn_cumsum, "cumsum([1, 2, 3, 4])", "[1, 3, 6, 10]"),
        f("diff", GrupoFuncion.VECTORES, "diff(v)", R.string.fn_diff, "diff([1, 4, 9, 16])", "[3, 5, 7]"),
        f("trapz", GrupoFuncion.VECTORES, "trapz(y) · trapz(x, y)", R.string.fn_trapz, "trapz([0, 1, 2], [0, 1, 4])", "3"),
        // fase 25A: rangos y operaciones con cada elemento
        f("range", GrupoFuncion.VECTORES, "a:b · a:h:b · range(a, b, h)", R.string.fn_range, "0:0.1:0.3", "[0, 0,1, 0,2, 0,3]"),
        f("map", GrupoFuncion.VECTORES, "map(expr, k, v)", R.string.fn_map, "map(k^2, k, 1:4)", "[1, 4, 9, 16]"),
        f("filter", GrupoFuncion.VECTORES, "filter(cond, k, v)", R.string.fn_filter, "filter(k > 2, k, 1:5)", "[3, 4, 5]"),
        // fase 19F: números aleatorios (los ejemplos fijan la semilla: dan siempre lo mismo)
        f("rand", GrupoFuncion.ALEATORIOS, "rand() · rand(n)", R.string.fn_rand, "seed(7); rand()", "0,3898297483912715"),
        f("randn", GrupoFuncion.ALEATORIOS, "randn() · randn(μ, σ)", R.string.fn_randn, "seed(7); randn(10, 2)", "9,916516953237096"),
        f("randi", GrupoFuncion.ALEATORIOS, "randi(a, b)", R.string.fn_randi, "seed(7); randi(1, 6)", "2"),
        f("seed", GrupoFuncion.ALEATORIOS, "seed(k)", R.string.fn_seed, "seed(42)", "42"),
        // fase 19G: incertidumbres (Monte Carlo con semilla interna fija: da siempre lo mismo)
        f("mc", GrupoFuncion.INCERTIDUMBRE, "mc(expr) · mc(expr, n)", R.string.fn_mc, "x = 2±0.1; mc(x^2)", "4,00 ± 0,40"),
        // fase 19D: funciones especiales (reales; el orden de las de Bessel es un entero)
        f("gamma", GrupoFuncion.ESPECIALES, "gamma(x)", R.string.fn_gamma, "gamma(5)", "24"),
        f("lgamma", GrupoFuncion.ESPECIALES, "lgamma(x)", R.string.fn_lgamma, "lgamma(100)", "359,1342053695754"),
        f("beta", GrupoFuncion.ESPECIALES, "beta(a, b)", R.string.fn_beta, "beta(2, 3)", "0,08333333333333333"),
        f("erf", GrupoFuncion.ESPECIALES, "erf(x)", R.string.fn_erf, "erf(1)", "0,842700792949715"),
        f("erfc", GrupoFuncion.ESPECIALES, "erfc(x)", R.string.fn_erfc, "erfc(3)", "2,2090496998585448E-5"),
        f("erfinv", GrupoFuncion.ESPECIALES, "erfinv(y)", R.string.fn_erfinv, "erfinv(0.5)", "0,4769362762044698"),
        f("besselj", GrupoFuncion.ESPECIALES, "besselj(n, x)", R.string.fn_besselj, "besselj(1, 1)", "0,4400505857449335"),
        f("bessely", GrupoFuncion.ESPECIALES, "bessely(n, x)", R.string.fn_bessely, "bessely(0, 1)", "0,08825696421567697"),
        f("besseli", GrupoFuncion.ESPECIALES, "besseli(n, x)", R.string.fn_besseli, "besseli(0, 1)", "1,2660658777520082"),
        f("besselk", GrupoFuncion.ESPECIALES, "besselk(n, x)", R.string.fn_besselk, "besselk(0, 1)", "0,42102443824070834"),
        f("zeta", GrupoFuncion.ESPECIALES, "zeta(s)", R.string.fn_zeta, "zeta(2)", "1,6449340668482264"),
        f("lambertw", GrupoFuncion.ESPECIALES, "lambertw(x) · lambertw(x, -1)", R.string.fn_lambertw, "lambertw(1)", "0,5671432904097838"),
        f("ellipk", GrupoFuncion.ESPECIALES, "ellipk(m)", R.string.fn_ellipk, "ellipk(0.5)", "1,8540746773013717"),
        f("ellipe", GrupoFuncion.ESPECIALES, "ellipe(m)", R.string.fn_ellipe, "ellipe(0.5)", "1,3506438810476753"),
        // fase 28A: más especiales y los polinomios ortogonales (el grado primero)
        f("fresnelc", GrupoFuncion.ESPECIALES, "fresnelc(x)", R.string.fn_fresnelc, "fresnelc(1)", "0,7798934003768226"),
        f("fresnels", GrupoFuncion.ESPECIALES, "fresnels(x)", R.string.fn_fresnels, "fresnels(1)", "0,43825914739035476"),
        f("airyai", GrupoFuncion.ESPECIALES, "airyai(x)", R.string.fn_airyai, "airyai(1)", "0,1352924163128814"),
        f("airybi", GrupoFuncion.ESPECIALES, "airybi(x)", R.string.fn_airybi, "airybi(1)", "1,2074235949528715"),
        f("ei", GrupoFuncion.ESPECIALES, "ei(x)", R.string.fn_ei, "ei(1)", "1,895117816355937"),
        f("expint", GrupoFuncion.ESPECIALES, "expint(x)", R.string.fn_expint, "expint(1)", "0,2193839343955202"),
        f("sinint", GrupoFuncion.ESPECIALES, "sinint(x)", R.string.fn_sinint, "sinint(1)", "0,946083070367183"),
        f("cosint", GrupoFuncion.ESPECIALES, "cosint(x)", R.string.fn_cosint, "cosint(1)", "0,33740392290096816"),
        f("digamma", GrupoFuncion.ESPECIALES, "digamma(x)", R.string.fn_digamma, "digamma(0.5)", "-1,9635100260214235"),
        f("legendre", GrupoFuncion.ESPECIALES, "legendre(n, x)", R.string.fn_legendre, "legendre(2, 0.5)", "-0,125"),
        f("chebyshevt", GrupoFuncion.ESPECIALES, "chebyshevt(n, x)", R.string.fn_chebyshevt, "chebyshevt(3, 0.5)", "-1"),
        f("chebyshevu", GrupoFuncion.ESPECIALES, "chebyshevu(n, x)", R.string.fn_chebyshevu, "chebyshevu(2, 2)", "15"),
        f("hermite", GrupoFuncion.ESPECIALES, "hermite(n, x)", R.string.fn_hermite, "hermite(3, 2)", "40"),
        f("laguerre", GrupoFuncion.ESPECIALES, "laguerre(n, x)", R.string.fn_laguerre, "laguerre(2, 1)", "-0,5"),
        FuncionLenguaje("pi", GrupoFuncion.CONSTANTES, "pi · π", R.string.fn_pi, "pi", "3,141592653589793", insertar = "π"),
        FuncionLenguaje("e", GrupoFuncion.CONSTANTES, "e", R.string.fn_e, "e", "2,718281828459045", insertar = "e"),
        FuncionLenguaje("i", GrupoFuncion.CONSTANTES, "i", R.string.fn_i, "i^2", "-1", insertar = "i"),
        // fase 17H: magnitudes con unidad y constantes físicas (CODATA 2022)
        FuncionLenguaje("{}", GrupoFuncion.FISICA, "x{unidad}", R.string.fn_unidad, "3{km/h} → {m/s}", "0,8333333333333334 m/s", insertar = "{"),
        FuncionLenguaje("→", GrupoFuncion.FISICA, "x → {unidad} · x en {unidad}", R.string.fn_convertir, "25{°C} → {°F}", "77 °F", insertar = "→{"),
        FuncionLenguaje("_c", GrupoFuncion.FISICA, "_c  (c)", R.string.fn_k_c, "_c", "299792458 m/s", insertar = "_c"),
        FuncionLenguaje("_h", GrupoFuncion.FISICA, "_h  (h)", R.string.fn_k_h, "_h", "6,62607015E-34 J·s", insertar = "_h"),
        FuncionLenguaje("_hbar", GrupoFuncion.FISICA, "_hbar  (ħ)", R.string.fn_k_hbar, "_hbar", "1,0545718176461565E-34 J·s", insertar = "_hbar"),
        FuncionLenguaje("_e", GrupoFuncion.FISICA, "_e  (e)", R.string.fn_k_e, "_e", "1,602176634E-19 C", insertar = "_e"),
        FuncionLenguaje("_kB", GrupoFuncion.FISICA, "_kB  (k_B)", R.string.fn_k_kb, "_kB", "1,380649E-23 J/K", insertar = "_kB"),
        FuncionLenguaje("_NA", GrupoFuncion.FISICA, "_NA  (N_A)", R.string.fn_k_na, "_NA", "6,02214076E23 1/mol", insertar = "_NA"),
        FuncionLenguaje("_R", GrupoFuncion.FISICA, "_R  (R)", R.string.fn_k_r, "_R", "8,31446261815324 J/(mol·K)", insertar = "_R"),
        FuncionLenguaje("_F", GrupoFuncion.FISICA, "_F  (F)", R.string.fn_k_f, "_F", "96485,33212331001 C/mol", insertar = "_F"),
        FuncionLenguaje("_sigma", GrupoFuncion.FISICA, "_sigma  (σ)", R.string.fn_k_sigma, "_sigma", "5,670374419E-8 W/(m²·K⁴)", insertar = "_sigma"),
        FuncionLenguaje("_g0", GrupoFuncion.FISICA, "_g0  (g₀)", R.string.fn_k_g0, "_g0", "9,80665 m/s²", insertar = "_g0"),
        FuncionLenguaje("_G", GrupoFuncion.FISICA, "_G  (G)", R.string.fn_k_g, "_G", "6,6743E-11 m³/(kg·s²)", insertar = "_G"),
        FuncionLenguaje("_me", GrupoFuncion.FISICA, "_me  (mₑ)", R.string.fn_k_me, "_me", "9,1093837139E-31 kg", insertar = "_me"),
        FuncionLenguaje("_mp", GrupoFuncion.FISICA, "_mp  (mₚ)", R.string.fn_k_mp, "_mp", "1,67262192595E-27 kg", insertar = "_mp"),
        FuncionLenguaje("_u", GrupoFuncion.FISICA, "_u  (u)", R.string.fn_k_u, "_u", "1,66053906892E-27 kg", insertar = "_u"),
        FuncionLenguaje("_eps0", GrupoFuncion.FISICA, "_eps0  (ε₀)", R.string.fn_k_eps0, "_eps0", "8,8541878188E-12 F/m", insertar = "_eps0"),
        FuncionLenguaje("_mu0", GrupoFuncion.FISICA, "_mu0  (μ₀)", R.string.fn_k_mu0, "_mu0", "1,25663706127E-6 N/A²", insertar = "_mu0"),
        FuncionLenguaje("_alpha", GrupoFuncion.FISICA, "_alpha  (α)", R.string.fn_k_alpha, "_alpha", "0,0072973525643", insertar = "_alpha"),
        FuncionLenguaje("_a0", GrupoFuncion.FISICA, "_a0  (a₀)", R.string.fn_k_a0, "_a0", "5,29177210544E-11 m", insertar = "_a0"),
    )

    /** Las de un grupo, en orden. */
    fun de(grupo: GrupoFuncion): List<FuncionLenguaje> = TODAS.filter { it.grupo == grupo }

    /** Fase 20C: el buscador de «Todas f(x)»: por nombre, firma, descripción y grupo ([texto] da el texto de un recurso), y del [grupo] elegido si lo hay. */
    fun buscar(consulta: String, texto: (Int) -> String, grupo: GrupoFuncion? = null): List<FuncionLenguaje> =
        TODAS.filter { f -> (grupo == null || f.grupo == grupo) && Buscador.coincide(consulta, f.nombre, f.firma, texto(f.descripcion), texto(f.grupo.nombre)) }
}
