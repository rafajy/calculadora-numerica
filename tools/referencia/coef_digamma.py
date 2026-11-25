"""Coeficientes de ψ(x) = Σ cₖ (x − x₀)ᵏ alrededor de su raíz positiva x₀ (fase 28A), para `special/Digamma.kt`.

cₖ = ψ⁽ᵏ⁾(x₀)/k! = (−1)^(k+1) ζ(k + 1, x₀) para k ≥ 1 (ζ de Hurwitz), c₀ = 0. x₀ se parte en dos doubles (alto + bajo).
Uso: tools/referencia/.venv/bin/python tools/referencia/coef_digamma.py
"""
from mpmath import mp, mpf, findroot, digamma, zeta, nstr

mp.dps = 50
x0 = findroot(digamma, mpf('1.46'))
alto = float(x0)
bajo = float(x0 - mpf(alto))
print('alto =', repr(alto), ' bajo =', repr(bajo))
for k in range(1, 43):
    c = (-1) ** (k + 1) * zeta(k + 1, x0)
    print(nstr(c, 20) + ',')
