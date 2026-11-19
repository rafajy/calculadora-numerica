"""Referencias de la fase 21K (contrastes no paramétricos), independientes del motor de la app.

- Mann–Whitney y Wilcoxon sin empates: p bilateral EXACTA por enumeración (todas las C(n₁+n₂, n₁) particiones; todos los 2ⁿ signos),
  p = mín(1, 2·mín(P(T ≤ t), P(T ≥ t))).
- Con empates (o ceros en Wilcoxon, que se quitan): la normal con la varianza corregida por empates y la corrección de continuidad 0,5,
  calculada aquí con mpmath (las fórmulas de Hollander y Wolfe, *Nonparametric Statistical Methods*, 3.ª ed., §3.1 y §4.1).
- Kruskal–Wallis: H corregida por empates y su p por la χ² con k − 1 gl (Conover, *Practical Nonparametric Statistics*, 3.ª ed., §5.2,
  ejemplo del maíz con cuatro métodos de cultivo).
- El ejemplo pareado de Wilcoxon es el de Hollander y Wolfe (escala de Hamilton antes y después de un tranquilizante; también en la ayuda de R).

Uso: tools/referencia/.venv/bin/python tools/referencia/no_parametricos.py
"""
from itertools import combinations, product
from fractions import Fraction
from mpmath import mp, mpf, sqrt, erfc, gammainc

mp.dps = 40


def rangos(v):
    orden = sorted(range(len(v)), key=lambda i: v[i])
    r = [None] * len(v)
    i = 0
    while i < len(v):
        j = i
        while j + 1 < len(v) and v[orden[j + 1]] == v[orden[i]]:
            j += 1
        for k in range(i, j + 1):
            r[orden[k]] = Fraction(i + j + 2, 2)
        i = j + 1
    return r


def empates(v):
    c = {}
    for a in v:
        c[a] = c.get(a, 0) + 1
    return [t for t in c.values() if t > 1]


def bilateral(menor, mayor, total):
    return min(Fraction(1), 2 * min(Fraction(menor, total), Fraction(mayor, total)))


def mann_whitney_exacta(x, y):
    todos = x + y
    r = rangos(todos)
    n1 = len(x)
    u = sum(r[:n1]) - Fraction(n1 * (n1 + 1), 2)
    menor = mayor = total = 0
    for idx in combinations(range(len(todos)), n1):
        ui = sum(r[i] for i in idx) - Fraction(n1 * (n1 + 1), 2)
        total += 1
        menor += ui <= u
        mayor += ui >= u
    return u, bilateral(menor, mayor, total)


def normal_p(z):
    return erfc(z / sqrt(2))  # = 2·Φ(−z)


def mann_whitney_aprox(x, y):
    todos = x + y
    r = rangos(todos)
    n1, n2 = len(x), len(y)
    n = n1 + n2
    u = sum(r[:n1]) - Fraction(n1 * (n1 + 1), 2)
    mu = Fraction(n1 * n2, 2)
    var = mpf(n1 * n2) / 12 * ((n + 1) - mpf(sum(t ** 3 - t for t in empates(todos))) / (n * (n - 1)))
    z = max(mpf(0), abs(mpf(u - mu)) - mpf(1) / 2) / sqrt(var)
    return u, normal_p(z)


def wilcoxon_exacta(d):
    r = rangos([abs(v) for v in d])
    w = sum(ri for ri, v in zip(r, d) if v > 0)
    menor = mayor = total = 0
    for signos in product((0, 1), repeat=len(d)):
        wi = sum(ri for ri, s in zip(r, signos) if s)
        total += 1
        menor += wi <= w
        mayor += wi >= w
    return w, bilateral(menor, mayor, total)


def wilcoxon_aprox(d):
    d = [v for v in d if v != 0]
    n = len(d)
    r = rangos([abs(v) for v in d])
    w = sum(ri for ri, v in zip(r, d) if v > 0)
    mu = Fraction(n * (n + 1), 4)
    var = mpf(n * (n + 1) * (2 * n + 1)) / 24 - mpf(sum(t ** 3 - t for t in empates([abs(v) for v in d]))) / 48
    z = max(mpf(0), abs(mpf(w - mu)) - mpf(1) / 2) / sqrt(var)
    return n, w, normal_p(z)


def kruskal(grupos):
    todos = [v for g in grupos for v in g]
    n = len(todos)
    r = rangos(todos)
    h = mpf(0)
    i = 0
    for g in grupos:
        ri = sum(r[i:i + len(g)])
        h += mpf(ri) ** 2 / len(g)
        i += len(g)
    h = 12 * h / (n * (n + 1)) - 3 * (n + 1)
    c = 1 - mpf(sum(t ** 3 - t for t in empates(todos))) / (n ** 3 - n)
    h /= c
    gl = len(grupos) - 1
    return h, gammainc(mpf(gl) / 2, h / 2, mp.inf, regularized=True)


MW_X = [8.50, 9.48, 8.65, 8.16, 8.83, 7.76, 8.63]
MW_Y = [8.27, 8.20, 8.25, 8.14, 9.00, 8.10, 7.20, 8.32, 7.70]
MW_EX = [3, 4, 2, 6, 2, 5]
MW_EY = [9, 7, 5, 10, 6, 8]
HW_X = [1.83, 0.50, 1.62, 2.48, 1.68, 1.88, 1.55, 3.06, 1.30]
HW_Y = [0.878, 0.647, 0.598, 2.05, 1.06, 1.29, 1.06, 3.14, 1.29]
W1 = [5, 7, 7, 3, 9, 6, 6, 8, 10, 4, 7, 6]  # contra μ₀ = 6: ceros y empates
CONOVER = [
    [83, 91, 94, 89, 89, 96, 91, 92, 90],
    [91, 90, 81, 83, 84, 83, 88, 91, 89, 84],
    [101, 100, 91, 93, 96, 95, 94],
    [78, 82, 81, 77, 79, 81, 80, 81],
]

if __name__ == "__main__":
    u, p = mann_whitney_exacta(MW_X, MW_Y)
    print("MW exacta: U =", u, " p =", p, "=", float(p))
    u, p = mann_whitney_aprox(MW_EX, MW_EY)
    print("MW con empates: U =", u, " p =", mp.nstr(p, 20))
    d = [Fraction(str(a)) - Fraction(str(b)) for a, b in zip(HW_X, HW_Y)]
    w, p = wilcoxon_exacta(d)
    print("Wilcoxon pareado H&W: W+ =", w, " p =", p, "=", float(p))
    n, w, p = wilcoxon_aprox([v - 6 for v in W1])
    print("Wilcoxon con ceros y empates: n =", n, " W+ =", w, " p =", mp.nstr(p, 20))
    h, p = kruskal(CONOVER)
    print("Kruskal-Wallis Conover: H =", mp.nstr(h, 20), " p =", mp.nstr(p, 20))
