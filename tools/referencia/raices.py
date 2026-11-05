"""Genera core/src/testFixtures/resources/referencias/raices_aps.csv: raíces de referencia (mpmath, 60 dígitos, redondeadas a
double) de problemas de la batería de Alefeld, Potra y Shi, «Algorithm 748: Enclosing zeros of continuous functions»
(ACM TOMS 21(3), 1995, §5), la que se usa para comparar métodos con encierro. Cada línea es `problema;parametros;a;b;raiz`; la
prueba `Toms748Test` define las mismas funciones en Kotlin (por el nombre del problema) y comprueba el resultado.

Los problemas son (n y a son los parámetros):
  p1   sin x − x/2                         en [π/2, π]
  p3   a·x·e^(bx)                          en [−9, 31]      (a, b) = (−40,−1), (−100,−2), (−200,−3)
  p4   x^n − a                             en [0, 5]
  p6   (1 + (1−n)²)·x − (1 − n·x)²         en [0, 1]
  p7   x² − (1−x)^n                        en [0, 1]
  p8   (1 + (1−n)⁴)·x − (1 − n·x)⁴         en [0, 1]
  p9   e^(−n·x)·(x−1) + x^n                en [0, 1]
  p10  (n·x − 1) / ((n−1)·x)               en [0.01, 1]
  p11  x^(1/n) − n^(1/n)                   en [1, 100]

Uso:  tools/referencia/.venv/bin/python tools/referencia/raices.py
"""
import pathlib

import mpmath
from mpmath import mp, mpf

mp.dps = 60


def raiz(f, a, b):
    """Bisección en alta precisión: robusta y sin sorpresas (la referencia no puede depender de un método rápido)."""
    a, b = mpf(a), mpf(b)
    fa = f(a)
    for _ in range(400):
        m = (a + b) / 2
        fm = f(m)
        if fm == 0:
            return m
        if (fm < 0) == (fa < 0):
            a, fa = m, fm
        else:
            b = m
    return (a + b) / 2


def plano(x):
    return float(x)


CASOS = []  # (problema, parametros, a, b, funcion)
CASOS.append(("p1", "", "1.5707963267948966", "3.141592653589793", lambda x: mp.sin(x) - x / 2))
for a, b in [(-40, -1), (-100, -2), (-200, -3)]:
    CASOS.append(("p3", f"{a},{b}", "-9", "31", lambda x, a=a, b=b: a * x * mp.e ** (b * x)))
for a in ["0.2", "1"]:
    for n in [4, 6, 8, 10, 12]:
        CASOS.append(("p4", f"{a},{n}", "0", "5", lambda x, a=a, n=n: x ** n - mpf(a)))
for n in [2, 5, 10, 15, 20]:
    CASOS.append(("p6", f"{n}", "0", "1", lambda x, n=n: (1 + (1 - n) ** 2) * x - (1 - n * x) ** 2))
    CASOS.append(("p7", f"{n}", "0", "1", lambda x, n=n: x ** 2 - (1 - x) ** n))
    CASOS.append(("p8", f"{n}", "0", "1", lambda x, n=n: (1 + (1 - n) ** 4) * x - (1 - n * x) ** 4))
for n in [1, 5, 10, 15, 20]:
    CASOS.append(("p9", f"{n}", "0", "1", lambda x, n=n: mp.e ** (-n * x) * (x - 1) + x ** n))
for n in [2, 5, 15, 20]:
    CASOS.append(("p10", f"{n}", "0.01", "1", lambda x, n=n: (n * x - 1) / ((n - 1) * x)))
for n in [2, 3, 4, 5, 6]:
    CASOS.append(("p11", f"{n}", "1", "100", lambda x, n=n: x ** (mpf(1) / n) - mpf(n) ** (mpf(1) / n)))


def main():
    filas = []
    for problema, parametros, a, b, f in CASOS:
        # los extremos son los doubles que leerá Kotlin
        a_d, b_d = float(mpf(a)), float(mpf(b))
        r = raiz(f, mpf(a_d), mpf(b_d))
        filas.append(f"{problema};{parametros};{a_d!r};{b_d!r};{plano(r)!r}")
    destino = pathlib.Path(__file__).resolve().parents[2] / "core/src/testFixtures/resources/referencias/raices_aps.csv"
    destino.write_text("\n".join(filas) + "\n", encoding="utf-8")
    print(f"mpmath {mpmath.__version__}: {len(filas)} problemas en {destino}")


if __name__ == "__main__":
    main()
