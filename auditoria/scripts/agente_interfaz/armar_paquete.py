#!/usr/bin/env python3
"""Arma el paquete para el agente externo de interfaz a partir de las capturas de `CapturasParaAgenteTest`.

    python3 -I armar_paquete.py <raíz del proyecto> <carpeta de salida> <carpeta «agente» con capturas/, arboles/ e indice.tsv>

Rehace todo salvo `respuestas/` (lo que devuelven los agentes) y los APK ya guardados en `version_actual/`.
"""
import csv
import datetime
import re
import shutil
import subprocess
import sys
import zipfile
from collections import OrderedDict
from pathlib import Path

raiz, salida, origen = Path(sys.argv[1]).resolve(), Path(sys.argv[2]).resolve(), Path(sys.argv[3]).resolve()
aqui = Path(__file__).resolve().parent
salida.mkdir(parents=True, exist_ok=True)

# ------------------------------------------------------------------ limpieza (sin tocar respuestas/ ni version_actual/)
for p in salida.iterdir():
    if p.name in ("respuestas", "version_actual"):
        continue
    shutil.rmtree(p) if p.is_dir() else p.unlink()
(salida / "respuestas").mkdir(exist_ok=True)
(salida / "version_actual").mkdir(exist_ok=True)

commit = subprocess.run(["git", "-C", str(raiz), "rev-parse", "--short", "HEAD"], capture_output=True, text=True).stdout.strip()
version = re.search(r'versionName\s*=\s*"([^"]+)"', (raiz / "app/build.gradle.kts").read_text()).group(1)
fecha = datetime.date.today().isoformat()

# ------------------------------------------------------------------ capturas, árboles e índice
shutil.copytree(origen / "capturas", salida / "capturas")
shutil.copytree(origen / "arboles", salida / "arboles")
if (origen / "fallos.txt").exists():
    shutil.copy(origen / "fallos.txt", salida / "fallos_captura.txt")
filas = [r for r in csv.reader((origen / "indice.tsv").read_text().splitlines(), delimiter="\t") if len(r) == 3]
# copia del índice, para poder rehacer el paquete sin capturar de nuevo (ver 50_paquete_agente_interfaz.sh)
shutil.copy(origen / "indice.tsv", salida / "indice_capturas.tsv")
vistos = set()
filas = [r for r in filas if not (r[0] in vistos or vistos.add(r[0]))]


def grupo(archivo: str) -> str:
    """El nombre de la pantalla en un estado, sin la página: capturas/m03_raices_2_resultado_p02.jpg → m03_raices_2_resultado."""
    return re.sub(r"_p\d+$", "", Path(archivo).stem)


def modulo(g: str) -> str:
    """El módulo (o grupo general) de una captura: m03_raices_2_resultado → m03_raices; g01_… → g01_…"""
    m = re.match(r"(m\d+_[a-z0-9_]+?)_(\d)_", g)
    return m.group(1) if m else g


grupos = OrderedDict()
for archivo, pantalla, estado in filas:
    grupos.setdefault(grupo(archivo), []).append((archivo, pantalla, estado))

lineas = [
    "# Índice de capturas",
    "",
    f"{len(filas)} capturas en {len(grupos)} estados de pantalla. Cada estado tiene su árbol de elementos en `arboles/<estado>.txt` (lo que hay compuesto en",
    "esa pantalla, también lo que queda más abajo) y su mosaico en `mosaicos/`. Las páginas `pNN` son lo que se ve al ir bajando, con un poco de solape.",
    "",
    "Prefijos: `g` pantallas generales · `t` niveles, temas, tamaños y horizontal · `r` recorrido con globos · `w` widget · `mNN` módulos (`_0` ¿Qué hago",
    "aquí?, `_1` al abrir, `_2` con el resultado del primer ejemplo, `_3` con todas las secciones del resultado abiertas).",
    "",
]
pantalla_actual = None
for g, capturas in grupos.items():
    pantalla = capturas[0][1]
    if pantalla != pantalla_actual:
        lineas += ["", f"## {pantalla}", ""]
        pantalla_actual = pantalla
    estado = re.sub(r" \(página \d+\)$", "", capturas[0][2])
    arbol = f"arboles/{g}.txt" if (salida / "arboles" / f"{g}.txt").exists() else "—"
    archivos = ", ".join(f"`{Path(a).name}`" for a, _, _ in capturas)
    lineas.append(f"- **{estado}** · árbol `{arbol}` · {len(capturas)} captura(s): {archivos}")
(salida / "05_INDICE_DE_CAPTURAS.md").write_text("\n".join(lineas) + "\n")

# ------------------------------------------------------------------ mosaicos: uno por módulo o pantalla general
(salida / "mosaicos").mkdir()
por_modulo = OrderedDict()
for g, capturas in grupos.items():
    por_modulo.setdefault(modulo(g), []).extend(a for a, _, _ in capturas)
