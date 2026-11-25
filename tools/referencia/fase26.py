"""Referencias de la fase 26 (bloque F: ciencias aplicadas) con mpmath, independientes del motor.

Genera core/src/testFixtures/kotlin/es/rafael/calcnumerica/core/testutil/ReferenciasFase26.kt.
Uso: tools/referencia/.venv/bin/python tools/referencia/fase26.py
"""
from mpmath import mp, mpf, matrix, eig, sqrt, fabs
import os

mp.dps = 50


def num(v):
    v = mpf(v)
    if v == 0:
        return '0.0'
    s = mp.nstr(v, 25)
    if 'e' not in s and '.' not in s:
        s += '.0'
    return s


def arr(xs):
    return 'doubleArrayOf(' + ', '.join(num(x) for x in xs) + ')'


# ---------- 26B: Leslie ----------
def leslie(m):
    """λ₁, w (suma 1), v (v₁ = 1) y elasticidades por filas de la matriz m (lista de listas)."""
    n = len(m)
    A = matrix(m)
    E, ER = eig(A)
    El, EL = eig(A.T)
    k = max(range(n), key=lambda i: (fabs(E[i]), mp.re(E[i])))
    lam = mp.re(E[k])
    w = [mp.re(ER[i, k]) for i in range(n)]
    s = sum(w)
    w = [x / s for x in w]
    j = min(range(n), key=lambda i: fabs(El[i] - lam))
    v = [mp.re(EL[i, j]) for i in range(n)]
    v = [x / v[0] for x in v]
    vw = sum(v[i] * w[i] for i in range(n))
    el = [mpf(m[i][jj]) / lam * v[i] * w[jj] / vw for i in range(n) for jj in range(n)]
    mod2 = max(fabs(E[i]) for i in range(n) if i != k)
    return lam, w, v, el, mod2


CASOS_LESLIE = {
    # cuatro clases de edad (fecundidades y supervivencias)
    'EDADES4': [[0, 1.5, 2.0, 1.0], [0.6, 0, 0, 0], [0, 0.8, 0, 0], [0, 0, 0.5, 0]],
    # tres estados de Lefkovitch con permanencia (diagonal) y una población que decrece
    'ESTADOS3': [[0.2, 0, 0.9], [0.3, 0.5, 0], [0, 0.25, 0.7]],
}


def seccion_leslie():
    out = []
    for nombre, m in CASOS_LESLIE.items():
        lam, w, v, el, mod2 = leslie([[mpf(x) for x in fila] for fila in m])
        n = len(m)
        out.append(f'    /** {nombre}: la matriz por filas, λ₁, |λ₂|, w (suma 1), v (v₁ = 1) y las elasticidades por filas. */')
        out.append(f'    val LESLIE_{nombre} = {arr([x for fila in m for x in fila])}')
        out.append(f'    const val LESLIE_{nombre}_N = {n}')
        out.append(f'    const val LESLIE_{nombre}_LAMBDA = {num(lam)}')
        out.append(f'    const val LESLIE_{nombre}_MODULO2 = {num(mod2)}')
        out.append(f'    val LESLIE_{nombre}_W = {arr(w)}')
        out.append(f'    val LESLIE_{nombre}_V = {arr(v)}')
        out.append(f'    val LESLIE_{nombre}_E = {arr(el)}')
        out.append('')
    return out


