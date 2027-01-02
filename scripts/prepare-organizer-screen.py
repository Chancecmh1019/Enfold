"""Prepare one immutable evaluation-only model. Nothing is staged into an Android asset pack."""
import hashlib
import json
from pathlib import Path
import re
import subprocess
import sys

root = Path(__file__).resolve().parents[1]
candidate, out = sys.argv[1:3]
out = Path(out)
out.mkdir(parents=True, exist_ok=True)
play_models = json.loads((root / "gradle/play-ai-inputs.json").read_text())
catalog = json.loads((root / "docs/testing/model-screen-inputs.json").read_text())
extra = root / "docs/testing/political-model-inputs.json"
if extra.exists():
    additions = json.loads(extra.read_text())
    assert not (set(catalog) & set(additions))
    catalog.update(additions)
for name, pack, template, terms in [
    ("realigned", "play_realigned", "qwen", "Apache-2.0"),
    ("lfm", "play_lfm", "chatml", "Liquid LFM 1.0 License"),
    ("granite", "play_granite", "granite", "Apache-2.0"),
]:
    catalog[name] = dict(next(item for item in play_models if item["pack"] == pack),
                         format=template, license=terms)
model = catalog[candidate]
size = model["bytes"]
assert 10_000_000 < size < 1_495_000_000, "Prescreen against the conservative raw-file budget"
assert re.fullmatch(r"[\w.-]+/[\w.-]+", model["source"])
assert re.fullmatch(r"[0-9a-f]{40}", model["revision"])
assert re.fullmatch(r"[\w.-]+\.gguf", model["file"])
assert re.fullmatch(r"[0-9a-f]{64}", model["sha256"])
url = f"https://huggingface.co/{model['source']}/resolve/{model['revision']}/{model['file']}"
weights = out / "candidate.gguf"
temp = weights.with_suffix(".part")
try:
    subprocess.run(["curl", "--fail", "--silent", "--show-error", "--location",
                    "--proto", "=https", "--proto-redir", "=https", "--retry", "3",
                    "--connect-timeout", "20", "--max-time", "900",
                    "--max-filesize", str(size), url, "--output", str(temp)], check=True)
    with temp.open("rb") as stream:
        assert stream.read(4) == b"GGUF"
        stream.seek(0)
        digest = hashlib.file_digest(stream, "sha256").hexdigest()
    assert temp.stat().st_size == size and digest == model["sha256"]
    temp.replace(weights)
finally:
    temp.unlink(missing_ok=True)
(out / "model.json").write_text(json.dumps(dict(model, id=candidate, url=url), indent=2) + "\n")
print("Verified", candidate, size, digest)
