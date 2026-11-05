"""Genera core/src/testFixtures/resources/referencias/complejas.csv: valores de referencia de las funciones
elementales COMPLEJAS con mpmath (60 dígitos), correctamente redondeados a double.

Cada línea: `funcion;re;im;reEsperado;imEsperado`. Las entradas se dan como doubles, incluida la parte imaginaria
`-0.0`/`0.0`: un cero con signo elige el lado del corte de rama (convención de Kahan/C99: +0 = lado superior).

mpmath no distingue -0 de +0, así que para una entrada con parte imaginaria cero se calcula f(x) exacto y, si
el resultado depende del lado (hay corte), también f(x ± i·1e-250): el valor del lado correspondiente.

Uso:  tools/referencia/.venv/bin/python tools/referencia/complejas.py
"""
import math
import pathlib

import mpmath
from mpmath import mp, mpc, mpf

mp.dps = 60

FUNCIONES = {
    "sqrt": mp.sqrt, "exp": mp.exp, "ln": mp.log,
    "sin": mp.sin, "cos": mp.cos, "tan": mp.tan,
    "sinh": mp.sinh, "cosh": mp.cosh, "tanh": mp.tanh,
    "asin": mp.asin, "acos": mp.acos, "atan": mp.atan,
    "asinh": mp.asinh, "acosh": mp.acosh, "atanh": mp.atanh,
}

RES = [-3.0, -1.5, -1.0, -0.5, -1e-8, -0.0, 0.0, 1e-8, 0.5, 1.0, 1.5, 3.0]
IMS = [-2.0, -0.7, -1e-8, -0.0, 0.0, 1e-8, 0.7, 2.0]
EXTRAS = [  # magnitudes extremas y puntos de la circunferencia unidad
    (1e10, 1e10), (-1e10, 1e-10), (1e-10, 1e-10), (1e150, 1e150), (1e-150, -1e-150), (1e200, 1.0),
    (0.6, 0.8), (-0.6, 0.8), (3.0, 4.0), (-3.0, -4.0), (30.0, 0.0), (-30.0, -0.0), (1e-20, 0.0), (0.0, 1e-20),
]
TOPE = 1.7e308


def digitos(re, im):
    """60 dígitos bastan salvo en magnitudes extremas, donde la cancelación se come hasta 300 cifras."""
    pequenos = [abs(v) for v in (re, im) if v != 0.0]
    extremo = any(v > 1e100 or v < 1e-100 for v in pequenos)
    return 500 if extremo else 60


def valor_mp(f, re, im):
    """Referencia con la rama que corresponde a (re, im), incluyendo el cero con signo de cada componente.

    Si una componente de la entrada es cero, se prueba también f(z + i·1e-250·signo) (o con la parte real
    perturbada): si el resultado cambia en más de 1e-60, el corte de rama pasa por ahí y el valor correcto es
    el del lado que indica el signo del cero. Un cambio menor es ruido (p. ej. en ±1, donde crece como la
    raíz de la perturbación) y se descarta: vale el resultado exacto.
    """
    mp.dps = digitos(re, im)
    if re == 0.0 and im == 0.0 and math.copysign(1.0, im) < 0:
        # En z = 0 no hay perturbación que decida el signo: vale la simetría conjugada f(z̄) = conj f(z)
        # (la que fija C99 para cacosh(0 − 0i) = 0 − iπ/2).
        w = f(mpc(0, 0))
        return mpc(w.real, -w.imag)
    w = f(mpc(mpf(re), mpf(im)))
    if not (mp.isfinite(w.real) and mp.isfinite(w.imag)):
        raise ZeroDivisionError("polo")  # el valor exacto no es finito: la fila se omite
    umbral = mpf(10) ** -60
    perturbaciones = []
    if im == 0.0 and re != 0.0:
        perturbaciones.append(mpc(mpf(re), mpf(math.copysign(1e-250, im))))
    if re == 0.0 and im != 0.0:
        perturbaciones.append(mpc(mpf(math.copysign(1e-250, re)), mpf(im)))
    for z in perturbaciones:
        wp = f(z)
        if abs(wp.imag - w.imag) > umbral or abs(wp.real - w.real) > umbral:
            return wp  # el resultado depende del lado: hay un corte de rama
    return w


BASES = [(-8.0, 0.0), (-8.0, -0.0), (1.0, 1.0), (0.0, 1.0), (-1.0, 0.0), (2.0, -3.0), (0.5, 0.5), (-2.0, -0.0), (3.0, 0.0), (0.0, -2.0), (1e-3, 1e-3)]
EXPONENTES = [(0.5, 0.0), (0.3333333333333333, 0.0), (2.0, 0.0), (-1.0, 0.0), (0.0, 1.0), (1.0, 1.0), (-0.5, 2.0), (3.0, 0.0), (10.0, 0.0), (0.25, -0.5)]


def potencias():
    """z^w (rama principal: exp(w·ln z)) con los doubles exactos de entrada; z con -0.0/0.0 elige el lado del corte."""
    filas = []
    for (a, b) in BASES:
        for (c, d) in EXPONENTES:
            if a == 0.0 and b == 0.0:
                continue
            w = mpc(mpf(c), mpf(d))
            r = mp.power(mpc(mpf(a), mpf(b)), w)
            if b == 0.0 and a < 0:  # corte de ln: el lado lo da el signo del cero
                r = mp.power(mpc(mpf(a), mpf(math.copysign(1e-250, b))), w)
            x, y = float(r.real), float(r.imag)
            if not (math.isfinite(x) and math.isfinite(y)):
                continue
            x = 0.0 if abs(x) < 1e-40 else x  # ruido de la precisión: el valor exacto es 0
            y = 0.0 if abs(y) < 1e-40 else y
            filas.append(f"pow;{a!r};{b!r};{c!r};{d!r};{x!r};{y!r}")
    return filas


def main():
    puntos = [(r, i) for r in RES for i in IMS] + EXTRAS
    filas = []
    for nombre, f in FUNCIONES.items():
        for re, im in puntos:
            try:
                w = valor_mp(f, re, im)
                a, b = float(w.real), float(w.imag)
            except (ZeroDivisionError, ValueError, OverflowError):
                continue
            if not (math.isfinite(a) and math.isfinite(b)) or abs(a) > TOPE or abs(b) > TOPE:
                continue  # polo o desbordamiento: la prueba comprueba aparte que se informa con un error
            # ruido de la precisión (≈ 10^-dps): el valor exacto de esa componente es 0
            corte = 10.0 ** -(digitos(re, im) - 20)
            if abs(a) < corte:
                a = 0.0
            if abs(b) < corte:
                b = 0.0
            filas.append(f"{nombre};{re!r};{im!r};{a!r};{b!r}")
    destino = pathlib.Path(__file__).resolve().parents[2] / "core/src/testFixtures/resources/referencias/complejas.csv"
    destino.write_text("\n".join(filas) + "\n", encoding="utf-8")
    print(f"mpmath {mpmath.__version__}: {len(filas)} casos escritos en {destino}")
    pot = potencias()
    destino2 = destino.parent / "potencias_complejas.csv"
    destino2.write_text("\n".join(pot) + "\n", encoding="utf-8")
    print(f"{len(pot)} potencias complejas en {destino2}")


if __name__ == "__main__":
    main()
