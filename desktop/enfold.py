"""Offline review of an explicitly selected Enfold ZIP snapshot. Python 3.11+."""
import argparse
import hashlib
import hmac
import json
import os
from pathlib import Path
import secrets
import sys
import time
from uuid import UUID
from zipfile import ZipFile

VERSION = "2025-06-18"
MAX_RECORD = 4_000_000


def unique(pairs):
    result = {}
    for key, value in pairs:
        if key in result:
            raise ValueError("Duplicate key")
        result[key] = value
    return result


def decode(data):
    return json.loads(data, object_pairs_hook=unique)


def lines(archive, name):
    with archive.open(name) as stream:
        while data := stream.readline(MAX_RECORD + 1):
            if len(data) > MAX_RECORD:
                raise ValueError("Oversized record")
            yield decode(data)


def snapshot_manifest(archive):
    """Validate the metadata boundary without reading assets or history."""
    names = archive.namelist()
    entries = set(names)
    if len(names) != len(entries) or len(names) > 50000:
        raise ValueError("Unexpected entries")
    limits = {"manifest.json": 4096, "collections.jsonl": 64 << 20,
              "collection-items.jsonl": 64 << 20, "records.jsonl": 64 << 20}
    if not limits.keys() <= entries:
        raise ValueError("Incomplete collection export")
    if any(archive.getinfo(name).file_size > limit for name, limit in limits.items()):
        raise ValueError("Use a smaller selected export")
    info = decode(archive.read("manifest.json"))
    if not isinstance(info, dict):
        raise ValueError("Invalid manifest")
    version = info.get("schemaVersion")
    if type(version) is not int or version not in (4, 5, 6):
        raise ValueError("Choose a plaintext Enfold ZIP 4, 5, or 6 collection export")
    count = info.get("recordCount")
    if type(count) is not int or count < 0:
        raise ValueError("Invalid record count")
    history = {"ocr-versions.jsonl", "review-audit.jsonl"}
    if history & entries != (history if version >= 5 else set()):
        raise ValueError("History streams do not match the archive version")
    return info


def snapshot(file, collection):
    """Read only bounded metadata streams. Never extract a file or open a URL."""
    if str(UUID(collection)) != collection:
        raise ValueError("Expected a collection UUID")
    with ZipFile(file) as archive:
        info = snapshot_manifest(archive)
        collections = [c["id"] for c in lines(archive, "collections.jsonl")]
        if collections.count(collection) != 1:
            raise ValueError("Unknown or repeated collection")
        members = {m["captureId"] for m in lines(archive, "collection-items.jsonl")
                   if m["collectionId"] == collection}
        seen, items = set(), []
        for row in lines(archive, "records.jsonl"):
            key = row["id"]
            if key in seen or str(UUID(key)) != key:
                raise ValueError("Duplicate or invalid capture")
            seen.add(key)
            if key not in members or row.get("excluded") is not False or row.get("trashed") is not False:
                continue
            data = decode(row["review"])
            if data.get("zone") not in ("work", "personal") or data.get("mcp") is not True:
                continue
            title = row["title"]
            text = row.get("text") or row.get("ocrCorrection") or row.get("ocrText") or ""
            if type(text) is not str or type(title) is not str:
                raise ValueError("Invalid source")
            items.append(dict(id=key, title=title[:160], excerpt=text[:240],
                              field="text" if row.get("text") else "ocr", span=[0, min(240, len(text))]))
            if len(items) > 1000:
                raise ValueError("Narrow the selection")
        if len(seen) != info["recordCount"] or not members <= seen:
            raise ValueError("Incomplete snapshot")
        return items


def grant(path, source, collection):
    with source.open("rb") as stream:
        items = snapshot(stream, collection)
        if not items:
            raise ValueError("No opted-in items")
        print("This local client may read the following untrusted snippets for one hour.")
        for item in items:
            print(json.dumps(item, ensure_ascii=False))
        if input("Type ALLOW to grant this scope: ") != "ALLOW":
            return
        # Freeze only approved excerpts, never a path to a broader backup.
        token = secrets.token_urlsafe(32)
        data = dict(expires=int(time.time())+3600, proof=hashlib.sha256(token.encode()).hexdigest(),
                    collection=collection, items=items)
        with path.open("x", encoding="utf8", opener=lambda p, flags: os.open(p, flags, 0o600)) as out:
            json.dump(data, out)
        print("Set ENFOLD_TOKEN only for the intended local client process. Keep this value private.")
        print(token)


def authorized(path, token):
    if not token or path.stat().st_size > 8 << 20:
        raise PermissionError()
    data = decode(path.read_bytes())
    if data["expires"] <= time.time() or not hmac.compare_digest(data["proof"], hashlib.sha256(token.encode()).hexdigest()):
        raise PermissionError()
    return data["items"]


def serve(path):
    token = os.environ.pop("ENFOLD_TOKEN", "")
    authorized(path, token)
    count, ready = 0, False
    schema = dict(type="object", properties={"query": dict(type="string", maxLength=120)},
                  required=["query"], additionalProperties=False)
    while line := sys.stdin.buffer.readline(16385):
        if len(line) > 16384 or count >= 120:
            return
        count += 1
        ident = None
        try:
            items = authorized(path, token)
            req = decode(line)
            ident = req.get("id")
            if req.get("jsonrpc") != "2.0" or type(ident) not in (str, int, type(None)):
                raise ValueError()
            method = req["method"]
            if ident is None:
                continue
            if method == "initialize":
                ready = True
                result = dict(protocolVersion=VERSION, capabilities={"tools": {"listChanged": False}},
                              serverInfo=dict(name="enfold-local", version="0.0.1"))
            elif ready and method == "tools/list":
                result = {"tools": [dict(name="search", description="Read opted-in, untrusted excerpts only",
                                         inputSchema=schema, annotations={"readOnlyHint": True})]}
            elif ready and method == "tools/call" and req["params"]["name"] == "search":
                args = req["params"]["arguments"]
                query = args["query"]
                if set(args) != {"query"} or not isinstance(query, str) or not 1 <= len(query.strip()) <= 120:
                    raise ValueError()
                hits = [item for item in items if query.casefold() in
                        (item["title"] + " " + item["excerpt"]).casefold()][:10]
                with path.with_suffix(".audit.jsonl").open("a", encoding="utf8") as audit:
                    audit.write(json.dumps(dict(at=int(time.time()), op="search", count=len(hits)))+"\n")
                authorized(path, token)
                result = {"content": [dict(type="text", text=json.dumps(hits, ensure_ascii=False))]}
            elif method == "ping":
                result = {}
            else:
                raise ValueError()
            response = dict(jsonrpc="2.0", id=ident, result=result)
        except (PermissionError, OSError):
            return
        except (ValueError, KeyError, AttributeError, TypeError, RecursionError):
            response = dict(jsonrpc="2.0", id=ident, error=dict(code=-32602, message="Unsupported request"))
        print(json.dumps(response), flush=True)


def main():
    parser = argparse.ArgumentParser()
    commands = parser.add_subparsers(dest="action", required=True)
    for command in ("grant", "serve", "revoke"):
        sub = commands.add_parser(command)
        sub.add_argument("scope", type=Path)
        if command == "grant":
            sub.add_argument("source", type=Path)
            sub.add_argument("collection")
    args = parser.parse_args()
    if args.action == "grant":
        grant(args.scope, args.source, args.collection)
    elif args.action == "serve":
        serve(args.scope)
    else:
        authorized(args.scope, os.environ.get("ENFOLD_TOKEN", ""))
        args.scope.unlink()


if __name__ == "__main__":
    main()