# ---------- 26D: mecánica ----------
def seccion_mecanica():
    from mpmath import ellipk, pi, sin, cos, exp, findroot, odefun, hypot, lambertw
    out = []
    # T/T₀ = 2K(sin²(θ₀/2))/π
    amps = [1, 30, 60, 90, 120, 150, 170, 179]
    filas = []
    for a in amps:
        m = sin(mpf(a) * pi / 360) ** 2
        filas.append((a, 2 * ellipk(m) / pi))
    out.append('    /** Péndulo: (θ₀ en grados, T/T₀ = 2K(sin²(θ₀/2))/π). */')
    out.append('    val PENDULO_COCIENTES = arrayOf(' + ', '.join(f'doubleArrayOf({a}.0, {num(r)})' for a, r in filas) + ')')
    # rozamiento lineal: alcance resolviendo y(T) = 0 con findroot (no con la W de Lambert)
    def lineal(v0, alfa, g, k):
        v0, alfa, g, k = mpf(v0), mpf(alfa) * pi / 180, mpf(g), mpf(k)
        vx, vy = v0 * cos(alfa), v0 * sin(alfa)
        y = lambda t: (vy + g / k) * (1 - exp(-k * t)) / k - g * t / k
        T = findroot(y, 2 * vy / g * 0.9)
        return T, vx / k * (1 - exp(-k * T))
    casos = [(20, 45, 9.81, 0.1), (50, 30, 9.81, 0.5), (10, 70, 9.81, 2.0)]
    out.append('    /** Rozamiento lineal: (v₀, α en grados, g, k, tiempo de vuelo, alcance) con findroot sobre y(T) = 0. */')
    out.append('    val PROYECTIL_LINEAL = arrayOf(' + ', '.join('doubleArrayOf(' + ', '.join([num(v), num(a), num(g), num(k), num(T), num(R)]) + ')' for (v, a, g, k), (T, R) in [(c, lineal(*c)) for c in casos]) + ')')
    # rozamiento cuadrático: la EDO con el integrador de Taylor de mpmath
    mp.dps = 25
    def cuadratico(v0, alfa, g, k):
        v0, alfa, g, k = mpf(v0), mpf(alfa) * pi / 180, mpf(g), mpf(k)
        f = odefun(lambda t, s: [s[2], s[3], -k * hypot(s[2], s[3]) * s[2], -g - k * hypot(s[2], s[3]) * s[3]], 0, [0, 0, v0 * cos(alfa), v0 * sin(alfa)])
        T = findroot(lambda t: f(t)[1], 2 * v0 * sin(alfa) / g * 0.8)
        return T, f(T)[0]
    casos2 = [(20, 45, 9.81, 0.01), (30, 35, 9.81, 0.05)]
    res2 = [(c, cuadratico(*c)) for c in casos2]
    mp.dps = 50
    out.append('    /** Rozamiento cuadrático: (v₀, α en grados, g, k, tiempo de vuelo, alcance) con odefun (Taylor) de mpmath a 25 dígitos. */')
    out.append('    val PROYECTIL_CUADRATICO = arrayOf(' + ', '.join('doubleArrayOf(' + ', '.join([num(v), num(a), num(g), num(k), num(T), num(R)]) + ')' for (v, a, g, k), (T, R) in res2) + ')')
    out.append('')
    return out


# ---------- 26E: electrostática ----------
def seccion_electro():
    """Radio conforme R del cuadrado unidad en su centro: la función de Green G de −Δ con G = 0 en el borde cumple
    G(z, c) = (1/2π)·ln(R/|z − c|) + o(1). G por su desarrollo de Fourier en x (términos impares) con la solución cerrada en y; R = ε·e^(2π·G)
    con ε = 1e-3 (el error es O(ε²)). Sirve para la capacidad 2πε₀/ln(R·L/a) de un disco pequeño de radio a centrado en una caja de lado L."""
    from mpmath import sin, pi, log, exp
    mp.dps = 20
    c = mpf(1) / 2
    eps = mpf('1e-3')
    y = c + eps
    g = mpf(0)
    for n in range(1, 40000, 2):
        k = n * pi
        g += 2 * sin(k * c) * sin(k * c) * exp(k * (c - y)) * (1 - exp(-2 * k * c)) * (1 - exp(-2 * k * (1 - y))) / (1 - exp(-2 * k)) / (2 * k)
    r = eps * exp(2 * pi * g)
    mp.dps = 50
    return ['    /** Radio conforme del cuadrado unidad en su centro (serie de Fourier de la función de Green; precisión ~1e-9). */',
            f'    const val RADIO_CONFORME_CUADRADO = {num(r)}', '']


