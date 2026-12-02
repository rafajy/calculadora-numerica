# SPEC.md original (copia literal)

> Fuente: `SPEC.md` en la raíz del proyecto, copiado el 2026-11-28. Es la especificación con la que empezó la conversación (msj. 1). Las citas «SPEC §n» de ESPECIFICACIONES_BORRADOR.md se refieren a este texto. Donde la conversación lo cambió, el borrador lo indica.

# SPEC – Calculadora científica y numérica para Android (paridad funcional con CalcNum 1.24.27)

## 1. Objetivo y principios
App Android 100 % offline, en español, para estudiantes, docentes e ingenieros. Sin permiso de
Internet, sin anuncios ni analítica. Aritmética IEEE-754 doble. Toda salida numérica distingue
valor, error estimado (absoluto/relativo), residuo, iteraciones y criterio de parada; nunca se
presenta un resultado no convergido como válido. Cálculos largos cancelables y con progreso.

## 2. Navegación y niveles de uso
- Niveles reversibles guardados por proyecto:
  Simple: calculadora, variables y funciones, raíces, derivadas, integrales 1D, gráficos,
          matrices, sistemas, interpolación, explorador y conversor de unidades.
  Intermedio: lo anterior + optimización, EDO, contorno, integrales múltiples, gráficos avanzados,
          proyectos, cuaderno, parámetros, comparaciones y sensibilidad.
  Avanzado: todo, + laboratorios 1D, "Álgebra +", álgebra dispersa, 3D, métodos
          especializados, prácticas y modo docente.
- Pantalla principal = calculadora; botón "Módulos" con el catálogo; Ajustes; Ayuda con ejemplos.
- Tema claro/oscuro/sistema; disposición horizontal en dos paneles; escala de interfaz.

## 3. Calculadora y lenguaje de expresiones
- Analizador por AST propio (prohibido eval). Reales y complejos (i). Radianes o grados.
- Operadores + - * / ^ ! %, paréntesis, multiplicación implícita (2x, 2pi, 3sin(x)).
- Funciones: abs acos acosh arg asin asinh atan atan2 atanh cbrt ceil cond conj cos cosh det
  deg exp fact floor hypot im ln log log2 matnorm max min mod nCr nPr pow rad rank re rem root
  round sign sin sinh sqrt tan tanh trace trunc. Constantes: pi, e, i.
- Valores exactos demostrables en el AST: sin(pi)=0, sin(2pi)=0, cos(pi/2)=0, atan(1)=pi/4,
  múltiplos de pi/12 también en grados. PROHIBIDO redondear a 0 "porque es pequeño".
- Variables: gestor persistente; "nombre = expresión"; dependencias circulares rechazadas.
- Funciones de usuario: f(x)=..., g(x,y,a)=...; pueden llamarse entre sí; editor con
  Insertar/Editar/Duplicar/Gráfica/Eliminar; funciones tabuladas desde CSV (interpolación
  lineal por tramos, dominio explícito).
- Salidas reutilizables: Ans; modo "Historial de sesión" (e1, e2, ... pulsables, no
  persistentes); panel de 5 resultados recientes/fijados; botón "Guardar en variable" en
  CUALQUIER resultado de CUALQUIER módulo (escalares, vectores, matrices, tablas); precisión
  interna completa aunque se muestre redondeado.
- Teclado propio: 35 teclas, 7 filas; 8 familias que cambian las teclas científicas (Trig,
  Hiperb., Pot/Log, Complejos, Enteros, Combin., Mis f/x, Símbolos); perfiles y favoritos;
  deshacer/rehacer (80 pasos); botón "= Calcular" arriba y debajo del teclado. El teclado
  Android solo aparece a petición (botón) y sin mayúsculas automáticas.
- Errores en español con posición; sin avisos mientras se escribe, solo al calcular/guardar.
- Proyectos independientes: crear, duplicar, cambiar, borrar, exportar/importar JSON, fusión
  sin sobrescribir nombres; copia de recuperación antes de cada cálculo largo.

