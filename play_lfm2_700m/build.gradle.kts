plugins { id("com.android.ai-pack") }

aiPack {
    packName.set("play_lfm2_700m")
    dynamicDelivery { deliveryType.set("on-demand") }
}
