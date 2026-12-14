package com.algorhythm.pro.cactus

enum class IntelligenceModel(val assetPath: String, val sha256: String) {
    ASSISTANT("models/assistant.cact", "c9d915eca282ed42d1a09b143b592adb4cc6744ffe2d294adf5cfc5548170c38"),
    LISTENER("models/listener.cact", "b6e02f048568ac5d01a2042556c658061e699acbc0aa2a1439f52f3d461dffeb"),
    VISION("models/vision.cact", "4249a0f7515272ff76b9414bec17d7e7daf84b15b66c7fb4f17fce1e66f9f237");

    companion object {
        const val CAPABILITY_TEXT = 1
        const val CAPABILITY_SPEECH = 2
        const val CAPABILITY_VISION = 4
    }
}
