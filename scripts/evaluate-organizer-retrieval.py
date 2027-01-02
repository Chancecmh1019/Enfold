"""Rank identical Enfold sections on CPU with fixed model revisions and no remote code."""
import hashlib
import json
import pathlib
import resource
import statistics
import sys
import time

import torch
from huggingface_hub import snapshot_download
from transformers import AutoModel, AutoTokenizer

specs = {
    "e5": ("intfloat/multilingual-e5-small", "fd1525a9fd15316a2d503bf26ab031a61d056e98"),
    "bge": ("onnx-community/bge-reranker-v2-m3-ONNX", "90213ffc6a8e6f051a6331269a0f5526cdd896f6"),
}
key, corpus, out = sys.argv[1:]
torch.set_num_threads(3)
torch.set_num_interop_threads(1)
repo, revision = specs[key]
weight_path = "model.safetensors" if key == "e5" else "onnx/model_quantized.onnx"
home = pathlib.Path(snapshot_download(repo_id=repo, revision=revision, allow_patterns=[
    "config.json", weight_path, "tokenizer.json", "tokenizer_config.json",
    "special_tokens_map.json", "sentencepiece.bpe.model"]))
weight = home / weight_path
assert 0 < weight.stat().st_size < 1_495_000_000
if key == "bge":
    with weight.open("rb") as f:
        assert weight.stat().st_size == 570727094
        assert hashlib.file_digest(f, "sha256").hexdigest() == "912fc1215c2dbff6499700534bd8d31253af01573861abbfc43afd1fab6cce5d"
rows = [json.loads(line) for line in pathlib.Path(corpus).read_text().splitlines()]
assert len(rows) == len({d["id"] for d in rows}) == 64
start = time.perf_counter()
tok = AutoTokenizer.from_pretrained(home, local_files_only=True, trust_remote_code=False)
if key == "e5":
    model = AutoModel.from_pretrained(home, local_files_only=True, trust_remote_code=False, use_safetensors=True).eval()
else:
    import onnxruntime as ort
    options = ort.SessionOptions()
    options.intra_op_num_threads = 3
    options.inter_op_num_threads = 1
    model = ort.InferenceSession(str(weight), sess_options=options, providers=["CPUExecutionProvider"])
load_ms = round((time.perf_counter()-start)*1000)
query = "Find original evidence central to the current document: decisions, deadlines, restrictions, amounts or conclusions. Prefer current facts over old or unrelated references."
def inputs(*data):
    return tok(*data, padding=True, truncation=True, max_length=256, return_tensors="pt")
def embed(values):
    batch = inputs(values)
    h = model(**batch).last_hidden_state
    mask = batch["attention_mask"].unsqueeze(-1)
    return torch.nn.functional.normalize((h*mask).sum(1)/mask.sum(1), dim=1)
cases = []
with torch.inference_mode():
    qvec = embed(["query: " + query]) if key == "e5" else None
    for d in rows:
        ids = [i+1 for i,t in enumerate(d["lines"]) if t.strip()]
        lines = [d["lines"][i-1] for i in ids]
        tick = time.perf_counter()
        scores = []
        for j in range(0,len(lines),8):
            batch = lines[j:j+8]
            if key == "e5":
                score = (embed(["passage: " + t for t in batch]) @ qvec.T).flatten()
            else:
                encoded = inputs([query]*len(batch), batch)
                feed = {field.name: encoded[field.name].numpy() for field in model.get_inputs()}
                score = model.run(["logits"], feed)[0].reshape(-1)
            scores.extend(score.tolist())
        elapsed = (time.perf_counter()-tick)*1000
        ranked = [i for i,s in sorted(zip(ids,scores),key=lambda p:(-p[1],p[0]))]
        cases.append({**d,"ranked":ranked,"inference_ms":round(elapsed)})
def metrics(group, k):
    tp = sum(len(set(d["ranked"][:k]) & set(d["gold"])) for d in group)
    picked = sum(len(d["ranked"][:k]) for d in group)
    gold = sum(len(d["gold"]) for d in group)
    return dict(n=len(group),correct=tp,precision=tp/max(1,picked),recall=tp/max(1,gold),
                false_selections_in_empty_cases=sum(len(d["ranked"][:k]) for d in group if not d["gold"]))
summary = {"model":repo,"revision":revision,"weight_bytes":weight.stat().st_size,
    "host_peak_rss_kib":resource.getrusage(resource.RUSAGE_SELF).ru_maxrss,"load_ms":load_ms,
    "p50_document_ms":round(statistics.median(d["inference_ms"] for d in cases)),
    "metrics":{name:{k: metrics(group,k) for k in (1,3,5)} for name,group in
    (("all",cases),("unscoped",[d for d in cases if not d["explicit_source_scope"] and not d["transfer"]]),
     ("transfer",[d for d in cases if d["transfer"]]))}}
pathlib.Path(out).write_text(json.dumps({"summary":summary,"cases":cases},ensure_ascii=False,indent=2)+"\n")
print("retrieval-score "+json.dumps(summary))
