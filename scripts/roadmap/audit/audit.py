"""Check audited ID coverage and evidence locations without changing the shared roadmap."""
import argparse
from pathlib import Path
import re

ROOT = Path(__file__).resolve().parents[3]
TARGET = ROOT / "docs/roadmap-codex/audit/CHECKLIST.md"
KEY = re.compile(r"(?:[0-9]{2}|[0-9]+\.[0-9]+|Later|[A-Z]+[0-9][A-Za-z0-9.-]*|[A-Z]+-[A-Za-z0-9-]+)")


def ids(text):
    result = {}
    for n, line in enumerate(text.splitlines(), 1):
        decision = re.match(r"- \*\*(DEC-\d+):", line)
        if decision:
            result[decision[1]] = n
        if not line.startswith("| ") or line.startswith("| V4.0 screen ID "):
            continue
        first = line.split("|")[1].strip().split()
        if not first or not KEY.fullmatch(first[0]):
            continue
        result.setdefault(first[0], n)
    return result


def location(value):
    if value == "-":
        return "No direct test"
    path = ROOT / value
    if not path.is_file():
        matches = list((ROOT / "androidApp/src").rglob(value + ".kt"))
        if len(matches) != 1:
            raise ValueError(value)
        path = matches[0]
    if not path.stat().st_size:
        raise ValueError(value)
    return f"[{path.name}](../../../{path.relative_to(ROOT).as_posix()})"


def build(mapping):
    road = ids((ROOT / "docs/ROADMAP.md").read_text(encoding="utf-8"))
    check = ids((ROOT / "docs/CHECKLIST.md").read_text(encoding="utf-8"))
    rows = {}
    for line in mapping.splitlines():
        priority, keys, path, test, gap = line.split("|")
        if priority not in {"P0", "P1", "P2", "Gate", "Retired", "Policy"} or not gap.strip():
            raise ValueError(line)
        for key in keys.split():
            if key in rows:
                raise ValueError(f"Repeated {key}")
            rows[key] = priority, location(path), location(test), gap
    expected = set(road) | set(check)
    if rows.keys() != expected:
        raise ValueError(f"Missing {sorted(expected - rows.keys())}, extra {sorted(rows.keys() - expected)}")
    out = [
        "# Requirement review",
        "",
        f"{len(rows)} distinct IDs from {len(road)} roadmap and {len(check)} checklist keys.",
        "See [run and scope](RESULTS.md) and [dependency queue](INTEGRATION.md).",
        "P0 protects originals and privacy. P1 covers core workflows and verification. P2 follows their dependencies.",
        "Gate requires an external decision or resource. Policy is an ongoing constraint. Retired identifies a superseded request.",
        "A test link indicates related evidence only. No build alone establishes feature reachability.",
        "",
        "| ID | Existing checklist | Queue | Disposition | Evidence anchor | Related check | Remaining acceptance |",
        "|---|---|---|---|---|---|---|",
    ]
    for key, (priority, path, test, gap) in rows.items():
        req = f"[{key}](../../ROADMAP.md#L{road[key]})" if key in road else key
        link = f"[row](../../CHECKLIST.md#L{check[key]})" if key in check else "Historical"
        state = {"Gate": "Blocked", "Retired": "Superseded"}.get(priority, "Partial")
        out.append(f"| {req} | {link} | {priority} | {state} | {path} | {test} | {gap} |")
    return "\n".join(out) + "\n"


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--write", action="store_true")
    args = parser.parse_args()
    output = build(Path(__file__).with_name("review.psv").read_text(encoding="utf-8"))
    if args.write:
        TARGET.write_text(output, encoding="utf-8", newline="\n")
    elif TARGET.read_text(encoding="utf-8") != output:
        raise SystemExit("Stale ID report")
    print(output.splitlines()[2])
