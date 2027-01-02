plugins { id("com.android.ai-pack") }

aiPack {
    packName.set("play_granite_dense")
    dynamicDelivery { deliveryType.set("on-demand") }
}
