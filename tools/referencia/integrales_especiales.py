"""Genera tres archivos de referencias (mpmath, 60 dígitos, redondeadas a double) para los casos especiales de integración 1D (SPEC §6):

  core/src/main/resources/referencias/impropias.csv              expresion;a;b;valor        (a o b pueden ser `inf` / `-inf`)
  core/src/testFixtures/resources/referencias/singulares.csv       expresion;a;b;valor        (singularidades integrables en un extremo)
  core/src/testFixtures/resources/referencias/oscilatorias.csv     expresion;a;b;omega;tipo;valor   (∫ f(x)·sin(ωx) o f(x)·cos(ωx))
  core/src/testFixtures/resources/referencias/valor_principal.csv  expresion;a;b;c;valor      (valor principal de Cauchy de ∫ g(x)/(x − c) dx)

La expresión es la de la calculadora (la prueba la compila con `CompiladorReal`) y aquí se define la MISMA función en mpmath. Cada valor se calcula
con `mpmath.quad` partiendo en los puntos singulares o de quiebro y se contrasta con 80 dígitos. El valor principal se calcula con la fórmula
RESTADA ∫ (g(x) − g(c))/(x − c) dx + g(c)·ln((b − c)/(c − a)), distinta de la simétrica que usa `ValorPrincipal.kt`.

Uso:  tools/referencia/.venv/bin/python tools/referencia/integrales_especiales.py
"""
import math
import pathlib

from mpmath import mp, mpf, inf, quad

RAIZ = pathlib.Path(__file__).resolve().parents[2] / "core/src/testFixtures/resources/referencias"
# impropias.csv la usa también la autoverificación de la app (21E): va en los recursos de :core
PRINCIPAL = pathlib.Path(__file__).resolve().parents[2] / "core/src/main/resources/referencias"

IMPROPIAS = [
    ("exp(-x^2)", lambda x: mp.exp(-x * x), -inf, inf, [0]),
    ("1/(1+x^2)", lambda x: 1 / (1 + x * x), -inf, inf, [0]),
    ("exp(-x)", lambda x: mp.exp(-x), 0, inf, []),
    ("1/(1+x^2)", lambda x: 1 / (1 + x * x), 0, inf, []),
    ("x*exp(-x)", lambda x: x * mp.exp(-x), 0, inf, []),
    ("exp(-x^2/2)", lambda x: mp.exp(-x * x / 2), -inf, inf, [0]),
    ("1/(1+x)^2", lambda x: 1 / (1 + x) ** 2, 0, inf, []),
    ("1/x^2", lambda x: 1 / x**2, 1, inf, []),
    ("exp(-abs(x))", lambda x: mp.exp(-abs(x)), -inf, inf, [0]),
    ("1/(x^2+4)", lambda x: 1 / (x * x + 4), -inf, inf, [0]),
    ("x^2*exp(-x)", lambda x: x * x * mp.exp(-x), 0, inf, []),
    ("exp(-x)*cos(x)", lambda x: mp.exp(-x) * mp.cos(x), 0, inf, []),
    ("exp(x)", lambda x: mp.exp(x), -inf, 0, []),
    ("1/(1+x^4)", lambda x: 1 / (1 + x**4), -inf, inf, [0]),
    ("exp(-x^2)*cos(3*x)", lambda x: mp.exp(-x * x) * mp.cos(3 * x), -inf, inf, [0]),
]

# Las singularidades en un extremo NO se calculan con mp.quad (que ni a 80 dígitos pasa de 1e-8 en x^(-0,9)): todas tienen forma cerrada.
# (expresión, a, b, valor exacto en mpmath)
SINGULARES = [
    ("1/sqrt(x)", 0, 1, lambda: mpf(2)),
    ("ln(x)", 0, 1, lambda: mpf(-1)),
    ("1/sqrt(1-x^2)", -1, 1, lambda: mp.pi),
    ("x^(-0.9)", 0, 1, lambda: mpf(10)),
    ("ln(x)*ln(1-x)", 0, 1, lambda: 2 - mp.pi**2 / 6),
    ("sqrt(x)*ln(x)", 0, 1, lambda: -mpf(4) / 9),
    ("1/sqrt(x*(1-x))", 0, 1, lambda: mp.pi),
    ("ln(sin(x))", 0, math.pi / 2, lambda: -mp.pi / 2 * mp.log(2)),
    ("1/sqrt(abs(x))", -1, 1, lambda: mpf(4)),
    ("x^(-1/3)", 0, 2, lambda: mpf(3) / 2 * mpf(2) ** (mpf(2) / 3)),
    ("sin(x)/x", 0, 10, lambda: mp.si(10)),
    ("exp(-x)/sqrt(x)", 0, 5, lambda: mp.sqrt(mp.pi) * mp.erf(mp.sqrt(5))),
]

