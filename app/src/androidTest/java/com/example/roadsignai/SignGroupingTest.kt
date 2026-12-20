package com.example.roadsignai

import android.graphics.RectF
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SignGroupingTest {
    @Test
    fun verticallyStackedSignsFormOneTopDownCombination() {
        val result = groupDetections(
            listOf(
                detection(1, RectF(10f, 10f, 110f, 110f)),
                detection(2, RectF(20f, 118f, 100f, 188f)),
                detection(3, RectF(22f, 194f, 98f, 254f))
            )
        )

        assertEquals(1, result.size)
        assertEquals(listOf(1, 2, 3), result.single().detections.map { it.classId })
    }

    @Test
    fun diagonallyOffsetSignsRemainSeparate() {
        val result = groupDetections(
            listOf(
                detection(1, RectF(0f, 0f, 100f, 100f)),
                detection(2, RectF(60f, 110f, 160f, 210f))
            )
        )

        assertEquals(2, result.size)
    }

    @Test
    fun horizontallyAdjacentSignsRemainSeparate() {
        val result = groupDetections(
            listOf(
                detection(1, RectF(0f, 0f, 100f, 100f)),
                detection(2, RectF(110f, 0f, 210f, 100f))
            )
        )

        assertEquals(2, result.size)
    }

    private fun detection(classId: Int, box: RectF) =
        Detection(classId, "sign$classId", 0.9f, box)
}
