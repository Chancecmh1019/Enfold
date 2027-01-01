plugins { id("com.android.ai-pack") }

aiPack {
    packName.set("play_realigned")
    dynamicDelivery { deliveryType.set("on-demand") }
}
