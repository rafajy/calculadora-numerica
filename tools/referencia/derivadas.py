"""Genera core/src/testFixtures/resources/referencias/derivadas.csv: derivadas de referencia (mpmath, 60 dígitos, redondeadas a
double) de funciones de uso común, para comprobar los métodos de derivación numérica de `core/deriv`. Cada línea es
`expresion;x;orden;valor`; la expresión se escribe en el lenguaje de la calculadora (la prueba la compila con `CompiladorReal`) y aquí
se define la MISMA función en mpmath. La derivada se calcula con `mpmath.diff` a 60 dígitos y se comprueba contra una segunda
precisión (80 dígitos): si no coinciden en 40 dígitos, el script falla (la referencia no puede depender de un método fiable «a medias»).

Incluye la función de Squire y Trapp, «Using complex variables to estimate derivatives of real functions», *SIAM Review* 40(1),
1998: f(x) = eˣ / √(sin³x + cos³x), que ellos derivan en x = π/4 (aquí también en x = 1,5).

Uso:  tools/referencia/.venv/bin/python tools/referencia/derivadas.py
"""
import pathlib

from mpmath import mp, mpf

CASOS = [
    # (expresión de la calculadora, función mpmath, [x...], [órdenes...])
    ("sin(x)", lambda x: mp.sin(x), [0.0, 1.0, 2.5], [1, 2, 3, 4]),
    ("cos(x)", lambda x: mp.cos(x), [1.0], [1, 2, 3, 4]),
    ("exp(x)", lambda x: mp.exp(x), [1.0], [1, 2, 3, 4]),
    ("x^3", lambda x: x**3, [2.0], [1, 2, 3]),
    ("x^4", lambda x: x**4, [1.5], [1, 2, 3, 4]),
    ("1/x", lambda x: 1 / x, [2.0], [1, 2, 3, 4]),
    ("1/x", lambda x: 1 / x, [0.001], [1]),
    ("ln(x)", lambda x: mp.log(x), [2.0], [1, 2, 3, 4]),
    ("atan(x)", lambda x: mp.atan(x), [0.5], [1, 2, 3]),
    ("sqrt(x)", lambda x: mp.sqrt(x), [4.0], [1, 2, 3]),
    ("tanh(x)", lambda x: mp.tanh(x), [0.3], [1, 2, 3, 4]),
    ("x*sin(x)", lambda x: x * mp.sin(x), [3.0], [1, 2, 3, 4]),
    ("exp(-x^2)", lambda x: mp.exp(-x * x), [0.5], [1, 2, 3, 4]),
    ("1/(1+x^2)", lambda x: 1 / (1 + x * x), [1.0], [1, 2, 3, 4]),
    ("x^x", lambda x: x**x, [2.0], [1, 2]),
    ("exp(x)/sqrt(sin(x)^3+cos(x)^3)", lambda x: mp.exp(x) / mp.sqrt(mp.sin(x) ** 3 + mp.cos(x) ** 3), [1.5, 0.7853981633974483], [1, 2]),
]


def derivada(f, x, n, dps):
    mp.dps = dps
    return mp.diff(f, mpf(x), n)


def main():
    salida = pathlib.Path(__file__).resolve().parents[2] / "core/src/testFixtures/resources/referencias/derivadas.csv"
    lineas = []
    for expresion, f, xs, ordenes in CASOS:
        for x in xs:
            for n in ordenes:
                a = derivada(f, x, n, 60)
                b = derivada(f, x, n, 80)
                mp.dps = 60
                if abs(a - b) > abs(a) * mpf(10) ** -40 + mpf(10) ** -45:
                    raise SystemExit(f"la referencia de {expresion} en {x}, orden {n} no es estable: {a} frente a {b}")
                lineas.append(f"{expresion};{x!r};{n};{float(a)!r}")
    salida.write_text("\n".join(lineas) + "\n", encoding="utf-8")
    print(f"{len(lineas)} referencias en {salida}")


if __name__ == "__main__":
    main()