# ---------- 26G: genética ----------
def seccion_genetica():
    """Hardy–Weinberg: χ² con su p-valor (gammainc de mpmath) y la prueba exacta por enumeración con aritmética exacta:
    P(h | nA, n) = n!/(nAA!·nAa!·naa!) · 2^h · nA!·na!/(2n)!."""
    from fractions import Fraction
    from math import factorial
    from mpmath import gammainc
    casos = [(298, 489, 213), (5, 30, 15), (2, 1, 7), (120, 40, 40)]
    out = ['    /** Hardy–Weinberg: (AA, Aa, aa, χ², p-valor del χ² con 1 g.l., p-valor exacto). */']
    filas = []
    for aa, ab, bb in casos:
        n = aa + ab + bb
        na = 2 * aa + ab
        nb = 2 * n - na
        p = Fraction(na, 2 * n)
        q = 1 - p
        esp = [n * p * p, 2 * n * p * q, n * q * q]
        chi2 = sum((Fraction(o) - e) ** 2 / e for o, e in zip((aa, ab, bb), esp))
        pchi = gammainc(mpf(1) / 2, mpf(chi2.numerator) / chi2.denominator / 2, mp.inf, regularized=True)
        def prob(h):
            hom_a = (na - h) // 2
            hom_b = (nb - h) // 2
            return Fraction(factorial(n), factorial(hom_a) * factorial(h) * factorial(hom_b)) * 2 ** h * Fraction(factorial(na) * factorial(nb), factorial(2 * n))
        hs = [h for h in range(0, min(na, nb) + 1) if (na - h) % 2 == 0]
        ps = {h: prob(h) for h in hs}
        assert sum(ps.values()) == 1
        pobs = ps[ab]
        pex = sum(v for v in ps.values() if v <= pobs)
        filas.append('doubleArrayOf(' + ', '.join([f'{aa}.0', f'{ab}.0', f'{bb}.0', num(mpf(chi2.numerator) / chi2.denominator), num(pchi), num(mpf(pex.numerator) / pex.denominator)]) + ')')
    out.append('    val HARDY_WEINBERG = arrayOf(' + ', '.join(filas) + ')')
    out.append('')
    return out


# ---------- 26H: neuronas ----------
def seccion_neuronas():
    """Hodgkin–Huxley (convención moderna): el reposo con I = 0 (findroot de la corriente total con las compuertas estacionarias) y la corriente
    del Hopf (donde la mayor parte real de los valores propios del jacobiano en el equilibrio cruza 0), todo con mpmath; FitzHugh–Nagumo, cerrado."""
    from mpmath import exp, findroot, matrix, eig, re, diff, sqrt
    mp.dps = 30
    gna, gk, gl, ena, ek, el = mpf(120), mpf(36), mpf('0.3'), mpf(50), mpf(-77), mpf('-54.387')
    an = lambda v: mpf('0.01') * (v + 55) / (1 - exp(-(v + 55) / 10))
    bn = lambda v: mpf('0.125') * exp(-(v + 65) / 80)
    am = lambda v: mpf('0.1') * (v + 40) / (1 - exp(-(v + 40) / 10))
    bm = lambda v: 4 * exp(-(v + 65) / 18)
    ah = lambda v: mpf('0.07') * exp(-(v + 65) / 20)
    bh = lambda v: 1 / (1 + exp(-(v + 35) / 10))
    def campo(i, y):
        v, m, h, n = y
        return [i - gna * m**3 * h * (v - ena) - gk * n**4 * (v - ek) - gl * (v - el),
                am(v) * (1 - m) - bm(v) * m, ah(v) * (1 - h) - bh(v) * h, an(v) * (1 - n) - bn(v) * n]
    def eq(i):
        f = lambda v: i - gna * (am(v)/(am(v)+bm(v)))**3 * (ah(v)/(ah(v)+bh(v))) * (v - ena) - gk * (an(v)/(an(v)+bn(v)))**4 * (v - ek) - gl * (v - el)
        v = findroot(f, -65)
        return [v, am(v)/(am(v)+bm(v)), ah(v)/(ah(v)+bh(v)), an(v)/(an(v)+bn(v))]
    def maxre(i):
        y = eq(i)
        J = matrix(4, 4)
        for k in range(4):
            for r in range(4):
                J[r, k] = diff(lambda x: campo(i, [y[q] if q != k else x for q in range(4)])[r], y[k])
        E = eig(J, left=False, right=False)
        return max(re(e) for e in E)
    reposo = eq(0)[0]
    hopf = findroot(maxre, (9, 10.5), solver='anderson')
    v = -sqrt(1 - mpf('0.08') * mpf('0.8'))
    hopf_fhn = (v + mpf('0.7')) / mpf('0.8') - v + v**3 / 3
    mp.dps = 50
    return ['    /** Hodgkin–Huxley: el potencial de reposo con I = 0 (mV) y la corriente del Hopf (µA/cm²), con mpmath. */',
            f'    const val HH_REPOSO = {num(reposo)}', f'    const val HH_HOPF = {num(hopf)}',
            '    /** FitzHugh–Nagumo (a = 0,7, b = 0,8, ε = 0,08): la corriente del Hopf de la rama inferior, cerrada. */',
            f'    const val FHN_HOPF = {num(hopf_fhn)}', '']


