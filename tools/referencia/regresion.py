"""Referencias de la fase 9B (regresión y ajuste) con mpmath a 50 dígitos.

Genera core/src/testFixtures/kotlin/es/rafael/calcnumerica/core/testutil/ReferenciasRegresion.kt:
- cuantiles y función de distribución de la t de Student (betainc regularizada);
- una regresión polinómica ordinaria y una ponderada: coeficientes, errores estándar, sigma y R²;
- Misra1a del NIST (y = b1·(1 − exp(−b2·x))): el ajuste por Gauss-Newton a alta precisión, para contrastar los valores certificados;
- un ajuste exponencial y = a·exp(b·x) con ruido fijo.

Uso: tools/referencia/.venv/bin/python tools/referencia/regresion.py
"""
from mpmath import mp, mpf, betainc, findroot, matrix, exp, sqrt, lu_solve, inverse
import os

mp.dps = 50


def cdf_t(t, nu):
    t = mpf(t); nu = mpf(nu)
    x = nu / (nu + t * t)
    cola = betainc(nu / 2, mpf(1) / 2, 0, x, regularized=True) / 2
    return 1 - cola if t > 0 else cola


def cuantil_t(p, nu):
    p = mpf(p)
    if p == mpf(1) / 2:
        return mpf(0)
    if p < mpf(1) / 2:
        return -cuantil_t(1 - p, nu)
    a, b = mpf(0), mpf(1)
    while cdf_t(b, nu) < p:
        a, b = b, 2 * b
    return findroot(lambda t: cdf_t(t, nu) - p, (a, b), solver='anderson', tol=mpf(10) ** -45, maxsteps=2000)


def num(v):
    s = mp.nstr(v, 30, min_fixed=-5, max_fixed=20)
    if 'e' not in s and '.' not in s:
        s += '.0'
    return s


def vandermonde(x, grado):
    return matrix([[mpf(xi) ** k for k in range(grado + 1)] for xi in x])


def mco(x, y, grado, w=None):
    """Mínimos cuadrados (ponderados) por ecuaciones normales a 50 dígitos: coeficientes, errores estándar, sigma, R²."""
    n = len(x); p = grado + 1
    w = [mpf(1)] * n if w is None else [mpf(v) for v in w]
    A = vandermonde(x, grado)
    AtA = matrix(p, p); Atb = matrix(p, 1)
    for i in range(n):
        for j in range(p):
            Atb[j] += w[i] * A[i, j] * mpf(y[i])
            for k in range(p):
                AtA[j, k] += w[i] * A[i, j] * A[i, k]
    c = lu_solve(AtA, Atb)
    rss = sum(w[i] * (mpf(y[i]) - sum(A[i, j] * c[j] for j in range(p))) ** 2 for i in range(n))
    sigma2 = rss / (n - p)
    cov = inverse(AtA) * sigma2
    se = [sqrt(cov[j, j]) for j in range(p)]
    sw = sum(w)
    media = sum(w[i] * mpf(y[i]) for i in range(n)) / sw
    tss = sum(w[i] * (mpf(y[i]) - media) ** 2 for i in range(n))
    return [c[j] for j in range(p)], se, sqrt(sigma2), 1 - rss / tss


def gauss_newton(f, grad, x, y, p0, iters=200):
    """Mínimos cuadrados no lineales por Gauss-Newton a 50 dígitos (desde un punto ya cercano): parámetros, errores estándar y sigma."""
    p = [mpf(v) for v in p0]
    n = len(x); m = len(p)
    for _ in range(iters):
        J = matrix([grad(mpf(xi), p) for xi in x])
        r = matrix([mpf(y[i]) - f(mpf(x[i]), p) for i in range(n)])
        JtJ = J.T * J
        d = lu_solve(JtJ, J.T * r)
        p = [p[k] + d[k] for k in range(m)]
        if max(abs(d[k]) / (abs(p[k]) + mpf(10) ** -40) for k in range(m)) < mpf(10) ** -40:
            break
    J = matrix([grad(mpf(xi), p) for xi in x])
    rss = sum((mpf(y[i]) - f(mpf(x[i]), p)) ** 2 for i in range(n))
    sigma2 = rss / (n - m)
    cov = inverse(J.T * J) * sigma2
    return p, [sqrt(cov[k, k]) for k in range(m)], sqrt(sigma2), rss


# ---------------- t de Student ----------------
cuantiles = []
for nu in [1, 2, 3, 4, 5, 6, 8, 10, 12, 15, 20, 30, 50, 100, 1000, 2.5, 0.7]:
    for p in [0.5, 0.6, 0.75, 0.9, 0.95, 0.975, 0.99, 0.995, 0.999, 0.9995, 0.25, 0.05, 0.001]:
        cuantiles.append((nu, p, cuantil_t(p, nu)))
cdfs = []
for nu in [1, 3, 10, 30, 2.5]:
    for t in [-6, -2.5, -1, -0.3, 0, 0.3, 1, 2.5, 6, 40]:
        cdfs.append((nu, t, cdf_t(t, nu)))

# ---------------- regresión polinómica ----------------
xs = [1, 2, 3, 4, 5, 6, 7, 8, 9, 10]
ys = ['2.9', '5.2', '6.8', '9.4', '11.1', '12.8', '15.3', '16.9', '19.2', '20.8']
recta = mco(xs, ys, 1)
xs2 = [0, 0.5, 1, 1.5, 2, 2.5, 3, 3.5, 4]
ys2 = ['1.02', '1.61', '2.48', '3.66', '5.03', '6.71', '8.52', '10.66', '13.05']
pesos2 = ['1', '2', '1', '0.5', '3', '1', '2', '1', '4']
parabola_pond = mco(xs2, ys2, 2, pesos2)

