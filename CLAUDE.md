# Calculadora numérica Android (ruta B: Kotlin + Compose) – instrucciones para Claude

## Contexto
- Especificación funcional: @SPEC.md (léela antes de cada fase).
- Plan por fases: @PLAN.md (marca cada fase como hecha al terminarla).
- Si un prompt menciona Web Workers, `npm test`, `npm run test:ui` o `assets/engine`, tradúcelo
  a esta arquitectura: corrutinas cancelables, `./gradlew :core:test`, pruebas de interfaz de
  Compose y módulo `:core`.

## Arquitectura (no cambiar sin preguntarme)
- Módulo `:core`: Kotlin/JVM puro, SIN dependencias de Android. Contiene todos los algoritmos,
  un paquete por área: expr, roots, deriv, quad, multi, linalg, sparse, nonlinear, opt,
  interp, ode, bvp, units. Toda la lógica matemática vive aquí.
- Módulo `:app`: Android con Kotlin + Jetpack Compose (Material 3).
  - MVVM: ViewModel + StateFlow; la interfaz solo muestra estado y envía eventos.
  - Cálculos en corrutinas sobre Dispatchers.Default, cancelables (botón Cancelar), con
    límite de tiempo y de evaluaciones; progreso visible en cálculos largos.
  - Persistencia: Room (proyectos, variables, funciones, matrices, historial, ajustes);
    exportar/importar proyectos en JSON.
  - Gráficos 2D y proyección 3D: Canvas de Compose propio.
  - PDF con android.graphics.pdf.PdfDocument; exportación de archivos (PDF, PNG, CSV, JSON)
    mediante el selector de documentos del sistema (ACTION_CREATE_DOCUMENT).
- Gradle Kotlin DSL + `libs.versions.toml`, versiones estables compatibles entre sí.
- minSdk 24. SIN permiso INTERNET ni permisos peligrosos. App 100 % offline.
- No añadir librerías sin mi permiso (excepción: librerías de pruebas).

## Comandos
- Pruebas del motor:     ./gradlew :core:test        (rápido; ejecutar SIEMPRE)
- Todas las pruebas JVM: ./gradlew test
- Pruebas de interfaz:   ./gradlew :app:connectedAndroidTest   (requiere móvil o emulador)
- Lint:                  ./gradlew lint
- APK de depuración:     ./gradlew assembleDebug
                         -> app/build/outputs/apk/debug/app-debug.apk
- Instalar en el móvil:  adb install -r app/build/outputs/apk/debug/app-debug.apk

## Normas
- Cada método numérico tiene pruebas JUnit con valores de referencia y tolerancias explícitas.
  Escribe la prueba ANTES de la implementación.
- Nunca des una fase por terminada si fallan las pruebas o la compilación.
- Si un método no converge: error tipado (sealed class) con mensaje en español; nunca NaN en
  silencio.
- Cada resultado devuelve un tipo común con: valor, errorEstimado, residuo, iteraciones,
  criterio de parada y avisos.
- Expresiones solo mediante el AST de `:core/expr` (prohibido cualquier motor de scripting o eval).
- Tolerancias relativas a la escala del problema (deben funcionar con datos de 1e-8 y de 1e8).
- Textos de la interfaz en español, en strings.xml.
- Funciones pequeñas con KDoc que indique el método numérico y su referencia bibliográfica.
- Al acabar cada fase: resumen de cambios, qué probar en el móvil y mensaje de commit.

## Auditoría funcional
- @auditoria/CLAUDE_AUDITORIA.md
