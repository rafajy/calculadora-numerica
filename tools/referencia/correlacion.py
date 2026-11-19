"""Referencias de la fase 21J (correlación) con mpmath y enumeración exacta, sin usar el motor de la app.

- Pearson: r con mpmath a 50 dígitos y su p bilateral por la t de Student (betainc regularizada).
- Spearman y Kendall sin empates (n = 8): p bilateral EXACTA recorriendo las 8! = 40320 permutaciones de los rangos
  (p = P(|estadístico| ≥ |observado|) bajo H0, con aritmética entera).
- Con empates (n = 12): rangos medios, τ-b, y las p por las aproximaciones que usa la app (t para Spearman, normal con la varianza
  de Kendall corregida por empates), calculadas aquí a 50 dígitos.

Uso: tools/referencia/.venv/bin/python tools/referencia/correlacion.py
"""
from itertools import permutations
from fractions import Fraction
from mpmath import mp, mpf, sqrt, betainc, erfc

mp.dps = 50

A_X = [7.1, 6.4, 8.0, 5.2, 9.3, 6.9, 7.7, 8.4]
A_Y = [2.1, 1.9, 2.8, 1.5, 3.1, 2.4, 2.0, 2.9]
B_X = [1, 2, 2, 3, 4, 4, 4, 5, 6, 7, 8, 8]
B_Y = [2, 1, 3, 3, 5, 4, 6, 6, 5, 8, 7, 9]


def rangos(v):
    """Rangos medios (los empates reciben la media de sus posiciones), como fracciones exactas."""
    orden = sorted(range(len(v)), key=lambda i: v[i])
    r = [None] * len(v)
    i = 0
    while i < len(v):
        j = i
        while j + 1 < len(v) and v[orden[j + 1]] == v[orden[i]]:
            j += 1
        medio = Fraction(i + j + 2, 2)
        for k in range(i, j + 1):
            r[orden[k]] = medio
        i = j + 1
    return r


def pearson(x, y):
    x = [mpf(str(a)) for a in x]
    y = [mpf(str(b)) for b in y]
    n = len(x)
    mx = sum(x) / n
    my = sum(y) / n
    sxy = sum((a - mx) * (b - my) for a, b in zip(x, y))
    sxx = sum((a - mx) ** 2 for a in x)
    syy = sum((b - my) ** 2 for b in y)
    return sxy / sqrt(sxx * syy)


def p_t(r, n):
    gl = mpf(n - 2)
    t2 = r * r * gl / (1 - r * r)
    return betainc(gl / 2, mpf(1) / 2, 0, gl / (gl + t2), regularized=True)


def kendall_s(x, y):
    s = 0
    for i in range(len(x)):
        for j in range(i + 1, len(x)):
            a = (x[i] > x[j]) - (x[i] < x[j])
            b = (y[i] > y[j]) - (y[i] < y[j])
            s += a * b
    return s


def exactas(x, y):
    n = len(x)
    rx = [int(v) for v in rangos(x)]
    ry = [int(v) for v in rangos(y)]
    d_obs = sum((a - b) ** 2 for a, b in zip(rx, ry))
    centro = Fraction(n ** 3 - n, 6)
    s_obs = kendall_s(rx, ry)
    cuenta_rho = cuenta_tau = total = 0
    for p in permutations(range(1, n + 1)):
        total += 1
        d = sum((a - b) ** 2 for a, b in zip(rx, p))
        if abs(centro - d) >= abs(centro - d_obs):
            cuenta_rho += 1
        if abs(kendall_s(rx, p)) >= abs(s_obs):
            cuenta_tau += 1
    rho = 1 - Fraction(6 * d_obs, n ** 3 - n)
    tau = Fraction(s_obs, n * (n - 1) // 2)
    return rho, Fraction(cuenta_rho, total), tau, Fraction(cuenta_tau, total)


def con_empates(x, y):
    n = len(x)
    rx = rangos(x)
    ry = rangos(y)
    rho = pearson([float(v) for v in rx], [float(v) for v in ry])  # los rangos medios son múltiplos de ½: exactos en double
    s = kendall_s(x, y)
    n0 = n * (n - 1) // 2

    def grupos(v):
        c = {}
        for a in v:
            c[a] = c.get(a, 0) + 1
        return [t for t in c.values() if t > 1]

    tx, ty = grupos(x), grupos(y)
    n1 = sum(t * (t - 1) // 2 for t in tx)
    n2 = sum(t * (t - 1) // 2 for t in ty)
    tau_b = mpf(s) / sqrt(mpf(n0 - n1) * (n0 - n2))
    v0 = n * (n - 1) * (2 * n + 5)
    vt = sum(t * (t - 1) * (2 * t + 5) for t in tx)
    vu = sum(t * (t - 1) * (2 * t + 5) for t in ty)
    v1 = mpf(sum(t * (t - 1) for t in tx)) * sum(t * (t - 1) for t in ty) / (2 * n * (n - 1))
    v2 = mpf(sum(t * (t - 1) * (t - 2) for t in tx)) * sum(t * (t - 1) * (t - 2) for t in ty) / (9 * n * (n - 1) * (n - 2))
    var = mpf(v0 - vt - vu) / 18 + v1 + v2
    z = abs(s) / sqrt(var)
    p_tau = erfc(z / sqrt(2))
    return rho, p_t(rho, n), tau_b, p_tau


if __name__ == "__main__":
    r = pearson(A_X, A_Y)
    print("A pearson r =", mp.nstr(r, 20), " p =", mp.nstr(p_t(r, len(A_X)), 20))
    rho, prho, tau, ptau = exactas(A_X, A_Y)
    print("A spearman rho =", rho, "=", float(rho), " p exacta =", prho, "=", float(prho))
    print("A kendall tau =", tau, "=", float(tau), " p exacta =", ptau, "=", float(ptau))
    r = pearson(B_X, B_Y)
    print("B pearson r =", mp.nstr(r, 20), " p =", mp.nstr(p_t(r, len(B_X)), 20))
    rho, prho, tau_b, ptau = con_empates(B_X, B_Y)
    print("B spearman rho =", mp.nstr(rho, 20), " p (t) =", mp.nstr(prho, 20))
    print("B kendall tau_b =", mp.nstr(tau_b, 20), " p (normal) =", mp.nstr(ptau, 20))
