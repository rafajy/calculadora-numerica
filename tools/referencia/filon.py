"""Los coeficientes de la regla de Filon (Abramowitz y Stegun 25.4.47) con θ = ω·h:

    α(θ) = 1/θ + sin 2θ/(2θ²) − 2 sin²θ/θ³
    β(θ) = 2·[(1 + cos²θ)/θ² − sin 2θ/θ³]
    γ(θ) = 4·[sin θ/θ³ − cos θ/θ²]

Para θ pequeño la fórmula cerrada pierde casi todos los dígitos (cancelación de términos ≈ 1/θ³), y se usan sus desarrollos en serie de potencias,
que este script calcula EXACTAMENTE con fracciones (sin truncar nada antes de tiempo):

    α = Σ a_k θ^k (k impar ≥ 3),   β = Σ b_k θ^k (k par ≥ 0),   γ = Σ c_k θ^k (k par ≥ 0)

Escribe core/src/testFixtures/resources/referencias/filon_coeficientes.csv (`theta;alfa;beta;gamma`, con la fórmula cerrada en mpmath a 60 dígitos) y
IMPRIME los coeficientes de las series para pegarlos en `core/quad/Filon.kt`.

Uso:  tools/referencia/.venv/bin/python tools/referencia/filon.py
"""
import pathlib
from fractions import Fraction
from math import factorial

from mpmath import mp, mpf, sin, cos

mp.dps = 60
TERMINOS = 12  # términos de cada serie: con |θ| ≤ 1 el error es < 1e-30


def serie_sin(c, n):
    """sin(c·θ) como lista de coeficientes de θ⁰..θⁿ."""
    r = [Fraction(0)] * (n + 1)
    for k in range(0, n + 1):
        if k % 2 == 1:
            r[k] = Fraction((-1) ** ((k - 1) // 2) * c**k, factorial(k))
    return r


def serie_cos(c, n):
    r = [Fraction(0)] * (n + 1)
    for k in range(0, n + 1):
        if k % 2 == 0:
            r[k] = Fraction((-1) ** (k // 2) * c**k, factorial(k))
    return r


def sumar(*ps):
    n = max(len(p) for p in ps)
    return [sum((p[i] if i < len(p) else Fraction(0)) for p in ps) for i in range(n)]


def escalar(p, k):
    return [k * c for c in p]


def desplazar(p, d):
    """Multiplica por θ^d (d ≥ 0)."""
    return [Fraction(0)] * d + p


def main():
    n = 2 * TERMINOS + 6
    s2 = serie_sin(2, n)
    c2 = serie_cos(2, n)
    c1 = serie_cos(1, n)
    s1 = serie_sin(1, n)
    uno = [Fraction(1)] + [Fraction(0)] * n
    # α = [θ² + θ·sin2θ/2 − 1 + cos2θ] / θ³
    num_a = sumar(desplazar(uno, 2)[: n + 1], desplazar(escalar(s2, Fraction(1, 2)), 1)[: n + 1], escalar(uno, -1), c2)
    # β = [2θ(1 + cos²θ) − 2 sin2θ] / θ³,  cos²θ = (1 + cos2θ)/2
    cos2 = sumar(escalar(uno, Fraction(1, 2)), escalar(c2, Fraction(1, 2)))
    num_b = sumar(desplazar(escalar(sumar(uno, cos2), 2), 1)[: n + 1], escalar(s2, -2))
    # γ = 4(sinθ − θ cosθ) / θ³
    num_g = escalar(sumar(s1, escalar(desplazar(c1, 1)[: n + 1], -1)), 4)
    alfa = num_a[3:]
    beta = num_b[3:]
    gamma = num_g[3:]
    assert all(c == 0 for c in num_a[:3]) and all(c == 0 for c in num_b[:3]) and all(c == 0 for c in num_g[:3])
    for nombre, serie in (("ALFA", alfa), ("BETA", beta), ("GAMMA", gamma)):
        coef = [serie[i] for i in range(0, 2 * TERMINOS) if serie[i] != 0][:TERMINOS]
        potencias = [i for i in range(0, 2 * TERMINOS) if serie[i] != 0][:TERMINOS]
        print(f"{nombre}: potencias {potencias[:3]}...")
        print("  doubleArrayOf(" + ", ".join(repr(float(c)) for c in coef) + ")")
    # CSV de la fórmula cerrada en alta precisión
    filas = []
    for t in [1e-6, 1e-3, 0.01, 0.1, 0.25, 0.5, 0.9, 1.0, 1.1, 2.0, 5.0, 10.0, 50.0]:
        th = mpf(t)
        a = 1 / th + sin(2 * th) / (2 * th**2) - 2 * sin(th) ** 2 / th**3
        b = 2 * ((1 + cos(th) ** 2) / th**2 - sin(2 * th) / th**3)
        g = 4 * (sin(th) / th**3 - cos(th) / th**2)
        filas.append(f"{t!r};{float(a)!r};{float(b)!r};{float(g)!r}")
    salida = pathlib.Path(__file__).resolve().parents[2] / "core/src/testFixtures/resources/referencias/filon_coeficientes.csv"
    salida.write_text("\n".join(filas) + "\n", encoding="utf-8")
    print("escrito", salida)


if __name__ == "__main__":
    main()
