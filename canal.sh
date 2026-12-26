#!/usr/bin/env bash
cd "${KINGTV_DIR:-$HOME/KingTV}" || exit 1
docker exec kingtv-postgres pg_dump -U kingtv kingtv > "respaldo-canales-$(date +%F-%H%M%S).sql" || exit 1
exec python3 -c "$(cat <<'PY'
import json, time, urllib.request as u, urllib.error
from concurrent.futures import ThreadPoolExecutor
env = dict(l.strip().split('=',1) for l in open('.env') if '=' in l and l[0] != '#')
B = 'http://127.0.0.1:8088/api/v1'
H = {'Content-Type':'application/json'}
def api(path, data=None, method=None):
    r = u.Request(B+path, json.dumps(data).encode() if data else None, H, method=method)
    for n in range(8):
        try: return json.load(u.urlopen(r, timeout=20))
        except urllib.error.HTTPError as e:
            if e.code not in (429, 503) or n == 7: raise
            time.sleep(2)
def login():
    c = lambda k: env[k].strip('"\'')
    H.pop('Authorization', None)
    d = api('/auth/login', {'username':c('ADMIN_USERNAME'),'password':c('ADMIN_PASSWORD')})
    H['Authorization'] = 'Bearer ' + (d.get('data') or d)['access_token']

def probar(url):
    if not url.startswith('http'): return 'OK'
    try:
        r = u.urlopen(u.Request(url, headers={'Origin':'https://tv.innterking.online','User-Agent':'Mozilla/5.0'}), timeout=10)
        if not r.geturl().startswith('https') or not r.headers.get('Access-Control-Allow-Origin'): return 'NAVEGADOR'
        return 'OK' if b'#EXTM3U' in r.read(200) else 'DUDOSO'
    except urllib.error.HTTPError as e:
        return 'CAIDO' if e.code in (404, 410) else 'DUDOSO'
    except Exception:
        return 'DUDOSO'

def estado(ch):
    res = [probar(s['url']) for s in ch.get('streams') or [] if s.get('is_active', True)]
    for e in ('OK', 'NAVEGADOR', 'DUDOSO', 'CAIDO'):
        if e in res: return e
    return 'SIN STREAM'

login()
canales, pag = {}, 1
while True:
    lote = api(f'/admin/channels?page={pag}&per_page=50').get('data') or []
    nuevos = [c for c in lote if c['id'] not in canales]
    if not nuevos: break
    canales.update({c['id']: c for c in nuevos}); pag += 1

sel = list(canales.values())
print(f'Leyendo y probando {len(sel)} canales, espera...')
for c in sel:
    c['streams'] = api(f'/admin/channels/{c["id"]}')['data'].get('streams') or []
if not any(c['streams'] for c in sel): raise SystemExit('Ningun canal trae streams. No se borro nada.')
with ThreadPoolExecutor(10) as p: res = list(zip(sel, p.map(estado, sel)))
res = [(c, e if e == 'OK' else estado(c)) for c, e in res]
print('OK:', sum(e == 'OK' for _, e in res))
borrar = [c for c, e in res if e != 'OK']
if len(borrar) == len(res): raise SystemExit('Ningun canal dio OK: no se borro nada.')
for c in borrar: print('  borrando', c['id'], c['name'])
login()
ok = 0
for c in borrar:
    try: api(f'/admin/channels/{c["id"]}', method='DELETE'); ok += 1
    except Exception as ex: print('No se pudo borrar', c['id'], ex)
print(f'Borrados: {ok} de {len(borrar)}')
PY
)"
