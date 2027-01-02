plugins { id("com.android.ai-pack") }

aiPack {
    packName.set("play_lfm2_12b")
    dynamicDelivery { deliveryType.set("on-demand") }
}
