"""Fail release verification if Google Play could omit a selectable app language."""

import json
import re
import sys

config = sys.stdin.read()
try:
    data = json.loads(config)
except json.JSONDecodeError:
    chunks = re.findall(r"\bsplit_dimension\s*[{<]([^}>]*)[}>]", config)
    language = [part for part in chunks if re.search(r'\bvalue\s*:\s*"?LANGUAGE"?\b', part)]
    ok = len(language) == 1 and re.search(r"\bnegate\s*:\s*true\b", language[0])
else:
    opt = data.get("optimizations", {})
    dimensions = opt.get("splitsConfig", opt.get("splits_config", {}))
    rules = dimensions.get("splitDimension", dimensions.get("split_dimension", []))
    language = [rule for rule in rules if rule.get("value") in ("LANGUAGE", 3)]
    ok = len(language) == 1 and language[0].get("negate") is True
if not ok:
    sys.exit("App language splits must be disabled for the offline language picker.")
print("App language splits are disabled.")
