"""Referencias de la fase 19D (funciones especiales) con mpmath a 60 dígitos (y comprobadas a 90).

Genera core/src/testFixtures/kotlin/es/rafael/calcnumerica/core/testutil/ReferenciasEspeciales.kt.
Cada fila es doubleArrayOf(argumentos…, valor, escala):
- escala = 0: se exige error RELATIVO (≤ 1e-14 en las pruebas);
- escala > 0: el punto está cerca de un cero de la función (o es mal condicionado, como W cerca de −1/e) y se exige error ABSOLUTO frente a
  esa escala (la envolvente √(J² + Y²) en las de Bessel, que es el tamaño de la función alrededor del cero).

Los argumentos son los double exactos (mpf(float) no redondea), escritos con 30 cifras: Kotlin los vuelve a leer como el mismo double.

Uso: tools/referencia/.venv/bin/python tools/referencia/especiales.py
"""
from mpmath import mp, mpf, gamma, loggamma, beta, erf, erfc, erfinv, besselj, bessely, besseli, besselk, zeta, lambertw, ellipk, ellipe
from mpmath import log, fabs, sqrt, exp, im, re, e as E
import os


def num(v):
    v = mpf(v)
    if v == 0:
        return '0.0'
    s = mp.nstr(v, 30)
    if 'e' not in s and '.' not in s:
        s += '.0'
    return s


def calcular(f, *args):
    """f a 60 dígitos, comprobada a 90: si difieren en las 25 primeras cifras, falla el script."""
    mp.dps = 60
    a = f(*[mpf(x) for x in args])
    mp.dps = 90
    b = f(*[mpf(x) for x in args])
    mp.dps = 60
    if im(a) != 0 or im(b) != 0:
        return None
    a, b = re(a), re(b)
    if b != 0 and fabs((a - b) / b) > mpf('1e-25'):
        raise SystemExit(f'{f.__name__}{args}: {a} frente a {b}')
    if b == 0 and a != 0:
        raise SystemExit(f'{f.__name__}{args}: {a} frente a 0')
    return b


salida = ['package es.rafael.calcnumerica.core.testutil', '',
          '/** Generado por tools/referencia/especiales.py (mpmath a 60 dígitos, comprobado a 90): NO editar a mano. */',
          'object ReferenciasEspeciales {']


def bloque(nombre, doc, filas):
    salida.append(f'    /** {doc} */')
    salida.append(f'    val {nombre}: List<DoubleArray> = listOf(')
    for fila in filas:
        salida.append('        doubleArrayOf(' + ', '.join(num(x) for x in fila) + '),')
    salida.append('    )\n')


# ---------- gamma, lgamma, beta ----------
xs_gamma = [1e-300, 1e-8, 0.1, 0.5, 0.9999999, 1.0000001, 1.5, 2.5, 3.7, 7.2, 10.5, 20.25, 30.75, 50.5, 99.9, 100.5, 150.3, 170.5, 171.5,
            -1e-8, -0.5, -1.5, -2.5, -3.3, -10.3, -50.7, -100.25, -150.5, -165.5]
bloque('GAMMA', '(x, Γ(x), 0)', [(x, calcular(gamma, x), 0) for x in xs_gamma])

xs_lgamma = [1e-300, 1e-8, 0.1, 0.5, 0.9, 0.999999, 1.000001, 1.1, 1.5, 1.9, 1.999999, 2.000001, 2.1, 2.5, 3.0, 4.5, 10.0, 25.5, 100.0, 1e5, 1e10,
             1e100, 1e300, -1e-8, -0.5, -1.5, -3.3, -10.3, -100.25, -1e5 - 0.5]


def lgamma_abs(x):
    return log(fabs(gamma(x))) if fabs(x) < 1e4 else re(loggamma(x))


bloque('LGAMMA', '(x, ln|Γ(x)|, 0)', [(x, calcular(lgamma_abs, x), 0) for x in xs_lgamma])

