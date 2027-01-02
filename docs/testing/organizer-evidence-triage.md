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
