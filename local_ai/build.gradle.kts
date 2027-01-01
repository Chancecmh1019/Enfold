plugins { id("com.android.ai-pack") }

aiPack {
    packName.set("local_ai")
    dynamicDelivery { deliveryType.set("install-time") }
}
