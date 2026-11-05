"""Valores de referencia de la serie de Basilea parcial, S(N) = sum_{k=1}^{N} 1/k^2.

Forma cerrada: S(N) = zeta(2) - psi_1(N+1)  (psi_1 = trigamma).
Se calcula con mpmath a 60 dígitos y se redondea correctamente a double.

Uso:  tools/referencia/.venv/bin/python tools/referencia/basilea.py
"""
import mpmath
from mpmath import mp, mpf, zeta, polygamma

mp.dps = 60


def basilea(n: int):
    return zeta(2) - polygamma(1, n + 1)


if __name__ == "__main__":
    print(f"mpmath {mpmath.__version__}, dps={mp.dps}")
    for n in (10, 1_000, 1_000_000, 10_000_000, 1_000_000_000):
        exacto = basilea(n)
        print(f"N = {n:>13_}  S(N) = {mp.nstr(exacto, 30)}  double = {float(exacto)!r}")
    # Comprobación cruzada para N pequeño con suma directa en alta precisión
    directa = sum(mpf(1) / mpf(k) ** 2 for k in range(1, 1001))
    assert abs(directa - basilea(1000)) < mpf(10) ** -50, "forma cerrada != suma directa"
    print("Comprobación cruzada N=1000 (suma directa vs forma cerrada): OK")
