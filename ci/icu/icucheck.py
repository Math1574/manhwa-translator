#!/usr/bin/env python3
"""Compile chaque motif avec ICU, le moteur des expressions régulières d'Android : un motif refusé ici l'est aussi sur le téléphone, même si la JVM
des tests l'accepte (Build 307 : un regard en arrière de longueur variable ; un drapeau « U » en ligne). Sortie en erreur au moindre refus, et si ICU
est introuvable (jamais de réussite silencieuse).
Usage : icucheck.py <motifs.jsonl> [...]  (une ligne JSON {"w": où, "p": motif} par motif)"""
import ctypes, glob, json, sys
libs = sorted(glob.glob('/usr/lib/x86_64-linux-gnu/libicui18n.so.[0-9]*') + glob.glob('/usr/lib/libicui18n.so.[0-9]*'))
if not libs:
    print("ICU introuvable : vérification impossible"); sys.exit(2)
path = libs[0]
ver = path.rsplit('.so.', 1)[1].split('.')[0]
lib = ctypes.CDLL(path)
uc = ctypes.CDLL(sorted(glob.glob(path.replace('libicui18n', 'libicuuc').rsplit('.so.', 1)[0] + '.so.' + ver + '*'))[0])
class UParseError(ctypes.Structure):
    _fields_ = [("line", ctypes.c_int32), ("offset", ctypes.c_int32), ("pre", ctypes.c_uint16 * 16), ("post", ctypes.c_uint16 * 16)]
uopen = getattr(lib, 'uregex_open_' + ver); uopen.restype = ctypes.c_void_p
uopen.argtypes = [ctypes.c_void_p, ctypes.c_int32, ctypes.c_uint32, ctypes.POINTER(UParseError), ctypes.POINTER(ctypes.c_int32)]
uclose = getattr(lib, 'uregex_close_' + ver); uclose.argtypes = [ctypes.c_void_p]
errname = getattr(uc, 'u_errorName_' + ver); errname.restype = ctypes.c_char_p; errname.argtypes = [ctypes.c_int32]

def check(p):
    b = p.encode('utf-16-le')
    buf = ctypes.create_string_buffer(b, len(b) + 2)
    pe = UParseError(); st = ctypes.c_int32(0)
    r = uopen(buf, len(b) // 2, 0, ctypes.byref(pe), ctypes.byref(st))
    if r: uclose(r)
    return None if st.value <= 0 else (errname(st.value).decode(), pe.offset)

# témoins : ICU doit refuser ce que le téléphone refuse, sinon la vérification ne prouve rien
assert check('(?<=a\\s+)b') and check('(?U)a') and not check('(?iu)(?<![\\p{L}])a'), "ICU ne se comporte pas comme Android"
bad = total = 0
for f in sys.argv[1:]:
    for line in open(f, encoding='utf-8'):
        line = line.strip()
        if not line: continue
        d = json.loads(line); total += 1
        e = check(d['p'])
        if e:
            bad += 1
            print(f"REFUSÉ PAR ANDROID {e[0]} (position {e[1]}) : {d['w']}\n   {d['p'][:300]}")
print(f"ICU {ver} : {total} motifs, {bad} refusé(s)")
if total == 0: print("aucun motif lu"); sys.exit(2)
sys.exit(1 if bad else 0)
