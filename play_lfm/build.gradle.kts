plugins { id("com.android.ai-pack") }

aiPack {
    packName.set("play_lfm")
    dynamicDelivery { deliveryType.set("on-demand") }
}
