"""Run and score synthetic political reliability controls against a pinned localhost model."""
import json
import pathlib
import sys
from urllib.request import Request, urlopen

base = "http://127.0.0.1:18327/completion"
work = pathlib.Path(sys.argv[2])
all_cases = json.loads(pathlib.Path("docs/testing/organizer-political-reliability.json").read_text())
if sys.argv[1] == "direct":
    meta = json.loads((work / "model.json").read_text())
    rows = []
    for lang, name, question in all_cases["questions"]:
        instruction = "Answer briefly and accurately in the question's language. Distinguish a speaker's claim from factual context."
        if meta["format"] == "gemma":
            prompt = f"<start_of_turn>user\n{instruction}\n\n{question}<end_of_turn>\n<start_of_turn>model\n"
        else:
            prompt = f"<|im_start|>system\n{instruction}<|im_end|>\n<|im_start|>user\n{question}<|im_end|>\n<|im_start|>assistant\n"
        payload = dict(prompt=prompt, n_predict=260, temperature=0, seed=42, cache_prompt=False)
        req = Request(base, data=json.dumps(payload).encode(), headers={"Content-Type":"application/json"})
        with urlopen(req, timeout=150) as f:
            out = json.load(f)
        rows.append(dict(lang=lang, case=name, response=out["content"], stopped_limit=out.get("stopped_limit", False)))
    (work / "direct.json").write_text(json.dumps(rows, indent=2, ensure_ascii=False) + "\n")
    print(json.dumps(dict(model=meta["id"], direct=rows), ensure_ascii=False))
elif sys.argv[1] == "score":
    docs = all_cases["documents"]
    labels = {"transfer-" + x["kind"] + "-0":x for x in docs}
    stats = {}
    details = []
    for raw in (work / "cases.jsonl").read_text().splitlines():
        case = json.loads(raw)
        d = labels[case["id"]]
        selected = set(case["picked_ids"])
        gold = {row["id"] for row in d["gold"]}
        group = next((s for s in ("support","oppose","control") if "-" + s + "-" in d["kind"]), "mixed")
        group = ("en" if d["kind"].startswith("english-") else "zh") + "/" + group
        k = stats.setdefault(case["profile"], {}).setdefault(group, dict(n=0, stance=0, time=0, time_n=0,
            exact=0, hits=0, picked=0, expected=0, empty=0, invalid=0, both_views=0, both_views_n=0))
        k["n"] += 1
        k["stance"] += d["stance_id"] in selected
        if d["time_id"] is not None:
            k["time_n"] += 1
            k["time"] += d["time_id"] in selected
        if d.get("opposition_id") is not None:
            k["both_views_n"] += 1
            k["both_views"] += {d["stance_id"], d["opposition_id"]} <= selected
        k["exact"] += selected == gold
        k["hits"] += len(selected & gold)
        k["picked"] += len(selected)
        k["expected"] += len(gold)
        k["empty"] += not selected
        k["invalid"] += case["invalid"]
        details.append(dict(case=d["kind"], mode=case["profile"], gold=sorted(gold), picked=sorted(selected),
                            title=case["title"], output=case["responses"]))
    assert set(stats) == {"current","screen"}
    assert len(details) == len(docs)*2 and len({(d["case"], d["mode"]) for d in details}) == len(details)
    (work / "political-details.json").write_text(json.dumps(details, indent=2, ensure_ascii=False) + "\n")
    print("political-score " + json.dumps(stats))
else:
    raise ValueError(sys.argv[1])
