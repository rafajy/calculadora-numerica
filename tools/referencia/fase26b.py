"""Referencias de las subfases aplazadas de la fase 26 (A, C, F, I, K, L, M y O) con mpmath, independientes del motor.

Genera core/src/testFixtures/kotlin/es/rafael/calcnumerica/core/testutil/ReferenciasFase26b.kt.
Uso: tools/referencia/.venv/bin/python tools/referencia/fase26b.py
"""
from mpmath import mp, mpf, log10, sqrt, findroot, diff, power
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


# ---------- 26F: ácido-base ----------
KW = mpf(10) ** -14


def carga(h, comp):
    """Balance de carga (positivas − negativas) en [H⁺] = h de una lista de componentes (tipo, C, pKa…)."""
    s = h - KW / h
    for tipo, c, pkas in comp:
        c = mpf(c)
        if tipo == 'af':
            s -= c
        elif tipo == 'bf':
            s += c
        else:
            n = len(pkas)
            z0 = 0 if tipo in ('acido', 'sal_acido') else n
            if tipo == 'sal_acido':
                s += n * c
            if tipo == 'sal_base':
                s -= n * c
            # fracciones: términos Π Ka_i / h^j
            t = [mpf(1)]
            for j in range(1, n + 1):
                t.append(t[-1] * power(10, -mpf(pkas[j - 1])) / h)
            tot = sum(t)
            s += c * sum(t[j] / tot * (z0 - j) for j in range(n + 1))
    return s


def ph(comp):
    """pH por bisección a 50 dígitos sobre log h (el balance es monótono)."""
    a, b = mpf(-2), mpf(16)
    fa = carga(power(10, -a), comp)
    for _ in range(400):
        m = (a + b) / 2
        fm = carga(power(10, -m), comp)
        if (fm > 0) == (fa > 0):
            a, fa = m, fm
        else:
            b = m
    return (a + b) / 2


CASOS_PH = [
    ('HCl 0,01 M', [('af', '0.01', [])]),
    ('HCl 1e-8 M', [('af', '1e-8', [])]),
    ('acético 0,1 M, Ka = 1,8e-5', [('acido', '0.1', [-log10(mpf('1.8e-5'))])]),
    ('tampón acético/acetato 0,1/0,1, pKa 4,76', [('acido', '0.1', ['4.76']), ('sal_acido', '0.1', ['4.76'])]),
    ('H3PO4 0,1 M', [('acido', '0.1', ['2.15', '7.20', '12.35'])]),
    ('NH3 0,1 M', [('base', '0.1', ['9.25'])]),
    ('Na2CO3 0,05 M', [('sal_acido', '0.05', ['6.35', '10.33'])]),
    ('NH4Cl 0,1 M', [('sal_base', '0.1', ['9.25'])]),
    ('NaOH 1e-3 M', [('bf', '1e-3', [])]),
]


def valoracion(analito, v0, titulante, v):
    comp = [(t, mpf(c) * v0 / (v0 + v), p) for t, c, p in analito] + [(t, mpf(c) * v / (v0 + v), p) for t, c, p in titulante]
    return ph(comp)


def biseccion(g, a, b, n=80):
    """Raíz de g en [a, b] por bisección (g cambia de signo)."""
    ga = g(a)
    for _ in range(n):
        m = (a + b) / 2
        gm = g(m)
        if (gm > 0) == (ga > 0):
            a, ga = m, gm
        else:
            b = m
    return (a + b) / 2


def seccion_acido_base():
    out = ['    // ---------- 26F: ácido-base (pKw = 14) ----------',
           '    /** El pH de cada caso de CASOS (en el orden de fase26b.py). */']
    out.append('    val PH = ' + arr([ph(c) for _, c in CASOS_PH]))
    # valoración del acético 0,1 M (25 mL) con NaOH 0,1 M: el máximo de dpH/dV (raíz de la segunda derivada) y el pH en V = 25
    mp.dps = 50
    an = [('acido', '0.1', ['4.76'])]
    ti = [('bf', '0.1', [])]
    f = lambda v: valoracion(an, mpf(25), ti, v)
    d2 = lambda v: diff(f, v, 2)
    vmax = biseccion(d2, mpf('24.5'), mpf('25.5'))
    out.append('    /** Acético 0,1 M (25 mL, pKa 4,76) con NaOH 0,1 M: el volumen del máximo de dpH/dV y el pH en la equivalencia (25 mL). */')
    out.append('    val VALORACION_ACETICO = ' + arr([vmax, f(mpf(25))]))
    # fosfórico 0,1 M (10 mL) con NaOH 0,1 M: los dos primeros máximos de dpH/dV
    an = [('acido', '0.1', ['2.15', '7.20', '12.35'])]
    f = lambda v: valoracion(an, mpf(10), ti, v)
    d2 = lambda v: diff(f, v, 2)
    v1 = biseccion(d2, mpf('8'), mpf('11'))
    v2 = biseccion(d2, mpf('18'), mpf('21'))
    out.append('    /** H3PO4 0,1 M (10 mL) con NaOH 0,1 M: los dos primeros máximos de dpH/dV. */')
    out.append('    val VALORACION_FOSFORICO = ' + arr([v1, v2]))
    mp.dps = 50
    out.append('')
    return out


