import concurrent.futures
import hashlib
import json
import secrets
import subprocess
import sys
import tempfile
import time
import urllib.request
import zlib
from pathlib import Path

p = Path(sys.argv[1])
assert p.is_file() and p.suffix == '.zip'
size = p.stat().st_size
token = secrets.token_hex(24)
api = 'https://storage.to/api'
base_headers = {'Content-Type': 'application/json', 'X-Visitor-Token': token}

def req(path, payload=None, owner=None):
    hs = dict(base_headers)
    if owner:
        hs['X-Owner-Token'] = owner
    data = json.dumps(payload).encode() if payload is not None else None
    with urllib.request.urlopen(urllib.request.Request(api + path, data, hs), timeout=45) as r:
        result = json.load(r)
    if result.get('success') is False:
        raise RuntimeError('Storage API rejected ' + path)
    return result

init = req('/upload/init', {'filename': p.name, 'size': size, 'content_type': 'application/zip'})
assert init['type'] == 'multipart'
uid, owner, step, count = (init[k] for k in ('upload_id', 'owner_token', 'part_size', 'total_parts'))
urls = {int(k): v for k, v in init.get('initial_urls', {}).items()}
missing = [i for i in range(1, count + 1) if i not in urls]
for i in range(0, len(missing), 20):
    data = req('/upload/parts', {'upload_id': uid, 'part_numbers':missing[i:i+20]}, owner)
    urls.update({x['partNumber']: x['url'] for x in data['part_urls']})

def part(i):
    with p.open('rb') as f:
        f.seek((i-1)*step)
        chunk = f.read(step)
    with tempfile.NamedTemporaryFile() as tmp:
        tmp.write(chunk)
        tmp.flush()
        args = ['curl','--silent','--show-error','--fail','--retry','2','--max-time','120',
            '--upload-file',tmp.name,'-D','-','-o','/dev/null',urls[i]]
        result = subprocess.run(args, text=True, capture_output=True, check=False)
    if result.returncode != 0:
        raise RuntimeError(f'Part {i} upload failed ({result.returncode})')
    etag = next(x.split(':',1)[1].strip() for x in result.stdout.splitlines() if x.lower().startswith('etag:'))
    return {'partNumber':i,'etag':etag}
try:
    with concurrent.futures.ThreadPoolExecutor(max_workers=4) as pool:
        parts = list(pool.map(part, range(1,count+1)))
    req('/upload/complete-multipart', {'upload_id':uid,'parts':parts}, owner)
    crc, digest = 0, hashlib.sha256()
    with p.open('rb') as f:
        while data := f.read(1024*1024):
            crc = zlib.crc32(data, crc)
            digest.update(data)
    published = req('/upload/confirm', {'filename':p.name,'size':size,'content_type':'application/zip',
        'r2_key':init['r2_key'],'crc32':crc})
    visible = published['file']
    assert visible['size'] == size and visible['filename'] == p.name
    state = req('/file/'+visible['id']+'/status')
    assert state.get('pending') is False or state.get('ready') is True
    print(json.dumps({k:visible[k] for k in ('url','filename','size','expires_at')} |
                     {'sha256':digest.hexdigest(),'verified_ready':True}))
except BaseException:
    try:
        req('/upload/abort', {'upload_id':uid}, owner)
    except Exception:
        pass
    raise
