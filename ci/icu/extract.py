#!/usr/bin/env python3
"""Motifs écrits en toutes lettres dans le source (Regex("…"), toRegex(), Pattern.compile("…")) : ceux créés dans les fonctions, que l'inventaire des objets ne voit pas."""
import json, re, sys, glob
out = []
def unescape(s):
    r = []; i = 0
    while i < len(s):
        c = s[i]
        if c == '\\' and i + 1 < len(s):
            n = s[i + 1]
            if n == 'u': r.append(chr(int(s[i + 2:i + 6], 16))); i += 6; continue
            r.append({'n': '\n', 't': '\t', 'r': '\r', 'b': '\b', '\\': '\\', '"': '"', "'": "'", '$': '$'}.get(n, n)); i += 2; continue
        r.append(c); i += 1
    return ''.join(r)
lit = r'"((?:[^"\\\n]|\\.)*)"'
for f in sys.argv[1:]:
    src = open(f, encoding='utf-8').read()
    name = f.split('/')[-1]
    for m in re.finditer(r'(?:Regex|Pattern\.compile)\(\s*' + lit + r'\s*[,)]', src):
        raw = m.group(1)
        if re.search(r'(?<!\\)\$[{a-zA-Z_]', raw): continue      # gabarit : motif construit à l'exécution
        line = src[:m.start()].count('\n') + 1
        out.append({"w": f"{name}:{line}", "p": unescape(raw)})
    for m in re.finditer(lit + r'\s*\.toRegex\(', src):
        raw = m.group(1)
        if re.search(r'(?<!\\)\$[{a-zA-Z_]', raw): continue
        line = src[:m.start()].count('\n') + 1
        out.append({"w": f"{name}:{line}", "p": unescape(raw)})
    for m in re.finditer(r'Regex\(\s*"""(.*?)"""', src, re.S):
        if '${' in m.group(1): continue
        line = src[:m.start()].count('\n') + 1
        out.append({"w": f"{name}:{line}", "p": m.group(1)})
for d in out: print(json.dumps(d, ensure_ascii=False))
