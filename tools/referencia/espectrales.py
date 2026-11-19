"""Referencias de la fase 23 (autoproblemas generalizados, Sturm–Liouville, Schrödinger) con mpmath a 50 dígitos.

Escribe core/src/testFixtures/kotlin/es/rafael/calcnumerica/core/testutil/ReferenciasEspectrales.kt con:
  - 23A: los valores propios del par denso K x = λ M x de 5×5 (K simétrica indefinida, M SPD), calculados como los de L⁻¹·K·L⁻ᵀ con
    M = L·Lᵀ (Cholesky de mpmath) y eigsy a 50 dígitos.
  - 23B: Sturm–Liouville con raíces de ecuaciones trascendentes (findroot): Robin (√λ·tan√λ = 1 y tan√λ = −√λ) y coeficientes variables
    p = w = 1 + x (cruce de Bessel J₀(k)Y₀(2k) − J₀(2k)Y₀(k) = 0).
  - 23C: Schrödinger: el pozo finito (ecuaciones trascendentes pares e impares) y el pozo triangular (ceros de Airy).

Uso:  tools/referencia/.venv/bin/python tools/referencia/espectrales.py
"""
import pathlib

from mpmath import mp, mpf, matrix, cholesky, eigsy, inverse, findroot, tan, cot, pi, besselj, bessely, sqrt, airyaizero, cbrt

mp.dps = 50

K5 = [
    [4, -1, 0, 2, 1],
    [-1, 3, 1, 0, -2],
    [0, 1, -2, 1, 0],
    [2, 0, 1, 5, -1],
    [1, -2, 0, -1, 1],
]
M5 = [
    [3, 1, 0, 0, 0],
    [1, 4, 1, 0, 0],
    [0, 1, 5, 1, 0],
    [0, 0, 1, 4, 1],
    [0, 0, 0, 1, 2],
]


def generalizados(k, m):
    km = matrix([[mpf(t) for t in f] for f in k])
    mm = matrix([[mpf(t) for t in f] for f in m])
    l = cholesky(mm)
    li = inverse(l)
    c = li * km * li.T
    c = (c + c.T) / 2
    e, _ = eigsy(c)
    return sorted(e[i] for i in range(e.rows))


def kotlin_matriz(a):
    filas = ", ".join("doubleArrayOf(" + ", ".join(f"{float(t)!r}" for t in f) + ")" for f in a)
    return f"arrayOf({filas})"


salida = [
    "package es.rafael.calcnumerica.core.testutil",
    "",
    "/** Generado por tools/referencia/espectrales.py (mpmath 50 dígitos): NO editar a mano. */",
    "object ReferenciasEspectrales {",
    "    /** 23A: el par denso K, M (5×5) y sus valores propios generalizados ascendentes. */",
    f"    val K5: Array<DoubleArray> = {kotlin_matriz(K5)}",
    f"    val M5: Array<DoubleArray> = {kotlin_matriz(M5)}",
    "    val LAMBDA5: DoubleArray = doubleArrayOf(" + ", ".join(mp.nstr(x, 30) for x in generalizados(K5, M5)) + ")",
]

# 23B: −y″ = λy en [0, 1] con y′(0) = 0, y(1) + y′(1) = 0 → y = cos(kx), k·tan k = 1, λ = k²
robin = [findroot(lambda k: k * tan(k) - 1, (n * pi + mpf("0.1"), n * pi + pi / 2 - mpf("0.01")), solver="anderson") ** 2 for n in range(4)]
salida.append("    /** 23B: los 4 primeros λ de −y″ = λy, y′(0) = 0, y(1) + y′(1) = 0 (√λ·tan√λ = 1). */")
salida.append("    val ROBIN: DoubleArray = doubleArrayOf(" + ", ".join(mp.nstr(x, 30) for x in robin) + ")")

# 23B: −((1+x)y′)′ = λ(1+x)y en [0, 1], Dirichlet: con t = 1 + x es Bessel de orden 0 en k·t; y(1) = y(2) = 0 ⇔ J0(k)Y0(2k) − J0(2k)Y0(k) = 0
def cruz(k):
    return besselj(0, k) * bessely(0, 2 * k) - besselj(0, 2 * k) * bessely(0, k)
bessel = []
for n in range(1, 5):
    k = findroot(cruz, n * pi)
    bessel.append(k ** 2)
salida.append("    /** 23B: los 4 primeros λ de −((1 + x)y′)′ = λ(1 + x)y en [0, 1] con Dirichlet (cruce de Bessel J₀Y₀). */")
salida.append("    val BESSEL: DoubleArray = doubleArrayOf(" + ", ".join(mp.nstr(x, 30) for x in bessel) + ")")
# 23B: −y″ = λy con y′(0) = y(0) (Robin a la izquierda: −y + y′ = 0) e y(1) = 0 → y = k·cos(kx) + sin(kx), tan k = −k
izq = [findroot(lambda k: tan(k) + k, ((n - mpf(1) / 2) * pi + mpf("0.01"), n * pi - mpf("0.01")), solver="anderson") ** 2 for n in range(1, 5)]
salida.append("    /** 23B: los 4 primeros λ de −y″ = λy con y′(0) = y(0) e y(1) = 0 (tan√λ = −√λ). */")
salida.append("    val ROBIN_IZQUIERDA: DoubleArray = doubleArrayOf(" + ", ".join(mp.nstr(x, 30) for x in izq) + ")")
# 23C: pozo finito de semianchura 1 y profundidad V0 = 10 (ħ = m = 1): pares k·tan k = κ, impares −k·cot k = κ, k = √(2E), κ = √(2(V0 − E))
V0 = mpf(10)
def par(e):
    return sqrt(2 * e) * tan(sqrt(2 * e)) - sqrt(2 * (V0 - e))
def impar(e):
    return -sqrt(2 * e) * cot(sqrt(2 * e)) - sqrt(2 * (V0 - e))
# raíces aisladas por las ramas de tan y cot: k en (0, π/2), (π/2, π), (π, 3π/2)… → E = k²/2
estados = []
for j in range(5):
    k0, k1 = j * pi / 2 + mpf("1e-6"), (j + 1) * pi / 2 - mpf("1e-6")
    e0, e1 = k0 ** 2 / 2, min(k1 ** 2 / 2, V0 - mpf("1e-9"))
    if e0 >= V0:
        break
    f = par if j % 2 == 0 else impar
    if f(e0) * f(e1) < 0:
        estados.append(findroot(f, (e0, e1), solver="anderson"))
salida.append("    /** 23C: las energías ligadas del pozo finito |x| < 1 de profundidad 10 (ħ = m = 1). */")
salida.append("    val POZO_FINITO: DoubleArray = doubleArrayOf(" + ", ".join(mp.nstr(x, 30) for x in estados) + ")")

# 23C: pozo triangular V = x para x > 0 con pared en 0 (ħ = m = 1, F = 1): Eₙ = −aₙ/2^(1/3), aₙ los ceros de Ai
tri = [-airyaizero(n) / cbrt(2) for n in range(1, 5)]
salida.append("    /** 23C: las energías del pozo triangular V = x con pared en x = 0 (ceros de Airy). */")
salida.append("    val TRIANGULAR: DoubleArray = doubleArrayOf(" + ", ".join(mp.nstr(x, 30) for x in tri) + ")")
salida.append("}")
destino = pathlib.Path(__file__).resolve().parents[2] / "core/src/testFixtures/kotlin/es/rafael/calcnumerica/core/testutil/ReferenciasEspectrales.kt"
destino.write_text("\n".join(salida) + "\n")
print("escrito", destino)