for nombre, archivos in por_modulo.items():
    if len(archivos) == 1 and archivos[0].endswith(".png"):
        shutil.copy(salida / archivos[0], salida / "mosaicos" / f"{nombre}.png")
        continue
    columnas = min(len(archivos), 8)
    subprocess.run(
        ["montage", *[str(salida / a) for a in archivos], "-tile", f"{columnas}x", "-geometry", "324x720+8+8", "-pointsize", "18",
         "-set", "label", "%t", "-background", "#DDDDDD", "-quality", "82", str(salida / "mosaicos" / f"{nombre}.jpg")],
        check=True,
    )

# ------------------------------------------------------------------ pantallas de referencia: las que el agente rediseña (P01–P12)
# La lista y los nombres deben coincidir con la tabla de plantillas/02_FORMATO_DE_RESPUESTA.md.
REFERENCIA = [
    ("P01_calculadora_vacia", "Calculadora vacía", "g01_calculadora_vacia_p01.jpg"),
    ("P02_calculadora_con_historial", "Calculadora con historial", "g04_calculadora_con_historial_p01.jpg"),
    ("P03_menu_mas", "Menú «Más»", "g05_menu_mas.jpg"),
    ("P04_inicio", "Inicio", "g07_inicio_p01.jpg"),
    ("P05_catalogo", "Catálogo de módulos", "g09_catalogo_avanzado_p01.jpg"),
    ("P06_buscar", "Buscar", "g12_busqueda_raiz_p01.jpg"),
    ("P07_raices_al_abrir", "Módulo al abrir", "m01_raices_1_al_abrir_p01.jpg"),
    ("P08_raices_resultado", "Módulo con resultado", "m01_raices_2_resultado_p01.jpg"),
    ("P09_edo_grafica", "Resultado con gráfica", "m20_edo_2_resultado_p02.jpg"),
    ("P10_ajustes", "Ajustes", "g16_ajustes_p01.jpg"),
    ("P11_que_hago_aqui", "¿Qué hago aquí?", "g06_que_hago_aqui_calculadora.jpg"),
    ("P12_oscuro_integrales", "Tema oscuro", "t05_oscuro_integrales_p01.jpg"),
]
fuente = raiz / "app/src/main/res/font/inter_semibold.otf"
referencia = salida / "pantallas_de_referencia"
referencia.mkdir()
for nombre, _, captura in REFERENCIA:
    shutil.copy(salida / "capturas" / captura, referencia / f"{nombre}.jpg")
for k in range(0, len(REFERENCIA), 6):
    rotuladas = []
    for nombre, titulo, _ in REFERENCIA[k:k + 6]:
        rotuladas += ["-label", f"Actual · {nombre[:3]} {titulo}", str(referencia / f"{nombre}.jpg")]
    subprocess.run(["montage", "-font", str(fuente), "-pointsize", "26", *rotuladas, "-tile", "3x2", "-geometry", "432x960+16+16",
                    "-background", "#DDDDDD", "-quality", "85", str(referencia / f"actual_{k // 6 + 1}.jpg")], check=True)

# ------------------------------------------------------------------ documentos
n_textos = len(re.findall(r"<(string|plurals) ", (raiz / "app/src/main/res/values/strings.xml").read_text()))
for plantilla in sorted((aqui / "plantillas").glob("*.md")):
    shutil.copy(plantilla, salida / plantilla.name)
subprocess.run([sys.executable, "-I", str(aqui / "generar_inventario.py"), str(raiz), str(salida)], check=True)
(salida / "textos").mkdir()
shutil.copy(raiz / "app/src/main/res/values/strings.xml", salida / "textos/strings.xml")
(salida / "documentos").mkdir()
shutil.copy(raiz / "SPEC.md", salida / "documentos/SPEC.md")
shutil.copy(raiz / "auditoria/usabilidad/ESTUDIO_USABILIDAD.md", salida / "documentos/ESTUDIO_USABILIDAD.md")
plan = (raiz / "PLAN.md").read_text()
inicio, fin = plan.find("## Fase 29 "), plan.find("## Riesgos técnicos")
(salida / "documentos/PLAN_fases_29_y_30.md").write_text("# Historia de la interfaz: fases 29 y 30 del plan (extracto de PLAN.md)\n\n" + plan[inicio:fin])
(salida / "codigo_referencia").mkdir()
nativa = raiz / "app/src/main/kotlin/es/rafael/calcnumerica/nativa"
for f in ["ui/theme/Color.kt", "ui/theme/Type.kt", "ui/theme/Theme.kt", "ui/theme/Contraste.kt", "dominio/Catalogo.kt", "dominio/Campos.kt", "dominio/Tareas.kt", "datos/AjustesApp.kt", "ui/EscalaInterfaz.kt"]:
    shutil.copy(nativa / f, salida / "codigo_referencia" / Path(f).name)

# código de la app para agentes que lean Kotlin (sin build/, sin claves)
with zipfile.ZipFile(salida / "codigo_ui.zip", "w", zipfile.ZIP_DEFLATED) as z:
    for f in sorted((raiz / "app/src/main").rglob("*")):
        if f.is_file() and not re.search(r"\.(jks|keystore|properties)$", f.name):
            z.write(f, Path("app/src/main") / f.relative_to(raiz / "app/src/main"))

