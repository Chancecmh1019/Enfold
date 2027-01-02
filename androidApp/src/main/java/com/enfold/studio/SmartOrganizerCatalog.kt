package com.enfold.studio

import androidx.annotation.StringRes

internal enum class SmartOrganizerModel(
    val pack: String, val label: String, val asset: String, val bytes: Long, val sha256: String,
    val license: String, @StringRes val detail: Int, val repo: String, val revision: String,
    val format: OrganizerPromptFormat,
) {
    Lfm25_26b("play_lfm25_26b", "LFM2.5 2.6B", "LiquidAI_LFM2.5-2.6B-Q3_K_M.gguf",
        1_373_661_472, "08dc6cb8cfe80722e20e523564f49d2624265721f7b596d6b9c167001b058ff9",
        "Liquid LFM Open License 1.0", R.string.smart_model_lfm25_26b_detail,
        "bartowski/LiquidAI_LFM2.5-2.6B-GGUF", "bfe069afe3f2b419bdd46b27f1ad02aa758345a3", OrganizerPromptFormat.LfmReasoning),
    GraniteDense("play_granite_dense", "Granite 4.0 1B", "granite-4.0-1b-Q4_K_M.gguf",
        1_023_645_440, "22ec0f9cc99a90185312de3c882c84e7bd6789bdd050389844380a01a831d7f1",
        "Apache-2.0", R.string.smart_model_granite_detail,
        "ibm-granite/granite-4.0-1b-GGUF", "9d50b2b8f00cac46357c4f4823851987745f9dfe", OrganizerPromptFormat.Granite),
    Lfm2_700m("play_lfm2_700m", "LFM2 700M", "LFM2-700M-Q4_K_M.gguf",
        468_624_320, "684e8406dc13321452b3f6aeca432776e2a6a7e1ad6c23f7887b8fe3efbe2efa",
        "Liquid LFM Open License 1.0", R.string.smart_model_lfm2_700m_detail,
        "LiquidAI/LFM2-700M-GGUF", "155d118f8ea4c6b49a72e50d72fcbe316c357271", OrganizerPromptFormat.Lfm),
    Gemma3_1b("play_gemma3_1b", "Gemma 3 1B IT", "gemma-3-1b-it-Q4_K_M.gguf",
        806_058_240, "8ccc5cd1f1b3602548715ae25a66ed73fd5dc68a210412eea643eb20eb75a135",
        "Gemma Terms of Use", R.string.smart_model_gemma3_1b_detail,
        "ggml-org/gemma-3-1b-it-GGUF", "f9c28bcd85737ffc5aef028638d3341d49869c27", OrganizerPromptFormat.Gemma),
    Lfm2_12b("play_lfm2_12b", "LFM2 1.2B", "LFM2-1.2B-Q4_K_M.gguf",
        730_893_248, "55175400e3f509a9616227afeffd58d87e80b9f628a5d3d54ada884d85221fed",
        "Liquid LFM Open License 1.0", R.string.smart_model_lfm2_12b_detail,
        "LiquidAI/LFM2-1.2B-GGUF", "c285126677f9062f6f88d7e52adb847b1b57bd8e", OrganizerPromptFormat.Lfm);

    val publisherPage: String get() = "https://huggingface.co/$repo/tree/$revision"
    val recommended: Boolean get() = this == Lfm25_26b
    val requiresGemmaTerms: Boolean get() = this == Gemma3_1b
    fun packId(): PlayOrganizerPack = PlayOrganizerPack.valueOf(name)

    companion object {
        fun fromId(value: String?): SmartOrganizerModel? = entries.firstOrNull { it.name == value }
    }
}