# ---------- 26J: Schrödinger dependiente del tiempo ----------
def seccion_schrodinger_t():
    """Probabilidad de transmisión de un paquete gaussiano por una barrera rectangular: ∫ |φ(k)|²·T(k) dk con |φ(k)|² normal de media k₀ y
    desviación 1/(2σ₀) (ħ = m = 1) y T(k) la de la barrera (Griffiths, 2.169); con mpmath.quad. Es la referencia independiente de la simulación."""
    from mpmath import quad, sinh, sin, sqrt, exp, pi
    mp.dps = 30
    def T(k, v0, w):
        e = k * k / 2
        if e == v0:
            return 1 / (1 + v0 * w * w / 2)
        if e < v0:
            q = sqrt(2 * (v0 - e)); return 1 / (1 + v0**2 * sinh(q * w)**2 / (4 * e * (v0 - e)))
        q = sqrt(2 * (e - v0)); return 1 / (1 + v0**2 * sin(q * w)**2 / (4 * e * (e - v0)))
    out = ['    /** Transmisión de un paquete por una barrera: (V₀, w, k₀, σ₀, ∫|φ(k)|²T(k)dk), ħ = m = 1. */']
    filas = []
    for v0, w, k0, s0 in [(1, 1, 1.2, 4), (1, 1, 1.6, 4), (2, 0.5, 1.5, 5)]:
        v0, w, k0, s0 = mpf(v0), mpf(w), mpf(k0), mpf(s0)
        sk = 1 / (2 * s0)
        dens = lambda k: exp(-(k - k0)**2 / (2 * sk**2)) / (sqrt(2 * pi) * sk)
        corte = sqrt(2 * v0)
        puntos = sorted([k0 - 10 * sk, k0, k0 + 10 * sk] + ([corte] if k0 - 10 * sk < corte < k0 + 10 * sk else []))
        tr = quad(lambda k: dens(k) * T(k, v0, w), puntos)
        filas.append('doubleArrayOf(' + ', '.join(num(z) for z in (v0, w, k0, s0, tr)) + ')')
    out.append('    val TRANSMISION_BARRERA = arrayOf(' + ', '.join(filas) + ')')
    out.append('')
    mp.dps = 50
    return out