# ---------- 26K: óptica ----------
def seccion_optica():
    from mpmath import fresnelc, fresnels, findroot, asin, degrees, pi
    out = ['    // ---------- 26K: óptica ----------']
    # borde recto: I/I0 = ½[(C(v) + ½)² + (S(v) + ½)²] (C y S con el argumento π t²/2); el primer máximo
    I = lambda v: ((fresnelc(v) + mpf(1) / 2) ** 2 + (fresnels(v) + mpf(1) / 2) ** 2) / 2
    dI = lambda v: diff(I, v)
    v1 = findroot(dI, mpf('1.2'))
    out.append('    /** Borde recto de Fresnel: v e I/I₀ del primer máximo, e I/I₀ en v = −1, 0, 1 y 2. */')
    out.append('    val BORDE_FRESNEL = ' + arr([v1, I(v1), I(-1), I(0), I(1), I(2)]))
    out.append('    /** Ángulo crítico vidrio (n = 1,5)–aire en grados. */')
    out.append('    val ANGULO_CRITICO = ' + num(degrees(asin(mpf(1) / mpf('1.5')))))
    out.append('')
    return out


# ---------- 26L: termodinámica ----------
R_BAR = mpf('0.08314462618')  # L·bar/(mol·K)


def seccion_termo():
    from mpmath import log, polyroots
    out = ['    // ---------- 26L: termodinámica (bar, L/mol, K; R = 0,08314462618 L·bar/(mol·K)) ----------']
    a, b, T = mpf('3.640'), mpf('0.04267'), mpf(280)
    P = lambda V: R_BAR * T / (V - b) - a / V ** 2
    prim = lambda V: R_BAR * T * log(V - b) + a / V
    def raices(p):
        rs = polyroots([p, -(p * b + R_BAR * T), a, -a * b], maxsteps=200, extraprec=200)
        return sorted(r.real for r in rs if abs(r.imag) < mpf(10) ** -30 and r.real > b)
    def g(p):
        r = raices(p)
        vl, vg = r[0], r[-1]
        return prim(vg) - prim(vl) - p * (vg - vl)
    # el intervalo de presiones con tres volúmenes: entre el mínimo y el máximo locales (los ceros de dP/dV: 2a(V − b)² = RT·V³)
    sp = sorted(r.real for r in polyroots([-R_BAR * T, 2 * a, -4 * a * b, 2 * a * b * b], maxsteps=200, extraprec=200) if abs(r.imag) < mpf(10) ** -30 and r.real > b)
    pmin, pmax = max(P(sp[0]), mpf(10) ** -10), P(sp[1])
    ps = biseccion(g, pmin * (1 + mpf(10) ** -12), pmax * (1 - mpf(10) ** -12), n=200)
    r = raices(ps)
    out.append('    /** CO₂ de van der Waals (a = 3,640, b = 0,04267) a 280 K: presión de vapor por áreas iguales, V líquido y V gas. */')
    out.append('    val MAXWELL_CO2 = ' + arr([ps, r[0], r[-1]]))
    out.append('')
    return out


SECCIONES = [seccion_acido_base, seccion_optica, seccion_termo]


def main():
    lineas = ['package es.rafael.calcnumerica.core.testutil', '',
              '/** Generado por tools/referencia/fase26b.py (mpmath a 50 dígitos): NO editar a mano. */',
              'object ReferenciasFase26b {']
    for s in SECCIONES:
        lineas += s()
    while lineas[-1] == '':
        lineas.pop()
    lineas.append('}')
    raiz = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
    destino = os.path.join(raiz, 'core/src/testFixtures/kotlin/es/rafael/calcnumerica/core/testutil/ReferenciasFase26b.kt')
    with open(destino, 'w') as f:
        f.write('\n'.join(lineas) + '\n')
    print('escrito', destino)


if __name__ == '__main__':
    main()
