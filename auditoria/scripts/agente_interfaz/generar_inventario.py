#!/usr/bin/env python3
"""Genera el inventario de la app para el paquete del agente externo de interfaz.

Lee el código (catálogo de módulos, campos, tareas, componentes comunes, rutas y ajustes) y strings.xml, y escribe en
<salida>/inventario/ unos Markdown que un agente puede leer sin abrir el código. Uso:

    python3 -I generar_inventario.py <raíz del proyecto> <carpeta de salida>
"""
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

raiz = Path(sys.argv[1])
salida = Path(sys.argv[2]) / "inventario"
salida.mkdir(parents=True, exist_ok=True)
fuente = raiz / "app/src/main/kotlin/es/rafael/calcnumerica/nativa"


def leer_strings():
    """Los textos de strings.xml (con plurales, la forma «other»), ya sin los escapes de Android."""
    arbol = ET.parse(raiz / "app/src/main/res/values/strings.xml")
    textos = {}
    for e in arbol.getroot():
        nombre = e.get("name")
        if e.tag == "string":
            t = "".join(e.itertext())
        elif e.tag == "plurals":
            otros = [i for i in e if i.get("quantity") == "other"] or list(e)
            t = "".join(otros[0].itertext()) if otros else ""
        else:
            continue
        textos[nombre] = t.replace("\\'", "'").replace('\\"', '"').replace("\\n", " ⏎ ").strip()
    return textos


S = leer_strings()


def s(clave):
    return S.get(clave, f"({clave})")


# ------------------------------------------------------------------ módulos
catalogo = (fuente / "dominio/Catalogo.kt").read_text()
modulos = re.findall(r"^\s*([A-Z_0-9]+)\(Nivel\.(\w+), R\.string\.(\w+), (\w+), R\.string\.(\w+)\)", catalogo, re.M)
tareas = dict(re.findall(r"Modulo\.([A-Z_0-9]+) -> R\.string\.(tarea_\w+)", (fuente / "dominio/Tareas.kt").read_text()))
campos = {}
for nombre_campo, clave, cuerpo in re.findall(r"^\s*([A-Z_]+)\(R\.string\.(campo_\w+), 0x\w+, 0x\w+, listOf\(([^)]*)\)\)", (fuente / "dominio/Campos.kt").read_text(), re.M):
    for m in re.findall(r"Modulo\.([A-Z_0-9]+)", cuerpo):
        campos[m] = s(clave)
NIVEL = {"SIMPLE": "Sencillo", "INTERMEDIO": "Intermedio", "AVANZADO": "Avanzado"}

lineas = [
    "# Inventario de módulos",
    "",
    f"La app tiene **{len(modulos)} entradas de catálogo** (algunas comparten pantalla: Explorador, Gráficos avanzados y Parámetros abren Gráficos 2D).",
    "Cada módulo se identifica por su **ID** (el nombre del enum `Modulo`); úsalo en las propuestas. «Nivel» es el nivel de uso mínimo en el que aparece",
    "(Sencillo ⊂ Intermedio ⊂ Avanzado). «Campo» es su grupo del catálogo, con su color de acento.",
    "",
    "| # | ID | Nombre | Nivel | Campo | Tarea (lenguaje llano) | Descripción (métodos) | Ruta |",
    "|---|---|---|---|---|---|---|---|",
]
for k, (mid, nivel, nombre, ruta, desc) in enumerate(modulos, 1):
    tarea = s(tareas[mid]) if mid in tareas else "—"
    celda = lambda t: t.replace("|", "\\|")
    lineas.append(f"| {k} | `{mid}` | {celda(s(nombre))} | {NIVEL.get(nivel, nivel)} | {celda(campos.get(mid, '—'))} | {celda(tarea)} | {celda(s(desc))} | `{ruta}` |")
(salida / "modulos.md").write_text("\n".join(lineas) + "\n")

# ------------------------------------------------------------------ campos
lineas = ["# Campos del catálogo (grupos de módulos con su color)", "", "| Campo | Color claro | Color oscuro | Módulos |", "|---|---|---|---|"]
for nombre_campo, clave, claro, oscuro, cuerpo in re.findall(r"^\s*([A-Z_]+)\(R\.string\.(campo_\w+), 0xFF(\w{6}), 0xFF(\w{6}), listOf\(([^)]*)\)\)", (fuente / "dominio/Campos.kt").read_text(), re.M):
    lineas.append(f"| {s(clave)} (`{nombre_campo}`) | #{claro} | #{oscuro} | {', '.join(re.findall(r'Modulo\.([A-Z_0-9]+)', cuerpo))} |")
