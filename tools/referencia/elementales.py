"""Referencias de funciones elementales (correctamente redondeadas a double) para CoreEnDispositivoTest.

Uso:  tools/referencia/.venv/bin/python tools/referencia/elementales.py
"""
import mpmath
from mpmath import mp, mpf

mp.dps = 60

CASOS = [
    ("sin(1)", lambda: mp.sin(1)),
    ("cos(1)", lambda: mp.cos(1)),
    ("tan(1)", lambda: mp.tan(1)),
    ("atan(1)", lambda: mp.atan(1)),
    ("exp(1)", lambda: mp.e),
    ("exp(-20)", lambda: mp.exp(-20)),
    ("ln(2)", lambda: mp.log(2)),
    ("log10(3)", lambda: mp.log10(3)),
    ("pow(2, 0.5)", lambda: mp.sqrt(2)),
    ("pow(10, -7.5)", lambda: mpf(10) ** mpf("-7.5")),
    ("sinh(1)", lambda: mp.sinh(1)),
    ("cbrt(2)", lambda: mp.cbrt(2)),
    ("sin(1e6)", lambda: mp.sin(mpf(10) ** 6)),
]

if __name__ == "__main__":
    print(f"mpmath {mpmath.__version__}, dps={mp.dps}")
    for nombre, f in CASOS:
        print(f"{nombre:16s} = {float(f())!r}")
