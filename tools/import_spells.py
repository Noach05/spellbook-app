#!/usr/bin/env python3
"""Convert 5e compendium-style markdown spell files into a rules pack.
Usage: python tools/import_spells.py <folder with *.md> [--pack expanded] [--class wizard]
Only spells tagged for the given class are imported. Existing records with the same name are replaced."""
import argparse, glob, json, os, re
ap = argparse.ArgumentParser(); ap.add_argument('folder'); ap.add_argument('--pack', default='expanded'); ap.add_argument('--class', dest='cls', default='wizard')
a = ap.parse_args()
OUT = os.path.join(os.path.dirname(__file__), '..', 'backend', 'rules', a.pack, 'spells')
def clean(t): return re.sub(r"`", "", re.sub(r"\[([^\]]+)\]\([^)]*\)", r"\1", t))
new = {}
for f in glob.glob(os.path.join(a.folder, '*.md')):
    s = open(f, encoding='utf8').read()
    if f'ttrpg-cli/spell/class/{a.cls}' not in s: continue
    body = s.split('\n---\n', 1)[1] if s.startswith('---') else s
    m = re.search(r'^\*(cantrip|(\d)\w+-level), (\w+)( \(ritual\))?\*', body, re.M)
    g = lambda k: clean(re.search(r'\*\*' + k + r':\*\* (.+)', body).group(1)).strip()
    tail = body.split('- **Duration:**', 1)[1].split('\n', 1)[1].split('**Classes**')[0]
    paras = [clean(p).strip() for p in tail.strip().split('\n\n') if p.strip()]
    hi = [p for p in paras if p.startswith(('Cantrip Upgrade', 'Using a Higher'))]
    name = re.search(r'^# (.+)$', body, re.M).group(1); dur = g('Duration')
    new[name] = dict(name=name, level=0 if m.group(1) == 'cantrip' else int(m.group(2)), school=m.group(3), ritual=bool(m.group(4)),
        time=g('Casting time'), range=g('Range'), components=g('Components'), duration=dur, concentration=dur.startswith('Concentration'),
        text='\n\n'.join(p for p in paras if p not in hi), higher=re.sub(r'^[^.]+\.\*\*? ?', '', hi[0]).strip() if hi else '', classes=[a.cls.capitalize()])
os.makedirs(OUT, exist_ok=True)
for lvl in sorted({s['level'] for s in new.values()}):
    p = os.path.join(OUT, f'level-{lvl}.json')
    cur = {x['name']: x for x in json.load(open(p, encoding='utf8'))} if os.path.exists(p) else {}
    cur.update({n: s for n, s in new.items() if s['level'] == lvl})
    json.dump(sorted(cur.values(), key=lambda x: x['name']), open(p, 'w', encoding='utf8'), indent=1, ensure_ascii=False)
print(f'imported {len(new)} spells into {os.path.abspath(OUT)}')