(salida / "campos.md").write_text("\n".join(lineas) + "\n")

# ------------------------------------------------------------------ componentes comunes (KDoc de lo público)
def kdocs(archivo: Path):
    texto = archivo.read_text()
    patron = re.compile(r"/\*\*((?:(?!\*/).)*)\*/\s*((?:@[\w.]+(?:\([^)]*\))?\s*)*)((?:private |internal |public )?(?:fun|class|object|enum class|data class|val|const val)\s+[^\n{=]*)", re.S)
    for m in patron.finditer(texto):
        firma = m.group(3).strip()
        if firma.startswith("private"):
            continue
        cuerpo = "\n".join(l.strip().lstrip("*").strip() for l in m.group(1).strip().splitlines())
        yield firma, re.sub(r"\n(?!\n)", " ", cuerpo).strip()


lineas = [
    "# Componentes comunes de la interfaz (`ui/componentes/` y otros compartidos)",
    "",
    "Son las piezas que usan todas las pantallas de cálculo: cambiar una de ellas cambia los 82 módulos a la vez. Cuando una propuesta afecte a",
    "muchos módulos, lo ideal es que diga qué componente cambiar. Texto sacado de la documentación (KDoc) del código.",
    "",
]
compartidos = sorted((fuente / "ui/componentes").glob("*.kt")) + [fuente / "ui/FormatoNumero.kt", fuente / "ui/EscalaInterfaz.kt", fuente / "ui/TextoMatematico.kt", fuente / "ui/Formularios.kt"]
compartidos += sorted((fuente / "ui/teclado").glob("*.kt")) + sorted((fuente / "ui/recorrido").glob("*.kt")) + sorted((fuente / "ui/iconos").glob("*.kt"))
for f in compartidos:
    if not f.exists():
        continue
    entradas = list(kdocs(f))
    if not entradas:
        continue
    lineas += [f"## `{f.relative_to(fuente)}`", ""]
    for firma, doc in entradas:
        firma = re.sub(r"\s+", " ", firma)[:160]
        lineas += [f"- **`{firma}`** — {doc}", ""]
(salida / "componentes_comunes.md").write_text("\n".join(lineas) + "\n")

# ------------------------------------------------------------------ pantallas (rutas de navegación)
nav = (fuente / "ui/AppNav.kt").read_text()
rutas = re.findall(r"const val ([A-Z_0-9]+) = ([^\n]+)", nav[nav.find("object Rutas"):])
lineas = ["# Pantallas (rutas de navegación de `ui/AppNav.kt`)", "", "| Constante | Ruta |", "|---|---|"]
for c, v in rutas:
    lineas.append(f"| `{c}` | `{v.strip()}` |")
(salida / "pantallas.md").write_text("\n".join(lineas) + "\n")

# ------------------------------------------------------------------ ajustes (con su texto visible)
aj = (fuente / "datos/AjustesApp.kt").read_text()
lineas = ["# Ajustes de la app (`datos/AjustesApp.kt`)", "", "Cada ajuste, su valor por omisión y su documentación. Los textos visibles están en `textos/strings.xml` con el prefijo `aj_`.", ""]
for doc, campo in re.findall(r"/\*\*((?:(?!\*/).)*)\*/\s*\n\s*val (\w+: [^\n]+)", aj, re.S):
    doc = " ".join(l.strip().lstrip("*").strip() for l in doc.strip().splitlines())
    lineas.append(f"- **`{campo.rstrip(',')}`** — {doc}")
lineas += ["", "## Textos de la pantalla de Ajustes", ""]
lineas += [f"- `{k}`: {v}" for k, v in S.items() if k.startswith("aj_")]
(salida / "ajustes.md").write_text("\n".join(lineas) + "\n")

# ------------------------------------------------------------------ glosario y textos de ayuda
lineas = ["# Textos de ayuda, glosario y ¿Qué hago aquí?", ""]
for prefijo, titulo in [("gl_", "Glosario (términos subrayados con puntos)"), ("qh_", "¿Qué hago aquí? (tres pasos por pantalla)"), ("ay_", "Ayuda"), ("bv_", "Bienvenida"), ("rc_", "Recorrido con globos"), ("ini_", "Inicio")]:
    entradas = [(k, v) for k, v in S.items() if k.startswith(prefijo)]
    if entradas:
        lineas += [f"## {titulo} (`{prefijo}*`)", ""] + [f"- `{k}`: {v}" for k, v in entradas] + [""]
(salida / "textos_de_ayuda.md").write_text("\n".join(lineas) + "\n")

print(f"módulos: {len(modulos)}; textos: {len(S)}; componentes: {len(compartidos)} ficheros")
