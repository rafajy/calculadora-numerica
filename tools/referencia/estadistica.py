"""Referencias de la fase 17C (estadística y probabilidad) con mpmath a 50 dígitos.

Genera core/src/testFixtures/kotlin/es/rafael/calcnumerica/core/testutil/ReferenciasEstadistica.kt:
- gamma incompleta regularizada P(a, x);
- normal estándar: función de distribución (también colas de 1e-300) y cuantiles;
- χ²: función de distribución y cuantiles;
- binomial y Poisson: probabilidades y distribución acumulada;
- descriptiva de un conjunto fijo de datos (media, varianza muestral, mediana y cuartiles de tipo 7);
- intervalo t de la media, intervalo de Wilson, t de una muestra, t de Welch y χ² de bondad del ajuste.

Uso: tools/referencia/.venv/bin/python tools/referencia/estadistica.py
"""
from mpmath import mp, mpf, gammainc, erfc, sqrt, findroot, binomial, exp, log, factorial, betainc, nsum, inf
import os

mp.dps = 50


def num(v):
    s = mp.nstr(mpf(v), 30, min_fixed=-mp.inf, max_fixed=mp.inf) if False else mp.nstr(mpf(v), 30)
    if 'e' not in s and '.' not in s:
        s += '.0'
    return s


def arr(v):
    return 'doubleArrayOf(' + ', '.join(num(x) for x in v) + ')'


def P(a, x):
    return gammainc(mpf(a), 0, mpf(x), regularized=True)


def Phi(x):
    return erfc(-mpf(x) / sqrt(2)) / 2


def Phi_inv(p):
    """Bisección sobre log Φ (monótona); para p > 1/2, por simetría."""
    p = mpf(p)
    if p > mpf(1) / 2:
        return -Phi_inv(1 - p)
    lo, hi = mpf(-45), mpf(0)
    lp = log(p)
    for _ in range(600):
        mid = (lo + hi) / 2
        if log(Phi(mid)) < lp:
            lo = mid
        else:
            hi = mid
    return (lo + hi) / 2


def chi2_cdf(x, k):
    return P(mpf(k) / 2, mpf(x) / 2)


def chi2_inv(p, k):
    p = mpf(p)
    lo, hi = mpf(0), mpf(1)
    while chi2_cdf(hi, k) < p:
        hi *= 2
    for _ in range(400):
        mid = (lo + hi) / 2
        if chi2_cdf(mid, k) < p:
            lo = mid
        else:
            hi = mid
    return (lo + hi) / 2


def binom_pmf(k, n, p):
    return binomial(n, k) * mpf(p) ** k * (1 - mpf(p)) ** (n - k)


def binom_cdf(k, n, p):
    return sum(binom_pmf(j, n, p) for j in range(0, k + 1))


def pois_pmf(k, lam):
    lam = mpf(lam)
    return exp(-lam) * lam ** k / factorial(k)


def pois_cdf(k, lam):
    return sum(pois_pmf(j, lam) for j in range(0, k + 1))


def t_cdf(t, nu):
    t = mpf(t); nu = mpf(nu)
    x = nu / (nu + t * t)
    cola = betainc(nu / 2, mpf(1) / 2, 0, x, regularized=True) / 2
    return 1 - cola if t > 0 else cola


def t_inv(p, nu):
    p = mpf(p)
    lo, hi = mpf(-1e6), mpf(1e6)
    for _ in range(500):
        mid = (lo + hi) / 2
        if t_cdf(mid, nu) < p:
            lo = mid
        else:
            hi = mid
    return (lo + hi) / 2


salida = ['package es.rafael.calcnumerica.core.testutil', '',
          '/** Generado por tools/referencia/estadistica.py (mpmath 50 dígitos): NO editar a mano. */',
          'object ReferenciasEstadistica {']

# gamma incompleta regularizada
pares = [(0.5, 0.1), (0.5, 2.0), (1.0, 1.0), (2.5, 0.5), (2.5, 7.0), (10.0, 3.0), (10.0, 10.0), (10.0, 25.0), (50.0, 40.0), (100.0, 120.0), (0.1, 1e-5), (3.0, 1e-3)]
salida.append('    /** (a, x, P(a, x)): gamma incompleta regularizada inferior. */')
salida.append('    val GAMMA_P: List<Triple<Double, Double, Double>> = listOf(')
for a, x in pares:
    salida.append(f'        Triple({num(a)}, {num(x)}, {num(P(a, x))}),')
