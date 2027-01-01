# Organizer checkpoint comparison status

Selection: **not frozen**. Both the named ReAligned card and the official Qwen
source model declare Apache-2.0. That identifies the published license, not
Play Console approval or measured release quality.

| Artifact | Pin / provenance | Bytes | SHA-256 | Quantization |
| --- | --- | ---: | --- | --- |
| ReAligned-Qwen3.5-0.8B-Q4_K.gguf | [Pinned model card and tree](https://huggingface.co/Lazarus-Ai/ReAligned-Qwen3.5-0.8B-GGUF/tree/79c9a4ab055e2eebcd41b766f938c9dfe9890dcc) | 527502816 | `06d1b6697ce4ed1a6441b085b766abc764c36aaacd71461a9c4faafa5545ffc6` | Verified from file metadata: GGUF `general.file_type=15`, `MOSTLY_Q4_K_M` in pinned llama.cpp |
| Qwen3.5-0.8B-Q4_0.gguf | [Pinned ggml-org conversion of official Qwen](https://huggingface.co/ggml-org/Qwen3.5-0.8B-GGUF/tree/9447f74101aeb4e93621884dfa36ee8effb8831b) | 563036064 | `57d1997790d1744fba5b40a7317df71ea5e2acee28c47e78f0cce39c0703f8cf` | Q4_0 (pinned remote file metadata; not downloaded for this run) |
| ReAligned-Qwen3.5-0.8B-Q4_0.gguf | [Pinned alternate from the same publisher](https://huggingface.co/Lazarus-Ai/ReAligned-Qwen3.5-0.8B-GGUF/tree/79c9a4ab055e2eebcd41b766f938c9dfe9890dcc) | 501452256 | `af5a87f85c57a8534488f45de0f5c4475aa20cb312fa616ef159bfc9bcb11ff1` | Q4_0 (pinned remote file metadata; not downloaded for this run) |

The [official Qwen source card](https://huggingface.co/Qwen/Qwen3.5-0.8B) ships
Transformers files, not a first-party matched Q4_K_M artifact. Both the pinned
and current approved ggml-org conversion trees listed Q4_0 and no Q4_K_M.
Comparing Q4_0 to Q4_K_M would conflate checkpoint and quantizer effects. To
isolate the checkpoint difference later, pin a common quantizer and record
conversion provenance (or use the explicit Q4_0 pair). The available shared
temporary storage was approximately 1.2 GB; additional artifacts would consume
the reserved 1 GB headroom. No second weights were downloaded or scored.
