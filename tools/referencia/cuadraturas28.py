"""Referencias de las fases 28B (Gauss con peso) y 28C (oscilatorias en [a, ∞)) con mpmath a 40 dígitos.

- Nodos: ceros de Lₙ^(α) y Hₙ (findroot, arrancando de los valores propios de la matriz de Jacobi a 40 dígitos); pesos por sus fórmulas cerradas
  (Abramowitz y Stegun 25.4.45 y 25.4.46), no por Golub–Welsch.
- Integrales: con quad (tanh-sinh / Gauss-Legendre de mpmath) o quadosc (que usa la suma de Levin por ceros), o su valor exacto.
Genera core/src/testFixtures/kotlin/es/rafael/calcnumerica/core/testutil/ReferenciasCuadraturas28.kt.
Uso: tools/referencia/.venv/bin/python tools/referencia/cuadraturas28.py
"""
from mpmath import mp, mpf, laguerre, hermite, gamma, factorial, sqrt, pi, exp, cos, sin, quad, quadosc, inf, besselj, e, findroot, matrix, eigsy, diff
import os

mp.dps = 40


def num(v):
    v = mpf(v)
    if v == 0:
        return '0.0'
    s = mp.nstr(v, 25)
    if 'e' not in s and '.' not in s:
        s += '.0'
    return s


def jacobi_matriz(a, b):
    n = len(a)
    T = matrix(n, n)
    for i in range(n):
        T[i, i] = a[i]
        if i + 1 < n:
            T[i, i + 1] = T[i + 1, i] = b[i + 1]
    return T


def nodos(a, b, p):
    E, _ = eigsy(jacobi_matriz(a, b))
    return sorted(findroot(p, E[i]) for i in range(len(a)))


def laguerre_regla(n, alfa):
    alfa = mpf(alfa)
    a = [2 * k + alfa + 1 for k in range(n)]
    b = [0] + [sqrt(k * (k + alfa)) for k in range(1, n)]
    xs = nodos(a, b, lambda x: laguerre(n, alfa, x))
    ws = [gamma(n + alfa + 1) * x / (factorial(n) * (n + 1) ** 2 * laguerre(n + 1, alfa, x) ** 2) for x in xs]
    return xs, ws


def hermite_regla(n):
    a = [mpf(0)] * n
    b = [0] + [sqrt(mpf(k) / 2) for k in range(1, n)]
    xs = nodos(a, b, lambda x: hermite(n, x))
    ws = [2 ** (n - 1) * factorial(n) * sqrt(pi) / (n ** 2 * hermite(n - 1, x) ** 2) for x in xs]
    return xs, ws


salida = ['package es.rafael.calcnumerica.core.testutil', '',
          '/** Generado por tools/referencia/cuadraturas28.py (mpmath a 40 dígitos): NO editar a mano. */',
          'object ReferenciasCuadraturas28 {']


def reglas(nombre, doc, xs, ws):
    salida.append(f'    /** {doc}: nodos y pesos. */')
    salida.append(f'    val {nombre}_X = doubleArrayOf(' + ', '.join(num(x) for x in xs) + ')')
    salida.append(f'    val {nombre}_W = doubleArrayOf(' + ', '.join(num(w) for w in ws) + ')\n')


for n in (5, 20):
    reglas(f'LAGUERRE_{n}', f'Gauss–Laguerre de {n} puntos (α = 0)', *laguerre_regla(n, 0))
reglas('LAGUERRE_10_MEDIO', 'Gauss–Laguerre generalizada de 10 puntos con α = ½', *laguerre_regla(10, mpf(1) / 2))
for n in (6, 15):
    reglas(f'HERMITE_{n}', f'Gauss–Hermite de {n} puntos', *hermite_regla(n))