salida.append('    )\n')

# normal
xs = [-38.0, -20.0, -10.0, -5.0, -3.0, -1.96, -1.0, -0.5, -1e-8, 0.0, 0.3, 1.0, 1.6448536269514722, 2.5, 4.0, 8.0]
salida.append('    /** (x, Φ(x)): normal estándar, con colas pequeñísimas. */')
salida.append('    val NORMAL_CDF: List<Pair<Double, Double>> = listOf(')
for x in xs:
    salida.append(f'        Pair({num(x)}, {num(Phi(x))}),')
salida.append('    )\n')
ps = [1e-300, 1e-100, 1e-15, 1e-6, 0.001, 0.025, 0.1, 0.3, 0.5, 0.7, 0.9, 0.975, 0.999, 1 - 1e-9, 0.9999999999999]
salida.append('    /** (p, Φ⁻¹(p)): cuantiles de la normal estándar. */')
salida.append('    val NORMAL_CUANTIL: List<Pair<Double, Double>> = listOf(')
for p in ps:
    pp = mpf(p)
    salida.append(f'        Pair({num(pp)}, {num(Phi_inv(pp))}),')
salida.append('    )\n')

# chi-cuadrado
casos = [(0.5, 1), (3.84, 1), (1.0, 2), (5.0, 3), (11.07, 5), (20.0, 10), (0.01, 4), (150.0, 100), (60.0, 30)]
salida.append('    /** (x, k, F(x)): χ² con k grados de libertad. */')
salida.append('    val CHI2_CDF: List<Triple<Double, Double, Double>> = listOf(')
for x, k in casos:
    salida.append(f'        Triple({num(x)}, {num(k)}, {num(chi2_cdf(x, k))}),')
salida.append('    )\n')
cuant = [(0.95, 1), (0.95, 5), (0.05, 10), (0.99, 2), (0.5, 30), (0.999, 100), (0.001, 3)]
salida.append('    /** (p, k, x_p): cuantiles de la χ². */')
salida.append('    val CHI2_CUANTIL: List<Triple<Double, Double, Double>> = listOf(')
for p, k in cuant:
    salida.append(f'        Triple({num(p)}, {num(k)}, {num(chi2_inv(mpf(p), k))}),')
salida.append('    )\n')

# binomial y Poisson
bin_casos = [(0, 10, 0.3), (3, 10, 0.3), (10, 10, 0.3), (50, 100, 0.5), (5, 1000, 0.01), (2, 5, 0.9)]
salida.append('    /** (k, n, p, P(X = k), P(X ≤ k)): binomial. */')
salida.append('    val BINOMIAL: List<DoubleArray> = listOf(')
for k, n, p in bin_casos:
    salida.append(f'        {arr([k, n, p, binom_pmf(k, n, mpf(p)), binom_cdf(k, n, mpf(p))])},')
salida.append('    )\n')
poi_casos = [(0, 1.0), (2, 3.0), (10, 4.0), (100, 100.0), (0, 30.0), (7, 0.5)]
salida.append('    /** (k, λ, P(X = k), P(X ≤ k)): Poisson. */')
salida.append('    val POISSON: List<DoubleArray> = listOf(')
for k, lam in poi_casos:
    salida.append(f'        {arr([k, lam, pois_pmf(k, lam), pois_cdf(k, lam)])},')
salida.append('    )\n')

# descriptiva
datos = [2.5, 3.1, 4.7, 1.8, 3.3, 5.2, 2.9, 4.1, 3.8, 6.0, 2.2, 3.6]
d = [mpf(str(v)) for v in datos]
n = len(d)
media = sum(d) / n
var = sum((v - media) ** 2 for v in d) / (n - 1)
orden = sorted(d)


def tipo7(q):
    h = (n - 1) * mpf(q)
    lo = int(h)
    return orden[lo] + (h - lo) * (orden[min(lo + 1, n - 1)] - orden[lo])


