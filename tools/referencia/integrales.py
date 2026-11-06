"""Genera core/src/testFixtures/resources/referencias/integrales.csv: integrales de referencia (mpmath, 60 dígitos, redondeadas a double)
para comprobar los métodos de integración de `core/quad`. Cada línea es `expresion;a;b;valor`; la expresión es la de la calculadora (la
prueba la compila con `CompiladorReal`) y aquí se define la MISMA función en mpmath. Los extremos son los `double` exactos que se escriben
(no «π»): la referencia es la integral entre ellos. Se calcula con `mpmath.quad` partiendo en los puntos singulares o de quiebro, y se
comprueba contra 80 dígitos.

Uso:  tools/referencia/.venv/bin/python tools/referencia/integrales.py
"""
import math
import pathlib

from mpmath import mp, mpf

CASOS = [
    # (expresión, función mpmath, a, b, puntos de quiebro)
    ("sin(x)", lambda x: mp.sin(x), 0.0, math.pi, []),
    ("exp(-x^2)", lambda x: mp.exp(-x * x), 0.0, 1.0, []),
    ("exp(-x^2)", lambda x: mp.exp(-x * x), -3.0, 3.0, [0.0]),
    ("cos(100*x)", lambda x: mp.cos(100 * x), 0.0, 1.0, []),
    ("abs(x-1)", lambda x: abs(x - 1), 0.0, 2.0, [1.0]),
    ("abs(x-0.3)", lambda x: abs(x - mpf(0.3)), 0.0, 1.0, [0.3]),
    ("x^2", lambda x: x**2, 0.0, 3.0, []),
    ("x^5-2*x^3+x", lambda x: x**5 - 2 * x**3 + x, -1.0, 2.0, []),
    ("exp(x)", lambda x: mp.exp(x), 0.0, 1.0, []),
    ("1/(1+x^2)", lambda x: 1 / (1 + x * x), 0.0, 1.0, []),
    ("1/(1+25*x^2)", lambda x: 1 / (1 + 25 * x * x), -1.0, 1.0, [0.0]),
    ("sqrt(x)", lambda x: mp.sqrt(x), 0.0, 1.0, []),
    ("sin(x)^2", lambda x: mp.sin(x) ** 2, 0.0, math.pi, []),
    ("x*exp(-x)", lambda x: x * mp.exp(-x), 0.0, 5.0, []),
    ("atan(x)", lambda x: mp.atan(x), 0.0, 2.0, []),
    ("sin(x^2)", lambda x: mp.sin(x * x), 0.0, 3.0, []),
    ("1/(x+1)", lambda x: 1 / (x + 1), 0.0, 1.0, []),
    ("exp(sin(x))", lambda x: mp.exp(mp.sin(x)), 0.0, 2 * math.pi, []),
    ("tanh(x)", lambda x: mp.tanh(x), 0.0, 2.0, []),
    ("x^3*sin(x)", lambda x: x**3 * mp.sin(x), 0.0, 4.0, []),
    ("ln(1+x)", lambda x: mp.log(1 + x), 0.0, 1.0, []),
    ("sin(10*x)*exp(-x)", lambda x: mp.sin(10 * x) * mp.exp(-x), 0.0, 3.0, []),
    ("cos(x)", lambda x: mp.cos(x), 1.0, 5.0, []),
    ("x^x", lambda x: x**x, 0.5, 2.5, []),
    ("1/sqrt(1+x^2)", lambda x: 1 / mp.sqrt(1 + x * x), 0.0, 3.0, []),
]


def integral(f, a, b, quiebros, dps):
    mp.dps = dps
    puntos = [mpf(a)] + [mpf(q) for q in quiebros if a < q < b] + [mpf(b)]
    return mp.quad(f, puntos)


def main():
    salida = pathlib.Path(__file__).resolve().parents[2] / "core/src/testFixtures/resources/referencias/integrales.csv"
    lineas = []
    for expresion, f, a, b, quiebros in CASOS:
        x = integral(f, a, b, quiebros, 60)
        y = integral(f, a, b, quiebros, 80)
        mp.dps = 60
        if abs(x - y) > abs(x) * mpf(10) ** -40 + mpf(10) ** -45:
            raise SystemExit(f"la referencia de {expresion} en [{a}, {b}] no es estable: {x} frente a {y}")
        lineas.append(f"{expresion};{a!r};{b!r};{float(x)!r}")
    salida.write_text("\n".join(lineas) + "\n", encoding="utf-8")
    print(f"{len(lineas)} referencias en {salida}")


if __name__ == "__main__":
    main()
