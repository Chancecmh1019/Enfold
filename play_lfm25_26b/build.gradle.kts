plugins { id("com.android.ai-pack") }

aiPack {
    packName.set("play_lfm25_26b")
    dynamicDelivery { deliveryType.set("on-demand") }
}
