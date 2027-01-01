plugins { id("com.android.ai-pack") }

aiPack {
    packName.set("play_speech")
    dynamicDelivery { deliveryType.set("install-time") }
}
