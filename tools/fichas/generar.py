"""
Genera app/src/main/res/raw/fichas.json (fase 14A): una ficha docente por MetodoId.

    python3 tools/fichas/generar.py app/src/main/res/raw/fichas.json

p1–p4.py tienen el texto de las fichas por áreas; esperados.py, los valores esperados de los ejemplos (calculados con fórmulas exactas o
mpmath, NUNCA copiados del motor) y ajustes de campos; pasos.py, las plantillas del paso a paso. FichasTest comprueba que todo MetodoId
tiene ficha, que todo ejemplo se ejecuta con el intérprete de su módulo y da lo declarado, y que las plantillas nombran columnas reales.
"""
import json, os, sys
D = os.path.dirname(os.path.abspath(__file__))
F = []
def e(modulo, descripcion, campos, esperado=None, tol=1e-8, salida=0):
    d = {"modulo": modulo, "descripcion": descripcion, "campos": campos}
    if esperado is not None:
        d["esperado"] = [float(x) for x in esperado]
        d["tolerancia"] = tol
    if salida: d["salida"] = salida
    return d
def f(metodo, idea, formula, hipotesis, convergencia, cuando, referencia, ejemplo, paso=None):
    d = {"metodo": metodo, "idea": idea, "formula": formula, "hipotesis": hipotesis, "convergencia": convergencia, "cuando": cuando, "referencia": referencia, "ejemplo": ejemplo}
    if paso: d["paso"] = paso
    return d
G = {"F": F, "e": e, "f": f}
for p in ["p1.py", "p2.py", "p3.py", "p4.py"]:
    exec(open(os.path.join(D, p), encoding="utf-8").read(), G)
G2 = {}
exec(open(os.path.join(D, "esperados.py"), encoding="utf-8").read(), G2)
for x in F:
    o = G2["X"].get(x["metodo"])
    if not o: continue
    ej = x["ejemplo"]
    ej["campos"].update(o.get("campos", {}))
    if "esperado" in o:
        ej["esperado"] = [float(v) for v in o["esperado"]]
        ej["tolerancia"] = o.get("tol", 1e-8)
    if o.get("salida"): ej["salida"] = o["salida"]
    if "columnas" in o: ej["columnas"] = o["columnas"]
PASOS = {}
if os.path.exists(os.path.join(D, "pasos.py")):
    exec(open(os.path.join(D, "pasos.py"), encoding="utf-8").read(), {"PASOS": PASOS})
for x in F:
    if x["metodo"] in PASOS: x["paso"] = PASOS[x["metodo"]]
salida = sys.argv[1]
with open(salida, "w", encoding="utf-8") as h:
    json.dump({"version": 1, "fichas": F}, h, ensure_ascii=False, indent=1)
    h.write("\n")
print(len(F), "fichas")
