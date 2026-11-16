package com.hazlosano.domain.feature.movement.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

class TrackPreviewTest {

    @Test
    fun `un recorrido corto se dibuja entero`() {
        val short = (1..MAX_PREVIEW_POINTS).toList()

        assertSame(short, short.sampledForPreview())
    }

    @Test
    fun `uno largo se muestrea repartido incluyendo el ultimo tramo`() {
        val outing = (0 until 3_600).toList()

        val preview = outing.sampledForPreview()

        assertEquals(MAX_PREVIEW_POINTS, preview.size)
        assertEquals(0, preview.first())
        assertEquals(3_582, preview.last())
    }

    @Test
    fun `el tope se puede elegir`() {
        assertEquals(listOf(0, 3, 6, 9), (0 until 12).toList().sampledForPreview(max = 4))
    }
}
