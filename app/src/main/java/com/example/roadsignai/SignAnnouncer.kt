package com.example.roadsignai

class SignAnnouncer(
    private val speaker: SignSpeaker,
    private val displayName: (Detection) -> String,
    private val stableFrames: Int = 3,       // сколько кадров подряд должен быть виден знак
    private val cooldownMs: Long = 8000      // пауза до повторной озвучки того же знака (8 сек)
) {
    private val seenCount = HashMap<Int, Int>()
    private val lastSpoken = HashMap<Int, Long>()
    var enabled = true

    fun onDetections(list: List<Detection>) {
        val now = System.currentTimeMillis()

        // находим самую уверенную рамку для каждого класса в этом кадре
        val best = list.groupBy { it.classId }
            .mapValues { e -> e.value.maxByOrNull { it.score }!! }

        // если знак пропал из кадра, сбрасываем его счетчик
        seenCount.keys.retainAll(best.keys)

        var toSpeak: Detection? = null
        for ((id, d) in best) {
            val n = (seenCount[id] ?: 0) + 1
            seenCount[id] = n
            val last = lastSpoken[id] ?: 0L

            // если видели знак N кадров подряд и прошло достаточно времени
            if (n >= stableFrames && now - last > cooldownMs) {
                if (toSpeak == null || d.score > toSpeak.score) toSpeak = d
            }
        }

        if (toSpeak != null && enabled) {
            lastSpoken[toSpeak.classId] = now
            speaker.speak(displayName(toSpeak))
        }
    }
}