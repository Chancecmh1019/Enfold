"""Relay one verified Enfold AAB and write a private receipt, never a public log link."""
import concurrent.futures
import hashlib
import json
import os
import re
import secrets
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
import zlib
from pathlib import Path

API = "https://storage.to/api"
SIZE = 2257331105
NAME = "Enfold-0.0.1-Play-e175f7b.aab"
visitor = secrets.token_hex(24)
stage = "local artifact verification"
upload_id = file_id = None
upload_owner = file_owner = None


def api(path, payload=None, *, owner=None, method=None, expected_error=None, anonymous=False):
    headers = {"X-Visitor-Token": visitor, "User-Agent": "Enfold release delivery/1.0"}
    if anonymous:
        headers.pop("X-Visitor-Token")
    if owner:
        headers["Authorization"] = "Owner " + owner
    body = None
    if payload is not None:
        body = json.dumps(payload).encode()
        headers["Content-Type"] = "application/json"
    req = urllib.request.Request(API + path, data=body, headers=headers, method=method)
    try:
        with urllib.request.urlopen(req, timeout=40) as response:
            result = json.load(response)
    except urllib.error.HTTPError as error:
        if error.code == expected_error:
            return {"expected_error": error.code}
        raise
    if result.get("success") is False:
        raise ValueError("API rejected the operation")
    if expected_error is not None:
        raise ValueError("Password protection was not enforced")
    return result


def put_part(path, index, url, part_size):
    remote = urllib.parse.urlsplit(url)
    h = remote.hostname or ""
    assert remote.scheme == "https" and (h in {"storage.to", "r2.cloudflarestorage.com"}
            or h.endswith((".storage.to", ".r2.cloudflarestorage.com", ".r2.dev")))
    with path.open("rb") as local:
        local.seek((index - 1) * part_size)
        data = local.read(part_size)
    assert data
    req = urllib.request.Request(url, data=data, method="PUT",
                                 headers={"Content-Length": str(len(data))})
    for attempt in range(3):
        try:
            with urllib.request.urlopen(req, timeout=100) as response:
                etag = response.headers["ETag"]
                if not etag:
                    raise ValueError("Missing multipart acknowledgement")
                return {"partNumber": index, "etag": etag}
        except (TimeoutError, urllib.error.URLError):
            if attempt == 2:
                raise
            time.sleep(2 ** attempt)


try:
    incoming, receipt = map(Path, sys.argv[1:])
    path = incoming / "androidApp-release.aab"
    manifest = (incoming / "SHA256SUMS.txt").read_text().strip()
    entry = re.fullmatch(r"([0-9a-f]{64})  androidApp-release\.aab", manifest)
    assert entry and path.stat().st_size == SIZE
    sha, crc = hashlib.sha256(), 0
    with path.open("rb") as file:
        for block in iter(lambda: file.read(1024 * 1024), b""):
            sha.update(block)
            crc = zlib.crc32(block, crc)
    assert sha.hexdigest() == entry[1]
    print("Verified immutable release AAB size and SHA-256.", flush=True)
    metadata = {"filename": NAME, "size": SIZE, "content_type": "application/octet-stream"}
    stage = "initializing password-protected temporary delivery"
    job = api("/upload/init", metadata)
    assert job.get("type") == "multipart"
    upload_id, upload_owner = job["upload_id"], job.get("owner_token")
    part_size, total = int(job["part_size"]), int(job["total_parts"])
    assert 1 <= part_size <= 80 * 1024 * 1024 and total == (SIZE + part_size - 1) // part_size
    links = {int(i): u for i, u in job.get("initial_urls", {}).items()}
    stage = "sending file segments"
    done = []
    with concurrent.futures.ThreadPoolExecutor(max_workers=4) as pool:
        for start in range(1, total + 1, 8):
            indexes = range(start, min(total + 1, start + 8))
            missing = [i for i in indexes if i not in links]
            if missing:
                result = api("/upload/parts", {"upload_id": upload_id, "part_numbers": missing}, owner=upload_owner)
                links.update({int(p["partNumber"]): p["url"] for p in result["part_urls"]})
            done.extend(pool.map(lambda i: put_part(path, i, links[i], part_size), indexes))
            print(f"Stored {len(done)} of {total} segments.", flush=True)
    stage = "confirming stored file and applying access settings"
    api("/upload/complete-multipart", {"upload_id": upload_id, "parts": done}, owner=upload_owner)
    file_result = api("/upload/confirm", {**metadata, "r2_key": job["r2_key"], "crc32": crc})
    file = file_result["file"]
    file_id, file_owner = file["id"], file_result.get("owner_token")
    assert re.fullmatch(r"[A-Za-z0-9_-]{8,64}", file_id)
    assert file.get("url") == "https://storage.to/" + file_id and file.get("size") == SIZE
    password = secrets.token_urlsafe(15)
    api(f"/file/{file_id}/password", {"password": password}, owner=file_owner)
    expiry = api(f"/file/{file_id}/expiry", {"days": 1}, owner=file_owner)
    api(f"/file/{file_id}/verify-password", {"password": "incorrect-transfer-password"}, expected_error=401, anonymous=True)
    api(f"/file/{file_id}/verify-password", {"password": password}, anonymous=True)
    status = api(f"/file/{file_id}/status")
    assert status.get("pending") is False
    receipt.write_text(json.dumps({
        "url": file["url"], "file_id": file_id, "owner_token": file_owner, "visitor_token": visitor,
        "name": NAME, "password": password, "size": SIZE, "sha256": sha.hexdigest(),
        "expiry": expiry, "protected_verified": True,
    }), encoding="utf-8")
    print("Store confirmed file size, expiration request, and required download password.", flush=True)
except Exception as err:
    if file_id and re.fullmatch(r"[A-Za-z0-9_-]{8,64}", file_id):
        try:
            api(f"/file/{file_id}", owner=file_owner, method="DELETE")
        except Exception:
            pass
    elif upload_id:
        try:
            api("/upload/abort", {"upload_id": upload_id}, owner=upload_owner)
        except Exception:
            pass
    code = getattr(err, "code", None)
    print(f"Transfer failed during {stage} ({type(err).__name__}, HTTP {code or 'n/a'}).", file=sys.stderr)
    sys.exit(1)
