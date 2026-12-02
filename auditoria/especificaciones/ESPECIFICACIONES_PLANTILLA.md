# Especificaciones de [Nombre de la app]

> Rellena esta plantilla (o pon aquí tus documentos de especificación: PDF, Word, Markdown...).
> Lo que más ayuda a una auditoría: requisitos numerados, cada uno con criterios de aceptación
> comprobables ("Dado / Cuando / Entonces") y datos de prueba concretos.

## 1. Identificación
| Campo | Valor |
|---|---|
| Nombre de la app | |
| applicationId | com.ejemplo.miapp |
| Versión auditada (versionName / versionCode) | |
| Android mínimo / objetivo | minSdk __ / targetSdk __ |
| Dispositivos objetivo | móviles / tabletas / plegables; orientación vertical u horizontal |
| Idiomas | es, en... |
| Backend / entorno de pruebas | URL, o "sin backend" |

## 2. Usuarios y roles
| Rol | Qué puede hacer | Cuenta de prueba |
|---|---|---|
| Usuario normal | | tester@ejemplo.com |
| Administrador | | |

## 3. Requisitos funcionales
Un bloque por requisito. Prioridad: Alta (imprescindible), Media, Baja.

### REQ-001 — [Título corto, p. ej. Inicio de sesión con correo y contraseña]
- **Prioridad:** Alta
- **Pantalla(s):** Login
- **Descripción:** El usuario accede con su correo y contraseña.
- **Criterios de aceptación:**
  1. *Dado* un usuario registrado, *cuando* introduce correo y contraseña correctos y pulsa "Entrar",
     *entonces* ve la pantalla principal en menos de 3 s.
  2. *Dado* una contraseña incorrecta, *cuando* pulsa "Entrar", *entonces* ve el mensaje
     "Correo o contraseña incorrectos" y los campos conservan el correo.
  3. *Cuando* algún campo está vacío, el botón "Entrar" está desactivado.
  4. La sesión se mantiene al cerrar y reabrir la app.
- **Datos de prueba:** tester@ejemplo.com / CambiaEsto123
- **Casos límite conocidos:** correo con mayúsculas, espacios al final, contraseña de 64 caracteres.

### REQ-002 — [Título]
- **Prioridad:**
- **Pantalla(s):**
- **Descripción:**
- **Criterios de aceptación:**
  1.
- **Datos de prueba:**

## 4. Flujos críticos (de principio a fin)
| ID | Flujo | Pasos | Resultado esperado |
|---|---|---|---|
| FLUJO-01 | Alta y primer uso | Instalar > abrir > onboarding > registro > pantalla principal | Usuario creado y sesión iniciada |
| FLUJO-02 | | | |

## 5. Requisitos no funcionales
| ID | Requisito | Objetivo medible |
|---|---|---|
| RNF-01 | Arranque en frío | < 2 s en dispositivo de gama media |
| RNF-02 | Funcionamiento sin conexión | Consultar datos ya descargados; mensaje claro al intentar enviar |
| RNF-03 | Rotación / cambio de configuración | No se pierden datos escritos ni la posición |
| RNF-04 | Accesibilidad | Todos los botones con descripción; textos legibles al 200 % |
| RNF-05 | Seguridad | Sin datos sensibles en logs; tráfico solo HTTPS |
| RNF-06 | Permisos | La app funciona (limitada) si se deniega cualquier permiso |

## 6. Comportamientos esperados ante errores
- Sin conexión: [qué debe mostrar]
- Error del servidor: [qué debe mostrar]
- Sesión caducada: [qué debe pasar]

## 7. Fuera de alcance
- [Funciones que NO deben auditarse en esta versión]

## 8. Fallos conocidos (no reportar de nuevo)
- [ID / descripción]
