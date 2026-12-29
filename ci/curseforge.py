"""Uploads tested files to CurseForge, or updates the Minecraft versions of a file that is already there.
Reads CURSEFORGE_TOKEN from the environment (a GitHub secret; never printed). DRY_RUN=true only checks and prints.
The plan (JSON list) comes from the PLAN file: {host, project, path | fileID, displayName, versions, tags, changelog, relations}."""
import hashlib, json, os, sys, urllib.error, urllib.request, uuid

TOKEN = os.environ.get('CURSEFORGE_TOKEN', '')
DRY = os.environ.get('DRY_RUN', 'true') != 'false'
if not TOKEN: sys.exit('CURSEFORGE_TOKEN is not set in this repository')


def get(url):
    return json.load(urllib.request.urlopen(urllib.request.Request(url, headers={'X-Api-Token': TOKEN, 'User-Agent': 'cosmiclogic-publish'}), timeout=60))


def post(url, meta, path=None):
    b = uuid.uuid4().hex
    body = f'--{b}\r\nContent-Disposition: form-data; name="metadata"\r\n\r\n{json.dumps(meta)}\r\n'.encode()
    if path:
        body += (f'--{b}\r\nContent-Disposition: form-data; name="file"; filename="{os.path.basename(path)}"\r\n'
                 'Content-Type: application/java-archive\r\n\r\n').encode() + open(path, 'rb').read() + b'\r\n'
    body += f'--{b}--\r\n'.encode()
    r = urllib.request.Request(url, data=body, method='POST', headers={
        'X-Api-Token': TOKEN, 'User-Agent': 'cosmiclogic-publish', 'Content-Type': f'multipart/form-data; boundary={b}'})
    try:
        return urllib.request.urlopen(r, timeout=300).read().decode(errors='replace')
    except urllib.error.HTTPError as e:
        sys.exit(f'failed {e.code}: {e.read().decode(errors="replace")[:500]}')


cache = {}
def ids(host, versions, tags):
    if host not in cache:
        types = {t['id']: (t.get('slug') or '') + ' ' + (t.get('name') or '') for t in get(f'https://{host}/api/game/version-types')}
        cache[host] = [(v['id'], v['name'], types.get(v['gameVersionTypeID'], '').lower()) for v in get(f'https://{host}/api/game/versions')]
    kind = 'bukkit' if 'bukkit' in host else 'minecraft'
    out = []
    for name, want in [(v, kind) for v in versions] + [(t, None) for t in tags]:
        hit = [v for v in cache[host] if v[1].lower() == name.lower() and (want is None or want in v[2])]
        if not hit: sys.exit(f'{host} has no "{name}" ({want or "tag"})')
        out.append(hit[0][0])
    return out


jobs = []
for p in json.load(open(os.environ.get('PLAN', 'plan.json'), encoding='utf-8')):
    meta = {'displayName': p['displayName'], 'gameVersions': ids(p['host'], p['versions'], p.get('tags', []))}
    if 'fileID' in p:
        meta['fileID'] = p['fileID']
    else:
        meta.update(changelog=p['changelog'], changelogType='markdown', releaseType='release')
        if p.get('relations'): meta['relations'] = {'projects': p['relations']}
        print('sha256', hashlib.sha256(open(p['path'], 'rb').read()).hexdigest(), os.path.basename(p['path']))
    print(f'  project {p["project"]}: {json.dumps({k: v for k, v in meta.items() if k != "changelog"})}\n  versions {p["versions"]} {p.get("tags", [])}')
    jobs.append((p, meta))
if DRY: print(f'DRY RUN OK: {len(jobs)} ready'); sys.exit()
for p, meta in jobs:
    kind = 'update-file' if 'fileID' in p else 'upload-file'
    print(kind, p['displayName'], post(f'https://{p["host"]}/api/projects/{p["project"]}/{kind}', meta, p.get('path')), flush=True)
print(f'DONE: {len(jobs)}')
