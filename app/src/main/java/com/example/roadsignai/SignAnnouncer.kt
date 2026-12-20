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
    private val lastCombinationSpoken = HashMap<String, Long>()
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
                val combinations = groupDetections(best.values.toList())
                    .filter { it.isCombination }
                    .filter { combo -> combo.detections.all { d ->
                        (seenCount[d.classId] ?: 0) >= stableFrames
                    } }

                val combination = combinations.firstOrNull()
                if (combination != null) {
                    val key = combination.detections
                        .sortedBy { it.classId }
                        .joinToString("|") { it.classId.toString() }
                    val lastCombo = lastCombinationSpoken[key] ?: 0L
                    if (now - lastCombo > cooldownMs) {
                        val names = combination.detections.joinToString(" и ") {
                            displayName(it)
                        }
                        speaker.speak(
                            if (names.isNotBlank()) "Комбинация знаков: $names" else displayName(toSpeak)
                        )
                        lastCombinationSpoken[key] = now
                    }
                } else {
                    speaker.speak(displayName(toSpeak))
                }
            }
            onStableDetection(toSpeak)
        }
    }
}