"""Genera core/src/testFixtures/resources/referencias/tabla_exacta.csv: sin, cos y tan de k·π/12 para k de -24 a 48
(más de tres vueltas), correctamente redondeados a double. Se usan como oráculo de TablaExacta en radianes
(`sin(k*pi/12)`) y en grados (`sin(15*k)`).

Los valores exactos son 0 o de magnitud >= 0,2588: todo |valor| < 1e-40 es un cero de redondeo de mpmath.
`tan` en los múltiplos impares de π/2 (k mod 12 = 6) es un polo y se escribe `polo`.

Uso:  tools/referencia/.venv/bin/python tools/referencia/tabla_exacta.py
"""
import pathlib

import mpmath
from mpmath import mp, mpf

mp.dps = 60


def plano(x):
    return 0.0 if abs(x) < mpf(10) ** -40 else float(x)


def main():
    filas = []
    for k in range(-24, 49):
        a = mp.pi * k / 12
        s, c = plano(mp.sin(a)), plano(mp.cos(a))
        t = "polo" if k % 12 == 6 else repr(plano(mp.tan(a)))
        filas.append(f"{k};{s!r};{c!r};{t}")
    destino = pathlib.Path(__file__).resolve().parents[2] / "core/src/testFixtures/resources/referencias/tabla_exacta.csv"
    destino.write_text("\n".join(filas) + "\n", encoding="utf-8")
    print(f"mpmath {mpmath.__version__}: {len(filas)} filas en {destino}")


if __name__ == "__main__":
    main()