def jacobi_singular():
    """∫₋₁¹ (1 − x)^(−3/4)(1 + x)^β (sin x + 2) con β = 0,3 (el double): quad directo pierde cifras con las singularidades, así que se quitan con
    1 − x = u⁴ en [0, 1] y 1 + x = v¹⁰ en [−1, 0] (los dos integrandos quedan suaves); las dos maneras de partir dan lo mismo a 30 cifras."""
    b = mpf(0.3)
    d = quad(lambda u: 4 * (2 - u ** 4) ** b * (sin(1 - u ** 4) + 2), [0, 1])
    i = quad(lambda v: 10 * v ** (10 * b + 9) * (2 - v ** 10) ** mpf(-0.75) * (sin(v ** 10 - 1) + 2), [0, 1])
    return d + i


# integrales (peso, α, β, n, f como texto Kotlin, valor)
casos = [
    ('LAGUERRE', 0, 0, 3, 'x^5', mpf(120)),
    ('LAGUERRE', 0, 0, 40, '1/(1+x)', quad(lambda x: exp(-x) / (1 + x), [0, inf])),
    ('LAGUERRE', -0.5, 0, 30, 'cos(x)', quad(lambda x: x ** mpf(-0.5) * exp(-x) * cos(x), [0, 1, inf])),
    ('LAGUERRE', 2.5, 0, 20, 'exp(-x)', gamma(mpf(3.5)) / 2 ** mpf(3.5)),
    ('HERMITE', 0, 0, 20, 'cos(x)', sqrt(pi) * exp(mpf(-1) / 4)),
    ('HERMITE', 0, 0, 3, 'x^4', 3 * sqrt(pi) / 4),
    ('HERMITE', 0, 0, 30, '1/(1+x^2)', quad(lambda x: exp(-x * x) / (1 + x * x), [-inf, 0, inf])),
    ('JACOBI', -0.5, -0.5, 12, 'cos(x)', pi * besselj(0, 1)),
    ('JACOBI', 1, 2, 10, 'exp(x)', quad(lambda x: (1 - x) * (1 + x) ** 2 * exp(x), [-1, 1])),
    ('JACOBI', -0.75, 0.3, 15, 'sin(x) + 2', jacobi_singular()),
    ('JACOBI', 0, 0, 5, 'x^8 - x^3', mpf(2) / 9),
]
salida.append('    /** (peso, α, β, n, f(x), ∫ w·f). */')
salida.append('    val INTEGRALES: List<Array<Any>> = listOf(')
for p, al, be, n, f, v in casos:
    salida.append(f'        arrayOf("{p}", {num(al)}, {num(be)}, {n}, "{f}", {num(v)}),')
salida.append('    )\n')

# oscilatorias (a, ω, seno, f(x), valor)
osc = [
    (0, 1, True, '1/x', pi / 2),
    (0, 1e-3, True, '1/x', pi / 2),
    (0, 1e3, True, '1/x', pi / 2),
    (0, 1, False, '1/(1+x^2)', pi / (2 * e)),
    (1, 1, True, '1/x^2', quadosc(lambda x: sin(x) / x ** 2, [1, inf], omega=1)),
    (2, 3, False, '1/sqrt(x)', quadosc(lambda x: cos(3 * x) / sqrt(x), [2, inf], omega=3)),
    (0, 2, True, 'x/(x^2+1)', quadosc(lambda x: x * sin(2 * x) / (x * x + 1), [0, inf], omega=2)),
    (-1.5, -1, True, 'exp(-x/10)', quadosc(lambda x: exp(-x / 10) * sin(-x), [-1.5, inf], omega=1)),
]
salida.append('    /** (a, ω, seno, f(x), ∫ₐ^∞ f·sin(ωx) o f·cos(ωx)). */')
salida.append('    val OSCILATORIAS: List<Array<Any>> = listOf(')
for a, w, s, f, v in osc:
    salida.append(f'        arrayOf({num(a)}, {num(w)}, {"true" if s else "false"}, "{f}", {num(v)}),')
salida.append('    )')
salida.append('}')
destino = os.path.join(os.path.dirname(__file__), '../../core/src/testFixtures/kotlin/es/rafael/calcnumerica/core/testutil/ReferenciasCuadraturas28.kt')
with open(destino, 'w') as fh:
    fh.write('\n'.join(salida) + '\n')
print('escrito', os.path.normpath(destino))
