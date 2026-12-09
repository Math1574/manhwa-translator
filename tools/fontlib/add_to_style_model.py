#!/usr/bin/env python3
"""Ajoute des polices au modèle de style SANS le réapprendre : la projection discriminante (standardisation, axes) reste celle de StyleModel.kt ; chaque nouvelle police
reçoit son centre (projeté et brut) calculé sur ses échantillons, comme train_style_model.py le fait pour les autres (flat : échantillons de la chaîne en mode FLAT ;
all : tous les échantillons de la chaîne et les rendus propres). Les décisions entre les polices déjà connues ne changent donc pas.

Usage : add_to_style_model.py --model core/.../StyleModel.kt --pipe pipe_new.csv [--clean clean_new.csv]   (échantillons : harness/StylePipeDump.kt et StyleDump.kt, -Dfrom/-Dto)
"""
import argparse, csv, re, numpy as np

ap = argparse.ArgumentParser(); ap.add_argument("--model", required=True); ap.add_argument("--pipe", nargs="+", required=True); ap.add_argument("--clean", nargs="*", default=[])
a = ap.parse_args()
src = open(a.model, encoding="utf8").read()
DIN = int(re.search(r"DIM_IN = (\d+)", src).group(1)); DOUT = int(re.search(r"DIM_OUT = (\d+)", src).group(1))
ids = re.search(r'val ids: List<String> = "([^"]*)"', src).group(1).split(" ")
def space(name):
    m = re.search(r'val %s: Space = Space\("([^"]*)", "([^"]*)", "([^"]*)", "([^"]*)", "([^"]*)"\)' % name, src)
    f = lambda s: np.array([float(x) for x in s.split(" ")])
    mu, sd, W, P, R = (f(m.group(i)) for i in range(1, 6))
    return dict(mu=mu, sd=sd, W=W.reshape(DIN, DOUT), P=P.reshape(-1, DOUT), R=R.reshape(-1, DIN))
sp = {"flat": space("flat"), "all": space("all")}
rows = [r for p in a.pipe for r in csv.reader(open(p))]
crow = [r for p in a.clean for r in csv.reader(open(p))]
new = sorted(set(r[0] for r in rows))
assert not set(new) & set(ids), "déjà dans le modèle : %s" % (set(new) & set(ids))
X = lambda rs: np.array([[float(x) for x in r[3:3 + DIN]] for r in rs])
ids2 = sorted(ids + new)
for name, s in sp.items():
    P = dict(zip(ids, s["P"])); R = dict(zip(ids, s["R"]))
    for i in new:
        rs = [r for r in rows if r[0] == i and (name == "all" or r[3 + DIN] == "FLAT")] + ([r for r in crow if r[0] == i] if name == "all" else [])
        x = X(rs); z = ((x - s["mu"]) / s["sd"]) @ s["W"]
        P[i] = z.mean(0); R[i] = x.mean(0); print(name, i, len(rs), "échantillons")
    s["P"] = np.array([P[i] for i in ids2]); s["R"] = np.array([R[i] for i in ids2])
arr = lambda x: " ".join("%.5g" % v for v in np.asarray(x).ravel())
out = src.replace('val ids: List<String> = "%s"' % " ".join(ids), 'val ids: List<String> = "%s"' % " ".join(ids2))
for name, s in sp.items():
    out = re.sub(r'(val %s: Space = Space\("[^"]*", "[^"]*", "[^"]*", )"[^"]*", "[^"]*"\)' % name, lambda m: m.group(1) + '"%s", "%s")' % (arr(s["P"]), arr(s["R"])), out)
open(a.model, "w", encoding="utf8").write(out)
print("ajoutées :", ", ".join(new), "→", len(ids2), "polices")
