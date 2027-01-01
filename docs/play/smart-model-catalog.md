# Candidate local organizer catalog

These are three alternative text organizers, not three models that cooperate.
Offer at most one active model at a time, and only after verifying its installed
payload, Android runtime and approved license. A missing, incomplete or unusable
pack is not active. OCR and speech-to-text are separate recognizers, not secondary
text models. Built-in OCR remains independent of selection; offline speech needs
its own compatible recognizer and speech model.

## Exact checkpoints

| Candidate and publisher | Exact GGUF bytes (decimal MB) | Immutable repository revision | Publisher-listed file SHA-256 |
| --- | ---: | --- | --- |
| [LiquidAI LFM2.5-1.2B-Instruct Q4_K_M](https://huggingface.co/LiquidAI/LFM2.5-1.2B-Instruct-GGUF/blob/8ed288026e23958ad9dfa92d53ed773a8eee7125/LFM2.5-1.2B-Instruct-Q4_K_M.gguf) | 730,895,168 (731 MB) | `8ed288026e23958ad9dfa92d53ed773a8eee7125` | `b1b3de114215d9507409a662a501a631095a479a419584e8a2ded6304b19b4f5` |
| [IBM Granite 4.0 H-1B Instruct Q4_K_M](https://huggingface.co/ibm-granite/granite-4.0-h-1b-GGUF/blob/408580999f394d67b425c1e99ae9fe4a540c9672/granite-4.0-h-1b-Q4_K_M.gguf) | 901,162,208 (901 MB) | `408580999f394d67b425c1e99ae9fe4a540c9672` | `da3d737121a96f3c9a316685212376257a7f167b74380855666dd488d6af3bcb` |
| [Lazarus-Ai ReAligned Qwen3.5-0.8B Q4_K](https://huggingface.co/Lazarus-Ai/ReAligned-Qwen3.5-0.8B-GGUF/blob/79c9a4ab055e2eebcd41b766f938c9dfe9890dcc/ReAligned-Qwen3.5-0.8B-Q4_K.gguf) | 527,502,816 (528 MB) | `79c9a4ab055e2eebcd41b766f938c9dfe9890dcc` | `06d1b6697ce4ed1a6441b085b766abc764c36aaacd71461a9c4faafa5545ffc6` |

The sizes and SHA-256 values are Git LFS object metadata at the exact upstream
revisions, not Xet hashes, compressed Play download sizes or peak RAM. No
weights were downloaded for this audit. ReAligned's publisher names this file
Q4_K; previous inspection of this exact artifact recorded GGUF file type 15
(MOSTLY_Q4_K_M). Do not substitute a Q4_K_S or other similarly named artifact.

## Characteristics and licensing

- **LiquidAI:** The upstream card describes a multilingual hybrid model intended
  for on-device use. Chinese is listed, but an earlier Enfold host probe lost
  deadlines or names, and one budget case invented an adjustment. No new
  fidelity or speed measurement was made here. The [pinned LFM Open
  License](https://huggingface.co/LiquidAI/LFM2.5-1.2B-Instruct-GGUF/blob/8ed288026e23958ad9dfa92d53ed773a8eee7125/LICENSE)
  is not Apache-2.0. Section 4 sets redistribution notice and license-copy
  conditions; section 5 limits commercial use with a USD 10 million
  annual-revenue threshold. The definition also reaches indirect commercial
  advantage. Confirm the publisher and distribution plan meet the terms
  before shipping; do not equate a free download with unconditional rights.
- **IBM:** The [instruct model card](https://huggingface.co/ibm-granite/granite-4.0-h-1b)
  lists Chinese and tasks including summarization, classification and
  extraction. Largest of the three selected files. Its publisher specifies
  [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0); include the license,
  retain applicable notices and mark modified files when distributing. No
  Enfold inference, speed or Taiwanese Traditional Chinese fidelity was
  verified for this file.
- **ReAligned:** Smallest selected file and a community derivative, not the
  official Qwen checkpoint. Its publisher lists Apache-2.0 and describes a
  specific alignment objective; that does not establish neutrality or
  equivalence to another assistant. Retain applicable Qwen and derivative
  license/NOTICE materials. This is the only listed file already wired
  into Enfold's optional preview. Previous paired synthetic tests did not
  qualify its structured prompt for automatic use; the shipped stock release
  is not evidence of its availability.

## Runtime and delivery gates

Review baseline: Enfold `1946b0f`. The build script pins [llama.cpp
c5d32a1369bd50305e1371f745d0068dea36de29](https://github.com/ggml-org/llama.cpp/blob/c5d32a1369bd50305e1371f745d0068dea36de29/src/llama-arch.cpp),
which registers `lfm2`, `granitehybrid`, and `qwen35`. A registered
architecture is not proof that the pinned file loads correctly on Android.
The app's checkpoint allowlist accepts only its existing Qwen builds and its
organizer currently serializes Qwen ChatML plus a non-thinking prefill.
Keep prompting, stop tokens and tokenizer aligned to the active model:

- [Liquid template](https://huggingface.co/LiquidAI/LFM2.5-1.2B-Instruct/blob/main/chat_template.jinja):
  ChatML role markers; the assistant generation prefill does not include
  Qwen's empty think block.
- [Granite template](https://huggingface.co/ibm-granite/granite-4.0-h-1b/blob/main/chat_template.jinja):
  Granite-specific role delimiters and end-of-text token; do not feed it
  Qwen's template.
- [Qwen template](https://huggingface.co/Qwen/Qwen3.5-0.8B/blob/main/chat_template.jinja):
  the non-thinking suffix matches Enfold's existing preview format.

The official [Play for On-device AI beta
guide](https://developer.android.com/google/play/on-device-ai) specifies up to
1.5 GB compressed per AI pack and 4 GB cumulative per generated app version.
The model files alone fit individually and add up to about 2.16 GB, but this
does not verify the assembled bundle, installed disk/RAM, Android ABI
compatibility, Play approval, or that all pack-related manifest requirements
meet Enfold's permission policy. Test on a Play internal track and inspect
the merged manifest before offering Play delivery. Sideloaded APKs do not use
Play on-demand delivery. No pack was created, delivered, or installed here.
