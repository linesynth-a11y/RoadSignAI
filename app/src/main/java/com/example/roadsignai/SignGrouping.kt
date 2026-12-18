package com.example.roadsignai

import android.graphics.RectF
import kotlin.math.max
import kotlin.math.min

data class SignCombination(
    val detections: List<Detection>,
    val boundingBox: RectF,
    val isCombination: Boolean = detections.size > 1
)

/**
 * Группирует близко расположенные знаки в комбинации.
 * Знаки считаются одной комбинацией, если зазор между их рамками
 * не превышает 65% от размера большего знака.
 */
fun groupDetections(detections: List<Detection>): List<SignCombination> {
    if (detections.isEmpty()) return emptyList()

    val n = detections.size
    val visited = BooleanArray(n)
    val result = mutableListOf<SignCombination>()

    for (i in 0 until n) {
        if (visited[i]) continue

        val cluster = mutableListOf<Detection>()
        val queue = ArrayDeque<Int>()
        queue.add(i)
        visited[i] = true

        while (queue.isNotEmpty()) {
            val idx = queue.removeFirst()
            cluster.add(detections[idx])

            for (j in 0 until n) {
                if (!visited[j] && areClose(detections[idx].box, detections[j].box)) {
                    visited[j] = true
                    queue.add(j)
                }
            }
        }

        val unionBox = computeUnionBox(cluster)
        result.add(SignCombination(cluster, unionBox, cluster.size > 1))
    }

    // Сортируем сверху вниз, затем слева направо
    return result.sortedWith(compareBy({ it.boundingBox.top }, { it.boundingBox.left }))
}

private fun areClose(a: RectF, b: RectF): Boolean {
    val maxA = max(a.width(), a.height())
    val maxB = max(b.width(), b.height())
    val ref = max(maxA, maxB)
    if (ref <= 1f) return false

    val gapX = max(0f, max(a.left, b.left) - min(a.right, b.right))
    val gapY = max(0f, max(a.top, b.top) - min(a.bottom, b.bottom))

    val maxGap = ref * 0.65f
    return gapX <= maxGap && gapY <= maxGap
}

private fun computeUnionBox(list: List<Detection>): RectF {
    var left = Float.MAX_VALUE
    var top = Float.MAX_VALUE
    var right = Float.MIN_VALUE
    var bottom = Float.MIN_VALUE
    for (d in list) {
        left = min(left, d.box.left)
        top = min(top, d.box.top)
        right = max(right, d.box.right)
        bottom = max(bottom, d.box.bottom)
    }
    return RectF(left, top, right, bottom)
}