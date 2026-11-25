"""Referencias de la fase 28A (funciones especiales extra) con mpmath a 60 dígitos (y comprobadas a 90).

Genera core/src/testFixtures/kotlin/es/rafael/calcnumerica/core/testutil/ReferenciasEspeciales28.kt con el mismo formato que la 19D:
cada fila es doubleArrayOf(argumentos…, valor, escala); escala = 0 exige error RELATIVO; escala > 0, error ABSOLUTO frente a esa escala (cerca de
un cero: la envolvente de la función oscilante, o el tamaño de los términos que se cancelan).

Uso: tools/referencia/.venv/bin/python tools/referencia/especiales28.py
"""
from mpmath import mp, mpf, fresnelc, fresnels, airyai, airybi, ei, e1, si, ci, digamma, legendre, chebyt, chebyu, hermite, laguerre
from mpmath import fabs, sqrt, im, re, pi, cot, euler, log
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
    mp.dps = 60
    a = f(*[mpf(x) for x in args])
    mp.dps = 90
    b = f(*[mpf(x) for x in args])
    mp.dps = 60
    if im(a) != 0 or im(b) != 0:
        raise SystemExit(f'{f.__name__}{args} es complejo')
    a, b = re(a), re(b)
    if b != 0 and fabs((a - b) / b) > mpf('1e-25'):
        raise SystemExit(f'{f.__name__}{args}: {a} frente a {b}')
    return b


salida = ['package es.rafael.calcnumerica.core.testutil', '',
          '/** Generado por tools/referencia/especiales28.py (mpmath a 60 dígitos, comprobado a 90): NO editar a mano. */',
          'object ReferenciasEspeciales28 {']


def bloque(nombre, doc, filas):
    salida.append(f'    /** {doc} */')
    salida.append(f'    val {nombre}: List<DoubleArray> = listOf(')
    for fila in filas:
        salida.append('        doubleArrayOf(' + ', '.join(num(x) for x in fila) + '),')
    salida.append('    )\n')


# ---------- Fresnel ----------
xs = [1e-100, 1e-8, 0.1, 0.5, 1.0, 1.4999, 1.5, 1.5001, 2.0, 2.5, 3.7, 5.0, 10.0, 31.4, 100.0, 1234.5, 1e5, 98765.4321, 1e8, -0.7, -3.3]
bloque('FRESNEL_C', '(x, C(x), 0)', [(x, calcular(fresnelc, x), 0) for x in xs])
bloque('FRESNEL_S', '(x, S(x), 0)', [(x, calcular(fresnels, x), 0) for x in xs])


# ---------- Airy ----------
def envolvente_airy(x):
    mp.dps = 60
    return sqrt(airyai(x) ** 2 + airybi(x) ** 2)


def filas_airy(f, puntos):
    filas = []
    for x in puntos:
        v = calcular(f, x)
        escala = 0
        if x < -1:  # el primer cero de Bi está en −1,17 y el de Ai en −2,34
            m = envolvente_airy(x)
            if fabs(v) < m / 10:
                escala = m
        filas.append((x, v, escala))
    return filas


xa = [-1e4, -1000.5, -100.0, -30.0, -10.5, -10.0, -9.99, -7.3, -5.0, -3.0, -2.338107410459767, -1.0, -0.1, 0.0, 1e-10, 0.5, 1.0, 1.0001, 1.5,
      2.7, 5.0, 9.99, 10.0, 10.01, 15.0, 50.0, 100.0]
bloque('AIRY_AI', '(x, Ai(x), escala)', filas_airy(airyai, xa))
bloque('AIRY_BI', '(x, Bi(x), escala)', filas_airy(airybi, xa + [104.0, -1.1737132227154]))

# ---------- Ei, E₁ ----------
filas = []
for x in [-700.0, -50.0, -10.0, -1.0, -1e-5, -1e-300, 1e-300, 1e-10, 0.1, 0.3, 0.3725074107813666, 0.37, 0.38, 0.5, 1.0, 2.0, 5.0, 10.0, 39.9,
          40.0, 40.1, 100.0, 500.0, 709.0]:
    v = calcular(ei, x)
    # junto a la raíz (0,3725…) γ + ln x y la serie se cancelan: error absoluto frente a γ + |ln x| + serie ≈ 2
    escala = 2 if 0.25 < x < 0.5 else 0
    filas.append((x, v, escala))
bloque('EI', '(x, Ei(x), escala)', filas)
bloque('E1', '(x, E₁(x), 0)', [(x, calcular(e1, x), 0) for x in [1e-300, 1e-10, 0.1, 0.5, 0.99, 1.0, 1.01, 2.0, 5.0, 10.0, 50.0, 100.0, 700.0, 740.0]])

# ---------- Si, Ci ----------
bloque('SI', '(x, Si(x), 0)', [(x, calcular(si, x), 0) for x in [1e-300, 1e-8, 0.5, 1.0, 1.99, 2.0, 2.01, 3.0, 3.141592653589793, 5.0, 10.0, 20.0, 100.0,
                                                                1e3, 1e6, 1e10, -2.5, -0.3]])
