#!/usr/bin/env python3
"""Score the organizer's synthetic fixture run; native failures are not abstentions."""
import argparse
import collections
import json
import statistics


def divide(a, b):
    return a / b if b else None


def aggregate(rows):
    states = collections.Counter(r["state"] for r in rows)
    eligible = [r for r in rows if not r["gold_abstain"]]
    positives = [r for r in rows if r["gold_abstain"]]
    selected, expected, overlap = 0, 0, 0
    for r in rows:
        gold = set(r["gold_important_ids"])
        choice = set(r["selected_ids"])
        expected += len(gold)
        selected += len(choice)
        overlap += len(gold & choice)
    native = [r["telemetry"] for r in rows if r["telemetry"] is not None]
    decoded = [r["telemetry"] for r in rows if r["state"] == "ok"]
    return {
        "examples": len(rows),
        "states": dict(sorted(states.items())),
        "invalid_outputs": states["invalid"],
        "native_failures": states["native_failure"],
        "valid_output_rate_per_call": divide(states["ok"], len(native)),
        "line_micro_precision": divide(overlap, selected),
        "line_micro_recall": divide(overlap, expected),
        "line_micro_f1": divide(2 * overlap, expected + selected),
        "line_true_positive": overlap,
        "line_selected": selected,
        "line_expected": expected,
        "type_correct": None if rows[0]["variant"] == "old"
            else sum(r["type"] == r["gold_type"] for r in eligible),
        "type_accuracy_on_non_abstention_cases": None if rows[0]["variant"] == "old"
            else divide(sum(r["type"] == r["gold_type"] for r in eligible), len(eligible)),
        "gold_abstain_cases": len(positives),
        "correct_abstentions": sum(r["abstained"] for r in positives),
        "false_abstentions": sum(r["abstained"] for r in eligible),
        "non_abstention_cases": len(eligible),
        "prompt_tokens_total": sum(t["prompt_tokens"] for t in native),
        "generated_tokens_total_including_failed_calls": sum(t["generated_tokens"] for t in native),
        "generated_tokens_median_valid_calls": statistics.median(t["generated_tokens"] for t in decoded)
            if decoded else None,
        "elapsed_seconds_total": sum(r["elapsed_us"] for r in rows) / 1e6,
        "elapsed_ms_median_all_examples": statistics.median(r["elapsed_us"] for r in rows) / 1e3,
        "elapsed_ms_median_model_calls": statistics.median(t["native_total_us"] for t in native) / 1e3
            if native else None,
        "cases_where_old_excerpt_alignment_failed":
            sum(any(not ids for ids in r["input_source_ids"]) for r in rows) if rows[0]["variant"] == "old" else None,
    }


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("jsonl")
    parser.add_argument("--expect", type=int, default=30, help="Expected cases per arm (default: 30)")
    args = parser.parse_args()
    all_rows = collections.defaultdict(list)
    with open(args.jsonl, encoding="utf-8") as file:
        for line in file:
            row = json.loads(line)
            all_rows[row["variant"]].append(row)
    if not all_rows:
        parser.error("empty run")
    cases = None
    for variant, rows in all_rows.items():
        ids = {r["id"] for r in rows}
        if len(ids) != len(rows) or len(ids) != args.expect or (cases is not None and cases != ids):
            parser.error(f"incomplete, repeated or unpaired cases in {variant}")
        cases = ids
    print(json.dumps({v: aggregate(r) for v, r in all_rows.items()}, ensure_ascii=False, indent=2))


if __name__ == "__main__":
    main()
