"""Rank only completed model screens and keep long and transfer metrics separate."""
import json
from pathlib import Path
import sys

def f1(p, r):
    return 2 * p * r / (p + r) if p + r else 0

rows = []
for file in Path(sys.argv[1]).rglob("summary.txt"):
    meta = json.loads(file.with_name("model.json").read_text())
    stats = json.loads(file.read_text().strip().removeprefix("screen "))
    pp, rr = stats["transfer_precision"], stats["transfer_recall"]
    lp, lr = stats["unscoped_precision"], stats["unscoped_recall"]
    score = (f1(pp, rr) + f1(lp, lr)) / 2
    gate = min(pp, rr, lp, lr) >= .80 and stats["critical_misses"] == 0
    rows.append(dict(model=meta["id"], screen_rank_score=round(score, 4),
                     transfer_precision=pp, transfer_recall=rr, long_precision=lp, long_recall=lr,
                     critical_misses=stats["critical_misses"], unsupported_time=stats["unsupported_time_headings"],
                     host_p95_ms=stats["p95_ms"], host_generation_tok_s=stats["generation_tok_s"],
                     model_bytes=meta["bytes"], acceptance_gate=gate))
rows.sort(key=lambda x: (-x["screen_rank_score"], x["critical_misses"], x["host_p95_ms"]))
report = dict(expected_models=int(sys.argv[2]), finished_models=len(rows), ranked=rows,
              qualified_for_deeper_testing=[m["model"] for m in rows[:3]])
print(json.dumps(report, indent=2))
if len(rows) != int(sys.argv[2]):
    sys.exit("Model screen incomplete; do not interpret partial ranks as final.")
