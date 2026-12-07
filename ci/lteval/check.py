#!/usr/bin/env python3
"""Passe les traductions françaises du journal dans LanguageTool (serveur local) : sert à juger, règle par règle, ce que LanguageTool repère de juste
dans ce genre de texte (répliques courtes, souvent en capitales, noms et onomatopées). Rien ici n'entre dans l'application.
Usage : check.py <lines.tsv> <sortie.jsonl> [port]
Chaque ligne est vérifiée telle quelle (« raw ») et, si elle est surtout en capitales, en casse de phrase (« low »), le correcteur d'orthographe étant coupé
(noms propres et bruitages : du bruit)."""
import json, sys, urllib.parse, urllib.request
from concurrent.futures import ThreadPoolExecutor

src, dst = sys.argv[1], sys.argv[2]
port = sys.argv[3] if len(sys.argv) > 3 else "8081"
URL = f"http://127.0.0.1:{port}/v2/check"


def sentence_case(t):
    out, start = [], True
    for ch in t.lower():
        if start and ch.isalpha():
            out.append(ch.upper()); start = False
        else:
            out.append(ch)
            if ch in ".!?…":
                start = True
    return "".join(out)


def caps(t):
    letters = [c for c in t if c.isalpha() and (c.isupper() or c.islower())]
    return len(letters) >= 4 and sum(c.isupper() for c in letters) >= 0.7 * len(letters)


def check(text):
    data = urllib.parse.urlencode({"text": text, "language": "fr", "disabledRules": "FR_SPELLING_RULE,WHITESPACE_RULE"}).encode()
    for attempt in range(3):
        try:
            with urllib.request.urlopen(urllib.request.Request(URL, data=data), timeout=60) as r:
                res = json.load(r)
            return [{"rule": m["rule"]["id"], "cat": m["rule"]["category"]["id"], "msg": m["message"], "off": m["offset"], "len": m["length"],
                     "rep": [x["value"] for x in m.get("replacements", [])[:3]], "bad": text[m["offset"]:m["offset"] + m["length"]]} for m in res.get("matches", [])]
        except Exception as e:  # serveur occupé : on réessaie
            err = str(e)
    return [{"rule": "ERREUR", "msg": err}]


def one(row):
    i, s, t = row
    out = {"id": i, "src": s, "tr": t, "raw": check(t)}
    if caps(t):
        low = sentence_case(t)
        out["lowtext"] = low
        out["low"] = check(low)
    return out


rows = []
for line in open(src, encoding="utf-8"):
    p = line.rstrip("\n").split("\t")
    if len(p) >= 3:
        rows.append((int(p[0]), p[1], p[2]))
with open(dst, "w", encoding="utf-8") as f, ThreadPoolExecutor(4) as ex:
    for n, r in enumerate(ex.map(one, rows)):
        f.write(json.dumps(r, ensure_ascii=False) + "\n")
        if n % 1000 == 0:
            print(n, "lignes", flush=True)
print(len(rows), "lignes vérifiées")
