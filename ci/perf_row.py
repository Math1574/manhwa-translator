# usage: perf_row.py <version> <scène> <rapport.json> <gfxinfo.txt> <fils_fin.txt> <ps_début.txt> <ps_fin.txt> <durée_s>
# Une ligne du tableau des mesures comparées (suite « perf », voir ci/e2e_perf.sh) sur la sortie, et le détail du temps de processeur par fil sur l'erreur standard.
import json, re, statistics, sys, collections

ver, scene, rep, gfx, threads, ps0, ps1, secs = sys.argv[1:9]

def med(v): return int(statistics.median(v)) if v else 0

try: d = json.load(open(rep))
except Exception: d = {}
imgs = [i for i in d.get('images', []) if isinstance(i, dict)]
ocr = [i.get('ocrMs', 0) for i in imgs if i.get('ocrMs', 0) > 0]
ren = [i.get('renderMs', 0) for i in imgs if str(i.get('outcome', '')).startswith('done')]      # « done » ou « done-cache » (réaffichage)
done = sum(1 for i in imgs if str(i.get('outcome', '')).startswith('done'))

g = open(gfx, errors='replace').read() if gfx else ''
def gnum(pat, default=''):
    m = re.search(pat, g); return m.group(1) if m else default
frames = gnum(r'Total frames rendered: (\d+)')
jank = gnum(r'Janky frames: \d+ \(([\d.]+)%\)')
p50 = gnum(r'50th percentile: (\d+)ms'); p90 = gnum(r'90th percentile: (\d+)ms'); p99 = gnum(r'99th percentile: (\d+)ms')
slow_ui = gnum(r'Number Slow UI thread: (\d+)'); missed = gnum(r'Number Frame deadline missed: (\d+)')

# temps de processeur de l'application : /proc/<pid>/stat du processus (fils disparus compris) puis de chaque fil (vivants), en tops de 10 ms
def parse_stat(line):
    l = line.rfind(')')
    head = line[:l]; rest = line[l + 2:].split()
    name = head[head.find('(') + 1:]
    pid = int(head.split()[0])
    return pid, name, int(rest[11]) + int(rest[12])        # utime + stime
app_cpu = 0.0; groups = collections.Counter()
try:
    lines = [x for x in open(threads, errors='replace').read().splitlines() if ') ' in x]
    if lines:
        pid, _, t = parse_stat(lines[0]); app_cpu = t / 100.0
        for x in lines[1:]:
            tid, name, t = parse_stat(x)
            if tid == pid: key = 'principal'
            elif name.startswith('RenderThread'): key = 'RenderThread'
            elif name.startswith('lecture-ocr'): key = 'lecture-ocr (ML Kit, Paddle, détecteur)'
            elif name.startswith('page-queue'): key = 'page-queue (dessin, effacement)'
            elif name.startswith('traduction-gro'): key = 'traduction'
            elif name.startswith(('Chrome', 'Cr', 'ThreadPool', 'GPU', 'Viz')): key = 'navigateur (côté application)'
            else: key = name
            groups[key] += t / 100.0
except Exception as e:
    print(f"  [fils] lecture impossible : {e}", file=sys.stderr)

# processus de la page (WebView) et composition de l'écran : différence du temps de processeur cumulé (ps, à la seconde)
def ps_times(path):
    out = collections.Counter()
    try:
        for x in open(path, errors='replace').read().splitlines()[1:]:
            p = x.split(None, 1)
            if len(p) < 2: continue
            t, name = p[0], p[1]
            parts = [int(v) for v in re.split(r'[-:]', t) if v.isdigit()]
            s = 0
            for v in parts: s = s * 60 + v
            if '-' in t: s = int(t.split('-')[0]) * 86400 + s % 86400
            if 'sandboxed_process' in name: out['page (WebView)'] += s
            elif name.strip() == 'surfaceflinger': out['surfaceflinger'] += s
            elif name.strip() == 'system_server': out['system_server'] += s
    except Exception: pass
    return out
a, b = ps_times(ps0), ps_times(ps1)
web = b['page (WebView)'] - a['page (WebView)']; sf = b['surfaceflinger'] - a['surfaceflinger']

reused = sum(1 for i in imgs if str(i.get('draw', '')).startswith('repris'))
print('\t'.join(str(v) for v in [ver, scene, secs, d.get('elapsedMs', ''), f"{done}/{len(imgs)}", med(ocr), med(ren), sum(ren), f"{app_cpu:.0f}", web, sf, frames, jank, p50, p90, p99, slow_ui, missed, reused]))
draws = [f"{i.get('id')}:{i.get('draw')}" for i in imgs if i.get('draw')]
if draws: print(f"  [{ver} / {scene}] dessins : " + ', '.join(draws[:40]), file=sys.stderr)
top = ', '.join(f"{k} {v:.0f} s" for k, v in groups.most_common(7))
print(f"  [{ver} / {scene}] processeur de l'application {app_cpu:.0f} s ; par fil : {top}", file=sys.stderr)
