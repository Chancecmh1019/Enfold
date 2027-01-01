plugins { id("com.android.ai-pack") }

aiPack {
    packName.set("play_granite")
    dynamicDelivery { deliveryType.set("on-demand") }
}
