# Informe de auditoría funcional — [App] [versión]

| Campo | Valor |
|---|---|
| Fecha | |
| Modalidad | Chat (estática + simulación) / Claude Code + emulador / Claude Code + móvil USB |
| Dispositivo(s) | p. ej. Emulador Pixel 7 API 35; Samsung A54 Android 14 |
| APK | nombre, versionName, versionCode, firma (debug/release) |
| Especificaciones | ficheros y versión |
| Sesión de evidencias | auditoria/evidencias/AAAAMMDD_HHMMSS_modo/ |

## 1. Resumen ejecutivo
- Estado general: [Apta / Apta con reservas / No apta para publicar]
- Fallos: Críticos __ · Altos __ · Medios __ · Bajos __ · Dudas de especificación __
- Requisitos: OK __ · Fallo __ · Parcial __ · No probados __ (de __)
- Riesgos principales (3-5 líneas):

## 2. Tabla de fallos
| ID | Título | Severidad | Requisito | Frecuencia | Confianza | Fichero:línea | Estado |
|---|---|---|---|---|---|---|---|
| BUG-001 | | Crítica | REQ-001 | Siempre / Intermitente (n/m) | Reproducido / Probable | | Abierto |

## 3. Fichas de fallo

### BUG-001 — [Título descriptivo: qué falla, dónde y cuándo]
- **Severidad:** Crítica · **Requisito:** REQ-001 (criterio 2) · **Frecuencia:** 3/3
- **Entorno:** dispositivo, Android, versión de la app, estado de partida (instalación limpia, sesión iniciada...)
- **Pasos para reproducir:**
  1.
  2.
- **Resultado esperado:** (cita literal del criterio de aceptación)
- **Resultado obtenido:**
- **Evidencias:** `capturas/0xx_....png`, `logs/logcat_....txt` (líneas xxx-yyy), salida de comando
- **Causa raíz:** `app/src/main/java/.../LoginViewModel.kt:57` — explicación
- **Corrección propuesta:**
  ```diff
  - código actual
  + código corregido
  ```
- **Test de regresión propuesto:** tipo y descripción (o ruta del flujo Maestro)
- **Estado:** Abierto / Corregido y verificado (fecha, commit, evidencia)

## 4. Resultados de las pruebas automáticas
| Prueba | Resultado | Observaciones |
|---|---|---|
| Compilación / lint | | |
| Tests unitarios / instrumentados | | |
| Análisis estático (manifest, permisos, firma) | | |
| Ciclo de vida (rotación, fondo, muerte del proceso, oscuro, letra, red, doze) | | |
| Permisos denegados | | |
| Estrés (monkey: eventos, semilla) | | |
| Rendimiento (arranque frío/caliente, jank, memoria) | | |
| Flujos Maestro | | |

## 5. Tiempos
| Fase / prueba | Estimado | Real | Desviación | Observaciones |
|---|---|---|---|---|
| Parte automática (detalle en tiempos.txt) | | | | |
| REQ-001 | | | | |
| … | | | | |
| **Total** | | | | |

Duración total de la auditoría: __ · Pruebas que más se desviaron y por qué: __

## 6. Dudas sobre las especificaciones
| ID | Requisito | Duda | Comportamiento actual | Propuesta |
|---|---|---|---|---|

## 7. Requisitos no verificados
| Requisito | Motivo | Cómo verificarlo |
|---|---|---|

## 8. Recomendaciones (no son fallos)
-
