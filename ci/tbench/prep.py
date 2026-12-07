#!/usr/bin/env python3
"""Prépare les entrées du banc d'essai de traduction à partir d'un journal de traduction exporté (une ligne JSON par page).

Usage : prep.py <journal.jsonl> <sélection.json> <dossier de sortie>
Sélection : {"<lot>": {"slug": "<œuvre (segment d'adresse, sans l'identifiant)>", "run": [[<chapitre>, <pages au plus>], …], "warm": [<chapitre déjà lu>, …]}, …}
  (sans « slug », le nom du lot est l'œuvre ; forme courte : [[<chapitre>, <pages au plus>], …] sans préchauffage)
Sortie : un fichier <lot>.tsv par lot (chapitre \t œuvre \t page \t texte lu réparé \t texte brut \t (vide) \t nature de la bulle), pages dans l'ordre de lecture ;
  <lot>.warm.tsv : chapitres « déjà lus » (mêmes colonnes, traduction du journal en 6e), pour préchauffer la mémoire de l'œuvre sans appeler le modèle.
  Nature : IN_BUBBLE, FREE (hors bulle) ou vide (journaux d'avant le prompt 6) ; le banc la transmet au modèle comme l'application.
"""
import json, re, sys, os, collections

journal, sel_path, out_dir = sys.argv[1], sys.argv[2], sys.argv[3]
sel = json.load(open(sel_path))
os.makedirs(out_dir, exist_ok=True)
slugs = {(v.get("slug", k) if isinstance(v, dict) else k) for k, v in sel.items()}
pages = collections.defaultdict(lambda: collections.defaultdict(dict))
titles = {}
for line in open(journal, encoding="utf-8"):
    if not line.startswith("{"): continue
    try: o = json.loads(line)
    except ValueError: continue
    if o.get("type") != "page": continue
    parts = o["url"].rstrip("/").split("/")
    slug = re.sub(r"-[0-9a-f]{6,}$", "", parts[-3]); ch = parts[-1].split("#")[0]
    if slug not in slugs: continue
    # titre de l'œuvre déduit de l'adresse, comme dans l'application (le champ « series » du journal peut être celui de la page suivante)
    titles[slug] = " ".join(w.capitalize() for w in slug.split("-"))
    pages[slug][ch][o["img"]] = o["blocks"]

def num(img):
    m = re.search(r"\d+", img); return int(m.group()) if m else 0

def one(s):
    return (s or "").replace("\t", " ").replace("\n", " ")

def rows_of(slug, ch, maxp, with_tr):
    out = []
    imgs = sorted(pages[slug].get(str(ch), {}).keys(), key=num)[:maxp]
    for img in imgs:
        for b in pages[slug][str(ch)][img]:
            r = [f"{slug}/{ch}", titles[slug], img, one(b.get("rep") or b["src"]), one(b["src"]), one(b.get("tr")) if with_tr else "", one(b.get("k"))]
            out.append("\t".join(r))
    return out

for name, spec in sel.items():
    if isinstance(spec, list): spec = {"run": spec, "warm": []}
    slug = spec.get("slug", name)
    rows = [r for ch, maxp in spec["run"] for r in rows_of(slug, ch, maxp, False)]
    open(os.path.join(out_dir, f"{name}.tsv"), "w", encoding="utf-8").write("\n".join(rows) + "\n")
    warm = [r for ch in spec.get("warm", []) for r in rows_of(slug, ch, 10_000, True)]
    if warm: open(os.path.join(out_dir, f"{name}.warm.tsv"), "w", encoding="utf-8").write("\n".join(warm) + "\n")
    print(name, len(rows), "bulles à traduire,", len(warm), "de préchauffage")
