plugins { id("com.android.ai-pack") }

aiPack {
    packName.set("play_gemma3_1b")
    dynamicDelivery { deliveryType.set("on-demand") }
}
