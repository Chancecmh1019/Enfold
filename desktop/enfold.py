"""Offline review of an explicitly selected Enfold ZIP snapshot. Python 3.11+."""
import argparse
from datetime import date, datetime, time as day_time, timedelta
import hashlib
import hmac
import json
import math
import os
from pathlib import Path
import secrets
import sys
import time
from uuid import UUID
from zipfile import BadZipFile, ZipFile

from mcp_protocol import Protocol
from scope_projection import OPERATIONS, project
MAX_RECORD = 4_000_000
MAX_SCOPE = 8 << 20
SCOPE_VERSION = 1
TOOL_SCHEMAS = {
    "search": ("Find opted-in, untrusted title and excerpt pairs", "query", dict(type="string", maxLength=120)),
    "list": ("List opted-in titles and identifiers only", "offset", dict(type="integer", minimum=0, maximum=1000)),
    "excerpt": ("Read one opted-in untrusted excerpt with source offsets", "id", dict(type="string", maxLength=36)),
}


def unique(pairs):
    result = {}
    for key, value in pairs:
        if key in result:
            raise ValueError("Duplicate key")
        result[key] = value
    return result


def invalid_constant(_value):
    raise ValueError("Invalid JSON number")


def decode(data):
    return json.loads(data, object_pairs_hook=unique, parse_constant=invalid_constant)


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


def snapshot(file, collection, *, today=None):
    """Read only bounded metadata streams. Never extract a file or open a URL."""
    today = date.today() if today is None else today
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
            expiry = data.get("expires", "")
            if expiry != "":
                try:
                    through = date.fromisoformat(expiry)
                except (ValueError, TypeError):
                    continue
                if through.isoformat() != expiry or through < today:
                    continue
            title = row["title"]
            original = row.get("text")
            correction = row.get("ocrCorrection")
            text = original if original is not None else correction if correction is not None else row.get("ocrText")
            text = "" if text is None else text
            if type(text) is not str or type(title) is not str:
                raise ValueError("Invalid source")
            items.append(dict(id=key, title=title[:160], excerpt=text[:240],
                              field="text" if original is not None else "ocr", span=[0, min(240, len(text))]))
            if len(items) > 1000:
                raise ValueError("Narrow the selection")
        if len(seen) != info["recordCount"] or not members <= seen:
            raise ValueError("Incomplete snapshot")
        return items


def read_excerpt_export(source, *, today=None):
    """Open a metadata-only export without accepting restore fields or asset paths."""
    today = date.today() if today is None else today
    with source.open("rb") as stream:
        raw = stream.read(MAX_SCOPE + 1)
    if len(raw) > MAX_SCOPE:
        raise ValueError("Oversized excerpt export")
    data = decode(raw.decode("utf-8"))
    if (type(data) is not dict or set(data) != {"format", "schemaVersion", "collectionId", "items"}
            or data["format"] != "enfold-desktop-excerpts" or type(data["schemaVersion"]) is not int
            or data["schemaVersion"] != 1 or type(data["items"]) is not list or len(data["items"]) > 1000):
        raise ValueError("Invalid excerpt export")
    collection = data["collectionId"]
    if type(collection) is not str or str(UUID(collection)) != collection:
        raise ValueError("Expected a collection UUID")
    seen, items = set(), []
    for row in data["items"]:
        if type(row) is not dict or set(row) != {"id", "title", "excerpt", "field", "expires"}:
            raise ValueError("Unexpected excerpt fields")
        key, title, excerpt, field, expiry = (row[name] for name in ("id", "title", "excerpt", "field", "expires"))
        if (type(key) is not str or key in seen or str(UUID(key)) != key or type(title) is not str
                or len(title) > 160 or type(excerpt) is not str or len(excerpt) > 240
                or field not in ("text", "ocr") or type(expiry) is not str):
            raise ValueError("Invalid excerpt item")
        title.encode("utf-8")
        excerpt.encode("utf-8")
        seen.add(key)
        if expiry:
            through = date.fromisoformat(expiry)
            if through.isoformat() != expiry:
                raise ValueError("Expected an ISO expiry date")
            if through < today:
                continue
        items.append(dict(id=key, title=title, excerpt=excerpt, field=field, span=[0, len(excerpt)]))
    return collection, items


def read_source(source, collection=None, *, today=None):
    if source.suffix.lower() == ".json":
        current, items = read_excerpt_export(source, today=today)
        if collection is not None and collection != current:
            raise ValueError("Selected collection does not match the excerpt export")
        return current, items
    if collection is None:
        raise ValueError("Provide the collection UUID for a ZIP snapshot")
    return collection, snapshot(source, collection, today=today)


def private_open(path, flags):
    return os.open(path, flags, 0o600)