pares_beta = [(0.5, 0.5), (1.0, 1.0), (2.0, 3.0), (1e-3, 5.0), (1e-8, 1e-8), (0.25, 7.5), (10.5, 20.25), (50.0, 60.0), (3.0, 150.0), (100.0, 70.0),
              (-0.5, 2.25), (-1.5, -2.25), (2.5, -0.3)]
bloque('BETA', '(a, b, B(a, b), 0)', [(a, b, calcular(beta, a, b), 0) for a, b in pares_beta])

# B(a, b) con a + b > 171: el resultado depende mucho de a y b (condición κ = |a(ψ(a) − ψ(a+b))| + |b(ψ(b) − ψ(a+b))|): la última columna es κ
from mpmath import digamma
grandes = [(100.0, 100.0), (300.0, 400.0), (0.5, 1000.0), (1e4, 2.5)]
filas = []
for a, b in grandes:
    v = calcular(beta, a, b)
    k = fabs(a * (digamma(a) - digamma(a + b))) + fabs(b * (digamma(b) - digamma(a + b)))
    filas.append((a, b, v, k))
bloque('BETA_GRANDES', '(a, b, B(a, b), κ): a + b > 171, se exige error relativo ≤ 1e-14·max(1, κ/16)', filas)

# ---------- erf, erfc, erfinv ----------
xs_erf = [1e-300, 1e-10, 1e-3, 0.1, 0.5, 0.8, 1.0, 1.2, 1.24, 1.26, 1.5, 2.0, 3.0, 4.0, 5.0, 6.0, -0.7, -2.5, -1e-5]
bloque('ERF', '(x, erf(x), 0)', [(x, calcular(erf, x), 0) for x in xs_erf])

xs_erfc = [-5.0, -1.0, -0.2, 0.0, 1e-10, 0.1, 0.5, 1.0, 1.2, 1.24, 1.26, 1.5, 2.0, 3.5, 5.0, 10.0, 15.5, 20.0, 26.0, 26.5]
bloque('ERFC', '(x, erfc(x), 0)', [(x, calcular(erfc, x), 0) for x in xs_erfc])

ys_erfinv = [1e-300, 1e-10, 0.1, 0.3, 0.5, 0.7, 0.9, 0.99, 0.999999, 1 - 1e-12, 0.9999999999999999, -0.3, -0.999, -1e-20]
bloque('ERFINV', '(y, erfinv(y), 0)', [(y, calcular(erfinv, y), 0) for y in ys_erfinv])


# ---------- Bessel de orden entero ----------
def envolvente(n, x):
    mp.dps = 60
    return sqrt(besselj(n, x) ** 2 + bessely(n, x) ** 2)


def filas_bessel(f, puntos, oscilante):
    filas = []
    for n, x in puntos:
        v = calcular(f, n, x)
        escala = 0
        if oscilante:
            m = envolvente(n, abs(x))
            # en la zona oscilante (x > n + 2) cerca de un cero; antes, solo un cero de verdad (Y₀ en 0,89)
            if (abs(x) > n + 2 and fabs(v) < m / 10) or fabs(v) < m * mpf('1e-6'):
                escala = m
        filas.append((n, x, v, escala))
    return filas


xs_j = [1e-10, 0.1, 1.0, 2.404825557695773, 5.0, 10.0, 19.5, 24.5, 25.5, 30.0, 50.0, 100.0, 1000.0, 1e5, 1e10]
puntos_j = [(n, x) for n in (0, 1, 2, 5) for x in xs_j] + [(n, x) for n in (10, 50, 100) for x in (1e-3, 1.0, 10.0, 30.0, 55.0, 120.0, 1000.0)]
puntos_j += [(0, 5.520078110286311), (1, 3.8317059702075125), (3, -7.5), (4, -2.0), (25, 24.0), (25, 26.0)]
bloque('BESSEL_J', '(n, x, J_n(x), escala)', filas_bessel(besselj, puntos_j, True))

xs_y = [1e-10, 0.1, 0.8935769662791675, 1.0, 2.0, 5.0, 10.0, 19.5, 24.9, 25.1, 30.0, 50.0, 100.0, 1e4, 1e10]
puntos_y = [(n, x) for n in (0, 1, 2, 5) for x in xs_y] + [(n, x) for n in (10, 30) for x in (0.5, 1.0, 10.0, 29.0, 31.0, 100.0)]
bloque('BESSEL_Y', '(n, x, Y_n(x), escala)', filas_bessel(bessely, puntos_y, True))