salida.append('    /** Un conjunto de datos y su descriptiva exacta (cuartiles de tipo 7, los de R y de Excel CUARTIL.INC). */')
salida.append(f'    val DATOS = {arr(datos)}')
salida.append(f'    const val DATOS_MEDIA = {num(media)}')
salida.append(f'    const val DATOS_VARIANZA = {num(var)}')
salida.append(f'    const val DATOS_MEDIANA = {num(tipo7(0.5))}')
salida.append(f'    const val DATOS_Q1 = {num(tipo7(0.25))}')
salida.append(f'    const val DATOS_Q3 = {num(tipo7(0.75))}\n')

# inferencia
s = sqrt(var)
tq = t_inv(mpf('0.975'), n - 1)
salida.append('    /** Intervalo t al 95 % de la media de DATOS. */')
salida.append(f'    const val IC_MEDIA_INF = {num(media - tq * s / sqrt(n))}')
salida.append(f'    const val IC_MEDIA_SUP = {num(media + tq * s / sqrt(n))}')
# t de una muestra contra mu0 = 3
mu0 = mpf(3)
t1 = (media - mu0) / (s / sqrt(n))
p1 = 2 * (1 - t_cdf(abs(t1), n - 1))
salida.append(f'    const val T1_ESTADISTICO = {num(t1)}')
salida.append(f'    const val T1_P = {num(p1)}\n')
# Welch
otros = [4.1, 5.0, 3.9, 6.2, 5.5, 4.8, 5.9, 4.4]
o = [mpf(str(v)) for v in otros]
m2 = len(o)
media2 = sum(o) / m2
var2 = sum((v - media2) ** 2 for v in o) / (m2 - 1)
se = sqrt(var / n + var2 / m2)
tw = (media - media2) / se
gl = (var / n + var2 / m2) ** 2 / ((var / n) ** 2 / (n - 1) + (var2 / m2) ** 2 / (m2 - 1))
pw = 2 * (1 - t_cdf(abs(tw), gl))
salida.append('    /** t de Welch entre DATOS y OTROS. */')
salida.append(f'    val OTROS = {arr(otros)}')
salida.append(f'    const val WELCH_T = {num(tw)}')
salida.append(f'    const val WELCH_GL = {num(gl)}')
salida.append(f'    const val WELCH_P = {num(pw)}\n')
# Wilson: 37 éxitos de 50 al 95 %
k, nn = 37, 50
z = Phi_inv(mpf('0.975'))
ph = mpf(k) / nn
centro = (ph + z * z / (2 * nn)) / (1 + z * z / nn)
radio = z * sqrt(ph * (1 - ph) / nn + z * z / (4 * nn * nn)) / (1 + z * z / nn)
salida.append('    /** Intervalo de Wilson al 95 % para 37 éxitos de 50. */')
salida.append(f'    const val WILSON_INF = {num(centro - radio)}')
salida.append(f'    const val WILSON_SUP = {num(centro + radio)}\n')
# chi-cuadrado de bondad: un dado tirado 120 veces
obs = [25, 17, 15, 23, 24, 16]
esp = [20] * 6
chi = sum((mpf(a) - b) ** 2 / b for a, b in zip(obs, esp))
pchi = 1 - chi2_cdf(chi, 5)
salida.append('    /** χ² de bondad: un dado tirado 120 veces contra el reparto uniforme. */')
salida.append(f'    val DADO = {arr(obs)}')
salida.append(f'    const val DADO_CHI2 = {num(chi)}')
salida.append(f'    const val DADO_P = {num(pchi)}')
salida.append('}')

destino = os.path.join(os.path.dirname(__file__), '../../core/src/testFixtures/kotlin/es/rafael/calcnumerica/core/testutil/ReferenciasEstadistica.kt')
with open(destino, 'w') as f:
    f.write('\n'.join(salida) + '\n')
print('Φ⁻¹(0,975) =', mp.nstr(z, 15), ' welch gl =', mp.nstr(gl, 10), ' p =', mp.nstr(pw, 10), ' chi2 dado =', mp.nstr(chi, 10), mp.nstr(pchi, 10))