## 4. Raíces de f(x)=0
Métodos: bisección, regula falsi (Illinois), secante, Newton-Raphson (derivada explícita
opcional), Newton numérico, punto fijo x=g(x), Brent, TOMS 748, Halley, Newton modificado
(multiplicidad), automático protegido (TOMS 748 si hay encierro; si no, Newton/secante
amortiguados). Todas las raíces en [a,b]: malla, cambios de signo, refinado, raíces
tangenciales, discontinuidades y falsos positivos (validar residuo). Laboratorio: tabla de
iteraciones, gráfica del residuo, orden de convergencia estimado, regiones de atracción,
sensibilidad a parámetros. Parámetros: tolerancias abs/rel, máximo de iteraciones.

## 5. Derivación numérica
Orden 1 a 4; progresivas, regresivas, centradas de orden alto, Richardson; derivadas parciales
(argumento elegible); paso h automático o manual; barrido de h con tabla (h, aproximación,
discrepancia, redondeo); paso complejo (solo si la expresión es analítica); detección de esquinas;
derivación de datos CSV por ajuste polinómico local; jacobiano de F, hessiana de f y condición.

## 6. Integración 1D
Rectángulo izquierdo/derecho (simple y compuesto), punto medio, trapecio simple y compuesto,
Simpson 1/3, Simpson 3/8, Simpson compuesto, Simpson adaptativo, Romberg, Gauss-Legendre 5,
Gauss-Kronrod adaptativo, Gauss-Kronrod 15/7 global con cola de prioridad, tanh-sinh, límites
inf/-inf, Filon para f(x)·sin(wx) y f(x)·cos(wx), valor principal de Cauchy g(x)/(x-c), puntos
especiales que dividen el intervalo, función acumulada F(x)=integral de a a x (tabla, gráfica,
CSV y guardado como función tabulada). Tabla y curva de convergencia. Cada formulario habilita
solo los parámetros que usa el método elegido y explica por qué.

## 7. Integrales múltiples
Dobles y triples; Gauss-Legendre de 3 o 5 puntos en producto tensorial con duplicación de
subdivisiones y estimación del error entre mallas; límites que dependen de variables externas;
coordenadas polares, cilíndricas y esféricas con su jacobiano.

## 8. Gráficos
2D: cartesianas (varias), paramétricas, polares, implícitas F(x,y)=0, contorno de z=f(x,y);
zoom con pellizco, arrastre, coordenadas al tocar; asíntotas sin unir; explorador de raíces,
extremos e intersecciones; deslizadores para parámetros de funciones multivariables; exportar
PNG y CSV. 3D: superficies z=f(x,y) y curvas (x(t),y(t),z(t)) con giro y zoom táctil.

