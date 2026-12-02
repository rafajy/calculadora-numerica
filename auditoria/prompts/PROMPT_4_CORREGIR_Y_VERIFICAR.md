# PROMPT 4 — Corregir fallos y verificar (Claude Code; vale para emulador o USB)

> Cómo usarlo: `bash auditoria/auditar_emulador.sh --corregir "BUG-001 BUG-003"` (o `auditar_usb.sh`,
> o `--corregir todos`). Dentro de Claude Code: `/verificar-correcciones BUG-001 BUG-003`.

---

Corrige los fallos [BUG-xxx / todos los críticos y altos] de `auditoria/INFORME_AUDITORIA.md`.

Antes de empezar, estima el tiempo de cada fallo (diagnóstico, test, corrección, verificación) y el total.

Para CADA fallo, en orden de severidad:
1. Relee la ficha (pasos, causa raíz). Confirma la causa leyendo el código actual; si el informe se
   equivocaba, dilo y corrige el diagnóstico.
2. Escribe primero un test que reproduzca el fallo y compruébalo FALLANDO:
   - lógica (ViewModel, repositorio, validaciones): test unitario (`38_tests_gradle.sh unit`);
   - interfaz o integración: test instrumentado (Espresso/Compose) o flujo Maestro en `auditoria/maestro/`.
3. Aplica la corrección mínima. No refactorices código no relacionado ni cambies dependencias sin
   preguntarme.
4. Pasa el test (debe pasar), compila (`38_tests_gradle.sh compilar`), reinstala
   (`30_instalar_lanzar.sh`) y repite en el dispositivo los pasos exactos de la ficha, con captura como
   evidencia del comportamiento corregido.
5. Commit separado: `fix(BUG-xxx): descripción breve` (si el proyecto usa git; no hagas push).
6. Actualiza la ficha en el informe: estado "Corregido y verificado", ficheros cambiados, test añadido,
   evidencia nueva y tiempo empleado (estimado frente a real).

Al terminar todos:
7. Regresión: `38_tests_gradle.sh todos`, `39_maestro.sh` y `34_ciclo_vida.sh rotacion fondo muerte`
   sobre los flujos críticos. Si algo que antes funcionaba falla ahora, es un BUG nuevo de regresión:
   arréglalo antes de dar por terminado.
8. Resumen: fallos corregidos, los que no has podido corregir y por qué, tests añadidos y resultado
   de la regresión.
