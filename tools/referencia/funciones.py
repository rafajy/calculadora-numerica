"""Genera core/src/testFixtures/resources/referencias/funciones.csv: valores de referencia de las funciones
del lenguaje de expresiones (SPEC §3), correctamente redondeados a double con mpmath a 60 dígitos.

Cada línea es `expresion;esperado`; la prueba FuncionesReferenciaTest evalúa la expresión con el
intérprete y la compara en ulps. Los argumentos se interpretan como los mismos doubles que lee Kotlin.

Uso:  tools/referencia/.venv/bin/python tools/referencia/funciones.py
"""
import math
import pathlib

import mpmath
from mpmath import mp, mpf

mp.dps = 60

# (nombre, [argumentos como texto])  -> la expresión es nombre(arg1, arg2...)
CASOS = []


def caso(nombre, *argumentos_por_caso):
    for args in argumentos_por_caso:
        CASOS.append((nombre, args if isinstance(args, tuple) else (args,)))


caso("sin", "0.5", "1", "10", "1e-10", "1e6", "-2", "100", "3.141592653589793")
caso("cos", "0.5", "1", "10", "1e-10", "1e6", "3", "1.5707963267948966")
caso("tan", "0.5", "1", "1.5", "10", "-1", "1e-10")
caso("asin", "0.5", "1e-10", "-0.9", "1", "0.999999")
caso("acos", "0.5", "-0.3", "1", "-1", "1e-10")
caso("atan", "0.5", "1e-10", "100", "-3", "1e10")
caso("atan2", ("1", "2"), ("-1", "2"), ("1", "-2"), ("-1", "-2"), ("0", "-1"), ("3", "0"), ("1e-10", "1e10"))
caso("sinh", "0.5", "1e-10", "10", "-3", "700")
caso("cosh", "0.5", "10", "-3", "1e-10", "700")
caso("tanh", "0.5", "1e-10", "10", "-3", "25")
caso("asinh", "0.5", "1e-10", "10", "-3", "1e10", "-1e-5", "1e-300")
caso("acosh", "1.5", "1", "10", "1e10", "1.0000001")
caso("atanh", "0.5", "1e-10", "-0.9", "0.999999", "1e-300")
caso("exp", "1", "-20", "100", "1e-10", "709", "-745", "0")
caso("ln", "2", "0.5", "1e-10", "1e300", "1.0000001", "1")
caso("log", "100", "3", "0.001", "12345.678", ("8", "2"), ("1000", "10"), ("5", "3"), ("0.25", "2"),
     ("1e-5", "10"), ("2", "0.5"), ("81", "3"), ("1024", "2"))
caso("log2", "8", "10", "0.1", "1e300", "1", "1024")
caso("sqrt", "2", "1e-300", "1e300", "0.5", "144", "0")
caso("cbrt", "2", "27", "-8", "1e-300", "0.001")
caso("hypot", ("3", "4"), ("1e200", "1e200"), ("1e-200", "1e-200"), ("1", "1e-20"), ("5", "12"))
caso("root", ("27", "3"), ("16", "4"), ("-8", "3"), ("2", "5"), ("1e10", "10"), ("32", "5"), ("0.001", "3"),
     ("1024", "10"), ("2", "2"))
caso("pow", ("2", "10"), ("2", "0.5"), ("10", "-7.5"), ("-2", "3"), ("0.1", "3"), ("7", "-2"), ("0", "0"),
     ("1.0000001", "1e7"))
caso("fact", "0", "1", "5", "10", "20", "50", "100", "170")
caso("nCr", ("60", "30"), ("5", "2"), ("1000", "500"), ("10", "0"), ("52", "5"), ("100", "50"), ("20", "20"))
caso("nPr", ("10", "3"), ("20", "20"), ("100", "5"), ("5", "0"))


def semirredondeo_lejos_de_cero(x):
    r = math.floor(abs(x))
    return math.copysign(r + 1 if abs(x) - r >= 0.5 else r, x)


def fmod_floor(a, b):
    r = math.fmod(a, b)
    return r + b if r != 0 and (r < 0) != (b < 0) else r


def valor(nombre, args):
    a = [float(x) for x in args]
    m = [mpf(x) for x in a]
    if nombre == "cbrt":  # raíz cúbica REAL: mp.cbrt de un negativo da la raíz principal (compleja)
        return -mp.cbrt(-m[0]) if m[0] < 0 else mp.cbrt(m[0])
    if nombre in ("sin", "cos", "tan", "asin", "acos", "atan", "sinh", "cosh", "tanh", "asinh", "acosh", "atanh", "exp", "sqrt"):
        return getattr(mp, nombre)(m[0])
    if nombre == "atan2":
        return mp.atan2(m[0], m[1])
    if nombre == "ln":
        return mp.log(m[0])
    if nombre == "log":
        return mp.log10(m[0]) if len(m) == 1 else mp.log(m[0]) / mp.log(m[1])
    if nombre == "log2":
        return mp.log(m[0], 2)
    if nombre == "hypot":
        return mp.sqrt(m[0] ** 2 + m[1] ** 2)
    if nombre == "root":
        x, n = m
        return -mp.root(-x, int(n)) if x < 0 else mp.root(x, int(n))
    if nombre == "pow":
        return mp.power(m[0], m[1])
    if nombre == "fact":
        return mp.factorial(int(a[0]))
    if nombre == "nCr":
        return mp.binomial(int(a[0]), int(a[1]))
    if nombre == "nPr":
        return mp.ff(int(a[0]), int(a[1]))
    raise ValueError(nombre)


def main():
    filas = []
    for nombre, args in CASOS:
        esperado = float(valor(nombre, args))
        filas.append(f"{nombre}({', '.join(args)});{esperado!r}")
    # Funciones de redondeo y de resto: aritmética exacta de IEEE, calculadas con Python.
    for x in ("2.5", "-2.5", "0.49999999999999994", "3.7", "-3.7", "1e15", "-0.5", "2.4999999999999996"):
        v = float(x)
        filas.append(f"round({x});{semirredondeo_lejos_de_cero(v)!r}")
        filas.append(f"floor({x});{float(math.floor(v))!r}")
        filas.append(f"ceil({x});{float(math.ceil(v))!r}")
        filas.append(f"trunc({x});{float(math.trunc(v))!r}")
    for a, b in (("-7", "3"), ("7", "-3"), ("7.5", "2"), ("-7.5", "2"), ("5", "5"), ("0.3", "0.1"), ("1e20", "3"), ("-1", "3")):
        fa, fb = float(a), float(b)
        filas.append(f"mod({a}, {b});{fmod_floor(fa, fb)!r}")
        filas.append(f"rem({a}, {b});{math.fmod(fa, fb)!r}")
    destino = pathlib.Path(__file__).resolve().parents[2] / "core/src/testFixtures/resources/referencias/funciones.csv"
    destino.parent.mkdir(parents=True, exist_ok=True)
    destino.write_text("\n".join(filas) + "\n", encoding="utf-8")
    print(f"mpmath {mpmath.__version__}: {len(filas)} casos escritos en {destino}")


if __name__ == "__main__":
    main()