# ---------------- Misra1a (NIST StRD, dificultad baja) ----------------
misra_x = ['77.6', '114.9', '141.1', '190.8', '239.9', '289.0', '332.8', '378.4', '434.8', '477.3', '536.8', '593.1', '689.1', '760.0']
misra_y = ['10.07', '14.73', '17.94', '23.93', '29.61', '35.18', '40.02', '44.82', '50.76', '55.05', '61.01', '66.40', '75.47', '81.78']
fm = lambda x, p: p[0] * (1 - exp(-p[1] * x))
gm = lambda x, p: [1 - exp(-p[1] * x), p[0] * x * exp(-p[1] * x)]
misra = gauss_newton(fm, gm, misra_x, misra_y, ['238.9', '0.00055'])

# ---------------- exponencial con ruido fijo ----------------
ex_x = [0, 0.5, 1, 1.5, 2, 2.5, 3, 3.5, 4, 4.5, 5]
ex_y = ['2.05', '2.53', '3.31', '4.18', '5.39', '7.04', '8.92', '11.63', '14.71', '19.05', '24.41']
fe = lambda x, p: p[0] * exp(p[1] * x)
ge = lambda x, p: [exp(p[1] * x), p[0] * x * exp(p[1] * x)]
expo = gauss_newton(fe, ge, ex_x, ex_y, ['2', '0.5'])


def arr(v):
    return 'doubleArrayOf(' + ', '.join(num(mpf(t)) for t in v) + ')'


salida = []
salida.append('package es.rafael.calcnumerica.core.testutil\n')
salida.append('/** Generado por tools/referencia/regresion.py (mpmath 50 dígitos): NO editar a mano. */')
salida.append('object ReferenciasRegresion {')
salida.append('    /** (ν, p, t_p(ν)): cuantiles de la t de Student. */')
salida.append('    val CUANTILES_T: List<Triple<Double, Double, Double>> = listOf(')
for nu, p, q in cuantiles:
    salida.append(f'        Triple({num(mpf(nu))}, {num(mpf(p))}, {num(q)}),')
salida.append('    )\n')
salida.append('    /** (ν, t, P(T ≤ t)). */')
salida.append('    val CDF_T: List<Triple<Double, Double, Double>> = listOf(')
for nu, t, c in cdfs:
    salida.append(f'        Triple({num(mpf(nu))}, {num(mpf(t))}, {num(c)}),')
salida.append('    )\n')


def bloque(nombre, doc, x, y, res, pesos=None):
    c, se, s, r2 = res
    salida.append(f'    /** {doc} */')
    salida.append(f'    val {nombre}_X = {arr(x)}')
    salida.append(f'    val {nombre}_Y = {arr(y)}')
    if pesos is not None:
        salida.append(f'    val {nombre}_W = {arr(pesos)}')
    salida.append(f'    val {nombre}_COEF = {arr(c)}')
    salida.append(f'    val {nombre}_SE = {arr(se)}')
    salida.append(f'    const val {nombre}_SIGMA = {num(s)}')
    salida.append(f'    const val {nombre}_R2 = {num(r2)}\n')


bloque('RECTA', 'Recta por mínimos cuadrados ordinarios (10 puntos).', xs, ys, recta)
bloque('PARABOLA_POND', 'Parábola por mínimos cuadrados ponderados (9 puntos).', xs2, ys2, parabola_pond, pesos2)


def bloque_nl(nombre, doc, x, y, res):
    p, se, s, rss = res
    salida.append(f'    /** {doc} */')
    salida.append(f'    val {nombre}_X = {arr(x)}')
    salida.append(f'    val {nombre}_Y = {arr(y)}')
    salida.append(f'    val {nombre}_P = {arr(p)}')
    salida.append(f'    val {nombre}_SE = {arr(se)}')
    salida.append(f'    const val {nombre}_SIGMA = {num(s)}')
    salida.append(f'    const val {nombre}_RSS = {num(rss)}\n')


bloque_nl('MISRA1A', 'Misra1a (NIST StRD): y = b1·(1 − exp(−b2·x)). Certificados: b1 = 2.3894212918E+02 (2.7070075241E+00), b2 = 5.5015643181E-04 (7.2668688436E-06), σ = 1.0187876330E-01.', misra_x, misra_y, misra)
bloque_nl('EXPONENCIAL', 'y = a·exp(b·x) con ruido fijo (11 puntos).', ex_x, ex_y, expo)
salida.append('}')

destino = os.path.join(os.path.dirname(__file__), '../../core/src/testFixtures/kotlin/es/rafael/calcnumerica/core/testutil/ReferenciasRegresion.kt')
with open(destino, 'w') as f:
    f.write('\n'.join(salida) + '\n')
print('Misra1a:', [mp.nstr(v, 12) for v in misra[0]], [mp.nstr(v, 12) for v in misra[1]], mp.nstr(misra[2], 12), mp.nstr(misra[3], 12))
print('t(0.975,10) =', mp.nstr(cuantil_t(0.975, 10), 10), ' t(0.995,5) =', mp.nstr(cuantil_t(0.995, 5), 10))
print('recta:', [mp.nstr(v, 10) for v in recta[0]], [mp.nstr(v, 10) for v in recta[1]])
print('expo:', [mp.nstr(v, 10) for v in expo[0]], [mp.nstr(v, 10) for v in expo[1]])
