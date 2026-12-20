package com.example.roadsignai

import android.graphics.RectF
import kotlin.math.max
import kotlin.math.min

private const val MAX_HORIZONTAL_CENTER_OFFSET_PX = 50f
private const val MAX_VERTICAL_GAP_PX = 50f

data class SignCombination(
    val detections: List<Detection>,
    val boundingBox: RectF,
    val isCombination: Boolean = detections.size > 1
)

/** Groups signs only when their boxes form a vertically aligned stack. */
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
                if (!visited[j] && areVerticallyStacked(detections[idx].box, detections[j].box)) {
                    visited[j] = true
                    queue.add(j)
                }
            }
        }

        val orderedCluster = cluster.sortedBy { it.box.centerY() }
        val unionBox = computeUnionBox(orderedCluster)
        result.add(SignCombination(orderedCluster, unionBox, orderedCluster.size > 1))
    }

    // Сортируем сверху вниз, затем слева направо
    return result.sortedWith(compareBy({ it.boundingBox.top }, { it.boundingBox.left }))
}

private fun areVerticallyStacked(a: RectF, b: RectF): Boolean {
    val upper: RectF
    val lower: RectF
    if (a.centerY() < b.centerY()) {
        upper = a
        lower = b
    } else {
        upper = b
        lower = a
    }

    val smallerWidth = min(upper.width(), lower.width())
    val smallerHeight = min(upper.height(), lower.height())
    if (smallerWidth <= 1f || smallerHeight <= 1f) return false

    val horizontalOffset = kotlin.math.abs(upper.centerX() - lower.centerX())
    if (horizontalOffset > MAX_HORIZONTAL_CENTER_OFFSET_PX) return false

    val verticalCenterDistance = lower.centerY() - upper.centerY()
    if (verticalCenterDistance < smallerHeight * 0.35f) return false

    val verticalGap = lower.top - upper.bottom
    return verticalGap in 0f..MAX_VERTICAL_GAP_PX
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