## 9. Matrices y valores propios
Editor por celdas; matrices guardadas como variables; generadores (identidad, Hilbert,
Vandermonde, tridiagonal, diagonal, SPD, aleatoria con semilla). Operaciones: A+B, A-B, A*B,
A', A^k, kron, expm. Descomposiciones: LU con pivoteo, QR Householder, QR con pivoteo, Cholesky,
LDLt, SVD estable (no vía A'A). det, inv, pinv, rango (por SVD), traza, normas 1/2/inf/Frobenius,
cond. Espacios fundamentales, proyección ortogonal, mínimos cuadrados de norma mínima,
perturbación y condición, mapa de calor y patrón de dispersión, comparar descomposiciones.
Valores propios: Jacobi (simétricas, con vectores) y forma de Schur real (espectro general con
complejos); vectores propios generales por iteración inversa.

## 10. Sistemas de ecuaciones
Lineales: Gauss/LU, QR/mínimos cuadrados, Jacobi, Gauss-Seidel, SOR (explorar w), gradiente
conjugado (comprobar SPD). Recomendador de método, comparación, condicionamiento y sensibilidad,
diagnóstico de una solución x dada (residuo, error relativo).
Dispersos: entrada COO o tridiagonal; CSR; GMRES(m), BiCGSTAB, PCG, MINRES; precondicionadores
Jacobi, ILU(0), IC(0); siempre comprobar el residuo verdadero.
No lineales F(x)=0: Newton con jacobiano central numérico y amortiguación, Broyden amortiguado,
Levenberg-Marquardt, dogleg, continuación en parámetro F(x,lambda)=0. Un jacobiano singular
con residuo pequeño NO certifica una raíz.

## 11. Optimización
1D: sección áurea, Brent. nD sin restricciones: gradiente, Newton (hessiano numérico), BFGS,
Nelder-Mead, coordenadas. Con restricciones: penalización / Lagrangiano aumentado (igualdades,
desigualdades, cotas), L-BFGS con cotas, SQP, región de confianza. Además: multinicio, frente
de Pareto (suma ponderada, épsilon-restricción), clasificar punto estacionario (hessiana),
sensibilidad paramétrica, curvas de nivel con trayectoria de iteraciones, comparación.
Se informa de "mínimo local candidato"; nunca se afirma optimalidad global.

## 12. Interpolación y ajuste de datos
Entrada manual o CSV. Newton (diferencias divididas), Lagrange baricéntrico, Hermite (con
derivadas), spline cúbico natural (mostrar el polinomio de cada tramo), regresión polinómica por
QR (ponderada; robusta Huber o Soft-L1 por IRLS; errores estándar; IC 90/95/99 %), ajuste no
lineal Levenberg-Marquardt. Fórmulas legibles término a término + copia a precisión completa.

## 13. EDO de valor inicial
Sistemas y orden superior (una ecuación por línea, estados y1, y2...). Explícitos: Euler,
Ralston, Heun, punto medio, RK4, Dormand-Prince RK45 adaptativo (rtol, atol, salida densa).
Implícitos (Newton interno): Euler implícito, trapecio implícito, BDF2. Multipaso: AB2, AB4,
AB2-AM2 y AB4-AM4 predictor-corrector. Implícitos adaptativos con eventos g(t,y)=0 (tiempo del
evento, residuo de g). Refinamiento de malla, comparativa de 2-4 esquemas, tabla, gráfica,
diagrama de fases. Aviso de rigidez si se rechazan muchos pasos.

## 14. Problemas de contorno (página propia, separada de las EDO)
Disparo: y''=g(t,y,y') con ajuste del parámetro libre (y'(a) o y(a)) por secante/Newton;
mostrar el valor ajustado. Diferencias finitas: y''=p(t)y'+q(t)y+r(t), N subintervalos,
algoritmo de Thomas, memoria lineal. Condición INDEPENDIENTE en cada extremo: Dirichlet (y),
Neumann (y', puntos fantasma de orden 2) o Robin cy*y + cd*y' = gamma. Tabla de puntos y
gráfica. Detectar Neumann-Neumann incompatible o sin unicidad. Intervalo, pasos y tolerancia
propios (no compartidos con las EDO de valor inicial).

## 15. Herramientas transversales
- Comprobación posterior automática en raíces, derivadas, integrales, sistemas y optimización.
- Comparación y sensibilidad de métodos; laboratorio de convergencia con tabla exportable.
- Cuaderno: hasta 250 celdas (expresiones y notas), recálculo reactivo por dependencias.
- Conversor de unidades: 23 magnitudes (longitud, superficie, volumen, masa, temperatura,
  diferencia de temperatura, tiempo, velocidad, aceleración, fuerza, presión, energía,
  potencia, ángulo, frecuencia, información digital decimal/binaria, densidad, caudal,
  concentración molar, corriente, tensión, resistencia, carga); admite expresiones.
- CSV: separador y decimal configurables (coma española), cabecera opcional, BOM.
- Informes PDF offline (texto, tablas, gráficas vectoriales) mediante el selector de documentos.
- Modo docente: fichas de cada método (fórmula, hipótesis, ejemplo, paso a paso). Prácticas
  generadas con semilla reproducible, dificultad, autocorrección con tolerancias, pistas,
  progreso por proyecto y PDF con/sin soluciones.

## 16. Requisitos no funcionales
minSdk 24. Funciona en móviles de 320 px de ancho y en horizontal sin que el teclado tape ni
desplace las teclas. Botón Atrás de Android coherente. Sin bloqueos de la interfaz.
Pruebas automáticas de todos los métodos con valores de referencia y de la interfaz en
tamaños de pantalla móviles.
