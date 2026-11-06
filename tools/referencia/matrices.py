"""Referencias de la fase 6B (SVD, condición, rango, pseudoinversa y exponencial de una matriz) con mpmath a 50 dígitos.

Escribe core/src/testFixtures/kotlin/es/rafael/calcnumerica/core/testutil/ReferenciasMatrices.kt con:
  - los valores singulares de varias matrices (Hilbert 5 y 8, una 5×3, una de rango 2, una escalada) y κ₂(Hilbert 5);
  - expm de varias matrices: nilpotente, rotación de π, bloque de Jordan, rígida, de norma grande y una aleatoria 4×4.

Uso:  tools/referencia/.venv/bin/python tools/referencia/matrices.py
"""
import pathlib

from mpmath import mp, mpf, matrix, expm, svd_r, pi, e

mp.dps = 50


def hilbert(n):
    return matrix([[mpf(1) / (i + j + 1) for j in range(n)] for i in range(n)])


def lista(m):
    return [[mp.nstr(m[i, j], 30) for j in range(m.cols)] for i in range(m.rows)]


def kotlin_matriz(m):
    filas = ", ".join("doubleArrayOf(" + ", ".join(x for x in f) + ")" for f in lista(m))
    return f"arrayOf({filas})"


A53 = matrix([[1, 2, 3], [4, 5, 6], [7, 8, 10], [-1, 0, 2], [3, -2, 1]])
RANGO2 = matrix([[1, 2, 3, 4], [2, 4, 6, 8], [1, 0, 1, 0], [0, 1, 0, 1]])
ESCALADA = matrix([[1, 2], [3, 4]]) * mpf("1e-8")
ALEA4 = matrix([[0.3, -1.2, 0.7, 2.1], [1.5, 0.2, -0.9, 0.4], [-0.6, 1.1, 0.8, -1.7], [0.9, -0.4, 1.3, 0.5]])

SVDS = {
    "hilbert5": hilbert(5),
    "hilbert8": hilbert(8),
    "a5x3": A53,
    "rango2": RANGO2,
    "escalada": ESCALADA,
}
EXPMS = {
    "nilpotente": matrix([[0, 1], [0, 0]]),
    "rotacion_pi": matrix([[0, -pi], [pi, 0]]),
    "jordan": matrix([[2, 1], [0, 2]]),
    "rigida": matrix([[-100, 100], [0, mpf("-0.01")]]),
    "uno_dos_tres_cuatro": matrix([[1, 2], [3, 4]]),
    "norma_grande": matrix([[5, 10], [15, 20]]),
    "aleatoria4": ALEA4,
}

GENERALES = {
    # 5×5 general con dos pares complejos y un valor real
    "g5": matrix([[1, 2, 0, -1, 3], [-2, 1, 1, 0, 2], [0, -1, 3, 2, -1], [1, 0, -2, 0.5, 1], [2, 1, 0, -3, 2]]),
    # matriz compañera de x⁴ − 10x³ + 35x² − 50x + 24 = (x−1)(x−2)(x−3)(x−4)
    "companera": matrix([[10, -35, 50, -24], [1, 0, 0, 0], [0, 1, 0, 0], [0, 0, 1, 0]]),
    "no_simetrica_2x2": matrix([[4, 1], [2, 3]]),
    "rotacion": matrix([[0, -1], [1, 0]]),
}
SIMETRICAS = {
    "hilbert5": hilbert(5),
    "tridiagonal6": matrix([[2 if i == j else (-1 if abs(i - j) == 1 else 0) for j in range(6)] for i in range(6)]),
    "dos_uno": matrix([[2, 1], [1, 2]]),
}

salida = ["package es.rafael.calcnumerica.core.testutil", "",
          "/** Generado por tools/referencia/matrices.py (mpmath 50 dígitos): NO editar a mano. */",
          "object ReferenciasMatrices {"]
salida.append("    /** Valores singulares (decrecientes) de cada matriz. */")
salida.append("    val SINGULARES: Map<String, DoubleArray> = mapOf(")
for nombre, m in SVDS.items():
    s = svd_r(m, compute_uv=False)
    vals = ", ".join(mp.nstr(s[i], 30) for i in range(len(s)))
    salida.append(f'        "{nombre}" to doubleArrayOf({vals}),')
salida.append("    )")
salida.append("")
cond = hilbert(5)
s = svd_r(cond, compute_uv=False)
salida.append(f"    /** κ₂ de la matriz de Hilbert de orden 5. */")
salida.append(f"    const val COND2_HILBERT5 = {mp.nstr(s[0] / s[len(s) - 1], 30)}")
salida.append("")
salida.append("    /** exp(A) de cada matriz. */")
salida.append("    val EXPM: Map<String, Array<DoubleArray>> = mapOf(")
for nombre, m in EXPMS.items():
    salida.append(f'        "{nombre}" to {kotlin_matriz(expm(m))},')
salida.append("    )")
salida.append("")
salida.append("    /** Las matrices de entrada de EXPM (las que no se escriben a mano en la prueba). */")
salida.append("    val ENTRADAS_EXPM: Map<String, Array<DoubleArray>> = mapOf(")
for nombre, m in EXPMS.items():
    salida.append(f'        "{nombre}" to {kotlin_matriz(m)},')
