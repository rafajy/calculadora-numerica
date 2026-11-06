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
salida.append("}")
destino = pathlib.Path(__file__).resolve().parents[2] / "core/src/testFixtures/kotlin/es/rafael/calcnumerica/core/testutil/ReferenciasMatrices.kt"
destino.write_text("\n".join(salida) + "\n")
print("escrito", destino)