# ---------- 26N: tuberías ----------
def seccion_tuberias():
    """Colebrook–White con findroot de mpmath, y el caudal de un tramo entre dos depósitos (Darcy–Weisbach + Colebrook) resolviendo en V."""
    from mpmath import findroot, log10, sqrt, pi
    mp.dps = 30
    out = ['    /** Colebrook: (Re, ε/D, f). */']
    filas = []
    for re_, r in [(1e4, 0.0), (1e5, 1e-4), (1e6, 1e-3), (5e7, 1e-5), (4000, 0.05), (1e8, 0.0)]:
        re_, r = mpf(re_), mpf(r)
        x = findroot(lambda x: x + 2 * log10(r / mpf('3.7') + mpf('2.51') / re_ * x), 8)
        filas.append('doubleArrayOf(' + ', '.join(num(z) for z in (re_, r, 1 / x**2)) + ')')
    out.append('    val COLEBROOK = arrayOf(' + ', '.join(filas) + ')')
    # un tramo: ΔH = 20 m, L = 1000 m, D = 0,2 m, ε = 0,05 mm, ν = 1e-6, g = 9,80665
    dh, L, D, eps, nu, g = mpf(20), mpf(1000), mpf('0.2'), mpf('5e-5'), mpf('1e-6'), mpf('9.80665')
    def h(V):
        re_ = V * D / nu
        x = findroot(lambda x: x + 2 * log10(eps / D / mpf('3.7') + mpf('2.51') / re_ * x), 8)
        return 1 / x**2 * L / D * V**2 / (2 * g) - dh
    V = findroot(h, 2)
    out.append('    /** Caudal entre dos depósitos con ΔH = 20 m por un tramo de L = 1000 m, D = 0,2 m, ε = 0,05 mm (ν = 1e-6): Q en m³/s. */')
    out.append(f'    const val CAUDAL_TRAMO = {num(V * pi * D**2 / 4)}')
    out.append('')
    mp.dps = 50
    return out


# ---------- 26P: opciones ----------
def seccion_opciones():
    """Black–Scholes con mpmath (N por erfc) y las griegas por derivación numérica de mpmath (diff), independientes de las fórmulas cerradas."""
    from mpmath import erfc, sqrt, exp, log, diff
    mp.dps = 40
    N = lambda x: erfc(-x / sqrt(2)) / 2
    def bs(S, K, r, s, T, call):
        d1 = (log(S / K) + (r + s * s / 2) * T) / (s * sqrt(T)); d2 = d1 - s * sqrt(T)
        return S * N(d1) - K * exp(-r * T) * N(d2) if call else K * exp(-r * T) * N(-d2) - S * N(-d1)
    out = ['    /** Black–Scholes: (S, K, r, σ, T, call = 1/put = 0, precio, Δ, Γ, ν, Θ, ρ), con las griegas por diff de mpmath. */']
    filas = []
    for S, K, r, s, T, c in [(100, 100, '0.05', '0.2', 1, 1), (100, 100, '0.05', '0.2', 1, 0), (50, 60, '0.03', '0.35', '0.5', 1), (120, 100, '0.01', '0.15', 2, 0)]:
        S, K, r, s, T = mpf(S), mpf(K), mpf(r), mpf(s), mpf(T)
        p = bs(S, K, r, s, T, c)
        dl = diff(lambda x: bs(x, K, r, s, T, c), S)
        gm = diff(lambda x: bs(x, K, r, s, T, c), S, 2)
        vg = diff(lambda x: bs(S, K, r, x, T, c), s)
        th = -diff(lambda x: bs(S, K, r, s, x, c), T)
        rh = diff(lambda x: bs(S, K, x, s, T, c), r)
        filas.append('doubleArrayOf(' + ', '.join(num(z) for z in (S, K, r, s, T, c, p, dl, gm, vg, th, rh)) + ')')
    out.append('    val BLACK_SCHOLES = arrayOf(' + ', '.join(filas) + ')')
    out.append('')
    mp.dps = 50
    return out


SECCIONES = [seccion_leslie, seccion_mecanica, seccion_electro, seccion_genetica, seccion_neuronas, seccion_schrodinger_t, seccion_tuberias, seccion_opciones]


def main():
    lineas = ['package es.rafael.calcnumerica.core.testutil', '',
              '/** Generado por tools/referencia/fase26.py (mpmath a 50 dígitos): NO editar a mano. */',
              'object ReferenciasFase26 {']
    for s in SECCIONES:
        lineas += s()
    while lineas[-1] == '':
        lineas.pop()
    lineas.append('}')
    raiz = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
    destino = os.path.join(raiz, 'core/src/testFixtures/kotlin/es/rafael/calcnumerica/core/testutil/ReferenciasFase26.kt')
    with open(destino, 'w') as f:
        f.write('\n'.join(lineas) + '\n')
    print('escrito', destino)


if __name__ == '__main__':
    main()