salida.append("    )")
salida.append("")
salida.append("    /** Las matrices de entrada de SINGULARES. */")
salida.append("    val ENTRADAS_SINGULARES: Map<String, Array<DoubleArray>> = mapOf(")
for nombre, m in SVDS.items():
    salida.append(f'        "{nombre}" to {kotlin_matriz(m)},')
salida.append("    )")
def vec_complejo(w):
    pares = sorted([(mp.nstr(mp.re(x), 30), mp.nstr(mp.im(x), 30)) for x in w], key=lambda p: (float(p[0]), float(p[1])))
    return pares

salida.append("")
salida.append("    /** Valores propios (re, im) de matrices generales, ordenados por (re, im). */")
salida.append("    val AUTOVALORES_GENERALES: Map<String, Array<DoubleArray>> = mapOf(")
for nombre, m in GENERALES.items():
    w = mp.eig(m, left=False, right=False)
    pares = vec_complejo(w)
    filas = ", ".join(f"doubleArrayOf({a}, {b})" for a, b in pares)
    salida.append(f'        "{nombre}" to arrayOf({filas}),')
salida.append("    )")
salida.append("")
salida.append("    val ENTRADAS_GENERALES: Map<String, Array<DoubleArray>> = mapOf(")
for nombre, m in GENERALES.items():
    salida.append(f'        "{nombre}" to {kotlin_matriz(m)},')
salida.append("    )")
salida.append("")
salida.append("    /** Valores propios (ascendentes) de matrices simétricas. */")
salida.append("    val AUTOVALORES_SIMETRICOS: Map<String, DoubleArray> = mapOf(")
for nombre, m in SIMETRICAS.items():
    w = sorted([mp.re(x) for x in mp.eigsy(m, eigvals_only=True)])
    salida.append(f'        "{nombre}" to doubleArrayOf(' + ", ".join(mp.nstr(x, 30) for x in w) + "),")
salida.append("    )")
salida.append("")
salida.append("    val ENTRADAS_SIMETRICAS: Map<String, Array<DoubleArray>> = mapOf(")
for nombre, m in SIMETRICAS.items():
    salida.append(f'        "{nombre}" to {kotlin_matriz(m)},')
salida.append("    )")

# ---------- fase 7A: sistemas lineales A·x = b (solución exacta de mpmath con los datos tal como son en double) ----------
def fila_mp(v):
    return matrix([mpf(float(t)) for t in v])


SISTEMAS = {
    # el ejemplo del plan: solución (2, 3, -1)
    "ejemplo3": ([[2, 1, -1], [-3, -1, 2], [-2, 1, 2]], [8, -11, -3]),
    # tridiagonal 6×6 (Poisson 1D) con b = 1..6
    "tridiagonal6": ([[2, -1, 0, 0, 0, 0], [-1, 2, -1, 0, 0, 0], [0, -1, 2, -1, 0, 0], [0, 0, -1, 2, -1, 0], [0, 0, 0, -1, 2, -1], [0, 0, 0, 0, -1, 2]], [1, 2, 3, 4, 5, 6]),
    # sobredeterminado 6×3 (ajuste de una parábola a datos con ruido): mínimos cuadrados
    "ajuste6x3": ([[1, 1, 1], [1, 2, 4], [1, 3, 9], [1, 4, 16], [1, 5, 25], [1, 6, 36]], [1.2, 2.1, 2.9, 4.2, 4.8, 6.5]),
    # diagonalmente dominante 4×4 (simétrica y definida positiva)
    "dominante4": ([[10, -1, 2, 0], [-1, 11, -1, 3], [2, -1, 10, -1], [0, 3, -1, 8]], [6, 25, -11, 15]),
}
salida.append("")
salida.append("    /** Sistemas lineales (A, b) y su solución con mpmath (mínimos cuadrados si A es alta). */")
salida.append("    val SISTEMAS_A: Map<String, Array<DoubleArray>> = mapOf(")
for nombre, (a, b) in SISTEMAS.items():
    salida.append(f'        "{nombre}" to {kotlin_matriz(matrix([[mpf(float(t)) for t in f] for f in a]))},')
salida.append("    )")
salida.append("")
salida.append("    val SISTEMAS_B: Map<String, DoubleArray> = mapOf(")
for nombre, (a, b) in SISTEMAS.items():
    salida.append(f'        "{nombre}" to doubleArrayOf(' + ", ".join(mp.nstr(mpf(float(t)), 30) for t in b) + "),")
salida.append("    )")
salida.append("")
salida.append("    val SISTEMAS_X: Map<String, DoubleArray> = mapOf(")
for nombre, (a, b) in SISTEMAS.items():
    am = matrix([[mpf(float(t)) for t in f] for f in a])
    x = mp.lu_solve(am, fila_mp(b))
    salida.append(f'        "{nombre}" to doubleArrayOf(' + ", ".join(mp.nstr(x[i], 30) for i in range(x.rows)) + "),")
salida.append("    )")
salida.append("}")
destino = pathlib.Path(__file__).resolve().parents[2] / "core/src/testFixtures/kotlin/es/rafael/calcnumerica/core/testutil/ReferenciasMatrices.kt"
destino.write_text("\n".join(salida) + "\n")
print("escrito", destino)
