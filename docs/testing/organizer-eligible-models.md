# Eligible non-mainland model benchmark

The evaluation-only candidate list is Gemma 3 1B IT, LFM2.5 1.2B Instruct,
LFM3 1.7B, and Granite 4.0 H 1B Instruct. The four use the same pinned engine,
three host CPU threads, 2,048-token context, 64 documents and numeric selection
grammar from the first screen. Report unscoped and transfer-relevant precision
and recall separately, and inspect invalid windows and critical misses.

The existing pressure test uses the same model bytes, starts each process three
times, runs repeated short and long cases, and checks a new request after
cancellation. Report host latency, first token, peak memory and repeatability.
The suite does not assess political viewpoints; the four independent semantic
cases are cancellation, order total, mixed-language logistics and UI-only text.

These are tests on the draft branch, not bundled models, a Play manifest change,
or a new production default. Host performance is not handset performance.

## Expansion after the source audit

The follow-up compares eight newly pinned eligible variants, without rerunning the
original four jobs. It uses the identical engine, 64 cases, selector grammar, token budget and pressure suite.
The LFM2.5 2.6B reasoning checkpoint is tested under the same constrained decoding policy,
using an empty reasoning block before the bounded answer; this does not report its default free-form behavior.
No China-mainland or Qwen-derived weights are included.