# APK de la versión actual (si está compilado), con el commit en el nombre; los anteriores se conservan
apk = raiz / "app/build/outputs/apk/medicion/app-medicion.apk"
if apk.exists():
    shutil.copy(apk, salida / "version_actual" / f"calculadora_{version}_{commit}.apk")

# ------------------------------------------------------------------ paquete ligero
ESENCIALES = ["raices", "integrales", "derivadas", "matrices", "sistemas", "optimizacion", "edo", "estadistica", "graficos", "epidemias",
              "schrodinger", "finanzas", "interpolacion", "series", "tejido"]
ligero = salida / "ligero"
ligero.mkdir()
for f in salida.glob("0*.md"):
    shutil.copy(f, ligero / f.name)
for d in ["inventario", "arboles", "documentos", "textos", "pantallas_de_referencia"]:
    shutil.copytree(salida / d, ligero / d)
(ligero / "mosaicos").mkdir()
# las pantallas generales: la primera página de cada estado, en hojas de 6×2 por grupo (g, t, r, w)
for letra in "gtrw":
    primeras = [a for g, caps in grupos.items() if g.startswith(letra) and re.match(r"[gtrw]\d", g) for a in [caps[0][0]]]
    for k in range(0, len(primeras), 12):
        trozo = primeras[k:k + 12]
        destino = ligero / "mosaicos" / f"{letra}_general_{k // 12 + 1:02d}.jpg"
        subprocess.run(["montage", *[str(salida / a) for a in trozo], "-tile", "6x", "-geometry", "324x720+8+8", "-pointsize", "18", "-set", "label", "%t",
                        "-background", "#DDDDDD", "-quality", "82", str(destino)], check=True)
for m in sorted((salida / "mosaicos").iterdir()):
    if re.match(r"m\d+_(" + "|".join(ESENCIALES) + r")\.", m.name):
        shutil.copy(m, ligero / "mosaicos" / m.name)


def comprimir(carpeta: Path, destino: Path, excluir=()):
    with zipfile.ZipFile(destino, "w", zipfile.ZIP_DEFLATED) as z:
        for f in sorted(carpeta.rglob("*")):
            rel = f.relative_to(carpeta)
            if f.is_file() and rel.parts[0] not in excluir and f != destino:
                z.write(f, Path("paquete_agente_interfaz") / rel)


comprimir(ligero, salida / "paquete_ligero.zip")
comprimir(salida, salida / "paquete_completo.zip", excluir=("ligero", "respuestas", "version_actual", "paquete_ligero.zip", "codigo_ui.zip", "00_LEEME_PRIMERO.md"))


def tam(p: Path) -> str:
    return f"{p.stat().st_size / 1e6:.0f} MB"


# ------------------------------------------------------------------ marcadores de las plantillas
datos = {
    "__FECHA__": fecha, "__VERSION__": version, "__COMMIT__": commit, "__CARPETA__": str(salida),
    "__N_CAPTURAS__": str(len(filas)), "__N_MOSAICOS__": str(len(list((salida / "mosaicos").iterdir()))), "__N_TEXTOS__": str(n_textos),
    "__TAM_COMPLETO__": tam(salida / "paquete_completo.zip"), "__TAM_LIGERO__": tam(salida / "paquete_ligero.zip"),
}
for f in list(salida.glob("0*.md")) + list(ligero.glob("0*.md")):
    t = f.read_text()
    for k, v in datos.items():
        t = t.replace(k, v)
    f.write_text(t)
# los .md ya rellenos, también dentro de los zip (se rehacen con el texto final)
comprimir(ligero, salida / "paquete_ligero.zip")
comprimir(salida, salida / "paquete_completo.zip", excluir=("ligero", "respuestas", "version_actual", "paquete_ligero.zip", "codigo_ui.zip", "00_LEEME_PRIMERO.md"))

estado = salida / "respuestas" / "ESTADO.md"
if not estado.exists():
    estado.write_text("# Estado de las propuestas de interfaz\n\n| ID | Título | Estado | Commit | Nota |\n|---|---|---|---|---|\n")
leeme = salida / "respuestas" / "LEEME.md"
leeme.write_text(
    "Guarda aquí lo que te devuelva cada agente, en una carpeta con su letra (A, B…):\n\n"
    "- `respuestas/<PREFIJO>/ronda_1/`: opcional, su primera respuesta (`propuestas.md`) y sus mosaicos, si quieres que Claude la revise.\n"
    "- `respuestas/<PREFIJO>/entrega/`: el paquete final descomprimido (`cambios_<PREFIJO>.md`, `tokens_<PREFIJO>.yaml` e `imagenes/`).\n\n"
    "Después pide a Claude Code «Revisa la entrega de `respuestas/<PREFIJO>/`». `ESTADO.md` lo mantiene Claude: qué cambios se han aplicado,\n"
    "en qué commit y cuáles se han descartado.\n")
print(" ".join(f"{k.strip('_').lower()}={v}" for k, v in datos.items()))
