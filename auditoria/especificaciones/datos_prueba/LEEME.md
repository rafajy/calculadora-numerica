# Datos de prueba de la auditoría

Ficheros generados el 2026-11-28 para los flujos de `../ESPECIFICACIONES_BORRADOR.md` (sección 10.1).
Ninguno contiene datos reales.

| Fichero | Para | Contenido |
|---|---|---|
| `puntos_coma_decimal.csv` | FLUJO-05, REQ-043/067 | BOM, cabecera `x;y`, `;`, CRLF; (0,1), (1,3), (2,7): Newton/Lagrange en 1,5 = 4,75; spline natural = 4,8125 |
| `puntos_punto_decimal.csv` | REQ-043 | Sin cabecera, `,` como separador y punto decimal |
| `tabulada.csv` | REQ-034 | (0,0), (1,2), (3,3): `t(2)` = 2,5; `t(4)` = error |
| `csv_erroneo.csv` | REQ-034/043 | Abscisas no crecientes (fila 3) y texto en una celda (fila 5): debe dar error con fila y columna |
| `regresion_atipicos.csv` | REQ-068 | y = 2 + 3x con dos atípicos (x = 3 y x = 7) y pesos en la 3.ª columna (0,5 en x = 5) |
| `matriz_3x3.csv` | REQ-201/061 | La matriz de `[[2,1,-1],[-3,-1,2],[-2,1,2]]` (con b = [8,-11,-3] → x = (2, 3, -1)) |
| `bcsstk01.mtx` | REQ-201 | Matrix Market real (Harwell-Boeing BCSSTK01, 48×48, simétrica), copiada de las pruebas del proyecto |
| `expresiones_ascii.txt` | REQ-020…036 | Expresiones y resultados esperados escritos en ASCII |

Para usarlos en el dispositivo hay que copiarlos a Descargas, por ejemplo:
`adb -s <serial> push auditoria/especificaciones/datos_prueba/. /sdcard/Download/auditoria/`
(la configuración del kit pide confirmación para `adb push`).

**Falta (PENDIENTE):** un proyecto JSON. Se genera exportándolo desde la propia app en el FLUJO-04.
