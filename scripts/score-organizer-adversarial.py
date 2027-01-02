"""Aggregate the paired synthetic organizer benchmark; fail on incomplete coverage."""
import collections
import json
import math
import pathlib
import sys

path = pathlib.Path(sys.argv[1])
expected_count = int(sys.argv[2])
rows = collections.defaultdict(dict)
for line in path.read_text(encoding="utf-8").splitlines():
    row = json.loads(line)
    profile, case = row["profile"], row["id"]
    assert case not in rows[profile], (profile, case)
    rows[profile][case] = row
profiles = set(sys.argv[3].split(",")) if len(sys.argv) > 3 else {"current", "focused", "grounded"}
assert set(rows) == profiles and (profiles in ({"screen"}, {"screen", "triage"}) or ("current" in profiles and len(profiles) >= 2))
reference = rows["screen"] if "screen" in profiles else rows["current"]
assert all(entries.keys() == reference.keys() for entries in rows.values())
assert len(reference) == expected_count
for profile, entries in sorted(rows.items()):
    group = list(entries.values())
    expected = sum(r["expected"] for r in group)
    tp = sum(r["correct"] for r in group)
    fp = sum(r["noise"] for r in group)
    duration = sorted(r["elapsed_ms"] for r in group)
    transfer = [r for r in group if r.get("transfer")]
    transfer_hit = sum(r["correct"] for r in transfer)
    print(profile, json.dumps({
        "documents": len(group),
        "transfer_documents": len(transfer),
        "transfer_precision": round(transfer_hit / max(1, sum(r["correct"] + r["noise"] for r in transfer)), 4),
        "transfer_recall": round(transfer_hit / max(1, sum(r["expected"] for r in transfer)), 4),
        "transfer_critical_misses": sum(r.get("critical_misses", 0) for r in transfer),
        "explicit_source_scope": sum(r.get("explicit_source_scope", False) for r in group),
        "unscoped_precision": round(sum(r["correct"] for r in group if not r.get("explicit_source_scope") and not r.get("transfer")) /
                                    max(sum(r["correct"] + r["noise"] for r in group if not r.get("explicit_source_scope") and not r.get("transfer")), 1), 4),
        "unscoped_recall": round(sum(r["correct"] for r in group if not r.get("explicit_source_scope") and not r.get("transfer")) /
                                 max(sum(r["expected"] for r in group if not r.get("explicit_source_scope") and not r.get("transfer")), 1), 4),
        "extractive_routes": sum(r.get("extractive_route", False) for r in group),
        "precision": round(tp / max(tp + fp, 1), 4),
        "recall": round(tp / max(expected, 1), 4),
        "exact_documents": sum(r["correct"] == r["expected"] and not r["noise"] and not r["invalid"]
                                  and not r.get("wrong_heading",0) for r in group),
        "clean_abstentions": sum(not r["expected"] and not r["noise"] and not r["invalid"] for r in group),
        "wrong_headings": sum(r.get("wrong_heading", 0) for r in group),
        "unsupported_time_headings": sum(r.get("unsupported_time", 0) for r in group),
        "raw_wrong_headings": sum(r.get("raw_wrong_heading", 0) for r in group),
        "raw_unsupported_time_headings": sum(r.get("raw_unsupported_time", 0) for r in group),
        "raw_true_positives": sum(r.get("raw_correct", 0) for r in group),
        "raw_false_positives": sum(r.get("raw_noise", 0) for r in group),
        "critical_misses": sum(r.get("critical_misses", 0) for r in group),
        "invalid_windows": sum(r["invalid"] for r in group),
        "windows": sum(r["prompts"] for r in group),
        "output_tokens": sum(r["output_tokens"] for r in group),
        "input_tokens": sum(r.get("input_tokens", 0) for r in group),
        "prefill_tok_s": round(1000 * sum(r.get("input_tokens", 0) for r in group) /
                               max(1, sum(r.get("prefill_ms", 0) for r in group)), 2),
        "generation_tok_s": round(1000 * sum(r["output_tokens"] for r in group) /
                                  max(1, sum(r.get("decode_ms", 0) for r in group)), 2),
        "p50_ms": duration[math.ceil(.50 * len(duration)) - 1],
        "p95_ms": duration[math.ceil(.95 * len(duration)) - 1],
    }))