xs_i = [1e-10, 0.1, 1.0, 2.5, 5.0, 10.0, 25.0, 50.0, 100.0, 700.0, -3.0]
puntos_i = [(n, x) for n in (0, 1, 2, 5, 20) for x in xs_i] + [(100, 1.0), (100, 50.0), (3, 709.0)]
bloque('BESSEL_I', '(n, x, I_n(x), 0)', filas_bessel(besseli, puntos_i, False))

xs_k = [1e-10, 0.1, 1.0, 2.0, 5.0, 10.0, 17.0, 50.0, 100.0, 700.0]
puntos_k = [(n, x) for n in (0, 1, 2, 5) for x in xs_k] + [(20, x) for x in (0.1, 1.0, 10.0, 50.0, 100.0)] + [(100, 30.0), (3, 1e-3)]
bloque('BESSEL_K', '(n, x, K_n(x), 0)', filas_bessel(besselk, puntos_k, False))

# ---------- zeta ----------
ss = [-100.5, -20.5, -15.0, -7.0, -3.3, -1.0, -0.5, -1e-8, 1e-8, 0.3, 0.5, 0.9, 1 - 1e-9, 1 + 1e-9, 1.5, 2.0, 3.0, 4.5, 10.0, 50.0, 100.0, -1.999999, 0.999]
bloque('ZETA', '(s, ζ(s), 0)', [(s, calcular(zeta, s), 0) for s in ss])


# ---------- W de Lambert ----------
def w0(x):
    return lambertw(x, 0)


def wm1(x):
    return lambertw(x, -1)


menos_1_e = -0.36787944117144233  # el double más cercano a −1/e: queda 1,2e-17 POR DEBAJO (W complejo); se usa el siguiente
menos_1_e = -0.3678794411714423
mp.dps = 60
print('−1/e − x =', mp.nstr(-1 / E - mpf(menos_1_e), 5))
filas = []
for x in [menos_1_e, -0.3678794411714, -0.36, -0.3, -0.1, -1e-10, 1e-10, 0.5, 1.0, 2.718281828459045, 10.0, 100.0, 1e10, 1e100, 1e300]:
    v = calcular(w0, x)
    if v is None:
        raise SystemExit(f'W0({x}) complejo')
    # cerca de −1/e la condición es infinita: error absoluto frente a √(2(ex + 1)) (el tamaño de W + 1)
    escala = sqrt(2 * (E * mpf(x) + 1)) if x < -0.367 else 0
    filas.append((x, v, escala))
bloque('LAMBERT_W0', '(x, W₀(x), escala)', filas)
filas = []
for x in [menos_1_e, -0.3678794411714, -0.36, -0.3, -0.1, -1e-5, -1e-100, -1e-300]:
    v = calcular(wm1, x)
    escala = sqrt(2 * (E * mpf(x) + 1)) if x < -0.367 else 0
    filas.append((x, v, escala))
bloque('LAMBERT_WM1', '(x, W₋₁(x), escala)', filas)

# ---------- integrales elípticas completas (parámetro m = k²) ----------
ms = [-1e10, -100.0, -1.0, -1e-10, 0.0, 1e-10, 0.1, 0.5, 0.9, 0.99, 1 - 1e-10, 0.9999999999999999]
bloque('ELLIP_K', '(m, K(m), 0)', [(m, calcular(ellipk, m), 0) for m in ms])
bloque('ELLIP_E', '(m, E(m), 0)', [(m, calcular(ellipe, m), 0) for m in ms + [1.0]])
salida.append('}')

destino = os.path.join(os.path.dirname(__file__), '../../core/src/testFixtures/kotlin/es/rafael/calcnumerica/core/testutil/ReferenciasEspeciales.kt')
with open(destino, 'w') as f:
    f.write('\n'.join(salida) + '\n')
print('escrito', os.path.normpath(destino))
