package com.example.roadsignai

import android.graphics.RectF
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

data class SignCombination(
    val detections: List<Detection>,
    val boundingBox: RectF,
    val isCombination: Boolean = detections.size > 1
)

// Минимальный размер знака в пикселях исходного кадра/фото для участия в комбинации
private const val MIN_SIGN_SIZE_PX = 50f

// Максимальное горизонтальное смещение центров относительно ширины меньшего знака (почти без смещения)
private const val MAX_HORIZONTAL_SHIFT_RATIO = 0.20f

// Минимальное перекрытие по горизонтали (доля от ширины меньшего знака)
private const val MIN_HORIZONTAL_OVERLAP_RATIO = 0.65f

// Максимальный вертикальный зазор между знаками (доля от высоты большего знака)
private const val MAX_VERTICAL_GAP_RATIO = 0.50f

// Допустимое перекрытие рамок по вертикали (из-за погрешности детектора), доля от высоты
private const val MAX_VERTICAL_OVERLAP_RATIO = 0.15f

/**
 * Группирует знаки в вертикальные комбинации:
 * - только вертикальная стопка (один под другим);
 * - почти без горизонтального смещения;
 * - каждый знак >= 50 px;
 * - горизонтальные и диагональные пары игнорируются.
 */
fun groupDetections(detections: List<Detection>): List<SignCombination> {
    if (detections.isEmpty()) return emptyList()

    // Отбрасываем слишком мелкие знаки для комбинаций
    val eligible = detections.filter { d ->
        d.box.width() >= MIN_SIGN_SIZE_PX && d.box.height() >= MIN_SIGN_SIZE_PX
    }
    if (eligible.isEmpty()) {
        return detections.map { SignCombination(listOf(it), RectF(it.box), false) }
            .sortedWith(compareBy({ it.boundingBox.top }, { it.boundingBox.left }))
    }

    val n = eligible.size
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
            val current = eligible[idx]
            cluster.add(current)

            for (j in 0 until n) {
                if (visited[j]) continue
                val candidate = eligible[j]
                if (isValidVerticalPair(current, candidate, cluster)) {
                    visited[j] = true
                    queue.add(j)
                }
            }
        }

        val unionBox = computeUnionBox(cluster)
        result.add(SignCombination(cluster, unionBox, cluster.size > 1))
    }

    // Мелкие знаки, не попавшие в eligible, добавляем как одиночные
    for (d in detections) {
        if (d !in eligible) {
            result.add(SignCombination(listOf(d), RectF(d.box), false))
        }
    }

    return result.sortedWith(compareBy({ it.boundingBox.top }, { it.boundingBox.left }))
}

private fun isValidVerticalPair(
    a: Detection,
    b: Detection,
    currentCluster: List<Detection>
): Boolean {
    val ba = a.box
    val bb = b.box

    // 1. Только вертикаль: центры по Y должны быть заметно разнесены
    val minHeight = min(ba.height(), bb.height())
    if (abs(ba.centerY() - bb.centerY()) < minHeight * 0.5f) {
        return false // стоят на одной горизонтали -> не комбинация
    }

    // Определяем верхний и нижний знак
    val upper = if (ba.centerY() < bb.centerY()) ba else bb
    val lower = if (ba.centerY() < bb.centerY()) bb else ba

    // 2. Нижний знак должен начинаться ниже середины верхнего
    if (lower.top < upper.top + upper.height() * 0.5f) {
        return false
    }

    // 3. Почти без горизонтального смещения
    val minW = min(upper.width(), lower.width())
    val dx = abs(upper.centerX() - lower.centerX())
    if (dx > minW * MAX_HORIZONTAL_SHIFT_RATIO) {
        return false
    }

    val overlapX = min(upper.right, lower.right) - max(upper.left, lower.left)
    if (overlapX < minW * MIN_HORIZONTAL_OVERLAP_RATIO) {
        return false
    }

    // 4. Вертикальный зазор: небольшой или лёгкое перекрытие
    val gapY = lower.top - upper.bottom
    val maxH = max(upper.height(), lower.height())

    if (gapY < -maxH * MAX_VERTICAL_OVERLAP_RATIO) {
        return false // слишком сильное перекрытие по вертикали
    }
    if (gapY > maxH * MAX_VERTICAL_GAP_RATIO) {
        return false // слишком далеко друг от друга по вертикали
    }

    // 5. Если в кластере уже есть знаки, проверяем, что новый не уводит колонну в сторону
    if (currentCluster.isNotEmpty()) {
        val clusterCenterX = currentCluster.map { it.box.centerX() }.average().toFloat()
        val shiftFromCluster = abs(upper.centerX() - clusterCenterX)
        val clusterMinW = currentCluster.minOf { it.box.width() }
        if (shiftFromCluster > clusterMinW * MAX_HORIZONTAL_SHIFT_RATIO * 1.5f) {
            return false
        }
    }

    return true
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