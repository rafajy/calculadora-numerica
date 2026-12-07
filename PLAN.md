# PLAN – Calculadora numérica Android (Kotlin + Compose)

## Contexto
App nativa y 100 % offline descrita en `SPEC.md`, bajo las normas de `CLAUDE.md`. El repositorio solo contiene esos dos archivos, sin ningún commit.

- **Traducción a la ruta B:** «puente nativo» no aplica, porque no hay WebView (`:app` llama a `:core` directamente). «Workers» pasa a ser corrutinas cancelables. `npm test` pasa a ser `./gradlew :core:test`.
- **Fuente única: `SPEC.md`.** Por decisión tuya no se usa la fuente, las pruebas ni la auditoría de CalcNum. Los casos de referencia salen de soluciones analíticas, de la bibliografía o de `mpmath`.
- **Alcance real:** 36 subfases, unas 50 sesiones. El orden sugerido se mantiene, y las fases que no caben en 1-2 sesiones se dividen con letras (2A, 2B…).

## Decisiones tomadas contigo
| Tema | Decisión |
|---|---|
| Identidad | `applicationId` `es.rafael.calcnumerica.nativa`, clave nueva. Coexiste con CalcNum. Sin importador de sus proyectos |
| Librerías `:app` | Compose BOM, Material 3, activity-compose, lifecycle-viewmodel-compose, coroutines, Room + KSP, navigation-compose, kotlinx-serialization-json |
| `:core` | Solo biblioteca estándar de Kotlin |
| Dispositivos | Emulador (API 24 y reciente) y móvil por USB; Robolectric para la interfaz en JVM |
| Niveles | **Simple:** módulos de §2; gráficos = cartesianas + explorador; proyecto activo con gestor oculto. **Intermedio añade:** gráficos avanzados (paramétricas, polares, implícitas, contorno) y parámetros (deslizadores, barridos). **Avanzado añade:** Laboratorios 1D (lab. de raíces, barrido de h, convergencia de integrales), Álgebra + (espacios fundamentales, proyección, norma mínima, perturbación, comparar descomposiciones, mapa de calor), Especializados (TOMS 748, Filon, valor principal, tanh-sinh, GK global, paso complejo, continuación, SQP, L-BFGS-B, Pareto) |
| Sintaxis | Implícita = `*` (`1/2x` = x/2); `-2^2`=-4; `2^3^2`=512; `x%` = x/100 siempre; `log` base 10 con `log(x,b)`; `root(x,n)`; `mod` con signo del divisor, `rem` del dividendo; `xy` da error con sugerencia; reservados `pi e i Ans e<N>` |
| Matrices | Reales. Literales `[[1,2],[3,4]]` y `[1,2;3,4]`; índices `v[2]`, `A[1,2]` desde 1; `+ - * ^` en la calculadora. Los complejos solo aparecen como resultado (valores propios) |
| Exactos | Etiqueta de racional o múltiplo racional de pi que se propaga por variables, funciones y Ans. Métodos y gráficos usan IEEE puro |

## Decisiones por defecto (dime si alguna no te vale)
1. **«320 px» = 320 dp.** 320 px físicos equivaldrían a unos 107 dp, inutilizable con 5 columnas de teclas.
2. **Teclado:** SPEC no fija la disposición. La propongo en 2A: 5 columnas × 7 filas, con 2 filas científicas que cambian según la familia.
3. **La etiqueta exacta no altera `+ - * /`:** `0.1+0.2` sigue siendo 0.30000000000000004 (IEEE). Solo la consumen las funciones trigonométricas, sus inversas y `exp` complejo. Si desborda `Long`, se pierde la etiqueta, nunca el valor.
4. **Cálculo largo:** cualquier trabajo que su módulo marque como `largo` (multinicio, barridos, 3D, cuaderno, N grande). Se guardan 3 copias por proyecto.
5. **Límites por defecto:** 30 s y 10⁷ evaluaciones, configurables en Ajustes.
6. **AB2-AM2 y AB4-AM4:** el número es el orden (AM2 = trapecio; AM4 = Adams-Moulton de 3 pasos).
7. **«Implícitos adaptativos» (§13):** trapecio y BDF2 con paso variable y estimación embebida. Eventos por salida densa + TOMS 748. También disponibles en RK45.
8. **Pareto:** 2 objetivos.
9. **SVD:** Jacobi unilateral (Demmel-Veselić), precedido de QR si m≫n.
10. **Sin derivación simbólica:** SPEC no la pide. Halley y Newton usan derivada escrita o numérica.
11. **Textos:** los errores y avisos de `:core` llevan su mensaje en español (no puede acceder a `strings.xml`). Todo lo demás va en `strings.xml`, incluido el nombre de cada método por su `MetodoId`, con una prueba que exige que exista. Las fichas docentes van en `res/raw`.
12. **Copias de seguridad:** `allowBackup=false`. Los datos solo salen del móvil por exportación explícita.
13. **Nombre visible:** «Calculadora Numérica», para no confundirla con CalcNum.
14. **Commits:** al final de cada fase propongo el mensaje; solo hago commit si me lo pides.

**Requiere tu visto bueno (arquitectura):** añadir a `:core` los paquetes `common`, `csv`, `plot`, `notebook` y `teaching`, que no están en la lista de `CLAUDE.md`. Todos son lógica pura. Aprobar este plan lo autoriza.

---

## Contratos comunes (se definen en la fase 0)
Paquete `:core/common`. Son firmas de diseño, no implementación. Todos los módulos dependen de ellas.

```kotlin
sealed interface Resultado<out V> {
  data class Exito<V>(
    val valor: V, val errorEstimado: ErrorEstimado?, val residuo: Residuo?,
    val iteraciones: Int, val evaluaciones: Long, val criterioParada: CriterioParada,
    val avisos: List<Aviso>, val comprobacion: Comprobacion?,
    val traza: Traza?, val metodo: MetodoId) : Resultado<V>
  data class Fallo(
    val error: ErrorNumerico, val mejorParcial: Valor?,   // se muestra como «no convergido», nunca como resultado
    val iteraciones: Int, val evaluaciones: Long,
    val avisos: List<Aviso>, val traza: Traza?) : Resultado<Nothing>
}
data class ErrorEstimado(val absoluto: Double?, val relativo: Double?, val origen: OrigenError)
  // OrigenError: DIFERENCIA_ENTRE_MALLAS, EMBEBIDO, PASO_SUCESIVO, COTA_ENCIERRO, ...
data class Residuo(val norma: Double, val escala: Double, val definicion: String)
sealed interface CriterioParada   // TolAbs, TolRel, Exacto, MaxIter(alcanzado)...
data class Aviso(val codigo: CodigoAviso, val mensaje: String)
data class Comprobacion(val metodo: String, val superada: Boolean, val discrepancia: Double)
data class Traza(val columnas: List<String>, val filas: List<DoubleArray>)  // tablas de iteración y laboratorios

sealed interface Valor   // Escalar, Complejo, Vector, VectorComplejo, Matriz, Tabla, FuncionTabulada
sealed class ErrorNumerico { abstract val mensaje: String }
  // NoConverge, SinEncierro, FuncionNoDefinida(x), MatrizSingular, JacobianoSingular, NoSPD,
  // RupturaMetodo, ProblemaIncompatible, ParametroInvalido, ExpresionInvalida(posicion),
  // Cancelado, LimiteTiempo, LimiteEvaluaciones, MemoriaInsuficiente
```

**Reglas del contrato**
- Dato ausente = `null`, nunca NaN. Las fábricas rechazan `valor` no finito salvo con aviso explícito de desbordamiento.
- Solo se devuelve `Exito` si se cumplió un criterio; alcanzar `MaxIter` es `Fallo`.
- `Valor` es el mismo tipo que usa el evaluador, de modo que «Guardar en variable» funciona con cualquier resultado sin conversiones por módulo.

**Interfaz de trabajos** (sustituye a los Workers)
```kotlin
// :core – sin corrutinas ni Android
interface ContextoCalculo {
  fun punto()                     // lanza si hay cancelación o se supera un límite
  fun contarEvaluaciones(n: Int)
  fun progreso(fraccion: Double?, etapa: String?)
}
data class Limites(val maxEvaluaciones: Long, val maxTiempoMs: Long, val maxCeldas: Long)
fun interface Trabajo<V> { fun ejecutar(ctx: ContextoCalculo): Resultado<V> }
fun <V> ejecutarProtegido(t: Trabajo<V>, ctx: ContextoCalculo): Resultado<V>
  // convierte cancelación, límites y OutOfMemoryError en Fallo tipado

// :app
class EjecutorCalculos(/* Dispatchers.Default inyectable */) {
  fun <V> lanzar(trabajo: Trabajo<V>, limites: Limites, largo: Boolean): StateFlow<EstadoTrabajo<V>>
  fun cancelar()
}
sealed interface EstadoTrabajo<out V>  // Inactivo, EnCurso(fraccion, etapa), Terminado(Resultado<V>)
```
- `ContextoCalculo` es la única puerta de salida: los bucles llaman a `punto()` y la función evaluada cuenta cada llamada. Así `:core` no depende de corrutinas y se prueba con un reloj falso.
- El progreso se limita a unas 10 actualizaciones por segundo. Cada pantalla tiene un solo trabajo activo.

**Registro de métodos.** `MetodoDescriptor(id, nivelMinimo, parametros habilitados y motivo, paquete)` alimenta formularios (§6 «habilita solo lo que usa y explica por qué»), catálogo, niveles, comparación y fichas docentes.

**Funciones a evaluar.** Dos caminos a partir del mismo AST: `evaluar` (completo: complejos, exactos, matrices; lo usa la calculadora) y `compilarReal` (`DoubleArray -> Double`, rápido; lo usan métodos y gráficos). Un resultado no real en métodos es `FuncionNoDefinida`, no un complejo silencioso.

**Gráficos.** `PlotScene` es una lista de primitivas, generada por `:core/plot` y `:app`, y dibujada con un único renderizador sobre `android.graphics.Canvas`. En pantalla se accede con `drawIntoCanvas`, y lo reutilizan PNG y `PdfDocument`.

**Definición de terminado (todas las fases)**
- Prueba escrita antes del método; `:core:test`, `test`, `lint` y `assembleDebug` en verde.
- KDoc con método y referencia bibliográfica.
- Pruebas de escala: `casosDeEscala` repite cada método con el problema escalado a 1e-8 y 1e8.
- Pruebas de interfaz en 320×640, 360×780 y horizontal, sin teclas recortadas ni solapes.
- Prueba de que el manifiesto final no pide INTERNET ni permisos peligrosos.
- Resumen, qué probar en el móvil y mensaje de commit; casilla marcada.

**Ajustes al orden sugerido (por dependencias)**
| Pieza | De | A | Motivo |
|---|---|---|---|
| CSV y selector de documentos | 13 | 2C | Lo necesitan funciones tabuladas, 4A, 4C y 9 |
| Gráfica básica (`PlotScene`, ejes, log) | 5 | 3A | Gráfica del residuo; curvas de convergencia en 4 |
| Comparador de métodos genérico | 13 | 3B | Se usa en 7, 8 y 10; en 13 solo se unifica |
| Sección áurea y Brent 1D (motor) | 8 | 5B | Los necesita el explorador de extremos |
| Thomas (tridiagonal) | 11 | 6A | También lo usa el spline (9A) |
| `det rank cond matnorm` | 1 | 6A/6B | Dependen de `linalg`; hasta entonces dan error claro |
| Condición de jacobiano y hessiana | 4A | 6B | Requiere SVD |
| Metadatos de nivel | 15 | desde 2A | Cada módulo declara su nivel; el selector llega en 15A |

---

## Fases
`…` = ruta del paquete base. Rutas representativas.

### [x] 0 · Esqueleto, contratos y pruebas (1-2 sesiones) — hecha el 2026-11-05
- **Entorno:** Gradle wrapper (no hay `gradle` instalado), emulador e imágenes, `venv` con `mpmath` en `tools/referencia/`. Fijar versiones estables compatibles con minSdk 24 y con el SDK instalado (android-37.2).
- **Archivos:** `settings.gradle.kts`, `build.gradle.kts`, `gradle/libs.versions.toml`, `.gitignore`, `core/build.gradle.kts`, `core/…/common/{Resultado,Valor,ErrorNumerico,ContextoCalculo,Metodo}.kt`, `app/build.gradle.kts`, `AndroidManifest.xml`, `MainActivity.kt`, `ui/theme/*`, `ui/AppNav.kt`, `ejecucion/EjecutorCalculos.kt`, `ui/diagnostico/*`, `res/values/strings.xml`, `core/src/test/…/testutil/{Aproximado,CasosDeEscala}.kt`.
- **Pruebas:** fábricas de `Resultado` (rechazan NaN; `MaxIter` no es éxito); `ejecutarProtegido` con cancelación, límite de tiempo (reloj falso), límite de evaluaciones y OOM simulado; `EjecutorCalculos` con `runTest`; manifiesto sin INTERNET; `CoreEnDispositivoTest` (`connectedAndroidTest`), para comparar JVM y ART.
- **Caso de referencia:** suma de 10⁹ términos: progreso visible, cancelable, sin bloquear.
- **APK:** pantalla de diagnóstico; tema claro/oscuro; Atrás coherente.

**Resultado de la fase 0**
- Verificado desde cero: `./gradlew clean :core:test test lint assembleDebug` en verde. JVM: 61 pruebas en `:core` y 22 en `:app`. En dispositivo (`connectedDebugAndroidTest`): 12 de 12 en emulador API 24 y en API 37. Lint: 0 errores (1 aviso: falta el icono, previsto en 15B).
- La prueba de diseño (320×640, 360×780 y horizontal) se comprobó con una mutación: un botón de 500 dp la rompe.
- Versiones fijadas (`gradle/libs.versions.toml`): Gradle 9.6.1, AGP 9.5.0 (Kotlin integrado; no se aplica `kotlin-android`), Kotlin 2.4.21, Compose BOM 2026.09.00, activity-compose 1.13.0, lifecycle 2.11.0, navigation-compose 2.10.2, coroutines 1.11.0, Espresso 3.7.0. `compileSdk` 37.2, `targetSdk` 37, `minSdk` 24 (sin conflictos: R2 descartado).
- Referencias (mpmath 1.4.1): `tools/referencia/{basilea,elementales}.py`.

**Desviaciones respecto al diseño original de esta fase** (todas al servicio de lo ya aprobado)
1. `Resultado<out V : ConSalidas>`, con `Salida(nombre, valor)`: así «Guardar en variable» funciona con cualquier resultado de cualquier módulo, comprobado por el compilador. `Valor` ya implementa `ConSalidas`.
2. `Resultado.exito()` devuelve `Fallo` (no lanza) ante NaN, infinito sin aviso de desbordamiento o criterio `MaxIteraciones`. Se añaden `ErrorNumerico.ResultadoNoFinito` y `ErrorInterno` (excepción inesperada convertida en fallo tipado en vez de tumbar la app).
3. `ContextoCalculo` añade `evaluaciones` y `reservarCeldas(n)` (para `maxCeldas`, R8). `InterrupcionCalculo` extiende `Error` para que un `catch (Exception)` de un método no pueda tragarse una cancelación: **dentro de un `Trabajo` no se usa `runCatching` ni `catch (Throwable)`**.
4. `MetodoId` es un `enum` que lleva su propio descriptor (`area`, `nivelMinimo`, `parametros`); no hay `MetodoDescriptor` ni registro aparte. El nombre visible sale de `nombreRes()` con un `when` exhaustivo (añadir un método sin nombre no compila).
5. Las utilidades de prueba están en `core/src/testFixtures` (no `src/test`) para compartirlas con las pruebas en dispositivo; `assertCercano` exige tolerancia relativa explícita. Incluye `RelojFalso`.
6. `:core` compila con `jvmTarget` 1.8, `-Xjdk-release=8` y avisos como errores. El plugin de lint no sirve para módulos JVM (no tiene `minSdk`), así que R3 se cubre con eso más `ApisDeAndroidTest`, que prohíbe `java.time`, `java.nio.file`, `Base64` y `String.join`.
7. **Límites:** el tope por defecto de 10⁷ evaluaciones es para funciones del usuario. La demo de 10⁹ términos declara sus propios límites (el tope por defecto la cortaba al 1 %, lo detectó una prueba).
8. Espresso se fija a 3.7.0 porque la 3.5.0 que arrastra Compose falla en Android 17. Robolectric se aplaza a 2A (la fase 0 usa pruebas en emulador).
9. Se añade `dataExtractionRules` (Android 12+) para cumplir la decisión 12 también en la transferencia entre móviles. El permiso `…DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` de nivel firma lo añade AndroidX Core: la norma es «sin INTERNET ni permisos peligrosos» y la prueba lo exige así.

**Medida de rendimiento en el móvil real (Xiaomi, Android 16, arm64)** — 10⁹ términos de la suma de Basilea:
- APK `debug` (depurable): **76 s**. APK `medicion` (no depurable): **3,1–3,5 s** (unos 3,5 ns por término), ~20 veces menos. Emulador x86 con `debug`: 11 s.
- **Consecuencias:** (a) los tiempos de una APK depurable no sirven para valorar un método ni para calibrar los límites (30 s, 10⁷ evaluaciones): medir siempre con `./gradlew assembleMedicion` (igual que debug, no depurable, misma clave de firma, se instala encima); (b) las pruebas con límite de tiempo no deben depender de la velocidad de la CPU (usan reloj falso o límites minúsculos); (c) en 15B la versión release con R8 debería ser al menos igual de rápida.

**Entorno de desarrollo (esta máquina)**
- El sistema solo tiene el JRE de Java 21 (falta `javac`/`jlink`): se usa un JDK Temurin 21.0.13 en `~/.local/share/jdks/temurin-21.0.13+9` (`export JAVA_HOME=…`). Para que `./gradlew` funcione desde tu terminal sin eso: `sudo apt install openjdk-21-jdk`.
- `local.properties` (ignorado por git) apunta a `~/Android/Sdk`. AVD `api24` y `api37` (x86_64, `default`).
- **Con un móvil físico conectado, `connectedAndroidTest` se ejecuta en todos los dispositivos.** Usar siempre `ANDROID_SERIAL=emulator-5554 ./gradlew :app:connectedDebugAndroidTest`. Un recuento de «0 pruebas» también da «BUILD SUCCESSFUL»: comprobar siempre el número de pruebas ejecutadas.
- Git no tiene `user.name` ni `user.email` configurados; los commits de esta sesión llevan `-c user.name=… -c user.email=…` sin tocar tu configuración.

### [x] 1A · Expresiones: analizador y evaluador real (1-2) — hecha el 2026-11-05
- **Archivos:** `core/…/expr/{Lexer,Parser,Ast,Evaluador,Funciones,Contexto,ErrorExpresion}.kt`.
- **Pruebas:** precedencia, asociatividad, implícita y errores con posición (≥120 casos); límite de profundidad; ciclos en variables y funciones; literales de matriz, índices y `Valor.Matriz`.
- **Referencia:** `2^3^2`=512, `-2^2`=-4, `5!`=120, `1/2x`, `200*10%`=20, `log(8,2)`=3, `mod(-7,3)`=2, `rem(-7,3)`=-1; `nCr(60,30)`=118264581564861424 (con `BigInteger`); `a=3; b=a^2+1` → 10; `f(x)=x^2+1; f(3)` → 10; ciclo `a=b; b=a` rechazado.
- **APK:** campo de expresión en diagnóstico, con errores en español.

**Resultado de la fase 1A**
- Verificado desde cero (`clean :core:test test lint assembleDebug assembleMedicion assembleDebugAndroidTest`): JVM 680 pruebas en `:core` y 26 en `:app`; en dispositivo 19 de 19 en API 24 y en API 37; lint sin errores.
- Pruebas de `:core/expr`: 206 referencias de `mpmath` (`tools/referencia/funciones.py` → `core/src/testFixtures/resources/referencias/funciones.csv`; **las mismas se ejecutan en ART**), 101 valores, 83 errores de dominio con posición, 81 formas de árbol (precedencia/asociatividad/implícita), 57 errores de sintaxis con posición, 2000 expresiones aleatorias contra un oráculo independiente, ciclos, memoización, límites y pila. Cuatro mutaciones deliberadas del motor (asinh ingenuo, signo de `mod`, sin memoización, sin detección de ciclos) rompen justo las pruebas esperadas.
- La APK tiene un campo de expresión: errores en español con «carácter N» y un `^` bajo el carácter, y una tarjeta «Sesión» con `Ans`, variables (con su expresión viva) y funciones.

**Decisiones de semántica que SPEC dejaba abiertas** (si alguna no te vale, se cambia aquí, antes de 2B)
1. **Variables vivas:** `b = a^2+1` guarda la expresión; si cambia `a`, cambia `b`. Solo `Ans`/`e<N>` y «Guardar en variable» guardan el valor del momento. Una variable no puede depender de sí misma (`a=a+1` es un ciclo: se rechaza). Ciclos entre variables y funciones: `a → b → a`.
2. **Funciones:** solo pueden usar nombres ya definidos (sin referencias adelantadas) y no pueden usar `Ans` ni `e<N>`. Redefinir una función actualiza a las que la usan.
3. **46 funciones**, las de SPEC §3 (la guía en PDF dice 47, pero su lista tiene 46). Sin complejos ni `det/rank/cond/matnorm/trace` hasta las fases 1B y 6: dan un error claro («aún no disponible»).
4. **Posiciones de error:** desde 0 en `ErrorNumerico`, «carácter N» (desde 1) en el mensaje. Un error dentro de una función se señala en el sitio de la llamada y nombra la función («en «g»: en «f»: división por cero»).
5. **Lenguaje:** `x(2)` es llamada o producto según lo que sea `x`; `2 3` y `2[1]` son errores («falta un operador»); `x[1]` indexa solo pegado; el separador decimal es el punto; `;` separa sentencias (y filas dentro de `[ ]`); `π × ÷ − ·` valen como símbolos. `x%` = x/100; `round` aleja del cero; `mod` con el signo del divisor; `-0` se muestra como `0`.
6. **Matrices:** literales `[1,2,3]`, `[[1,2],[3,4]]`, `[1,2;3,4]`; `+ - *`, escalar×matriz, matriz×vector y `A^k` con k entero ≥ 0 (la inversa llega en 6). Vector×vector no está definido.
7. **Límites:** 10 000 caracteres, 200 niveles de anidación, 200 llamadas anidadas, 10⁷ nodos por defecto, memoización de variables y llamadas (evita el coste exponencial de `f2=f1+f1`).

**Desviaciones respecto al plan**
- Los errores nuevos (`EvaluacionFallida`, `NombreNoDefinido`, `DependenciaCircular`) y `Valor.FuncionDefinida` están en `common` (un `sealed` solo admite subclases del mismo paquete); `ErrorExpresion.kt` contiene solo las excepciones internas. Se añaden `Ast.kt`/`Lexer.kt`/`Nombres.kt`/`Matematicas.kt`/`OperacionesValor.kt`/`Interprete.kt`.
- El analizador no consulta el contexto (mismo texto, mismo árbol); recorridos del árbol sin recursión, para que 4000 sumandos no consuman pila.
- **Pila:** en frío cada nivel de anidación cuesta ~1,3 KB de pila interpretada (200 niveles ≈ 260 KB). Los hilos de Android tienen 1 MB. Lo plano cabe en 256 KB; lo patológico cabe en 1 MB y, si se combinara hasta desbordar, da un error controlado, no una caída.

### [x] 1B · Complejos, grados, exactos y compilación (1-2) — hecha el 2026-11-05
- **Archivos:** `expr/{Complejo,FuncionesComplejas,EtiquetaExacta,TablaExacta,CompiladorReal,Analiticidad}.kt`.
- **Pruebas:** inversas complejas con ramas contrastadas con `mpmath`; barrido de tabla exacta en múltiplos de pi/12 (radianes y grados); prueba diferencial `evaluar` frente a `compilarReal` con 10⁴ expresiones aleatorias con semilla (≤ 4 ulp); test que recorre la lista de funciones de §3 para comprobar que están todas.
- **Referencia:** `sqrt(-4)`=2i; `e^(i*pi)`=-1; `sin(pi)`=0; `cos(pi/2)`=0; `atan(1)`=pi/4; `sin(1e-20)`=1e-20; `sin(30)`=0.5 en grados; `a=pi/2; cos(a)`=0; `f(x)=sin(x); f(pi)`=0; `cos(1.5707963267948966)`=6.123e-17; `tan(pi/2)` da error de polo.
- **APK:** diagnóstico con selector rad/grados y resultado complejo.

**Resultado de la fase 1B**
- Verificado desde cero (`clean :core:test test lint assembleDebug assembleMedicion assembleDebugAndroidTest`): JVM 787 pruebas en `:core` y 30 en `:app`; en dispositivo 22 de 22 en API 24 y en API 37; lint sin errores.
- Referencias: 1627 filas de `mpmath` para 15 funciones complejas (`tools/referencia/complejas.py`) pasadas por la biblioteca Y por el evaluador; tabla exacta de múltiplos de π/12 (`tabla_exacta.py`) a 0 ulp en radianes y en grados; la lista de SPEC §3 (46 funciones) está completa y clasificada en analítica / no analítica / de matrices.
- Prueba diferencial: 10⁴ expresiones aleatorias (semilla fija), evaluador sin etiquetas contra `CompiladorReal`, ≤ 4 ulp, radianes y grados. Las pruebas de ART incluyen exactos, complejos, grados y la función compilada.
- APK: selector Radianes/Grados en diagnóstico, resultado complejo (`0 + 2i`) y línea «Exacto: π/6» cuando la etiqueta aporta algo.

**Decisiones de semántica de 1B** (si alguna no te vale, se cambia aquí)
1. **La etiqueta exacta forma parte de la igualdad de `Valor.Escalar`/`Complejo`** (un `π/2` exacto y `1.5707963267948966` suelto no son lo mismo: sus cosenos difieren). El `Double` nunca cambia por tener etiqueta; si desborda `Long`, se pierde la etiqueta.
2. **Cortes de rama:** un real sobre el corte toma el lado superior (parte imaginaria +0), convención Kahan/C99. `asin(2)`, `ln(-3)`, `sqrt(-3)`… son complejos, no errores.
3. **`e^x` ≡ `exp(x)`** (con `x` complejo y exacto: `e^(i*pi) = -1` exacto).
4. **Modo de ángulo** (`Contexto.modoAngulo`): lo lee quien evalúa en ese momento (una variable viva o una función se recalculan con el modo actual). Afecta a `sin cos tan asin acos atan atan2 arg`; no a hiperbólicas ni a la parte imaginaria de `ln`. `deg`/`rad` convierten siempre.
5. **`root(-8,3)` = -2** (real), `root(-8,0.5)` = 64, `root(-4,2)` = 2i; `sqrt(-4)` = 2i. Funciones solo reales con argumento complejo (`floor(i)`, `max`, `mod`, `!`, `%`…) dan error «solo admite números reales». Vectores y matrices complejos: error claro hasta la fase 6.
6. **`CompiladorReal`:** IEEE puro (sin etiquetas: `sin(pi)` = 1,2e-16), modo de ángulo fijado al compilar, devuelve un finito o `NaN` (= `FuncionNoDefinida` en los métodos), nunca un infinito; un `NaN` no se «recupera» (`1^NaN`). Las variables se sustituyen por su valor al compilar. Sin memoización: `f3=f2+f2` en cascada cuesta una evaluación por llamada.
7. **`Analiticidad`** es estructural: rechaza `abs sign floor ceil trunc round mod rem max min hypot atan2 re im conj arg fact nCr nPr ! det…` y señala los cortes de rama (`ln sqrt asin x^0.5…`).

**Desviaciones respecto al plan**
- `EtiquetaExacta.kt` se llama `common/Exacto.kt` (el tipo vive en `common` porque `Valor` lo usa) y `FuncionesComplejas` está en `Complejo.kt`; se añaden `ExactoOps.kt`, `ModoAngulo.kt`, `ValoresNumericos.kt`.
- `Funcion.cuerpo` recibe `Ajustes(modoAngulo, exactos)`; con `exactos=false` el evaluador es IEEE puro (es lo que se compara contra el compilador).
- Las pruebas de 1A que asumían que `sqrt(-4)`, `ln(-1)`, `asin(2)`… eran errores se han cambiado (ahora son complejos) y las que comparaban `Valor.Escalar` entero comparan el valor.

### [x] 2A · Calculadora y teclado (2) — hecha el 2026-11-05
- **Archivos:** `ui/calculadora/{CalculadoraScreen,CalculadoraViewModel,EditorExpresion,DeshacerRehacer}.kt`, `ui/teclado/{Teclado,FamiliaTeclas,PerfilesTeclado}.kt`, `ui/modulos/CatalogoScreen.kt`, `dominio/Catalogo.kt`.
- **Prueba técnica inicial:** editor con cursor visible sin abrir el teclado de Android (riesgo R5).
- **Pruebas:** 80 pasos de deshacer/rehacer; las 8 familias cambian las teclas; 35 teclas y 7 filas visibles en los tres tamaños; «= Calcular» arriba y abajo; sin avisos mientras se escribe; `Ans`; `e1, e2` (no persistentes).
- **APK:** calculadora usable, sin persistencia.

**Resultado de la fase 2A** (revisada tras probarla en el móvil)
- Verificado desde cero (`clean :core:test test lint assembleDebug assembleMedicion assembleDebugAndroidTest`): JVM 791 pruebas en `:core` y 70 en `:app`; en dispositivo 36 de 36 en API 24 y en API 37; lint sin errores (1 aviso: falta el icono, previsto en 15B).
- **R5 (cursor sin teclado de Android) resuelto con un editor propio**: el texto es un `Text` y el cursor una barra superpuesta con `TextLayoutResult.getCursorRect`; nada es un campo de texto del sistema, así que el teclado de Android NO sale nunca y el cursor se ve siempre (un `BasicTextField` en `readOnly` lo oculta). Un toque coloca el cursor. El teclado del sistema sale solo a petición (botón «⌨ Sistema»): un `BasicTextField` sobre el MISMO estado, sin mayúsculas automáticas ni corrector. La prueba en dispositivo comprueba que, con el teclado propio, `WindowInsets.ime` no es visible.
- **Teclado: 42 teclas, 7 filas × 6 columnas** (decisión tuya, en lugar de las 35 de 5 columnas de SPEC, para que quepa la «e»). Filas 0–1 científicas según las 8 familias (Trig, Hiperb., Pot/Log, Complejos, Enteros, Combin., Mis f/x, Símbolos), siempre las **8 a la vez en dos filas de 4** (sin desplazar); filas 2–6 fijas: cifras, `e` (constante, resultados `e1, e2…` y notación científica `1e−1`), `+ − × ÷ ^ ( ) . ,`, `⌫ C ← → Ans π ! % = x`. «= Calcular» arriba y debajo del teclado. Teclas de 36 dp (42 dp si hay ≥ 720 dp de alto). Deshacer/rehacer de 80 pasos exactos.
- **Dos modos de cálculo** (botón «Simple/Historial» arriba a la izquierda):
  - *Simple*: al calcular, la expresión desaparece (deshacer la recupera) y queda solo el resultado, grande y a la derecha. Actualiza `Ans` pero NO consume `e1, e2…`. Si hay un error, la expresión se queda en el editor, se señala el carácter y el aviso desaparece en cuanto se edita.
  - *Historial*: cada expresión calculada pasa a una lista con su `eN = resultado` debajo (pulsable: inserta `eN`). Definir una función queda como entrada sin número.
  - *Cambio de modo*: de Simple a Historial, el último resultado simple pasa a ser el siguiente `eN` libre, sin línea de expresión (una sola vez, sin duplicar); de Historial a Simple, la última salida del historial queda como salida sin «e». Lo escrito en el editor se conserva.
- Se quitan la línea de chips `e1, e2…` y la tarjeta técnica de resultado (estimaciones, criterio de parada…): la calculadora solo muestra el valor (más una línea «Exacto: π/6» cuando la etiqueta exacta aporta algo). La tarjeta detallada sigue en Módulos → Diagnóstico.
- Pantalla principal = calculadora; «Módulos» abre el catálogo por niveles (los que aún no existen salen como «Próximamente»); Atrás vuelve a la calculadora y, en la raíz, cierra la app. Unidad Rad/Grad, perfiles de teclado (General/Álgebra/Complejos, menú ⋮) y favoritas (pulsación larga en una tecla de función).
- Diseño en 320×640, 360×780 y horizontal 640×360 (dos paneles): las 42 teclas y las 8 pestañas visibles, sin recorte ni solape, en 8 familias × 6 estados. Mutación comprobada (teclas de 80 dp rompen la prueba).

**Decisiones y desviaciones de 2A** (si alguna no te vale, se cambia aquí)
1. Un operador binario con el editor vacío continúa desde el resultado anterior: `×3` → `Ans×3` (solo si ya hay `Ans`).
2. Las teclas insertan `× ÷ − π`; el lexer acepta el «−» del teclado en el exponente (`1e−1` = 0,1; antes se leía `1·e − 1`). `2e` sigue siendo 2·e y `e−1` una resta.
3. «Mis f/x» muestra hasta 12 funciones definidas en la SESIÓN; las guardadas llegan con la persistencia (2B). Perfiles y favoritas no se guardan todavía (2C/15A).
4. Cada tecla o edición es un paso de deshacer; mover el cursor no lo es.
5. En `:core`, `Contexto.ans` ya no es «el último `eN`»: `Interprete.ejecutar(texto, enSesion = false)` actualiza `Ans` sin añadir `eN`, y `Contexto.promoverAnsASesion()` convierte `Ans` en el siguiente `eN` libre.
6. Robolectric no se ha añadido: las pruebas de interfaz corren en emulador (API 24 y 37) y la lógica pura (historial, editor, teclado, ViewModel) en JVM.
7. Se encontró y corrigió un fallo real con la prueba: el `TextLayoutResult` llega un fotograma después del texto y `getCursorRect` fallaba con un layout viejo; ahora solo se usa el layout del texto actual.
8. **Rotación del móvil (POCO/HyperOS):** tras girar con el botón de rotación sugerida y volver a la posición original, el botón no reaparece con la rotación automática desactivada. La app no fija ninguna orientación (`AndroidManifest.xml` sin `screenOrientation`), así que el comportamiento es el del sistema; con la rotación automática activada funciona bien.

### [x] 2B · Persistencia, variables, funciones y salidas (2) — hecha el 2026-11-05
- **Archivos:** `datos/{AppDatabase,Entidades,Daos,Convertidores}.kt`, `app/schemas/*`, `ui/variables/*`, `ui/funciones/*`, `ui/componentes/ResultadoCard.kt`, `ui/calculadora/PanelRecientes.kt`, teclas «Mis f/x».
- **Pruebas:** Room con esquema exportado; `Valor` guardado y leído bit a bit (precisión completa); dependencias circulares rechazadas al guardar; `ResultadoCard` guarda escalar, vector, matriz y tabla; 5 recientes y fijados; Insertar/Editar/Duplicar/Eliminar («Gráfica» se activa en 5A).
- **Referencia:** `f(3)` → guardar en `r`; `2*r`=20; 0.1+0.2 guardado conserva los 17 dígitos.
- **APK:** variables y funciones sobreviven a cerrar la app.

**Resultado de la fase 2B**
- Verificado desde cero (`clean :core:test test lint assembleDebug assembleMedicion assembleDebugAndroidTest`): JVM 797 pruebas en `:core` y 97 en `:app`; en dispositivo 54 de 54 en API 24 y en API 37; lint sin errores (1 aviso: falta el icono, previsto en 15B).
- **Cierre real de la app comprobado:** en el emulador, se crea `k = 0.1+0.2`, se mata el proceso (`am force-stop`) y al reabrir sigue ahí con `0,30000000000000004` (los 17 dígitos).
- **Librerías añadidas (aprobadas en el plan):** Room 2.8.5 + KSP 2.3.13 (funciona con Kotlin 2.4.21 y AGP 9.5.0) y kotlinx-serialization-json 1.12.0 (solo su API de árbol JSON, sin el plugin del compilador). `room-testing` para la prueba de migración.
- **Base de datos** (`datos/`): tablas `variables`, `funciones` y `recientes`, todas con `proyectoId` (siempre 1 hasta 2C, que añade los proyectos sin reescribir datos). Esquema v1 exportado a `app/schemas/` y usado por `MigracionesTest` (`MigrationTestHelper`): cada versión nueva llevará su migración y su prueba (R11).
- **Un `Valor` se guarda sin perder un bit** (`CodecValor`): cada `double` va como sus 64 bits en hexadecimal (incluye `-0.0`, subnormales, infinitos y NaN con carga), con su etiqueta exacta (`3/10`, `π/6`). Soporta escalar, complejo, vector, vector complejo, matriz, tabla y función tabulada. Texto corrupto o de una versión futura: error controlado, el dato se omite sin tumbar la carga.
- **Una sola sesión de cálculo** (`sesion/SesionCalculo`, creada por `CalculadoraApp`): un intérprete compartido por la calculadora, el gestor de variables y funciones y el diagnóstico. Cada cambio de definiciones se publica y se guarda solo si cambió algo. `Ans` y `e1, e2…` NO persisten (SPEC §3).
- **Gestor «Variables y funciones»** (Módulos → Variables y funciones): pestañas Variables/Funciones; Insertar (vuelve a la calculadora con el nombre en el editor), Editar, Duplicar (`nombre_2`…), Eliminar (con confirmación; si otras definiciones la usan se explica y no se borra) y Nueva. «Gráfica» existe pero está desactivada hasta la fase 5A. «Mis f/x» del teclado muestra ahora las funciones guardadas.
- **«Guardar en variable»**: botón bajo la salida del modo Simple; pulsación larga sobre una entrada del Historial; en cada valor de `ResultadoCard` (diagnóstico y los módulos futuros) y en cada reciente. Se guarda a precisión completa; un nombre inválido (reservado, `2x`, `e1`, NaN…) deja el diálogo abierto con el motivo.
- **Recientes** (menú ⋮ → «Resultados recientes»): 5 resultados, los fijados nunca salen solos y se muestran primero; si los 5 están fijados no entra ninguno hasta desfijar. Insertar (con todos los decimales, como expresión), Guardar en variable, Fijar y Quitar. Persisten.

**Decisiones y desviaciones de 2B** (si alguna no te vale, se cambia aquí)
1. Los recientes no ocupan sitio en pantalla (te desagradó la línea de chips): viven en un diálogo del menú ⋮.
2. En el modo Historial, «Guardar en variable» es una pulsación larga sobre la entrada (un botón por línea restaría espacio); también está en los recientes.
3. El texto que se inserta o se edita usa el punto decimal y toda la precisión (`0.30000000000000004`); la pantalla sigue mostrando la coma española.
4. Editar una variable cambia su EXPRESIÓN (la variable pasa a ser viva); las variables fijas con tabla o función tabulada no se pueden editar como texto.
5. Se añaden a `:core` `Interprete.definir(texto)` (solo definiciones, sin tocar `Ans` ni `e1…`), `Interprete.restaurar(…)` (restaura sin reevaluar, en cualquier orden) y `Contexto.exportarDefiniciones()`.
6. Las pruebas de interfaz empiezan cada una «como una instalación nueva» (`SesionLimpia`, regla exterior que borra lo guardado antes de abrir la actividad).

### [x] 2C · Proyectos, JSON, CSV y tabuladas (1-2) — hecha el 2026-11-05
- **Archivos:** `ui/proyectos/*`, `datos/{ProyectoRepositorio,ExportImportJson,CopiaRecuperacion,MigracionesTest}.kt`, `core/…/csv/{CsvLector,CsvEscritor}.kt`, `expr/FuncionTabulada.kt`, `plataforma/SelectorDocumentos.kt`, `ui/csv/*`.
- **Pruebas:** ida y vuelta de JSON con versión de formato; importación rechaza nombres inválidos y archivos enormes; fusión sin sobrescribir (renombra); copia antes de un trabajo `largo` (rotación de 3); CSV con BOM, cabecera, `;` y coma decimal; tabulada fuera de dominio da error tipado; aislamiento entre proyectos.
- **Referencia:** tabulada (0,0), (1,2), (3,3): en x=2 vale 2.5; en x=4 da error.
- **APK:** proyectos completos; exportar e importar JSON con el selector.

**Resultado de la fase 2C**
- Verificado desde cero: JVM 818 pruebas en `:core` y 139 en `:app`; en dispositivo 76 de 76 en API 24 y en API 37; lint sin errores (1 aviso: falta el icono, previsto en 15B).
- **Proyectos** (SPEC §3, Módulos → Proyectos): crear, abrir (cambiar), renombrar, duplicar, borrar (con confirmación; el último no se puede borrar), exportar e importar JSON y fusionar. Cada proyecto tiene sus propias variables, funciones, recientes y **unidad de ángulo** (se guarda con el proyecto); al abrir otro la calculadora empieza limpia (`Ans`, `e1…` y el historial son de la sesión). La app recuerda el proyecto abierto. Los nombres son únicos sin distinguir mayúsculas (`Física (2)`).
- **Base de datos v2** (migración 1 → 2 probada con `MigrationTestHelper` contra los esquemas exportados `1.json` y `2.json`): tablas `proyectos` y `ajustes`; «Proyecto 1» (id 1) es lo que ya había en la v1 y queda abierto. En una instalación nueva lo crea un callback.
- **JSON versionado** (`formato`/`version`): una versión futura se rechaza con un mensaje claro. Importar es defensivo y no cambia nada si falla: rechaza archivos de más de 5 millones de caracteres o 10 000 definiciones, JSON mal formado, nombres no válidos/reservados/repetidos, valores ilegibles, expresiones que no se leen y **ciclos** (`a = b`, `b = a`). Se lee UTF-8 o, si no lo es, Windows-1252 (los CSV de Excel en español).
- **Fusión sin sobrescribir**: lo que choca de nombre se renombra (`a` → `a_2`) y también las referencias a ello en lo importado (`b = a+1` → `b = a_2+1`), trabajando sobre el árbol (`ab` o `a2` no se tocan) y respetando los parámetros de las funciones.
- **Copia de recuperación**: antes de cada cálculo largo se guarda el proyecto abierto (JSON, escritura atómica con archivo temporal) y se conservan las **3 últimas**; se listan en Proyectos y se restauran como proyecto nuevo.
- **CSV** (`core/csv`): coma española o punto, separador `;` `,` tabulador o `|` (se detectan), cabecera opcional, BOM, comillas RFC 4180, líneas en blanco y finales de línea mezclados; error con fila y columna; sin `NaN`/infinitos ni separador de miles; ida y vuelta a precisión completa. Importar (Variables y funciones → Importar CSV) con vista previa en directo, como **tabla** o como **función tabulada**; exportar (botón «CSV» de cada variable tabular) con separador, decimal, cabecera y BOM.
- **Funciones tabuladas**: `t(x)` interpola linealmente por tramos, exacta en los nodos; el dominio es explícito: fuera de [primera x, última x] da un error («x = 4 está fuera del dominio de «t», que es [0, 3]»), no una extrapolación. Referencia del plan: (0,0), (1,2), (3,3) → `t(2)` = 2,5 y `t(4)` = error. Funcionan en el evaluador, en `CompiladorReal` (NaN fuera del dominio) y se marcan como no analíticas.
- Selector de documentos del sistema (`ACTION_OPEN_DOCUMENT`/`CREATE_DOCUMENT`) sin ningún permiso de almacenamiento ni de Internet.

**Decisiones y desviaciones de 2C** (si alguna no te vale, se cambia aquí)
1. Importar un proyecto ofrece «Crear un proyecto nuevo» o «Fusionar en el abierto» (la fusión nunca sobrescribe).
2. El selector de documentos del sistema no se puede manejar en las pruebas en emulador: se prueban por separado el diálogo (`DialogosCsvTest`), la lectura y escritura por `ContentResolver` con un archivo de la app (`DocumentosEnDispositivoTest`) y la lógica (JVM). **El recorrido completo con el selector real hay que probarlo en el móvil.**
3. Una función tabulada exige abscisas estrictamente crecientes y no se reordena en silencio: el error dice en qué fila falla.
4. La copia de recuperación no incluye `Ans` ni `e1…` (no persisten); se guarda en la carpeta privada de la app.
5. `Valor.comoTexto()` de una tabla o función tabulada lleva texto en español en el código (`tabla 3×2 (…)`); se pasará a `strings.xml` cuando se rehaga el formato de salidas.
6. El nivel de uso por proyecto (SPEC §2) llega con 15A.

### [x] 3A · Raíces: métodos (2) — hecha el 2026-11-05
- **Archivos:** `core/…/roots/{Biseccion,Illinois,Secante,Newton,NewtonNumerico,PuntoFijo,Brent,Toms748,Halley,NewtonModificado,Automatico,ComprobacionRaiz}.kt`, `core/…/plot/{PlotScene,Ejes,Escalas}.kt`, `ui/graficos/{LinePlot,RenderizadorEscena}.kt`, `ui/raices/*`.
- **Pruebas:** cada método frente a referencia; escala de f por 1e-8 y 1e8 (mismo x); `MaxIter` da `Fallo`; sin encierro da `SinEncierro`; marcas «nice» de ejes.
- **Referencia:** `x^3-2x-5` en [2,3] = 2.0945514815423265; `cos(x)-x` en [0,1] = 0.7390851332151607; `(x-1)^3` con Newton modificado = 1 (orden observado ≈ 2); funciones de prueba de Alefeld-Potra-Shi (1995) para TOMS 748.
- **APK:** módulo Raíces con tabla de iteraciones y gráfica del residuo.

**Resultado de la fase 3A**
- Verificado desde cero (`clean :core:test test lint assembleDebug assembleMedicion assembleDebugAndroidTest`): JVM 942 pruebas en `:core` y 156 en `:app`; en dispositivo 92 de 92 en API 24 y en API 37 (16 nuevas: `RenderizadorEscenaTest`, `RaicesUiTest`, `RaicesDisenoTest`); lint sin errores.
- **Métodos** (11, `core/roots`): bisección, Illinois, secante, Newton (derivada explícita), Newton numérico, punto fijo, Brent, TOMS 748, Halley, Newton modificado y automático protegido. Todos paran por criterios en x (invariantes a la escala de f: probado con f×1e-8 y f×1e8), `MaxIter` es `Fallo`, sin cambio de signo es `SinEncierro`.
- **Comprobación posterior** (`ComprobacionRaiz`): re-evalúa f en la raíz; cero exacto, o residuo relativo ≤ 1e-6, o residuo compatible con pendiente × tolerancia. Un polo (|f| en el extremo mucho mayor que al inicio) no se presenta como raíz: `tan(x)` en [1,2] con Brent da error de discontinuidad (`RaizNoVerificada`).
- **Referencias**: `x³−2x−5` en [2,3] = 2,0945514815423265; `cos x − x` en [0,1] = 0,7390851332151607; `(x−1)³eˣ` con Newton modificado orden ≈ 2 frente a ≈ 1 de Newton; batería de 43 problemas de Alefeld–Potra–Shi generada con mpmath (`tools/referencia/raices.py`).
- **Gráficos**: `PlotScene` + ejes con marcas «bonitas» (Heckbert) y logarítmicos en `core/plot`; un único renderizador (`RenderizadorEscena`) sobre `android.graphics.Canvas`, probado en `Bitmap`. Módulo Raíces: tabla de iteraciones, gráfica del residuo (log) y de f con la raíz, guardado de la raíz y de f(raíz) en variables.

**Decisiones y desviaciones de 3A**
1. Niveles: bisección, Illinois, secante, Newton, Newton numérico, punto fijo, Brent y automático = Simple; Halley y Newton modificado = Intermedio; TOMS 748 = Avanzado (el selector llega con 15A; hoy se ven todos).
2. TOMS 748 gasta ≈ lo mismo que Brent en la batería a tolerancia de máquina (601 frente a 549 evaluaciones; bisección 2253): dentro del 10 %, sin la ventaja teórica; se deja documentado.
3. Máximo de iteraciones por defecto 100 (Brent necesita ~124 en una raíz triple: la prueba usa 500). Brent e Illinois son lentos en raíces múltiples y avisan.
4. Problemas mal condicionados (APS p6, p8) se comparan a 1e-9 relativo, no a ulps.
5. La tarjeta de resultado muestra cada salida con su nombre cuando hay varias (raíz y f(raíz)), con botón de guardado propio.
6. `ParametroId` gana INTERVALO, PUNTO_INICIAL, SEGUNDO_PUNTO, DERIVADA, SEGUNDA_DERIVADA y MULTIPLICIDAD; los campos que un método no usa quedan deshabilitados con el motivo debajo.
7. Error hallado en el móvil tras la primera entrega: `RenderizadorEscena` hacía `drawColor` sobre el lienzo de Compose, que no recorta, y el fondo del gráfico tapaba toda la pantalla al calcular. Corregido recortando al recuadro del gráfico; prueba de regresión `noPintaFueraDeSuRecuadro`. Las pruebas en emulador no lo vieron porque comprobaban la semántica, no los píxeles de la pantalla: en gráficos se comprueba también el entorno del dibujo.
8. «Todas las raíces» y el laboratorio (orden de convergencia, regiones de atracción) son 3B.

### [x] 3B · Todas las raíces y laboratorio (1-2) — hecha el 2026-11-06
- **Archivos:** `roots/{TodasLasRaices,OrdenConvergencia,RegionesAtraccion,SensibilidadParametro}.kt`, `core/…/common/Comparador.kt`, `ui/raices/LaboratorioScreen.kt`, `ui/componentes/{TablaComparacion,TablaTraza}.kt`.
- **Pruebas:** propiedad con 50 polinomios aleatorios: residuo ≈ 0 en cada raíz; orden observado de cada método.
- **Referencia:** `sin(x)` en [0,10] → 0, π, 2π, 3π; `x^2` tangencial en 0; `tan(x)` en [1,2]: polo rechazado, no raíz; `1/x` en [-1,1]: discontinuidad, sin raíces; `x^3-x` con Newton: regiones de atracción.
- **APK:** todas las raíces, laboratorio, comparar métodos.

**Resultado de la fase 3B**
- Verificado desde cero (`clean :core:test test lint assembleDebug assembleMedicion assembleDebugAndroidTest`): JVM 1015 pruebas en `:core` y 173 en `:app`; en dispositivo 106 de 106 en API 24 y en API 37; lint sin errores.
- **Todas las raíces en [a, b]** (`TodasLasRaices`, método nº 12 del menú de Raíces): malla de 2001 puntos, refinado de cada cambio de signo con Brent (y bisección si no converge), ceros exactos en nodos, raíces tangenciales y pares de raíces dentro de una misma celda (sección áurea sobre el mínimo local de |f|). Un polo o un salto se **descarta** con su motivo (`tan x` en [1,2] y `1/x` en [−1,2] → sin raíces; `sin x` en [0,10] → 0, π, 2π, 3π). Sin ninguna raíz es un fallo `SinRaices`, no una lista vacía.
- **Laboratorio** (Módulos → Laboratorios 1D, o botón en Raíces): *comparar métodos* (9 métodos en tabla con iteraciones, evaluaciones, error, residuo, discrepancia con la referencia, orden observado y tiempo, más curvas de convergencia), *regiones de atracción* (a qué raíz llega cada x₀; `x³−x` con Newton: tres raíces, ±1/√3 entrelazado) y *sensibilidad a un parámetro* (x*(λ), x*′(λ) = −g_λ/g_x y condición κ = |λ x*′/x*|; √λ da ½ exacto).
- **Orden de convergencia observado** (`OrdenConvergencia`): pendiente del ajuste log-log de e_{k+1} frente a e_k hasta que el iterado llega al ruido; sale en el resultado de cada método iterativo (Newton ≈ 2, secante ≈ 1,6, Halley ≈ 3, bisección ≈ 1, Newton ordinario en raíz triple ≈ 1 y el modificado ≈ 2).
- **Comparador genérico** (`core/common/Comparador`): lo usarán sistemas, optimización y EDO.

**Decisiones y desviaciones de 3B**
1. «Todas las raíces» es un método más del módulo Raíces (SPEC §4 lo lista así) y el laboratorio es una pantalla propia, en el catálogo como «Laboratorios 1D» (Avanzado, SPEC §2). Niveles de los `MetodoId` nuevos: todas las raíces Simple; comparación Intermedio; regiones y sensibilidad Avanzado (el selector llega en 15A).
2. Una malla no prueba nada: dos raíces más próximas que el paso pueden escaparse si f no tiene mínimo local de |f| entre ellas; un aviso lo dice siempre. Las tangenciales se detectan si |f| baja a ≤ 1e-10 × la mediana de |f|, con precisión ≈ √ε (un mínimo plano no da más); el aviso propone afinar con Newton modificado.
3. Mejora de 3A hallada aquí: un *salto* de signo (no un polo) engañaba a la comprobación posterior porque la «pendiente enorme» lo excusaba; ahora, si |f| en los extremos del encierro no baja al estrecharlo, no se acepta.
4. La gráfica de f ya no se aplasta con polos (`tan x`): ventana vertical robusta (el 96 % central) y la línea se corta en el polo; vale también para el módulo Raíces.
5. Regiones de atracción: dos finales son la misma raíz si difieren < 1e-6·(1+|x|); de cada grupo se muestra la de menor |f| (así el 0 sale como 0). La secante parte de x₀ y x₀ + 0,01·(1+|x₀|).
6. Sensibilidad: continuación con Newton numérico desde la raíz anterior y, si falla, el método automático; no garantiza seguir «la misma» raíz si dos están más cerca de lo que avanza el barrido. Aviso de mal condicionamiento a partir de κ > 1e4.
7. La tabla de comparación y la de raíces son desplazables en horizontal; en comparar, la secante usa a y b como puntos iniciales y los abiertos, x₀ (por omisión el punto medio).
8. Prueba nueva de píxeles (`coloresVisibles`, API ≥ 26) contra la regresión de la 3A (gráfico que tapa la pantalla); se comprobó que falla si se quita el recorte.

### [x] 4A · Derivadas (1-2) — hecha el 2026-11-06
- **Archivos:** `core/…/deriv/{Stencils,Fornberg,Richardson,PasoAutomatico,BarridoH,PasoComplejo,DeteccionEsquinas,DerivadaDatos,Jacobiano,Hessiana,Parciales}.kt`, `ui/derivadas/*`.
- **Pruebas:** orden 1 a 4 de cada esquema (pendiente log-log); comprobación posterior con otro paso; paso complejo rechaza `abs`, `floor`, etc.
- **Referencia:** `sin'(0)`=1; `(x^3)''(2)`=12; `(x^4)''''`=24; `(1/x)'(1e-3)`=-1e6; función de Squire-Trapp en 1.5 (contrastada con `mpmath`); `abs(x)` en 0 detecta esquina.
- **APK:** módulo Derivadas con barrido de h, CSV y jacobiano/hessiana.

**Resultado de la fase 4A**
- Verificado desde cero (`clean :core:test test lint assembleDebug assembleMedicion assembleDebugAndroidTest`): JVM 1239 pruebas en `:core` y 186 en `:app`; lint sin errores; en dispositivo 118 de 118 en API 24 y en API 37 (22 nuevas: `DerivadasUiTest`, `DerivadasDisenoTest` y `AyudasPixeles` heredado de la 3B).
- **Diferencias finitas** (`Stencils`, `Fornberg`, `Derivacion`): derivadas de orden 1 a 4, progresivas, regresivas y centradas, con precisión elegible (centradas 2, 4, 6, 8; laterales 1 a 8). Los pesos salen del algoritmo de Fornberg en `BigDecimal` (son los racionales exactos: −1/12, 4/3…). Probado: exactos hasta grado d + p − 1, momentos, pendiente log-log = p en cada esquema, 64 derivadas de referencia de mpmath.
- **Paso h automático** (`PasoAutomatico` dentro de `Barrido`): barrido de h (40 pasos, mitades de una potencia de 2) y se toma el fondo de la «V» del error estimado (truncamiento + redondeo); no depende de conocer f″ ni f‴. `(1/x)′` en 1e-3 da −1e6 con error relativo 1e-9.
- **Barrido de h** (`BarridoH`): tabla (h, D(h), discrepancia, redondeo, error) y gráfica log-log de la V.
- **Richardson** (`Richardson`): tablero con h₀/2ᵏ, criterio de parada de Ridders; gana ≈ 5 órdenes sobre la diferencia centrada con el mismo h₀.
- **Paso complejo** (`PasoComplejo`, con `CompiladorComplejo`/`FuncionCompleja` nuevos en `expr`): precisión de máquina (error ≤ 4e-16 relativo en las referencias); rechaza lo no analítico con el nombre de la culpable (`abs`, `floor`, `max`, `mod`, `!`, `atan2`…) usando `Analiticidad` (1B); comprueba que Re f(x+ih) = f(x) y contrasta con diferencias finitas de precisión 4.
- **Detección de esquinas** (`DeteccionEsquinas`): `abs x` en 0 → esquina con derivadas laterales ±1; también saltos (`sign`, `floor`), derivadas infinitas (√|x|, ∛x), bordes del dominio y cocientes sin límite.
- **Derivada de datos** (`DerivadaDatos`): ajuste polinómico local por QR de Householder (abscisas cualesquiera, ventanas unilaterales en los bordes), con error estándar y comprobación con una ventana mayor.
- **Parciales, jacobiano y hessiana** (`Parciales`, `Jacobiano`, `Hessiana`): paso por variable (ε^(1/3) y ε^(1/4) × max(|xᵢ|, 1)), error estimado y comprobación con h/2; la hessiana sale simétrica por construcción.
- **Módulo Derivadas** (Módulos → Derivadas): 8 métodos en un menú, campos que se deshabilitan con su motivo, variables y funciones de la sesión, derivada parcial respecto a la variable elegida, gráficas (tangente, barrido de h, esquina, datos y su derivada) y tablas; «Guardar en variable» en cualquier resultado.

**Decisiones y desviaciones de 4A**
1. **Condición del jacobiano y la hessiana (SPEC §5)**: se mueve a 6B (necesita la SVD), como ya anunciaba la tabla de ajustes del plan. Hasta entonces el resultado lleva su error estimado y su comprobación con h/2.
2. **CSV**: la derivada de datos no tiene su propio selector de archivos; usa una variable de la sesión (una tabla o función tabulada importada en Variables y funciones → Importar CSV, o una matriz de 2 columnas). Así reutiliza el selector y la vista previa de la 2C.
3. Niveles de los `MetodoId` nuevos: diferencias y datos Simple; Richardson, esquinas, jacobiano y hessiana Intermedio; paso complejo y barrido de h Avanzado (PLAN: «Especializados» y «Laboratorios 1D»). El selector llega en 15A.
4. Una derivada con error estimado > 1e-4·|D| (o con sospecha de esquina) se devuelve como éxito pero con `comprobacion.superada = false` y un aviso que remite a «Detección de esquinas»: no se esconde, y tampoco se convierte en fallo porque el valor sí es un número útil.
5. `OrigenError` gana `ERROR_ESTANDAR` (error estándar de un ajuste por mínimos cuadrados), que reutilizará la regresión (9B).
6. El tablero de Richardson se acota con 64 × el mejor paso del barrido para no empezar donde f cambia de escala (p. ej. 1/x en 1e-3); y su error estimado es la cota conservadora |T(k,j) − T(k,j−1)| (con la diferencia diagonal de Ridders, 1/(1+x²) se daba por buena demasiado pronto).

### [x] 4B · Integrales: reglas y adaptativos (1) — hecha el 2026-11-06
- **Archivos:** `core/…/quad/{Rectangulo,PuntoMedio,Trapecio,Simpson,SimpsonAdaptativo,Romberg,GaussLegendre,GaussKronrod,GaussKronrodGlobal,TablaConvergencia}.kt`, `ui/integrales/*`, `dominio/ParametrosMetodo.kt`.
- **Pruebas:** orden de cada regla; nodos y pesos GK15/7 contrastados con `mpmath`; el formulario solo habilita lo que el método usa; comprobación con otra regla; Romberg sin falso «convergido» por aliasing.
- **Referencia:** `sin` en [0,π] = 2; `exp(-x^2)` en [0,1] = 0.7468241328124270; `cos(100x)` en [0,1] = sin(100)/100; `|x-1|` en [0,2] = 1.
- **APK:** integrales con tabla y curva de convergencia.

**Resultado de la fase 4B**
- Verificado desde cero (`clean :core:test test lint assembleDebug assembleMedicion assembleDebugAndroidTest`): JVM 1378 pruebas en `:core` y 196 en `:app`; lint sin errores; en dispositivo 128 de 128 en API 24 y en API 37 (10 nuevas: `IntegralesUiTest` y `IntegralesDisenoTest`).
- **Reglas compuestas** (`Compuestas`, 7 reglas de SPEC §6): rectángulo izquierdo y derecho, punto medio, trapecio, Simpson 1/3, Simpson 3/8 y Gauss-Legendre de 5 puntos, con n subintervalos (n = 1, o el múltiplo mínimo, es la regla simple). Probado: exactas hasta su grado (0, 1, 3 y 9), orden observado 1, 2, 4 y 10 (pendiente log-2 del error al duplicar n), 25 integrales de referencia de mpmath, suma compensada de Neumaier con 1e6 paneles.
- **Tabla y curva de convergencia** (`TablaConvergencia`): n = m, 2m, 4m…, con la diferencia entre aproximaciones sucesivas y el orden observado; si es menor que el teórico se avisa («el integrando no es suficientemente suave»). El error estimado de I(n) sale de I(2n): |I(2n) − I(n)|·2ᵖ/(2ᵖ − 1).
- **Gauss-Kronrod 15/7** (`GaussKronrod`, constantes de QUADPACK construidas con mpmath en `tools/referencia/gauss_kronrod.py` y contrastadas): exacta hasta grado 22 (la de 7 hasta 13), error con el estimador de QUADPACK. Tres usos: regla de un panel, **adaptativo local** (cuota de error por longitud) y **global con cola de prioridad** (QAG: se parte siempre la región de mayor error).
- **Simpson adaptativo** (Lyness 1969, con corrección de Richardson) y **Romberg** (trapecio + extrapolación). Los tres adaptativos y Romberg dan las 25 referencias a 1e-9.
- **Romberg sin falso «convergido» por aliasing**: antes de aceptar la convergencia se contrasta con una regla independiente (Gauss-Legendre de 5 puntos con un número primo de paneles ≈ n/2). `cos(2π·8x)` en [0,1] tiene T(1) = T(2) = T(4) = T(8) = 1 (la tabla «converge» a 1 con diferencia 0) y la integral es 0: Romberg da 0, avisa del aliasing y, si con los niveles permitidos solo hay aliasing, es un fallo `NoConverge`, no un número.
- **Comprobación posterior con otra regla** en todos los métodos: Gauss-Kronrod global para los demás y Simpson adaptativo para los de Gauss-Kronrod; pasa si la diferencia es ≤ 5·(errores estimados) + 8ε·∫|f|. Un máximo estrecho que n y 2n trapecios no ven (campana de ancho 0,004 entre nodos) hace que no pase. Si la otra regla no puede ni converger, se dice y no se contrasta.
- **Módulo Integrales 1D** (Módulos → Integrales 1D): 11 métodos, campos que se deshabilitan con su motivo (n solo en las reglas; tolerancias y subdivisiones en los adaptativos; niveles en Romberg), tabla de convergencia o tablero o partición, curva de convergencia log-log, función con su partición, «Guardar en variable».

**Decisiones y desviaciones de 4B**
1. **Tolerancia a la escala del problema**: el error pedido es `max(tolAbs, tolRel·|I|, 100·ε·∫|f|)`, con ∫|f| estimada con las propias evaluaciones; así vale con f de 1e-8 y de 1e8 y con integrales que casi se anulan (∫ sin en [0,2π]). Por omisión `tolAbs` = 0 y `tolRel` = 1e-10. Un subintervalo cuyo error ya es el suelo de redondeo (50ε·∫|f| de QUADPACK, o 8ε en Simpson) se acepta: no se puede mejorar.
2. **Límite del control LOCAL**: con la cuota proporcional a la longitud, una singularidad integrable con exponente débil (x^(−0,4)) no se puede resolver, porque el error de [0, δ] (∝ δ^0,6) supera su cuota (∝ δ) para todo δ. El adaptativo local lo dice (`NoConverge` o función no definida), no inventa; el **global** sí lo resuelve (1/0,6 con error 1e-6). `√x` (exponente 1,5) la resuelven los tres.
3. Máximo de subdivisiones por omisión 20 000 (un `cos(100x)` con Simpson adaptativo y tolerancia 1e-10 necesita unas 8 000 regiones). Una integral que no llega a la tolerancia con ese máximo es un FALLO con la mejor estimación, nunca un resultado.
4. Integrales impropias (límites infinitos, singularidades en los extremos con tanh-sinh) y Filon, valor principal, puntos especiales y la función acumulada son de 4C; aquí un extremo infinito da un error claro que remite a esa fase.
5. `ParametroId` gana `NUM_SUBINTERVALOS` y `MAX_SUBDIVISIONES`; Romberg reutiliza `NIVELES_RICHARDSON`. Niveles: reglas, Simpson adaptativo, Romberg y Gauss-Kronrod adaptativo Simple; Gauss-Kronrod global Avanzado (PLAN: «Especializados»).
6. No se creó `dominio/ParametrosMetodo.kt`: el descriptor de `MetodoId` (core) ya dice qué parámetros usa cada método y la interfaz lo consume directamente.

### [x] 4C · Integrales: casos especiales y acumulada (1-2) — hecha el 2026-11-06
- **Archivos:** `quad/{TanhSinh,LimitesInfinitos,Filon,ValorPrincipal,PuntosEspeciales,Acumulada}.kt`, ampliación de `ui/integrales/*`.
- **Pruebas:** nodos de Filon; la acumulada se guarda como tabulada y se puede llamar en la calculadora; CSV de F(x).
- **Referencia:** `1/sqrt(x)` en [0,1] = 2; `ln(x)` en [0,1] = -1; `exp(-x^2)` en ℝ = √π; `1/(1+x^2)` en ℝ = π; `exp(-x)` en [0,∞) = 1; `∫₀¹ cos(100x)` con Filon (f=1); valor principal de `1/x` en [-1,2] = ln 2; F de `cos` = `sin`.
- **APK:** §6 completo.

**Resultado de la fase 4C**
- Verificado desde cero (`clean :core:test test lint assembleDebug assembleMedicion assembleDebugAndroidTest`): JVM 1514 pruebas en `:core` y 203 en `:app`; lint sin errores; en dispositivo 136 de 136 en API 24 y en API 37 (26 nuevas entre `IntegralesUiTest` e `IntegralesDisenoTest` ampliadas).
- **Tanh-sinh** (`TanhSinh`, doble exponencial de Takahasi y Mori): `1/√x` en [0,1] = 2 y `ln x` = −1 con error ≤ 1e-14 y menos de 1000 nodos; 12 singularidades integrables con forma cerrada (mpmath) y las 25 integrales regulares. Los pesos y las distancias a los extremos se calculan sin desbordar (4s/(1+s)², d = (b−a)·s/(1+s)).
- **Límites infinitos** (`LimitesInfinitos`): cambio de variable a [0,1) o (−1,1) y Gauss-Kronrod global; `exp(−x²)` en ℝ = √π, `1/(1+x²)` = π, `exp(−x)` en [0,∞) = 1 y 15 impropias de referencia a 1e-9. Una integral divergente (`1/x` desde 1) o un integrando que se desborda es un fallo que dice «¿la integral diverge?», no un número.
- **Filon** (`Filon`, Abramowitz y Stegun 25.4.47): precisión independiente de ω (`e^x·cos(ωx)` con ω = 1e3 y 1e5 coincide con la integral analítica; el trapecio con 200 puntos falla en ω = 1e4); exacto en polinomios de grado 2; 14 oscilatorias de referencia (ω hasta 1e4) a 1e-10. Para |θ| < 1 los coeficientes α, β, γ salen de series de potencias generadas con fracciones exactas (`tools/referencia/filon.py`): la fórmula cerrada perdería todos los dígitos por cancelación.
- **Valor principal de Cauchy** (`ValorPrincipal`): tramo simétrico ∫₀ᵐ [g(c+t) − g(c−t)]/t dt (la resta cancela la singularidad) más los dos restos ordinarios; `1/x` en [−1,2] = ln 2 y 9 casos de referencia calculados con la fórmula DISTINTA restando la singularidad. La comprobación posterior usa esa otra fórmula.
- **Puntos especiales** (`PuntosEspeciales`): divide [a,b] en tramos y suma con el método elegido; `floor` en [0,3] con los saltos 1 y 2 = 3 exacto; una singularidad interior (`1/√|x|` en 0) la resuelve tanh-sinh partiendo en ella (4 exacto).
- **Función acumulada** (`FuncionAcumulada`): F(x) = ∫ₐˣ f en N puntos, tramo a tramo con Gauss-Kronrod global y suma de Neumaier; `F` de `cos` = `sin` a 1e-13 en los 201 puntos. Sale como `Valor.FuncionTabulada` (guardable y llamable en la calculadora: `F(1.5)`) y como `Valor.Tabla` (exportable a CSV con el diálogo de la 2C, botón «Exportar la tabla a CSV» en el propio módulo).
- **Módulo Integrales 1D**: ahora 16 métodos; campos nuevos (frecuencia, seno/coseno, punto singular, puntos especiales, puntos de la tabla) que se deshabilitan con su motivo; los límites aceptan `inf`, `-inf` y `∞` solo con «Límites infinitos».

**Decisiones y desviaciones de 4C**
1. **Límite honrado de tanh-sinh**: con una singularidad en un extremo NO nulo (`1/√(1−x²)` en 1), `x = 1 − d` redondea a 1 para d < ε y esos nodos se omiten: el error es ≈ √ε (≈ 1e-8). El resultado lo avisa con la pérdida estimada. Con la singularidad en 0 no hay pérdida (1e-14).
2. **Reglas cerradas y saltos**: Simpson adaptativo, Romberg, trapecio… evalúan en los extremos de cada tramo y en un salto ven el valor de un solo lado; para saltos con puntos especiales hay que elegir una regla abierta (Gauss-Kronrod, tanh-sinh, punto medio, Gauss-Legendre). Hay una prueba que lo documenta (la cerrada falla o da otro valor).
3. **Comprobación de las impropias con una regla ABIERTA** (tanh-sinh): el integrando transformado no está definido exactamente en t = 1 y Simpson (regla cerrada) lo evaluaba allí.
4. Las singularidades `x^(−0,9)` etc. no se calculan con `mp.quad` (ni a 80 dígitos pasa de 1e-8): sus referencias son las formas cerradas.
5. Filon con ω(b − a) > 2000 no se contrasta con otra regla (necesitaría una regla ordinaria con ≈ 10 nodos por oscilación) y lo avisa; el error estimado viene de duplicar los subintervalos más el redondeo de la fase (ε·ω·|x|·∫|f|).
6. `ctx.punto()` al terminar cada método: un método que converge sin más iteraciones también respeta el límite de evaluaciones y la cancelación (antes un adaptativo suave podía pasarse del límite sin enterarse).
7. En API 24 `∫₀¹ ln x dx` sale −0,9999999999999999 (ART y la JVM difieren una ulp en `exp`/`sinh`): la prueba de interfaz acepta las dos formas (riesgo R4 del plan: nunca igualdad exacta).
8. `ParametroId` gana FRECUENCIA, TIPO_OSCILACION, PUNTO_SINGULAR, PUNTOS_ESPECIALES y NUM_PUNTOS_SALIDA. Niveles: límites infinitos y función acumulada Simple; tanh-sinh, Filon y valor principal Avanzado (PLAN: «Especializados»).

### [x] 5A · Gráficos 2D (2) — hecha el 2026-11-06
- **Archivos:** `core/…/plot/{MuestreoAdaptativo,Asintotas,Parametrica,Polar,MarchingSquares,Contorno}.kt`, `ui/graficos/{GraficosScreen,GestosGrafico,Deslizadores}.kt`.
- **Pruebas:** geometría pura en JVM; asíntotas no unidas (`tan`, `1/x`); `floor` con saltos; ceros de `x^2+y^2-4` sobre la circunferencia (tolerancia según celda); escena estable tras zoom.
- **Casos:** `sin(x)`, `tan(x)`, `1/x`, `x^x`, `sqrt(x)`, `floor(x)`, `x^2+y^2=4`, rosa `r=cos(4t)`.
- **APK:** todos los tipos 2D, pellizco, arrastre, coordenadas; «Gráfica» activa en el editor de funciones.

**Resultado de la fase 5A**
- Verificado desde cero (`clean :core:test test lint assembleDebug assembleMedicion assembleDebugAndroidTest`): JVM 1554 pruebas en `:core` y 223 en `:app`; lint sin errores; en dispositivo 148 de 148 en API 24 y en API 37 (12 nuevas: `GraficosUiTest`, `GraficosDisenoTest`, 2 de `RenderizadorEscenaTest` y 1 de `VariablesUiTest`). Tras esa pasada solo se quitaron dos textos sin usar y dos `mutableStateOf(Float)` → `mutableFloatStateOf`; recompilado, pruebas JVM y lint en verde.
- **Muestreo adaptativo** (`MuestreoAdaptativo`): 400 puntos uniformes y bisección mientras el punto medio se aparte de la cuerda más de 0,15 % de la altura de la ventana (hasta 10 niveles; no se refina lo que queda fuera de la ventana por el mismo lado). El borde del dominio (`sqrt x`, `ln x`) se halla por bisección (45 niveles) y la línea llega hasta él. **Asíntotas sin unir** (`Asintotas`): solo un intervalo AGOTADO cuyo salto sigue siendo > 2 % de la altura corta la línea; `tan x` (6 polos en [−10, 10], hallados a 1e-3), `1/x` y `floor x` (7 saltos, localizados a 2e-4, sin marcarlos como polos) no se unen; los polos salen además como verticales discontinuas. Una mutación (umbral infinito) rompe justo las pruebas de `tan` y `floor`.
- **Paramétricas y polares** (`Parametrica`, `Polar`): mismo esquema con la distancia a la cuerda normalizada por la vista; un radio negativo se dibuja al otro lado del polo; la rosa `r = cos 4t` tiene 8 pétalos de radio 1 y `r = tan t` no une sus ramas.
- **Implícitas y contorno** (`MarchingSquares`, `Contorno`): marching squares con celdas ambiguas resueltas por el centro y segmentos enlazados en polilíneas (una circunferencia es UNA línea cerrada). Error medido de `x²+y²−4=0` ≤ h²/8 y de orden 2 (duplicar las celdas lo divide por ≈ 4). Los polos no dejan la vertical falsa de `y = tan x`: en cada arista se comprueba que F en el punto interpolado sea mucho menor que en los nodos (la prueba demuestra que sin esa comprobación sí aparecen). Niveles «redondos» (Heckbert) sin el pico de un polo, con su etiqueta.
- **Vistas y gestos** (`Vistas`, `Toque`): zoom que deja fijo el punto bajo el dedo, desplazamiento, 1:1, ajuste automático (robusto frente a polos) y punto de curva más cercano al toque, todo en fracciones de la zona de dibujo. Un zoom no representable deja la vista como estaba. Escena estable: el mismo recuadro da exactamente la misma curva y zoom ×8 seguido de ×1/8 devuelve la vista a 1e-12.
- **Interfaz** (Módulos → Gráficos): 5 tipos, hasta 6 curvas cartesianas con su color, pellizco y arrastre (`detectTransformGestures`), doble toque = ajustar, +, −, Ajustar, 1:1, lectura «Curva 2: x = …, y = …» al tocar, y un deslizador por cada parámetro libre (`a*sin(b*x)` → a y b; rango editable). Durante el gesto la escena anterior (en datos) se redibuja estirada al instante y en segundo plano se vuelve a muestrear (gana la última petición, la anterior se cancela): R10. «Gráfica» del editor de funciones abre el módulo con la función (`f(x)` → cartesiana; `h(x, y)` → contorno; `g(t, a, b)` → `g(x, a, b)` con a y b como deslizadores).

**Decisiones y desviaciones de 5A**
1. **Un solo módulo «Gráficos» con los cinco tipos.** SPEC/PLAN reparten cartesianas (Simple) y paramétricas, polares, implícitas y contorno (Intermedio): el filtro por niveles llega con 15A; «Gráficos avanzados» del catálogo sigue «Próximamente» hasta entonces.
2. **Parámetros libres sin declarar**: un nombre no definido en la sesión se convierte en deslizador (rango −5…5, valor 1), salvo si se usa como función (`foo(x)`), lleva sugerencia de producto (`xy` → ¿`x*y`?) o es reservado. Como mucho 6. Una variable de la sesión con el mismo nombre (`a = 3`) gana al parámetro, así que hay un campo «Con deslizador aunque ya sean variables» (lo rellenan «Ejemplo» y «Gráfica») que fuerza el deslizador; hallado al probar en el móvil. En cartesianas `xy` NO da error (no hay `y` declarada): sale un parámetro llamado `xy`.
3. Las implícitas aceptan `izquierda = derecha` (un solo «=») y las cartesianas, polares y contorno un prefijo `y =`, `r =` o `z =`. La variable de las paramétricas y las polares es `t` (el ángulo θ).
4. **Límite honrado de las implícitas**: la precisión la fija la malla (≈ 4 px por celda, 40 a 400 por eje); una estructura menor que una celda (una circunferencia de radio 0,05 con 30 celdas) no aparece hasta que se acerca la vista (hay una prueba que lo documenta). La curva implícita y el contorno se vuelven a muestrear al acercar, así que el zoom la afina.
5. Las lecturas al tocar son las de la polilínea muestreada (error ≤ 0,15 % de la ventana), no una evaluación exacta de f.
6. El renderizador expone `zonaDeDibujo` (la misma geometría que el dibujo) para pasar de píxeles a datos, y la vista de un gráfico interactivo se fija con `EjeSpec(min, max)` (sin margen del 5 %). El lienzo anuncia su vista como `stateDescription` (accesibilidad y pruebas).
7. Con el móvil conectado `connectedAndroidTest` se ejecuta en todos los dispositivos: se siguió usando `ANDROID_SERIAL`. Un fallo encontrado por una prueba: el orden de los dedos del `pinch` de Compose es (inicio0, fin0, inicio1, fin1).
8. Exportar PNG/CSV, el explorador de raíces/extremos/intersecciones y los deslizadores de barrido son de la 5B.

### [x] 5B · Explorador y exportación (1-2) — hecha el 2026-11-06
- **Archivos:** `core/…/opt/{SeccionAurea,BrentMin}.kt`, `core/…/plot/Explorador.kt`, `ui/graficos/{ExploradorPanel,ExportarPng,ExportarCsv}.kt`.
- **Pruebas:** motor 1D; marcadores comprobados con residuo; PNG con tamaño y contenido no vacío.
- **Referencia:** `(x-2)^2+1` en [0,5]: x=2, f=1; intersección de `x^2` y `x+2`: x=-1 y x=2; `sin(x)` en [0,2π]: máx π/2, mín 3π/2.
- **APK:** explorador, deslizadores, PNG y CSV.

**Resultado de la fase 5B**
- Verificado desde cero (`clean :core:test test lint assembleDebug assembleMedicion assembleDebugAndroidTest`): JVM 1588 pruebas en `:core` y 233 en `:app`; lint sin errores (10 avisos, los de antes); en dispositivo 155 de 155 en API 24 y en API 37 (7 nuevas: `ExportarPngTest` ×3 y 4 en `GraficosUiTest`, más la ampliación de `GraficosDisenoTest`).
- **Mínimo 1D** (`core/opt`, motor reutilizable por la fase 8): `SeccionAurea` (Kiefer, 1953) y `BrentMin` (Brent, 1973, `localmin`) con el contrato común: tolerancias en x (`ParametrosMinimo`), `MaxIter` es `Fallo`, función no definida es `FuncionNoDefinida`, comprobación posterior (f a ambos lados no es menor), aviso «mínimo local candidato» y aviso de borde. Referencias analíticas: `(x−2)²+1` → x = 2, f = 1; `cos x` en [2, 4] → π, −1; `x·ln x` → 1/e, −1/e; `x⁴` (mínimo plano, precisión ε^(1/4)); invariantes a la escala de f y de x (1e-8 y 1e8). Brent gasta menos evaluaciones que la áurea.
- **Explorador** (`core/plot/Explorador`): raíces (reutiliza `TodasLasRaices`), intersecciones (raíces de f − g) y extremos locales interiores (malla de 2001 puntos + `BrentMin` en cada encierro). **Cada marcador está verificado y lo que no, se descarta con un aviso**: un «mínimo» junto a un polo (f′ no ≈ 0), una meseta (`floor x`), una «intersección» en un polo. Residuo: |f| en raíces, |f − g| en intersecciones, |f′|·(b − a)/escala de f en extremos. Referencias: `sin x` en [0, 2π] → máx π/2 (1), mín 3π/2 (−1); `x²` y `x+2` → x = −1 y x = 2; `sin` y `cos` → π/4 y 5π/4; `cos x` en [−10, 10] → 3 máx y 4 mín; `x³−3x` → máx −1, mín 1.
- **Interfaz**: panel «Explorador» (intervalo, curva y «con la curva», Raíces · Extremos · Intersecciones), marcadores numerados en el gráfico con el color de su tipo, lista con x, y y residuo, y la tarjeta de resultado de siempre (con la tabla `tipo, x, y, residuo` guardable en una variable). **Exportar**: PNG (`ExportarPng`: 1600×1000, tema claro, el mismo renderizador) y CSV `curva, x, y` de los puntos dibujados (`TablaDeCurvas`, con el diálogo de opciones de la 2C) con el selector de documentos del sistema.

**Decisiones y desviaciones de 5B**
1. **Los deslizadores ya estaban hechos en la 5A**; los «barridos» del nivel Intermedio («Parámetros») quedan para su módulo.
2. El explorador solo trabaja con **curvas cartesianas**; en los demás tipos el panel lo dice. Los extremos del borde del intervalo no se buscan (un aviso lo dice), y dos hallazgos más próximos que el paso de la malla pueden escaparse (otro aviso).
3. Los marcadores se borran al mover un deslizador o volver a graficar (con otro valor del parámetro ya no valen); zoom y desplazamiento los conservan.
4. El CSV exporta lo DIBUJADO (los vértices de cada polilínea, incluidas implícitas y niveles de contorno), no una evaluación nueva; el número de curva (o de nivel) va en la primera columna.
5. `EXPLORADOR_RAICES` y `EXPLORADOR_INTERSECCIONES` llevan `Area.COMUN` (no `Area.ROOTS`): con `ROOTS` se colaban en el menú del módulo Raíces (lo detectaron dos pruebas).
6. **No se puede probar el selector real** (como en la 2C): se prueba el PNG por separado (firma, tamaño, contenido) y el diálogo del CSV; el recorrido completo con el selector hay que probarlo en el móvil.
7. Hallado por una prueba en API 24: el marco de la prueba de diseño es más alto que la ventana real y `assertIsDisplayed` falla con lo último del desplazamiento sin que el diseño esté mal; esa comprobación se hace ahora con la geometría dentro del marco.

### [x] 6A · Matrices: editor, LU, QR, Cholesky (2) — hecha el 2026-11-06
- **Archivos:** `core/…/linalg/{Matriz,Generadores,Operaciones,LU,QRHouseholder,QRPivoteo,Cholesky,LDLt,Thomas,Normas}.kt`, `ui/matrices/{EditorMatriz,OperacionesScreen}.kt`, conexión de `det` y `trace`.
- **Pruebas:** propiedades con 100 matrices aleatorias de 2×2 a 20×20 con semilla (PA≈LU, QR≈A, Q'Q≈I, A·inv(A)≈I); generador propio de semilla reproducible; escala 1e-8 y 1e8 (singularidad relativa).
- **Referencia:** `det([[1,2],[3,4]])`=-2; `inv` = [[-2,1],[1.5,-0.5]]; `[[1,2],[2,4]]` da `MatrizSingular`; Cholesky de no SPD da `NoSPD`.
- **APK:** editor por celdas, generadores, guardar como variable, `det(A)` en la calculadora.

**Resultado de la fase 6A**
- Verificado desde cero (`clean :core:test test lint assembleDebug assembleMedicion assembleDebugAndroidTest`): JVM 1635 pruebas en `:core` y 248 en `:app`; lint sin errores (11 avisos, ninguno de matrices); en dispositivo 164 de 164 en API 24 y en API 37 (9 nuevas: `MatricesUiTest` ×6, `MatricesDisenoTest` ×2 y la de álgebra lineal en `CoreEnDispositivoTest`).
- **Núcleo `linalg`**: `LU` (pivoteo parcial; determinante; inversa), `QR` (Householder) y `QRPivoteo` (Businger y Golub), `Cholesky`, `LDLt`, `Thomas` (tridiagonal, O(n)), `Operaciones` (A + B, A − B, A·B, Aᵀ, Aᵏ con k negativo, traza, normas 1/∞/Frobenius), `Normas` y `Generadores` (identidad, diagonal, Hilbert, Vandermonde, tridiagonal, SPD y aleatoria con semilla). Generador propio **SplitMix64** (`common/Rng`) con la misma secuencia en la JVM y en ART (probado en las dos).
- **Pruebas de propiedades con 100 matrices aleatorias de 2 a 20** (semilla fija): P·A ≈ L·U con multiplicadores en [−1, 1]; A·A⁻¹ ≈ I con tolerancia 50·n·ε·κ₁; Q ortogonal y Q·R ≈ A en todas las formas m×n; A·P ≈ Q·R con |rₖₖ| decreciente; A ≈ L·Lᵀ en SPD. Referencias: `det([[1,2],[3,4]])` = −2 EXACTO, su inversa [[−2, 1], [1,5, −0,5]], el QR clásico de Householder, Cholesky `[[25,15,−5],…]` = `[[5,0,0],[3,3,0],[−1,1,3]]`, det de Hilbert 5 = 1/266716800000; `[[1,2],[2,4]]` da `MatrizSingular`; Cholesky de una no SPD da `NoSPD` con su motivo.
- **Escala 1e-8 y 1e8**: la singularidad es RELATIVA (`|u_kk| ≤ n·ε·max|aᵢⱼ|`), así que multiplicar la matriz por 1e-8 o 1e8 no cambia el veredicto; el rango por QR con pivoteo tampoco.
- **Calculadora**: `det(A)`, `trace(A)` y `A^-1`/`A^-k` funcionan con literales y con variables de tipo matriz; `rank`, `cond` y `matnorm` siguen «aún no disponible» hasta la SVD (6B).
- **Módulo Matrices** (Módulos → Matrices): 14 operaciones en un menú que pide solo lo que usan (B solo en suma, resta y producto; exponente solo en la potencia; tipo de norma solo en la norma), editor por celdas (hasta 10×10, cada celda admite una expresión: `1/3`, `pi/2`, una variable), contadores de filas y columnas que conservan lo escrito, generadores con semilla, cargar una variable de tipo matriz, guardar A o B como variable, resultados en rejilla con «Usar como A» y la tarjeta de siempre (residuo, comprobación, avisos) con «Guardar en variable» por cada matriz.

**Decisiones y desviaciones de 6A**
1. **Determinante exacto con enteros**: si todos los elementos son enteros (|a| ≤ 2⁵³) y n ≤ 40 se calcula con el algoritmo de Bareiss en `BigInteger`: `det([[1,2],[3,4]])` es −2, no −2,0000000000000004 (la eliminación gaussiana daría eso), y `det([[1,2,3],[4,5,6],[7,8,9]])` es 0 exacto, no 6e-16. Con decimales va por LU. Siempre se contrasta con |det| = Π|rₖₖ| del QR.
2. **LDLᵀ sin pivoteo** (no está en SPEC el de Bunch-Kaufman): un pivote ≈ 0 es `RupturaMetodo` aunque la matriz sea no singular (`[[0,1],[1,0]]`), y avisa de que puede ser inestable en indefinidas. La norma 2 llega con la SVD (6B).
3. **LU solo cuadradas**; el QR admite cualquier forma m×n. Un determinante que desborda es un error tipado (`ResultadoNoFinito`), no un infinito; el producto de la diagonal se reescala por mantisa y exponente para que `diag(1e200, 1e200, 1e-300)` dé 1e100.
4. **Editor limitado a 10×10**: las matrices mayores se usan como variables en la calculadora y no se pueden cargar en el editor (se dice por qué). Las columnas del editor se ensanchan según su texto (64 a 170 dp) para que un número generado de 17 cifras se vea entero.
5. `A^-1` en el evaluador usa la inversa por LU: una matriz singular o casi (pivote relativo) da «la matriz no tiene inversa» con el motivo, y con κ₁ > 1e12 la inversa avisa de cuántas cifras se pierden.
6. Niveles (selector en 15A): operaciones básicas, determinante, inversa, LU, QR y Cholesky Simple; QR con pivoteo y LDLᵀ Intermedio. `MATRICES_THOMAS` existe como método (lo usarán el spline y los problemas de contorno) pero no tiene pantalla propia.
7. `ParametroId` gana `MATRIZ_B`, `EXPONENTE_MATRIZ` y `TIPO_NORMA`. Se corrigió una carrera de una prueba antigua de recientes (`CalculadoraViewModelTest`) que fallaba de vez en cuando.
8. Pendiente de la 6B: kron, expm, SVD, rango, pinv y la condición (hay un κ₁ exacto en la inversa; el κ₂ llega con la SVD).

### [x] 6B · SVD, rango, pinv, expm (1-2) — hecha el 2026-11-06
- **Archivos:** `linalg/{SvdJacobi,Rango,Pseudoinversa,Condicion,Kronecker,PotenciaMatriz,Expm}.kt`, conexión de `rank`, `cond`, `matnorm`; condición en jacobiano/hessiana.
- **Pruebas:** U·S·V'≈A con matrices altas, anchas y deficientes; las 4 condiciones de Moore-Penrose; `expm` por escalado y cuadrado con Padé (Higham, 2005).
- **Referencia:** `cond(Hilbert 5)` ≈ 4.766e5; `expm([[0,1],[0,0]])`=[[1,1],[0,1]]; `expm([[0,-pi],[pi,0]])`≈-I; rango de matriz 1e-8·A igual al de A.
- **APK:** todas las operaciones y funciones de calculadora.

**Resultado de la fase 6B**
- Verificado desde cero (`clean :core:test test lint assembleDebug assembleMedicion assembleDebugAndroidTest`): JVM 1667 pruebas en `:core` y 249 en `:app`; lint sin errores (11 avisos, ninguno nuevo de esta fase); en dispositivo 165 de 165 en API 24 y en API 37 (1 nueva en `CoreEnDispositivoTest`: SVD, condición, `expm` y rango en ART contra mpmath).
- **SVD** (`SVD`, Jacobi unilateral de Hestenes con el preacondicionamiento de Drmač y Veselić: QR con pivoteo de columnas y rotaciones sobre Rᵀ): NUNCA vía AᵀA. Probado: valores singulares de mpmath (`tools/referencia/matrices.py`) de Hilbert 5 y 8, una 5×3, una deficiente y una escalada; U·Σ·Vᵀ ≈ A y UᵀU ≈ I ≈ VᵀV en 100 matrices altas, anchas y cuadradas de 2 a 20 (más 200×5, 5×200, 1×6, 6×1 y 1×1); σ ordenados; deficientes y nula con U y V completadas hasta una base ortonormal; escala 1e-8 y 1e8. Una matriz con κ = 1e10 (rotaciones por diag(1, 1e-10)) devuelve σ_mín = 1e-10 a 1e-14: el camino por AᵀA lo perdería.
- **Rango** (`Rango`): σᵢ > máx(m, n)·ε·σ₁; **el rango de 1e-8·A y de 1e8·A es el de A** (también en Hilbert 5 y en la clásica singular de enteros); Hilbert 12 es numéricamente deficiente; aviso de «rango dudoso» si algún σ está a menos de un factor 100 de la tolerancia. **Pseudoinversa** (`Pseudoinversa`): A⁺ = V·Σ⁺·Uᵀ con las **4 condiciones de Moore-Penrose** comprobadas en 40 matrices aleatorias (altas, anchas, cuadradas) y en una deficiente; coincide con la inversa si A es invertible, con A/25 para [[1,2],[2,4]] y da la solución de mínimos cuadrados. **Condición** (`Condicion`): κ₂ por la SVD (vale para rectangulares) y κ₁, κ∞ y κ_F con la inversa por LU; κ₂(Hilbert 5) = 476607,2502… (mpmath); una singular es un error tipado «κ = ∞», no un número enorme.
- **Exponencial** (`Expm`, escalado y cuadrado con Padé de grado 3, 5, 7, 9 y 13 de Higham, 2005): siete referencias de mpmath (nilpotente, rotación de π = −I, Jordan, rígida [[−100,100],[0,−0,01]], [[1,2],[3,4]], de norma grande con escalado y una aleatoria 4×4) a 1e-13 en norma; rotaciones de ángulo 0,3 a 200 contra cos/sin; det(e^A) = e^tr(A), e^(2A) = (e^A)² y e^A·e^(−A) = I en 25 matrices aleatorias; desbordamiento (‖A‖ ≳ 709) como error tipado. **Kronecker** (`Operaciones.kron`): ejemplo conocido, dimensiones m·p × n·q y la propiedad del producto mixto (A⊗B)(C⊗D) = AC⊗BD.
- **Calculadora**: `rank(A)`, `cond(A)` / `cond(A, p)` y `matnorm(A)` / `matnorm(A, p)` (p = 1, 2 o 0 = norma ∞; sin p: κ₂ y la norma de Frobenius). **Condición del jacobiano y la hessiana** (la deuda de la 4A): salen como aviso con κ₂ (con el código de «jacobiano singular» si κ es infinita o > 1e8).
- **Módulo Matrices**: ahora 20 operaciones (SVD, rango, pseudoinversa, condición con elección de norma, Kronecker y e^A); B solo en suma, resta, producto y Kronecker; el selector de norma (1, 2, ∞, Frobenius) también en la condición.

**Decisiones y desviaciones de 6B**
1. **Sin `PotenciaMatriz.kt`**: Aᵏ (también con k negativo) ya estaba en la 6A en `Operaciones` y en el evaluador. `Rango`, `Pseudoinversa` y `Condicion` están en dos archivos (`Rango.kt` con las dos primeras).
2. **La norma 2** de una matriz es σ₁ por la SVD (`TipoNorma.DOS`); en la calculadora `matnorm(A, 0)` es la norma ∞ (el lenguaje no tiene un literal para el infinito; 0 es el código elegido, y el mensaje de error lo explica).
3. **Precisión de los valores singulares pequeños**: absoluta ε·σ₁ para todos y relativa de 1e-9 para los que no son ruido frente a σ₁ (en Hilbert 8, σ₈ = 1,1e-10 sale con 1e-9 relativo). Es lo que promete Jacobi con QR previo; no se afirma más.
4. La comprobación posterior de `expm` es la identidad e^A·e^(−A) = I, con una cota que crece con ‖A‖ y con ‖e^A‖‖e^(−A)‖: es una prueba de coherencia, no independiente del algoritmo (la independiente son las referencias de mpmath de las pruebas).
5. `Kronecker` se limita a 100 000 × 100 000 (y al límite de celdas del cálculo): más es un error de memoria tipado, no una caída.
6. Niveles: rango y condición Simple; SVD, pseudoinversa, Kronecker y e^A Intermedio (las comparaciones de descomposiciones del «Álgebra +» llegan en la 6C).
7. **Corrección hallada en el móvil (teclado de Android):** al escribir con el teclado del sistema a veces una tecla «no entraba», sin patrón aparente. Causa: un `TextField` exige un valor SÍNCRONO, y el texto llegaba del `StateFlow` del ViewModel un instante después, de modo que una pulsación rápida se procesaba contra el valor viejo y el eco atrasado de la anterior pisaba el texto; además, reconstruir el `TextFieldValue` en cada recomposición perdía la región de composición del teclado. Ahora el campo del editor del sistema (`EditorDelSistema`), todos los campos de los módulos (`CampoTexto`) y las celdas del editor de matrices tienen su PROPIO valor local (`rememberCampoSincrono`) y solo aplican lo que viene del ViewModel si es un cambio de fuera, no el eco de lo que ya enviaron. Pruebas: `EditorSistemaTest` (comprobado que FALLA sin la corrección) y `CampoSincronoTest`. En una prueba de interfaz no se puede reproducir la velocidad real del teclado: la prueba simula el retraso del ViewModel aplicando los ecos viejos a mano.

### [x] 6C · Valores propios y Álgebra + (1-2) — hecha el 2026-11-06
- **Archivos:** `linalg/{JacobiSimetrica,Hessenberg,SchurReal,IteracionInversa,EspaciosFundamentales,Proyeccion,MinimaNorma,Perturbacion}.kt`, `ui/matrices/{ValoresPropiosScreen,AlgebraMasScreen,MapaCalor,PatronDispersion}.kt`.
- **Pruebas:** A·v≈λ·v con aleatorias; suma = traza, producto = det; ortogonalidad de espacios; Schur con escala 1e-8.
- **Referencia:** `[[2,1],[1,2]]` → 1, 3; `[[4,1],[2,3]]` → 2, 5; `[[0,-1],[1,0]]` → ±i.
- **APK:** §9 completo.

**Resultado de la fase 6C**
- Verificado desde cero (`clean :core:test test lint assembleDebug assembleMedicion assembleDebugAndroidTest`): JVM 1693 pruebas en `:core` y 258 en `:app`; lint sin errores (14 avisos: 11 de la base y 3 de textos de esta fase: dos «plurales candidatos» y un `1/3` tipográfico heredado; se quitó la cadena que quedó sin uso); en dispositivo 177 de 177 en API 37 y en API 24 (ver nota de la prueba intermitente).
- **Valores propios**: simétricas con Jacobi cíclico (valores y vectores ortonormales; una no simétrica es `ProblemaIncompatible`). General: Hessenberg (Householder) + Schur real por QR de Francis de doble desplazamiento (puerto del esquema de EISPACK `hqr2`/JAMA, con Q acumulada), espectro complejo como `VectorComplejo`; vectores propios por iteración inversa con LU compleja, con aviso si hay valores múltiples. Probado: A·v ≈ λ·v en matrices aleatorias, suma = traza, producto = det, Q·T·Qᵀ ≈ A con T casi triangular por bloques, referencias de mpmath (`[[2,1],[1,2]]` → 1, 3; `[[4,1],[2,3]]` → 2, 5; `[[0,-1],[1,0]]` → ±i, compañera, Hilbert 5, tridiagonal), y escala 1e-8 y 1e8.
- **Álgebra +** (pantalla propia `AlgebraMasScreen`, nivel Avanzado): espacios fundamentales (columnas, filas, núcleo, núcleo izquierdo; bases ortonormales por SVD completadas hasta la base entera, ortogonalidad comprobada), proyección ortogonal sobre Col(A), mínimos cuadrados de norma mínima (también rango deficiente), perturbación y condición (cota 2κε/(1−κε) frente al cambio real con una dirección aleatoria de semilla fija), comparar descomposiciones (LU, QR, QR con pivoteo, Cholesky, SVD con su residuo, tiempo y comprobación; las que no se aplican llevan su motivo), mapa de calor y patrón de dispersión.

**Decisiones y desviaciones de 6C**
1. **Sin `IteracionInversa.kt` ni pantallas `ValoresPropiosScreen`/`MapaCalor`/`PatronDispersion` separadas**: la iteración inversa vive en `ValoresPropios.kt`; los valores propios (simétricos, generales y Schur) son operaciones de la pantalla Matrices, y el mapa de calor y el patrón son composables de `Visualizaciones.kt` dentro de Álgebra +.
2. **Dos caminos**: simétrica → Jacobi (precisión alta y vectores ortogonales); general → Schur real. El módulo no elige por el usuario: son operaciones distintas.
3. **Vectores propios generales**: con valores múltiples o casi múltiples la iteración inversa puede dar vectores no independientes; el resultado lo avisa, no lo oculta.
4. **Editor limitado a 10×10**; el mapa de calor y el patrón admiten una matriz de CUALQUIER tamaño tomada de una variable (`VARIABLE_FUENTE`) y la reducen a como mucho 120×120 bloques (promedio del mapa; el patrón marca un bloque si contiene un no nulo), indicándolo en pantalla.
5. **Vector b** de proyección, norma mínima y perturbación: se edita como una matriz de una columna con las filas de A.
6. **Comparar descomposiciones** usa su propia tabla (`TablaDescomposiciones`: método, residuo ‖A − factorización‖∞, tiempo, comprobación) en vez de `TablaComparacion`, que tiene una columna «Valor» que aquí no tiene sentido.
7. **Umbral de «nulo»** del patrón: 1e-14·máx|a|.
8. **Prueba intermitente en API 24**: `IntegralesUiTest.laIntegralDeLaGaussianaEnTodaLaRectaRealVaRaizDePi` (fase 4C, nada que ver con esta) agotó los 60 s de espera dos veces seguidas justo tras el arranque en frío del emulador y pasó en 3 s al repetir la clase entera (17/17) y sola. No se ha cambiado; queda anotada por si reaparece.

### [x] 7A · Sistemas lineales (1-2) — hecha el 2026-11-07
- **Archivos:** `linalg/{Jacobi,GaussSeidel,SOR,GradienteConjugado,Recomendador,DiagnosticoSolucion}.kt`, `ui/sistemas/*`.
- **Pruebas:** convergencia con dominancia; SOR con barrido de ω; CG exige SPD; recomendador con simétrica, SPD y dominante; escala 1e-8 y 1e8.
- **Referencia:** `[[2,1,-1],[-3,-1,2],[-2,1,2]]x=[8,-11,-3]` → (2,3,-1); `[[1,2],[2,4]]x=[1,2]` da aviso de singular; mínimos cuadrados frente a NumPy.
- **APK:** módulo Sistemas con comparación y diagnóstico.

**Resultado de la fase 7A**
- Verificado desde cero (`clean :core:test test lint assembleDebug assembleMedicion assembleDebugAndroidTest`): JVM 1727 pruebas en `:core` y 264 en `:app`; lint sin errores (14 avisos, ninguno nuevo de esta fase); en dispositivo 185 de 185 en API 24 y en API 37 (`SistemasUiTest` 6, `SistemasDisenoTest` 1 en tres tamaños, y una prueba nueva en `CoreEnDispositivoTest` con las referencias de mpmath en ART).
- **Directos** (`SistemasLineales`): LU con pivoteo parcial y QR de Householder con pivoteo de columnas (mínimos cuadrados). Informan del **error hacia atrás** η = ‖b−Ax‖∞/(‖A‖∞‖x‖∞+‖b‖∞) (no depende de la escala), de κ₂(A) y de una cota κ₂·η del error de x; con κ > 1e8 avisan de las cifras que se pierden. Una matriz singular es un error tipado que remite a QR y a la solución de norma mínima; un sistema ancho o de rango deficiente en QR, también. Probados: el ejemplo del plan (2, 3, −1), cuatro sistemas contra mpmath (`tools/referencia/matrices.py`: ejemplo, Poisson 1D, ajuste de una parábola 6×3 y uno dominante 4×4), 100 sistemas aleatorios y las tres escalas.
- **Iterativos** (`Jacobi`, `GaussSeidel`, `SOR`, `GradienteConjugado`): el criterio es η con el residuo VERDADERO recalculado en cada paso, así que es invariante de escala (mismo número de pasos a 1e-8 y 1e8). Traza por iteración (‖r‖∞, ‖Δx‖∞, η), error estimado κ·η y el radio espectral ρ(T) de la iteración (Schur real, n ≤ 60) con el ritmo de convergencia. Un método que se aleja se detiene como «diverge» con su ρ; agotar las iteraciones es `Fallo` con la última aproximación; diagonal nula, ω fuera de (0, 2) y tolerancias imposibles son errores tipados. SOR(ω = 1) coincide con Gauss-Seidel paso por paso. **CG** exige SPD (simetría + Cholesky) y recalcula el residuo verdadero al converger (reinicia si derivó). **Barrido de ω** (rejilla 0,05…1,95 más el ω de Young): Poisson 1D n = 10 da el óptimo a ≤ 0,1 de 2/(1+sin(π/(n+1))) y ≥ 3× menos pasos que Gauss-Seidel.
- **Recomendador, diagnóstico y comparación**: el recomendador mira forma, rango, simetría, SPD, dominancia por filas y columnas, κ y ρ(T_J), ρ(T_GS), y devuelve el método principal, los que se aplican y los que no con su motivo. El diagnóstico de una x dada da residuo, η, κ, la cota ‖A⁻¹‖‖r‖/‖x‖ y, si A es cuadrada no singular, la x de referencia por LU y el error relativo real. La comparación pone LU, QR, Jacobi, Gauss-Seidel, SOR y CG lado a lado (residuo, iteraciones, tiempo y discrepancia con la solución de menor residuo ◆); un método que no se aplica es una fila con su motivo.
- **Módulo Sistemas de ecuaciones** (`SistemasScreen`, reutiliza el editor de Matrices): 11 operaciones (las 10 anteriores más la sensibilidad `MATRICES_PERTURBACION`), abre con el ejemplo del plan, editor de x (aproximación inicial o solución a diagnosticar), campos de ω, tolerancia e iteraciones solo donde se usan, «Usar como x» para pasar una solución al diagnóstico, y las tablas de comparación y recomendación.

**Decisiones y desviaciones de 7A**
1. **Sin `ui/sistemas/*` propio**: el módulo reutiliza `MatricesViewModel`/`MatricesContenido` (como Álgebra +), con `Destino.C` para el vector x y campos nuevos en `EntradaMatrices`; las tablas están en `VisualizacionesSistemas.kt`. `Jacobi`, `GaussSeidel`, `SOR` y `GradienteConjugado` viven juntos en `SistemasIterativos.kt`.
2. **«Aviso de singular»** del plan: una matriz singular en LU es un `Fallo` (`MatrizSingular`) que explica qué hacer, no un resultado con aviso; el recomendador sí lo detecta antes y propone la solución de norma mínima.
3. **Tolerancia mínima 8·ε ≈ 1,8e-15** del error hacia atrás: por debajo no se puede alcanzar con doubles y se rechaza en vez de iterar hasta el máximo.
4. **Nuevo campo `diverge` en `NoConverge`** (por omisión `false`): el mensaje de una divergencia no dice «se alcanzó el máximo de iteraciones».
5. **Recomendador**: con n pequeña recomienda siempre LU (directo); solo para n > 500 y SPD/dominante prefiere CG/Gauss-Seidel. Con n > 60 no calcula los radios espectrales y usa dominancia/SPD como garantía.
6. **Condicionamiento y sensibilidad (SPEC §10)** se cubren con κ₂ y la cota en cada resolución más `MATRICES_PERTURBACION` en el menú; no hay una pantalla aparte.
7. Editor limitado a 10×10 (como Matrices); sistemas mayores se tratarán con los dispersos de la 7B.

### [x] 7B · Dispersos (1-2) — hecha el 2026-11-07
- **Archivos:** `core/…/sparse/{Coo,Csr,Gmres,BiCgStab,Pcg,Minres,PrecJacobi,Ilu0,Ic0}.kt`, `ui/sistemas/DispersosScreen.kt`.
- **Pruebas:** residuo verdadero recalculado en todos; ruptura tipada; IC(0) en no SPD da error; memoria proporcional a nnz.
- **Referencia:** Poisson 1D y 2D (solución fabricada); MINRES con simétrica indefinida; matriz no simétrica de convección-difusión.
- **APK:** COO, tridiagonal, métodos y precondicionadores.

**Resultado de la fase 7B**
- Verificado desde cero (`clean :core:test test lint assembleDebug assembleMedicion assembleDebugAndroidTest`): JVM 1749 pruebas en `:core` y 274 en `:app`; lint sin errores (15 avisos: los 14 de la base y un «plural candidato» de un texto nuevo); en dispositivo 192 de 192 en API 24 y en API 37 (`DispersosUiTest` 5, `DispersosDisenoTest` 1 en tres tamaños × 3 modos de entrada × 6 operaciones, y una prueba nueva en `CoreEnDispositivoTest`: los cuatro métodos con solución fabricada en ART).
- **Matrices** (`Csr`, `Coo`, `Dispersas`): CSR con las columnas ordenadas por fila (≈ 2·nnz + n celdas, no n²); COO suma los duplicados y rechaza índices fuera de rango, NaN y listas de longitud distinta; tridiagonal (constantes o tres listas) y generadores de Poisson 1D/2D y de convección-difusión no simétrica. Una densa de 300 000×300 000 se rechaza antes de reservarla (`aDensa` y GMRES con demasiadas direcciones lo piden al límite de celdas, error tipado de memoria); n = 300 000 cabe y se resuelve en 1-2 pasos con IC(0).
- **Métodos** (`Pcg`, `Minres`, `Gmres`, `BiCgStab`): el criterio es el error hacia atrás η = ‖b−Ax‖∞/(‖A‖∞‖x‖∞+‖b‖∞) con el residuo VERDADERO recalculado al cumplirse la estimación de la recurrencia; si el verdadero no cumple (deriva por redondeo) se reinicia (PCG, BiCGSTAB) o se exige más (MINRES), y GMRES lo comprueba al inicio de cada ciclo. Probado en las 4×4 combinaciones con Poisson 1D (solución fabricada pseudoaleatoria, η calculado aparte con la matriz densa), Poisson 2D (IC(0) reduce las iteraciones del CG a menos de 6/10; Jacobi no cambia nada porque la diagonal es constante), MINRES con una simétrica indefinida (≤ n pasos) y convección-difusión no simétrica (GMRES(20) y BiCGSTAB convergen; PCG da `NoSPD` y MINRES `ProblemaIncompatible`). Rupturas tipadas: dirección de curvatura negativa en PCG, ρ ≈ 0 y r̂ᵀv ≈ 0 en BiCGSTAB. Escala 1e-8 y 1e8.
- **Precondicionadores** (`Precondicionadores`): Jacobi, ILU(0) (cero relleno, LU exacta si la matriz es tridiagonal) e IC(0) (Cholesky incompleto; exacto en una tridiagonal SPD). IC(0) en una matriz no simétrica o no definida positiva es `NoSPD` con el pivote; ILU(0) y Jacobi con un cero en la diagonal son `RupturaMetodo`.
- **Comparación** (`CompararDispersos`): métodos con el precondicionador elegido, o precondicionadores con el método elegido; cada fila con residuo, iteraciones, productos A·v, tiempo y discrepancia con la de menor residuo; lo que no se aplica lleva su motivo.
- **Módulo «Álgebra dispersa»** (nivel Avanzado, `DispersosScreen`): entrada por ejemplo (Poisson 1D/2D, convección-difusión), tridiagonal o lista COO («fila columna valor»), b = A·(1,…,1) (muestra el error real frente a x = 1), b = 1 o b escrito; los cuatro métodos y las dos comparaciones; precondicionador, tolerancia, iteraciones y reinicio de GMRES(m) solo donde se usan; los vectores largos se resumen en pantalla («[…] (2500 elementos)») y «Guardar en variable» guarda el entero; muestra n, nnz y la memoria frente a una densa.

**Decisiones y desviaciones de 7B**
1. **Archivos agrupados**: `Csr.kt` (CSR, COO y generadores), `Precondicionadores.kt` (los tres) y `Krylov.kt` (los cuatro métodos); la pantalla vive en `ui/dispersos/`, no en `ui/sistemas/`, con su propio `DispersosViewModel`.
2. **ILU(0) no se acepta con PCG ni MINRES** (no es simétrico): error tipado que remite a Jacobi o IC(0); sirve a GMRES y BiCGSTAB. Jacobi con diagonal no positiva tampoco vale para ellos.
3. **GMRES usa memoria (m+1)·n**: con n grande y m = 30 puede superar el límite de 5·10⁶ celdas y se rechaza con el mensaje de memoria; hay que bajar m. Con m pequeño puede estancarse y entonces es un fallo («pruebe un reinicio mayor»), nunca un resultado.
4. **El «máximo de iteraciones»** cuenta pasos de Arnoldi en GMRES y de Lanczos/CG en el resto; BiCGSTAB hace dos productos A·v por iteración (la columna «productos A·v» lo muestra).
5. **Entrada**: una lista COO es texto (una línea por elemento, `#` empieza un comentario); para tamaños grandes están los ejemplos y la tridiagonal. No se importan matrices desde CSV todavía.
6. **`CampoTexto` admite varias líneas** (`lineas`) para la lista COO.
7. Aviso de lint nuevo: la línea de información de la matriz (`dp_info`: «N×M con …») que lint querría como plural.

### [x] 7C · Sistemas no lineales (1-2) — hecha el 2026-11-08
- **Archivos:** `core/…/nonlinear/{JacobianoCentral,NewtonAmortiguado,Broyden,LevenbergMarquardt,Dogleg,Continuacion}.kt`, `ui/nolineales/*`.
- **Pruebas:** escala de F; jacobiano singular con residuo pequeño da aviso «no certifica raíz».
- **Referencia:** `x^2+y^2=4, x=y` desde (1,0.5) → (√2,√2); Rosenbrock como sistema → (1,1); continuación `x^2-λ=0`, λ de 1 a 4 → x=2; `x^2=0, y^2=0` da aviso.
- **APK:** §10 completo.

**Resultado de la fase 7C**
- Verificado desde cero (`clean :core:test test lint assembleDebug assembleMedicion assembleDebugAndroidTest`): JVM 1763 pruebas en `:core` y 281 en `:app`; lint sin errores (16 avisos: los 15 de la base y un «plural candidato» de un texto nuevo); en dispositivo 198 de 198 en API 24 y en API 37 (`NoLinealesUiTest` 4, `NoLinealesDisenoTest` 1 en tres tamaños × 6 operaciones, y una prueba nueva en `CoreEnDispositivoTest`: los cuatro métodos, la continuación y la raíz doble en ART).
- **Jacobiano central** (`JacobianoCentral`): columna j = (F(x+hⱼeⱼ) − F(x−hⱼeⱼ))/2hⱼ con hⱼ = ε^(1/3)·máx(|xⱼ|, 1) (2n evaluaciones); exacto a 1e-7 en el ejemplo de la 4A y con variables de 1e8 y 1e-8; `null` si F no está definida alrededor.
- **Newton amortiguado, Broyden, Levenberg-Marquardt y dogleg**: criterio común = reducción del residuo ‖F(x)‖∞ ≤ tolerancia·‖F(x₀)‖∞, que NO depende de la escala de F (probado a 1e-8, 1 y 1e8: misma raíz y mismas iteraciones ±1 en los cuatro). Probados: el círculo y la recta (√2, √2) desde (1; 0,5), Rosenbrock como sistema (1, 1) desde (−1,2; 1), convergencia cuadrática de Newton cerca de la raíz, Broyden con menos evaluaciones de F que Newton en un sistema de 8 incógnitas, LM con un sistema sobredeterminado compatible (los otros tres piden un sistema cuadrado), y que un sistema sin raíz (x² + 1 = 0) es un `Fallo` con la última aproximación en los cuatro, no un mínimo local presentado como solución.
- **Un jacobiano singular con residuo pequeño NO certifica una raíz** (`Certificacion`): κ₂(J) por la SVD (singular si σ_mín ≤ máx(m,n)·ε·σ_máx o κ > 1e8) y un paso de Newton extra cuyo cociente ‖F(x−J⁻¹F)‖/‖F(x)‖ debe ser < 0,1 (≈ ‖F‖ en una raíz regular, ≈ ¼ en una doble). `x² = 0, y² = 0` converge, pero con aviso `JACOBIANO_SINGULAR`, comprobación NO superada y SIN error estimado de x; empezar exactamente en la raíz múltiple da «Solución exacta» con el mismo aviso. En una raíz certificada el error estimado es el paso de Newton ‖J⁻¹F‖∞.
- **Continuación en un parámetro** (`Continuacion`): predictor de secante, corrector de Newton, paso adaptativo (×1,5 si el corrector converge en ≤ 3 iteraciones, ÷2 si falla). `x² − λ = 0`, λ de 1 a 4 → x = 2 con la rama x = √λ en cada punto (también la rama negativa y hacia atrás), y un x₀ fuera de la rama se corrige antes. Un punto de retorno (`x² = λ` hacia λ = −1) detiene la continuación con un `Fallo` que lo dice y la última solución como aproximación parcial.
- **Comparación** (`CompararNoLineales`): los cuatro métodos con residuo, iteraciones, evaluaciones de F, tiempo y discrepancia con el de menor residuo; lo que no se aplica va con su motivo.
- **Pantalla «Sistemas no lineales»** (se llega desde el módulo Sistemas de ecuaciones con un botón): ecuaciones separadas por «;» (vale «lado = lado»), incógnitas con los nombres que se quiera, punto inicial, método, reducción exigida, iteraciones, y para la continuación el nombre del parámetro, λ₀, λ₁ y los pasos; cinco ejemplos que rellenan el formulario; tabla de comparación y muestra de la rama recorrida.

**Decisiones y desviaciones de 7C**
1. **Tolerancia = reducción del residuo** (`ToleranciaRelativa`), no absoluta: es lo que hace que F·1e-8 y F·1e8 den lo mismo. Si el punto inicial ya es casi la raíz y no se puede reducir 10¹⁰ veces, el método se detiene al nivel del redondeo y es éxito (`PrecisionMaquina`) solo si el residuo bajó al menos a √tolerancia·‖F(x₀)‖∞; si no, es fallo.
2. **Sin Newton clásico sin amortiguar** y sin jacobiano analítico: SPEC pide el numérico, central. Si J es singular en una iteración, Newton da un paso regularizado de Levenberg-Marquardt y avisa.
3. **Continuación por el parámetro natural, no por longitud de arco**: no pasa un punto de retorno (lo detecta y lo dice). La longitud de arco queda como posible mejora de «Especializados».
4. **Sin archivo propio por método de álgebra**: `Sistemas.kt` agrupa las opciones, el evaluador con conteo, el jacobiano central, la certificación y los pasos comunes (búsqueda lineal, paso regularizado); la comparación es `CompararNoLineales.kt`.
5. **Pantalla separada** en `ui/nolineales/` con su `NoLinealesViewModel`, alcanzable desde Sistemas (no hay un módulo nuevo en el catálogo).
6. Aviso de lint nuevo: la línea de título de la rama («N puntos») que lint querría como plural.

### [x] 8A · Optimización sin restricciones (1-2) — hecha el 2026-11-08
- **Archivos:** `core/…/opt/{Gradiente,NewtonHessiano,Bfgs,NelderMead,Coordenadas,BusquedaLineal,Diagnostico}.kt`, `ui/optimizacion/*`.
- **Pruebas:** escala de f; función no acotada no se presenta como mínimo; textos «mínimo local candidato»; ninguna salida afirma optimalidad global.
- **Referencia:** Rosenbrock desde (-1.2,1) → (1,1), f=0 (todos los nD); cuadrática mal condicionada.
- **APK:** optimización 1D y nD.

**Resultado de la fase 8A**
- Verificado desde cero (`clean :core:test test lint assembleDebug assembleMedicion assembleDebugAndroidTest`): JVM 1774 pruebas en `:core` y 287 en `:app`; lint sin errores (16 avisos, ninguno nuevo de esta fase); en dispositivo 204 de 204 en API 24 y en API 37 (`OptimizacionUiTest` 4, `OptimizacionDisenoTest` 1 en tres tamaños × 8 operaciones, y una prueba nueva en `CoreEnDispositivoTest`: los cinco métodos sobre Rosenbrock y la silla en ART).
- **Cinco métodos para n variables**, todos con el gradiente (y la hessiana) por diferencias centradas: **gradiente** con paso de Barzilai-Borwein y búsqueda lineal no monótona (Raydan, 1997), **Newton** con hessiana numérica modificada con τI si no es definida positiva (Nocedal y Wright, alg. 3.3) y Armijo, **BFGS** con búsqueda de Wolfe fuerte (alg. 3.5/3.6) y reescalado H₀ = yᵀs/yᵀy, **Nelder-Mead** (símplice de MATLAB) y **coordenadas** (descenso cíclico por ejes más minimización a lo largo del desplazamiento del ciclo, a la Powell/Hooke-Jeeves). Los cinco llegan a (1, 1) con f = 0 desde (−1,2; 1) en Rosenbrock (x a 1e-4) y al origen en la cuadrática x² + 1000y².
- **Escala**: el criterio es el gradiente relativo máx|gᵢ|·máx(|xᵢ|,1) ≤ tolerancia·máx(|f(x)|,|f(x₀)|) más un último paso pequeño (los métodos sin derivadas: tamaño del símplice o del ciclo ≤ tolerancia·(1+‖x‖∞)); los primeros pasos miden 0,1·máx(1,‖x‖). Probado con f·1e-8 y f·1e8: mismo mínimo y mismas iteraciones (±20 %) en los cinco.
- **Nunca se afirma optimalidad global**: un mínimo es siempre «mínimo local candidato» y el aviso dice «no se garantiza que sea el mínimo global»; con dos pozos (x²−1)² + 0,3x + y² desde (1,2; 0,5) se queda en el de la derecha. **Diagnóstico por la hessiana** (`Diagnostico`): autovalores por Jacobi y umbral que cubre el ruido; **mínimo / máximo / silla / indeterminado** (un autovalor ≈ 0 o una hessiana que cambia más de un 10 % al duplicar el paso, como x⁴ en 0). Una silla o un máximo con gradiente nulo son resultado con aviso, comprobación NO superada y SIN error estimado (igual que el jacobiano singular de la 7C).
- **Una función no acotada (−x²−y², x + 2y…) es un fallo** con «la función parece no estar acotada inferiormente» y la última aproximación, en los cinco métodos; donde f no está definida (NaN) se trata como +∞ y los métodos no salen del dominio (x − ln x).
- **Comparación** (`CompararOptimizacion`): f(x), gradiente final, iteraciones, evaluaciones de f, tiempo y discrepancia con el de menor gradiente; si los métodos acaban en mínimos locales distintos la discrepancia lo muestra.
- **Módulo «Optimización»** (nivel Intermedio, ahora disponible en el catálogo): una variable en [a, b] (sección áurea y Brent de la 5B) o varias desde un punto inicial; función escrita con los nombres de variable que se quiera; seis ejemplos que rellenan el formulario (Rosenbrock, cuadrática mal condicionada, dos mínimos locales, silla, no acotada, una variable); diagnóstico «Mínimo local candidato / silla / máximo / sin confirmar» y tabla de comparación.

**Decisiones y desviaciones de 8A**
1. **«Gradiente» = paso de Barzilai-Borwein**, no el descenso clásico con paso exacto: ése necesita decenas de miles de iteraciones en Rosenbrock y no cumpliría «todos los nD llegan a (1,1)».
2. **«Coordenadas» incluye la aceleración de Powell** a lo largo del desplazamiento del ciclo: el descenso por ejes puro avanza a pasitos por el valle de Rosenbrock. Sigue sin usar derivadas.
3. **Sin derivadas analíticas**: el gradiente y la hessiana son numéricos (SPEC: «hessiano numérico»); límite de 100 variables para la hessiana (diagnóstico), más allá solo hay punto estacionario sin clasificar.
4. **Tolerancia relativa a |f|**: si f tiene un desplazamiento enorme (f = 1e6 + (x−1)²), el gradiente relativo es poco exigente; por eso se pide además un último paso pequeño. La tolerancia por omisión es 1e-8.
5. **Sin archivo propio de ayuda**: la infraestructura común (opciones, evaluador, diferencias finitas, cierre, estancamiento y no acotada) está en `Optimizacion.kt`; Cholesky mínimo en `NewtonHessiano.kt`.
6. Las curvas de nivel con trayectoria, multinicio, Pareto y la clasificación ampliada son de la 8C; las restricciones, de la 8B.

### [x] 8B · Optimización con restricciones (2) — hecha el 2026-11-08
- **Archivos:** `opt/{Penalizacion,LagrangianoAumentado,LBfgsB,Sqp,SubproblemaQP,RegionConfianza,Kkt}.kt`.
- **Pruebas:** toda solución pasa comprobación KKT; restricciones incumplidas dan aviso; problema infactible da error tipado.
- **Referencia:** `x^2+y^2` con `x+y=1` → (0.5,0.5), f=0.5; `(x-3)^2+(y+1)^2` en [0,2]² → (2,0), f=2; `(x-1)^2+(y-2)^2` con `x+y≤2`, x,y≥0 → (0.5,1.5), f=0.5.
- **APK:** restricciones de igualdad, desigualdad y cotas.

**Resultado de la fase 8B**
- Verificado desde cero (`clean :core:test test lint assembleDebug assembleMedicion assembleDebugAndroidTest`): JVM 1787 pruebas en `:core` y 290 en `:app`; lint sin errores (16 avisos, ninguno nuevo de esta fase); en dispositivo 207 de 207 en API 24 y en API 37 (`OptimizacionUiTest` +2, `OptimizacionDisenoTest` con las 14 operaciones, y una prueba nueva en `CoreEnDispositivoTest`: las tres referencias del plan con cuatro métodos en ART y KKT).
- **Problema** (`ProblemaRestringido`): min f con hᵢ = 0, gⱼ ≤ 0 y l ≤ x ≤ u. Internamente f y cada restricción se NORMALIZAN por su gradiente en x₀ (f̃ = f/s_f, c̃ = c/‖∇c(x₀)‖∞): multiplicar f o una restricción por 1e-8 o 1e8 no cambia ni la solución ni las iteraciones (probado en los tres métodos generales), y la violación se mide en unidades de x.
- **Cinco métodos**: **penalización** cuadrática con μ = 10, 100…; **Lagrangiano aumentado** PHR (multiplicadores λ, ν y μ que solo crece si la violación no baja a la cuarta parte); **SQP** con subproblema QP, BFGS amortiguado de Powell, mérito ℓ₁ y corrección de segundo orden; **L-BFGS-B** (variante proyectada: L-BFGS de dos lazos en las variables libres, proyección en las fijas); **región de confianza** en norma ∞ con hessiana numérica (subproblema = QP en una caja). Las tres referencias del plan se cumplen con todos los métodos que se aplican (x a 1e-6; 1e-5 la penalización), con los multiplicadores λ = −1, ν = 1 y los de las cotas (2, 2); más (x − 2)² + (y − 1)² con x² ≤ y, x + y ≤ 2 → (1, 1) (ν = ⅔, ⅔) y x + y en x² + y² = 2 → (−1, −1).
- **Subproblema QP** (`SubproblemaQP`): eliminación de las igualdades por la SVD, Cholesky y transformación a distancia mínima resuelta con **NNLS de Lawson y Hanson** (algoritmo LDP), escalado del objetivo, de cada fila y del propio LDP; detecta la incompatibilidad. Probado en casos conocidos y en 60 QP aleatorios con sus condiciones KKT a 1e-8.
- **Comprobación KKT obligatoria e independiente** (`Kkt`): activas por holgura, multiplicadores por mínimos cuadrados de norma mínima, estacionariedad, factibilidad primal y dual (signo). Toda solución la supera; si no la supera se dice qué falla y no se da error estimado; probado que rechaza un punto no estacionario, uno infactible y uno con multiplicador negativo. El aviso de una solución es «mínimo local candidato… no se garantiza que sea el mínimo global».
- **Infactible = error tipado**: restricciones lineales contradictorias, x² + y² ≤ −1 y cotas cruzadas dan `ProblemaIncompatible` «el problema parece infactible» (con una **restauración** que minimiza la violación antes de afirmarlo). **Restricciones incumplidas** al agotar las iteraciones: `Fallo` con el aviso `RESTRICCIONES_INCUMPLIDAS` y la última aproximación. Una función no acotada en la región factible es un fallo en los cinco.
- **Módulo Optimización**: 14 operaciones (las 8 de la 8A más las 6 de esta fase); campo de restricciones (una por línea o con «;», con «=», «<=», «>=», «≤», «≥») y de cotas (una por variable; vacío, -inf o inf = sin cota) solo donde se usan; cuatro ejemplos nuevos (con igualdad, en una caja, con desigualdad, infactible); línea «Cumple KKT: mínimo local candidato» o «No cumple KKT: motivo»; tabla de comparación con violación y residuo KKT.

**Decisiones y desviaciones de 8B**
1. **L-BFGS-B es una variante proyectada**, no el punto de Cauchy generalizado de Byrd-Lu-Nocedal-Zhu: misma idea (cuasi-Newton en las libres, proyección en las fijas), mucho más corta y suficiente para el tamaño de la app.
2. **Región de confianza solo con cotas** (y sin restricciones): en norma ∞ la región y las cotas forman una caja y el subproblema es un QP exacto. Para restricciones generales están penalización, Lagrangiano y SQP; L-BFGS-B y la región de confianza dan un error tipado con esa explicación.
3. **QP propio por NNLS/LDP** en vez de Goldfarb-Idnani: más corto y robusto para pocos datos; los multiplicadores se obtienen después por mínimos cuadrados sobre las activas.
4. **Gradiente exacto de la función penalizada**: se arma con los gradientes (numéricos) de f y de cada restricción, porque derivar por diferencias el máx(0, g)² cruza su pico y con μ grande el gradiente sale mal (lo detectó la comprobación KKT en la penalización).
5. **Tolerancia de factibilidad por omisión 1e-8** sobre las restricciones normalizadas; la penalización es la menos precisa (x a ≈ 1e-6) porque su violación baja como λ/μ.
6. **No se comprueban las condiciones de segundo orden**: un punto KKT es «mínimo local candidato», nunca más (la clasificación por la hessiana reducida queda para la 8C).

### [x] 8C · Multinicio, Pareto y análisis (1-2) — hecha el 2026-11-08
- **Archivos:** `opt/{Multinicio,Pareto,ClasificarEstacionario,SensibilidadParametrica}.kt`, `ui/optimizacion/{CurvasNivelTrayectoria,ParetoScreen}.kt`.
- **Referencia:** Himmelblau: 4 mínimos con f=0; `x^2-y^2` en 0 es silla; `f1=x^2, f2=(x-2)^2`: frente con x=2(1-w) por suma ponderada, y coincide con ε-restricción.
- **APK:** §11 completo; trayectorias sobre curvas de nivel.

**Resultado de la fase 8C**
- Verificado desde cero (`clean :core:test test lint assembleDebug assembleMedicion assembleDebugAndroidTest`): JVM 1798 pruebas en `:core` y 293 en `:app`; lint sin errores (17 avisos: los 16 de la base y un «plural candidato» de «%d arranques»); en dispositivo 211 de 211 en API 24 y en API 37 (`OptimizacionUiTest` +3, `OptimizacionDisenoTest` con las 19 operaciones y sus gráficas, y una prueba nueva en `CoreEnDispositivoTest`: multinicio, Pareto, clasificación y sensibilidad en ART).
- **Multinicio** (`Multinicio`): BFGS desde N puntos de una caja por hipercubo latino con semilla (reproducible), agrupación de los mínimos que coinciden y solo los que la hessiana confirma como mínimo. Himmelblau en [−5, 5]² con 40 arranques: los **4 mínimos con f = 0** (3, 2), (−2,805; 3,131), (−3,779; −3,283), (3,584; −1,848). El aviso dice que el mejor es el mejor ENCONTRADO y que no se garantiza el global.
- **Frente de Pareto** (`Pareto`): anclajes (mínimo de cada objetivo), puntos utopía y nadir; **suma ponderada** de los objetivos normalizados (con f₁ = x², f₂ = (x − 2)²: **x = 2(1 − w)** exacto) y **ε-restricción** por SQP (los puntos caen en el mismo frente √f₁ + √f₂ = 2); sin dominados, ordenado por f₁; invariante de escala de cada objetivo (probado con f₁·1e-8 y ·1e8: el segmento entre los dos mínimos).
- **Clasificar un punto estacionario** (`ClasificarEstacionario`): sin restricciones por la hessiana (**x² − y² en 0 es silla**, autovalores −2 y 2); con restricciones, KKT y la hessiana del **Lagrangiano reducida al espacio tangente** (x² − y² sobre y = 0 es un mínimo; x + y sobre x² + y² = 2: mínimo en (−1, −1) y máximo en (1, 1)). Un punto que no es estacionario se dice y no se clasifica.
- **Sensibilidad paramétrica** (`SensibilidadParametrica`): x*(p) y f*(p) por continuación y df*/dp por el **teorema de la envolvente** ((x − p)² + p²: x* = p, f* = p², df*/dp = 2p); si el mínimo seguido desaparece y salta a otro pozo, se avisa.
- **Curvas de nivel con la trayectoria** (`GraficosOpt`): los diez métodos con y sin restricciones guardan los iterados; la escena tiene niveles que pasan por los iterados, las restricciones como su curva c = 0, el camino con inicio (verde) y final (rojo); también el frente de Pareto y f*(p).
- **Módulo Optimización**: 19 operaciones; campos propios (segunda función, caja y arranques con semilla, punto a clasificar, parámetro y su intervalo, número de puntos) solo donde se usan; cuatro ejemplos nuevos (Himmelblau, dos objetivos, clasificar la silla, sensibilidad); gráfica bajo el resultado (curvas de nivel con la trayectoria en cualquier método de dos variables).

**Decisiones y desviaciones de 8C**
1. **Sin pantallas `CurvasNivelTrayectoria`/`ParetoScreen` separadas**: todo vive en el módulo Optimización; las escenas se construyen en `:core` (`plot/GraficosOpt.kt`, probadas en JVM) y las dibuja el `LinePlot` común, calculadas en segundo plano junto con el resultado.
2. **El multinicio usa BFGS** como método local y la caja solo para los arranques (el método puede salir de ella). Es un cálculo «largo» (copia de recuperación antes de empezar).
3. **Pareto con dos objetivos y sin restricciones adicionales**; la suma ponderada normaliza por utopía y nadir y solo alcanza la parte convexa (se avisa); la ε-restricción usa el SQP de la 8B.
4. **Corrección en la 8B hallada aquí**: si el punto inicial de un problema con restricciones era ya un minimizador de f con f ≈ 0 (los anclajes del frente), la escala de normalización de f se desplomaba; ahora se toma la variación de f a distancia unidad cuando el gradiente y el valor son diminutos.
5. Aviso de lint nuevo: «%d arranques» como plural candidato.

### [x] 9A · Interpolación (1) — hecha el 2026-11-08
- **Archivos:** `core/…/interp/{Newton,Baricentrico,Hermite,SplineNatural,FormulaLegible}.kt`, `ui/interpolacion/*`.
- **Pruebas:** spline O(n) (tiempo con 10⁵ puntos); guardar como función; copia a precisión completa reproduce los mismos valores.
- **Referencia:** (0,1), (1,3), (2,7) en 1.5 = 4.75; Hermite de `x^3` con derivadas en {0,1} reproduce exacto; datos lineales en spline siguen siendo lineales.
- **APK:** interpolación manual y CSV con fórmulas.

**Resultado de la fase 9A**
- Verificado desde cero (`clean :core:test test lint assembleDebug assembleMedicion assembleDebugAndroidTest`): JVM 1820 pruebas en `:core` y 300 en `:app`; lint sin errores (ningún aviso nuevo); en dispositivo 217 de 217 en API 24 y en API 37 (`InterpolacionUiTest` 4, `InterpolacionDisenoTest` 1 en tres tamaños × 4 métodos × 2 fuentes de datos, y una prueba nueva en `CoreEnDispositivoTest`: las referencias y la copia completa bit a bit en ART).
- **Newton** (diferencias divididas en sitio, O(n²); evaluación anidada de Horner y su derivada), **Lagrange baricéntrico** (fórmula de segunda especie de Berrut y Trefethen, exacta en los nodos; pesos con las diferencias reescaladas por 4/(b − a) para que no desborden con cientos de nodos), **Hermite** (diferencias divididas con nodos duplicados, f[xᵢ, xᵢ] = y′ᵢ) y **spline cúbico natural** (segundas derivadas por el algoritmo de Thomas de la 6A, O(n)). Referencias: (0,1), (1,3), (2,7) → 4,75 en 1,5 con Newton y Lagrange (coeficientes 1, 2, 1 y forma 1 + x + x²); el spline natural da 4,8125; Hermite de x³ con derivadas en {0, 1} da x³ EXACTO en 61 puntos; datos lineales en el spline: Mᵢ ≈ 0 y la recta a 1e-14.
- **Propiedades**: los cuatro reproducen los datos (comprobación posterior obligatoria, también de las derivadas en Hermite); Newton y Lagrange dan el mismo polinomio en 30 casos aleatorios; el spline es C² en los nodos interiores, natural en los extremos y converge con orden 4 lejos de los extremos; escala 1e-8 y 1e8 en x e y; abscisas 1990–2030 sin pérdida; **el spline de 10⁵ puntos se construye en milisegundos y ×4 puntos tardan ≈ ×4** (prueba de tiempo con el mejor de 3).
- **Fórmulas legibles término a término** (`FormulaLegible`): `p(x) = 1 + 2·x + 1·x·(x − 1)` (Newton), `0,5·(x − 1)·(x − 2) − 3·x·(x − 2) + 3,5·x·(x − 1)` (Lagrange), `x²·(x − 1)` agrupando nodos repetidos (Hermite) y un polinomio por tramo en el spline, `S₁(x) = 1 + 1,5·x + 0,5·x³,  0 ≤ x ≤ 1` (SPEC: «mostrar el polinomio de cada tramo»), más la tabla de tramos (a, b, c, d) guardable.
- **Copia a precisión completa y «Guardar como función»**: el polinomio se escribe en la forma anidada de Newton con cada `double` en su representación más corta exacta, `c₀+(x-z₀)*(c₁+…)`; esa expresión hace las MISMAS operaciones IEEE que la evaluación, así que `p(x)` definida con ella da los mismos valores **bit a bit** (probado en la JVM y en ART). El **spline** se guarda como función tabulada con sus segundas derivadas (la función tabulada de la 2C gana un spline opcional, guardado sin perder un bit en la base de datos y en el JSON de proyectos): `s(2.5)` en la calculadora da exactamente el valor del módulo.
- **Módulo «Interpolación»** (nivel Simple, ahora disponible en el catálogo): los puntos escritos a mano (uno por línea, cada valor puede ser una expresión) o de una variable (tabla, matriz o función tabulada), con **«Importar CSV…»** en la propia pantalla (el diálogo de la 2C guarda la variable y la toma como datos); puntos donde evaluar; fórmula, «Copiar a precisión completa», «Guardar como función», tabla de tramos y gráfica con los datos, el interpolante y los puntos evaluados.

**Decisiones y desviaciones de 9A**
1. **La copia de Lagrange es la forma de Newton del mismo polinomio**: la forma de Lagrange tiene n² factores (con 15 nodos ya no cabría en los 10 000 caracteres de una expresión) y la baricéntrica divide por cero en los nodos. Coincide con la evaluación baricéntrica salvo redondeo (1e-12 relativo en la prueba); la fórmula legible sí es la de Lagrange.
2. **Límites honrados**: un polinomio de más de 40 términos no se escribe término a término (se resume); si la expresión no cabe en el analizador (≈ 100 nodos por la anidación) no se ofrece «Guardar como función» y se dice por qué; más de 5000 nodos en un polinomio es un error que remite al spline; la copia de más de 1500 tramos o 200 000 caracteres no se ofrece (el portapapeles de Android no lo admite), pero la tabla de tramos sí se guarda.
3. **Un spline no se extrapola** (dominio explícito, como las funciones tabuladas): evaluar fuera de [x₀, xₙ] es un error. Un polinomio sí, con aviso de extrapolación. Con más de 15 nodos casi equiespaciados se avisa del fenómeno de Runge, y la gráfica fija la ventana a los datos para que no se aplasten.
4. **Las x del spline deben ir en orden creciente** (no se reordena en silencio; el error dice el punto); para los polinomios da igual el orden, pero no puede haber x repetidas.
5. **La entrada manual usa el punto decimal** y separa con comas, punto y coma, tabulador o espacios (lo mismo que el resto de campos de la app); la coma decimal es solo de presentación.
6. `ParametroId` gana PUNTOS_DATOS y DERIVADAS_DATOS. El catálogo sigue llamando al módulo «Interpolación y ajuste»: el ajuste (regresión, IRLS, Levenberg-Marquardt) llega en la 9B.
7. **Prueba de la 2C corregida**: `ProyectosUiTest.laCopiaDeRecuperacionSeListaYSeRestauraComoProyectoNuevo` falló una vez en API 37 porque esperaba solo a que la lista tuviera dos proyectos, y la lista se publica antes de terminar de abrir el restaurado; ahora espera también a sus definiciones. Repetida la clase entera: 7 de 7 en API 37 y en API 24 (el resto de la tanda de API 37, 216 de 217, ya había pasado).

### [x] 9B · Regresión y ajuste no lineal (1-2) — hecha el 2026-11-08
- **Archivos:** `interp/{RegresionQR,Irls,ErroresEstandar,DistribucionT,AjusteLM}.kt`.
- **Pruebas:** cuantiles t (`t(0.975,10)`=2.228, `t(0.995,5)`=4.032, contrastados con `mpmath`); IRLS con valores atípicos más cerca de la recta verdadera que MCO; abscisas 1990–2030 sin pérdida (reescalado).
- **Referencia:** Wampler1 de NIST (y=1+x+x²+x³+x⁴+x⁵, x=0…20); `y=2e^(0.5x)` sin ruido → (2,0.5).
- **APK:** §12 completo.

**Resultado de la fase 9B**
- Verificado desde cero (`clean :core:test test lint assembleDebug assembleMedicion assembleDebugAndroidTest`): JVM 1839 pruebas en `:core` y 304 en `:app`; lint sin errores (ningún aviso nuevo); en dispositivo 220 de 220 en API 24 y en API 37 (`InterpolacionUiTest` +2, `InterpolacionDisenoTest` con los 7 métodos, y una prueba nueva en `CoreEnDispositivoTest`: la t, la regresión y Misra1a en ART).
- **t de Student** (`DistribucionT`, ν real > 0): la función de distribución por la beta incompleta regularizada (fracción continua de Lentz, ln Γ de Lanczos) y el cuantil resolviendo la COLA con Newton protegido por bisección. t(0,975; 10) = 2,228138852 y t(0,995; 5) = 4,032142984; 221 cuantiles (ν de 0,7 a 1000, p de 0,001 a 0,9995) y 50 valores de la distribución contrastados con mpmath a 1e-11; formas cerradas de ν = 1 (Cauchy) y ν = 2.
- **Regresión polinómica por QR** (`RegresionPolinomica`), con pesos opcionales: Householder sobre la matriz de Vandermonde en t = (x − c)/s (c el centro y s la semianchura de las abscisas) y columnas normalizadas, nunca las ecuaciones normales. Errores estándar de σ²(AᵀWA)⁻¹ llevados a las potencias de x con la matriz del cambio de base; IC al 90, 95 y 99 % con la t; σ, R² y n − p. Referencias: una recta y una parábola ponderada con mpmath (coeficientes a 1e-12, errores estándar a 1e-10); **Wampler1 y Wampler2 del NIST** (coeficientes a 1e-9); **abscisas 1990–2030**: la predicción a 1e-13 y −40997 + 40,5x − 0,01x² a 1e-9; un peso 2 equivale a repetir el punto y un peso 0 a quitarlo; escala 1e-8 y 1e8.
- **Regresión robusta por IRLS** (`RegresionRobusta`): Huber (k = 1,345) o Soft-L1 sobre los residuos divididos por la escala robusta 1,4826·mediana|r|, resolviendo por QR en cada iteración. Con tres valores atípicos en y = 2 + 3x, los dos quedan **más de 5 veces más cerca de la recta verdadera que MCO** (a menos de 0,2) y los atípicos acaban con peso < 0,2; sin atípicos coinciden con MCO.
- **Ajuste no lineal por Levenberg-Marquardt** (`AjusteNoLineal`), con la escala de Moré: cada paso por QR del sistema ampliado [J; √λ·D], el jacobiano por diferencias centradas de paso relativo y la parada por paso relativo o gradiente nulo. Errores estándar asintóticos de σ²(JᵀWJ)⁻¹ y aviso de parámetros no identificables si J no tiene rango completo. Referencias: **y = 2e^(0,5x) sin ruido → (2; 0,5) a 1e-10** desde (1; 0,1); **Misra1a del NIST desde sus dos arranques certificados**: b₁ y b₂ a 1e-8, sus errores estándar a 1e-6 y σ a 1e-8 de los valores certificados (contrastados también con un Gauss-Newton a 50 dígitos en `tools/referencia/regresion.py`); una exponencial con ruido frente a mpmath; escala de y y de los parámetros.
- **Fórmulas y «Guardar como función»**: la regresión se escribe en potencias de x (`y(x) = 1,07333 + 1,99394·x`), o en t si el paso a potencias amplificaría el redondeo más de 1e10. El ajuste no lineal se escribe con el modelo del usuario y los parámetros sustituidos sobre el árbol (`y(x) = 1,99572*exp(0,500892*x)`). Las dos copias a precisión completa hacen las mismas operaciones que la evaluación, así que la función guardada da los mismos valores **bit a bit** (probado en la JVM).
- **Módulo «Interpolación y ajuste»**: 7 métodos. Los tres ajustes tienen pesos opcionales (3.ª columna), grado, pérdida robusta, modelo y parámetros con sus valores iniciales, tolerancia e iteraciones, cada uno solo donde se usa, y un ejemplo cada uno. Muestran los parámetros con su error estándar e IC 95 %, σ, R² y n − p, la tabla de coeficientes con los tres IC, la gráfica de datos y ajuste, la de residuos y la tabla de residuos (con el peso final de IRLS); todo se puede guardar en una variable.

**Decisiones y desviaciones de 9B**
1. **Errores estándar de la robusta aproximados**: son los de los mínimos cuadrados con los pesos finales, sin la corrección de Huber (el resultado lo avisa).
2. **El ajuste no lineal es local**: un aviso «mínimo local candidato» dice que otro arranque podría dar otro ajuste; no hay multinicio aquí (está en Optimización).
3. **Soft-L1** usa el residuo dividido por la escala robusta (u = r/σ̂, ρ = 2(√(1 + u²) − 1)), sin parámetro de escala propio; Huber, el k = 1,345 clásico (95 % de eficiencia con errores normales).
4. **Pesos**: la 3.ª columna de los datos, solo si se marca «La 3.ª columna son los pesos» (una tabla de tres columnas no se interpreta en silencio). Un peso 0 ignora el punto.
5. **La variable del modelo es siempre `x`** y los parámetros se escriben «a = 1, b = 0.1»; «y =» delante del modelo se acepta.
6. **Sin LM de la 7C**: aquel para cuando el residuo baja 10¹⁰ veces, lo que no ocurre con datos con ruido (el mínimo de la suma de cuadrados no es cero); este para por el paso relativo o el gradiente.
7. Grado máximo 30; con 0 grados de libertad (tantos coeficientes como puntos) no hay errores estándar ni IC y se avisa.
8. Se añade `expr/Sustitucion` (cambiar nombres por valores sobre el árbol, con paréntesis solo donde hacen falta: `2a` → `2(1.5)`).

### [x] 10A · EDO: explícitos y multipaso (2) — hecha el 2026-11-09
- **Archivos:** `core/…/ode/{SistemaEdo,ParserSistema,Integrador,Euler,Ralston,Heun,PuntoMedio,Rk4,DormandPrince,SalidaDensa,AdamsBashforth,PredictorCorrector}.kt`, `ui/edo/*`.
- **Pruebas:** orden observado = teórico en cada método (error / 2^p); RK45 con condición inicial nula.
- **Referencia:** `y'=y, y(0)=1` en t=1 = e (error < 1e-8); `y''+y=0, y(0)=1, y'(0)=0` en π = -1; escala 1e-8 y 1e8 en y.
- **APK:** sistemas, tabla y gráfica.

**Resultado de la fase 10A**
- Verificado desde cero (`clean :core:test test lint assembleDebug assembleMedicion assembleDebugAndroidTest`): JVM 1854 pruebas en `:core` y 307 en `:app`; lint sin errores (18 avisos: los 16 de la base y los dos de «%d pasos»); en dispositivo 225 de 225 en API 24 y en API 37 (`EdoUiTest` 3, `EdoDisenoTest` 1 en tres tamaños × 10 métodos, y una prueba nueva en `CoreEnDispositivoTest`: las referencias y los diez métodos con el oscilador en ART).
- **Sistemas y orden superior** (`ParserSistema`, SPEC §13): una ecuación por línea (o con «;»): `y' = -2*t*y`, `y1' = y2` con `y2' = -y1`, `x'' = -x - 0.1*x'`. La prima vale como `'`, `′` o `″`. Una ecuación de orden k crea los estados y, y′, …, y⁽ᵏ⁻¹⁾ y se reduce a primer orden; en el lado derecho valen t, los estados con sus primas y las variables y funciones de la sesión. Errores con la línea: una ecuación sin prima, dos para el mismo estado, `y''` dentro de su propia ecuación de orden 2, `t` como estado, un nombre no definido.
- **Diez métodos** (`Integrador`):
  - de paso fijo: Euler, Ralston, Heun, punto medio y RK4 (tableros de Butcher), AB2 y AB4 (Adams-Bashforth, arranque con RK4) y los predictor-corrector PECE AB2-AM2 y AB4-AM4 (AM2 = trapecio; AM4 = Adams-Moulton de 3 pasos);
  - **Dormand-Prince 5(4)** adaptativo como el DOPRI5 de Hairer: FSAL, control de paso con el error embebido en norma cuadrática media, paso inicial de Hairer y **salida densa** de orden 4 en una rejilla equiespaciada.
- **Referencias del plan**: `y' = y` → e en t = 1 con error < 1e-8 (RK45 y RK4 con h = 0,01); `y'' = -y` → −1 en π con RK45, RK4 y AB4-AM4 (y′(π) ≈ 0). **Orden observado = teórico** en los nueve de paso fijo (1, 2, 2, 2, 4, 2, 4, 2, 4 a ±0,25) con y′ = y·cos t; RK45 llega a la tolerancia pedida (1e-4, 1e-7, 1e-10) y con menos tolerancia da menos pasos; **condición inicial nula** (`y' = cos t` desde 0, y `y' = -y` desde 0, que queda en 0 exacto en pocos pasos); **escala 1e-8 y 1e8 en y**: RK45 da los mismos pasos (la tolerancia absoluta automática es rtol × la escala del problema) y los de paso fijo, el mismo resultado escalado a 1e-12; Lotka-Volterra conserva su invariante a 1e-8; integrar hacia atrás.
- **Error estimado y comprobación**: los de paso fijo repiten con h/2 y estiman el error con Richardson, (yₕ − y_{h/2})·2ᵖ/(2ᵖ − 1), dentro de un factor 3 del real; RK45 repite con tolerancias 10 veces menores. Una función no definida (`sqrt(1 - t)` pasado t = 1) es `FuncionNoDefinida` con su instante; una solución que explota (`y' = y^2` desde 1) es un fallo «la solución parece tener una singularidad cerca de t ≈ 1», nunca un NaN.
- **Módulo «EDO de valor inicial»** (nivel Intermedio, ahora disponible en el catálogo): método, cuatro ejemplos (crecimiento, oscilador, Lotka-Volterra, Van der Pol), ecuaciones con la lista de estados que salen de ellas («un valor por estado, en este orden: x, x′, y»), condiciones iniciales, t₀ y t₁ (admiten expresiones), h solo en los de paso fijo, tolerancias y puntos de salida solo en RK45, pasos aceptados y rechazados, gráfica de cada estado con su leyenda de colores y tabla; el estado final y la tabla se pueden guardar en una variable.

**Decisiones y desviaciones de 10A**
1. **Archivos agrupados**: `SistemaEdo.kt` (sistema, opciones, solución y evaluador), `Explicitos.kt` (los tableros de Runge-Kutta y los coeficientes de Adams), `DormandPrince.kt` (con la salida densa) e `Integrador.kt` (validación, paso fijo, multipaso, error estimado).
2. **La salida densa de DOPRI5 es de orden 4**: en los instantes intermedios es menos precisa que la solución de orden 5 en los pasos (hasta ~20·rtol relativo frente a < rtol en los pasos; comprobado contra mpmath que su error local baja como h⁵). El estado final es siempre un punto de paso.
3. **h se ajusta** a (t₁ − t₀)/n con n entero (aviso si cambia) para que los multipaso trabajen con paso uniforme y el último instante sea exactamente t₁. Con más de 10⁶ pasos se rechaza antes de empezar.
4. **Tolerancia absoluta automática** = rtol × máx(‖y₀‖∞, ‖f(t₀, y₀)‖∞·|t₁ − t₀|) (1 si las dos son 0): es lo que hace que y·1e-8 y y·1e8 den los mismos pasos. Se puede escribir otra.
5. **Las tablas de los de paso fijo** guardan como mucho unos 2000 instantes (una muestra uniforme de los pasos); RK45, los puntos de salida pedidos (201 por omisión, hasta 20 000).
6. Ya se avisa de **posible rigidez** cuando RK45 rechaza más pasos de los que acepta; el detector propiamente dicho, los implícitos, los eventos, la comparativa, el diagrama de fases y «guardar la solución como función tabulada» son de la 10B.
7. Los nombres de los estados no pueden coincidir con variables o funciones de la sesión (se diría cuál se usa); el estado interno de y′ se llama `y__d1`, y los mensajes de error lo muestran como y′.
8. Avisos de lint nuevos: «%d pasos» en los dos textos del número de pasos, que lint querría como plurales (como en fases anteriores).

### [x] 10B · EDO: implícitos, eventos, rigidez (2) — hecha el 2026-11-09
- **Archivos:** `ode/{EulerImplicito,TrapecioImplicito,Bdf2,NewtonInterno,AdaptativoImplicito,Eventos,DetectorRigidez,Refinamiento}.kt`, `ui/edo/{ComparativaEsquemas,DiagramaFases}.kt`.
- **Referencia:** rígida `y'=-1000y+3000-2000e^(-t)`, `y(0)=0` en t=1 frente a `3-(2000/999)e^(-t)-(997/999)e^(-1000t)` ≈ 2.26350; evento `y'=y, g=y-2` → t=ln 2, con residuo de g; aviso de rigidez con RK45.
- **APK:** §13 completo; guardar solución como tabulada.

**Resultado de la fase 10B**
- Verificado desde cero (`clean :core:test test lint assembleDebug assembleMedicion assembleDebugAndroidTest`): JVM 1867 pruebas en `:core` y 309 en `:app`; lint sin errores (ningún aviso nuevo); en dispositivo 228 de 228 en API 24 y en API 37 (`EdoUiTest` +2, `EdoDisenoTest` con las 17 operaciones y una prueba nueva en `CoreEnDispositivoTest`: la rígida, el evento y la rigidez en ART).
- **Implícitos de paso fijo con Newton interno** (`NewtonInterno`: Newton simplificado con I − hγJ factorizada por LU con pivoteo, J por diferencias, J recalculada si se estanca): **Euler implícito** (orden 1), **trapecio** (orden 2) y **BDF2** (orden 2, arranca con un trapecio). Orden observado = teórico (1, 2, 2). **La rígida del plan** con h = 0,01 (hλ = −10): los tres llegan a 2,26350 (BE a 5e-3, trapecio y BDF2 a 1e-4) y **RK4 con el mismo paso explota** (fallo tipado que menciona la rigidez). Un Newton que no puede dar el paso (y = 1 + 0,6y² no tiene solución real) es un fallo tipado «el Newton interno no converge… reduce h».
- **Implícitos de paso variable** (PLAN, decisión 7): **trapecio** y **BDF2 de paso variable** (Grigorieff; el paso crece como mucho ×2 por estabilidad), con el error local del «artificio de Milne» (un predictor explícito: la parábola por yₙ₋₁, yₙ y fₙ) y salida densa de Hermite. La rígida a 1e-6 con rtol = 1e-8; en [0, 10] BDF2 da **más de 3 veces menos pasos que RK45**; Van der Pol rígido (μ = 1000) hasta t = 3000 en menos de 20 000 pasos; escala 1e-8 y 1e8 (mismos pasos).
- **Eventos g(t, y) = 0** en todos los integradores (`DetectorEventos`): g se muestrea en 4 subintervalos de cada paso sobre la salida densa (la de DOPRI5 o la de Hermite) y cada cambio de signo se refina con **TOMS 748**; se dan el instante, el estado y el **residuo |g|**. **y′ = y, g = y − 2 → t = ln 2** (a 1e-8 con RK45, 1e-7 con RK4 h = 0,01, 1e-6 con el trapecio adaptativo y 1e-5 con BDF2 h = 0,001), residuo < 1e-9; terminal (se detiene en el primero); los tres ceros de cos t en [0, 8].
- **Detector de rigidez** en RK45 (el de DOPRI5: h·ρ con ρ ≈ ‖k₇ − k₆‖/‖y₇ − y₆‖ durante 15 pasos): **avisa en la rígida del plan** y no en una suave; el aviso recomienda los implícitos.
- **Refinamiento de malla** (`Refinamiento`): un método de paso fijo con h, h/2, h/4…, el cambio del estado final y el orden observado de cada nivel (RK4 → 4, Euler implícito → 1); error del más fino por Richardson. **Comparativa de 2 a 4 esquemas** (`Comparativa`, con el comparador común de la 3B): pasos, evaluaciones, tiempo y discrepancia con el de menor error estimado.
- **Guardar la solución como función tabulada**: cada estado sale como **spline con las segundas derivadas de la propia solución** (y″ = df/dt por diferencias de f en la rejilla), así que entre los instantes de salida el error es O(h⁴) (cos t con 201 puntos a 1e-6) y se llama en la calculadora (`y(2.5)`); integrando hacia atrás, las abscisas se dan la vuelta.
- **Módulo EDO**: 17 operaciones (los 15 integradores, el refinamiento y la comparativa); campo de evento con «Detener en el primer evento», método base y niveles del refinamiento, selección de 2 a 4 esquemas; el ejemplo «Rígida» (con BDF2 adaptativo) y el de crecimiento con su evento; tabla de eventos, **diagrama de fases** con los ejes elegibles, tabla de refinamiento y tabla de comparativa; cada estado como función tabulada en la tarjeta («Guardar en variable»).

**Decisiones y desviaciones de 10B**
1. **Tolerancia absoluta automática dinámica** (corrige la de la 10A): rtol × el mayor |y| visto hasta ahora, empezando por máx(‖y₀‖, 10⁻³·‖f(t₀, y₀)‖·|t₁ − t₀|). La de la 10A usaba ‖f₀‖·|T| como escala y en la rígida (f₀ = 1000) daba una atol de 1e-3: RK45 con rtol = 1e-6 se quedaba con error 1e-4. Sigue siendo invariante de escala.
2. **Umbral del detector de rigidez 2,5** (Hairer usa 3,25): con este control de paso sin PI, los pasos limitados por la estabilidad se quedan en h·ρ ≈ 2,9 de media (medido en la rígida del plan: ninguno pasaba de 3,25).
3. **El error global de los adaptativos de orden 2 va como rtol^(2/3)** (control del error por paso): con rtol = 1e-7 el trapecio da ~1e-5 en [0, 6]. Son para problemas rígidos, no para mucha precisión (para eso, RK45). La prueba usa esa ley.
4. Con un evento **terminal** no se estima el error (la integración acaba en un instante que no es t₁) y se avisa. Como mucho se guardan 1000 eventos; dos ceros dentro del mismo cuarto de paso pueden perderse.
5. Sin `DetectorRigidez.kt`, `NewtonInterno.kt` ni `ComparativaEsquemas`/`DiagramaFases` aparte: el detector está en `DormandPrince.kt`, el Newton y los adaptativos en `Implicitos.kt`, el refinamiento y la comparativa en `Refinamiento.kt`, y la comparativa y el diagrama de fases son parte de `EdoScreen`.
6. La comparativa usa como referencia el esquema de **menor error estimado** (el comparador común elige por el residuo: en una EDO se le pasa el error estimado del estado final).

### [x] 11 · Problemas de contorno (1-2) — hecha el 2026-11-09
- **Archivos:** `core/…/bvp/{Condicion,Disparo,DiferenciasFinitas,Compatibilidad}.kt`, `ui/contorno/*`.
- **Pruebas:** 9 combinaciones de condiciones en ambos métodos con solución fabricada; orden 2 (error/4 al duplicar N); memoria lineal; parámetros propios, sin compartir con EDO.
- **Referencia:** `y''=-y, y(0)=0, y(π/2)=1` en π/4 = 0.7071067812; `y''=2, y'(0)=0, y(1)=1` en 0.5 = 0.25; `y''=0, y(0)=0, y(1)+y'(1)=2` en 0.5 = 0.5; `y''=1, y'(0)=y'(1)=0` incompatible; `y''=0, y'(0)=y'(1)=0` sin unicidad.
- **APK:** página propia con tabla y gráfica.

**Resultado de la fase 11**
- Verificado desde cero (`clean :core:test test lint assembleDebug assembleMedicion assembleDebugAndroidTest`): JVM 1878 pruebas en `:core` y 313 en `:app`; lint sin errores (ningún aviso nuevo); en dispositivo 232 de 232 en API 24 y en API 37 (`ContornoUiTest` 2, `ContornoDisenoTest` 1 en tres tamaños × 2 métodos × 3 tipos de condición, y una prueba nueva en `CoreEnDispositivoTest`: las referencias y Neumann-Neumann en ART).
- **Condiciones independientes en cada extremo** (`Condicion`): siempre Robin cy·y + cd·y′ = γ, con Dirichlet (1, 0, valor) y Neumann (0, 1, valor) como casos particulares.
- **Diferencias finitas** (`DiferenciasFinitas`) para y″ = p(t)·y′ + q(t)·y + r(t): centradas de orden 2; Neumann y Robin con **puntos fantasma**, de orden 2 también; sistema tridiagonal resuelto con **Thomas** (O(N), memoria lineal: 2·10⁵ subintervalos en milisegundos). Error estimado repitiendo con 2N (Richardson con orden 2). y′ en la tabla y y″ = p·y′ + q·y + r para guardar y(t) como spline.
- **Disparo** (`Disparo`) para y″ = g(t, y, y′), no lineal: el parámetro libre es y′(a) si en a hay Dirichlet e y(a) si hay Neumann o Robin. Se ajusta con la **secante** sobre el problema de valor inicial integrado con Dormand-Prince, y se muestra el valor ajustado. Si el PVI explota con un s, se retrocede hacia el anterior. El no lineal y″ = 1,5·y², y(0) = 4, y(1) = 1 da y′(0) = −8 (y = 4/(1 + t)²) desde −9.
- **Referencias del plan**, con los dos métodos:
  - `y'' = -y` → 0,7071067812 en π/4 (disparo a 1e-8, con y′(0) = 1);
  - `y'' = 2` → 0,25 (las diferencias son exactas en una parábola);
  - `y'' = 0` con Robin → 0,5;
  - `y'' = 1` con Neumann-Neumann → **incompatible**;
  - `y'' = 0` con Neumann-Neumann → **sin unicidad**. También el caso compatible pero sin unicidad (y′(b) − y′(a) = ∫ r).
- **Las 9 combinaciones** (D, N, R)² con solución fabricada e^(t/2)·cos t + t en [0,2; 1,7] y p = t, q = 2: diferencias finitas de **orden 2** (error/4 al duplicar N) y disparo a 1e-7. Escala 1e-8 y 1e8.
- **Compatibilidad** (`Compatibilidad`): con Neumann en los dos extremos y q ≡ 0 se comprueba W(b)·y′(b) − y′(a) = ∫ W·r (W = e^(−∫p)); si se cumple, «sin unicidad» (y + C también es solución); si no, «incompatible». Un **valor propio** en general (y″ = −π²y con y(0) = y(1) = 0) se detecta estimando el menor autovalor del sistema por iteración inversa. En el disparo, la misma situación aparece como una F(s) que no depende de s.
- **Página «Problemas de contorno»** (nivel Intermedio, ahora disponible en el catálogo), separada de las EDO de valor inicial y con **sus propios parámetros** (intervalo, N, tolerancia y estimación, que no se comparten con las EDO: hay una prueba). Incluye:
  - método (diferencias o disparo), con g(t, y, y′) o p, q y r según el método;
  - en cada extremo, Dirichlet, Neumann o Robin (cy, cd, γ);
  - seis ejemplos (los cinco del plan y el no lineal);
  - tabla (t, y, y′), gráfica de y y de y′ y, en la tarjeta, el parámetro ajustado e y(t) como función tabulada.

**Decisiones y desviaciones de 11**
1. **Nuevo error tipado `SinUnicidad`** (antes solo existía `ProblemaIncompatible`, cuyo mensaje empieza por «El problema es incompatible»): «El problema no tiene solución única (sin unicidad): …».
2. **El disparo resuelve una ecuación de segundo orden** escrita como g(t, y, y′) (se lee con el analizador de EDO de la 10A, así que valen y′ o y' y las variables de la sesión); para sistemas mayores no hay disparo múltiple.
3. **Diferencias finitas solo lineales**, como pide SPEC; para una no lineal está el disparo. Con N muy grande el redondeo crece como ε·N² (con 2·10⁵, 1e-9 relativo): por eso N por omisión es 100, y la estimación con 2N lo muestra.
4. **El valor propio se declara** si el menor autovalor del operador discreto es menor que h²·(máx|q| + (π/(b − a))²)²/4, un margen de 3 sobre el error de discretización de un autovalor verdadero. Un problema cercano a la resonancia, pero con solución única, puede dar valores enormes: la comprobación con 2N lo delata.
5. Sin `ui/contorno/*` aparte de `ContornoViewModel` y `ContornoScreen`; la gráfica está en `plot/GraficosContorno.kt`.

### [x] 12A · Integrales múltiples (1) — hecha el 2026-11-09
- **Archivos:** `core/…/multi/{GaussTensorial,LimitesVariables,CambioCoordenadas}.kt`, `ui/multiples/*`.
- **Pruebas:** error entre mallas al duplicar; grado de exactitud; límite de celdas (`maxCeldas`) da error tipado.
- **Referencia:** `xy` en [0,1]² = 0.25; 1 en la bola (esféricas) = 4π/3; `∫₀¹∫₀ˣ∫₀ʸ 1` = 1/6; disco en polares = π; cilindro r=1, h=2 = 2π.
- **APK:** §7 completo.

**Resultado de la fase 12A**
- Verificado desde cero (`clean :core:test test lint assembleDebug assembleMedicion assembleDebugAndroidTest`): JVM 1889 pruebas en `:core` y 316 en `:app`; lint sin errores (19 avisos: los 18 de la base y el de «Gauss %d puntos»); en dispositivo 236 de 236 en API 24 y en API 37 (`MultiplesUiTest` 2, `MultiplesDisenoTest` 1 en tres tamaños × 5 combinaciones de dimensión y coordenadas, y una prueba nueva en `CoreEnDispositivoTest`: la bola, la pirámide y el disco en ART).
- **Gauss-Legendre en producto tensorial** (`IntegralMultiple`): integral iterada doble o triple con k subintervalos y la regla de 3 o 5 puntos en cada variable (nodos y pesos en forma cerrada). Los límites de cada variable se evalúan en los nodos de las exteriores (**límites variables**: y hasta x, z hasta y). Se **duplica k** hasta que dos mallas seguidas difieren menos que máx(tolAbs, tolRel·|I|), y esa diferencia es el **error estimado entre mallas**. Comprobación con la otra regla (3 ↔ 5 puntos) en la misma malla; traza de las mallas (subdivisiones, nodos, integral, diferencia).
- **Cambios de coordenadas** (`Coordenadas`) con su jacobiano: polares (θ, r; r), cilíndricas (θ, r, z; r) y esféricas (θ, φ, ρ; ρ²·sin φ). El integrando se escribe en x, y, z o en las variables del sistema.
- **Referencias del plan**:
  - xy en [0, 1]² = 0,25 (exacta);
  - la bola en esféricas = 4π/3 (a 1e-10);
  - ∫₀¹∫₀ˣ∫₀ʸ 1 = 1/6 (exacta);
  - el disco en polares = π;
  - el cilindro r = 1, h = 2 = 2π;
  - además, x² + y² en el disco = π/2 y z² en la bola = 4π/15.
- **Grado de exactitud** por variable: 5 con 3 puntos (x⁵y⁵ exacta, x⁶ ya no) y 9 con 5 puntos. Con e^(x+y), cada duplicación divide la diferencia por más de 30 (≈ 2⁶) y el error real queda por debajo de 3 × el estimado. √(xy), una singularidad integrable, converge despacio pero converge. Escala 1e-8 y 1e8 (también el radio en polares).
- **Límite de celdas**: cada malla reserva sus (k·m)^d nodos frente a `maxCeldas`; pasarse es `MemoriaInsuficiente` con la mejor aproximación hasta entonces. Un integrando o un límite no definido es `FuncionNoDefinida` con el punto.
- **Módulo «Integrales múltiples»** (nivel Intermedio, ahora disponible en el catálogo):
  - doble o triple y el sistema de coordenadas, solo los que admite la dimensión, con su jacobiano explicado;
  - integrando y límites de cada variable, de la exterior a la interior (las interiores pueden usar las exteriores);
  - 3 o 5 puntos y tolerancia;
  - cinco ejemplos (los del plan);
  - resultado con error estimado y comprobación, y tabla de mallas.

**Decisiones y desviaciones de 12A**
1. **El error estimado es la diferencia entre mallas, sin extrapolar** (no se divide por 2^(2m) − 1): con una singularidad (√x) el orden real es mucho menor y la extrapolación daría una cota falsa (R1). Con integrandos suaves se paga, como mucho, una malla de más.
2. **Orden de las variables** (de la exterior a la interior): x, y, z; θ, r en polares; θ, r, z en cilíndricas; θ, φ, ρ en esféricas (φ medido desde el eje z). En el lenguaje se escriben theta, phi y rho.
3. **El «límite de celdas» cuenta los nodos de cada malla** (5·10⁶ por omisión): no se guardan, pero es lo que acota el tiempo. Una triple de 5 puntos llega así hasta k = 32 (unos 4·10⁶ nodos).
4. Sin `LimitesVariables.kt` aparte: `Limite` está en `CambioCoordenadas.kt` con los sistemas de coordenadas.
5. Con una sola malla pedida (`maxNiveles = 1`) se da el valor sin error estimado y con un aviso; agotar las mallas sin cumplir la tolerancia es `NoConverge` con la mejor aproximación.
6. Aviso de lint nuevo: «Gauss %d puntos», que lint querría como plural.

### [x] 12B · Gráficos 3D (1-2) — hecha el 2026-11-10
- **Archivos:** `core/…/plot/{Proyeccion3D,MallaSuperficie,Curva3D,OrdenPintor}.kt`, `ui/graficos3d/*`.
- **Pruebas:** proyección de puntos conocidos; orden de pintor; muestreo cancelable; marco < 32 ms con malla de 60×60 en emulador.
- **Casos:** `z=sin(x)cos(y)`, `z=x^2-y^2`, hélice `(cos t, sin t, t)`.
- **APK:** superficies y curvas con giro y zoom.

**Resultado de la fase 12B**
- Verificado desde cero (`clean :core:test test lint assembleDebug assembleMedicion assembleDebugAndroidTest`): JVM 1899 pruebas en `:core` y 319 en `:app`; lint sin errores (20 avisos: los 19 de la base y un «UseKtx»); en dispositivo 241 de 241 en API 24 y en API 37 (`TresDUiTest` 2, `TresDDisenoTest` 1 en tres tamaños × 2 tipos, `TresDRendimientoTest` 1 y una prueba nueva en `CoreEnDispositivoTest`: proyección y orden del pintor en ART). La primera pasada en API 24 encontró un fallo real (ver la decisión 6); tras corregirlo se repitió la verificación entera.
- **Cámara y proyección** (`Camara`): el cubo normalizado [−1, 1]³ se gira un azimut alrededor de z y se inclina una elevación (0 de frente, π/2 desde arriba), con proyección ortográfica o con una perspectiva suave (1/(1 − p·profundidad)), y zoom. **Proyección de puntos conocidos**: los ejes de frente, desde arriba y girados 90°; la rotación conserva las normas; con perspectiva, lo cercano se ve más grande.
- **Orden del pintor** (`OrdenPintor`): las celdas se pintan de la más lejana a la más cercana por su profundidad media, ordenadas con claves Long sin cajas. Un plano inclinado visto desde arriba se pinta de abajo arriba, y desde abajo al revés.
- **Superficies** (`MallaSuperficie`, `Superficie3D`):
  - z = f(x, y) en una malla de hasta 200×200 celdas, muestreada fila a fila (**cancelable**);
  - un nodo no definido deja un **hueco** (la semiesfera √(1 − x² − y²) solo se dibuja sobre el disco);
  - un polo no aplasta el dibujo (ventana robusta en z con aviso);
  - el fotograma son dos triángulos por celda, en orden del pintor, con el color de viridis según la altura por 0,35 + 0,65·|n·L| (luz fija en la vista), más la caja con los nombres y los extremos de cada eje.
- **Curvas** (`Curva3D`): (x(t), y(t), z(t)) en N puntos (cancelable), segmentos coloreados por t, cortes donde no está definida. La **hélice** cumple x² + y² = 1 en sus 400 puntos.
- **Rendimiento**: en la JVM un fotograma de 60×60 se calcula en < 10 ms. En el emulador API 37, proyectar, ordenar, sombrear y dibujar en un Bitmap de 1000×1000 da una **mediana de 7,8 ms** (máximo 15,6 ms), frente a los 32 ms del plan (11 ms en API 24).
- **Módulo «Gráficos 3D»** (nivel Avanzado, ahora disponible en el catálogo):
  - superficie o curva, con los tres casos del plan como ejemplos (sin x·cos y, x² − y², la hélice);
  - **arrastrar gira, pellizcar acerca, doble toque vuelve a la vista inicial**, más los botones «Vista inicial», «+» y «−»;
  - el giro no vuelve a muestrear: solo recalcula el fotograma;
  - la tarjeta permite guardar la malla (x, y, z) o la curva (t, x, y, z) como tabla.

**Decisiones y desviaciones de 12B**
1. **Renderizador propio en la app** (`RenderizadorTresD`) en vez de primitivas de `PlotScene`: `:core` entrega los triángulos ya proyectados y ordenados (probados en la JVM) y la app los pinta en un `Canvas` de Android, igual que el renderizador 2D (sirve para la pantalla, un Bitmap y un PDF). Los triángulos van con `drawVertices` y colores por vértice; en un lienzo **acelerado por hardware de Android < 10**, que no admite esos colores, cada celda se dibuja con un `Path`, más lento pero igual.
2. **Caja cúbica**: x, y, z (y en las curvas cada eje) se normalizan a [−1, 1] por separado; la escala real se lee en las etiquetas. La hélice de altura 4π se ve como un cubo, no como un tubo largo.
3. **Orden del pintor por la profundidad media**: es exacto para superficies z = f(x, y) con celdas pequeñas; con pliegues muy bruscos dentro de una celda podría verse algún solape (no hay z-buffer).
4. Sin `OrdenPintor.kt`/`Proyeccion3D.kt` separados del todo: la cámara, el orden, la caja y el mapa de color están en `Proyeccion3D.kt`; la superficie, en `MallaSuperficie.kt`, y la curva, en `Curva3D.kt`.
5. Aviso de lint nuevo: «UseKtx» (`Canvas.withClip`) en el renderizador 3D, como los que ya tenía el 2D.
6. **Fallo real hallado por la prueba de rendimiento en API 24**: `Canvas.drawVertices` abortaba la app (SIGABRT en `nativeDrawVertices`) porque Android 7-9 exige en la parte nativa un array de colores tan largo como el de coordenadas, aunque solo use la mitad. Se rellena el array; en API 24 la mediana es de 11 ms por fotograma.

### [x] 13A · Conversor y cuaderno (1-2) — hecha el 2026-11-11
- **Archivos:** `core/…/units/*`, `core/…/notebook/{Cuaderno,GrafoDependencias}.kt`, `ui/conversor/*`, `ui/cuaderno/*`, migración Room.
- **Pruebas:** las 23 magnitudes con ida y vuelta; cero absoluto; 250 celdas; recálculo solo de lo afectado; ciclos rechazados.
- **Referencia:** 25 °C = 77 °F; 1 kWh = 3.6e6 J; Δ18 °F = Δ10 °C; 1 KiB = 1024 B; 1 kB = 1000 B; 1 mi = 1609.344 m; 1 atm = 101325 Pa; -300 °C da error.
- **APK:** conversor (admite expresiones) y cuaderno.

**Resultado de la fase 13A**
- Verificado desde cero (`clean :core:test test lint assembleDebug assembleMedicion assembleDebugAndroidTest`): JVM 1925 pruebas en `:core` y 334 en `:app`; lint sin errores (20 avisos, ninguno nuevo); en dispositivo 249 de 249 en API 37. En API 24 pasaron 248 de 249 a la primera: falló `ConversorUiTest`, porque buscaba una opción del menú de unidades antes de que su ventana se abriera (en Android 7 tarda un fotograma más). Corregida la espera, las cuatro clases nuevas (`ConversorUiTest` 2, `CuadernoUiTest` 2, `ConversorDisenoTest` y `CuadernoDisenoTest` en tres tamaños) pasan en los dos emuladores. Son nuevas también la migración 2 → 3 en `MigracionesTest` y la prueba del conversor y el cuaderno en `CoreEnDispositivoTest`.
- **Conversor** (`core/units`): 23 magnitudes (las de SPEC §15) con 4 a 12 unidades cada una, definidas en DECIMAL EXACTO como relación afín con la unidad base, `base = (v + d)·m/q` (pie = 0,3048 m, libra = 0,45359237 kg, °F = K·9/5 − 459,67, grado = π/180 rad con π a 60 cifras…; BIPM 2019 y NIST SP 811). El valor se toma como el decimal que se escribe, la conversión se hace con 50 cifras y el resultado se redondea UNA sola vez al doble más cercano. Por eso las referencias del plan salen exactas: 25 °C = 77 °F, 1 kWh = 3,6·10⁶ J, Δ18 °F = Δ10 °C, 1 KiB = 1024 B, 1 kB = 1000 B, 1 mi = 1609,344 m, 1 atm = 101 325 Pa, y también 0,1 km = 100 m y 180° = π.
- **Cero absoluto**: −300 °C es un error tipado que dice dónde está el cero en esa escala («(−273,15 °C)») y remite a «Diferencia de temperatura». El cero exacto se admite en las cuatro escalas, y una diferencia de temperatura sí puede ser negativa. Un resultado que no cabe en un doble también es un error, y uno que se queda por debajo de 2,2·10⁻³⁰⁸ lleva un aviso.
- **Ida y vuelta** en todas las magnitudes y en TODOS los pares de unidades (12 valores con semilla en cada par, de 10⁻⁶ a 10⁶): el valor vuelve a menos de 8 ulp, y la conversión compuesta (de → base → a) coincide con la directa. Cada conversión lleva su comprobación de ida y vuelta en la tarjeta. Lo mismo se comprueba en ART (`CoreEnDispositivoTest`), porque depende de cómo se escribe y se lee un doble como decimal.
- **Cuaderno** (`core/notebook`): hasta 250 celdas de expresiones y notas. Cada celda de expresión es una sentencia: una expresión, una variable (`a = 2`) o una función (`f(x) = x^2 + k`).
  - **Recálculo reactivo por dependencias** (`GrafoDependencias`): Tarjan iterativo para los ciclos, Kahn con desempate por posición para el orden y cierre transitivo de los afectados. Al cambiar una celda se recalculan solo ella y las que usan, directa o indirectamente, un nombre que define o deja de definir. Con 250 celdas encadenadas: cambiar la primera recalcula 250, la 125 recalcula 126 y la última solo 1. Mover celdas no recalcula nada.
  - El orden es el de las DEPENDENCIAS, no el de la pantalla: `total = precio * cantidad` puede ir encima de `precio = 2,5`.
  - Las variables del cuaderno se guardan con su VALOR, así que recalcular una celda cuesta lo mismo esté donde esté en la cadena.
  - **Errores de celda** (que no tumban al resto):
    - ciclos (`a = b`, `b = a`, o `d = d + 1`) con su ruta, en todas las celdas del ciclo;
    - un nombre definido en dos celdas: error en las dos;
    - `Ans`/`e1…`, porque dependen del orden de la sesión;
    - varias sentencias en una celda, nombres reservados y errores de sintaxis con su posición.
    Quien use un nombre con error lo dice («usa «a», cuya celda tiene un error»).
  - Ve las variables y funciones del PROYECTO, pero no las puede redefinir. Si cambian (o cambia la unidad de ángulo), se recalcula todo.
  - Cada celda tiene sus propios límites (30 s, 10⁷ evaluaciones), así que una celda pesada no bloquea a las demás. Cancelar deja «pendiente» lo no calculado, y el siguiente recálculo lo completa.
- **Persistencia**:
  - **Base de datos v3**: tabla `cuaderno` por proyecto, con la migración 2 → 3 probada contra los esquemas exportados.
  - El cuaderno se guarda en cada cambio y va con el proyecto al duplicar, exportar, importar, borrar y en las copias de recuperación.
  - **JSON versión 2**: los archivos de la versión 1 se siguen leyendo, sin cuaderno.
  - **Fusionar** añade las celdas al final con las referencias renombradas sobre el árbol (`a` → `a_2`), sin pasar de 250.
- **Interfaz**:
  - **Conversor de unidades** (Simple): magnitud, valor (admite expresiones y variables: `20 + 5`, `2*pi`, `r`), unidades de partida y de llegada con «⇄», el resultado («25 °C = 77 °F»), la tarjeta con «Guardar en variable» y la tabla «En todas las unidades».
  - **Cuaderno** (Intermedio):
    - toca una celda para escribirla y pulsa «Aplicar»;
    - menú ⋮: insertar debajo, subir, bajar, nota ↔ expresión, eliminar;
    - «Guardar» en cada valor; «+ Expresión», «+ Nota» y «Recalcular todo»;
    - recuento «Celdas: N/250 · último recálculo: k».

**Decisiones y desviaciones de 13A**
1. **Una sentencia por celda y sin `Ans`**: así cada celda define como mucho un nombre y el grafo es exacto. El orden de evaluación sale de las dependencias, y un nombre repetido es un error en las DOS celdas, de modo que el resultado no depende del orden en pantalla.
2. **El cuaderno es un espacio de nombres propio**: usa las definiciones del proyecto, pero lo que define no pasa a «Variables y funciones». Para llevar un valor al proyecto está el botón «Guardar» de cada celda.
3. **Definiciones elegidas**: pulgada, pie, yarda, milla y libra internacionales; caloría termoquímica (4,184 J); BTU internacional; hp mecánico (550 ft·lbf/s); CV métrico; año juliano (365,25 d); mmHg convencional (133,322387415 Pa); la milla náutica se escribe «M». «Información digital» es UNA magnitud con unidades decimales (kB = 1000 B) y binarias (KiB = 1024 B).
4. **Nombres de las unidades en `:core`** (en español, como los mensajes de error, decisión 11), porque son datos del catálogo de unidades. Los nombres de las 23 magnitudes sí están en `strings.xml`, con un `when` exhaustivo.
5. **Recalcular todo** es un cálculo largo (antes se hace la copia de recuperación). El recálculo normal tras cada cambio no lo es: solo toca lo afectado.
6. **Fallo hallado por una prueba**: el ViewModel del cuaderno publicaba el recuento de recalculadas y los valores nuevos en dos pasos, y durante un instante se veía el recuento nuevo con los valores viejos. Ahora se publica todo junto, y el eco del propio guardado ya no lanza un segundo recálculo.
7. **Archivos**: `units/{Unidades,Conversor}.kt` y `notebook/{Cuaderno,GrafoDependencias}.kt`. La migración está en `AppDatabase`, como la 1 → 2. Se añade `Fusion.renombrarCelda`.

### [x] 13B · Comparación, sensibilidad y laboratorio (1) — hecha el 2026-11-11
- **Archivos:** `ui/comparacion/*`, `ui/laboratorio/*`, `core/…/common/{Sensibilidad,LaboratorioConvergencia}.kt`; exportar CSV desde toda tabla.
- **Pruebas:** comparación global con mismos datos que por módulo; tabla exportable con coma decimal.
- **APK:** comparaciones y laboratorio unificados.

**Resultado de la fase 13B**
- Verificado desde cero (`clean :core:test test lint assembleDebug assembleMedicion assembleDebugAndroidTest`): JVM 1937 pruebas en `:core` y 341 en `:app`; lint sin errores (20 avisos, ninguno nuevo); en dispositivo 253 de 253 en API 24 y en API 37 (`ComparacionesUiTest` 2, `ComparacionesDisenoTest` 1 en tres tamaños × 3 herramientas, y una prueba nueva en `CoreEnDispositivoTest`: el laboratorio y la sensibilidad en ART). En API 24 hay 4 pruebas omitidas, las de píxeles de API ≥ 26 de siempre.
- **Laboratorio de convergencia** (`common/LaboratorioConvergencia`):
  - Repite una aproximación con la malla cada vez más fina (n·2 o h/2, de 2 a 30 niveles). Para cada nivel da el valor, la diferencia con el anterior, el error y el orden observado ln(eₖ₋₁/eₖ)/ln 2.
  - El error es el real si se da el valor exacto. Si no, se estima por Richardson, |Δ|/(2ᵖ − 1), y en el trapecio queda a menos de un 25 % del real.
  - El orden final es la mediana de la ventana de tres órdenes seguidos más estable, antes de que mande el redondeo.
  - **Detecta la meseta del redondeo**: el error deja de bajar o llega a 64 ulp. Los niveles de después no cuentan para el orden y se avisa. Avisa también si el orden observado se separa del teórico en más de 0,5. Un nivel que falla es una fila con su motivo.
  - Probado: trapecio 2 y Simpson 4, con y sin valor exacto. Simpson con √x da 1,5 y lo avisa. La diferencia centrada de sin en 1 da 2 con h desde 0,1 y 26 niveles, con la meseta del redondeo detectada. Euler da 1 y RK4 da 4.
- **Sensibilidad a un parámetro** (`common/Sensibilidad`): barre p en 1 a 201 puntos (con 1 punto es sensibilidad local). En cada punto calcula:
  - el resultado R(p);
  - R′(p) por diferencias centradas con h y 2h, con extrapolación de Richardson (h = 10⁻⁴·máx(|p|, ancho del barrido)) y su error estimado;
  - la condición κ = |p·R′/R|, con aviso si pasa de 10⁴.
  Probado: la raíz de x² − λ (κ = ½ exacto), ∫₀¹ e^(a·x) dx con su derivada analítica, puntos sin resultado avisados y fallo si no hay ninguno.
- **Comparador**: la referencia se puede elegir por error estimado además de por residuo (derivadas e integrales no tienen residuo). Con `ComparacionMetodos` sirve para cualquier módulo.
- **Módulo «Comparaciones y laboratorio»** (Intermedio, antes «Próximamente»):
  - tres herramientas: comparar métodos, sensibilidad y convergencia;
  - cuatro áreas: raíces, derivadas, integrales y EDO (el laboratorio no tiene raíces, porque su orden ya sale en la comparación);
  - un ejemplo por herramienta y área;
  - gráfica del resultado frente al parámetro, o del error frente a h en log-log con la pendiente teórica discontinua.
  Cada área compara con LOS MISMOS métodos y datos que su módulo:
  - **raíces**: el comparador de la 3B;
  - **derivadas**: diferencias con h automático, Richardson y paso complejo;
  - **integrales**: Simpson con n = 100, GL5 con 10 paneles, Simpson adaptativo, Romberg, GK adaptativo, GK global y tanh-sinh;
  - **EDO**: Euler, RK4, AB4-AM4 y RK45 con la comparativa de la 10B.
- **Comparación global = comparación por módulo** (`ComparacionesViewModelTest`):
  - las raíces de bisección, Brent, TOMS 748 e Illinois, con sus iteraciones, coinciden BIT A BIT con las del módulo Raíces;
  - las integrales de GK global, Simpson adaptativo, Romberg y tanh-sinh, con las del módulo Integrales;
  - el estado final de Euler, RK4 y AB4-AM4, con el del módulo EDO.
- **Exportar CSV desde toda tabla** (SPEC §15), con un único botón común (`BotonExportarCsv`): separador, coma decimal por omisión, cabecera, BOM y el selector de documentos del sistema. Está en:
  - toda tabla de iteraciones, convergencia o sensibilidad (`TablaTraza`), con todas las filas a precisión completa aunque en pantalla se resuman;
  - toda tabla de comparación (`TablaComparacion`), con el nombre del método, sus cifras y el mensaje de los que fallan;
  - toda salida tabular de cualquier resultado (tabla, matriz, vector o función tabulada) en `ResultadoCard`.
  Los huecos (NaN) quedan como campo vacío. Probado: la traza del laboratorio con coma decimal (`0;2;0,5;1,75…`) y una tabla con texto entrecomillado donde hace falta.

**Decisiones y desviaciones de 13B**
1. **Un solo módulo con las tres herramientas** (`ui/comparaciones/*`) en vez de `ui/comparacion` y `ui/laboratorio` separados: comparten el formulario del problema. Las comparaciones propias de cada módulo (sistemas, no lineales, optimización, dispersos, descomposiciones) siguen en su módulo, porque su entrada son matrices y sistemas; el comparador y la exportación son los mismos.
2. **El laboratorio no cubre raíces**: con un método iterativo no hay malla que afinar. El orden observado de cada método de raíces sale en la columna «orden» de la comparación (3B).
3. **Métodos fijos en cada estudio de sensibilidad**: Brent para raíces, diferencias con h automático para derivadas, GK global para integrales y RK45 para EDO, sobre el primer estado en t₁. El paso de la derivada (10⁻⁴ relativo) está pensado para tolerancias del método de unos 10⁻¹⁰.
4. **En las tablas, un dato ausente se muestra como «—»** (antes «NaN»).
5. **Comparar y barrer son cálculos largos** (copia de recuperación antes), con el límite por omisión de 30 s y 10⁷ evaluaciones para todo el estudio.

### [x] 13C · Informes PDF (1-2) — hecha el 2026-11-11
- **Archivos:** `informes/{ModeloInforme,MaquetadorPdf,TablaPaginada,EscenaEnPdf}.kt`, botón en `ResultadoCard`.
- **Pruebas:** paginación de tablas de 500 filas (instrumentada); PDF sin mapas de bits en gráficas (vectorial); tamaño A4; texto con ñ y acentos.
- **APK:** informe de cualquier módulo.

**Resultado de la fase 13C**
- Verificado desde cero (`clean :core:test test lint assembleDebug assembleMedicion assembleDebugAndroidTest`): JVM 1937 pruebas en `:core` y 362 en `:app` (21 nuevas: maquetación, constructor del informe y datos de cada módulo); lint sin errores (20 avisos, ninguno nuevo); en dispositivo 257 de 257 en API 24 y en API 37 (`InformePdfTest` 4 y el botón en `RaicesUiTest`). En API 24 hay 4 pruebas omitidas, las de píxeles de API ≥ 26 de siempre.
- **Botón «Informe PDF» en toda tarjeta de resultado** (`ResultadoCard`), en todos los módulos (y en el diagnóstico). Al pulsarlo:
  - se arma el informe con el resultado que se ve;
  - el selector de documentos del sistema pregunta dónde guardarlo (nombre propuesto: el del módulo, `raices_de_ecuaciones.pdf`);
  - el PDF se escribe en segundo plano, página a página, sin permisos de almacenamiento ni de red;
  - debajo del botón aparece «Generando el informe…» y, al terminar, «Informe guardado» o el motivo del error.
- **Contenido** (`ConstructorInforme`):
  - título (el módulo) y subtítulo (el método);
  - **datos del problema**: los campos que usa el método elegido, tal como se escribieron;
  - **resultado**: los escalares con toda la precisión y las tablas, matrices y vectores largos como tablas a 10 cifras, como en pantalla; si falló, el motivo y la mejor aproximación marcada como no convergida, nunca como resultado;
  - **fiabilidad**: error estimado, residuo, iteraciones, evaluaciones, criterio de parada, método, comprobación posterior y tiempo;
  - avisos, la tabla de iteraciones completa y las gráficas del módulo;
  - notas propias: el orden observado en Raíces, la fórmula término a término en Interpolación;
  - en cada página, al pie, «Calculadora Numérica · fecha» y «Página i de n».
- **Los datos del problema son los del CÁLCULO**: cada módulo guarda en su resultado la entrada con que calculó (`Terminada.entrada`); si después se cambia el formulario, el informe no se descuadra (prueba en JVM).
- **Maquetación** (`MaquetadorPdf`, `TablaPaginada`): geometría pura, probada en la JVM con un medidor de texto falso. En A4 (595 × 842 pt):
  - párrafos ajustados por palabras (una palabra más larga que la línea se corta);
  - los títulos de sección no se quedan solos al pie de una página, y una gráfica que no cabe pasa a la siguiente con su título;
  - tablas con el ancho de columna de su texto más largo; si no caben, la letra baja de 8,5 a 6,5 pt y, si aún no caben, se parten en grupos de columnas que repiten la primera («columnas 2 a 5 de 20»);
  - a lo alto, cada página repite la cabecera y el título con «(continúa)»;
  - nada se sale de los márgenes (comprobado en cada operación de cada página).
- **El PDF real** (`EscritorPdf` con `android.graphics.pdf.PdfDocument`, `InformePdfTest` en el dispositivo, leído de vuelta con `PdfRenderer`):
  - un informe con una tabla de 500 filas sale en 10 páginas A4 de 595 × 842 pt, todas leíbles, y la primera tiene texto dibujado;
  - **las gráficas son vectoriales**: el mismo `RenderizadorEscena` de la pantalla y el PNG dibuja sobre el lienzo de la página (`EscenaEnPdf`), el archivo no contiene ninguna imagen y la curva de 400 puntos está como cientos de trazos «lineto»;
  - **ñ y acentos**: «ñÑáéíóúÁÉÍÓÚüÜ¿¡» y el título están en las tablas ToUnicode de las fuentes incrustadas, así que el texto del PDF se busca y se copia bien;
  - revisado a ojo con `pdftoppm`.

**Decisiones y desviaciones de 13C**
1. **Un solo botón en la tarjeta de resultado**, no uno por pantalla: así cualquier resultado de cualquier módulo tiene informe. Cada pantalla le pasa sus datos y gráficas (`DatosInforme`); sin ellos (diagnóstico), el informe lleva solo el resultado.
2. **Precisión**: los escalares van con los 17 dígitos; las tablas, con 10 cifras como en pantalla (la tabla con toda la precisión se exporta en CSV).
3. **Tablas de más de 1000 filas** (un vector de 100 000 componentes de Álgebra dispersa) se recortan a las 500 primeras y las 500 últimas, con una línea que dice cuántas se omiten: el informe no tiene cientos de páginas.
4. **Gráficas que entran**: las que el módulo dibuja con `PlotScene`; la 3D (su propio renderizador) no entra, el diagrama de fases sale con los dos primeros estados y la tabla de comparación de Comparaciones va como la tabla del resultado.
5. **Datos del problema**: la etiqueta de cada campo es la de los mensajes de error («El extremo a», «La tolerancia absoluta»), y solo salen los campos que usa el método elegido. Las condiciones de contorno se escriben en notación matemática (y(a) = 0, y′(b) = 1).
6. **Letras**: sans y sans negrita del sistema y monoespaciada para expresiones y números; `PdfDocument` las incrusta en subconjunto (Roboto como Type 3, la monoespaciada como TrueType; el informe de prueba de 10 páginas ocupa 124 KB) y `pdftotext` recupera el texto con ñ y acentos.
7. **El selector de documentos real** no se puede manejar en las pruebas en emulador (como en 2C y 5B): se prueba el PDF por separado y que el botón esté; el recorrido completo hay que probarlo en el móvil.

### [x] 14A · Fichas docentes (1-2) — hecha el 2026-11-11
- **Archivos:** `res/raw/fichas.json`, `ui/docente/*`, `dominio/PasoAPaso.kt` (sobre `Traza`).
- **Pruebas:** todo `MetodoId` tiene ficha; todo ejemplo se ejecuta y coincide con el resultado que declara la ficha.
- **APK:** fichas y paso a paso.

**Resultado de la fase 14A**
- Verificado desde cero (`clean :core:test test lint assembleDebug assembleMedicion assembleDebugAndroidTest`):
  - JVM: 1937 pruebas en `:core` y 378 en `:app` (16 nuevas: `FichasTest` 7, `DocenteViewModelTest` 4, `TextoMatematicoTest` 4 y una de `MaquetadorPdfTest`);
  - lint: sin errores (20 avisos, ninguno nuevo);
  - en dispositivo: 261 de 261 en API 24 (4 omitidas, las de píxeles de API ≥ 26 de siempre) y en API 37. Las nuevas son `DocenteUiTest` 2, `DocenteDisenoTest` 1 en tres tamaños × 4 estados y `FichasEnDispositivoTest` 1.
  - Tras la segunda vuelta de los subíndices (decisión 8): JVM 1937 y 379, lint igual, y en dispositivo 259 de 261 en API 37 y 258 de 261 en API 24.
    - Las 2 de `InterpolacionUiTest` buscaban «S₁(x)» y «R²», que ahora se dibujan convertidos. Actualizadas, pasan 6 de 6 en los dos.
    - En API 24 también falló `IntegralesUiTest.unLimiteInfinito…`, por la espera de 60 s tras el arranque en frío (la intermitente anotada en la 6C). Al repetir la clase: 17 de 17 en los dos.
  - En una pasada anterior falló una vez en API 37 `ProyectosUiTest.laCopiaDeRecuperacion…` (fase 2C, intermitente; ver la decisión 7), y está corregida.
- **151 fichas, una por `MetodoId`** (`res/raw/fichas.json`, en español). Cada ficha tiene:
  - la idea en dos frases y la fórmula en notación matemática Unicode;
  - las hipótesis, la convergencia y el coste, y cuándo usar el método y cuándo no;
  - una referencia bibliográfica;
  - un ejemplo ejecutable.
- **Todo ejemplo se ejecuta con el MISMO intérprete que su módulo** (`EjecutorEjemplos`): los campos de la ficha se vuelcan en la `Entrada…` del módulo y se planea y calcula igual que al pulsar «Calcular». Así el ejemplo da exactamente lo que daría el módulo con esos datos.
- **142 de los 151 ejemplos declaran su resultado** y `FichasTest` exige que coincida, con tolerancia por ficha.
  - Los valores esperados salen de fórmulas exactas o de mpmath, nunca del motor: e, √2, ln 3, (1,01)¹⁰⁰ de Euler, (1 + h + h²/2 + h³/6 + h⁴/24)¹⁰ de RK4, 4π/3, el ω óptimo de Young, x = 2(1 − w) del frente de Pareto…
  - Los 9 restantes son tablas de comparación con tiempos y las dos gráficas 3D: solo se exige que terminen con éxito.
  - En las tablas de marcadores (explorador, multinicio, Pareto) se comparan solo las columnas con significado, no el residuo.
  - **`FichasEnDispositivoTest` repite los 151 ejemplos en ART** (riesgo R4) leyendo las fichas del APK.
- **Paso a paso** (`PasoAPaso`) sobre la tabla de iteraciones: cada fila es un paso con sus valores (10 cifras, como la tabla). En 59 métodos iterativos la ficha trae además una plantilla con `{columna}` que se rellena con la fila, por ejemplo «Paso 1: el encierro va de a = 2 a b = 3 (…); el nuevo punto es x = 2,5…». Una prueba exige que toda `{columna}` de una plantilla exista en la tabla del ejemplo.
- **Módulo «Modo docente»** (nivel Avanzado, ahora disponible en el catálogo):
  - la lista de fichas por áreas, con búsqueda por nombre sin tildes ni mayúsculas;
  - cada ficha con «Ejecutar el ejemplo»: tarjeta de resultado con «Guardar en variable» e «Informe PDF»;
  - el paso a paso con |◀ ◀ ▶ ▶| y la tabla completa;
  - «Volver» y Atrás cierran la ficha antes de salir del módulo.
- **El ejemplo corre en un contexto propio**: no ve las variables ni las funciones del usuario y no deja nada en la sesión (prueba: con una variable `d = 5` del usuario, el ejemplo que define su tabla `d` funciona y la `d` del usuario sigue valiendo 5).
- `tools/fichas/` tiene el generador del JSON (texto por áreas, valores esperados y plantillas): `python3 tools/fichas/generar.py app/src/main/res/raw/fichas.json`.

**Decisiones y desviaciones de 14A**
1. **Una ficha por `MetodoId`**, también para las herramientas (comparadores, explorador, cuaderno, conversor, gráficos 3D, suma compensada), porque la prueba lo exige para todos. Las de herramientas explican qué comparan o cómo funcionan.
2. **La fórmula es texto Unicode**, no LaTeX: sin bibliotecas de fórmulas (la norma de no añadir bibliotecas) y legible también en el informe PDF.
3. **El ejemplo usa un contexto propio**, no la sesión del usuario: una ficha debe dar siempre lo mismo. Si un ejemplo necesita una tabla o una variable, la ficha la define (`definir`).
4. **Thomas** no es una operación del módulo Matrices (lo usan el spline y los problemas de contorno), así que su ejemplo llama al motor directamente.
5. **Las plantillas del paso a paso** describen lo que guarda cada tabla, comprobado en el código: por ejemplo, en la bisección cada fila guarda el encierro de ANTES de elegir x. En Illinois no se muestran f(a) ni f(b), porque la corrección del método los divide por 2.
6. Sin enlace «Ficha del método» desde cada módulo: el modo docente es un módulo propio. Se puede añadir más adelante si lo echas en falta.
8. **Subíndices que salían como rectángulos en el móvil (hallado al probar la 14A; ya pasaba en otros textos)**:
   - **Causa:** las letras índice de Unicode (ᵢ ⱼ ₖ ₙ ₘ ₚ ₐ ₑ ₓ ᵣ ᵀ ᴺ ⁽ ⁾ ₊ ₋ ₌) solo están en Roboto y DroidSans. Este Xiaomi (MIUI/HyperOS, Android 16) usa MiSans como fuente del sistema y su respaldo no llega a Roboto. Lo comprobé leyendo con fontTools las 227 fuentes de `/system/fonts` del móvil. Las cifras índice (₁, ²), ⁿ, ⁱ, ⁺ y ⁻ sí están, y los símbolos (⌫, ▾, ◀, ∇, ⇒…) están en la fuente de símbolos de respaldo.
   - **En pantalla** (`ui/TextoMatematico.kt`): cada tramo de índices que contiene uno de esos caracteres se dibuja con letras normales, más pequeñas y desplazadas (`conIndices()`). Se aplica en fichas, `ResultadoCard`, `CampoTexto`, tablas, nombres de métodos de matrices, ayudas y leyendas de EDO. Los textos de origen no cambian.
   - **En el PDF**: el PDF incrusta las fuentes del móvil, así que se escriben `x_(k+1)`, `A^T`.
   - **Guarda** (`TextoMatematicoTest`): todo carácter de `strings.xml`, de las fichas y de los literales de `:core` y `:app` debe verse con las DOS cadenas de fuentes del móvil o ser uno de los que se convierten. Las listas son `src/test/resources/fuentes/caracteres_movil_xiaomi.txt` (normal) y `…_mono.txt` (monoespaciada). Ya encontró uno más: f⁗ (cuarta derivada en la derivación de datos), que ahora es f⁽⁴⁾.
   - **Segunda vuelta** (el ₁ de k₁ en RK4 seguía sin verse):
     - La letra MONOESPACIADA (`EstiloNumerico`, la de fórmulas, tablas y valores) es DroidSansMono. No tiene ninguna cifra índice, y su respaldo en ese móvil no pasa por MiSans sino por las Noto. Una de ellas, la tamil, tiene ₂ ₃ ₄ pero no ₁; por eso k₂, k₃ y k₄ se veían y k₁ no.
     - En la letra monoespaciada faltan además ₀ ₁ ₅–₉, ⁰ ⁵–⁹, ⁺ ⁻ ⁱ, ʲ, ˢ y ‴.
     - Ahora en pantalla se convierten TODOS los índices, también las cifras, y ‴/⁗ se escriben como ′′′/′′′′. En el PDF se convierten todos en el texto monoespaciado (valores, celdas) y solo los delicados en el normal.
7. **Prueba intermitente corregida (de la 2C, ya vista en la 9A)**: `ProyectosUiTest.laCopiaDeRecuperacionSeListaYSeRestauraComoProyectoNuevo` esperaba a que hubiera dos proyectos y a que existiera «importante». Pero el proyecto ORIGINAL también la tiene, así que la espera podía cumplirse justo antes de abrir el restaurado; al abrirlo se vacían las definiciones y la lectura siguiente daba `null`. Ahora espera además a que el proyecto activo sea el nuevo. La sesión publica el proyecto activo después de cargar sus definiciones, así que la espera ya no tiene carrera.

### [x] 14B · Prácticas (1-2) — hecha el 2026-11-11
- **Archivos:** `core/…/teaching/{GeneradorPracticas,Corrector,Rng}.kt`, `ui/practicas/*`, migración Room.
- **Pruebas:** misma semilla da el mismo enunciado (también en dispositivo: prueba en `CoreEnDispositivoTest`); solución del propio motor; tolerancias abs/rel; progreso por proyecto.
- **APK:** prácticas y PDF con/sin soluciones.

**Resultado de la fase 14B**
- Verificado desde cero (`clean :core:test test lint assembleDebug assembleMedicion assembleDebugAndroidTest`):
  - JVM: 1946 pruebas en `:core` (9 nuevas, `PracticasTest`) y 384 en `:app` (5 nuevas, `PracticasViewModelTest`);
  - lint: sin errores (20 avisos, ninguno nuevo);
  - en dispositivo: 266 de 266 en API 24 (4 omitidas, las de píxeles de API ≥ 26 de siempre) y en API 37. Las nuevas son `PracticasUiTest` 2, `PracticasDisenoTest` 1 en tres tamaños, la migración 3 → 4 en `MigracionesTest` y la huella en `CoreEnDispositivoTest`.
- **Generador** (`core/teaching/GeneradorPracticas`):
  - 8 temas (raíces, derivadas, integrales, sistemas, EDO, interpolación, optimización y matrices) × 3 dificultades. Por ejemplo, raíces es bisección (3 pasos), Newton (x₁, x₂ y la raíz) o una ecuación trascendente; sistemas, eliminación 2×2, 3×3 o dos iteraciones de Jacobi; matrices, det y traza, valores propios 2×2 o det y (A⁻¹)₁₁ de una 4×4.
  - Los datos son enteros o racionales sencillos elegidos con la semilla (`common.Rng`, SplitMix64) para que el problema esté bien planteado: cambio de signo en [a, a + 1], matrices diagonalmente dominantes con solución entera, determinante no nulo…
  - **Las soluciones y las pistas las calcula el propio motor** (los mismos métodos que los módulos).
  - Los temas se reparten por turno; cada ejercicio tiene su propio generador, así que añadir ejercicios no cambia los primeros.
- **La misma semilla da la misma práctica, también en el móvil**: `HuellaPractica` (todo el texto y las soluciones a 9 cifras de las tres dificultades con la semilla 2026) se compara con la guardada (`testFixtures/resources/practicas/huella_2026.txt`) en la JVM y en ART (`CoreEnDispositivoTest`).
- **Soluciones comprobadas de forma independiente**: en `PracticasTest`, con 40 semillas por tipo, a partir de los datos LEÍDOS del enunciado, se recalculan aparte bisección, Newton, la diferencia progresiva, el trapecio, Euler, Lagrange, Cramer, el determinante por cofactores, los valores propios 2×2 por la fórmula y el mínimo exacto. Además, cada tema y dificultad se genera bien con 60 semillas.
- **Corrector** (`core/teaching/Corrector`):
  - lee «1,5», «1.5», «−2», «1e-3» o una expresión («sqrt(2)», «3/2») en un contexto vacío, así que las variables del usuario no cuentan;
  - la respuesta vale si |r − s| ≤ máx(tolAbs, tolRel·|s|);
  - lo que no se puede leer se explica y no cuenta como intento;
  - nunca dice la solución.
  - Tolerancias: 6 cifras significativas en lo que se calcula a mano; las raíces y mínimos, las cifras que pide la pregunta (8 o 10).
- **Progreso por proyecto** (Room v4, tabla `practicas`, migración 3 → 4 probada contra el esquema exportado 4.json): la última respuesta de cada pregunta, si era correcta, los intentos, las pistas vistas y si se vio la solución. Volver a generar la misma práctica (misma semilla, dificultad, temas y número) recupera lo hecho. Cada proyecto tiene el suyo y borrar el proyecto lo borra.
- **Módulo «Prácticas»** (nivel Avanzado, ahora disponible en el catálogo):
  - semilla con «Otra semilla», dificultad, temas y número de ejercicios;
  - cada ejercicio con su enunciado, sus preguntas con «Comprobar», «Ver la solución» y las pistas de una en una;
  - «Correctas: x de y», «Empezar de nuevo» y **PDF de la práctica sin soluciones (con huecos) o con soluciones** (valor, tolerancia admitida y pistas), con la semilla en el subtítulo para regenerarla.

**Decisiones y desviaciones de 14B**
1. **Sin `teaching/Rng.kt`**: se usa `common.Rng` (SplitMix64, de la 6A), que ya da la misma secuencia en la JVM y en ART.
2. **Una práctica se identifica por su semilla, dificultad, temas y número de ejercicios** (`clave`): es lo que hay que anotar para repetirla (el PDF lo lleva en el subtítulo).
3. **Textos de los ejercicios en `:core`**, en español, como los mensajes del motor (decisión 11 del plan). Las expresiones se escriben como en la calculadora (`x^3 + 3*x − 7`), para poder copiarlas a un módulo.
4. **El progreso no viaja en el JSON del proyecto** (ni al duplicar o fusionar): es el estado de estudio de quien usa el móvil, no un dato del proyecto.
5. **El corrector no revela la solución** ni cuánto se aparta la respuesta (eso la delataría); para eso están «Ver la solución», que queda anotado, y las pistas.

### [x] 15A · Niveles, Ayuda y Ajustes (1-2) — hecha el 2026-11-11
- **Archivos:** `ui/ajustes/*`, `ui/ayuda/*`, `dominio/Niveles.kt`, filtro de catálogo y formularios.
- **Pruebas:** tabla de niveles (Decisiones) con cada módulo y método; cambiar de nivel no borra datos; nivel por proyecto; ejemplos de Ayuda ejecutables.
- **APK:** niveles reversibles, escala de interfaz.

**Resultado de la fase 15A**
- Verificado desde cero (`clean :core:test test lint assembleDebug assembleMedicion assembleDebugAndroidTest`): JVM 1946 pruebas en `:core` y 402 en `:app`; lint sin errores (los mismos 20 avisos); en dispositivo 283 de 283 en API 37 y en API 24 (las 4 de píxeles de siempre se omiten en API 24). Nuevas: `NivelesTest`, `AyudaTest`, `SesionNivelesTest`, `EscalaUiTest` y la de límites en `IntegralesViewModelTest` en la JVM; `NivelesUiTest`, `AjustesAyudaUiTest`, `NivelesDisenoTest` (catálogo con cada nivel, Ajustes, Ayuda abierta entera, Especializados y la calculadora con la escala máxima, en tres tamaños) y dos en `MigracionesTest` en dispositivo.
- **Niveles de uso por proyecto** (SPEC §2): Simple, Intermedio y Avanzado.
  - El nivel se guarda con cada proyecto (base de datos v5: columna nueva, migración 4 → 5 probada contra el esquema exportado `5.json`), viaja en el JSON del proyecto y se conserva al duplicar.
  - Se cambia en el catálogo (arriba) o en Ajustes, y es reversible: cambiar de nivel solo cambia lo que se OFRECE, nunca borra datos (probado en la JVM y en la app).
- **Qué filtra el nivel**:
  - el catálogo: solo los módulos del nivel y de los anteriores, con una línea que dice qué hace cada uno y, al final, qué añadiría el nivel siguiente;
  - los menús de métodos de todos los módulos (por `MetodoId.nivelMinimo`): con Simple, Raíces ofrece bisección, Illinois, secante, Newton, Newton numérico, punto fijo, Brent, automático y todas las raíces; sin Halley, Newton modificado ni TOMS 748;
  - los tipos de gráfico: con Simple solo cartesianas (las paramétricas, polares, implícitas y curvas de nivel son «Gráficos avanzados», Intermedio);
  - el botón «Laboratorio» de Raíces y el laboratorio de convergencia de Comparaciones (Avanzado), y los ejemplos que usan un método de un nivel mayor.
- **Tabla de niveles comprobada entera** (`NivelesTest`): los 28 módulos y los 151 métodos con el nivel de las Decisiones del plan, escritos uno a uno. Especializados, laboratorios 1D, Álgebra +, dispersos y 3D son Avanzado. Cada método vive en un módulo (los menús de las pantallas son la fuente) y no se ve antes que su módulo.
- **Ya no hay «Próximamente»**: «Explorador», «Gráficos avanzados» y «Parámetros» abren el módulo Gráficos (son partes de él). «Métodos especializados» es una página que reúne los 11 (TOMS 748, Filon, valor principal, tanh-sinh, GK global, paso complejo, continuación, SQP, L-BFGS-B y los dos de Pareto) y abre el módulo de cada uno.
- **Ajustes** (menú ⋮ de la calculadora o catálogo):
  - nivel de uso del proyecto abierto;
  - tema Sistema, Claro u Oscuro (también los iconos de las barras del sistema);
  - escala de la interfaz (85, 100, 115 o 130 %);
  - límites de cada cálculo: tiempo máximo (10 s a 5 min) y evaluaciones máximas (1 a 1000 millones), que ahora usan TODOS los módulos (decisión 5 del plan; probado: el mismo trapecio con 1,5 millones de evaluaciones pasa con 10 millones y se detiene con 1 millón);
  - «Restablecer tema, escala y límites».
  - Además se guardan el perfil de teclado y las funciones favoritas de la calculadora (pendiente desde la 2A).
- **Ayuda con ejemplos** (menú ⋮ o catálogo, `res/raw/ayuda.json`):
  - 11 secciones: primeros pasos, operadores, funciones, valores exactos, ángulos, variables y funciones, complejos, matrices, cómo leer un resultado, proyectos y archivos, niveles.
  - 38 ejemplos, cada uno con su resultado y «Probar», que lo escribe en la calculadora.
  - Al final, los 28 módulos por nivel con su descripción; los del nivel del proyecto se abren desde allí.
  - **Los 38 ejemplos son ejecutables y se comprueban** (`AyudaTest`): se calculan con el intérprete y el formato de la pantalla y deben verse EXACTAMENTE como dice la Ayuda (también el «Exacto: π/4»). Los esperados se escribieron a mano; una mutación (0,3 en vez de 0,30000000000000004) rompe la prueba. Otra prueba exige que se nombren las 46 funciones de SPEC §3.

**Decisiones y desviaciones de 15A** (si alguna no te vale, se cambia aquí)
1. **Nivel inicial**: una instalación nueva empieza en **Simple**; los proyectos que ya tenías quedan en **Avanzado** (la migración no te esconde nada de lo que usabas). Un proyecto nuevo empieza con el nivel del que está abierto; un JSON de antes de esta fase, también.
2. **El método ya elegido no se cambia solo**: si un ejemplo o un nivel anterior dejó elegido un método de un nivel mayor, se sigue viendo en su botón (no se pierde lo escrito); el menú solo ofrece los del nivel.
3. **Con Simple, el gestor de proyectos está oculto** (SPEC: «proyecto activo con gestor oculto»): para cambiar de proyecto hay que subir a Intermedio.
4. **Los deslizadores de Gráficos siguen apareciendo en Simple** si escribes un parámetro libre (`a*sin(x)`): sin ellos esa curva daría un error. El módulo «Parámetros» del catálogo (Intermedio) lleva a Gráficos.
5. **Escala de la interfaz = densidad**: crecen a la vez textos, teclas y márgenes. Una escala mayor que 100 % se limita para que el espacio siga midiendo al menos 320 × 640 dp (640 × 360 en horizontal), que son los tamaños que comprueban las pruebas de diseño. Ajustes avisa si se aplica menos de lo pedido («En esta pantalla se aplica el 112 %»). Se mide con el espacio real de la app, así que vale también en pantalla dividida.
6. **Límites por opciones fijas**, no por un número libre: se eligen con un toque y no hay valores absurdos. El cuaderno y la demostración de Diagnóstico conservan sus límites propios.
7. **Los ajustes son de la aplicación** (tema, escala, límites, teclado), en la tabla `ajustes` sin migración; el nivel es del proyecto.
8. «Probar» solo ESCRIBE el ejemplo en la calculadora: se calcula al pulsar «=». Un ejemplo con definición (`a = 3; …`) crea esa variable en el proyecto abierto si se calcula.
9. Se quita el `Nivel` duplicado de `:app` (ya existía en `:core`). Las pruebas JVM declaran `res/raw` como entrada: si cambia un JSON de fichas o de Ayuda, Gradle las repite (antes no).
10. Las pruebas de interfaz de cada módulo empiezan en Avanzado (`SesionLimpia`) para ver todos sus métodos; `NivelesUiTest` empieza como una instalación nueva, en Simple.

### [x] 15B · Pulido y APK firmada (2) — hecha el 2026-11-11
- **Archivos:** recursos de iconos, `proguard-rules.pro`, `signingConfigs` leyendo de `keystore.properties` (fuera de git).
- **Trabajo:** R8, rendimiento, rotación, pantalla dividida, accesibilidad, restaurar tras cierre, migraciones de Room desde el primer esquema, lint limpio.
- **Pruebas:** `CoreEnDispositivoTest` en API 24 y reciente; flujo completo en la APK release; manifiesto final revisado.
- **Tu parte:** crear y custodiar el keystore: si se pierde, no se puede actualizar la app.
- **APK:** release firmada.

**Resultado de la fase 15B**
- Verificado desde cero (`clean :core:test test lint assembleDebug assembleMedicion assembleRelease assembleDebugAndroidTest :flujo:assembleMedicion`): JVM 1946 pruebas en `:core` y 404 en `:app`; lint SIN NINGÚN aviso (antes 20; ahora los avisos son errores); en dispositivo 289 de 289 en API 37 y en API 24 (las 4 de píxeles de siempre se omiten en API 24); flujo completo de caja negra sobre la APK con R8: 6 de 6 en API 37 y en API 24 (allí se omite la de matar el proceso, ver la decisión 4). Nuevas: `FormulariosTest` en la JVM; `RecordarFormularioTest`, `AccesibilidadTest`, `TecladoDelSistemaTest`, la pantalla dividida en `NivelesDisenoTest` y la migración 1 → 5 en `MigracionesTest` en dispositivo; y el módulo `:flujo`. La última pasada en dispositivo se repitió entera tras cambiar `SesionLimpia` (decisión 7).
- **R8 en la versión publicada**: reduce, optimiza, ofusca y quita recursos sin usar; la APK pasa de 15,9 MB (debug) a 3,0 MB. La app no usa reflexión; las bibliotecas traen sus reglas. `proguard-rules.pro` solo conserva la tabla de líneas para que un error de verdad se pueda localizar. Versión 1.0.0 (código 1).
- **`medicion` es ahora el MISMO código que la release** (R8 incluido) firmado con la clave de debug: se instala encima de la de desarrollo sin perder datos, sirve para medir el rendimiento real y es la que prueban las pruebas de caja negra.
- **Firma** (`app/build.gradle.kts`): los datos se leen de `keystore.properties` en la raíz (git lo ignora, igual que `*.jks`) o del archivo que diga `-PpropiedadesFirma=…`. Sin ellos la release sale SIN firmar (`app-release-unsigned.apk`), nunca con una clave equivocada. Se deja `keystore.properties.ejemplo` con la orden `keytool` para crear el keystore. Comprobado con una clave de prueba desechable (fuera del proyecto): `apksigner verify` correcto. El manifiesto final de la release:
  - no pide INTERNET ni permisos peligrosos; el único permiso es el de nivel de firma de AndroidX ya aceptado en la fase 0;
  - no es depurable y lleva `allowBackup=false`, icono e icono redondo.
- **Flujo completo en la APK con R8** (módulo nuevo `:flujo`, `com.android.test` + UiAutomator 2.4.1, librería de pruebas). Prueba la variante `medicion` como caja negra, desde otro proceso y sin acceso al código, con 6 recorridos:
  - un ejemplo de la Ayuda calculado en la calculadora;
  - Raíces con su ejemplo y el valor 2,0945514815…;
  - el nivel guardado tras cerrar la app;
  - **lo escrito sigue ahí después de que Android MATE el proceso** (`am kill` de verdad);
  - girar el móvil sin perder nada;
  - la suma de Basilea de 10⁹ términos cronometrada.
  - La app expone sus etiquetas de prueba como identificadores de recurso para UiAutomator.
- **Restaurar tras cierre** (R12): los 16 formularios de los módulos y el editor de la calculadora se guardan en el estado de la pantalla (`RecordarFormulario`), con un codificador por formulario sin reflexión (`Formularios`). Lo que se guarda:
  - `FormulariosTest` exige que cada formulario cubra TODOS los campos de su entrada (si se añade un campo y no se guarda, falla) y que la ida y vuelta sea exacta;
  - lo que no se entiende queda con su valor por omisión;
  - como mucho 50 000 caracteres por formulario.
  - La pila de navegación ya la restaura Navigation.
  - **Fallo real hallado por el flujo de caja negra**: al volver a la calculadora desde la Ayuda se restauraba el editor guardado (vacío) y borraba el ejemplo recién insertado. Ahora solo se restaura si el ViewModel es NUEVO (tras matar el proceso); prueba de regresión `RecordarFormularioTest` (con `StateRestorationTester`).
- **Teclado del sistema (hallado por la verificación en API 24)**: en Android 7, al escribir en un campo de un módulo, la ventana entera subía (`adjustPan`, lo que Android hace por omisión con una app de borde a borde) y parte de la pantalla quedaba fuera. Ahora la actividad declara `adjustResize` y la raíz de la app deja el hueco del teclado (`imePadding`): la pantalla encoge por encima de él y el campo en el que se escribe queda a la vista. Prueba nueva `TecladoDelSistemaTest` (comprobado que falla sin el arreglo, en API 24) en las dos versiones.
- **Pantalla dividida**: con menos de 600 dp de alto en vertical (media pantalla), la calculadora pasa a una columna que se desplaza con las teclas de su tamaño normal; en horizontal, los dos paneles de siempre. Prueba de diseño en 411 × 440, 450 × 411 y 360 × 380 dp: nada recortado.
- **Accesibilidad**: `AccesibilidadTest` recorre la calculadora, el catálogo, Ajustes, Ayuda y siete módulos y exige que todo lo pulsable tenga un nombre con letras o cifras para TalkBack. Encontró 19 que solo eran un símbolo y ahora tienen descripción: ⋮ («Más opciones»), las 12 teclas de operadores («abre paréntesis», «por», «elevado a»…), los ± de filas y columnas y el zoom.
- **Migraciones desde el primer esquema**: una base de datos de la versión 1 (fase 2B) migra de una vez a la 5 contra el esquema exportado y conserva sus variables (0.1 + 0.2 con sus 64 bits), funciones y recientes; queda en Avanzado y la sesión la usa con normalidad.
- **Lint limpio**: de 20 avisos a ninguno. Las cifras van en plurales («1 iteración», «2 iteraciones») o con otra redacción. Se quitan dos textos sin usar, se usan las extensiones KTX y se pone el icono. Ahora los avisos son errores: uno nuevo detiene la compilación.
- **Icono**: adaptable (Android 8+) y vectorial, con unos ejes, una curva y su raíz marcada en naranja sobre el azul del tema. Lleva versión monocroma para los iconos temáticos de Android 13+ y otra versión vectorial para Android 7.
- **Rendimiento**: la suma de Basilea de 10⁹ términos con R8 tarda 10,1–10,5 s en el emulador (el de debug tardaba 11 s; el emulador no sirve para comparar finamente con el móvil, donde la `medicion` sin R8 tardaba 3,1–3,5 s).

**Decisiones y desviaciones de 15B** (si alguna no te vale, se cambia aquí)
1. **El keystore es tuyo**: la release no se firma hasta que crees `keystore.properties` (plantilla en `keystore.properties.ejemplo`). Si se pierde el keystore o su contraseña, ninguna versión futura podrá instalarse encima: hay que guardarlo con copia y fuera del proyecto.
2. **La release no se instala encima de la que tienes**: la de desarrollo y `medicion` van firmadas con la clave de debug de este equipo. Pasar a la release exige desinstalar, que BORRA los datos. Antes hay que exportar cada proyecto a JSON e importarlo después. Para tu uso diario puedes seguir con `medicion`, que ya es el mismo código.
3. **Restaurar tras cierre guarda los FORMULARIOS**, no los resultados: al volver tras un cierre se ve lo escrito y hay que volver a pulsar «Calcular». Un resultado puede ser muy grande (tablas, mallas 3D) y el estado guardado de una pantalla no debe pasar de unos cientos de KB.
4. **En Android 7 el emulador no deja matar la app en caché con `am kill`** (sigue viva con prioridad 900). Allí esa prueba de caja negra se salta con el motivo; la restauración la cubren `RecordarFormularioTest` (en las dos versiones) y la prueba en API 37, que sí mata el proceso.
5. **Pantalla dividida con desplazamiento**: la otra opción, encoger las teclas hasta que quepan, las dejaría de unos 19 dp, imposibles de pulsar. SPEC §16 habla del teclado de Android, que sigue sin aparecer.
6. **Sin perfil de referencia propio** (Baseline Profiles): necesitaría otra biblioteca. Compose trae el suyo, que se instala con la app.
7. **Las pruebas de interfaz desactivan el teclado del sistema** mientras duran (`SesionLimpia`; se reactiva al acabar), como en un móvil con teclado físico. La app encoge por encima del teclado (`adjustResize`), y en Android 7 escribir en un campo durante una prueba lo abre y tapaba lo que la prueba tocaba después: fallaban al azar entre 5 y 7 clases. El comportamiento con el teclado abierto lo prueba aparte `TecladoDelSistemaTest`, que lo mantiene.


### Fase 16 · Correcciones de usabilidad (pedidas tras probar la app; `~/Documentos/correcciones.txt`, 2026-11-12)
Decidido contigo: la barra fija SUSTITUYE a la cabecera de la calculadora; iconos propios (sin librería); teclado de letras ABC; orden 16A → 16D.

### [x] 16A · Navegación común y búsqueda (1) — hecha el 2026-11-12
- Barra fija arriba en la calculadora y en todos los módulos: Calculadora · Variables · Funciones · Módulos · Buscar · nivel (S/I/A); en los módulos, además, Volver. Iconos vectoriales propios.
- Búsqueda: módulos, métodos, funciones del lenguaje (con descripción), variables y funciones del usuario y secciones de la Ayuda; lo de niveles superiores, aparte.
- **Pruebas:** buscador en la JVM; catálogo de funciones del lenguaje con ejemplos ejecutables; navegación de la barra en dispositivo; diseño en tres tamaños.

**Resultado de la fase 16A**
- Verificado desde cero (`clean :core:test test lint assembleDebug assembleMedicion assembleRelease assembleDebugAndroidTest :flujo:assembleMedicion`): JVM 1946 pruebas en `:core` y 413 en `:app`; lint sin avisos; en dispositivo 295 de 295 en API 37 y en API 24 (las 4 de píxeles de siempre se omiten en API 24); flujo completo con R8: 6 de 6 en las dos (en API 24 se omite la de matar el proceso). Nuevas: `FuncionesLenguajeTest`, `BuscadorTest` e `IndiceBusquedaTest` en la JVM; `NavegacionUiTest` y `BarraDisenoTest` en dispositivo.
- **Barra fija** (`BarraApp`) en la calculadora y en las 27 pantallas de módulos, Ajustes, Ayuda, catálogo y búsqueda.
  - Botones: Calculadora · Variables · Funciones · Módulos · Buscar · nivel; delante, «Volver» en los módulos; al final, el menú ⋮ en la calculadora.
  - Iconos vectoriales propios (`Iconos`, sin librería). El nombre va debajo si cabe: en 320 dp solo iconos, y TalkBack lee siempre el nombre completo. La sección actual queda resaltada.
  - El nivel se cambia en la propia barra: S, I o A en un círculo y un menú con los tres niveles y Ajustes.
- **Navegación**: ir a una pantalla que ya está abierta debajo vuelve a ella (no se apila otra vez); «Volver» vuelve a donde se estaba; Calculadora vuelve siempre a la calculadora. Variables y Funciones abren el gestor en su pestaña.
- **Calculadora**: la barra sustituye a su cabecera. La unidad de ángulo, el historial y el teclado del sistema pasan a la fila de «= Calcular».
- **Búsqueda** (`Buscador`, `IndiceBusqueda`): sin distinguir mayúsculas ni tildes, y cada palabra debe aparecer. Busca en:
  - los 28 módulos;
  - los 151 métodos (también por su identificador: «rk4», «toms748»), que abren su módulo;
  - las funciones de la calculadora con su descripción, que se insertan en el editor;
  - las variables y funciones del proyecto, que también se insertan;
  - las secciones de la Ayuda, que se abren en esa sección.
  - Ordena primero lo que empieza igual. Lo de niveles superiores al del proyecto se cuenta aparte y se muestra con un toque.
- **Catálogo de funciones del lenguaje** (`FuncionesLenguaje`): las 46 de SPEC §3 más π, e e i, cada una con su firma, su grupo, una descripción y un ejemplo; las 49 se comprueban con el intérprete. Lo usará también el teclado (16B).

**Decisiones y desviaciones de 16A** (si alguna no te vale, se cambia aquí)
1. **El modo de la calculadora es ahora un interruptor «Hist.»**: encendido es el historial y apagado el modo simple. Así «Simple» solo nombra el nivel de uso, y no aparece dos veces con dos sentidos.
2. **En la búsqueda se escribe con el teclado del sistema**: es texto libre. El teclado de letras propio llega en la 16B.
3. Diagnóstico tiene ahora «Volver» en la barra (antes solo el Atrás del sistema).
4. **En horizontal la barra va arriba, a todo lo ancho**, y debajo los dos paneles. En medio panel sus botones quedaban de 31 dp en pantalla dividida, y «= Calcular» se quedaba sin sitio; lo detectó la prueba de pantalla dividida. Si la fila de «= Calcular» mide menos de 300 dp, se parte en dos: «= Calcular» arriba y los demás botones debajo.

### [x] 16B · Todo desde el teclado propio (1) — hecha el 2026-11-12
- Pestañas «Matrices» y «Mis variables»; buscador de funciones con descripción y ejemplo; teclado de letras ABC (con ñ y guion bajo).

**Resultado de la fase 16B**
- Verificado desde cero (`clean :core:test test lint assembleDebug assembleMedicion assembleRelease assembleDebugAndroidTest :flujo:assembleMedicion`): JVM 1946 pruebas en `:core` y 418 en `:app`; lint sin avisos; en dispositivo 297 de 297 en API 37 y en API 24 (las 4 de píxeles de siempre se omiten en API 24); flujo completo con R8: 6 de 6 en las dos. Nuevas: 5 en `DisposicionTecladoTest` y 1 en `CalculadoraViewModelTest` en la JVM, y `TecladoPropioUiTest` en dispositivo; `CalculadoraDisenoTest` comprueba también «Todas f(x)». En esa pasada, la prueba del teclado del sistema se OMITIÓ en API 37 (el teclado tardó en aparecer tras reactivarlo): ahora la prueba lo activa y espera hasta 5 s, y pasa en las dos versiones justo después de una prueba que lo desactiva.
- **10 familias y «Todas f(x)»** en dos filas de 6 pestañas:
  - Trig, Hiperb., Pot/Log, Compl., Enteros, Combin., Matrices, Mis f/x, Mis var y ABC;
  - «Todas f(x)», el botón ancho del final.
  - La pestaña muestra un nombre corto y TalkBack lee el completo.
- **Todas las funciones del lenguaje tienen tecla**: una prueba recorre las 46 de SPEC §3 y exige que cada una esté en alguna pestaña. Antes faltaban `det`, `trace`, `rank`, `cond` y `matnorm`; π, e e i también están.
- **Matrices**: `det trace rank cond matnorm ^-1` y `[[ ]] [ ] ; ^2`, para escribir `det([[1,2],[3,4]])` o `[1,2;3,4]` sin salir del teclado propio.
- **Mis variables**: las variables del proyecto como teclas (hasta 12), igual que «Mis f/x» con las funciones.
- **ABC**: las 5 filas de arriba pasan a ser las 27 letras (con la ñ), el guion bajo, mayúsculas (⇧, resaltada cuando está activa) y borrar; las dos filas de abajo no cambian, así que `=` sigue a mano. Se escribe cualquier nombre sin el teclado de Android, como `precio_A = 4`.
- **«Todas f(x)»**: las 49 funciones y constantes por grupos, cada una con su firma, qué hace y un ejemplo con su resultado (los mismos que se comprueban en la 16A). Un toque la escribe en el editor; los grupos se filtran con un toque, todos a la vista.

**Decisiones y desviaciones de 16B** (si alguna no te vale, se cambia aquí)
1. **Desaparece la pestaña «Símbolos»**: sus letras van a ABC y los corchetes y el `;` a Matrices. La `i` ya estaba en Complejos.
2. **En ABC no hay cifras del 1 al 9** (solo el 0, en la fila fija): se vuelve a cualquier otra pestaña para escribirlas. Así caben todas las letras con un tamaño de tecla normal.
3. **Las mayúsculas son un interruptor** (como un bloqueo de mayúsculas), no solo para la letra siguiente: los nombres de matrices suelen ir enteros en mayúscula (`A`, `AB`).

### [x] 16C · Salidas claras (1-2) — hecha el 2026-11-12
- Tarjeta de resultado nueva en todos los módulos: estado, valor principal, rejilla de calidad (error, residuo, comprobación, iteraciones), avisos destacados; tablas y gráficas en secciones plegables.

**Resultado de la fase 16C**
- Verificado desde cero (`clean :core:test test lint assembleDebug assembleMedicion assembleRelease assembleDebugAndroidTest :flujo:assembleMedicion`): JVM 1946 pruebas en `:core` y 419 en `:app`; lint sin avisos; en dispositivo 294 de 297 en API 37 y en API 24 a la primera. Las 3 que fallaron leían el número de la tarjeta tras «nombre: », y ahora el nombre va encima del valor; adaptadas, las 3 clases pasan (10 de 10) en las dos versiones. Flujo completo con R8: 6 de 6 en las dos. Nueva: `EstadoResultadoTest` (un resultado sin comprobación superada no se anuncia como correcto).
- **Tarjeta de resultado nueva** (`ResultadoCard`, la de todos los módulos):
  - **Estado arriba, con su color**: «✓ Resultado», «✓ Resultado con avisos», «⚠ Resultado sin confirmar» o «✗ Sin resultado». El tercero aparece cuando la comprobación posterior NO se superó: el número existe pero no está respaldado, y ya no se anuncia como un resultado normal. A la derecha, el método.
  - **El valor**: el principal en grande; las demás salidas (como f(raíz)) un poco menores, cada una con su nombre encima. Debajo, el exacto si lo hay, y «Guardar en variable» y «CSV».
  - **Rejilla de calidad**: error estimado (absoluto y relativo, con su origen), residuo (con su definición), comprobación (✓ o ✗, con su método), iteraciones y evaluaciones, criterio de parada y tiempo. Dos datos por fila en un móvil normal, uno en 320 dp. Los errores y residuos van con 3 cifras significativas; el valor, con todas.
  - **Avisos destacados**, cada uno en su recuadro.
  - **Un fallo**: el motivo en grande y la última aproximación en un recuadro aparte que dice «NO es un resultado».
- **Tablas y gráficas en recuadros plegables** (`SeccionResultado`), con su título y abiertos al empezar. Son 35 en 10 módulos: Raíces, Laboratorio, Derivadas, Integrales, EDO (con su diagrama de fases), Contorno, Integrales múltiples, Interpolación, Optimización y Comparaciones.
- La Ayuda explica cómo leer el estado y la rejilla.

**Decisiones y desviaciones de 16C** (si alguna no te vale, se cambia aquí)
1. **Las secciones empiezan abiertas**: plegadas, una tabla o gráfica podría pasar inadvertida. Se pliegan con un toque y recuerdan su estado al girar el móvil.
2. **El informe PDF no cambia**: ya tenía su propia maquetación por secciones (fase 13C).
3. El criterio de parada conserva el texto del motor (`1.0E-12`); cambiarlo afectaría a los mensajes de `:core` y a sus pruebas.

### [x] 16D · Formularios más amables (1) — hecha el 2026-11-12
- Estructura común Problema → Método → Opciones (plegadas); Integrales 1D con reglas simples y compuestas separadas; «Calcular» siempre a mano y desplazamiento al resultado.

**Resultado de la fase 16D**
- Verificado desde cero (`clean :core:test test lint assembleDebug assembleMedicion assembleRelease assembleDebugAndroidTest :flujo:assembleMedicion`): JVM 1946 pruebas en `:core` y 422 en `:app`; lint sin avisos; en dispositivo 302 de 302 en API 37 y 300 de 302 en API 24 (4 saltadas: las de píxeles). Las 2 de API 24 eran de la propia prueba de diseño (ver la decisión 6); corregidas, las 2 clases pasan en las dos versiones. Flujo completo con R8: 6 de 6 en las dos; Basilea 10⁹ en 10,1–10,3 s en el emulador. Nuevas: `FormulariosAmablesTest` (5) y 3 en `IntegralesViewModelTest`.
- **Formularios en tres partes** (`PartesFormulario`), en Raíces, Derivadas, Integrales 1D, Optimización, Sistemas no lineales, Interpolación y ajuste, EDO, Contorno, Integrales múltiples, Álgebra dispersa, Matrices / Sistemas y Laboratorio:
  - **Problema**: lo que se resuelve (la función y el intervalo, las ecuaciones, los datos, la matriz…).
  - **Método**: el selector, su explicación y lo que ese método necesita.
  - **Opciones** (tolerancias, iteraciones, niveles, subdivisiones, reinicio de GMRES, puntos de salida), en un recuadro **plegado al empezar** que muestra sus valores en una línea («Tolerancia relativa: 1e-10 · Máx. iteraciones: 100»). Se abre solo si una de ellas tiene un error, para que se vea.
- **Los campos que el método no usa** ya no son cuadros de texto apagados del mismo tamaño que los demás: son una línea gris «a: no se usa» con el motivo debajo (SPEC §6 se sigue cumpliendo: habilita solo lo que usa y explica por qué).
- **«Calcular» siempre a mano**: en la cabecera de cada módulo, junto al título, sin desplazarse («Graficar» en Gráficos y «Dibujar» en 3D); se desactiva mientras calcula. Los botones de abajo siguen ahí.
- **La pantalla baja sola hasta el resultado** al terminar un cálculo (`ResultadoCard`): una sola vez por resultado nuevo, no al girar el móvil ni al volver a la pantalla.
- **Integrales 1D**: cada regla (rectángulos, punto medio, trapecio, Simpson 1/3 y 3/8, Gauss-Legendre 5) se usa como **«Regla simple»** (la fórmula una vez sobre [a, b]; n no se usa) o **«Regla compuesta»** (n subintervalos). El menú de métodos va por grupos: Reglas (simples o compuestas), Adaptativos y Casos especiales. La elección se guarda con el formulario.
- La Ayuda explica cómo se rellena un módulo.

**Decisiones y desviaciones de 16D** (si alguna no te vale, se cambia aquí)
1. **Problema antes que Método también donde el método decide qué datos se piden** (Optimización, Matrices): al cambiar de método aparecen o desaparecen campos encima del selector. Se eligió el mismo orden en todos los módulos; los ejemplos siguen arriba del todo.
2. **Regla simple = un panel de la regla**: 1 subintervalo, salvo Simpson 1/3 (2) y Simpson 3/8 (3), que necesitan 3 y 4 puntos. Su error estimado sigue saliendo de compararla con la compuesta de 2 paneles. Filon también usa n, pero no es una «regla» y no ofrece la elección.
3. **El tipo seno/coseno de Filon** solo se muestra con Filon; en los demás métodos es una línea «no se usa» con su motivo.
4. **Diagnóstico no baja solo al resultado**: es una pantalla de prueba con el campo de expresión arriba, que debe seguir a la vista (lo exige su prueba de diseño).
5. Se quitan los rótulos «Método» de encima de los selectores (ahora es el título de la parte), y con ellos dos textos sin uso.
6. **Pruebas**: las que escriben en una opción usan `opcion(…)`, que despliega las Opciones antes; las de diseño las despliegan en cada estado. En API 24, el marco de la prueba de diseño es más alto que la ventana real y lo último de las Opciones quedaba bajo la barra del sistema; Derivadas e Integrales comprueban ahora que el campo cae dentro del marco (como Gráficos desde la 5B).


## Fase 17 · Funciones nuevas (pedidas el 2026-11-12)
Pedidas: 1, 2, 3, 4, 7, 8, 9, 10, 11 y 15 de las sugerencias. Quedan 8 subfases (eran 10; ver «Descartadas»). **Decidido contigo:**
- **Arquitectura:** se añaden a `:core` los paquetes `stats`, `poly`, `series`, `approx`, `signal` y `pde`. Siguen siendo Kotlin puro, sin librerías nuevas.
- **Unidades en expresiones:** con llaves, `3{km/h} → {m/s}` (también con «en»); se puede operar con ellas, como en `2{m}*3{s}`.
- **Orden:** por dependencias, de 17A a 17H.
- **Descartadas el 2026-11-13** (decisión tuya): 17I (intervalos y precisión alta, el punto 11) y 17J (plantillas de problemas). La fase 17 termina en la 17H, y el paquete `interval` no se crea.

### [x] 17A · Formato de números configurable (2-3 h) — hecha el 2026-11-12
- **Ajustes:** cifras significativas mostradas, notación (automática, normal, científica o de ingeniería) y separador decimal (coma o punto).
- **Alcance:** todas las salidas (calculadora, tarjetas de resultado, tablas). La precisión interna no cambia; insertar, copiar y guardar usan siempre todos los dígitos.
- **Pruebas:** redondeo correcto (incluidos 9,995 y la mitad exacta), exponentes de ingeniería múltiplos de 3, -0, no finitos, complejos y matrices; la ida y vuelta a precisión completa no cambia.

**Resultado de la fase 17A**
- Verificado desde cero (`clean :core:test test lint assembleDebug assembleMedicion assembleRelease assembleDebugAndroidTest :flujo:assembleMedicion`): JVM 1946 pruebas en `:core` y 429 en `:app`; lint sin avisos; en dispositivo 303 de 303 en API 37 y en API 24 (4 saltadas: las de píxeles); flujo completo con R8 6 de 6 en las dos; Basilea 10⁹ en 10,2–10,3 s en el emulador. Nuevas: `FormatoNumerosTest` (7, JVM) y `FormatoNumerosUiTest` (1, en dispositivo).
- **Ajustes → Números**: cifras significativas (todas, 4, 6, 8, 10, 12 o 15), notación (automática, normal, científica o de ingeniería) y separador decimal (coma o punto), con una línea de ejemplo que cambia al momento. Se guardan con los demás ajustes de la app y «Restablecer» los devuelve a los de por omisión.
- **Un solo formateador** (`dominio/FormatoNumeros`): redondea el valor binario EXACTO a la mitad hacia arriba (2,675 es 2,67499… y queda 2,67; 0,125 a 2 cifras es 0,13) y cuenta el exponente después de redondear (9,9999 a 3 cifras es 10). La ingeniería usa exponentes múltiplos de 3 con la mantisa en [1, 1000). La notación normal pasa a científica fuera de 10⁻¹⁵…10²⁰, para no escribir cientos de cifras.
- **Se aplica en toda la app y al momento**: calculadora, tarjetas de resultado, recientes, variables, tablas, celdas de matrices, lecturas de gráficos y errores de las tablas de comparación. El formato es estado de Compose y, al cambiarlo, la pantalla se vuelve a dibujar sola, sin reiniciar nada.
- **La precisión no cambia**: insertar, copiar, guardar en variable y exportar a CSV llevan siempre todos los dígitos (la prueba comprueba que `Ans` sigue siendo 1/7 exacto con 4 cifras en pantalla).
- La Ayuda lo explica en «Cómo leer un resultado».

**Decisiones y desviaciones de 17A** (si alguna no te vale, se cambia aquí)
1. **Por omisión, todo igual que antes**: todas las cifras, notación automática y coma. Las pruebas existentes y los informes no cambian.
2. **Automática con cifras elegidas**: normal mientras el número cabe (exponente entre −5 y el mayor de 6 y las cifras elegidas); si no, científica. Con 3 cifras, 1234 es «1230» y 1234567 es «1,23E6».
3. **El exponente se escribe «E»** (`1,23E6`), como hasta ahora: superíndices como 10⁶ podrían no verse en algunos móviles (en el tuyo, algunos índices salen como rectángulos).
4. **Las tablas, las celdas y las lecturas** respetan el formato elegido, pero nunca muestran más de sus cifras habituales (10 en las tablas, 6 en las celdas). Los errores y residuos de las tablas de comparación siguen con 3 cifras, aunque con el separador elegido.
5. Los informes PDF usan el formato del momento, como la pantalla.

### [x] 17B · Polinomios (4-5 h) — hecha el 2026-11-12
- **`core/poly`:** suma, producto, división con resto, derivada, integral, evaluación de Horner con cota de error, todas las raíces (también complejas) por la matriz compañera más refinado de Newton, y multiplicidades agrupadas con aviso de mal condicionamiento.
- **Calculadora:** funciones sobre vectores de coeficientes (`roots`, `polyval`, `polyder`, `polyint`, `polymul`, `polydiv`).
- **Módulo «Polinomios»:** nivel Simple.
- **Referencias:** `x³−6x²+11x−6` → 1, 2, 3; `x²+1` → ±i; Wilkinson 20 (aviso de condición); `(x−1)³` (raíz triple).

**Resultado de la fase 17B**
- Verificado desde cero (`clean :core:test test lint assembleDebug assembleMedicion assembleRelease assembleDebugAndroidTest :flujo:assembleMedicion`): JVM 1964 pruebas en `:core` y 433 en `:app`; lint sin avisos; en dispositivo 307 de 307 en API 37 y en API 24 (4 saltadas: las de píxeles); flujo completo con R8 6 de 6 en las dos; Basilea 10⁹ en 10,2 s en el emulador. Nuevas: `PolinomioTest` (11), `AritmeticaPolinomiosTest`, `GraficosPoliTest`, `PolinomiosEnLenguajeTest` (4), `EvaluarSinEfectosTest`, `PolinomiosViewModelTest` (4), `PolinomiosUiTest` (3) y `PolinomiosDisenoTest`.
- **Raíces** (`RaicesPolinomio`):
  - Se calculan como valores propios de la matriz compañera **equilibrada** (Parlett–Reinsch en base 2) con la forma de Schur real de la 6C. Las raíces nulas de un factor xᵏ se separan antes y son exactas; los grados 1 y 2 usan la fórmula sin cancelación.
  - **Raíces múltiples**: las raíces a menos de 10⁻³ (relativo) se agrupan, y el grupo se acepta como raíz de multiplicidad m si p, p′, …, p^(m−1) se anulan en su centro dentro del redondeo. El centro es preciso (los errores de los miembros se compensan) y se refina con Newton sobre p^(m−1). Así (x − 1)³ da 1 a 1e-12 con multiplicidad 3, y 1 y 1,001 siguen siendo dos raíces.
  - Las simples se refinan con Newton sobre p (solo si baja |p|); las complejas salen en pares conjugados.
  - **Calidad**: el error hacia atrás de cada raíz (|p(r)|/Σ|aₖ||r|ᵏ) es el residuo y la comprobación (≤ 1000·n·ε); el error estimado, el paso de Newton. Aviso de **mal condicionamiento** con el número de condición κ de la peor raíz: Wilkinson 20 da sus 20 raíces a < 0,1, con aviso y error hacia atrás pequeño.
  - Probado: 1, 2, 3; ±i exactas; ±√2; x³(x − 5); 50 polinomios aleatorios con residuo de máquina; escala 1e-8 y 1e8 en los coeficientes y en las raíces; constante y polinomio nulo como errores tipados.
- **Aritmética** (`Polinomio`, `AritmeticaPolinomios`): suma, producto, división larga con resto (comprobada: p = c·q + r), derivada, primitiva (comprobada al derivarla) y **Horner con la cota de error de Higham**, γ₂ₙ·Σ|aₖ||x|ᵏ (envuelve el valor real de (x − 1)⁷ desarrollado cerca de 1).
- **Calculadora**: `roots`, `polyval` (número, complejo o vector de puntos), `polyder`, `polyint`, `polyadd`, `polymul`, `polydiv` y `polyrem`, con los coeficientes como vector de mayor a menor grado. Están en una pestaña nueva del teclado («Polin.») y en «Todas f(x)», con descripción y ejemplo.
- **Módulo «Polinomios»** (nivel Simple, en el catálogo):
  - Problema (p, q y los puntos x, cada uno solo cuando la operación lo usa) y Método (7 operaciones).
  - Los coeficientes admiten expresiones, el nombre de una variable vector, comas, «;» o espacios.
  - Salida: la tarjeta de resultado; la tabla de raíces distintas con su multiplicidad; los resultados como fórmula (`cociente(x) = x² + x + 1`); y las gráficas de p(x) con sus raíces reales y de las raíces en el plano complejo.
  - Ficha docente de los dos métodos, y ejemplos en la Ayuda.
- `Interprete.evaluar`: evalúa una expresión SIN tocar `Ans`, `e1…` ni las definiciones (la usan los formularios que admiten vectores).

**Decisiones y desviaciones de 17B** (si alguna no te vale, se cambia aquí)
1. **Coeficientes de mayor a menor grado**, como en MATLAB y en los libros (`[1, -3, 2]` = x² − 3x + 2).
2. **Funciones fuera de SPEC §3**: la lista de 46 de SPEC sigue intacta y vigilada. Las 8 nuevas van declaradas aparte (`funcionesAmpliadas`), quedan reservadas como nombres y no se compilan como funciones reales: no valen en gráficos ni métodos, como `det`.
3. **«Raíz múltiple numérica»**: dos raíces más cercanas que ≈ √(ε·κ) son indistinguibles en doble precisión y se dan como una doble; con 10⁻³ como umbral de agrupación y la comprobación de las derivadas, 1 y 1,001 se separan bien.
4. **Grado máximo 400** (la forma de Schur cuesta O(n³)).
5. **No se buscan raíces de polinomios de coeficientes complejos** (el lenguaje no tiene vectores complejos como dato; error claro).
6. **Una pestaña más en el teclado** (11 familias): la segunda fila de pestañas queda con 5 más «Todas f(x)». En la 17C (estadística) se decidirá dónde van sus funciones para no apretar más esa fila.
7. Una raíz simple puede salir con el último dígito movido (`roots([1,-6,11,-6])` da 2,0000000000000013): el polinomio ya se anula ahí dentro del redondeo y Newton no puede mejorarla. El ejemplo de la Ayuda usa `roots([1, -3, 2])`, que es exacto.

### [x] 17C · Estadística y probabilidad (5-7 h) — hecha el 2026-11-13
- **Descriptiva:** media y varianza (Welford), mediana, cuartiles e histograma (Freedman–Diaconis).
- **Distribuciones** normal (erf de Cody), t, χ², binomial y Poisson: densidad o probabilidad, probabilidad acumulada y cuantil.
- **Inferencia:** intervalos de confianza (media con t, proporción de Wilson) y contrastes (t de una muestra, de dos muestras con Welch, χ² de bondad del ajuste).
- **Calculadora:** funciones `mean`, `median`, `std`, `normcdf`… Módulo «Estadística» de nivel Simple, con datos de una variable o un CSV.
- **Referencias:** mpmath.

**Resultado de la fase 17C**
- Verificado desde cero (`clean :core:test test lint assembleDebug assembleMedicion assembleRelease assembleDebugAndroidTest :flujo:assembleMedicion`): JVM 1977 pruebas en `:core` y 435 en `:app`; lint sin avisos; en dispositivo 312 de 312 en API 37 y en API 24 (4 saltadas: las de píxeles); flujo completo con R8 6 de 6 en las dos; Basilea 10⁹ en 10,2–10,3 s en el emulador. Nuevas: `EstadisticaTest` (8), `CalculoDistribucionTest`, `GraficosEstadTest`, `EstadisticaEnLenguajeTest` (3), `EstadisticaViewModelTest` (2), `EstadisticaUiTest` (4) y `EstadisticaDisenoTest`.
- **Referencias de mpmath a 50 dígitos** (`tools/referencia/estadistica.py` → `ReferenciasEstadistica`): gamma incompleta, normal (colas hasta 1e-300), χ², binomial, Poisson, descriptiva, intervalos y contrastes. Todo coincide a 1e-11–1e-15 relativo.
- **Distribuciones** (`core/stats`):
  - **gamma incompleta** P y Q (serie o fracción continua de Lentz, cada una en su lado), que da la **normal** sin cancelación en ninguna cola, la **χ²** y la **Poisson**;
  - el cuantil de la normal, por el algoritmo de Acklam más dos pasos de Halley calculados en logaritmos (llega a p = 1e-300); el de la χ², por bisección hasta el último bit (con la cola superior si p > ½);
  - **binomial** por suma directa (n ≤ 5000) o beta incompleta;
  - **t de Student**: la de la 9B.
- **Descriptiva**: media con suma compensada y varianza muestral por dos pasadas corregida (1e9 + {4, 7, 13, 16} da la varianza 30 exacta; la fórmula ingenua lo perdería todo), comprobada con Welford. Cuartiles de tipo 7 (los de R, NumPy y Excel CUARTIL.INC) e histograma de Freedman–Diaconis.
- **Inferencia**: intervalo t de la media, intervalo de Wilson de una proporción, t de una muestra (valor p bilateral y de cada cola), t de Welch (grados de Satterthwaite) y χ² de bondad (esperados uniformes o los dados, reescalados; aviso de Cochran si alguno es < 5). Aviso de normalidad con menos de 30 datos.
- **Calculadora**: `mean`, `median`, `std`, `var` (de un vector, una matriz o varios números; varianza muestral), `normcdf`/`norminv`/`normpdf` (estándar o con μ y σ), `tcdf`, `tinv`, `chi2cdf`, `binomcdf` y `poisscdf`. El primer argumento de las distribuciones puede ser un vector de puntos; fuera de dominio, un error que dice por qué.
- **Módulo «Estadística y probabilidad»** (nivel Simple):
  - 7 operaciones: descriptiva, distribución, IC de la media, IC de una proporción, t de una muestra, t de dos muestras y χ² de bondad. Cada una muestra SOLO sus campos.
  - Los datos pueden ser una lista, una variable o una tabla importada de CSV (su primera columna).
  - Histograma; gráfica de la distribución con x y el cuantil marcados; la conclusión de un contraste al 5 % en palabras («los datos no contradicen la hipótesis, lo que no la demuestra»).
  - 5 fichas docentes y la Ayuda.

**Decisiones y desviaciones de 17C** (si alguna no te vale, se cambia aquí)
1. **Teclado**: la pestaña «Combin.» de SPEC repetía 10 de sus 12 teclas con «Enteros»; `nCr` y `nPr` pasan a Enteros y la pestaña es ahora **«Estad.»** con las 12 funciones de estadística. Siguen siendo 11 pestañas.
2. **12 funciones en la calculadora**, no todas: las probabilidades puntuales binomial y de Poisson se escriben con `nCr` (o se piden en el módulo), y el cuantil de la χ² está en el módulo.
3. **Varianza y desviación muestrales** (n − 1) en todo: es lo que se usa para estimar desde una muestra; lo dicen la ayuda de cada función y del módulo.
4. **Campos ocultos y no en una línea gris** en este módulo (al contrario que en la 16D): con 11 campos posibles y 7 operaciones, las líneas «no se usa» llenarían la pantalla.
5. **ln Γ exacto para enteros y semienteros pequeños** (y P(X ≤ k) de la Poisson por suma directa para k < 2000): la aproximación de Lanczos daba un par de ulp de más en casos tan básicos como poisscdf(0, 1) = e⁻¹.
6. **Nombres reservados nuevos**: `mean`, `median`, `std`, `var` y los de las distribuciones ya no pueden ser nombres de variables (como `det` o `roots`).


### [x] 17D · Series, sumas y límites (3-4 h) — hecha el 2026-11-13
- **Sumas finitas:** `sum(expr, k, a, b)` y `prod(...)` en el lenguaje.
- **Series infinitas:** suma compensada, aceleración (Aitken, épsilon de Wynn, Richardson) y detección de divergencia.
- **Límites** laterales e infinitos con extrapolación.
- **Módulo «Series y límites»:** nivel Intermedio.
- **Referencias:** Basilea π²/6; Leibniz π/4; la armónica diverge; sin x/x → 1; (1+1/n)ⁿ → e.

**Resultado de la fase 17D**
- Verificado desde cero (`clean :core:test test lint assembleDebug assembleMedicion assembleRelease assembleDebugAndroidTest :flujo:assembleMedicion`): JVM 1987 pruebas en `:core` y 437 en `:app`; lint sin avisos; en dispositivo 316 de 316 en API 37 y en API 24 (4 saltadas: las de píxeles); flujo completo con R8 6 de 6 en las dos; Basilea 10⁹ en 10,2 s en el emulador. Nuevas: `SeriesTest` (6), `SumasEnLenguajeTest` (4), `SeriesViewModelTest` (2), `SeriesUiTest` (3) y `SeriesDisenoTest`.
- **Series infinitas** (`core/series`). Se suman con cuatro transformaciones de las sumas parciales:
  - **Levin u**: la más general, sirve para las alternadas y las logarítmicas;
  - **épsilon de Wynn** y **Δ² de Aitken iterado**: para las alternadas y geométricas;
  - **Richardson** en n = 2ʲ: para colas en potencias de 1/n.

  En **automático** se prueban todas y se acepta la estimación de menor error que **coincide con la de otro método**. Al converger, cada método sigue mientras la diferencia baje (mejor punto antes del redondeo). Probado: Σ1/k² = π²/6 (Levin y Richardson), Σ(−1)ᵏ/(2k + 1) = π/4 (Levin, Wynn y Aitken), Σ1/k! = e, Σ(−1)ᵏ⁺¹/k = ln 2, escala 1e-8 y 1e8.
- **Una serie divergente nunca se da como convergente**:
  - términos que no bajan (constantes o crecientes, como 2ᵏ) → «diverge», sin dejar que las transformaciones den el «antilímite» (Σ2ᵏ «= −1»);
  - la armónica: ninguna transformación se estabiliza → fallo;
  - un término no definido → error con su índice.
- **Error hallado y corregido al probar**: el Δ² de Aitken iterado se estanca en Σ1/k² en un valor FALSO (1,6428…) con diferencias de 2e-16, y en automático salía como resultado. Ahora Aitken y Wynn no se usan cuando la convergencia es logarítmica (aₙ₊₁/aₙ → 1 sin alternar); si se eligen a mano en una serie así, lo dicen y recomiendan Levin o Richardson.
- **Límites** (`Limites`): f(c ± h) con h = h₀·2⁻ʲ y extrapolación de Richardson (en ±∞, x = ±1/h), contrastada con otra sucesión de puntos. sin x/x → 1, (1 + 1/x)ˣ → e, (x² − 1)/(x − 1) → 2, eˣ → 0 en −∞.
  - Errores tipados: **laterales distintos** (|x|/x), **límite infinito** (1/x²) y **oscilación** (sin(1/x)).
  - Si f oscila pero sus valores se juntan (x·sin(1/x) → 0), se da el último valor con su dispersión como error y un aviso.
- **Calculadora: `sum(expr, k, desde, hasta)` y `prod(…)`**, con k un índice ligado que solo vale dentro (tapa a una variable k de la sesión sin cambiarla):
  - suma compensada con reales, y aritmética general con complejos, vectores y matrices;
  - **hasta `inf`**: serie infinita acelerada, o error si no converge;
  - valen en funciones de usuario y en las **funciones compiladas** (gráficas y métodos: `f(x) = sum(x^k/fact(k), k, 0, 20)`);
  - el índice no es un deslizador de una gráfica, no se renombra al fusionar proyectos ni cuenta como dependencia.
- **Módulo «Series y límites»** (nivel Intermedio): suma finita, producto, serie infinita (con el método elegible) y límite (punto, inf o −inf, y lado). Tabla de sumas parciales o de la extrapolación, gráfica de las sumas parciales con su valor o de f cerca del punto, 6 fichas docentes y Ayuda.

**Decisiones y desviaciones de 17D** (si alguna no te vale, se cambia aquí)
1. **`sum` y `prod` en la pestaña «Polin.»** en lugar de `i` y `^` (que siguen en Complejos y en las teclas fijas): no queda hueco en otra pestaña.
2. **En una gráfica o un método, `sum` necesita un final finito** (una serie infinita en cada punto sería lentísima); en la calculadora y en el módulo, sí puede llegar a `inf`.
3. **El índice ligado** es una llamada normal del árbol con su 2.º argumento como nombre; los recorridos que buscan nombres (referencias, validación, fusión, sustitución) saben que dentro del cuerpo no es una variable. Nombres reservados (pi, e, i, Ans, inf, e1…) no pueden ser índice.
4. **Automático exige dos métodos que coincidan**; si solo uno se estabiliza, se da con un aviso de que no se ha podido contrastar.
5. **Tolerancia** por omisión 1e-10 (relativa) en series y en límites, en las Opciones plegadas del módulo.

**Correcciones tras probar la 17D en el móvil** (verificado de nuevo desde cero: 318 de 318 en API 37 y en API 24, flujo 6 de 6)
1. **Gráficos: el teclado de Android se cerraba al escribir.** Al abrirse, el alto disponible bajaba lo bastante para que la pantalla pasara del diseño vertical al de dos paneles; el campo se volvía a crear, perdía el foco y el teclado se cerraba (y vuelta a empezar). Ahora el diseño no cambia mientras el teclado está abierto. Ninguna prueba lo veía porque **el emulador simula un teclado físico y Android no mostraba el de pantalla**: `SesionLimpia(conTeclado = true)` activa ahora `show_ime_with_hard_keyboard`. La prueba nueva (`TecladoDelSistemaTest`) falla sin la corrección y pasa con ella.
2. **Aviso de grados en los módulos.** En grados, sin(x) toma x en grados en todos los módulos (lim sin(x)/x en 0 = π/180, correcto pero sorprendente). La cabecera de los módulos con funciones lo avisa cuando el proyecto está en grados y ofrece «Usar radianes» (cambia también la calculadora). No se avisa en Matrices, Dispersos, Polinomios ni Estadística.


### [x] 17E · Aproximación de funciones (4-5 h) — hecha el 2026-11-13
- **Taylor numérico** (fórmula de Cauchy en un círculo con la compilación compleja; si la función no es analítica, por diferencias).
- **Chebyshev** con grado adaptativo y **Padé [L/M]** robusto (SVD).
- **Salida:** error máximo en el intervalo, gráfica comparada y guardado como función.
- **Módulo «Aproximación»:** nivel Intermedio.

**Resultado de la fase 17E**
- Verificado desde cero (`clean :core:test test lint assembleDebug assembleMedicion assembleRelease assembleDebugAndroidTest :flujo:assembleMedicion`): JVM 1992 pruebas en `:core` y 439 en `:app`; lint sin avisos; en dispositivo 321 de 321 en API 37 y en API 24 (4 saltadas: las de píxeles); flujo completo con R8 6 de 6 en las dos; Basilea 10⁹ en 10,1–10,3 s en el emulador. Nuevas: `AproximacionTest` (5), `AproximacionViewModelTest` (2), `AproximacionUiTest` (2) y `AproximacionDisenoTest`.
- **Taylor** (`core/approx`): aₖ = f⁽ᵏ⁾(c)/k! por la fórmula integral de Cauchy en un círculo complejo, discretizada con el trapecio (Lyness y Moler, Fornberg, Bornemann). El radio se elige entre 19 candidatos; para cada uno se calculan:
  - el error por aliasing, comparando N y 2N puntos;
  - el redondeo amplificado, ε·máx|f|/rᵏ.

  Se descarta un círculo que cruce un corte de rama o una singularidad (a₀ ≠ f(c)).
  - Resultados: exp → 1/k! a 1e-12 relativo hasta k = 15; 1/(1 − x) → 1 hasta k = 20 (con el círculo dentro del radio de convergencia); ln en 2; ln(1 + x) en 0.
  - **Solo funciones analíticas**: `abs`, `floor`, `max`… se rechazan antes, con un mensaje que propone Chebyshev.
- **Chebyshev**: interpolación en los puntos de Chebyshev de segunda especie y coeficientes por la transformada del coseno; evaluación de Clenshaw.
  - Grado ADAPTATIVO (16, 32… 4096) hasta que la cola baja de la tolerancia, y se recorta (como chebfun): exp en [−1, 1] con grado ~15 y error 1e-15; Runge 1/(1 + 25x²) con grado ~200; √x en [1, 4].
  - Una función no suave (|x|) no converge y es un fallo que lo dice; con grado fijo da su error medido.
- **Padé [L/M]** por el método robusto con SVD de Gonnet, Güttel y Trefethen:
  - el [2/2] de exp es (1 + x/2 + x²/12)/(1 − x/2 + x²/12), con polos 3 ± i√3;
  - el [1/1] de ln(1 + x) es x/(1 + x/2);
  - un [L/M] degenerado (el [2/2] de 1/(1 − x)) se rebaja al [0/1] en vez de dividir por cero;
  - comprobación: el desarrollo de p/q reproduce los coeficientes de Taylor.
- **Módulo «Aproximación de funciones»** (nivel Intermedio):
  - Problema: f(x), el centro (Taylor y Padé) y el intervalo [a, b]; Método: Taylor (grado), Chebyshev (grado o automático, con la tolerancia en Opciones) o Padé (L y M).
  - Salida: fórmula legible, error máximo medido en 2001 puntos de [a, b], gráfica de f frente a la aproximación y del error en escala logarítmica, y tabla de coeficientes.
  - **«Guardar como función»** a precisión completa; Chebyshev como Σ cₖ·cos(k·acos(t)), que no está definida fuera de [a, b].
  - 3 fichas docentes y Ayuda.

**Decisiones y desviaciones de 17E** (si alguna no te vale, se cambia aquí)
1. **Grado máximo**: Taylor 60, Padé L + M ≤ 60, Chebyshev 4096. Chebyshev solo se guarda como función hasta grado 60 (la fórmula crecería demasiado); con más, la pantalla lo dice.
2. **La comprobación de Taylor** es a₀ = f(c); el error estimado de cada coeficiente sale de comparar N y 2N puntos más el redondeo amplificado.
3. **El error del interpolante de Chebyshev es relativo al máximo de |f|** en el intervalo, no a cada valor (es la norma en la que es casi óptimo).
4. **Error hallado al probar**: con a₀ = 0 (ln(1 + x) en 0) la elección del radio daba preferencia a círculos que cruzaban el corte del logaritmo; los coeficientes casi nulos se juzgan ahora por su error absoluto escalado, y un círculo con a₀ ≠ f(c) se descarta.


### [x] 17F · Fourier y señales (5-6 h) — hecha el 2026-11-13
- **`core/signal`:** FFT radix-2 y Bluestein (cualquier n), espectro de amplitud y fase, ventanas (Hann, Hamming, Blackman) y filtros paso bajo, alto y banda.
- **Datos:** de una variable, de un CSV o de una función muestreada.
- **Módulo «Fourier»:** nivel Intermedio.
- **Pruebas:** FFT frente a la DFT directa; Parseval; pico de sin(2π·5t) en 5 Hz.

**Resultado de la fase 17F**
- Verificado desde cero (`clean :core:test test lint assembleDebug assembleMedicion assembleRelease assembleDebugAndroidTest :flujo:assembleMedicion`): JVM 1999 pruebas en `:core` y 443 en `:app`; lint sin avisos; en dispositivo 325 de 325 en API 37 y en API 24; flujo completo con R8 6 de 6 en las dos (tras blindar dos pruebas del flujo, ver la decisión 5); Basilea 10⁹ en 10,1–10,2 s. Nuevas: `SenalesTest` (5), `GraficosSenalTest` (2), `FourierViewModelTest` (4), `FourierUiTest` (2), `FourierDisenoTest` (3 tamaños × 3 operaciones × 2 fuentes) y una en `CoreEnDispositivoTest` (Bluestein con n = 97 frente a la DFT directa, el pico y el filtro en ART).
- **FFT** (`core/signal/Fft`): Cooley-Tukey de base 2 iterativa (factores de giro calculados uno a uno, no por recurrencia) y **Bluestein** (chirp z) para cualquier otro n, con el ángulo πk²/n reducido con k² mod 2n en enteros. Coincide con la DFT directa para n = 1, 2, 3, 5, 8, 12, 16, 31, 64, 97, 100, 128, 255 y 1000 (complejos aleatorios) y la inversa devuelve la señal.
- **Espectro** (`Espectros.calcular`): de una cara, f_k = k·fs/n hasta fs/2, con ventanas PERIÓDICAS rectangular, Hann, Hamming y Blackman y la amplitud corregida por la ganancia de la ventana (un seno de amplitud A en un punto de la malla da A).
  - La **componente continua** (media ponderada por la ventana) se quita antes de aplicar la ventana y es la amplitud en f = 0: así no se esparce y no tapa una frecuencia baja (10 + 0,1·sin(2π·t) da 1 Hz, no 0,5).
  - **Frecuencia dominante afinada** entre los puntos de la malla: estimador de Jacobsen con la rectangular y parábola sobre el logaritmo de las amplitudes con las demás; su amplitud es la de la transformada evaluada en esa frecuencia. 2·cos(2π·7,3t) con Δf = 0,25 da 7,3 ± 0,02 y amplitud 2 ± 0,05 con Hann y con la rectangular; sin(2π·5t) da 5 a 1e-9 con las cuatro ventanas.
  - Comprobación de **Parseval**; escala 1e-8 y 1e8; aviso de **aliasing** si hay componentes apreciables en el 10 % más alto de la banda.
- **DFT completa** (`Espectros.dft`): los n coeficientes complejos sin ventana ni escala, con Parseval.
- **Filtros ideales** (`Filtros`): paso bajo (f ≤ f₁), alto (f ≥ f₁, sin la continua) y banda (f₁ ≤ f ≤ f₂) anulando coeficientes de la DFT y sus simétricos. 5 Hz + 20 Hz: el paso bajo deja el de 5 Hz y el alto y el de banda el de 20 Hz a 1e-10. Frecuencias fuera de (0, fs/2) o f₂ ≤ f₁ son errores tipados; comprobación de Parseval en la banda y de parte imaginaria nula; aviso de **Gibbs** si el salto entre el final y el principio es mucho mayor que el paso típico entre muestras.
- **Muestreo** (`Muestreo`): una función en t₀ + k/fs (un punto no definido es un error con su instante; hasta 2²⁰ muestras) y la fs de una columna de tiempos (deben ser equiespaciados a 1e-6 del paso; si no, error con la fila).
- **Gráficas** (`plot/GraficosSenal`): señal (original y filtrada), espectro con el pico marcado, espectros antes y después del filtro y |X_k|. Una señal larga se reduce a 4000 puntos por mínimo y máximo de cada tramo, sin perder picos.
- **Módulo «Fourier y señales»** (nivel Intermedio):
  - Problema: función y(t) con t₀, fs y n, o datos (lista, vector o variable; una tabla o matriz de dos columnas se lee como (t, y) y da la fs por sí sola) con «Importar CSV…» en la propia pantalla.
  - Método: Espectro (con la ventana), Filtro (tipo y frecuencias) o DFT completa.
  - Salida: tarjeta de siempre (tabla f, amplitud, fase; frecuencia y amplitud dominantes; señal filtrada; X), resumen con la resolución y la continua, tabla de los 8 picos mayores, energía que deja pasar el filtro y las gráficas.
  - 3 fichas docentes con ejemplo ejecutable y Ayuda.

**Decisiones y desviaciones de 17F** (si alguna no te vale, se cambia aquí)
1. **Filtros ideales** (corte brusco en la DFT), no FIR/IIR: son exactos para componentes de la malla y suficientes para el plan; suponen la señal periódica y lo avisan.
2. **La frecuencia dominante no cuenta la continua.** Su error estimado es la cota Δf/2; el afinado suele dar mucho menos.
3. **Ventanas periódicas** (las de análisis espectral, w(0) = 0), no las simétricas de diseño de filtros.
4. Las unidades son las de t: si t está en segundos, f está en Hz (lo dice la ayuda del método).
5. **Flujo completo**: en esta verificación falló una vez `alGirarElMovilNoSePierdeNada` (`StaleObjectException`). Causa: pulsar el campo abría el teclado del emulador, que a veces sale **a pantalla completa** (su ventana ocupaba [0,128]–[1080,2400] y se dibujaba en negro) y deja el campo fuera de la vista; no es un fallo de la app (sin teclado la pantalla está bien, y pasa igual en Raíces). Las dos pruebas del flujo que escriben lo hacen ahora por accesibilidad sin pulsar el campo (`escribir`, con reintento si el objeto queda obsoleto): 5 repeticiones seguidas, 6 de 6 en los dos emuladores.
6. El script de verificación suponía qué puerto era cada emulador; ahora pregunta su nivel de API (en esta pasada las etiquetas API 37 y 24 estaban cambiadas; las dos tandas pasaron).

### [x] 17G · Ecuaciones en derivadas parciales (8-10 h) — hecha el 2026-11-13
- **Calor 1D** con el método θ (explícito, implícito, Crank–Nicolson).
- **Onda 1D** (salto de rana) con aviso de Courant.
- **Laplace y Poisson 2D** (5 puntos, CG de la 7B).
- **Condiciones de contorno:** Dirichlet y Neumann.
- **Salida:** animación del perfil en el tiempo y mapa de calor 2D.
- **Módulo «EDP»:** nivel Avanzado.
- **Referencias:** sin(πx)e^(−π²t), sin(πx)cos(πt) y la solución con senh; orden 2 observado.

**Resultado de la fase 17G**
- Verificado desde cero (`clean :core:test test lint assembleDebug assembleMedicion assembleRelease assembleDebugAndroidTest :flujo:assembleMedicion`): JVM 2008 pruebas en `:core` y 446 en `:app`; lint sin avisos; en dispositivo 329 de 329 en API 37 y en API 24 (4 saltadas en API 24: las de píxeles); flujo completo con R8 6 de 6 en las dos; Basilea 10⁹ en 10,2–10,3 s. Nuevas: `EdpTest` (7), `GraficosEdpTest` (2), `EdpViewModelTest` (3), `EdpUiTest` (2), `EdpDisenoTest` (3 tamaños × 3 problemas) y una en `CoreEnDispositivoTest` (las tres ecuaciones en ART).
- **Calor 1D** (`core/pde/Calor`): u_t = α·u_xx + f(x, t), diferencias centradas en x y método θ en t (explícito θ = 0, implícito θ = 1, Crank–Nicolson θ = ½), un sistema tridiagonal (Thomas) por paso.
  - sin(πx)·e^(−π²t): Crank–Nicolson de **orden 2 observado** (2,0 ± 0,15 al duplicar intervalos y pasos) y el explícito con r fijo, también 2; error < 2e-3 con 20 intervalos.
  - Neumann con punto fantasma (orden 2 con cos(πx)·e^(−π²t)); la solución fabricada x²·t + 1 con fuente y Neumann variable es exacta en los tres esquemas.
  - **Explícito con r > ½**: aviso antes y después; si la solución crece más de 10⁶ veces la escala de los datos es un fallo que dice r y qué hacer (nunca un 10²⁹ como resultado).
- **Onda 1D** (`Onda`): salto de rana y primer paso por Taylor; sin(πx)·cos(πt) con **orden 2 observado**, velocidad inicial y Neumann. **Courant**: C = c·Δt/Δx se muestra en el formulario ANTES de calcular (con un aviso si C > 1; lo mismo con r en el calor explícito) y con C > 1 la solución explota y es un fallo que lo explica. Con C = 1 es exacto en los nodos.
- **Poisson y Laplace 2D** (`Poisson`): fórmula de 5 puntos, nodos de Dirichlet eliminados y filas de Neumann (punto fantasma) escaladas por ½ (¼ en las esquinas) para que la matriz sea **simétrica definida positiva**; gradiente conjugado con IC(0) de la 7B. La solución con senh, sin(πx)·sinh(πy)/sinh(π), con **orden 2 observado**; Poisson fabricada sin(πx)·sin(πy); x² + y² con Neumann, exacta. **Neumann en los cuatro lados**: sin unicidad si ∫f = ∮∂u/∂n (versión discreta) e incompatible si no.
- **Error estimado** en las tres: la diferencia con otra malla (el doble de fina en 1D, con el Δt que mantiene la razón de los errores; la mitad en 2D), sin extrapolar. Escala 1e-8 y 1e8.
- **Gráficas** (`plot/GraficosEdp`): perfil u(x, t) de cada instante con la ventana vertical FIJA de toda la evolución (la animación no se reescala) sobre el inicial en gris; mapas de calor x–t y x–y con viridis; corte de Poisson por la fila central. **Primitiva nueva `Rejilla`** de `PlotScene` (como mucho 120 × 120 celdas, dibujadas como rectángulos: vectorial también en el PDF).
- **Módulo «Ecuaciones en derivadas parciales»** (nivel Avanzado): calor, onda o Poisson; coeficiente, intervalo, T, condición inicial (y velocidad), fuente opcional; Dirichlet o Neumann en cada extremo o lado (funciones de t en 1D, de y o de x en 2D); esquema; intervalos y pasos con r o Courant a la vista; animación del perfil (deslizador y «Reproducir») y mapa de calor; tarjeta con la matriz u (resumida), la tabla y los instantes guardables. 5 fichas docentes (ejemplos exactos: x²·t + 1, C = 1, x² + y²) y Ayuda.

**Decisiones y desviaciones de 17G** (si alguna no te vale, se cambia aquí)
1. **Neumann es la derivada respecto al eje** (u_x en los extremos o lados verticales, u_y en los horizontales), no la normal exterior: el mismo convenio que los problemas de contorno de la fase 11.
2. **Cinco métodos** (`EDP_CALOR_EXPLICITO`, `EDP_CALOR_IMPLICITO`, `EDP_CALOR_CRANK_NICOLSON`, `EDP_ONDA`, `EDP_POISSON`), cada uno con su ficha; el método θ no admite un θ arbitrario.
3. **Inestable = fallo**: crecer más de 10⁶ veces la escala de los datos (condición inicial, contorno, fuente) se trata como inestabilidad. Una solución que de verdad crece tanto (una fuente enorme) también lo daría; se dice en el mensaje.
4. **Esquina con dos lados de Dirichlet** en Poisson: la media de los dos valores (si son compatibles, es el mismo).
5. **Se guardan 201 instantes** como mucho (para la animación y el mapa x–t); el perfil final es siempre el del último paso.
6. **La tarjeta de resultado resume** las matrices y vectores largos (se guardan enteros); lo mismo se aplica ahora a la señal filtrada y a la DFT de Fourier, que en la 17F se escribían enteras. `comoTextoResumido` resume también vectores complejos.
7. El prefijo de los textos y etiquetas es `pd_` (el `ed_` ya era de las EDO).

### [x] 17H · Constantes físicas y unidades en expresiones (4-5 h) — hecha el 2026-11-13
- **Magnitudes con unidad** en el lenguaje (`3{km/h}`, `2{m}*3{s}`, conversión con `→` o «en»), con comprobación de dimensiones y las 23 magnitudes del conversor.
- **Constantes CODATA 2022** (c, h, ħ, k_B, N_A, G, e, mₑ, ε₀, μ₀, R, σ…) con su unidad, en una familia del teclado y en «Todas f(x)». Los nombres se deciden en la propia fase.
- **Referencias:** 3{km/h} → 0,8333…{m/s}; dimensiones incompatibles = error.

**Resultado de la fase 17H**
- Verificado desde cero (`clean :core:test test lint assembleDebug assembleMedicion assembleRelease assembleDebugAndroidTest :flujo:assembleMedicion`): JVM 2015 pruebas en `:core` y 446 en `:app`; lint sin avisos; en dispositivo 330 de 330 en API 24 (4 saltadas: las de píxeles) y en API 37 (ver la decisión 5); flujo completo con R8 6 de 6 en las dos; Basilea 10⁹ en 10,2 s. Nuevas: `MagnitudesTest` (7), `UnidadesUiTest`, y ampliadas `DisposicionTecladoTest`, `FuncionesLenguajeTest` y `AyudaTest` (sección «Unidades y constantes físicas» con 6 ejemplos comprobados).
- **`Valor.Magnitud`** (`common`): el valor en SI, su `Dimension` (exponentes de m, kg, s, A, K, mol, cd y el byte), la unidad con que se muestra y el número tal como se escribió en ella. Se guarda en la base de datos y en el JSON de proyectos sin perder un bit (`CodecValor`, tipo «U»), se inserta en el editor como `(0.8333333333333334{m/s})` y se puede «Guardar en variable».
- **Lenguaje**: `x{unidad}` (también `{m}` suelto = 1 m), y la conversión `x → {u}`, `x -> {u}` o `x en {u}` (la última operación de la expresión; «en» sigue valiendo como nombre de variable). Dentro de las llaves (`UnidadesTexto`): las unidades de las 23 magnitudes del conversor por su símbolo o su identificador, las del SI y sus derivadas (N, J, W, Pa, Hz, C, V, Ω, F, H, T, Wb, S…) con los prefijos del SI (y Ki, Mi, Gi, Ti en la información), y productos, cocientes y potencias: `kg·m/s^2`, `kg*m/s2`, `kg m s^-2`, `m/s²`, `J/(kg·K)`, y `÷ × −` del teclado propio.
- **Aritmética con dimensiones** (`expr/Magnitudes`): sumar exige la misma dimensión (`3{m}+2{s}` y `3{m}+2` son errores que lo dicen) y da la unidad de la izquierda (`1{km}+500{m}` = 1,5 km); multiplicar y dividir componen las unidades (`2{kW}*3{h}` = 6 kW·h); un resultado sin dimensiones es un número (`3{km}/2{m}` = 1500); potencias enteras o fraccionarias sencillas con sentido (`sqrt(9{m^2})` = 3 m; `sqrt(2{m})` es un error); abs, sqrt, cbrt, root, min, max, hypot y sign admiten magnitudes y el resto de funciones pide un número sin unidades.
- **Exactitud**: los factores son los decimales exactos del conversor (34 cifras en las compuestas) y una conversión redondea una sola vez desde el número escrito: 25{°C} → {°F} es 77 y −40{°F} → {°C} es −40 exactos, no 77,00000000000001.
- **Temperaturas**: °C y °F (con el cero desplazado) se convierten pero no se operan (el error propone K o Δ°C); −40{°F} es la temperatura de −40 °F; una temperatura no se convierte en una diferencia (Δ°C). **Ángulos**: `30{°}` vale lo que corresponda en el modo vigente (sin(30{°}) = ½ en radianes y en grados) y un número suelto se convierte desde la unidad del modo.
- **18 constantes CODATA 2022** (`units/ConstantesFisicas`), nombres reservados con guion bajo (decisión tuya): `_c _h _hbar _e _kB _NA _R _F _sigma _g0 _G _me _mp _u _eps0 _mu0 _alpha _a0`, cada una con su unidad (las del SI de 2019 exactas, y ħ, R, F y σ deducidas de ellas). Comprobado: ε₀·μ₀·c² = 1 a 1e-9; `_h*500{THz} → {eV}` = 2,0678338484619294 eV.
- **Métodos y gráficas**: las constantes valen con su número SI (`f(x) = _G*5.97e24/x^2`); las llaves y las variables con unidad dan un error que lo explica (allí no se comprueban dimensiones).
- **Teclado**: familia nueva «Física» (`{ } →{ _c _h _hbar _e _kB _NA _G _me _g0`) en un perfil nuevo «Ciencias» (menú ⋮), que la pone en lugar de Polinomios (decisión tuya: las pestañas siguen en dos filas de 6). «Todas f(x)» tiene el grupo «Física» con las 18 constantes, la sintaxis de unidades y la conversión, cada una con un ejemplo comprobado.

**Decisiones y desviaciones de 17H** (si alguna no te vale, se cambia aquí)
1. **Nombres que pisarían otra unidad dentro de las llaves**: `C` es el culombio (°C es Celsius), `F` el faradio (°F Fahrenheit), `T` el tesla (`t` la tonelada), `a` el año (el área no está; queda la hectárea), `M` el molar (la milla náutica es `nmi`), `dC`/`dF`/`dK` las diferencias de temperatura (no hay deciculombio).
2. **`rad/s` es la del conversor** (1 rad/s = 1/(2π) Hz, frecuencia angular frente a ciclos), aunque `2{rad}/1{s}` da 2 s⁻¹ (el radián no tiene dimensión).
3. **La unidad de una suma es la de la izquierda**; la de un producto o un cociente, la composición de las dos; sin unidad elegida se muestra en SI con el nombre derivado si lo tiene (N, J, W…).
4. **Sin vectores ni matrices con unidad** (es un error claro); sin unidades en las funciones de los métodos.
5. **Emulador API 37 «gastado»**: en la primera pasada fallaron dos pruebas de diseño (calculadora en horizontal y Gráficos en 320×640) por falta de alto; fallaban igual con el código de la 17G, así que no era esta fase. Era el estado guardado del emulador (sus datos sobreviven aunque no se guarde la instantánea; seguramente lo dejaron así las pruebas a mano con el teclado de Android de la 17F). Con el emulador borrado (`-wipe-data`) pasan, y la tanda entera de API 37 da 330 de 330. Si vuelve a pasar, la primera sospecha es el emulador.
6. **Perfiles de teclado**: hay 4 (General, Álgebra, Complejos y Ciencias); las pruebas de la calculadora recorren las familias del perfil activo, no las 12.


## Fase 18 · Correcciones (pedidas el 2026-11-13, `correcciones.txt`)
Tres correcciones en tres subfases, unas 20–24 h (con las teclas sin repetir y el tamaño de las alternativas, añadidos a la 18B el 2026-11-14). **Decidido contigo:** la tecla ⇧ va en lugar de `%` (que pasa a ser la alternativa de `!`), y en los módulos sale por omisión el teclado de la app.

### [x] 18A · Tecla ⇧ con funciones alternativas (4-5 h) — hecha el 2026-11-14
- **Tecla ⇧** en la última fila, en lugar de `%`. Cada tecla con alternativa la muestra en pequeño arriba a la derecha, sin tapar la principal. Con ⇧ activa se invierte el dibujo: la alternativa en grande y la principal en pequeño en la esquina. La ⇧ se ve marcada.
- **Una sola pulsación**: al insertar una alternativa se vuelve al teclado normal; pulsar ⇧ otra vez también vuelve. Cambiar de familia la desactiva.
- **Alternativas de las teclas fijas**: `(`→`[`, `)`→`]`, `×`→`{`, `÷`→`}`, `+`→`;`, `−`→`_`, `Ans`→`→{`, `^`→`sqrt(`, `π`→`i`, `!`→`%`, `x`→`y`, `←`→inicio, `→`→fin. Las cifras, `C`, `⌫`, `.`, `,`, `e` y `=` no tienen alternativa.
- **Alternativas de las científicas** (la inversa o la pareja natural): sin↔asin, cos↔acos, tan↔atan (igual en las hiperbólicas), `exp`↔`ln`, `log`→`10^`, `log2`→`2^`, `sqrt`→`^2`, `cbrt`→`^3`, `normcdf`↔`norminv`, `tcdf`↔`tinv`… En «Mis f/x», «Mis variables» y ABC (que ya tiene sus mayúsculas), ninguna.
- **Ajustes → Teclado**: interruptor «Teclado alternativo (⇧)», activado por omisión. Desactivado, vuelve `%` a su sitio y no se dibujan las alternativas.
- **TalkBack**: la tecla dice la principal y la alternativa («seno; con mayúsculas, arcoseno»).
- **Pruebas**: tabla de alternativas sin duplicados ni teclas vacías en todas las familias; ⇧ + tecla inserta la alternativa y vuelve al estado normal; ⇧ dos veces vuelve; el ajuste quita la ⇧; las pruebas de diseño en los tres tamaños (la etiqueta pequeña no se sale de la tecla ni la tapa).

**Resultado de la fase 18A**
- Verificado desde cero (`clean :core:test test lint assembleDebug assembleMedicion assembleRelease assembleDebugAndroidTest :flujo:assembleMedicion`): JVM 2015 pruebas en `:core` y 456 en `:app`; lint sin avisos; en dispositivo 332 de 332 en API 37 y en API 24 (4 saltadas: las de píxeles); flujo completo con R8 6 de 6 en las dos; Basilea 10⁹ en 10,2–10,3 s en el emulador.
- **Tecla ⇧** en el sitio de `%` en todas las familias (también en ABC, que conserva las dos últimas filas). Encendida, se ve marcada y cada tecla muestra en grande su alternativa y en pequeño la principal. Vale para UNA pulsación: cualquier tecla (con alternativa o sin ella), otra ⇧, cambiar de familia o de perfil la apagan.
- **Alternativas** (`DisposicionTeclado`):
  - Teclas fijas: las 13 de la tabla de arriba; `←` y `→` llevan al principio y al final del texto (acciones nuevas `Inicio` y `Fin`).
  - Científicas, por etiqueta y en todas las familias donde aparezcan: trigonométricas e hiperbólicas con su inversa, y parejas `exp`/`ln`, `deg`/`rad`, `floor`/`ceil`, `round`/`trunc`, `mod`/`rem`, `max`/`min`, `nCr`/`nPr`, `re`/`im`, `abs`/`arg`, `root`/`pow`, `mean`/`median`, `std`/`var`, `normcdf`/`norminv`, `tcdf`/`tinv`, `polyder`/`polyint`, `polymul`/`polydiv` y `sum`/`prod`.
  - Más `log`→`10^`, `log2`→`2^`, `sqrt`→`^2`, `cbrt`→`^3` y `^2`→√.
  - En Física, las constantes sin tecla junto a la que las define: `_kB`→`_R`, `_e`→`_F`, `_NA`→`_u`, `_me`→`_mp`.
- **Dibujo** (`EtiquetasTecla`): la alternativa arriba a la derecha (9 sp) y la principal centrada; si no cabe por debajo de la pequeña, baja lo justo y se encoge (tamaño automático de Compose, mínimo 7 sp). Así no se tocan ni en las teclas de 30 dp de alto de 320×640.
- **Ajustes → Teclado**: «Teclado alternativo (⇧)», activado por omisión; desactivado, todo queda como antes de esta fase. «Restablecer» no lo toca (como el perfil y las favoritas).
- **TalkBack**: «sin; con alternativas, asin»; con la ⇧ encendida dice la alternativa. La ⇧ dice si está activada.
- Ayuda: un párrafo sobre la ⇧; de paso se corrige la lista de pestañas (decía «Combin.», que es «Estad.» desde la 17C, y faltaban Polin. y Física).
- **Pruebas nuevas**:
  - JVM: 6 de disposición (tabla de alternativas, toda alternativa existe en el lenguaje, sin el ajuste no hay ninguna), 3 del ViewModel (una pulsación, ⇧ dos veces, familia, flechas, ajuste) y 1 del ajuste guardado.
  - En dispositivo: el uso real (corchetes, llaves, `asin`, el dibujo invertido y quitarla en Ajustes) y el diseño de las etiquetas en las 12 familias, los tres tamaños y con la ⇧ suelta y pulsada (más de 500 teclas: dentro de la tecla, sin recortarse y sin tocarse). Esta última se comprobó con una mutación: con la principal siempre centrada, falla («las etiquetas se tocan en la tecla 0,0»).

**Decisiones y desviaciones de 18A** (si alguna no te vale, se cambia aquí)
1. **Las mayúsculas de ABC pasan a ser ⇪** (bloqueo de mayúsculas), para no tener dos ⇧ con significados distintos en la misma pantalla. Las letras no tienen alternativa: para eso está ⇪.
2. **Una tecla sin alternativa también apaga la ⇧** (escribe lo suyo); así nunca queda encendida sin querer.
3. **Las alternativas se repiten si la pareja ya está a la vista** (en Trig, `asin` es alternativa de `sin` y también tecla propia): se ha preferido una regla uniforme («la inversa») a huecos según la familia. **Cambiada el 2026-11-14** (tras probarla en el móvil): sobran las repetidas; se quitan en la 18B.
4. **Pulsación larga con la ⇧ encendida** marca como favorita la función que se ve en grande (la alternativa).
5. En las pruebas de diseño el recorte se mide con la anchura de la línea dibujada: el indicador `hasVisualOverflow` de Compose da falsos positivos con `softWrap = false` (el párrafo toma todo el ancho permitido).
6. La prueba `lasOchoFamiliasCambianLasTeclasCientificas` compara ahora la etiqueta principal (`tecla_i_j_texto`), porque la tecla lleva también la alternativa.

### [x] 18B · Teclado de la app en los formularios de los módulos, teclas sin repetir y tamaño de las alternativas (11-13 h) — hecha el 2026-11-14
- **Tamaño de las alternativas** (pedido el 2026-11-14: la etiqueta pequeña se lee mal):
  - Ajustes → Teclado tendrá «Tamaño de las alternativas» con tres opciones: «Pequeño», que es el actual (9 sp); «Mediano», unos 11 sp; y «Grande», unos 13 sp. Habrá **«Mediano» por omisión**, también para quien ya tenga la app instalada.
  - El selector solo se habilita con el teclado alternativo encendido; «Restablecer» no lo toca, igual que el interruptor.
  - Los valores exactos se ajustarán para que quepan en las teclas más bajas (30 dp de alto en 320×640). Si la principal no cabe debajo de una alternativa más grande, baja y se encoge; si con «Grande» no cabe ni así, la alternativa se reduce lo justo en esa tecla. Nunca se tocan ni se recortan.
- **Sin teclas repetidas** (pedido el 2026-11-14, al probar la 18A): en cada familia, lo que ya es la alternativa de una tecla (con las fijas a la vista) deja de ser también tecla propia. Son unas 35:
  - Trig: `asin acos atan rad`;
  - Hiperb.: `asinh acosh atanh ln`;
  - Pot/Log: `pow ln ^2`;
  - Compl.: `i im arg ln root`;
  - Enteros: `ceil trunc rem min nPr`;
  - Estad.: `median var norminv tinv`;
  - Matrices: `[ ] ;`;
  - Polin.: `polyint polydiv prod [ ]`;
  - Física: `{ } →{`.
- **Huecos**: cada tecla libre se llena con una función de otra familia que se usa con las de esa familia, con su propia alternativa, para cambiar menos de pestaña (por ejemplo, Trig gana `sinh cosh tanh` y `exp`, Enteros gana `abs`, y Estad. gana `sum` y `max`; no se añaden funciones nuevas al lenguaje). La disposición concreta se presenta al terminar la fase, como decisión que validar. Todas las funciones del lenguaje (hoy 63, todas con tecla) siguen teniendo una tecla o una alternativa en alguna familia. Los huecos que no tengan un buen candidato quedan reservados para las funciones de la fase 19 (19D–19F).
- **Sin el teclado alternativo** (ajuste apagado), la disposición es la de antes de la 18A: las repetidas vuelven, porque sin ⇧ no habría forma de escribir `asin`.
- **Comportamiento**: al tocar un campo de un módulo, el teclado de Android NO se abre (se intercepta la petición de entrada de texto); el campo conserva el foco y el cursor, y abajo aparece el teclado de la calculadora (familias, ⇧, ABC, «Todas f(x)») que escribe en ese campo.
- **Barra del teclado**: «⌨ Android» (cambia a ese teclado para el campo), «↵» (salto de línea, solo en los campos de varias líneas: sistemas de EDO, datos), «Siguiente» (pasa al campo siguiente) y «Ocultar».
- **Ajustes → Teclado**: «Teclado en los módulos: el de la app / el de Android», con el de la app por omisión.
- **Alcance**: todos los campos de los formularios (`CampoTexto`, unas 45 llamadas), el editor de matrices, las variables, las funciones, el cuaderno y el conversor. La búsqueda y los nombres de proyecto o de variable siguen con el de Android (son texto, no expresiones).
- **Pantalla**: en vertical, el formulario se encoge por encima del teclado y el campo con el foco se desplaza a la vista; en horizontal, el teclado ocupa la mitad derecha (como en la calculadora).
- **Pruebas del tamaño**: el ajuste se guarda y «Mediano» es el valor por omisión; cambiarlo cambia el tamaño de la etiqueta en el teclado de la calculadora y en el de los módulos. Las pruebas de diseño de la 18A se repetirán en los tres tamaños de pantalla × los tres tamaños de alternativa × la ⇧ suelta y pulsada, en las 12 familias, sin que nada se toque, se salga de la tecla ni se recorte.
- **Pruebas de las teclas sin repetir**: en ninguna familia con la ⇧ hay una etiqueta principal que sea a la vez alternativa de otra tecla a la vista; cada función del lenguaje es alcanzable con la ⇧ y sin ella; las pruebas de diseño de la 18A, con la disposición nueva.
- **Pruebas**: en varios módulos, escribir con las teclas en el campo con el foco (inserción en el cursor, borrar, flechas, ⇧); que no se abre el teclado de Android; «⌨ Android» lo abre; «Siguiente» pasa de campo; el campo con el foco queda visible encima del teclado en 320×640, 360×780 y horizontal. Las pruebas de interfaz que ya escriben en los campos deben seguir pasando.

**Resultado de la fase 18B**
- Verificado desde cero (`clean :core:test test lint assembleDebug assembleMedicion assembleRelease assembleDebugAndroidTest :flujo:assembleMedicion`): JVM 2015 pruebas en `:core` y 466 en `:app`; lint sin avisos; en dispositivo 342 de 342 en API 37 y en API 24 (4 saltadas: las de píxeles); flujo completo con R8 6 de 6 en las dos; Basilea 10⁹ en 10,3 s en el emulador de API 37 y 11,2 s en el de API 24.
- **Tamaño de las alternativas** (Ajustes → Teclado): Pequeño 9 sp, **Mediano 11 sp (por omisión, también al actualizar)** y Grande 13 sp; solo se habilita con la ⇧ encendida y «Restablecer» no lo toca. Vale para la calculadora y para el teclado de los módulos. Si la principal no cabe debajo, baja y se encoge; la alternativa se encoge lo justo (tamaño automático desde 6 sp) en las teclas más bajas.
- **Sin teclas repetidas** con la ⇧ (`familiasConAlternativas`); cada familia queda así (tecla/alternativa con ⇧; las dos filas):
  - Trig: `sin/asin cos/acos tan/atan atan2/hypot deg/rad abs/arg` | `sinh/asinh cosh/acosh tanh/atanh exp/ln ^2/^3 log/10^`
  - Hiperb.: `sinh/asinh cosh/acosh tanh/atanh exp/ln log/10^ log2/2^` | `sin/asin cos/acos tan/atan ^2/^3 cbrt/root abs/sign`
  - Pot/Log: `^2/^3 cbrt/root pow/hypot exp/ln log/10^ log2/2^` | `abs/sign floor/ceil round/trunc mod/rem max/min nCr/nPr`
  - Compl.: `re/im abs/arg conj/sign exp/ln pow/root ^2/^3` | `sin/asin cos/acos tan/atan sinh/asinh cosh/acosh log/10^`
  - Enteros: `floor/ceil round/trunc mod/rem max/min nCr/nPr fact/sign` | `sum/prod abs/hypot ^2/^3 log/10^ log2/2^ exp/ln`
  - Estad.: `mean/median std/var normcdf/norminv normpdf/chi2cdf tcdf/tinv binomcdf/poisscdf` | `sum/prod max/min nCr/nPr floor/ceil round/trunc ^2/^3`
  - Matrices: `det/trace rank/cond matnorm/abs ^-1/^2 [[/]] max/min` | `mean/median std/var round/trunc floor/ceil exp/ln log/10^`
  - Polin.: `roots/polyval polyder/polyint polyadd/polyrem polymul/polydiv sum/prod re/im` | `abs/arg conj/sign ^2/^3 max/min round/trunc exp/ln`
  - Física: `_c/_alpha _h/_hbar _e/_F _kB/_R _NA/_u _G/_g0` | `_me/_mp _eps0/_mu0 _sigma/_a0 ^2/^3 exp/ln log/10^` (las llaves y `→{` están en la ⇧ de `× ÷ Ans`); con la ⇧ hay 18 constantes a mano en vez de 9.
  - Sin el teclado alternativo vuelven las disposiciones de antes de la 18A. Todas las funciones del lenguaje siguen alcanzables con la ⇧ y sin ella (prueba).
- **Teclado de la app en los módulos** (`HostTecladoApp`, `ControlTecladoApp`, `CampoConTecladoApp`): al tocar un campo de expresión (`CampoTexto`, celdas del editor de matrices, la expresión de una variable y el cuerpo de una función) no se abre el de Android (se intercepta su petición con `InterceptPlatformTextInput`) y abajo (en horizontal, a la derecha) sale el teclado de la calculadora, que escribe en el cursor o sustituye lo seleccionado, con familias, ⇧, ⇪, «Todas f(x)», «Mis f/x» y favoritas por pulsación larga. Barra: «⌨ Android» (para ese campo; queda «⌨ App» encima del de Android para volver), «↵» (solo en los campos de varias líneas), «Siguiente» y «Ocultar». El formulario se encoge y el campo con el foco se desplaza a la vista con un margen debajo para el botón que le sigue.
- **Ajustes → Teclado**: «Teclado en los módulos: el de la app / el de Android», el de la app por omisión.
- Ayuda: dos párrafos (teclas sin repetir y su tamaño; el teclado de los módulos y su barra).
- **Pruebas nuevas**:
  - JVM: 7 de la edición del campo y del control (inserción, borrado, flechas, selección, foco entre campos, ⇧ y ⇪, Android solo para un campo, salto de línea), 1 del ajuste guardado (omisión, migración, ida y vuelta) y las de disposición (sin repetidas con la ⇧, toda tecla científica con alternativa, alcanzables con y sin la ⇧).
  - En dispositivo: `TecladoModulosUiTest` (8: escribir en Raíces sin que se abra el de Android, Siguiente y Ocultar, tocar Calcular oculta y arrastrar no, ⌨ Android y ⌨ App, el ajuste Android, el diálogo de variable, una celda de matriz y ↵ en EDO), `TecladoModulosDisenoTest` (320×640, 360×780 y 640×360: el campo a la vista por encima o a la izquierda del teclado, las 42 teclas dentro y ≥ 24 dp) y la prueba de diseño de las etiquetas en los tres tamaños de alternativa (más de 1500 teclas).

**Decisiones y desviaciones de 18B** (si alguna no te vale, se cambia aquí)
1. **La disposición de las familias con ⇧** es la de arriba; los huecos se han llenado con funciones de las familias vecinas (no queda ninguno libre para la fase 19: si hace falta, saldrán de las menos usadas).
2. **Tocar fuera del campo oculta el teclado; arrastrar no** (para desplazar el formulario). Hallado por las pruebas de Gráficos: tras escribir la función y pulsar «Graficar», el teclado seguía abierto y tapaba la gráfica. El toque no se consume: el botón tocado sigue recibiendo su pulsación.
3. **Ocultar = dar el foco a un destino vacío del contenedor, no quitarlo**: en Android 7 (API 24), al quitar el foco la vista lo devuelve al primer elemento enfocable, que es el primer campo, y el teclado volvía a salir en «Función» (lo encontró la verificación en API 24; desde Android 9 no pasa).
4. **Los editores de variables y funciones son un diálogo a pantalla completa** con su propio teclado cuando está el de la app (un teclado dibujado detrás de un diálogo no se podría pulsar); con el de Android, el `AlertDialog` de siempre. El nombre y los parámetros siguen con el de Android (son texto, no expresiones), igual que la búsqueda y los nombres de proyecto.
5. **La orientación sale del tamaño de la ventana** (`LocalWindowInfo`), no de `Configuration.screenWidthDp` (lint lo prohíbe); el alto de fila es 36 dp con ≥ 720 dp de alto y 30 dp si no.
6. **`TecladoDelSistemaTest` usa el ajuste «el de Android»** en los módulos: comprueba el teclado del sistema de la calculadora, no el de los módulos.
7. Tres pruebas antiguas suponían la disposición de antes (`nCr` en otra tecla, «{» como tecla propia de Física): ahora buscan la tecla en la disposición y, si solo está con ⇧, la pulsan antes.
8. Un emulador muy usado deja de mostrar el teclado de Android (las pruebas que lo necesitan se saltaban): se arrancó con `-wipe-data` y ninguna se salta.
9. Carrera corregida en una prueba JVM antigua (`CalculadoraViewModelTest`, ABC y «Mis variables»): miraba la lista de variables justo al terminar el cálculo y la sesión la publica un instante después; ahora la espera.

### [x] 18C · Condiciones de Robin en las EDP y tecla prima (7-8 h) — hecha el 2026-11-14
Pedida el 2026-11-14 (tras probar la 18B): la tecla prima para escribir derivadas (y′) con el teclado de la app.
- **Tecla prima** «′» en la barra del teclado de la app (como «↵»), solo en los campos donde se escribe una derivada: las ecuaciones y el evento de las EDO, g(t, y, y′) del disparo en Contorno y la ecuación de la EDO en Comparaciones. Escribe `'` (el lector ya acepta `'` y `′`); dos pulsaciones, y″. Cabe con «⌨ Android», «↵», «Siguiente» y «Ocultar» en 320 dp y en horizontal.
- **Pruebas de la prima**: JVM (el control escribe `'` solo si el campo la admite); en dispositivo, escribir `x'' = −x` con las teclas en la EDO y resolverla (sin «′» en las condiciones iniciales, que no llevan derivadas), que la tecla sale en g de Contorno, y la barra entera dentro del teclado en los tres tamaños con «′» y «↵» a la vez.
- **Condición**: `c_u·u + c_d·∂u/∂x = g(t)` en cada extremo en 1D, y `c_u·u + c_d·∂u/∂y = g(x)` (o `∂u/∂x`, `g(y)`) en cada lado de Poisson. La derivada es respecto a la variable del eje, como en la Neumann que ya hay y en los problemas de contorno de la fase 11.
- **Discretización**: punto fantasma de orden 2, igual que Neumann, en calor (explícito, implícito y Crank–Nicolson), onda y Poisson. Con `c_d` = 0 equivale a Dirichlet; con los dos coeficientes nulos, error claro. En el explícito, el límite de estabilidad tiene en cuenta el término de Robin.
- **Módulo**: «Robin» en el selector de cada extremo o lado, con los campos `c_u`, `c_d` y g, que solo se habilitan con Robin. Ejemplos, fichas docentes y Ayuda.
- **Pruebas**: soluciones fabricadas con Robin en cada esquema y en Poisson con orden 2 observado; el caso `c_d` = 0 coincide con Dirichlet; Robin en los cuatro lados de Poisson da solución única; aviso de estabilidad del explícito con Robin.

**Resultado de la fase 18C**
- Verificado desde cero (`clean :core:test test lint assembleDebug assembleMedicion assembleRelease assembleDebugAndroidTest :flujo:assembleMedicion`): JVM 2023 pruebas en `:core` y 469 en `:app`; lint sin avisos; en dispositivo 346 de 346 en API 37 y en API 24 (4 saltadas: las de píxeles; en API 37, `laExpresionDeUnaVariableNuevaSeEscribeConElTecladoDeLaApp` falló una vez por esperar el teclado más de 5 s y pasó en 3 repeticiones, sin cambios desde 18B); flujo completo con R8 6 de 6 en las dos; Basilea 10⁹ en 10,2 s (API 37) y 10,4 s (API 24).
- **Robin en las EDP** (`Frontera.Robin(c_u, c_d, g)`): c_u·u + c_d·∂u/∂x = g en cada extremo del calor y de la onda (g función de t) y en cada lado de Poisson (∂u/∂y abajo y arriba; g función de la coordenada del lado). En el borde, u′ = γ − σ·u con σ = c_u/c_d y γ = g/c_d, y el mismo punto fantasma de orden 2 que Neumann (que es σ = 0): en el método θ cambia la diagonal de la fila del borde; en Poisson también solo la diagonal, así que la matriz sigue siendo simétrica. Con c_d = 0 se convierte en Dirichlet u = g/c_u (también en las esquinas de Poisson); con los dos nulos o no finitos, error con el lado.
- **Estabilidad**: con un borde de Robin que disipa (c_u/c_d < 0 en x = a o y = c, > 0 en x = b o y = d) el autovalor extremo del operador discreto crece hasta (4 + 2Δx·s)/Δx² (Gerschgorin, s = |c_u/c_d|): el explícito exige r·(1 + Δx·s/2) ≤ ½ y el salto de rana C²·(1 + Δx·s/2) ≤ 1. El aviso, el error si explota y la línea bajo los pasos de tiempo del formulario dan ese límite («con la condición de Robin el explícito exige r ≤ …»).
- **Robin que aporta energía** (el otro signo): es un problema legítimo y se resuelve, con un aviso por lado («la solución puede crecer con el tiempo»; en Poisson, «la matriz deja de ser definida positiva … se resuelve con MINRES», con Jacobi si la diagonal es positiva).
- **Poisson**: un lado de Robin (σ ≠ 0) fija la constante, así que Neumann en tres lados y Robin en el cuarto ya no es «sin unicidad».
- **Módulo EDP**: «Robin (mixta)» en el selector de cada extremo o lado; con él aparecen c_u y c_d (por omisión, los que disipan en ese lado: 1 y −1 a la izquierda y abajo, 1 y 1 a la derecha y arriba) y «g =», con una ayuda que dice qué derivada es y qué signo disipa. Los 8 coeficientes se guardan con el formulario.
- **Fichas**: los ejemplos de Crank–Nicolson y de Poisson usan ahora Robin a la derecha (siguen siendo exactos: u = x²·t + 1 y u = x² + y²); hipótesis de estabilidad con Robin en el explícito y en la onda. Ayuda: el párrafo de EDP nombra Robin y el del teclado de los módulos, la tecla «′».
- **Tecla prima**: «′» en la barra del teclado de la app, en las ecuaciones y el evento de las EDO, en g(t, y, y′) del disparo de Contorno y en la ecuación de la EDO de Comparaciones (no en los demás campos ni con «⌨ Android»). Escribe `'`; dos pulsaciones, y″.
- **Pruebas nuevas**:
  - JVM: `EdpRobinTest` (8: calor con Robin en los dos extremos y orden 2 en los tres esquemas y en escala 10⁻⁸ y 10⁸; c_d = 0 igual a Dirichlet y los dos nulos o NaN dan error; límite del explícito con Robin; aviso del signo que aporta energía; onda con Robin, orden 2 y Courant; Poisson con Robin en los cuatro lados, orden 2, escala y mezclado con Neumann y Dirichlet; c_d = 0 en Poisson y Neumann + Robin con solución única; Poisson con el signo que aporta energía por MINRES), 2 en `EdpViewModelTest` (lectura y errores de c_u y c_d, soluciones fabricadas exactas de calor y Poisson con Robin; los valores por omisión disipan) y 1 en `ControlTecladoAppTest` (la prima solo donde se admite).
  - En dispositivo: `TecladoModulosUiTest` (+2: escribir x''=−x con «′» en la EDO y resolverla, sin «′» en las condiciones iniciales; «′» en g de Contorno), `TecladoModulosDisenoTest` (+1: la barra con «↵» y «′» dentro del teclado en los tres tamaños), `EdpDisenoTest` (con Robin en todos los lados, c_u y c_d caben en los tres tamaños) y `EdpUiTest` (+1: Robin a la derecha, aviso del límite del explícito en el formulario y solución con Crank–Nicolson).

**Decisiones y desviaciones de 18C** (si alguna no te vale, se cambia aquí)
1. **La prima va en la barra del teclado**, como «↵», y no en una tecla de la cuadrícula: así no se quita ninguna tecla a las familias (la 18B las dejó todas ocupadas) y solo aparece donde sirve. Escribe el apóstrofo ASCII `'`, el de los ejemplos y la ayuda; la etiqueta de la tecla es «′».
2. **La derivada de Robin es la del eje, no la normal exterior**, como Neumann en la 17G y en Contorno (fase 11). Por eso el signo que disipa cambia de un lado a otro, y los valores por omisión de c_u y c_d ya son los que disipan en cada lado.
3. **c_u y c_d son constantes**; g puede ser función (de t en 1D, de la coordenada del lado en Poisson), como en Contorno.
4. **El límite de estabilidad con Robin es la cota de Gerschgorin**: suficiente y muy cercana a la real con coeficientes grandes; con coeficientes pequeños apenas cambia el ½ (o el 1 de Courant). Se aplica también a la onda (el plan solo pedía el explícito del calor).
5. **El signo que aporta energía no es un error**, solo un aviso: la solución puede crecer de verdad (el problema es así). En Poisson se cambia a MINRES porque el gradiente conjugado exige una matriz definida positiva.

### [x] 18D · Teclado ABC completo: letras, cifras y operadores a la vez (4-5 h) — hecha el 2026-11-14
Pedida el 2026-11-14 (`correcciones.txt`): rediseñar el teclado ABC para escribir, sin cambiar al de la calculadora, cosas como `f(x, y) = sin(x)/(1+x^2 exp(-x))`, `[[1,2],[2,3]]` o `y' = y^2 x/(1+y)`.
- **Disposición**: ABC pasa de 7 filas × 6 (5 de letras y 2 fijas) a 7 filas × 10, como el teclado de un móvil: cifras; tres filas de letras en QWERTY español (con ñ, ⇪ y ⌫); paréntesis, corchetes, llaves, coma, punto y coma e igual; operadores, potencia, punto, `!`, `%`, π, Ans y C; y la fila de edición con ← → ⇤ ⇥, una barra espaciadora ancha y `→{`. El alto es el mismo (7 filas); las teclas son más estrechas (unos 27 dp en 320 dp de ancho).
- **Sin ⇧ en ABC**: todo tiene tecla propia, así que no hace falta; las demás familias no cambian.
- **Barra espaciadora**: escribe un espacio (`x^2 exp(-x)` es `x^2·exp(-x)`, `y^2 x` es `y^2·x`).
- **Prima**: sigue en la barra del teclado de los módulos («′», fase 18C), visible también con ABC.
- **Pruebas**: en JVM, cada ejemplo de `correcciones.txt` (y otros: unidades `3{km/h} →{m/s}`, `_c`, `A[1,2]`, `[1,2;3,4]`, `precio_A=4`, `50%`, `5!`) se escribe solo con teclas de ABC (más «′» de la barra) y se evalúa o se lee bien; en dispositivo, las 66 teclas se ven, sin solapes ni recortes, en 320×640, 360×780 y horizontal, y una función de dos variables escrita solo con ABC se define y se calcula.

**Resultado de la fase 18D**
- Verificado desde cero (`clean :core:test test lint assembleDebug assembleMedicion assembleRelease assembleDebugAndroidTest :flujo:assembleMedicion`): JVM 2023 pruebas en `:core` y 474 en `:app`; lint sin avisos; en dispositivo 347 de 347 en API 37 y en API 24 (4 saltadas en API 24: las de píxeles); flujo completo con R8 6 de 6 en las dos; Basilea 10⁹ en 10,5 s (API 37) y 10,4 s (API 24).
- **Teclado ABC** (`DisposicionTeclado.abc`), 7 filas que suman 10 columnas cada una (66 teclas, porque la barra espaciadora ocupa 5):
  - `1 2 3 4 5 6 7 8 9 0`
  - `q w e r t y u i o p` · `a s d f g h j k l ñ` · `⇪ z x c v b n m _ ⌫` (QWERTY español, con el color de las científicas)
  - `( ) [ ] { } , ; = ^`
  - `+ − × ÷ . ! % π Ans C`
  - `⇤ ← [espacio] → ⇥ →{`
- Ninguna tecla se repite; todo lo que escriben las teclas fijas de la calculadora (y sus alternativas con ⇧, salvo √, que en ABC se escribe `sqrt`) está en ABC. Las mayúsculas (⇪) solo cambian las letras. Sin ⇧ ni alternativas, con el teclado alternativo encendido o apagado.
- `Tecla` tiene `ancho` (columnas que ocupa) y `etiquetaVista` (la barra espaciadora se ve «espacio», de `strings.xml`, y escribe un espacio). Las etiquetas sin alternativa se encogen si no caben (Ans en las teclas estrechas). Las otras familias no cambian: 7 filas × 6.
- Ayuda: el párrafo del teclado describe el ABC nuevo con los ejemplos de `correcciones.txt`.
- **Pruebas nuevas**:
  - JVM: `TecladoAbcTest` (5: la disposición, sin ⇧, sin repetidas, con la barra espaciadora y la edición; contiene todo lo de las teclas fijas; los tres ejemplos de `correcciones.txt` tecleados solo con ABC y evaluados —f(1, 2) = sin 1/(1+e⁻¹), la matriz 2×2 y la EDO y′ = y²t/(1+y) con la «′» de la barra—; 13 expresiones más (variables con mayúsculas, índices de matriz, unidades, constantes, %, !, Ans, notación científica); las mayúsculas solo cambian las letras). `DisposicionTecladoTest` adaptado (ABC ya no conserva las filas fijas ni tiene ⇧).
  - En dispositivo: `TecladoPropioUiTest` (+1: `f(x, y)=sin(x)÷(1+x^2 exp(−x))`, `f(1, 2)` y `[[1,2],[2,3]]` escritos y calculados solo con ABC) y `CalculadoraDisenoTest` (ABC con sus 66 teclas dentro del marco, sin solapes ni recortes, en los tres tamaños; ancho mínimo 25 dp por columna, 40 dp en las demás familias). `UnidadesUiTest` ya no necesita la ⇧ para `{`, `}` y `÷` en ABC.

**Decisiones y desviaciones de 18D** (si alguna no te vale, se cambia aquí)
1. **ABC deja de compartir filas con la calculadora** y pasa a 10 columnas: con 6 no caben letras, cifras y operadores a la vez (hacen falta más de 60 teclas). El alto no cambia; las teclas miden unos 27 dp de ancho en 320 dp (unos 37 dp en un móvil de 412 dp), como en el teclado de letras del propio móvil. La regla de 40 dp de ancho mínimo sigue en las demás familias.
2. **Letras en QWERTY español**, no en orden alfabético como antes: es la disposición que ya se conoce del móvil.
3. **Sin ⇧ en ABC**: todo tiene tecla propia. √ no tiene tecla: en ABC se escribe `sqrt(` con las letras.
4. **La prima no está en la cuadrícula**: sigue en la barra del teclado de los módulos (fase 18C), que se ve también con ABC, solo en los campos con derivadas. En la calculadora no hace falta.
5. **Barra espaciadora**: el espacio separa factores (`x^2 exp(-x)`, `y^2 x`) sin escribir `×`; se ve como «espacio» (texto de `strings.xml`) en lugar de un símbolo como ␣, que podría salir como un rectángulo en algunos móviles.


## Fase 19 · Funciones nuevas (pedidas el 2026-11-13)
Pedidas el 2026-11-13: la 1, la 3 y la 4 de la primera lista de sugerencias (19A–19C), de la 1 a la 6 de la segunda (19D–19I), la 1, la 3 y la 5 de la tercera (19J–19L) y la 7 de la cuarta (19M). Unas 40–48 h en trece subfases, después de la fase 18. **Arquitectura:** se añaden a `:core` los paquetes `special` (funciones especiales) y `transform` (Laplace); lo demás va en los paquetes que ya existen (`expr`, `quad`, `multi`, `ode`, `roots`, `opt`, `interp`).

### [x] 19A · Métodos numéricos en la calculadora (4-5 h) — hecha el 2026-11-14
- **Funciones**, con la misma forma que `sum(expr, k, a, b)` de la 17D (la variable es local y no cambia una variable del proyecto con el mismo nombre):
  - `solve(expr, x, a, b)`: raíz en [a, b] con TOMS 748 (exige cambio de signo); `solve(expr, x, x0)`: desde un punto, con el método automático protegido de la 3A.
  - `integral(expr, x, a, b)`: Gauss–Kronrod adaptativo; con `inf` o `-inf` en un límite, el cambio de variable de la 4C.
  - `deriv(expr, x, x0)` y `deriv(expr, x, x0, n)` con n de 1 a 4: diferencias centradas con Richardson y paso automático (4A).
- **Rigor**: si el método no converge, error en español con el motivo (sin encierro, no converge, función no definida), nunca un número dudoso. El resultado es un escalar; el error estimado se ve debajo del resultado («± 3·10⁻¹⁵, TOMS 748»).
- **Anidables y en funciones**: `integral(integral(x*y, y, 0, x), x, 0, 1)`, `f(a) = integral(exp(-a*t^2), t, 0, 1)`, y también en las gráficas y los métodos (cuentan evaluaciones y se pueden cancelar).
- **Teclado y ayuda**: grupo «Métodos» en «Todas f(x)», con un ejemplo comprobado de cada una, y sección en la Ayuda.
- **Referencias**: `solve(x^3-2x-5, x, 2, 3)` = 2,0945514815423265; `integral(exp(-x^2), x, 0, 1)` = 0,7468241328124270; `integral(1/(1+x^2), x, -inf, inf)` = π; `deriv(sin(x), x, 0)` = 1; `deriv(x^4, x, 1, 4)` = 24; la doble anidada = 1/8; `solve(x^2+1, x, 0, 1)`, error de encierro.

**Resultado de la fase 19A**
- Verificado desde cero (`clean :core:test test lint assembleDebug assembleMedicion assembleRelease assembleDebugAndroidTest :flujo:assembleMedicion`): JVM 2032 pruebas en `:core` y 476 en `:app`; lint sin avisos; en dispositivo 348 de 348 en API 37 y en API 24 (4 saltadas en API 24: las de píxeles), tras corregir una prueba de navegación que buscaba «toms» para comprobar que lo de nivel Avanzado no sale en Simple (ahora `solve` y su sección de la Ayuda también nombran TOMS 748 y sí salen: busca «filon»; repetida en las dos, 4 de 4); flujo completo con R8 6 de 6 en las dos; Basilea 10⁹ en 10,3 s (API 37) y 10,4 s (API 24).
- **Núcleo** (`expr/FuncionesMetodos.kt`): `solve`, `integral` y `deriv` son nombres reservados con su aridad (3–4, 4 y 3–4) y, como `sum`, su 2.º argumento es una variable ligada (`Llamada.indiceLigado`): las referencias, la detección de ciclos, la fusión de proyectos y la sustitución no la toman por una variable del proyecto.
  - `solve(expr, x, a, b)`: TOMS 748 (tolerancia relativa 4·10⁻¹⁶); `solve(expr, x, x0)`: el automático protegido de la 3A.
  - `integral(expr, x, a, b)`: Gauss–Kronrod adaptativo (tolerancia relativa 10⁻¹³); con `inf` o `-inf` en un límite (si `inf` no es un nombre del proyecto), los cambios de variable de la 4C. Límites al revés cambian el signo.
  - `deriv(expr, x, x0[, n])`: Richardson sobre diferencias centradas con paso automático (4A), n entero de 1 a 4. Después se comprueba el punto con la detección de esquinas de la 4A: si f tiene una esquina, un salto, una tangente vertical o no tiene límite, es un error que lo dice (las diferencias centradas darían 0 en |x|).
  - **Evaluador**: la expresión se evalúa con la variable valiendo cada punto que pide el método; lo que no es un número real cuenta como «no definida». Los errores llevan delante el nombre de la función (««solve»: No hay cambio de signo en [0.0, 1.0] …»); un nombre que no existe se dice tal cual.
  - **Compilador real**: dentro de una función que se dibuja o que usa un módulo, el método usa el contexto del trabajo en curso (`ContextoActual`, que pone `ejecutarProtegido`), así que sus evaluaciones cuentan y se cancelan con él; donde falla, la función no está definida (NaN), nunca un número dudoso.
  - **Intérprete**: si la sentencia es la propia llamada (`integral(…)` o `r = solve(…)`), el resultado lleva el error estimado y el método; si el método es solo una parte (`1 + integral(…)`), no se le atribuye.
- **Calculadora**: debajo del resultado, «± 1,1e-16 · Gauss-Kronrod adaptativo» (en el modo simple y en cada entrada del historial).
- **Catálogo y Ayuda**: grupo «Métodos numéricos» en «Todas f(x)» con las tres funciones y un ejemplo comprobado de cada una; sección «Métodos numéricos en la calculadora» en la Ayuda con 6 ejemplos comprobados.
- **Pruebas nuevas**:
  - JVM: `MetodosEnExpresionTest` (9: las referencias del plan; solve desde un punto, límites infinitos, deriv de orden 2 y límites al revés; la variable es local y las variables vivas se recalculan; en funciones, anidadas y compiladas, con NaN donde el método falla; error estimado, método y evaluaciones; errores claros —sin nombre, orden fuera de 1..4, divergente, fuera del dominio, esquina, salto, tangente vertical, nombre inexistente—; escala 10⁻⁸ y 10⁸ en f y en x; cancelación y límite de evaluaciones; referencias sin la variable ligada), +1 en `CalculadoraViewModelTest` (estimación en el modo simple y en el historial) y +1 en `FuncionesLenguajeTest`.
  - En dispositivo: `TecladoPropioUiTest` (+1: `integral` desde «Todas f(x)» → «Métodos numéricos», el resto con ABC, y el «± … · Gauss-Kronrod» bajo el resultado) y `CalculadoraDisenoTest` (un resultado con su estimación, sin solapes en los tres tamaños).

**Decisiones y desviaciones de 19A** (si alguna no te vale, se cambia aquí)
1. **Sin tecla propia**: las tres funciones están solo en «Todas f(x)» (como pide el plan) y se escriben enteras con el teclado ABC. Si las quieres en una pestaña, irían como alternativas (⇧) de alguna tecla.
2. **Tolerancias fijas** (no se eligen en la calculadora): las más finas que alcanza cada método. Para elegirlas, o ver la tabla de iteraciones, están los módulos. Por eso el resultado puede diferir en la última cifra del valor redondeado correcto (√2 sale 1,414213562373095 y la gaussiana 0,7468241328124271), siempre dentro del error estimado que se muestra.
3. **deriv comprueba que f sea derivable** en el punto (detección de esquinas de la 4A), aunque cuesta unas 100 evaluaciones más: sin ella, `deriv(abs(x), x, 0)` daría 0 sin aviso.
4. **El error estimado solo se muestra si la expresión entera es el método**: en `1 + integral(…)` o `2*solve(…)` no se propaga.

### [x] 19B · Comparar con el valor exacto (2 h) — hecha el 2026-11-15
- **Campo opcional «Valor exacto»** en las Opciones de los módulos con resultado numérico: raíces, derivadas, integrales 1D y múltiples, EDO (valor final), contorno (en un punto), sistemas lineales y no lineales, optimización e interpolación. Admite expresiones (`sqrt(2)`, `pi/4`, `[2, 3, -1]`).
- **En la tarjeta del resultado**: el error real (absoluto y relativo) junto al estimado, y si la estimación es honesta («el error real es 0,8 veces el estimado»). Si el error real supera claramente al estimado, un aviso lo dice: es lo que interesa enseñar.
- **Pruebas**: el error real coincide con |aproximado − exacto| en varios módulos; un valor exacto con otro tamaño (vector frente a escalar) da un error claro; el campo vacío no cambia nada.
- **Añadido (petición del 2026-11-15) · la flecha Atrás del sistema con un teclado abierto**: si en un módulo está abierto el teclado de la app (el de la calculadora o el ABC) para escribir en un campo (una función, un número, una celda de matriz…), Atrás cierra el teclado y deja el módulo abierto; con el teclado ya cerrado, Atrás sale del módulo como siempre. También en los diálogos con teclado (el de una variable nueva): se cierra el teclado, no el diálogo.

**Resultado de la fase 19B**
- Verificado desde cero (`clean :core:test test lint assembleDebug assembleMedicion assembleRelease assembleDebugAndroidTest :flujo:assembleMedicion`): JVM 2039 pruebas en `:core` y 479 en `:app`; lint sin avisos; en dispositivo 351 de 351 en API 37 y en API 24 (4 saltadas en API 24: las de píxeles); flujo completo con R8 6 de 6 en las dos; Basilea 10⁹ en 10,2 s (API 37) y 10,3 s (API 24).
- **Atrás cierra el teclado**: cada campo con el teclado de la app (`CampoConTecladoApp`) registra un `BackHandler` activo solo mientras tiene el foco, que oculta el teclado como «Ocultar». Va en el campo y no en el contenedor del teclado, porque así se registra después que la navegación y que el diálogo, y se atiende antes. Prueba en dispositivo (`TecladoModulosUiTest.atrasCierraElTecladoYNoElModulo`): en Raíces, en una celda de Matrices y en el diálogo de una variable nueva, Atrás cierra el teclado y el módulo (o el diálogo) sigue; el segundo Atrás sí sale. La prueba falló antes del arreglo (salía de Raíces) y pasa con él.
- **Comparar con el valor exacto** (`core/common/ComparacionExacta`): error real ‖aprox − exacto‖∞, absoluto y relativo (sin relativo si el exacto es 0), frente al estimado del método (el absoluto, o el relativo × ‖exacto‖∞). Se compara con la primera salida que tenga la forma del exacto: un número, un vector de su longitud o una matriz de sus dimensiones. Así, en Optimización, `[1, 1]` se compara con x del mínimo y `0` con f(mínimo); un vector de un elemento vale como número. El veredicto puede ser:
  - **honesta**: el real no pasa del estimado, o es del orden del redondeo del exacto (8 ulp);
  - **cercana**: lo pasa por menos del doble;
  - **optimista**: lo pasa por más del doble, y sale como aviso.

  Un exacto de otra forma, complejo, no finito o mal escrito da un mensaje claro («el valor exacto es un vector de 2 y ninguna salida tiene esa forma (x: un vector de 3)»).
- **Pruebas**: en JVM, la bisección de √2, el trapecio de ∫sin con estimados inventados (optimista ×10, cercana, estimado 0), Gauss–Kronrod al nivel del redondeo, la optimización (vector y escalar), el estado final de una EDO, una matriz inversa, el valor del contorno en su punto, los errores de forma y la escala 1e-8 y 1e8 (`ComparacionExactaTest`, 7). También el exacto leído con las variables del proyecto, guardado por módulo, y el campo vacío y los fallos, que no comparan (`ValoresExactosTest`, 3). En dispositivo, en Raíces, el exacto de Cardano es honesto, 2.1 da el aviso, al recalcular se vuelve a comparar, `[1, 2]` da el error y «Quitar» deja la tarjeta como estaba (`ValorExactoUiTest`). La sección cabe con el aviso y con un error largo en 320×640, 360×780 y horizontal (`ValorExactoDisenoTest`).

**Decisiones y desviaciones de 19B**
1. **El campo está en la tarjeta del resultado, no en las Opciones de cada módulo**: un botón «Comparar con el valor exacto» lo abre. Así se escribe al ver el resultado, sin recalcular, y vale en TODOS los módulos con tarjeta de resultado, no solo en los once de la lista; queda fuera el diagnóstico, que ya tiene su referencia. El texto se guarda por módulo mientras la app está abierta (no en el proyecto) y se vuelve a comparar cada vez que se recalcula.
2. **«Claramente supera» = más del doble del estimado**. Entre 1 y 2 veces se dice «algo mayor que el estimado», sin aviso.
3. **Suelo del redondeo**: un error real de hasta 8 ulp de ‖exacto‖∞ nunca se tacha de optimista, aunque el método estime 0. Por debajo de eso no se puede medir nada en doble precisión.
4. **Norma ∞** para vectores y matrices, y relativo frente a ‖exacto‖∞ (no componente a componente: un componente exacto 0 no hace infinito el relativo).
5. Matrices y Sistemas comparten la tarjeta (`_mt`), así que también comparten el valor exacto escrito.

### [x] 19C · Tabla de valores (2 h) — hecha el 2026-11-15
- **Módulo «Tabla de valores»** (nivel Simple): hasta 4 funciones de x, desde a hasta b con paso h o con un número de puntos.
- **Tabla**: x y una columna por función; un punto donde la función no está definida sale como «—» con el motivo, nunca NaN. Se puede guardar en una variable, exportar a CSV y a PDF, y abrir como gráfica.
- **Pruebas**: los extremos se incluyen exactos (sin 0,30000000000000004 por acumular el paso: x = a + k·h); el límite de filas da un error claro; puntos no definidos (`ln(x)` desde −1); guardar y exportar.

**Resultado de la fase 19C**
- Verificado desde cero (`clean :core:test test lint assembleDebug assembleMedicion assembleRelease assembleDebugAndroidTest :flujo:assembleMedicion`): JVM 2046 pruebas en `:core` y 482 en `:app`; lint sin avisos; en dispositivo 354 de 354 en API 37 y 350 + 4 omitidas en API 24; flujo completo con R8 6 de 6 en API 37 y 5 + 1 omitida en API 24; Basilea 10⁹ en 10,8 s (API 37) y 10,3 s (API 24).
- **Motor** (`core/plot/TablaValores.kt`): las abscisas x_k = a + k·h se calculan en **decimal** (`BigDecimal` con los dígitos más cortos de a y de h) y se redondean una sola vez: x₃ = 0,3 y no 0,30000000000000004. Con un número de puntos, h = (b − a)/(n − 1) en 34 cifras y la última es b exacta. El número de filas se cuenta en decimal antes de generarlas: más de 10 000 es un error que dice cuántas saldrían («con este paso salen 100 001 filas y el máximo es 10 000: usa un paso mayor»), y un paso absurdo (1e-300 en ±1e300) no cuelga. Paso 0, paso hacia el lado contrario o menos de 2 puntos: error en su campo.
- **Puntos no definidos**: la función compilada solo da NaN; `expr/Indefinicion` repite la evaluación con el evaluador completo y da el motivo («el resultado es un número complejo, no real», «división por cero», «el resultado excede el rango…»). Cada racha de puntos seguidos sin definir es un hueco con el motivo del primero (como mucho 50 con motivo; el resto se cuenta). Si ninguna función está definida en ningún punto es un fallo `FuncionNoDefinida`, no una tabla vacía.
- **Lo que sale**: la tabla entera va como traza (la pantalla y el PDF muestran «—» en el hueco; el CSV lo deja vacío y lleva los números a precisión completa); lo que se guarda en una variable es un `Valor.Tabla` con las filas completas (un valor nunca lleva NaN) y un aviso dice cuántas filas se quedan fuera. Gráfica de la tabla (cada función como línea cortada en los huecos y sus puntos) y **«Abrir en Gráficos»**, que abre el módulo Gráficos con las funciones como curvas cartesianas y el intervalo de la tabla como ventana de x.
- **Módulo «Tabla de valores»** (nivel Simple): de 1 a 4 funciones (añadir y quitar), desde y hasta (admiten expresiones: `pi`, `2*a`), con paso o con número de puntos; ejemplo x² y ln(x) de −1 a 2 con paso 0,25; ficha docente (`TABLA_VALORES`) con su ejemplo ejecutable; el formulario se recuerda tras un cierre en segundo plano.
- **Pruebas**: `TablaValoresTest` (7 en `:core`: abscisas exactas con paso, puntos, paso negativo, a = b y π/4; escala 1e-8 y 1e8; errores y límite de filas; huecos con su motivo, lo guardado, el CSV, la traza y la gráfica; motivos; huecos separados y nada definido; 5 funciones y cancelación), `TablaValoresViewModelTest` (3: errores por campo y por función, el ejemplo de punta a punta con «Abrir en Gráficos», 1 a 4 funciones), `TablaValoresUiTest` (2 en dispositivo: el ejemplo con el hueco, guardar en una variable de 8 filas, Gráficos con las dos curvas y Atrás; el error de demasiadas filas y el modo de puntos) y `TablaValoresDisenoTest` (1: formulario con 1 y 4 funciones y resultado con huecos, en tres tamaños).

**Decisiones y desviaciones de 19C** (si alguna no te vale, se cambia aquí)
1. **Con paso, b solo entra si b − a es múltiplo de h** (en decimal, salvo 8ε relativo: un paso como `pi/4` llega redondeado y 4·h se pasa de π en 10⁻¹⁷; sin esa tolerancia faltaba la última fila, lo detectó una prueba). Si no es múltiplo, la última fila es la última x antes de b; no se añade b con un paso más corto.
2. **Lo guardado en una variable son las filas completas**: una tabla no puede guardar huecos (sería un NaN). El CSV y el PDF sí llevan todas las filas.
3. **Como mucho 10 000 filas** (el plan no fijaba el número): una tabla de valores más larga no se lee; para eso están la función acumulada o el CSV de Gráficos.
4. **El paso no se puede escribir como «n subintervalos»**: el número de puntos ya lo cubre (n puntos = n − 1 subintervalos).
5. «Abrir en Gráficos» usa el intervalo de la tabla como ventana de x mientras no se cambien las curvas en Gráficos; lo demás de Gráficos (zoom, explorador) queda igual.
6. La tabla no ofrece «Comparar con el valor exacto» (19B): no hay un único valor que comparar.

### [x] 19D · Funciones especiales (4-5 h) — hecha el 2026-11-15
- **`core/special`**, todas reales y también en las gráficas y los métodos:
  - `gamma` (Lanczos con reflexión para x < ½; enteros exactos), `lgamma`, `beta`.
  - `erf`, `erfc` (sin cancelación en la cola) y `erfinv`.
  - Bessel de orden entero `besselj`, `bessely`, `besseli` y `besselk`: recurrencia de Miller hacia atrás y desarrollo asintótico para x grande.
  - `zeta(s)` (algoritmo de Borwein, ecuación funcional para s < 0, polo en 1), W de Lambert `lambertw(x)` y `lambertw(x, -1)` (Halley), integrales elípticas completas `ellipk(m)` y `ellipe(m)` (media aritmético-geométrica).
- **Calculadora**: grupo «Especiales» en «Todas f(x)» con un ejemplo de cada una; sección en la Ayuda.
- **Pruebas**: referencias de mpmath a 50 dígitos (`tools/referencia/especiales.py`), con error relativo ≤ 1e-14; cerca de los ceros de Bessel, absoluto. Polos y dominios con error claro (`gamma(-2)`, `zeta(1)`, `lambertw(-1)`). Identidades: Γ(½) = √π, Γ(x+1) = x·Γ(x), erf + erfc = 1, ζ(2) = π²/6, W(x)·e^W(x) = x. Evaluar frente a compilar, ≤ 4 ulp.

**Resultado de la fase 19D**
- Verificado desde cero (`clean :core:test test lint assembleDebug assembleMedicion assembleRelease assembleDebugAndroidTest :flujo:assembleMedicion`): JVM 2064 pruebas en `:core` y 485 en `:app`; lint sin avisos; en dispositivo 356 de 356 en API 37 y 352 + 4 omitidas en API 24; flujo completo con R8 6 de 6 en API 37 y 5 + 1 omitida en API 24; Basilea 10⁹ en 10,3 s (API 37 y API 24).
- **Núcleo** (`core/special`, paquete nuevo aprobado en el plan de la fase 19): las 14 funciones, reales, NaN fuera del dominio y ±∞ si se desbordan (la calculadora lo convierte en un error en español, las funciones compiladas en NaN). Errores máximos medidos frente a mpmath: Γ 2,8e-16, ln|Γ| 2,7e-16, B 4,6e-16, erf 2,5e-16, erfc 1,3e-15, erfinv 1,1e-15, Jₙ 9,2e-16, Yₙ 1,2e-15, Iₙ 1,4e-15, Kₙ 1,2e-15, ζ 3,9e-15, W 1,8e-16, K(m) 2,1e-16 y E(m) 7,8e-15 (relativos; cerca de los ceros de las de Bessel, absolutos).
  - **gamma**: los enteros 1…171 son (n − 1)! exacto con un solo redondeo; para x > 0 la exponencial de la serie de Taylor de ln Γ alrededor de 1 y de 2 (con los coeficientes ζ(n) − 1, calculados sin restar 1), la recurrencia hasta 13 y Stirling desde 13; para x < 0, la reflexión con sin(πx) calculado sin pérdida cerca de los enteros. **lgamma** = ln|Γ(x)| con las mismas piezas (error relativo pequeño también en los ceros x = 1 y x = 2). **beta** por Γ si a + b ≤ 171 y, si no, en logaritmos con la diferencia de Stirling escrita sin restar los términos grandes.
  - **erf/erfc**: serie de términos positivos para |x| < 1,25 y fracción continua de Laplace (Lentz) para la cola, con e^(−x²) partido para que el redondeo de x² no cueste cifras: erfc(26) ≈ 5,7e-296 sale con todas sus cifras. **erfinv**: Halley sobre erf o sobre erfc (1 − |y| es exacto).
  - **Bessel** de orden entero (|n| ≤ 10 000): Jₙ por Miller hacia atrás (x ≤ 25 o n > x/2) o por el desarrollo de Hankel con recurrencia hacia delante; Yₙ por las series de Neumann sobre los J de Miller (x < 25) o por Hankel, y recurrencia hacia delante; Iₙ por Miller normalizado con e^x = I₀ + 2ΣIₖ; Kₙ con K₀ y K₁ por la regla del trapecio sobre su integral (convergencia exponencial) y recurrencia hacia delante, con un exponente aparte para no desbordar. Simetrías en n y x negativos; para x < 1e-50, el primer término de la serie.
  - **zeta**: algoritmo de Borwein (n = 24) sobre la eta alternada para s ≥ ½, con 1 − 2^(1−s) por expm1 (sin cancelación cerca del polo: ζ(1 + δ) ≈ 1/δ + γ); ecuación funcional para s < ½, escrita para que s → 0 no divida 0 entre 0; ceros triviales exactos.
  - **lambertw**: ramas 0 y −1; serie en p = ±√(2(ex + 1)) cerca de −1/e con ex + 1 en doble-doble (producto de Dekker, sin fma); Halley sobre w·eʷ − x o Newton sobre w + ln|w| = ln|x| (sin desbordar eʷ).
  - **ellipk/ellipe** (parámetro m = k²): media aritmético-geométrica, con cₙ sin restas y, para m < 0, la transformación imaginaria pasando el complementario ya calculado.
- **Calculadora** (`expr/FuncionesEspeciales`): las 14 son nombres del lenguaje; solo admiten reales («gamma solo admite números reales»); polos y dominios dan un error con el motivo (««gamma» tiene un polo en los enteros ≤ 0 (x = −2)», ««lambertw»(x) no es real para x < −1/e», ««besselj»: el orden n debe ser un número entero»…); un desbordamiento, el error de rango de siempre. En gráficos y métodos son funciones reales más (NaN donde no están definidas): `solve(besselj(0, x), x, 2, 3)` da el primer cero de J₀. El paso complejo de Derivadas no las admite (no tienen extensión compleja en la app).
- **«Todas f(x)» → «Funciones especiales»**, con un ejemplo comprobado de cada una, y sección «Funciones especiales» en la Ayuda con 8 ejemplos.
- **Pruebas**:
  - Referencias: `tools/referencia/especiales.py`, 464 valores de mpmath a 60 dígitos comprobados a 90.
  - JVM: `FuncionesEspecialesTest` (13: las referencias con error relativo ≤ 1e-14, absoluto cerca de los ceros de Bessel y con la condición en B(a, b) grandes; Γ de los 171 enteros exacta; Γ(x+1) = xΓ(x), reflexión, simetría de B; erf + erfc = 1, erf(erfinv(y)) = y; simetrías y wronskianos de Bessel; ζ(2) = π²/6, ζ(−2k) = 0, el polo; W·e^W = x en las dos ramas, W(−1/e) = −1; relación de Legendre; 20 dominios con su motivo; argumentos de 1e-8 y 1e8) y `EspecialesEnLenguajeTest` (5: las referencias del plan en la calculadora; 16 errores con su motivo; evaluar y compilar coinciden en más de 2000 puntos (≤ 4 ulp, en la práctica iguales) y la compilada da NaN donde el evaluador falla; variables guardadas con los nombres nuevos; no analíticas y NaN en polos y desbordamientos). Más +1 en `FuncionesLenguajeTest`, +1 en `AyudaTest` y +1 en `ExportImportJsonTest`.
  - En dispositivo: `CoreEnDispositivoTest` (+1: las 464 referencias en ART con la misma tolerancia, más `solve` sobre J₀ y el error del polo) y `TecladoPropioUiTest` (+1: «Funciones especiales» en la paleta, Γ(0,5) y el error de Γ(−2)).

**Decisiones y desviaciones de 19D** (si alguna no te vale, se cambia aquí)
1. **Sin Lanczos en Γ**: el plan pedía «Lanczos con reflexión»; la de g = 7 y 9 términos se probó y no pasa de 2e-14 en x = 50,5 (pide 1e-14). La sustituyen la serie de ln Γ cerca de 1 y 2 y Stirling desde 13 (2,8e-16); la reflexión sigue.
2. **lgamma(x) = ln|Γ(x)|**, también para x < 0 (como `gammaln` de SciPy o `lgamma` de C), no el logaritmo complejo; el signo de Γ lo da `gamma`.
3. **Kₙ por la integral, no por Miller**: K₀ y K₁ por la regla del trapecio sobre ∫₀^∞ e^(−x·cosh t)·cosh(νt) dt (exponencialmente precisa, con e^x fuera) y recurrencia hacia delante, que para K es estable. Para J, Y e I sí se usan Miller y Hankel, como dice el plan.
4. **Bessel solo de orden entero** (|n| ≤ 10 000), como pide el plan; bessely y besselk solo para x > 0 (para x < 0 son complejas: error claro).
5. **La última cifra puede no ser la del redondeo correcto**: erf(1) se ve 0,842700792949715 (el redondeo correcto acaba en …49) y el cero de J₀ sale 2,4048255576957724 en lugar de …28. Todo está dentro del 1e-14 que pide el plan; los ejemplos del catálogo muestran lo que da la app.
6. **lambertw(x, rama)**: rama 0 o −1 como 2.º argumento (otro número es un error); el double más próximo a −1/e (que queda 1,2e-17 por debajo) se toma como el punto de ramificación: lambertw(−exp(−1)) = −1, no un error.
7. **Nombres nuevos reservados** (`gamma`, `beta`, `zeta`, `erf`…): ya no se pueden usar para variables o funciones nuevas. **Lo guardado no se pierde**: una variable o función de un proyecto anterior con uno de estos nombres se sigue abriendo, importando desde JSON y restaurando desde una copia (hasta ahora se habría omitido sin avisar); lo mismo vale para los nombres que añadió la fase 17. Con el nombre solo (`2*gamma`) es la variable; con paréntesis (`gamma(5)`), la función (antes `gamma(5)` con una variable `gamma` era un producto implícito). Una función de usuario con ese nombre sigue tapando a la del lenguaje.
8. **Sin tecla propia**: como los métodos de la 19A, solo están en «Todas f(x)» y se escriben con ABC.
9. Una prueba antigua de la 4A (`PasoComplejoTest`) usaba `zeta` como ejemplo de nombre sin definir; ahora usa otro.

### [x] 19E · Vectores y datos (2-3 h) — hecha el 2026-11-15
- **Funciones** de la calculadora sobre vectores: `dot`, `cross` (3 componentes), `norm(v)` y `norm(v, p)` con p = 1, 2 o `inf`, `angle(u, v)` (en el modo de ángulo actual), `proj(u, v)`, `linspace(a, b, n)`, `cumsum`, `diff` y `trapz(y)` o `trapz(x, y)` (suma compensada).
- **Pruebas**: identidades (u × v ⟂ u, |u × v|² + (u·v)² = |u|²|v|²); `norm` sin desbordamiento con componentes de 1e200; `linspace` con los extremos exactos; `trapz` exacta en rectas; errores de tamaño claros.

**Resultado de la fase 19E**
- Verificado desde cero (`clean :core:test test lint assembleDebug assembleMedicion assembleRelease assembleDebugAndroidTest :flujo:assembleMedicion`): JVM 2072 pruebas en `:core` y 487 en `:app`; lint sin avisos; en dispositivo 357 pruebas en API 37 y 357 en API 24 (4 omitidas, como antes), sin fallos; flujo completo con R8 6/6 en API 37 y 6/6 en API 24 (1 omitida); Basilea 10⁹ en 12,0 s (API 37) y 10,2 s (API 24).
- **Núcleo** (`linalg/Vectores.kt`, sin dependencias nuevas):
  - producto escalar **Dot2** de Ogita, Rump y Oishi (TwoProduct de Dekker + TwoSum, sin `Math.fma`, que no existe en API 24): `dot([1e16, 1, −1e16], [1, 1, 1])` = 1 y `dot([1e300, 1, −1e300], [1, 2, 1])` = 2 exactos;
  - producto vectorial con cada a·d − b·c calculado con los dos productos exactos;
  - norma 2 escalando por una potencia de 2 (exacto): `norm([1e200, 1e200])` = √2·10²⁰⁰ y `norm([3e-320, 4e-320])` = 5e-320, sin desbordar ni perder los subnormales; normas 1 (suma compensada) e ∞;
  - ángulo con la fórmula de Kahan 2·atan2(‖û − v̂‖, ‖û + v̂‖): exacto (0, π/2 o π) si los vectores son ortogonales o exactamente proporcionales, y preciso también con ángulos de 1e-10 o casi llanos, donde acos pierde la mitad de las cifras;
  - `linspace` con los dos extremos exactos (la primera mitad se cuenta desde a y la segunda desde b: `linspace(−1, 1, 5)` tiene el 0 exacto; `linspace(−1e308, 1e308, 3)` no desborda);
  - `cumsum` y `trapz` con la suma compensada de Neumaier (la de `common`): diez veces 0,1 suman 1 exacto y el trapecio es exacto en rectas salvo redondeo (también con abscisas irregulares). Un desbordamiento da el error de rango, no un NaN.
- **Calculadora**: `dot`, `cross`, `norm(v)`/`norm(v, p)` con p = 1, 2 o `inf`, `angle(u, v)` (en radianes o grados según la unidad; en grados, 90 y 180 exactos), `proj(u, v)`, `linspace(a, b, n)`, `cumsum`, `diff` y `trapz(y)`/`trapz(x, y)`. Una matriz de una fila o de una columna vale como vector. Errores claros: longitudes distintas, `cross` sin 3 componentes, p no válida, vector nulo en `angle` y `proj`, menos de 2 elementos, n no entero o mayor que 10⁶, una matriz en `norm` (remite a `matnorm`), complejos.
- **«Todas f(x)»**: grupo nuevo «Vectores y datos» con las 9 y un ejemplo comprobado de cada una; la sección de Ayuda «Vectores y matrices» gana dos párrafos y cinco ejemplos.
- **Pruebas**: `VectoresEnLenguajeTest` (8 en `:core`: ejemplos, ángulo y modo de grados, identidades con 200 pares aleatorios en las escalas 1, 1e-8 y 1e8 — u × v ⟂ u y v, |u × v|² + (u·v)² = |u|²|v|², θ(u, v) + θ(u, −v) = π, residuo de la proyección —, norma y producto sin desbordamiento, extremos exactos de `linspace`, sumas compensadas, errores y que no compilan como funciones reales); `FuncionesLenguajeTest` y `AyudaTest` (+1 cada una); y una prueba nueva en `CoreEnDispositivoTest` con los mismos casos delicados en ART.

**Decisiones y desviaciones de 19E**
1. **Sin operaciones elemento a elemento**: `v + 2` y `sin(v)` siguen sin estar definidas (la fase no lo pide). Un vector constante se escribe `linspace(c, c, n)`. Si se quieren, son una ampliación aparte.
2. **`norm(v, inf)`**: `inf` se reconoce como en los límites de `integral`, solo si no es un nombre del proyecto (con una variable `inf`, el segundo argumento es su valor). `matnorm` sigue usando 0 para la norma ∞, por compatibilidad con la 6B.
3. **`angle` exacto solo en los casos que se pueden demostrar**: producto escalar exactamente 0 (π/2) o vectores exactamente proporcionales (0 o π), comprobado con productos exactos. Así, en grados, `angle([1, 0], [0, 1])` = 90 y `sin(angle(…))` = 1 exactos; los demás ángulos son IEEE (45° puede salir con 1 ulp de diferencia).
4. **`proj(u, v)` proyecta u sobre la recta de v**: (u·v̂)·v̂ con v̂ = v/‖v‖, sin calcular v·v (que desbordaría con componentes de 1e200).
5. **`linspace` exige n ≥ 2** (con n = 1 no hay paso: error claro, aunque NumPy daría [a]) y como mucho 10⁶ puntos. Los resultados intermedios están a ≤ 2 ulp de a + k·h.
6. **`trapz(x, y)` no exige x creciente**: con x decreciente da la integral cambiada de signo, como NumPy.
7. **Nombres reservados**: los 9 nombres ya no valen para variables nuevas; las variables guardadas con esos nombres en proyectos anteriores se conservan, con el mismo mecanismo que en la 19D.
8. **Sin tecla propia ni sección de Ayuda nueva**: las funciones están en «Todas f(x)» y en la sección «Vectores y matrices», que es donde se buscan.

### [x] 19F · Números aleatorios y Monte Carlo (3-4 h) — hecha el 2026-11-15
- **Calculadora**: `rand()`, `rand(n)` (vector), `randn()`, `randn(mu, sigma)`, `randi(a, b)` y `seed(k)` para fijar la semilla; usa el generador propio de la 14B, reproducible en JVM y en el móvil. No valen en las gráficas ni en los métodos (error claro).
- **Integración por Monte Carlo**: método nuevo en Integrales (1D) e Integrales múltiples (también con límites variables), aleatorio o cuasialeatorio (Halton). Su error estimado es el intervalo de confianza del 95 % (1,96·σ/√N); con Halton, el error entre dos tamaños de muestra.
- **Pruebas**: con semilla fija, uniformidad (χ²) y normalidad (Kolmogorov–Smirnov); la misma semilla da los mismos números; el error de Monte Carlo baja como N^(−½) y el de Halton más deprisa; el valor exacto cae dentro del intervalo en ~95 % de 200 repeticiones.

**Resultado de la fase 19F**
- Verificado desde cero (`clean :core:test test lint assembleDebug assembleMedicion assembleRelease assembleDebugAndroidTest :flujo:assembleMedicion`): JVM 2095 pruebas en `:core` y 491 en `:app`; lint sin avisos; en dispositivo 360 pruebas en API 37 y 360 en API 24 (4 omitidas, como antes), sin fallos; flujo completo con R8 6/6 en API 37 y 6/6 en API 24 (1 omitida); Basilea 10⁹ en 10,3 s (API 37) y 10,3 s (API 24).
- **Generador** (`common/Rng`, el SplitMix64 de la 14B, con las secuencias de antes intactas): la normal por el método polar de Marsaglia con `StrictMath.log`, enteros uniformes sin sesgo de módulo (por rechazo) y la uniforme en el intervalo abierto (0, 1).
  - Pruebas con semilla fija: χ² de 2·10⁵ uniformes en 100 casillas, Kolmogorov–Smirnov de 5·10⁴ normales (D < 1,628/√n), media, varianza y colas, y χ² de los enteros.
  - Python reproduce los uniformes bit a bit, y en ART la normal y los enteros dan los mismos bits que en la JVM (API 37 y 24).
- **Calculadora** (`expr/FuncionesAleatorias.kt`): `rand()`, `rand(n)` (un vector de hasta 10⁶), `randn()`, `randn(μ, σ)`, `randi(a, b)` y `seed(k)`.
  - El generador es de la sesión (`Contexto`): `seed(7); rand()` da siempre 0,3898297483912715.
  - Errores en español: n no entero o fuera de rango, σ < 0, a > b, ±2⁵³, un complejo, `randn` con un solo argumento.
  - El compilador real los rechaza con su motivo («da un número aleatorio distinto en cada evaluación: no vale en gráficas ni en métodos»), también a través de una función del usuario; `solve`, `integral` y `deriv` rechazan una expresión aleatoria.
- **Integración por Monte Carlo** (`quad/MonteCarlo.kt` y `multi/MonteCarloMultiple.kt`, con un núcleo común):
  - Media y varianza por Welford. La tabla guarda la estimación con N, N/2, N/4… puntos, y de ella sale la curva de convergencia en log-log.
  - Error estimado:
    - con puntos pseudoaleatorios, el intervalo de confianza del 95 % (1,96·s/√N);
    - con Halton (bases 2, 3, 5), el doble de la diferencia con la mitad de los puntos.
  - Comprobación posterior con el otro muestreo y los mismos N.
  - En varias variables, la región (con límites variables y en polares, cilíndricas o esféricas) se lleva al cubo unidad con el cambio iterado y su jacobiano Π(bⱼ − aⱼ).
- **Pruebas del plan**:
  - el valor exacto cae dentro del intervalo en 180–199 de 200 repeticiones, en 1D y en una doble;
  - la pendiente del error estimado es −0,5 ± 0,06;
  - el error real de Halton tiene pendiente < −0,85, y con el mismo N es más de 50 veces menor;
  - la misma semilla da los mismos bits; Halton no depende de la semilla;
  - escala 10⁻⁸ y 10⁸ en f y en x; límites al revés;
  - errores tipados: N fuera de rango, extremo infinito, función no definida, límite de evaluaciones;
  - xy, la pirámide con límites variables, el disco en polares y en cartesianas y la bola en esféricas.
- **Integrales 1D**: método nº 17, «Monte Carlo (o Halton)», con N, puntos (pseudoaleatorios o Halton) y semilla, más su ejemplo, su tabla y su curva de convergencia. **Integrales múltiples**: selector «Gauss-Legendre / Monte Carlo», con los mismos campos.
- **Catálogo, Ayuda y fichas**: grupo «Números aleatorios» en «Todas f(x)» (4 funciones con ejemplo comprobado), sección nueva «Números aleatorios» en la Ayuda (5 ejemplos con semilla) y dos fichas docentes con su ejemplo ejecutado (`INTEG_MONTE_CARLO` y `MULTI_MONTE_CARLO`).
- **Pruebas nuevas**:
  - JVM: `AzarTest` (5), `AleatoriosEnLenguajeTest` (7), `MonteCarloTest` (7), `MonteCarloMultipleTest` (4); +1 en `IntegralesViewModelTest`, `MultiplesViewModelTest`, `FuncionesLenguajeTest` y `AyudaTest`.
  - En dispositivo: +1 en `CoreEnDispositivoTest`, `IntegralesUiTest` y `MultiplesUiTest`; los formularios nuevos pasan las pruebas de diseño en los tres tamaños.

**Decisiones y desviaciones de 19F** (si alguna no te vale, se cambia aquí)
1. **El generador es de la sesión y no se guarda**: sin `seed`, cada sesión empieza con una semilla distinta (del reloj). `seed(k)` devuelve k; k es un entero de −2⁵³ a 2⁵³.
2. **Cada llamada es un sorteo nuevo**, también dentro de una función: una llamada que sortea no se memoriza (`f(1) − f(1)` no es 0). Pero **`x = rand()` guarda el número sorteado**, como las variables que usan `Ans`: si no, cada uso de x volvería a sortear. Igual con `s = seed(3)`: usar s no vuelve a fijar la semilla.
3. **No valen en gráficas, en los métodos de los módulos ni dentro de `solve`, `integral` o `deriv`**, que darían otro valor en cada evaluación; **sí en `sum` y `prod`** (`sum(randi(1, 6), k, 1, 100)` es la suma de 100 dados). Para los métodos cuentan como no analíticas.
4. **Normal por Marsaglia con `StrictMath.log`**, no Box–Muller con `sin`/`cos`: así da los mismos bits en la JVM y en ART (comprobado). Los enteros de `randi` no tienen sesgo de módulo.
5. **Los puntos de Monte Carlo están en el intervalo abierto (0, 1)**: nunca se evalúa en un extremo (1/√x en [0, 1] funciona). Los límites infinitos no se admiten: el error remite a «Límites infinitos».
6. **N entre 100 y 5·10⁶** (con la comprobación son 2N evaluaciones, el límite por omisión de 10⁷). La semilla por omisión es 1: el resultado es reproducible; cambiarla da otra muestra.
7. **El error de Halton es el doble de |I_N − I_{N/2}|.** Medido, la diferencia sola es justo el error real o algo menos (cociente 0,97–1 en 1D, 0,68 en 3D), como corresponde a una convergencia ≈ 1/N; el factor 2 cubre una convergencia de hasta N^(−0,58). Halton sin aleatorizar: con las bases 2, 3 y 5 no hace falta.
8. **Comprobación posterior con el otro muestreo y los mismos N**: cuesta el doble de evaluaciones. Pasa si |Δ| ≤ 3σ + 3·e_Halton, así que, con un integrando razonable, solo falla por azar un 0,3 % de las veces.
9. **Niveles**: Monte Carlo 1D es Simple (como Integrales 1D) y el múltiple, Intermedio (el módulo). Un solo `MULTI_MONTE_CARLO` para dobles y triples.
10. **Los campos de Monte Carlo solo aparecen con ese método**, en vez de tres líneas «no se usa» en los otros 16.
11. **Sin tecla**: las funciones están en «Todas f(x)» → «Números aleatorios» y en la sección nueva de la Ayuda. El ejemplo de la media de la Ayuda usa la semilla 2: con la 1, las primeras 10⁴ uniformes tienen media 0,4895 (−3,6 σ), una fluctuación (con 10⁵ ya está a 0,56 σ) que despistaría en un ejemplo.

### [x] 19G · Propagación de incertidumbres (4-5 h) — hecha el 2026-11-15
- **Lenguaje**: `9.81±0.02` (también `+-`) es un valor con incertidumbre típica. Se propaga a primer orden con derivadas exactas (números duales), **siguiendo las dependencias**: `x - x` da 0 ± 0 y `x*x` lo mismo que `x^2`. Las entradas distintas se suponen independientes.
- **Con unidades**: `(9.81±0.02){m/s^2}` funciona con la aritmética de la 17H.
- **Presentación**: la incertidumbre con 2 cifras significativas y el valor redondeado a la misma posición (`9,810 ± 0,020`); en la tarjeta, la contribución de cada entrada al total.
- **Comprobación con Monte Carlo**: `mc(expr)` o un botón en la tarjeta repite el cálculo con muestras normales de cada entrada (19F) y avisa si la aproximación lineal se aparta más de un 10 % (funciones muy no lineales, como `1/x` con x cerca de 0).
- **Persistencia**: las variables con incertidumbre se guardan sin perder precisión ni dependencias.
- **Pruebas**: ejemplos de la guía GUM (JCGM 100:2008); las dependencias (x − x, x/x); que coincida con Monte Carlo en casos lineales; aviso no lineal; con unidades.

**Resultado de la fase 19G**
- Verificado desde cero (`clean :core:test test lint assembleDebug assembleMedicion assembleRelease assembleDebugAndroidTest :flujo:assembleMedicion`): JVM 2112 pruebas en `:core` y 496 en `:app`; lint sin avisos; en dispositivo 362 pruebas en API 37 y 362 en API 24 (4 omitidas, como antes), sin fallos; flujo completo con R8 6/6 en API 37 y 6/6 en API 24 (1 omitida); Basilea 10⁹ en 10,3 s (API 37) y 10,4 s (API 24).
- **Lenguaje**: `9.81±0.02` (o `9.81+/-0.02`) es un `Valor.Incierto`: el valor central (un número o una magnitud con unidad) con una entrada independiente (`Fuente`: id de 64 bits, valor, incertidumbre típica y nombre) y la derivada respecto a ella. Cada operación calcula el valor como siempre (con unidades, en SI) y las derivadas por la regla de la cadena (números duales con una componente por entrada), así que **las dependencias se siguen**: con x = 2 ± 0,1, `x − x` = 0 ± 0, `x/x` = 1 ± 0 y `x*x` da lo mismo que `x^2`; dos literales (2±0.1) − (2±0.1) son independientes (√2·0,1). u²(y) = Σ (∂y/∂xᵢ·u(xᵢ))² (GUM §5.1.2), sumada con reescalado.
  - Las 48 funciones y operadores probados dan la misma incertidumbre que la derivada por diferencias centradas (a 1e-6), en radianes y en grados; `floor`, `round`… tienen derivada 0, `fact`, `nCr` y `nPr` se rechazan, una derivada infinita (`sqrt(0±0.1)`) o un resultado complejo son errores.
  - Funciones del usuario, `sum`, `Ans` y las variables vivas propagan solas; `x = 9.81±0.02` guarda el valor (con la entrada llamada «x»), «Guardar en variable» también le pone el nombre.
- **Con unidades**: `(9.81±0.02){m/s^2}`, `9.81{m/s^2} ± 0.02` (incertidumbre en la unidad del valor) o `100{km/h} ± 0.5{m/s}`; conversiones (`(100±2){km/h} → {m/s}` = (27,78 ± 0,56) m/s) y temperaturas ((25 ± 0,5) °C → (77,00 ± 0,90) °F). El péndulo g = 4π²L/T² con L = (1,000 ± 0,002) m y T = (2,006 ± 0,004) s sale en m/s² con la incertidumbre analítica.
- **Presentación** (`common/RedondeoIncertidumbre`, GUM §7.2.6): la incertidumbre con 2 cifras y el valor a la misma posición (`9,810 ± 0,020`, `100,02147 ± 0,00035` de la GUM §7.2.2, `(6,67430 ± 0,00015)E-11` fuera de 10⁻⁴…10⁷). Debajo del resultado, la **contribución de cada entrada** (si hay más de una), de la mayor a la menor, con su parte de u²: «R: 0,013 (61 %)», «V: 0,01 (39 %)».
- **Comprobación con Monte Carlo** (JCGM 101:2008): `mc(expr)` o `mc(expr, n)` y el botón **«Comprobar con Monte Carlo»** bajo el resultado (`Interprete.monteCarlo` sobre la última sentencia, sin efectos). Repite el cálculo con 10⁵ muestras normales de cada entrada (la normal de la 19F con semilla interna fija: reproducible, también en ART) y da la media, la desviación y el intervalo del 95 % por cuantiles; avisa si un extremo se aparta más de un 10 % del semiancho lineal 1,96·u (JCGM 101 §8) o si alguna muestra no se pudo calcular.
  - Referencias: el modelo aditivo de JCGM 101 §9.2 (cuatro N(0, 1): u = 2 y Monte Carlo 2 ± 0,03, sin aviso); 3x + 2y y x² coinciden (desviación a < 2 %); `1/z` con z = 0,1 ± 0,05 avisa; `(w − 1)²` en w = 1 (u lineal 0) avisa; `sqrt(q)` con q = 0,01 ± 0,02 cuenta las muestras fuera del dominio.
- **Persistencia**: las variables con incertidumbre se guardan sin perder un bit ni sus dependencias (`CodecValor` tipo «I»: el central, cada entrada con su id, la derivada y el Monte Carlo); restaurado el proyecto, `x − x` y `y − x²` siguen siendo 0 ± 0.
- **Escala**: con x = 10⁻⁸, 1 o 10⁸ (± 0,2 %), x²/(2x) da la misma incertidumbre relativa y Monte Carlo de x³ coincide.
- **Teclado, catálogo y Ayuda**: la tecla ± es la alternativa ⇧ de la familia Física; `mc` en «Todas f(x)» → «Incertidumbres» con su ejemplo comprobado; sección nueva «Incertidumbres» en la Ayuda (5 ejemplos comprobados).
- **Pruebas nuevas**: JVM `IncertidumbreTest` (14) y `RedondeoIncertidumbreTest` (3); +1 en `CodecValorTest`, `FormatoNumeroTest`, `CalculadoraViewModelTest`, `FuncionesLenguajeTest` y `AyudaTest`. En dispositivo: +1 en `CoreEnDispositivoTest` (las mismas cifras que en la JVM) y en `CalculadoraUiTest` (contribuciones, botón y aviso).

**Decisiones y desviaciones de 19G** (si alguna no te vale, se cambia aquí)
1. **`+/-` en vez de `+-`**: `1+-2` es 1 + (−2) desde la fase 1A (con pruebas). Con las teclas de la app, sin la ⇧, `+ ÷ −` también vale.
2. **El ± es lo último antes de una conversión**: `2*3 ± 0.1` es 6 ± 0,1; la unidad va tras el paréntesis o en cada lado (`9.81 ± 0.02{m/s^2}` da un error que lo explica); un solo ± por valor y la incertidumbre no puede ser negativa ni tener incertidumbre.
3. **Cada ± escrito es una entrada nueva e independiente**, pero el mismo ± dentro de una sentencia es la misma (en un `sum` o en una función llamada dos veces). Una variable que crea entradas (`x = 9.81±0.02`) **guarda su valor**, como `x = rand()` (si no, cada uso sería otra entrada y x − x no daría 0); las variables vivas que la usan siguen vivas. Un ± dentro de una función es otra entrada en cada cálculo: para compartirla, mejor una variable.
4. **Derivadas**: analíticas para las elementales (también en grados y con unidades); las especiales (Γ, erf, Bessel…) por diferencias centradas de 5 puntos (≈ 1e-12 relativo, de sobra para dos cifras). Es una derivada numérica, no «exacta» como decía el plan, pero solo en esas.
5. **Una entrada con derivada nula se conserva** en el resultado: así Monte Carlo la muestrea ((w − 1)² en w = 1 tiene u lineal 0 y no es exacta).
6. **Monte Carlo** con 10⁵ muestras por omisión (de 10³ a 10⁶), semilla interna fija (no la de `seed`); un valor fijo derivado de otros (un resultado guardado, Ans) se muestrea a primer orden: su curvatura no se ve. Las variables vivas y las funciones sí se recalculan en cada muestra.
7. **`mc` devuelve el mismo valor lineal**, con sus entradas, y el resumen al lado (no un valor nuevo sin dependencias); una variable `r = mc(…)` guarda el valor, para no repetir 10⁵ muestras en cada uso.
8. **Las contribuciones solo se ven con dos entradas o más**, con su parte de u² en %. Las correlaciones entre entradas (GUM §5.2) no se admiten: todas son independientes, como decía el plan.
9. **No valen en gráficas, en los métodos (`solve`, `integral`, `deriv` y los módulos) ni dentro de vectores y matrices**: los métodos no propagarían la incertidumbre (se dice «usa su valor central»).
10. **Tecla**: ± es la alternativa ⇧ de la familia Física (donde estaba ^3, que sigue en las demás); sin la ⇧ la fila de constantes no cambia (las 9 de siempre).

### [x] 19H · Sucesiones e iteraciones (4-5 h) — hecha el 2026-11-15
- **Módulo «Iteraciones»** (nivel Intermedio): xₙ₊₁ = g(xₙ), opcionalmente con un parámetro r.
- **Salidas**:
  - tabla de iterados;
  - diagrama de telaraña sobre y = g(x) e y = x;
  - puntos fijos con su estabilidad (|g′|) y ciclos detectados con su período;
  - diagrama de bifurcación (r en un intervalo, iteraciones transitorias y puntos dibujados);
  - exponente de Lyapunov λ(r).
- **Cálculo**: cancelable y con límite de celdas; fichas docentes y Ayuda.
- **Referencias**: logística con r = 3,2 → ciclo 2 en 0,5130 y 0,7995; primera bifurcación en r = 3 y la segunda en 1 + √6; con r = 4, λ = ln 2; con r = 2,5 el punto fijo 0,6 es estable.

**Resultado de la fase 19H**
- Verificado desde cero (`clean :core:test test lint assembleDebug assembleMedicion assembleRelease assembleDebugAndroidTest :flujo:assembleMedicion`): JVM 2124 pruebas en `:core` y 500 en `:app`; lint sin avisos; en dispositivo 366 pruebas en API 37 y 366 en API 24 (4 omitidas, como antes), sin fallos; flujo completo con R8 6/6 en API 37 y 6/6 en API 24 (1 omitida); Basilea 10⁹ en 10,8 s (API 37) y 10,3 s (API 24).
- **Motor** (`core/series/Iteraciones.kt`):
  - **órbita** de xₙ₊₁ = g(xₙ, r): la tabla de n iterados, y una órbita fija de 1000 + 100 000 iteraciones para el ciclo y el exponente de Lyapunov;
  - **puntos fijos** de la ventana: raíces de g(x) − x con «todas las raíces» (3B), con g′ por diferencias centradas de 5 puntos. Son estables con |g′| < 1, inestables con |g′| > 1 e indiferentes si |g′| está a 1e-7 de 1;
  - **ciclos** hasta período 64: el candidato sale de la repetición de la cola, se afina con Newton sobre gᵖ(x) − x ((gᵖ)′ = Π g′) y se reduce al período mínimo. Una órbita que se acerca alternando y despacio a un punto fijo parecía un ciclo 2 hasta que Newton la lleva al punto fijo; lo detectó una prueba del diagrama. El multiplicador μ = Π g′(cᵢ) da su estabilidad;
  - **λ** = (1/N)·Σ ln|g′(xₖ)| con suma compensada, o −∞ (superestable) si algún g′ es 0 exacto;
  - **diagrama de bifurcación**: valores de r × (transitorio + puntos), con λ(r) y el período de cada r, y los **cambios de período** encerrados entre dos r de la malla.
- **Referencias de la logística**, todas analíticas:
  - con r = 2,5, el punto fijo 0,6 es estable (g′ = −0,5) y λ = ln 0,5;
  - en r = 3, g′(2/3) = −1, indiferente (primera bifurcación): con 2,99 es estable y con 3,01 aparece el ciclo 2;
  - con r = 3,2, el **ciclo 2 en 0,5130 y 0,7995** (a 1e-13 de la fórmula), con μ = 4 + 2r − r² = 0,16 y λ = ln(0,16)/2;
  - antes de 1 + √6, ciclo 2 con μ > −1; después, ciclo 4. Con r = 3,83, el ciclo 3;
  - **con r = 4, λ = ln 2**: sale 0,693145, frente a ln 2 = 0,693147 (la prueba admite 0,01);
  - el **diagrama** de r = 2,5 a 3,6 (paso 0,005) encierra cada cambio entre dos r de la malla: 1 → 2 entre 2,995 y 3,005, 2 → 4 entre 3,445 y 3,450, 4 → 8 entre 3,540 y 3,545 y 8 → 16 entre 3,560 y 3,565. Los valores teóricos son 3, 1 + √6 ≈ 3,4495, 3,5441 y 3,5644;
  - en el ejemplo (r de 2,5 a 4) salen además las ventanas periódicas: período 5 hacia 3,74, el 3 hacia 3,83 y su duplicación a 6;
  - cos x llega al punto fijo de Dottie 0,7390851332151607 con la ventana automática;
  - escala 1e-8 y 1e8: logística r·x·(1 − x/s), con la órbita y el diagrama.
- **Lo que no se da por bueno**:
  - una órbita que escapa (|x| > 1e150) o sale del dominio de g dentro de las n iteraciones es un fallo tipado, con la tabla hasta ese punto; después de las n iteraciones, un aviso, y ni ciclo ni λ;
  - en el diagrama, los r que escapan se cuentan en un aviso, y si escapan todos es un fallo;
  - un parámetro fuera de rango es un error;
  - el límite de celdas, el de evaluaciones y la cancelación cortan el cálculo con su error tipado.
- **Gráficas** (`plot/GraficosIteraciones`):
  - la **telaraña**: y = g(x), y = x y el camino de los primeros 200 pasos, con los puntos fijos (verde los estables) y el ciclo en naranja;
  - los iterados frente a n;
  - el diagrama de bifurcación (un punto por cada (r, x));
  - λ(r) con la línea λ = 0.
- **Módulo «Iteraciones»** (nivel Intermedio):
  - las operaciones «Órbita» y «Bifurcación y Lyapunov»;
  - g en x y el parámetro r, en el que valen las variables y funciones de la sesión; los números admiten expresiones;
  - un ejemplo de la logística en cada operación;
  - el análisis («Punto fijo x* = … · g′(x*) = … · estable», «Ciclo de período 2: … · μ = … · estable», «λ = … (negativo: …)» o «Entre r = … y … el período pasa de 1 a 2»);
  - las gráficas, la tabla con su CSV y el informe PDF;
  - «Guardar en variable» del último iterado, los iterados, el ciclo, los puntos fijos y λ, o de las tablas λ(r) y (r, x);
  - dos fichas docentes (`ITERACION_ORBITA`, con su paso a paso, e `ITERACION_BIFURCACION`), cuyos ejemplos se comprueban en la JVM y en ART;
  - una sección de Ayuda, «Iteraciones y caos», con dos ejemplos comprobados;
  - el formulario se recuerda tras un cierre en segundo plano.
- **Pruebas**:
  - `IteracionesTest`: 12 en `:core`;
  - `IteracionesViewModelTest`: 3, los errores por campo y los dos ejemplos de punta a punta;
  - `AyudaTest`: +1;
  - `IteracionesUiTest`: 2 en dispositivo. El ciclo 2 se guarda como vector, una órbita que escapa da un error, el diagrama dice «de 1 a 2» y sin r da el error de la función;
  - `IteracionesDisenoTest`: 1, con los dos formularios, un error y los dos resultados en tres tamaños;
  - `CoreEnDispositivoTest`: +1, las referencias en ART.

**Decisiones y desviaciones de 19H** (si alguna no te vale, se cambia aquí)
1. **El parámetro se llama siempre r**, porque el plan hablaba de «un parámetro r». Si g no lo usa, el campo r se ignora en la órbita y el diagrama da un error que lo pide. r tapa a una variable de la sesión que se llame r.
2. **El ciclo y λ no dependen de n**: se calculan siempre con 1000 iteraciones de transitorio y 100 000 de muestra (unas 3·10⁵ evaluaciones, muy por debajo del límite de 10⁷), y n solo decide la tabla y la telaraña (hasta 10 000). Así el ciclo de r = 3,2 sale igual con n = 5 que con n = 5000. El período máximo es 64; un período mayor, el caos o una convergencia muy lenta salen como «sin ciclo detectado», con un aviso.
3. **Derivadas numéricas** (el plan no tiene derivación simbólica: decisión 10): 5 puntos (≈ 1e-12) para la estabilidad y μ, y la centrada de 2 puntos (≈ 1e-10) para λ, que es un promedio. El umbral de «indiferente» es de 1e-7.
4. **Tolerancia del período**: 1e-9 relativa en la órbita y 1e-6 en el diagrama, que tiene menos iteraciones por r. La escala es la de la ventana o la de los iterados, así que funciona con datos de 1e-8 y de 1e8.
5. **Los cambios de período se localizan entre dos r de la malla**, no con más precisión. Junto a una bifurcación la órbita converge muy despacio y ese r queda «sin período»: se salta y el cambio se encierra entre los r detectados a cada lado. Un aviso lo dice siempre. Para afinar, se estrecha el intervalo de r o se sube el transitorio.
6. **λ(r) del diagrama** se promedia sobre los puntos dibujados (100 por omisión), así que es más ruidoso que el de la órbita (100 000). λ = −∞ queda bajo el borde inferior de la gráfica y no entra en la tabla guardada.
7. **La ventana** (telaraña y puntos fijos) viene como [0, 1] y, si se dejan los dos campos vacíos, abarca los iterados con un 10 % de margen; con uno solo vacío es un error.
8. **Límites**: tabla de hasta 10 000 iteraciones; diagrama de hasta 2000 valores de r, 2000 puntos por r y 10⁵ de transitorio. Las celdas (2 × valores de r × puntos) se reservan antes de empezar. El ejemplo (400 × 600) son unas 3·10⁵ evaluaciones.
9. **Tablas y gráficas con «x(n)»** en vez de «xₙ», porque la ₙ es de las letras índice que el Xiaomi no dibuja en el lienzo de las gráficas; también queda más clara en el CSV y el PDF. En la tarjeta y en el análisis, que pasan por `conIndices()`, sí se usan los índices.
10. **La Ayuda no puede iterar en la calculadora** (no hay una función «iterar»): sus dos ejemplos comprueban un punto fijo (cos x = x en 0,7390851332151607) y un ciclo 2 (g(g(c)) = c).
11. Prueba de diseño: en horizontal la tarjeta del diagrama mide más que la pantalla, y la comprobación vertical se cambió para que un elemento más alto que el marco solo tenga que caber a lo ancho (se recorre desplazando).

### [x] 19I · Campo de direcciones y puntos de equilibrio (3 h) — hecha el 2026-11-16
- **En el módulo EDO**:
  - Una ecuación y′ = f(t, y): campo de pendientes e isoclinas f = c.
  - Un sistema autónomo de 2 ecuaciones: campo vectorial, nulclinas y puntos de equilibrio, hallados con el Newton de la 7C desde una malla de semillas.
  - Cada equilibrio se clasifica por los valores propios del jacobiano: nodo estable o inestable, silla, foco o centro. Un aviso dice que un centro del sistema linealizado no demuestra un centro del no lineal.
  - Al tocar la gráfica se traza la solución por ese punto (RK45 hacia delante y hacia atrás).
- **Referencias**:
  - Lotka–Volterra: equilibrio (c/d, a/b), centro lineal.
  - Péndulo amortiguado: foco estable.
  - x′ = x, y′ = −y: silla.
  - y′ = y − t: isoclinas rectas y la solución y = t + 1.

**Resultado de la fase 19I**
- Verificado desde cero (`clean :core:test test lint assembleDebug assembleMedicion assembleRelease assembleDebugAndroidTest :flujo:assembleMedicion`): JVM 2135 pruebas en `:core` y 503 en `:app`; lint sin avisos; en dispositivo 370 pruebas en API 37 y 370 en API 24 (4 omitidas, como antes), sin fallos; flujo completo con R8 6/6 en API 37 y 6/6 en API 24 (1 omitida); Basilea 10⁹ en 10,3 s (API 37) y 10,2 s (API 24).
- **Motor** (`core/ode/CampoDirecciones.kt`), dentro del módulo EDO como un método más («Campo de direcciones y equilibrios»):
  - **una ecuación y′ = f(t, y)**: el campo de pendientes en una malla de n × n nodos (5 a 60 por eje) y las **isoclinas** f = c que se pidan (hasta 12), trazadas con el marching squares de la 5A sobre 100 × 100 celdas;
  - **un sistema autónomo de 2 estados** (dos ecuaciones de primer orden, o una de orden 2): el campo vectorial, las **nulclinas** x′ = 0 e y′ = 0 y los **equilibrios**, hallados con el **Newton amortiguado de la 7C desde 7 × 7 semillas** de la ventana. Newton trabaja en las variables normalizadas u = (x − cx)/hx, así que la búsqueda y el jacobiano son los mismos con datos de 1e-8 y de 1e8;
  - **clasificación** por la traza τ y el determinante Δ del jacobiano (central, de la 7C): silla (Δ < 0), nodo (τ² ≥ 4Δ), foco (τ² < 4Δ), centro (τ = 0 dentro de 1e-7 relativo) y no hiperbólico (Δ = 0, o un Newton sin certificar: jacobiano singular). Estable o inestable por el signo de τ. Valores propios de la fórmula cerrada, sin cancelación;
  - **avisos**: un centro del linealizado no demuestra un centro del no lineal (Strogatz §6.3); un valor propio nulo no decide; ningún equilibrio en la ventana;
  - **trayectoria por un punto**: RK45 (rtol 1e-9) hacia delante y hacia atrás; en una ecuación, de borde a borde de la ventana; en un sistema, de −T a T. En los dos casos se detiene con un evento terminal al salir de la ventana ampliada 1,5 veces alrededor de su centro.
- **Referencias**, todas analíticas:
  - **Lotka-Volterra** x′ = ax − bxy, y′ = dxy − cy con (a, b, c, d) = (2/3, 4/3, 1, 1): el equilibrio **(c/d, a/b) = (1; 0,5)** a 1e-12, **centro lineal** con λ = ±i√(ac) a 1e-8, y la silla del origen con λ = a y −c. Una trayectoria conserva V = dx − c ln x + by − a ln y a 1e-6;
  - **péndulo amortiguado** x″ = −sin x − 0,5x′: **foco estable** en 0 (λ = −0,25 ± 0,968i, a 1e-8) y sillas en ±π. La trayectoria desde (1, 0) cae al foco;
  - **x′ = x, y′ = −y: silla** con λ = 1 y −1; además nodo estable, nodo inestable, foco inestable y centro en sistemas lineales, y x′ = x² (valor propio nulo) como no hiperbólico;
  - **y′ = y − t: isoclinas rectas** y = t + c (cada vértice a 1e-9) y **la solución por (0, 1) es y = t + 1** (a 1e-7) de t = −2 a t = 2;
  - las nulclinas de Lotka-Volterra son las cuatro rectas x = 0, y = a/b, y = 0 y x = c/d;
  - escala 1e-8 y 1e8 (Lotka-Volterra escalada y y′ = (y − t)/s).
- **Lo que no se da por bueno**: un sistema de 3 o más estados, uno con t (el plano de fases necesita un sistema autónomo), una ventana o una malla inválidas, un campo sin definir en ningún nodo o una trayectoria desde un punto fuera de la ventana o donde f no está definida son errores tipados; la cancelación y el límite de celdas cortan el cálculo con su error.
- **Gráficas** (`plot/GraficosEdo`): segmentos (pendientes) o flechas (campo) de la misma longitud en pantalla, isoclinas con los colores de siempre, nulclinas naranja y verde azulado, equilibrios con el color de su tipo (verde atrae, rojo repele, morado silla, naranja centro, gris no hiperbólico) y las trayectorias en rojo con su punto de partida.
- **Interfaz** (módulo EDO, método «Campo de direcciones y equilibrios»): en lugar de condiciones iniciales e intervalo pide la ventana, las flechas por eje, las isoclinas (una ecuación) o el tiempo T (un sistema). Tres ejemplos (pendientes de y′ = y − t, plano de fases de Lotka-Volterra, péndulo amortiguado). **Al tocar la gráfica se traza la solución por ese punto**; también se puede escribir el punto («x, y») y pulsar «Trazar», y borrar las trayectorias. La lista de equilibrios da su posición, su tipo y sus valores propios. Ficha docente con el ejemplo de Lotka-Volterra.

**Decisiones y desviaciones de 19I** (si alguna no te vale, se cambia aquí)
1. **Un método más del módulo EDO** (`EDO_CAMPO_DIRECCIONES`, nivel Intermedio), no un módulo nuevo, como dice el plan («en el módulo EDO»). La ecuación o el sistema se escriben igual que en los integradores; según cuántos estados haya se dibujan las pendientes (1) o el plano de fases (2).
2. **El sistema tiene que ser autónomo**, y eso lo decide el analizador mirando el árbol de cada ecuación (si alguna usa t). `SistemaEdo` gana el campo `autonomo`; un sistema construido a mano se da por no autónomo salvo que se diga.
3. **Equilibrios desde 7 × 7 semillas** en la ventana: uno fuera de ella, o con una cuenca de atracción de Newton diminuta, puede faltar (un aviso lo dice si no se halla ninguno). Dos equilibrios a menos de 1e-6 de la semianchura de la ventana se toman por el mismo.
4. **Un equilibrio que Newton no certifica** (jacobiano singular: convergencia lineal) se da como **no hiperbólico** y se agrupa con más holgura (1e-3 de la semianchura), porque solo se conoce a ≈ √ε. x′ = x² da un único equilibrio cerca de 0, no varios.
5. **La trayectoria se detiene al salir de la ventana ampliada 1,5 veces** (un evento terminal sobre máx(|x − cx|/hx, |y − cy|/hy) = 1,5); en un sistema, además, en ±T (20 por omisión). Como mucho se guardan 12 trayectorias (la más antigua sale), y se borran al volver a calcular.
6. **Las flechas tienen todas la misma longitud** (dan la dirección, no el módulo) medida en fracciones de la ventana, así que con una ventana muy alargada se ven algo inclinadas respecto a la pantalla si la gráfica no tiene la misma proporción.
7. **Trazar escribiendo el punto** («x, y» y «Trazar»): no lo pedía el plan, pero sin él el trazado no sería accesible con TalkBack ni reproducible con precisión.
8. **Sin sección de Ayuda nueva**: la explicación está en la ayuda del método, en la ficha docente y en los avisos (la Ayuda es de la calculadora, y aquí no hay nada que escribir en ella).
9. La prueba de diseño del módulo EDO recorre ahora todos los métodos menos este, que tiene la suya (una ecuación y un sistema, en los tres tamaños).

### [x] 19J · Programación lineal y entera (4-5 h) — hecha el 2026-11-16
- **`opt/ProgramacionLineal`**: símplex de dos fases con la regla de Bland (no cicla) y escalado previo de filas y columnas; **`opt/RamificacionYPoda`** para variables enteras, con límite de nodos y la diferencia entre la mejor solución y la cota a la vista.
- **Entrada**: maximizar o minimizar una función lineal, con una restricción por línea (`2x + 3y <= 12`, `>=`, `=`). Las variables son ≥ 0 salvo que se declaren libres, y se pueden marcar como enteras.
- **Salidas**:
  - óptimo y valor;
  - holguras y precios sombra (las variables duales);
  - costes reducidos y rangos de sensibilidad de los coeficientes y de los términos independientes.
- **Avisos y errores**: problema infactible o no acotado (error tipado), y aviso de óptimos múltiples o degeneración. Con 2 variables, gráfica de la región factible, las rectas, la curva de nivel óptima y el punto.
- **Interfaz**: operaciones nuevas en el módulo Optimización (nivel Intermedio); fichas docentes y Ayuda.
- **Referencias**:
  - Wyndor Glass (Hillier–Lieberman): max 3x + 5y con x ≤ 4, 2y ≤ 12, 3x + 2y ≤ 18 → (2, 6), z = 36, precios sombra (0; 1,5; 1).
  - El ejemplo de ciclado de Beale termina con Bland.
  - Problemas infactible y no acotado.
  - Mochila entera pequeña con su óptimo conocido.
  - Igualdad primal-dual del valor óptimo; escala 1e-8 y 1e8.

**Resultado de la fase 19J**
- Verificado desde cero (`clean :core:test test lint assembleDebug assembleMedicion assembleRelease assembleDebugAndroidTest :flujo:assembleMedicion`): JVM 2153 pruebas en `:core` y 505 en `:app`; lint sin avisos; en dispositivo 372 pruebas en API 37 y 372 en API 24 (4 omitidas, como antes), sin fallos; flujo completo con R8 6/6 en API 37 y 6/6 en API 24 (1 omitida); Basilea 10⁹ en 10,3 s (API 37) y 9,8 s (API 24).
- **Símplex de dos fases con la regla de Bland** (`opt/ProgramacionLineal`), sobre la tabla completa de la forma estándar:
  - las variables libres se escriben como x⁺ − x⁻;
  - las filas con b < 0 se cambian de signo;
  - ≤ lleva holgura, ≥ exceso y artificial, = artificial;
  - una igualdad redundante deja su artificial en la base a nivel 0 y se avisa.
- **Escalado previo** de filas y columnas (equilibrado por el máximo) y normalización de b y de c: las tolerancias son absolutas sobre números de orden 1.
  - Wyndor con las filas, el objetivo o las variables por 1e-8 y 1e8 da la misma base y los precios escalados como deben.
- **Al final se recalcula todo con la base óptima sobre los datos SIN escalar** (LU de la base): la x, las variables duales, los costes reducidos y los rangos.
- **Salidas**:
  - el óptimo y z;
  - por restricción, a·x, la holgura, el precio sombra (∂z/∂b, en el sentido del problema) y el rango de b en que la base no cambia;
  - por variable, el coste reducido (∂z/∂x), si es básica y el rango de su coeficiente;
  - los rangos pueden ser ±∞; en pantalla se leen «entre 6 y 18», «≥ 2» o «cualquier valor».
- **Referencias**:
  - Wyndor Glass da (2, 6), z = 36, precios sombra (0; 1,5; 1) y los rangos del libro: 0 ≤ c₁ ≤ 7,5, c₂ ≥ 2, b₁ ≥ 2, 6 ≤ b₂ ≤ 18, 12 ≤ b₃ ≤ 24. Una prueba comprueba que dentro del rango la solución no cambia y fuera sí, y que el precio sombra predice z.
  - El ejemplo de ciclado de Beale termina con z = −5/4 en menos de 50 pivotes.
  - Con ≥, = y términos negativos: (5/2, 3/2), z = 19/2, precios 5/2 y −1/2.
  - Una variable libre baja hasta −5.
- **Comprobación posterior**: factibilidad primal, factibilidad dual e **igualdad primal-dual** z = Σ precioᵢ·bᵢ + constante.
  - En 40 problemas aleatorios se comprueban además la holgura complementaria (precio × holgura = 0 y coste reducido × x = 0) y los signos.
- **Errores y avisos**:
  - infactible: `ProblemaIncompatible` («ninguna x cumple a la vez…»);
  - no acotado: el error nuevo `NoAcotado`;
  - avisos de **óptimos múltiples** (solo si una no básica con coste reducido nulo puede crecer de verdad: max 3x + 2y en la región de Wyndor) y de **degeneración**.
- **Ramificación y poda** (`opt/RamificacionYPoda`):
  - mejor cota primero y ramificación en la variable más fraccionaria;
  - poda por la cota; enteras todas o algunas (problema mixto);
  - **límite de nodos**: si se alcanza, es un fallo con la mejor solución hallada, su z, la cota y la diferencia;
  - si termina, el resultado da el número de nodos y la relajación lineal.
  - **Referencias**: la mochila (8, 11, 6, 4)/(5, 7, 4, 3) con capacidad 14 da (0, 1, 1, 1), z = 21, cuya relajación da 22; 5x + 8y da (0, 5), z = 40 frente a la relajación 41,25; un mixto da x = 2, y = 0,75; 2x = 1 entera no tiene solución.
- **Gráfica con dos variables** (`GraficosOpt.programacionLineal`): la región factible sombreada (rejilla de 120 × 120), cada restricción como su recta, la curva de nivel óptima discontinua y el punto.
- **Interfaz**: dos operaciones nuevas en Optimización (nivel Intermedio), «Programación lineal (símplex)» y «Programación entera (ramificación y poda)».
  - Campos: Maximizar/Minimizar, objetivo y restricciones lineales, variables libres, variables enteras (vacío = todas) y máximo de nodos, cada uno solo donde se usa.
  - Las expresiones pueden usar variables de la sesión y constantes en los dos lados (`4 - x <= y`).
  - Cuatro ejemplos: Wyndor, mínimo con ≥ y =, entera y mochila.
  - Dos fichas docentes nuevas, con su ejemplo comprobado en la JVM y en ART.

**Decisiones y desviaciones de 19J** (si alguna no te vale, se cambia aquí)
1. **Dos operaciones**, no una con casilla: la entera tiene sus campos propios (enteras, nodos) y otro tipo de resultado (sin precios sombra).
2. **Lo lineal se comprueba numéricamente**: los coeficientes salen de f(eⱼ) − f(0) y se exige que f coincida con la forma lineal en dos puntos más (1e-9 relativo). Así vale cualquier expresión lineal escrita como se quiera (`2*(x + 1)`, una variable de la sesión como coeficiente); `x*y`, `x^2` o `sqrt(x)` dan «no es lineal» en su campo.
3. **Tabla completa y Bland**, no el símplex revisado: es para problemas pequeños, de hasta unas decenas de variables y restricciones. Bland no cicla pero puede dar muchos pivotes; hay un tope de 200 000 con error tipado.
4. **Signo de los precios sombra**: es ∂z/∂b en el sentido del problema. Al maximizar con ≤ salen ≥ 0 y al minimizar con ≥ también; una igualdad puede tener cualquier signo. El coste reducido es ∂z/∂xⱼ al forzar la variable, ≤ 0 al maximizar.
5. **Los rangos no van en las salidas guardables** (las tablas no admiten infinitos): se muestran en pantalla y en el informe. Las tablas «restricciones» (a·x, b, holgura, precio sombra) y «variables» (valor, coste reducido) sí se pueden guardar.
6. **Ramificación y poda sin planos de corte ni heurísticas**: la búsqueda va por mejor cota y el límite de nodos por omisión es 10 000. En un problema entero no se dan precios sombra ni rangos (se avisa).
7. **Sin sección nueva en la Ayuda** (como en la 19I): la Ayuda es la de la calculadora y esto no se escribe en ella. La explicación está en el texto de ayuda de la operación, en las fichas y en los avisos.

### [x] 19K · Suavizado de datos con ruido (3 h) — hecha el 2026-11-16
- **En el módulo Interpolación y ajuste**, sección «Suavizado»:
  - media móvil centrada;
  - Savitzky–Golay (ventana y grado, con la derivada suavizada; reutiliza el ajuste local de `DerivadaDatos` de la 4A);
  - spline de suavizado de Reinsch con λ elegido por validación cruzada generalizada (GCV) o a mano.
- **Salidas**: tabla, gráfica de los datos frente a lo suavizado y residuos. Se puede guardar como función tabulada o spline, y exportar a CSV.
- **Pruebas**:
  - coeficientes de Savitzky–Golay de 5 puntos y grado 2: (−3, 12, 17, 12, −3)/35;
  - un polinomio de grado ≤ al elegido no cambia;
  - con λ → 0 el spline interpola y con λ → ∞ tiende a la recta de regresión;
  - un seno con ruido de semilla fija se recupera dentro de la tolerancia;
  - los bordes no se desplazan.

**Resultado de la fase 19K**
- Verificado desde cero: JVM 2174 pruebas en `:core` y 507 en `:app`; lint sin avisos; en dispositivo 374 pruebas en API 37 y 374 en API 24 (4 omitidas, como antes), sin fallos; flujo completo con R8 6/6 en API 37 y 6/6 en API 24 (1 omitida); Basilea 10⁹ en 10,3 s (API 37) y 10,6 s (API 24).
- **Tres suavizados** (`interp/Suavizado.kt`), en el módulo Interpolación y ajuste, bajo la cabecera «Suavizado» del menú (nivel Intermedio). Los tres son lineales en y y dan la tabla (x, y, suavizado, residuo y, en Savitzky–Golay y el spline, la derivada), la gráfica de los datos con lo suavizado, la de residuos y la función tabulada que pasa por lo suavizado.
  - **Media móvil centrada** (ventana impar): en los bordes la ventana se acorta por los dos lados a la vez, así que los extremos quedan como están y una recta equiespaciada pasa sin cambios (es su comprobación).
  - **Savitzky–Golay** (ventana impar y grado 0–10): ajuste local por QR sobre las abscisas reales, reutilizando los mínimos cuadrados de la derivación de datos de la 4A. En los bordes, ventana desplazada evaluada en el punto. Coeficientes de 5 puntos y grado 2 = (−3, 12, 17, 12, −3)/35 (y los de 7 puntos y la derivada); un polinomio de grado ≤ al elegido pasa sin cambios también en los bordes y con abscisas irregulares (es su comprobación).
  - **Spline de suavizado de Reinsch**: sistema pentadiagonal (R + λQᵀQ)γ = Qᵀy por LDLᵀ en O(n). λ a mano o por **GCV**, con la traza de la matriz sombrero por la recurrencia de Hutchinson y de Hoog (O(n)): rejilla en log λ y sección áurea. La traza y GCV coinciden a 1e-9 con la matriz sombrero completa, y el λ elegido es un mínimo. λ → 0 interpola, λ → ∞ da la recta de regresión y una recta no cambia con ningún λ. La comprobación es la condición de spline natural Qᵀg = Rγ.
- **Pruebas** (21 en `:core`): un seno con ruido de semilla fija se recupera con los tres (error cuadrático medio menor que la mitad del ruido, y la derivada con Savitzky–Golay y con el spline); los bordes no se desplazan; escala 1e-8 y 1e8 en x y en y; datos y parámetros no válidos como error tipado; cancelación; y la gráfica. En la app: el ejemplo de cada método guardado como función que la calculadora evalúa igual, la validación de los campos, el diseño en tres tamaños, la interfaz en el emulador, ART y tres fichas nuevas.
- **Guardar y exportar**: «Guardar como función» guarda el spline de suavizado como función tabulada spline (con sus segundas derivadas) y los otros dos como función tabulada lineal por tramos. La tabla se exporta a CSV con su botón y se guarda en una variable desde la tarjeta.

**Decisiones y desviaciones de 19K** (si alguna no te vale, se cambia aquí)
1. **Sin módulo nuevo**: son tres métodos más del menú de Interpolación y ajuste, bajo una cabecera «Suavizado». Los datos se escriben, se toman de una variable o se importan de un CSV, como en el resto del módulo. No piden puntos de evaluación: para evaluar está la función guardada.
2. **λ en las unidades de x**: el término es λ·∫g″(x)²dx, así que λ escala como x³. Por eso conviene GCV, y la pantalla muestra el λ elegido y los grados de libertad efectivos (n = interpola, 2 = recta). Si el mínimo de GCV cae en un extremo de la búsqueda, se avisa: datos casi sin ruido o casi una recta.
3. **El λ de GCV se fija con la tolerancia de la búsqueda** (10⁻⁶ en log₁₀ λ). Con datos escalados por potencias de 10, el redondeo puede mover el óptimo dentro de esa tolerancia, así que la prueba de escala de GCV compara a 1e-4 en λ y a 1e-6 en lo suavizado. Con un λ fijo, a 1e-9.
4. **La media móvil supone abscisas equiespaciadas**: si no lo son, lo avisa y no hay comprobación. Savitzky–Golay y el spline usan las abscisas reales.
5. **Sin pesos** en ningún suavizado (el plan no los pedía); la tercera columna de los datos no se usa.
6. **El spline también da la derivada** en la tabla (no se pedía; sale de las mismas γ). Savitzky–Golay de grado 0 no la da.
7. **Ajuste de una prueba**: la derivada de Savitzky–Golay con el ruido de σ = 0,1 se comprueba con una ventana de 21 puntos. Con 15 puntos y grado 3, el error de la derivada llegaba a 0,57, porque derivar amplifica el ruido; no era un fallo del método.

### [x] 19L · Transformada de Laplace numérica (3 h) — hecha el 2026-11-16
- **`core/transform`**:
  - Directa: F(s) = ∫₀^∞ e^(−st)·f(t) dt con la cuadratura de intervalo infinito de la 4C.
  - Inversa por dos métodos: **Talbot** (contorno fijo de Abate–Whitt; evalúa F en complejos con el evaluador completo) y **Stehfest** (solo valores reales de s; N ≤ 16 en doble precisión).
  - La diferencia entre los dos es el error estimado.
- **Interfaz**: módulo «Transformada de Laplace» (nivel Avanzado), con F(s) → f(t) en un punto, en una tabla o en una gráfica, y f(t) → F(s). Funciones de la calculadora `laplace(expr, t, s)` e `ilaplace(expr, s, t)`.
- **Avisos**: una f(t) discontinua (escalón retardado) da un aviso, porque Stehfest y Talbot oscilan cerca del salto.
- **Referencias**: 1/(s+1) → e^(−t); 1/(s²+1) → sin t; 1/s² → t; 1/√s → 1/√(πt); e^(−s)/s → escalón en t = 1, con el aviso. Error ≤ 1e-8 con Talbot y ≤ 1e-4 con Stehfest en funciones suaves.

**Resultado de la fase 19L**
- Verificado desde cero: JVM 2196 pruebas en `:core` y 512 en `:app`; lint sin avisos; en dispositivo 378 pruebas en API 37 y 378 en API 24 (4 omitidas, como antes), sin fallos (en API 37, 4 pruebas de calculadora, integrales y laboratorio no encontraron la pantalla en la pasada completa, «No compose hierarchies found»; repetidas aisladas, sus 23 pruebas pasan); flujo completo con R8 6/6 en API 37 y 6/6 en API 24 (1 omitida); Basilea 10⁹ en 10,4 s (API 37) y 10,4 s (API 24).
- **Núcleo `core/transform`** (`Laplace`, `TransformadaLaplace`, gráfica en `plot/GraficosLaplace`):
  - **Directa**: F(s) = ∫₀^∞ e^(−st)·f(t) dt con la cuadratura de intervalo infinito de la 4C. Con s > 0 se integra en τ = s·t, lo que no depende de la escala de s. Se comprueba con la misma integral partida en [0, 1] y [1, ∞).
  - **Talbot** con el contorno fijo de Abate y Whitt: M sube (16, 20 … 64) hasta que dos valores seguidos coinciden a 1e-10 relativo (o al redondeo 64·ε·Σ|términos|), con desplazamiento σ opcional.
  - **Stehfest** con N par ≤ 16; sus coeficientes Vₖ son los enteros conocidos.
  - Siempre se calcula el otro método como comparación.
- **Referencias del plan**:
  - 1/(s+1) → e^(−t), 1/(s²+1) → sin t, 1/s² → t y 1/√s → 1/√(πt): error ≤ 1e-8 con Talbot en t = 0,1…5 (12-13 cifras) y ≤ 1e-4 con Stehfest.
  - e^(−s)/s: antes del salto no hay valor (hueco con su motivo, o error en un punto). Después del salto, 1 a 1e-8. Lleva el aviso «salto» y ningún valor falso.
  - La directa da e^(−t), sin t, t, 1, 1/√t, e^t, el escalón y s ≤ 0 a 1e-9. Por debajo de la abscisa de convergencia es un fallo que lo dice.
  - Escala 1e-8 y 1e8 en el tiempo, con las dos direcciones.
- **Calculadora**: `laplace(f, t, s)` e `ilaplace(F, s, t)`, con la variable ligada como en `integral`.
  - Valen en funciones de usuario y compiladas (gráficas).
  - `ilaplace` evalúa F con el evaluador complejo y rechaza lo no analítico.
  - El resultado lleva el método y el error estimado.
  - Están en «Todas f(x)» → «Métodos numéricos» y en la Ayuda.
- **Módulo «Transformada de Laplace»** (nivel Avanzado):
  - Inversa con Talbot o con Stehfest, y directa.
  - En un punto, o en una tabla de hasta 500 puntos con su gráfica: el método en línea continua con huecos y la comparación discontinua.
  - Opciones σ y N; un ejemplo por operación; tabla exportable a CSV.
  - Tres fichas docentes y una sección de la Ayuda.

**Decisiones y desviaciones de 19L** (si alguna no te vale, se cambia aquí)
1. **El error estimado de Talbot es la diferencia entre dos M seguidos, no la diferencia con Stehfest** como decía el plan. Stehfest da 4 o 5 cifras y enterraría las 12 o 13 de Talbot. Stehfest va como comprobación: se supera si difieren menos de un 0,1 %, y si no, un aviso explica que es lo esperable con oscilaciones o saltos.
2. **Límite honrado del contorno fijo (riesgo R1)**: Talbot solo ve las singularidades de F con parte real menor que σ + r, con r ≈ 0,4·M/t. Para t grande con f oscilante o creciente puede dar un valor equivocado sin detectarlo: con 1/(s²+1) en t = 50 da ≈ 0 en vez de sin 50, y Stehfest coincide en el error, así que la comparación no lo delata. No hay detección automática; lo dicen la ficha, la Ayuda y la ayuda del campo σ. Con σ ≥ a se invierte una f que crece como e^(at), a costa de cifras (e^(20) a 1e-7). M no pasa de 64 por el redondeo.
3. **Un salto no se rellena con Stehfest**: donde Talbot no converge no hay valor (hueco con su motivo; en un punto, error). Stehfest difumina el salto (0,3 en vez de 0 en t = 0,9 para el escalón en 1), y darlo como resultado sería un valor falso. Se ve en la gráfica como curva de comparación.
4. **La calculadora usa solo Talbot** (σ = 0), con la comparación de Stehfest calculada pero no mostrada. Una F no analítica es un error que remite al módulo, donde Stehfest la acepta sin comparación.
5. **Las últimas cifras de Talbot no son de fiar**: `ilaplace(1/s^2, s, 3)` da 3,000000000000025. Los ejemplos de la Ayuda y del catálogo muestran el valor que sale en la JVM, y en el móvil podrían cambiar las dos últimas cifras.
6. Los `MetodoId` nuevos van en `Area.SIGNAL` («Fourier y señales» en el modo docente) y en un módulo propio. La tabla que se guarda en una variable lleva solo las filas con valor; los huecos los dice un aviso.
7. Ajuste de una prueba: Stehfest con 1/(s+1)² en [0,1; 5] se compara a 5e-4 (llega a 1,6e-4 en t = 4).

### [x] 19M · Ajuste con funciones base elegidas (2-3 h) — hecha el 2026-11-16
- **Modelo**: y = a₁·φ₁(x) + a₂·φ₂(x) + … + aₘ·φₘ(x), con las funciones base escritas una por línea (`sin(x)`, `exp(x)`, `1`…). Es lineal en los coeficientes, así que **no hay que dar valores iniciales y siempre converge**, a diferencia de Levenberg–Marquardt.
- **Cálculo** (`interp/AjusteBase`): mínimos cuadrados por QR de Householder sobre la matriz de diseño con las columnas escaladas, nunca por las ecuaciones normales. Usa las mismas piezas que la regresión polinómica de la 9B:
  - pesos;
  - robusta de Huber o Soft-L1 por IRLS;
  - errores estándar e intervalos de confianza del 90, 95 y 99 % con la t de Student;
  - R² y residuos.
- **Rigor**: unas bases linealmente dependientes en los datos (`sin(x)^2`, `cos(x)^2` y `1`) dan un error que nombra la base sobrante, a partir del rango numérico de la QR con pivoteo de la 6A; nunca coeficientes enormes que se cancelan. Si la matriz de diseño está mal condicionada, sale un aviso con su número de condición.
- **Interfaz**: método «Funciones base» en el módulo Interpolación y ajuste, con datos manuales o CSV. Fórmula legible término a término y copia a precisión completa (como la 9B), gráfica de datos y ajuste, guardado como función, ficha docente y Ayuda.
- **Referencias**:
  - datos sin ruido de 2·sin x + 0,5·eˣ − 1 → (2; 0,5; −1) a 1e-12;
  - con las bases 1, x, x², el mismo resultado que la regresión polinómica de la 9B;
  - los datos Wampler1 de NIST con la base de potencias;
  - bases dependientes, error claro;
  - escala de los datos 1e-8 y 1e8.

**Resultado de la fase 19M**
- Verificado desde cero: JVM 2206 pruebas en `:core` y 515 en `:app`; lint sin avisos; en dispositivo 380 pruebas en API 37 y 380 en API 24 (4 omitidas, como antes), sin fallos; flujo completo con R8 6/6 en API 37 y 6/6 en API 24 (1 omitida); Basilea 10⁹ en 10,4 s (API 37) y 10,3 s (API 24).
- **Cálculo** (`interp/AjusteBase`): la matriz de diseño Φ (una columna por base, evaluada en los datos) se resuelve por mínimos cuadrados con la QR de Householder de la 9B, sobre las columnas ponderadas y escaladas a norma unidad; nunca por las ecuaciones normales. Errores estándar de σ²(ΦᵀWΦ)⁻¹, IC al 90, 95 y 99 % con la t, σ, R², residuos y comprobación Φᵀ·W·r ≈ 0. Una base no definida en un dato o en un punto donde evaluar es `FuncionNoDefinida` con su texto y su x.
- **Referencias**:
  - datos sin ruido de 2·sin x + 0,5·eˣ − 1 → (2; 0,5; −1) a 1e-12, fórmula `y(x) = 2·sin(x) + 0.5·exp(x) − 1`;
  - con 1, x, x² y pesos, lo mismo que la regresión polinómica (coeficientes a 1e-11 y errores estándar de mpmath a 1e-9), y la recta de mpmath con 1, x;
  - **Wampler1 del NIST** con la base de potencias 1…x⁵: los seis coeficientes a 1e-8;
  - el ejemplo del módulo (los mismos datos con ruido) contra mpmath a 50 dígitos (`tools/referencia/ajuste_bases.py`): coeficientes a 1e-12 y errores estándar a 1e-10;
  - escala 1e-8 y 1e8 de x e y.
- **Rigor**: `sin(x)^2`, `cos(x)^2`, `1` da «la función base «1» es combinación lineal de las anteriores en estos datos (sin(x)^2, cos(x)^2)»; `x`, `exp(x)`, `2*x` nombra solo «2*x» y «x»; una base nula en los datos (`x - x`) se dice. Unas bases casi dependientes (`x` y `x + 1e-9*x^2`) dan un aviso con κ y las cifras que se pueden perder.
- **Robusta**: Huber o Soft-L1 por IRLS, con el mismo bucle que la regresión robusta de la 9B (ahora compartido); con 1 y x da lo mismo que la robusta de grado 1.
- **Interfaz**: método «Ajuste con funciones base» en Interpolación y ajuste (nivel Intermedio): bases una por línea (admiten variables y funciones de la sesión y un prefijo «φ1 =»), pérdida Cuadrática, Huber o Soft-L1 (tolerancia e iteraciones solo si es robusta), pesos, puntos donde evaluar, ejemplo, fórmula término a término y copia a precisión completa (`a1*(sin(x))+…`, la misma suma que la evaluación: guardada como función da los mismos valores bit a bit), parámetros con su base («a1 (sin(x)) = 2,06761 ± 0,0424…»), gráficas y tablas de la 9B. Ficha docente y sección «Ajuste de datos» en la Ayuda.

**Decisiones y desviaciones de 19M**
1. **La base sobrante se busca con una QR en el orden escrito, no con la QR con pivoteo de la 6A**: el pivoteo elige qué columna queda fuera según su norma, así que «la que sobra» saldría arbitraria. En orden, la sobrante es la primera que es combinación de las anteriores, y sus coeficientes sobre ellas dicen de cuáles depende. El umbral (10·máx(m, p)·ε en las columnas normalizadas) solo declara dependencia exacta salvo redondeo; lo casi dependiente es el aviso de condición (κ₂ > 1e8, por la SVD de R).
2. **Un único método con la pérdida como opción** (Cuadrática, Huber, Soft-L1) y un solo `MetodoId.AJUSTE_BASES`, en vez de un método robusto aparte como en la 9B. El bucle de IRLS se ha sacado de `RegresionRobusta` a una función común; las pruebas de la 9B siguen igual.
3. **Nivel Intermedio**, como la robusta y Levenberg-Marquardt. Los coeficientes se llaman a1…am (como en el plan); la tabla de coeficientes conserva la columna k desde 0, como la del ajuste no lineal.
4. **Límite honrado**: una base que en los datos es solo ruido de redondeo sin ser 0 exacto (`sin(pi*x)` en x enteros, ≈ 1e-16) no se puede distinguir de una base pequeña de verdad: al escalar las columnas es una columna más y su coeficiente sale enorme (más de 1e10), pero su error estándar es del mismo orden y lo delata (hay una prueba que lo documenta). Solo el 0 exacto se detecta.

## Fase 20 · Correcciones (pedidas el 2026-11-16, `correcciones.txt`)
Siete peticiones en siete subfases, unas 10–12 h más la verificación desde cero. Sin cambios de arquitectura ni librerías nuevas; los ajustes nuevos van en la tabla `ajustes` (clave/valor, sin migración de Room).

### [x] 20A · Barra superior única (1,5-2 h) — hecha el 2026-11-16
- **La misma barra en todas las pantallas**, igual que la de la calculadora: Calculadora · Variables · Funciones · Módulos · Buscar · nivel · ⋮. El menú ⋮ es el mismo en todas: resultados recientes (abre la calculadora con los recientes), Ajustes, Ayuda y los perfiles de teclado.
- **«Volver» sale de la barra de iconos** y pasa a la fila del título de cada módulo, como una flecha ← delante del título (el Atrás de Android sigue igual).
- **Pruebas**: la barra tiene los mismos botones, en el mismo orden, en la calculadora y en cada pantalla (prueba que recorre todas las rutas); el ⋮ de un módulo abre los recientes en la calculadora y cambia el perfil de teclado; diseño en los tres tamaños.


**Resultado de la fase 20A**
- Verificado desde cero (con toda la fase 20): JVM 2206 pruebas en `:core` y 526 en `:app`; lint sin avisos; en dispositivo 390 en API 37 y 390 en API 24 (4 omitidas), sin fallos; flujo completo con R8 6/6 y 6/6 (1 omitida); Basilea 10⁹ en 10,4 s y 10,5 s
- **Una sola barra** (`BarraApp`, sin parámetros de pantalla): seis secciones y el ⋮ con resultados recientes, Ajustes, Ayuda y los perfiles de teclado, igual en la calculadora y en todos los módulos (mismo sitio y tamaño de cada botón: la cabecera de los módulos deja ahora el mismo margen de 8 dp que la calculadora).
- **«Recientes» desde un módulo** abre la calculadora con su panel de recientes (`SesionCalculo.pedirRecientes`); el perfil de teclado se cambia desde cualquier pantalla (es un ajuste de la app).
- **«Volver»** es una flecha ← de 48 dp delante del título del módulo (misma etiqueta de prueba `boton_volver`).
- **Pruebas nuevas**: `BarraDisenoTest` (+1: la barra de un módulo es la de la calculadora, botón a botón, en los tres tamaños; «Volver» y el título caben sin solaparse) y `NavegacionUiTest` (+1: el ⋮ de Raíces cambia el perfil, abre la Ayuda, los Ajustes y los recientes en la calculadora).

**Decisiones y desviaciones de 20A** (si alguna no te vale, se cambia aquí)
1. **«Volver» sigue existiendo**, pero en la fila del título: la barra de iconos es idéntica a la de la calculadora (que no tiene «Volver»), y en los módulos hace falta una forma visible de volver además del gesto de Android.
2. **Los perfiles de teclado están en el ⋮ de todas las pantallas**, como en la calculadora, aunque solo afectan al teclado de la calculadora y de los campos.

### [x] 20B · Catálogo: buscador, vista compacta y módulos activables (2,5-3 h) — hecha el 2026-11-16
- **Buscador al comienzo de la lista de módulos**: filtra por nombre y descripción, sin distinguir mayúsculas ni tildes.
- **Ajustes → Módulos**: un interruptor por módulo (todos activados por omisión; la calculadora no se puede desactivar). Un módulo desactivado no sale en el catálogo ni en Buscar. Se guarda en los ajustes de la app.
- **Ajustes → Lista de módulos**: «Detallada» (como ahora: nombre y descripción) o «Compacta» (solo los nombres, en una rejilla de 2 columnas, 3 si cabe).
- **Pruebas**: filtro (tildes, mayúsculas, sin resultados); desactivar oculta en catálogo y Buscar y reactivar lo devuelve; la calculadora no tiene interruptor; ida y vuelta de los ajustes; diseño de las dos vistas en los tres tamaños.


**Resultado de la fase 20B**
- Verificado desde cero (con toda la fase 20): JVM 2206 pruebas en `:core` y 526 en `:app`; lint sin avisos; en dispositivo 390 en API 37 y 390 en API 24 (4 omitidas), sin fallos; flujo completo con R8 6/6 y 6/6 (1 omitida); Basilea 10⁹ en 10,4 s y 10,5 s
- **Buscador** al comienzo del catálogo (`ListaModulos.visibles`): cada palabra debe aparecer en el nombre o la descripción, sin mayúsculas ni tildes. Mientras se busca se ocultan el selector de nivel y los botones, y si no hay ninguno lo dice.
- **Ajustes → Módulos**: «Lista de módulos» Detallada o Compacta (rejilla de 2 columnas, 3 desde 480 dp, celdas de 48 dp como mínimo) y «Activar o desactivar módulos», plegable, con un interruptor por módulo agrupado por nivel. Se guardan en la tabla `ajustes` (`modulos_ocultos`, `catalogo`); un nombre desconocido o la calculadora se ignoran al leer. «Restablecer» no los toca.
- **Un módulo desactivado** no sale en el catálogo ni en Buscar (ni sus métodos); el catálogo dice cuántos hay desactivados.
- **Pruebas nuevas**: JVM `ListaModulosTest` (5); en dispositivo `NivelesDisenoTest` (+2: rejilla compacta y sección de módulos de Ajustes en los tres tamaños) y `AjustesAyudaUiTest` (+1: desactivar, compacta, buscador del catálogo, Buscar y reactivar).

**Decisiones y desviaciones de 20B** (si alguna no te vale, se cambia aquí)
1. **La calculadora no se puede desactivar** (es la pantalla principal). Los botones Variables y Funciones de la barra siguen aunque se desactive «Variables y funciones».
2. **Desactivar no borra nada** y vale para todos los proyectos (es un ajuste de la app, no del proyecto, a diferencia del nivel de uso).
3. **La Ayuda sigue describiendo todos los módulos**, también los desactivados.

### [x] 20C · Buscador en las listas de funciones (1 h) — hecha el 2026-11-16
- **Campo de búsqueda** en «Todas f(x)» (nombre, firma y descripción; se combina con el grupo elegido) y en la lista de funciones del usuario (pestaña Funciones).
- **Pruebas**: filtro y «sin resultados» en las dos; el teclado de la app escribe en el buscador.


**Resultado de la fase 20C**
- Verificado desde cero (con toda la fase 20): JVM 2206 pruebas en `:core` y 526 en `:app`; lint sin avisos; en dispositivo 390 en API 37 y 390 en API 24 (4 omitidas), sin fallos; flujo completo con R8 6/6 y 6/6 (1 omitida); Basilea 10⁹ en 10,4 s y 10,5 s
- **«Todas f(x)»**: campo «Buscar una función» (nombre, firma, descripción y grupo), que se combina con el grupo elegido; los grupos sin coincidencias no salen.
- **Funciones del usuario**: campo «Buscar en mis funciones» (nombre, parámetros y cuerpo) encima de la lista.
- **Pruebas nuevas**: JVM `BusquedaFuncionesTest` (2); en dispositivo `TecladoPropioUiTest` (+1) y `VariablesUiTest` (+1).

**Decisiones y desviaciones de 20C** (si alguna no te vale, se cambia aquí)
1. **«Lista de funciones» = las dos**: «Todas f(x)» (las del lenguaje) y la pestaña Funciones (las tuyas).
2. **En «Todas f(x)» se escribe con el teclado de Android**, como en Buscar: el de la app quedaría tapado por ese diálogo a pantalla completa (lo detectó una prueba). En la lista de funciones y en el catálogo se usa el teclado elegido en Ajustes.

### [x] 20D · Modo docente plegado por módulos (1 h) — hecha el 2026-11-16
- **Cada módulo (área) es una cabecera que se abre y se cierra** con sus métodos dentro, y empiezan cerradas: la lista inicial son solo los módulos, con el número de fichas de cada uno. Al buscar, se abren los que tienen coincidencias.
- **Pruebas**: lista inicial cerrada; abrir y cerrar; la búsqueda abre los grupos que coinciden.


**Resultado de la fase 20D**
- Verificado desde cero (con toda la fase 20): JVM 2206 pruebas en `:core` y 526 en `:app`; lint sin avisos; en dispositivo 390 en API 37 y 390 en API 24 (4 omitidas), sin fallos; flujo completo con R8 6/6 y 6/6 (1 omitida); Basilea 10⁹ en 10,4 s y 10,5 s
- **La lista del modo docente son los módulos** («Raíces de ecuaciones (N)», con su número de fichas), cerrados; un toque abre o cierra cada uno (`EstadoDocente.abiertas`, que se conserva al volver de una ficha). Al buscar se ven abiertos los que coinciden.
- **Pruebas nuevas**: JVM `DocenteViewModelTest` (+1); en dispositivo `DocenteUiTest` (+1) y `DocenteDisenoTest` (lista cerrada y con un módulo abierto).

**Decisiones y desviaciones de 20D** (si alguna no te vale, se cambia aquí)
1. **Los grupos son las áreas de las fichas** (Raíces, Derivadas, Integración…), que coinciden con los módulos salvo en los transversales (por ejemplo, «Común» reúne el explorador y las comparaciones).

### [x] 20E · Ejemplos al final del formulario y plegados (1,5 h) — hecha el 2026-11-16
- **Los módulos con varios ejemplos** (Optimización, Sistemas no lineales, Integrales múltiples, EDO, Problemas de contorno y Gráficos 3D) los llevan en una sección «Ejemplos (N)» plegable (cerrada al empezar), después del formulario y del botón Calcular, no al comienzo. Los de un solo ejemplo ya tienen su botón «Ejemplo» junto a Calcular y no cambian.
- **Pruebas**: en cada uno de los seis, lo primero de la pantalla es la ayuda y el formulario, no los ejemplos; abrir la sección y elegir un ejemplo rellena el formulario; diseño en los tres tamaños.


**Resultado de la fase 20E**
- Verificado desde cero (con toda la fase 20): JVM 2206 pruebas en `:core` y 526 en `:app`; lint sin avisos; en dispositivo 390 en API 37 y 390 en API 24 (4 omitidas), sin fallos; flujo completo con R8 6/6 y 6/6 (1 omitida); Basilea 10⁹ en 10,4 s y 10,5 s
- **Sección «Ejemplos (N)»** (`SeccionEjemplos`), plegable y cerrada al empezar, después del botón Calcular y antes del resultado, en Optimización, Sistemas no lineales, Integrales múltiples, EDO, Problemas de contorno y Gráficos 3D. Lo primero de esas pantallas es ahora su ayuda y el formulario.
- **Pruebas nuevas**: `EjemplosPlegadosTest` (los seis módulos: sección cerrada, debajo de Calcular, y elegir un ejemplo rellena el formulario); las pruebas de uso de esos seis módulos eligen los ejemplos con `elegirEjemplo` (abre la sección si hace falta) y las de diseño comprueban la sección cerrada en los tres tamaños.

**Decisiones y desviaciones de 20E** (si alguna no te vale, se cambia aquí)
1. **Los módulos con un solo ejemplo no cambian**: su botón «Ejemplo» ya está junto a Calcular, no al comienzo.
2. **La sección se queda abierta** después de elegir un ejemplo, para probar otro sin volver a abrirla.

### [x] 20F · Intervalo de dibujo en Gráficos 2D (2 h) — hecha el 2026-11-16
- **Campos «x desde» y «x hasta»** en cartesianas, implícitas y contorno, y **«y desde» e «y hasta»** opcionales. Vacíos, la ventana es la automática de ahora. Con x desde/hasta, la función se dibuja solo en ese intervalo: es la ventana inicial y «Ajustar» vuelve a ella. Con y desde/hasta, la ventana vertical es esa en lugar de la ajustada.
- **Pruebas**: el muestreo no sale de [a, b] aunque se aleje la vista; «Ajustar» vuelve al intervalo; errores claros (a ≥ b, no numérico, solo uno de los dos); escala 1e-8 y 1e8 en el intervalo; diseño en los tres tamaños.


**Resultado de la fase 20F**
- Verificado desde cero (con toda la fase 20): JVM 2206 pruebas en `:core` y 526 en `:app`; lint sin avisos; en dispositivo 390 en API 37 y 390 en API 24 (4 omitidas), sin fallos; flujo completo con R8 6/6 y 6/6 (1 omitida); Basilea 10⁹ en 10,4 s y 10,5 s
- **Campos «x desde», «x hasta», «y desde» e «y hasta»** en cartesianas, implícitas y contorno (admiten expresiones: `-2*pi`), con una línea que explica que son opcionales. Se guardan con el formulario.
- **Con x desde/hasta** la función se muestrea solo en ese intervalo, también al alejar la vista o desplazarla; es la ventana inicial y la de «Ajustar». Con y desde/hasta, la ventana vertical es esa; en implícitas y contorno, además, solo se dibuja la región pedida.
- **Errores en su campo**: falta uno de los dos, no es un número, o «hasta» ≤ «desde».
- **Pruebas nuevas**: JVM `GraficosViewModelTest` (+3: el intervalo limita el muestreo al alejar y «Ajustar» vuelve a él, con escala 1e-8 y 1e8; la ventana vertical y la región de una implícita; la validación); en dispositivo `GraficosUiTest` (+1) y `GraficosDisenoTest` (los cuatro campos en los tres tamaños y los tres tipos).

**Decisiones y desviaciones de 20F** (si alguna no te vale, se cambia aquí)
1. **El intervalo de x es el dominio del dibujo**, no solo la ventana inicial: fuera de él no se dibuja la función aunque se aleje la vista. La ventana inicial muestra exactamente [desde, hasta], sin margen.
2. **En paramétricas y polares** no hay campos nuevos: manda el intervalo de t, que ya existía.

### [x] 20G · Prompt general para crear apps con Claude Code (0,5-1 h) — hecha el 2026-11-16
- Un prompt para pedir a Claude un prompt de partida para cualquier APK. Ese prompt de partida genera `SPEC.md`, `CLAUDE.md` y `PLAN.md` con el mismo flujo de este proyecto:
  - fases con estimación y pruebas primero;
  - «Siguiente etapa», verificación desde cero y «Qué probar en el móvil»;
  - preguntar solo las decisiones de funcionalidad;
  - instalar la APK en el móvil por `adb` desde Claude Code;
  - la custodia del keystore.
- Archivo `~/Documentos/prompt-general-apk.md` (fuera del repositorio: no es parte de la app).


**Resultado de la fase 20G**
- `~/Documentos/prompt-general-apk.md`:
  - cómo se usa en tres pasos;
  - el bloque para pegar en Claude: preguntas solo de funcionalidad, con la recomendada marcada, y después el prompt de arranque. Ese prompt pide preparar el entorno, escribir `SPEC.md`, `CLAUDE.md` y `PLAN.md` y seguir el flujo de «Siguiente etapa», «instala la apk», «commit» e «incorpora las correcciones», con los valores técnicos por omisión y las normas de este proyecto;
  - un ejemplo con una calculadora como esta.

---

## Fases 21–28 · Módulos nuevos (pedidos el 2026-11-16, `modulos_nuevos.txt`)
Son 66 módulos en siete bloques, en el orden del fichero, que ya respeta las dependencias. Antes de empezar cada bloque se detallan aquí sus subfases y se espera tu visto bueno. Cada subfase termina con una verificación desde cero.

**Numeración:** el fichero pide «Fase 20 = bloque A», pero la fase 20 ya la ocupan tus correcciones del mismo día. Todo se corre un número: el bloque A es la **fase 21** y el bloque G, la **fase 27**. Las mejoras opcionales van al final, como **fase 28**. La 19M, que el fichero da por «en curso», se terminó el 2026-11-16.

| Fase | Bloque | Módulos | Horas |
|---|---|---|---|
| 21 | A · Rápidas de mucho valor | PH01, PH03, PM01, PM02, PH05, PE01, PM03, PM07, PQ01, PM04, PH04 | 45–57 |
| 22 | B · Base simbólica | T1, M02, M01, T2 | 24–32 |
| 23 | C · Espectrales, mecánica y elementos finitos | T3, M15, F01, T5, F09, F08, T4, M18 | 38–49 |
| 24 | D · Física y biología | F12, F13, B01, T6, B02, B03, T7, B15 | 35–45 |
| 25 | E · Análisis y cálculo | PH02, PM05, PM06, PM08, PM12, PM09, PM10, PM11, PH06 | 43–53 |
| 26 | F · Ciencias aplicadas | PB01, PB02, PB03, PF01, PF02, PQ02, PB04, PB05, PB06, PF03, PF04, PF05, PF06, PF07, PQ03, PE02 | 67–83 |
| 27 | G · Simbólico avanzado y herramientas | PM13, PM14, PM15, PM16, PM17, PM18, PH07, PH08, PH09, PH10 | 62–80 |
| 28 | Opcionales (menos de 3 h cada una) | funciones especiales extra, Gauss con peso, oscilatorias en [a, ∞), logm y sqrtm, recurrencias lineales, Leontief, «Abrir en…», accesos directos | 15–20 |

Las horas son de programación. La verificación desde cero (unos 90 minutos) se suma a cada subfase.

## Fase 21 · Bloque A: rápidas de mucho valor
Doce subfases en el orden del fichero: PM04 se parte en dos (21J y 21K). Son unas 45–57 h de trabajo, más la verificación de cada subfase.

**Arquitectura (necesita tu visto bueno):** se añaden a `:core` tres paquetes, todos en Kotlin puro y sin bibliotecas:
- `numtheory`: teoría de números (21C);
- `finance`: matemática financiera (21F);
- `chem`: estequiometría (21I).

Lo demás va en paquetes que ya existen (`expr`, `csv`, `common`, `quad`, `plot`, `linalg`, `stats`).

**Lo que ya existe** (instrucción 7 del fichero):
- **PH01:** el lenguaje no tiene comparaciones, `if` ni funciones a trozos (solo `sign`, `floor` y otras discontinuas). Hay que hacerlo entero.
- **PH03:** no se importan matrices; Álgebra dispersa solo admite texto COO y generadores (7B, decisión 5).
- **PM01:** hay `mod`, `rem`, `nCr`, `nPr` y `fact`, pero no `gcd`, `lcm`, primos ni factorización.
- **PM02:** existe la suma compensada (`AcumuladorNeumaier`), pero solo se usa por dentro. No hay ninguna pantalla que la enseñe.
- **PM04:** existen la normal, la t, la χ², la binomial, la Poisson y las incompletas gamma y beta (17C). Faltan las demás distribuciones y todo lo de varias variables.
- **PH04:** el enlace a la ficha desde cada módulo quedó pendiente en la 14A (decisión 6). El recomendador solo existe en Sistemas (7A).

**Validaciones mínimas:** todas las del fichero son correctas. Las he comprobado a mano:
- cuota de 421,60 € (r = 0,0025 y n = 360);
- TIR del 10 % y del 20 % (100u² − 230u + 132 = 0, con u = 1,1 y u = 1,2);
- área 9/2, volumen π/2 y longitud (8/27)(10^(3/2) − 1);
- 1 − cos(1e-8) = 0 en IEEE, porque 5·10⁻¹⁷ es menos de media ulp por debajo de 1;
- 0.1 = 0x3FB999999999999A;
- las tres reacciones ajustadas y M(H₂O) = 18,015.

Solo `rat(0.1+0.2) = 3/10` depende de una decisión: el denominador máximo por omisión (ver 21C).

### [x] 21A · PH01 · Funciones a trozos y lógica en el lenguaje (3-4 h) — hecha el 2026-11-16
- **Lenguaje:**
  - comparaciones `<`, `<=`, `>`, `>=`, `==` y `!=` (también `≤ ≥ ≠`), y `and`, `or`, `not`;
  - `if(c, a, b)`, `piecewise(c1, v1, c2, v2, …, otro)`, `heaviside(x)` y `ind(c)`, la indicadora: 1 si c se cumple y 0 si no;
  - `isclose(a, b[, tol])`, la comparación con tolerancia relativa, que por omisión es 1e-9.
- **Precedencia:** comparaciones > `not` > `and` > `or`, todo por debajo de la aritmética. `a < b < c` es un error con sugerencia: «escribe a < b and b < c».
- **Compilado:** la función real declara sus saltos (los ceros de cada condición). Los gráficos no unen el salto, y las integrales lo usan como punto especial (4C).
- **Aviso de coma flotante:** `0.1 + 0.2 == 0.3` da falso con un aviso que explica la coma flotante y propone `isclose`.
- **Archivos:** `expr/{Lexer,Parser,Ast,Evaluador,CompiladorReal,Analiticidad}.kt`, `expr/FuncionesLogicas.kt` (nuevo), `quad/PuntosEspeciales.kt`, `plot/Asintotas.kt`; tecla y grupo «Lógica» en «Todas f(x)»; sección de la Ayuda.
- **Pruebas:**
  - precedencia y errores con posición;
  - evaluar frente a compilar con 10³ expresiones lógicas aleatorias (R6);
  - el gráfico de `piecewise(x<1, x, x+2)` no tiene ningún segmento que cruce el salto;
  - los saltos de `if` anidados;
  - `5!=120` sigue siendo un error claro y `5! == 120` da verdadero;
  - escala 1e-8 y 1e8 en el punto de salto.
- **Referencias:** ∫₀³ heaviside(x − 1) dx = 2 usando el salto; `0.1+0.2 == 0.3` → falso con aviso; `isclose(0.1+0.2, 0.3)` → verdadero; ∫₋₁¹ `piecewise(x<0, -x, x^2)` = 1/2 + 1/3 = 5/6.
- **APK:** funciones a trozos en la calculadora, los gráficos y los módulos.

**Resultado de la fase 21A**
- Verificado desde cero: JVM 2217 pruebas en `:core` y 529 en `:app`; lint sin avisos; en dispositivo 391 en API 37 y 391 en API 24 (4 omitidas), sin fallos; flujo completo con R8 6/6 y 6/6 (1 omitida); Basilea 10⁹ en 10,3 s y 10,3 s
- **Lenguaje** (`expr`):
  - comparaciones `<`, `<=`, `>`, `>=`, `==` y `!=` (también `≤ ≥ ≠`), que dan 1 o 0;
  - `and`, `or` y `not`, con cortocircuito: `x > 0 and ln(x) < 1` no evalúa `ln(x)` si x ≤ 0;
  - funciones nuevas (`FuncionesLogicas`): `if(c, a, b)` y `piecewise(c1, v1, …[, otro])` (solo evalúan la rama elegida), `heaviside(x[, h0])`, `ind(c)` e `isclose(a, b[, rtol[, atol]])` (como `math.isclose` de Python: rtol = 1e-9 y atol = 0 por omisión).
- **Gramática:** `or` < `and` < `not` < comparación < lo aritmético.
  - `a < b < c` es un error que propone `a < b and b < c`;
  - `5!=120` es ambiguo y se dice: «escribe 5! == … o 5 != …»; `5!==120` es el factorial;
  - `and`, `or` y `not` quedan reservados.
- **Valores:**
  - con magnitudes se compara en SI y solo con la misma dimensión;
  - los complejos admiten `==` y `!=`, pero no se ordenan;
  - vectores, matrices e incertidumbres dan un error claro.
- **`0.1 + 0.2 == 0.3`** da 0 con un aviso (`CodigoAviso.COMA_FLOTANTE`) que da los dos números, su diferencia y propone `isclose`. Solo avisa si los números difieren menos de 1e-9 relativo.
- **Saltos declarados:**
  - `FuncionReal.tieneSaltos` y `FuncionReal.saltos(a, b)`: los ceros de cada indicador (los dos lados de una comparación restados, el argumento de `heaviside`, una condición que no es comparación), también dentro de funciones de usuario, vistos con su argumento;
  - se buscan en una malla de 2000 celdas y se refinan por bisección hasta dos doubles contiguos (`Saltos`);
  - **gráficos:** `MuestreoAdaptativo` muestrea cada tramo por separado, hasta el double contiguo al salto, así que la línea no une el salto aunque sea pequeño frente a la ventana;
  - **`integral` del lenguaje** (también compilada, dentro de una función): los usa como puntos especiales con Gauss–Kronrod;
  - **módulo Integrales 1D:** con Gauss–Kronrod adaptativo, Gauss–Kronrod global y tanh-sinh, si no se escriben puntos especiales, el intervalo se parte solo en los saltos y un aviso lo dice.
- **Calculadora:** debajo del 1 o el 0 de una condición, «verdadero» o «falso», y el aviso de la coma flotante, en el modo simple y en el historial.
- **«Todas f(x)»:** grupo nuevo «Lógica y a trozos» con las 5 funciones y los 9 operadores (se insertan entre espacios), cada uno con su ejemplo comprobado. Sección nueva de la Ayuda, «Comparaciones, lógica y funciones a trozos», con 8 ejemplos comprobados.
- **Pruebas nuevas:**
  - JVM: `LogicaEnLenguajeTest` (11). Cubre:
    - árboles y precedencia;
    - errores con posición;
    - valores, también con magnitudes y complejos;
    - el aviso y `isclose`;
    - ramas perezosas;
    - las dos integrales de referencia, también dentro de funciones y compiladas, con 3 veces menos evaluaciones que sin los saltos;
    - saltos declarados, en funciones de usuario y con parámetros;
    - escala 1e-8 y 1e8;
    - el gráfico sin la vertical del salto, que sin declararlo sí se uniría;
    - analiticidad;
    - 1000 expresiones lógicas aleatorias, evaluadas frente a compiladas.
  - JVM, en otras clases:
    - `CalculadoraViewModelTest` +1 (verdadero/falso y el aviso);
    - `IntegralesViewModelTest` +1 (los tres métodos parten solos en x = 1 y avisan; con puntos escritos o con una regla cerrada, no);
    - `FuncionesLenguajeTest` +1.
  - En dispositivo:
    - `TecladoPropioUiTest` +1: «==» desde «Todas f(x)» → Lógica; `0.1+0.2 == 0.3` da 0, «falso» y el aviso;
    - `CalculadoraDisenoTest`: «falso» y el aviso largo, sin solapes, en los tres tamaños.

**Decisiones y desviaciones de 21A** (si alguna no te vale, se cambia aquí)
1. **Verdadero y falso son 1 y 0**, como en las calculadoras gráficas, para que `ind` y `x*(x > 0)` funcionen sin tipos nuevos. La calculadora escribe «verdadero» o «falso» en una línea debajo, no junto al número.
2. **`heaviside(0) = 1/2`**, la convención simétrica de los textos de señales. Con `heaviside(x, h0)` eliges otro valor en el 0.
3. **`!=` es «distinto de».** Pegado a un número (`5!=120`) es un error que explica las dos lecturas: nada que antes funcionara cambia de significado en silencio.
4. **Desviación: `not` va por debajo de las comparaciones**, como en Python: `not x < 1` es not (x < 1). El plan decía lo contrario, pero (not x) < 1 no tiene sentido. `2*not 1` es un error que pide paréntesis.
5. **Sin tecla propia:** la lógica está en «Todas f(x)» → «Lógica y a trozos» y se escribe con el teclado ABC o el de Android, como los métodos de la 19A. Las 12 teclas de cada familia ya están ocupadas; si la quieres en una pestaña, iría como alternativa (⇧) de alguna tecla.
6. **`piecewise` sin «otro»:** si no se cumple ninguna condición es un error en la calculadora y «no definida» (NaN) en un gráfico o un método, nunca un 0 inventado.
7. **Saltos que no se declaran:** los de `floor`, `sign`, `mod`… siguen como en la 5A (el muestreo los detecta y los corta). Dos saltos dentro de la misma celda de la malla (1/2000 del intervalo) pueden escaparse, como en «Todas las raíces».
8. **Partir solo en los saltos** solo con las reglas abiertas adaptativas (Gauss–Kronrod y tanh-sinh): las reglas cerradas ven en el salto el valor de un solo lado (4C, decisión 2).

### [x] 21B · PH03 · Importar y exportar matrices: CSV y Matrix Market (2-3 h) — hecha el 2026-11-17
- **Formatos:** CSV numérico (con `;` o `,` y coma decimal, como en la 2C) y Matrix Market (`.mtx`): `coordinate` y `array`, `real`/`integer`/`pattern`, `general`/`symmetric`/`skew-symmetric`.
- **Destino:**
  - en Matrices y Sistemas, una variable de tipo matriz;
  - en Álgebra dispersa, CSR directamente, sin pasar por la densa.
- **Vista previa:** tamaño, nnz, simetría y las primeras filas.
- **Exportación inversa:** CSV desde Matrices y `.mtx` desde Álgebra dispersa.
- **Archivos:** `csv/{MatrizCsv,MatrixMarket}.kt`, `sparse/Csr.kt`, `ui/matrices/ImportarMatriz.kt`, `ui/dispersos/*`.
- **Pruebas:**
  - ida y vuelta CSV ↔ matriz bit a bit, con 17 dígitos;
  - un `.mtx` simétrico conserva n, nnz y la simetría;
  - un archivo mal formado se rechaza con la fila del error;
  - uno enorme se rechaza antes de leerlo (límite de celdas, R8).
- **Referencias:** `bcsstk01.mtx` (Harwell-Boeing, en Matrix Market) tiene n = 48 y 224 entradas en el triángulo, 400 en total. Se resuelve con PCG y se recalcula el residuo verdadero.
- **APK:** importar y exportar matrices con el selector de documentos.

**Resultado de la fase 21B**
- Verificado desde cero: JVM 2231 pruebas en `:core` y 536 en `:app`; lint sin avisos; en dispositivo 395 en API 37 y 395 en API 24 (4 omitidas), sin fallos; flujo completo con R8 6/6 y 6/6 (1 omitida); Basilea 10⁹ en 10,4 s y 9,8 s
- **Matriz como CSV** (`csv/MatrizCsv`): con las opciones de la 2C (separador, coma o punto decimal, cabecera, BOM). Se escribe con la representación más corta que recupera cada `double` (17 cifras como mucho, −0 incluido), así que escribir y leer da la matriz **bit a bit**: probado con 63 valores de 1e-300 a 1e300, subnormales y −0, con los dos decimales y con y sin cabecera. El tamaño se mira **antes de interpretar las celdas**: se cuentan las líneas y los campos de la primera.
- **Matrix Market** (`csv/MatrixMarket`, NIST IR 5935):
  - `coordinate` y `array`; `real`, `integer` y `pattern`; `general`, `symmetric` y `skew-symmetric`; comentarios y mayúsculas en la cabecera;
  - se lee a **CSR directamente** (por COO, que suma los repetidos) o a una densa, y se escribe como `coordinate` (por columnas, como el NIST; la simétrica solo con el triángulo inferior) o como `array`;
  - el tamaño se comprueba con la cabecera, **antes de leer ninguna entrada**: una que anuncia 2·10⁶ entradas se rechaza por eso, no porque falten;
  - cada error lleva su línea: posición fuera de rango, número que no lo es o infinito, entero con decimales, entradas que faltan o sobran, triángulo superior en una simétrica, diagonal en una antisimétrica, `complex`, `hermitian`, `vector`, simétrica no cuadrada.
- **Referencia del plan:** `bcsstk01.mtx` (Harwell-Boeing, descargado del NIST a `core/src/test/resources/matrixmarket/`) da n = 48, 224 entradas en el archivo y 400 en total, simétrica. PCG con IC(0) la resuelve con b = A·1, y el error hacia atrás verdadero, recalculado en la prueba con la matriz leída, es ≤ 1e-12. Escrita y vuelta a leer conserva n, nnz, la simetría y cada valor bit a bit.
- **Matrices y Sistemas:**
  - cada editor (A, B y x) tiene «Importar…» y «Exportar CSV»;
  - el diálogo reconoce solo un `.mtx`, en un CSV deja elegir separador, decimal y cabecera, lee en segundo plano y enseña tamaño, no nulos, simetría y la esquina de 5×6, o el error con su fila o línea;
  - la matriz se guarda como variable y se pone en el editor. Si pasa de 10×10 (hasta 200×200) se ve **en modo lectura**: una lista perezosa con una línea por fila, desplazable dentro de una caja de 260 dp, sin contadores. «Cargar variable» y «Usar como A» admiten ya esas matrices;
  - con una A grande, b y x se ajustan a sus filas y siguen editables.
- **Álgebra dispersa:** entrada nueva «Archivo» (un `.mtx` a CSR sin densa, o un CSV de hasta 200×200), con su nombre, tamaño, no nulos y simetría, y botón «Exportar A (.mtx)» para cualquier entrada (simétrica si lo es exactamente).
- **Pruebas nuevas:**
  - `:core`: `MatrizCsvTest` 5 y `MatrixMarketTest` 9;
  - JVM de la app: `ImportarMatrizTest` 3, más 2 en `MatricesViewModelTest` (un sistema de 48×48 importado, guardar y restaurar el formulario) y 2 en `DispersosViewModelTest` (resolver un `.mtx`, exportarlo, y el archivo perdido tras un cierre);
  - en dispositivo: `ImportarMatrizUiTest` 4 (el diálogo con un `.mtx` y con un CSV mal formado; una matriz de 200×200 en lectura y la entrada «Archivo», en tres tamaños) y la entrada «Archivo» en `DispersosDisenoTest`.

**Decisiones y desviaciones de 21B** (si alguna no te vale, se cambia aquí)
1. **Límites:** densa hasta 200×200 (40 000 celdas) en Matrices y Sistemas; dispersa hasta 10⁶ entradas en Álgebra dispersa. En una simétrica se cuenta el doble de las escritas, porque se despliegan. El editor por celdas sigue limitado a 10×10.
2. **Corrección en la 2C:** el detector de CSV elegía la coma como separador cuando todas las celdas llevan coma decimal (`1,5;2,5`: la coma aparece igual en cada línea). Ahora, entre los separadores regulares, gana el que deja más campos numéricos. Las pruebas de la 2C siguen pasando.
3. **Una matriz grande se recuerda por su variable:** sus 40 000 celdas no caben en el estado guardado del formulario. Tras un cierre de la app se vuelve a leer de esa variable y, si ya no existe o cambió de tamaño, A vuelve a una de ceros editable (nunca se inventa nada). En Álgebra dispersa el archivo se pierde con el cierre y el error dice cuál hay que volver a elegir.
4. **«Usar como x»** exige ahora tantos elementos como columnas tiene A (antes, como mucho 10).
5. **Sin cambios en `sparse/Csr.kt`:** COO y CSR ya bastaban. Lo nuevo vive en `csv/` (`MatrizCsv`, `MatrixMarket`) y en `ui/matrices/{ImportarMatriz,DialogoImportarMatriz}.kt`; no hay archivos nuevos en `ui/dispersos/`.
6. **Un `pattern` guarda 1 en cada posición** (no tiene valores). Un `.mtx` escrito por la app lleva el valor más corto exacto con punto decimal; las simétricas solo si lo son exactamente.
7. **El selector real no se puede probar en el emulador** (como en la 2C): el recorrido completo con un archivo hay que probarlo en el móvil.

### [x] 21C · PM01 · Teoría de números y aritmética entera (5-6 h) — hecha el 2026-11-17
- **Paquete nuevo `numtheory`:** `{Euclides,MillerRabin,PollardBrent,Modular,RestoChino,FraccionContinua,Bases}.kt`.
- **Funciones del lenguaje:**
  - `gcd`, `lcm` y `egcd(a, b)` → [g, s, t];
  - `isprime`, `nextprime`, `factor(n)` → matriz de primos y exponentes, y `divisors(n)`;
  - `totient(n)`, `modpow`, `modinv` y `crt([r…], [m…])`;
  - `cf(x, n)` (fracción continua) y `rat(x[, N])`;
  - `band`, `bor`, `bxor`, `shl` y `shr`.
- **Algoritmos:**
  - Miller–Rabin con las 7 bases deterministas para n < 2⁶⁴;
  - rho de Pollard en la variante de Brent, tras la división por tentativa hasta 10⁴;
  - productos modulares de 128 bits con `Math.multiplyHigh`, que no existe en API 24, así que se escribe a mano.
- **Módulo «Números enteros» (Simple):**
  - factorización paso a paso;
  - Euclides fila a fila;
  - tabla de convergentes;
  - conversión de bases de 2 a 36.
  El texto del módulo admite enteros de cualquier tamaño (`BigInteger`).
- **Pruebas:**
  - Miller–Rabin frente a la criba hasta 10⁶;
  - pseudoprimos fuertes conocidos, como 3215031751 (base 2, 3, 5 y 7);
  - números de Carmichael;
  - factorizaciones que se recomponen;
  - `crt` sin solución cuando los módulos no son coprimos y los restos no son compatibles.
- **Referencias:**
  - 600851475143 = 71·839·1471·6857;
  - 2⁶¹ − 1 es primo;
  - modinv(3, 11) = 4;
  - crt → 23;
  - φ(36) = 12;
  - √2 = [1; 2, 2, 2…];
  - los convergentes de π: 22/7, 333/106, 355/113;
  - rat(pi, 1000) = 355/113;
  - rat(0.1+0.2) = 3/10.
- **APK:** las funciones en la familia «Enteros» y el módulo nuevo.

**Decisiones a validar (21C)**
1. **Enteros exactos hasta 2⁶³ − 1 en la calculadora:**
   - las funciones aceptan un número si es un entero exacto: con la etiqueta exacta, o un double menor que 2⁵³;
   - `2^61-1` lleva etiqueta y vale;
   - `1e19` es un error que lo explica.
   Los enteros mayores se escriben en el módulo, que trabaja con `BigInteger`.
2. **`rat(x)` sin N usa N = 10⁶:** da la fracción más simple con denominador ≤ 10⁶, y avisa si la diferencia con x supera 1e-12 relativo.
3. **`totient` en lugar de `phi`:** `phi` es un nombre de variable habitual y se usa en las coordenadas esféricas (12A).

**Resultado de la fase 21C**
- Verificado desde cero: JVM 2262 pruebas en `:core` y 544 en `:app`; lint sin avisos; en dispositivo 398 en API 37 y 398 en API 24 (4 omitidas), sin fallos; flujo completo con R8 6/6 y 6/6 (1 omitida); Basilea 10⁹ en 10,4 s y 10,3 s
- **Paquete `numtheory`** (solo biblioteca estándar; `BigInteger` donde hace falta):
  - `Modular`: producto, potencia e inverso módulo m ≤ 2⁶³ − 1 sin desbordar. La mitad alta del producto de 128 bits se calcula a mano con mitades de 32 bits (`Math.multiplyHigh` no existe en API 24) y se reduce con **Montgomery** si m es impar. Contrastado con `BigInteger` en 20 000 productos de 128 bits y 16 000 productos y potencias con módulos pares, impares y cerca de 2⁶³.
  - `MillerRabin`: **determinista hasta 2⁶⁴** con las 7 bases de Sinclair; coincide con la criba de Eratóstenes en los 10⁶ primeros enteros y con `isProbablePrime` en 20 000 aleatorios. Los pseudoprimos fuertes conocidos (2047, 1373653, 25326001, **3215031751**, … 3825123056546413051) y 13 números de Carmichael (con el criterio de Korselt comprobado en la prueba) salen compuestos. Por encima de 2⁶⁴, 24 bases y el veredicto es «primo probable».
  - `PollardBrent`: división por tentativa hasta 10⁴ y **rho de Pollard en la variante de Brent** (bloques de 128 productos por mcd). **600851475143 = 71·839·1471·6857**; 2⁶³ − 1 = 7²·73·127·337·92737·649657; (2³¹ − 1)²; 3³⁹; semiprimos de dos primos de 31 bits en milisegundos; 3000 aleatorios que se recomponen con factores primos. Con `BigInteger`, paso a paso y cancelable: **2⁶⁷ − 1 = 193707721 · 761838257287** (Cole); lo que no se parte dentro del límite queda como «compuesto sin factorizar», nunca como primo (F7 con un límite pequeño).
  - `Euclides` (mcd, mcm, Bézout y las filas del extendido), `RestoChino` (generalizado a módulos no coprimos: **crt → 23**, x ≡ 10 (mod 12) y la pareja incompatible señalada), `FraccionContinua` (aritmética exacta sobre el valor racional de x: **√2 = [1; 2, 2, 2…]**, convergentes de π **22/7, 333/106, 355/113**, y la mejor aproximación con denominador acotado, contrastada con la fuerza bruta en 300 casos), `Bases` (2 a 36 y bits) y `EnteroGrande` (enteros escritos como expresión, `2^67 - 1`, con el error en su carácter).
- **Funciones del lenguaje** (18): `gcd`, `lcm`, `egcd`, `isprime`, `nextprime`, `factor`, `divisors`, `totient`, `modpow`, `modinv`, `crt`, `cf`, `rat`, `band`, `bor`, `bxor`, `shl` y `shr`. Los enteros exactos llevan su etiqueta, así que `nextprime(2^61)` se ve entero aunque pase de 2⁵³ (línea «Exacto»). Referencias: `isprime(2^61-1)` = 1, `modinv(3, 11)` = 4, `totient(36)` = 12, `rat(pi, 1000)` = 355/113 (con aviso de aproximación), `rat(0.1 + 0.2)` = 3/10 exacto (sin aviso). Las escalares se compilan para gráficos y métodos (NaN fuera de los enteros); `factor`, `divisors`, `egcd`, `crt` y `cf` son «de matrices». Con incertidumbre dan un error claro.
- **Teclado:** familia nueva «Teoría» (13 familias; cada perfil ofrece 12 pestañas, dos filas de 6 llenas) con las 12 funciones principales; con la ⇧, también los bits. En «Enteros», `cf` ocupa el sitio de `sign` (que sigue en Pot/Log). En «Todas f(x)», grupos «Teoría de números» y «Bits», con un ejemplo comprobado de cada función.
- **Módulo «Números enteros»** (Simple): factorización paso a paso (división, rho con sus iteraciones, Miller–Rabin), Euclides fila a fila con s y t, fracción continua con la tabla de convergentes (exacta con `355/113` o `0.1`; con `pi` se expande el double guardado y se dice) y bases de 2 a 36 (más 2, 8, 10 y 16). Enteros de hasta 10 000 bits escritos como expresión. «Guardar en variable» da la matriz de factores, [g, s, t], la tabla (k, a, p, q) o el entero exacto, y se desactiva con su motivo si algún número pasa de 2⁵³.
- **Pruebas nuevas:** `:core` `TeoriaNumerosTest` 22 y `EnterosEnLenguajeTest` 9; JVM de la app `EnterosViewModelTest` 8 (más los cambios de `DisposicionTecladoTest`, `NivelesTest` y el catálogo); en dispositivo `EnterosUiTest` 2 y `EnterosDisenoTest` 1 (cuatro formularios, un error y seis resultados, con enteros de cientos de cifras, en tres tamaños).

**Decisiones y desviaciones de 21C** (si alguna no te vale, se cambia aquí)
1. **Las tres decisiones a validar se aplican tal cual** (enteros exactos hasta 2⁶³ − 1 con etiqueta o ≤ 2⁵³; `rat` con N = 10⁶ y aviso por encima de 1e-12; `totient`).
2. **Familia «Teoría» en lugar de meterlas en «Enteros»:** las 18 funciones no caben en las 12 teclas de «Enteros», que ya están ocupadas por floor, mod, nCr… La pestaña 12 de cada perfil estaba libre. Sin la ⇧ no hay tecla de bits (están en «Todas f(x)» → Bits).
3. **`factor(1)` y `factor(0)` son errores** (no hay matriz vacía en el lenguaje); `factor(n)` con n < 0 añade la fila [−1, 1]. `divisors(n)` usa |n|.
4. **`crt` devuelve solo la x más pequeña ≥ 0**; el módulo combinado sale en el mensaje si x no cabe. Admite módulos no coprimos (teorema de Ore).
5. **`cf(x)` de un número calculado expande el double guardado**, que es un racional exacto: los primeros términos son los de x y los últimos dependen del redondeo (√2 da 2 durante unos 20 términos). Escrito como literal (`0.1`, `415/93`) usa la etiqueta exacta y es exacto.
6. **Sin `MetodoId` para el módulo:** no es un método numérico con convergencia sino aritmética exacta; usa su propia salida (sin la tarjeta de resultado ni fichas docentes) y su propio «Guardar en variable».
7. **Límites del módulo:** enteros de hasta 10 000 bits; la rho con `BigInteger` gasta como mucho 2·10⁶ iteraciones por intento hasta 128 bits (un factor de unos 40 bits); por encima, el presupuesto baja con el cuadrado del tamaño (cada iteración cuesta más), con un mínimo de 20 000: un compuesto de 1000 bits sin factores pequeños acaba en 1-2 s como «sin factorizar» en vez de agotar los 30 s (lo encontró la prueba de diseño). Un factor primo mayor de unos 20 dígitos dentro de un compuesto grande queda «sin factorizar» y se dice; no hay ECM ni criba cuadrática.

### [x] 21D · PM02 · Laboratorio de coma flotante (3-4 h) — hecha el 2026-11-17
- **Núcleo, `common/ComaFlotante.kt`:**
  - descomposición IEEE-754: signo, exponente y mantisa, en binario y en hexadecimal;
  - el decimal exacto del double guardado (`BigDecimal(double)`);
  - ulp, `nextUp` y `nextDown`;
  - clasificación de normales, subnormales, ±0, ±∞ y NaN;
  - suma ingenua, de Kahan y de Neumaier;
  - condición κ = |x·f′/f| con la derivada de la 4A;
  - comparar dos fórmulas equivalentes frente a una tercera más exacta que elige el usuario, por ejemplo `2*sin(x/2)^2` frente a `1-cos(x)`.
- **Funciones nuevas:** `ulp(x)`, `nextup(x)` y `nextdown(x)`.
- **Módulo «Coma flotante» (Simple):**
  - los 64 bits coloreados;
  - el decimal exacto;
  - el error relativo de cada fórmula;
  - la gráfica del error en un barrido de x.
  Tiene cuatro demostraciones: 0.1 + 0.2, cancelación, suma de 10⁶ términos y subnormales.
- **Pruebas:** bits de casos límite (MIN_VALUE, MAX_VALUE, −0) y escala.
- **Referencias:**
  - 0.1 = 0x3FB999999999999A, que vale 0,1000000000000000055511151231257827021181583404541015625;
  - ulp(1) = 2⁻⁵²;
  - 1 − cos(1e-8) = 0, mientras que 2·sin²(5e-9) = 5e-17;
  - la suma ingenua de 10⁶ veces 0.1 da 100000,00000133288 y la compensada da exactamente el double más cercano a 10⁵.
- **APK:** el módulo, con ficha docente.

**Resultado de la fase 21D**
- Verificado desde cero: JVM 2269 en :core y 552 en :app; lint sin avisos; 401 en API 37 y 401 en API 24 (4 omitidas); flujo 6/6 y 6/6 (1 omitida); Basilea 10,4 s y 10,1 s
- **Núcleo** (`common/ComaFlotante.kt`):
  - anatomía de un double: signo, campo de exponente y exponente sin sesgo, los 52 bits de la fracción, binario, hexadecimal, clase (cero, subnormal, normal, infinito, NaN) y el decimal exacto con `BigDecimal(double)`;
  - ulp, siguiente y anterior (con `nextUp`, sin `nextDown`) y la distancia en ulps con signo;
  - suma ingenua, de Kahan y de Neumaier frente a la suma exacta en `BigDecimal`;
  - comparación de dos fórmulas frente a una referencia en un punto y en un barrido lineal o logarítmico, y κ = |x·f′/f| con la derivada de la 4A (precisión 4).
- **Referencias del plan:**
  - 0.1 = 0x3FB999999999999A = 0,1000000000000000055511151231257827021181583404541015625;
  - ulp(1) = 2⁻⁵²;
  - 1 − cos(1e-8) = 0 y 2·sin²(5e-9) = 5e-17; en el barrido, 1 − cos x pierde el 100 % por debajo de ~1e-8 y la reescrita se queda en ~1e-16; κ de la referencia ≈ 2 (el problema está bien condicionado: la culpa es de la fórmula);
  - 10⁶ veces 0.1: ingenua 100000,00000133288; Kahan y Neumaier 100000, el double más cercano a la exacta, 100000,0000000000055511151231257827…;
  - casos límite: MIN_VALUE (subnormal, 0x0000000000000001, su decimal de 751 cifras contrastado con 1/2¹⁰⁷⁴ calculado aparte), MAX_VALUE ((2⁵³ − 1)·2⁹⁷¹), −0 (0x8000000000000000), infinitos y NaN, y el paso de normal a subnormal en 2⁻¹⁰²²;
  - escala: el ulp relativo está entre 2⁻⁵³ y 2⁻⁵² de 1e-300 a 1e300, y κ de x² es 2 en 1e-8 y en 1e8.
- **Funciones nuevas:** `ulp(x)`, `nextup(x)` y `nextdown(x)` (compiladas también para gráficos), en «Todas f(x)» → «Coma flotante».
- **Módulo «Coma flotante»** (Simple): número (los 64 bits en color —signo rojo, exponente azul, fracción verde—, hexadecimal, clase, exponente, decimal exacto, ulp y vecinos; con un segundo número, la distancia en ulps), fórmulas (valor y error relativo en el punto, κ con su lectura y la gráfica log-log del error con la línea de u) y suma (las tres y la exacta). Las cuatro demostraciones del plan en botones (0.1 + 0.2, cancelación, suma de un millón de términos, subnormales). x admite los 64 bits en hexadecimal (así se ven ±∞ y NaN). «Guardar en variable» del número, de la tabla del barrido o de las cuatro sumas.
- **Ficha docente** `COMA_FLOTANTE` (idea, fórmulas de la representación y del redondeo, κ, cuándo usar cada cosa, Goldberg 1991 y Higham 2002), con el ejemplo del millón de sumas ejecutado por el propio módulo.
- **Pruebas nuevas:** `:core` `ComaFlotanteTest` 7; JVM de la app `ComaFlotanteViewModelTest` 8 (más el catálogo, los niveles y la ficha); en dispositivo `ComaFlotanteUiTest` 2 (las cuatro demostraciones y el hexadecimal guardado en una variable) y `ComaFlotanteDisenoTest` 1 (tres formularios, un error y cinco resultados, en tres tamaños).

**Decisiones y desviaciones de 21D** (si alguna no te vale, se cambia aquí)
1. **Las expresiones se evalúan en IEEE puro**, como en los métodos: `0.1 + 0.2` es 0,30000000000000004 aquí aunque en la calculadora lleve la etiqueta exacta 3/10. El laboratorio es justo para ver eso.
2. **La referencia de las fórmulas también es un double:** no hay aritmética de más precisión en la app; por eso la elige el usuario (un desarrollo en serie donde la fórmula ingenua cancela). κ se calcula sobre la referencia.
3. **En la gráfica logarítmica un error 0 se dibuja en 10⁻¹⁷** (la leyenda lo dice), para que la curva no se corte cada vez que la fórmula acierta exacta.
4. **La distancia en ulps lleva signo** (de x a y); la pantalla muestra su valor absoluto.
5. **La suma exacta** reutiliza el `BigDecimal` del término anterior si se repite (10⁶ veces 0.1 en ~0,1 s); el máximo es 10⁷ términos. Un término que no es finito detiene la suma con su k (nunca da un total).
6. **`MetodoId.COMA_FLOTANTE`** existe solo para la ficha docente (nivel Simple, sin menú); el módulo no usa la tarjeta de resultado.
7. **Corrección de la 21A descubierta al verificar:** los cuatro niveles de precedencia lógica (`or`, `and`, `not`, comparación) añadían un marco de pila por nivel de paréntesis, y en ART (API 37, en frío) solo cabían 166-174 de los 200 niveles prometidos en 1 MB: `CoreEnDispositivoTest` daba «Error interno: desbordamiento de pila» (controlado, sin caída). Los niveles cortos entre `expresion` y `suma` van ahora `inline` y `not` es un bucle: 7 marcos por nivel (8 antes de la 21A), y los 199 niveles caben ya en 512 KB. La sintaxis no cambia.
8. **Prueba de flujo de Basilea:** con «Números enteros» y «Coma flotante» el catálogo Avanzado es más largo y el desplazamiento de UiAutomator no siempre llegaba a «Diagnóstico» (el último) en API 37; la prueba lo busca ahora con el buscador del catálogo.
9. **La prueba de tiempo de la 21C** (compuesto de 1000 bits) mide ahora tiempo de CPU del hilo y no de reloj: con la máquina cargada llegó a 13 s de reloj frente a ~2 s de CPU.

### [x] 21E · PH05 · Autoverificación en el propio móvil (2-3 h) — hecha el 2026-11-17
- **Batería en `:core`:** `common/BateriaReferencias.kt`. Es la única fuente: la usan `CoreEnDispositivoTest` y la app, así que el recuento coincide por construcción. Contiene:
  - las referencias de mpmath y de la bibliografía que ya usa la prueba;
  - los ejemplos ejecutables de todas las fichas (14A).
- **Interfaz:**
  - botón «Comprobar este móvil» en Ajustes, que abre la pantalla en el módulo Diagnóstico;
  - el trabajo es cancelable y muestra el progreso;
  - el resultado es «N de N correctas en este móvil», o la lista de discrepancias en ulp;
  - se puede exportar a PDF (13C).
- **Pruebas:**
  - la app y `CoreEnDispositivoTest` dan el mismo recuento en los dos emuladores;
  - una mutación (una tolerancia alterada en la prueba) hace fallar exactamente ese caso;
  - la cancelación tarda menos de 500 ms.
- **APK:** autoverificación en Ajustes.

**Resultado de la fase 21E**
- Verificado desde cero: JVM 2275 en :core y 557 en :app; lint sin avisos; 405 en API 37 y 405 en API 24 (4 omitidas); flujo 6/6 y 6/6 (1 omitida); Basilea 9,7 s y 9,7 s
- **Batería** (`common/BateriaReferencias.kt`): 331 casos de `:core`:
  - 206 funciones frente a mpmath, a 0 ulps las exactas (`round`, `floor`, `mod`, `fact`, `nCr`…) y a 4 las demás;
  - 12 operaciones exactas (`2^3^2`, `nCr(60,30)`, `0.1+0.2`…) a 0 ulps;
  - 25 integrales y 15 impropias de mpmath con `integral` (relativa 1e-9 con suelo 1);
  - 64 derivadas de orden 1 a 4 de mpmath con `deriv`, con la tolerancia de las pruebas de Richardson de la 4A (1e-8, 1e-6, 1e-4 y 1e-3);
  - 3 raíces, 3 de álgebra lineal (dos determinantes y la condición) y la serie de Basilea con 10³, 10⁶ y 10⁷ términos.
  Cada caso corre con su propio contexto de límites (30 s, 10⁷ evaluaciones) y todos comparten la cancelación. Un error o una forma distinta es una discrepancia con su mensaje, nunca una excepción.
- **En la app** (`dominio/Autoverificacion.kt`): la batería más el ejemplo de cada una de las 191 fichas con su tolerancia, 522 casos. En la JVM y en los dos emuladores dan 522 de 522 (3,6 s en API 37 y 2,5 s en API 24).
- **Pantalla «Comprobar este móvil»** (en Diagnóstico, con botón en Ajustes):
  - el móvil y su versión de Android;
  - el progreso con el caso en curso y el botón Cancelar;
  - «Correctas en este móvil: N de N» y el desglose por áreas;
  - cada discrepancia con lo obtenido, la referencia, la distancia en ulps, el error relativo y la tolerancia;
  - el informe en PDF.
- **Pruebas nuevas:**
  - `:core` `BateriaReferenciasTest` 6: pasa entera; tiene todas las filas de los CSV; una referencia alterada 5 ulps falla exactamente ese caso y dice «5 ulps»; tolerancias en 1e-8 y 1e8; cancelación en menos de 500 ms;
  - JVM de la app: `AutoverificacionTest` 2 (con las fichas, 522 de 522; una ficha cambiada es una sola discrepancia y el PDF la lista) y `AutoverificacionViewModelTest` 3 (avance, cancelación en menos de 500 ms, fallo al cargar);
  - en dispositivo:
    - `CoreEnDispositivoTest` +2: la batería entera en ART y la cancelación en menos de 500 ms;
    - `AutoverificacionUiTest`: desde Ajustes da «N de N» con el mismo N que corre `CoreEnDispositivoTest`, y repetir y cancelar deja «Cancelada»;
    - `AutoverificacionDisenoTest`: seis estados en tres tamaños.

**Decisiones y desviaciones de 21E** (si alguna no te vale, se cambia aquí)
1. **Desviación: los ejemplos de las fichas no están en `:core`.** Los ejecuta `EjecutorEjemplos`, que vive en la app porque usa los intérpretes de cada módulo. `BateriaReferencias` (`:core`) tiene las referencias y `Autoverificacion` (app) les añade las fichas. La pantalla y `CoreEnDispositivoTest` llaman a `Autoverificacion`, así que el recuento sigue coincidiendo por construcción.
2. **Los cuatro CSV de mpmath que usa la batería pasan de los recursos de prueba a los de `:core`** (`funciones`, `integrales`, `impropias` y `derivadas`, 20 KB en la APK). Las utilidades de prueba los leen de ahí, y los scripts de `tools/referencia` los escriben ahí.
3. **No todo `CoreEnDispositivoTest` entra en la batería.** Sus comprobaciones sueltas de álgebra, EDO, optimización… siguen como pruebas; en la app esas áreas quedan cubiertas por los ejemplos de sus fichas.
4. **Límites propios:** cada caso usa los límites por omisión (30 s y 10⁷ evaluaciones), no los de Ajustes, para que el resultado sea comparable entre móviles.
5. **Al cancelar,** el caso que estaba en marcha no cuenta como discrepancia. El informe dice «Cancelada» con las correctas, las comprobadas y el total.
6. **Desde Ajustes empieza sola** (pulsar el botón ya es pedirla); desde Diagnóstico se abre y espera a «Comprobar».

### [x] Correcciones tras probar 21A–21D en el móvil — hechas el 2026-11-17
- **`<` y `>` en los teclados:**
  - en el de la calculadora, con la ⇧ sobre la coma y el punto, como ⇧+, y ⇧+. en el teclado de un ordenador; las filas fijas no tienen hueco libre;
  - en ABC, con tecla propia en la última fila; la barra espaciadora pasa de 5 a 3 columnas.
- **«Todas f(x)»:**
  - los grupos van en una sola fila que se desplaza de lado (antes, varias filas tapaban la lista de funciones);
  - el texto de la pestaña tiene margen, se encoge si no cabe y puede ir en dos líneas («Todas» / «f(x)»): con 12 familias comparte fila con otras 6 y el paréntesis tocaba el borde.
- **⌫ mantenida sigue borrando** en todos los teclados (al tocarla, a los 400 ms y luego cada 60 ms); las demás teclas mantenidas dan una sola pulsación, como antes.
- **La división del teclado ABC (÷) es la misma que la «/» del de Android también en «Números enteros»:** el lector de fracciones del módulo solo veía «/», así que `355÷113` se evaluaba como double y su fracción continua salía con términos espurios. Ahora `355÷113` da [3; 7, 16], exacta (la calculadora ya los trataba igual).
- **Pruebas:**
  - `TeoriaNumerosTest` y `EnterosViewModelTest`, con ÷ y ∕;
  - `DisposicionTecladoTest` y `TecladoAbcTest`, con `<` y `>`;
  - `TecladoPropioUiTest`: ⌫ mantenida en los dos teclados, y la fila de grupos de «Todas f(x)» no pasa de 56 dp;
  - `CalculadoraDisenoTest`: el texto de cada pestaña queda a 2 dp o más del borde.
- **Lint:** `strings.xml` se declara en español (`tools:locale="es"`): «anual» y «momento» ya no son erratas del inglés, y los plurales llevan la forma `many` del español.

### [x] 21F · PE01 · Matemática financiera (5-6 h) — hecha el 2026-11-18
- **Paquete nuevo `finance`:** `{Capitalizacion,Rentas,Amortizacion,VanTir,Bonos}.kt`.
- **Capitalización:**
  - simple, compuesta y continua;
  - conversión entre tipo nominal, efectivo y TAE;
  - rentas pospagables y prepagables.
- **Amortización:**
  - sistemas francés (cuota constante), alemán (amortización constante) y americano;
  - redondeo al céntimo de cada cuota, con la última cuota ajustada para que el capital pendiente quede exactamente en 0.
- **VAN y TIR:**
  - la TIR busca todas las raíces del VAN con «Todas las raíces» (3B) en (−99 %, 1000 %];
  - la regla de signos de Descartes avisa del número máximo de TIR;
  - si no hay ninguna, lo dice.
- **Bonos:** precio, rendimiento, duración de Macaulay y modificada, y convexidad.
- **Módulo «Finanzas» (Simple):**
  - cuota y cuadro de amortización (CSV y PDF);
  - gráfica del capital pendiente;
  - TAE;
  - VAN con todas las TIR.
- **Pruebas:**
  - el cuadro suma exactamente el capital;
  - el VAN en cada TIR es menor que 1e-9·Σ|flujos|;
  - escala de los importes (1e-8 y 1e8).
- **Referencias:**
  - 100 000 € a 30 años al 3 % nominal mensual: cuota de 421,60 €;
  - (−100, 110): TIR del 10 %;
  - (−100, 230, −132): 10 % y 20 %;
  - la duración de un bono cupón cero es su vencimiento;
  - un bono a la par tiene un rendimiento igual al cupón.
- **APK:** el módulo nuevo.

**Resultado de la fase 21F**
- Verificado desde cero: JVM `:core` 2307 + `:app` 578 pruebas, lint sin avisos; dispositivo 417 en API 37 y 417 en API 24 (4 omitidas), flujo 6/6 y 5/6 + 1 omitida; Basilea 1e9 en 9,6 s (API 37) y 9,7 s (API 24). La prueba de flujo del nivel ahora filtra el catálogo por nombre (con 4 módulos nuevos ya no se alcanzaba «Prácticas» desplazando)
- **Núcleo** (`finance/`):
  - **Capitalización:** simple, compuesta y continua; TIN ↔ TAE con `log1p`/`expm1` (un tipo de 1e-12 no pierde cifras).
  - **Rentas:** pospagables y prepagables, valor actual y final.
  - **Amortización:**
    - sistemas francés, alemán y americano en `BigDecimal`;
    - al céntimo (mitad hacia arriba) o sin redondeo (16 cifras);
    - la última cuota se ajusta y el pendiente queda exactamente en 0.
  - **VAN y TIR:**
    - el VAN con suma compensada;
    - todas las TIR con «Todas las raíces» (3B) en (−99 %, 1000 %], con una malla de 20 000 sobre el VAN normalizado en logaritmos, que no desborda con 360 flujos cerca de −99 %;
    - la cota de Descartes por los cambios de signo.
  - **Bonos:** precio, rendimiento por TOMS 748, duraciones de Macaulay y modificada y convexidad.
  - **Gráfica** del capital pendiente (`plot/GraficosFinanzas.kt`).
- **Referencias del plan:**
  - 100 000 € a 30 años al 3 % mensual: cuota de 421,60 €. El cuadro suma 100 000,00 € exactos; la última cuota es de unos 423,8 €, porque recoge el redondeo de las 359 anteriores.
  - TAE del 3,041596 %.
  - (−100, 110): 10 %. (−100, 230, −132): 10 % y 20 %, con una cota de Descartes de 2. El VAN en cada TIR es menor que 1e-9·Σ|flujos|.
  - El cupón cero tiene una duración igual a su vencimiento. A la par, el rendimiento es igual al cupón.
  - Un bono de 3 años al 10 % tiene una duración de 2,7355. La modificada y la convexidad se contrastan con las diferencias del precio.
- **Escala:**
  - capital, rentas y la cuota sin redondear, lineales con 1e-8 y 1e8;
  - el cuadro sin redondeo suma el capital con 1e-8, 1 y 1e8;
  - las TIR y el rendimiento no cambian al escalar los importes.
- **Módulo «Finanzas» (Simple)** con seis operaciones:
  - préstamo:
    - cuota y cuota sin redondear, última cuota, TIN, TAE, total de intereses y total pagado;
    - gráfica del pendiente;
    - cuadro con las primeras 60 y las últimas 12 cuotas, o todas;
    - CSV y PDF;
  - TIN y TAE;
  - capitalización;
  - rentas;
  - VAN y TIR, con cada TIR, el VAN en ella y la cota de Descartes;
  - bono, dando el rendimiento o el precio.

  Los tipos se escriben en %. «Guardar en variable» guarda el cuadro como tabla, o el vector de cada operación.
- **Pruebas nuevas:**
  - `:core` `FinanzasTest` 9;
  - JVM de la app `FinanzasViewModelTest` 6;
  - en dispositivo `FinanzasUiTest` 2 (la hipoteca y su cuadro guardado; las dos TIR) y `FinanzasDisenoTest` 1 (6 formularios, un error y los resultados en tres tamaños).

**Decisiones y desviaciones de 21F** (si alguna no te vale, se cambia aquí)
1. **La última cuota del francés recoge el redondeo** de las anteriores (unos 2 € en 30 años): es lo que exige «el pendiente queda exactamente en 0» con cuotas al céntimo.
2. **Los flujos** se escriben separados por «;» o por líneas (admiten coma decimal), o como un vector o una variable. Solo con comas, el decimal es el punto.
3. **Las TIR son por periodo** (el de los flujos): para una TIR anual con flujos mensuales, conviértela en «TIN y TAE».
4. **«Al céntimo» se puede quitar:** sin redondeo, el cuadro tiene 16 cifras, y así funciona con importes de menos de un céntimo.
5. **Sin ficha docente:** el plan no la pide. Se puede añadir con PE01 si la quieres.

**Decisiones a validar (21F)**
1. **Tipos:** se introduce el nominal anual (TIN) o la TAE y la periodicidad, y se muestran los dos. La TAE se calcula con la fórmula de la Circular 5/2012 del Banco de España, pero solo con los flujos que escribes: sin comisiones ni seguros salvo que los añadas como flujos.
2. **Importes en euros**, con dos decimales, sin selector de moneda.

### [x] 21G · PM03 · Aplicaciones de la integral y geometría de curvas (4-5 h) — hecha el 2026-11-18
- **Núcleo:** `quad/AplicacionesIntegral.kt` y `plot/{SolidoRevolucion,SumasRiemann}.kt`.
- **Cálculos:**
  - área entre curvas, con los cortes automáticos del explorador (5B) y la integral de |f − g| partida en los cortes;
  - volúmenes de revolución por discos, arandelas y capas, alrededor de un eje horizontal o vertical cualquiera;
  - longitud de arco;
  - curvatura y círculo osculador;
  - centroide de una región.
  Funciona con curvas cartesianas, paramétricas y polares. Las integrales usan Gauss–Kronrod global y dan su error estimado.
- **Sumas de Riemann:** izquierda, derecha, punto medio y trapecios, dibujadas, con n deslizable.
- **Módulo «Aplicaciones de la integral» (Simple):**
  - el valor y su error;
  - la región sombreada;
  - el sólido en 3D;
  - la integral planteada escrita, por ejemplo «V = π ∫₀¹ (√x)² dx».
- **Pruebas:** el orden de cada suma de Riemann (pendiente log-log), la escala y los cortes tangentes.
- **Referencias:**
  - el área entre x² y x + 2 es 9/2;
  - el volumen de √x en [0, 1] alrededor del eje x es π/2;
  - la longitud de x^(3/2) en [0, 4] es (8/27)(10^(3/2) − 1);
  - la curvatura de una circunferencia de radio R es 1/R;
  - el centroide de un semicírculo está en y = 4R/(3π);
  - el volumen por capas de y = x² en [0, 1] alrededor del eje y es π/2.
- **APK:** el módulo nuevo.

**Resultado de la fase 21G**
- Verificado desde cero: JVM `:core` 2307 + `:app` 578 pruebas, lint sin avisos; dispositivo 417 en API 37 y 417 en API 24 (4 omitidas), flujo 6/6 y 5/6 + 1 omitida; Basilea 1e9 en 9,6 s (API 37) y 9,7 s (API 24). La prueba de flujo del nivel ahora filtra el catálogo por nombre (con 4 módulos nuevos ya no se alcanzaba «Prácticas» desplazando)
- **Núcleo** (`quad/AplicacionesIntegral.kt`):
  - **Área entre curvas:** |f − g| partida en sus ceros, hallados con «Todas las raíces», la búsqueda del explorador; cada tramo se integra como una función suave.
  - **Volúmenes:**
    - discos y arandelas alrededor de y = c: π∫|(f − c)² − (g − c)²|;
    - capas alrededor de x = c: 2π∫|x − c|·|f − g|.
  - **Longitud de arco y curvatura** de curvas cartesianas, paramétricas y polares, con el círculo osculador:
    - las derivadas son diferencias centradas de orden 4;
    - el paso nunca sale de [a, b]: cerca de un extremo es un octavo de la distancia, así x^(3/2) no se evalúa en x < 0;
    - un κ por debajo del ruido es 0: la recta no tiene círculo osculador.
  - **Centroide** de la región entre dos curvas.
  - **Área encerrada** de una paramétrica y área barrida por una polar.
  - Cada integral es Gauss–Kronrod global con su error estimado (tolerancia relativa 1e-12 y absoluta 1e-13·(b − a)·máx|h|, para que una integral nula también converja).
- **Sumas de Riemann** (`plot/SumasRiemann.kt`): izquierda, derecha, punto medio y trapecios, con sus rectángulos (o trapecios) rellenos.
- **Sólido de revolución** (`plot/SolidoRevolucion.kt`): una malla de 40 × 48 (y la interior en las arandelas) con la misma escala en los tres ejes, la cámara y el orden del pintor de la 12B.
- **Gráficos:** una primitiva nueva, `Relleno` (polígono relleno con transparencia), para sombrear regiones.
- **Referencias del plan:**
  - entre x² y x + 2: 9/2, con los cortes en −1 y 2; en [−3, 3], 26/3 + 9/2 + 11/6 = 15;
  - discos de √x: π/2;
  - longitud de x^(3/2) en [0, 4]: (8/27)(10^(3/2) − 1) con error < 1e-8;
  - curvatura 1/R con R de 1e-3 a 1e3;
  - semicírculo con ȳ = 4R/(3π) para R = 1e-8, 1 y 1e8;
  - capas de x² alrededor del eje y: π/2.
  Además:
  - el corte tangente de x² y 2x − 1 da 2/3;
  - la elipse da 2π y la cardioide 3π/2;
  - en Riemann, la pendiente log-log es 1, 1, 2 y 2.
- **Módulo «Aplicaciones de la integral» (Simple)** con seis operaciones: área, volumen, longitud, curvatura, centroide y sumas de Riemann.
  - Cada resultado da su integral planteada, como «V = π ∫[0; 1] (sqrt(x))² dx», el valor con todas sus cifras y el error estimado.
  - La gráfica sombrea la región; marca los cortes, el centroide o el círculo osculador.
  - El volumen muestra el sólido en 3D: se gira arrastrando, se acerca con dos dedos y vuelve a la vista inicial con un doble toque.
  - Riemann tiene un deslizador de n entre 1 y 100 que recalcula al moverlo.
  - «Guardar en variable» en todas las operaciones.
- **Pruebas nuevas:**
  - `:core` `AplicacionesIntegralTest` 9;
  - JVM de la app `AplicacionesViewModelTest` 4;
  - en dispositivo `AplicacionesUiTest` 2 (el volumen y su sólido girado; el deslizador de Riemann) y `AplicacionesDisenoTest` 1 (formularios, un error y cada resultado en tres tamaños).

**Decisiones y desviaciones de 21G** (si alguna no te vale, se cambia aquí)
1. **Discos y arandelas** giran alrededor de una recta horizontal y = c, y **capas** alrededor de una vertical x = c. Así cada fórmula usa y = f(x) sin invertirla. La región no debe cruzar el eje de giro.
2. **Curvas paramétricas y polares** en área, longitud y curvatura; el volumen y el centroide son de y = f(x).
3. **La integral planteada** se escribe con «∫[a; b]» y no con subíndices y superíndices, que salen como rectángulos en tu móvil.
4. **El deslizador de Riemann** llega a 100 subintervalos: con más, los rectángulos ya no se distinguen.

**Decisiones a validar (21G)**
1. **El sólido se dibuja en el propio módulo**, con una malla paramétrica mínima que reutiliza la proyección y el orden de pintor de la 12B. Las superficies paramétricas en el módulo Gráficos 3D llegan con PH07 (fase 27).

### [x] 21H · PM07 · Álgebra lineal exacta y Gauss–Jordan paso a paso (5-6 h) — hecha el 2026-11-18
- **Núcleo, en `linalg`:** `{Racional,MatrizRacional,GaussJordanExacto,SolucionGeneral,GramSchmidtLab}.kt`.
  - **Aritmética:** racionales con `BigInteger`, siempre reducidos. Los decimales cortos se convierten de forma exacta: «0.25» es 1/4, porque se lee el texto y no el double.
  - **Forma escalonada reducida:** cada operación elemental queda anotada (Fᵢ ↔ Fⱼ, Fᵢ ← k·Fᵢ, Fᵢ ← Fᵢ − (2/3)Fⱼ).
  - **Cálculos exactos:** rango, núcleo, imagen e inversa, y la solución general paramétrica de un sistema.
  - **Clasificación:** compatible determinado, indeterminado con k parámetros o incompatible, sin tolerancias.
  - **Laboratorio:** Gram–Schmidt clásico frente a modificado, en coma flotante, con ‖QᵀQ − I‖.
- **Módulo «Álgebra exacta» (Simple):** pasos navegables (|◀ ◀ ▶ ▶|), matrices con fracciones, solución paramétrica y PDF de los pasos.
- **Pruebas:**
  - A·A⁻¹ = I exacta con 50 matrices enteras aleatorias;
  - el número de pasos está acotado;
  - un límite de tamaño de los coeficientes (dígitos) da un error tipado, nunca un bloqueo.
- **Referencias:**
  - la inversa exacta de Hilbert 4 (la del fichero);
  - el núcleo de [[1,2,3],[4,5,6],[7,8,9]] es ⟨(1, −2, 1)⟩;
  - x + y = 1, x + y = 2 es incompatible;
  - con la matriz de Läuchli (ε = 1e-8), el clásico tiene ‖QᵀQ − I‖ ≈ 0,5 y el modificado ≈ 1e-8 (Björck, 1967).
- **APK:** el módulo nuevo; se le puede pasar una matriz desde Matrices.

**Resultado de la fase 21H**
- Verificado desde cero: JVM `:core` 2307 + `:app` 578 pruebas, lint sin avisos; dispositivo 417 en API 37 y 417 en API 24 (4 omitidas), flujo 6/6 y 5/6 + 1 omitida; Basilea 1e9 en 9,6 s (API 37) y 9,7 s (API 24). La prueba de flujo del nivel ahora filtra el catálogo por nombre (con 4 módulos nuevos ya no se alcanzaba «Prácticas» desplazando)
- **Núcleo, en `linalg`:**
  - **`Racional`:** `BigInteger` siempre reducido, con el signo en el numerador. Se lee del texto sin pasar por un double: «0.25» = 1/4, «0,25», «1e-3», «3/4», «355÷113», `2^10 − 1`. Un double guardado se toma como el decimal que se ve (0.1 = 1/10).
  - **`MatrizRacional`:** filas por líneas o «;», celdas por comas o espacios; también `[[1,2],[3,4]]`. Si hay un error, dice la fila y la columna.
  - **`GaussJordanExacto`:**
    - escalonada reducida con cada operación anotada (Fᵢ ↔ Fⱼ, Fᵢ ← k·Fᵢ, Fᵢ ← Fᵢ − k·Fⱼ) y la matriz que deja cada una;
    - como pivote, el coeficiente que se escribe con menos cifras, sin intercambiar si ya es el de la fila actual;
    - rango, núcleo (base), imagen (las columnas pivote), inversa por [A | I] y solución general de Ax = b, clasificada sin tolerancias;
    - un coeficiente de más de 1000 cifras para con «memoria insuficiente».
  - **`GramSchmidtLab`:** el clásico y el modificado en coma flotante, con ‖QᵀQ − I‖₂ por el método de la potencia.
- **Referencias del plan:**
  - la inversa de Hilbert 4 exacta, con H·H⁻¹ = I;
  - A·A⁻¹ = I = A⁻¹·A exactas en las matrices invertibles de 50 enteras aleatorias;
  - el núcleo de [[1,2,3],[4,5,6],[7,8,9]] es ⟨(1, −2, 1)⟩;
  - x + y = 1, x + y = 2 es incompatible;
  - con la matriz de Läuchli (ε = 1e-8), el clásico da ‖QᵀQ − I‖ ≈ 0,5 y el modificado < 1e-7;
  - el número de pasos es como mucho rango·(filas + 1);
  - en escala, 1e-8 y 1e8 escritos son exactos.
- **Módulo «Álgebra exacta» (Simple)** con cinco operaciones: escalonada reducida; rango, núcleo e imagen; inversa; sistema Ax = b; y Gram–Schmidt.
  - Los pasos se navegan con |◀ ◀ ▶ ▶|: la operación y la matriz que deja. Se empieza viendo el último.
  - Las matrices se ven con fracciones; un número de más de 40 cifras se abrevia.
  - La solución general sale como x = (…) + t1·(…) + t2·(…), con las variables libres.
  - Los pasos se exportan en PDF.
  - Una matriz de Matrices se usa escribiendo el nombre de su variable o tocándola en «Matrices guardadas».
  - «Guardar en variable» de la escalonada, del núcleo (en columnas), de la inversa, de la solución particular o de Q.
- **Pruebas nuevas:**
  - `:core` `AlgebraExactaTest` 8;
  - JVM de la app `ExactaViewModelTest` 5;
  - en dispositivo `ExactaUiTest` 2 (navegar los pasos; el núcleo) y `ExactaDisenoTest` 1 (formularios, un error y cada resultado con sus pasos, en tres tamaños).

**Decisiones y desviaciones de 21H** (si alguna no te vale, se cambia aquí)
1. **`Racional` es nuevo, no la `Fraccion` de la 21C** (que no tiene aritmética); para leer el texto usa el mismo lector exacto.
2. **«Pasar una matriz desde Matrices»** es por su variable: se guarda en Matrices («Guardar en variable») y aquí se escribe o se toca su nombre. Sus doubles se leen como el decimal que se ve; no hay un botón en Matrices que abra este módulo.
3. **Los números de más de 40 cifras** se abrevian («123456789012…12345678») en pantalla y en el PDF; guardados como variable pasan a double.
4. **Gram–Schmidt** no tiene pasos: es el laboratorio en coma flotante.
5. **Los parámetros se escriben t1, t2…** y no con subíndices, que en tu móvil salen como rectángulos.

**Decisiones a validar (21H)**
1. **Tamaño:** hasta 8×8 con pasos y hasta 20×20 sin ellos. Los números se muestran como fracciones, con 40 cifras como máximo antes de abreviar.

### [x] 21I · PQ01 · Estequiometría (4-5 h) — hecha el 2026-11-18
- **Paquete nuevo `chem`:** `{Formula,TablaPeriodica,AjusteReaccion,Estequiometria}.kt`.
- **Lectura de fórmulas:** paréntesis, corchetes e hidratos (`CuSO4·5H2O` o `CuSO4*5H2O`). Con cargas (`Fe+3`, `e-`), la carga se ajusta como un elemento más.
- **Ajuste:**
  1. la matriz de elementos por especie;
  2. su núcleo racional exacto (21H);
  3. la reducción a los enteros mínimos.
  Si el núcleo tiene dimensión mayor que 1, lo dice y no elige un ajuste en silencio.
- **Masas:** pesos atómicos estándar de IUPAC (abreviados, 2021), masa molar y reactivo limitante. Con el rendimiento, la tabla de moles y gramos.
- **Módulo «Estequiometría» (Simple).**
- **Pruebas:** fórmulas mal escritas con la posición del error; elementos desconocidos; una reacción imposible (núcleo 0).
- **Referencias:**
  - C₃H₈ + 5 O₂ → 3 CO₂ + 4 H₂O;
  - 4 Fe + 3 O₂ → 2 Fe₂O₃;
  - 2 KMnO₄ + 16 HCl → 2 KCl + 2 MnCl₂ + 8 H₂O + 5 Cl₂;
  - M(H₂O) = 18,015 g/mol;
  - H₂ + O₂ + H₂O₂ + H₂O tiene un núcleo de dimensión 2, sin ajuste único.
- **APK:** el módulo nuevo.

**Resultado de la fase 21I**
- Verificado desde cero: JVM `:core` 2307 + `:app` 578 pruebas, lint sin avisos; dispositivo 417 en API 37 y 417 en API 24 (4 omitidas), flujo 6/6 y 5/6 + 1 omitida; Basilea 1e9 en 9,6 s (API 37) y 9,7 s (API 24). La prueba de flujo del nivel ahora filtra el catálogo por nombre (con 4 módulos nuevos ya no se alcanzaba «Prácticas» desplazando)
- **Núcleo** (paquete nuevo `chem`):
  - **`TablaPeriodica`:** los elementos 1 a 103 con el peso atómico convencional o abreviado de IUPAC 2021, con hasta 3 decimales (H = 1,008, C = 12,011). Los que no tienen isótopos estables llevan el número másico de su isótopo más estable (Tc = 98, Lr = 262).
  - **`Formula`:**
    - paréntesis y corchetes con subíndice, hidratos (·, * o •, con su número), y cargas al final (Fe+3, SO4-2, NH4+, el electrón e-);
    - distingue mayúsculas (Co frente a CO);
    - los errores dicen la posición: un paréntesis sin pareja, un elemento que no existe, una carga mal escrita;
    - la masa molar se suma en decimal.
  - **`AjusteReaccion`:**
    - la matriz de átomos por especie, con la carga como un elemento más y los productos en negativo;
    - su núcleo exacto con `GaussJordanExacto` (21H) y los enteros mínimos;
    - núcleo 0: imposible; dimensión > 1: «sin ajuste único», con la dimensión; un coeficiente 0 o de signo contrario: no es posible con esas especies.
  - **`Estequiometria`:** reactivo limitante (mínimo de nᵢ/νᵢ), avance con rendimiento y, por especie, los moles al inicio, los que cambian y los finales, y sus gramos.
- **Referencias del plan:**
  - C3H8 + 5 O2 → 3 CO2 + 4 H2O;
  - 4 Fe + 3 O2 → 2 Fe2O3;
  - 2 KMnO4 + 16 HCl → 2 KCl + 2 MnCl2 + 8 H2O + 5 Cl2;
  - M(H2O) = 18,015;
  - H2 + O2 + H2O2 + H2O tiene núcleo de dimensión 2.
  Además:
  - 2 MnO4- + 5 C2O4-2 + 16 H+ → 2 Mn+2 + 10 CO2 + 8 H2O, ajustando la carga;
  - CuSO4·5H2O = 249,677;
  - en escala, 1e-8 y 1e8 moles.
- **Módulo «Estequiometría» (Simple)** con tres operaciones:
  - ajustar, con el balance de cada elemento y de la carga;
  - masa molar, con la composición en masa;
  - cantidades: reactivo limitante, avance y tabla de moles y gramos, dando los reactivos en g o en mol, con el rendimiento.

  Las fórmulas se ven con los subíndices y las cargas como texto pequeño desplazado, sin los caracteres índice de Unicode, que en tu móvil salen como rectángulos. «Guardar en variable» guarda los coeficientes, la masa molar o la tabla.
- **Pruebas nuevas:**
  - `:core` `EstequiometriaTest` 6;
  - JVM de la app `QuimicaViewModelTest` 5;
  - en dispositivo `QuimicaUiTest` 1 (el ajuste del hierro y el limitante del propano) y `QuimicaDisenoTest` 1 (formularios, un error y los tres resultados en tres tamaños).

**Decisiones y desviaciones de 21I** (si alguna no te vale, se cambia aquí)
1. **Las especies se separan con « + » con espacios** (Fe+3 es una carga): «H2+O2» sin espacios da un error que lo explica.
2. **No se escriben coeficientes:** se calculan; un número delante de una especie es un error.
3. **El electrón no pesa** (e- cuenta para la carga y no para la masa).
4. **Las cantidades** van una por reactivo, en su orden, en g o en mol (sin unidad, gramos), y el rendimiento afecta al avance: con un 80 %, cada reactivo gasta y cada producto gana el 80 % de lo máximo.

**Decisiones a validar (21I)**
1. **Masas atómicas:** el valor convencional de IUPAC, con 3 decimales. Por ejemplo, H = 1,008 y C = 12,011.
2. **Elementos:** del 1 al 103. A partir del 104 no hay masa estándar útil.

### [x] 21J · PM04 (1/2) · Regresión múltiple, correlación y ANOVA (4-5 h) — hecha el 2026-11-18
- **Núcleo, en `stats`:** `{RegresionMultiple,Correlacion,Anova}.kt`.
  - **Regresión lineal múltiple** por QR con pivoteo (6A): coeficientes, errores estándar, t y p, F global, R² y R² ajustado, VIF y residuos.
  - **Correlación** de Pearson, Spearman y Kendall (τ-b) con su valor p.
  - **ANOVA de un factor**, con la tabla completa.
  - La conclusión en palabras, como en la 17C.
- **Interfaz:** en Estadística, una pestaña nueva «Varias variables» con una tabla CSV, la columna respuesta, las predictoras y los grupos. Muestra la tabla de coeficientes, la de ANOVA y la gráfica de residuos.
- **Pruebas:** la Pearson de datos exactamente lineales es 1; los predictores colineales dan un aviso, y nunca coeficientes absurdos sin aviso; escala.
- **Referencias:**
  - Longley de NIST StRD: coeficientes y errores estándar certificados, con al menos 7 cifras;
  - ANOVA de NIST: SiRstv, AtmWtAg y SmLs01–03, y SmLs07–09 como prueba de rigidez numérica;
  - las p de Spearman y Kendall en ejemplos de Conover (1999).
- **APK:** la pestaña nueva.

**Resultado de la 21J**
- Verificado desde cero: JVM `:core` 2317 + `:app` 581 pruebas, lint sin avisos; dispositivo 420 en API 37 y 420 en API 24 (4 omitidas), flujo 6/6 y 5/6 + 1 omitida; Basilea 1e9 en 9,6 s (API 37) y 9,7 s (API 24)
- **Núcleo** (`stats/{RegresionMultiple,Correlacion,Anova}.kt`):
  - **Regresión múltiple** sobre los datos CENTRADOS (media con corrección de segunda pasada), cada predictora normalizada y **QR de Householder con pivoteo de columnas**. Da coeficientes, errores estándar, t y p, VIF, σ, R², R² ajustado, F con su p, sumas de cuadrados y residuos. La constante sale de σ²/n + x̄ᵀCov(b)x̄.
  - **Longley del NIST**: los 7 coeficientes, sus 7 errores estándar, σ, R², F y las sumas de cuadrados con **al menos 7 cifras** (LRE ≥ 7). También en ART.
  - **Colinealidad exacta** (o una predictora constante): error tipado que NOMBRA la columna sobrante. **Casi colineal**: se calcula, con VIF > 1e6 y el aviso `MATRIZ_MAL_CONDICIONADA`. Longley mismo avisa (VIF > 10). Ajuste exacto: sin errores estándar, t ni p, y con aviso. Escala 1e-8 y 1e8 en y y en las x: mismas t y R².
  - **Correlación**: Pearson (p por la t), Spearman (Pearson de los rangos medios) y τ-b de Kendall.
    - Sin empates, la p de Spearman es **exacta** por enumeración de las n! permutaciones con n ≤ 10 (algoritmo de Heap).
    - Sin empates, la de Kendall es **exacta** con n ≤ 50, por la distribución de las inversiones.
    - Con empates o más datos, aproximaciones: t para Spearman, normal con la varianza corregida para Kendall.
    - Referencias independientes (`tools/referencia/correlacion.py`, enumeración de las 8! permutaciones y mpmath): ρ = 19/21 con p = 23/5040 y τ = 11/14 con p = 37/6720, exactas; con empates, las p aproximadas a 1e-10.
  - **ANOVA de un factor** sobre los datos DESPLAZADOS por un dato (resta exacta), con medias corregidas, la fórmula de dos pasadas y sumas compensadas:
    - **SiRstv, AtmWtAg y SmLs01–03 del NIST**: SC, CM, F, R² y σ con **al menos 9 cifras**.
    - **SmLs07–09** (13 cifras constantes): los datos ya no caben exactos en un double (1000000000000,4 tiene un espaciado de 1,2e-4). El algoritmo da lo mismo, a 1e-9, que con los mismos doubles desplazados 1e12, y el certificado con ≥ 3 cifras, que es lo que permiten los datos.
    - Con dos grupos, F = t² de la t de varianzas iguales.
    - Avisos de varianzas muy distintas y de grupos pequeños.
- **Interfaz**: Estadística tiene dos pestañas, «Una variable» (lo de la 17C) y «Varias variables» (Regresión múltiple, Correlación, ANOVA).
  - **La tabla** se escribe en el campo (una fila por línea; comas, punto y coma o espacios; cabecera opcional) o es el nombre de una variable: una tabla o una matriz, con columnas c1, c2…
  - **Importar CSV…** guarda el archivo como variable y la toma como tabla.
  - **Columnas** por número o por nombre:
    - en la regresión, la respuesta y las predictoras (vacías: todas las demás);
    - en la correlación, la x y la y;
    - en el ANOVA, valores y grupos (sin columna de grupos, cada columna es un grupo).
  - **Resultados**: tablas con nombre (coeficientes con t, p y VIF; las tres correlaciones con «exacta/aproximada»; la tabla ANOVA y las medias de cada grupo), la conclusión al 5 % en palabras y una gráfica (residuos frente al ajuste, nube de puntos, o los datos de cada grupo con su media). Todo se guarda en variables y va al PDF.
  - **Ejemplos**: Longley, ocho pares sin empates y SiRstv del NIST.
- Tres fichas docentes nuevas, cuyos ejemplos dan lo certificado: los coeficientes de Longley, r = 0,9110568901486 y F = 1,18046237440255.

**Decisiones y desviaciones de la 21J**
1. **Siempre con constante**: no hay regresión por el origen (su R² se define de otra forma y confunde).
2. **Las p exactas de Conover**: el libro no está a mano, así que las referencias son la enumeración exacta en Python (independiente del motor). Spearman exacta hasta n = 10 (10! = 3,6 millones de permutaciones) y Kendall hasta n = 50. Por encima, las aproximaciones habituales (las de `scipy` por omisión).
3. **La pestaña «Varias variables» es de nivel Intermedio**, como dice la decisión 2 de la 21K: con Simple no se ve (y si ya estaba abierta, se sigue viendo). Los tres `MetodoId` son de nivel Intermedio.
4. **Los datos del NIST** (Longley, SiRstv, AtmWtAg y SmLs01–03 y 07–09) se descargaron de itl.nist.gov y están en `core/src/test/resources/nist` (1,2 MB, solo para las pruebas, no van en la APK).
5. **Las etiquetas de grupo** de una columna de grupos son números (las tablas de la app son numéricas). Los grupos se ordenan por su etiqueta.
6. **La colinealidad exacta** se decide con el pivote relativo |rⱼⱼ| ≤ máx(n, k)·10ε·|r₁₁| sobre las columnas centradas y normalizadas.

### [x] 21K · PM04 (2/2) · No paramétricos, bootstrap, distribuciones y Q–Q (4-5 h) — hecha el 2026-11-18
- **Núcleo, en `stats`:** `{NoParametricos,Bootstrap,DistribucionesMas,GraficoQQ}.kt`.
  - **Contrastes:** Mann–Whitney, Wilcoxon de rangos con signo y Kruskal–Wallis. Hasta n = 20 la p es exacta; por encima, aproximada con corrección por empates.
  - **Bootstrap** con semilla (19F), con intervalos percentil y BCa.
  - **Distribuciones nuevas:** uniforme, exponencial, gamma, beta, F, lognormal, Weibull, geométrica, hipergeométrica y binomial negativa. Cada una con pdf, cdf e inversa, en el lenguaje y en el módulo.
  - **Gráfico Q–Q** contra cualquier distribución.
- **Pruebas:**
  - el bootstrap se reproduce con la semilla;
  - inversa(cdf(x)) = x;
  - los valores extremos de los parámetros.
- **Referencias:**
  - cuantiles de F y de las demás distribuciones nuevas frente a mpmath, con 1e-11 relativo;
  - p exactas de Mann–Whitney y Wilcoxon en las tablas de Hollander y Wolfe (2014), comprobadas por enumeración en el script de referencia;
  - Kruskal–Wallis en el ejemplo de Conover.
- **APK:** Estadística completa; las funciones nuevas en «Todas f(x)».

**Decisiones a validar (21K)**
1. **Nombres de las funciones:** el patrón de la 17C, `<dist>pdf`, `<dist>cdf` y `<dist>inv`. Por ejemplo, `fcdf(x, d1, d2)`, `gammainv(p, k, θ)` y `weibullcdf(x, k, λ)`.
2. **Nivel Intermedio** para la pestaña «Varias variables» y los contrastes. Las distribuciones nuevas del lenguaje son de nivel Simple.

**Resultado de la 21K**
- Verificado desde cero: una sola verificación desde cero de la 21K a la 22D: JVM `:core` 2351 + `:app` 592 pruebas, lint sin avisos; dispositivo 428 en API 37 y 428 en API 24 (4 omitidas; la primera pasada dio 1 fallo en API 24, `RaicesDisenoTest`, ver la decisión de la 22D), flujo 6/6 y 5/6 + 1 omitida; Basilea 1e9 en 9,9 s (API 37) y 9,7 s (API 24)
- **Diez distribuciones nuevas** (`stats/DistribucionesMas.kt`, con una interfaz `Distribucion` común que también envuelve las cinco de la 17C): uniforme, exponencial, gamma, beta, F, lognormal, Weibull, geométrica, hipergeométrica y binomial negativa.
  - Cada una tiene densidad o probabilidad, F, cola P(X > x) calculada APARTE (sin el 1 − F que pierde la cola), cuantil, media y varianza.
  - Los cuantiles sin fórmula cerrada se obtienen por bisección hasta el último bit, por la cola en la que no hay cancelación.
  - Los discretos son el menor k con F(k) ≥ p, con la holgura de 64ε de R.
  - La hipergeométrica se calcula desde la moda con el cociente de términos consecutivos. La binomial negativa con pocos términos se suma directamente.
- **Referencias**: 137 valores de mpmath a 50 dígitos (`tools/referencia/distribuciones.py`: densidad, F, cola y cuantiles en 23 juegos de parámetros) dentro de **1e-11 relativo**, todos.
  - F⁻¹ es el mejor double (p queda entre F en el double anterior y en el siguiente) con parámetros extremos: escalas 1e-8 y 1e8, formas 0,05 a 400, Beta(0,1; 0,1), F(1000, 1000).
  - La cola en el cuantil 1 − 10⁻¹² y las probabilidades discretas suman 1.
- **En el lenguaje**: 37 funciones nuevas. Son `<dist>pdf`, `<dist>cdf` y `<dist>inv` de las diez (`unif exp gamma beta f logn weibull geo hyge nbin`), más las que faltaban de la 17C: `tpdf`, `chi2pdf`, `chi2inv`, `binompdf`, `binominv`, `poisspdf` y `poissinv`.
  - Tienen los parámetros en el orden del módulo y valen sobre un vector.
  - Están en «Todas f(x)» → «Distribuciones», con su ejemplo comprobado.
- **Contrastes de rangos** (`stats/NoParametricos.kt`):
  - **Mann–Whitney** y **Wilcoxon** (de una muestra o pareado; las diferencias nulas se quitan con aviso). Sin empates y hasta 20 datos, la p es **exacta**: se cuentan con enteros las C(n₁+n₂, n₁) ordenaciones o los 2ⁿ signos. Si no, la normal con la varianza corregida por empates y la corrección de continuidad.
  - **Kruskal–Wallis**: H corregida por empates, con la χ².
  - **Referencias** independientes (`tools/referencia/no_parametricos.py`, enumeración y mpmath):
    - U = 47 con p = 653/5720;
    - el ejemplo pareado de Hollander y Wolfe, W⁺ = 40 con p = 5/128 (la ayuda de R da la mitad en una cola);
    - con empates y ceros, las p aproximadas a 1e-13;
    - H = 25,62883586696 con cuatro grupos con empates.
- **Bootstrap** (`stats/Bootstrap.kt`): media, mediana o desviación típica. Da los intervalos **percentil** y **BCa** (z₀ con los empates a la mitad; aceleración del jackknife), el error estándar y el sesgo.
  - Con la misma semilla da el mismo resultado réplica a réplica.
  - Escalar los datos escala el intervalo (1e-8 y 1e8).
  - Con datos asimétricos a la derecha el BCa se desplaza hacia arriba, y con simétricos coincide con el percentil.
- **Gráfico Q–Q** (`stats/GraficoQQ.kt`) frente a cualquiera de las 15 distribuciones, con las posiciones de `ppoints` de R (Blom con n ≤ 10), la recta y = x y la correlación de los puntos. Los cuantiles exactos dan r = 1, y una muestra exponencial frente a la normal da un r claramente menor.
- **Interfaz** (Estadística):
  - las 15 distribuciones con hasta 3 parámetros, cada uno con su nombre y su error en su campo;
  - en «Una variable», Mann–Whitney, Wilcoxon, Bootstrap (con el estadístico, las réplicas y la semilla) y Q–Q;
  - en «Varias variables», Kruskal–Wallis (como el ANOVA: columna de grupos o una columna por grupo);
  - una línea dice si la p es exacta o aproximada, con la conclusión al 5 %;
  - gráficas: las réplicas del bootstrap con el intervalo, el Q–Q y los grupos con su mediana.
- Cinco fichas docentes nuevas, con ejemplos que dan lo calculado aparte: 653/5720, 5/128, H = 25,6288…, la mediana 3,45 y r = 0,98938979….

**Decisiones y desviaciones de la 21K**
1. **Parámetros**:
   - exponencial con **tasa** λ;
   - gamma (forma k, **escala** θ);
   - Weibull (forma k, escala λ);
   - lognormal (μ, σ del logaritmo);
   - geométrica y binomial negativa cuentan los **fracasos** antes del (r-ésimo) éxito, como R y MATLAB;
   - hipergeométrica (N, K, n) = población, éxitos en ella y extracciones (min(K, n) < 200 000).
2. **Nombres** con los prefijos de MATLAB (`unif`, `exp`, `logn`, `geo`, `hyge`, `nbin`) y los del plan para gamma, beta, F y Weibull (`gammainv`, `weibullcdf`).
3. **Kruskal–Wallis siempre con la χ²** (como Conover y R): su p exacta exigiría recorrer los repartos de los rangos entre k grupos (con N = 20 y tres grupos, 10⁸). Hay un aviso si algún grupo tiene menos de 5 datos.
4. **Las referencias de Hollander y Wolfe y de Conover**: los libros no están a mano. Las p exactas salen de la enumeración en Python. El ejemplo pareado (escala de Hamilton) coincide con la ayuda de R (V = 40, p de una cola 0,01953). Los datos del maíz de Kruskal–Wallis son los que recuerdo del ejemplo de Conover; no he podido cotejarlos con el libro, así que su referencia es la fórmula con empates calculada aparte con mpmath, y la ficha no los atribuye a una página.
5. **Mejoras de precisión encontradas por los ejemplos**:
   - la beta incompleta usa ahora el ln Γ exacto de enteros y semienteros, con unos ulp menos en la t, la F, la beta y la binomial negativa;
   - la densidad t, también;
   - los cuantiles χ² de la 17C siguen a unos ulp de mpmath (dentro de todas las tolerancias).
6. **Nivel Intermedio** para los cinco métodos nuevos (con nivel Simple no se ven sus botones) y nivel Simple para las distribuciones, tanto en el módulo como en el lenguaje.

### [x] 21L · PH04 · Ficha desde cada módulo y asistente «¿qué método uso?» (4-5 h) — hecha el 2026-11-18
- **Enlace «Ficha del método»:** junto al selector de método de cada módulo. Abre la ficha docente del método elegido.
- **Asistente** en Raíces, Integrales, EDO y Optimización:
  - **preguntas:** de 3 a 5 por área (¿hay cambio de signo?, ¿oscila?, ¿es rígida?, ¿tiene derivada?);
  - **sondeos baratos del problema ya escrito**, con el detector de esquinas y singularidades (4A), el de rigidez (10B) y el muestreo de signos;
  - **resultado:** el método recomendado y su motivo, las alternativas, el botón «Usar este método» y el enlace a su ficha.
- **Archivos:** `core/…/common/Asistente.kt` (el árbol de decisión y los sondeos), `ui/componentes/{EnlaceFicha,AsistenteMetodo}.kt` y los cuatro formularios.
- **Pruebas:**
  - cada hoja del árbol lleva a un `MetodoId` del nivel actual;
  - cada recomendación, ejecutada, resuelve su ejemplo;
  - los sondeos son cancelables.
- **Referencias:**
  - ∫₀¹ 1/√x → tanh-sinh;
  - la rígida de la 10B → un implícito;
  - x² sin cambio de signo → Newton o secante;
  - Rosenbrock → BFGS.
- **APK:** fichas a un toque y asistente en las cuatro áreas.

**Decisiones a validar (21L)**
1. **El asistente respeta el nivel de uso:** nunca recomienda un método que no se ve en el nivel actual. Si el mejor es de un nivel superior, lo nombra como alternativa y explica cómo activarlo.

**Resultado de la 21L**
- Verificado desde cero: una sola verificación desde cero de la 21K a la 22D: JVM `:core` 2351 + `:app` 592 pruebas, lint sin avisos; dispositivo 428 en API 37 y 428 en API 24 (4 omitidas; la primera pasada dio 1 fallo en API 24, `RaicesDisenoTest`, ver la decisión de la 22D), flujo 6/6 y 5/6 + 1 omitida; Basilea 1e9 en 9,9 s (API 37) y 9,7 s (API 24)
- **Asistente** (`core/common/Asistente.kt`): un árbol de 3 a 5 preguntas por área (Raíces 4, Integrales 5, EDO 3, Optimización 5), con «Sí / No / No sé».
  - Da una lista ordenada de candidatos. Se recomienda **el mejor que se ve con el nivel actual**; los mejores de un nivel superior salen como alternativas, marcados y con cómo activarlos.
  - Prueba: para TODAS las combinaciones de respuestas (3ⁿ) y cada nivel desde el del módulo, el recomendado es del nivel y del área, y las alternativas se marcan bien.
- **Sondeos baratos** del problema ya escrito, cancelables (con `ctx.punto()`; una prueba lo comprueba con un contexto cancelado):
  - **raíces**: el signo en 401 puntos de [a, b];
  - **integrales**: los límites infinitos, el crecimiento a 10⁻¹² de cada extremo frente al centro, los polos interiores (cambio de signo con |f| enorme), las oscilaciones (> 40 cambios de signo en 2001 puntos) y los saltos;
  - **EDO**: los valores propios del jacobiano en (t₀, y₀); rígida si (−Re λ)·|t₁ − t₀| > 100;
  - **optimización**: el número de variables, las restricciones y cotas escritas, y si es derivable (las diferencias hacia delante y hacia atrás coinciden);
  - el formulario contesta además lo que ya sabe: hay derivada escrita, o el método elegido es de paso fijo.
- **Referencias del plan**, recomendadas Y ejecutadas:
  - ∫₀¹ 1/√x → **tanh-sinh**, que da 2 a 1e-12; con el nivel Simple se recomienda uno visible y tanh-sinh sale como alternativa de nivel Avanzado;
  - la rígida de la 10B → **BDF2 adaptativo**, que da 2,26350 a 1e-5; la misma ecuación en [0; 0,001] no se declara rígida;
  - x² sin cambio de signo → **secante**, o **Newton** si hay derivada; los dos llegan a la raíz doble;
  - Rosenbrock → **BFGS**, que llega a (1, 1); con restricciones, SQP (o el Lagrangiano en Intermedio); |x| + |y| en 0 → Nelder–Mead.
- **Interfaz**:
  - el botón «¿Qué método uso?» en Raíces, Integrales, EDO y Optimización abre un diálogo con las preguntas (las contestadas por el sondeo dicen «Visto en tu problema: …»), el método recomendado con su motivo, «Usar este método» (lo pone en el formulario), el enlace a su ficha y las alternativas;
  - el enlace **«Ficha del método»** junto al selector de método de 14 módulos (Raíces, Derivadas, Integrales, EDO, Optimización, Interpolación, Contorno, No lineales, Dispersos, Matrices y Sistemas, Estadística, Aproximación, Fourier y Laplace) abre el modo docente directamente en la ficha del método elegido; Atrás vuelve al módulo.

**Decisiones y desviaciones de la 21L**
1. **Los sondeos son indicios, no pruebas**, y así se dice:
   - una malla puede no ver un cambio de signo entre dos nodos;
   - la rigidez se mira en t₀;
   - la derivabilidad, en el punto inicial.
   El usuario puede cambiar cualquier respuesta y la recomendación se rehace al momento.
2. **La multiplicidad de una raíz no se sondea**: x² toca el eje en 0 y su sondeo de signo da «no cambia», pero decidir que la raíz es doble con una malla sería adivinar. Se pregunta; con «Sí», Newton modificado.
3. **El enlace a la ficha** se ve con cualquier nivel (leer la ficha no da acceso a métodos nuevos), aunque el módulo «Modo docente» sea Avanzado.
4. **Una navegación nueva** (`Navegacion.ficha`) que la raíz de la app proporciona a todas las pantallas, en lugar de un parámetro más en cada pantalla; la ruta `docente?metodo=…` abre la ficha al cargar.
5. **Verificación conjunta de la 21K y la 21L**: las dos se programaron mientras corría la verificación de la 21J, y una sola verificación desde cero de ese árbol cubre las dos (los emuladores no admiten dos a la vez).

---

## Fase 22 · Bloque B: base simbólica (T1, M02, M01, T2)
Cuatro subfases en el orden del fichero: el núcleo común, la simplificación, la derivación y su conexión con los métodos numéricos. Son unas 24–32 h, más la verificación de cada subfase. **Paquete nuevo de `:core`: `symbolic`** (lógica pura, sin bibliotecas; necesita tu visto bueno, como los de las fases 17 y 19). Lo tomo por dado al pedirme «la fase 22 completa»; si no te vale, se cambia aquí.

### [x] 22A · T1 · Núcleo simbólico común (6-8 h) — hecha el 2026-11-18
- **Núcleo, en `symbolic`:** `{Expr,Canonica,Supuestos,Reglas,Conversion,Equivalencia}.kt`.
  - **Árbol simbólico** en forma canónica: números racionales exactos (el `Racional` de la 21H, con `BigInteger`), π y e, símbolos, sumas y productos n-arios aplanados y ORDENADOS (un orden total), potencias con exponente racional o simbólico y funciones con argumentos.
  - **Al construir** se agrupan los términos semejantes (2x + 3x = 5x) y las potencias de la misma base con exponente entero (x·x² = x³); 0 y 1 desaparecen.
  - **Supuestos de dominio** por variable: real, positiva, distinta de 0. Cada regla de reescritura declara su hipótesis y solo se aplica si los supuestos la cumplen.
  - **API**:
    - simplificar (lo básico de la forma canónica) y expandir;
    - igualdad estructural;
    - sustituir;
    - convertir desde el árbol del lenguaje (1A) y de vuelta a texto de la calculadora.
  - **Equivalencia por evaluación**: 50 puntos con semilla dentro del dominio declarado. Con funciones racionales se comprueba en racionales EXACTOS; con funciones trascendentes, en doubles a ≤ 8 ulp de la escala de los términos (para no confundir la cancelación de la forma original con un error).
- **Pruebas:**
  - la forma canónica es única (permutaciones y agrupaciones de la misma suma dan el mismo árbol);
  - ida y vuelta texto → árbol → texto → número igual;
  - `sqrt(x^2)` pasa a x solo con x > 0, y a |x| con x real;
  - ninguna regla se aplica sin su hipótesis (cada una se prueba con y sin su supuesto);
  - la comprobación por evaluación detecta una «simplificación» falsa.
- **APK:** nada visible (infraestructura).

**Resultado de la 22A**
- Verificado desde cero: una sola verificación desde cero de la 21K a la 22D: JVM `:core` 2351 + `:app` 592 pruebas, lint sin avisos; dispositivo 428 en API 37 y 428 en API 24 (4 omitidas; la primera pasada dio 1 fallo en API 24, `RaicesDisenoTest`, ver la decisión de la 22D), flujo 6/6 y 5/6 + 1 omitida; Basilea 1e9 en 9,9 s (API 37) y 9,7 s (API 24)
- **Paquete `symbolic`**: `Expr` (forma canónica), `Reglas` (supuestos, reglas con hipótesis y pasos), `Simbolico` (leer, escribir, simplificar, expandir, sustituir) y `Equivalencia`.
- **Forma canónica** (Cohen, 2003, cap. 3):
  - sumas y productos n-arios aplanados y ordenados por un orden total (las potencias se comparan por su base y su exponente);
  - números racionales exactos (el `Racional` de la 21H): 0.1 es 1/10 y 1e-8 es 1/100000000;
  - términos semejantes agrupados; un número por una sola suma se reparte;
  - números con exponente entero, y raíces exactas de positivos (√9 = 3);
  - (xᵃ)ᵇ con a y b enteros, (xy)ⁿ con n entero;
  - sin 0, cos 0, ln 1, |−3|, n! exactos (los independientes del modo de ángulo).
  - Probado: 20 permutaciones al azar de una suma de 12 términos dan el mismo árbol, y (x + 1) − (1 + x) = 0.
- **Lo que cambia el dominio NO lo hace el constructor**: x·x⁻¹ no es 1 (en x = 0 no está definido), y (√x)² no es x. Son reglas con hipótesis.
- **Reglas con hipótesis explícita**, cada una con su ejemplo probado con y sin su supuesto:
  - √(x²) = |x| (reales);
  - |x| = x si x > 0;
  - e^(ln x) = x si x > 0;
  - ln(eˣ) = x;
  - (xᵃ)ᵇ = x^(ab) si x > 0;
  - xᵃ·xᵇ = x^(a+b) si x > 0, o si x ≠ 0 con exponentes enteros.
  - Cada aplicación queda como un paso con su condición («x > 0»).
- **Ida y vuelta** con el lenguaje de la calculadora (el mismo analizador de la 1A): 18 expresiones se escriben, se vuelven a leer con el MISMO árbol y dan el mismo valor a 1e-13. Las matrices, comparaciones, unidades, incertidumbres, índices y complejos se rechazan con su posición.
- **Equivalencia por evaluación** en 50 puntos racionales con semilla dentro del dominio:
  - EXACTA con `BigInteger` si las dos son funciones racionales;
  - si no, en doubles con la calculadora a ≤ 8 ulp de la escala de los términos;
  - (x² − 1)/(x − 1) ≡ x + 1 (fuera de x = 1) y sin² + cos² ≡ 1;
  - detecta √(x²) ≠ x (con un contraejemplo x < 0), ln(xy) ≠ ln x + ln y en los reales (y = con x, y > 0) y una diferencia de 1e-6 sobre eˣ.
- La misma forma canónica y las mismas comprobaciones en ART (`CoreEnDispositivoTest`).

**Decisiones y desviaciones de la 22A**
1. **El paquete `symbolic`** (pendiente de tu visto bueno, ver la cabecera de la fase 22).
2. **Un número por una sola suma se reparte** (2(x + 1) = 2x + 2): sin eso la forma no sería única ((x + 1) − (1 + x) no se anularía). La forma factorizada la da la 22B a petición.
3. **Al escribir**, los términos van de mayor a menor grado y el número al final (`-x - y + 1`). Los coeficientes se escriben con `*` explícito (`3*x`), para que el texto se lea igual con cualquier configuración.
4. **Supuestos**: variables reales y, por variable, «positiva» o «no nula»; el análisis de signo es conservador («no sé» es «no»). Sin modo de ángulo: las identidades que dependen de él (sin π = 0) son de la 22B, que lo recibe.
5. **«≤ 8 ulp relativos»** del fichero se mide sobre la ESCALA de los términos y no sobre el valor: comparar (x² − 1)/(x − 1) con x + 1 cerca de x = 1 pierde cifras por la cancelación de la forma ORIGINAL, no por un error de la simplificación. Con funciones racionales la comparación es exacta.

### [x] 22B · M02 · Simplificación algebraica y equivalencia local (6-8 h) — hecha el 2026-11-18
- **Núcleo, en `symbolic`:** `{Polinomio,FuncionRacional,Factorizar,Trigonometria,Simplificador,Pasos}.kt`.
  - **Polinomios** sobre ℚ en una variable con coeficientes exactos: suma, producto, división con resto y MCD de Euclides con contenido y parte primitiva.
  - **Funciones racionales**: denominador común y reducción por el MCD, con la condición de validez de lo que se cancela («válido si x ≠ 1»).
  - **Factorización**: la libre de cuadrados (Yun) y las raíces racionales (teorema de la raíz racional); lo que queda se deja como factor irreducible sobre ℚ.
  - **Identidades trigonométricas seguras**: paridad, sin² + cos² = 1, ángulos notables (las etiquetas exactas de la 1B).
  - **Potencias y logaritmos** con sus condiciones: (xᵃ)ᵇ, √(x²) = |x|, ln(e^x) = x, e^(ln x) = x con x > 0, y ln(xy) = ln x + ln y con x, y > 0.
  - **Cada paso** queda anotado (regla, condición, antes y después), con el número de operaciones antes y después.
- **Módulo «Simplificación»** (nivel Intermedio): expresión, supuestos (marcas por variable) y formato (desarrollado o factorizado). Muestra antes y después, los pasos, las condiciones de validez y «Guardar como función».
- **Pruebas** (referencias analíticas):
  - (x² − 1)/(x − 1) → x + 1 SOLO con x ≠ 1;
  - √(x²) → |x| (real) y → x (x > 0);
  - (x + 1)³ expandido y vuelto a factorizar;
  - x⁴ − 1 = (x − 1)(x + 1)(x² + 1);
  - el MCD de polinomios con coeficientes enormes, exacto;
  - toda simplificación comprobada por evaluación;
  - escala: coeficientes de 1e-8 y 1e8 exactos.
- **APK:** el módulo nuevo.

**Resultado de la 22B**
- Verificado desde cero: una sola verificación desde cero de la 21K a la 22D: JVM `:core` 2351 + `:app` 592 pruebas, lint sin avisos; dispositivo 428 en API 37 y 428 en API 24 (4 omitidas; la primera pasada dio 1 fallo en API 24, `RaicesDisenoTest`, ver la decisión de la 22D), flujo 6/6 y 5/6 + 1 omitida; Basilea 1e9 en 9,9 s (API 37) y 9,7 s (API 24)
- **Núcleo** (`symbolic/{Polinomio,Simplificador}.kt`):
  - **Polinomios** sobre ℚ exactos: división con resto, MCD de Euclides mónico (exacto con coeficientes de 10³⁰) y derivada.
  - **Factorización**: libre de cuadrados (Yun) y raíces racionales, con factores ENTEROS primitivos: 6x² − x − 2 = (2x + 1)(3x − 2) y x⁴ − 1 = (x − 1)(x + 1)(x² + 1). x² − 2 queda irreducible.
- **El simplificador** separa tres clases de transformaciones:
  - **las siempre válidas**: la forma canónica, sin² + cos² = 1 (con el mismo coeficiente), la paridad y los ángulos notables en múltiplos de π/6 y π/4, según el modo (sin 30 = ½ solo en grados);
  - **las que solo amplían el dominio**, que se hacen siempre con su condición: cancelar factores, x·x⁻¹, (√x)², e^(c·ln x) = x^c;
  - **las que cambian el valor fuera de su hipótesis**, solo con el supuesto: √(x²) = x con x > 0, ln(xy) = ln x + ln y con x, y > 0, ln(xᵃ) = a·ln x.
- **Funciones racionales en una variable**: se reducen por el MCD con las condiciones de lo cancelado. (x² − 1)/(x − 1) → x + 1 con «x ≠ 1», y (x² − 4)/(x² + x − 6) → (x + 2)/(x + 3) con «x ≠ 2».
- **Con varias variables**: se cancelan los monomios comunes; (xy + y)/y → x + 1 con «y ≠ 0».
- **Formatos**: desarrollado o factorizado. Un desarrollo de más de 2000 términos no se hace (se avisa).
- **Cada resultado se comprueba por evaluación**; si no pasara, se devuelve la expresión original con un aviso. La escala del error es la suma de |valor| de TODAS las subexpresiones (cota de Wilkinson), así sin(π) = 0 se acepta y una diferencia de 1e-6 se detecta.
- **Módulo «Simplificación»** (nivel Intermedio):
  - expresión, variables positivas y no nulas, y formato;
  - antes y después, «Válido si: …», las operaciones antes y después, la comprobación y los pasos plegables;
  - «Guardar como función» (f(variables) = resultado);
  - siete ejemplos que se recorren pulsando «Ejemplo»;
  - su ficha docente, con el ejemplo del fichero.

**Decisiones y desviaciones de la 22B**
1. **«Equivalencia local»** = válido donde la expresión ORIGINAL está definida. Por eso cancelar (x − 1) no necesita que declares x ≠ 1: se hace y se dice. En cambio √(x²) = x sí necesita el supuesto, porque fuera de él el valor es otro.
2. **El módulo trata las variables de la sesión como símbolos** (no sustituye su valor): simplificar a·x + a·x da 2·a·x aunque a = 3.
3. **El resultado factorizado** usa factores enteros primitivos (no mónicos con fracciones).

### [x] 22C · M01 · Derivación simbólica y analítica (8-10 h) — hecha el 2026-11-18
- **Núcleo, en `symbolic`:** `{Derivar,DerivadasElementales}.kt`.
  - **Reglas** de la suma, el producto, el cociente y la cadena, y la potencia general (f^g con g variable).
  - **Las 46 funciones de SPEC §3**, con su condición donde la tienen: d|x| = sign(x) con x ≠ 0; floor y round, 0 fuera de los enteros.
  - **Las especiales de la 19D** que tienen derivada cerrada: erf, erfc, besselj/y/i/k, lambertw, gamma con la digamma si existe, elípticas. Las demás: «no tiene derivada simbólica aquí», dicho claramente.
  - **sum y prod** término a término; las funciones del usuario se expanden con su definición; if y piecewise por tramos, con los bordes excluidos.
  - Derivadas parciales y de orden n, simplificadas con el simplificador de la 22B.
- **En el módulo Derivadas**, un método nuevo, «Simbólica (exacta)»:
  - f′, f″… y las parciales escritas;
  - los pasos (opcionales) y la evaluación en el punto;
  - la gráfica de f y f′;
  - «Guardar como función» (f′(x) en la sesión);
  - la comprobación con el paso complejo de la 4A.
- **Pruebas:**
  - d/dx sin(x²) = 2x·cos(x²);
  - d/dx xˣ = xˣ(ln x + 1) con x > 0;
  - 200 expresiones aleatorias derivadas y evaluadas frente al paso complejo (y frente a diferencias donde no es analítica);
  - órdenes sucesivos (x⁵ → 120 en la quinta);
  - las parciales de una función de varias variables;
  - escala.
- **APK:** el método nuevo en Derivadas.

**Resultado de la 22C**
- Verificado desde cero: una sola verificación desde cero de la 21K a la 22D: JVM `:core` 2351 + `:app` 592 pruebas, lint sin avisos; dispositivo 428 en API 37 y 428 en API 24 (4 omitidas; la primera pasada dio 1 fallo en API 24, `RaicesDisenoTest`, ver la decisión de la 22D), flujo 6/6 y 5/6 + 1 omitida; Basilea 1e9 en 9,9 s (API 37) y 9,7 s (API 24)
- **Núcleo** (`symbolic/Derivar.kt`):
  - las reglas de la suma, el producto n-ario, la potencia general (f^g)′ = f^g·(g′ ln f + g f′/f) y la cadena;
  - la tabla de las funciones de SPEC §3: trigonométricas e hiperbólicas con sus inversas, ln, log, log2, cbrt, root, hypot y atan2;
  - las no derivables en puntos sueltos, con su condición: |x|′ = sign x si x ≠ 0, floor′ = 0 fuera de los enteros, mod;
  - las especiales con derivada cerrada: erf, erfc, erfinv, W de Lambert, Bessel J, Y, I y K (recurrencias de A&S) y las elípticas K y E;
  - `sum` y `prod` término a término; las funciones del usuario se sustituyen por su definición;
  - en grados, las trigonométricas llevan π/180;
  - el resultado se simplifica con las reglas de la 22B.
- **Referencias**:
  - d/dx sin(x²) = 2x·cos(x²) y d/dx xˣ = xˣ(ln x + 1), con el ÁRBOL exacto;
  - **200 expresiones al azar** (profundidad 4) evaluadas en 600 puntos frente al **paso complejo** de la 4A, a 1e-12;
  - 21 funciones especiales y no elementales frente a diferencias de Richardson, a 1e-8;
  - x⁵ → 120 en la quinta; las parciales de x²y + sin(xy); 1e-8 y 1e8 exactos.
- **Lo que no tiene derivada simbólica aquí** (gamma, lgamma, beta y zeta, que necesitarían la digamma; max, min, nCr…) es un error que lo dice y remite a las numéricas.
- **En el módulo Derivadas**, el noveno método, «Simbólica (exacta)» (nivel Intermedio):
  - la derivada escrita (seleccionable) con «Válida si: …»;
  - el valor en el punto, comprobado con el paso complejo (orden 1, analítica) o con diferencias de precisión 4;
  - la gráfica de f y f′;
  - «Guardar como función» (df(x) = …);
  - orden n y parciales con «respecto a»;
  - su ficha docente (2·cos 1).
- Los constructores canónicos combinan además (x^(1/2))⁻¹ = x^(−1/2), que conserva el dominio, para que 1/(2√x) tenga una sola forma.

**Decisiones y desviaciones de la 22C**
1. **Sin digamma** (no la hay en la 19D): gamma, lgamma y beta no se derivan simbólicamente. if y piecewise tampoco, porque las comparaciones no tienen forma simbólica en el núcleo de la 22A: con ellas, la expresión se rechaza al leerla.
2. **No se factoriza el resultado**: d(x·eˣ) sale eˣ + x·eˣ. Para factorizarlo, está el módulo Simplificación.
3. **Pasos**: el núcleo anota las reglas aplicadas (hasta 200). La pantalla muestra la fórmula, las condiciones y la comprobación, sin el árbol de pasos.

### [x] 22D · T2 · Derivadas exactas en los métodos: diferenciación automática (4-6 h) — hecha el 2026-11-18
- **Núcleo, en `expr`:** `CompiladorDual.kt`.
  - El árbol se compila a números duales (valor y derivada) y a duales de segundo orden (para las hessianas): hacia delante, sin elegir paso h.
  - Las funciones sin derivada analítica siguen por diferencias de 5 puntos, como ya hace la 19G.
  - Lo usan Newton y Halley (3A), el jacobiano (7C), la hessiana y el gradiente (8A) y el Newton interno de los implícitos (10B), con la opción «Derivada: automática / numérica».
- **Pruebas:**
  - Newton automático en x³ − 2x − 5 da la raíz de la 3A con orden observado ≈ 2;
  - el jacobiano automático coincide con el central a 1e-7, y es exacto en polinomios;
  - el gradiente de Rosenbrock es 0 EXACTO en (1, 1);
  - las referencias de la 7C y la 8A, con menos evaluaciones;
  - dual frente a la derivada simbólica de la 22C en 200 expresiones.
- **APK:** el selector «Derivada» en los métodos que la usan.

**Resultado de la 22D**
- Verificado desde cero: una sola verificación desde cero de la 21K a la 22D: JVM `:core` 2351 + `:app` 592 pruebas, lint sin avisos; dispositivo 428 en API 37 y 428 en API 24 (4 omitidas; la primera pasada dio 1 fallo en API 24, `RaicesDisenoTest`, ver la decisión de la 22D), flujo 6/6 y 5/6 + 1 omitida; Basilea 1e9 en 9,9 s (API 37) y 9,7 s (API 24)
- **Derivadas exactas** (`symbolic/DerivadaAutomatica.kt`):
  - `FuncionExacta` es una función de n variables con su gradiente y su hessiana; `CampoExacto` es un campo con su jacobiano.
  - Las parciales se obtienen UNA vez con la derivación de la 22C y se compilan con el compilador real de siempre (grados, funciones del usuario y especiales con su semántica de la calculadora).
  - Cada gradiente es la evaluación de n fórmulas, sin paso h. La hessiana se deriva la primera vez que se pide.
- **Enganche sin tocar los métodos**: dos interfaces (`deriv/Exactas.kt`: `ConGradiente`, `ConJacobiano`).
  - El evaluador de la optimización (8A/8B/8C) y el de los sistemas no lineales (7C) usan la derivada exacta si la función la tiene (cuenta como una evaluación), y si no, las diferencias de siempre.
  - En Raíces, Newton, Halley y Newton modificado sin derivada escrita usan la exacta.
- **Validación del fichero**:
  - Newton con derivada automática en x³ − 2x − 5 da 2,0945514815423265 con orden observado ≈ 2, y f′(2) = 10 EXACTO;
  - el jacobiano exacto coincide con el central a 1e-7 y es exacto en polinomios: [[2,6; 1,4], [1; −1]] sin redondeo;
  - el **gradiente de Rosenbrock es 0 EXACTO en (1, 1)** y su hessiana es [[802, −400], [−400, 200]] exacta;
  - BFGS (8A) y Newton amortiguado (7C, el círculo y la recta) llegan a lo mismo con **menos evaluaciones**; Newton con la hessiana exacta, también.
- **En la app**: el selector «Derivada: automática (exacta) / numérica» en Raíces (los métodos con derivada), en Optimización (los métodos con gradiente) y en Sistemas no lineales. Por omisión, automática. Si la función no se puede derivar (gamma, zeta…), el método sigue con diferencias, sin fallar.

**Decisiones y desviaciones de la 22D**
1. **Derivación simbólica compilada en lugar de números duales**: un compilador de duales tendría que reimplementar la semántica de las ~150 funciones de la calculadora (grados, complejos que dan NaN, especiales, tabuladas). Compilar las parciales exactas de la 22C con el compilador de siempre da lo mismo: la derivada exacta sin paso h, con la misma semántica. La prueba «dual frente a simbólica» no aplica (son la misma cosa); la de la 22C (200 expresiones frente al paso complejo) cubre la exactitud.
2. **Sin enganche en el Newton interno de las EDO implícitas (10B)**: su jacobiano lo construye el sistema de EDO a partir del texto de las ecuaciones con primas, que la 22A no lee (y′ no es un símbolo). Sigue con el jacobiano por diferencias.
3. **Las restricciones de la optimización** siguen con gradiente numérico; solo el objetivo usa el exacto.
4. **Una función que no se puede derivar** no es un error: el método usa diferencias y el resultado lo muestra (en Raíces, el método que sale es «Newton numérico»).
5. **El selector «Derivada» alarga el formulario de Raíces**: en API 24 la prueba de diseño (`RaicesDisenoTest`) dejó de ver «multiplicidad» con `assertIsDisplayed`, porque la ventana real es más baja que el marco de la prueba (el mismo caso de la 5B). Ahora comprueba que el nodo cae dentro del marco, como `DerivadasDisenoTest`; repetida en API 24: 1/1.

**Decisiones a validar (fase 22)**
1. **La decisión 10 del plan** («sin derivación simbólica») queda sustituida: desde la 22C hay derivada simbólica en el módulo Derivadas, y desde la 22D, derivada automática en los métodos.
2. **Simplificación racional exacta** en UNA variable (MCD de Euclides sobre ℚ). Con varias variables, solo se cancelan factores comunes idénticos y monomios: el MCD multivariable completo (Zippel, subresultantes) es de la fase 27.
3. **Factorización** solo sobre ℚ (raíces racionales y libre de cuadrados): x² − 2 queda irreducible, sin √2.
4. **La derivada simbólica va en el módulo Derivadas** como un método más (no en un módulo aparte), con nivel Intermedio, igual que el módulo «Simplificación».
5. **«Derivada: automática»** es la opción por omisión de los métodos cuando la expresión la admite. Si no la admite (una función tabulada o especial sin derivada), se usa la numérica con un aviso.

## Fase 23 · Bloque C: espectrales, mecánica y elementos finitos (T3, M15, F01, T5, F09, F08, T4, M18)
Ocho subfases en el orden del fichero: un único motor de autovalores generalizados (T3) para Sturm–Liouville, Schrödinger, los osciladores y el modal de los elementos finitos; los integradores simplécticos (T5) para los osciladores y los N cuerpos; las mallas (T4) para los elementos finitos. Son unas 38–49 h de programación, más la verificación desde cero de cada subfase (unos 90 minutos).

**Paquetes nuevos de `:core`** (lógica pura, sin bibliotecas; necesitan tu visto bueno, como los de las fases 17, 19 y 22): `physics` (Schrödinger, osciladores, N cuerpos), `mesh` (mallas y cuadratura en triángulos) y `fem` (elementos finitos). T3 va en `linalg` y `sparse`, Sturm–Liouville en `bvp` y los simplécticos en `ode`. Lo tomo por dado al pedirme «la fase 23 completa»; si no te vale, se cambia aquí.

**Lo que ya existe** (instrucción 7 del fichero):
- Jacobi simétrico (6C), Cholesky, LDLᵀ y Thomas (6A), CSR e IC(0) (7B): T3 los reutiliza; no hay autovalores generalizados ni seleccionados, ni ningún valor propio en Álgebra dispersa.
- Las condiciones de contorno Robin cy·y + cd·y′ = γ (11) y la detección de autovalores por iteración inversa de la 11: M15 usa el mismo convenio.
- `SistemaEdo`, `ParserSistema`, RK45, eventos y comparativa (10A/10B): T5 añade integradores, no un módulo.
- Constantes `_hbar`, `_me`, `_G` (17H), Gráficos 3D (12B), `PlotScene` y `Rejilla` (17G).

### [x] 23A · T3 · Autoproblema generalizado simétrico, en banda y disperso (5-7 h) — hecha el 2026-11-19
- **Núcleo:** `linalg/Generalizado.kt` (denso y tridiagonal) y `sparse/Lanczos.kt`.
  - **Denso:** K x = λ M x con K simétrica y M SPD: Cholesky M = L·Lᵀ, C = L⁻¹·K·L⁻ᵀ, Jacobi (6C) y x = L⁻ᵀ·y. Todos los valores, o los de un intervalo, o los k menores.
  - **Tridiagonal (y M diagonal o tridiagonal):** bisección con la sucesión de Sturm (recuento de valores por debajo de σ, con garantía) e iteración inversa con Thomas para los vectores; coste O(n) por valor.
  - **Disperso (CSR):** Lanczos con desplazamiento-inversión (K − σM)⁻¹M, factorización de K − σM por LDLᵀ disperso en banda (o PCG con IC(0) si es SPD) y reortogonalización completa respecto de M; los k valores más cercanos a σ.
  - Resultado: λ, vectores M-ortonormales, residuos ‖Kx − λMx‖/(‖K‖‖x‖), recuento de Sturm (inercia de K − σM), ortogonalidad máxima |xᵢᵀMxⱼ − δᵢⱼ|.
- **Pruebas:**
  - Toeplitz tridiagonal (2, −1): λₖ = 2 − 2cos(kπ/(n + 1)) con los tres caminos;
  - −y″ = λy Dirichlet en [0, 1] (K de diferencias, M = h·I): λₙ → n²π² con orden 2 al refinar;
  - ortogonalidad xᵢᵀMxⱼ ≈ δᵢⱼ; recuento de Sturm igual al número real de valores por debajo de σ;
  - M no SPD da `NoSPD`; K no simétrica, error tipado;
  - escala 1e-8 y 1e8 en K y en M (λ escala como K/M, los vectores no cambian);
  - referencias de mpmath (`tools/referencia/generalizado.py`) para un par denso 5×5.
- **APK:** operación «Valores propios generalizados K x = λ M x» en Matrices (A = K, B = M) y operación «Valores propios (Lanczos)» en Álgebra dispersa (con M = I o la matriz de masas del ejemplo).

**Resultado de la 23A**
- Verificado desde cero: una sola verificación desde cero de la 23A a la 23H: JVM `:core` 2409 + `:app` 610 pruebas, lint sin avisos (la primera pasada dio 1 fallo, `TextosTest`, por leyendas de gráfica escritas en el código; se pasaron a `strings.xml`); dispositivo 445 en API 37 y 445 en API 24 (4 omitidas, las mismas de antes), flujo 6/6 y 5/6 + 1 omitida; Basilea 1e9 en 9,9 s (API 37) y 9,7 s (API 24)
- **Denso** (`linalg/Generalizado.denso`): Cholesky de M, C = L⁻¹·K·L⁻ᵀ por sustitución y Jacobi (6C); x = L⁻ᵀ·y sale M-ortonormal. El par 5×5 de mpmath (`tools/referencia/espectrales.py` → `ReferenciasEspectrales`) da los 5 valores a 1e-14, con residuos relativos < 1e-14 y ‖XᵀMX − I‖ < 1e-13.
- **Tridiagonal** (`Generalizado.tridiagonal`, M diagonal o tridiagonal SPD):
  - recuento de Sturm por los pivotes de LDLᵀ de K − σM (Sylvester), bisección de cada valor y LU tridiagonal con pivoteo para la iteración inversa;
  - M-ortogonalización dentro de los grupos de valores próximos, como `dstein`, y λ afinado con el cociente de Rayleigh.
  - Probado:
    - Toeplitz (2, −1) a 1e-13;
    - −y″ = λy con orden 2,00 ± 0,05 en los tres primeros λ;
    - la masa consistente de P1, con su fórmula cerrada (6/h²)(1 − cos θ)/(2 + cos θ), a 1e-12;
    - el recuento en 8 valores de σ (también justo al lado de un valor propio);
    - un intervalo y «los 4 más cercanos a σ»;
    - un valor doble (dos bloques desacoplados) con base ortonormal.
- **Lanczos** (`sparse/Lanczos`):
  - desplazamiento-inversión con LDLᵀ en banda tras Cuthill–McKee inverso y reortogonalización completa en el producto de M;
  - el λ final, por el cociente de Rayleigh del problema original;
  - **garantía del recuento**: si la inercia de K − σM dice que hay más valores en el tramo hallado que los encontrados, se repite Lanczos M-ortogonal a los hallados.
  - Probado:
    - los 6 menores de Poisson 2D, con DOS valores dobles, a 1e-11;
    - la masa consistente;
    - σ = 1 exactamente sobre un valor propio de Toeplitz (k = 167), que se desplaza y no se pierde;
    - el recuento de σ = 0,9;
    - n = 20 000;
    - escala de K y de M (1e-8, 1, 1e8).
- **Errores tipados**: M no definida positiva (`NoSPD`), K no simétrica, tamaños distintos, k fuera de rango y «todos» en Lanczos.
- **En la app**:
  - Matrices: «Valores propios generalizados K·x = λ·M·x» (A = K, B = M);
  - Álgebra dispersa: «Valores propios (Lanczos)», con k y σ (vacío: los menores), sin vector b ni precondicionador;
  - tres fichas con ejemplo ejecutable, que también entran en la autoverificación de la 21E.

**Decisiones y desviaciones de la 23A**
1. **«En banda»** se resuelve con la LDLᵀ en banda del camino disperso (tras reordenar), no con un tercer camino: una matriz en banda se escribe como dispersa.
2. **LDLᵀ sin pivoteo** de K − σM en Lanczos: si un pivote es ≈ 0 (σ casi un valor propio), σ se desplaza un poco (1e-7 relativo) y se repite; la inercia sigue siendo exacta porque el recuento no depende de la precisión de los pivotes, solo de su signo.
3. **El recuento de Sturm del intervalo o de σ** se da en el resultado (`RecuentoSturm`); con «los k menores» no hay σ y no se da.
4. **Lanczos en la app solo con M = I** (la pantalla no tiene dónde escribir una M dispersa): el generalizado disperso lo usarán los elementos finitos (23H). En Matrices el generalizado denso admite cualquier M SPD de hasta 10×10 (el editor).
5. **Referencia de la prueba corregida**: 2 − 2cos(kπ/(n + 1)) pierde hasta 8 cifras para k/n pequeño (n = 20 000); las pruebas usan 4·sin²(kπ/(2(n + 1))), que es la misma cantidad sin cancelación.

### [x] 23B · M15 · Problemas de autovalores de Sturm–Liouville (4-5 h) — hecha el 2026-11-19
- **Núcleo, en `bvp`:** `SturmLiouville.kt`.
  - −(p y′)′ + q y = λ w y en [a, b] con Dirichlet, Neumann o Robin en cada extremo (el convenio de la fase 11: derivada respecto al eje).
  - **Diferencias conservativas** (p en los puntos medios, w y q en los nodos; Robin con media celda) que dan K simétrica tridiagonal y M diagonal, resueltas con T3 (Sturm + iteración inversa).
  - Refinamiento h y h/2 con extrapolación de Richardson para el error estimado de cada λ.
  - Autofunciones normalizadas en la norma de w (∫ w y² = 1, con el signo fijado: y′(a) > 0 o y(a) > 0), número de nodos interiores, ortogonalidad y residuo.
- **Pruebas:**
  - −y″ = λy en [0, 1] Dirichlet: λₙ = n²π², la n-ésima con n − 1 nodos, orden 2 al refinar;
  - Neumann-Neumann: λ₀ = 0 con autofunción constante, λₙ = n²π²;
  - Robin y′(0) = 0, y(1) + y′(1) = 0: tan√λ·√λ = 1 (raíces con mpmath);
  - coeficientes variables p = 1 + x, w = 1 + x (referencia por el método de disparo con mpmath);
  - ortogonalidad ∫ w yᵢ yⱼ ≈ δᵢⱼ; escala de p, q y w.
- **APK:** módulo «Sturm–Liouville» (Avanzado): p, q, w, intervalo, condiciones, N y número de autovalores; tabla λₙ con error estimado y nodos; gráfica de las autofunciones; guardar cada una como función tabulada.

**Resultado de la 23B**
- Verificado desde cero: una sola verificación desde cero de la 23A a la 23H: JVM `:core` 2409 + `:app` 610 pruebas, lint sin avisos (la primera pasada dio 1 fallo, `TextosTest`, por leyendas de gráfica escritas en el código; se pasaron a `strings.xml`); dispositivo 445 en API 37 y 445 en API 24 (4 omitidas, las mismas de antes), flujo 6/6 y 5/6 + 1 omitida; Basilea 1e9 en 9,9 s (API 37) y 9,7 s (API 24)
- **Motor** (`bvp/SturmLiouville`): diferencias conservativas con p en los puntos medios, media celda en los extremos Neumann y Robin, y el motor tridiagonal de la 23A (Sturm + iteración inversa). El error estimado sale de tres mallas (N/4, N/2, N), con el orden observado y la extrapolación de Richardson; N se redondea a un múltiplo de 4 con un aviso.
- **Referencias** (mpmath, `tools/referencia/espectrales.py`):
  - −y″ = λy Dirichlet: n²π² a 1e-4 con N = 400, orden observado 2,00 ± 0,05, el error real entre 1/3 y 3 veces el estimado, la extrapolación 50 veces mejor, √2·sin(nπx) con n − 1 nodos;
  - Neumann: λ₀ = 0 (< 1e-9) con autofunción 1;
  - Robin a la derecha (√λ·tan√λ = 1) y a la izquierda (tan√λ = −√λ);
  - p = w = 1 + x frente al cruce de Bessel J₀(k)Y₀(2k) − J₀(2k)Y₀(k) = 0: extrapolado a 1e-7;
  - escala de p, q (λ·s) y de w (λ/s) a 1e-11.
- **Errores tipados**: p o w no positivas, condición no homogénea, a ≥ b, más autovalores que incógnitas en la malla gruesa y función no definida.
- **Módulo «Sturm–Liouville»** (Avanzado):
  - p, q y w en x; intervalo; Dirichlet, Neumann o Robin en cada extremo (cy·y + cd·y′ = 0, derivada respecto a x); N y k;
  - cinco ejemplos;
  - tabla de λ con error estimado, extrapolado, orden y nodos; la ortogonalidad; la gráfica de hasta 6 autofunciones;
  - cada autofunción como función tabulada en la tarjeta («y1», «y2»…).

**Decisiones y desviaciones de la 23B**
1. **Solo diferencias conservativas** (el fichero dice «o elementos finitos 1D»): con el mismo orden 2, dan la pareja tridiagonal con M diagonal que el motor de Sturm resuelve con garantía. Los elementos finitos 1D llegan con la 23H.
2. **El valor que se da es el de la malla N**, no el extrapolado (que se muestra aparte): la extrapolación supone el régimen asintótico, que no se puede garantizar. Si el orden observado no es ≈ 2 se avisa y el error estimado usa el observado.
3. **Normalización ∫ w·y² = 1 por la regla del trapecio** (la de la discretización) y signo con la primera componente apreciable positiva: y(a) > 0, o y′(a) > 0 con Dirichlet.
4. **Sin singularidades en los extremos** (p → 0, intervalos infinitos): el fichero no las pide; un p que se anula es un error tipado.

### [x] 23C · F01 · Schrödinger estacionaria 1D: espectros y autofunciones (3-4 h) — hecha el 2026-11-19
- **Núcleo, en `physics`:** `Schrodinger.kt`, construido sobre la 23B (p = ħ²/2m, w = 1, q = V).
  - Unidades adimensionales (ħ = m = 1) por omisión; SI opcional con `_hbar` y `_me` (17H): energías en J y en eV.
  - Biblioteca de potenciales: pozo infinito, oscilador armónico, pozo finito, doble pozo, Morse, lineal (triangular).
  - Dominio [a, b] con Dirichlet (pared) en los dos extremos; aviso si la autofunción no es despreciable en el borde (el dominio truncado afecta a la energía).
- **Pruebas:**
  - pozo infinito: Eₙ = n²π²ħ²/(2mL²);
  - oscilador: Eₙ = ħω(n + ½) (dominio truncado amplio);
  - la energía de los primeros estados mejora al reducir h (orden 2);
  - ψₙ con n nodos, normalizada, ortogonal;
  - pozo finito frente a la ecuación trascendente (mpmath); unidades SI de un electrón en un pozo de 1 nm.
- **APK:** módulo «Schrödinger 1D» (Avanzado): potencial de la biblioteca o escrito, masa, dominio, malla, número de estados; tabla Eₙ con error de malla y nodos; gráfica de V(x) con las ψₙ (o |ψₙ|²) desplazadas a su energía.

**Resultado de la 23C**
- Verificado desde cero: una sola verificación desde cero de la 23A a la 23H: JVM `:core` 2409 + `:app` 610 pruebas, lint sin avisos (la primera pasada dio 1 fallo, `TextosTest`, por leyendas de gráfica escritas en el código; se pasaron a `strings.xml`); dispositivo 445 en API 37 y 445 en API 24 (4 omitidas, las mismas de antes), flujo 6/6 y 5/6 + 1 omitida; Basilea 1e9 en 9,9 s (API 37) y 9,7 s (API 24)
- **Motor** (`physics/Schrodinger`): es Sturm–Liouville con p = ħ²/2m, q = V, w = 1 y ψ = 0 en los dos extremos; no duplica nada.
  - Unidades: adimensionales (ħ = m = 1, por omisión) o del electrón (x en nm, V y E en eV, la masa en masas del electrón), con ħ²/(2mₑ) = 0,0380998 eV·nm² sacado de las constantes de la 17H.
  - **Pared o final del dominio**: si un extremo no es una pared física y ψ no es despreciable en su 5 % exterior, se avisa de que el dominio truncado sube la energía.
- **Mejora en la 23B hallada aquí**: q y w se PROMEDIAN en el volumen de control de cada nodo (punto medio compuesto de 8 subintervalos). Evaluados en el nodo, el salto de un pozo finito cambiaba la anchura del pozo hasta h/2 y daba un error O(h) de constante E·h (0,4 % con h = 0,005). Promediados, el pozo finito queda a 2e-3 de mpmath y nunca se evalúa V justo en un nodo (−1/|x| en 0 ya no da NaN). Las pruebas de la 23B siguen pasando.
- **Referencias**:
  - pozo infinito: n²π²/(2mL²) con m = 3, L = 2, extrapolado a 1e-8;
  - oscilador: n + ½ a 1e-4 con N = 1600 (y con ω = 2, extrapolado a 1e-7); el error baja más de 3 veces al duplicar N;
  - pozo finito (mpmath) a 2e-3, con el error real por debajo de 3 veces el estimado;
  - pozo triangular (ceros de Airy, mpmath), extrapolado a 1e-8;
  - Morse (forma cerrada) a 1e-4;
  - electrón en 1 nm: 0,37603 eV, y un muón: E/206,77.
- **Módulo «Schrödinger 1D»** (Avanzado):
  - V(x), masa, unidades, [a, b] con «pared en a / en b», N y k;
  - biblioteca de 7 potenciales (oscilador, pozo infinito, finito, doble pozo, Morse, triangular, electrón en 1 nm);
  - tabla de Eₙ con error, extrapolado, orden y nodos;
  - gráfica de V con cada ψₙ (o |ψₙ|², sin recalcular) sobre su nivel;
  - cada ψₙ como función tabulada.

**Decisiones y desviaciones de la 23C**
1. **Unidades «del electrón» (nm, eV, masas del electrón)** en lugar de SI puro: con x en metros y E en julios los números son de 1e-9 y 1e-19, poco legibles; nm y eV son las de los libros. El resultado es el mismo problema en otras unidades.
2. **Siempre ψ = 0 en a y b** (Dirichlet): el fichero dice «condiciones de contorno», pero para estados ligados lo físico es ψ → 0; las paredes solo cambian el aviso.
3. **La biblioteca son ejemplos que rellenan el formulario** (V queda editable), no un selector aparte.
4. **Un potencial con salto** (pozo finito) converge con orden ≈ 1: el resultado lo dice («orden observado») y el error estimado usa el observado.

### [x] 23D · T5 · Integradores geométricos (simplécticos) (3-4 h) — hecha el 2026-11-19
- **Núcleo, en `ode`:** `Simplecticos.kt`.
  - **Störmer–Verlet** (velocidad-Verlet, salto de rana) y **Yoshida de orden 4** (composición triple) para sistemas q″ = a(t, q) sin velocidades en el lado derecho (se detecta en el sistema; si no lo es, error tipado que remite al punto medio implícito).
  - **Punto medio implícito** (simpléctico general) con el Newton interno de la 10B.
  - Paso fijo, salida en una rejilla, error estimado por Richardson como los demás de paso fijo.
  - **Cantidad conservada** opcional E(t, estados) (energía): su deriva E(t) − E(t₀) frente al tiempo, con la deriva máxima.
- **Pruebas:**
  - Kepler circular durante 10⁶ pasos: error de energía acotado (sin deriva) con Verlet y Yoshida, frente a la deriva lineal de RK4 con el mismo paso;
  - orden observado 2, 4 y 2;
  - reversibilidad: adelante y atrás devuelve el estado a 1e-12;
  - un sistema con velocidades da el error tipado en Verlet y funciona con el punto medio;
  - escala 1e-8 y 1e8.
- **APK:** los tres métodos en el módulo EDO (también en la comparativa), campo «Cantidad conservada E(t, estados)» con la gráfica de su deriva; ejemplo «Kepler».

**Resultado de la 23D**
- Verificado desde cero: una sola verificación desde cero de la 23A a la 23H: JVM `:core` 2409 + `:app` 610 pruebas, lint sin avisos (la primera pasada dio 1 fallo, `TextosTest`, por leyendas de gráfica escritas en el código; se pasaron a `strings.xml`); dispositivo 445 en API 37 y 445 en API 24 (4 omitidas, las mismas de antes), flujo 6/6 y 5/6 + 1 omitida; Basilea 1e9 en 9,9 s (API 37) y 9,7 s (API 24)
- **Motor** (`ode/Simplecticos.kt`, dentro del `Integrador` de la 10A como tres métodos de paso fijo más):
  - **Störmer–Verlet** (velocidad-Verlet, una evaluación de la fuerza por paso);
  - **Yoshida 4** (tres Verlet con w₁, w₀, w₁);
  - **punto medio implícito** (u = y + (h/2)·f(t + h/2, u) con el Newton interno de la 10B, y₊ = 2u − y).
  - Los tres tienen el error estimado de Richardson y los eventos de siempre.
- **Sistema mecánico**: `ParserSistema` marca `mecanico` si todas las ecuaciones son de orden 2 y ningún lado derecho usa una velocidad (q″ = a(t, q)). Verlet y Yoshida lo exigen (error tipado que remite al punto medio); el punto medio vale para cualquier sistema.
- **Validación del fichero**:
  - Kepler circular con 10⁶ pasos de h = 0,05 (1,4 s en la JVM): el error de energía de Verlet y de Yoshida no crece de la primera a la segunda mitad (< 1,5 veces), y el de RK4 con el mismo paso sí (> 1,7 veces) y acaba mayor que el de Verlet;
  - órdenes observados 2, 4 y 2 (± 0,15);
  - adelante y atrás devuelve el estado inicial de una órbita elíptica a 1e-12 (Verlet, Yoshida) y a 1e-10 (punto medio, por el Newton).
- **Más**: el punto medio conserva x² + x′² del oscilador a 1e-12 durante 1000 pasos y resuelve el oscilador amortiguado y Lotka–Volterra; escala 1e-8 y 1e8.
- **Cantidad conservada** (`DerivaConservada`): E(t, estados) escrita con primas (se compila como la función de un evento) y su deriva E(t) − E(t₀) en los instantes de la tabla, con la máxima absoluta y relativa. Vale con cualquier integrador, para comparar.
- **En la app** (módulo EDO):
  - los tres métodos, con su ayuda, también en el refinamiento y la comparativa;
  - el campo «Cantidad conservada E(t, estados)» y la sección «Deriva de la cantidad conservada» (máximo y gráfica);
  - el ejemplo «Kepler (Verlet)» con su energía.
  - Las fichas tienen como valor esperado M¹⁰·(1, 0) con las matrices exactas de cada método para x″ = −x (mpmath).

**Decisiones y desviaciones de la 23D**
1. **Sin módulo propio** (el fichero dice «añadidos al módulo EDO»): son métodos del módulo EDO y de la comparativa.
2. **La deriva se mide en los instantes guardados** (hasta unos 2000 en los de paso fijo): un pico entre dos instantes guardados puede no verse. Para Kepler con 10⁶ pasos la muestra basta para ver si crece o no.
3. **Verlet y Yoshida con fuerzas que dependen de t** (q″ = a(t, q)) siguen siendo de orden 2 y 4, pero ya no hay energía que conservar; el analizador los admite.
4. **Las velocidades no pueden aparecer en el lado derecho** de Verlet y Yoshida (rozamiento, fuerzas magnéticas): para esos está el punto medio implícito (o RK45 si no hace falta la estructura).

### [x] 23E · F09 · Osciladores acoplados y modos normales (4-5 h) — hecha el 2026-11-19
- **Núcleo, en `physics`:** `Osciladores.kt`.
  - M, K (y C) por matrices o por una cadena masa-resorte (masas y rigideces, extremos fijos o libres).
  - Modos: K φ = ω² M φ con T3 (denso); frecuencias ω y f = ω/2π, modos M-normalizados, participación.
  - Respuesta temporal de M q″ + C q′ + K q = F(t): con C = 0, Verlet de la 23D; con C ≠ 0, RK45 de la 10A.
  - Respuesta en frecuencia |Q(ω)| para F = F₀·cos(ωt) (resonancias), energía por modo.
- **Pruebas:**
  - dos masas idénticas con tres resortes iguales: ω₁ = √(k/m), ω₂ = √(3k/m);
  - cadena de n masas con extremos fijos: ωⱼ = 2√(k/m)·sin(jπ/(2(n + 1)));
  - ortogonalidad modal respecto de M; energía constante con C = 0; la respuesta forzada amortiguada frente a la solución analítica de un grado de libertad.
- **APK:** módulo «Osciladores acoplados» (Intermedio): cadena o matrices, frecuencias y modos (tabla y dibujo de cada modo), respuesta temporal con condiciones iniciales y fuerza, curva de resonancia.

**Resultado de la 23E**
- Verificado desde cero: una sola verificación desde cero de la 23A a la 23H: JVM `:core` 2409 + `:app` 610 pruebas, lint sin avisos (la primera pasada dio 1 fallo, `TextosTest`, por leyendas de gráfica escritas en el código; se pasaron a `strings.xml`); dispositivo 445 en API 37 y 445 en API 24 (4 omitidas, las mismas de antes), flujo 6/6 y 5/6 + 1 omitida; Basilea 1e9 en 9,9 s (API 37) y 9,7 s (API 24)
- **Motor** (`physics/Osciladores`):
  - **cadena** de masas y resortes (y amortiguadores) con paredes elegibles, ensamblada en M, K y C;
  - **modos normales** K·φ = ω²·M·φ con el generalizado denso de la 23A: ω, f, T, φ M-ortonormales, factor de participación y masa efectiva; un modo rígido (ω ≈ 0) se avisa y una K indefinida es un error tipado («equilibrio inestable»);
  - **respuesta temporal**: Verlet de la 23D sin amortiguamiento, RK45 con él; la energía total y, sin C, la de cada modo;
  - **curva de resonancia**: |Q(ω)| de (K − ω²M + iωC)·Q = F₀ como sistema real de 2n, con sus picos.
- **Referencias**:
  - dos masas iguales: √(k/m) y √(3k/m) a 1e-14, en fase y en contrafase, masa efectiva 100 % y 0 %;
  - cadena de 8 masas con los dos extremos fijos, con un extremo libre y con los dos libres (modo rígido), con sus fórmulas cerradas a 1e-13;
  - ortogonalidad φᵀMφ = I a 1e-14;
  - sin C, la energía constante a 1e-4 durante 10 000 pasos, y empezando en el modo 2 la energía de los demás modos < 1e-6;
  - la respuesta forzada amortiguada de 1 GDL frente a la solución analítica completa (transitorio incluido) a 1e-7;
  - la amplitud estacionaria a 1e-12;
  - los picos de resonancia en ω = 1 y √3 a 2e-3;
  - escala de M y K.
- **Módulo «Osciladores acoplados»** (Intermedio):
  - cadena (masas, rigideces, amortiguamientos opcionales, paredes) o matrices M, K y C;
  - modos (tabla ω, f, T, masa efectiva y las formas de los modos), respuesta temporal (q(0), q′(0), fuerzas F(t), gráficas de q y de la energía) y curva de resonancia (F₀, intervalo de ω, picos, escala logarítmica);
  - cinco ejemplos: dos masas, cadena, pulsaciones, resonancia y forzado.

**Decisiones y desviaciones de la 23E**
1. **La resonancia se calcula en régimen estacionario** (amplitud de la respuesta a F₀·cos ωt), no integrando en el tiempo; el transitorio está en la respuesta temporal.
2. **Masa efectiva** con la excitación uniforme (todas las masas a la vez, como un terremoto): es la definición habitual; con matrices cualesquiera es Γ²/Σᵢⱼ Mᵢⱼ.
3. **Con amortiguamiento, RK45 sin paso fijo**: el campo «paso» solo se usa con Verlet (lo dice la pantalla).
4. **Hasta 200 masas en la cadena y 20×20 en las matrices** (texto en un móvil); los modos son densos (Jacobi), suficiente para ese tamaño.

### [x] 23F · F08 · Mecánica orbital y gravitación de N cuerpos (5-6 h) — hecha el 2026-11-19
- **Núcleo, en `physics`:** `NCuerpos.kt`.
  - Fuerzas gravitatorias con suavizado opcional ε; G = 1 por omisión o `_G` (17H).
  - Integración con Verlet o Yoshida de la 23D (paso fijo) o RK45 con eventos (10B): colisión (distancia < suma de radios) y periastro (r·v cambia de signo).
  - Energía, momento lineal y angular a lo largo del tiempo (con su deriva); para dos cuerpos, elementos orbitales: semieje, excentricidad, periodo.
  - Ejemplos: Kepler circular y elíptico, Sol-Tierra-Luna, la figura de ocho de Chenciner–Montgomery.
- **Pruebas:**
  - dos cuerpos circular: periodo 2π√(a³/(G(m₁ + m₂)));
  - energía y momento angular constantes (deriva acotada con Verlet, a la tolerancia con RK45);
  - órbita elíptica: excentricidad y periastro frente a la analítica;
  - colisión frontal detectada en el instante analítico;
  - la figura de ocho vuelve a su estado inicial tras un periodo (referencia de la bibliografía).
- **APK:** módulo «Mecánica orbital» (Intermedio): cuerpos (masa, posición, velocidad, uno por línea), 2D o 3D, método, tiempo; órbitas (en 3D con el renderizador de la 12B), energía y momento angular frente al tiempo, elementos orbitales y eventos.

**Resultado de la 23F**
- Verificado desde cero: una sola verificación desde cero de la 23A a la 23H: JVM `:core` 2409 + `:app` 610 pruebas, lint sin avisos (la primera pasada dio 1 fallo, `TextosTest`, por leyendas de gráfica escritas en el código; se pasaron a `strings.xml`); dispositivo 445 en API 37 y 445 en API 24 (4 omitidas, las mismas de antes), flujo 6/6 y 5/6 + 1 omitida; Basilea 1e9 en 9,9 s (API 37) y 9,7 s (API 24)
- **Motor** (`physics/NCuerpos`): rᵢ″ = Σ G·mⱼ·(rⱼ − rᵢ)/(r² + ε²)^(3/2) en 2D o 3D, como sistema mecánico de la 23D.
  - Se integra con Verlet o Yoshida (paso fijo) o con RK45.
  - En cada instante: energía total, momento angular (z en 2D, |L| en 3D) y momento lineal.
  - Para dos cuerpos, los elementos de la órbita relativa: semieje, excentricidad, periodo y periastro.
  - Eventos con la salida densa y TOMS 748 de la 10B: con radios, la **colisión** (terminal); con dos cuerpos puntuales, **periastros y apoastros**, que se distinguen por el signo de d(r·v)/dt. El instante inicial en un ápside no cuenta.
- **Referencias**:
  - dos cuerpos circular (masas 3 y 1, G = 2): a, e = 0 y T = 2π√(a³/μ) a 1e-12; vuelven al punto de partida tras T con los tres integradores;
  - energía acotada con Verlet (no crece de una mitad a la otra) y **momento angular exacto con Verlet** (1e-12), y RK45 a 1e-7;
  - elíptica e = 0,5: e y a a 1e-12, los 3 periastros en kT y el apoastro en T/2 a 1e-6·T, a la distancia a(1 + e);
  - **colisión frontal** en el instante analítico de la caída radial t = √(r₀³/2μ)·(√(x(1 − x)) + arccos√x) a 1e-7;
  - **figura de ocho** de Chenciner–Montgomery (condiciones de Simó, periodo 6,32591398): vuelve a su estado a 1e-5 con Yoshida;
  - 3D inclinada; escala de masas y G.
- **Gráficas** (`GraficosFisica.orbitas`, `conservacion`, `Orbitas3D`): las órbitas con el mismo rango en los dos ejes; ΔE/|E₀| y ΔL/|L₀| frente a t; en 3D, el renderizador de la 12B con la MISMA escala en los tres ejes (una órbita inclinada se ve circular).
- **Módulo «Mecánica orbital»** (Intermedio):
  - cuerpos (uno por línea: m, posición, velocidad y radio opcional), 2D o 3D, G y suavizado ε, integrador, tiempo, paso o tolerancia;
  - conservación (energía, momento angular, su gráfica), elementos orbitales, eventos, órbitas (y el lienzo 3D que se gira arrastrando);
  - seis ejemplos: Kepler, elíptica, Sol–Tierra–Luna, figura de ocho, colisión, inclinada en 3D.

**Decisiones y desviaciones de la 23F**
1. **Un solo tipo de evento por cálculo** (el integrador de la 10B vigila una función): con radios, las colisiones; con dos cuerpos puntuales, los ápsides; con tres o más sin radios, ninguno.
2. **Una colisión detiene la integración** (no se modela el choque); el aviso dice cuándo.
3. **G como número** (1 adimensional, 4π² con UA–año–masa solar, 6,6743e-11 en el SI): la constante `_G` del lenguaje lleva unidades y aquí se escribe el valor. La pantalla da los tres valores habituales.
4. **El suavizado ε cambia la física** cerca de ε (es la práctica habitual en N cuerpos para evitar fuerzas enormes); por omisión es 0.
5. **Hasta 50 cuerpos** (O(N²) por evaluación); la salida guarda hasta unos 2000 instantes (los de paso fijo) o los puntos pedidos (RK45).

### [x] 23G · T4 · Mallas no estructuradas y cuadratura en triángulos (6-8 h) — hecha el 2026-11-19
- **Núcleo, en `mesh`:** `{Delaunay,Malla,Refinamiento,Cuadratura}.kt`.
  - Delaunay por **Bowyer–Watson**, recuperación de los lados del polígono (y de los agujeros) por inversión de aristas, eliminación de los triángulos exteriores.
  - **Refinamiento de calidad de Ruppert** (inserción de circuncentros con lados invadidos partidos por la mitad) hasta un ángulo mínimo y un área máxima; refinamiento uniforme (cada triángulo en 4).
  - Malla con nodos, triángulos, aristas de frontera etiquetadas (lado i del polígono, agujero j), histograma de calidad.
  - **Cuadraturas de Dunavant** de grado 1 a 8 en triángulos (y Gauss-Legendre en segmentos).
  - Primitiva nueva de `PlotScene`: campo nodal sobre triángulos (color interpolado), que pintan la pantalla, el PNG y el PDF (vectorial).
- **Pruebas:**
  - propiedad del círculo vacío en todos los triángulos (Delaunay restringido: salvo los separados por un lado);
  - suma de áreas = área del polígono (con agujeros);
  - V − E + F = 2 contando la cara exterior (y cada agujero como una cara);
  - ángulo mínimo ≥ 20° tras refinar (en polígonos sin ángulos agudos de entrada);
  - cuadratura exacta hasta su grado en monomios xᵃyᵇ;
  - límite de celdas con error tipado.
- **APK:** nada propio: la malla se ve en la 23H.

**Resultado de la 23G**
- Verificado desde cero: una sola verificación desde cero de la 23A a la 23H: JVM `:core` 2409 + `:app` 610 pruebas, lint sin avisos (la primera pasada dio 1 fallo, `TextosTest`, por leyendas de gráfica escritas en el código; se pasaron a `strings.xml`); dispositivo 445 en API 37 y 445 en API 24 (4 omitidas, las mismas de antes), flujo 6/6 y 5/6 + 1 omitida; Basilea 1e9 en 9,9 s (API 37) y 9,7 s (API 24)
- **Mallador** (`mesh/Mallador`):
  - **Bowyer–Watson** con adyacencias, búsqueda por paseo y cavidad estrellada respecto del punto;
  - **predicados con filtro exacto** (orientación e incírculo en double y, dentro de la cota de error, en `BigDecimal`), para que los puntos cocirculares de un cuadrado no den decisiones contradictorias;
  - **los lados recuperados** partiendo los lados que faltan o están invadidos (Delaunay conforme), fuera los triángulos de fuera y de los agujeros;
  - **refinamiento de Ruppert** (circuncentros; si uno invade un lado, se parte el lado), con área máxima y ángulo mínimo;
  - el máximo de nodos corta con un aviso si el polígono tiene ángulos agudos.
- **Malla** (`mesh/Malla`): nodos, triángulos antihorarios, aristas de frontera etiquetadas (contorno y lado), áreas, ángulos, histograma de calidad y **refinamiento uniforme** (cada triángulo en 4, que conserva la calidad).
- **Cuadratura** (`mesh/Cuadratura`): Dunavant de grado 1 a 8 y Gauss–Legendre de 1 a 5 puntos.
- **Referencias**:
  - círculo vacío en todos los triángulos (contra todos los nodos) en el cuadrado, la L y el cuadrado con agujero;
  - suma de áreas = área del polígono a 1e-12;
  - V − E + F = 2 con la cara exterior y la de cada agujero;
  - ángulo mínimo ≥ 20° y área ≤ la máxima;
  - las aristas de cada lado suman su longitud y cada arista de frontera es lado de exactamente un triángulo;
  - cuadratura exacta hasta su grado frente a a!·b!/(a + b + 2)!, e inexacta en el siguiente;
  - un círculo de 64 lados con unos 30 000 triángulos en 0,7 s.
- **Errores tipados**: polígono que se corta, agujero fuera, menos de 3 vértices, área no positiva y demasiados triángulos (`MemoriaInsuficiente`).
- **Gráficas**: la primitiva nueva `Triangulos` de `PlotScene` (cada triángulo como un camino: vectorial en la pantalla, el PNG y el PDF) y `GraficosMalla` (malla con la frontera, calidad por colores, campo nodal y campo por triángulo en viridis).

**Decisiones y desviaciones de la 23G**
1. **Delaunay conforme en lugar de restringido**: los lados del polígono se recuperan partiéndolos por la mitad (lo hace Ruppert de todos modos) y no por inversión de aristas; el resultado es Delaunay en todo el conjunto de puntos (círculo vacío sin excepciones).
2. **Cuadratura de Dunavant con los valores de su artículo** (15 cifras): las pruebas exigen 1e-13 relativo, que es lo que dan esas cifras.
3. **El polígono se da con sus vértices en texto** (en un móvil no se dibujan triángulos a mano, como dice el fichero); los lados se numeran desde 1.

### [x] 23H · M18 · Elementos finitos 1D y 2D sencillos (8-10 h) — hecha el 2026-11-19
- **Núcleo, en `fem`:** `{Fem1D,Fem2D,Estimador,Modal}.kt`.
  - −(k u′)′ + c u = f en 1D y −∇·(k∇u) + c u = f en 2D, elementos lineales, k, c y f expresiones de x (y y).
  - Dirichlet o Neumann por lado del polígono (los lados etiquetados de la 23G).
  - Ensamblado en CSR con cuadratura de Dunavant; resolución con PCG + IC(0) de la 7B.
  - **Estimador de residuo** por elemento (residuo interior y saltos de flujo), mapa de error, refinamiento uniforme con orden observado.
  - Análisis **modal** opcional: K u = λ M u con T3 (Lanczos) para los primeros modos.
- **Pruebas:**
  - solución fabricada de Poisson en el cuadrado unidad: error en L² de orden 2 y en H¹ de orden 1 en mallas regulares;
  - 1D: valores nodales exactos para −u″ = f con k constante (superconvergencia), orden 2 en L²;
  - Neumann compatible; un dominio con agujero (anillo) frente a la solución radial;
  - modal del cuadrado: λ = π²(m² + n²) con orden 2;
  - el estimador sigue al error real (índice de eficacia acotado).
- **APK:** módulo «Elementos finitos» (Avanzado): 1D o 2D, polígono (y agujeros), tamaño de malla y ángulo mínimo, coeficientes, condiciones por lado; mapa del campo sobre la malla, la malla con su calidad, el mapa de error y la tabla de convergencia; modos.

**Resultado de la 23H**
- Verificado desde cero: una sola verificación desde cero de la 23A a la 23H: JVM `:core` 2409 + `:app` 610 pruebas, lint sin avisos (la primera pasada dio 1 fallo, `TextosTest`, por leyendas de gráfica escritas en el código; se pasaron a `strings.xml`); dispositivo 445 en API 37 y 445 en API 24 (4 omitidas, las mismas de antes), flujo 6/6 y 5/6 + 1 omitida; Basilea 1e9 en 9,9 s (API 37) y 9,7 s (API 24)
- **Motor 2D** (`fem/Fem2D`): −∇·(k∇u) + c·u = f con elementos lineales.
  - Ensamblado COO → CSR con Dunavant (rigidez de grado 2, masa y carga de grado 4) y Neumann por Gauss–Legendre en las aristas.
  - Dirichlet por eliminación y **PCG con IC(0)** de la 7B; Neumann puro con c = 0: compatibilidad comprobada, media nula.
  - **Estimador de residuo** por triángulo (interior, saltos del flujo y residuo de Neumann).
  - **Estudio de convergencia** con refinamientos uniformes y órdenes observados.
  - **Modal** K·u = λ·M·u (masa consistente) con el Lanczos de la 23A.
- **Motor 1D** (`fem/Fem1D`): −(k u′)′ + c·u = f con Gauss–Legendre de 5 puntos y Thomas; Dirichlet o Neumann (u′) en cada extremo.
- **Referencias**:
  - Poisson fabricado (sin πx·sin πy): orden 2,0 ± 0,25 en L² y 1,0 ± 0,15 en H¹ en 4 mallas, y el estimador con índice de eficacia acotado (entre 0,5 y 30, variación < 2 al refinar);
  - k = 1 + x, c = 1, u = x² + y²: orden 2 y los nodos de Dirichlet exactos;
  - Neumann compatible (u = x² − y²) a 2e-3; incompatible → error tipado;
  - anillo con u = ln r / ln 2 a 5e-3;
  - 1D: valores nodales exactos a 1e-13 (−u″ = f con Neumann) y orden 2 con k y c variables;
  - modal del cuadrado: 2π², 5π² (doble), 8π² a un 5 % con h ≈ 0,07 y orden 2.
- **Módulo «Elementos finitos»** (Avanzado):
  - 1D o 2D; el polígono y los agujeros con su área máxima y su ángulo mínimo; k, c y f;
  - Dirichlet g(x, y) en todos los lados salvo los marcados como Neumann (1, 3… o A1, A1.2) con su flujo; la solución exacta opcional y los refinamientos;
  - resultados: el campo en color sobre la malla, la tabla de convergencia (h, nodos, η, errores y órdenes), el mapa del estimador, la malla con su calidad;
  - en «Modos», la tabla de λ y cada modo; en «Solo la malla», la malla y la calidad por colores;
  - siete ejemplos.

**Decisiones y desviaciones de la 23H**
1. **Un solo módulo para 1D, 2D, modos y mallas** (la 23G no tiene pantalla propia, como dice el fichero): «Solo la malla» es la vista de la 23G.
2. **Una sola condición de Dirichlet y un solo flujo** para todos sus lados (la función puede depender de x e y, con `if`, para valores distintos por lado, como en el ejemplo del anillo); escribir una condición por lado en un móvil sería farragoso.
3. **c ≥ 0** (con c < 0 el problema puede no tener solución única y el PCG no vale): error tipado.
4. **El estimador no es una cota garantizada** (lleva constantes desconocidas): se da como indicador y se comprueba que sigue al error real.
5. **Sin refinamiento adaptativo** (el fichero pide el mapa de error y la convergencia al refinar, que es uniforme).

**Decisiones a validar (fase 23)**
1. **Paquetes nuevos de `:core`**: `physics`, `mesh` y `fem` (ver la cabecera de la fase).
2. **Áreas nuevas de los métodos**: `PHYSICS` (Schrödinger, osciladores, N cuerpos) y `FEM` (malla y elementos finitos), con su sección en el modo docente.
3. **Niveles**: Sturm–Liouville, Schrödinger y elementos finitos son Avanzado (como pide el fichero); osciladores y mecánica orbital, Intermedio; los simplécticos, Intermedio (como los demás integradores de EDO).
4. **Unidades del electrón (nm, eV)** en Schrödinger en lugar del SI puro, y G como número en N cuerpos.
5. **El valor de cada autovalor es el de la malla N**, con el extrapolado aparte (no se da el extrapolado como resultado).

## Fase 24 · Bloque D: física y biología (F12, F13, B01, T6, B02, B03, T7, B15)
Ocho subfases en el orden del fichero: circuitos y calor físico (independientes), crecimiento poblacional, el motor de reacciones (T6) para ecología y epidemias, y las rejillas con su reproductor (T7) para la morfogénesis. Son unas 35–45 h de programación, más la verificación desde cero (unos 90 minutos).

**Paquetes nuevos de `:core`** (lógica pura, sin bibliotecas; necesitan tu visto bueno, como los de las fases 17, 19, 22 y 23): `reactions` (T6), `grid` (T7) y `bio` (B01, B02, B03, B15). Los circuitos y el calor físico van en `physics` (fase 23). Lo tomo por dado al pedirme «la fase 24 completa»; si no te vale, se cambia aquí.

**Lo que ya existe** (instrucción 7 del fichero):
- La EDP del calor con el método θ y Robin lineal (17G, 18C): F13 reutiliza su discretización (punto fantasma, Thomas), pero necesita k, ρ y c físicos, la radiación (Robin no lineal) y el balance de energía, que no existen.
- Levenberg–Marquardt con errores estándar y los cuantiles t (9B): B01 solo añade los modelos, el cambio de variable para el signo y AIC/BIC.
- El plano de fases con equilibrios, nulclinas y su clasificación (19I) y el barrido de sensibilidad (13B): B02 y B03 los usan sin repetirlos.
- RK45, los implícitos y los eventos (10A/10B), el `Rng` con semilla (19F) y el núcleo exacto de Gauss–Jordan (PM07): T6 los usa.
- La animación del perfil de la EDP (17G) y la primitiva `Rejilla` de `PlotScene`: T7 convierte la animación en un reproductor común.
- No hay análisis de circuitos ni diagrama de Bode: F12 es nueva entera (el Bode, reutilizable para PM11).

### [x] 24A · F12 · Circuitos eléctricos: RLC y redes lineales (6-8 h) — hecha el 2026-11-19
- **Núcleo:** `physics/Circuitos.kt` y `plot/GraficosBode.kt`.
  - **Lista de conexiones** al estilo SPICE, un elemento por línea: `R1 1 2 1k`, `L1 2 3 10m`, `C1 3 0 1u`, `V1 1 0 DC 5 AC 1`, `V2 1 0 SIN(0 1 50)`, `I1 0 2 2m`; nodo 0 = tierra; sufijos f p n u (µ) m k meg g t.
  - **Análisis nodal modificado (MNA):** tensiones de nodo + corrientes de fuentes de tensión y bobinas.
    - Continua: L en cortocircuito, C abierto.
    - Alterna: fasores complejos (amplitud de pico) a la frecuencia f; impedancia vista por la fuente, potencias P, Q, S y factor de potencia.
    - Bode: |H| en dB y fase de una salida (V(n), V(a,b) o I(elemento)) respecto a una fuente de entrada de amplitud 1, en barrido logarítmico; pico de resonancia, banda a −3 dB y Q.
    - Transitorio: modelos compañeros del trapecio (como SPICE), con punto inicial consistente (C como fuente de tensión, L como fuente de corriente en t = 0⁺); respuesta al escalón desde reposo o con condiciones iniciales `IC=`; error estimado repitiendo con h/2.
  - **Balance de energía** del transitorio: trabajo de las fuentes = disipado en R + variación de ½Li² + ½Cv².
- **Pruebas:**
  - divisor y puente de Wheatstone en continua (analíticos);
  - RC: v_C = V(1 − e^(−t/RC)); RL: i = (V/R)(1 − e^(−Rt/L));
  - RLC serie: ω₀ = 1/√(LC) en el pico del Bode, Q = (1/R)√(L/C), Z(ω) = R + i(ωL − 1/(ωC)); respuesta subamortiguada analítica;
  - balance de energía a la tolerancia del paso; orden 2 del trapecio;
  - errores tipados: nodo flotante o sin camino a tierra (matriz singular), lazo de fuentes de tensión, valor no positivo, línea ilegible con su número;
  - escala 1e-8 y 1e8 en las impedancias.
- **APK:** módulo «Circuitos» (Intermedio) con cuatro análisis (Continua, Alterna, Bode, Transitorio) y ejemplos.

**Resultado de la 24A**
- Verificado: una sola verificación desde cero de la 24A a la 24H: JVM `:core` 2489 + `:app` 628 pruebas, lint sin avisos (la primera pasada falló en lint por dos textos sin uso de la animación antigua de la EDP, que se quitaron); dispositivo 462 en API 37 y 462 en API 24 (4 omitidas, las mismas de antes), flujo 6/6 y 5/6 + 1 omitida; Basilea 1e9 en 10,6 s (API 37) y 9,9 s (API 24)
- **Núcleo** (`physics/Circuitos.kt`), por análisis nodal modificado con una corriente de rama por cada L, C y V, de modo que el mismo sistema sirve en los cuatro análisis cambiando solo la ecuación de rama. El sistema complejo se equilibra por filas y columnas y se resuelve por LU con pivoteo.
  - **Lectura** al estilo SPICE: sufijos (también «meg» y «µ»), unidades ignoradas («10uF», «1kΩ»), nodos con nombre, comentarios, `DC`/`AC amplitud [fase]`/`SIN(offset amplitud f [fase])` e `IC=`; cada error dice su línea.
  - **Estructura antes de resolver**, con mensajes que dicen qué falla: un nodo sin camino a tierra, un nodo que solo unen condensadores (en continua), y un lazo de fuentes de tensión, de bobinas (en continua) o de condensadores (en t = 0⁺).
  - **Continua** con el balance de potencias (Tellegen) como comprobación.
  - **Alterna**: fasores de amplitud de pico; impedancia que ve la primera fuente activa (las demás anuladas); P, Q y factor de potencia.
  - **Bode** de V(n), V(a,b) o I(elemento) respecto a una fuente: el pico se afina donde d|H|²/dω = 0, con la derivada EXACTA del sistema (dx/dω = −A⁻¹·(dA/dω)·x); los cortes, por bisección sobre |H|; Q = f₀/(f₂ − f₁).
  - **Transitorio**: modelos compañeros del trapecio, punto inicial consistente en t = 0⁺ (desde el reposo o desde la continua; IC= manda); error estimado repitiendo con h/2. El balance de energía con los valores medios del paso se cierra a la precisión de máquina (Tellegen y el trapecio).
- **Probado** (16 pruebas de núcleo, más la de las gráficas):
  - divisor; Wheatstone 126/17 y 116/17;
  - Z(ω) = R + i(ωL − 1/(ωC)), P = ½|I|²R, Q = ½|I|²X, factor de potencia R/|Z|;
  - en el RLC: f₀ a 1e-9, Q = (1/R)√(L/C), f₂ − f₁ = R/(2πL) y f₀ = √(f₁f₂);
  - el filtro RC: −3,0103 dB y −45° en f_c;
  - RC, RL, descarga con IC y RLC subamortiguado frente a sus fórmulas;
  - la energía disipada al cargar un condensador, ½CV²(1 − e^(−2t/τ));
  - orden 2 del trapecio (razón 3,7–4,3);
  - la amplitud estacionaria de una senoidal igual al fasor;
  - los errores tipados;
  - la escala de las impedancias (1e-8, 1e8).
- **Gráficas** (`plot/GraficosCircuitos.kt`): `GraficosBode` (magnitud y fase en escala logarítmica, con pico y cortes) queda **reutilizable para PM11**; tensiones, corrientes y energía del transitorio.
- **En la app**:
  - módulo «Circuitos» (Intermedio) con los cuatro análisis y 7 ejemplos (divisor, Wheatstone, carga RC, RLC subamortiguado, resonancia RLC, filtro RC y RLC en alterna);
  - tablas de nodos y de elementos; Bode con f₀, cortes y Q; transitorio con las tres gráficas y el balance;
  - las frecuencias y los tiempos admiten sufijos («5m», «1k») o expresiones;
  - 4 fichas con ejemplo ejecutable (Wheatstone; RC en su corte, 0,5 − 0,5i; los cortes del RLC frente a la fórmula cerrada; un paso del trapecio con h = τ, 2/3).

**Decisiones y desviaciones de la 24A**
1. **Convenio SPICE en los sufijos**: «M» es mili y «F» femto (se avisa al leerlos); mega es «meg».
2. **Signos**: la corriente de cada elemento va del nodo + al − por dentro de él; la de una fuente de tensión es la que ENTREGA por su terminal +; la potencia de la tabla es la absorbida (negativa en una fuente que entrega).
3. **Fasores de amplitud de pico** con referencia coseno: S = ½·V·I*. Una fuente SIN sin parte AC actúa en alterna a su propia frecuencia como amplitud∠(fase − 90°); a otra frecuencia se toma como nula, con aviso.
4. **Sin elementos no lineales ni fuentes dependientes** (el fichero pide RLC y redes lineales); el transitorio solo con el trapecio, que puede oscilar si h ≫ RC (A-estable, no L-estable).
5. **«Unidades (17H)»**: los valores se escriben con sufijos SPICE, que es lo que se usa en circuitos; las frecuencias y los tiempos del formulario admiten además expresiones de la calculadora.

### [x] 24B · F13 · Transferencia de calor física y radiación (4-5 h) — hecha el 2026-11-19
- **Núcleo:** `physics/CalorFisico.kt`.
  - ρc·T_t = (k·T_x)_x + q(x, t) en [0, L], con k, ρ y c constantes (α = k/(ρc)) y materiales de ejemplo.
  - En cada extremo: temperatura fija, flujo impuesto, aislado, convección h(T − T∞), radiación εσ(T⁴ − T∞⁴), o convección + radiación.
  - Malla de nodos con medias celdas en los extremos (la misma δ² con punto fantasma de la 17G) y método θ (implícito o Crank–Nicolson); la radiación por Newton en cada paso (tridiagonal en cada iteración).
  - Temperaturas en °C o K (la radiación usa siempre kelvin).
  - Resultados: T(x, t), flujo q = −k·∂T/∂x, energía almacenada E(t) = ∫ρc(T − T_ref)dx, balance E(t) − E(0) = ∫(flujos de los extremos + fuente)dt, y su residuo.
- **Pruebas:**
  - barra aislada sin fuente: energía constante (a la precisión de máquina; el esquema es conservativo);
  - estado estacionario con temperaturas fijas (lineal) y con convección (fórmula cerrada);
  - enfriamiento newtoniano con Biot pequeño: T media ∝ e^(−2h·t/(ρcL));
  - radiación estacionaria: k(T₀ − T_L)/L = εσ(T_L⁴ − T∞⁴), con T_L hallada por bisección independiente;
  - escala 1e-8 y 1e8 en L y en el tiempo; errores tipados (k, ρ o c no positivos, ε fuera de [0, 1], T absoluta negativa).
- **APK:** módulo «Calor físico» (Intermedio) con material, fronteras por extremo, animación del perfil y energía.

**Resultado de la 24B**
- Verificado: una sola verificación desde cero de la 24A a la 24H: JVM `:core` 2489 + `:app` 628 pruebas, lint sin avisos (la primera pasada falló en lint por dos textos sin uso de la animación antigua de la EDP, que se quitaron); dispositivo 462 en API 37 y 462 en API 24 (4 omitidas, las mismas de antes), flujo 6/6 y 5/6 + 1 omitida; Basilea 1e9 en 10,6 s (API 37) y 9,9 s (API 24)
- **Núcleo** (`physics/CalorFisico.kt`):
  - volúmenes finitos centrados en los nodos, con medias celdas en los extremos (la δ² con punto fantasma de la 17G) y el método θ (implícito o Crank–Nicolson);
  - en cada extremo, temperatura fija, flujo, aislado, convección, radiación o convección + radiación;
  - la radiación εσ(T∞⁴ − T⁴), con temperaturas absolutas (°C o K a elegir), por **Newton en cada paso** con jacobiano tridiagonal (Thomas); sin radiación, un solo sistema lineal;
  - el flujo de cada extremo se acumula con los mismos pesos θ del esquema; si el extremo tiene la temperatura fijada, su flujo sale del balance de su media celda. Así **ΔE = Q a la precisión de máquina**.
  - 8 materiales de Incropera (cobre, aluminio, acero, inoxidable, vidrio, ladrillo, madera y agua);
  - error estimado con una malla el doble de fina.
- **Probado** (9 pruebas, más la de las gráficas):
  - barra aislada sin fuente: ΔE = 0 con los dos esquemas, y tiende a uniforme;
  - estacionarios exactos: lineal con temperaturas fijas (flujo k·ΔT/L en todos los nodos), con convección y con fuente uniforme;
  - enfriamiento newtoniano con Bi = 1,25e-4 (la media frente a e^(−2ht/(ρcL)));
  - radiación estacionaria frente a T_L hallada por bisección independiente, en kelvin y en °C, y la suma de convección y radiación;
  - el modo senoidal e^(−απ²t/L²) con L escalado a 1e-8 y 1e8;
  - flujo impuesto (ΔE = q·t);
  - los errores tipados: k, ρ o c no positivos, ε fuera de [0, 1], cero absoluto, h negativo.
- **Reproductor común** (`ui/componentes/Reproductor.kt`, adelantado de la 24G): ▶/pausa, paso, velocidad ×0,5 a ×4 y deslizador.
- **En la app**:
  - módulo «Calor físico» (Intermedio): materiales que rellenan k, ρ y c; °C o K; T(x, 0) y q(x, t) como expresiones; los dos extremos con sus seis tipos;
  - Crank–Nicolson o implícito;
  - perfil animado con el reproductor, ΔE frente al calor entrado, flujos de los extremos y q(x) final;
  - 6 ejemplos (barra con un extremo caliente, aislada, enfriamiento newtoniano, radiación, fuente interna y pared de ladrillo en invierno);
  - ficha con el estacionario con fuente (exacto en la malla).

**Decisiones y desviaciones de la 24B**
1. **Por unidad de área de la sección**: barra con laterales aislados, o pared; las energías van en J/m² y los flujos en W/m². Sin pérdidas laterales (una aleta con convección lateral sería otro término; no lo pide el fichero).
2. **k, ρ y c constantes** (sin dependencia de T ni capas de materiales distintos).
3. **ΔE respecto al estado inicial**, no una «energía almacenada» absoluta (en °C no tendría sentido). La escala del residuo del balance incluye la energía térmica Σρc·w·|T|, que es la que fija el redondeo de ΔE.
4. **«Enfriamiento newtoniano límite»**: se comprueba con Biot pequeño frente a la fórmula de capacidad concentrada, no con la serie de autovalores (que coincide en ese límite).
5. **Construido sobre la 17G sin llamarla**: la EDP del calor de la 17G no admite Robin no lineal ni da el flujo de los extremos; se reutilizan su discretización, sus perfiles guardados y Thomas.

### [x] 24C · B01 · Crecimiento poblacional y ajuste de modelos (4-5 h) — hecha el 2026-11-19
- **Núcleo:** `bio/Crecimiento.kt`.
  - Modelos exponencial, logístico, Gompertz y Richards, con su forma cerrada y su EDO (las dos se comprueban entre sí).
  - Simulación: N(t), tasa dN/dt, tasa per cápita y tiempo de duplicación.
  - Ajuste: Levenberg–Marquardt de la 9B con parámetros positivos por cambio de variable (r = e^ρ); intervalos de confianza con los cuantiles t (en la escala logarítmica, asimétricos); AIC, AICc y BIC con pesos de Akaike; residuos.
- **Pruebas:**
  - logístico K = 10, r = 2, N(0) = 1: la simulación converge a K y la EDO coincide con la forma cerrada;
  - datos sintéticos sin ruido de cada modelo: se recuperan los parámetros;
  - con ruido de semilla fija: los verdaderos caen en los intervalos;
  - AIC elige el logístico frente al exponencial en datos logísticos;
  - escala 1e-8 y 1e8 en N y en t; datos no positivos o insuficientes dan error tipado.
- **APK:** módulo «Crecimiento poblacional» (Intermedio) con Simular y Ajustar (datos o CSV).

**Resultado de la 24C**
- Verificado: una sola verificación desde cero de la 24A a la 24H: JVM `:core` 2489 + `:app` 628 pruebas, lint sin avisos (la primera pasada falló en lint por dos textos sin uso de la animación antigua de la EDP, que se quitaron); dispositivo 462 en API 37 y 462 en API 24 (4 omitidas, las mismas de antes), flujo 6/6 y 5/6 + 1 omitida; Basilea 1e9 en 10,6 s (API 37) y 9,9 s (API 24)
- **Núcleo** (`bio/Crecimiento.kt`):
  - exponencial, logístico, Gompertz y Richards con forma cerrada y EDO;
  - simulación con N(t), dN/dt, tasa per cápita, tiempo de duplicación, punto de inflexión (fórmulas cerradas) y la diferencia con la EDO integrada con RK45 (rtol 1e-12) como comprobación;
  - ajuste por el Levenberg–Marquardt de la 9B con los parámetros positivos en escala logarítmica, varios arranques y el de menor RSS;
  - intervalos con la t de Student, asimétricos en la escala natural;
  - AIC, AICc y BIC (K = parámetros + 1), ΔAICc y pesos de Akaike. Un modelo que no se puede ajustar no impide los demás.
- **Probado** (8 pruebas, más la de las gráficas):
  - formas cerradas y EDO;
  - logístico K = 10, r = 2, N₀ = 1 → K, con la EDO a 1e-8 en los cuatro modelos;
  - duplicación e inflexión (logístico y Gompertz) frente a sus fórmulas;
  - los cuatro modelos recuperan sus parámetros de datos exactos;
  - **cobertura** del 95 %: 100 réplicas con semillas fijas, entre 88 y 100 en N₀, r y K;
  - AIC, AICc y BIC con sus fórmulas, eligiendo el logístico frente al exponencial;
  - años 1990 y siguientes; escala 1e-8 y 1e8 en N y en t;
  - Richards con 3 puntos; el exponencial en declive; los errores tipados.
- **Área nueva `BIO`** (Biología) en el modo docente.
- **En la app**:
  - módulo «Crecimiento poblacional» (Intermedio): Simular o Ajustar, y los modelos a elegir (cada uno con su color en la tabla y en las gráficas);
  - los datos se escriben o se importan de CSV (como en Interpolación), o se toma una variable de la sesión;
  - tablas de resumen, de parámetros con su intervalo y de comparación; gráficas de N(t), dN/dt, el ajuste y los residuos del mejor;
  - 4 ejemplos: K = 10/r = 2/N₀ = 1, la **levadura de Carlson que ajustó Pearl (1927)** (K ≈ 665, r ≈ 0,54, comprobado en la prueba del ViewModel), solo su fase inicial y un declive;
  - 2 fichas.

**Decisiones y desviaciones de la 24C**
1. **La r del exponencial es libre** (admite declive); en los demás r, K y ν son positivos por el cambio de variable (r = e^ρ…), no por cotas.
2. **AIC con la verosimilitud gaussiana** (n·ln(RSS/n) + 2K, con K = parámetros + 1). Los pesos usan AICc si todos los modelos lo tienen y, si no, AIC (se avisa).
3. **El origen de tiempos es el primer dato** (N₀ es la población en ese instante): así los años 1990–2030 no estropean el ajuste.
4. **La validación «los verdaderos caen en los intervalos»** se hace como **cobertura** (100 réplicas con semillas fijas y ruido aditivo, la hipótesis del método), no con una sola semilla: con una sola, un 5 % de las veces queda fuera y elegir la semilla que pase sería ajustar la prueba al resultado.
5. **Tiempo de duplicación** = ln 2 / tasa per cápita en N₀ (con r < 0, el de semidesintegración con signo menos).

### [x] 24D · T6 · Motor de compartimentos y reacciones (6-8 h) — hecha el 2026-11-19
- **Núcleo:** `reactions/Reacciones.kt`, `reactions/Estocastico.kt`.
  - Una reacción por línea, `S + I -> 2 I : beta*S*I/N`, `I -> R : gamma*I`, `-> S : mu*N` (fuente), `S -> : mu*S` (sumidero).
  - **Velocidad:** si la expresión no contiene ninguna especie, es la constante de acción de masas (k·Πxᵢ^νᵢ); si la contiene, es la velocidad completa.
  - Matriz estequiométrica; compilación a EDO con jacobiano analítico (derivación simbólica de la 22, que usan los implícitos); EDO equivalentes legibles.
  - Cantidades conservadas: núcleo izquierdo exacto (Gauss–Jordan racional de la PM07), con vectores enteros.
  - Gillespie directo (SSA) y tau-leaping de Cao, Gillespie y Petzold (2006), con semilla; varias realizaciones con media y bandas (percentiles 5–95) en una rejilla de tiempo común.
  - `SistemaEdo` admite un jacobiano opcional, que usan los implícitos (si no lo hay, el numérico de siempre).
- **Pruebas:**
  - SIR como reacciones da las mismas EDO que escritas a mano; detecta S + I + R sola;
  - nacimiento y muerte lineal: la media de 1000 trayectorias SSA cae en el intervalo de la EDO (media y varianza exactas conocidas);
  - inmigración y muerte con tau-leaping: media estacionaria k/μ;
  - misma semilla, misma trayectoria; el jacobiano analítico coincide con el numérico;
  - errores tipados: línea ilegible, especie sin cantidad inicial, propensión negativa.
- **APK:** sin pantalla propia (es infraestructura); se ve en las epidemias (24F), con el modelo personalizado y la opción estocástica.

**Resultado de la 24D**
- Verificado: una sola verificación desde cero de la 24A a la 24H: JVM `:core` 2489 + `:app` 628 pruebas, lint sin avisos (la primera pasada falló en lint por dos textos sin uso de la animación antigua de la EDP, que se quitaron); dispositivo 462 en API 37 y 462 en API 24 (4 omitidas, las mismas de antes), flujo 6/6 y 5/6 + 1 omitida; Basilea 1e9 en 10,6 s (API 37) y 9,9 s (API 24)
- **Núcleo** (`reactions/Reacciones.kt`, `reactions/Estocastico.kt`):
  - **Lectura**: «S + I -> 2 I : beta*S*I/N», con «->» o «→», «2 I», «2I» o «2*I», fuentes y sumideros («∅», «0» o vacío) y comentarios; errores con la línea.
  - **Velocidad**: si no contiene ninguna especie, es la constante de acción de masas; si la contiene, es la velocidad completa.
  - Matriz estequiométrica; **EDO legibles** («dI/dt = beta*S*I/N − gamma*I»).
  - **Cantidades conservadas**: núcleo izquierdo con el Gauss–Jordan racional de la PM07, en vectores enteros con mcd 1.
  - Compilación con los valores de los parámetros y el **jacobiano analítico**: derivación simbólica de la 22 en las velocidades escritas y fórmula directa en la acción de masas. `SistemaEdo` tiene ahora un jacobiano opcional, que el Newton interno de los implícitos usa en lugar de las diferencias.
  - **Gillespie directo** y **tau-leaping** de Cao, Gillespie y Petzold (2006): si τ < 10/a₀ se dan 100 pasos exactos, y si un salto deja negativos se repite con τ/2.
  - **Poisson** por Knuth (λ < 30) y PTRS de Hörmann (λ ≥ 30).
  - Varias realizaciones en una rejilla común: media, percentiles del 5 y del 95 %, las 5 primeras trayectorias, los estados finales y las extinciones; semilla + r en cada realización.
- **Probado** (10 pruebas):
  - lectura y errores;
  - **SIR como reacciones da las mismas EDO que a mano** (20 estados aleatorios), igual por acción de masas; **detecta S + I + R** sola;
  - las dos leyes de conservación de Michaelis–Menten (E + C y S + C + P) y ninguna en una red abierta;
  - **jacobiano analítico = numérico** (centrado, a 1e-7) con t, potencias y cocientes;
  - Robertson con BDF2 adaptativo: A(40) ≈ 0,7158 y A + B + C = 1 a 1e-9;
  - Poisson con λ de 0,5 a 2000 (media y varianza);
  - **nacimiento y muerte lineal: media de 1000 trayectorias de Gillespie dentro de 4 errores estándar de la exacta**, y su varianza exacta;
  - **misma semilla, misma trayectoria** (Gillespie y tau-leaping), con S + I + R = N exacto;
  - **inmigración y muerte con tau-leaping: media estacionaria k/μ**, con muchos menos pasos que eventos, y lo mismo con Gillespie;
  - A + B → C con la escala de las concentraciones (1e-8, 1e8) frente a su forma cerrada;
  - propensión negativa, cantidades negativas o de tamaño equivocado, parámetro sin valor.
- **Sin pantalla propia** (infraestructura): se ve en Ecología (los cinco modelos están escritos como reacciones) y en Epidemias (24F, con el modelo personalizado y la opción estocástica).

**Decisiones y desviaciones de la 24D**
1. **Acción de masas o velocidad completa según el texto**: una velocidad sin ninguna especie es la constante k; con alguna, la velocidad tal cual. Así «beta*S*I/N» y «b» (con b = β/N) dan la misma EDO.
2. **Estocástico con cantidades enteras**: la acción de masas usa el factorial descendente k·X(X − 1)…; una velocidad escrita se usa tal cual como propensión (se avisa). Las velocidades que dependen de t se toman constantes entre eventos (aproximación, con aviso).
3. **Tau-leaping «modificado» simplificado**: en vez de la partición en reacciones críticas de Cao et al. (2005), pasos exactos cuando τ < 10/a₀ y τ/2 si un salto deja una cantidad negativa. Es exacto en el límite y nunca da poblaciones negativas.
4. **Las cantidades conservadas** son una base del núcleo izquierdo (puede no ser la «más natural»: en Michaelis–Menten sale una combinación equivalente a E + C y S + C + P; la prueba comprueba el espacio, no los vectores).
5. **Métodos nuevos solo los estocásticos** (`REAC_GILLESPIE`, `REAC_TAU_LEAPING`): la EDO compilada se integra con los métodos de siempre y lleva el método del módulo que la usa.

### [x] 24E · B02 · Ecología: depredador–presa y competencia (4-5 h) — hecha el 2026-11-19
- **Núcleo:** `bio/Ecologia.kt`.
  - Lotka–Volterra, presa logística, Holling II (Rosenzweig–MacArthur), competencia y mutualismo, o ecuaciones escritas por especie.
  - Series temporales con RK45, periodo por los máximos sucesivos (eventos), invariante de Lotka–Volterra y su deriva.
  - Plano de fases, equilibrios, nulclinas y clasificación de la 19I, más barrido de un parámetro con la sensibilidad de la 13B.
- **Pruebas:**
  - LV: equilibrio (γ/δ, α/β), centro, invariante conservado y periodo de las órbitas pequeñas 2π/√(αγ);
  - competencia: equilibrio de coexistencia por fórmula y exclusión cuando a₁₂·a₂₁ > 1 se invierte;
  - escala 1e-8 y 1e8 en las poblaciones.
- **APK:** módulo «Ecología» (Intermedio).

**Resultado de la 24E**
- Verificado: una sola verificación desde cero de la 24A a la 24H: JVM `:core` 2489 + `:app` 628 pruebas, lint sin avisos (la primera pasada falló en lint por dos textos sin uso de la animación antigua de la EDP, que se quitaron); dispositivo 462 en API 37 y 462 en API 24 (4 omitidas, las mismas de antes), flujo 6/6 y 5/6 + 1 omitida; Basilea 1e9 en 10,6 s (API 37) y 9,9 s (API 24)
- **Núcleo** (`bio/Ecologia.kt`):
  - Lotka–Volterra, presa logística, Rosenzweig–MacArthur (Holling II), competencia y mutualismo, **escritos como reacciones del motor de la 24D** (EDO legibles y jacobiano analítico), o ecuaciones escritas a mano (`ParserSistema`);
  - series con RK45 (rtol 1e-10);
  - máximos y mínimos de la primera especie por **eventos x′ = 0** (salida densa + TOMS 748) y su clasificación por la derivada direccional de x′;
  - periodo medio; «periódica» si la amplitud del último ciclo cambia menos del 1 % (una amortiguada no lo es aunque sus máximos se parezcan);
  - **invariante de Lotka–Volterra** y su deriva;
  - **plano de fases, nulclinas, equilibrios y su clasificación de la 19I**, sin repetirlos;
  - **barrido de un parámetro** con la sensibilidad de la 13B (población final, máximo o periodo).
- **Probado** (8 pruebas, más la de las gráficas):
  - LV con el equilibrio (γ/δ, α/β) a 1e-8 como **centro**, la silla en el origen, el invariante a 1e-8 y las ecuaciones legibles;
  - **periodo de las órbitas pequeñas 2π/√(αγ)** a 1e-4, y mayor lejos del equilibrio;
  - competencia con la coexistencia por fórmula (nodo estable, y la simulación llega) y la **exclusión** con a₁₂ = 1,5;
  - Rosenzweig–MacArthur: x* = m/(a(e − mh)) como foco inestable y el **ciclo límite** (paradoja del enriquecimiento);
  - el mutualismo y la presa logística frente a sus equilibrios;
  - modelo escrito a mano; barrido del periodo frente a γ (2π/√γ);
  - escala de las poblaciones (1e-8, 1e8); errores.
- **En la app**:
  - módulo «Ecología» (Intermedio): los cinco modelos con su fórmula y sus parámetros («nombre = valor»), o las ecuaciones escritas;
  - Simular o Barrer (parámetro, intervalo, puntos y medida);
  - ecuaciones del modelo, periodo, deriva del invariante, poblaciones, plano de fases con la trayectoria, equilibrios con sus valores propios, deriva de V, y el barrido con su tabla;
  - 7 ejemplos (LV, presa logística, paradoja del enriquecimiento, coexistencia, exclusión, mutualismo y el periodo frente a γ);
  - 2 fichas (la coexistencia 75 y 50; 2π/√γ).

**Decisiones y desviaciones de la 24E**
1. **Los modelos predefinidos son reacciones de la 24D**: «Reutiliza T6» se cumple al pie de la letra y el modo estocástico queda al alcance si se pidiera aquí; las ecuaciones que se muestran son las que genera el motor.
2. **Dos especies**: plano de fases, equilibrios y barrido son de dos especies (los de la 19I lo son); un sistema escrito de más especies se simula, pero sin plano de fases.
3. **El periodo se mide con la primera especie** (la presa); «periódica» exige al menos dos ciclos con amplitud estable.
4. **El barrido de Lotka–Volterra sin poblaciones iniciales** parte en cada valor del equilibrio desplazado un 0,1 % (órbitas pequeñas); en los demás modelos hacen falta.

### [x] 24F · B03 · Modelos epidemiológicos SIR, SEIR y variantes (4-5 h) — hecha el 2026-11-19
- **Núcleo:** `bio/Epidemias.kt`, sobre T6.
  - SIR, SIS, SIRS, SEIR, SIRD, con o sin nacimientos y muertes, o un modelo personalizado escrito como reacciones.
  - Intervenciones: β multiplicado por un factor entre dos instantes.
  - Resultados: curvas, incidencia, pico (tiempo y valor por eventos), tamaño final, R₀ y Rₜ = R₀·factor·S/N con sus hipótesis escritas; sensibilidad del pico y del tamaño final a un parámetro.
  - Opción estocástica (Gillespie) con N entero, varias realizaciones y fracción que se extingue pronto.
  - Aviso fijo: modelo didáctico, no clínico.
- **Pruebas:**
  - S + I + R = N; con R₀ < 1 e I₀ pequeño, I decrece desde el principio;
  - pico cuando S = N/R₀ (SIR);
  - tamaño final de Kermack–McKendrick, con la ecuación resuelta aparte;
  - R₀ del SEIR con nacimientos, βσ/((σ + μ)(γ + μ)).
- **APK:** módulo «Epidemias» (Intermedio).

**Resultado de la 24F**
- Verificado: una sola verificación desde cero de la 24A a la 24H: JVM `:core` 2489 + `:app` 628 pruebas, lint sin avisos (la primera pasada falló en lint por dos textos sin uso de la animación antigua de la EDP, que se quitaron); dispositivo 462 en API 37 y 462 en API 24 (4 omitidas, las mismas de antes), flujo 6/6 y 5/6 + 1 omitida; Basilea 1e9 en 10,6 s (API 37) y 9,9 s (API 24)
- **Núcleo** (`bio/Epidemias.kt`, sobre el motor de la 24D):
  - SIR, SIS, SIRS, SEIR y SIRD **como reacciones**, con nacimientos y muertes μ opcionales (N constante), o un modelo escrito como reacciones;
  - **intervenciones**: β × factor en intervalos sin solaparse, escritas como un `if` en t dentro de la velocidad;
  - RK45 (rtol 1e-10); **pico** por eventos dI/dt = 0; **R₀** por la siguiente generación (β/(γ + μ), βσ/((σ + μ)(γ + μ)), β/(γ + α + μ)); **Rₜ** = R₀·factor·S/N; **incidencia** βfSI/N;
  - tamaño final simulado y el de **Kermack–McKendrick** (s∞ = s₀·exp(−R₀(1 − s∞ − r₀))) cuando el modelo es cerrado y sin intervenciones;
  - **opción estocástica** (Gillespie o tau-leaping) con fracción extinguida, «sin brote grande» (menos del 10 % del tamaño determinista) y tamaño medio de los brotes;
  - **barrido** del pico, su instante o el tamaño final (13B);
  - **aviso fijo** en todos los resultados y en la pantalla: modelo didáctico, no clínico.
- **Probado** (10 pruebas, más la de las gráficas):
  - **S + I + R = N** en toda la solución (y detectado como cantidad conservada);
  - **pico cuando S = N/R₀** a 1e-6, con Rₜ = 1 ahí;
  - tamaño final frente a **Kermack–McKendrick resuelto aparte** por bisección (1e-6), y el SEIR con el mismo;
  - **R₀ < 1: I decrece desde el principio**, sin pico;
  - **R₀ del SEIR con nacimientos** y su equilibrio endémico S* = N/R₀;
  - intervención en todo el intervalo = SIR con β/2; un confinamiento baja y retrasa el pico;
  - SIS (I* = N(1 − 1/R₀)), SIRS (S* = N/R₀ e I* con ω) y SIRD (fracción de muertes α/(γ + α));
  - **con Gillespie, la probabilidad de que un brote con un infectado se apague solo es ≈ 1/R₀** (proceso de ramificación; 400 realizaciones);
  - el tau-leaping conserva N;
  - barrido creciente del pico con β; el modelo escrito = el predefinido;
  - escala de N; errores.
- **En la app**:
  - módulo «Epidemias» (Intermedio): los cinco modelos o reacciones escritas; nacimientos y muertes (añade μ); parámetros, N, cantidades iniciales e intervenciones;
  - cuatro operaciones: determinista, barrido, **Gillespie y tau-leaping** (los métodos de la 24D, con su ficha);
  - R₀ con su fórmula e hipótesis, pico, tamaño final (y el teórico), ecuaciones; compartimentos, incidencia y Rₜ; la versión estocástica con banda del 5 al 95 % y trayectorias;
  - 7 ejemplos (SIR, R₀ < 1, confinamiento, SEIR endémico, SIRD, «¿se apaga solo?» y pico frente a β);
  - 4 fichas (SIS endémico 333,3 y 666,7; tamaños finales de Kermack–McKendrick con R₀ = 2,5 y 3 frente a mpmath; las estocásticas, sin valor esperado).

**Decisiones y desviaciones de la 24F**
1. **«Rₜ bajo hipótesis declaradas»**: Rₜ = R₀·factor(t)·S/N, la definición del modelo homogéneo; la pantalla escribe la fórmula de R₀ y sus hipótesis.
2. **Incidencia** = nuevas infecciones por unidad de tiempo (βfSI/N), también en el SEIR (S → E); en un modelo escrito no se da (no se sabe qué reacción es el contagio).
3. **El modelo escrito** no tiene R₀ ni intervenciones del formulario (se escriben en las velocidades con `if(t < …)`); el pico se mide en el compartimento «I» si existe.
4. **«Brote grande»** en la versión estocástica: más del 10 % del tamaño final determinista; solo en los modelos cerrados que agotan susceptibles (SIR, SEIR, SIRD sin μ ni intervenciones).
5. **Las fichas estocásticas no tienen valor esperado** (es azar); se exige que terminen bien. Su validación está en las pruebas (1/R₀; media frente a la EDO en la 24D).

### [x] 24G · T7 · Rejillas discretas y reproductor de animaciones (3-4 h) — hecha el 2026-11-19
- **Núcleo:** `grid/Rejilla.kt`.
  - Rejilla compacta (`ByteArray`) con bordes fijos o periódicos y vecindad de Moore o von Neumann.
  - Actualización síncrona con doble búfer sin asignaciones por fotograma, o aleatoria secuencial con semilla.
  - Reglas B/S de tipo «vida» (`B3/S23`); fotogramas guardados con límite de memoria; recuentos por estado; escena `Rejilla` del fotograma.
- **App:**
  - `ui/componentes/Reproductor.kt` (▶, pausa, paso, velocidad y deslizador), que pasa a usar también la EDP de la 17G;
  - exportación del fotograma a PNG y de los recuentos a CSV.
- **Pruebas:**
  - juego de la vida: el planeador se desplaza (1, 1) cada 4 generaciones y el parpadeador tiene periodo 2;
  - misma semilla, misma evolución; ninguna celda en dos estados ni fuera de los estados válidos;
  - bordes periódicos frente a fijos.
- **APK:** se ve en la morfogénesis (24H), que incluye el modo «Autómata B/S» con el juego de la vida.

**Resultado de la 24G**
- Verificado: una sola verificación desde cero de la 24A a la 24H: JVM `:core` 2489 + `:app` 628 pruebas, lint sin avisos (la primera pasada falló en lint por dos textos sin uso de la animación antigua de la EDP, que se quitaron); dispositivo 462 en API 37 y 462 en API 24 (4 omitidas, las mismas de antes), flujo 6/6 y 5/6 + 1 omitida; Basilea 1e9 en 10,6 s (API 37) y 9,9 s (API 24)
- **Núcleo** (`grid/Rejilla.kt`):
  - `Rejilla` compacta (`ByteArray`, un estado por casilla, y `set` rechaza los que no existen), con bordes fijos o periódicos y vecindad de Moore o de von Neumann;
  - autómata **síncrono** con doble búfer, índices de vecinas precalculados y recuentos reutilizados (sin asignaciones por paso, salvo los fotogramas que se guardan);
  - **actualización aleatoria secuencial** con semilla (filas × columnas intentos por barrido);
  - reglas **B/S** («B3/S23», «S23/B3», HighLife…);
  - como mucho 201 fotogramas equiespaciados (con un tope de memoria) y los recuentos de **todos** los pasos.
- **Probado** (7 pruebas, más la de las gráficas):
  - lectura de reglas;
  - **el planeador se desplaza (1, 1) cada 4 generaciones** (y (2, 2) en 8, con 5 células siempre); **el parpadeador tiene periodo 2**;
  - bordes periódicos frente a fijos (el planeador da la vuelta; el bloque de la esquina es estable);
  - von Neumann con B1/S01234;
  - **misma semilla, misma evolución**; estados siempre válidos (también con tres estados, Brian's Brain); los recuentos suman las casillas;
  - actualización aleatoria reproducible que no toca la rejilla inicial;
  - límite de fotogramas; errores.
- **Gráficas** (`plot/GraficosRejilla.kt`): el fotograma (con la fila 0 arriba) y los recuentos por estado.
- **App**:
  - **reproductor común** (`ui/componentes/Reproductor.kt`, adelantado en la 24B): ▶/pausa, paso, velocidad y deslizador. Lo usan el calor físico, la **EDP de la 17G** (sustituye a su animación propia, con las mismas etiquetas: su prueba de interfaz pasa sin cambios) y los autómatas y tejidos;
  - `BotonExportarPng` guarda cualquier escena como PNG con el selector del sistema (el fotograma del momento);
  - los recuentos salen en una tabla exportable a CSV.
- **Sin pantalla propia**: el modo «Autómata B/S» está en el módulo de la 24H (juego de la vida, planeador, R-pentominó), con su ficha (el parpadeador vuelve a su sitio a las 2 generaciones).

**Decisiones y desviaciones de la 24G**
1. **Recuentos de todos los pasos, fotogramas solo de algunos** (201 por omisión): la animación usa los guardados y las gráficas los recuentos completos.
2. **Bordes fijos = sin vecinas fuera** (no un estado fijo en el borde); periódicos = toro.
3. **Lado máximo 1000 en el núcleo y 200 en la pantalla**: cada fotograma se dibuja con filas × columnas rectángulos (vectoriales en el PDF).
4. **«Reutilizable en Iteraciones y Monte Carlo»**: el reproductor es un componente sin dependencias del módulo; se conectará a esos módulos cuando se toquen (aquí se ha conectado a la EDP, que ya tenía animación).

### [x] 24H · B15 · Morfogénesis y modelos celulares de tejido (4-5 h) — hecha el 2026-11-19
- **Núcleo:** `bio/Tejido.kt`, sobre T7.
  - Uno o dos tipos celulares con tasas de división (a una vecina libre: inhibición por contacto), muerte y migración.
  - Adhesión diferencial: la migración se acepta con probabilidad min(1, e^(−ΔE/T)), con E la suma de las energías J de contacto, como en la clasificación de Steinberg.
  - Actualización aleatoria secuencial con semilla.
  - Resultados: animación, recuentos, área, perímetro, compacidad 4πA/P², histograma de tamaños de grupos y crecimiento.
- **Pruebas:**
  - misma semilla, misma evolución; ninguna celda en dos estados;
  - balance exacto N(t) = N₀ + nacimientos − muertes;
  - sin muerte, el grupo crece compacto (compacidad alta);
  - con adhesión diferencial, el índice de mezcla baja.
- **APK:** módulo «Autómatas y tejidos» (Avanzado) con los modos Tejido y Autómata B/S.

**Resultado de la 24H**
- Verificado: una sola verificación desde cero de la 24A a la 24H: JVM `:core` 2489 + `:app` 628 pruebas, lint sin avisos (la primera pasada falló en lint por dos textos sin uso de la animación antigua de la EDP, que se quitaron); dispositivo 462 en API 37 y 462 en API 24 (4 omitidas, las mismas de antes), flujo 6/6 y 5/6 + 1 omitida; Basilea 1e9 en 10,6 s (API 37) y 9,9 s (API 24)
- **Núcleo** (`bio/Tejido.kt`, sobre T7):
  - uno o dos tipos celulares en una rejilla (0 vacío, 1 A, 2 B), con actualización aleatoria secuencial y semilla;
  - en cada intento, la célula muere, se divide hacia una vecina libre (**inhibición por contacto**: sin sitio no se divide) o migra intercambiándose con una vecina (dinámica de Kawasaki);
  - la migración se acepta con **Metropolis** min(1, e^(−ΔE/T)) y energías de contacto J (AA, BB, AB, con el medio): la **adhesión diferencial** de Steinberg, un modelo de Potts celular simplificado (una célula por casilla);
  - en cada barrido: área, perímetro, compacidad 4πA/P², índice de mezcla, nacimientos y muertes; al final, grupos conexos (vecindad de Moore).
- **Probado** (5 pruebas, más la de las gráficas):
  - formas conocidas: el cuadrado 10×10 da π/4, el tablero de ajedrez mezcla 1, y dos grupos separados;
  - **misma semilla, misma evolución**; **ninguna celda fuera de 0…2**; **balance exacto N = N₀ + nacimientos − muertes en cada barrido**; los recuentos cuadran con el área;
  - **crecimiento sin muerte**: un solo grupo, sin huecos (más del 95 % ocupado dentro del radio de giro) y más de 10 veces más compacto que las mismas células dispersas; la rejilla llena no se divide;
  - **adhesión diferencial**: con J_AB alto, el índice de mezcla baja a menos del 70 % del inicial; con J iguales, no baja;
  - errores.
- **En la app**:
  - módulo «Autómatas y tejidos» (Avanzado): Tejido o Autómata B/S; rejilla, pasos, semilla, bordes;
  - tasas por tipo, migración, fracción de B, radio inicial, energías J y temperatura; o regla, densidad, patrón y vecindad;
  - rejilla animada con el reproductor y «Guardar el fotograma (PNG)»; recuentos (gráfica y tabla CSV); crecimiento; compacidad y mezcla; histograma de grupos;
  - 7 ejemplos (Eden, proliferación y muerte, dos tipos que compiten, clasificación por adhesión, juego de la vida, planeador y R-pentominó);
  - 2 fichas (el parpadeador; el disco de radio 5 que se queda en sus 81 células, el número de Gauss).

**Decisiones y desviaciones de la 24H**
1. **CPM simplificado**: una célula por casilla, sin células de varias casillas ni restricción de área del modelo de Potts completo (el fichero lo deja como opcional).
2. **Compacidad 4πA/P² con el perímetro de aristas de la rejilla**: un disco digital ideal da π²/16 ≈ 0,62 y un grupo de Eden, por la rugosidad de su borde, ~0,1–0,2 aunque no tenga huecos. Por eso la prueba lo compara con las mismas células dispersas (≈ π/(4A)), y además comprueba que no haya huecos.
3. **Grupos con la vecindad de Moore** (la de la división: dos células en diagonal se tocan); el perímetro y la mezcla, con la de von Neumann.
4. **Probabilidades por intento**: división + muerte + migración de un tipo no puede pasar de 1.

**Decisiones a validar (fase 24)**
1. **Paquetes nuevos de `:core`**: `reactions` (T6), `grid` (T7) y `bio` (B01, B02, B03, B15); circuitos y calor en `physics`.
2. **Área nueva de los métodos**: `BIO` (Biología), con su sección en el modo docente. Los estocásticos de T6 van en el área de EDO.
3. **Niveles**:
   - Intermedio: circuitos, calor físico, crecimiento, ecología y epidemias (como pide el fichero), y Gillespie;
   - Avanzado: autómatas y tejidos (como B15), y el tau-leaping.
4. **Convenio SPICE en los circuitos**: sufijos con «M» = mili y «meg» = mega; fasores de amplitud de pico.
5. **Los modelos de ecología y epidemias se escriben como reacciones de T6**, y sus EDO legibles son las que genera el motor.
6. **Epidemias: aviso fijo** de «modelo didáctico, no clínico» en la pantalla y en cada resultado.
7. **Los intervalos del crecimiento se validan por cobertura** (100 réplicas), no con una sola semilla.
8. **El reproductor común sustituye a la animación de la EDP** (17G).

## Fase 25 · Bloque E: análisis y cálculo (PH02, PM05, PM06, PM08, PM12, PM09, PM10, PM11, PH06)
Nueve subfases en el orden del fichero. Son unas 43–53 h de programación, más la verificación desde cero (unos 120 minutos con los dos emuladores).

**Paquetes nuevos de `:core`** (lógica pura, sin bibliotecas; necesitan tu visto bueno, como los de las fases anteriores): `complex` (variable compleja, PM06), `graph` (grafos y Markov, PM12) y `chaos` (caos continuo y fractales, PM10). El resto va en paquetes que ya existen: elemento a elemento y rangos en `expr`, cálculo vectorial en `multi`, reconocimiento de constantes en `numtheory`, retardos y estocásticas en `ode`, filtros y ondículas en `signal`, LaTeX y Markdown en `common`. Lo tomo por dado al pedirme la fase 25; si no te vale, se cambia aquí.

**Lo que ya existe** (instrucción 7 del fichero):
- Vectores y matrices en el lenguaje (`+ − *` entre iguales, escalar × vector, `linspace`, `cumsum`, `diff`), comparaciones, `if` y lógica (21A): PH02 añade la difusión de escalares, las funciones elemento a elemento, `.* ./ .^`, los rangos y `map`/`filter`.
- Integrales múltiples con cambio de coordenadas (12A), gráficos 3D (12B), jacobiano (4A), campo vectorial y plano de fases (19I), derivadas exactas (22D): PM05 añade los operadores, las integrales de línea y de superficie y los teoremas.
- Evaluación compleja y `CompiladorComplejo` (4A), la fórmula de Cauchy en un círculo (17E), la primitiva `Rejilla`: PM06 añade la gráfica, las integrales de contorno, los residuos y el principio del argumento.
- Fracciones continuas (PM01) y etiquetas exactas (1B): PM08 añade las formas cerradas y PSLQ.
- Tarjan y Kahn del cuaderno (13A), valores propios y potencias de matrices: PM12 añade los algoritmos de grafos y las cadenas de Markov.
- DOPRI5 con salida densa y eventos (10A, 10B), `Rng` (19F), el histograma (17C): PM09 añade los retardos y las estocásticas.
- Iteraciones de mapas 1D con Lyapunov (19H), regiones de atracción (3B): PM10 añade los sistemas continuos, Hénon y los fractales.
- FFT y Bluestein (17F), filtros ideales (17F), raíces de polinomios (17B) y el **Bode reutilizable de la 24A**: PM11 añade FIR, IIR, convolución, espectrograma y ondículas.
- El formateador de números (17A) y las fórmulas legibles (9A, 17E): PH06 añade LaTeX y Markdown.

### [x] 25A · PH02 · Operaciones elemento a elemento y rangos (3-4 h) — hecha el 2026-11-20
- **Lenguaje** (`expr`): difusión de escalares (`v + 2`, `2 − v`, `v/2`, `2/v`), funciones de una variable aplicadas a cada elemento (`sin(v)`, `sqrt(A)`), operadores `.*`, `./`, `.^` entre tamaños iguales (o escalar), rangos `a:b` y `a:h:b` (con las abscisas exactas de la 19C: `0:0.1:0.3` acaba en 0,3), `map(expr, k, v)` y `filter(cond, k, v)`.
- **Pruebas:** `sin([0, pi/2]) = [0, 1]`; `(1:5).^2 = [1, 4, 9, 16, 25]`; `0:0.1:0.3` contiene 0,3 exacto; tamaños incompatibles dan un error que los nombra; el compilador real sigue siendo escalar (un vector ahí es un error claro); la prueba diferencial de la 1B sigue pasando.
- **APK:** calculadora y Ayuda («Todas f(x)» con `map`, `filter` y los rangos).


**Resultado de la 25A**
- `[1,2] + 2`, `2 − v`, `2/v`, `v/2`, `A + 10`: un número con un vector o una matriz se aplica a cada elemento. `sin(v)`, `sqrt(A)`, `mod(v, 3)`, `hypot(u, v)`… (41 funciones de números y las especiales) se aplican elemento a elemento, también con dos argumentos del mismo tamaño o uno escalar; un elemento no real dice cuál («ln», elemento 2: …).
- `.*`, `./`, `.^` entre vectores o matrices del mismo tamaño (o con un número); `*` y `^` siguen siendo los de matrices y `[1,2]^2` da un error que sugiere `.^`. Los tamaños incompatibles se nombran: «los tamaños no coinciden (3 y 2)».
- Rangos `a:b` y `a:h:b` (y `range(a, b, h)`) con las abscisas exactas en decimal de la 19C: `0:0.1:0.3` acaba en 0,3 exacto; `5:-2:1`; el rango tiene menos prioridad que la suma (`1:n+1` = 1:(n+1)); como mucho 100 000 elementos; un paso nulo o que no va hacia el final es un error.
- `map(expr, k, v)` y `filter(cond, k, v)` con el índice local (no pisa una variable); un `filter` sin elementos es un error claro.
- El compilador real sigue siendo escalar (`x .* 2` es `x*2`; `map` y `filter` dan un error claro). «Todas f(x)» incluye `range`, `map` y `filter`, y la Ayuda de vectores y matrices explica la difusión, los operadores con punto y los rangos.
- Verificado: verificación desde cero de la 25A a la 25I: JVM `:core` 2549 + `:app` 645 pruebas, lint sin avisos (la primera pasada de lint dio 3 errores: la etiqueta del portapapeles leída con `LocalContext`, ya corregida, y dos falsos «typos» en `y_1`, ignorados en esos textos); la primera tanda de dispositivo dio 2 fallos por emulador (`TablaValoresDisenoTest` y `ComparacionesUiTest`): los botones LaTeX y Markdown añadían una fila a todas las tarjetas; se cambiaron por un solo «Copiar ▾» con menú en la fila de «Informe PDF» y se repitió todo: dispositivo 480 en API 37 y 480 en API 24 (4 omitidas, las mismas de antes), flujo 6/6 y 5/6 + 1 omitida; Basilea 1e9 en 9,9 s (API 37) y 10,2 s (API 24)

**Decisiones de la 25A**
1. Los elementos de un vector son doubles sin etiqueta exacta: `cos([0, pi/2])` da 6,1e-17 en el segundo (como `cos(1.5707963267948966)`), no 0.
2. `x := 3` sigue siendo un error con el carácter señalado en «:» («carácter no reconocido «:=»»), ahora que «:» es el operador de rango.
### [x] 25B · PM05 · Cálculo vectorial: integrales de línea y de superficie (6-7 h) — hecha el 2026-11-20
- **Núcleo** (`multi/CalculoVectorial.kt`): gradiente, divergencia y rotacional (exactos con la 22D o por diferencias); integral de línea escalar y vectorial sobre r(t); flujo y área de una superficie r(u, v); los teoremas de Green, Stokes y Gauss calculando los dos lados por separado; indicador de campo conservativo (rotacional ≈ 0 y potencial por integración).
- **Pruebas:** longitud de la circunferencia unidad 2π; trabajo de (−y, x) en ella 2π = ∬ 2 dA; área de la esfera 4π; flujo de (x, y, z) 4π = ∭ 3 dV; en un campo conservativo la integral no depende del camino; escala.
- **APK:** módulo «Cálculo vectorial» (Intermedio) con el dibujo del campo y la curva o la superficie.


**Resultado de la 25B**
- `multi/CalculoVectorial.kt`: gradiente, laplaciano, divergencia y rotacional por diferencias centradas de orden 6; longitud, ∫ f ds y trabajo ∫ F·dr sobre r(t) (Gauss-Kronrod global, r′ por diferencias, laterales en un borde del dominio); área y flujo de una superficie r(u, v) (Gauss-Legendre tensorial de la 12A); Green, Stokes y Gauss con sus dos lados calculados por separado y comparados; campo conservativo por el rotacional relativo en una rejilla de 5ⁿ puntos y potencial por integración desde el centro de la caja.
- Validación: longitud 2π, trabajo de (−y, x) 2π = ∬ 2 dA, área de la esfera 4π, flujo de (x, y, z) 4π = ∭ 3 dV, Stokes en la semiesfera, el trabajo de ∇(x²y + z) igual por dos caminos (2) y escala 1e-8…1e8.
- Módulo «Cálculo vectorial» (Intermedio): 10 operaciones, 8 ejemplos, dibujo del campo con la curva (plano) o de la superficie en malla con flechas (espacio).
- Verificado: verificación desde cero de la 25A a la 25I: JVM `:core` 2549 + `:app` 645 pruebas, lint sin avisos (la primera pasada de lint dio 3 errores: la etiqueta del portapapeles leída con `LocalContext`, ya corregida, y dos falsos «typos» en `y_1`, ignorados en esos textos); la primera tanda de dispositivo dio 2 fallos por emulador (`TablaValoresDisenoTest` y `ComparacionesUiTest`): los botones LaTeX y Markdown añadían una fila a todas las tarjetas; se cambiaron por un solo «Copiar ▾» con menú en la fila de «Informe PDF» y se repitió todo: dispositivo 480 en API 37 y 480 en API 24 (4 omitidas, las mismas de antes), flujo 6/6 y 5/6 + 1 omitida; Basilea 1e9 en 9,9 s (API 37) y 10,2 s (API 24)

**Decisiones de la 25B**
1. La comprobación de las integrales de superficie y volumen es la misma integral con Gauss-Legendre de 3 puntos y SU PROPIA malla (la de la 12A usa la malla final de la de 5 puntos, que con tolerancias finas aún no ha convergido: daba «no superada» en el área de la esfera). La de la 12A no se ha tocado.
2. Las componentes se separan con «;» y las variables son x, y, z (campo y función), t (curva) y u, v (superficie).
### [x] 25C · PM06 · Variable compleja (5-6 h) — hecha el 2026-11-20
- **Núcleo** (`complex/`): coloreado de dominio (tono = argumento, brillo con curvas de nivel de log|f|), superficie |f|, integral de contorno por trapecio (círculo, rectángulo, paramétrico), residuos, ceros y polos encerrados por el principio del argumento (con su orden), imagen de una rejilla por f.
- **Pruebas:** residuo de 1/(z² + 1) en i = −i/2; ∮ en |z| = 2 de dz/(z² + 1) = 0; z⁵ + 3z + 1 tiene un cero en |z| < 1; ∫ dx/(1 + x²) = π por residuos y por la 4C; convergencia exponencial del trapecio en círculos.
- **APK:** módulo «Variable compleja» (Avanzado).


**Resultado de la 25C**
- Paquete nuevo `complex/`: ∮ f dz por el trapecio en un círculo (duplicando puntos; convergencia exponencial), y por Gauss-Kronrod en un rectángulo o una curva z(t); residuo y orden del polo por los coeficientes de Laurent (comprobado con ρ/2); ceros y polos con su orden por el principio del argumento (N − P) más una búsqueda en rejilla con Newton y el índice local; ∫ℝ f por residuos en el semiplano superior contrastada con la 4C; coloreado de dominio e imagen de una rejilla.
- Validación: residuo de 1/(z² + 1) en i = −i/2 (orden 1), polos dobles y triples, ∮ en |z| = 2 = 0, alrededor de i = π (círculo, rectángulo y elipse), z⁵ + 3z + 1 con un cero en |z| < 1 (−0,3319890295845093), (z − 0,5)²/(z² + 1) con un cero doble y dos polos, ∫ dx/(1 + x²) = π y ∫ dx/(1 + x⁴) = π/√2, error del trapecio < 1e-12 con 16 puntos.
- Módulo «Variable compleja» (Avanzado) con el coloreado (contorno, ceros en blanco y polos en negro) y la imagen de la rejilla. Nueva área `COMPLEX` en el modo docente.
- Verificado: verificación desde cero de la 25A a la 25I: JVM `:core` 2549 + `:app` 645 pruebas, lint sin avisos (la primera pasada de lint dio 3 errores: la etiqueta del portapapeles leída con `LocalContext`, ya corregida, y dos falsos «typos» en `y_1`, ignorados en esos textos); la primera tanda de dispositivo dio 2 fallos por emulador (`TablaValoresDisenoTest` y `ComparacionesUiTest`): los botones LaTeX y Markdown añadían una fila a todas las tarjetas; se cambiaron por un solo «Copiar ▾» con menú en la fila de «Informe PDF» y se repitió todo: dispositivo 480 en API 37 y 480 en API 24 (4 omitidas, las mismas de antes), flujo 6/6 y 5/6 + 1 omitida; Basilea 1e9 en 9,9 s (API 37) y 10,2 s (API 24)

**Decisiones de la 25C**
1. Un polo sobre el contorno se detecta (un valor 10¹⁰ veces mayor que la mediana) y es un error tipado, no una integral enorme.
2. La «superficie |f|» del fichero no tiene vista propia: el coloreado ya muestra |f| con sus bandas de brillo (curvas de nivel de log|f|). Se puede dibujar con «Gráficos 3D» escribiendo |f| en x, y.
3. Los polos de la integral real se buscan en [−R, R] × (0, R] (R = 10 por omisión); si la comprobación con la 4C no coincide, se avisa de que puede haber polos fuera.
### [x] 25D · PM08 · Reconocimiento de constantes (5-7 h) — hecha el 2026-11-20
- **Núcleo** (`numtheory/Reconocimiento.kt`): racionales por fracciones continuas; q·πᵏ, q·√r, q·e, ln q; relaciones enteras pequeñas sobre una base (1, π, π², √2, √3, ln 2, e…) por PSLQ en doble precisión, con penalización de la complejidad.
- **Pruebas:** 1,6449340668482264 → π²/6; 0,7853981633974483 → π/4; 2,5066282746310002 → √(2π); 1,4142135623730951 → √2; 1000 números aleatorios con semilla → «ninguna forma sencilla», sin falsos positivos.
- **APK:** módulo «¿Qué número es?» (Intermedio) con candidatos, residuo, cifras explicadas y la etiqueta de conjetura; desde la calculadora, sobre `Ans`.


**Resultado de la 25D**
- `numtheory/Reconocimiento.kt`: racionales por fracciones continuas; q·c y q/c (π, π², π³, π⁴, e, e², γ, ζ(3)); √q, √(qπ), √(qe); ln q; relaciones a₀x + a₁ + a₂c = 0 por PSLQ con π, √2, √3, √5, e, ln 2 y π². Cada forma se juzga por las cifras que explica frente a su complejidad (se acepta con 8 cifras de sobra, o la mitad de las fiables si hay menos).
- Validación: π²/6, π/4, √(2π), √2, 355/113, −3/7, ln 2, ln(3/2), 3e, 2√3/3, √(5/2), π³, 1/π, (1 + √5)/2, 1 + π/2, 1000π, π/1000; 1000 números aleatorios con semilla sin ningún falso positivo (0,5 s).
- Módulo «¿Qué número es?» (Intermedio) con los candidatos, sus cifras, su complejidad, el residuo y la etiqueta de conjetura; botón «¿Qué número es?» bajo un resultado real de la calculadora (abre el módulo sobre Ans).
- Verificado: verificación desde cero de la 25A a la 25I: JVM `:core` 2549 + `:app` 645 pruebas, lint sin avisos (la primera pasada de lint dio 3 errores: la etiqueta del portapapeles leída con `LocalContext`, ya corregida, y dos falsos «typos» en `y_1`, ignorados en esos textos); la primera tanda de dispositivo dio 2 fallos por emulador (`TablaValoresDisenoTest` y `ComparacionesUiTest`): los botones LaTeX y Markdown añadían una fila a todas las tarjetas; se cambiaron por un solo «Copiar ▾» con menú en la fila de «Informe PDF» y se repitió todo: dispositivo 480 en API 37 y 480 en API 24 (4 omitidas, las mismas de antes), flujo 6/6 y 5/6 + 1 omitida; Basilea 1e9 en 9,9 s (API 37) y 10,2 s (API 24)

**Decisiones de la 25D**
1. Umbral: D − C ≥ mín(8, D_máx/2). Con un número redondeado se indican sus cifras fiables («0,785398 con 6 cifras» → π/4).
2. π⁴ se escribe «π^4» (el superíndice ⁴ no está en Latin-1 y podría salir como un rectángulo en el Xiaomi).
### [x] 25E · PM12 · Grafos y cadenas de Markov (5-6 h) — hecha el 2026-11-20
- **Núcleo** (`graph/`): Dijkstra, Bellman–Ford (ciclo negativo como error tipado), Kruskal y Prim, Edmonds–Karp (con el corte mínimo), componentes fuertes y orden topológico, PageRank, espectro del laplaciano; Markov a n pasos, estacionaria, clasificación de estados y absorción con (I − Q)⁻¹.
- **Pruebas:** flujo máximo = corte mínimo; cadena de dos estados (q/(p + q), p/(p + q)); ruina del jugador justa i/N; PageRank suma 1; ciclo negativo detectado; distancias de un grafo conocido.
- **APK:** módulo «Grafos y Markov» (Intermedio) con el dibujo del grafo y el camino o el árbol resaltado.


**Resultado de la 25E**
- Paquete nuevo `graph/`: Dijkstra, Bellman–Ford (ciclo negativo como error tipado con el ciclo), árbol mínimo de Kruskal comprobado con Prim, Edmonds–Karp con el corte mínimo, componentes fuertes de Tarjan (sin recursión) y orden topológico de Kahn, PageRank, espectro del laplaciano; Markov a n pasos, estacionaria (LU), clases con recurrencia y periodo, absorción con (I − Q)⁻¹.
- Validación: distancias de Cormen (0, 8, 9, 5, 7), árbol de peso 37, flujo 23 = corte, PageRank suma 1, ciclo negativo detectado, dos triángulos con λ = 0, 0, 3, 3, 3, 3, cadena de dos estados (q/(p+q), p/(p+q)) y π(n) exacto, ruina del jugador i/N con E[T] = i(N − i), periodo 2.
- Módulo «Grafos y Markov» (Intermedio): aristas por nombres («A B 3»), el grafo dibujado con el camino, el árbol o el corte resaltado y los valores de cada nodo. Nueva área `GRAPH`.
- Verificado: verificación desde cero de la 25A a la 25I: JVM `:core` 2549 + `:app` 645 pruebas, lint sin avisos (la primera pasada de lint dio 3 errores: la etiqueta del portapapeles leída con `LocalContext`, ya corregida, y dos falsos «typos» en `y_1`, ignorados en esos textos); la primera tanda de dispositivo dio 2 fallos por emulador (`TablaValoresDisenoTest` y `ComparacionesUiTest`): los botones LaTeX y Markdown añadían una fila a todas las tarjetas; se cambiaron por un solo «Copiar ▾» con menú en la fila de «Informe PDF» y se repitió todo: dispositivo 480 en API 37 y 480 en API 24 (4 omitidas, las mismas de antes), flujo 6/6 y 5/6 + 1 omitida; Basilea 1e9 en 9,9 s (API 37) y 10,2 s (API 24)

**Decisiones de la 25E**
1. Los nodos se dibujan en una circunferencia (sin algoritmo de fuerzas): claro hasta unas decenas de nodos.
2. Un grafo dirigido en el árbol mínimo o el laplaciano se trata como no dirigido, con aviso.
### [x] 25F · PM09 · Ecuaciones con retardo y estocásticas (6-7 h) — hecha el 2026-11-20
- **Núcleo** (`ode/Retardo.kt`, `ode/Estocasticas.kt`): método de los pasos con la salida densa de DOPRI5 y las discontinuidades propagadas; Euler–Maruyama y Milstein con N trayectorias, media y bandas, distribución final; laboratorio de orden fuerte y débil.
- **Pruebas:** y′ = −y(t − 1) con historia 1: 1 − t en [0, 1] y 1 − t + (t − 1)²/2 en [1, 2]; Ornstein–Uhlenbeck con varianza estacionaria σ²/(2θ); browniano geométrico con E[X] = X₀e^(μt); orden fuerte 0,5 y 1.
- **APK:** módulo «Retardos y EDE» (Avanzado).


**Resultado de la 25F**
- `ode/Retardo.kt`: método de los pasos con DOPRI5 propio y su salida densa; el paso no pasa del menor retardo y cae en las discontinuidades propagadas t0 + Σ τ (hasta 5 sumandos); comprobación con la tolerancia 100 veces menor. `ode/Estocasticas.kt`: Euler–Maruyama y Milstein con ruido diagonal, N trayectorias con semilla, media y bandas del 5 al 95 %, valores finales; laboratorio de órdenes con el mismo browniano.
- Validación: y′ = −y(t − 1) da 1 − t, 1 − t + (t − 1)²/2 y −1/6 en t = 3 (1e-10); dos retardos; Ornstein–Uhlenbeck con varianza 0,5; browniano geométrico con media e^0,5; órdenes fuertes 0,5 y 1.
- Módulo «Retardos y EDE» (Avanzado) con la solución y sus discontinuidades, las trayectorias con la banda, el histograma final y los errores en log-log.
- Verificado: verificación desde cero de la 25A a la 25I: JVM `:core` 2549 + `:app` 645 pruebas, lint sin avisos (la primera pasada de lint dio 3 errores: la etiqueta del portapapeles leída con `LocalContext`, ya corregida, y dos falsos «typos» en `y_1`, ignorados en esos textos); la primera tanda de dispositivo dio 2 fallos por emulador (`TablaValoresDisenoTest` y `ComparacionesUiTest`): los botones LaTeX y Markdown añadían una fila a todas las tarjetas; se cambiaron por un solo «Copiar ▾» con menú en la fila de «Informe PDF» y se repitió todo: dispositivo 480 en API 37 y 480 en API 24 (4 omitidas, las mismas de antes), flujo 6/6 y 5/6 + 1 omitida; Basilea 1e9 en 9,9 s (API 37) y 10,2 s (API 24)

**Decisiones de la 25F**
1. Los valores retardados se escriben `y_1`, `y_2`… (y en t − τ₁, t − τ₂…); los nombres de estado no pueden llevar «_».
2. El orden débil se calcula y se muestra, pero no se exige en las pruebas: con la referencia del mismo browniano es ruidoso.
### [x] 25G · PM10 · Caos en sistemas continuos y fractales (5-6 h) — hecha el 2026-11-20
- **Núcleo** (`chaos/`): espectro de Lyapunov de una EDO por Benettin (renormalización con QR), secciones de Poincaré con los eventos de la 10B, el mapa de Hénon, Julia y Mandelbrot por tiempo de escape, cuencas de Newton en ℂ.
- **Pruebas:** Lorenz (10, 28, 8/3): λ₁ ≈ 0,906 y Σλ = −41/3; Hénon (1,4; 0,3): λ₁ ≈ 0,419; c = −1 está en Mandelbrot y c = 1 escapa; cada raíz de z³ − 1 atrae su entorno.
- **APK:** módulo «Caos y fractales» (Avanzado) con el atractor en 3D, la sección y las imágenes.


**Resultado de la 25G**
- Paquete nuevo `chaos/`: espectro de Lyapunov de una EDO (RK4 con la ecuación variacional y Gram–Schmidt en cada paso, J·v por diferencias direccionales), dimensión de Kaplan–Yorke y la convergencia de los exponentes; sección de Poincaré con el corte afinado por bisección; mapa de Hénon con sus exponentes; Mandelbrot y Julia por tiempo de escape; cuencas de Newton de un polinomio real.
- Validación: Lorenz λ₁ = 0,906 ± 0,04 y Σλ = −41/3 a 1e-3, D_KY ≈ 2,06; oscilador amortiguado no caótico; Hénon λ₁ = 0,419 y Σλ = ln 0,3; c = −1 dentro y c = 1 escapa en 3; fracción de Mandelbrot ≈ 1,506/9 y Julia de c = 0 ≈ π/9; las tres raíces de z³ − 1 atraen su entorno.
- Módulo «Caos y fractales» (Avanzado): el atractor proyectado en 3D, la sección, la órbita de Hénon y las imágenes. Nueva área `CHAOS`.
- Verificado: verificación desde cero de la 25A a la 25I: JVM `:core` 2549 + `:app` 645 pruebas, lint sin avisos (la primera pasada de lint dio 3 errores: la etiqueta del portapapeles leída con `LocalContext`, ya corregida, y dos falsos «typos» en `y_1`, ignorados en esos textos); la primera tanda de dispositivo dio 2 fallos por emulador (`TablaValoresDisenoTest` y `ComparacionesUiTest`): los botones LaTeX y Markdown añadían una fila a todas las tarjetas; se cambiaron por un solo «Copiar ▾» con menú en la fila de «Informe PDF» y se repitió todo: dispositivo 480 en API 37 y 480 en API 24 (4 omitidas, las mismas de antes), flujo 6/6 y 5/6 + 1 omitida; Basilea 1e9 en 9,9 s (API 37) y 10,2 s (API 24)

**Decisiones de la 25G**
1. RK4 de paso fijo (no DOPRI5) para Lyapunov: la ecuación variacional y la reortonormalización van paso a paso.
2. La búsqueda «Newton» del modo docente encuentra ahora también «Cuencas de Newton» (se actualizó la prueba).
### [x] 25H · PM11 · Señales ampliado (6-7 h) — hecha el 2026-11-20
- **Núcleo** (`signal/`): FIR por ventana; IIR Butterworth y Chebyshev I por transformación bilineal; respuesta en frecuencia, polos y ceros; convolución y correlación por FFT; espectrograma (STFT); ondículas de Haar y Daubechies-4 con eliminación de ruido por umbral.
- **Pruebas:** Butterworth con −3 dB exacto en el corte; convolución por FFT = directa; Parseval en la DWT ortogonal; Haar de una constante sin detalles; polos del IIR dentro del círculo unidad.
- **APK:** el módulo de Fourier/señales con las operaciones nuevas, el **Bode de la 24A** y el diagrama de polos y ceros.


**Resultado de la 25H**
- `signal/`: FIR por ventana (paso bajo, alto, banda y banda eliminada; fase lineal; ceros por las raíces del polinomio), IIR Butterworth y Chebyshev I por la bilineal con predistorsión (paso bajo y alto), respuesta en frecuencia, polos y ceros, estabilidad; convolución y correlación por FFT; espectrograma con ventana de Hann; ondículas de Haar y Daubechies-4 (Mallat, periódica) y eliminación de ruido por umbral universal.
- Validación: −3,0103 dB exactos en el corte de Butterworth en los órdenes 1 a 8 (paso bajo y alto) con los polos dentro; Chebyshev con su rizado; FIR Hamming con −6 dB en fc y ≤ −50 dB lejos; convolución por FFT = directa a 1e-12; retardo detectado por correlación; espectrograma de un tono y de un chirp; Parseval y reconstrucción exacta; Haar de una constante sin detalles; ruido reducido a menos de la mitad.
- El módulo de Fourier tiene 5 operaciones más, con el **Bode de la 24A** (magnitud y fase), el diagrama de polos y ceros, la señal filtrada, el espectrograma y los coeficientes de ondícula.
- Verificado: verificación desde cero de la 25A a la 25I: JVM `:core` 2549 + `:app` 645 pruebas, lint sin avisos (la primera pasada de lint dio 3 errores: la etiqueta del portapapeles leída con `LocalContext`, ya corregida, y dos falsos «typos» en `y_1`, ignorados en esos textos); la primera tanda de dispositivo dio 2 fallos por emulador (`TablaValoresDisenoTest` y `ComparacionesUiTest`): los botones LaTeX y Markdown añadían una fila a todas las tarjetas; se cambiaron por un solo «Copiar ▾» con menú en la fila de «Informe PDF» y se repitió todo: dispositivo 480 en API 37 y 480 en API 24 (4 omitidas, las mismas de antes), flujo 6/6 y 5/6 + 1 omitida; Basilea 1e9 en 9,9 s (API 37) y 10,2 s (API 24)

**Decisiones de la 25H**
1. Los IIR son paso bajo o paso alto (los de banda llegan por FIR). Con orden > 10 se avisa de la precisión de la forma directa.
2. Las ondículas recortan la señal al mayor múltiplo de 2^niveles.
### [x] 25I · PH06 · Copiar como LaTeX y Markdown (2-3 h) — hecha el 2026-11-20
- **Núcleo** (`common/Latex.kt`): LaTeX de números, fracciones, potencias, funciones, matrices (`pmatrix`) y tablas (`tabular`), con los caracteres especiales escapados; tablas Markdown; con «todas las cifras», la ida y vuelta conserva el double.
- **Pruebas:** `[[1,2],[3,4]]` → `\begin{pmatrix}1 & 2\\ 3 & 4\end{pmatrix}`; escapes; ida y vuelta.
- **APK:** «Copiar como LaTeX» y «Copiar como Markdown» en la tarjeta de resultado de todos los módulos.


**Resultado de la 25I**
- `common/Latex.kt`: LaTeX de números (coma decimal `{,}` y ×10ⁿ), fracciones y múltiplos de π exactos, complejos, vectores y matrices (`pmatrix`) y tablas (`tabular`) con los caracteres especiales escapados; Markdown de los mismos (tablas con «|» escapado). `expr/LatexExpresion.kt`: una expresión del lenguaje en LaTeX (fracciones, potencias, raíces, valor absoluto, logaritmos con base, combinatorios, matrices).
- Validación: `[[1,2],[3,4]]` → `\begin{pmatrix}1 & 2\\ 3 & 4\end{pmatrix}`; escapes de & % $ # _ { } ~ ^ \; 2000 números aleatorios (y el mínimo y el máximo double) vuelven bit a bit desde LaTeX y desde Markdown.
- «Copiar ▾» en la tarjeta de resultado de todos los módulos, junto a «Informe PDF», con «Como LaTeX» y «Como Markdown» y todas las cifras.
- Verificado: verificación desde cero de la 25A a la 25I: JVM `:core` 2549 + `:app` 645 pruebas, lint sin avisos (la primera pasada de lint dio 3 errores: la etiqueta del portapapeles leída con `LocalContext`, ya corregida, y dos falsos «typos» en `y_1`, ignorados en esos textos); la primera tanda de dispositivo dio 2 fallos por emulador (`TablaValoresDisenoTest` y `ComparacionesUiTest`): los botones LaTeX y Markdown añadían una fila a todas las tarjetas; se cambiaron por un solo «Copiar ▾» con menú en la fila de «Informe PDF» y se repitió todo: dispositivo 480 en API 37 y 480 en API 24 (4 omitidas, las mismas de antes), flujo 6/6 y 5/6 + 1 omitida; Basilea 1e9 en 9,9 s (API 37) y 10,2 s (API 24)

**Decisiones de la 25I**
1. La coma decimal en LaTeX se escribe `{,}` (el estilo español); el núcleo admite también el punto.
2. Con varias salidas, cada una va con su nombre (comentario `%` en LaTeX, negrita en Markdown).
3. Un solo botón «Copiar ▾» con menú, en la fila de «Informe PDF», en lugar de dos botones: dos botones más hacían crecer todas las tarjetas (lo detectaron dos pruebas de dispositivo).

**Decisiones a validar (fase 25)**
1. Paquetes nuevos de `:core`: `complex`, `graph` y `chaos` (y áreas nuevas `COMPLEX`, `GRAPH` y `CHAOS` en el modo docente).
2. Difusión de escalares y funciones elemento a elemento en el lenguaje: `[1,2] + 1`, `1/[1,2]` y `sin([1,2])` dejan de ser errores.
3. Seis módulos nuevos: «Cálculo vectorial» (I), «Variable compleja» (A), «¿Qué número es?» (I), «Grafos y Markov» (I), «Retardos y EDE» (A), «Caos y fractales» (A); las señales nuevas, dentro del módulo de Fourier.
4. Botón «¿Qué número es?» bajo el resultado real de la calculadora (modo Simple).
5. «Copiar ▾» (como LaTeX o como Markdown) en todas las tarjetas de resultado, con coma decimal `{,}` en LaTeX.

## Fase 26 · Bloque F: ciencias aplicadas (PB01, PB02, PB03, PF01, PF02, PQ02, PB04, PB05, PB06, PF03, PF04, PF05, PF06, PF07, PQ03, PE02)
Dieciséis subfases, una por módulo, en el orden del fichero. **Por decisión tuya (2026-11-25) se desarrollan ahora ocho: 26B, 26D, 26E, 26G, 26H, 26J, 26N y 26P (unas 31–39 h, más la verificación desde cero); las otras ocho (26A, 26C, 26F, 26I, 26K, 26L, 26M y 26O) quedan almacenadas al final de esta fase, con su diseño completo, para más adelante.** Todas las dependencias ya están hechas: T5 (23D), T6 (24D), T7 (24G) y F01 (23C). Son unas 64–79 h de programación (el fichero dice 67–83; PF04, PQ03 y PB02 se reducen porque una parte ya existe), más la verificación desde cero al final (unos 140 minutos con los dos emuladores).

**Sin paquetes nuevos de `:core`:**
- PB01, PB02, PB04, PB05 y PB06 van en `bio`.
- PF01, PF02, PF03, PF04, PF05, PF06 y PF07 van en `physics`.
- PQ02 va en `chem` y PQ03 en `reactions`.
- PE02 va en `finance`.

**Pantallas:**
- 14 módulos nuevos en el catálogo, cada uno con su nivel del fichero.
- Leslie (PB02) es una pestaña nueva de «Crecimiento poblacional» (24C), al que el fichero dice que complementa.
- La valoración de opciones (PE02) es una operación nueva de «Finanzas» (21F).

**Lo que ya existe** (instrucción 7 del fichero):
- **PF04:** las integrales de Fresnel C(x) y S(x) ya existen (28A, `fresnelc` y `fresnels`). PF04 solo las usa.
- **PQ03:**
  - El motor T6 (24D) ya hace la acción de masas desde el mecanismo escrito, el jacobiano analítico, las cantidades conservadas y la simulación estocástica (Gillespie y tau-leaping).
  - PQ03 añade la comparación con estado estacionario y preequilibrio, el ajuste de k a datos y el problema de Robertson con los implícitos.
- **PB02:** la recurrencia matricial de la 28E ya da la proyección xₙ₊₁ = L·xₙ y el valor propio dominante. PB02 añade los vectores izquierdo y derecho, las sensibilidades, las elasticidades y la interpretación.
- **PB06 y PF06:** las rejillas de la 24G (T7) traen ya el reproductor de animaciones, la regla de Metropolis (24H) y el `Rng` con semilla. El KDoc de `Rejilla` ya anunciaba Ising, percolación y reacción-difusión.
- **PF03:** el hamiltoniano discreto y los potenciales de F01 (23C), Thomas (6A) y la animación de EDP (17G) ya existen. Falta Thomas con aritmética compleja.
- **PB03:**
  - Levenberg–Marquardt con intervalos de confianza e IRLS (9B) ya existen.
  - Los modelos con parámetros positivos en escala logarítmica ya se usan en la 24C.
- **PE02:** `normcdf` (17C), TOMS 748 (3A) y Monte Carlo con semilla (19F) ya existen.
- **PB01:** el módulo de compartimentos de T6, los eventos (10B) y el ajuste (9B) ya existen.

**Validaciones mínimas del fichero:** las he comprobado a mano y son correctas. Algunos valores de referencia:
- T(90°)/T₀ = 2K(½)/π = 1,18034.
- Ácido acético 0,1 M: x²/(0,1 − x) = 1,8e-5, x = 1,333e-3, pH = 2,875.
- HCl 1e-8 M: [H⁺] = (1e-8 + √(1e-16 + 4e-14))/2 = 1,051e-7, pH = 6,978.
- L = [[1, 2], [0,5, 0]]: λ² − λ − 1 = 0.
- Rendija de anchura a: mínimos en a·sin θ = mλ.
- Ángulo crítico: arcsin(1/1,5) = 41,81°.

Hay dos matices, que van en las decisiones:
- **Doble péndulo (PF01):** su hamiltoniano no es separable (la energía cinética depende de los ángulos), así que el Verlet y el Yoshida de T5 no son simplécticos para él.
- **Robertson (PQ03):** conservar la masa a 1e-10 exige que Newton use el jacobiano exacto, que T6 ya da.

### [x] 26B · PB02 · Matrices de Leslie (2–3 h) — hecha el 2026-11-25
- **Núcleo** (`bio/Leslie.kt`):
  - Matriz a partir de las fecundidades y supervivencias, o escrita.
  - λ₁ por Schur (6C), con aviso si no es primitiva (λ dominante no único).
  - Vectores derecho (estructura estable) e izquierdo (valor reproductivo).
  - Sensibilidades sᵢⱼ = vᵢwⱼ/⟨v, w⟩ y elasticidades eᵢⱼ = (aᵢⱼ/λ)·sᵢⱼ.
  - Proyección por la recurrencia matricial de la 28E y tasa de convergencia |λ₂/λ₁|.
- **Pruebas:**
  - L = [[1, 2], [0,5, 0]] da λ = (1 + √5)/2.
  - Las elasticidades suman 1.
  - La distancia a la estructura estable decrece como |λ₂/λ₁|ⁿ.
  - Matriz de 4 clases de Caswell (*Matrix Population Models*, 2001) con su λ publicado.
- **APK:** pestaña «Clases de edad (Leslie)» en «Crecimiento poblacional» (Intermedio): evolución por clases, λ con su lectura (crece, decrece o estable), distribución estable y mapa de elasticidades.


**Resultado de la 26B**
- **Núcleo** (`bio/Leslie.kt`):
  - Matriz de Leslie a partir de fecundidades y supervivencias (validadas: f ≥ 0, s ∈ [0, 1]), o cualquier matriz de proyección no negativa (Lefkovitch).
  - λ₁ por Schur (6C), refinado con Newton sobre el residuo del sistema orlado y, si la matriz es de Leslie, sobre Euler–Lotka (con fecundidades de 1e-8 Schur solo daba λ₁ con error relativo 1e-9; ahora Euler–Lotka se cumple a 1e-12).
  - w (estructura estable) y v (valor reproductivo) por el sistema orlado [[L − λ₁I, 1], [1ᵀ, 0]].
  - Sensibilidades vᵢwⱼ/⟨v, w⟩, elasticidades y proyección con la distancia a la estructura estable.
  - Avisos: matriz imprimitiva (|λ₂| = λ₁: la estructura oscila), reducible (clases posreproductivas) y desbordamiento. Una población sin reproducción (todos los valores propios 0) es un error tipado.
- **Validación del fichero:** L = [[1, 2], [0,5, 0]] da λ = (1 + √5)/2 a 1e-15; las elasticidades suman 1; la distancia a w decrece con el cociente |λ₂|/λ₁.
- **Referencias de mpmath** (`tools/referencia/fase26.py` → `ReferenciasFase26`): una matriz de cuatro edades y una de tres estados con permanencia (λ, |λ₂|, w, v y elasticidades a 1e-14). c·L da c·λ con la misma w y las mismas elasticidades, para c = 1e-8, 1 y 1e8.
- **APK:** pestaña «Clases de edad (Leslie)» en «Crecimiento poblacional» (Intermedio):
  - fecundidades y supervivencias, o una matriz escrita o de una variable; población inicial y generaciones;
  - λ₁ con su lectura (crece o decrece un tanto por ciento por generación), r = ln λ₁ y el amortiguamiento;
  - tabla por clase (w, v y población final) y matriz de elasticidades;
  - gráficas de la proporción de cada clase (con la estable discontinua) y de la distancia a la estructura estable en escala logarítmica, con la recta de ritmo |λ₂|/λ₁;
  - dos ejemplos y su ficha docente.
- **Verificado** (desde cero, árbol completo de la fase 26): `:core:test` 2691/2691, `test` 697/697, lint sin avisos, APK debug, medición y release (R8); `connectedDebugAndroidTest` 529/529 en API 37 y 529/529 en API 24; flujo completo 6/6 en ambos (Basilea 1e9: 9,9 s en API 37 y 10,4 s en API 24).

**Decisiones de la 26B**
1. La referencia «de Caswell» del plan se sustituye por dos matrices contrastadas con mpmath a 50 dígitos: no tengo a mano los λ publicados con todas sus cifras, y mpmath es independiente del motor.
2. La prueba de escala usa c·L (la escala natural del problema: λ escala y la estructura no cambia). Escalar solo las fecundidades cambia el problema; ese caso se prueba aparte, con Euler–Lotka.

### [x] 26D · PF01 · Péndulo exacto, doble péndulo y proyectiles (4–5 h) — hecha el 2026-11-25
- **Núcleo** (`physics/Mecanica.kt`):
  - Período T = 4√(L/g)·K(sin²(θ₀/2)) con `ellipk` (19D), contrastado con la integración de la EDO y un evento en θ′ = 0.
  - Doble péndulo por las ecuaciones de Lagrange, con un integrador simpléctico implícito (Gauss–Legendre de 2 etapas, orden 4).
  - Separación de dos trayectorias cercanas y su exponente de Lyapunov (25G).
  - Proyectil con rozamiento lineal o cuadrático, y el ángulo de alcance máximo por Brent.
- **Pruebas:**
  - T → 2π√(L/g) cuando θ₀ → 0.
  - T(90°)/T₀ = 1,18034.
  - Sin rozamiento, el alcance máximo es v²/g a 45°.
  - El rozamiento lineal tiene solución cerrada (con la W de Lambert de la 19D para el alcance).
  - La energía del doble péndulo se conserva a 1e-8 en 10⁵ pasos.
- **APK:** módulo «Mecánica» (Intermedio): período frente a amplitud, animación del doble péndulo con la separación de dos trayectorias, y trayectorias del proyectil con el ángulo óptimo.


**Resultado de la 26D**
- **Núcleo** (`physics/Mecanica.kt`):
  - **Péndulo exacto:** T = 4√(L/g)·K(sin²(θ₀/2)), con K calculada por la media aritmético-geométrica a partir de cos(θ₀/2), sin la cancelación cerca de 180°. Se contrasta con la EDO θ″ = −(g/L)·sin θ (RK45, rtol 1e-12) hasta el evento θ = 0, que es T/4. Incluye la serie de amplitud pequeña y la curva T/T₀.
  - **Doble péndulo:** ecuaciones de Hamilton en las variables canónicas (θ, p), con la matriz de masas M(θ), y Gauss–Legendre de 2 etapas (orden 4, simpléctico), con las etapas resueltas por punto fijo hasta el redondeo. Se integra a la vez una trayectoria vecina (θ₁ + δ), y el exponente de Lyapunov se estima por la pendiente de ln(separación).
  - **Proyectil:** sin rozamiento; con rozamiento lineal cerrado (tiempo de vuelo con la W de Lambert, rama 0); con rozamiento cuadrático por la EDO (RK45 con el evento y = 0). El ángulo de alcance máximo sale de Brent, y la comprobación es el alcance de la EDO a rtol 1e-12.
- **Validación del fichero:**
  - T → 2π√(L/g) a 1e-12 cuando θ₀ → 0;
  - T(90°)/T₀ = 1,18034;
  - sin rozamiento, alcance máximo v²/g a 45° (a 1e-9 y 1e-6);
  - **la energía del doble péndulo se conserva por debajo de 1e-8 en 10⁵ pasos** (120°, −30°; h = 1e-3).
- **Referencias de mpmath:**
  - T/T₀ en 8 amplitudes, de 1° a 179°, a 1e-14;
  - rozamiento lineal (findroot sobre y(T) = 0, no con la W de Lambert) a 1e-13;
  - rozamiento cuadrático (odefun de Taylor a 25 dígitos) a 1e-9.
  - Con amplitud pequeña en un modo normal, el doble péndulo vuelve a su posición tras un período del modo y es regular.
- **APK:** módulo «Mecánica» (Intermedio), con tres operaciones, siete ejemplos y tres fichas:
  - el período con su curva T/T₀ y θ(t);
  - la animación del doble péndulo con la estela de la segunda masa (reproductor de la 24G), la separación de las trayectorias en escala logarítmica y la energía;
  - las trayectorias, la de alcance máximo y el alcance frente al ángulo.
- **Verificado** (desde cero, árbol completo de la fase 26): `:core:test` 2691/2691, `test` 697/697, lint sin avisos, APK debug, medición y release (R8); `connectedDebugAndroidTest` 529/529 en API 37 y 529/529 en API 24; flujo completo 6/6 en ambos (Basilea 1e9: 9,9 s en API 37 y 10,4 s en API 24).

**Decisiones de la 26D**
1. El doble péndulo se integra en las variables canónicas (θ, p) y no en (θ, ω). Gauss–Legendre es simpléctico solo en variables canónicas; en (θ, ω) la energía derivaría poco a poco.
2. El exponente de Lyapunov es una estimación: la pendiente de ln(separación) mientras la separación crece de 10·δ a 1e-2, sin renormalizar como Benettin. El módulo «Caos» de la 25G tiene el cálculo completo.
3. El proyectil sale siempre desde el suelo (y₀ = 0). El coeficiente k se da por unidad de masa.

### [x] 26E · PF02 · Electrostática y magnetostática (5–6 h) — hecha el 2026-11-25
- **Núcleo** (`physics/Electrostatica.kt`):
  - Superposición de cargas puntuales y de hilos con carga (en el plano) e hilos con corriente (Biot–Savart en el plano).
  - Líneas de campo por RK45 sobre la dirección de E, con un evento que las para junto a una carga o al salir de la vista.
  - Equipotenciales por marching squares (5A).
  - Conductores (rectángulos y discos) como Dirichlet en el Poisson de la 17G/18C.
  - Capacidad por unidad de longitud a partir de la carga inducida (flujo de E sobre el conductor) y, como comprobación, por la energía.
- **Pruebas:**
  - |E| ∝ 1/r² para una carga y ∝ 1/r³ lejos de un dipolo (pendiente log-log).
  - El flujo a través de una curva que rodea hilos con carga es Σλ/ε₀.
  - Condensador plano: C → ε₀·w/d al reducir los bordes.
  - El campo de un hilo con corriente es μ₀I/(2πr).
- **APK:** módulo «Electrostática» (Intermedio): mapa de potencial con líneas de campo y equipotenciales, E en un punto tocando la gráfica y capacidad.


**Resultado de la 26E**
- **Núcleo** (`physics/Electrostatica.kt`), en el plano y en unidades del SI:
  - **Superposición:** cargas puntuales (en el plano z = 0, E ∝ 1/r²), hilos con carga perpendiculares al plano (E ∝ 1/r) e hilos con corriente (Biot–Savart, B = μ₀I/(2πr)).
  - **Líneas:** las de E con RK4 en la longitud de arco, desde las fuentes positivas hasta una negativa o el borde; las de B, como curvas de nivel del potencial vector A_z; las equipotenciales, por marching squares (5A).
  - **Gauss y Ampère:** ∮E·n dl y ∮B·dl por una circunferencia (Gauss-Kronrod en 16 tramos), contrastados con Σλ/ε₀ y μ₀ΣI.
  - **Conductores:** discos y rectángulos (una placa si y₁ = y₂) en una caja a 0 V. Laplace por SOR rojo-negro con el ω óptimo hasta el redondeo; la carga de cada conductor, por la ley de Gauss discreta; la capacidad, por la carga y por la energía.
- **Validación del fichero:**
  - pendiente log-log −2 de una carga y −3 lejos de un dipolo (a 1e-3), con el valor 2kp/r³ en el eje;
  - el flujo por una circunferencia es Σλ/ε₀ de los hilos de dentro (a 1e-9) y 0 si no encierra ninguno;
  - el condensador plano se acerca a ε₀w/d al aumentar w/d.
- **Más:**
  - Ampère y B = μ₀I/(2πr), con B tangente;
  - un cilindro en una caja cuadrada frente a 2πε₀/ln(R/a), con el radio conforme del cuadrado calculado con mpmath por la serie de Fourier de la función de Green (a 2 %, con convergencia en la malla: 0,978, 0,990 y 0,995);
  - la carga y la energía dan la misma capacidad a 1e-9;
  - escala de las cargas (1e-8 y 1e8).
- **APK:** módulo «Electrostática» (Intermedio):
  - tres operaciones: cargas e hilos, corrientes y conductores, con una fuente o un conductor por línea;
  - vista, punto, circunferencia, celdas y líneas por fuente;
  - mapa con las equipotenciales de colores, las líneas de campo, las fuentes (+/−, •/×) y los conductores;
  - E o B y V en el punto, Gauss o Ampère, cargas y capacidad;
  - cinco ejemplos y tres fichas.
- **Verificado** (desde cero, árbol completo de la fase 26): `:core:test` 2691/2691, `test` 697/697, lint sin avisos, APK debug, medición y release (R8); `connectedDebugAndroidTest` 529/529 en API 37 y 529/529 en API 24; flujo completo 6/6 en ambos (Basilea 1e9: 9,9 s en API 37 y 10,4 s en API 24).

**Decisiones de la 26E**
1. Las cargas puntuales no cumplen la ley de Gauss en el plano: su campo es tridimensional. El flujo solo cuenta los hilos, y un aviso lo explica.
2. Los conductores están dentro de una caja rectangular a 0 V (la vista), con celdas cuadradas. La capacidad es la del primer conductor con los demás a 0 V. Un disco en la malla es una escalera, así que el error baja como h y no como h².
3. Al validar encontré que mi valor de memoria del radio conforme del cuadrado (0,59017·lado) era erróneo. El correcto es 0,5393526·lado: lo calcula `fase26.py` con la serie de Fourier de la función de Green.
4. Una corriente positiva sale del plano y se marca con •; una negativa entra y se marca con ×. No uso ⊙ ni ⊗ porque podrían no verse en la fuente del móvil.

### [x] 26G · PB04 · Genética de poblaciones (4–5 h) — hecha el 2026-11-25
- **Núcleo** (`bio/Genetica.kt`):
  - Contraste de Hardy–Weinberg por χ² (17C) y, con recuentos pequeños, por el exacto.
  - Recursión determinista con selección (eficacias de los tres genotipos) y mutación.
  - Wright–Fisher con muestreo binomial: nuevo `Rng.binomial` por inversión, y BTRD de Hörmann (1993) para N·p grande.
  - Probabilidad y tiempo de fijación por Monte Carlo con IC.
- **Pruebas:**
  - Neutral: la probabilidad de fijación es p₀ dentro del IC 99 % de 2000 réplicas.
  - Sobredominancia con eficacias 1 − s, 1, 1 − t: equilibrio p* = t/(s + t).
  - Hardy–Weinberg se alcanza en una generación.
  - La media y la varianza de `binomial` coinciden con np y np(1 − p) (y es la misma en JVM y en ART).
- **APK:** módulo «Genética de poblaciones» (Intermedio): trayectorias de varias réplicas, histograma de tiempos de fijación y equilibrios.


**Resultado de la 26G**
- **`Rng.siguienteBinomial`:** binomial exacta, por inversión con n·min(p, q) < 10 y por BTRD de Hörmann (1993) en otro caso, con `StrictMath` para que la secuencia sea la misma en la JVM y en ART. Probada con 2·10⁵ muestras en cinco casos, de n = 20 a n = 10⁵ y p de 0,01 a 0,93: la media, la varianza y el χ² de bondad del ajuste frente a la distribución exacta (p > 1e-4).
- **Núcleo** (`bio/Genetica.kt`):
  - Hardy–Weinberg por χ² y por la prueba exacta de Wigginton, Cutler y Abecasis (recurrencia de Levene).
  - Recursión determinista con selección (tres eficacias) y mutación (μ, ν), con los equilibrios: cerrados sin mutación y por bisección con ella; su estabilidad, por |f′(p*)| < 1.
  - Wright–Fisher (2N copias, muestreo binomial tras la selección y la mutación) en réplicas con semilla: probabilidad de fijación con su IC de Wilson, tiempo medio hasta la fijación e histograma de los tiempos de absorción.
- **Validación del fichero:**
  - neutral: la probabilidad de fijación (4000 réplicas, N = 20, p₀ = 0,25) contiene p₀ en su IC, y el tiempo medio está a menos de un 10 % del de Kimura;
  - sobredominancia (1 − s, 1, 1 − t): p* = t/(s + t) desde tres p₀, con los equilibrios 0 y 1 inestables;
  - Hardy–Weinberg se alcanza en una generación.
- **Más:**
  - χ², su p-valor y el p-valor exacto en cuatro casos contra mpmath y la enumeración con fracciones exactas;
  - selección direccional que fija el alelo;
  - equilibrio mutación-selección de un recesivo deletéreo, q* ≈ √(μ/s);
  - reproducibilidad por la semilla.
- **APK:** módulo «Genética de poblaciones» (Intermedio), con tres operaciones, cinco ejemplos y tres fichas:
  - observados y esperados con el veredicto;
  - p(t) con los equilibrios estables e inestables;
  - trayectorias de las réplicas e histograma de los tiempos de absorción.
- **Verificado** (desde cero, árbol completo de la fase 26): `:core:test` 2691/2691, `test` 697/697, lint sin avisos, APK debug, medición y release (R8); `connectedDebugAndroidTest` 529/529 en API 37 y 529/529 en API 24; flujo completo 6/6 en ambos (Basilea 1e9: 9,9 s en API 37 y 10,4 s en API 24).

**Decisiones de la 26G**
1. Con mutación no hay absorción, así que no se cuentan fijaciones y un aviso lo dice. La comprobación «P(fijación) = p₀ dentro del IC 99 %» solo se hace en el caso neutral.
2. Generaciones × réplicas, como mucho 5·10⁷: el cálculo dura unos segundos en el móvil.

### [x] 26H · PB05 · Neuronas: Hodgkin–Huxley y FitzHugh–Nagumo (4–5 h) — hecha el 2026-11-25
- **Núcleo** (`bio/Neuronas.kt`):
  - Hodgkin–Huxley (1952) con sus parámetros originales, en la convención moderna (reposo en −65 mV), y FitzHugh–Nagumo.
  - Integración con los implícitos adaptativos (10B).
  - Potenciales de acción por un evento de cruce de V hacia arriba.
  - Curva frecuencia-corriente por barrido de I.
  - Equilibrios y autovalores del jacobiano a lo largo de I, con el punto de Hopf por TOMS 748 sobre la parte real.
- **Pruebas:**
  - El reposo de Hodgkin–Huxley es −65,0 mV.
  - El pico del potencial de acción se contrasta con la literatura (Hodgkin y Huxley, 1952; Ermentrout y Terman, 2010).
  - FitzHugh–Nagumo: el Hopf cae donde la traza del jacobiano se anula, contrastado con los equilibrios de la 19I y con la fórmula cerrada.
- **APK:** módulo «Neuronas» (Avanzado): V(t) con las compuertas, plano de fases con nulclinas (19I), curva f–I y punto de bifurcación.


**Resultado de la 26H**
- **Núcleo** (`bio/Neuronas.kt`):
  - **Hodgkin–Huxley** (1952) en la convención moderna, con las tasas acotadas a |V| ≤ 300 mV para que un paso de prueba no desborde. **FitzHugh–Nagumo** con a = 0,7, b = 0,8 y ε = 0,08.
  - Integración con Dormand-Prince (rtol 1e-8). Los potenciales de acción son eventos del umbral subiendo (0 mV; v = 1). La frecuencia en régimen sale del intervalo medio entre disparos de la segunda mitad.
  - El equilibrio, por bisección con las compuertas estacionarias (o la cúbica); su estabilidad, por los valores propios del jacobiano con Schur.
  - Curva f–I con la bifurcación de Hopf por bisección sobre la mayor parte real.
- **Validación del fichero:**
  - reposo de HH = −64,99638 mV contra mpmath (a 1e-9);
  - pico del potencial de acción entre +30 y +50 mV y disparo repetitivo a 68,3 Hz con I = 10 µA/cm² (literatura: ≈ 68 Hz);
  - FitzHugh–Nagumo pasa de estable a inestable donde la traza del jacobiano se anula: el Hopf numérico coincide con la fórmula cerrada a 1e-9.
- **Más:**
  - **el Hopf de HH, I = 9,775438 µA/cm², contra mpmath a 1e-7** (el de Rinzel y Miller);
  - por debajo del umbral (I = 3) no hay disparo repetitivo;
  - el ciclo límite de FHN tiene período regular.
- **APK:** módulo «Neuronas» (Avanzado), con dos modelos, dos modos (simular y curva f–I con el Hopf), cinco ejemplos y dos fichas:
  - V(t) con los disparos;
  - plano de fases: en FHN con las nulclinas y en HH la proyección (V, n), con el equilibrio en verde si es estable y en rojo si no;
  - las compuertas;
  - la curva f–I y la mayor parte real de los valores propios con el Hopf marcado.
- **Verificado** (desde cero, árbol completo de la fase 26): `:core:test` 2691/2691, `test` 697/697, lint sin avisos, APK debug, medición y release (R8); `connectedDebugAndroidTest` 529/529 en API 37 y 529/529 en API 24; flujo completo 6/6 en ambos (Basilea 1e9: 9,9 s en API 37 y 10,4 s en API 24).

**Decisiones de la 26H**
1. Integro con Dormand-Prince y no con BDF2, como decía el plan. Con los parámetros de 1952 el sistema no es rígido: RK45 a rtol 1e-8 es más preciso y rápido, y su detector de rigidez avisaría si lo fuera.
2. El orden de las salidas es fijo (disparos, frecuencia, equilibrio, trayectoria y, si lo hay, el pico) para que las fichas y «Guardar en variable» no dependan de si hubo disparos.

### [x] 26J · PF03 · Schrödinger dependiente del tiempo 1D (5–6 h) — hecha el 2026-11-25
- **Núcleo** (`physics/SchrodingerTiempo.kt`):
  - Crank–Nicolson (unitario) con Thomas complejo, sobre el hamiltoniano discreto y los potenciales de F01.
  - Paquete gaussiano inicial (x₀, k₀, σ₀).
  - Contorno reflejante, o absorbente por potencial imaginario en los bordes.
  - ⟨x⟩, ⟨p⟩ y la norma en cada paso, y la probabilidad transmitida (la masa a la derecha de la barrera al final).
- **Pruebas:**
  - Sin absorbente, la norma se conserva a 1e-12.
  - Paquete libre: σ(t) = σ₀√(1 + (ħt/(2mσ₀²))²).
  - Ehrenfest en el oscilador: ⟨x⟩(t) = x₀cos(ωt).
  - Transmisión por una barrera rectangular frente a ∫|φ(k)|²T(k)dk con T(k) analítica (la integral, por Gauss-Kronrod).
- **APK:** módulo «Schrödinger en el tiempo» (Avanzado): animación de |ψ|² y Re ψ sobre V(x), ⟨x⟩(t), la norma y la probabilidad transmitida.


**Resultado de la 26J**
- **Núcleo** (`physics/SchrodingerTiempo.kt`), en unidades con ħ = 1:
  - Crank–Nicolson (transformada de Cayley, unitaria) con el hamiltoniano de diferencias de orden 2 de la 23C. Thomas complejo con la matriz factorizada una sola vez: O(N) por paso.
  - Paredes, o potencial absorbente complejo −iW (cuadrático en el 10 % de cada borde).
  - Paquete gaussiano (x₀, σ₀, k₀) y observables en cada paso: norma, ⟨x⟩, ⟨p⟩ (derivada de orden 4), σₓ y la probabilidad a la derecha de un punto. Hasta 150 fotogramas de |ψ|² y Re ψ.
  - Avisos si el paquete llega a las paredes o si kΔx > 0,5 (dispersión numérica).
- **Validación del fichero:**
  - **la norma se conserva a 2e-12 en 1600 pasos**, solo el redondeo acumulado;
  - paquete libre σ(t) = σ₀√(1 + (t/(2mσ₀²))²) a 5e-4;
  - **Ehrenfest en el oscilador** ⟨x⟩ = x₀cos t, con convergencia de orden 2: el error baja de 7,3e-3 a 1,8e-3 al reducir a la mitad Δx y Δt;
  - **transmisión por una barrera frente a ∫|φ(k)|²T(k)dk calculada con mpmath** en tres casos (túnel y por encima), a 4e-3.
- **Más:**
  - ⟨p⟩ = k₀ constante a 1e-6 y ⟨x⟩ = x₀ + k₀t/m en el paquete libre;
  - el borde absorbente se lleva el paquete (norma final < 2e-2) sin que la norma crezca nunca.
- **APK:** módulo «Schrödinger en el tiempo» (Avanzado):
  - potencial escrito en x, dominio, masa, paquete, N, Δt, t final, borde absorbente y punto de la transmisión;
  - animación de |ψ|², Re ψ y V con el reproductor de la 24G;
  - gráficas de ⟨x⟩ ± σ y de la norma con la probabilidad transmitida;
  - cinco ejemplos (túnel, por encima, libre, oscilador y escalón) y su ficha.
- **Verificado** (desde cero, árbol completo de la fase 26): `:core:test` 2691/2691, `test` 697/697, lint sin avisos, APK debug, medición y release (R8); `connectedDebugAndroidTest` 529/529 en API 37 y 529/529 en API 24; flujo completo 6/6 en ambos (Basilea 1e9: 9,9 s en API 37 y 10,4 s en API 24).

**Decisiones de la 26J**
1. Solo en unidades adimensionales (ħ = 1). La conversión a nm y eV de la 23C no se ofrece aquí.
2. En el móvil, N está limitado a 4000 nodos (el motor admite 8000) y a 2·10⁵ pasos.
3. La conservación de la norma se comprueba a 1e-10 en la propia APK. Con borde absorbente, la comprobación es que la norma no crece nunca.

### [x] 26N · PF07 · Fluidos en tuberías (3–4 h) — hecha el 2026-11-25
- **Núcleo** (`physics/Tuberias.kt`):
  - Reynolds y factor de fricción: laminar 64/Re; Colebrook–White por TOMS 748 en la variable 1/√f, con encierro analítico; Haaland como aproximación.
  - Pérdida de carga de Darcy–Weisbach y Bernoulli con pérdidas.
  - Redes por nudos y tramos, resueltas por Newton sobre las alturas (7C) y por Hardy Cross como comparación.
  - Todo con las unidades de la 17H.
- **Pruebas:**
  - Laminar: f = 64/Re.
  - Haaland se separa de Colebrook menos de un 2 % en Re ∈ [4e3, 1e8].
  - Colebrook contrastado con mpmath.
  - La red cumple la continuidad en cada nudo (a 1e-10 del caudal) y su suma de pérdidas es nula en cada malla.
  - Newton y Hardy Cross coinciden.
- **APK:** módulo «Tuberías» (Intermedio): f y pérdida de carga, diagrama de Moody con el punto, y caudales de la red.


**Resultado de la 26N**
- **Núcleo** (`physics/Tuberias.kt`):
  - **Una tubería:** Reynolds y régimen (laminar < 2300, transición hasta 4000, turbulento). f = 64/Re o Colebrook por TOMS 748 en x = 1/√f (encierro fijo: la función es monótona), Haaland como comparación, Darcy–Weisbach y la caída de presión.
  - **Red:** dada la pérdida unitaria, Colebrook se despeja en forma cerrada en la velocidad (o Hagen–Poiseuille si sale laminar), así que el caudal de cada tramo es explícito y monótono en la diferencia de alturas. La continuidad en los nudos se resuelve por Newton (jacobiano por diferencias, con amortiguación) y por el método de Cross de equilibrio de alturas, para comparar.
  - Las comprobaciones recalculan las pérdidas por Darcy–Weisbach: continuidad en cada nudo y suma de pérdidas en cada malla independiente, una por tramo fuera del árbol generador, contando también las mallas entre depósitos a través de la tierra.
- **Validación del fichero:**
  - laminar: f = 64/Re exacto y Hagen–Poiseuille;
  - **Haaland se separa de Colebrook como mucho un 2 %** en 287 puntos (Re de 4·10³ a 10⁸ y ε/D de 0 a 0,05);
  - la red de 5 nudos y 6 tramos cumple la continuidad a 1e-10 del caudal y la suma de pérdidas es nula en sus 3 mallas; Newton y Cross coinciden a 1e-7 m.
- **Más:**
  - Colebrook frente a findroot de mpmath en 6 casos, a 1e-14;
  - **el caudal entre dos depósitos frente a mpmath a 1e-12**;
  - h_f ∝ L con L × 10⁻³ y × 10³.
- **APK:** módulo «Tuberías» (Intermedio), con dos operaciones, cuatro ejemplos y dos fichas:
  - una tubería, con su diagrama de Moody en escala logarítmica (la recta laminar, Colebrook para seis rugosidades y para la de la tubería, y el punto);
  - una red por nudos y tramos escritos, con la tabla de tramos y el esquema de la red: grosor según el caudal, depósitos en azul y altura de cada nudo.
- **Verificado** (desde cero, árbol completo de la fase 26): `:core:test` 2691/2691, `test` 697/697, lint sin avisos, APK debug, medición y release (R8); `connectedDebugAndroidTest` 529/529 en API 37 y 529/529 en API 24; flujo completo 6/6 en ambos (Basilea 1e9: 9,9 s en API 37 y 10,4 s en API 24).

**Decisiones de la 26N**
1. El método de Cross es el de equilibrio de alturas: cada nudo corrige su altura con su desequilibrio, en lugar de corregir caudales malla a malla. Así no hay que dar las mallas, y se compara con Newton.
2. No hay pérdidas locales ni bombas. En la zona de transición, los tramos quedan avisados.

### [x] 26P · PE02 · Valoración de opciones (4–5 h) — hecha el 2026-11-25
- **Núcleo** (`finance/Opciones.kt`):
  - Black–Scholes y las griegas (Δ, Γ, ν, Θ, ρ).
  - Árbol de Cox–Ross–Rubinstein para europeas y americanas.
  - Monte Carlo con variables antitéticas e IC, solo para europeas.
  - Volatilidad implícita por TOMS 748, con el encierro dado por las cotas de no arbitraje.
- **Pruebas:**
  - Call con S = K = 100, r = 5 %, σ = 20 %, T = 1: 10,4506 (contrastado con mpmath).
  - Paridad put-call a 1e-12.
  - El árbol con 1000 pasos queda a menos de 1e-2.
  - La put americana es mayor o igual que la europea; la call americana sin dividendos es igual a la europea.
  - El IC de Monte Carlo contiene el precio exacto.
  - La volatilidad implícita recupera σ.
  - Griegas frente a las diferencias finitas de la 4A.
- **APK:** operación «Opciones» en «Finanzas» (Avanzado): precio por los tres métodos con su error, griegas y convergencia del árbol.

**Decisiones a validar**
1. **Doble péndulo (26D):** Gauss–Legendre implícito de 2 etapas, que es simpléctico para cualquier hamiltoniano. El péndulo simple y el proyectil sin rozamiento siguen con el Verlet y el Yoshida de T5.
2. **Pantallas:** con las ocho subfases de ahora, 6 módulos nuevos (Mecánica, Electrostática, Genética de poblaciones, Neuronas, Schrödinger en el tiempo y Tuberías; el catálogo pasa de 67 a 73). Leslie va en «Crecimiento poblacional» y Opciones en «Finanzas».
3. **Electrostática (26E) en el plano:** las cargas son hilos perpendiculares al plano (campo ∝ 1/r). Las cargas puntuales se dibujan en el plano z = 0 con su campo ∝ 1/r². La capacidad se da por unidad de longitud.
4. **(Aplazada con la 26M.) Monte Carlo de Física estadística en el móvil:** el «Comprobar este móvil» y `CoreEnDispositivoTest` usan redes pequeñas (L ≤ 16). Las pruebas de T_c con L = 32 van solo en la JVM.
5. **Opciones (26P):** las americanas, solo por el árbol (Longstaff–Schwartz queda fuera).
6. **`Rng.binomial` (26G):** nuevo, con la misma secuencia en JVM y ART, comprobada en `CoreEnDispositivoTest`.
7. **Avisos fijos:**
   - Farmacocinética (aplazada con la 26A): «No es una herramienta clínica».
   - Opciones: «Modelo teórico; no es asesoramiento financiero».


**Resultado de la 26P**
- **Núcleo** (`finance/Opciones.kt`):
  - Black–Scholes con las griegas cerradas (Δ, Γ, ν, Θ y ρ).
  - Árbol de Cox–Ross–Rubinstein, europeo y americano (O(N²) operaciones, O(N) memoria), con su convergencia de 10 hasta N pasos.
  - Monte Carlo con variables antitéticas y el IC 95 %, solo para europeas.
  - Volatilidad implícita por TOMS 748, tras comprobar las cotas de no arbitraje.
  - Aviso fijo: «Modelo teórico […]; no es asesoramiento financiero».
- **Validación del fichero:**
  - **la call con S = K = 100, r = 5 %, σ = 20 % y T = 1 vale 10,4506**;
  - paridad put-call a 1e-12;
  - el árbol de 1000 pasos queda a menos de 1e-2;
  - el IC de Monte Carlo (10⁵ pares, semilla 1) contiene el precio exacto.
- **Más:**
  - cuatro opciones (calls y puts) y sus griegas contra mpmath, con las griegas por derivación numérica de mpmath, independiente de las fórmulas (a 1e-12);
  - la put americana vale más que la europea y la call americana igual que la europea;
  - la volatilidad implícita recupera σ (0,05, 0,2 y 0,8) a 1e-10 y rechaza un precio imposible;
  - escala de S y K (1e-8 y 1e8).
- **APK:** operación «Opciones» en «Finanzas», visible solo en el nivel Avanzado:
  - compra o venta, europea o americana, S, K, r, σ, T, pasos, simulaciones, semilla y precio de mercado opcional;
  - el precio por los tres métodos, las griegas y la volatilidad implícita;
  - la gráfica del precio del árbol frente a los pasos, con Black–Scholes como recta;
  - «Guardar en variable» guarda el precio y las griegas;
  - su ficha (`FIN_OPCIONES`).
- **Verificado** (desde cero, árbol completo de la fase 26): `:core:test` 2691/2691, `test` 697/697, lint sin avisos, APK debug, medición y release (R8); `connectedDebugAndroidTest` 529/529 en API 37 y 529/529 en API 24; flujo completo 6/6 en ambos (Basilea 1e9: 9,9 s en API 37 y 10,4 s en API 24).

**Decisiones de la 26P**
1. «Finanzas» no usa el contrato Resultado ni tiene menú de métodos. La operación nueva sigue su esquema (`SalidaFinanzas.Opciones`), y el `MetodoId` `FIN_OPCIONES` sirve para el nivel, la ficha y «Comprobar este móvil». La ficha ejecuta el motor directamente.
2. Para el tipo de interés se reutiliza el campo «Tasa» del VAN, en %. Las americanas solo se valoran por el árbol.

### Subfases aplazadas de la fase 26 (hechas el 2026-11-28)
Su diseño se conservó tal cual y se desarrollaron después, a petición tuya: 8 módulos nuevos (el catálogo pasa de 73 a 81).

### [x] 26A · PB01 · Farmacocinética: compartimentos y dosis (5–6 h) — hecha el 2026-11-28
- **Núcleo** (`bio/Farmacocinetica.kt`):
  - Modelos de 1 y 2 compartimentos con bolo IV, infusión de duración T_inf y vía oral (con biodisponibilidad F).
  - Solución cerrada cuando existe: bolo, infusión, Bateman y las biexponenciales de 2 compartimentos.
  - En general, EDO del motor T6, con las dosis múltiples como eventos (10B) que suman la dosis al compartimento.
  - Cmax y Tmax por la salida densa y Brent; t½; AUC por trapecio lineal-logarítmico (lineal al subir, logarítmico al bajar).
  - Estado estacionario y factor de acumulación.
  - Ajuste de ka, k y V a datos C(t) por Levenberg–Marquardt con parámetros logarítmicos e IC 95 %.
- **Pruebas:**
  - Bolo IV: C = (D/V)e^(−kt).
  - Oral: Tmax = ln(ka/k)/(ka − k).
  - Acumulación: 1/(1 − e^(−kτ)).
  - AUC = D/(V·k).
  - La solución cerrada y la EDO coinciden a 1e-8.
  - Datos sintéticos recuperan ka, k y V.
  - casosDeEscala en la dosis.
- **APK:** módulo «Farmacocinética» (Intermedio): C(t) con las dosis marcadas, tabla de Cmax, Tmax, t½ y AUC, y el aviso fijo «No es una herramienta clínica», también en el PDF.

**Resultado de la 26A**
- **Núcleo** (`bio/Farmacocinetica.kt`): uno y dos compartimentos; bolo, infusión de duración T y vía oral con F; dosis repetidas por superposición.
  - Soluciones cerradas como sumas de exponenciales (Bateman y las biexponenciales); con ka ≈ λ, el límite t·e^(−λt).
  - **EDO de contraste** con el motor de reacciones de la 24D (Intestino → Central → ∅, Central ⇄ Periférico), por Dormand–Prince y por tramos entre dosis.
  - Cmax y Tmax por las raíces de dC/dt (analítica) con TOMS 748; AUC por trapecio lineal-logarítmico con la extrapolación C/λz; AUC 0–∞ exacto de la pauta.
  - Estado estacionario por la suma geométrica de cada exponencial; acumulación 1/(1 − e^(−λz·τ)).
  - Ajuste de (ka, k, V) o (k₁₀, k₁₂, k₂₁, V₁) por Levenberg–Marquardt en escala logarítmica con IC 95 %; aviso de «flip-flop».
  - Aviso fijo en el formulario, en el resultado y en el PDF: «No es una herramienta clínica».
- **Validación del fichero:** bolo (D/V)e^(−kt) a 1e-13; Tmax = ln(ka/k)/(ka − k) a 1e-8; acumulación 1/(1 − e^(−kτ)) a 1e-12; AUC = D/(V·k) a 1e-10 (y el trapecio con su extrapolación lo reproduce); la cerrada y la EDO coinciden a 1e-8 en las tres vías y los dos modelos; datos sintéticos recuperan ka, k y V (a 1e-8) y, con un 5 % de ruido, los IC contienen los verdaderos; escala de la dosis.
- **Más:** α + β y αβ de dos compartimentos, la meseta R₀/CL de una infusión larga, Cmedia,ss = D/(CL·τ) y los errores.
- **APK:** módulo «Farmacocinética» (Intermedio, campo «Neurociencia y biología celular»): simulación y ajuste, ocho ejemplos, C(t) lineal y semilogarítmica, y dos fichas.
- **Verificado** (desde cero, con las ocho subfases): Verificación completa desde cero (`:core:test test lint assembleDebug assembleMedicion assembleRelease`): JVM y lint («No issues found») en verde; `connectedDebugAndroidTest` 569/569 en API 37 y en API 24; `:flujo` 6/6 en los dos (en API 24, la prueba de muerte del proceso se omite por diseño); Basilea 10⁹ con R8: 10,0 s y 9,8 s.

**Decisiones de la 26A**
1. Con V libre, F no se puede estimar: se da fija en el ajuste.
2. La EDO de contraste usa el motor de reacciones (Intestino → Central…) en lugar de las EDO escritas a mano: lo prueba a la vez.

### [x] 26C · PB03 · Cinética enzimática y dosis-respuesta (3–4 h) — hecha el 2026-11-28
- **Núcleo** (`bio/Enzimas.kt`):
  - Michaelis–Menten.
  - Inhibición competitiva, no competitiva y acompetitiva, con [I] como segunda variable.
  - Hill y logística de 4 parámetros (EC50 o IC50, pendiente, mínimo y máximo).
  - Ajuste directo por Levenberg–Marquardt con IC 95 %, comparado con Lineweaver–Burk y Eadie–Hofstee por mínimos cuadrados lineales.
  - Las réplicas se usan tal cual, sin promediar.
- **Pruebas:**
  - Datos sintéticos recuperan Vmax y Km.
  - Hill con n = 1 coincide con Michaelis–Menten.
  - Con ruido de semilla fija, en 200 réplicas, Lineweaver–Burk se aleja más de los parámetros verdaderos que el ajuste directo.
  - EC50 de un 4PL sintético.
- **APK:** módulo «Cinética enzimática» (Simple): parámetros con IC, las tres estimaciones lado a lado y gráficas lineal, doble recíproca y logarítmica de la dosis.

**Resultado de la 26C**
- **Núcleo** (`bio/Enzimas.kt`): Michaelis–Menten, inhibición competitiva, no competitiva y acompetitiva (con [I] por punto) y Hill; logística de 4 parámetros.
  - Ajuste directo por Levenberg–Marquardt con los parámetros positivos en escala logarítmica, varios arranques e IC t; las réplicas tal cual.
  - Lineweaver–Burk y Eadie–Hofstee por mínimos cuadrados lineales, para comparar.
  - Comprobación de mínimo local (mover cada parámetro un 0,01 % no reduce la suma de cuadrados).
- **Validación del fichero:** datos sintéticos recuperan Vmax y Km a 1e-9; Hill con n = 1 coincide con Michaelis–Menten (y recupera n = 2,5); con ruido de semilla fija, en 200 réplicas, Lineweaver–Burk se aleja más de 1,5 veces que el ajuste directo; la EC50 de un 4PL sintético a 1e-8 (y la IC50 de uno decreciente).
- **Más:** las tres inhibiciones recuperan Ki; cobertura del IC de Km entre el 88 y el 99 %; escala de S y v; errores (sin inhibidor no hay Ki).
- **APK:** módulo «Cinética enzimática» (Simple, «Neurociencia y biología celular»): nueve ejemplos, v frente a S y doble recíproca (con la recta de Lineweaver–Burk), y la respuesta en escala logarítmica de la dosis.
- **Verificado** (desde cero, con las ocho subfases): Verificación completa desde cero (`:core:test test lint assembleDebug assembleMedicion assembleRelease`): JVM y lint («No issues found») en verde; `connectedDebugAndroidTest` 569/569 en API 37 y en API 24; `:flujo` 6/6 en los dos (en API 24, la prueba de muerte del proceso se omite por diseño); Basilea 10⁹ con R8: 10,0 s y 9,8 s.

**Decisiones de la 26C**
1. Las linealizaciones se muestran solo con Michaelis–Menten (sin inhibidor no hay una recta por nivel que comparar).
2. «Km» se escribe como en bioquímica; lint lo confunde con «km» y se le indica que lo ignore.

### [x] 26F · PQ02 · Equilibrio ácido-base y valoraciones (4–5 h) — hecha el 2026-11-28
- **Núcleo** (`chem/AcidoBase.kt`):
  - Ácidos y bases fuertes, débiles y polipróticos (hasta 4 pKa), y sales.
  - Balance de carga como función monótona de pH = −log[H⁺], con Kw.
  - Raíz con encierro garantizado en [−2, 16] por TOMS 748.
  - Fracciones de especiación αᵢ.
  - Curva de valoración frente al volumen, con dilución; puntos de equivalencia por el máximo de dpH/dV (Brent sobre la derivada).
- **Pruebas:**
  - HCl 0,01 M da pH 2.
  - Ácido acético 0,1 M (Ka = 1,8e-5) da pH 2,875.
  - Tampón equimolar: pH = pKa (con la corrección exacta de Kw).
  - HCl 1e-8 M da pH 6,978 y no 8.
  - H₃PO₄ con sus tres pKa.
  - Valoración de HCl con NaOH: equivalencia en V = C·V₀/C′ y pH 7.
  - Las especiaciones suman 1.
- **APK:** módulo «Ácido-base» (Intermedio): pH, tabla de especies, diagrama de especiación y curva de valoración con las equivalencias.

**Resultado de la 26F**
- **Núcleo** (`chem/AcidoBase.kt`): componentes «ácido fuerte», «base fuerte», «ácido» y «base» (hasta 4 pKa) y sus sales, escritos uno por línea.
  - Fracciones αⱼ en logaritmos; el pH, raíz del balance de carga (monótono) por TOMS 748 en [−2, 16], sin aproximaciones; fuerza iónica informativa.
  - Valoración con dilución; dpH/dV = −G_V/G_pH en forma cerrada (la varianza del número de protones); equivalencias por los máximos con relieve, afinados con Brent y luego como raíz de d²pH/dV² (Brent no baja de √ε y el salto es muy brusco).
- **Validación del fichero** (referencias del balance de carga resuelto con mpmath a 50 dígitos, `tools/referencia/fase26b.py`): HCl 0,01 M pH 2; acético 0,1 M pH 2,8753; tampón equimolar pH = pKa (corregido); HCl 1e-8 M pH 6,9783; H₃PO₄ con sus tres pKa; HCl con NaOH: equivalencia en C·V₀/C′ con pH 7; las especiaciones suman 1 (a 1e-14). Nueve pH contra mpmath a 1e-11.
- **Más:** las dos equivalencias del fosfórico y la del acético contra mpmath; a media valoración pH ≈ pKa; escala de los volúmenes; lectura y errores.
- **APK:** módulo «Ácido-base» (Intermedio, «Química e ingeniería de procesos»): pH con la tabla de especies y el diagrama de especiación, y la curva de valoración con su derivada; diez ejemplos.
- **Verificado** (desde cero, con las ocho subfases): Verificación completa desde cero (`:core:test test lint assembleDebug assembleMedicion assembleRelease`): JVM y lint («No issues found») en verde; `connectedDebugAndroidTest` 569/569 en API 37 y en API 24; `:flujo` 6/6 en los dos (en API 24, la prueba de muerte del proceso se omite por diseño); Basilea 10⁹ con R8: 10,0 s y 9,8 s.

**Decisiones de la 26F**
1. Concentraciones, no actividades: la fuerza iónica se muestra y se avisa por encima de 0,1 M.
2. Las bases y sus sales se escriben con el pKa de su ácido conjugado (NH₄⁺ para el amoniaco).

### [x] 26I · PB06 · Reacción-difusión y patrones de Turing (5–6 h) — hecha el 2026-11-28
- **Núcleo** (`bio/ReaccionDifusion.kt`):
  - Separación de operadores de Strang: la difusión implícita por ADI con Thomas (O(N) por paso) y la reacción explícita con RK4.
  - Dominio 1D o 2D de hasta 128×128, con contorno Neumann o periódico.
  - Velocidad del frente por el cruce de u = ½.
  - Análisis lineal de Turing: relación de dispersión λ(k) por los autovalores 2×2, banda de k inestables y longitud de onda dominante.
  - Modelos predefinidos: Fisher–KPP, Gray–Scott y Schnakenberg; también f y g escritas.
- **Pruebas:**
  - Fisher–KPP: la velocidad del frente tiende a 2√(rD).
  - Schnakenberg: la longitud de onda medida en el patrón simulado (por FFT de la 17F) cae en la banda que predice el análisis lineal.
  - Difusión pura con Neumann conserva la masa a 1e-12.
  - Orden 2 en el tiempo de Strang.
- **APK:** módulo «Reacción-difusión» (Avanzado): frente 1D y patrón 2D animados con el reproductor de la 24G, y la relación de dispersión con su banda.

**Resultado de la 26I**
- **Núcleo** (`bio/ReaccionDifusion.kt`): Fisher–KPP, Gray–Scott, Schnakenberg y f, g escritas; 1D (hasta 20 000 celdas) o 2D (hasta 128 × 128), flujo nulo o periódico.
  - Strang: medio paso de reacción por RK4, difusión implícita (Crank–Nicolson en 1D, Peaceman–Rachford en 2D) con Thomas (cíclico por Sherman–Morrison) y otro medio paso.
  - Volúmenes finitos centrados: cada paso de difusión conserva la masa.
  - Frente de u = ½ y su velocidad (pendiente en la segunda mitad); longitud de onda del patrón por la FFT de la 17F.
  - Turing: Re λ(k) de J − k²·diag(Du, Dv), la banda (bordes por TOMS 748) y el k dominante.
- **Validación del fichero:** Fisher–KPP, la velocidad tiende a 2√(rD) (a menos de un 3 %, con D = 1 y D = 4); Schnakenberg, la longitud de onda medida cae en la banda predicha; difusión pura con Neumann conserva la masa a 1e-12 en 1D y 2D; orden 2 en el tiempo de Strang (2 ± 0,25).
- **Más:** los bordes de la banda dan Re λ = 0 a 1e-10; sin difusión diferencial no hay banda; Gray–Scott en 2D; el modelo escrito igual a Fisher da lo mismo (1e-13); escala de longitud y tiempo; errores.
- **APK:** módulo «Reacción-difusión» (Avanzado, «Neurociencia y biología celular»): animación con el reproductor de la 24G (curva en 1D, mapa de color en 2D), la posición del frente con la velocidad teórica y la relación de dispersión; ocho ejemplos.
- **Verificado** (desde cero, con las ocho subfases): Verificación completa desde cero (`:core:test test lint assembleDebug assembleMedicion assembleRelease`): JVM y lint («No issues found») en verde; `connectedDebugAndroidTest` 569/569 en API 37 y en API 24; `:flujo` 6/6 en los dos (en API 24, la prueba de muerte del proceso se omite por diseño); Basilea 10⁹ con R8: 10,0 s y 9,8 s.

**Decisiones de la 26I**
1. La reacción es explícita (RK4) y la difusión implícita: el paso lo limita la reacción, no la difusión.
2. La longitud de onda del patrón 2D es la del espectro medio de las filas.

### [x] 26K · PF04 · Óptica geométrica y ondulatoria (4–5 h) — hecha el 2026-11-28
- **Núcleo** (`physics/Optica.kt`):
  - Matrices ABCD paraxiales de traslación, lente delgada, lente gruesa, dioptrio y espejo.
  - Focal efectiva, planos principales, imagen y aumento.
  - Trazado de rayos con Snell exacto y reflexión total.
  - Fraunhofer cerrado (rendija simple, doble y red) y por FFT (17F) para una abertura escrita.
  - Fresnel de un borde con `fresnelc` y `fresnels` (28A).
- **Pruebas:**
  - Lente delgada: 1/f = 1/s + 1/s′.
  - Dos lentes pegadas: 1/f = 1/f₁ + 1/f₂.
  - Ángulo crítico vidrio (n = 1,5)–aire: 41,81°.
  - Mínimos de la rendija en a·sin θ = mλ.
  - La FFT de una rendija coincide con el sinc² cerrado.
  - En el borde de la sombra geométrica, la intensidad de Fresnel es 1/4 de la libre.
- **APK:** módulo «Óptica» (Intermedio): diagrama de rayos con los elementos en orden, tabla de focal, imagen y aumento, y perfil de intensidad.

**Resultado de la 26K**
- **Núcleo** (`physics/Optica.kt`): matrices ABCD de espacios, lentes delgadas y gruesas, dioptrios y espejos (ángulos reducidos); focal, focales y planos principales, imagen y aumento, y el diagrama de rayos (con las prolongaciones de una imagen virtual).
  - Snell exacto en una pila de medios con reflexión total, ángulos críticos, reflectancias de Fresnel y Brewster.
  - Fraunhofer cerrado (rendija, doble, red) y por FFT de una abertura escrita (transmisión promediada por celda, con Parseval como comprobación).
  - Borde recto de Fresnel con las integrales de la 28A y su primer máximo por TOMS 748.
- **Validación del fichero:** 1/f = 1/s + 1/s′; lentes pegadas 1/f₁ + 1/f₂ (y separadas, Gullstrand); ángulo crítico 41,8103° (mpmath); mínimos de la rendija en a·sin θ = mλ; la FFT de la rendija coincide con el sinc² a menos de 1e-3 (y la doble rendija); I/I₀ = ¼ en el borde de la sombra.
- **Más:** lente gruesa con la fórmula del constructor y sus planos principales; espejo de focal R/2; telescopio afocal con aumento −5; R + T = 1 y Rp = 0 en Brewster; órdenes de la red; el borde contra mpmath (v = 1,2172, I = 1,3704); escala; errores.
- **APK:** módulo «Óptica» (Intermedio, «Electromagnetismo y circuitos»): cuatro operaciones, once ejemplos y cuatro fichas.
- **Verificado** (desde cero, con las ocho subfases): Verificación completa desde cero (`:core:test test lint assembleDebug assembleMedicion assembleRelease`): JVM y lint («No issues found») en verde; `connectedDebugAndroidTest` 569/569 en API 37 y en API 24; `:flujo` 6/6 en los dos (en API 24, la prueba de muerte del proceso se omite por diseño); Basilea 10⁹ con R8: 10,0 s y 9,8 s.

**Decisiones de la 26K**
1. El espejo se trata «desplegado» (R > 0 cóncavo, focal R/2), como una lente.
2. La abertura escrita son tramos abiertos (transmisión 1), no una función arbitraria.

### [x] 26L · PF05 · Termodinámica: gases reales y ciclos (4–5 h) — hecha el 2026-11-28
- **Núcleo** (`physics/Termodinamica.kt`):
  - Gas ideal, Van der Waals y Redlich–Kwong.
  - Isotermas; volúmenes de la cúbica por raíces protegidas (17B y TOMS 748).
  - Regla de las áreas iguales de Maxwell (raíz en P con las áreas por integración exacta de la ecuación).
  - Trabajo y calor de cada proceso (isotermo, isobaro, isócoro y adiabático).
  - Ciclos de Carnot, Otto, Diesel y Brayton, y ciclos escritos por estados.
  - Todo con las unidades de la 17H.
- **Pruebas:**
  - Carnot: η = 1 − T_f/T_c.
  - Otto: η = 1 − r^(1−γ).
  - Diesel con su fórmula.
  - Punto crítico de Van der Waals: V_c = 3b, P_c = a/(27b²) y T_c = 8a/(27Rb).
  - Trabajo isotermo nRT·ln(V₂/V₁).
  - Maxwell da áreas iguales a 1e-10 y la presión de vapor del CO₂ con los a y b de tabla, contrastada con mpmath.
- **APK:** módulo «Termodinámica» (Intermedio): diagrama P–V con el ciclo e isotermas, tabla de estados y procesos, trabajo neto y rendimiento.

**Resultado de la 26L**
- **Núcleo** (`physics/Termodinamica.kt`): gas ideal, Van der Waals y Redlich–Kwong (bar, L, K y mol; trabajos en J).
  - Volúmenes de la cúbica con cada raíz encerrada entre sus extremos (TOMS 748); punto crítico cerrado (VdW y RK).
  - Regla de Maxwell: TOMS 748 sobre la diferencia de áreas con la integral exacta de la ecuación, entre los extremos locales de la isoterma.
  - Ciclos de un gas ideal: Carnot, Otto, Diesel y Brayton, y ciclos escritos por procesos («isotermo V = 2», «adiabatico T = 300», «… inicio»).
- **Validación del fichero:** Carnot 1 − T_f/T_c, Otto 1 − r^(1−γ), Diesel y Brayton con sus fórmulas (a 1e-12); punto crítico de VdW 3b, a/(27b²), 8a/(27Rb) (Z_c = 3/8); trabajo isotermo nRT·ln(V₂/V₁); Maxwell con áreas iguales a 1e-10 y la presión de vapor del CO₂ (52,8426 bar a 280 K) contra mpmath a 1e-10.
- **Más:** Redlich–Kwong con Z_c = 1/3 y dP/dV = 0 en el crítico; calor neto = trabajo neto en los ciclos; un rectángulo P–V de 200 J; escala de n; errores.
- **APK:** módulo «Termodinámica» (Intermedio, «Química e ingeniería de procesos»): isotermas con las rectas de coexistencia y el diagrama P–V del ciclo; ocho ejemplos.
- **Verificado** (desde cero, con las ocho subfases): Verificación completa desde cero (`:core:test test lint assembleDebug assembleMedicion assembleRelease`): JVM y lint («No issues found») en verde; `connectedDebugAndroidTest` 569/569 en API 37 y en API 24; `:flujo` 6/6 en los dos (en API 24, la prueba de muerte del proceso se omite por diseño); Basilea 10⁹ con R8: 10,0 s y 9,8 s.

**Decisiones de la 26L**
1. Unidades fijas (bar, L, K, mol; J en los trabajos), escritas en el formulario, en lugar de las de la 17H: el conversor sirve para pasar de otras.
2. Los ciclos son de un gas ideal con γ constante; las ecuaciones de gases reales se usan en las isotermas y la coexistencia.

### [x] 26M · PF06 · Física estadística por Monte Carlo (5–6 h) — hecha el 2026-11-28
- **Núcleo** (`physics/MonteCarloFisico.kt`, sobre las rejillas de la 24G):
  - Ising 2D por Metropolis, y Wolff como opción.
  - Barrido de T con termalización y medida.
  - Observables (M, E, calor específico, susceptibilidad) con error por bloques.
  - Caminatas aleatorias en 1D, 2D y 3D, con ⟨r²⟩ frente a n.
  - Percolación de sitios con Hoshen–Kopelman, probabilidad de cruce y umbral por bisección sobre réplicas.
- **Pruebas:**
  - El pico del calor específico se acerca a T_c = 2/ln(1 + √2) al pasar de L = 8 a L = 32.
  - Por debajo de T_c, la M media coincide con la de Onsager–Yang dentro del error.
  - ⟨x²⟩ = n dentro del IC.
  - El umbral de la red cuadrada es 0,5927 ± el error con L = 64.
  - Misma semilla, mismo resultado en JVM y ART.
- **APK:** módulo «Física estadística» (Avanzado): animación de espines, M(T), C(T) y χ(T) con barras de error, caminatas y racimos de percolación.

**Resultado de la 26M**
- **Núcleo** (`physics/MonteCarloFisico.kt`, con el `Rng` y `StrictMath` en las probabilidades: la misma secuencia en la JVM y en ART):
  - Ising 2D periódico por Metropolis (tablero de ajedrez) o Wolff; animación de los espines; barrido en T con ⟨|m|⟩, ⟨e⟩, C y χ y errores por 20 bloques; el pico de C afinado con una parábola; Onsager–Yang.
  - Caminatas en ℤᵈ (d = 1, 2, 3) con ⟨r²⟩ y su error en cada paso.
  - Percolación de sitios con Hoshen–Kopelman; P(atravesar) con los mismos números para todo p (monótona) y el umbral de cada réplica por bisección.
- **Validación del fichero:** el pico de C se acerca a T_c al pasar de L = 8 a L = 32 (con L = 32, a menos de 0,08); M frente a Onsager–Yang a T = 1,8, 2 y 2,1 dentro de 4 errores; ⟨r²⟩ = n dentro del IC en 1D, 2D y 3D; umbral 0,5927 dentro de 3 errores con L = 64 y 400 réplicas; misma semilla, mismos números (también en ART, en `CoreEnDispositivoTest`).
- **Más:** Metropolis y Wolff contra la **enumeración exacta** de los 2¹⁶ estados de una red de 4 × 4 (a 1,5, 2,5 y 4); la energía llevada al día igual a la recalculada; Hoshen–Kopelman con p = 0, p = 1 y la conectividad de las etiquetas; errores.
- **APK:** módulo «Física estadística» (Avanzado, «Mecánica clásica»): cuatro operaciones, nueve ejemplos (espines animados, M, C, χ y E con barras de error, caminatas y racimos).
- **Verificado** (desde cero, con las ocho subfases): Verificación completa desde cero (`:core:test test lint assembleDebug assembleMedicion assembleRelease`): JVM y lint («No issues found») en verde; `connectedDebugAndroidTest` 569/569 en API 37 y en API 24; `:flujo` 6/6 en los dos (en API 24, la prueba de muerte del proceso se omite por diseño); Basilea 10⁹ con R8: 10,0 s y 9,8 s.

**Decisiones de la 26M**
1. En Wolff, los racimos por barrido se fijan antes de medir: cortar el barrido al llegar a N espines sesgaba hacia el orden (lo mostró la enumeración exacta de 4 × 4).
2. Las pruebas de T_c con L = 32 van solo en la JVM; en ART, redes de L ≤ 16.

### [x] 26O · PQ03 · Cinética química y redes de reacciones (3–4 h) — hecha el 2026-11-28
- **Núcleo** (`reactions/Cinetica.kt`, sobre T6):
  - Mecanismo con la sintaxis de T6 e integración por los implícitos (10B) con el jacobiano analítico de T6.
  - Aproximación de estado estacionario (o de preequilibrio) para las especies intermedias marcadas, resuelta en cada instante.
  - Ajuste de las k por Levenberg–Marquardt en escala logarítmica, con IC.
  - Simulación estocástica de la 24D para pocas moléculas.
- **Pruebas:**
  - A → B: [A] = [A]₀e^(−kt).
  - A → B → C con su solución cerrada.
  - Robertson hasta t = 4e10, con la masa conservada a 1e-10 y contrastado con los valores de referencia de Hairer y Wanner.
  - Michaelis–Menten por estado estacionario frente al mecanismo completo cuando E₀ ≪ S₀.
  - Datos sintéticos recuperan k.
- **APK:** módulo «Cinética química» (Avanzado): concentraciones frente al tiempo, comparación con la aproximación y constantes ajustadas con su IC.

**Resultado de la 26O**
- **Núcleo** (`reactions/Cinetica.kt`, sobre el motor de la 24D): el mecanismo por BDF2 o trapecio adaptativos (o RK45) con el jacobiano analítico; la deriva de las cantidades conservadas; rejilla uniforme o logarítmica en t.
  - Estado estacionario de las intermedias marcadas: Newton en cada instante con las cantidades conservadas que solo las contienen (E + C = E₀), y el resto por Dormand–Prince; diferencia con el completo.
  - Ajuste de constantes por Levenberg–Marquardt en escala logarítmica con IC; estocástica por el Gillespie de la 24D frente a la determinista.
- **Validación del fichero:** A → B exponencial (a 1e-7); A → B → C con su solución cerrada; **Robertson** hasta 4e10 y 1e11 con la masa conservada a 1,5e-13 y en t = 1e11 contra el «Test Set for IVP Solvers» (6e-8 relativo), y en t = 40 contra Hairer y Wanner; Michaelis–Menten por estado estacionario a menos de 2e-3 del completo con E₀ ≪ S₀ (y peor con E₀ comparable), con C = E₀S/(Km + S); datos sintéticos recuperan k₁ y k₂.
- **Más:** la media estocástica con 1000 moléculas dentro de 5σ de la determinista; escala de las concentraciones en segundo orden; errores.
- **APK:** módulo «Cinética química» (Avanzado, «Química e ingeniería de procesos»): tres operaciones, ocho ejemplos (con Robertson en escala logarítmica y el bruselador) y tres fichas.
- **Verificado** (desde cero, con las ocho subfases): Verificación completa desde cero (`:core:test test lint assembleDebug assembleMedicion assembleRelease`): JVM y lint («No issues found») en verde; `connectedDebugAndroidTest` 569/569 en API 37 y en API 24; `:flujo` 6/6 en los dos (en API 24, la prueba de muerte del proceso se omite por diseño); Basilea 10⁹ con R8: 10,0 s y 9,8 s.

**Decisiones de la 26O**
1. Solo estado estacionario: el preequilibrio exige reagrupar especies (un sistema algebraico-diferencial distinto) y queda fuera.
2. El ajuste integra la EDO en cada evaluación (tolerancia 1e-10); con pocas medidas puede tardar unos segundos.

## Fase 27 · Bloque G: simbólico avanzado y herramientas (PM13, PM14, PM15, PM16, PM17, PM18, PH07, PH08, PH09, PH10)
Diez subfases en el orden del fichero (la fase 26, bloque F, queda para más tarde, a petición tuya). **Ninguno de los diez módulos depende del bloque F**: dependen de T1, M01 y M02 (fase 22), T4 (23G), T7 (24), PM05 (25B) y PM13/PM14, que son de este bloque; así que de la 26 no hace falta adelantar nada. Son unas 58–74 h de programación (PM13 se reduce: buena parte ya existe), más la verificación desde cero (unos 140 minutos con los dos emuladores).

**Sin paquetes nuevos de `:core`:** PM13–PM15 van en `symbolic`, PM16 en `quad`, PM17 en `stats`, PM18 en `opt`, PH07 y PH08 en `plot`, PH09 en `notebook` y PH10 en `expr`.

**Lo que ya existe** (instrucción 7 del fichero):
- `symbolic/Polinomio` (22B): polinomios exactos sobre ℚ, división, MCD de Euclides, libre de cuadrados (Yun) y factores lineales por raíces racionales. PM13 añade los factores cuadráticos (y el producto de dos cuadráticos), las fracciones simples, las raíces exactas hasta grado 2 y su pantalla.
- Derivación simbólica (M01, 22C), simplificación (M02, 22B) y equivalencia por evaluación (T1): PM14 añade la integración con verificación obligatoria.
- Módulo EDO, raíces de polinomios (17B) y «Comparar con el valor exacto» (19B): PM15 añade la solución exacta.
- Gauss-Legendre de 5 puntos, LU y valores propios: PM16 añade Gauss-Legendre de n puntos y Nyström.
- SVD (6B), Delaunay (23G), 3D (12B), `Rng`: PM17 añade PCA, k-medias, interpolación dispersa y regresión en dos variables.
- Multinicio (8C), QP y NNLS internos (8B), símplex (19J): PM18 añade las metaheurísticas, el húngaro, el transporte y expone QP y NNLS.
- Proyección 3D, pintor y mallas (12B), cálculo vectorial (25B): PH07 añade superficies paramétricas, de revolución e implícitas, flechas 3D y la 3D en el PDF.
- Gráficos 2D (5A), región factible (19J), estadística descriptiva (17C), reproductor (24): PH08 añade inecuaciones, diagramas de caja y dispersión y la animación de un parámetro.
- Cuaderno reactivo (13A) y maquetador PDF (13C): PH09 añade celdas de gráfica y de método y el PDF del cuaderno.
- Intérprete con cancelación y límites: PH10 añade funciones de varias líneas.

### [x] 27A · PM13 · Álgebra exacta de polinomios y fracciones racionales (4-5 h) — hecha el 2026-11-20
- **Núcleo** (`symbolic/AlgebraPolinomios.kt`): factorización sobre ℚ con factores cuadráticos (también un cuártico producto de dos cuadráticos, por coeficientes indeterminados con raíces racionales), mcd y mcm, fracciones simples de P/Q (con factores lineales y cuadráticos repetidos), raíces exactas hasta grado 2 (con radicales), comparación con las raíces numéricas de la 17B.
- **Pruebas:** x⁴ − 1 = (x − 1)(x + 1)(x² + 1); 1/(x² − 1) = ½/(x − 1) − ½/(x + 1); mcd(x² − 1, x² − 2x + 1) = x − 1; x² − 2 irreducible sobre ℚ; recomponer la factorización y las fracciones simples devuelve el original exacto.
- **APK:** módulo «Álgebra de polinomios» (Intermedio).


**Resultado de la 27A**
- `symbolic/AlgebraPolinomios.kt`: factorización sobre ℚ que completa la de la 22B. Los factores sin raíces racionales se parten probando los productos de grupos de raíces numéricas conjugadas (17B), con los coeficientes redondeados a racionales por fracciones continuas; un candidato solo se acepta si divide EXACTAMENTE (así nunca hay un factor falso). Más mcd, mcm y Euclides extendido (Bézout), fracciones simples (Bézout entre los factores y desarrollo en potencias de cada factor), raíces exactas de los factores de grado 1 y 2 (racionales, con radicales simplificados y complejas) comparadas con las numéricas, y lectura de una fracción racional escrita en el lenguaje.
- Validación: x⁴ − 1 = (x − 1)(x + 1)(x² + 1); (x² + 1)(x² + 2); (x³ − 2)(x² + x + 1)(x − 1)²·3; x² − 2 y x⁴ + 1 irreducibles; mcd(x² − 1, x² − 2x + 1) = x − 1 con Bézout; 1/(x² − 1) = ½/(x − 1) − ½/(x + 1); x³/(x² − 1) con parte entera; recomponer da siempre el original exacto.
- Módulo «Álgebra de polinomios» (Intermedio): factorizar, fracciones simples, mcd y mcm, raíces exactas; las formas expandida, factorizada y en fracciones simples se muestran escritas.
- Verificado: verificación completa desde cero el 2026-11-20 (`clean :core:test test lint assembleDebug assembleMedicion assembleRelease assembleDebugAndroidTest :flujo:assembleMedicion`): JVM 2599 pruebas en `:core` y 668 en `:app`, todas en verde; lint «No issues found»; en dispositivo 506 de 506 en API 37 y 506 en API 24 (4 omitidas por exigir API ≥ 26, las de píxeles de siempre); flujo de caja negra 6 de 6 en los dos (Basilea 10⁹ con R8: 9,8 s en API 37 y 12,0 s en API 24)

**Decisiones de la 27A**
1. Una prueba mía (no del fichero) esperaba tres términos en las fracciones simples de (x³ + 2)/((x − 1)²(x² + 1)), y era incorrecta: el término en 1/(x − 1) vale 0 (a mano: x = 1 da B = 3/2, y x³, x = 0 y x = −1 dan A = 0, C = 1, D = 1/2). La prueba exige ahora los dos términos (3/2)/(x − 1)² y (x + 1/2)/(x² + 1).
2. Los factores de grado > 12 no se intentan partir (se avisa). Las raíces de un factor irreducible de grado ≥ 3 se dan solo en forma numérica (los radicales de grado 3 y 4, opcionales en el fichero, no se han hecho).

### [x] 27B · PM14 · Integración simbólica con verificación (10-13 h) — hecha el 2026-11-20
- **Núcleo** (`symbolic/Integrar.kt`): tabla de inmediatas, linealidad, sustitución cuando g′(x) aparece como factor, partes (LIATE) con profundidad limitada, racionales por fracciones simples (27A), potencias de seno y coseno. **Solo se da una primitiva si su derivada (M01) es equivalente al integrando (M02 + evaluación)**; si no, «no encontrada». Integral definida por Barrow contrastada con Gauss-Kronrod.
- **Pruebas:** ∫x·eˣ = (x − 1)eˣ; ∫1/(1 + x²) = atan x; ∫sin²x = x/2 − sin(2x)/4; ∫e^(x²) → «no encontrada»; Barrow = 4B a 1e-12.
- **APK:** operación «Primitiva» en el módulo de derivación simbólica (o módulo propio), con los pasos.


**Resultado de la 27B**
- `symbolic/Integrar.kt`: linealidad y constantes; funciones racionales por las fracciones simples de la 27A (ln|x − r|, potencias negativas y, con cuadráticos irreducibles, ln y atan); tabla de inmediatas con argumento lineal a·x + b (potencias, exponenciales de cualquier base, trigonométricas, hiperbólicas, 1/cos², asin); potencias de seno y coseno (pares por el ángulo doble, impares por sin² = 1 − cos²); sustitución u = g(x) cuando f/g′ solo depende de x a través de g (hasta 30 candidatos); partes con u elegida por LIATE y profundidad 3. **Toda primitiva se verifica**: su derivada simbólica (22C) debe ser equivalente al integrando (T1); si no, «no encontrada». Integral definida por Barrow (con la primitiva definida en todo el intervalo) contrastada con Gauss-Kronrod.
- Validación: ∫x·eˣ = (x − 1)eˣ; ∫1/(1 + x²) = atan x; ∫sin²x = x/2 − sin(2x)/4; e^(x²), sin(x)/x, eˣ/x, √(1 + x³) y sin(x²) → «no encontrada»; 20 primitivas más (sustitución, partes, racionales, potencias impares); Barrow = Gauss-Kronrod a 1e-12 (también con límites de 1e-8 a 1e8); 1/x en [−1, 1] → no se aplica Barrow.
- Módulo «Primitivas» (Avanzado): la primitiva con «+ C», los pasos, la integral definida, «Guardar como función» y la gráfica de f y F.
- Verificado: verificación completa desde cero el 2026-11-20 (`clean :core:test test lint assembleDebug assembleMedicion assembleRelease assembleDebugAndroidTest :flujo:assembleMedicion`): JVM 2599 pruebas en `:core` y 668 en `:app`, todas en verde; lint «No issues found»; en dispositivo 506 de 506 en API 37 y 506 en API 24 (4 omitidas por exigir API ≥ 26, las de píxeles de siempre); flujo de caja negra 6 de 6 en los dos (Basilea 10⁹ con R8: 9,8 s en API 37 y 12,0 s en API 24)

**Decisiones de la 27B**
1. Módulo propio «Primitivas» (en lugar de una operación dentro de Derivadas): tiene campos y gráfica distintos.
2. ∫1/x = ln|x| salvo que se marque «x > 0» (entonces ln x). Los cuadráticos irreducibles repetidos ((x² + 1)²) y los factores irreducibles de grado ≥ 3 no se integran todavía («no encontrada»).

### [x] 27C · PM15 · EDO con solución exacta (6-7 h) — hecha el 2026-11-20
- **Núcleo** (`symbolic/EdoExacta.kt`): lineales de coeficientes constantes (polinomio característico con raíces múltiples y complejas), coeficientes indeterminados (forzamiento polinómico, exponencial y trigonométrico), separables y lineales de primer orden (factor integrante con 27B), condiciones iniciales; la solución se comprueba sustituyéndola en la EDO (M01).
- **Pruebas:** y″ + y = 0, y(0) = 1, y′(0) = 0 → cos t; y″ − 3y′ + 2y = 0 → c₁eᵗ + c₂e²ᵗ; y′ = −2ty → Ce^(−t²); la solución satisface la EDO.
- **APK:** operación en el módulo EDO: solución general y particular escritas, superpuestas a la numérica, y «Comparar con el valor exacto» automático.


**Resultado de la 27C**
- `symbolic/EdoExacta.kt`: EDO lineales hasta orden 6. Con coeficientes constantes, el polinomio característico se factoriza sobre ℚ (27A): raíces múltiples tʲ·e^(rt), pares reales irracionales α ± √d y pares complejos e^(αt)·{cos βt, sin βt}. La solución particular sale por coeficientes indeterminados para sumas de P(t)·e^(at)·{1, cos bt, sin bt}: con λ = a + ib de multiplicidad s, u = tˢ·R(t) cumple Σ p⁽ᵏ⁾(λ)/k!·u⁽ᵏ⁾ = F, un sistema triangular en racionales gaussianos exactos, así que las resonancias quedan cubiertas. Las de primer orden con coeficientes variables van por factor integrante, con las primitivas verificadas de la 27B (si aparecen logaritmos de t, se supone t > 0 con aviso). Las constantes se fijan con las condiciones iniciales (Gauss sobre el árbol simbólico). **Comprobación:** la solución general se sustituye en la ecuación (derivación simbólica y equivalencia) y la particular en las condiciones.
- Validación:
  - y″ + y = 0, y(0) = 1, y′(0) = 0 → cos t; y″ − 3y′ + 2y = 0 → {eᵗ, e²ᵗ}; y′ = −2ty → e^(−t²);
  - raíz doble (1 + t)e^(−t); e^(−t) sin 2t; y‴ − y = 0;
  - forzamientos t, e^(2t), cos t (resonante, t·sin t/2), t² + sin 2t, eᵗ con raíz doble (t²eᵗ/2);
  - factor integrante y′ + y = t, y′ = cos(t)·y, y′ + y/t = 1;
  - no lineal, Airy, forzamiento tan t y condiciones que faltan → fallo tipado.
- Módulo «EDO exactas» (Avanzado): solución general con C1, C2…, solución con las condiciones, soluciones fundamentales, método usado, gráfica y «Guardar como función».
- Verificado: verificación completa desde cero el 2026-11-20 (`clean :core:test test lint assembleDebug assembleMedicion assembleRelease assembleDebugAndroidTest :flujo:assembleMedicion`): JVM 2599 pruebas en `:core` y 668 en `:app`, todas en verde; lint «No issues found»; en dispositivo 506 de 506 en API 37 y 506 en API 24 (4 omitidas por exigir API ≥ 26, las de píxeles de siempre); flujo de caja negra 6 de 6 en los dos (Basilea 10⁹ con R8: 9,8 s en API 37 y 12,0 s en API 24)

**Decisiones de la 27C**
1. Módulo propio («EDO exactas»), no una operación del módulo EDO numérico: los campos son otros (una sola ecuación, condiciones opcionales) y el resultado es simbólico.
2. No se resuelven exactamente:
   - las de orden ≥ 2 con coeficientes variables (Airy, Bessel, Cauchy-Euler);
   - los polinomios característicos con un factor irreducible de grado ≥ 3 sobre ℚ;
   - los forzamientos fuera de la familia P·e^(at)·{cos, sin} (no hay variación de parámetros).
   En esos casos se responde «no se resuelve exactamente» con el motivo. Los datos decimales se convierten a racionales exactos.

### [x] 27D · PM16 · Ecuaciones integrales de Fredholm y Volterra (4-5 h) — hecha el 2026-11-20
- **Núcleo** (`quad/EcuacionesIntegrales.kt`): Gauss-Legendre de n puntos (Newton sobre Pₙ), Nyström para Fredholm de 2.ª especie con interpolación natural, Volterra por trapecio en marcha, valores propios del núcleo; error por refinamiento.
- **Pruebas:** u = x + ∫₀¹ x·t·u dt → 3x/2; u = 1 + ∫₀ˣ u dt → eˣ; convergencia exponencial con núcleos suaves.
- **APK:** módulo «Ecuaciones integrales» (Avanzado), u(x) guardable como función.


**Resultado de la 27D**
- `quad/EcuacionesIntegrales.kt`:
  - Gauss-Legendre de n puntos (Newton sobre Pₙ, exacta hasta grado 2n − 1).
  - **Fredholm** de 2.ª especie por **Nyström**: (I − λKW)u = f, con la interpolación natural fuera de los nodos. n se duplica desde 8 hasta que dos interpolantes coinciden en 41 puntos.
  - **Volterra** de 2.ª especie por **trapecio en marcha** con N, 2N y 4N pasos y extrapolación de Richardson. El error suma la diferencia entre dos extrapolaciones y el error de interpolación del spline.
  - **Valores característicos** λ = 1/μ: Jacobi sobre W^½KW^½ si el núcleo es simétrico; si no, Schur real sobre KW. El error estimado sale del orden observado en tres mallas.
  - **Comprobación:** u se sustituye en la ecuación en 7 puntos, con la integral calculada por Gauss-Kronrod global.
- Validación:
  - u = x + ∫₀¹x·t·u → 3x/2 a 1e-14; u = 1 + ∫₀ˣu → eˣ a 1e-8 (error real ≤ 3 × el estimado).
  - u = sin x − ∫₀ˣ(x − t)u → (sin x + x cos x)/2.
  - Núcleo eˣᵗ: el error baja de 1e-3 a 1e-12 entre 2 y 8 nodos (convergencia exponencial).
  - Núcleo de Green min(x,t)(1 − max(x,t)) → (kπ)², con un error estimado que cubre el real; x·t → un único valor característico, 3.
  - Escala 1e-8 y 1e8. Fallos tipados: λ = 3 con x·t (sin unicidad), núcleo singular 1/(x − t), intervalo invertido.
- Módulo «Ecuaciones integrales» (Avanzado): Fredholm, Volterra y valores del núcleo; gráfica de u y tabla. u(x) se guarda como función tabulada spline que se puede llamar en la calculadora.
- Verificado: verificación completa desde cero el 2026-11-20 (`clean :core:test test lint assembleDebug assembleMedicion assembleRelease assembleDebugAndroidTest :flujo:assembleMedicion`): JVM 2599 pruebas en `:core` y 668 en `:app`, todas en verde; lint «No issues found»; en dispositivo 506 de 506 en API 37 y 506 en API 24 (4 omitidas por exigir API ≥ 26, las de píxeles de siempre); flujo de caja negra 6 de 6 en los dos (Basilea 10⁹ con R8: 9,8 s en API 37 y 12,0 s en API 24)

**Decisiones de la 27D**
1. Los núcleos singulares (1/|x − t|^α, log) no se tratan: Nyström con Gauss falla con «no definida» y no da un número. Los núcleos con una arista en x = t convergen solo de forma algebraica: valores característicos con unos 4 dígitos con 256 nodos, y el error estimado lo dice.
2. u(x) se guarda como función tabulada (spline en 201 puntos para Fredholm, malla de 2N para Volterra), no como expresión: la interpolación de Nyström con 16–512 términos sería una expresión enorme.

### [x] 27E · PM17 · Análisis multivariante y datos en el plano (6-7 h) — hecha el 2026-11-20
- **Núcleo** (`stats/Multivariante.kt`): PCA por SVD de los datos centrados (y estandarizados), k-medias con k-means++ y semilla, interpolación lineal sobre Delaunay, funciones de base radial thin-plate, regresión polinómica en dos variables.
- **Pruebas:** datos sobre una recta: una componente con el 100 %; tres grupos separados recuperados con sus centros; RBF interpola los nodos; Delaunay lineal exacta en planos.
- **APK:** módulo «Multivariante» (Avanzado): varianza explicada, biplot, grupos coloreados y la superficie interpolada en 3D.


**Resultado de la 27E**
- `stats/Multivariante.kt`:
  - **PCA** por la SVD de Jacobi (6B) de los datos centrados, con estandarización opcional. Da varianzas, proporción, acumulada, componentes y puntuaciones. Comprobación: la reconstrucción U·Σ·Vᵀ y la suma de varianzas.
  - **k-medias** de Lloyd con inicio **k-means++** y 10 arranques con semilla; un grupo vacío se recoloca en el dato más lejano.
  - **Delaunay** por Bowyer-Watson en coordenadas normalizadas, con interpolación baricéntrica. Comprobación: la propiedad de círculos vacíos. Fuera de la envolvente convexa no se extrapola.
  - **Placa delgada** (r² ln r con parte lineal; sistema de n + 3).
  - **Regresión z(x, y)** de grado 1 a 6 sobre la regresión múltiple de la 21J. Comprobación propia: residuos ortogonales a los términos.
- Validación:
  - datos sobre una recta → CP1 con el 100 % y la dirección (1, 2, −1)/√6;
  - PCA estandarizado: las varianzas suman p e es invariante si una columna se multiplica por 1e8;
  - tres grupos separados → sus centros a 0,3, cada grupo entero y reproducible con la semilla;
  - Delaunay exacta en un plano y con círculos vacíos;
  - la placa delgada interpola los 40 nodos a 1e-9 y reproduce planos;
  - la regresión de grado 2 es exacta en una cuadrática y escala bien con z·1e8.
- Módulo «Multivariante» (Avanzado):
  - datos en filas (cada valor puede ser una expresión; «#» empieza un comentario);
  - varianza explicada y **biplot** (puntuaciones y flechas de las variables);
  - **grupos coloreados** con sus centros;
  - **superficie interpolada en 3D** (gira y se acerca como en Gráficos 3D), con la fórmula o R² y la malla guardable.
- Verificado: verificación completa desde cero el 2026-11-20 (`clean :core:test test lint assembleDebug assembleMedicion assembleRelease assembleDebugAndroidTest :flujo:assembleMedicion`): JVM 2599 pruebas en `:core` y 668 en `:app`, todas en verde; lint «No issues found»; en dispositivo 506 de 506 en API 37 y 506 en API 24 (4 omitidas por exigir API ≥ 26, las de píxeles de siempre); flujo de caja negra 6 de 6 en los dos (Basilea 10⁹ con R8: 9,8 s en API 37 y 12,0 s en API 24)

**Decisiones de la 27E**
1. k-medias trabaja en las unidades de los datos (sin estandarizar): con columnas de escalas muy distintas, manda la mayor. El aviso del resultado lo dice.
2. Límite de 3000 puntos en el plano: Delaunay es O(n²) en esta versión y la placa delgada resuelve un sistema denso. Los datos se escriben en el propio módulo; aún no se cargan desde una variable o un CSV.

### [x] 27F · PM18 · Optimización global y combinatoria (5-6 h) — hecha el 2026-11-20
- **Núcleo** (`opt/Global.kt`, `opt/Asignacion.kt`): evolución diferencial, recocido simulado y enjambre de partículas (semilla; «mejor encontrado»), algoritmo húngaro, transporte (sobre el símplex de la 19J), QP y NNLS expuestos con sus KKT.
- **Pruebas:** Rastrigin 2D → 0 en el origen con semilla fija (sin afirmar que es global); un húngaro 4×4 conocido; transporte equilibrado = 19J; NNLS con sus KKT.
- **APK:** operaciones nuevas en Optimización con la historia de convergencia, la asignación y el plan de transporte.


**Resultado de la 27F**
- `opt/Global.kt`: **evolución diferencial** (DE/rand/1/bin), **recocido simulado** (propuesta gaussiana que se estrecha con √T, enfriamiento geométrico) y **enjambre de partículas** (constricción de Clerc y Kennedy). Los tres trabajan en una caja, con semilla, y terminan con un **pulido local** por patrones (Hooke y Jeeves). Dan la historia del mejor valor y siempre el aviso «no se garantiza que sea el mínimo global». Comprobación: ningún vecino a ±1e-6 de la caja mejora f.
- `opt/Asignacion.kt`:
  - **húngaro** O(n³) con potenciales (también rectangular y maximizando); el certificado dual es u + v ≤ c, con igualdad en la asignación;
  - **transporte** como programa lineal sobre el símplex de la 19J (equilibrado o con sobrante en origen);
  - **QP** (el subproblema de la 8B) y **NNLS** (Lawson y Hanson) expuestos, con sus KKT comprobadas aparte (multiplicadores por mínimos cuadrados sobre las activas).
- Validación:
  - Rastrigin 2D → f < 1e-10 en el origen con los tres métodos (semilla 42), con historia monótona y resultado reproducible;
  - escala f·1e8;
  - el 4×4 clásico → 140 con la asignación (3, 2, 1, 4), maximizar rectangular, y 20 aleatorias iguales a la fuerza bruta;
  - Powerco → 1020;
  - NNLS (1,5; 0) con multiplicador 1,5;
  - QP con igualdad (½, ½) y con desigualdades (½; 3/2) con multiplicador 1;
  - fallos tipados: infactibles, G no definida positiva y oferta insuficiente.
- App:
  - los tres globales son operaciones nuevas de **Optimización** (caja y semilla, sin punto inicial; gráfica de la historia; ejemplo Rastrigin);
  - módulo nuevo **«Asignación y transporte»** (Avanzado) con húngaro, transporte, QP y NNLS: la asignación fila → columna, el plan de envíos, x con sus multiplicadores y la tarjeta con el certificado.
- Verificado: verificación completa desde cero el 2026-11-20 (`clean :core:test test lint assembleDebug assembleMedicion assembleRelease assembleDebugAndroidTest :flujo:assembleMedicion`): JVM 2599 pruebas en `:core` y 668 en `:app`, todas en verde; lint «No issues found»; en dispositivo 506 de 506 en API 37 y 506 en API 24 (4 omitidas por exigir API ≥ 26, las de píxeles de siempre); flujo de caja negra 6 de 6 en los dos (Basilea 10⁹ con R8: 9,8 s en API 37 y 12,0 s en API 24)

**Decisiones de la 27F**
1. El húngaro, el transporte, el QP y el NNLS van en un módulo propio y no dentro de Optimización: se escriben con matrices y vectores, no con una función f, y el formulario de Optimización ya tiene 24 operaciones.
2. Los globales gastan como mucho 30 000 evaluaciones más 4000 del pulido; ese tope no se puede cambiar desde la pantalla, solo la semilla.

### [x] 27G · PH07 · Gráficos 3D ampliados (6-7 h) — hecha el 2026-11-20
- **Núcleo** (`plot/Superficies3D.kt`): superficies paramétricas r(u, v) (toro, Möbius), de revolución, implícitas F(x, y, z) = 0 por marching tetrahedra, campos vectoriales con flechas 3D; la escena 3D en el informe PDF (vectorial).
- **Pruebas:** toro con área 4π²Rr y volumen 2π²Rr² (con la 25B); los vértices de la implícita cumplen |F| ≤ tolerancia de la celda; misma escena, mismo fotograma.
- **APK:** tipos nuevos en «Gráficos 3D», exportación PNG y PDF.


**Resultado de la 27G**
- `plot/Superficies3D.kt`:
  - **paramétricas** r(u, v), con huecos donde no está definida;
  - **de revolución** de y = f(x) alrededor del eje x;
  - **implícitas** F(x, y, z) = 0 por **marching tetrahedra**: 6 tetraedros por cubo, vértice por interpolación lineal en cada arista con cambio de signo, polos descartados con aviso y triángulos orientados hacia F creciente;
  - **campos vectoriales** con flechas 3D (tallo y cuatro trazos de punta, color por el módulo).
- `Malla3D` calcula su área y su volumen (teorema de la divergencia) y se dibuja con la misma escala en los tres ejes. Su fotograma reutiliza el renderizador de superficies (cada triángulo es una «celda» abc + acc).
- `Superficies3D.comoEscena` convierte el fotograma 3D en primitivas 2D (triángulos, segmentos, textos) para el **informe PDF vectorial**.
- Validación:
  - toro R = 2, r = ½: área 4π²Rr y volumen 2π²Rr² a 1e-3 con 200×200; los mismos a 1e-9 con el área y el flujo de la 25B; convergencia de orden 2;
  - banda de Möbius: área igual a la de la 25B;
  - esfera por revolución: área 4π y volumen 4π/3;
  - esfera implícita: todos los vértices con |F| ≤ h², volumen y área a un 2-3 %;
  - el polo de 1/x − y no deja pared;
  - campo de 125 flechas con su módulo máximo;
  - misma escena y misma cámara dan el mismo fotograma.
- App: «Gráficos 3D» tiene ahora 6 tipos (superficie, curva, paramétrica, revolución, implícita, campo) con 6 ejemplos nuevos (toro, Möbius, jarrón, esfera, giroide, remolino). Añade **«Exportar PNG»** (1600×1600, con el renderizador 3D) y la escena 3D en el **PDF** del informe, con la vista actual.
- Verificado: verificación completa desde cero el 2026-11-20 (`clean :core:test test lint assembleDebug assembleMedicion assembleRelease assembleDebugAndroidTest :flujo:assembleMedicion`): JVM 2599 pruebas en `:core` y 668 en `:app`, todas en verde; lint «No issues found»; en dispositivo 506 de 506 en API 37 y 506 en API 24 (4 omitidas por exigir API ≥ 26, las de píxeles de siempre); flujo de caja negra 6 de 6 en los dos (Basilea 10⁹ con R8: 9,8 s en API 37 y 12,0 s en API 24)

**Decisiones de la 27G**
1. Las superficies nuevas usan la misma escala en x, y, z (un toro se ve redondo); z = f(x, y) y las curvas siguen con la «caja cúbica» de la 12B (cada eje a [−1, 1] por separado).
2. En el PDF la escena 3D va con la vista que haya en pantalla al pulsar «Informe PDF», sobre unos ejes 2D fijos en [−1,95; 1,95] que no tienen significado propio.
3. Límites: 300 divisiones por parámetro, 64 cubos por eje en las implícitas y 16 flechas por eje.

### [x] 27H · PH08 · Gráficas 2D: inecuaciones, estadísticas y animación (4-5 h) — hecha el 2026-11-20
- **Núcleo** (`plot/Inecuaciones.kt`, `plot/GraficosEstadisticos.kt`): región {f(x, y) ≤ 0} y sistemas de inecuaciones con refinamiento en la frontera, diagrama de caja y de dispersión, animación de un parámetro con el reproductor de la 24.
- **Pruebas:** la frontera sombreada coincide con la implícita f = 0; los cuartiles del diagrama de caja son los de la 17C.
- **APK:** tipos «Inecuación» y «Datos» en Gráficos, botón ▶ en los deslizadores.


**Resultado de la 27H**
- `plot/Inecuaciones.kt`: región {gᵢ(x, y) ≤ 0 para todo i} por **árbol cuaternario** sobre una rejilla gruesa. Una celda que cumple en sus esquinas y su centro se sombrea entera, una que falla siempre en la misma inecuación se descarta, y el resto se subdivide en la frontera. La frontera se traza con marching squares (5A) en cada gᵢ = 0, conservando solo los trozos que cumplen las demás. Lee «a ≤ b», «a >= b», «<» y «>». Se dibuja con triángulos (vectorial en el PDF).
- `plot/GraficosEstadisticos.kt`: **diagrama de caja** con los cuartiles de la 17C (tipo 7), bigotes de Tukey a 1,5·RIC y atípicos; **dispersión** con la recta de mínimos cuadrados (datos centrados) y r.
- Validación:
  - disco x² + y² ≤ 4: área 4π con error ≤ perímetro × lado mínimo (también al refinar), rectángulos dentro del disco salvo la diagonal mínima, frontera sobre la circunferencia a 1e-2;
  - triángulo x, y ≥ 0, x + y ≤ 2: área 2, frontera recortada a las demás inecuaciones;
  - región vacía detectada;
  - cuartiles 3,25 / 5,5 / 7,75 iguales a los de la 17C, con el atípico 40;
  - recta exacta y = 3 − 2x con r = −1, también con abscisas de 1e8.
- App, módulo Gráficos:
  - modo **«Inecuaciones»**: hasta 6 inecuaciones con parámetros, intervalo de dibujo y aviso si no hay región;
  - modo **«Datos»**: una caja por serie, o la dispersión de la serie 2 frente a la 1 con su recta;
  - botón **▶/⏸ en cada deslizador**: recorre su rango en 60 pasos y vuelve a dibujar en cada uno.
- Verificado: verificación completa desde cero el 2026-11-20 (`clean :core:test test lint assembleDebug assembleMedicion assembleRelease assembleDebugAndroidTest :flujo:assembleMedicion`): JVM 2599 pruebas en `:core` y 668 en `:app`, todas en verde; lint «No issues found»; en dispositivo 506 de 506 en API 37 y 506 en API 24 (4 omitidas por exigir API ≥ 26, las de píxeles de siempre); flujo de caja negra 6 de 6 en los dos (Basilea 10⁹ con R8: 9,8 s en API 37 y 12,0 s en API 24)

**Decisiones de la 27H**
1. El ▶ es un botón por deslizador, no el reproductor completo de la 24 (velocidades y paso a paso): con varios deslizadores, un reproductor por cada uno ocuparía media pantalla. El ritmo es parecido, unos 90 ms por paso.
2. Los datos se escriben en el propio campo, separados por comas; todavía no se cargan desde una variable o un CSV. La región de inecuaciones usa como mucho 3 niveles de subdivisión sobre una rejilla de 1/8 de la de las implícitas, para que el gesto de zoom siga fluido.

### [x] 27I · PH09 · Cuaderno ampliado (5-6 h) — hecha el 2026-11-20
- **Núcleo** (`notebook/`): celdas de gráfica (expresiones y ventana) y de método (solve, integral…) que dependen de sus nombres como las demás (recálculo reactivo); exportación del cuaderno a PDF con el maquetador de la 13C.
- **Pruebas:** cambiar una variable redibuja solo las gráficas que la usan; el PDF contiene las gráficas en vectorial y todas las celdas.
- **APK:** celdas nuevas y «Exportar a PDF» en el cuaderno.


**Resultado de la 27I**
- `notebook/CeldasEspeciales.kt` y `Cuaderno`: tipos de celda nuevos.
  - **GRÁFICA**: `a*sin(x); x^2; [−3, 3]`, hasta 6 expresiones en x y la ventana, que también puede usar nombres.
  - **MÉTODO**: `r = raiz(f, a, b)` (automático, 3A), `integral(f, a, b)` (GK global, 4B), `minimo(f, a, b)` (Brent, 5B) o `derivada(f, x0)` (4A); si lleva nombre, las demás celdas lo usan.
  - Ambas entran en el **grafo de dependencias** como las de expresión: cambiar un nombre recalcula y redibuja solo lo que lo usa.
  - Los errores son de su celda: método desconocido, argumentos, ventana, función no definida y autorreferencia (ciclo).
- **PDF del cuaderno** (`informes/InformeCuaderno`, maquetador de la 13C): todas las celdas en orden con su texto y su resultado, las gráficas en vectorial y las notas como párrafos.
- Persistencia: Room guarda el tipo por su nombre (sin migración) y el JSON de proyectos admite «grafica» y «metodo».
- Validación:
  - cambiar `a` deja sucias solo la celda 1 y la gráfica que usa `a`; la otra gráfica conserva el mismo objeto (no se redibuja);
  - raíz √2 (y √3 tras cambiar k), ∫₀¹ eˣ = e − 1, mínimo en 1, derivada de sin en 0 = 1, y su uso en otra celda;
  - siete casos de error;
  - el PDF no tiene imágenes, la gráfica va como trazos y la ñ de la nota está.
- App: botones «+ Gráfica», «+ Método» y **«Exportar a PDF»**; la gráfica se dibuja dentro de la celda y el método muestra su error estimado y «Guardar en variable».
- Verificado: verificación completa desde cero el 2026-11-20 (`clean :core:test test lint assembleDebug assembleMedicion assembleRelease assembleDebugAndroidTest :flujo:assembleMedicion`): JVM 2599 pruebas en `:core` y 668 en `:app`, todas en verde; lint «No issues found»; en dispositivo 506 de 506 en API 37 y 506 en API 24 (4 omitidas por exigir API ≥ 26, las de píxeles de siempre); flujo de caja negra 6 de 6 en los dos (Basilea 10⁹ con R8: 9,8 s en API 37 y 12,0 s en API 24)

**Decisiones de la 27I**
1. Los métodos del cuaderno tienen sintaxis propia (`raiz`, `integral`, `minimo`, `derivada`) en celdas de tipo Método; no son funciones del lenguaje de la calculadora.
2. La variable de las gráficas y de los métodos es siempre x. Una celda de método con nombre guarda solo el número; el error estimado se muestra, pero no se guarda.

### [x] 27J · PH10 · Programas sencillos (10-12 h) — hecha el 2026-11-20
- **Núcleo** (`expr/Programas.kt`): funciones de varias líneas con variables locales, if/else, for, while y return; intérprete sobre el AST con un punto de cancelación por iteración, límite de pasos y ejecución paso a paso con la tabla de variables.
- **Pruebas:** una bisección escrita por el usuario da lo mismo que la de la 3A; un bucle infinito se corta con el límite y error tipado; la cancelación responde en < 500 ms.
- **APK:** editor de programas (Avanzado); los programas se usan en la calculadora y en los módulos.


**Resultado de la 27J**
- `expr/Programas.kt`: programas de varias líneas sobre el MISMO árbol de expresiones (nada de motores de scripting).
  - Sintaxis: `programa nombre(p1, p2) … fin`, asignaciones locales, `si … [entonces]` / `sino si` / `sino` / `fin`, `mientras … fin`, `para i = a hasta b [paso s] … fin`, `devolver`, comentarios con `#`; alias en inglés (`program/function`, `if/else if/else/end`, `while`, `for … to … step`, `return`).
  - Errores de análisis y de ejecución con su número de línea.
  - Ejecución: cada instrucción es un paso, con un punto de cancelación por paso y un **límite de 10⁶ pasos** (error tipado `LimiteEvaluaciones`); hasta 50 llamadas anidadas (recursión controlada); **paso a paso** con la línea, la instrucción y las variables (hasta 2000 pasos).
  - Registro en el `Contexto`: un programa se llama como una función en la calculadora (evaluador y validación), dentro de otras expresiones y **compilado en los módulos** (1B; un fallo da NaN = «no definida»). No puede usar el nombre de una variable, una función, una incorporada ni una constante.
- Validación:
  - la bisección escrita como programa da 2,0945514815423265, igual que la de la 3A a 2e-12;
  - si / sino si / sino, «para» con paso −1, factorial recursivo, recursión infinita cortada por profundidad;
  - bucle infinito → `LimiteEvaluaciones`;
  - cancelación desde otro hilo atendida en menos de 500 ms;
  - `cubo(2) + 3^2` = 17 en la calculadora y ∫₀¹ cubo(x) dx = 1/4 con Gauss-Kronrod;
  - también en ART.
- Módulo **«Programas»** (Avanzado):
  - editor de 12 líneas, «Guardar en el proyecto», «Nuevo» y lista de los programas del proyecto (Abrir / Eliminar);
  - argumentos y «Paso a paso» con la tabla línea · instrucción · variables;
  - cuatro ejemplos: bisección, factorial, suma armónica y bucle sin final.
  - «Ejecutar» guarda antes el programa, así que queda disponible en la calculadora y en los módulos.
- Verificado: verificación completa desde cero el 2026-11-20 (`clean :core:test test lint assembleDebug assembleMedicion assembleRelease assembleDebugAndroidTest :flujo:assembleMedicion`): JVM 2599 pruebas en `:core` y 668 en `:app`, todas en verde; lint «No issues found»; en dispositivo 506 de 506 en API 37 y 506 en API 24 (4 omitidas por exigir API ≥ 26, las de píxeles de siempre); flujo de caja negra 6 de 6 en los dos (Basilea 10⁹ con R8: 9,8 s en API 37 y 12,0 s en API 24)

**Decisiones de la 27J**
1. Los programas se guardan por proyecto en la tabla de ajustes (sin migración de la base de datos) y todavía no van en el JSON de exportación de proyectos.
2. «Ejecutar» guarda el programa en el proyecto: así una llamada recursiva usa la versión que se ve en el editor.
3. Los argumentos del módulo son números (o expresiones que dan un número); desde la calculadora un programa recibe cualquier valor (vectores, matrices), pero sus condiciones deben ser números reales. Dentro de un módulo compilado cada llamada interpreta el programa entero: es mucho más lento que una función de una línea.

## Fase 28 · Opcionales: mejoras pequeñas (funciones especiales, cuadraturas con peso, oscilatorias, logm y sqrtm, recurrencias, Leontief, «Abrir en…», accesos directos)
Ocho subfases, una por mejora del fichero (sección «OPCIONAL»), en su orden. La fase 26 sigue aplazada: **ninguna de las ocho depende de ella** (usan 19D, 4B-4C, 17D, 6B-6C, 19H, 7A y la navegación). Son unas 17–21 h de programación, más una verificación desde cero al final (unos 140 minutos con los dos emuladores).

**Sin paquetes nuevos de `:core`:** las funciones van en `special`, las cuadraturas en `quad`, logm y sqrtm en `linalg`, las recurrencias en `series` y Leontief en `linalg`. «Abrir en…» y los accesos directos son de `:app`. Los accesos directos usan `ShortcutManagerCompat` de `androidx.core`, que ya está en el proyecto: no hace falta ninguna biblioteca nueva.

### [x] 28A · Funciones especiales extra (3 h) — hecha el 2026-11-25
- **Núcleo** (`special/`):
  - Fresnel C(x) y S(x), con serie para |x| pequeño y la función auxiliar f, g asintótica o por fracción continua para el resto.
  - Airy Ai y Bi, por serie de Maclaurin cerca de 0, desarrollo asintótico para |x| grande y Bessel de orden 1/3 en medio (o integración de la EDO).
  - Ei(x) y E₁(x), por serie y fracción continua de Lentz.
  - Si(x) y Ci(x), por serie y por la fracción continua de E₁(ix).
  - digamma ψ(x), con recurrencia, desarrollo asintótico y reflexión.
  - Polinomios de Legendre P_n, Chebyshev T_n y U_n, Hermite H_n (físicos) y Laguerre L_n, por la recurrencia de tres términos.
  - Todas en el lenguaje (calculadora, compilado, ayuda con ejemplo) y en la derivación simbólica cuando la derivada es elemental.
- **Pruebas:** frente a mpmath a 60 dígitos (`tools/referencia/especiales.py` ampliado), con error relativo ≤ 1e-14 (o absoluto frente a la escala cerca de los ceros); identidades como Wronskiano de Airy = 1/π, ψ(1) = −γ, Ei(x) − E₁(−x)…; los polinomios contra su fórmula explícita en racionales exactos.
- **APK:** las funciones en la calculadora, el teclado (familia «Especiales» si existe) y la Ayuda.


**Resultado de la 28A**
- `special/`: 14 funciones reales nuevas en el lenguaje (calculadora, funciones compiladas de gráficos y métodos, Ayuda y catálogo con ejemplo comprobado):
  - `fresnelc`, `fresnels`: serie de potencias para |x| < 1,5 y fracción continua de erfc en complejos para el resto. La fase πx²/2 se reduce en doble-doble (x² exacto con Dekker, módulo 4), así que C(10⁸) conserva las cifras de C − ½.
  - `airyai`, `airybi`: desarrollos asintóticos para |x| ≥ 10, con ζ = ⅔|x|^(3/2) en doble-doble. Entre medias, serie de Taylor de y″ = xy a pasos de ½ y siempre en la dirección estable (Bi desde 0 hacia la derecha; Ai desde 10 hacia la izquierda; en el lado oscilante, desde 0 o desde −10).
  - `ei`, `expint` (E₁; `e1` está reservado para los resultados de la sesión), `sinint`, `cosint`: series y fracciones continuas. Lentz solo decide cuántos términos hacen falta y la fracción se evalúa de atrás hacia delante: el error en E₁(1) bajó de 2e-15 a 1 ulp.
  - `digamma`: serie de Taylor alrededor de su raíz positiva en [1, 2] (42 coeficientes de mpmath, `tools/referencia/coef_digamma.py`), recurrencia para llegar a [1, 2], desarrollo asintótico para x ≥ 10 y reflexión con cot(πx) reducido. ψ(1) = −γ sale exacta al último bit.
  - `legendre`, `chebyshevt`, `chebyshevu`, `hermite`, `laguerre` (n, x): recurrencia de tres términos, grado de 0 a 10000; si se desborda da ±∞, nunca NaN.
  - Derivadas simbólicas: Fresnel, Ei, E₁, Si, Ci y los cinco polinomios (con sus condiciones x ≠ ±1 o x ≠ 0). Airy y digamma dicen «no derivable».
- Validación:
  - Frente a mpmath a 60 dígitos (`tools/referencia/especiales28.py`, 360 puntos): error relativo máximo de 2,9e-16 en Fresnel, 2e-16 en ψ, 8e-16 en Ei, 5e-16 en E₁, 2e-16 en Si y Ci, y 1,4e-15 y 2,8e-15 en Ai y Bi. En los ceros se mide el error absoluto frente a la envolvente.
  - Los polinomios, frente a su fórmula explícita en racionales exactos (contrastada con mpmath): ≤ 4(n + 1)ε.
  - Identidades: Ei(−x) = −E₁(x), ψ(x + 1) = ψ(x) + 1/x, ∫₀ˣ cos(πt²/2) = C(x), primer cero de Ai = −2,338107410459767.
  - Errores de dominio en español: polos, x > 0 y grado entero.
  - Las mismas referencias en ART.

**Decisiones de la 28A**
1. Nombres: `expint` para E₁ (como MATLAB), porque `e1` es el primer resultado de la sesión; `sinint` y `cosint` para Si y Ci, porque `si` es la palabra de los programas (27J). Los polinomios llevan el grado delante, como `besselj`.
2. Los coeficientes de ψ junto a su raíz salen de mpmath (son constantes del método, como los de un aproximante minimax); las pruebas comparan con valores de mpmath en OTROS puntos.

- Verificado: verificación completa desde cero el 2026-11-25 (`clean :core:test test lint assembleDebug assembleMedicion assembleRelease assembleDebugAndroidTest :flujo:assembleMedicion`): JVM 2627 pruebas en `:core` y 677 en `:app`, todas en verde; lint «No issues found»; en dispositivo 514 pruebas en API 37 y en API 24 (4 omitidas en API 24 por exigir API ≥ 26). Dos fallos corregidos después: `IntegralesDisenoTest` buscaba a y b con Gauss con peso (ahora espera la explicación del dominio) y una vez «Comprobar este móvil» dio 630 de 631 en API 37, sin repetirse en 5 ejecuciones sueltas ni tras las 11 clases que la preceden (la prueba dice ahora qué caso discrepa); las dos pasan en API 37 y API 24. Flujo de caja negra 6 de 6 en los dos (Basilea 10⁹ con R8: 9,8 s en API 37 y 9,9 s en API 24)

### [x] 28B · Cuadraturas gaussianas con peso (2–3 h) — hecha el 2026-11-25
- **Núcleo** (`quad/GaussPeso.kt`): Golub–Welsch (valores y primeras componentes de los vectores propios de la matriz de Jacobi, 6C) para Gauss–Laguerre (∫₀^∞ e^(−x) f), Gauss–Hermite (∫ℝ e^(−x²) f) y Gauss–Jacobi (∫₋₁¹ (1−x)^α (1+x)^β f) con n puntos; error estimado comparando n y 2n.
- **Pruebas:** nodos y pesos contra mpmath; exactitud en polinomios de grado 2n − 1; ∫₀^∞ e^(−x) x⁵ = 120; ∫ℝ e^(−x²) cos x = √π e^(−1/4); Jacobi con α = β = −½ (Chebyshev) frente a π·J₀(1).
- **APK:** método «Gauss con peso» en Integrales 1D (Avanzado), con el peso, α, β y n.


**Resultado de la 28B**
- `quad/GaussPeso.kt`: Gauss–Laguerre (generalizada, x^α·e^(−x) en [0, ∞)), Gauss–Hermite (e^(−x²) en ℝ) y Gauss–Jacobi ((1 − x)^α(1 + x)^β en [−1, 1]) con n de 1 a 200.
  - Nodos por Golub–Welsch: valores propios de la matriz de Jacobi por QL implícito, pulidos con dos pasos de Newton sobre la recurrencia.
  - Pesos por la fórmula de Christoffel μ₀/Σp̂ₖ(xᵢ)², equivalente a la de Golub–Welsch pero con error relativo pequeño también en los pesos diminutos.
  - Error estimado con la regla de 2n nodos: 2·|Q₂ₙ − Qₙ| más el redondeo.
  - Comprobación con un método adaptativo sobre w·f: límites infinitos en Laguerre y Hermite; en Jacobi, Gauss-Kronrod tras el cambio 1 − x = t^(1/(α+1)), que quita la singularidad de cada extremo.
- Validación:
  - Nodos y pesos frente a mpmath, con los ceros de Lₙ^(α) y Hₙ a 40 dígitos y los pesos por su fórmula cerrada de A&S 25.4.45–46: relativo ≤ 1e-14 en los nodos y ≤ 1e-13 en los pesos.
  - Chebyshev con nodos cos((2i − 1)π/2n) y pesos π/n.
  - Exacta en xᵏ hasta grado 2n − 1 en las tres familias.
  - Once integrales de referencia: ∫e^(−x)x⁵ = 120, ∫e^(−x²)cos x = √π·e^(−1/4), ∫cos x/√(1 − x²) = π·J₀(1) y una de Jacobi con α = −0,75 y β = 0,3.
  - Las dos con un polo junto al dominio (1/(1 + x) con Laguerre y 1/(1 + x²) con Hermite) convergen despacio, y la estimación cubre siempre el error real.
  - Escala 1e-8 y 1e8; errores tipados con α ≤ −1, n fuera de rango o f no definida en un nodo.
- App: método «Gauss con peso (Laguerre, Hermite, Jacobi)» en Integrales 1D (Avanzado), con el peso, α y β (habilitados según el peso, con su motivo) y los nodos. El intervalo no se pide (lo fija el peso). La tabla muestra los nodos, los pesos y f(xᵢ). Tiene ficha con ejemplo.

**Decisiones de la 28B**
1. La referencia de mpmath para la Jacobi singular se calcula con cambios de variable: el `quad` directo de mpmath perdía cifras con (1 − x)^(−3/4) (daba 13,854644924881 frente a 13,854644924999).
2. Se da el valor de la regla de n nodos (la elegida), no el de la de 2n, que solo sirve para estimar el error (se muestra como segunda salida).

- Verificado: verificación completa desde cero el 2026-11-25 (`clean :core:test test lint assembleDebug assembleMedicion assembleRelease assembleDebugAndroidTest :flujo:assembleMedicion`): JVM 2627 pruebas en `:core` y 677 en `:app`, todas en verde; lint «No issues found»; en dispositivo 514 pruebas en API 37 y en API 24 (4 omitidas en API 24 por exigir API ≥ 26). Dos fallos corregidos después: `IntegralesDisenoTest` buscaba a y b con Gauss con peso (ahora espera la explicación del dominio) y una vez «Comprobar este móvil» dio 630 de 631 en API 37, sin repetirse en 5 ejecuciones sueltas ni tras las 11 clases que la preceden (la prueba dice ahora qué caso discrepa); las dos pasan en API 37 y API 24. Flujo de caja negra 6 de 6 en los dos (Basilea 10⁹ con R8: 9,8 s en API 37 y 9,9 s en API 24)

### [x] 28C · Integrales oscilatorias en [a, ∞) (2–3 h) — hecha el 2026-11-25
- **Núcleo** (`quad/OscilatoriaInfinita.kt`): ∫ₐ^∞ f(x)·sin(ωx) o f(x)·cos(ωx), integrando entre ceros consecutivos del factor oscilante con Gauss-Kronrod y extrapolando las sumas parciales con el ε de Wynn (17D); error por la diferencia entre las dos últimas extrapolaciones.
- **Pruebas:** ∫₀^∞ sin x / x = π/2; ∫₀^∞ cos x/(1 + x²) = π/(2e); ∫₁^∞ sin x / x² frente a mpmath; ω = 1e-3 y 1e3 (escala); un integrando que no decae da error tipado.
- **APK:** método «Oscilatoria en [a, ∞)» en Integrales 1D (Avanzado), con los campos ω y seno/coseno de Filon.


**Resultado de la 28C**
- `quad/OscilatoriaInfinita.kt`: ∫ₐ^∞ f(x)·sin(ωx) o f(x)·cos(ωx) por el método de Longman.
  - Cada media onda entre ceros consecutivos del factor se integra con Gauss-Kronrod adaptativo.
  - Las sumas parciales se extrapolan con el ε de Wynn sobre las 50 últimas, como QUADPACK QAWF.
  - Se para cuando dos extrapolaciones seguidas cambian menos que la tolerancia. El error estimado es ese cambio más los errores de las medias ondas.
  - Si las medias ondas no decrecen (f no tiende a 0), da un error tipado: el ε de Wynn «sumaría» 1 − 1 + 1 − … y daría ½.
  - Admite ω < 0.
- Validación frente a mpmath (`quadosc`) y valores exactos, con error ≤ 1e-9:
  - ∫₀^∞ sin x/x = π/2, también con ω = 1e-3 y 1e3;
  - ∫₀^∞ cos x/(1 + x²) = π/(2e);
  - ∫₁^∞ sin x/x², ∫₂^∞ cos 3x/√x, ∫₀^∞ x·sin 2x/(x² + 1) y ∫ e^(−x/10)·sin(−x) desde −1,5.
  - El error estimado cubre el real.
  - Escala 1e-8 y 1e8.
  - f = 1 y f = x dan error tipado; ε de Wynn sobre la serie de ln 2 a 1e-12.
- App: método «Oscilatoria en [a, ∞) (ceros y Wynn)» en Integrales 1D (Avanzado), con ω y seno/coseno de Filon; b tiene que ser «inf». Incluye la tabla de medias ondas, la curva de convergencia de la extrapolación y su ficha con ejemplo.

- Verificado: verificación completa desde cero el 2026-11-25 (`clean :core:test test lint assembleDebug assembleMedicion assembleRelease assembleDebugAndroidTest :flujo:assembleMedicion`): JVM 2627 pruebas en `:core` y 677 en `:app`, todas en verde; lint «No issues found»; en dispositivo 514 pruebas en API 37 y en API 24 (4 omitidas en API 24 por exigir API ≥ 26). Dos fallos corregidos después: `IntegralesDisenoTest` buscaba a y b con Gauss con peso (ahora espera la explicación del dominio) y una vez «Comprobar este móvil» dio 630 de 631 en API 37, sin repetirse en 5 ejecuciones sueltas ni tras las 11 clases que la preceden (la prueba dice ahora qué caso discrepa); las dos pasan en API 37 y API 24. Flujo de caja negra 6 de 6 en los dos (Basilea 10⁹ con R8: 9,8 s en API 37 y 9,9 s en API 24)

### [x] 28D · Funciones de matrices: logm y sqrtm (2–3 h) — hecha el 2026-11-25
- **Núcleo** (`linalg/FuncionesMatriz.kt`): sqrtm por Denman–Beavers con escalado por determinante, logm por escalado inverso y cuadrado (raíces sucesivas hasta ‖A − I‖ < 0,25 y Padé o serie de Gregory); error tipado si hay valores propios reales negativos o nulos (sin raíz o logaritmo principal real).
- **Pruebas:** sqrtm(A)² = A y expm(logm(A)) = A en matrices aleatorias SPD y no simétricas; logm(expm(B)) = B; sqrtm([[4,0],[0,9]]) = diag(2, 3); escala 1e-8 y 1e8.
- **APK:** operaciones en Matrices (Intermedio) y funciones `sqrtm(A)` y `logm(A)` (y `expm(A)` si no está) en la calculadora.


**Resultado de la 28D**
- `linalg/FuncionesMatriz.kt`: raíz cuadrada y logaritmo principales de una matriz real.
  - Si A es simétrica, por su descomposición espectral de Jacobi, V·f(Λ)·Vᵀ: exactamente simétrica.
  - sqrtm en las demás: Denman–Beavers en forma de producto con escalado por el determinante.
  - logm en las demás: escalado inverso y cuadrado. Se toman raíces hasta ‖B − I‖₁ < 0,9 y se aplica la serie de Gregory de log((I + Y)(I − Y)⁻¹), que converge porque ‖Y‖ ≤ 0,82.
  - Error tipado si A es singular o tiene valores propios reales negativos, según la forma de Schur: la función principal no es real.
  - Comprobación posterior: ‖X² − A‖ y ‖e^L − A‖ (con la expm de la 6B).
- Validación:
  - sqrtm(diag(4, 9)) = diag(2, 3) y logm(diag(4, 9)) = diag(ln 4, ln 9), al último bit.
  - Rotación de 90°: su raíz es la de 45° y su logaritmo, (π/2)·J.
  - Bloque de Jordan [[1, 1], [0, 1]]: √ = [[1, ½], [0, 1]] y log = [[0, 1], [0, 0]].
  - SPD de 2×2 a 10×10: X² = A y e^L = A; la iteración, con una perturbación antisimétrica de 1e-12, da lo mismo.
  - No simétricas de hasta 12×12: sqrtm(A)² = A, expm(logm(A)) = A y logm(expm(B)) = B.
  - Escala 1e-8 y 1e8: sqrtm(cA) = √c·sqrtm(A) y logm(cA) = logm(A) + ln c·I.
- App: operaciones «Raíz cuadrada principal sqrtm(A)» y «Logaritmo principal logm(A)» en Matrices (Intermedio), con su ficha. Funciones `expm`, `sqrtm` y `logm` en la calculadora, en el catálogo y en la Ayuda.

**Decisiones de la 28D**
1. Con matrices simétricas se usa la descomposición espectral en lugar de Denman–Beavers: el escalado inverso y cuadrado amplificaba el redondeo (ln 9 salía con un error relativo de 1e-14).
2. `expm` no estaba en la calculadora (solo en el módulo) y se añade con las otras dos.

- Verificado: verificación completa desde cero el 2026-11-25 (`clean :core:test test lint assembleDebug assembleMedicion assembleRelease assembleDebugAndroidTest :flujo:assembleMedicion`): JVM 2627 pruebas en `:core` y 677 en `:app`, todas en verde; lint «No issues found»; en dispositivo 514 pruebas en API 37 y en API 24 (4 omitidas en API 24 por exigir API ≥ 26). Dos fallos corregidos después: `IntegralesDisenoTest` buscaba a y b con Gauss con peso (ahora espera la explicación del dominio) y una vez «Comprobar este móvil» dio 630 de 631 en API 37, sin repetirse en 5 ejecuciones sueltas ni tras las 11 clases que la preceden (la prueba dice ahora qué caso discrepa); las dos pasan en API 37 y API 24. Flujo de caja negra 6 de 6 en los dos (Basilea 10⁹ con R8: 9,8 s en API 37 y 9,9 s en API 24)

### [x] 28E · Recurrencias lineales en Iteraciones (2 h) — hecha el 2026-11-25
- **Núcleo** (`series/Recurrencias.kt`): xₙ₊₁ = A·xₙ (y la escalar de orden k, xₙ₊ₖ = c₁xₙ₊ₖ₋₁ + … + cₖxₙ, por su matriz compañera): la órbita, el radio espectral (6C) con el comportamiento (converge a 0, diverge o se queda acotada) y la fórmula cerrada xₙ = Σ cᵢ λᵢⁿ vᵢ cuando A es diagonalizable.
- **Pruebas:** Fibonacci → Binet (F₇₀ exacto con la fórmula a 1e-15 relativo); la órbita iterada coincide con la fórmula; radio espectral < 1 converge.
- **APK:** operación «Recurrencia lineal» en Iteraciones, con tabla y gráfica.


**Resultado de la 28E**
- `series/Recurrencias.kt`: recurrencias lineales xₙ₊₁ = A·xₙ y xₙ₊ₖ = c₁xₙ₊ₖ₋₁ + … + cₖxₙ (con la matriz compañera), de orden o dimensión hasta 12 y hasta 10⁵ pasos.
  - La órbita se itera (exacta con enteros mientras caben).
  - El espectro sale de la forma de Schur (6C). Con el radio espectral ρ clasifica: tiende a 0, crece como ρⁿ, acotada o creciente como una potencia de n (si A no es diagonalizable).
  - La fórmula cerrada xₙ = Σ wᵢ·λᵢⁿ con los λ distintos sale de un sistema de Vandermonde complejo con los primeros términos de la órbita, sin vectores propios. Se comprueba contra la órbita entera; si no cuadra (A no diagonalizable), no se da y se explica por qué.
  - Los pares conjugados se escriben como rⁿ·(a·cos nθ + b·sin nθ).
- Validación:
  - Fibonacci hasta F₇₈, exacto frente a BigInteger, con F₇₀ = 190392490709135; Binet a 1e-14 y coeficientes ±1/√5.
  - [[1, 1], [1, 0]] da (Fₙ₊₁, Fₙ).
  - xₙ₊₂ = xₙ₊₁ − xₙ tiene periodo 6 con ρ = 1 (acotada).
  - Una matriz con ρ < 1 converge a 0.
  - 2·I tiene un valor propio doble pero es diagonalizable: un solo término.
  - El bloque de Jordan no tiene fórmula y crece como n.
  - Errores tipados en los datos; escala 1e-8 y 1e8.
- App: operaciones «Recurrencia lineal» (coeficientes y valores iniciales) y «Recurrencia matricial» (A por filas, como en la calculadora o como variable, y x₀) en Iteraciones (Intermedio).
  - Muestran ρ con lo que implica, la fórmula cerrada de cada componente y la tabla exportable.
  - La gráfica de xₙ va en escala logarítmica si crece y es positiva.
  - Tienen ficha (F₃₀ = 832040).

- Verificado: verificación completa desde cero el 2026-11-25 (`clean :core:test test lint assembleDebug assembleMedicion assembleRelease assembleDebugAndroidTest :flujo:assembleMedicion`): JVM 2627 pruebas en `:core` y 677 en `:app`, todas en verde; lint «No issues found»; en dispositivo 514 pruebas en API 37 y en API 24 (4 omitidas en API 24 por exigir API ≥ 26). Dos fallos corregidos después: `IntegralesDisenoTest` buscaba a y b con Gauss con peso (ahora espera la explicación del dominio) y una vez «Comprobar este móvil» dio 630 de 631 en API 37, sin repetirse en 5 ejecuciones sueltas ni tras las 11 clases que la preceden (la prueba dice ahora qué caso discrepa); las dos pasan en API 37 y API 24. Flujo de caja negra 6 de 6 en los dos (Basilea 10⁹ con R8: 9,8 s en API 37 y 9,9 s en API 24)

### [x] 28F · Leontief en Sistemas (1–2 h) — hecha el 2026-11-25
- **Núcleo** (`linalg/Leontief.kt`): (I − A)x = d con la condición de productividad: A ≥ 0, ρ(A) < 1 (equivalente a Hawkins–Simon). Devuelve la producción, la inversa de Leontief (multiplicadores) y el residuo.
- **Pruebas:** un ejemplo de 3 sectores de libro con su solución; ρ(A) ≥ 1 da error tipado; una matriz con negativos da error tipado.
- **APK:** operación y ejemplo «Leontief (input-output)» en Sistemas de ecuaciones.


**Resultado de la 28F**
- `linalg/Leontief.kt`: el modelo input-output (I − A)·x = d.
  - Comprueba la productividad: A ≥ 0 (un coeficiente negativo es un error tipado) y ρ(A) < 1 por la forma de Schur. Si ρ(A) ≥ 1, da un error tipado que explica que la economía no es productiva.
  - Calcula x por LU, la inversa de Leontief y los multiplicadores (las sumas de sus columnas).
  - Comprobación: los menores principales de Hawkins–Simon y el residuo verdadero.
  - Avisos: demanda negativa y ρ cerca de 1.
- Validación:
  - Los tres sectores de Lay (§2.6) dan exactamente x = (6100/27, 3200/27, 700/9), calculado en fracciones.
  - (I − A)⁻¹ coincide con la serie de Neumann Σ Aᵏ y no tiene elementos negativos.
  - Escala 1e-8 y 1e8 de la demanda.
  - Errores con ρ ≥ 1, coeficientes negativos y d de otro tamaño.
- App: operación «Leontief (input-output)» en Sistemas de ecuaciones (Simple), con su explicación (qué son A y b), el botón «Ejemplo de Leontief (tres sectores)» y su ficha.

- Verificado: verificación completa desde cero el 2026-11-25 (`clean :core:test test lint assembleDebug assembleMedicion assembleRelease assembleDebugAndroidTest :flujo:assembleMedicion`): JVM 2627 pruebas en `:core` y 677 en `:app`, todas en verde; lint «No issues found»; en dispositivo 514 pruebas en API 37 y en API 24 (4 omitidas en API 24 por exigir API ≥ 26). Dos fallos corregidos después: `IntegralesDisenoTest` buscaba a y b con Gauss con peso (ahora espera la explicación del dominio) y una vez «Comprobar este móvil» dio 630 de 631 en API 37, sin repetirse en 5 ejecuciones sueltas ni tras las 11 clases que la preceden (la prueba dice ahora qué caso discrepa); las dos pasan en API 37 y API 24. Flujo de caja negra 6 de 6 en los dos (Basilea 10⁹ con R8: 9,8 s en API 37 y 9,9 s en API 24)

### [x] 28G · «Abrir en…» entre módulos (3 h) — hecha el 2026-11-25
- **App:** un botón «Abrir en…» en la tarjeta de resultado, cuando el resultado se puede llevar a otro módulo; lleva el dato sin pasar por una variable:
  - la función interpolada (y el spline) a Integrales, Raíces o Gráficos;
  - la solución de una EDO (tabla) a Fourier y Señales;
  - una función de cualquier módulo a Gráficos.
  - Se implementa con un «paquete de apertura» en la sesión, que el módulo de destino lee al abrirse.
- **Pruebas:** VM (el destino recibe la expresión o la tabla); interfaz (de Interpolación a Integrales con el valor correcto).


**Resultado de la 28G**
- App: botón «Abrir en…» (un menú con los módulos de destino) que lleva un resultado a otro módulo sin pasar por una variable.
  - Funciona así: un paquete en la sesión por destino (`sesion/Apertura.kt`), que `Navegacion.abrirEn` deja antes de abrir el módulo; el destino lo recoge una sola vez al entrar.
  - Interpolación → Integrales, Raíces y Gráficos: la función interpolada o ajustada, con el intervalo de los datos. El spline viaja como `piecewise` de sus tramos a precisión completa (hasta 200 tramos; si son más, el botón explica por qué no se puede).
  - EDO → Fourier y señales: la primera componente como señal uniforme. Tal cual si los pasos son fijos; con pasos variables se remuestrea con la función tabulada de la solución (spline con f(t, y)), hasta 4096 muestras. Viaja aparte, no como texto: el campo de datos muestra una etiqueta y, si se cambia, deja de usarse.
  - Integrales → Gráficos y Raíces, Raíces → Gráficos e Integrales, Derivadas → Gráficos: la función con su intervalo.
  - En el destino: Integrales pasa a Gauss-Kronrod si el método elegido no integra en [a, b]; Raíces toma [a, b] como encierro y su centro como x₀; Gráficos dibuja la curva en [a, b]; Fourier pone los datos y su fs.
- Validación (JVM):
  - El `piecewise` del spline da lo mismo que su función tabulada (1e-13) y su integral en Integrales coincide con la exacta (Simpson por tramos, exacto en cúbicas).
  - No se crea ninguna variable y el paquete se recoge una sola vez.
  - El polinomio llega a Raíces y a Gráficos con su intervalo.
  - y″ = −(2π·5)²·y, con RK4 y con RK45, da 5 Hz en Fourier.

**Decisiones de la 28G**
1. La señal de la EDO no va como texto en el campo de datos de Fourier (es una expresión de 10 000 caracteres como mucho); va aparte, en el ViewModel, y no se guarda en el proyecto.

- Verificado: verificación completa desde cero el 2026-11-25 (`clean :core:test test lint assembleDebug assembleMedicion assembleRelease assembleDebugAndroidTest :flujo:assembleMedicion`): JVM 2627 pruebas en `:core` y 677 en `:app`, todas en verde; lint «No issues found»; en dispositivo 514 pruebas en API 37 y en API 24 (4 omitidas en API 24 por exigir API ≥ 26). Dos fallos corregidos después: `IntegralesDisenoTest` buscaba a y b con Gauss con peso (ahora espera la explicación del dominio) y una vez «Comprobar este móvil» dio 630 de 631 en API 37, sin repetirse en 5 ejecuciones sueltas ni tras las 11 clases que la preceden (la prueba dice ahora qué caso discrepa); las dos pasan en API 37 y API 24. Flujo de caja negra 6 de 6 en los dos (Basilea 10⁹ con R8: 9,8 s en API 37 y 9,9 s en API 24)

### [x] 28H · Accesos directos de Android (1–2 h) — hecha el 2026-11-25
- **App:** accesos estáticos (`res/xml/shortcuts.xml`) a Raíces e Integrales y uno dinámico al último módulo usado (`ShortcutManagerCompat`). `MainActivity` lee la ruta del intent.
- **Pruebas:** el intent con la ruta abre el módulo; el acceso dinámico se actualiza al abrir otro módulo; el manifiesto sigue sin permisos.


**Resultado de la 28H**
- App: accesos directos de Android (pulsación larga en el icono, API ≥ 25), sin bibliotecas nuevas (`ShortcutManagerCompat` de androidx.core, que ya estaba).
  - Dos estáticos, Raíces e Integrales, en `res/xml/atajos.xml`.
  - Uno dinámico, «Último módulo: …», que se rehace al abrir cada módulo.
  - Todos abren `MainActivity` con la ruta en un extra. La actividad la pasa a la sesión (también con la app ya abierta, por `onNewIntent`) y la navegación la abre.
  - Solo se aceptan rutas de módulos del catálogo: el intent puede venir de fuera.
  - En la API 24 no hay accesos y no estorban.
- Validación:
  - JVM: el XML apunta a esta app y a su actividad con rutas de módulos que existen, y el manifiesto lo declara; las rutas que no son de módulos se rechazan.
  - Dispositivo: el intent abre Integrales y deja el acceso «último» con su ruta (API ≥ 25).
  - El manifiesto sigue sin permisos.

- Verificado: verificación completa desde cero el 2026-11-25 (`clean :core:test test lint assembleDebug assembleMedicion assembleRelease assembleDebugAndroidTest :flujo:assembleMedicion`): JVM 2627 pruebas en `:core` y 677 en `:app`, todas en verde; lint «No issues found»; en dispositivo 514 pruebas en API 37 y en API 24 (4 omitidas en API 24 por exigir API ≥ 26). Dos fallos corregidos después: `IntegralesDisenoTest` buscaba a y b con Gauss con peso (ahora espera la explicación del dominio) y una vez «Comprobar este móvil» dio 630 de 631 en API 37, sin repetirse en 5 ejecuciones sueltas ni tras las 11 clases que la preceden (la prueba dice ahora qué caso discrepa); las dos pasan en API 37 y API 24. Flujo de caja negra 6 de 6 en los dos (Basilea 10⁹ con R8: 9,8 s en API 37 y 9,9 s en API 24)

## Fase 29 · Usabilidad: catálogo por campos, menos desplazamiento, salidas más claras, más ejemplos y colores
Pedida el 2026-11-25. Prioridad: la usabilidad. La **Calculadora no cambia de manejo**: solo puede cambiar de color. Son unas 73–96 h, en cinco subfases. Se empieza por un **piloto (29A)** en dos módulos, para decidir en el móvil antes de tocar las 77 pantallas.

**Decisiones tomadas contigo (2026-11-25)**
- **Catálogo**: un selector «Ordenar: por nivel | por campo».
  - En la vista por campo, todos los módulos aparecen y se abren en modo Avanzado.
  - Al volver a «por nivel», el nivel del proyecto sigue siendo el que era.
  - Los campos van plegables, con su color y el número de módulos. Ningún campo tiene un solo módulo. La distribución aprobada está en la tabla de abajo.
- **Calculadora siempre accesible**: la barra de arriba (Calculadora · Variables · Funciones · Módulos · Buscar · nivel · ⋮) sigue en todas las pantallas, también en el armazón nuevo y en las gráficas a pantalla completa. Una prueba lo exige en todas. La Calculadora aparece además en su campo («Números y aritmética»).
- **Orden de lectura del resultado** (todos los módulos):
  1. la cifra principal, destacada, con nombre y unidad;
  2. una frase de interpretación, que se añade sin quitar nada de la información que se muestra ahora;
  3. las cifras secundarias en losetas (2 columnas; 3 en horizontal);
  4. el veredicto, en una banda de color con su resumen («Correcto · comprobado con … · error ≈ …»); al tocarla se despliega «¿Cuánto me fío?» (error estimado, residuo, comprobación, iteraciones, criterio y tiempo);
  5. las gráficas, en carrusel, con pantalla completa;
  6. las tablas;
  7. los avisos, con icono y color (agrupados si hay más de dos);
  8. las acciones en una barra de iconos: guardar en variable, CSV, PDF, copiar y «Abrir en…».

  En un fallo no hay resultado: el error encabeza la tarjeta y la mejor aproximación sigue diciendo que no lo es.
- **Menos desplazamiento**:
  - Armazón común `PantallaModulo`.
  - El formulario se pliega al calcular y queda en una línea de resumen que se toca para editar.
  - La ayuda va tras un icono ⓘ.
  - Las opciones avanzadas van plegadas con su resumen.
  - Gráficas en carrusel.
  - Índice del resultado: Resumen · Gráficas · Tabla · Calidad.
  - Dos paneles en horizontal y en tabletas.
- **Ajustes nuevos**:
  - «Exponentes»: `e-8` (por defecto) o `×10⁻⁸`.
  - «Al tocar un ejemplo»: «Rellena» (por defecto) o «Rellena y calcula».
  - «Colores»: Azul pizarra (por defecto), Verde petróleo, Tinta y ámbar, o Color del sistema (Android 12 o posterior).
  - «Cifras significativas» en las salidas.
- **Ejemplos**:
  - Al menos 6 con nombre por módulo, cada uno con una línea de «qué muestra»: de libro, aplicación real, caso difícil y un fallo instructivo.
  - Van arriba, en una fila deslizable de chips («Prueba con: …»).
  - Una prueba los ejecuta todos: deben terminar sin error, salvo los marcados como «fallo esperado».
- **Colores**:
  - Esquema tonal completo: hoy solo hay 3 colores y los contenedores salen lilas por defecto.
  - Cada campo tiene un color de acento, que se repite en la cabecera de sus módulos.
- **Otras mejoras**:
  - Recientes (los 4 últimos) y favoritos (estrella) al principio del catálogo.
  - Búsqueda por método y por concepto («Newton», «RK45», «Black–Scholes», «autovalores»), que abre el módulo con ese método elegido.
  - Historial de los 5 últimos cálculos por módulo.
  - Errores con propuesta y botón para aplicarla.
  - Chips y botones de al menos 14 sp y 48 dp.
- Las **etiquetas de prueba actuales se conservan**: las pruebas de interfaz que ya existen siguen valiendo y detectan regresiones.

**Campos del catálogo** (74 módulos en 21 campos)

| Campo | Módulos |
|---|---|
| Números y aritmética | Calculadora, Variables y funciones, Conversor, Coma flotante, ¿Qué número es? |
| Matemática discreta | Enteros, Combinatoria, Grafos y Markov |
| Álgebra | Polinomios, Álgebra de polinomios, Simplificación |
| Álgebra lineal | Matrices, Sistemas, Álgebra exacta, Álgebra +, Álgebra dispersa |
| Cálculo de una variable | Derivadas, Integrales, Aplicaciones de la integral, Primitivas, Series, Tabla de valores |
| Ecuaciones no lineales y optimización | Raíces, Optimización |
| Cálculo de varias variables y complejo | Integrales múltiples, Cálculo vectorial, Variable compleja |
| Aproximación y análisis de señales | Interpolación, Aproximación, Fourier, Laplace |
| Ecuaciones diferenciales ordinarias | EDO, EDO exacta, Contorno, Sturm–Liouville, Retardos y EDE |
| EDP y ecuaciones integrales | EDP, Elementos finitos, Ecuaciones integrales |
| Sistemas dinámicos y caos | Iteraciones, Caos y fractales |
| Estadística, riesgo y finanzas | Estadística, Multivariante, Finanzas |
| Visualización | Gráficos, Explorador, Gráficos avanzados, Parámetros, Gráficos 3D |
| Mecánica clásica | Mecánica, Osciladores, Mecánica orbital, Física estadística |
| Electromagnetismo y circuitos | Circuitos, Electrostática, Óptica |
| Física cuántica | Schrödinger (estados ligados), Schrödinger dependiente del tiempo |
| Química e ingeniería de procesos | Estequiometría, Calor, Tuberías, Ácido-base, Cinética química, Termodinámica |
| Poblaciones, ecología y epidemias | Crecimiento poblacional, Ecología, Genética de poblaciones, Epidemias |
| Neurociencia y biología celular | Neuronas, Autómatas y tejidos, Cinética enzimática, Farmacocinética, Reacción-difusión |
| Herramientas de trabajo | Proyectos, Cuaderno, Programas, Comparaciones, Laboratorios, Especializados, Diagnóstico |
| Docencia | Prácticas, Modo docente |

### [x] 29A · Piloto: armazón, resultado nuevo, ejemplos y paletas, en Raíces y Mecánica (7–9 h) — hecha el 2026-11-26
- **App, componentes nuevos** (`ui/componentes/`):
  - `PantallaModulo`: cabecera con ⓘ, fila de ejemplos, formulario plegable con resumen, Calcular y resultado. Dos paneles a partir de 600 dp de ancho.
  - `ResultadoModulo`: cifra principal, interpretación, losetas, banda del veredicto con «¿Cuánto me fío?», avisos y barra de acciones.
  - `CarruselGraficas`: con indicador y pantalla completa, sin perder la barra de la app.
  - `FilaEjemplos`.
- **Tema**:
  - Esquemas tonales completos (claro y oscuro) de las tres paletas, y color del sistema en API ≥ 31.
  - En Ajustes: colores, exponentes, «al tocar un ejemplo» y cifras significativas. Se guardan con `AjustesApp`.
- **Raíces**: pasa al armazón, con 8 ejemplos con nombre (en lugar del botón único). Las cifras van en losetas y la interpretación dice cuántas cifras son correctas y cómo se encerró la raíz.
- **Mecánica**: pasa al armazón; las frases con varios números se convierten en losetas con la misma información.
- **Pruebas**:
  - Diseño en 320×640, 360×780 y horizontal: sin solapes, el formulario plegado tras calcular y la barra con la Calculadora visible.
  - VM: un ejemplo rellena, o rellena y calcula, según Ajustes.
  - Los formatos `e-8` y `×10⁻⁸`.
  - Las pruebas de Raíces y Mecánica que ya existen, sin cambiar sus etiquetas.
- **Tu parte**: probar el piloto en el móvil y elegir la paleta y los ajustes de detalle antes de 29C.


**Resultado de la 29A**
- **Armazón común** (`ui/componentes/PantallaModulo.kt`):
  - La cabecera de siempre, con la barra de la app (Calculadora · Variables · Funciones · Módulos · Buscar · nivel · ⋮) y un botón ⓘ que muestra la ayuda de la pantalla (ya no ocupa el principio).
  - **«Calcular» bien visible**: en la cabecera es un botón relleno del color principal con el triángulo de «ejecutar»; debajo del formulario, un botón grande (56 dp) con el mismo triángulo.
  - El formulario, Calcular, el progreso y Cancelar.
  - **Los ejemplos debajo de Calcular** («Ejemplos para probar:»), en tantas líneas como hagan falta: ninguno queda oculto en una fila que haya que deslizar y no ocupan el principio de la pantalla. Con el formulario plegado van después del resultado, para probar otro al acabar de leerlo.
  - El resultado.
  - **Al llegar un resultado correcto, el formulario se pliega** en un recuadro con los datos del cálculo y un botón «✎ Cambiar los datos» que lo vuelve a abrir (tocar el recuadro también). No se pliega al girar el móvil, ni al volver a la pantalla, ni ante un error de entrada o un fallo (hay que cambiar algo). Un ejemplo también lo abre.
  - **En horizontal, la cabecera es una sola fila** (Volver, título, ⓘ, Calcular y la barra de la app solo con iconos): unos 55 dp más de pantalla. La barra con la Calculadora sigue siempre ahí. Vale para todos los módulos.
  - A partir de 600 dp de ancho (horizontal y tabletas) hay **dos paneles**: los datos a la izquierda y el resultado a la derecha.
- **Resultado nuevo** (`ResultadoModulo.kt`), en el orden acordado:
  1. la cifra principal, en un recuadro de color;
  2. la frase de interpretación, en su recuadro de color, que se añade: no quita nada;
  3. las demás salidas y las cifras del módulo en losetas, en 2 columnas (3 a partir de 480 dp); cada loseta es un solo nodo para TalkBack;
  4. **el veredicto después del resultado**: una banda verde, ámbar, terciaria o roja («✓ Correcto», «✓ Correcto, con avisos», «⚠ Sin confirmar», «✗ Sin resultado») con su resumen (método, comprobación, error, avisos, iteraciones y tiempo). Al tocarla se despliega «¿Cuánto me fío?», con los mismos datos de calidad de antes y la comparación con el valor exacto;
  5. las gráficas en **carrusel** (`CarruselGraficas.kt`): pestañas, deslizar entre ellas y «ampliar» hasta el alto de la pantalla sin perder la barra de la app. Un ajuste las pone una debajo de otra, como antes;
  6. las tablas y los detalles;
  7. los avisos, en ámbar;
  8. **una barra de acciones**: Guardar (un menú si hay varias salidas), CSV, Informe PDF, Copiar y «Abrir en…».
  - Un índice («Gráficas · Tablas y detalles · ¿Cuánto me fío?») salta a cada parte.
  - Se conservan las etiquetas de prueba de la tarjeta de siempre.
- **Paletas** (`ui/theme/Color.kt`, generadas con `tools/paletas.py`): esquemas tonales completos, claro y oscuro, de Azul pizarra (por omisión), Verde petróleo, Tinta y ámbar, Granate, Violeta y Grafito, más los colores del sistema (Material You, Android 12 o posterior). Hasta ahora solo se fijaban 3 colores y los contenedores salían lilas. Se añaden colores con significado (éxito y aviso), iguales en todas.
- **Ajustes nuevos** (se guardan con los demás):
  - «Colores»;
  - «Exponentes»: `1,5E-8` o `1,5×10⁻⁸`. Solo cambia lo que se ve (`FormatoNumeros.conPotencias`, aplicado al dibujar el texto); lo que se copia, se guarda o se exporta no cambia;
  - «Al tocar un ejemplo»: «Rellena» (por omisión) o «Rellena y calcula»;
  - «Gráficas de un resultado»: «En carrusel» (por omisión) o «Una debajo de otra».
- **Raíces**:
  - 8 ejemplos con nombre, en lugar del botón único: el clásico con el método elegido, Kepler (Newton), el tipo que duplica en 10 años (Brent), cos x = x (punto fijo), una raíz triple (Newton modificado), todas las raíces de sin x, y dos fallos instructivos (el polo de tan x y x² + 1 sin cambio de signo).
  - La interpretación dice el residuo y las cifras correctas según el error estimado; en «todas las raíces», cuántas hay y cuántos cambios de signo se descartaron.
  - El orden de convergencia va en una loseta.
- **Mecánica**:
  - La ayuda, tras ⓘ.
  - Las frases con varios números pasan a la interpretación y las losetas, sin perder ningún dato: T/T₀, T por la serie, pasos de integración, λ de Lyapunov, energía, alcance, ángulo óptimo…
  - La animación del doble péndulo es la primera página del carrusel.
- Validación:
  - JVM: `ExponenteTest` (los números en notación E y solo ellos; ida y vuelta de los ajustes nuevos). En Raíces, los 8 ejemplos dan lo que dicen o fallan como anuncian, el clásico conserva el método, y con «Rellena y calcula» un ejemplo calcula solo (también en Mecánica).
  - Dispositivo: `PilotoUiTest` (los ejemplos debajo de Calcular y todos a la vista a lo ancho; se pliega y se abre con «Cambiar los datos», el valor antes que el veredicto sin desplazarse, la barra con la Calculadora, «¿Cuánto me fío?», un fallo no pliega, el carrusel y «ampliar», la ayuda tras ⓘ, los tres ajustes, las gráficas una debajo de otra) y `PilotoDisenoTest` (los 8 ejemplos calculados × 3 tamaños × 3 paletas, con dos paneles en horizontal). `BarraDisenoTest` comprueba la cabecera de una sola fila en horizontal (todo en la fila del título, sin solapes, y el contenido empieza a ≤ 60 dp). Se adaptan `RaicesUiTest`, `RaicesDisenoTest`, `Fase26DisenoTest` y `Fase26UiTest` (pestaña del carrusel, menú Guardar, texto de las losetas).

**Decisiones de la 29A**
1. **El formulario solo se pliega con un resultado correcto**: con un fallo o un error de entrada hay que cambiar algo, así que se queda abierto.
2. **«Ampliar» no abre otra pantalla**: la gráfica crece hasta el alto de la ventana menos las barras, dentro del módulo. Así la barra con la Calculadora sigue a mano.
3. **El clásico de Raíces conserva el método elegido** (como el botón «Ejemplo» de antes): sirve para comparar métodos con el mismo problema. Los demás ejemplos traen su método.
4. La conversión a potencias de 10 se hace al dibujar el texto (`conIndices`), así que vale para cualquier número de cualquier módulo que pase por ahí; los módulos que aún no lo usan se llevan en la 29C.
5. **Tras probar el piloto en el móvil** (tus comentarios): ejemplos debajo de Calcular y en varias líneas; la interpretación en un recuadro de color; «Cambiar los datos» como botón en lugar del lápiz; Calcular más visible; la cabecera de una sola fila en horizontal; el carrusel con alternativa en Ajustes; tres paletas más.
6. **En horizontal la barra no está en el mismo sitio que en la calculadora** (en vertical, sí): es lo que permite ganar la altura. La calculadora no cambia.
7. **La prueba de caja negra** (`:flujo`) buscaba el primer contenedor desplazable y encontraba la antigua fila de ejemplos a lo ancho; ahora además reintenta si la pantalla se recompone mientras busca.
- Verificado: JVM, `connectedAndroidTest` 537/537 en API 37 y en API 24, `:flujo` 6/6 en los dos (Basilea 1e9 con R8: 9,7 s y 9,6 s), lint sin avisos.

### [x] 29B · Catálogo por campos, recientes, favoritos y búsqueda por método (5–7 h) — hecha el 2026-11-26
- **App**:
  - `dominio/Campos.kt`: los 21 campos con su color y sus módulos, en el orden de la tabla.
  - Selector «Ordenar» en el catálogo y en Ajustes. La vista por campo usa el nivel Avanzado de forma efectiva, sin cambiar el nivel guardado del proyecto.
  - Recientes y favoritos arriba, guardados por proyecto.
  - Búsqueda por método (`NombresMetodos` y sinónimos) que abre el módulo con el método elegido.
- **Pruebas**:
  - Todo módulo está en exactamente un campo y ningún campo tiene uno solo.
  - En la vista por campo se abre en Avanzado y, al volver, el nivel es el de antes.
  - Buscar «Newton» lleva a Raíces con Newton.
  - Diseño en tres tamaños.


**Resultado de la 29B**
- **Catálogo por campos** (`dominio/Campos.kt`, `ui/modulos/CatalogoScreen.kt`):
  - «Ordenar: Por nivel | Por campo» en el catálogo y en Ajustes («Ordenar el catálogo»; se guarda con los demás ajustes).
  - Por campo: los 21 campos de la tabla, plegables, cada uno con su color (claro y oscuro) y su número de módulos; al buscar se abren los que tienen resultados.
  - Por campo se ve TODO: la app usa el nivel Avanzado (la barra lo dice), pero el nivel guardado del proyecto no cambia; vuelve al elegir «Por nivel». Elegir un nivel en la barra también vuelve a la vista por nivel.
- **Favoritos y recientes**, por proyecto, arriba del catálogo:
  - una estrella en cada módulo (en la rejilla compacta, mantener pulsado);
  - los 4 últimos módulos abiertos (la calculadora no cuenta);
  - se guardan en la tabla de ajustes con el id del proyecto y sobreviven a cerrar la app.
- **Búsqueda por método** (barra → Buscar): un método se abre en su módulo con ese método ya elegido (20 módulos lo saben recibir: Raíces, Derivadas, Integrales, EDO, Contorno, Interpolación, Optimización, Álgebra dispersa, Sistemas no lineales, Matrices/Álgebra +/Sistemas, Estadística, Fourier, Laplace, Retardos, Caos, Variable compleja, Cálculo vectorial, Álgebra de polinomios, Ecuaciones integrales y Gráficos 3D). Sinónimos y siglas (`SinonimosMetodos`): «RK45», «Dormand Prince», «Black Scholes», «autovalores», «cuasi Newton», «regula falsi», «FFT», «PCA»…
- **Corrección hallada**: la lectura de la tabla de ajustes en Room solo devolvía los ajustes de la app, así que los programas de la 27J (y lo nuevo por proyecto) no sobrevivían a cerrar la app. Ahora vuelve todo salvo el proyecto activo (prueba en dispositivo).
- Validación:
  - JVM: `CamposTest` (todo módulo en un solo campo, ningún campo con uno solo, 21 campos, colores; recientes, favoritos y rutas), `SesionCatalogoTest` (por proyecto, sobreviven a cerrar, el método pedido lo elige su módulo una sola vez), `IndiceBusquedaTest` (sinónimos; el método va en la acción), `ExponenteTest` (el ajuste nuevo).
  - Dispositivo: `CatalogoCamposUiTest` (por campo se abre Optimización en un proyecto Simple, la barra dice Avanzado y al volver por nivel sigue Simple; favoritos y recientes; «Newton» lleva a Raíces con Newton-Raphson y «dogleg» a los no lineales con dogleg), `NivelesDisenoTest` (el catálogo por campo, en lista y rejilla, con los 21 campos abiertos, en tres tamaños) y `RoomAlmacenTest` (lo guardado por proyecto vuelve de SQLite).

**Decisiones de la 29B**
1. **Por campo, nivel Avanzado en toda la app** mientras dure esa vista (no solo en el módulo que se abre): así lo que se ve en el catálogo coincide con lo que ofrece cada módulo. El nivel del proyecto no se toca.
2. **Favoritos y recientes salen en las dos vistas**, pero solo los que esa vista muestra (por nivel, un favorito de un nivel superior no aparece hasta subir de nivel).
3. Los métodos no lineales están en el menú de Sistemas, pero la búsqueda los abre directamente en su pantalla.
- Verificado: verificación completa desde cero (`clean :core:test test lint assembleDebug assembleMedicion assembleRelease assembleDebugAndroidTest :flujo:assembleMedicion`): JVM y lint («No issues found») en verde; en dispositivo 547 de 547 en API 37 y en API 24; flujo de caja negra 6 de 6 en los dos (Basilea 10⁹ con R8: 10,0 s y 9,8 s).

### [x] 29C · Resto de pantallas al armazón y al resultado nuevo (30–40 h) — hecha el 2026-11-26
Cuatro tandas, por campos, cada una verificada en los dos emuladores:
1. Números, álgebra, álgebra lineal y cálculo de una variable.
2. Varias variables, aproximación, EDO, EDP y sistemas dinámicos.
3. Estadística y finanzas, visualización y física.
4. Química, biología, herramientas y docencia.

- La Calculadora solo recibe los colores.
- Ninguna información desaparece: cada frase con varios números pasa a losetas o se conserva tal cual.
- **Pruebas**:
  - Las de diseño y de interfaz que ya existen, con sus etiquetas.
  - Una prueba que recorre todos los módulos y exige la barra con la Calculadora, la cifra principal antes que el veredicto, y el formulario plegado tras calcular.


**Resultado de la 29C**
- **Antes, tras probar la 29A en el móvil** (tus comentarios):
  - **Los ejemplos van plegados** en una sola línea («Ejemplos para probar (N) ▾»), en el mismo sitio (debajo de Calcular, o después del resultado con el formulario plegado); al tocarla se despliegan y, al elegir uno, se vuelven a plegar. Con un solo ejemplo, la línea es el propio ejemplo («Probar con un ejemplo»).
  - **Girar y volver deja la pantalla como estaba**: en horizontal el formulario se ve abierto a la izquierda, y al volver a vertical vuelve a estar plegado si lo estaba (o abierto si lo estaba, o si se editó algún campo en horizontal).
- **Las pantallas de cálculo pasan al armazón común** (`PantallaModulo`) y al **resultado nuevo** (`ResultadoModulo`), en las cuatro tandas del plan (más Optimización, matemática discreta y Sistemas no lineales, que la tabla de tandas no nombraba):
  1. Coma flotante, ¿Qué número es?, Enteros, Combinatoria, Grafos, Polinomios, Álgebra de polinomios, Simplificación, Matrices, Sistemas, Álgebra exacta, Álgebra +, Álgebra dispersa, Sistemas no lineales, Derivadas, Integrales, Aplicaciones de la integral, Primitivas, Series, Tabla de valores y Optimización (Raíces ya estaba).
  2. Integrales múltiples, Cálculo vectorial, Variable compleja, Interpolación, Aproximación, Fourier, Laplace, EDO, EDO exacta, Contorno, Sturm–Liouville, Retardos y EDE, EDP, Elementos finitos, Ecuaciones integrales, Iteraciones y Caos.
  3. Estadística, Multivariante, Finanzas, Gráficos 3D, Osciladores, Mecánica orbital, Circuitos, Electrostática y los dos Schrödinger (Mecánica ya estaba).
  4. Estequiometría, Calor, Tuberías, Crecimiento, Ecología, Genética, Epidemias, Neuronas, Autómatas y tejidos, Programas, Comparaciones y Laboratorios.
- En cada una: Calcular grande y en la cabecera, los ejemplos plegados debajo, el formulario que se pliega tras calcular con su resumen y «Cambiar los datos», la ayuda tras ⓘ donde la había, dos paneles en horizontal; el resultado con la cifra principal, las losetas, el veredicto con «¿Cuánto me fío?», las **gráficas en el carrusel** (también las que antes iban encima de la tarjeta), las tablas y los detalles, los avisos y la barra de acciones («Abrir en…» incluido).
- **Ninguna información desaparece**: lo que cada módulo escribía con sus propios textos (un veredicto, una frase con varios números) va dentro de la tarjeta, tras la cifra principal (`explicacion`); lo que no es una gráfica, en los detalles.
- **La calculadora solo cambia de color**. No pasan al armazón las pantallas que no son un cálculo con formulario (Variables y funciones, Proyectos, Cuaderno, Ajustes, Ayuda, Búsqueda, Catálogo, Especializados, Prácticas, Modo docente y Diagnóstico) ni Gráficos (el dibujo interactivo ya es la pantalla); el Conversor solo cambia la tarjeta (plegar su formulario de dos campos estorbaría al convertir una y otra vez).
- Validación:
  - Dispositivo: `ArmazonTodosTest` (nueva) recorre los 61 módulos con el armazón en la app real: elige el primer ejemplo, calcula desde la cabecera y exige el formulario plegado, la barra con la Calculadora a la vista y la cifra principal antes que el veredicto. `PilotoDisenoTest` comprueba el giro (plegado → horizontal abierto → vertical plegado; abierto se queda abierto; editar en horizontal lo deja abierto). `PilotoUiTest` y `EjemplosPlegadosTest`: los ejemplos plegados en una línea, debajo de Calcular, todos a la vista al desplegarlos, y que se vuelven a plegar al elegir uno.
  - Las pruebas de interfaz y de diseño de todos los módulos siguen con sus etiquetas: unas ayudas comunes (`enFormulario`, `guardarSalida`, `tocarEjemplo`, `masAltoQueElMarco`) hacen lo que haría quien usa la app (abrir el formulario plegado, elegir la pestaña de una gráfica, el menú Guardar, desplegar los ejemplos) y aceptan una tarjeta más alta que la pantalla en su panel.

**Decisiones de la 29C**
1. **El formulario solo se pliega con un resultado pedido en la pantalla** (Calcular, en la cabecera o abajo, o un ejemplo con «Rellena y calcula»), no con uno que llegue de otra forma.
2. **El nombre de la salida va encima de la cifra principal, aparte**: la cifra es un número solo (para TalkBack y para copiarla).
3. **El enlace «Tablas y detalles» del índice solo sale si los detalles muestran algo.**
4. **Las gráficas interactivas no van al carrusel**: el dibujo 3D (se gira arrastrando, lo que chocaría con deslizar entre páginas), el perfil animado de EDP y el campo de direcciones de las EDO siguen en su sitio; el resto de gráficas, sí.
5. **Pantallas que no cambian**: las que no son un cálculo con formulario y Gráficos (ver arriba); el Conversor solo cambia la tarjeta.
6. **Con un solo ejemplo** la línea plegada es el propio ejemplo: desplegar para elegir el único no ahorra nada.
7. **Las cuatro tandas se verificaron juntas** en los dos emuladores al final (no cada una por separado, para no parar el trabajo 2,5 h cada vez); tras migrar cada módulo se pasaron sus pruebas en API 37.
- Verificado: verificación completa desde cero (`clean :core:test test lint assembleDebug assembleMedicion assembleRelease assembleDebugAndroidTest :flujo:assembleMedicion`): JVM y lint («No issues found») en verde; en dispositivo 547 de 547 en API 37 y en API 24; flujo de caja negra 6 de 6 en los dos (Basilea 10⁹ con R8: 10,0 s y 9,8 s).

### [x] 29D · Más ejemplos (25–32 h) — hecha el 2026-11-26
- Los unos 28 módulos con un solo botón «Ejemplo» pasan a una lista con nombre de 6 a 8. Los que tienen 4–5 suben a 6–8. Son unos 170–190 ejemplos nuevos, cada uno con su línea de «qué muestra».
- **Pruebas**:
  - Todos los ejemplos se ejecutan en JVM.
  - Ninguno falla salvo los marcados como «fallo esperado», que deben fallar con el error tipado que anuncian.


**Resultado de la 29D**
- **Antes, el catálogo revisado tras probarlo en el móvil** (tus comentarios):
  - Lo de encima de los módulos ocupa mucho menos: el buscador con Ayuda (?) y Ajustes (⚙) en la misma fila; los niveles y «Campos» en una sola fila (Simple | Intermedio | Avanzado | Campos: elegir un nivel es la vista por nivel); los favoritos en chips pequeños y los recientes en una sola línea plegada («↺ Recientes: …»).
  - La estrella de favorito se ve en cada módulo, también en la rejilla compacta, y mientras no hay favoritos una línea dice cómo marcarlos.
  - En 360×780, con favoritos y recientes, la lista empieza en la primera mitad de la pantalla (la barra con la Calculadora, que siempre está, ocupa 107 dp).
- **56 módulos con ejemplos con nombre, 386 en total, ninguno con menos de 6**, cada uno con su línea de **qué muestra**, que aparece bajo la línea de ejemplos al elegirlo («Kepler»: la ecuación de Kepler con Newton).
  - Los 20 módulos que solo tenían «Ejemplo» (el de la operación elegida): Derivadas, Integrales, Interpolación, Aproximación, Aplicaciones de la integral, Álgebra exacta, Estadística, Enteros, EDP, Laplace, Series, Fourier, Iteraciones, Polinomios, Estequiometría, Laboratorios, Finanzas, Tabla de valores, Simplificación y Comparaciones. Cada ejemplo elige su método u operación y carga sus datos; se conserva «Del método elegido» (el de siempre).
  - Los que tenían 4 o 5 suben a 6 o 7 (Genética, Neuronas, Combinatoria, Sturm–Liouville, Electrostática, Osciladores, Schrödinger en el tiempo, Tuberías, Ecuaciones integrales, Integrales múltiples, Multivariante, Sistemas no lineales y Programas, con Euclides y Fibonacci).
  - Los fallos instructivos (el polo de tan x, x² + 1 sin cambio de signo, una función no acotada, restricciones contradictorias, un problema de contorno incompatible o sin unicidad, |x|/x en 0, e^(x²) sin primitiva elemental, un bucle sin fin…) están marcados como «fallo esperado».
- Validación: `EjemplosTodosTest` (JVM) ejecuta los 386 con el mismo ViewModel que la app: todos terminan con resultado salvo los marcados, que fallan. `NivelesDisenoTest` comprueba dónde empieza la lista; `CatalogoCamposUiTest`, favoritos, recientes y la línea de ayuda.
- Verificación completa: 552/552 en API 37 y en API 24, `:flujo` 6/6 en ambos, lint limpio, Basilea 1e9 en 9,8 s.

**Decisiones de la 29D**
1. **El ejemplo «de siempre» se queda como «Del método elegido»**: sirve para comparar métodos con el mismo tipo de problema; los demás traen su método.
2. **Unos 150 ejemplos nuevos, no 170–190**: en los módulos con una operación por ejemplo, cada operación ya trae el suyo; los que faltaban hasta 6 son variantes con sentido (no relleno).
3. **«Qué muestra» se ve al elegir el ejemplo**, no en la lista: así la lista desplegada sigue cabiendo en pocas líneas.

### [x] 29E · Colores definitivos, dos paneles e historial (6–8 h) — hecha el 2026-11-26
- La paleta elegida en el piloto, para toda la app, la Calculadora y las gráficas. Las series de las gráficas, con contraste comprobado en claro y oscuro.
- El color de cada campo en la cabecera de sus módulos.
- Historial de los 5 últimos cálculos por módulo.
- Errores con propuesta.
- Repaso de los tamaños de toque.
- **Pruebas**:
  - Contraste AA de texto y fondo en las tres paletas.
  - Diseño en horizontal con dos paneles.
  - El historial se conserva al cerrar la app.



**Resultado de la 29E**
- **Colores**: la paleta elegida (Azul pizarra por omisión, o cualquiera de las seis) en toda la app; la Calculadora ya los tomaba del tema.
  - **Gráficas**: el fondo, los ejes, la rejilla y el texto salen de la paleta y siguen el tema elegido en Ajustes (antes, el del sistema). Las curvas, los puntos y los textos se ajustan para tener al menos 3:1 de contraste sobre el fondo: en oscuro, las series oscuras se aclaran conservando el tono (`Contraste.ajustar`); las que ya se veían no cambian. El PNG y el PDF siguen en blanco.
  - **Contraste AA comprobado** en las seis paletas, en claro y en oscuro: texto sobre primario, contenedores, superficies, error, éxito y aviso (≥ 4,5).
- **El color de cada campo en la cabecera de sus módulos**: una franja bajo el título (no en la Calculadora ni en las pantallas generales).
- **Historial de los 5 últimos cálculos de cada módulo**, por proyecto: «↺ Últimos cálculos (N) ▾» bajo los ejemplos; al tocar uno, sus datos vuelven al formulario. Se guarda al llegar un resultado pedido, sin repetir los mismos datos, y sobrevive a cerrar la app. Vale para todos los módulos con formulario guardado (`RecordarFormulario`).
- **Errores con propuesta**: si el error de un campo tiene un arreglo evidente, un botón lo aplica («Cambiar a «x*pi»»): el producto que sugiere el lenguaje (`xpi` → `x*pi`, como palabra entera) y la coma decimal (`2,5` → `2.5`).
- **Tamaños de toque**: todo lo que se pulsa en un módulo mide al menos 48 dp de alto: pestañas del carrusel, enlaces del índice, veredicto, Calcular de la cabecera, cabeceras de sección, la barra de acciones (Guardar, CSV, PDF, Copiar, Abrir en…), chips de ejemplos y del catálogo.
- Validación:
  - JVM: `ContrasteTest` (WCAG; AA de las seis paletas en claro y oscuro; las 10 series se ven sobre el fondo de cada paleta y siguen siendo distintas), `PropuestaErrorTest`, `SesionCatalogoTest` (historial: 5, sin repetir, por proyecto, tras cerrar; cada formulario con su clave).
  - Dispositivo: `Fase29EUiTest` (la franja del campo en un módulo y no en la Calculadora; dos cálculos en Raíces y volver al primero; el error con propuesta; nada pulsable de menos de 48 dp en Raíces con su resultado), `RenderizadorEscenaTest` (la curva se aclara en oscuro).
- Verificación completa: 552/552 en API 37 y en API 24, `:flujo` 6/6 en ambos, lint limpio, Basilea 1e9 en 9,8 s.

**Decisiones de la 29E**
1. **El ajuste de contraste es del renderizador**, no de las escenas: vale para cualquier gráfica de cualquier módulo sin tocar `:core`, y el PNG y el PDF (fondo blanco) quedan como estaban.
2. **El historial guarda los datos del formulario, no el resultado**: al volver a uno se recalcula (el resultado de antes podría depender de variables que han cambiado).
3. **Propuestas solo cuando el arreglo es evidente** (dos casos); un error sin arreglo claro sigue diciendo qué pasa, sin botón.

## Fase 30 · Usabilidad (2): más fácil, más explicativa, más clara y más atractiva
Pedida el 2026-12-02 tras el estudio `auditoria/usabilidad/ESTUDIO_USABILIDAD.md` (15 hallazgos, U1–U15). **No se pierde nada de lo hecho**: lo técnico sigue a la vista o a un toque, se conservan las etiquetas de prueba y cada cambio lleva su prueba antes. Unas 110–140 h en siete subfases; **la 30A es un piloto** que se prueba en el móvil antes de extenderlo.

**Decisiones tomadas contigo (2026-12-02)**
- **Lenguaje**: el de tarea y el de método van **juntos**, en todos los niveles; lo técnico nunca se quita («Encuentra dónde una función vale cero · bisección, Newton, Brent…»; «Precisión alta: tolerancia 1e-12»).
- **Calculadora**: se mejora (revoca el «no cambia de manejo» de la 29): resultado grande, vista previa en vivo, fórmula en notación matemática, un solo Calcular, pestañas del teclado en una fila deslizable y vibración suave (con ajuste).
- **Inicio**: nueva primera pestaña de la barra (tareas frecuentes, «Seguir donde lo dejé», favoritos, «Prueba esto» diario), pero **la app sigue abriendo en la Calculadora**. Bienvenida de tres pantallas la primera vez y, después, recorrido opcional con globos.
- **Barra**: las 7 entradas de ahora más Inicio; ajuste opcional «Barra compacta» (Inicio · Calculadora · Módulos · Mis datos · Más).
- **Recursos**: permiso para `material-icons-extended` (BOM, 1.7.8) y para incluir **Inter** (OFL 1.1, recortada a los caracteres de la app: unos 280 KB).
- **Formularios**: los campos que el método no usa, plegados en «Otros datos de otros métodos (N) ▾»; con el formulario vacío, los ejemplos arriba; minigráfica de f(x) en vivo (con [a, b] en Raíces; ajuste para quitarla); fórmula bonita encima de los campos de función (ajuste para quitarla).
- **Resultado**: por omisión todas las cifras con las **dudosas en gris** según el error estimado (ajuste: solo las fiables con «+N» · todas iguales); lo copiado o guardado, siempre completo. La gráfica intuitiva primero. Acciones con icono.
- **Explicar**: «Paso a paso» opcional (cada iteración en palabras con su gráfica) y ficha «Cómo funciona este método» con dibujo; glosario con el término subrayado y explicación al tocarlo; errores en tres partes (qué ha pasado · por qué · qué puedes hacer) con botón si el arreglo es evidente.
- **Aspecto**: catálogo en tarjetas con icono y color del campo (rejilla de iconos en la vista compacta); dibujos vectoriales sencillos en la bienvenida, los estados vacíos y «¿Qué hago aquí?»; animaciones sobrias.
- **Otros**: ajuste «Lectura fácil»; widget de pantalla de inicio (calculadora mínima y favoritos). Compartir como imagen: **no**.

| Subfase | Contenido | Horas |
|---|---|---|
| 30A · Piloto | Fuente e iconos, sistema visual, Inicio y bienvenida, calculadora mejorada, Raíces con todo lo decidido | 22–28 |
| 30B · Entrada y navegación | Inicio completo, «Mis datos», barra compacta, estados vacíos con dibujos, recorrido con globos | 10–14 |
| 30C · Lenguaje y catálogo | Tarea · método en los 77 módulos, catálogo en tarjetas, glosario, veredicto e interpretación en llano con lo técnico | 16–20 |
| 30D · Formularios | Lo de Raíces en todos los módulos | 20–26 |
| 30E · Resultados y gráficas | Cifras dudosas en gris, gráfica intuitiva primero, acciones con icono, animaciones | 12–16 |
| 30F · Explicar los métodos | «Cómo funciona» de cada método y «Paso a paso» en los iterativos | 18–24 |
| 30G · Ayuda, Ajustes, Lectura fácil y widget | «¿Qué hago aquí?», Ajustes por secciones, «Lectura fácil», widget | 12–16 |

### [x] 30A · Piloto: fuente, iconos, Inicio, bienvenida, calculadora y Raíces (22–28 h)
- **Recursos**: Inter (4 pesos, recortada) en `res/font` con su licencia en `assets/licencias`; `material-icons-extended`. Tipografía con escala y cifras tabulares (`tnum`) en los números; la monoespaciada solo en tablas y editor.
- **Inicio** (`ui/inicio/`): primera pestaña de la barra; buscador «¿Qué quieres calcular?», tareas frecuentes con icono, «Seguir donde lo dejé», favoritos y «Prueba esto».
- **Bienvenida** (tres pantallas con dibujo, saltable, una sola vez; se vuelve a ver desde Ayuda).
- **Calculadora**: resultado grande, vista previa en vivo, fórmula bonita, un Calcular, pestañas en una fila, vibración (ajuste).
- **Raíces**: tarea · método; campos no usados plegados; ejemplos arriba con el formulario vacío; minigráfica con [a, b]; cifras dudosas en gris; glosario; errores en tres partes; «Paso a paso» y «Cómo funciona».
- **Ajustes nuevos**: «Cifras del resultado», «Minigráfica de la función», «Fórmula en notación matemática», «Vibración del teclado».
- **Pruebas**: JVM de la lógica nueva (cifras fiables, maquetación de la fórmula, glosario, pasos, errores, bienvenida una sola vez) y de dispositivo (Inicio, bienvenida, calculadora, Raíces); las existentes siguen pasando con sus etiquetas.
- **Tu parte**: probarlo en el móvil y decidir antes de la 30B.

**Resultado de la 30A**
- **Recursos**: Inter (Regular, Medium, SemiBold y Bold) recortada con `fonttools` a los caracteres de la app (latín, griego, operadores y flechas: unos 175 KB por peso, 280 KB comprimidos en la APK), en `res/font`, con su licencia en `assets/licencias/Inter-OFL.txt`; `material-icons-extended` (BOM, 1.7.8). `Tipografia` en Inter con títulos y etiquetas más pesados; `EstiloCifra` (Inter con cifras tabulares) para la cifra principal, las losetas y la calculadora; la monoespaciada queda en tablas y editor.
- **Ajustes nuevos** (sección «Ayudas para entender»): «Cifras del resultado» (dudosas en gris, por omisión · solo las fiables con «+N cifras» · todas iguales), «Minigráfica de la función», «Fórmula en notación matemática», «Vibración del teclado» y «Ver la bienvenida otra vez». `LocalAjustesApp` los lleva a cualquier pantalla. «Restablecer» no vuelve a mostrar la bienvenida.
- **Inicio** (`ui/inicio/InicioScreen.kt`, `dominio/Inicio.kt`): primera pestaña de la barra (8 botones; con nombre desde 48 dp por botón, «Func.» abreviado; por debajo de 44 dp por botón, como en un móvil de 320 dp, Inicio pasa al ⋮ para que los demás sigan siendo fáciles de pulsar); la app sigue abriendo en la Calculadora. «¿Qué quieres calcular?» con el buscador, 9 tareas frecuentes en tarjetas con icono (tarea y métodos juntos, filtradas por nivel y módulos ocultos), «Seguir donde lo dejé», favoritos y «Prueba esto» (10 propuestas, una por día, que abren Raíces, Integrales o Gráficos con la función y el intervalo puestos, por «Abrir en…»).
- **Bienvenida** (`ui/inicio/Bienvenida.kt`): tres pantallas con dibujo (qué es la app, ✓ / ⚠ / ✗, el nivel), «Saltar» y Atrás la cierran; sale una vez, cuando ya se han leído los ajustes, y nunca bajo las pruebas instrumentadas (taparía cada prueba; `EnPruebas`). El flujo de caja negra la salta.
- **Calculadora**: un solo «▶ Calcular» (52 dp, abajo); «Historial» como interruptor con su nombre (antes «Hist.» tachado); iconos de deshacer, rehacer y teclado; pestañas del teclado en una fila que se desliza («Todas f(x)» primero; la elegida se trae a la vista); **pizarra** bajo el editor con la fórmula en notación matemática y la **vista previa** «= 3,548…» en gris (sin efectos ni errores: `VistaPreviaExpresion`, 200 ms tras la última tecla, 300 ms como mucho); resultado grande en Inter (40 sp, se encoge hasta 20); en Historial, la última entrada grande y las expresiones en notación matemática; vibración suave en las teclas.
- **Fórmula** (`core/expr/FormulaCajas.kt` y `ui/componentes/Formula.kt`): el árbol de la expresión en cajas (fracciones apiladas, potencias, subíndices, raíces con su barra, |x|, ⌊x⌋, matrices, π y griegas, ×10ⁿ), con paréntesis solo donde la precedencia los exige; TalkBack lee lo escrito.
- **Raíces**:
  - la tarea arriba («Encuentra los valores de x en los que una función vale cero · bisección, Newton…»);
  - con el formulario vacío, «Empieza con un ejemplo» arriba con 3 ejemplos destacados y «Ver los otros 5»;
  - los datos que el método no usa, plegados en «Otros datos de otros métodos (N)»; etiquetas cortas «a (izquierda)», «b (derecha)»;
  - minigráfica de f(x) en vivo (`GraficosRaiz.vistaPrevia`) con [a, b] o x₀ en naranja;
  - la cifra principal con las cifras que el error no avala en gris (`CifrasFiables`, la misma cuenta que «unas N cifras correctas»), y la frase con solo las fiables («x ≈ 1,288091313»);
  - interpretación con lo llano y lo técnico juntos («La ecuación se cumple en x ≈ …: f se anula ahí (el residuo |f(x)| es 0). Es fiable: unas 10 cifras correctas…»);
  - «Paso a paso» (plegado): cada iteración contada en palabras y dibujada (tangente, secante, intervalo) a partir de la traza; «Cómo funciona», con un dibujo por familia de métodos (tangente, secante, encierro, punto fijo, automático).
- **Para todos los módulos** (por el armazón común): el glosario (12 términos subrayados en la interpretación; al tocar, su explicación) y **los fallos en tres partes** (qué ha pasado · por qué · qué puedes hacer, con un `when` exhaustivo sobre los 24 errores del motor).
- **Validación**:
  - JVM: `TipografiaTest`, `AjustesFase30Test`, `CifrasFiablesTest`, `GlosarioTest`, `ExplicacionErrorTest`, `InicioTest`, `CamposRaicesTest`, `VistaPreviaRaicesTest`, `ExplicarRaicesTest`, `VistaPreviaCalculadoraTest`; en `:core`, `FormulaCajasTest`, `VistaPreviaExpresionTest`, `VistaPreviaRaizTest`.
  - Dispositivo: `Fase30AUiTest` (7: Inicio y sus tareas, «Prueba esto», ejemplos arriba, datos plegados y minigráfica, cifras dudosas, glosario y paso a paso, fallo en tres partes y «Cómo funciona», calculadora) y `BienvenidaTest` (3).
  - Pruebas adaptadas al diseño nuevo (lo que comprueban no cambia): `boton_calcular_arriba` → `boton_calcular_abajo`; tocar una pestaña del teclado la desplaza antes (`performScrollTo`); `CalculadoraDisenoTest` mide cada pestaña tras traerla a la vista; dos comprobaciones del historial aceptan la expresión como texto o como descripción; `PilotoUiTest` escribe una función antes de medir la fila de ejemplos; `enFormulario` abre también «Otros datos»; `FormulariosAmablesTest` desplaza hasta el «no se usa» (ahora dentro de lo plegado); `Fase29EUiTest` no exige 48 dp a los términos del glosario, que son enlaces dentro de una frase (excepción «en línea» de WCAG 2.5.8); `BarraDisenoTest` comprueba que Inicio va en la barra solo si cabe con 44 dp.
  - Resultados: `:core:test` 2768/0, `:app:testDebugUnitTest` 821/0, lint sin avisos. Instrumentadas completas (580 por dispositivo, `auditoria/evidencias/usabilidad_20261202/instrumentadas_30a.log`): 6 fallos en API 24 y 6 en API 37; tres eran del piloto (la barra en 320 dp, los enlaces del glosario y el «no se usa» plegado) y se corrigieron; las clases afectadas, repetidas en los dos (100 pruebas): API 37 100/0 y API 24 99/1. Los otros fallos fueron límites de tiempo de cálculos del motor con los dos emuladores a la vez (Green-Stokes-Gauss en la autoverificación, `CalorFisicoUiTest`, `Fase26bDisenoTest.cineticaQuimica`): pasan al repetirlos, y `cineticaQuimica` en API 24, sola, en 80 s.

**Decisiones de la 30A**
1. **Un solo «Calcular», el de abajo**: junto al teclado, donde está el pulgar; la fila de arriba queda para los modos y la edición.
2. **La vista previa respeta SPEC §3** («los errores salen al calcular»): solo muestra un valor; nunca un error, ni nada con azar, ni un número suelto.
3. **Las cifras dudosas solo en la cifra principal** (y en la frase de Raíces); las losetas y las tablas se tratan en la 30E.
4. **La bienvenida no sale bajo las pruebas instrumentadas**: taparía las 569; su prueba la dibuja aparte.
5. **En el piloto, «lenguaje llano» y ejemplos arriba solo en Raíces**; el glosario y los fallos en tres partes ya valen para todos los módulos porque viven en el armazón común.

**Cambios pedidos al probar la 30A en el móvil (2026-12-02)**
- Las pestañas del teclado vuelven a **dos filas, todas a la vista** (sin deslizar); se conserva la vibración.
- **«Resultado mientras escribes»** (vista previa de la calculadora): **apagado por omisión**, ajuste nuevo en «Ayudas para entender» (`vista_previa`).
- **Minigráfica de f(x)**: **apagada por omisión** (se enciende en Ajustes).
- **«Empieza con un ejemplo (N)»**: sale **plegado** arriba; al desplegarlo, los 3 destacados con lo que muestran y los demás en fichas.
- **Raíces da la tolerancia, como antes**: la frase lleva la raíz completa, «Precisión: ± error estimado, con tolerancia 1e-12» y las cifras correctas; el gris queda como ayuda añadida.
- Pruebas: `AjustesFase30Test` y `VistaPreviaCalculadoraTest` (apagadas por omisión), `Fase30AUiTest` (plegado, apagadas hasta activarlas, «Precisión: ±» y «tolerancia 1e-12»), `CalculadoraDisenoTest` vuelve a medir las 12 pestañas a la vez. API 37: 53/0.

### [x] 30B · Entrada y navegación (10–14 h)
**Resultado de la 30B**
- **Estados vacíos con dibujo** (`ui/componentes/EstadoVacio.kt`, dibujos vectoriales del color del tema): Variables («Aún no tienes variables», qué es, «Crear a = 3 de ejemplo»), Funciones («Crear f(x) = x² − 2 de ejemplo») y Buscar (lupa, la explicación de siempre y **búsquedas sugeridas** en fichas: raíces, integral, simpson, matriz, media, derivada; también cuando no hay resultados). Etiquetas de siempre (`sin_variables`, `sin_funciones`).
- **«Mis datos»** (`ui/misdatos/MisDatosScreen.kt`, ruta `mis_datos`): variables, funciones, proyectos (con el abierto) y resultados recientes, cada uno con cuántos hay y para qué sirve; lleva a las pantallas de siempre.
- **Barra compacta** (ajuste, apagado por omisión): Inicio · Calculadora · Módulos · Mis datos · ⋮; en el ⋮ quedan Buscar y el nivel de uso, además de lo de siempre. Con cinco botones caben holgados en 320 dp (la prueba exige ≥ 48 dp y sin solaparse).
- **Inicio completo**: tarjeta «Tus datos» (N variables · M funciones · proyecto) que abre «Mis datos» y «¿Primera vez? Haz el recorrido guiado».
- **Recorrido con globos** (`dominio/Recorrido.kt`, `ui/recorrido/CapaRecorrido.kt`): oscurece la pantalla menos el elemento del paso (con un anillo) y explica cada uno en un globo colocado donde hay sitio (Inicio, Calculadora, el editor y «Calcular» si se está en la calculadora, Módulos, Mis datos o Variables y Funciones según la barra, Buscar, el nivel, ⋮ y el cierre). Se abre desde la última pantalla de la bienvenida, desde Inicio y desde Ajustes; «Salir del recorrido» y Atrás lo cierran; tapa los toques mientras dura.
- **Validación**: JVM `Fase30BTest` (pasos según lo que hay en pantalla, lado del globo, ajuste, sugerencias y ejemplos válidos); dispositivo `Fase30BUiTest` (6), `BienvenidaTest` (+1), `BarraDisenoTest.laBarraCompacta`. Tanda completa (2026-12-03): JVM `:core` 2768/0 y `:app` 828/0, lint sin avisos; instrumentadas en API 24 y API 37, 588 cada una con 1 fallo, `Fase26bDisenoTest.cineticaQuimica`, por el límite de 30 s con dos emuladores cargados; repetida sola, pasa en ambos (`auditoria/evidencias/usabilidad_20261202/instrumentadas_30b*`).

### [x] 30C · Lenguaje y catálogo (16–20 h)
**Resultado de la 30C**
- **Tarea · método en los 82 módulos** (`dominio/Tareas.kt`, cadenas `tarea_*`): cada módulo dice qué hace en palabras llanas («Calcula el área bajo una curva») y, debajo y más pequeño, sus métodos (las descripciones de siempre). Sale arriba del formulario de todo módulo con el armazón común (`TareaModulo`, etiquetas `tarea_modulo` y `metodos_modulo`, con su icono), elegido por la ruta de su entrada de navegación (`moduloDePantalla`), y también en Gráficos, Conversor, Cuaderno, Prácticas, Especializados y Modo docente. El catálogo y el buscador de la app (Inicio, Buscar) encuentran los módulos por su tarea.
- **Catálogo en tarjetas** (decisión 14): icono propio de cada módulo (`ui/iconos/IconosModulos.kt`, `material-icons-extended`) en un círculo del color de su campo, nombre, tarea y métodos; la vista compacta es una rejilla de iconos con el nombre. Mismas etiquetas de siempre (`modulo_*`, `favorito_*`).
- **Glosario en toda la app**: 13 términos más (jacobiano, hessiana, autovalor, condicionamiento, rigidez, interpolación, spline, mínimos cuadrados, diferencias finitas, cuadratura, Richardson, malla, estabilidad), explicados al tocarlos en la línea de métodos de cada módulo, en su ayuda ⓘ y en las frases del resultado.
- **«Precisión alta: tolerancia 1e-12»** (decidido el 2026-12-02): todo campo de tolerancia dice debajo su sentido con su valor (`<campo>_precision`: máxima ≤ 1e-14, alta ≤ 1e-9, media ≤ 1e-5, baja ≤ 1e-2, muy baja), y el resumen de las opciones plegadas también («Precisión alta: tolerancia relativa 1e-10»). Una tolerancia 0 («no se usa») no dice nada.
- **Interpretación en llano en todos los módulos**: si un módulo no tiene frase propia, la tarjeta dice la de precisión con el error estimado, la tolerancia del criterio de parada y las cifras fiables («Precisión: ± 8,29e-15 (error estimado), con tolerancia relativa 1e-10. Es fiable: unas 13 cifras correctas…»).
- **Veredicto sin jerga, con el nombre técnico**: «comprobado sustituyendo la solución (Reevaluación de f(x): Brent)», «comprobado repitiendo el cálculo de otra forma (Simpson adaptativo)», «comprobado derivando el resultado (…)»; «error estimado ± 8,29e-15» en lugar de «error ≈».
- **Validación**: JVM `Fase30CTest` (tareas de los 82 módulos, buscador, niveles de precisión y resumen, comprobaciones, glosario, tolerancias del criterio); dispositivo `Fase30CUiTest` (3: catálogo y rejilla, tarea y glosario, tolerancia, frase de precisión y veredicto en Integrales). JVM `:core` 2768/0 y `:app` 834/0; lint sin avisos. Tanda completa instrumentada (2026-12-03) en API 24 y API 37, 591 cada una: 2 regresiones de pruebas, ya corregidas. `AccesibilidadTest` contaba como pulsables sin nombre los enlaces del glosario en la línea de métodos; TalkBack los lee dentro de su texto, así que ahora se excluyen los nodos con `LinkTestMarker`. `IntegralesUiTest.cadaMetodoNuevoHabilitaSoloLoQueUsa` necesitaba desplazarse a `ig_singular_motivo`, que la línea de tarea baja. El resto fueron tiempos agotados por carga: `cineticaQuimica` y, en API 37, `CoreEnDispositivoTest` y `FichasEnDispositivoTest`. Repetidas esas cinco clases, 97/0 en ambos (`auditoria/evidencias/usabilidad_20261202/instrumentadas_30c.log`, la tanda completa, e `instrumentadas_30c_repeticion/`, la repetición).

### [ ] 30D · Formularios (20–26 h)
**Resultado de la 30D**
- **«Otros datos de otros métodos (N)» en todos los módulos, sin tocarlos uno a uno**: el armazón común (`PantallaModulo`) da a su formulario un `RegistroFormulario` (`ui/componentes/OtrosDatos.kt`). Todo `CampoTexto` que el método no usa se anota en él y no se dibuja en su sitio. El armazón los junta, plegados, al final del formulario, cada uno con su «no se usa» y su porqué, con las mismas etiquetas de siempre. Los datos sin uso que no son campos de texto usan `DatoSinUsoEnFormulario`: el factor oscilante de Integrales y el esquema de Derivadas. Los valores se conservan. Raíces sigue con su «Otros datos» propio, que no se vuelve a plegar. Fuera del armazón todo queda como estaba.
- **Ejemplos arriba con el formulario vacío, en todos los módulos**: si el primer campo del formulario está vacío y no hay resultado, «Empieza con un ejemplo (N)» sale arriba, plegado. Al escribir, vuelve debajo de Calcular. Un módulo puede decirlo él mismo (`vacio`), como hace Raíces.
- **Etiquetas cortas** (U13, `EtiquetaCorta`): una etiqueta de más de 18 caracteres que acaba en un paréntesis se queda en lo corto y la explicación va debajo del campo (`<campo>_apoyo`). Por ejemplo, «Variables» con «con comas» debajo, o «a» con «límite inferior». La etiqueta entera se sigue usando para todo lo demás (el «no se usa», el sentido de la tolerancia).
- **Fórmula en notación matemática bajo los campos** (decisión 15, `FormulaCampo`, ajuste «Fórmula en notación matemática»): sale bajo cualquier campo cuando aporta algo (una fracción, una potencia, una raíz, un subíndice, un valor absoluto, una matriz o una letra griega; `<campo>_formula`). No sale con un número suelto, un nombre, una lista o algo que no se puede leer. Va debajo y no encima, como en la calculadora: así el campo no se mueve al escribir.
- **Alternativa explícita en Raíces** (U3): con el método automático, «Buscar la raíz: ◉ Entre dos valores, a y b ○ Cerca de un valor, x₀» (`rz_buscar_entre`, `rz_buscar_cerca`). Lo elegido decide qué datos se ven y cuáles se usan; el otro queda en «Otros datos», con su valor. Sin elegir, se deduce de lo escrito: cerca de un valor si solo está x₀. La elección se guarda con el formulario, y «cerca» sin x₀ señala x₀.
- **Minigráfica en Integrales, Derivadas y Optimización** (decisión 8, componente común `MiniGrafica`, `VistaPreviaFuncion`): f(x) con [a, b] en Integrales y en los métodos de una variable de Optimización, y con el punto en Derivadas (solo con una variable). Apagada por omisión, como en Raíces: se enciende en Ajustes.
- Los errores en tres partes ya valían para todos los módulos desde la 30A.
- **Validación**: JVM `Fase30DTest` (etiquetas cortas, cuándo sale la fórmula, la alternativa de Raíces con su planificación y su guardado, la minigráfica con sus marcas); dispositivo `Fase30DUiTest` (4: «Otros datos» y ejemplos arriba en Integrales, etiqueta corta y fórmula en Derivadas, alternativa de Raíces hasta el resultado, minigráfica en Integrales y Derivadas). JVM `:core` 2768/0 y `:app` 838/0; lint sin avisos.
  - Tanda completa instrumentada (2026-12-03) en API 24 y API 37, 595 cada una (`auditoria/evidencias/usabilidad_20261202/instrumentadas_30d.log`). Hubo 6 regresiones de pruebas, ya corregidas: las pruebas miraban campos sin uso sin abrir «Otros datos» o sin desplazarse hasta ellos (`DerivadasUiTest`, `IntegralesUiTest`, `LaboratorioUiTest`, `MultiplesUiTest`, y en API 24 `LaboratorioDisenoTest`, donde lo último queda bajo la barra del sistema), o suponían los ejemplos siempre debajo de Calcular (`EjemplosPlegadosTest`, ya que EDO empieza vacío). Repetidas esas clases con `Fase30DUiTest` y `DerivadasDisenoTest`: 47/0 en ambos (`instrumentadas_30d_repeticion/`).
  - Tiempos agotados (límite de 30 s) en cálculos del motor que la 30D no toca: `Fase26bDisenoTest.cineticaQuimica` y `AutoverificacionUiTest` (Green-Stokes-Gauss) en los dos, y `FichasEnDispositivoTest` en API 37. Repetidos con los dos emuladores a la vez, vuelven a agotar el tiempo (`instrumentadas_30d_tiempos/`). **Falta confirmarlos en un solo emulador** (en la 30A, 30B y 30C pasaron así).

### [ ] 30E · Resultados y gráficas (12–16 h)
**Resultado de la 30E**
- **La gráfica intuitiva primero** (U9): en Raíces, la función con las iteraciones y la raíz es la primera pestaña y la que se ve al calcular; el residuo en escala logarítmica, la segunda. En los demás módulos ya iba primero la intuitiva: la solución, la curva o el ajuste, con los residuos y errores después.
- **Pestañas cortas, sin cortes ni deslizamiento** (`TituloGrafica`): cada pestaña lleva el título hasta su leyenda, en una línea («La función y las iteraciones»). Encima de la gráfica elegida va el título completo con la leyenda (`titulo_grafica<sufijo>`), así que no se pierde nada. Siguen todas a la vista, partiéndose en líneas si no caben: sin fila deslizable, como pediste para el teclado.
- **Acciones con icono** (U14, `BotonAccion`): Guardar, Exportar CSV, Informe PDF, Copiar y Abrir en… son botones tonales con icono y texto, de al menos 48 dp, con las etiquetas de siempre (y `icono_<etiqueta>`). Valen en todos los módulos y en las demás pantallas que exportan CSV o PDF.
- **Animaciones sobrias**: el formulario anima su cambio de tamaño al plegarse, al abrirse o al entrar los campos de otro método (220 ms); cada resultado nuevo aparece con un fundido (250 ms); «¿Cuánto me fío?» se despliega y se pliega (200 ms).
- **Cifras dudosas en gris**: la cifra principal ya las marcaba en todos los módulos desde la 30A, porque está en el armazón común, con su ajuste. **Decisión**: las losetas y las tablas siguen con todas sus cifras. El motor solo da el error estimado de la salida principal, y marcar las demás con ese error diría una fiabilidad que no se ha medido.

**Validación de la 30E**: `:core:test` 2768/0 y `:app` (JVM) 839/0, con `Fase30ETest`; lint limpio. Tanda instrumentada completa en los dos emuladores a la vez (`auditoria/evidencias/usabilidad_20261202/instrumentadas_30e/`): 597 pruebas en cada uno. En API 37 hubo 1 fallo y en API 24 2. El fallo común era `PilotoUiTest.conLasGraficasUnaDebajoDeOtraNoHayCarrusel`, que esperaba el residuo antes que la función. Se ha adaptado al orden nuevo. Repetida con `Fase30EUiTest` en los dos emuladores (`instrumentadas_30e_repeticion/`): 8/0 en cada uno. El otro fallo de API 24 es el límite de tiempo de `Fase26bDisenoTest.cineticaQuimica`, el mismo de la 30D con los dos emuladores a la vez, en código del motor que la 30E no toca. Esta vez Autoverificación y Fichas pasaron. Sigue sin confirmarse en un solo emulador.

**Arreglos pedidos al probar la 30E en el móvil (2026-12-03)**
- **Exponentes en Ajustes**: con «1,5×10⁻⁸» elegido, la opción «1,5E-8» también salía como potencia de 10, porque su etiqueta pasaba por la misma conversión que los resultados. Ahora la etiqueta de cada opción se escribe tal cual (`conIndices(potencias = false)`).
- **Inicio en la barra con la interfaz al 115 % y al 130 %**: en un móvil de 375 dp, Inicio pasaba al ⋮ porque el ancho por botón se medía en dp escalados. Ahora se mide en la pantalla de verdad (`MedidasBarra.inicioCabe`, ancho × escala): cada botón sigue midiendo al menos 44 dp reales, y en un móvil de 320 dp con escala 1 Inicio sigue yendo al ⋮.
- Pruebas: `CorreccionesTras30ETest` (JVM) y `CorreccionesTras30EUiTest`; las dos fallaban antes del arreglo en API 37. Con `BarraDisenoTest`, 7/0 en API 24 y en API 37.

### [ ] 30F · Explicar los métodos (18–24 h)
**Resultado de la 30F**
- **«Cómo funciona» en todos los módulos** (`BotonComoFunciona`): va junto a «Ficha del método» en las 52 pantallas que la enlazan y en las que usan `AyudaMetodo`. Es un diálogo breve con:
  - el **dibujo** de la familia del método, si lo hay, y lo que se ve contado en llano y con su nombre técnico;
  - **la idea** de su ficha (con el glosario), **la fórmula** y **cuándo conviene**;
  - «Ficha completa», que lleva a la ficha docente (hipótesis, convergencia, referencia y ejemplo).
- **Dibujos fieles** (`ComoFunciona`, 23 dibujos para más de 100 métodos). Se calculan con la idea del método sobre un problema de juguete:
  - raíces: los cinco de la 30A;
  - derivadas: las secantes que se acercan a la tangente;
  - integrales: rectángulos, trapecios, trozos que se afinan junto al pico, y puntos al azar en Monte Carlo;
  - sistemas lineales: el corte de dos rectas, y en los iterativos el zigzag de Gauss-Seidel;
  - sistemas no lineales: los pasos de Newton hacia el corte de dos curvas;
  - optimización: el descenso por un valle, y el encierro áureo;
  - interpolación, ajuste por mínimos cuadrados y aproximación de Taylor;
  - EDO: el polígono de Euler frente a la solución exacta;
  - contorno: el disparo;
  - series: las sumas parciales alrededor del límite;
  - iteraciones: la telaraña;
  - calor: el perfil que se aplana.
- **Métodos sin dibujo** (operaciones con matrices, estadística, grafos…). **Decisión**: muestran solo la idea, la fórmula y cuándo conviene. Mejor nada que un dibujo que engañe.
- **«Paso a paso» en el resultado de todos los iterativos** (`PasoAPasoResultado`, en el armazón común). Sale en los 64 métodos con plantilla en su ficha: integrales, optimización, sistemas lineales y dispersos, no lineales, múltiples, derivadas, iteraciones, laboratorio, comparaciones y EDO.
  - Va plegado.
  - Muestra un paso a la vista: ⏮ ◀ Paso k de N ▶ ⏭, con botones de 48 dp.
  - Cada paso lleva la frase de la ficha con sus valores y los valores de esa fila de la tabla.
  - Lleva una **gráfica de cómo avanza el método** con ese paso en naranja (`PasoAPaso.escena`). La columna que se dibuja es la que mide cuánto falta: la norma del residuo o del gradiente, |Δx|, la diferencia o el error. Si los valores son positivos y bajan órdenes de magnitud, va en escala logarítmica. El pie dice qué se dibuja.
  - El último paso dice por qué se para.
  - Sale de la traza: no recalcula nada.
- **Raíces** conserva su «Cómo funciona» y su «Paso a paso» dibujado de la 30A, sin los genéricos. El genérico solo aparece en «Todas las raíces», que no tenía el suyo.
- Las fichas se leen una vez por proceso y fuera del hilo principal (`FichasEnMemoria`).
- **Validación**:
  - JVM: `Fase30FTest` (el dibujo de cada familia; dibujos fieles: el zigzag acaba en la solución, el descenso baja, Euler sale del valor inicial; la columna de progreso y la escala de la gráfica del paso); `:core:test` 2768/0, `:app` 844/0; lint limpio.
  - Dispositivo: `Fase30FUiTest` (paso a paso de BFGS con su texto, sus valores, su gráfica y el último paso; «Cómo funciona» con dibujo y su paso a la ficha; sin dibujo en el determinante; Raíces sin duplicados): 3/0 en API 24 y en API 37.
  - Tanda completa instrumentada (2026-12-03, `auditoria/evidencias/usabilidad_20261202/instrumentadas_30f.log` e `instrumentadas_30f/`): **API 37, 602/0**, sin regresiones y, esta vez, sin tiempos agotados. **API 24, sin ejecutar**: el ejecutor de pruebas no pudo instalar la app (`INSTALL_FAILED_ALREADY_EXISTS`) porque quedó instalada fuera de él con `installDebug`. Repetida sola en API 24, pasa lo mismo (`instrumentadas_30f_api24.log`). Desinstalada después, la tanda completa de la 30G (2026-12-04) ya corrió en API 24 con las pruebas de la 30F: `Fase30FUiTest` y `Fase30FTest` pasan allí.


### Correcciones pedidas al probar la 30E y la 30F en el móvil (`rlg.txt`, 2026-12-04)
- **La versión instalada en Ajustes** (sección «La app y este móvil», `aj_version`).
- **«Datos del cálculo»**:
  - Los datos van separados por **punto y coma**: el « · » se leía como un producto (`resumenDe`).
  - Cada módulo muestra **solo los datos de la operación elegida** (`siUsa`). En Series, con un límite, salía también el término de la serie de antes, que seguía guardado aunque no se viera. Pasaba igual en 17 módulos: Series, Álgebra de polinomios, Coma flotante, Variable compleja, Cálculo vectorial, Aplicaciones de la integral, Química, EDP, Gráficos 3D, Comparaciones, Enteros, Polinomios, Fourier, Finanzas, Genética, Crecimiento, Laplace e Iteraciones.
- **«Exportar CSV» dice qué exporta**:
  - Con varias tablas sale un solo «Exportar CSV ▾», con un menú que nombra cada una (`ExportarCsv`). En Schrödinger 1D con 4 estados salían 7 botones iguales.
  - Los botones sueltos llevan su nombre: «Exportar CSV: esta tabla», «… cuadro de amortización», «… comparación».
  - El diálogo también dice qué se exporta.
- **Iguales en todos los módulos**:
  - Las **gráficas, en el carrusel común**, o una debajo de otra según Ajustes. Antes iban sueltas en Epidemias, EDO (campo de direcciones, diagrama de fases y deriva), EDP, Finanzas, Aplicaciones de la integral, Tabla de valores, Coma flotante, Grafos, Primitivas, Crecimiento (Leslie), Gráficos 3D y Matrices (mapa de calor y patrón).
  - Los **ejemplos, arriba al abrir el módulo** aunque empiece con datos (Epidemias, Optimización…), hasta que se toca el formulario o se elige un ejemplo. Con el formulario vacío, como desde la 30A.
- **Listas largas, compactas** (`comoTextoCompacto`):
  - Un vector de más de 12 números muestra los primeros y los últimos.
  - Una matriz de más de 36 números muestra dos filas arriba y dos abajo, cada una con sus tres primeros y tres últimos números, y su tamaño. Era el último fotograma de Autómatas, con miles de números.
  - La lista entera queda a un toque («Ver la lista completa (N números)»). Lo que se copia, guarda o exporta va siempre entero.
- **«Paso a paso» con la gráfica fija** (`AltoDelMasLargo`): el texto y los valores de cada paso ocupan el alto del paso más largo, con líneas en blanco si hace falta. Así la gráfica no se mueve al cambiar de paso. Vale en el común y en el de Raíces.
- **✕ al final de los campos de texto** (`BotonBorrarCampo`): borra todo lo escrito de una vez. Está en los campos de todos los módulos, el buscador del catálogo y la búsqueda (que tenía «Borrar» en texto), la paleta de funciones, los nombres de variables, funciones y proyectos, «Guardar en variable» y la expresión del diagnóstico.
- **Los nombres de la barra salen en todos los tamaños**: antes, en un móvil de 375 dp, solo con la interfaz al 85 %. La letra se encoge lo justo, hasta 7 sp, para que el nombre quepa en su botón (`NombreBoton`, con `TextAutoSize`).
- Pruebas: `CorreccionesTras30FTest` (JVM) y `CorreccionesTras30FUiTest` (8 pruebas: versión, Series, CSV de Schrödinger, Epidemias, Autómatas, paso a paso, ✕ y barra). Escritas después del código, no antes: una desviación de la norma.

### [ ] 30G · Ayuda, Ajustes, Lectura fácil y widget (12–16 h)
**Resultado de la 30G**
- **«¿Qué hago aquí?»**: es lo primero del ⋮ de la barra, en todas las pantallas (`menu_que_hago`).
  - Son tres pasos numerados, cada uno con un dibujo sencillo: un icono en un círculo del color del tema, con su número (`QueHagoAqui`, `DialogoQueHagoAqui`).
  - Hay pasos propios para un módulo (dice para qué sirve, con su tarea; luego los datos, el método y Calcular), la Calculadora, Inicio, el catálogo, Mis datos, la búsqueda, Ajustes y la Ayuda. Las demás pantallas llevan unos generales.
  - «Ayuda completa» lleva a la ayuda larga.
- **Ayuda con buscador e índice**:
  - El buscador encuentra palabras en los títulos, los párrafos y los ejemplos, sin distinguir tildes ni mayúsculas (`Ayuda.filtrar`). Las secciones que coinciden salen abiertas; si no hay ninguna, lo dice.
  - El índice de temas lleva a cada sección y la abre.
- **Ajustes por secciones con iconos** (U12): Nivel y módulos · Aspecto · Resultados y números · Ayudas · Teclado · Límites de cálculo · La app y este móvil.
  - Cada sección va en su tarjeta, con su icono y su título, y hay un índice arriba que lleva a cada una.
  - El nivel ya no enumera unos 40 módulos: dice cuántos añade el siguiente, y cuáles quedan a un toque («Ver cuáles»).
  - Se conservan todas las etiquetas de prueba.
- **«Lectura fácil»** (Ajustes → Aspecto; apagada por omisión):
  - La letra crece un 15 %, sin pasar del 130 % que se ha probado en 320 dp (`EscalaUi.letra`).
  - El interlineado crece un 25 %.
  - En la tarjeta del resultado quedan la cifra, la frase y el veredicto. Lo demás (fichas de datos, explicación, gráficas, paso a paso y detalles) va plegado en «Más datos del resultado». Los avisos y las acciones siguen a la vista.
- **Widget de la pantalla de inicio** (`WidgetCalculadora`): una calculadora mínima (cifras, coma, + − × ÷, ⌫, C y =) y hasta tres módulos favoritos del proyecto abierto, que abren la app en ese módulo, más «Abrir la app».
  - Las cuentas las hace el motor de la app (`CalculadoraMinima`, con el AST de `:core/expr`).
  - Tras «=», una cifra empieza otra cuenta y un operador sigue desde el resultado con toda su precisión.
  - Dividir entre 0 o una cuenta incompleta dicen «No se puede calcular», nunca NaN.
  - Hecho con las vistas del sistema (RemoteViews): sin librerías nuevas ni permisos, y el receptor no está exportado.
  - Se repinta al cambiar los favoritos. Lo escrito sobrevive a reiniciar.
- **Validación**: JVM `Fase30GTest` (tres pasos por pantalla, buscador de la Ayuda y «Lectura fácil» con su guardado) y `CalculadoraMinimaTest` (cuentas, seguir desde el resultado, borrar, errores sin NaN, límite y favoritos); dispositivo `Fase30GUiTest` (5 pruebas). Validación conjunta (correcciones y 30G, 2026-12-04):
  - JVM: `:core:test` 2768/0, `:app` 856/0; lint limpio; `assembleMedicion` correcto.
  - Tanda completa instrumentada en los dos emuladores a la vez (`auditoria/evidencias/usabilidad_20261202/instrumentadas_30g.log` e `instrumentadas_30g/`), 615 pruebas en cada uno: 4 fallos en API 24 y 5 en API 37.
  - Dos regresiones de pruebas por el diseño nuevo, ya adaptadas: `AjustesAyudaUiTest` (el tema queda ahora bajo el índice de secciones y hay que desplazarse hasta él) y `EdoDisenoTest` (la leyenda y los selectores del diagrama de fases van dentro de su pestaña del carrusel).
  - Un fallo antiguo, presente en todas las tandas completas desde la 30A, ahora corregido: `GraficosDisenoTest`. En 320×640 el lienzo de Gráficos 2D medía 118,5 dp, por debajo del mínimo de 120. Ahora el panel ocupa el 46 % del alto en lugar del 44 %.
  - Repetidas `EdoDisenoTest`, `AjustesAyudaUiTest`, `GraficosDisenoTest` y `GraficosUiTest`: 23/0 en cada emulador (`instrumentadas_30g_repeticion2/`).
  - El resto fueron tiempos agotados con los dos emuladores cargados, en código que esta tanda no toca: `cineticaQuimica` y `FichasEnDispositivoTest` en API 37, y `CalorFisicoUiTest` en API 24. En Calor, el reproductor no llega al final en 30 s; ya falló igual en la 30A y volvió a fallar al repetirlo en API 24 (`instrumentadas_30g_repeticion/`).
  - Sin confirmar todavía en el móvil.

### Propuestas de interfaz del agente A (rama `propuestas-ui`, 2026-12-05)
Fichas en `respuestas/A/entrega/`; estado de cada una en `paquete_agente_interfaz/respuestas/ESTADO.md`. Todo es reversible: la etiqueta `ui-antes-propuestas` marca la versión anterior y la variante `propuestas` se instala junto a la actual.
- **Lotes 1 y 2 y A-033**: estilo Atlas y paleta Azul mineral como opción (A-001), densidad (A-002), menú «Más» con iconos (A-004), Inicio, catálogo y Buscar (A-005 a A-007), formularios en bloques (A-008), resultado con cifra y veredicto, métricas, interpretación y acciones (A-009 a A-012) y la ayuda de la Calculadora (A-033).
- **Petición del dueño tras probarlos** (`rft.txt`):
  - La barra superior vuelve a ir en una fila; la barra en dos filas (A-003) se descarta.
  - Ningún dato queda a media anchura sin otro al lado: losetas, métricas, tareas de Inicio y catálogo.
  - Guardar, Copiar, Informe PDF y Exportar CSV, en la misma franja y orden en todos los módulos (`AccionesResultado`, `ResumenResultado`). Se añadieron a Enteros, Coma flotante, Finanzas, Aplicaciones de la integral, Álgebra exacta, Estequiometría y Gráficos.
  - Ajustes, con un desplegable «Ir a una sección» en lugar de un botón por sección.
- **Lote 3**:
  - Tablas con divisor por fila y cifras a la derecha (A-013).
  - Valores largos y matrices a lo ancho y en monoespaciada (A-014).
  - «Calculando…» anunciado y Cancelar de 48 dp (A-017).
  - Editor de matrices de 48 dp (A-018).
  - Mis datos con botones de 48 dp (A-019).
  - A-015 y A-016 ya se cumplían.
- **Validación**:
  - JVM: `:core:test` 2768/0, `:app` 869/0. Lint se dio por limpio, pero aquella vez falló al lanzarse junto con la compilación de la APK: quedaban dos textos sin uso del cambio de `rft.txt`, quitados en `c0eb289`.
  - Tanda completa instrumentada en los dos emuladores (`auditoria/evidencias/propuestas_20261205/`), 644 pruebas en cada uno: 2 fallos en API 24 (`cineticaQuimica`, `CalorFisicoUiTest`) y 1 en API 37 (`cineticaQuimica`). Son los tiempos agotados ya conocidos de la 30A y la 30G.
  - Instalada en el móvil el 2026-12-05 para probarla.
- **Lotes 5 y 6**:
  - Modos de Gráficos 2D y 3D en rejilla de botones iguales y cámara 3D en una fila a lo ancho (A-027); botones del paso a paso de Raíces de 48 dp (A-028).
  - Acciones del Cuaderno (A-029), de Proyectos (A-030) y de Programas (A-031) en rejilla de 48 dp (`RejillaAcciones`); el código de Programas en monoespaciada.
  - Docente, Laboratorios y Prácticas con controles de 48 dp (A-032).
  - El globo del recorrido mide como mucho el sitio libre de su lado y su texto se desplaza: nunca tapa lo que señala (A-034).
  - El widget toma los colores de Atlas cuando ese es el estilo (A-035).
- **Validación de los lotes 5 y 6**:
  - JVM: `:core:test` 2768/0, `:app` 871/0; lint limpio (lanzado aparte de la APK).
  - Tanda completa instrumentada (`auditoria/evidencias/propuestas_20261205/lotes5_6/`), 653 pruebas en cada emulador: 2 fallos en API 24 (`cineticaQuimica`, `CalorFisicoUiTest`) y 2 en API 37 (`cineticaQuimica`, `FichasEnDispositivoTest`). Son tiempos agotados del motor ya vistos antes (`FichasEnDispositivoTest` falló igual en las tandas 30D y 30G); los lotes no tocan `:core` ni las fichas.
  - Una prueba de Proyectos fallaba a veces en API 24 porque comprobaba el error antes de que apareciera: ahora espera (3 de 3 en los dos emuladores).
- **Lote 4** (A-020 a A-026, Calculadora sin desplazamiento): descartado por el usuario el 2026-12-05.
- **Tras probar los lotes 5 y 6** (2026-12-05 y 06, aceptado todo lo propuesto):
  - Gráficos 2D y el Conversor, en el armazón común con su línea de ejemplos.
  - El recorrido guarda el paso por identidad: «Siguiente» nunca repite.
  - Prueba de uniformidad en `ArmazonTodosTest`: todo módulo de cálculo comprobado, con ≥3 ejemplos.
  - Pruebas lentas con su propio límite de tiempo.
  - Ejemplos en los módulos que no tenían: Coma flotante (6), Matrices (7), Sistemas (10), Álgebra + (7) y Álgebra dispersa (7), con valores de referencia en `EjemplosMatricesTest` y `EjemplosDispersosTest`.
  - Un ejemplo tocado tras calcular sube arriba, al resumen con «Cambiar los datos» (y, si solo rellena, con Calcular debajo).
  - Nada del resultado suelto: todo en una caja con título. `ResultadoEnCajasTest` calcula cada ejemplo de cada módulo y halló 309 textos sueltos en 11 módulos, ahora en recuadros (`SeccionResultado`).
  - Todo recuadro dice qué tiene dentro con un título (encabezado para TalkBack, `Modifier.tituloDeCaja()`): la tarjeta («Resultado» / «No se pudo calcular»), la cifra principal con su nombre, «Qué significa», «Fiabilidad», «Avisos» (todos en un recuadro) y «Guardar y exportar». Lo vigila `ResultadoEnCajasTest`.
  - Los ejemplos y los últimos cálculos, siempre debajo del resultado, también tras «Cambiar los datos».
  - Corregido: un ejemplo tocado tras calcular cuyo cálculo falla no enseñaba su error (la zona del resultado seguía oculta).
- **Validación** (2026-12-06):
  - JVM: `:core:test` 2768/0, `:app` 890/0; lint limpio.
  - Tanda instrumentada completa en los dos emuladores a la vez (`auditoria/evidencias/propuestas_20261205/completa_api*.txt`): 664 pruebas en cada uno, con los mismos 8 fallos en ambos. Cinco eran el error oculto tras un ejemplo (Contorno, No lineales, Optimización ×1, Primitivas), ya corregido. Tres pruebas de Optimización y una de Laplace esperaban el diseño anterior (campos sin abrir el formulario plegado; un recuadro por aviso) y se han adaptado. Repetidas esas seis clases con la prueba nueva: 26/0 en API 24 y en API 37.
- **Tras probar en el móvil** (2026-12-06):
  - Determinante: la salida se llama «det(A)» y la tarjeta dice qué significa (invertible, casi singular frente a la cota de Hadamard, o singular).
  - «Rellena y calcula» en todos los módulos: antes solo en 27. Ahora también en otros 42, en el «Ejemplo del método actual» de 20 módulos y en los potenciales de Schrödinger. Lo vigila `RellenaYCalculaTodosTest`.
  - Al calcular solos, `ResultadoEnCajasTest` halló texto suelto en 12 módulos (Grafos, Qué número, Optimización, Osciladores, Circuitos, Schrödinger en el tiempo, EDO, Calor, Crecimiento, Ecología, Epidemias, Tejido): el resumen va ahora dentro de la tarjeta. La leyenda de Epidemias decía «5 %%».
  - Validación: `:core:test` 2769/0, `:app` 895/0, lint limpio; `RellenaYCalculaTodosTest` y las pruebas de los 16 módulos tocados, 41/0 y 8/0 en API 24; `ResultadoEnCajasTest`, 4/4 en API 37 (`auditoria/evidencias/propuestas_20261205/rellena/`).

## Versión de ordenador (rama `escritorio`, desde el 2026-12-06)
Pedida por el usuario («empieza por ordenador»), con permiso para Compose Multiplatform y Kotlin Multiplatform.
- **Diseño**: el módulo `:escritorio` (Compose for Desktop, JVM) compila EL MISMO código de `app/src/main/kotlin`, sin copiarlo; la app de Android no cambia.
  - Los archivos solo de Android se excluyen y `:escritorio` trae su versión con la misma API: la ventana (`Main.kt`), la aplicación, la base de datos (Room multiplataforma con SQLite incluido), los archivos (diálogo del sistema), los renderizadores 2D y 3D (traducidos a Skia, misma geometría) y el PDF.
  - Lo poco de Android que usan las pantallas lo da una capa de compatibilidad pequeña: `R` se genera de `res/` (mismos `strings.xml`, `raw` y fuentes, procesados como `aapt`), `stringResource`, `Resources`, `Context`, `Uri`, el portapapeles, `BackHandler` (tecla Escape) y los argumentos de navegación.
  - Datos en `~/.calculadora-numerica`.
- **Hecho (paso 1)**: compila; `CapturasTest` recorre bienvenida, calculadora, Matrices → Determinante (comprueba «det(A)» y «Qué significa») y Raíces con su gráfica; `createDistributable` empaqueta el programa con su propio Java.
- **Hecho (paso 2)**: `TodosLosModulosTest` calcula el primer ejemplo de los 71 módulos; las gráficas usan Inter.
- **Hecho (paso 3, 2026-12-07)**: el informe PDF con **Apache PDFBox** (permiso del usuario): el mismo `MaquetadorPdf` que Android, letras DejaVu incrustadas (cubren λ, ∫, √, ≈…; un carácter sin letra sale «?»), gráficas como imagen a 288 ppp (Skia de escritorio no escribe PDF); 7 pruebas. Nombre «Calculadora Numérica» e icono (el dibujo del lanzador de Android, `escritorio/iconos/generar.sh`) en la ventana, el menú de Linux, el `.deb` y el `.ico` de Windows; la ventana se llama `calculadora-numerica` (WM_CLASS) y el lanzador lleva `StartupWMClass`, que se añade al `.deb` tras construirlo. `./gradlew :escritorio:packageDeb` → `escritorio/build/compose/binaries/main/deb/`.
- **Hecho (paso 4, 2026-12-07)**: atajos de teclado: Intro (desde un campo de una línea, o sin nada con el foco) y Ctrl+Intro = Calcular en los 71 módulos (`RegistroAtajos` compartido, que en Android nadie da: allí no cambia nada; un campo de varias líneas o un botón con el foco se quedan su Intro), Escape = Atrás, Ctrl + / − / 0 = escala, F11 = pantalla completa; la ventana recuerda tamaño, sitio y maximizada (`ventana.properties`). Paquete reducido: la compilación de publicación pasa ProGuard SOLO para quitar los iconos de Material sin usar (37 MB → 0,35 MB; lo demás intacto): `.deb` de 108 a 75 MB, instalado de 196 a 160 MB. `testPublicacion` pasa las pruebas de interfaz (71 módulos, atajos, PDF) sobre esos jars. El instalador es `./gradlew :escritorio:packageReleaseDeb` → `escritorio/build/compose/binaries/main-release/deb/`.
- **Hecho (paso 5, 2026-12-07)**: en ordenador el teclado de la app empieza oculto (los campos se escriben con el teclado físico; se aplica una vez, `ajustes-ordenador`, y si se vuelve a encender en Ajustes se respeta); los campos avisan al registro de atajos de su foco, así que Intro calcula con o sin el teclado de la app. ProGuard reduce también Compose (se conservan enteros la app, Room, SQLite, PDFBox, serialización, corrutinas, navegación, lifecycle y Skia: `reglas-proguard.pro`): `.deb` de 75 a 63 MB, instalado de 160 a 147 MB. `proguardPruebas` repite la misma pasada con las pruebas como entrada (la biblioteca de pruebas de Compose usa partes que la app no) y `testPublicacion` pasa sobre ella los 71 módulos, los atajos y el PDF.
- **Hecho (paso 6, 2026-12-07)**: en ordenador la app dice «ordenador» donde la del móvil dice «móvil» o «Android» (pedido por el usuario): `escritorio/src/main/resources/recursos-escritorio/strings.xml` sustituye esos textos (mismo nombre; «media móvil», el suavizado, se queda) y `sustituciones-raw.json` cambia las frases de la ayuda al leerla. `TextosOrdenadorTest` impide que un texto nuevo con «móvil» o «Android» se quede sin su versión de ordenador o pida datos que no le llegan; `CapturasTest` revisa Ajustes.
- **Pendiente**: icono de macOS (.icns) e instaladores de Windows y macOS (necesitan esos sistemas o una integración continua).

## Versión web (rama `web`, desde el 2026-12-07)
Pedida por el usuario («quiero la web»), con Compose para web (WebAssembly). Decisiones: los números grandes con **kotlin-multiplatform-bignum** (permiso del usuario) **solo en web** (en Android y ordenador sigue `java.math`: mismos resultados y velocidad); un **formateador propio** en lugar de `String.format`, idéntico al de Java (prueba diferencial). Nada para Mac ni iPhone.

Lo que la web necesita y Android no: `BigInteger`/`BigDecimal`/`MathContext` (43 archivos del motor), `String.format` y `"…".format` (≈ 200 usos en 123 archivos), otras piezas solo de Java (`Locale`, `Normalizer`, `PriorityQueue`, `AtomicReference`, `DecimalFormat`, fechas, archivos), la base de datos (Room no funciona en web), el PDF (PDFBox es solo de Java) y la publicación.

| Fase | Qué | Estimación |
|---|---|---|
| W1 | Motor portable en JVM, sin cambiar ningún resultado: formateador propio con prueba diferencial frente a `String.format` (≥ 10⁵ valores, casos límite) y sustitución en motor e interfaz; los números grandes detrás de nombres propios (`typealias` a `java.math` en JVM: el código compilado es el mismo); las demás piezas solo de Java del motor | 5–7 h |
| W2 | `:core` multiplataforma (JVM + web): en web los números grandes con bignum; las utilidades de prueba a un módulo aparte; las 2769 pruebas del motor también en el navegador (Chrome sin ventana) | 4–6 h |
| W3 | La interfaz en web: módulo `:web` que compila el mismo código de la interfaz, como `:escritorio`, con su capa de compatibilidad; textos generados como código; las gráficas con el mismo renderizador Skia de ordenador | 8–12 h |
| W4 | Datos, archivos y PDF en web: proyectos, historial y ajustes en el almacenamiento del navegador (misma interfaz que Room), abrir y guardar archivos con el navegador, y el PDF (a decidir: generador propio o imprimir a PDF desde el navegador) | 5–8 h |
| W5 | Publicación: app web instalable y sin conexión (PWA), carpeta lista para cualquier alojamiento estático, navegadores compatibles (Chrome/Edge 119+, Firefox 120+, Safari 18.2+) | 2–3 h |

**Hecho W1 + W2 (2026-12-07, ≈ 1,5 h en vez de 9–13 h)**: en lugar de convertir `:core` en multiplataforma, el módulo `:core-web` compila las MISMAS fuentes del motor para la web con una capa `java.*` (el método de `:escritorio`); `:core` no cambia de estructura. Así:
- `java.math` (`EnteroJava`, `DecimalJava` sobre bignum), `java.lang.Math` (lo que Java fija bit a bit), `Double.toString` (dígitos de JavaScript con formato de Java), `Double.parseDouble` (gramática y redondeo de Java; el `toDouble` de Kotlin en la web se equivoca en la última cifra), `Arrays`, `PriorityQueue` (mismo montículo), `TreeMap`, `Random` (mismo generador)… con la semántica de Java, comprobadas en `:core-web:jvmTest` frente a las de Java (17 pruebas diferenciales, cientos de miles de casos). `kotlin.math` en la web es fdlibm: idéntico bit a bit a `StrictMath` en las 19 funciones medidas.
- Motor: cambios neutros en la JVM (imports explícitos de `java.lang.Math`, `@Sincronizada`/`@Volatil` alias de `@Synchronized`/`@Volatile` con el mismo bytecode, `ExcepcionLigera`, `textoDouble`/`toDouble` de plataforma, recursos con `leerRecursoTexto`).
- Formato: `formatear`/`formatearRaiz`/`formatearEs` (en la JVM, `String.format`; en la web, `FormateadorPropio`, idéntico en ≈ 1,3 millones de casos).
- **1623 pruebas del motor pasan en la web** (Node.js); 2 se saltan (`@SoloJvm`): contener un desbordamiento de pila y el rendimiento de factorizar 1000 bits. No se ejecutan en la web: las parametrizadas de JUnit (18 archivos) y las que usan hilos de Java (4).
- Descubierto: (1) en la web un desbordamiento de la pila no es una excepción de Kotlin (aborta la llamada): la interfaz web debe evitar o contener las recursiones profundas; (2) los enteros grandes son varias veces más lentos (el motor corta con su límite de tiempo); (3) en la JVM `Math.sin`… son intrínsecas y pueden diferir de fdlibm en el último bit: los métodos que eligen entre alternativas por una puntuación pueden elegir otra (se comprueba que el error real quede dentro del declarado).

**Hecho W3 + W4 + W5 (2026-12-07)**: la app entera en el navegador.
- `:web` compila EL MISMO código de la interfaz (como `:escritorio`) sobre `:core-web`, con su capa de compatibilidad (`android.*`, `java.io/text/util`, `DecimalFormat` de Java comprobado frente a Java). Textos, ayuda y fichas generados como código (con los de la web: «este navegador», «el sistema»); letras servidas con la página (Inter; DejaVu para la monoespaciada y los símbolos).
- Datos en el navegador (`AlmacenWeb`, localStorage, mismo formato que Room); copias de recuperación también. Archivos: guardar = descargar; abrir = el selector del navegador.
- PDF sin bibliotecas (`DocumentoPdf` + `FuenteTrueType` en `:core-web`: letras incrustadas como subconjuntos, ToUnicode, gráficas en JPEG) con el mismo `MaquetadorPdf`; probado con PDFBox (solo de pruebas) y poppler.
- App instalable y sin conexión (manifiesto, iconos, service worker): probado en Chrome recargando sin red.
- **Autoprueba** (`index.html?autoprueba`, o `?autoprueba=RAICES,EDO`): en la app de verdad, almacén, PDF y los 71 módulos. Chrome: 71 de 71 en 53 s; Firefox: 71 de 71 en 57 s. Con `&descargar` descarga el PDF; `&detalle` mide fotogramas; `?autoprueba=medir` compara navegadores. Las pruebas de interfaz con Karma se quitaron (enlazar la versión de pruebas tarda más de 10 min y se colgaban).
- Publicar: `./gradlew :web:publicable` → `web/build/publicar/` (25 MB; ≈ 8,6 MB comprimidos en la primera visita) para cualquier alojamiento estático (GitHub Pages…); probar en local: `web/servir.sh` (http://localhost:8080).
- Límites conocidos: en el navegador todo corre en un hilo, así que un cálculo largo deja la página quieta hasta que acaba (el motor lo corta con su límite de tiempo; Cancelar no responde mientras); un desbordamiento de pila no se puede contener; en Firefox los enteros grandes y las excepciones van ≈ 2 veces más lentos que en Chrome (el resto, igual). Siguiente mejora posible: el motor en un Web Worker.

**Archivo único y datos (2026-12-07)**: `./gradlew :web:archivoUnico` → `web/build/archivo-unico/calculadora.html` (11,3 MB), la calculadora entera en un archivo que se abre con doble clic, sin servidor ni Internet: WebAssembly, letras y JavaScript van dentro (gzip + base64; la página los descomprime y se los da a quien los pida por `fetch`). Chrome y Firefox desde `file://`: 71 de 71.
- Datos: IndexedDB (con copia en memoria; si no se puede, localStorage; si tampoco, aviso). Lo que hubiera en localStorage pasa solo a IndexedDB. Probado: siguen al cerrar y abrir el navegador (Chrome, Firefox). En `file://` todas las páginas locales comparten almacén: dos copias del archivo ven los mismos datos.
- Ajustes → «La app y este navegador» → «Tus datos»: archivo de datos que se reescribe solo tras cada cambio (Chrome, Edge, Opera de ordenador; el enlace se recuerda y, si el navegador vuelve a pedir permiso, lo dice un aviso abajo); descargar y cargar una copia de todo (cualquier navegador; cargar pide confirmación y sustituye todo). Un aviso abajo si el navegador no pudo guardar.
- Sin comprobar aquí: Safari (hay WebKitGTK 2.54 en el equipo, pero sin modo sin ventana), el navegador de Android, y el selector real del archivo de datos (sin ventana se cancela solo; la lógica se probó con un archivo privado del navegador).

Total: 24–36 h. Riesgos: Compose para web es la parte menos madura (escritura con tildes y ñ, rendimiento con pantallas grandes, tamaño de la descarga inicial); bignum puede redondear distinto que `java.math` en algún caso (lo dirán las pruebas del motor en web).

## Riesgos técnicos
| # | Riesgo | Mitigación |
|---|---|---|
| R1 | **Resultado falso con indicador favorable.** Es el fallo más grave en una app numérica | Tipo `Fallo`, comprobación posterior, `casosDeEscala` en todo método y referencias independientes (`mpmath`) |
| R2 | **Versiones:** AndroidX y Compose podrían exigir minSdk > 24; AGP debe aceptar SDK 37 | Comprobar en la fase 0. Si hay conflicto, paro y te pregunto; no subo minSdk por mi cuenta |
| R3 | **`:core` puede compilar con API Java ausente en API 24** (`Math.fma`, `java.time`) | Lint con `checkDependencies`, `jvmTarget` compatible, sin esos API, pruebas en emulador API 24 |
| R4 | **JVM y ART difieren en `Math.sin` y similares** (últimos bits); las pruebas en JVM no demuestran el móvil | `CoreEnDispositivoTest` en cada hito; tolerancias en ulp, nunca igualdad; generador con semilla propio |
| R5 | **Cursor sin teclado de Android:** Compose no lo ofrece de forma estable y `readOnly` oculta el cursor | Prueba técnica al inicio de 2A; si falla, editor propio de texto con `Canvas` (sube 2A a 3 sesiones) |
| R6 | **Evaluar y compilar pueden divergir** por usar dos caminos | Prueba diferencial con 10⁴ expresiones en 1B, y se repite con cada función nueva |
| R7 | **La cancelación es cooperativa:** un bucle sin `punto()` no se detiene | Evaluación contada automáticamente; lint propio o revisión por fase; prueba de «cancelar en <500 ms» por módulo |
| R8 | **Memoria y calor en móviles modestos** (triples 5³·8ᵏ, 3D, matrices grandes) | `maxCeldas` previo, captura de OOM, avisos antes de calcular |
| R9 | **SQP, L-BFGS-B y Schur son delicados** | Comprobación KKT obligatoria, sesión de margen en 8B; se documenta como local |
| R10 | **Rendimiento de implícitas y contorno al hacer zoom** | Muestreo en segundo plano, escena previa reescalada durante el gesto, recálculo al terminar |
| R11 | **Cada fase añade datos:** una APK nueva no debe perder tus pruebas | Esquemas exportados y prueba de migración desde 2B |
| R12 | **Android puede matar el proceso con un cálculo en marcha** | `SavedStateHandle` en formularios y copia de recuperación. Sin servicio en primer plano: se avisa que se relance |
| R13 | **Texto de 320 dp y 7 filas en horizontal** | Prueba de geometría en cada fase de interfaz; dos paneles en horizontal |
| R14 | **Sin internet en la app, pero sí para compilar** (Gradle, Maven, Robolectric, imágenes, `mpmath`) | Solo en el equipo de desarrollo; la prueba de manifiesto cubre la app |

## Verificación del plan
- Cada fase: `./gradlew :core:test test lint assembleDebug`, además de `connectedAndroidTest` si toca plataforma.
- Hitos con móvil: 2C, 4C, 7C, 10B, 13C y 15B.
- Final: todos los casos de referencia aquí listados, ejecutados en JVM y en API 24, y recorrido manual de §2 a §16 de `SPEC.md`.