def grant(path, source, collection, operations=("search",)):
    if not operations or len(operations) != len(set(operations)) or not set(operations) <= set(OPERATIONS):
        raise ValueError("Choose each allowed operation once")
    day = date.today()
    collection, items = read_source(source, collection, today=day)
    if not items:
        raise ValueError("No opted-in items")
    # Store only fields required by the selected operations. Offsets for
    # stored excerpts still refer to the prefix of the selected source field.
    if "search" not in operations:
        items = [
            dict(id=item["id"], title=item["title"] if "list" in operations else "",
                 excerpt=item["excerpt"] if "excerpt" in operations else "",
                 field=item["field"] if "excerpt" in operations else "text",
                 span=item["span"] if "excerpt" in operations else [0, 0])
            for item in items
        ]
    print("This local grant lasts for up to one hour and ends by local midnight.")
    print("Allowed operations: " + ", ".join(operations))
    for item in items:
        preview = {"id": item["id"]}
        if "list" in operations or "search" in operations:
            preview["title"] = item["title"]
        if "excerpt" in operations or "search" in operations:
            preview.update(excerpt=item["excerpt"], field=item["field"], span=item["span"])
        print(json.dumps(preview, ensure_ascii=False))
    if input("Type ALLOW to grant exactly these operations: ") != "ALLOW":
        return
    now = int(time.time())
    midnight = int(datetime.combine(day + timedelta(days=1), day_time.min).timestamp())
    if midnight <= now:
        raise ValueError("Date changed during approval")
    token = secrets.token_urlsafe(32)
    data = dict(scopeVersion=SCOPE_VERSION, operations=list(operations), expires=min(now + 3600, midnight),
                proof=hashlib.sha256(token.encode()).hexdigest(), collection=collection, items=items)
    with open(path, "x", encoding="utf-8", opener=private_open) as out:
        json.dump(data, out)
    print("Set ENFOLD_TOKEN only for the intended local client process. Keep this value private.")
    print(token)


def read_scope(path, token):
    if not token:
        raise PermissionError("Missing scope token")
    try:
        with path.open("rb") as stream:
            raw = stream.read(MAX_SCOPE + 1)
        if len(raw) > MAX_SCOPE:
            raise ValueError("Oversized scope")
        data = decode(raw)
        expires, proof, items = data["expires"], data["proof"], data["items"]
        if (type(expires) not in (int, float) or not math.isfinite(expires) or expires <= time.time()
                or type(proof) is not str or not hmac.compare_digest(proof, hashlib.sha256(token.encode()).hexdigest())
                or type(items) is not list or len(items) > 1000):
            raise ValueError("Invalid or expired scope")
        # No legacy file can acquire extra operations. Ambiguous formats fail closed.
        if "scopeVersion" not in data and "operations" not in data:
            operations = ("search",)
        else:
            version = data.get("scopeVersion")
            allowed = data.get("operations")
            if (type(version) is not int or version != SCOPE_VERSION or type(allowed) is not list
                    or not allowed or any(type(name) is not str or name not in OPERATIONS for name in allowed)
                    or len(allowed) != len(set(allowed))):
                raise ValueError("Unknown scope format")
            operations = tuple(allowed)
        return data, operations
    except (OSError, ValueError, TypeError, KeyError, OverflowError, RecursionError):
        raise PermissionError("Scope unavailable") from None


def authorized(path, token):
    return read_scope(path, token)[0]["items"]


def tool_description(name):
    description, key, value = TOOL_SCHEMAS[name]
    schema = dict(type="object", properties={key: value}, required=[key], additionalProperties=False)
    return dict(name=name, description=description, inputSchema=schema, annotations={"readOnlyHint": True})


def serve(path):
    token = os.environ.pop("ENFOLD_TOKEN", "")
    initial_scope = read_scope(path, token)
    data, allowed = initial_scope

    def run_operation(name, args):
        hits = project(data["items"], name, args)
        with open(path.with_suffix(".audit.jsonl"), "a", encoding="utf-8", opener=private_open) as audit:
            audit.write(json.dumps(dict(at=int(time.time()), op=name, count=len(hits))) + "\n")
        return hits

    server = Protocol(allowed, tool_description, run_operation)
    count = 0
    while line := sys.stdin.buffer.readline(16385):
        if len(line) > 16384 or not line.endswith(b"\n") or count >= 120:
            return
        count += 1
        try:
            if read_scope(path, token) != initial_scope:
                return
            response = server.response(line, decode)
            if response is None:
                continue
            wire = json.dumps(response)
            if read_scope(path, token) != initial_scope:
                return
            print(wire, flush=True)
        except OSError:
            # The scope, audit path or stdio client disappeared. Do not disclose.
            return


def main():
    parser = argparse.ArgumentParser()
    commands = parser.add_subparsers(dest="action", required=True)
    for command in ("grant", "serve", "revoke"):
        sub = commands.add_parser(command)
        sub.add_argument("scope", type=Path)
        if command == "grant":
            sub.add_argument("source", type=Path)
            sub.add_argument("collection", nargs="?", help="Required for legacy ZIP snapshots")
            sub.add_argument("--allow", action="append", choices=OPERATIONS,
                             help="Repeat to allow additional operations; defaults to search only.")
    args = parser.parse_args()
    try:
        if args.action == "grant":
            grant(args.scope, args.source, args.collection, tuple(args.allow or ("search",)))
        elif args.action == "serve":
            serve(args.scope)
        else:
            authorized(args.scope, os.environ.get("ENFOLD_TOKEN", ""))
            args.scope.unlink()
    except (OSError, ValueError, BadZipFile, AttributeError, KeyError, TypeError, RecursionError, EOFError):
        sys.exit("Could not complete the local scope operation.")


if __name__ == "__main__":
    main()
