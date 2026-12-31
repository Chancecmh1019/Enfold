# Offline evaluation protocol

Run python scripts/evaluate.py --write cases.jsonl to materialize 300 synthetic
cases. Each family is a small template sweep, unsuitable for estimating population
accuracy. Feed only id and text to the engine. Compare under the same OS, ABI,
device, temperatures, time zone (Asia/Taipei), locale, reference day, model
digest, context size and seed. Keep these conditions in a separate lab log.
Separate warm-up from repeat runs. No candidate results are claimed.

Pass --results predictions.jsonl with one object per id containing value,
span (zero-based half-open Python character offsets), abstain, refused, ms,
peak_mib, thermal_status and battery_mah. Include null value and span for
abstention. Record battery deltas per trial without double counting.
No data for a metric means an incomplete trial. A schema error or missing ID
invalidates a comparison. Screen encoder/ASR datasets separately.

Models are selected using SAF with an independently sourced SHA-256. Identity
text is user input. Only exact bytes are verified, no signature or license
inference. Other versions remain until manually deleted. No automatic download.
