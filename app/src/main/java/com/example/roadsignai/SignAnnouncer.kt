package com.example.roadsignai

class SignAnnouncer(
    private val speaker: SignSpeaker,
    private val displayName: (Detection) -> String,
    private val onStableDetection: (Detection) -> Unit = {},
    private val stableFrames: Int = 3,
    private val cooldownMs: Long = 8000
) {
    private val seenCount = HashMap<Int, Int>()
    private val lastSpoken = HashMap<Int, Long>()
    var enabled = true

    fun onDetections(list: List<Detection>) {
        val now = System.currentTimeMillis()

        val best = list.groupBy { it.classId }
            .mapValues { e -> e.value.maxByOrNull { it.score }!! }

        seenCount.keys.retainAll(best.keys)

        var toSpeak: Detection? = null
        for ((id, d) in best) {
            val n = (seenCount[id] ?: 0) + 1
            seenCount[id] = n
            val last = lastSpoken[id] ?: 0L
            if (n >= stableFrames && now - last > cooldownMs) {
                if (toSpeak == null || d.score > toSpeak.score) toSpeak = d
            }
        }

        if (toSpeak != null) {
            lastSpoken[toSpeak.classId] = now
            if (enabled) {
                speaker.speak(displayName(toSpeak))
            }
            onStableDetection(toSpeak)
        }
    }
}