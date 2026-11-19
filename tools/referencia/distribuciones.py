"""Referencias de la fase 21K: las diez distribuciones nuevas con mpmath a 50 dígitos, sin usar el motor de la app.

Escribe core/src/test/resources/referencias/distribuciones.csv con dos tipos de fila (separador «;»):
  P;dist;parámetros (separados por «,»);x;densidad o P(X = x);F(x);P(X > x)
  Q;dist;parámetros;p;cuantil (continuas: F(q) = p, resuelto a 50 dígitos; discretas: el menor k con F(k) ≥ p)

Convenios (los de la app): exponencial con tasa λ; gamma (k, θ) con θ de escala; Weibull (k, λ) con λ de escala; lognormal (μ, σ) del logaritmo;
geométrica y binomial negativa cuentan los FRACASOS antes del primer (r-ésimo) éxito; hipergeométrica (N, K, n) = población, éxitos en ella,
extracciones. Uso: tools/referencia/.venv/bin/python tools/referencia/distribuciones.py
"""
import os
from mpmath import mp, mpf, gammainc, betainc, erfc, sqrt, exp, log, gamma, beta, binomial, expm1, log1p

mp.dps = 50
SALIDA = os.path.join(os.path.dirname(__file__), "..", "..", "core", "src", "test", "resources", "referencias", "distribuciones.csv")


def phi(z):
    return erfc(-z / sqrt(2)) / 2


# cada distribución: (pdf, cdf, sf) en mpmath
def unif(a, b):
    return (lambda x: mpf(1) / (b - a) if a <= x <= b else mpf(0),
            lambda x: mpf(0) if x <= a else (mpf(1) if x >= b else (x - a) / (b - a)),
            lambda x: mpf(1) if x <= a else (mpf(0) if x >= b else (b - x) / (b - a)))


def expo(l):
    return (lambda x: l * exp(-l * x) if x >= 0 else mpf(0), lambda x: -expm1(-l * x) if x > 0 else mpf(0), lambda x: exp(-l * x) if x > 0 else mpf(1))


def gam(k, t):
    return (lambda x: x ** (k - 1) * exp(-x / t) / (gamma(k) * t ** k) if x > 0 else mpf(0),
            lambda x: gammainc(k, 0, x / t, regularized=True) if x > 0 else mpf(0),
            lambda x: gammainc(k, x / t, mp.inf, regularized=True) if x > 0 else mpf(1))


def bet(a, b):
    return (lambda x: x ** (a - 1) * (1 - x) ** (b - 1) / beta(a, b) if 0 < x < 1 else mpf(0),
            lambda x: betainc(a, b, 0, x, regularized=True),
            lambda x: betainc(a, b, x, 1, regularized=True))


def fdist(d1, d2):
    def pdf(x):
        if x <= 0:
            return mpf(0)
        return sqrt((d1 * x) ** d1 * d2 ** d2 / (d1 * x + d2) ** (d1 + d2)) / (x * beta(d1 / 2, d2 / 2))
    return (pdf, lambda x: betainc(d1 / 2, d2 / 2, 0, d1 * x / (d1 * x + d2), regularized=True) if x > 0 else mpf(0),
            lambda x: betainc(d2 / 2, d1 / 2, 0, d2 / (d1 * x + d2), regularized=True) if x > 0 else mpf(1))


def logn(mu, s):
    return (lambda x: exp(-(log(x) - mu) ** 2 / (2 * s * s)) / (x * s * sqrt(2 * mp.pi)) if x > 0 else mpf(0),
            lambda x: phi((log(x) - mu) / s) if x > 0 else mpf(0),
            lambda x: phi(-(log(x) - mu) / s) if x > 0 else mpf(1))


def weib(k, l):
    return (lambda x: k / l * (x / l) ** (k - 1) * exp(-(x / l) ** k) if x > 0 else mpf(0),
            lambda x: -expm1(-(x / l) ** k) if x > 0 else mpf(0),
            lambda x: exp(-(x / l) ** k) if x > 0 else mpf(1))


def geo(p):
    pmf = lambda k: p * (1 - p) ** k if k >= 0 else mpf(0)
    return (pmf, lambda k: -expm1((k + 1) * log1p(-p)) if k >= 0 else mpf(0), lambda k: (1 - p) ** (k + 1) if k >= 0 else mpf(1))


def hyge(N, K, n):
    lo, hi = max(0, n + K - N), min(n, K)
    pmf = lambda k: binomial(K, k) * binomial(N - K, n - k) / binomial(N, n) if lo <= k <= hi else mpf(0)
    return (pmf, lambda k: sum(pmf(j) for j in range(lo, int(k) + 1)), lambda k: sum(pmf(j) for j in range(int(k) + 1, hi + 1)))


def nbin(r, p):
    pmf = lambda k: gamma(k + r) / (gamma(k + 1) * gamma(r)) * p ** r * (1 - p) ** k if k >= 0 else mpf(0)
    return (pmf, lambda k: betainc(r, k + 1, 0, p, regularized=True) if k >= 0 else mpf(0),
            lambda k: betainc(r, k + 1, p, 1, regularized=True) if k >= 0 else mpf(1))


