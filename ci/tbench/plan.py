#!/usr/bin/env python3
"""Matrice des tâches du banc : chaque variante (options du banc) × chaque lot (fichier .tsv). Lit ci/tbench/plan.json.
Une variante est soit une chaîne d'options (tous les lots), soit {"opts": "...", "shards": [lots], "ref": "<commit>"} : seulement ces lots, et, avec « ref »,
le cœur et le banc de ce commit (comparaison avant / après sur les mêmes données), et, avec « model », un autre modèle que Gemma 4 E4B (« g12b » : Gemma 4 12B)."""
import json
p = json.load(open("ci/tbench/plan.json"))
inc = []
for v, o in p["variants"].items():
    opts, shards, ref, model = (o, p["shards"], "", "e4b") if isinstance(o, str) else (o["opts"], o.get("shards", p["shards"]), o.get("ref", ""), o.get("model", "e4b"))
    inc += [{"variant": v, "opts": opts, "shard": s, "ref": ref, "model": model} for s in shards]
print(json.dumps({"include": inc}))
