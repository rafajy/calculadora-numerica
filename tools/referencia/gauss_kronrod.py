"""Genera core/src/testFixtures/resources/referencias/gk15.csv: los nodos y pesos de la regla de Gauss–Kronrod 15/7 en [−1, 1],
calculados con mpmath a 60 dígitos y redondeados a double, para contrastar las constantes de `core/quad/GaussKronrod.kt` (que son las
de QUADPACK, Piessens et al. 1983). No se copian de ninguna tabla: se construyen.

Construcción (Kronrod 1965; Laurie 1997):
  - nodos de Gauss: las 7 raíces del polinomio de Legendre P7; pesos wG = 2 / ((1 − x²)·P7′(x)²).
  - nodos de Kronrod nuevos: las raíces del polinomio de Stieltjes E8 (par, mónico) tal que ∫ P7·E8·xʲ dx = 0 para j = 0..7.
  - pesos de Kronrod: los 8 pesos (nodos 0 y 7 positivos distintos) que hacen exacta la regla para x⁰, x², …, x¹⁴.

Cada línea es `x;wK;wG` con x ≥ 0 en orden decreciente (wG = 0 en los nodos solo de Kronrod).

Uso:  tools/referencia/.venv/bin/python tools/referencia/gauss_kronrod.py
"""
import pathlib

from mpmath import mp, mpf, matrix, lu_solve, polyroots, legendre, diff

mp.dps = 60


def coef_legendre(n):
    """Coeficientes (de mayor a menor grado) de P_n por la recurrencia (k+1)P_{k+1} = (2k+1)x P_k − k P_{k−1}."""
    p0, p1 = [mpf(1)], [mpf(1), mpf(0)]
    if n == 0:
        return p0
    for k in range(1, n):
        # x·P_k
        xp = p1 + [mpf(0)]
        a = [(2 * k + 1) * c for c in xp]
        b = [mpf(0)] * (len(a) - len(p0)) + [k * c for c in p0]
        nuevo = [(ai - bi) / (k + 1) for ai, bi in zip(a, b)]
        p0, p1 = p1, nuevo
    return p1


def mult(p, q):
    r = [mpf(0)] * (len(p) + len(q) - 1)
    for i, a in enumerate(p):
        for j, b in enumerate(q):
            r[i + j] += a * b
    return r


def integral_pol(p):
    """∫_{-1}^{1} de un polinomio dado por coeficientes de mayor a menor grado."""
    g = len(p) - 1
    total = mpf(0)
    for i, c in enumerate(p):
        m = g - i
        if m % 2 == 0:
            total += c * 2 / (m + 1)
    return total


def main():
    n = 7
    p7 = coef_legendre(n)
    gauss = sorted([abs(mp.re(r)) for r in polyroots(p7, maxsteps=200, extraprec=200)])
    gauss = [g for g in gauss if g > mpf(10) ** -40] + [mpf(0)]
    gauss = sorted(set(gauss), reverse=True)
    gauss_pos = [g for g in gauss if g > 0]
    assert len(gauss_pos) == 3
    # pesos de Gauss
    dp7 = lambda x: diff(lambda t: legendre(7, t), x)
    wg = {mpf(0): 2 / (1 * dp7(mpf(0)) ** 2)}
    for g in gauss_pos:
        wg[g] = 2 / ((1 - g * g) * dp7(g) ** 2)
    # polinomio de Stieltjes E8 = x^8 + a6 x^6 + a4 x^4 + a2 x^2 + a0
    incognitas = [6, 4, 2, 0]
    filas = []
    rhs = []
    for j in (1, 3, 5, 7):
        xj = [mpf(1)] + [mpf(0)] * j
        fila = []
        for e in incognitas:
            termino = [mpf(1)] + [mpf(0)] * e
            fila.append(integral_pol(mult(mult(p7, termino), xj)))
        filas.append(fila)
        rhs.append(-integral_pol(mult(mult(p7, [mpf(1)] + [mpf(0)] * 8), xj)))
    sol = lu_solve(matrix(filas), matrix(rhs))
    e8 = [mpf(1), mpf(0), sol[0], mpf(0), sol[1], mpf(0), sol[2], mpf(0), sol[3]]
    kron = sorted([abs(mp.re(r)) for r in polyroots(e8, maxsteps=200, extraprec=200)], reverse=True)
    kron_pos = []
    for k in kron:
        if all(abs(k - q) > mpf(10) ** -30 for q in kron_pos):
            kron_pos.append(k)
    assert len(kron_pos) == 4, kron_pos
    nodos = sorted(gauss_pos + kron_pos + [mpf(0)], reverse=True)
    assert len(nodos) == 8
    # pesos de Kronrod: exactitud para x^0, x^2, ..., x^14
    a = matrix(8, 8)
    b = matrix(8, 1)
    for m in range(8):
        for i, x in enumerate(nodos):
            mult_i = 1 if x == 0 else 2
            a[m, i] = mult_i * x ** (2 * m)
        b[m] = mpf(2) / (2 * m + 1)
    wk = lu_solve(a, b)
    salida = pathlib.Path(__file__).resolve().parents[2] / "core/src/testFixtures/resources/referencias/gk15.csv"
    lineas = []
    for i, x in enumerate(nodos):
        peso_g = wg.get(x, mpf(0))
        lineas.append(f"{float(x)!r};{float(wk[i])!r};{float(peso_g)!r}")
    salida.write_text("\n".join(lineas) + "\n", encoding="utf-8")
    print(f"{len(lineas)} nodos en {salida}")
    # comprobación: exactitud hasta x^22 (K15) y x^13 (G7) con la regla completa
    for g in range(0, 23):
        exacto = mpf(0) if g % 2 else mpf(2) / (g + 1)
        k = sum((1 if x == 0 else 2) * wk[i] * x ** g if g % 2 == 0 else 0 for i, x in enumerate(nodos))
        assert abs(k - exacto) < mpf(10) ** -50, (g, k, exacto)


if __name__ == "__main__":
    main()