filas = []
for x in [1e-300, 1e-8, 0.1, 0.5, 0.6165054856207162, 1.0, 1.99, 2.01, 3.0, 3.384180422551186, 5.0, 10.0, 20.0, 100.0, 1e3, 1e6, 1e10]:
    v = calcular(ci, x)
    escala = 0
    if x < 2 and fabs(v) < 0.1:
        escala = 1  # γ + ln x + serie, todos de tamaño ≈ 1, se cancelan
    elif x >= 2 and fabs(v) < 1 / mpf(x) / 10:
        escala = 1 / mpf(x)  # Ci ≈ sin x / x: la envolvente
    filas.append((x, v, escala))
bloque('CI', '(x, Ci(x), escala)', filas)

# ---------- digamma ----------
filas = []
for x in [1e-300, 1e-9, 0.1, 0.5, 1.0, 1.2, 1.2116, 1.4, 1.4616321449683622, 1.47, 1.5, 1.7, 1.7117, 1.75, 2.0, 2.5, 5.0, 9.99, 10.0, 25.5, 1e5, 1e15,
          1e300, -0.5, -0.5040830082644554, -1.5, -2.3, -10.7, -100.25, -0.9999999, -1e-8, -1000.5]:
    v = calcular(digamma, x)
    escala = 0
    if x < 0:
        t = fabs(digamma(1 - mpf(x))) + fabs(pi * cot(pi * mpf(x)))
        if fabs(v) < t / 10:
            escala = t
    filas.append((x, v, escala))
bloque('DIGAMMA', '(x, ψ(x), escala)', filas)

# ---------- polinomios ortogonales: valores EXACTOS en racionales (x es un double exacto) por la fórmula explícita de cada familia ----------
# (A&S 22.3), contrastados con mpmath donde su hipergeométrica converge. Escala = máx |p_k(x)| con k ≤ n, si |valor| < escala/10.
from fractions import Fraction
from math import comb, factorial


def explicito(familia, n, x):
    x = Fraction(x)
    if familia == 'legendre':
        return sum(Fraction((-1) ** k * comb(n, k) * comb(2 * n - 2 * k, n)) * x ** (n - 2 * k) for k in range(n // 2 + 1)) / 2 ** n
    if familia == 'chebyt':
        if n == 0:
            return Fraction(1)
        return sum(Fraction((-1) ** k * factorial(n - k - 1), factorial(k) * factorial(n - 2 * k)) * (2 * x) ** (n - 2 * k) for k in range(n // 2 + 1)) * n / 2
    if familia == 'chebyu':
        return sum((-1) ** k * comb(n - k, k) * (2 * x) ** (n - 2 * k) for k in range(n // 2 + 1))
    if familia == 'hermite':
        return sum(Fraction((-1) ** k * factorial(n), factorial(k) * factorial(n - 2 * k)) * (2 * x) ** (n - 2 * k) for k in range(n // 2 + 1))
    if familia == 'laguerre':
        return sum(Fraction(comb(n, k) * (-1) ** k, factorial(k)) * x ** k for k in range(n + 1))


MPMATH = {'legendre': legendre, 'chebyt': chebyt, 'chebyu': chebyu, 'hermite': hermite, 'laguerre': lambda n, x: laguerre(n, 0, x)}


def filas_pol(familia, puntos):
    filas = []
    for n, x in puntos:
        v = explicito(familia, n, x)
        if n <= 50 and v != 0:
            mp.dps = 60
            w = MPMATH[familia](n, mpf(x))
            if fabs((w - mpf(v.numerator) / v.denominator) / w) > mpf('1e-40'):
                raise SystemExit(f'{familia}({n}, {x}): fórmula {float(v)} frente a mpmath {w}')
        m = max(abs(explicito(familia, k, x)) for k in range(0, n + 1))
        escala = m if abs(v) < m / 10 else 0
        mp.dps = 60
        filas.append((n, x, mpf(v.numerator) / v.denominator, mpf(m.numerator) / m.denominator if escala else 0))
    return filas


ptos = [(n, x) for n in (0, 1, 2, 5, 10, 50) for x in (-0.9, -0.3, 0.0, 0.1, 0.77, 1.0, 1.5, -3.2)]
bloque('LEGENDRE', '(n, x, Pₙ(x), escala)', filas_pol('legendre', ptos + [(200, 0.123), (1000, 0.5)]))
bloque('CHEBYSHEV_T', '(n, x, Tₙ(x), escala)', filas_pol('chebyt', ptos + [(200, 0.123), (1000, 0.5)]))
bloque('CHEBYSHEV_U', '(n, x, Uₙ(x), escala)', filas_pol('chebyu', ptos + [(200, 0.123), (1000, 0.5)]))
bloque('HERMITE', '(n, x, Hₙ(x), escala)', filas_pol('hermite', ptos + [(100, 3.0), (150, -7.5)]))
bloque('LAGUERRE', '(n, x, Lₙ(x), escala)', filas_pol('laguerre', [(n, x) for n in (0, 1, 2, 5, 10, 50) for x in (0.0, 0.1, 0.77, 1.5, 3.0, 10.0, 40.0, -2.0)]
                                                   + [(200, 5.0)]))
salida.append('}')

destino = os.path.join(os.path.dirname(__file__), '../../core/src/testFixtures/kotlin/es/rafael/calcnumerica/core/testutil/ReferenciasEspeciales28.kt')
with open(destino, 'w') as f:
    f.write('\n'.join(salida) + '\n')
print('escrito', os.path.normpath(destino))
