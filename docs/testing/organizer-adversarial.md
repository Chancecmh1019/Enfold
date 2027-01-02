# Adversarial organizer evaluation

Run the host-model workflow on the release branch. It compares the current coverage prompt and a focused evidence-selection prompt on both pinned 0.8B GGUFs. Only synthetic inputs go to a loopback model server. The Kotlin test uses the same coverage splitting, production grammar and evidence reducer as the app. Hosted latency and RSS are not Android measurements.

The 240 documents are 20 variants of 12 hand-labeled templates, not 240 independent real-world documents. Distractions include navigation, unrelated dates, nested JSON, instruction-like source text, reordered evidence, multilingual lines, OCR corruption and multi-window documents. Compare precision, recall, exact documents, clean abstentions, malformed windows, generated tokens, p50/p95 and model bytes. Rows whose primary evidence is a negation, correction or date must be reviewed individually; a strong average cannot justify losing a critical limitation. An empty or malformed model reply is not a verified summary.

Do not select a larger model merely to improve this set. Select a prompt only after the paired comparison and a fresh holdout, then verify Android background completion and latency on a physical phone. The focused prompt in the test is an experimental candidate, not a shipping default.

## Independent evidence gate

The holdout has 24 new templates, four evidence/noise placements per template, and separate distractors. Evaluate category errors and critical evidence separately from line overlap: correct text filed under the wrong heading is not an exact result. Compare unsupported time headings, critical misses (changes, negation and costs), and noise before and after the app's evidence reducer. Use the sweep to shortlist, not the holdout to train repeatedly. The scheduled host test does not verify Android process lifetime. A separate 13+ window test asserts the reducer does not publish until all windows are available and never reruns a checkpointed window.

## Hybrid candidate and acceptance

The ledger candidate uses exact evidence for bounded coherent documents and the grounded small-model prompt for ambiguous or long inputs. It reports how often it avoids the model so mixed-pipeline quality is never presented as model-only quality. The candidate must reach at least 80% precision and 80% recall on independently labeled documents; unsupported time headings and critical reversals are separately disqualifying. Repeated variants of a template are not independent real documents. Before enabling a candidate, also audit ambiguous examples with plausible unrelated prose and confirm long-window behavior, not just the short extractive route.
