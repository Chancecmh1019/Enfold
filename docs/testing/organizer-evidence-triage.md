# Evidence triage before generation

This experiment changes the model's selectable input, not the original capture or the
shipping organizer. Compare `screen` and `triage` with the same 64 examples, two
pinned GGUF files and identical generation limits. Read precision, recall, critical
misses and p95 by profile. The transfer set remains separate from the stress controls;
do not promote a gain on scoped controls alone.

The first pass tries to recognize plainly labeled older references when there is
independent evidence of a current item. It preserves qualified corrections and
source IDs. An ambiguous line defaults to eligible; an archive-only document is not
treated as noise. It adds no model, runtime dependency, download, or network request.

A possible next pass is multilingual semantic retrieval: [Multilingual E5 Small](https://huggingface.co/intfloat/multilingual-e5-small)
can rank sentences against targeted queries, but similarity alone cannot decide which plan is current
or distinguish affirmation from negation. [BGE multilingual reranker](https://huggingface.co/BAAI/bge-reranker-v2-m3)
is a cross-encoder alternative to test offline before considering deployment. Neither is packaged here.
[Google Play model size limits](https://developer.android.com/google/play/on-device-ai#considerations)
still apply to a future bundle; inspect actual generated sizes and peak device memory rather than counting only weight files.

## Paired outcome (2027-01-02)

[Exact CI run](https://github.com/Chancecmh1019/Enfold/actions/runs/53308995349),
commit `7df5aa0`. Both model jobs and the Android build passed. Each model
ran 64 identical documents per arm; no invalid windows.

| Model | Unscoped long precision | Unscoped long recall | Independent precision / recall | Critical misses | Host p95 |
| --- | ---: | ---: | ---: | ---: | ---: |
| Qwen2.5 1.5B | 33.11% to 39.06% | 92.59% unchanged | 75% / 100%, unchanged | 50 unchanged | 5,720 ms to 5,301 ms |
| Qwen3.5 2B | 51.76% to 54.17% | 81.48% to 72.22% | 75.86% / 66.67%, unchanged | 64 to 67 | 5,487 ms to 5,259 ms |

Critical misses include omissions and wrong headings, not just reversals. Unsupported
time headings rose from zero to one for Qwen2.5 and fell from three to two for Qwen3.5.
This rule removes some noisy selections, but neither arm meets the release quality
threshold. Do not enable it in production. Timings represent the Linux test host,
not Android. The one-time caller has been removed from normal Android CI so unrelated
commits do not run these models.

## Follow-up: annotations without excluding any source line

[Exact run](https://github.com/Chancecmh1019/Enfold/actions/runs/53311610450),
commit `9ad01a1`. Both models completed both 64-document arms with zero invalid windows.
Independent transfer results did not change for either model.

| Model | Unscoped long precision | Unscoped long recall | Critical misses | Unsupported time headings | Host p95 |
| --- | ---: | ---: | ---: | ---: | ---: |
| Qwen2.5 1.5B | 33.11% to 35.51% | 92.59% to 90.74% | 50 to 51 | 0 to 1 | 4,435 ms to 4,687 ms |
| Qwen3.5 2B | 51.76% to 41.44% | 81.48% to 85.19% | 64 unchanged | 3 to 2 | 5,478 ms to 5,929 ms |

The annotation failed the quality gate. Do not activate either experimental profile.
The separate Android build failed to resolve KSP 2.3.16 before compiling; no dependency
version changed in this experiment. The normal CI caller has been removed after the one-time run.