# (expresión de f, función mpmath, a, b, ω, tipo)
OSCILATORIAS = [
    ("1", lambda x: mpf(1), 0, 1, 100, "coseno"),
    ("1", lambda x: mpf(1), 0, 1, 100, "seno"),
    ("x^2", lambda x: x * x, 0, 2, 50, "seno"),
    ("exp(x)", lambda x: mp.exp(x), 0, 1, 50, "coseno"),
    ("exp(x)", lambda x: mp.exp(x), 0, 1, 1000, "seno"),
    ("1/(1+x^2)", lambda x: 1 / (1 + x * x), 0, 3, 200, "coseno"),
    ("sqrt(x+1)", lambda x: mp.sqrt(x + 1), 0, 4, 30, "seno"),
    ("ln(1+x)", lambda x: mp.log(1 + x), 0, 2, 500, "coseno"),
    ("exp(-x^2)", lambda x: mp.exp(-x * x), -2, 2, 20, "coseno"),
    ("cos(x)", lambda x: mp.cos(x), 0, 3, 1000, "seno"),
    ("1/(1+x)", lambda x: 1 / (1 + x), 0, 1, 10000, "coseno"),
    ("x", lambda x: x, 0, 1, 1e-3, "seno"),
    ("exp(x)", lambda x: mp.exp(x), 0, 1, 0.01, "coseno"),
    ("sin(x)", lambda x: mp.sin(x), 0, 3, 100, "seno"),
]

# (expresión de g, función mpmath, a, b, c)
PRINCIPALES = [
    ("1", lambda x: mpf(1), -1, 2, 0),
    ("exp(x)", lambda x: mp.exp(x), -1, 1, 0),
    ("sin(x)", lambda x: mp.sin(x), 0, 3, 1),
    ("x^2+1", lambda x: x * x + 1, -2, 3, 0.5),
    ("cos(x)", lambda x: mp.cos(x), -1, 4, 0),
    ("1/(2+x)", lambda x: 1 / (2 + x), -1, 1, 0),
    ("exp(-x^2)", lambda x: mp.exp(-x * x), -3, 2, 0.25),
    ("x", lambda x: x, -1, 1, 0.3),
    ("sqrt(x+2)", lambda x: mp.sqrt(x + 2), -1, 3, 1),
]


def valor(f, a, b, quiebros, dps):
    mp.dps = dps
    puntos = [mpf(a)] + [mpf(q) for q in quiebros if a < q < b] + [mpf(b)]
    return quad(f, puntos, maxdegree=10)


def periodos(a, b, omega, extra=()):
    """Puntos de partida de [a, b] en cada medio periodo de sin/cos(ωx): mpmath integra bien las oscilaciones por tramos."""
    n = int((b - a) * omega / math.pi) + 1
    paso = (b - a) / max(n, 1)
    return [a + k * paso for k in range(1, n)]


def estable(x, y, nombre):
    if abs(x - y) > abs(x) * mpf(10) ** -30 + mpf(10) ** -33:
        raise SystemExit(f"la referencia de {nombre} no es estable: {x} frente a {y}")


def texto(v):
    if v == inf:
        return "inf"
    if v == -inf:
        return "-inf"
    return repr(float(v))


def principal(g, a, b, c, dps):
    mp.dps = dps
    a, b, c = mpf(a), mpf(b), mpf(c)
    gc = g(c)
    parte = quad(lambda x: (g(x) - gc) / (x - c), [a, c, b], maxdegree=10)
    return parte + gc * mp.log((b - c) / (c - a))


def main():
    lineas = []
    for expr, f, a, b, q in IMPROPIAS:
        x = valor(f, a, b, q, 60)
        estable(x, valor(f, a, b, q, 80), expr)
        mp.dps = 60
        lineas.append(f"{expr};{texto(a)};{texto(b)};{float(x)!r}")
    (PRINCIPAL / "impropias.csv").write_text("\n".join(lineas) + "\n", encoding="utf-8")
    lineas = []
    mp.dps = 60
    for expr, a, b, exacto in SINGULARES:
        lineas.append(f"{expr};{a!r};{b!r};{float(exacto())!r}")
    (RAIZ / "singulares.csv").write_text("\n".join(lineas) + "\n", encoding="utf-8")
    lineas = []
    for expr, f, a, b, omega, tipo in OSCILATORIAS:
        trig = (lambda t: mp.sin(t)) if tipo == "seno" else (lambda t: mp.cos(t))
        h = lambda x, f=f, trig=trig, omega=omega: f(x) * trig(omega * x)
        q = periodos(a, b, omega)
        x = valor(h, a, b, q, 60)
        estable(x, valor(h, a, b, q, 80), f"{expr}·{tipo}({omega}x)")
        mp.dps = 60
        lineas.append(f"{expr};{a!r};{b!r};{float(omega)!r};{tipo};{float(x)!r}")
    (RAIZ / "oscilatorias.csv").write_text("\n".join(lineas) + "\n", encoding="utf-8")
    lineas = []
    for expr, g, a, b, c in PRINCIPALES:
        x = principal(g, a, b, c, 60)
        estable(x, principal(g, a, b, c, 80), f"VP {expr}/(x-{c})")
        mp.dps = 60
        lineas.append(f"{expr};{a!r};{b!r};{c!r};{float(x)!r}")
    (RAIZ / "valor_principal.csv").write_text("\n".join(lineas) + "\n", encoding="utf-8")
    print("referencias escritas en", RAIZ)


if __name__ == "__main__":
    main()
