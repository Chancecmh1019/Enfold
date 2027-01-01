package com.enfold.studio

import androidx.annotation.StringRes

internal enum class SmartOrganizerModel(
    val pack: String, val label: String, val asset: String, val bytes: Long, val sha256: String,
    val license: String, @StringRes val detail: Int,
) {
    Lfm("play_lfm", "LFM2.5-1.2B-Instruct", "LFM2.5-1.2B-Instruct-Q4_K_M.gguf",
        730_895_168, "b1b3de114215d9507409a662a501a631095a479a419584e8a2ded6304b19b4f5",
        "LFM Open License 1.0", R.string.smart_model_lfm_detail),
    Granite("play_granite", "Granite 4.0 H-1B", "granite-4.0-h-1b-Q4_K_M.gguf",
        901_162_208, "da3d737121a96f3c9a316685212376257a7f167b74380855666dd488d6af3bcb",
        "Apache 2.0", R.string.smart_model_granite_detail),
    ReAligned("play_realigned", "ReAligned Qwen3.5-0.8B", "ReAligned-Qwen3.5-0.8B-Q4_K.gguf",
        527_502_816, "06d1b6697ce4ed1a6441b085b766abc764c36aaacd71461a9c4faafa5545ffc6",
        "Apache 2.0", R.string.smart_model_realigned_detail),
}
