# Plantillas del paso a paso: {columna} de la tabla de iteraciones del método
ENC = "Paso {k}: el encierro va de a = {a} a b = {b} (f(a) = {f(a)}, f(b) = {f(b)}); el nuevo punto es x = {x}, con f(x) = {f(x)}."
ABIERTO = "Iterado {k}: x = {x}, f(x) = {f(x)}; el último paso movió x en |Δx| = {|Δx|}."
REGLA = "Con n = {n} subintervalos, I(n) = {I(n)}; respecto a la malla anterior cambia {diferencia}, orden observado {orden}."
TRAMO = "Tramo aceptado [{a}, {b}]: aporta {integral} con un error estimado de {error}."
GLOBAL = "Tras la subdivisión {subdivisión}: integral {integral}, error estimado {error estimado} ({evaluaciones} evaluaciones)."
LIN = "Iteración {iteración}: residuo ‖r‖∞ = {‖r‖∞}, cambio ‖Δx‖∞ = {‖Δx‖∞} y error hacia atrás η = {error hacia atrás η}."
KRYLOV = "Iteración {iteración}: residuo estimado {‖r‖₂ (estimado)}, error hacia atrás η ≈ {error hacia atrás η (estimado)}."
NL = "Iteración {iteración}: ‖F‖∞ = {‖F‖∞}, paso ‖δ‖∞ = {‖paso‖∞}"
PASOS.update({
 "BISECCION": ENC,
 "ILLINOIS": "Paso {k}: el encierro va de a = {a} a b = {b}; la cuerda corta el eje en x = {x}, con f(x) = {f(x)}.", "TOMS748": ENC, "RAICES_AUTOMATICO": ENC,
 "BRENT": "Paso {k}: la mejor aproximación es x = {x}, con f(x) = {f(x)}; los otros dos puntos del método son a = {a} y c = {c}.",
 "SECANTE": ABIERTO, "NEWTON": ABIERTO, "NEWTON_NUMERICO": ABIERTO, "HALLEY": ABIERTO,
 "PUNTO_FIJO": "Iterado {k}: x = {x}; g(x) − x = {f(x)}; el último paso movió x en |Δx| = {|Δx|}.",
 "TODAS_LAS_RAICES": "Raíz {k}: x = {x}, con f(x) = {f(x)}.",
 "REGIONES_ATRACCION": "Desde x₀ = {x₀} el método llega a {raíz} en {iteraciones} iteraciones.",
 "SENSIBILIDAD_RAIZ": "λ = {λ}: la raíz es x* = {x*}, su derivada dx*/dλ = {dx*/dλ} y la condición κ = {κ}.",
 "DERIV_RICHARDSON": "Fila {k}: con h = {h} la diferencia centrada da {T(k,0)}; la primera extrapolación, {T(k,1)}.",
 "DERIV_BARRIDO_H": "h = {h}: D(h) = {D(h)}; difiere de D(2h) en {discrepancia} y el redondeo es ≈ {redondeo}.",
 "INTEG_RECT_IZQUIERDO": REGLA, "INTEG_RECT_DERECHO": REGLA, "INTEG_PUNTO_MEDIO": REGLA, "INTEG_TRAPECIO": REGLA,
 "INTEG_SIMPSON_13": REGLA, "INTEG_SIMPSON_38": REGLA, "INTEG_GAUSS_LEGENDRE5": REGLA,
 "INTEG_SIMPSON_ADAPTATIVO": TRAMO, "INTEG_GK_ADAPTATIVO": TRAMO,
 "INTEG_GK_GLOBAL": GLOBAL, "INTEG_INFINITOS": GLOBAL,
 "INTEG_ROMBERG": "Nivel {k}: el trapecio con n = {n} tramos da R(k,0) = {R(k,0)}; la primera extrapolación, R(k,1) = {R(k,1)}.",
 "INTEG_TANH_SINH": "Nivel {nivel} ({nodos} nodos): integral {integral}; cambia {diferencia} respecto al nivel anterior.",
 "INTEG_FILON": "Con {subintervalos} subintervalos: integral {integral}; cambia {diferencia} al duplicarlos.",
 "INTEG_VALOR_PRINCIPAL": "Tramo {tramo}, de {a} a {b}: aporta {integral} con un error estimado de {error}.",
 "INTEG_ACUMULADA": "F({x}) = {F(x)}, con un error acumulado de {error acumulado}.",
 "EDO_REFINAMIENTO": "h = {h} ({pasos} pasos): el estado final cambia {cambio} respecto a la malla anterior; orden observado {orden}.",
 "MULTI_DOBLE": "Malla de {subdivisiones} subdivisiones ({nodos} nodos): integral {integral}; cambia {diferencia} respecto a la anterior.",
 "MULTI_TRIPLE": "Malla de {subdivisiones} subdivisiones ({nodos} nodos): integral {integral}; cambia {diferencia} respecto a la anterior.",
 "SISTEMAS_JACOBI": LIN, "SISTEMAS_GAUSS_SEIDEL": LIN, "SISTEMAS_SOR": LIN, "SISTEMAS_GRADIENTE_CONJUGADO": LIN,
 "SPARSE_PCG": KRYLOV, "SPARSE_MINRES": KRYLOV, "SPARSE_GMRES": KRYLOV, "SPARSE_BICGSTAB": KRYLOV,
 "NOLINEAL_NEWTON": NL + " y amortiguación α = {α (amortiguación)}.", "NOLINEAL_BROYDEN": NL + " y amortiguación α = {α (amortiguación)}.",
 "NOLINEAL_LM": NL + " y parámetro μ = {μ (amortiguación)}.", "NOLINEAL_DOGLEG": NL + " y radio de confianza Δ = {Δ (radio de confianza)}.",
 "OPT_GRADIENTE": "Iteración {iteración}: f(x) = {f(x)}, ‖∇f‖∞ = {‖∇f‖∞}, paso {‖paso‖∞} con α = {α}.",
 "OPT_NEWTON": "Iteración {iteración}: f(x) = {f(x)}, ‖∇f‖∞ = {‖∇f‖∞}, paso {‖paso‖∞}; modificación de la hessiana τ = {τ (modificación de H)}.",
 "OPT_BFGS": "Iteración {iteración}: f(x) = {f(x)}, ‖∇f‖∞ = {‖∇f‖∞}, paso {‖paso‖∞} con α = {α (Wolfe)}.",
 "OPT_NELDER_MEAD": "Iteración {iteración}: mejor vértice f = {f(mejor vértice)}, tamaño del símplice {tamaño del símplice} ({evaluaciones de f} evaluaciones).",
 "OPT_COORDENADAS": "Ciclo {iteración}: f(x) = {f(x)}, desplazamiento del ciclo {‖desplazamiento del ciclo‖∞} ({evaluaciones de f} evaluaciones).",
 "OPT_PENALIZACION": "Iteración externa {iteración externa} con μ = {μ}: f(x) = {f(x)}, violación {violación} ({iteraciones internas} iteraciones internas).",
 "OPT_LAGRANGIANO": "Iteración externa {iteración externa} con μ = {μ}: f(x) = {f(x)}, violación {violación} ({iteraciones internas} iteraciones internas).",
 "OPT_SQP": "Iteración {iteración}: f(x) = {f(x)}, violación {violación}, dirección ‖d‖∞ = {‖d‖∞} con α = {α}.",
 "OPT_LBFGSB": "Iteración {iteración}: f normalizada {f (normalizada)}, gradiente proyectado {‖gradiente proyectado‖∞}, paso {‖paso‖∞} con α = {α}.",
 "OPT_REGION_CONFIANZA": "Iteración {iteración}: f normalizada {f (normalizada)}, gradiente proyectado {‖gradiente proyectado‖∞}, paso {‖paso‖∞}, radio Δ = {Δ}.",
 "OPT_MULTINICIO": "Arranque {arranque}: termina con f = {f final} y ‖∇f‖∞ = {‖∇f‖∞} tras {iteraciones} iteraciones (mínimo nº {mínimo nº (0 = ninguno)}).",
 "LABORATORIO_CONVERGENCIA": "Nivel {k}: h = {h}, valor {valor}, error {error real}, orden observado {orden}.",
 "ANALISIS_SENSIBILIDAD": "a = {a}: resultado {valor}, derivada {d valor/da}, condición κ = {condición κ}.",
})
