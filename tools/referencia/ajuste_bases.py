"""Referencia de la fase 19M: ajuste con las bases sin(x), exp(x), 1 de los datos del ejemplo (EJEMPLO_BASES), a 50 dígitos.

Mínimos cuadrados por las ecuaciones normales en alta precisión (con 50 dígitos no hay pérdida que importe), errores estándar y R².
"""
from mpmath import mp, mpf, matrix, sin, exp, sqrt, lu_solve, inverse

mp.dps = 50
datos = "0, -0.539\n0.25, 0.058\n0.5, 0.724\n0.75, 1.414\n1, 1.909\n1.25, 2.748\n1.5, 3.229\n1.75, 3.873\n2, 4.510\n2.25, 5.339\n2.5, 6.270\n2.75, 7.620\n3, 9.360\n3.25, 11.707\n3.5, 14.832\n3.75, 19.178\n4, 24.791"
xs, ys = zip(*[(mpf(a), mpf(b)) for a, b in (l.split(",") for l in datos.split("\n"))])
bases = [sin, exp, lambda x: mpf(1)]
n, m = len(xs), len(bases)
A = matrix(n, m)
for i in range(n):
    for k in range(m):
        A[i, k] = bases[k](xs[i])
b = matrix(ys)
N = A.T * A
c = lu_solve(N, A.T * b)
r = b - A * c
ssr = sum(v ** 2 for v in r)
media = sum(ys) / n
sst = sum((v - media) ** 2 for v in ys)
s2 = ssr / (n - m)
inv = inverse(N)
print("coeficientes", [mp.nstr(c[k], 17) for k in range(m)])
print("errores", [mp.nstr(sqrt(s2 * inv[k, k]), 17) for k in range(m)])
print("sigma", mp.nstr(sqrt(s2), 17), "R2", mp.nstr(1 - ssr / sst, 17))
x0 = mpf("2.5")
print("y(2.5)", mp.nstr(sum(c[k] * bases[k](x0) for k in range(m)), 17))