CASOS = [
    # nombre, parámetros, constructor, discreta, puntos x, probabilidades p, soporte para el cuantil
    ("unif", (-1, 3), unif, False, [-0.5, 0, 2.9], [0.01, 0.5, 0.99]),
    ("exp", (0.5,), expo, False, [1e-10, 0.3, 2, 40], [1e-10, 0.1, 0.5, 0.999999]),
    ("exp", (3e7,), expo, False, [1e-9, 2e-7], [0.25, 0.9]),
    ("gamma", (0.5, 2), gam, False, [1e-6, 0.4, 3, 30], [1e-6, 0.2, 0.5, 0.99]),
    ("gamma", (3, 1.5), gam, False, [0.1, 4.5, 60], [0.001, 0.5, 0.999999]),
    ("gamma", (50, 0.1), gam, False, [3.5, 5, 7.5], [0.05, 0.5, 0.95]),
    ("beta", (0.5, 0.5), bet, False, [1e-8, 0.3, 0.999], [0.001, 0.5, 0.9]),
    ("beta", (2, 5), bet, False, [0.05, 0.25, 0.9], [0.01, 0.4, 0.999]),
    ("beta", (30, 0.7), bet, False, [0.9, 0.99, 0.9999], [0.05, 0.5, 0.95]),
    ("f", (1, 1), fdist, False, [0.01, 1, 100], [0.1, 0.5, 0.9]),
    ("f", (3, 10), fdist, False, [0.2, 1.5, 6.55], [0.001, 0.5, 0.95, 0.99]),
    ("f", (12, 40), fdist, False, [0.5, 2, 8], [0.05, 0.95, 0.999]),
    ("f", (100, 7), fdist, False, [0.8, 3, 50], [0.3, 0.9]),
    ("logn", (0, 1), logn, False, [0.05, 1, 20], [0.01, 0.5, 0.999]),
    ("logn", (2, 0.25), logn, False, [5, 7.4, 15], [0.1, 0.9]),
    ("weibull", (0.7, 2), weib, False, [1e-4, 1, 25], [0.001, 0.5, 0.999]),
    ("weibull", (3.5, 1.2), weib, False, [0.3, 1.1, 2.5], [0.2, 0.8]),
    ("geo", (0.3,), geo, True, [0, 3, 20], [0.1, 0.5, 0.99]),
    ("geo", (0.002,), geo, True, [0, 100, 1500], [0.5, 0.999]),
    ("hyge", (50, 12, 10), hyge, True, [0, 2, 5, 10], [0.05, 0.5, 0.95]),
    ("hyge", (1000, 300, 100), hyge, True, [10, 30, 50], [0.01, 0.5, 0.99]),
    ("nbin", (3, 0.4), nbin, True, [0, 4, 20], [0.1, 0.5, 0.95]),
    ("nbin", (2.5, 0.7), nbin, True, [0, 1, 12], [0.3, 0.99]),
]


def cuantil_discreto(cdf, p):
    k = 0
    while cdf(k) < p:
        k += 1
    return k


def main():
    filas = []
    for nombre, par, ctor, discreta, xs, ps in CASOS:
        pm = tuple(v if isinstance(v, int) and nombre == "hyge" else mpf(str(v)) for v in par)
        pdf, cdf, sf = ctor(*pm)
        ptxt = ",".join(str(v) for v in par)
        for x in xs:
            xm = mpf(str(x))
            filas.append("P;%s;%s;%s;%s;%s;%s" % (nombre, ptxt, x, mp.nstr(pdf(xm), 25), mp.nstr(cdf(xm), 25), mp.nstr(sf(xm), 25)))
        for p in ps:
            if discreta:
                q = cuantil_discreto(cdf, mpf(str(p)))
                filas.append("Q;%s;%s;%s;%d" % (nombre, ptxt, p, q))
            else:
                # bisección en un soporte amplio (a 50 dígitos), en la cola por la que no hay cancelación
                pp = mpf(str(p))
                lo = pm[0] if nombre == "unif" else mpf(0)
                hi = pm[1] if nombre == "unif" else (mpf(1) if nombre == "beta" else mpf(10) ** 6)
                for _ in range(2000):
                    m = (lo + hi) / 2
                    menor = (cdf(m) < pp) if pp <= mpf(1) / 2 else (sf(m) > 1 - pp)
                    if menor:
                        lo = m
                    else:
                        hi = m
                    if hi - lo <= mpf(10) ** -45 * max(mpf(10) ** -300, abs(m)):
                        break
                filas.append("Q;%s;%s;%s;%s" % (nombre, ptxt, p, mp.nstr((lo + hi) / 2, 25)))
    os.makedirs(os.path.dirname(SALIDA), exist_ok=True)
    with open(SALIDA, "w") as h:
        h.write("# generado por tools/referencia/distribuciones.py (mpmath, 50 dígitos)\n")
        h.write("\n".join(filas) + "\n")
    print(len(filas), "filas en", os.path.normpath(SALIDA))


if __name__ == "__main__":
    main()
