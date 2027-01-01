package com.enfold.studio

import androidx.annotation.StringRes

internal enum class SmartOrganizerModel(
    val pack: String, val label: String, val asset: String, val bytes: Long, val sha256: String,
    val license: String, @StringRes val detail: Int, val repo: String, val revision: String,
) {
    Lfm("play_lfm", "LFM2.5-1.2B-Instruct", "LFM2.5-1.2B-Instruct-Q4_K_M.gguf",
        730_895_168, "b1b3de114215d9507409a662a501a631095a479a419584e8a2ded6304b19b4f5",
        "LFM Open License 1.0", R.string.smart_model_lfm_detail,
        "LiquidAI/LFM2.5-1.2B-Instruct-GGUF", "8ed288026e23958ad9dfa92d53ed773a8eee7125"),
    Granite("play_granite", "Granite 4.0 H-1B", "granite-4.0-h-1b-Q4_K_M.gguf",
        901_162_208, "da3d737121a96f3c9a316685212376257a7f167b74380855666dd488d6af3bcb",
        "Apache 2.0", R.string.smart_model_granite_detail,
        "ibm-granite/granite-4.0-h-1b-GGUF", "408580999f394d67b425c1e99ae9fe4a540c9672"),
    ReAligned("play_realigned", "ReAligned Qwen3.5-0.8B", "ReAligned-Qwen3.5-0.8B-Q4_K.gguf",
        527_502_816, "06d1b6697ce4ed1a6441b085b766abc764c36aaacd71461a9c4faafa5545ffc6",
        "Apache 2.0", R.string.smart_model_realigned_detail,
        "Lazarus-Ai/ReAligned-Qwen3.5-0.8B-GGUF", "79c9a4ab055e2eebcd41b766f938c9dfe9890dcc");

    val publisherPage: String get() = "https://huggingface.co/$repo/tree/$revision"
}
